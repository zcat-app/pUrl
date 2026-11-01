package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.VectorDrawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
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
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

/**
 * Cycle-3 Settings review findings (N1 complete expanded caveats, N2 selected Clear segments, N3 refused appearance save), asserted
 * on the REAL {@link SettingsActivity}. These tests only use ids and strings that already existed in the cycle-2 sources (the
 * Details control is found through whichever id the build has), so the very same class can be run against the frozen cycle-2 sources
 * to show each finding failing before the fix. Host nodes and drawables are the real framework objects; they do not prove TalkBack
 * speech or device pixels.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class SettingsCycle3HostTest {
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private Application application;

    @Before public void setup() {
        application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults()));
    }

    private interface Check { void run(String name, SettingsActivity screen, Appearance.Skin skin, Appearance.Mode mode) throws Exception; }

    /** Every locale x skin x mode at the given size/font, on a freshly created production Activity. */
    private void each(int wDp, int hDp, float font, String[] locales, Check check) throws Exception {
        for (String locale : locales) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w" + wDp + "dp-h" + hDp + "dp-" + (wDp > hDp ? "land" : "port") + "-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(font);
            for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                final var selected = Appearance.defaults().select(skin).mode(mode);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                final var controller = Robolectric.buildActivity(SettingsActivity.class, new Intent(application, SettingsActivity.class)).setup();
                try {
                    final var screen = controller.get();
                    layOut(screen, wDp, hDp);
                    check.run(skin + "/" + mode + "/" + locale + "/" + wDp + "x" + hDp + "@" + font, screen, skin, mode);
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }

    private static void layOut(SettingsActivity screen, int wDp, int hDp) {
        final float density = screen.getResources().getDisplayMetrics().density;
        final int w = Math.round(wDp * density);
        final View root = ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(40000, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, 40000);
    }
    private static void collect(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
    }
    private static boolean shown(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null;
    }
    private static String visibleText(View view) {
        final List<View> subtree = new ArrayList<>(); collect(view, subtree);
        final StringBuilder text = new StringBuilder();
        for (View v : subtree) if (v instanceof TextView t && shown(t) && t.getText().length() > 0) text.append(t.getText()).append(' ');
        return text.toString().trim();
    }
    private static int idNamed(SettingsActivity screen, String name) { return screen.getResources().getIdentifier(name, "id", screen.getPackageName()); }

    // ---- N1: expanded Clear Details keeps every caveat; Zorro draws the same complete wording -----------------------------------

    /** Clear's control that opens a row (the cycle-2 Details button or the cycle-3 text block); Zorro has none. */
    private static View opener(SettingsActivity screen, String row) {
        final int text = idNamed(screen, row + "_switch_text");
        return screen.findViewById(text != 0 ? text : idNamed(screen, row + "_switch_more"));
    }
    private static String secondSentence(String value) { return value.substring(value.indexOf(". ") + 2); }

    @Test public void expandedDetailsKeepTheCompleteFullWordingAndEveryShortCaveatInEveryLocaleAndSkin() throws Exception {
        each(411, 891, 1, LOCALES, (name, screen, skin, mode) -> {
            // The legacy wording plus the short lines' unique statements (read from the strings, not assumed to be contained).
            final String[][] rows = {
                    {"tor_switch", screen.getString(R.string.enable_tor_description), null},
                    {"js_switch", screen.getString(R.string.enable_javascript_description), screen.getString(R.string.settings_js_ask_first)},
                    {"safe_browsing_switch", screen.getString(R.string.safe_browsing_description), secondSentence(screen.getString(R.string.settings_sb_short))}};
            for (String[] row : rows) {
                final View full = screen.findViewById(idNamed(screen, row[0] + "_full"));
                if (skin == Appearance.Skin.CLEAR) {
                    final View toggle = opener(screen, row[0].replace("_switch", ""));
                    assertNotNull(name + ": Clear has the Details control for " + row[0], toggle);
                    assertFalse(name + ": collapsed", shown(full));
                    toggle.performClick();
                }
                assertTrue(name + ": " + row[0] + " full wording shown", shown(full));
                final String shownText = visibleText(screen.findViewById(idNamed(screen, row[0] + "_full")));
                assertTrue(name + ": the unchanged legacy wording is present for " + row[0], shownText.contains(row[1]));
                if (row[2] != null) assertTrue(name + ": the short line's unique caveat survives in " + row[0] + ": '" + row[2] + "' in '" + shownText + "'", shownText.contains(row[2]));
            }
        });
    }

    // ---- N2: the selected Clear segment is shown by glyph, weight, stroke and container, not by colour alone ---------------------

    private static void assertSelectedTreatment(String where, MaterialButton button, boolean selected) {
        final int primary = ContextCompat.getColor(button.getContext(), R.color.b_primary), outline = ContextCompat.getColor(button.getContext(), R.color.b_outline);
        final var state = button.getDrawableState();
        assertEquals(where + ": checked state", selected, button.isChecked());
        final Drawable icon = button.getIcon();
        if (selected) {
            assertNotNull(where + ": selected segment has the check icon", icon);
            icon.setState(state);
            assertTrue(where + ": the drawn glyph is the real check vector (" + icon.getCurrent().getClass().getSimpleName() + ")", icon.getCurrent() instanceof VectorDrawable);
            assertEquals(where + ": primary stroke", primary, button.getStrokeColor().getColorForState(state, 0));
            assertTrue(where + ": medium weight (" + button.getTypeface() + ")", button.getTypeface() != null && button.getTypeface().getWeight() >= 500);
            assertEquals(where + ": container tint", ContextCompat.getColor(button.getContext(), R.color.b_primary_container), button.getBackgroundTintList().getColorForState(state, 0));
            assertEquals(where + ": on-container text", ContextCompat.getColor(button.getContext(), R.color.b_on_primary_container), button.getTextColors().getColorForState(state, 0));
        } else {
            if (icon != null) { icon.setState(state); assertFalse(where + ": unselected segment draws no glyph", icon.getCurrent() instanceof VectorDrawable); }
            assertEquals(where + ": outline stroke", outline, button.getStrokeColor().getColorForState(state, 0));
        }
        final AccessibilityNodeInfo node = button.createAccessibilityNodeInfo();
        assertEquals(where + ": accessibility checkable", true, node.isCheckable());
        assertEquals(where + ": accessibility checked", selected, node.isChecked());
        assertNotNull(where + ": accessible name", node.getContentDescription() != null ? node.getContentDescription() : node.getText());
    }

    private static void assertGroupTreatment(String where, SettingsActivity screen, int groupId, int checkedId, int[] ids) {
        final MaterialButtonToggleGroup group = screen.findViewById(groupId);
        assertEquals(where + ": group checked id", checkedId, group.getCheckedButtonId());
        assertEquals(where + ": exactly one checked id", java.util.List.of(checkedId), group.getCheckedButtonIds());
        for (int id : ids) assertSelectedTreatment(where + "/" + screen.getResources().getResourceEntryName(id), screen.findViewById(id), id == checkedId);
    }
    private static final int[] SKINS = {R.id.skin_clear, R.id.skin_zorro};
    private static final int[] MODES = {R.id.mode_system, R.id.mode_light, R.id.mode_dark};

    @Test public void selectedClearSegmentsCarryGlyphWeightStrokeAndContainerAndFollowCheckChanges() throws Exception {
        each(411, 891, 1, LOCALES, (name, screen, skin, mode) -> {
            if (skin != Appearance.Skin.CLEAR) return; // Zorro already draws its own check/fill/outline (unchanged)
            assertGroupTreatment(name, screen, R.id.appearance_skin, R.id.skin_clear, SKINS);
            assertGroupTreatment(name, screen, R.id.appearance_mode, mode == Appearance.Mode.DARK ? R.id.mode_dark : R.id.mode_light, MODES);
        });
    }

    // ---- N3: a refused appearance save leaves exactly the previous choice checked ----------------------------------------------

    private static void settle(SettingsActivity screen) throws Exception {
        Shadows.shadowOf(Looper.getMainLooper()).idle(); // runs the queued save request, which disables the controls while it is pending
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // The writer is a real thread: wait for the production re-render (switches enabled again), then drain the main looper.
        while (System.nanoTime() < deadline && !screen.findViewById(R.id.mode_light).isEnabled()) { Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5); }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private void refuse(SettingsActivity screen, String name, int clickId, Appearance before) throws Exception {
        final File pending = new File(application.getFilesDir(), "appearance-v1.pending");
        assertTrue(pending.mkdir()); assertTrue(new File(pending, "blocker").createNewFile());
        final long fileBefore = new File(application.getFilesDir(), "appearance-v1").length();
        try {
            screen.findViewById(clickId).performClick();
            settle(screen);
        } finally { new File(pending, "blocker").delete(); pending.delete(); }
        assertEquals(name, screen.getString(R.string.appearance_failed), ((TextView) screen.findViewById(R.id.appearance_status)).getText().toString());
        // No retry: with the refusal gone and time passing, nothing may write by itself.
        Thread.sleep(50); Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(name + ": the stored choice is unchanged", before, SharedPreferencesUtils.getAppearance(application));
        assertEquals(name + ": no file write", fileBefore, new File(application.getFilesDir(), "appearance-v1").length());
    }

    @Test public void refusedSkinSaveLeavesExactlyThePreviousSkinAndModeChecked() throws Exception {
        each(411, 891, 1, new String[]{"en", "ru"}, (name, screen, skin, mode) -> {
            final var before = SharedPreferencesUtils.getAppearance(application);
            final int previousSkin = skin == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro;
            final int previousMode = mode == Appearance.Mode.DARK ? R.id.mode_dark : R.id.mode_light;
            refuse(screen, name, skin == Appearance.Skin.CLEAR ? R.id.skin_zorro : R.id.skin_clear, before);
            final MaterialButtonToggleGroup skins = screen.findViewById(R.id.appearance_skin);
            assertEquals(name + ": group checked skin", previousSkin, skins.getCheckedButtonId());
            for (int id : SKINS) assertEquals(name + ": only the previous skin button is checked", id == previousSkin, ((MaterialButton) screen.findViewById(id)).isChecked());
            for (int id : SKINS) assertEquals(name + ": accessibility state agrees", id == previousSkin, screen.findViewById(id).createAccessibilityNodeInfo().isChecked());
            final MaterialButtonToggleGroup modes = screen.findViewById(R.id.appearance_mode);
            assertEquals(name + ": group checked mode", previousMode, modes.getCheckedButtonId());
            for (int id : MODES) assertEquals(name + ": only the previous mode button is checked", id == previousMode, ((MaterialButton) screen.findViewById(id)).isChecked());
        });
    }

    @Test public void refusedModeSaveLeavesExactlyThePreviousModeAndSkinChecked() throws Exception {
        each(411, 891, 1, new String[]{"en", "ru"}, (name, screen, skin, mode) -> {
            final var before = SharedPreferencesUtils.getAppearance(application);
            final int previousSkin = skin == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro;
            final int previousMode = mode == Appearance.Mode.DARK ? R.id.mode_dark : R.id.mode_light;
            refuse(screen, name, mode == Appearance.Mode.DARK ? R.id.mode_light : R.id.mode_dark, before);
            final MaterialButtonToggleGroup modes = screen.findViewById(R.id.appearance_mode);
            assertEquals(name + ": group checked mode", previousMode, modes.getCheckedButtonId());
            for (int id : MODES) assertEquals(name + ": only the previous mode button is checked", id == previousMode, ((MaterialButton) screen.findViewById(id)).isChecked());
            for (int id : MODES) assertEquals(name + ": accessibility state agrees", id == previousMode, screen.findViewById(id).createAccessibilityNodeInfo().isChecked());
            final MaterialButtonToggleGroup skins = screen.findViewById(R.id.appearance_skin);
            assertEquals(name + ": group checked skin", previousSkin, skins.getCheckedButtonId());
            for (int id : SKINS) assertEquals(name + ": only the previous skin button is checked", id == previousSkin, ((MaterialButton) screen.findViewById(id)).isChecked());
        });
    }

    @Test public void refusedSavesKeepTheSelectedTreatmentOnExactlyThePreviousClearSegments() throws Exception {
        each(411, 891, 1, new String[]{"en", "ru"}, (name, screen, skin, mode) -> {
            if (skin != Appearance.Skin.CLEAR) return;
            final var before = SharedPreferencesUtils.getAppearance(application);
            final int previousMode = mode == Appearance.Mode.DARK ? R.id.mode_dark : R.id.mode_light;
            refuse(screen, name + " (skin)", R.id.skin_zorro, before);
            assertGroupTreatment(name + " after refused skin", screen, R.id.appearance_skin, R.id.skin_clear, SKINS);
            assertGroupTreatment(name + " after refused skin", screen, R.id.appearance_mode, previousMode, MODES);
            refuse(screen, name + " (mode)", mode == Appearance.Mode.DARK ? R.id.mode_light : R.id.mode_dark, before);
            assertGroupTreatment(name + " after refused mode", screen, R.id.appearance_skin, R.id.skin_clear, SKINS);
            assertGroupTreatment(name + " after refused mode", screen, R.id.appearance_mode, previousMode, MODES);
        });
    }

    // ---- Compact disclosure (Clear): the existing text block is the control; no extra 48dp row per setting ----------------------

    private static android.graphics.Rect inWindow(View view) {
        final int[] at = new int[2]; view.getLocationInWindow(at);
        return new android.graphics.Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
    }
    private static int px(View view, int dp) { return Math.round(dp * view.getResources().getDisplayMetrics().density); }

    private void eachProfile(Check check) throws Exception {
        final int[][] profiles = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}};
        for (int[] p : profiles) each(p[0], p[1], p[2], LOCALES, check);
    }

    @Test public void detailsIsACompactDisclosureInTheTextBlockAndLeavesTheSwitchAlone() throws Exception {
        eachProfile((name, screen, skin, mode) -> {
            if (skin != Appearance.Skin.CLEAR) return;
            for (String row : new String[]{"tor_switch", "js_switch", "safe_browsing_switch"}) {
                final View block = screen.findViewById(idNamed(screen, row + "_text"));
                final TextView label = screen.findViewById(idNamed(screen, row + "_more"));
                final View sw = screen.findViewById(idNamed(screen, row));
                final String where = name + "/" + row;
                assertNotNull(where, block);
                assertSame(where + ": the Details label is inside the text block, not a separate row", block, label.getParent());
                assertFalse(where + ": the label itself is not a second control", label.isClickable() || label.isFocusable());
                assertTrue(where + ": the whole block is the >=48dp target (" + block.getWidth() + "x" + block.getHeight() + ")", block.getWidth() >= px(block, 48) && block.getHeight() >= px(block, 48));
                assertTrue(where + ": the block is a real clickable, focusable control", block.isClickable() && block.isFocusable());
                // The only thing after the row in the card is a hairline divider (or the next row): no 48dp Details row between them.
                final ViewGroup card = (ViewGroup) block.getParent().getParent().getParent();
                final int at = card.indexOfChild((View) block.getParent().getParent());
                if (at + 1 < card.getChildCount()) assertTrue(where + ": next sibling is the divider, " + card.getChildAt(at + 1).getHeight() + "px", card.getChildAt(at + 1).getHeight() <= px(block, 3));
                assertFalse(where + ": the disclosure does not cover the switch", android.graphics.Rect.intersects(inWindow(block), inWindow(sw)));
                assertTrue(where + ": the switch keeps its own action", sw.isClickable() || sw instanceof android.widget.CompoundButton);
                assertTrue(where + ": the label is one text line high, far below a 48dp row (" + label.getHeight() + "px)", label.getHeight() < block.getHeight());
                // The switch still changes its own stored preference and never toggles the disclosure.
                final boolean open = shown(screen.findViewById(idNamed(screen, row + "_full")));
                ((android.widget.CompoundButton) sw).performClick();
                assertEquals(where + ": the switch click leaves the disclosure alone", open, shown(screen.findViewById(idNamed(screen, row + "_full"))));
                block.performClick();
                assertEquals(where + ": the block click toggles only the disclosure", !open, shown(screen.findViewById(idNamed(screen, row + "_full"))));
            }
            // Pressing the block does not change any preference.
            final boolean tor = SharedPreferencesUtils.isAppUseTor(screen);
            screen.findViewById(R.id.tor_switch_text).performClick();
            assertEquals(name, tor, SharedPreferencesUtils.isAppUseTor(screen));
        });
    }

    @Test public void wideSectionCardsStayLevelEvenWhenOneHeadingWraps() throws Exception {
        for (int[] p : new int[][]{{900, 600, 1}, {900, 600, 2}}) each(p[0], p[1], p[2], LOCALES, (name, screen, skin, mode) -> {
            if (skin != Appearance.Skin.CLEAR) return;
            layOut(screen, p[0], p[1]); // the alignment settles on the next layout pass, as on a device
            final View left = screen.findViewById(R.id.section_privacy), right = screen.findViewById(R.id.section_appearance);
            final View leftCard = ((ViewGroup) left.getParent()).getChildAt(((ViewGroup) left.getParent()).indexOfChild(left) + 1);
            final View rightCard = ((ViewGroup) right.getParent()).getChildAt(((ViewGroup) right.getParent()).indexOfChild(right) + 1);
            assertEquals(name + ": heading tops", inWindow(left).top, inWindow(right).top);
            assertEquals(name + ": card tops are level (" + ((TextView) left).getLineCount() + "/" + ((TextView) right).getLineCount() + " heading lines)", inWindow(leftCard).top, inWindow(rightCard).top);
            for (View heading : new View[]{left, right}) assertEquals(name, 0, ((TextView) heading).getLayout().getEllipsisCount(0));
        });
    }

    @Test public void pendingSaveKeepsOnePreviousChoiceCheckedAndTheControlsDisabled() throws Exception {
        final int[] observed = {0};
        each(411, 891, 1, new String[]{"en", "ru"}, (name, screen, skin, mode) -> {
            final int previousSkin = skin == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro;
            screen.findViewById(skin == Appearance.Skin.CLEAR ? R.id.skin_zorro : R.id.skin_clear).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle(); // the queued save request starts: the pending writer has not been drained yet or has just ended
            if (screen.findViewById(R.id.mode_light).isEnabled()) return; // the real writer already finished within this idle; the accepted case is covered elsewhere
            observed[0]++;
            assertEquals(name + ": saving text", screen.getString(R.string.appearance_saving), ((TextView) screen.findViewById(R.id.appearance_status)).getText().toString());
            for (int id : SKINS) assertEquals(name + ": pending shows only the stored skin", id == previousSkin, ((MaterialButton) screen.findViewById(id)).isChecked());
            for (int id : SKINS) assertFalse(name + ": disabled while pending", screen.findViewById(id).isEnabled());
            settle(screen);
        });
        assertTrue("the real pending state was actually observed in at least one of the 8 runs", observed[0] > 0);
    }

    @Test public void anAcceptedSkinAndModeChangeEndsWithExactlyTheNewChoiceChecked() throws Exception {
        each(411, 891, 1, new String[]{"en", "cs"}, (name, screen, skin, mode) -> {
            final int other = skin == Appearance.Skin.CLEAR ? R.id.skin_zorro : R.id.skin_clear;
            screen.findViewById(other).performClick();
            settle(screen);
            assertEquals(name + ": stored skin changed", skin == Appearance.Skin.CLEAR ? Appearance.Skin.ZORRO : Appearance.Skin.CLEAR, SharedPreferencesUtils.getAppearance(application).skin());
            final MaterialButtonToggleGroup skins = screen.findViewById(R.id.appearance_skin);
            assertEquals(name, other, skins.getCheckedButtonId());
            for (int id : SKINS) assertEquals(name, id == other, ((MaterialButton) screen.findViewById(id)).isChecked());
            assertEquals(name, screen.getString(R.string.appearance_deferred), ((TextView) screen.findViewById(R.id.appearance_status)).getText().toString());
        });
    }
}
