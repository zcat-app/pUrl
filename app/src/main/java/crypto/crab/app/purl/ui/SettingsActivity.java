package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;
import android.content.Context;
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
        torSwitch.setOnCheckedChangeListener((v,checked)->{if(!renderingPreferences)savePreference(Preference.TOR,app -> SharedPreferencesUtils.setAppUseTor(app,checked));});
        jsSwitch.setOnCheckedChangeListener((v,checked)->{if(!renderingPreferences)savePreference(Preference.SCRIPTS,app -> SharedPreferencesUtils.setAppUseJavascript(app,checked));});
        safeBrowsingSwitch.setOnCheckedChangeListener((v,checked)->{if(!renderingPreferences)savePreference(Preference.SAFE,app -> SharedPreferencesUtils.setAppUseSafeBrowsing(app,checked));});
        initAppearance();renderScreenCaptureSetting();sections.restore(state);sections.sizes.restore(state);
    }
    I2pNamingSession namingSession(){return AndroidI2pNamingSession.get(this);}
    @Override protected void onStart(){super.onStart();APPEARANCE_OWNERS.add(this);if(skinChoices!=null)renderAppearance();namesWatch=namingSession().observe(namesChanged);renderNamesSummary();}
    @Override protected void onStop(){APPEARANCE_OWNERS.remove(this);if(namesWatch!=null){namesWatch.close();namesWatch=null;}super.onStop();}
    @Override protected void onDestroy(){if(sections!=null){sections.sizes.close();sections.close();}super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);sections.save(state);sections.sizes.save(state);}
    @Override protected void onRestoreInstanceState(Bundle state){renderingAppearance=true;try{super.onRestoreInstanceState(state);}finally{renderingAppearance=false;}renderAppearance();renderScreenCaptureSetting();}
    private void renderNamesSummary(){
        TextView summary=findViewById(R.id.i2p_names_summary);if(summary==null||!isSafeContext(this))return;
        int count=namingSession().observedAcceptedCount();summary.setVisibility(count<0?View.GONE:View.VISIBLE);
        if(count>=0)summary.setText(getResources().getQuantityString(R.plurals.settings_names_count,count,count));
    }
    @Override protected void onResume(){
        super.onResume();if(!isSafeContext(this)||sections==null)return;
        sections.sizes.refresh();
        sections.refreshWebDns();
        WebDnsPicker.resumeSave(this, crypto.crab.app.purl.nym.WebDnsEditor.Scope.SETTINGS,
                () -> null, sections::refreshWebDns);
        refreshPreferences();
        renderScreenCaptureSetting();renderAppearance();renderSharingSummary();renderNamesSummary();
    }

    private static final java.util.Set<Preference> pending = java.util.EnumSet.noneOf(Preference.class);
    private static boolean browsingFailed, languageFailed;
    private static final java.util.concurrent.ExecutorService writer =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "browsing-save"));

    // Main-thread state outlives rotation. Only an explicit edit can submit work.
    private void savePreference(Preference key, java.util.function.Predicate<Context> write) {
        if (!pending.add(key)) { refreshPreferences(); return; }
        if (key == Preference.LANGUAGE) languageFailed = false;
        else browsingFailed = false;
        refreshPreferenceOwners();
        final Context app = getApplicationContext();
        try {
            writer.execute(() -> {
                boolean saved;
                try { saved = write.test(app); }
                catch (RuntimeException rejected) { saved = false; }
                final boolean accepted = saved;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> complete(key, accepted));
            });
        } catch (RuntimeException rejected) { complete(key, false); }
    }

    private static void complete(Preference key, boolean accepted) {
        pending.remove(key);
        if (key == Preference.LANGUAGE) languageFailed = !accepted;
        else if (!accepted) browsingFailed = true;
        if (accepted) {
            if (key == Preference.LANGUAGE) refreshVisibleDraftLanguages();
            else publishBrowsingChange(key);
        }
        refreshPreferenceOwners();
    }

    private static void refreshPreferenceOwners() {
        for (var owner : new java.util.ArrayList<>(APPEARANCE_OWNERS))
            if (isSafeContext(owner)) owner.refreshPreferences();
    }

    private void renderPreferenceFailure(boolean language) {
        showPreferenceMessage(language ? sections.languageError : sections.browsingError,
                R.string.preference_save_failed);
    }

    private void showPreferenceMessage(TextView view, int message) {
        if (message == 0) { view.setVisibility(View.GONE); return; }
        if (view.getVisibility() == View.VISIBLE && getString(message).contentEquals(view.getText())) return;
        sections.stylePreferenceMessage(view, message == R.string.preference_load_failed);
        view.setText(message);
        view.setVisibility(View.VISIBLE);
        view.post(() -> {
            if (view.isShown()) view.requestRectangleOnScreen(new android.graphics.Rect(0,0,view.getWidth(),view.getHeight()));
        });
    }

    private void refreshPreferences() {
        final boolean unreadable = SharedPreferencesUtils.didBrowsingLoadFail(this);
        for (boolean language : new boolean[]{true, false}) {
            final var message = language ? sections.languageError : sections.browsingError;
            if (unreadable) showPreferenceMessage(message, R.string.preference_load_failed);
            else if (language ? languageFailed : browsingFailed)
                renderPreferenceFailure(language);
            else showPreferenceMessage(message, 0);
        }
        torSwitch.setEnabled(!unreadable && !pending.contains(Preference.TOR));
        jsSwitch.setEnabled(!unreadable && !pending.contains(Preference.SCRIPTS));
        safeBrowsingSwitch.setEnabled(!unreadable && !pending.contains(Preference.SAFE));
        for (View choice : new View[]{czech,english,spanish,russian})
            choice.setEnabled(!unreadable && !pending.contains(Preference.LANGUAGE));
        View active=switch(SharedPreferencesUtils.getAppLanguage(this)){case "cs"->czech;case "es"->spanish;case "ru"->russian;default->english;};
        ((RadioGroup)active.getParent()).check(active.getId());
        ((TextView)findViewById(R.id.settings_language_summary)).setText(((TextView)active).getText());
        renderingPreferences=true;
        try {torSwitch.setChecked(SharedPreferencesUtils.isAppUseTor(this));jsSwitch.setChecked(SharedPreferencesUtils.isAppUseJavascript(this));safeBrowsingSwitch.setChecked(SharedPreferencesUtils.isAppUseSafeBrowsing(this));}
        finally {renderingPreferences=false;}
        if (languageChanged() && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            if ("language".equals(sections.ui.modal)) sections.ui.dismiss();
            refreshLanguage();
        }
    }
    private void renderSharingSummary(){
        final TextView summary=findViewById(R.id.sharing_servers_summary);
        if(summary==null)return;
        final Context application=getApplicationContext();
        SUMMARY_READER.execute(()->{
            int mode;
            try {
                mode=SharedPreferencesUtils.getSharingServerConfig(application).mode()
                        ==crypto.crab.app.purl.utils.SharingServerConfig.Mode.OFFICIAL
                        ? R.string.settings_section_official : R.string.settings_section_custom;
            } catch(java.io.IOException|RuntimeException unreadable) {
                mode=0;
            }
            final int savedMode=mode;
            runOnUiThread(()->{
                if(!isSafeContext(this))return;
                summary.setText(savedMode==0 ? getString(R.string.settings_sharing_summary)
                        : getString(R.string.settings_server_mode,getString(savedMode)));
                summary.setVisibility(View.VISIBLE);
            });
        });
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
    @Override protected View attachAppearanceNotice(android.widget.LinearLayout outer, TextView notice) {
        // Keep Back, Menu and the wide rail stationary. Long translations must leave room
        // for the active page, even in a short window with large text.
        var banner = new android.widget.ScrollView(this) {
            @Override protected void onMeasure(int width, int height) {
                if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED) {
                    height = MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(height) / 2, MeasureSpec.AT_MOST);
                }
                super.onMeasure(width, height);
            }
        };
        banner.addView(notice);
        sections.root.addView(banner, sections.root.indexOfChild(sections.header) + 1,
                new android.widget.LinearLayout.LayoutParams(-1, -2));
        return banner;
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
        if (code.equals(SharedPreferencesUtils.getAppLanguage(this))) {
            sections.ui.dismiss();
            return;
        }
        savePreference(Preference.LANGUAGE, app -> SharedPreferencesUtils.setAppLanguage(app, code));
    }
}
