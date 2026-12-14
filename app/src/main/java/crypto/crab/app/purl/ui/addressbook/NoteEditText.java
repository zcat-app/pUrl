package crypto.crab.app.purl.ui.addressbook;

import android.content.Context;
import android.util.AttributeSet;

import crypto.crab.app.purl.model.BookmarkSavePolicy;
import crypto.crab.app.purl.model.BookmarkSavePolicy.Status;

public final class NoteEditText extends GuardedEditText {
    public NoteEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override Status evaluate(int first, int last, CharSequence source, int start, int end) {
        return BookmarkSavePolicy.noteEdit(getText(), first, last, source, start, end);
    }

    @Override long clipUnits() {
        return Math.max(BookmarkSavePolicy.MAX_NOTE, 3L * length());
    }

    void loadNote(String exact) {
        replay = true;
        try { setText(exact); }
        finally { replay = false; }
    }
}
