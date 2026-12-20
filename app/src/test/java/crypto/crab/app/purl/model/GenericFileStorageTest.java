package crypto.crab.app.purl.model;

import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static org.junit.Assert.*;

public class GenericFileStorageTest {
    @Test public void uncertainPhysicalCloseAfterJournalFailureIsNeverRetried()throws Exception {
        for(boolean inbound:new boolean[]{false,true})try(final var disk=new OwnedInboundStorageTest.Disk(CONFIG_SERVICE)) {
            final var store=new OwnedContentStore(disk, ArchiveLimits.LEGACY);final Allocation file;final AutoCloseable writer;
            if(inbound) {
                final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);file=store.acceptInbound(r.worker,1024*1024);
                final var incoming=store.inboundWriter(r.worker);incoming.write(0,new byte[32768],0,32768);writer=incoming;
            }else {
                file=store.reserve(store.operation(),Kind.GENERIC_FILE,1024*1024);final var outgoing=store.writer(file);
                outgoing.write(new byte[32768],0,32768);writer=outgoing;
            }
            final long charged=store.status().pendingBytes;disk.failNextForce=true;disk.failPayloadClose=true;
            final var failure=assertThrows(OwnedContentStore.Failed.class,writer::close);
            assertTrue(failure.getSuppressed().length>0);assertEquals(1,disk.payloadCloseAttempts);assertEquals(1,disk.openHandles());
            assertThrows(java.io.IOException.class,writer::close);assertEquals(1,disk.payloadCloseAttempts);
            assertTrue(store.status().recoveryBlocked);assertFalse(store.usage(file).sealed);assertEquals(charged,store.status().pendingBytes);
        }
    }
    @Test public void failedMismatchRetirementCheckpointCannotSkipPhysicalCloseOrPublishReceipt()throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk(CONFIG_SERVICE)) {
            final var store=new OwnedContentStore(disk, ArchiveLimits.LEGACY);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);
            final var file=store.acceptInbound(r.worker,1024*1024);final var writer=store.inboundWriter(r.worker);
            final var data=new byte[32768];writer.write(0,data,0,data.length);final long charged=store.status().pendingBytes;
            disk.failNextForce=true;
            assertThrows(OwnedContentStore.Failed.class,()->writer.closeVerified(1024*1024,sha256().digest(data)));
            assertEquals(0,disk.openHandles());assertEquals(charged,store.status().pendingBytes);assertTrue(store.status().recoveryBlocked);
            assertFalse(store.usage(file).sealed);writer.close();assertEquals(0,disk.openHandles());
        }
    }
    @Test public void cancelledInboundBatchCheckpointFailureStillAttemptsPhysicalClose()throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk(CONFIG_SERVICE)) {
            final var store=new OwnedContentStore(disk, ArchiveLimits.LEGACY);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);
            final var file=store.acceptInbound(r.worker,1024*1024);final var writer=store.inboundWriter(r.worker);
            writer.write(0,new byte[32768],0,32768);final long charged=store.status().pendingBytes;
            disk.failJournalForceAt=disk.journalForces+2; // Retiring checkpoint succeeds; batch-completion checkpoint fails.
            assertThrows(OwnedContentStore.Failed.class,writer::close);
            assertEquals(1,disk.payloadCloseAttempts);assertEquals(0,disk.openHandles());
            assertTrue(store.status().recoveryBlocked);assertFalse(store.usage(file).sealed);assertEquals(charged,store.status().pendingBytes);
            writer.close();assertEquals(1,disk.payloadCloseAttempts);
        }
    }
    @Test public void failedCancelledInboundCheckpointStillClosesItsPartialPayload()throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk(CONFIG_SERVICE)) {
            final var store=new OwnedContentStore(disk, ArchiveLimits.LEGACY);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);
            final var file=store.acceptInbound(r.worker,1024*1024);final var writer=store.inboundWriter(r.worker);
            writer.write(0,new byte[32768],0,32768);final long charged=store.status().pendingBytes;disk.failNextForce=true;
            assertThrows(OwnedContentStore.Failed.class,writer::close);
            assertEquals(0,disk.openHandles());assertEquals(charged,store.status().pendingBytes);assertTrue(store.status().recoveryBlocked);
            assertFalse(store.usage(file).sealed);writer.close();assertEquals(0,disk.openHandles());
        }
    }
    @Test public void emptyFileAlsoNeedsVerifiedEofAndCloseBeforePublication()throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk(CONFIG_SERVICE)) {
            final var store=new OwnedContentStore(disk, ArchiveLimits.LEGACY);final var source=store.reserve(store.operation(),Kind.GENERIC_FILE,1);
            try(final var writer=store.writer(source)){writer.write(new byte[0],0,0);}
            try(final var reader=store.verifiedReader(source,store.operation(),new byte[OwnedContentStore.SOURCE_AUTH_CHUNK],new byte[OwnedContentStore.SOURCE_AUTH_CHUNK],new byte[OwnedContentStore.SOURCE_HASH_BYTES])) {
                assertFalse(reader.ready());assertThrows(java.io.IOException.class,()->reader.readFullyInto(0,new byte[1],0,1));
                reader.verifyStep(0);assertTrue(reader.ready());assertEquals(0,reader.readFullyInto(0,new byte[1],0,1));
                assertArrayEquals(sha256().digest(new byte[0]),reader.finish().sha256());assertFalse(reader.ready());
            }
            assertEquals(0,disk.openHandles());assertEquals(0,store.status().scopes);
        }
    }
    @Test public void largeFileBatchesKeepOriginalDurableIntentAndFullCrashCharge() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk(CONFIG_SERVICE)) {
            final var store=new OwnedContentStore(disk, ArchiveLimits.LEGACY);final long maximum=2*1024*1024+17;
            final var source=store.reserve(store.operation(),Kind.GENERIC_FILE,maximum);
            final var writer=store.writer(source);assertEquals(maximum,disk.payloadMaximum);final long sequence=disk.current().sequence;
            final var bytes=new byte[16384];java.util.Arrays.fill(bytes,(byte)42);
            writer.write(bytes,0,bytes.length);
            final var pending=disk.current().state.entries.stream().filter(e->e.id==source.id).findFirst().orElseThrow();
            assertEquals(0,pending.actual);assertEquals(1024*1024,pending.pendingMaximum);assertEquals(maximum,pending.charged);
            final var recovered=OwnedContentLedger.restoreBlocked(disk.current().state,CONFIG_SERVICE);
            assertEquals(store.status().pendingBytes,recovered.status().pendingBytes);assertTrue(recovered.status().recoveryBlocked);
            disk.shortWrite=4097; // Neither physical writes nor caller chunks need to divide the durable batch.
            for(long offset=bytes.length;offset<maximum;) {final int n=(int)Math.min(bytes.length,maximum-offset);writer.write(bytes,0,n);offset+=n;}
            writer.close();
            final var completed=disk.current().state.entries.stream().filter(e->e.id==source.id).findFirst().orElseThrow();
            assertEquals(maximum,completed.actual);assertEquals(maximum,completed.charged);assertEquals(0,completed.pendingMaximum);
            assertTrue("Journal checkpoints scale with bounded batches, not caller/short-write count",disk.current().sequence-sequence<20);
            try(final var reader=store.reader(source,store.operation())) {long offset=0;while(offset<maximum){final int n=reader.readInto(offset,bytes,0,(int)Math.min(bytes.length,maximum-offset));assertTrue(n>0);for(int i=0;i<n;i++)assertEquals(42,bytes[i]);offset+=n;}reader.finish();}
        }
    }
    @Test public void failedBatchedWriteRetainsFullReservationAndCannotSeal() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk(CONFIG_SERVICE)) {
            final var store=new OwnedContentStore(disk, ArchiveLimits.LEGACY);final var source=store.reserve(store.operation(),Kind.GENERIC_FILE,2*1024*1024);
            final var writer=store.writer(source);writer.write(new byte[32768],0,32768);
            disk.onPayloadWrite=()->{throw new IllegalStateException("synthetic uncertain write");};
            assertThrows(IllegalStateException.class,()->writer.write(new byte[32768],0,32768));disk.onPayloadWrite=null;writer.close();
            assertEquals(2*1024*1024,store.usage(source).chargedBytes);assertFalse(store.usage(source).actualKnown);assertTrue(store.usage(source).tombstone);assertFalse(store.usage(source).sealed);
        }
    }

    @Test public void inboundWriteFailureAtomicallyCancelsWorkerAndRetiresOriginalActors() throws Exception {
        for(int version:new int[]{INBOUND_SERVICE,CONFIG_SERVICE})try(final var disk=new OwnedInboundStorageTest.Disk(version)) {
            final var store=new OwnedContentStore(disk, version==CONFIG_SERVICE ? ArchiveLimits.LEGACY : ArchiveLimits.current());final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);
            final var output=store.acceptInbound(r.worker,65536);final var writer=store.inboundWriter(r.worker);
            disk.onPayloadWrite=()->{throw new IllegalStateException("synthetic uncertain write");};
            assertThrows(IllegalStateException.class,()->writer.write(0,new byte[32768],0,32768));disk.onPayloadWrite=null;
            assertFalse(store.status().recoveryBlocked);final var generation=disk.current();
            assertEquals(WorkerPhase.RETIRING,generation.state.worker.phase);assertTrue(generation.state.worker.cancelled);
            final var entry=generation.state.entries.stream().filter(e->e.id==output.id).findFirst().orElseThrow();
            assertEquals(16|8,entry.flags&(16|8));assertEquals(65536,entry.charged);
            assertThrows(Refused.class,()->store.reserveInbound(store.operation()));
            final long charged=store.status().pendingBytes;writer.close();writer.retireArena();assertTrue(writer.actorRetired());
            assertEquals(0,disk.openHandles());assertEquals(charged,store.status().pendingBytes);
            store.retireWorker(r.worker);assertEquals(0,store.status().externalWorkers);assertFalse(store.status().recoveryBlocked);
        }
    }
    @Test public void configurableProfileAdmitsLargeFilesWithoutRelaxingOrdinaryWorkspace() throws Exception {
        // Admission/checkpoint arithmetic only: no claim of a physical multi-GiB transfer.
        for(long fileBytes:new long[]{128L*1024*1024,crypto.crab.app.purl.live.LiveFilePolicy.configuredBytes(2047),crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES})
        try(final var disk=new OwnedInboundStorageTest.Disk(CONFIG_SERVICE)) {
            final var store=new OwnedContentStore(disk, ArchiveLimits.LEGACY);
            final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.reserveInboundStorageProfile(r.worker);
            store.acceptInboundStorage(r.worker,fileBytes);
            final var writer=store.inboundWriter(r.worker);assertEquals(fileBytes,disk.payloadMaximum);
            assertTrue(store.status().pendingBytes>PENDING_LIMIT);assertTrue(store.status().pendingBytes<GENERAL_PENDING_LIMIT);
            final var generation=decode(disk.bytes());assertEquals(CONFIG_SERVICE,generation.version);assertArrayEquals(disk.bytes(),encode(generation));
            final var restored=OwnedContentLedger.restoreBlocked(generation.state,CONFIG_SERVICE);
            assertEquals(store.status().pendingBytes,restored.status().pendingBytes);assertTrue(restored.status().recoveryBlocked);
            assertThrows(java.io.IOException.class,()->encode(new Generation(GENERIC_SERVICE,generation.owner,generation.process,generation.kernel,generation.sequence,generation.state)));
            assertThrows(Refused.class,()->store.reserve(store.operation(),Kind.RAW_PAGE,ITEM_LIMIT+1));
            assertThrows(Refused.class,()->store.reserve(store.operation(),Kind.PIXEL_WORKSPACE,PENDING_LIMIT));
        }
    }
    @Test public void senderCeilingIncludesBothCopiesAndWorkingAllowance() {
        final var ledger=new OwnedContentLedger();ledger.configureProfile(CONFIG_SERVICE);
        final long length=crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES;
        final var source=ledger.reserve(ledger.operation(ledger.epoch()),Kind.GENERIC_FILE,length);
        try(final var actor=ledger.writer(source)) {
            ledger.fileOpened(source,123,456);
            try(final var write=ledger.beginWrite(actor,length)){write.completed(length);}
        }
        // Synthetic returned-byte receipt for budget arithmetic, not physical I/O proof.
        ledger.sealStored(source,sha256().digest(new byte[0]));
        ledger.reserveTransfer(ledger.operation(ledger.epoch()),source,java.util.UUID.randomUUID());
        assertEquals(3*length+workingBytes(CONFIG_SERVICE),ledger.status().pendingBytes);
        assertTrue(ledger.status().pendingBytes<GENERAL_PENDING_LIMIT);
    }
    @Test public void largerSourceAndWorkerKeepVersionTwelveAccountingAndExactLength() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk(CONFIG_SERVICE)) {
            final var store=new OwnedContentStore(disk, ArchiveLimits.LEGACY);final var source=store.reserve(store.operation(),Kind.GENERIC_FILE,128L*1024*1024);
            // Actual physical bytes are tiny here: this checks durable source/worker authority,
            // not a claimed 128 MiB runtime send.
            try(final var writer=store.writer(source)){writer.write(new byte[]{42},0,1);}
            store.reserveTransfer(store.operation(),source);final var generation=decode(disk.bytes());
            assertEquals(1,generation.state.worker.length);assertEquals(source.id,generation.state.worker.source);
            assertEquals(CONFIG_SERVICE,generation.version);assertArrayEquals(disk.bytes(),encode(generation));
        }
    }
    @Test public void genericMaximumFitsTheOriginalPendingBudgetWithFixedCosts() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk(GENERIC_SERVICE)) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.reserveInboundStorageProfile(r.worker);
            store.acceptInboundStorage(r.worker,FILE_LIMIT);
            long variable=FILE_LIMIT+(2*32768L+1024)*((FILE_LIMIT+32767)/32768);
            assertEquals(63_569_920,variable);
            assertEquals(UI_CAPACITY+INBOUND_CONTROL_BYTES+INBOUND_STORAGE_FIXED_BYTES+variable,store.status().pendingBytes);
            assertTrue(store.status().pendingBytes+128*1024<PENDING_LIMIT);
            assertArrayEquals(disk.bytes(),encode(decode(disk.bytes())));
            assertEquals(GENERIC_SERVICE,decode(disk.bytes()).version);
        }
    }
    @Test public void archiveBoundsStaySeparateAndPendingWorkCanRefuseAGenericFile() {
        final var ledger=new OwnedContentLedger();final var action=ledger.operation(ledger.epoch());
        assertThrows(Refused.class,()->ledger.reserve(action,Kind.RAW_PAGE,ITEM_LIMIT+1));
        assertThrows(Refused.class,()->ledger.reserve(action,Kind.SELECTED_POST,ITEM_LIMIT+1));
        assertThrows(Refused.class,()->ledger.reserve(action,Kind.GENERIC_FILE,FILE_LIMIT+1));
        ledger.reserve(action,Kind.SCANNER_SCRATCH,45L*1024*1024);
        assertThrows(Refused.class,()->ledger.reserve(action,Kind.GENERIC_FILE,FILE_LIMIT));
    }
    @Test public void genericReceiptKeepsMalformedSpecializedLookingBytesWithoutParserAuthority() throws Exception {
        final byte[] data="PURLPOSTmalformed".getBytes(StandardCharsets.UTF_8);
        for(boolean general:new boolean[]{false,true})try(final var disk=new OwnedInboundStorageTest.Disk(GENERIC_SERVICE)) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.acceptInbound(r.worker,data.length);
            final var writer=store.inboundWriter(r.worker);writer.write(0,data,0,data.length);
            final var receipt=writer.closeVerified(data.length,sha256().digest(data));writer.retireArena();store.completeWorker(r.worker);
            if(!general)assertThrows(ReceivedContentClassifier.Refused.class,()->store.admitIncoming(receipt,false));
            else {
                final var a=store.admitIncoming(receipt,true);assertEquals(receipt.allocationId(),a.id);
                try(final var reader=store.reader(a,store.operation())) {
                    final var exact=new byte[data.length];assertEquals(data.length,reader.readFullyInto(0,exact,0,exact.length));reader.finish();assertArrayEquals(data,exact);
                }
                assertThrows(Refused.class,()->store.accountRetainedGroup(a));
            }
        }
    }
    @Test public void appendedGenericKindAndWorkerSurviveCheckpointWithoutReinterpretingOldIds() throws Exception {
        assertEquals(16,Kind.INBOUND_QUARANTINE.ordinal());assertEquals(17,Kind.GENERIC_FILE.ordinal());
        try(final var disk=new OwnedInboundStorageTest.Disk(GENERIC_SERVICE)) {
            final var store=new OwnedContentStore(disk);final var a=store.reserve(store.operation(),Kind.GENERIC_FILE,1);
            try(final var writer=store.writer(a)){writer.write(new byte[]{42},0,1);}
            final var r=store.reserveTransfer(store.operation(),a);
            final var current=decode(disk.bytes());assertEquals(a.id,current.state.worker.source);
            final var restored=OwnedContentLedger.restoreBlocked(current.state);
            assertEquals(store.status().pendingBytes,restored.status().pendingBytes);assertTrue(restored.status().recoveryBlocked);
            final var old=new Generation(LIVE_SERVICE,current.owner,current.process,current.kernel,current.sequence,current.state);
            assertThrows(java.io.IOException.class,()->encode(old)); // New kind cannot masquerade as v10.
        }
    }
}
