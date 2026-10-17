package crypto.crab.app.purl.i2p;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Durable internal provenance only; this codec cannot prove descriptor confinement or death. */
final class I2pWriterRecord {
    static final int MAX_BYTES = 512;
    static final String POLICY = "EARLY-FD1024-THREADS-ONLY-NO-STATE-DELEGATION-2";
    final String boot, epoch, nonce;
    final int uid, pid;
    final long ticks, device, inode;

    I2pWriterRecord(String boot, int uid, int pid, long ticks, String epoch, String nonce,
                    long device, long inode) throws IOException {
        if (boot == null || !boot.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")
                || uid < 10000 || pid <= 0 || ticks <= 0 || device < 0 || inode <= 0
                || epoch == null || !epoch.matches("[a-f0-9]{32}") || nonce == null || !nonce.matches("[a-f0-9]{32}"))
            throw new IOException("Invalid writer provenance");
        this.boot = boot; this.uid = uid; this.pid = pid; this.ticks = ticks;
        this.epoch = epoch; this.nonce = nonce; this.device = device; this.inode = inode;
    }

    byte[] encode() {
        return ("PURL-I2P-WRITER-1\n" + POLICY + "\n" + boot + "\n" + uid + "\n" + pid + "\n" + ticks + "\n"
                + epoch + "\n" + nonce + "\n" + device + "\n" + inode + "\n").getBytes(StandardCharsets.US_ASCII);
    }

    static I2pWriterRecord decode(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES) throw new IOException("Writer record bound");
        for (byte value : bytes) if (value < 0 || value == 0) throw new IOException("Writer record encoding");
        final var fields = new String(bytes, StandardCharsets.US_ASCII).split("\n", -1);
        if (fields.length != 11 || !"PURL-I2P-WRITER-1".equals(fields[0]) || !POLICY.equals(fields[1])
                || !fields[10].isEmpty()) throw new IOException("Unsupported writer record");
        try {
            final var record = new I2pWriterRecord(fields[2], Integer.parseInt(fields[3]), Integer.parseInt(fields[4]),
                    Long.parseLong(fields[5]), fields[6], fields[7], Long.parseLong(fields[8]), Long.parseLong(fields[9]));
            if (!Arrays.equals(bytes, record.encode())) throw new IOException("Noncanonical writer record");
            return record;
        } catch (NumberFormatException invalid) { throw new IOException("Writer numeric fields", invalid); }
    }

    boolean matches(String boot, int uid, int pid, long ticks, String epoch, String nonce, long device, long inode) {
        return this.boot.equals(boot) && this.uid == uid && this.pid == pid && this.ticks == ticks
                && this.epoch.equals(epoch) && this.nonce.equals(nonce) && this.device == device && this.inode == inode;
    }
}
