package crypto.crab.app.purl.model;

import org.junit.Test;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.lang.ref.WeakReference;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static org.junit.Assert.*;

/** Actual exclusively-created JVM private files + synthetic registration/proof.
 * Never Android/JNI/platform/helper/scanner or transport-authentication authority. */
public class OwnedInboundStorageTest {
    private static final UUID BOOT=UUID.fromString("01234567-89ab-4cde-8123-456789abcdef");
    @Test public void formatSevenCapacityAndLegacyPayloadLayoutsRemainExact() throws Exception {
        assertEquals(41316,INBOUND_MAX_BYTES);assertEquals(82632,INBOUND_CAPACITY);assertEquals(82624,PIXEL_CAPACITY);
        assertEquals(2_129_920L,INBOUND_CONTROL_BYTES);assertEquals(18_989_768L,INBOUND_CAPACITY+INBOUND_CONTROL_BYTES+ITEM_LIMIT);
        for(int version=LEGACY_MAIN;version<=INBOUND_SERVICE;version++) {
            final var ledger=new OwnedContentLedger();ledger.infrastructure(capacity(version));
            final var op=ledger.operation(ledger.epoch());final var a=ledger.reserve(op,Kind.RAW_PAGE,1);
            try(final var scope=ledger.writer(a)) { ledger.fileOpened(a,3,4);try(final var write=ledger.beginWrite(scope,1)){write.completed(1);} }
            ledger.sealStored(a,sha256().digest(new byte[]{1}));ledger.accountRetained(a);
            final var g=generation(version,ledger);final var bytes=encode(g);assertArrayEquals(bytes,encode(decode(bytes)));
            assertEquals((version>=WORKER_SERVICE?WORKER_HEADER_BYTES:HEADER_BYTES)+2*ENTRY_BYTES+DIGEST_BYTES,bytes.length);
            assertEquals(1,OwnedContentLedger.restoreBlocked(decode(bytes).state).status().keptItems);
        }
    }
    @Test public void controlIsDurableBeforeAuthenticationAndAcceptZeroCreatesARealTypedObject() throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var action=store.operation();final var r=store.reserveInbound(action);
            final var control=disk.current().state.worker;assertEquals(WorkerKind.INBOUND,control.kind);assertEquals(InboundStage.CONTROL,control.inboundStage);
            assertEquals(0,control.source);assertEquals(0,control.output);assertEquals(0,control.length);assertEquals(0,disk.payloadCreates);
            assertEquals(INBOUND_CAPACITY+INBOUND_CONTROL_BYTES,store.status().pendingBytes);
            assertThrows(Refused.class,()->store.acceptInbound(r.worker,0));store.registerWorker(r.worker);
            final var empty=store.acceptInbound(r.worker,0);final var accepted=disk.current().state.worker;
            assertEquals(InboundStage.ACCEPTED,accepted.inboundStage);assertEquals(empty.id,accepted.output);assertTrue(empty.id>0);
            assertEquals(0,store.usage(empty).chargedBytes);assertEquals(3,store.status().allocations);
            assertThrows(Refused.class,()->store.acceptInbound(r.worker,0));assertThrows(Refused.class,()->store.writer(empty));
            final var writer=store.inboundWriter(r.worker);assertEquals(1,disk.payloadCreates);assertEquals(2,store.status().scopes);
            final var receipt=writer.closeVerified(0,sha256().digest(new byte[0]));assertEquals(0,receipt.length());assertEquals(0,disk.payloadWrites);
            assertEquals(InboundStage.STAGED,disk.current().state.worker.inboundStage);assertEquals(1,store.status().scopes);
            receipt.checkCurrent();assertThrows(Refused.class,()->store.completeWorker(r.worker));
            writer.retireArena();assertEquals(0,store.status().scopes);store.completeWorker(r.worker);receipt.checkCurrent();
            assertEquals(0,store.status().externalWorkers);assertEquals(INBOUND_CAPACITY+INBOUND_CONTROL_BYTES,store.status().pendingBytes);
            assertThrows(Refused.class,()->store.accountRetainedGroup(empty)); // Byte-only receipt is not Keep.
        }
    }
    @Test public void exactMaximumDiskAndOriginalArenaReuseProduceClosedReopenedDigest() throws Exception {
        try(final var disk=new Disk()) {
            disk.shortWrite=7001;final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);
            final var a=store.acceptInbound(r.worker,ITEM_LIMIT);final var writer=store.inboundWriter(r.worker);
            final var bytes=new byte[INBOUND_WRITER_BYTES];Arrays.fill(bytes,(byte)0x51);final var expected=sha256();
            for(long off=0;off<ITEM_LIMIT;off+=bytes.length) { writer.write(off,bytes,0,bytes.length);expected.update(bytes); }
            assertEquals(1,disk.payloadArrayProducers);assertEquals(INBOUND_WRITER_BYTES,disk.maximumPayloadArray);
            final var receipt=writer.closeVerified(ITEM_LIMIT,expected.digest());assertEquals(ITEM_LIMIT,receipt.length());
            assertEquals(INBOUND_CAPACITY+INBOUND_CONTROL_BYTES+ITEM_LIMIT,store.status().pendingBytes);
            assertEquals(0,disk.openHandles());assertEquals(1,store.status().scopes);assertTrue(disk.reopened>0);
            final var hash=receipt.sha256();hash[0]^=1;assertFalse(Arrays.equals(hash,receipt.sha256()));
            writer.retireArena();store.completeWorker(r.worker);assertThrows(Refused.class,()->store.accountRetainedGroup(a));
        }
    }
    @Test public void copiedPrivateArenaPreventsCallerMutationAndRejectsOffsetCountBeforeIo() throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);final var a=store.acceptInbound(r.worker,3);final var writer=store.inboundWriter(r.worker);
            final byte[] source={1,2,3};disk.onPayloadWrite=()->source[0]=99;
            assertThrows(IllegalArgumentException.class,()->writer.write(1,source,0,1));assertThrows(IllegalArgumentException.class,()->writer.write(0,source,0,4));
            assertThrows(IllegalArgumentException.class,()->writer.write(0,source,0,0));assertEquals(0,disk.payloadWrites);
            writer.write(0,source,0,3);disk.onPayloadWrite=null;final var receipt=writer.closeVerified(3,sha256().digest(new byte[]{1,2,3}));
            assertArrayEquals(new byte[]{1,2,3},java.nio.file.Files.readAllBytes(disk.payload(a.id)));assertEquals(3,receipt.length());writer.retireArena();store.completeWorker(r.worker);
        }
    }
    @Test public void quotaAndAcceptedBoundsRefuseBeforeJournalOrPayloadProducerMutation() throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);
            final var filler=store.reserve(store.operation(),Kind.SCANNER_SCRATCH,PENDING_LIMIT-store.status().pendingBytes-7);
            final var before=disk.bytes();assertThrows(Refused.class,()->store.acceptInbound(r.worker,8));assertArrayEquals(before,disk.bytes());
            assertThrows(Refused.class,()->store.acceptInbound(r.worker,-1));assertThrows(Refused.class,()->store.acceptInbound(r.worker,ITEM_LIMIT+1));assertArrayEquals(before,disk.bytes());
            final var a=store.acceptInbound(r.worker,7);assertEquals(PENDING_LIMIT,store.status().pendingBytes);assertEquals(7,store.usage(a).chargedBytes);assertEquals(0,disk.payloadCreates);
            assertEquals(PENDING_LIMIT,store.usage(filler).chargedBytes+INBOUND_CAPACITY+INBOUND_CONTROL_BYTES+7);
        }
    }
    @Test public void controlAndAcceptanceCheckpointFailureRetainFullChargeAndNoWriterAuthority() throws Exception {
        for(boolean accepted:new boolean[]{false,true})try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var action=store.operation();InboundReservation r=null;
            if(accepted){r=store.reserveInbound(action);store.registerWorker(r.worker);}
            disk.failNextForce=true;final var token=r==null?null:r.worker;
            if(accepted)assertThrows(OwnedContentStore.Failed.class,()->store.acceptInbound(token,9));
            else assertThrows(OwnedContentStore.Failed.class,()->store.reserveInbound(action));
            assertEquals(INBOUND_CAPACITY+INBOUND_CONTROL_BYTES+(accepted?9:0),store.status().pendingBytes);
            assertEquals(1,store.status().externalWorkers);assertTrue(store.status().ownerLost);assertTrue(store.status().recoveryBlocked);assertEquals(0,disk.payloadCreates);
            assertThrows(Refused.class,store::operation);
        }
    }
    @Test public void differentLedgerTokenAndGenericNewKindsCannotGainIncomingAuthority() throws Exception {
        try(final var first=new Disk();final var second=new Disk()) {
            final var one=new OwnedContentStore(first);final var two=new OwnedContentStore(second);final var a=one.reserveInbound(one.operation());final var b=two.reserveInbound(two.operation());
            one.registerWorker(a.worker);two.registerWorker(b.worker);final var before=first.bytes();assertThrows(Refused.class,()->one.acceptInbound(b.worker,0));assertArrayEquals(before,first.bytes());
            for(final var kind:new Kind[]{Kind.INBOUND_WORKSPACE,Kind.INBOUND_QUARANTINE})assertThrows(Refused.class,()->one.reserve(one.operation(),kind,1));
            assertEquals(0,first.payloadCreates);assertThrows(Refused.class,()->one.reserveInbound(one.operation()));
        }
    }
    @Test public void typedJournalRejectsUnknownSizeMasqueradingAsAcceptedAndChangedControlCharge() throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());final var g=disk.current();final var w=g.state.worker;
            final var forged=w.inbound(InboundStage.ACCEPTED,0,0,new byte[32]);assertThrows(IOException.class,()->encode(withWorker(g,forged)));
            final var entries=new ArrayList<Entry>();for(final var e:g.state.entries)entries.add(e.id!=w.copy?e:new Entry(e.id,e.operation,e.generation,e.kind,e.flags,INBOUND_CONTROL_BYTES-1,e.actual,e.group,e.device,e.inode,e.digest,e.pendingMaximum));
            assertThrows(IOException.class,()->encode(new Generation(g.version,g.owner,g.process,g.kernel,g.sequence,new State(g.state.nextIdentity,g.state.flags,entries,g.state.actors,w))));
            assertThrows(IOException.class,()->encode(withWorker(g,w.inbound(InboundStage.CONTROL,0,1,new byte[32]))));
            assertEquals(InboundStage.CONTROL,decode(encode(g)).state.worker.inboundStage);assertEquals(r.control.id,w.copy);
            store.registerWorker(r.worker);store.acceptInbound(r.worker,0);final var accepted=disk.current();
            final var neverRegistered=accepted.state.worker.change(WorkerPhase.SPAWN_PENDING,false,new UUID(0,0),0,0);
            assertThrows(IOException.class,()->encode(withWorker(accepted,neverRegistered)));
        }
    }
    @Test public void incorrectTransportDigestAndEarlyLengthCannotMintClosedByteReceipt() throws Exception {
        for(boolean early:new boolean[]{false,true})try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.acceptInbound(r.worker,2);final var writer=store.inboundWriter(r.worker);
            writer.write(0,new byte[]{1},0,1);if(!early)writer.write(1,new byte[]{2},0,1);
            assertThrows(IOException.class,()->writer.closeVerified(2,sha256().digest(new byte[]{9,9})));
            assertEquals(WorkerPhase.RETIRING,disk.current().state.worker.phase);assertEquals(0,disk.openHandles());assertEquals(1,store.status().scopes);
            assertThrows(Refused.class,()->store.retireWorker(r.worker));writer.retireArena();store.retireWorker(r.worker);assertEquals(0,store.status().externalWorkers);
        }
    }
    @Test public void failedPhysicalCloseKeepsOriginalHandleBothActorsAndAllCharges() throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.acceptInbound(r.worker,1);final var writer=store.inboundWriter(r.worker);writer.write(0,new byte[]{1},0,1);
            disk.failPayloadClose=true;final long before=store.status().pendingBytes;
            assertThrows(IOException.class,()->writer.closeVerified(1,sha256().digest(new byte[]{1})));
            assertEquals(1,disk.openHandles());assertEquals(2,store.status().scopes);assertTrue(store.status().recoveryBlocked);assertEquals(before,store.status().pendingBytes);
            assertThrows(IOException.class,writer::retireArena);assertThrows(Refused.class,store::operation);assertThrows(IOException.class,writer::close);
            assertEquals(1,disk.openHandles());assertEquals(before,store.status().pendingBytes);
        }
    }
    @Test public void forceAndReopenedCloseFailuresCannotConvertLocalBytesIntoAReceipt() throws Exception {
        for(boolean readClose:new boolean[]{false,true})try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.acceptInbound(r.worker,1);
            final var writer=store.inboundWriter(r.worker);writer.write(0,new byte[]{1},0,1);disk.failPayloadForce=!readClose;disk.failReadClose=readClose;
            final long charge=store.status().pendingBytes;assertThrows(IOException.class,()->writer.closeVerified(1,sha256().digest(new byte[]{1})));
            assertEquals(charge,store.status().pendingBytes);assertEquals(1,store.status().externalWorkers);
            if(readClose) {
                assertTrue(store.status().recoveryBlocked);assertEquals(1,disk.openHandles());assertEquals(2,store.status().scopes);
                assertThrows(IOException.class,writer::close);assertThrows(IOException.class,writer::retireArena);
            } else {
                assertFalse(store.status().recoveryBlocked);assertEquals(0,disk.openHandles());assertEquals(1,store.status().scopes);
                assertEquals(WorkerPhase.RETIRING,disk.current().state.worker.phase);writer.retireArena();store.retireWorker(r.worker);
            }
        }
    }
    @Test public void cancellationDuringActualWriteAccountsReturnedBytesButFencesReceiptAndReplacement() throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var action=store.operation();final var r=store.reserveInbound(action);store.registerWorker(r.worker);final var a=store.acceptInbound(r.worker,2);final var writer=store.inboundWriter(r.worker);
            disk.onPayloadWrite=()->store.cancel(action);assertThrows(Refused.class,()->writer.write(0,new byte[]{1,2},0,2));
            assertEquals(2,store.usage(a).actualBytes);assertEquals(2,store.usage(a).chargedBytes);assertEquals(1,store.status().externalWorkers);
            assertThrows(Refused.class,()->store.reserveInbound(store.operation()));disk.onPayloadWrite=null;writer.close();assertThrows(Refused.class,()->store.retireWorker(r.worker));
            writer.retireArena();store.retireWorker(r.worker);assertEquals(INBOUND_CAPACITY+INBOUND_CONTROL_BYTES+2,store.status().pendingBytes);
        }
    }
    @Test public void sameBootCopiedInboundResourcesRefuseRecoveryEvenWithoutAnExternalRecord() throws Exception {
        final var ledger=new OwnedContentLedger();ledger.infrastructure(INBOUND_CAPACITY);ledger.reserveInbound(ledger.operation(ledger.epoch()),BOOT);
        final var old=generation(INBOUND_SERVICE,ledger);final var without=withWorker(old,null);
        assertThrows(IOException.class,()->OwnedContentRecovery.requirePixelMemoryRetirement(without,new ProcessIdentity(BOOT,7,9)));
        assertThrows(IOException.class,()->OwnedContentRecovery.requirePixelMemoryRetirement(without,null));
        OwnedContentRecovery.requirePixelMemoryRetirement(without,new ProcessIdentity(UUID.randomUUID(),7,9));
        assertThrows(IOException.class,()->OwnedContentRecovery.plan(old,java.util.Map.of()));
        final var plan=OwnedContentRecovery.plan(without,java.util.Map.of());assertEquals(2,plan.entries.size());assertEquals(1,plan.flags);assertTrue((plan.entries.get(1).flags&8)!=0);
    }
    @Test public void productionDefaultVersionAndAuthenticationRemainUnavailable() throws Exception {
        try(final var disk=new Disk(PIXEL_SERVICE)) {
            final var store=new OwnedContentStore(disk);assertThrows(IOException.class,()->store.reserveInbound(store.operation()));assertEquals(0,disk.authCalls);assertEquals(0,disk.payloadCreates);
        }
        try(final var disk=new Disk()) {
            disk.authRefused=true;final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());assertThrows(IOException.class,()->store.registerWorker(r.worker));
            assertEquals(WorkerPhase.RETIRING,disk.current().state.worker.phase);assertEquals(INBOUND_CAPACITY+INBOUND_CONTROL_BYTES,store.status().pendingBytes);assertEquals(0,disk.payloadCreates);
        }
    }
    @Test public void heldActualCloseRetainsDurableActorsAndCannotAdmitReplacementAfterCallback() throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var entered=new CountDownLatch(1);final var release=new CountDownLatch(1);
            final var local=new CountDownLatch(1);final var retire=new CountDownLatch(1);final var replacementEntered=new CountDownLatch(1);
            final var failure=new AtomicReference<Throwable>();final var replacement=new AtomicReference<Throwable>();
            disk.onPayloadClose=()-> { entered.countDown();await(release); };
            final var owner=new Thread(()-> {
                try {
                    final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.acceptInbound(r.worker,1);
                    final var writer=store.inboundWriter(r.worker);writer.write(0,new byte[]{1},0,1);
                    final var receipt=writer.closeVerified(1,sha256().digest(new byte[]{1}));receipt.checkCurrent();local.countDown();
                    await(retire);writer.retireArena();store.completeWorker(r.worker);
                } catch(Throwable error) {failure.set(error);local.countDown();}
            });
            final var next=new Thread(()-> {replacementEntered.countDown();try{store.reserveInbound(store.operation());}catch(Throwable error){replacement.set(error);}});
            try {
                owner.start();assertTrue(entered.await(5,TimeUnit.SECONDS));final var held=disk.current();
                assertEquals(InboundStage.ACCEPTED,held.state.worker.inboundStage);assertEquals(2,held.state.actors.size());assertEquals(1,disk.openHandles());
                next.start();assertTrue(replacementEntered.await(5,TimeUnit.SECONDS));release.countDown();assertTrue(local.await(5,TimeUnit.SECONDS));next.join(5000);
                assertFalse(next.isAlive());assertTrue(replacement.get() instanceof Refused);assertEquals(Reason.BUSY,((Refused)replacement.get()).reason);assertNull(failure.get());assertEquals(1,store.status().scopes);
                assertEquals(1,store.status().externalWorkers);assertEquals(0,disk.openHandles());retire.countDown();owner.join(5000);assertFalse(owner.isAlive());assertNull(failure.get());
                assertEquals(0,store.status().externalWorkers);assertEquals(INBOUND_CAPACITY+INBOUND_CONTROL_BYTES+1,store.status().pendingBytes);
            } finally {release.countDown();retire.countDown();owner.join(5000);if(next.getState()!=Thread.State.NEW)next.join(5000);}
        }
    }
    @Test public void sameLengthStoredMutationBeforeReopenFencesByteReceiptAndRetainsCharge() throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);store.acceptInbound(r.worker,1);
            final var writer=store.inboundWriter(r.worker);writer.write(0,new byte[]{1},0,1);disk.onReopen=path->java.nio.file.Files.write(path,new byte[]{2});
            final long charge=store.status().pendingBytes;assertThrows(IOException.class,()->writer.closeVerified(1,sha256().digest(new byte[]{1})));
            assertTrue(store.status().recoveryBlocked);assertEquals(charge,store.status().pendingBytes);assertEquals(1,store.status().externalWorkers);
            assertThrows(Refused.class,store::operation);writer.close();writer.retireArena();assertEquals(charge,store.status().pendingBytes);
        }
    }
    @Test public void completedInboundControlAndQuarantineRefuseGenericWriterBeforeFileOrJournalMutation() throws Exception {
        try(final var disk=new Disk()) {
            final var store=new OwnedContentStore(disk);final var r=store.reserveInbound(store.operation());store.registerWorker(r.worker);
            final var quarantine=store.acceptInbound(r.worker,0);final var writer=store.inboundWriter(r.worker);
            final var receipt=writer.closeVerified(0,sha256().digest(new byte[0]));writer.retireArena();store.completeWorker(r.worker);
            assertEquals(0,store.status().externalWorkers);assertEquals(0,store.status().scopes);receipt.checkCurrent();
            final var before=disk.bytes();final int creates=disk.payloadCreates;final long charged=store.status().pendingBytes;
            for(final var allocation:new Allocation[]{r.control,quarantine}) {
                final var refusal=assertThrows(Refused.class,()->store.writer(allocation));assertEquals(Reason.INVALID,refusal.reason);
                assertArrayEquals(before,disk.bytes());assertEquals(creates,disk.payloadCreates);assertEquals(charged,store.status().pendingBytes);
                assertEquals(0,store.status().scopes);assertEquals(0,disk.openHandles());
            }
            assertFalse(java.nio.file.Files.exists(disk.payload(r.control.id)));receipt.checkCurrent();
        }
    }
    @Test public void completedInboundKindsRefuseBothGenericSealsWithoutDigestOrAccountingMutation() throws Exception {
        final var ledger=new OwnedContentLedger();ledger.infrastructure(INBOUND_CAPACITY);
        final var r=ledger.reserveInbound(ledger.operation(ledger.epoch()),BOOT);ledger.registerWorker(r.worker,UUID.randomUUID(),300,400);
        final var quarantine=ledger.acceptInbound(r.worker,0);final var emptyDigest=sha256().digest(new byte[0]);
        try(final var writer=ledger.inboundWriter(r.worker)) { ledger.fileOpened(quarantine,3,4); }
        ledger.sealInbound(r.worker,quarantine,emptyDigest);ledger.completedWorker(r.worker,ledger.completingWorker(r.worker));
        assertEquals(0,ledger.status().externalWorkers);final var snapshot=generation(INBOUND_SERVICE,ledger);final var before=encode(snapshot);
        final long charged=ledger.status().pendingBytes;
        for(final var allocation:new Allocation[]{r.control,quarantine}) {
            final var accounting=assertThrows(Refused.class,()->ledger.sealAccounting(allocation));assertEquals(Reason.INVALID,accounting.reason);
            final var stored=assertThrows(Refused.class,()->ledger.sealStored(allocation,emptyDigest));assertEquals(Reason.INVALID,stored.reason);
            final var changed=assertThrows(Refused.class,()->ledger.sealStored(allocation,new byte[32]));assertEquals(Reason.INVALID,changed.reason);
            assertArrayEquals(before,encode(new Generation(snapshot.version,snapshot.owner,snapshot.process,snapshot.kernel,snapshot.sequence,ledger.durableState())));
            assertEquals(charged,ledger.status().pendingBytes);assertEquals(0,ledger.status().scopes);
        }
        assertFalse(ledger.usage(r.control).sealed);assertTrue(ledger.usage(quarantine).sealed);
    }
    private static void await(CountDownLatch latch) {try{if(!latch.await(5,TimeUnit.SECONDS))throw new AssertionError("Original actor did not return");}catch(InterruptedException error){throw new AssertionError(error);}}
    private static Generation generation(int version,OwnedContentLedger ledger) { return new Generation(version,UUID.randomUUID(),UUID.randomUUID(),new ProcessIdentity(BOOT,100,200),1,ledger.durableState()); }
    private static Generation withWorker(Generation g,Worker w) {return new Generation(g.version,g.owner,g.process,g.kernel,g.sequence,new State(g.state.nextIdentity,g.state.flags,g.state.entries,g.state.actors,w));}

    static final class Disk implements OwnedContentStore.Files,AutoCloseable {
        final Path directory=java.nio.file.Files.createTempDirectory("purl-inbound-synthetic-");
        final ArrayList<FileChannel> handles=new ArrayList<>();
        WeakReference<byte[]> originalPayloadArray;
        int payloadArrayProducers;
        final int version;
        boolean initialized,failNextForce,failPayloadClose,failPayloadForce,failReadClose,authRefused;
        long payloadMaximum=-1;
        int journalForces,failJournalForceAt,payloadCloseAttempts;
        int payloadCreates,payloadWrites,maximumPayloadArray,shortWrite=Integer.MAX_VALUE,reopened,authCalls;
        Runnable onPayloadWrite,onPayloadClose,onPayloadRead;
        boolean earlyReadEof;
        interface ReopenHook {void apply(Path p)throws IOException;}
        ReopenHook onReopen;
        Disk() throws IOException {this(INBOUND_SERVICE);}Disk(int version)throws IOException {this.version=version;}
        @Override public int ownershipVersion(){return version;}
        @Override public ProcessIdentity processIdentity(){return new ProcessIdentity(BOOT,100,200);}
        @Override public boolean initialize(){if(initialized)return false;initialized=true;return true;}
        @Override public byte[] readCurrent()throws IOException{return bytes();}
        byte[] bytes()throws IOException{return java.nio.file.Files.readAllBytes(directory.resolve("current"));}
        Generation current()throws IOException{return decode(bytes());}
        Path payload(long id){return directory.resolve("payload-"+id);}
        int openHandles(){return (int)handles.stream().filter(FileChannel::isOpen).count();}
        @Override public void checkInventory(HashSet<Long> allocations){}
        @Override public OwnedContentStore.Handle createNext()throws IOException{
            java.nio.file.Files.deleteIfExists(directory.resolve("next"));return output(directory.resolve("next"),false);
        }
        @Override public void replaceCurrent()throws IOException{java.nio.file.Files.move(directory.resolve("next"),directory.resolve("current"),java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);}
        @Override public void forceDirectory()throws IOException{try(final var d=FileChannel.open(directory,StandardOpenOption.READ)){d.force(true);}}
        @Override public OwnedContentStore.Handle createPayload(long id,long maximum)throws IOException {payloadMaximum=maximum;return createPayload(id);}
        @Override public OwnedContentStore.Handle createPayload(long id)throws IOException{payloadCreates++;return output(payload(id),true);}
        private OwnedContentStore.Handle output(Path p,boolean payload)throws IOException{
            final var c=FileChannel.open(p,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);handles.add(c);
            return new OwnedContentStore.Handle(){
                @Override public int write(byte[] b,int start,int n)throws IOException{
                    if(payload){if(originalPayloadArray==null){originalPayloadArray=new WeakReference<>(b);payloadArrayProducers++;}
                        else if(originalPayloadArray.get()!=b)payloadArrayProducers++;maximumPayloadArray=Math.max(maximumPayloadArray,b.length);payloadWrites++;if(onPayloadWrite!=null)onPayloadWrite.run();}
                    return c.write(ByteBuffer.wrap(b,start,Math.min(n,payload?shortWrite:n)));
                }
                @Override public long[] identity()throws IOException{return new long[]{number(p,"unix:dev"),number(p,"unix:ino")};}
                @Override public void force()throws IOException{if(!payload){journalForces++;if(failNextForce || journalForces==failJournalForceAt){failNextForce=false;throw new IOException("synthetic journal force");}}if(payload&&failPayloadForce)throw new IOException("synthetic payload force");c.force(true);}
                @Override public void close()throws IOException{if(payload)payloadCloseAttempts++;if(payload&&failPayloadClose)throw new IOException("synthetic uncertain original close");if(payload&&onPayloadClose!=null)onPayloadClose.run();c.close();}
            };
        }
        @Override public OwnedContentStore.ReadHandle openPayload(long id)throws IOException{
            reopened++;final var p=payload(id);if(onReopen!=null)onReopen.apply(p);final var c=FileChannel.open(p,StandardOpenOption.READ);handles.add(c);
            return new OwnedContentStore.ReadHandle(){
                @Override public int read(byte[] b,int start,int n)throws IOException{if(onPayloadRead!=null)onPayloadRead.run();if(earlyReadEof)return 0;return Math.max(0,c.read(ByteBuffer.wrap(b,start,n)));}
                @Override public long[] identity()throws IOException{return new long[]{number(p,"unix:dev"),number(p,"unix:ino"),c.size()};}
                @Override public void close()throws IOException{if(failReadClose)throw new IOException("synthetic original read close");c.close();}
            };
        }
        @Override public OwnedContentStore.WorkerIdentity authenticateWorker(Worker pending)throws IOException{
            authCalls++;if(authRefused)throw new IOException("synthetic registration unavailable");final var durable=current().state.worker;
            if(durable==null||durable.id!=pending.id||durable.inboundStage!=InboundStage.CONTROL)throw new IOException("not durable before auth");
            return new OwnedContentStore.WorkerIdentity(pending.job,pending.boot,UUID.randomUUID(),pending.operation,pending.generation,300,400);
        }
        @Override public void proveWorkerRetirement(Worker worker,ProcessIdentity current){} // synthetic only; parent actors still checked by Ledger
        @Override public void requireTransferWorkspace(long maximum)throws IOException {
            if((version!=GENERIC_SERVICE && version!=CONFIG_SERVICE) || maximum!=workingBytes(version))throw new IOException("not a test transfer workspace");
        } // Synthetic v11 checkpoint fixture only, never native execution evidence.
        @Override public void removePayload(long id,long[] identity,long maximum)throws IOException {
            if(version>=GENERIC_SERVICE && identity==null && !java.nio.file.Files.exists(payload(id)))return; // Absent scratch only.
            throw new IOException("not a test cleanup authority");
        }
        private static long number(Path p,String attribute)throws IOException{return ((Number)java.nio.file.Files.getAttribute(p,attribute)).longValue();}
        @Override public void close()throws IOException{
            for(final var c:handles)if(c.isOpen())c.close();try(final var children=java.nio.file.Files.list(directory)){for(final var p:children.toList())java.nio.file.Files.delete(p);}java.nio.file.Files.delete(directory);
        }
    }
}
