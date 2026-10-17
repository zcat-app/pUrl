package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.content.Intent;
import android.os.Process;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.SettingsActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Actual finite aggregate byte fence through the ordinary installed authority. */
@IsolatedTorProbe
public final class I2pByteFenceDeviceTest {
    @Test public void actualAggregateBytesRetireOriginalWorkerAndPreparation() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit finite byte-fence check required", "true".equals(args.getString("purlI2pByteFence")));
        final var nonce = args.getString("purlI2pByteFenceNonce"); assertNotNull(nonce); assertTrue(nonce.matches("[a-f0-9]{32}"));
        assertEquals(36, android.os.Build.VERSION.SDK_INT); assertEquals("ranchu", android.os.Build.HARDWARE);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]); assertTrue(Process.is64Bit());
        assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE)); I2pRunAdmission.requireAvailable();
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        final var root = context.getNoBackupFilesDir().getCanonicalFile().toPath().resolve("i2p-router-v1");
        try (final var names = AndroidI2pNamingFiles.open(context)) {
            final var s = names.refresh();
            if (s.status == I2pNamingStore.Status.NEVER_INITIALIZED)
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED, names.commitAccepted(names.prepare(s, java.util.List.of())).status);
            else assertEquals(I2pNamingStore.Status.PRESENT, s.status);
        }
        final byte[] namesBefore;
        try (final var names = AndroidI2pNamingFiles.open(context)) { namesBefore = I2pNamingCodec.encode(names.refresh().snapshot); }
        final var oldJs = SharedPreferencesUtils.isAppUseJavascript(context); SharedPreferencesUtils.setAppUseJavascript(context, false);
        final var ack = context.getCodeCacheDir().getCanonicalFile().toPath().resolve("i2p-byte-" + nonce + ".ack");
        final String url = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";
        try {
            try (final ActivityScenario<I2pVisitActivity> warm = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url)); final var cleanup = BoundedActivityAction.finishBeforeClose(warm)) {
                BoundedActivityAction.onActivity(warm, a -> a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
                I2pBrowsingDeviceTest.await(warm, a -> I2pController.get().startRefusal(a, I2pVisitDestination.parse(url))
                        == I2pController.StartRefusal.NONE, 15000, "Actual warmup admission");
                I2pBrowsingDeviceTest.start(warm, !Files.exists(root)); I2pBrowsingDeviceTest.awaitReady(warm, 600000);
                I2pBrowsingDeviceTest.stop(warm); I2pBrowsingDeviceTest.awaitRetired(warm);
            }
            final var identity = I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat"));
            try (final ActivityScenario<SettingsActivity> settings = ActivityScenario.launch(new Intent(context, SettingsActivity.class));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(settings)) {
                BoundedActivityAction.onActivity(settings, a -> a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
                final var read = new AtomicReference<I2pNamingStore.Status>();
                I2pLifetimeDeviceTest.main(() -> { I2pController.get().readNamingAuthority(read::set); return null; });
                final long readUntil = SystemClock.elapsedRealtime() + 15000;
                while (read.get() == null && SystemClock.elapsedRealtime() < readUntil) SystemClock.sleep(50);
                assertEquals(I2pNamingStore.Status.PRESENT, read.get());
                final var prepared = new AtomicReference<I2pController.Preparation>();
                BoundedActivityAction.onActivity(settings, a -> {
                    assertEquals(I2pController.StartRefusal.NONE, I2pController.get().startRefusal(a, I2pVisitDestination.parse(url)));
                    prepared.set(I2pController.get().beginPreparation(a, ignored -> { }));
                });
                final var p = prepared.get(); final long until = SystemClock.elapsedRealtime() + 15000;
                while (!I2pLifetimeDeviceTest.main(() -> p.prepared) && SystemClock.elapsedRealtime() < until) SystemClock.sleep(50);
                assertTrue(I2pLifetimeDeviceTest.main(() -> p.prepared)); assertFalse(p.runRequested);
                android.util.Log.i("PurlI2pByteFenceTest", new JSONObject().put("phase", "prepared-byte-fence").put("nonce", nonce)
                        .put("pid", p.workerIdentity.pid).put("uid", p.workerIdentity.uid).put("ticks", p.workerIdentity.startTicks).toString());
                final long ackUntil = SystemClock.elapsedRealtime() + 30000;
                while (!Files.isRegularFile(ack) && SystemClock.elapsedRealtime() < ackUntil) SystemClock.sleep(50);
                assertEquals(nonce, Files.readString(ack));
                I2pLifetimeDeviceTest.main(() -> { I2pController.get().run(p, false); return null; });
                final long retiredUntil = SystemClock.elapsedRealtime() + 480000;
                while (SystemClock.elapsedRealtime() < retiredUntil) {
                    final var s = I2pLifetimeDeviceTest.main(() -> p.owner.snapshot());
                    assertNotEquals(I2pGenerationOwner.Retirement.BLOCKED, s.retirement);
                    if (s.retirement == I2pGenerationOwner.Retirement.COMPLETE) break;
                    SystemClock.sleep(100);
                }
                assertEquals(I2pGenerationOwner.Retirement.COMPLETE, I2pLifetimeDeviceTest.main(() -> p.owner.snapshot().retirement));
                assertEquals(I2pWireTerminalRecord.Reason.BYTE_LIMIT, I2pLifetimeDeviceTest.main(() -> p.owner.snapshot().wireTerminal));
                assertTrue(I2pProcessIdentity.retired(p.workerIdentity));
                assertTrue(I2pLifetimeDeviceTest.main(() -> p.binderDead.get() && p.processAbsent && p.retiredWriter != null && p.namingReleased && p.renderers.isEmpty()));
                assertFalse(p.engineReadyObserved); assertNull(p.readyRoute);
                assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(root.resolve("router.keys.dat")));
                try (final var names = AndroidI2pNamingFiles.open(context)) { assertArrayEquals(namesBefore, I2pNamingCodec.encode(names.refresh().snapshot)); }
            }
        } finally {
            try { I2pLifetimeDeviceTest.awaitControllerRetirement(null); }
            finally { SharedPreferencesUtils.setAppUseJavascript(context, oldJs); Files.deleteIfExists(ack); Files.deleteIfExists(ack.resolveSibling(ack.getFileName() + ".tmp")); }
        }
    }
}
