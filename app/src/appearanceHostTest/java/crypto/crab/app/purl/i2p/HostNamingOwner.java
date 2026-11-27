package crypto.crab.app.purl.i2p;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * Excluded host-test owner seam: the REAL {@link I2pNamingSession}, {@link I2pNamingStore} and {@link I2pNamingCodec} (all validation,
 * confirmation identity, stale/uncertain handling and generation arithmetic are production code) over a plain-file {@code Files}
 * backend in a throw-away directory, because the production Android backend requires the app's own process. Jobs run only when the test
 * drains them, so READING/PREPARING/COMMITTING are observable real states. This is NOT the Android backend: no no-backup directory, fd
 * identity, fsync or process claim is exercised, and nothing here is a device claim. Installed into the production holder through its
 * private field and always restored.
 */
public final class HostNamingOwner implements AutoCloseable {
    private static final java.lang.reflect.Field INSTANCE = field();
    private final Path directory, current, next, enrolled;
    private final ArrayDeque<Runnable> queue = new ArrayDeque<>();
    private final I2pNamingSession session;
    private final I2pNamingSession previous;
    public int closes;
    public boolean failClose, failSync;

    private static java.lang.reflect.Field field() {
        try { final var f = AndroidI2pNamingSession.class.getDeclaredField("instance"); f.setAccessible(true); return f; }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    /** Installs an owner over {@code directory}; seed first with {@link #seed}, {@link #corrupt} or leave it never-initialised. */
    public HostNamingOwner(Path directory) throws Exception {
        this.directory = directory; Files.createDirectories(directory);
        current = directory.resolve("current"); next = directory.resolve("next"); enrolled = directory.resolve("enrolled");
        final Executor jobs = job -> queue.add(job);
        session = new I2pNamingSession(() -> new I2pNamingStore(new DiskFiles()), jobs);
        synchronized (AndroidI2pNamingSession.class) { previous = (I2pNamingSession) INSTANCE.get(null); INSTANCE.set(null, session); }
    }

    public I2pNamingSession session() { return session; }
    public Path currentFile() { return current; }
    public boolean hasEnrolment() { return Files.exists(enrolled); }

    /** Runs every queued worker job on the calling (test) thread. */
    public void drain() { while (!queue.isEmpty()) queue.remove().run(); }
    public int pending() { return queue.size(); }

    /** Existing accepted record written as bytes, as if an earlier accepted session had committed it. */
    public void seed(long generation, List<I2pNamingCodec.Entry> entries) throws Exception {
        Files.write(enrolled, new byte[0]);
        Files.write(current, I2pNamingCodec.encode(I2pNamingCodec.snapshot(generation, entries)));
    }
    /** An enrolled namespace whose record fails its integrity check (the production store classifies it CORRUPT). */
    public void corrupt(byte[] bytes) throws Exception { Files.write(enrolled, new byte[0]); Files.write(current, bytes); }

    public void keepInterruptedStage() throws IOException { Files.write(next, new byte[]{1}); }

    @Override public void close() throws Exception {
        drain();
        synchronized (AndroidI2pNamingSession.class) { INSTANCE.set(null, previous); }
    }

    private final class DiskFiles implements I2pNamingStore.Files {
        @Override public I2pNamingStore.Disk read() throws IOException {
            final byte[] bytes = Files.exists(current) ? Files.readAllBytes(current) : null;
            final long inode = bytes == null ? 0 : ((Number) Files.getAttribute(current, "unix:ino")).longValue();
            return new I2pNamingStore.Disk(Files.exists(enrolled), Files.exists(next), false, bytes, bytes == null ? 0 : 1, inode);
        }
        @Override public void enroll() throws IOException { Files.write(enrolled, new byte[0]); }
        @Override public void stage(byte[] bytes) throws IOException { Files.write(next, bytes, StandardOpenOption.CREATE_NEW); }
        @Override public void replace(I2pNamingStore.Disk expected) throws IOException {
            Files.move(next, current, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
        @Override public void syncDirectory() throws IOException {
            if (failSync) throw new IOException("Synthetic directory sync failure");
        }
        @Override public void close() throws IOException {
            closes++;
            if (failClose) throw new IOException("Synthetic writer close failure");
        }
    }
}
