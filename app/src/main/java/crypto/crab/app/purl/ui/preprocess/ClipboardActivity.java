package crypto.crab.app.purl.ui.preprocess;

import android.content.Intent;
import android.widget.Toast;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.TextEntryActivity;

public class ClipboardActivity extends TextEntryActivity {
    @Override protected String expectedAction() {
        return Intent.ACTION_PROCESS_TEXT;
    }

    @Override protected void processText(String text) {
        final var resultUrl = quickClean(text);
        if (resultUrl == null) {
            Toast.makeText(this, R.string.not_valid_url, Toast.LENGTH_SHORT).show();
            return;
        }

        crypto.crab.app.purl.utils.LinkCopy.copy(this, resultUrl);
    }
}
