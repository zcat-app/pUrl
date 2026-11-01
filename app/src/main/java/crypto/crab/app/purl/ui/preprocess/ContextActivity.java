package crypto.crab.app.purl.ui.preprocess;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.ui.PurlActivity;


public class ContextActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);

        final var intent = getIntent();
        if (intent == null || Intent.ACTION_PROCESS_TEXT.equals(intent.getAction()) && intent.hasExtra(Intent.EXTRA_PROCESS_TEXT)) {
            final var urlToProcess = intent.getStringExtra(Intent.EXTRA_PROCESS_TEXT);
            final var processIntent = new Intent(this, PurlActivity.class);
            processIntent.putExtra(URL_TO_PROCESS, urlToProcess);
            startActivity(processIntent);
            finish();
        }

    }

}
