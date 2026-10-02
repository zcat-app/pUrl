package crypto.crab.app.purl.ui.preprocess;

import static crypto.crab.app.purl.utils.ParseURLUtils.parseURLWithParams;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.url.UrlWithParams;


public class ClipboardActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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

        final var resultUrl = getString(processedURL);
        final var clipData = ClipData.newPlainText("text", resultUrl);
        final var clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboardManager.setPrimaryClip(clipData);

        Toast.makeText(this, resultUrl, Toast.LENGTH_SHORT).show();
        finish();
    }

    private static String getString(final UrlWithParams processedURL) {
        var resultUrl = processedURL.baseUrl;
        var paramCounter = 0;
        for (final var parameter : processedURL.parameters) {
            if (parameter.shouldBeAdded) {
                if (paramCounter == 0) {
                    resultUrl += "?";
                }
                if (paramCounter > 0 && parameter.key != null) {
                    resultUrl += "&";
                }
                resultUrl += parameter.key + "=" + parameter.value;
                ++paramCounter;
            }
        }
        return resultUrl;
    }

}
