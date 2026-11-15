package crypto.crab.app.purl.live;

import android.os.Looper;
import deliverycore.Client;
import deliverycore.ReceiveEvents;
import deliverycore.ReceiveOffer;
import deliverycore.ReceiveOperation;
import java.io.IOException;
import java.security.MessageDigest;

/** Concrete original-owner bridge. No UI, scanner, publication or public factory authority. */
final class OwnedReceiveAdapter {
    private final OwnedInboundStorageAdapter storage;
    private final Client nativeClient;
    private final ReceiveEvents events;
    private final long[] identity;
    private final byte[] digest = new byte[32]; // Fixed original control metadata, never a per-chunk producer.
    private volatile boolean fenced;
    private ReceiveOperation nativeOperation;
    private OwnedInboundStorageAdapter.StorageReceipt receipt;
    private long nativeID, nativeGeneration, declared = -1;
    private boolean bound, failed, drainAttempted, drained, abortAttempted, aborted;
    private boolean observationAttempted, actorsDrained;

    private OwnedReceiveAdapter(OwnedInboundStorageAdapter storage, ReceiveEvents events) throws IOException {
        if (storage == null || events == null || storage.originalClient == null) throw refused();
        this.storage = storage; this.events = events; nativeClient = storage.originalClient;
        final var job = storage.job;
        identity = new long[]{storage.owner.getMostSignificantBits(), storage.owner.getLeastSignificantBits(),
                job.job.getMostSignificantBits(), job.job.getLeastSignificantBits(),
                job.boot.getMostSignificantBits(), job.boot.getLeastSignificantBits(),
                storage.incarnation.getMostSignificantBits(), storage.incarnation.getLeastSignificantBits(),
                job.worker, job.operation, job.generation, storage.workspaceOwner,
                storage.storagePid, storage.storageStartTicks, storage.storageUid,
                storage.transferPid, storage.transferStartTicks, storage.transferUid, 1};
    }

    /** Sole private factory retains even an uncertain original native result; never retries/rebinds. */
    static OwnedReceiveAdapter capture(OwnedInboundStorageAdapter storage, String code,
            boolean originConfirmed, ReceiveEvents events) throws IOException {
        worker();
        final var result = new OwnedReceiveAdapter(storage, events);
        try {
            storage.verifyPrepared();
            result.nativeOperation = result.captureNative(code, originConfirmed);
            final var actual = result.nativeOperation;
            if(actual!=null)storage.bindCapturedReceive(actual);
            if (actual == null || !result.bound || actual.id() != result.nativeID
                    || actual.sinkGeneration() != result.nativeGeneration) throw refused();
        } catch (Exception | LinkageError failure) {
            result.failed = true; result.nativeFence();
            if (result.nativeOperation != null) {
                try { result.nativeOperation.cancel(); }
                catch (RuntimeException | LinkageError unknown) { /* Retain original result and all charge. */ }
            } else {
                try { storage.abort(); }
                catch (IOException unknown) { /* Retained original action; no replacement or retirement fact. */ }
            }
        }
        return result;
    }
    ReceiveOperation capturedOperation() { return failed || !bound ? null : nativeOperation; }
    /** The only completed local receipt handoff; transport must ACTUALLY be retired before detaching Tor. */
    OwnedInboundStorageAdapter.StorageReceipt completedReceipt() throws IOException {
        worker();
        final ReceiveOperation actual;final OwnedInboundStorageAdapter.StorageReceipt exact;
        synchronized(this) {
            if(failed || fenced || !bound || receipt==null || !drained || !actorsDrained)throw refused();
            actual=nativeOperation;exact=receipt;
        }
        if(actual==null || actual.id()!=nativeID || actual.sinkGeneration()!=nativeGeneration || !actual.retired())throw refused();
        storage.retireReceiveRoute(actual,exact);
        return storage.currentReceipt();
    }
    boolean constructionFailed() { return failed; }
    private native ReceiveOperation captureNative(String code, boolean originConfirmed) throws Exception;

