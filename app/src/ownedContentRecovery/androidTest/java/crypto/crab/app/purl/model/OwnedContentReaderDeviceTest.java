package crypto.crab.app.purl.model;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/** Exactly four synthetic observations. Run each in fresh owned diagnostic data, not an unordered suite.
 * Successful physical close only; no actual read-I/O/uncertain failed-close/worker/scan proof. */
@RunWith(AndroidJUnit4.class)
public final class OwnedContentReaderDeviceTest {
    @Test public void actualSealedReaderReturnsBoundedCopiedBytesAfterEofAndPhysicalClose() throws Exception {
        final var result = observe(12);
        assertEquals(65536 + 17, result[3]); assertEquals(1, result[7]);
        assertEquals(0, result[13]); assertEquals(0, result[14]); assertEquals(1, result[15]);
        assertEquals(82520, result[11]); assertEquals(0, result[12]);
    }
    @Test public void actualHeldReaderCancellationRetainsChargeUntilPhysicalClose() throws Exception {
        final var result = observe(13);
        assertEquals(4097, result[3]); assertEquals(0, result[7]);
        assertEquals(1, result[13]); assertEquals(0, result[14]); assertEquals(1, result[15]);
        assertEquals(82520, result[11]); assertEquals(0, result[12]);
    }
    @Test public void actualSameLengthMutationFailsFullDigestAndRetainsCharge() throws Exception {
        final var result = observe(14);
        assertEquals(4097, result[3]); assertEquals(0, result[7]);
        assertEquals(1, result[13]); assertEquals(0, result[14]); assertEquals(0, result[15]);
        assertEquals(result[4], result[11]); assertEquals(1, result[12]);
    }
    @Test public void actualNamedIdentityChangePinsUntilExplicitCloseAndRetainsCharge() throws Exception {
        final var result = observe(15);
        assertEquals(4097, result[3]); assertEquals(0, result[7]);
        assertEquals(1, result[13]); assertEquals(1, result[14]); assertEquals(0, result[15]);
        assertEquals(result[4], result[11]); assertEquals(1, result[12]);
    }
    private static long[] observe(int command) throws Exception {
        final var context = cell();
        assertEquals("Owned store requires the confined service process",
                OwnedContentFdGuardDiagnostic.mainProcessFactoryRefusal(context));
        try (final var connection = new Connection(context)) {
            final var input = Parcel.obtain(); final var output = Parcel.obtain();
            final long[] facts;
            try {
                assertTrue(connection.binder().transact(command, input, output, 0));
                assertFalse(output.hasFileDescriptors()); facts = output.createLongArray();
                assertNotNull(facts); assertEquals(20, facts.length); assertEquals(output.dataSize(), output.dataPosition());
            } finally { input.recycle(); output.recycle(); }
            assertEquals(command, facts[0]); assertTrue(facts[1] > 0); assertTrue(facts[2] > 0);
            assertNotEquals(Process.myPid(), facts[1]);
            assertEquals(82520 + facts[3] * (command == 15 ? 2 : 1), facts[4]);
            assertEquals(1, facts[5]); assertEquals(1, facts[6]); assertEquals(4, facts[8]);
            assertEquals(0, facts[9]); assertEquals(0, facts[10]);
            final var source = new byte[(int) facts[3]];
            for (int i = 0; i < source.length; i++) source[i] = (byte) ((i * 31 + (i >>> 8) + 17) & 255);
            final var digest = ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(source));
            for (int i = 0; i < 4; i++) assertEquals(digest.getLong(), facts[16 + i]);
            return facts;
        }
    }
    private static Context cell() throws Exception {
        assertEquals("36", InstrumentationRegistry.getArguments().getString("purlCompatibilityExpectedSdk"));
        assertEquals(36, android.os.Build.VERSION.SDK_INT); assertTrue(Process.is64Bit());
        assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        assertTrue(Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("x86_64"));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl.ownedrecovery", context.getPackageName());
        assertEquals(context.getPackageName(), android.app.Application.getProcessName());
        return context;
    }
    private static final class Connection implements ServiceConnection, AutoCloseable {
        private final Context context;
        private final CountDownLatch ready = new CountDownLatch(1);
        private IBinder endpoint;
        Connection(Context context) {
            this.context = context;
            assertTrue(context.bindService(new Intent().setComponent(new ComponentName(context,
                    "crypto.crab.app.purl.model.OwnedContentRecoveryFixtureService")), this, Context.BIND_AUTO_CREATE));
        }
        @Override public void onServiceConnected(ComponentName name, IBinder service) { endpoint = service; ready.countDown(); }
        @Override public void onServiceDisconnected(ComponentName name) { }
        IBinder binder() throws InterruptedException { assertTrue(ready.await(20, TimeUnit.SECONDS)); assertNotNull(endpoint); return endpoint; }
        @Override public void close() { context.unbindService(this); }
    }
}
