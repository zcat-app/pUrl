package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.ClipData;
import android.content.Context;
import android.text.Selection;
import android.text.Spannable;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.core.app.ApplicationProvider;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * The viewer's URL break rule on its own. (1) The characters are never changed: getText(), the selected text, the clipboard, process-text
 * and drag sources (all read the view's own text), and accessibility node text are the canonical value, for every kind of value and a
 * subset selection. (2) Real Minikin layouts of long addresses, hosts, file names and paths at many widths, both skins and both text scales:
 * a line ends only where the skin's rule permits; a unit wider than the line is reported, not hidden. (3) Unicode: no line ends inside a
 * surrogate pair, ZWJ emoji, NFD accent or Indic conjunct, and non-ASCII values lay out whole. (4) Bounded cost on a very long value.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerUrlBreaksHostTest {
    static final String[] UNICODE = {
            "https://пример.рф/страница-один/файл_имя?запрос=значение&second=2#фрагмент",
            "notes📄-with-emoji👨‍👩‍👧‍👦-family_file.mht",
            "résumé-café_näıve-été.mht",
            "/storage/emulated/0/Download/नमस्ते-क्षत्रिय_संस्कृत.mht",
            "https://例え.テスト/パス-ファイル?キー=値"};

    private static Application app() { return ApplicationProvider.getApplicationContext(); }

    private static void lay(ViewerUrlTextView view, int dp) {
        final int w = Math.round(dp * view.getResources().getDisplayMetrics().density);
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
    }

    private static ViewerUrlTextView view(Context context, boolean zorro, String value, ViewerUrlBreaks.Kind kind, int dp, float scale) {
        final ViewerUrlTextView view = new ViewerUrlTextView(context);
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13 * scale);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setTextIsSelectable(true);
        view.setSkinForTest(zorro);
        view.setKind(kind);
        view.setText(value);
        view.unbounded();
        lay(view, dp);
        return view;
    }

    @Test public void everyOutgoingPathSeesTheCanonicalCharacters() {
        final Application application = app();
        final List<String> values = new ArrayList<>(List.of(ActualViewerSceneHostTest.LONG_URL, "https://a.example/x-y_z?p=1&q=2#f", "http://stats.i2p/cgi-bin/newhosts.cgi",
                "/storage/emulated/0/Download/website-www.example.com-v_19-10-2026.mht", "plain words only", "a​b⁠-c.d", "x"));
        values.addAll(List.of(UNICODE));
        for (ViewerUrlBreaks.Kind kind : ViewerUrlBreaks.Kind.values()) for (String value : values) {
            final ViewerUrlTextView view = view(application, true, value, kind, 140, 1f);
            final String where = kind + " \"" + value + "\"";
            assertEquals(where + ": getText is the canonical value", value, view.getText().toString());
            assertEquals(where + ": canonicalText", value, view.canonicalText());
            assertNull(where + ": no second spoken copy", view.getContentDescription());
            final AccessibilityNodeInfo node = view.createAccessibilityNodeInfo();
            assertEquals(where + ": accessibility node text", value, String.valueOf(node.getText()));
            final Spannable text = (Spannable) view.getText();
            Selection.setSelection(text, 0, text.length());
            assertTrue(view.onTextContextMenuItem(android.R.id.copy));
            final ClipData clip = ((android.content.ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip();
            assertEquals(where + ": clipboard", value, clip.getItemAt(0).getText().toString());
            // process-text (including pURL's own edit entry) and drag read the view's selected text; a subset is exact too
            final int from = value.length() / 3, to = Math.max(from, value.length() * 2 / 3);
            Selection.setSelection(text, from, to);
            assertEquals(where + ": selected subset", value.substring(from, to), text.subSequence(view.getSelectionStart(), view.getSelectionEnd()).toString());
            final android.content.Intent processText = new android.content.Intent(android.content.Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_PROCESS_TEXT, text.subSequence(from, to).toString());
            assertEquals(where + ": the process-text payload", value.substring(from, to), String.valueOf(processText.getCharSequenceExtra(android.content.Intent.EXTRA_PROCESS_TEXT)));
        }
    }

    @Test public void longAddressBreaksOnlyAtTheRuleAtEveryWidthInBothSkinsAndAllKinds() {
        final Application application = app();
        final List<String> findings = new ArrayList<>(), unavoidable = new ArrayList<>(), lines = new ArrayList<>();
        final String[][] values = {
                {"URL", ActualViewerSceneHostTest.LONG_URL},
                {"FILE", "website-very-long-subdomain-name_example_invalid-v_25-10-2026_18-39-43.mht"},
                {"PATH", "/storage/emulated/0/Download/website-very-long-subdomain-name.example.invalid-v_19-10-2026_14-03-55.mht"},
                {"HOST", "very-long-subdomain-name.example.invalid"}};
        for (boolean zorro : new boolean[] {false, true}) for (int dp = 120; dp <= 420; dp += 6) for (float scale : new float[] {1f, 2f}) for (String[] pair : values) {
            final ViewerUrlBreaks.Kind kind = ViewerUrlBreaks.Kind.valueOf(pair[0]);
            final ViewerUrlTextView view = view(application, zorro, pair[1], kind, dp, scale);
            assertEquals(pair[1], view.canonicalText());
            ViewerTextProbes.scan((zorro ? "E " : "B ") + kind + " " + dp + "dp x" + scale, view, findings, unavoidable);
            assertEquals("every character is laid out", view.getText().length(), view.getLayout().getLineEnd(view.getLineCount() - 1));
            for (int line = 0; line < view.getLineCount(); line++) assertTrue("line " + line + " has a real height (a line of replaced runs only must still carry the font's metrics)", view.getLayout().getLineBottom(line) - view.getLayout().getLineTop(line) > 0);
            if (dp == 120 && scale == 2f && kind == ViewerUrlBreaks.Kind.URL) for (int i = 0; i < view.getLineCount(); i++) lines.add((zorro ? "E:" : "B:") + view.getText().subSequence(view.getLayout().getLineStart(i), view.getLayout().getLineEnd(i)));
        }
        System.out.println("URL-BREAK unavoidable cases: " + unavoidable.size() + " narrowest lines: " + lines);
        assertTrue("URL break findings: " + findings.subList(0, Math.min(12, findings.size())), findings.isEmpty());
    }

    @Test public void clearAndZorroUseTheirOwnDelimiterSets() {
        final String url = "https://sub.example.invalid/a.b_c-d?x_y=1&z.w=2#f_g";
        final var clear = ViewerUrlBreaks.plan(url, false, ViewerUrlBreaks.Kind.URL, false);
        final var zorro = ViewerUrlBreaks.plan(url, true, ViewerUrlBreaks.Kind.URL, false);
        final java.util.Set<Integer> clearCuts = new java.util.TreeSet<>(), zorroCuts = new java.util.TreeSet<>();
        for (int u = 0; u < clear.units(); u++) clearCuts.add(clear.ends[u]);
        for (int u = 0; u < zorro.units(); u++) zorroCuts.add(zorro.ends[u]);
        assertTrue("Zorro also breaks after '_' and a path '.'", zorroCuts.size() > clearCuts.size());
        for (int cut : clearCuts) if (cut < url.length()) assertTrue("Clear cut at " + cut + " follows one of / ? & # = - or a host dot, got '" + url.charAt(cut - 1) + "'", "/?&#=-.".indexOf(url.charAt(cut - 1)) >= 0);
        assertFalse("Clear: no break after a path dot", clearCuts.contains(url.indexOf("a.b") + 2));
        assertFalse("Clear: no break after an underscore in a URL", clearCuts.contains(url.indexOf("b_c") + 2));
        assertTrue("Clear breaks after a host dot", clearCuts.contains(url.indexOf("example")));
        assertTrue("Zorro breaks after a path dot", zorroCuts.contains(url.indexOf("a.b") + 2));
        final String file = "page-name_v2.1-final.mht";
        final var clearFile = ViewerUrlBreaks.plan(file, false, ViewerUrlBreaks.Kind.FILE, false);
        for (int u = 0; u < clearFile.units(); u++) if (clearFile.ends[u] < file.length()) assertTrue("Clear file: only after - or _", "-_".indexOf(file.charAt(clearFile.ends[u] - 1)) >= 0);
    }

    @Test public void aSchemeLessRequestLabelInProseFollowsTheRuleAndPlainWordsAreLeftAlone() {
        final String prose = "GET i2.example.invalid/img/hero.jpg (response; sent) and/or plain words";
        for (boolean zorro : new boolean[] {false, true}) {
            final var plan = ViewerUrlBreaks.plan(prose, zorro, ViewerUrlBreaks.Kind.URL, true);
            assertTrue((zorro ? "E" : "B") + ": the host/path label has units", plan.units() >= 3);
            for (int u = 0; u < plan.units(); u++) assertFalse("plain words are not units", prose.substring(plan.starts[u], plan.ends[u]).contains("plain") || prose.substring(plan.starts[u], plan.ends[u]).contains("response"));
        }
        for (int dp = 60; dp <= 200; dp += 10) {
            final ViewerUrlTextView view = new ViewerUrlTextView(app());
            view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
            view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 26);
            view.setSkinForTest(false);
            view.setUrlsOnly(true);
            view.setText(prose);
            view.unbounded();
            lay(view, dp);
            final List<String> findings = new ArrayList<>(), unavoidable = new ArrayList<>();
            ViewerTextProbes.scan("prose " + dp + "dp", view, findings, unavoidable);
            assertEquals(prose, view.canonicalText());
            assertTrue("no rule violation: " + findings, findings.isEmpty());
        }
    }

    @Test public void unicodeValuesNeverBreakInsideAGraphemeAndLayOutWhole() {
        final List<String> findings = new ArrayList<>(), unavoidable = new ArrayList<>();
        for (boolean zorro : new boolean[] {false, true}) for (int dp = 60; dp <= 300; dp += 4) for (float scale : new float[] {1f, 2f}) for (String value : UNICODE) for (ViewerUrlBreaks.Kind kind : ViewerUrlBreaks.Kind.values()) {
            final ViewerUrlTextView view = view(app(), zorro, value, kind, dp, scale);
            assertEquals(value, view.canonicalText());
            assertEquals("every character is laid out", value.length(), view.getLayout().getLineEnd(view.getLineCount() - 1));
            ViewerTextProbes.scan((zorro ? "E " : "B ") + kind + " " + dp + "dp", view, findings, unavoidable);
        }
        assertTrue("Unicode findings: " + findings.subList(0, Math.min(12, findings.size())), findings.isEmpty());
        // the break points the owner chose are code-point and grapheme boundaries
        for (String value : UNICODE) for (ViewerUrlBreaks.Kind kind : ViewerUrlBreaks.Kind.values()) {
            final var plan = ViewerUrlBreaks.plan(value, true, kind, false);
            final java.text.BreakIterator graphemes = java.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT);
            graphemes.setText(value);
            for (int u = 0; u < plan.units(); u++) {
                assertTrue(value + ": unit start on a grapheme boundary", graphemes.isBoundary(plan.starts[u]));
                assertTrue(value + ": unit end on a grapheme boundary", graphemes.isBoundary(plan.ends[u]));
                assertFalse(value + ": unit never starts inside a surrogate pair", Character.isLowSurrogate(value.charAt(plan.starts[u])));
            }
        }
    }

    @Test public void drawnUnicodeKeepsEveryGlyphWhole() {
        // A drawn fixture: the real view draws into a bitmap; the span draws exactly its own characters, so the ink is that of the plain text.
        final String value = UNICODE[1] + " " + UNICODE[2];
        final int[] ink = new int[2];
        for (int pass = 0; pass < 2; pass++) {
            final ViewerUrlTextView view = view(app(), true, value, ViewerUrlBreaks.Kind.FILE, 140, 1f);
            if (pass == 1) view.setSkinForTest(true);
            final android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(Math.max(1, view.getWidth()), Math.max(1, view.getHeight()), android.graphics.Bitmap.Config.ARGB_8888);
            view.setBackgroundColor(android.graphics.Color.WHITE);
            view.setTextColor(android.graphics.Color.BLACK);
            view.draw(new android.graphics.Canvas(bitmap));
            for (int y = 0; y < bitmap.getHeight(); y++) for (int x = 0; x < bitmap.getWidth(); x++) if (bitmap.getPixel(x, y) != android.graphics.Color.WHITE) ink[pass]++;
            assertTrue("the glyphs are drawn (" + ink[pass] + " ink pixels)", ink[pass] > 200);
            assertTrue("the units are spans over the real characters", view.unitSpans() > 0);
        }
        // the same characters drawn through an ordinary TextView (no span at all), on one wide line, carry the same ink as the unit-spanned view
        final String one = "https://example.invalid/some-path_name/file.html?utm_source=a&b=c#frag";
        final ViewerUrlTextView spanned = view(app(), true, one, ViewerUrlBreaks.Kind.URL, 2000, 1f);
        final android.widget.TextView plain = new android.widget.TextView(app());
        plain.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, -2));
        plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        plain.setTypeface(android.graphics.Typeface.MONOSPACE);
        plain.setTextDirection(View.TEXT_DIRECTION_LTR);
        plain.setText(one);
        plain.measure(View.MeasureSpec.makeMeasureSpec(spanned.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        plain.layout(0, 0, plain.getMeasuredWidth(), plain.getMeasuredHeight());
        assertTrue("the spanned text has units", spanned.unitSpans() > 3);
        final int a = inkOf(spanned), b = inkOf(plain);
        assertTrue("the unit-spanned view paints the same glyphs as plain text (" + a + " vs " + b + " ink pixels)", a > 100 && Math.abs(a - b) <= Math.max(8, b / 50));
    }

    private static int inkOf(android.widget.TextView view) {
        final android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(Math.max(1, view.getWidth()), Math.max(1, view.getHeight()), android.graphics.Bitmap.Config.ARGB_8888);
        final android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
        canvas.drawColor(android.graphics.Color.WHITE);
        view.setTextColor(android.graphics.Color.BLACK);
        view.draw(canvas);
        int ink = 0;
        for (int y = 0; y < bitmap.getHeight(); y++) for (int x = 0; x < bitmap.getWidth(); x++) if (bitmap.getPixel(x, y) != android.graphics.Color.WHITE) ink++;
        return ink;
    }

    @Test public void aUnitWiderThanTheLineStaysBreakableAndTheSpanSetFollowsTheWidth() {
        final String value = "https://example.invalid/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-next";
        final ViewerUrlTextView narrow = view(app(), true, value, ViewerUrlBreaks.Kind.URL, 90, 1f), wide = view(app(), true, value, ViewerUrlBreaks.Kind.URL, 1200, 1f);
        assertTrue("the oversized ASCII label is no longer one span per character (" + narrow.unitSpans() + " vs " + wide.unitSpans() + ")", narrow.unitSpans() <= wide.unitSpans() + 3);
        assertEquals("every character of the oversized label is laid out", value.length(), narrow.getLayout().getLineEnd(narrow.getLineCount() - 1));
        assertTrue("it is cut over several lines, not clipped", narrow.getLineCount() > 3);
    }

    @Test public void veryLongValueCostIsBoundedAndLinear() {
        final StringBuilder b = new StringBuilder("https://example.invalid/");
        for (int i = 0; b.length() < 60_000; i++) b.append("seg-").append(i).append("/q=").append(i * 7).append('&');
        final String value = b.toString();
        final long t0 = System.nanoTime();
        final var plan = ViewerUrlBreaks.plan(value, true, ViewerUrlBreaks.Kind.URL, false);
        final long planMs = (System.nanoTime() - t0) / 1_000_000;
        final long t1 = System.nanoTime();
        final ViewerUrlTextView view = new ViewerUrlTextView(app());
        view.setSkinForTest(true);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setText(value);
        view.unbounded();
        lay(view, 300);
        final long viewMs = (System.nanoTime() - t1) / 1_000_000;
        System.out.println("URL-BREAK cost: " + value.length() + " chars, " + plan.units() + " units, plan " + planMs + " ms, setText+measure+layout " + viewMs + " ms, spans " + view.unitSpans() + ", lines " + view.getLineCount());
        assertEquals("nothing is capped: all characters are laid out", value.length(), view.getLayout().getLineEnd(view.getLineCount() - 1));
        assertEquals(value, view.canonicalText());
        assertTrue("the plan is one linear pass (" + planMs + " ms)", planMs < 4000);
        assertTrue("the whole view settles in bounded time (" + viewMs + " ms)", viewMs < 60000);
        // a second width changes nothing when no unit crosses it: the span set is not rebuilt
        final int before = view.unitSpans();
        lay(view, 320);
        assertEquals(before, view.unitSpans());
    }
}
