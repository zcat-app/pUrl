package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.MotionEvent;

import com.google.android.material.textfield.TextInputEditText;

/** Keeps a submitted validation message visible while the editor settles its end caret. */
public final class VisitLinkEditText extends TextInputEditText {
    private boolean feedbackHasPriority;
    private boolean bringingCaretIntoView;

    public VisitLinkEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void prioritizeValidationFeedback(boolean visible) {
        feedbackHasPriority = visible && getSelectionStart() == length() && getSelectionEnd() == length();
    }

    @Override public boolean bringPointIntoView(int offset) {
        bringingCaretIntoView = true;
        try {
            return super.bringPointIntoView(offset);
        } finally {
            bringingCaretIntoView = false;
        }
    }

    @Override public boolean requestRectangleOnScreen(Rect rectangle, boolean immediate) {
        // TextView still scrolls its own bounded editor. Only its deferred end-caret request
        // must yield to the explicit reveal of the error in the surrounding Visit scroller.
        return !(bringingCaretIntoView && feedbackHasPriority)
                && super.requestRectangleOnScreen(rectangle, immediate);
    }

    @Override protected void onSelectionChanged(int start, int end) {
        if (start != length() || end != length()) feedbackHasPriority = false;
        super.onSelectionChanged(start, end);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) feedbackHasPriority = false;
        return super.onTouchEvent(event);
    }

    @Override protected void onFocusChanged(boolean focused, int direction, Rect previouslyFocusedRect) {
        if (!focused) feedbackHasPriority = false;
        super.onFocusChanged(focused, direction, previouslyFocusedRect);
    }
}
