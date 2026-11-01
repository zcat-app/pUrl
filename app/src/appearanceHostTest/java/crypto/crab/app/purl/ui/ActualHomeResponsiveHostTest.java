package crypto.crab.app.purl.ui;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/**
 * P-054 Home cycle 6 (T-1): the whole Home content at the small landscape windows (640x360, 891x363, 891x411), normal and 200% text, both skins,
 * four locales. The window is the real viewport; each scrolling pane is also scrolled through its whole range and every position is drawn.
 * Checks are behavioural, not a mirror of the implementation: no shown text breaks inside an ordinary word that would have fit a line, no glyph line
 * leaves its text box or any ancestor, nothing is ellipsized or clipped vertically, every command stays shown with a 48dp target, and the union of the
 * scroll positions reaches the whole content of each pane. Host (Robolectric) evidence only: no device fonts, insets, IME or TalkBack.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualHomeResponsiveHostTest {
    private static final String LONG_LINK = "https://www.novinky.cz/clanek/domaci-xyz-40412345?utm_source=hp&page=2&utm_source=feed#dop_ab_variant=0&source=hp";
    private static final int[][] SIZES = {{640, 360}, {891, 363}, {891, 411}};

    private final List<ActivityController<MainActivity>> opened = new ArrayList<>();
    private ActivityController<MainActivity> launch() { final var c = Robolectric.buildActivity(MainActivity.class).setup(); opened.add(c); return c; }
    @After public void closeEveryActivity() {
        for (var controller : opened) if (!controller.get().isDestroyed()) controller.pause().stop().destroy();
        opened.clear();
    }

    private static void select(Appearance.Skin skin, Appearance.Mode mode, String locale, int width, int height, float font) { select(skin, mode, locale, width, height, font, true); }

    private static void select(Appearance.Skin skin, Appearance.Mode mode, String locale, int width, int height, float font, boolean land) {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        RuntimeEnvironment.setQualifiers(locale + "-w" + width + "dp-h" + height + "dp-" + (land ? "land" : "port") + "-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(font);
        final var selected = Appearance.defaults().select(skin).mode(mode);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }

    @Test public void homeContentIsWholeAndReachableAtShortLandscapeEnglish() throws Exception { content("en"); }
    @Test public void homeContentIsWholeAndReachableAtShortLandscapeCzech() throws Exception { content("cs"); }
    @Test public void homeContentIsWholeAndReachableAtShortLandscapeSpanish() throws Exception { content("es"); }
    @Test public void homeContentIsWholeAndReachableAtShortLandscapeRussian() throws Exception { content("ru"); }

    private void content(final String locale) throws Exception { content(locale, SIZES, true, "build/actual-home-responsive"); }

    /**
     * Cycle 7 (T-2): the narrow portrait phones, 320x891 and 320x480, at normal and 200% text. State 2 (Clear) restores the tips folded and unfolds them
     * only afterwards, so the arrangement of the tip rows is judged when they first appear, not at start-up.
     */
    private static final int[][] NARROW = {{320, 891}, {320, 480}};
    @Test public void narrowPhoneContentIsWholeAndScrolledFramesAreDrawnEnglish() throws Exception { content("en", NARROW, false, "build/actual-home-narrow"); }
    @Test public void narrowPhoneContentIsWholeAndScrolledFramesAreDrawnCzech() throws Exception { content("cs", NARROW, false, "build/actual-home-narrow"); }
    @Test public void narrowPhoneContentIsWholeAndScrolledFramesAreDrawnSpanish() throws Exception { content("es", NARROW, false, "build/actual-home-narrow"); }
    @Test public void narrowPhoneContentIsWholeAndScrolledFramesAreDrawnRussian() throws Exception { content("ru", NARROW, false, "build/actual-home-narrow"); }

    private void content(final String locale, final int[][] sizes, final boolean land, final String directory) throws Exception {
        final File output = new File(directory);
        assertTrue(output.isDirectory() || output.mkdirs());
        final List<String> bad = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        final List<String> tokens = new ArrayList<>();
        int runs = 0, images = 0, expectedRuns = 0;
        for (var skin : Appearance.Skin.values()) for (var size : sizes) for (float font : new float[] {1, 2}) for (var mode : Appearance.Mode.values()) {
            if (mode != Appearance.Mode.LIGHT && mode != Appearance.Mode.DARK) continue;
            for (int state = 0; state < 3; state++) {
                if (state == 1 && font != 2) continue; // the long wrapped link is the hardest field state; it matters most at 200%
                if (state == 2 && (land || font != 2 || skin != Appearance.Skin.CLEAR)) continue; // later-unfolded tips: Clear's narrow phones at 200%
                expectedRuns++;
                select(skin, mode, locale, size[0], size[1], font, land);
                var controller = launch();
                try {
                    if (state == 2) { // fold, save, recreate folded: the tip rows have never been laid out when the screen returns
                        controller.get().findViewById(R.id.tips_hide).performClick();
                        final android.os.Bundle saved = new android.os.Bundle();
                        controller.pause().saveInstanceState(saved).stop().destroy();
                        controller = org.robolectric.Robolectric.buildActivity(MainActivity.class).create(saved).start().restoreInstanceState(saved).resume().visible();
                        opened.add(controller);
                    }
                    final MainActivity activity = controller.get();
                    final int w = size[0] * 2, h = size[1] * 2;
                    final View content = activity.findViewById(android.R.id.content);
                    layoutAt(content, w, h);
                    if (state == 1) ((EditText) activity.findViewById(R.id.home_field)).setText(LONG_LINK + "&" + LONG_LINK);
                    if (state == 2) {
                        assertEquals("the restored tips are folded", View.GONE, activity.findViewById(R.id.tips_card).getVisibility());
                        idle(); layoutAt(content, w, h);
                        activity.findViewById(R.id.tips_hide).performClick(); // shown later
                    }
                    settle(content); idle(); layoutAt(content, w, h); idle(); layoutAt(content, w, h);
                    final String name = skin + "-" + mode + "-" + locale + "-" + size[0] + "x" + size[1] + "@" + Math.round(font * 100) + "-s" + state;
                    runs++;
                    wordsGlyphsAndTargets(activity, content, name, w, bad, tokens);
                    commandsAreShown(activity, content, skin, name, bad);
                    if (skin == Appearance.Skin.CLEAR) {
                        final View receive = activity.findViewById(R.id.live_receive);
                        notes.add(name + ": Receive row " + (receive instanceof android.widget.LinearLayout row && row.getOrientation() == android.widget.LinearLayout.VERTICAL ? "icon above text" : "icon beside text"));
                    }
                    final boolean twoPaneWindow = activity.findViewById(R.id.home_pane_row) != null;
                    final boolean stacked = twoPaneWindow && (skin == Appearance.Skin.CLEAR ? activity.findViewById(R.id.home_pane_ways).getVisibility() == View.GONE
                            : ((android.widget.LinearLayout) activity.findViewById(R.id.home_pane_row)).getOrientation() == android.widget.LinearLayout.VERTICAL);
                    final int panes = scrollPanes(content).size();
                    notes.add(name + ": " + (!twoPaneWindow ? "single column" : skin == Appearance.Skin.CLEAR ? (stacked ? "stacked (ways under clean)" : "side by side") : (stacked ? "stacked (tools under clean)" : "side by side")) + ", scrolling panes " + panes);
                    final boolean draw = land ? state == 0 && (font == 2 || size[0] == 640 && mode == Appearance.Mode.LIGHT) && (mode == Appearance.Mode.LIGHT || size[1] == 360 || size[0] == 891 && size[1] == 363)
                            : font == 2 && state != 1; // narrow phones: every 200% plain and later-unfolded run draws all overlapping scrolled frames
                    images += scrollThrough(activity, content, name, w, h, bad, notes, draw ? output : null);
                } finally { controller.pause().stop().destroy(); }
            }
        }
        Files.write(new File(output, "violations-" + locale + ".txt").toPath(), bad, StandardCharsets.UTF_8);
        Files.write(new File(output, "notes-" + locale + ".txt").toPath(), notes, StandardCharsets.UTF_8);
        assertEquals(expectedRuns, runs);
        assertEquals("Home's own texts hold no data token that could excuse a break", List.of(), tokens);
        if (land) assertEquals("2 skins x 3 sizes x (2 text sizes x 2 modes + 2 long-link modes)", 2 * 3 * 6, runs);
        else assertEquals("2 skins x 2 sizes x (2 text sizes x 2 modes + 2 long-link modes) + 4 Clear later-unfolded runs", 2 * 2 * 6 + 4, runs);
        assertTrue("Home responsive violations (" + bad.size() + "): " + bad.subList(0, Math.min(bad.size(), 30)), bad.isEmpty());
        assertTrue("some scrolled viewports were drawn", images > 0);
    }

    /** Where the wide pair still fits (891x411, ordinary text) Clear keeps its original two panes; the fallback is only for windows that need it. */
    @Test public void fittingWideWindowsKeepTheOriginalTwoPaneComposition() {
        for (String locale : new String[] {"en", "cs", "es", "ru"}) {
            select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, locale, 891, 411, 1);
            final var controller = launch();
            try {
                final MainActivity activity = controller.get();
                final View content = activity.findViewById(android.R.id.content);
                layoutAt(content, 1782, 822); idle(); layoutAt(content, 1782, 822);
                assertEquals(locale + ": the ways pane is still its own pane", View.VISIBLE, activity.findViewById(R.id.home_pane_ways).getVisibility());
                assertEquals(locale + ": both panes scroll", 2, scrollPanes(content).size());
                assertTrue(locale + ": the tips are right of the field card", leftIn(activity.findViewById(R.id.tips_card), content) > leftIn(activity.findViewById(R.id.home_field), content));
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** The fallback moves the same views: the stacked order is heading, field card, ways, tips card, steps; folding and showing the tips still works and re-judges nothing twice. */
    @Test public void stackedHomeKeepsEveryViewIdOrderAndTheTipsFold() {
        select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "ru", 640, 360, 2);
        final var controller = launch();
        try {
            final MainActivity activity = controller.get();
            final View content = activity.findViewById(android.R.id.content);
            layoutAt(content, 1280, 720); idle(); layoutAt(content, 1280, 720);
            assertEquals("the narrow large-text window stacks", View.GONE, activity.findViewById(R.id.home_pane_ways).getVisibility());
            assertEquals("one scrolling content pane remains beside the rail", 1, scrollPanes(content).size());
            final int[] order = {R.id.home_field, R.id.home_paste, R.id.manual, R.id.tips_hide, R.id.tips_card};
            int previous = -1;
            for (int id : order) {
                final View v = activity.findViewById(id);
                assertNotNull(activity.getResources().getResourceEntryName(id), v);
                assertTrue(activity.getResources().getResourceEntryName(id) + " follows the previous view", topIn(v, content) >= previous);
                previous = topIn(v, content);
            }
            assertNotNull(activity.findViewById(R.id.live_receive));
            activity.findViewById(R.id.tips_hide).performClick();
            assertEquals(View.GONE, activity.findViewById(R.id.tips_card).getVisibility());
            activity.findViewById(R.id.tips_hide).performClick();
            assertEquals(View.VISIBLE, activity.findViewById(R.id.tips_card).getVisibility());
            activity.findViewById(R.id.live_receive).performClick();
            assertNotNull(shadowOf(activity).getNextStartedActivity());
        } finally { controller.pause().stop().destroy(); }
    }

    /**
     * The shared navigation helper (the corrected, immutable About4 source) may only widen the rail: at normal and 200% text, tall and short, the rail column is
     * never narrower than its 96dp layout width, and its logo and every destination are centred on that column.
     */
    @Test public void wideRailsAreNeverNarrowedAndKeepLogoAndItemsCentred() {
        final int[][] windows = {{900, 700}, {891, 411}, {891, 363}, {640, 360}};
        for (String locale : new String[] {"en", "cs", "ru"}) for (var window : windows) for (float font : new float[] {1, 2}) {
            select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, locale, window[0], window[1], font);
            final var controller = launch();
            try {
                final MainActivity activity = controller.get();
                final float density = activity.getResources().getDisplayMetrics().density;
                final View content = activity.findViewById(android.R.id.content);
                layoutAt(content, window[0] * 2, window[1] * 2); idle(); layoutAt(content, window[0] * 2, window[1] * 2);
                final String at = locale + " " + window[0] + "x" + window[1] + "@" + Math.round(font * 100);
                final View first = activity.findViewById(R.id.nav_clean);
                View column = (View) first.getParent();
                while (column instanceof android.widget.RadioGroup || column instanceof ScrollView) column = (View) column.getParent();
                assertTrue(at + ": the rail is never narrower than 96dp (" + column.getWidth() + ")", column.getWidth() >= Math.round(96 * density));
                final android.widget.LinearLayout rail = (android.widget.LinearLayout) column;
                assertTrue(at + ": the logo is centred", rail.getChildAt(0) instanceof android.widget.ImageView logo
                        && Math.abs(logo.getLeft() + logo.getWidth() / 2 - rail.getWidth() / 2) <= 1);
                for (int id : new int[] {R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings}) {
                    final View item = activity.findViewById(id);
                    final int centre = leftIn(item, rail) + item.getWidth() / 2;
                    assertTrue(at + ": " + idName(activity, id) + " is centred (" + centre + " vs " + rail.getWidth() / 2 + ")", Math.abs(centre - rail.getWidth() / 2) <= 1 + 2 * density);
                    assertTrue(at + ": " + idName(activity, id) + " stays inside the rail", leftIn(item, rail) >= 0 && leftIn(item, rail) + item.getWidth() <= rail.getWidth());
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /**
     * Cycle 7: after the tips have been scrolled to and the Activity is recreated, the rearranged Home (stacked panes, or compact tip rows) is judged again
     * from its real layout. The restored pane still scrolls from its first to its last control, every text is whole, and Receive still launches. This asserts
     * reachability only: the restored scroll offset is recorded, not promised (host evidence, not a process-death experiment).
     */
    @Test public void rearrangedHomeStaysWholeAndReachableAfterRecreation() {
        final Object[][] cases = {
                {Appearance.Skin.CLEAR, "ru", 640, 360, true}, {Appearance.Skin.CLEAR, "ru", 320, 480, false}, {Appearance.Skin.CLEAR, "ru", 320, 891, false},
                {Appearance.Skin.CLEAR, "es", 320, 480, false}, {Appearance.Skin.ZORRO, "es", 640, 360, true}, {Appearance.Skin.ZORRO, "ru", 320, 480, false}};
        final List<String> bad = new ArrayList<>();
        for (Object[] c : cases) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            final var skin = (Appearance.Skin) c[0];
            final String locale = (String) c[1];
            final int width = (Integer) c[2], height = (Integer) c[3];
            final boolean land = (Boolean) c[4];
            select(skin, mode, locale, width, height, 2, land);
            var controller = launch();
            final String name = "recreate-" + skin + "-" + mode + "-" + locale + "-" + width + "x" + height;
            final int w = width * 2, h = height * 2;
            View content = controller.get().findViewById(android.R.id.content);
            layoutAt(content, w, h); idle(); layoutAt(content, w, h);
            final var before = scrollPanes(content);
            assertFalse(name + ": a scrolling pane exists", before.isEmpty());
            final ScrollView pane = before.get(before.size() - 1);
            pane.scrollTo(0, HomeTextAudit.range(pane) * 3 / 5);
            final android.os.Bundle saved = new android.os.Bundle();
            controller.pause().saveInstanceState(saved).stop().destroy();
            controller = org.robolectric.Robolectric.buildActivity(MainActivity.class).create(saved).start().restoreInstanceState(saved).resume().visible();
            opened.add(controller);
            final MainActivity activity = controller.get();
            content = activity.findViewById(android.R.id.content);
            layoutAt(content, w, h); idle(); layoutAt(content, w, h); idle(); layoutAt(content, w, h);
            final var after = scrollPanes(content);
            if (after.isEmpty()) { bad.add(name + ": no scrolling pane after recreation"); continue; }
            for (ScrollView restored : after) {
                final int range = HomeTextAudit.range(restored);
                if (restored.getScrollY() < 0 || restored.getScrollY() > range) bad.add(name + ": the restored offset " + restored.getScrollY() + " is outside 0.." + range);
                HomeTextAudit.reachesBothEnds(restored, content, 0, name, bad);
            }
            wordsGlyphsAndTargets(activity, content, name, w, bad, new ArrayList<>());
            commandsAreShown(activity, content, skin, name, bad);
            final View receive = activity.findViewById(R.id.live_receive);
            receive.performClick();
            final var started = shadowOf(activity).getNextStartedActivity();
            if (started == null || !started.getBooleanExtra(crypto.crab.app.purl.ui.web.PrivateLibraryActivity.RECEIVE_LIVE, false)) bad.add(name + ": Receive no longer launches the Library's live receive");
            controller.pause().stop().destroy();
        }
        assertTrue("recreation violations (" + bad.size() + "): " + bad.subList(0, Math.min(bad.size(), 20)), bad.isEmpty());
    }

    /**
     * The data-token rule is deliberately narrow: URLs and onion/I2P host names only. It never excuses a word of Home's own copy in any locale.
     */
    @Test public void onlyDataTokensAreDistinctFromOrdinaryWords() {
        for (String token : new String[] {"https://www.example.org/a?b=c", "abcdefghijklmnop.onion", "abcdefghijklmnopqrstuvwxyz234567.b32.i2p", "site.i2p"})
            assertTrue(token, HomeTextAudit.dataToken(token));
        for (String ordinary : new String[] {"\u0411\u0438\u0431\u043b\u0438\u043e\u0442\u0435\u043a\u0435.", "pURL", "Biblioteca.", "Kn\u0129hovn\u011b", "utm_source=hp", "portapapeles", "\u201epURL"})
            assertFalse(ordinary, HomeTextAudit.dataToken(ordinary));
        final Application application = ApplicationProvider.getApplicationContext();
        for (String locale : new String[] {"en", "cs", "es", "ru"}) {
            select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, locale, 411, 891, 1, false);
            final var controller = launch();
            try {
                for (String key : new String[] {"home_title", "home_sub", "home_ways", "way_share_t", "way_share_d", "way_cut_t", "way_cut_d", "way_edit_t", "way_edit_d", "way_receive_t", "way_receive_d"}) {
                    final String text = controller.get().getString(application.getResources().getIdentifier(key, "string", application.getPackageName()));
                    for (String word : text.split("\\s+")) assertFalse(locale + " " + key + " word \"" + word + "\"", HomeTextAudit.dataToken(word));
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void overflowDialogIsWholeAndReachableAtShortLandscapeEnglish() throws Exception { dialog("en"); }
    @Test public void overflowDialogIsWholeAndReachableAtShortLandscapeCzech() throws Exception { dialog("cs"); }
    @Test public void overflowDialogIsWholeAndReachableAtShortLandscapeSpanish() throws Exception { dialog("es"); }
    @Test public void overflowDialogIsWholeAndReachableAtShortLandscapeRussian() throws Exception { dialog("ru"); }

    private void dialog(final String locale) throws Exception {
        final File output = new File("build/actual-home-responsive");
        assertTrue(output.isDirectory() || output.mkdirs());
        final List<String> bad = new ArrayList<>();
        int runs = 0;
        for (var size : SIZES) for (float font : new float[] {1, 2}) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            select(Appearance.Skin.CLEAR, mode, locale, size[0], size[1], font);
            final var controller = launch();
            try {
                final MainActivity activity = controller.get();
                final float density = activity.getResources().getDisplayMetrics().density;
                activity.findViewById(R.id.home_overflow).performClick();
                final var dialog = (androidx.appcompat.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
                assertNotNull(dialog);
                final String name = "dialog-" + mode + "-" + locale + "-" + size[0] + "x" + size[1] + "@" + Math.round(font * 100);
                final int screenW = Math.round(size[0] * density), screenH = Math.round(size[1] * density);
                final View decor = dialog.getWindow().getDecorView();
                for (int pass = 0; pass < 2; pass++) {
                    decor.measure(View.MeasureSpec.makeMeasureSpec(Math.min(screenW - Math.round(48 * density), Math.round(560 * density)), View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(screenH, View.MeasureSpec.AT_MOST));
                    decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                    idle();
                }
                runs++;
                if (decor.getHeight() > screenH) bad.add(name + ": the dialog is taller than the window (" + decor.getHeight() + " > " + screenH + ")");
                final List<TextView> rows = new ArrayList<>();
                for (View v : allViews(decor)) if (v instanceof TextView t && "home.choice.row".equals(t.getTag())) rows.add(t);
                final View cancel = dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
                final View title = decor.findViewById(androidx.appcompat.R.id.alertTitle);
                assertEquals(name + ": About and Exit", 2, rows.size());
                assertNotNull(name + ": Cancel", cancel);
                final List<View> targets = new ArrayList<>(rows);
                targets.add(cancel);
                if (title != null) targets.add(0, title);
                ScrollView sheet = null;
                for (View v : allViews(decor)) if (v instanceof ScrollView s && isAncestor(s, rows.get(0))) sheet = s;
                assertNotNull(name + ": the one sheet scroller", sheet);
                final View column = sheet.getChildAt(0);
                final int range = Math.max(0, column.getHeight() + sheet.getPaddingTop() + sheet.getPaddingBottom() - sheet.getHeight());
                for (View target : targets) {
                    final int top = topIn(target, column);
                    sheet.scrollTo(0, Math.max(0, Math.min(top, range)));
                    final int shown = top - sheet.getScrollY() + sheet.getPaddingTop();
                    if (shown < 0 || shown + target.getHeight() > sheet.getHeight()) bad.add(name + ": a target cannot be scrolled fully into the sheet (" + shown + ".." + (shown + target.getHeight()) + " of " + sheet.getHeight() + ")");
                    if (target instanceof TextView t && t.getLayout() != null) wholeText(t, decor, name + " " + t.getText(), bad);
                    if (target != title && target.getHeight() < Math.round(48 * density) - 1) bad.add(name + ": a target is smaller than 48dp");
                }
                sheet.scrollTo(0, 0);
                if (font == 2 && mode == Appearance.Mode.DARK || size[0] == 640 && font == 2) {
                    final var bitmap = Bitmap.createBitmap(Math.max(1, decor.getWidth()), Math.max(1, decor.getHeight()), Bitmap.Config.ARGB_8888);
                    final var canvas = new Canvas(bitmap);
                    canvas.drawColor(AppearanceResources.color(activity, R.attr.purlBackground));
                    decor.draw(canvas);
                    try (var stream = new FileOutputStream(new File(output, name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
                    finally { bitmap.recycle(); }
                }
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); }
        }
        Files.write(new File(output, "dialog-violations-" + locale + ".txt").toPath(), bad, StandardCharsets.UTF_8);
        assertEquals(3 * 2 * 2, runs);
        assertTrue("dialog violations (" + bad.size() + "): " + bad.subList(0, Math.min(bad.size(), 20)), bad.isEmpty());
    }

    // ---- checks ----

    /**
     * Words: a line may end inside a token only when that whole word could not have fitted a line (or at a real boundary such as a hyphen).
     * Glyphs: every laid-out line stays inside the text box and every ancestor, no ellipsis, no vertical clip. Targets: named and 48dp.
     */
    private static void wordsGlyphsAndTargets(MainActivity activity, View content, String name, int w, List<String> bad, List<String> tokens) {
        final float density = activity.getResources().getDisplayMetrics().density;
        for (View v : allViews(content)) {
            if (v == content || !shownWithin(v, content) || v.getWidth() == 0 || v.getHeight() == 0) continue;
            final String id = v.getId() == View.NO_ID ? v.getClass().getSimpleName() : idName(activity, v.getId());
            if (v instanceof TextView t && !(v instanceof EditText) && t.getLayout() != null && t.getText().length() > 0) HomeTextAudit.wholeText(t, name + " " + id, bad, tokens);
            int x = 0;
            for (View p = v; p != content; p = (View) p.getParent()) {
                x += p.getLeft();
                final View parent = (View) p.getParent();
                if (p.getLeft() < 0 || p.getRight() > parent.getWidth()) { bad.add(name + ": " + id + " leaves its parent horizontally (" + p.getLeft() + ".." + p.getRight() + " of " + parent.getWidth() + ")"); break; }
            }
            if (x < 0 || x + v.getWidth() > w + 1) bad.add(name + ": " + id + " leaves the window horizontally");
            if (v.isClickable() && !(v instanceof EditText)) {
                final int min = Math.round(48 * density);
                if (v.getHeight() < min - 1 || v.getWidth() < min - 1) bad.add(name + ": target " + id + " smaller than 48dp (" + v.getWidth() + "x" + v.getHeight() + "px)");
                final boolean named = v instanceof TextView t && t.getText().length() > 0 || v.getContentDescription() != null && v.getContentDescription().length() > 0 || hasText(v);
                if (!named) bad.add(name + ": target " + id + " has no accessible name");
            }
        }
    }

    private static void wholeText(TextView t, View root, String where, List<String> bad) { HomeTextAudit.wholeText(t, where, bad, new ArrayList<>()); }

    private static void commandsAreShown(MainActivity activity, View content, Appearance.Skin skin, String name, List<String> bad) {
        final boolean zorro = skin == Appearance.Skin.ZORRO;
        final int[] must = zorro ? new int[] {R.id.home_field, R.id.manual, R.id.home_paste, R.id.address, R.id.archive, R.id.private_library, R.id.live_receive, R.id.settings, R.id.guide, R.id.about, R.id.exit, R.id.home_settings}
                : new int[] {R.id.home_field, R.id.home_paste, R.id.manual, R.id.tips_hide, R.id.live_receive, R.id.action_info, R.id.home_overflow, R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library,
                        content.getWidth() >= 1200 ? R.id.nav_settings : R.id.design_settings}; // Settings is in the rail from 600dp and in the header on a phone
        for (int id : must) {
            final View view = activity.findViewById(id);
            if (view == null) { bad.add(name + ": missing " + idName(activity, id)); continue; }
            boolean shown = shownWithin(view, content);
            // Clear's navigation exists once as the rail and once as the bottom bar; the one that belongs to the window is the shown one
            for (View candidate : allViews(content)) if (!shown && candidate.getId() == id && shownWithin(candidate, content)) shown = true;
            if (!shown) bad.add(name + ": hidden " + idName(activity, id));
        }
        // the pinned header and rail belong to the window itself, not to a scroll position
        for (int id : zorro ? new int[] {R.id.home_settings} : new int[] {R.id.action_info, R.id.home_overflow}) {
            final View view = activity.findViewById(id);
            if (view == null) continue;
            final int top = topIn(view, content), left = leftIn(view, content);
            if (top < 0 || top + view.getHeight() > content.getHeight() || left < 0 || left + view.getWidth() > content.getWidth()) bad.add(name + ": pinned " + idName(activity, id) + " is outside the window");
        }
    }

    private static List<ScrollView> scrollPanes(View content) {
        final List<ScrollView> panes = new ArrayList<>();
        for (View v : allViews(content)) if (v instanceof ScrollView s && shownWithin(s, content) && s.getChildCount() > 0 && s.findViewById(R.id.nav_clean) == null) panes.add(s);
        return panes;
    }

    /**
     * Scrolls every content pane through its whole range in overlapping steps of 3/4 of its viewport; each step is drawn as the real window.
     * Reachability: the last step ends at the pane's content end, so the union of steps covers every pixel of the content.
     */
    private static int scrollThrough(MainActivity activity, View content, String name, int w, int h, List<String> bad, List<String> notes, File output) throws Exception {
        final var panes = scrollPanes(content);
        int steps = 1;
        for (ScrollView pane : panes) {
            final int range = Math.max(0, pane.getChildAt(0).getHeight() + pane.getPaddingTop() + pane.getPaddingBottom() - pane.getHeight());
            steps = Math.max(steps, 1 + (int) Math.ceil(range / (pane.getHeight() * 0.75)));
            pane.scrollTo(0, range);
            if (pane.getScrollY() < range - 1) bad.add(name + ": a pane cannot scroll to its end (" + pane.getScrollY() + " < " + range + ")");
            pane.scrollTo(0, 0);
        }
        int drawn = 0;
        for (int step = 0; step < steps; step++) {
            for (ScrollView pane : panes) {
                final int range = Math.max(0, pane.getChildAt(0).getHeight() + pane.getPaddingTop() + pane.getPaddingBottom() - pane.getHeight());
                pane.scrollTo(0, step == steps - 1 ? range : Math.min(range, (int) (step * pane.getHeight() * 0.75)));
            }
            if (output == null) continue;
            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final var canvas = new Canvas(bitmap);
            canvas.drawColor(AppearanceResources.color(activity, R.attr.purlBackground));
            content.draw(canvas);
            try (var stream = new FileOutputStream(new File(output, name + "-y" + step + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
            finally { bitmap.recycle(); }
            drawn++;
        }
        notes.add(name + ": " + steps + " scroll step(s) per pane, " + drawn + " image(s)");
        for (ScrollView pane : panes) pane.scrollTo(0, 0);
        return drawn;
    }

    // ---- helpers ----

    private static void layoutAt(View content, int w, int h) {
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, w, h);
    }
    private static void idle() { shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2)); }
    private static void settle(View view) {
        view.jumpDrawablesToCurrentState();
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) settle(group.getChildAt(i));
    }
    private static String idName(android.content.Context context, int id) {
        try { return context.getResources().getResourceEntryName(id); } catch (RuntimeException e) { return "#" + id; }
    }
    private static boolean hasText(View v) {
        if (v instanceof TextView t && t.getText().length() > 0) return true;
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) if (hasText(g.getChildAt(i))) return true;
        return false;
    }
    private static boolean isAncestor(View ancestor, View view) {
        for (android.view.ViewParent p = view.getParent(); p != null; p = p.getParent()) if (p == ancestor) return true;
        return false;
    }
    private static List<View> allViews(View root) {
        final var found = new ArrayList<View>();
        found.add(root);
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) found.addAll(allViews(group.getChildAt(i)));
        return found;
    }
    private static boolean shownWithin(View view, View stop) {
        for (View v = view; v != null; v = v.getParent() instanceof View p ? p : null) {
            if (v.getVisibility() != View.VISIBLE) return false;
            if (v == stop) return true;
        }
        return false;
    }
    private static int leftIn(View v, View root) { int x = 0; for (View p = v; p != root; p = (View) p.getParent()) x += p.getLeft(); return x; }
    private static int topIn(View v, View root) { int y = 0; for (View p = v; p != root; p = (View) p.getParent()) y += p.getTop(); return y; }
}
