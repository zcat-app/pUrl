package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import net.i2p.data.Base64;
import net.i2p.data.Destination;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

public final class I2pNamingCodecTest {
    static String destination(final int identity) throws Exception {
        final var publicBytes = new byte[387]; publicBytes[0] = (byte) identity;
        return new Destination(Base64.encode(publicBytes)).toBase64();
    }
    static I2pNamingCodec.Entry entry(final String name, final int identity, final String provenance) throws Exception {
        return new I2pNamingCodec.Entry(name, destination(identity), provenance);
    }
    interface Work { void run() throws Exception; }
    static void refuses(final Work work) throws Exception {
        try { work.run(); fail("Expected naming refusal"); } catch (IOException expected) { }
    }

    @Test public void canonicalRoundTripPreservesExactProvenanceAndImmutablePolicy() throws Exception {
        final var input = new ArrayList<I2pNamingCodec.Entry>();
        input.add(entry("z.i2p", 2, "source\nčesky 😀\u0000")); input.add(entry("a.i2p", 1, ""));
        final var snapshot = I2pNamingCodec.snapshot(17, input); input.clear();
        final var bytes = I2pNamingCodec.encode(snapshot);
        final var result = I2pNamingCodec.decode(bytes);
        assertEquals(17, result.generation); assertEquals(2, result.entries.size());
        assertEquals("a.i2p", result.entries.get(0).name);
        assertEquals("source\nčesky 😀\u0000", result.entries.get(1).provenance);
        assertEquals(new Destination(destination(1)).toBase32(), result.entries.get(0).standardB32);
        assertArrayEquals(bytes, I2pNamingCodec.encode(result));
        try { result.entries.clear(); fail("Mutable snapshot"); } catch (UnsupportedOperationException expected) { }
        assertEquals("a.i2p", result.policy().admit("a.i2p", 443));
        assertNull(result.policy().admit("sub.a.i2p", 443)); assertNull(result.policy().admit("missing.i2p", 80));
    }

    @Test public void exactNameDestinationAndUtf8BoundsRejectAliasesWithoutNormalization() throws Exception {
        final var target = destination(1);
        for (final var name : new String[]{"A.i2p", "a.i2p.", "a..i2p", "a.i2p:80", "a.b32.i2p", "é.i2p", "a.com"})
            refuses(() -> new I2pNamingCodec.Entry(name, target, "source"));
        new I2pNamingCodec.Entry("a.i2p", target, "é".repeat(2048)); // exactly 4096 UTF-8 bytes
        refuses(() -> new I2pNamingCodec.Entry("a.i2p", target, "é".repeat(2048) + "a"));
        refuses(() -> new I2pNamingCodec.Entry("a.i2p", target, "\ud800"));
        refuses(() -> new I2pNamingCodec.Entry("a.i2p", target, null));
        for (final var invalid : new String[]{target + "A", "A".repeat(8193), target + "\n", "é".repeat(4097)})
            refuses(() -> new I2pNamingCodec.Entry("a.i2p", invalid, "source"));
        final var unsupported = new byte[387]; unsupported[384] = 1;
        refuses(() -> new I2pNamingCodec.Entry("a.i2p", Base64.encode(unsupported), "source"));
    }

