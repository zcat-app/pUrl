package crypto.crab.app.purl.ui.preprocess;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;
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


public class OpenLinkActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);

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

}
