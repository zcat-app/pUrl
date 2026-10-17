package crypto.crab.app.purl.i2pfeasibility;

import crypto.crab.app.purl.i2p.I2pProcessIdentity;

import android.Manifest;
import android.app.Application;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

import java.util.concurrent.atomic.AtomicBoolean;

/** One explicit command in one diagnostic process. Every exit ultimately kills this process. */
public final class I2pOfflineProbeService extends Service {
    public static final int RUN = 1, RESULT = 2, RETIRE = 3, STATE = 4, STATUS = 5;
    public static final int RUN_LOCAL_STARTUP = 6;
    public static final int RUN_PROCESS_STOP = 7, PROCESS_STOP_RESULT = 8,
            PREPARE_PROCESS_STOP = 9, PROCESS_STOP_ADMITTED = 10,
            PROCESS_STOP_STATE = 11, PROCESS_STOP_STATUS = 12, STOP_PROCESS = 13, PROCESS_STOP_RETIRING = 14;
    private final AtomicBoolean occupied = new AtomicBoolean();
    private final AtomicBoolean retiring = new AtomicBoolean();
    private final Messenger commands = new Messenger(new Handler(Looper.getMainLooper(), this::command));
    private IBinder owner;
    private boolean localStartup;
    private boolean processStop;
    private boolean transportProbe;
    private boolean lifetimeProbe;
    private volatile Runnable lifetimeFault;
    private final AtomicBoolean lifetimeFaultStarted = new AtomicBoolean();
    private String processEpoch;
    private int processParentPid;
    private long processStartTicks, processParentStartTicks;
    private LocalAuthority processAuthority;
    private final AtomicBoolean processStarted = new AtomicBoolean();
    private final AtomicBoolean processAdmissionClosed = new AtomicBoolean();
    private final AtomicBoolean processObservationSent = new AtomicBoolean();
    private final AtomicBoolean processExchangeComplete = new AtomicBoolean();
    private static final int PROCESS_GENERATION = 1;
    private final IBinder.DeathRecipient ownerDied = () -> retire("owner-died");

    @Override public void onCreate() {
        super.onCreate();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        new Thread(() -> {
            while (!retiring.get() && !occupied.get() && SystemClock.elapsedRealtime() < deadline) {
                SystemClock.sleep(Math.min(100, Math.max(1, deadline - SystemClock.elapsedRealtime())));
            }
            if (!retiring.get() && !occupied.get()) retire("unclaimed-start");
        }, "p046-admission-watchdog").start();
    }

    @Override public IBinder onBind(Intent intent) { return commands.getBinder(); }
    @Override public int onStartCommand(Intent intent, int flags, int startId) { return START_NOT_STICKY; }

    private boolean command(Message message) {
        if (message.what >= RUN_PROCESS_STOP && message.what <= STOP_PROCESS)
            return processStopCommand(message);
        if (message.what == RUN_LOCAL_STARTUP || message.what == STATE) {
            // Admission precedes invoking/loading either helper through STATE or local RUN.
            if (checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_DENIED
                    || getApplicationContext().getClass() != Application.class) {
                retire("local-permission-admission");
                return true;
            }
        }
        if (message.what == STATE && message.replyTo != null) {
            Message status = Message.obtain(null, STATUS);
            status.arg1 = message.arg1;
            status.getData().putInt("routerConstructions", I2pOfflineProbe.constructionCount()
                    + I2pLocalStartupProbe.constructionCount());
            status.getData().putInt("pid", Process.myPid());
            status.getData().putBoolean("localStartup", localStartup);
            try { message.replyTo.send(status); } catch (RemoteException deadOwner) { retire("status-owner-dead"); }
            return true;
        }
        if (message.what == RETIRE) {
            retire("explicit-retire");
            return true;
        }
        if ((message.what != RUN && message.what != RUN_LOCAL_STARTUP) || occupied.get()) return true;
        String epoch = message.getData().getString("epoch", "");
        if (message.replyTo == null || !epoch.matches("[a-f0-9]{32}")) return true;
        if (!occupied.compareAndSet(false, true)) return true;
        localStartup = message.what == RUN_LOCAL_STARTUP;
        final Messenger reply = message.replyTo;
        owner = reply.getBinder();
        try {
            owner.linkToDeath(ownerDied, 0);
        } catch (RemoteException deadOwner) {
            retire("owner-already-dead");
            return true;
        }
        final long deadline = SystemClock.elapsedRealtime() + (localStartup ? 120000 : 30000);
        final var authority = localStartup ? new LocalAuthority(deadline) : null;
        new Thread(() -> {
            while (!retiring.get() && SystemClock.elapsedRealtime() < deadline) {
                if (authority != null) authority.checkDeadline();
                SystemClock.sleep(Math.min(100, Math.max(1, deadline - SystemClock.elapsedRealtime())));
            }
            if (!retiring.get()) retire("watchdog");
        }, "p046-watchdog").start();
        new Thread(() -> {
            var result = localStartup
                    ? I2pLocalStartupProbe.run(getApplicationContext(), epoch, authority)
                    : I2pOfflineProbe.run(getApplicationContext(), epoch);
            if (retiring.get()) return;
            Message response = Message.obtain(null, RESULT);
            response.setData(result);
            try { reply.send(response); }
            catch (RemoteException deadOwner) { retire("result-owner-dead"); }
        }, "p046-probe").start();
        return true;
    }

