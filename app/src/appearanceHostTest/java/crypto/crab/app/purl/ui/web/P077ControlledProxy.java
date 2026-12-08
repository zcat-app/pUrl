package crypto.crab.app.purl.ui.web;

import android.os.Handler;
import android.os.Looper;
import java.net.InetSocketAddress;

/** Test proxy applies no system settings and opens no network connection. */
public final class P077ControlledProxy {
    public static NativeFormProxyCoordinator create() {
        final var main = new Handler(Looper.getMainLooper());
        return new NativeFormProxyCoordinator(new NativeFormProxyCoordinator.Backend() {
            @Override public void assertMainThread() {
                if (Looper.myLooper() != Looper.getMainLooper()) throw new AssertionError("Main thread required");
            }
            @Override public boolean isSupported() { return true; }
            @Override public void apply(InetSocketAddress endpoint, Runnable completion) { post(completion); }
            @Override public void clear(Runnable completion) { post(completion); }
            @Override public void post(Runnable action) { main.post(action); }
        });
    }

    public static NativeFormProxyCoordinator install(NativeFormProxyCoordinator coordinator) {
        return NativeFormProxyCoordinator.setInstanceForTests(coordinator);
    }
}
