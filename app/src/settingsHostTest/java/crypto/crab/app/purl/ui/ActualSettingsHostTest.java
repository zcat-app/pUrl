package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Looper;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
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
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.SettingsSectionsHostTest.*;

/**
 * The Settings screen through the REAL {@link SettingsActivity}: its production onCreate, pages and sheets, preference switches,
 * screen-capture policy and entry commands. Nothing is faked: switch changes go through the production
 * {@link SharedPreferencesUtils} owners (a real file under the host files directory), the screen-capture save runs on the production
 * writer thread and its failure is a real filesystem refusal, and the destination Activities are only observed as started Intents.
 * Host pixels do not prove device behaviour, system insets, TalkBack or Android's real process recreation.
 *
 * <p>Adapted to the approved P-065 composition; the second independent review found this class still wired only into the
 * appearance opt-in and never run. The former single long page, its inline Details disclosures, its language rows, its neutral
 * count text and its two-column wide layout are retired. Their assertions are mapped to the approved pages, contextual Info and
 * themed sheets; every preference, policy, failure, count and command check is kept. It lives in the Settings host source group,
 * which the appearance opt-in also includes.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualSettingsHostTest {
    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide", "wide-font200"};
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final Appearance.Mode[] MODES = {Appearance.Mode.LIGHT, Appearance.Mode.DARK};
    private static final String[] LANGUAGES = {"en", "cs", "es", "ru"};
    private static final int[] LANGUAGE_ROWS = {R.id.english, R.id.czech, R.id.spanish, R.id.russian};

    private Application application;
    private Runnable beforeEach;
    private Class<? extends SettingsActivity> activityType = SettingsActivity.class;

    /** The production Settings screen with a controlled naming OWNER (a real session over in-memory files); nothing else differs. */
    public static final class CountedSettings extends SettingsActivity {
        static volatile crypto.crab.app.purl.i2p.I2pNamingSession owner;
        @Override crypto.crab.app.purl.i2p.I2pNamingSession namingSession() { return owner; }
    }

    @Before public void setup() throws Exception {
        application = ApplicationProvider.getApplicationContext();
        resetScreenCaptureStatics();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults()));
    }

    /** Test-only: the screen-capture owner caches its file in process statics that outlive a per-test files directory. */
    private static void resetScreenCaptureStatics() throws Exception {
        for (var entry : new Object[][]{{"screenCaptureLoaded", false}, {"screenCaptureEnabled", true}, {"screenCaptureReadFailed", false}}) {
            final Field field = SharedPreferencesUtils.class.getDeclaredField((String) entry[0]);
            field.setAccessible(true);
            field.set(null, entry[1]);
        }
        final Class<?> policy = crypto.crab.app.purl.utils.ScreenCapturePolicy.class;
        for (var name : new String[]{"pending", "saveFailed"}) {
            final Field field = policy.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, false);
        }
    }

    private interface Scene { void check(String name, SettingsActivity screen, int w, int h, int profile) throws Exception; }

    private static File output(String leaf) {
        final File dir = new File("build/" + leaf);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        return dir;
    }

    private void matrix(String leaf, String[] locales, int[] profiles, Scene scene) throws Exception {
        final File dir = output(leaf);
        for (String locale : locales) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (int p : profiles) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (p >= 3 ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : MODES) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    try { resetScreenCaptureStatics(); } catch (Exception failure) { throw new AssertionError(failure); }
                    new File(application.getFilesDir(), "screen-capture-v1").delete();
                    if (beforeEach != null) beforeEach.run();
                    final var controller = Robolectric.buildActivity(activityType, new Intent(application, activityType));
                    controller.setup();
                    try {
                        final SettingsActivity screen = controller.get();
                        final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + PROFILE_NAMES[p];
                        final float density = screen.getResources().getDisplayMetrics().density;
                        final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                        layOut(screen, w, h);
                        scene.check(name, screen, w, h, p);
                        layOut(screen, w, h);
                        draw(new File(dir, name + ".png"), screen, w, h);
                        // The same screen, every pixel of its shown content, for the global bound checks and the picture.
                        final int full = fullHeight(screen, w);
                        layOut(screen, w, full);
                        assertWindow(name + " (full content)", content(screen), w, full);
                        draw(new File(dir, name + "-full.png"), screen, w, full);
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
    }

    private static View content(AppearanceActivity screen) { return ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0); }
    private static void layOut(AppearanceActivity screen, int w, int h) {
        final View root = content(screen);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }
    private static void draw(File file, AppearanceActivity screen, int w, int h) throws Exception {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
        content(screen).draw(canvas);
        try (var stream = new FileOutputStream(file)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }
    /** Window height that shows the shown page's scroll content whole: the lowest shown view, with a little room below it. */
    private static int fullHeight(SettingsActivity screen, int w) {
        layOut(screen, w, 40000);
        int bottom = 0;
        final View root = content(screen);
        for (View view : all(screen)) if (view != root && !(view instanceof ScrollView) && shown(view)) bottom = Math.max(bottom, inWindow(view).bottom);
        return bottom + 4;
    }
    private static List<View> all(View root) { final List<View> out = new ArrayList<>(); collectViews(root, out); return out; }
    private static List<View> all(SettingsActivity screen) { return all(content(screen)); }
    private static void collectViews(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collectViews(group.getChildAt(i), out);
    }
    private static List<TextView> textViews(View root) {
        final List<TextView> out = new ArrayList<>();
        for (View view : all(root)) if (view instanceof TextView text) out.add(text);
        return out;
    }
    private static String texts(List<TextView> views) {
        final StringBuilder out = new StringBuilder();
        for (TextView view : views) out.append('[').append(view.getText()).append(']');
        return out.toString();
    }

    // ---- global invariants -----------------------------------------------------------------------------------------------

    private static Rect inWindow(View view) {
        final int[] at = new int[2]; view.getLocationInWindow(at);
        return new Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
    }
    private static boolean shown(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null;
    }
    private static boolean inside(View child, View ancestor) {
        for (View v = child; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v == ancestor) return true;
        return false;
    }
    private static int px(View view, int dp) { return Math.round(dp * view.getResources().getDisplayMetrics().density); }
    private static String describe(View view) {
        String id = "";
        try { if (view.getId() != View.NO_ID) id = view.getResources().getResourceEntryName(view.getId()); }
        catch (android.content.res.Resources.NotFoundException generated) { id = "#" + view.getId(); }
        return view.getClass().getSimpleName() + "#" + id + (view instanceof TextView t ? " '" + t.getText() + "'" : "");
    }
    private static String nameOf(View view) {
        if (view.getContentDescription() != null && view.getContentDescription().length() > 0) return view.getContentDescription().toString();
        final StringBuilder all = new StringBuilder();
        final List<View> subtree = new ArrayList<>(); collectViews(view, subtree);
        for (View v : subtree) if (v instanceof TextView t && shown(t) && t.getText().length() > 0) all.append(t.getText()).append(' ');
        return all.toString().trim();
    }

    /** At the real viewport: nothing shown lies outside the window sideways, and the fixed chrome lies inside it. Scrolled rows are clipped by their viewport and are checked whole at full height. */
    private static void assertViewport(String name, SettingsActivity screen, int w, int h) {
        for (View view : all(screen)) {
            if (!shown(view)) continue;
            final Rect box = inWindow(view);
            final String where = name + ": " + describe(view) + " at " + box + " in " + w + "x" + h;
            assertTrue(where + " lies inside the window sideways", box.left >= -1 && box.right <= w + 1);
            if (!insideScrollView(view)) assertTrue(where + " (fixed) lies inside the window", box.top >= -1 && box.bottom <= h + 1);
        }
    }
    private static boolean insideScrollView(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v instanceof ScrollView) return true;
        return false;
    }
    /** Every visible view of {@code root} (a screen or a sheet window) wholly inside it, text complete and unclipped, labels never broken mid-word, targets >= 48dp and named. */
    private static void assertWindow(String name, View root, int w, int h) {
        final Rect window = new Rect(0, 0, w, h);
        for (View view : all(root)) {
            if (!shown(view)) continue;
            assertFalse(name + ": Settings has no Material text field", view instanceof com.google.android.material.textfield.TextInputLayout);
            final Rect box = inWindow(view);
            final String where = name + ": " + describe(view);
            assertTrue(where + " inside the window horizontally " + box + " / " + window, box.left >= -1 && box.right <= w + 1);
            assertTrue(where + " inside the window vertically " + box + " / " + window, box.top >= -1 && box.bottom <= h + 1);
            if (view instanceof TextView text && text.getText().length() > 0) assertText(where, text);
            if (view instanceof TextView any && any.getLayout() != null && any.getText().length() > 0
                    && any.getHyphenationFrequency() == Layout.HYPHENATION_FREQUENCY_NONE) assertNoMidWordBreak(where + " (text without hyphenation)", any);
            if (view.isClickable() && view.isFocusable() && view.getImportantForAccessibility() != View.IMPORTANT_FOR_ACCESSIBILITY_NO) {
                assertTrue(where + " is a >=48dp target (" + view.getWidth() + "x" + view.getHeight() + ")",
                        view.getWidth() >= px(view, 48) - 1 && view.getHeight() >= px(view, 48) - 1);
                assertTrue(where + " has an accessible name", nameOf(view).length() > 0);
            }
        }
    }
    private static void assertText(String where, TextView view) {
        final String value = view.getText().toString();
        for (int i = 0; i < value.length(); ) {
            final int cp = value.codePointAt(i);
            if (!Character.isWhitespace(cp) && !Character.isISOControl(cp))
                assertTrue(where + " has a real glyph for U+" + Integer.toHexString(cp), view.getPaint().hasGlyph(new String(Character.toChars(cp))));
            i += Character.charCount(cp);
        }
        final Layout layout = view.getLayout();
        if (layout == null) return;
        for (int line = 0; line < layout.getLineCount(); line++)
            assertEquals(where + " is not ellipsized (view " + view.getWidth() + "x" + view.getHeight() + ", lines " + layout.getLineCount() + ", maxLines " + view.getMaxLines() + ")", 0, layout.getEllipsisCount(line));
        assertTrue(where + " is not clipped vertically (text layout " + layout.getHeight() + " + compound " + view.getCompoundPaddingTop() + "/" + view.getCompoundPaddingBottom() + " > view " + view.getHeight() + ", lines " + layout.getLineCount() + ", view width " + view.getWidth() + ", paddings " + view.getPaddingLeft() + "/" + view.getPaddingRight() + ", len " + view.getText().length() + ")",
                layout.getHeight() + view.getCompoundPaddingTop() + view.getCompoundPaddingBottom() <= view.getHeight() + 2);
    }
    /** Instances of the known limit below, recorded by the invariant for the report. */
    private static final List<String> TITLE_WRAPS = new ArrayList<>();
    private static boolean screenTitle(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if ("settings.header".equals(v.getTag())) return true;
        return false;
    }
    private static void assertNoMidWordBreak(String where, TextView view) {
        final Layout layout = view.getLayout();
        if (layout == null) return;
        final CharSequence value = layout.getText();
        // Known limit of the approved header, recorded for an owner decision in P-065 and not changed here (a visible change
        // needs preview approval): on a 320dp-wide window at 200% text the single-word Russian Settings title is wider than its
        // whole line box and wraps inside that word. The title stays complete (assertText). The exception is limited to exactly
        // that case; any other text that breaks inside a word fails as before.
        final String word = value.toString().trim();
        final var configuration = view.getResources().getConfiguration();
        final boolean recordedLimit = configuration.screenWidthDp <= 320 && configuration.fontScale >= 1.99f
                && word.contentEquals(view.getContext().getString(R.string.purl_settings));
        if (recordedLimit && screenTitle(view) && !word.isEmpty() && word.chars().noneMatch(Character::isWhitespace) && view.getPaint().measureText(word) > layout.getWidth() + 0.5f) {
            for (int line = 0; line + 1 < layout.getLineCount(); line++) {
                final int end = layout.getLineEnd(line);
                if (end > 0 && end < value.length()) {
                    final String note = where + ": line " + (line + 1) + " ends at " + end + " of '" + word + "' (" + view.getWidth() + "px column)";
                    if (!TITLE_WRAPS.contains(note)) TITLE_WRAPS.add(note);
                }
            }
            return;
        }
        for (int line = 0; line + 1 < layout.getLineCount(); line++) {
            final int end = layout.getLineEnd(line);
            if (end <= 0 || end >= value.length()) continue;
            assertFalse(where + ": line " + (line + 1) + " breaks inside a word", Character.isLetter(value.charAt(end - 1)) && Character.isLetter(value.charAt(end)));
        }
    }

    // ---- reaching the approved pages and sheets ---------------------------------------------------------------------------

    /** Reaches a focused page the way a user does: from Home, through its own entry row. Only that page is shown. */
    private static void enter(SettingsActivity screen, SettingsPresentation.Page page) throws Exception {
        final var presentation = settings(screen);
        if (presentation.page == page) return;
        if (presentation.page != SettingsPresentation.Page.HOME) presentation.back();
        assertEquals(SettingsPresentation.Page.HOME, presentation.page);
        if (page == SettingsPresentation.Page.HOME) return;
        assertTrue("Home reaches " + page, screen.findViewById(switch (page) {
            case BROWSING -> R.id.settings_browsing_open;
            case PROTECTION -> R.id.settings_protection_open;
            case APPEARANCE -> R.id.settings_appearance_open;
            default -> throw new IllegalArgumentException("Not a focused page: " + page);
        }).performClick());
        assertEquals(page, presentation.page);
        for (var other : SettingsPresentation.Page.values()) assertEquals("only " + other + " is shown when it is the page", other == page, presentation.screens.get(other).isShown());
    }
    private static int selectedLanguageRows(RadioGroup languages) {
        int count = 0;
        for (int id : LANGUAGE_ROWS) if (((RadioButton) languages.findViewById(id)).isChecked()) count++;
        return count;
    }
    private static String secondSentence(String value) { return value.substring(value.indexOf(". ") + 2); }
    /** The caption of the section widget that holds {@code part}, in either skin (Clear above its box, Zorro inside it). */
    private static String groupHeading(View part) {
        for (View v = part; v != null; v = v.getParent() instanceof View parent ? parent : null)
            if (v instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++)
                if ("settings.group.heading".equals(group.getChildAt(i).getTag())) return ((TextView) group.getChildAt(i)).getText().toString();
        return null;
    }

    // ---- scenes ----------------------------------------------------------------------------------------------------------

    private static final String[] STATE_LOCALES = {"en", "ru"};
    private static final int[] STATE_PROFILES = {1, 2};

    /** The landing keeps one readable column and the same controls at every wide width, for both text sizes. */
    @Test public void wideLandingKeepsOneReadableColumnAndItsControls() throws Exception {
        final File directory = output("responsive-settings-renders");
        for (String locale : LOCALES) for (int scale : new int[]{1, 2}) for (var skin : Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers(locale + "-w900dp-h600dp-land-notnight-xhdpi"); RuntimeEnvironment.setFontScale(scale);
            SharedPreferencesUtils.setAppLanguage(application, locale);
            SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin)); resetScreenCaptureStatics();
            final var controller = Robolectric.buildActivity(SettingsActivity.class, new Intent(application, SettingsActivity.class)).setup();
            try {
                SettingsActivity screen = controller.get(); float d = screen.getResources().getDisplayMetrics().density;
                final var presentation = settings(screen);
                View browsingBefore = screen.findViewById(R.id.settings_browsing_open), serversBefore = screen.findViewById(R.id.sharing_servers_open), backBefore = screen.findViewById(R.id.back_arrow);
                for (int width : new int[]{900, 600, 900}) {
                    for (int pass = 0; pass < 3; pass++) layOut(screen, Math.round(width * d), Math.round(600 * d));
                    // The approved landing is one column of section widgets at every width and text size; the retired two-column layout is not restored.
                    ViewGroup body = presentation.root.findViewWithTag("settings.body.HOME");
                    assertTrue("The column stays readable (<=720dp): " + body.getWidth(), body.getWidth() <= presentation.ui.dp(720) + 1);
                    assertTrue("The column is not squeezed (" + body.getWidth() + "px of " + Math.round(width * d) + ")", body.getWidth() > presentation.ui.dp(400));
                    assertSame("The same control follows the width", browsingBefore, screen.findViewById(R.id.settings_browsing_open));
                    assertSame(serversBefore, screen.findViewById(R.id.sharing_servers_open)); assertSame(backBefore, screen.findViewById(R.id.back_arrow));
                    assertTrue("Back stays a full target", backBefore.getWidth() >= presentation.ui.dp(48) - 1 && backBefore.getHeight() >= presentation.ui.dp(48) - 1);
                    assertViewport(locale + "/" + skin + "/" + width + "/" + scale, screen, Math.round(width * d), Math.round(600 * d));
                    if (locale.equals("ru")) draw(new File(directory, skin + "-" + width + "-" + scale + ".png"), screen, Math.round(width * d), Math.round(600 * d));
                    final int full = fullHeight(screen, Math.round(width * d)), ww = Math.round(width * d);
                    layOut(screen, ww, full);
                    assertWindow(locale + "/" + skin + "/" + width + "/" + scale + " (full content)", content(screen), ww, full);
                    layOut(screen, ww, Math.round(600 * d));
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void everyElementOfTheApprovedPagesAndSheetsIsWholeInBothSkinsAndModes() throws Exception {
        matrix("actual-settings-renders", LOCALES, new int[]{0, 1, 2, 3, 4}, (name, screen, w, h, p) -> {
            final var presentation = settings(screen);
            // Landing: the seven entries are shown; an unknown names count is withheld, never shown as a zero; no protection status while nothing is wrong.
            for (int id : new int[]{R.id.settings_browsing_open, R.id.nym_settings_open, R.id.i2p_names_open, R.id.sharing_servers_open,
                    R.id.settings_appearance_open, R.id.settings_language_open, R.id.settings_protection_open})
                assertTrue(name + ": entry is shown " + id, shown(screen.findViewById(id)));
            assertEquals(name + ": a cold process withholds the names count, never inventing one", View.GONE, screen.findViewById(R.id.i2p_names_summary).getVisibility());
            assertEquals(name + ": no screen-capture status when nothing is wrong", View.GONE, screen.findViewById(R.id.screen_capture_status).getVisibility());
            // Each focused page, entered the way a user reaches it, is whole at its full content height.
            for (var page : SettingsPresentation.Page.values()) {
                enter(screen, page);
                layOut(screen, w, h);
                final int full = fullHeight(screen, w);
                layOut(screen, w, full);
                assertWindow(name + " " + page, content(screen), w, full);
                layOut(screen, w, h);
            }
            enter(screen, SettingsPresentation.Page.HOME);
            // Language is a themed sheet of native radio rows: exactly the stored language is checked.
            presentation.language(); dialogLayout(presentation.ui.dialog);
            View decor = presentation.ui.dialog.getWindow().getDecorView();
            RadioGroup languages = presentation.languages;
            assertEquals(name + ": exactly one language row is selected", 1, selectedLanguageRows(languages));
            String current = SharedPreferencesUtils.getAppLanguage(screen);
            for (int i = 0; i < LANGUAGE_ROWS.length; i++)
                assertEquals(name + ": only the stored language is checked", LANGUAGES[i].equals(current), ((RadioButton) languages.findViewById(LANGUAGE_ROWS[i])).isChecked());
            assertEquals(name + ": a row shows its endonym", screen.getString(R.string.language_endonym_en), ((TextView) languages.findViewById(R.id.english)).getText().toString());
            assertWindow(name + " language sheet", decor, decor.getWidth(), decor.getHeight());
            presentation.ui.dismiss(); ShadowLooper.idleMainLooper();
            // Guide, About and Exit live in the themed Menu sheet.
            screen.findViewById(R.id.settings_sections_menu).performClick(); dialogLayout(presentation.ui.dialog);
            decor = presentation.ui.dialog.getWindow().getDecorView();
            for (int id : new int[]{R.id.guide, R.id.about, R.id.exit}) assertTrue(name + ": menu entry is shown " + id, shown(decor.findViewById(id)));
            assertWindow(name + " menu sheet", decor, decor.getWidth(), decor.getHeight());
            presentation.ui.dismiss(); ShadowLooper.idleMainLooper();
            assertEquals(SettingsPresentation.Page.HOME, presentation.page);
        });
    }

    /**
     * The complete wording of each Browsing setting stays available in its contextual Info, with the caveat its former short line
     * carried. The legacy JavaScript sentence "Tor and I2P ask before running scripts" is replaced by the approved consent and
     * safety sentences; both are required. Nothing inline repeats the wording, and Info changes no preference or page.
     */
    @Test public void contextualInfoKeepsEveryOriginalDescriptionAndCaveat() throws Exception {
        matrix("actual-settings-info-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, w, h, p) -> {
            final var presentation = settings(screen);
            enter(screen, SettingsPresentation.Page.BROWSING);
            boolean tor = SharedPreferencesUtils.isAppUseTor(screen), js = SharedPreferencesUtils.isAppUseJavascript(screen), safe = SharedPreferencesUtils.isAppUseSafeBrowsing(screen);
            layOut(screen, w, h);
            int[] switches = {R.id.tor_switch, R.id.js_switch, R.id.safe_browsing_switch};
            int[] titles = {R.string.settings_tor_title, R.string.enable_javascript, R.string.settings_section_web_checks};
            String[] keys = {"tor", "js", "safe"};
            String[][] required = {
                    {screen.getString(R.string.enable_tor_description)},
                    {screen.getString(R.string.enable_javascript_description), screen.getString(R.string.settings_section_js_safety), screen.getString(R.string.settings_section_js_consent)},
                    {screen.getString(R.string.safe_browsing_description), secondSentence(screen.getString(R.string.settings_sb_short))}};
            for (int i = 0; i < switches.length; i++) {
                View help = content(screen).findViewWithTag("settings.help." + switches[i]);
                assertNotNull(name + ": a separate Info target for " + keys[i], help);
                assertTrue(name + ": Info is shown", shown(help));
                View card = (View) help.getParent().getParent();
                String onCard = visibleText(card);
                assertTrue(name + ": the card names the setting: " + onCard, onCard.contains(screen.getString(titles[i])));
                assertTrue(name + ": the card keeps its own switch", inside(screen.findViewById(switches[i]), card));
                for (String wording : required[i]) assertFalse(name + ": the complete wording is not repeated inline: '" + wording + "'", onCard.contains(wording));
                help.performClick(); assertEquals(keys[i], presentation.ui.modal);
                dialogLayout(presentation.ui.dialog);
                // Zorro speaks the lead sentence of a description and shows the rest under the heading: every sentence must be present.
                String all = text(presentation.ui.dialog.getWindow().getDecorView());
                for (String wording : required[i]) for (String sentence : wording.split("(?<=\\.) "))
                    assertTrue(name + ": Info keeps '" + sentence + "' in '" + all + "'", all.contains(sentence));
                presentation.ui.dismiss(); ShadowLooper.idleMainLooper();
                assertNull(name + ": Close leaves Info", presentation.ui.dialog);
            }
            assertEquals(SettingsPresentation.Page.BROWSING, presentation.page);
            assertEquals(tor, SharedPreferencesUtils.isAppUseTor(screen)); assertEquals(js, SharedPreferencesUtils.isAppUseJavascript(screen)); assertEquals(safe, SharedPreferencesUtils.isAppUseSafeBrowsing(screen));
            assertNull(Shadows.shadowOf(screen).getNextStartedActivity());
        });
    }

    @Test public void screenProtectionPageHoldsTheCompleteWarningOnceBesideItsSwitch() throws Exception {
        matrix("actual-settings-limits-renders", LOCALES, new int[]{0, 1, 2}, (name, screen, w, h, p) -> {
            enter(screen, SettingsPresentation.Page.PROTECTION);
            layOut(screen, w, h);
            final CompoundButton control = screen.findViewById(R.id.screen_capture_switch);
            assertTrue(name + ": the switch is shown on its page", shown(control));
            assertEquals(name, screen.getString(R.string.settings_section_protect_content), String.valueOf(control.getContentDescription()));
            final String description = screen.getString(R.string.screen_capture_description);
            final String[] paragraphs = description.split("\\n");
            final boolean zorro = AppearanceActivity.isZorro(screen);
            // Zorro speaks the lead sentence of the first paragraph, then shows the rest under its heading.
            final int expected = zorro && paragraphs[0].contains(". ") ? 4 : 3;
            final List<TextView> parts = new ArrayList<>();
            for (TextView view : textViews(content(screen))) {
                String value = view.getText().toString().trim();
                if (shown(view) && view != control && !value.isEmpty() && !value.equals(description) && description.contains(value)) parts.add(view);
            }
            assertEquals(name + ": the warning is split into " + expected + " shown parts: " + texts(parts), expected, parts.size());
            final StringBuilder joined = new StringBuilder(); for (TextView part : parts) joined.append(part.getText());
            assertEquals(name + ": the parts are the complete wording", description.replaceAll("\\s", ""), joined.toString().replaceAll("\\s", ""));
            int sameStart = 0;
            for (TextView view : textViews(content(screen))) if (shown(view) && view.getText().toString().startsWith(description.substring(0, 12))) sameStart++;
            assertEquals(name + ": that wording appears once, not again as a short line", 1, sameStart);
            // The capture card holds its title and its switch only; each part sits in its own section under its heading.
            final View card = control.getParent().getParent() instanceof View parent ? parent : null;
            assertNotNull(name + ": the capture card", card);
            int titles = 0; for (TextView view : textViews(card)) if (shown(view) && view != control && view.getText().length() > 0) titles++;
            assertEquals(name + ": the capture card has its title only", 1, titles);
            int[] headings = {R.string.settings_section_limits, R.string.settings_section_accessibility, R.string.settings_section_capture};
            int paragraph = zorro && parts.size() == 4 ? -1 : 0;
            for (int i = 0; i < parts.size(); i++) {
                assertFalse(name + ": the wording is not inside the capture card", inside(parts.get(i), card));
                if (paragraph < 0) { paragraph = 0; continue; } // Zorro's spoken lead has no heading
                assertEquals(name + ": part " + i + " sits under its heading", screen.getString(headings[paragraph]), groupHeading(parts.get(i)));
                paragraph++;
            }
        });
    }

    /**
     * Known limit, reported rather than fixed: on the 320dp-wide window at 200% text the approved 24sp screen title is a single word
     * wider than its column and wraps inside that word. This pins that it is only the screen title (complete, never cut), in which
     * locales and skins, so the invariant above stays strict for every other text. Changing the title is a visible change that
     * needs the owner's preview approval.
     */
    @Test public void compactLargeTextScreenTitleIsCompleteButItsSingleWordMayWrap() throws Exception {
        TITLE_WRAPS.clear();
        matrix("actual-settings-compact-title-renders", LOCALES, new int[]{2}, (name, screen, w, h, p) -> {
            for (var page : SettingsPresentation.Page.values()) {
                enter(screen, page);
                layOut(screen, w, h);
                final int full = fullHeight(screen, w);
                layOut(screen, w, full);
                assertWindow(name + " " + page, content(screen), w, full);
                layOut(screen, w, h);
            }
        });
        for (String note : TITLE_WRAPS) {
            assertTrue("only the screen title may break inside a word: " + note, note.contains("TextView#") && note.contains("line "));
            assertTrue("only the compact 200% profile: " + note, note.contains("compact320x480-font200"));
            assertTrue("only the Russian title: " + note, note.contains("Настройки"));
        }
        // The limit is pinned, so that a later fix makes this exception visibly stale: two skins, two appearance modes.
        assertEquals("The recorded known limit still occurs in exactly four cells", 4, TITLE_WRAPS.size());
        System.out.println("P-065 known limit, single-word screen titles that wrap on 320dp at 200% (" + TITLE_WRAPS.size() + " cases):");
        for (String note : TITLE_WRAPS) System.out.println("  " + note);
    }

    @Test public void screenCaptureSavingStateIsShownWhileTheRealWriteIsPending() throws Exception {
        matrix("actual-settings-capture-pending-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, w, h, p) -> {
            enter(screen, SettingsPresentation.Page.PROTECTION);
            final CompoundButton toggle = screen.findViewById(R.id.screen_capture_switch);
            assertTrue(name + ": the control is shown on its page", shown(toggle));
            assertTrue(name + ": starts on (default)", toggle.isChecked());
            toggle.performClick(); // production listener -> ScreenCapturePolicy.requestChange (real writer thread, completion queued on main)
            assertTrue(name, crypto.crab.app.purl.utils.ScreenCapturePolicy.isPending());
            assertFalse(name + ": switch disabled while saving", toggle.isEnabled());
            assertEquals(name, View.VISIBLE, screen.findViewById(R.id.screen_capture_status).getVisibility());
            assertEquals(name, screen.getString(R.string.screen_capture_saving), ((TextView) screen.findViewById(R.id.screen_capture_status)).getText().toString());
            settleCapture(screen);
            assertFalse(name + ": the accepted write turned protection off", SharedPreferencesUtils.isAppProtectScreenContent(application));
            assertEquals(name, View.GONE, screen.findViewById(R.id.screen_capture_status).getVisibility());
            assertTrue(name + ": enabled again after completion", toggle.isEnabled());
            toggle.performClick();
            settleCapture(screen);
            assertTrue(name + ": and back on", SharedPreferencesUtils.isAppProtectScreenContent(application));
            toggle.performClick(); // leave it pending for the picture
            assertEquals(name, screen.getString(R.string.screen_capture_saving), ((TextView) screen.findViewById(R.id.screen_capture_status)).getText().toString());
        });
        settleLeftover();
    }

    @Test public void screenCaptureSaveFailureIsARealFilesystemRefusalAndKeepsTheAcceptedValue() throws Exception {
        final File files = application.getFilesDir();
        beforeEach = () -> {
            try {
                resetScreenCaptureStatics();
                final File pending = new File(files, "screen-capture-v1.pending");
                if (!pending.exists()) { assertTrue(pending.mkdir()); assertTrue(new File(pending, "blocker").createNewFile()); }
            } catch (Exception failure) { throw new AssertionError(failure); }
        };
        try {
            matrix("actual-settings-capture-failed-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, w, h, p) -> {
                enter(screen, SettingsPresentation.Page.PROTECTION);
                final var toggle = (CompoundButton) screen.findViewById(R.id.screen_capture_switch);
                assertTrue(name + ": the control is shown on its page", shown(toggle));
                assertTrue(name, toggle.isChecked());
                toggle.performClick();
                settleCapture(screen);
                assertTrue(name + ": the refused write never changed the effective policy", SharedPreferencesUtils.isAppProtectScreenContent(application));
                assertTrue(name + ": the switch shows the accepted value again", toggle.isChecked());
                assertEquals(name, screen.getString(R.string.screen_capture_save_failed), ((TextView) screen.findViewById(R.id.screen_capture_status)).getText().toString());
                assertEquals(name, View.VISIBLE, screen.findViewById(R.id.screen_capture_status).getVisibility());
                assertTrue(name + ": the user can try again", toggle.isEnabled());
            });
        } finally {
            beforeEach = null;
            final File pending = new File(files, "screen-capture-v1.pending");
            new File(pending, "blocker").delete(); pending.delete();
        }
    }

    @Test public void unreadableScreenCaptureRecordIsReportedAndStaysProtective() throws Exception {
        final File record = new File(application.getFilesDir(), "screen-capture-v1");
        beforeEach = () -> {
            try { resetScreenCaptureStatics(); try (var out = new FileOutputStream(record)) { out.write("garbage".getBytes()); } }
            catch (Exception failure) { throw new AssertionError(failure); }
        };
        try {
            matrix("actual-settings-capture-unreadable-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, w, h, p) -> {
                enter(screen, SettingsPresentation.Page.PROTECTION);
                assertTrue(name + ": an unreadable record leaves protection on", ((CompoundButton) screen.findViewById(R.id.screen_capture_switch)).isChecked());
                assertEquals(name, screen.getString(R.string.screen_capture_load_failed), ((TextView) screen.findViewById(R.id.screen_capture_status)).getText().toString());
                assertEquals(name + ": the failure is shown on its page", View.VISIBLE, screen.findViewById(R.id.screen_capture_status).getVisibility());
            });
        } finally { beforeEach = null; record.delete(); }
    }

    @Test public void appearanceFailureStatusIsShownAndSwitchesStayAvailable() throws Exception {
        matrix("actual-settings-appearance-failed-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, w, h, p) -> {
            enter(screen, SettingsPresentation.Page.APPEARANCE);
            layOut(screen, w, h);
            assertTrue(name + ": the skin rows are shown controls", shown(screen.findViewById(R.id.skin_clear)) && shown(screen.findViewById(R.id.skin_zorro)));
            // A real filesystem refusal for the appearance owner, present only while this one save runs.
            final File pending = new File(application.getFilesDir(), "appearance-v1.pending");
            assertTrue(pending.mkdir()); assertTrue(new File(pending, "blocker").createNewFile());
            try {
                screen.findViewById(AppearanceActivity.isZorro(screen) ? R.id.skin_clear : R.id.skin_zorro).performClick();
                Shadows.shadowOf(Looper.getMainLooper()).idle(); // the save request is queued out of the group's callback; this starts it
                final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (System.nanoTime() < deadline && !screen.findViewById(R.id.mode_light).isEnabled()) { Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5); }
            } finally { new File(pending, "blocker").delete(); pending.delete(); }
            final String failed = screen.getString(R.string.appearance_failed);
            assertEquals(name, failed, ((TextView) screen.findViewById(R.id.appearance_status)).getText().toString());
            // Clear shows the status line; Zorro replaces its message with the failure speech. Each skin shows it exactly once.
            final View status = screen.findViewById(R.id.appearance_status);
            assertEquals(name, AppearanceActivity.isZorro(screen) ? View.GONE : View.VISIBLE, status.getVisibility());
            layOut(screen, w, h);
            assertEquals(name + ": the failure is shown once", 1, visibleText(content(screen)).split(java.util.regex.Pattern.quote(failed), -1).length - 1);
            assertTrue(name, screen.findViewById(R.id.skin_clear).isEnabled() && screen.findViewById(R.id.mode_dark).isEnabled());
        });
    }

    @Test public void sharingServersSummaryReportsTheRealSavedPairOrStaysNeutral() throws Exception {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        final File record = new File(application.getFilesDir(), "sharing-servers-v1");
        final String neutral = application.getString(R.string.settings_sharing_summary);
        for (int state = 0; state < 3; state++) {
            record.delete();
            if (state == 1) assertTrue(SharedPreferencesUtils.setSharingServerConfig(application, crypto.crab.app.purl.utils.SharingServerConfig.custom("wss://mailbox.example.invalid/v1", "relay.example.invalid", "4001")));
            if (state == 2) try (var out = new FileOutputStream(record)) { out.write("not a record".getBytes()); }
            final var owner = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                final var summary = (TextView) owner.get().findViewById(R.id.sharing_servers_summary);
                final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                // The row's short label names the saved mode with the approved Official/Custom words; an unreadable record stays neutral.
                final String expected = state == 0 ? application.getString(R.string.settings_section_official) : state == 1 ? application.getString(R.string.settings_section_custom) : neutral;
                while (System.nanoTime() < deadline && !expected.contentEquals(summary.getText())) { Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5); }
                assertEquals("sharing state " + state, expected, summary.getText().toString());
                assertEquals("sharing state " + state + ": the summary is shown inside its own row", View.VISIBLE, summary.getVisibility());
                assertSame(owner.get().findViewById(R.id.sharing_servers_open), summary.getParent().getParent());
            } finally { owner.pause().stop().destroy(); record.delete(); }
        }
    }

    @Test public void everyCommandReachesItsExistingOwner() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT)));
            final var owner = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                final var screen = owner.get();
                final var presentation = settings(screen);
                // Browsing: the three preference switches write the production preference owners.
                enter(screen, SettingsPresentation.Page.BROWSING);
                final var tor = (CompoundButton) screen.findViewById(R.id.tor_switch);
                final boolean torBefore = SharedPreferencesUtils.isAppUseTor(application);
                tor.performClick();
                assertEquals(!torBefore, SharedPreferencesUtils.isAppUseTor(application));
                final var js = (CompoundButton) screen.findViewById(R.id.js_switch);
                final boolean jsBefore = SharedPreferencesUtils.isAppUseJavascript(application);
                js.performClick();
                assertEquals(!jsBefore, SharedPreferencesUtils.isAppUseJavascript(application));
                final var sb = (CompoundButton) screen.findViewById(R.id.safe_browsing_switch);
                final boolean sbBefore = SharedPreferencesUtils.isAppUseSafeBrowsing(application);
                sb.performClick();
                assertEquals(!sbBefore, SharedPreferencesUtils.isAppUseSafeBrowsing(application));
                // Home: entries start exactly the existing destinations and nothing else.
                enter(screen, SettingsPresentation.Page.HOME);
                final Object[][] entries = {{R.id.sharing_servers_open, SharingServersActivity.class}, {R.id.i2p_names_open, I2pNamesActivity.class}};
                for (Object[] entry : entries) {
                    final View row = screen.findViewById((Integer) entry[0]);
                    assertTrue(skin + ": row is pressable", row.isClickable() && row.isEnabled());
                    row.performClick();
                    final Intent started = Shadows.shadowOf(screen).getNextStartedActivity();
                    assertNotNull(skin + " " + entry[1], started);
                    assertEquals(((Class<?>) entry[1]).getName(), started.getComponent().getClassName());
                    assertNull(Shadows.shadowOf(screen).getNextStartedActivity());
                }
                // The Menu sheet: Guide and About start exactly their existing destinations, and a choice closes the sheet.
                final Object[][] menu = {{R.id.guide, UserGuideActivity.class}, {R.id.about, AboutActivity.class}};
                for (Object[] entry : menu) {
                    screen.findViewById(R.id.settings_sections_menu).performClick();
                    final View row = presentation.ui.dialog.getWindow().getDecorView().findViewById((Integer) entry[0]);
                    assertTrue(skin + ": menu entry is shown and pressable", shown(row) && row.isClickable() && row.isEnabled());
                    row.performClick();
                    final Intent started = Shadows.shadowOf(screen).getNextStartedActivity();
                    assertNotNull(skin + " " + entry[1], started);
                    assertEquals(((Class<?>) entry[1]).getName(), started.getComponent().getClassName());
                    assertNull(Shadows.shadowOf(screen).getNextStartedActivity());
                    Shadows.shadowOf(Looper.getMainLooper()).idle();
                    assertNull(skin + ": a menu choice closes the sheet", presentation.ui.dialog);
                }
                assertEquals(SettingsPresentation.Page.HOME, presentation.page);
                // Language: stored, then the screen restarts itself once with the reload marker.
                for (int i = 0; i < LANGUAGE_ROWS.length; i++) {
                    final var again = Robolectric.buildActivity(SettingsActivity.class).setup();
                    try {
                        final var current = again.get();
                        final var sheet = settings(current);
                        sheet.language();
                        final View row = sheet.languages.findViewById(LANGUAGE_ROWS[i]);
                        assertTrue("the language row is shown in its sheet", row.isShown() && row.isClickable());
                        row.performClick();
                        assertEquals(LANGUAGES[i], SharedPreferencesUtils.getAppLanguage(application));
                        final Intent restart = Shadows.shadowOf(current).getNextStartedActivity();
                        assertEquals(SettingsActivity.class.getName(), restart.getComponent().getClassName());
                        assertTrue(restart.getBooleanExtra("reloadLocale", false));
                        assertTrue(current.isFinishing());
                    } finally { again.pause().stop().destroy(); }
                }
                // Back: a focused page returns to Home; Back on Home finishes the screen.
                enter(screen, SettingsPresentation.Page.BROWSING);
                screen.findViewById(R.id.back_arrow).performClick();
                assertEquals("Back returns to Home", SettingsPresentation.Page.HOME, presentation.page);
                assertFalse(skin + ": Back on a page keeps the screen", screen.isFinishing());
                screen.findViewById(R.id.back_arrow).performClick();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                assertTrue(skin + ": Back finishes the screen", screen.isFinishing());
            } finally { owner.pause().stop().destroy(); }
            // Exit, from the Menu sheet, closes the task's screens.
            final var exit = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                final var screen = exit.get();
                screen.findViewById(R.id.settings_sections_menu).performClick();
                final View row = settings(screen).ui.dialog.getWindow().getDecorView().findViewById(R.id.exit);
                assertTrue(skin + ": Exit is shown in the Menu sheet", shown(row) && row.isClickable());
                row.performClick();
                assertTrue(skin + ": Exit closes the task's screens", screen.isFinishing());
            } finally { exit.pause().stop().destroy(); }
        }
    }

    @Test public void namesCountIsShownOnlyWhileTheRealOwnerHoldsAFreshAcceptedList() throws Exception {
        final var fixture = new crypto.crab.app.purl.i2p.NamingCountFixture(2);
        CountedSettings.owner = fixture.session;
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        final var owner = Robolectric.buildActivity(CountedSettings.class).setup();
        try {
            final var screen = owner.get();
            final TextView summary = screen.findViewById(R.id.i2p_names_summary);
            assertEquals("cold process: unknown, so withheld (not a zero)", View.GONE, summary.getVisibility());
            // The names list is opened: an Editor is in flight, so the count stays withheld.
            final var editor = fixture.session.tryOpen(); fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(View.GONE, summary.getVisibility());
            editor.close(); fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("the observed accepted list is shown without any resume", View.VISIBLE, summary.getVisibility());
            assertEquals("2 names, stored on this phone", summary.getText().toString());
            assertEquals(2, fixture.storedEntries()); assertEquals(0, fixture.writes());
            // An accepted change withholds it at once and shows the new committed list afterwards; the old count is never replayed.
            final var edit = fixture.previewAdd(3); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(View.GONE, summary.getVisibility());
            fixture.accept(edit); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(View.GONE, summary.getVisibility());
            fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("3 names, stored on this phone", summary.getText().toString());
            assertEquals(View.VISIBLE, summary.getVisibility());
            assertEquals(1, fixture.writes());
            // Opening the list again must still be possible: Settings never held the Editor; the count is withheld while it is open.
            final var again = fixture.session.tryOpen(); assertNotNull(again); fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(View.GONE, summary.getVisibility());
            // Leaving Settings stops observing: the list closing later cannot reach the stopped screen (its row stays as left).
            owner.pause().stop();
            again.close(); fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(View.GONE, summary.getVisibility());
            assertEquals(3, fixture.session.observedAcceptedCount());
        } finally { owner.destroy(); CountedSettings.owner = null; }
    }

    @Test public void neverInitializedNamingIsUnknownNotZero() throws Exception {
        final var fixture = new crypto.crab.app.purl.i2p.NamingCountFixture(-1);
        CountedSettings.owner = fixture.session;
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        final var owner = Robolectric.buildActivity(CountedSettings.class).setup();
        try {
            fixture.observeList(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            final TextView summary = owner.get().findViewById(R.id.i2p_names_summary);
            assertEquals(View.GONE, summary.getVisibility());
            assertFalse("an unknown count is never a zero", summary.getText().toString().startsWith("0"));
            assertEquals(-1, fixture.storedEntries()); assertEquals(0, fixture.writes());
        } finally { owner.pause().stop().destroy(); CountedSettings.owner = null; }
    }

    @Test public void namesCountPluralFormsAreCorrectInEveryLocaleAndRenderInBothSkins() throws Exception {
        final String[][] expected = { // locale, then the exact summary for 1, 2 and 5 names
            {"en", "1 name, stored on this phone", "2 names, stored on this phone", "5 names, stored on this phone"},
            {"cs", "1 jméno, uložené v tomto telefonu", "2 jména, uložená v tomto telefonu", "5 jmen, uložených v tomto telefonu"},
            {"es", "1 nombre, guardado en este teléfono", "2 nombres, guardados en este teléfono", "5 nombres, guardados en este teléfono"},
            {"ru", "1 имя, сохранено на этом телефоне", "2 имени, сохранены на этом телефоне", "5 имён, сохранено на этом телефоне"}};
        activityType = CountedSettings.class;
        try {
            for (String[] row : expected) for (int k = 0; k < 3; k++) {
                final int count = new int[]{1, 2, 5}[k];
                beforeEach = () -> { try { final var f = new crypto.crab.app.purl.i2p.NamingCountFixture(count); f.observeList(); CountedSettings.owner = f.session; }
                        catch (Exception failure) { throw new AssertionError(failure); } };
                final int expectedIndex = k + 1;
                matrix("actual-settings-names-count-renders", new String[]{row[0]}, new int[]{k == 2 ? 2 : 0}, (name, screen, w, h, p) -> {
                    final TextView summary = screen.findViewById(R.id.i2p_names_summary);
                    assertEquals(name, View.VISIBLE, summary.getVisibility());
                    assertEquals(name, row[expectedIndex], summary.getText().toString());
                });
            }
        } finally { activityType = SettingsActivity.class; beforeEach = null; CountedSettings.owner = null; }
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------------

    private static void settleCapture(SettingsActivity screen) throws Exception {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (!crypto.crab.app.purl.utils.ScreenCapturePolicy.isPending()) return;
            Thread.sleep(5);
        }
        fail("The real screen-capture save did not settle");
    }
    private static void settleLeftover() throws Exception {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (!crypto.crab.app.purl.utils.ScreenCapturePolicy.isPending()) return;
            Thread.sleep(5);
        }
    }
}
