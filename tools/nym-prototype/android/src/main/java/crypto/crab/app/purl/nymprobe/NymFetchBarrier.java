package crypto.crab.app.purl.nymprobe;

/** Tracks whether Stop, rather than the safety barrier, owned cancellation. */
final class NymFetchBarrier {
    private boolean headers;
    private boolean claimed;
    private boolean expired;
    private boolean interrupted;
    synchronized void headersReached() { headers = true; }
    synchronized boolean claimStop() {
        if (!headers || expired || interrupted || claimed) return false;
        claimed = true;
        return true;
    }
    synchronized void expired() { expired = true; }
    synchronized void interrupted() { interrupted = true; }
    synchronized boolean expiredOrInterrupted() { return expired || interrupted; }
    synchronized boolean validStop() { return claimed && !expired && !interrupted; }
}
