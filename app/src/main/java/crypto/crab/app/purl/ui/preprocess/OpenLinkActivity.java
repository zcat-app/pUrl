package crypto.crab.app.purl.ui.preprocess;

import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;
import static crypto.crab.app.purl.utils.ParseURLUtils.parseURLWithParams;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.PurlActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.url.UrlWithParams;


public class OpenLinkActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final var intent = getIntent();
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            final Uri data = intent.getData();

            if (data != null) {
                final String url = data.toString();
                if (isWhitelist(url)) {
                    openWebView(url);
                }
                else {
                    openPurl(url);
                }
                return;
            }
        }

        Toast.makeText(this, R.string.no_url_found, Toast.LENGTH_SHORT).show();
        finish();
    }

    private boolean isWhitelist(final String url) {
        //ToDo: test against stored patterns

        return false;
    }

    private void openPurl(final String urlToProcess) {
        final var processIntent = new Intent(this, PurlActivity.class);
        processIntent.putExtra(URL_TO_PROCESS, urlToProcess);
        startActivity(processIntent);
        finish();
    }

    private void openWebView(final String urlToProcess) {
        var intent = new Intent(this, WebActivity.class);
        intent.putExtra(URL_TO_LOAD_IN_WEBVIEW, urlToProcess);
        startActivity(intent);
    }

    protected void fastClean(final String extraText) {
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
