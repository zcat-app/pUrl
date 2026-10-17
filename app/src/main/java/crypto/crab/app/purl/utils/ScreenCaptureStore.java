package crypto.crab.app.purl.utils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** One private boolean record. Pending bytes never authorize a setting. */
final class ScreenCaptureStore {
    private ScreenCaptureStore() { }

    static boolean read(final File file) throws IOException {
        try (InputStream input = Files.newInputStream(file.toPath())) {
            final byte[] record = new byte[4];
            for (int i = 0; i < record.length; i++) {
                final int value = input.read();
                if (value < 0) throw new IOException("Incomplete screen policy");
                record[i] = (byte) value;
            }
            if (input.read() != -1 || record[0] != '1' || record[1] != ':'
                    || (record[2] != '0' && record[2] != '1') || record[3] != '\n') {
                throw new IOException("Invalid screen policy");
            }
            return record[2] == '1';
        } catch (NoSuchFileException absent) {
            return true;
        }
    }

    static boolean write(final File file, final boolean enabled) {
        return write(file, enabled, ScreenCaptureStore::writePending,
                (pending, target) -> Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE),
                pending -> Files.deleteIfExists(pending));
    }

    /** Per-call leaf operations permit failure tests without global production switches. */
    static boolean write(final File file, final boolean enabled, final PendingWriter writer,
                         final AtomicInstaller installer, final PendingCleanup cleanup) {
        if (Thread.currentThread().isInterrupted()) return false;
        final Path pending = pending(file).toPath();
        try {
            writer.write(pending, new byte[]{'1', ':', (byte) (enabled ? '1' : '0'), '\n'});
            if (Thread.currentThread().isInterrupted()) return false;
            installer.install(pending, file.toPath());
            // Acceptance is the successful atomic install. Nothing afterwards can reject it.
            return true;
        } catch (IOException | RuntimeException failure) {
            return false;
        } finally {
            try { cleanup.remove(pending); }
            catch (IOException | RuntimeException ignored) { /* Pending bytes are never read. */ }
        }
    }

    static File pending(final File file) { return new File(file.getPath() + ".pending"); }

    static void writePending(final Path pending, final byte[] record) throws IOException {
        try (FileOutputStream output = new FileOutputStream(pending.toFile())) {
            output.write(record);
            output.flush();
            output.getFD().sync();
        }
    }

    @FunctionalInterface interface PendingWriter {
        void write(Path pending, byte[] record) throws IOException;
    }
    @FunctionalInterface interface AtomicInstaller {
        void install(Path pending, Path target) throws IOException;
    }
    @FunctionalInterface interface PendingCleanup {
        void remove(Path pending) throws IOException;
    }
}
