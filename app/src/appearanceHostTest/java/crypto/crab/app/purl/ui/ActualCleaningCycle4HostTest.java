package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Layout;
import android.text.Spanned;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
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
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.enums.FastCleanEnum;
import crypto.crab.app.purl.ui.cleaning.CleaningRuleNames;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/**
 * Cycle-4 regressions for the URL-cleaning editor (PurlActivity): Zorro's unfocused editable link wrapping, counts, rule names, the row's
 * metadata and the route sheets. Real production Activity, synthetic URLs only; host evidence, not device IME/caret/TalkBack behaviour.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle4HostTest {
    private static final String CLEAN = ActualCleaningHostTest.CLEAN;
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};

    private static ActivityController<PurlActivity> launch(Application application, String extra, String value) {
        final var intent = new Intent(application, PurlActivity.class);
        if (extra != null) intent.putExtra(extra, value);
        return Robolectric.buildActivity(PurlActivity.class, intent).setup();
    }

    private static void measureAt(TextView view, int widthPx) {
        view.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, widthPx, view.getMeasuredHeight());
    }

    private static int units(CharSequence text) {
        return text instanceof Spanned spanned ? spanned.getSpans(0, text.length(), UrlBreaks.Unit.class).length : 0;
    }

    /** The real production Zorro cleaned-link field, inflated alone (no session, no listeners) in the real Zorro theme. */
    private static UrlEditText zorroField(PurlActivity activity) {
        final View panel = LayoutInflater.from(activity).inflate(R.layout.e_clean_result_panel, null);
        return (UrlEditText) panel.findViewById(R.id.base_url);
    }

    /** E-only structures that need the extended table: path dots and underscores. */
    private static final String[] E_URLS = {
        "https://example.com/very_long_file_name_with_underscores_and.dots.in.path/a_b_c.d.e?x_y=1.2.3#a_b.c",
        "https://example.com/" + "segment_".repeat(12) + "end.html",
        "https://example.com/a..b__c._d_.e",
    };

    // ------------------------------------------------------------------------------------------------ F1 unfocused wrapping, E
    /** Over many widths and structures an unfocused Zorro link never starts a line with a delimiter and never overflows. */
    @Test public void unfocusedZorroLinkNeverStartsALineWithADelimiterAtAnyWidth() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
        int sweeps = 0, lines = 0, unavoidable = 0, extendedBreaks = 0;
        try {
            final PurlActivity activity = controller.get();
            final var field = zorroField(activity);
            final var urls = new java.util.ArrayList<>(java.util.Arrays.asList(ActualCleaningCycle2HostTest.BREAK_URLS));
            urls.addAll(java.util.Arrays.asList(E_URLS));
            for (final String url : urls) for (int width = 200; width <= 1100; width += 7) {
                field.setText(url);
                measureAt(field, width);
                assertFalse(field.isFocused());
                final var layout = field.getLayout();
                final int available = width - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight();
                final String where = "w" + width + " " + url;
                assertEquals(where + ": the canonical characters", url, field.getText().toString());
                sweeps++;
                for (int line = 0; line < layout.getLineCount(); line++) {
                    lines++;
                    assertTrue(where + ": line " + line + " overflows", layout.getLineMax(line) <= available + 1);
                    final int start = layout.getLineStart(line);
                    if (line == 0 || start >= url.length()) continue;
                    final char first = url.charAt(start);
                    assertTrue(where + ": line " + line + " starts with the delimiter '" + first + "'", UrlBreaks.LINE_START_PROHIBITED.indexOf(first) < 0);
                    assertFalse(where + ": line " + line + " starts inside a surrogate pair", Character.isLowSurrogate(first));
                    final char last = url.charAt(start - 1);
                    if ((last == '.' || last == '_') && url.indexOf("://") + 3 < start && url.indexOf('/', url.indexOf("://") + 3) < start) extendedBreaks++;
                    if (Character.isLetterOrDigit(last) && Character.isLetterOrDigit(first)) {
                        int from = start - 1, to = start;
                        while (from > 0 && Character.isLetterOrDigit(url.charAt(from - 1))) from--;
                        while (to < url.length() && Character.isLetterOrDigit(url.charAt(to))) to++;
                        while (to < url.length() && UrlBreaks.LINE_START_PROHIBITED.indexOf(url.charAt(to)) >= 0) to++;
                        assertTrue(where + ": line " + line + " splits a word that fits the line with its delimiter", field.getPaint().measureText(url, from, to) > available);
                        unavoidable++;
                    }
                    final int scheme = url.indexOf("://");
                    if (scheme >= 0 && start < scheme + 3) fail(where + ": breaks inside the scheme or its slashes");
                }
            }
        } finally { controller.pause().stop().destroy(); }
        System.out.println("E-UNFOCUSED sweeps=" + sweeps + " lines=" + lines + " wordsWiderThanLine=" + unavoidable + " pathDotOrUnderscoreBreaks=" + extendedBreaks);
        assertTrue(sweeps > 1000);
        assertTrue("E allows a break after a path dot or underscore, and it is used", extendedBreaks > 20);
    }

    /** Clear keeps its own table: the extended opportunities exist only for Zorro's display. */
    @Test public void clearKeepsItsOwnBreakTableAndPlainEditableFields() throws Exception {
        final var paint = new android.graphics.Paint();
        paint.setTextSize(20);
        final String url = "https://example.com/file_name.v2-final/a.b?x_y=1.2";
        final var clear = UrlBreaks.shaped(url, paint, 100000, false);
        final var zorro = UrlBreaks.shaped(url, paint, 100000, true);
        final int[] clearEnds = unitEnds(clear), zorroEnds = unitEnds(zorro);
        for (final int end : clearEnds) assertTrue("every Clear boundary is also a Zorro boundary: " + end, java.util.Arrays.binarySearch(zorroEnds, end) >= 0);
        assertTrue("Zorro adds boundaries after path dots/underscores", zorroEnds.length > clearEnds.length);
        for (final int end : zorroEnds) if (java.util.Arrays.binarySearch(clearEnds, end) < 0)
            assertTrue("the extra boundary follows '.' or '_' : " + url.charAt(end - 1), url.charAt(end - 1) == '.' || url.charAt(end - 1) == '_' || ".".indexOf(url.charAt(end - 1)) >= 0);
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
        try {
            final PurlActivity activity = controller.get();
            assertFalse("Clear's editable fields keep the documented editable exclusion", activity.findViewById(R.id.base_url) instanceof UrlEditText);
            assertFalse(activity.findViewById(R.id.original_url) instanceof UrlEditText);
            assertEquals(0, units(((EditText) activity.findViewById(R.id.base_url)).getText()));
        } finally { controller.pause().stop().destroy(); }
    }

    private static int[] unitEnds(Spanned text) {
        final var units = text.getSpans(0, text.length(), UrlBreaks.Unit.class);
        final int[] ends = new int[units.length];
        for (int i = 0; i < units.length; i++) ends[i] = text.getSpanEnd(units[i]);
        java.util.Arrays.sort(ends);
        return ends;
    }

    // ------------------------------------------------------------------------------------------------ F1 focus ownership, session and commands
    /**
     * The canonical text never changes: it is the plain string while focused (caret, selection and typing address real characters, normal wrapping),
     * units only while unfocused; the swap is not a user edit (no history, no session change), the selection is carried both ways, Copy is exact.
     */
    @Test public void focusSwapsToPlainTextAndBackWithoutTouchingTheSessionOrTheSelection() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String locale : new String[]{"en", "ru"}) for (int profile : new int[]{0, 2, 3}) {
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final String cell = locale + " p" + profile;
                final var field = (UrlEditText) activity.findViewById(R.id.base_url);
                final View content = activity.findViewById(android.R.id.content);
                ActualCleaningHostTest.layoutContent(content, profile);
                final String canonical = field.getText().toString();
                assertEquals(cell, "https://www.novinky.cz/clanek/domaci-xyz-40412345", canonical);
                assertFalse(cell + ": not focused at start", field.isFocused());
                assertTrue(cell + ": unfocused display carries break units", units(field.getText()) > 4);
                assertFalse(cell + ": Undo untouched by the display swap", activity.findViewById(R.id.action_undo).isEnabled());
                // the accessibility node sees the exact characters, as an editable field
                final AccessibilityNodeInfo shaped = field.createAccessibilityNodeInfo();
                assertEquals(cell, canonical, shaped.getText().toString());
                assertTrue(cell, shaped.isEditable());
                // a selection set while unfocused survives gaining focus (keyboard/touch/accessibility focus path)
                field.setSelection(5, 9);
                assertTrue(field.requestFocus());
                assertTrue(cell, field.isFocused());
                assertEquals(cell + ": focused text is the plain string", 0, units(field.getText()));
                assertEquals(cell, canonical, field.getText().toString());
                assertEquals(cell + ": selection carried to the focused field", 5, field.getSelectionStart());
                assertEquals(cell, 9, field.getSelectionEnd());
                ActualCleaningHostTest.layoutContent(content, profile);
                assertEquals(cell + ": a focused re-measure never reintroduces units", 0, units(field.getText()));
                assertFalse(cell + ": gaining focus is not an edit", activity.findViewById(R.id.action_undo).isEnabled());
                // real typing while focused is a normal edit through the one session
                field.getText().append("&x=1");
                assertEquals(cell, canonical + "&x=1", field.getText().toString());
                assertTrue(cell + ": the typed change is one undoable edit", activity.findViewById(R.id.action_undo).isEnabled());
                field.setSelection(3, 3);
                // leaving the field shows the units again; characters and caret are unchanged
                field.clearFocus();
                assertFalse(cell, field.isFocused());
                assertEquals(cell, canonical + "&x=1", field.getText().toString());
                assertTrue(cell + ": units return after focus is lost", units(field.getText()) > 4);
                assertEquals(cell + ": caret kept after the swap back", 3, field.getSelectionStart());
                // Copy writes exactly the canonical string; the units never reach the clipboard
                activity.findViewById(R.id.action_copy).performClick();
                final var manager = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                assertEquals(cell, canonical + "&x=1", manager.getPrimaryClip().getItemAt(0).getText().toString());
                // the pencil is the explicit edit entry: focus, caret at the end, plain string
                activity.findViewById(R.id.edit_result).performClick();
                assertTrue(cell + ": the pencil focuses the field", field.isFocused());
                assertEquals(cell, 0, units(field.getText()));
                assertEquals(cell, (canonical + "&x=1").length(), field.getSelectionEnd());
                // Undo restores the earlier link; the field shows it
                activity.findViewById(R.id.action_undo).performClick();
                assertEquals(cell, canonical, field.getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** The unfocused field is reshaped when its text is replaced by the session (Keep/Drop) and survives recreation with the same canonical text. */
    @Test public void unfocusedFieldFollowsRowChangesAndRecreation() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
        try {
            final PurlActivity activity = controller.get();
            final var field = (UrlEditText) activity.findViewById(R.id.base_url);
            ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), 0);
            CleaningTestRows.reveal(activity, 0).findViewById(R.id.parameter_name_add).performClick();
            ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), 0);
            final String kept = field.getText().toString();
            assertEquals("https://www.novinky.cz/clanek/domaci-xyz-40412345?utm_source=hp", kept);
            assertTrue("the new unfocused text is shaped for the field's width", units(field.getText()) > 4);
            assertTrue(UrlBreaks.isShaped(field.getText(), field.getWidth() - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight(), true));
            controller.recreate();
            final PurlActivity again = controller.get();
            ActualCleaningHostTest.layoutContent(again.findViewById(android.R.id.content), 0);
            final var recreated = (UrlEditText) again.findViewById(R.id.base_url);
            assertEquals("the session's canonical output survives recreation", kept, recreated.getText().toString());
            assertTrue(units(recreated.getText()) > 4);
        } finally { controller.pause().stop().destroy(); }
    }

    /** E's other editable URL (Original, while being edited) uses the same field; a long entry in the entry panel is plain once focused. */
    @Test public void zorroOriginalAndEntryFieldsAreTheSameFocusAwareField() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var controller = launch(application, null, null);
        try {
            final PurlActivity activity = controller.get();
            final var source = (EditText) activity.findViewById(R.id.original_url);
            assertTrue(source instanceof UrlEditText);
            assertTrue("the entry field has focus on a fresh empty entry", source.isFocused());
            source.setText(CLEAN);
            assertEquals("a focused entry is the plain string", 0, units(source.getText()));
            assertEquals(CLEAN, source.getText().toString());
        } finally { controller.pause().stop().destroy(); }
    }

    // ------------------------------------------------------------------------------------------------ F1 bounds
    // The cycle-4 16,384-character bound was removed in cycle 5; the new coverage is in ActualCleaningCycle5HostTest
    // (shaperCoversEveryAdmittedLengthCompletelyWithLinearWork and the real-view tests).

    // ------------------------------------------------------------------------------------------------ F2/F4 counts
    private static String urlWith(int parameters) {
        final var url = new StringBuilder("https://example.invalid/p");
        for (int i = 0; i < parameters; i++) url.append(i == 0 ? '?' : '&').append("utm_source=v").append(i);
        return url.toString();
    }

    /** 0/1/2/many dropped and kept values at the hard sizes: right plural, no number or separator alone on a line, one terminology per language. */
    @Test public void countsAreWholeAndCorrectForZeroOneTwoAndManyAtHardSizes() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final int[][] cases = {{0, 0}, {1, 0}, {0, 1}, {2, 0}, {1, 1}, {0, 2}, {3, 2}, {12, 0}, {0, 12}, {11, 1}, {21, 2}, {5, 22}};
        for (var skin : Appearance.Skin.values()) for (String locale : LOCALES) for (int profile : new int[]{0, 1, 2, 3, 4}) for (int[] c : cases) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.LIGHT);
            final int total = c[0] + c[1];
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, urlWith(total));
            try {
                final PurlActivity activity = controller.get();
                final var rows = (ViewGroup) activity.findViewById(R.id.dynamicLayout);
                for (int i = 0; i < c[1]; i++) CleaningTestRows.reveal(activity, i).findViewById(R.id.parameter_name_add).performClick();
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
                final String cell = skin + " " + locale + " p" + profile + " dropped" + c[0] + " kept" + c[1];
                final var res = activity.getResources();
                final String droppedText = res.getQuantityString(R.plurals.design_dropped_count, c[0], c[0]);
                final String keptText = res.getQuantityString(R.plurals.design_kept_count, c[1], c[1]);
                final TextView[] shown = skin == Appearance.Skin.ZORRO ? new TextView[]{activity.findViewById(R.id.cleaning_counts)}
                        : new TextView[]{activity.findViewById(R.id.cleaning_kept_count), activity.findViewById(R.id.cleaning_dropped_count)};
                for (final TextView counts : shown) {
                    final String text = counts.getText().toString();
                    if (total == 0) continue;     // "nothing to remove" has its own sentence below
                    // a unit wider than its line may swap its no-break space for an ordinary one; the words and numbers are what is compared
                    final String plain = text.replace('\u00A0', ' ').toLowerCase(java.util.Locale.ROOT);
                    final String dropped = droppedText.replace('\u00A0', ' ').toLowerCase(java.util.Locale.ROOT), kept = keptText.replace('\u00A0', ' ').toLowerCase(java.util.Locale.ROOT);
                    assertTrue(cell + ": the right plural form " + text, skin == Appearance.Skin.ZORRO ? plain.contains(dropped) && plain.contains(kept)
                            : plain.equals(counts.getId() == R.id.cleaning_kept_count ? kept : dropped));
                    final Layout layout = counts.getLayout();
                    for (int line = 0; line < layout.getLineCount(); line++) {
                        final String piece = text.substring(layout.getLineStart(line), layout.getLineEnd(line)).replace(',', ' ').replace('·', ' ').replace(' ', ' ').trim();
                        assertFalse(cell + ": line " + line + " is empty or only a separator: '" + text + "'", piece.isEmpty());
                        assertFalse(cell + ": line " + line + " is a bare number (orphan count): '" + text + "'", piece.matches("\\d+"));
                    }
                    if (locale.equals("es")) assertFalse(cell + ": one Spanish term per meaning: " + text, text.contains("quitad") || text.contains("dejad"));
                    assertFalse(cell + ": no spaced separator remains", text.contains(" · "));
                }
                if (total == 0) assertEquals(skin + " " + locale, activity.getString(R.string.no_parameters), ((TextView) activity.findViewById(R.id.cleaning_clean_text)).getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void spanishCountsUseOnePairOfTermsAndRealPlurals() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "es", 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
        try {
            final var res = controller.get().getResources();
            assertEquals("1 eliminado".replace(' ', ' '), res.getQuantityString(R.plurals.design_dropped_count, 1, 1));
            assertEquals("2 eliminados".replace(' ', ' '), res.getQuantityString(R.plurals.design_dropped_count, 2, 2));
            assertEquals("0 eliminados".replace(' ', ' '), res.getQuantityString(R.plurals.design_dropped_count, 0, 0));
            assertEquals("1 conservado".replace(' ', ' '), res.getQuantityString(R.plurals.design_kept_count, 1, 1));
            assertEquals("5 conservados".replace(' ', ' '), res.getQuantityString(R.plurals.design_kept_inline, 5, 5));
        } finally { controller.pause().stop().destroy(); }
    }

    // ------------------------------------------------------------------------------------------------ F3 rule names
    private static final java.util.Map<FastCleanEnum, String> TOKENS = new java.util.EnumMap<>(FastCleanEnum.class);
    static {
        for (final String[] pair : new String[][]{{"YOUTUBE", "YouTube"}, {"YOUTU_BE", "youtu.be"}, {"ALL_INTERNET", "AllTheInternet"}, {"AOL", "AOL"},
                {"ARCHIVE", "Internet Archive"}, {"ASK", "Ask.com"}, {"BAIDU", "Baidu"}, {"BASE", "BASE"}, {"BING", "Bing"}, {"BRAVE", "Brave Search"},
                {"CENTRUM", "Centrum"}, {"DOGPILE", "Dogpile"}, {"DUCkDUCK", "DuckDuckGo"}, {"ECOSIA", "Ecosia"}, {"EGERIN", "Egerin"},
                {"FIREBALL", "Fireball"}, {"GOO", "goo"}, {"GOOGLE", "Google"}, {"LYCOS", "Lycos"}, {"MOJEEK", "Mojeek"}, {"NAVER", "Naver"},
                {"NATE", "Daum"}, {"QUANT", "Qwant"}, {"RAMBLER", "Rambler"}, {"SEZNAM", "Seznam"}, {"SOGOU", "Sogou"}, {"SWISSCOWS", "Swisscows"},
                {"YANDEX", "Yandex"}, {"YAHOO", "Yahoo"}, {"YOUDAO", "Youdao"}, {"YEP", "Yep"}, {"WEBCRAWLER", "WebCrawler"}, {"WOLFRAM", "Wolfram Alpha"}})
            TOKENS.put(FastCleanEnum.valueOf(pair[0]), pair[1]);
    }

    /**
     * Each display name is a brand, a site address or an official product name, never a generic English descriptor in a cs/es/ru sentence. The names
     * that keep two words are the sites' own: "Internet Archive" (the organisation), "Brave Search" (the product at search.brave.com) and
     * "Wolfram Alpha". Every rule is named, the raw constant is still the identity, and the sentence around the name is localized.
     */
    @Test public void ruleNamesAreBrandTokensAndNoGenericEnglishDescriptorSurvives() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
        try {
            final var res = controller.get().getResources();
            assertEquals("every rule is covered by the claim table", FastCleanEnum.values().length, TOKENS.size());
            final var seen = new java.util.HashSet<String>();
            for (final FastCleanEnum rule : FastCleanEnum.values()) {
                final String name = res.getString(CleaningRuleNames.of(rule));
                assertEquals(rule.name(), TOKENS.get(rule), name);
                assertTrue(rule + " names are distinct: " + name, seen.add(name));
                if (!name.equals("Brave Search")) assertFalse(rule + ": no generic descriptor in " + name, name.matches(".*\\b(Search|links?)\\b.*"));
            }
        } finally { controller.pause().stop().destroy(); }
        // the sentences are localized around the untranslated token, in every language
        for (String locale : new String[]{"cs", "es", "ru"}) {
            ActualCleaningHostTest.select(application, locale, 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var c = launch(application, ViewUtils.URL_TO_PROCESS, "https://search.yahoo.com/s?p=a&p=b");
            try {
                final var rows = (ViewGroup) c.get().findViewById(R.id.dynamicLayout);
                CleaningTestRows.prepare(c.get(), 1); // explicit setup before passive reason observations
                final String kept = ((TextView) CleaningTestRows.existing(c.get(), 0).findViewById(R.id.cleaning_parameter_explanation)).getText().toString();
                final String later = ((TextView) CleaningTestRows.existing(c.get(), 1).findViewById(R.id.cleaning_parameter_explanation)).getText().toString();
                for (final String sentence : new String[]{kept, later}) {
                    assertTrue(locale + " names the site: " + sentence, sentence.contains("Yahoo"));
                    assertFalse(locale + ": no leftover English descriptor: " + sentence, sentence.contains("Search"));
                    assertFalse(locale + ": no English sentence words: " + sentence, sentence.matches(".*\\b(rule|kept|first|matching|occurrence)\\b.*"));
                }
            } finally { c.pause().stop().destroy(); }
        }
    }

    // ------------------------------------------------------------------------------------------------ F5/F6 row metadata
    /**
     * The visible row shows the occurrence/location once (the label beside the state) and the reason alone; the P-038 sentence is the reason node's
     * spoken description. In Zorro the label sits next to the stamp, not centred in the gap before the action.
     */
    @Test public void rowsShowOccurrenceAndLocationOnceAndZorroKeepsTheLabelBesideTheStamp() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (String locale : LOCALES) for (int profile : new int[]{0, 1, 2, 3, 4}) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
                final var rows = CleaningTestRows.all(activity);
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
                final float density = activity.getResources().getDisplayMetrics().density;
                for (int i = 0; i < 5; i++) {
                    final View item = rows.get(i);
                    final String cell = skin + " " + locale + " p" + profile + " row" + i;
                    final TextView label = item.findViewById(R.id.cleaning_parameter_label), reason = item.findViewById(R.id.cleaning_parameter_explanation);
                    final String location = activity.getString(i < 3 ? R.string.cleaning_query : R.string.cleaning_fragment);
                    final String expectedLabel = activity.getString(skin == Appearance.Skin.ZORRO ? R.string.design_position_e : R.string.design_position,
                            location.substring(0, 1).toUpperCase(activity.getResources().getConfiguration().getLocales().get(0)) + location.substring(1), i + 1, 5);
                    assertEquals(cell, expectedLabel, label.getText().toString());
                    final String shown = reason.getText().toString();
                    assertFalse(cell + ": the reason does not repeat the occurrence number: " + shown, shown.matches(".*\\b" + (i + 1) + "\\b.*") && shown.contains(location.toLowerCase(java.util.Locale.ROOT) + ":"));
                    assertEquals(cell + ": the spoken node keeps the full P-038 sentence",
                            activity.getString(R.string.cleaning_occurrence_reason, i + 1, location, shown), String.valueOf(reason.getContentDescription()));
                    assertEquals(cell + ": the label is not hidden", View.VISIBLE, label.getVisibility());
                    org.robolectric.shadows.ShadowLooper.idleMainLooper();   // the label may drop under the stamp when a word would split
                    ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
                    final Layout labelLayout = label.getLayout();
                    final String labelText = label.getText().toString();
                    for (int line = 0; line + 1 < labelLayout.getLineCount(); line++) {
                        final int end = labelLayout.getLineEnd(line);
                        assertFalse(cell + ": the label '" + labelText + "' splits a word at line " + line,
                                end > 0 && end < labelText.length() && Character.isLetterOrDigit(labelText.charAt(end - 1)) && Character.isLetterOrDigit(labelText.charAt(end)));
                    }
                    if (skin == Appearance.Skin.ZORRO) {
                        final View stamp = item.findViewById(R.id.cleaning_parameter_stamp), group = item.findViewById(R.id.cleaning_parameter_state_group);
                        assertSame(cell + ": stamp and label share one group", group, stamp.getParent().getParent() == group ? group : stamp.getParent());
                        final int gap = absLeft(label, item) - absRight(stamp, item);
                        final boolean sameLine = absTop(label, item) < absBottom(stamp, item);
                        if (sameLine) assertTrue(cell + ": the label is beside the stamp (gap " + gap / density + "dp)", gap >= 0 && gap <= Math.round(12 * density));
                    }
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    private static int absLeft(View v, View root) { int x = 0; for (View p = v; p != root; p = (View) p.getParent()) x += p.getLeft(); return x; }
    private static int absTop(View v, View root) { int y = 0; for (View p = v; p != root; p = (View) p.getParent()) y += p.getTop(); return y; }
    private static int absRight(View v, View root) { return absLeft(v, root) + v.getWidth(); }
    private static int absBottom(View v, View root) { return absTop(v, root) + v.getHeight(); }

    // ------------------------------------------------------------------------------------------------ route sheets (render + trapped owners)
    static String syntheticOnion() throws Exception {
        final byte[] key = new byte[32];
        final var digest = java.security.MessageDigest.getInstance("SHA3-256");
        digest.update(".onion checksum".getBytes(java.nio.charset.StandardCharsets.US_ASCII)); digest.update(key); digest.update((byte) 3);
        final byte[] sum = digest.digest(), raw = new byte[35];
        System.arraycopy(key, 0, raw, 0, 32); raw[32] = sum[0]; raw[33] = sum[1]; raw[34] = 3;
        final String alphabet = "abcdefghijklmnopqrstuvwxyz234567";
        final var out = new StringBuilder(); int buffer = 0, bits = 0;
        for (byte b : raw) { buffer = (buffer << 8) | (b & 255); bits += 8; while (bits >= 5) { out.append(alphabet.charAt((buffer >> (bits - 5)) & 31)); bits -= 5; } }
        return out + ".onion";
    }

    /**
     * Opens the real route sheet of each skin (Clear: the Route control; Zorro: Open on phones, the Route control on wide panes) for a direct,
     * onion (forced) and I2P (forced) destination, without confirming: nothing is opened, no preference is written. Draws viewport and whole content.
     */
    @Test public void routeSheetsOpenAndRenderForBothSkinsAndEveryRouteWithoutRunningAnything() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = ActualCleaningHostTest.output();
        final String[][] routes = {{"route-direct", CLEAN}, {"route-onion", "http://" + syntheticOnion() + "/page?utm_source=a&id=3"}, {"route-i2p", "http://synthetic.i2p/page?utm_source=a&id=3"}};
        int opened = 0;
        for (String locale : LOCALES) for (int profile : new int[]{0, 1, 2, 3, 4}) for (var skin : Appearance.Skin.values())
            for (var mode : profile == 0 || profile == 2 ? new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK} : new Appearance.Mode[]{Appearance.Mode.LIGHT}) {
                ActualCleaningHostTest.select(application, locale, profile, skin, mode);
                for (String[] route : routes) {
                    final var controller = launch(application, ViewUtils.URL_TO_PROCESS, route[1]);
                    try {
                        final PurlActivity activity = controller.get();
                        final var shadow = org.robolectric.Shadows.shadowOf(activity);
                        final boolean globalBefore = crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(application);
                        final View route0 = activity.findViewById(R.id.editor_route);
                        final View trigger = skin == Appearance.Skin.ZORRO && profile < 3 ? activity.findViewById(R.id.action_preview) : route0;
                        final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + profile + "-" + route[0];
                        if (trigger == null && skin == Appearance.Skin.ZORRO && profile >= 3) { assertNotNull(name + ": wide Zorro shows the route inline", activity.findViewById(R.id.route_inline)); continue; }
                        assertNotNull(name + ": a route control exists", trigger);
                        assertTrue(name, trigger.performClick());
                        final var dialog = ShadowDialog.getLatestDialog();
                        assertNotNull(name + ": the sheet opened", dialog);
                        assertTrue(name, dialog.isShowing());
                        opened++;
                        final View root = dialog.getWindow().getDecorView();
                        final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                        root.layout(0, 0, w, root.getMeasuredHeight());
                        org.robolectric.shadows.ShadowLooper.idleMainLooper();   // the actions row may stack when a word would split; lay out again, as a device does
                        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                        root.layout(0, 0, w, root.getMeasuredHeight());
                        ActualCleaningHostTest.settle(root);
                        ActualCleaningHostTest.assertFits(root, name + "-sheet", ActualCleaningHostTest.PROFILES[profile][0], false);
                        final var bitmap = Bitmap.createBitmap(w, Math.max(root.getMeasuredHeight(), 1), Bitmap.Config.ARGB_8888);
                        final var canvas = new Canvas(bitmap);
                        canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground));
                        root.draw(canvas);
                        try (var stream = new FileOutputStream(new File(output, name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
                        finally { bitmap.recycle(); }
                        // opening only: no viewer launched and the global route untouched
                        assertNull(name + ": no command ran", shadow.getNextStartedActivity());
                        assertEquals(name, globalBefore, crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(application));
                        dialog.dismiss();
                        assertNull(name + ": dismissing runs no Open", shadow.getNextStartedActivity());
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        System.out.println("ROUTE-SHEETS opened=" + opened);
        assertTrue(opened >= 4 * 3 * 2 * 3);
    }

    /** Existing copied feedback: Toasts are not views a host can draw; the exact text and the exact clipboard value are asserted instead. */
    @Test public void copiedFeedbackNamesThePrivateCopyAndWritesTheExactLink() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (String locale : LOCALES) {
            ActualCleaningHostTest.select(application, locale, 0, skin, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                activity.findViewById(R.id.action_copy).performClick();
                assertEquals(skin + " " + locale, activity.getString(R.string.url_copied_private), org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
                final var manager = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                assertEquals("https://www.novinky.cz/clanek/domaci-xyz-40412345", manager.getPrimaryClip().getItemAt(0).getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** The design's own compact320 cell (320x640, normal text) for like-for-like comparison with the original images; every locale, both skins, light and dark. */
    @Test public void compactOriginalCellRendersWholeInEveryLocaleSkinAndMode() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = ActualCleaningHostTest.output();
        for (var skin : Appearance.Skin.values()) for (String locale : LOCALES) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            if (mode == Appearance.Mode.DARK && !locale.equals("en") && !locale.equals("ru")) continue;
            ActualCleaningHostTest.select(application, locale, 5, skin, mode);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final View content = activity.findViewById(android.R.id.content);
                ActualCleaningHostTest.layoutContent(content, 5);
                final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-5-clean";
                ActualCleaningHostTest.assertFits(content, name, 320, true);
                ActualCleaningHostTest.capture(activity, content, 5, new File(output, name + ".png"));
                ActualCleaningHostTest.captureScrollers(activity, content, 5, output, name);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ------------------------------------------------------------------------------------------------ drawn hints
    private static int settle(View content, int profile) { ActualCleaningHostTest.layoutContent(content, profile); return 3; }

    /** The lowest row that carries drawn ink when {@code view} (background removed) is laid out at {@code height}; -1 when nothing is drawn. */
    private static int inkBottom(EditText view, int height) {
        final var background = view.getBackground();
        final int left = view.getLeft(), top = view.getTop(), right = view.getRight(), bottom = view.getBottom();
        view.setBackground(null);
        view.layout(left, top, right, top + height);
        final var bitmap = Bitmap.createBitmap(Math.max(1, right - left), Math.max(1, height), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        int last = -1;
        for (int y = 0; y < bitmap.getHeight(); y++) for (int x = 0; x < bitmap.getWidth(); x++) if (bitmap.getPixel(x, y) >>> 24 != 0) { last = y; break; }
        bitmap.recycle();
        view.setBackground(background);
        view.layout(left, top, right, bottom);
        return last;
    }

    /** A hint is whole only when it is actually drawn inside the field's own bounds: the same ink appears when the field is given extra room. */
    @Test public void emptyFieldsDrawTheirWholeHintInsideTheirOwnBounds() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int checked = 0;
        for (var skin : Appearance.Skin.values()) for (String locale : LOCALES) for (int profile : new int[]{0, 1, 2, 4, 5}) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.LIGHT);
            // the entry field of the empty draft, and the cleaned link erased to its hint
            for (final boolean entry : new boolean[]{true, false}) {
                final var controller = entry ? launch(application, null, null) : launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
                try {
                    final PurlActivity activity = controller.get();
                    if (!entry) ((EditText) activity.findViewById(R.id.base_url)).setText("");
                    settle(activity.findViewById(android.R.id.content), profile);
                    final var field = (EditText) activity.findViewById(entry ? R.id.original_url : R.id.base_url);
                    if (field.getHint() == null || field.getHint().length() == 0 || !field.isShown()) continue;
                    final String cell = skin + " " + locale + " p" + profile + (entry ? " entry" : " output") + " hint '" + field.getHint() + "'";
                    final int height = field.getHeight();
                    final int tight = inkBottom(field, height), roomy = inkBottom(field, height + 400);
                    final var shot = Bitmap.createBitmap(Math.max(1, field.getWidth()), Math.max(1, height), Bitmap.Config.ARGB_8888);
                    shot.eraseColor(0xFFFFFFFF);
                    field.draw(new Canvas(shot));
                    try (var stream = new FileOutputStream(new File(ActualCleaningHostTest.output(), "hint-" + skin.name().toLowerCase() + "-" + locale + "-" + profile + (entry ? "-entry" : "-output") + ".png"))) { shot.compress(Bitmap.CompressFormat.PNG, 100, stream); }
                    shot.recycle();
                    assertTrue(cell + ": the hint is drawn", tight >= 0);
                    assertEquals(cell + ": drawing in the field's own bounds loses no row of the hint", roomy, tight);
                    assertTrue(cell + ": the hint ends inside the bounds", tight < height);
                    checked++;
                } finally { controller.pause().stop().destroy(); }
            }
        }
        System.out.println("DRAWN-HINTS checked=" + checked);
        assertTrue(checked >= 20);
    }
}
