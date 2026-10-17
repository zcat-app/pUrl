package crypto.crab.app.purl.i2pfeasibility;

import android.Manifest;
import android.app.Application;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.SharedMemory;
import android.os.SystemClock;

import net.i2p.router.transport.ntcp.OwnedNtcpPeer;
import net.i2p.router.transport.ntcp.WireBudget;

import java.io.File;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Selected SDK36 diagnostic only. Never named in ordinary or offline diagnostic manifests. */
@androidx.annotation.RequiresApi(36)
public class I2pNtcpPeerService extends Service {
    public static final int CREATE = 1, DESCRIPTOR = 2, SELECT = 3, SEND = 4, OBSERVE = 5,
            DISCONNECT = 6, RETIRE = 7, RESULT = 8, TLS = 9;
    public static final int RECEIPT_BYTES = 4096;
    public static final int RECEIPT_MAGIC = 0x50303436;
    private final ThreadPoolExecutor work = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1));
    private final Messenger commands = new Messenger(new Handler(Looper.getMainLooper(), this::command));
    private IBinder owner;
    private String epoch;
    private OwnedNtcpPeer peer;
    private SharedMemory shared;
    private ByteBuffer receipt;
    private volatile boolean claimed;

    public static final class First extends I2pNtcpPeerService { }
    public static final class Second extends I2pNtcpPeerService { }
    @Override public void onCreate() {
        super.onCreate();
        new Thread(() -> {
            SystemClock.sleep(10000);
            if (!claimed) retireNow();
        }, "p046-unclaimed-peer-deadline").start();
    }
    @Override public IBinder onBind(Intent intent) { return commands.getBinder(); }
    @Override public int onStartCommand(Intent intent, int flags, int id) { return START_NOT_STICKY; }
    @Override public void onDestroy() { retireNow(); }

    private boolean command(Message incoming) {
        if (Build.VERSION.SDK_INT != 36 || messageUid(incoming) != Process.myUid()
                || !getPackageName().equals("crypto.crab.app.purl.i2pfeasibility")
                || getApplicationContext().getClass() != Application.class
                || checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED) {
            retireNow(); return true;
        }
        final var data = new Bundle(incoming.getData()); final int operation = incoming.what;
        final int request = incoming.arg1; final Messenger reply = incoming.replyTo;
        if (reply == null || request <= 0) { retireNow(); return true; }
        if (operation == CREATE) {
            if (claimed || !data.getString("epoch", "").matches("[a-f0-9]{32}")) { retireNow(); return true; }
            claimed = true; epoch = data.getString("epoch"); owner = reply.getBinder();
            try { owner.linkToDeath(I2pNtcpPeerService::retireNow, 0); }
            catch (Exception lost) { retireNow(); return true; }
            final long deadline = SystemClock.elapsedRealtime() + 300000;
            new Thread(() -> {
                while (SystemClock.elapsedRealtime() < deadline) {
                    try { OwnedNtcpPeer.requireLoopbackOnly(); }
                    catch (Exception external) { retireNow(); }
                    SystemClock.sleep(50);
                }
                retireNow();
            }, "p046-ntcp-owned-deadline").start();
        } else if (!claimed || !owner.equals(reply.getBinder()) || !epoch.equals(data.getString("epoch"))) {
            retireNow(); return true;
        }
        if (operation == RETIRE) { retireNow(); return true; }
        try {
            work.execute(() -> {
                final var result = new Bundle(); result.putString("epoch", epoch); result.putInt("pid", Process.myPid());
                try {
                    switch (operation) {
                        case CREATE -> {
                            shared = data.getParcelable("receipt", SharedMemory.class);
                            if (shared == null || shared.getSize() != RECEIPT_BYTES) throw new IllegalArgumentException("Receipt size");
                            receipt = shared.mapReadWrite().order(ByteOrder.BIG_ENDIAN);
                            if (receipt.getInt(0) != RECEIPT_MAGIC || receipt.getInt(4) != 0) throw new IllegalArgumentException("Receipt state");
                            final var root = new File(getNoBackupFilesDir(), "p046-ntcp-wire/" + epoch);
                            if (!root.mkdirs()) throw new IllegalStateException("Fresh state required");
                            peer = new OwnedNtcpPeer(root, data.getInt("port"), this::terminal);
                            peer.start(); result.putInt("port", data.getInt("port"));
                        }
                        case DESCRIPTOR -> result.putByteArray("descriptor", peer.descriptorForRelay(data.getInt("relayPort")));
                        case SELECT -> peer.selectRemote(data.getByteArray("descriptor"));
                        case SEND -> peer.sendBatch(data.getInt("count"));
                        case OBSERVE -> {
                            result.putLongArray("observation", peer.observe());
                            result.putIntArray("endpoints", peer.endpoints());
                        }
                        case DISCONNECT -> peer.disconnectRemote();
                        case TLS -> result.putLong("tlsBytes", crypto.crab.app.purl.i2p.I2pNtcpTlsProbe.consume(
                                peer.budget, data.getInt("port"), data.getByteArray("certificate")));
                        default -> throw new IllegalArgumentException("Unknown selected operation");
                    }
                    result.putBoolean("passed", true);
                } catch (Throwable failure) {
                    result.putBoolean("passed", false); result.putString("failure", failure.getClass().getName());
                    result.putString("message", failure.getMessage());
                }
                final var response = Message.obtain(null, RESULT); response.arg1 = request; response.setData(result);
                try { reply.send(response); } catch (Exception lost) { retireNow(); }
            });
        } catch (RuntimeException busy) { retireNow(); }
        return true;
    }
    private static int messageUid(Message message) { return message.sendingUid; }

    /** Pre-mapped scalar publication only; no Binder call, file operation, logging or router cleanup. */
    private void terminal(WireBudget.Cause cause) {
        receipt.putInt(8, Process.myPid()); receipt.putLong(16, SystemClock.elapsedRealtime());
        receipt.putInt(12, cause.ordinal()); VarHandle.releaseFence(); receipt.putInt(4, 1);
        retireNow();
    }
    private static void retireNow() {
        Process.killProcess(Process.myPid()); Runtime.getRuntime().halt(0);
        throw new AssertionError("Private diagnostic retirement returned");
    }
}
