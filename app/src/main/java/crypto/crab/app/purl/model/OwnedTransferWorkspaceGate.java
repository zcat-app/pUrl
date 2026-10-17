package crypto.crab.app.purl.model;

import java.io.IOException;

/** Original binding's local state only; identity is independently authenticated by its Binder. */
final class OwnedTransferWorkspaceGate {
    private boolean attempted, witnessAttempted, confirmed, fenced;
    private long nativeOwner;
    synchronized void begin() throws IOException {
        if (attempted || fenced) { fenced=true; throw new IOException("Workspace preparation already attempted"); }
        attempted=true;
    }
    synchronized void enterWitness() throws IOException {
        if (!attempted || witnessAttempted || fenced) { fenced=true; throw new IOException("Workspace witness already attempted"); }
        witnessAttempted=true;
    }
    synchronized void confirm(long originalNativeOwner) throws IOException {
        if (!attempted || !witnessAttempted || confirmed || fenced || originalNativeOwner<=0) {
            fenced=true; throw new IOException("Workspace witness refused");
        }
        nativeOwner=originalNativeOwner; confirmed=true;
    }
    synchronized boolean current() { return sourceAllowed(false); }
    synchronized boolean sourceAllowed(boolean terminalClose) {
        return confirmed && nativeOwner>0 && (terminalClose || !fenced);
    }
    synchronized void fence() { fenced=true; } // No reset, replacement or quota-release transition.
}
