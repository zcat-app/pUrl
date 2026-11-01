package crypto.crab.app.purl.ui.preprocess;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.PurlActivity;


public class OpenLinkActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);

        final var intent = getIntent();
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            final Uri data = intent.getData();

            openPurl(data.toString());
            return;
        }

        Toast.makeText(this, R.string.no_url_found, Toast.LENGTH_SHORT).show();
        finish();
    }

    private void openPurl(final String urlToProcess) {
        final var processIntent = new Intent(this, PurlActivity.class);
        processIntent.putExtra(URL_TO_PROCESS, urlToProcess);
        startActivity(processIntent);
        finish();
    }

}
