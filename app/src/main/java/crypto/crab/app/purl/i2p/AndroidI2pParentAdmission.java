package crypto.crab.app.purl.i2p;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;

import java.util.Objects;
import java.util.function.Consumer;

import crypto.crab.app.purl.i2p.I2pParentAdmissionFacts.Signal;

/** Explicit process-owned observation. Not registered by App and cannot start I2P or navigate.
 * Install on main before Activity creation. Late installation does not infer existing owners.
 * Each accepted transition is delivered on its originating main/network callback thread,
 * outside the reducer lock. Listeners must return promptly without I/O. Delivery may interleave:
 * consume every invalidation for the captured registration/revision, never discard an older
 * invalidation just because a newer positive snapshot arrived. Coalesce display only downstream.
 * A listener can run before observe() returns. Fences revoke before notification.
 */
public final class AndroidI2pParentAdmission implements AutoCloseable {
    private static AndroidI2pParentAdmission claimed;
    private final Application app;
    private final Consumer<I2pParentAdmissionFacts.Snapshot> listener;
    private final Consumer<Activity> stoppedListener, beforeStoppedListener;
    private final I2pParentAdmissionFacts facts = new I2pParentAdmissionFacts();
    private final I2pParentAdmissionFacts.Registration registration;
    private final ConnectivityManager connectivity;
    private final PowerManager power;
    private final KeyguardManager keyguard;
    private HandlerThread networkThread;
    private boolean activitiesRegistered, receiverRegistered, networkRegistered;
    private volatile boolean closed;
    private volatile NetworkPair networkPair;
    private RuntimeException closeFailure;

    private static final class NetworkPair {
        final Object registration, token;
        final Network value;
        NetworkPair(I2pParentAdmissionFacts.Snapshot event, Network value) {
            registration = event.registration; token = event.network.token; this.value = value;
        }
    }

    private AndroidI2pParentAdmission(Application app, Consumer<I2pParentAdmissionFacts.Snapshot> listener,
                                      Consumer<Activity> stoppedListener, Consumer<Activity> beforeStoppedListener) {
        this.app = Objects.requireNonNull(app); this.listener = Objects.requireNonNull(listener);
        this.stoppedListener = Objects.requireNonNull(stoppedListener);
        this.beforeStoppedListener = Objects.requireNonNull(beforeStoppedListener);
        connectivity = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
        power = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        keyguard = (KeyguardManager) app.getSystemService(Context.KEYGUARD_SERVICE);
        registration = facts.start(Build.VERSION.SDK_INT >= 29, Build.VERSION.SDK_INT >= 28);
    }
    public static AndroidI2pParentAdmission observe(Application app,
            Consumer<I2pParentAdmissionFacts.Snapshot> listener) {
        return observe(app, listener, activity -> { });
    }
    /** Exact actual stop boundary, on main after negative facts delivery; listener must not block. */
    public static AndroidI2pParentAdmission observe(Application app,
            Consumer<I2pParentAdmissionFacts.Snapshot> listener, Consumer<Activity> stoppedListener) {
        return observe(app, listener, stoppedListener, activity -> { });
    }
    /** Exact two-phase lifecycle boundary. Before-stop establishes only an existing owner's
     * configuration-detach receipt before facts revoke its old fence. No framework/I/O effects.
     */
    public static AndroidI2pParentAdmission observe(Application app,
            Consumer<I2pParentAdmissionFacts.Snapshot> listener, Consumer<Activity> stoppedListener,
            Consumer<Activity> beforeStoppedListener) {
        requireMain(); requireMainProcess(app);
        if (claimed != null) throw new IllegalStateException("Parent observation already owned");
        AndroidI2pParentAdmission next = new AndroidI2pParentAdmission(app, listener, stoppedListener, beforeStoppedListener); claimed = next;
        try { next.register(); return next; }
        catch (RuntimeException failure) {
            try { next.close(); } catch (RuntimeException uncertainClose) { failure.addSuppressed(uncertainClose); }
            throw failure;
        }
    }
    public I2pParentAdmissionFacts.Snapshot snapshot() { return facts.snapshot(); }

    /** Exact callback interval only. A concurrent publication without its sidecar refuses. */
    public Network networkFor(I2pParentAdmissionFacts.Snapshot captured) {
        final var pair = networkPair;
        if (closed || captured == null || pair == null || captured.fence == null
                || !captured.fence.isCurrent() || pair.registration != captured.registration
                || pair.token != captured.network.token) return null;
        final var current = facts.snapshot();
        return current.registration == pair.registration && current.network.token == pair.token
                && captured.fence.isCurrent() ? pair.value : null;
    }

    public boolean isVisibleActivity(Activity activity) { requireMain(); return !closed && facts.isVisibleActivity(activity); }

