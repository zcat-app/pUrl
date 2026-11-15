package crypto.crab.app.purl.live;

import java.io.IOException;
import java.security.MessageDigest;

/** Fact-only lifecycle policy. Tests instantiate models, never native/Binder authority. */
final class OwnedSourceState {
    final long[] facts;
    final byte[] digest;
    private long nativeId, offset, copied, verifiedBytes;
    private boolean bound, fenced, eof, closed, terminalIssued, verified;
    private int bodies = 1, transactions; // Factory body owns the original reader until return.
    OwnedSourceState(long[] facts, byte[] digest) {
        if (facts == null || facts.length != 6 || digest == null || digest.length != 32)
            throw new IllegalArgumentException("Invalid owned source facts");
        this.facts = facts.clone(); this.digest = digest.clone();
    }
    synchronized void bind(long id, long generation, long length) throws IOException {
        if (bound || fenced || id <= 0 || generation != facts[2] || length != facts[5]) throw OwnedSourceReceipt.refused();
        nativeId = id; bound = true;
    }
    synchronized void tags(long id, long generation) throws IOException {
        if (!bound || id != nativeId || generation != facts[2]) throw OwnedSourceReceipt.refused();
    }
    synchronized void enter(long id, long generation, boolean terminal) throws IOException {
        tags(id, generation);
        if (!terminal && (fenced || closed)) throw OwnedSourceReceipt.refused();
        if (bodies >= 64) { fenced = true; throw OwnedSourceReceipt.refused(); }
        bodies++;
    }
    synchronized void leave() {
        if (bodies <= 0) throw new IllegalStateException("Owned source body underflow");
        bodies--;
    }
    synchronized void transaction(boolean entering) {
        if (entering) transactions++;
        else { if (transactions <= 0) throw new IllegalStateException("Owned source transaction underflow"); transactions--; }
    }
    synchronized void fence() { fenced = true; }
    synchronized boolean live() { return bound && !fenced && !closed; }
    synchronized boolean bound() { return bound; }
    synchronized boolean currentOwner() { return bound && !fenced; }
    synchronized void verificationRequest(long position) throws IOException {
        if(!live() || verified || offset!=0 || copied!=0 || position!=verifiedBytes)throw OwnedSourceReceipt.refused();
    }
    synchronized void verifiedStep(long position) throws IOException {
        verificationRequest(position);
        verifiedBytes+=Math.min(OwnedSourceReceipt.VERIFY_STEP,facts[5]-verifiedBytes);
        if(verifiedBytes==facts[5])verified=true;
    }
    synchronized void readRequest(long position, int maximum) throws IOException {
        if (!live() || !verified || position != offset || maximum < 1 || maximum > OwnedSourceReceipt.CHUNK) throw OwnedSourceReceipt.refused();
    }
    synchronized void chargeReply(int count) throws IOException {
        if (count < 0 || copied > facts[5] - count) { fenced = true; throw OwnedSourceReceipt.refused(); }
        copied += count; // No refund for a rejected/late array; no GC observation is authority.
    }
    synchronized void readReturned(long position, int maximum, int count) throws IOException {
        readRequest(position, maximum);
        if (count < 0 || count > maximum || count > facts[5] - offset
                || count == 0 && offset != facts[5]) throw OwnedSourceReceipt.refused();
        if (count == 0) eof = true; else offset += count;
    }
    synchronized void finishRequest(long length, byte[] hash) throws IOException {
        if (!live() || !eof || offset != facts[5] || length != facts[5] || hash == null
                || hash.length != 32 || !MessageDigest.isEqual(hash, digest)) throw OwnedSourceReceipt.refused();
    }
    synchronized boolean issueCancel() {
        fenced = true;
        if (closed || terminalIssued) return false;
        terminalIssued = true; return true;
    }
    synchronized boolean closeObserved() { closed = true; return !fenced; }
    synchronized void authenticatedClose(OwnedSourceReceipt reply, long high, long low,
            long pid, long sequence) throws IOException {
        if (reply.command != OwnedSourceReceipt.FINISH && reply.command != OwnedSourceReceipt.CANCEL)
            throw OwnedSourceReceipt.refused();
        reply.check(high, low, pid, sequence, facts[0], facts[5], digest, facts);
        closeObserved(); // Positive exact close evidence remains valid after a logical fence.
    }
    synchronized boolean closePublicationAllowed() { return closed && bound && !fenced; }
    synchronized boolean closed() { return closed; }
    synchronized boolean retired() { return closed && bodies == 0 && transactions == 0; }
}
