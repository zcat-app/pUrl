package crypto.crab.app.purl.live;

import android.content.Context;
import android.os.Looper;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import deliverycore.ReceiveEvents;
import deliverycore.ReceiveOffer;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.security.MessageDigest;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Excluded real file-v1 driver; byte producers are the original Go operation only. */
final class OwnedReceiveProtocolFixture {
    private OwnedReceiveProtocolFixture() { }
    private static void require(boolean value) throws IOException {
        if (!value) throw new IOException("Original Direct Receive diagnostic refused");
    }
    private static Field field(Class<?> type,String name) throws Exception {
        final var result=type.getDeclaredField(name);result.setAccessible(true);return result;
    }
    /** Only fixed boundary numbers cross the excluded Binder; never an original throwable message. */
    static final class Refusal extends IOException {
        final int stage; Refusal(int stage) {super("Fixed original Receive boundary");this.stage=stage;}
    }
    static long[] run(Context context, OwnedInboundStorageAdapter storage, Object coordinator, String nonce) throws Exception {
        int stage=1;
        try {
        require("crypto.crab.app.purl.ownedrecovery".equals(context.getPackageName())
                && OwnedTransferService.isTransferProcess(context) && Looper.myLooper()!=Looper.getMainLooper()
                && nonce!=null && nonce.matches("[a-f0-9]{32}"));
        stage=2;
        final var client=storage.originalClient;
        require(client!=null && client==field(coordinator.getClass(),"client").get(coordinator)
                && client.routeMode()==0 && client.routeGeneration()==storage.job.generation
                && "wss://relay.magic-wormhole.io:443/v1".equals(client.mailboxURL())
                && "transit.magic-wormhole.io:4001".equals(client.relayAddress())
                && field(coordinator.getClass(),"operation").get(coordinator)==null
                && field(coordinator.getClass(),"source").get(coordinator)==null);
        stage=3;
        final var directory=new File(context.getFilesDir(),"purl-receive-code-"+nonce);
        final var handoff=new File(directory,"code");
        require(directory.isDirectory() && OsConstants.S_ISREG(Os.lstat(handoff.getPath()).st_mode)
                && handoff.getCanonicalFile().equals(new File(directory.getCanonicalFile(),"code"))
                && handoff.length()>34 && handoff.length()<=290);
        stage=4;
        final byte[] secret=new byte[291];int used=0;
        try(final var input=new FileInputStream(handoff)) {
            int count;while(used<secret.length && (count=input.read(secret,used,secret.length-used))!=-1) {
                require(count>0);used+=count;
            }
        }
        stage=5;
        require(used<=290 && handoff.delete()); // One use before the native claim; no retry/rebind.
        final String frame=new String(secret,0,used,java.nio.charset.StandardCharsets.US_ASCII);
        java.util.Arrays.fill(secret,(byte)0);
        require(frame.startsWith(nonce+"\n") && frame.endsWith("\n"));
        final String code=frame.substring(33,frame.length()-1);
        require(code.length()<=255 && code.matches("[1-9][0-9]*(-[a-z]+){6}"));
        stage=6;
        final var offered=new AtomicReference<ReceiveOffer>();final var offerReady=new CountDownLatch(1);
        final var ended=new CountDownLatch(1);final var outcome=new AtomicInteger();
        final var wrongThread=new AtomicBoolean();final var progress=new java.util.concurrent.atomic.AtomicLong(-1);
        final var events=new ReceiveEvents() {
            public int offer(long id,ReceiveOffer actual,int remaining) throws Exception {
                if(Looper.myLooper()==Looper.getMainLooper())wrongThread.set(true);
                require(actual!=null && actual.operationID()==id && actual.generation()==storage.job.generation
                        && actual.declaredBytes()==32769 && "purl-synthetic.bin".equals(actual.suggestedName())
                        && remaining>0 && remaining<=60000 && offered.compareAndSet(null,actual));
                offerReady.countDown();return 1; // Observation only; Receive below is the separate explicit action.
            }
            public int progress(long id,long received,long total) throws Exception {
                if(Looper.myLooper()==Looper.getMainLooper())wrongThread.set(true);
                require(total==32769 && received>=0 && received<=total && received>progress.get());
                progress.set(received);return 1;
            }
            public int outcome(long id,int status) throws Exception {
                if(Looper.myLooper()==Looper.getMainLooper())wrongThread.set(true);
                require(outcome.compareAndSet(0,status));ended.countDown();return 1;
            }
        };
        stage=7;
        final var facade=OwnedReceiveAdapter.capture(storage,code,true,events);
        stage=8;
        final var operation=facade.capturedOperation();
        require(!facade.constructionFailed() && operation!=null && operation.id()>0
                && storage.job.operation>0 && operation.sinkGeneration()==storage.job.generation);
        boolean complete=false;
        try {
            stage=9;
            operation.connect();
            stage=10;
            require(offerReady.await(65,TimeUnit.SECONDS));
            final var offer=offered.get();require(offer!=null && offer.operationID()==operation.id());
            // Fixed selected synthetic offer; no filename/path/metadata or callback return grants acceptance.
            stage=11;
            operation.receive(offer.operationID());
            stage=12;
            require(ended.await(65,TimeUnit.SECONDS) && outcome.get()==1 && progress.get()==32769
                    && !wrongThread.get() && operation.awaitRetired(10000) && operation.retired());
            stage=13;
            final var receipt=storage.currentReceipt();
            require(receipt==field(OwnedReceiveAdapter.class,"receipt").get(facade)
                    && receipt.owner.equals(storage.owner) && receipt.job.equals(storage.job.job)
                    && receipt.incarnation.equals(storage.incarnation) && receipt.operation==storage.job.operation
                    && receipt.generation==storage.job.generation && receipt.length==32769 && receipt.allocation>0
                    && MessageDigest.isEqual(receipt.sha256(),expected()) && storage.actorsRetired());
            // Both remain original and live; native constituent retirement releases no external reservation.
            stage=14;
            require(storage.originalClient==client && field(coordinator.getClass(),"incomingStorage").get(coordinator)==storage
                    && !field(coordinator.getClass(),"fenced").getBoolean(coordinator));
            complete=true;
            return new long[]{Process.myPid(),operation.id(),operation.sinkGeneration(),receipt.operation,
                    receipt.allocation,receipt.length,1,1,1,1};
        } finally {
            if(!complete) { operation.cancel(); operation.awaitRetired(10000); }
            // No unconditional Cancel after successful drain: pending original receipt must survive.
        }
        } catch(Exception | LinkageError refusal) { throw new Refusal(stage); }
    }
    private static byte[] expected() {
        return new byte[]{0x42,0x71,0x6c,0x16,0x68,0x73,(byte)0xd3,0x34,(byte)0xf5,(byte)0x90,0x5c,(byte)0xa5,
                (byte)0xab,(byte)0xf7,(byte)0xd7,0x3b,(byte)0xd1,(byte)0xee,0x57,0x36,(byte)0xbd,(byte)0xbc,0x4c,0x22,
                (byte)0xa9,(byte)0xba,(byte)0xd2,(byte)0x8b,0x7e,0x5e,(byte)0xf1,0x7a};
    }
}
