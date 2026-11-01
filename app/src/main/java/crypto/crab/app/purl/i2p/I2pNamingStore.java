package crypto.crab.app.purl.i2p;

import java.io.Closeable;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;

/** Parent-side naming transactions only. No router, UI consent, recovery reset or automatic replay.
 *
 * Integration obligation: close old route admission BEFORE commitAccepted. After any attempted
 * write, keep old authority revoked. Publish a fresh policy only after COMMITTED (or an explicit
 * successful refresh resolving uncertainty), old physical/native retirement, and fresh explicit
 * Start/Load. Keeping a Snapshot reference does not retain route authority. No controller exists here.
 */
public final class I2pNamingStore implements Closeable {
    public enum Status { NEVER_INITIALIZED, PRESENT, CORRUPT, AMBIGUOUS, UNAVAILABLE }
    public enum CommitStatus { COMMITTED, STALE, UNCERTAIN }

    public static final class State {
        public final Status status;
        public final I2pNamingCodec.Snapshot snapshot;
        private final I2pNamingStore owner;
        private final Disk disk;
        private State(final I2pNamingStore owner, final Status status,
                final I2pNamingCodec.Snapshot snapshot, final Disk disk) {
            this.owner = owner; this.status = status; this.snapshot = snapshot; this.disk = disk;
        }
    }
    /** Proposed immutable full set. This object alone has no authority and grants no consent. */
    public static final class Candidate {
        public final I2pNamingCodec.Snapshot proposed;
        public final State previous;
        private final byte[] bytes;
        private boolean spent;
        private Candidate(final State previous, final I2pNamingCodec.Snapshot proposed, final byte[] bytes) {
            this.previous = previous; this.proposed = proposed; this.bytes = bytes;
        }
    }
    public static final class CommitResult {
        public final CommitStatus status;
        public final State state;
        private CommitResult(final CommitStatus status, final State state) { this.status = status; this.state = state; }
    }

    /** Fixed naming namespace only; implementations retain an exclusive OS writer lock until close.
     * read checks inventory/ownership; replace verifies exact old identity/content and staged identity.
     * No backend method is a permission to silently repair or remove unexpected files.
     */
    interface Files extends Closeable {
        Disk read() throws IOException;
        void enroll() throws IOException;
        void stage(byte[] bytes) throws IOException;
        void replace(Disk expected) throws IOException;
        void syncDirectory() throws IOException;
    }
    static final class Disk {
        final boolean enrolled, temporary, ambiguous;
        final byte[] current;
        final long device, inode;
        Disk(final boolean enrolled, final boolean temporary, final boolean ambiguous,
                final byte[] current, final long device, final long inode) {
            this.enrolled = enrolled; this.temporary = temporary; this.ambiguous = ambiguous;
            this.current = current == null ? null : current.clone(); this.device = device; this.inode = inode;
        }
        boolean same(final Disk other) {
            return other != null && enrolled == other.enrolled && temporary == other.temporary
                    && ambiguous == other.ambiguous && device == other.device && inode == other.inode
                    && Arrays.equals(current, other.current);
        }
    }

    private final Files files;
    private boolean uncertain, closed;
    I2pNamingStore(final Files files) { this.files = files; }

    /** Explicit authoritative read; a valid result does not automatically restore an old route.
     * A successful fsync of the directory resolves a prior possible rename before authority is returned.
     */
    public synchronized State refresh() {
        if (closed) return state(Status.UNAVAILABLE, null, null);
        try {
            final var before = files.read();
            final var result = classify(before);
            if (result.status == Status.PRESENT || result.status == Status.NEVER_INITIALIZED) {
                files.syncDirectory();
                final var after = files.read();
                if (!before.same(after)) { uncertain = true; return state(Status.AMBIGUOUS, null, after); }
                uncertain = false;
            } else uncertain = true;
            return result;
        } catch (IOException failure) { uncertain = true; return state(Status.UNAVAILABLE, null, null); }
    }

    /** A valid candidate with byte-identical contents is refused without a new trust decision. */
    static final class UnchangedCandidate extends IOException {
        UnchangedCandidate() { super("Unchanged naming candidate"); }
    }

    /** Pure candidate validation; duplicate names are rejected before a Map could hide them.
     * Caller must show the exact old/new entries and obtain the applicable Add/Replace/Delete consent.
     */
    public synchronized Candidate prepare(final State previous, final Collection<I2pNamingCodec.Entry> entries)
            throws IOException {
        if (closed || uncertain || previous == null || previous.owner != this
                || (previous.status != Status.PRESENT && previous.status != Status.NEVER_INITIALIZED))
            throw new IOException("Naming authority unavailable");
        final long generation = previous.snapshot == null ? 0 : previous.snapshot.generation;
        if (generation == Long.MAX_VALUE) throw new IOException("Naming generation exhausted");
        final var proposed = I2pNamingCodec.snapshot(generation + 1, entries);
        if (previous.snapshot != null && Arrays.equals(previous.disk.current,
                I2pNamingCodec.encode(I2pNamingCodec.snapshot(generation, proposed.entries))))
            throw new UnchangedCandidate();
        return new Candidate(previous, proposed, I2pNamingCodec.encode(proposed));
    }

    /** Call only for this exact explicitly accepted candidate, after closing old route admission.
     * STALE means no write began. UNCERTAIN never asserts that previous disk state is unchanged.
     */
    public synchronized CommitResult commitAccepted(final Candidate candidate) {
        if (closed || uncertain || candidate == null || candidate.previous.owner != this || candidate.spent)
            return new CommitResult(CommitStatus.STALE, state(Status.UNAVAILABLE, null, null));
        candidate.spent = true;
        final Disk before;
        try {
            before = files.read();
            if (!candidate.previous.disk.same(before))
                return new CommitResult(CommitStatus.STALE, classify(before));
        } catch (IOException failure) {
            uncertain = true;
            return new CommitResult(CommitStatus.STALE, state(Status.UNAVAILABLE, null, null));
        }
        // No exception after this point may be described as an unchanged old commit.
        uncertain = true;
        try {
            files.enroll();
            files.stage(candidate.bytes);
            files.replace(before);
            files.syncDirectory();
            final var after = files.read();
            final var result = classify(after);
            if (result.status != Status.PRESENT || !Arrays.equals(candidate.bytes, after.current))
                return new CommitResult(CommitStatus.UNCERTAIN, state(Status.AMBIGUOUS, null, after));
            uncertain = false;
            return new CommitResult(CommitStatus.COMMITTED, result);
        } catch (IOException failure) {
            return new CommitResult(CommitStatus.UNCERTAIN, state(Status.UNAVAILABLE, null, null));
        }
    }

    private State classify(final Disk disk) {
        if (disk.ambiguous || disk.temporary || (!disk.enrolled && disk.current != null)
                || (disk.enrolled && disk.current == null)) return state(Status.AMBIGUOUS, null, disk);
        if (disk.current == null) return state(Status.NEVER_INITIALIZED, null, disk);
        try { return state(Status.PRESENT, I2pNamingCodec.decode(disk.current), disk); }
        catch (IOException invalid) { return state(Status.CORRUPT, null, disk); }
    }
    private State state(final Status status, final I2pNamingCodec.Snapshot snapshot, final Disk disk) {
        return new State(this, status, snapshot, disk);
    }
    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true; uncertain = true; files.close();
    }
}
