package crypto.crab.app.purl.ui.preprocess;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ParseURLUtils.parseURLWithParams;
import static crypto.crab.app.purl.utils.ParseURLUtils.rebuildURL;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;


public class ClipboardActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);

        final var intent = getIntent();
        if (intent != null && Intent.ACTION_PROCESS_TEXT.equals(intent.getAction()) && intent.hasExtra(Intent.EXTRA_PROCESS_TEXT)) {
            final var urlToProcess = intent.getStringExtra(Intent.EXTRA_PROCESS_TEXT);
            processFastClean(urlToProcess);
            return;
        }
    }

    protected void processFastClean(final String extraText) {
        if (extraText == null || extraText.isEmpty()) {
            Toast.makeText(this, R.string.no_url_found, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        if (!(extraText.startsWith("http://") || extraText.startsWith("https://"))) {
            Toast.makeText(this, R.string.not_valid_url, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        final var processedURL = parseURLWithParams(extraText);
        if (processedURL.baseUrl == null || processedURL.baseUrl.isEmpty()) {
            Toast.makeText(this, R.string.no_url_found, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        final var resultUrl = rebuildURL(processedURL);
        final var clipData = ClipData.newPlainText("text", resultUrl);
        final var clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboardManager.setPrimaryClip(clipData);

        Toast.makeText(this, SharedPreferencesUtils.isAppProtectScreenContent(this)
                ? getString(R.string.url_copied_private) : resultUrl, Toast.LENGTH_SHORT).show();
        finish();
    }

}
