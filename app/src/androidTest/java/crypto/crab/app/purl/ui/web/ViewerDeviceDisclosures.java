package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.graphics.Rect;
import android.icu.text.BreakIterator;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import crypto.crab.app.purl.R;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Test assertions for the active disclosure, which differs between loaded and recovery scenes. */
public final class ViewerDeviceDisclosures {
    private ViewerDeviceDisclosures() { }

    public static void assertUnsupportedScripts(Consumer<ActivityScenario.ActivityAction<WebActivity>> onActivity) {
        final var openedDetails = new AtomicBoolean();
        onActivity.accept(activity -> {
            final TextView inline = activity.findViewById(R.id.tor_javascript_notice);
            final String expected = activity.getString(R.string.tor_javascript_unavailable);
            assertEquals(expected, inline.getText().toString());
            if (activity.findViewById(R.id.viewer_notices).isShown()) {
                assertTrue("Empty and recovery viewers show the inline warning", inline.isShown());
                return;
            }
            assertFalse(inline.isShown());
            final View details = activity.findViewById(R.id.viewer_network_details);
            assertFalse("The check starts in the viewer", details.isShown());
            final View open = activity.findViewById(R.id.viewer_network_details_toggle);
            assertTrue("Details dock action is shown", open.isShown());
            assertTrue(open.performClick());
            openedDetails.set(true);
        });
        if (!openedDetails.get()) return;
        await(onActivity, activity -> {
            final View inspection = activity.findViewById(R.id.viewer_details_request_inspection);
            if (inspection == null || !inspection.isShown() || inspection.getWidth() == 0) return false;
            inspection.requestRectangleOnScreen(new Rect(0, 0, inspection.getWidth(), inspection.getHeight()), true);
            return inspection.getGlobalVisibleRect(new Rect());
        }, "Request inspection heading is reachable in Network details");
        onActivity.accept(activity -> assertTrue(activity.findViewById(R.id.viewer_details_request_inspection).performClick()));
        await(onActivity, activity -> {
            final String expected = activity.getString(R.string.tor_javascript_unavailable);
            final var matches = new ArrayList<View>();
            activity.findViewById(R.id.viewer_network_details).findViewsWithText(matches, expected, View.FIND_VIEWS_WITH_TEXT);
            for (View match : matches) {
                if (match instanceof TextView text && text.isShown() && expected.contentEquals(text.getText())
                        && text.getLineCount() != 0) {
                    text.requestRectangleOnScreen(new Rect(0, 0, text.getWidth(), text.getLineHeight()), true);
                    return text.getGlobalVisibleRect(new Rect());
                }
            }
            return false;
        }, "Expanded Request inspection shows the original unsupported-script warning");
        onActivity.accept(activity -> assertTrue(activity.findViewById(R.id.viewer_details_close).performClick()));
        await(onActivity, activity -> !activity.findViewById(R.id.viewer_network_details).isShown(), "Details closed");
    }

    static void assertTorLead(WebActivity activity, TorWarningLead notice) {
        final String lead = activity.getString(R.string.tor_network_privacy_lead);
        final String shown = notice.getText().toString();
        if (!notice.isCompact()) {
            assertEquals(lead, shown);
            return;
        }
        assertTrue("Compact Tor warning uses one or two lines", notice.getLineCount() > 0 && notice.getLineCount() <= 2);
        if (lead.equals(shown)) return;
        final String shortLead = activity.getString(R.string.tor_network_privacy_compact);
        if (shortLead.equals(shown)) return;
        assertTrue("A shortened lead ends with an ellipsis", shown.endsWith("…"));
        final String prefix = shown.substring(0, shown.length() - 1);
        assertTrue(shortLead.startsWith(prefix));
        final var words = BreakIterator.getWordInstance(notice.getTextLocale());
        words.setText(shortLead);
        assertTrue("The ellipsis follows a word boundary", words.isBoundary(prefix.length()));
    }

    private static void await(Consumer<ActivityScenario.ActivityAction<WebActivity>> onActivity, Predicate<WebActivity> ready, String message) {
        final var found = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 15000;
        do {
            onActivity.accept(activity -> found.set(ready.test(activity)));
            if (found.get()) return;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail(message);
    }
}
