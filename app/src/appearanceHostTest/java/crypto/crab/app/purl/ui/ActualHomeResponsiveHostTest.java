package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RadioButton;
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
import crypto.crab.app.purl.ui.web.PrivateLibraryActivity;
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
 * The whole Home content in short landscape and narrow portrait, at normal and 200% text in both skins,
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

    // The narrow portrait matrix includes the restored route chooser at 200% text.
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
                if (state == 2 && (land || font != 2)) continue; // restored chooser on narrow phones at 200%
                expectedRuns++;
                select(skin, mode, locale, size[0], size[1], font, land);
                final var controller = launch();
                try {
                    if (state == 2) {
                        final MainActivity before = controller.get();
                        before.<EditText>findViewById(R.id.home_field).setText(LONG_LINK);
                        setTorAndExpandChooser(before);
                        controller.recreate();
                    }
                    final MainActivity activity = controller.get();
                    final int w = size[0] * 2, h = size[1] * 2;
                    final View content = activity.findViewById(android.R.id.content);
                    final EditText input = activity.findViewById(R.id.home_field);
                    layoutAt(content, w, h);
                    if (state == 1) input.setText(LONG_LINK + "&" + LONG_LINK);
                    if (state == 2) {
                        assertEquals(LONG_LINK, input.getText().toString());
                        assertEquals(View.VISIBLE, activity.findViewById(R.id.home_route_chooser).getVisibility());
                        assertTrue(activity.<RadioButton>findViewById(R.id.visit_route_tor).isChecked());
                        assertNull(shadowOf(activity).getNextStartedActivity());
                    }
                    settle(content); idle(); layoutAt(content, w, h); idle(); layoutAt(content, w, h);
                    final String name = skin + "-" + mode + "-" + locale + "-" + size[0] + "x" + size[1] + "@" + Math.round(font * 100) + "-s" + state;
                    runs++;
                    wordsGlyphsAndTargets(activity, content, name, w, bad, tokens);
                    commandsAreShown(activity, content, skin, name, bad);
                    final int panes = scrollPanes(content).size();
                    if (panes != 1) bad.add(name + ": expected one Home task scroller, got " + panes);
                    final boolean draw = land ? state == 0 && (font == 2 || size[0] == 640 && mode == Appearance.Mode.LIGHT) && (mode == Appearance.Mode.LIGHT || size[1] == 360 || size[0] == 891 && size[1] == 363)
                            : font == 2 && state != 1; // draw every 200% plain and restored-chooser viewport
                    images += scrollThrough(activity, content, name, w, h, bad, notes, draw ? output : null);
                } finally { controller.pause().stop().destroy(); }
            }
        }
        Files.write(new File(output, "violations-" + locale + ".txt").toPath(), bad, StandardCharsets.UTF_8);
        Files.write(new File(output, "notes-" + locale + ".txt").toPath(), notes, StandardCharsets.UTF_8);
        assertEquals(expectedRuns, runs);
        assertEquals("Home's own texts hold no data token that could excuse a break", List.of(), tokens);
        if (land) assertEquals("2 skins x 3 sizes x (2 text sizes x 2 modes + 2 long-link modes)", 2 * 3 * 6, runs);
        else assertEquals("2 skins x 2 sizes x (2 text sizes x 2 modes + 2 long-link modes) + 8 restored-chooser runs", 2 * 2 * 6 + 8, runs);
        assertTrue("Home responsive violations (" + bad.size() + "): " + bad.subList(0, Math.min(bad.size(), 30)), bad.isEmpty());
        assertTrue("some scrolled viewports were drawn", images > 0);
    }

    @Test public void wideHomeKeepsOneTaskColumnAndPinnedMenu() {
        for (String locale : new String[] {"en", "cs", "es", "ru"}) for (var skin : Appearance.Skin.values()) {
            select(skin, Appearance.Mode.LIGHT, locale, 891, 411, 1);
            final var controller = launch();
            try {
                final MainActivity activity = controller.get();
                final View content = activity.findViewById(android.R.id.content);
                layoutAt(content, 1782, 822); idle(); layoutAt(content, 1782, 822);
                final ScrollView pane = activity.findViewById(R.id.home_task_scroll);
                assertEquals(locale + ": one task scroller", List.of(pane), scrollPanes(content));
                for (int id : new int[] {R.id.home_field, R.id.home_paste, R.id.manual, R.id.home_visit})
                    assertTrue(locale + ": " + idName(activity, id) + " belongs to the task",
                            isAncestor(pane, activity.findViewById(id)));
                final View menu = activity.findViewById(menuEntry(skin));
                assertFalse(locale + ": Menu stays outside the scroller", isAncestor(pane, menu));
                final int menuY = topIn(menu, content);
                pane.scrollTo(0, HomeTextAudit.range(pane));
                assertEquals(menuY, topIn(menu, content));
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void stackedHomeKeepsTaskOrderAndRouteRowsReachable() {
        for (var skin : Appearance.Skin.values()) {
            select(skin, Appearance.Mode.LIGHT, "ru", 640, 360, 2);
            final var controller = launch();
            try {
                final MainActivity activity = controller.get();
                activity.<EditText>findViewById(R.id.home_field).setText(LONG_LINK);
                setTorAndExpandChooser(activity);
                final View content = activity.findViewById(android.R.id.content);
                layoutAt(content, 1280, 720); idle(); layoutAt(content, 1280, 720);
                final ScrollView pane = activity.findViewById(R.id.home_task_scroll);
                assertEquals(List.of(pane), scrollPanes(content));
                final int[] order = {R.id.home_field, R.id.home_paste, R.id.manual,
                        R.id.home_visit, R.id.home_route_chooser};
                int previousBottom = -1;
                for (int id : order) {
                    final View view = activity.findViewById(id);
                    assertTrue(idName(activity, id) + " is shown", shownWithin(view, content));
                    final int top = topIn(view, content);
                    assertTrue(idName(activity, id) + " follows the previous control", top >= previousBottom);
                    previousBottom = top + view.getHeight();
                }
                final View chooser = activity.findViewById(R.id.home_route_chooser);
                View preceding = null;
                for (int id : new int[] {R.id.visit_route_direct, R.id.visit_route_tor, R.id.visit_route_nym}) {
                    final View row = activity.findViewById(id);
                    assertTrue(idName(activity, id) + " is in the chooser", shownWithin(row, chooser));
                    if (preceding != null) {
                        final int top = topIn(row, chooser);
                        final int precedingTop = topIn(preceding, chooser);
                        assertTrue(idName(activity, id) + " follows the previous route in reading order",
                                top >= precedingTop + preceding.getHeight()
                                        || top == precedingTop && leftIn(row, chooser) >= leftIn(preceding, chooser) + preceding.getWidth());
                    }
                    preceding = row;
                }
                final List<String> bad = new ArrayList<>();
                wordsGlyphsAndTargets(activity, content, skin.toString(), 1280, bad, new ArrayList<>());
                HomeTextAudit.reachesBothEnds(pane, content, 0, skin.toString(), bad);
                assertEquals(List.of(), bad);
                assertTrue(activity.<RadioButton>findViewById(R.id.visit_route_tor).isChecked());
                assertNull(shadowOf(activity).getNextStartedActivity());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    private static void setTorAndExpandChooser(MainActivity activity) {
        final View toggle = activity.findViewById(R.id.home_route_toggle);
        assertTrue(toggle.performClick());
        assertTrue(activity.findViewById(R.id.visit_route_tor).performClick());
        assertTrue(toggle.performClick());
        assertTrue(activity.<RadioButton>findViewById(R.id.visit_route_tor).isChecked());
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

    /** Check reachability after a focused draft and task scroll are restored in a new Activity. */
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
            final var controller = launch();
            final String name = "recreate-" + skin + "-" + mode + "-" + locale + "-" + width + "x" + height;
            final int w = width * 2, h = height * 2;
            final EditText before = controller.get().findViewById(R.id.home_field);
            before.setText(LONG_LINK);
            assertTrue(name + ": field can receive focus before recreation", before.requestFocus());
            View content = controller.get().findViewById(android.R.id.content);
            layoutAt(content, w, h); idle(); layoutAt(content, w, h);
            final ScrollView pane = controller.get().findViewById(R.id.home_task_scroll);
            pane.scrollTo(0, HomeTextAudit.range(pane) * 3 / 5);
            controller.recreate();
            final MainActivity activity = controller.get();
            final EditText restoredInput = activity.findViewById(R.id.home_field);
            assertEquals(name + ": exact draft after recreation", LONG_LINK, restoredInput.getText().toString());
            assertTrue(name + ": field can receive focus after recreation", restoredInput.requestFocus());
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
            final var menu = ActualHomeHostTest.openHomeMenu(activity, menuEntry(skin));
            final View receive = menu.findViewById(R.id.live_receive);
            assertTrue(receive.performClick());
            final Intent started = shadowOf(activity).getNextStartedActivity();
            assertNotNull(name + ": Receive opens Library", started);
            assertEquals(new ComponentName(activity, PrivateLibraryActivity.class), started.getComponent());
            assertTrue(started.getBooleanExtra(PrivateLibraryActivity.RECEIVE_LIVE, false));
            assertEquals(1, started.getExtras().size());
            assertNull(shadowOf(activity).getNextStartedActivity());
            idle();
            assertFalse(menu.isShowing());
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
        for (String locale : new String[] {"en", "cs", "es", "ru"}) {
            select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, locale, 411, 891, 1, false);
            final var controller = launch();
            try {
                for (int key : new int[] {R.string.home_intro_title, R.string.home_intro_body, R.string.home_zorro_guidance,
                        R.string.home_clean_link, R.string.appearance_visit, R.string.home_visit_route_title,
                        R.string.home_visit_nym_unavailable, R.string.ux_home_tools, R.string.ux_home_transfer}) {
                    final String text = controller.get().getString(key);
                    for (String word : text.split("\\s+")) assertFalse(locale + " " + idName(controller.get(), key) + " word \"" + word + "\"", HomeTextAudit.dataToken(word));
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void menusAreWholeAndReachableAtShortLandscapeEnglish() throws Exception { menus("en"); }
    @Test public void menusAreWholeAndReachableAtShortLandscapeCzech() throws Exception { menus("cs"); }
    @Test public void menusAreWholeAndReachableAtShortLandscapeSpanish() throws Exception { menus("es"); }
    @Test public void menusAreWholeAndReachableAtShortLandscapeRussian() throws Exception { menus("ru"); }

    private void menus(final String locale) throws Exception {
        final File output = new File("build/actual-home-responsive");
        assertTrue(output.isDirectory() || output.mkdirs());
        final List<String> bad = new ArrayList<>();
        int runs = 0;
        for (var skin : Appearance.Skin.values()) for (var size : SIZES)
            for (float font : new float[] {1, 2}) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                select(skin, mode, locale, size[0], size[1], font);
                final var controller = launch();
                try {
                    final MainActivity activity = controller.get();
                    final var dialog = ActualHomeHostTest.openHomeMenu(activity, menuEntry(skin));
                    final String name = "menu-" + skin + "-" + mode + "-" + locale + "-"
                            + size[0] + "x" + size[1] + "@" + Math.round(font * 100);
                    final int width = size[0] * 2, height = size[1] * 2;
                    final var scroll = ActualHomeHostTest.auditHomeMenuLayout(activity, dialog, width, height, name, bad);
                    final View close = dialog.findViewById(R.id.home_tools_close);
                    assertFalse(name + ": Close stays outside the row scroller", isAncestor(scroll, close));
                    final View decor = dialog.getWindow().getDecorView();
                    if (font == 2 && (mode == Appearance.Mode.DARK || size[0] == 640))
                        draw(activity, decor, width, height, new File(output, name + ".png"));
                    assertTrue(close.performClick());
                    idle();
                    assertFalse(dialog.isShowing());
                    assertNull(shadowOf(activity).getNextStartedActivity());
                    runs++;
                } finally { controller.pause().stop().destroy(); }
            }
        Files.write(new File(output, "menu-violations-" + locale + ".txt").toPath(), bad, StandardCharsets.UTF_8);
        assertEquals(2 * 3 * 2 * 2, runs);
        assertTrue("Menu violations (" + bad.size() + "): " + bad.subList(0, Math.min(bad.size(), 20)), bad.isEmpty());
    }

    private static int menuEntry(Appearance.Skin skin) {
        return skin == Appearance.Skin.ZORRO ? R.id.home_tools : R.id.home_overflow;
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

    private static void commandsAreShown(MainActivity activity, View content, Appearance.Skin skin, String name, List<String> bad) {
        final boolean zorro = skin == Appearance.Skin.ZORRO;
        final int[] must = zorro
                ? new int[] {R.id.home_field, R.id.manual, R.id.home_paste, R.id.home_visit, R.id.home_tools, R.id.home_settings}
                : new int[] {R.id.home_field, R.id.home_paste, R.id.manual, R.id.home_visit, R.id.home_overflow,
                        R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library,
                        content.getWidth() >= 1200 ? R.id.nav_settings : R.id.design_settings};
        for (int id : must) {
            final View view = activity.findViewById(id);
            if (view == null) { bad.add(name + ": missing " + idName(activity, id)); continue; }
            boolean shown = shownWithin(view, content);
            // Clear's navigation exists once as the rail and once as the bottom bar; the one that belongs to the window is the shown one
            for (View candidate : allViews(content)) if (!shown && candidate.getId() == id && shownWithin(candidate, content)) shown = true;
            if (!shown) bad.add(name + ": hidden " + idName(activity, id));
        }
        // the pinned header and rail belong to the window itself, not to a scroll position
        for (int id : zorro ? new int[] {R.id.home_settings, R.id.home_tools} : new int[] {R.id.home_overflow}) {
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
            draw(activity, content, w, h, new File(output, name + "-y" + step + ".png"));
            drawn++;
        }
        notes.add(name + ": " + steps + " scroll step(s) per pane, " + drawn + " image(s)");
        for (ScrollView pane : panes) pane.scrollTo(0, 0);
        return drawn;
    }

    // ---- helpers ----

    private static void draw(MainActivity activity, View content, int w, int h, File file) throws Exception {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(activity, R.attr.purlBackground));
        content.draw(canvas);
        try (var stream = new FileOutputStream(file)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }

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
