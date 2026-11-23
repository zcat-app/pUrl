package crypto.crab.app.purl.nymprobe;

import android.os.SystemClock;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;

/** Creation uses the installed authority; all later callbacks retain their original owner. */
final class PhoneActivityOwner {
    interface Listener { void stopped(); void destroyed(); }
    static final AtomicReference<PhoneActivityOwner> INSTALLED=new AtomicReference<>();
    final String nonce=UUID.randomUUID().toString();
    final CountDownLatch firstResume=new CountDownLatch(1),destroyed=new CountDownLatch(1);
    final AtomicInteger resumes=new AtomicInteger(),stops=new AtomicInteger();
    final ConcurrentLinkedQueue<JSONObject> events=new ConcurrentLinkedQueue<>();
    final Listener listener;
    volatile NymPhoneActivity activity;
    volatile String failure;
    PhoneActivityOwner(Listener listener) {
        this.listener=listener;
        if(!INSTALLED.compareAndSet(null,this))throw new IllegalStateException("Original Activity owner remains installed");
    }
    void event(String name) {
        try {
            if(events.size()>=64) { failure="Lifecycle event bound"; return; }
            events.add(new JSONObject().put("event",name).put("atMs",SystemClock.elapsedRealtime()));
        } catch(Exception error) { failure=error.toString(); }
    }
    JSONArray snapshot() { return new JSONArray(new java.util.ArrayList<>(events)); }
    void release() { INSTALLED.compareAndSet(this,null); }
}
