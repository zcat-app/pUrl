package crypto.crab.app.purl.i2p;

import android.app.ActivityManager;
import android.app.Application;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Authenticated private incarnation; PREPARE opens no router state, RUN requires all separate gates. */
public final class I2pPreparationService extends Service {
    private volatile long deadline;
    private final I2pFetchWatchdogSlot fetchSlot = new I2pFetchWatchdogSlot(SystemClock::elapsedRealtime, () -> deadline);
    private final AtomicBoolean claimed = new AtomicBoolean();
    private volatile boolean accepted;
    private volatile long handshakeDeadline = Long.MAX_VALUE;
    private HandlerThread commandsThread;
    private Handler commandsHandler;
    private Binder serviceBinder;
    private volatile IBinder parent;
    private String epoch, nonce, boot;
    private int parentPid;
    private long parentTicks, confirmedStart;
    private I2pProcessIdentity.Snapshot own;
    private Network expectedNetwork, observedNetwork;
    private ConnectivityManager connectivity;
    private volatile boolean internet, validated, unmetered, unsuspended, unblocked, prepared;
    private boolean runClaimed, firstReadyClaimed;
    private volatile String observedStage;
    private volatile int brokerPort;
    private volatile crypto.crab.app.purl.ui.web.NativeRouteBroker observedBroker;
    private long namingGeneration;
    private IBinder admissionBinder;
    private I2pWireTerminalMap terminalMap;
    private volatile I2pGenerationOwner.WireObservation wireObservation;
    private final I2pWireTerminalRecord.Reason[] terminalReasons = {
        I2pWireTerminalRecord.Reason.BYTE_LIMIT, I2pWireTerminalRecord.Reason.CHANNEL_LIMIT,
        I2pWireTerminalRecord.Reason.OWNERSHIP, I2pWireTerminalRecord.Reason.CLOSE_UNPROVED,
        I2pWireTerminalRecord.Reason.COUNTER_OVERFLOW, I2pWireTerminalRecord.Reason.STOP
    };
    private long wirePublishedAt;

