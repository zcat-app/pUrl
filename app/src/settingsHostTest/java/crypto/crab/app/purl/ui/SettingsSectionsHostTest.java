package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** Focused offline native-host acceptance and previews; no device or TalkBack claims. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SettingsSectionsHostTest {
    static View root(AppearanceActivity a){return ((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);}
    static void settlePaint(View v){v.jumpDrawablesToCurrentState();if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)settlePaint(g.getChildAt(i));}
    static void layout(View v){for(int i=0;i<3;i++){v.measure(View.MeasureSpec.makeMeasureSpec(822,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1782,View.MeasureSpec.EXACTLY));v.layout(0,0,822,1782);ShadowLooper.idleMainLooper(5,TimeUnit.MILLISECONDS);}settlePaint(v);}
    static ScrollView scroll(View v){
        View tagged=v.findViewWithTag("settings.modal.scroll");if(tagged instanceof ScrollView s)return s;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){var s=scroll(g.getChildAt(i));if(s!=null)return s;}
        return v instanceof ScrollView s&&s.isShown()&&s.getHeight()>0?s:null;
    }
    static int range(ScrollView s){return Math.max(0,s.getChildAt(0).getHeight()-s.getHeight()+s.getPaddingTop()+s.getPaddingBottom());}
    static void resetViewport(View root){root.setFocusableInTouchMode(true);root.requestFocus();layout(root);var s=scroll(root);if(s!=null)s.scrollTo(0,0);}
    static void recordScroll(String name,ScrollView s)throws Exception{
        String location=System.getProperty("purl.settings.capture");if(location==null||s==null)return;
        try(var out=new FileWriter(new File(new File(location),"scroll-receipts.tsv"),true)){out.write(name+"\t"+s.getScrollY()+"\t"+range(s)+"\t"+s.canScrollVertically(1)+"\n");}
    }
    static RadioGroup findRadios(View v){if(v instanceof RadioGroup r)return r;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){var r=findRadios(g.getChildAt(i));if(r!=null)return r;}return null;}
    static String text(View v){StringBuilder out=new StringBuilder();collect(v,out);return out.toString();}
    static void collect(View v,StringBuilder out){if(v instanceof TextView t)out.append(t.getText()).append(' ');if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),out);}
    static void configure(String locale,Appearance.Skin skin,Appearance.Mode mode,int font){
        RuntimeEnvironment.setQualifiers(locale+"-w411dp-h891dp-port-notnight-xhdpi");RuntimeEnvironment.setFontScale(font);
        Application app=ApplicationProvider.getApplicationContext();assertTrue(SharedPreferencesUtils.setAppLanguage(app,locale));assertTrue(SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin).mode(mode)));
    }
    static SettingsPresentation settings(SettingsActivity a)throws Exception{var f=SettingsActivity.class.getDeclaredField("sections");f.setAccessible(true);return (SettingsPresentation)f.get(a);}
    static SharingServersPresentation servers(SharingServersActivity a)throws Exception{var f=SharingServersActivity.class.getDeclaredField("sections");f.setAccessible(true);return (SharingServersPresentation)f.get(a);}
    static void await(Object a,String field)throws Exception{var f=a.getClass().getDeclaredField(field);f.setAccessible(true);long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(f.getBoolean(a)&&System.nanoTime()<end){Thread.sleep(5);ShadowLooper.idleMainLooper(20,TimeUnit.MILLISECONDS);}assertFalse(field+" settles",f.getBoolean(a));}
    static void image(View v,String name)throws Exception{
        String location=System.getProperty("purl.settings.capture");if(location==null)return;
        layout(v);File folder=new File(location);assertTrue(folder.isDirectory()||folder.mkdirs());Bitmap bitmap=Bitmap.createBitmap(822,1782,Bitmap.Config.ARGB_8888);
        try{v.draw(new Canvas(bitmap));try(var out=new FileOutputStream(new File(folder,name+".png"))){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));}}finally{bitmap.recycle();}
    }
    static void capture(View v,String name)throws Exception{
        resetViewport(v);image(v,name+"-top");var s=scroll(v);if(s!=null){assertEquals(0,s.getScrollY());recordScroll(name+"-top",s);
            if(range(s)>0){s.scrollTo(0,range(s));image(v,name+"-bottom");assertFalse(name+" bottom reached",s.canScrollVertically(1));recordScroll(name+"-bottom",s);s.scrollTo(0,0);}}
    }
    static void dialogLayout(android.app.Dialog dialog){
        View content=dialog.getWindow().getDecorView();int width=dialog.getWindow().getAttributes().width;if(width<=0)width=822;
        for(int i=0;i<3;i++){content.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1654,View.MeasureSpec.AT_MOST));content.layout(0,0,width,content.getMeasuredHeight());ShadowLooper.idleMainLooper(5,TimeUnit.MILLISECONDS);}settlePaint(content);
    }
    static void captureDialog(AppearanceActivity activity,android.app.Dialog dialog,String name)throws Exception{
        String location=System.getProperty("purl.settings.capture");if(location==null)return;
        View background=root(activity);resetViewport(background);dialogLayout(dialog);
        View content=dialog.getWindow().getDecorView();int width=content.getWidth();ScrollView s=scroll(content);if(s!=null)s.scrollTo(0,0);
        for(String position:List.of("top","bottom")){
            if(position.equals("bottom")){if(s==null||range(s)==0)break;s.scrollTo(0,range(s));assertFalse(name+" bottom reached",s.canScrollVertically(1));}
            else if(s!=null)assertEquals(name+" top",0,s.getScrollY());
            recordScroll(name+"-"+position,s);Bitmap bitmap=Bitmap.createBitmap(822,1782,Bitmap.Config.ARGB_8888);
            try{Canvas canvas=new Canvas(bitmap);background.draw(canvas);canvas.drawColor(0x66000000);
                int y=dialog instanceof com.google.android.material.bottomsheet.BottomSheetDialog?1782-content.getHeight():(1782-content.getHeight())/2;
                canvas.save();canvas.translate((822-width)/2f,y);content.draw(canvas);canvas.restore();File folder=new File(location);assertTrue(folder.isDirectory()||folder.mkdirs());
                try(var out=new FileOutputStream(new File(folder,name+"-"+position+".png"))){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));}
            }finally{bitmap.recycle();}
        }
    }
    @Test public void serverBackControlRemainsFullyVisible()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,1);var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{var a=controller.get();await(a,"loading");layout(root(a));View back=a.findViewById(R.id.sharing_back);var rect=new android.graphics.Rect();back.getGlobalVisibleRect(rect);
                assertEquals("Full Back target width "+rect,back.getWidth(),rect.width());assertEquals("Full Back target height "+rect,back.getHeight(),rect.height());
                Bitmap bitmap=Bitmap.createBitmap(822,1782,Bitmap.Config.ARGB_8888);root(a).draw(new Canvas(bitmap));int coloured=0;int target=((android.widget.ImageButton)back).getImageTintList().getDefaultColor();
                for(int y=rect.top;y<rect.bottom;y++)for(int x=rect.left;x<rect.right;x++)if(bitmap.getPixel(x,y)==target)coloured++;
                assertTrue("Visible Back glyph in its target",coloured>30);
                if(skin==Appearance.Skin.ZORRO){View save=a.findViewById(R.id.sharing_save);var bounds=new android.graphics.Rect();assertTrue(save.getGlobalVisibleRect(bounds));int border=0;int outline=servers(a).ui.outline;
                    for(int y=bounds.top;y<bounds.bottom;y++)for(int x=bounds.left;x<bounds.right;x++)if(bitmap.getPixel(x,y)==outline)border++;
                    assertTrue("Restored Save keeps its contrasting comic outline",border>30);
                }
                bitmap.recycle();
            }finally{controller.pause().stop().destroy();}
        }
    }
    @Test public void wideClearNavigationReturnsToLandingWithoutEditor()throws Exception{
        configure("cs",Appearance.Skin.CLEAR,Appearance.Mode.LIGHT,2);RuntimeEnvironment.setQualifiers("cs-w800dp-h900dp-port-notnight-xhdpi");
        for(Class<? extends AppearanceActivity> type:List.of(SettingsActivity.class,SharingServersActivity.class)){
            var controller=Robolectric.buildActivity(type).setup();try{var a=controller.get();View rail=a.findViewById(R.id.nav_clean);assertNotNull(rail);assertTrue(rail.isShown());rail.performClick();assertEquals(MainActivity.class.getName(),Shadows.shadowOf(a).getNextStartedActivity().getComponent().getClassName());}finally{controller.pause().stop().destroy();}
        }
    }
    static String visibleText(View view){if(!view.isShown())return "";StringBuilder out=new StringBuilder();if(view instanceof TextView t)out.append(t.getText()).append(' ');if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)out.append(visibleText(g.getChildAt(i)));return out.toString();}
    @Test public void pendingAppearanceHasOneWarningAndRetainsLandingFeedback()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("cs",skin,Appearance.Mode.LIGHT,1);var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{var a=controller.get();var p=settings(a);p.show(SettingsPresentation.Page.APPEARANCE);a.findViewById(skin==Appearance.Skin.CLEAR?R.id.skin_zorro:R.id.skin_clear).performClick();await(a,"savingAppearance");
                String warning=a.getString(R.string.appearance_deferred),all=visibleText(root(a));assertEquals("One deferred-change message on Appearance",1,all.split(java.util.regex.Pattern.quote(warning),-1).length-1);
                p.show(SettingsPresentation.Page.HOME);assertEquals(View.VISIBLE,a.findViewById(R.id.appearance_pending_notice).getVisibility());
            }finally{controller.pause().stop().destroy();}
        }
    }
    @Test public void clearAppearanceKeepsOneWarningAcrossActivityConfigurationCallbacks() throws Exception {
        assertAppearanceWarningAcrossActivityCallbacks(Appearance.Skin.CLEAR);
    }
    @Test public void zorroAppearanceKeepsOneWarningAcrossActivityConfigurationCallbacks() throws Exception {
        assertAppearanceWarningAcrossActivityCallbacks(Appearance.Skin.ZORRO);
    }
    private void assertAppearanceWarningAcrossActivityCallbacks(Appearance.Skin skin) throws Exception {
        configure("cs", skin, Appearance.Mode.LIGHT, 1);
        var settingsController = Robolectric.buildActivity(SettingsActivity.class).setup();
        var sharingController = Robolectric.buildActivity(SharingServersActivity.class).setup();
        try {
            var a = settingsController.get();
            var sharing = sharingController.get();
            int otherSkin = skin == Appearance.Skin.CLEAR ? R.id.skin_zorro : R.id.skin_clear;
            a.findViewById(R.id.settings_appearance_open).performClick();
            a.findViewById(otherSkin).performClick();
            await(a, "savingAppearance");
            assertNotEquals("The real selection is deferred", skin, SharedPreferencesUtils.getAppearance(a).skin());

            View banner = a.findViewById(R.id.appearance_pending_notice);
            View localWarning = a.findViewById(skin == Appearance.Skin.CLEAR
                    ? R.id.appearance_status : R.id.settings_appearance_message);
            TextView sharingBanner = sharing.findViewById(R.id.appearance_pending_notice);
            String warning = a.getString(R.string.appearance_deferred);
            assertTrue(localWarning.isShown());
            assertFalse(banner.isShown());

            var configuration = new Configuration(a.getApplication().getResources().getConfiguration());
            configuration.uiMode = (configuration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | Configuration.UI_MODE_NIGHT_YES;
            for (boolean settingsFirst : new boolean[]{false, true}) {
                a.getApplication().onConfigurationChanged(configuration);
                if (settingsFirst) {
                    a.onConfigurationChanged(configuration);
                    sharing.onConfigurationChanged(configuration);
                } else {
                    sharing.onConfigurationChanged(configuration);
                    a.onConfigurationChanged(configuration);
                }
                ShadowLooper.idleMainLooper();
                String order = settingsFirst ? "Settings then Sharing servers" : "Sharing servers then Settings";
                assertFalse(order + " keeps the global warning hidden on Appearance", banner.isShown());
                assertTrue(order + " retains the local warning", localWarning.isShown());
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, localWarning.getAccessibilityLiveRegion());
                assertEquals(1, visibleText(root(a)).split(java.util.regex.Pattern.quote(warning), -1).length - 1);
                assertTrue(order + " retains the Sharing servers warning", sharingBanner.isShown());
                assertEquals(warning, sharingBanner.getText().toString());

                a.findViewById(R.id.back_arrow).performClick();
                assertEquals(SettingsPresentation.Page.HOME, settings(a).page);
                assertTrue("Back returns the global warning to Settings Home", banner.isShown());
                assertFalse("Back leaves the page's own warning hidden", localWarning.isShown());
                a.findViewById(R.id.settings_appearance_open).performClick();
            }
        } finally {
            sharingController.pause().stop().destroy();
            settingsController.pause().stop().destroy();
        }
    }
    @Test public void approvedPagesRetainExactWarningsAndNativeRadioSemantics()throws Exception{
        for(var skin:Appearance.Skin.values())for(String locale:List.of("en","cs","es","ru")){
            configure(locale,skin,Appearance.Mode.LIGHT,2);var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{var a=controller.get();layout(root(a));var before=SharedPreferencesUtils.getAppearance(a);var p=settings(a);
                a.findViewById(R.id.settings_browsing_open).performClick();assertEquals(SettingsPresentation.Page.BROWSING,p.page);
                for(String key:List.of("tor","js","safe")){p.info(key);assertNotNull(p.ui.dialog);String all=text(p.ui.dialog.getWindow().getDecorView());int description=switch(key){case "tor"->R.string.enable_tor_description;case "js"->R.string.enable_javascript_description;default->R.string.safe_browsing_description;};for(String sentence:a.getString(description).split("(?<=\\.) "))assertTrue(sentence,all.contains(sentence));p.ui.dismiss();assertEquals(SettingsPresentation.Page.BROWSING,p.page);}
                p.show(SettingsPresentation.Page.PROTECTION);String all=text(p.screens.get(SettingsPresentation.Page.PROTECTION));for(String sentence:a.getString(R.string.screen_capture_description).split("\\n|(?<=\\.) "))assertTrue(sentence,all.contains(sentence));
                p.show(SettingsPresentation.Page.APPEARANCE);RadioGroup skins=a.findViewById(R.id.appearance_skin);assertEquals(skin==Appearance.Skin.CLEAR?R.id.skin_clear:R.id.skin_zorro,skins.getCheckedRadioButtonId());assertTrue(((RadioButton)a.findViewById(skins.getCheckedRadioButtonId())).isChecked());
                p.language();assertNotNull(p.ui.dialog);p.ui.dismiss();assertEquals(before,SharedPreferencesUtils.getAppearance(a));assertEquals(locale,SharedPreferencesUtils.getAppLanguage(a));
                controller.recreate();a=controller.get();assertEquals(SettingsPresentation.Page.APPEARANCE,settings(a).page);assertEquals(before,SharedPreferencesUtils.getAppearance(a));
            }finally{controller.pause().stop().destroy();}
        }
    }
    @Test public void serverDraftPickerAndRecreationPreserveInvalidInputAndSaveAuthority()throws Exception{
        for(var skin:Appearance.Skin.values()){
            configure("en",skin,Appearance.Mode.DARK,2);var controller=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{var a=controller.get();await(a,"loading");var before=SharedPreferencesUtils.getSharingServerConfig(a);CompoundButton custom=a.findViewById(R.id.sharing_custom);a.findViewById(R.id.sharing_selector).performClick();View decor=servers(a).ui.dialog.getWindow().getDecorView();RadioGroup choices=findRadios(decor);assertNotNull(choices);choices.getChildAt(1).performClick();assertTrue(custom.isChecked());
                ((EditText)a.findViewById(R.id.sharing_mailbox)).setText("wss://mailbox.example.invalid/v1");((EditText)a.findViewById(R.id.sharing_host)).setText("relay.example.invalid");((EditText)a.findViewById(R.id.sharing_port)).setText("40x01");
                assertEquals("40x01",((EditText)a.findViewById(R.id.sharing_port)).getText().toString());assertFalse(a.findViewById(R.id.sharing_save).isEnabled());
                var p=servers(a);a.findViewById(R.id.sharing_selector).performClick();assertNotNull(p.ui.dialog);p.ui.dismiss();p.info();String all=text(p.ui.dialog.getWindow().getDecorView());assertTrue(all.contains(a.getString(R.string.sharing_privacy_help)));assertTrue(all.contains(a.getString(R.string.sharing_roles_help)));p.ui.dismiss();
                controller.recreate();a=controller.get();await(a,"loading");assertEquals("40x01",((EditText)a.findViewById(R.id.sharing_port)).getText().toString());var after=SharedPreferencesUtils.getSharingServerConfig(a);assertEquals(before.mode(),after.mode());assertEquals(before.mailboxUrl(),after.mailboxUrl());assertEquals(before.fileRelay().authority(),after.fileRelay().authority());
                ((EditText)a.findViewById(R.id.sharing_port)).setText("4001");assertTrue(a.findViewById(R.id.sharing_save).isEnabled());a.findViewById(R.id.sharing_save).performClick();await(a,"saving");assertEquals("relay.example.invalid",SharedPreferencesUtils.getSharingServerConfig(a).fileRelay().host());
                if(skin==Appearance.Skin.ZORRO){assertEquals(View.VISIBLE,a.findViewById(R.id.sharing_saved_group).getVisibility());assertTrue(text(a.findViewById(R.id.sharing_status_panel)).contains(a.getString(R.string.settings_section_server_saved)));a.findViewById(R.id.sharing_edit).performClick();assertEquals("4001",((EditText)a.findViewById(R.id.sharing_port)).getText().toString());}
            }finally{controller.pause().stop().destroy();}
        }
    }
    @Test public void captureApprovedNativeSettingsAndConnectedSurfaces()throws Exception{
        if(System.getProperty("purl.settings.capture")==null)return;
        for(String locale:List.of(System.getProperty("purl.settings.locales","cs,en,es,ru").split(",")))for(var skin:Appearance.Skin.values())for(var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))for(int font:new int[]{1,2}){
            configure(locale,skin,mode,font);assertTrue(SharedPreferencesUtils.setSharingServerConfig(ApplicationProvider.getApplicationContext(),SharingServerConfig.official()));String key=skin.name().toLowerCase()+"-"+mode.name().toLowerCase()+"-"+locale+"-"+(font*100);
            var controller=Robolectric.buildActivity(SettingsActivity.class).setup();
            try{var a=controller.get();var p=settings(a);for(var page:SettingsPresentation.Page.values()){p.show(page);capture(root(a),page.name().toLowerCase()+"-"+key);}
                p.show(SettingsPresentation.Page.BROWSING);for(String info:List.of("tor","js","safe")){p.info(info);captureDialog(a,p.ui.dialog,info+"-info-"+key);p.ui.dismiss();}
                p.show(SettingsPresentation.Page.HOME);p.language();captureDialog(a,p.ui.dialog,"language-"+key);p.ui.dismiss();p.show(SettingsPresentation.Page.HOME);a.findViewById(R.id.settings_sections_menu).performClick();captureDialog(a,p.ui.dialog,"menu-"+key);p.ui.dismiss();p.show(SettingsPresentation.Page.APPEARANCE);a.findViewById(skin==Appearance.Skin.CLEAR?R.id.skin_zorro:R.id.skin_clear).performClick();await(a,"savingAppearance");assertEquals(skin==Appearance.Skin.CLEAR?R.id.skin_zorro:R.id.skin_clear,((RadioGroup)a.findViewById(R.id.appearance_skin)).getCheckedRadioButtonId());capture(root(a),"appearance-pending-"+key);
            }finally{controller.pause().stop().destroy();}
            configure(locale,skin,mode,font);
            var server=Robolectric.buildActivity(SharingServersActivity.class).setup();
            try{var a=server.get();await(a,"loading");layout(root(a));assertTrue(a.findViewById(R.id.sharing_back).isShown());assertTrue(a.findViewById(R.id.sharing_back).getWidth()>=96);((CompoundButton)a.findViewById(R.id.sharing_official)).setChecked(true);capture(root(a),"servers-"+key);var p=servers(a);a.findViewById(R.id.sharing_selector).performClick();captureDialog(a,p.ui.dialog,"server-choice-"+key);p.ui.dismiss();p.info();captureDialog(a,p.ui.dialog,"servers-info-"+key);p.ui.dismiss();
                a.findViewById(R.id.sharing_save).performClick();await(a,"saving");capture(root(a),"servers-saved-"+key);p.info();captureDialog(a,p.ui.dialog,"servers-saved-info-"+key);p.ui.dismiss();if(skin==Appearance.Skin.ZORRO)a.findViewById(R.id.sharing_edit).performClick();
                ((CompoundButton)a.findViewById(R.id.sharing_custom)).setChecked(true);((EditText)a.findViewById(R.id.sharing_mailbox)).setText("wss://mailbox.example.invalid/v1");((EditText)a.findViewById(R.id.sharing_host)).setText("relay.example.invalid");((EditText)a.findViewById(R.id.sharing_port)).setText("4001");capture(root(a),"servers-custom-"+key);
                ((EditText)a.findViewById(R.id.sharing_port)).setText("0");assertFalse(a.findViewById(R.id.sharing_save).isEnabled());capture(root(a),"servers-invalid-"+key);((EditText)a.findViewById(R.id.sharing_port)).setText("4001");
                try(var lease=SharingServerSaveGate.tryAcquire()){assertNotNull(lease);capture(root(a),"servers-pending-"+key);}assertTrue(a.findViewById(R.id.sharing_save).isEnabled());
                a.findViewById(R.id.sharing_selector).performClick();captureDialog(a,p.ui.dialog,"server-choice-custom-"+key);p.ui.dismiss();p.info();captureDialog(a,p.ui.dialog,"servers-custom-info-"+key);p.ui.dismiss();a.findViewById(R.id.sharing_save).performClick();await(a,"saving");capture(root(a),"servers-custom-saved-"+key);
            }finally{server.pause().stop().destroy();}
        }
    }
}
