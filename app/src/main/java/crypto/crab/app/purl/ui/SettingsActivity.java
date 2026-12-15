package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import java.util.concurrent.atomic.AtomicReference;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.AndroidI2pNamingSession;
import crypto.crab.app.purl.i2p.I2pNamingSession;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Local settings owners with the approved short themed pages. No setting starts a visit. */
public class SettingsActivity extends AppearanceActivity implements ScreenCapturePolicy.SettingsOwner {
    private SettingsPresentation sections;
    private View czech, english, spanish, russian;
    private SwitchCompat torSwitch, jsSwitch, safeBrowsingSwitch, screenCaptureSwitch;
    private TextView screenCaptureStatus, appearanceStatus;
    private RadioGroup skinChoices, modeChoices;
    private boolean renderingScreenCapture, renderingAppearance, renderingPreferences;
    private I2pNamingSession.Watch namesWatch;
    private final Runnable namesChanged=()->runOnUiThread(this::renderNamesSummary);
    private static boolean savingAppearance, appearanceSaveFailed;
    private static final java.util.Set<SettingsActivity> APPEARANCE_OWNERS=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final java.util.concurrent.ExecutorService APPEARANCE_WRITER=java.util.concurrent.Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"appearance-save");t.setDaemon(true);return t;});
    private static final java.util.concurrent.ExecutorService SUMMARY_READER=java.util.concurrent.Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"settings-summary");t.setDaemon(true);return t;});

    @Override public void onCreate(@Nullable Bundle state){
        super.onCreate(state);ScreenCapturePolicy.attachActivity(this);
        sections=new SettingsPresentation(this);setContentView(sections.ui.withWideRail(sections.root));
        czech=findViewById(R.id.czech);english=findViewById(R.id.english);spanish=findViewById(R.id.spanish);russian=findViewById(R.id.russian);
        czech.setOnClickListener(v->changeLanguage("cs"));english.setOnClickListener(v->changeLanguage("en"));spanish.setOnClickListener(v->changeLanguage("es"));russian.setOnClickListener(v->changeLanguage("ru"));
        screenCaptureSwitch=findViewById(R.id.screen_capture_switch);screenCaptureStatus=findViewById(R.id.screen_capture_status);
        screenCaptureSwitch.setOnCheckedChangeListener((v,checked)->{if(renderingScreenCapture)return;ScreenCapturePolicy.requestChange(this,checked);renderScreenCaptureSetting();});
        torSwitch=findViewById(R.id.tor_switch);jsSwitch=findViewById(R.id.js_switch);safeBrowsingSwitch=findViewById(R.id.safe_browsing_switch);
        // Initialise before attaching listeners: presenting preferences is never a write command.
        torSwitch.setChecked(SharedPreferencesUtils.isAppUseTor(this));jsSwitch.setChecked(SharedPreferencesUtils.isAppUseJavascript(this));safeBrowsingSwitch.setChecked(SharedPreferencesUtils.isAppUseSafeBrowsing(this));
        torSwitch.setOnCheckedChangeListener((v,checked)->{if(!renderingPreferences)SharedPreferencesUtils.setAppUseTor(this,checked);});
        jsSwitch.setOnCheckedChangeListener((v,checked)->{if(!renderingPreferences)SharedPreferencesUtils.setAppUseJavascript(this,checked);});
        safeBrowsingSwitch.setOnCheckedChangeListener((v,checked)->{if(!renderingPreferences)SharedPreferencesUtils.setAppUseSafeBrowsing(this,checked);});
        initAppearance();renderScreenCaptureSetting();sections.restore(state);
    }
    I2pNamingSession namingSession(){return AndroidI2pNamingSession.get(this);}
    @Override protected void onStart(){super.onStart();APPEARANCE_OWNERS.add(this);if(skinChoices!=null)renderAppearance();namesWatch=namingSession().observe(namesChanged);renderNamesSummary();}
    @Override protected void onStop(){APPEARANCE_OWNERS.remove(this);if(namesWatch!=null){namesWatch.close();namesWatch=null;}super.onStop();}
    @Override protected void onDestroy(){if(sections!=null)sections.close();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);sections.save(state);}
    @Override protected void onRestoreInstanceState(Bundle state){renderingAppearance=true;try{super.onRestoreInstanceState(state);}finally{renderingAppearance=false;}renderAppearance();renderScreenCaptureSetting();}
    private void renderNamesSummary(){
        TextView summary=findViewById(R.id.i2p_names_summary);if(summary==null||!isSafeContext(this))return;
        int count=namingSession().observedAcceptedCount();summary.setVisibility(count<0?View.GONE:View.VISIBLE);
        if(count>=0)summary.setText(getResources().getQuantityString(R.plurals.settings_names_count,count,count));
    }
    @Override protected void onResume(){
        super.onResume();if(!isSafeContext(this)||sections==null)return;
        sections.refreshWebDns();
        WebDnsPicker.resumeSave(this, crypto.crab.app.purl.nym.WebDnsEditor.Scope.SETTINGS,
                () -> null, sections::refreshWebDns);
        View active=switch(SharedPreferencesUtils.getAppLanguage(this)){case "cs"->czech;case "es"->spanish;case "ru"->russian;default->english;};
        ((RadioGroup)active.getParent()).check(active.getId());
        ((TextView)findViewById(R.id.settings_language_summary)).setText(((TextView)active).getText());
        renderingPreferences=true;
        try {torSwitch.setChecked(SharedPreferencesUtils.isAppUseTor(this));jsSwitch.setChecked(SharedPreferencesUtils.isAppUseJavascript(this));safeBrowsingSwitch.setChecked(SharedPreferencesUtils.isAppUseSafeBrowsing(this));}
        finally {renderingPreferences=false;}
        renderScreenCaptureSetting();renderAppearance();renderSharingSummary();renderNamesSummary();
    }
    private void renderSharingSummary(){
        TextView summary=findViewById(R.id.sharing_servers_summary);if(summary==null)return;Context application=getApplicationContext();
        SUMMARY_READER.execute(()->{int text;try{text=SharedPreferencesUtils.getSharingServerConfig(application).mode()==crypto.crab.app.purl.utils.SharingServerConfig.Mode.OFFICIAL?R.string.settings_section_official:R.string.settings_section_custom;}catch(java.io.IOException|RuntimeException unreadable){text=R.string.settings_sharing_summary;}int shown=text;runOnUiThread(()->{if(isSafeContext(this)){summary.setText(shown);summary.setVisibility(View.VISIBLE);}});});
    }
    @Override public void renderScreenCaptureSetting(){
        if(screenCaptureSwitch==null||!isSafeContext(this))return;
        renderingScreenCapture=true;try{screenCaptureSwitch.setChecked(SharedPreferencesUtils.isAppProtectScreenContent(this));screenCaptureSwitch.setEnabled(!ScreenCapturePolicy.isPending());}finally{renderingScreenCapture=false;}
        int message=ScreenCapturePolicy.isPending()?R.string.screen_capture_saving:ScreenCapturePolicy.didSaveFail()?R.string.screen_capture_save_failed:SharedPreferencesUtils.didScreenCaptureLoadFail(this)?R.string.screen_capture_load_failed:0;
        screenCaptureStatus.setVisibility(message==0?View.GONE:View.VISIBLE);if(message!=0)screenCaptureStatus.setText(message);
        TextView summary=findViewById(R.id.settings_protection_summary);if(summary!=null)summary.setText(SharedPreferencesUtils.isAppProtectScreenContent(this)?R.string.settings_section_enabled:R.string.settings_section_disabled);
    }
    private void initAppearance(){
        skinChoices=findViewById(R.id.appearance_skin);modeChoices=findViewById(R.id.appearance_mode);appearanceStatus=findViewById(R.id.appearance_status);
        skinChoices.setSaveFromParentEnabled(false);modeChoices.setSaveFromParentEnabled(false);renderAppearance();
        // RadioGroup's native checked semantics replace segmented-button bookkeeping. The original serial writer still owns persistence.
        skinChoices.setOnCheckedChangeListener((group,id)->{if(!renderingAppearance&&!savingAppearance&&id!=View.NO_ID)saveAppearance(current->current.select(id==R.id.skin_zorro?Appearance.Skin.ZORRO:Appearance.Skin.CLEAR));});
        modeChoices.setOnCheckedChangeListener((group,id)->{if(!renderingAppearance&&!savingAppearance&&id!=View.NO_ID){var target=SharedPreferencesUtils.getAppearance(this).skin();saveAppearance(current->current.mode(target,id==R.id.mode_light?Appearance.Mode.LIGHT:id==R.id.mode_dark?Appearance.Mode.DARK:Appearance.Mode.SYSTEM));}});
    }
    boolean isAppearancePage() {
        return sections != null && sections.page == SettingsPresentation.Page.APPEARANCE;
    }
    @Override protected boolean usesGlobalAppearanceNotice() {
        return !isAppearancePage();
    }
    void renderAppearance(){
        if(skinChoices==null)return;var value=SharedPreferencesUtils.getAppearance(this);renderingAppearance=true;
        final boolean changing = savingAppearance || isApplyingAppearance();
        try{skinChoices.check(value.skin()==Appearance.Skin.CLEAR?R.id.skin_clear:R.id.skin_zorro);modeChoices.check(switch(value.mode()){case SYSTEM->R.id.mode_system;case LIGHT->R.id.mode_light;case DARK->R.id.mode_dark;});
            for(var group:new RadioGroup[]{skinChoices,modeChoices})for(int i=0;i<group.getChildCount();i++)group.getChildAt(i).setEnabled(!changing);
        }finally{renderingAppearance=false;}
        boolean systemDark=(getApplicationContext().getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        boolean deferred=!value.effective(systemDark).equals(presentation());
        refreshAppearanceNotice();
        int message=changing?R.string.appearance_saving:appearanceSaveFailed?R.string.appearance_failed:deferred?R.string.appearance_deferred:0;
        appearanceStatus.setVisibility(message==0||sections.ui.zorro?View.GONE:View.VISIBLE);if(message!=0)appearanceStatus.setText(message);sections.appearanceMessage(message);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration configuration){
        super.onConfigurationChanged(configuration);if(sections!=null)renderAppearance();
    }
    private void saveAppearance(java.util.function.UnaryOperator<Appearance> change){
        if(savingAppearance || isApplyingAppearance())return;
        savingAppearance=true;appearanceSaveFailed=false;refreshAppearanceOwners();
        final var save = beginAppearanceSave(this);
        final Context application=getApplicationContext();
        APPEARANCE_WRITER.execute(()->{
            final var selected = new AtomicReference<Appearance>();
            final boolean accepted=SharedPreferencesUtils.updateAppearance(application,current->{
                final var value = change.apply(current);
                selected.set(value);
                return value;
            });
            new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                savingAppearance=false;
                appearanceSaveFailed=!accepted;
                if(save!=null)save.complete(accepted?selected.get():null);
                AppearanceActivity.appearanceSaved();
                refreshAppearanceOwners();
            });
        });
    }
    static void refreshAppearanceOwners(){for(var owner:new java.util.ArrayList<>(APPEARANCE_OWNERS))if(!owner.isDestroyed()&&owner.skinChoices!=null)owner.renderAppearance();}
    @Override protected void attachBaseContext(Context context){super.attachBaseContext(updateBaseContextLocale(context));}
    private void changeLanguage(String code){
        SharedPreferencesUtils.setAppLanguage(this,code);updateBaseContextLocale(this);sections.ui.dismiss();Intent intent=new Intent(this,SettingsActivity.class);intent.putExtra("reloadLocale",true);startActivity(intent);finish();
    }
}
