package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class SharingFileLimitHostTest {
    private static final String MAILBOX="wss://mailbox.example.invalid/v1";
    private static final String RELAY="relay.example.invalid";
    private static final int HEIGHT=1782;

    @Test public void wholeLimitEditsAndHiddenCustomDraftSurviveRecreationOnly() throws Exception {
        final Application app=ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(app,"en"));
        LiveFileSettings.save(app,128);
        final var official=crypto.crab.app.purl.utils.SharingServerConfig.official();
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(app,official));
        var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
        var limits=Robolectric.buildActivity(SettingsActivity.class).setup();
        try{
            final var screen=controller.get();
            SettingsSectionsHostTest.await(screen,"loading");
            SettingsSectionsHostTest.await(SettingsSectionsHostTest.settings(limits.get()).sizes,"loading");
            final var form=SettingsSectionsHostTest.servers(screen);
            form.custom.setChecked(true);
            final EditText mailbox=screen.findViewById(R.id.sharing_mailbox);
            mailbox.setText(MAILBOX);
            mailbox.setSelection(6,10);
            ((EditText)screen.findViewById(R.id.sharing_host)).setText(RELAY);
            ((EditText)screen.findViewById(R.id.sharing_port)).setText("4001");
            form.official.setChecked(true);
            assertNull(screen.findViewById(R.id.settings_file_limit));
            assertTrue(limits.get().findViewById(R.id.settings_file_limit).performClick());
            final var editor=editor(limits.get());
            final EditText input=editor.dialog().findViewById(R.id.live_limit_value);
            final TextView validation=ReflectionHelpers.getField(editor,"validation");
            final int error=AppearanceActivity.isZorro(limits.get())?R.string.size_file_invalid:R.string.live_limit_invalid;
            for(int valid:new int[]{1,2047}){
                input.setText(Integer.toString(valid));
                assertEquals(Integer.valueOf(valid),editor.requestedLimit());
            }
            input.setText("1234");
            input.getText().replace(1,3,"9".repeat(1000));
            assertEquals("1234",editor.draft());
            input.getText().replace(1,3,"x");
            assertEquals("1x4",editor.draft());
            assertNull(editor.requestedLimit());
            for(String invalid:new String[]{"","0","2048","1x2","+1","00001","10000"}){
                input.getText().replace(0,input.length(),invalid);
                assertEquals(invalid,editor.draft());
                assertEquals(View.GONE,validation.getVisibility());
                assertTrue(editor.dialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick());
                assertNull(input.getError());
                assertTrue(validation.isShown());
                assertEquals(limits.get().getString(error),validation.getText().toString());
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE,validation.getAccessibilityLiveRegion());
                assertTrue(editor.dialog().isShowing());
                assertEquals(128,LiveFileSettings.read(app));
            }
            input.setSelection(1,4);
            controller=controller.recreate();
            final var again=controller.get();
            SettingsSectionsHostTest.await(again,"loading");
            limits=limits.recreate();
            SettingsSectionsHostTest.await(SettingsSectionsHostTest.settings(limits.get()).sizes,"loading");
            final var restored=editor(limits.get());
            assertEquals("10000",restored.draft());
            final EditText value=restored.dialog().findViewById(R.id.live_limit_value);
            assertEquals(1,value.getSelectionStart());
            assertEquals(4,value.getSelectionEnd());
            restored.dialog().dismiss();
            final var mode=SettingsSectionsHostTest.servers(again);
            assertTrue(mode.official.isChecked());
            mode.custom.setChecked(true);
            final EditText draft=again.findViewById(R.id.sharing_mailbox);
            assertDraft(draft,again.findViewById(R.id.sharing_host),again.findViewById(R.id.sharing_port));
            assertEquals(6,draft.getSelectionStart());
            assertEquals(10,draft.getSelectionEnd());
        }finally{limits.pause().stop().destroy();controller.pause().stop().destroy();}
        final var fresh=Robolectric.buildActivity(SharingServersActivity.class).setup();
        final var freshSettings=Robolectric.buildActivity(SettingsActivity.class).setup();
        try{
            final var screen=fresh.get();
            SettingsSectionsHostTest.await(screen,"loading");
            final var sizes=SettingsSectionsHostTest.settings(freshSettings.get()).sizes;
            SettingsSectionsHostTest.await(sizes,"loading");
            assertNull(ReflectionHelpers.getField(sizes,"editor"));
            assertEquals(128,LiveFileSettings.read(app));
            assertTrue(SettingsSectionsHostTest.servers(screen).official.isChecked());
            SettingsSectionsHostTest.servers(screen).custom.setChecked(true);
            assertEquals(official.mailboxUrl(),((EditText)screen.findViewById(R.id.sharing_mailbox)).getText().toString());
        }finally{freshSettings.pause().stop().destroy();fresh.pause().stop().destroy();}
    }

    @Test public void actualLimitEditorSavesIndependentlyAndRetainsAFailedAttempt() throws Exception {
        final Application app=ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(app,"en"));
        for(final var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}){
            final boolean zorro=skin==Appearance.Skin.ZORRO;
            final var mode=zorro?Appearance.Mode.DARK:Appearance.Mode.LIGHT;
            final int width=scale==1?822:624;
            final String profile=skin.name().toLowerCase(Locale.ROOT)+"-"+scale*100;
            RuntimeEnvironment.setQualifiers("en-w"+width/2+"dp-h891dp-port-"+(zorro?"night":"notnight")+"-xhdpi");
            RuntimeEnvironment.setFontScale(scale);
            assertTrue(SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin).mode(mode)));
            LiveFileSettings.save(app,128);
            exercise(profile,width);
        }
    }

    private void exercise(String profile,int width)throws Exception{
        final var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
        final var limits=Robolectric.buildActivity(SettingsActivity.class).setup();
        final var screen=controller.get();
        try{
            SettingsSectionsHostTest.await(screen,"loading");
            SettingsSectionsHostTest.await(SettingsSectionsHostTest.settings(limits.get()).sizes,"loading");
            final var presentation=SettingsSectionsHostTest.servers(screen);
            final View root=SettingsSectionsHostTest.root(limits.get());
            final View row=limits.get().findViewById(R.id.settings_file_limit);
            final TextView value=limits.get().findViewById(R.id.settings_file_limit_value);
            final View serverSave=screen.findViewById(R.id.sharing_save);
            assertNull(screen.findViewById(R.id.settings_file_limit));
            assertTrue(presentation.body.indexOfChild(presentation.intro)<presentation.body.indexOfChild(presentation.form));
            assertEquals(screen.getString(R.string.size_file_summary,128),value.getText().toString());
            assertTrue(row.isEnabled());
            final View help=help(presentation.intro,screen.getText(R.string.settings_section_info));
            assertNotNull(help);
            assertTrue(help.performClick());
            assertTrue(presentation.ui.dialog.isShowing());
            presentation.ui.dismiss();
            layout(root,width,HEIGHT,true);
            capture(root,null,profile+"-screen",width);

            assertTrue(row.performClick());
            final var first=editor(limits.get());
            assertEquals("128",first.draft());
            capture(root,first.dialog(),profile+"-editor",width);
            assertTrue(first.dialog().getButton(DialogInterface.BUTTON_NEGATIVE).performClick());
            await(()->!first.dialog().isShowing());
            assertEquals(128,LiveFileSettings.read(screen));

            presentation.custom.setChecked(true);
            final EditText mailbox=screen.findViewById(R.id.sharing_mailbox);
            final EditText host=screen.findViewById(R.id.sharing_host);
            final EditText port=screen.findViewById(R.id.sharing_port);
            mailbox.setText(MAILBOX);
            host.setText(RELAY);
            port.setText("4001");
            final var saved=SharedPreferencesUtils.getSharingServerConfig(screen);

            assertTrue(row.performClick());
            final var editor=editor(limits.get());
            ((EditText)editor.dialog().findViewById(R.id.live_limit_value)).setText("96");
            final var blocker=screen.getFilesDir().toPath().resolve("live-file-limit-v1.new");
            Files.createDirectory(blocker);
            final var marker=Files.createFile(blocker.resolve("test-owned-marker"));
            final var save=editor.dialog().getButton(DialogInterface.BUTTON_POSITIVE);
            try{
                assertTrue(save.performClick());
                await(()->save.isEnabled() && editor.dialog().isShowing());
                final TextView feedback=editor.dialog().findViewById(R.id.live_limit_feedback);
                assertEquals(screen.getString(R.string.size_failed,128),feedback.getText().toString());
                assertEquals("96",editor.draft());
                assertEquals(128,LiveFileSettings.read(screen));
                assertEquals(screen.getString(R.string.size_file_summary,128),value.getText().toString());
                assertDraft(mailbox,host,port);
                capture(root,editor.dialog(),profile+"-write-failed",width);
            }finally{
                Files.delete(marker);
                Files.delete(blocker);
            }
            assertTrue(save.performClick());
            await(()->!editor.dialog().isShowing());
            assertEquals(96,LiveFileSettings.read(screen));
            assertEquals(screen.getString(R.string.size_file_summary,96),value.getText().toString());
            assertSame(serverSave,screen.findViewById(R.id.sharing_save));
            assertDraft(mailbox,host,port);
            assertTrue(presentation.custom.isChecked());
            final var installed=SharedPreferencesUtils.getSharingServerConfig(screen);
            assertEquals(saved.mode(),installed.mode());
            assertEquals(saved.mailboxUrl(),installed.mailboxUrl());
            assertEquals(saved.fileRelay().authority(),installed.fileRelay().authority());
            assertSame(help,help(presentation.intro,screen.getText(R.string.settings_section_info)));
            final var serverFile=screen.getFilesDir().toPath().resolve("sharing-servers-v1");
            final var prior=Files.exists(serverFile)?Files.readAllBytes(serverFile):null;
            assertTrue(screen.findViewById(R.id.sharing_back).performClick());
            assertFalse(screen.isFinishing());
            final var prompt=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(prompt);
            assertTrue(prompt.isShowing());
            assertDraft(mailbox,host,port);
            assertEquals(screen.getString(R.string.draft_keep_editing),
                    prompt.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString());
            final var discard=prompt.getButton(DialogInterface.BUTTON_NEGATIVE);
            assertEquals(screen.getString(R.string.draft_discard),discard.getText().toString());
            assertTrue(discard.performClick());
            await(screen::isFinishing);
            assertTrue(screen.isFinishing());
            if(prior==null)assertTrue(Files.notExists(serverFile));
            else assertArrayEquals(prior,Files.readAllBytes(serverFile));
            assertEquals(96,LiveFileSettings.read(screen));
            final var afterBack=SharedPreferencesUtils.getSharingServerConfig(screen);
            assertEquals(saved.mode(),afterBack.mode());
            assertEquals(saved.mailboxUrl(),afterBack.mailboxUrl());
            assertEquals(saved.fileRelay().authority(),afterBack.fileRelay().authority());
        }finally{limits.pause().stop().destroy();controller.pause().stop().destroy();}
    }

    private static View help(View view,CharSequence title){
        if(view instanceof ImageView && android.text.TextUtils.equals(title,view.getContentDescription()))return view;
        if(view instanceof android.view.ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            final View match=help(group.getChildAt(i),title);
            if(match!=null)return match;
        }
        return null;
    }

    private static void assertDraft(EditText mailbox,EditText host,EditText port){
        assertEquals(MAILBOX,mailbox.getText().toString());
        assertEquals(RELAY,host.getText().toString());
        assertEquals("4001",port.getText().toString());
    }

    private static FileLimitEditor editor(SettingsActivity screen)throws Exception{
        final FileLimitEditor editor=ReflectionHelpers.getField(SettingsSectionsHostTest.settings(screen).sizes,"editor");
        assertNotNull(editor);
        assertTrue(editor.dialog().isShowing());
        return editor;
    }

    private static void await(BooleanSupplier done)throws InterruptedException{
        for(int i=0;i<300;i++){
            ShadowLooper.idleMainLooper(10,TimeUnit.MILLISECONDS);
            if(done.getAsBoolean())return;
            Thread.sleep(10);
        }
        fail("The independent file limit action did not settle");
    }

    private static void layout(View target,int width,int height,boolean exact){
        target.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,exact?View.MeasureSpec.EXACTLY:View.MeasureSpec.AT_MOST));
        target.layout(0,0,target.getMeasuredWidth(),target.getMeasuredHeight());
    }

    private static void capture(View root,AlertDialog dialog,String file,int width)throws Exception{
        final String destination=System.getProperty("purl.p071.implementation.sharing");
        if(destination==null)return;
        final var path=Files.createDirectories(Path.of(destination));
        layout(root,width,HEIGHT,true);
        final var bitmap=Bitmap.createBitmap(width,HEIGHT,Bitmap.Config.ARGB_8888);
        try{
            final var canvas=new Canvas(bitmap);
            root.draw(canvas);
            if(dialog!=null){
                final var decor=dialog.getWindow().getDecorView();
                layout(decor,width-64,HEIGHT,false);
                canvas.drawColor(0x99000000);
                canvas.translate(32,Math.max(0,(HEIGHT-decor.getHeight())/2));
                decor.draw(canvas);
            }
            try(final var stream=Files.newOutputStream(path.resolve(file+".png"))){
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,stream));
            }
        }finally{bitmap.recycle();}
    }
}
