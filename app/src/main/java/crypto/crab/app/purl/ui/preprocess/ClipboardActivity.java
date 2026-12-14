package crypto.crab.app.purl.ui.preprocess;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.TextEntryActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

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

        final var clipData = ClipData.newPlainText("text", resultUrl);
        final var clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboardManager.setPrimaryClip(clipData);

        Toast.makeText(this, SharedPreferencesUtils.isAppProtectScreenContent(this)
                ? getString(R.string.url_copied_private) : resultUrl, Toast.LENGTH_SHORT).show();
    }
}
