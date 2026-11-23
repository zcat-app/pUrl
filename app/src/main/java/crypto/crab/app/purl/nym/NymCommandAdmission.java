package crypto.crab.app.purl.nym;

/** Linearizes claims and revocation for the original Binder. No IPC runs under this monitor. */
final class NymCommandAdmission {
    private boolean revoked;
    private boolean startClaimed;
    private boolean loadClaimed;

    synchronized boolean claimStart() {
        if (revoked || startClaimed) return false;
        startClaimed = true;
        return true;
    }

    synchronized boolean claimLoad() {
        if (revoked || !startClaimed || loadClaimed) return false;
        loadClaimed = true;
        return true;
    }

    synchronized boolean startCurrent() { return startClaimed && !revoked; }

    synchronized boolean startWasClaimed() { return startClaimed; }

    /** True when Start is already owned and cancellation must follow it on the command executor. */
    synchronized boolean revoke() {
        revoked = true;
        return startClaimed;
    }
}
