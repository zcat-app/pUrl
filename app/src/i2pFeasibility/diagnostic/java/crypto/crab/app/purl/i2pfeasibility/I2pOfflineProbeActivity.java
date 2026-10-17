package crypto.crab.app.purl.i2pfeasibility;

import android.app.Activity;
import android.content.Context;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.LanguageUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import android.os.Bundle;
import android.widget.TextView;

/** Foreground host for one explicitly started non-sticky offline diagnostic service. */
public final class I2pOfflineProbeActivity extends Activity {
    @Override protected void attachBaseContext(Context base) {
        if (!"crypto.crab.app.purl.i2pfeasibility".equals(base.getPackageName()))
            throw new IllegalStateException("Diagnostic package required");
        // Plain Application skips App's default language seed. Only this separate package's preference.
        if (SharedPreferencesUtils.getAppLanguage(base) == null &&
                !SharedPreferencesUtils.setAppLanguage(base, "en"))
            throw new IllegalStateException("Diagnostic language seed failed");
        super.attachBaseContext(LanguageUtils.updateBaseContextLocale(base));
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        var label = new TextView(this);
        label.setText(R.string.p046_offline_diagnostic);
        setContentView(label);
        // No service/router startup here, including recreation.
    }
}
