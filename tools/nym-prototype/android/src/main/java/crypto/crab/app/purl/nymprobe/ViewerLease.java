package crypto.crab.app.purl.nymprobe;

/** One diagnostic renderer owns process-wide configuration until all original barriers pass. */
final class ViewerLease {
    enum State { EMPTY, APPLYING, READY, RETIRING, CLEARING, BLOCKED }
    private State state = State.EMPTY;
    private long next;
    private long owner;
    synchronized long acquire() {
        if (state != State.EMPTY) throw new IllegalStateException("Viewer route busy");
        state = State.APPLYING;
        return owner = ++next;
    }
    synchronized boolean applied(long token) {
        if (owner != token || state != State.APPLYING) return false;
        state = State.READY;
        return true;
    }
    synchronized boolean admits(long token) { return owner == token && state == State.READY; }
    synchronized void retire(long token) {
        if (token != owner || state == State.EMPTY || state == State.BLOCKED || state == State.CLEARING)
            throw new IllegalStateException("Wrong or quarantined original owner");
        state = State.RETIRING;
    }
    synchronized void clearing(long token, boolean destroyed, boolean callsRetired, boolean brokerRetired) {
        if (owner != token || state != State.RETIRING || !destroyed || !callsRetired || !brokerRetired) {
            throw new IllegalStateException("Original renderer resources remain owned");
        }
        state = State.CLEARING;
    }
    synchronized boolean cleared(long token) {
        if (owner != token || state != State.CLEARING) return false;
        state = State.EMPTY;
        return true;
    }
    synchronized void blocked(long token) {
        if (owner == token && state != State.EMPTY) state = State.BLOCKED;
    }
}
