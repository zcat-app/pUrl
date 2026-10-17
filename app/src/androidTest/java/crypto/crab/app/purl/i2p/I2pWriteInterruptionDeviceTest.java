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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Controlled actual upstream write fault, never a production PID-stop strategy. */
@IsolatedTorProbe
public final class I2pWriteInterruptionDeviceTest {
    @Test public void interruptedOriginalNetDbWritePreservesAuthorityAndRefusesUnsafeReuse() throws Exception {
        final var arguments = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit owned write fault required", "true".equals(arguments.getString("purlI2pWriteFault")));
        final var nonce = arguments.getString("purlI2pWriteFaultNonce");
        assertNotNull(nonce); assertTrue(nonce.matches("[a-f0-9]{32}"));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertEquals(36, android.os.Build.VERSION.SDK_INT); assertEquals("ranchu", android.os.Build.HARDWARE);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]); assertTrue(Process.is64Bit());
        assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE)); I2pRunAdmission.requireAvailable();
        final var previous = I2pLifetimeDeviceTest.main(() -> (I2pController.Preparation)
                I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        if (previous != null) assertEquals(I2pGenerationOwner.Retirement.COMPLETE,
                I2pLifetimeDeviceTest.main(() -> previous.owner.snapshot().retirement));
        final var root = context.getNoBackupFilesDir().getCanonicalFile().toPath().resolve("i2p-router-v1");
        final var key = root.resolve("router.keys.dat");
        final byte[] beforeIdentity = Files.isRegularFile(key) ? I2pLifetimeDeviceTest.boundedIdentity(key) : null;
        final byte[] acceptedNames;
        try (final var names = AndroidI2pNamingFiles.open(context)) {
            final var state = names.refresh();
            if (state.status == I2pNamingStore.Status.NEVER_INITIALIZED)
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                        names.commitAccepted(names.prepare(state, java.util.List.of())).status);
            else assertEquals(I2pNamingStore.Status.PRESENT, state.status);
            acceptedNames = I2pNamingCodec.encode(names.refresh().snapshot);
        }
        final var proofFile = context.getCodeCacheDir().getCanonicalFile().toPath().resolve("i2p-write-" + nonce + ".json");
        assertFalse("No stale fault receipt", Files.exists(proofFile));
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        final String url = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";
        try (final AutoCloseable preservation = () -> {
                try {
                    I2pLifetimeDeviceTest.awaitControllerRetirement(previous);
                    try (final var names = AndroidI2pNamingFiles.open(context)) {
                        final var current = names.refresh(); assertEquals(I2pNamingStore.Status.PRESENT, current.status);
                        assertArrayEquals(acceptedNames, I2pNamingCodec.encode(current.snapshot));
                    }
                } finally {
                    try {
                        Files.deleteIfExists(proofFile);
                        Files.deleteIfExists(proofFile.resolveSibling(proofFile.getFileName() + ".tmp"));
                    } finally { SharedPreferencesUtils.setAppUseJavascript(context, oldJs); }
                }
             };
             final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, a -> a.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            I2pBrowsingDeviceTest.await(scenario, a -> I2pController.get().startRefusal(a,
                    I2pVisitDestination.parse(url)) == I2pController.StartRefusal.NONE, 15000, "Real foreground admission");
            I2pBrowsingDeviceTest.start(scenario, !Files.exists(root));
            I2pBrowsingDeviceTest.awaitReady(scenario, 10 * 60 * 1000L);
            final var original = new AtomicReference<I2pController.Preparation>();
            BoundedActivityAction.onActivity(scenario, a -> {
                original.set(I2pBrowsingDeviceTest.preparation(a));
                assertTrue(a.i2pRendererRoute(a.findViewById(R.id.activity_web_view)).isCurrent()); empty(a);
            });
            final var p = original.get(); final var identity = I2pLifetimeDeviceTest.boundedIdentity(key);
            if (beforeIdentity != null) assertArrayEquals(beforeIdentity, identity);
            emit(new JSONObject().put("phase", "awaiting-owned-writer-interruption").put("nonce", nonce)
                    .put("sdk", 36).put("abi", "x86_64").put("hardware", "ranchu").put("page_size", 4096)
                    .put("pid", p.workerIdentity.pid).put("uid", p.workerIdentity.uid).put("ticks", p.workerIdentity.startTicks));
            final long deadline = SystemClock.elapsedRealtime() + 90000;
            byte[] receipt = null;
            while (SystemClock.elapsedRealtime() < deadline) {
                if (Files.isRegularFile(proofFile)) {
                    final var candidate = I2pRouterState.read(proofFile, 4096);
                    if (candidate.length > 0 && candidate[candidate.length - 1] == '\n') { receipt = candidate; break; }
                }
                assertNull("No unrelated invalidation before controlled fault", I2pLifetimeDeviceTest.main(() -> p.owner.snapshot().cause));
                SystemClock.sleep(100);
            }
            assertNotNull("Actual opened/truncated upstream writer receipt", receipt);
            final var proof = new JSONObject(new String(receipt, java.nio.charset.StandardCharsets.UTF_8));
            assertEquals(13, proof.length()); assertEquals(nonce, proof.getString("nonce"));
            assertEquals(p.workerIdentity.pid, proof.getInt("pid")); assertEquals(Process.myUid(), proof.getInt("uid"));
            assertEquals(p.workerIdentity.startTicks, proof.getLong("ticks"));
            assertTrue(proof.getBoolean("writer_runnable_matched")); assertTrue(proof.getBoolean("original_write_stack"));
            final String relative = proof.getString("path");
            assertTrue(relative.matches("netDb/(r[A-Za-z0-9~\\-]/)?routerInfo-[A-Za-z0-9~+=\\-]{44}\\.dat"));
            final var interrupted = root.resolve(relative); assertEquals(interrupted, interrupted.toFile().getCanonicalFile().toPath());
            final int fd = proof.getInt("fd"); assertTrue(fd >= 0 && fd < 1024);
            final var actual = Os.lstat(interrupted.toString());
            final var opened = Os.stat("/proc/" + p.workerIdentity.pid + "/fd/" + fd);
            assertTrue(OsConstants.S_ISREG(actual.st_mode)); assertEquals(1, actual.st_nlink); assertEquals(0, actual.st_size);
            assertEquals(proof.getLong("device"), actual.st_dev); assertEquals(proof.getLong("inode"), actual.st_ino);
            assertEquals(actual.st_dev, opened.st_dev); assertEquals(actual.st_ino, opened.st_ino); assertEquals(0, opened.st_size);
            assertEquals(Process.myUid(), actual.st_uid); assertEquals(0, proof.getLong("size")); assertEquals(1, proof.getLong("links"));
            assertTrue(SystemClock.elapsedRealtime() >= proof.getLong("captured_elapsed_ms")
                    && SystemClock.elapsedRealtime() - proof.getLong("captured_elapsed_ms") < 8000);
            assertEquals(p.workerIdentity.startTicks, I2pProcessIdentity.read(p.workerIdentity.pid, Process.myUid()).startTicks);
            emit(new JSONObject().put("phase", "injecting-worker-loss").put("nonce", nonce));
            // Diagnostic only: production Stop never kills a remembered PID.
            // The original process/thread/FD is positively held and rechecked above.
            Process.sendSignal(p.workerIdentity.pid, 9);
            I2pBrowsingDeviceTest.awaitRetired(scenario);
            assertTrue(I2pProcessIdentity.retired(p.workerIdentity));
            assertTrue(I2pLifetimeDeviceTest.main(() -> p.binderDead.get() && p.processAbsent && p.namingReleased
                    && p.retiredWriter != null && p.renderers.isEmpty()));
            assertEquals(I2pGenerationOwner.Cause.PROCESS_LOST, I2pLifetimeDeviceTest.main(() -> p.owner.snapshot().cause));
            assertEquals(0, Os.lstat(interrupted.toString()).st_size);
            assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key));
            final var authority = authority(root);
            I2pBrowsingDeviceTest.start(scenario, false);
            final var replacement = I2pLifetimeDeviceTest.main(() -> (I2pController.Preparation)
                    I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
            assertNotSame(p, replacement); I2pBrowsingDeviceTest.awaitRetired(scenario);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertFalse(replacement.engineReadyObserved); assertNull(replacement.readyRoute);
                assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled()); empty(a);
                assertEquals("Unsafe saved-state reuse has a specific recovery explanation",
                        a.getString(R.string.i2p_visit_saved_state_unavailable),
                        ((TextView) a.findViewById(R.id.viewer_route_reason)).getText().toString());
            });
            assertEquals(0, Os.lstat(interrupted.toString()).st_size);
            final var after = authority(root); assertEquals(authority.keySet(), after.keySet());
            for (final var name : authority.keySet()) assertArrayEquals(name, authority.get(name), after.get(name));
            assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key));
            emit(new JSONObject().put("phase", "verified-retirement-and-read-only-refusal").put("nonce", nonce));
        }
    }
    private static Map<String, byte[]> authority(Path root) throws Exception {
        final var out = new LinkedHashMap<String, byte[]>();
        for (final var name : new String[]{"enrollment.intent", "enrollment-v1", "router.config", "router.keys.dat", "router.info",
                "keyBackup/privateEncryption.key", "keyBackup/publicEncryption.key", "keyBackup/privateSigning.key",
                "keyBackup/publicSigning.key", "clients.config", "hosts.txt"})
            out.put(name, I2pRouterState.read(root.resolve(name), 65536));
        return out;
    }
    private static void empty(I2pVisitActivity a) {
        assertEquals("0", ((TextView) a.findViewById(R.id.request_counter_value)).getText().toString());
        final android.webkit.WebView view = a.findViewById(R.id.activity_web_view);
        assertTrue(view == null || view.getUrl() == null || "about:blank".equals(view.getUrl()));
    }
    private static void emit(JSONObject value) { android.util.Log.i("PurlI2pWriteFaultTest", value.toString()); }
}
