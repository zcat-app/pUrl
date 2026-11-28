package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.text.style.StrikethroughSpan;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import static org.junit.Assert.*;

/**
 * Cycle-7 regressions for the URL-cleaning editor's shaped text: one unit per break opportunity at every admitted length and input kind (R-1/S-2), cost against
 * a plain view in the same process for both field classes, exact hit-testing / long press / highlight / arrow keys (S-1), and a differential check of the
 * span container. Host Robolectric NATIVE evidence only: not device minikin, IME or TalkBack.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle7HostTest {
    private static final int WIDTH = 700;
    private static final String DELIMITERS = "-./?&#=_";

    // ------------------------------------------------------------------------------------------------ inputs
    static String dense(int n) { return ActualCleaningCycle6HostTest.dense(n); }
    static String typical(int n) { return ActualCleaningCycle6HostTest.typical(n); }
    /** External prose: words of mixed length separated by single spaces and an occasional line end. */
    static String prose(int n) {
        final String[] words = {"the", "quick", "brown", "fox", "jumps", "over", "a", "lazy", "dog", "and", "keeps", "running", "through", "the", "long", "field", "to", "see"};
        final var b = new StringBuilder();
        int i = 0;
        while (b.length() < n) { b.append(words[i % words.length]).append(i % 23 == 22 ? "\n" : " "); i++; }
        return b.substring(0, n);
    }
    /** The densest whitespace input: one letter per token. */
    static String tiny(int n) { return "a ".repeat(n / 2 + 1).substring(0, n); }
    /** Runs of spaces, tabs, line ends and no-break spaces between short tokens, with delimiters. */
    static String spaced(int n) {
        final String[] gaps = {" ", "  ", "\n", "\t", " ", " \n ", "   "};
        final String[] tokens = {"k", "key", "a/b", "x-y", "p?q=r", "s&t", "u.v", "w_z", "https://e.com/p"};
        final var random = new Random(7);
        final var b = new StringBuilder();
        while (b.length() < n) b.append(tokens[random.nextInt(tokens.length)]).append(gaps[random.nextInt(gaps.length)]);
        return b.substring(0, n);
    }
    static String kind(String name, int n) {
        return switch (name) {
            case "dense" -> dense(n);
            case "typical" -> typical(n);
            case "prose" -> prose(n);
            case "tiny" -> tiny(n);
            case "spaced" -> spaced(n);
            case "emoji" -> ("https://example.com/" + "😀/é/a-".repeat(n / 8 + 1)).substring(0, n);
            default -> ActualCleaningCycle5HostTest.random(new Random(6), n);
        };
    }
    /** Kinds whose break structure the independent oracle describes completely (a host-label dash or a mixed delimiter text is checked only for units, grapheme and coverage). */
    static final Set<String> STRUCTURED = Set.of("dense", "typical", "prose", "tiny");
    static final String[] KINDS = {"dense", "typical", "prose", "tiny", "spaced", "emoji", "random"};

    // ------------------------------------------------------------------------------------------------ views
    static android.content.Context ctx() {
        final Application application = ApplicationProvider.getApplicationContext();
        return new android.view.ContextThemeWrapper(application, androidx.appcompat.R.style.Theme_AppCompat_Light);
    }
    static void style(TextView v, int width) {
        v.setLayoutParams(new ViewGroup.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
        v.setTextSize(17);
        v.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        v.setHyphenationFrequency(android.graphics.text.LineBreaker.HYPHENATION_FREQUENCY_NONE);
    }
    static void measure(TextView v, int width) {
        v.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        v.layout(0, 0, width, v.getMeasuredHeight());
    }
    static UrlTextView readOnly(String text, int width, boolean selectable) {
        final var v = new UrlTextView(ctx());
        style(v, width);
        v.setTextIsSelectable(selectable);
        v.setExtendedBreaks(true);
        v.setText(text);
        measure(v, width);
        return v;
    }
    static long drawMs(TextView v) {
        final var bitmap = Bitmap.createBitmap(WIDTH, 1600, Bitmap.Config.ARGB_8888);
        final long start = System.nanoTime();
        v.draw(new Canvas(bitmap));
        bitmap.recycle();
        return (System.nanoTime() - start) / 1_000_000;
    }
    static int units(TextView v) { return ((Spanned) v.getText()).getSpans(0, v.length(), UrlBreaks.Unit.class).length; }
    static List<int[]> unitsOf(TextView v) { return ActualCleaningCycle5HostTest.unitsOf(v.getText()); }

    // ------------------------------------------------------------------------------------------------ the unit rule at every length and kind
    /** The independent oracle (Cycle5 legalBreak, via assertBreaksOnlyWhereAllowed) plus: every opportunity is its own unit, units partition the visible text. */
    static void assertEveryOpportunityIsAUnit(String cell, String text, boolean structured) {
        final var view = readOnly(text, WIDTH, false);
        final var units = unitsOf(view);
        assertEquals(cell + ": canonical text", text, view.getText().toString());
        assertTrue(cell + ": shaped for this width", UrlBreaks.isShaped(view.getText(), WIDTH, true, true));
        final var graphemes = java.text.BreakIterator.getCharacterInstance();
        graphemes.setText(text);
        final var paint = new android.graphics.Paint(view.getPaint());
        final boolean[] covered = new boolean[text.length()];
        int previousEnd = 0;
        for (final int[] unit : units) {
            assertTrue(cell + ": units are ordered and do not overlap (" + unit[0] + " after " + previousEnd + ")", unit[0] >= previousEnd);
            previousEnd = unit[1];
            assertTrue(cell + ": no unit starts inside a grapheme (" + unit[0] + ")", graphemes.isBoundary(unit[0]));
            assertTrue(cell + ": no unit ends inside a grapheme (" + unit[1] + ")", graphemes.isBoundary(unit[1]));
            for (int i = unit[0]; i < unit[1]; i++) covered[i] = true;
            final boolean fits = Math.ceil(paint.measureText(text, unit[0], unit[1])) <= WIDTH;
            if (fits && structured) for (int p = unit[0] + 1; p < unit[1]; p++)
                assertFalse(cell + ": a legal break inside the unit [" + unit[0] + "," + unit[1] + ") at " + p + " would have been lost", ActualCleaningCycle5HostTest.legalBreakForTest(text, p, true) && !glued(text, unit, p));
        }
        for (int i = 0; i < text.length(); i++) if (!covered[i]) assertTrue(cell + ": only whitespace or a fitting ASCII letter/digit word is outside a unit (" + i + " '" + text.charAt(i) + "')",
                Character.isWhitespace(text.charAt(i)) || Character.isSpaceChar(text.charAt(i)) || plainWordAt(text, i));
        if (structured) {
            ActualCleaningCycle5HostTest.assertNoLeadingDelimiter(cell, view, text, WIDTH);
            ActualCleaningCycle5HostTest.assertBreaksOnlyWhereAllowed(cell, view, true);
        }
        ActualCleaningCycle5HostTest.assertAccessibilityIsThePlainText(cell, view, text);
        // the selection offsets are those of the real characters and survive a reshape at another width
        final int hi = Math.min(5000, text.length() - 1);
        Selection.setSelection((Spannable) view.getText(), 100, hi);
        measure(view, 520);
        assertEquals(cell + ": the text is unchanged after a reshape", text, view.getText().toString());
        assertEquals(cell + ": selection start kept", 100, view.getSelectionStart());
        assertEquals(cell + ": selection end kept", hi, view.getSelectionEnd());
        assertTrue(cell + ": reshaped for the new width", UrlBreaks.isShaped(view.getText(), 520, true, true));
    }
    /** The character belongs to a whitespace-delimited token of ASCII letters and digits: the platform's own breaking is the unit rule there. */
    static boolean plainWordAt(String text, int i) {
        int a = i, b = i;
        while (a > 0 && " \n\t".indexOf(text.charAt(a - 1)) < 0) a--;
        while (b < text.length() && " \n\t".indexOf(text.charAt(b)) < 0) b++;
        for (int k = a; k < b; k++) { final char c = text.charAt(k); if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9')) return false; }
        return true;
    }
    /** A break inside a unit that is legal only because the platform may cut at whitespace the unit glued to a following delimiter ("key =") is not lost. */
    private static boolean glued(String text, int[] unit, int p) {
        return Character.isWhitespace(text.charAt(p - 1)) || Character.isWhitespace(text.charAt(p)) || Character.isSpaceChar(text.charAt(p - 1)) || Character.isSpaceChar(text.charAt(p));
    }

    @Test public void everyOpportunityIsAUnitAtEveryKindAndLength() {
        for (final String kind : KINDS) for (final int n : new int[]{3000, 32768}) assertEveryOpportunityIsAUnit(kind + " " + n, kind(kind, n), STRUCTURED.contains(kind));
    }
    @Test public void everyOpportunityIsAUnitAtTheExternalMaximum() {
        for (final String kind : new String[]{"dense", "prose", "tiny", "spaced"}) assertEveryOpportunityIsAUnit(kind + " 262144", kind(kind, 262144), STRUCTURED.contains(kind));
    }
    /** Words of letters and digits need no unit (the platform breaks around them like a unit); every other whitespace-separated token has exactly one, never merged across a space. */
    @Test public void whitespaceSeparatedTextKeepsOneUnitPerNonPlainToken() {
        for (final String text : new String[]{tiny(32768), prose(20000), spaced(20000), "a b-c d e/f g.h i"}) {
            final var view = readOnly(text, WIDTH, false);
            final var units = unitsOf(view);
            for (final int[] unit : units) {
                assertFalse("a unit is never a plain word between spaces: '" + text.substring(unit[0], unit[1]) + "'", plainWordAt(text, unit[0]) && " \n\t".indexOf(text.charAt(unit[1] - 1)) < 0 && (unit[1] == text.length() || " \n\t".indexOf(text.charAt(unit[1])) >= 0) && (unit[0] == 0 || " \n\t".indexOf(text.charAt(unit[0] - 1)) >= 0));
                for (int i = unit[0]; i < unit[1]; i++) assertFalse("no unit spans a line end: " + unit[0], text.charAt(i) == '\n');
            }
        }
        assertEquals("a a a ... needs no unit at all", 0, unitsOf(readOnly(tiny(32768), WIDTH, false)).size());
        final String punctuated = "go, to the end. a/b";
        final var units = unitsOf(readOnly(punctuated, WIDTH, false));
        assertEquals("go, / end. / a/ + b: one unit for every token that is not a plain word", 4, units.size());
        // the plain view is the oracle for a text of plain words: the same lines, character for character
        final String words = prose(40000).replaceAll("[^a-zA-Z0-9 \\n]", "");
        final var shaped = readOnly(words, WIDTH, false);
        final var plain = new TextView(ctx());
        style(plain, WIDTH);
        plain.setText(words);
        measure(plain, WIDTH);
        assertEquals(plain.getLayout().getLineCount(), shaped.getLayout().getLineCount());
        for (int line = 0; line < plain.getLayout().getLineCount(); line++) assertEquals("line " + line, plain.getLayout().getLineEnd(line), shaped.getLayout().getLineEnd(line));
    }

    // ------------------------------------------------------------------------------------------------ cost
    /** {setTextMeasureLayoutMs, drawMs, lines, spans, resizeMs} for a plain TextView or the production read-only view. */
    static long[] readOnlyCost(String text, boolean shaped) {
        final TextView v = shaped ? new UrlTextView(ctx()) : new TextView(ctx());
        style(v, WIDTH);
        if (shaped) ((UrlTextView) v).setExtendedBreaks(true);
        final long start = System.nanoTime();
        v.setText(text);
        measure(v, WIDTH);
        final long layoutMs = (System.nanoTime() - start) / 1_000_000;
        final long draw = drawMs(v);
        final long resizeStart = System.nanoTime();
        measure(v, 520);
        final long resize = (System.nanoTime() - resizeStart) / 1_000_000;
        final int spans = v.getText() instanceof Spanned s ? s.getSpans(0, text.length(), UrlBreaks.Unit.class).length : 0;
        assertEquals(text, v.getText().toString());
        return new long[]{layoutMs, draw, v.getLayout().getLineCount(), spans, resize};
    }
    /** The unfocused Zorro field: first layout, resize, then the focus swap to the plain string (what a tap does). */
    static long[] editableCost(String text, boolean shaped) {
        final EditText v = shaped ? new UrlEditText(ctx()) : new EditText(ctx());
        style(v, WIDTH);
        v.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        final long start = System.nanoTime();
        v.setText(text);
        measure(v, WIDTH);
        final long layoutMs = (System.nanoTime() - start) / 1_000_000;
        final long draw = drawMs(v);
        final long resizeStart = System.nanoTime();
        measure(v, 520);
        final long resize = (System.nanoTime() - resizeStart) / 1_000_000;
        measure(v, WIDTH);        // back to the width a tap happens at: the focus swap and its layout are what is timed
        final long focusStart = System.nanoTime();
        final var root = new android.widget.FrameLayout(ctx());
        root.addView(v);
        v.requestFocus();
        measure(v, WIDTH);
        final long focus = (System.nanoTime() - focusStart) / 1_000_000;
        final int spans = v.getText() instanceof Spanned s ? s.getSpans(0, text.length(), UrlBreaks.Unit.class).length : 0;
        assertEquals(text, v.getText().toString());
        return new long[]{layoutMs, draw, v.getLayout().getLineCount(), spans, resize, focus};
    }

    /** The fixed allowance on top of 1.5x the plain view: the work of one unit per opportunity (a few hundred thousand runs at the maximum), never a multiple of the text. */
    private static long slack(String text) { return text.length() > 100000 ? 1000 : 250; }

    private static void costCase(String name, String text) {
        readOnlyCost("warm up https://example.com/a/b", false);
        final long[] plain1 = readOnlyCost(text, false);
        final long[] shaped = readOnlyCost(text, true);
        final long[] plain2 = readOnlyCost(text, false);
        final long plain = Math.min(plain1[0], plain2[0]), plainResize = Math.min(plain1[4], plain2[4]), plainDraw = Math.min(plain1[1], plain2[1]);
        System.out.println("COST7 read-only " + name + " chars=" + text.length() + " plain[layout=" + plain1[0] + "," + plain2[0] + " resize=" + plain1[4] + "," + plain2[4] + " draw=" + plain1[1] + "," + plain2[1] + " lines=" + plain1[2]
                + "] shaped[layout=" + shaped[0] + " resize=" + shaped[4] + " draw=" + shaped[1] + " lines=" + shaped[2] + " spans=" + shaped[3] + "]");
        assertTrue(name + ": setText+measure+layout of the shaped view stays within 1.5x of the plain view in the same process (" + shaped[0] + " against " + plain + " ms) + " + slack(text) + " ms", shaped[0] <= 1.5 * plain + slack(text));
        assertTrue(name + ": a resize (reshape + layout) as well (" + shaped[4] + " against " + plainResize + " ms)", shaped[4] <= 1.5 * plainResize + slack(text));
        assertTrue(name + ": and the draw (" + shaped[1] + " against " + plainDraw + " ms)", shaped[1] <= 2 * plainDraw + 250);
    }
    private static void editableCostCase(String name, String text) {
        editableCost("warm up https://example.com/a/b", false);
        final long[] plain1 = editableCost(text, false);
        final long[] shaped = editableCost(text, true);
        final long[] plain2 = editableCost(text, false);
        final long plain = Math.min(plain1[0], plain2[0]), plainResize = Math.min(plain1[4], plain2[4]), plainFocus = Math.min(plain1[5], plain2[5]);
        System.out.println("COST7 editable " + name + " chars=" + text.length() + " plain[layout=" + plain1[0] + "," + plain2[0] + " resize=" + plain1[4] + "," + plain2[4] + " focus=" + plain1[5] + "," + plain2[5] + " lines=" + plain1[2]
                + "] shaped[layout=" + shaped[0] + " resize=" + shaped[4] + " focus=" + shaped[5] + " draw=" + shaped[1] + " spans=" + shaped[3] + "]");
        assertTrue(name + ": the unfocused field's first layout stays within 1.5x of a plain EditText (" + shaped[0] + " against " + plain + " ms) + " + slack(text) + " ms", shaped[0] <= 1.5 * plain + slack(text));
        assertTrue(name + ": its resize as well (" + shaped[4] + " against " + plainResize + " ms)", shaped[4] <= 1.5 * plainResize + slack(text));
        assertTrue(name + ": the focus swap lays the plain string out once, which costs what the plain field's own first layout costs (" + shaped[5] + " against " + plain + " ms)", shaped[5] <= 1.5 * plain + slack(text));
    }

    @Test public void readOnlyCostDensePaste32768() { costCase("dense", dense(32768)); }
    @Test public void readOnlyCostProsePaste32768() { costCase("prose", prose(32768)); }
    @Test public void readOnlyCostTinyWordsPaste32768() { costCase("tiny", tiny(32768)); }
    @Test public void readOnlyCostSpacedPaste32768() { costCase("spaced", spaced(32768)); }
    @Test public void readOnlyCostTypicalPaste32768() { costCase("typical", typical(32768)); }
    @Test public void readOnlyCostDenseExternal262144() { costCase("dense", dense(262144)); }
    @Test public void readOnlyCostProseExternal262144() { costCase("prose", prose(262144)); }
    @Test public void readOnlyCostTinyWordsExternal262144() { costCase("tiny", tiny(262144)); }
    @Test public void readOnlyCostSpacedExternal262144() { costCase("spaced", spaced(262144)); }
    @Test public void readOnlyCostTypicalExternal262144() { costCase("typical", typical(262144)); }
    @Test public void editableCostPaste32768() { editableCostCase("dense", dense(32768)); editableCostCase("prose", prose(32768)); editableCostCase("tiny", tiny(32768)); }
    @Test public void editableCostExternal262144Dense() { editableCostCase("dense", dense(262144)); }
    @Test public void editableCostExternal262144Prose() { editableCostCase("prose", prose(262144)); }
    @Test public void editableCostExternal262144Tiny() { editableCostCase("tiny", tiny(262144)); }

    // ------------------------------------------------------------------------------------------------ the span container
    /** A reference text whose units are ordinary spans of an ordinary builder: the container must answer every query as it does. */
    @Test public void shapedTextAnswersEverySpanQueryLikeAnOrdinaryBuilder() {
        final var random = new Random(11);
        final var paintView = readOnly("x", WIDTH, false);
        for (final String text : new String[]{prose(3000), spaced(3000), typical(2500), "", "a"}) {
            final var shaped = (UrlBreaks.Shaped) UrlBreaks.shaped(text, paintView.getPaint(), 300, true);
            final var reference = new SpannableStringBuilder(text);
            for (final Object span : shaped.getSpans(0, text.length(), UrlBreaks.Unit.class)) reference.setSpan(new UrlBreaks.Unit(shaped.getSpanStart(span), shaped.getSpanEnd(span)), shaped.getSpanStart(span), shaped.getSpanEnd(span), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            shaped.setSpan(new StrikethroughSpan(), Math.min(5, text.length()), Math.min(40, text.length()), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            reference.setSpan(new StrikethroughSpan(), Math.min(5, text.length()), Math.min(40, text.length()), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            final Class<?>[] kinds = {UrlBreaks.Unit.class, ReplacementSpan.class, android.text.style.MetricAffectingSpan.class, android.text.style.CharacterStyle.class, Object.class, StrikethroughSpan.class, Spanned.class};
            for (int q = 0; q < 600; q++) {
                final int a = text.isEmpty() ? 0 : random.nextInt(text.length() + 1), b = Math.min(text.length(), a + (random.nextInt(4) == 0 ? 0 : random.nextInt(300)));
                for (final Class<?> kind : kinds) {
                    final Set<String> got = describe(shaped, shaped.getSpans(a, b, kind), false), want = describe(reference, reference.getSpans(a, b, kind), true);
                    if (kind == Object.class) want.removeIf(s -> s.startsWith("U") && false);
                    assertEquals("getSpans(" + a + "," + b + "," + kind.getSimpleName() + ") on text of " + text.length(), stripShape(want), stripShape(got));
                    assertEquals("nextSpanTransition(" + a + "," + b + "," + kind.getSimpleName() + ")", reference.nextSpanTransition(a, b, kind), shaped.nextSpanTransition(a, b, kind));
                }
            }
        }
    }
    private static Set<String> stripShape(Set<String> s) { final var r = new HashSet<>(s); r.removeIf(x -> x.startsWith("S:")); return r; }
    private static Set<String> describe(Spanned text, Object[] spans, boolean ignoreIdentity) {
        final var set = new HashSet<String>();
        for (final Object o : spans) set.add((o instanceof UrlBreaks.Unit ? "U:" : o instanceof UrlBreaks.Shape ? "S:" : "O:") + text.getSpanStart(o) + ":" + text.getSpanEnd(o) + ":" + text.getSpanFlags(o));
        return set;
    }

    @Test public void anInPlaceEditDropsTheUnitsAndTheFieldReshapesAtItsNextMeasure() {
        final var field = new UrlEditText(ctx());
        style(field, WIDTH);
        field.setText("https://example.com/path/segment?alpha=one&beta=two".repeat(8));
        measure(field, WIDTH);
        assertTrue(UrlBreaks.isShaped(field.getText()));
        final int before = ((Spanned) field.getText()).getSpans(0, field.length(), UrlBreaks.Unit.class).length;
        assertTrue(before > 20);
        field.getText().append("/x");
        assertFalse("an edit leaves no stale unit", UrlBreaks.isShaped(field.getText()));
        assertEquals(0, ((Spanned) field.getText()).getSpans(0, field.length(), UrlBreaks.Unit.class).length);
        field.forceLayout();       // an attached field requests this itself (onTextChanged); this field is not attached, so the cached measure would be reused
        measure(field, WIDTH);
        assertTrue("shaped again with the new text, for the field's text width", UrlBreaks.isShaped(field.getText(), WIDTH - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight(), true));
        assertTrue(field.getText().toString().endsWith("two/x"));
        assertEquals(before + 1, ((Spanned) field.getText()).getSpans(0, field.length(), UrlBreaks.Unit.class).length, 3);
    }

    // ------------------------------------------------------------------------------------------------ S-1 hit testing, highlight, long press, keys
    static float[] pointOf(TextView v, int i) {
        final Layout l = v.getLayout();
        final int line = l.getLineForOffset(i);
        final float x = l.getPrimaryHorizontal(i) + (l.getPrimaryHorizontal(i + 1) - l.getPrimaryHorizontal(i)) * 0.25f + v.getTotalPaddingLeft() - v.getScrollX();
        return new float[]{x, (l.getLineTop(line) + l.getLineBottom(line)) / 2f + v.getTotalPaddingTop() - v.getScrollY()};
    }

    static String prims(Layout layout, int[] unit) {
        final var b = new StringBuilder();
        for (int k = unit[0]; k <= unit[1]; k++) b.append(k).append('=').append(layout.getPrimaryHorizontal(k)).append(' ');
        return b.toString();
    }
    static int[] unitsAt(TextView v, int i) {
        for (final int[] u : unitsOf(v)) if (u[0] <= i && i < u[1]) return u;
        return new int[]{-1, -1};
    }

    @Test public void touchedCharacterIsFoundInsideEveryUnitAtEveryLength() {
        int checked = 0;
        for (final String kind : new String[]{"dense", "prose", "tiny", "typical", "spaced"}) for (final int n : new int[]{1500, 32768, 262144}) {
            final String text = kind(kind, n);
            final var v = readOnly(text, WIDTH, true);
            final Layout layout = v.getLayout();
            final var random = new Random(n);
            for (int k = 0; k < 120; k++) {
                final int i = 1 + random.nextInt(text.length() - 2);
                final char c = text.charAt(i);
                if (Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isSurrogate(c) || Character.isSurrogate(text.charAt(i + 1)) || Character.getType(text.charAt(i)) == Character.NON_SPACING_MARK) continue;
                if (layout.getLineForOffset(i) != layout.getLineForOffset(i + 1) || layout.getLineStart(layout.getLineForOffset(i)) == i || layout.getPrimaryHorizontal(i + 1) - layout.getPrimaryHorizontal(i) < 5) continue;   // a line end or start is its own case; a glyph under 5 px has no 25% point the layout's own 1 px rounding leaves unambiguous
                final float[] p = pointOf(v, i);
                assertEquals(kind + " " + n + ": the character under the finger at " + i + " in '" + text.substring(Math.max(0, i - 6), Math.min(text.length(), i + 7)).replace("\n", "\\n").replace("\t", "\\t") + "' units " + ((Spanned) v.getText()).getSpans(i - 1, i + 1, UrlBreaks.Unit.class).length + " line " + layout.getLineForOffset(i) + " x=" + p[0] + " prim(i)=" + layout.getPrimaryHorizontal(i) + " prim(i+1)=" + layout.getPrimaryHorizontal(i + 1) + " unit=" + java.util.Arrays.toString(unitsAt(v, i)) + " lineStart=" + layout.getLineStart(layout.getLineForOffset(i)) + " prims=" + prims(layout, unitsAt(v, i)) + " viaStatic=" + UrlBreaks.offsetForHorizontal(layout, v.getPaint(), v.getText(), layout.getLineForOffset(i), p[0]) + " pad=" + v.getTotalPaddingLeft() + " scroll=" + v.getScrollX(), i, v.getOffsetForPosition(p[0], p[1]));
                // the highlight of a selection of three characters has exactly the width of those characters (the review's "snaps to lines" claim)
                if (k % 6 == 0 && i + 3 < layout.getLineEnd(layout.getLineForOffset(i)) - 1) {
                    final Path path = new Path();
                    layout.getSelectionPath(i, i + 3, path);
                    final RectF r = new RectF();
                    path.computeBounds(r, true);
                    assertEquals(kind + " " + n + ": the highlight of [" + i + "," + (i + 3) + ") starts where the layout puts offset " + i, layout.getPrimaryHorizontal(i), r.left, 1f);
                    assertEquals(kind + " " + n + ": and ends where it puts offset " + (i + 3), layout.getPrimaryHorizontal(i + 3), r.right, 1f);
                }
                checked++;
            }
        }
        System.out.println("TOUCHED-CHARACTERS " + checked);
        assertTrue(checked > 700);
    }

    static int[] longPress(TextView v, int target) {
        final float[] p = pointOf(v, target);
        Selection.removeSelection((Spannable) v.getText());
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
        final long now = SystemClock.uptimeMillis();
        v.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, p[0], p[1], 0));
        ShadowLooper.idleMainLooper(android.view.ViewConfiguration.getLongPressTimeout() + 200, java.util.concurrent.TimeUnit.MILLISECONDS);
        final int[] range = {v.getSelectionStart(), v.getSelectionEnd()};
        v.dispatchTouchEvent(MotionEvent.obtain(now, now + 900, MotionEvent.ACTION_UP, p[0], p[1], 0));
        ShadowLooper.idleMainLooper();
        return range;
    }
    static TextView plainSelectable(String text, int width) {
        final TextView v = new TextView(ctx());
        style(v, width);
        v.setTextIsSelectable(true);
        v.setText(text);
        measure(v, width);
        return v;
    }


    /** The platform's own "selecting" state of a text (what Shift or Select-text leaves on it); the two methods are hidden from the SDK, so reflection. */
    static void selecting(View view, Spannable text, boolean on) {
        try { android.text.method.MetaKeyKeyListener.class.getMethod(on ? "startSelecting" : "stopSelecting", View.class, Spannable.class).invoke(null, view, text); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    @Test public void arrowKeysMoveByOneCharacterInsideAUnitAndKeepTheAnchor() {
        final String text = typical(6000);
        final var shaped = readOnly(text, WIDTH, true);
        final var plain = plainSelectable(text, WIDTH);
        final var sp = (Spannable) shaped.getText();
        final var pp = (Spannable) plain.getText();
        final var random = new Random(3);
        int moves = 0;
        for (int k = 0; k < 60; k++) {
            final int i = 30 + random.nextInt(2000);
            for (final int key : new int[]{KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT}) for (final boolean shift : new boolean[]{false, true}) {
                Selection.setSelection(sp, i); Selection.setSelection(pp, i);
                selecting(shaped, sp, false); selecting(plain, pp, false);
                if (shift) { selecting(shaped, sp, true); selecting(plain, pp, true); }   // the platform's "selecting" state
                final boolean a = shaped.onKeyDown(key, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, key, 0, 0));
                final boolean b = plain.onKeyDown(key, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, key, 0, 0));
                assertEquals("handled i=" + i + " key=" + key + " shift=" + shift, b, a);
                assertEquals("start i=" + i + " key=" + key + " shift=" + shift, plain.getSelectionStart(), shaped.getSelectionStart());
                assertEquals("end i=" + i + " key=" + key + " shift=" + shift, plain.getSelectionEnd(), shaped.getSelectionEnd());
                moves++;
            }
        }
        selecting(shaped, sp, false); selecting(plain, pp, false);
        // the keyboard selection above switched this view to ordinary wrapping (the selection contract); the design wrapping is restored for the control
        selecting(shaped, sp, false);
        Selection.setSelection(sp, 30);
        UrlBreaks.setPlainDisplay(shaped, false);
        measure(shaped, WIDTH);
        assertTrue(units(shaped) > 0);
        // negative control: the platform's own movement on this layout jumps from unit edge to unit edge, so the override is what keeps a step to one character
        int jumps = 0;
        for (int i = 30; i < 600; i++) { Selection.setSelection(sp, i); Selection.moveRight(sp, shaped.getLayout()); if (shaped.getSelectionStart() != i + 1) jumps++; }
        assertTrue("the platform default moved by more than one character at " + jumps + " positions", jumps > 50);
        // a selection is collapsed to its edge by an unshifted arrow and extended from its anchor by a shifted one
        Selection.setSelection(sp, 100, 140);
        shaped.onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, 0, 0));
        assertEquals(100, shaped.getSelectionStart()); assertEquals(100, shaped.getSelectionEnd());
        Selection.setSelection(sp, 100, 140);
        selecting(shaped, sp, true);
        shaped.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, 0, 0));
        selecting(shaped, sp, false);
        assertEquals(100, shaped.getSelectionStart()); assertEquals(141, shaped.getSelectionEnd());
        // Up and Down keep the horizontal position and land on the character at it, not on a unit edge
        final Layout layout = shaped.getLayout();
        for (int line = 1; line < 6; line++) {
            final int from = layout.getLineStart(line) + 7;
            Selection.setSelection(sp, from);
            shaped.onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN, new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 0, 0));
            final int landed = shaped.getSelectionEnd();
            assertEquals("down from " + from + " stays one line below", line + 1, layout.getLineForOffset(landed));
            final float x = layout.getPrimaryHorizontal(from);
            assertTrue("down from " + from + " lands within one character of the same x (" + layout.getPrimaryHorizontal(landed) + " vs " + x + ")", Math.abs(layout.getPrimaryHorizontal(landed) - x) <= shaped.getPaint().getTextSize());
            moves++;
        }
        System.out.println("ARROW-MOVES " + moves);
    }

    /** The outgoing text of a selection made inside coalescing-size text: Copy writes exactly the selected characters. */
    @Test public void copyOfASelectionWritesExactlyTheSelectedCharacters() {
        final String text = prose(40000);
        final var v = readOnly(text, WIDTH, true);
        final var clipboard = (ClipboardManager) v.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        for (final int[] range : new int[][]{{3, 9}, {1000, 1013}, {20000, 20217}, {39000, 39999}}) {
            Selection.setSelection((Spannable) v.getText(), range[0], range[1]);
            assertTrue(v.onTextContextMenuItem(android.R.id.copy));
            assertEquals(text.substring(range[0], range[1]), clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        }
    }



    // ------------------------------------------------------------------------------------------------ whole-window helpers
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};

    /** The real window of a bottom sheet dialog: its decor is the full screen (EXACTLY both ways), and the sheet's behavior is settled in the expanded state. */
    static void layoutWindow(android.app.Dialog dialog, int width, int height) {
        final View root = dialog.getWindow().getDecorView();
        final View frame = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        for (int pass = 0; pass < 6; pass++) {
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, width, height);
            if (frame != null && pass == 1) com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame).setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
            ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
    }
    /** Bounds of {@code view} in the window (decor) coordinates, following every parent's position and scroll. */
    static android.graphics.Rect inWindow(View view, View decor) {
        int left = 0, top = 0;
        View v = view;
        while (v != decor && v.getParent() instanceof ViewGroup parent) { left += v.getLeft() - parent.getScrollX() + Math.round(v.getTranslationX()); top += v.getTop() - parent.getScrollY() + Math.round(v.getTranslationY()); v = parent; }
        return new android.graphics.Rect(left, top, left + view.getWidth(), top + view.getHeight());
    }
    static androidx.core.widget.NestedScrollView findNested(View view) {
        if (view instanceof androidx.core.widget.NestedScrollView n) return n;
        if (view instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { final var found = findNested(g.getChildAt(i)); if (found != null) return found; }
        return null;
    }
    static java.io.File renders() {
        final var dir = new java.io.File("build/actual-cleaning-renders");
        dir.mkdirs();
        return dir;
    }
    static void savePng(android.app.Dialog dialog, int w, int h, String name) throws java.io.IOException {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFF808080);       // the scrim colour of the host: the window's own transparent area shows as grey
        dialog.getWindow().getDecorView().draw(new Canvas(bitmap));
        try (var out = new java.io.FileOutputStream(new java.io.File(renders(), name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)); }
        finally { bitmap.recycle(); }
    }

    // ------------------------------------------------------------------------------------------------ explain sheet: Done inside the expanded window
    /**
     * Both skins, four locales, six profiles: in the REAL window (full-screen decor, expanded behavior) the sheet is inside the window, its pinned Done button lies
     * completely inside it (48 dp tall) and a real touch on it dismisses the sheet; the body scrolls so that its first line is visible at the top and its last line
     * at the bottom while Done stays where it is. Frames of the window at the top and at the bottom of the body are written for inspection.
     */
    @Test public void explainSheetKeepsDoneInsideTheExpandedWindowAndTheWholeBodyReachable() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int cells = 0, scrolling = 0;
        for (final var skin : Appearance.Skin.values()) for (final String locale : LOCALES) for (int profile = 0; profile < 6; profile++) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.LIGHT);
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.RULE);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                final String cell = skin + " " + locale + " p" + profile;
                assertTrue(cell, CleaningTestRows.reveal(activity, 0).findViewById(R.id.cleaning_parameter_explanation).performClick());
                final var dialog = ShadowDialog.getLatestDialog();
                assertNotNull(cell, dialog);
                assertTrue(cell, dialog.isShowing());
                final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                final float density = 2f;
                layoutWindow(dialog, w, h);
                final View decor = dialog.getWindow().getDecorView();
                final View frame = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                assertEquals(cell + ": the sheet is expanded", com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED, com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame).getState());
                final var sheet = inWindow(frame, decor);
                assertTrue(cell + ": the sheet lies inside the window " + sheet + " in " + w + "x" + h, sheet.left >= 0 && sheet.top >= 0 && sheet.right <= w && sheet.bottom <= h);
                final View done = dialog.findViewById(R.id.explain_done);
                final var doneBox = inWindow(done, decor);
                assertTrue(cell + ": Done lies completely inside the window " + doneBox, doneBox.left >= 0 && doneBox.top >= 0 && doneBox.right <= w && doneBox.bottom <= h);
                assertTrue(cell + ": Done is a 48dp target (" + doneBox.height() / density + "dp)", doneBox.height() >= 48 * density);
                assertTrue(cell + ": Done is inside the sheet", doneBox.top >= sheet.top && doneBox.bottom <= sheet.bottom);
                final var scroll = findNested(frame);
                final var column = scroll.getChildAt(0);
                final var viewport = inWindow(scroll, decor);
                assertTrue(cell + ": the body viewport does not overlap Done", viewport.bottom <= doneBox.top);
                // the top of the body
                scroll.scrollTo(0, 0);
                ShadowLooper.idleMainLooper();
                final var first = inWindow(((ViewGroup) column).getChildAt(0), decor);
                assertTrue(cell + ": the first body row is inside the viewport at the top " + first + " in " + viewport, first.top >= viewport.top - 1 && first.top < viewport.bottom);
                savePng(dialog, w, h, "c7-" + skin.name().toLowerCase() + "-" + locale + "-" + profile + "-explain-top");
                final int overflow = column.getHeight() - scroll.getHeight();
                if (overflow > 0) {
                    scrolling++;
                    scroll.scrollTo(0, overflow);
                    ShadowLooper.idleMainLooper();
                    assertEquals(cell + ": the body scrolls to its end", overflow, scroll.getScrollY());
                    final var lastRow = ((ViewGroup) column).getChildAt(((ViewGroup) column).getChildCount() - 1);
                    final var last = inWindow(lastRow, decor);
                    assertTrue(cell + ": the last body row is inside the viewport at the end " + last + " in " + viewport, last.bottom <= viewport.bottom + 1 && last.bottom > viewport.top);
                    assertEquals(cell + ": Done stays where it is while the body scrolls", doneBox, inWindow(done, decor));
                    savePng(dialog, w, h, "c7-" + skin.name().toLowerCase() + "-" + locale + "-" + profile + "-explain-bottom");
                }
                // a real touch on Done dismisses the sheet
                final long now = SystemClock.uptimeMillis();
                final float x = doneBox.exactCenterX(), y = doneBox.exactCenterY();
                decor.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0));
                decor.dispatchTouchEvent(MotionEvent.obtain(now, now + 60, MotionEvent.ACTION_UP, x, y, 0));
                ShadowLooper.idleMainLooper(600, java.util.concurrent.TimeUnit.MILLISECONDS);
                assertFalse(cell + ": a real touch on Done dismissed the sheet", dialog.isShowing());
                cells++;
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("EXPLAIN-WINDOW cells=" + cells + " scrolling=" + scrolling);
        assertEquals(48, cells);
    }

    // ------------------------------------------------------------------------------------------------ route sheet: window, pinned actions, N-6 fill
    private static int pixelInside(android.app.Dialog dialog, View target, int w, int h, android.graphics.Rect box) {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        dialog.getWindow().getDecorView().draw(new Canvas(bitmap));
        final int pixel = bitmap.getPixel(Math.min(w - 1, box.left + Math.max(10, box.width() / 14)), Math.min(h - 1, box.centerY()));
        bitmap.recycle();
        return pixel;
    }

    /**
     * N-6: Cancel's fill is the design surface (cream, ink-dark in dark mode), not Material's elevation overlay; in the real window, light and dark, three profiles.
     * Both buttons lie inside the window. The cause (an overlay of about 13% ink over a colorSurface fill inside the sheet's high elevation) was reproduced before the fix.
     */
    @Test public void routeSheetCancelDrawsTheDesignSurfaceAndBothActionsAreInsideTheWindow() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int cells = 0;
        for (final var mode : Appearance.Mode.values()) if (mode != Appearance.Mode.SYSTEM) for (final String locale : new String[]{"en", "es", "ru"}) for (int profile : new int[]{0, 1, 2, 4}) {
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.ZORRO, mode);
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                final String cell = mode + " " + locale + " p" + profile;
                final View open = activity.findViewById(R.id.action_preview);
                assertTrue(cell, open.performClick());
                final var dialog = ShadowDialog.getLatestDialog();
                final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                layoutWindow(dialog, w, h);
                final View decor = dialog.getWindow().getDecorView();
                final var cancel = dialog.findViewById(R.id.route_sheet_cancel);
                final var confirm = dialog.findViewById(R.id.route_sheet_confirm);
                for (final View action : new View[]{confirm, cancel}) {
                    final var box = inWindow(action, decor);
                    assertTrue(cell + ": " + action.getId() + " inside the window " + box, box.left >= 0 && box.top >= 0 && box.right <= w && box.bottom <= h);
                    assertTrue(cell + ": 48dp target", box.height() >= 96);
                }
                final int expected = activity.getColor(R.color.e_surface);
                final int fill = pixelInside(dialog, cancel, w, h, inWindow(cancel, decor));
                assertEquals(cell + ": Cancel's fill is the design surface " + Integer.toHexString(expected) + ", not " + Integer.toHexString(fill), expected, fill);
                assertFalse(cell + ": Cancel is not focused, pressed or hovered (the grey was not a state layer)", cancel.isFocused() || cancel.isPressed() || cancel.isHovered());
                if (profile == 1 && mode == Appearance.Mode.LIGHT && locale.equals("es")) savePng(dialog, w, h, "c7-zorro-light-es-1-route-window");
                if (profile == 2 && mode == Appearance.Mode.DARK && locale.equals("ru")) savePng(dialog, w, h, "c7-zorro-dark-ru-2-route-window");
                dialog.dismiss();
                cells++;
            } finally { controller.pause().stop().destroy(); }
        }
        assertEquals(24, cells);
    }

    // ------------------------------------------------------------------------------------------------ D-2 wide dock: whole buttons wrap, never their text
    @Test public void wideDockWrapsWholeButtonsAndKeepsEveryOpenPhraseOnOneLine() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final String onion = ActualCleaningCycle4HostTest.syntheticOnion();
        int cells = 0, ownRow = 0, sweeps = 0;
        for (final String locale : LOCALES) for (int profile : new int[]{3, 4}) for (final String route : new String[]{"direct", "tor", "i2p", "onion"}) {
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(application, route.equals("tor")));
            final String url = route.equals("i2p") ? "http://synthetic.i2p/page?utm_source=a&id=3" : route.equals("onion") ? "http://" + onion + "/page?utm_source=a&id=3" : ActualCleaningHostTest.CLEAN;
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, url);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                final String cell = "wide " + locale + " p" + profile + " " + route;
                final var open = (com.google.android.material.button.MaterialButton) activity.findViewById(R.id.action_preview);
                final String full = activity.getString(route.equals("i2p") ? R.string.design_open_via_i2p : route.equals("direct") ? R.string.design_open_via_direct : R.string.design_open_via_tor);
                final View dock = activity.findViewById(R.id.clean_dock);
                assertTrue(cell + ": the wide dock is shown", open.isShown() && dock.isShown());
                final float density = 2f;
                // grow and shrink: the dock is re-measured at many widths; at each the whole phrase is one line and the Flow has moved whole buttons only
                for (final int dp : new int[]{900, 640, 1280, 760, 600, 1100, 900}) {
                    for (int pass = 0; pass < 4; pass++) {      // what the window does: measure and lay out again while a layout listener asks for another pass
                        dock.measure(View.MeasureSpec.makeMeasureSpec(Math.round(dp * density), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                        dock.layout(0, 0, Math.round(dp * density), dock.getMeasuredHeight());
                        ShadowLooper.idleMainLooper();
                    }
                    final String at = cell + " at " + dp + "dp";
                    assertEquals(at + ": the whole phrase with its verb", full, open.getText().toString());
                    assertEquals(at + ": one line (maxLines=" + open.getMaxLines() + " width=" + open.getWidth() + " ellipsize=" + open.getEllipsize() + " hMeasured=" + open.getMeasuredWidth() + " copy=" + dock.findViewById(R.id.action_copy).getWidth() + " share=" + dock.findViewById(R.id.action_share).getWidth() + " dock=" + dock.getWidth() + " text=" + open.getText() + " layoutWidth=" + open.getLayout().getWidth() + " lineWidth=" + open.getLayout().getLineWidth(0) + " padL=" + open.getPaddingLeft() + " padR=" + open.getPaddingRight() + " icon=" + open.getIconSize() + "+" + open.getIconPadding() + " textPx=" + open.getPaint().measureText(open.getText().toString()) + " dockPad=" + dock.getPaddingLeft() + "," + dock.getPaddingRight() + " rows(top copy/share/open)=" + dock.findViewById(R.id.action_copy).getTop() + "/" + dock.findViewById(R.id.action_share).getTop() + "/" + open.getTop() + " lefts=" + dock.findViewById(R.id.action_copy).getLeft() + "/" + dock.findViewById(R.id.action_share).getLeft() + "/" + open.getLeft() + " insets=" + open.getInsetLeft() + "," + open.getInsetRight() + " lp=" + open.getLayoutParams().width + " maxWidth=" + open.getMaxWidth() + " lpClass=" + open.getLayoutParams().getClass().getSimpleName() + " cl=" + ((androidx.constraintlayout.widget.ConstraintLayout.LayoutParams) open.getLayoutParams()).matchConstraintMaxWidth + "/" + ((androidx.constraintlayout.widget.ConstraintLayout.LayoutParams) open.getLayoutParams()).constrainedWidth + " flowW=" + dock.findViewById(R.id.clean_dock_flow).getWidth() + ")", 1, open.getLineCount());
                    assertEquals(at + ": no ellipsis", 0, open.getLayout().getEllipsisCount(0));
                    assertEquals(at + ": maxLines", 1, open.getMaxLines());
                    assertNotNull(at + ": the route glyph", open.getIcon());
                    assertTrue(at + ": a 48dp target (" + open.getHeight() / density + "dp)", open.getHeight() >= 48 * density);
                    assertTrue(at + ": the text fits the button", open.getLayout().getLineWidth(0) <= open.getWidth() - open.getPaddingLeft() - open.getPaddingRight() - open.getIconSize() - open.getIconPadding() + 1);
                    for (final int id : new int[]{R.id.action_copy, R.id.action_share, R.id.action_preview}) {
                        final var b = (com.google.android.material.button.MaterialButton) dock.findViewById(id);
                        assertTrue(at + ": button " + id + " is inside the dock [" + b.getLeft() + "," + b.getRight() + "] of " + dock.getWidth(), b.getLeft() >= 0 && b.getRight() <= dock.getWidth());
                        assertEquals(at + ": button " + id + " keeps one line", 1, b.getLineCount());
                    }
                    final boolean alone = open.getTop() > ((View) dock.findViewById(R.id.action_copy)).getBottom() - 1;
                    if (alone && open.getLeft() >= 0) ownRow++;
                    sweeps++;
                }
                dock.measure(View.MeasureSpec.makeMeasureSpec(ActualCleaningHostTest.PROFILES[profile][0] * 2, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                cells++;
                if (profile == 4 && route.equals("tor")) {
                    // the real screen at 200%: the frame is written for inspection
                    ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                    ActualCleaningHostTest.capture(activity, activity.findViewById(android.R.id.content), profile, new java.io.File(renders(), "c7-zorro-light-" + locale + "-4-wide-dock.png"));
                }
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("WIDE-DOCK cells=" + cells + " sweeps=" + sweeps + " openOnItsOwnRow=" + ownRow);
        assertEquals(32, cells);
    }

    // ------------------------------------------------------------------------------------------------ N-5 note names the visible Undo label
    @Test public void explainNoteNamesTheVisibleUndoLabelInEveryLocale() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final String locale : LOCALES) for (final var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, locale, 0, skin, Appearance.Mode.LIGHT);
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, 0, 3);
                final String visible = activity.getString(R.string.design_undo_short);
                final String note = activity.getString(R.string.design_explain_choice_note);
                assertTrue(locale + " " + skin + ": the note '" + note + "' names the visible Undo label '" + visible + "'", note.contains(visible));
                // the label is really the visible text of the Undo command in that skin
                final View undo = activity.findViewById(R.id.action_undo);
                assertNotNull(undo);
                final var texts = new ArrayList<String>();
                collectTexts(undo, texts);
                assertTrue(locale + " " + skin + ": the Undo command shows '" + visible + "' (" + texts + ")", texts.contains(visible) || undo instanceof TextView t && t.getText().toString().equals(visible));
            } finally { controller.pause().stop().destroy(); }
        }
    }
    static void collectTexts(View view, List<String> out) {
        if (view instanceof TextView t) out.add(t.getText().toString());
        if (view instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) collectTexts(g.getChildAt(i), out);
    }


    /**
     * The route sheet keeps one short verb, its route glyph, a full accessible name and the pinned selected-route caption at every width.
     * Returns the visible button label line count (always 1).
     */
    static int assertConfirmShowsRoute(String cell, android.app.Dialog dialog, PurlActivity activity, String full, boolean i2p, boolean tor) {
        final var confirm = (com.google.android.material.button.MaterialButton) dialog.findViewById(R.id.route_sheet_confirm);
        final var caption = (TextView) dialog.findViewById(R.id.route_sheet_open_route);
        assertNotNull(cell + ": the route glyph", confirm.getIcon());
        assertNotNull(cell, confirm.getLayout());
        assertEquals(cell + ": the confirm is a one-line label by definition (cycle 8)", 1, confirm.getMaxLines());
        assertEquals(cell + ": one line, no ellipsis", 1, confirm.getLayout().getLineCount());
        assertEquals(cell, 0, confirm.getLayout().getEllipsisCount(0));
        assertTrue(cell + ": a 48dp target", confirm.getHeight() >= 96);
        assertTrue(cell + ": the label fits the button", confirm.getLayout().getLineWidth(0) <= confirm.getWidth() - confirm.getPaddingLeft() - confirm.getPaddingRight() - confirm.getIconSize() - confirm.getIconPadding() + 1);
        assertEquals(cell + ": the visible command is the short verb", activity.getString(R.string.appearance_open), confirm.getText().toString());
        assertEquals(cell + ": the accessible name retains the route", full, String.valueOf(confirm.getContentDescription()));
        assertEquals(cell + ": selected route remains visible", View.VISIBLE, caption.getVisibility());
        final String route = activity.getString(i2p ? R.string.design_route_i2p : tor ? R.string.archive_route_tor : R.string.archive_route_direct);
        assertEquals(cell + ": caption names the route", activity.getString(R.string.design_open_route_caption, route), caption.getText().toString());
        assertTrue(cell + ": route caption above the action", caption.getBottom() <= ((View) confirm.getParent()).getTop());
        return 1;
    }

    // ------------------------------------------------------------------------------------------------ D-1 compact confirm
    /**
     * Every locale/route keeps the short verb with its pinned route caption across resize.
     * The full route remains available without a width-dependent verbose confirmation label.
     */
    @Test public void confirmStaysShortWithPinnedRouteAcrossResize() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final var compact = new java.util.TreeSet<String>();
        int cells = 0;
        for (final String locale : LOCALES) for (final String route : new String[]{"direct", "tor", "i2p"}) {
            ActualCleaningHostTest.select(application, locale, 2, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(application, route.equals("tor")));
            final String url = route.equals("i2p") ? "http://synthetic.i2p/page?utm_source=a&id=3" : ActualCleaningHostTest.CLEAN;
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, url);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, 2, 3);
                assertTrue(activity.findViewById(R.id.action_preview).performClick());
                final var dialog = ShadowDialog.getLatestDialog();
                final String full = activity.getString(route.equals("i2p") ? R.string.design_open_via_i2p : route.equals("direct") ? R.string.design_open_via_direct : R.string.design_open_via_tor);
                final String cell = locale + " " + route;
                layoutWindow(dialog, 640, 960);
                final var confirm = (com.google.android.material.button.MaterialButton) dialog.findViewById(R.id.route_sheet_confirm);
                assertConfirmShowsRoute(cell + " 320dp", dialog, activity, full, route.equals("i2p"), route.equals("tor"));
                final boolean wasCompact = !confirm.getText().toString().equals(full);
                if (wasCompact) compact.add(cell);
                final var caption = dialog.findViewById(R.id.route_sheet_open_route);
                if (wasCompact) {
                    final var box = inWindow(caption, dialog.getWindow().getDecorView());
                    final var button = inWindow(confirm, dialog.getWindow().getDecorView());
                    assertTrue(cell + ": the caption and the button are both inside the window " + box + " " + button, box.top >= 0 && button.bottom <= 960 && box.bottom <= button.top);
                    savePng(dialog, 640, 960, "c7-zorro-light-" + locale + "-2-route-" + route + "-compact-confirm");
                }
                // grow / shrink: the sheet itself is widened (an open sheet keeps its width in the host, so its content width is changed directly) and narrowed again
                final View sheetRoot = (View) confirm.getParent().getParent();
                final var params = sheetRoot.getLayoutParams();
                final int originalWidth = params.width;
                params.width = 1200;
                sheetRoot.setLayoutParams(params);
                layoutWindow(dialog, 1600, 1800);
                assertConfirmShowsRoute(cell + " wide sheet", dialog, activity, full, route.equals("i2p"), route.equals("tor"));
                assertEquals(cell + ": Open stays short at wide sizes", activity.getString(R.string.appearance_open), confirm.getText().toString());
                params.width = originalWidth;
                sheetRoot.setLayoutParams(params);
                layoutWindow(dialog, 640, 960);
                assertConfirmShowsRoute(cell + " 320dp again", dialog, activity, full, route.equals("i2p"), route.equals("tor"));
                assertEquals(cell + ": the same form at the same size", wasCompact, !confirm.getText().toString().equals(full));
                // a route change on a sheet that can change it re-decides from the new phrase
                cells++;
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("COMPACT-CONFIRM-FORMS cells=" + cells + " compactForm=" + compact);
        assertEquals(12, cells);
        assertEquals("Every locale/route keeps the short command and route caption", 12, compact.size());
    }

    // ------------------------------------------------------------------------------------------------ whole Activity at the external maximum
    /**
     * The whole production Activity with an external share of 262,144 characters (what ShareActivity admits: any EXTRA_TEXT), both skins, a typical dense link and prose: launch
     * plus the layout passes, every shaped view carries the exact text, and the time is recorded (host, one machine; not a device cost claim). The session keeps the source as given.
     */
    private void wholeActivity(Appearance.Skin skin, String kind, int length) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, skin, Appearance.Mode.LIGHT);
        final String text = "https://example.com/" + kind(kind, length - 20);
        final long start = System.nanoTime();
        final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, text);
        try {
            final PurlActivity activity = controller.get();
            final long launchMs = (System.nanoTime() - start) / 1_000_000;
            ActualCleaningCycle5HostTest.layout(activity, 0, 3);
            final long totalMs = (System.nanoTime() - start) / 1_000_000;
            final var original = (TextView) activity.findViewById(R.id.original_view);
            final TextView base = (TextView) activity.findViewById(R.id.base_url);
            final String cell = skin + " " + kind + " " + length;
            System.out.println("ACTIVITY-EXTERNAL " + cell + " launchMs=" + launchMs + " launchAndLayoutMs=" + totalMs + " originalShown=" + (original != null && original.isShown()) + " originalSpans="
                    + (original != null && original.getText() instanceof Spanned sp ? sp.getSpans(0, original.length(), UrlBreaks.Unit.class).length : -1) + " baseChars=" + (base == null ? -1 : base.length()));
            if (original != null) assertTrue(cell + ": the original view holds the exact text or is not shown", original.getText().toString().equals(text) || !original.isShown());
            assertNotNull(base);
            assertTrue(cell + ": the edited field holds the cleaned link", base.length() > 0);
        } finally { controller.pause().stop().destroy(); }
    }
    @Test public void wholeActivityZorroDense262144() throws Exception { wholeActivity(Appearance.Skin.ZORRO, "dense", 262144); }
    @Test public void wholeActivityZorroProse262144() throws Exception { wholeActivity(Appearance.Skin.ZORRO, "prose", 262144); }
    @Test public void wholeActivityClearProse262144() throws Exception { wholeActivity(Appearance.Skin.CLEAR, "prose", 262144); }
    @Test public void wholeActivityClearDense262144() throws Exception { wholeActivity(Appearance.Skin.CLEAR, "dense", 262144); }
    @Test public void wholeActivityClearDense32768() throws Exception { wholeActivity(Appearance.Skin.CLEAR, "dense", 32768); }

    // ------------------------------------------------------------------------------------------------ zero-width probe guard keeps the field's behaviour
    /**
     * The guard (a zero-width probe is answered with one line; a never-measured view builds no layout) must not change anything a field does: after a probe and a real measure
     * the layout equals a plain EditText's, text/selection/hint/inputType/listeners/clipboard are untouched. Checked for Clear's PlainUrlEditText against a framework
     * EditText, and for both Url views against their own unprobed copy.
     */
    @Test public void zeroWidthProbeGuardPreservesFieldBehaviour() {
        final String text = dense(6000);
        final var plain = new EditText(ctx());
        final var guarded = new PlainUrlEditText(ctx());
        final var changes = new int[1];
        for (final EditText e : new EditText[]{plain, guarded}) {
            style(e, 700);
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            e.setHint("hint text");
            e.setTypeface(android.graphics.Typeface.MONOSPACE);
        }
        guarded.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { changes[0]++; }
            public void afterTextChanged(android.text.Editable s) { }
        });
        assertEquals("the hint is kept", "hint text", guarded.getHint().toString());
        for (final EditText e : new EditText[]{plain, guarded}) e.setText(text);
        assertEquals("the text watcher is called", 1, changes[0]);
        // a zero-width probe (a parent sizing a column), then the real measures
        final long start = System.nanoTime();
        guarded.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        assertTrue("the probe is cheap", (System.nanoTime() - start) / 1_000_000 < 500);
        assertNull("the probe built no layout", guarded.getLayout());
        for (final EditText e : new EditText[]{plain, guarded}) measure(e, 700);
        assertEquals("the same layout as the framework EditText", plain.getLayout().getLineCount(), guarded.getLayout().getLineCount());
        assertEquals(plain.getMeasuredHeight(), guarded.getMeasuredHeight());
        for (final EditText e : new EditText[]{plain, guarded}) { e.setSelection(10, 40); }
        assertEquals(plain.getSelectionStart(), guarded.getSelectionStart());
        assertEquals(plain.getSelectionEnd(), guarded.getSelectionEnd());
        assertEquals(plain.getInputType(), guarded.getInputType());
        final var clipboard = (ClipboardManager) guarded.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        assertTrue(guarded.onTextContextMenuItem(android.R.id.copy));
        assertEquals(text.substring(10, 40), clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        // the Url views: a probe, then the real measure, gives what an unprobed copy gives
        final var probed = readOnlyNoMeasure(text);
        probed.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        measure(probed, 700);
        assertEquals(readOnly(text, 700, false).getLayout().getLineCount(), probed.getLayout().getLineCount());
        assertEquals(text, probed.getText().toString());
    }
    static UrlTextView readOnlyNoMeasure(String text) {
        final var v = new UrlTextView(ctx());
        style(v, 700);
        v.setExtendedBreaks(true);
        v.setText(text);
        return v;
    }

    /**
     * Cycle 8: the field no longer keeps a record of earlier measures (the Cleaning columns are measured once at their final width, see ColumnLayout); whatever sequence of widths a
     * parent might still ask, at layout time it has the layout of its real width, exactly the size it measured and the framework EditText's lines at that width, also after a text change.
     */
    @Test public void clearFieldAfterAnySequenceOfMeasuresHasTheFrameworkLayoutOfTheRealWidth() {
        final String text = dense(9000);
        final var guarded = new PlainUrlEditText(ctx());
        final var plain = new EditText(ctx());
        for (final EditText e : new EditText[]{guarded, plain}) {
            style(e, 694);
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            e.setTypeface(android.graphics.Typeface.MONOSPACE);
            e.setLineSpacing(0, 1.3f);
            e.setText(text);
        }
        final int[] widths = {694, 1152, 480, 694, 1152, 480, 694, 480};        // the probes of one pass and the next, ending on a probe
        for (final int w : widths) {
            guarded.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            guarded.forceLayout();
        }
        // the final, real width: measured, then laid out
        guarded.measure(View.MeasureSpec.makeMeasureSpec(694, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int measuredHeight = guarded.getMeasuredHeight();
        guarded.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));      // a probe after it
        guarded.measure(View.MeasureSpec.makeMeasureSpec(694, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));      // the real width again
        assertEquals("the same measured size every time", measuredHeight, guarded.getMeasuredHeight());
        guarded.layout(0, 0, 694, measuredHeight);
        plain.measure(View.MeasureSpec.makeMeasureSpec(694, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        plain.layout(0, 0, 694, plain.getMeasuredHeight());
        assertEquals("the layout of the real width", 694 - guarded.getCompoundPaddingLeft() - guarded.getCompoundPaddingRight(), guarded.getLayout().getWidth());
        assertEquals("the framework field's height at that width", plain.getMeasuredHeight(), guarded.getMeasuredHeight());
        assertArrayEquals("the framework field's lines", lineEnds(plain), lineEnds(guarded));
        // a text change: the new text is laid out as the framework field lays it out
        guarded.setText(dense(9000) + "/changed/tail");
        plain.setText(dense(9000) + "/changed/tail");
        guarded.measure(View.MeasureSpec.makeMeasureSpec(694, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        plain.measure(View.MeasureSpec.makeMeasureSpec(694, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        guarded.layout(0, 0, 694, guarded.getMeasuredHeight());
        plain.layout(0, 0, 694, plain.getMeasuredHeight());
        assertEquals(plain.getMeasuredHeight(), guarded.getMeasuredHeight());
        assertArrayEquals(lineEnds(plain), lineEnds(guarded));
        assertTrue(guarded.getText().toString().endsWith("/changed/tail"));
    }
    static int[] lineEnds(TextView v) { final Layout l = v.getLayout(); final int[] e = new int[l.getLineCount()]; for (int i = 0; i < e.length; i++) e[i] = l.getLineEnd(i); return e; }
}
