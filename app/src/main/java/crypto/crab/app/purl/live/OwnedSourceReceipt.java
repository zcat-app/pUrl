package crypto.crab.app.purl.live;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.UUID;

/** Bounded v2 parsing only. Its model inputs/values grant no Binder, JNI or content authority. */
final class OwnedSourceReceipt {
    static final int MAGIC = 0x504f5332, OPEN = 8, READ = 9, FINISH = 10, CANCEL = 11, VERIFY = 12;
    static final int CHUNK = 32768, VERIFY_STEP = 1024*1024, ENVELOPE = 204;
    interface ReplyBudget { void charge(int count) throws IOException; }
    interface Input {
        int size();
        boolean hasDescriptors();
        int available();
        int integer() throws IOException;
        long wide() throws IOException;
        /** Prefix was consumed; implementations also consume platform alignment. */
        void bytes(byte[] value) throws IOException;
    }
    final int command;
    final long[] status, facts;
    final byte[] digest, payload;
    private OwnedSourceReceipt(int command, long[] status, long[] facts, byte[] digest, byte[] payload) {
        this.command = command; this.status = status; this.facts = facts;
        this.digest = digest; this.payload = payload;
    }
    static OwnedSourceReceipt decode(Input input, int command, int maximum) throws IOException {
        return decode(input, command, maximum, 2);
    }
    static OwnedSourceReceipt decode(Input input, int command, int maximum, int version) throws IOException {
        return decode(input, command, maximum, version, null);
    }
    static OwnedSourceReceipt decode(Input input, int command, int maximum, int version, ReplyBudget budget) throws IOException {
        if (version != 2 && version != 3) throw refused();
        if (input == null || command < OPEN || command > VERIFY || maximum < 0 || maximum > CHUNK
                || input.hasDescriptors() || input.size() < ENVELOPE
                || input.size() > ENVELOPE + ((maximum + 3) & ~3)) throw refused();
        if (input.integer() != MAGIC || input.integer() != version || input.integer() != command) throw refused();
        final var status = longs(input, 12); final var facts = longs(input, 6);
        if (input.integer() != 32 || input.available() < 36) throw refused();
        final var digest = new byte[32]; input.bytes(digest);
        final int length = input.integer();
        if (length < 0 || length > maximum || input.available() != ((length + 3) & ~3)) throw refused();
        if (budget != null) budget.charge(length); // BEFORE byte allocation; failure/late bytes are never refunded.
        final var payload = new byte[length]; input.bytes(payload);
        if (input.available() != 0) throw refused();
        return new OwnedSourceReceipt(command, status, facts, digest, payload);
    }
    private static long[] longs(Input input, int count) throws IOException {
        if (input.integer() != count || input.available() < count * 8) throw refused();
        final var result = new long[count];
        for (int i = 0; i < count; i++) result[i] = input.wide();
        return result;
    }
    static void checkStatus(long[] value, long high, long low, long pid, long sequence) throws IOException {
        if (value == null || value.length != 12 || value[0] != 0 || value[1] != high || value[2] != low
                || value[3] != pid || pid <= 0 || pid > Integer.MAX_VALUE || value[9] != 0
                || value[11] != sequence || sequence < 0) throw refused();
        final var epoch = new UUID(high, low);
        if (epoch.version() != 4 || epoch.variant() != 2) throw refused();
        for (int index : new int[]{4, 5, 6, 7, 8, 10}) if (value[index] < 0) throw refused();
    }
    void check(long high, long low, long pid, long sequence, long allocation, long length,
            byte[] expectedDigest, long[] expectedFacts) throws IOException {
        checkStatus(status, high, low, pid, sequence);
        if (facts[0] != allocation || allocation <= 0 || status[10] != allocation
                || facts[1] <= 0 || facts[2] <= 0 || facts[3] <= 0 || facts[4] <= 0
                || facts[5] != length || length < 0 || length > LiveFilePolicy.MAX_BYTES
                || expectedDigest == null || expectedDigest.length != 32
                || !MessageDigest.isEqual(digest, expectedDigest)
                || expectedFacts != null && !Arrays.equals(facts, expectedFacts)) throw refused();
        if (command != READ && payload.length != 0) throw refused();
    }
    static IOException refused() { return new IOException("Owned source receipt refused"); }
}
