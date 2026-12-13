package crypto.crab.app.purl.i2p;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.concurrent.Executor;

/** One process naming editor/writer. No router, automatic recovery or route retirement proof.
 * Future controllers MUST acquire RouteUse here and release it only after their independently
 * authenticated process/native retirement. A revocation never means those barriers completed.
 */
public final class I2pNamingSession {
    public enum Action { ADD, REPLACE, DELETE, INITIALIZE_EMPTY, CLEAR_ALL }
    public enum Phase { READING, READY, PREPARING, CONFIRMING, COMMITTING, COMMITTED,
        INVALID, STALE, UNCERTAIN, FIRST_USE_BLOCKED, UNAVAILABLE, CLOSE_FAILED, ROUTE_BLOCKED, CLOSED }
    public enum InvalidReason { NONE, MAPPING, UNCHANGED }
    interface Factory {
        I2pNamingStore open() throws IOException;
        default boolean firstUseAllowed() { return true; }
    }
    static final class OwnerCloseFailure extends IOException {
        OwnerCloseFailure(Throwable cause) { super("Naming owner retirement unavailable", cause); }
    }
    private interface Work { void run() throws IOException; }
    public static final class View {
        public final Phase phase;
        public final I2pNamingStore.Status status;
        public final I2pNamingCodec.Snapshot snapshot;
        public final Confirmation confirmation;
        public final InvalidReason invalidReason;
        private View(Phase phase, I2pNamingStore.Status status, I2pNamingCodec.Snapshot snapshot, Confirmation confirmation) {
            this(phase, status, snapshot, confirmation, phase == Phase.INVALID ? InvalidReason.MAPPING : InvalidReason.NONE);
        }
        private View(Phase phase, I2pNamingStore.Status status, I2pNamingCodec.Snapshot snapshot,
                Confirmation confirmation, InvalidReason invalidReason) {
            this.phase = phase; this.status = status; this.snapshot = snapshot; this.confirmation = confirmation;
            this.invalidReason = invalidReason;
        }
    }
    public static final class Confirmation {
        public final Action action;
        public final I2pNamingCodec.Entry oldEntry, newEntry;
        public final I2pNamingCodec.Snapshot proposed;
        private final I2pNamingStore.Candidate candidate;
        private Confirmation(Action action, I2pNamingCodec.Entry oldEntry, I2pNamingCodec.Entry newEntry,
                I2pNamingStore.Candidate candidate) {
            this.action = action; this.oldEntry = oldEntry; this.newEntry = newEntry;
            this.candidate = candidate; proposed = candidate.proposed;
        }
    }
    private final Factory factory;
    private final Executor worker;
    // Package-private constructor-only scheduling seam; ordinary callers have no callback.
    private final Runnable afterJobHandoff;
    private final ArrayList<Watch> watches = new ArrayList<>();
    private final IdentityHashMap<RouteUse, Boolean> routes = new IdentityHashMap<>();
    private Editor active;
    private long revision;
    private I2pNamingCodec.Snapshot authority;
    private byte[] authorityBytes;
    private boolean writerBlocked;

    I2pNamingSession(Factory factory, Executor worker) { this(factory, worker, null); }
    I2pNamingSession(Factory factory, Executor worker, Runnable afterJobHandoff) {
        this.factory = factory; this.worker = worker; this.afterJobHandoff = afterJobHandoff;
    }
    /** No disk/lock wait on caller. Null means another editor/job or uncertain writer retirement. */
    public Editor tryOpen() { return tryOpenOrRetiring().editor; }

    static final class OpenAttempt {
        final Editor editor;
        final boolean retiring;
        private OpenAttempt(Editor editor, boolean retiring) { this.editor = editor; this.retiring = retiring; }
    }

