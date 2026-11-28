package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.Layout;
import android.text.Spanned;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.*;

/**
 * Cycle-5 regressions for the URL-cleaning editor (PurlActivity): the Clear legend/scroll defect (B-1), the Zorro route-sheet glyph (E-1), the
 * unbounded-length display rule and its cost (X-1), parameter values that break only where the skin allows (X-2), and the touch / stale-shape paths of
 * the Zorro editable field. Real production Activity and views, synthetic URLs only. Host evidence: Robolectric NATIVE graphics (real Skia/minikin text
 * on this Linux host's fonts), not a device, IME, TalkBack or provider.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle5HostTest {
    private static final String CLEAN = ActualCleaningHostTest.CLEAN;
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final String DELIMITERS = "-./?&#=_";

    static ActivityController<PurlActivity> launch(Application application, String extra, String value) {
        final var intent = new Intent(application, PurlActivity.class);
        if (extra != null) intent.putExtra(extra, value);
        return Robolectric.buildActivity(PurlActivity.class, intent).setup();
    }

    static void layout(PurlActivity activity, int profile, int passes) {
        for (int i = 0; i < passes; i++) ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
    }

    // ------------------------------------------------------------------------------------------------ B-1 legend / stale scroll
    /** The drawn ink rows of {@code view} (background removed) at its current scroll; {first, last}, or {-1,-1} when nothing is drawn. */
    private static int[] ink(EditText view) {
        final var background = view.getBackground();
        view.setBackground(null);
        final var bitmap = Bitmap.createBitmap(Math.max(1, view.getWidth()), Math.max(1, view.getHeight()), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        int first = -1, last = -1;
        for (int y = 0; y < bitmap.getHeight(); y++) {
            boolean row = false;
            for (int x = 0; x < bitmap.getWidth() && !row; x++) row = bitmap.getPixel(x, y) >>> 24 != 0;
            if (row) { if (first < 0) first = y; last = y; }
        }
        bitmap.recycle();
        view.setBackground(background);
        return new int[]{first, last};
    }

    private static int[] pixels(EditText view) {
        final var background = view.getBackground();
        view.setBackground(null);
        final var bitmap = Bitmap.createBitmap(Math.max(1, view.getWidth()), Math.max(1, view.getHeight()), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        final int[] all = new int[bitmap.getWidth() * bitmap.getHeight()];
        bitmap.getPixels(all, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
        bitmap.recycle();
        view.setBackground(background);
        return all;
    }

    /**
     * Clear's outlined fields: the whole first line (or hint) is drawn below the border legend, nothing is scrolled out of view, and the layout is stable
     * across repeated passes. The old check only compared the bottom of the ink, which a hint clipped at the TOP also passes.
     */
    @Test public void clearFieldsDrawTheirWholeFirstLineBelowTheLabelWithNoStaleScroll() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int checked = 0;
        for (String locale : LOCALES) for (int profile : new int[]{0, 1, 2, 3, 4, 5}) for (int kind = 0; kind < 4; kind++) {
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final boolean entry = kind >= 2;
            final var controller = entry ? launch(application, null, null) : launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final var field = (EditText) activity.findViewById(entry ? R.id.original_url : R.id.base_url);
                final TextView label = activity.findViewById(entry ? R.id.entry_legend : R.id.cleaning_output_label);
                if (kind == 1) field.setText("");                                  // the cleaned link erased to its hint
                if (kind == 3) field.setText(ActualCleaningHostTest.CLEAN);         // typed entry text
                layout(activity, profile, 1);
                final String cell = "clear " + locale + " p" + profile + " " + (entry ? "entry" : "output") + " kind" + kind;
                assertTrue(cell, field.isShown() && label.isShown());
                if (!entry) {
                    assertEquals(cell, field.getId(), label.getLabelFor());
                    final int[] labelAt = new int[2], fieldAt = new int[2];
                    label.getLocationInWindow(labelAt);
                    field.getLocationInWindow(fieldAt);
                    assertTrue(cell, labelAt[1] + label.getHeight() <= fieldAt[1]);
                }
                final int padTop = field.getPaddingTop(), height = field.getHeight(), scroll = field.getScrollY();
                final int[] first = ink(field);
                // stable: more passes change neither the box, the padding nor the scroll
                layout(activity, profile, 2);
                assertEquals(cell + ": padding stable", padTop, field.getPaddingTop());
                assertEquals(cell + ": height stable", height, field.getHeight());
                assertEquals(cell + ": scroll stable", scroll, field.getScrollY());
                final Layout textLayout = field.getLayout();
                final int visible = field.getHeight() - field.getExtendedPaddingTop() - field.getExtendedPaddingBottom();
                final boolean showsHint = field.getText().length() == 0;
                assertTrue(cell + ": the first text line fits its box", showsHint || textLayout.getLineBottom(0) <= visible);
                assertEquals(cell + ": nothing is scrolled out of view", 0, field.getScrollY());
                // the same pixels as with the scroll forced to zero: no row is hidden
                final int[] before = pixels(field);
                field.scrollTo(0, 0);
                assertArrayEquals(cell + ": drawn pixels equal the unscrolled drawing", pixels(field), before);
                // the first line starts below the legend and ends inside the box (Clear's empty entry field shows its legend instead of a hint)
                if (field.getText().length() == 0 && (field.getHint() == null || field.getHint().length() == 0)) { checked++; continue; }
                final int[] now = ink(field);
                assertTrue(cell + ": first line is drawn", now[0] >= 0);
                assertEquals(cell + ": ink top", first[0], now[0]);
                if (entry) assertTrue(cell + ": the first line clears the legend",
                        label.getParent() != field.getParent() || now[0] >= label.getBottom() - field.getTop());
                assertTrue(cell + ": the first row of ink is the first line (top within one line of the padding)", now[0] >= padTop && now[0] <= padTop + field.getLineHeight());
                assertTrue(cell + ": the last ink row is inside the box", now[1] < field.getHeight() - field.getExtendedPaddingBottom() + 1);
                checked++;
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("CLEAR-FIELDS checked=" + checked);
        assertTrue(checked >= 80);
    }

    static float[] revealShapedPoint(UrlEditText field, int offset) {
        final float[] before = shapedPoint(field, offset);
        if (before[1] >= field.getTotalPaddingTop() && before[1] <= field.getHeight() - field.getTotalPaddingBottom()) return before;
        field.bringPointIntoView(offset);
        return shapedPoint(field, offset);
    }

    // ------------------------------------------------------------------------------------------------ E-1 route glyph
    private static boolean[] mask(Drawable drawable) {
        final int size = 96;
        final Drawable copy = drawable.getConstantState() == null ? drawable : drawable.getConstantState().newDrawable().mutate();
        copy.setBounds(0, 0, size, size);
        final var bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        copy.draw(new Canvas(bitmap));
        final boolean[] on = new boolean[size * size];
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) on[y * size + x] = bitmap.getPixel(x, y) >>> 24 > 40;
        bitmap.recycle();
        return on;
    }

    private static boolean[] resourceMask(Application application, int resource) { return mask(application.getDrawable(resource)); }

    private static void assertGlyph(String cell, Application application, Drawable actual, int expected) {
        assertNotNull(cell + ": a glyph is shown", actual);
        final boolean[] shown = mask(actual);
        for (int other : new int[]{R.drawable.e_ic_direct, R.drawable.e_ic_tor, R.drawable.e_ic_i2p})
            assertEquals(cell + ": glyph is " + application.getResources().getResourceEntryName(expected) + " (compared with " + application.getResources().getResourceEntryName(other) + ")",
                    other == expected, Arrays.equals(resourceMask(application, other), shown));
    }

    /** The confirm button's glyph names the route the button will open: Direct, Tor, I2P and forced onion, at every binding (open, each choice). */
    @Test public void routeSheetConfirmGlyphFollowsTheActualRouteAtEveryBinding() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = ActualCleaningHostTest.output();
        final String onion = ActualCleaningCycle4HostTest.syntheticOnion();
        int bindings = 0;
        for (String locale : new String[]{"en", "es", "ru"}) for (int profile : new int[]{0, 2}) for (var mode : Appearance.Mode.values()) {
            for (String route : new String[]{"direct", "tor", "i2p", "onion"}) {
                ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.ZORRO, mode);
                assertTrue(SharedPreferencesUtils.setAppUseTor(application, route.equals("tor")));
                final String url = route.equals("i2p") ? "http://synthetic.i2p/page?utm_source=a&id=3"
                        : route.equals("onion") ? "http://" + onion + "/page?utm_source=a&id=3" : CLEAN;
                final var controller = launch(application, ViewUtils.URL_TO_PROCESS, url);
                try {
                    final PurlActivity activity = controller.get();
                    final String cell = "zorro " + mode + " " + locale + " p" + profile + " " + route;
                    final View preview = activity.findViewById(R.id.action_preview);
                    assertNotNull(cell, preview);
                    assertTrue(cell, preview.performClick());
                    final var dialog = ShadowDialog.getLatestDialog();
                    assertNotNull(cell + ": the sheet opened", dialog);
                    final var confirm = (com.google.android.material.button.MaterialButton) dialog.findViewById(R.id.route_sheet_confirm);
                    final int opened = route.equals("i2p") ? R.drawable.e_ic_i2p : route.equals("direct") ? R.drawable.e_ic_direct : R.drawable.e_ic_tor;
                    assertGlyph(cell + " opening", application, confirm.getIcon(), opened);
                    assertEquals(cell + ": label names the same route", activity.getString(route.equals("i2p") ? R.string.design_open_via_i2p
                            : route.equals("direct") ? R.string.design_open_via_direct : R.string.design_open_via_tor), String.valueOf(confirm.getText()));
                    bindings++;
                    if (route.equals("direct") || route.equals("tor")) {
                        ((View) dialog.findViewById(R.id.route_choice_tor)).performClick();
                        assertGlyph(cell + " after choosing Tor", application, confirm.getIcon(), R.drawable.e_ic_tor);
                        assertEquals(activity.getString(R.string.design_open_via_tor), String.valueOf(confirm.getText()));
                        ((View) dialog.findViewById(R.id.route_choice_direct)).performClick();
                        assertGlyph(cell + " after choosing Direct", application, confirm.getIcon(), R.drawable.e_ic_direct);
                        assertEquals(activity.getString(R.string.design_open_via_direct), String.valueOf(confirm.getText()));
                        ((View) dialog.findViewById(R.id.route_choice_tor)).performClick();
                        assertGlyph(cell + " after choosing Tor again", application, confirm.getIcon(), R.drawable.e_ic_tor);
                        bindings += 3;
                    } else {
                        assertFalse(cell + ": a forced route offers no choice", dialog.findViewById(R.id.route_choice_tor).isEnabled());
                    }
                    // the drawn sheet (real image) shows the same glyph pixels as the resource inside the button's own icon bounds
                    final View root = dialog.getWindow().getDecorView();
                    final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                    root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                    root.layout(0, 0, w, root.getMeasuredHeight());
                    ShadowLooper.idleMainLooper();
                    root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                    root.layout(0, 0, w, root.getMeasuredHeight());
                    ActualCleaningHostTest.settle(root);
                    final var bitmap = Bitmap.createBitmap(w, Math.max(1, root.getMeasuredHeight()), Bitmap.Config.ARGB_8888);
                    final var canvas = new Canvas(bitmap);
                    canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground));
                    root.draw(canvas);
                    try (var stream = new FileOutputStream(new File(output, "e1-" + mode.name().toLowerCase() + "-" + locale + "-" + profile + "-" + route + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
                    bitmap.recycle();
                    dialog.dismiss();
                } finally { controller.pause().stop().destroy(); }
            }
        }
        System.out.println("ROUTE-GLYPH bindings=" + bindings);
        assertTrue(bindings >= 100);
    }

    // ------------------------------------------------------------------------------------------------ X-1 no length cutoff
    /** The platform line break table of the previous (per-character) implementation, kept here only as the oracle the linear one is compared with. */
    private static List<int[]> oracle(String url, Paint paint, int available, boolean extended) {
        final var out = new ArrayList<int[]>();
        final int length = url.length();
        if (length == 0 || available <= 0) return out;
        final int scheme = url.indexOf("://");
        final int hostStart = scheme < 0 ? 0 : scheme + 3;
        int hostEnd = hostStart;
        while (hostEnd < length && "/?#".indexOf(url.charAt(hostEnd)) < 0) hostEnd++;
        int start = 0;
        for (int i = 0; i < length; i++) {
            final char c = url.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                int next = i;
                while (next < length && (Character.isWhitespace(url.charAt(next)) || Character.isSpaceChar(url.charAt(next)))) next++;
                if (i > start && next < length && DELIMITERS.indexOf(url.charAt(next)) >= 0) { i = next - 1; continue; }     // cycle 6: "key =" keeps the delimiter off a line start
                if (i > start) oracleUnit(out, paint, available, url, start, i);
                start = i + 1;
            } else {
                final boolean breaks;
                if (i < hostStart) breaks = scheme > 0 && i == hostStart - 1 && hostStart < length;
                else if (i < hostEnd) breaks = c == '.' && i > hostStart && i + 1 < hostEnd && Character.isLetterOrDigit(url.charAt(i - 1)) && Character.isLetterOrDigit(url.charAt(i + 1));
                else breaks = i + 1 < length && ("/?&#=".indexOf(c) >= 0 || (c == '-' || extended && (c == '.' || c == '_')) && Character.isLetterOrDigit(url.charAt(i + 1)));
                if (breaks) {
                    int end = i + 1;
                    while (end < length && (DELIMITERS.indexOf(url.charAt(end)) >= 0 || isMark(url.charAt(end)))) end++;      // cycle 6: a combining mark stays with its character
                    oracleUnit(out, paint, available, url, start, end);
                    start = end;
                    i = end - 1;
                }
            }
        }
        if (start < length) oracleUnit(out, paint, available, url, start, length);
        return out;
    }

    private static boolean isMark(char c) {
        final int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK || type == Character.COMBINING_SPACING_MARK;
    }

    private static void oracleUnit(List<int[]> out, Paint paint, int available, String url, int from, int to) {
        if ((int) Math.ceil(paint.measureText(url, from, to)) <= available) { out.add(new int[]{from, to}); return; }
        final var graphemes = java.text.BreakIterator.getCharacterInstance();
        graphemes.setText(url.substring(from, to));
        final var cuts = new ArrayList<Integer>();
        for (int b = graphemes.next(); b != java.text.BreakIterator.DONE; b = graphemes.next()) cuts.add(from + b);
        int piece = from, index = 0;
        while (piece < to) {
            int cut = index;
            while (cut + 1 < cuts.size() && (int) Math.ceil(paint.measureText(url, piece, cuts.get(cut + 1))) <= available) cut++;
            while (cut > index && cuts.get(cut) < to && DELIMITERS.indexOf(url.charAt(cuts.get(cut))) >= 0) cut--;
            out.add(new int[]{piece, cuts.get(cut)});
            piece = cuts.get(cut);
            index = cut + 1;
        }
    }

    static List<int[]> unitsOf(CharSequence text) {
        final var spanned = (Spanned) text;
        final var units = new ArrayList<int[]>();
        for (final UrlBreaks.Unit unit : spanned.getSpans(0, text.length(), UrlBreaks.Unit.class)) units.add(new int[]{spanned.getSpanStart(unit), spanned.getSpanEnd(unit)});
        units.sort((a, b) -> Integer.compare(a[0], b[0]));
        return units;
    }

    static String random(Random random, int length) {
        final String alphabet = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJ";
        final String[] pieces = {"-", ".", "_", "/", "?", "&", "#", "=", " ", "--", "://", "é", "é", "😀", "%2F", "..", "-/"};
        final var out = new StringBuilder("https://");
        while (out.length() < length) {
            if (random.nextInt(5) == 0) out.append(pieces[random.nextInt(pieces.length)]);
            else for (int i = random.nextInt(14) + 1; i > 0; i--) out.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return out.substring(0, length);
    }

    /** The linear implementation produces exactly the units of the previous per-character one wherever the old one ran (all text up to its 16384 bound). */
    @Test public void linearShaperEqualsThePreviousPerCharacterShaperUpToTheOldBound() throws Exception {
        final var paint = new Paint();
        int compared = 0;
        final var random = new Random(54);
        for (float size : new float[]{16, 34}) for (int available : new int[]{40, 97, 200, 480, 1400}) for (boolean extended : new boolean[]{false, true}) {
            paint.setTextSize(size);
            for (int round = 0; round < 6; round++) {
                final String text = round == 0 ? "-".repeat(3) + "x".repeat(2000) + "." + "y".repeat(500) : round == 1 ? ("a".repeat(37) + "-").repeat(60) : random(random, 300 + 2700 * round);
                final var expected = new ArrayList<int[]>();
                for (final int[] unit : oracle(text, paint, available, extended)) {
                    // cycle 7: a fitting run of ASCII letters/digits between ASCII spaces needs no unit (the platform breaks around it exactly like a unit); every other unit is compared
                    final boolean plainWord = ActualCleaningCycle7HostTest.plainWordAt(text, unit[0]) && (unit[0] == 0 || " \n\t".indexOf(text.charAt(unit[0] - 1)) >= 0)
                            && (unit[1] == text.length() || " \n\t".indexOf(text.charAt(unit[1])) >= 0) && Math.ceil(paint.measureText(text.substring(unit[0], unit[1]))) <= available;
                    if (!plainWord) expected.add(unit);
                }
                final var actual = unitsOf(UrlBreaks.shaped(text, paint, available, extended, true));   // every candidate kept: the unit rule itself
                assertEquals("units for size " + size + " width " + available + " extended " + extended + " round " + round, expected.size(), actual.size());
                for (int i = 0; i < expected.size(); i++) assertArrayEquals("unit " + i + " size " + size + " width " + available + " round " + round, expected.get(i), actual.get(i));
                compared += expected.size();
            }
        }
        System.out.println("SHAPER-EQUIVALENCE units=" + compared);
        assertTrue(compared > 20000);
    }

    private static final class CountingPaint extends Paint {
        int calls;
        long chars;
        @Override public float measureText(String text) { calls++; chars += text.length(); return super.measureText(text); }
        @Override public float measureText(String text, int start, int end) { calls++; chars += text.length(); return super.measureText(text, start, end); }
        @Override public float measureText(CharSequence text, int start, int end) { calls++; chars += end - start; return super.measureText(text, start, end); }
        @Override public int breakText(String text, boolean forwards, float max, float[] measured) { calls++; chars += text.length(); return super.breakText(text, forwards, max, measured); }
        @Override public int breakText(CharSequence text, int start, int end, boolean forwards, float max, float[] measured) { calls++; chars += text.length(); return super.breakText(text, start, end, forwards, max, measured); }
    }

    static String structure(int kind, int length) {
        final String base = kind == 0 ? "https://example.com/" + "a-b/".repeat(length / 4 + 1)
                : kind == 1 ? "https://example.com/" + "segment_name.part-".repeat(length / 18 + 1)
                : kind == 2 ? "https://example.com/?q=" + "abcdefghij0123456789".repeat(length / 20 + 1)
                : "https://example.com/p?" + "k=v&".repeat(length / 4 + 1);
        return base.substring(0, length);
    }

    /** Every admitted length (past the old 16,384 cutoff up to the session's 262,144) is shaped completely, with linearly many measurements. */
    @Test public void shaperCoversEveryAdmittedLengthCompletelyWithLinearWork() throws Exception {
        for (int kind = 0; kind < 4; kind++) for (int length : new int[]{16384, 16385, 32768, 65536, 131072, 262144}) {
            final String text = structure(kind, length);
            final var paint = new CountingPaint();
            paint.setTextSize(34);
            final int available = 1000;
            final var checker = new Paint();      // the test's own measurements must not count as the shaper's
            checker.setTextSize(34);
            final long start = System.nanoTime();
            final var shaped = UrlBreaks.shaped(text, paint, available, true, true);   // every candidate kept: the linear measurement work
            final long ms = (System.nanoTime() - start) / 1_000_000;
            final var units = unitsOf(shaped);
            final String cell = "kind " + kind + " length " + length;
            assertEquals(cell + ": the canonical text is unchanged", text, shaped.toString());
            assertTrue(cell + ": marked shaped for this width", UrlBreaks.isShaped(shaped, available, true));
            int cursor = 0;
            for (final int[] unit : units) {
                assertTrue(cell + ": units are ordered and disjoint", unit[0] >= cursor);
                for (int i = cursor; i < unit[0]; i++) assertTrue(cell + ": only whitespace is outside a unit", Character.isWhitespace(text.charAt(i)));
                assertTrue(cell + ": unit is not empty", unit[1] > unit[0]);
                if (unit[0] > 0) assertTrue(cell + ": a unit never starts with a delimiter (offset " + unit[0] + ")", DELIMITERS.indexOf(text.charAt(unit[0])) < 0 || Character.isWhitespace(text.charAt(unit[0] - 1)));
                assertTrue(cell + ": a unit fits the line unless one character is wider", unit[1] - unit[0] == 1 || Math.ceil(checker.measureText(text.substring(unit[0], unit[1]))) <= available);
                cursor = unit[1];
            }
            assertEquals(cell + ": the last unit reaches the end", length, cursor);
            assertTrue(cell + ": measurements are linear (" + paint.calls + " for " + units.size() + " units)", paint.calls <= 6 * units.size() + 16);
            // and each one is handed a bounded piece of the text, never the whole of it (the quadratic native copy)
            assertTrue(cell + ": characters handed to the measurement stay linear (" + paint.chars + ")", paint.chars <= 12L * length + 64L * units.size() + 4096);
            // a copy never keeps the units and costs no more than the text
            final long plainStart = System.nanoTime();
            final var plain = UrlBreaks.plain(shaped);
            final long plainMs = (System.nanoTime() - plainStart) / 1_000_000;
            assertEquals(0, ((Spanned) plain).getSpans(0, plain.length(), UrlBreaks.Unit.class).length);
            assertEquals(text, plain.toString());
            assertFalse(UrlBreaks.isShaped(plain));
            System.out.println("SHAPE-COST kind=" + kind + " chars=" + length + " units=" + units.size() + " measureCalls=" + paint.calls + " shapeMs=" + ms + " plainCopyMs=" + plainMs);
        }
    }

    /** What accessibility is given for {@code view}: the platform bounds a very long text, so it is compared with what a plain TextView of the same text is given. */
    static String accessibilityText(TextView view) {
        final var node = android.view.accessibility.AccessibilityNodeInfo.obtain();
        view.onInitializeAccessibilityNodeInfo(node);
        final String text = String.valueOf(node.getText());
        node.recycle();
        return text;
    }

    static void assertAccessibilityIsThePlainText(String cell, TextView view, String canonical) {
        final var plain = new TextView(view.getContext());
        plain.setText(canonical);
        final String expected = accessibilityText(plain), actual = accessibilityText(view);
        assertEquals(cell + ": accessibility is given what a plain view of the same text is given", expected, actual);
        assertTrue(cell + ": and it is the real characters", canonical.startsWith(actual) && actual.length() > 0);
    }

    static void assertNoLeadingDelimiter(String cell, TextView view, String text, int available) {
        final Layout layout = view.getLayout();
        assertNotNull(cell, layout);
        int leading = 0, overflow = 0;
        for (int line = 0; line < layout.getLineCount(); line++) {
            final int start = layout.getLineStart(line);
            if (start > 0 && !Character.isWhitespace(text.charAt(start - 1)) && DELIMITERS.indexOf(text.charAt(start)) >= 0) leading++;
            if (layout.getLineMax(line) > available + 1) overflow++;      // the line without its hanging trailing whitespace
        }
        assertEquals(cell + ": no line starts with a delimiter (" + layout.getLineCount() + " lines)", 0, leading);
        assertEquals(cell + ": no line overflows", 0, overflow);
    }

    /** The real read-only view, at the session maximum: the break rule holds on every line of a 262,144-character link. */
    @Test public void readOnlyViewShapesTheSessionMaximumWithTheDesignRule() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var ctx = new android.view.ContextThemeWrapper(application, androidx.appcompat.R.style.Theme_AppCompat_Light);
        final String text = structure(1, 262144);
        final var view = new UrlTextView(ctx);
        view.setLayoutParams(new ViewGroup.LayoutParams(700, ViewGroup.LayoutParams.WRAP_CONTENT));
        view.setTextSize(17);
        view.setExtendedBreaks(true);
        view.setText(text);
        final long start = System.nanoTime();
        view.measure(View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, 700, view.getMeasuredHeight());
        System.out.println("LAYOUT-COST readOnlyShaped chars=262144 lines=" + view.getLayout().getLineCount() + " ms=" + (System.nanoTime() - start) / 1_000_000);
        assertEquals(text, view.getText().toString());
        assertAccessibilityIsThePlainText("read-only", view, text);
        assertNoLeadingDelimiter("read-only 262144", view, text, 700);
        assertEquals("the same width does not reshape", 700, ((UrlBreaks.Shape) ((Spanned) view.getText()).getSpans(0, text.length(), UrlBreaks.Shape.class)[0]).width);
    }

    /** The real Zorro editable field, unfocused at 65,536 and at the maximum: shaped with the rule, canonical text, then plain while focused and shaped again. */
    @Test public void editableFieldShapesBeyondTheOldBoundAndSwapsWithFocus() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
        try {
            final PurlActivity activity = controller.get();
            for (int length : new int[]{16385, 65536, 262144}) {
                final String text = structure(1, length);
                final var field = new UrlEditText(activity);
                field.setLayoutParams(new ViewGroup.LayoutParams(700, ViewGroup.LayoutParams.WRAP_CONTENT));
                field.setTextSize(17);
                field.setText(text);
                final long start = System.nanoTime();
                field.measure(View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                field.layout(0, 0, 700, field.getMeasuredHeight());
                final long layoutMs = (System.nanoTime() - start) / 1_000_000;
                final String cell = "editable " + length;
                assertEquals(cell, text, field.getText().toString());
                assertAccessibilityIsThePlainText(cell, field, text);
                assertTrue(cell + ": shaped while unfocused", UrlBreaks.isShaped(field.getText()));
                assertNoLeadingDelimiter(cell, field, text, 700 - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight());
                field.setSelection(10, 25);
                if (length < 262144) {
                    final long swapStart = System.nanoTime();
                    assertTrue(field.requestFocus());
                    final long swapMs = (System.nanoTime() - swapStart) / 1_000_000;
                    assertFalse(cell + ": plain while focused", UrlBreaks.isShaped(field.getText()));
                    assertEquals(cell, text, field.getText().toString());
                    assertEquals(cell + ": selection kept", 10, field.getSelectionStart());
                    assertEquals(cell + ": selection kept", 25, field.getSelectionEnd());
                    field.clearFocus();
                    assertTrue(cell + ": shaped again after focus", UrlBreaks.isShaped(field.getText()));
                    System.out.println("EDITABLE-COST chars=" + length + " shapedLayoutMs=" + layoutMs + " focusSwapMs=" + swapMs);
                } else {
                    // The maximum: the swap itself without the platform's own plain layout (measured separately in the log).
                    final long swapStart = System.nanoTime();
                    final var plain = UrlBreaks.plain(field.getText());
                    System.out.println("EDITABLE-COST chars=" + length + " shapedLayoutMs=" + layoutMs + " plainCopyMs=" + (System.nanoTime() - swapStart) / 1_000_000);
                    assertEquals(text, plain.toString());
                }
            }
        } finally { controller.pause().stop().destroy(); }
    }

    /** Whole Activity at the clipboard maximum (32,768): both skins show the whole link with the rule, Copy writes the exact link. */
    @Test public void wholeActivityAtThePasteMaximumKeepsTheRuleAndTheExactLink() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final String url = structure(1, 32768);
        for (var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, "en", 0, skin, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, url);
            try {
                final PurlActivity activity = controller.get();
                layout(activity, 0, 1);
                final var view = (TextView) activity.findViewById(R.id.original_view);
                final var field = (EditText) activity.findViewById(R.id.base_url);
                if (view.isShown()) assertNoLeadingDelimiter(skin + " original_view", view, url, view.getWidth() - view.getCompoundPaddingLeft() - view.getCompoundPaddingRight());
                if (skin == Appearance.Skin.ZORRO) assertNoLeadingDelimiter(skin + " base_url", field, url, field.getWidth() - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight());
                assertEquals(url, field.getText().toString());
                activity.findViewById(R.id.action_copy).performClick();
                final var manager = (android.content.ClipboardManager) activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                assertEquals(url, manager.getPrimaryClip().getItemAt(0).getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ------------------------------------------------------------------------------------------------ X-2 parameter values
    private static final String VALUES = "https://example.invalid/a?utm_campaign=" + "spring-sale-2026-".repeat(4) + "end&ref=" + "very.long.dotted.value.name.with.parts.".repeat(3) + "end_" + "and_underscores_too_".repeat(3)
            + "&path=" + "/a/b/c/d/e/f/g/h/i/j/k/l/m/n/o/p".repeat(2) + "&token=" + "abcdefghij0123456789".repeat(5) + "&q=" + "one-two=three&four".repeat(3) + "&x=1";

    /** An independent oracle of the break table for a text of parameter name/value: positions p (1..length-1) where a line may break (between p-1 and p). */
    static boolean legalBreakForTest(String t, int p, boolean extended) { return legalBreak(t, p, extended); }
    private static boolean legalBreak(String t, int p, boolean extended) {
        final char before = t.charAt(p - 1), after = t.charAt(p);
        if (Character.isWhitespace(before) || Character.isWhitespace(after) || Character.isSpaceChar(before) || Character.isSpaceChar(after)) {
            int q = p;      // a break at whitespace is legal only when the next visible character is not a delimiter ("key" / "= value" is not)
            while (q < t.length() && (Character.isWhitespace(t.charAt(q)) || Character.isSpaceChar(t.charAt(q)))) q++;
            return q >= t.length() || DELIMITERS.indexOf(t.charAt(q)) < 0;
        }
        if ("/?&#=".indexOf(before) >= 0) return DELIMITERS.indexOf(after) < 0;
        if (before == '-' || extended && (before == '.' || before == '_')) return Character.isLetterOrDigit(after);
        return false;
    }

    /**
     * Every line break of {@code view}: no line starts with a delimiter, and a break inside a letter or digit run is allowed only when the line holds NO
     * legal break at all (one run wider than the line), never merely because the text is one whitespace-separated token.
     */
    static int assertBreaksOnlyWhereAllowed(String cell, TextView view, boolean extended) {
        final Layout layout = view.getLayout();
        assertNotNull(cell, layout);
        final String t = view.getText().toString();
        int unavoidable = 0;
        for (int line = 0; line < layout.getLineCount(); line++) {
            final int start = layout.getLineStart(line), end = layout.getLineEnd(line);
            if (start > 0) assertTrue(cell + ": line " + line + " starts with '" + t.charAt(start) + "'", DELIMITERS.indexOf(t.charAt(start)) < 0);   // cycle 6: also after whitespace ("key / = value")
            if (end < t.length() && end > start && Character.isLetterOrDigit(t.charAt(end - 1)) && Character.isLetterOrDigit(t.charAt(end))) {
                int legal = -1;
                for (int p = start + 1; p < end; p++) if (legalBreak(t, p, extended)) legal = p;
                if (legal >= 0) fail(cell + ": line " + line + " is cut inside '" + t.substring(Math.max(start, end - 6), Math.min(t.length(), end + 6)).replace('\n', ' ') + "' although a break was available at " + legal);
                unavoidable++;
            }
        }
        return unavoidable;
    }

    /** The parameter rows and the explanation sheet break name/value only where the skin's table allows; text, descriptions and targets are unchanged. */
    @Test public void parameterValuesBreakOnlyAtLegalBreaksInBothSkins() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int rowsChecked = 0, sheets = 0, unavoidable = 0, avoidableOpportunities = 0;
        for (var skin : Appearance.Skin.values()) for (String locale : LOCALES) for (int profile : new int[]{0, 1, 2, 4, 5}) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, VALUES);
            try {
                final PurlActivity activity = controller.get();
                layout(activity, profile, 1);
                final var rows = CleaningTestRows.all(activity);
                layout(activity, profile, 3); // full-content geometry, still the actual finite viewport
                final boolean extended = skin == Appearance.Skin.ZORRO;
                for (int i = 0; i < rows.size(); i++) {
                    final View row = rows.get(i);
                    final var name = (TextView) row.findViewById(R.id.parameter_name);
                    if (name == null) continue;
                    final String cell = skin + " " + locale + " p" + profile + " row " + i;
                    assertTrue(cell + ": rows break with the skin's own view", name instanceof UrlTextView);
                    final String text = name.getText().toString();
                    assertTrue(cell + ": exact key = value text", text.contains(" = ") || !text.contains("="));
                    assertNotNull(cell + ": spoken description kept", name.getContentDescription());
                    assertNotNull(cell + ": Keep/Drop target kept", row.findViewById(R.id.parameter_name_add));
                    unavoidable += assertBreaksOnlyWhereAllowed(cell, name, extended);
                    for (int p = 1; p < text.length(); p++) if (legalBreak(text, p, extended)) { avoidableOpportunities++; break; }
                    rowsChecked++;
                }
                // the explanation sheet of the first rows names the same pair in the same view
                for (int i = 0; i < Math.min(4, rows.size()); i++) {
                    final View why = rows.get(i).findViewById(R.id.cleaning_parameter_explanation);
                    assertTrue(why.performClick());
                    final var dialog = ShadowDialog.getLatestDialog();
                    assertNotNull(dialog);
                    assertTrue(dialog.isShowing());
                    final View root = dialog.getWindow().getDecorView();
                    final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                    root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                    root.layout(0, 0, w, root.getMeasuredHeight());
                    final var pair = (TextView) dialog.findViewById(R.id.explain_pair);
                    final String cell = skin + " " + locale + " p" + profile + " sheet " + i;
                    assertTrue(cell, pair instanceof UrlTextView);
                    assertEquals(cell, rows.get(i).<TextView>findViewById(R.id.parameter_name).getText().toString(), pair.getText().toString());
                    unavoidable += assertBreaksOnlyWhereAllowed(cell, pair, extended);
                    sheets++;
                    dialog.dismiss();
                }
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("ROW-BREAKS rows=" + rowsChecked + " sheets=" + sheets + " unavoidableRunCuts=" + unavoidable + " rowsWithLegalBreaks=" + avoidableOpportunities);
        assertTrue(rowsChecked >= 150);
        assertTrue(sheets >= 100);
    }

    // ------------------------------------------------------------------------------------------------ touch / stale shape paths of the Zorro field
    static final String LONG_PATH = "https://www.novinky.cz/" + "clanek-domaci-xyz/segment_name.part-two/".repeat(14);

    static MotionEvent event(int action, long when, float x, float y) { return MotionEvent.obtain(when, when, action, x, y, 0); }

    /** The x/y (view coordinates) of the centre-left of character {@code i} of the SHAPED layout, computed from the unit's own advances. */
    static float[] shapedPoint(UrlEditText field, int i) {
        final Layout layout = field.getLayout();
        final var spanned = (Spanned) field.getText();
        final int line = layout.getLineForOffset(i);
        UrlBreaks.Unit found = null;
        for (final UrlBreaks.Unit unit : spanned.getSpans(0, field.getText().length(), UrlBreaks.Unit.class))
            if (spanned.getSpanStart(unit) <= i && i < spanned.getSpanEnd(unit)) found = unit;
        assertNotNull("char " + i + " is in a unit", found);
        final int from = spanned.getSpanStart(found);
        final float left = layout.getPrimaryHorizontal(from) + field.getPaint().measureText(field.getText(), from, i);
        final float advance = field.getPaint().measureText(field.getText(), i, i + 1);
        final float x = left + advance * 0.25f + field.getTotalPaddingLeft() - field.getScrollX();
        final float y = (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f + field.getTotalPaddingTop() - field.getScrollY();
        return new float[]{x, y};
    }

    /** A real first tap (ACTION_DOWN/UP through dispatchTouchEvent) on the unfocused shaped field puts the caret on the character that was touched. */
    @Test public void firstTapOnTheShapedFieldPlacesTheCaretOnTheTouchedCharacter() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int taps = 0, differentFromPlainMapping = 0;
        for (String locale : new String[]{"en", "ru"}) for (int profile : new int[]{0, 1, 2}) {
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, LONG_PATH);
            try {
                final PurlActivity activity = controller.get();
                layout(activity, profile, 1);
                final var field = (UrlEditText) activity.findViewById(R.id.base_url);
                if (!field.isShown()) continue;
                final int length = field.getText().length();
                final var offsets = new ArrayList<Integer>();
                for (int i = 3; i < length - 1; i += 23) offsets.add(i);
                offsets.add(length - 3);
                for (int target : offsets) {
                    activity.findViewById(android.R.id.content).requestFocus();
                    field.clearFocus();
                    ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
                    assertTrue("shaped while unfocused", UrlBreaks.isShaped(field.getText()));
                    final float[] point = revealShapedPoint(field, target);
                    assertTrue("target is reachable through the bounded field",
                            point[1] >= field.getTotalPaddingTop() && point[1] <= field.getHeight() - field.getTotalPaddingBottom());
                    final int plainOffset = field.getOffsetForPosition(point[0], point[1]);   // what a mapping on the shaped layout resolves to at unit edges
                    org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));   // a separate tap, never a double tap
                    final long now = SystemClock.uptimeMillis();
                    field.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, now, point[0], point[1]));
                    field.dispatchTouchEvent(event(MotionEvent.ACTION_UP, now + 40, point[0], point[1]));
                    final String cell = locale + " p" + profile + " char " + target;
                    assertTrue(cell + ": the tap focused the field", field.isFocused());
                    assertFalse(cell + ": plain while focused", UrlBreaks.isShaped(field.getText()));
                    assertEquals(cell + ": canonical text", LONG_PATH, field.getText().toString());
                    assertEquals(cell + ": caret", target, field.getSelectionStart());
                    assertEquals(cell + ": caret is collapsed", target, field.getSelectionEnd());
                    if (plainOffset != target) differentFromPlainMapping++;
                    taps++;
                }
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("FIRST-TAP taps=" + taps + " tapsWhereTheShapedLayoutAloneDoesNotResolveTheCharacter=" + differentFromPlainMapping);
        assertTrue(taps >= 30);
    }

    /** An in-place edit of an unfocused field (not through setText) drops the stale units: the next measure shapes the new text. */
    @Test public void unfocusedInPlaceEditDoesNotKeepStaleUnits() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
        try {
            final PurlActivity activity = controller.get();
            final var field = new UrlEditText(activity);
            field.setLayoutParams(new ViewGroup.LayoutParams(700, ViewGroup.LayoutParams.WRAP_CONTENT));
            field.setTextSize(17);
            field.setText(LONG_PATH);
            final int spec = View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY), free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
            field.measure(spec, free);
            field.layout(0, 0, 700, field.getMeasuredHeight());
            assertTrue(UrlBreaks.isShaped(field.getText(), 700 - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight(), true));
            final String inserted = "inserted-segment/with_parts.and-more/";
            field.getText().insert(40, inserted);                       // an Editable edit, as drag and drop or an accessibility service makes
            final String expected = LONG_PATH.substring(0, 40) + inserted + LONG_PATH.substring(40);
            assertEquals(expected, field.getText().toString());
            field.measure(spec, free);
            field.layout(0, 0, 700, field.getMeasuredHeight());
            assertEquals("canonical text unchanged by the display units", expected, field.getText().toString());
            final var units = unitsOf(field.getText());
            int cursor = 0;
            for (final int[] unit : units) {
                for (int i = cursor; i < unit[0]; i++) assertTrue("only whitespace is outside a unit (offset " + i + ")", Character.isWhitespace(expected.charAt(i)));
                cursor = unit[1];
            }
            assertEquals("the units reach the end of the edited text", expected.length(), cursor);
            assertNoLeadingDelimiter("edited", field, expected, 700 - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight());
            // an accessibility set-text action on the unfocused field also leaves a shaped canonical text
            final var args = new android.os.Bundle();
            args.putCharSequence(AccessibilityNodeInfoActionArguments(), "https://example.org/set-by-accessibility/with_parts.and-more/segment-" + "x".repeat(60));
            assertTrue(field.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args));
            field.measure(spec, free);
            field.layout(0, 0, 700, field.getMeasuredHeight());
            assertEquals("https://example.org/set-by-accessibility/with_parts.and-more/segment-" + "x".repeat(60), field.getText().toString());
            assertTrue(UrlBreaks.isShaped(field.getText(), 700 - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight(), true));
        } finally { controller.pause().stop().destroy(); }
    }

    private static String AccessibilityNodeInfoActionArguments() { return android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE; }

    // ------------------------------------------------------------------------------------------------ labels, sheets, tooltips
    static void assertWholeSingleLine(String cell, TextView label) {
        final Layout layout = label.getLayout();
        assertNotNull(cell, layout);
        final String text = label.getText().toString();
        assertEquals(cell + ": '" + text + "' is one line", 1, layout.getLineCount());
        assertEquals(cell + ": '" + text + "' is not cut", text.length(), layout.getLineEnd(0));
        assertEquals(cell + ": not ellipsized", 0, layout.getEllipsisCount(0));
    }

    static void collectLabels(View view, List<TextView> out) {
        if (view instanceof TextView text && view.getVisibility() == View.VISIBLE && view.isShown()) out.add(text);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collectLabels(group.getChildAt(i), out);
    }

    /** Both skins keep the explanation scroll affordances and the pinned Done control. */
    @Test public void sheetBodiesShowAFadingEdgeAndAThumbWhenTheyScroll() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int overflowing = 0, sheets = 0;
        final var overflowingProfiles = new java.util.HashSet<Integer>();
        for (var skin : Appearance.Skin.values()) for (String locale : new String[]{"es", "ru"}) for (int profile : new int[]{1, 2}) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                layout(activity, profile, 1);
                final View trigger = CleaningTestRows.reveal(activity, 0).findViewById(R.id.cleaning_parameter_explanation);
                assertTrue(trigger.performClick());
                final var dialog = ShadowDialog.getLatestDialog();
                assertNotNull(dialog);
                assertTrue(dialog.isShowing());
                final View root = dialog.getWindow().getDecorView();
                final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                for (int pass = 0; pass < 2; pass++) {
                    root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                    root.layout(0, 0, w, root.getMeasuredHeight());
                    ShadowLooper.idleMainLooper();
                }
                androidx.core.widget.NestedScrollView body = null;
                final var queue = new ArrayList<View>(); queue.add(root);
                while (!queue.isEmpty() && body == null) { final View v = queue.remove(0); if (v instanceof androidx.core.widget.NestedScrollView n) body = n; else if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i)); }
                final String cell = skin + " " + locale + " p" + profile + " explain";
                assertNotNull(cell, body);
                assertTrue(cell + ": vertical scroll bar enabled", body.isVerticalScrollBarEnabled());
                assertTrue(cell + ": fading edge enabled", body.isVerticalFadingEdgeEnabled());
                assertTrue(cell + ": fading edge has length", body.getVerticalFadingEdgeLength() >= activity.getResources().getDisplayMetrics().density * 16);
                assertFalse(cell + ": the thumb does not fade away", body.isScrollbarFadingEnabled());
                assertNotNull(cell + ": a thumb drawable", body.getVerticalScrollbarThumbDrawable());
                sheets++;
                if (body.canScrollVertically(1)) {
                    overflowing++;
                    overflowingProfiles.add(profile);
                    // The framework does not draw its scroll bar into a host Canvas (a pixel comparison with and without the bar found no difference even for
                    // an overflowing body), so the thumb itself is drawn here: it is a visible, opaque-enough shape at the bar's own thickness.
                    final Drawable thumb = body.getVerticalScrollbarThumbDrawable().mutate();
                    final int thickness = body.getScrollBarSize();
                    thumb.setBounds(0, 0, thickness, 200);
                    final var drawn = Bitmap.createBitmap(thickness, 200, Bitmap.Config.ARGB_8888);
                    thumb.draw(new Canvas(drawn));
                    int solid = 0;
                    for (int y = 20; y < 180; y++) for (int x = 0; x < thickness; x++) if (drawn.getPixel(x, y) >>> 24 == 255) solid++;
                    drawn.recycle();
                    assertTrue(cell + ": the thumb paints solid pixels (" + solid + ")", solid >= thickness * 160 * 0.7);
                    // the text is padded clear of the thumb
                    final View content = body.getChildAt(0);
                    assertTrue(cell + ": content is padded clear of the thumb", body.getPaddingRight() >= activity.getResources().getDisplayMetrics().density * 12 && content.getRight() <= body.getWidth() - body.getPaddingRight());
                    // cycle 6: the thumb is drawn in the gutter beside the text, not at the text's own edge (the default inside style puts it exactly there)
                    final float dp = activity.getResources().getDisplayMetrics().density;
                    assertEquals(cell + ": the bar is drawn outside the padding box", View.SCROLLBARS_OUTSIDE_OVERLAY, body.getScrollBarStyle());
                    assertFalse(cell + ": the sheet does not clip its gutter, where the bar is drawn", ((ViewGroup) body.getParent()).getClipToPadding());
                    final float clear = body.getWidth() - body.getScrollBarSize() - content.getRight();
                    assertTrue(cell + ": clear space between the text edge and the thumb (" + clear / dp + " dp)", clear >= 6 * dp);
                    // actions stay visible below the body
                    final View action = dialog.findViewById(R.id.explain_done);
                    assertTrue(cell + ": the actions stay in the window", action.isShown() && action.getBottom() > 0);
                }
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("SHEET-SCROLL sheets=" + sheets + " overflowing=" + overflowing);
        assertEquals(8, sheets);
        assertEquals("the overflow assertions run at both tested sizes", java.util.Set.of(1, 2), overflowingProfiles);
    }

    /** The icon-only dock (short phones) keeps its tooltip, description and glyph on the actual route after the route changes. */
    @Test public void iconOnlyDockFollowsTheRouteInDescriptionTooltipAndGlyph() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "es", 2, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        assertTrue(SharedPreferencesUtils.setAppUseTor(application, false));
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
        try {
            final PurlActivity activity = controller.get();
            layout(activity, 2, 2);
            final View open = activity.findViewById(R.id.action_preview);
            final View label = activity.findViewById(R.id.action_preview_label);
            assertEquals("the labels are hidden on a short phone", View.GONE, label.getVisibility());
            assertEquals(activity.getString(R.string.design_open_via_direct), String.valueOf(open.getContentDescription()));
            assertEquals(activity.getString(R.string.design_open_via_direct), String.valueOf(open.getTooltipText()));
            assertGlyph("dock direct", application, ((android.widget.ImageView) activity.findViewById(R.id.action_preview_icon)).getDrawable(), R.drawable.e_ic_direct);
            assertTrue(open.performClick());
            final var dialog = ShadowDialog.getLatestDialog();
            dialog.findViewById(R.id.route_choice_tor).performClick();
            dialog.findViewById(R.id.route_sheet_confirm).performClick();
            // confirming opens the viewer; the route change itself is what the dock now shows
            assertEquals(activity.getString(R.string.design_open_via_tor), String.valueOf(open.getContentDescription()));
            assertEquals(activity.getString(R.string.design_open_via_tor), String.valueOf(open.getTooltipText()));
            assertGlyph("dock tor", application, ((android.widget.ImageView) activity.findViewById(R.id.action_preview_icon)).getDrawable(), R.drawable.e_ic_tor);
        } finally { controller.pause().stop().destroy(); }
    }

    private static Object textActionMode(TextView view) throws Exception {
        final var editorField = TextView.class.getDeclaredField("mEditor");
        editorField.setAccessible(true);
        final Object editor = editorField.get(view);
        final var modeField = editor.getClass().getDeclaredField("mTextActionMode");
        modeField.setAccessible(true);
        return modeField.get(editor);
    }

    /**
     * A real long press (DOWN, the platform's long-press delay, UP) on the unfocused shaped field: the framework takes focus before it selects, so the
     * selection is made on the plain text, the canonical link is selected (a textUri field selects the whole link), and the session, Undo and the
     * text are untouched by the display swap. The floating toolbar cannot be observed in a host window.
     */
    @Test public void longPressOnTheUnfocusedFieldSelectsThePlainCanonicalLinkAndTouchesNoSession() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, LONG_PATH);
        try {
            final PurlActivity activity = controller.get();
            layout(activity, 0, 1);
            final var field = (UrlEditText) activity.findViewById(R.id.base_url);
            final boolean undoBefore = activity.findViewById(R.id.action_undo).isEnabled();
            for (int target : new int[]{30, 100, 400}) {
                activity.findViewById(android.R.id.content).requestFocus();
                field.clearFocus();
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), 0);
                assertTrue(UrlBreaks.isShaped(field.getText()));
                final float[] point = shapedPoint(field, target);
                org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
                field.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, SystemClock.uptimeMillis(), point[0], point[1]));
                ShadowLooper.idleMainLooper(android.view.ViewConfiguration.getLongPressTimeout() + 200, java.util.concurrent.TimeUnit.MILLISECONDS);
                field.dispatchTouchEvent(event(MotionEvent.ACTION_UP, SystemClock.uptimeMillis(), point[0], point[1]));
                ShadowLooper.idleMainLooper();
                final String cell = "long press at " + target;
                assertTrue(cell + ": focused", field.isFocused());
                assertFalse(cell + ": plain while selecting", UrlBreaks.isShaped(field.getText()));
                assertEquals(cell + ": canonical text", LONG_PATH, field.getText().toString());
                assertEquals(cell + ": the whole link is selected", 0, field.getSelectionStart());
                assertEquals(cell + ": the whole link is selected", LONG_PATH.length(), field.getSelectionEnd());
                assertEquals(cell + ": no Undo step was made by the display swap", undoBefore, activity.findViewById(R.id.action_undo).isEnabled());
            }
        } finally { controller.pause().stop().destroy(); }
    }
}
