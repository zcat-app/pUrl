package crypto.crab.app.purl.model;

import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static org.junit.Assert.*;

/** Filesystem/death are explicitly simulated here; actual proof belongs to opt-in service device tests. */
public class OwnedContentRecoveryTest {
    @Test public void liveOrUnknownOwnerNeverChangesCurrentOrDropsCharges() throws Exception {
        final var d = new Disk(); final var s = new OwnedContentStore(d);
        final var a = s.reserve(s.operation(), Kind.RECEIVED_BYTES, 999); s.writer(a);
        final byte[] current = d.files.get("current").bytes.clone();
        assertThrows(IOException.class, () -> new OwnedContentStore(d));
        assertArrayEquals(current, d.files.get("current").bytes);
        assertEquals(OwnedContentJournal.CAPACITY + 999, s.status().pendingBytes);
    }
    @Test public void realRetirementSeamClearsActorsOnlyAfterNewChargedGeneration() throws Exception {
        final var d = new Disk(); final var s = new OwnedContentStore(d);
        final var a = s.reserve(s.operation(), Kind.RECEIVED_BYTES, 999);
        final var w = s.writer(a); w.write(new byte[]{1,2,3},0,3);
        final var next = d.restarted();
        next.beforeRemove = id -> {
            try {
                final var g = snapshot(next);
                assertTrue(g.state.actors.isEmpty());
                assertEquals(OwnedContentJournal.CAPACITY + 999, g.state.entries.stream().mapToLong(e -> e.charged).sum());
                assertTrue((g.state.entries.get(1).flags & (8|1024)) == (8|1024));
            } catch (IOException e) { throw new AssertionError(e); }
        };
        final var recovered = new OwnedContentStore(next);
        assertFalse(recovered.status().recoveryBlocked); assertEquals(0,recovered.status().scopes);
        assertEquals(OwnedContentJournal.CAPACITY,recovered.status().pendingBytes);
        recovered.reserve(recovered.operation(),Kind.RECEIVED_BYTES,ITEM_LIMIT);
    }
    @Test public void intactRetainedGroupKeepsBothIdentitiesDigestAndItemAcrossRecovery() throws Exception {
        final var d = new Disk(); final var s = new OwnedContentStore(d); final var op=s.operation();
        final var a=sealed(s,op,Kind.RAW_PAGE,7); final var b=sealed(s,op,Kind.METADATA,3);
        s.accountRetainedGroup(a,b); final var original=snapshot(d);
        final var next=d.restarted(); final var r=new OwnedContentStore(next);
        assertEquals(10,r.status().keptBytes); assertEquals(1,r.status().keptItems);
        assertEquals(2,next.payloads()); assertEquals(OwnedContentJournal.CAPACITY,r.status().pendingBytes);
        final var current=snapshot(next);
        for(int i=1;i<3;i++) {
            assertEquals(original.state.entries.get(i).inode,current.state.entries.get(i).inode);
            assertEquals(original.state.entries.get(i).group,current.state.entries.get(i).group);
            assertArrayEquals(original.state.entries.get(i).digest,current.state.entries.get(i).digest);
        }
        r.reserve(r.operation(),Kind.RECEIVED_BYTES,17);
    }
    @Test public void retainedByteMutationAndWrongInodeRefuseWithoutDeletion() throws Exception {
        for(boolean inode : new boolean[]{false,true}) {
            final var d=new Disk(); final var s=new OwnedContentStore(d);
            final var a=sealed(s,s.operation(),Kind.RAW_PAGE,7); s.accountRetainedGroup(a);
            final var next=d.restarted(); final var n=next.files.get(name(a.id));
            if(inode) next.files.put(name(a.id),new Node(n.inode+100,n.bytes)); else n.bytes[0]=9;
            final var current=next.files.get("current").bytes.clone();
            assertThrows(IOException.class,()->new OwnedContentStore(next));
            assertArrayEquals(current,next.files.get("current").bytes); assertEquals(1,next.payloads());
        }
    }
    @Test public void recoveryCommitFailureNeverDeletesPendingFile() throws Exception {
        for(String failure:new String[]{"next.create","next.write","next.force","next.close","rename","renamed"}) {
            final var d=new Disk(); final var s=new OwnedContentStore(d);
            final var a=s.reserve(s.operation(),Kind.RECEIVED_BYTES,9); s.writer(a);
            final var next=d.restarted(); next.fail=failure;
            assertThrows(OwnedContentStore.Failed.class,()->new OwnedContentStore(next));
            assertEquals(1,next.payloads());
            assertFalse(next.events.contains("payload.remove"));
        }
    }
    @Test public void unlinkThenBarrierFailureStaysChargedAndNextRetirementFinishesCleanup() throws Exception {
        final var d=new Disk(); final var s=new OwnedContentStore(d);
        final var a=sealed(s,s.operation(),Kind.RECEIVED_BYTES,3); s.discard(a);
        d.fail="remove.directory.force"; assertThrows(IOException.class,()->s.cleanup(a));
        assertEquals(OwnedContentJournal.CAPACITY+3,s.status().pendingBytes);
        // The durable cleanupFailed intent survives; a later proven owner forces absence before release.
        final var next=d.restarted(); final var r=new OwnedContentStore(next);
        assertEquals(OwnedContentJournal.CAPACITY,r.status().pendingBytes); assertEquals(0,next.payloads());
    }
    @Test public void crashAfterPhysicalRemovalBeforeChargeCommitCompletesIdempotently() throws Exception {
        final var d=new Disk(); final var s=new OwnedContentStore(d);
        final var a=sealed(s,s.operation(),Kind.RECEIVED_BYTES,3); s.discard(a);
        d.failReleaseCommit=true; assertThrows(OwnedContentStore.Failed.class,()->s.cleanup(a));
        final var next=d.restarted(); final var recovered=new OwnedContentStore(next);
        assertEquals(OwnedContentJournal.CAPACITY,recovered.status().pendingBytes);
        assertEquals(0,next.payloads());
        final var again=new OwnedContentStore(next.restarted());
        assertEquals(OwnedContentJournal.CAPACITY,again.status().pendingBytes);
    }
    @Test public void generatedZeroByteCreateBeforeIdentityCanBeReconciledButNonzeroCannot() throws Exception {
        for(int bytes:new int[]{0,1}) {
            final var d=new Disk(); final var s=new OwnedContentStore(d);
            final var a=s.reserve(s.operation(),Kind.RECEIVED_BYTES,3);
            d.fail="payload.create"; assertThrows(IOException.class,()->s.writer(a));
            final var next=d.restarted(); next.files.put(name(a.id),new Node(900,new byte[bytes]));
            if(bytes==0) assertEquals(OwnedContentJournal.CAPACITY,new OwnedContentStore(next).status().pendingBytes);
            else assertThrows(IOException.class,()->new OwnedContentStore(next));
        }
    }
    @Test public void partialUnknownWriteRetainsWholeReservationUntilActualCleanup() throws Exception {
        final var d=new Disk(); final var s=new OwnedContentStore(d);
        final var a=s.reserve(s.operation(),Kind.RECEIVED_BYTES,99); final var w=s.writer(a);
        d.partialPayloadFailure=true; assertThrows(IOException.class,()->w.write(new byte[9],0,9));
        final var next=d.restarted(); next.beforeRemove=id->{
            try { assertEquals(99,snapshot(next).state.entries.get(1).charged); }
            catch(IOException e){ throw new AssertionError(e); }
        };
        assertEquals(OwnedContentJournal.CAPACITY,new OwnedContentStore(next).status().pendingBytes);
    }
    @Test public void legacyMainAndUncappedServiceRemainBlockedWithExactCharges() throws Exception {
        for (int version : new int[]{OwnedContentJournal.LEGACY_MAIN, OwnedContentJournal.UNCAPPED_SERVICE}) {
            final var d=new Disk(); final var original=new OwnedContentStore(d);
            final var allocation=original.reserve(original.operation(),Kind.RECEIVED_BYTES,8192);
            original.writer(allocation).write(new byte[]{1,2,3},0,3);
            final var g=snapshot(d);
            d.files.get("current").bytes=OwnedContentJournal.encode(new OwnedContentJournal.Generation(
                    version,g.owner,g.process,g.kernel,g.sequence,g.state));
            final byte[] before=d.files.get("current").bytes.clone();
            final var next=d.restarted();final var blocked=new OwnedContentStore(next);
            assertTrue(blocked.status().recoveryBlocked);assertEquals(1,blocked.status().scopes);
            assertEquals(OwnedContentJournal.CAPACITY+8192,blocked.status().pendingBytes);
            assertThrows(Refused.class,blocked::operation);assertThrows(Refused.class,blocked::cleanClose);
            assertThrows(Refused.class,blocked::cleanupHidden);
            assertArrayEquals(before,next.files.get("current").bytes);
            assertEquals(1,next.payloads());assertFalse(next.events.contains("retirement"));
            assertFalse(next.events.contains("payload.remove"));
        }
    }
    @Test public void uncappedCleanReceiptCannotAcquireCappedProvenance() throws Exception {
        final var d=new Disk();final var original=new OwnedContentStore(d);original.cleanClose();
        final var g=snapshot(d);assertEquals(4,g.state.flags);
        d.files.get("current").bytes=OwnedContentJournal.encode(new OwnedContentJournal.Generation(
                OwnedContentJournal.UNCAPPED_SERVICE,g.owner,g.process,g.kernel,g.sequence,g.state));
        final byte[] before=d.files.get("current").bytes.clone();final var next=d.restarted();
        final var blocked=new OwnedContentStore(next);assertTrue(blocked.status().recoveryBlocked);
        assertThrows(Refused.class,blocked::operation);assertArrayEquals(before,next.files.get("current").bytes);
        assertFalse(next.events.contains("retirement"));
    }
    @Test public void cappedWireRoundTripAndUnknownDomainRefusalAreExact() throws Exception {
        final var d=new Disk();new OwnedContentStore(d);final var g=snapshot(d);
        assertEquals(OwnedContentJournal.CAPPED_SERVICE,g.version);
        final var bytes=OwnedContentJournal.encode(g);assertArrayEquals(bytes,OwnedContentJournal.encode(OwnedContentJournal.decode(bytes)));
        final var future=bytes.clone();java.nio.ByteBuffer.wrap(future).putInt(8,4);
        final int bodyLength=future.length-OwnedContentJournal.DIGEST_BYTES;
        System.arraycopy(OwnedContentJournal.sha256().digest(Arrays.copyOf(future,bodyLength)),0,future,bodyLength,32);
        assertThrows(IOException.class,()->OwnedContentJournal.decode(future));
        assertThrows(IOException.class,()->OwnedContentRecovery.plan(new OwnedContentJournal.Generation(
                OwnedContentJournal.UNCAPPED_SERVICE,g.owner,g.process,g.kernel,g.sequence,g.state),new HashMap<>()));
    }
    @Test public void unknownInventoryAndCorruptCurrentNeverUseNextAsFallback() throws Exception {
        for(boolean corrupt:new boolean[]{false,true}) {
            final var d=new Disk(); new OwnedContentStore(d); final var next=d.restarted();
            next.files.put("next",new Node(800,next.files.get("current").bytes.clone()));
            if(corrupt) next.files.get("current").bytes[0]^=1;
            else next.files.put("unknown",new Node(999,new byte[0]));
            assertThrows(IOException.class,()->new OwnedContentStore(next)); assertTrue(next.files.containsKey("next"));
        }
    }
    @Test public void emptyCleanCloseReopensWithoutDeathAndOldTokensStayTerminal() throws Exception {
        final var d=new Disk(); final var s=new OwnedContentStore(d); final var op=s.operation();
        s.cleanClose(); assertTrue(d.closedNamespace); assertEquals(4,snapshot(d).state.flags);
        final var r=new OwnedContentStore(d); r.reserve(r.operation(),Kind.RECEIVED_BYTES,4);
        assertThrows(Refused.class,()->s.reserve(op,Kind.RECEIVED_BYTES,4));
        final byte[] successor=d.files.get("current").bytes.clone();s.cancel(op);s.ownerLost();
        assertArrayEquals(successor,d.files.get("current").bytes);
    }
    @Test public void pendingOrKeptObjectsRefuseCleanMarkerEvenWhenNoActorsRemain() throws Exception {
        for(boolean keep:new boolean[]{false,true}) {
            final var d=new Disk(); final var s=new OwnedContentStore(d);
            final var a=sealed(s,s.operation(),Kind.RAW_PAGE,2); if(keep)s.accountRetainedGroup(a);
            assertThrows(Refused.class,s::cleanClose); assertEquals(1,snapshot(d).state.flags);
            assertFalse(d.closedNamespace);
        }
    }
    @Test public void cleanCommitFailureDoesNotReleaseNamespace() throws Exception {
        final var d=new Disk(); final var s=new OwnedContentStore(d); d.fail="next.force";
        assertThrows(OwnedContentStore.Failed.class,s::cleanClose); assertFalse(d.closedNamespace);
        assertTrue(s.status().recoveryBlocked);
    }
    @Test public void metadataEnvelopeAndPoolAdmissionStayExactAfterRecovery() throws Exception {
        final var d=new Disk(); final var s=new OwnedContentStore(d);
        final var a=sealed(s,s.operation(),Kind.RAW_PAGE,1);s.accountRetainedGroup(a);
        final var r=new OwnedContentStore(d.restarted());
        assertEquals(41096,OwnedContentJournal.MAX_BYTES);assertEquals(82192,OwnedContentJournal.CAPACITY);
        r.reserve(r.operation(),Kind.METADATA,PENDING_LIMIT-OwnedContentJournal.CAPACITY);
        assertThrows(Refused.class,()->r.reserve(r.operation(),Kind.RECEIVED_BYTES,1));
        assertEquals(1,r.status().keptBytes);
    }
    @Test public void delayedActualCloseKeepsActorAndChargeUntilItReallyReturns() throws Exception {
        final var d=new Disk();final var store=new OwnedContentStore(d);
        final var entered=new java.util.concurrent.CountDownLatch(1);
        final var release=new java.util.concurrent.CountDownLatch(1);
        d.beforePayloadClose=()->{
            entered.countDown();
            try { if(!release.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Close release missing"); }
            catch(InterruptedException failure){throw new AssertionError(failure);}
        };
        final var worker=java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            final var action=worker.submit(()->{
                try {
                    final var a=store.reserve(store.operation(),Kind.RECEIVED_BYTES,8192);
                    final var w=store.writer(a);w.write(new byte[]{1},0,1);store.discard(a);w.close();store.cleanup(a);
                }catch(Exception failure){throw new RuntimeException(failure);}
            });
            assertTrue(entered.await(5,java.util.concurrent.TimeUnit.SECONDS));
            final var g=snapshot(d);assertEquals(1,g.state.actors.size());assertEquals(8192,g.state.entries.get(1).charged);
            assertEquals(1,d.openPayloads());assertFalse(action.isDone());
            final var queued=worker.submit(()->store.status().pendingBytes);assertFalse(queued.isDone());
            release.countDown();action.get(5,java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(OwnedContentJournal.CAPACITY,(long)queued.get(5,java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(0,d.openPayloads());assertEquals(0,snapshot(d).state.actors.size());
        }finally{release.countDown();worker.shutdownNow();assertTrue(worker.awaitTermination(5,java.util.concurrent.TimeUnit.SECONDS));}
    }
    @Test public void rootRemovedBeforeReleaseCommitKeepsHiddenGroupSlotUntilLastMemberIsGone() throws Exception {
        groupedDeleteCrash(false);
    }
    @Test public void metadataRemovedBeforeReleaseCommitKeepsHiddenGroupSlotUntilRootIsGone() throws Exception {
        groupedDeleteCrash(true);
    }
    private static void groupedDeleteCrash(boolean metadataFirst) throws Exception {
        final var disk=new Disk(); final var store=new OwnedContentStore(disk); final var operation=store.operation();
        final Allocation root,metadata;
        if(metadataFirst) {
            metadata=sealed(store,operation,Kind.METADATA,2); root=sealed(store,operation,Kind.RAW_PAGE,4);
        } else {
            root=sealed(store,operation,Kind.RAW_PAGE,4); metadata=sealed(store,operation,Kind.METADATA,2);
        }
        store.accountRetainedGroup(root,metadata);store.discard(root);
        final long removed=metadataFirst?metadata.id:root.id, remaining=metadataFirst?root.id:metadata.id;
        final long remainingCharge=metadataFirst?4:2;
        disk.failReleaseCommit=true;
        assertThrows(OwnedContentStore.Failed.class,()->store.cleanup(root));
        assertFalse(disk.files.containsKey(name(removed)));assertTrue(disk.files.containsKey(name(remaining)));
        final var interrupted=OwnedContentLedger.restoreBlocked(snapshot(disk).state).status();
        assertEquals(6,interrupted.keptBytes);assertEquals(1,interrupted.keptItems);assertEquals(2,interrupted.tombstones);
        // Recovery first commits omission of the proven removed member; the surviving hidden member
        // must still own the item slot, including when the RAW_PAGE root was the first removed file.
        final var retry=disk.restarted();retry.fail="payload.remove";
        retry.beforeRemove=id->{
            assertEquals(remaining,id);assertTrue(retry.files.containsKey(name(remaining)));
            try {
                final var generation=snapshot(retry);final var charged=OwnedContentLedger.restoreBlocked(generation.state).status();
                assertEquals(remainingCharge,charged.keptBytes);assertEquals(1,charged.keptItems);assertEquals(1,charged.tombstones);
                assertEquals(2,generation.state.entries.size());assertEquals(remaining,generation.state.entries.get(1).id);
                assertTrue((generation.state.entries.get(1).flags&(4|8|1024))==(4|8|1024));
            }catch(IOException failure){throw new AssertionError(failure);}
        };
        assertThrows(IOException.class,()->new OwnedContentStore(retry));
        final var failed=OwnedContentLedger.restoreBlocked(snapshot(retry).state).status();
        assertEquals(remainingCharge,failed.keptBytes);assertEquals(1,failed.keptItems);assertEquals(1,retry.payloads());
        final var finalDisk=retry.restarted();final var recovered=new OwnedContentStore(finalDisk);
        assertEquals(0,finalDisk.payloads());assertEquals(0,recovered.status().keptItems);assertEquals(0,recovered.status().keptBytes);
        assertEquals(OwnedContentJournal.CAPACITY,recovered.status().pendingBytes);
        recovered.reserve(recovered.operation(),Kind.RECEIVED_BYTES,4);
    }
    private static Allocation sealed(OwnedContentStore s,Operation op,Kind kind,int n)throws Exception{
        final var a=s.reserve(op,kind,Math.max(1,n));try(final var w=s.writer(a)){w.write(new byte[n],0,n);}return a;
    }
    private static OwnedContentJournal.Generation snapshot(Disk d)throws IOException{
        return OwnedContentJournal.decode(d.files.get("current").bytes);
    }
    private static String name(long id) { return "p-" + Long.toHexString(id); }
    private static final class Crash extends Error { }
    private static final class Node {
        final long inode; byte[] bytes; int handles;
        Node(long inode, byte[] bytes) { this.inode = inode; this.bytes = bytes; }
    }
    private static final class Disk implements OwnedContentStore.Files {
        @Override public int ownershipVersion() { return OwnedContentJournal.CAPPED_SERVICE; }
        @Override public void closeNamespace() throws IOException { point("namespace.close"); closedNamespace = true; }
        @Override public OwnedContentJournal.State reconcile(OwnedContentJournal.Generation old,
                OwnedContentJournal.ProcessIdentity current) throws IOException {
            point("retirement");
            if (!retired && (old.state.flags & 4) == 0) throw new IOException("Modeled actor still alive/unknown");
            final var observed = new HashMap<Long, OwnedContentRecovery.FileState>();
            for (final var e : old.state.entries) {
                final var n = files.get(name(e.id));
                if (n != null) observed.put(e.id, new OwnedContentRecovery.FileState(1, n.inode,
                        n.bytes.length, OwnedContentJournal.sha256().digest(n.bytes)));
            }
            final var result = OwnedContentRecovery.plan(old, observed);
            files.remove("next"); forceDirectory(); return result;
        }
        final Map<String, Node> files = new HashMap<>();
        final ArrayList<String> events = new ArrayList<>();
        boolean initialized, retired, closedNamespace, partialPayloadFailure, crashAfterRename, failReleaseCommit, removed;
        int shortWrites = Integer.MAX_VALUE;
        long nextInode = 1;
        String fail;
        Runnable observeWrites, beforePayloadClose;
        java.util.function.LongConsumer beforeRemove;
        void point(String event) throws IOException {
            events.add(event);
            if (event.equals(fail)) { fail = null; throw new IOException("Injected " + event); }
        }
        Disk restarted() {
            final var copy = new Disk(); copy.initialized = initialized; copy.nextInode = nextInode; copy.retired = true;
            for (final var e : files.entrySet()) copy.files.put(e.getKey(), new Node(e.getValue().inode, e.getValue().bytes.clone()));
            return copy; // Abstract crash image only: no assertion that actual workers/descriptors died.
        }
        int payloads() { return (int) files.keySet().stream().filter(n -> n.startsWith("p-")).count(); }
        int openPayloads() { return files.entrySet().stream().filter(e -> e.getKey().startsWith("p-")).mapToInt(e -> e.getValue().handles).sum(); }
        @Override public OwnedContentJournal.ProcessIdentity processIdentity() {
            return new OwnedContentJournal.ProcessIdentity(new UUID(1, 2), 100, 200);
        }
        @Override public boolean initialize() throws IOException { point("initialize"); boolean fresh = !initialized; initialized = true; return fresh; }
        @Override public byte[] readCurrent() throws IOException {
            point("read.current"); if (!files.containsKey("current")) throw new IOException("Missing current");
            return files.get("current").bytes.clone();
        }
        @Override public void checkInventory(HashSet<Long> allocations) throws IOException {
            for (final var name : files.keySet()) if (!name.equals("current") && !name.equals("next")) {
                boolean known = false; for (long id : allocations) if (name(id).equals(name)) known = true;
                if (!known) throw new IOException("Unknown member");
            }
        }
        @Override public OwnedContentStore.Handle createNext() throws IOException {
            if (removed && failReleaseCommit) { failReleaseCommit = false; throw new IOException("Release commit failed"); }
            return create("next", "next");
        }
        @Override public void replaceCurrent() throws IOException {
            point("rename"); final var next = files.remove("next"); if (next == null) throw new IOException("Missing next");
            files.put("current", next);
            if (crashAfterRename) { crashAfterRename = false; throw new Crash(); }
            if ("renamed".equals(fail)) { fail = null; throw new IOException("Renamed then failed"); }
        }
        @Override public void forceDirectory() throws IOException {
            if (removed && "remove.directory.force".equals(fail)) { fail = null; throw new IOException("Remove barrier failed"); }
            point("directory.force");
        }
        @Override public OwnedContentStore.Handle createPayload(long id) throws IOException { return create(name(id), "payload"); }
        @Override public void removePayload(long id, long[] identity, long maximum) throws IOException {
            if (beforeRemove != null) beforeRemove.accept(id);
            point("payload.remove"); final var node = files.get(name(id));
            if (identity == null && node == null) return;
            if (node == null || identity == null || identity[0] != 1 || identity[1] != node.inode || node.bytes.length > maximum || node.handles != 0)
                throw new IOException("Removal identity/retirement failure");
            files.remove(name(id)); removed = true;
        }
        OwnedContentStore.Handle create(String name, String type) throws IOException {
            point(type + ".create"); if (files.containsKey(name)) throw new IOException("Exclusive create failed");
            final var node = new Node(nextInode++, new byte[0]); files.put(name, node); node.handles++;
            return new OwnedContentStore.Handle() {
                boolean closed, attempted;
                @Override public int write(byte[] bytes, int offset, int length) throws IOException {
                    if (closed || attempted) throw new IOException("Closed");
                    point(type + ".write");
                    if (type.equals("payload") && observeWrites != null) observeWrites.run();
                    int count = type.equals("payload") ? Math.min(shortWrites, length) : length;
                    if (type.equals("payload") && partialPayloadFailure) count = Math.min(3, length);
                    final var out = new ByteArrayOutputStream(); out.write(node.bytes); out.write(bytes, offset, count); node.bytes = out.toByteArray();
                    if (type.equals("payload") && partialPayloadFailure) { partialPayloadFailure = false; throw new IOException("Partial/ENOSPC"); }
                    return count;
                }
                @Override public long[] identity() { return new long[]{1, node.inode}; }
                @Override public void force() throws IOException { if (attempted) throw new IOException("Close uncertain"); point(type + ".force"); }
                @Override public void close() throws IOException {
                    if (type.equals("payload") && beforePayloadClose != null) beforePayloadClose.run();
                    if (closed) return; if (attempted) throw new IOException("Close uncertain");
                    attempted = true; point(type + ".close"); closed = true; node.handles--;
                }
            };
        }
    }
}
