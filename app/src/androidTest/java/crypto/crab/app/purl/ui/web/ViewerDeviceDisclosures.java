package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.graphics.Rect;
import android.icu.text.BreakIterator;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import crypto.crab.app.purl.R;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Test assertions for the active disclosure, which differs between loaded and recovery scenes. */
public final class ViewerDeviceDisclosures {
    private ViewerDeviceDisclosures() { }

    public static void assertInlineTorScriptNotice(WebActivity activity, int message) {
        final TextView inline = activity.findViewById(R.id.tor_javascript_notice);
        assertTrue("The inline warning is shown", inline.isShown());
        assertEquals(activity.getString(message), inline.getText().toString());
    }

    public static void assertLoadedUnsupportedScripts(Consumer<ActivityScenario.ActivityAction<WebActivity>> onActivity) {
        await(onActivity, ViewerDeviceDisclosures::pageLoaded, "Tor viewer reports Loaded");
        onActivity.accept(activity -> {
            assertFalse("A loaded unsupported viewer hides the inline notices", activity.findViewById(R.id.viewer_notices).isShown());
            assertFalse(activity.findViewById(R.id.tor_javascript_notice).isShown());
            final View details = activity.findViewById(R.id.viewer_network_details);
            assertFalse("The check starts in the viewer", details.isShown());
            final View open = activity.findViewById(R.id.viewer_network_details_toggle);
            assertTrue("Details dock action is shown", open.isShown());
            assertTrue(open.performClick());
        });
        await(onActivity, activity -> {
            final View inspection = activity.findViewById(R.id.viewer_details_request_inspection);
            if (inspection == null || !inspection.isShown() || inspection.getWidth() == 0) return false;
            inspection.requestRectangleOnScreen(new Rect(0, 0, inspection.getWidth(), inspection.getHeight()), true);
            return inspection.getGlobalVisibleRect(new Rect());
        }, "Request inspection heading is reachable in Network details");
        onActivity.accept(activity -> {
            final View inspection = activity.findViewById(R.id.viewer_details_request_inspection);
            if (activity.getText(R.string.design_disclosure_collapsed).equals(inspection.getStateDescription())) {
                assertTrue(inspection.performClick());
            }
            assertEquals(activity.getText(R.string.design_disclosure_expanded), inspection.getStateDescription());
        });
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

    public static View reviewLoadedTorScripts(Consumer<ActivityScenario.ActivityAction<WebActivity>> onActivity, int message) {
        await(onActivity, ViewerDeviceDisclosures::pageLoaded, "Tor viewer reports Loaded before opening its script warning");
        onActivity.accept(activity -> {
            assertFalse("Loaded Tor hides the inline notices", activity.findViewById(R.id.viewer_notices).isShown());
            final ViewerNoticePreview preview = scriptPreview(activity);
            assertNotNull("Loaded script warning has a displayed preview", preview);
            assertEquals(activity.getString(message), preview.getContentDescription().toString());
            scrollIntoView(preview);
        });
        await(onActivity, activity -> reachable(scriptPreview(activity)), "The script warning preview is reachable");
        onActivity.accept(activity -> assertTrue(scriptPreview(activity).performClick()));
        await(onActivity, activity -> {
            final AlertDialog dialog = scriptDisclosure(activity);
            if (dialog == null || !dialog.isShowing()) return false;
            final TextView copy = dialog.findViewById(R.id.viewer_notice_details_text);
            return copy != null && copy.isShown() && copy.getLayout() != null && copy.getWidth() > 0;
        }, "Full script warning is laid out in its disclosure");
        onActivity.accept(activity -> {
            final AlertDialog dialog = scriptDisclosure(activity);
            final TextView copy = dialog.findViewById(R.id.viewer_notice_details_text);
            assertEquals(activity.getString(message), copy.getText().toString());
            assertReadable(copy);
            final TextView review = dialogReviewAction(activity);
            assertNotNull("Full disclosure has its own Review action", review);
            assertTrue(review.isShown() && review.isEnabled());
            scrollIntoView(review);
        });
        await(onActivity, activity -> {
            final TextView review = dialogReviewAction(activity);
            if (!reachable(review) || !review.isEnabled()) return false;
            assertReadable(review);
            assertTrue(review.performClick());
            return true;
        }, "The reachable disclosure Review action activates once");
        final var choiceWindow = new AtomicReference<View>();
        final var last = new AtomicReference<String>();
        try {
            await(onActivity, activity -> {
                final AlertDialog dialog = torScriptChoice(activity);
                final View decor = dialog == null || dialog.getWindow() == null
                        ? null : dialog.getWindow().getDecorView();
                final boolean showing = dialog != null && dialog.isShowing();
                final boolean focused = decor != null && decor.hasWindowFocus();
                last.set("choiceShown=" + showing + ", choiceFocused=" + focused + ", "
                        + ViewerTestReadiness.describe(activity));
                if (!showing || !focused) return false;
                for (int action : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE}) {
                    final View button = dialog.getButton(action);
                    if (!reachable(button) || !button.isEnabled()) return false;
                }
                choiceWindow.set(decor);
                return true;
            }, "The JavaScript choice opened by Review has focus and reachable actions");
        } catch (AssertionError failure) {
            throw new AssertionError("Review did not reach the active JavaScript choice; " + last.get(), failure);
        }
        return choiceWindow.get();
    }

