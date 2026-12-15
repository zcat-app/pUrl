package crypto.crab.app.purl.ui.addressbook;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Selection;
import android.text.style.SuggestionSpan;
import android.util.AttributeSet;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.TextAttribute;

import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;

import com.google.android.material.textfield.TextInputEditText;

import crypto.crab.app.purl.model.BookmarkSavePolicy.Status;

/** Keep rejected edits out of Android layout, undo history and IME span mutation. */
public abstract class GuardedEditText extends TextInputEditText {
    interface RefusalListener {
        void onRefusal(Status status, boolean clipboard);
    }
    RefusalListener onRefusal;
    boolean replay;
    abstract Status evaluate(int first, int last, CharSequence source, int start, int end);
    abstract long clipUnits();
    private int dragStart, dragEnd;

    public GuardedEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
        setSaveEnabled(false); // Detail restores the complete draft and selection explicitly.
        setEditableFactory(new Editable.Factory() {
            @Override public Editable newEditable(CharSequence source) {
                return new GuardedBuffer(source);
            }
        });
        ViewCompat.setOnReceiveContentListener(this, new String[]{"text/*"}, (view, payload) -> {
            if (payload.getSource() == ContentInfoCompat.SOURCE_INPUT_METHOD) return payload;
            paste(payload.getClip(), payload.getSource());
            return null;
        });
    }

    private boolean admit(int first, int last, CharSequence source, int start, int end) {
        return admit(first, last, source, start, end, false);
    }

    private boolean admit(int first, int last, CharSequence source, int start, int end, boolean clipboard) {
        if (replay || onRefusal == null) return true;
        final var status = evaluate(first, last, source, start, end);
        if (status == Status.FITS) return true;
        onRefusal.onRefusal(status, clipboard);
        return false;
    }

    private final class GuardedBuffer extends SpannableStringBuilder {
        GuardedBuffer(CharSequence source) { super(source); }
        @Override public SpannableStringBuilder replace(int first, int last, CharSequence source,
                                                       int start, int end) {
            refused = null;
            restoring = false;
            if (admit(first, last, source, start, end))
                return super.replace(first, last, source, start, end);

            // Editor.replaceWithSuggestion assumes replace succeeded. It immediately
            // reinstalls the enclosing spans with the proposed delta, then moves
            // both selection markers. Neither range belongs to the unchanged text.
            for (var span : getSpans(first, last, SuggestionSpan.class)) {
                if (getSpanStart(span) == first && getSpanEnd(span) == last) {
                    var rejected = new Rejected(first, last, first + end - start);
                    refused = rejected;
                    GuardedEditText.this.post(() -> {
                        if (refused == rejected) refused = null;
                    });
                    break;
                }
            }
            return this;
        }

        private record Rejected(int first, int last, int cursor) {}
        private Rejected refused;
        private boolean restoring;

        @Override public void setSpan(Object span, int start, int end, int flags) {
            var rejected = refused;
            if (rejected != null) {
                if (span instanceof SuggestionSpan && start <= rejected.first()
                        && getSpanStart(span) == start && getSpanEnd(span) >= rejected.last()
                        && end == getSpanEnd(span) + rejected.cursor() - rejected.last()) {
                    restoring = true;
                    return;
                }
                if (restoring && start == rejected.cursor() && end == start) {
                    if (span == Selection.SELECTION_START) return;
                    if (span == Selection.SELECTION_END) {
                        refused = null;
                        return;
                    }
                }
            }
            super.setSpan(span, start, end, flags);
        }
    }

    @Override public void setText(CharSequence text, BufferType type) {
        if (onRefusal != null && text != null && !admit(0, length(), text, 0, text.length())) return;
        super.setText(text, type);
    }

    private boolean accessibilityPaste;

    @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
        // Preserve TextView's focus and canPaste checks. Its synchronous menu
        // callback must report insertion success for this action only.
        if (action == AccessibilityNodeInfo.ACTION_PASTE) {
            final boolean previous = accessibilityPaste;
            accessibilityPaste = true;
            try { return super.performAccessibilityAction(action, arguments); }
            finally { accessibilityPaste = previous; }
        }
        // TextView assumes its void setter succeeded and moves the cursor unconditionally.
        if (action == AccessibilityNodeInfo.ACTION_SET_TEXT && arguments != null) {
            var text = arguments.getCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE);
            if (text != null && !admit(0, length(), text, 0, text.length())) return false;
        }
        return super.performAccessibilityAction(action, arguments);
    }

    @Override public boolean onTextContextMenuItem(int id) {
        if (id == android.R.id.paste || id == android.R.id.pasteAsPlainText) {
            final var clipboard = getContext().getSystemService(ClipboardManager.class);
            final boolean inserted = clipboard != null
                    && paste(clipboard.getPrimaryClip(), ContentInfoCompat.SOURCE_CLIPBOARD);
            return inserted || !accessibilityPaste;
        }
        if (id != android.R.id.undo && id != android.R.id.redo) return super.onTextContextMenuItem(id);
        // Native undo can restore a previously admitted legacy draft in two mutations.
        replay = true;
        try { return super.onTextContextMenuItem(id); }
        finally { replay = false; }
    }

    @Override public boolean onDragEvent(android.view.DragEvent event) {
        if (event.getAction() == android.view.DragEvent.ACTION_DRAG_STARTED) {
            dragStart = getSelectionStart();
            dragEnd = getSelectionEnd();
        } else if (event.getAction() == android.view.DragEvent.ACTION_DROP) {
            // Android can delete a local source after attempting insertion. Preflight
            // the complete insertion before delegating the drop or moving the caret.
            final var joined = readClip(event.getClipData(), false);
            if (joined == null || !admit(length(), length(), joined, 0, joined.length())) {
                if (Math.min(dragStart, dragEnd) >= 0 && Math.max(dragStart, dragEnd) <= length())
                    setSelection(dragStart, dragEnd);
                return false;
            }
        }
        return super.onDragEvent(event);
    }

    private boolean paste(ClipData clip, int source) {
        final boolean whole = source == ContentInfoCompat.SOURCE_AUTOFILL;
        final boolean clipboard = source == ContentInfoCompat.SOURCE_CLIPBOARD;
        final var joined = readClip(clip, clipboard);
        if (joined == null) return false;
        final int first = whole ? 0 : Math.max(0, Math.min(getSelectionStart(), getSelectionEnd()));
        final int last = whole ? length() : Math.max(0, Math.max(getSelectionStart(), getSelectionEnd()));
        if (!admit(first, last, joined, 0, joined.length(), clipboard)) return false;
        getText().replace(first, last, joined);
        setSelection(first + joined.length());
        return true;
    }

    private CharSequence readClip(ClipData clip, boolean clipboard) {
        if (clip == null || clip.getItemCount() == 0) return null;
        final var joined = new StringBuilder();
        for (int i = 0; i < clip.getItemCount(); i++) {
            final var item = clip.getItemAt(i);
            CharSequence part = item.getText();
            if (part == null && item.getUri() != null) part = item.getUri().toString();
            if (part == null) return null;
            if ((long) joined.length() + part.length() + (i == 0 ? 0 : 1)
                    > clipUnits()) {
                onRefusal.onRefusal(Status.TOO_LONG, clipboard);
                return null;
            }
            if (i != 0) joined.append('\n');
            joined.append(part);
        }
        return joined.length() == 0 ? null : joined;
    }

    /** BaseInputConnection removes composing spans and moves selection before Editable.replace. */
    private boolean admitIme(CharSequence text) {
        final var draft = getText();
        int a = BaseInputConnection.getComposingSpanStart(draft);
        int b = BaseInputConnection.getComposingSpanEnd(draft);
        if (a < 0 || b < 0) {
            a = Math.max(0, getSelectionStart());
            b = Math.max(0, getSelectionEnd());
        }
        return admit(Math.min(a,b), Math.max(a,b), text, 0, text.length());
    }

    private record Deletion(int before, int after) {}

    private Deletion checkedDeletion(int before, int after) {
        // BaseInputConnection offsets the second deletion by the presumed size of
        // the first. Check both ranges in the original buffer before either runs.
        final var draft = getText();
        int left = Math.min(getSelectionStart(), getSelectionEnd());
        int right = Math.max(getSelectionStart(), getSelectionEnd());
        if (left < 0) return null;
        int a = BaseInputConnection.getComposingSpanStart(draft);
        int b = BaseInputConnection.getComposingSpanEnd(draft);
        if (a >= 0 && b >= 0) {
            left = Math.min(left, Math.min(a, b));
            right = Math.max(right, Math.max(a, b));
        }
        // Delegate these same bounds. Android adds after to the shifted right
        // index before clamping, so the original length could overflow there.
        before = Math.min(Math.max(0, before), left);
        after = Math.min(Math.max(0, after), draft.length() - right);
        if (before > 0 && !admit(left - before, left, "", 0, 0)) return null;
        if (after > 0 && !admit(right, right + after, "", 0, 0)) return null;
        return new Deletion(before, after);
    }

    @Override public InputConnection onCreateInputConnection(EditorInfo info) {
        final var delegate = super.onCreateInputConnection(info);
        if (delegate == null) return null;
        return new InputConnectionWrapper(delegate, false) {
            @Override public boolean deleteSurroundingText(int before, int after) {
                final var deletion = checkedDeletion(before, after);
                return deletion != null && super.deleteSurroundingText(deletion.before(), deletion.after());
            }
            @Override public boolean commitText(CharSequence text, int cursor) {
                return admitIme(text) && super.commitText(text, cursor);
            }
            @Override public boolean setComposingText(CharSequence text, int cursor) {
                return admitIme(text) && super.setComposingText(text, cursor);
            }
            @androidx.annotation.RequiresApi(33)
            @Override public boolean commitText(CharSequence text, int cursor, TextAttribute attributes) {
                return admitIme(text) && super.commitText(text, cursor, attributes);
            }
            @androidx.annotation.RequiresApi(33)
            @Override public boolean setComposingText(CharSequence text, int cursor, TextAttribute attributes) {
                return admitIme(text) && super.setComposingText(text, cursor, attributes);
            }
            @androidx.annotation.RequiresApi(34)
            @Override public boolean replaceText(int start, int end, CharSequence text, int cursor,
                                                 TextAttribute attributes) {
                if (start < 0 || end < 0 || start > length() || end > length()) return false;
                return admit(Math.min(start,end), Math.max(start,end), text, 0, text.length())
                        && super.replaceText(start, end, text, cursor, attributes);
            }
        };
    }
}
