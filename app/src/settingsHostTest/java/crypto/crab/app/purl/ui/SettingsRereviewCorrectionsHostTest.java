package crypto.crab.app.purl.ui;

import android.app.Application;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.RadioGroup;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.SettingsSectionsHostTest.*;

/**
 * P-065 second-review findings on the native host: the restored server selector against its asynchronous store read, and the
 * facts the device sources rely on (the quiet status owner, the already-selected selector row). The exact draft and stored pair
 * are asserted. Host checks only: no device, IME, touch or TalkBack claim.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SettingsRereviewCorrectionsHostTest {
    /** An exact unsaved draft: the query makes the mailbox invalid, and the port keeps its pasted letters. */
    private static final String MAILBOX="wss://draft.example.invalid/exact?x=1&x=2",HOST="file.example.invalid",PORT="40x01";
    private static final String VALID_MAILBOX="wss://draft.example.invalid/v1";

    private static Object member(Class<?> type,String name)throws ReflectiveOperationException{
        final Field field=type.getDeclaredField(name);field.setAccessible(true);return field.get(null);
    }
    private static Object member(Object owner,String name)throws ReflectiveOperationException{
        final Field field=owner.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(owner);
    }
    private static boolean flag(Object owner,String name)throws Exception{return (Boolean)member(owner,name);}
    private static boolean customMode(SharingServersActivity activity){return ((CompoundButton)activity.findViewById(R.id.sharing_custom)).isChecked();}
    private static boolean checked(View row){return ((CompoundButton)row).isChecked();}
    /** The rows of the open server selector, or null when no selector sheet is showing. */
    private static RadioGroup rows(SharingServersPresentation sections)throws Exception{
        return sections.ui.dialog==null?null:findRadios(sections.ui.dialog.getWindow().getDecorView());
    }
    private static void all(View view,List<View> out){
        out.add(view);if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)all(group.getChildAt(i),out);
    }
    /** The selector sheet's own visible Close button. */
    private static TextView close(SharingServersPresentation sections){
        final String label=sections.activity.getString(R.string.close);final List<View> views=new ArrayList<>();
        all(sections.ui.dialog.getWindow().getDecorView(),views);
        for(View view:views)if(view instanceof TextView text&&text.isShown()&&label.contentEquals(text.getText()))return text;
        return null;
    }
    private static File record(Application application)throws Exception{
        return new File(application.getFilesDir(),(String)member(SharedPreferencesUtils.class,"APP_SHARING_SERVERS"));
    }
    private static void draft(SharingServersActivity activity,String mailbox,String port){
        ((EditText)activity.findViewById(R.id.sharing_mailbox)).setText(mailbox);
        ((EditText)activity.findViewById(R.id.sharing_host)).setText(HOST);
        ((EditText)activity.findViewById(R.id.sharing_port)).setText(port);
    }
    /** Custom chosen through the visible selector: the row itself accepts it and dismisses the sheet. Nothing is saved by it. */
    private static void chooseCustom(SharingServersActivity activity,SharingServersPresentation sections)throws Exception{
        activity.findViewById(R.id.sharing_selector).performClick();assertEquals("servers",sections.ui.modal);
        RadioGroup group=rows(sections);assertNotNull(group);group.getChildAt(1).performClick();ShadowLooper.idleMainLooper();
        assertNull("The row dismisses the selector",sections.ui.dialog);assertTrue(customMode(activity));
    }
    private static void assertStoredPair(Application application,SharingServerConfig pair,byte[] bytes)throws Exception{
        assertArrayEquals("The stored record is byte-identical: nothing was written",bytes,Files.readAllBytes(record(application).toPath()));
        final var stored=SharedPreferencesUtils.getSharingServerConfig(application);
        assertEquals(pair.mode(),stored.mode());assertEquals(pair.mailboxUrl(),stored.mailboxUrl());
        assertEquals(pair.mailbox().authority(),stored.mailbox().authority());
        assertEquals(pair.fileRelay().authority(),stored.fileRelay().authority());
        assertFalse("No Save or Restore was admitted",SharingServerSaveGate.isBusy());
        assertFalse("No pending record was left",new File(record(application).getPath()+".pending").exists());
    }

    /** Holds the process-wide sharing-store monitor, so the screen's own asynchronous read stays inside SharedPreferencesUtils until released. */
    static final class HeldRead implements AutoCloseable{
        private final CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        private final Thread thread=new Thread(()->{
            try{
                synchronized(member(SharedPreferencesUtils.class,"SHARING_SERVERS_LOCK")){
                    entered.countDown();release.await();
                }
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}
        },"held-sharing-store-read");
        HeldRead()throws Exception{thread.setDaemon(true);thread.start();assertTrue("Fixture holds the store monitor",entered.await(5,TimeUnit.SECONDS));}
        @Override public void close()throws Exception{release.countDown();thread.join(5000);assertFalse("Fixture released the store monitor",thread.isAlive());}
    }

    @Test public void restoredSelectorWaitsForTheHeldStoreReadThenAgreesWithTheExactDraft()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);Application application=ApplicationProvider.getApplicationContext();
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(application,SharingServerConfig.official()));
            final var storedPair=SharedPreferencesUtils.getSharingServerConfig(application);final byte[] stored=Files.readAllBytes(record(application).toPath());
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var activity=controller.get();await(activity,"loading");var sections=servers(activity);
                // An unsaved Custom draft with its selector open, exactly as a user leaves it before the screen is recreated.
                chooseCustom(activity,sections);draft(activity,MAILBOX,PORT);
                activity.findViewById(R.id.sharing_selector).performClick();assertEquals("servers",sections.ui.modal);
                try(var held=new HeldRead()){
                    controller.recreate();activity=controller.get();layout(root(activity));
                    assertTrue("The recreated screen is still inside its store read",flag(activity,"loading"));
                    sections=servers(activity);RadioGroup sheet=rows(sections);
                    if(sheet!=null)sheet.getChildAt(0).performClick(); // Official, attempted while the read is still held
                    // With no sheet shown there is nothing that could disagree; a shown sheet must hold the draft's own row.
                    assertEquals("While loading, the sheet cannot show a choice the draft did not accept",customMode(activity),sheet==null||checked(sheet.getChildAt(1)));
                    assertNull("No selector is offered over a store that is still loading",sections.ui.dialog);
                    assertArrayEquals("A held read writes nothing",stored,Files.readAllBytes(record(application).toPath()));
                }
                await(activity,"loading");layout(root(activity));ShadowLooper.idleMainLooper();sections=servers(activity);
                // Loading settled: the selector that was open has returned and shows the draft.
                assertEquals("servers",sections.ui.modal);RadioGroup sheet=rows(sections);assertNotNull(sheet);
                assertEquals("The settled sheet and the draft agree",customMode(activity),checked(sheet.getChildAt(1)));
                assertEquals(!customMode(activity),checked(sheet.getChildAt(0)));
                assertTrue("The settled selector accepts a choice",sheet.getChildAt(0).isEnabled()&&sheet.getChildAt(1).isEnabled());
                assertTrue(customMode(activity));
                assertEquals(MAILBOX,((EditText)activity.findViewById(R.id.sharing_mailbox)).getText().toString());
                assertEquals(HOST,((EditText)activity.findViewById(R.id.sharing_host)).getText().toString());
                assertEquals(PORT,((EditText)activity.findViewById(R.id.sharing_port)).getText().toString());
                assertFalse("The exact invalid draft still locks Save",activity.findViewById(R.id.sharing_save).isEnabled());
                // The next explicit choice works: the row is accepted and dismisses the sheet itself.
                sheet.getChildAt(0).performClick();ShadowLooper.idleMainLooper();
                assertNull("The row dismisses the selector",sections.ui.dialog);assertFalse(customMode(activity));
                assertTrue(((CompoundButton)activity.findViewById(R.id.sharing_official)).isChecked());
                assertEquals(activity.getString(R.string.settings_section_official),((TextView)activity.findViewById(R.id.sharing_selector)).getText().toString());
                assertStoredPair(application,storedPair,stored);
            }finally{controller.pause().stop().destroy();}
        }
    }

    private static void assertSelectorDraft(SharingServersActivity activity, boolean custom) {
        assertEquals(custom,customMode(activity));
        int[] ids={R.id.sharing_mailbox,R.id.sharing_host,R.id.sharing_port};
        String[] values={VALID_MAILBOX,HOST,"5001"};
        for(int i=0;i<ids.length;i++){
            EditText field=activity.findViewById(ids[i]);
            assertEquals(values[i],field.getText().toString());
            assertEquals(custom,field.isEnabled());
            assertEquals(custom,field.isShown());
        }
        final var pair=custom?SharingServerConfig.custom(VALID_MAILBOX,HOST,"5001"):SharingServerConfig.official();
        final TextView official=activity.findViewById(R.id.sharing_official_addresses);
        final TextView effective=activity.findViewById(R.id.sharing_effective);
        assertEquals(!custom,official.isShown());
        assertEquals(custom,effective.isShown());
        final String expected=activity.getString(R.string.settings_section_mailbox)+"\n"+pair.mailboxUrl()
                +"\n\n"+activity.getString(R.string.settings_section_mailbox_host)+"\n"+pair.mailbox().authority()
                +"\n\n"+activity.getString(R.string.settings_section_files)+"\n"+pair.fileRelay().authority();
        assertEquals(expected,effective.getText().toString());
        if(!custom)assertEquals(expected,official.getText().toString());
    }

    @Test public void openSelectorNeverShowsAChoiceTheDraftDidNotAccept()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,2);Application application=ApplicationProvider.getApplicationContext();
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(application,SharingServerConfig.official()));
            final var storedPair=SharedPreferencesUtils.getSharingServerConfig(application);final byte[] stored=Files.readAllBytes(record(application).toPath());
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var activity=controller.get();await(activity,"loading");var sections=servers(activity);
                chooseCustom(activity,sections);draft(activity,VALID_MAILBOX,"5001");
                activity.findViewById(R.id.sharing_selector).performClick();RadioGroup sheet=rows(sections);assertNotNull(sheet);
                assertTrue(checked(sheet.getChildAt(1)));
                // A tap the screen cannot accept right now (its own mode controls are disabled) is not kept by the sheet.
                final var official=(CompoundButton)activity.findViewById(R.id.sharing_official);final var custom=(CompoundButton)activity.findViewById(R.id.sharing_custom);
                official.setEnabled(false);custom.setEnabled(false);
                sheet.getChildAt(0).performClick();
                assertEquals("Nothing was accepted, so the sheet stays","servers",sections.ui.modal);
                assertTrue("A refused tap is not shown as a choice",checked(sheet.getChildAt(1)));assertFalse(checked(sheet.getChildAt(0)));
                assertFalse(sheet.getChildAt(0).isEnabled());assertFalse(sheet.getChildAt(1).isEnabled());
                assertTrue(customMode(activity));assertArrayEquals(stored,Files.readAllBytes(record(application).toPath()));
                // The draft changing under the open sheet is rendered by the sheet.
                official.setEnabled(true);custom.setEnabled(true);official.setChecked(true);
                assertTrue("The open sheet follows the draft",checked(sheet.getChildAt(0)));assertFalse(checked(sheet.getChildAt(1)));
                assertTrue(sheet.getChildAt(0).isEnabled()&&sheet.getChildAt(1).isEnabled());
                assertSelectorDraft(activity,false);
                assertStoredPair(application,storedPair,stored);
                // The next explicit choice is accepted and dismisses the sheet; Custom keeps the fields the user sees.
                sheet.getChildAt(1).performClick();ShadowLooper.idleMainLooper();
                assertNull(sections.ui.dialog);assertTrue(customMode(activity));
                assertTrue(activity.findViewById(R.id.sharing_port).isEnabled());
                assertSelectorDraft(activity,true);
                assertStoredPair(application,storedPair,stored);
            }finally{controller.pause().stop().destroy();}
        }
    }

    @Test public void quietStatusLeavesTheWindowButItsOwnerCarriesTheActualSavingAndSavedTransitions()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,1);Application application=ApplicationProvider.getApplicationContext();
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(application,SharingServerConfig.official()));
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var activity=controller.get();await(activity,"loading");layout(root(activity));var sections=servers(activity);
                final TextView status=(TextView)member(activity,"status");
                final String saving=activity.getString(R.string.sharing_saving);
                final String saved=activity.getString(skin==Appearance.Skin.ZORRO?R.string.settings_section_server_saved:R.string.settings_section_saved_result);
                // Quiet: the feedback panel is not shown and its text owner is out of the window, so a window lookup cannot reach it.
                assertNull("Quiet status is detached",activity.findViewById(R.id.sharing_status));assertFalse(status.isShown());
                assertEquals(activity.getString(R.string.sharing_local_notice),status.getText().toString());
                final List<String> transitions=new ArrayList<>();
                final TextWatcher observer=new TextWatcher(){
                    @Override public void beforeTextChanged(CharSequence text,int start,int count,int after){ }
                    @Override public void afterTextChanged(Editable text){ }
                    @Override public void onTextChanged(CharSequence text,int start,int before,int count){transitions.add(text.toString());}
                };
                status.addTextChangedListener(observer);
                try{
                    chooseCustom(activity,sections);draft(activity,VALID_MAILBOX,"5001");
                    assertNull("Editing keeps the status quiet and detached",activity.findViewById(R.id.sharing_status));
                    assertTrue(activity.findViewById(R.id.sharing_save).isEnabled());
                    activity.findViewById(R.id.sharing_save).performClick();
                    // Saving: the same owner is back in the window and shows it, before any completion can arrive.
                    assertSame(status,activity.findViewById(R.id.sharing_status));assertTrue(status.isShown());assertEquals(saving,status.getText().toString());
                    await(activity,"saving");ShadowLooper.idleMainLooper();
                    // Saved: the same owner shows this skin's Saved wording.
                    assertSame(status,activity.findViewById(R.id.sharing_status));assertTrue(status.isShown());assertEquals(saved,status.getText().toString());
                    assertTrue("The Saving transition was observed on the owner",transitions.contains(saving));
                    assertTrue("The Saved transition was observed after Saving",transitions.lastIndexOf(saved)>transitions.indexOf(saving));
                    assertEquals("Saved is the terminal transition",transitions.size()-1,transitions.lastIndexOf(saved));
                    assertEquals(SharingServerConfig.Mode.CUSTOM,SharedPreferencesUtils.getSharingServerConfig(application).mode());
                    assertEquals(5001,SharedPreferencesUtils.getSharingServerConfig(application).fileRelay().port());
                }finally{status.removeTextChangedListener(observer);}
            }finally{controller.pause().stop().destroy();}
        }
    }

    @Test public void reopenedScreenStartsOnTheStoredCustomAndItsSelectedRowNeedsClose()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,1);Application application=ApplicationProvider.getApplicationContext();
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(application,SharingServerConfig.official()));
            var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var activity=controller.get();await(activity,"loading");var sections=servers(activity);
                chooseCustom(activity,sections);draft(activity,VALID_MAILBOX,"5001");
                activity.findViewById(R.id.sharing_save).performClick();await(activity,"saving");ShadowLooper.idleMainLooper();
            }finally{controller.pause().stop().destroy();}
            // The next screen reads the same store: its draft starts on the saved Custom pair.
            final var storedPair=SharedPreferencesUtils.getSharingServerConfig(application);assertEquals(SharingServerConfig.Mode.CUSTOM,storedPair.mode());
            final byte[] stored=Files.readAllBytes(record(application).toPath());
            controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{
                var activity=controller.get();await(activity,"loading");layout(root(activity));var sections=servers(activity);
                assertTrue("Consecutive screen starts on the stored Custom pair",customMode(activity));
                assertEquals(activity.getString(R.string.settings_section_custom),((TextView)activity.findViewById(R.id.sharing_selector)).getText().toString());
                activity.findViewById(R.id.sharing_selector).performClick();RadioGroup sheet=rows(sections);assertNotNull(sheet);
                assertTrue(checked(sheet.getChildAt(1)));assertFalse(checked(sheet.getChildAt(0)));
                // The already-selected row: RadioGroup reports no change, so the row neither fires nor dismisses the sheet.
                sheet.getChildAt(1).performClick();ShadowLooper.idleMainLooper();
                assertNotNull("The selected row leaves the sheet open",sections.ui.dialog);assertEquals("servers",sections.ui.modal);
                assertTrue(customMode(activity));
                // The sheet's visible Close dismisses it; choosing the stored row again saved nothing.
                TextView closeButton=close(sections);assertNotNull(closeButton);closeButton.performClick();ShadowLooper.idleMainLooper();
                assertNull("Close dismisses the selector",sections.ui.dialog);assertTrue(customMode(activity));
                assertStoredPair(application,storedPair,stored);
            }finally{controller.pause().stop().destroy();}
        }
    }
}
