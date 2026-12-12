package crypto.crab.app.purl.ui;

import android.content.Intent;

public class ShareActivity extends TextEntryActivity {
    @Override protected String expectedAction() {
        return Intent.ACTION_SEND;
    }
}