    @Test public void maximumCountAcceptedButDuplicatesConflictsAndOverflowRejected() throws Exception {
        final var entries = new ArrayList<I2pNamingCodec.Entry>();
        for (int index = 0; index < 1024; index++) entries.add(entry("n" + index + ".i2p", 1, ""));
        assertEquals(1024, I2pNamingCodec.decode(I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, entries))).entries.size());
        entries.add(entry("one-too-many.i2p", 2, "")); refuses(() -> I2pNamingCodec.snapshot(1, entries));
        final var first = entry("same.i2p", 1, "");
        refuses(() -> I2pNamingCodec.snapshot(1, Arrays.asList(first, first)));
        refuses(() -> I2pNamingCodec.snapshot(1, Arrays.asList(first, entry("same.i2p", 2, "other"))));
        refuses(() -> I2pNamingCodec.snapshot(0, Collections.emptyList()));
        assertEquals(Long.MAX_VALUE, I2pNamingCodec.decode(I2pNamingCodec.encode(
                I2pNamingCodec.snapshot(Long.MAX_VALUE, Collections.emptyList()))).generation);
    }

    @Test public void rejectsEveryTruncationBitCorruptionAndTrailingByte() throws Exception {
        final var good = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, Collections.singletonList(entry("a.i2p", 1, "source"))));
        for (int size = 0; size < good.length; size++) {
            final var truncated = Arrays.copyOf(good, size); refuses(() -> I2pNamingCodec.decode(truncated));
        }
        for (final int offset : new int[]{0, 4, 8, 19, 24, good.length - 33, good.length - 1}) {
            final var corrupt = good.clone(); corrupt[offset] ^= 1; refuses(() -> I2pNamingCodec.decode(corrupt));
        }
        refuses(() -> I2pNamingCodec.decode(Arrays.copyOf(good, good.length + 1)));
        refuses(() -> I2pNamingCodec.decode(new byte[I2pNamingCodec.MAX_RECORD_BYTES + 1]));
    }

    @Test public void validDigestDoesNotHideInvalidStructureOrUtf8() throws Exception {
        // Build adversarial records independently of production encoding; recompute integrity so
        // parser checks (not merely the digest) must reject these malformed lengths/order/fields.
        for (final int count : new int[]{-1, 1025, Integer.MAX_VALUE})
            refuses(() -> I2pNamingCodec.decode(raw(1, 1, count, new byte[0])));
        refuses(() -> I2pNamingCodec.decode(raw(2, 1, 0, new byte[0])));
        refuses(() -> I2pNamingCodec.decode(raw(1, 0, 0, new byte[0])));
        refuses(() -> I2pNamingCodec.decode(raw(1, 1, 0, new byte[]{0})));
        for (final int length : new int[]{-1, 254, Integer.MAX_VALUE}) {
            final var fields = new ByteArrayOutputStream(); new DataOutputStream(fields).writeInt(length);
            refuses(() -> I2pNamingCodec.decode(raw(1, 1, 1, fields.toByteArray())));
        }
        for (final int field : new int[]{1, 2}) {
            final var payload = new ByteArrayOutputStream(); final var output = new DataOutputStream(payload);
            final var name = "a.i2p".getBytes(StandardCharsets.UTF_8); output.writeInt(name.length); output.write(name);
            if (field == 2) {
                final var target = destination(1).getBytes(StandardCharsets.UTF_8); output.writeInt(target.length); output.write(target);
            }
            output.writeInt(field == 1 ? 8193 : 4097);
            refuses(() -> I2pNamingCodec.decode(raw(1, 1, 1, payload.toByteArray())));
        }
        final var malformed = fields("a.i2p", destination(1), new byte[]{(byte) 0xc0, (byte) 0xaf});
        refuses(() -> I2pNamingCodec.decode(raw(1, 1, 1, malformed)));
        final var invalidDestination = fields("a.i2p", "invalid", new byte[0]);
        refuses(() -> I2pNamingCodec.decode(raw(1, 1, 1, invalidDestination)));
        final var one = fields("z.i2p", destination(1), new byte[0]);
        for (final var secondName : new String[]{"a.i2p", "z.i2p"}) {
            final var payload = new ByteArrayOutputStream(); payload.write(one);
            payload.write(fields(secondName, destination(2), new byte[0]));
            refuses(() -> I2pNamingCodec.decode(raw(1, 1, 2, payload.toByteArray())));
        }
    }

    private static byte[] fields(final String name, final String destination, final byte[] provenance) throws Exception {
        final var bytes = new ByteArrayOutputStream(); final var output = new DataOutputStream(bytes);
        for (final var field : new byte[][]{name.getBytes(StandardCharsets.UTF_8), destination.getBytes(StandardCharsets.UTF_8), provenance}) {
            output.writeInt(field.length); output.write(field);
        }
        return bytes.toByteArray();
    }
    private static byte[] raw(final int version, final long generation, final int count, final byte[] fields) throws Exception {
        final var bytes = new ByteArrayOutputStream(); final var output = new DataOutputStream(bytes);
        output.writeInt(0x50324e4d); output.writeInt(version); output.writeLong(generation); output.writeInt(count); output.write(fields);
        final var digest = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()); output.write(digest); return bytes.toByteArray();
    }
}
