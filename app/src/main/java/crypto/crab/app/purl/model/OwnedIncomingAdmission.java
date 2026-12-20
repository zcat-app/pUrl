package crypto.crab.app.purl.model;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Post-transfer quarantine admission and cancellation boundary shared by OwnedContentService
 * and JVM regressions. Runs on the serialized storage worker while observing cancellation
 * lock-free from outside that worker, cleaning up owned bytes and suppressing late publication.
 */
final class OwnedIncomingAdmission {
    enum Outcome { ADMITTED, REFUSED, CANCELLED, FAILED }
    record Result(Outcome outcome, OwnedContentLedger.Allocation allocation, long receivedCode) { }

    static Result admit(OwnedContentStore store,
                        OwnedContentStore.InboundReceipt receipt,
                        ArchiveLimits.Transfer transfer,
                        ArchiveLimits limits,
                        OwnedLiveTransportPhase phase,
                        BooleanSupplier ownerCancelled,
                        Consumer<OwnedContentLedger.Allocation> publish) throws IOException {
        if (store == null || receipt == null || transfer == null || limits == null
                || phase == null || ownerCancelled == null || publish == null)
            throw new IllegalArgumentException("Missing incoming admission owner");
        final BooleanSupplier cancelled = () -> ownerCancelled.getAsBoolean() || phase.revoked();
        if (cancelled.getAsBoolean()) {
            discardQuarantine(store, receipt);
            return new Result(Outcome.CANCELLED, null, -1);
        }
        if (!transfer.matchesLimits(limits)) {
            discardQuarantine(store, receipt);
            throw new IllegalArgumentException("Frozen transfer limits mismatch");
        }
        if (!transfer.acceptsOffer(receipt.length())) {
            discardQuarantine(store, receipt);
            return new Result(Outcome.REFUSED, null, -2);
        }
        return admit(store, receipt, transfer.fileOnly(), limits, phase, ownerCancelled, publish);
    }

    static Result admit(OwnedContentStore store,
                        OwnedContentStore.InboundReceipt receipt,
                        boolean fileOnly,
                        ArchiveLimits limits,
                        OwnedLiveTransportPhase phase,
                        BooleanSupplier ownerCancelled,
                        Consumer<OwnedContentLedger.Allocation> publish) throws IOException {
        if (store == null || receipt == null || phase == null || ownerCancelled == null || publish == null)
            throw new IllegalArgumentException("Missing incoming admission owner");
        final BooleanSupplier cancelled = () -> ownerCancelled.getAsBoolean() || phase.revoked();
        if (cancelled.getAsBoolean()) {
            discardQuarantine(store, receipt);
            return new Result(Outcome.CANCELLED, null, -1);
        }
        try {
            final var admitted = store.admitIncoming(receipt, fileOnly, limits, cancelled);
            if (cancelled.getAsBoolean()) {
                discardAllocation(store, admitted);
                return new Result(Outcome.CANCELLED, null, -1);
            }
            publish.accept(admitted);
            return new Result(Outcome.ADMITTED, admitted, admitted.id);
        } catch (InterruptedIOException cancelledDuringWork) {
            discardQuarantine(store, receipt);
            return new Result(Outcome.CANCELLED, null, -1);
        } catch (ReceivedContentClassifier.Refused refused) {
            discardQuarantine(store, receipt);
            return new Result(Outcome.REFUSED, null, -2);
        } catch (IOException | OwnedContentLedger.Refused | OwnedContentStore.Failed failed) {
            discardQuarantine(store, receipt);
            return new Result(cancelled.getAsBoolean() ? Outcome.CANCELLED : Outcome.FAILED, null, -1);
        }
    }

    private static void discardQuarantine(OwnedContentStore store, OwnedContentStore.InboundReceipt receipt) throws IOException {
        final var s = store.status();
        if (s.recoveryBlocked || s.ownerLost) return;
        for (final var live : store.allocations()) {
            if (live.id == receipt.allocationId()) {
                discardAllocation(store, live);
                return;
            }
        }
    }

    private static void discardAllocation(OwnedContentStore store, OwnedContentLedger.Allocation allocation) throws IOException {
        if (allocation == null) return;
        final var s = store.status();
        if (s.recoveryBlocked || s.ownerLost) return;
        if (!store.usage(allocation).tombstone) store.discard(allocation);
        store.cleanup(allocation);
    }

    private OwnedIncomingAdmission() { }
}
