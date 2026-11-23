package crypto.crab.app.purl.nymprobe;

import java.util.concurrent.CountDownLatch;

/** Test-only publication checkpoint. Never blocks Android's ServiceConnection callback/main thread. */
final class PhoneBindingBarrier {
    final CountDownLatch observed=new CountDownLatch(1);
    private Runnable publication;
    private boolean released;
    void connected(Runnable publish) {
        boolean now;
        synchronized(this) { now=released;if(!now)publication=publish; }
        observed.countDown();if(now)publish.run();
    }
    void release() {
        Runnable publish;
        synchronized(this) { released=true;publish=publication;publication=null; }
        if(publish!=null)publish.run();
    }
}
