package crypto.crab.app.purl.utils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;

/** One bounded atomic record, independent of unrelated preferences. Pending bytes are inert. */
final class AppearanceStore {
    private AppearanceStore() { }
    static Appearance read(File file) throws IOException {
        try (InputStream input = Files.newInputStream(file.toPath())) {
            byte[] bytes = new byte[7];
            int length = 0;
            while (length < bytes.length) {
                int value = input.read();
                if (value < 0) break;
                bytes[length++] = (byte) value;
            }
            if (length != 6 || bytes[0] != '1' || bytes[1] != ':' || bytes[5] != '\n'
                    || bytes[2] < '0' || bytes[2] > '1' || bytes[3] < '0' || bytes[3] > '2'
                    || bytes[4] < '0' || bytes[4] > '2') return Appearance.defaults();
            return new Appearance(Appearance.Skin.values()[bytes[2] - '0'],
                    Appearance.Mode.values()[bytes[3] - '0'], Appearance.Mode.values()[bytes[4] - '0']);
        } catch (NoSuchFileException missing) { return Appearance.defaults(); }
    }
    static boolean write(File file, Appearance value) {
        return write(file, value, ScreenCaptureStore::writePending,
                (pending, target) -> Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE),
                pending -> Files.deleteIfExists(pending));
    }
    static boolean write(File file, Appearance value, ScreenCaptureStore.PendingWriter writer,
                         ScreenCaptureStore.AtomicInstaller installer, ScreenCaptureStore.PendingCleanup cleanup) {
        if (Thread.currentThread().isInterrupted()) return false;
        final var pending = ScreenCaptureStore.pending(file).toPath();
        try {
            writer.write(pending, new byte[]{'1', ':', (byte)('0' + value.skin().ordinal()),
                    (byte)('0' + value.clearMode().ordinal()), (byte)('0' + value.zorroMode().ordinal()), '\n'});
            if (Thread.currentThread().isInterrupted()) return false;
            installer.install(pending, file.toPath());
            return true;
        } catch (IOException | RuntimeException failed) { return false; }
        finally { try { cleanup.remove(pending); } catch (IOException | RuntimeException ignored) { } }
    }
}
