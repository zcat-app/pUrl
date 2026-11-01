package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableString;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * Cycle 6 reproduction of B1 (selection granularity) on the host's real Minikin layout. These tests DOCUMENT the open conflict (see
 * decision-needed.md): they assert what the production owner and the measured alternatives actually do, and they do not claim a contract the
 * platform cannot give. Nothing here is a device observation (no handle drag or IME was run).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle6SelectionProbeHostTest {
    private static Application app() { return ApplicationProvider.getApplicationContext(); }

    private static void lay(TextView view, int dp) {
        final int w = Math.round(dp * view.getResources().getDisplayMetrics().density);
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
    }

    private static TextView plain(CharSequence text, int dp) {
        final TextView view = new TextView(app());
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextDirection(View.TEXT_DIRECTION_LTR);
        view.setTextIsSelectable(true);
        view.setText(text, TextView.BufferType.SPANNABLE);
        lay(view, dp);
        return view;
    }

    private static ViewerUrlTextView owner(String value, boolean zorro, int dp) {
        final ViewerUrlTextView view = new ViewerUrlTextView(app());
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextIsSelectable(true);
        view.setSkinForTest(zorro);
        view.setText(value);
        view.unbounded();
        lay(view, dp);
        return view;
    }

    /** Cursor stops reachable by touch (every x on the line) and by keyboard (Layout.getOffsetToRightOf from 0). */
    private static String stops(TextView view, int line) {
        final Layout layout = view.getLayout();
        final TreeSet<Integer> touch = new TreeSet<>(), keys = new TreeSet<>();
        for (float x = 0; x <= layout.getLineWidth(line) + 4; x += 0.5f) touch.add(layout.getOffsetForHorizontal(line, x));
        for (int offset = layout.getLineStart(line), guard = 0; guard < 4000 && offset < layout.getLineEnd(line); guard++) {
            keys.add(offset);
            final int next = layout.getOffsetToRightOf(offset);
            if (next <= offset) break;
            offset = next;
        }
        return "touch" + touch + " keyboard" + keys;
    }

    private static RectF highlight(TextView view, int from, int to) {
        final Path path = new Path();
        view.getLayout().getSelectionPath(from, to, path);
        final RectF bounds = new RectF();
        path.computeBounds(bounds, true);
        return bounds;
    }

    @Test public void documentsWhichCharacterBoundariesTouchAndKeyboardReachOnTheProductionOwnerVersusPlainText() {
        final String[] values = {"http://stats.i2p/cgi-bin/x", "https://a.example/?id=abc&x=1"};
        for (String value : values) {
            final TextView plain = plain(value, 600);
            final ViewerUrlTextView owned = owner(value, true, 600);
            System.out.println("B1-PROBE value " + value);
            System.out.println("B1-PROBE   plain  : " + stops(plain, 0));
            System.out.println("B1-PROBE   owner  : " + stops(owned, 0) + " unitSpans=" + owned.unitSpans());
            final int a = value.indexOf("stats") >= 0 ? value.indexOf("stats") : value.indexOf("abc"), b = value.indexOf("stats") >= 0 ? value.indexOf("i2p") + 3 : value.indexOf("abc") + 3;
            final RectF p = highlight(plain, a, b), o = highlight(owned, a, b);
            System.out.println("B1-PROBE   selecting \"" + value.substring(a, b) + "\" highlight plain x[" + p.left + "," + p.right + "] owner x[" + o.left + "," + o.right + "]"
                    + " owner glyph extent of selected chars only = " + (p.right - p.left));
            // exactness that holds: the characters, the programmatic highlight and the copy
            assertEquals(p.left, o.left, 0.5f);
            assertEquals(p.right, o.right, 0.5f);
            // the limitation (OPEN, decision-needed): touch and keyboard stops are a strict subset of the character boundaries
            final java.util.Set<Integer> plainStops = stopSet(plain, 0), ownerStops = stopSet(owned, 0);
            assertTrue("every owner stop is a character boundary", plainStops.containsAll(ownerStops));
            assertTrue("the owner offers strictly fewer stops than plain text (" + ownerStops + " vs " + plainStops.size() + " offsets)", ownerStops.size() < plainStops.size() / 2);
            final int separator = value.indexOf("stats") >= 0 ? value.indexOf("stats") + "stats.i2p".length() : value.indexOf("abc") + 3;
            assertTrue("plain text can stop right after the value (offset " + separator + ")", plainStops.contains(separator));
            assertFalse("the owner cannot stop right after the value without the trailing separator (offset " + separator + ")", ownerStops.contains(separator));
        }
    }

    private static java.util.Set<Integer> stopSet(TextView view, int line) {
        final Layout layout = view.getLayout();
        final TreeSet<Integer> stops = new TreeSet<>();
        for (float x = 0; x <= layout.getLineWidth(line) + 4; x += 0.5f) stops.add(layout.getOffsetForHorizontal(line, x));
        for (int offset = layout.getLineStart(line), guard = 0; guard < 4000 && offset < layout.getLineEnd(line); guard++) {
            stops.add(offset);
            final int next = layout.getOffsetToRightOf(offset);
            if (next <= offset) break;
            offset = next;
        }
        return stops;
    }

    /** Alternative A for the record: label text stays plain and only each permitted delimiter is a one-character object. */
    @Test public void documentsThatDelimiterOnlyObjectsKeepEveryBoundaryButLetLinesStartWithADelimiter() {
        final String value = "https://sub.example.invalid/some-path_name/file.html?utm_source=abc&utm_medium=x&id=12345#frag-ment";
        final var plan = ViewerUrlBreaks.plan(value, true, ViewerUrlBreaks.Kind.URL, false);
        final List<Integer> delimiters = new ArrayList<>();
        for (int u = 0; u < plan.units(); u++) if (plan.ends[u] < value.length()) delimiters.add(plan.ends[u] - 1);
        int startsWithDelimiter = 0, midLabel = 0, lines = 0;
        final TreeSet<String> samples = new TreeSet<>();
        for (int dp = 100; dp <= 420; dp += 4) {
            final SpannableString text = new SpannableString(value);
            for (int at : delimiters) text.setSpan(new ViewerUrlBreaks.Unit(), at, at + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            final TextView view = plain(text, dp);
            final Layout layout = view.getLayout();
            for (int line = 1; line < layout.getLineCount(); line++) {
                lines++;
                final int s = layout.getLineStart(line);
                if (!Character.isLetterOrDigit(value.charAt(s))) { startsWithDelimiter++; if (samples.size() < 6) samples.add("line starts \"" + value.substring(s, Math.min(value.length(), s + 8)) + "\" at " + dp + "dp"); }
                if (Character.isLetterOrDigit(value.charAt(s)) && Character.isLetterOrDigit(value.charAt(s - 1))) midLabel++;
            }
        }
        System.out.println("B1-PROBE alternative A (delimiter-only objects): wrapped lines " + lines + ", start with a delimiter " + startsWithDelimiter + ", break inside a label " + midLabel + " " + samples);
        // plain platform wrapping for comparison
        int plainDelimiterStarts = 0, plainMid = 0, plainLines = 0;
        for (int dp = 100; dp <= 420; dp += 4) {
            final TextView view = plain(value, dp);
            final Layout layout = view.getLayout();
            for (int line = 1; line < layout.getLineCount(); line++) {
                plainLines++;
                final int s = layout.getLineStart(line);
                if (!Character.isLetterOrDigit(value.charAt(s))) plainDelimiterStarts++;
                if (Character.isLetterOrDigit(value.charAt(s)) && Character.isLetterOrDigit(value.charAt(s - 1))) plainMid++;
            }
        }
        System.out.println("B1-PROBE plain platform wrap: wrapped lines " + plainLines + ", start with a delimiter " + plainDelimiterStarts + ", inside a label " + plainMid);
        assertTrue("alternative A lets lines START with a delimiter (design: never before a delimiter): " + startsWithDelimiter + " of " + lines, startsWithDelimiter > 0);
        assertEquals("alternative A never breaks inside a label", 0, midLabel);
        // and it keeps every character stop (one-character objects have an edge on each side)
        final SpannableString text = new SpannableString(value);
        for (int at : delimiters) text.setSpan(new ViewerUrlBreaks.Unit(), at, at + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        final TextView alt = plain(text, 4000);
        assertEquals("alternative A keeps every character stop", stopSet(plain(value, 4000), 0), stopSet(alt, 0));
    }
}
