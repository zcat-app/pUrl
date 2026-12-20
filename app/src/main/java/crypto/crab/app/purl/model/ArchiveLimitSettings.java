package crypto.crab.app.purl.model;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Worker-only preference for newly admitted archives. A record cannot enable a profile. */
public final class ArchiveLimitSettings {
    private ArchiveLimitSettings() {}

    public static boolean available() {
        return ArchiveLimits.current().supportedBytes > ArchiveLimits.CURRENT_BYTES;
    }

    private static AtomicFile record(Context context) throws IOException {
        if (!available()) throw new IOException("Archive preference unavailable");
        return new AtomicFile(new File(context.getFilesDir(), "archive-limit-v1"));
    }

    /** Resolve once on the operation owner. No user preference is consulted in v12. */
    public static ArchiveLimits snapshot(Context context) throws IOException {
        if (!available()) return ArchiveLimits.current();
        try { return ArchiveLimits.snapshot(() -> read(context)); }
        catch (IOException | RuntimeException failure) {
            throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.SETTING, failure);
        }
    }

    public static synchronized int read(Context context) throws IOException {
        final var file = record(context);
        // Open only the committed inode. AtomicFile.openRead() may remove another
        // process's in-flight .new file. This record never used legacy backups.
        try (final var input = new java.io.FileInputStream(file.getBaseFile())) {
            final var bytes = new byte[5];
            int count = 0;
            while (count < bytes.length) {
                final int n = input.read(bytes, count, bytes.length - count);
                if (n < 0) break;
                if (n == 0) throw new IOException("Archive preference read stalled");
                count += n;
            }
            return switch (new String(bytes, 0, count, StandardCharsets.US_ASCII)) {
                case "64\n" -> 64;
                case "128\n" -> 128;
                default -> throw new IOException("Invalid archive preference");
            };
        } catch (FileNotFoundException missing) {
            if (!java.nio.file.Files.notExists(file.getBaseFile().toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
                    || !context.getFilesDir().isDirectory()) throw missing;
            return 64;
        }
    }

    public static synchronized void save(Context context, int mib) throws IOException {
        if (mib != 64 && mib != 128) throw new IllegalArgumentException("Invalid archive limit");
        final var file = record(context);
        final var output = file.startWrite();
        try {
            output.write((mib + "\n").getBytes(StandardCharsets.US_ASCII));
            output.getFD().sync();
            file.finishWrite(output);
        } catch (IOException | RuntimeException failure) {
            file.failWrite(output);
            throw failure;
        }
        if (read(context) != mib) throw new IOException("Archive preference not preserved");
    }
}
