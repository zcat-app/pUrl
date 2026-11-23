package crypto.crab.app.purl.nymprobe;

/** Original epoch: publish revocation first; run captured external effects without its monitor. */
final class PhoneEpisode {
    private volatile String reason;
    private Runnable revoke;
    private boolean startClaimed;
    void bind(Runnable originalRevoke) {
        boolean alreadyRevoked;
        synchronized(this) {
            if(revoke!=null)throw new IllegalStateException("Original session already bound");
            revoke=originalRevoke;alreadyRevoked=reason!=null;
        }
        if(alreadyRevoked)originalRevoke.run();
    }
    boolean invalidate(String why) {
        Runnable action;
        synchronized(this) {
            if(reason!=null)return false;
            reason=why;action=revoke;
        }
        if(action!=null)action.run();
        return true;
    }
    synchronized boolean claimStart() {
        if(reason!=null || startClaimed)return false;
        startClaimed=true;return true;
    }
    boolean current() { return reason==null; }
    String reason() { return reason; }
}
