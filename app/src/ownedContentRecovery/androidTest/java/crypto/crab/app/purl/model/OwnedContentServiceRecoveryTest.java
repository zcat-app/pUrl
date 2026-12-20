package crypto.crab.app.purl.model;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.RemoteException;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;
import android.util.Base64;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.runner.RunWith;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.model.OwnedContentService.*;

/** Opt-in ordered stages: intentional main abort, same-live-service observation, service death, real reboot. */
@RunWith(AndroidJUnit4.class)
public class OwnedContentServiceRecoveryTest {
    /** One step per fresh instrumentation process, force-stopped by the archive runner between steps. */
    @Test public void archiveProfileStorageStep() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        final int step = Integer.parseInt(args.getString("purlArchiveStep"));
        final int sdk = android.os.Build.VERSION.SDK_INT;
        assertTrue(sdk == 30 || sdk == 36);
        assertEquals(Integer.toString(sdk), args.getString("purlCompatibilityExpectedSdk"));
        assertTrue(step >= 24 && step <= 33);
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl.ownedrecovery", context.getPackageName());
        assertEquals(context.getPackageName(), android.app.Application.getProcessName());
        assertMainBoundary(context);
        final long start = android.os.SystemClock.elapsedRealtime();
        try (final var connection = new Connection(context, OwnedContentRecoveryFixtureService.class.getName())) {
            final var binder = connection.binder();
            final long bind = android.os.SystemClock.elapsedRealtime() - start;
            final long[] result = fixture(binder, step);
            assertEquals(8, result.length);
            assertNotEquals(Process.myPid(), result[0]);
            assertEquals(step <= 25 ? 12 : step <= 30 ? 13 : 14, result[1]);
            assertEquals(step == 29 || step == 33 ? 1 : 0, result[7]);
            if (result[7] == 0) {
                assertEquals(step <= 25 ? 1 : 4, result[4]);
                assertEquals(step <= 25 ? 1048593L : step <= 30 ? 256L << 20 : 512L << 20, result[5]);
            }
            final var record = new Bundle();
            record.putString("stream", "ARCHIVE_STORAGE sdk=" + sdk + " step=" + step
                    + " pid=" + result[0] + " version=" + result[1] + " bindMs=" + bind
                    + " openMs=" + result[2] + " listMs=" + result[3] + " count=" + result[4]
                    + " kept=" + result[5] + " workMs=" + result[6] + " refused=" + result[7] + "\n");
            InstrumentationRegistry.getInstrumentation().sendStatus(2, record);
        }
        assertMainBoundary(context);
    }
    // Keep actual bindings and the client's Binder token reachable until the intentional main-process death.
    private static Connection armedConnection, armedObservation;
    private static Client armedClient;

    @Test public void armMainClientWithHeldWriterAndDie() throws Exception {
        final var context=cell();final String nonce=clientNonce();
        assertNull(InstrumentationRegistry.getArguments().getString("purlClientDeathArmed"));
        assertMainBoundary(context);
        armedConnection=new Connection(context,OwnedContentService.class.getName());
        armedClient=new Client(armedConnection.binder());final var initial=armedClient.open();
        assertEquals(OwnedContentJournal.CAPACITY,initial[4]);assertEquals(0,initial[5]);
        assertEquals(0,initial[6]);assertEquals(0,initial[7]);assertEquals(0,initial[8]);assertEquals(0,initial[9]);
        assertNotEquals(Process.myPid(),initial[3]);
        final long allocation=armedClient.call(body(BEGIN,8192))[10];
        armedClient.call(chunk(allocation,new byte[]{31,32,33}));
        final var status=armedClient.call(body(STATUS));
        assertEquals(OwnedContentJournal.CAPACITY+8192,status[4]);assertEquals(1,status[7]);assertEquals(0,status[8]);
        armedObservation=new Connection(context,OwnedContentRecoveryFixtureService.class.getName());
        final var owner=fixture(armedObservation.binder(),4);assertEquals(16,owner.length);
        assertEquals(status[3],owner[0]);assertEquals(1,owner[4]);assertEquals(allocation,owner[6]);
        assertTrue(owner[7]>0);assertTrue(owner[8]>0);assertEquals(8192,owner[9]);assertEquals(3,owner[10]);
        assertEquals(513,owner[11]);assertEquals(1,owner[12]);
        assertEquals(OwnedContentJournal.CAPACITY+8192,owner[13]);assertEquals(0,owner[14]);assertEquals(0,owner[15]);
        final var main=mainIdentity();assertEquals(main[2],owner[2]);assertEquals(main[3],owner[3]);
        Os.kill(Process.myPid(),0);Os.kill((int)owner[0],0);assertMainBoundary(context);
        final var receipt=new JSONObject();receipt.put("version",1);receipt.put("nonce",nonce);
        receipt.put("package",context.getPackageName());receipt.put("uid",Process.myUid());
        receipt.put("main",array(main));receipt.put("owner",array(owner));
        receipt.put("epoch",array(new long[]{armedClient.high,armedClient.low}));
        receipt.put("factoryRefused",true);receipt.put("mainPayloadFds",0);receipt.put("liveSignal0",true);
        final byte[] bytes=receipt.toString().getBytes(StandardCharsets.UTF_8);assertTrue(bytes.length<=2048);
        final String encoded=Base64.encodeToString(bytes,Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);
        assertTrue(encoded.length()<=3000);
        Log.i("PurlOwnedRecovery","CLIENT_ARMED "+encoded);
        final var bundle=new Bundle();bundle.putString("purlOwnedClientDeathArmed",encoded);
        InstrumentationRegistry.getInstrumentation().sendStatus(7,bundle);
        // Expected instrumentation abort. No finally-close/unbind, service kill, or cleanup request.
        Process.killProcess(Process.myPid());new CountDownLatch(1).await();
        throw new AssertionError("Intentional main-process kill returned");
    }

    @Test public void observeMainClientDeathWithSameLiveService() throws Exception {
        final var context=cell();final String nonce=clientNonce();
        final String encoded=InstrumentationRegistry.getArguments().getString("purlClientDeathArmed");
        assertNotNull("Pass only the actual armed receipt from the immediately preceding owned main abort",encoded);
        assertTrue(encoded.length()>0&&encoded.length()<=3000&&encoded.matches("[A-Za-z0-9_-]+"));
        final byte[] bytes=Base64.decode(encoded,Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);
        assertTrue(bytes.length<=2048);final var receipt=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        assertEquals(10,receipt.length());assertEquals(1,receipt.getInt("version"));assertEquals(nonce,receipt.getString("nonce"));
        assertEquals(context.getPackageName(),receipt.getString("package"));assertEquals(Process.myUid(),receipt.getInt("uid"));
        assertTrue(receipt.getBoolean("factoryRefused"));assertEquals(0,receipt.getInt("mainPayloadFds"));
        assertTrue(receipt.getBoolean("liveSignal0"));
        final var oldMain=vector(receipt.getJSONArray("main"),4);
        final var owner=vector(receipt.getJSONArray("owner"),16);final var oldEpoch=vector(receipt.getJSONArray("epoch"),2);
        final var main=mainIdentity();assertNotEquals(oldMain[0],main[0]);assertTrue(oldMain[0]>0&&oldMain[0]<=Integer.MAX_VALUE);
        assertTrue(oldMain[1]>0);assertEquals(oldMain[2],main[2]);assertEquals(oldMain[3],main[3]);
        assertTrue(owner[0]>0&&owner[0]<=Integer.MAX_VALUE);assertTrue(owner[1]>0);assertNotEquals(oldMain[0],owner[0]);
        assertEquals(main[2],owner[2]);assertEquals(main[3],owner[3]);assertEquals(1,owner[4]);assertTrue(owner[5]>0);
        assertTrue(owner[6]>0);assertTrue(owner[7]>0);assertTrue(owner[8]>0);assertEquals(8192,owner[9]);
        assertEquals(3,owner[10]);assertEquals(513,owner[11]);assertEquals(1,owner[12]);
        assertEquals(OwnedContentJournal.CAPACITY+8192,owner[13]);assertEquals(0,owner[14]);assertEquals(0,owner[15]);
        boolean absent=false;
        try{Os.kill((int)oldMain[0],0);}catch(ErrnoException observed){if(observed.errno!=OsConstants.ESRCH)throw observed;absent=true;}
        assertTrue("Require actual old main ESRCH; a deadline or instrumentation restart is not evidence",absent);
        requireServiceAlive(owner[0]);
        // Read-only observation precedes production OPEN: no recovered successor can substitute for the same owner.
        final var observation=new Connection(context,OwnedContentRecoveryFixtureService.class.getName());
        try {
            final var endpoint=observation.binder();long[] retired=null;
            final long deadline=android.os.SystemClock.elapsedRealtime()+15000;
            while(android.os.SystemClock.elapsedRealtime()<deadline){
                requireServiceAlive(owner[0]);final var actual=fixture(endpoint,4);assertEquals(16,actual.length);
                for(int i=0;i<4;i++)assertEquals("Unable to prove client-only death: service incarnation changed",owner[i],actual[i]);
                for(int i=6;i<=10;i++)assertEquals(owner[i],actual[i]);
                assertEquals(owner[13],actual[13]);assertEquals(0,actual[14]);assertEquals(0,actual[15]);
                assertTrue(actual[5]>=owner[5]);assertTrue(actual[4]==0||actual[4]==1);assertTrue(actual[12]==0||actual[12]==1);
                assertTrue(actual[11]==513||actual[11]==521);
                if(actual[4]==0&&actual[12]==0&&actual[11]==521){retired=actual;break;}
                Thread.sleep(25);
            }
            assertNotNull("No actual writer-FD closure and charged tombstone observed; elapsed time grants nothing",retired);
            assertMainBoundary(context);
            final var connection=new Connection(context,OwnedContentService.class.getName());
            try {
                final var client=new Client(connection.binder());final var status=client.open();
                assertEquals(owner[0],status[3]);assertEquals(OwnedContentJournal.CAPACITY+8192,status[4]);
                assertEquals(0,status[5]);assertEquals(0,status[6]);assertEquals(0,status[7]);assertEquals(1,status[8]);assertEquals(0,status[9]);
                assertTrue(client.high!=oldEpoch[0]||client.low!=oldEpoch[1]);
                assertNull(client.raw(client.sequence+1,body(FINISH,owner[6]),oldEpoch[0],oldEpoch[1]));
                final var swept=client.call(body(SWEEP_HIDDEN));assertEquals(OwnedContentJournal.CAPACITY,swept[4]);assertEquals(0,swept[8]);
                exerciseFreshBytes(client);assertEquals(0,client.call(body(CLEAN_CLOSE))[0]);assertMainBoundary(context);
                Log.i("PurlOwnedRecovery","CLIENT_OBSERVED oldMain="+Arrays.toString(oldMain)+" newMain="+Arrays.toString(main)
                        +" sameService="+Arrays.toString(retired)+" fdClosed=true actorsRetired=true chargedBeforeSweep=8192 newAdmission=true");
            }finally{connection.close();}
        }finally{observation.close();}
    }

    @Test public void boundedIpcCleanCloseAndActualFatalServiceDeathRecoverUsableStore() throws Exception {
        final var context=cell();assertMainBoundary(context); final var connection=new Connection(context,OwnedContentService.class.getName());
        final var client=new Client(connection.binder()); final var initial=client.open();
        assertNotEquals(Process.myPid(),initial[3]); assertEquals(OwnedContentJournal.CAPACITY,initial[4]);
        final var statusBody=body(STATUS);
        final var statusReply=client.call(statusBody);
        assertArrayEquals(statusReply,client.rawFlags(client.sequence,statusBody,client.high,client.low,2));
        assertNull(client.rawFlags(client.sequence+1,statusBody,client.high,client.low,32));
        assertArrayEquals(statusReply,client.raw(client.sequence,statusBody,client.high,client.low));
        final long id=client.call(body(BEGIN,32))[10];
        final var bytes=chunk(id,new byte[]{11,12,13}); final long sequence=client.sequence+1;
        final var first=client.call(bytes); final var duplicate=client.raw(sequence,bytes,client.high,client.low);
        assertArrayEquals(first,duplicate);
        assertNull(client.raw(sequence,chunk(id,new byte[]{14,15,16}),client.high,client.low));
        assertNull(client.raw(sequence+1,body(STATUS),client.high^1,client.low));
        assertNull(client.raw(sequence+1,new byte[MAX_BODY+1],client.high,client.low));
        final var pipes=ParcelFileDescriptor.createPipe();
        try {
            final var input=Parcel.obtain();final var output=Parcel.obtain();
            try{input.writeFileDescriptor(pipes[0].getFileDescriptor());assertFalse(connection.binder().transact(TRANSACTION,input,output,0));}
            finally{input.recycle();output.recycle();}
        }finally{pipes[0].close();pipes[1].close();}
        final var sealed=client.call(body(FINISH,id));assertEquals(OwnedContentJournal.CAPACITY+3,sealed[4]);
        assertEquals(0,sealed[7]); assertEquals(0,client.call(body(DELETE,id))[0]);
        assertEquals(0,client.call(body(CLEAN_CLOSE))[0]);
        final var reopened=client.open();assertEquals(OwnedContentJournal.CAPACITY,reopened[4]);
        assertEquals(0,client.call(body(CLEAN_CLOSE))[0]);
        client.open(); final long live=client.call(body(BEGIN,32))[10];client.call(chunk(live,new byte[]{1,2}));
        final long samePid=client.call(body(STATUS))[3];connection.close();
        boolean fenced=false;final long detachedDeadline=android.os.SystemClock.elapsedRealtime()+15000;
        while(android.os.SystemClock.elapsedRealtime()<detachedDeadline){
            final var response=client.raw(client.sequence+1,body(STATUS),client.high,client.low);
            if(response==null){fenced=true;break;}client.sequence++;Thread.sleep(25);
        }
        assertTrue("Require actual old binding refusal, not elapsed-time retirement",fenced);
        final var reboundConnection=new Connection(context,OwnedContentService.class.getName());
        final var rebound=new Client(reboundConnection.binder());final var reboundState=rebound.open();
        assertEquals(samePid,reboundState[3]);assertEquals(0,reboundState[7]);
        assertEquals(OwnedContentJournal.CAPACITY+32,reboundState[4]);assertEquals(1,reboundState[8]);
        assertNull(client.raw(client.sequence+1,body(FINISH,live),client.high,client.low));
        assertEquals(0,rebound.call(body(SWEEP_HIDDEN))[0]);assertEquals(0,rebound.call(body(CLEAN_CLOSE))[0]);
        reboundConnection.close();

        final var fixture=new Connection(context,OwnedContentRecoveryFixtureService.class.getName());
        final var fixtureBinder=fixture.binder();final long[] armed=fixture(fixtureBinder,1);
        assertEquals(OwnedContentJournal.CAPACITY+8192,armed[6]);assertEquals(6,armed[7]);assertEquals(1,armed[5]);
        final var died=new CountDownLatch(1);fixtureBinder.linkToDeath(died::countDown,0);
        boolean aborted=false;
        try{fixture(fixtureBinder,2);}catch(RemoteException expected){aborted=true;}
        assertTrue("Native fatal abort is an intentional aborted transaction, not a passing transaction",aborted);
        assertTrue(died.await(15,TimeUnit.SECONDS));fixture.close();
        final long deadline=android.os.SystemClock.elapsedRealtime()+15000;boolean absent=false;
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            try{Os.kill((int)armed[0],0);}catch(ErrnoException result){if(result.errno==OsConstants.ESRCH){absent=true;break;}throw result;}
            Thread.sleep(25);
        }
        assertTrue("Elapsed time is never retirement proof",absent);
        Log.i("PurlOwnedRecovery","observedFatalServiceDeath oldPid="+armed[0]+" errno="+OsConstants.ESRCH);
        final var recoveredConnection=new Connection(context,OwnedContentService.class.getName());
        final var recovered=new Client(recoveredConnection.binder()); final var status=recovered.open();
        assertNotEquals(armed[0],status[3]); assertEquals(OwnedContentJournal.CAPACITY,status[4]);
        assertEquals(6,status[5]);assertEquals(1,status[6]);assertEquals(0,status[7]);assertEquals(0,status[8]);assertEquals(0,status[9]);
        exerciseFreshBytes(recovered);
        final var observation=new Connection(context,OwnedContentRecoveryFixtureService.class.getName());
        final var after=fixture(observation.binder(),3);
        assertArrayEquals(Arrays.copyOfRange(armed,8,26),Arrays.copyOfRange(after,8,26));
        assertEquals(armed[1],after[1]);assertEquals(armed[2],after[2]);
        Log.i("PurlOwnedRecovery","retainedAfterServiceRecovery="+Arrays.toString(after));
        observation.close();recoveredConnection.close();
        // Preserve the proven-owned diagnostic package for root's real reboot stage. No main-process file authority.
    }
    @Test public void actualRebootPreservesRetainedBytesAndAdmitsNewQuarantine() throws Exception {
        final var context=cell();final String receipt=InstrumentationRegistry.getArguments().getString("purlPriorBootReceipt");
        assertNotNull("Root must pass the exact stage-1 receipt after an actual reboot",receipt);
        assertTrue(receipt.length()<2048);final var parts=receipt.replace("[","").replace("]","").split(",");
        assertEquals(26,parts.length);final var before=new long[26];for(int i=0;i<26;i++)before[i]=Long.parseLong(parts[i].trim());
        final var connection=new Connection(context,OwnedContentService.class.getName());final var client=new Client(connection.binder());
        final var status=client.open();assertEquals(OwnedContentJournal.CAPACITY,status[4]);assertEquals(6,status[5]);
        assertEquals(1,status[6]);assertEquals(0,status[7]);assertEquals(0,status[9]);exerciseFreshBytes(client);
        final var fixture=new Connection(context,OwnedContentRecoveryFixtureService.class.getName());final var after=fixture(fixture.binder(),3);
        assertTrue("A restart or reused PID cannot substitute for a different actual boot",before[1]!=after[1]||before[2]!=after[2]);
        assertArrayEquals(Arrays.copyOfRange(before,8,26),Arrays.copyOfRange(after,8,26));
        Log.i("PurlOwnedRecovery","retainedAfterKernelReboot="+Arrays.toString(after));fixture.close();connection.close();
    }
    @Test public void actualNonfatalDumpKeepsLowFilesAndAllowsCleanReopen() throws Exception {
        final var context=cell();final var mainBefore=OwnedContentFdGuardDiagnostic.snapshot();
        final var fixture=new Connection(context,OwnedContentRecoveryFixtureService.class.getName());
        try {
            final var endpoint=fixture.binder();final var cap=fixture(endpoint,5);assertCap(cap);
            final var armed=fixture(endpoint,7);assertEquals(5,armed.length);assertEquals(cap[0],armed[0]);
            assertTrue(armed[2]>=0&&armed[2]<1024);assertEquals(OwnedContentJournal.CAPACITY+8192,armed[3]);assertEquals(1,armed[4]);
            final var before=fixture(endpoint,4);assertEquals(16,before.length);
            assertEquals(armed[0],before[0]);assertTrue(before[1]>0);assertEquals(1,before[4]);
            assertEquals(armed[1],before[6]);assertEquals(8192,before[9]);assertEquals(3,before[10]);
            final var dump=nonfatalDump(endpoint,(int)armed[0],context.getPackageName()+":owned_content",before);
            assertArrayEquals(before,fixture(endpoint,4));
            assertArrayEquals(cap,fixture(endpoint,5));
            final var clean=fixture(endpoint,8);assertEquals(armed[0],clean[0]);
            assertEquals(OwnedContentJournal.CAPACITY,clean[1]);assertEquals(0,clean[2]);assertEquals(0,clean[3]);
            try(final var production=new Connection(context,OwnedContentService.class.getName())) {
                final var client=new Client(production.binder());assertEquals(armed[0],client.open()[3]);
                exerciseFreshBytes(client);client.call(body(CLEAN_CLOSE));
            }
            assertArrayEquals(mainBefore,OwnedContentFdGuardDiagnostic.snapshot());assertMainBoundary(context);
            Log.i("PurlOwnedRecovery","NONFATAL_DUMP pid="+armed[0]+" helperPid="+dump.helperPid
                    +" bytes="+dump.selected.getBytes(StandardCharsets.UTF_8).length
                    +" sha256="+hex(sha256(dump.selected.getBytes(StandardCharsets.UTF_8)))
                    +" originalHandlesClosed=true cleanReopen=true helperRetirementArgument=capped-domain-plus-pinned-source");
        }finally{fixture.close();}
    }
    @Test public void actualEmfileKeepsReservationUntilFatalOwnerRecovery() throws Exception {
        final var context=cell();final var fixture=new Connection(context,OwnedContentRecoveryFixtureService.class.getName());
        final var endpoint=fixture.binder();final var before=fixture(endpoint,5);assertCap(before);
        final var pressure=fixture(endpoint,6);assertEquals(6,pressure.length);assertTrue(pressure[0]>0);
        assertEquals(OwnedContentJournal.CAPACITY+4096,pressure[1]);assertEquals(0,pressure[2]);
        assertEquals(2,pressure[3]);assertEquals(1,pressure[4]);assertEquals(1,pressure[5]);
        final var death=new CountDownLatch(1);endpoint.linkToDeath(death::countDown,0);
        assertThrows(RemoteException.class,()->fixture(endpoint,2));assertTrue(death.await(15,TimeUnit.SECONDS));fixture.close();
        awaitAbsent(before[0]);
        try(final var recoveredConnection=new Connection(context,OwnedContentService.class.getName())) {
            final var recovered=new Client(recoveredConnection.binder());final var status=recovered.open();
            assertNotEquals(before[0],status[3]);assertEquals(OwnedContentJournal.CAPACITY,status[4]);
            assertEquals(0,status[7]);assertEquals(0,status[8]);assertEquals(0,status[9]);
            exerciseFreshBytes(recovered);recovered.call(body(CLEAN_CLOSE));
            Log.i("PurlOwnedRecovery","EMFILE_RECOVERED oldPid="+before[0]+" newPid="+status[3]+" chargedBeforeDeath=4096 newAdmission=true");
        }
    }
    @Test public void uncappedCleanNamespaceIsPreservedAndBlocked() throws Exception {
        final var context=cell();
        try(final var fixture=new Connection(context,OwnedContentRecoveryFixtureService.class.getName())) {
            final var observed=fixture(fixture.binder(),9);assertEquals(3,observed.length);
            assertEquals(OwnedContentJournal.CAPACITY,observed[1]);assertEquals(1,observed[2]);
        }
        // This isolated case deliberately leaves the namespace blocked. Root removes the owned diagnostic package.
    }
    @Test public void guardFailureBeforeFirstNamespaceRefusesAllFileAuthority() throws Exception {
        final var context=cell();
        try(final var fixture=new Connection(context,OwnedContentRecoveryFixtureService.class.getName())) {
            final var observed=fixture(fixture.binder(),10);assertEquals(3,observed.length);
            assertEquals(1,observed[1]);assertEquals(0,observed[2]);
        }
    }
    private static void assertCap(long[] cap) {
        assertEquals(8,cap.length);assertTrue(cap[0]>0);assertEquals(1024,cap[3]);assertEquals(1024,cap[4]);
        assertEquals(0,cap[5]);assertEquals(0,cap[6]);assertEquals(0,cap[7]);
    }
    private static void awaitAbsent(long pid)throws Exception {
        assertTrue(pid>0&&pid<=Integer.MAX_VALUE);final long end=android.os.SystemClock.elapsedRealtime()+15000;
        while(android.os.SystemClock.elapsedRealtime()<end) {
            try{Os.kill((int)pid,0);}catch(ErrnoException result){if(result.errno==OsConstants.ESRCH)return;throw result;}
            Thread.sleep(25);
        }
        throw new AssertionError("Actual old owner ESRCH missing");
    }
    private static String hex(byte[] bytes) {
        final var value=new StringBuilder();for(byte b:bytes)value.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return value.toString();
    }
    private static DumpObservation nonfatalDump(IBinder endpoint,int pid,String process,long[] before)throws Exception {
        assertTrue(pid>0);
        final String marker="DUMP_BEGIN "+UUID.randomUUID()+" owner="+pid;
        final long deadline=android.os.SystemClock.elapsedRealtime()+30000;
        DumpObservation last=new DumpObservation();
        try {
            Log.i("PurlOwnedRecovery",marker);
            assertArrayEquals(before,fixture(endpoint,11)); // Exactly one app-owned self-trigger.
            while(android.os.SystemClock.elapsedRealtime()<deadline) {
                last=observeDump(logSnapshot(deadline),marker,pid,process);
                if(last.complete())return last;
                Thread.sleep(100);
            }
            throw new AssertionError("Missing attributable nonfatal crash_dump PID/process/native backtrace; "+last.state());
        } catch(Exception|AssertionError failure) {
            reportDumpFailure(pid,last.selected.getBytes(StandardCharsets.UTF_8),failure);throw failure;
        }
    }
    private static String logSnapshot(long deadline)throws Exception {
        // A finite logcat snapshot, not a persistent reader or shell script. No quoting is interpreted.
        final var pipe=InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(
                "logcat -d -b main -b crash -v threadtime -t 2000 PurlOwnedRecovery:I crash_dump64:I DEBUG:F libc:F *:S");
        final var input=new ParcelFileDescriptor.AutoCloseInputStream(pipe);
        final var worker=java.util.concurrent.Executors.newSingleThreadExecutor();
        final var result=worker.submit(()->{
            final var bytes=new ByteArrayOutputStream();final var buffer=new byte[4096];int n;
            while((n=input.read(buffer))!=-1){
                if(n<=0||bytes.size()+n>512*1024)throw new IOException("Dump log output bound");
                bytes.write(buffer,0,n);
            }
            return new String(bytes.toByteArray(),StandardCharsets.UTF_8);
        });
        Throwable primary=null;
        try {
            final long remaining=deadline-android.os.SystemClock.elapsedRealtime();
            if(remaining<=0)throw new IOException("Dump log deadline");
            return result.get(Math.min(5000,remaining),TimeUnit.MILLISECONDS);
        }catch(Exception|AssertionError failure){primary=failure;throw failure;}
        finally {
            try {
                try { input.close(); }
                finally {
                    worker.shutdownNow();
                    assertTrue("Dump log reader did not retire; root must retire the owned cell",worker.awaitTermination(5,TimeUnit.SECONDS));
                }
            }catch(Exception|AssertionError cleanup){
                if(primary==null)throw cleanup;
                retainReportingFailure(primary,cleanup);
            }
        }
    }
    private static final class DumpObservation {
        int helperPid;boolean marker,request,target,command,signal,backtrace,frame,ambiguous;
        String selected="";
        boolean complete(){return marker&&request&&helperPid>0&&target&&command&&signal&&backtrace&&frame&&!ambiguous;}
        String state(){return "marker="+marker+" request="+request+" helper="+helperPid+" target="+target
                +" command="+command+" signal="+signal+" backtrace="+backtrace+" frame="+frame+" ambiguous="+ambiguous;}
    }
    private static DumpObservation observeDump(String raw,String marker,int owner,String process) {
        // Formats are pinned in Android16 crash_dump.cpp, tombstone_proto_to_text.cpp and utility.cpp.
        // Only fresh, attributable synthetic-owner/helper lines are retained or re-logged.
        final var out=new DumpObservation();final var selected=new StringBuilder();
        final var prefix=java.util.regex.Pattern.compile(
                "^\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d+\\s+(\\d+)\\s+(\\d+)\\s+[VDIWEF]\\s+([^:]+): ?(.*)$");
        for(final String line:raw.split("\\n")) {
            final var m=prefix.matcher(line);if(!m.matches())continue;
            final int logger=Integer.parseInt(m.group(1));final String tag=m.group(3).trim(),message=m.group(4);
            if(logger==Process.myPid()&&tag.equals("PurlOwnedRecovery")&&message.equals(marker)) {
                out.marker=true;selected.append(line).append('\n');continue;
            }
            if(!out.marker)continue;
            if(logger==owner&&(tag.equals("PurlOwnedRecovery")||tag.equals("libc"))) {
                selected.append(line).append('\n');
                if(tag.equals("PurlOwnedRecovery")&&message.equals("SELF_DUMP_REQUEST pid="+owner+" signal=35"))out.request=true;
            }
            if(tag.equals("crash_dump64")&&logger!=owner&&logger!=Process.myPid()
                    &&message.equals("performing dump of process "+owner+" (target tid = "+owner+")")) {
                if(out.helperPid!=0&&out.helperPid!=logger)out.ambiguous=true;
                else out.helperPid=logger;
                selected.append(line).append('\n');continue;
            }
            if(out.helperPid==0||logger!=out.helperPid||!tag.equals("DEBUG"))continue;
            selected.append(line).append('\n');
            if(message.equals("Cmdline: "+process))out.command=true;
            if(message.startsWith("pid: "+owner+", tid: "+owner+", name: ")
                    &&message.endsWith("  >>> "+process+" <<<"))out.target=true;
            if(message.startsWith("signal 35 (")&&message.contains(", code "))out.signal=true;
            if(message.equals("backtrace:"))out.backtrace=true;
            if(out.backtrace&&message.matches("\\s+#00 pc [0-9a-f]{16}  \\S.*"))out.frame=true;
        }
        out.selected=selected.toString();return out;
    }
    private static byte[] sha256(byte[] bytes) {
        try { return MessageDigest.getInstance("SHA-256").digest(bytes); }
        catch (NoSuchAlgorithmException failure) { throw new AssertionError("Required SHA-256 unavailable",failure); }
    }
    private static void reportDumpFailure(int pid,byte[] bytes,Throwable original) {
        // Reporting is secondary: preserve the exact original command/assertion failure even if
        // a logger, codec or digest fails. Emit its cause before attempting transcript processing.
        try {
            final String cause=original.toString();
            Log.e("PurlOwnedRecovery","DUMP_CAUSE pid="+pid+" cause="+cause.substring(0,Math.min(cause.length(),1024)));
        } catch (Throwable reportingFailure) { retainReportingFailure(original,reportingFailure); }
        try { recordDumpFailure(pid,bytes); }
        catch (Throwable reportingFailure) { retainReportingFailure(original,reportingFailure); }
    }
    private static void retainReportingFailure(Throwable original,Throwable reportingFailure) {
        try { original.addSuppressed(reportingFailure); }
        catch (Throwable ignored) { /* Diagnostic reporting must never replace the original failure. */ }
    }
    private static void recordDumpFailure(int pid,byte[] bytes) {
        // This transcript is the synthetic private test process only. At most16KiB of raw bytes
        // (head/tail) are preserved losslessly as numbered base64 chunks, not executable log text.
        Log.e("PurlOwnedRecovery","DUMP_FAILURE pid="+pid+" capturedBytes="+bytes.length);
        final int head=Math.min(bytes.length,8192),tailStart=Math.max(head,bytes.length-8192);
        for(int part=0;part<2;part++){
            final int start=part==0?0:tailStart,end=part==0?head:bytes.length;
            if(start==end)continue;
            final String encoded=Base64.encodeToString(Arrays.copyOfRange(bytes,start,end),Base64.NO_WRAP);
            for(int offset=0;offset<encoded.length();offset+=2400)
                Log.e("PurlOwnedRecovery","DUMP_BYTES pid="+pid+" part="+part+" range="+start+":"+end
                        +" base64Offset="+offset+" data="+encoded.substring(offset,Math.min(offset+2400,encoded.length())));
        }
        Log.e("PurlOwnedRecovery","DUMP_SHA256 pid="+pid+" sha256="+hex(sha256(bytes)));
    }
    private static String clientNonce(){
        final String nonce=InstrumentationRegistry.getArguments().getString("purlClientDeathNonce");
        assertNotNull(nonce);assertTrue(nonce.matches("[0-9a-f]{32}"));return nonce;
    }
    private static JSONArray array(long[] values){final var result=new JSONArray();for(long value:values)result.put(value);return result;}
    private static long[] vector(JSONArray value,int length)throws Exception{
        assertEquals(length,value.length());final var result=new long[length];for(int i=0;i<length;i++)result[i]=value.getLong(i);return result;
    }
    private static void requireServiceAlive(long pid)throws Exception{
        try{Os.kill((int)pid,0);}catch(ErrnoException failure){throw new AssertionError("Unable to prove client-only death: service did not stay alive",failure);}
    }
    private static void assertMainBoundary(Context context)throws Exception{
        assertEquals("Owned store requires the confined service process",
                OwnedContentFdGuardDiagnostic.mainProcessFactoryRefusal(context));
        final String prefix=new File(context.getNoBackupFilesDir(),"owned-content-v1").getCanonicalPath()+"/p-";
        int visited=0,payloads=0;
        try(final var paths=Files.newDirectoryStream(new File("/proc/self/fd").toPath())){
            for(final var path:paths){
                assertTrue("FD observation exceeds bound",++visited<=4096);final String target;
                try{target=Os.readlink(path.toString());}
                catch(ErrnoException failure){if(failure.errno==OsConstants.ENOENT)continue;throw failure;}
                assertTrue(target.length()<=4096);if(target.startsWith(prefix))payloads++;
            }
        }
        assertEquals("Main process must hold no owned payload descriptor",0,payloads);
        Log.i("PurlOwnedRecovery","mainFactoryRefused=true mainPayloadFds=0 pid="+Process.myPid());
    }
    private static long[] mainIdentity()throws Exception{
        final String bootText=new String(proc("/proc/sys/kernel/random/boot_id",64),StandardCharsets.US_ASCII).trim();
        final var boot=UUID.fromString(bootText);assertEquals(boot.toString(),bootText);assertEquals(4,boot.version());assertEquals(2,boot.variant());
        final String stat=new String(proc("/proc/self/stat",8192),StandardCharsets.US_ASCII).trim();
        final int opening=stat.indexOf('('),closing=stat.lastIndexOf(") ");assertTrue(opening>=2&&closing>opening);
        assertEquals(Process.myPid(),Long.parseLong(stat.substring(0,opening).trim()));
        final long ticks=Long.parseLong(stat.substring(closing+2).split(" +")[19]);assertTrue(ticks>0);
        return new long[]{Process.myPid(),ticks,boot.getMostSignificantBits(),boot.getLeastSignificantBits()};
    }
    private static byte[] proc(String path,int maximum)throws IOException{
        try(final var input=new FileInputStream(path)){
            final var bytes=new byte[maximum+1];int count=0;
            while(count<bytes.length){final int n=input.read(bytes,count,bytes.length-count);if(n<0)break;if(n==0)throw new IOException("Unknown proc read");count+=n;}
            if(count==0||count>maximum)throw new IOException("Unknown proc bound");return Arrays.copyOf(bytes,count);
        }
    }
    private static void exerciseFreshBytes(Client client)throws Exception{
        final long id=client.call(body(BEGIN,8))[10];assertTrue(id>0);
        assertEquals(0,client.call(chunk(id,new byte[]{21,22}))[0]);assertEquals(0,client.call(body(FINISH,id))[0]);
        assertEquals(0,client.call(body(DELETE,id))[0]);
    }
    private static Context cell(){
        if(android.os.Build.VERSION.SDK_INT<28)throw new AssertionError("Current-Android diagnostic only");
        assertEquals("36",InstrumentationRegistry.getArguments().getString("purlCompatibilityExpectedSdk"));
        assertEquals(36,android.os.Build.VERSION.SDK_INT);assertTrue(Process.is64Bit());
        assertEquals(4096,Os.sysconf(OsConstants._SC_PAGESIZE));
        assertTrue(Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("x86_64"));
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl.ownedrecovery",context.getPackageName());
        assertEquals(context.getPackageName(),android.app.Application.getProcessName());
        assertFalse(OwnedContentService.isStorageProcess(context));return context;
    }
    private static byte[] body(int command,long... values)throws Exception{
        final var bytes=new ByteArrayOutputStream();final var out=new DataOutputStream(bytes);out.writeInt(command);
        for(long value:values)out.writeLong(value);return bytes.toByteArray();
    }
    private static byte[] chunk(long id,byte[] data)throws Exception{
        final var bytes=new ByteArrayOutputStream();bytes.write(body(WRITE,id));bytes.write(data);return bytes.toByteArray();
    }
    private static long[] fixture(IBinder binder,int code)throws RemoteException{
        final var in=Parcel.obtain();final var out=Parcel.obtain();
        try{assertTrue(binder.transact(code,in,out,0));final var result=out.createLongArray();assertNotNull(result);return result;}
        finally{in.recycle();out.recycle();}
    }
    private static final class Client{
        final IBinder endpoint,token=new Binder();long high,low,sequence;
        Client(IBinder endpoint){this.endpoint=endpoint;}
        long[] open()throws Exception{final var result=raw(0,body(OPEN),0,0);assertNotNull(result);assertEquals(0,result[0]);high=result[1];low=result[2];sequence=result[11];return result;}
        long[] call(byte[] body)throws Exception{final var result=raw(++sequence,body,high,low);assertNotNull(result);assertEquals(0,result[0]);return result;}
        long[] raw(long sequence,byte[] body,long hi,long lo)throws RemoteException{
            return rawFlags(sequence,body,hi,lo,0);
        }
        long[] rawFlags(long sequence,byte[] body,long hi,long lo,int flags)throws RemoteException{
            final var in=Parcel.obtain();final var out=Parcel.obtain();
            try{in.writeInt(MAGIC);in.writeInt(1);in.writeStrongBinder(token);in.writeLong(hi);in.writeLong(lo);in.writeLong(sequence);in.writeByteArray(body);
                if(!endpoint.transact(TRANSACTION,in,out,flags))return null;return out.createLongArray();}
            finally{in.recycle();out.recycle();}
        }
    }
    private static final class Connection implements ServiceConnection,AutoCloseable{
        final Context context;final CountDownLatch ready=new CountDownLatch(1);IBinder endpoint;
        Connection(Context context,String name){this.context=context;assertTrue(context.bindService(new Intent().setComponent(new ComponentName(context,name)),this,Context.BIND_AUTO_CREATE));}
        @Override public void onServiceConnected(ComponentName name,IBinder service){endpoint=service;ready.countDown();}
        @Override public void onServiceDisconnected(ComponentName name){}
        IBinder binder()throws InterruptedException{assertTrue(ready.await(20,TimeUnit.SECONDS));assertNotNull(endpoint);return endpoint;}
        @Override public void close(){context.unbindService(this);}
    }
}
