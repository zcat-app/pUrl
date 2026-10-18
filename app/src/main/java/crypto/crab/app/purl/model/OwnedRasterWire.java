package crypto.crab.app.purl.model;

import android.os.Parcel;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.UUID;

/** Fixed primitive framing. No path, FD, URI, Bundle, Parcelable or arbitrary endpoint payload. */
final class OwnedRasterWire {
    static final String DESCRIPTOR = "crypto.crab.app.purl.ownedRaster.v3";
    static final int HELLO = 1, INPUT = 2, FINISH_INPUT = 3, DECODE = 4, OUTPUT = 5, RETIRE = 6;
    static final int IDENTITY = 1, MAX_PARCEL = 65536, CHUNK = 60 * 1024;
    private OwnedRasterWire() { }
    record Identity(UUID owner, UUID job, UUID boot, UUID incarnation, long operation,
                    long generation, long source, long copy, long output) {
        Identity {
            if (owner == null || job == null || boot == null || incarnation == null
                    || owner.version()!=4 || owner.variant()!=2 || job.version()!=4 || job.variant()!=2
                    || boot.version()!=4 || boot.variant()!=2
                    || (!incarnation.equals(new UUID(0,0)) && (incarnation.version()!=4 || incarnation.variant()!=2))
                    || operation < 1 || generation < 1 || source < 1 || copy < 1 || output < 1
                    || source == copy || source == output || copy == output)
                throw new IllegalArgumentException("Raster wire identity");
        }
    }
    record Image(int mode, int mime, int width, int height, int length, byte[] digest,
                 long packageLength, byte[] packageDigest, int ordinal) {
        Image {
            if ((mode != 0 && mode != 1) || (mime != 1 && mime != 2) || width < 1 || height < 1
                    || width > 4096 || height > 4096 || (long) width * height > 4_000_000
                    || length < 1 || length > 4 * 1024 * 1024 || digest == null || digest.length != 32
                    || packageDigest == null || packageDigest.length != 32
                    || (mode == 1 && (mime != 1 || packageLength < 1
                    || packageLength > SelectedPostCodec.MAX_PACKAGE_BYTES || ordinal < 0 || ordinal >= 64))
                    || (mode == 0 && (packageLength != 0 || ordinal != -1)))
                throw new IllegalArgumentException("Raster wire image bounds");
            digest = digest.clone(); packageDigest = packageDigest.clone();
        }
        @Override public byte[] digest() { return digest.clone(); }
        @Override public byte[] packageDigest() { return packageDigest.clone(); }
        int planeBytes() { return Math.toIntExact(4L * width * height); }
        boolean same(Image other) {
            return other != null && mode == other.mode && mime == other.mime && width == other.width
                    && height == other.height && length == other.length && packageLength == other.packageLength
                    && ordinal == other.ordinal && MessageDigest.isEqual(digest, other.digest)
                    && MessageDigest.isEqual(packageDigest, other.packageDigest);
        }
    }
    // Four owned Java arenas, four complete native IPC payload-buffer bounds, and int+byte row.
    static final long IPC_POOL_BYTES = 4L * CHUNK + 4L * MAX_PARCEL + 8L * SelectedPostCodec.MAX_DIMENSION;
    static void padArena(byte[] arena,int count) throws IOException {
        requireArena(arena,count,CHUNK);java.util.Arrays.fill(arena,count,arena.length,(byte)0);
    }
    static void requireArena(byte[] arena,int count,int maximum) throws IOException {
        if(arena==null || arena.length!=CHUNK || count<1 || maximum<1 || maximum>CHUNK || count>maximum)
            throw new IOException("Raster arena count/bound");
    }
    static void requirePadding(byte[] arena,int count,int maximum) throws IOException {
        requireArena(arena,count,maximum);
        for(int index=count;index<arena.length;index++)if(arena[index]!=0)throw new IOException("Raster arena padding");
    }
    static void requireSequence(long offset,long expected,int count,long total) throws IOException {
        if(offset!=expected || offset<0 || total<1 || expected>=total || count<1 || count>CHUNK || count>total-expected)
            throw new IOException("Raster arena sequence/remaining");
    }
    static void writeArena(Parcel out,byte[] arena,int count) throws IOException {
        requirePadding(arena,count,CHUNK);
        if(!bounded(out) || out.dataPosition()>MAX_PARCEL-(CHUNK+8))throw new IOException("Raster arena parcel bound");
        out.writeInt(count);out.writeByteArray(arena,0,CHUNK);
        if(!bounded(out))throw new IOException("Raster arena parcel bound");
    }
    static int readArena(Parcel in,byte[] arena,int maximum) throws IOException {
        if(arena==null || arena.length!=CHUNK || maximum<1 || maximum>CHUNK || !bounded(in) || in.dataAvail()<8)
            throw new IOException("Raster arena framing/bound");
        final int count=in.readInt(),position=in.dataPosition(),physical=in.readInt();
        requireArena(arena,count,maximum);
        if(physical!=CHUNK || in.dataAvail()<CHUNK)throw new IOException("Raster arena physical length/truncation");
        in.setDataPosition(position);
        try { in.readByteArray(arena); }
        catch(RuntimeException malformed) { throw new IOException("Raster arena array framing",malformed); }
        requirePadding(arena,count,maximum);return count;
    }
    /** Only a fresh caller-created request or framework writable reply, never a remote reply. */
    static void prepareWritableParcel(Parcel parcel) throws IOException {
        if(parcel==null || parcel.dataSize()!=0 || parcel.hasFileDescriptors())throw new IOException("Writable Parcel state");
        parcel.setDataCapacity(MAX_PARCEL);
        if(parcel.dataCapacity()>MAX_PARCEL)throw new IOException("Writable Parcel capacity");
    }
    /** Scrub only the adapter's writable outgoing request. Borrowed remote replies must be
     * recycled/flushed, never overwritten. Retirement authority remains with the adapter. */
    static void scrubWritableParcel(Parcel parcel) throws IOException {
        if(parcel==null)return;
        if(!bounded(parcel) || parcel.dataCapacity()>MAX_PARCEL)throw new IOException("Unknown raster Parcel backing");
        parcel.setDataPosition(0);
        for(int index=0;index<MAX_PARCEL/4;index++)parcel.writeInt(0);
        parcel.setDataSize(0);parcel.setDataPosition(0);
    }
    static boolean bounded(Parcel value) { return value != null && !value.hasFileDescriptors() && value.dataSize() <= MAX_PARCEL; }
    static void uuid(Parcel out, UUID value) { out.writeLong(value.getMostSignificantBits()); out.writeLong(value.getLeastSignificantBits()); }
    static UUID uuid(Parcel in) { return new UUID(in.readLong(), in.readLong()); }
    static void identity(Parcel out, Identity value) {
        uuid(out, value.owner()); uuid(out, value.job()); uuid(out, value.boot()); uuid(out, value.incarnation());
        out.writeLong(value.operation()); out.writeLong(value.generation()); out.writeLong(value.source());
        out.writeLong(value.copy()); out.writeLong(value.output());
    }
    static Identity identity(Parcel in) {
        return new Identity(uuid(in), uuid(in), uuid(in), uuid(in), in.readLong(), in.readLong(),
                in.readLong(), in.readLong(), in.readLong());
    }
    static void image(Parcel out, Image value) {
        out.writeInt(value.mode()); out.writeInt(value.mime()); out.writeInt(value.width());
        out.writeInt(value.height()); out.writeInt(value.length()); out.writeByteArray(value.digest);
        out.writeLong(value.packageLength()); out.writeByteArray(value.packageDigest); out.writeInt(value.ordinal());
    }
    static Image image(Parcel in) throws IOException {
        return new Image(in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt(),
                bytes(in, 32), in.readLong(), bytes(in, 32), in.readInt());
    }
    static byte[] bytes(Parcel in, int maximum) throws IOException {
        if (in.dataAvail() < 4) throw new IOException("Missing raster byte length");
        final int position = in.dataPosition(), length = in.readInt();
        if (length < 1 || length > maximum || length > in.dataAvail()) throw new IOException("Raster byte bound");
        in.setDataPosition(position); final var bytes = new byte[length]; in.readByteArray(bytes); return bytes;
    }
    static void end(Parcel in) throws IOException { if (in.dataAvail() != 0) throw new IOException("Raster trailing fields"); }
}