    public static boolean isWorkerProcess(Context context) {
        final var expected = context.getPackageName() + I2pPreparationProtocol.PROCESS_SUFFIX;
        if (Build.VERSION.SDK_INT >= 28) return expected.equals(Application.getProcessName());
        final var manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager != null && manager.getRunningAppProcesses() != null)
            for (final var value : manager.getRunningAppProcesses())
                if (value.pid == Process.myPid()) return expected.equals(value.processName);
        return false;
    }

    @Override public void onCreate() {
        requireGuard();
        super.onCreate();
        if (!isWorkerProcess(this) || Build.VERSION.SDK_INT < 29) selfRetire();
        try { own = I2pProcessIdentity.readSelf(); }
        catch (Exception unavailable) { selfRetire(); }
        deadline = SystemClock.elapsedRealtime() + I2pPreparationProtocol.UNCLAIMED_MS;
        // Independent of command handling, proc reads, callbacks and potentially blocked Binder sends.
        new Thread(() -> {
            while (SystemClock.elapsedRealtime() < deadline
                    && (!claimed.get() || accepted || SystemClock.elapsedRealtime() < handshakeDeadline)
                    && !fetchSlot.expired()) SystemClock.sleep(25);
            selfRetire();
        }, "purl-i2p-prepare-watchdog").start();
        commandsThread = new HandlerThread("purl-i2p-prepare-commands"); commandsThread.start();
        commandsHandler = new Handler(commandsThread.getLooper());
        serviceBinder = new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                final int kind = I2pPreparationProtocol.commandCode(code);
                if (kind != I2pPreparationProtocol.PREPARE && kind != I2pPreparationProtocol.ACCEPT
                        && kind != I2pPreparationProtocol.RUN && kind != I2pPreparationProtocol.FIRST_READY
                        && kind != I2pPreparationProtocol.STOP) {
                    return super.onTransact(code, data, reply, flags);
                }
                requireGuard();
                if (data.dataSize() > I2pPreparationProtocol.MAX_PARCEL_BYTES) return false;
                if (kind != I2pPreparationProtocol.RUN && data.hasFileDescriptors()) return false;
                data.enforceInterface(I2pPreparationProtocol.WORKER_DESCRIPTOR);
                final int callingUid = Binder.getCallingUid(), callingPid = Binder.getCallingPid();
                if (callingUid != Process.myUid()) {
                    if (reply != null) reply.writeNoException();
                    return true;
                }
                final boolean oneway = (flags & IBinder.FLAG_ONEWAY) != 0;
                if (kind != I2pPreparationProtocol.STOP && (oneway || callingPid <= 0 || callingPid == Process.myPid()))
                    return false;
                final Bundle payload = data.readBundle(getClassLoader());
                if (payload == null) return false;
                if (kind == I2pPreparationProtocol.STOP) {
                    if (!commandsHandler.post(() -> handleStop(payload))) selfRetire();
                    if (reply != null) reply.writeNoException();
                    return true;
                }
                if (kind == I2pPreparationProtocol.PREPARE) {
                    if (callingPid != payload.getInt("parentPid", -1)) selfRetire();
                    final boolean peerOk;
                    final long identityToken = Binder.clearCallingIdentity();
                    try {
                        peerOk = I2pPeerProcess.matchesPeer(I2pPreparationService.this,
                                getPackageName() + I2pPreparationProtocol.PROCESS_SUFFIX, callingPid, getPackageName());
                    } finally { Binder.restoreCallingIdentity(identityToken); }
                    if (!peerOk) selfRetire();
                    if (!claimed.compareAndSet(false, true)) {
                        if (reply != null) reply.writeNoException();
                        return true; // No second incarnation/clock can be installed.
                    }
                    if (!commandsHandler.post(() -> handlePrepare(callingPid, payload))) selfRetire();
                    if (reply != null) reply.writeNoException();
                    return true;
                }
                if (!commandsHandler.post(() -> handleCommand(kind, callingPid, payload))) {
                    if (kind == I2pPreparationProtocol.RUN) {
                        final ParcelFileDescriptor leaked = payload.getParcelable("terminalRecord");
                        if (leaked != null) try { leaked.close(); } catch (java.io.IOException ignored) { }
                    }
                    selfRetire();
                }
                if (reply != null) reply.writeNoException();
                return true;
            }
        };
    }

    @Override public IBinder onBind(Intent intent) { requireGuard(); return serviceBinder; }
    @Override public int onStartCommand(Intent intent, int flags, int startId) { requireGuard(); return START_NOT_STICKY; }

    private void handleStop(Bundle data) {
        requireGuard();
        if (!claimed.get()) selfRetire();
        final IBinder caller = data.getBinder("parentBinder");
        if (parent != null && caller != null && parent.equals(caller)
                && epoch != null && epoch.equals(data.getString("epoch"))
                && boot != null && boot.equals(data.getString("boot"))
                && parentPid == data.getInt("parentPid", -1)
                && parentTicks == data.getLong("parentTicks", -1)
                && confirmedStart == data.getLong("confirmedStart", -1)) {
            selfRetire();
        }
    }

    private void handlePrepare(int callingPid, Bundle data) {
        requireGuard();
        epoch = data.getString("epoch"); boot = data.getString("boot");
        parentPid = data.getInt("parentPid", -1); parentTicks = data.getLong("parentTicks", -1);
        confirmedStart = data.getLong("confirmedStart", -1);
        expectedNetwork = data.getParcelable("network");
        final IBinder parentBinder = data.getBinder("parentBinder");
        final long now = SystemClock.elapsedRealtime();
        if (!I2pPreparationProtocol.nonce(epoch) || parentBinder == null || expectedNetwork == null
                || parentPid <= 0 || parentPid != callingPid || parentPid == Process.myPid() || parentTicks <= 0
                || confirmedStart < 0 || confirmedStart > now
                || now - confirmedStart >= I2pPreparationProtocol.STARTUP_MS) selfRetire();
        deadline = confirmedStart + I2pPreparationProtocol.STARTUP_MS;
        handshakeDeadline = Math.min(deadline, now + I2pPreparationProtocol.UNCLAIMED_MS);
        parent = parentBinder;
        try {
            parent.linkToDeath(I2pPreparationService::selfRetire, 0);
            if (!I2pPreparationProtocol.boot().equals(boot) || !parent.isBinderAlive()) selfRetire();
            own = I2pProcessIdentity.readSelf();
            nonce = UUID.randomUUID().toString().replace("-", "");
            send(I2pPreparationProtocol.IDENTITY);
        } catch (Exception unavailable) { selfRetire(); }
    }

    private void handleCommand(int what, int callingPid, Bundle data) {
        requireGuard();
        if (!matches(callingPid, data)) return;
        if (what == I2pPreparationProtocol.RUN) {
            if (!prepared || runClaimed) selfRetire();
            runClaimed = true;
            try { I2pRunAdmission.requireAvailable(); }
            catch (java.io.IOException unavailable) { selfRetire(); }
            admissionBinder = data.getBinder("admissionBinder"); namingGeneration = data.getLong("namingGeneration", -1);
            if (admissionBinder == null || namingGeneration < 1) selfRetire();
            stage("receiving-terminal-record");
            try {
                terminalMap = I2pWireTerminalMap.receive(data.getParcelable("terminalRecord"),
                        I2pPreparationProtocol.terminalRecord(epoch, nonce, boot, parentPid, parentTicks,
                                own.pid, own.startTicks, own.uid, confirmedStart, namingGeneration),
                        data.getLong("terminalDevice", -1), data.getLong("terminalInode", -1), this::stage);
            } catch (Exception unavailable) { selfRetire(); }
            stage("starting-router-worker");
            final boolean firstIdentity = data.getBoolean("explicitFirstIdentity", false);
            final var previousBytes = data.getByteArray("retiredWriter");
            if (previousBytes != null && previousBytes.length > I2pWriterRecord.MAX_BYTES) selfRetire();
            final byte[] previousWriter = previousBytes == null ? null : previousBytes.clone();
            final var previousBinder = data.getBinder("retiredWriterBinder");
            try { new Thread(() -> { try { new I2pRouterRuntime(this, new I2pRouterRuntime.Generation() {
                @Override public void requireAlive() throws java.io.IOException {
                    if (!accepted || !prepared || SystemClock.elapsedRealtime() >= deadline
                            || !parent.isBinderAlive() || I2pRunFence.read(admissionBinder) == I2pRunFence.TERMINAL)
                        throw new java.io.IOException("Owned RUN admission lost");
                }
                @Override public I2pCountedTlsChannel.FetchWindow beginFetch() throws java.io.IOException {
                    // All registration work is local; publish before the potentially blocked parent check.
                    if (!runClaimed || !accepted || !prepared) throw new java.io.IOException("Fetch has no current RUN owner");
                    final var registered = fetchSlot.begin();
                    return new I2pCountedTlsChannel.FetchWindow() {
                        @Override public void check() throws java.io.IOException {
                            registered.check(); requireAlive(); registered.check();
                        }
                        @Override public long remainingMs() throws java.io.IOException {
                            check(); return registered.remainingMs();
                        }
                        @Override public void closeAfterChannelClosure() throws java.io.IOException {
                            registered.closeAfterChannelClosure();
                        }
                    };
                }
                @Override public boolean destinationAllowed() {
                    try { requireAlive(); return I2pRunFence.read(admissionBinder) == I2pRunFence.OWNED; }
                    catch (java.io.IOException unavailable) { selfRetire(); return false; }
                }
                @Override public void stage(String observed) { I2pPreparationService.this.stage(observed); }
                @Override public void observeBroker(crypto.crab.app.purl.ui.web.NativeRouteBroker broker) {
                    if (observedBroker != null || broker == null) selfRetire();
                    observedBroker = broker;
                }
                @Override public void engineReady(int port) {
                    brokerPort = port; observedStage = "engine-route-ready"; send(I2pPreparationProtocol.ENGINE_READY);
                }
                @Override public void retire() { selfRetire(); }
                @Override public void savedStateUnavailable() {
                    try { terminalMap.publish(I2pWireTerminalRecord.Reason.SAVED_STATE_UNAVAILABLE); }
                    finally { selfRetire(); }
                }
                @Override public void wireRetire(net.i2p.router.transport.ntcp.WireBudget.Cause cause) {
                    // Precomputed enum mapping and frame; never acquire WireBudget's monitor here.
                    try { terminalMap.publish(terminalReasons[cause.ordinal()]); }
                    finally { selfRetire(); }
                }
                @Override public void wireSnapshot(net.i2p.router.transport.ntcp.WireBudget.Snapshot snapshot) {
                    final long at = SystemClock.elapsedRealtime();
                    wireObservation = new I2pGenerationOwner.WireObservation(at, snapshot.received,
                            snapshot.sent, snapshot.total, snapshot.peers, snapshot.reseeds, snapshot.peerLimit);
                    if (at - wirePublishedAt >= 1000) {
                        wirePublishedAt = at; send(I2pPreparationProtocol.STAGE);
                    }
                }
            }).run(firstIdentity, namingGeneration, boot, own, epoch, nonce, previousWriter, previousBinder); }
                catch (Throwable startFailure) { selfRetire(); }
            }, "purl-i2p-router").start(); }
            catch (Throwable startFailure) { selfRetire(); }
        }
        if (what == I2pPreparationProtocol.FIRST_READY) {
            final long at = data.getLong("firstReady", -1), now = SystemClock.elapsedRealtime();
            if (!runClaimed || firstReadyClaimed) selfRetire();
            final long readyDeadline;
            try { readyDeadline = I2pPreparationProtocol.firstReadyDeadline(confirmedStart, at, now, deadline); }
            catch (java.io.IOException invalidClock) { selfRetire(); return; }
            firstReadyClaimed = true;
            deadline = readyDeadline; // Never engine-ready/timer/reconnect-reset.
        }
        if (what == I2pPreparationProtocol.ACCEPT && !accepted) {
            accepted = true;
            connectivity = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivity == null) selfRetire();
            try { connectivity.registerDefaultNetworkCallback(network, new Handler(commandsThread.getLooper())); }
            catch (RuntimeException unavailable) { selfRetire(); }
        }
    }

    private boolean matches(int callingPid, Bundle data) {
        final IBinder caller = data.getBinder("parentBinder");
        if (parent == null || own == null || nonce == null || caller == null
                || !parent.equals(caller) || callingPid != parentPid) return false;
        return epoch.equals(data.getString("epoch")) && nonce.equals(data.getString("nonce"))
                && boot.equals(data.getString("boot")) && parentPid == data.getInt("parentPid", -1)
                && parentTicks == data.getLong("parentTicks", -1)
                && own.pid == data.getInt("pid", -1) && own.startTicks == data.getLong("ticks", -1)
                && confirmedStart == data.getLong("confirmedStart", -1);
    }

    private void stage(String observed) {
        observedStage = observed; send(I2pPreparationProtocol.STAGE);
    }

    private void send(int kind) {
        final var receipt = new Bundle();
        receipt.putBinder("workerBinder", serviceBinder);
        receipt.putString("epoch", epoch); receipt.putString("nonce", nonce); receipt.putString("boot", boot);
        receipt.putInt("parentPid", parentPid); receipt.putLong("parentTicks", parentTicks);
        receipt.putInt("pid", own.pid); receipt.putInt("uid", own.uid); receipt.putLong("ticks", own.startTicks);
        receipt.putLong("confirmedStart", confirmedStart); receipt.putParcelable("network", expectedNetwork);
        if (kind == I2pPreparationProtocol.STAGE || kind == I2pPreparationProtocol.ENGINE_READY) {
            receipt.putString("stage", observedStage); receipt.putInt("brokerPort", brokerPort);
            receipt.putLong("namingGeneration", namingGeneration);
            final var broker = observedBroker;
            if (broker != null) {
                // Earlier elapsed anchor conservatively subtracts collection/delivery delay.
                final long at = SystemClock.elapsedRealtime();
                final var rows = broker.observeConnections();
                if (rows.length > I2pConnectionTimes.MAX_CONNECTIONS) selfRetire();
                final var ports = new int[rows.length]; final var ids = new long[rows.length];
                final var idle = new long[rows.length]; final var active = new long[rows.length];
                for (int i = 0; i < rows.length; i++) {
                    ports[i] = rows[i].clientPort; ids[i] = rows[i].incarnation;
                    idle[i] = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(rows[i].idleRemainingNanos);
                    active[i] = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(rows[i].activeRemainingNanos);
                }
                receipt.putLong("timingAt", at); receipt.putIntArray("timingPorts", ports);
                receipt.putLongArray("timingIds", ids); receipt.putLongArray("timingIdle", idle);
                receipt.putLongArray("timingActive", active);
            }
            final var wire = wireObservation;
            if (wire != null) {
                receipt.putLong("wireAt", wire.at);
                receipt.putLong("wireReceived", wire.received); receipt.putLong("wireSent", wire.sent);
                receipt.putLong("wireTotal", wire.total); receipt.putInt("wirePeers", wire.peers);
                receipt.putInt("wireReseeds", wire.reseeds); receipt.putInt("wirePeerLimit", wire.peerLimit);
            }
        }
        try {
            I2pPreparationProtocol.transact(parent, I2pPreparationProtocol.PARENT_DESCRIPTOR, kind, receipt, false);
        } catch (RemoteException | RuntimeException unavailable) { selfRetire(); }
    }

    private final ConnectivityManager.NetworkCallback network = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network value) {
            if (!expectedNetwork.equals(value) || (observedNetwork != null && !observedNetwork.equals(value))) selfRetire();
            observedNetwork = value;
        }
        @Override public void onCapabilitiesChanged(Network value, NetworkCapabilities capabilities) {
            if (observedNetwork == null || !observedNetwork.equals(value)) return;
            internet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            unmetered = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
            unsuspended = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED);
            if (!internet || !validated || !unmetered || !unsuspended) selfRetire();
            reportPrepared();
        }
        @Override public void onBlockedStatusChanged(Network value, boolean blocked) {
            if (observedNetwork == null || !observedNetwork.equals(value)) return;
            if (blocked) selfRetire();
            unblocked = true; reportPrepared();
        }
        @Override public void onLost(Network value) { if (expectedNetwork.equals(value)) selfRetire(); }
        @Override public void onUnavailable() { selfRetire(); }
    };

    private void reportPrepared() {
        if (accepted && !prepared && internet && validated && unmetered && unsuspended && unblocked) {
            prepared = true; send(I2pPreparationProtocol.PREPARED);
        }
    }

    /** No CAS, IPC, cleanup, logging or remembered parent PID can postpone terminal retirement. */
    private static void requireGuard() {
        try { I2pFdGuard.requireAdmitted(); }
        catch (Throwable unavailable) { selfRetire(); }
    }
    private static void selfRetire() {
        Process.killProcess(Process.myPid());
        Runtime.getRuntime().halt(0);
        throw new AssertionError("Private preparation retirement returned");
    }
    @Override public void onDestroy() { selfRetire(); super.onDestroy(); }
}
