package crypto.crab.app.purl.nymprobe;

/** One original Session owns this policy. Its lock also serializes actual socket closure. */
final class ViewerTunnelCheckpoint {
    private enum State { WAITING, PAUSED, CLAIMED, STOPPED, CLOSED }
    private State state=State.WAITING;
    private final NymFetchBarrier barrier=new NymFetchBarrier();
    synchronized boolean reached() {
        if(state!=State.WAITING)return false;
        state=State.PAUSED; barrier.headersReached(); return true;
    }
    synchronized boolean claimStop() {
        if(state!=State.PAUSED || !barrier.claimStop())return false;
        state=State.CLAIMED; return true;
    }
    synchronized void stopped() {
        if(state!=State.CLAIMED)throw new IllegalStateException("Original Stop claim lost");
        state=State.STOPPED;
    }
    synchronized void independentClose() { if(state!=State.STOPPED)state=State.CLOSED; }
    synchronized void expired() { barrier.expired(); }
    synchronized void interrupted() { barrier.interrupted(); }
    synchronized boolean validStop() { return state==State.STOPPED && barrier.validStop(); }
    synchronized boolean barrierFailed() { return barrier.expiredOrInterrupted(); }
}
