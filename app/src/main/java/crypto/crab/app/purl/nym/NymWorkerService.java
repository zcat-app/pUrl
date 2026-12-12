package crypto.crab.app.purl.nym;

import android.app.Application;
import android.app.Service;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;

import crypto.crab.app.purl.ui.web.NativeRouteBroker;
import crypto.crab.app.purl.ui.web.NativeRouteConnector;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Owns the original native process, from unclaimed binding to forced retirement. */
public final class NymWorkerService extends Service {
    public static final String PROCESS_SUFFIX = ":nym_worker";

    static final int START = 1, STOP = 2, READY = 3, UNAVAILABLE = 4, ARM_LOAD = 5, LOAD_ARMED = 6, ENTRY_UNAVAILABLE = 7;
    static final int LOOKUP_FAILED = 8;
    private final java.util.concurrent.atomic.AtomicBoolean lookupReported = new java.util.concurrent.atomic.AtomicBoolean();
    static final String GENERATION = "generation", NETWORK = "network", PROFILE = "profile";
    static final String ENTRY_GATEWAY = "entryGateway";
    static final String BROKER_PORT = "brokerPort", EPOCH = "epoch";
    static final String RESOLUTION_KIND = "resolutionKind", CUSTOM_ENDPOINT = "customEndpoint",
            CUSTOM_BOOTSTRAP = "customBootstrap";
    static final String QUALIFICATION_DEADLINE = "qualificationDeadlineElapsedMs";

    private enum Phase { UNCLAIMED, STARTING, READY, RETIRING }
    private final AtomicReference<Phase> phase = new AtomicReference<>(Phase.UNCLAIMED);
    private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor();
    // Written before the worker/watchdog jobs start. Network callbacks run on the service handler.
    private String bindingEpoch;
    private Messenger parent;
    private long generation;
    private ConnectivityManager connectivity;
    private Network network;
    private NymRequesterPolicy.Qualification qualification;
    private String exactGateway;
    private volatile int sdkPort;
    private volatile boolean loadArmed;
    private Handler handler;
    private Messenger commands;

    public static boolean isWorkerProcess(String packageName) {
        return (packageName + PROCESS_SUFFIX).equals(Application.getProcessName());
    }

    @Override public void onCreate() {
        super.onCreate();
        if (!isWorkerProcess(getPackageName())) throw new IllegalStateException("Wrong Nym worker process");
        handler = new Handler(Looper.getMainLooper());
        commands = new Messenger(new Handler(handler.getLooper(), this::command));
        watchdog.schedule(() -> retireIf(Phase.UNCLAIMED), 10, TimeUnit.SECONDS);
    }

    @Override public IBinder onBind(Intent intent) {
        final var nonce = intent.getData() == null ? null : intent.getData().getSchemeSpecificPart();
        if (bindingEpoch != null || nonce == null || !nonce.matches("[a-f0-9]{32}")) {
            retireNow();
            return null;
        }
        try {
            if (!NymWorkerOwnership.open(this).claim(nonce)) { retireNow(); return null; }
        } catch (Exception unavailable) {
            retireNow();
            return null;
        }
        bindingEpoch = nonce;
        return commands.getBinder();
    }

    private boolean command(Message message) {
        if (message.sendingUid != Process.myUid()) return true;
        if (message.what == START) {
            if (!phase.compareAndSet(Phase.UNCLAIMED, Phase.STARTING)) return true;
            watchdog.schedule(() -> retireIf(Phase.STARTING), 90, TimeUnit.SECONDS);
            start(message);
        } else if (ownsCommand(message)) {
            if (message.what == STOP) stop();
            else if (message.what == ARM_LOAD) armLoad();
        }
        return true;
    }

    private boolean ownsCommand(Message message) {
        return parent != null && message.replyTo != null
                && parent.getBinder().equals(message.replyTo.getBinder())
                && generation == message.getData().getLong(GENERATION)
                && bindingEpoch.equals(message.getData().getString(EPOCH));
    }

    private void armLoad() {
        if (loadArmed) return;
        if (!transportCurrent() || !networkIsCurrent()) {
            retireNow();
            return;
        }
        loadArmed = true;
        reply(LOAD_ARMED, 0);
    }

    private void start(Message message) {
        final var data = message.getData();
        parent = message.replyTo;
        generation = data.getLong(GENERATION);
        network = data.getParcelable(NETWORK);
        if (parent == null || generation < 1 || !data.getString(EPOCH, "").equals(bindingEpoch)) {
            retireNow();
            return;
        }
        try {
            parent.getBinder().linkToDeath(NymWorkerService::retireNow, 0);
        } catch (RemoteException alreadyDead) {
            retireNow();
            return;
        }
        exactGateway = data.getString(ENTRY_GATEWAY);
        if (exactGateway != null && !NymEntryCatalog.validIdentity(exactGateway)) {
            unavailable(ENTRY_UNAVAILABLE);
            return;
        }
        qualification = NymRequesterPolicy.PRODUCTION.forWorker(data.getString(PROFILE),
                data.getString(RESOLUTION_KIND), data.getString(CUSTOM_ENDPOINT), data.getString(CUSTOM_BOOTSTRAP),
                SystemClock::elapsedRealtime, data.getLong(QUALIFICATION_DEADLINE));
        if (qualification == null) {
            unavailable();
            return;
        }
        try {
            connectivity = getSystemService(ConnectivityManager.class);
            if (!networkIsCurrent()) { unavailable(); return; }
            connectivity.registerDefaultNetworkCallback(
                    new NymDefaultNetworkWatch(network, NymWorkerService::retireNow), handler);
            if (!networkIsCurrent()) { unavailable(); return; }
        } catch (RuntimeException unavailable) {
            unavailable();
            return;
        }

        watchdog.scheduleWithFixedDelay(() -> {
            final var current = phase.get();
            if ((current == Phase.STARTING && !qualification.isCurrent())
                    || (current == Phase.READY && !transportCurrent())) retireNow();
        }, 100, 100, TimeUnit.MILLISECONDS);
        new Thread(this::startNative, "purl-nym-start").start();
    }

