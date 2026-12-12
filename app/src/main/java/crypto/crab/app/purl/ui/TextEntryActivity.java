package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ParseURLUtils.parseURLWithParams;
import static crypto.crab.app.purl.utils.ParseURLUtils.rebuildURL;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** One-shot Android text entry. Only the explicit Quick Clean selection may write a clip. */
public abstract class TextEntryActivity extends AppearanceActivity {
    @Override protected void attachBaseContext(Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }

    @Override protected final void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        ScreenCapturePolicy.attachActivity(this);
        final var text = plainText(getIntent(), expectedAction());
        if (text == null || text.isEmpty()) {
            Toast.makeText(this, R.string.no_url_found, Toast.LENGTH_SHORT).show();
        } else {
            processText(text);
        }
        finish();
    }

    protected abstract String expectedAction();

    @Nullable
    static String plainText(@Nullable Intent intent, String action) {
        if (intent == null || !action.equals(intent.getAction())) return null;
        final var key = Intent.ACTION_SEND.equals(action) ? Intent.EXTRA_TEXT : Intent.EXTRA_PROCESS_TEXT;
        final var text = intent.getCharSequenceExtra(key);
        return text == null ? null : text.toString();
    }

    protected void processText(String text) {
        final var editor = new Intent(this, PurlActivity.class).putExtra(URL_TO_PROCESS, text);
        if (Intent.ACTION_SEND.equals(expectedAction())) editor.setAction(Intent.ACTION_SEND);
        startActivity(editor);
    }

    @Nullable
    protected static String quickClean(String text) {
        // Validate before dropping any parameters, which could otherwise hide a trailing caption.
        if (!OpeningPresentation.forInput(text, false).supported()) return null;
        final var result = rebuildURL(parseURLWithParams(text));
        return OpeningPresentation.forInput(result, false).supported() ? result : null;
    }
}
