package crypto.crab.app.purl.model;

import org.junit.Test;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static org.junit.Assert.*;

/** Actual private-file handoff; worker authentication/death is synthetic here, never Android proof. */
public final class OwnedLiveHandoffTest {
    private static final class Disk implements OwnedContentStore.Files,AutoCloseable {
        final OwnedInboundStorageTest.Disk raw=new OwnedInboundStorageTest.Disk(LIVE_SERVICE);
        boolean retirement;
        Disk() throws IOException { }
        public int ownershipVersion(){return LIVE_SERVICE;}
        public ProcessIdentity processIdentity(){return raw.processIdentity();}
        public boolean initialize(){return raw.initialize();}
        public byte[] readCurrent()throws IOException{return raw.readCurrent();}
        public void checkInventory(HashSet<Long> ids){raw.checkInventory(ids);}
        public OwnedContentStore.Handle createNext()throws IOException{return raw.createNext();}
        public void replaceCurrent()throws IOException{raw.replaceCurrent();}
        public void forceDirectory()throws IOException{raw.forceDirectory();}
        public OwnedContentStore.Handle createPayload(long id)throws IOException{return raw.createPayload(id);}
        public OwnedContentStore.ReadHandle openPayload(long id)throws IOException{return raw.openPayload(id);}
        public OwnedContentStore.WorkerIdentity authenticateWorker(Worker worker)throws IOException{return raw.authenticateWorker(worker);}
        public void proveWorkerRetirement(Worker worker,ProcessIdentity current)throws IOException{if(!retirement)throw new IOException("Unproved original retirement");}
        public void removePayload(long id,long[] identity,long maximum)throws IOException {
            final var p=raw.payload(id);
            if(!java.nio.file.Files.exists(p)){if(identity!=null)throw new IOException("Missing known payload");return;}
            final long device=((Number)java.nio.file.Files.getAttribute(p,"unix:dev")).longValue();
            final long inode=((Number)java.nio.file.Files.getAttribute(p,"unix:ino")).longValue();
            if(device!=identity[0] || inode!=identity[1] || java.nio.file.Files.size(p)>maximum)throw new IOException("Changed owned identity");
            java.nio.file.Files.delete(p);
        }
        public void close()throws IOException{raw.close();}
    }
    private record Incoming(OwnedContentStore store,InboundReservation reservation,OwnedContentStore.InboundReceipt receipt) { }
    private Incoming received(Disk disk,byte[] bytes)throws Exception {
        final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.reserveInboundStorageProfile(r.worker);
        store.acceptInboundStorage(r.worker,bytes.length);final var w=store.inboundWriter(r.worker);
        for(int at=0;at<bytes.length;at+=32768)w.write(at,bytes,at,Math.min(32768,bytes.length-at));
        final var receipt=w.closeVerified(bytes.length,sha256().digest(bytes));w.retireArena();return new Incoming(store,r,receipt);
    }
    private void retire(Disk disk,Incoming in)throws Exception {
        disk.retirement=true;in.store.completeWorker(in.reservation.worker);
        in.store.discard(in.reservation.control);in.store.cleanup(in.reservation.control);
    }
    @Test public void unrelatedUiMemoryDoesNotBecomeAnInboundActorOrHideAnOriginalWriter()throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var uiAction=store.operation();
            final var ui=store.reserve(uiAction,Kind.PIXEL_WORKSPACE,65536);final var holder=store.memoryActor(ui,uiAction);
            final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.reserveInboundStorageProfile(r.worker);
            assertEquals(1,store.status().scopes);assertTrue(store.inboundActorsRetired(r.worker));
            store.acceptInboundStorage(r.worker,0);final var writer=store.inboundWriter(r.worker);
            assertFalse(store.inboundActorsRetired(r.worker));final var receipt=writer.closeVerified(0,sha256().digest(new byte[0]));
            assertFalse(store.inboundActorsRetired(r.worker));writer.retireArena();assertTrue(store.inboundActorsRetired(r.worker));
            assertEquals(1,store.status().scopes);disk.retirement=true;store.completeWorker(r.worker);receipt.checkCurrent();
            holder.checkCurrent();assertEquals(65536,store.usage(ui).chargedBytes);holder.close();store.discard(ui);store.cleanup(ui);
        }
    }
    @Test public void physicalReceiptDoesNotBypassUnretiredOriginalWorker()throws Exception {
        try(final var disk=new Disk()) {
            final var in=received(disk,new byte[]{7});final var before=disk.raw.bytes();
            assertThrows(IOException.class,()->in.store.admitIncoming(in.receipt));assertArrayEquals(before,disk.raw.bytes());
            assertThrows(IOException.class,()->in.store.completeWorker(in.reservation.worker));
            assertEquals(1,in.store.status().externalWorkers);
        }
    }
    @Test public void selectedPostGetsExactTypedCopyAndOnlyExistingReviewCanKeepIt()throws Exception {
        try(final var disk=new Disk()) {
            final var bytes=SelectedPostCodec.create("","","",List.of(SelectedPostCodec.text("all final text"))).getWireBytes();
            final var in=received(disk,bytes);retire(disk,in);final var a=in.store.admitIncoming(in.receipt);
            final var id=in.store.storedIdentity(a,in.store.operation());assertEquals(Kind.SELECTED_POST,id.kind);assertEquals(bytes.length,id.length);assertArrayEquals(sha256().digest(bytes),id.digest());
            assertFalse(in.store.usage(a).kept);final var library=new OwnedLibrary(in.store);assertEquals(0,library.list().length);
            library.keep(library.review(a,1));assertEquals(1,library.list().length);assertEquals(0,disk.raw.openHandles());
        }
    }
    @Test public void malformedIdentifiedPostCannotBecomeOpaqueOrPublished()throws Exception {
        try(final var disk=new Disk()) {
            final var in=received(disk,"PURLPOSTbroken".getBytes(java.nio.charset.StandardCharsets.US_ASCII));retire(disk,in);
            assertThrows(ReceivedContentClassifier.Refused.class,()->in.store.admitIncoming(in.receipt));
            assertEquals(0,new OwnedLibrary(in.store).list().length);assertEquals(0,disk.raw.openHandles());in.receipt.checkCurrent();
        }
    }
    @Test public void emptyAndMaximumOpaqueRetainExactOriginalBytesWithoutPreviewOrKeep()throws Exception {
        for(int size:new int[]{0,1,32769,16*1024*1024})try(final var disk=new Disk()) {
            final var bytes=new byte[size];java.util.Arrays.fill(bytes,(byte)0x51);final var in=received(disk,bytes);retire(disk,in);
            final long before=in.store.status().pendingBytes;final var a=in.store.admitIncoming(in.receipt);
            assertEquals(in.receipt.allocationId(),a.id);assertEquals(Kind.INBOUND_QUARANTINE,in.store.storedIdentity(a,in.store.operation()).kind);
            assertEquals(before,in.store.status().pendingBytes);assertThrows(IOException.class,()->new OwnedLibrary(in.store).review(a,1));
            assertEquals(0,disk.raw.openHandles());
        }
    }
    @Test public void actualRawBoundsAreAppliedBeforeTypedLibraryReview()throws Exception {
        try(final var disk=new Disk()) {
            final var bytes="<!doctype html><html><body>saved bytes</body></html>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            final var in=received(disk,bytes);retire(disk,in);final var a=in.store.admitIncoming(in.receipt);
            assertEquals(Kind.RAW_PAGE,in.store.storedIdentity(a,in.store.operation()).kind);assertEquals(0,new OwnedLibrary(in.store).list().length);
            assertNotNull(new OwnedLibrary(in.store).review(a,1));
        }
    }
    @Test public void cancelledReceiptCannotMintTypedContent()throws Exception {
        try(final var disk=new Disk()) {
            final var in=received(disk,new byte[]{7});retire(disk,in);in.store.discard(in.store.find(in.receipt.allocationId()));
            final var before=disk.raw.bytes();assertThrows(Refused.class,()->in.store.admitIncoming(in.receipt));assertArrayEquals(before,disk.raw.bytes());
        }
    }
}
