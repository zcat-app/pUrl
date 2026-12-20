package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.DialogInterface;
import android.view.View;
import android.widget.RadioButton;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.model.ArchiveLimitSettings;
import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import static org.junit.Assert.*;

/** Real Settings owners and private preference files in a disposable host application. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ArchiveSizeLimitsHostTest {
    private static final long MIB=1024L*1024;
    private static final int SAVE=DialogInterface.BUTTON_POSITIVE, CANCEL=DialogInterface.BUTTON_NEGATIVE;
    private Application app;
    private Path record;

    @Before public void fixture() throws Exception {
        app=ApplicationProvider.getApplicationContext();
        record=app.getFilesDir().toPath().resolve("archive-limit-v1");
        assertTrue(ArchiveLimitSettings.available());
        assertEquals(64*MIB,ArchiveLimits.current().inputBytes);
        assertTrue(SharedPreferencesUtils.setAppLanguage(app,"en"));
        LiveFileSettings.save(app,128);
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        final long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
        do {
            ShadowLooper.idleMainLooper(10,TimeUnit.MILLISECONDS);
            if(condition.getAsBoolean())return;
            Thread.sleep(5);
        }while(System.nanoTime()<end);
        fail("Settings action did not settle");
    }

    private static SettingsActivity ready(ActivityController<SettingsActivity> owner) throws Exception {
        final var screen=owner.get();
        waitFor(()->screen.findViewById(R.id.settings_file_limit).isEnabled());
        return screen;
    }

    private static AlertDialog open(SettingsActivity screen) {
        final View row=screen.findViewById(R.id.settings_archive_limit);
        assertTrue(row.isEnabled());
        assertTrue(row.performClick());
        final var dialog=(AlertDialog)ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());
        return dialog;
    }

    private static void selected(AlertDialog dialog,int mib) {
        assertEquals(mib==64,dialog.<RadioButton>findViewById(R.id.archive_limit_64).isChecked());
        assertEquals(mib==128,dialog.<RadioButton>findViewById(R.id.archive_limit_128).isChecked());
    }

    private static void choose(AlertDialog dialog,int mib) {
        final RadioButton option=dialog.findViewById(mib==64?R.id.archive_limit_64:R.id.archive_limit_128);
        assertTrue(option.isEnabled() && option.isClickable());
        assertFalse(option.isChecked());
        // RadioGroup observes checked changes. performClick can return false
        // without a separate OnClickListener even when the selection changed.
        option.performClick();
        selected(dialog,mib);
        assertTrue(dialog.getButton(SAVE).isEnabled());
    }

    private static void dismiss(AlertDialog dialog,int button) throws Exception {
        assertTrue(dialog.getButton(button).performClick());
        waitFor(()->!dialog.isShowing());
        ShadowLooper.idleMainLooper(20,TimeUnit.MILLISECONDS);
    }

    private static void contains(AlertDialog dialog,String text) {
        final String actual=SettingsSectionsHostTest.text(dialog.getWindow().getDecorView());
        assertTrue("Missing "+text+" in "+actual,actual.contains(text));
    }

    @Test public void savedOptInLoadsWithoutChangingTheDefault() throws Exception {
        ArchiveLimitSettings.save(app,128);
        assertEquals(128*MIB,ArchiveLimitSettings.snapshot(app).inputBytes);
        assertEquals(64*MIB,ArchiveLimits.current().inputBytes);
        final var owner=Robolectric.buildActivity(SettingsActivity.class).setup();
        try {
            final var screen=ready(owner);
            selected(open(screen),128);
            assertTrue(screen.findViewById(R.id.settings_file_limit).isEnabled());
            assertEquals("128\n",Files.readString(record));
        } finally { owner.pause().stop().destroy(); }
    }

    @Test public void defaultDraftRotationCancelSaveReloadAndLowering() throws Exception {
        assertTrue(Files.notExists(record));
        assertEquals(64,ArchiveLimitSettings.read(app));
        var owner=Robolectric.buildActivity(SettingsActivity.class).setup();
        try {
            final var initial=open(ready(owner));
            selected(initial,64);
            contains(initial,owner.get().getString(R.string.size_over,128,64));
            choose(initial,128);
            contains(initial,owner.get().getString(R.string.size_equal,128,128));
            owner=owner.recreate();
            ready(owner);
            final var restored=(AlertDialog)ShadowDialog.getLatestDialog();
            assertNotSame(initial,restored);
            selected(restored,128);
            dismiss(restored,CANCEL);
            assertTrue("Cancel must not materialize the default",Files.notExists(record));
            final var save=open(ready(owner));
            selected(save,64);
            choose(save,128);
            dismiss(save,SAVE);
            assertEquals(128,ArchiveLimitSettings.read(app));
        } finally { owner.pause().stop().destroy(); }
        final var frozen=ArchiveLimitSettings.snapshot(app);
        final var review=frozen.transfer(128,false);
        final var fresh=Robolectric.buildActivity(SettingsActivity.class).setup();
        try {
            final var screen=ready(fresh);
            final TextView label=screen.findViewById(R.id.settings_archive_limit_value);
            assertEquals(screen.getString(R.string.size_archive_summary,128),label.getText().toString());
            final var lower=open(screen);
            selected(lower,128);
            choose(lower,64);
            dismiss(lower,SAVE);
            assertEquals(screen.getString(R.string.size_archive_summary,64),label.getText().toString());
        } finally { fresh.pause().stop().destroy(); }
        final var next=ArchiveLimitSettings.snapshot(app);
        assertEquals(64*MIB,next.inputBytes);
        assertEquals(128*MIB,next.supportedBytes);
        assertTrue(next.transfer(128,false).reviewed(128*MIB,false));
        assertFalse(next.transfer(128,false).reviewed(17*MIB,true));
        assertEquals(128*MIB,review.receiveBytes);
        assertFalse(review.matchesStart(LiveFileSettings.read(app),next));
        assertTrue(review.matchesSendStart(LiveFileSettings.read(app),next));
    }

    @Test public void committedRecordOnlyAndStrictReadBounds() throws Exception {
        ArchiveLimitSettings.save(app,128);
        final var pending=record.resolveSibling("archive-limit-v1.new");
        Files.writeString(pending,"64\n");
        try {
            assertEquals(128,ArchiveLimitSettings.read(app));
            assertEquals("64\n",Files.readString(pending));
        } finally { Files.delete(pending); }
        for(int mib:new int[]{0,16,65,129,2047}) {
            assertThrows(IllegalArgumentException.class,()->ArchiveLimitSettings.save(app,mib));
            assertEquals(128,ArchiveLimitSettings.read(app));
        }
        for(String invalid:new String[]{"","64","064\n","16\n","128\n0","64\n64\n","128\r\n"}) {
            Files.writeString(record,invalid);
            assertEquals(crypto.crab.app.purl.model.ArchiveAdmissionException.Reason.SETTING,
                    assertThrows(crypto.crab.app.purl.model.ArchiveAdmissionException.class,
                            ()->ArchiveLimitSettings.snapshot(app)).reason);
            assertEquals(invalid,Files.readString(record));
        }
    }

    @Test public void corruptRecordNeedsExplicitRepairAndFailedWriteRetainsChoice() throws Exception {
        Files.writeString(record,"bad");
        final var owner=Robolectric.buildActivity(SettingsActivity.class).setup();
        try {
            final var screen=ready(owner);
            final var repair=open(screen);
            selected(repair,0);
            contains(repair,screen.getString(R.string.size_archive_unreadable));
            assertFalse(repair.getButton(SAVE).isEnabled());
            choose(repair,64);
            dismiss(repair,SAVE);
            assertEquals(64,ArchiveLimitSettings.read(app));
            final var dialog=open(screen);
            choose(dialog,128);
            final var blocker=Files.createDirectory(record.resolveSibling("archive-limit-v1.new"));
            final var marker=Files.createFile(blocker.resolve("occupied"));
            try {
                assertTrue(dialog.getButton(SAVE).performClick());
                waitFor(()->dialog.isShowing() && dialog.getButton(SAVE).isEnabled());
                contains(dialog,screen.getString(R.string.size_failed,64));
                selected(dialog,128);
                assertEquals(64,ArchiveLimitSettings.read(app));
            } finally { Files.delete(marker); Files.delete(blocker); }
            dismiss(dialog,SAVE);
            assertEquals(128,ArchiveLimitSettings.read(app));
            assertEquals(128,LiveFileSettings.read(app));
        } finally { owner.pause().stop().destroy(); }
    }

    @Test public void effectiveCapacityAndStartGuardReadIndependentRecords() throws Exception {
        LiveFileSettings.save(app,32);
        for(int mib:new int[]{64,128}) {
            ArchiveLimitSettings.save(app,mib);
            final var snapshot=ArchiveLimitSettings.snapshot(app);
            final var review=snapshot.transfer(LiveFileSettings.read(app),false);
            assertEquals(32*MIB,review.receiveBytes);
            assertTrue(review.acceptsOffer(32*MIB));
            assertFalse(review.acceptsOffer(32*MIB+1));
            ArchiveLimitSettings.save(app,mib==64?128:64);
            assertTrue(review.matchesStart(LiveFileSettings.read(app),ArchiveLimitSettings.snapshot(app)));
            LiveFileSettings.save(app,31);
            assertFalse(review.matchesStart(LiveFileSettings.read(app),ArchiveLimitSettings.snapshot(app)));
            assertEquals(32*MIB,review.receiveBytes);
            LiveFileSettings.save(app,32);
        }
    }

    private static AlertDialog accessibleOpen(SettingsActivity screen,int id) {
        final View row=screen.findViewById(id);
        assertTrue(row.isEnabled() && row.isFocusable() && row.isScreenReaderFocusable());
        assertTrue(row.requestFocusFromTouch());
        assertTrue(row.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null));
        final var opened=(AlertDialog)ShadowDialog.getLatestDialog();
        assertTrue(opened.isShowing());
        return opened;
    }

    private static void backToRow(SettingsActivity screen,AlertDialog dialog,int id) throws Exception {
        final String editor=id==R.id.settings_archive_limit?"first (archive)":"second (file)";
        final View row=screen.findViewById(id);
        final View before=screen.getCurrentFocus();
        // Exercise the dialog callback directly. Synthetic key-up on this API 36
        // host does not dispatch system Back. s6EditorAccessibilityAndBack covers
        // the real Android Back path with Espresso on API 30 and 36.
        dialog.onBackPressed();
        try {
            waitFor(()->!dialog.isShowing() && row.hasFocus());
        } catch(AssertionError timeout) {
            String details=editor+" Back callback: showing="+dialog.isShowing()
                    +", activityWindowFocused="+screen.hasWindowFocus()+", before="+before
                    +", activityFocus="+screen.getCurrentFocus()+", dialogFocus="+dialog.getCurrentFocus()
                    +", row="+row+", rowEnabled="+row.isEnabled()+", rowHasFocus="+row.hasFocus();
            assertFalse("Dialog failed to dismiss: "+details,dialog.isShowing());
            assertTrue("Focus did not return: "+details,row.hasFocus());
            throw timeout;
        }
        assertFalse(editor,screen.isFinishing());
        assertTrue(editor,row.isEnabled());
    }

    @Test public void accessibleActivationAndBackReturnToEachUnchangedSetting() throws Exception {
        final var owner=Robolectric.buildActivity(SettingsActivity.class).setup();
        try {
            var screen=ready(owner);
            var archive=accessibleOpen(screen,R.id.settings_archive_limit);
            choose(archive,128);
            backToRow(screen,archive,R.id.settings_archive_limit);
            assertTrue(Files.notExists(record));
            var file=accessibleOpen(screen,R.id.settings_file_limit);
            file.<android.widget.EditText>findViewById(R.id.live_limit_value).setText("32");
            backToRow(screen,file,R.id.settings_file_limit);
            assertEquals(128,LiveFileSettings.read(app));
            dismiss(accessibleOpen(screen,R.id.settings_archive_limit),CANCEL);
            dismiss(accessibleOpen(screen,R.id.settings_file_limit),CANCEL);
        } finally { owner.pause().stop().destroy(); }
    }

    @Test public void compactLargeTextAndNormalEditorsKeepLocalizedChoicesAndActions() throws Exception {
        LiveFileSettings.save(app,32);
        for(String language:new String[]{"en","cs","es","ru"})for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}) {
            final int width=scale==1?822:624;
            final boolean dark=skin==Appearance.Skin.ZORRO;
            RuntimeEnvironment.setQualifiers(language+"-w"+width/2+"dp-h891dp-port-"+(dark?"night":"notnight")+"-xhdpi");
            RuntimeEnvironment.setFontScale(scale);
            assertTrue(SharedPreferencesUtils.setAppLanguage(app,language));
            assertTrue(SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin)
                    .mode(dark?Appearance.Mode.DARK:Appearance.Mode.LIGHT)));
            final var owner=Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                final var screen=ready(owner);
                assertEquals(language,screen.getResources().getConfiguration().getLocales().get(0).getLanguage());
                final var dialog=open(screen);
                selected(dialog,64);
                contains(dialog,screen.getString(R.string.size_under,32,64));
                choose(dialog,128);
                contains(dialog,screen.getString(R.string.size_under,32,128));
                final View decor=dialog.getWindow().getDecorView();
                decor.measure(View.MeasureSpec.makeMeasureSpec(width-64,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(1782,View.MeasureSpec.AT_MOST));
                decor.layout(0,0,decor.getMeasuredWidth(),decor.getMeasuredHeight());
                for(int id:new int[]{R.id.archive_limit_64,R.id.archive_limit_128}) {
                    final RadioButton option=dialog.findViewById(id);
                    assertTrue(option.isEnabled() && option.isClickable());
                    assertTrue(option.getHeight()>=96);
                    assertEquals(screen.getString(id==R.id.archive_limit_64?R.string.size_default:R.string.size_large),
                            option.getText().toString());
                }
                for(int button:new int[]{SAVE,CANCEL}) {
                    final var action=dialog.getButton(button);
                    assertTrue(action.isShown() && action.isEnabled() && action.getHeight()>0);
                }
                dismiss(dialog,CANCEL);
                final var file=accessibleOpen(screen,R.id.settings_file_limit);
                final View fileDecor=file.getWindow().getDecorView();
                fileDecor.measure(View.MeasureSpec.makeMeasureSpec(width-64,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(1782,View.MeasureSpec.AT_MOST));
                fileDecor.layout(0,0,fileDecor.getMeasuredWidth(),fileDecor.getMeasuredHeight());
                final android.widget.EditText input=file.findViewById(R.id.live_limit_value);
                assertEquals("32",input.getText().toString());
                assertEquals(screen.getString(R.string.size_file_input),input.getContentDescription().toString());
                assertTrue(input.getWidth()>0 && input.getHeight()>=96);
                contains(file,screen.getString(R.string.size_file_range));
                for(int button:new int[]{SAVE,CANCEL}){
                    final var action=file.getButton(button);
                    assertTrue(action.isShown() && action.isEnabled() && action.getHeight()>0);
                }
                dismiss(file,CANCEL);
                assertEquals(64,ArchiveLimitSettings.read(app));
                assertEquals(32,LiveFileSettings.read(app));
            } finally { owner.pause().stop().destroy(); }
        }
    }
}
