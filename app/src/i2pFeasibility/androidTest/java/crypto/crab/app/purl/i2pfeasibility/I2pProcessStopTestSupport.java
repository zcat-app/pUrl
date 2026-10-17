package crypto.crab.app.purl.i2pfeasibility;

import crypto.crab.app.purl.i2p.I2pProcessIdentity;

import android.Manifest;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

import crypto.crab.app.purl.i2p.I2pOwnedSession;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** Parent admission for a separate single-generation process-Stop cell. No terminating PID signal. */
final class I2pProcessStopTestSupport {
    private I2pProcessStopTestSupport() { }

    static void run() throws Exception { run(false, false); }

    static void runTransport() throws Exception { run(true, false); }

    static void runLifetime() throws Exception { run(true, true); }

    private static void run(final boolean transport, final boolean lifetime) throws Exception {
        var arguments = InstrumentationRegistry.getArguments();
        assertEquals("explicit diagnostic required", "true", arguments.getString("purlI2pFeasibility"));
        assertEquals("explicit process Stop required", "true", arguments.getString("purlI2pProcessStop"));
        if (transport) assertEquals("explicit transport fixture required", "true",
                arguments.getString("purlI2pTransportProbe"));
        if (lifetime) assertEquals("explicit lifetime fixture required", "true",
                arguments.getString("purlI2pLifetimeProbe"));
        String sdkArgument = arguments.getString("purlI2pExpectedSdk");
        assertNotNull("expected SDK required", sdkArgument);
        int expectedSdk = Integer.parseInt(sdkArgument);
        assertTrue("minimum API26", expectedSdk >= 26);
        assertEquals("actual SDK", expectedSdk, Build.VERSION.SDK_INT);
        assertTrue("missing ABI", Build.SUPPORTED_ABIS.length > 0);
        assertEquals("requires x86_64", "x86_64", Build.SUPPORTED_ABIS[0]);
        assertTrue("requires 64bit", Process.is64Bit());
        assertEquals("requires 4KiB", 4096L, Os.sysconf(OsConstants._SC_PAGESIZE));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl.i2pfeasibility", context.getPackageName());
        assertEquals(Application.class, context.getApplicationContext().getClass());
        assertEquals(PackageManager.PERMISSION_DENIED, context.checkSelfPermission(Manifest.permission.INTERNET));
        var packageInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), PackageManager.GET_PERMISSIONS);
        assertFalse("manifest requests INTERNET", packageInfo.requestedPermissions != null
                && Arrays.asList(packageInfo.requestedPermissions).contains(Manifest.permission.INTERNET));
        assertEquals("ordinary target UID", context.getApplicationInfo().uid, Process.myUid());
        assertProcessParser();
        final var parent = I2pProcessIdentity.read(Process.myPid(), Process.myUid());
        Log.i("PurlI2pProbe", "process-stop cell sdk=" + Build.VERSION.SDK_INT + " abi=" + Build.SUPPORTED_ABIS[0]
                + " parentPid=" + parent.pid + " uid=" + parent.uid + " generation=1 parentStartTicks="
                + parent.startTicks + " application=" + context.getApplicationContext().getClass().getName());
        String epoch = UUID.randomUUID().toString().replace("-", "");
        final var result = new AtomicReference<Bundle>();
        final var admission = new AtomicReference<Bundle>();
        final var status = new AtomicReference<Bundle>();
        final var stopping = new AtomicReference<Bundle>();
        final var problem = new AtomicReference<Throwable>();
        final var remote = new AtomicReference<Messenger>();
        final var connected = new AtomicBoolean();
        final var expectedComponent = new ComponentName(context, I2pOfflineProbeService.class);
        final var bindingObserver = new I2pProcessStopBindingObserver(expectedComponent.flattenToString());
        final var stopRequested = new AtomicBoolean();
        final var resultCount = new AtomicInteger();
        final var admissionArrived = new CountDownLatch(1);
        final var resultArrived = new CountDownLatch(1);
        final var stopAccepted = new CountDownLatch(1);
        final var remoteDied = new CountDownLatch(1);
        final var beforeRunState = new CountDownLatch(1);
        final var afterRunState = new CountDownLatch(1);
        final var replies = new Messenger(new Handler(Looper.getMainLooper(), message -> {
            Bundle receipt = new Bundle(message.getData());
            if (message.what == I2pOfflineProbeService.PROCESS_STOP_ADMITTED) {
                if (!admission.compareAndSet(null, receipt))
                    problem.compareAndSet(null, new AssertionError("Duplicate process admission"));
                admissionArrived.countDown();
            } else if (message.what == I2pOfflineProbeService.PROCESS_STOP_RESULT) {
                if (resultCount.incrementAndGet() != 1 || !result.compareAndSet(null, receipt))
                    problem.compareAndSet(null, new AssertionError("Duplicate process observation"));
                resultArrived.countDown();
            } else if (message.what == I2pOfflineProbeService.PROCESS_STOP_RETIRING) {
                if (!stopRequested.get() || !stopping.compareAndSet(null, receipt))
                    problem.compareAndSet(null, new AssertionError("Unsolicited or duplicate Stop acknowledgement"));
                stopAccepted.countDown();
            } else if (message.what == I2pOfflineProbeService.PROCESS_STOP_STATUS) {
                status.set(receipt);
                if (message.arg1 == 1) beforeRunState.countDown();
                else if (message.arg1 == 2) afterRunState.countDown();
            } else {
                problem.compareAndSet(null, new AssertionError("Wrong process operation reply"));
            }
            return true;
        }));
        ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                String bindingFailure = bindingObserver.connected(name == null ? null : name.flattenToString());
                if (bindingFailure != null) {
                    problem.compareAndSet(null, new AssertionError(bindingFailure));
                    admissionArrived.countDown();
                    return;
                }
                if (!connected.compareAndSet(false, true)) {
                    problem.compareAndSet(null, new AssertionError("Replacement binding"));
                    return;
                }
                Messenger service = new Messenger(binder);
                remote.set(service);
                try {
                    binder.linkToDeath(() -> {
                        if (!stopRequested.get()) problem.compareAndSet(null,
                                new AssertionError("Generation died before explicit Stop"));
                        remoteDied.countDown();
                        admissionArrived.countDown();
                        resultArrived.countDown();
                        beforeRunState.countDown();
                        afterRunState.countDown();
                    }, 0);
                    final var prepare = command(I2pOfflineProbeService.PREPARE_PROCESS_STOP, epoch, parent, replies);
                    prepare.getData().putBoolean("transportProbe", transport);
                    prepare.getData().putBoolean("lifetimeProbe", lifetime);
                    service.send(prepare);
                } catch (RemoteException failure) {
                    problem.compareAndSet(null, failure);
                    admissionArrived.countDown();
                }
            }
            @Override public void onServiceDisconnected(ComponentName name) { }
            @Override public void onBindingDied(ComponentName name) {
                String bindingFailure = bindingObserver.bindingDied(name == null ? null : name.flattenToString());
                if (bindingFailure != null)
                    problem.compareAndSet(null, new AssertionError(bindingFailure));
            }
        };
        boolean bound = false, retired = false, completed = false, cleaned = false;
        I2pProcessIdentity.Snapshot worker = null;
        Throwable firstFailure = null;
        ActivityScenario<I2pOfflineProbeActivity> foreground = ActivityScenario.launch(I2pOfflineProbeActivity.class);
        try {
            foreground.onActivity(activity -> activity.startService(new Intent(activity, I2pOfflineProbeService.class)));
            bound = context.bindService(new Intent(context, I2pOfflineProbeService.class), connection, 0);
            assertTrue("flags0 bind refused", bound);
            assertTrue("identity handoff deadline", admissionArrived.await(5, TimeUnit.SECONDS));
            checkProblem(problem);
            Bundle admitted = admission.get();
            assertNotNull("no admission", admitted);
            int workerPid = admitted.getInt("pid", -1);
            assertTrue("private worker PID", workerPid > 0 && workerPid != parent.pid);
            worker = I2pProcessIdentity.read(workerPid, parent.uid);
            assertReceipt(admitted, epoch, parent, worker);
            assertTrue("worker already dead at admission", remote.get().getBinder().isBinderAlive());
            logIdentity("admitted", parent, worker);

            // A stale command must not construct a router before the real RUN.
            String staleEpoch = epoch.equals("00000000000000000000000000000000")
                    ? "11111111111111111111111111111111" : "00000000000000000000000000000000";
            remote.get().send(command(I2pOfflineProbeService.RUN_PROCESS_STOP, staleEpoch, parent, replies));
            Message before = command(I2pOfflineProbeService.PROCESS_STOP_STATE, epoch, parent, replies);
            before.arg1 = 1;
            remote.get().send(before);
            assertTrue("pre-run state deadline", beforeRunState.await(5, TimeUnit.SECONDS));
            checkProblem(problem);
            assertReceipt(status.get(), epoch, parent, worker);
            assertEquals("stale RUN constructed router", 0, status.get().getInt("routerConstructions", -1));
            assertFalse("admission prematurely closed", status.get().getBoolean("admissionClosed"));
            remote.get().send(command(I2pOfflineProbeService.RUN_PROCESS_STOP, epoch, parent, replies));
            remote.get().send(command(I2pOfflineProbeService.RUN_PROCESS_STOP, epoch, parent, replies));
            assertTrue("absolute worker deadline", resultArrived.await(130, TimeUnit.SECONDS));
            checkProblem(problem);
            Bundle observation = result.get();
            assertReceipt(observation, epoch, parent, worker);
            assertTrue("exchange observation failed", observation.getBoolean("exchangeComplete"));
            assertTrue("wrong observation type", observation.getBoolean("processStopObservation"));
            assertEquals("process-stop-exchange-complete", observation.getString("phase"));
            assertFalse("legacy passed result present", observation.containsKey("passed"));
            assertFalse("legacy shutdown result present", observation.containsKey("shutdownReturned"));
            assertFalse("router shutdown was invoked", observation.getBoolean("routerShutdownInvoked", true));
            assertTrue("real subsystems", observation.getBoolean("realSubsystems"));
            assertTrue("two real sessions", observation.getBoolean("connectedSessions"));
            assertTrue("actual registered dual key managers", observation.getBoolean("registeredDualKeyManagers"));
            assertTrue("actual signed dual LS2", observation.getBoolean("dualSignedLocalLeaseSets"));
            assertTrue("full ECIES engine exact payloads", observation.getBoolean("fullEciesPayloads"));
            assertTrue("full ECIES tamper refusal", observation.getBoolean("eciesTamperRefused"));
            assertTrue("fresh full ECIES payload after refusal", observation.getBoolean("eciesPostTamperPayload"));
            assertTrue("duplex exchange", observation.getBoolean("duplexExchange"));
            if (lifetime) {
                assertFalse("guarded manager must survive until private retirement", observation.getBoolean("ordinaryHandlesClosed"));
                assertTrue("lifetime fixture was not armed", observation.getBoolean("lifetimeFixtureReady"));
                assertTrue("handles not owned until physical retirement", observation.getBoolean("ownedUntilPrivateRetirement"));
            } else assertTrue("ordinary handles not closed", observation.getBoolean("ordinaryHandlesClosed"));
            assertEquals("client count", 2, observation.getInt("clients"));
            assertEquals("destination port", 18080, observation.getInt("destinationPort"));
            assertEquals("exact request bytes", 21, observation.getInt("requestBytes"));
            assertEquals("exact response bytes", 22, observation.getInt("responseBytes"));
            assertEquals("socket descriptors", 0, observation.getInt("additionalSocketDescriptors", -1));
            if (transport) {
                assertTrue("actual connector ownership", observation.getBoolean("transportConnectorOwned"));
                assertTrue("actual binary EOF/remaining response", observation.getBoolean("transportBinaryEof"));
                assertTrue("actual blocked read/reset retirement", observation.getBoolean("transportResetRetired"));
            }
            assertTrue("worker disappeared before Stop", worker.same(I2pProcessIdentity.read(worker.pid, worker.uid)));

            remote.get().send(command(I2pOfflineProbeService.RUN_PROCESS_STOP, epoch, parent, replies));
            remote.get().send(command(I2pOfflineProbeService.STOP_PROCESS, staleEpoch, parent, replies));
            Message after = command(I2pOfflineProbeService.PROCESS_STOP_STATE, epoch, parent, replies);
            after.arg1 = 2;
            remote.get().send(after);
            assertTrue("post-duplicate state deadline", afterRunState.await(5, TimeUnit.SECONDS));
            checkProblem(problem);
            assertReceipt(status.get(), epoch, parent, worker);
            assertEquals("second router constructed", 1, status.get().getInt("routerConstructions", -1));
            assertTrue("generation admission not invalidated", status.get().getBoolean("admissionClosed"));
            assertTrue("observation not sent", status.get().getBoolean("observationSent"));
            assertEquals("duplicate observation", 1, resultCount.get());
            assertTrue("stale Stop retired generation", remote.get().getBinder().isBinderAlive());
            assertNull("Normal Stop binding observer failure", bindingObserver.requestNormalStop());
            stopRequested.set(true);
            remote.get().send(command(I2pOfflineProbeService.STOP_PROCESS, epoch, parent, replies));
            assertTrue("explicit Stop acknowledgement missing", stopAccepted.await(5, TimeUnit.SECONDS));
            assertReceipt(stopping.get(), epoch, parent, worker);
            assertTrue("Stop did not close admission", stopping.get().getBoolean("admissionClosed"));
            assertTrue("worker did not accept explicit completed Stop", stopping.get().getBoolean("explicitProcessStop"));
            assertTrue("admitted Binder death missing", remoteDied.await(10, TimeUnit.SECONDS));
            assertFalse("admitted Binder remains alive", remote.get().getBinder().isBinderAlive());
            awaitRetired(worker);
            retired = true;
            if (lifetime) assertLifetimeReceipt(context, epoch);
            checkProblem(problem);
            completed = true;
        } catch (Throwable failure) {
            firstFailure = failure;
        } finally {
            try {
                if (!stopRequested.get() && remote.get() != null) {
                    stopRequested.set(true);
                    try { remote.get().send(command(I2pOfflineProbeService.STOP_PROCESS, epoch, parent, replies)); }
                    catch (RemoteException gone) { /* Still require Binder and kernel observation below. */ }
                }
                if (bound) context.unbindService(connection); // flags0, never auto-create/rebind
                if (connected.get()) assertTrue("cleanup Binder death missing", remoteDied.await(10, TimeUnit.SECONDS));
                if (worker != null && !retired) {
                    assertFalse("cleanup Binder still alive", remote.get().getBinder().isBinderAlive());
                    awaitRetired(worker);
                    retired = true;
                }
                if (retired) {
                    context.stopService(new Intent(context, I2pOfflineProbeService.class));
                    discardOwned(new File(context.getNoBackupFilesDir().getCanonicalFile(), "p046-process-stop/" + epoch));
                    cleaned = true;
                }
            } catch (Throwable cleanupFailure) {
                if (firstFailure == null) firstFailure = cleanupFailure;
                else firstFailure.addSuppressed(cleanupFailure);
            }
            try { foreground.close(); }
            catch (Throwable closeFailure) {
                if (firstFailure == null) firstFailure = closeFailure;
                else firstFailure.addSuppressed(closeFailure);
            }
        }
        if (firstFailure != null) throw new AssertionError("Process Stop diagnostic failed", firstFailure);
        checkProblem(problem);
        assertTrue("Stop did not complete", completed && retired && cleaned);
        Log.i("PurlI2pProbe", "process-stop stopped=true workerPid=" + worker.pid + " parentPid=" + parent.pid
                + " uid=" + worker.uid + " generation=1 startTicks=" + worker.startTicks + " parentStartTicks="
                + parent.startTicks + " binderDead=true pidGone=true cleanupComplete=true monotonicMs=" + SystemClock.elapsedRealtime());
        // Host must still reject any worker AndroidRuntime failure through final retirement capture.
    }

    private static Message command(int operation, String epoch, I2pProcessIdentity.Snapshot parent, Messenger reply) {
        Message message = Message.obtain(null, operation);
        message.replyTo = reply;
        message.getData().putString("epoch", epoch);
        message.getData().putInt("parentPid", parent.pid);
        message.getData().putLong("parentStartTicks", parent.startTicks);
        return message;
    }

    private static void assertReceipt(Bundle value, String epoch, I2pProcessIdentity.Snapshot parent,
                                      I2pProcessIdentity.Snapshot worker) {
        assertNotNull("missing receipt", value);
        assertEquals("receipt epoch", epoch, value.getString("epoch"));
        assertEquals("receipt operation", "process-stop", value.getString("operation"));
        assertEquals("receipt generation", 1, value.getInt("generation", -1));
        assertEquals("receipt worker PID", worker.pid, value.getInt("pid", -1));
        assertEquals("receipt UID", worker.uid, value.getInt("uid", -1));
        assertEquals("receipt worker start", worker.startTicks, value.getLong("startTicks", -1));
        assertEquals("receipt parent PID", parent.pid, value.getInt("parentPid", -1));
        assertEquals("receipt parent start", parent.startTicks, value.getLong("parentStartTicks", -1));
    }

    private static void assertLifetimeReceipt(Context context, String epoch) throws Exception {
        final var path = new File(context.getNoBackupFilesDir().getCanonicalFile(),
                "p046-process-stop/" + epoch + "/" + I2pSessionLifetimeProbe.RECEIPT);
        assertEquals("literal diagnostic receipt", path.getAbsoluteFile(), path.getCanonicalFile());
        assertEquals("fixed receipt bound", I2pSessionLifetimeProbe.BYTES, path.length());
        try (final var file = new RandomAccessFile(path, "r")) {
            assertEquals("actual terminal listener did not run", I2pSessionLifetimeProbe.MAGIC, file.readInt());
            assertEquals("required router error-before-close path", I2pOwnedSession.Reason.SESSION_ERROR.ordinal() + 1,
                    file.readInt());
            assertEquals("actual concurrent manager connect not blocked", 1, file.readInt());
            assertEquals("actual router rejection not invoked", 1, file.readInt());
            final long terminal = file.readLong(), blocked = file.readLong();
            assertTrue("terminal ordering", terminal >= blocked && blocked > 0);
            assertEquals("watchdog/failure cleanup is not a passing retirement", 0, file.readInt());
        }
    }

    private static void awaitRetired(I2pProcessIdentity.Snapshot worker) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            if (I2pProcessIdentity.retired(worker)) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Identity-specific kernel retirement not observed");
    }

    private static void checkProblem(AtomicReference<Throwable> problem) {
        if (problem.get() != null) throw new AssertionError("Process IPC ownership failed", problem.get());
    }

    private static void logIdentity(String stage, I2pProcessIdentity.Snapshot parent, I2pProcessIdentity.Snapshot worker) {
        Log.i("PurlI2pProbe", "process-stop parent stage=" + stage + " workerPid=" + worker.pid
                + " parentPid=" + parent.pid + " uid=" + worker.uid + " generation=1 startTicks=" + worker.startTicks
                + " parentStartTicks=" + parent.startTicks + " monotonicMs=" + SystemClock.elapsedRealtime());
    }

    private static void discardOwned(File file) throws IOException {
        if (!file.exists()) return;
        if (!file.getAbsolutePath().equals(file.getCanonicalPath())) throw new IOException("Unexpected generated symlink");
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) throw new IOException("Owned staging inspection failed");
            for (File child : children) discardOwned(child);
        }
        if (!file.delete()) throw new IOException("Owned staging deletion failed");
    }

    /** Fault cases for the safety-critical starttime/comm seam, without another router generation. */
    private static void assertProcessParser() throws Exception {
        String prefix = "123 (owned (fixture) process) S";
        StringBuilder record = new StringBuilder(prefix);
        for (int field = 4; field <= 21; field++) record.append(" 0");
        record.append(" 456 0\n");
        String good = record.toString();
        var parsed = I2pProcessIdentity.parseStat(good, 123, 10000);
        assertEquals(456L, parsed.startTicks);
        assertFalse("PID reuse must differ", parsed.same(I2pProcessIdentity.parseStat(good.replace(" 456 ", " 457 "), 123, 10000)));
        assertFalse("UID reuse must differ", parsed.same(I2pProcessIdentity.parseStat(good, 123, 10001)));
        for (String bad : new String[]{"123 (fixture) S", good.replace(" 456 ", " -1 "), good.replace(" 456 ", " nope ")}) {
            try { I2pProcessIdentity.parseStat(bad, 123, 10000); fail("Malformed start identity admitted"); }
            catch (IOException expected) { }
        }
        try { I2pProcessIdentity.parseStat(good, 124, 10000); fail("Wrong PID admitted"); }
        catch (IOException expected) { }
    }
}