    private void startNative() {
        try {
            if (phase.get() != Phase.STARTING || !qualification.isCurrent() || !networkIsCurrent()
                    || !parent.getBinder().isBinderAlive() || !NymNative.initializeVerifier(this)) {
                unavailable();
                return;
            }
            if (phase.get() != Phase.STARTING) return;
            if (!qualification.isCurrent()) { unavailable(); return; }
            final var profile = qualification.profile();
            final int port = exactGateway == null ? NymNative.start(profile.requester())
                    : NymNative.startAtGateway(profile.requester(), exactGateway);
            if (exactGateway != null && port == NymNative.ENTRY_UNAVAILABLE) {
                unavailable(ENTRY_UNAVAILABLE);
                return;
            }
            if (port < 1 || port > 65535 || port != NymNative.boundPort() || !networkIsCurrent()) {
                unavailable();
                return;
            }
            sdkPort = port;
            final var loopback = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
            final var sdkEndpoint = new InetSocketAddress(loopback, port);
            final var confirmed = qualification.confirmation();
            final var broker = profile.resolver() == NymRequesterPolicy.Resolver.REQUESTER
                    ? NativeRouteBroker.nym(this::listenerCurrent, this::destinationCurrent,
                            NativeRouteConnector.nym(sdkEndpoint), NymWorkerService::retireNow)
                    : NativeRouteBroker.nymManaged(this::listenerCurrent, this::destinationCurrent, sdkEndpoint,
                            confirmed.bootstrap(), NativeRouteConnector.observeLookups(
                                    new NymDohResolver(confirmed.endpoint()), this::destinationCurrent,
                                    this::lookupFailed), NymWorkerService::retireNow);
            if (!phase.compareAndSet(Phase.STARTING, Phase.READY)) return;
            if (!transportCurrent()) retireNow();
            else reply(READY, broker.port());
        } catch (IOException | RuntimeException | LinkageError failure) {
            unavailable();
        }
    }

    // The broker's timer may run between construction and publication of READY.
    private boolean listenerCurrent() {
        final int port = sdkPort;
        return port > 0 && phase.get() != Phase.RETIRING && qualification.isCurrent() && NymNative.boundPort() == port
                && phase.get() != Phase.RETIRING;
    }

    // The broker calls this within its admission lock. Only local state, clocks and the bind receipt.
    private boolean transportCurrent() {
        return phase.get() == Phase.READY && listenerCurrent() && phase.get() == Phase.READY;
    }

    private boolean destinationCurrent() { return loadArmed && transportCurrent(); }

    private boolean networkIsCurrent() {
        return connectivity != null && network != null && network.equals(connectivity.getActiveNetwork())
                && eligible(connectivity.getNetworkCapabilities(network));
    }

    static boolean eligible(NetworkCapabilities capabilities) {
        return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED);
    }

    private void lookupFailed() {
        if (lookupReported.compareAndSet(false, true)) handler.post(() -> {
            if (destinationCurrent()) reply(LOOKUP_FAILED, 0);
        });
    }

    private void reply(int event, int brokerPort) {
        final var message = Message.obtain(null, event);
        final var data = new Bundle();
        data.putLong(GENERATION, generation);
        data.putString(EPOCH, bindingEpoch);
        if (brokerPort != 0) data.putInt(BROKER_PORT, brokerPort);
        message.setData(data);
        message.replyTo = commands;
        try { parent.send(message); }
        catch (RemoteException parentLost) { retireNow(); }
    }

    private void unavailable() {
        unavailable(UNAVAILABLE);
    }

    private void unavailable(int reason) {
        if (phase.getAndSet(Phase.RETIRING) == Phase.RETIRING) return;
        // Even a blocked failure reply cannot hold the private worker alive.
        watchdog.schedule(NymWorkerService::retireNow, 1, TimeUnit.SECONDS);
        reply(reason, 0);
        retireNow();
    }

    private void stop() {
        final var previous = phase.getAndSet(Phase.RETIRING);
        if (previous == Phase.RETIRING) return;
        if (previous != Phase.READY) { retireNow(); return; }
        watchdog.schedule(NymWorkerService::retireNow, 10, TimeUnit.SECONDS);
        new Thread(() -> {
            try { NymNative.stop(); }
            finally { retireNow(); }
        }, "purl-nym-stop").start();
    }

    private void retireIf(Phase expected) {
        if (phase.compareAndSet(expected, Phase.RETIRING)) retireNow();
    }

    private static void retireNow() {
        Process.killProcess(Process.myPid());
        Runtime.getRuntime().halt(0);
        throw new AssertionError("Private Nym worker retirement returned");
    }

    @Override public boolean onUnbind(Intent intent) { retireNow(); return false; }
    @Override public void onDestroy() { retireNow(); }
}
