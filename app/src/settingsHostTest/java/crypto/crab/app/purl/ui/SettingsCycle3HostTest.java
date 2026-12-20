package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.RadioGroup;
import androidx.test.core.app.ApplicationProvider;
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
import static crypto.crab.app.purl.ui.SettingsSectionsHostTest.*;

/**
 * Settings review findings (N1 complete wording and caveats, N2 selected appearance rows, N3 refused appearance save), asserted
 * on the REAL {@link SettingsActivity}. Only real production objects are used; host nodes do not prove TalkBack speech or
 * device pixels.
 *
 * <p>Adapted to the approved P-065 composition; the second independent review found this class still wired only into the
 * appearance opt-in and never run. Clear's inline Details disclosure, its Material segment buttons and its two-column wide
 * layout are retired. Their checks are mapped to the approved contextual Info, the native radio tables with alternating row
 * colours, and the single readable column. Every wording, selection, refusal and persistence check is kept.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class SettingsCycle3HostTest {
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final int[] SKINS = {R.id.skin_clear, R.id.skin_zorro};
    private static final int[] MODES = {R.id.mode_system, R.id.mode_light, R.id.mode_dark};
    private static final int[] BROWSING = {R.id.tor_switch, R.id.js_switch, R.id.safe_browsing_switch};
    private Application application;

    @Before public void setup() throws Exception {
        SettingsWriterFixture.reset();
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
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(hDp * density), View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, Math.round(hDp * density));
    }
    private static void collect(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
    }
    private static boolean shown(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null;
    }
    private static boolean inside(View child, View ancestor) {
        for (View v = child; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v == ancestor) return true;
        return false;
    }
    private static android.graphics.Rect inWindow(View view) {
        final int[] at = new int[2]; view.getLocationInWindow(at);
        return new android.graphics.Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
    }
    private static int px(View view, int dp) { return Math.round(dp * view.getResources().getDisplayMetrics().density); }
    /** The preference a Browsing switch owns. */
    private static boolean stored(SettingsActivity screen, int switchId) {
        if (switchId == R.id.tor_switch) return SharedPreferencesUtils.isAppUseTor(screen);
        if (switchId == R.id.js_switch) return SharedPreferencesUtils.isAppUseJavascript(screen);
        return SharedPreferencesUtils.isAppUseSafeBrowsing(screen);
    }
    private static int modeRow(Appearance.Mode mode) {
        return switch (mode) { case SYSTEM -> R.id.mode_system; case LIGHT -> R.id.mode_light; case DARK -> R.id.mode_dark; };
    }
    private static String secondSentence(String value) { return value.substring(value.indexOf(". ") + 2); }

    // ---- N1: the complete wording and every caveat stay available, in contextual Info ------------------------------------------------

    @Test public void infoKeepsTheCompleteFullWordingAndEveryShortCaveatInEveryLocaleAndSkin() throws Exception {
        each(411, 891, 1, LOCALES, (name, screen, skin, mode) -> {
            final var presentation = settings(screen);
            presentation.show(SettingsPresentation.Page.BROWSING); layOut(screen, 411, 891);
            // The unchanged legacy wording plus the caveat each former short line carried, in its approved wording. The legacy
            // JavaScript line "Tor and I2P ask before running scripts. Leaving scripts off is safer." became the approved consent
            // and safety sentences (Nym added); both are required. The Safe Browsing caveat is the approved lookup-route sentence,
            // which is the legacy sentence verbatim in every locale (checked below, not assumed).
            final String[][] rows = {
                    {"tor_switch", screen.getString(R.string.enable_tor_description), null, null},
                    {"js_switch", screen.getString(R.string.enable_javascript_description), screen.getString(R.string.settings_section_js_safety), screen.getString(R.string.settings_section_js_consent)},
                    {"safe_browsing_switch", screen.getString(R.string.safe_browsing_description), screen.getString(R.string.settings_sb_route_unverified), null}};
            // The approved Safe Browsing caveat is the legacy sentence verbatim in every shipped locale.
            assertEquals("the approved Safe Browsing caveat is the legacy sentence", secondSentence(screen.getString(R.string.settings_sb_short)), screen.getString(R.string.settings_sb_route_unverified));
            // The presentation tags each Info target with its switch's numeric id.
            for (int index = 0; index < rows.length; index++) {
                final String[] row = rows[index];
                final String setting = screen.getResources().getResourceEntryName(BROWSING[index]);
                final View help = root(screen).findViewWithTag("settings.help." + BROWSING[index]);
                assertNotNull(name + ": contextual Info for " + setting, help);
                assertTrue(name + ": Info is a shown control of its own", help.isShown());
                assertFalse(name + ": the complete wording is not repeated inline for " + setting, visibleText(root(screen)).contains(row[1]));
                help.performClick(); dialogLayout(presentation.ui.dialog);
                final String shownText = text(presentation.ui.dialog.getWindow().getDecorView());
                // Zorro speaks the lead sentence and shows the rest under the heading: every sentence of the wording must be present.
                for (String sentence : row[1].split("(?<=\\.) ")) assertTrue(name + ": the unchanged legacy wording is present for " + setting + ": '" + sentence + "' in '" + shownText + "'", shownText.contains(sentence));
                if (row[2] != null) assertTrue(name + ": the short line's caveat survives in " + setting + ": '" + row[2] + "' in '" + shownText + "'", shownText.contains(row[2]));
                if (row[3] != null) assertTrue(name + ": the approved consent statement is present in " + setting, shownText.contains(row[3]));
                presentation.ui.dismiss(); Shadows.shadowOf(Looper.getMainLooper()).idle();
                assertEquals(name + ": Close returns to Browsing", SettingsPresentation.Page.BROWSING, presentation.page);
            }
        });
    }

    // ---- N2: the selected appearance row is one native checked radio; row colours never identify selection --------------------------

    private static int fill(View row) { return ((android.graphics.drawable.ColorDrawable) row.getBackground()).getColor(); }

    private static void assertGroup(String where, SettingsActivity screen, int groupId, int checkedId, int[] ids) throws Exception {
        final var presentation = settings(screen);
        final RadioGroup group = screen.findViewById(groupId);
        assertEquals(where + ": group checked id", checkedId, group.getCheckedRadioButtonId());
        int checked = 0;
        for (int index = 0; index < ids.length; index++) {
            final var radio = (CompoundButton) screen.findViewById(ids[index]);
            assertEquals(where + ": exactly the checked row is checked", ids[index] == checkedId, radio.isChecked());
            if (ids[index] == checkedId) checked++;
            final var node = radio.createAccessibilityNodeInfo();
            assertEquals(where + ": accessibility checkable", true, node.isCheckable());
            assertEquals(where + ": accessibility checked agrees", ids[index] == checkedId, node.isChecked());
            final String name = node.getContentDescription() == null ? node.getText().toString() : node.getContentDescription().toString();
            assertTrue(where + ": the accessible name contains the visible label", name.contains(radio.getText()));
            // Stripes separate rows; they do not identify selection: the colour follows the row's position only.
            assertEquals(where + ": row colour follows the position", index % 2 == 0 ? presentation.ui.stripe : presentation.ui.panel, fill(radio));
        }
        assertEquals(where + ": exactly one checked row", 1, checked);
    }

    @Test public void appearanceTablesUseOneNativeCheckedRadioAndRowColoursNeverIdentifySelection() throws Exception {
        each(411, 891, 1, LOCALES, (name, screen, skin, mode) -> {
            final var presentation = settings(screen);
            presentation.show(SettingsPresentation.Page.APPEARANCE); layOut(screen, 411, 891);
            final int other = skin == Appearance.Skin.CLEAR ? R.id.skin_zorro : R.id.skin_clear;
            assertGroup(name, screen, R.id.appearance_skin, skin == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro, SKINS);
            assertGroup(name, screen, R.id.appearance_mode, mode == Appearance.Mode.DARK ? R.id.mode_dark : R.id.mode_light, MODES);
            // A real choice moves the one checked row; each style keeps its own mode; the row colours stay where they were.
            final int[] before = {fill(screen.findViewById(R.id.skin_clear)), fill(screen.findViewById(R.id.skin_zorro))};
            screen.findViewById(other).performClick(); settle(screen);
            final var accepted = SharedPreferencesUtils.getAppearance(application);
            assertEquals(name + ": the chosen style is stored", other == R.id.skin_zorro ? Appearance.Skin.ZORRO : Appearance.Skin.CLEAR, accepted.skin());
            assertGroup(name + " after choosing " + other, screen, R.id.appearance_skin, other, SKINS);
            assertGroup(name + " after choosing " + other, screen, R.id.appearance_mode, modeRow(accepted.mode()), MODES);
            final int[] after = {fill(screen.findViewById(R.id.skin_clear)), fill(screen.findViewById(R.id.skin_zorro))};
            assertArrayEquals(name + ": row colours did not move with the selection", before, after);
        });
    }

    // ---- N3: a refused appearance save leaves exactly the previous choice checked ---------------------------------------------------

    private static void settle(SettingsActivity screen) throws Exception {
        Shadows.shadowOf(Looper.getMainLooper()).idle(); // runs the queued save request, which disables the controls while it is pending
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // The writer is a real thread: wait for the production re-render (controls enabled again), then drain the main looper.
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
        assertEquals(name, screen.getString(R.string.appearance_failed), ((android.widget.TextView) screen.findViewById(R.id.appearance_status)).getText().toString());
        // No retry: with the refusal gone and time passing, nothing may write by itself.
        Thread.sleep(50); Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(name + ": the stored choice is unchanged", before, SharedPreferencesUtils.getAppearance(application));
        assertEquals(name + ": no file write", fileBefore, new File(application.getFilesDir(), "appearance-v1").length());
    }

    @Test public void refusedSkinSaveLeavesExactlyThePreviousSkinAndModeChecked() throws Exception {
        each(411, 891, 1, new String[]{"en", "ru"}, (name, screen, skin, mode) -> {
            settings(screen).show(SettingsPresentation.Page.APPEARANCE);
            final var before = SharedPreferencesUtils.getAppearance(application);
            final int previousSkin = skin == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro;
            final int previousMode = mode == Appearance.Mode.DARK ? R.id.mode_dark : R.id.mode_light;
            refuse(screen, name, skin == Appearance.Skin.CLEAR ? R.id.skin_zorro : R.id.skin_clear, before);
            for (int id : SKINS) assertEquals(name + ": only the previous skin row is checked", id == previousSkin, ((CompoundButton) screen.findViewById(id)).isChecked());
            for (int id : SKINS) assertEquals(name + ": accessibility state agrees", id == previousSkin, screen.findViewById(id).createAccessibilityNodeInfo().isChecked());
            for (int id : MODES) assertEquals(name + ": only the previous mode row is checked", id == previousMode, ((CompoundButton) screen.findViewById(id)).isChecked());
        });
    }

    @Test public void refusedModeSaveLeavesExactlyThePreviousModeAndSkinChecked() throws Exception {
        each(411, 891, 1, new String[]{"en", "ru"}, (name, screen, skin, mode) -> {
            settings(screen).show(SettingsPresentation.Page.APPEARANCE);
            final var before = SharedPreferencesUtils.getAppearance(application);
            final int previousSkin = skin == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro;
            final int previousMode = mode == Appearance.Mode.DARK ? R.id.mode_dark : R.id.mode_light;
            refuse(screen, name, mode == Appearance.Mode.DARK ? R.id.mode_light : R.id.mode_dark, before);
            for (int id : MODES) assertEquals(name + ": only the previous mode row is checked", id == previousMode, ((CompoundButton) screen.findViewById(id)).isChecked());
            for (int id : MODES) assertEquals(name + ": accessibility state agrees", id == previousMode, screen.findViewById(id).createAccessibilityNodeInfo().isChecked());
            for (int id : SKINS) assertEquals(name + ": only the previous skin row is checked", id == previousSkin, ((CompoundButton) screen.findViewById(id)).isChecked());
        });
    }

    @Test public void refusedSavesKeepExactlyOneCheckedRadioAndTheRowColoursInEachTable() throws Exception {
        each(411, 891, 1, new String[]{"en", "ru"}, (name, screen, skin, mode) -> {
            final var presentation = settings(screen);
            presentation.show(SettingsPresentation.Page.APPEARANCE); layOut(screen, 411, 891);
            final var before = SharedPreferencesUtils.getAppearance(application);
            final int previousSkin = skin == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro;
            final int previousMode = mode == Appearance.Mode.DARK ? R.id.mode_dark : R.id.mode_light;
            refuse(screen, name + " (skin)", skin == Appearance.Skin.CLEAR ? R.id.skin_zorro : R.id.skin_clear, before);
            assertGroup(name + " after refused skin", screen, R.id.appearance_skin, previousSkin, SKINS);
            assertGroup(name + " after refused skin", screen, R.id.appearance_mode, previousMode, MODES);
            refuse(screen, name + " (mode)", mode == Appearance.Mode.DARK ? R.id.mode_light : R.id.mode_dark, before);
            assertGroup(name + " after refused mode", screen, R.id.appearance_skin, previousSkin, SKINS);
            assertGroup(name + " after refused mode", screen, R.id.appearance_mode, previousMode, MODES);
        });
    }

    // ---- Info is a separate target from the switch; neither acts for the other ------------------------------------------------------

    @Test public void infoIsASeparateTargetFromTheSwitchAndNeitherActsForTheOther() throws Exception {
        final int[][] profiles = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}};
        for (int[] p : profiles) each(p[0], p[1], p[2], LOCALES, (name, screen, skin, mode) -> {
            final var presentation = settings(screen);
            presentation.show(SettingsPresentation.Page.BROWSING); layOut(screen, p[0], p[1]);
            for (int index = 0; index < BROWSING.length; index++) {
                final String row = screen.getResources().getResourceEntryName(BROWSING[index]);
                final View help = root(screen).findViewWithTag("settings.help." + BROWSING[index]);
                final var sw = (CompoundButton) screen.findViewById(BROWSING[index]);
                final String where = name + "/" + row;
                assertNotNull(where, help);
                assertTrue(where + ": Info is shown", help.isShown());
                assertTrue(where + ": Info is its own >=48dp target (" + help.getWidth() + "x" + help.getHeight() + ")", help.getWidth() >= px(help, 48) - 1 && help.getHeight() >= px(help, 48) - 1);
                assertTrue(where + ": the switch is its own >=48dp target (" + sw.getWidth() + "x" + sw.getHeight() + ")", sw.getWidth() >= px(sw, 48) - 1 && sw.getHeight() >= px(sw, 48) - 1);
                assertFalse(where + ": Info does not cover the switch", android.graphics.Rect.intersects(inWindow(help), inWindow(sw)));
                assertFalse(where + ": neither holds the other", inside(help, sw) || inside(sw, help));
                assertTrue(where + ": the switch is a real toggle", sw.isClickable());
                // The switch changes its own stored preference, twice over, and never opens Info.
                final boolean before = stored(screen, BROWSING[index]);
                sw.performClick(); SettingsWriterFixture.settle();
                assertEquals(where + ": the switch click changes its own stored preference", !before, stored(screen, BROWSING[index]));
                assertNull(where + ": the switch click opens no Info", presentation.ui.dialog);
                sw.performClick(); SettingsWriterFixture.settle();
                assertEquals(where + ": the switch restores its stored preference", before, stored(screen, BROWSING[index]));
                // Info opens its own dialog and changes no preference.
                final boolean tor = SharedPreferencesUtils.isAppUseTor(screen), js = SharedPreferencesUtils.isAppUseJavascript(screen), safe = SharedPreferencesUtils.isAppUseSafeBrowsing(screen);
                help.performClick(); assertNotNull(where + ": Info opens", presentation.ui.dialog);
                assertEquals(where + ": Info changes no preference", tor, SharedPreferencesUtils.isAppUseTor(screen));
                assertEquals(js, SharedPreferencesUtils.isAppUseJavascript(screen)); assertEquals(safe, SharedPreferencesUtils.isAppUseSafeBrowsing(screen));
                presentation.ui.dismiss(); Shadows.shadowOf(Looper.getMainLooper()).idle();
                assertNull(presentation.ui.dialog);
            }
        });
    }

    // ---- The approved landing is one readable column at wide widths; its headings are whole -------------------------------------------

    @Test public void wideLandingStacksItsSectionsInOneColumnWithWholeHeadings() throws Exception {
        for (int[] p : new int[][]{{900, 600, 1}, {900, 600, 2}}) each(p[0], p[1], p[2], LOCALES, (name, screen, skin, mode) -> {
            layOut(screen, p[0], p[1]); // the alignment settles on the next layout pass, as on a device
            final List<View> headings = new ArrayList<>();
            for (View view : views(root(screen))) if ("settings.group.heading".equals(view.getTag()) && shown(view)) headings.add(view);
            SettingsFidelityHostTest.assertLandingOrder(screen);
            assertEquals(name + ": three landing sections", 3, headings.size());
            final int[] first = new int[2], position = new int[2];
            headings.get(0).getLocationInWindow(first);
            int previous = first[1] - 1;
            for (View heading : headings) {
                heading.getLocationInWindow(position);
                assertEquals(name + ": the sections share one column", first[0], position[0]);
                assertTrue(name + ": each section follows the previous one", position[1] > previous);
                previous = position[1];
                final var layout = ((android.widget.TextView) heading).getLayout();
                for (int line = 0; line < layout.getLineCount(); line++) assertEquals(name + ": a heading is not cut", 0, layout.getEllipsisCount(line));
                assertTrue(name + ": the heading is inside the readable column", heading.getWidth() <= settings(screen).ui.dp(720));
            }
        });
    }

    // ---- A pending or accepted appearance save leaves exactly one checked row --------------------------------------------------------

    @Test public void pendingSaveKeepsOnePreviousChoiceCheckedAndTheControlsDisabled() throws Exception {
        final int[] observed = {0};
        each(411, 891, 1, new String[]{"en", "ru"}, (name, screen, skin, mode) -> {
            final int previousSkin = skin == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro;
            screen.findViewById(skin == Appearance.Skin.CLEAR ? R.id.skin_zorro : R.id.skin_clear).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle(); // the queued save request starts: the pending writer has not been drained yet or has just ended
            if (screen.findViewById(R.id.mode_light).isEnabled()) return; // the real writer already finished within this idle; the accepted case is covered elsewhere
            observed[0]++;
            assertEquals(name + ": saving text", screen.getString(R.string.appearance_saving), ((android.widget.TextView) screen.findViewById(R.id.appearance_status)).getText().toString());
            for (int id : SKINS) assertEquals(name + ": pending shows only the stored skin", id == previousSkin, ((CompoundButton) screen.findViewById(id)).isChecked());
            for (int id : SKINS) assertFalse(name + ": disabled while pending", screen.findViewById(id).isEnabled());
            settle(screen);
        });
        assertTrue("the real pending state was actually observed in at least one of the 8 runs", observed[0] > 0);
    }

    @Test public void anAcceptedSkinAndModeChangeEndsWithExactlyTheNewChoiceChecked() throws Exception {
        each(411, 891, 1, new String[]{"en", "cs"}, (name, screen, skin, mode) -> {
            final var presentation = settings(screen);
            presentation.show(SettingsPresentation.Page.APPEARANCE);
            final int other = skin == Appearance.Skin.CLEAR ? R.id.skin_zorro : R.id.skin_clear;
            screen.findViewById(other).performClick();
            settle(screen);
            assertEquals(name + ": stored skin changed", skin == Appearance.Skin.CLEAR ? Appearance.Skin.ZORRO : Appearance.Skin.CLEAR, SharedPreferencesUtils.getAppearance(application).skin());
            assertEquals(name, other, ((RadioGroup) screen.findViewById(R.id.appearance_skin)).getCheckedRadioButtonId());
            for (int id : SKINS) assertEquals(name, id == other, ((CompoundButton) screen.findViewById(id)).isChecked());
            assertEquals(name, screen.getString(R.string.appearance_deferred), ((android.widget.TextView) screen.findViewById(R.id.appearance_status)).getText().toString());
        });
    }

    private static List<View> views(View root) { final List<View> out = new ArrayList<>(); collect(root, out); return out; }
}
