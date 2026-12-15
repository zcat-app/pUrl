package crypto.crab.app.purl.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.SpannableStringBuilder;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.DragEvent;
import android.widget.TextView;

import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;

import com.google.android.material.textfield.TextInputEditText;

import crypto.crab.app.purl.R;

/** Material URL editor with whole-operation admission and explicit draft state. */
public class UrlDraftEditText extends TextInputEditText {
    private static final int WRAP_UNITS = 4096;
    private boolean installed;
    private boolean replay;
    private int refusal;
    private int dragStart, dragEnd;

    public UrlDraftEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
        // Each Activity saves its own URL and selection. The framework would also parcel the
        // editor's undo stack, including both sides of every large replacement.
        setSaveEnabled(false);
        setEditableFactory(new Editable.Factory() {
            @Override public Editable newEditable(CharSequence source) {
                return new UrlBuffer(source);
            }
        });
        // Replace Android's truncating single-line filter. setText can filter against an empty
        // destination, including when the existing draft is non-empty.
        final InputFilter filter = (source, start, end, dest, first, last) -> {
            if (admit(dest.length() - (last - first), end - start)) return null;
            return dest == getText() ? dest.subSequence(first, last) : getText().toString();
        };
        setFilters(new InputFilter[]{filter});
        setHorizontallyScrolling(length() > WRAP_UNITS);
        addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {
                // A wrapped editor breaks the entire paragraph even when few lines are visible.
                setHorizontallyScrolling(text.length() - count + after > WRAP_UNITS);
            }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable text) { if (refusal != 0) showRefusal(0); }
        });
        ViewCompat.setOnReceiveContentListener(this, new String[]{"text/*"}, (view, payload) -> {
            if (payload.getSource() == ContentInfoCompat.SOURCE_INPUT_METHOD) return payload;
            final boolean plain = (payload.getFlags() & ContentInfoCompat.FLAG_CONVERT_TO_PLAIN_TEXT) != 0;
            final boolean autofill = payload.getSource() == ContentInfoCompat.SOURCE_AUTOFILL;
            paste(payload.getClip(), plain, autofill);
            return null;
        });
        installed = true;
    }

    private boolean admit(int retained, int inserted) {
        if (replay || HomeDraftLimit.fits(retained, inserted)) return true;
        showRefusal(R.string.home_too_long);
        return false;
    }

    // Returning the original selection from InputFilter alone still records a new undo step.
    // Reject before the framework's UndoInputFilter, span changes and route watchers.
    private final class UrlBuffer extends SpannableStringBuilder {
        UrlBuffer(CharSequence source) { super(source); }

        @Override public SpannableStringBuilder replace(int first, int last, CharSequence source,
                                                       int start, int end) {
            if (!admit(length() - (last - first), end - start)) return this;
            return super.replace(first, last, source, start, end);
        }
    }

    @Override public void setText(CharSequence text, BufferType type) {
        if (installed && text != null && !admit(0, text.length())) return;
        super.setText(text, type);
    }

    /** Existing identities are data even above the interactive limit. */
    public void loadBookmark(String exact) {
        replay = true;
        try {
            setText(exact);
        } finally {
            replay = false;
        }
    }

    @Override public boolean onTextContextMenuItem(int id) {
        if (id == android.R.id.paste || id == android.R.id.pasteAsPlainText) {
            pasteFromClipboard(id == android.R.id.pasteAsPlainText, false);
            return true;
        }
        if (id != android.R.id.undo && id != android.R.id.redo) return super.onTextContextMenuItem(id);
        // Native history replays a replacement as deletion followed by insertion. Both halves
        // belong to a previously admitted edit, including restoration of a longer legacy URL.
        replay = true;
        try {
            return super.onTextContextMenuItem(id);
        } finally {
            replay = false;
        }
    }

    /** Only explicit Paste may read the clipboard. The Home button replaces the whole draft. */
    void pasteFromClipboard(boolean plain, boolean whole) {
        final ClipData clip;
        try {
            final var clipboard = getContext().getSystemService(ClipboardManager.class);
            clip = clipboard == null ? null : clipboard.getPrimaryClip();
        } catch (RuntimeException unavailable) {
            showRefusal(R.string.url_edit_unavailable);
            return;
        }
        if (clip == null) showRefusal(R.string.home_clip_empty);
        else paste(clip, plain, whole);
    }

    private void paste(ClipData clip, boolean plain, boolean whole) {
        final int first = whole ? 0 : Math.max(0, Math.min(getSelectionStart(), getSelectionEnd()));
        final int last = whole ? length() : Math.max(0, Math.max(getSelectionStart(), getSelectionEnd()));
        final var joined = readClip(clip, plain, length() - (last - first));
        if (joined == null) return;
        if (getId() == R.id.home_field && first == 0 && last == length() && CleaningInput.blank(joined)) {
            showRefusal(R.string.home_clip_empty);
            return;
        }
        if (whole) {
            setText(joined);
        } else {
            getText().replace(first, last, joined);
            setSelection(first + joined.length());
        }
    }

    // Never coerce an item. Android can open a provider on the UI thread or serialize an
    // intent. Keep explicit text first and preserve the original spelling of web URIs.
    private static CharSequence literal(ClipData.Item item) {
        if (item.getText() != null) return item.getText();
        final var uri = item.getUri();
        if (uri == null || item.getIntent() != null) return null;
        final String scheme = uri.getScheme();
        return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)
                ? uri.toString() : null;
    }

    private CharSequence readClip(ClipData clip, boolean plain, int retained) {
        final var joined = new SpannableStringBuilder();
        final int count = clip == null ? 0 : clip.getItemCount();
        boolean hasContent = false;
        for (int i = 0; i < count; i++) {
            final CharSequence part = literal(clip.getItemAt(i));
            if (part == null) {
                showRefusal(R.string.url_edit_unsupported);
                return null;
            }
            if (i != 0) {
                if (!admit(retained + joined.length(), 1)) return null;
                joined.append('\n');
            }
            if (!admit(retained + joined.length(), part.length())) return null;
            hasContent |= part.length() != 0;
            joined.append(plain ? part.toString() : part);
        }
        if (hasContent) return joined;
        showRefusal(R.string.url_edit_unsupported);
        return null;
    }

    void showRefusal(int reason) {
        final android.view.View row = getRootView().findViewById(R.id.url_edit_message);
        if (row == null || refusal == reason) return;
        refusal = reason;
        if (reason == 0) { row.setVisibility(GONE); return; }
        final TextView label = row.findViewById(R.id.url_edit_refusal);
        label.setText(reason == R.string.home_too_long
                ? getResources().getString(reason, String.format(java.util.Locale.getDefault(), "%,d", HomeDraftLimit.MAX_UNITS))
                : getResources().getString(reason));
        row.findViewById(R.id.url_edit_dismiss).setOnClickListener(v -> showRefusal(0));
        row.setVisibility(VISIBLE);
        row.post(() -> {
            if (row.isShown()) row.requestRectangleOnScreen(new android.graphics.Rect(0,0,row.getWidth(),row.getHeight()));
        });
    }

    @Override public boolean onDragEvent(DragEvent event) {
        if (event.getAction() == DragEvent.ACTION_DRAG_STARTED) {
            dragStart = getSelectionStart();
            dragEnd = getSelectionEnd();
        } else if (event.getAction() == DragEvent.ACTION_DROP) {
            // Editor inserts before deleting a local source unconditionally. Only delegate a
            // single literal insertion that fits while the source is still present.
            final var clip = event.getClipData();
            final var text = clip != null && clip.getItemCount() == 1 ? clip.getItemAt(0).getText() : null;
            // External drops insert at the pointer. Reject the entire clip before the
            // framework moves the caret or requests permissions for a provider URI.
            if (event.getLocalState() != null && (text == null || text.length() == 0))
                showRefusal(R.string.url_edit_unsupported);
            final boolean refused = event.getLocalState() == null
                    ? readClip(clip, true, length()) == null
                    : text == null || text.length() == 0 || !admit(length(), text.length());
            if (refused) {
                if (dragStart >= 0 && dragEnd >= 0 && Math.max(dragStart, dragEnd) <= length())
                    setSelection(dragStart, dragEnd);
                return false;
            }
        }
        return super.onDragEvent(event);
    }

    public void saveDraft(Bundle state, String key) {
        state.putInt(key + ".refusal", refusal);
        state.putString(key, getText().toString());
        state.putInt(key + ".start", getSelectionStart());
        state.putInt(key + ".end", getSelectionEnd());
    }

    public void restoreDraft(Bundle state, String key) {
        if (state == null || !state.containsKey(key)) return;
        loadBookmark(state.getString(key, ""));
        showRefusal(state.getInt(key + ".refusal"));
        final int start = state.getInt(key + ".start", -1);
        final int end = state.getInt(key + ".end", -1);
        if (start >= 0 && end >= 0 && Math.max(start, end) <= length()) setSelection(start, end);
    }
}
