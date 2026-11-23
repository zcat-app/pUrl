package crypto.crab.app.purl.nymprobe;

import android.app.Application;
import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.RemoteException;

/** One SDK attempt per private process. No exported Binder and no application data. */
public final class NymLifecycleService extends Service {
    static final int START = 1, QUERY = 2, STOP = 3, ABORT = 4, RETIRE_UNSTARTED = 5;
    private Messenger caller;
    private long generation;
    private boolean attempted;
    private boolean stopping;
    private boolean controlledRefusalAndBlockedStop;
    private final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message message) {
            if(message.what==RETIRE_UNSTARTED && !attempted && message.getData().getLong("generation")>0 && message.replyTo!=null) {
                generation=message.getData().getLong("generation");caller=message.replyTo;
                Bundle data=new Bundle();data.putString("event","unstarted-retiring");data.putLong("generation",generation);
                data.putInt("uid",Process.myUid());data.putInt("pid",Process.myPid());data.putString("process",Application.getProcessName());
                data.putInt("sdkStartMessages",0); // No JNI/native stage query: START was never received.
                Message reply=Message.obtain();reply.setData(data);
                try { caller.send(reply); }catch(RemoteException ignored){}
                retireProcess();
            } else if (message.what == START && !attempted) {
                attempted = true;
                generation = message.getData().getLong("generation");
                controlledRefusalAndBlockedStop = message.getData().getBoolean("controlledRefusalAndBlockedStop");
                caller = message.replyTo;
                send("bound", null);
                new Thread(() -> {
                    try {
                        NymNative.initializeVerifier(getApplicationContext());
                        String result = NymNative.start();
                        if (controlledRefusalAndBlockedStop) {
                            throw new java.io.IOException("CONTROLLED_REQUESTER_REFUSAL");
                        }
                        send("ready", result);
                    } catch (Throwable error) {
                        send("failed", error.toString());
                    }
                }, "nym-start").start();
            } else if (attempted && message.getData().getLong("generation") == generation) {
                if (message.what == QUERY) send("stage", null);
                else if (message.what == ABORT) {
                    send("aborting", null); // Original service's stage when ABORT is accepted.
                    retireProcess();
                }
                else if (message.what == STOP && !stopping) {
                    stopping = true;
                    if (controlledRefusalAndBlockedStop) return; // Test the caller's actual timeout/ABORT path.
                    new Thread(() -> {
                        try {
                            NymNative.stop();
                            send("disconnected", null);
                        } catch (Throwable error) {
                            send("disconnect-failed", error.toString());
                        } finally {
                            retireProcess();
                        }
                    }, "nym-stop").start();
                }
            }
        }
    });
    private void send(String event, String detail) {
        Bundle data = new Bundle();
        data.putString("event", event);
        data.putLong("generation", generation);
        data.putInt("pid", Process.myPid());
        data.putInt("uid", Process.myUid());
        data.putString("process", Application.getProcessName());
        data.putInt("stage", NymNative.stage());
        data.putInt("sdkStartMessages",attempted?1:0);
        if (detail != null) data.putString("detail", detail);
        Message reply = Message.obtain();
        reply.setData(data);
        try { caller.send(reply); } catch (RemoteException ignored) { /* Caller may have retired. */ }
    }
    private static void retireProcess() {
        if (!Application.getProcessName().endsWith(":nymLifecycle")) {
            throw new IllegalStateException("Refuse retirement outside the private SDK process");
        }
        Process.killProcess(Process.myPid());
        System.exit(0);
        throw new AssertionError("Private process retirement returned");
    }
    @Override public IBinder onBind(Intent intent) { return messenger.getBinder(); }
}