    /** Call from the explicit-action boundary. Network facts remain observed callback facts,
     * not a synchronous routing guarantee; worker/default-network enforcement is separate.
     */
    public I2pParentAdmissionFacts.Snapshot refreshDeviceState() {
        requireMain();
        if (!closed) readDevice();
        return facts.snapshot();
    }
    private void register() {
        if (connectivity == null || power == null || keyguard == null)
            throw new IllegalStateException("Required public observation service unavailable");
        activitiesRegistered = true; app.registerActivityLifecycleCallbacks(lifecycle);
        IntentFilter filter = new IntentFilter(); filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON); filter.addAction(Intent.ACTION_USER_PRESENT);
        receiverRegistered = true;
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
        else app.registerReceiver(screen, filter);
        networkThread = new HandlerThread("I2p-parent-network-facts"); networkThread.start();
        networkRegistered = true;
        connectivity.registerDefaultNetworkCallback(network, new Handler(networkThread.getLooper()));
        readDevice();
    }
    private void readDevice() {
        Signal interactive, unlocked;
        try {
            interactive = power == null ? Signal.UNKNOWN : yes(power.isInteractive());
            unlocked = keyguard == null ? Signal.UNKNOWN : yes(!keyguard.isDeviceLocked());
        } catch (RuntimeException unavailable) { interactive = unlocked = Signal.UNKNOWN; }
        deliver(facts.device(registration, interactive, unlocked));
    }
    private static Signal yes(boolean value) { return value ? Signal.YES : Signal.NO; }
    private void deliver(I2pParentAdmissionFacts.Snapshot event) {
        if (event == null || closed) return;
        try { listener.accept(event); }
        catch (RuntimeException failedConsumer) { facts.unavailable(registration); throw failedConsumer; }
    }
    private final ConnectivityManager.NetworkCallback network = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network value) {
            final var event = facts.available(registration, value);
            if (event != null) networkPair = new NetworkPair(event, value);
            deliver(event);
        }
        @Override public void onCapabilitiesChanged(Network value, NetworkCapabilities capabilities) {
            deliver(facts.capabilities(registration, value,
                    yes(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)),
                    yes(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)),
                    yes(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)),
                    Build.VERSION.SDK_INT >= 28
                            ? yes(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED))
                            : Signal.UNSUPPORTED));
        }
        @Override public void onBlockedStatusChanged(Network value, boolean blocked) {
            deliver(facts.blocked(registration, value, blocked));
        }
        @Override public void onLost(Network value) {
            final var event = facts.lost(registration, value);
            if (event != null) networkPair = null;
            deliver(event);
        }
        @Override public void onUnavailable() { deliver(facts.unavailable(registration)); }
    };
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (closed) return;
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                // A screen-off observation revokes before any subsequent state read or UI delivery.
                deliver(facts.device(registration, Signal.NO, Signal.UNKNOWN));
            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction()) || Intent.ACTION_USER_PRESENT.equals(intent.getAction())) {
                readDevice();
            }
        }
    };
    private final Application.ActivityLifecycleCallbacks lifecycle = new Application.ActivityLifecycleCallbacks() {
        @Override public void onActivityCreated(Activity activity, Bundle state) {
            deliver(facts.created(registration, activity)); readDevice();
        }
        @Override public void onActivityStarted(Activity activity) {
            readDevice(); deliver(facts.started(registration, activity));
        }
        @Override public void onActivityStopped(Activity activity) {
            try { beforeStoppedListener.accept(activity); }
            catch (RuntimeException failedConsumer) {
                deliver(facts.unavailable(registration)); throw failedConsumer;
            }
            deliver(facts.stopped(registration, activity, activity.isChangingConfigurations()));
            // Owning-Activity continuity starts here, never in deferred snapshot presentation.
            try { stoppedListener.accept(activity); }
            catch (RuntimeException failedConsumer) { facts.unavailable(registration); throw failedConsumer; }
        }
        @Override public void onActivityDestroyed(Activity activity) { deliver(facts.destroyed(registration, activity)); }
        @Override public void onActivityResumed(Activity activity) { readDevice(); }
        @Override public void onActivityPaused(Activity activity) { readDevice(); }
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) { }
    };
    @Override public void close() {
        requireMain();
        if (closed) { if (closeFailure != null) throw closeFailure; return; }
        closed = true; facts.stop(registration); networkPair = null; // Fence before unregister or shutdown.
        RuntimeException failure = null;
        if (networkRegistered) {
            try { connectivity.unregisterNetworkCallback(network); networkRegistered = false; }
            catch (RuntimeException uncertain) { failure = uncertain; }
        }
        if (receiverRegistered) {
            try { app.unregisterReceiver(screen); receiverRegistered = false; }
            catch (RuntimeException uncertain) { if (failure == null) failure = uncertain; else failure.addSuppressed(uncertain); }
        }
        if (activitiesRegistered) {
            try { app.unregisterActivityLifecycleCallbacks(lifecycle); activitiesRegistered = false; }
            catch (RuntimeException uncertain) { if (failure == null) failure = uncertain; else failure.addSuppressed(uncertain); }
        }
        if (networkThread != null) networkThread.quitSafely();
        if (failure != null) {
            closeFailure = new IllegalStateException("Observation unregister uncertain; replacement refused", failure);
            throw closeFailure;
        }
        if (claimed == this) claimed = null;
    }
    private static void requireMain() {
        if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Main-thread registration required");
    }
    private static void requireMainProcess(Application app) {
        Objects.requireNonNull(app);
        if (Build.VERSION.SDK_INT >= 28) {
            if (app.getPackageName().equals(Application.getProcessName())) return;
        } else {
            ActivityManager manager = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager != null && manager.getRunningAppProcesses() != null)
                for (ActivityManager.RunningAppProcessInfo process : manager.getRunningAppProcesses())
                    if (process.pid == Process.myPid() && app.getPackageName().equals(process.processName)) return;
        }
        throw new IllegalStateException("Exact application main process required");
    }
}
