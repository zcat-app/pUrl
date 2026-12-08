package crypto.crab.app.purl.model;

import crypto.crab.app.purl.live.LiveFilePolicy;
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

    /** Retained attempt ceiling, independent of Source sequence and byte accounting. */
    static final class SourceAttempts {
        private final int maximum;
        private int entered;
        private boolean fenced;

        SourceAttempts(long bytes) throws IOException {
            if (bytes < 0 || bytes > LiveFilePolicy.MAX_BYTES) throw new IOException("Source attempt capacity refused");
            maximum=(int)((bytes+32767)/32768 + Math.max(1,(bytes+1048575)/1048576))+36;
        }

        synchronized boolean enter() {
            if (fenced || entered==maximum) return false;
            entered++;
            return true;
        }
        synchronized void fence() { fenced=true; }
    }
}
