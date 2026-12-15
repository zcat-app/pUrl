package crypto.crab.app.purl.utils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.function.UnaryOperator;

/** Single main-process authority. A candidate is never visible until atomic installation. */
final class BrowsingStore {
    record Choices(boolean tor, boolean scripts, boolean safe, String language) {
        Choices {
            if (!Set.of("cs", "en", "es", "ru").contains(language))
                throw new IllegalArgumentException("Invalid language");
        }
    }

    private final File file;
    private volatile Choices confirmed;
    private boolean legacyOnly;
    private final boolean unreadable;

    BrowsingStore(File file, java.util.function.Supplier<Choices> legacy, String fallback) {
        this.file = file;
        boolean failed = false;
        try {
            confirmed = read(file);
        } catch (NoSuchFileException missing) {
            try {
                confirmed = legacy.get();
                // If migration fails, legacy remains authoritative until the next successful edit.
                legacyOnly = true;
            } catch (RuntimeException invalid) { failed = true; }
        } catch (IOException | RuntimeException invalid) { failed = true; }
        unreadable = failed;
        if (failed) confirmed = new Choices(true, false, true, fallback);
    }

    private static Choices read(File file) throws IOException {
        try (var in = Files.newInputStream(file.toPath())) {
            int version = in.read(), flags = in.read(), a = in.read(), b = in.read();
            if (version != 1 || flags < 0 || flags > 7 || in.read() != (flags ^ 255) || in.read() != -1)
                throw new IOException("Invalid browsing settings");
            return new Choices((flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0,
                    new String(new char[]{(char) a, (char) b}));
        }
    }

    boolean unreadable() { return unreadable; }
    Choices get() { return confirmed; }

    synchronized boolean update(UnaryOperator<Choices> edit) {
        if (unreadable) return false;
        final Choices next = edit.apply(confirmed);
        if (!legacyOnly && next.equals(confirmed)) return true;
        if (!install(next)) return false;
        legacyOnly = false;
        confirmed = next;
        return true;
    }

    private boolean install(Choices next) {
        if (Thread.currentThread().isInterrupted()) return false;
        final var pending = new File(file.getPath() + ".new").toPath();
        try {
            int flags = (next.tor ? 1 : 0) | (next.scripts ? 2 : 0) | (next.safe ? 4 : 0);
            ScreenCaptureStore.writePending(pending, new byte[]{1, (byte) flags,
                    (byte) next.language.charAt(0), (byte) next.language.charAt(1), (byte) ~flags});
            if (Thread.currentThread().isInterrupted()) return false;
            Files.move(pending, file.toPath(), StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException | RuntimeException failed) { return false; }
        finally { try { Files.deleteIfExists(pending); } catch (IOException | RuntimeException ignored) { } }
    }
}
