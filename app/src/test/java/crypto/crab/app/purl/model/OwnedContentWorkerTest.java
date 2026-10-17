package crypto.crab.app.purl.model;

import org.junit.Test;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.UUID;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static org.junit.Assert.*;

/** Persisted byte-journal transitions. Process/helper facts are test models only,
 * never Android authentication, process death, descriptor retirement or decoder proof. */
public class OwnedContentWorkerTest {
    @Test public void v4ToV5MetadataGrowthCannotDeleteReservationsOrReplaceCurrentOnFailure() throws Exception {
        final var old = new Disk(); old.version = WORKER_SERVICE;
        final var store = new OwnedContentStore(old);
        store.reserve(store.operation(), Kind.METADATA, PENDING_LIMIT - WORKER_CAPACITY);
        final var next = old.restart(); next.version = TRANSFER_SERVICE;
        final byte[] before = next.current.clone();
        assertEquals(8, TRANSFER_CAPACITY - WORKER_CAPACITY);
        assertThrows(Refused.class, () -> new OwnedContentStore(next));
        assertArrayEquals(before, next.current); assertEquals(0, next.removals);
        assertEquals(PENDING_LIMIT, OwnedContentLedger.restoreBlocked(next.snapshot().state).status().pendingBytes);
    }
    @Test public void pendingPrecedesHandshakeAndRegistrationKeepsExactCharges() throws Exception {
        final var f=new Fixture();final long charged=f.store.status().pendingBytes;final var t=f.spawn();
        final var w=f.disk.worker();assertEquals(WorkerPhase.SPAWN_PENDING,w.phase);assertEquals(0,w.pid);
        assertEquals(f.source.id,w.source);assertEquals(f.copy.id,w.copy);assertEquals(f.output.id,w.output);
        assertEquals(f.op.id,w.operation);assertEquals(f.op.generation,w.generation);assertEquals(0,f.disk.authentications);
        assertArrayEquals(sha256().digest(new byte[]{1,2,3}),w.digest());
        f.disk.beforeAuthentication=()->assertEquals(WorkerPhase.SPAWN_PENDING,f.disk.worker().phase);
        f.store.registerWorker(t);assertEquals(WorkerPhase.REGISTERED,f.disk.worker().phase);
        assertEquals(300,f.disk.worker().pid);assertEquals(400,f.disk.worker().startTicks);
        assertEquals(charged,f.store.status().pendingBytes);assertEquals(1,f.store.status().externalWorkers);
    }
    @Test public void spawnCommitFailureReturnsNoAuthorityAndFencesOwner() throws Exception {
        final var f=new Fixture();final byte[] old=f.disk.current.clone();f.disk.failCommit=true;
        assertThrows(OwnedContentStore.Failed.class,f::spawn);assertArrayEquals(old,f.disk.current);
        assertEquals(0,f.disk.authentications);assertTrue(f.store.status().recoveryBlocked);
        assertThrows(Refused.class,f::spawn);assertEquals(0,f.disk.removals);
    }
    @Test public void registerCommitFailureLeavesDurablePendingAndFencesRetries() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.disk.failCommit=true;
        assertThrows(OwnedContentStore.Failed.class,()->f.store.registerWorker(t));
        assertEquals(WorkerPhase.SPAWN_PENDING,f.disk.worker().phase);assertTrue(f.store.status().recoveryBlocked);
        assertThrows(IOException.class,()->f.store.registerWorker(t));assertEquals(1,f.disk.authentications);
    }
    @Test public void unknownBindIsRetainedAndCannotAuthenticateAgain() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.disk.failAuthentication=true;
        assertThrows(IOException.class,()->f.store.registerWorker(t));assertEquals(WorkerPhase.RETIRING,f.disk.worker().phase);
        assertTrue(f.disk.worker().cancelled);assertEquals(0,f.disk.worker().pid);
        assertThrows(IOException.class,()->f.store.registerWorker(t));assertEquals(1,f.disk.authentications);
        assertThrows(Refused.class,f::spawn);assertEquals(0,f.disk.removals);
    }
    @Test public void everyWrongAuthenticatedFactRefusesWithoutSecondHandshake() throws Exception {
        for(int field=1;field<=7;field++) {
            final var f=new Fixture();final var t=f.spawn();f.disk.wrongIdentity=field;
            assertThrows(Exception.class,()->f.store.registerWorker(t));assertEquals(WorkerPhase.RETIRING,f.disk.worker().phase);
            assertThrows(IOException.class,()->f.store.registerWorker(t));assertEquals(1,f.disk.authentications);
        }
    }
    @Test public void duplicateRegistrationAndForeignTokenDoNotObserveNewIdentity() throws Exception {
        final var a=new Fixture();final var b=new Fixture();final var t=a.spawn();b.spawn();
        assertThrows(Refused.class,()->b.store.registerWorker(t));assertEquals(0,b.disk.authentications);
        a.store.registerWorker(t);final byte[] old=a.disk.current.clone();
        assertThrows(IOException.class,()->a.store.registerWorker(t));assertArrayEquals(old,a.disk.current);
        assertEquals(1,a.disk.authentications);
    }
    @Test public void readerCloseAndCancellationCannotRetireOrReleaseWorkerPins() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);
        final var r=f.store.reader(f.source,f.op);assertArrayEquals(new byte[]{1,2,3},r.read(0,3));r.finish();
        assertEquals(0,f.store.status().scopes);final long charged=f.store.status().pendingBytes;
        f.store.cancel(f.op);assertEquals(WorkerPhase.RETIRING,f.disk.worker().phase);
        for(final var a:new Allocation[]{f.source,f.copy,f.output})assertThrows(Refused.class,()->f.store.cleanup(a));
        assertThrows(IOException.class,()->f.store.retireWorker(t));assertEquals(charged,f.store.status().pendingBytes);
        assertEquals(0,f.disk.removals);assertThrows(Refused.class,f::spawn);
    }
    @Test public void discardFencesWorkerAndReservedPinnedWritersCannotStart() throws Exception {
        final var f=new Fixture();final var t=f.spawn();assertThrows(Refused.class,()->f.store.writer(f.copy));
        assertEquals(1,f.disk.payloadCreates);f.store.discard(f.source);
        assertEquals(WorkerPhase.RETIRING,f.disk.worker().phase);assertThrows(IOException.class,()->f.store.registerWorker(t));
        assertEquals(0,f.disk.authentications);assertThrows(Refused.class,()->f.store.cleanup(f.source));
    }
    @Test public void workerDeathWithoutHelperRetirementNeverClearsRecord() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);f.disk.workerRetired=true;
        final long charged=f.store.status().pendingBytes;assertThrows(IOException.class,()->f.store.retireWorker(t));
        assertEquals(WorkerPhase.RETIRING,f.disk.worker().phase);assertEquals(charged,f.store.status().pendingBytes);
        assertThrows(Refused.class,f::spawn);assertEquals(0,f.disk.removals);
    }
    @Test public void modeledRetirementCommitsRetiredThenClearsBeforePhysicalCleanup() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);
        f.disk.workerRetired=true;f.disk.helpersRetired=true;final long charged=f.store.status().pendingBytes;
        f.store.retireWorker(t);assertNull(f.disk.snapshot().state.worker);assertEquals(0,f.store.status().externalWorkers);
        final var phases=f.disk.committedPhases;assertEquals(WorkerPhase.RETIRED,phases.get(phases.size()-2));
        assertNull(phases.get(phases.size()-1));assertEquals(charged,f.store.status().pendingBytes);
        assertThrows(Refused.class,()->f.store.registerWorker(t));assertEquals(0,f.disk.removals);
        for(final var a:new Allocation[]{f.source,f.copy,f.output})f.store.cleanup(a);
        assertEquals(WORKER_CAPACITY,f.store.status().pendingBytes);assertTrue(f.disk.payloads.isEmpty());
    }
    @Test public void retiredCheckpointFailureCannotReleasePins() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);
        f.disk.workerRetired=true;f.disk.helpersRetired=true;f.disk.failPhase=WorkerPhase.RETIRED;
        final long charged=f.store.status().pendingBytes;assertThrows(OwnedContentStore.Failed.class,()->f.store.retireWorker(t));
        assertEquals(WorkerPhase.RETIRING,f.disk.worker().phase);assertTrue(f.store.status().recoveryBlocked);
        assertEquals(charged,f.store.status().pendingBytes);assertThrows(Refused.class,()->f.store.cleanup(f.source));
    }
    @Test public void failedRecordRemovalStillRequiresIndependentProofAfterRestart() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);
        f.disk.workerRetired=true;f.disk.helpersRetired=true;f.disk.failWorkerRemoval=true;
        assertThrows(OwnedContentStore.Failed.class,()->f.store.retireWorker(t));assertEquals(WorkerPhase.RETIRED,f.disk.worker().phase);
        final var next=f.disk.restart();final byte[] old=next.current.clone();
        assertThrows(IOException.class,()->new OwnedContentStore(next));assertArrayEquals(old,next.current);
        assertEquals(0,next.storageReconciliations);assertEquals(0,next.removals);
    }
    @Test public void storageOwnerDeathNeverClearsPendingOrRegisteredWorker() throws Exception {
        for(boolean registered:new boolean[]{false,true}) {
            final var f=new Fixture();final var t=f.spawn();if(registered)f.store.registerWorker(t);
            final var next=f.disk.restart();final byte[] old=next.current.clone();
            assertThrows(IOException.class,()->new OwnedContentStore(next));assertArrayEquals(old,next.current);
            assertEquals(0,next.storageReconciliations);assertEquals(0,next.removals);
            assertEquals(1,next.payloads.size());assertEquals(3,next.worker().length);
        }
    }
    @Test public void pureRecoveryRefusesEveryExternalPhaseEvenRetired() throws Exception {
        final var f=new Fixture();f.spawn();final var g=f.disk.snapshot();
        for(final var phase:WorkerPhase.values()) {
            final boolean registered=phase==WorkerPhase.REGISTERED;
            final var w=g.state.worker.change(phase,phase==WorkerPhase.RETIRING||phase==WorkerPhase.RETIRED,
                    registered?UUID.randomUUID():new UUID(0,0),registered?300:0,registered?400:0);
            final var candidate=withWorker(g,w);encode(candidate);
            assertThrows(IOException.class,()->OwnedContentRecovery.plan(candidate,new HashMap<>()));
        }
    }
    @Test public void modeledNewBootRetirementPreservesKeptGroupBytesAndCharges() throws Exception {
        final var f=new Fixture();final var op=f.store.operation();final var kept=seal(f.store,op,Kind.RAW_PAGE,new byte[]{7,8});
        final var metadata=seal(f.store,op,Kind.METADATA,new byte[]{9});f.store.accountRetainedGroup(kept,metadata);
        f.spawn();final var next=f.disk.restart();next.boot=UUID.randomUUID();final var restored=new OwnedContentStore(next);
        assertEquals(3,restored.status().keptBytes);assertEquals(1,restored.status().keptItems);
        assertEquals(WORKER_CAPACITY,restored.status().pendingBytes);assertNull(next.snapshot().state.worker);
        assertArrayEquals(new byte[]{7,8},next.payloads.get(kept.id).bytes);assertArrayEquals(new byte[]{9},next.payloads.get(metadata.id).bytes);
        assertEquals(1,next.retirementObservations);assertEquals(1,next.storageReconciliations);
    }
    @Test public void validV3MigrationPreservesRetainedBytesAndAddsMetadataCharge() throws Exception {
        final var old=new Disk();old.version=CAPPED_SERVICE;final var store=new OwnedContentStore(old);
        final var kept=seal(store,store.operation(),Kind.RAW_PAGE,new byte[]{8,9});store.accountRetainedGroup(kept);
        assertArrayEquals(old.current,encode(decode(old.current)));final var next=old.restart();next.version=WORKER_SERVICE;
        final var migrated=new OwnedContentStore(next);assertEquals(WORKER_SERVICE,next.snapshot().version);
        assertEquals(WORKER_CAPACITY,migrated.status().pendingBytes);assertEquals(2,migrated.status().keptBytes);
        assertEquals(1,migrated.status().keptItems);assertArrayEquals(new byte[]{8,9},next.payloads.get(kept.id).bytes);
        assertEquals(0,next.retirementObservations);
    }
    @Test public void v3MetadataGrowthCannotDeletePendingReservationsToMakeRoom() throws Exception {
        final var old=new Disk();old.version=CAPPED_SERVICE;final var store=new OwnedContentStore(old);
        store.reserve(store.operation(),Kind.METADATA,PENDING_LIMIT-CAPACITY);final var next=old.restart();next.version=WORKER_SERVICE;
        final byte[] bytes=next.current.clone();assertThrows(Refused.class,()->new OwnedContentStore(next));
        assertArrayEquals(bytes,next.current);assertEquals(0,next.removals);
        assertEquals(PENDING_LIMIT,OwnedContentLedger.restoreBlocked(next.snapshot().state).status().pendingBytes);
    }
    @Test public void legacyVersionsRemainBlockedWithoutResetOrCleanup() throws Exception {
        for(int version:new int[]{LEGACY_MAIN,UNCAPPED_SERVICE}) {
            final var old=new Disk();old.version=version;final var s=new OwnedContentStore(old);seal(s,s.operation(),Kind.RAW_PAGE,new byte[]{1,2});
            final var next=old.restart();next.version=WORKER_SERVICE;final byte[] bytes=next.current.clone();
            final var blocked=new OwnedContentStore(next);assertTrue(blocked.status().recoveryBlocked);
            assertEquals(CAPACITY+2,blocked.status().pendingBytes);assertArrayEquals(bytes,next.current);
            assertEquals(0,next.storageReconciliations);assertEquals(0,next.removals);
        }
    }
    @Test public void malformedWorkerLinksIdentityAndLengthNeverDecodeAsEmptyWorkers() throws Exception {
        final var f=new Fixture();f.spawn();final var g=f.disk.snapshot();final var w=g.state.worker;
        for(int field=1;field<=6;field++) {
            final var broken=new Worker(w.id,w.operation,w.generation,w.source,field==1?w.source:w.copy,w.output,
                    field==2?w.length+1:w.length,w.digest(),WorkerPhase.SPAWN_PENDING,false,
                    field==3?new UUID(0,0):w.job,field==4?UUID.randomUUID():w.incarnation,field==5?UUID.randomUUID():w.boot,field==6?300:0,0);
            assertThrows(IOException.class,()->encode(withWorker(g,broken)));
        }
        final var wire=encode(g);assertArrayEquals(wire,encode(decode(wire)));
        assertThrows(IOException.class,()->decode(Arrays.copyOf(wire,wire.length-1)));
        final var digest=w.digest();digest[0]^=1;assertArrayEquals(sha256().digest(new byte[]{1,2,3}),w.digest());
        assertEquals(164,WORKER_MAX_BYTES-MAX_BYTES);assertEquals(328,WORKER_CAPACITY-CAPACITY);
    }
    @Test public void jobRequiresOneCurrentOperationAndFullCopyReservation() throws Exception {
        final var f=new Fixture();final var other=f.store.reserve(f.store.operation(),Kind.DECODED_PART,10);
        assertThrows(Refused.class,()->f.store.spawnPending(f.op,f.source,other,f.output));
        final var small=f.store.reserve(f.op,Kind.DECODED_PART,2);
        assertThrows(Refused.class,()->f.store.spawnPending(f.op,f.source,small,f.output));
        assertNull(f.disk.snapshot().state.worker);assertEquals(0,f.disk.authentications);
    }
    @Test public void journalForceCloseRenameAndDirectoryFailuresNeverGrantSpawn() throws Exception {
        for(String point:new String[]{"force","close","rename","directory"}) {
            final var f=new Fixture();f.disk.failAt=point;final long charged=f.store.status().pendingBytes;
            assertThrows(OwnedContentStore.Failed.class,f::spawn);assertEquals(0,f.disk.authentications);
            assertTrue(f.store.status().recoveryBlocked);assertEquals(charged,f.store.status().pendingBytes);
            assertThrows(Refused.class,f::spawn);assertEquals(0,f.disk.removals);
            if(point.equals("directory"))assertNotNull(f.disk.snapshot().state.worker);
            else assertNull(f.disk.snapshot().state.worker);
        }
    }
    @Test public void defaultAuthenticationAndRetirementAdaptersRefuse() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.disk.defaultAuthentication=true;
        assertThrows(IOException.class,()->f.store.registerWorker(t));assertEquals(WorkerPhase.RETIRING,f.disk.worker().phase);
        f.disk.defaultRetirement=true;f.disk.workerRetired=true;f.disk.helpersRetired=true;
        assertThrows(IOException.class,()->f.store.retireWorker(t));assertNotNull(f.disk.snapshot().state.worker);
        final var next=f.disk.restart();next.defaultRetirement=true;assertThrows(IOException.class,()->new OwnedContentStore(next));
        assertEquals(0,next.storageReconciliations);assertEquals(0,next.removals);
    }
    @Test public void newerGenerationAndOwnerLossCannotPublishLateRegistrationOrReplace() throws Exception {
        final var f=new Fixture();final var t=f.spawn();final long charged=f.store.status().pendingBytes;
        final var newer=f.store.nextGeneration(f.op);assertEquals(f.op.generation+1,newer.generation);
        assertEquals(WorkerPhase.RETIRING,f.disk.worker().phase);assertThrows(IOException.class,()->f.store.registerWorker(t));
        assertThrows(Refused.class,()->f.store.spawnPending(newer,f.source,f.copy,f.output));
        f.store.ownerLost();assertEquals(charged,f.store.status().pendingBytes);
        assertThrows(Refused.class,()->f.store.retireWorker(t));assertEquals(0,f.disk.authentications);assertEquals(0,f.disk.removals);
    }
    @Test public void interruptedV3MigrationNeverDestroysRetainedData() throws Exception {
        for(String point:new String[]{"force","close","rename","directory"}) {
            final var old=new Disk();old.version=CAPPED_SERVICE;final var store=new OwnedContentStore(old);
            final var kept=seal(store,store.operation(),Kind.RAW_PAGE,new byte[]{4,5});store.accountRetainedGroup(kept);
            final var next=old.restart();next.version=WORKER_SERVICE;next.failAt=point;
            assertThrows(OwnedContentStore.Failed.class,()->new OwnedContentStore(next));
            assertEquals(0,next.removals);assertArrayEquals(new byte[]{4,5},next.payloads.get(kept.id).bytes);
            final var state=OwnedContentLedger.restoreBlocked(next.snapshot().state).status();
            assertEquals(2,state.keptBytes);assertEquals(1,state.keptItems);
            assertEquals(point.equals("directory")?WORKER_SERVICE:CAPPED_SERVICE,next.snapshot().version);
        }
    }
    @Test public void freshV3CleanCloseDurablyReleasesNamespaceAndFencesOldTokens() throws Exception {
        emptyCloseReopen(CAPPED_SERVICE);
    }
    @Test public void freshV4CleanCloseDurablyReleasesNamespaceAndFencesOldTokens() throws Exception {
        emptyCloseReopen(WORKER_SERVICE);
    }
    private static void emptyCloseReopen(int version)throws Exception {
        final var disk=new Disk();disk.version=version;final var old=new OwnedContentStore(disk);
        final var oldOp=old.operation();old.cleanClose();assertEquals(1,disk.namespaceReleases);
        assertEquals(version,disk.snapshot().version);assertEquals(4,disk.snapshot().state.flags);
        assertNull(disk.snapshot().state.worker);assertTrue(disk.snapshot().state.actors.isEmpty());
        final var next=new OwnedContentStore(disk);assertEquals(1,disk.namespaceReleases);
        final var live=next.reserve(next.operation(),Kind.RECEIVED_BYTES,4);final byte[] successor=disk.current.clone();
        assertThrows(Refused.class,()->old.reserve(oldOp,Kind.RECEIVED_BYTES,4));
        assertThrows(Refused.class,old::cleanClose);old.cancel(oldOp);old.ownerLost();
        assertArrayEquals(successor,disk.current);assertEquals(1,disk.namespaceReleases);
        next.discard(live);next.cleanup(live);next.cleanClose();assertEquals(2,disk.namespaceReleases);
        assertEquals(4,disk.snapshot().state.flags);
    }
    @Test public void migratedV3RetainedBytesDrainBeforeV4CleanCloseAndReopen() throws Exception {
        final var disk=new Disk();disk.version=CAPPED_SERVICE;final var old=new OwnedContentStore(disk);
        final var op=old.operation();final var kept=seal(old,op,Kind.RAW_PAGE,new byte[]{8,9});
        final var metadata=seal(old,op,Kind.METADATA,new byte[]{10});old.accountRetainedGroup(kept,metadata);
        final var migratedDisk=disk.restart();migratedDisk.version=WORKER_SERVICE;
        final var migrated=new OwnedContentStore(migratedDisk);
        assertEquals(WORKER_CAPACITY,migrated.status().pendingBytes);assertEquals(3,migrated.status().keptBytes);
        assertEquals(1,migrated.status().keptItems);assertArrayEquals(new byte[]{8,9},migratedDisk.payloads.get(kept.id).bytes);
        assertArrayEquals(new byte[]{10},migratedDisk.payloads.get(metadata.id).bytes);
        final byte[] before=migratedDisk.current.clone();assertThrows(Refused.class,migrated::cleanClose);
        assertArrayEquals(before,migratedDisk.current);assertEquals(0,migratedDisk.namespaceReleases);
        final var restored=recoveredTokenForTest(migrated,kept.id);migrated.discard(restored);migrated.cleanup(restored);
        assertTrue(migratedDisk.payloads.isEmpty());assertEquals(0,migrated.status().keptBytes);
        assertEquals(0,migrated.status().keptItems);assertEquals(WORKER_CAPACITY,migrated.status().pendingBytes);
        final var migratedOp=migrated.operation();migrated.cleanClose();assertEquals(1,migratedDisk.namespaceReleases);assertEquals(WORKER_SERVICE,migratedDisk.snapshot().version);
        final var reopened=new OwnedContentStore(migratedDisk);assertFalse(reopened.status().recoveryBlocked);
        assertEquals(WORKER_CAPACITY,reopened.status().pendingBytes);final var nextOp=reopened.operation();
        final byte[] successor=migratedDisk.current.clone();
        assertThrows(Refused.class,()->migrated.reserve(migratedOp,Kind.RECEIVED_BYTES,1));
        migrated.cancel(migratedOp);migrated.ownerLost();
        assertArrayEquals(successor,migratedDisk.current);reopened.cleanClose();assertEquals(2,migratedDisk.namespaceReleases);
    }
    @Test public void pendingRegisteredAndRetiringWorkersRefuseCleanCloseWithoutNamespaceRelease() throws Exception {
        for(final var phase:new WorkerPhase[]{WorkerPhase.SPAWN_PENDING,WorkerPhase.REGISTERED,WorkerPhase.RETIRING}) {
            final var f=new Fixture();final var token=f.spawn();
            if(phase!=WorkerPhase.SPAWN_PENDING)f.store.registerWorker(token);
            if(phase==WorkerPhase.RETIRING)f.store.cancel(f.op);
            final byte[] before=f.disk.current.clone();final long charged=f.store.status().pendingBytes;
            assertThrows(Refused.class,f.store::cleanClose);assertArrayEquals(before,f.disk.current);
            assertEquals(phase,f.disk.worker().phase);assertEquals(charged,f.store.status().pendingBytes);
            assertEquals(0,f.disk.namespaceReleases);assertEquals(0,f.disk.removals);
        }
    }
    @Test public void v4PayloadAndActualReaderScopePreventCleanClose() throws Exception {
        final var disk=new Disk();final var store=new OwnedContentStore(disk);final var op=store.operation();
        final var source=seal(store,op,Kind.SOURCE_RASTER,new byte[]{1,2,3});
        final var reader=store.reader(source,op);assertEquals(1,store.status().scopes);
        final byte[] held=disk.current.clone();assertThrows(Refused.class,store::cleanClose);
        assertArrayEquals(held,disk.current);assertEquals(0,disk.namespaceReleases);
        reader.close();assertEquals(0,store.status().scopes);final byte[] payload=disk.current.clone();
        assertThrows(Refused.class,store::cleanClose);assertArrayEquals(payload,disk.current);
        store.discard(source);store.cleanup(source);store.cleanClose();assertEquals(1,disk.namespaceReleases);
    }
    @Test public void cleanCheckpointFailuresKeepNamespaceAndFenceAllSupportedVersions() throws Exception {
        for(int version:new int[]{CAPPED_SERVICE,WORKER_SERVICE})for(String point:new String[]{"force","close","rename","directory"}) {
            final var disk=new Disk();disk.version=version;final var store=new OwnedContentStore(disk);
            final var op=store.operation();final byte[] before=disk.current.clone();disk.failAt=point;
            assertThrows(OwnedContentStore.Failed.class,store::cleanClose);assertEquals(0,disk.namespaceReleases);
            assertTrue(store.status().recoveryBlocked);assertThrows(Refused.class,()->store.reserve(op,Kind.RECEIVED_BYTES,1));
            assertThrows(Refused.class,store::cleanClose);assertEquals(0,disk.namespaceReleases);
            if("directory".equals(point))assertEquals(4,disk.snapshot().state.flags);
            else assertArrayEquals(before,disk.current);
            assertEquals(capacity(version),store.status().pendingBytes);assertEquals(0,disk.removals);
        }
    }
    @Test public void legacyCleanCloseRefusesWithoutNamespaceReleaseOrDataReset() throws Exception {
        for(int version:new int[]{LEGACY_MAIN,UNCAPPED_SERVICE}) {
            final var disk=new Disk();disk.version=version;final var store=new OwnedContentStore(disk);
            final byte[] before=disk.current.clone();final long charged=store.status().pendingBytes;
            assertThrows(IOException.class,store::cleanClose);assertArrayEquals(before,disk.current);
            assertEquals(charged,store.status().pendingBytes);assertEquals(0,disk.namespaceReleases);assertEquals(0,disk.removals);
        }
    }
    @Test public void successfulCompletionPreservesOperationAndWritesSealsReadsExactOutput() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);
        final long charged=f.store.status().pendingBytes;final long operation=f.op.id,generation=f.op.generation;
        assertThrows(Refused.class,()->f.store.writer(f.output));
        f.disk.workerRetired=true;f.disk.helpersRetired=true;f.store.completeWorker(t);
        assertNull(f.disk.worker());assertEquals(0,f.store.status().externalWorkers);
        assertEquals(charged,f.store.status().pendingBytes);
        final byte[] bytes={9,8,7,6};try(final var writer=f.store.writer(f.output)){writer.write(bytes,0,bytes.length);}
        assertTrue(f.store.usage(f.output).sealed);assertEquals(charged-16,f.store.status().pendingBytes);
        final var reader=f.store.reader(f.output,f.op);assertArrayEquals(bytes,reader.read(0,4));final var receipt=reader.finish();
        assertEquals(f.output.id,receipt.allocationId());assertEquals(operation,receipt.sourceOperation());
        assertEquals(generation,receipt.sourceGeneration());receipt.checkCurrent();assertEquals(0,f.store.status().scopes);
        assertThrows(Refused.class,()->f.store.completeWorker(t));assertEquals(1,f.disk.retirementObservations);
    }
    @Test public void successfulCompletionRequiresWholeTrustedRetirementAndDefaultStillRefuses() throws Exception {
        for(boolean defaultAdapter:new boolean[]{false,true}) {
            final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);final long charged=f.store.status().pendingBytes;
            f.disk.workerRetired=true;f.disk.helpersRetired=defaultAdapter;f.disk.defaultRetirement=defaultAdapter;
            assertThrows(IOException.class,()->f.store.completeWorker(t));assertEquals(WorkerPhase.REGISTERED,f.disk.worker().phase);
            assertFalse(f.store.status().ownerLost);assertEquals(1,f.store.status().externalWorkers);assertEquals(charged,f.store.status().pendingBytes);
            assertThrows(Refused.class,()->f.store.writer(f.output));assertEquals(1,f.disk.payloadCreates);assertEquals(0,f.disk.removals);
        }
    }
    @Test public void pendingForeignCancelledAndOwnerLostCompletionRefuseBeforeProof() throws Exception {
        final var f=new Fixture();final var other=new Fixture();final var t=f.spawn();other.spawn();
        assertThrows(Refused.class,()->f.store.completeWorker(t));assertThrows(Refused.class,()->other.store.completeWorker(t));
        assertEquals(0,f.disk.retirementObservations);assertEquals(0,other.disk.retirementObservations);
        f.store.registerWorker(t);f.store.cancel(f.op);assertThrows(Refused.class,()->f.store.completeWorker(t));
        assertEquals(0,f.disk.retirementObservations);assertEquals(WorkerPhase.RETIRING,f.disk.worker().phase);
        other.store.ownerLost();assertThrows(Refused.class,()->other.store.completeWorker(t));assertEquals(0,other.disk.retirementObservations);
    }
    @Test public void completionRefusesHeldExactSourceReaderUntilSuccessfulClose() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);f.disk.workerRetired=true;f.disk.helpersRetired=true;
        final var reader=f.store.reader(f.source,f.op);assertArrayEquals(new byte[]{1,2,3},reader.read(0,3));
        assertThrows(Refused.class,()->f.store.completeWorker(t));assertEquals(0,f.disk.retirementObservations);
        reader.finish();f.store.completeWorker(t);assertEquals(0,f.store.status().externalWorkers);
    }
    @Test public void cancelAndOwnerLossCanFinishDuringHeldProofAndWinCompletion() throws Exception {
        for(boolean loseOwner:new boolean[]{false,true}) {
            final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);f.disk.workerRetired=true;f.disk.helpersRetired=true;
            final long charged=f.store.status().pendingBytes;final var entered=new java.util.concurrent.CountDownLatch(1);
            final var release=new java.util.concurrent.CountDownLatch(1);final var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
            f.disk.beforeRetirement=()->{entered.countDown();waitForProofRelease(release);};
            try {
                final var completion=pool.submit(()->{f.store.completeWorker(t);return null;});
                assertTrue(entered.await(3,java.util.concurrent.TimeUnit.SECONDS));
                final var invalidation=pool.submit(()->{if(loseOwner)f.store.ownerLost();else f.store.cancel(f.op);});
                invalidation.get(2,java.util.concurrent.TimeUnit.SECONDS);release.countDown();
                final var rejected=assertThrows(java.util.concurrent.ExecutionException.class,()->completion.get(3,java.util.concurrent.TimeUnit.SECONDS));
                assertTrue(rejected.getCause() instanceof Refused);assertEquals(charged,f.store.status().pendingBytes);
                assertEquals(1,f.store.status().externalWorkers);assertEquals(loseOwner?WorkerPhase.REGISTERED:WorkerPhase.RETIRING,f.disk.worker().phase);
                assertThrows(Refused.class,()->f.store.writer(f.output));assertEquals(1,f.disk.payloadCreates);
            } finally {release.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(5,java.util.concurrent.TimeUnit.SECONDS));}
        }
    }
    @Test public void competingProofsCannotRemoveOrCompleteAReplacementWorker() throws Exception {
        final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);f.disk.workerRetired=true;f.disk.helpersRetired=true;
        final var firstEntered=new java.util.concurrent.CountDownLatch(1);final var secondEntered=new java.util.concurrent.CountDownLatch(1);
        final var firstRelease=new java.util.concurrent.CountDownLatch(1);final var secondRelease=new java.util.concurrent.CountDownLatch(1);
        final var observations=new java.util.concurrent.atomic.AtomicInteger();final var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        f.disk.beforeRetirement=()->{if(observations.incrementAndGet()==1){firstEntered.countDown();waitForProofRelease(firstRelease);}
            else {secondEntered.countDown();waitForProofRelease(secondRelease);}};
        try {
            final var first=pool.submit(()->{f.store.completeWorker(t);return null;});assertTrue(firstEntered.await(2,java.util.concurrent.TimeUnit.SECONDS));
            final var second=pool.submit(()->{f.store.completeWorker(t);return null;});assertTrue(secondEntered.await(2,java.util.concurrent.TimeUnit.SECONDS));
            firstRelease.countDown();first.get(2,java.util.concurrent.TimeUnit.SECONDS);assertNull(f.disk.worker());
            final var replacement=f.spawn();assertEquals(WorkerPhase.SPAWN_PENDING,f.disk.worker().phase);final byte[] pinned=f.disk.current.clone();
            secondRelease.countDown();final var rejected=assertThrows(java.util.concurrent.ExecutionException.class,()->second.get(2,java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(rejected.getCause() instanceof Refused);assertArrayEquals(pinned,f.disk.current);
            assertThrows(Refused.class,()->f.store.completeWorker(t));assertThrows(Refused.class,()->f.store.completeWorker(replacement));
            assertArrayEquals(pinned,f.disk.current);assertEquals(2,observations.get());
        } finally {firstRelease.countDown();secondRelease.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(5,java.util.concurrent.TimeUnit.SECONDS));}
    }
    @Test public void everyCompletionCheckpointFailureKeepsPinsChargesAndNoOutputAuthority() throws Exception {
        for(String point:new String[]{"create","write","force","close","rename","directory"}) {
            final var f=new Fixture();final var t=f.spawn();f.store.registerWorker(t);f.disk.workerRetired=true;f.disk.helpersRetired=true;
            final long charged=f.store.status().pendingBytes;final byte[] before=f.disk.current.clone();
            if(point.equals("create"))f.disk.failCommit=true;else f.disk.failAt=point;
            assertThrows(OwnedContentStore.Failed.class,()->f.store.completeWorker(t));
            assertTrue(f.store.status().recoveryBlocked);assertTrue(f.store.status().ownerLost);assertEquals(1,f.store.status().externalWorkers);
            assertEquals(charged,f.store.status().pendingBytes);assertThrows(Refused.class,()->f.store.writer(f.output));
            assertThrows(Refused.class,()->f.store.cleanup(f.source));assertEquals(1,f.disk.payloadCreates);assertEquals(0,f.disk.removals);
            if(point.equals("directory"))assertNull(f.disk.worker());else assertArrayEquals(before,f.disk.current);
        }
    }
    @Test public void preRenameUncertainCompletionReopenRequiresProofAndCannotResurrectOutputReceipt() throws Exception {
        final var f=new Fixture();final var sourceReader=f.store.reader(f.source,f.op);
        sourceReader.read(0,3);final var receipt=sourceReader.finish();final var t=f.spawn();f.store.registerWorker(t);
        f.disk.workerRetired=true;f.disk.helpersRetired=true;f.disk.failAt="rename";
        assertThrows(OwnedContentStore.Failed.class,()->f.store.completeWorker(t));assertEquals(WorkerPhase.REGISTERED,f.disk.worker().phase);
        f.store.cancel(f.op);assertThrows(Refused.class,()->f.store.completeWorker(t));
        final var next=f.disk.restart();final byte[] old=next.current.clone();assertThrows(IOException.class,()->new OwnedContentStore(next));
        assertArrayEquals(old,next.current);assertEquals(0,next.storageReconciliations);assertEquals(0,next.removals);
        next.workerRetired=true;next.helpersRetired=true;final var restored=new OwnedContentStore(next);
        assertEquals(WORKER_CAPACITY,restored.status().pendingBytes);assertTrue(next.payloads.isEmpty());
        assertThrows(Refused.class,receipt::checkCurrent);assertThrows(Refused.class,()->restored.writer(f.output));
        assertThrows(Refused.class,()->restored.reader(f.source,f.op));assertThrows(Refused.class,()->restored.completeWorker(t));
    }
    @Test public void postRenameUncertainCompletionReopenHasNoUsableOldOutputOrReceipt() throws Exception {
        final var f=new Fixture();final var sourceReader=f.store.reader(f.source,f.op);
        sourceReader.read(0,3);final var receipt=sourceReader.finish();final var t=f.spawn();f.store.registerWorker(t);
        f.disk.workerRetired=true;f.disk.helpersRetired=true;f.disk.failAt="directory";
        assertThrows(OwnedContentStore.Failed.class,()->f.store.completeWorker(t));assertNull(f.disk.worker());
        assertEquals(1,f.store.status().externalWorkers);f.store.cancel(f.op);assertThrows(Refused.class,()->f.store.completeWorker(t));
        final var next=f.disk.restart();final var restored=new OwnedContentStore(next);
        assertEquals(0,next.retirementObservations);assertEquals(1,next.storageReconciliations);
        assertEquals(WORKER_CAPACITY,restored.status().pendingBytes);assertTrue(next.payloads.isEmpty());
        assertThrows(Refused.class,receipt::checkCurrent);assertThrows(Refused.class,()->f.store.writer(f.output));
        assertThrows(Refused.class,()->restored.writer(f.output));assertThrows(Refused.class,()->restored.reader(f.source,f.op));
        assertThrows(Refused.class,()->restored.completeWorker(t));
    }
    @Test public void cancellationAfterSuccessfulRemovalStillPreventsWriteAndSurvivesReopen() throws Exception {
        final var f=new Fixture();final var sourceReader=f.store.reader(f.source,f.op);sourceReader.read(0,3);final var receipt=sourceReader.finish();
        final var t=f.spawn();f.store.registerWorker(t);f.disk.workerRetired=true;f.disk.helpersRetired=true;f.store.completeWorker(t);
        final long charged=f.store.status().pendingBytes;f.store.cancel(f.op);assertTrue(f.disk.snapshot().state.entries.stream().filter(e->e.id==f.source.id).allMatch(e->(e.flags&128)!=0));
        assertThrows(Refused.class,()->f.store.writer(f.output));assertThrows(Refused.class,receipt::checkCurrent);
        assertEquals(charged,f.store.status().pendingBytes);assertEquals(1,f.disk.payloadCreates);
        final var next=f.disk.restart();final var restored=new OwnedContentStore(next);
        assertTrue(next.payloads.isEmpty());assertEquals(WORKER_CAPACITY,restored.status().pendingBytes);
        assertThrows(Refused.class,()->restored.writer(f.output));assertThrows(Refused.class,receipt::checkCurrent);
    }
    private static void waitForProofRelease(java.util.concurrent.CountDownLatch release) {
        try {assertTrue("Finite modeled proof release",release.await(5,java.util.concurrent.TimeUnit.SECONDS));}
        catch(InterruptedException failure){Thread.currentThread().interrupt();throw new AssertionError(failure);}
    }
    /** Existing store intentionally exposes no recovered-content lookup/publication API. */
    private static Allocation recoveredTokenForTest(OwnedContentStore store,long id)throws Exception {
        final var field=OwnedContentStore.class.getDeclaredField("ledger");field.setAccessible(true);
        for(final var a:((OwnedContentLedger)field.get(store)).ownedAllocations())if(a.id==id)return a;
        throw new AssertionError("Missing retained test allocation");
    }
    @Test public void transferAdmissionChargesOriginalJavaAndSharedNativeArenaInOneCheckpoint() throws Exception {
        final var f = new TransferFixture((int) ITEM_LIMIT, false);
        final long sequence = f.disk.snapshot().sequence;
        final var lease = f.reserve(); final var w = f.disk.worker();
        assertEquals(TRANSFER_CAPACITY + 3 * ITEM_LIMIT + TRANSFER_WORKING_BYTES, f.store.status().pendingBytes);
        assertEquals(ITEM_LIMIT, f.store.usage(lease.nativeCopy).chargedBytes);
        assertEquals(ITEM_LIMIT + TRANSFER_WORKING_BYTES, f.store.usage(lease.javaScratch).chargedBytes);
        assertEquals(sequence + 1, f.disk.snapshot().sequence);
        assertEquals(WorkerKind.TRANSFER, w.kind); assertEquals(WorkerPhase.SPAWN_PENDING, w.phase);
        assertEquals(f.source.id, w.source); assertEquals(f.action.id, w.operation);
        assertNotEquals(f.origin.id, w.operation); assertEquals(0, f.disk.authentications);
        assertEquals(1, f.disk.payloadCreates); assertEquals(0, f.store.status().scopes);
        assertArrayEquals(f.disk.current, encode(decode(f.disk.current)));
    }
    @Test public void transferExactCommonCapAdmitsButOneByteLessRoomLeavesNoPartialReservation() throws Exception {
        for (boolean shortage : new boolean[]{false, true}) {
            final var f = new TransferFixture(3, false);
            final long needed = 6 + TRANSFER_WORKING_BYTES;
            f.store.reserve(f.store.operation(), Kind.METADATA,
                    PENDING_LIMIT - f.store.status().pendingBytes - needed + (shortage ? 1 : 0));
            final byte[] before = f.disk.current.clone(); final int allocations = f.store.status().allocations;
            if (shortage) {
                final var failure = assertThrows(Refused.class, f::reserve); assertEquals(Reason.LIMIT, failure.reason);
                assertArrayEquals(before, f.disk.current); assertEquals(allocations, f.store.status().allocations);
                assertNull(f.disk.worker()); assertEquals(0, f.disk.authentications);
            } else { f.reserve(); assertEquals(PENDING_LIMIT, f.store.status().pendingBytes); }
        }
    }
    @Test public void transferWorkspaceAndVersionRefuseBeforeAnyReservationOrAuthentication() throws Exception {
        for (long capability : new long[]{-1, 0, TRANSFER_WORKING_BYTES + 1}) {
            final var f = new TransferFixture(3, false); f.disk.transferWorkspaceCeiling = capability;
            final byte[] before = f.disk.current.clone(); final long charged = f.store.status().pendingBytes;
            assertThrows(IOException.class, f::reserve); assertArrayEquals(before, f.disk.current);
            assertEquals(charged, f.store.status().pendingBytes); assertNull(f.disk.worker());
            assertEquals(0, f.disk.authentications);
        }
        final var old = new Fixture(); final byte[] before = old.disk.current.clone();
        assertThrows(IOException.class, () -> old.store.reserveTransfer(old.store.operation(), old.source));
        assertArrayEquals(before, old.disk.current);
    }
    @Test public void transferEmptySourceSentinelAndKeptOriginalAreAccountedWithoutDoubleCounting() throws Exception {
        for (boolean kept : new boolean[]{false, true}) {
            final var f = new TransferFixture(0, kept); final var lease = f.reserve();
            assertEquals(0, f.disk.worker().length); assertEquals(1, f.store.usage(lease.nativeCopy).chargedBytes);
            assertEquals(1 + TRANSFER_WORKING_BYTES, f.store.usage(lease.javaScratch).chargedBytes);
            assertEquals(TRANSFER_CAPACITY + 2 + TRANSFER_WORKING_BYTES, f.store.status().pendingBytes);
            assertEquals(kept ? 1 : 0, f.store.status().keptItems);
            assertArrayEquals(f.disk.current, encode(decode(f.disk.current)));
        }
    }
    @Test public void transferCancelRetainsCopiesAndPreservesOriginalButSourceCancelFencesSeparateAction() throws Exception {
        for (boolean cancelSource : new boolean[]{false, true}) {
            final var f = new TransferFixture(3, false); final var lease = f.reserve();
            final long charged = f.store.status().pendingBytes;
            f.store.cancel(cancelSource ? f.origin : f.action);
            assertEquals(WorkerPhase.RETIRING, f.disk.worker().phase);
            assertEquals(cancelSource, f.store.usage(f.source).tombstone);
            assertTrue(f.store.usage(lease.nativeCopy).tombstone); assertTrue(f.store.usage(lease.javaScratch).tombstone);
            assertEquals(charged, f.store.status().pendingBytes);
            assertThrows(Refused.class, () -> f.store.cleanup(lease.nativeCopy));
            assertThrows(Refused.class, () -> f.store.cleanup(lease.javaScratch));
            assertThrows(IOException.class, () -> f.store.registerWorker(lease.worker));
            assertArrayEquals(f.disk.current, encode(decode(f.disk.current)));
        }
        final var kept = new TransferFixture(3, true); kept.reserve(); kept.store.discard(kept.source);
        assertEquals(WorkerPhase.RETIRING, kept.disk.worker().phase);
        assertTrue(kept.store.usage(kept.source).tombstone); assertEquals(3, kept.store.status().keptBytes);
    }
    @Test public void transferReaderCloseAndWorkerDeathAloneDoNotReleaseCopies() throws Exception {
        final var f = new TransferFixture(3, false); final var lease = f.reserve(); f.store.registerWorker(lease.worker);
        try (final var reader = f.store.reader(f.source, f.action)) {
            assertEquals(3, reader.readFullyInto(0, new byte[3], 0, 3)); reader.finish();
        }
        final long charged = f.store.status().pendingBytes; f.disk.workerRetired = true;
        assertThrows(IOException.class, () -> f.store.completeWorker(lease.worker));
        assertEquals(charged, f.store.status().pendingBytes); assertNotNull(f.disk.worker());
        f.disk.helpersRetired = true; f.store.completeWorker(lease.worker);
        assertNull(f.disk.worker()); assertEquals(charged, f.store.status().pendingBytes);
        f.store.discard(lease.nativeCopy); f.store.cleanup(lease.nativeCopy);
        f.store.discard(lease.javaScratch); f.store.cleanup(lease.javaScratch);
        assertEquals(TRANSFER_CAPACITY + 3, f.store.status().pendingBytes);
        assertArrayEquals(new byte[]{1, 2, 3}, f.disk.payloads.get(f.source.id).bytes);
    }
    @Test public void transferUnknownReadCloseAndParentLossKeepExactReservations() throws Exception {
        for (boolean failedClose : new boolean[]{false, true}) {
            final var f = new TransferFixture(3, false); final var lease = f.reserve(); f.store.registerWorker(lease.worker);
            final long charged = f.store.status().pendingBytes;
            if (failedClose) {
                final var reader = f.store.reader(f.source, f.action); f.disk.failReadClose = true;
                assertThrows(IOException.class, reader::close); assertEquals(1, f.store.status().scopes);
            } else {
                final var original = f.disk.worker(); f.store.ownerLost(); final var fenced = f.disk.worker();
                assertEquals(WorkerPhase.RETIRING, fenced.phase); assertTrue(fenced.cancelled);
                assertEquals(original.id, fenced.id); assertEquals(original.source, fenced.source);
                assertEquals(original.copy, fenced.copy); assertEquals(original.output, fenced.output);
                assertEquals(original.job, fenced.job); assertEquals(original.boot, fenced.boot);
                assertEquals(original.incarnation, fenced.incarnation); assertEquals(original.pid, fenced.pid);
                assertEquals(original.startTicks, fenced.startTicks); assertArrayEquals(original.digest(), fenced.digest());
                final var next = f.disk.restart(); final byte[] durable = next.current.clone();
                assertThrows(IOException.class, () -> new OwnedContentStore(next)); assertArrayEquals(durable, next.current);
                assertEquals(0, next.storageReconciliations); assertEquals(0, next.removals);
            }
            assertEquals(charged, f.store.status().pendingBytes); assertTrue(f.store.status().recoveryBlocked);
            assertThrows(Refused.class, () -> f.store.retireWorker(lease.worker));
            assertThrows(Refused.class, () -> f.store.cleanup(lease.nativeCopy));
            final var blocked = OwnedContentLedger.restoreBlocked(f.disk.snapshot().state);
            assertEquals(charged, blocked.status().pendingBytes); assertEquals(1, blocked.status().externalWorkers);
        }
    }
    @Test public void transferCheckpointFailuresNeverReturnGrantAndRetainConservativeFullCharge() throws Exception {
        for (String point : new String[]{"force", "close", "rename", "directory"}) {
            final var f = new TransferFixture(3, false); final long before = f.store.status().pendingBytes;
            f.disk.failAt = point; assertThrows(OwnedContentStore.Failed.class, f::reserve);
            assertEquals(before + 6 + TRANSFER_WORKING_BYTES, f.store.status().pendingBytes);
            assertTrue(f.store.status().recoveryBlocked); assertEquals(0, f.disk.authentications);
            assertEquals(1, f.disk.payloadCreates); assertThrows(Refused.class, f::reserve);
            assertEquals(point.equals("directory"), f.disk.worker() != null);
        }
    }
    @Test public void transferTypedJournalRefusesMalformedPurposeLengthPinsAndOldVersionPromotion() throws Exception {
        final var f = new TransferFixture(3, false); f.reserve(); final var g = f.disk.snapshot(); final var w = g.state.worker;
        for (int bad = 0; bad < 7; bad++) {
            final byte[] digest = w.digest(); if (bad == 4) digest[0] ^= 1;
            final var broken = new Worker(bad == 0 ? WorkerKind.RASTER : WorkerKind.TRANSFER,
                    w.id, bad == 1 ? f.origin.id : w.operation, w.generation,
                    w.source, bad == 2 ? w.source : w.copy, w.output, bad == 3 ? w.length + 1 : w.length,
                    digest, w.phase, false, w.job, w.incarnation, bad == 5 ? UUID.randomUUID() : w.boot,
                    bad == 6 ? g.kernel.pid : w.pid, w.startTicks);
            assertThrows(IOException.class, () -> encode(withWorker(g, broken)));
        }
        assertThrows(IOException.class, () -> encode(new Generation(WORKER_SERVICE, g.owner, g.process,
                g.kernel, g.sequence, g.state)));
        final byte[] badTag = encode(g);
        final int offset = WORKER_HEADER_BYTES + g.state.entries.size() * ENTRY_BYTES + g.state.actors.size() * ACTOR_BYTES;
        java.nio.ByteBuffer.wrap(badTag).putInt(offset, 9);
        final int end = badTag.length - DIGEST_BYTES;
        System.arraycopy(sha256().digest(Arrays.copyOf(badTag, end)), 0, badTag, end, DIGEST_BYTES);
        assertThrows(IOException.class, () -> decode(badTag));
        assertEquals(WORKER_CAPACITY + 8, TRANSFER_CAPACITY);
    }
    @Test public void transferEveryUnprovedExternalPhaseRefusesPureRecoveryAndRestart() throws Exception {
        final var f = new TransferFixture(3, false); final var lease = f.reserve(); final var g = f.disk.snapshot();
        for (final var phase : WorkerPhase.values()) {
            final boolean known = phase != WorkerPhase.SPAWN_PENDING;
            final var w = g.state.worker.change(phase, phase == WorkerPhase.RETIRING || phase == WorkerPhase.RETIRED,
                    known ? UUID.randomUUID() : new UUID(0, 0), known ? 300 : 0, known ? 400 : 0);
            final var candidate = transferPhase(g, w); encode(candidate);
            assertThrows(IOException.class, () -> OwnedContentRecovery.plan(candidate, new HashMap<>()));
        }
        final var next = f.disk.restart(); final byte[] before = next.current.clone();
        assertThrows(IOException.class, () -> new OwnedContentStore(next)); assertArrayEquals(before, next.current);
        assertEquals(0, next.storageReconciliations); assertEquals(0, next.removals);
        f.store.registerWorker(lease.worker); f.disk.workerRetired = true;
        assertThrows(IOException.class, () -> f.store.retireWorker(lease.worker));
        assertEquals(1, f.store.status().externalWorkers);
    }
    @Test public void transferProvenRetirementAndNoWorkerV5RecoveryPreserveKeptSource() throws Exception {
        for (boolean external : new boolean[]{false, true}) {
            final var f = new TransferFixture(3, true); if (external) f.reserve();
            final var next = f.disk.restart(); next.boot = UUID.randomUUID();
            final var restored = new OwnedContentStore(next);
            assertEquals(TRANSFER_CAPACITY, restored.status().pendingBytes);
            assertEquals(3, restored.status().keptBytes); assertEquals(1, restored.status().keptItems);
            assertNull(next.worker()); assertEquals(external ? 1 : 0, next.retirementObservations);
            assertArrayEquals(new byte[]{1, 2, 3}, next.payloads.get(f.source.id).bytes);
        }
    }
    @Test public void oldCappedAndRasterJournalsRoundTripAndMigrateWithoutChangingRasterLimit() throws Exception {
        for (int oldVersion : new int[]{CAPPED_SERVICE, WORKER_SERVICE}) {
            final var d = new Disk(); d.version = oldVersion; final var s = new OwnedContentStore(d);
            final var kept = seal(s, s.operation(), Kind.RAW_PAGE, new byte[]{7, 8}); s.accountRetainedGroup(kept);
            assertArrayEquals(d.current, encode(decode(d.current)));
            final var next = d.restart(); next.version = TRANSFER_SERVICE; final var migrated = new OwnedContentStore(next);
            assertEquals(TRANSFER_SERVICE, next.snapshot().version); assertEquals(2, migrated.status().keptBytes);
            assertEquals(TRANSFER_CAPACITY, migrated.status().pendingBytes); assertEquals(0, next.retirementObservations);
        }
        final var d = new Disk(); d.version = TRANSFER_SERVICE; final var s = new OwnedContentStore(d); final var op = s.operation();
        final var raster = seal(s, op, Kind.SOURCE_RASTER, new byte[(4 << 20) + 1]);
        final var copy = s.reserve(op, Kind.DECODED_PART, (4 << 20) + 1); final var output = s.reserve(op, Kind.DERIVATIVE, 1);
        final byte[] before = d.current.clone(); assertThrows(Refused.class, () -> s.spawnPending(op, raster, copy, output));
        assertArrayEquals(before, d.current); assertNull(d.worker());
        assertThrows(Refused.class, () -> s.reserve(op, Kind.TRANSFER_SCRATCH, 1));
    }
    @Test public void transferDurableRetiredRecordStillNeedsExactTrustedRestartProof() throws Exception {
        final var f = new TransferFixture(3, true); final var lease = f.reserve(); f.store.registerWorker(lease.worker);
        f.disk.workerRetired = true; f.disk.helpersRetired = true; f.disk.failWorkerRemoval = true;
        assertThrows(OwnedContentStore.Failed.class, () -> f.store.retireWorker(lease.worker));
        assertEquals(WorkerPhase.RETIRED, f.disk.worker().phase);
        final var unknown = f.disk.restart(); final byte[] before = unknown.current.clone();
        assertThrows(IOException.class, () -> new OwnedContentStore(unknown)); assertArrayEquals(before, unknown.current);
        final var proven = f.disk.restart(); proven.workerRetired = true; proven.helpersRetired = true;
        final var restored = new OwnedContentStore(proven);
        assertEquals(1, proven.retirementObservations); assertEquals(TRANSFER_CAPACITY, restored.status().pendingBytes);
        assertEquals(3, restored.status().keptBytes); assertNull(proven.worker());
    }
    @Test public void transferAndRasterShareOneWorkerSlotAndTransferCannotLookupRasterEndpoint() throws Exception {
        final var f = new TransferFixture(3, false); final var lease = f.reserve();
        final byte[] before = f.disk.current.clone(); assertThrows(Refused.class, f::reserve);
        assertArrayEquals(before, f.disk.current); f.store.registerWorker(lease.worker);
        assertThrows(IOException.class, () -> f.store.rasterWorker(lease.worker));
        final var d = new Disk(); d.version = TRANSFER_SERVICE; d.transferWorkspaceCeiling = TRANSFER_WORKING_BYTES;
        final var store = new OwnedContentStore(d); final var op = store.operation();
        final var raster = seal(store, op, Kind.SOURCE_RASTER, new byte[]{1, 2, 3});
        final var copy = store.reserve(op, Kind.DECODED_PART, 3); final var output = store.reserve(op, Kind.DERIVATIVE, 1);
        store.spawnPending(op, raster, copy, output); assertEquals(WorkerKind.RASTER, d.worker().kind);
        assertArrayEquals(d.current, encode(decode(d.current)));
        final var raw = seal(store, store.operation(), Kind.RAW_PAGE, new byte[]{4});
        final var action = store.operation(); final byte[] occupied = d.current.clone();
        assertThrows(Refused.class, () -> store.reserveTransfer(action, raw)); assertArrayEquals(occupied, d.current);
    }
    @Test public void transferDeletingMetadataOrDerivativeSiblingFencesPinnedKeptRootBeforeCheckpoint() throws Exception {
        for (final var kind : new Kind[]{Kind.METADATA, Kind.DERIVATIVE})
            for (boolean registered : new boolean[]{false, true}) {
                final var disk = new Disk(); disk.version = TRANSFER_SERVICE;
                disk.transferWorkspaceCeiling = TRANSFER_WORKING_BYTES; final var store = new OwnedContentStore(disk);
                final var origin = store.operation(); final var source = seal(store, origin, Kind.RAW_PAGE, new byte[]{1, 2, 3});
                final var metadata = seal(store, origin, Kind.METADATA, new byte[]{4});
                final var derivative = seal(store, origin, Kind.DERIVATIVE, new byte[]{5, 6});
                store.accountRetainedGroup(source, metadata, derivative);
                final var lease = store.reserveTransfer(store.operation(), source);
                if (registered) store.registerWorker(lease.worker);
                final var original = disk.worker(); final long pending = store.status().pendingBytes, kept = store.status().keptBytes;
                final var sibling = kind == Kind.METADATA ? metadata : derivative; store.discard(sibling);
                final var fenced = disk.worker(); assertEquals(WorkerPhase.RETIRING, fenced.phase); assertTrue(fenced.cancelled);
                assertEquals(original.id, fenced.id); assertEquals(original.source, fenced.source);
                assertEquals(original.copy, fenced.copy); assertEquals(original.output, fenced.output);
                assertEquals(original.job, fenced.job); assertEquals(original.boot, fenced.boot);
                assertEquals(original.incarnation, fenced.incarnation); assertEquals(original.pid, fenced.pid);
                assertEquals(original.startTicks, fenced.startTicks); assertArrayEquals(original.digest(), fenced.digest());
                for (final var member : new Allocation[]{source, metadata, derivative, lease.nativeCopy, lease.javaScratch})
                    assertTrue(store.usage(member).tombstone);
                assertEquals(pending, store.status().pendingBytes); assertEquals(kept, store.status().keptBytes);
                assertFalse(store.status().recoveryBlocked); assertEquals(1, store.status().externalWorkers);
                assertEquals(0, store.status().scopes); assertArrayEquals(disk.current, encode(decode(disk.current)));
                final byte[] durable = disk.current.clone();
                assertEquals(Reason.BUSY, assertThrows(Refused.class, () -> store.cleanup(sibling)).reason);
                assertEquals(Reason.BUSY, assertThrows(Refused.class, () -> store.cleanup(lease.nativeCopy)).reason);
                assertArrayEquals(durable, disk.current); assertEquals(0, disk.removals); assertEquals(0, disk.namespaceReleases);
            }
    }
    @Test public void freshV5CleanCloseDurablyReleasesNamespaceAndFencesOldTokens() throws Exception {
        emptyCloseReopen(TRANSFER_SERVICE);
    }
    @Test public void cleanV5CheckpointFailuresKeepNamespaceAndFullCharge() throws Exception {
        for (String point : new String[]{"force", "close", "rename", "directory"}) {
            final var disk = new Disk(); disk.version = TRANSFER_SERVICE; final var store = new OwnedContentStore(disk);
            final var op = store.operation(); final byte[] before = disk.current.clone(); disk.failAt = point;
            assertThrows(OwnedContentStore.Failed.class, store::cleanClose); assertEquals(0, disk.namespaceReleases);
            assertTrue(store.status().recoveryBlocked); assertThrows(Refused.class, () -> store.reserve(op, Kind.RECEIVED_BYTES, 1));
            assertThrows(Refused.class, store::cleanClose); assertEquals(0, disk.namespaceReleases);
            if (point.equals("directory")) assertEquals(4, disk.snapshot().state.flags); else assertArrayEquals(before, disk.current);
            assertEquals(TRANSFER_CAPACITY, store.status().pendingBytes); assertEquals(0, disk.removals);
        }
    }
    @Test public void activeV5TransferPhasesRefuseCleanCloseWithoutNamespaceRelease() throws Exception {
        for (final var phase : new WorkerPhase[]{WorkerPhase.SPAWN_PENDING, WorkerPhase.REGISTERED, WorkerPhase.RETIRING}) {
            final var f = new TransferFixture(3, false); final var lease = f.reserve();
            if (phase != WorkerPhase.SPAWN_PENDING) f.store.registerWorker(lease.worker);
            if (phase == WorkerPhase.RETIRING) f.store.cancel(f.action);
            final byte[] before = f.disk.current.clone(); final long charged = f.store.status().pendingBytes;
            assertThrows(Refused.class, f.store::cleanClose); assertArrayEquals(before, f.disk.current);
            assertEquals(phase, f.disk.worker().phase); assertEquals(charged, f.store.status().pendingBytes);
            assertEquals(0, f.disk.namespaceReleases); assertEquals(0, f.disk.removals);
        }
    }
    @Test public void provenModeledV5TransferDrainAllowsTerminalCloseAndReopenOnlyAfterCleanup() throws Exception {
        final var f = new TransferFixture(3, false); final var lease = f.reserve(); f.store.registerWorker(lease.worker);
        f.disk.workerRetired = true; f.disk.helpersRetired = true; f.store.retireWorker(lease.worker);
        assertThrows(Refused.class, f.store::cleanClose); assertEquals(0, f.disk.namespaceReleases);
        f.store.cleanup(lease.nativeCopy); f.store.cleanup(lease.javaScratch);
        assertThrows(Refused.class, f.store::cleanClose); assertEquals(0, f.disk.namespaceReleases);
        f.store.discard(f.source); f.store.cleanup(f.source); assertTrue(f.disk.payloads.isEmpty());
        assertEquals(TRANSFER_CAPACITY, f.store.status().pendingBytes); f.store.cleanClose();
        assertEquals(1, f.disk.namespaceReleases); assertEquals(4, f.disk.snapshot().state.flags);
        final var reopened = new OwnedContentStore(f.disk); assertFalse(reopened.status().recoveryBlocked);
        assertEquals(TRANSFER_CAPACITY, reopened.status().pendingBytes); reopened.cleanClose();
        assertEquals(2, f.disk.namespaceReleases);
    }
    private static Generation transferPhase(Generation g, Worker w) {
        final var changed = withWorker(g, w); final var entries = new ArrayList<Entry>();
        for (final var e : changed.state.entries) entries.add(new Entry(e.id, e.operation, e.generation, e.kind,
                e.operation == w.operation && w.cancelled ? e.flags | 8 : e.flags,
                e.charged, e.actual, e.group, e.device, e.inode, e.digest, e.pendingMaximum));
        return new Generation(g.version, g.owner, g.process, g.kernel, g.sequence,
                new State(g.state.nextIdentity, g.state.flags, entries, g.state.actors, w));
    }
    private static final class TransferFixture {
        final Disk disk = new Disk(); final OwnedContentStore store; final Operation origin, action; final Allocation source;
        TransferFixture(int length, boolean kept) throws Exception {
            disk.version = TRANSFER_SERVICE; disk.transferWorkspaceCeiling = TRANSFER_WORKING_BYTES;
            store = new OwnedContentStore(disk); origin = store.operation();
            final var bytes = new byte[length]; for (int i = 0; i < length; i++) bytes[i] = (byte) (i + 1);
            source = seal(store, origin, Kind.RAW_PAGE, bytes); if (kept) store.accountRetainedGroup(source);
            action = store.operation();
        }
        TransferReservation reserve() throws IOException { return store.reserveTransfer(action, source); }
    }
    private static Generation withWorker(Generation g,Worker w){
        final var entries=new ArrayList<Entry>();
        for(final var e:g.state.entries)entries.add(new Entry(e.id,e.operation,e.generation,e.kind,
                e.operation==w.operation&&w.cancelled?e.flags|128:e.flags,e.charged,e.actual,e.group,e.device,e.inode,e.digest,e.pendingMaximum));
        return new Generation(g.version,g.owner,g.process,g.kernel,g.sequence,
                new State(g.state.nextIdentity,g.state.flags,entries,g.state.actors,w));
    }
    private static Allocation seal(OwnedContentStore s,Operation op,Kind kind,byte[] bytes)throws Exception {
        final var a=s.reserve(op,kind,Math.max(1,bytes.length));try(final var w=s.writer(a)){w.write(bytes,0,bytes.length);}return a;
    }
    private static final class Fixture {
        final Disk disk=new Disk();final OwnedContentStore store;final Operation op;final Allocation source,copy,output;
        Fixture()throws Exception {store=new OwnedContentStore(disk);op=store.operation();source=seal(store,op,Kind.SOURCE_RASTER,new byte[]{1,2,3});
            copy=store.reserve(op,Kind.DECODED_PART,10);output=store.reserve(op,Kind.DERIVATIVE,20);}
        WorkerToken spawn(){return store.spawnPending(op,source,copy,output);}
    }
    private static final class Node {long inode;byte[] bytes=new byte[0];int handles;Node(long inode){this.inode=inode;}}
    private static final class Disk implements OwnedContentStore.Files {
        int namespaceReleases;
        int version=WORKER_SERVICE,authentications,retirementObservations,storageReconciliations,removals,payloadCreates,wrongIdentity;
        UUID boot=UUID.randomUUID();long pid=100,inode=10;byte[] current;Node next;
        boolean failReadClose; long transferWorkspaceCeiling = -1;
        boolean failCommit,failAuthentication,workerRetired,helpersRetired,failWorkerRemoval,defaultAuthentication,defaultRetirement;WorkerPhase failPhase;String failAt;
        final HashMap<Long,Node> payloads=new HashMap<>();final ArrayList<WorkerPhase> committedPhases=new ArrayList<>();
        Runnable beforeAuthentication=()->{};Runnable beforeRetirement=()->{};
        Worker worker(){try{return snapshot().state.worker;}catch(IOException e){throw new AssertionError(e);}}
        Generation snapshot()throws IOException{return decode(current);}
        Disk restart(){final var d=new Disk();d.version=version;d.boot=boot;d.pid=101;d.current=current.clone();d.inode=inode;
            for(final var e:payloads.entrySet()){final var n=new Node(e.getValue().inode);n.bytes=e.getValue().bytes.clone();d.payloads.put(e.getKey(),n);}return d;}
        @Override public int ownershipVersion(){return version;}
        @Override public ProcessIdentity processIdentity(){return new ProcessIdentity(boot,pid,200);}
        @Override public boolean initialize(){return current==null;}
        @Override public byte[] readCurrent(){return current.clone();}
        @Override public void checkInventory(HashSet<Long> ids)throws IOException{if(!ids.containsAll(payloads.keySet()))throw new IOException("Unknown payload");}
        @Override public void requireTransferWorkspace(long maximum) throws IOException {
            if (transferWorkspaceCeiling <= 0) { OwnedContentStore.Files.super.requireTransferWorkspace(maximum); return; }
            if (maximum != TRANSFER_WORKING_BYTES || transferWorkspaceCeiling > maximum)
                throw new IOException("Unsupported workspace capability");
        }
        @Override public OwnedContentStore.WorkerIdentity authenticateWorker(Worker pending)throws IOException {
            if(defaultAuthentication)return OwnedContentStore.Files.super.authenticateWorker(pending);
            beforeAuthentication.run();authentications++;if(failAuthentication)throw new IOException("Uncertain bind");
            return new OwnedContentStore.WorkerIdentity(wrongIdentity==1?UUID.randomUUID():pending.job,
                    wrongIdentity==2?UUID.randomUUID():pending.boot,wrongIdentity==3?new UUID(0,0):UUID.randomUUID(),
                    wrongIdentity==4?pending.operation+1:pending.operation,wrongIdentity==5?pending.generation+1:pending.generation,
                    wrongIdentity==6?pid:300,wrongIdentity==7?0:400);
        }
        @Override public void proveWorkerRetirement(Worker w,ProcessIdentity current)throws IOException {
            if(defaultRetirement){OwnedContentStore.Files.super.proveWorkerRetirement(w,current);return;}
            beforeRetirement.run();retirementObservations++;
            // Modeled only: same-boot needs separate worker AND helpers/backing-resource facts.
            if(w.boot.equals(current.boot)&&(!workerRetired||!helpersRetired))throw new IOException("Worker/helper alive or unknown");
        }
        @Override public State reconcile(Generation old,ProcessIdentity current)throws IOException {
            storageReconciliations++;final var files=new HashMap<Long,OwnedContentRecovery.FileState>();
            for(final var e:payloads.entrySet()){final var n=e.getValue();files.put(e.getKey(),new OwnedContentRecovery.FileState(1,n.inode,n.bytes.length,sha256().digest(n.bytes)));}
            return OwnedContentRecovery.plan(old,files);
        }
        @Override public void closeNamespace()throws IOException {
            final var clean=snapshot();assertEquals(4,clean.state.flags);assertNull(clean.state.worker);
            assertTrue(clean.state.actors.isEmpty());assertEquals(1,clean.state.entries.size());
            assertEquals(capacity(version),clean.state.entries.get(0).charged);namespaceReleases++;
        }
        @Override public OwnedContentStore.Handle createNext()throws IOException {
            if(failCommit){failCommit=false;throw new IOException("Injected checkpoint");}next=new Node(++inode);return writable(next);
        }
        @Override public void replaceCurrent()throws IOException {
            if("rename".equals(failAt))throw new IOException("Injected rename failure");
            final var s=decode(next.bytes);final var w=s.state.worker;
            if((failPhase!=null&&w!=null&&failPhase==w.phase)||(failWorkerRemoval&&w==null))throw new IOException("Injected transition checkpoint");
            current=next.bytes.clone();next=null;committedPhases.add(w==null?null:w.phase);
        }
        @Override public void forceDirectory()throws IOException {if("directory".equals(failAt))throw new IOException("Injected directory force failure");}
        @Override public OwnedContentStore.Handle createPayload(long id)throws IOException {
            if(payloads.containsKey(id))throw new IOException("Existing payload");payloadCreates++;final var n=new Node(++inode);payloads.put(id,n);return writable(n);
        }
        OwnedContentStore.Handle writable(Node n){n.handles++;return new OwnedContentStore.Handle(){boolean closed;
            @Override public int write(byte[] b,int o,int l)throws IOException {if(n==next&&"write".equals(failAt))throw new IOException("Injected metadata write failure");int old=n.bytes.length;n.bytes=Arrays.copyOf(n.bytes,old+l);System.arraycopy(b,o,n.bytes,old,l);return l;}
            @Override public long[] identity(){return new long[]{1,n.inode};}
            @Override public void force()throws IOException {if(n==next&&"force".equals(failAt))throw new IOException("Injected metadata force failure");}
            @Override public void close()throws IOException {if(n==next&&"close".equals(failAt))throw new IOException("Injected metadata close failure");if(!closed){closed=true;n.handles--;}}
        };}
        @Override public OwnedContentStore.ReadHandle openPayload(long id)throws IOException {
            final var n=payloads.get(id);if(n==null)throw new IOException("Missing payload");n.handles++;
            return new OwnedContentStore.ReadHandle(){int cursor;boolean closed;
                @Override public int read(byte[] b,int o,int l){int count=Math.min(l,n.bytes.length-cursor);System.arraycopy(n.bytes,cursor,b,o,count);cursor+=count;return count;}
                @Override public long[] identity(){return new long[]{1,n.inode,n.bytes.length};}
                @Override public void close() throws IOException {if(failReadClose)throw new IOException("Unknown private reader close");if(!closed){closed=true;n.handles--;}}
            };
        }
        @Override public void removePayload(long id,long[] identity,long maximum)throws IOException {
            final var n=payloads.get(id);if(n==null&&identity==null)return;
            if(n==null||identity==null||identity[0]!=1||identity[1]!=n.inode||n.handles!=0||n.bytes.length>maximum)throw new IOException("Removal refused");
            payloads.remove(id);removals++;
        }
    }
}
