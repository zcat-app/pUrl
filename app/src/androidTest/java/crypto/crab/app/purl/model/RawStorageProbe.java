package crypto.crab.app.purl.model;

import android.os.IBinder;
import android.os.Parcel;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static crypto.crab.app.purl.model.OwnedContentService.*;
import static org.junit.Assert.*;

/** Isolated instrumentation only. Observe the real durable journal and place
 * one gate on the original client's transport without changing app code. */
public final class RawStorageProbe {
    private RawStorageProbe(){}
    public record Balance(int version,long pending,int actors,int files,int temporary,int derivedReaders,int legacy,int renderers){}
    public static Balance balance()throws IOException{
        var dir=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getNoBackupFilesDir(),"owned-content-v1");
        var g=OwnedContentJournal.decode(Files.readAllBytes(new File(dir,"current").toPath()));
        long pending=0;int temporary=0,readers=0,legacy=0,renderers=0;
        for(var e:g.state.entries){
            if((e.flags&4)==0)pending+=e.charged;
            if((e.flags&OwnedContentJournal.LEGACY_RAW)!=0)legacy++;
            if(e.kind==OwnedContentLedger.Kind.ARCHIVE_TEMPORARY.ordinal()){
                temporary++;
                var file=new File(dir,String.format(java.util.Locale.ROOT,"p-%016x",e.id));
                assertTrue(file.isFile());assertEquals(e.actual,file.length());
                for(var actor:g.state.actors)if(actor.allocation==e.id && actor.role==OwnedContentLedger.Role.READER.ordinal())readers++;
            }
        }
        for(var actor:g.state.actors)if(actor.holder!=null && actor.holder.policy==OwnedContentJournal.UI_RENDERER_POLICY)renderers++;
        var files=dir.list((parent,name)->name.matches("p-[0-9a-f]{16}"));
        assertNotNull(files);
        return new Balance(g.version,pending,g.state.actors.size(),files.length,temporary,readers,legacy,renderers);
    }
    public static long nonArchivePending()throws IOException{
        var dir=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getNoBackupFilesDir(),"owned-content-v1");
        var g=OwnedContentJournal.decode(Files.readAllBytes(new File(dir,"current").toPath()));
        long bytes=0;
        for(var e:g.state.entries){
            if((e.flags&4)==0 && e.kind!=OwnedContentLedger.Kind.RAW_PAGE.ordinal()
                    && e.kind!=OwnedContentLedger.Kind.ARCHIVE_TEMPORARY.ordinal())bytes+=e.charged;
        }
        return bytes;
    }
    public static long archiveTemporaryBytes()throws IOException{
        var dir=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getNoBackupFilesDir(),"owned-content-v1");
        var g=OwnedContentJournal.decode(Files.readAllBytes(new File(dir,"current").toPath()));
        long bytes=0;
        for(var e:g.state.entries){
            if(e.kind==OwnedContentLedger.Kind.ARCHIVE_TEMPORARY.ordinal())bytes+=e.charged;
        }
        return bytes;
    }
    public static final long SOURCE_POOL_BYTES=OwnedContentService.SOURCE_POOL_RESERVATION;
    public static void assertRetiredWorker()throws IOException{
        var dir=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getNoBackupFilesDir(),"owned-content-v1");
        var g=OwnedContentJournal.decode(Files.readAllBytes(new File(dir,"current").toPath()));
        assertNull("Durable worker must be retired",g.state.worker);
        assertEquals("Storage recovery must not be blocked",0,g.state.flags&2);
        for(var e:g.state.entries){
            assertEquals("Unexpected tombstone/uncertain/cleanup flags on entry "+e.id+" kind="+e.kind,
                    0,e.flags&(8|16|64|1024));
        }
    }
    public static long sourcePoolBytes()throws IOException{
        var dir=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getNoBackupFilesDir(),"owned-content-v1");
        var g=OwnedContentJournal.decode(Files.readAllBytes(new File(dir,"current").toPath()));
        int count=0;
        for(var e:g.state.entries){
            if(e.kind==OwnedContentLedger.Kind.TRANSFER_COPY.ordinal() && (e.flags&4)==0){
                count++;
                assertEquals(OwnedContentService.SOURCE_POOL_RESERVATION,e.charged);
                assertEquals(0,e.actual);
                assertEquals(0,e.flags);
                assertEquals(0,e.pendingMaximum);
                for(var actor:g.state.actors)assertNotEquals("Persistent sourcePool must have no live actors",e.id,actor.allocation);
            }
        }
        assertTrue("At most one persistent Coordinator sourcePool may exist, found "+count,count<=1);
        return count==1?OwnedContentService.SOURCE_POOL_RESERVATION:0L;
    }
    /** Strictly verifies every durable journal entry, actor and worker on an open, empty Library screen.
     * Only journal infrastructure, libraryPool (512 KiB), base UI memory (512 KiB, 1 UI_SERVICE actor),
     * and at most one persistent Coordinator sourcePool (SOURCE_POOL_RESERVATION, 0 actors, 0 files) may exist. */
    public static void assertSettledEmptyLibrary(Balance baseline)throws IOException{
        var dir=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getNoBackupFilesDir(),"owned-content-v1");
        var g=OwnedContentJournal.decode(Files.readAllBytes(new File(dir,"current").toPath()));
        assertRetiredWorker();
        int infra=0,libPools=0,uiBase=0,sourcePools=0;
        for(var e:g.state.entries){
            int entryActors=0;
            for(var actor:g.state.actors)if(actor.allocation==e.id)entryActors++;
            if(e.flags==256 && e.kind==OwnedContentLedger.Kind.METADATA.ordinal()){
                infra++;
                assertEquals(OwnedContentJournal.capacity(g.version),e.charged);
                assertEquals(0,e.actual);assertEquals(0,e.pendingMaximum);assertEquals(0,entryActors);
            }else if(e.flags==0 && e.kind==OwnedContentLedger.Kind.METADATA.ordinal()){
                libPools++;
                assertEquals(512L*1024,e.charged);
                assertEquals(0,e.actual);assertEquals(0,e.pendingMaximum);assertEquals(0,entryActors);
            }else if(e.flags==0 && e.kind==OwnedContentLedger.Kind.PIXEL_WORKSPACE.ordinal()){
                uiBase++;
                assertEquals(512L*1024,e.charged);
                assertEquals(0,e.actual);assertEquals(0,e.pendingMaximum);assertEquals(1,entryActors);
                for(var actor:g.state.actors)if(actor.allocation==e.id){
                    assertNotNull(actor.holder);
                    assertEquals(OwnedContentJournal.UI_SERVICE,actor.holder.policy);
                    assertFalse(actor.cancelled);
                }
            }else if(e.flags==0 && e.kind==OwnedContentLedger.Kind.TRANSFER_COPY.ordinal()){
                sourcePools++;
                assertEquals(OwnedContentService.SOURCE_POOL_RESERVATION,e.charged);
                assertEquals(0,e.actual);assertEquals(0,e.pendingMaximum);assertEquals(0,entryActors);
            }else{
                fail("Leaked durable journal entry in empty library: id="+e.id
                        +" kind="+OwnedContentLedger.Kind.values()[e.kind]
                        +" flags="+e.flags+" charged="+e.charged+" actual="+e.actual);
            }
        }
        assertEquals(1,infra);
        assertEquals(1,libPools);
        assertEquals(1,uiBase);
        assertTrue(sourcePools==0 || sourcePools==1);
        assertEquals(1,g.state.actors.size());
        var now=balance();
        assertEquals(baseline.version(),now.version());
        assertEquals(baseline.actors(),now.actors());
        assertEquals(0,now.files());
        assertEquals(0,now.temporary());
        assertEquals(0,now.derivedReaders());
        assertEquals(0,now.renderers());
        long exactTotal=OwnedContentJournal.capacity(g.version)+2L*512*1024
                +(sourcePools==1?OwnedContentService.SOURCE_POOL_RESERVATION:0L);
        assertEquals(exactTotal,now.pending());
        long expectedPending=baseline.pending()
                +(sourcePools==1 && baseline.pending()<OwnedContentService.SOURCE_POOL_RESERVATION
                ?OwnedContentService.SOURCE_POOL_RESERVATION:0L);
        assertEquals(expectedPending,now.pending());
    }
    public static void assertFailedCleanupRetained(long allocationId,long expectedCharged)throws IOException{
        var dir=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getNoBackupFilesDir(),"owned-content-v1");
        var g=OwnedContentJournal.decode(Files.readAllBytes(new File(dir,"current").toPath()));
        assertNotEquals("Failed overflow abandonment must block storage recovery",0,g.state.flags&2);
        OwnedContentJournal.Entry matched=null;
        for(var e:g.state.entries)if(e.id==allocationId){matched=e;break;}
        assertNotNull("Failed-removal SELECTED_POST entry must remain in durable journal",matched);
        assertEquals(OwnedContentLedger.Kind.SELECTED_POST.ordinal(),matched.kind);
        assertEquals("Failed-removal entry must not be kept or published",0,matched.flags&(4|2048));
        assertNotEquals("Entry must carry durable tombstone flag",0,matched.flags&8);
        assertNotEquals("Entry must carry durable blocked flag",0,matched.flags&32);
        assertNotEquals("Entry must carry durable cleanupFailed flag",0,matched.flags&64);
        assertEquals("Entry must retain exact charged bytes",expectedCharged,matched.charged);
        assertEquals(expectedCharged,matched.actual);
    }
    public enum Point{
        BEFORE_BEGIN(LIBRARY_BEGIN),CATEGORY(RAW_CATEGORY),OPEN(RAW_OPEN),SELECT_OPEN(RAW_SELECT_REVIEW),INDEX(RAW_INDEX),FRAME(RAW_FRAME),REFUSAL(RAW_FRAME),ABANDON_FAIL(LIBRARY_ABANDON),MEMORY_END(LIBRARY_MEMORY_END),TRACE(-1);
        final int command;Point(int command){this.command=command;}
    }
    public static final class Gate implements AutoCloseable{
        private final CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1),
                cancelled=new CountDownLatch(1),drained=new CountDownLatch(1);
        private final AtomicBoolean armed=new AtomicBoolean(true);
        private final Field endpoint;
        private final OwnedLibraryClient client;
        private final IBinder original;
        public final java.util.Set<Integer> frames=ConcurrentHashMap.newKeySet();
        public volatile int indexBlocks;
        public volatile int deletes;
        public volatile long abandonedId;
        private volatile File heldOriginal,heldBackup;
        public Gate(OwnedLibraryClient client,Point point)throws Exception{
            this.client=client;
            endpoint=OwnedLibraryClient.class.getDeclaredField("endpoint");endpoint.setAccessible(true);
            original=(IBinder)endpoint.get(client);
            var proxy=Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{IBinder.class},(ignored,method,args)->{
                try{
                    if(!method.getName().equals("transact"))return method.invoke(original,args);
                    int code=(Integer)args[0];
                    if(code==LIBRARY_CANCEL_TRANSACTION)cancelled.countDown();
                    if(code!=LIBRARY_TRANSACTION)return method.invoke(original,args);
                    var p=(Parcel)args[1];int at=p.dataPosition();int command,number=-1;long abandonId=-1;
                    try{
                        p.setDataPosition(0);assertEquals(MAGIC,p.readInt());assertEquals(7,p.readInt());
                        p.readStrongBinder();p.readLong();p.readLong();p.readLong();
                        var in=new DataInputStream(new ByteArrayInputStream(p.createByteArray()));
                        command=in.readInt();
                        if(command==RAW_FRAME || command==RAW_INDEX){
                            in.skipBytes(in.available()-4);number=in.readInt();
                        }else if(command==LIBRARY_ABANDON){
                            abandonId=in.readLong();
                        }
                    }finally{p.setDataPosition(at);}
                    if(command==RAW_FRAME)frames.add(number);
                    if(command==RAW_INDEX)indexBlocks++;
                    if(point==Point.ABANDON_FAIL && command==LIBRARY_ABANDON && abandonId>0){
                        var dir=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getNoBackupFilesDir(),"owned-content-v1");
                        var g=OwnedContentJournal.decode(Files.readAllBytes(new File(dir,"current").toPath()));
                        for(var e:g.state.entries){
                            if(e.id==abandonId && e.kind==OwnedContentLedger.Kind.SELECTED_POST.ordinal()
                                    && armed.compareAndSet(true,false)){
                                abandonedId=abandonId;
                                var orig=new File(dir,String.format(java.util.Locale.ROOT,"p-%016x",abandonId));
                                var backup=new File(dir.getParentFile(),"s4-held-payload");
                                if(backup.exists())backup.delete();
                                android.system.Os.rename(orig.getPath(),backup.getPath());
                                heldOriginal=orig;heldBackup=backup;
                                entered.countDown();
                                break;
                            }
                        }
                        return method.invoke(original,args);
                    }
                    boolean selected=command==point.command && (command!=RAW_INDEX || number==1)
                            && armed.compareAndSet(true,false);
                    if(selected && command==RAW_FRAME){
                        hold(); // Real WebView read is waiting before storage dispatch.
                        if(point==Point.REFUSAL){assertTrue(original.isBinderAlive());return false;}
                    }
                    if(selected && point==Point.BEFORE_BEGIN)hold(); // Frozen request, before independent storage admission.
                    var result=method.invoke(original,args);
                    if(command==LIBRARY_DELETE && Boolean.TRUE.equals(result))deletes++;
                    if(selected && command!=RAW_FRAME && point!=Point.BEFORE_BEGIN)hold(); // Real reply awaiting delivery.
                    if(command==RAW_DRAIN)drained.countDown();
                    return result;
                }catch(InvocationTargetException failure){throw failure.getCause();}
            });
            endpoint.set(client,proxy);
        }
        public long heldLength(){var b=heldBackup;return b!=null && b.isFile()?b.length():-1L;}
        public void restoreHeld(){
            var orig=heldOriginal;var backup=heldBackup;
            heldOriginal=null;heldBackup=null;
            if(orig!=null && backup!=null && backup.exists()){
                try{android.system.Os.rename(backup.getPath(),orig.getPath());}
                catch(Throwable ignored){backup.delete();}
            }
        }
        private void hold(){
            entered.countDown();
            boolean interrupted=false;
            long deadline=android.os.SystemClock.elapsedRealtime()+90000;
            try{
                while(true)try{
                    assertTrue("Held transaction deadline",release.await(Math.max(0,deadline-android.os.SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS));
                    return;
                }catch(InterruptedException wait){interrupted=true;}
            }finally{if(interrupted)Thread.currentThread().interrupt();}
        }
        public void await()throws Exception{assertTrue("Transaction not reached",entered.await(60,TimeUnit.SECONDS));}
        public void cancellation()throws Exception{assertTrue("Cancellation not sent",cancelled.await(10,TimeUnit.SECONDS));}
        public void release(){release.countDown();}
        public void assertDrained()throws Exception{assertTrue(drained.await(10,TimeUnit.SECONDS));}
        public void assertBlocked(){assertEquals(1,drained.getCount());}
        public boolean alive(){return original.isBinderAlive();}
        @Override public void close()throws IllegalAccessException{release();endpoint.set(client,original);}
    }
}
