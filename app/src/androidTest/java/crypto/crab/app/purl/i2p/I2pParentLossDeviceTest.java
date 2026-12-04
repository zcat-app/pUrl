package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.content.Intent;
import android.os.Process;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Expected parent crash and separate cold admission; disposable emulator only. */
@IsolatedTorProbe
public final class I2pParentLossDeviceTest {
    private static final String URL = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";
    private static String admission() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit parent-loss diagnostic required", "true".equals(args.getString("purlI2pParentLoss")));
        final var nonce = args.getString("purlI2pParentLossNonce");
        assertNotNull(nonce); assertTrue(nonce.matches("[a-f0-9]{32}"));
        assertEquals(36, android.os.Build.VERSION.SDK_INT); assertEquals("ranchu", android.os.Build.HARDWARE);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]); assertTrue(Process.is64Bit());
        assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE)); I2pRunAdmission.requireAvailable();
        assertEquals("crypto.crab.app.purl", context().getPackageName()); return nonce;
    }
    private static android.content.Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private static Path receipt(String nonce) throws Exception {
        return context().getCodeCacheDir().getCanonicalFile().toPath().resolve("i2p-parent-" + nonce + ".json");
    }
    private static Path root() throws Exception { return context().getNoBackupFilesDir().getCanonicalFile().toPath().resolve("i2p-router-v1"); }
    private static String hash(byte[] bytes) throws Exception { return crypto.crab.app.purl.DeviceTestDigest.hex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
    private static String names() throws Exception {
        try (final var session = AndroidI2pNamingFiles.open(context())) {
            final var state = session.refresh(); assertEquals(I2pNamingStore.Status.PRESENT, state.status);
            return hash(I2pNamingCodec.encode(state.snapshot));
        }
    }
    private static JSONObject process(I2pProcessIdentity.Snapshot p) throws Exception {
        return new JSONObject().put("pid", p.pid).put("uid", p.uid).put("ticks", p.startTicks);
    }
    private static I2pProcessIdentity.Snapshot retained(JSONObject p) throws Exception {
        return I2pProcessIdentity.retained(p.getInt("pid"), p.getInt("uid"), p.getLong("ticks"));
    }
    private static ActivityScenario<I2pVisitActivity> viewer() {
        final var scenario = ActivityScenario.<I2pVisitActivity>launch(new Intent(context(), I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
        BoundedActivityAction.onActivity(scenario, a -> a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
        return scenario;
    }
    private static void empty(I2pVisitActivity a) {
        assertEquals("0", ((TextView) a.findViewById(R.id.request_counter_value)).getText().toString());
        final android.webkit.WebView view = a.findViewById(R.id.activity_web_view);
        assertTrue(view == null || view.getUrl() == null || "about:blank".equals(view.getUrl()));
    }
    @Test public void readyParentSelfLossWithoutNormalStop() throws Exception {
        final var nonce = admission(); assertFalse(Files.exists(receipt(nonce)));
        final var previous = I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        assertNull("Fresh diagnostic process", previous);
        try (final var session = AndroidI2pNamingFiles.open(context())) {
            final var state = session.refresh();
            if (state.status == I2pNamingStore.Status.NEVER_INITIALIZED)
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED, session.commitAccepted(session.prepare(state, java.util.List.of())).status);
            else assertEquals(I2pNamingStore.Status.PRESENT, state.status);
        }
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context());
        SharedPreferencesUtils.setAppUseJavascript(context(), false);
        // Intentionally no scenario close/finally on success: the original parent must vanish first.
        final var scenario = viewer();
        I2pBrowsingDeviceTest.await(scenario, a -> I2pController.get().startRefusal(a,
                I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE, 15000, "Foreground admission");
        I2pBrowsingDeviceTest.start(scenario, !Files.exists(root())); I2pBrowsingDeviceTest.awaitReady(scenario, 600000);
        final var p = I2pLifetimeDeviceTest.main(() -> (I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        BoundedActivityAction.onActivity(scenario, a -> { empty(a); assertTrue(a.i2pRendererRoute(a.findViewById(R.id.activity_web_view)).isCurrent()); });
        final var directory = Os.lstat(root().toString());
        final var proof = new JSONObject().put("nonce", nonce).put("parent", process(I2pProcessIdentity.read(Process.myPid(), Process.myUid())))
                .put("worker", process(p.workerIdentity)).put("identity", hash(I2pLifetimeDeviceTest.boundedIdentity(root().resolve("router.keys.dat"))))
                .put("names", names()).put("device", directory.st_dev).put("inode", directory.st_ino).put("old_js", oldJs);
        Files.writeString(receipt(nonce), proof.toString() + "\n", StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE_NEW);
        android.util.Log.i("PurlI2pParentLossTest", new JSONObject().put("phase", "ready-for-parent-loss").put("nonce", nonce).toString());
        final var ack = receipt(nonce).resolveSibling("i2p-parent-" + nonce + ".ack");
        final long until = SystemClock.elapsedRealtime() + 30000;
        while (!Files.isRegularFile(ack) && SystemClock.elapsedRealtime() < until) SystemClock.sleep(50);
        assertEquals(nonce, Files.readString(ack, StandardCharsets.US_ASCII));
        assertTrue(I2pLifetimeDeviceTest.main(() -> p.owner.snapshot().cause == null));
        assertEquals(p.workerIdentity.startTicks, I2pProcessIdentity.read(p.workerIdentity.pid, Process.myUid()).startTicks);
        Process.killProcess(Process.myPid());
        throw new AssertionError("Parent self-kill returned");
    }
    @Test public void coldAdmissionAfterObservedParentAndWorkerLoss() throws Exception {
        final var nonce = admission();
        final var proof = new JSONObject(new String(I2pRouterState.read(receipt(nonce), 4096), StandardCharsets.UTF_8));
        assertEquals(nonce, proof.getString("nonce"));
        assertTrue(I2pProcessIdentity.retired(retained(proof.getJSONObject("parent"))));
        assertTrue(I2pProcessIdentity.retired(retained(proof.getJSONObject("worker"))));
        assertNull(I2pLifetimeDeviceTest.main(() -> I2pBrowsingDeviceTest.field(I2pController.get(), "active")));
        final var directory = Os.lstat(root().toString());
        assertEquals(proof.getLong("device"), directory.st_dev); assertEquals(proof.getLong("inode"), directory.st_ino);
        assertEquals(proof.getString("identity"), hash(I2pLifetimeDeviceTest.boundedIdentity(root().resolve("router.keys.dat"))));
        assertEquals(proof.getString("names"), names());
        try (final ActivityScenario<I2pVisitActivity> scenario = viewer(); final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitStart(scenario);
            BoundedActivityAction.onActivity(scenario, a -> { empty(a); assertNull(I2pBrowsingDeviceTest.preparation(a)); assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled()); });
            I2pBrowsingDeviceTest.await(scenario, a -> I2pController.get().startRefusal(a,
                    I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE, 15000, "Cold actual admission");
            I2pBrowsingDeviceTest.start(scenario, false);
            I2pBrowsingDeviceTest.await(scenario, a -> {
                final var p = I2pBrowsingDeviceTest.preparation(a); final var s = p.owner.snapshot();
                assertNotEquals(I2pGenerationOwner.Retirement.BLOCKED, s.retirement);
                return a.findViewById(R.id.i2p_visit_load).isEnabled() || s.retirement == I2pGenerationOwner.Retirement.COMPLETE;
            }, 600000, "Real cold readiness or proved safe refusal");
            final boolean ready = I2pLifetimeDeviceTest.main(() -> ((I2pController.Preparation) I2pBrowsingDeviceTest.field(I2pController.get(), "active")).engineReadyObserved);
            if (ready) { I2pBrowsingDeviceTest.stop(scenario); I2pBrowsingDeviceTest.awaitRetired(scenario); }
            else BoundedActivityAction.onActivity(scenario, a -> assertEquals(a.getString(R.string.i2p_visit_saved_state_unavailable),
                    ((TextView) a.findViewById(R.id.viewer_route_reason)).getText().toString()));
            BoundedActivityAction.onActivity(scenario, I2pParentLossDeviceTest::empty);
            assertEquals(proof.getString("identity"), hash(I2pLifetimeDeviceTest.boundedIdentity(root().resolve("router.keys.dat"))));
            assertEquals(proof.getString("names"), names());
        } finally {
            SharedPreferencesUtils.setAppUseJavascript(context(), proof.getBoolean("old_js"));
            Files.deleteIfExists(receipt(nonce)); Files.deleteIfExists(receipt(nonce).resolveSibling("i2p-parent-" + nonce + ".ack"));
        }
    }
}
