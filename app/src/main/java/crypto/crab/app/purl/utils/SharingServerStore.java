package crypto.crab.app.purl.utils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/** Single bounded canonical pair. Only an atomically installed target record is authority. */
final class SharingServerStore {
    static final int RECORD_LIMIT = SharingServerConfig.MAILBOX_LIMIT + SharingServerConfig.FILE_HOST_LIMIT + 64;
    private SharingServerStore() { }
    static SharingServerConfig read(File file) throws IOException {
        final InputStream opened;
        try { opened = Files.newInputStream(file.toPath()); }
        catch (NoSuchFileException absent) { return SharingServerConfig.official(); }
        try (InputStream input = opened) {
            final var output = new ByteArrayOutputStream(); final var chunk = new byte[128];
            int count;
            while ((count = input.read(chunk, 0, Math.min(chunk.length, RECORD_LIMIT + 1 - output.size()))) != -1) {
                if (count <= 0) throw new IOException("Invalid sharing record read");
                output.write(chunk, 0, count);
                if (output.size() > RECORD_LIMIT) throw new IOException("Oversized sharing record");
            }
            final var bytes = output.toByteArray();
            for (final byte value : bytes) if (value != '\n' && (value < 32 || value > 126)) throw new IOException("Non-ASCII sharing record");
            final var fields = new String(bytes, StandardCharsets.US_ASCII).split("\n", -1);
            if (fields.length != 6 || !"1".equals(fields[0]) || !fields[5].isEmpty()) throw new IOException("Invalid sharing record fields");
            final SharingServerConfig config;
            if ("OFFICIAL".equals(fields[1])) config = SharingServerConfig.official();
            else if ("CUSTOM".equals(fields[1])) {
                try { config = SharingServerConfig.custom(fields[2], fields[3], fields[4]); }
                catch (SharingServerConfig.Invalid invalid) { throw new IOException("Invalid sharing record endpoints", invalid); }
            } else throw new IOException("Unknown sharing mode");
            if (!Arrays.equals(bytes, record(config))) throw new IOException("Noncanonical sharing record");
            return config;
        }
    }
    static boolean write(File file, SharingServerConfig config) {
        return write(file, config, ScreenCaptureStore::writePending,
                (pending, target) -> Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE),
                pending -> Files.deleteIfExists(pending));
    }
    /** Reuse the existing atomic setting leaf-I/O pattern; no global fault switches or alternate authority. */
    static boolean write(File file, SharingServerConfig config, ScreenCaptureStore.PendingWriter writer,
            ScreenCaptureStore.AtomicInstaller installer, ScreenCaptureStore.PendingCleanup cleanup) {
        if (config == null) throw new IllegalArgumentException("Missing sharing configuration");
        if (Thread.currentThread().isInterrupted()) return false;
        final var bytes = record(config); final var pending = pending(file).toPath();
        try {
            writer.write(pending, bytes); // Existing writer returns only after sync and successful close.
            if (Thread.currentThread().isInterrupted()) return false;
            installer.install(pending, file.toPath());
            return true; // No late cleanup/interruption can retract a successful atomic install.
        } catch (IOException | RuntimeException failure) { return false; }
        finally { try { cleanup.remove(pending); } catch (IOException | RuntimeException ignored) { /* Never read pending. */ } }
    }
    static File pending(File file) { return new File(file.getPath() + ".pending"); }
    private static byte[] record(SharingServerConfig config) {
        return ("1\n" + config.mode().name() + "\n" + config.mailboxUrl() + "\n" + config.fileRelay().host()
                + "\n" + config.fileRelay().port() + "\n").getBytes(StandardCharsets.US_ASCII);
    }
}
