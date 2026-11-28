package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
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
                            if (type == PurlActivity.class) assertCleaningResult(activity, skin, locale, profile);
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
                            if (type == PurlActivity.class) assertDestinationsStaySelectedOnScroll(activity, content, skin, locale, profile);
                            captures++;
                        } finally { controller.pause().stop().destroy(); }
                    }
                }
            }
        }
        assertEquals(336, captures);
    }
    private static void assertCleaningResult(AppearanceActivity activity, Appearance.Skin skin, String locale, int profile) {
        final String cell = skin + "-" + locale + "-" + profile;
        final boolean zorro = skin == Appearance.Skin.ZORRO;
        final TextView output = activity.findViewById(R.id.base_url);
        final View label = activity.findViewById(R.id.cleaning_output_label);
        assertNotNull(cell, output);
        assertNotNull(cell, label);
        assertEquals(cell, output.getId(), label.getLabelFor());
        assertEquals(cell, "https://www.novinky.cz/clanek/domaci-xyz-40412345?page=2", output.getText().toString());

        final ScrollView resultPane = enclosingScrollView(output);
        assertNotNull(cell, resultPane);
        final ViewGroup actions = activity.findViewById(zorro ? R.id.clean_dock_grid : R.id.cleaning_primary_actions_flow);
        assertNotNull(cell, actions);
        if (zorro) {
            assertSame(cell, activity.findViewById(R.id.clean_dock), actions.getParent());
            assertNull(cell, enclosingScrollView(actions));
        } else {
            assertSame(cell, resultPane, enclosingScrollView(actions));
        }
        final int[] orderedIds = zorro ? new int[]{R.id.action_copy, R.id.action_share, R.id.action_save}
                : new int[]{R.id.action_share, R.id.action_copy, R.id.action_save};
        assertEquals(cell, orderedIds.length, actions.getChildCount());
        final int minimum = Math.round(48 * activity.getResources().getDisplayMetrics().density);
        final int initialY = resultPane.getScrollY();
        try {
            assertTrue(cell, output.getLineCount() > 0);
            final int firstLine = output.getExtendedPaddingTop() + output.getLayout().getLineBottom(0);
            assertReachable(cell + " first output line", output, new Rect(0, 0, output.getWidth(), firstLine));
            for (int index = 0; index < orderedIds.length; index++) {
                final View action = actions.getChildAt(index);
                assertEquals(cell, orderedIds[index], action.getId());
                assertTrue(cell + " full action target", action.getWidth() >= minimum && action.getHeight() >= minimum);
                assertTrue(cell + " enabled action", action.isEnabled());
                assertReachable(cell + " " + action.getContentDescription(), action,
                        new Rect(0, 0, action.getWidth(), action.getHeight()));
            }
        } finally {
            resultPane.scrollTo(0, initialY);
        }
        assertEquals(cell + " initial viewport restored before capture", initialY, resultPane.getScrollY());
    }

    private static ScrollView enclosingScrollView(View view) {
        for (ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof ScrollView scroll) return scroll;
        }
        return null;
    }

    private static void assertReachable(String cell, View view, Rect target) {
        assertTrue(cell + " shown", view.isShown());
        final Rect visible = new Rect();
        if (!view.getLocalVisibleRect(visible) || !visible.contains(target)) {
            assertNotNull(cell + " scroll owner", enclosingScrollView(view));
            view.requestRectangleOnScreen(new Rect(target), true);
            assertTrue(cell + " target " + target + " reachable within " + visible,
                    view.getLocalVisibleRect(visible) && visible.contains(target));
        }
    }

    private static void assertDestinationsStaySelectedOnScroll(AppearanceActivity activity, View content,
                                                                 Appearance.Skin skin, String locale, int profile) {
        if (skin != Appearance.Skin.CLEAR || (profile != 1 && profile != 5)) return;
        final String cell = skin + "-" + locale + "-" + profile;
        final RadioButton clean = allWithId(content, R.id.nav_clean).stream().filter(View::isShown)
                .map(RadioButton.class::cast).findFirst().orElseThrow();
        final ScrollView scroll = activity.findViewById(R.id.cleaning_scroll);
        final int distance = Math.round(48 * activity.getResources().getDisplayMetrics().density);
        assertEquals(cell, 0, scroll.getScrollY());
        assertTrue(cell, clean.isChecked());
        try {
            scroll.scrollTo(0, 3 * distance);
            assertTrue(cell + " scrolled to the parameters", scroll.getScrollY() >= distance);
            assertTrue(cell + " Clean stays visible and selected", clean.isShown() && clean.isChecked());
        } finally {
            scroll.scrollTo(0, 0);
        }
        assertEquals(cell, 0, scroll.getScrollY());
        assertTrue(cell + " Clean stays selected on return", clean.isShown() && clean.isChecked());
    }
    /**
     * Settings keeps every entry, title, short line and switch at every text size. The check follows the approved P-065 composition
     * (focused pages and section widgets; Clear's decorative setting tiles and inline Details labels are retired) and lives in the
     * Settings host source group, which this opt-in includes: {@link SettingsPagesCoverage#assertSettingsRows}.
     */
    private static void assertSettingsRows(AppearanceActivity activity, View content, Appearance.Skin skin, String locale, int profile) throws Exception {
        SettingsPagesCoverage.assertSettingsRows(activity, content, skin, locale, profile);
    }
    /**
     * Clear's bottom navigation must be one row of full-size targets at every size: at large text it never wraps into a
     * second row and stays within 20% of a short screen (22% of a tall one). A wide pane uses the rail.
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
