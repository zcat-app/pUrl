package crypto.crab.app.purl.nymprobe;

import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/** Original default identity. No monitor is held while revoking the original epoch. */
final class PhoneDefaultOwner {
    private final Object original;
    private final PhoneEpisode episode;
    final CountDownLatch lost=new CountDownLatch(1);
    private final AtomicBoolean closed=new AtomicBoolean();
    PhoneDefaultOwner(Object original,PhoneEpisode episode) { this.original=Objects.requireNonNull(original);this.episode=episode; }
    boolean available(Object network) {
        if(closed.get() || original.equals(network))return false;
        episode.invalidate("NETWORK_REPLACED");lost.countDown();return true;
    }
    boolean disconnected(Object network) {
        if(closed.get() || !original.equals(network))return false;
        episode.invalidate("NETWORK_LOST");lost.countDown();return true;
    }
    void registered(Object current) {
        if(!closed.get() && !original.equals(current)) { episode.invalidate("NETWORK_CHANGED_DURING_REGISTRATION");lost.countDown(); }
    }
    boolean close() { return closed.compareAndSet(false,true); }
    boolean closed() { return closed.get(); }
}