    /** Atomically opens an Editor or reports whether an active Editor is currently retiring. */
    OpenAttempt tryOpenOrRetiring() {
        final Editor editor;
        synchronized (this) {
            if (active != null || writerBlocked) {
                return new OpenAttempt(null, active != null && active.closeRequested && !writerBlocked);
            }
            editor = new Editor(); active = editor; editor.job = true;
        }
        editor.submit(() -> {
            editor.store = factory.open(); editor.state = editor.store.refresh();
            final var observed = editor.state.snapshot == null ? null : I2pNamingCodec.encode(editor.state.snapshot);
            synchronized (I2pNamingSession.this) {
                if (authority != null && !Arrays.equals(authorityBytes, observed)) invalidateAuthority();
            }
            if (editor.blockedFirstUse()) return;
            editor.set(Phase.READY, editor.state.status, editor.state.snapshot, null);
        });
        changed();
        return new OpenAttempt(editor, false);
    }
    /**
     * Display-only observation, no I/O, lock, Editor, revision or route effect: the entry count of the last accepted snapshot this process
     * observed, or -1 when unknown (never observed, an Editor/commit in flight, any error, stale/uncertain result, blocked writer,
     * NEVER_INITIALIZED or unreadable storage). Unknown is never zero. It is the same authority snapshot {@link #tryJoin} trusts, so it is
     * invalidated at exactly the same points; it grants nothing and must not be used for admission.
     */
    public synchronized int observedAcceptedCount() {
        return active != null || writerBlocked || authority == null ? -1 : authority.entries.size();
    }
    // A Visit may show its Start decision only after this exact reader/writer released.
    // It still has to re-read authority on acceptance. This check grants no RouteUse.
    synchronized long observedRevision(I2pNamingCodec.Snapshot snapshot) {
        return snapshot != null && snapshot == authority && active == null && !writerBlocked ? revision : -1;
    }
    synchronized boolean stillObserved(long checkedRevision) {
        return checkedRevision == revision && authority != null && active == null && !writerBlocked;
    }
    public synchronized boolean isBusy() { return active != null; }
    public synchronized boolean isRetiring() { return active != null && active.closeRequested && !writerBlocked; }
    public synchronized boolean isWriterBlocked() { return writerBlocked; }
    synchronized boolean isUnused() { return active == null && routes.isEmpty() && !writerBlocked; }
    public synchronized long revision() { return revision; }
    private void invalidateAuthority() {
        authority = null; authorityBytes = null;
        if (revision == Long.MAX_VALUE) writerBlocked = true; else revision++;
    }
    /** Same exclusion point for a future naming read/Start/RUN/join, never a readiness claim. */
    public synchronized RouteUse tryJoin(long observedRevision, long namingGeneration) {
        if (active != null || writerBlocked || authority == null || observedRevision != revision
                || namingGeneration != authority.generation) return null;
        final var use = new RouteUse(revision, authority); routes.put(use, Boolean.TRUE); return use;
    }
    public final class RouteUse {
        public final I2pNamingCodec.Snapshot snapshot;
        private final long admittedRevision;
        private RouteUse(long revision, I2pNamingCodec.Snapshot snapshot) { admittedRevision = revision; this.snapshot = snapshot; }
        public boolean isCurrent() { synchronized (I2pNamingSession.this) {
            return routes.containsKey(this) && admittedRevision == revision && !writerBlocked;
        } }
        /** Caller obligation: invoke only after its REAL old process/native barriers completed.
         * This removal is not itself a receipt or evidence of physical retirement. */
        public void releaseAfterRetirement() { synchronized (I2pNamingSession.this) { routes.remove(this); } changed(); }
    }
    public Watch observe(Runnable callback) {
        final var watch = new Watch(callback); synchronized (this) { watches.add(watch); } return watch;
    }
    public final class Watch implements AutoCloseable {
        private final WeakReference<Runnable> callback;
        private Watch(Runnable callback) { this.callback = new WeakReference<>(callback); }
        @Override public void close() { synchronized (I2pNamingSession.this) { watches.remove(this); callback.clear(); } }
    }
    private void changed() {
        final var callbacks = new ArrayList<Runnable>();
        synchronized (this) {
            watches.removeIf(watch -> watch.callback.get() == null);
            for (final var watch : watches) { final var callback = watch.callback.get(); if (callback != null) callbacks.add(callback); }
        }
        for (final var callback : callbacks) try { callback.run(); } catch (RuntimeException ignored) { /* Observer owns no writer. */ }
    }
    public final class Editor {
        private volatile View view = new View(Phase.READING, I2pNamingStore.Status.UNAVAILABLE, null, null);
        // Store/State are used only by the one submitted worker job. Never held by the Activity.
        private I2pNamingStore store;
        private I2pNamingStore.State state;
        private boolean job, closeRequested, accepted, released;
        public View view() { return view; }
        public boolean isWorking() { synchronized (I2pNamingSession.this) { return job; } }
        private void set(Phase phase, I2pNamingStore.Status status, I2pNamingCodec.Snapshot snapshot, Confirmation confirmation) {
            view = new View(phase, status, snapshot, confirmation); changed();
        }
        // A missing list alone cannot establish first use. Check before offering a
        // change and again with the same writer immediately before generation one.
        private boolean blockedFirstUse() {
            if (state.status != I2pNamingStore.Status.NEVER_INITIALIZED || factory.firstUseAllowed()) return false;
            synchronized (I2pNamingSession.this) { closeRequested = true; }
            set(Phase.FIRST_USE_BLOCKED, I2pNamingStore.Status.UNAVAILABLE, null, null);
            return true;
        }
        public boolean preview(Action action, String selectedName, String name, String destination, String provenance) {
            synchronized (I2pNamingSession.this) {
                if (active != this || job || closeRequested || accepted
                        || (view.phase != Phase.READY && view.phase != Phase.INVALID)) return false;
                // Hard UI/model envelope; validation below still uses exact original UTF-8 bounds.
                if (action == null || name == null || destination == null || provenance == null
                        || name.length() > 255 || destination.length() > 8194 || provenance.length() > 4098) {
                    view = new View(Phase.INVALID, view.status, view.snapshot, null); changed(); return false;
                }
                view = new View(Phase.PREPARING, view.status, view.snapshot, null);
                job = true;
            }
            submit(() -> {
                try {
                    final var entries = new ArrayList<I2pNamingCodec.Entry>();
                    if (state.snapshot != null) entries.addAll(state.snapshot.entries);
                    I2pNamingCodec.Entry old = null;
                    if (action != Action.ADD) for (final var entry : entries) if (entry.name.equals(selectedName)) old = entry;
                    final I2pNamingCodec.Entry next;
                    if (action == Action.INITIALIZE_EMPTY) {
                        // First use only: no mapping, draft text or reset can enter this candidate.
                        if (state.status != I2pNamingStore.Status.NEVER_INITIALIZED || state.snapshot != null
                                || selectedName != null || !name.isEmpty() || !destination.isEmpty() || !provenance.isEmpty())
                            throw new IOException("Positive empty first use required");
                        next = null;
                    } else if (action == Action.CLEAR_ALL) {
                        // Explicit user reset of a healthy non-empty list to empty at generation + 1.
                        if (state.status != I2pNamingStore.Status.PRESENT || state.snapshot == null
                                || state.snapshot.entries.isEmpty()
                                || selectedName != null || !name.isEmpty() || !destination.isEmpty() || !provenance.isEmpty())
                            throw new IOException("Non-empty accepted naming list required");
                        entries.clear();
                        next = null;
                    } else if (action == Action.ADD) {
                        next = new I2pNamingCodec.Entry(name, destination, provenance); entries.add(next);
                    } else {
                        if (old == null || !old.name.equals(name)) throw new IOException("Selected original required");
                        entries.remove(old);
                        next = action == Action.DELETE ? null : new I2pNamingCodec.Entry(name, destination, provenance);
                        if (next != null) entries.add(next);
                    }
                    final var candidate = store.prepare(state, entries);
                    set(Phase.CONFIRMING, state.status, state.snapshot, new Confirmation(action, old, next, candidate));
                } catch (I2pNamingStore.UnchangedCandidate unchanged) {
                    view = new View(Phase.INVALID, view.status, view.snapshot, null, InvalidReason.UNCHANGED);
                    changed();
                } catch (IOException invalid) { set(Phase.INVALID, view.status, view.snapshot, null); }
            });
            changed(); return true;
        }
        /** Only the foreground, deliberate full-address entry may call this, on its UI thread.
         * Use the ordinary exact-candidate commit and retirement path. Never accept a mapping. */
        boolean acceptFirstVisit(I2pVisitDestination destination) {
            final var exact = view.confirmation;
            return destination != null && destination.kind == I2pVisitDestination.Kind.STANDARD_B32
                    && I2pBrowsingCapabilities.supportsPort(destination.port)
                    && exact != null && exact.action == Action.INITIALIZE_EMPTY
                    && exact.proposed.generation == 1 && exact.proposed.entries.isEmpty()
                    && accept(exact);
        }
        /** No implicit acceptance, retry or rebase. Revocation precedes worker submission/write. */
        public boolean accept(Confirmation confirmation) {
            final boolean blocked;
            synchronized (I2pNamingSession.this) {
                if (active != this || job || closeRequested || accepted || view.phase != Phase.CONFIRMING
                        || confirmation == null || confirmation != view.confirmation) return false;
                accepted = true; invalidateAuthority(); blocked = writerBlocked || !routes.isEmpty();
                view = new View(blocked ? Phase.ROUTE_BLOCKED : Phase.COMMITTING, view.status, null, null);
                job = true;
            }
            // All old RouteUse values are already noncurrent. Existing owners owe real retirement.
            changed();
            submit(() -> {
                if (!blocked) {
                    if (blockedFirstUse()) return;
                    final var result = store.commitAccepted(confirmation.candidate);
                    state = result.state;
                    set(result.status == I2pNamingStore.CommitStatus.COMMITTED ? Phase.COMMITTED
                            : result.status == I2pNamingStore.CommitStatus.STALE ? Phase.STALE : Phase.UNCERTAIN,
                            state.status, result.status == I2pNamingStore.CommitStatus.COMMITTED ? state.snapshot : null, null);
                }
                closeRequested = true;
            });
            return true;
        }
        public void cancelPreview() {
            synchronized (I2pNamingSession.this) {
                if (active != this || job || accepted || view.phase != Phase.CONFIRMING) return;
                view = new View(Phase.READY, view.status, view.snapshot, null);
            }
            changed();
        }
        /** Back/finish cancels unaccepted work; accepted save owns its actual finally. */
        public void close() {
            synchronized (I2pNamingSession.this) {
                if (released || accepted) return;
                closeRequested = true; if (job) return;
                job = true;
            }
            submit(() -> { });
        }
        private void submit(Work work) {
            try { worker.execute(() -> {
                try { work.run(); }
                catch (OwnerCloseFailure failure) {
                    synchronized (I2pNamingSession.this) { invalidateAuthority(); writerBlocked = true; }
                    set(Phase.CLOSE_FAILED, I2pNamingStore.Status.UNAVAILABLE, null, null); closeRequested = true;
                }
                catch (IOException | RuntimeException failure) {
                    synchronized (I2pNamingSession.this) { invalidateAuthority(); }
                    set(Phase.UNAVAILABLE, I2pNamingStore.Status.UNAVAILABLE, null, null); closeRequested = true;
                }
                catch (Error failure) {
                    synchronized (I2pNamingSession.this) { invalidateAuthority(); }
                    set(Phase.UNAVAILABLE, I2pNamingStore.Status.UNAVAILABLE, null, null); closeRequested = true; throw failure;
                }
                finally {
                    final boolean retire;
                    synchronized (I2pNamingSession.this) {
                        retire = closeRequested;
                        // Publish idle atomically with declining retirement. A later close then
                        // owns its submitted job; this worker must not clear that new job.
                        if (!retire) job = false;
                    }
                    if (afterJobHandoff != null) afterJobHandoff.run();
                    if (retire) {
                        retire(); // Store I/O stays off the caller and outside the monitor.
                        synchronized (I2pNamingSession.this) { job = false; }
                    }
                    changed();
                }
            }); } catch (RuntimeException refused) {
                set(store == null ? Phase.UNAVAILABLE : Phase.CLOSE_FAILED, I2pNamingStore.Status.UNAVAILABLE, null, null);
                // No worker owns a store on initial refusal. Later refusal cannot safely close on UI.
                synchronized (I2pNamingSession.this) {
                    invalidateAuthority();
                    job = false; released = true;
                    if (store != null) writerBlocked = true;
                    if (active == this) active = null;
                }
                changed();
            }
        }
        private void retire() {
            boolean closed = true;
            try { if (store != null) store.close(); }
            catch (IOException failure) { closed = false; set(Phase.CLOSE_FAILED, I2pNamingStore.Status.UNAVAILABLE, null, null); }
            final var fresh = state != null && state.status == I2pNamingStore.Status.PRESENT ? state.snapshot : null;
            byte[] bytes = null;
            try { if (fresh != null) bytes = I2pNamingCodec.encode(fresh); }
            catch (IOException invalid) { closed = false; set(Phase.CLOSE_FAILED, I2pNamingStore.Status.UNAVAILABLE, null, null); }
            synchronized (I2pNamingSession.this) {
                released = true;
                if (!closed) { writerBlocked = true; authority = null; authorityBytes = null; }
                else if ((view.phase == Phase.COMMITTED || (!accepted && state != null
                        && view.phase != Phase.UNAVAILABLE)) && state != null) {
                    if (authority != null && !Arrays.equals(authorityBytes, bytes)) {
                        if (revision == Long.MAX_VALUE) writerBlocked = true; else revision++;
                    }
                    authority = writerBlocked ? null : fresh; authorityBytes = writerBlocked ? null : bytes;
                }
                if (active == this) active = null;
                if (!accepted && view.phase != Phase.CLOSE_FAILED && view.phase != Phase.UNAVAILABLE
                        && view.phase != Phase.FIRST_USE_BLOCKED)
                    view = new View(Phase.CLOSED, view.status, view.snapshot, null);
            }
        }
    }
}
