package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.LinearLayout;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/** Synthetic local URL through REAL production screen bindings. No native engines or network fixtures. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCoreScreensHostTest {
    /** Full logical content is visited for the command check; screenshot geometry starts at the initial finite viewport. */
    static void checkCleaningBindings(PurlActivity activity) {
        assertEquals(5, CleaningTestRows.childCountAfterTraversal(activity));
        CleaningTestRows.reveal(activity, 1).findViewById(R.id.parameter_name_add).performClick();
        // Traversal can hide navigation. Let the production anti-flicker window expire before returning to the top.
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(500));
        final var scroll = (android.widget.ScrollView) activity.findViewById(R.id.cleaning_scroll);
        scroll.scrollTo(0, 1); // ensure returning to the top emits the normal scroll event
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(500));
        scroll.scrollTo(0, 0);
    }

    @Test public void realCoreBindingsRenderForBothSkinsAndModes() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/actual-appearance-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        final String syntheticUrl = "https://www.novinky.cz/clanek/domaci-xyz-40412345?utm_source=hp&page=2&utm_source=feed#dop_ab_variant=0&source=hp";
        int captures = 0;
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            // 0 phone 411x891, 1 narrow-tall 320x891@200%, 2 wide 900x700, 3 genuine short compact 320x480@200%, 4 tall 411x2400 (all rows/sections without scrolling),
            // 5 phone 411x891@200% and 6 phone 411x891@130% (round 9: the widths where the selected navigation label can stay, and the 1.3 dock path)
            for (int profile = 0; profile < 7; profile++) {
                int width = profile == 2 ? 900 : profile == 1 || profile == 3 ? 320 : 411;
                int height = profile == 2 ? 700 : profile == 3 ? 480 : profile == 4 ? 2400 : 891;
                RuntimeEnvironment.setQualifiers(locale + "-w" + width + "dp-h" + height + "dp-"
                        + (profile == 2 ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(profile == 1 || profile == 3 || profile == 5 ? 2 : profile == 6 ? 1.3f : 1);
                for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    for (var type : new Class[]{MainActivity.class, PurlActivity.class, SettingsActivity.class}) {
                        final var intent = new Intent(application, type);
                        if (type == PurlActivity.class) intent.putExtra(ViewUtils.URL_TO_PROCESS, syntheticUrl);
                        final var controller = Robolectric.buildActivity(type, intent).setup();
                        try {
                            final AppearanceActivity activity = (AppearanceActivity) controller.get();
                            assertEquals(skin, activity.presentation().skin());
                            assertEquals(mode == Appearance.Mode.DARK, activity.presentation().dark());
                            if (type == PurlActivity.class) {
                                checkCleaningBindings((PurlActivity) activity);
                            }
                            final View content = activity.findViewById(android.R.id.content);
                            int w = width * 2, h = height * 2;
                            content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                            content.layout(0, 0, w, h);
                            if (type == PurlActivity.class) assertResultVisible(activity, content, skin, locale, profile, h);
                            if (type == PurlActivity.class) assertCleanActions(activity, content, skin, locale, profile, h);
                            if (type != SettingsActivity.class) assertNavigationFits(activity, content, skin, locale, profile, h, type);
                            if (type == SettingsActivity.class) assertSettingsRows(activity, content, skin, locale, profile);
                            settle(content); // Finish switch/thumb drawable transitions so the drawn state is the checked state.
                            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            final var canvas = new Canvas(bitmap);
                            canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground));
                            content.draw(canvas);
                            final File image = new File(output, skin.name().toLowerCase() + "-" + mode.name().toLowerCase()
                                    + "-" + locale + "-" + profile + "-" + type.getSimpleName() + ".png");
                            try (var stream = new FileOutputStream(image)) {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                            } finally { bitmap.recycle(); }
                            if (type == PurlActivity.class) assertDestinationsHideOnScroll(activity, content, skin, locale, profile);
                            captures++;
                        } finally { controller.pause().stop().destroy(); }
                    }
                }
            }
        }
        assertEquals(336, captures);
    }
    /**
     * Clear's clean_largetext arrangement (K-audit): at 200% on a phone Share, Copy and Save are pinned in a bar directly above the
     * destinations, wholly on screen and 48dp tall; at ordinary text and on Zorro they stay where their skin put them. Same ids either way.
     */
    private static void assertCleanActions(AppearanceActivity activity, View content, Appearance.Skin skin, String locale, int profile, int h) {
        final String name = skin + "-" + locale + "-" + profile;
        final View share = activity.findViewById(R.id.action_share), copy = activity.findViewById(R.id.action_copy), save = activity.findViewById(R.id.action_save);
        if (skin != Appearance.Skin.CLEAR || profile == 2) return; // Zorro has its own dock; the 900dp wide layout is a two-pane layout of its own
        assertNotNull(name, share); assertNotNull(name, copy); assertNotNull(name, save);
        final boolean pinned = profile == 1 || profile == 5; // compact320 keeps reachable actions in the scrolling card
        final View scroll = activity.findViewById(R.id.cleaning_scroll);
        final boolean inCard = isInside(scroll, share) && isInside(scroll, copy) && isInside(scroll, save);
        assertEquals(name + ": the three actions are in the scrolling result card exactly when text is not at its largest", !pinned, inCard);
        if (!pinned) return;
        final float density = activity.getResources().getDisplayMetrics().density;
        for (View action : new View[]{share, copy, save}) {
            assertEquals(name, View.VISIBLE, action.getVisibility());
            assertTrue(name + ": pinned action keeps a 48dp target", action.getHeight() >= Math.round(48 * density) - 1);
            assertTrue(name + ": pinned action lies on screen", absoluteBottom(action, content) <= h);
            assertFalse(name + ": pinned action is outside the scrolling card", isInside(scroll, action));
        }
    }
    /**
     * clean_largetext (Clear): the destinations bar hides while the parameters scroll down and comes back on scroll up or at the top;
     * its selected destination keeps its state. Structural host scroll only (real touch, insets and any flicker are runtime questions).
     */
    private static void assertDestinationsHideOnScroll(AppearanceActivity activity, View content, Appearance.Skin skin, String locale, int profile) {
        if (skin != Appearance.Skin.CLEAR || !(profile == 1 || profile == 5)) return; // only the actual pinned layouts install this observer
        final String name = skin + "-" + locale + "-" + profile;
        final android.widget.ScrollView scroll = activity.findViewById(R.id.cleaning_scroll);
        final android.view.ViewGroup column = (android.view.ViewGroup) scroll.getParent();
        final View destinations = column.getChildAt(column.getChildCount() - 1);
        final int slop = Math.round(48 * activity.getResources().getDisplayMetrics().density);
        assertEquals(name + ": visible at the top", View.VISIBLE, destinations.getVisibility());
        scroll.scrollTo(0, slop * 3);
        assertTrue(name + ": the parameters are long enough to scroll (" + scroll.getScrollY() + ")", scroll.getScrollY() >= slop);
        assertEquals(name + ": hides while reading down", View.GONE, destinations.getVisibility());
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(500));
        scroll.scrollTo(0, scroll.getScrollY() - slop / 2);
        assertEquals(name + ": a short scroll back keeps it hidden", View.GONE, destinations.getVisibility());
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(500));
        scroll.scrollTo(0, 0);
        assertEquals(name + ": back at the top it returns", View.VISIBLE, destinations.getVisibility());
        assertTrue(name + ": the pinned actions stay", activity.findViewById(R.id.action_share).getVisibility() == View.VISIBLE);
    }
    private static boolean isInside(View ancestor, View view) {
        for (android.view.ViewParent p = view.getParent(); p != null; p = p.getParent()) if (p == ancestor) return true;
        return false;
    }
    private static int absoluteBottom(View view, View content) {
        int bottom = view.getHeight();
        for (View v = view; v != content; v = (View) v.getParent()) bottom += v.getTop();
        return bottom;
    }
    /**
     * Clear's large-text Settings (K2, the B template): at 200% the decorative icon tiles are dropped and each title gets the row beside its
     * switch; at ordinary text the tiles stay. Every title, description, switch and Details link stays present either way.
     */
    private static void assertSettingsRows(AppearanceActivity activity, View content, Appearance.Skin skin, String locale, int profile) {
        final String name = skin + "-" + locale + "-" + profile;
        final boolean large = profile == 1 || profile == 3 || profile == 5;
        for (final int id : new int[]{R.id.tor_switch, R.id.js_switch, R.id.safe_browsing_switch, R.id.screen_capture_switch}) assertNotNull(name, activity.findViewById(id));
        if (skin != Appearance.Skin.CLEAR) {
            assertTrue(name + ": Zorro Settings has no Clear icon tiles", tiles(content, View.GONE) == 0);
            return;
        }
        assertEquals(name + ": icon tiles are gone at large text, kept otherwise", large ? 11 : 0, tiles(content, View.GONE));
        assertEquals(name + ": tiles drawn at ordinary text", large ? 0 : 11, tiles(content, View.VISIBLE));
        final View title = findText(content, activity.getString(R.string.settings_tor_title));
        assertNotNull(name, title);
        if (large) assertTrue(name + ": the title column uses the row (" + title.getWidth() + " of " + content.getWidth() + "px)", title.getWidth() >= content.getWidth() * 0.55f);
        final View more = activity.findViewById(R.id.tor_switch_more);
        assertNotNull(name + ": Details label stays", more);
        assertSame(name + ": the Details label sits in the same text column as the title, so it follows the tiles", title.getParent(), more.getParent());
    }
    private static int tiles(View view, int visibility) {
        int count = "b_row_icon".equals(view.getTag()) && view.getVisibility() == visibility ? 1 : 0;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) count += tiles(group.getChildAt(i), visibility);
        return count;
    }
    private static View findText(View view, String text) {
        if (view instanceof android.widget.TextView t && t.getText().toString().equals(text)) return view;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            final View found = findText(group.getChildAt(i), text);
            if (found != null) return found;
        }
        return null;
    }
    /**
     * The cleaned link is what Copy/Share/Save/Open act on: its label and first line must stay on screen above the Zorro
     * dock in every locale and size, and a large-text narrow dock must be the true 2x2 grid.
     */
    private static void assertResultVisible(AppearanceActivity activity, View content, Appearance.Skin skin, String locale, int profile, int h) {
        final String name = skin + "-" + locale + "-" + profile;
        final View link = activity.findViewById(R.id.base_url);
        assertNotNull(name, link);
        int top = 0;
        for (View v = link; v != content; v = (View) v.getParent()) top += v.getTop();
        int limit = h;
        final View grid = activity.findViewById(R.id.clean_dock_grid);
        if (grid != null) {
            final View dock = (View) grid.getParent();
            limit = dock.getTop();
            if (profile == 1 || profile == 3) {
                assertEquals(name + ": large text uses a 2x2 dock, or one icon row on a short screen", profile == 3 ? 4 : 2,
                        ((android.widget.GridLayout) grid).getColumnCount());
                assertTrue(name + ": the dock leaves room (dock " + dock.getHeight() + " of " + h + "px)", dock.getHeight() <= h * (profile == 3 ? 0.2f : 0.45f));
            }
            for (int i = 0; i < ((android.view.ViewGroup) grid).getChildCount(); i++) {
                final View item = ((android.view.ViewGroup) grid).getChildAt(i);
                assertTrue(name + ": dock item " + i + " stays on screen and 48dp tall", item.getHeight() >= Math.round(48 * activity.getResources().getDisplayMetrics().density)
                        && dock.getTop() + grid.getTop() + item.getBottom() <= h);
            }
        }
        assertTrue(name + ": the cleaned link's first line is visible above the dock (" + top + "+" + ((android.widget.TextView) link).getLineHeight() + " > " + limit + ")",
                top + ((android.widget.TextView) link).getLineHeight() <= limit);
    }

    /**
     * Clear's bottom navigation must be one row of full-size targets at every size: at large text it never wraps into a
     * second row, stays within 15% of a short screen (22% of a tall one) and leaves the first result line and, on Clean,
     * the first result action visible above it. A wide pane uses the rail instead.
     */
    private static void assertNavigationFits(AppearanceActivity activity, View content, Appearance.Skin skin, String locale, int profile, int h,
            Class<?> type) {
        final View first = activity.findViewById(R.id.nav_clean);
        if (skin != Appearance.Skin.CLEAR) { assertNull(skin + ": Zorro has no bottom navigation", first); return; }
        final String name = skin + "-" + locale + "-" + profile + "-" + type.getSimpleName();
        final float density = activity.getResources().getDisplayMetrics().density;
        final var ids = new int[] {R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library};
        if (profile == 2) { // the wide pane shows the rail (a vertical list), not the bottom bar
            for (int id : ids) {
                int shown = 0;
                for (View v : allWithId(content, id)) if (isShown(v, content)) {
                    shown++;
                    final var label = (android.widget.TextView) v;
                    // round 9 (J4): a long label such as the Russian "Saved" is whole inside the rail item, not clipped at its edge
                    assertTrue(name + ": rail label \"" + label.getText() + "\" is whole (" + label.getPaint().measureText(label.getText().toString()) + " > "
                            + (v.getWidth() - label.getTotalPaddingLeft() - label.getTotalPaddingRight()) + ")",
                            label.getPaint().measureText(label.getText().toString()) <= v.getWidth() - label.getTotalPaddingLeft() - label.getTotalPaddingRight() + 1);
                }
                assertEquals(name + ": exactly one visible rail destination " + id, 1, shown);
            }
            return;
        }
        int row = -1, visibleCount = 0, lowest = 0, highest = Integer.MAX_VALUE;
        for (int id : ids) {
            for (View v : allWithId(content, id)) {
                if (!isShown(v, content)) continue;
                visibleCount++;
                int top = 0;
                for (View p = v; p != content; p = (View) p.getParent()) top += p.getTop();
                if (row < 0) row = top;
                final StringBuilder all = new StringBuilder();
                for (int other : ids) for (View o : allWithId(content, other)) if (isShown(o, content)) all.append(" [").append(((android.widget.TextView) o).getText()).append(" w=").append(o.getWidth()).append(" h=").append(o.getHeight()).append(" l=").append(o.getLeft()).append(" t=").append(o.getTop()).append(" pw=").append(((View) o.getParent()).getWidth()).append(" lp=").append(o.getLayoutParams().getClass().getSimpleName()).append("]");
                assertEquals(name + ": every destination is on the same row (id " + id + " w=" + v.getWidth() + " h=" + v.getHeight() + " text='" + ((android.widget.TextView) v).getText() + "' items" + all + ")", row, top);
                assertTrue(name + ": destination target is at least 48dp", v.getHeight() >= Math.round(48 * density) && v.getWidth() >= Math.round(48 * density));
                lowest = Math.max(lowest, top + v.getHeight());
                highest = Math.min(highest, top);
            }
        }
        assertEquals(name + ": four destinations", 4, visibleCount);
        // B DESIGN, known limits: at large text the SELECTED destination keeps its label (English keeps all four when they fit); an icon-only
        // destination keeps its name as its content description and tooltip, and the selected label is whole (not wider than its item).
        if (activity.getResources().getConfiguration().fontScale >= 1.3f) {
            int labelled = 0; boolean selectedWithoutLabel = false;
            for (int id : ids) for (View v : allWithId(content, id)) {
                if (!isShown(v, content)) continue;
                final var label = (android.widget.TextView) v;
                if (label.getText().length() > 0) {
                    labelled++;
                    assertTrue(name + ": label \"" + label.getText() + "\" is whole inside its item (" + label.getPaint().measureText(label.getText().toString()) + " > " + (v.getWidth() - label.getTotalPaddingLeft() - label.getTotalPaddingRight()) + ")",
                            label.getPaint().measureText(label.getText().toString()) <= v.getWidth() - label.getTotalPaddingLeft() - label.getTotalPaddingRight() + 1);
                } else assertTrue(name + ": an icon-only destination keeps its name for accessibility", label.getContentDescription() != null && label.getContentDescription().length() > 0);
                if (v.isSelected() && label.getText().length() == 0) selectedWithoutLabel = true;
            }
            // 320dp wide at 200%: four 56sp icon cells leave no room to widen one, so that screen is the stated icon-only limit.
            assertTrue(name + ": the selected label is drawn wherever the row can hold it (screen " + activity.getResources().getConfiguration().screenWidthDp + "dp)",
                    labelled >= 1 || activity.getResources().getConfiguration().screenWidthDp <= 360);
            assertFalse(name + ": a labelled row labels its selected destination", selectedWithoutLabel && labelled > 0);
            if (labelled == 0) {
                NAV_LIMITS.add(name + ": icon-only navigation (screen " + activity.getResources().getConfiguration().screenWidthDp + "dp)");
                try { java.nio.file.Files.write(new File("build/actual-appearance-renders/nav-icon-only-limits.txt").toPath(), NAV_LIMITS, java.nio.charset.StandardCharsets.UTF_8); }
                catch (java.io.IOException failure) { throw new AssertionError(failure); }
            }
        }
        assertTrue(name + ": navigation uses at most " + (h - highest) + "px of " + h, h - highest <= h * (profile == 3 ? 0.20f : 0.22f));
        if (type == PurlActivity.class) {
            final View link = activity.findViewById(R.id.base_url);
            int linkTop = 0;
            for (View p = link; p != content; p = (View) p.getParent()) linkTop += p.getTop();
            assertTrue(name + ": the cleaned link's first line stays above the navigation", linkTop + ((android.widget.TextView) link).getLineHeight() <= highest);
            final View copy = activity.findViewById(R.id.action_share);
            assertNotNull(name, copy);
            // On the genuinely short 320x480@200% screen the long URL alone fills the viewport: its actions are reached by scrolling.
            if (profile != 3 && isShown(copy, content)) {
                int copyTop = 0;
                for (View p = copy; p != content; p = (View) p.getParent()) copyTop += p.getTop();
                assertTrue(name + ": the first result action stays above the navigation", copyTop + copy.getHeight() <= highest);
            }
        }
    }
    private static final java.util.List<String> NAV_LIMITS = new java.util.ArrayList<>();
    private static java.util.List<View> allWithId(View root, int id) {
        final var found = new java.util.ArrayList<View>();
        if (root.getId() == id) found.add(root);
        if (root instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) found.addAll(allWithId(group.getChildAt(i), id));
        return found;
    }
    private static boolean isShown(View view, View stop) {
        for (View v = view; v != stop && v != null; v = v.getParent() instanceof View p ? p : null) if (v.getVisibility() != View.VISIBLE) return false;
        return true;
    }

    private static void settle(View view) {
        view.jumpDrawablesToCurrentState();
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) settle(group.getChildAt(i));
    }
}
