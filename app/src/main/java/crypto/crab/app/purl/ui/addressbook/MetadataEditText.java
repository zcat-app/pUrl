package crypto.crab.app.purl.ui.addressbook;

import android.content.Context;
import android.util.AttributeSet;

import crypto.crab.app.purl.model.BookmarkSavePolicy;
import crypto.crab.app.purl.model.BookmarkSavePolicy.Status;

import crypto.crab.app.purl.R;

public final class MetadataEditText extends GuardedEditText {
    public MetadataEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    int limit() {
        return getId() == R.id.add_name ? BookmarkSavePolicy.MAX_NAME : BookmarkSavePolicy.MAX_TOPIC;
    }

    @Override Status evaluate(int first, int last, CharSequence source, int start, int end) {
        return BookmarkSavePolicy.metadataEdit(limit(), getText(), first, last, source, start, end);
    }

    @Override long clipUnits() {
        return 2L * limit();
    }

    static String preview(String value, int limit) {
        return BookmarkSavePolicy.oversized(value, limit)
                ? value.substring(0, value.offsetByCodePoints(0, limit - 1)) + "…" : value;
    }
}
