package crypto.crab.app.purl.ui.web;

import android.os.Handler;
import android.os.Looper;
import java.net.InetSocketAddress;
import crypto.crab.app.purl.BoundedActivityAction;

import static org.junit.Assert.*;

/** Hold the renderer lease callback at the provider boundary. Never installs a device proxy. */
public final class NymProxyFixture implements NativeFormProxyCoordinator.Backend, AutoCloseable {
    private final Handler main = new Handler(Looper.getMainLooper());
    private NativeFormProxyCoordinator previous;
    private Runnable pending;

    public NymProxyFixture() {
        BoundedActivityAction.onMain(() -> {
            previous = NativeFormProxyCoordinator.getInstance();
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE, previous.availability());
            NativeFormProxyCoordinator.setInstanceForTests(new NativeFormProxyCoordinator(this));
        }, 5000);
    }

    @Override public void assertMainThread() { assertSame(main.getLooper(), Looper.myLooper()); }
    @Override public boolean isSupported() { return true; }
    @Override public void post(Runnable action) { main.post(action); }
    @Override public void clear(Runnable completion) { post(completion); }
    @Override public void apply(InetSocketAddress endpoint, Runnable completion) {
        assertTrue(endpoint.getAddress().isLoopbackAddress());
        assertNull(pending);
        pending = completion;
    }

    public boolean waiting() { assertMainThread(); return pending != null; }

    public void release() {
        assertTrue(waiting());
        post(pending);
        pending = null;
    }

    @Override public void close() {
        BoundedActivityAction.onMain(() -> {
            if (waiting()) release();
            NativeFormProxyCoordinator.setInstanceForTests(previous);
        }, 5000);
    }
}
