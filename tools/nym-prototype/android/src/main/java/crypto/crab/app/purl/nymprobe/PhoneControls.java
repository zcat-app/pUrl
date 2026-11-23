package crypto.crab.app.purl.nymprobe;

import java.io.IOException;
import java.net.Socket;
import java.util.IdentityHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import okhttp3.Call;

/** One route's controls. Registration and revocation linearize on this owner, never a later route. */
final class PhoneControls {
    private final BooleanSupplier originalReady;
    private final PhoneEpisode epoch;
    private final IdentityHashMap<Permit,Runnable> active=new IdentityHashMap<>();
    private final java.util.Set<Permit> producers=java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean closed,effectsComplete,effectsFailed;
    private int registered,refused,cancelled;
    PhoneControls(PhoneEpisode epoch,BooleanSupplier originalReady) { this.epoch=epoch;this.originalReady=originalReady; }
    synchronized Permit permit() {
        Permit permit=new Permit();if(!closed && epoch.current())producers.add(permit);return permit;
    }
    void revoke(Runnable closeOriginalGeneration) {
        java.util.ArrayList<Runnable> cancellations;
        synchronized(this) {
            if(closed)return;
            closed=true;cancellations=new java.util.ArrayList<>(active.values());cancelled+=cancellations.size();
        }
        boolean complete=false;
        try {
            closeOriginalGeneration.run();
            for(Runnable cancel:cancellations)cancel.run();
            complete=true;
        } finally {
            synchronized(this) { effectsComplete=complete;effectsFailed=!complete;notifyAll(); }
        }
    }
    synchronized boolean awaitRevocation() throws InterruptedException {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(!effectsComplete && !effectsFailed && System.nanoTime()<deadline)
            TimeUnit.NANOSECONDS.timedWait(this,Math.max(1,deadline-System.nanoTime()));
        return closed && effectsComplete;
    }
    synchronized boolean retired() { return closed && effectsComplete && active.isEmpty() && producers.isEmpty(); }
    synchronized boolean awaitRetired() throws InterruptedException {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(!effectsFailed && !retired() && System.nanoTime()<deadline)
            TimeUnit.NANOSECONDS.timedWait(this,Math.max(1,deadline-System.nanoTime()));
        return retired();
    }
    synchronized int registered() { return registered; }
    synchronized int refused() { return refused; }
    synchronized int cancelled() { return cancelled; }
    synchronized int active() { return active.size(); }
    synchronized int producers() { return producers.size(); }
    final class Permit implements ProbeRequests.Hooks,AutoCloseable {
        volatile boolean registrationRefused;
        private boolean used,finished;
        private void registerResource(Runnable cancel) throws IOException {
            // A network/API query may block or call another component. Never hold this monitor for it.
            boolean ready=epoch.current() && originalReady.getAsBoolean();
            boolean rejected;
            synchronized(PhoneControls.this) {
                if(used || finished)rejected=true;
                else {
                    used=true;rejected=closed || !ready || !epoch.current();
                    if(!rejected) { active.put(this,cancel);registered++; }
                }
                if(rejected) { registrationRefused=true;refused++; }
            }
            if(rejected) { cancel.run();throw new IOException("Original control owner revoked before registration"); }
        }
        @Override public void register(Call original) throws IOException { registerResource(original::cancel); }
        void register(Socket original) throws IOException {
            registerResource(() -> { try { original.close(); }catch(IOException ignored){} });
        }
        @Override public void headersSent(Call original) {}
        @Override public void close() {
            synchronized(PhoneControls.this) { finished=true;active.remove(this);producers.remove(this);PhoneControls.this.notifyAll(); }
        }
    }
}
