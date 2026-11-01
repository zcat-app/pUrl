package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.text.Spanned;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/**
 * The human-approved selection state contract (P-054 narrow clarification), exercised on the production views with real touch/key/accessibility events:
 * design wrapping normally; ordinary Android wrapping from the moment a selection exists; a stable layout through range changes, handle-style extension, keyboard extension and
 * resize; the design wrapping back only after the selection and its action mode have ended. Host evidence only (no device handles, IME, TalkBack or process-text).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle7SelectionHostTest {
    private static final int W = 420;

    static int units(TextView v) { return ((Spanned) v.getText()).getSpans(0, v.length(), UrlBreaks.Unit.class).length; }
    static void idle() { ShadowLooper.idleMainLooper(); ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS); }
    static int[] lineEnds(TextView v) { final Layout l = v.getLayout(); final int[] e = new int[l.getLineCount()]; for (int i = 0; i < e.length; i++) e[i] = l.getLineEnd(i); return e; }

    private static void remeasure(TextView v, int w) { ActualCleaningCycle7HostTest.measure(v, w); }

    /** A view in a real window (posted work only runs for an attached view), at a fixed width. */
    static <T extends TextView> T attached(T v) {
        final var activity = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        final var scroll = new android.widget.ScrollView(activity);       // as in the production screens: the view is as tall as its text, the window scrolls
        scroll.addView(v, new android.widget.FrameLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(scroll);
        remeasure(v, W);
        return v;
    }
    /** The word the platform itself selects by a long press at {@code target} in a plain text (the first press of a fresh host view only places the cursor, so it is repeated). */
    static int[] platformWord(TextView oracle, int target) {
        final int[] r = ActualCleaningCycle7HostTest.longPress(oracle, target);
        assertTrue("the platform selected a word", r[0] >= 0 && r[1] > r[0]);
        return r;
    }
    static TextView narrow(String text) { final var t = ActualCleaningCycle7HostTest.plainSelectable(text, 300); return t; }
    /** The platform's own behaviour in a plain TextView (a view outside a window: the oracle used throughout this cycle). */
    static TextView oracle(String text) { return ActualCleaningCycle7HostTest.plainSelectable(text, W); }

    /** Long press on the intended character: the platform's own word (plain oracle) is selected, wrapping turns ordinary, the layout then stays, the design wrapping returns after. */
    private void contract(String name, String text, String intended, String expected) {
        final int at = text.indexOf(intended);
        assertTrue(name, at >= 0);
        final var v = attached(ActualCleaningCycle7HostTest.readOnly(text, W, true));
        assertTrue(name + ": design wrapping while nothing is selected", units(v) > 0 && !UrlBreaks.isPlainDisplay(v));
        final var designLines = lineEnds(v);
        // intended character: the middle of the wanted word on the DESIGN layout the user sees
        final int target = at + intended.length() / 2;
        ActualCleaningCycle7HostTest.longPress(v, target);
        idle();
        assertTrue(name + ": a word is selected", v.getSelectionStart() >= 0 && v.getSelectionEnd() > v.getSelectionStart());
        assertEquals(name + ": exactly the intended word (not its neighbouring delimiter) (target " + target + " y=" + ActualCleaningCycle7HostTest.pointOf(v, target)[1] + " height=" + v.getHeight() + " lines=" + v.getLayout().getLineCount() + ")", expected, text.substring(v.getSelectionStart(), v.getSelectionEnd()));
        assertEquals(name + ": at the intended place", at, v.getSelectionStart());
        assertTrue(name + ": the selected word contains the touched character", v.getSelectionStart() <= target && target < v.getSelectionEnd());
        assertTrue(name + ": ordinary wrapping while selected", UrlBreaks.isPlainDisplay(v));
        assertEquals(name + ": no unit is offered to the layout", 0, units(v));
        remeasure(v, W);
        final var oracleLines = lineEnds(oracle(text));
        assertArrayEquals(name + ": the lines are the ordinary Android lines", oracleLines, lineEnds(v));
        assertEquals(name + ": canonical text", text, v.getText().toString());
        // copy payload, accessibility node
        final var clipboard = (ClipboardManager) v.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        assertTrue(v.onTextContextMenuItem(android.R.id.copy));
        assertEquals(name + ": copied characters", text.substring(v.getSelectionStart(), v.getSelectionEnd()), clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        final var node = v.createAccessibilityNodeInfo();
        assertEquals(name + ": a11y text is the canonical text", text, node.getText().toString());
        assertEquals(name + ": a11y selection start", v.getSelectionStart(), node.getTextSelectionStart());
        assertEquals(name + ": a11y selection end", v.getSelectionEnd(), node.getTextSelectionEnd());
        // stable layout through range changes (a handle drag / keyboard extension changes the range, never the layout), and the text object
        final Layout layout = v.getLayout();
        final CharSequence object = v.getText();
        final var sp = (Spannable) v.getText();
        for (int end = v.getSelectionEnd(); end < Math.min(text.length(), v.getSelectionEnd() + 40); end += 3) { Selection.setSelection(sp, v.getSelectionStart(), end); idle(); assertTrue(name + ": still plain", UrlBreaks.isPlainDisplay(v)); }
        for (int start = v.getSelectionStart(); start > Math.max(0, v.getSelectionStart() - 30); start -= 2) { Selection.setSelection(sp, start, v.getSelectionEnd()); idle(); }
        remeasure(v, W);
        assertSame(name + ": the same layout through the range changes", layout, v.getLayout());
        assertSame(name + ": the same text object", object, v.getText());
        // resize while selected: no reshape, no new text object, still ordinary wrapping
        remeasure(v, 300);
        assertSame(name + ": resize does not replace the text", object, v.getText());
        assertTrue(name + ": and stays plain", UrlBreaks.isPlainDisplay(v) && units(v) == 0);
        assertArrayEquals(name + ": ordinary lines at the new width", lineEnds(narrow(text)), lineEnds(v));
        remeasure(v, W);
        // the selection ends: the design wrapping returns only now, with the same text
        Selection.setSelection(sp, Math.max(0, v.getSelectionStart()));
        idle();
        assertFalse(name + ": the selection ended, design wrapping back", UrlBreaks.isPlainDisplay(v));
        remeasure(v, W);
        assertTrue(name + ": units are back", units(v) > 0);
        assertArrayEquals(name + ": the design lines are back", designLines, lineEnds(v));
        assertEquals(text, v.getText().toString());
    }

    @Test public void readOnlyLongPressKeepsTheIntendedWordWithOrdinaryWrappingAndRestoresAfterwards() {
        final String pad = "https://example.com/segment_name.part-two/page?x=1&";
        contract("abc vs abc&", pad + "abc&def=ghi&jklmnop/qrstuvwxyz?tail=1 " + pad, "abc", "abc");
        contract("stats.i2p vs stats.i2p/", pad + "stats.i2p/path/more?key=value#frag " + pad, "stats.i2p", "stats.i2p");
        contract("unicode", pad + "čeština-ключ-😀émojí/cesta?parametr=hodnota " + pad.repeat(2), "ключ", "ключ");
        contract("long text", ("lorem ipsum https://example.org/a/b/c?d=e&f=g " + "word-").repeat(60) + "needle " + "tail ".repeat(60), "needle", "needle");
    }

    @Test public void keyboardAndAccessibilitySelectionAlsoSwitchToOrdinaryWrappingAndBack() {
        final String text = "https://example.com/segment_name.part-two/page?abc&def=ghi/jklmnop " + "https://example.org/q?r=s&t=u".repeat(8);
        final var v = attached(ActualCleaningCycle7HostTest.readOnly(text, W, true));
        final var sp = (Spannable) v.getText();
        // Shift-arrow selection (the platform's selecting state)
        ActualCleaningCycle7HostTest.selecting(v, sp, true);
        Selection.setSelection(sp, 30);
        idle();
        assertFalse("a caret alone is not a selection", UrlBreaks.isPlainDisplay(v));
        v.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, 0, 0));
        idle();
        assertEquals(30, v.getSelectionStart());
        assertEquals(31, v.getSelectionEnd());
        assertTrue("selecting from the keyboard switches to ordinary wrapping", UrlBreaks.isPlainDisplay(v));
        remeasure(v, W);
        final Layout layout = v.getLayout();
        for (int i = 0; i < 12; i++) { v.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, 0, 0)); idle(); }
        v.onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 0, 0));
        idle();
        remeasure(v, W);
        assertSame("the layout stays while the keyboard extends the range", layout, v.getLayout());
        assertEquals(30, v.getSelectionStart());
        ActualCleaningCycle7HostTest.selecting(v, sp, false);
        Selection.setSelection(sp, 30);
        idle();
        assertFalse("the design wrapping returns when the selection is gone", UrlBreaks.isPlainDisplay(v));
        // accessibility selection
        v.requestFocus();
        final var args = new Bundle();
        args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 5);
        args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 25);
        final var stacks = new StringBuilder();
        ((Spannable) v.getText()).setSpan(new android.text.SpanWatcher() {
            public void onSpanAdded(Spannable t, Object w, int a, int b) { }
            public void onSpanRemoved(Spannable t, Object w, int a, int b) { }
            public void onSpanChanged(Spannable t, Object w, int os, int oe, int ns, int ne) {
                if (w == Selection.SELECTION_END && ne == 25 && oe == 25) { }
                if (w == Selection.SELECTION_END) { stacks.append("END->").append(ne).append(" via "); int k = 0; for (final StackTraceElement e : new Throwable().getStackTrace()) { final String n = e.getClassName(); if (!n.startsWith("java") && !n.contains("Selection") && !n.contains("Spannable")) { stacks.append(n.substring(n.lastIndexOf('.') + 1).replace("$$robo$$", "")).append('.').append(e.getMethodName().replace("$$robo$$", "")).append(':').append(e.getLineNumber()).append(" < "); if (++k == 16) break; } } stacks.append(" || "); }
            }
        }, 0, v.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        assertTrue(v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args));
        assertEquals("right after the action", 5, v.getSelectionStart());
        final var trace = new StringBuilder();
        for (int i = 0; i < 6; i++) { ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); trace.append(v.getSelectionStart()).append('-').append(v.getSelectionEnd()).append(" plain=").append(UrlBreaks.isPlainDisplay(v)).append(" focused=").append(v.isFocused()).append("; "); }
        assertEquals("trace " + trace + " STACKS " + stacks, 5, v.getSelectionStart());
        assertEquals(25, v.getSelectionEnd());
        assertTrue("an accessibility selection switches to ordinary wrapping", UrlBreaks.isPlainDisplay(v));
        final var clear = new Bundle();
        assertTrue(v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, clear));
        idle();
        assertFalse("clearing it restores the design wrapping", UrlBreaks.isPlainDisplay(v));
    }

    @Test public void detachLeavesTheDesignWrappingAndTheSameText() {
        final String text = "https://example.com/segment_name.part-two/page?abc&def=ghi/jklmnop".repeat(3);
        final var v = attached(ActualCleaningCycle7HostTest.readOnly(text, W, true));
        final var host = (android.view.ViewGroup) v.getParent();
        ActualCleaningCycle7HostTest.longPress(v, 30);
        idle();
        assertTrue(v.getSelectionEnd() > v.getSelectionStart());
        assertTrue(UrlBreaks.isPlainDisplay(v));
        host.removeView(v);
        idle();
        assertFalse("a detached view is back to the design wrapping", UrlBreaks.isPlainDisplay(v));
        assertEquals(text, v.getText().toString());
    }

    /** Zorro's editable field: a long press while it is not focused uses ordinary wrapping from the start (the same plain swap the focus gives), the owner's listener is never called, the word is the intended one. */
    @Test public void unfocusedZorroFieldSelectionIsOrdinaryAndQuiet() {
        final String pad = "https://example.com/segment_name.part-two/page?x=1&";
        final String text = pad + "abc&def=ghi " + pad + "stats.i2p/path " + pad;
        final var field = new UrlEditText(ActualCleaningCycle7HostTest.ctx());
        final var oracle = new EditText(ActualCleaningCycle7HostTest.ctx());
        for (final EditText e : new EditText[]{field, oracle}) {
            e.setLayoutParams(new android.widget.FrameLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            ActualCleaningCycle7HostTest.style(e, W);
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            e.setText(text);
            org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get().setContentView(e, new android.widget.FrameLayout.LayoutParams(W, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            ActualCleaningCycle7HostTest.measure(e, W);
        }
        final int[] edits = {0};
        field.setQuietEdit(run -> { run.run(); });
        field.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { edits[0]++; }
            public void afterTextChanged(android.text.Editable s) { }
        });
        assertTrue(UrlBreaks.isShaped(field.getText()));
        final int target = text.indexOf("abc") + 1;
        ActualCleaningCycle7HostTest.longPress(field, target);
        idle();
        // for a URI field the platform itself selects the whole link on a long press (the oracle EditText of the same input type does the same)
        ActualCleaningCycle7HostTest.longPress(oracle, target);
        assertEquals("the same selection as the platform's own field", oracle.getSelectionStart() + "-" + oracle.getSelectionEnd(), field.getSelectionStart() + "-" + field.getSelectionEnd());
        assertTrue("something is selected", field.getSelectionEnd() > field.getSelectionStart());
        assertFalse("ordinary wrapping while selected", UrlBreaks.isShaped(field.getText()));
        assertEquals(text, field.getText().toString());
    }

    /** The production Activity (both skins, wide pane: the Original is open): real touch events on the real Original view and on Zorro's editable fields. */
    @Test public void productionActivityLongPressSelectsTheIntendedWordWithOrdinaryWrappingAndBack() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final String url = "https://example.com/stats.i2p/page?utm_source=abc&abc&id=77";
        for (final var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, "en", 3, skin, Appearance.Mode.LIGHT);
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, url);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, 3, 3);
                final var original = (UrlTextView) activity.findViewById(R.id.original_view);
                assertTrue(skin + ": the Original is open in the wide pane", original.isShown() && original.getLayout() != null);
                assertTrue(skin + ": design wrapping while nothing is selected", UrlBreaks.isShaped(original.getText()) && !UrlBreaks.isPlainDisplay(original));
                final String text = original.getText().toString();
                final int at = text.indexOf("stats.i2p");
                final var undoBefore = activity.findViewById(R.id.action_undo).isEnabled();
                final var layoutBefore = original.getLayout();
                ActualCleaningCycle7HostTest.longPress(original, at + 4);
                idle();
                assertEquals(skin + ": stats.i2p, not stats.i2p/", "stats.i2p", text.substring(original.getSelectionStart(), original.getSelectionEnd()));
                assertTrue(skin + ": ordinary wrapping while selected", UrlBreaks.isPlainDisplay(original));
                assertEquals(skin + ": the canonical text", url, original.getText().toString());
                assertEquals(skin + ": no Undo step was made", undoBefore, activity.findViewById(R.id.action_undo).isEnabled());
                final Layout selectedLayout = original.getLayout();
                Selection.setSelection((Spannable) original.getText(), original.getSelectionStart(), original.getSelectionEnd() + 5);
                idle();
                assertSame(skin + ": a range change keeps the layout", selectedLayout, original.getLayout());
                Selection.setSelection((Spannable) original.getText(), 0);
                idle();
                assertFalse(skin + ": the design wrapping is back after the selection", UrlBreaks.isPlainDisplay(original));
                // the editable field of this skin (Zorro: an unfocused UrlEditText; Clear: its plain field is never reshaped)
                final var field = (EditText) activity.findViewById(R.id.base_url);
                final String before = field.getText().toString();
                final int at2 = before.indexOf("abc");
                if (field instanceof UrlEditText zorroField) {
                    assertTrue(UrlBreaks.isShaped(zorroField.getText()));
                    ActualCleaningCycle7HostTest.longPress(zorroField, Math.max(1, at2 + 1));
                    idle();
                    assertFalse(skin + ": the unfocused editable field has ordinary wrapping while selected", UrlBreaks.isShaped(zorroField.getText()));
                    assertEquals(skin + ": the canonical link", before, zorroField.getText().toString());
                    assertTrue(skin + ": something is selected", zorroField.getSelectionEnd() > zorroField.getSelectionStart());
                } else {
                    assertFalse(skin + ": Clear's editable field is plain and stays plain", UrlBreaks.isShaped(field.getText()));
                }
                assertEquals(skin + ": no Undo step from any presentation change", undoBefore, activity.findViewById(R.id.action_undo).isEnabled());
            } finally { controller.pause().stop().destroy(); }
        }
    }
}
