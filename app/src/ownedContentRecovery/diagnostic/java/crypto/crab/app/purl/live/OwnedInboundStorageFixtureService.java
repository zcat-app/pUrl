package crypto.crab.app.purl.live;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import java.io.IOException;
import java.lang.reflect.Field;
import java.security.MessageDigest;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import static crypto.crab.app.purl.live.OwnedTransferService.*;

/** Excluded fixed synthetic driver on the existing original Coordinator worker; no production hook. */
public final class OwnedInboundStorageFixtureService extends Service {
    @Override public void onCreate() {
        super.onCreate();
        if(!"crypto.crab.app.purl.ownedrecovery".equals(getPackageName()) || !OwnedTransferService.isTransferProcess(this))
            throw new IllegalStateException("Exact diagnostic transfer role required");
    }
    @Override public IBinder onBind(Intent ignored) {return endpoint;}
    private final Binder endpoint=new Binder() {
        @Override protected synchronized boolean onTransact(int code,Parcel data,Parcel reply,int flags) {
            if(code<1 || code>4 || reply==null || (code==4?data.dataSize()>72:data.dataSize()!=0) || data.hasFileDescriptors()
                    || Binder.getCallingUid()!=Process.myUid() || !OwnedTransferService.synchronous(flags))return false;
            try {
                final String nonce=code==4?data.readString():null;
                if(code==4 && (nonce==null || !nonce.matches("[a-f0-9]{32}") || data.dataAvail()!=0))return false;
                final var ownerField=OwnedTransferService.class.getDeclaredField("owner");ownerField.setAccessible(true);
                final var original=ownerField.get(null);if(original==null)return false;
                final var adapterField=field(original.getClass(),"incomingStorage");
                final long deadline=android.os.SystemClock.elapsedRealtime()+5000;
                while(adapterField.get(original)==null && android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(25);
                final var adapter=(OwnedInboundStorageAdapter)adapterField.get(original);if(adapter==null)return false;
                final var task=new FutureTask<long[]>(() -> code==4?OwnedReceiveProtocolFixture.run(getApplicationContext(),adapter,original,nonce):drive(adapter,original,code));
                ((Executor)field(original.getClass(),"worker").get(original)).execute(task);
                reply.writeLongArray(task.get());return true;
            } catch(Exception failure) {
                if(code==4) {
                    final Throwable actual=failure instanceof java.util.concurrent.ExecutionException?failure.getCause():failure;
                    final int stage=actual instanceof OwnedReceiveProtocolFixture.Refusal?((OwnedReceiveProtocolFixture.Refusal)actual).stage:0;
                    throw new IllegalStateException("Fixed original Receive stage "+stage);
                }
                throw new IllegalStateException("Fixed incoming storage diagnostic failed");
            }
        }
    };
    private static Field field(Class<?> type,String name) throws Exception {
        final var result=type.getDeclaredField(name);result.setAccessible(true);return result;
    }
    private static long[] drive(OwnedInboundStorageAdapter adapter,Object coordinator,int code) throws Exception {
        if(field(coordinator.getClass(),"operation").get(coordinator)!=null
                || field(coordinator.getClass(),"source").get(coordinator)!=null)throw new IOException("Native/outgoing operation unexpectedly exists");
        if(code==2) {
            final var original=adapter.currentReceipt();adapter.abort();
            if(!adapter.actorsRetired())throw new IOException("Explicit abort storage actor still entered");
            final long completed=sequence(adapter);final int allowance=remaining(adapter);
            for(int i=0;i<64;i++){adapter.abort();if(!adapter.actorsRetired())throw new IOException("Authenticated abort retirement cache lost");}
            if(sequence(adapter)!=completed || remaining(adapter)!=allowance)throw new IOException("Terminal abort produced repeated metadata/IPC");
            return new long[]{Process.myPid(),original.length,0,1,0};
        }
        int refused=0;
        if(code==1)for(int bad=1;bad<=7;bad++){rawRefusal(adapter,bad);refused++;}
        adapter.verifyPrepared();final long length=32769;adapter.accept(length);
        if(adapter.actorsRetired())throw new IOException("CONTROL observation falsely cached active writer retirement");
        if(code==1){rawRefusal(adapter,8);rawRefusal(adapter,9);rawRefusal(adapter,10);refused+=3;}
        final var frame=(byte[])field(OwnedInboundStorageAdapter.class,"frame").get(adapter);
        final var digest=MessageDigest.getInstance("SHA-256");long offset=0;
        while(offset<length) {
            final int count=(int)Math.min(STORAGE_CHUNK,length-offset);adapter.prepareWrite(offset,count);
            for(int i=0;i<count;i++)frame[i]=(byte)((offset+i)*31+7);
            digest.update(frame,0,count);adapter.writePrepared(offset,count);offset+=count;
        }
        final var hash=digest.digest();
        if(code==3) {
            // Consume only authenticated active observations; leave one admitted FINISH.
            while(remaining(adapter)>1)if(adapter.actorsRetired())throw new IOException("Active writer falsely retired");
            if(remaining(adapter)!=1)throw new IOException("FINISH admission absent");
            try{adapter.finish(length,hash);throw new IOException("Fenced held FINISH returned success");}
            catch(IOException expected){if("Fenced held FINISH returned success".equals(expected.getMessage()))throw expected;}
            final long completed=sequence(adapter);
            if(remaining(adapter)!=0)throw new IOException("Failure refunded producer allowance");
            for(int i=0;i<64;i++){if(adapter.actorsRetired())throw new IOException("Exhausted owner fabricated retirement");adapter.abort();}
            if(sequence(adapter)!=completed || remaining(adapter)!=0)throw new IOException("Exhausted terminal produced metadata/IPC");
            try{adapter.currentReceipt();throw new IOException("Fenced receipt exposed");}
            catch(IOException expected){if("Fenced receipt exposed".equals(expected.getMessage()))throw expected;}
            return new long[]{Process.myPid(),length,1,1,1};
        }
        final var receipt=adapter.finish(length,hash);
        if(receipt!=adapter.currentReceipt() || receipt.length!=length || !MessageDigest.isEqual(hash,receipt.sha256()))
            throw new IOException("Original fixed storage receipt absent");
        adapter.drain();
        if(receipt!=adapter.currentReceipt() || !adapter.actorsRetired())throw new IOException("Successful drain invalidated pending storage receipt");
        final long completed=sequence(adapter);final int allowance=remaining(adapter);
        for(int i=0;i<64;i++)if(!adapter.actorsRetired())throw new IOException("Authenticated drain cache lost");
        if(sequence(adapter)!=completed || remaining(adapter)!=allowance)throw new IOException("Successful drain produced repeated metadata/IPC");
        return new long[]{Process.myPid(),length,refused,1,1};
    }
    private static long sequence(OwnedInboundStorageAdapter adapter) throws Exception {return field(OwnedInboundStorageAdapter.class,"sequence").getLong(adapter);}
    private static int remaining(OwnedInboundStorageAdapter adapter) throws Exception {
        final var attempts=field(OwnedInboundStorageAdapter.class,"attempts").get(adapter);
        return field(attempts.getClass(),"remaining").getInt(attempts);
    }
    /** Fixed rejection cases, always through the actual original private Binder and real caller PID. */
    private static void rawRefusal(OwnedInboundStorageAdapter adapter,int bad) throws Exception {
        final var data=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            final long last=field(OwnedInboundStorageAdapter.class,"sequence").getLong(adapter);
            final var header=OwnedInboundStorageAdapter.class.getDeclaredMethod("header",Parcel.class,long.class,int.class);header.setAccessible(true);
            final int command=bad>=8?STORAGE_WRITE:STORAGE_OBSERVE;
            header.invoke(adapter,data,bad==10?last:last+1,command);
            final int end=data.dataPosition();data.setDataPosition(8);data.readStrongBinder();final int base=data.dataPosition();
            if(bad>=1 && bad<=4){data.setDataPosition(base+(bad-1)*16);final long old=data.readLong();data.setDataPosition(base+(bad-1)*16);data.writeLong(old^1);}
            if(bad==5){data.setDataPosition(base+80);final long old=data.readLong();data.setDataPosition(base+80);data.writeLong(old+1);}
            if(bad==6){data.setDataPosition(base+88);data.writeInt(0);}
            if(bad==7){data.setDataPosition(0);data.writeInt(0);}
            data.setDataPosition(end);
            if(bad>=8) {data.writeLong(0);data.writeInt(bad==8?0:STORAGE_CHUNK);data.writeByteArray((byte[])field(OwnedInboundStorageAdapter.class,"frame").get(adapter));
                if(bad==9){data.setDataPosition(end+12);data.writeInt(STORAGE_CHUNK-1);}}
            data.setDataPosition(0);
            if(((IBinder)field(OwnedInboundStorageAdapter.class,"endpoint").get(adapter)).transact(1,data,reply,0))
                throw new IOException("Fixed forged/replay/bounds request admitted");
        } finally {data.recycle();reply.recycle();}
    }
}
