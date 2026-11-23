package crypto.crab.app.purl.nym;

import android.content.Context;
import android.os.Process;

import crypto.crab.app.purl.i2p.I2pProcessIdentity;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Local process-ownership record. It contains no settings, URLs, or Nym identity. */
final class NymWorkerOwnership {
    private static final Object PROCESS_LOCK = new Object();
    private static final int MAX_RECORD_BYTES = 128;

    interface Kernel {
        String bootId() throws IOException;
        I2pProcessIdentity.Snapshot ownWorker() throws Exception;
        boolean retired(I2pProcessIdentity.Snapshot worker) throws Exception;
    }

    private enum Phase { PENDING, BOUND, FENCED }

    private record Record(String boot, String epoch, Phase phase, I2pProcessIdentity.Snapshot worker) { }

    private final Path root;
    private final Path recordPath;
    private final int uid;
    private final Kernel kernel;

    static NymWorkerOwnership open(Context context) {
        return new NymWorkerOwnership(context.getNoBackupFilesDir().toPath(), Process.myUid(), new Kernel() {
            @Override public String bootId() throws IOException { return I2pProcessIdentity.bootId(); }
            @Override public I2pProcessIdentity.Snapshot ownWorker() throws Exception {
                if (!NymWorkerService.isWorkerProcess(context.getPackageName())) {
                    throw new IOException("Private Nym worker required");
                }
                return I2pProcessIdentity.read(Process.myPid(), Process.myUid());
            }
            @Override public boolean retired(I2pProcessIdentity.Snapshot worker) throws Exception {
                return I2pProcessIdentity.retired(worker);
            }
        });
    }

    NymWorkerOwnership(Path root, int uid, Kernel kernel) {
        this.root = root;
        this.recordPath = root.resolve("nym-worker-v1");
        this.uid = uid;
        this.kernel = kernel;
    }

    /** Publish a new epoch before binding. An older pending epoch loses all ability to claim. */
    boolean reserve(String epoch) throws Exception {
        requireEpoch(epoch);
        return transact((current, boot) -> {
            if (current != null && current.phase == Phase.BOUND && current.boot.equals(boot)
                    && !kernel.retired(current.worker)) return false;
            write(new Record(boot, epoch, Phase.PENDING, null));
            return true;
        });
    }

    /** Claim before returning a Binder. No verifier, native start or destination effects precede this. */
    boolean claim(String epoch) throws Exception {
        requireEpoch(epoch);
        return transact((current, boot) -> {
            if (!matches(current, boot, epoch) || current.phase != Phase.PENDING) return false;
            final var worker = kernel.ownWorker();
            if (worker.uid != uid) throw new IOException("Unexpected Nym worker UID");
            write(new Record(boot, epoch, Phase.BOUND, worker));
            return true;
        });
    }

    /** Fence an unclaimed epoch or observe retirement of the exact published process. */
    boolean retire(String epoch) throws Exception {
        requireEpoch(epoch);
        return transact((current, boot) -> {
            if (!matches(current, boot, epoch)) return false;
            if (current.phase == Phase.FENCED) return true;
            if (current.phase == Phase.BOUND && !kernel.retired(current.worker)) return false;
            // Persist a positive retirement before releasing this epoch. Its PID may be reused.
            write(new Record(boot, epoch, Phase.FENCED, null));
            return true;
        });
    }

    private static boolean matches(Record current, String boot, String epoch) {
        return current != null && current.boot.equals(boot) && current.epoch.equals(epoch);
    }

    private interface Transaction { boolean run(Record current, String boot) throws Exception; }

    private boolean transact(Transaction transaction) throws Exception {
        // Serialize all opens in this process as well as locking between the two Android processes.
        synchronized (PROCESS_LOCK) {
            try (final var channel = FileChannel.open(root.resolve("nym-worker-v1.lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                 final var lock = channel.tryLock()) {
                if (lock == null) return false;
                final String boot = kernel.bootId();
                requireBoot(boot);
                return transaction.run(read(), boot);
            }
        }
    }

    private Record read() throws IOException {
        final byte[] bytes = new byte[MAX_RECORD_BYTES + 1];
        int count = 0;
        try (final var input = Files.newInputStream(recordPath, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            while (count < bytes.length) {
                final int next = input.read(bytes, count, bytes.length - count);
                if (next < 0) break;
                if (next == 0) throw new IOException("Stalled Nym worker record read");
                count += next;
            }
        } catch (NoSuchFileException empty) {
            return null;
        }
        final String text = new String(bytes, 0, count, StandardCharsets.US_ASCII);
        final String[] fields = text.split("\n", -1);
        if (count > MAX_RECORD_BYTES || fields.length != 6 || !fields[5].isEmpty()) {
            throw new IOException("Malformed Nym worker record");
        }
        requireBoot(fields[0]);
        requireEpoch(fields[1]);
        try {
            final Phase phase = Phase.valueOf(fields[2]);
            if (phase == Phase.BOUND) {
                final var worker = I2pProcessIdentity.retained(Integer.parseInt(fields[3]), uid,
                        Long.parseLong(fields[4]));
                return new Record(fields[0], fields[1], phase, worker);
            }
            if (!fields[3].isEmpty() || !fields[4].isEmpty()) throw new IOException("Unexpected worker identity");
            return new Record(fields[0], fields[1], phase, null);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Malformed Nym worker identity", invalid);
        }
    }

    private void write(Record record) throws IOException {
        final Path staged = root.resolve("nym-worker-v1.new");
        final String identity = record.worker == null ? "\n" : record.worker.pid + "\n" + record.worker.startTicks;
        final var bytes = ByteBuffer.wrap((record.boot + "\n" + record.epoch + "\n" + record.phase + "\n"
                + identity + "\n").getBytes(StandardCharsets.US_ASCII));
        try (final var output = FileChannel.open(staged, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
            while (bytes.hasRemaining()) output.write(bytes);
            output.force(true);
        }
        Files.move(staged, recordPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        try (final var directory = FileChannel.open(root, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            directory.force(true);
        }
    }

    private static void requireEpoch(String epoch) throws IOException {
        if (epoch == null || !epoch.matches("[a-f0-9]{32}")) throw new IOException("Invalid Nym worker epoch");
    }

    private static void requireBoot(String boot) throws IOException {
        if (boot == null || !boot.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")) {
            throw new IOException("Invalid Nym worker boot identity");
        }
    }
}
