package crypto.crab.app.purl.i2p;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Fixed advisory bytes. Descriptor/IPC/process ownership authenticates them, never this codec. */
final class I2pWireTerminalRecord {
    static final int BYTES = 512, HEADER_BYTES = 448, FRAME_BYTES = 64;
    enum Reason { BYTE_LIMIT, CHANNEL_LIMIT, OWNERSHIP, CLOSE_UNPROVED, COUNTER_OVERFLOW, STOP, SAVED_STATE_UNAVAILABLE }
    private final byte[] header;
    private final byte[][] frames = new byte[Reason.values().length][];

    I2pWireTerminalRecord(String epoch, String nonce, String boot, int parentPid, int workerPid,
                         int uid, long parentTicks, long workerTicks, long start, long naming) {
        if (!hex(epoch, 32) || !hex(nonce, 32) || boot == null
                || !boot.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")
                || parentPid <= 0 || workerPid <= 0 || parentPid == workerPid || uid < 0
                || parentTicks <= 0 || workerTicks <= 0 || start < 0 || naming <= 0)
            throw new IllegalArgumentException("Original generation identity required");
        final var buffer = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.BIG_ENDIAN);
        buffer.putInt(0x50303436).putInt(1).putInt(BYTES).putInt(parentPid).putInt(workerPid).putInt(uid);
        buffer.putLong(parentTicks).putLong(workerTicks).putLong(start).putLong(naming);
        buffer.put(epoch.getBytes(StandardCharsets.US_ASCII)).put(nonce.getBytes(StandardCharsets.US_ASCII));
        buffer.put(boot.getBytes(StandardCharsets.US_ASCII)); header = buffer.array();
        final byte[] identity;
        try { identity = MessageDigest.getInstance("SHA-256").digest(header); }
        catch (NoSuchAlgorithmException unavailable) { throw new IllegalStateException(unavailable); }
        for (final var reason : Reason.values()) {
            final var frame = ByteBuffer.allocate(FRAME_BYTES).order(ByteOrder.BIG_ENDIAN);
            final int code = reason.ordinal() + 1;
            frame.putInt(0x57495245).putInt(code).putInt(~code).putInt(0x5445524d);
            // Header copy binds terminal bytes to this exact generation, not another valid header.
            frame.put(identity).putInt(code).putInt(~code).putLong(0x434f4d4d49545445L);
            frames[reason.ordinal()] = frame.array();
        }
    }
    private static boolean hex(String value, int size) {
        return value != null && value.length() == size && value.matches("[a-f0-9]+" );
    }
    void initialize(ByteBuffer mapped) {
        requireSize(mapped);
        for (int i = 0; i < HEADER_BYTES; i++) mapped.put(i, header[i]);
        for (int i = HEADER_BYTES; i < BYTES; i++) mapped.put(i, (byte) 0);
    }
    boolean matchesHeader(ByteBuffer mapped) {
        if (mapped == null || mapped.capacity() != BYTES) return false;
        for (int i = 0; i < HEADER_BYTES; i++) if (mapped.get(i) != header[i]) return false;
        return true;
    }
    /** Prebuilt bytes only. No allocation, monitor, IPC, file or flush operation. */
    void publish(ByteBuffer mapped, Reason reason) {
        final byte[] frame = frames[reason.ordinal()];
        for (int i = 0; i < FRAME_BYTES; i++) mapped.put(HEADER_BYTES + i, frame[i]);
    }
    /** Caller must first prove original Binder/kernel retirement; this supplies no such proof. */
    Reason readAfterRetirement(ByteBuffer mapped) {
        if (!matchesHeader(mapped)) return null;
        for (final var reason : Reason.values()) {
            final byte[] expected = frames[reason.ordinal()]; boolean same = true;
            for (int i = 0; i < FRAME_BYTES; i++) if (mapped.get(HEADER_BYTES + i) != expected[i]) same = false;
            if (same) return reason;
        }
        return null;
    }
    /**
     * Retained codec/test-only Linux fdinfo parser.
     * Release-unsafe for runtime use on non-debuggable Android builds ({@code /proc/self/fdinfo}
     * access restriction under {@code PR_SET_DUMPABLE=0}); production code uses {@code Os.fcntlInt}.
     */
    static boolean readWriteCloseOnExec(byte[] bytes, int count, int atomicCloseOnExecFlag) {
        if (bytes == null || count < 1 || count > 512 || count > bytes.length || atomicCloseOnExecFlag <= 0) return false;
        final var text = new String(bytes, 0, count, StandardCharsets.US_ASCII);
        long flags = -1;
        for (final var line : text.split("\\n", -1)) {
            if (!line.startsWith("flags:")) continue;
            if (flags != -1) return false;
            final var octal = line.substring(6).trim();
            if (!octal.matches("[0-7]{1,12}")) return false;
            try { flags = Long.parseLong(octal, 8); } catch (NumberFormatException invalid) { return false; }
        }
        return flags >= 0 && (flags & 3) == 2 && (flags & atomicCloseOnExecFlag) != 0;
    }

    private static void requireSize(ByteBuffer buffer) {
        if (buffer == null || buffer.capacity() != BYTES) throw new IllegalArgumentException("Fixed record required");
    }
}
