package crypto.crab.app.purl.nymprobe;

import android.app.Instrumentation;
import android.net.TrafficStats;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.HttpUrl;
import org.json.JSONArray;
import org.json.JSONObject;

/** Excluded, destructive-to-itself lifecycle experiment. No production route or UI. */
public final class NymLifecycleProbe extends Instrumentation {
    private Bundle arguments;
    private final JSONObject report = new JSONObject();
    private final JSONArray sessions = new JSONArray();
    private final JSONArray requests = new JSONArray();
    private final NymGeneration gate = new NymGeneration();
    private final Proxy proxy = new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", 31561));
    private NymLifecycleSession current;
    private int loads;
    @Override public void onCreate(Bundle args) { arguments = args; start(); }
    private void checkpoint() {
        AtomicFile file = new AtomicFile(new File(getTargetContext().getNoBackupFilesDir(), "slice1-report.json"));
        FileOutputStream stream = null;
        try {
            stream = file.startWrite();
            stream.write(report.toString(2).getBytes(StandardCharsets.UTF_8));
            file.finishWrite(stream);
        } catch (Exception failure) {
            if (stream != null) file.failWrite(stream);
            throw new IllegalStateException("Cannot checkpoint own report", failure);
        }
    }
    private void phase(String value) throws Exception { report.put("phase", value); checkpoint(); }
    private NymLifecycleSession create(String scenario) throws Exception {
        return create(scenario, false);
    }
    private NymLifecycleSession create(String scenario, boolean controlledRefusalAndBlockedStop) throws Exception {
        NymLifecycleSession session = new NymLifecycleSession(getTargetContext(), gate, controlledRefusalAndBlockedStop);
        current = session;
        session.facts.put("scenario", scenario);
        sessions.put(session.facts);
        checkpoint();
        return session;
    }
    private static HttpUrl endpoint(Bundle args, String name) throws IOException {
        HttpUrl value = HttpUrl.parse(args.getString(name, ""));
        if (value == null || !value.isHttps() || !value.username().isEmpty()
                || !value.password().isEmpty() || value.fragment() != null) {
            throw new IOException("Explicit credential-free HTTPS endpoint required");
        }
        return value;
    }
    private JSONObject load(HttpUrl url, String phase) throws Exception {
        if (!current.admits()) throw new IOException("Generation not ready for explicit Load");
        loads++;
        return ProbeRequests.fetch(url, proxy, phase, 40, requests, this::checkpoint);
    }
    private static String ip(JSONObject entry) throws Exception {
        return new JSONObject(entry.getString("body")).getString("ip");
    }
    private static long[] bytes() throws IOException {
        long tx = TrafficStats.getUidTxBytes(Process.myUid());
        long rx = TrafficStats.getUidRxBytes(Process.myUid());
        if (tx < 0 || rx < 0) throw new IOException("Own UID traffic counters unavailable");
        return new long[] {tx, rx};
    }
    private JSONObject sample(int millis) throws Exception {
        long began = SystemClock.elapsedRealtime();
        long[] before = bytes();
        SystemClock.sleep(millis);
        long[] after = bytes();
        if (after[0] < before[0] || after[1] < before[1]) throw new IOException("Own counters regressed");
        return new JSONObject().put("elapsedMs", SystemClock.elapsedRealtime() - began)
                .put("txBytes", after[0] - before[0]).put("rxBytes", after[1] - before[1]);
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        OwnedFetch active = null;
        try {
            HttpUrl website = endpoint(arguments, "endpoint");
            HttpUrl ipEndpoint = endpoint(arguments, "ipEndpoint");
            report.put("slice", 3).put("sdk", "1.21.6").put("uid", Process.myUid())
                    .put("model", android.os.Build.MODEL).put("androidSdk", android.os.Build.VERSION.SDK_INT)
                    .put("mainPid", Process.myPid()).put("sessions", sessions).put("requests", requests);
            phase("preflight");
            if (!NymLifecycleSession.listenerRefused()) throw new IOException("Diagnostic port already occupied");
            String direct = ip(ProbeRequests.fetch(ipEndpoint, Proxy.NO_PROXY, "direct-before", 20,
                    requests, this::checkpoint));

            phase("startup-stop");
            NymLifecycleSession startup = create("startup-stop");
            startup.awaitStarting();
            checkpoint();
            startup.stop(true, true);
            checkpoint();

            phase("active-fetch-stop");
            NymLifecycleSession fetching = create("active-fetch-stop");
            Bundle oldReady = fetching.awaitReady();
            String exit = ip(load(ipEndpoint, "active-generation-positive"));
            report.put("firstExitDiffersFromDirect", !exit.equals(direct));
            if (exit.equals(direct)) throw new IOException("Nym IP not distinguishable from direct control");
            active = new OwnedFetch(website, fetching);
            loads++;
            active.thread.start();
            if (!active.headers.await(40, TimeUnit.SECONDS)) throw new IOException("No request-headers callback witness");
            fetching.facts.put("requestHeadersCallbackObserved", true);
            fetching.facts.put("controlledHeadersBarrier", true);
            fetching.closeAdmission();
            if (!active.claimStop()) throw new IOException("Headers barrier was no longer live at Stop");
            boolean joined = active.cancelAndJoin();
            fetching.facts.put("activeCallCancelled", active.cancelled);
            fetching.facts.put("activeCallerJoined", joined);
            fetching.facts.put("barrierExpiredOrInterrupted", active.barrier.expiredOrInterrupted());
            fetching.facts.put("stopOwnedCancellation", active.barrier.validStop());
            if (!joined) throw new IOException("Original HTTP worker did not retire; replacement quarantined");
            active.append();
            if (!active.cancelled || !active.barrier.validStop()
                    || active.failure == null || !(active.failure instanceof IOException)
                    || active.entries.getJSONObject(0).has("status")) {
                throw new IOException("Controlled active Call did not fail before response delivery");
            }
            active = null;
            fetching.stop(false, true);
            checkpoint();

            phase("controlled-refusal-and-disconnect-deadline");
            int beforeRefusal = loads;
            NymLifecycleSession refusal = create("controlled-refusal-blocked-stop", true);
            try {
                refusal.awaitReady();
                throw new IllegalStateException("Controlled refusal unexpectedly admitted readiness");
            } catch (IOException expected) {
                if (!expected.getMessage().contains("CONTROLLED_REQUESTER_REFUSAL")) throw expected;
                refusal.facts.put("controlledRefusalObserved", true);
            }
            refusal.facts.put("refusedReadyAdmission", !refusal.admits());
            report.put("refusalAutomaticLoads", loads - beforeRefusal);
            refusal.stop(false, true);
            checkpoint();

            phase("ready-process-death-admission");
            NymLifecycleSession dying = create("ready-unexpected-death");
            dying.awaitReady();
            dying.dieWhileReadyForTest();
            int beforeRejectedLoad = loads;
            try {
                load(ipEndpoint, "unexpected-death-should-not-send");
                throw new IllegalStateException("Dead generation admitted Load");
            } catch (IOException expected) {
                if (loads != beforeRejectedLoad) throw new IOException("Dead generation dispatched Load", expected);
                dying.facts.put("deadLoadRefusedBeforeDispatch", true);
            }
            active = new OwnedFetch(ipEndpoint, dying, "dead-generation-registration");
            active.thread.start();
            active.thread.join(5000);
            if (active.thread.isAlive() || !active.registrationRefused
                    || active.entries.length() != 1
                    || active.entries.getJSONObject(0).getJSONArray("connects").length() != 0) {
                throw new IOException("Dead generation did not refuse Call registration before connect");
            }
            dying.facts.put("deadRegistrationRefusedBeforeDispatch", true);
            active.append();
            active = null;
            dying.stop(false, true);
            checkpoint();

            phase("fresh-session-explicit-load");
            int beforeRecovery = loads;
            NymLifecycleSession fresh = create("fresh-idle-stop");
            fresh.awaitReady();
            if (fresh.facts.getInt("pid") == fetching.facts.getInt("pid")) {
                throw new IOException("Expected a fresh private process");
            }
            boolean staleAccepted = fresh.acceptReady(oldReady);
            report.put("staleReadyRejected", !staleAccepted);
            SystemClock.sleep(500);
            report.put("recoveryAutomaticLoads", loads - beforeRecovery);
            if (staleAccepted || loads != beforeRecovery) throw new IOException("Recovery admitted stale work or replayed Load");
            String freshExit = ip(load(ipEndpoint, "explicit-recovery-ip"));
            if (freshExit.equals(direct)) throw new IOException("Fresh exit equals direct baseline");
            load(website, "explicit-recovery-website");
            report.put("freshExitDiffersFromDirect", true);

            phase("idle-stop");
            report.put("idleOwnUid", sample(3000));
            fresh.stop(false, true);
            checkpoint();
            SystemClock.sleep(1500);
            JSONObject quiet = sample(3000);
            report.put("retiredOwnUid", quiet);
            report.put("postRetirementQuiet", quiet.getLong("txBytes") == 0 && quiet.getLong("rxBytes") == 0);
            try {
                ProbeRequests.fetch(ipEndpoint, proxy, "unavailable", 5, requests, this::checkpoint);
                throw new IllegalStateException("Stopped proxy unexpectedly delivered HTTP");
            } catch (java.net.SocketException expected) {
                report.put("stoppedProxyConnectionRefused", true);
            }
            String after = ip(ProbeRequests.fetch(ipEndpoint, Proxy.NO_PROXY, "direct-after", 20,
                    requests, this::checkpoint));
            report.put("directIpStable", direct.equals(after));
            report.put("explicitLoads", loads);
            report.put("result", "LIFECYCLE_OBSERVED");
            phase("complete");
            result.putString("result", "LIFECYCLE_OBSERVED");
        } catch (Throwable failure) {
            try { report.put("result", "FAILED").put("failure", failure.toString()); } catch (Exception ignored) { }
            result.putString("failure", failure.toString());
        } finally {
            if (active != null) active.cancelAndJoin();
            if (current != null) current.abandon();
            checkpoint();
            finish(report.optString("result").equals("LIFECYCLE_OBSERVED") ? 0 : 1, result);
        }
    }
    private final class OwnedFetch implements ProbeRequests.Hooks {
        final JSONArray entries = new JSONArray();
        final CountDownLatch headers = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final Thread thread;
        private Call call;
        private final NymLifecycleSession owner;
        final NymFetchBarrier barrier = new NymFetchBarrier();
        volatile Throwable failure;
        volatile boolean registrationRefused;
        private boolean cancelRequested;
        boolean cancelled;
        OwnedFetch(HttpUrl url, NymLifecycleSession owner) {
            this(url, owner, "controlled-active-fetch");
        }
        OwnedFetch(HttpUrl url, NymLifecycleSession owner, String phase) {
            this.owner = owner;
            thread = new Thread(() -> {
                try {
                    ProbeRequests.fetch(url, proxy, phase, 40, entries, () -> {}, this);
                } catch (Throwable error) { failure = error; }
            }, "nym-owned-fetch");
        }
        @Override public synchronized void register(Call original) throws IOException {
            call = original;
            if (cancelRequested || !owner.admits()) {
                registrationRefused = true;
                original.cancel();
                throw new IOException("Original generation closed before Call registration");
            }
        }
        @Override public void headersSent(Call original) {
            barrier.headersReached();
            headers.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) {
                    barrier.expired();
                    original.cancel();
                }
            } catch (InterruptedException error) {
                barrier.interrupted();
                original.cancel();
                Thread.currentThread().interrupt();
            }
        }
        synchronized boolean claimStop() {
            return thread.isAlive() && call != null && !call.isCanceled() && barrier.claimStop();
        }
        boolean cancelAndJoin() {
            synchronized (this) {
                cancelled = thread.isAlive() && call != null && !call.isCanceled() && barrier.validStop();
                cancelRequested = true;
                if (call != null) call.cancel();
            }
            release.countDown();
            try { thread.join(5000); } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
            return !thread.isAlive();
        }
        void append() throws Exception {
            for (int i = 0; i < entries.length(); i++) requests.put(entries.get(i));
            checkpoint();
        }
    }
}
