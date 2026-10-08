package crypto.crab.app.purl.scannerisolation;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.RemoteException;

import java.util.concurrent.atomic.AtomicBoolean;

/** Diagnostic-only, one transaction; the owner must start explicitly and bind without auto-create. */
public final class ScannerIsolationService extends Service {
    public static final int RUN = 1, RESULT = 2, RETIRE = 3, RETIRED = 4, ADMITTED = 5, DIRECTORY = 6, DIRECTORY_RESULT = 7;
    private final AtomicBoolean occupied = new AtomicBoolean();
    private final AtomicBoolean retiring = new AtomicBoolean();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Messenger commands = new Messenger(new Handler(Looper.getMainLooper(), this::command));
    private volatile Messenger reply;
    private volatile String epoch;
    private volatile boolean descriptorsClosed;
    private ParcelFileDescriptor directory;
    private String directoryEpoch;
    private final IBinder.DeathRecipient ownerDied = this::retire;

    @Override public void onCreate() {
        super.onCreate();
        // Owner has a 10s complete-operation deadline. This emergency self-kill is not a passing outcome.
        main.postDelayed(this::retire, 12000);
    }
    @Override public IBinder onBind(Intent intent) { return commands.getBinder(); }
    @Override public int onStartCommand(Intent intent, int flags, int startId) { return START_NOT_STICKY; }

    private boolean command(Message message) {
        if (message.what == DIRECTORY) {
            Bundle data = message.getData();
            data.setClassLoader(ParcelFileDescriptor.class.getClassLoader());
            ParcelFileDescriptor candidate = data.getParcelable("directoryFd");
            String candidateEpoch = data.getString("epoch", "");
            if (occupied.get() || directory != null || message.replyTo == null
                    || !candidateEpoch.matches("[a-f0-9]{32}")) {
                if (candidate != null) try { candidate.close(); } catch (java.io.IOException ignored) { }
                return true;
            }
            directory = candidate;
            directoryEpoch = candidateEpoch;
            Message admitted = Message.obtain(null, DIRECTORY_RESULT);
            admitted.getData().putString("epoch", candidateEpoch);
            admitted.getData().putString("directoryAdmission", candidate == null ? "missing" : "delivered");
            try { message.replyTo.send(admitted); } catch (RemoteException ignored) { retire(); }
            return true;
        }
        if (message.what == RETIRE) {
            if (occupied.get() && epoch.equals(message.getData().getString("epoch"))) retire();
            return true;
        }
        if (message.what != RUN) return true;
        Bundle request = message.getData();
        request.setClassLoader(ParcelFileDescriptor.class.getClassLoader());
        String candidate = request.getString("epoch", "");
        if (message.replyTo == null || !candidate.matches("[a-f0-9]{32}")
                || !occupied.compareAndSet(false, true)) {
            ScannerIsolationProbe.closeDelegated(request);
            return true;
        }
        epoch = candidate;
        if (directory != null && epoch.equals(directoryEpoch)) request.putParcelable("directoryFd", directory);
        reply = message.replyTo;
        try { reply.getBinder().linkToDeath(ownerDied, 0); }
        catch (RemoteException deadOwner) { ScannerIsolationProbe.closeDelegated(request); retire(); return true; }
        Bundle admitted = new Bundle();
        admitted.putString("epoch", epoch);
        admitted.putInt("pid", Process.myPid());
        admitted.putInt("uid", Process.myUid());
        if (!send(ADMITTED, admitted)) { ScannerIsolationProbe.closeDelegated(request); retire(); return true; }
        new Thread(() -> {
            Bundle result;
            try { result = ScannerIsolationProbe.run(this, request); }
            catch (Throwable failure) {
                result = new Bundle();
                result.putString("epoch", epoch);
                result.putString("failureClass", failure.getClass().getSimpleName());
            } finally {
                descriptorsClosed = ScannerIsolationProbe.closeDelegated(request);
            }
            result.putBoolean("descriptorsClosed", descriptorsClosed);
            if (!send(RESULT, result)) retire();
            // Wait for explicit owner retirement after it removes its binding. Never accept a second RUN.
        }, "p047-isolation-probe").start();
        return true;
    }

    private boolean send(int what, Bundle data) {
        try {
            Message response = Message.obtain(null, what);
            response.setData(data);
            reply.send(response);
            return true;
        } catch (RemoteException failure) { return false; }
    }

    private void retire() {
        if (!retiring.compareAndSet(false, true)) return;
        if (reply != null) {
            Bundle ack = new Bundle();
            ack.putString("epoch", epoch);
            ack.putBoolean("descriptorsClosed", descriptorsClosed);
            send(RETIRED, ack);
            try { reply.getBinder().unlinkToDeath(ownerDied, 0); }
            catch (java.util.NoSuchElementException ignored) { }
        }
        stopSelf();
        main.postDelayed(() -> Process.killProcess(Process.myPid()), 100);
    }
    @Override public void onDestroy() { retire(); super.onDestroy(); }
}