    private static AlertDialog torScriptChoice(WebActivity activity) {
        try {
            final var field = WebActivity.class.getDeclaredField("torJavaScriptDialog");
            field.setAccessible(true);
            return (AlertDialog) field.get(activity);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Cannot observe the JavaScript choice created by the viewer", error);
        }
    }

    public static void reviewInlineTorScripts(Consumer<ActivityScenario.ActivityAction<WebActivity>> onActivity) {
        onActivity.accept(activity -> {
            assertTrue("Explicit-Load state shows inline notices", activity.findViewById(R.id.viewer_notices).isShown());
            final View review = activity.findViewById(R.id.tor_javascript_choice);
            assertTrue(review.isShown() && review.isEnabled());
            scrollIntoView(review);
        });
        await(onActivity, activity -> reachable(activity.findViewById(R.id.tor_javascript_choice)),
                "The explicit-Load Review action scrolls into view");
        onActivity.accept(activity -> assertTrue(activity.findViewById(R.id.tor_javascript_choice).performClick()));
    }

    private static boolean pageLoaded(WebActivity activity) {
        final TextView state = activity.findViewById(R.id.viewer_page_summary);
        final View page = activity.findViewById(R.id.activity_web_view);
        return page != null && page.isShown() && state != null
                && ViewerPresentation.plain(activity.getString(R.string.viewer_page_loaded)).contentEquals(state.getText());
    }

    private static ViewerNoticePreview scriptPreview(WebActivity activity) {
        final View original = activity.findViewById(R.id.tor_javascript_panel);
        if (!(original.getParent() instanceof android.view.ViewGroup card)) return null;
        for (int i = 0; i < card.getChildCount(); i++) {
            if (card.getChildAt(i) instanceof ViewerNoticePreview preview) return preview;
        }
        return null;
    }

    private static AlertDialog scriptDisclosure(WebActivity activity) {
        final ViewerNoticePreview preview = scriptPreview(activity);
        if (preview == null) return null;
        // Inspect the actual dialog created by the preview, rather than a hidden original control.
        try {
            final var field = ViewerNoticePreview.class.getDeclaredField("details");
            field.setAccessible(true);
            return (AlertDialog) field.get(preview);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot inspect the script disclosure", e);
        }
    }

    private static TextView dialogReviewAction(WebActivity activity) {
        final AlertDialog dialog = scriptDisclosure(activity);
        if (dialog == null || !dialog.isShowing()) return null;
        final String expected = activity.getString(R.string.tor_javascript_review_choice);
        final var matches = new ArrayList<View>();
        dialog.getWindow().getDecorView().findViewsWithText(matches, expected, View.FIND_VIEWS_WITH_TEXT);
        for (View match : matches) {
            if (match instanceof TextView text && expected.contentEquals(text.getText()) && text.isClickable()) return text;
        }
        return null;
    }

    private static void scrollIntoView(View view) {
        view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), true);
    }

    private static boolean reachable(View view) {
        final var bounds = new Rect();
        return view != null && view.isShown() && view.getWidth() > 0 && view.getHeight() > 0
                && view.getGlobalVisibleRect(bounds) && !bounds.isEmpty();
    }

    private static void assertReadable(TextView view) {
        final var layout = view.getLayout();
        assertNotNull("Visible text has a layout", layout);
        assertTrue(view.isShown() && view.getWidth() > 0 && layout.getLineCount() > 0);
        for (int line = 0; line < layout.getLineCount(); line++) {
            assertEquals("Full text has no ellipsis", 0, layout.getEllipsisCount(line));
            assertTrue("Each line fits: " + view.getText(), layout.getLineMax(line) <= layout.getWidth() + 1);
        }
        assertTrue("Full text fits its measured view", layout.getHeight()
                <= view.getHeight() - view.getCompoundPaddingTop() - view.getCompoundPaddingBottom() + 1);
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
