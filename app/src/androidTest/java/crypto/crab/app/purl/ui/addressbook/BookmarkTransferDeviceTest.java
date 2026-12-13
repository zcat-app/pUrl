package crypto.crab.app.purl.ui.addressbook;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withTagValue;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.BookmarkTransferDatabaseFixture;
import crypto.crab.app.purl.model.BookmarkTransferCodec;
import crypto.crab.app.purl.model.BookmarkTransferPreview;
import crypto.crab.app.purl.model.BookmarkTransferRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import io.realm.Realm;
import io.realm.RealmConfiguration;

@RunWith(AndroidJUnit4.class)
public class BookmarkTransferDeviceTest {
    private Context context;
    private File directory;
    private RealmConfiguration previous,configuration;
    private BookmarkTransferCoordinator owner;
    private String token;
    @Before public void setUp()throws Exception{
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        directory=Files.createTempDirectory(context.getCacheDir().toPath(),"p039-provider-").toFile();
        previous=Realm.getDefaultConfiguration();configuration=BookmarkTransferDatabaseFixture.configuration(directory,"fixture.realm");Realm.setDefaultConfiguration(configuration);
        call("reset",null);owner=BookmarkTransferCoordinator.get(context);token=owner.create().token;
    }
    @After public void tearDown()throws Exception{
        owner.cancel(token);call("release",null);await(()->!owner.snapshot(token).busy,"Worker release");
        Realm.setDefaultConfiguration(previous);Realm.deleteRealm(configuration);
        final var files=directory.listFiles();if(files!=null)for(final var file:files)file.delete();directory.delete();call("reset",null);
    }
    @Test public void importedLongKeySurvivesRecreationAndMetadataEdit() throws Exception {
        final String prefix = "https://example.invalid/";
        final String exact = prefix + "x".repeat(6026 - prefix.length() - 3) + "é🌍";
        source(new BookmarkTransferRecord(exact, "imported", "topic", "description", 123, true));
        assertTrue(owner.chooseImport(token));
        assertTrue(owner.read(token, BookmarkTransferProvider.uri("source")));
        awaitState(BookmarkTransferCoordinator.State.PREVIEW);
        assertEquals(1, owner.snapshot(token).preview.counts[0]);
        assertTrue(owner.apply(token));
        awaitState(BookmarkTransferCoordinator.State.COMPLETE);
        assertEquals(1, owner.snapshot(token).added);
        assertEquals("imported", UrlRecordDao.findByUrl(exact).name);

        final var intent = new Intent(context, AddressBookDetailActivity.class)
                .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, exact)
                .putExtra(AddressBookDetailActivity.EDIT_EXISTING, true);
        try (final var editor = ActivityScenario.<AddressBookDetailActivity>launch(intent)) {
            editor.onActivity(activity ->
                    assertEquals(exact, activity.<TextView>findViewById(R.id.add_url).getText().toString()));
            editor.recreate();
            editor.onActivity(activity -> {
                assertEquals(exact, activity.<TextView>findViewById(R.id.add_url).getText().toString());
                activity.<TextView>findViewById(R.id.add_name).setText("edited");
                activity.findViewById(R.id.add_save).performClick();
            });
        }
        final var saved = UrlRecordDao.findByUrl(exact);
        assertNotNull(saved);
        assertEquals(exact, saved.url);
        assertEquals("edited", saved.name);
        assertEquals("topic", saved.topic);
        assertEquals("description", saved.description);
        assertTrue(saved.timestamp > 123);
        assertNull(UrlRecordDao.findByUrl(exact.substring(0, 5000)));
    }

    @Test public void immutableProviderSnapshotSelectionAndAtomicApplication()throws Exception{
        final var a=row("a","original",Long.MIN_VALUE);final var b=row("b","second",Long.MAX_VALUE);
        source(a,b);assertTrue(owner.chooseImport(token));assertTrue(owner.read(token,BookmarkTransferProvider.uri("source")));
        awaitState(BookmarkTransferCoordinator.State.PREVIEW);assertEquals(2,owner.snapshot(token).preview.counts[0]);
        source(row("replacement","mutated",50));owner.select(token,1,false);
        assertTrue(owner.apply(token));awaitState(BookmarkTransferCoordinator.State.COMPLETE);
        assertEquals(1,owner.snapshot(token).added);assertEquals("original",UrlRecordDao.findByUrl(a.url).name);
        assertEquals(Long.MIN_VALUE,UrlRecordDao.findByUrl(a.url).timestamp);assertNull(UrlRecordDao.findByUrl(b.url));
        assertNull(UrlRecordDao.findByUrl(row("replacement","x",0).url));assertEquals(0,ownedStages());
    }
    @Test public void lateConflictRefreshRequiresExplicitConfirmationAndKeepsExcludedRowsExcluded()throws Exception{
        final var a=row("a","a",1);final var b=row("b","b",2);final var excluded=row("excluded","same",3);
        UrlRecordDao.importNew(Collections.singletonList(excluded));source(a,b,excluded);
        owner.chooseImport(token);owner.read(token,BookmarkTransferProvider.uri("source"));awaitState(BookmarkTransferCoordinator.State.PREVIEW);
        UrlRecordDao.deleteAddress(excluded.url);UrlRecordDao.importNew(Collections.singletonList(b));
        owner.apply(token);awaitState(BookmarkTransferCoordinator.State.PREVIEW);
        final var snapshot=owner.snapshot(token);assertTrue(snapshot.refreshed);assertNull(UrlRecordDao.findByUrl(a.url));
        assertEquals(BookmarkTransferPreview.Status.SAVED,snapshot.preview.statuses.get(2));
        owner.select(token,2,true);assertFalse(owner.snapshot(token).selected[2]);
        assertTrue(owner.apply(token));awaitState(BookmarkTransferCoordinator.State.COMPLETE);
        assertNotNull(UrlRecordDao.findByUrl(a.url));assertNull(UrlRecordDao.findByUrl(excluded.url));
    }
    @Test public void blockedProviderCancelRetainsAdmissionAndNeverPublishesLatePreview()throws Exception{
        source(row("a","a",1));owner.chooseImport(token);owner.read(token,BookmarkTransferProvider.uri("blocked"));
        await(()->call("status",null).getInt("opened")==1,"Blocked provider opened");owner.cancel(token);
        assertEquals(BookmarkTransferCoordinator.State.CANCELLED,owner.snapshot(token).state);
        assertFalse(owner.chooseImport(token));assertEquals(1,call("status",null).getInt("opened"));
        call("release",null);await(()->!owner.snapshot(token).busy,"Cancelled worker returned");
        await(()->call("status",null).getInt("closed")>=1,"Worker-owned source closed");
        assertEquals(BookmarkTransferCoordinator.State.CANCELLED,owner.snapshot(token).state);assertNull(owner.snapshot(token).preview);
        assertEquals(0,ownedStages());assertNull(UrlRecordDao.findByUrl(row("a","a",1).url));
    }
    @Test public void completeAllBookExportRoundTripsAndProviderOpenFailureIsVisible()throws Exception{
        // A small isolated cache makes the actual worker's cleanup order deterministic within 64 entries.
        context=new android.content.ContextWrapper(context){@Override public File getCacheDir(){return directory;}};
        final var constructor=BookmarkTransferCoordinator.class.getDeclaredConstructor(Context.class);constructor.setAccessible(true);
        owner=constructor.newInstance(context);token=owner.create().token;
        final var unrelated=new File(directory,"unrelated-cache-value.txt");final var orphan=new File(directory,"purl-bookmarks-orphan.json");
        Files.write(unrelated.toPath(),new byte[]{42});Files.write(orphan.toPath(),new byte[]{1});
        final var a=row("a","🦀",1);final var b=row("b","b",2);UrlRecordDao.importNew(Arrays.asList(a,b));
        owner.export(token);awaitState(BookmarkTransferCoordinator.State.PICK_EXPORT);assertEquals(0,call("status",null).getInt("opened"));
        assertFalse("Owned orphan removed",orphan.exists());assertArrayEquals("Unrelated cache preserved",new byte[]{42},Files.readAllBytes(unrelated.toPath()));
        owner.write(token,BookmarkTransferProvider.uri("destination"));awaitState(BookmarkTransferCoordinator.State.COMPLETE);
        await(()->call("status",null).getInt("closed")>=1,"Destination closed");
        final var doc=BookmarkTransferCodec.read(new ByteArrayInputStream(call("output",null).getByteArray("bytes")));
        assertEquals(2,doc.records.size());assertTrue(a.sameFields(doc.records.get(0)));assertTrue(b.sameFields(doc.records.get(1)));assertEquals(0,ownedStages());
        owner.export(token);awaitState(BookmarkTransferCoordinator.State.PICK_EXPORT);owner.write(token,BookmarkTransferProvider.uri("fail"));
        awaitState(BookmarkTransferCoordinator.State.FAILED);assertEquals(BookmarkTransferCoordinator.Failure.PROVIDER,owner.snapshot(token).failure);assertEquals(0,ownedStages());
        assertArrayEquals(new byte[]{42},Files.readAllBytes(unrelated.toPath()));
    }
    private String legacyKey(int bytes) {
        final String prefix = "https://example.invalid/";
        return prefix + "x".repeat(bytes - prefix.length() - 2) + "é";
    }

    private void seedExportRow(String url, String name, String note) {
        final var value = new crypto.crab.app.purl.model.UrlRecord();
        value.url = url;
        value.name = name;
        value.description = note;
        try (final var realm = Realm.getInstance(configuration)) {
            realm.executeTransaction(database -> database.copyToRealmOrUpdate(value));
        }
    }

    @Test public void partialConsentIsOneUseAndWritesOnlyTheReviewedSnapshot() throws Exception {
        final String longUrl = legacyKey(16385);
        seedExportRow(longUrl, "Garden", null);
        seedExportRow(legacyKey(20000), "Tickets", null);
        seedExportRow(legacyKey(16384), "Exact", "retained");
        seedExportRow(legacyKey(2049), "Allowed", "");
        assertTrue(owner.export(token));
        awaitState(BookmarkTransferCoordinator.State.REVIEW_EXPORT);
        final var first = owner.snapshot(token).candidate;
        assertEquals(2, first.included());
        assertEquals(2, first.omissions().size());
        assertFalse(owner.write(token, BookmarkTransferProvider.uri("destination")));
        owner.cancel(token);
        awaitState(BookmarkTransferCoordinator.State.CANCELLED);
        assertEquals(0, ownedStages());
        assertTrue(owner.export(token));
        awaitState(BookmarkTransferCoordinator.State.REVIEW_EXPORT);
        final var second = owner.snapshot(token).candidate;
        assertFalse(owner.consent(token, first));
        assertEquals(0, call("status", null).getInt("opened"));
        seedExportRow(legacyKey(16384), "Changed", null);
        assertTrue(owner.consent(token, second));
        assertFalse(owner.consent(token, second));
        assertTrue(owner.write(token, BookmarkTransferProvider.uri("destination")));
        awaitState(BookmarkTransferCoordinator.State.COMPLETE);
        final var doc = BookmarkTransferCodec.read(new ByteArrayInputStream(call("output", null).getByteArray("bytes")));
        assertEquals(2, doc.records.size());
        assertTrue(doc.records.stream().anyMatch(row -> legacyKey(16384).equals(row.url)
                && "Exact".equals(row.name) && "retained".equals(row.description)));
        assertTrue(doc.records.stream().anyMatch(row -> legacyKey(2049).equals(row.url)));
        assertEquals("Garden", UrlRecordDao.findByUrl(longUrl).name);
        assertTrue(owner.export(token));
        awaitState(BookmarkTransferCoordinator.State.REVIEW_EXPORT);
        assertFalse(owner.consent(token, second));
    }

    @Test public void emptyRemainderCanOnlyCancelOrEditAndStaleIdentityFailsClosed() throws Exception {
        final String url = legacyKey(16385);
        seedExportRow(url, "Garden", null);
        assertTrue(owner.export(token));
        awaitState(BookmarkTransferCoordinator.State.REVIEW_EXPORT);
        final var review = owner.snapshot(token).candidate;
        final var item = review.omissions().get(0);
        assertEquals("Garden", item.label());
        assertEquals(url, UrlRecordDao.resolveOmission(item.index(), item.fingerprint()).url);
        assertFalse(owner.consent(token, review));
        seedExportRow(url, "Changed", null);
        assertTrue(owner.abandonToEdit(token, review));
        awaitState(BookmarkTransferCoordinator.State.CANCELLED);
        assertNull(UrlRecordDao.resolveOmission(item.index(), item.fingerprint()));
        assertFalse(owner.write(token, BookmarkTransferProvider.uri("destination")));
        assertEquals(0, call("status", null).getInt("opened"));
        assertEquals(0, ownedStages());
    }

    @Test public void oversizedUrlDoesNotConcealAnotherFieldFailure() throws Exception {
        seedExportRow(legacyKey(16385), "Garden", "x".repeat(65537));
        seedExportRow(legacyKey(2049), "Allowed", null);
        assertTrue(owner.export(token));
        awaitState(BookmarkTransferCoordinator.State.FAILED);
        final var failed = owner.snapshot(token);
        assertEquals(BookmarkTransferCodec.Field.DESCRIPTION, failed.exportIssue.field());
        assertEquals("Garden", failed.exportIssue.label());
        assertNull(failed.candidate);
        assertEquals(0, call("status", null).getInt("opened"));
    }

    @Test public void exportRefusalKeepsBoundedLabelUntilNextOperation() throws Exception {
        final var legacy = new crypto.crab.app.purl.model.UrlRecord();
        legacy.url = "https://example.invalid/z";
        legacy.name = "legacy";
        legacy.description = "x".repeat(BookmarkTransferCodec.MAX_DESCRIPTION + 1);
        try (final var realm = Realm.getInstance(configuration)) {
            realm.executeTransaction(database -> database.copyToRealm(legacy));
        }
        assertEquals(UrlRecordDao.ImportResult.IMPORTED,
                UrlRecordDao.importNew(Collections.singletonList(row("a", "first", 1))));
        assertTrue(owner.export(token));
        awaitState(BookmarkTransferCoordinator.State.FAILED);
        final var failed = owner.snapshot(token);
        assertEquals(BookmarkTransferCoordinator.Failure.FORMAT, failed.failure);
        assertEquals(BookmarkTransferCodec.ExportReason.FIELD_BYTES, failed.exportIssue.reason());
        assertEquals(BookmarkTransferCodec.Field.DESCRIPTION, failed.exportIssue.field());
        assertEquals(2, failed.exportIssue.ordinal());
        assertEquals("legacy", failed.exportIssue.label());
        assertFalse(failed.stageFailed);
        assertFalse(owner.write(token, BookmarkTransferProvider.uri("destination")));
        assertEquals(0, call("status", null).getInt("opened"));
        assertEquals(0, ownedStages());
        assertEquals(legacy.description, UrlRecordDao.findByUrl(legacy.url).description);
        assertTrue(owner.chooseImport(token));
        assertNull(owner.snapshot(token).exportIssue);
    }

    @Test public void exportStageCreationFailureIsStorageAndNeverOpensProvider() throws Exception {
        final var notDirectory = File.createTempFile("occupied", ".tmp", directory);
        // Allow cleanup to complete, then fail creation in the same worker.
        final var wrapped = new android.content.ContextWrapper(context) {
            private boolean cleaned;
            @Override public File getCacheDir() {
                if (cleaned) return notDirectory;
                cleaned = true;
                return directory;
            }
        };
        final var constructor = BookmarkTransferCoordinator.class.getDeclaredConstructor(Context.class);
        constructor.setAccessible(true);
        owner = constructor.newInstance(wrapped);
        token = owner.create().token;
        assertTrue(owner.export(token));
        awaitState(BookmarkTransferCoordinator.State.FAILED);
        final var failed = owner.snapshot(token);
        assertEquals(BookmarkTransferCoordinator.Failure.STORAGE, failed.failure);
        assertTrue(failed.stageFailed);
        assertNull(failed.exportIssue);
        assertFalse(owner.write(token, BookmarkTransferProvider.uri("destination")));
        assertEquals(0, call("status", null).getInt("opened"));
        assertTrue(owner.chooseImport(token));
        assertFalse(owner.snapshot(token).stageFailed);
    }

    @Test public void malformedOversizedAndCancelledPickerDoNotWrite()throws Exception{
        for(final boolean oversized:new boolean[]{false,true}){
            final var extras=new Bundle();extras.putByteArray("bytes","{broken".getBytes(StandardCharsets.UTF_8));
            if(oversized)call("oversize",null);else call("source",extras);
            owner.chooseImport(token);owner.read(token,BookmarkTransferProvider.uri("source"));awaitState(BookmarkTransferCoordinator.State.FAILED);
            assertEquals(BookmarkTransferCoordinator.Failure.FORMAT,owner.snapshot(token).failure);
            assertTrue(UrlRecordDao.transferOccupancy(Collections.singletonList(row("a","a",1))).isEmpty());assertEquals(0,ownedStages());
        }
        owner.export(token);awaitState(BookmarkTransferCoordinator.State.PICK_EXPORT);final int opens=call("status",null).getInt("opened");
        owner.cancel(token);await(()->!owner.snapshot(token).busy,"Picker cancellation cleanup");assertEquals(opens,call("status",null).getInt("opened"));assertEquals(0,ownedStages());
    }
    @Test public void realPickerEntryIsLocalOnlyAndRotationDoesNotReplayOrApply()throws Exception{
        final var seen=new AtomicReference<Intent>();
        final var launches=new java.util.concurrent.atomic.AtomicInteger();
        source(row("a","a",1));
        final var monitor=new Instrumentation.ActivityMonitor(){
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent){
                if(Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())){
                    seen.set(intent);launches.incrementAndGet();
                    return new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(BookmarkTransferProvider.uri("source")));
                }return null;
            }
        };
        final var instrumentation=InstrumentationRegistry.getInstrumentation();instrumentation.addMonitor(monitor);
        try(var scenario=ActivityScenario.launch(BookmarkTransferActivity.class);var finish=BoundedActivityAction.finishBeforeClose(scenario)){
            BoundedActivityAction.onActivity(scenario,activity->{
                try{final var field=BookmarkTransferActivity.class.getDeclaredField("token");field.setAccessible(true);token=(String)field.get(activity);}
                catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            });
            BoundedActivityAction.onActivity(scenario,activity->assertTrue(activity.findViewById(R.id.transfer_import).performClick()));
            await(()->seen.get()!=null,"Picker entry");assertTrue(seen.get().getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false));
            assertTrue(seen.get().hasCategory(Intent.CATEGORY_OPENABLE));assertEquals("application/json",seen.get().getType());
            awaitState(BookmarkTransferCoordinator.State.PREVIEW);final var preview=owner.snapshot(token).preview;
            scenario.recreate();assertEquals(1,launches.get());assertSame(preview,owner.snapshot(token).preview);
            assertEquals(1,call("status",null).getInt("opened"));assertNull(UrlRecordDao.findByUrl(row("a","a",1).url));
            BoundedActivityAction.onActivity(scenario,activity->assertTrue(activity.findViewById(R.id.transfer_apply).isEnabled()));
        }finally{instrumentation.removeMonitor(monitor);}
    }
    @Test public void addressBookTransferEntryIsReachable()throws Exception{
        final var seen=new AtomicReference<Intent>();
        final var monitor=new Instrumentation.ActivityMonitor(){
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent){
                if(intent.getComponent()!=null&&BookmarkTransferActivity.class.getName().equals(intent.getComponent().getClassName())){
                    seen.set(intent);return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED,null);
                }return null;
            }
        };
        final var instrumentation=InstrumentationRegistry.getInstrumentation();instrumentation.addMonitor(monitor);
        try(var scenario=ActivityScenario.launch(AddressBookActivity.class);var finish=BoundedActivityAction.finishBeforeClose(scenario)){
            onView(withId(R.id.saved_overflow)).check(matches(isDisplayed())).perform(click());
            onView(withId(R.string.saved_ui_transfer)).perform(scrollWhenScrollable()).check(matches(isDisplayed())).perform(click());
            await(()->seen.get()!=null,"Address Book transfer entry");assertEquals(context.getPackageName(),seen.get().getComponent().getPackageName());
        }finally{instrumentation.removeMonitor(monitor);}
    }
    @Test public void shortScreenVisibleSelectionImportsOnlyOneAcrossLocales()throws Exception{
        // Root also selects this exact method on its owned 800x320dp guest profile.
        final var a=row("visible-a","visible first",1);final var b=row("visible-b","visible second",2);
        source(a,b);
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var launches=new java.util.concurrent.atomic.AtomicInteger();
        final String oldLanguage=SharedPreferencesUtils.getAppLanguage(context);
        final var monitor=new Instrumentation.ActivityMonitor(){
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent){
                if(Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())){
                    launches.incrementAndGet();
                    return new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(BookmarkTransferProvider.uri("source")));
                }return null;
            }
        };
        instrumentation.addMonitor(monitor);
        try(var scenario=ActivityScenario.launch(BookmarkTransferActivity.class);var finish=BoundedActivityAction.finishBeforeClose(scenario)){
            BoundedActivityAction.onActivity(scenario,activity->{
                try{final var field=BookmarkTransferActivity.class.getDeclaredField("token");field.setAccessible(true);token=(String)field.get(activity);}
                catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            });
            onView(withId(R.id.transfer_import)).perform(scrollWhenScrollable()).check(matches(isDisplayed())).perform(click());
            awaitState(BookmarkTransferCoordinator.State.PREVIEW);
            final var preview=owner.snapshot(token).preview;
            for(final String language:new String[]{"en","cs","es","ru"}){
                SharedPreferencesUtils.setAppLanguage(context,language);scenario.recreate();
                onView(withId(R.id.transfer_title_text)).check(matches(isDisplayed()));
                BoundedActivityAction.onActivity(scenario,activity->assertEquals(activity.getString(R.string.saved_ui_import_title), ((TextView)activity.findViewById(R.id.transfer_title_text)).getText().toString()));
                assertSame(preview,owner.snapshot(token).preview);
            }
            assertEquals(1,launches.get());assertEquals(1,call("status",null).getInt("opened"));
            for(final int index:new int[]{0,1}){
                onView(withId(R.id.transfer_rows)).check(matches(isDisplayed()));
                BoundedActivityAction.onActivity(scenario,activity->{
                    final androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.transfer_rows);
                    assertTrue(list.getHeight()>0);
                    ((androidx.recyclerview.widget.LinearLayoutManager)list.getLayoutManager()).scrollToPositionWithOffset(index+1,0);
                });
                onView(allOf(withId(R.id.saved_row_name),withText(index==0?a.name:b.name)))
                        .check(matches(isDisplayed()));
                onView(allOf(withId(R.id.saved_row_url),withText(index==0?a.url:b.url)))
                        .check(matches(isDisplayed()));
                onView(allOf(withId(R.id.transfer_row_choice),withTagValue(equalTo(index))))
                        .perform(scrollWhenScrollable()).check(matches(isDisplayed())).perform(click());
            }
            logApplyGeometry(scenario,"before-disabled-scroll");
            try{
                onView(withId(R.id.transfer_apply)).perform(scrollWhenScrollable()).check(matches(isDisplayed())).check(matches(not(isEnabled())));
                logApplyGeometry(scenario,"after-disabled-scroll");
            }catch(RuntimeException|Error failure){
                try{logApplyGeometry(scenario,"failed-disabled-scroll");}
                catch(RuntimeException|Error diagnosticFailure){android.util.Log.e("P039Reachability","Geometry capture failed",diagnosticFailure);}
                throw failure;
            }
            assertFalse(owner.snapshot(token).selected[0]);assertFalse(owner.snapshot(token).selected[1]);
            assertFalse(owner.apply(token));assertNull(UrlRecordDao.findByUrl(a.url));assertNull(UrlRecordDao.findByUrl(b.url));
            onView(withId(R.id.transfer_rows)).check(matches(isDisplayed()));
            BoundedActivityAction.onActivity(scenario,activity->{
                final androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.transfer_rows);
                ((androidx.recyclerview.widget.LinearLayoutManager)list.getLayoutManager()).scrollToPositionWithOffset(1,0);
            });
            onView(allOf(withId(R.id.transfer_row_choice),withTagValue(equalTo(0)))).perform(scrollWhenScrollable()).check(matches(isDisplayed())).perform(click());
            onView(withId(R.id.transfer_apply)).perform(scrollWhenScrollable()).check(matches(isDisplayed())).check(matches(isEnabled())).perform(click());
            awaitState(BookmarkTransferCoordinator.State.COMPLETE);
            assertEquals(1,owner.snapshot(token).added);assertEquals(a.name,UrlRecordDao.findByUrl(a.url).name);
            assertEquals(1,UrlRecordDao.findByUrl(a.url).timestamp);assertNull(UrlRecordDao.findByUrl(b.url));
        }finally{instrumentation.removeMonitor(monitor);SharedPreferencesUtils.setAppLanguage(context,oldLanguage);}
    }
    @Test public void previewTouchSelectionCancelAndExactImportAcrossSkinsAndLocales()throws Exception{
        final Bundle arguments=InstrumentationRegistry.getArguments();
        final String languageScope=arguments.containsKey("purlPreviewLanguage")?arguments.getString("purlPreviewLanguage"):"all";
        final String[] languages;
        if("all".equals(languageScope))languages=new String[]{"en","cs","es","ru"};
        else if("cs".equals(languageScope)||"es".equals(languageScope))languages=new String[]{languageScope};
        else throw new AssertionError("purlPreviewLanguage must be exactly all, cs or es");
        assertTrue("At least one preview language is required",languages.length>0);
        final int expectedCells="all".equals(languageScope)?8:2;
        assertEquals("Both skins always run for the selected languages",expectedCells,
                crypto.crab.app.purl.utils.Appearance.Skin.values().length*languages.length);
        int startedCells=0,completedCells=0;
        final var originalAppearance=SharedPreferencesUtils.getAppearance(context);
        final String originalLanguage=SharedPreferencesUtils.getAppLanguage(context);
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var launches=new java.util.concurrent.atomic.AtomicInteger();
        final var monitor=new Instrumentation.ActivityMonitor(){
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent){
                if(Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())){
                    launches.incrementAndGet();
                    return new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(BookmarkTransferProvider.uri("source")));
                }return null;
            }
        };
        instrumentation.addMonitor(monitor);
        final long traversalDeadline=SystemClock.elapsedRealtime()+10*60*1000;
        try{
            for(final var skin:crypto.crab.app.purl.utils.Appearance.Skin.values())for(final String language:languages){
                final int cell=startedCells+1;
                assertTrue(SharedPreferencesUtils.updateAppearance(context,value->value.select(skin)));
                assertTrue(SharedPreferencesUtils.setAppLanguage(context,language));
                final String prefix=skin.name()+"-"+language+"-";
                final var first=row(prefix+"first","first new",1);
                final var middle=row(prefix+"middle","middle new",2);
                final var last=row(prefix+"last","last new",3);
                final var saved=row(prefix+"saved","already saved",4);
                final var conflict=row(prefix+"conflict","existing",5);
                final var ambiguous=row(prefix+"ambiguous","one",6);
                final var otherAmbiguous=row(prefix+"ambiguous","different",7);
                final var invalid=new BookmarkTransferRecord("invalid "+prefix,"invalid",null,"",8,false);
                UrlRecordDao.importNew(Arrays.asList(saved,conflict));
                source(first,saved,row(prefix+"conflict","incoming",5),middle,middle,ambiguous,otherAmbiguous,invalid,last);
                final int before=launches.get();
                try(var scenario=ActivityScenario.launch(BookmarkTransferActivity.class);var finish=BoundedActivityAction.finishBeforeClose(scenario)){
                    BoundedActivityAction.onActivity(scenario,activity->{
                        try{final var field=BookmarkTransferActivity.class.getDeclaredField("token");field.setAccessible(true);token=(String)field.get(activity);}
                        catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
                    });
                    previewCellReceipt(scenario,"START",languageScope,skin,language,cell,expectedCells);
                    startedCells++;
                    onView(withId(R.id.transfer_import)).perform(scrollWhenScrollable()).perform(click());
                    awaitState(BookmarkTransferCoordinator.State.PREVIEW);
                    awaitReview(scenario);
                    assertArrayEquals(new int[]{3,1,1,1,2,1},owner.snapshot(token).preview.counts);
                    BoundedActivityAction.onActivity(scenario,activity->{
                        final androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.transfer_rows);
                        for(android.view.ViewParent parent=list.getParent();parent!=null;parent=parent.getParent())
                            assertFalse("Review has one scroll owner",parent instanceof android.widget.ScrollView);
                        final String estimate=firstRecordViewportEstimate(list);
                        final int minimum=Math.round(48*activity.getResources().getDisplayMetrics().density);
                        android.util.Log.i("P062Chrome","skin="+activity.presentation().skin()+" locale="+language+" main="+screenBounds(activity.findViewById(R.id.main))
                                +" heading="+screenBounds(activity.findViewById(R.id.transfer_heading))+" footer="+screenBounds(activity.findViewById(R.id.transfer_bar))
                                +" count="+screenBounds(activity.findViewById(R.id.transfer_selected))+" list="+screenBounds(list)+" minimumViewportPx="+minimum+" "+estimate
                                +" statusBandPx="+activity.findViewById(R.id.appearance_status_inset).getHeight());
                        assertTrue("List must admit at least one complete48dp target before traversal: actual="+list.getHeight()+" minimum="+minimum,list.getHeight()>=minimum);
                        final int[] expected={3,1,1,1,2,1,0};
                        for(int i=0;i<7;i++) {
                            final TextView count=activity.findViewById(BookmarkTransferPresentation.COUNT_IDS[i]);
                            assertNotNull("All seven classification counts remain bound",count);
                            assertEquals(Integer.toString(expected[i]),count.getText().toString());
                        }
                        assertWholeTarget(activity.findViewById(R.id.transfer_apply));
                        assertWholeTarget(activity.findViewById(R.id.transfer_cancel));
                    });
                    // These are Espresso touch clicks on the actual bound first and last
                    // checkboxes, never direct checked-state or coordinator callbacks.
                    touchPreviewRow(scenario,0,first.name,traversalDeadline);
                    touchPreviewRow(scenario,8,last.name,traversalDeadline);
                    for(final int excluded:new int[]{1,2,4,5,6,7}){
                        scrollPreviewRow(scenario,excluded);
                        onView(allOf(withId(R.id.transfer_row_choice),withTagValue(equalTo(excluded))))
                                .check(matches(not(isEnabled())));
                    }
                    final var preview=owner.snapshot(token).preview;
                    scenario.recreate();
                    assertSame(preview,owner.snapshot(token).preview);
                    assertEquals(before+1,launches.get());
                    assertFalse(owner.snapshot(token).selected[0]);assertTrue(owner.snapshot(token).selected[3]);assertFalse(owner.snapshot(token).selected[8]);
                    BoundedActivityAction.onActivity(scenario,activity->{
                        assertEquals(activity.getString(R.string.transfer_selected_count,1),
                                ((TextView)activity.findViewById(R.id.transfer_selected)).getText().toString());
                        assertEquals(activity.getString(R.string.transfer_import_short),((TextView)activity.findViewById(R.id.transfer_apply)).getText().toString());
                    });
                    onView(withId(R.id.transfer_cancel)).check(matches(isDisplayed())).perform(click());
                    awaitState(BookmarkTransferCoordinator.State.CANCELLED);
                    await(()->{final var visible=new java.util.concurrent.atomic.AtomicBoolean();BoundedActivityAction.onActivity(scenario,activity->visible.set(activity.findViewById(R.id.transfer_import)!=null));return visible.get();},"Ordinary transfer returned");
                    for(final var row:Arrays.asList(first,middle,last))assertNull(UrlRecordDao.findByUrl(row.url));
                    onView(withId(R.id.transfer_import)).perform(scrollWhenScrollable()).perform(click());
                    awaitState(BookmarkTransferCoordinator.State.PREVIEW);
                    awaitReview(scenario);
                    touchPreviewRow(scenario,0,first.name,traversalDeadline);touchPreviewRow(scenario,8,last.name,traversalDeadline);
                    scenario.recreate();
                    onView(withId(R.id.transfer_apply)).check(matches(isDisplayed())).perform(click());
                    awaitState(BookmarkTransferCoordinator.State.COMPLETE);
                    assertEquals(before+2,launches.get());assertEquals(1,owner.snapshot(token).added);
                    assertNull(UrlRecordDao.findByUrl(first.url));assertNull(UrlRecordDao.findByUrl(last.url));
                    assertEquals(middle.name,UrlRecordDao.findByUrl(middle.url).name);
                    assertEquals(middle.timestamp,UrlRecordDao.findByUrl(middle.url).timestamp);
                    assertEquals(conflict.name,UrlRecordDao.findByUrl(conflict.url).name);
                    assertNull(UrlRecordDao.findByUrl(ambiguous.url));
                    scenario.recreate();
                    assertEquals(BookmarkTransferCoordinator.State.COMPLETE,owner.snapshot(token).state);
                    assertFalse("Completion cannot apply the batch again",owner.apply(token));
                    BoundedActivityAction.onActivity(scenario,activity->assertEquals(
                            activity.getResources().getQuantityString(R.plurals.transfer_imported_bookmarks,1,1),
                            ((TextView)activity.findViewById(R.id.transfer_info)).getText().toString()));
                    onView(withText(R.string.saved_ui_import_done_body)).check((view,failure)->{
                        if(failure!=null)throw failure;
                        assertEquals(view.getContext().getString(R.string.saved_ui_import_done_body),
                                view.createAccessibilityNodeInfo().getText().toString());
                    });
                    previewCellReceipt(scenario,"COMPLETE",languageScope,skin,language,cell,expectedCells);
                    completedCells++;
                }
            }
            assertEquals("Expected preview cells started",expectedCells,startedCells);
            assertEquals("Expected preview cells completed",expectedCells,completedCells);
        }finally{
            android.util.Log.i("P062Cells","SUMMARY scope="+languageScope+" expected="+expectedCells+" started="+startedCells+" completed="+completedCells);
            instrumentation.removeMonitor(monitor);
            assertTrue(SharedPreferencesUtils.updateAppearance(context,value->originalAppearance));
            SharedPreferencesUtils.setAppLanguage(context,originalLanguage);
        }
    }
    private static void previewCellReceipt(ActivityScenario<BookmarkTransferActivity> scenario,String phase,String scope,
            crypto.crab.app.purl.utils.Appearance.Skin skin,String language,int cell,int expectedCells){
        BoundedActivityAction.onActivity(scenario,activity->{
            final var configuration=activity.getResources().getConfiguration();
            final var actualSkin=activity.presentation().skin();
            final String actualLanguage=configuration.getLocales().get(0).getLanguage();
            assertEquals("Actual cell skin",skin,actualSkin);
            assertEquals("Actual cell language",language,actualLanguage);
            assertTrue("Actual positive cell size",configuration.screenWidthDp>0&&configuration.screenHeightDp>0);
            android.util.Log.i("P062Cells",phase+" scope="+scope+" cell="+cell+"/"+expectedCells+" skin="+actualSkin
                    +" language="+actualLanguage+" font="+configuration.fontScale+" screenDp="+configuration.screenWidthDp+"x"+configuration.screenHeightDp);
        });
    }
    @Test public void selectedAndImportedCountsUseEachLocalesPluralForms(){
        final String[][] expected={
                {"en","Selected: 1","Selected: 2","Selected: 5","Selected: 21",
                        "Imported 1 new bookmark.","Imported 2 new bookmarks.","Imported 5 new bookmarks.","Imported 21 new bookmarks."},
                {"cs","Vybráno: 1","Vybráno: 2","Vybráno: 5","Vybráno: 21",
                        "Importována 1 nová záložka.","Importovány 2 nové záložky.","Importováno 5 nových záložek.","Importováno 21 nových záložek."},
                {"es","Selección: 1","Selección: 2","Selección: 5","Selección: 21",
                        "Se importó 1 marcador nuevo.","Se importaron 2 marcadores nuevos.","Se importaron 5 marcadores nuevos.","Se importaron 21 marcadores nuevos."},
                {"ru","Выбрано: 1","Выбрано: 2","Выбрано: 5","Выбрано: 21",
                        "Импортирована 1 новая закладка.","Импортированы 2 новые закладки.","Импортировано 5 новых закладок.","Импортирована 21 новая закладка."}
        };
        final int[] quantities={1,2,5,21};
        for(final String[] row:expected){
            final var configuration=new android.content.res.Configuration(context.getResources().getConfiguration());
            configuration.setLocale(java.util.Locale.forLanguageTag(row[0]));
            final var resources=context.createConfigurationContext(configuration).getResources();
            for(int i=0;i<quantities.length;i++){
                assertEquals(row[i+1],resources.getString(R.string.transfer_selected_count,quantities[i]));
                assertEquals(row[i+5],resources.getQuantityString(R.plurals.transfer_imported_bookmarks,quantities[i],quantities[i]));
            }
        }
    }
    private static void awaitReview(ActivityScenario<BookmarkTransferActivity> scenario)throws Exception{
        await(()->{
            final var visible=new java.util.concurrent.atomic.AtomicBoolean();
            BoundedActivityAction.onActivity(scenario,activity->{
                final android.view.View list=activity.findViewById(R.id.transfer_rows);
                visible.set(activity.findViewById(R.id.transfer_import)==null&&list!=null&&list.getHeight()>0);
            });
            return visible.get();
        },"Review composition ready");
    }
    private static void scrollPreviewRow(ActivityScenario<BookmarkTransferActivity> scenario,int index){
        BoundedActivityAction.onActivity(scenario,activity->{
            final androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.transfer_rows);
            ((androidx.recyclerview.widget.LinearLayoutManager)list.getLayoutManager()).scrollToPositionWithOffset(index+1,0);
        });
    }
    private static android.graphics.Rect screenBounds(android.view.View view){
        final int[] point=new int[2];view.getLocationOnScreen(point);
        return new android.graphics.Rect(point[0],point[1],point[0]+view.getWidth(),point[1]+view.getHeight());
    }
    /** Detached-row geometry is diagnostic only: outer row/list padding need not
     * stay visible when clipToPadding=false. The real attached group bounds,
     * ready rectangles and touch checks below decide whether the row is reachable. */
    @SuppressWarnings({"rawtypes","unchecked"})
    private static String firstRecordViewportEstimate(androidx.recyclerview.widget.RecyclerView list){
        final androidx.recyclerview.widget.RecyclerView.Adapter adapter=list.getAdapter();
        final var holder=adapter.createViewHolder(list,adapter.getItemViewType(1));adapter.bindViewHolder(holder,1);
        final android.view.View row=holder.itemView;
        row.measure(android.view.View.MeasureSpec.makeMeasureSpec(list.getWidth()-list.getPaddingLeft()-list.getPaddingRight(),android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(0,android.view.View.MeasureSpec.UNSPECIFIED));
        row.layout(0,0,row.getMeasuredWidth(),row.getMeasuredHeight());
        final android.view.View choice=row.findViewById(R.id.transfer_row_choice);
        final TextView detail=row.findViewById(R.id.saved_row_name);
        final var target=new android.graphics.Rect(choice.getLeft(),choice.getTop(),choice.getRight(),choice.getBottom());
        final int nameTop=detail.getTop()+detail.getTotalPaddingTop();
        final var name=new android.graphics.Rect(detail.getLeft(),nameTop,detail.getRight(),nameTop+detail.getLayout().getLineBottom(0));
        final int bare=name.bottom-target.top;
        final int withPadding=bare+row.getPaddingTop()+list.getPaddingTop()+list.getPaddingBottom();
        adapter.onViewRecycled(holder);
        return "detachedChoice="+target+" detachedName="+name+" bareGroupPx="+bare+" withOuterPaddingPx="+withPadding+" clipToPadding="+list.getClipToPadding();
    }
    private static final class ReviewGeometry {
        final android.graphics.Rect viewport=new android.graphics.Rect(),choice=new android.graphics.Rect(),name=new android.graphics.Rect();
        int first,last,firstTop; boolean attached,ready; String profile,children;
        String progress(){return first+":"+firstTop;}
        @Override public String toString(){return profile+" visible="+first+".."+last+" firstTop="+firstTop
                +" viewport="+viewport+" choice="+choice+" name="+name+" attached="+attached+" ready="+ready+" children="+children;}
    }
    private static ReviewGeometry reviewGeometry(ActivityScenario<BookmarkTransferActivity> scenario,int index){
        final var result=new AtomicReference<ReviewGeometry>();
        BoundedActivityAction.onActivity(scenario,activity->{
            final var geometry=new ReviewGeometry();
            final androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.transfer_rows);
            final var manager=(androidx.recyclerview.widget.LinearLayoutManager)list.getLayoutManager();
            geometry.first=manager.findFirstVisibleItemPosition();geometry.last=manager.findLastVisibleItemPosition();
            final android.view.View first=manager.findViewByPosition(geometry.first);
            geometry.firstTop=first==null?0:first.getTop();list.getGlobalVisibleRect(geometry.viewport);
            final var configuration=activity.getResources().getConfiguration();
            geometry.profile=configuration.screenWidthDp+"x"+configuration.screenHeightDp+" font="+configuration.fontScale;
            final var children=new StringBuilder();
            for(int i=0;i<list.getChildCount();i++){
                final android.view.View child=list.getChildAt(i);
                children.append(manager.getPosition(child)).append(':').append(child.getTop()).append("..").append(child.getBottom()).append(' ');
            }
            geometry.children=children.toString();
            final var item=manager.findViewByPosition(index+1);geometry.attached=item!=null;
            if(item!=null){
                final android.view.View choice=item.findViewById(R.id.transfer_row_choice);
                final int[] point=new int[2];choice.getLocationOnScreen(point);
                geometry.choice.set(point[0],point[1],point[0]+choice.getWidth(),point[1]+choice.getHeight());
                final TextView detail=item.findViewById(R.id.saved_row_name);detail.getLocationOnScreen(point);
                final int height=detail.getLayout()==null?detail.getLineHeight():detail.getLayout().getLineBottom(0);
                geometry.name.set(point[0],point[1]+detail.getTotalPaddingTop(),point[0]+detail.getWidth(),point[1]+detail.getTotalPaddingTop()+height);
                final var clipped=new android.graphics.Rect();
                geometry.ready=choice.getGlobalVisibleRect(clipped)&&clipped.equals(geometry.choice)
                        &&geometry.viewport.contains(geometry.choice)&&geometry.viewport.contains(geometry.name);
            }
            result.set(geometry);
        });
        return result.get();
    }
    /** Measure the ten fixture items at this real viewport width without moving the list.
     * This supplies a finite travel budget derived from nine records + summary/profile,
     * rather than increasing a fixed gesture count after a failure. No selection fires. */
    @SuppressWarnings({"rawtypes","unchecked"})
    private static int reviewTravelHeight(ActivityScenario<BookmarkTransferActivity> scenario){
        final var result=new java.util.concurrent.atomic.AtomicInteger();
        BoundedActivityAction.onActivity(scenario,activity->{
            final androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.transfer_rows);
            final androidx.recyclerview.widget.RecyclerView.Adapter adapter=list.getAdapter();
            assertEquals("Nine record fixture plus complete summary",10,adapter.getItemCount());
            final int width=list.getWidth()-list.getPaddingLeft()-list.getPaddingRight();
            int total=0;
            for(int i=0;i<adapter.getItemCount();i++){
                final var holder=adapter.createViewHolder(list,adapter.getItemViewType(i));
                adapter.bindViewHolder(holder,i);
                holder.itemView.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(0,android.view.View.MeasureSpec.UNSPECIFIED));
                total+=holder.itemView.getMeasuredHeight();adapter.onViewRecycled(holder);
            }
            result.set(total);
        });
        return result.get();
    }
    // RecyclerView 1.4.0 enters DRAGGING on DOWN to stop a live edge stretch,
    // even from IDLE. There is no public getter for an existing edge effect.
    // Read only: leave its creation, animation and retirement to RecyclerView.
    private static float edgeDistance(androidx.recyclerview.widget.RecyclerView list,String fieldName) {
        try {
            final var field=androidx.recyclerview.widget.RecyclerView.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            final var edge=(android.widget.EdgeEffect)field.get(list);
            return edge==null?0:androidx.core.widget.EdgeEffectCompat.getDistance(edge);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Recheck RecyclerView edge observation after dependency change",failure);
        }
    }

    private record TapState(int scroll,float top,float bottom) {
        boolean settled() {
            return scroll==androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE && top==0 && bottom==0;
        }
    }

    @Test public void idleListWithLiveEdgeCannotReceivePreviewTap() {
        final int idle=androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE;
        assertFalse(new TapState(idle,0,0.1f).settled());
        assertFalse(new TapState(idle,0.1f,0).settled());
        assertFalse(new TapState(androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_SETTLING,0,0).settled());
        assertTrue(new TapState(idle,0,0).settled());
    }

    private static void awaitTapTarget(ActivityScenario<BookmarkTransferActivity> scenario,int index,long deadline) {
        final long until=Math.min(deadline,SystemClock.elapsedRealtime()+5000);
        final var latest=new AtomicReference<TapState>();
        TapState initial=null;
        do {
            BoundedActivityAction.onActivity(scenario,activity->{
                final androidx.recyclerview.widget.RecyclerView list=activity.findViewById(R.id.transfer_rows);
                latest.set(new TapState(list.getScrollState(),edgeDistance(list,"mTopGlow"),edgeDistance(list,"mBottomGlow")));
            });
            if(initial==null)initial=latest.get();
            if(latest.get().settled()) {
                final var geometry=reviewGeometry(scenario,index);
                assertTrue("Target moved out of reach while settling: "+geometry,geometry.ready);
                android.util.Log.i("SavedTap","index="+index+" initial="+initial+" settled="+latest.get());
                return;
            }
            SystemClock.sleep(16); // Off main, sample again while the actual edge animation runs.
        } while(SystemClock.elapsedRealtime()<until);
        throw new AssertionError("Preview never settled for row "+index+": "+initial+" -> "+latest.get());
    }

    /** One touchscreen sequence, without a main-loop wait between DOWN and UP or a tap retry. */
    private static androidx.test.espresso.ViewAction onePreviewTap() {
        return new androidx.test.espresso.ViewAction() {
            @Override public org.hamcrest.Matcher<android.view.View> getConstraints() {
                return click().getConstraints();
            }
            @Override public String getDescription() { return "one finger tap on the settled checkbox"; }
            @Override public void perform(androidx.test.espresso.UiController controller,android.view.View view) {
                assertWholeTarget(view);
                final float[] point=androidx.test.espresso.action.GeneralLocation.CENTER.calculateCoordinates(view);
                final float[] precision=androidx.test.espresso.action.Press.FINGER.describePrecision();
                // Espresso 3.7 Tap.SINGLE can oversleep after injecting DOWN and issue a long press.
                // Schedule both events together on Espresso's injector, using its usual tap duration.
                final long start = SystemClock.uptimeMillis();
                final long end = start + android.view.ViewConfiguration.getTapTimeout() / 2;
                final var down = android.view.MotionEvent.obtain(start, start, android.view.MotionEvent.ACTION_DOWN,
                        point[0], point[1], 1f, 1f, 0, precision[0], precision[1], 0, 0);
                final var up = android.view.MotionEvent.obtain(start, end, android.view.MotionEvent.ACTION_UP,
                        point[0], point[1], 0f, 1f, 0, precision[0], precision[1], 0, 0);
                try {
                    down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                    up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                    assertTrue("Both tap events injected", controller.injectMotionEventSequence(Arrays.asList(down, up)));
                } catch (androidx.test.espresso.InjectEventSecurityException failure) {
                    throw new AssertionError(failure);
                } finally {
                    up.recycle();
                    down.recycle();
                }
            }
        };
    }

    private void touchPreviewRow(ActivityScenario<BookmarkTransferActivity> scenario,int index,String name,long overallDeadline){
        ReviewGeometry geometry=reviewGeometry(scenario,index);
        final var trace=new StringBuilder("target=").append(index).append(" initial ").append(geometry).append('\n');
        final int touchSlop=android.view.ViewConfiguration.get(InstrumentationRegistry.getInstrumentation().getTargetContext()).getScaledTouchSlop();
        final int travel=reviewTravelHeight(scenario);
        // Offscreen traversal covers 70% of the measured viewport per finger swipe.
        // Allow its touch-slop loss, one viewport of row-boundary slack and eight
        // measured alignment corrections. Every swipe must make real progress.
        final int stride=Math.max(1,Math.round(geometry.viewport.height()*0.70f)-2*touchSlop);
        final int limit=(int)Math.ceil((travel+geometry.viewport.height())/(double)stride)+8;
        final long deadline=Math.min(overallDeadline,SystemClock.elapsedRealtime()+10000+limit*2500L);
        trace.append("measuredHeight=").append(travel).append(" stride=").append(stride).append(" gestureLimit=").append(limit).append('\n');
        boolean aligning=false;int reversals=0,lastDirection=0;float lastError=Float.MAX_VALUE,measuredLoss=touchSlop;
        try{
            for(int gesture=0;!geometry.ready&&gesture<limit&&SystemClock.elapsedRealtime()<deadline;gesture++){
                final float delta;
                if(geometry.attached){
                    aligning=true;
                    final int groupHeight=geometry.name.bottom-geometry.choice.top;
                    assertTrue("Checkbox and name cannot fit actual viewport: "+geometry,groupHeight<=geometry.viewport.height());
                    final float idealTop=geometry.viewport.top+(geometry.viewport.height()-groupHeight)/2f;
                    delta=geometry.choice.top-idealTop;
                    if(lastDirection!=0&&Integer.signum((int)delta)!=lastDirection){
                        reversals++;
                        assertTrue("Alignment oscillated without a smaller measured error",Math.abs(delta)<lastError&&reversals<=2);
                    }
                    lastError=Math.abs(delta);
                }else{
                    assertFalse("Aligned target left the viewport instead of converging",aligning);
                    delta=(geometry.first>index+1?-1:1)*geometry.viewport.height()*0.70f;
                }
                final int direction=delta>=0?1:-1;
                // RecyclerView interception and Espresso's discrete MOVE events can
                // consume more than touchSlop. Near that threshold, compensate with
                // the last positive attached movement's actual finger/content loss.
                // Do not reuse a large-swipe loss for large corrections or a reversal.
                final float loss=geometry.attached&&Math.abs(delta)<=touchSlop&&direction==lastDirection?measuredLoss:touchSlop;
                final float distance=Math.min(geometry.viewport.height()*0.70f,Math.abs(delta)+loss);
                trace.append("gesture=").append(gesture).append(" delta=").append(delta).append(" finger=").append(distance).append(" loss=").append(loss).append('\n');
                final ReviewGeometry before=geometry;
                onView(withId(R.id.transfer_rows)).perform(reviewSwipe(direction,distance));
                geometry=reviewGeometry(scenario,index); // Check after EVERY gesture, including the final allowed one.
                trace.append("after ").append(gesture).append(' ').append(geometry).append('\n');
                android.util.Log.i("P062Swipe", "target="+index+" gesture="+gesture+" "+geometry);
                if(before.attached&&geometry.attached){
                    final int moved=direction*(before.choice.top-geometry.choice.top);
                    if(moved>0)measuredLoss=Math.max(touchSlop,distance-moved);
                    trace.append("contentMoved=").append(moved).append(" measuredLoss=").append(measuredLoss).append('\n');
                }
                if(geometry.ready)break;
                assertNotEquals("Swipe made no progress (end or unresponsive viewport)",before.progress(),geometry.progress());
                lastDirection=direction;
            }
            assertTrue("Measured bounded traversal did not reach complete checkbox and name",geometry.ready);
        }catch(RuntimeException|AssertionError failure){
            // Persist all geometry in the instrumentation failure BEFORE scenario
            // teardown; Logcat alone can be pruned or omit the failing Activity.
            throw new AssertionError(failure.getMessage()+"\n"+trace,failure);
        }
        awaitTapTarget(scenario,index,deadline);
        onView(allOf(withId(R.id.saved_row_name),withText(name)))
                .check(matches(isDisplayed()));
        final var choice = onView(allOf(withId(R.id.transfer_row_choice),withTagValue(equalTo(index))));
        final var observed = new AtomicReference<android.widget.CheckBox>();
        final var events = new StringBuffer();
        final var actions = new java.util.ArrayList<Integer>();
        final var deliveredAt = new java.util.ArrayList<Long>();
        final var parent = new AtomicReference<androidx.recyclerview.widget.RecyclerView>();
        final var spy = new androidx.recyclerview.widget.RecyclerView.SimpleOnItemTouchListener() {
            @Override public boolean onInterceptTouchEvent(androidx.recyclerview.widget.RecyclerView list,
                                                           android.view.MotionEvent event) {
                final var child = list.findChildViewUnder(event.getX(),event.getY());
                events.append(" list:").append(android.view.MotionEvent.actionToString(event.getActionMasked()))
                        .append(" position=").append(child==null?-1:list.getChildAdapterPosition(child))
                        .append(" scroll=").append(list.getScrollState());
                return false;
            }
        };
        choice.check(matches(isDisplayed())).check((view,failure)->{
            if(failure!=null)throw failure;
            assertWholeTarget(view);
            assertEquals(view.getContext().getString(R.string.saved_ui_new),((TextView)view).getText().toString());
            assertEquals(view.getContext().getString(R.string.saved_ui_new)+": "+name,view.getContentDescription().toString());
            final androidx.recyclerview.widget.RecyclerView list = view.getRootView().findViewById(R.id.transfer_rows);
            observed.set((android.widget.CheckBox)view);
            parent.set(list);
            list.addOnItemTouchListener(spy);
            events.append("beforeScroll=").append(list.getScrollState());
            view.setOnTouchListener((target,event)->{
                if (event.getActionMasked() != android.view.MotionEvent.ACTION_MOVE) {
                    actions.add(event.getActionMasked());
                    deliveredAt.add(SystemClock.uptimeMillis());
                }
                events.append(" ").append(android.view.MotionEvent.actionToString(event.getActionMasked()))
                        .append("@").append(target.getTag()).append(" scroll=").append(list.getScrollState());
                return false;
            });
        });
        try {
            choice.check(matches(androidx.test.espresso.matcher.ViewMatchers.isChecked())).perform(onePreviewTap());
            choice.check((view,failure)->{
                if(failure!=null)throw failure;
                final boolean bit=owner.snapshot(token).selected[index];
                final boolean checked=((android.widget.CheckBox)view).isChecked();
                events.append(" rebound=").append(view!=observed.get()).append(" checked=").append(checked)
                        .append(" owner=").append(bit);
                android.util.Log.i("SavedTap","index="+index+" "+events);
                assertEquals("One delivered tap",Arrays.asList(android.view.MotionEvent.ACTION_DOWN,
                        android.view.MotionEvent.ACTION_UP),actions);
                final long held = deliveredAt.get(1) - deliveredAt.get(0);
                assertTrue("Delivered tap lasted " + held + " ms", held < android.view.ViewConfiguration.getLongPressTimeout());
                assertFalse("Selection retained after one tap",bit);
            }).check(matches(not(androidx.test.espresso.matcher.ViewMatchers.isChecked())));
        } catch (RuntimeException|AssertionError failure) {
            throw new AssertionError(trace.toString()+events,failure);
        } finally {
            BoundedActivityAction.onMain(()->{
                parent.get().removeOnItemTouchListener(spy);
                observed.get().setOnTouchListener(null);
            },5000);
        }
    }
    private static androidx.test.espresso.ViewAction reviewSwipe(int direction,float distance){
        return new androidx.test.espresso.action.GeneralSwipeAction(androidx.test.espresso.action.Swipe.SLOW,
                view->reviewPoint(view,direction*distance/2),
                view->reviewPoint(view,-direction*distance/2),androidx.test.espresso.action.Press.FINGER);
    }
    private static float[] reviewPoint(android.view.View view,float offset){
        final var viewport=new android.graphics.Rect();assertTrue(view.getGlobalVisibleRect(viewport));
        return new float[]{viewport.exactCenterX(),viewport.exactCenterY()+offset};
    }
    private static void assertWholeTarget(android.view.View view){
        final var visible=new android.graphics.Rect();assertTrue(view.getGlobalVisibleRect(visible));
        final int[] position=new int[2];view.getLocationOnScreen(position);
        assertEquals(new android.graphics.Rect(position[0],position[1],position[0]+view.getWidth(),position[1]+view.getHeight()),visible);
        assertTrue(view.getHeight()>=Math.round(48*view.getResources().getDisplayMetrics().density));
    }
    /** Normal transfer content can scroll; review actions remain outside the primary row viewport in both skins. */
    private static androidx.test.espresso.ViewAction scrollWhenScrollable(){
        return new androidx.test.espresso.ViewAction(){
            @Override public org.hamcrest.Matcher<android.view.View> getConstraints(){return org.hamcrest.Matchers.<android.view.View>any(android.view.View.class);}
            @Override public String getDescription(){return "scroll to the view only when it is inside a ScrollView";}
            @Override public void perform(androidx.test.espresso.UiController controller,android.view.View view){
                for(android.view.ViewParent parent=view.getParent();parent!=null;parent=parent.getParent())
                    if(parent instanceof android.widget.ScrollView){androidx.test.espresso.action.ViewActions.scrollTo().perform(controller,view);return;}
            }
        };
    }
    private void logApplyGeometry(ActivityScenario<BookmarkTransferActivity> scenario,String phase){
        BoundedActivityAction.onActivity(scenario,activity->{
            final var snapshot=owner.snapshot(token);int selected=0;
            if(snapshot.selected!=null)for(final boolean value:snapshot.selected)if(value)selected++;
            final android.view.View apply=activity.findViewById(R.id.transfer_apply);
            final android.view.View scroll=activity.findViewById(R.id.transfer_rows);
            final var clipped=new android.graphics.Rect();final boolean visible=apply.getGlobalVisibleRect(clipped);
            final int[] position=new int[2];apply.getLocationOnScreen(position);
            final var full=new android.graphics.Rect(position[0],position[1],position[0]+apply.getWidth(),position[1]+apply.getHeight());
            final var viewport=new android.graphics.Rect();scroll.getGlobalVisibleRect(viewport);
            final var window=new android.graphics.Rect();apply.getWindowVisibleDisplayFrame(window);
            final var focus=activity.getCurrentFocus();
            final var configuration=activity.getResources().getConfiguration();
            android.util.Log.i("P039Reachability",phase+" state="+snapshot.state+" selected="+selected
                    +" screenDp="+configuration.screenWidthDp+"x"+configuration.screenHeightDp
                    +" fontScale="+configuration.fontScale+" orientation="+configuration.orientation
                    +" applyVisibility="+apply.getVisibility()+" enabled="+apply.isEnabled()+" shown="+apply.isShown()
                    +" full="+full+" clipped="+clipped+" visible="+visible+" window="+window
                    +" scrollViewport="+viewport+" scrollY="+scroll.getScrollY()+" scrollHeight="+scroll.getHeight()
                    +" padding="+scroll.getPaddingLeft()+","+scroll.getPaddingTop()+","+scroll.getPaddingRight()+","+scroll.getPaddingBottom()
                    +" attachedRows="+((android.view.ViewGroup)scroll).getChildCount()+" focus="+(focus==null?"none":focus.getClass().getSimpleName()+"#"+focus.getId()));
        });
    }
    // Launch replaces the fixture session. Teardown must cancel and await the real Activity owner.
    private void retainActivityToken(BookmarkTransferActivity activity) {
        try {
            final var field = BookmarkTransferActivity.class.getDeclaredField("token");
            field.setAccessible(true);
            token = (String) field.get(activity);
            assertNotNull(owner.snapshot(token));
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    @Test public void packedDraftRestoresExactCodeUnitsWithoutAnEditorOwner() {
        var strings = new Bundle();
        String name = "Garden ".repeat(38000) + "\ud800";
        String topic = "🌍".repeat(90000);
        strings.putString("bookmark.name", name);
        strings.putString("bookmark.topic", topic);
        strings.putString("bookmark.originalUrl", "https://example.invalid/original");
        strings.putInt("bookmark.nameEnd", 237);
        var state = new Bundle();
        new EditorDraft().save(state, strings);
        assertTrue(state.containsKey("bookmark.packed"));
        assertFalse(state.containsKey("bookmark.name"));
        var parcel = android.os.Parcel.obtain();
        try {
            parcel.writeBundle(state);
            assertTrue(parcel.dataSize() < 256 * 1024);
            parcel.setDataPosition(0);
            Bundle restored = new EditorDraft().restore(parcel.readBundle(getClass().getClassLoader()));
            assertNotNull(restored);
            assertEquals(name, restored.getString("bookmark.name"));
            assertEquals(topic, restored.getString("bookmark.topic"));
            assertEquals("https://example.invalid/original", restored.getString("bookmark.originalUrl"));
            assertEquals(237, restored.getInt("bookmark.nameEnd"));
        } finally { parcel.recycle(); }
    }

    private static crypto.crab.app.purl.model.UrlRecord oversizedLink() {
        var record = new crypto.crab.app.purl.model.UrlRecord();
        record.url = "https://example.invalid/" + "x".repeat(16385);
        record.name = "Garden";
        record.timestamp = 123;
        UrlRecordDao.updateOrCreate(record);
        return record;
    }

    private void awaitControl(ActivityScenario<BookmarkTransferActivity> scenario, int id) throws Exception {
        await(() -> {
            var ready = new java.util.concurrent.atomic.AtomicBoolean();
            scenario.onActivity(activity -> {
                android.view.View item = activity.findViewById(id);
                ready.set(item != null && item.isShown() && item.isEnabled());
            });
            return ready.get();
        }, "Visible transfer control " + id);
    }

    private void startMixedExport(ActivityScenario<BookmarkTransferActivity> scenario) throws Exception {
        scenario.onActivity(activity -> {
            retainActivityToken(activity);
            activity.findViewById(R.id.transfer_export).performClick();
        });
        awaitState(BookmarkTransferCoordinator.State.REVIEW_EXPORT);
        awaitControl(scenario, R.id.saved_export_without);
        assertEquals(0, call("status", null).getInt("opened"));
    }

    @Test public void mixedExportRetainsSnapshotAndOneConsentThroughRotation() throws Exception {
        var original = row("one", "Original", 1);
        UrlRecordDao.importNew(Collections.singletonList(original));
        var omitted = oversizedLink();
        var expected = new ByteArrayOutputStream();
        try (var writer = BookmarkTransferCodec.writer(expected)) {
            BookmarkTransferCodec.start(writer);
            BookmarkTransferCodec.writeRecord(writer, original, false);
            BookmarkTransferCodec.finish(writer);
        }
        var launches = new java.util.concurrent.atomic.AtomicInteger();
        var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_CREATE_DOCUMENT.equals(intent.getAction())) return null;
                launches.incrementAndGet();
                assertEquals("application/json", intent.getType());
                assertTrue(intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false));
                return new Instrumentation.ActivityResult(Activity.RESULT_OK,
                        new Intent().setData(BookmarkTransferProvider.uri("destination")));
            }
        };
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.addMonitor(monitor);
        try (var scenario = ActivityScenario.launch(BookmarkTransferActivity.class)) {
            startMixedExport(scenario);
            var cancelled = owner.snapshot(token).candidate;
            scenario.onActivity(activity -> activity.findViewById(R.id.transfer_cancel).performClick());
            awaitState(BookmarkTransferCoordinator.State.CANCELLED);
            assertFalse(owner.consent(token, cancelled));
            assertEquals(0, launches.get());
            assertEquals(0, ownedStages());
            startMixedExport(scenario);
            var reviewed = owner.snapshot(token).candidate;
            assertFalse(owner.consent(token, cancelled));
            scenario.recreate();
            awaitControl(scenario, R.id.saved_export_without);
            assertSame(reviewed, owner.snapshot(token).candidate);
            // Change the book after staging. Output must match the reviewed bytes.
            UrlRecordDao.importNew(Collections.singletonList(row("later", "Later", 2)));
            scenario.onActivity(activity -> {
                var consent = activity.findViewById(R.id.saved_export_without);
                consent.performClick();
                consent.performClick();
                assertEquals(activity.getString(R.string.saved_export_counts, 1, 1),
                        activity.<TextView>findViewById(R.id.saved_export_scope).getText().toString());
            });
            awaitState(BookmarkTransferCoordinator.State.PICK_EXPORT);
            assertFalse(owner.consent(token, reviewed));
            assertEquals(0, launches.get());
            scenario.onActivity(activity -> activity.findViewById(R.id.transfer_destination).performClick());
            awaitState(BookmarkTransferCoordinator.State.COMPLETE);
            await(() -> call("status", null).getInt("closed") == 1, "Destination closed once");
            awaitControl(scenario, R.id.transfer_done);
            scenario.onActivity(activity -> assertTrue(activity.<TextView>findViewById(R.id.transfer_info)
                    .getText().toString().contains(activity.getString(R.string.saved_export_counts, 1, 1))));
            assertEquals(1, launches.get());
            assertEquals(1, call("status", null).getInt("opened"));
            assertArrayEquals(expected.toByteArray(), call("output", null).getByteArray("bytes"));
            assertEquals("Garden", UrlRecordDao.findByUrl(omitted.url).name);
            assertEquals(0, ownedStages());
        } finally { instrumentation.removeMonitor(monitor); }
    }

    @Test public void changedOmittedLinkRemainsLockedAfterEditorRotation() throws Exception {
        UrlRecordDao.importNew(Collections.singletonList(row("one", "Original", 1)));
        var omitted = oversizedLink();
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var picker = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_CREATE_DOCUMENT.equals(intent.getAction())) return null;
                throw new AssertionError("Edit must never launch a destination");
            }
        };
        instrumentation.addMonitor(picker);
        try (var scenario = ActivityScenario.launch(BookmarkTransferActivity.class)) {
            startMixedExport(scenario);
            var reviewed = owner.snapshot(token).candidate;
            omitted.name = "Changed";
            UrlRecordDao.updateOrCreate(omitted);
            scenario.onActivity(activity -> activity.<androidx.recyclerview.widget.RecyclerView>
                    findViewById(R.id.transfer_rows).scrollToPosition(1));
            awaitControl(scenario, R.id.saved_export_edit);
            var launch = instrumentation.addMonitor(AddressBookDetailActivity.class.getName(), null, false);
            scenario.onActivity(activity -> activity.findViewById(R.id.saved_export_edit).performClick());
            var editor = (AddressBookDetailActivity) instrumentation.waitForMonitorWithTimeout(launch, 10000);
            assertNotNull(editor);
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> assertStaleEditor(editor));
            var rotation = instrumentation.addMonitor(AddressBookDetailActivity.class.getName(), null, false);
            instrumentation.runOnMainSync(editor::recreate);
            var restored = (AddressBookDetailActivity) instrumentation.waitForMonitorWithTimeout(rotation, 10000);
            assertNotNull(restored);
            instrumentation.waitForIdleSync();
            try { instrumentation.runOnMainSync(() -> assertStaleEditor(restored)); }
            finally { instrumentation.runOnMainSync(restored::finish); }
            awaitState(BookmarkTransferCoordinator.State.CANCELLED);
            assertFalse(owner.consent(token, reviewed));
            assertEquals(0, call("status", null).getInt("opened"));
            assertEquals(0, ownedStages());
            assertEquals("Changed", UrlRecordDao.findByUrl(omitted.url).name);
            assertEquals("Original", UrlRecordDao.findByUrl("https://example.invalid/one").name);
        } finally { instrumentation.removeMonitor(picker); }
    }

    private static void assertStaleEditor(AddressBookDetailActivity activity) {
        assertEquals(activity.getString(R.string.editor_title_edit),
                activity.<TextView>findViewById(R.id.label).getText().toString());
        assertEquals(activity.getString(R.string.editor_changed_source),
                activity.<TextView>findViewById(R.id.address_storage_error).getText().toString());
        assertFalse(activity.findViewById(R.id.add_save_reason_row).isShown());
        assertFalse(activity.findViewById(R.id.add_actions).isShown());
        assertEquals("", activity.<TextView>findViewById(R.id.add_url).getText().toString());
        assertFalse(activity.findViewById(R.id.add_save).isEnabled());
        activity.findViewById(R.id.add_save).performClick();
        assertFalse(activity.isFinishing());
    }

    @Test public void onlyBlockingExportFailuresHaveAnErrorHeading() throws Exception {
        try (var scenario = ActivityScenario.launch(BookmarkTransferActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                retainActivityToken(activity);
                final var scene = new SavedTransferScene(activity);
                final var session = new BookmarkTransferCoordinator.Session();
                final var host = activity.findViewById(R.id.saved_transfer_message);
                session.state = BookmarkTransferCoordinator.State.FAILED;
                for (var failure : BookmarkTransferCoordinator.Failure.values()) {
                    if (failure == BookmarkTransferCoordinator.Failure.NONE) continue;
                    session.failure = failure;
                    final var snapshot = new BookmarkTransferCoordinator.Snapshot(session, false);
                    scene.render(snapshot, false, 0, true);
                    assertExportHeading(host, failure != BookmarkTransferCoordinator.Failure.BUSY);
                    scene.render(snapshot, false, 0, false);
                    assertExportHeading(host, false);
                    scene.render(snapshot, true, 0, true);
                    assertExportHeading(host, false);
                }
                session.state = BookmarkTransferCoordinator.State.CANCELLED;
                session.failure = BookmarkTransferCoordinator.Failure.NONE;
                scene.render(new BookmarkTransferCoordinator.Snapshot(session, false), false, 0, true);
                assertExportHeading(host, false);
            });
        }
    }

    @Test public void optionalOmissionStaysAWarningWhenOtherLinksFit() throws Exception {
        final var show = BookmarkTransferActivity.class.getDeclaredMethod("showExportReview", UrlRecordDao.Candidate.class);
        show.setAccessible(true);
        final var row = new UrlRecordDao.Omission("Garden", 1, 0, "fixture");
        try (var scenario = ActivityScenario.launch(BookmarkTransferActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                retainActivityToken(activity);
                for (int included : new int[]{0, 1}) {
                    try {
                        show.invoke(activity, new UrlRecordDao.Candidate(included, java.util.List.of(row), false));
                    } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                    final androidx.recyclerview.widget.RecyclerView rows = activity.findViewById(R.id.transfer_rows);
                    final var header = bindHeader(rows, rows.getAdapter());
                    assertExportHeading(header, included == 0);
                    assertEquals(included > 0, header.findViewById(R.id.saved_export_without) != null);
                }
            });
        }
    }

    private static <T extends androidx.recyclerview.widget.RecyclerView.ViewHolder> android.view.View bindHeader(
            android.view.ViewGroup rows, androidx.recyclerview.widget.RecyclerView.Adapter<T> adapter) {
        final T holder = adapter.createViewHolder(rows, adapter.getItemViewType(0));
        adapter.bindViewHolder(holder, 0);
        return holder.itemView;
    }

    private static void assertExportHeading(android.view.View host, boolean blocked) {
        final TextView body = host.findViewWithTag("saved.message.body");
        final var bubble = (android.view.ViewGroup) body.getParent();
        final var heading = (TextView) bubble.getChildAt(0);
        final var c = heading.getContext();
        assertTrue(heading.isAccessibilityHeading());
        assertEquals(blocked ? c.getString(R.string.saved_export_error_heading, heading.getText()) : null,
                heading.getContentDescription());
        assertEquals(blocked, heading.getCurrentTextColor() == c.getColor(R.color.saved_export_error));
        assertEquals(blocked && !SavedUi.z(c), heading.getCompoundDrawablesRelative()[0] != null);
        assertNotEquals(c.getColor(R.color.saved_export_error), body.getCurrentTextColor());
    }

    @Test public void missingRetainedSessionShowsUncertaintyWithoutReplaying() throws Exception {
        final var launches = new java.util.concurrent.atomic.AtomicInteger();
        final var seen = new AtomicReference<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())
                        && !Intent.ACTION_CREATE_DOCUMENT.equals(intent.getAction())) return null;
                seen.set(intent);
                launches.incrementAndGet();
                return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.addMonitor(monitor);
        try {
            for (final boolean export : new boolean[]{false, true}) {
                final int originalLaunches = launches.get();
                try (var scenario = ActivityScenario.launch(BookmarkTransferActivity.class);
                     var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                    final var tokenField = BookmarkTransferActivity.class.getDeclaredField("token");
                    final var direction = BookmarkTransferActivity.class.getDeclaredField("exportOperation");
                    tokenField.setAccessible(true);
                    direction.setAccessible(true);
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        try {
                            tokenField.set(activity, "lost-process-session");
                            direction.setBoolean(activity, export);
                        } catch (IllegalAccessException failure) { throw new AssertionError(failure); }
                    });
                    for (int recreation = 0; recreation < 2; recreation++) {
                        scenario.recreate();
                        onView(withText(R.string.saved_ui_lost)).check((view, failure) -> {
                            if (failure != null) throw failure;
                            assertTrue(view.isShown());
                            assertEquals(((TextView) view).getText().toString(),
                                    view.createAccessibilityNodeInfo().getText().toString());
                        });
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            final var body = (TextView) activity.findViewById(R.id.transfer_info);
                            final String copy = activity.getString(export ? R.string.saved_ui_export_lost_body : R.string.saved_ui_lost_body);
                            assertTrue(body.isShown());
                            assertEquals(copy, body.getText().toString());
                            assertEquals(copy, body.createAccessibilityNodeInfo().getText().toString());
                            try { token = (String) tokenField.get(activity); }
                            catch (IllegalAccessException failure) { throw new AssertionError(failure); }
                        });
                        assertFalse(owner.snapshot(token).busy);
                        assertEquals(originalLaunches, launches.get());
                        assertEquals(0, call("status", null).getInt("opened"));
                    }
                    BoundedActivityAction.onActivity(scenario,
                            activity -> assertTrue(activity.findViewById(R.id.transfer_import).performClick()));
                    assertEquals(originalLaunches + 1, launches.get());
                    assertEquals(Intent.ACTION_OPEN_DOCUMENT, seen.get().getAction());
                    onView(withText(R.string.saved_ui_lost))
                            .check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
                    assertEquals(0, call("status", null).getInt("opened"));
                }
            }
        } finally { instrumentation.removeMonitor(monitor); }
    }
    @Test public void copyOwnsNullOpenReadWriteFlushAndCloseFailures()throws Exception{
        for(final String mode:new String[]{"null-input","null-output","read","write","flush","close"}){
            final var session=new BookmarkTransferCoordinator.Session();final boolean[]closed={false,false};
            final InputStream input=new ByteArrayInputStream(new byte[]{1}){
                @Override public synchronized int read(byte[] bytes,int offset,int length){if(mode.equals("read"))throw new IllegalStateException("Synthetic read");return super.read(bytes,offset,length);}
                @Override public void close()throws IOException{closed[0]=true;super.close();}
            };
            final OutputStream output=new ByteArrayOutputStream(){
                @Override public synchronized void write(byte[] bytes,int offset,int length){if(mode.equals("write"))throw new IllegalStateException("Synthetic write");super.write(bytes,offset,length);}
                @Override public void flush()throws IOException{if(mode.equals("flush"))throw new IOException("Synthetic flush");}
                @Override public void close()throws IOException{closed[1]=true;if(mode.equals("close"))throw new IOException("Synthetic close");}
            };
            try{BookmarkTransferCoordinator.copy(session,()->mode.equals("null-input")?null:input,()->mode.equals("null-output")?null:output);fail();}
            catch(IOException|IllegalStateException expected){}
            if(!mode.equals("null-input"))assertTrue(closed[0]);if(!mode.startsWith("null"))assertTrue(closed[1]);
        }
    }
    private void source(BookmarkTransferRecord...rows)throws Exception{
        final var bytes=new ByteArrayOutputStream();try(final var writer=BookmarkTransferCodec.writer(bytes)){
            BookmarkTransferCodec.start(writer);for(int i=0;i<rows.length;i++)BookmarkTransferCodec.writeRecord(writer,rows[i],i!=0);BookmarkTransferCodec.finish(writer);
        }
        final var extras=new Bundle();extras.putByteArray("bytes",bytes.toByteArray());call("source",extras);
    }
    private Bundle call(String method,Bundle extras){return context.getContentResolver().call(BookmarkTransferProvider.uri("source"),method,null,extras);}
    private void awaitState(BookmarkTransferCoordinator.State state)throws Exception{await(()->owner.snapshot(token).state==state&&!owner.snapshot(token).busy,"Transfer state "+state);}
    private static void await(BooleanSupplier condition,String message)throws Exception{final long deadline=SystemClock.elapsedRealtime()+10000;while(!condition.getAsBoolean()&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(25);assertTrue(message,condition.getAsBoolean());}
    private int ownedStages(){final var files=context.getCacheDir().listFiles((dir,name)->name.startsWith("purl-bookmarks-")&&name.endsWith(".json"));return files==null?0:files.length;}
    private static BookmarkTransferRecord row(String path,String name,long timestamp){return new BookmarkTransferRecord("https://example.invalid/"+path,name,null,"",timestamp,true);}
}