    // Methods below are private concrete JNI callbacks. They accept no caller
    // receipt/factory/Client, and never equate nativeID with the storage action.
    private void nativeBind(long operation, long generation) throws IOException {
        worker();
        synchronized (this) {
            if (fenced || bound || operation <= 0 || generation != storage.job.generation) throw refused();
            nativeID = operation; nativeGeneration = generation; bound = true;
        }
    }
    private void tags(long operation, long generation, boolean terminal) throws IOException {
        worker();
        synchronized (this) {
            if (!bound || operation != nativeID || generation != nativeGeneration || (!terminal && fenced)) throw refused();
        }
    }
    private void nativePrepare(long operation, long generation) throws IOException {
        tags(operation, generation, false); storage.verifyPrepared(); tags(operation, generation, false);
    }
    private void nativeReserve(long operation, long generation, long length, long charged) throws IOException {
        tags(operation, generation, false);
        if (length < 0 || length > LiveFilePolicy.MAX_BYTES) throw refused();
        final long calls = (length + 32767) / 32768;
        if (charged != length + 2L * 32768 * calls + 1024 * calls) throw refused();
        synchronized (this) { if (declared != -1) throw refused(); }
        storage.accept(length);
        tags(operation, generation, false);
        synchronized (this) { declared = length; }
    }
    private void nativePrepareWrite(long operation, long generation, long offset, int count) throws IOException {
        tags(operation, generation, false); storage.prepareWrite(offset, count);
    }
    private void nativeWritePrepared(long operation, long generation, long offset, int count) throws IOException {
        tags(operation, generation, false); storage.writePrepared(offset, count); tags(operation, generation, false);
    }
    private void nativePrepareCommit(long operation, long generation, long length) throws IOException {
        tags(operation, generation, false);
        synchronized (this) { if (length != declared || receipt != null) throw refused(); }
    }
    private long nativeCommit(long operation, long generation, long length) throws IOException {
        nativePrepareCommit(operation, generation, length);
        final var actual = storage.finish(length, digest);
        // Only the same retained original receipt object can become this bridge's
        // proof; no reconstruction from a returned allocation or caller digest.
        if (actual == null || actual != storage.currentReceipt() || !actual.owner.equals(storage.owner)
                || !actual.job.equals(storage.job.job) || !actual.incarnation.equals(storage.incarnation)
                || actual.operation != storage.job.operation || actual.generation != storage.job.generation
                || actual.allocation <= 0 || actual.length != length
                || !MessageDigest.isEqual(actual.sha256(), digest)) throw refused();
        tags(operation, generation, false);
        synchronized (this) { if (fenced) throw refused(); receipt = actual; }
        return actual.allocation;
    }
    private void nativeDrain(long operation, long generation) throws IOException {
        tags(operation, generation, false);
        synchronized (this) {
            if (drained) return;
            if (drainAttempted || receipt == null) throw refused();
            drainAttempted = true;
        }
        storage.drain(); tags(operation, generation, false);
        synchronized (this) { drained = true; }
    }
    private void nativeFence() { fenced = true; storage.fence(); } // Never enters a monitor or waits for I/O.
    private void nativeAbort(long operation, long generation) throws IOException {
        nativeFence(); tags(operation, generation, true);
        synchronized (this) {
            if (aborted) return;
            if (abortAttempted) throw refused();
            abortAttempted = true; observationAttempted = false; actorsDrained = false;
        }
        storage.abort();
        synchronized (this) { aborted = true; }
    }
    private boolean nativeRetired(long operation, long generation) throws IOException {
        tags(operation, generation, true);
        synchronized (this) {
            if (actorsDrained) return true;
            if (!aborted && !drained) return false;
            if (observationAttempted) return false;
            observationAttempted = true; // Finite observation; unknown/false retains charge and blocks retirement.
        }
        final boolean actual = storage.actorsRetired();
        synchronized (this) { actorsDrained = actual; return actual; }
    }
    private int nativeOffer(long operation, ReceiveOffer offer, int milliseconds) throws Exception {
        tags(operation, nativeGeneration, false);
        if (offer == null || offer.operationID() != operation || offer.generation() != nativeGeneration) throw refused();
        return events.offer(operation, offer, milliseconds);
    }
    private int nativeProgress(long operation, long received, long total) throws Exception {
        tags(operation, nativeGeneration, false); return events.progress(operation, received, total);
    }
    private int nativeOutcome(long operation, int status) throws Exception {
        tags(operation, nativeGeneration, false);
        synchronized (this) { if (status == 1 && receipt == null) throw refused(); }
        return events.outcome(operation, status);
    }
    private static IOException refused() { return new IOException("Original Receive bridge refused"); }
    private static void worker() {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IllegalStateException("Owned Receive requires a worker");
    }
}
