package crypto.crab.app.purl.ui.web;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Call;
import okhttp3.Response;

/**
 * Owns one viewer's intercepted work, not authenticated browser document identity.
 * Epochs have no URL association: even replacement with the same URL invalidates work.
 * Lifecycle methods only change admission and ownership; they never replay requests.
 */
final class ViewerRequestScope implements AutoCloseable {
    private static final CleanupQueue DEFAULT_CLEANUP = new CleanupQueue(
            Executors.newSingleThreadExecutor(task -> {
                final var thread = new Thread(task, "purl-response-cleanup");
                thread.setDaemon(true);
                return thread;
            }));
    private static final CleanupQueue DEFAULT_CANCELLATION = new CleanupQueue(
            Executors.newSingleThreadExecutor(task -> {
                final var thread = new Thread(task, "purl-request-cancellation");
                thread.setDaemon(true);
                return thread;
            }));

    private final Object lock = new Object();
    private final Set<Handle> active = new HashSet<>();
    private final CleanupQueue cleanup;
    private final CleanupQueue cancellation;
    private Object epoch = new Object();
    private boolean accepting = true;
    private boolean closed;

    ViewerRequestScope() {
        cleanup = DEFAULT_CLEANUP;
        cancellation = DEFAULT_CANCELLATION;
    }

    /** Test seam: the executor controls when cleanup drains, not ownership changes. */
    ViewerRequestScope(final Executor cleanupExecutor) {
        cleanup = new CleanupQueue(Objects.requireNonNull(cleanupExecutor));
        cancellation = new CleanupQueue(cleanupExecutor);
    }

    /** Null means the caller must return an explicit failed response, never platform fallback. */
    Handle beginRequest() {
        synchronized (lock) {
            if (!accepting || closed) return null;
            final var handle = new Handle(epoch);
            active.add(handle);
            return handle;
        }
    }

    /** Atomically retires the preceding page work and admits a renderer navigation. */
    Handle beginNavigation() {
        final var abandoned = new ArrayList<Cleanup>();
        final Handle handle;
        synchronized (lock) {
            if (!accepting || closed) return null;
            epoch = new Object();
            for (final var previous : active) abandoned.add(previous.detachLocked(true));
            active.clear();
            handle = new Handle(epoch);
            active.add(handle);
        }
        for (final var task : abandoned) dispose(task);
        return handle;
    }

    void replaceWork() { invalidate(false, false); }

    void pause() { invalidate(true, false); }

    void resume() {
        synchronized (lock) {
            if (!closed && !accepting) {
                epoch = new Object();
                accepting = true;
            }
        }
    }

    @Override public void close() { invalidate(true, true); }

    private void invalidate(final boolean pause, final boolean destroy) {
        final var abandoned = new ArrayList<Cleanup>();
        synchronized (lock) {
            epoch = new Object();
            if (pause) accepting = false;
            if (destroy) closed = true;
            for (final var handle : active) abandoned.add(handle.detachLocked(true));
            active.clear();
        }
        // No cancellation, closure, executor invocation or client callback under lock.
        for (final var task : abandoned) dispose(task);
    }

    private void dispose(final Cleanup task) {
        // Unread body closure may block. It must never occupy the cancellation worker.
        if (task.call != null) cancellation.submit(new Cleanup(task.call, null));
        if (task.response != null) cleanup.submit(new Cleanup(null, task.response));
    }

    /** Visible to package tests; includes responses already handed to the renderer. */
    int activeCount() {
        synchronized (lock) { return active.size(); }
    }

    final class Handle {
        private final Object ownerEpoch;
        private Call call;
        private ResponseLease response;
        private boolean terminal;
        private boolean transferred;

        private Handle(final Object ownerEpoch) { this.ownerEpoch = ownerEpoch; }

        /** UI validity survives normal completion, but never epoch/lifecycle invalidation. */
        boolean isCurrent() {
            synchronized (lock) { return currentLocked(); }
        }

        private boolean currentLocked() {
            return accepting && !closed && ownerEpoch == epoch;
        }

        /** Register before execute. A late or duplicate call is cancelled off the caller thread. */
        boolean registerCall(final Call candidate) {
            Objects.requireNonNull(candidate);
            synchronized (lock) {
                if (!terminal && currentLocked() && call == null) {
                    call = candidate;
                    return true;
                }
                if (!terminal && currentLocked() && call == candidate) return true;
            }
            dispose(new Cleanup(candidate, null));
            return false;
        }

        /** Takes response ownership on both acceptance and rejection. Call at most once. */
        boolean ownResponse(final Response candidate) {
            Objects.requireNonNull(candidate);
            synchronized (lock) {
                // Do not close the same acquired response twice if a caller repeats registration.
                if (response != null && response.response == candidate) return false;
                if (!terminal && currentLocked() && response == null) {
                    response = new ResponseLease(candidate);
                    return true;
                }
            }
            dispose(new Cleanup(null, new ResponseLease(candidate)));
            return false;
        }

