package crypto.crab.app.purl.model;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Single process-local owner. Blocking methods belong to one off-main serialized
 * executor; binding survives Activity recreation. No URI/path/FD crosses IPC.
 */
public final class OwnedLibraryClient implements AutoCloseable {
    public static final long CAPACITY_LIMIT=5, FORMAT_REFUSED=7, ARCHIVE_LIMIT=8,
            SPACE_LIMIT=9, ARCHIVE_SETTING=10, LIMIT_CHANGED=11, CLEANUP_UNCERTAIN=12;
    public enum Kind { SELECTED_POST, RAW_PAGE, SOURCE_RASTER, DERIVATIVE, OPAQUE }
    public record Item(long id,Kind kind,long length,byte[] digest) {
        public Item { digest=digest.clone(); }
        @Override public byte[] digest(){return digest.clone();}
    }
    public record Review(UUID id,long revision,Item item) { }
    public record Status(long pending,long kept,int items,int tombstones,boolean recoveryBlocked) {
        public boolean keptItemLimitReached(){return items==OwnedContentLedger.KEPT_ITEM_LIMIT;}
    }
    public static final class Refused extends IOException {
        public final long code;
        Refused(long code){super("Private content operation refused (code "+code+")");this.code=code;}
    }
    public static final class CapabilityUnavailable extends IOException {
        private CapabilityUnavailable(IOException cause){super("Private content platform admission unavailable",cause);}
    }
    private final Context context;
    private final OwnedContentJournal.UiHolder holder;
    private final java.util.HashMap<Long,Memory> memories=new java.util.HashMap<>();
    private Memory baseMemory;
    private volatile long inFlight;
    private final java.util.concurrent.ThreadPoolExecutor cancellation=new java.util.concurrent.ThreadPoolExecutor(
        0,1,10,TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(1),r->{final var t=new Thread(r,"library-cancel");t.setDaemon(true);return t;},
        new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
    private final Thread thread=Thread.currentThread();
    private final Binder token=new Binder();
    private final CountDownLatch connected=new CountDownLatch(1);
    private volatile IBinder endpoint;
    private volatile boolean dead;
    private volatile Runnable lossListener;
    /** Listener may run on a Binder thread. A replacement binding never restores authority. */
    public void onLoss(Runnable listener) {
        lossListener=listener;
        if(!isAlive())listener.run();
    }
    private void lost(){
        dead=true;
        connected.countDown();
        final var listener=lossListener;
        if(listener!=null)listener.run();
    }
    private volatile String connectionState="BINDING";
    private boolean bound;
    private volatile boolean closed;
    private volatile long high,low;
    private long sequence,storagePid;
    private Status status;
    private final ServiceConnection connection=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder binder){
            if(closed || endpoint!=null){connectionState="RETIRED_OR_DUPLICATE";lost();return;}
            connectionState="CONNECTED";
            endpoint=binder;
            try{binder.linkToDeath(OwnedLibraryClient.this::lost,0);}catch(RemoteException e){dead=true;}
            connected.countDown();
        }
        @Override public void onServiceDisconnected(ComponentName name){connectionState="DISCONNECTED";lost();}
        @Override public void onBindingDied(ComponentName name){connectionState="BINDING_DIED";lost();}
        @Override public void onNullBinding(ComponentName name){connectionState="NULL_BINDING";lost();}
    };
    public OwnedLibraryClient(Context context) throws IOException {
        if(Looper.myLooper()==Looper.getMainLooper())throw new IOException("Content binding cannot block main");
        this.context=context.getApplicationContext();
        try{holder=OwnedUiBoundary.holder(this.context);}catch(IOException failure){throw new CapabilityUnavailable(failure);}
        bound=this.context.bindService(new Intent(this.context,OwnedContentService.class),connection,Context.BIND_AUTO_CREATE);
        if(!bound)throw new IOException("Private content service unavailable");
        try {
            // Cold private-process/class loading occurs before any payload or owned namespace grant.
            // One bounded startup attempt; timeout closes the original binding and fences late callbacks.
            if(!connected.await(15,TimeUnit.SECONDS))throw new IOException("Content startup deadline: "+connectionState);
            if(dead || endpoint==null)throw new IOException("Content binding refused: "+connectionState);
            rpc1(body(out->out.writeInt(OwnedContentService.OPEN)),true);
            baseMemory=reserveMemory(512L*1024);
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt();close();throw new IOException("Content binding interrupted",e);
        } catch(IOException|RuntimeException e) {close();throw e;}
    }
    private interface Body {void write(DataOutputStream out) throws IOException;}
    private static byte[] body(Body writer) throws IOException {
        final var b=new ByteArrayOutputStream();writer.write(new DataOutputStream(b));return b.toByteArray();
    }
    private void current() throws IOException {
        if(Thread.currentThread()!=thread || Looper.myLooper()==Looper.getMainLooper() || dead || closed || endpoint==null)
            throw new IOException("Content owner unavailable");
    }
    private Parcel request(int version,byte[] body,boolean open) throws IOException {
        current();final var p=Parcel.obtain();p.writeInt(OwnedContentService.MAGIC);p.writeInt(version);p.writeStrongBinder(token);
        p.writeLong(open?0:high);p.writeLong(open?0:low);p.writeLong(open?0:++sequence);p.writeByteArray(body);return p;
    }
    private void transact(int transaction,Parcel request,Parcel reply) throws IOException {
        try{if(!endpoint.transact(transaction,request,reply,0) || reply.hasFileDescriptors() || reply.dataSize()>65536)
            throw new IOException("Content IPC refused");}
        catch(RemoteException|RuntimeException|IOException e){lost();throw new IOException("Content IPC failed",e);}
    }
    private static long[] longs(Parcel p,int expected) throws IOException {
        if(p.dataAvail()<4 || p.readInt()!=expected || p.dataAvail()<8*expected)throw new IOException("Content reply shape");
        final var values=new long[expected];for(int i=0;i<expected;i++)values[i]=p.readLong();return values;
    }
    private static byte[] bytes(Parcel p,int maximum) throws IOException {
        if(p.dataAvail()<4)throw new IOException("Missing content bytes");final int at=p.dataPosition(),n=p.readInt();
        if(n<0 || n>maximum || p.dataAvail()<((n+3)&~3))throw new IOException("Content reply byte limit");
        final var bytes=new byte[n];p.setDataPosition(at);p.readByteArray(bytes);return bytes;
    }
    private void status(long[] s) throws IOException {
        if(s.length!=12 || s[4]<0 || s[5]<0 || s[6]<0 || s[6]>OwnedContentLedger.KEPT_ITEM_LIMIT || s[8]<0 || (s[9]!=0 && s[9]!=1))
            throw new IOException("Content status shape");
        if(s[3]<1 || s[11]!=sequence || (storagePid!=0 && storagePid!=s[3]))throw new IOException("Content owner/sequence changed");
        storagePid=s[3];high=s[1];low=s[2];status=new Status(s[4],s[5],(int)s[6],(int)s[8],s[9]!=0);
        if(s[0]!=0)throw new Refused(s[0]);
    }
    /** Issued only from the current original storage reservation reply. Not serializable or reconstructible. */
    public final class LiveReservation {
        private int controls;
        private final crypto.crab.app.purl.live.OwnedTransferService.Job job;
        private final UUID incarnation;
        private final crypto.crab.app.purl.utils.SharingServerConfig servers;
        private final Memory routeMemory;
        private final ArchiveLimits.Transfer transfer;
        private volatile boolean finished;
        private final java.util.concurrent.atomic.AtomicBoolean revokeSent=new java.util.concurrent.atomic.AtomicBoolean(),expirySent=new java.util.concurrent.atomic.AtomicBoolean();
        private LiveReservation(DataInputStream in,crypto.crab.app.purl.utils.SharingServerConfig servers,Memory memory,ArchiveLimits.Transfer transfer) throws IOException {
            final boolean incoming=in.readBoolean();final var ids=new UUID[3];
            for(int i=0;i<3;i++)ids[i]=new UUID(in.readLong(),in.readLong());
            final long worker=in.readLong(),operation=in.readLong(),generation=in.readLong(),source=in.readLong(),length=in.readLong();
            final var digest=new byte[32];in.readFully(digest);end(in);
            job=incoming?crypto.crab.app.purl.live.OwnedTransferService.Job.incoming(ids[0],ids[1],worker,operation,generation)
                :new crypto.crab.app.purl.live.OwnedTransferService.Job(ids[0],ids[1],worker,operation,generation,source,length,digest);
            incarnation=ids[2];if(incarnation.version()!=4 || incarnation.variant()!=2)throw new IOException("Invalid original incarnation");
            this.servers=servers;routeMemory=memory;this.transfer=transfer;
        }
        public boolean current(){return !finished && live==this && isAlive();}
        public crypto.crab.app.purl.live.OwnedTransferService.Job job(){if(!current())throw new IllegalStateException("Stale live reservation");return job;}
        public UUID incarnation(){return incarnation;}
        public crypto.crab.app.purl.utils.SharingServerConfig servers(){return servers;}
        public ArchiveLimits.Transfer transfer(){return transfer;}
        public IBinder owner(){if(!current())throw new IllegalStateException("Stale live owner");return token;}
        public IBinder storage(){if(!current())throw new IllegalStateException("Stale live storage");return endpoint;}
    }
    private volatile LiveReservation live;
    public LiveReservation reserveLive(Review exact,boolean tor,crypto.crab.app.purl.utils.SharingServerConfig servers) throws IOException {
        return reserveLive(exact,null,null,false,tor,servers,crypto.crab.app.purl.live.LiveFilePolicy.configuredBytes(128));
    }
    public LiveReservation reserveLiveFile(Item exact,String name,boolean tor,crypto.crab.app.purl.utils.SharingServerConfig servers) throws IOException {
        if(exact==null || exact.kind()!=Kind.OPAQUE)throw new IOException("Generic source absent");
        return reserveLive(null,exact,name,false,tor,servers,crypto.crab.app.purl.live.LiveFilePolicy.configuredBytes(128));
    }
    public LiveReservation reserveLiveReceive(boolean fileOnly,boolean tor,crypto.crab.app.purl.utils.SharingServerConfig servers) throws IOException {
        return reserveLive(null,null,null,fileOnly,tor,servers,crypto.crab.app.purl.live.LiveFilePolicy.configuredBytes(128));
    }
    public LiveReservation reserveLive(Review exact,Item file,String name,boolean fileOnly,boolean tor,crypto.crab.app.purl.utils.SharingServerConfig servers,long maximum) throws IOException {
        final int mib=ArchiveLimits.fileLimitMiB(maximum);
        final boolean receive=exact==null && file==null;
        if(!receive && fileOnly)throw new IOException("Send cannot use file-only mode");
        final var limits=receive && !fileOnly ? ArchiveLimitSettings.snapshot(context) : ArchiveLimits.current();
        return reserveLive(exact,file,name,tor,servers,limits.transfer(mib,receive && fileOnly));
    }
    public LiveReservation reserveLive(Review exact,Item file,String name,boolean tor,crypto.crab.app.purl.utils.SharingServerConfig servers,ArchiveLimits.Transfer transfer) throws IOException {
        current();if(live!=null)throw new IOException("Live operation already owned");
        if(servers==null || transfer==null)throw new IOException("Missing live configuration");
        servers.requireRoute(tor);
        validateLiveReservation(exact,file,name,transfer);
        final var memory=reserveMemory(65536);
        try {
            final var in=rpc(out->{
                out.writeInt(OwnedContentService.LIVE_RESERVE);out.writeByte(file!=null?2:exact!=null?0:transfer.fileOnly()?3:1);out.writeBoolean(tor);out.writeLong(transfer.fileBytes);
                if(exact==null && file==null && !transfer.fileOnly() && ArchiveLimitSettings.available())
                    out.writeLong(transfer.receiveBytes);
                out.writeUTF(servers.mailboxUrl());out.writeUTF(servers.fileRelay().host());out.writeUTF(Integer.toString(servers.fileRelay().port()));
                if(exact!=null)decision(out,exact);
                if(file!=null){out.writeLong(file.id());out.writeLong(file.length());out.write(file.digest());out.writeUTF(name);}
            });
            return live=new LiveReservation(in,servers,memory,transfer);
        }catch(IOException|RuntimeException failure){memory.close();throw failure;}
    }
    static void validateLiveReservation(Review exact,Item file,String name,ArchiveLimits.Transfer transfer) throws IOException {
        if(transfer==null)throw new IOException("Missing live transfer policy");
        if(exact!=null && file!=null)throw new IOException("Ambiguous live source");
        final boolean receive=exact==null && file==null;
        if(!receive && transfer.fileOnly())throw new IOException("Send cannot use file-only mode");
        if(exact!=null) {
            if(exact.item()==null)throw new IOException("Missing reviewed send item");
            final var kind=exact.item().kind();
            if(kind!=Kind.SELECTED_POST && kind!=Kind.RAW_PAGE)throw new IOException("Unsupported reviewed send kind");
            if(!transfer.reviewed(exact.item().length(),kind==Kind.SELECTED_POST))
                throw new IOException("Reviewed source exceeds frozen limits");
        } else if(file!=null) {
            if(file.kind()!=Kind.OPAQUE || name==null || !name.equals(crypto.crab.app.purl.live.LiveFilePolicy.offeredName(name)))
                throw new IOException("Generic source confirmation invalid");
            if(!transfer.opaque(file.length()))throw new IOException("Generic source exceeds file limit");
        }
    }
    public void bindLive(IBinder route) throws IOException {
        current();if(live==null || !live.current())throw new IOException("No original live reservation");
        final var in=rpc(out->out.writeInt(OwnedContentService.LIVE_BIND),route,true);end(in);
    }
    public record LiveFacts(boolean prepared,boolean fenced,int outcome,boolean retired,long progress,long total,String code,String name,long deadline,long received) { }
    public LiveFacts startLive(String code,long deadline) throws IOException {
        current();if(live==null || !live.current())throw new IOException("No original live reservation");
        if(!crypto.crab.app.purl.live.OwnedLiveDeadline.start(
                live.job.incoming,deadline,android.os.SystemClock.elapsedRealtime(),live.transfer.receiveMillis))
            throw new IOException("Original live deadline refused");
        return liveControl(1,code,deadline);
    }
    public LiveFacts liveControl(int command,String code) throws IOException {return liveControl(command,code,0);}
    private LiveFacts liveControl(int command,String code,long deadline) throws IOException {
        current();if(live==null || !live.current() || command<1 || command>5 || code==null || code.length()>255
                || ++live.controls>crypto.crab.app.purl.live.OwnedTransferService.MAX_LIVE_CONTROLS)throw new IOException("Original live control admission refused");
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIVE_CONTROL);out.writeInt(command);out.writeUTF(code);out.writeLong(deadline);});
        final var result=new LiveFacts(in.readBoolean(),in.readBoolean(),in.readInt(),in.readBoolean(),in.readLong(),in.readLong(),in.readUTF(),in.readUTF(),in.readLong(),in.readLong());end(in);
        return result;
    }
    /** Revoke-only exact capability; nonblocking and callable from the main UI thread. */
    public void cancelLive() {revokeLive(false);cancelCurrent();}
    public void expireLive() {revokeLive(true);}
    private void revokeLive(boolean expiry) {
        final var original=live;final var remote=endpoint;
        if(original==null || remote==null || !original.current() || !(expiry?original.expirySent:original.revokeSent).compareAndSet(false,true))return;
        final var job=original.job;final var data=Parcel.obtain();
        try {
            data.writeInt(OwnedContentService.MAGIC);data.writeInt(2);data.writeStrongBinder(token);data.writeLong(high);data.writeLong(low);
            data.writeLong(job.job.getMostSignificantBits());data.writeLong(job.job.getLeastSignificantBits());
            data.writeLong(job.worker);data.writeLong(job.operation);data.writeLong(job.generation);data.writeInt(expiry?1:0);
            remote.transact(OwnedContentService.LIVE_REVOKE_TRANSACTION,data,null,IBinder.FLAG_ONEWAY);
        }catch(Exception|LinkageError retained){/* No retirement or refund is inferred. */}
        finally{data.recycle();}
    }
    public void finishLive() throws IOException {
        current();final var original=live;if(original==null)return;
        original.finished=true;live=null;original.routeMemory.close();
    }
    public Status status(){return status;}
    public long storagePid(){return storagePid;}
    public boolean isAlive(){return !dead && !closed && endpoint!=null && endpoint.isBinderAlive();}
    private long[] rpc1(byte[] body,boolean open) throws IOException {
        final var p=request(1,body,open);final var r=Parcel.obtain();
        try{transact(OwnedContentService.TRANSACTION,p,r);final var s=longs(r,12);if(r.dataAvail()!=0)throw new IOException("Content status trailing bytes");status(s);return s;}
        finally{p.recycle();r.recycle();}
    }
    private DataInputStream rpc(Body write) throws IOException {return rpc(write,null,false);}
    private DataInputStream rpc(Body write,IBinder route,boolean routeFrame) throws IOException {
        final var content=body(write);if(content.length>OwnedContentService.MAX_LEASE_REQUEST)throw new IOException("Content request bound");
        final int command=new DataInputStream(new ByteArrayInputStream(content)).readInt();
        final Parcel p;
        if(routeFrame){
            current();p=Parcel.obtain();p.writeInt(OwnedContentService.MAGIC);p.writeInt(7);p.writeStrongBinder(token);
            p.writeLong(high);p.writeLong(low);p.writeLong(++sequence);p.writeStrongBinder(route);p.writeByteArray(content);
        }else p=request(7,content,false);
        final var r=Parcel.obtain();
        final boolean cancellable=command==OwnedContentService.LIBRARY_DERIVE || command==OwnedContentService.LIBRARY_REVIEW
            || command==OwnedContentService.LIBRARY_PIXELS_OPEN || command==OwnedContentService.RAW_CATEGORY
            || command==OwnedContentService.RAW_OPEN || command==OwnedContentService.RAW_SELECT_OPEN
            || command==OwnedContentService.RAW_SELECT_REVIEW || command==OwnedContentService.RAW_INDEX;
        if(cancellable)inFlight=sequence;
        try{
            transact(routeFrame?OwnedContentService.LIVE_ROUTE_TRANSACTION:OwnedContentService.LIBRARY_TRANSACTION,p,r);
            if(r.readInt()!=OwnedContentService.MAGIC || r.readInt()!=7)throw new IOException("Content reply version");
            final var bytes=bytes(r,65520);if(r.dataAvail()!=0)throw new IOException("Content reply trailing bytes");
            final var in=new DataInputStream(new ByteArrayInputStream(bytes));final var s=new long[12];
            for(int i=0;i<12;i++)s[i]=in.readLong();final int n=in.readInt();
            if(n<0 || n!=in.available())throw new IOException("Content body shape");status(s);return in;
        }finally{inFlight=0;p.recycle();r.recycle();}
    }
    private static void end(DataInputStream in) throws IOException {if(in.available()!=0)throw new IOException("Trailing content result");}
    public final class Memory implements AutoCloseable {
        private final long id,maximum;private boolean released;
        private Memory(long id,long maximum){this.id=id;this.maximum=maximum;}
        public long maximum(){return maximum;}
        private void require(long bytes) throws IOException {
            current();if(released || memories.get(id)!=this || bytes<0 || bytes>maximum)throw new IOException("UI memory reservation unavailable");
        }
        /** Caller must first retire its exact buffers/Bitmap/renderer resources. */
        @Override public void close() throws IOException {
            if(released)return;current();
            final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_MEMORY_END);out.writeLong(id);});end(in);
            released=true;memories.remove(id);
        }
    }
    public static final class MemoryLimit extends IOException {
        private MemoryLimit(Throwable cause){super("UI memory bound",cause);}
    }
    public Memory reserveMemory(long maximum) throws IOException {return reserveMemory(maximum,false);}
    /** Hold through actual renderer destruction and closed resource streams. After lost closure,
     * recovery requires a new actual kernel boot, not merely this main process's death. */
    public Memory reserveRendererMemory(long maximum) throws IOException {return reserveMemory(maximum,true);}
    private Memory reserveMemory(long maximum,boolean renderer) throws IOException {
        if(maximum<1)throw new IOException("Invalid UI memory request");
        if(maximum>64L*1024*1024)throw new MemoryLimit(null);
        final DataInputStream in;
        try {
            in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_MEMORY_BEGIN);
            out.writeLong(holder.process.boot.getMostSignificantBits());out.writeLong(holder.process.boot.getLeastSignificantBits());
            out.writeLong(holder.process.startTicks);out.writeLong(renderer?OwnedContentJournal.UI_RENDERER_POLICY:holder.policy);out.writeLong(maximum);});
        } catch(Refused refused) {
            if(refused.code==CAPACITY_LIMIT)throw new MemoryLimit(refused);
            throw refused;
        }
        final long id=in.readLong(),capacity=in.readLong();end(in);
        if(id<1 || capacity!=maximum || memories.containsKey(id))throw new IOException("UI memory identity changed");
        final var memory=new Memory(id,capacity);memories.put(id,memory);return memory;
    }
    /** Thread-safe request fencing only. It grants no retirement, release or retry. */
    public void cancelCurrent() {
        final long request=inFlight,h=high,l=low;final var original=endpoint;
        if(request<1 || closed || dead || original==null)return;
        cancellation.execute(()->{
            final var p=Parcel.obtain();final var r=Parcel.obtain();
            try {
                p.writeInt(OwnedContentService.MAGIC);p.writeInt(6);p.writeStrongBinder(token);
                p.writeLong(h);p.writeLong(l);p.writeLong(request);
                // This original endpoint only; a refused/missing acknowledgement is not a cleanup proof.
                original.transact(OwnedContentService.LIBRARY_CANCEL_TRANSACTION,p,r,0);
            }catch(RemoteException|RuntimeException ignored){ /* Current owner still owes retirement. */ }
            finally{p.recycle();r.recycle();}
        });
    }
    private boolean recoveredDecision;
    public boolean recoveredDecision(){return recoveredDecision;}
    public Status refresh() throws IOException {
        final var in=rpc(out->out.writeInt(OwnedContentService.LIBRARY_STATUS));final int bit=in.readUnsignedByte();
        if(bit>1)throw new IOException("Invalid recovery notice");end(in);recoveredDecision=bit==1;return status;
    }
    public void acknowledgeRecovery() throws IOException {
        final var in=rpc(out->out.writeInt(OwnedContentService.LIBRARY_RECOVERY_ACK));end(in);recoveredDecision=false;
    }
    public void sweep() throws IOException {rpc1(body(out->out.writeInt(OwnedContentService.SWEEP_HIDDEN)),false);}
    private static String text(DataInputStream in,int maximum) throws IOException {
        final int n=in.readInt();if(n<0 || n>maximum || n>in.available())throw new IOException("Preview text limit");
        final var bytes=new byte[n];in.readFully(bytes);
        try{return java.nio.charset.StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString();}
        catch(java.nio.charset.CharacterCodingException e){throw new IOException("Preview text encoding",e);}
    }
    public SelectedPostCodec.Description description(Review exact,Memory memory) throws IOException {
        memory.require(1024L*1024);
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_DESCRIPTION);decision(out,exact);});
        final var source=text(in,2048);final var author=text(in,1024);final var date=text(in,128);final int count=in.readInt();end(in);
        if(count<1 || count>64)throw new IOException("Preview record count");
        final var records=new ArrayList<SelectedPostCodec.PreviewRecord>();
        for(int i=0;i<count;i++) {
            final int ordinal=i;final var record=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_RECORD);decision(out,exact);out.writeInt(ordinal);});
            if(record.readInt()!=i)throw new IOException("Preview record identity");
            final int type=record.readInt();
            if(type==0)records.add(new SelectedPostCodec.PreviewRecord(text(record,32768),0,0));
            else if(type==1) {
                final int w=record.readInt(),h=record.readInt();
                if(w<1 || h<1 || w>4096 || h>4096 || (long)w*h>4000000)throw new IOException("Preview image bounds");
                records.add(new SelectedPostCodec.PreviewRecord(null,w,h));
            }else throw new IOException("Preview record type");end(record);
        }
        return new SelectedPostCodec.Description(source,author,date,records);
    }
    private static int kind(Kind kind){return switch(kind){case SELECTED_POST->0;case RAW_PAGE->1;case SOURCE_RASTER->4;case DERIVATIVE->5;case OPAQUE->17;};}
    static Item item(DataInputStream in) throws IOException {
        return item(in, ArchiveLimits.current());
    }
    static Item item(DataInputStream in, ArchiveLimits limits) throws IOException {
        final long id=in.readLong();final int kind=in.readInt();final long length=in.readLong();final var digest=new byte[32];in.readFully(digest);
        final Kind type=switch(kind){case 0->Kind.SELECTED_POST;case 1->Kind.RAW_PAGE;case 4->Kind.SOURCE_RASTER;case 5->Kind.DERIVATIVE;case 16,17->Kind.OPAQUE;default->throw new IOException("Unsupported content class");};
        final long maximum = switch (type) {
            case RAW_PAGE -> limits.supportedBytes;
            case OPAQUE -> crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES;
            case SELECTED_POST -> SelectedPostCodec.MAX_PACKAGE_BYTES;
            default -> OwnedContentLedger.ITEM_LIMIT;
        };
        if(id<1 || length<0 || length==0 && type!=Kind.OPAQUE || length>maximum)throw new IOException("Content item bounds");
        return new Item(id,type,length,digest);
    }
    public long begin(Kind kind,long maximum) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_BEGIN);out.writeInt(kind(kind));out.writeLong(maximum);});
        final long id=in.readLong();end(in);if(id<1)throw new IOException("Invalid allocation");return id;
    }
    public void write(long id,byte[] bytes,int offset,int count) throws IOException {
        if(bytes==null || offset<0 || count<1 || count>32768 || offset>bytes.length-count)throw new IOException("Write bounds");
        rpc1(body(out->{out.writeInt(OwnedContentService.WRITE);out.writeLong(id);out.write(bytes,offset,count);}),false);
    }
    public Item finish(long id) throws IOException {
        rpc1(body(out->{out.writeInt(OwnedContentService.FINISH);out.writeLong(id);}),false);return info(id);
    }
    public Item store(Kind kind,byte[] exact) throws IOException {
        final long id=begin(kind,exact.length);
        try{for(int off=0;off<exact.length;off+=32768)write(id,exact,off,Math.min(32768,exact.length-off));return finish(id);}
        catch(IOException|RuntimeException failure){try{discard(id);}catch(IOException|RuntimeException retained){failure.addSuppressed(retained);}throw failure;}
    }
    public Item info(long id) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_INFO);out.writeLong(id);});final var item=item(in);end(in);return item;
    }
    public List<Item> list() throws IOException {
        return list(rpc(out->out.writeInt(OwnedContentService.LIBRARY_LIST)), ArchiveLimits.current());
    }
    static List<Item> list(DataInputStream in, ArchiveLimits limits) throws IOException {
        final int n=in.readInt();
        if(n<0 || n>128)throw new IOException("Library count");final var items=new ArrayList<Item>();
        for(int i=0;i<n;i++)items.add(item(in, limits));end(in);return List.copyOf(items);
    }
    public Item derive(Item source,String mime,int width,int height) throws IOException {
        final int type="image/png".equals(mime)?1:"image/jpeg".equals(mime)?2:0;
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_DERIVE);out.writeLong(source.id());out.writeInt(type);out.writeInt(width);out.writeInt(height);});
        final var item=item(in);end(in);return item;
    }
    public Review review(Item item,long revision) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_REVIEW);out.writeLong(item.id());out.writeLong(revision);});
        final var id=new UUID(in.readLong(),in.readLong());final long actual=in.readLong();final var exact=item(in);end(in);
        if(actual!=revision || exact.id()!=item.id() || exact.length()!=item.length() || !MessageDigest.isEqual(exact.digest(),item.digest()))
            throw new IOException("Preview generation changed");return new Review(id,actual,exact);
    }
    private static void decision(DataOutputStream out,Review exact) throws IOException {
        out.writeLong(exact.id().getMostSignificantBits());out.writeLong(exact.id().getLeastSignificantBits());out.writeLong(exact.revision());
        out.writeLong(exact.item().id());out.writeLong(exact.item().length());out.write(exact.item().digest());
    }
    public crypto.crab.app.purl.utils.ViewerDestination.Kind category(Item item)throws IOException{
        var in=rpc(out->{out.writeInt(OwnedContentService.RAW_CATEGORY);out.writeLong(item.id());
            out.writeLong(item.length());out.write(item.digest());});
        int kind=in.readInt();end(in);
        var values=crypto.crab.app.purl.utils.ViewerDestination.Kind.values();
        if(kind< -1 || kind>=values.length)throw new IOException("Raw category bounds");
        return kind<0?null:values[kind];
    }
    public byte[] openRaw(Review exact,java.util.function.BooleanSupplier cancelled)throws IOException{
        var in=rpc(out->{out.writeInt(OwnedContentService.RAW_OPEN);decision(out,exact);});
        boolean success=false;byte[] result=null;
        try {
            int length=in.readInt();end(in);
            if(length<1 || length>OwnedRawPage.MAX_INDEX)throw new IOException("Raw index bounds");
            result=new byte[length];
            for(int at=0;at<length;at+=32768){
                if(cancelled.getAsBoolean())throw new IOException("Raw index cancelled");
                var block=frame(exact,OwnedContentService.RAW_INDEX,at/32768);
                block.readFully(result,at,Math.min(length-at,32768));end(block);
            }
            if(cancelled.getAsBoolean())throw new IOException("Raw index cancelled");
            success=true;return result;
        }finally{
            if(!success){
                if(result!=null)java.util.Arrays.fill(result,(byte)0);
                closeRaw(exact);
            }
        }
    }
    public record Selection(Review review,byte[] index) {}
    public Selection reviewAndOpenSelection(Item exact,long revision,java.util.function.BooleanSupplier cancelled)throws IOException{
        if(revision<1)throw new IOException("Invalid preview generation");
        var in=rpc(out->{out.writeInt(OwnedContentService.RAW_SELECT_REVIEW);out.writeLong(exact.id());out.writeLong(revision);});
        final var id=new UUID(in.readLong(),in.readLong());final long actual=in.readLong();final var item=item(in);
        final int length=in.readInt();end(in);
        if(actual!=revision || item.id()!=exact.id() || item.kind()!=exact.kind() || item.length()!=exact.length()
                || !MessageDigest.isEqual(item.digest(),exact.digest()))throw new IOException("Selection review identity changed");
        final var review=new Review(id,actual,item);
        boolean success=false;byte[] result=null;Throwable failed=null;
        try {
            if(length<1 || length>OwnedRawPage.MAX_INDEX)throw new IOException("Selection index bounds");
            result=new byte[length];
            for(int at=0;at<length;at+=32768){
                if(cancelled.getAsBoolean())throw new java.io.InterruptedIOException("Selection index cancelled");
                var block=frame(review,OwnedContentService.RAW_INDEX,at/32768);
                block.readFully(result,at,Math.min(length-at,32768));end(block);
            }
            if(cancelled.getAsBoolean())throw new java.io.InterruptedIOException("Selection index cancelled");
            end(rpc(out->{out.writeInt(OwnedContentService.RAW_SELECT_READY);decision(out,review);}));
            if(cancelled.getAsBoolean())throw new java.io.InterruptedIOException("Selection index cancelled");
            success=true;return new Selection(review,result);
        }catch(IOException|RuntimeException|Error error){
            failed=error;throw error;
        }finally{
            if(!success){
                if(result!=null)java.util.Arrays.fill(result,(byte)0);
                if(isAlive()){
                    try{invalidate(review);}
                    catch(IOException|RuntimeException cleanup){
                        if(failed!=null)failed.addSuppressed(cleanup);else throw cleanup;
                    }
                }
            }
        }
    }
    public byte[] openSelection(Review exact,java.util.function.BooleanSupplier cancelled)throws IOException{
        var in=rpc(out->{out.writeInt(OwnedContentService.RAW_SELECT_OPEN);decision(out,exact);});
        boolean success=false;byte[] result=null;Throwable failed=null;
        try {
            int length=in.readInt();end(in);
            if(length<1 || length>OwnedRawPage.MAX_INDEX)throw new IOException("Selection index bounds");
            result=new byte[length];
            for(int at=0;at<length;at+=32768){
                if(cancelled.getAsBoolean())throw new java.io.InterruptedIOException("Selection index cancelled");
                var block=frame(exact,OwnedContentService.RAW_INDEX,at/32768);
                block.readFully(result,at,Math.min(length-at,32768));end(block);
            }
            if(cancelled.getAsBoolean())throw new java.io.InterruptedIOException("Selection index cancelled");
            end(rpc(out->{out.writeInt(OwnedContentService.RAW_SELECT_READY);decision(out,exact);}));
            if(cancelled.getAsBoolean())throw new java.io.InterruptedIOException("Selection index cancelled");
            success=true;return result;
        }catch(IOException|RuntimeException|Error error){
            failed=error;throw error;
        }finally{
            if(!success){
                if(result!=null)java.util.Arrays.fill(result,(byte)0);
                if(isAlive()){
                    try{closeRaw(exact);}
                    catch(IOException|RuntimeException cleanup){
                        if(failed!=null)failed.addSuppressed(cleanup);else throw cleanup;
                    }
                }
            }
        }
    }
    private DataInputStream frame(Review exact,int command,int number)throws IOException{
        var in=rpc(out->{out.writeInt(command);decision(out,exact);out.writeInt(number);});
        if(in.readInt()!=number || in.available()<1 || in.available()>32768)throw new IOException("Raw frame sequence");
        return in;
    }
    public byte[] resourceFrame(Review exact,int number)throws IOException{
        var in=frame(exact,OwnedContentService.RAW_FRAME,number);
        byte[] result=new byte[in.available()];in.readFully(result);return result;
    }
    public void drainRaw(Review exact)throws IOException{
        end(rpc(out->{out.writeInt(OwnedContentService.RAW_DRAIN);decision(out,exact);}));
    }
    public void closeRaw(Review exact)throws IOException{
        end(rpc(out->{out.writeInt(OwnedContentService.RAW_CLOSE);decision(out,exact);}));
    }
    public long keep(Review exact) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_KEEP);decision(out,exact);});final long id=in.readLong();end(in);return id;
    }
    public void invalidate(Review exact) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_INVALIDATE);out.writeLong(exact.id().getMostSignificantBits());out.writeLong(exact.id().getLeastSignificantBits());});end(in);
    }
    public void delete(Item item) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_DELETE);out.writeLong(item.id());out.writeLong(item.length());out.write(item.digest());});end(in);
    }
    /** Unsealed own producer discard. Never accepts a user/provider pathname. */
    public void discard(long id) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_ABANDON);out.writeLong(id);});end(in);
    }
    public int[] openPixels(Review exact,int ordinal) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_PIXELS_OPEN);decision(out,exact);out.writeInt(ordinal);});
        final int w=in.readInt(),h=in.readInt();end(in);
        if(w<1 || h<1 || w>4096 || h>4096 || (long)w*h>4000000)throw new IOException("Final pixel bounds");return new int[]{w,h};
    }
    public void row(Review exact,int y,int[] into) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_PIXELS_ROW);decision(out,exact);out.writeInt(y);});
        if(in.readInt()!=y || in.readInt()!=into.length || into.length<1 || into.length>4096)throw new IOException("Final row shape");
        for(int i=0;i<into.length;i++)into[i]=in.readInt();end(in);
    }
    public void closePixels(Review exact) throws IOException {
        final var in=rpc(out->{out.writeInt(OwnedContentService.LIBRARY_PIXELS_CLOSE);decision(out,exact);});end(in);
    }
    private record Source(long[] facts,byte[] digest,byte[] bytes) { }
    private Source source(Body body) throws IOException {
        final var content=body(body);final int command=new DataInputStream(new ByteArrayInputStream(content)).readInt();
        final var p=request(2,content,false);final var r=Parcel.obtain();
        try{
            transact(OwnedContentService.SOURCE_TRANSACTION,p,r);
            if(r.readInt()!=OwnedContentService.MAGIC || r.readInt()!=2 || r.readInt()!=command)throw new IOException("Source version/command");
            final var s=longs(r,12);final var facts=longs(r,6);final var digest=bytes(r,32);final var data=bytes(r,32768);
            if(r.dataAvail()!=0 || digest.length!=32)throw new IOException("Source reply shape");status(s);return new Source(facts,digest,data);
        }finally{p.recycle();r.recycle();}
    }
    private void verifySource(Item exact,Source opened,java.util.function.BooleanSupplier cancelled)throws IOException {
        long offset=0;
        do {
            if(cancelled.getAsBoolean())throw new IOException("Source verification cancelled");final long at=offset;
            final var verified=source(out->{out.writeInt(OwnedContentService.SOURCE_VERIFY);out.writeLong(opened.facts()[3]);out.writeLong(opened.facts()[4]);out.writeLong(at);});
            if(!java.util.Arrays.equals(verified.facts(),opened.facts()) || !MessageDigest.isEqual(verified.digest(),exact.digest())
                    || verified.bytes().length!=0)throw new IOException("Original source verification changed");
            offset+=Math.min(OwnedContentStore.SOURCE_VERIFY_STEP,exact.length()-offset);
        }while(offset<exact.length());
        if(cancelled.getAsBoolean())throw new IOException("Source verification cancelled");
    }
    /** Bounded original-source copy into an already reserved own producer. No complete
     * raster/package array is created in the UI process. Failure leaves the target pending. */
    public void copyToWriter(Item exact,long target,Memory memory,java.util.function.BooleanSupplier cancelled) throws IOException {
        memory.require(128L*1024);
        if(target==exact.id() || exact.length()<1 || exact.length()>16L*1024*1024)throw new IOException("Copy bounds");
        final var open=source(out->{out.writeInt(OwnedContentService.SOURCE_OPEN);out.writeLong(exact.id());out.writeLong(exact.length());out.write(exact.digest());});
        if(open.facts()[0]!=exact.id() || open.facts()[5]!=exact.length() || open.facts()[3]<1 || open.facts()[4]<1
                || open.bytes().length!=0 || !MessageDigest.isEqual(open.digest(),exact.digest()))throw new IOException("Copy source identity changed");
        final long action=open.facts()[3],generation=open.facts()[4];
        final java.security.MessageDigest digest;
        try{digest=java.security.MessageDigest.getInstance("SHA-256");}catch(java.security.NoSuchAlgorithmException impossible){throw new IOException(impossible);}
        byte[] chunk=null;
        try {
            verifySource(exact,open,cancelled);
            long offset=0;
            while(offset<exact.length()) {
                if(cancelled.getAsBoolean())throw new IOException("Copy cancelled");final long at=offset;
                final var part=source(out->{out.writeInt(OwnedContentService.SOURCE_READ);out.writeLong(action);out.writeLong(generation);
                    out.writeLong(at);out.writeInt((int)Math.min(32768,exact.length()-at));});
                chunk=part.bytes();
                if(!java.util.Arrays.equals(part.facts(),open.facts()) || !MessageDigest.isEqual(part.digest(),exact.digest())
                        || chunk.length!=Math.min(32768,exact.length()-offset))throw new IOException("Copy source sequence changed");
                digest.update(chunk);write(target,chunk,0,chunk.length);offset+=chunk.length;
                java.util.Arrays.fill(chunk,(byte)0);chunk=null;
            }
            final var finish=source(out->{out.writeInt(OwnedContentService.SOURCE_FINISH);out.writeLong(action);out.writeLong(generation);
                out.writeLong(exact.length());out.write(exact.digest());});
            if(!java.util.Arrays.equals(finish.facts(),open.facts()) || !MessageDigest.isEqual(finish.digest(),exact.digest())
                    || finish.bytes().length!=0 || !MessageDigest.isEqual(digest.digest(),exact.digest()) || cancelled.getAsBoolean())
                throw new IOException("Copy closed identity changed");
        } catch(IOException|RuntimeException failure) {
            try{source(out->{out.writeInt(OwnedContentService.SOURCE_CANCEL);out.writeLong(action);out.writeLong(generation);});}
            catch(IOException|RuntimeException retained){failure.addSuppressed(retained);}throw failure;
        } finally {if(chunk!=null)java.util.Arrays.fill(chunk,(byte)0);}
    }
    public byte[] read(Item exact,Memory memory) throws IOException {
        memory.require(exact.length());
        if(exact.length()<0 || exact.length()==0 && exact.kind()!=Kind.OPAQUE || exact.length()>16L*1024*1024)throw new IOException("Read limit");
        final var open=source(out->{out.writeInt(OwnedContentService.SOURCE_OPEN);out.writeLong(exact.id());out.writeLong(exact.length());out.write(exact.digest());});
        if(open.facts()[0]!=exact.id() || open.facts()[5]!=exact.length() || open.facts()[3]<1 || open.facts()[4]<1
                || open.bytes().length!=0 || !MessageDigest.isEqual(open.digest(),exact.digest()))throw new IOException("Source identity changed");
        final long action=open.facts()[3],generation=open.facts()[4];final var bytes=new byte[Math.toIntExact(exact.length())];
        try{
            verifySource(exact,open,()->false);
            int offset=0;while(offset<bytes.length){final int at=offset;
                final var chunk=source(out->{out.writeInt(OwnedContentService.SOURCE_READ);out.writeLong(action);out.writeLong(generation);out.writeLong(at);out.writeInt(Math.min(32768,bytes.length-at));});
                if(!java.util.Arrays.equals(chunk.facts(),open.facts()) || !MessageDigest.isEqual(chunk.digest(),exact.digest())
                        || chunk.bytes().length!=Math.min(32768,bytes.length-offset))throw new IOException("Source sequence/identity");
                System.arraycopy(chunk.bytes(),0,bytes,offset,chunk.bytes().length);offset+=chunk.bytes().length;
            }
            final var finish=source(out->{out.writeInt(OwnedContentService.SOURCE_FINISH);out.writeLong(action);out.writeLong(generation);out.writeLong(exact.length());out.write(exact.digest());});
            if(!java.util.Arrays.equals(finish.facts(),open.facts()) || !MessageDigest.isEqual(finish.digest(),exact.digest())
                    || finish.bytes().length!=0)throw new IOException("Source closure identity");
            if(!MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(bytes),exact.digest()))throw new IOException("Read bytes changed");
            return bytes;
        }catch(java.security.NoSuchAlgorithmException impossible){throw new IOException("Digest unavailable",impossible);}
        catch(IOException|RuntimeException failed){
            java.util.Arrays.fill(bytes,(byte)0);
            try{source(out->{out.writeInt(OwnedContentService.SOURCE_CANCEL);out.writeLong(action);out.writeLong(generation);});}
            catch(IOException|RuntimeException retained){failed.addSuppressed(retained);}throw failed;
        }
    }

    @FunctionalInterface public interface FileDestination {java.io.OutputStream open()throws IOException;}
    /** Verify the complete source before creating a destination; stream only authenticated chunks. */
    public void copyTo(Item exact,FileDestination destination,Memory memory,java.util.function.BooleanSupplier cancelled) throws IOException {
        memory.require(128L*1024);
        if(exact.length()<0 || exact.length()>crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES)throw new IOException("File copy bounds");
        final var open=source(out->{out.writeInt(OwnedContentService.SOURCE_OPEN);out.writeLong(exact.id());out.writeLong(exact.length());out.write(exact.digest());});
        if(open.facts()[0]!=exact.id() || open.facts()[5]!=exact.length() || open.facts()[3]<1 || open.facts()[4]<1
                || open.bytes().length!=0 || !MessageDigest.isEqual(open.digest(),exact.digest()))throw new IOException("File source identity changed");
        final long action=open.facts()[3],generation=open.facts()[4];byte[] chunk=null;boolean sourceClosed=false;
        try {
            verifySource(exact,open,cancelled);
            final var digest=MessageDigest.getInstance("SHA-256");
            if(cancelled.getAsBoolean())throw new IOException("File copy cancelled");
            try(final var output=destination.open()) {
                if(output==null)throw new IOException("New destination unavailable");
                for(long offset=0;offset<exact.length();) {
                    if(cancelled.getAsBoolean())throw new IOException("File copy cancelled");final long at=offset;
                    final var part=source(out->{out.writeInt(OwnedContentService.SOURCE_READ);out.writeLong(action);out.writeLong(generation);out.writeLong(at);out.writeInt((int)Math.min(32768,exact.length()-at));});
                    chunk=part.bytes();
                    if(!java.util.Arrays.equals(part.facts(),open.facts()) || !MessageDigest.isEqual(part.digest(),exact.digest())
                            || chunk.length!=Math.min(32768,exact.length()-offset))throw new IOException("File source sequence changed");
                    if(cancelled.getAsBoolean())throw new IOException("File copy cancelled");
                    output.write(chunk);digest.update(chunk);offset+=chunk.length;java.util.Arrays.fill(chunk,(byte)0);chunk=null;
                }
                final var finish=source(out->{out.writeInt(OwnedContentService.SOURCE_FINISH);out.writeLong(action);out.writeLong(generation);out.writeLong(exact.length());out.write(exact.digest());});
                if(!java.util.Arrays.equals(finish.facts(),open.facts()) || !MessageDigest.isEqual(finish.digest(),exact.digest())
                        || finish.bytes().length!=0)throw new IOException("File source finish changed");
                sourceClosed=true;
                if(!MessageDigest.isEqual(digest.digest(),exact.digest()) || cancelled.getAsBoolean())throw new IOException("File copy finish changed");
                output.flush();
            }
        }catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
        catch(IOException|RuntimeException|Error failure){
            if(!sourceClosed)try{source(out->{out.writeInt(OwnedContentService.SOURCE_CANCEL);out.writeLong(action);out.writeLong(generation);});}catch(IOException|RuntimeException|Error retained){failure.addSuppressed(retained);}throw failure;
        }finally{if(chunk!=null)java.util.Arrays.fill(chunk,(byte)0);}
    }
    @Override public void close(){
        if(closed)return;
        if(Thread.currentThread()==thread && !dead && baseMemory!=null) {
            try{baseMemory.close();}catch(IOException|RuntimeException retained){dead=true;}
        }
        lossListener=null;closed=true;dead=true;cancellation.shutdownNow();
        if(bound){context.unbindService(connection);bound=false;}
    }
}
