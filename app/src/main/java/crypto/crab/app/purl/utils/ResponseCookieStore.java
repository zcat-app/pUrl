package crypto.crab.app.purl.utils;

import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Bounded bridge to CookieManager's asynchronous browser acceptance callback. */
final class ResponseCookieStore {
    private static final Writer WRITER = new Writer(new Backend() {
        private Handler handler;
        private synchronized Handler handler() {
            if (handler == null) handler = new Handler(Looper.getMainLooper());
            return handler;
        }
        @Override public boolean isMainThread() { return Looper.myLooper() == Looper.getMainLooper(); }
        @Override public boolean accepting() { return CookieManager.getInstance().acceptCookie(); }
        @Override public boolean post(final Runnable task) { return handler().post(task); }
        @Override public void remove(final Runnable task) { handler().removeCallbacks(task); }
        @Override public void set(final String url, final String header, final Consumer<Boolean> callback) {
            CookieManager.getInstance().setCookie(url, header, callback::accept);
        }
    });

    static boolean store(final String url, final String header, final long deadline) throws IOException {
        return WRITER.store(url, header, deadline);
    }

    interface Backend {
        boolean isMainThread();
        boolean accepting();
        boolean post(Runnable task);
        void remove(Runnable task);
        void set(String url, String header, Consumer<Boolean> callback);
    }

    static final class Writer {
        private final Backend backend;
        // No queue or thread per request. A stalled native callback retains the
        // sole process-wide production slot, preventing accumulating stale writes.
        private final AtomicReference<Write> active = new AtomicReference<>();
        Writer(final Backend backend) { this.backend = backend; }

        boolean store(final String url, final String header, final long deadline) throws IOException {
            if (backend.isMainThread()) throw new IOException("Cookie storage requires a worker");
            if (!backend.accepting()) return false;
            if (deadline - System.nanoTime() <= 0) throw new IOException("Cookie storage timeout");
            final var write = new Write(url, header);
            if (!active.compareAndSet(null, write)) throw new IOException("Cookie storage busy");
            try {
                if (!backend.post(write)) throw new IOException("Cookie storage unavailable");
                final long remaining = deadline - System.nanoTime();
                if (remaining <= 0 || !write.done.await(remaining, TimeUnit.NANOSECONDS)) {
                    throw new IOException("Cookie storage timeout");
                }
                if (write.failed) throw new IOException("Cookie storage failed");
                return write.accepted;
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new IOException("Cookie storage interrupted", error);
            } finally {
                synchronized (write) {
                    write.cancelled = true;
                    backend.remove(write);
                    if (!write.started) active.compareAndSet(write, null);
                }
            }
        }

        private final class Write implements Runnable {
            final String url, header;
            final CountDownLatch done = new CountDownLatch(1);
            boolean started, cancelled;
            volatile boolean accepted, failed;
            Write(final String url, final String header) { this.url = url; this.header = header; }

            @Override public void run() {
                synchronized (this) {
                    if (cancelled) return;
                    started = true;
                }
                // Never hold the state monitor across a platform call: even if
                // native submission stalls, the request's deadline still expires.
                try {
                    if (!backend.accepting()) { complete(false); return; }
                    backend.set(url, header, result -> complete(Boolean.TRUE.equals(result)));
                } catch (RuntimeException error) {
                    failed = true;
                    complete(false);
                }
            }

            private void complete(final boolean result) {
                accepted = result;
                active.compareAndSet(this, null);
                done.countDown();
            }
        }
    }

    private ResponseCookieStore() { }
}
