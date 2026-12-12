package crypto.crab.app.purl.model;

import static org.junit.Assert.*;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import io.realm.Realm;
import io.realm.RealmConfiguration;

@RunWith(AndroidJUnit4.class)
public class BookmarkTransferDaoTest {
    private File directory;
    private RealmConfiguration previous, configuration;
    @Before public void setUp() throws Exception {
        directory = Files.createTempDirectory(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir().toPath(), "p039-dao-").toFile();
        previous = Realm.getDefaultConfiguration(); configuration = AddressBookDatabase.configuration(directory, "fixture.realm");
        Realm.setDefaultConfiguration(configuration);
    }
    @After public void tearDown() {
        Realm.setDefaultConfiguration(previous); Realm.deleteRealm(configuration);
        final var files = directory.listFiles(); if (files != null) for (final var file : files) file.delete(); directory.delete();
    }
    @Test public void createOnlyPreservesExactFieldsAndReimportIsExcluded() {
        final var a = row("a?q=%2f#část", "🦀", Long.MIN_VALUE);
        final var b = row("a?q=%2F#část", "second", Long.MAX_VALUE);
        assertEquals(UrlRecordDao.ImportResult.IMPORTED, UrlRecordDao.importNew(Arrays.asList(a,b)));
        try (final var reopened = Realm.getInstance(configuration)) {
            assertEquals(2,reopened.where(UrlRecord.class).count());
            final var managed = reopened.where(UrlRecord.class).equalTo("url",a.url).findFirst();
            assertNotNull(managed);
            final var stored = reopened.copyFromRealm(managed);
            assertFalse(stored.isManaged());
            assertEquals(a.name,stored.name); assertNull(stored.topic); assertEquals("",stored.description); assertEquals(Long.MIN_VALUE,stored.timestamp);
        }
        final var preview = new BookmarkTransferPreview(Arrays.asList(a,b),0,UrlRecordDao.transferOccupancy(Arrays.asList(a,b)));
        assertEquals(2,preview.counts[BookmarkTransferPreview.Status.SAVED.ordinal()]);
    }
    @Test public void occupancyIntroducedAfterPreviewRollsBackWholeSelectedBatch() {
        final var a = row("a","a",1); final var b = row("b","b",2);
        assertTrue(UrlRecordDao.transferOccupancy(Arrays.asList(a,b)).isEmpty());
        UrlRecordDao.importNew(Collections.singletonList(b));
        assertEquals(UrlRecordDao.ImportResult.CONFLICT,UrlRecordDao.importNew(Arrays.asList(a,b)));
        assertNull(UrlRecordDao.findByUrl(a.url)); assertEquals(2,UrlRecordDao.findByUrl(b.url).timestamp);
    }
    @Test public void actualFailureAfterInsertionRollsBackAllAndExistingDataSurvives() {
        final var existing = row("existing","preserved",10); UrlRecordDao.importNew(Collections.singletonList(existing));
        try (final var realm = Realm.getInstance(configuration)) {
            try {
                realm.executeTransaction(database -> {
                    UrlRecordDao.importInTransaction(database,Arrays.asList(row("a","a",1),row("b","b",2)));
                    assertEquals(3,database.where(UrlRecord.class).count()); throw new IllegalStateException("Synthetic rollback");
                }); fail();
            } catch (IllegalStateException expected) { assertEquals("Synthetic rollback",expected.getMessage()); }
        }
        assertNull(UrlRecordDao.findByUrl(row("a","a",1).url)); assertNull(UrlRecordDao.findByUrl(row("b","b",2).url));
        assertEquals("preserved",UrlRecordDao.findByUrl(existing.url).name);
    }
    @Test public void coherentUnfilteredExportRemainsOnOneReadVersionAcrossConcurrentEdit() throws Exception {
        UrlRecordDao.importNew(Arrays.asList(row("a","old",1),row("b","old",1)));
        final var bytes = new ByteArrayOutputStream(); final var error = new AtomicReference<Throwable>();
        final Thread export = new Thread(() -> {
            try (final var writer = BookmarkTransferCodec.writer(bytes)) {
                final var interleave = new java.io.FilterWriter(writer) {
                    boolean edited;
                    @Override public void write(String text) throws java.io.IOException {
                        super.write(text);
                        if (!edited && text.equals("{\"url\":")) {
                            edited=true;
                            final var editError = new AtomicReference<Throwable>();
                            final Thread edit = new Thread(() -> {
                                try {
                                    for (final var path : new String[]{"a", "b"}) {
                                        final var draft = new UrlRecord();
                                        draft.url = row(path,"new",2).url; draft.name="new";
                                        draft.topic=null; draft.description=""; draft.timestamp=2;
                                        assertEquals(UrlRecordDao.SaveResult.SAVED,UrlRecordDao.edit(draft.url,draft));
                                    }
                                } catch (Throwable failure) { editError.set(failure); }
                            });
                            edit.start(); try { edit.join(5000); } catch(InterruptedException e){throw new java.io.IOException(e);}
                            if(edit.isAlive()) throw new java.io.IOException("Concurrent fixture timed out");
                            if(editError.get()!=null) throw new java.io.IOException("Concurrent fixture failed",editError.get());
                        }
                    }
                };
                assertFalse(UrlRecordDao.exportAll(interleave));
            } catch(Throwable failure){error.set(failure);}
        });
        export.start(); export.join(10000); assertFalse(export.isAlive()); if(error.get()!=null)throw new AssertionError(error.get());
        final var doc=BookmarkTransferCodec.read(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(2,doc.records.size()); for(final var row:doc.records){assertEquals("old",row.name);assertEquals(1,row.timestamp);}
        for(final var path:new String[]{"a","b"}){
            final var current=UrlRecordDao.findByUrl(row(path,"x",0).url);
            assertEquals("new",current.name);assertEquals(2,current.timestamp);
        }
    }
    @Test public void oversizedLegacyFieldsAndRejectedDatabaseNeverBecomeEmptyExport() throws Exception {
        try(final var realm=Realm.getInstance(configuration)){
            final var legacy=new UrlRecord();legacy.url="legacy";legacy.name="x".repeat(4097);
            realm.executeTransaction(database->database.copyToRealmOrUpdate(legacy));
        }
        // Insert second, but export first in URL order.
        final var first = row("a", "ordinary", 1);
        assertEquals(UrlRecordDao.ImportResult.IMPORTED, UrlRecordDao.importNew(Collections.singletonList(first)));
        assertEquals(4097,UrlRecordDao.findByUrl("legacy").name.length());
        try(final var writer=BookmarkTransferCodec.writer(new ByteArrayOutputStream())){UrlRecordDao.exportAll(writer);fail();}
        catch (BookmarkTransferCodec.ExportFailure expected) {
            assertEquals(BookmarkTransferCodec.ExportReason.FIELD_BYTES, expected.reason);
            assertEquals(BookmarkTransferCodec.Field.NAME, expected.field);
            assertEquals(2, expected.ordinal);
        }
        assertEquals("x".repeat(4097), UrlRecordDao.findByUrl("legacy").name);
        assertEquals(first.name, UrlRecordDao.findByUrl(first.url).name);
        Realm.deleteRealm(configuration);
        final var newer=new RealmConfiguration.Builder().directory(directory).name("fixture.realm").schemaVersion(2).allowWritesOnUiThread(true).build();
        try(final var realm=Realm.getInstance(newer)){realm.executeTransaction(database->database.createObject(UrlRecord.class,"preserved"));}
        try{UrlRecordDao.transferOccupancy(Collections.singletonList(row("a","a",1)));fail();}catch(AddressBookException expected){}
        try{UrlRecordDao.importNew(Collections.singletonList(row("a","a",1)));fail();}catch(AddressBookException expected){}
        try(final var writer=BookmarkTransferCodec.writer(new ByteArrayOutputStream())){UrlRecordDao.exportAll(writer);fail();}
        catch(AddressBookException expected){}
        try(final var realm=Realm.getInstance(newer)){assertEquals(1,realm.where(UrlRecord.class).count());}
        Realm.deleteRealm(newer);
    }
    @Test public void legacyNullIdentityAndOptionalEmptyValuesExportWithoutNewAdmission() throws Exception {
        try(final var realm=Realm.getInstance(configuration)){
            final var legacy=new UrlRecord();legacy.url=null;legacy.name=null;
            legacy.topic="";legacy.description=null;legacy.timestamp=-7;
            realm.executeTransaction(database->database.copyToRealmOrUpdate(legacy));
            final var stored=realm.copyFromRealm(realm.where(UrlRecord.class).findFirst());
            assertNull(stored.url);assertNull(stored.name);assertEquals("",stored.topic);
            assertNull(stored.description);assertEquals(-7,stored.timestamp);
        }
        final var bytes=new ByteArrayOutputStream();
        try(final var writer=BookmarkTransferCodec.writer(bytes)){assertTrue(UrlRecordDao.exportAll(writer));}
        final var row=BookmarkTransferCodec.read(new ByteArrayInputStream(bytes.toByteArray())).records.get(0);
        assertNull(row.url);assertNull(row.name);assertEquals("",row.topic);assertNull(row.description);assertEquals(-7,row.timestamp);assertFalse(row.valid);
    }
    @Test public void oversizedNativeCountFailsBeforeSerializationStarts() throws Exception {
        try(final var realm=Realm.getInstance(configuration)){
            realm.executeTransaction(database->{for(int i=0;i<10001;i++)database.createObject(UrlRecord.class,"https://example.invalid/"+i);});
        }
        final var bytes=new ByteArrayOutputStream();
        try(final var writer=BookmarkTransferCodec.writer(bytes)){UrlRecordDao.exportAll(writer);fail();}
        catch (BookmarkTransferCodec.ExportFailure expected) {
            assertEquals(BookmarkTransferCodec.ExportReason.ROW_COUNT, expected.reason);
            assertNull(expected.field);
            assertEquals(0, expected.ordinal);
        }
        assertEquals(0,bytes.size());
    }
    @Test public void exportPreservesStageWriterFailure() throws Exception {
        final var failure = new java.io.IOException("synthetic stage failure");
        try (final var writer = new java.io.FilterWriter(new java.io.StringWriter()) {
            @Override public void write(String value) throws java.io.IOException { throw failure; }
        }) {
            assertSame(failure, assertThrows(java.io.IOException.class, () -> UrlRecordDao.exportAll(writer)));
        }
    }
    private static BookmarkTransferRecord row(String path,String name,long timestamp){return new BookmarkTransferRecord("https://example.invalid/"+path,name,null,"",timestamp,true);}
}
