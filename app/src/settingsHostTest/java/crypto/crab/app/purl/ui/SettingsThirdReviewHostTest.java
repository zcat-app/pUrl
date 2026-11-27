package crypto.crab.app.purl.ui;

import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.ScrollView;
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
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.SettingsSectionsHostTest.*;

/**
 * Third-review findings on the native host: restored presentation state is data that is applied when its surface is ready and is
 * replaced by whatever the user does afterwards. The exact draft and stored pair are asserted. Host checks only: no device,
 * touch or TalkBack claim.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SettingsThirdReviewHostTest {
    private static final String MAILBOX="wss://draft.example.invalid/exact?x=1&x=2",HOST="file.example.invalid",PORT="40x01";

    private Application application;
    private SharingServerConfig storedPair;
    private byte[] stored;
    private ActivityController<SharingServersActivity> controller;
    private SharingServersActivity activity;
    private SettingsRereviewCorrectionsHostTest.HeldRead held;

    private static Object member(Object owner,String name)throws ReflectiveOperationException{
        final Field field=owner.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(owner);
    }
    private static Object member(Class<?> type,String name)throws ReflectiveOperationException{
        final Field field=type.getDeclaredField(name);field.setAccessible(true);return field.get(null);
    }
    private static boolean loading(SharingServersActivity screen)throws ReflectiveOperationException{return (Boolean)member(screen,"loading");}
    private static boolean customMode(SharingServersActivity screen){return ((CompoundButton)screen.findViewById(R.id.sharing_custom)).isChecked();}
    private static File record(Application app)throws ReflectiveOperationException{
        return new File(app.getFilesDir(),(String)member(SharedPreferencesUtils.class,"APP_SHARING_SERVERS"));
    }
    private static void all(View view,List<View> out){
        out.add(view);if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)all(group.getChildAt(i),out);
    }
    private static List<View> views(View root){final List<View> out=new ArrayList<>();all(root,out);return out;}
    /** The screen's visible Info button: the way a user opens its contextual Info. */
    private static View infoButton(SharingServersActivity screen){
        final String label=screen.getString(R.string.settings_section_info);
        for(View view:views(root(screen)))
            if(view instanceof android.widget.ImageButton button&&button.isShown()&&label.contentEquals(String.valueOf(button.getContentDescription())))return button;
        return null;
    }
    private static ScrollView infoScroller(SharingServersPresentation sections){
        dialogLayout(sections.ui.dialog);return scroll(sections.ui.dialog.getWindow().getDecorView());
    }
    private void setDraft(){
        ((EditText)activity.findViewById(R.id.sharing_mailbox)).setText(MAILBOX);
        ((EditText)activity.findViewById(R.id.sharing_host)).setText(HOST);
        ((EditText)activity.findViewById(R.id.sharing_port)).setText(PORT);
    }
    private void assertUnchangedDraftAndStore(String where)throws Exception{
        assertTrue(where+": the draft keeps its mode",customMode(activity));
        assertEquals(where+": exact mailbox draft",MAILBOX,((EditText)activity.findViewById(R.id.sharing_mailbox)).getText().toString());
        assertEquals(where+": exact host draft",HOST,((EditText)activity.findViewById(R.id.sharing_host)).getText().toString());
        assertEquals(where+": exact port draft",PORT,((EditText)activity.findViewById(R.id.sharing_port)).getText().toString());
        assertArrayEquals(where+": the stored record is byte-identical",stored,Files.readAllBytes(record(application).toPath()));
        final var now=SharedPreferencesUtils.getSharingServerConfig(application);
        assertEquals(storedPair.mode(),now.mode());assertEquals(storedPair.mailboxUrl(),now.mailboxUrl());
        assertEquals(storedPair.fileRelay().authority(),now.fileRelay().authority());
        assertFalse(where+": nothing was admitted",SharingServerSaveGate.isBusy());
        assertFalse(where+": no pending record",new File(record(application).getPath()+".pending").exists());
    }
    private void release()throws Exception{
        if(held!=null){try{held.close();}finally{held=null;}}
        if(controller!=null){try{controller.pause().stop().destroy();}finally{controller=null;}}
    }
    /**
     * Opens the screen with an unsaved Custom draft and its selector open, the way a user leaves it, then recreates it and holds the
     * store read from then on. The read is still held when this returns.
     */
    private void recreatedOverHeldRead(Appearance.Skin skin)throws Exception{
        configure("cs",skin,Appearance.Mode.LIGHT,2);application=ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(application,SharingServerConfig.official()));
        storedPair=SharedPreferencesUtils.getSharingServerConfig(application);stored=Files.readAllBytes(record(application).toPath());
        controller=Robolectric.buildActivity(SharingServersActivity.class).setup();activity=controller.get();await(activity,"loading");
        var sections=servers(activity);
        activity.findViewById(R.id.sharing_selector).performClick();
        RadioGroup rows=findRadios(sections.ui.dialog.getWindow().getDecorView());rows.getChildAt(1).performClick();ShadowLooper.idleMainLooper();
        assertNull(sections.ui.dialog);assertTrue(customMode(activity));setDraft();
        activity.findViewById(R.id.sharing_selector).performClick();assertEquals("servers",sections.ui.modal);
        held=new SettingsRereviewCorrectionsHostTest.HeldRead();
        controller.recreate();activity=controller.get();layout(root(activity));
        assertTrue("The recreated screen is still inside its store read",loading(activity));
    }
    /** The user opens Info through its visible button and reads to the end; returns the reading position. */
    private int openInfoAndReadToTheEnd()throws Exception{
        View info=infoButton(activity);
        assertNotNull("The Info button is available while the read is held",info);
        assertTrue(info.performClick());
        var sections=servers(activity);assertEquals("server-info",sections.ui.modal);
        ScrollView scroller=infoScroller(sections);
        assertTrue("Provider Info overflows and really scrolls",range(scroller)>0);
        scroller.scrollTo(0,range(scroller));
        assertTrue(scroller.getScrollY()>0);
        return scroller.getScrollY();
    }
    private void settleRead()throws Exception{
        held.close();held=null;
        await(activity,"loading");layout(root(activity));ShadowLooper.idleMainLooper();
    }

    @Test public void infoOpenedWhileTheReadIsHeldStaysOpenWithItsReadingPositionWhenTheReadSettles()throws Exception{
        try{
            for(var skin:Appearance.Skin.values()){
                release();
                recreatedOverHeldRead(skin);
                int at=openInfoAndReadToTheEnd();
                settleRead();
                var sections=servers(activity);
                assertEquals("Info the user opened is not replaced when the read settles","server-info",sections.ui.modal);
                assertEquals("Info keeps its reading position",at,infoScroller(sections).getScrollY());
                assertUnchangedDraftAndStore(skin.name());
            }
        }finally{release();}
    }

    @Test public void aSecondRecreationWhileTheReadIsHeldKeepsTheInfoTheUserOpened()throws Exception{
        try{
            for(var skin:Appearance.Skin.values()){
                release();
                recreatedOverHeldRead(skin);
                int at=openInfoAndReadToTheEnd();
                controller.recreate();activity=controller.get();layout(root(activity));
                assertTrue("Still inside its store read after the second recreation",loading(activity));
                var sections=servers(activity);
                assertEquals("Info is restored at once; it does not wait for the read","server-info",sections.ui.modal);
                assertEquals("Info keeps its reading position across the second recreation",at,infoScroller(sections).getScrollY());
                settleRead();
                sections=servers(activity);
                assertEquals("Nothing replaces Info when the read settles","server-info",sections.ui.modal);
                assertEquals(at,infoScroller(sections).getScrollY());
                assertUnchangedDraftAndStore(skin.name());
            }
        }finally{release();}
    }

    /** A short window at 200% text: the selector sheet itself scrolls. */
    private static void shortWindow(){
        RuntimeEnvironment.setQualifiers("cs-w640dp-h320dp-land-notnight-xhdpi");RuntimeEnvironment.setFontScale(2);
    }
    @Test public void aWaitingSelectorKeepsItsScrollPositionAcrossTwoRecreationsWithoutAnyOtherSurface()throws Exception{
        try{
            for(var skin:Appearance.Skin.values()){
                release();
                configure("cs",skin,Appearance.Mode.LIGHT,2);shortWindow();
                application=ApplicationProvider.getApplicationContext();
                assertTrue(SharedPreferencesUtils.setSharingServerConfig(application,SharingServerConfig.official()));
                storedPair=SharedPreferencesUtils.getSharingServerConfig(application);stored=Files.readAllBytes(record(application).toPath());
                controller=Robolectric.buildActivity(SharingServersActivity.class).setup();activity=controller.get();await(activity,"loading");
                var sections=servers(activity);
                activity.findViewById(R.id.sharing_selector).performClick();
                RadioGroup rows=findRadios(sections.ui.dialog.getWindow().getDecorView());rows.getChildAt(1).performClick();ShadowLooper.idleMainLooper();
                assertTrue(customMode(activity));setDraft();
                activity.findViewById(R.id.sharing_selector).performClick();assertEquals("servers",sections.ui.modal);
                ScrollView sheet=infoScroller(sections);
                assertTrue("The selector sheet really scrolls in this window",range(sheet)>0);
                sheet.scrollTo(0,range(sheet));int at=sheet.getScrollY();assertTrue(at>0);
                held=new SettingsRereviewCorrectionsHostTest.HeldRead();
                // Two recreations while the read is held, and nothing else is opened in between.
                controller.recreate();activity=controller.get();layout(root(activity));assertTrue(loading(activity));
                controller.recreate();activity=controller.get();layout(root(activity));assertTrue(loading(activity));
                assertNull("Nothing is opened while the read is held",servers(activity).ui.dialog);
                settleRead();
                sections=servers(activity);
                assertEquals("The selector that was open returns","servers",sections.ui.modal);
                sheet=infoScroller(sections);
                assertEquals("The selector keeps its reading position",at,sheet.getScrollY());
                RadioGroup restored=findRadios(sections.ui.dialog.getWindow().getDecorView());
                assertTrue("The restored sheet holds the draft's row",((CompoundButton)restored.getChildAt(1)).isChecked());
                assertFalse(((CompoundButton)restored.getChildAt(0)).isChecked());
                assertUnchangedDraftAndStore(skin.name());
            }
        }finally{release();}
    }

    /**
     * Host check for the device keyboard-readiness predicate, not a device IME result: the content container is the inset
     * owner, and with a docked keyboard the scroller's whole viewport ends above it.
     */
    @Test public void keyboardInsetIsCarriedByTheContentContainerAndKeepsTheScrollerAboveIt()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("en",skin,Appearance.Mode.LIGHT,1);
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var screen=controller.get();await(screen,"loading");
                View owner=((ViewGroup)screen.findViewById(android.R.id.content)).getChildAt(0);
                View screenRoot=screen.findViewById(R.id.sharing_main);ScrollView scroll=screen.findViewById(R.id.sharing_scroll);
                final int keyboard=700;
                layOut(owner,822,1782);int before=scroll.getHeight();assertTrue(before>0);
                // A docked keyboard and system bars, delivered the way the framework delivers window insets.
                var insets=new androidx.core.view.WindowInsetsCompat.Builder()
                        .setInsets(androidx.core.view.WindowInsetsCompat.Type.ime(),androidx.core.graphics.Insets.of(0,0,0,keyboard)).setVisible(androidx.core.view.WindowInsetsCompat.Type.ime(),true)
                        .setInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars(),androidx.core.graphics.Insets.of(0,60,0,48)).setVisible(androidx.core.view.WindowInsetsCompat.Type.systemBars(),true).build();
                androidx.core.view.ViewCompat.dispatchApplyWindowInsets(owner,insets);
                layOut(owner,822,1782);
                assertEquals("The content container carries the keyboard as bottom padding",keyboard,owner.getPaddingBottom());
                assertEquals("System bars are carried sideways only",0,owner.getPaddingLeft());assertEquals(0,owner.getPaddingRight());
                assertEquals("The screen's own root carries no inset padding",0,screenRoot.getPaddingBottom());
                assertTrue("The scroller gives up the keyboard's height ("+before+" -> "+scroll.getHeight()+")",scroll.getHeight()<before&&before-scroll.getHeight()>=keyboard-2);
                android.graphics.Rect viewport=new android.graphics.Rect(),frame=new android.graphics.Rect();
                assertTrue(scroll.getGlobalVisibleRect(viewport));assertTrue(owner.getGlobalVisibleRect(frame));
                assertEquals("The scroller is not clipped by anything else",scroll.getHeight(),viewport.height());
                assertTrue("The scroller's viewport ends above the keyboard: "+viewport+" in "+frame,viewport.bottom<=frame.bottom-keyboard);
            }finally{controller.pause().stop().destroy();}
        }
    }
    private static void layOut(View root,int w,int h){
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);
        ShadowLooper.idleMainLooper();
    }

    @Test public void backAfterRecreationReturnsToTheLandingAtItsReadingPosition()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{
                var screen=controller.get();var presentation=settings(screen);layout(root(screen));
                ScrollView home=presentation.screens.get(SettingsPresentation.Page.HOME);
                assertTrue("The landing scrolls at this text size",range(home)>0);
                home.scrollTo(0,range(home));int at=home.getScrollY();assertTrue(at>0);
                assertTrue(screen.findViewById(R.id.settings_protection_open).performClick());
                assertEquals(SettingsPresentation.Page.PROTECTION,presentation.page);
                layout(root(screen));
                // The page the user is reading is scrolled too; its position must survive the recreation as before.
                ScrollView protection=presentation.screens.get(SettingsPresentation.Page.PROTECTION);
                assertTrue(range(protection)>0);protection.scrollTo(0,range(protection));int onPage=protection.getScrollY();assertTrue(onPage>0);
                controller.recreate();screen=controller.get();layout(root(screen));presentation=settings(screen);
                assertEquals(SettingsPresentation.Page.PROTECTION,presentation.page);
                assertEquals("The page being read keeps its reading position",onPage,presentation.screens.get(SettingsPresentation.Page.PROTECTION).getScrollY());
                // A second recreation before Back: the landing is still hidden and has not consumed its restored position.
                controller.recreate();screen=controller.get();layout(root(screen));presentation=settings(screen);
                assertEquals("A second recreation keeps the page being read",SettingsPresentation.Page.PROTECTION,presentation.page);
                assertEquals("The page being read keeps its reading position",onPage,presentation.screens.get(SettingsPresentation.Page.PROTECTION).getScrollY());
                screen.findViewById(R.id.back_arrow).performClick();
                assertEquals(SettingsPresentation.Page.HOME,presentation.page);
                layout(root(screen));ShadowLooper.idleMainLooper();layout(root(screen));
                assertEquals("Back returns to the landing where the user left it",at,presentation.screens.get(SettingsPresentation.Page.HOME).getScrollY());
            }finally{controller.pause().stop().destroy();}
        }
    }
}
