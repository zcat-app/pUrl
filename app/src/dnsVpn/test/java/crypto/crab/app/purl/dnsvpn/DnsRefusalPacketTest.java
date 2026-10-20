package crypto.crab.app.purl.dnsvpn;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.util.Arrays;
import org.junit.Test;

public final class DnsRefusalPacketTest {
    private static final String HOST = "purl-i2p-vpn-test.example.com";

    @Test public void ipv4RefusalPreservesQuestionAndReturnsToOriginalClient() throws Exception {
        final byte[] request = packet(4, HOST, 1, true), original = request.clone();
        final var reply = DnsRefusalPacket.refuse(request, request.length);
        assertNotNull(reply); assertEquals(HOST, reply.host); assertTrue(reply.isSynthetic());
        assertEquals(4, reply.family); assertEquals(1, reply.type);
        assertArrayEquals(original, request);
        verifyReply(request, reply.packet, 4);
        assertEquals(request.length - 11, reply.packet.length);
        assertEquals(0, word(reply.packet, 38)); // No EDNS record in the reply.
    }
    @Test public void ipv6RefusalHasMandatoryValidPseudoheaderChecksum() throws Exception {
        final byte[] request = packet(6, HOST.replace("example.com", "p046.i2p"), 28, false);
        final var reply = DnsRefusalPacket.refuse(request, request.length);
        assertNotNull(reply); assertEquals(6, reply.family); assertEquals(28, reply.type);
        assertTrue(reply.isSynthetic()); verifyReply(request, reply.packet, 6);
    }
    @Test public void originalNumericTupleSurvivesInputReplyAndGetterBufferMutation() throws Exception {
        for (int family : new int[]{4, 6}) {
            final var input = packet(family, HOST, 1, false);
            final var reply = DnsRefusalPacket.refuse(input, input.length); assertNotNull(reply);
            final byte[] source = InetAddress.getByName(family == 4 ? "192.0.2.1" : "2001:db8::1").getAddress();
            final byte[] destination = InetAddress.getByName(family == 4 ? DnsRefusalPacket.DNS4 : DnsRefusalPacket.DNS6).getAddress();
            assertEquals(43123, reply.sourcePort); assertEquals(53, reply.destinationPort);
            assertArrayEquals(source, reply.sourceAddress()); assertArrayEquals(destination, reply.destinationAddress());
            Arrays.fill(input, (byte) 0); Arrays.fill(reply.packet, (byte) 0);
            Arrays.fill(reply.sourceAddress(), (byte) 0); Arrays.fill(reply.destinationAddress(), (byte) 0);
            assertArrayEquals(source, reply.sourceAddress()); assertArrayEquals(destination, reply.destinationAddress());
            assertEquals(43123, reply.sourcePort); assertEquals(53, reply.destinationPort);
        }
    }
    @Test public void otherNamesAndQueryTypesAreRefusedWithoutSyntheticReceipt() throws Exception {
        final byte[] request = packet(4, "ordinary.example.com", 65, false);
        final var reply = DnsRefusalPacket.refuse(request, request.length);
        assertNotNull(reply); assertFalse(reply.isSynthetic()); assertEquals(65, reply.type);
        verifyReply(request, reply.packet, 4);
    }
    @Test public void everyTruncationAndOversizedPacketIsRefusedByParser() throws Exception {
        for (int version : new int[]{4, 6}) {
            final var request = packet(version, HOST, 1, true);
            for (int length = 0; length < request.length; length++)
                assertNull("version " + version + ", length " + length, DnsRefusalPacket.refuse(request, length));
            assertNull(DnsRefusalPacket.refuse(request, request.length + 1));
        }
        assertNull(DnsRefusalPacket.refuse(new byte[1501], 1501));
        assertNull(DnsRefusalPacket.refuse(null, 40));
        assertNull(DnsRefusalPacket.refuse(new byte[40], -1));
    }
    @Test public void corruptHeaderAndPayloadChecksumsCannotReachResponder() throws Exception {
        for (int version : new int[]{4, 6}) {
            final var request = packet(version, HOST, 1, false);
            request[request.length - 1] ^= 1;
            assertNull(DnsRefusalPacket.refuse(request, request.length));
        }
        final var request = packet(4, HOST, 1, false); request[8] ^= 1;
        assertNull(DnsRefusalPacket.refuse(request, request.length));
    }
    @Test public void udpZeroChecksumAllowedOnlyForIpv4() throws Exception {
        for (int version : new int[]{4, 6}) {
            final var request = packet(version, HOST, 1, false); put(request, (version == 4 ? 20 : 40) + 6, 0);
            if (version == 4) assertNotNull(DnsRefusalPacket.refuse(request, request.length));
            else assertNull(DnsRefusalPacket.refuse(request, request.length));
        }
    }
    @Test public void refusesFragmentsOptionsExtensionsWrongDestinationAndNonDns() throws Exception {
        for (int offset : new int[]{0, 6, 9, 16, 22}) {
            final var request = packet(4, HOST, 1, false);
            request[offset] ^= 1; repair(request, 4);
            assertNull("IPv4 offset " + offset, DnsRefusalPacket.refuse(request, request.length));
        }
        for (int offset : new int[]{6, 24, 42}) {
            final var request = packet(6, HOST, 1, false);
            request[offset] ^= 1; repair(request, 6);
            assertNull("IPv6 offset " + offset, DnsRefusalPacket.refuse(request, request.length));
        }
        final var fragment = packet(4, HOST, 1, false); put(fragment, 6, 0x2000); repair(fragment, 4);
        assertNull(DnsRefusalPacket.refuse(fragment, fragment.length));
    }
    @Test public void refusesDnsAnswersCompressionExtraQuestionsAndMalformedOpt() throws Exception {
        for (int offset : new int[]{30, 32, 34, 36, 38, 40}) {
            final var request = packet(4, HOST, 1, true);
            request[offset] ^= (byte) (offset == 30 ? 0x80 : 0x01); repair(request, 4);
            assertNull("DNS offset " + offset, DnsRefusalPacket.refuse(request, request.length));
        }
        final var compressed = packet(4, HOST, 1, false); compressed[40] = (byte) 0xc0; repair(compressed, 4);
        assertNull(DnsRefusalPacket.refuse(compressed, compressed.length));
        final var extra = packet(4, HOST, 1, true); extra[extra.length - 10] = 1; repair(extra, 4);
        assertNull(DnsRefusalPacket.refuse(extra, extra.length));
    }
    @Test public void boundsDecodedNamesAndRejectsNonAsciiWithoutLoggingThem() throws Exception {
        final String oversized = String.join(".", java.util.Collections.nCopies(5, "a".repeat(63)));
        final var request = packet(4, oversized, 1, false);
        assertNull(DnsRefusalPacket.refuse(request, request.length));
        final var nonAscii = packet(4, HOST, 1, false); nonAscii[41] = (byte) 0xff; repair(nonAscii, 4);
        assertNull(DnsRefusalPacket.refuse(nonAscii, nonAscii.length));
    }

