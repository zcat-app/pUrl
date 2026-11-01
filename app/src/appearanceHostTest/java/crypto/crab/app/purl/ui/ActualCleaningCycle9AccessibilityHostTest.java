package crypto.crab.app.purl.ui;

import android.app.Application;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/**
 * Cycle 9 (small-4): the display-only swaps between the design and the ordinary wrapping send no text-change accessibility events, while real text changes still do (positive
 * controls in the same harness, with accessibility enabled). The events are those the platform hands to the accessibility manager; TalkBack's speech is not observable on the host.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle9AccessibilityHostTest {
    static final int W = 420;
    static final String LINK = ActualCleaningCycle8GestureHostTest.LONG;

    private static List<AccessibilityEvent> events() {
        final var manager = (AccessibilityManager) ((Application) ApplicationProvider.getApplicationContext()).getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
        return Shadows.shadowOf(manager).getSentAccessibilityEvents();
    }
    /** {text-changed events, window-content-changed events whose change types include TEXT} sent since {@code from}. */
    private static int[] textEvents(int from) {
        final var all = events();
        int changed = 0, content = 0;
        for (int i = from; i < all.size(); i++) {
            final var e = all.get(i);
            if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) changed++;
            if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && (e.getContentChangeTypes() & AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT) != 0) content++;
        }
        return new int[]{changed, content};
    }
    private static void settle() { ShadowLooper.idleMainLooper(); ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS); }

    @Test public void swapsAreQuietAndRealChangesAreNot() {
        final var manager = (AccessibilityManager) ((Application) ApplicationProvider.getApplicationContext()).getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
        Shadows.shadowOf(manager).setEnabled(true);
        Shadows.shadowOf(manager).setTouchExplorationEnabled(true);
        final var activity = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        final var column = new android.widget.LinearLayout(activity);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        final var original = new UrlTextView(activity);
        ActualCleaningCycle7HostTest.style(original, W);
        original.setTextIsSelectable(true);
        original.setExtendedBreaks(true);
        final var struck = new SpannableString(LINK);
        struck.setSpan(new StrikethroughSpan(), 10, 30, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        original.setText(struck);
        final var field = new UrlEditText(activity);
        ActualCleaningCycle7HostTest.style(field, W);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setText(LINK);
        final var other = new TextView(activity);
        other.setFocusable(true);
        other.setFocusableInTouchMode(true);
        column.addView(other, new android.widget.LinearLayout.LayoutParams(W, 48));
        column.addView(original, new android.widget.LinearLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(field, new android.widget.LinearLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        final var scroll = new android.widget.ScrollView(activity);
        scroll.addView(column);
        activity.setContentView(scroll);
        other.requestFocus();
        settle();
        assertTrue(UrlBreaks.isShaped(original.getText()));
        assertTrue(UrlBreaks.isShaped(field.getText()));

        int mark = events().size();
        original.setText(LINK + "x");
        settle();
        final int[] controlOriginal = textEvents(mark);
        original.setText(struck);
        settle();

        mark = events().size();
        UrlBreaks.setPlainDisplay(original, true);
        settle();
        UrlBreaks.setPlainDisplay(original, false);
        settle();
        final int[] swapOriginal = textEvents(mark);

        mark = events().size();
        field.requestFocus();
        settle();
        assertFalse("focused: the plain string", UrlBreaks.isShaped(field.getText()));
        other.requestFocus();
        settle();
        assertTrue("unfocused: the design wrapping again", UrlBreaks.isShaped(field.getText()));
        final int[] swapField = textEvents(mark);

        field.requestFocus();
        settle();
        mark = events().size();
        field.getText().insert(field.getText().length(), "y");
        settle();
        final int[] controlField = textEvents(mark);
        System.out.println("A11Y events (textChanged, contentChangedText): original setText control=" + controlOriginal[0] + "," + controlOriginal[1] + " original swaps=" + swapOriginal[0] + "," + swapOriginal[1]
                + " | field focus swaps=" + swapField[0] + "," + swapField[1] + " field edit control=" + controlField[0] + "," + controlField[1] + " total=" + events().size());
        assertTrue("positive control: a changed text of the read-only view is announced", controlOriginal[0] + controlOriginal[1] > 0);
        assertTrue("positive control: an edit of the focused field is announced", controlField[0] > 0);
        assertArrayEquals("the read-only view's wrapping switches send no text event", new int[]{0, 0}, swapOriginal);
        assertArrayEquals("the field's focus swaps send no text event", new int[]{0, 0}, swapField);
    }
}
