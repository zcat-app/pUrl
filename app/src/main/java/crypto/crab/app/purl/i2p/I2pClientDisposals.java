package crypto.crab.app.purl.i2p;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

/** One off-main client disposal at a time; candidates remain in their original renderer owner. */
final class I2pClientDisposals {
    interface Owner {
        Task next();
        void completed(Task task);
        void failed(Task task);
        void changed(Task task);
    }

    /** Created only after actual successful renderer destruction; not a native retirement proof. */
    static final class Task {
        final Object owner;
        private final Runnable cancel, evict;
        private final AtomicInteger work = new AtomicInteger(); // 0 waiting, 1 executing, 2 success, 3 failure
        private volatile boolean disqualified, deliveryFailed;
        private volatile String failureClass;
        private boolean claimed, settled, released;

        Task(Object owner, Runnable cancel, Runnable evict) {
            this.owner = Objects.requireNonNull(owner);
            this.cancel = Objects.requireNonNull(cancel); this.evict = Objects.requireNonNull(evict);
        }
        boolean available() { return !claimed; } // Main-thread owner only.
        boolean released() { return released; }
        String state() {
            return released ? "RELEASED" : deliveryFailed ? "DELIVERY_FAILED"
                    : disqualified || work.get() == 3 ? "FAILED" : work.get() == 0 ? "WAITING"
                    : work.get() == 1 ? "EXECUTING" : work.get() == 2 ? "DISPOSED" : "FAILED";
        }
        String failureClass() { return failureClass; }
        private void failure(Throwable failure) {
            disqualified = true;
            if (failureClass == null) {
                final String name = failure.getClass().getName();
                failureClass = name.substring(0, Math.min(name.length(), 128));
            }
        }
        private void perform() {
            if (!work.compareAndSet(0, 1)) return;
            try { cancel.run(); } catch (RuntimeException | Error failure) { failure(failure); }
            try { evict.run(); } catch (RuntimeException | Error failure) { failure(failure); }
            work.set(disqualified ? 3 : 2);
        }
        private void rejected(Throwable failure) { failure(failure); work.compareAndSet(0, 3); }
        private boolean succeeded() { return work.get() == 2 && !disqualified; }
    }

    private final Runnable assertMain;
    private final Executor worker, main;
    private final Owner owner;
    private Task running;
    private boolean draining;

    I2pClientDisposals(Runnable assertMain, Executor worker, Executor main, Owner owner) {
        this.assertMain = Objects.requireNonNull(assertMain); this.worker = Objects.requireNonNull(worker);
        this.main = Objects.requireNonNull(main); this.owner = Objects.requireNonNull(owner);
    }

    /** No additional candidate queue: the original renderer map retains all pending ownership. */
    void drain() {
        assertMain.run();
        if (draining) return;
        draining = true;
        try {
            if (running != null) {
                if (!running.deliveryFailed) return;
                settle(running); // A lost main delivery is failure, never a successful release.
            }
            while (running == null) {
                final var task = owner.next();
                if (task == null) return;
                if (!task.available()) throw new IllegalStateException("Original unclaimed disposal required");
                task.claimed = true; running = task;
                try {
                    worker.execute(() -> {
                        task.perform();
                        try { main.execute(() -> completed(task)); }
                        catch (RuntimeException | Error failure) {
                            task.failure(failure); task.deliveryFailed = true;
                        }
                    });
                } catch (RuntimeException | Error failure) {
                    task.rejected(failure); settle(task);
                }
            }
        } finally { draining = false; }
    }

    private void completed(Task task) {
        assertMain.run();
        if (running != task || task.settled) return;
        settle(task); drain();
    }

    private void settle(Task task) {
        if (running != task || task.settled) return;
        task.settled = true;
        try {
            if (task.succeeded()) {
                try { owner.completed(task); task.released = true; }
                catch (RuntimeException | Error failure) { task.failure(failure); owner.failed(task); }
            } else owner.failed(task);
        } finally {
            running = null;
            owner.changed(task);
        }
    }
}