    private boolean processStopCommand(Message message) {
        // No I2P class is touched until the no-INTERNET/plain-Application admission.
        if (checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_DENIED
                || getApplicationContext().getClass() != Application.class
                || message.sendingUid != Process.myUid()) {
            retire("process-stop-permission-admission");
            return true;
        }
        if (message.what == PREPARE_PROCESS_STOP) {
            if (occupied.get() || retiring.get()) return true;
            String epoch = message.getData().getString("epoch", "");
            int parent = message.getData().getInt("parentPid", -1);
            long parentTicks = message.getData().getLong("parentStartTicks", -1);
            if (message.replyTo == null || !epoch.matches("[a-f0-9]{32}")
                    || parent <= 0 || parent == Process.myPid() || parentTicks <= 0) return true;
            if (!occupied.compareAndSet(false, true)) return true;
            processStop = true;
            transportProbe = message.getData().getBoolean("transportProbe", false);
            lifetimeProbe = message.getData().getBoolean("lifetimeProbe", false);
            if (lifetimeProbe && !transportProbe) { retire("lifetime-mode-admission"); return true; }
            localStartup = true; // Preserve immediate self-kill deadline authority.
            processEpoch = epoch;
            processParentPid = parent;
            processParentStartTicks = parentTicks;
            owner = message.replyTo.getBinder();
            processAuthority = new LocalAuthority(SystemClock.elapsedRealtime() + 120000);
            new Thread(() -> {
                while (!retiring.get()) {
                    processAuthority.checkDeadline();
                    SystemClock.sleep(100);
                }
            }, "p046-process-stop-watchdog").start();
            try {
                owner.linkToDeath(ownerDied, 0);
                var own = I2pProcessIdentity.read(Process.myPid(), Process.myUid());
                var parentIdentity = I2pProcessIdentity.read(parent, Process.myUid());
                if (parentIdentity.startTicks != parentTicks) throw new IllegalStateException("Parent identity mismatch");
                processStartTicks = own.startTicks;
                Message admission = Message.obtain(null, PROCESS_STOP_ADMITTED);
                admission.setData(processReceipt());
                message.replyTo.send(admission);
                processLog("admitted");
            } catch (Exception unsupported) {
                Log.i(I2pOfflineProbe.TAG, "process-stop admission failure=" + unsupported.getClass().getName()
                        + " pid=" + Process.myPid() + " parentPid=" + processParentPid + " generation=1");
                retire("process-stop-identity-admission");
            }
            return true;
        }
        if (!processStop || retiring.get() || message.replyTo == null
                || !owner.equals(message.replyTo.getBinder())
                || !processEpoch.equals(message.getData().getString("epoch"))
                || message.getData().getInt("parentPid", -1) != processParentPid
                || message.getData().getLong("parentStartTicks", -1) != processParentStartTicks) return true;
        if (message.what == RUN_PROCESS_STOP) {
            if (!processStarted.compareAndSet(false, true)) return true;
            new Thread(() -> {
                Bundle result = lifetimeProbe
                        ? I2pLocalStartupProbe.runForLifetime(getApplicationContext(), processEpoch, processAuthority)
                        : transportProbe
                        ? I2pLocalStartupProbe.runForTransport(getApplicationContext(), processEpoch, processAuthority)
                        : I2pLocalStartupProbe.runForProcessStop(getApplicationContext(), processEpoch, processAuthority);
                if (retiring.get()) return;
                result.putAll(processReceipt());
                processExchangeComplete.set(result.getBoolean("exchangeComplete"));
                Message response = Message.obtain(null, PROCESS_STOP_RESULT);
                response.setData(result);
                // Parent cannot declare Stopped from this observation or send receipt alone.
                processObservationSent.set(true);
                processLog("observation-ready");
                try { new Messenger(owner).send(response); }
                catch (RemoteException gone) { retire("process-stop-result-owner-dead"); }
            }, "p046-process-stop-probe").start();
        } else if (message.what == PROCESS_STOP_STATE) {
            Message status = Message.obtain(null, PROCESS_STOP_STATUS);
            status.arg1 = message.arg1;
            Bundle receipt = processReceipt();
            receipt.putInt("routerConstructions", I2pLocalStartupProbe.constructionCount()
                    + I2pOfflineProbe.constructionCount());
            receipt.putBoolean("admissionClosed", processAdmissionClosed.get());
            receipt.putBoolean("observationSent", processObservationSent.get());
            status.setData(receipt);
            try { message.replyTo.send(status); }
            catch (RemoteException gone) { retire("process-stop-status-owner-dead"); }
        } else if (message.what == STOP_PROCESS) {
            processAdmissionClosed.set(true);
            boolean completed = processObservationSent.get() && processExchangeComplete.get();
            processLog(completed ? "explicit-stop" : "abort-stop");
            Message stopping = Message.obtain(null, PROCESS_STOP_RETIRING);
            Bundle receipt = processReceipt();
            receipt.putBoolean("admissionClosed", true);
            receipt.putBoolean("explicitProcessStop", completed);
            stopping.setData(receipt);
            try { message.replyTo.send(stopping); }
            catch (RemoteException gone) { retire("process-stop-stop-owner-dead"); }
            // Sending this acknowledgement is not death; independent deadline remains active until kill.
            if (lifetimeProbe && completed && lifetimeFault != null) {
                if (lifetimeFaultStarted.compareAndSet(false, true))
                    new Thread(lifetimeFault, "p046-lifetime-router-rejection").start();
            } else retire("process-stop-self-retire");
        }
        return true;
    }

