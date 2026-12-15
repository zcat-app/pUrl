package crypto.crab.app.purl.ui;

import android.content.Context;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Isolate a disposable instrumentation record and put back the exact original on close. */
public final class WebDnsTestRecord implements AutoCloseable {
    private final Path file, backup;
    final Path staging;

    public WebDnsTestRecord(Context context) throws IOException {
        file = context.getNoBackupFilesDir().toPath().resolve("nym-dns-v1");
        staging = file.resolveSibling("nym-dns-v1.pending");
        backup = file.resolveSibling("nym-dns-v1.test-original");
        if (Files.exists(staging) || Files.exists(backup)) throw new IOException("DNS record busy");
        if (Files.exists(file)) Files.move(file, backup, StandardCopyOption.ATOMIC_MOVE);
    }

    @Override public void close() throws IOException {
        synchronized (crypto.crab.app.purl.nym.WebDnsPreferences.class) {
            Files.deleteIfExists(staging);
            if (Files.exists(backup)) Files.move(backup, file, StandardCopyOption.ATOMIC_MOVE);
            else Files.deleteIfExists(file);
        }
    }
}
