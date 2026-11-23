package crypto.crab.app.purl.nymprobe;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.SystemClock;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/** Host-side owner of one original private-process Binder and generation. */
final class NymLifecycleSession {
    final long generation;
    final JSONObject facts = new JSONObject();
    private final Context context;
    private final NymGeneration gate;
    private final LinkedBlockingQueue<Bundle> events = new LinkedBlockingQueue<>();
    private final CountDownLatch connected = new CountDownLatch(1);
    private final CountDownLatch dead = new CountDownLatch(1);
    private final HandlerThread replies = new HandlerThread("nym-replies");
    private volatile Messenger remote;
    private volatile IBinder original;
    private final PhoneEpisode owner;
    private final PhoneBindingBarrier bindingBarrier;
    private Messenger caller;
    private boolean repliesStarted;
    private boolean bindingAttempted,startDispatched;
    private boolean bound;
    private volatile boolean closed;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (original != null) return; // Never substitute a re-created service's Binder.
            original = binder;
            remote = new Messenger(binder);
            try { binder.linkToDeath(NymLifecycleSession.this::observedDeath, 0); }
            catch (android.os.RemoteException alreadyDead) { observedDeath(); }
            if(bindingBarrier==null)connected.countDown();else bindingBarrier.connected(connected::countDown);
        }
        @Override public void onServiceDisconnected(ComponentName name) { /* Binder witness is separate. */ }
        @Override public void onNullBinding(ComponentName name) { connected.countDown(); }
    };
    NymLifecycleSession(Context context,NymGeneration gate) throws Exception { this(context,gate,false); }
    NymLifecycleSession(Context context,NymGeneration gate,boolean controlled) throws Exception {
        this(context,gate,null,null);
        try { bindAndStart(controlled,() -> {}); }catch(Exception error) { abandon();throw error; }
    }
    private NymLifecycleSession(Context context,NymGeneration gate,PhoneEpisode owner,PhoneBindingBarrier barrier) throws Exception {
        this.context=context;this.gate=gate;this.owner=owner;this.bindingBarrier=barrier;
        generation=gate.start();facts.put("generation",generation).put("createdMs",SystemClock.elapsedRealtime()).put("sdkStartMessages",0).put("bindingAttempted",false).put("replyThreadStarted",false);
    }
    static NymLifecycleSession prepareOwned(Context context,NymGeneration gate,PhoneEpisode owner,PhoneBindingBarrier barrier) throws Exception {
        if(owner==null)throw new IllegalArgumentException("Original owner required");
        return new NymLifecycleSession(context,gate,owner,barrier);
    }
    void startOwned(PhoneStartBoundary.Check selectedNetwork) throws Exception {
        if(owner==null)throw new IllegalStateException("Not an owned prepared session");
        bindAndStart(false,selectedNetwork);
    }
    private void bindAndStart(boolean controlled,PhoneStartBoundary.Check selectedNetwork) throws Exception {
        if(closed || bindingAttempted || startDispatched)throw new IOException("Original binding/start already attempted or retired");
        if(owner!=null && !owner.current())throw new IOException("Original owner revoked before binding");
        replies.start();repliesStarted=true;facts.put("replyThreadStarted",true);
        caller=new Messenger(new Handler(replies.getLooper(),reply -> { events.add(reply.getData());return true; }));
        if(owner!=null && !owner.current())throw new IOException("Original owner revoked before binding");
        bindingAttempted=true;facts.put("bindingAttempted",true);
        bound=context.bindService(new Intent(context,NymLifecycleService.class),connection,Context.BIND_AUTO_CREATE);
        if(!bound || !connected.await(10,TimeUnit.SECONDS) || remote==null || dead.getCount()==0)
            throw new IOException("Private SDK service did not bind");
        facts.put("binderObservedBeforeStart",true);
        PhoneStartBoundary.Check dispatch=() -> {
            Message start=message(NymLifecycleService.START);start.getData().putBoolean("controlledRefusalAndBlockedStop",controlled);
            startDispatched=true;facts.put("sdkStartMessages",1);remote.send(start);
        };
        boolean admitted;
        if(owner==null) { selectedNetwork.run();dispatch.run();admitted=true; }
        else admitted=PhoneStartBoundary.afterBinding(owner,selectedNetwork,dispatch);
        facts.put("startAdmissionCurrent",admitted);
        if(!admitted)throw new IOException("Original owner revoked during binding; SDK START not sent");
    }
    private Message message(int what) {
        Message message = Message.obtain(null, what);
        Bundle data = new Bundle();
        data.putLong("generation", generation);
        message.setData(data);
        message.replyTo=caller;
        return message;
    }
    private void observedDeath() {
        gate.observedDeath(generation); // Invalidate dispatch before publishing the death witness.
        dead.countDown();
    }
    private Bundle next(long deadline) throws Exception {
        long remaining = deadline - SystemClock.elapsedRealtime();
        if (remaining <= 0) throw new IOException("Original generation deadline expired");
        Bundle event = events.poll(Math.min(remaining, 1000), TimeUnit.MILLISECONDS);
        if (event == null) {
            if (dead.getCount() == 0) throw new IOException("Original SDK process died");
            return next(deadline);
        }
        if (event.getLong("generation") != generation) throw new IOException("Unexpected generation");
        if (!event.getString("process", "").endsWith(":nymLifecycle")
                || event.getInt("uid") != android.os.Process.myUid()
                || event.getInt("pid") == android.os.Process.myPid()) {
            throw new IOException("SDK did not run in the original private process");
        }
        facts.put("pid", event.getInt("pid"));
        facts.put("process", event.getString("process"));
        facts.put("uid", event.getInt("uid"));
        if (event.getString("event").equals("failed")) throw new IOException(event.getString("detail"));
        return event;
    }
    Bundle awaitReady() throws Exception {
        long began = SystemClock.elapsedRealtime();
        long deadline = began + 90000;
        while (true) {
            Bundle event = next(deadline);
            if (event.getString("event").equals("ready")) {
                if (!acceptReady(event)) throw new IOException("Ready callback was stale");
                JSONObject nativeInfo = new JSONObject(event.getString("detail"));
                if (!nativeInfo.getString("endpoint").equals("socks5h://127.0.0.1:31561")) {
                    throw new IOException("Unexpected native endpoint");
                }
                facts.put("native", nativeInfo);
                facts.put("readyMs", SystemClock.elapsedRealtime());
                facts.put("startupMs", SystemClock.elapsedRealtime() - began);
                return event;
            }
        }
    }
    boolean acceptReady(Bundle event) {
        return (owner==null || owner.current()) && dead.getCount() != 0 && "ready".equals(event.getString("event"))
                && gate.ready(event.getLong("generation"));
    }
    int awaitStarting() throws Exception {
        long deadline = SystemClock.elapsedRealtime() + 10000;
        while (true) {
            remote.send(message(NymLifecycleService.QUERY));
            Bundle event = next(deadline);
            int stage = event.getInt("stage");
            if (stage == 2 || stage == 3) {
                facts.put("observedStartupStage", stage);
                return stage;
            }
            if (stage == 4) throw new IOException("Startup completed before cancellation observation");
            SystemClock.sleep(20);
        }
    }
    void stop(boolean startup, boolean callerJoined) throws Exception {
        if(closed)return;
        if(owner!=null)owner.invalidate("SESSION_STOP");
        if(!startDispatched) { retireUnstarted(callerJoined);return; }
        gate.stop(generation);
        facts.put("stopAdmissionClosed", !gate.admits(generation));
        boolean refusedReplacement = false;
        try { gate.start(); } catch (IllegalStateException expected) { refusedReplacement = true; }
        facts.put("replacementRefusedBeforeRetirement", refusedReplacement);
        if (!refusedReplacement) throw new IOException("Replacement admitted with original resources live");
        long began = SystemClock.elapsedRealtime();
        facts.put("forcedRetirementAfterDisconnectDeadline", false);
        unbind(); // No BIND_AUTO_CREATE owner remains when the original process exits.
        if (dead.getCount() != 0) {
            try { remote.send(message(startup ? NymLifecycleService.ABORT : NymLifecycleService.STOP)); }
            catch (android.os.RemoteException failure) { /* Require the independent death witness below. */ }
        }
        boolean died = dead.await(startup ? 5 : 10, TimeUnit.SECONDS);
        if (!died && !startup) {
            facts.put("forcedRetirementAfterDisconnectDeadline", true);
            try { remote.send(message(NymLifecycleService.ABORT)); }
            catch (android.os.RemoteException failure) { /* Still require death. */ }
            died = dead.await(5, TimeUnit.SECONDS);
        }
        boolean disconnected = false;
        boolean abortReceipt = false;
        long receiptDeadline = SystemClock.elapsedRealtime() + 2000;
        while (SystemClock.elapsedRealtime() < receiptDeadline) {
            Bundle event = events.poll(Math.max(1, receiptDeadline - SystemClock.elapsedRealtime()), TimeUnit.MILLISECONDS);
            if (event == null) break;
            if (event.getLong("generation") != generation) throw new IOException("Wrong terminal generation");
            if ("disconnected".equals(event.getString("event"))) disconnected = true;
            if ("aborting".equals(event.getString("event"))) {
                abortReceipt = true;
                facts.put("abortAcceptedStage", event.getInt("stage"));
            }
            if (disconnected || abortReceipt) break;
        }
        facts.put("sdkDisconnectObserved", disconnected);
        boolean refused = listenerRefused();
        facts.put("binderDead", died);
        facts.put("listenerRefused", refused);
        facts.put("callerJoined", callerJoined);
        facts.put("stopMs", SystemClock.elapsedRealtime() - began);
        if (startup && (!abortReceipt || (facts.getInt("abortAcceptedStage") != 2
                && facts.getInt("abortAcceptedStage") != 3))) {
            throw new IOException("ABORT did not observe original native startup");
        }
        replies.quitSafely();
        replies.join(2000);
        facts.put("replyThreadJoined",!replies.isAlive());
        if (replies.isAlive()) throw new IOException("Reply thread did not retire");
        gate.retired(generation, died, refused, callerJoined);
        closed = true;
        facts.put("stopMs",SystemClock.elapsedRealtime()-began);
    }
    Bundle awaitStartReceipt() throws Exception {
        long deadline=SystemClock.elapsedRealtime()+10000;
        while(SystemClock.elapsedRealtime()<deadline) {
            Bundle event=events.poll(Math.max(1,deadline-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS);
            if(event==null)break;
            if(event.getLong("generation")!=generation || event.getInt("uid")!=android.os.Process.myUid()
                    || event.getInt("pid")==android.os.Process.myPid() || !event.getString("process","").endsWith(":nymLifecycle"))
                throw new IOException("Wrong original Start receipt");
            facts.put("pid",event.getInt("pid")).put("uid",event.getInt("uid")).put("process",event.getString("process"));
            if("bound".equals(event.getString("event")) && event.getInt("sdkStartMessages",-1)==1) {
                facts.put("startReceipt",true);return event;
            }
        }
        throw new IOException("No original Start receipt");
    }
    private void retireUnstarted(boolean callerJoined) throws Exception {
        gate.stop(generation);boolean retiredResources=false;
        facts.put("sdkStartMessages",0).put("startAdmissionClosed",owner==null || !owner.current());
        if(!bindingAttempted)retiredResources=true;
        else if(original!=null && remote!=null) {
            remote.send(message(NymLifecycleService.RETIRE_UNSTARTED));unbind();
            boolean died=dead.await(5,TimeUnit.SECONDS),receipt=false;
            long deadline=SystemClock.elapsedRealtime()+2000;
            while(SystemClock.elapsedRealtime()<deadline) {
                Bundle event=events.poll(Math.max(1,deadline-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS);
                if(event==null)break;
                if(event.getLong("generation")!=generation || event.getInt("uid")!=android.os.Process.myUid()
                        || event.getInt("pid")==android.os.Process.myPid() || !event.getString("process","").endsWith(":nymLifecycle"))
                    throw new IOException("Wrong original unstarted retirement");
                facts.put("pid",event.getInt("pid")).put("uid",event.getInt("uid")).put("process",event.getString("process"));
                if("unstarted-retiring".equals(event.getString("event")) && event.getInt("sdkStartMessages",-1)==0) { receipt=true;break; }
            }
            facts.put("binderDead",died).put("unstartedRetirementReceipt",receipt);
            retiredResources=died && receipt;
        }
        // No missing Binder witness or failed bind is converted into successful retirement.
        if(repliesStarted) { replies.quitSafely();replies.join(2000); }
        boolean replyJoined=!replies.isAlive();facts.put("replyThreadJoined",replyJoined).put("callerJoined",callerJoined)
                .put("neverOwnedSdkListener",true).put("unstartedResourcesRetired",retiredResources);
        gate.retiredUnstarted(generation,startDispatched,retiredResources && replyJoined,callerJoined);closed=true;
    }
    void closeAdmission() { if(!closed)gate.stop(generation); }
    void dieWhileReadyForTest() throws Exception {
        if (!admits()) throw new IOException("Unexpected-death test requires readiness");
        facts.put("readyBeforeUnexpectedDeath", true);
        unbind();
        remote.send(message(NymLifecycleService.ABORT));
        if (!dead.await(5, TimeUnit.SECONDS)) throw new IOException("Original death was not observed");
        facts.put("unexpectedDeathObserved", true);
    }
    boolean admits() { return (owner==null || owner.current()) && gate.admits(generation); }
    void abandon() {
        // Failure does not release the generation slot or admit a replacement.
        if (!closed) gate.stop(generation);
        unbind();
        if (!closed && remote != null) {
            try { remote.send(message(startDispatched?NymLifecycleService.ABORT:NymLifecycleService.RETIRE_UNSTARTED)); } catch (Exception ignored) { }
        }
        if(repliesStarted)replies.quitSafely();
    }
    private void unbind() {
        if (bound) { context.unbindService(connection); bound = false; }
    }
    static boolean listenerRefused() throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", 31561), 1000);
            return false;
        } catch (java.net.ConnectException refused) { return true; }
    }
}
