package crypto.crab.app.purl.model;

import org.junit.Test;
import java.io.IOException;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static org.junit.Assert.*;

/** Existing real private-file core family with synthetic registration, not Android/JNI/transport proof. */
public final class OwnedInboundStorageProfileTest {
    private static long extra(long length) {final long n=(length+32767)/32768;return 2*n*32768+1024*n;}
    private static long charged(long length) {return INBOUND_CAPACITY+INBOUND_CONTROL_BYTES+INBOUND_STORAGE_FIXED_BYTES+length+extra(length);}
    @Test public void allChunkBoundariesReserveExactStorageAndRepresentationProfileBeforePayload() throws Exception {
        for(long length:new long[]{0,1,32767,32768,32769,ITEM_LIMIT})try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);
            store.reserveInboundStorageProfile(r.worker);assertEquals(charged(0),store.status().pendingBytes);
            assertEquals(0,disk.payloadCreates);assertEquals(0,store.status().scopes);
            final var output=store.acceptInboundStorage(r.worker,length);assertEquals(length,store.usage(output).chargedBytes);
            assertEquals(charged(length),store.status().pendingBytes);assertEquals(0,disk.payloadCreates);assertEquals(0,store.status().scopes);
            assertEquals(InboundStage.ACCEPTED,store.currentInboundWorker(r.worker).inboundStage);
            assertArrayEquals(disk.bytes(),encode(decode(disk.bytes())));
        }
        assertEquals(53_166_792,charged(ITEM_LIMIT));assertTrue(charged(ITEM_LIMIT)<PENDING_LIMIT);
    }
    @Test public void quotaRefusesWholeAtomicAcceptanceWithoutJournalOrPayloadMutation() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.reserveInboundStorageProfile(r.worker);
            final long request=32769+extra(32769);store.reserve(store.operation(),Kind.SCANNER_SCRATCH,PENDING_LIMIT-store.status().pendingBytes-request+1);
            final var before=disk.bytes();final long pending=store.status().pendingBytes;
            assertThrows(Refused.class,()->store.acceptInboundStorage(r.worker,32769));assertArrayEquals(before,disk.bytes());assertEquals(pending,store.status().pendingBytes);
            assertEquals(InboundStage.CONTROL,store.currentInboundWorker(r.worker).inboundStage);assertEquals(0,disk.payloadCreates);
        }
    }
    @Test public void uncertainProfileAndAcceptanceCheckpointsRetainFullOriginalCharge() throws Exception {
        for(boolean accepting:new boolean[]{false,true})try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);
            if(accepting)store.reserveInboundStorageProfile(r.worker);disk.failNextForce=true;
            if(accepting)assertThrows(OwnedContentStore.Failed.class,()->store.acceptInboundStorage(r.worker,32769));
            else assertThrows(OwnedContentStore.Failed.class,()->store.reserveInboundStorageProfile(r.worker));
            assertEquals(charged(accepting?32769:0),store.status().pendingBytes);assertTrue(store.status().ownerLost);assertTrue(store.status().recoveryBlocked);
            assertEquals(1,store.status().externalWorkers);assertEquals(0,disk.payloadCreates);
            assertThrows(Refused.class,()->store.currentInboundWorker(r.worker));
        }
    }
    @Test public void onlyOriginalCurrentControlCanAcquireOrConsumeProfileOnce() throws Exception {
        try(final var first=new OwnedInboundStorageTest.Disk();final var second=new OwnedInboundStorageTest.Disk()) {
            final var one=new OwnedContentStore(first);final var two=new OwnedContentStore(second);final var action=one.operation();
            final var r=one.reserveInbound(action);final var foreign=two.reserveInbound(two.operation());one.registerWorker(r.worker);two.registerWorker(foreign.worker);
            final var before=first.bytes();assertThrows(Refused.class,()->one.reserveInboundStorageProfile(foreign.worker));
            assertThrows(Refused.class,()->one.currentInboundWorker(foreign.worker));assertThrows(Refused.class,()->one.acceptInboundStorage(r.worker,1));assertArrayEquals(before,first.bytes());
            one.reserveInboundStorageProfile(r.worker);final var profile=first.bytes();assertThrows(Refused.class,()->one.reserveInboundStorageProfile(r.worker));assertArrayEquals(profile,first.bytes());
            assertThrows(Refused.class,()->one.acceptInboundStorage(r.worker,-1));assertThrows(Refused.class,()->one.acceptInboundStorage(r.worker,ITEM_LIMIT+1));assertArrayEquals(profile,first.bytes());
            one.acceptInboundStorage(r.worker,1);assertThrows(Refused.class,()->one.acceptInboundStorage(r.worker,1));one.cancel(action);
            assertThrows(Refused.class,()->one.currentInboundWorker(r.worker));assertEquals(charged(1),one.status().pendingBytes);
        }
    }
    @Test public void actualEmptyAndNonemptySealsKeepJournalIssuedMetadataAndCancellationRetainsCharge() throws Exception {
        for(int length:new int[]{0,32769})try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var action=store.operation();final var r=store.reserveInbound(action);store.registerWorker(r.worker);store.reserveInboundStorageProfile(r.worker);
            final var original=store.currentInboundWorker(r.worker);store.acceptInboundStorage(r.worker,length);final var accepted=store.currentInboundWorker(r.worker);
            assertEquals(original.job,accepted.job);assertEquals(original.incarnation,accepted.incarnation);assertEquals(original.id,accepted.id);
            assertEquals(original.operation,accepted.operation);assertEquals(original.generation,accepted.generation);assertEquals(length,accepted.length);assertEquals(0,accepted.source);
            final var writer=store.inboundWriter(r.worker);assertFalse(store.inboundActorsRetired(r.worker));final var hash=sha256();final var bytes=new byte[32768];
            for(int offset=0;offset<length;){final int count=Math.min(bytes.length,length-offset);for(int i=0;i<count;i++)bytes[i]=(byte)((offset+i)*31+7);
                writer.write(offset,bytes,0,count);hash.update(bytes,0,count);offset+=count;}
            final var digest=hash.digest();final var receipt=writer.closeVerified(length,digest);writer.retireArena();receipt.checkCurrent();
            final var staged=store.currentInboundWorker(r.worker);assertEquals(InboundStage.STAGED,staged.inboundStage);assertArrayEquals(digest,staged.digest());
            assertEquals(original.job,staged.job);assertEquals(original.incarnation,staged.incarnation);assertTrue(store.inboundActorsRetired(r.worker));assertEquals(0,disk.openHandles());
            assertEquals(store.incomingOwnerEpoch(),receipt.ownerEpoch());assertEquals(length,receipt.length());assertArrayEquals(digest,receipt.sha256());
            store.cancel(action);assertThrows(Refused.class,receipt::checkCurrent);assertThrows(Refused.class,()->store.currentInboundWorker(r.worker));
            assertEquals(charged(length),store.status().pendingBytes);assertEquals(1,store.status().externalWorkers);assertEquals(0,store.status().scopes);
        }
    }
    @Test public void missingReturnedWriterAndFailedPhysicalCloseCannotInventActorRetirement() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.reserveInboundStorageProfile(r.worker);store.acceptInboundStorage(r.worker,0);
            disk.failNextForce=true;assertThrows(OwnedContentStore.Failed.class,()->store.inboundWriter(r.worker));
            assertNull(store.originalInboundActor(r.worker));assertTrue(store.status().scopes>0);assertFalse(store.inboundActorsRetired(r.worker));assertEquals(charged(0),store.status().pendingBytes);
        }
        try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.reserveInboundStorageProfile(r.worker);store.acceptInboundStorage(r.worker,1);
            final var writer=store.inboundWriter(r.worker);writer.write(0,new byte[]{7},0,1);disk.failPayloadClose=true;
            assertThrows(IOException.class,()->writer.closeVerified(1,sha256().digest(new byte[]{7})));assertSame(writer,store.originalInboundActor(r.worker));
            assertFalse(store.inboundActorsRetired(r.worker));assertThrows(IOException.class,writer::retireArena);assertEquals(charged(1),store.status().pendingBytes);
            assertEquals(1,store.status().externalWorkers);assertEquals(2,store.status().scopes);assertEquals(1,disk.openHandles());
        }
    }
}
