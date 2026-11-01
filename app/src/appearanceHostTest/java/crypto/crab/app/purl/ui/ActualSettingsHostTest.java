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
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;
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
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

/**
 * The Settings screen through the REAL {@link SettingsActivity}: its production onCreate, layouts, Details toggles, language rows,
 * appearance segments, screen-capture policy and entry commands. Nothing is faked: switch changes go through the production
 * {@link SharedPreferencesUtils} owners (a real file under the host files directory), the screen-capture save runs on the production
 * writer thread and its failure is a real filesystem refusal, and the destination Activities are only observed as started Intents.
 * Host pixels do not prove device behaviour, system insets, TalkBack or Android's real process recreation.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualSettingsHostTest {
    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide", "wide-font200"};
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final Appearance.Mode[] MODES = {Appearance.Mode.LIGHT, Appearance.Mode.DARK};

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

    private interface Scene { void check(String name, SettingsActivity screen, int profile) throws Exception; }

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
                        scene.check(name, screen, p);
                        layOut(screen, w, h);
                        draw(new File(dir, name + ".png"), screen, w, h);
                        // The same screen, every pixel of its scrolled content, for the global bound checks and the picture.
                        final int full = fullHeight(screen, w);
                        layOut(screen, w, full);
                        assertWindow(name + " (full content)", screen, w, full);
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
    /** Window height that shows the scroll content whole: everything above/below the ScrollView plus its natural content height. */
    private static int fullHeight(SettingsActivity screen, int w) {
        layOut(screen, w, 40000);
        final View root = content(screen);
        int chrome = 0;
        for (View scroll : scrolls(root)) {
            final View child = ((ScrollView) scroll).getChildAt(0);
            child.measure(View.MeasureSpec.makeMeasureSpec(child.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            chrome = Math.max(chrome, inWindow(scroll).top + child.getMeasuredHeight());
        }
        return chrome + 4;
    }
    private static List<View> all(SettingsActivity screen) { final List<View> out = new ArrayList<>(); collect(content(screen), out); return out; }
    private static List<View> scrolls(View root) {
        final List<View> all = new ArrayList<>(); collect(root, all);
        all.removeIf(view -> !(view instanceof ScrollView));
        return all;
    }

    // ---- global invariants -----------------------------------------------------------------------------------------------

    private static Rect inWindow(View view) {
        final int[] at = new int[2]; view.getLocationInWindow(at);
        return new Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
    }
    private static void collect(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
    }
    private static boolean shown(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null;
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
        final List<View> subtree = new ArrayList<>(); collect(view, subtree);
        for (View v : subtree) if (v instanceof TextView t && shown(t) && t.getText().length() > 0) all.append(t.getText()).append(' ');
        return all.toString().trim();
    }

    /** Every visible view wholly inside the window, text complete and unclipped, labels never broken mid-word, targets >= 48dp and named. */
    private static void assertWindow(String name, SettingsActivity screen, int w, int h) {
        final View root = content(screen);
        final Rect window = new Rect(0, 0, w, h);
        final List<View> all = new ArrayList<>(); collect(root, all);
        for (View view : all) {
            if (!shown(view)) continue;
            assertFalse(name + ": Settings has no Material text field", view instanceof TextInputLayout);
            final Rect box = inWindow(view);
            final String where = name + ": " + describe(view);
            assertTrue(where + " inside the window horizontally " + box + " / " + window, box.left >= -1 && box.right <= w + 1);
            assertTrue(where + " inside the full-content window vertically " + box + " / " + window, box.top >= -1 && box.bottom <= h + 1);
            if (view instanceof TextView text && text.getText().length() > 0) assertText(where, text);
            if (view instanceof MaterialButton button && button.getText().length() > 0) assertNoMidWordBreak(where, button);
            else if (view instanceof TextView any && any.getLayout() != null && any.getText().length() > 0
                    && any.getHyphenationFrequency() == Layout.HYPHENATION_FREQUENCY_NONE) assertNoMidWordBreak(where + " (text without hyphenation)", any);
            if (view.isClickable() && view.isFocusable() && view.getImportantForAccessibility() != View.IMPORTANT_FOR_ACCESSIBILITY_NO) {
                assertTrue(where + " is a >=48dp target (" + view.getWidth() + "x" + view.getHeight() + ")",
                        view.getWidth() >= px(view, 48) - 1 && view.getHeight() >= px(view, 48) - 1);
                assertTrue(where + " has an accessible name", nameOf(view).length() > 0);
            }
        }
    }
    private static void assertText(String where, TextView text) {
        final String value = text.getText().toString();
        for (int i = 0; i < value.length(); ) {
            final int cp = value.codePointAt(i);
            if (!Character.isWhitespace(cp) && !Character.isISOControl(cp))
                assertTrue(where + " has a real glyph for U+" + Integer.toHexString(cp), text.getPaint().hasGlyph(new String(Character.toChars(cp))));
            i += Character.charCount(cp);
        }
        final Layout layout = text.getLayout();
        if (layout == null) return;
        for (int line = 0; line < layout.getLineCount(); line++) assertEquals(where + " is not ellipsized (view " + text.getWidth() + "x" + text.getHeight() + ", lines " + layout.getLineCount() + ", maxLines " + text.getMaxLines() + ", parent " + (text.getParent() instanceof android.widget.LinearLayout g ? g.getOrientation() + "/" + g.getWidth() : "?") + ")", 0, layout.getEllipsisCount(line));
        assertTrue(where + " is not clipped vertically (text layout " + layout.getHeight() + " + compound " + text.getCompoundPaddingTop() + "/" + text.getCompoundPaddingBottom() + " > view " + text.getHeight() + ", lines " + layout.getLineCount() + ", view width " + text.getWidth() + ", paddings " + text.getPaddingLeft() + "/" + text.getPaddingRight() + ", textWidth " + text.getPaint().measureText(text.getText().toString()) + ", len " + text.getText().length() + ", maxLines " + text.getMaxLines() + ")",
                layout.getHeight() + text.getCompoundPaddingTop() + text.getCompoundPaddingBottom() <= text.getHeight() + 2);
    }
    private static void assertNoMidWordBreak(String where, TextView button) {
        final Layout layout = button.getLayout();
        if (layout == null) return;
        final CharSequence value = layout.getText();
        for (int line = 0; line + 1 < layout.getLineCount(); line++) {
            final int end = layout.getLineEnd(line);
            if (end <= 0 || end >= value.length()) continue;
            assertFalse(where + ": line " + (line + 1) + " breaks inside a word", Character.isLetter(value.charAt(end - 1)) && Character.isLetter(value.charAt(end)));
        }
    }

    // ---- scenes ----------------------------------------------------------------------------------------------------------

    private static final String[] STATE_LOCALES = {"en", "ru"};
    private static final int[] STATE_PROFILES = {1, 2};

    @Test public void readingColumnsFollowTheAvailablePaneAndKeepControls() throws Exception {
        final File directory = output("responsive-settings-renders");
        for (String locale : LOCALES) for (int scale : new int[]{1,2}) for (var skin : Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers(locale + "-w900dp-h600dp-land-notnight-xhdpi"); RuntimeEnvironment.setFontScale(scale);
            SharedPreferencesUtils.setAppLanguage(application, locale);
            SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin)); resetScreenCaptureStatics();
            final var controller=Robolectric.buildActivity(SettingsActivity.class,new Intent(application,SettingsActivity.class)).setup();
            try {
                SettingsActivity screen=controller.get(); float d=screen.getResources().getDisplayMetrics().density;
                View switchBefore=screen.findViewById(R.id.tor_switch), languageBefore=screen.findViewById(R.id.russian_radio);
                for(int width:new int[]{900,600,900}) {
                    for(int pass=0;pass<3;pass++)layOut(screen,Math.round(width*d),Math.round(600*d));
                    android.widget.LinearLayout columns=screen.findViewById(R.id.responsive_settings_columns);
                    if(scale==2)assertEquals("large text gets a reading column",android.widget.LinearLayout.VERTICAL,columns.getOrientation());
                    if(scale==1 && width==900)assertEquals("roomy normal text restores original two columns",android.widget.LinearLayout.HORIZONTAL,columns.getOrientation());
                    assertSame(switchBefore,screen.findViewById(R.id.tor_switch)); assertSame(languageBefore,screen.findViewById(R.id.russian_radio));
                    if(locale.equals("ru"))draw(new File(directory,skin+"-"+width+"-"+scale+".png"),screen,Math.round(width*d),Math.round(600*d));
                }
            }finally{controller.pause().stop().destroy();}
        }
    }

    @Test public void everyElementOfTheRealScreenIsWholeInBothSkinsAndModes() throws Exception {
        matrix("actual-settings-renders", LOCALES, new int[]{0, 1, 2, 3, 4}, (name, screen, p) -> {
            assertTrue(name + ": language rows exist", shown(screen.findViewById(R.id.english)) && shown(screen.findViewById(R.id.russian)));
            assertEquals(name + ": exactly one language row is selected", 1, selectedLanguageRows(screen));
            assertEquals(name + ": no screen-capture status when nothing is wrong", View.GONE, screen.findViewById(R.id.screen_capture_status).getVisibility());
            assertEquals(name + ": a cold process shows the neutral names summary, never a count", screen.getString(R.string.settings_names_summary), ((TextView) screen.findViewById(R.id.i2p_names_summary)).getText().toString());
            if (AppearanceActivity.isZorro(screen)) { // E's own wording: Paper/Night with accessible names that contain the visible label; language names with a gloss
                for (int[] pair : new int[][]{{R.id.mode_light, R.string.appearance_zorro_light_short, R.string.appearance_zorro_light}, {R.id.mode_dark, R.string.appearance_zorro_dark_short, R.string.appearance_zorro_dark}}) {
                    final var button = (TextView) screen.findViewById(pair[0]);
                    assertEquals(name, screen.getString(pair[1]), button.getText().toString());
                    assertEquals(name, screen.getString(pair[2]), button.getContentDescription().toString());
                    assertTrue(name + ": accessible name contains the visible label", button.getContentDescription().toString().contains(button.getText().toString()));
                }
                assertEquals(name, screen.getString(R.string.language_zorro_en), ((TextView) screen.findViewById(R.id.english_radio)).getText().toString());
            }
        });
    }

    @Test public void clearDetailsExpandEveryOriginalDescriptionAndCollapseAgain() throws Exception {
        matrix("actual-settings-details-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, p) -> {
            if (AppearanceActivity.isZorro(screen)) { // Zorro draws the complete wording always; there is no Details control to press
                assertNull(name, screen.findViewById(R.id.tor_switch_more));
                assertNull(name, screen.findViewById(R.id.tor_switch_text));
                assertTrue(name + ": full Tor wording shown", shown(screen.findViewById(R.id.tor_switch_full)));
                return;
            }
            // text block (the disclosure), full, short, visible label
            final int[][] pairs = {{R.id.tor_switch_text, R.id.tor_switch_full, R.id.tor_switch_short, R.id.tor_switch_more}, {R.id.js_switch_text, R.id.js_switch_full, R.id.js_switch_short, R.id.js_switch_more},
                    {R.id.safe_browsing_switch_text, R.id.safe_browsing_switch_full, R.id.safe_browsing_switch_short, R.id.safe_browsing_switch_more}};
            for (int[] pair : pairs) {
                final View toggle = screen.findViewById(pair[0]);
                final TextView label = screen.findViewById(pair[3]);
                assertEquals(name, screen.getString(R.string.settings_details), label.getText().toString());
                assertFalse(name, shown(screen.findViewById(pair[1])));
                assertTrue(name + ": the short line is shown while collapsed", shown(screen.findViewById(pair[2])));
                toggle.performClick();
                assertTrue(name + ": expanded", shown(screen.findViewById(pair[1])));
                assertFalse(name + ": the short line is replaced by the complete wording that carries its caveat", shown(screen.findViewById(pair[2])));
                assertEquals(name, screen.getString(R.string.settings_hide_details), label.getText().toString());
            }
            final TextView tor = screen.findViewById(R.id.tor_switch_full);
            assertEquals(name + ": exact legacy Tor wording", screen.getString(R.string.enable_tor_description), tor.getText().toString());
            assertEquals(name + ": exact legacy Tor wording is the whole Tor text", screen.getString(R.string.enable_tor_description), tor.getText().toString());
            screen.findViewById(R.id.js_switch_text).performClick();
            assertFalse(name + ": collapsed again", shown(screen.findViewById(R.id.js_switch_full)));
            assertTrue(name + ": the short line is back", shown(screen.findViewById(R.id.js_switch_short)));
        });
    }

    @Test public void screenCaptureLimitsBoxHoldsTheCompleteWordingOnceAndEveryModeNameContainsItsLabel() throws Exception {
        matrix("actual-settings-limits-renders", LOCALES, new int[]{0, 1, 2}, (name, screen, p) -> {
            final TextView description = screen.findViewById(R.id.screen_capture_description);
            assertTrue(name + ": the complete screen-capture wording is visible beside its switch", shown(description));
            assertEquals(name, screen.getString(R.string.screen_capture_description), description.getText().toString());
            int sameSentence = 0;
            for (View v : all(screen)) if (v instanceof TextView t && shown(t) && t.getText().toString().startsWith(description.getText().toString().substring(0, 12))) sameSentence++;
            assertEquals(name + ": that wording appears once, not again as a short line", 1, sameSentence);
            if (!AppearanceActivity.isZorro(screen)) {
                final ViewGroup row = (ViewGroup) screen.findViewById(R.id.screen_capture_switch).getParent();
                int texts = 0;
                for (int i = 0; i < row.getChildCount(); i++) if (row.getChildAt(i) instanceof android.widget.LinearLayout column)
                    for (int k = 0; k < column.getChildCount(); k++) if (column.getChildAt(k) instanceof TextView) texts++;
                assertEquals(name + ": the Clear capture row has its title only; the Limits box carries the wording", 1, texts);
            }
            for (int[] pair : new int[][]{{R.id.mode_system, R.string.settings_mode_system_named}, {R.id.mode_light, R.string.settings_mode_light_named}, {R.id.mode_dark, R.string.settings_mode_dark_named}}) {
                final var button = (TextView) screen.findViewById(pair[0]);
                final String named = AppearanceActivity.isZorro(screen) && pair[0] != R.id.mode_system
                        ? screen.getString(pair[0] == R.id.mode_light ? R.string.appearance_zorro_light : R.string.appearance_zorro_dark) : screen.getString(pair[1]);
                assertEquals(name, named, button.getContentDescription().toString());
                assertTrue(name + ": '" + named + "' starts with the visible '" + button.getText() + "'", named.startsWith(button.getText().toString()));
            }
        });
    }

    @Test public void screenCaptureSavingStateIsShownWhileTheRealWriteIsPending() throws Exception {
        matrix("actual-settings-capture-pending-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, p) -> {
            final SwitchLike toggle = new SwitchLike(screen.findViewById(R.id.screen_capture_switch));
            assertTrue(name + ": starts on (default)", toggle.view.isChecked());
            toggle.view.performClick(); // production listener -> ScreenCapturePolicy.requestChange (real writer thread, completion queued on main)
            assertTrue(name, crypto.crab.app.purl.utils.ScreenCapturePolicy.isPending());
            assertFalse(name + ": switch disabled while saving", toggle.view.isEnabled());
            assertEquals(name, View.VISIBLE, screen.findViewById(R.id.screen_capture_status).getVisibility());
            assertEquals(name, screen.getString(R.string.screen_capture_saving), ((TextView) screen.findViewById(R.id.screen_capture_status)).getText().toString());
            settleCapture(screen);
            assertFalse(name + ": the accepted write turned protection off", SharedPreferencesUtils.isAppProtectScreenContent(application));
            assertEquals(name, View.GONE, screen.findViewById(R.id.screen_capture_status).getVisibility());
            assertTrue(name + ": enabled again after completion", toggle.view.isEnabled());
            toggle.view.performClick();
            settleCapture(screen);
            assertTrue(name + ": and back on", SharedPreferencesUtils.isAppProtectScreenContent(application));
            toggle.view.performClick(); // leave it pending for the picture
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
            matrix("actual-settings-capture-failed-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, p) -> {
                final var toggle = (CompoundButton) screen.findViewById(R.id.screen_capture_switch);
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
            matrix("actual-settings-capture-unreadable-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, p) -> {
                assertTrue(name + ": an unreadable record leaves protection on", ((CompoundButton) screen.findViewById(R.id.screen_capture_switch)).isChecked());
                assertEquals(name, screen.getString(R.string.screen_capture_load_failed), ((TextView) screen.findViewById(R.id.screen_capture_status)).getText().toString());
            });
        } finally { beforeEach = null; record.delete(); }
    }

    @Test public void appearanceFailureStatusIsShownAndSwitchesStayAvailable() throws Exception {
        matrix("actual-settings-appearance-failed-renders", STATE_LOCALES, STATE_PROFILES, (name, screen, p) -> {
            // A real filesystem refusal for the appearance owner, present only while this one save runs.
            final File pending = new File(application.getFilesDir(), "appearance-v1.pending");
            assertTrue(pending.mkdir()); assertTrue(new File(pending, "blocker").createNewFile());
            try {
                screen.findViewById(AppearanceActivity.isZorro(screen) ? R.id.skin_clear : R.id.skin_zorro).performClick();
                Shadows.shadowOf(Looper.getMainLooper()).idle(); // the save request is queued out of the group's callback; this starts it
                final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (System.nanoTime() < deadline && !screen.findViewById(R.id.mode_light).isEnabled()) { Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5); }
            } finally { new File(pending, "blocker").delete(); pending.delete(); }
            assertEquals(name, screen.getString(R.string.appearance_failed), ((TextView) screen.findViewById(R.id.appearance_status)).getText().toString());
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
                final String expected = state == 0 ? application.getString(R.string.sharing_official) : state == 1 ? application.getString(R.string.sharing_custom) : neutral;
                while (System.nanoTime() < deadline && !expected.contentEquals(summary.getText())) { Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5); }
                assertEquals("sharing state " + state, expected, summary.getText().toString());
            } finally { owner.pause().stop().destroy(); record.delete(); }
        }
    }

    @Test public void everyCommandReachesItsExistingOwner() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT)));
            final var owner = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                final var screen = owner.get();
                // The three preference switches write the production preference owners.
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
                // Entries start exactly the existing destinations and nothing else.
                final Object[][] entries = {{R.id.guide, UserGuideActivity.class}, {R.id.about, AboutActivity.class},
                        {R.id.sharing_servers_open, SharingServersActivity.class}, {R.id.i2p_names_open, I2pNamesActivity.class}};
                for (Object[] entry : entries) {
                    final View row = screen.findViewById((Integer) entry[0]);
                    assertTrue(skin + ": row is pressable", row.isClickable() && row.isEnabled());
                    row.performClick();
                    final Intent started = Shadows.shadowOf(screen).getNextStartedActivity();
                    assertNotNull(skin + " " + entry[1], started);
                    assertEquals(((Class<?>) entry[1]).getName(), started.getComponent().getClassName());
                    assertNull(Shadows.shadowOf(screen).getNextStartedActivity());
                }
                // Language: stored, then the screen restarts itself once with the reload marker.
                final Object[][] languages = {{R.id.czech, "cs"}, {R.id.spanish, "es"}, {R.id.russian, "ru"}, {R.id.english, "en"}};
                for (Object[] language : languages) {
                    final var again = Robolectric.buildActivity(SettingsActivity.class).setup();
                    try {
                        final var current = again.get();
                        current.findViewById((Integer) language[0]).performClick();
                        assertEquals(language[1], SharedPreferencesUtils.getAppLanguage(application));
                        final Intent restart = Shadows.shadowOf(current).getNextStartedActivity();
                        assertEquals(SettingsActivity.class.getName(), restart.getComponent().getClassName());
                        assertTrue(restart.getBooleanExtra("reloadLocale", false));
                        assertTrue(current.isFinishing());
                    } finally { again.pause().stop().destroy(); }
                }
                // Back and Exit.
                screen.findViewById(R.id.back_arrow).performClick();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                assertTrue(skin + ": Back finishes the screen", screen.isFinishing());
            } finally { owner.pause().stop().destroy(); }
            final var exit = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                exit.get().findViewById(R.id.exit).performClick();
                assertTrue(skin + ": Exit closes the task's screens", exit.get().isFinishing());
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
            final String neutral = screen.getString(R.string.settings_names_summary);
            assertEquals("cold process: unknown, not zero", neutral, summary.getText().toString());
            // The names list is opened: an Editor is in flight, so the count stays withheld.
            final var editor = fixture.session.tryOpen(); fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(neutral, summary.getText().toString());
            editor.close(); fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("the observed accepted list is shown without any resume", "2 names, stored on this phone", summary.getText().toString());
            assertEquals(2, fixture.storedEntries()); assertEquals(0, fixture.writes());
            // An accepted change withholds it at once and shows the new committed list afterwards; the old count is never replayed.
            final var edit = fixture.previewAdd(3); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(neutral, summary.getText().toString());
            fixture.accept(edit); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(neutral, summary.getText().toString());
            fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("3 names, stored on this phone", summary.getText().toString());
            assertEquals(1, fixture.writes());
            // Opening the list again must still be possible: Settings never held the Editor; the count is withheld while it is open.
            final var again = fixture.session.tryOpen(); assertNotNull(again); fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(neutral, summary.getText().toString());
            // Leaving Settings stops observing: the list closing later cannot reach the stopped screen (its text stays as left).
            owner.pause().stop();
            again.close(); fixture.runJobs(); Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(neutral, summary.getText().toString());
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
            assertEquals(application.getString(R.string.settings_names_summary), ((TextView) owner.get().findViewById(R.id.i2p_names_summary)).getText().toString());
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
                matrix("actual-settings-names-count-renders", new String[]{row[0]}, new int[]{k == 2 ? 2 : 0}, (name, screen, p) -> {
                    assertEquals(name, row[expectedIndex], ((TextView) screen.findViewById(R.id.i2p_names_summary)).getText().toString());
                });
            }
        } finally { activityType = SettingsActivity.class; beforeEach = null; CountedSettings.owner = null; }
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------------

    private static final class SwitchLike { final CompoundButton view; SwitchLike(View v) { view = (CompoundButton) v; } }

    private static int selectedLanguageRows(SettingsActivity screen) {
        int count = 0;
        for (int id : new int[]{R.id.english, R.id.czech, R.id.spanish, R.id.russian}) if (screen.findViewById(id).isSelected()) count++;
        return count;
    }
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
