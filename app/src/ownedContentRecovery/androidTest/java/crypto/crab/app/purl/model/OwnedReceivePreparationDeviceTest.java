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
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

/** Existing disposable recovery family only. No payload, positive sink or retirement grant.
 * Host must use fresh data and retain package/Cell/resource/health/cleanup protections. */
@RunWith(AndroidJUnit4.class)
public final class OwnedReceivePreparationDeviceTest {
    @Test public void actualIncomingOriginalWorkspaceIsWitnessedAndCancellationRetainsCharge() throws Exception {
        assertEquals("36",InstrumentationRegistry.getArguments().getString("purlCompatibilityExpectedSdk"));
        assertEquals(36,android.os.Build.VERSION.SDK_INT);assertTrue(Process.is64Bit());
        assertEquals(4096,Os.sysconf(OsConstants._SC_PAGESIZE));
        assertTrue(Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("x86_64"));
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl.ownedrecovery",context.getPackageName());
        assertFalse(OwnedContentService.isStorageProcess(context));
        final var component=new ComponentName(context,OwnedContentRecoveryFixtureService.class);
        final var ready=new CountDownLatch(1);final IBinder[] remote={null};
        final var connection=new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name,IBinder endpoint) {
                assertEquals(component,name);remote[0]=endpoint;ready.countDown();
            }
            @Override public void onServiceDisconnected(ComponentName name) { }
        };
        boolean bound=false;
        try {
            bound=context.bindService(new Intent().setComponent(component),connection,Context.BIND_AUTO_CREATE);
            assertTrue(bound);assertTrue(ready.await(20,TimeUnit.SECONDS));assertNotNull(remote[0]);
            final var data=Parcel.obtain();final var reply=Parcel.obtain();
            try {
                assertTrue(remote[0].transact(16,data,reply,0));assertFalse(reply.hasFileDescriptors());
                assertEquals(92,reply.dataSize());final var facts=reply.createLongArray();
                assertNotNull(facts);assertEquals(11,facts.length);assertEquals(0,reply.dataAvail());
                assertTrue(facts[0]>0);assertTrue(facts[1]>0);assertNotEquals(Process.myPid(),facts[0]);
                assertNotEquals(Process.myPid(),facts[1]);assertNotEquals(facts[0],facts[1]);
                assertTrue(facts[2]>0);assertTrue(facts[3]>0);assertEquals(1,facts[4]);
                assertEquals(OwnedContentJournal.INBOUND_CAPACITY+OwnedContentLedger.INBOUND_CONTROL_BYTES,facts[5]);
                assertEquals(0,facts[6]);assertEquals(1,facts[7]);assertEquals(1,facts[8]);assertEquals(1,facts[9]);assertEquals(0,facts[10]);
                // Same-UID positive process observations are constituents only; no retirement assertion.
                Os.kill((int)facts[0],0);Os.kill((int)facts[1],0);
                // Hold both actual Service roles bound until the existing host captures them.
                // This handshake conveys no identity, test result or retirement authority.
                awaitOriginalRoleCapture(org.junit.runner.Description.createTestDescription(
                        OwnedReceivePreparationDeviceTest.class,
                        "actualIncomingOriginalWorkspaceIsWitnessedAndCancellationRetainsCharge"));
            } finally {data.recycle();reply.recycle();}
        } finally {if(bound)context.unbindService(connection);}
    }
    private static void awaitOriginalRoleCapture(org.junit.runner.Description description) throws Exception {
        final var args=InstrumentationRegistry.getArguments();
        final String nonce=args.getString("purlBeforeFinishNonce"), selected=args.getString("class");
        assertNotNull(nonce);assertTrue(nonce.matches("[a-f0-9]{32}"));
        assertEquals("crypto.crab.app.purl.model.OwnedReceivePreparationDeviceTest#"+description.getMethodName(),selected);
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var directory=new java.io.File(context.getFilesDir(),"purl-before-finish-"+nonce);
        assertTrue("Fresh synchronization namespace",directory.mkdir());
        final var ready=new java.io.File(directory,"ready");
        final var ack=new java.io.File(directory,"ack");
        final var pending=new java.io.File(directory,"ready.pending");
        final String identity=nonce+":"+selected;
        try {
            assertTrue(pending.createNewFile());
            try(final var output=new java.io.FileOutputStream(pending)) {
                output.write(("P051_READY_V1:"+identity+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));output.getFD().sync();
            }
            assertTrue("Atomic complete readiness publication",pending.renameTo(ready));
            final long deadline=android.os.SystemClock.elapsedRealtime()+45000;
            while(android.os.SystemClock.elapsedRealtime()<deadline) {
                if(ack.exists()) {
                    assertTrue(OsConstants.S_ISREG(Os.lstat(ack.getPath()).st_mode));
                    assertEquals(new java.io.File(directory.getCanonicalFile(),"ack").getPath(),ack.getCanonicalPath());
                    assertTrue(ack.length()>0 && ack.length()<=256);
                    try(final var input=new java.io.FileInputStream(ack)) {
                        byte[] bytes=new byte[257];int count=0,value;
                        while(count<bytes.length && (value=input.read())!=-1) bytes[count++]=(byte)value;
                        assertEquals("P051_ACK_V1:"+identity+"\n",new String(bytes,0,count,java.nio.charset.StandardCharsets.US_ASCII));
                    }
                    return;
                }
                android.os.SystemClock.sleep(50);
            }
            fail("Bounded before-finish host acknowledgment missing");
        } finally {
            if(pending.exists()) assertTrue(pending.delete());
            if(ack.exists()) assertTrue(ack.delete());
            if(ready.exists()) assertTrue(ready.delete());
            assertTrue(directory.delete());
        }
    }
}
