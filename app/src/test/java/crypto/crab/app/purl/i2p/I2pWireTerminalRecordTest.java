package crypto.crab.app.purl.i2p;
import org.junit.Test;
import java.nio.ByteBuffer;
import static org.junit.Assert.*;
public final class I2pWireTerminalRecordTest {
    private static I2pWireTerminalRecord record(String epoch) {
        return new I2pWireTerminalRecord(epoch, "b".repeat(32), "12345678-1234-1234-1234-123456789abc",
                10, 20, 100, 30, 40, 50, 1);
    }
    private static I2pWireTerminalRecord original() { return record("a".repeat(32)); }
    @Test public void everyPrebuiltCauseRoundTripsWithoutChangingHeader() {
        for (final var reason : I2pWireTerminalRecord.Reason.values()) {
            final var record = original(); final var b = ByteBuffer.allocateDirect(512);
            record.initialize(b); assertNull(record.readAfterRetirement(b)); record.publish(b, reason);
            assertTrue(record.matchesHeader(b)); assertEquals(reason, record.readAfterRetirement(b));
        }
    }
    @Test public void anySingleCorruptedByteRefusesObservation() {
        final var record = original(); final var b = ByteBuffer.allocate(512);
        record.initialize(b); record.publish(b, I2pWireTerminalRecord.Reason.BYTE_LIMIT);
        for (int i = 0; i < 512; i++) {
            byte before = b.get(i); b.put(i, (byte)(before ^ 1));
            assertNull("Byte " + i, record.readAfterRetirement(b)); b.put(i, before);
        }
    }
    @Test public void everyPartialTerminalCopyRefusesObservation() {
        final var record = original(); final var complete = ByteBuffer.allocate(512);
        record.initialize(complete); record.publish(complete, I2pWireTerminalRecord.Reason.CHANNEL_LIMIT);
        for (int count = 0; count < 64; count++) {
            final var partial = ByteBuffer.allocate(512); record.initialize(partial);
            for (int i = 0; i < count; i++) partial.put(448 + i, complete.get(448 + i));
            assertNull("Prefix " + count, record.readAfterRetirement(partial));
        }
    }
    @Test public void foreignHeaderAndTransplantedFrameRefuseObservation() {
        final var record = original(); final var foreign = record("c".repeat(32));
        final var b = ByteBuffer.allocate(512); foreign.initialize(b);
        foreign.publish(b, I2pWireTerminalRecord.Reason.BYTE_LIMIT);
        assertNull(record.readAfterRetirement(b));
        final byte[] foreignFrame = new byte[64];
        for (int i = 0; i < 64; i++) foreignFrame[i] = b.get(448 + i);
        record.initialize(b); for (int i = 0; i < 64; i++) b.put(448 + i, foreignFrame[i]);
        assertNull(record.readAfterRetirement(b));
    }
    @Test public void absentTruncatedOversizedAndReadOnlyCannotPublish() {
        final var r = original(); assertNull(r.readAfterRetirement(null));
        assertNull(r.readAfterRetirement(ByteBuffer.allocate(511)));
        assertNull(r.readAfterRetirement(ByteBuffer.allocate(513)));
        assertThrows(IllegalArgumentException.class, () -> r.initialize(ByteBuffer.allocate(511)));
        assertThrows(java.nio.ReadOnlyBufferException.class,
                () -> r.publish(ByteBuffer.allocate(512).asReadOnlyBuffer(), I2pWireTerminalRecord.Reason.STOP));
    }
    @Test public void descriptorFlagsNeedOneBoundedActualReadWriteCloseOnExecField() {
        final int close = 02000000;
        for (final var text : new String[]{"pos:\t0\nflags:\t02000002\nmnt_id:\t1\n", "flags:\t02000002\n"}) {
            final byte[] bytes = text.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            assertTrue(I2pWireTerminalRecord.readWriteCloseOnExec(bytes, bytes.length, close));
        }
        for (final var text : new String[]{"flags:\t2\n", "flags:\t02000000\n", "flags:\t02000001\n",
                "flags:\t02000002\nflags:\t02000002\n", "flags:\t8\n", "pos:\t0\n", "flags:\t999999999999999999\n"}) {
            final byte[] bytes = text.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            assertFalse(text, I2pWireTerminalRecord.readWriteCloseOnExec(bytes, bytes.length, close));
        }
        assertFalse(I2pWireTerminalRecord.readWriteCloseOnExec(new byte[513], 513, close));
        assertFalse(I2pWireTerminalRecord.readWriteCloseOnExec(null, 1, close));
    }
    @Test public void invalidIdentityAndSameProcessAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> record("a".repeat(31)));
        assertThrows(IllegalArgumentException.class, () -> new I2pWireTerminalRecord("a".repeat(32),
                "b".repeat(32), "12345678-1234-1234-1234-123456789abc", 10, 10, 100, 30, 40, 50, 1));
    }
}
