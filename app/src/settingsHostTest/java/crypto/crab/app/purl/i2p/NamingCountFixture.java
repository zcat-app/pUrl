package crypto.crab.app.purl.i2p;

import static crypto.crab.app.purl.i2p.I2pNamingCodecTest.destination;
import static crypto.crab.app.purl.i2p.I2pNamingCodecTest.entry;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;

/**
 * Excluded host-test fixture: the REAL {@link I2pNamingSession} and {@link I2pNamingStore} over in-memory files and a manually
 * stepped worker, so a Settings screen test can hold an Editor/accept in flight. It grants nothing the production session does not;
 * the in-memory disk models the files only (retirement/locks are not claimed).
 */
public final class NamingCountFixture {
    private final Memory disk = new Memory();
    private final ArrayDeque<Runnable> queue = new ArrayDeque<>();
    public final I2pNamingSession session = new I2pNamingSession(() -> new I2pNamingStore(disk), queue::add);

    /** @param seeded accepted entries already on the disk (-1: never initialized). */
    public NamingCountFixture(int seeded) throws Exception {
        if (seeded < 0) return;
        disk.enrolled = true;
        final var entries = new ArrayList<I2pNamingCodec.Entry>();
        for (int i = 1; i <= seeded; i++) entries.add(entry("name" + i + ".i2p", i, "seed"));
        disk.current = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, entries));
    }
    public void runJobs() { while (!queue.isEmpty()) queue.remove().run(); }
    public int storedEntries() throws IOException { return disk.current == null ? -1 : I2pNamingCodec.decode(disk.current).entries.size(); }
    public int writes() { return disk.writes; }

    /** What opening and closing the names list does: the owner observes the accepted list, then retires. */
    public void observeList() {
        final var editor = session.tryOpen(); if (editor == null) throw new IllegalStateException("busy");
        runJobs(); editor.close(); runJobs();
    }
    /** Start an Add for {@code name<id>.i2p}, stopped before the explicit accept; returns the open Editor. */
    public I2pNamingSession.Editor previewAdd(int id) throws Exception {
        final var editor = session.tryOpen(); if (editor == null) throw new IllegalStateException("busy");
        runJobs();
        editor.preview(I2pNamingSession.Action.ADD, null, "added" + id + ".i2p", destination(id), "host");
        runJobs();
        return editor;
    }
    public void accept(I2pNamingSession.Editor editor) { editor.accept(editor.view().confirmation); }

    private static final class Memory implements I2pNamingStore.Files {
        boolean enrolled; byte[] current, next; long inode = 1; int writes;
        @Override public I2pNamingStore.Disk read() { return new I2pNamingStore.Disk(enrolled, next != null, false, current, current == null ? 0 : 1, inode); }
        @Override public void enroll() { enrolled = true; }
        @Override public void stage(byte[] bytes) throws IOException { if (next != null) throw new IOException("Occupied stage"); next = bytes.clone(); }
        @Override public void replace(I2pNamingStore.Disk expected) { current = next; next = null; inode++; writes++; }
        @Override public void syncDirectory() { }
        @Override public void close() { }
    }
}
