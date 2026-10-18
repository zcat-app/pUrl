package crypto.crab.app.purl.model;

import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.CRC32;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static org.junit.Assert.*;

/** Real v4 Store/journal/Reader/Writer transitions with modeled endpoint/retirement facts.
 * Generated PNG envelope is byte-ordering data, never an actual decoder/sanitization proof. */
public class OwnedRasterDerivationTest {
    @Test public void exactImmutableCopyAndFullOutputAdmitNearTheUnchangedPendingCap() throws Exception {
        final var f=new Fixture();
        final long room=OwnedRasterDerivation.IMAGE_LIMIT+f.input.length;
        f.store.reserve(f.store.operation(),Kind.METADATA,PENDING_LIMIT-f.store.status().pendingBytes-room);
        final var result=f.coordinator.run();
        assertEquals(3,f.worker.chunks);assertArrayEquals(f.input,f.worker.received.toByteArray());
        assertArrayEquals(f.worker.png,f.disk.nodes.get(result.derivative.id).bytes);
        assertEquals(0,f.store.status().externalWorkers);assertEquals(1,f.disk.copyAbsenceChecks);
        assertTrue(f.store.status().pendingBytes<=PENDING_LIMIT);
    }
    @Test public void fullCopiedInputClosesBeforeGrantAndProvenRetirementPrecedesOutputWriter() throws Exception {
        final var f=new Fixture(); final long before=f.store.status().pendingBytes;
        final var result=f.coordinator.run();
        assertEquals(3,f.worker.chunks); assertArrayEquals(f.input,f.worker.received.toByteArray());
        assertEquals(f.op.id,result.bytes.actionId()); assertEquals(f.op.generation,result.bytes.actionGeneration());
        assertArrayEquals(sha256().digest(f.worker.png),result.bytes.sha256());
        assertArrayEquals(f.worker.png,f.disk.nodes.get(result.derivative.id).bytes);
        assertEquals(0,f.store.status().externalWorkers);assertEquals(0,f.store.status().scopes);
        assertEquals(before+f.worker.png.length,f.store.status().pendingBytes);
        assertNull(f.disk.state().state.worker);assertEquals(2,f.disk.creates);
        assertFalse(f.disk.state().state.entries.stream().anyMatch(e->e.kind==Kind.DECODED_PART.ordinal()));
        result.source.checkCurrent();result.bytes.checkCurrent();
        assertEquals(1,f.disk.copyAbsenceChecks);f.store.cleanupHidden();
        result.source.checkCurrent();result.bytes.checkCurrent();
        assertThrows(IOException.class,f.coordinator::run);
    }
    @Test public void productionSourceFactoryUsesOriginalGenerationInsteadOfForeignAction() throws Exception {
        final var f=new Fixture();
        final var wrong=new OwnedRasterDerivation(f.store,f.store.operation(),f.source,"image/png",1,1);
        assertEquals(Reason.BUSY,assertThrows(Refused.class,wrong::run).reason);
        assertEquals(0,f.worker.decodes);assertEquals(0,f.store.status().externalWorkers);
        wrong.retireFailedWorker();f.store.cleanupHidden();
        final var exact=OwnedRasterDerivation.forSource(f.store,f.source,"image/png",1,1);
        final var result=exact.run();assertNotNull(result);assertEquals(1,f.worker.decodes);
        assertEquals(0,f.store.status().externalWorkers);
    }
    @Test public void defaultAndroidLikeAuthenticationRefusesBeforeAnyInputOrDecode() throws Exception {
        final var f=new Fixture();f.disk.defaultAuthentication=true;
        assertThrows(IOException.class,f.coordinator::run);assertEquals(0,f.worker.chunks);assertEquals(0,f.worker.decodes);
        assertEquals(WorkerPhase.RETIRING,f.disk.state().state.worker.phase);assertEquals(1,f.disk.creates);
    }
    @Test public void partialDuplicateAndForeignAcknowledgmentsNeverGrantDecode() throws Exception {
        for(int wrong=1;wrong<=3;wrong++) {
            final var f=new Fixture();f.worker.badAck=wrong;
            if(wrong==3){final var foreign=new Fixture();foreign.coordinator.run();f.worker.foreign=foreign.worker.last;}
            assertThrows(IOException.class,f.coordinator::run);assertEquals(0,f.worker.decodes);
            assertEquals(1,f.disk.creates);assertEquals(0,f.store.status().scopes);
            assertEquals(1,f.store.status().externalWorkers);assertTrue(f.disk.state().state.worker.cancelled);
        }
    }
    @Test public void wrongFullInputHashNeverGrantsDecodeEvenAfterAllChunks() throws Exception {
        final var f=new Fixture();f.worker.badInputHash=true;
        assertThrows(IOException.class,f.coordinator::run);assertEquals(3,f.worker.chunks);assertEquals(0,f.worker.decodes);
        assertEquals(1,f.disk.creates);assertEquals(1,f.store.status().externalWorkers);
    }
    @Test public void actualReaderDigestMismatchClosesAndRefusesDecode() throws Exception {
        final var f=new Fixture();f.disk.corruptOnRead=true;f.worker.claimExpectedInput=true;
        assertThrows(IOException.class,f.coordinator::run);assertEquals(0,f.worker.decodes);
        assertEquals(0,f.disk.nodes.get(f.source.id).handles);assertTrue(f.store.status().recoveryBlocked);
        assertEquals(1,f.disk.creates);
    }
    @Test public void uncertainPhysicalCloseRetainsActorAndNeverGrantsDecode() throws Exception {
        final var f=new Fixture();f.disk.failReadClose=true;
        assertThrows(IOException.class,f.coordinator::run);assertEquals(0,f.worker.decodes);
        assertEquals(1,f.store.status().scopes);assertEquals(1,f.disk.nodes.get(f.source.id).handles);
        assertTrue(f.store.status().recoveryBlocked);assertEquals(1,f.disk.creates);
    }
    @Test public void heldInputAllowsCancellationAndNoLateGrantOrReplacement() throws Exception {
        final var f=new Fixture();f.worker.entered=new CountDownLatch(1);f.worker.release=new CountDownLatch(1);
        final var pool=Executors.newSingleThreadExecutor();
        try {
            final var run=pool.submit(()->{assertThrows(Exception.class,f.coordinator::run);});
            assertTrue(f.worker.entered.await(2,TimeUnit.SECONDS));final long held=f.store.status().pendingBytes;
            f.coordinator.cancel();assertEquals(held,f.store.status().pendingBytes);
            assertThrows(Refused.class,()->f.store.cleanup(f.source));
            f.worker.release.countDown();run.get(2,TimeUnit.SECONDS);
            assertEquals(0,f.worker.decodes);assertEquals(1,f.disk.creates);assertEquals(0,f.store.status().scopes);
            assertThrows(Refused.class,()->f.store.reader(f.source,f.op));
        } finally {f.worker.release.countDown();pool.shutdownNow();}
    }
    @Test public void cancelBetweenClosedReceiptAndDecodeResultCannotWrite() throws Exception {
        final var f=new Fixture();f.worker.cancelInDecode=true;
        assertThrows(Refused.class,f.coordinator::run);assertEquals(1,f.worker.decodes);
        assertEquals(1,f.disk.creates);assertEquals(1,f.store.status().externalWorkers);
    }
    @Test public void foreignResultAndBadOutputHashRefuseBeforeRetirementOrWrite() throws Exception {
        for(int wrong=1;wrong<=2;wrong++) {
            final var f=new Fixture();f.worker.badOutput=wrong;
            if(wrong==1){final var foreign=new Fixture();foreign.coordinator.run();f.worker.foreign=foreign.worker.last;}
            assertThrows(IOException.class,f.coordinator::run);assertEquals(1,f.disk.creates);
            assertEquals(0,f.disk.proofs);assertEquals(1,f.store.status().externalWorkers);
        }
    }
    @Test public void workerDeathWithoutHelperProofRetainsEveryPinAndNoOutputFile() throws Exception {
        final var f=new Fixture();f.disk.helpersRetired=false;
        assertThrows(IOException.class,f.coordinator::run);assertEquals(1,f.disk.proofs);assertEquals(1,f.disk.creates);
        assertEquals(1,f.store.status().externalWorkers);assertEquals(WorkerPhase.RETIRING,f.disk.state().state.worker.phase);
    }
    @Test public void cancellationDuringHeldProofPreventsSameOperationOutput() throws Exception {
        final var f=new Fixture();f.disk.proofEntered=new CountDownLatch(1);f.disk.proofRelease=new CountDownLatch(1);
        final var pool=Executors.newSingleThreadExecutor();
        try {
            final var run=pool.submit(()->assertThrows(Exception.class,f.coordinator::run));
            assertTrue(f.disk.proofEntered.await(2,TimeUnit.SECONDS));f.coordinator.cancel();
            f.disk.proofRelease.countDown();run.get(2,TimeUnit.SECONDS);assertEquals(1,f.disk.creates);
            assertEquals(1,f.store.status().externalWorkers);assertTrue(f.disk.state().state.worker.cancelled);
        } finally {f.disk.proofRelease.countDown();pool.shutdownNow();}
    }
    @Test public void failedCoordinatorRetainsTokenForProofGatedCleanupWithoutJobReplay() throws Exception {
        final var f=new Fixture();f.worker.badInputHash=true;f.disk.helpersRetired=false;
        assertThrows(IOException.class,f.coordinator::retireFailedWorker);
        assertThrows(IOException.class,f.coordinator::run);
        assertThrows(IOException.class,f.coordinator::retireFailedWorker);
        assertEquals(1,f.store.status().externalWorkers);final long charged=f.store.status().pendingBytes;
        f.disk.helpersRetired=true;f.coordinator.retireFailedWorker();
        assertEquals(0,f.store.status().externalWorkers);assertEquals(charged,f.store.status().pendingBytes);
        assertThrows(IOException.class,f.coordinator::retireFailedWorker);
        assertThrows(IOException.class,f.coordinator::run);assertEquals(1,f.disk.creates);
    }
    @Test public void alreadyCancelledOperationCannotReserveBindOrSend() throws Exception {
        final var f=new Fixture();f.coordinator.cancel();
        assertThrows(Refused.class,f.coordinator::run);assertEquals(0,f.worker.chunks);
        assertEquals(0,f.disk.authentications);assertNull(f.disk.state().state.worker);
    }
    @Test public void ownerLossAfterInputFencesPhysicalFinishAndDecodeGrant() throws Exception {
        final var f=new Fixture();f.worker.ownerLoss=true;
        assertThrows(Refused.class,f.coordinator::run);assertEquals(0,f.worker.decodes);
        assertTrue(f.store.status().ownerLost);assertEquals(1,f.disk.creates);
    }
    @Test public void authenticatedFactsWithoutRetainedEndpointCannotOpenReaderOrSendBytes() throws Exception {
        final var f=new Fixture();f.disk.defaultEndpoint=true;
        assertThrows(IOException.class,f.coordinator::run);assertEquals(1,f.disk.authentications);
        assertEquals(0,f.worker.chunks);assertEquals(0,f.store.status().scopes);assertEquals(1,f.disk.creates);
        assertEquals(1,f.store.status().externalWorkers);
    }
    @Test public void sequentialSuccessesKeepCurrentReceiptsWithoutAccumulatingCopyReservations() throws Exception {
        final var f=new Fixture();final long before=f.store.status().pendingBytes;
        final var receipts=new java.util.ArrayList<OwnedRasterDerivation.Result>();
        for(int run=0;run<3;run++) {
            final var worker=new ModelWorker(f);f.disk.endpoint=worker;
            final var coordinator=new OwnedRasterDerivation(f.store,f.op,f.source,"image/png",1,1);
            receipts.add(coordinator.run());
            assertEquals(before+(run+1L)*worker.png.length,f.store.status().pendingBytes);
            assertFalse(f.disk.state().state.entries.stream().anyMatch(e->e.kind==Kind.DECODED_PART.ordinal()));
            for(final var result:receipts){result.source.checkCurrent();result.bytes.checkCurrent();}
            assertEquals(0,f.store.status().externalWorkers);assertEquals(0,f.store.status().scopes);
        }
        assertEquals(3,f.disk.copyAbsenceChecks);assertEquals(4,f.disk.creates);
    }
    @Test public void copyCleanupFailureBarrierAndCheckpointNeverReturnResultOrUnchargeDurableCopy() throws Exception {
        for(int failure=1;failure<=3;failure++) {
            final var f=new Fixture();f.disk.failCopyRemove=failure==1;
            f.disk.failCopyDirectory=failure==2;f.disk.failCopyRelease=failure==3;
            assertThrows(Exception.class,f.coordinator::run);
            final var durable=f.disk.state();assertNull(durable.state.worker);
            final var copy=durable.state.entries.stream().filter(e->e.id==f.disk.copyId).findFirst().get();
            assertEquals(Kind.DECODED_PART.ordinal(),copy.kind);
            assertEquals(f.input.length,copy.charged);
            assertEquals(1,f.disk.creates);assertEquals(1,f.disk.proofs);
            assertTrue(f.store.status().recoveryBlocked);
            assertThrows(Refused.class,()->f.store.reader(f.source,f.op));
            assertThrows(IOException.class,f.coordinator::run);
            if(failure<3) assertEquals(2L*f.input.length+OwnedRasterDerivation.IMAGE_LIMIT+WORKER_CAPACITY,
                    f.store.status().pendingBytes);
            // Release-checkpoint failure blocks after volatile subtraction; durable charge above is decisive.
        }
    }
    @Test public void modeledRemovalProvesAbsentOnlyWithNullIdentityAndRefusesUnexpectedPresence() throws Exception {
        final var f=new Fixture();f.disk.removePayload(999,null,10);
        assertThrows(IOException.class,()->f.disk.removePayload(999,new long[]{1,2},10));
        assertThrows(IOException.class,()->f.disk.removePayload(f.source.id,null,f.input.length));
        assertTrue(f.disk.nodes.containsKey(f.source.id));
    }
    private static final class Fixture {
        final Disk disk=new Disk();final OwnedContentStore store;final Operation op;final Allocation source;
        final byte[] input=new byte[OwnedRasterDerivation.CHUNK_LIMIT*2+7];
        final ModelWorker worker;final OwnedRasterDerivation coordinator;
        Fixture()throws Exception {
            for(int i=0;i<input.length;i++)input[i]=(byte)(i*31);
            store=new OwnedContentStore(disk);op=store.operation();source=store.reserve(op,Kind.SOURCE_RASTER,input.length);
            try(final var out=store.writer(source)){out.write(input,0,input.length);}
            worker=new ModelWorker(this);disk.endpoint=worker;coordinator=new OwnedRasterDerivation(store,op,source,"image/png",1,1);
        }
    }
    private static final class ModelWorker implements OwnedRasterDerivation.Worker {
        final Fixture f;final byte[] png;final int createsBefore;final ByteArrayOutputStream received=new ByteArrayOutputStream();
        int chunks,decodes,badAck,badOutput;boolean badInputHash,claimExpectedInput,cancelInDecode,ownerLoss;
        OwnedRasterDerivation.Job last,foreign;
        CountDownLatch entered,release;
        ModelWorker(Fixture f)throws IOException {this.f=f;createsBefore=f.disk.creates;png=png();}
        @Override public OwnedRasterDerivation.InputAck input(OwnedRasterDerivation.Job j,long off,byte[] b)throws IOException {
            assertEquals(WorkerPhase.REGISTERED,f.disk.state().state.worker.phase);
            assertEquals(1,f.store.status().scopes);assertEquals(received.size(),off);assertTrue(b.length<=OwnedRasterDerivation.CHUNK_LIMIT);
            if(entered!=null){entered.countDown();await(release);}
            last=j;chunks++;received.write(b,0,b.length);Arrays.fill(b,(byte)99);
            return new OwnedRasterDerivation.InputAck(badAck==3?foreign:j,
                    badAck==1?off+1:badAck==2?off:received.size(),null);
        }
        @Override public OwnedRasterDerivation.InputAck finishInput(OwnedRasterDerivation.Job j) {
            assertEquals(1,f.store.status().scopes);final var digest=claimExpectedInput?j.sha256():sha256().digest(received.toByteArray());
            if(badInputHash)digest[0]^=1;
            if(ownerLoss)f.store.ownerLost();
            return new OwnedRasterDerivation.InputAck(j,received.size(),digest);
        }
        @Override public OwnedRasterDerivation.Output decode(OwnedRasterDerivation.DecodeGrant g)throws IOException {
            assertEquals(0,f.store.status().scopes);assertEquals(0,f.disk.nodes.get(f.source.id).handles);
            assertArrayEquals(f.input,received.toByteArray());assertEquals(1,f.store.status().externalWorkers);
            assertEquals(f.disk.state().owner,g.ownerEpoch);g.consume();assertThrows(IOException.class,g::consume);
            decodes++;if(cancelInDecode)f.coordinator.cancel();final var digest=sha256().digest(png);
            if(badOutput==2)digest[0]^=1;
            return new OwnedRasterDerivation.Output(badOutput==1?foreign:g.job,1,1,png.length,digest);
        }
        @Override public OwnedRasterDerivation.OutputChunk output(OwnedRasterDerivation.Job j,long off,int max) {
            assertEquals(createsBefore,f.disk.creates);return new OwnedRasterDerivation.OutputChunk(j,off,
                    Arrays.copyOfRange(png,(int)off,(int)Math.min(png.length,off+max)));
        }
        @Override public void requestRetirement(OwnedRasterDerivation.Job j){f.disk.workerRetired=true;}
    }
    private static void await(CountDownLatch latch)throws IOException {
        try {if(!latch.await(2,TimeUnit.SECONDS))throw new IOException("Test latch timeout");}
        catch(InterruptedException failure){Thread.currentThread().interrupt();throw new IOException(failure);}
    }
    private static byte[] png()throws IOException {
        final var bytes=new ByteArrayOutputStream();final var out=new DataOutputStream(bytes);
        out.write(new byte[]{(byte)137,80,78,71,13,10,26,10});
        final var header=new ByteArrayOutputStream();final var h=new DataOutputStream(header);
        h.writeInt(1);h.writeInt(1);h.write(new byte[]{8,6,0,0,0});
        chunk(out,"IHDR",header.toByteArray());chunk(out,"IDAT",new byte[]{1});chunk(out,"IEND",new byte[0]);
        return bytes.toByteArray();
    }
    private static void chunk(DataOutputStream out,String name,byte[] body)throws IOException {
        final var type=name.getBytes(java.nio.charset.StandardCharsets.US_ASCII);final var crc=new CRC32();
        crc.update(type);crc.update(body);out.writeInt(body.length);out.write(type);out.write(body);out.writeInt((int)crc.getValue());
    }
    private static final class Node {final long inode;byte[] bytes=new byte[0];int handles;Node(long inode){this.inode=inode;}}
    private static final class Disk implements OwnedContentStore.Files {
        final UUID boot=UUID.randomUUID();final HashMap<Long,Node> nodes=new HashMap<>();
        byte[] current;Node next;long inode=10,copyId;int creates,proofs,authentications,copyAbsenceChecks;
        boolean defaultAuthentication,failReadClose,corruptOnRead,workerRetired,helpersRetired=true;
        CountDownLatch proofEntered,proofRelease;
        ModelWorker endpoint,authenticatedEndpoint;boolean defaultEndpoint;
        boolean failCopyRemove,failCopyDirectory,failCopyRelease,copyRemovalObserved;
        Generation state(){
            try { return decode(current); }
            catch(IOException failure) { throw new AssertionError("Corrupt fixture journal",failure); }
        }
        @Override public int ownershipVersion(){return WORKER_SERVICE;}
        @Override public ProcessIdentity processIdentity(){return new ProcessIdentity(boot,100,200);}
        @Override public boolean initialize(){return current==null;}
        @Override public byte[] readCurrent(){return current.clone();}
        @Override public void checkInventory(HashSet<Long> ids){assertEquals(ids,nodes.keySet());}
        @Override public OwnedContentStore.WorkerIdentity authenticateWorker(Worker w)throws IOException {
            authentications++;assertEquals(WorkerPhase.SPAWN_PENDING,state().state.worker.phase);
            if(defaultAuthentication)return OwnedContentStore.Files.super.authenticateWorker(w);
            authenticatedEndpoint=endpoint;copyId=w.copy;workerRetired=false;copyRemovalObserved=false;
            return new OwnedContentStore.WorkerIdentity(w.job,w.boot,UUID.randomUUID(),w.operation,w.generation,300,400);
        }
        @Override public OwnedRasterDerivation.Worker rasterWorker(Worker w)throws IOException {
            assertEquals(w.job,state().state.worker.job);assertEquals(WorkerPhase.REGISTERED,state().state.worker.phase);
            if(defaultEndpoint)return OwnedContentStore.Files.super.rasterWorker(w);
            return authenticatedEndpoint;
        }
        @Override public void proveWorkerRetirement(Worker w,ProcessIdentity owner)throws IOException {
            proofs++;assertEquals(0,nodes.values().stream().mapToInt(n->n.handles).sum());
            if(proofEntered!=null){proofEntered.countDown();await(proofRelease);}
            if(!workerRetired||!helpersRetired)throw new IOException("Modeled worker/helper proof refused");
        }
        @Override public OwnedContentStore.Handle createNext(){next=new Node(++inode);return writable(next);}
        @Override public void replaceCurrent()throws IOException {
            if(failCopyRelease && copyId!=0 && state().state.worker==null
                    && state().state.entries.stream().anyMatch(e->e.id==copyId)
                    && decode(next.bytes).state.entries.stream().noneMatch(e->e.id==copyId))
                throw new IOException("Modeled copy-release checkpoint failure before rename");
            current=next.bytes.clone();next=null;
        }
        @Override public void forceDirectory()throws IOException {
            if(failCopyDirectory && copyRemovalObserved){failCopyDirectory=false;
                throw new IOException("Modeled copy directory barrier failure");}
        }
        @Override public OwnedContentStore.Handle createPayload(long id)throws IOException {
            if(nodes.containsKey(id))throw new IOException("Existing payload");creates++;final var n=new Node(++inode);nodes.put(id,n);return writable(n);
        }
        private OwnedContentStore.Handle writable(Node n){n.handles++;return new OwnedContentStore.Handle(){boolean closed;
            @Override public int write(byte[] b,int o,int l){int old=n.bytes.length;n.bytes=Arrays.copyOf(n.bytes,old+l);System.arraycopy(b,o,n.bytes,old,l);return l;}
            @Override public long[] identity(){return new long[]{1,n.inode};}
            @Override public void force(){}
            @Override public void close(){if(!closed){closed=true;n.handles--;}}
        };}
        @Override public OwnedContentStore.ReadHandle openPayload(long id)throws IOException {
            final var n=nodes.get(id);if(n==null)throw new IOException("Missing payload");n.handles++;
            return new OwnedContentStore.ReadHandle(){int offset;boolean closed;
                @Override public int read(byte[] b,int o,int l){if(corruptOnRead&&offset==0)n.bytes[0]^=1;int count=Math.min(l,n.bytes.length-offset);System.arraycopy(n.bytes,offset,b,o,count);offset+=count;return count;}
                @Override public long[] identity(){return new long[]{1,n.inode,n.bytes.length};}
                @Override public void close()throws IOException {if(failReadClose)throw new IOException("Modeled uncertain close");if(!closed){closed=true;n.handles--;}}
            };
        }
        @Override public void removePayload(long id,long[] identity,long maximum)throws IOException {
            final var n=nodes.get(id);
            if(id==copyId && failCopyRemove)throw new IOException("Modeled copy absence/removal failure");
            if(n==null && identity==null){
                if(id==copyId){copyAbsenceChecks++;copyRemovalObserved=true;}
                return;
            }
            if(n==null || identity==null || identity.length!=2 || identity[0]!=1
                    || n.handles!=0 || n.inode!=identity[1] || n.bytes.length>maximum)
                throw new IOException("Removal refused");
            nodes.remove(id);if(id==copyId)copyRemovalObserved=true;
        }
    }
}
