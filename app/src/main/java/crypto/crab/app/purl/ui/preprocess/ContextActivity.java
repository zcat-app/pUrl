package crypto.crab.app.purl.ui.preprocess;

import android.content.Intent;

import crypto.crab.app.purl.ui.TextEntryActivity;

public class ContextActivity extends TextEntryActivity {
    @Override protected String expectedAction() {
        return Intent.ACTION_PROCESS_TEXT;
    }
}