    private static void verifyReply(byte[] request, byte[] reply, int version) {
        final int ip = version == 4 ? 20 : 40, dns = ip + 8;
        assertEquals(53, word(reply, ip)); assertEquals(43123, word(reply, ip + 2));
        assertEquals(reply.length - ip, word(reply, ip + 4));
        assertEquals(0, check(reply, ip, reply.length - ip, pseudo(reply, version)));
        assertNotEquals(0, word(reply, ip + 6));
        assertEquals(0x1234, word(reply, dns)); assertEquals(0x8185, word(reply, dns + 2));
        assertEquals(1, word(reply, dns + 4));
        assertArrayEquals(Arrays.copyOfRange(request, dns + 12, reply.length), Arrays.copyOfRange(reply, dns + 12, reply.length));
        if (version == 4) {
            assertEquals(0, check(reply, 0, ip, 0)); assertEquals(reply.length, word(reply, 2));
            assertArrayEquals(Arrays.copyOfRange(request, 12, 16), Arrays.copyOfRange(reply, 16, 20));
            assertArrayEquals(Arrays.copyOfRange(request, 16, 20), Arrays.copyOfRange(reply, 12, 16));
        } else {
            assertEquals(reply.length - ip, word(reply, 4));
            assertArrayEquals(Arrays.copyOfRange(request, 8, 24), Arrays.copyOfRange(reply, 24, 40));
            assertArrayEquals(Arrays.copyOfRange(request, 24, 40), Arrays.copyOfRange(reply, 8, 24));
        }
    }
    private static byte[] packet(int version, String host, int type, boolean opt) throws Exception {
        final var bytes = new ByteArrayOutputStream();
        final var header = ByteBuffer.allocate(12).putShort((short) 0x1234).putShort((short) 0x0100)
                .putShort((short) 1).putShort((short) 0).putShort((short) 0).putShort((short) (opt ? 1 : 0));
        bytes.write(header.array());
        for (String label : host.split("\\.")) { bytes.write(label.length()); bytes.write(label.getBytes(java.nio.charset.StandardCharsets.US_ASCII)); }
        bytes.write(0); bytes.write(ByteBuffer.allocate(4).putShort((short) type).putShort((short) 1).array());
        if (opt) bytes.write(new byte[]{0, 0, 41, 4, (byte) 0xd0, 0, 0, 0, 0, 0, 0});
        final int ip = version == 4 ? 20 : 40;
        final byte[] packet = new byte[ip + 8 + bytes.size()];
        packet[0] = (byte) (version == 4 ? 0x45 : 0x60);
        if (version == 4) {
            put(packet, 2, packet.length); packet[8] = 64; packet[9] = 17;
            System.arraycopy(InetAddress.getByName("192.0.2.1").getAddress(), 0, packet, 12, 4);
            System.arraycopy(InetAddress.getByName(DnsRefusalPacket.DNS4).getAddress(), 0, packet, 16, 4);
        } else {
            put(packet, 4, packet.length - ip); packet[6] = 17; packet[7] = 64;
            System.arraycopy(InetAddress.getByName("2001:db8::1").getAddress(), 0, packet, 8, 16);
            System.arraycopy(InetAddress.getByName(DnsRefusalPacket.DNS6).getAddress(), 0, packet, 24, 16);
        }
        put(packet, ip, 43123); put(packet, ip + 2, 53); put(packet, ip + 4, packet.length - ip);
        System.arraycopy(bytes.toByteArray(), 0, packet, ip + 8, bytes.size()); repair(packet, version);
        return packet;
    }
    private static void repair(byte[] packet, int version) {
        final int ip = version == 4 ? 20 : 40;
        if (version == 4) { put(packet, 10, 0); put(packet, 10, check(packet, 0, ip, 0)); }
        put(packet, ip + 6, 0); final int value = check(packet, ip, packet.length - ip, pseudo(packet, version));
        put(packet, ip + 6, value == 0 ? 65535 : value);
    }
    private static int pseudo(byte[] packet, int version) {
        int sum = packet.length - (version == 4 ? 20 : 40) + 17;
        for (int i = version == 4 ? 12 : 8; i < (version == 4 ? 20 : 40); i += 2) sum += word(packet, i);
        return sum;
    }
    private static int check(byte[] packet, int start, int length, int initial) {
        final var bytes = ByteBuffer.wrap(packet, start, length);
        int sum = initial;
        while (bytes.remaining() >= 2) sum += bytes.getShort() & 65535;
        if (bytes.hasRemaining()) sum += (bytes.get() & 255) << 8;
        while (sum > 65535) sum = (sum & 65535) + (sum >>> 16);
        return sum ^ 65535;
    }
    private static int word(byte[] bytes, int offset) { return ByteBuffer.wrap(bytes, offset, 2).getShort() & 65535; }
    private static void put(byte[] bytes, int offset, int value) { ByteBuffer.wrap(bytes, offset, 2).putShort((short) value); }
}
