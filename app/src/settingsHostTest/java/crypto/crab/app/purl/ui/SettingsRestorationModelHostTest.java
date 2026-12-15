package crypto.crab.app.purl.ui;

import android.app.Application;
import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import crypto.crab.app.purl.utils.SharingServerSaveGate;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.SettingsPresentation.Page.APPEARANCE;
import static crypto.crab.app.purl.ui.SettingsPresentation.Page.BROWSING;
import static crypto.crab.app.purl.ui.SettingsPresentation.Page.HOME;
import static crypto.crab.app.purl.ui.SettingsPresentation.Page.PROTECTION;
import static crypto.crab.app.purl.ui.SettingsSectionsHostTest.*;

/**
 * The restoration state model of P-065 (ticket section "Restoration state model"), checked as a whole instead of one reviewer
 * sequence at a time. Restored presentation state is data: it is applied once its surface has a real viewport, anything the user
 * does afterwards replaces it, and a save at any moment restores the same page, positions and surface without writing anything.
 * Host checks only: they pin that rule at the moments the host can hold still, which are shorter than a device frame; they
 * are not reported device scenarios and make no touch, IME or TalkBack claim.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SettingsRestorationModelHostTest {
    /** An exact unsaved draft: the query makes the mailbox invalid, and the port keeps its pasted letters. */
    private static final String MAILBOX="wss://draft.example.invalid/exact?x=1&x=2",HOST="file.example.invalid",PORT="40x01";

    // ---- fixtures and helpers ------------------------------------------------------------------------------------------

    private static Object member(Object owner,String name)throws ReflectiveOperationException{
        final Field field=owner.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(owner);
    }
    private static Object member(Class<?> type,String name)throws ReflectiveOperationException{
        final Field field=type.getDeclaredField(name);field.setAccessible(true);return field.get(null);
    }
    private static boolean loading(SharingServersActivity screen)throws ReflectiveOperationException{return (Boolean)member(screen,"loading");}
    private static boolean customMode(SharingServersActivity screen){return ((CompoundButton)screen.findViewById(R.id.sharing_custom)).isChecked();}
    private static File record(Application application)throws ReflectiveOperationException{
        return new File(application.getFilesDir(),(String)member(SharedPreferencesUtils.class,"APP_SHARING_SERVERS"));
    }
    private static void collect(View view,List<View> out){
        out.add(view);if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)collect(group.getChildAt(i),out);
    }
    private static List<View> views(View root){final List<View> out=new ArrayList<>();collect(root,out);return out;}
    private static void idle(){ShadowLooper.idleMainLooper();}
    /**
     * Runs the main loop one task at a time until the condition holds. The host lays each window out as soon as its loop runs past
     * the task that opened it, so a check that needs the moment between the two may not idle the loop.
     */
    private static void runUntil(java.util.function.BooleanSupplier condition,String what)throws Exception{
        for(int tasks=0;!condition.getAsBoolean()&&tasks<2000;tasks++){
            if(ShadowLooper.shadowMainLooper().isIdle())Thread.sleep(1);else ShadowLooper.runMainLooperOneTask();
        }
        assertTrue(what,condition.getAsBoolean());
    }

    /** A short window at 200% text where the pages overflow. */
    private static void shortWindow(){RuntimeEnvironment.setQualifiers("cs-w411dp-h520dp-port-notnight-xhdpi");RuntimeEnvironment.setFontScale(2);}
    /** A short landscape window at 200% text where the sheets themselves overflow. */
    private static void shortLandscapeWindow(){RuntimeEnvironment.setQualifiers("cs-w640dp-h320dp-land-notnight-xhdpi");RuntimeEnvironment.setFontScale(2);}
    /** Lays the screen out in its qualifiers' window (density 2) and runs what the main loop has queued. */
    private static void layOut(AppearanceActivity screen){
        var configuration=screen.getResources().getConfiguration();int width=configuration.screenWidthDp*2,height=configuration.screenHeightDp*2;View v=root(screen);
        for(int i=0;i<3;i++){
            v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
            v.layout(0,0,width,height);ShadowLooper.idleMainLooper(5,TimeUnit.MILLISECONDS);
        }
        settlePaint(v);
    }
    /**
     * Scrolls a scroller that really overflows to a position inside its range, and returns that reading position. Deliberately
     * not its end: content that arrives after the first layout (a summary row, a validation row) makes the range differ between
     * one instance and the next, and a position at the very end would be clamped by that difference.
     */
    private static int readInside(ScrollView scroller,String what){
        assertTrue(what+" overflows and really scrolls (range "+range(scroller)+")",range(scroller)>0);
        int at=range(scroller)/2;scroller.scrollTo(0,at);assertEquals(what+" is scrolled to the position its user left",at,scroller.getScrollY());return at;
    }
    private static void assertPosition(SettingsPresentation presentation,SettingsPresentation.Page page,int at){
        assertEquals(page+" keeps its reading position",at,presentation.screens.get(page).getScrollY());
    }
    /** The dialog's content scroller, once the dialog has a viewport. */
    private static ScrollView dialogScroller(Dialog dialog){
        dialogLayout(dialog);ScrollView scroller=scroll(dialog.getWindow().getDecorView());
        assertNotNull("The dialog has its content scroller",scroller);return scroller;
    }
    private static ScrollView dialogScrollerWithoutLayout(Dialog dialog){return scroll(dialog.getWindow().getDecorView());}
    private static View help(SettingsActivity screen,int toggle){
        View help=root(screen).findViewWithTag("settings.help."+toggle);assertNotNull("The setting's Info button",help);return help;
    }
    /** A visible view carrying the given text, or null. */
    private static TextView shownText(View root,String text){
        for(View view:views(root))if(view instanceof TextView label&&label.isShown()&&text.contentEquals(label.getText()))return label;
        return null;
    }
    /** The screen's visible Info button: the way a user opens its contextual Info. */
    private static View infoButton(SharingServersActivity screen){
        final String label=screen.getString(R.string.settings_section_info);
        for(View view:views(root(screen)))
            if(view instanceof android.widget.ImageButton button&&button.isShown()&&label.contentEquals(String.valueOf(button.getContentDescription())))return button;
        return null;
    }
    /** Opens a page from the landing through its own row, scrolls it, and returns to the landing. */
    private static int readPageFromTheLanding(SettingsActivity screen,int row,SettingsPresentation.Page page,String what)throws Exception{
        assertTrue(screen.findViewById(row).performClick());var presentation=settings(screen);assertEquals(page,presentation.page);layOut(screen);
        int at=readInside(presentation.screens.get(page),what);
        assertTrue(screen.findViewById(R.id.back_arrow).performClick());assertEquals(HOME,presentation.page);
        return at;
    }
    /** An unsaved Custom draft with the visible selector open, exactly as a user leaves it before the screen is recreated. */
    private static void openSelectorOverCustomDraft(SharingServersActivity screen,SharingServersPresentation presentation){
        screen.findViewById(R.id.sharing_selector).performClick();assertEquals("servers",presentation.ui.modal);
        RadioGroup rows=findRadios(presentation.ui.dialog.getWindow().getDecorView());assertNotNull(rows);
        rows.getChildAt(1).performClick();idle();
        assertNull("The row dismisses the selector",presentation.ui.dialog);assertTrue(customMode(screen));
        ((EditText)screen.findViewById(R.id.sharing_mailbox)).setText(MAILBOX);
        ((EditText)screen.findViewById(R.id.sharing_host)).setText(HOST);
        ((EditText)screen.findViewById(R.id.sharing_port)).setText(PORT);
        screen.findViewById(R.id.sharing_selector).performClick();assertEquals("servers",presentation.ui.modal);
    }
    /** The stored Official pair, written once, with the bytes a check expects to stay identical. */
    private record StoredPair(SharingServerConfig pair,byte[] bytes){
        static StoredPair official(Application application)throws Exception{
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(application,SharingServerConfig.official()));
            return new StoredPair(SharedPreferencesUtils.getSharingServerConfig(application),Files.readAllBytes(record(application).toPath()));
        }
        void unchanged(Application application,String where)throws Exception{
            assertArrayEquals(where+": the stored record is byte-identical",bytes,Files.readAllBytes(record(application).toPath()));
            final var now=SharedPreferencesUtils.getSharingServerConfig(application);
            assertEquals(pair.mode(),now.mode());assertEquals(pair.mailboxUrl(),now.mailboxUrl());assertEquals(pair.fileRelay().authority(),now.fileRelay().authority());
            assertFalse(where+": nothing was admitted",SharingServerSaveGate.isBusy());
            assertFalse(where+": no pending record",new File(record(application).getPath()+".pending").exists());
        }
    }
    private static void assertDraft(SharingServersActivity screen,String where){
        assertTrue(where+": the draft keeps its mode",customMode(screen));
        assertEquals(where+": exact mailbox draft",MAILBOX,((EditText)screen.findViewById(R.id.sharing_mailbox)).getText().toString());
        assertEquals(where+": exact host draft",HOST,((EditText)screen.findViewById(R.id.sharing_host)).getText().toString());
        assertEquals(where+": exact port draft",PORT,((EditText)screen.findViewById(R.id.sharing_port)).getText().toString());
    }

    // ---- Settings: pages (S) -------------------------------------------------------------------------------------------

    /** S1. Every page keeps its own position across a recreation, and a later user scroll replaces the restored one. */
    @Test public void everyPageKeepsItsOwnReadingPositionAndALaterScrollReplacesIt()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortWindow();
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);layOut(screen);
                int browsing=readPageFromTheLanding(screen,R.id.settings_browsing_open,BROWSING,"Browsing");
                int protection=readPageFromTheLanding(screen,R.id.settings_protection_open,PROTECTION,"Screen protection");
                int appearance=readPageFromTheLanding(screen,R.id.settings_appearance_open,APPEARANCE,"Appearance");
                layOut(screen);int landing=readInside(presentation.screens.get(HOME),"the landing");
                assertTrue(screen.findViewById(R.id.settings_appearance_open).performClick());
                controller.recreate();screen=controller.get();presentation=settings(screen);layOut(screen);
                assertEquals(APPEARANCE,presentation.page);assertPosition(presentation,APPEARANCE,appearance);
                assertTrue(screen.findViewById(R.id.back_arrow).performClick());layOut(screen);
                assertEquals(HOME,presentation.page);assertPosition(presentation,HOME,landing);
                assertTrue(screen.findViewById(R.id.settings_browsing_open).performClick());layOut(screen);
                assertEquals(BROWSING,presentation.page);assertPosition(presentation,BROWSING,browsing);
                assertTrue(screen.findViewById(R.id.back_arrow).performClick());layOut(screen);
                assertTrue(screen.findViewById(R.id.settings_protection_open).performClick());layOut(screen);
                assertEquals(PROTECTION,presentation.page);assertPosition(presentation,PROTECTION,protection);
                // What the user does afterwards replaces the restored position.
                assertTrue(screen.findViewById(R.id.back_arrow).performClick());layOut(screen);
                ScrollView home=presentation.screens.get(HOME);home.scrollTo(0,landing/2);int moved=home.getScrollY();
                assertTrue("The landing is scrolled to a new position: "+moved,moved>0&&moved<landing);
                controller.recreate();screen=controller.get();presentation=settings(screen);layOut(screen);
                assertEquals(HOME,presentation.page);assertPosition(presentation,HOME,moved);
            }finally{controller.pause().stop().destroy();}
        }
    }

    /** S2. Pages the user is not reading keep their positions through three recreations, and return when next opened. */
    @Test public void hiddenPagesKeepTheirPositionsThroughThreeRecreationsAndReturnWhenNextOpened()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortWindow();
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);layOut(screen);
                int browsing=readPageFromTheLanding(screen,R.id.settings_browsing_open,BROWSING,"Browsing");
                int protection=readPageFromTheLanding(screen,R.id.settings_protection_open,PROTECTION,"Screen protection");
                int appearance=readPageFromTheLanding(screen,R.id.settings_appearance_open,APPEARANCE,"Appearance");
                layOut(screen);int landing=readInside(presentation.screens.get(HOME),"the landing");
                assertTrue(screen.findViewById(R.id.settings_appearance_open).performClick());
                for(int recreation=0;recreation<3;recreation++){controller.recreate();screen=controller.get();layOut(screen);}
                presentation=settings(screen);
                assertEquals(APPEARANCE,presentation.page);assertPosition(presentation,APPEARANCE,appearance);
                assertTrue(screen.findViewById(R.id.back_arrow).performClick());layOut(screen);
                assertEquals(HOME,presentation.page);assertPosition(presentation,HOME,landing);
                assertTrue(screen.findViewById(R.id.settings_browsing_open).performClick());layOut(screen);assertPosition(presentation,BROWSING,browsing);
                assertTrue(screen.findViewById(R.id.back_arrow).performClick());layOut(screen);
                assertTrue(screen.findViewById(R.id.settings_protection_open).performClick());layOut(screen);assertPosition(presentation,PROTECTION,protection);
            }finally{controller.pause().stop().destroy();}
        }
    }

    /** S3. A save before the restored page has been laid out keeps that page's position (G3). */
    @Test public void aSaveBeforeTheRestoredPageIsLaidOutKeepsThatPagesPosition()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortWindow();
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);layOut(screen);
                int landing=readInside(presentation.screens.get(HOME),"the landing");
                assertTrue(screen.findViewById(R.id.settings_protection_open).performClick());layOut(screen);
                int onPage=readInside(presentation.screens.get(PROTECTION),"Screen protection");
                // The next instance receives only onCreate: nothing of it is laid out or attached, and it is saved again right there.
                Bundle first=new Bundle();controller.saveInstanceState(first);
                assertEquals(onPage,first.getInt("settings.scroll.PROTECTION"));assertEquals(landing,first.getInt("settings.scroll.HOME"));
                var recreated=Robolectric.buildActivity(SettingsActivity.class).create(first);
                try{
                    Bundle second=new Bundle();recreated.saveInstanceState(second);
                    assertEquals("A page that is shown but not laid out yet saves its restored position",onPage,second.getInt("settings.scroll.PROTECTION"));
                    assertEquals("A hidden page saves its restored position",landing,second.getInt("settings.scroll.HOME"));
                    // The same state, once that instance runs: the page and the landing are where the user left them.
                    recreated.start().resume().visible();var next=recreated.get();layOut(next);var nextPresentation=settings(next);
                    assertEquals(PROTECTION,nextPresentation.page);assertPosition(nextPresentation,PROTECTION,onPage);
                    assertTrue(next.findViewById(R.id.back_arrow).performClick());layOut(next);assertPosition(nextPresentation,HOME,landing);
                }finally{recreated.pause().stop().destroy();}
                // And through two whole recreations with no layout in between.
                controller.recreate();controller.recreate();screen=controller.get();layOut(screen);presentation=settings(screen);
                assertEquals(PROTECTION,presentation.page);assertPosition(presentation,PROTECTION,onPage);
                assertTrue(screen.findViewById(R.id.back_arrow).performClick());layOut(screen);assertPosition(presentation,HOME,landing);
            }finally{controller.pause().stop().destroy();}
        }
    }

    /** S4. Back before the first layout, then a save before that layout, keeps the landing's position (G3). */
    @Test public void backBeforeTheFirstLayoutKeepsTheLandingsPositionThroughTheNextSave()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortWindow();
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);layOut(screen);
                int landing=readInside(presentation.screens.get(HOME),"the landing");
                assertTrue(screen.findViewById(R.id.settings_protection_open).performClick());layOut(screen);
                readInside(presentation.screens.get(PROTECTION),"Screen protection");
                // Restored onto Screen protection; this instance has not laid anything out when the user goes Back.
                controller.recreate();screen=controller.get();
                assertTrue(screen.findViewById(R.id.back_arrow).performClick());assertEquals(HOME,settings(screen).page);
                // Saved again before the landing was ever laid out in that instance.
                controller.recreate();screen=controller.get();layOut(screen);presentation=settings(screen);
                assertEquals(HOME,presentation.page);assertPosition(presentation,HOME,landing);
            }finally{controller.pause().stop().destroy();}
        }
    }

    // ---- Settings: modals (M) ------------------------------------------------------------------------------------------

    /** M1. Each of the five surfaces the user had open returns after a recreation, and opening or restoring it writes nothing. */
    @Test public void everyModalTheUserHadOpenReturnsWithoutWritingAnything()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);layOut(screen);
                var appearance=SharedPreferencesUtils.getAppearance(screen);String language=SharedPreferencesUtils.getAppLanguage(screen);
                boolean tor=SharedPreferencesUtils.isAppUseTor(screen),js=SharedPreferencesUtils.isAppUseJavascript(screen),safe=SharedPreferencesUtils.isAppUseSafeBrowsing(screen);
                boolean protection=SharedPreferencesUtils.isAppProtectScreenContent(screen);
                for(String key:new String[]{"tor","js","safe","language","menu"}){
                    if(key.equals("language"))assertTrue(screen.findViewById(R.id.settings_language_open).performClick());
                    else if(key.equals("menu"))assertTrue(screen.findViewById(R.id.settings_sections_menu).performClick());
                    else{
                        if(presentation.page!=BROWSING){assertTrue(screen.findViewById(R.id.settings_browsing_open).performClick());layOut(screen);}
                        int toggle=key.equals("tor")?R.id.tor_switch:key.equals("js")?R.id.js_switch:R.id.safe_browsing_switch;
                        help(screen,toggle).performClick();
                    }
                    assertEquals(key,presentation.ui.modal);assertTrue(presentation.ui.dialog.isShowing());
                    controller.recreate();screen=controller.get();presentation=settings(screen);layOut(screen);
                    assertEquals("The "+key+" surface the user had open returns",key,presentation.ui.modal);assertNotNull(presentation.ui.dialog);
                    dialogScroller(presentation.ui.dialog);assertTrue(presentation.ui.dialog.isShowing());
                    TextView close=shownText(presentation.ui.dialog.getWindow().getDecorView(),screen.getString(R.string.close));
                    assertNotNull("The surface has its own Close",close);close.performClick();idle();
                    assertNull("Close dismisses the "+key+" surface",presentation.ui.modal);assertNull(presentation.ui.dialog);
                    if(presentation.page!=HOME){assertTrue(screen.findViewById(R.id.back_arrow).performClick());layOut(screen);}
                }
                assertEquals(appearance,SharedPreferencesUtils.getAppearance(screen));assertEquals(language,SharedPreferencesUtils.getAppLanguage(screen));
                assertEquals(tor,SharedPreferencesUtils.isAppUseTor(screen));assertEquals(js,SharedPreferencesUtils.isAppUseJavascript(screen));
                assertEquals(safe,SharedPreferencesUtils.isAppUseSafeBrowsing(screen));assertEquals(protection,SharedPreferencesUtils.isAppProtectScreenContent(screen));
            }finally{controller.pause().stop().destroy();}
        }
    }

    /** M2, M5. A surface that scrolls keeps its position across two recreations, and so does the page it covers. */
    @Test public void aScrollingModalKeepsItsReadingPositionAndThePageUnderItAcrossTwoRecreations()throws Exception{
        for(var skin:Appearance.Skin.values()){
            // Browsing Info, and the Browsing page scrolled under it.
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortWindow();
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);layOut(screen);
                assertTrue(screen.findViewById(R.id.settings_browsing_open).performClick());layOut(screen);
                int onPage=readInside(presentation.screens.get(BROWSING),"Browsing");
                help(screen,R.id.tor_switch).performClick();assertEquals("tor",presentation.ui.modal);
                int at=readInside(dialogScroller(presentation.ui.dialog),"Browsing Info");
                for(int recreation=0;recreation<2;recreation++){
                    controller.recreate();screen=controller.get();presentation=settings(screen);layOut(screen);
                    assertEquals("tor",presentation.ui.modal);
                    assertEquals("Info keeps its reading position",at,dialogScroller(presentation.ui.dialog).getScrollY());
                    assertPosition(presentation,BROWSING,onPage);
                }
                // A surface the user closed does not return; the page stays where it was.
                shownText(presentation.ui.dialog.getWindow().getDecorView(),screen.getString(R.string.close)).performClick();idle();assertNull(presentation.ui.modal);
                controller.recreate();screen=controller.get();presentation=settings(screen);layOut(screen);idle();
                assertNull("A dismissed surface does not return",presentation.ui.dialog);assertNull(presentation.ui.modal);
                assertEquals(BROWSING,presentation.page);assertPosition(presentation,BROWSING,onPage);
            }finally{controller.pause().stop().destroy();}
            // The Language sheet in a window where the sheet itself scrolls.
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortLandscapeWindow();
            controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);
                assertTrue(screen.findViewById(R.id.settings_language_open).performClick());assertEquals("language",presentation.ui.modal);
                int at=readInside(dialogScroller(presentation.ui.dialog),"the Language sheet");
                for(int recreation=0;recreation<2;recreation++){
                    controller.recreate();screen=controller.get();presentation=settings(screen);layOut(screen);
                    assertEquals("language",presentation.ui.modal);
                    assertEquals("The Language sheet keeps its reading position",at,dialogScroller(presentation.ui.dialog).getScrollY());
                }
                assertEquals(1,((RadioGroup)presentation.languages).getCheckedRadioButtonId()==View.NO_ID?0:1);
                assertEquals("cs",SharedPreferencesUtils.getAppLanguage(screen));
            }finally{controller.pause().stop().destroy();}
        }
    }

    @Test public void savesAfterClosingInfoBeforeDismissListenerKeepThePageWithoutInfo() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            configure("cs", skin, Appearance.Mode.LIGHT, 2);
            shortWindow();
            final var saved = new Bundle();
            final int pagePosition;
            final var original = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                final var screen = original.get();
                final var presentation = settings(screen);
                layOut(screen);
                assertTrue(screen.findViewById(R.id.settings_browsing_open).performClick());
                layOut(screen);
                pagePosition = readInside(presentation.screens.get(BROWSING), "Browsing");
                assertTrue(help(screen, R.id.tor_switch).performClick());
                final Dialog info = presentation.ui.dialog;
                readInside(dialogScroller(info), "Tor Info");
                assertTrue(info.isShowing());
                final TextView close = shownText(info.getWindow().getDecorView(), screen.getString(R.string.close));
                assertNotNull(close);
                assertTrue(close.performClick());
                assertFalse(info.isShowing());
                assertSame("The dialog listener is still queued", info, presentation.ui.dialog);
                original.saveInstanceState(saved);
            } finally {
                original.pause().stop().destroy();
            }
            final var replacement = Robolectric.buildActivity(SettingsActivity.class).setup(saved);
            try {
                final var screen = replacement.get();
                final var restored = settings(screen);
                layOut(screen);
                assertNull("Closed Tor Info must not reopen", restored.ui.dialog);
                assertNull(saved.getString("settings.modal"));
                assertFalse(saved.containsKey("settings.modal.scroll"));
                assertEquals(BROWSING, restored.page);
                assertPosition(restored, BROWSING, pagePosition);
            } finally {
                replacement.pause().stop().destroy();
            }
        }
    }

    /** M3. A save before a restored modal is opened keeps its identity and position (G1). */
    @Test public void aSaveBeforeARestoredModalIsOpenedKeepsItsIdentityAndPosition()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortWindow();
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);layOut(screen);
                assertTrue(screen.findViewById(R.id.settings_browsing_open).performClick());layOut(screen);
                help(screen,R.id.tor_switch).performClick();
                int at=readInside(dialogScroller(presentation.ui.dialog),"Browsing Info");
                // The next instance receives only onCreate, so its restored modal is not opened yet; it is saved right there.
                Bundle first=new Bundle();controller.saveInstanceState(first);
                assertEquals("tor",first.getString("settings.modal"));assertEquals(at,first.getInt("settings.modal.scroll"));
                var recreated=Robolectric.buildActivity(SettingsActivity.class).create(first);
                try{
                    Bundle second=new Bundle();recreated.saveInstanceState(second);
                    assertEquals("A modal that is restored but not opened yet is saved with its identity","tor",second.getString("settings.modal"));
                    assertEquals("...and with its reading position",at,second.getInt("settings.modal.scroll"));
                    // Once that instance runs, the modal opens at that position.
                    recreated.start().resume().visible();var next=recreated.get();layOut(next);var nextPresentation=settings(next);
                    assertEquals("tor",nextPresentation.ui.modal);
                    assertEquals(at,dialogScroller(nextPresentation.ui.dialog).getScrollY());
                }finally{recreated.pause().stop().destroy();}
            }finally{controller.pause().stop().destroy();}
        }
    }

    /** M4. A save between a restored modal opening and its window's first layout keeps the modal's position (G2). */
    @Test public void aSaveBetweenARestoredModalOpeningAndItsFirstLayoutKeepsItsReadingPosition()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortWindow();
            final Bundle first;
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);layOut(screen);
                assertTrue(screen.findViewById(R.id.settings_browsing_open).performClick());layOut(screen);
                help(screen,R.id.tor_switch).performClick();
                readInside(dialogScroller(presentation.ui.dialog),"Browsing Info");
                first=new Bundle();controller.saveInstanceState(first);
                assertEquals("tor",first.getString("settings.modal"));assertTrue(first.getInt("settings.modal.scroll")>0);
            }finally{controller.pause().stop().destroy();}
            // The host runs a restored instance's whole first frame inside its own lifecycle call, which cannot hold the moment
            // between a modal opening and its window's first layout. So the saved state is restored here the way onCreate
            // restores it, on an attached root, and the loop is stopped right after the posted restoration has run.
            var holder=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var next=holder.get();var restored=settings(next);layOut(next);
                restored.restore(first);
                runUntil(()->"tor".equals(restored.ui.modal),"The posted restoration opens the modal");
                assertEquals("The restored modal is open and its window is not laid out yet",0,dialogScrollerWithoutLayout(restored.ui.dialog).getHeight());
                Bundle second=new Bundle();holder.saveInstanceState(second);
                assertEquals("tor",second.getString("settings.modal"));
                assertEquals("A modal that has opened but is not laid out yet saves its restored reading position",first.getInt("settings.modal.scroll"),second.getInt("settings.modal.scroll"));
                assertEquals("Once its window is laid out, the modal is at that position",first.getInt("settings.modal.scroll"),dialogScroller(restored.ui.dialog).getScrollY());
            }finally{holder.pause().stop().destroy();}
        }
    }

    // ---- Sharing servers: the selector and Info (P) -------------------------------------------------------------------

    /** P1. A selector waiting for the store read survives three recreations, and returns with its position when the read settles. */
    @Test public void aWaitingSelectorSurvivesThreeRecreationsAndReturnsWithItsPosition()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortLandscapeWindow();
            Application application=ApplicationProvider.getApplicationContext();var stored=StoredPair.official(application);
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var screen=controller.get();await(screen,"loading");layOut(screen);var presentation=servers(screen);
                openSelectorOverCustomDraft(screen,presentation);
                int at=readInside(dialogScroller(presentation.ui.dialog),"the selector sheet");
                try(var held=new SettingsRereviewCorrectionsHostTest.HeldRead()){
                    for(int recreation=0;recreation<3;recreation++){
                        controller.recreate();screen=controller.get();layOut(screen);assertTrue("Still inside its store read",loading(screen));
                    }
                    assertNull("Nothing is opened while the read is held",servers(screen).ui.dialog);
                }
                await(screen,"loading");layOut(screen);idle();presentation=servers(screen);
                assertEquals("The selector that was open returns","servers",presentation.ui.modal);
                assertEquals("The selector keeps its reading position",at,dialogScroller(presentation.ui.dialog).getScrollY());
                RadioGroup rows=findRadios(presentation.ui.dialog.getWindow().getDecorView());
                assertTrue("The returned sheet holds the draft's row",((CompoundButton)rows.getChildAt(1)).isChecked());assertFalse(((CompoundButton)rows.getChildAt(0)).isChecked());
                assertDraft(screen,"after three recreations");stored.unchanged(application,"after three recreations");
            }finally{controller.pause().stop().destroy();}
        }
    }

    /** P2. Info opened and then closed during the wait leaves nothing to open when the read settles, or to restore next time. */
    @Test public void infoOpenedAndClosedDuringTheWaitLeavesNothingToOpenWhenTheReadSettles()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);
            Application application=ApplicationProvider.getApplicationContext();var stored=StoredPair.official(application);
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var screen=controller.get();await(screen,"loading");layOut(screen);var presentation=servers(screen);
                openSelectorOverCustomDraft(screen,presentation);
                try(var held=new SettingsRereviewCorrectionsHostTest.HeldRead()){
                    controller.recreate();screen=controller.get();layOut(screen);assertTrue(loading(screen));
                    View info=infoButton(screen);assertNotNull("The Info button is available while the read is held",info);assertTrue(info.performClick());
                    presentation=servers(screen);assertEquals("server-info",presentation.ui.modal);
                    TextView close=shownText(presentation.ui.dialog.getWindow().getDecorView(),screen.getString(R.string.close));
                    assertNotNull(close);close.performClick();idle();
                    assertNull("The user closed Info",presentation.ui.modal);
                }
                await(screen,"loading");layOut(screen);idle();presentation=servers(screen);
                assertNull("No selector opens once the read settles after the user opened another surface",presentation.ui.dialog);
                assertNull(presentation.ui.modal);
                assertDraft(screen,"after the wait");stored.unchanged(application,"after the wait");
                // And the next recreation restores no surface.
                controller.recreate();screen=controller.get();await(screen,"loading");layOut(screen);idle();presentation=servers(screen);
                assertNull("Nothing is restored that the user had replaced or closed",presentation.ui.dialog);assertNull(presentation.ui.modal);
                assertDraft(screen,"after the next recreation");stored.unchanged(application,"after the next recreation");
            }finally{controller.pause().stop().destroy();}
        }
    }

    /** P3. An open, scrolled selector returns with its position across two ordinary recreations. */
    @Test public void anOpenScrolledSelectorReturnsWithItsPositionAcrossTwoRecreations()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortLandscapeWindow();
            Application application=ApplicationProvider.getApplicationContext();var stored=StoredPair.official(application);
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var screen=controller.get();await(screen,"loading");layOut(screen);var presentation=servers(screen);
                openSelectorOverCustomDraft(screen,presentation);
                int at=readInside(dialogScroller(presentation.ui.dialog),"the selector sheet");
                for(int recreation=0;recreation<2;recreation++){
                    controller.recreate();screen=controller.get();await(screen,"loading");layOut(screen);idle();presentation=servers(screen);
                    assertEquals("servers",presentation.ui.modal);
                    assertEquals("The selector keeps its reading position",at,dialogScroller(presentation.ui.dialog).getScrollY());
                    assertDraft(screen,"after recreation "+(recreation+1));stored.unchanged(application,"after recreation "+(recreation+1));
                }
            }finally{controller.pause().stop().destroy();}
        }
    }

    /** P4. A save between the read settling, which opens the returned sheet, and that sheet's first layout keeps its position (G2, G5). */
    @Test public void aSaveBetweenTheReadSettlingAndTheReturnedSheetsFirstLayoutKeepsItsReadingPosition()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortLandscapeWindow();
            Application application=ApplicationProvider.getApplicationContext();var stored=StoredPair.official(application);
            final Bundle first;
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var screen=controller.get();await(screen,"loading");layOut(screen);var presentation=servers(screen);
                openSelectorOverCustomDraft(screen,presentation);
                readInside(dialogScroller(presentation.ui.dialog),"the selector sheet");
                readInside(screen.findViewById(R.id.sharing_scroll),"the servers page");
                first=new Bundle();controller.saveInstanceState(first);
                assertEquals("servers",first.getString("sharing.ui.modal"));assertTrue(first.getInt("sharing.ui.modal.scroll")>0);assertTrue(first.getInt("sharing.ui.scroll")>0);
            }finally{controller.pause().stop().destroy();}
            // The next instance receives only onCreate and reads the store for real. The loop is run one task at a time and
            // stopped right after the task in which that read settles and opens the sheet, before the sheet's window is laid out.
            var recreated=Robolectric.buildActivity(SharingServersActivity.class).create(first);
            try{
                var next=recreated.get();var restored=servers(next);
                runUntil(()->"servers".equals(restored.ui.modal),"The selector returns when the read settles");
                assertFalse("The read has settled",loading(next));
                assertEquals("The returned sheet is open and its window is not laid out yet",0,dialogScrollerWithoutLayout(restored.ui.dialog).getHeight());
                Bundle second=new Bundle();recreated.saveInstanceState(second);
                assertEquals("servers",second.getString("sharing.ui.modal"));
                assertEquals("A selector that has returned but is not laid out yet saves its restored reading position",first.getInt("sharing.ui.modal.scroll"),second.getInt("sharing.ui.modal.scroll"));
                assertEquals("The page position, applied by a later task, is saved as it was restored",first.getInt("sharing.ui.scroll"),second.getInt("sharing.ui.scroll"));
                assertDraft(next,"after the save");stored.unchanged(application,"after the save");
                recreated.start().resume().visible();
                assertEquals("Once its window is laid out, the sheet is at that position",first.getInt("sharing.ui.modal.scroll"),dialogScroller(restored.ui.dialog).getScrollY());
                layOut(next);assertEquals(first.getInt("sharing.ui.scroll"),((ScrollView)next.findViewById(R.id.sharing_scroll)).getScrollY());
            }finally{recreated.pause().stop().destroy();}
        }
    }

    /** P5. A save before a restored Info is opened keeps its identity, its position and the page position (G4, G5). */
    @Test public void aSaveBeforeARestoredInfoIsOpenedKeepsItsIdentityItsPositionAndThePagePosition()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);shortWindow();
            Application application=ApplicationProvider.getApplicationContext();var stored=StoredPair.official(application);
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var screen=controller.get();await(screen,"loading");layOut(screen);var presentation=servers(screen);
                openSelectorOverCustomDraft(screen,presentation);presentation.ui.dismiss();idle();
                int pageAt=readInside(screen.findViewById(R.id.sharing_scroll),"the servers page");
                View info=infoButton(screen);assertNotNull(info);assertTrue(info.performClick());
                assertEquals("server-info",presentation.ui.modal);
                int at=readInside(dialogScroller(presentation.ui.dialog),"provider Info");
                // The next instance receives only onCreate, so its restored surface is not opened yet; it is saved right there.
                Bundle first=new Bundle();controller.saveInstanceState(first);
                assertEquals("server-info",first.getString("sharing.ui.modal"));assertEquals(at,first.getInt("sharing.ui.modal.scroll"));
                assertEquals(pageAt,first.getInt("sharing.ui.scroll"));
                var recreated=Robolectric.buildActivity(SharingServersActivity.class).create(first);
                try{
                    Bundle second=new Bundle();recreated.saveInstanceState(second);
                    assertEquals("Info that is restored but not opened yet is saved with its identity","server-info",second.getString("sharing.ui.modal"));
                    assertEquals("...with its reading position",at,second.getInt("sharing.ui.modal.scroll"));
                    assertEquals("...and the page with its own",pageAt,second.getInt("sharing.ui.scroll"));
                    // Once that instance runs, both are where the user left them.
                    recreated.start().resume().visible();var next=recreated.get();await(next,"loading");layOut(next);idle();var nextPresentation=servers(next);
                    assertEquals("server-info",nextPresentation.ui.modal);
                    assertEquals(at,dialogScroller(nextPresentation.ui.dialog).getScrollY());
                    assertEquals(pageAt,((ScrollView)next.findViewById(R.id.sharing_scroll)).getScrollY());
                    assertDraft(next,"once the restored instance runs");stored.unchanged(application,"once the restored instance runs");
                }finally{recreated.pause().stop().destroy();}
            }finally{controller.pause().stop().destroy();}
        }
    }

    /** P6. A choice the user makes in the returned sheet survives the next recreation as the changed draft, with no sheet. */
    @Test public void aChoiceMadeInTheReturnedSheetSurvivesTheNextRecreationAsTheDraftWithoutASheet()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);
            Application application=ApplicationProvider.getApplicationContext();var stored=StoredPair.official(application);
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var screen=controller.get();await(screen,"loading");layOut(screen);var presentation=servers(screen);
                openSelectorOverCustomDraft(screen,presentation);
                try(var held=new SettingsRereviewCorrectionsHostTest.HeldRead()){
                    controller.recreate();screen=controller.get();layOut(screen);assertTrue(loading(screen));
                }
                await(screen,"loading");layOut(screen);idle();presentation=servers(screen);assertEquals("servers",presentation.ui.modal);
                dialogScroller(presentation.ui.dialog);
                RadioGroup rows=findRadios(presentation.ui.dialog.getWindow().getDecorView());
                rows.getChildAt(0).performClick();idle();
                assertNull("The row dismisses the sheet",presentation.ui.dialog);assertFalse(customMode(screen));
                controller.recreate();screen=controller.get();await(screen,"loading");layOut(screen);idle();presentation=servers(screen);
                assertNull("No sheet returns: the user's choice replaced it",presentation.ui.dialog);assertNull(presentation.ui.modal);
                assertTrue(((CompoundButton)screen.findViewById(R.id.sharing_official)).isChecked());assertFalse(customMode(screen));
                final TextView addresses=screen.findViewById(R.id.sharing_official_addresses);
                assertTrue(addresses.isShown() && addresses.getWidth()>0 && addresses.getHeight()>0);
                assertEquals(presentation.pair(stored.pair()).toString(),addresses.getText().toString());
                assertFalse(screen.findViewById(R.id.sharing_mailbox).isShown());
                stored.unchanged(application,"after the choice");
                assertTrue(screen.findViewById(R.id.sharing_selector).performClick());
                assertEquals("servers",presentation.ui.modal);
                rows=findRadios(presentation.ui.dialog.getWindow().getDecorView());
                rows.getChildAt(1).performClick();idle();layOut(screen);
                assertNull(presentation.ui.dialog);assertNull(presentation.ui.modal);
                assertFalse(((CompoundButton)screen.findViewById(R.id.sharing_official)).isChecked());
                assertFalse(addresses.isShown());
                assertTrue(screen.findViewById(R.id.sharing_mailbox).isShown());
                assertDraft(screen,"after switching back to Custom");
                stored.unchanged(application,"after returning to Custom");
            }finally{controller.pause().stop().destroy();}
        }
    }

    @Test public void savesAfterChoosingCustomBeforeDismissListenerKeepTheDraftWithoutTheSelector() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            configure("cs", skin, Appearance.Mode.LIGHT, 2);
            final Application application = ApplicationProvider.getApplicationContext();
            final StoredPair stored = StoredPair.official(application);
            final var saved = new Bundle();
            final var original = Robolectric.buildActivity(SharingServersActivity.class).setup();
            try {
                final var screen = original.get();
                await(screen, "loading");
                layOut(screen);
                final var presentation = servers(screen);
                assertFalse(customMode(screen));
                assertTrue(screen.findViewById(R.id.sharing_selector).performClick());
                final Dialog selector = presentation.ui.dialog;
                dialogScroller(selector);
                assertTrue(selector.isShowing());
                final var rows = findRadios(selector.getWindow().getDecorView());
                assertNotNull(rows);
                rows.getChildAt(1).performClick();
                assertTrue(customMode(screen));
                assertFalse(selector.isShowing());
                assertSame("The selector listener is still queued", selector, presentation.ui.dialog);
                original.saveInstanceState(saved);
            } finally {
                original.pause().stop().destroy();
            }
            final var replacement = Robolectric.buildActivity(SharingServersActivity.class).setup(saved);
            try {
                final var screen = replacement.get();
                await(screen, "loading");
                layOut(screen);
                assertNull("The selector must not reopen after the Custom choice", servers(screen).ui.dialog);
                assertNull(saved.getString("sharing.ui.modal"));
                assertFalse(saved.containsKey("sharing.ui.modal.scroll"));
                assertTrue(customMode(screen));
                assertEquals(stored.pair().mailboxUrl(), ((EditText) screen.findViewById(R.id.sharing_mailbox)).getText().toString());
                assertEquals(stored.pair().fileRelay().host(), ((EditText) screen.findViewById(R.id.sharing_host)).getText().toString());
                assertEquals(Integer.toString(stored.pair().fileRelay().port()), ((EditText) screen.findViewById(R.id.sharing_port)).getText().toString());
                stored.unchanged(application, "after restoring the Custom draft");
            } finally {
                replacement.pause().stop().destroy();
            }
        }
    }
}