        /** The stream becomes the only consumer; the scope retains cancellation ownership. */
        InputStream transferBody() throws IOException {
            final ResponseLease lease;
            synchronized (lock) {
                if (terminal || !currentLocked() || response == null || transferred)
                    throw new IOException("Response ownership unavailable");
                if (response.response.body() == null)
                    throw new IOException("Response body unavailable");
                transferred = true;
                lease = response;
            }
            try {
                return new OwnedStream(this, lease.response.body().byteStream());
            } catch (RuntimeException exception) {
                finish();
                throw exception;
            }
        }

        /** Every unsuccessful exit (including conversion/debugger failure) calls this. */
        void finish() { complete(true); }

        private void complete(final boolean cancel) {
            final Cleanup task;
            synchronized (lock) {
                if (terminal) return;
                task = detachLocked(cancel);
                active.remove(this);
            }
            dispose(task);
        }

        private Cleanup detachLocked(final boolean cancel) {
            terminal = true;
            final var task = new Cleanup(cancel ? call : null, response);
            call = null;
            return task;
        }

        private void requireReadable() throws IOException {
            synchronized (lock) {
                if (terminal || !currentLocked()) throw new IOException("Request is no longer active");
            }
        }
    }

    private static final class OwnedStream extends InputStream {
        private final Handle owner;
        private final InputStream delegate;
        private volatile boolean eof;
        private volatile boolean streamClosed;

        private OwnedStream(final Handle owner, final InputStream delegate) {
            this.owner = owner;
            this.delegate = delegate;
        }

        @Override public int read() throws IOException {
            if (streamClosed) throw new IOException("Stream closed");
            if (eof) return -1;
            owner.requireReadable();
            try {
                final int value = delegate.read();
                if (value == -1) reachedEnd();
                else owner.requireReadable();
                return value;
            } catch (IOException | RuntimeException exception) {
                owner.finish();
                throw exception;
            }
        }

        @Override public int read(final byte[] bytes, final int offset, final int length) throws IOException {
            if (offset < 0 || length < 0 || offset > bytes.length - length)
                throw new IndexOutOfBoundsException();
            if (streamClosed) throw new IOException("Stream closed");
            if (length == 0) return 0;
            if (eof) return -1;
            owner.requireReadable();
            try {
                final int count = delegate.read(bytes, offset, length);
                if (count == -1) reachedEnd();
                else owner.requireReadable();
                return count;
            } catch (IOException | RuntimeException exception) {
                owner.finish();
                throw exception;
            }
        }

        private void reachedEnd() {
            eof = true;
            owner.complete(false);
        }

        @Override public void close() {
            streamClosed = true;
            owner.complete(false);
        }
    }

    private static final class ResponseLease {
        private final Response response;
        private final AtomicBoolean closed = new AtomicBoolean();

        private ResponseLease(final Response response) { this.response = response; }

        private void close() {
            if (closed.compareAndSet(false, true) && response.body() != null) response.close();
        }
    }

    private static final class Cleanup {
        private final Call call;
        private final ResponseLease response;

        private Cleanup(final Call call, final ResponseLease response) {
            this.call = call;
            this.response = response;
        }

        private void run() {
            try {
                if (call != null) call.cancel();
            } catch (RuntimeException ignored) {
                // A failing cancellation must not skip response closure or stop the drain.
            } finally {
                try {
                    if (response != null) response.close();
                } catch (RuntimeException ignored) {
                    // Attempt exactly once; never expose network details in routine logs.
                }
            }
        }
    }

    /**
     * Two shared production workers: one cancellation pump and one body-close pump, each
     * with at most one scheduled drain. A blocked body cannot starve call cancellation.
     * Resource queues are proportional to acquired calls/bodies awaiting disposal; they
     * have no artificial cap that would abandon owned resources. Executor queues never
     * receive one Runnable per response. An injected executor may reject: resources move
     * to the corresponding process pump, never to synchronous UI cleanup.
     */
    private static final class CleanupQueue {
        private final Executor executor;
        private final ArrayDeque<Cleanup> pending = new ArrayDeque<>();
        private boolean scheduled;

        private CleanupQueue(final Executor executor) { this.executor = executor; }

        private void submit(final Cleanup task) {
            if (task.call == null && task.response == null) return;
            synchronized (pending) {
                pending.add(task);
                if (scheduled) return;
                scheduled = true;
            }
            try {
                executor.execute(this::drain);
            } catch (RuntimeException exception) {
                final ArrayList<Cleanup> rejected;
                synchronized (pending) {
                    rejected = new ArrayList<>(pending);
                    pending.clear();
                    scheduled = false;
                }
                for (final var item : rejected) {
                    (item.call == null ? DEFAULT_CLEANUP : DEFAULT_CANCELLATION).submit(item);
                }
            }
        }

        private void drain() {
            while (true) {
                final Cleanup task;
                synchronized (pending) {
                    task = pending.poll();
                    if (task == null) {
                        scheduled = false;
                        return;
                    }
                }
                task.run();
            }
        }
    }
}
