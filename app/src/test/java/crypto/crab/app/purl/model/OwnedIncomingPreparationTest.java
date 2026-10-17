package crypto.crab.app.purl.model;

import org.junit.Test;
import java.util.UUID;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static org.junit.Assert.*;

/** Synthetic owned-file authentication only; actual workspace/Source refusal remains a device gate. */
public class OwnedIncomingPreparationTest {
    private static final UUID BOOT=UUID.fromString("01234567-89ab-4cde-8123-456789abcdef");

    @Test public void registeredOriginalControlMetadataPreparesWithoutCompletionOrPayloadAuthority() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var action=store.operation();final var r=store.reserveInbound(action);
            assertThrows(Refused.class,()->store.incomingControlWorker(r.worker));
            store.registerWorker(r.worker);final var before=disk.bytes();final long charged=store.status().pendingBytes;
            final var actual=store.incomingControlWorker(r.worker);final var durable=disk.current().state.worker;
            assertEquals(WorkerKind.INBOUND,actual.kind);assertEquals(WorkerPhase.REGISTERED,actual.phase);
            assertEquals(InboundStage.CONTROL,actual.inboundStage);assertFalse(actual.cancelled);
            assertEquals(durable.id,actual.id);assertEquals(durable.job,actual.job);assertEquals(durable.incarnation,actual.incarnation);
            assertEquals(durable.boot,actual.boot);assertEquals(durable.pid,actual.pid);assertEquals(durable.startTicks,actual.startTicks);
            assertEquals(action.id,actual.operation);assertEquals(action.generation,actual.generation);assertEquals(r.control.id,actual.copy);
            assertEquals(0,actual.source);assertEquals(0,actual.output);assertEquals(0,actual.length);
            assertThrows(Refused.class,()->store.handoffWorker(r.worker));
            assertThrows(Refused.class,()->store.completeWorker(r.worker));
            assertThrows(Refused.class,()->store.inboundWriter(r.worker));
            assertArrayEquals(before,disk.bytes());assertEquals(charged,store.status().pendingBytes);
            assertEquals(0,store.status().scopes);assertEquals(1,store.status().externalWorkers);assertEquals(0,disk.payloadCreates);
            assertSame(actual,store.incomingControlWorker(r.worker));
        }
    }

    @Test public void foreignNullAcceptedAndStagedWorkersCannotReturnControlMetadata() throws Exception {
        try(final var first=new OwnedInboundStorageTest.Disk();final var second=new OwnedInboundStorageTest.Disk()) {
            final var one=new OwnedContentStore(first);final var two=new OwnedContentStore(second);
            final var r=one.reserveInbound(one.operation());final var foreign=two.reserveInbound(two.operation());
            one.registerWorker(r.worker);two.registerWorker(foreign.worker);final var before=first.bytes();
            assertThrows(Refused.class,()->one.incomingControlWorker(foreign.worker));
            assertThrows(Refused.class,()->one.incomingControlWorker(null));assertArrayEquals(before,first.bytes());
            one.acceptInbound(r.worker,0);assertThrows(Refused.class,()->one.incomingControlWorker(r.worker));
            final var writer=one.inboundWriter(r.worker);writer.closeVerified(0,sha256().digest(new byte[0]));
            assertEquals(InboundStage.STAGED,first.current().state.worker.inboundStage);
            assertThrows(Refused.class,()->one.incomingControlWorker(r.worker));
            assertThrows(Refused.class,()->one.completeWorker(r.worker));
            writer.retireArena();one.completeWorker(r.worker);assertEquals(0,one.status().externalWorkers);
            assertThrows(Refused.class,()->one.incomingControlWorker(r.worker));
        }
    }

    @Test public void cancellationOwnerLossAndUncertainJournalNeverReturnPreparationAuthority() throws Exception {
        for(int refusal=0;refusal<3;refusal++)try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var action=store.operation();final var r=store.reserveInbound(action);
            store.registerWorker(r.worker);final long charged=store.status().pendingBytes;
            if(refusal==0)store.cancel(action);
            else if(refusal==1)store.ownerLost();
            else {disk.failNextForce=true;assertThrows(OwnedContentStore.Failed.class,()->store.reserve(store.operation(),Kind.SCANNER_SCRATCH,1));}
            final var before=disk.bytes();assertThrows(Refused.class,()->store.incomingControlWorker(r.worker));
            assertArrayEquals(before,disk.bytes());assertEquals(charged+(refusal==2?1:0),store.status().pendingBytes);
            assertEquals(1,store.status().externalWorkers);assertEquals(0,store.status().scopes);assertEquals(0,disk.payloadCreates);
        }
    }

    @Test public void successorGenerationFencesOriginalIncomingMetadataWithoutRefund() {
        final var ledger=new OwnedContentLedger();ledger.infrastructure(INBOUND_CAPACITY);
        final var action=ledger.operation(ledger.epoch());final var r=ledger.reserveInbound(action,BOOT);
        ledger.registerWorker(r.worker,UUID.randomUUID(),300,400);ledger.registeredInboundControl(r.worker);
        final long charged=ledger.status().pendingBytes;final var successor=ledger.nextGeneration(action);
        assertEquals(action.generation+1,successor.generation);
        assertThrows(Refused.class,()->ledger.registeredInboundControl(r.worker));assertEquals(charged,ledger.status().pendingBytes);
        assertEquals(1,ledger.status().externalWorkers);assertEquals(0,ledger.status().scopes);
    }

    @Test public void registeredOutgoingWorkerCannotBecomeIncomingControl() {
        final var ledger=new OwnedContentLedger();ledger.infrastructure(INBOUND_CAPACITY);
        final var source=ledger.reserve(ledger.operation(ledger.epoch()),Kind.RAW_PAGE,1);
        try(final var writer=ledger.writer(source)) {ledger.fileOpened(source,3,4);}
        ledger.sealStored(source,sha256().digest(new byte[0]));
        final var transfer=ledger.reserveTransfer(ledger.operation(ledger.epoch()),source,BOOT);
        ledger.registerWorker(transfer.worker,UUID.randomUUID(),300,400);
        assertEquals(WorkerKind.TRANSFER,ledger.completingWorker(transfer.worker).kind);
        final long charged=ledger.status().pendingBytes;
        assertThrows(Refused.class,()->ledger.registeredInboundControl(transfer.worker));
        assertEquals(charged,ledger.status().pendingBytes);assertEquals(1,ledger.status().externalWorkers);
    }
}
