package crypto.crab.app.purl.i2p;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.Assert.*;

public class I2pWriterRecordTest {
    private static final String BOOT = "12345678-1234-1234-1234-123456789abc";
    private static final String EPOCH = "1234567890abcdef1234567890abcdef";
    private static final String NONCE = "abcdef1234567890abcdef1234567890";
    private static I2pWriterRecord record() throws IOException {
        return new I2pWriterRecord(BOOT, 10123, 4321, 987654321, EPOCH, NONCE, 253, 7654321);
    }
    private static void refuses(byte[] bytes) {
        assertThrows(IOException.class, () -> I2pWriterRecord.decode(bytes));
    }
    private static byte[] changed(String from, String to) throws IOException {
        return new String(record().encode(), StandardCharsets.US_ASCII).replace(from, to).getBytes(StandardCharsets.US_ASCII);
    }

    @Test public void exactRoundtripHasNoCallerOwnedMutableBytes() throws Exception {
        final var source = record().encode(); final var parsed = I2pWriterRecord.decode(source);
        assertArrayEquals(source, parsed.encode());
        source[0] = 'X';
        assertArrayEquals(record().encode(), parsed.encode());
        final var encoded = parsed.encode(); encoded[0] = 'X';
        assertArrayEquals(record().encode(), parsed.encode());
        assertTrue(parsed.matches(BOOT, 10123, 4321, 987654321, EPOCH, NONCE, 253, 7654321));
    }

    @Test public void everyTruncationAndTrailingRecordRefuses() throws Exception {
        final var bytes = record().encode();
        for (int length = 0; length < bytes.length; length++) refuses(Arrays.copyOf(bytes, length));
        refuses((new String(bytes, StandardCharsets.US_ASCII) + "\n").getBytes(StandardCharsets.US_ASCII));
        refuses((new String(bytes, StandardCharsets.US_ASCII) + new String(bytes, StandardCharsets.US_ASCII)).getBytes(StandardCharsets.US_ASCII));
        refuses(null); refuses(new byte[I2pWriterRecord.MAX_BYTES + 1]);
    }

    @Test public void unsupportedPolicyVersionAndFieldShapeRefuse() throws Exception {
        refuses(changed("PURL-I2P-WRITER-1", "PURL-I2P-WRITER-2"));
        refuses(changed(I2pWriterRecord.POLICY, "CLOEXEC-ONLY"));
        refuses(changed("10123\n", "10123\n10123\n"));
        refuses(changed("4321\n", ""));
        refuses(changed("\n", "\r\n"));
    }

    @Test public void numericBoundsAndCanonicalRepresentationRefuse() throws Exception {
        for (final var invalid : new String[]{"9999", "-1", "0", "2147483648", "+10123", "010123", " 10123"})
            refuses(changed("10123\n", invalid + "\n"));
        for (final var invalid : new String[]{"0", "-1", "2147483648", "+4321", "04321"})
            refuses(changed("4321\n", invalid + "\n"));
        for (final var invalid : new String[]{"0", "-1", "9223372036854775808", "0987654321"})
            refuses(changed("987654321\n", invalid + "\n"));
        refuses(changed("253\n", "-1\n")); refuses(changed("7654321\n", "0\n"));
        final var max = new I2pWriterRecord(BOOT, Integer.MAX_VALUE, Integer.MAX_VALUE, Long.MAX_VALUE,
                EPOCH, NONCE, Long.MAX_VALUE, Long.MAX_VALUE);
        assertTrue(max.encode().length <= I2pWriterRecord.MAX_BYTES);
        assertArrayEquals(max.encode(), I2pWriterRecord.decode(max.encode()).encode());
    }

    @Test public void malformedAsciiAndIdentityTokensRefuse() throws Exception {
        final var bytes = record().encode();
        for (int index = 0; index < bytes.length; index++) {
            final var high = bytes.clone(); high[index] = (byte)0xff; refuses(high);
            final var nul = bytes.clone(); nul[index] = 0; refuses(nul);
        }
        refuses(changed(BOOT, BOOT.toUpperCase()));
        refuses(changed(BOOT, "12345678123412341234123456789abc"));
        refuses(changed(EPOCH, EPOCH.substring(1))); refuses(changed(NONCE, NONCE + "a"));
        refuses(changed(EPOCH, EPOCH.toUpperCase()));
    }

    @Test public void everyIncarnationAndRootFieldMustMatch() throws Exception {
        final var r = record();
        assertFalse(r.matches("22345678-1234-1234-1234-123456789abc", 10123, 4321, 987654321, EPOCH, NONCE, 253, 7654321));
        assertFalse(r.matches(BOOT, 10124, 4321, 987654321, EPOCH, NONCE, 253, 7654321));
        assertFalse(r.matches(BOOT, 10123, 4322, 987654321, EPOCH, NONCE, 253, 7654321));
        assertFalse(r.matches(BOOT, 10123, 4321, 987654322, EPOCH, NONCE, 253, 7654321));
        assertFalse(r.matches(BOOT, 10123, 4321, 987654321, NONCE, NONCE, 253, 7654321));
        assertFalse(r.matches(BOOT, 10123, 4321, 987654321, EPOCH, EPOCH, 253, 7654321));
        assertFalse(r.matches(BOOT, 10123, 4321, 987654321, EPOCH, NONCE, 254, 7654321));
        assertFalse(r.matches(BOOT, 10123, 4321, 987654321, EPOCH, NONCE, 253, 7654322));
        assertFalse(r.matches(null, 10123, 4321, 987654321, EPOCH, NONCE, 253, 7654321));
    }
}
