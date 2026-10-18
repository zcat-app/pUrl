package crypto.crab.app.purl.model;

/** Original live operation's transport/local boundary; retirement itself is proved by its owner. */
final class OwnedLiveTransportPhase {
    private boolean retired,revoked;
    synchronized boolean revoke(boolean expiry,Runnable fence) {
        if(expiry && retired)return false;
        if(!revoked){revoked=true;fence.run();}
        return true;
    }
    /** Called only after original native, storage and process retirement has actually completed. */
    synchronized boolean revoked() {return revoked;}
    synchronized boolean retired() {retired=true;return !revoked;}
}
