package crypto.crab.app.purl.model;

import android.os.Build;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Explicit original-endpoint reservation/cancel separation; excluded from ordinary suites. */
@IsolatedTorProbe @RunWith(AndroidJUnit4.class)
public class OwnedLibraryMemoryDeviceTest {
    private static Object field(Object owner,String name) throws Exception {
        final var f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
    }
    private static void awaitFile(Path file) throws Exception {
        final long end=SystemClock.elapsedRealtime()+30000;
        while(!Files.isRegularFile(file) && SystemClock.elapsedRealtime()<end)SystemClock.sleep(25);
        assertTrue("Original host handshake: "+file.getFileName(),Files.isRegularFile(file));assertTrue(Files.size(file)<16384);
    }
    private static <T> T call(java.util.concurrent.ExecutorService worker,java.util.concurrent.Callable<T> action) throws Exception {
        return worker.submit(action).get(35,TimeUnit.SECONDS);
    }
    @Test public void cancellationAfterOriginalReservationPreservesItsExactRetirementReceipt() throws Exception {
        final var arguments=InstrumentationRegistry.getArguments();
        assertEquals("true",arguments.getString("purlLibraryMemoryReceipt"));
        final String nonce=arguments.getString("purlLibraryMemoryNonce","");assertTrue(nonce.matches("[a-f0-9]{32}"));
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(Build.VERSION.SDK_INT==30 || Build.VERSION.SDK_INT==36);assertEquals("x86_64",Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());assertEquals(4096,android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        assertEquals("ranchu",Build.HARDWARE);
        final var directory=context.getCacheDir().toPath().resolve("p053-memory-receipt-"+nonce);Files.createDirectory(directory);
        final var worker=java.util.concurrent.Executors.newSingleThreadExecutor();
        OwnedLibraryClient client=null;OwnedLibraryClient.Memory memory=null;
        java.util.concurrent.Future<OwnedLibraryClient.Memory> pending=null;
        try {
            client=call(worker,()->new OwnedLibraryClient(context));final var original=client;
            final long baseline=call(worker,()->original.refresh().pending());
            final long storage=client.storagePid();
            final String stat=Files.readString(Path.of("/proc/"+storage+"/stat"));
            final long ticks=Long.parseLong(stat.substring(stat.lastIndexOf(')')+1).strip().split("\\s+")[19]);
            final var ready=new JSONObject().put("phase","ready").put("nonce",nonce).put("pid",storage)
                    .put("uid",android.os.Process.myUid()).put("ticks",ticks).put("mainPid",android.os.Process.myPid())
                    .put("sdk",Build.VERSION.SDK_INT).put("abi",Build.SUPPORTED_ABIS[0]).put("process64",true).put("pageSize",4096)
                    .put("hardware",Build.HARDWARE).put("directory",directory.toString());
            Files.writeString(directory.resolve("ready-staging"),ready.toString());
            Files.move(directory.resolve("ready-staging"),directory.resolve("ready"),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            android.util.Log.i("PurlMemoryReceipt053",ready.toString());
            awaitFile(directory.resolve("armed"));
            pending=worker.submit(()->original.reserveMemory(128L*1024));
            awaitFile(directory.resolve("held"));
            final var held=new JSONObject(Files.readString(directory.resolve("held")));assertEquals(nonce,held.getString("nonce"));
            assertEquals(128L*1024,held.getLong("capacity"));
            assertEquals(android.os.Process.myPid(),held.getLong("mainPid"));
            assertEquals("Structural reservations are not client-cancellable",0L,(long)field(original,"inFlight"));
            final long request=(long)field(original,"sequence");assertTrue(request>0);assertEquals(request,held.getLong("request"));
            original.cancelCurrent();
            final var cancellation=(java.util.concurrent.ThreadPoolExecutor)field(original,"cancellation");
            final long end=SystemClock.elapsedRealtime()+5000;
            while(cancellation.getQueue().remainingCapacity()==0 && SystemClock.elapsedRealtime()<end)SystemClock.sleep(10);
            assertTrue("Original cancel queue drains without another producer",cancellation.getQueue().remainingCapacity()>0);
            final var sentinel=new FutureTask<Boolean>(()->true);cancellation.execute(sentinel);assertTrue(sentinel.get(5,TimeUnit.SECONDS));
            // The original cancelCurrent was a no-op for this structural request. The
            // sentinel checks the real cancellation executor; it grants no quota release.
            Files.writeString(directory.resolve("release"),new JSONObject().put("nonce",nonce).put("request",request).toString());
            try {memory=pending.get(30,TimeUnit.SECONDS);}
            catch(java.util.concurrent.ExecutionException failed) {
                awaitFile(directory.resolve("detached"));
                android.util.Log.i("PurlMemoryReceipt053",new JSONObject().put("phase","receipt-refused").put("nonce",nonce)
                        .put("allocation",held.getLong("allocation")).put("request",request).put("error",failed.getCause().toString()).toString());
                throw failed;
            }
            assertEquals(held.getLong("allocation"),(long)field(memory,"id"));assertEquals(128L*1024,memory.maximum());
            assertEquals(baseline+128L*1024,original.status().pending());
            awaitFile(directory.resolve("detached"));
            final var exact=memory;
            call(worker,()->{exact.close();return null;});
            assertEquals(Boolean.TRUE,field(exact,"released"));
            assertEquals(1,((java.util.Map<?,?>)field(original,"memories")).size()); // Original base reservation only.
            assertEquals(baseline,call(worker,()->original.refresh().pending()).longValue());
            android.util.Log.i("PurlMemoryReceipt053",new JSONObject().put("phase","exact-memory-ended").put("nonce",nonce)
                    .put("allocation",held.getLong("allocation")).put("request",request).put("pendingRestored",true).toString());
        } finally {
            try {
                // Never synthesize a handle for an unreturned reservation or refund an unknown charge.
                if(client!=null) {
                    final var original=client;final var exact=memory;final var ownPending=pending;
                    call(worker,()->{
                        OwnedLibraryClient.Memory receipt=exact;
                        // This runs after the original reserve task on its same worker.
                        if(receipt==null && ownPending!=null) {
                            try{receipt=ownPending.get(1,TimeUnit.MILLISECONDS);}
                            catch(java.util.concurrent.ExecutionException noReceipt){/* No returned handle or refund authority. */}
                        }
                        if(receipt!=null)receipt.close();original.close();return null;
                    });
                }
            } finally {
                worker.shutdown();assertTrue(worker.awaitTermination(5,TimeUnit.SECONDS));
                for(final String name:new String[]{"ready-staging","ready","armed","held","release","detached"})Files.deleteIfExists(directory.resolve(name));
                Files.deleteIfExists(directory);
            }
        }
    }
}
