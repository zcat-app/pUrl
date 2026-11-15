package crypto.crab.app.purl.live;

import java.io.IOException;

/** Original worker's cumulative app-created metadata backing; never a storage or retirement grant. */
final class OwnedTransferMetadata {
    static final long LIMIT = 64L*1024*1024;
    // Two ordinary control handshakes <=64KiB; source calls <=768B attributable
    // backing each, including request BAOS/output copies, status/facts/digest
    // arrays/clones and bounded index/argument arrays. Reply content is charged
    // separately against <=L BEFORE allocation by OwnedSourceState.chargeReply.
    static final int CONTROL = 32768, SOURCE = 768;
    // Fixed private owner/facts/job and one <=255-character code including conversion coexistence.
    // This fixed component is independent of file length; Source and status calls
    // consume their separate cumulative allowances before producing metadata.
    static final int SEND_OWNER = 1536;
    // One retained proc observer plus fixed worst-case OPEN/FINISH/CANCEL extras
    // on BOTH endpoints, beyond the combined per-call768B component envelope.
    static final int TERMINAL_EXTRAS = 19968;
    // One reverse workspace witness on both endpoints: retained proc scratch plus
    // bounded job/UUID/native-claim/Parcel metadata. Debited before any producer.
    static final int WORKSPACE_WITNESS = 24576;
    private long used = OwnedProcessObserver.FIXED_BACKING + TERMINAL_EXTRAS + WORKSPACE_WITNESS;
    synchronized void charge(long bytes) throws IOException {
        if (bytes < 0 || bytes > LIMIT - used) throw new IOException("Transfer metadata exhausted");
        used += bytes; // No release/reset on cancellation, malformed reply, callback return or GC.
    }
    void control() throws IOException { charge(CONTROL); }
    void sourceCall() throws IOException { charge(SOURCE); }
    synchronized long charged() { return used; }
}
