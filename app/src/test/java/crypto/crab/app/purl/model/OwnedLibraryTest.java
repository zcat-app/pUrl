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
    /** Actual storage-produced metadata for RawSavedPageTest. */
    public static byte[] rawIndex(String text)throws IOException{
        var f=new ArchiveFixture();var allocation=f.add(text);
        var decision=f.library.review(allocation,42);
        int length=f.library.openRaw(decision,()->false);
        var data=new java.io.ByteArrayOutputStream();
        for(int i=0;data.size()<length;i++)data.write(f.library.frame(decision,true,i));
        f.library.invalidate();f.library.delete(allocation);
        return data.toByteArray();
    }
    /** Actual storage-produced selection index and spooled raster bytes for SelectedPostSourceTest. */
    public record SelectionSnapshot(byte[] index,byte[] spooled,byte[] digest,int length){}
    public static SelectionSnapshot selectionSnapshot(byte[] raw,int mib)throws IOException{
        var disk=new MemoryFiles();disk.version=OwnedContentJournal.CONFIG_SERVICE;
        var store=new OwnedContentStore(disk,ArchiveLimits.future(mib));
        var library=new OwnedLibrary(store);
        var allocation=store.reserve(store.operation(),Kind.RAW_PAGE,raw.length);
        try(var writer=store.writer(allocation)){writer.write(raw,0,raw.length);}
        var decision=library.review(allocation,42);
        int length=library.openSelection(decision,()->false);
        var index=new java.io.ByteArrayOutputStream();
        for(int i=0;index.size()<length;i++)index.write(library.frame(decision,true,i));
        library.releaseSelectionIndex(decision);
        var spooled=new java.io.ByteArrayOutputStream();
        for(int i=0;;i++){
            try{spooled.write(library.frame(decision,false,i));}
            catch(IOException end){break;}
        }
        library.drainRaw(decision);
        byte[] digest=decision.receipt.sha256();
        library.invalidate();library.delete(allocation);
        assertTrue(disk.payloads.isEmpty());
        return new SelectionSnapshot(index.toByteArray(),spooled.toByteArray(),digest,raw.length);
    }
    private static byte[] validPng(int extraTextBytes)throws IOException{
        var out=new java.io.ByteArrayOutputStream();var d=new java.io.DataOutputStream(out);
        d.write(new byte[]{(byte)137,80,78,71,13,10,26,10});
        pngChunk(d,"IHDR",new byte[]{0,0,0,1,0,0,0,1,8,6,0,0,0});
        var data=new java.io.ByteArrayOutputStream();
        try(var z=new java.util.zip.DeflaterOutputStream(data)){z.write(new byte[]{0,(byte)255,0,0,(byte)255});}
        pngChunk(d,"IDAT",data.toByteArray());
        if(extraTextBytes>0){
            byte[] text=new byte[extraTextBytes];Arrays.fill(text,(byte)'A');text[0]='k';text[1]=0;
            pngChunk(d,"tEXt",text);
        }
        pngChunk(d,"IEND",new byte[0]);
        return out.toByteArray();
    }
    private static void pngChunk(java.io.DataOutputStream out,String name,byte[] data)throws IOException{
        byte[] type=name.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        out.writeInt(data.length);out.write(type);out.write(data);
        var crc=new java.util.zip.CRC32();crc.update(type);crc.update(data);out.writeInt((int)crc.getValue());
    }
    private static final class ArchiveFixture {
        final MemoryFiles disk=new MemoryFiles();
        final OwnedContentStore store;
        final OwnedLibrary library;
        ArchiveFixture()throws IOException {
            disk.version=OwnedContentJournal.CONFIG_SERVICE;
            store=new OwnedContentStore(disk,ArchiveLimits.future(64));
            library=new OwnedLibrary(store);
        }
        Allocation add(String text)throws IOException{
            var data=text.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            var allocation=store.reserve(store.operation(),Kind.RAW_PAGE,data.length);
            try(var writer=store.writer(allocation)){writer.write(data,0,data.length);}
            return allocation;
        }
        Allocation resource()throws IOException{
            return add("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=b\r\n\r\n"
                    +"--b\r\nContent-Type: text/html\r\nContent-Location: https://example.invalid/\r\n\r\n<html>hello</html>"
                    +"\r\n--b\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: binary\r\nContent-ID: <pixel>\r\n\r\n"
                    +"x".repeat(32768)+"abc\r\n--b--\r\n");
        }
    }

    @Test public void v12RawMigrationPreservesLegacyDecoderAfterRestartAndKeepsNewIntakeStrict()throws Exception{
        String raw="MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=b\r\n\r\n"
                +"--b\r\nContent-Type: text/html\r\nContent-Location: https://example.invalid/\r\n\r\n<html>hello</html>"
                +"\r\n--b\r\nContent-Type: text/css\r\nContent-Base: https://blocked.invalid/\r\nContent-ID: <css>\r\n\r\nz\r\n--b--\r\n";
        var disk=new MemoryFiles();disk.version=OwnedContentJournal.CONFIG_SERVICE;
        var store=new OwnedContentStore(disk,ArchiveLimits.LEGACY);var library=new OwnedLibrary(store);
        var bytes=raw.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var a=store.reserve(store.operation(),Kind.RAW_PAGE,bytes.length);
        try(var writer=store.writer(a)){writer.write(bytes,0,bytes.length);}
        library.keep(library.review(a,1));
        disk.parentRetired=true;
        for(int mib:new int[]{128,64}){
            disk.process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),101+mib,204);
            var reopened=new OwnedContentStore(disk,ArchiveLimits.future(mib));
            var current=new OwnedLibrary(reopened);var exact=reopened.find(a.id);
            assertTrue(reopened.storedIdentity(exact,reopened.operation()).legacyRaw);
            var item=current.item(exact);
            assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY.ordinal(),
                    current.category(exact,item.length(),item.digest(),()->false));
            var decision=current.review(exact,2);
            current.openRaw(decision,()->false);
            assertArrayEquals(new byte[]{122},current.frame(decision,false,0));
            assertEquals(2,reopened.status().scopes);
            current.drainRaw(decision);assertEquals(1,reopened.status().scopes);
            assertEquals(0,disk.payloads.values().stream().mapToInt(node->node.handles).sum());
            assertArrayEquals(new byte[]{122},current.frame(decision,false,0));
            current.invalidate();
            var fresh=reopened.reserve(reopened.operation(),Kind.RAW_PAGE,bytes.length);
            try(var writer=reopened.writer(fresh)){writer.write(bytes,0,bytes.length);}
            assertFalse(reopened.storedIdentity(fresh,reopened.operation()).legacyRaw);
            assertThrows(OwnedLibrary.FormatRefused.class,()->current.review(fresh,3));
            current.delete(fresh);assertEquals(1,current.list().length);
            if(mib==64){current.delete(exact);assertTrue(disk.payloads.isEmpty());}
        }
    }
    @Test public void formatOnlyLabelFailureCannotHideOtherRowsOrDowngradeCloseOrIntegrityFailure()throws Exception{
        for(int fault=0;fault<4;fault++){
            var f=new ArchiveFixture();var invalid=f.add("invalid");
            // Publish a storage-only fixture with a valid identity but unparseable content.
            try(var reader=f.store.reader(invalid,f.store.operation())){
                reader.read(0,7);f.store.publishLibraryItem(invalid,reader.finish());
            }
            var good=f.resource();f.library.keep(f.library.review(good,1));
            var item=f.library.item(invalid);
            if(fault==0){
                assertEquals(-1,f.library.category(invalid,7,item.digest(),()->false));
                var normal=f.library.item(good);
                assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY.ordinal(),
                        f.library.category(good,normal.length(),normal.digest(),()->false));
                assertEquals(2,f.library.list().length);
                f.library.delete(invalid);assertEquals(1,f.library.list().length);
            }else{
                if(fault==1)f.disk.node(invalid).bytes[0]^=1;
                if(fault==2)f.disk.onClose=()->{f.disk.onClose=()->f.disk.failClose=true;};
                boolean cancel=fault==3;
                assertThrows(IOException.class,()->f.library.category(invalid,7,item.digest(),()->cancel));
            }
        }
    }
    @Test public void exhaustedActorSlotsRollBackUnattachedProjectionWorkspace()throws Exception{
        var f=new ArchiveFixture();var a=f.resource();f.library.keep(f.library.review(a,1));
        var item=f.library.item(a);var op=f.store.operation();
        var memory=f.store.reserve(op,Kind.PIXEL_WORKSPACE,1024);
        var scopes=new ArrayList<Scope>();
        for(int i=0;i<SCOPE_LIMIT;i++)scopes.add(f.store.memoryActor(memory,op));
        var before=f.store.status();
        assertEquals(-1,f.library.category(a,item.length(),item.digest(),()->false));
        assertEquals(before.pendingBytes,f.store.status().pendingBytes);
        assertEquals(before.allocations,f.store.status().allocations);
        assertEquals(before.scopes,f.store.status().scopes);
        for(var scope:scopes)scope.close();
        f.store.discard(memory);f.store.cleanup(memory);
    }
    @Test public void interruptedDerivedReaderRequiresRetirementAndPreservesOnlyExactKeptBytes()throws Exception{
        var f=new ArchiveFixture();var a=f.resource();var exact=f.library.review(a,1);
        f.library.keep(exact);f.library.openRaw(exact,()->false);
        var before=f.disk.current.clone();assertEquals(2,f.disk.payloads.size());
        f.disk.parentRetired=true;
        f.disk.process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),199,999);
        assertThrows(IOException.class,()->new OwnedContentStore(f.disk,ArchiveLimits.future(64)));
        assertArrayEquals(before,f.disk.current);
        for(var file:f.disk.payloads.values())file.handles=0; // Model actual prior kernel retirement.
        var next=new OwnedContentStore(f.disk,ArchiveLimits.future(64));
        assertEquals(1,f.disk.payloads.size());assertEquals(0,next.status().scopes);
        assertEquals(OwnedContentJournal.capacity(OwnedContentJournal.ARCHIVE_SERVICE),next.status().pendingBytes);
        assertArrayEquals(exact.receipt.sha256(),new OwnedLibrary(next).item(next.find(a.id)).digest());
    }
    @Test public void rawProjectionAtItemLimitPreservesExactOriginalAndDistinguishesCapacity()throws Exception{
        var f=new ArchiveFixture();
        for(int i=0;i<128;i++){
            var allocation=f.add("<!doctype html><html>"+i+"</html>");
            f.library.keep(f.library.review(allocation,i+1));
        }
        var listed=f.library.list();assertEquals(128,listed.length);
        var pending=f.resource();var decision=f.library.review(pending,129);
        assertEquals(Reason.LIMIT,assertThrows(Refused.class,()->f.library.keep(decision)).reason);
        var memory=f.store.reserve(f.store.operation(),Kind.PIXEL_WORKSPACE,57L*1024*1024);
        var first=listed[0];var original=f.store.find(first.id());
        assertEquals(-1,f.library.category(original,first.length(),first.digest(),()->false));
        f.store.discard(memory);f.store.cleanup(memory);
        assertThrows(IOException.class,()->f.library.category(original,first.length(),new byte[32],()->false));
        for(var item:listed)assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID.ordinal(),
                f.library.category(f.store.find(item.id()),item.length(),item.digest(),()->false));
        f.library.delete(original);assertEquals(pending.id,f.library.keep(decision));
        assertEquals(128,f.library.list().length);
        f.disk.failClose=true;
        var last=f.library.item(pending);
        assertThrows(IOException.class,()->f.library.category(pending,last.length(),last.digest(),()->false));
        assertTrue(f.store.status().recoveryBlocked);
    }

    @Test public void rawResourcesRequireExactDecisionShortReadsAndPhysicalRetirement()throws Exception{
        var f=new ArchiveFixture();var allocation=f.resource();f.disk.shortRead=17;
        var decision=f.library.review(allocation,42);
        long pending=f.store.status().pendingBytes;
        assertTrue(f.library.openRaw(decision,()->false)>0);
        assertEquals(2,f.disk.payloads.size());
        assertArrayEquals(new byte[]{97,98,99},f.library.frame(decision,false,1));
        assertEquals(32768,f.library.frame(decision,false,0).length);
        assertArrayEquals(new byte[]{97,98,99},f.library.frame(decision,false,1));
        assertThrows(IOException.class,()->f.library.frame(decision,false,2));
        f.library.closeRaw();assertEquals(1,f.disk.payloads.size());
        assertEquals(pending,f.store.status().pendingBytes);
        assertThrows(IOException.class,()->f.library.frame(decision,false,0));
        assertThrows(IOException.class,()->f.library.openRaw(decision,()->true));
        assertEquals(pending,f.store.status().pendingBytes);
        f.library.openRaw(decision,()->false);f.library.keep(decision);
        f.library.invalidate();assertEquals(1,f.disk.payloads.size());
        assertThrows(IOException.class,()->f.library.frame(decision,false,0));
        f.library.delete(allocation);assertTrue(f.disk.payloads.isEmpty());
    }

    @Test public void rawResourceMutationEofAndUnknownCloseCannotReleaseCharges()throws Exception{
        for(int fault=0;fault<3;fault++){
            var f=new ArchiveFixture();var allocation=f.resource();
            var decision=f.library.review(allocation,1);f.library.openRaw(decision,()->false);
            var file=f.disk.payloads.entrySet().stream().filter(e->e.getKey()!=allocation.id).findFirst().orElseThrow().getValue();
            long before=f.store.status().pendingBytes;
            if(fault==0){f.disk.failClose=true;assertThrows(IOException.class,f.library::closeRaw);}
            else {
                if(fault==1)file.bytes[1]^=1;else f.disk.prematureEof=true;
                assertThrows(IOException.class,()->f.library.frame(decision,false,0));
            }
            assertTrue(f.store.status().recoveryBlocked);
            assertEquals(before,f.store.status().pendingBytes);assertEquals(2,f.disk.payloads.size());
        }
    }

    @Test public void selectionOpenStoresOnlyValidBoundedRastersReleasesWalkWorkspaceAndDrainsOnDemand()throws Exception{
        var f=new ArchiveFixture();
        var initial=f.store.status();
        assertEquals(OwnedContentJournal.capacity(OwnedContentJournal.ARCHIVE_SERVICE),initial.pendingBytes);
        assertEquals(1,initial.allocations);
        assertEquals(0,initial.scopes);
        byte[] goodPng=validPng(40000);
        byte[] oversized=new byte[4*1024*1024+1];Arrays.fill(oversized,(byte)'Z');
        var raw=new java.io.ByteArrayOutputStream();
        raw.write(("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=sel\r\n\r\n"
                +"--sel\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/p\r\n\r\n"
                +"<html><body><p>Hello</p><img src='cid:good'><img src='cid:bad'></body></html>"
                +"\r\n--sel\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\nContent-ID: <good>\r\n\r\n"
                +Base64.getEncoder().encodeToString(goodPng)
                +"\r\n--sel\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\nContent-ID: <bad>\r\n\r\n"
                +Base64.getEncoder().encodeToString(new byte[]{1,2,3,4})
                +"\r\n--sel\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: binary\r\nContent-ID: <big>\r\n\r\n")
                .getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        raw.write(oversized);
        raw.write(("\r\n--sel\r\nContent-Type: font/woff\r\nContent-Transfer-Encoding: binary\r\nContent-ID: <font>\r\n\r\n"
                +"F".repeat(65536)+"\r\n--sel--\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        byte[] wire=raw.toByteArray();
        var allocation=f.store.reserve(f.store.operation(),Kind.RAW_PAGE,wire.length);
        try(var writer=f.store.writer(allocation)){writer.write(wire,0,wire.length);}
        var decision=f.library.review(allocation,1);
        long baseline=f.store.status().pendingBytes;
        int baselineAllocations=f.store.status().allocations;
        int indexLength=f.library.openSelection(decision,()->false);
        assertTrue(indexLength>0);
        // Retained 512 KiB + transient 16 MiB walk workspace + exact sealed ARCHIVE_TEMPORARY raster bytes (NOT S3's 24 MiB display workspace).
        assertEquals(baseline+512L*1024+16L*1024*1024+goodPng.length,f.store.status().pendingBytes);
        assertEquals(2,f.store.status().scopes);
        assertEquals(baselineAllocations+3,f.store.status().allocations);
        assertEquals(2,f.disk.payloads.size());
        var temp=f.disk.payloads.entrySet().stream().filter(e->e.getKey()!=allocation.id).findFirst().orElseThrow().getValue();
        // Only the valid <= 4 MiB PNG is spooled; malformed PNG, > 4 MiB PNG and font are excluded.
        assertEquals(goodPng.length,temp.bytes.length);
        assertArrayEquals(goodPng,temp.bytes);
        // Reader is NOT opened eagerly during openSelection.
        assertEquals(0,f.disk.payloads.values().stream().mapToInt(n->n.handles).sum());
        var index=new java.io.ByteArrayOutputStream();
        for(int i=0;index.size()<indexLength;i++)index.write(f.library.frame(decision,true,i));
        assertEquals(indexLength,index.size());
        f.library.releaseSelectionIndex(decision);
        // 16 MiB walk workspace released immediately; only 512 KiB workspace + sealed ARCHIVE_TEMPORARY remain.
        assertEquals(baseline+512L*1024+goodPng.length,f.store.status().pendingBytes);
        assertEquals(1,f.store.status().scopes);
        assertEquals(baselineAllocations+2,f.store.status().allocations);
        assertThrows(IOException.class,()->f.library.frame(decision,true,0));
        // On-demand frame reads open reader, return exact raster bytes, and drain closes handles.
        var reconstructed=new java.io.ByteArrayOutputStream();
        reconstructed.write(f.library.frame(decision,false,0));
        reconstructed.write(f.library.frame(decision,false,1));
        assertThrows(IOException.class,()->f.library.frame(decision,false,2));
        assertArrayEquals(goodPng,reconstructed.toByteArray());
        assertEquals(baseline+512L*1024+goodPng.length,f.store.status().pendingBytes);
        assertEquals(2,f.store.status().scopes);
        assertEquals(1,temp.handles);
        f.library.drainRaw(decision);
        assertEquals(baseline+512L*1024+goodPng.length,f.store.status().pendingBytes);
        assertEquals(1,f.store.status().scopes);
        assertEquals(0,f.disk.payloads.values().stream().mapToInt(n->n.handles).sum());
        // Reader reopens on demand after drain.
        assertEquals(32768,f.library.frame(decision,false,0).length);
        assertEquals(2,f.store.status().scopes);
        assertEquals(1,temp.handles);
        f.library.invalidate();
        assertEquals(1,f.disk.payloads.size());
        assertEquals(baseline,f.store.status().pendingBytes);
        assertEquals(0,f.store.status().scopes);
        assertEquals(baselineAllocations,f.store.status().allocations);
        f.library.delete(allocation);assertTrue(f.disk.payloads.isEmpty());
        var settled=f.store.status();
        assertEquals(initial.pendingBytes,settled.pendingBytes);
        assertEquals(initial.keptBytes,settled.keptBytes);
        assertEquals(initial.keptItems,settled.keptItems);
        assertEquals(initial.allocations,settled.allocations);
        assertEquals(initial.scopes,settled.scopes);
        assertEquals(initial.tombstones,settled.tombstones);
    }

    @Test public void selectionWithoutValidRastersDiscardsEmptyTemporaryImmediately()throws Exception{
        var f=new ArchiveFixture();
        var allocation=f.add("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=nr\r\n\r\n"
                +"--nr\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/\r\n\r\n"
                +"<html><body><p>Text only</p></body></html>"
                +"\r\n--nr\r\nContent-Type: font/woff\r\nContent-Transfer-Encoding: binary\r\nContent-ID: <f>\r\n\r\n"
                +"x".repeat(4096)+"\r\n--nr--\r\n");
        var decision=f.library.review(allocation,1);
        long baseline=f.store.status().pendingBytes;
        int indexLength=f.library.openSelection(decision,()->false);
        assertTrue(indexLength>0);
        // No ARCHIVE_TEMPORARY kept on disk when 0 valid rasters were spooled; only 512 KiB + 16 MiB workspaces charged.
        assertEquals(1,f.disk.payloads.size());
        assertEquals(baseline+512L*1024+16L*1024*1024,f.store.status().pendingBytes);
        assertEquals(2,f.store.status().scopes);
        f.library.releaseSelectionIndex(decision);
        assertEquals(baseline+512L*1024,f.store.status().pendingBytes);
        assertEquals(1,f.store.status().scopes);
        assertThrows(IOException.class,()->f.library.frame(decision,false,0));
        f.library.drainRaw(decision);
        f.library.invalidate();
        assertEquals(baseline,f.store.status().pendingBytes);
        assertEquals(0,f.store.status().scopes);
        f.library.delete(allocation);assertTrue(f.disk.payloads.isEmpty());
    }

    @Test public void selectionCancellationAndLegacyContentBaseRefusalLeaveNoTemporaryOrWorkspaceLeak()throws Exception{
        var f=new ArchiveFixture();
        byte[] goodPng=validPng(128);
        var allocation=f.add("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=c\r\n\r\n"
                +"--c\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/\r\n\r\n"
                +"<html><body><img src='cid:p'></body></html>"
                +"\r\n--c\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\nContent-ID: <p>\r\n\r\n"
                +Base64.getEncoder().encodeToString(goodPng)+"\r\n--c--\r\n");
        var decision=f.library.review(allocation,1);
        long baseline=f.store.status().pendingBytes;
        int baselineAllocations=f.store.status().allocations;
        assertThrows(IOException.class,()->f.library.openSelection(decision,()->true));
        assertEquals(1,f.disk.payloads.size());
        assertEquals(baseline,f.store.status().pendingBytes);
        assertEquals(baselineAllocations,f.store.status().allocations);
        assertEquals(0,f.store.status().scopes);
        var cancelled=new java.util.concurrent.atomic.AtomicBoolean();
        f.disk.onRead=()->cancelled.set(true);
        assertThrows(IOException.class,()->f.library.openSelection(decision,cancelled::get));
        f.disk.onRead=()->{};
        assertEquals(1,f.disk.payloads.size());
        assertEquals(baseline,f.store.status().pendingBytes);
        assertEquals(baselineAllocations,f.store.status().allocations);
        assertEquals(0,f.store.status().scopes);
        f.library.invalidate();f.library.delete(allocation);

        // Legacy v12 migrated Raw with non-root Content-Base opens for Raw display, but selection refuses it.
        String legacyRaw="MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=b\r\n\r\n"
                +"--b\r\nContent-Type: text/html\r\nContent-Location: https://example.invalid/\r\n\r\n<html>hello</html>"
                +"\r\n--b\r\nContent-Type: text/css\r\nContent-Base: https://blocked.invalid/\r\nContent-ID: <css>\r\n\r\nz\r\n--b--\r\n";
        var disk=new MemoryFiles();disk.version=OwnedContentJournal.CONFIG_SERVICE;
        var v12=new OwnedContentStore(disk,ArchiveLimits.LEGACY);var lib12=new OwnedLibrary(v12);
        byte[] rawBytes=legacyRaw.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var oldAlloc=v12.reserve(v12.operation(),Kind.RAW_PAGE,rawBytes.length);
        try(var w=v12.writer(oldAlloc)){w.write(rawBytes,0,rawBytes.length);}
        lib12.keep(lib12.review(oldAlloc,1));
        disk.parentRetired=true;
        disk.process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),201,301);
        var v13=new OwnedContentStore(disk);
        var lib13=new OwnedLibrary(v13);var exact=v13.find(oldAlloc.id);
        var d13=lib13.review(exact,2);
        long pendingBefore=v13.status().pendingBytes;
        assertThrows(OwnedLibrary.FormatRefused.class,()->lib13.openSelection(d13,()->false));
        assertEquals(1,disk.payloads.size());
        assertEquals(pendingBefore,v13.status().pendingBytes);
        assertEquals(0,v13.status().scopes);
    }

    @Test public void selectionTemporaryMutationEofAndCloseFailureBlockRecoveryAndRetainCharges()throws Exception{
        byte[] goodPng=validPng(40000);
        String wire="MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=m\r\n\r\n"
                +"--m\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/\r\n\r\n"
                +"<html><body><img src='cid:p'></body></html>"
                +"\r\n--m\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\nContent-ID: <p>\r\n\r\n"
                +Base64.getEncoder().encodeToString(goodPng)+"\r\n--m--\r\n";
        for(int fault=0;fault<3;fault++){
            var f=new ArchiveFixture();var allocation=f.add(wire);
            var decision=f.library.review(allocation,1);
            f.library.openSelection(decision,()->false);
            f.library.releaseSelectionIndex(decision);
            var file=f.disk.payloads.entrySet().stream().filter(e->e.getKey()!=allocation.id).findFirst().orElseThrow().getValue();
            long before=f.store.status().pendingBytes;
            if(fault==0){
                assertEquals(32768,f.library.frame(decision,false,0).length);
                f.disk.failClose=true;
                assertThrows(IOException.class,f.library::closeRaw);
            }else{
                if(fault==1)file.bytes[1]^=1;else f.disk.prematureEof=true;
                assertThrows(IOException.class,()->f.library.frame(decision,false,0));
            }
            assertTrue(f.store.status().recoveryBlocked);
            assertEquals(before,f.store.status().pendingBytes);
            assertEquals(2,f.disk.payloads.size());
        }
    }

    @Test public void reviewAndOpenSelectionSinglePassCoversSuccessCancelAndRefusal()throws Exception{
        var f=new ArchiveFixture();
        var initial=f.store.status();
        byte[] goodPng=validPng(40000);
        var allocation=f.add("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=sp\r\n\r\n"
                +"--sp\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/\r\n\r\n"
                +"<html><body><p>Single pass</p><img src='cid:p'></body></html>"
                +"\r\n--sp\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\nContent-ID: <p>\r\n\r\n"
                +Base64.getEncoder().encodeToString(goodPng)+"\r\n--sp--\r\n");
        long baseline=f.store.status().pendingBytes;
        int baselineAllocations=f.store.status().allocations;
        // Cancelled single-pass reviewAndOpenSelection leaves no leaked workspace or temporary file.
        assertThrows(IOException.class,()->f.library.reviewAndOpenSelection(allocation,1,()->true));
        assertEquals(1,f.disk.payloads.size());
        assertEquals(baseline,f.store.status().pendingBytes);
        assertEquals(baselineAllocations,f.store.status().allocations);
        assertEquals(0,f.store.status().scopes);
        // Successful single-pass reviewAndOpenSelection mints decision and spools only valid rasters.
        var opened=f.library.reviewAndOpenSelection(allocation,2,()->false);
        assertTrue(opened.indexLength()>0);
        assertEquals(baseline+512L*1024+16L*1024*1024+goodPng.length,f.store.status().pendingBytes);
        assertEquals(2,f.store.status().scopes);
        f.library.releaseSelectionIndex(opened.decision());
        assertEquals(baseline+512L*1024+goodPng.length,f.store.status().pendingBytes);
        assertEquals(1,f.store.status().scopes);
        var out=new java.io.ByteArrayOutputStream();
        out.write(f.library.frame(opened.decision(),false,0));
        out.write(f.library.frame(opened.decision(),false,1));
        assertArrayEquals(goodPng,out.toByteArray());
        f.library.drainRaw(opened.decision());
        assertEquals(1,f.store.status().scopes);
        f.library.invalidate();
        assertEquals(baseline,f.store.status().pendingBytes);
        assertEquals(0,f.store.status().scopes);
        f.library.delete(allocation);
        assertEquals(initial.pendingBytes,f.store.status().pendingBytes);
        assertEquals(initial.allocations,f.store.status().allocations);
        assertTrue(f.disk.payloads.isEmpty());
        // Format error throws FormatRefused with zero leaked workspace/files.
        var bad=f.add("not-an-archive");
        long badBaseline=f.store.status().pendingBytes;
        assertThrows(OwnedLibrary.FormatRefused.class,()->f.library.reviewAndOpenSelection(bad,3,()->false));
        assertEquals(1,f.disk.payloads.size());
        assertEquals(badBaseline,f.store.status().pendingBytes);
        assertEquals(0,f.store.status().scopes);
        f.library.delete(bad);
        assertEquals(initial.pendingBytes,f.store.status().pendingBytes);
        assertEquals(initial.allocations,f.store.status().allocations);
        assertTrue(f.disk.payloads.isEmpty());
    }

    @Test public void mimeVersionMalformedAndRepeatedRefusedThroughBothReviewAndSelectionOpenWithoutLeak()throws Exception{
        var f=new ArchiveFixture();
        var initial=f.store.status();
        byte[] goodPng=validPng(128);
        String body="Content-Type: multipart/related; boundary=mv\r\n\r\n"
                +"--mv\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.invalid/\r\n\r\n"
                +"<html><body><p>Version test</p><img src='cid:p'></body></html>"
                +"\r\n--mv\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\nContent-ID: <p>\r\n\r\n"
                +Base64.getEncoder().encodeToString(goodPng)+"\r\n--mv--\r\n";
        long rev=1;
        for(String header:new String[]{"MIME-Version: 2.0\r\n","MIME-Version: 1.0\r\nMIME-Version: 1.0\r\n"}){
            var allocation=f.add(header+body);
            long baseline=f.store.status().pendingBytes;
            int baselineAllocations=f.store.status().allocations;
            final long r1=rev++;
            assertThrows(OwnedLibrary.FormatRefused.class,()->f.library.review(allocation,r1,()->false));
            assertEquals(1,f.disk.payloads.size());
            assertEquals(baseline,f.store.status().pendingBytes);
            assertEquals(baselineAllocations,f.store.status().allocations);
            assertEquals(0,f.store.status().scopes);
            final long r2=rev++;
            assertThrows(OwnedLibrary.FormatRefused.class,()->f.library.reviewAndOpenSelection(allocation,r2,()->false));
            assertEquals(1,f.disk.payloads.size());
            assertEquals(baseline,f.store.status().pendingBytes);
            assertEquals(baselineAllocations,f.store.status().allocations);
            assertEquals(0,f.store.status().scopes);
            f.library.delete(allocation);
            assertEquals(initial.pendingBytes,f.store.status().pendingBytes);
            assertEquals(initial.allocations,f.store.status().allocations);
            assertTrue(f.disk.payloads.isEmpty());
        }
    }

    @Test public void failedOverflowAbandonRemovalAndDirectoryForceRetainChargesAndBlockRecovery()throws Exception{
        for(int fault=0;fault<2;fault++){
            var f=new ArchiveFixture();
            var target=f.store.reserve(f.store.operation(),Kind.SELECTED_POST,SelectedPostCodec.MAX_PACKAGE_BYTES);
            try(var writer=f.store.writer(target)){writer.write(POST,0,POST.length);}
            var derivative=f.store.reserve(f.store.operation(),Kind.DERIVATIVE,1024);
            try(var writer=f.store.writer(derivative)){writer.write(new byte[]{1,2,3,4},0,4);}
            long expectedTargetCharge=f.store.usage(target).chargedBytes;
            long pendingBefore=f.store.status().pendingBytes;
            if(fault==0)f.disk.failRemove=true;
            else f.disk.failDirectoryAfterRemove=true;
            assertThrows(IOException.class,()->f.library.delete(target));
            f.disk.failRemove=false;
            f.disk.failDirectoryAfterRemove=false;
            var status=f.store.status();
            assertTrue("Failed removal/directory force must block recovery",status.recoveryBlocked);
            assertEquals("Failed abandonment must retain all pending charges",pendingBefore,status.pendingBytes);
            assertTrue("Failed abandonment must leave durable tombstone",status.tombstones>=1);
            assertEquals("No item may be published on failed overflow abandonment",0,status.keptItems);
            assertFalse(f.store.usage(target).published);
            assertFalse(f.store.usage(target).kept);
            assertEquals(Reason.RECOVERY_BLOCKED,assertThrows(Refused.class,f.library::list).reason);
            var journal=OwnedContentJournal.decode(f.disk.current);
            assertNotEquals(0,journal.state.flags&2);
            assertEquals(0,journal.state.entries.stream().filter(e->(e.flags&(4|2048))!=0).count());
            var entry=journal.state.entries.stream().filter(e->e.id==target.id).findFirst().orElseThrow();
            assertEquals(Kind.SELECTED_POST.ordinal(),entry.kind);
            assertEquals(expectedTargetCharge,entry.charged);
            assertNotEquals(0,entry.flags&8);
            assertNotEquals(0,entry.flags&32);
            assertNotEquals(0,entry.flags&64);
        }
    }

    @Test public void invalidateAndRawCloseUnderBlockedRecoveryCloseOwnedHandlesWithoutReleasingCharges()throws Exception{
        var f=new ArchiveFixture();
        var kept=f.store.reserve(f.store.operation(),Kind.SELECTED_POST,POST.length);
        try(var writer=f.store.writer(kept)){writer.write(POST,0,POST.length);}
        var keptDecision=f.library.review(kept,1);
        assertEquals(kept.id,f.library.keep(keptDecision));
        f.library.invalidate();

        var rawAlloc=f.resource();
        var rawDecision=f.library.review(rawAlloc,2);
        assertTrue(f.library.openRaw(rawDecision,()->false)>0);
        assertEquals(32768,f.library.frame(rawDecision,false,0).length);
        var tempNode=f.disk.payloads.entrySet().stream()
                .filter(e->e.getKey()!=kept.id && e.getKey()!=rawAlloc.id)
                .findFirst().orElseThrow().getValue();
        assertEquals(1,tempNode.handles);

        var openAlloc=f.store.reserve(f.store.operation(),Kind.RAW_PAGE,65536);
        var openWriter=f.store.writer(openAlloc);
        openWriter.write(new byte[]{1,2,3,4},0,4);
        assertEquals(1,f.disk.node(openAlloc).handles);

        var doomed=f.store.reserve(f.store.operation(),Kind.SELECTED_POST,POST.length);
        try(var writer=f.store.writer(doomed)){writer.write(POST,0,POST.length);}

        long pendingBefore=f.store.status().pendingBytes;
        long keptBefore=f.store.status().keptBytes;
        int payloadsBefore=f.disk.payloads.size();
        f.disk.failRemove=true;
        assertThrows(IOException.class,()->f.library.delete(doomed));
        f.disk.failRemove=false;
        assertTrue(f.store.status().recoveryBlocked);
        assertFalse(f.store.status().ownerLost);
        assertEquals(Reason.RECOVERY_BLOCKED,assertThrows(Refused.class,f.store::allocations).reason);

        assertEquals(Reason.RECOVERY_BLOCKED,assertThrows(Refused.class,f.library::invalidate).reason);
        assertEquals("Derived temporary reader handle must close under blocked recovery",0,tempNode.handles);
        assertThrows(IOException.class,()->f.library.frame(rawDecision,false,0));

        openWriter.close();
        assertEquals("Open writer handle must close under blocked recovery",0,f.disk.node(openAlloc).handles);
        assertFalse(f.store.usage(openAlloc).sealed);
        assertEquals(65536,f.store.usage(openAlloc).chargedBytes);
        assertEquals(0,f.store.status().scopes);

        assertEquals(pendingBefore,f.store.status().pendingBytes);
        assertEquals(keptBefore,f.store.status().keptBytes);
        assertEquals(payloadsBefore,f.disk.payloads.size());

        f.store.ownerLost();
        assertTrue(f.store.status().ownerLost);
        assertTrue(f.store.status().recoveryBlocked);
        assertEquals(2,OwnedContentJournal.decode(f.disk.current).state.flags);
        assertEquals(Reason.RECOVERY_BLOCKED,assertThrows(Refused.class,f.library::invalidate).reason);
        assertEquals(pendingBefore,f.store.status().pendingBytes);
        assertEquals(keptBefore,f.store.status().keptBytes);

        f.disk.parentRetired=true;
        f.disk.process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),299,399);
        var recovered=new OwnedContentStore(f.disk,ArchiveLimits.future(64));
        assertFalse(recovered.status().recoveryBlocked);
        assertFalse(recovered.status().ownerLost);
        assertEquals(0,recovered.status().scopes);
        assertEquals(OwnedContentJournal.capacity(OwnedContentJournal.ARCHIVE_SERVICE),recovered.status().pendingBytes);
        assertEquals(keptBefore,recovered.status().keptBytes);
        assertEquals(1,recovered.status().keptItems);
        assertEquals(1,f.disk.payloads.size());
        var listed=new OwnedLibrary(recovered).list();
        assertEquals(1,listed.length);
        assertEquals(kept.id,listed[0].id());
        assertArrayEquals(OwnedContentJournal.sha256().digest(POST),listed[0].digest());
    }

    @Test public void invalidateUnderBlockedRecoveryClosesMetadataActorAndFencesDecision()throws Exception{
        var f=new ArchiveFixture();
        var post=f.store.reserve(f.store.operation(),Kind.SELECTED_POST,POST.length);
        try(var writer=f.store.writer(post)){writer.write(POST,0,POST.length);}
        var decision=f.library.review(post,1);
        assertEquals(1,f.store.status().scopes);

        var doomed=f.store.reserve(f.store.operation(),Kind.RAW_PAGE,4);
        try(var writer=f.store.writer(doomed)){writer.write(new byte[]{1,2,3,4},0,4);}
        long pendingBefore=f.store.status().pendingBytes;
        f.disk.failRemove=true;
        assertThrows(IOException.class,()->f.library.delete(doomed));
        f.disk.failRemove=false;
        assertTrue(f.store.status().recoveryBlocked);

        assertEquals(Reason.RECOVERY_BLOCKED,assertThrows(Refused.class,f.library::invalidate).reason);
        assertEquals("Decision metadata actor must close under blocked recovery",0,f.store.status().scopes);
        assertEquals("Decision metadata charge must remain retained",pendingBefore,f.store.status().pendingBytes);
        assertThrows(IOException.class,()->f.library.description(decision));
        assertThrows(IOException.class,()->f.library.keep(decision));

        assertEquals(Reason.RECOVERY_BLOCKED,assertThrows(Refused.class,f.library::invalidate).reason);
        assertEquals(pendingBefore,f.store.status().pendingBytes);
    }
    private static final class MemoryFiles implements OwnedContentStore.Files {
        final HashMap<Long, Node> payloads = new HashMap<>(); byte[] current; Node next; long inode = 10;
        int commits,version=8,reconciliations,uiProofs; boolean failReplace,parentRetired,uiRetired;
        OwnedContentJournal.ProcessIdentity process=new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(),100,200);
        int openCalls, readCalls, closeCalls, maximumRead, shortRead = Integer.MAX_VALUE;
        int identitySnapshots, identityChecks; boolean directIdentity;
        boolean prematureEof, surplus, failClose, failOpen, ioFailure, invalidCount, failDirectory, failRemove, failDirectoryAfterRemove, failNextDirectory; RuntimeException readFailure;
        Runnable onOpen = () -> {}, onClose = () -> {}, onEof = () -> {}, onRead = () -> {};
        Node node(Allocation allocation) { return payloads.get(allocation.id); }
        @Override public void requireArchiveSpace(long outstanding){}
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
        @Override public void forceDirectory() throws IOException {
            if (failNextDirectory) { failNextDirectory = false; throw new IOException("synthetic directory barrier failure"); }
            if (failDirectory) throw new IOException("synthetic directory barrier failure");
        }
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
                @Override public int readAt(long position,byte[] bytes,int offset,int length)throws IOException{
                    cursor=Math.toIntExact(position);return read(bytes,offset,length);
                }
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
            if (failRemove) throw new IOException("synthetic removal failure");
            final var node = payloads.get(allocation);
            if(node==null && identity==null)return;
            if (node == null || identity == null || node.device != identity[0] || node.inode != identity[1]
                    || node.bytes.length > maximum || node.handles != 0) throw new IOException("synthetic removal refused");
            payloads.remove(allocation);
            if (failDirectoryAfterRemove) failNextDirectory = true;
        }
    }
    private static final class Node {
        byte[] bytes = new byte[0]; long device = 1, inode; int handles;
        Node(long inode) { this.inode = inode; }
    }
}