    private Bundle processReceipt() {
        Bundle receipt = new Bundle();
        receipt.putString("epoch", processEpoch);
        receipt.putString("operation", "process-stop");
        receipt.putInt("generation", PROCESS_GENERATION);
        receipt.putInt("pid", Process.myPid());
        receipt.putInt("uid", Process.myUid());
        receipt.putInt("parentPid", processParentPid);
        receipt.putLong("startTicks", processStartTicks);
        receipt.putLong("parentStartTicks", processParentStartTicks);
        return receipt;
    }

    private void processLog(String stage) {
        Log.i(I2pOfflineProbe.TAG, "process-stop stage=" + stage + " pid=" + Process.myPid()
                + " parentPid=" + processParentPid + " uid=" + Process.myUid()
                + " generation=1 startTicks=" + processStartTicks
                + " parentStartTicks=" + processParentStartTicks
                + " monotonicMs=" + SystemClock.elapsedRealtime());
    }

    private void retire(String reason) {
        if (!retiring.compareAndSet(false, true)) return;
        if (processStop) {
            processAdmissionClosed.set(true);
            processLog("retiring");
        }
        Log.i(I2pOfflineProbe.TAG, "forced diagnostic retirement=" + reason + " pid=" + Process.myPid());
        // No potentially blocking service/Binder cleanup precedes a local-stage deadline.
        // Process death is the authority, not cancellation of a Future around upstream code.
        if (localStartup) Process.killProcess(Process.myPid());
        if (owner != null) {
            try { owner.unlinkToDeath(ownerDied, 0); } catch (java.util.NoSuchElementException ignored) { }
        }
        stopSelf();
        // This is not proof that upstream graceful Stop works. No restart or second Router is attempted.
        Process.killProcess(Process.myPid());
    }

    private final class LocalAuthority implements I2pLocalStartupProbe.Authority {
        private final long absoluteDeadline;
        private long phaseDeadline = SystemClock.elapsedRealtime() + 60000;
        private int stage;
        private String phase = "startup";

        LocalAuthority(long absoluteDeadline) { this.absoluteDeadline = absoluteDeadline; }

        @Override public synchronized void enter(int next) {
            checkDeadline();
            if (next == I2pLocalStartupProbe.CLEANUP) {
                if (stage >= I2pLocalStartupProbe.CLEANUP)
                    throw new IllegalStateException("Diagnostic cleanup repeated");
                phaseDeadline = SystemClock.elapsedRealtime() + 10000;
            } else {
                if (next != stage + 1 || next > I2pLocalStartupProbe.EXCHANGE)
                    throw new IllegalStateException("Diagnostic phase order");
                phaseDeadline = SystemClock.elapsedRealtime()
                        + (next == I2pLocalStartupProbe.EXCHANGE ? 10000 : 15000);
            }
            stage = next;
            phase = next == I2pLocalStartupProbe.SESSION_A ? "session-a"
                    : next == I2pLocalStartupProbe.SESSION_B ? "session-b"
                    : next == I2pLocalStartupProbe.EXCHANGE ? "exchange" : "cleanup";
        }

        @Override public synchronized void complete() {
            checkDeadline();
            if (processStop) {
                phase = "await-process-stop";
                // Keep the original 10s cleanup phase and absolute120s bound.
            } else {
                phase = "reported";
                phaseDeadline = absoluteDeadline;
            }
        }

        @Override public void invalidateAdmission() {
            if (processStop && processAdmissionClosed.compareAndSet(false, true)) processLog("admission-closed");
        }

        @Override public void lifetimeFault(Runnable fault) {
            if (!lifetimeProbe || lifetimeFault != null) throw new IllegalStateException("Lifetime fault already owned");
            lifetimeFault = fault;
        }

        @Override public void disconnected() { retire("local-session-disconnected"); }

        synchronized void checkDeadline() {
            long now = SystemClock.elapsedRealtime();
            if (now >= absoluteDeadline) retire("local-absolute-deadline");
            if (now >= phaseDeadline) retire("local-phase-deadline-" + phase);
        }
    }

    @Override public void onDestroy() {
        retire("service-destroyed");
        super.onDestroy();
    }
}
