package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.card.MaterialCardView;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/**
 * Cycle-2 Settings review findings, asserted on the REAL {@link SettingsActivity} (production onCreate, layouts and callbacks).
 * Deliberately limited to ids and strings that existed in the cycle-1 sources too, so the very same class can be run against those
 * frozen sources to show each finding failing before the fix. Host nodes are framework AccessibilityNodeInfo built by the real
 * views and delegates; they do not prove TalkBack speech.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class SettingsReviewRegressionHostTest {
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private Application application;

    @Before public void setup() {
        application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults()));
    }

    private interface Check { void run(String name, SettingsActivity screen, Appearance.Skin skin) throws Exception; }

    /** Every locale in both skins (light) at the given width/height/fontScale, on a freshly created production Activity. */
    private void each(int wDp, int hDp, float font, Check check) throws Exception {
        for (String locale : LOCALES) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w" + wDp + "dp-h" + hDp + "dp-" + (wDp > hDp ? "land" : "port") + "-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(font);
            for (var skin : Appearance.Skin.values()) {
                final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                final var controller = Robolectric.buildActivity(SettingsActivity.class, new Intent(application, SettingsActivity.class)).setup();
                try {
                    final var screen = controller.get();
                    layOut(screen, wDp, hDp);
                    check.run(skin + "/" + locale + "/" + wDp + "x" + hDp, screen, skin);
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }

    private static void layOut(SettingsActivity screen, int wDp, int hDp) {
        final float density = screen.getResources().getDisplayMetrics().density;
        final int w = Math.round(wDp * density), h = Math.round(hDp * density);
        final View root = ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(40000, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, 40000);
    }
    private static void collect(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
    }
    private static List<View> all(SettingsActivity screen) { final List<View> out = new ArrayList<>(); collect(screen.findViewById(android.R.id.content), out); return out; }
    private static boolean shown(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null;
    }
    private static Rect inWindow(View view) {
        final int[] at = new int[2]; view.getLocationInWindow(at);
        return new Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
    }
    private static String visibleText(View view) {
        final StringBuilder text = new StringBuilder();
        for (View v : subtree(view)) if (v instanceof TextView t && shown(t) && t.getText().length() > 0) text.append(t.getText()).append(' ');
        return text.toString().trim();
    }
    private static List<View> subtree(View view) { final List<View> out = new ArrayList<>(); collect(view, out); return out; }

    // ---- B1: the Appearance card names its skins consistently ------------------------------------------------------------------

    @Test public void skinSubheadingIsDistinctAndHelpNamesTheRealButtonLabels() throws Exception {
        each(411, 891, 1, (name, screen, skin) -> {
            final String heading = screen.getString(R.string.appearance_title), design = screen.getString(R.string.appearance_skin_title);
            assertNotEquals(name + ": the skin subheading must not repeat the section heading", heading, design);
            final String clear = ((TextView) screen.findViewById(R.id.skin_clear)).getText().toString();
            final String zorro = ((TextView) screen.findViewById(R.id.skin_zorro)).getText().toString();
            TextView help = null;
            for (View v : all(screen)) if (v instanceof TextView t && !(v instanceof android.widget.Button) && shown(t) && t.getText().toString().contains(clear) && t.getText().length() > clear.length() + 10) help = t;
            assertNotNull(name + ": a help sentence naming the skins is shown", help);
            assertTrue(name + ": the help text contains the actual Clear button label '" + clear + "': " + help.getText(), help.getText().toString().contains(clear));
            assertTrue(name + ": the help text contains the actual Zorro button label '" + zorro + "': " + help.getText(), help.getText().toString().contains(zorro));
            int shownHeadings = 0, shownDesign = 0;
            for (View v : all(screen)) if (v instanceof TextView t && shown(t)) {
                if (t.getText().toString().equals(heading)) shownHeadings++;
                if (t.getText().toString().equals(design)) shownDesign++;
            }
            assertEquals(name + ": exactly one section heading '" + heading + "'", 1, shownHeadings);
            assertEquals(name + ": exactly one skin subheading '" + design + "'", 1, shownDesign);
        });
    }

    // ---- B2: language rows are truthful radio choices --------------------------------------------------------------------------

    @Test public void languageRowsAreRadioChoicesWithTruthfulCheckedStateAndNoNavigationWording() throws Exception {
        final String[] codes = {"en", "cs", "es", "ru"}; final int[] ids = {R.id.english, R.id.czech, R.id.spanish, R.id.russian};
        each(411, 891, 1, (name, screen, skin) -> {
            final String current = SharedPreferencesUtils.getAppLanguage(application);
            final String destination = screen.getString(R.string.appearance_destination);
            int checked = 0;
            for (int i = 0; i < ids.length; i++) {
                final View row = screen.findViewById(ids[i]);
                final AccessibilityNodeInfo node = row.createAccessibilityNodeInfo();
                assertEquals(name + " " + codes[i] + ": role", android.widget.RadioButton.class.getName(), node.getClassName().toString());
                assertTrue(name + " " + codes[i] + ": checkable", node.isCheckable());
                assertEquals(name + " " + codes[i] + ": checked mirrors the saved language", codes[i].equals(current), node.isChecked());
                if (node.isChecked()) checked++;
                final CharSequence state = node.getStateDescription();
                assertTrue(name + " " + codes[i] + ": a language is never announced as a navigation destination (" + state + ")", state == null || !state.toString().equals(destination));
                assertTrue(name + " " + codes[i] + ": a row is named by its drawn label (" + node.getContentDescription() + " / " + visibleText(row) + ")", visibleText(row).length() > 0
                        && (node.getContentDescription() == null || visibleText(row).equals(node.getContentDescription().toString())));
                // The drawn radio inside the row is not a second accessibility node.
                for (View inner : subtree(row)) if (inner instanceof android.widget.RadioButton) assertEquals(name, View.IMPORTANT_FOR_ACCESSIBILITY_NO, inner.getImportantForAccessibility());
            }
            assertEquals(name + ": exactly one language is checked", 1, checked);
        });
    }

    @Test public void choosingEachLanguageSavesItAndRestartsOnceInBothSkins() throws Exception {
        final String[] codes = {"cs", "es", "ru", "en"}; final int[] ids = {R.id.czech, R.id.spanish, R.id.russian, R.id.english};
        for (var skin : Appearance.Skin.values()) for (String locale : LOCALES) for (int i = 0; i < ids.length; i++) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w411dp-h891dp-port-notnight-xhdpi");
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT)));
            final var controller = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                final var screen = controller.get();
                final View row = screen.findViewById(ids[i]);
                assertTrue(row.isClickable());
                row.performClick();
                assertEquals(skin + "/" + locale, codes[i], SharedPreferencesUtils.getAppLanguage(application));
                final Intent restart = Shadows.shadowOf(screen).getNextStartedActivity();
                assertEquals(SettingsActivity.class.getName(), restart.getComponent().getClassName());
                assertTrue(restart.getBooleanExtra("reloadLocale", false));
                assertTrue(screen.isFinishing());
                assertNull(Shadows.shadowOf(screen).getNextStartedActivity());
                assertTrue(row.createAccessibilityNodeInfo().isChecked());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ---- label in name ---------------------------------------------------------------------------------------------------------

    @Test public void everyModeAndSkinButtonNameContainsItsVisibleLabel() throws Exception {
        each(411, 891, 1, (name, screen, skin) -> {
            for (int id : new int[]{R.id.skin_clear, R.id.skin_zorro, R.id.mode_system, R.id.mode_light, R.id.mode_dark}) {
                final TextView button = screen.findViewById(id);
                final String visible = button.getText().toString();
                final CharSequence accessible = button.getContentDescription();
                assertNotNull(name + " #" + visible + ": has an accessible name", accessible);
                assertTrue(name + ": accessible name '" + accessible + "' contains the visible label '" + visible + "'", accessible.toString().contains(visible));
            }
        });
    }

    // ---- Details controls (Clear only) -----------------------------------------------------------------------------------------

    @Test public void detailsControlsNameTheirSettingExposeStateAndSurviveRecreation() throws Exception {
        for (String locale : LOCALES) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w411dp-h891dp-port-notnight-xhdpi");
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.CLEAR).mode(Appearance.Mode.LIGHT)));
            // disclosure (the text block), full wording, visible label, setting title
            final int[][] rows = {{R.id.tor_switch_text, R.id.tor_switch_full, R.id.tor_switch_more, R.string.settings_tor_title}, {R.id.js_switch_text, R.id.js_switch_full, R.id.js_switch_more, R.string.enable_javascript},
                    {R.id.safe_browsing_switch_text, R.id.safe_browsing_switch_full, R.id.safe_browsing_switch_more, R.string.safe_browsing}};
            final var controller = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                final var screen = controller.get();
                final String names = locale;
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (int[] row : rows) {
                    final View block = screen.findViewById(row[0]);
                    final TextView label = screen.findViewById(row[2]);
                    final String title = screen.getString(row[3]);
                    // The control's name is its own visible content: the setting title, the text shown and the visible Details label.
                    final String name = visibleText(block);
                    assertTrue(names + ": name keeps the visible label '" + label.getText() + "' in '" + name + "'", name.contains(label.getText().toString()));
                    assertTrue(names + ": name says which setting it opens: " + name, name.contains(title));
                    assertTrue(names + ": the three Details names differ", seen.add(name));
                    assertTrue(names + ": it is a keyboard-focusable, clickable control", block.isClickable() && block.isFocusable());
                    assertEquals(names + ": exposed as a button", android.widget.Button.class.getName(), block.createAccessibilityNodeInfo().getClassName().toString());
                    final CharSequence collapsed = block.createAccessibilityNodeInfo().getStateDescription();
                    assertNotNull(names + ": collapsed state is exposed", collapsed);
                    block.performClick();
                    final CharSequence expanded = block.createAccessibilityNodeInfo().getStateDescription();
                    assertNotNull(names + ": expanded state is exposed", expanded);
                    assertNotEquals(names + ": expanded differs from collapsed", collapsed.toString(), expanded.toString());
                    assertTrue(names, shown(screen.findViewById(row[1])));
                    assertTrue(names + ": the visible label changed with the state and still is in the name", visibleText(block).contains(label.getText().toString()));
                }
                // Normal recreation / rotation restores exactly what was open; nothing was written to preferences.
                final Bundle saved = new Bundle(); controller.saveInstanceState(saved);
                final var again = Robolectric.buildActivity(SettingsActivity.class).setup(saved);
                try {
                    for (int[] row : rows) assertTrue(names + ": expansion restored", shown(again.get().findViewById(row[1])));
                } finally { again.pause().stop().destroy(); }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ---- Geometry findings (Clear) ---------------------------------------------------------------------------------------------

    @Test public void clearDividersReachTheCardEdgeAsInTheOriginal() throws Exception {
        each(411, 891, 1, (name, screen, skin) -> {
            if (skin != Appearance.Skin.CLEAR) return;
            int checked = 0;
            final float density = screen.getResources().getDisplayMetrics().density;
            for (View v : all(screen)) {
                if (v.getClass() != View.class || !shown(v) || Math.abs(v.getHeight() - Math.round(density)) > 1 || !(v.getParent() instanceof ViewGroup)) continue;
                View up = (View) v.getParent(); while (up != null && !(up instanceof MaterialCardView)) up = up.getParent() instanceof View p ? p : null;
                if (up == null) continue;
                final Rect line = inWindow(v), card = inWindow(up);
                if (line.left - card.left < 56 * density) continue; // only the indented row dividers (the original's 72dp dividers)
                final int stroke = Math.round(((MaterialCardView) up).getStrokeWidth());
                assertTrue(name + ": divider " + line + " reaches the card's inner edge " + card + " (stroke " + stroke + ")", Math.abs((card.right - stroke) - line.right) <= 2);
                checked++;
            }
            assertTrue(name + ": the privacy and help cards have row dividers (" + checked + ")", checked == 6);
        });
    }

    @Test public void wideSectionHeadingsShareOneBaseline() throws Exception {
        each(900, 600, 1, (name, screen, skin) -> {
            TextView left = null, right = null;
            for (View v : all(screen)) if (v instanceof TextView t && shown(t)) {
                if (t.getText().toString().equals(screen.getString(R.string.settings_privacy_network))) left = t;
                if (t.getText().toString().equals(screen.getString(R.string.appearance_title))) right = t;
            }
            assertNotNull(name, left); assertNotNull(name, right);
            assertEquals(name + ": the two column headings align", inWindow(left).top, inWindow(right).top, 1);
        });
    }

    @Test public void zorroHasOnlyTheOriginalsDividers() throws Exception {
        each(411, 891, 1, (name, screen, skin) -> {
            if (skin != Appearance.Skin.ZORRO) return;
            final View sharing = screen.findViewById(R.id.sharing_servers_open), names = screen.findViewById(R.id.i2p_names_open);
            final ViewGroup list = (ViewGroup) sharing.getParent();
            assertEquals(name + ": no rule between Sharing and Names (as in the original)", list.indexOfChild(sharing) + 1, list.indexOfChild(names));
            // The Privacy panel title is followed directly by the first setting group, with no rule under the title.
            final ViewGroup panel = (ViewGroup) list.getChildAt(0).getParent();
            assertTrue(name, panel.getChildAt(0) instanceof TextView);
            assertFalse(name + ": no rule under the section title", panel.getChildAt(1).getClass() == View.class);
            // Exit is not preceded by a rule (the original has no Exit).
            final View exit = screen.findViewById(R.id.exit); final ViewGroup help = (ViewGroup) exit.getParent();
            assertFalse(name + ": no rule before Exit", help.getChildAt(help.indexOfChild(exit) - 1).getClass() == View.class);
        });
    }
}
