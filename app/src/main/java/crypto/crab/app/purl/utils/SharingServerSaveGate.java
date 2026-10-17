package crypto.crab.app.purl.utils;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

/** One explicitly requested Settings save until its actual worker finally; no queued replacement. */
public final class SharingServerSaveGate {
    private static final Object LOCK = new Object();
    private static final ArrayList<Watch> observers = new ArrayList<>();
    private static Lease active;

    public static Lease tryAcquire() {
        final Lease lease;
        synchronized (LOCK) {
            if (active != null) return null;
            lease = new Lease(); active = lease;
        }
        changed(); return lease;
    }
    public static boolean isBusy() { synchronized (LOCK) { return active != null; } }
    public static Watch observe(Runnable observer) {
        if (observer == null) throw new NullPointerException("observer");
        final var watch = new Watch(observer);
        synchronized (LOCK) { observers.add(watch); }
        return watch;
    }
    private static void changed() {
        final var callbacks = new ArrayList<Runnable>();
        synchronized (LOCK) {
            observers.removeIf(watch -> watch.callback.get() == null);
            for (final var watch : observers) {
                final var callback = watch.callback.get();
                if (callback != null) callbacks.add(callback);
            }
        }
        for (final var callback : callbacks) {
            try { callback.run(); }
            catch (RuntimeException ignored) { /* UI observation cannot strand or release save authority. */ }
        }
    }
    public static final class Lease implements AutoCloseable {
        private Lease() { }
        @Override public void close() {
            synchronized (LOCK) {
                if (active != this) return;
                active = null;
            }
            changed();
        }
    }
    public static final class Watch implements AutoCloseable {
        private final WeakReference<Runnable> callback;
        private Watch(Runnable observer) { callback = new WeakReference<>(observer); }
        @Override public void close() { synchronized (LOCK) { observers.remove(this); callback.clear(); } }
    }
    private SharingServerSaveGate() { }
}
