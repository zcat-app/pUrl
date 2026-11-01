package crypto.crab.app.purl.ui;

import android.graphics.Rect;
import android.view.View;
import java.util.ArrayList;
import crypto.crab.app.purl.R;
import static org.junit.Assert.*;

/** Shared host/device fixture. Reaches logical rows through production keyboard navigation and
 * asks the existing ScrollView to reveal them. Never treats attached-child ordinals as occurrences.
 * It does not synthesize a key press or replace the device tests' real input/idle/hit assertions. */
public final class CleaningTestRows {
    private CleaningTestRows() { }

    /** Passive lookup: an unvisited occurrence is absent, not implicitly prepared. */
    public static View existing(PurlActivity activity, int index) {
        CleaningRowsLayout rows = activity.findViewById(R.id.dynamicLayout);
        View row = rows.rowAt(index);
        if (row != null) assertEquals("exact occurrence identity", index, row.getTag(R.id.cleaning_occurrence_index));
        return row;
    }

    /** Explicit fixture preparation using native navigation; never call from an observation callback. */
    public static View prepare(PurlActivity activity, int index) {
        CleaningRowsLayout rows = activity.findViewById(R.id.dynamicLayout);
        assertTrue("admitted occurrence " + index, index >= 0 && index < rows.itemCount());
        if (rows.rowAt(index) == null) {
            // The same entry path FocusFinder uses when the header fills the viewport.
            rows.addFocusables(new ArrayList<>(), View.FOCUS_FORWARD, View.FOCUSABLES_ALL);
            for (int next = 1; next <= index; next++) {
                if (rows.rowAt(next) != null) continue;
                View previous = rows.rowAt(next - 1);
                assertNotNull("previous logical row", previous);
                var controls = new ArrayList<View>();
                previous.addFocusables(controls, View.FOCUS_FORWARD, View.FOCUSABLES_ALL);
                assertFalse("row has keyboard controls", controls.isEmpty());
                View reached = controls.get(controls.size() - 1).focusSearch(View.FOCUS_FORWARD);
                assertNotNull("next logical row created", rows.rowAt(next));
                assertTrue("native focus search reached next occurrence", belongs(rows.rowAt(next), reached));
            }
        }
        View row = rows.rowAt(index);
        assertEquals("exact occurrence identity", index, row.getTag(R.id.cleaning_occurrence_index));
        return row;
    }

    /** Explicit navigation, separate from passive existing() lookup. */
    public static View reveal(PurlActivity activity, int index) {
        View row = prepare(activity, index);
        row.requestRectangleOnScreen(new Rect(0, 0, row.getWidth(), Math.min(row.getHeight(), 1)), true);
        return row;
    }

    /** Visit every occurrence, preserving the old assertions' full-row coverage rather than merely counting model records. */
    public static ArrayList<View> all(PurlActivity activity) {
        CleaningRowsLayout rows = activity.findViewById(R.id.dynamicLayout);
        var result = new ArrayList<View>();
        final android.widget.ScrollView scroll = activity.findViewById(R.id.cleaning_scroll);
        final int previous = scroll.getScrollY();
        for (int index = 0; index < rows.itemCount(); index++) result.add(reveal(activity, index));
        // Full-content inspection must not turn the following viewport screenshot into a bottom-of-list screenshot.
        scroll.scrollTo(0, previous);
        return result;
    }

    public static int childCountAfterTraversal(PurlActivity activity) {
        all(activity);
        return ((CleaningRowsLayout) activity.findViewById(R.id.dynamicLayout)).getChildCount();
    }

    private static boolean belongs(View root, View child) {
        for (View view = child; view != null; view = view.getParent() instanceof View parent ? parent : null)
            if (view == root) return true;
        return false;
    }
}
