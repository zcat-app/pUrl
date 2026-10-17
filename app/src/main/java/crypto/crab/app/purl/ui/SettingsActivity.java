package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Switch;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/**
 * Setting activity to set pURL app preferences
 */
public class SettingsActivity extends AppCompatActivity implements ScreenCapturePolicy.SettingsOwner {

    private Context context;
    private View czech;
    private View english;
    private View spanish;
    private View russian;
    private Switch torSwitch;
    private Switch jsSwitch;
    private Switch safeBrowsingSwitch;
    private Switch screenCaptureSwitch;
    private TextView screenCaptureStatus;
    private boolean renderingScreenCapture;


    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        this.context = this;

        setContentView(R.layout.settings_activity);

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });

        findViewById(R.id.sharing_servers_open).setOnClickListener(view -> startActivity(new Intent(this, SharingServersActivity.class)));
        findViewById(R.id.i2p_names_open).setOnClickListener(view -> startActivity(new Intent(this, I2pNamesActivity.class)));

        czech = findViewById(R.id.czech);
        czech.setOnClickListener(v -> {
            SharedPreferencesUtils.setAppLanguage(context, "cs");
            setActiveLanguage(czech);
            changeLanguage("cs");
        });
        english = findViewById(R.id.english);
        english.setOnClickListener(v -> {
            SharedPreferencesUtils.setAppLanguage(context, "en");
            setActiveLanguage(english);
            changeLanguage("en");
        });
        spanish = findViewById(R.id.spanish);
        spanish.setOnClickListener(v -> {
            SharedPreferencesUtils.setAppLanguage(context, "es");
            setActiveLanguage(spanish);
            changeLanguage("es");
        });
        russian = findViewById(R.id.russian);
        russian.setOnClickListener(v -> {
            SharedPreferencesUtils.setAppLanguage(context, "ru");
            setActiveLanguage(russian);
            changeLanguage("ru");
        });

        screenCaptureSwitch = findViewById(R.id.screen_capture_switch);
        screenCaptureStatus = findViewById(R.id.screen_capture_status);
        screenCaptureSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (renderingScreenCapture) return;
            ScreenCapturePolicy.requestChange(this, checked);
            renderScreenCaptureSetting();
        });
        renderScreenCaptureSetting();

        torSwitch = findViewById(R.id.tor_switch);
        torSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SharedPreferencesUtils.setAppUseTor(context, isChecked);
        });
        jsSwitch = findViewById(R.id.js_switch);
        jsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SharedPreferencesUtils.setAppUseJavascript(context, isChecked);
        });
        safeBrowsingSwitch = findViewById(R.id.safe_browsing_switch);
        safeBrowsingSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, isChecked);
        });
    }


    @Override
    protected void onResume() {
        super.onResume();

        if (isSafeContext(this)) {
            final var localeCode = SharedPreferencesUtils.getAppLanguage(this);
            switch (localeCode) {
                case "cs":
                    setActiveLanguage(czech);
                    break;
                case "es":
                    setActiveLanguage(spanish);
                    break;
                case "ru":
                    setActiveLanguage(russian);
                    break;
                case "en":
                default:
                    setActiveLanguage(english);

            }

            torSwitch.setChecked(SharedPreferencesUtils.isAppUseTor(this));
            jsSwitch.setChecked(SharedPreferencesUtils.isAppUseJavascript(this));
            safeBrowsingSwitch.setChecked(SharedPreferencesUtils.isAppUseSafeBrowsing(this));
            renderScreenCaptureSetting();
        }
    }

    @Override
    public void renderScreenCaptureSetting() {
        if (screenCaptureSwitch == null || !isSafeContext(this)) return;
        renderingScreenCapture = true;
        try {
            screenCaptureSwitch.setChecked(SharedPreferencesUtils.isAppProtectScreenContent(this));
            screenCaptureSwitch.setEnabled(!ScreenCapturePolicy.isPending());
        } finally { renderingScreenCapture = false; }
        final int message = ScreenCapturePolicy.isPending() ? R.string.screen_capture_saving
                : ScreenCapturePolicy.didSaveFail() ? R.string.screen_capture_save_failed
                : SharedPreferencesUtils.didScreenCaptureLoadFail(this) ? R.string.screen_capture_load_failed : 0;
        screenCaptureStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) screenCaptureStatus.setText(message);
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }

    private void setActiveLanguage(final View activeView) {
        final var defaultBackground = getDrawable(R.drawable.background_rounded_violet);
        czech.setBackground(defaultBackground);
        english.setBackground(defaultBackground);
        spanish.setBackground(defaultBackground);
        russian.setBackground(defaultBackground);

        activeView.setBackground(getDrawable(R.drawable.background_rounded_violet_pushed));
    }

    private void changeLanguage(final String languageCode) {
        SharedPreferencesUtils.setAppLanguage(context, languageCode);
        updateBaseContextLocale(context);
        var intent = new Intent(this, SettingsActivity.class);
        intent.putExtra("reloadLocale", true);
        startActivity(intent);
        finish();
    }
}
