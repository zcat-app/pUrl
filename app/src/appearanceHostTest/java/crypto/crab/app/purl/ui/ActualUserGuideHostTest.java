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
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.LinearLayout;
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
import java.util.Map;
import static org.junit.Assert.*;

/**
 * The User Guide through the REAL {@link UserGuideActivity}: its production onCreate, shell layouts, page inflation, pager commands
 * (Next/Back/Done/back arrow/rail Settings), dots, position announcements and the legacy topics kept as "More detail". The guide has no
 * inputs, storage or network authority; the test checks that too (no Intent started by paging, no preference written). Host pixels do not
 * prove device behaviour, system insets, TalkBack or Android's real process recreation.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualUserGuideHostTest {
    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide", "wide-font200"};
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final Appearance.Mode[] MODES = {Appearance.Mode.LIGHT, Appearance.Mode.DARK};
    /** The Zorro guide has four pages; the Clear guide has the three of its design (saving, the library and live sharing share one page). */
    private static int pagesOf(Appearance.Skin skin) { return skin == Appearance.Skin.CLEAR ? 3 : 4; }
    private static int totalOf(UserGuideActivity screen) { return AppearanceActivity.isZorro(screen) ? 4 : 3; }
    /** Guide strings added in cycle 2 are looked up by name so that a build without them fails by assertion, not by compilation. */
    private static int rid(String name) {
        final int id = RuntimeEnvironment.getApplication().getResources().getIdentifier(name, "string", RuntimeEnvironment.getApplication().getPackageName());
        assertNotEquals("string resource " + name + " exists", 0, id);
        return id;
    }

    private Application application;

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

    private interface Scene { void check(String name, UserGuideActivity screen, int page, int profile, String locale) throws Exception; }

    private static File output(String leaf) {
        final File dir = new File("build/" + leaf);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        return dir;
    }

    /** Every page of the real guide, reached with the production Next button, across the given locales/profiles/skins/modes. */
    private void matrix(String leaf, String[] locales, int[] profiles, boolean drawAll, Scene scene) throws Exception {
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
                    final var controller = Robolectric.buildActivity(UserGuideActivity.class, new Intent(application, UserGuideActivity.class));
                    controller.setup();
                    try {
                        final UserGuideActivity screen = controller.get();
                        final float density = screen.getResources().getDisplayMetrics().density;
                        final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                        for (int page = 0; page < pagesOf(skin); page++) {
                            if (page > 0) screen.findViewById(R.id.next).performClick(); // the production pager command
                            final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + PROFILE_NAMES[p] + "-page" + (page + 1);
                            layOut(screen, w, h);
                            scene.check(name, screen, page, p, locale);
                            final boolean draw = drawAll || (locale.equals("en") && p != 4) || (locale.equals("ru") && (p == 2 || p == 4)) || (p == 2 && !locale.equals("en"));
                            if (draw) { layOut(screen, w, h); draw(new File(dir, name + ".png"), screen, w, h); }
                            final int full = fullHeight(screen, w);
                            layOut(screen, w, full);
                            assertWindow(name + " (full content)", screen, w, full);
                            if (draw && (page == 0 || page == 1)) draw(new File(dir, name + "-full.png"), screen, w, full);
                        }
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
    /** Window height that shows the scroll content whole: the header above the ScrollView, its natural content, and the dock below it. */
    private static int fullHeight(UserGuideActivity screen, int w) {
        layOut(screen, w, 40000);
        final ScrollView scroll = screen.findViewById(R.id.scroll_view);
        final View child = scroll.getChildAt(0);
        child.measure(View.MeasureSpec.makeMeasureSpec(child.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int below = 40000 - inWindow(scroll).bottom;
        return inWindow(scroll).top + child.getMeasuredHeight() + below + 4;
    }
    private static List<View> all(UserGuideActivity screen) { final List<View> out = new ArrayList<>(); collect(content(screen), out); return out; }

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
    private static List<String> shownTexts(UserGuideActivity screen) {
        final List<String> out = new ArrayList<>();
        for (View view : all(screen)) if (view instanceof TextView t && shown(t)) out.add(t.getText().toString());
        return out;
    }

    /** Every visible view wholly inside the window, text complete and unclipped, labels never broken mid-word, targets >= 48dp and named. */
    private static void assertWindow(String name, UserGuideActivity screen, int w, int h) {
        final Rect window = new Rect(0, 0, w, h);
        for (View view : all(screen)) {
            if (!shown(view)) continue;
            assertFalse(name + ": the guide has no Material text field", view instanceof TextInputLayout);
            final Rect box = inWindow(view);
            final String where = name + ": " + describe(view);
            assertTrue(where + " inside the window horizontally " + box + " / " + window, box.left >= -1 && box.right <= w + 1);
            assertTrue(where + " inside the full-content window vertically " + box + " / " + window, box.top >= -1 && box.bottom <= h + 1);
            if(view.getParent() instanceof ResponsiveIllustrationRow row) {
                assertTrue(where+" inside its illustration row horizontally: "+view.getLeft()+".."+view.getRight()+" / "+row.getWidth(),view.getLeft()>=row.getPaddingLeft() && view.getRight()<=row.getWidth()-row.getPaddingRight());
            }
            if (view instanceof TextView text && text.getText().length() > 0) assertText(where, text);
            if (view instanceof MaterialButton button && button.getText().length() > 0) assertNoMidWordBreak(where, button);
            else if (view instanceof TextView any && any.getLayout() != null && any.getText().length() > 0) {
                // Hyphenation is applied only where a word is wider than its column; every other text keeps whole words.
                final boolean needs = any.getWidth() > 0 && longestWord(any) > any.getWidth() - any.getCompoundPaddingLeft() - any.getCompoundPaddingRight();
                if (needs) assertNotEquals(where + " has a word wider than its column and must hyphenate", Layout.HYPHENATION_FREQUENCY_NONE, any.getHyphenationFrequency());
                else {
                    assertEquals(where + " is not hyphenated although every word fits its column", Layout.HYPHENATION_FREQUENCY_NONE, any.getHyphenationFrequency());
                    assertNoMidWordBreak(where + " (text without hyphenation)", any);
                }
            }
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
            // zero-width break points in the example URL are format characters, not glyphs
            if (!Character.isWhitespace(cp) && !Character.isISOControl(cp) && Character.getType(cp) != Character.FORMAT)
                assertTrue(where + " has a real glyph for U+" + Integer.toHexString(cp), text.getPaint().hasGlyph(new String(Character.toChars(cp))));
            i += Character.charCount(cp);
        }
        final Layout layout = text.getLayout();
        if (layout == null) return;
        for (int line = 0; line < layout.getLineCount(); line++) assertEquals(where + " is not ellipsized (view " + text.getWidth() + "x" + text.getHeight() + ", lines " + layout.getLineCount() + ", maxLines " + text.getMaxLines() + ")", 0, layout.getEllipsisCount(line));
        assertTrue(where + " is not clipped vertically (text layout " + layout.getHeight() + " + compound " + text.getCompoundPaddingTop() + "/" + text.getCompoundPaddingBottom() + " > view " + text.getHeight() + ", lines " + layout.getLineCount() + ", view width " + text.getWidth() + ")",
                layout.getHeight() + text.getCompoundPaddingTop() + text.getCompoundPaddingBottom() <= text.getHeight() + 2);
    }
    private static float longestWord(TextView text) {
        float longest = 0;
        for (String word : text.getText().toString().split("[\\s\\u200B]+")) longest = Math.max(longest, text.getPaint().measureText(word));
        return longest;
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


    // ---- expected content ------------------------------------------------------------------------------------------------

    /** Legacy topics whose wording still describes today's screens. The Tor and Detail/Preview wording is Guide-owned (see {@link #LEGACY_REWRITTEN}). */
    private static final int[] LEGACY_START = {R.string.how_to_use, R.string.how_to_use_description, R.string.context_menu, R.string.context_menu_description,
            R.string.share_button, R.string.share_button_description, R.string.manual_entry, R.string.manual_entry_description,
            R.string.adjustment, R.string.adjustment_description, R.string.guide_clean_edit_title, R.string.adjustment_preview,
            R.string.adjustment_share, R.string.adjustment_share_description};
    private static final String[] LEGACY_REWRITTEN = {"guide_adjustment_tor_title", "guide_adjustment_tor_description",
            "guide_adjustment_preview_description", "guide_legacy_note"};
    /** Original strings that described controls the current skins no longer have (red/green, top-right edit button, TOR switch). */
    private static final int[] LEGACY_STALE = {R.string.adjustment_tor, R.string.adjustment_tor_description, R.string.adjustment_detail_description, R.string.adjustment_preview_description};
    private static final int[] LEGACY_TITLES = {R.string.how_to_use, R.string.context_menu, R.string.share_button, R.string.manual_entry,
            R.string.adjustment, R.string.guide_clean_edit_title, R.string.adjustment_preview, R.string.adjustment_share, R.string.dictionary, R.string.guide_dict_params};
    private static final int[] LEGACY_DICTIONARY = {R.string.dictionary, R.string.dictionary_description, R.string.guide_dict_tor_intro, R.string.guide_dict_tor_scope,
            R.string.url, R.string.url_2, R.string.url_parameters, R.string.url_parameters_2, R.string.guide_dict_params};
    private static final java.util.regex.Pattern OVERCLAIM_OR_STALE = java.util.regex.Pattern.compile(
            "(?i)all traffic|todo el tr[aá]fico|ve[šs]ker[ýy] provoz|весь трафик|red color|top right corner|TOR switch|p[řr]ep[ií]na[čc] TOR|interruptor TOR|conmutador TOR|переключател[ья] TOR");
    private static final int[][] E_STEPS = {
            {R.string.guide_e1_s1_t, R.string.guide_e1_s1_d, R.string.guide_e1_s2_t, R.string.guide_e1_s2_d, R.string.guide_e1_s3_t, R.string.guide_e1_s3_d, R.string.guide_e1_s4_t, R.string.guide_e1_s4_d},
            {R.string.guide_e2_s1_t, R.string.guide_e2_s1_d, R.string.guide_e2_s2_t, R.string.guide_e2_s2_d, R.string.guide_e2_s3_t, R.string.guide_e2_s3_d, R.string.guide_e2_s4_t, R.string.guide_e2_s4_d},
            {R.string.guide_e3_s1_t, R.string.guide_e3_s1_d, R.string.guide_e3_s2_t, R.string.guide_e3_s2_d, R.string.guide_e3_s3_t, R.string.guide_e3_s3_d, R.string.guide_e3_s4_t, R.string.guide_e3_s4_d},
            {R.string.guide_e4_s1_t, R.string.guide_e4_s1_d, R.string.guide_e4_s2_t, R.string.guide_e4_s2_d, R.string.guide_e4_s3_t, R.string.guide_e4_s3_d, R.string.guide_e4_s4_t, R.string.guide_e4_s4_d}};
    private static final int[] INTROS = {R.string.guide_e1_intro, R.string.guide_e2_intro, R.string.guide_e3_intro, R.string.guide_e4_intro};
    private static final int[] ZORRO_NAMES = {R.string.guide_page_name_1, R.string.guide_page_name_2, R.string.guide_page_name_3, R.string.guide_page_name_4};
    private static final int[] ZORRO_TOPICS = {0, R.string.guide_next_topic_2, R.string.guide_next_topic_3, R.string.guide_next_topic_4};
    private static int[] namesOf(UserGuideActivity screen) {
        return AppearanceActivity.isZorro(screen) ? ZORRO_NAMES : new int[]{R.string.guide_page_name_1, R.string.guide_page_name_2, rid("guide_page_name_b3")};
    }
    private static int[] topicsOf(UserGuideActivity screen) {
        return AppearanceActivity.isZorro(screen) ? ZORRO_TOPICS : new int[]{0, R.string.guide_next_topic_2, rid("guide_next_topic_b3")};
    }

    private static final Map<Integer, int[]> INSTRUCTION_CAPTIONS = Map.ofEntries(
            Map.entry(R.string.guide_b1_s2_d, new int[]{R.string.design_undo_short}),
            Map.entry(R.string.guide_e1_s3_d, new int[]{R.string.design_undo_short}),
            Map.entry(R.string.guide_adjustment_detail_description,
                    new int[]{R.string.design_undo_short, R.string.clean_reset_short, R.string.clean_original}),
            Map.entry(R.string.guide_zorro_detail_description,
                    new int[]{R.string.design_undo_short, R.string.clean_reset_short, R.string.clean_original}),
            Map.entry(R.string.guide_e2_s1_d, new int[]{R.string.appearance_visit, R.string.design_route_direct_short,
                    R.string.archive_route_tor, R.string.nym_route_name}),
            Map.entry(R.string.guide_e2_s4_d, new int[]{R.string.tor_javascript_choose_off}),
            Map.entry(R.string.guide_names_d,
                    new int[]{R.string.appearance_visit, R.string.visit_more, R.string.i2p_names_title, R.string.purl_settings}),
            Map.entry(R.string.guide_archive_d, new int[]{R.string.appearance_visit, R.string.visit_more, R.string.design_offline_page}),
            Map.entry(R.string.guide_saved_d, new int[]{R.string.appearance_saved, R.string.saved_ui_topics, R.string.saved_ui_transfer}),
            Map.entry(R.string.guide_e4_s1_d, new int[]{R.string.live_send, R.string.live_receive}));

    private static String expectedCopy(UserGuideActivity screen, int id) {
        final int[] labels = INSTRUCTION_CAPTIONS.get(id);
        if (labels == null) return screen.getString(id);
        final CharSequence[] values = new CharSequence[labels.length];
        for (int i = 0; i < labels.length; i++) values[i] = screen.getString(labels[i]).trim();
        return android.text.TextUtils.expandTemplate(screen.getText(id), values).toString();
    }

    private static void assertInstructionsNameActions(UserGuideActivity screen, int bodyId, int... labels) {
        final TextView body = screen.findViewById(bodyId);
        assertNotNull(body);
        final String text = body.getText().toString();
        int index = 0;
        for (int resId : labels) {
            final String label = screen.getString(resId).trim();
            final int found = text.indexOf(label, index);
            assertTrue("Expected " + label + " in order in " + text, found >= index);
            index = found + label.length();
        }
    }
    private static void assertShows(String name, UserGuideActivity screen, int... resources) {
        final List<String> texts = shownTexts(screen);
        for (int id : resources) assertTrue(name + ": shows '" + expectedCopy(screen,id) + "'", texts.contains(expectedCopy(screen,id)));
    }
    private static void assertHidden(String name, UserGuideActivity screen, int... resources) {
        final List<String> texts = shownTexts(screen);
        for (int id : resources) assertFalse(name + ": no longer shows the outdated '" + screen.getString(id) + "'", texts.contains(screen.getString(id)));
    }
    private static List<TextView> shownTextViews(UserGuideActivity screen, String text) {
        final List<TextView> out = new ArrayList<>();
        for (View view : all(screen)) if (view instanceof TextView t && shown(t) && text.contentEquals(t.getText())) out.add(t);
        return out;
    }
    /** Where an icon really is drawn: the compound-drawable slot (start or end) MaterialButton paints it in. */
    private static String iconSide(MaterialButton button) {
        assertNotNull("button has an icon", button.getIcon());
        final var slots = button.getCompoundDrawablesRelative();
        final boolean leading = slots[0] == button.getIcon() && slots[2] == null;
        final boolean trailing = slots[2] == button.getIcon() && slots[0] == null;
        assertTrue("the icon occupies exactly one compound slot", leading ^ trailing);
        return leading ? "start" : "end";
    }

    // ---- scenes ----------------------------------------------------------------------------------------------------------

    @Test public void responsiveReadingAreaKeepsCommandsReachableWithoutShrinking() throws Exception {
        matrix("responsive-guide-renders", LOCALES, new int[]{0, 1, 2, 3, 4}, false, (name, screen, page, p, locale) -> {
            final ScrollView scroll = screen.findViewById(R.id.scroll_view);
            final View root = content(screen);
            assertTrue(name + ": at least half the viewport is available to reading", scroll.getHeight() >= root.getHeight() / 2);
            if(p==2 && AppearanceActivity.isZorro(screen) && page==3) {
                View intro=screen.findViewById(R.id.guide_live_intro);
                assertNotNull(name+": live intro must be bound",intro);
                assertEquals(name+": illustration moves above compact prose",LinearLayout.VERTICAL,((LinearLayout)intro).getOrientation());
            }
            final TextView next = screen.findViewById(R.id.next);
            assertEquals(screen.getString(page == totalOf(screen)-1 ? R.string.guide_done : R.string.guide_next_short), next.getText().toString());
            if(page < totalOf(screen)-1) assertNotNull(name + ": next topic is separate information",screen.findViewById(R.id.guide_next_topic));
            final float d = screen.getResources().getDisplayMetrics().density;
            assertTrue(name + ": command target retained", next.getHeight() >= 48 * d - 1);
            final int range = Math.max(0, scroll.getChildAt(0).getHeight() - scroll.getHeight());
            scroll.scrollTo(0, range);
            final Rect command = inWindow(next), window = inWindow(root);
            assertTrue(name + ": Next/Done remains wholly reachable", command.top >= window.top && command.bottom <= window.bottom + 1);
            scroll.scrollTo(0, 0);
        });
    }

    @Test public void everyPageOfTheRealGuideIsWholeAndCompleteInBothSkinsModesAndAllFourLocales() throws Exception {
        matrix("actual-guide-renders", LOCALES, new int[]{0, 1, 2, 3, 4}, false, (name, screen, page, p, locale) -> {
            final boolean zorro = AppearanceActivity.isZorro(screen);
            final int total = totalOf(screen);
            final int[] names = namesOf(screen), topics = topicsOf(screen);
            final TextView position = screen.findViewById(R.id.guide_page_position);
            assertEquals(name, zorro ? screen.getString(R.string.guide_page_position_named, page + 1, total, screen.getString(names[page]))
                    : screen.getString(R.string.guide_page_position, page + 1, total), position.getText().toString());
            assertEquals(name + ": position is a polite live region", View.ACCESSIBILITY_LIVE_REGION_POLITE, position.getAccessibilityLiveRegion());
            assertNotEquals(name + ": the position text is read", View.IMPORTANT_FOR_ACCESSIBILITY_NO, position.getImportantForAccessibility());
            assertTrue(name + ": the title is a heading", screen.findViewById(R.id.label).isAccessibilityHeading());
            assertEquals(name, screen.getString(zorro ? R.string.guide_title_short : R.string.purl_guide), ((TextView) screen.findViewById(R.id.label)).getText().toString());
            // dots: one per page of this skin, exactly the current one activated; they repeat the position text, so they are not read again
            final ViewGroup dots = screen.findViewById(R.id.guide_dots);
            assertEquals(name + ": one dot per page of this skin", total, dots.getChildCount());
            for (int i = 0; i < total; i++) assertEquals(name + ": dot " + i, i == page, dots.getChildAt(i).isActivated());
            assertTrue(name + ": dots are shown", shown(dots));
            assertEquals(name + ": decorative dots are not read twice", View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, dots.getImportantForAccessibility());
            assertNull(name + ": the dots carry no duplicate announcement", dots.getContentDescription());
            // dock
            final MaterialButton next = screen.findViewById(R.id.next), back = screen.findViewById(R.id.back);
            assertEquals(name, page == 0 ? View.GONE : View.VISIBLE, back.getVisibility());
            assertTrue(name + ": Next/Done is always present and enabled", shown(next) && next.isEnabled());
            if (page == total - 1) {
                assertEquals(name, screen.getString(R.string.guide_done), next.getText().toString());
                assertEquals(name, screen.getString(R.string.guide_done_cd), next.getContentDescription().toString());
                layOut(screen, screen.getResources().getDisplayMetrics().widthPixels, screen.getResources().getDisplayMetrics().heightPixels);
                if (zorro) assertEquals(name + ": the Zorro Done check leads, as in the original frame", "start", iconSide(next));
            } else if (zorro) {
                assertEquals(name, screen.getString(R.string.guide_next_short), next.getText().toString());
                assertEquals(name, screen.getString(R.string.guide_next_named, screen.getString(names[page + 1])), next.getContentDescription().toString());
                assertTrue(name + ": accessible name starts with the visible label", next.getContentDescription().toString().startsWith(next.getText().toString()));
                assertEquals(name + ": Next keeps its chevron trailing", "end", iconSide(next));
            } else {
                assertEquals(name, screen.getString(R.string.guide_next_short), next.getText().toString());
                assertNotNull(name + ": next topic retained outside button", screen.findViewById(R.id.guide_next_topic));
                assertEquals(name, screen.getString(R.string.guide_next_named, screen.getString(names[page + 1])), next.getContentDescription().toString());
            }
            if (page > 0) {
                // Clear's dock says "Previous" so that it is not confused with the top-bar Back arrow that closes the guide
                final String label = zorro ? screen.getString(R.string.back) : screen.getString(rid("guide_previous"));
                assertEquals(name, label, back.getText().toString());
                assertEquals(name, zorro ? screen.getString(R.string.guide_back_named, screen.getString(names[page - 1]))
                        : screen.getString(rid("guide_previous_named"), screen.getString(names[page - 1])), back.getContentDescription().toString());
                assertTrue(name, back.getContentDescription().toString().startsWith(back.getText().toString()));
                if (!zorro) assertNotEquals(name + ": dock Previous differs from the top-bar Back", screen.getString(R.string.back), back.getText().toString());
                assertEquals(name + ": the top-bar arrow is still the close command named Back", screen.getString(R.string.back), screen.findViewById(R.id.back_arrow).getContentDescription().toString());
            }
            // page copy: the design's own text plus every legacy topic
            if (zorro || page == 1) { assertShows(name, screen, INTROS[page]); assertShows(name, screen, E_STEPS[page]); }
            if(zorro) for(TextView intro:shownTextViews(screen,screen.getString(INTROS[page]))) {assertNotNull(name+": mascot speaks in a bubble",intro.getBackground());assertTrue(name+": intro can stack instead of narrowing prose",intro.getParent() instanceof ResponsiveIllustrationRow);}
            else if (page == 2) { // Clear: saving + library and live sharing share one page; every Zorro page-3 and page-4 statement is kept
                assertShows(name, screen, INTROS[2], INTROS[3]);
                assertShows(name, screen, E_STEPS[2]);
                assertShows(name, screen, E_STEPS[3]);
                assertShows(name, screen, R.string.guide_page_name_4);
                final List<TextView> live = shownTextViews(screen, screen.getString(R.string.guide_page_name_4));
                assertFalse(name + ": live sharing has its own heading", live.isEmpty());
                assertTrue(name + ": live sharing heading is an accessibility heading", live.get(0).isAccessibilityHeading());
            }
            if (!zorro) assertShows(name, screen, names[page]);
            if (page == 0) {
                if (!zorro) assertShows(name, screen, R.string.guide_b1_intro, R.string.guide_b1_before, R.string.guide_b1_after,
                        R.string.guide_b1_s1_t, R.string.guide_b1_s1_d, R.string.guide_b1_s2_t, R.string.guide_b1_s2_d, R.string.guide_b1_s3_t, R.string.guide_b1_s3_d);
                assertShows(name, screen, LEGACY_START);
                assertShows(name, screen, zorro ? R.string.guide_zorro_detail_description : R.string.guide_adjustment_detail_description);
                final View routeIllustration = screen.findViewById(R.id.guide_example_routes);
                final TextView nym = routeIllustration.findViewById(R.id.guide_route_example_nym);
                assertFalse(name + ": the illustrated Nym caption is inert", nym.isClickable() || nym.isFocusable());
                assertEquals(name, screen.getString(R.string.nym_route_name), nym.getText().toString());
                final String routeDescription = routeIllustration.getContentDescription().toString();
                assertFalse(name + ": the route announcement has no raw placeholders", routeDescription.contains("{"));
                for (int label : new int[]{R.string.archive_route_direct, R.string.archive_route_tor,
                        R.string.nym_route_name, R.string.design_route_i2p}) {
                    assertTrue(name + ": the illustration announces " + screen.getString(label),
                            routeDescription.contains(screen.getString(label).trim()));
                }
                for (String key : LEGACY_REWRITTEN) assertShows(name, screen, rid(key));
                assertHidden(name, screen, LEGACY_STALE);
                assertShows(name, screen, R.string.guide_more_detail);
                int screenshots = 0;
                for (View view : all(screen)) if (view instanceof ImageView image && shown(image) && image.getMaxHeight() == px(image, 360)) { screenshots++; assertTrue(name + ": screenshot has size", image.getWidth() > 0 && image.getHeight() > 0); }
                assertEquals(name + ": four Android-owned menu examples remain; app examples are native themed views", 4, screenshots);
                assertEquals(name + ": URL and parameter figures are labelled examples", 2,
                        shownTextViews(screen, screen.getString(R.string.guide_legacy_caption)).size());
                assertShows(name, screen, R.string.guide_route_caption);
                assertEquals(name + ": two system-menu groups explain their owner", 2, shownTextViews(screen, screen.getString(R.string.guide_android_example_caption)).size());
            }
            if (page == 1) {
                assertShows(name, screen, LEGACY_DICTIONARY);
                assertShows(name, screen, rid("guide_dict_tor_note"));
                assertShows(name, screen, R.string.guide_i2p_t, R.string.guide_names_t, R.string.guide_debug_t, R.string.guide_forms_t,R.string.guide_i2p_debug_t);
                assertShows(name, screen, R.string.guide_names_d, R.string.guide_forms_d);
                assertInstructionsNameActions(screen, R.id.guide_nym_body, R.string.nym_start,
                        R.string.nym_start, R.string.nym_viewer_load, R.string.nym_viewer_tools, R.string.nym_stop);
                assertInstructionsNameActions(screen, R.id.guide_inspect_body,
                        R.string.i2p_connection_options, R.string.viewer_inspect, R.string.viewer_debug_pause_title);
                assertEquals(name,screen.getString(R.string.guide_i2p_debug_d,screen.getString(R.string.step).trim()),((TextView)screen.findViewById(R.id.guide_i2p_debug_body)).getText().toString());
                for(int id:new int[]{R.string.guide_i2p_t,R.string.guide_names_t,R.string.guide_debug_t,R.string.guide_forms_t,R.string.guide_i2p_debug_t}) for(TextView title:shownTextViews(screen,screen.getString(id))) assertTrue(name+": task title is a heading",title.isAccessibilityHeading());
                assertEquals(name, screen.getString(R.string.guide_i2p_d, screen.getString(R.string.i2p_visit_start).trim(), screen.getString(R.string.load_page).trim()), ((TextView)screen.findViewById(R.id.guide_i2p_body)).getText().toString());
                assertEquals(name, screen.getString(R.string.guide_debug_d, screen.getString(R.string.step).trim(), screen.getString(R.string.drop).trim(), screen.getString(R.string.run_all).trim(), screen.getString(R.string.reload).trim()), ((TextView)screen.findViewById(R.id.guide_debug_body)).getText().toString());
                assertShows(name, screen, R.string.guide_more_detail);
                assertTrue(name, shownTexts(screen).contains("1. Tor") && shownTexts(screen).contains("2. URL"));
            }
            if (page <= 1) {
                // every one of the 13 legacy card titles is a heading, with the visible legacy topic names intact
                final List<TextView> titles = new ArrayList<>();
                for (int id : LEGACY_TITLES) titles.addAll(shownTextViews(screen, screen.getString(id)));
                titles.addAll(shownTextViews(screen, "1. Tor"));
                titles.addAll(shownTextViews(screen, "2. URL"));
                if (page == 0) titles.addAll(shownTextViews(screen, screen.getString(rid("guide_adjustment_tor_title"))));
                final int expected = page == 0 ? 9 : 4;
                int onThisPage = 0;
                for (TextView title : titles) if (title.isAccessibilityHeading()) onThisPage++; else fail(name + ": legacy title '" + title.getText() + "' is not a heading");
                assertEquals(name + ": legacy card title headings on this page", expected, onThisPage);
                for (String text : shownTexts(screen)) assertFalse(name + ": no outdated or over-claiming wording: '" + text + "'", OVERCLAIM_OR_STALE.matcher(text).find());
            }
            // privacy / route limits must stay on the page that states them
            if (page == 1) assertTrue(name + ": the DNS limit is stated", shownTexts(screen).contains(screen.getString(R.string.guide_e2_s3_d)));
            if (page == 2) assertTrue(name + ": the malware-scan limit is stated", shownTexts(screen).contains(screen.getString(R.string.guide_e3_s3_d)));
            if (page == 2) assertShows(name, screen, R.string.guide_archive_t, R.string.guide_archive_d, R.string.guide_library_t, R.string.guide_library_d, R.string.guide_saved_t, R.string.guide_saved_d);
            if(page==2) for(int id:new int[]{R.string.guide_archive_t,R.string.guide_library_t,R.string.guide_saved_t}) for(TextView title:shownTextViews(screen,screen.getString(id))) assertTrue(name+": saving task title is a heading",title.isAccessibilityHeading());
            if (zorro ? page == 3 : page == 2) {
                assertTrue(name + ": the metadata and acknowledgement limits are stated",
                        shownTexts(screen).containsAll(List.of(screen.getString(R.string.guide_e4_s3_d), screen.getString(R.string.guide_e4_s4_d))));
                assertInstructionsNameActions(screen, R.id.guide_send_body, R.string.live_choose_file,
                        R.string.library_display_raw, R.string.live_review_send, R.string.live_create_reviewed_code);
                assertInstructionsNameActions(screen, R.id.guide_receive_body, R.string.live_file_only,
                        R.string.live_review_connection, R.string.live_receive_review_connect, R.string.live_accept, R.string.live_decline);
                assertInstructionsNameActions(screen, R.id.guide_received_body, R.string.library_title_received,
                        R.string.live_save, R.string.library_keep, R.string.library_delete_pending_short, R.string.live_received_scan_title);
            }
            if (zorro) {
                int mascots = 0;
                final List<TextView> titles = new ArrayList<>();
                for (View view : all(screen)) {
                    if (view instanceof TextView t && "guide_step".equals(t.getTag())) titles.add(t);
                    if (view instanceof ImageView image && !(view instanceof android.widget.ImageButton) && shown(image) && image.getBackground() != null && image.getWidth() >= px(image, 48) && image.getMaxHeight() != px(image, 360)) mascots++;
                }
                assertEquals(name + ": four numbered step panels", 4, titles.size());
                for (int i = 0; i < titles.size(); i++) {
                    final TextView title = titles.get(i);
                    assertTrue(name + ": step title is a heading", title.isAccessibilityHeading());
                    assertEquals(name, screen.getString(R.string.guide_step_cd, i + 1, 4, title.getText()), title.getContentDescription().toString());
                }
                assertEquals(name + ": exactly one mascot on the page", 1, mascots);
                assertTrue(name + ": step numbers 1-4 drawn", shownTexts(screen).containsAll(List.of("1", "2", "3", "4")));
            } else {
                final View rail = screen.findViewById(R.id.nav_settings);
                assertNotNull(name + ": the Clear rail is part of the screen", rail);
                assertEquals(name + ": rail only on wide windows", p >= 3, shown(rail));
                if (page == 0) assertTrue(name + ": the before/after example has one spoken description", containsDescription(screen, screen.getString(R.string.guide_b1_demo_cd)));
            }
        });
    }

    private static boolean containsDescription(UserGuideActivity screen, String description) {
        for (View view : all(screen)) if (view.getContentDescription() != null && description.contentEquals(view.getContentDescription())) return true;
        return false;
    }

    /** The position text is the one accessible carrier of "Page n of N"; it starts with the localized count for the given page. */
    private static boolean onPage(UserGuideActivity screen, int page, int total) {
        return ((TextView) screen.findViewById(R.id.guide_page_position)).getText().toString().startsWith(screen.getString(R.string.guide_page_position, page, total));
    }
    private static String pageText(UserGuideActivity screen) { return ((TextView) screen.findViewById(R.id.guide_page_position)).getText().toString(); }
    /** The layout id of the page actually inflated, which names the page independently of the header text. */
    private static String inflatedPage(UserGuideActivity screen) {
        final ViewGroup host = screen.findViewById(R.id.dynamic_guide_layout);
        assertEquals(1, host.getChildCount());
        return host.getResources().getResourceEntryName(host.getChildAt(0).getId());
    }

    @Test public void pagerCommandsRunThroughTheProductionOwnersAndStartNothing() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            final int total = pagesOf(skin);
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(1);
            final var controller = Robolectric.buildActivity(UserGuideActivity.class, new Intent(application, UserGuideActivity.class)).setup();
            try {
                final UserGuideActivity screen = controller.get();
                final String before = SharedPreferencesUtils.getAppLanguage(application);
                final MaterialButton next = screen.findViewById(R.id.next), back = screen.findViewById(R.id.back);
                final ScrollView scroll = screen.findViewById(R.id.scroll_view);
                layOut(screen, 1233, 2673);
                assertEquals(skin + ": opens on the first page", View.GONE, back.getVisibility());
                assertEquals(skin + ": this skin has " + total + " pages", total, ((ViewGroup) screen.findViewById(R.id.guide_dots)).getChildCount());
                for (int page = 1; page < total; page++) {
                    layOut(screen, 1233, 2673);
                    scroll.scrollTo(0, 50); // content is not guaranteed taller than the window; the command must still reset
                    next.performClick();
                    assertTrue(skin + ": Next moves to page " + (page + 1) + " of " + total + " (" + pageText(screen) + ")", onPage(screen, page + 1, total));
                    assertEquals(skin + ": the new page starts at the top", 0, scroll.getScrollY());
                    assertEquals(skin + ": Back appears after the first page", View.VISIBLE, back.getVisibility());
                }
                layOut(screen, 1233, 2673);
                assertEquals(skin + ": Done on the last page", screen.getString(R.string.guide_done), next.getText().toString());
                final String doneIcon = iconSide(next);
                assertEquals(skin + ": Done icon side", skin == Appearance.Skin.ZORRO ? "start" : "end", doneIcon);
                back.performClick();
                layOut(screen, 1233, 2673);
                assertTrue(skin.name() + ": Back from the last page", onPage(screen, total - 1, total));
                assertEquals(skin + ": Next returns to its trailing icon after Done (" + pageText(screen) + ")", "end", iconSide(next));
                next.performClick(); // forward to the last page again
                assertFalse(skin + ": paging never closes the screen", screen.isFinishing());
                assertNull(skin + ": paging starts no Activity", Shadows.shadowOf(screen).getNextStartedActivity());
                assertEquals(skin + ": paging writes no preference", before, SharedPreferencesUtils.getAppLanguage(application));
                assertEquals(skin.name(), selected, SharedPreferencesUtils.getAppearance(application));
                next.performClick(); // Done
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                assertTrue(skin + ": Done closes the guide like the back arrow", screen.isFinishing());
            } finally { controller.pause().stop().destroy(); }
            final var arrow = Robolectric.buildActivity(UserGuideActivity.class, new Intent(application, UserGuideActivity.class)).setup();
            try {
                arrow.get().findViewById(R.id.back_arrow).performClick();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                assertTrue(skin + ": the back arrow finishes the screen", arrow.get().isFinishing());
            } finally { arrow.pause().stop().destroy(); }
        }
    }

    /**
     * R-1: a recreation (rotation, locale, font) keeps the page the reader was on AND that page's scroll offset, so the offset of a long page
     * can never land in the middle of a different page. This is ordinary view state: nothing is written to preferences, no Intent is started.
     */
    @Test public void recreationKeepsTheSamePageAndItsScrollOffsetAsOneUnit() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final String language = SharedPreferencesUtils.getAppLanguage(application);
            // the window the harness attaches the recreated Activity to is the one laid out below, as after a real rotation
            RuntimeEnvironment.setQualifiers("en-w411dp-h420dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(1);
            for (int target : new int[]{0, 1, pagesOf(skin) - 1}) {
                final var controller = Robolectric.buildActivity(UserGuideActivity.class, new Intent(application, UserGuideActivity.class)).setup();
                try {
                    UserGuideActivity screen = controller.get();
                    final int w = Math.round(411 * screen.getResources().getDisplayMetrics().density), h = Math.round(420 * screen.getResources().getDisplayMetrics().density);
                    for (int i = 0; i < target; i++) screen.findViewById(R.id.next).performClick();
                    layOut(screen, w, h);
                    final ScrollView scroll = screen.findViewById(R.id.scroll_view);
                    final int range = scroll.getChildAt(0).getHeight() - scroll.getHeight();
                    assertTrue(skin + " page " + (target + 1) + " is taller than the window (" + range + ")", range > 100);
                    final int offset = Math.min(range, 417);
                    scroll.scrollTo(0, offset);
                    final String page = inflatedPage(screen), header = pageText(screen);
                    controller.recreate();
                    screen = controller.get();
                    layOut(screen, w, h);
                    assertEquals(skin + ": the same page is shown after recreation", page, inflatedPage(screen));
                    assertEquals(skin + ": the same header after recreation", header, pageText(screen));
                    assertEquals(skin + ": the dots follow the restored page", target, activeDot(screen));
                    assertEquals(skin + ": page " + (target + 1) + " (range " + range + "): the scroll offset belongs to that page and is restored with it", offset, ((ScrollView) screen.findViewById(R.id.scroll_view)).getScrollY());
                    assertEquals(skin + ": Back visibility follows the restored page", target == 0 ? View.GONE : View.VISIBLE, screen.findViewById(R.id.back).getVisibility());
                    assertNull(skin + ": recreation starts nothing", Shadows.shadowOf(screen).getNextStartedActivity());
                    assertEquals(skin + ": recreation writes no preference", language, SharedPreferencesUtils.getAppLanguage(application));
                    // changing page after the restore still starts at the top of the new page
                    screen.findViewById(R.id.next).performClick();
                    if (target < pagesOf(skin) - 1) assertEquals(skin + ": a page change after recreation resets the offset", 0, ((ScrollView) screen.findViewById(R.id.scroll_view)).getScrollY());
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }
    private static int activeDot(UserGuideActivity screen) {
        final ViewGroup dots = screen.findViewById(R.id.guide_dots);
        for (int i = 0; i < dots.getChildCount(); i++) if (dots.getChildAt(i).isActivated()) return i;
        return -1;
    }

    /** A saved index outside this skin's page set (another skin had more pages, or the state is damaged) is clamped, never indexed. */
    @Test public void aSavedPageIndexOutsideThisSkinsPagesIsClamped() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
            for (int saved : new int[]{-7, 99, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
                final var bundle = new android.os.Bundle();
                bundle.putInt("guide_page", saved);
                final var controller = Robolectric.buildActivity(UserGuideActivity.class, new Intent(application, UserGuideActivity.class)).create(bundle).start().restoreInstanceState(bundle).resume().visible();
                try {
                    final UserGuideActivity screen = controller.get();
                    final int shownPage = activeDot(screen);
                    assertTrue(skin + ": saved index " + saved + " shows a real page (" + shownPage + ")", shownPage >= 0 && shownPage < pagesOf(skin));
                    assertEquals(skin + ": saved index " + saved + " is clamped", saved < 0 ? 0 : pagesOf(skin) - 1, shownPage);
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }

    /** B-3: all 13 legacy card titles (4 + 5 on page 1, 4 on page 2) are accessibility headings in both skins; nothing here depends on new strings. */
    @Test public void mascotBubbleRestoresItsSideTailAfterReturningFromCompactWidth() throws Exception {
        RuntimeEnvironment.setQualifiers("en-w900dp-h600dp-land-notnight-xhdpi");RuntimeEnvironment.setFontScale(2);
        assertTrue(SharedPreferencesUtils.setAppLanguage(application,"en"));
        assertTrue(SharedPreferencesUtils.updateAppearance(application,old->Appearance.defaults().select(Appearance.Skin.ZORRO).mode(Appearance.Mode.LIGHT)));
        final var controller=Robolectric.buildActivity(UserGuideActivity.class,new Intent(application,UserGuideActivity.class)).setup();
        try {
            final var screen=controller.get();final var text=shownTextViews(screen,screen.getString(R.string.guide_e1_intro)).get(0);
            final ResponsiveIllustrationRow row=(ResponsiveIllustrationRow)text.getParent();float d=text.getResources().getDisplayMetrics().density;
            int[] padding={text.getPaddingStart(),text.getPaddingTop(),text.getPaddingEnd(),text.getPaddingBottom()};
            int wide=Math.round(900*d),narrow=Math.round(280*d);
            row.measure(View.MeasureSpec.makeMeasureSpec(wide,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));row.layout(0,0,wide,row.getMeasuredHeight());
            assertEquals(LinearLayout.HORIZONTAL,row.getOrientation());final var side=text.getBackground();assertTrue(side instanceof android.graphics.drawable.LayerDrawable);
            row.measure(View.MeasureSpec.makeMeasureSpec(narrow,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));row.layout(0,0,narrow,row.getMeasuredHeight());
            assertEquals(LinearLayout.VERTICAL,row.getOrientation());assertTrue("stacked speech panel fits its clipping row: left="+text.getLeft()+", right="+text.getRight()+", parent="+row.getWidth()+", margins="+((LinearLayout.LayoutParams)text.getLayoutParams()).leftMargin+"/"+((LinearLayout.LayoutParams)text.getLayoutParams()).rightMargin,text.getLeft()>=row.getPaddingLeft() && text.getRight()<=row.getWidth()-row.getPaddingRight());assertTrue(text.getBackground() instanceof android.graphics.drawable.GradientDrawable);assertArrayEquals(padding,new int[]{text.getPaddingStart(),text.getPaddingTop(),text.getPaddingEnd(),text.getPaddingBottom()});
            row.measure(View.MeasureSpec.makeMeasureSpec(wide,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));row.layout(0,0,wide,row.getMeasuredHeight());
            assertEquals(LinearLayout.HORIZONTAL,row.getOrientation());assertSame(side,text.getBackground());assertArrayEquals(padding,new int[]{text.getPaddingStart(),text.getPaddingTop(),text.getPaddingEnd(),text.getPaddingBottom()});
        } finally {controller.pause().stop().destroy();}
    }

    @Test public void everyLegacyCardTitleIsAnAccessibilityHeadingInBothSkins() throws Exception {
        final String[] literal = {"1. Tor", "2. URL"};
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(1);
            final var controller = Robolectric.buildActivity(UserGuideActivity.class, new Intent(application, UserGuideActivity.class)).setup();
            try {
                final UserGuideActivity screen = controller.get();
                int headings = 0;
                for (int page = 0; page < 2; page++) {
                    if (page == 1) screen.findViewById(R.id.next).performClick();
                    final List<TextView> titles = new ArrayList<>();
                    final int[] ids = page == 0
                            ? new int[]{R.string.how_to_use, R.string.context_menu, R.string.share_button, R.string.manual_entry, R.string.adjustment, R.string.guide_clean_edit_title, R.string.adjustment_preview, R.string.adjustment_share}
                            : new int[]{R.string.dictionary, R.string.guide_dict_params};
                    for (int id : ids) titles.addAll(shownTextViews(screen, screen.getString(id)));
                    if (page == 1) for (String text : literal) titles.addAll(shownTextViews(screen, text));
                    if (page == 0) titles.addAll(shownTextViews(screen, screen.getString(R.string.guide_adjustment_tor_title)));
                    for (TextView title : titles) { assertTrue(skin + ": '" + title.getText() + "' is an accessibility heading", title.isAccessibilityHeading()); headings++; }
                }
                assertEquals(skin + ": the 13 legacy card titles", 13, headings);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** N-2: the Zorro Done check leads (original frame); Next goes back to its trailing chevron; a Clear Done keeps its trailing icon. Checked on the drawn compound slot. */
    @Test public void theZorroDoneCheckLeadsAndNextReturnsToATrailingChevron() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(1);
            final var controller = Robolectric.buildActivity(UserGuideActivity.class, new Intent(application, UserGuideActivity.class)).setup();
            try {
                final UserGuideActivity screen = controller.get();
                final MaterialButton next = screen.findViewById(R.id.next);
                layOut(screen, 1233, 2673);
                assertEquals(skin + ": Next starts trailing", "end", iconSide(next));
                for (int guard = 0; !screen.getString(R.string.guide_done).contentEquals(next.getText()) && guard < 6; guard++) { next.performClick(); layOut(screen, 1233, 2673); }
                assertEquals(skin + ": Done", screen.getString(R.string.guide_done), next.getText().toString());
                assertEquals(skin + ": Done icon side", skin == Appearance.Skin.ZORRO ? "start" : "end", iconSide(next));
                screen.findViewById(R.id.back).performClick();
                layOut(screen, 1233, 2673);
                assertEquals(skin + ": Next is trailing again after leaving Done", "end", iconSide(next));
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** N-5: no blanket hyphenation at large text. Compact 320x480 at 200% in the two languages whose long words were split badly. */
    @Test public void hyphenationIsAppliedOnlyWhereAWordIsWiderThanItsColumn() throws Exception {
        matrix("hyphenation-renders", new String[]{"ru", "cs"}, new int[]{2, 1}, false, (name, screen, page, p, locale) -> { });
    }

    @Test public void theWideClearRailRoutesThroughTheSharedBinderAndSettingsReordersToFront() throws Exception {
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.CLEAR)));
        RuntimeEnvironment.setQualifiers("en-w900dp-h600dp-land-notnight-xhdpi");
        final var controller = Robolectric.buildActivity(UserGuideActivity.class, new Intent(application, UserGuideActivity.class)).setup();
        try {
            final UserGuideActivity screen = controller.get();
            layOut(screen, 1350, 900);
            assertTrue("rail shown on a wide window", shown(screen.findViewById(R.id.nav_settings)));
            final Object[][] destinations = {{R.id.nav_clean, PurlActivity.class}, {R.id.nav_saved, crypto.crab.app.purl.ui.addressbook.AddressBookActivity.class},
                    {R.id.nav_browse, VisitActivity.class}, {R.id.nav_library, crypto.crab.app.purl.ui.web.PrivateLibraryActivity.class}};
            for (Object[] entry : destinations) {
                screen.findViewById((Integer) entry[0]).performClick();
                final Intent started = Shadows.shadowOf(screen).getNextStartedActivity();
                assertNotNull(entry[1].toString(), started);
                assertEquals(((Class<?>) entry[1]).getName(), started.getComponent().getClassName());
            }
            screen.findViewById(R.id.nav_settings).performClick();
            final Intent settings = Shadows.shadowOf(screen).getNextStartedActivity();
            assertEquals(SettingsActivity.class.getName(), settings.getComponent().getClassName());
            assertTrue("Settings is reordered, not stacked", (settings.getFlags() & Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0);
            assertNull(Shadows.shadowOf(screen).getNextStartedActivity());
        } finally { controller.pause().stop().destroy(); }
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        final var phone = Robolectric.buildActivity(UserGuideActivity.class, new Intent(application, UserGuideActivity.class)).setup();
        try { assertFalse("rail is hidden on phones", shown(phone.get().findViewById(R.id.nav_settings))); }
        finally { phone.pause().stop().destroy(); }
    }

    @Test public void theGuideCopyIsCompleteAndFormatSafeInEveryShippedLanguage() throws Exception {
        final java.util.regex.Pattern placeholder = java.util.regex.Pattern.compile("%\\d\\$[sd]");
        final java.util.regex.Pattern captionSlot = java.util.regex.Pattern.compile("\\^[1-9]");
        final List<Integer> ids = new ArrayList<>();
        for (Field field : R.string.class.getFields()) if (field.getName().startsWith("guide_") && !field.getName().matches("guide_n\\d")) ids.add(field.getInt(null));
        assertTrue("guide strings exist", ids.size() > 60);
        for (String key : LEGACY_REWRITTEN) assertTrue(key + " is a guide string", ids.contains(rid(key)));
        for (String key : new String[]{"guide_page_name_b3", "guide_next_topic_b3", "guide_previous", "guide_previous_named", "guide_legacy_caption", "guide_dict_tor_note"})
            assertTrue(key + " is a guide string", ids.contains(rid(key)));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        final var english = new java.util.HashMap<Integer, String>();
        for (int id : ids) english.put(id, application.getString(id));
        for (String locale : new String[]{"cs", "es", "ru"}) {
            RuntimeEnvironment.setQualifiers(locale + "-w411dp-h891dp-port-notnight-xhdpi");
            for (int id : ids) {
                final String localized = application.getResources().getString(id);
                final String key = application.getResources().getResourceEntryName(id);
                assertFalse(locale + " " + key + " is translated", localized.isEmpty());
                if (!key.startsWith("guide_b1_demo_") && !key.equals("guide_dict_params"))
                    assertNotEquals(locale + " " + key + " differs from English", english.get(id), localized);
                final var a = placeholder.matcher(english.get(id)); final var b = placeholder.matcher(localized);
                final List<String> ea = new ArrayList<>(), lb = new ArrayList<>();
                while (a.find()) ea.add(a.group()); while (b.find()) lb.add(b.group());
                java.util.Collections.sort(ea); java.util.Collections.sort(lb);
                assertEquals(locale + " " + key + " keeps its placeholders", ea, lb);
                assertEquals(locale + " " + key + " keeps its caption slots",
                        captionSlot.matcher(english.get(id)).results().map(java.util.regex.MatchResult::group).collect(java.util.stream.Collectors.toSet()),
                        captionSlot.matcher(localized).results().map(java.util.regex.MatchResult::group).collect(java.util.stream.Collectors.toSet()));
            }
        }
    }
}
