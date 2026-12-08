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

/** Existing disposable recovery family only; each method requires its own fresh owned installation.
 * Actual Android storage component proof, not Go/JNI transport, scanning or external retirement. */
@RunWith(AndroidJUnit4.class)
public final class OwnedInboundStorageDeviceTest {
    @Test public void originalPreparedStorageReceiptDrainAndExplicitAbortRetainCharge() throws Exception {
        final var context=cell();
        try(final var storage=new Link(context,new ComponentName(context,OwnedContentRecoveryFixtureService.class))) {
            final var setup=command(storage.remote,17,5);
            final long initial=OwnedContentJournal.INBOUND_CAPACITY+OwnedContentLedger.INBOUND_CONTROL_BYTES+OwnedContentLedger.INBOUND_STORAGE_FIXED_BYTES;
            assertTrue(setup[0]>0);assertTrue(setup[1]>0);assertNotEquals(setup[0],setup[1]);assertNotEquals(Process.myPid(),setup[0]);
            assertNotEquals(Process.myPid(),setup[1]);assertEquals(initial,setup[2]);assertEquals(0,setup[3]);assertEquals(1,setup[4]);
            try(final var transfer=new Link(context,new ComponentName(context,"crypto.crab.app.purl.live.OwnedInboundStorageFixtureService"))) {
                final var written=command(transfer.remote,1,5);assertEquals(setup[1],written[0]);assertEquals(32769,written[1]);
                assertEquals(10,written[2]);assertEquals(1,written[3]);assertEquals(1,written[4]);
                final var receipt=command(storage.remote,18,11);
                assertEquals(setup[0],receipt[0]);assertEquals(setup[1],receipt[1]);assertTrue(receipt[2]>0);assertTrue(receipt[3]>0);
                assertEquals(1,receipt[4]);assertEquals(32769,receipt[5]);
                final long charged=initial+32769+2L*2*32768+1024*2;
                assertEquals(charged,receipt[6]);assertEquals(0,receipt[7]);assertEquals(1,receipt[8]);assertEquals(1,receipt[9]);assertEquals(1,receipt[10]);
                final var aborted=command(transfer.remote,2,5);assertEquals(setup[1],aborted[0]);assertEquals(32769,aborted[1]);
                assertEquals(0,aborted[2]);assertEquals(1,aborted[3]);assertEquals(0,aborted[4]);
                final var retained=command(storage.remote,20,6);assertEquals(setup[0],retained[0]);assertEquals(setup[1],retained[1]);
                assertEquals(charged,retained[2]);assertEquals(0,retained[3]);assertEquals(1,retained[4]);assertEquals(1,retained[5]);
                Os.kill((int)setup[0],0);Os.kill((int)setup[1],0);
                awaitOriginalRoleCapture(org.junit.runner.Description.createTestDescription(OwnedInboundStorageDeviceTest.class,
                        "originalPreparedStorageReceiptDrainAndExplicitAbortRetainCharge"));
            }
        }
    }
    @Test public void actualAndroidReconcileAndHeldFinishFenceRefuseBeforeReceipt() throws Exception {
        final var context=cell();
        try(final var storage=new Link(context,new ComponentName(context,OwnedContentRecoveryFixtureService.class))) {
            final var refused=command(storage.remote,19,6);assertTrue(refused[0]>0);assertNotEquals(Process.myPid(),refused[0]);
            assertEquals(3,refused[1]);assertEquals(OwnedContentJournal.INBOUND_CAPACITY,refused[2]);
            assertEquals(0,refused[3]);assertEquals(0,refused[4]);assertEquals(1,refused[5]);
            final var setup=command(storage.remote,21,5);assertEquals(refused[0],setup[0]);assertNotEquals(setup[0],setup[1]);
            final long initial=OwnedContentJournal.INBOUND_CAPACITY+OwnedContentLedger.INBOUND_CONTROL_BYTES+OwnedContentLedger.INBOUND_STORAGE_FIXED_BYTES;
            assertEquals(initial,setup[2]);assertEquals(0,setup[3]);assertEquals(1,setup[4]);
            try(final var transfer=new Link(context,new ComponentName(context,"crypto.crab.app.purl.live.OwnedInboundStorageFixtureService"))) {
                final var driver=new java.util.concurrent.FutureTask<long[]>(() -> command(transfer.remote,3,5));
                final var thread=new Thread(driver,"fixed-held-storage-finish");thread.start();
                try {
                    final var fenced=command(storage.remote,22,4);assertEquals(setup[0],fenced[0]);
                    assertEquals(1,fenced[1]);assertEquals(1,fenced[2]);assertEquals(1,fenced[3]);
                    final var denied=driver.get(10,TimeUnit.SECONDS);assertEquals(setup[1],denied[0]);assertEquals(32769,denied[1]);
                    assertEquals(1,denied[2]);assertEquals(1,denied[3]);assertEquals(1,denied[4]);
                    final var retained=command(storage.remote,20,6);
                    assertEquals(setup[0],retained[0]);assertEquals(setup[1],retained[1]);
                    assertEquals(initial+32769+2L*2*32768+1024*2,retained[2]);
                    assertEquals(0,retained[3]);assertEquals(1,retained[4]);assertEquals(1,retained[5]);
                    Os.kill((int)setup[0],0);Os.kill((int)setup[1],0);
                    awaitOriginalRoleCapture(org.junit.runner.Description.createTestDescription(OwnedInboundStorageDeviceTest.class,
                            "actualAndroidReconcileAndHeldFinishFenceRefuseBeforeReceipt"));
                } finally {thread.join(10000);assertFalse("Fixed driver naturally retired",thread.isAlive());}
            }
        }
    }
    @Test public void originalDirectFileV1NativeBytesReachOriginalPhysicalStorage() throws Exception {
        final var context=cell();
        final String nonce=InstrumentationRegistry.getArguments().getString("purlBeforeFinishNonce");
        assertNotNull(nonce);assertTrue(nonce.matches("[a-f0-9]{32}"));
        final var directory=new java.io.File(context.getFilesDir(),"purl-receive-code-"+nonce);
        assertTrue("Fresh private one-code namespace",directory.mkdir());
        final var ready=new java.io.File(directory,"ready");final var code=new java.io.File(directory,"code");
        final var senderAck=new java.io.File(directory,"sender-ack");
        try(final var storage=new Link(context,new ComponentName(context,OwnedContentRecoveryFixtureService.class))) {
            final var setup=command(storage.remote,23,5);
            final long initial=OwnedContentJournal.INBOUND_CAPACITY+OwnedContentLedger.INBOUND_CONTROL_BYTES+OwnedContentLedger.INBOUND_STORAGE_FIXED_BYTES;
            assertTrue(setup[0]>0);assertTrue(setup[1]>0);assertNotEquals(setup[0],setup[1]);
            assertNotEquals(Process.myPid(),setup[0]);assertNotEquals(Process.myPid(),setup[1]);
            assertEquals(initial,setup[2]);assertEquals(0,setup[3]);assertEquals(1,setup[4]);
            final String identity=nonce+":originalDirectFileV1NativeBytesReachOriginalPhysicalStorage";
            try(final var output=new java.io.FileOutputStream(ready)) {
                output.write(("P051_RECEIVE_CODE_READY_V1:"+identity+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                output.getFD().sync();
            }
            long deadline=android.os.SystemClock.elapsedRealtime()+65000;
            while(!code.exists() && android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(25);
            assertTrue("One private code supplied",code.isFile());
            try(final var transfer=new Link(context,new ComponentName(context,"crypto.crab.app.purl.live.OwnedInboundStorageFixtureService"))) {
                final var data=Parcel.obtain();final var reply=Parcel.obtain();final long[] nativeReceipt;
                try {
                    data.writeString(nonce);assertTrue(transfer.remote.transact(4,data,reply,0));
                    assertFalse(reply.hasFileDescriptors());
                    assertTrue("Bounded fixed reply header",reply.dataSize()>=4 && reply.dataSize()<=256);
                    final int header=reply.readInt();reply.setDataPosition(0);
                    if(header<0)reply.readException(); // Binder exception is failure, never a ten-long storage/transport receipt.
                    assertEquals(84,reply.dataSize());
                    nativeReceipt=reply.createLongArray();assertNotNull(nativeReceipt);assertEquals(10,nativeReceipt.length);assertEquals(0,reply.dataAvail());
                } finally {data.recycle();reply.recycle();}
                assertFalse("Code consumed once",code.exists());
                assertEquals(setup[1],nativeReceipt[0]);assertTrue(nativeReceipt[1]>0);assertEquals(1,nativeReceipt[2]);
                assertTrue(nativeReceipt[3]>0);assertTrue(nativeReceipt[4]>0);assertEquals(32769,nativeReceipt[5]);
                for(int i=6;i<10;i++)assertEquals(1,nativeReceipt[i]);
                final var physical=command(storage.remote,18,11);
                assertEquals(setup[0],physical[0]);assertEquals(setup[1],physical[1]);
                assertEquals(nativeReceipt[4],physical[2]);assertEquals(nativeReceipt[3],physical[3]);
                assertEquals(nativeReceipt[2],physical[4]);assertEquals(32769,physical[5]);
                assertEquals(initial+32769+2L*65536+2048,physical[6]);
                assertEquals(0,physical[7]);assertEquals(1,physical[8]);assertEquals(1,physical[9]);assertEquals(1,physical[10]);
                // Sender's authenticated ACK is an independent fact, delivered only after its own core/socket retirement.
                deadline=android.os.SystemClock.elapsedRealtime()+15000;
                while(!senderAck.exists() && android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(25);
                assertTrue(senderAck.isFile());assertTrue(senderAck.length()>0 && senderAck.length()<=80);assertEquals("P051_SENDER_ACK_RETIRED_V1:"+nonce+"\n",
                        java.nio.file.Files.readString(senderAck.toPath(),java.nio.charset.StandardCharsets.US_ASCII));
                assertTrue(senderAck.delete());Os.kill((int)setup[0],0);Os.kill((int)setup[1],0);
                awaitOriginalRoleCapture(org.junit.runner.Description.createTestDescription(OwnedInboundStorageDeviceTest.class,
                        "originalDirectFileV1NativeBytesReachOriginalPhysicalStorage"));
            }
        } finally {
            // Only this invocation's private control metadata. This deletes no pending storage or quota.
            for(String name:new String[]{"code.pending","code","sender-ack.pending","sender-ack","ready"}) {
                final var leaf=new java.io.File(directory,name);if(leaf.exists())assertTrue(leaf.delete());
            }
            assertTrue(directory.delete());
        }
    }

    private static Context cell() throws Exception {
        assertEquals("36",InstrumentationRegistry.getArguments().getString("purlCompatibilityExpectedSdk"));
        assertEquals(36,android.os.Build.VERSION.SDK_INT);assertTrue(Process.is64Bit());assertEquals(4096,Os.sysconf(OsConstants._SC_PAGESIZE));
        assertTrue(Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("x86_64"));
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();assertEquals("crypto.crab.app.purl.ownedrecovery",context.getPackageName());
        assertFalse(OwnedContentService.isStorageProcess(context));return context;
    }
    private static long[] command(IBinder remote,int code,int count) throws Exception {
        final var data=Parcel.obtain();final var reply=Parcel.obtain();
        try {assertTrue(remote.transact(code,data,reply,0));assertFalse(reply.hasFileDescriptors());assertEquals(4+8*count,reply.dataSize());
            final var value=reply.createLongArray();assertNotNull(value);assertEquals(count,value.length);assertEquals(0,reply.dataAvail());return value;
        } finally {data.recycle();reply.recycle();}
    }
    private static final class Link implements AutoCloseable,ServiceConnection {
        final Context context;final ComponentName component;final CountDownLatch connected=new CountDownLatch(1);IBinder remote;boolean bound;
        Link(Context context,ComponentName component) throws Exception {this.context=context;this.component=component;
            bound=context.bindService(new Intent().setComponent(component),this,Context.BIND_AUTO_CREATE);assertTrue(bound);
            assertTrue(connected.await(20,TimeUnit.SECONDS));assertNotNull(remote);}
        @Override public void onServiceConnected(ComponentName name,IBinder endpoint){assertEquals(component,name);remote=endpoint;connected.countDown();}
        @Override public void onServiceDisconnected(ComponentName name){}
        @Override public void close(){if(bound){context.unbindService(this);bound=false;}}
    }
    private static void awaitOriginalRoleCapture(org.junit.runner.Description description) throws Exception {
        final var args=InstrumentationRegistry.getArguments();
        final String nonce=args.getString("purlBeforeFinishNonce"), selected=args.getString("class");
        assertNotNull(nonce);assertTrue(nonce.matches("[a-f0-9]{32}"));
        assertEquals("crypto.crab.app.purl.model.OwnedInboundStorageDeviceTest#"+description.getMethodName(),selected);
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
