package crypto.crab.app.purl.model;

import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.Canvas;
import android.graphics.ColorSpace;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.UUID;

/** One isolated process, one authenticated job, one decode, one monotonic output.
 * The library supplies only exact admitted saved/final bytes; there is no scanner provider.
 * The isolated UID cannot open app-owned storage; only bounded copied primitives enter.
 * Terminal/watchdog retirement is independent of the service/main/Binder locks. */
public final class OwnedRasterService extends Service {
    private final Object lock = new Object();
    private final UUID incarnation = UUID.randomUUID();
    private OwnedRasterWire.Identity identity;
    private OwnedRasterWire.Image image;
    private IBinder parent;
    private int parentPid, parentUid;
    private byte[] input, encoded,inputArena,outputArena,rowBytes;
    private int[] rowColors;
    private int cachedRow=-1;
    private long received, delivered;
    private boolean inputFinished, decoded;
    private Bitmap fresh;
    private final MessageDigest digest = OwnedContentJournal.sha256();
    private final Binder endpoint = new Binder() {
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (reply == null || !OwnedContentService.synchronousFlags(flags) || !OwnedRasterWire.bounded(data)) {
                OwnedRasterNative.terminate(); return false;
            }
            final int pid = Binder.getCallingPid(), uid = Binder.getCallingUid();
            try {
                if (uid != getApplicationInfo().uid || pid <= 0 || uid == Process.myUid()) throw new IOException("Raster caller");
                data.enforceInterface(OwnedRasterWire.DESCRIPTOR);
                OwnedRasterWire.prepareWritableParcel(reply);
                synchronized (lock) {
                    OwnedRasterNative.requireReady();
                    if (code == OwnedRasterWire.HELLO) hello(data, reply, pid, uid);
                    else {
                        if (identity == null || pid != parentPid || uid != parentUid
                                || !identity.equals(OwnedRasterWire.identity(data))) throw new IOException("Stale raster session");
                        switch (code) {
                            case OwnedRasterWire.INPUT -> input(data, reply);
                            case OwnedRasterWire.FINISH_INPUT -> finishInput(data, reply);
                            case OwnedRasterWire.DECODE -> decode(data, reply);
                            case OwnedRasterWire.OUTPUT -> output(data, reply);
                            case OwnedRasterWire.RETIRE -> { OwnedRasterWire.end(data); OwnedRasterNative.terminate(); }
                            default -> throw new IOException("Unknown raster command");
                        }
                    }
                }
                if (!OwnedRasterWire.bounded(reply)) throw new IOException("Raster reply bound");
                return true;
            } catch (IOException | RuntimeException | Error failure) {
                // No error/partial result is success, and no second job is attempted.
                OwnedRasterNative.terminate(); return false;
            }
        }
    };
    @Override public void onCreate() {
        super.onCreate();
        try { OwnedRasterBirth.require(this); OwnedRasterNative.requireReady(); }
        catch (IOException failure) { OwnedRasterNative.terminate(); }
    }
    @Override public IBinder onBind(Intent unused) { return endpoint; }
    @Override public boolean onUnbind(Intent unused) { OwnedRasterNative.terminate(); return false; }
    @Override public void onDestroy() { OwnedRasterNative.terminate(); }
    private void hello(Parcel data, Parcel reply, int pid, int uid) throws IOException, RemoteException {
        if (identity != null) throw new IOException("Raster job already claimed");
        OwnedRasterPlatform.requireWorker(); // Dynamic native ownership admission, independently of optional scanning.
        OwnedRasterBirth.require(this);
        final var proposed = OwnedRasterWire.identity(data);
        final int declared = data.readInt(); final var callback = data.readStrongBinder();
        OwnedRasterWire.end(data);
        if (declared != pid || callback == null || !proposed.boot().equals(OwnedRasterBirth.boot())
                || !proposed.incarnation().equals(new UUID(0, 0))) throw new IOException("Raster hello identity");
        parent = callback; parentPid = pid; parentUid = uid;
        parent.linkToDeath(OwnedRasterNative::terminate, 0);
        final var request = Parcel.obtain(); final var response = Parcel.obtain();
        try {
            request.writeInterfaceToken(OwnedRasterWire.DESCRIPTOR); OwnedRasterWire.identity(request, proposed);
            request.writeInt(Process.myPid()); request.writeInt(Process.myUid()); request.writeLong(OwnedRasterBirth.ticks());
            OwnedRasterWire.uuid(request, incarnation); request.writeLong(8);
            request.writeLong(3); request.writeInt(1); // TSYNC/no-process domain v8 and copied-frame protocol v2.
            if (!OwnedRasterWire.bounded(request) || !parent.transact(OwnedRasterWire.IDENTITY, request, response, 0)
                    || !OwnedRasterWire.bounded(response)) throw new IOException("Raster authentication callback");
            response.readException(); if (response.readInt() != 1) throw new IOException("Raster callback refused");
            OwnedRasterWire.end(response);
        } finally { request.recycle(); response.recycle(); }
        identity = new OwnedRasterWire.Identity(proposed.owner(), proposed.job(), proposed.boot(), incarnation,
                proposed.operation(), proposed.generation(), proposed.source(), proposed.copy(), proposed.output());
        reply.writeNoException(); reply.writeInt(1);
    }
    private void input(Parcel data, Parcel reply) throws IOException {
        final var declared=OwnedRasterWire.image(data);final long offset=data.readLong();
        if(inputFinished || decoded || offset!=received || (image!=null && !image.same(declared)) || received>=declared.length())
            throw new IOException("Raster input sequence");
        if(inputArena==null)inputArena=new byte[OwnedRasterWire.CHUNK];
        final int count=OwnedRasterWire.readArena(data,inputArena,(int)Math.min(OwnedRasterWire.CHUNK,declared.length()-received));
        OwnedRasterWire.end(data);OwnedRasterWire.requireSequence(offset,received,count,declared.length());
        if(image==null) { image=declared;input=new byte[image.length()]; }
        System.arraycopy(inputArena,0,input,(int)received,count);received+=count;digest.update(inputArena,0,count);
        reply.writeNoException();reply.writeLong(received);
    }
    private void finishInput(Parcel data, Parcel reply) throws IOException {
        OwnedRasterWire.end(data);
        if (image == null || inputFinished || received != image.length()
                || !MessageDigest.isEqual(digest.digest(), image.digest())) throw new IOException("Incomplete raster input");
        inputFinished = true; reply.writeNoException(); reply.writeLong(received); reply.writeByteArray(image.digest());
    }
    @android.annotation.SuppressLint("NewApi") // Main preflight and worker admission require the complete API28 decoder.
    private void decode(Parcel data, Parcel reply) throws IOException {
        // This command is distinct from INPUT/FINISH. The trusted adapter sends it only after Reader closure.
        final var exact = OwnedRasterWire.image(data); OwnedRasterWire.end(data);
        if (!inputFinished || decoded || !image.same(exact)) throw new IOException("Raster decode grant");
        OwnedRasterPlatform.requireWorker(); OwnedRasterBirth.require(this); OwnedRasterNative.requireReady();
        final var structure = crypto.crab.app.purl.ui.web.SelectedPostRaster.inspectSource(input,
                image.mime() == 1 ? "image/png" : "image/jpeg", () -> false);
        if (structure.width() != image.width() || structure.height() != image.height())
            throw new IOException("Raster structure dimensions");
        if(image.mime()==2)OwnedRasterNative.requireCompleteJpeg(input,structure.encodedWidth(),structure.encodedHeight());
        decoded = true;
        Bitmap original = null;
        try {
            original = ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(input)),
                    (decoder,info,source)->{
                        if(info.getSize().getWidth()!=image.width() || info.getSize().getHeight()!=image.height())
                            throw new IllegalStateException("Raster decoded header dimensions");
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        decoder.setMutableRequired(true);
                        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
                        decoder.setOnPartialImageListener(error->false);
                    });
            if (original == null || (original.getConfig() != Bitmap.Config.ARGB_8888
                    && (image.mode()!=0 || original.getConfig()!=Bitmap.Config.RGBA_F16))
                    || original.getWidth() != image.width() || original.getHeight() != image.height()
                    || !ColorSpace.get(ColorSpace.Named.SRGB).equals(original.getColorSpace()))
                throw new IOException("Raster actual pixels refused");
            fresh = Bitmap.createBitmap(image.width(), image.height(), Bitmap.Config.ARGB_8888, true,
                    ColorSpace.get(ColorSpace.Named.SRGB));
            fresh.setDensity(Bitmap.DENSITY_NONE); original.setDensity(Bitmap.DENSITY_NONE);
            if (fresh == original || fresh.getConfig() != Bitmap.Config.ARGB_8888
                    || !ColorSpace.get(ColorSpace.Named.SRGB).equals(fresh.getColorSpace()))
                throw new IOException("Raster fresh allocation refused");
            new Canvas(fresh).drawBitmap(original, 0, 0, null);
            rowColors=new int[image.width()];rowBytes=new byte[image.width()*4]; // Fixed charged row storage; reused for all hash/output rows.
            original.recycle(); original = null; input = null; // No compressed-original output path.
            if (image.mode() == 0) {
                final var output = new CappedOutput();
                if (!fresh.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("Raster encoder failed");
                encoded = output.bytes();
                fresh.recycle(); fresh = null; // Encoder complete before canonical-envelope scratch.
                // Full canonical PNG validation; only fresh encoder bytes reach this helper.
                encoded = crypto.crab.app.purl.ui.web.SelectedPostRaster.canonicalizeFreshEncoderPng(
                        encoded, image.width(), image.height(), () -> false).getPngBytes();
            }
            final int length = image.mode() == 0 ? encoded.length : image.planeBytes();
            final var hash = OwnedContentJournal.sha256();
            if (image.mode() == 0) hash.update(encoded);
            else for(int row=0;row<image.height();row++) { fillRow(row);hash.update(rowBytes,0,rowBytes.length); }
            reply.writeNoException(); reply.writeInt(image.width()); reply.writeInt(image.height());
            reply.writeInt(length); reply.writeByteArray(hash.digest());
        } finally { if (original != null) original.recycle(); }
    }
    private void fillRow(int y) {
        if(cachedRow==y)return;
        fresh.getPixels(rowColors,0,rowColors.length,0,y,rowColors.length,1);
        for(int x=0;x<rowColors.length;x++) {
            final int color=rowColors[x];rowBytes[x*4]=(byte)(color>>>24);
            rowBytes[x*4+1]=(byte)(color>>>16);rowBytes[x*4+2]=(byte)(color>>>8);rowBytes[x*4+3]=(byte)color;
        }
        cachedRow=y;
    }
    private void output(Parcel data, Parcel reply) throws IOException {
        final long offset=data.readLong();final int maximum=data.readInt();OwnedRasterWire.end(data);
        final int total=image==null?0:image.mode()==0?encoded==null?0:encoded.length:image.planeBytes();
        if(!decoded || offset!=delivered || maximum<1 || maximum>OwnedRasterWire.CHUNK || offset>=total)
            throw new IOException("Raster output sequence");
        final int count=(int)Math.min(maximum,total-offset);OwnedRasterWire.requireSequence(offset,delivered,count,total);
        if(outputArena==null)outputArena=new byte[OwnedRasterWire.CHUNK];
        if(image.mode()==0)System.arraycopy(encoded,(int)offset,outputArena,0,count);
        else {
            int copied=0;
            while(copied<count) {
                final int position=(int)offset+copied,rowLength=image.width()*4;fillRow(position/rowLength);
                final int within=position%rowLength,take=Math.min(count-copied,rowLength-within);
                System.arraycopy(rowBytes,within,outputArena,copied,take);copied+=take;
            }
        }
        OwnedRasterWire.padArena(outputArena,count);delivered+=count;
        reply.writeNoException();reply.writeLong(offset);OwnedRasterWire.writeArena(reply,outputArena,count);
    }
    /** Bounds BEFORE write/growth. No unconstrained ByteArrayOutputStream is passed to encoder. */
    private static final class CappedOutput extends OutputStream {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream(65536);
        @Override public void write(int value) throws IOException { if (bytes.size() == 4 * 1024 * 1024) throw new IOException("PNG cap"); bytes.write(value); }
        @Override public void write(byte[] value, int offset, int length) throws IOException {
            if (length < 0 || length > 4 * 1024 * 1024 - bytes.size()) throw new IOException("PNG cap");
            bytes.write(value, offset, length);
        }
        byte[] bytes() { return bytes.toByteArray(); }
    }
}
