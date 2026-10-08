package crypto.crab.app.purl.scannerisolation;

import android.app.Activity;
import android.content.Context;
import crypto.crab.app.purl.utils.LanguageUtils;

/** Empty foreground anchor for explicit diagnostic service admission; no production UI. */
public final class ScannerIsolationActivity extends Activity {
    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(LanguageUtils.updateBaseContextLocale(base));
    }
}
