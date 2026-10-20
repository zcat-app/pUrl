package crypto.crab.app.purl.dnsvpn;

import java.util.Arrays;
import java.util.Locale;

/** Finite diagnostic DNS REFUSED responder; never resolves or forwards a name. */
public final class DnsRefusalPacket {
    public static final int MTU = 1500;
    public static final String DNS4 = "192.0.2.53", DNS6 = "2001:db8::53";
    private static final byte[] ADDRESS4 = {(byte) 192, 0, 2, 53};
    private static final byte[] ADDRESS6 = {0x20, 1, 0x0d, (byte) 0xb8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0x53};

    private DnsRefusalPacket() { }

    public static final class Reply {
        public final byte[] packet;
        public final String host;
        public final int type, family;
        public final int sourcePort, destinationPort;
        private final byte[] sourceAddress, destinationAddress;
        private Reply(byte[] packet, String host, int type, int family, byte[] original, int ip) {
            this.packet = packet; this.host = host; this.type = type; this.family = family;
            sourcePort = u16(original, ip); destinationPort = u16(original, ip + 2);
            final int size = family == 4 ? 4 : 16;
            final int source = family == 4 ? 12 : 8, destination = family == 4 ? 16 : 24;
            sourceAddress = Arrays.copyOfRange(original, source, source + size);
            destinationAddress = Arrays.copyOfRange(original, destination, destination + size);
        }
        public byte[] sourceAddress() { return sourceAddress.clone(); }
        public byte[] destinationAddress() { return destinationAddress.clone(); }
        public boolean isSynthetic() {
            return host.matches("purl-i2p-[a-z0-9-]+\\.(?:example\\.com|p046\\.i2p|[a-z2-7]{56}\\.onion)");
        }
    }

    /** Null means unsupported/malformed input; the caller counts it and drops it locally. */
    public static Reply refuse(byte[] input, int length) {
        if (input == null || length < 40 || length > MTU || length > input.length) return null;
        final int version = (input[0] & 255) >>> 4;
        final int ip;
        if (version == 4) {
            ip = 20;
            if ((input[0] & 255) != 0x45 || u16(input, 2) != length || input[9] != 17
                    || (u16(input, 6) & 0xbfff) != 0 || !equalsAt(input, 16, ADDRESS4)
                    || checksum(input, 0, 20, 0) != 0) return null;
        } else if (version == 6) {
            ip = 40;
            if (length < 60 || u16(input, 4) != length - ip || input[6] != 17
                    || !equalsAt(input, 24, ADDRESS6)) return null;
        } else return null;
        if (u16(input, ip) == 0 || u16(input, ip + 2) != 53 || u16(input, ip + 4) != length - ip)
            return null;
        final int udpChecksum = u16(input, ip + 6);
        if ((version == 6 && udpChecksum == 0) || (udpChecksum != 0 &&
                checksum(input, ip, length - ip, pseudo(input, version, length - ip)) != 0)) return null;
        final int dns = ip + 8;
        if (length < dns + 17 || (u16(input, dns + 2) & 0xfecf) != 0
                || u16(input, dns + 4) != 1 || u16(input, dns + 6) != 0
                || u16(input, dns + 8) != 0 || u16(input, dns + 10) > 1) return null;
        final var host = new StringBuilder();
        int pos = dns + 12;
        while (pos < length) {
            final int size = input[pos++] & 255;
            if (size == 0) break;
            if (size > 63 || pos + size >= length || host.length() + size + (host.length() == 0 ? 0 : 1) > 253)
                return null;
            if (host.length() != 0) host.append('.');
            for (int i = 0; i < size; i++) {
                final int value = input[pos++] & 255;
                if (!(value >= 'a' && value <= 'z' || value >= 'A' && value <= 'Z'
                        || value >= '0' && value <= '9' || value == '-' || value == '_')) return null;
                host.append((char) value);
            }
        }
        if (host.length() == 0 || pos + 4 > length || input[pos - 1] != 0) return null;
        final int type = u16(input, pos), klass = u16(input, pos + 2);
        if (type == 0 || klass != 1) return null;
        pos += 4;
        final int questionEnd = pos;
        if (u16(input, dns + 10) == 1) {
            // A single EDNS OPT is accepted and stripped; no name compression or RR walking.
            if (pos + 11 > length || input[pos] != 0 || u16(input, pos + 1) != 41
                    || pos + 11 + u16(input, pos + 9) != length) return null;
        } else if (pos != length) return null;

        final byte[] response = Arrays.copyOf(input, questionEnd);
        if (version == 4) {
            swap(response, 12, 16, 4);
            put16(response, 2, response.length);
            response[8] = 64; put16(response, 10, 0);
            put16(response, 10, checksum(response, 0, ip, 0));
        } else {
            swap(response, 8, 24, 16);
            put16(response, 4, response.length - ip); response[7] = 64;
        }
        swap(response, ip, ip + 2, 2);
        put16(response, ip + 4, response.length - ip); put16(response, ip + 6, 0);
        // Preserve transaction ID, question, RD/CD; REFUSED with no answer/additional records.
        put16(response, dns + 2, 0x8085 | (u16(input, dns + 2) & 0x0110));
        put16(response, dns + 10, 0);
        final int value = checksum(response, ip, response.length - ip, pseudo(response, version, response.length - ip));
        put16(response, ip + 6, value == 0 ? 0xffff : value);
        return new Reply(response, host.toString().toLowerCase(Locale.ROOT), type, version, input, ip);
    }

    private static boolean equalsAt(byte[] input, int offset, byte[] value) {
        for (int i = 0; i < value.length; i++) if (input[offset + i] != value[i]) return false;
        return true;
    }
    private static void swap(byte[] bytes, int first, int second, int count) {
        for (int i = 0; i < count; i++) {
            final byte value = bytes[first + i]; bytes[first + i] = bytes[second + i]; bytes[second + i] = value;
        }
    }
    private static int u16(byte[] bytes, int offset) {
        return (bytes[offset] & 255) * 256 + (bytes[offset + 1] & 255);
    }
    private static void put16(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte) (value >>> 8); bytes[offset + 1] = (byte) value;
    }
    private static long pseudo(byte[] bytes, int version, int length) {
        long sum = length + 17;
        for (int i = version == 4 ? 12 : 8; i < (version == 4 ? 20 : 40); i += 2) sum += u16(bytes, i);
        return sum;
    }
    private static int checksum(byte[] bytes, int offset, int length, long initial) {
        long sum = initial;
        final int end = offset + length;
        for (int i = offset; i < end; i += 2) sum += (bytes[i] & 255) * 256 + (i + 1 < end ? bytes[i + 1] & 255 : 0);
        while ((sum >>> 16) != 0) sum = (sum & 65535) + (sum >>> 16);
        return (int) (~sum & 65535);
    }
}
