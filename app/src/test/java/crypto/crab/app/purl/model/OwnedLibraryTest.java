package crypto.crab.app.purl.model;

import org.junit.Test;
import java.io.IOException;
import java.util.*;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;

/** Byte-backed product publication/fault tests. No Android/native retirement proof. */
public class OwnedLibraryTest {
    private static final byte[] POST=SelectedPostCodec.create("","","",List.of(SelectedPostCodec.text("complete final text"))).getWireBytes();
    private static final class Fixture {
        final MemoryFiles disk=new MemoryFiles();
        final OwnedContentStore store=new OwnedContentStore(disk);
        final OwnedLibrary library=new OwnedLibrary(store);
        Fixture() throws IOException { }
        Allocation add(Kind kind,byte[] bytes) throws IOException {
            final var a=store.reserve(store.operation(),kind,bytes.length);
            try(final var w=store.writer(a)){w.write(bytes,0,bytes.length);}return a;
        }
        OwnedContentJournal.Generation journal() throws IOException {return OwnedContentJournal.decode(disk.current);}
    }
    @Test public void freshRecoveryReportsDiscardedDecisionButNeverKeptOnlyLibrary() throws Exception {
        for(final boolean pending:new boolean[]{false,true}) {
            final var f=new Fixture();final var kept=f.add(Kind.SELECTED_POST,POST);f.library.keep(f.library.review(kept,1));
            if(pending)f.add(Kind.RAW_PAGE,new byte[]{1,2,3});
            f.disk.parentRetired=true;f.disk.uiRetired=true;
            f.disk.process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),999,999);
            final var recovered=new OwnedContentStore(f.disk);
            assertEquals(pending,recovered.recoveredDecision());
            assertEquals(1,new OwnedLibrary(recovered).list().length);
            assertEquals(pending,recovered.recoveredDecision());
            assertFalse(recovered.hasUncommittedLibraryDecision());
        }
    }
    @Test public void exactKeepIsOneAtomicPublicationAndRepeatedKeepReturnsSameIdentity() throws Exception {
        final var f=new Fixture();final var a=f.add(Kind.SELECTED_POST,POST);
        assertEquals(0,f.library.list().length);final var d=f.library.review(a,1);
        final int before=f.disk.commits;assertEquals(a.id,f.library.keep(d));assertEquals(before+1,f.disk.commits);
        assertEquals(a.id,f.library.keep(d));assertEquals(before+1,f.disk.commits);
        assertEquals(1,f.library.list().length);assertTrue(f.store.usage(a).published);
        final var journal=f.journal();assertEquals(8,journal.version);
        assertEquals(2048,journal.state.entries.stream().filter(x->x.id==a.id).findFirst().orElseThrow().flags&2048);
        assertEquals(1,f.store.status().keptItems);
    }
    @Test public void retainedAccountingIsNotUserLibraryAndCannotBePromoted() throws Exception {
        final var f=new Fixture();final var a=f.add(Kind.SELECTED_POST,POST);
        f.store.accountRetainedGroup(a);assertEquals(0,f.library.list().length);
        final var d=f.library.review(a,1);
        assertEquals(Reason.STALE,assertThrows(Refused.class,()->f.library.keep(d)).reason);
        assertFalse(f.store.usage(a).published);assertEquals(0,f.library.list().length);
    }
    @Test public void invalidFinalBytesCannotMintPreviewOrPublish() throws Exception {
        for(final var kind:new Kind[]{Kind.SELECTED_POST,Kind.RAW_PAGE}) {
            final var f=new Fixture();final var a=f.add(kind,new byte[]{1,2,3});
            assertThrows(OwnedLibrary.FormatRefused.class,()->f.library.review(a,1));assertEquals(0,f.library.list().length);
            assertFalse(f.store.usage(a).kept);
        }
    }
    @Test public void editInvalidationAndReplacementDecisionFenceOldKeep() throws Exception {
        final var f=new Fixture();final var a=f.add(Kind.SELECTED_POST,POST);
        final var first=f.library.review(a,1);final var second=f.library.review(a,2);
        assertThrows(IOException.class,()->f.library.keep(first));
        assertThrows(IOException.class,()->f.library.current(first.id,1,a.id,POST.length,first.receipt.sha256()));
        final var wrong=second.receipt.sha256();wrong[0]^=1;
        assertThrows(IOException.class,()->f.library.current(second.id,2,a.id,POST.length,wrong));
        f.library.invalidate(second.id);assertThrows(IOException.class,()->f.library.keep(second));
        assertEquals(0,f.library.list().length);
    }
    @Test public void capRefusalLeavesExactDecisionAvailableForExplicitRetry() throws Exception {
        final var f=new Fixture();
        for(int i=0;i<KEPT_ITEM_LIMIT;i++){final var a=f.add(Kind.SELECTED_POST,POST);f.library.keep(f.library.review(a,i+1));}
        final var pending=f.add(Kind.SELECTED_POST,POST);final var d=f.library.review(pending,1000);
        assertEquals(Reason.LIMIT,assertThrows(Refused.class,()->f.library.keep(d)).reason);
        assertSame(d,f.library.current(d.id,d.revision,pending.id,POST.length,d.receipt.sha256()));
        assertFalse(f.store.usage(pending).kept);assertEquals(128,f.library.list().length);
        f.library.delete(f.store.find(f.library.list()[0].id()));
        assertEquals(pending.id,f.library.keep(d));assertEquals(128,f.library.list().length);
    }
    @Test public void deleteHidesImmediatelyAndRetainsChargeUntilActualReaderClosure() throws Exception {
        final var f=new Fixture();final var a=f.add(Kind.SELECTED_POST,POST);final var d=f.library.review(a,1);f.library.keep(d);
        final var reader=f.store.reader(a,f.store.operation());final long before=f.store.status().keptBytes;
        f.library.delete(a);assertEquals(0,f.library.list().length);assertTrue(f.store.usage(a).tombstone);
        assertEquals(before,f.store.status().keptBytes);assertTrue(f.disk.payloads.containsKey(a.id));
        assertThrows(IOException.class,()->f.library.keep(d));assertThrows(Refused.class,()->f.store.reader(a,f.store.operation()));
        reader.close();f.store.cleanup(a);assertFalse(f.disk.payloads.containsKey(a.id));assertEquals(0,f.store.status().keptItems);
    }
    @Test public void replaceFailureLeavesNoDurableHalfPublishedItemAndBlocksUnknownOwner() throws Exception {
        final var f=new Fixture();final var a=f.add(Kind.SELECTED_POST,POST);final var d=f.library.review(a,1);
        final byte[] prior=f.disk.current.clone();f.disk.failReplace=true;
        assertThrows(OwnedContentStore.Failed.class,()->f.library.keep(d));assertArrayEquals(prior,f.disk.current);
        assertTrue(f.store.status().recoveryBlocked);
        final var durable=f.journal().state.entries.stream().filter(x->x.id==a.id).findFirst().orElseThrow();
        assertEquals(0,durable.flags & (4|2048));
    }
    @Test public void physicalReadCloseFailureCannotCreateReview() throws Exception {
        final var f=new Fixture();final var a=f.add(Kind.SELECTED_POST,POST);f.disk.failClose=true;
        assertThrows(Exception.class,()->f.library.review(a,1));assertFalse(f.store.usage(a).published);
        assertTrue(f.store.status().recoveryBlocked);
        assertEquals(Reason.RECOVERY_BLOCKED,assertThrows(Refused.class,f.library::list).reason);
    }
    @Test public void oldJournalCannotCarryNewPublicationAuthority() throws Exception {
        final var f=new Fixture();final var a=f.add(Kind.SELECTED_POST,POST);f.library.keep(f.library.review(a,1));
        final var g=f.journal();final var old=new OwnedContentJournal.Generation(7,g.owner,g.process,g.kernel,g.sequence,g.state);
        assertThrows(IOException.class,()->OwnedContentJournal.encode(old));
        final var complete=OwnedContentJournal.decode(OwnedContentJournal.encode(g));
        assertEquals(2048,complete.state.entries.stream().filter(x->x.id==a.id).findFirst().orElseThrow().flags&2048);
    }
    @Test public void uiActorRoundTripsAndOnlyActualResourceCloseRefundsItsReservation() throws Exception {
        final var disk=new MemoryFiles();disk.version=9;final var store=new OwnedContentStore(disk);
        final var holder=new OwnedContentJournal.UiHolder(new OwnedContentJournal.ProcessIdentity(disk.process.boot,101,201),9);
        final long before=store.status().pendingBytes;final var memory=store.reserveUiMemory(holder,1024*1024);
        assertEquals(before+1024*1024,store.status().pendingBytes);
        final var g=OwnedContentJournal.decode(disk.current);assertEquals(9,g.version);assertEquals(1,g.state.actors.size());
        final var actual=g.state.actors.get(0).holder;assertEquals(101,actual.process.pid);assertEquals(201,actual.process.startTicks);
        assertEquals(holder.process.boot,actual.process.boot);assertEquals(9,actual.policy);
        assertThrows(IOException.class,()->OwnedContentJournal.encode(new OwnedContentJournal.Generation(8,g.owner,g.process,g.kernel,g.sequence,g.state)));
        assertThrows(IOException.class,memory::closeAfterProcessRetired);assertEquals(before+1024*1024,store.status().pendingBytes);
        memory.closeAfterResourcesRetired();memory.closeAfterResourcesRetired();assertEquals(before,store.status().pendingBytes);
        assertEquals(0,OwnedContentJournal.decode(disk.current).state.actors.size());
    }
    @Test public void malformedUiHolderRefusesBeforeAnyReservationOrJournalChange() throws Exception {
        final var disk=new MemoryFiles();disk.version=9;final var store=new OwnedContentStore(disk);
        for(final var h:new OwnedContentJournal.UiHolder[]{
            new OwnedContentJournal.UiHolder(new OwnedContentJournal.ProcessIdentity(disk.process.boot,101,201),8),
            new OwnedContentJournal.UiHolder(new OwnedContentJournal.ProcessIdentity(disk.process.boot,100,201),9),
            new OwnedContentJournal.UiHolder(new OwnedContentJournal.ProcessIdentity(disk.process.boot,101,0),9),
            new OwnedContentJournal.UiHolder(new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),101,201),9)}) {
            final var prior=disk.current.clone();final long before=store.status().pendingBytes;
            assertThrows(IllegalArgumentException.class,()->store.reserveUiMemory(h,1024));
            assertEquals(before,store.status().pendingBytes);assertArrayEquals(prior,disk.current);
        }
    }
    @Test public void storageOwnerLossCannotDropForeignUiActorsUntilIndependentProof() throws Exception {
        final var disk=new MemoryFiles();disk.version=9;final var first=new OwnedContentStore(disk);
        first.reserveUiMemory(new OwnedContentJournal.UiHolder(new OwnedContentJournal.ProcessIdentity(disk.process.boot,101,201),9),1024*1024);
        final byte[] prior=disk.current.clone();disk.process=new OwnedContentJournal.ProcessIdentity(disk.process.boot,102,202);
        disk.parentRetired=true;
        assertThrows(IOException.class,()->new OwnedContentStore(disk));assertArrayEquals(prior,disk.current);assertEquals(0,disk.reconciliations);
        disk.uiRetired=true;final var recovered=new OwnedContentStore(disk);
        assertEquals(OwnedContentJournal.UI_CAPACITY,recovered.status().pendingBytes);assertEquals(0,recovered.status().scopes);
        assertEquals(1,disk.reconciliations);assertTrue(disk.uiProofs>=2);
    }
    @Test public void provisionalV8CopiesCannotBecomeProvedUiLifetimeFromParentEsrch() throws Exception {
        final var f=new Fixture();f.add(Kind.SELECTED_POST,POST);final var g=f.journal();
        assertThrows(IOException.class,()->OwnedContentRecovery.requirePixelMemoryRetirement(g,
            new OwnedContentJournal.ProcessIdentity(g.kernel.boot,999,999)));
        OwnedContentRecovery.requirePixelMemoryRetirement(g,new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),999,999));
        assertEquals(8,OwnedContentJournal.decode(f.disk.current).version);
    }
    @Test public void fullOldPendingBudgetCleansRetiredStagesBeforeLargerJournalAdmission() throws Exception {
        final var f=new Fixture();final var kept=f.add(Kind.SELECTED_POST,POST);f.library.keep(f.library.review(kept,1));
        f.store.reserve(f.store.operation(),Kind.PIXEL_WORKSPACE,PENDING_LIMIT-f.store.status().pendingBytes);
        assertEquals(PENDING_LIMIT,f.store.status().pendingBytes);
        f.disk.version=9;f.disk.process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),999,999);f.disk.parentRetired=true;
        final var upgraded=new OwnedContentStore(f.disk);assertEquals(9,OwnedContentJournal.decode(f.disk.current).version);
        assertEquals(OwnedContentJournal.UI_CAPACITY,upgraded.status().pendingBytes);assertEquals(1,upgraded.status().keptItems);
        final var items=new OwnedLibrary(upgraded).list();assertEquals(1,items.length);assertEquals(kept.id,items[0].id());assertEquals(POST.length,items[0].length());
    }
    @Test public void upgradeCheckpointFailurePreservesCompleteOldKeptItemForLaterRecovery() throws Exception {
        final var f=new Fixture();final var kept=f.add(Kind.SELECTED_POST,POST);f.library.keep(f.library.review(kept,1));
        final byte[] prior=f.disk.current.clone();f.disk.version=9;f.disk.parentRetired=true;f.disk.failReplace=true;
        f.disk.process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),999,999);
        assertThrows(OwnedContentStore.Failed.class,()->new OwnedContentStore(f.disk));assertArrayEquals(prior,f.disk.current);
        f.disk.failReplace=false;f.disk.process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),1000,1000);
        final var recovered=new OwnedContentStore(f.disk);final var list=new OwnedLibrary(recovered).list();
        assertEquals(1,list.length);assertEquals(kept.id,list[0].id());assertArrayEquals(POST,f.disk.payloads.get(kept.id).bytes);
    }
    @Test public void cancellationDuringReadCannotMintDecisionOrPublishAndReturnsParserCharge() throws Exception {
        final var f=new Fixture();final var a=f.add(Kind.SELECTED_POST,POST);final long before=f.store.status().pendingBytes;
        final var cancelled=new java.util.concurrent.atomic.AtomicBoolean();f.disk.onRead=()->cancelled.set(true);
        assertThrows(IOException.class,()->f.library.review(a,1,cancelled::get));
        assertEquals(before,f.store.status().pendingBytes);assertFalse(f.store.usage(a).published);assertEquals(0,f.library.list().length);
        f.disk.onRead=()->{};final var d=f.library.review(a,2);assertEquals(a.id,f.library.keep(d));
    }
    @Test public void exactDescriptionStaysChargedUntilInvalidationAndCannotBeReusedAfterward() throws Exception {
        final var f=new Fixture();final var a=f.add(Kind.SELECTED_POST,POST);final long before=f.store.status().pendingBytes;
        final var d=f.library.review(a,1);assertEquals(before+1024*1024,f.store.status().pendingBytes);
        assertEquals("complete final text",f.library.description(d).records().get(0).text());
        f.library.invalidate(d.id);assertEquals(before,f.store.status().pendingBytes);
        assertThrows(IOException.class,()->f.library.description(d));assertThrows(IOException.class,()->f.library.keep(d));
    }
    @Test public void rendererHolderSurvivesModeledMainDeathUntilAnActualDifferentBootContext() throws Exception {
        final var disk=new MemoryFiles();disk.version=9;final var store=new OwnedContentStore(disk);
        final var holder=new OwnedContentJournal.UiHolder(new OwnedContentJournal.ProcessIdentity(disk.process.boot,101,201),
            OwnedContentJournal.UI_RENDERER_POLICY);
        store.reserveUiMemory(holder,1024*1024);final var prior=disk.current.clone();
        final var g=OwnedContentJournal.decode(prior);assertEquals(OwnedContentJournal.UI_RENDERER_POLICY,g.state.actors.get(0).holder.policy);
        disk.parentRetired=true;disk.uiRetired=true;disk.process=new OwnedContentJournal.ProcessIdentity(disk.process.boot,102,202);
        assertThrows(IOException.class,()->new OwnedContentStore(disk));assertArrayEquals(prior,disk.current);
        disk.process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),103,203);
        final var recovered=new OwnedContentStore(disk);assertEquals(OwnedContentJournal.UI_CAPACITY,recovered.status().pendingBytes);
        assertEquals(0,recovered.status().scopes);
    }
    @Test public void rendererReservationNormalResourceClosureDoesNotNeedForeignProcessDeath() throws Exception {
        final var disk=new MemoryFiles();disk.version=9;final var store=new OwnedContentStore(disk);final long before=store.status().pendingBytes;
        final var memory=store.reserveUiMemory(new OwnedContentJournal.UiHolder(
            new OwnedContentJournal.ProcessIdentity(disk.process.boot,101,201),OwnedContentJournal.UI_RENDERER_POLICY),1024);
        assertThrows(IOException.class,memory::closeAfterProcessRetired);assertEquals(before+1024,store.status().pendingBytes);
        memory.closeAfterResourcesRetired();assertEquals(before,store.status().pendingBytes);
    }
    private static final class MemoryFiles implements OwnedContentStore.Files {
        final HashMap<Long, Node> payloads = new HashMap<>(); byte[] current; Node next; long inode = 10;
        int commits,version=8,reconciliations,uiProofs; boolean failReplace,parentRetired,uiRetired;
        OwnedContentJournal.ProcessIdentity process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),100,200);
        int openCalls, readCalls, closeCalls, maximumRead, shortRead = Integer.MAX_VALUE;
        int identitySnapshots, identityChecks; boolean directIdentity;
        boolean prematureEof, surplus, failClose, failOpen, ioFailure, invalidCount, failDirectory; RuntimeException readFailure;
        Runnable onOpen = () -> {}, onClose = () -> {}, onEof = () -> {}, onRead = () -> {};
        Node node(Allocation allocation) { return payloads.get(allocation.id); }
        @Override public int ownershipVersion(){return version;}
        @Override public OwnedContentJournal.ProcessIdentity processIdentity() { return process; }
        @Override public void proveUiRetirement(OwnedContentJournal.UiHolder holder,OwnedContentJournal.ProcessIdentity current) throws IOException {
            uiProofs++;OwnedContentRecovery.requireUiPolicyRetirement(holder,current);if(!uiRetired)throw new IOException("Modeled foreign UI remains alive");
        }
        @Override public OwnedContentJournal.State reconcile(OwnedContentJournal.Generation old,OwnedContentJournal.ProcessIdentity current) throws IOException {
            if(!parentRetired)throw new IOException("Modeled original parent remains alive");reconciliations++;
            OwnedContentRecovery.requirePixelMemoryRetirement(old,current);
            final var files=new HashMap<Long,OwnedContentRecovery.FileState>();
            for(final var entry:payloads.entrySet()) {
                final var node=entry.getValue();if(node.handles!=0)throw new IOException("Modeled handle remains alive");
                files.put(entry.getKey(),new OwnedContentRecovery.FileState(node.device,node.inode,node.bytes.length,
                    OwnedContentJournal.sha256().digest(node.bytes)));
            }
            return OwnedContentRecovery.plan(old,files);
        }
        @Override public boolean initialize() { return current == null; }
        @Override public byte[] readCurrent() { return current.clone(); }
        @Override public void checkInventory(HashSet<Long> allocations) throws IOException {
            if (!allocations.containsAll(payloads.keySet())) throw new IOException("synthetic inventory mismatch");
        }
        @Override public OwnedContentStore.Handle createNext() { next = new Node(++inode); return writable(next); }
        @Override public void replaceCurrent() throws IOException { if(failReplace)throw new IOException("synthetic atomic replace failure");current = next.bytes.clone(); next = null; commits++; }
        @Override public void forceDirectory() throws IOException { if (failDirectory) throw new IOException("synthetic directory barrier failure"); }
        @Override public OwnedContentStore.Handle createPayload(long allocation) throws IOException {
            if (payloads.containsKey(allocation)) throw new IOException("existing synthetic payload");
            final var node = new Node(++inode); payloads.put(allocation, node); return writable(node);
        }
        private OwnedContentStore.Handle writable(Node node) {
            node.handles++;
            return new OwnedContentStore.Handle() {
                boolean closed;
                @Override public int write(byte[] bytes, int offset, int length) {
                    final int old = node.bytes.length; node.bytes = Arrays.copyOf(node.bytes, old + length);
                    System.arraycopy(bytes, offset, node.bytes, old, length); return length;
                }
                @Override public long[] identity() { return new long[]{node.device, node.inode}; }
                @Override public void force() { }
                @Override public void close() { if (!closed) { closed = true; node.handles--; } }
            };
        }
        @Override public OwnedContentStore.ReadHandle openPayload(long allocation) throws IOException {
            onOpen.run(); openCalls++; if (failOpen) throw new IOException("uncertain synthetic open"); final var node = payloads.get(allocation);
            if (node == null) throw new IOException("missing synthetic payload"); node.handles++;
            return new OwnedContentStore.ReadHandle() {
                int cursor; boolean closed;
                @Override public int read(byte[] bytes, int offset, int length) throws IOException {
                    if (closed) throw new IOException("closed synthetic reader"); readCalls++; maximumRead = Math.max(maximumRead, length);
                    if (readFailure != null) throw readFailure;
                    if (ioFailure) throw new IOException("synthetic read I/O failure");
                    if (invalidCount) return length + 1;
                    if (prematureEof) return 0;
                    if (cursor == node.bytes.length) { onEof.run(); if (surplus) { bytes[offset] = 99; return 1; } return 0; }
                    final int count = Math.min(Math.min(shortRead, length), node.bytes.length - cursor);
                    System.arraycopy(node.bytes, cursor, bytes, offset, count); cursor += count; onRead.run(); return count;
                }
                @Override public long[] identity() throws IOException {
                    identitySnapshots++;
                    if (closed || payloads.get(allocation) != node) throw new IOException("synthetic pathname changed");
                    return new long[]{node.device, node.inode, node.bytes.length};
                }
                @Override public void checkIdentity(long device, long inode, long length) throws IOException {
                    identityChecks++;
                    if (!directIdentity) { OwnedContentStore.ReadHandle.super.checkIdentity(device, inode, length); return; }
                    if (closed || payloads.get(allocation) != node || node.device != device
                            || node.inode != inode || node.bytes.length != length)
                        throw new IOException("synthetic direct identity changed");
                }
                @Override public void close() throws IOException {
                    if (closed) return; closeCalls++; onClose.run();
                    if (failClose) throw new IOException("held synthetic close"); closed = true; node.handles--;
                }
            };
        }
        @Override public void removePayload(long allocation, long[] identity, long maximum) throws IOException {
            final var node = payloads.get(allocation);
            if(node==null && identity==null)return;
            if (node == null || identity == null || node.device != identity[0] || node.inode != identity[1]
                    || node.bytes.length > maximum || node.handles != 0) throw new IOException("synthetic removal refused");
            payloads.remove(allocation);
        }
    }
    private static final class Node {
        byte[] bytes = new byte[0]; long device = 1, inode; int handles;
        Node(long inode) { this.inode = inode; }
    }
}
