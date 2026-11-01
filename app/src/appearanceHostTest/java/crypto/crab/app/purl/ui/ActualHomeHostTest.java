package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.text.InputType;
import android.text.Layout;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.textfield.TextInputLayout;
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
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.ui.web.PrivateLibraryActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/**
 * P-054 Home (MainActivity) unit: the real Activity, production layouts and production click owners for both skins. No fake DAO,
 * native authority or network; clipboard contents are a synthetic local fixture that only the explicit Paste command may read.
 * Host evidence only: no device, IME, TalkBack or real navigation is exercised.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualHomeHostTest {
    private static final String LONG_LINK = "https://www.novinky.cz/clanek/domaci-xyz-40412345?utm_source=hp&page=2&utm_source=feed#dop_ab_variant=0&source=hp";

    private final List<ActivityController<MainActivity>> opened = new ArrayList<>();
    private ActivityController<MainActivity> launch() { return track(Robolectric.buildActivity(MainActivity.class).setup()); }
    private ActivityController<MainActivity> track(ActivityController<MainActivity> controller) { opened.add(controller); return controller; }
    /** The appearance session is process-wide: a failed assertion must never leave a pinned Activity behind for the next test. */
    @After public void closeEveryActivity() {
        for (var controller : opened) if (!controller.get().isDestroyed()) controller.pause().stop().destroy();
        opened.clear();
    }

    private static Application select(Appearance.Skin skin, Appearance.Mode mode, String locale, int width, int height, float font, boolean land) {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        RuntimeEnvironment.setQualifiers(locale + "-w" + width + "dp-h" + height + "dp-" + (land ? "land" : "port") + "-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(font);
        final var selected = Appearance.defaults().select(skin).mode(mode);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
        return application;
    }

    /** Profiles: 0 phone 411x891, 1 narrow 320x891@200%, 2 wide 900x700 land, 3 compact 320x480@200%, 4 tall 411x2400 (no scrolling),
     *  5 phone 411x891@200%, 6 phone 411x891@130%, 7 wide 900x700 land@200%, 8 landscape PHONE 891x411, 9 landscape phone 891x411@200%. */
    private static final int PROFILES = 10;
    private static boolean isWide(int profile) { return profile == 2 || profile == 7 || profile == 8 || profile == 9; }
    private static int widthOf(int profile) { return profile == 2 || profile == 7 ? 900 : profile == 8 || profile == 9 ? 891 : profile == 1 || profile == 3 ? 320 : 411; }
    private static int heightOf(int profile) { return profile == 2 || profile == 7 ? 700 : profile == 8 || profile == 9 ? 411 : profile == 3 ? 480 : profile == 4 ? 2400 : 891; }
    private static float fontOf(int profile) { return profile == 1 || profile == 3 || profile == 5 || profile == 7 || profile == 9 ? 2 : profile == 6 ? 1.3f : 1; }
    private static boolean landOf(int profile) { return isWide(profile); }
    /** States: 0 plain, 1 very long typed link, 2 focused field (collapsed hint) with Clear's tips folded, 3 field revealed by scrolling, unfocused (expanded hint). */
    private static final int[] EXTRA_STATE_PROFILES = {0, 1, 2, 3, 5, 7, 8, 9};

    /** Both skins, both modes, four locales, hardest finite sizes: renders plus structural fit checks collected and reported together. */
    @Test public void homeFitsAndRendersEnglish() throws Exception { fitsAndRenders("en"); }
    @Test public void homeFitsAndRendersCzech() throws Exception { fitsAndRenders("cs"); }
    @Test public void homeFitsAndRendersSpanish() throws Exception { fitsAndRenders("es"); }
    @Test public void homeFitsAndRendersRussian() throws Exception { fitsAndRenders("ru"); }

    private void fitsAndRenders(final String locale) throws Exception {
        final File output = new File("build/actual-home-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        final List<String> violations = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        int captures = 0, expected = 0;
        for (int profile = 0; profile < PROFILES; profile++) {
            final int width = widthOf(profile), height = heightOf(profile);
            for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                select(skin, mode, locale, width, height, fontOf(profile), landOf(profile));
                for (int state = 0; state < 4; state++) {
                    if (state > 0 && java.util.Arrays.binarySearch(EXTRA_STATE_PROFILES, profile) < 0) continue;
                    expected++;
                    final var controller = launch();
                    try {
                        final MainActivity activity = controller.get();
                        final String name = skin + "-" + mode + "-" + locale + "-p" + profile + "-s" + state;
                        final EditText field = activity.findViewById(R.id.home_field);
                        final int w = width * 2, h = height * 2;
                        final View content = activity.findViewById(android.R.id.content);
                        layoutAt(content, w, h);
                        if (state == 1) field.setText(LONG_LINK + "&" + LONG_LINK); // very long typed link, many wrapped lines
                        if (state == 2) {
                            if (skin == Appearance.Skin.CLEAR && activity.findViewById(R.id.tips_hide) != null) activity.findViewById(R.id.tips_hide).performClick();
                            field.requestFocus();
                        }
                        if (state == 1 || state == 2) layoutAt(content, w, h);
                        if (state == 2 || state == 3) reveal(activity, content, field);
                        settle(content);
                        idle();
                        layoutAt(content, w, h);
                        if (state == 2 || state == 3) reveal(activity, content, field);
                        idle();
                        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                        final var canvas = new Canvas(bitmap);
                        canvas.drawColor(AppearanceResources.color(activity, R.attr.purlBackground));
                        content.draw(canvas);
                        check(activity, content, name, profile, h, state, violations, notes);
                        final File image = new File(output, skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + profile + "-s" + state + ".png");
                        try (var stream = new FileOutputStream(image)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
                        finally { bitmap.recycle(); }
                        captures++;
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
        Files.write(new File(output, "violations-" + locale + ".txt").toPath(), violations, StandardCharsets.UTF_8);
        Files.write(new File(output, "notes-" + locale + ".txt").toPath(), notes, StandardCharsets.UTF_8);
        assertEquals("4 skin/mode x (10 sizes + 3 extra states on 8 sizes)", 4 * (PROFILES + 3 * EXTRA_STATE_PROFILES.length), expected);
        assertEquals(expected, captures);
        assertTrue("Home fit violations (" + violations.size() + "): " + violations.subList(0, Math.min(violations.size(), 25)), violations.isEmpty());
    }

    private static void layoutAt(View content, int w, int h) {
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, w, h);
    }
    /** Real hint animations advance on the main looper clock; the field's drawn state is read only after they settle. */
    private static void idle() { shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2)); }
    /** What focus does on a device: ask the enclosing scroll view to bring the whole field (hint included) into its viewport. */
    private static void reveal(MainActivity activity, View content, EditText field) {
        final View box = field.getParent() instanceof View p && p.getParent() instanceof TextInputLayout layout ? layout : field;
        box.requestRectangleOnScreen(new android.graphics.Rect(0, 0, box.getWidth(), box.getHeight()), true);
        for (View v : allViews(content)) if (v instanceof ScrollView scroll && isAncestor(scroll, box)) scroll.computeScroll();
    }
    private static boolean isAncestor(View ancestor, View view) {
        for (android.view.ViewParent p = view.getParent(); p != null; p = p.getParent()) if (p == ancestor) return true;
        return false;
    }

    private static void check(MainActivity activity, View content, String name, int profile, int h, int state, List<String> bad, List<String> notes) {
        final float density = activity.getResources().getDisplayMetrics().density;
        final boolean zorro = activity.presentation().skin() == Appearance.Skin.ZORRO;
        final int w = content.getWidth();
        visit(activity, content, content, name, density, w, h, bad, notes);
        // Every destination or command the skin places is reachable: complete content is inside EVERY scrolling pane (wide Clear has two).
        int panes = 0;
        for (View candidate : allViews(content)) {
            if (!(candidate instanceof ScrollView scroll) || !shownWithin(scroll, content) || scroll.getChildCount() == 0) continue;
            if (scroll.findViewById(R.id.nav_clean) != null) continue; // the rail's own item scroller: checked by railDestinationsAreReachable
            panes++;
            final View column = scroll.getChildAt(0);
            int lowest = 0;
            for (View v : allViews(column)) if (v.getVisibility() == View.VISIBLE && shownWithin(v, column)) lowest = Math.max(lowest, bottomIn(v, column));
            if (lowest > column.getHeight()) bad.add(name + ": content clipped below scrolling pane " + panes + " (" + lowest + " > " + column.getHeight() + ")");
            final int covered = bottomObstruction(content, scroll);
            HomeTextAudit.reachesBothEnds(scroll, content, covered, name + " pane " + panes, bad); // cycle 7: real scrolling reaches the first and the last control
            if (covered > 0) bad.add(name + ": the navigation band covers the lower " + covered + "px of scrolling pane " + panes + ", so its last controls are obscured");
            if (profile == 4 && column.getHeight() > scroll.getHeight()) bad.add(name + ": tall screen pane " + panes + " still needs scrolling (" + column.getHeight() + " > " + scroll.getHeight() + ")");
        }
        if (panes == 0) bad.add(name + ": no scrolling container");
        final boolean wide = isWide(profile);
        if (wide && panes != (zorro || activity.findViewById(R.id.home_pane_ways) != null && activity.findViewById(R.id.home_pane_ways).getVisibility() == View.GONE ? 1 : 2)) bad.add(name + ": wide layout has " + panes + " scrolling panes");
        final int[] must = zorro ? new int[]{R.id.home_field, R.id.manual, R.id.home_paste, R.id.address, R.id.archive, R.id.private_library, R.id.live_receive, R.id.settings, R.id.guide, R.id.about, R.id.exit, R.id.home_settings}
                : new int[]{R.id.home_field, R.id.home_paste, R.id.manual, R.id.tips_hide, R.id.live_receive, R.id.action_info};
        if (!zorro && activity.getResources().getIdentifier("home_overflow", "id", activity.getPackageName()) == 0) bad.add(name + ": missing command home_overflow (About/Exit entry)");
        else if (!zorro) {
            final View overflow = activity.findViewById(rid(activity, "home_overflow"));
            if (overflow == null || !shownWithin(overflow, content)) bad.add(name + ": command hidden home_overflow");
        }
        final View card = activity.findViewById(R.id.tips_card);
        final boolean folded = card != null && card.getVisibility() == View.GONE; // Hide folds the Receive way; Library still offers it
        for (int id : must) {
            if (folded && id == R.id.live_receive) continue;
            final View view = activity.findViewById(id);
            if (view == null) bad.add(name + ": missing command " + activity.getResources().getResourceEntryName(id));
            else if (!shownWithin(view, content)) bad.add(name + ": command hidden " + activity.getResources().getResourceEntryName(id));
        }
        // hints of text fields: drawn geometry in the settled expanded or collapsed state
        for (View v : allViews(content)) if (v instanceof TextInputLayout layout && shownWithin(v, content)) hint(layout, name, state, bad, notes);
        // revealed states: the whole field including its hint is really inside the visible viewport of its scrolling pane
        if (state == 2 || state == 3) {
            final EditText field = activity.findViewById(R.id.home_field);
            final View box = field.getParent() instanceof View p && p.getParent() instanceof TextInputLayout layout ? layout : field;
            for (View candidate : allViews(content)) {
                if (!(candidate instanceof ScrollView scroll) || !isAncestor(scroll, box)) continue;
                final View column = scroll.getChildAt(0);
                final int top = topIn(box, column) - scroll.getScrollY(), bottom = top + box.getHeight();
                final int bottomBar = bottomObstruction(content, scroll);
                if (top < 0 || bottom > scroll.getHeight() - bottomBar && box.getHeight() <= scroll.getHeight() - bottomBar)
                    bad.add(name + ": the revealed field is not inside its viewport (" + top + ".." + bottom + " of " + (scroll.getHeight() - bottomBar) + ", scrollY=" + scroll.getScrollY() + ")");
                notes.add(name + ": revealed field " + top + ".." + bottom + " of viewport " + scroll.getHeight() + " scrollY=" + scroll.getScrollY());
            }
        }
    }
    /**
     * Pixels at the bottom of a scrolling pane that Clear's navigation (bottom bar items, or the rail beside it) really covers: the vertical overlap
     * of the pane's laid-out bounds with every shown navigation item that also overlaps it horizontally. Zero means the bar sits below the pane.
     */
    private static int bottomObstruction(View content, ScrollView scroll) {
        final int left = leftIn(scroll, content), right = left + scroll.getWidth(), top = topIn(scroll, content), bottom = top + scroll.getHeight();
        int covered = 0;
        for (View v : allViews(content)) {
            if (!isNavigationId(v.getId()) || !shownWithin(v, content) || v.getWidth() == 0 || v.getHeight() == 0) continue;
            final int l = leftIn(v, content), t = topIn(v, content);
            if (l + v.getWidth() <= left || l >= right || t + v.getHeight() <= top) continue; // beside, or above, the pane
            if (t < bottom) covered = Math.max(covered, bottom - Math.max(t, top));
        }
        return covered;
    }
    private static boolean isNavigationId(int id) {
        return id == R.id.nav_clean || id == R.id.nav_saved || id == R.id.nav_browse || id == R.id.nav_library || id == R.id.nav_settings;
    }

    private static void visit(MainActivity activity, View root, View content, String name, float density, int w, int h, List<String> bad, List<String> notes) {
        for (View v : allViews(root)) {
            if (v == root || !shownWithin(v, content) || v.getWidth() == 0 || v.getHeight() == 0) continue;
            final String id = v.getId() == View.NO_ID ? v.getClass().getSimpleName() : idName(activity, v.getId());
            int left = 0;
            for (View p = v; p != content; p = (View) p.getParent()) left += p.getLeft();
            if (left < 0 || left + v.getWidth() > w + 1) bad.add(name + ": " + id + " leaves the screen horizontally (" + left + ".." + (left + v.getWidth()) + " of " + w + ")");
            // Every view, including the shared Clear rail and bar items, is held to the same bar: nothing is filed as a note instead of a violation.
            final List<String> out = bad;
            if (v instanceof TextView t && !(v instanceof EditText)) {
                final Layout layout = t.getLayout();
                if (layout == null || t.getText().length() == 0) continue;
                if (t.getMaxLines() < Integer.MAX_VALUE && layout.getLineCount() >= t.getMaxLines() && t.getMaxLines() > 0 && layout.getLineEnd(layout.getLineCount() - 1) < t.getText().length())
                    out.add(name + ": " + id + " cut by maxLines");
                // Cycle 7: one strict rule for every ordinary text (no word-count or paragraph exemption); a line-end inside a word, a word wider than its box and
                // glyphs outside the box are all violations. Data tokens (URL/onion/b32) are the only distinct case and Home has none (asserted by the matrix).
                final List<String> tokens = new ArrayList<>();
                HomeTextAudit.wholeText(t, name + ": " + id, out, tokens);
                for (String token : tokens) out.add("Home text unexpectedly holds a data token: " + token);
            }
            if (v.isClickable() && !(v instanceof EditText)) {
                final int min = Math.round(48 * density);
                if (v.getHeight() < min - 1 || v.getWidth() < min - 1) bad.add(name + ": target " + id + " smaller than 48dp (" + v.getWidth() + "x" + v.getHeight() + "px)");
                final boolean named = v instanceof TextView t && t.getText().length() > 0 || v.getContentDescription() != null && v.getContentDescription().length() > 0 || hasText(v);
                if (!named) bad.add(name + ": target " + id + " has no accessible name");
            }
        }
    }
    private static boolean hasText(View v) {
        if (v instanceof TextView t && t.getText().length() > 0) return true;
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) if (hasText(g.getChildAt(i))) return true;
        return false;
    }
    /**
     * The drawn hint of an outlined/filled field, read from the Material helper after its animation settled (test-only reflection):
     * expansion fraction (Material: 0 expanded, 1 collapsed), line count and the real current text bounds. Expanded: one line, whole text, inside the field.
     * Collapsed: one line, whole text, and its bottom stays above the text/caret line so it cannot overlap them.
     */
    private static void hint(TextInputLayout layout, String name, int state, List<String> bad, List<String> notes) {
        final CharSequence hint = layout.getHint();
        if (hint == null || hint.length() == 0) return; // E: hint is the placeholder drawn by the EditText itself
        try {
            final Field helperField = TextInputLayout.class.getDeclaredField("collapsingTextHelper");
            helperField.setAccessible(true);
            final Object helper = helperField.get(layout);
            final CharSequence shown = (CharSequence) field(helper, "textToDraw");
            final CharSequence collapsedText = (CharSequence) field(helper, "textToDrawCollapsed");
            final float fraction = (Float) helper.getClass().getMethod("getExpansionFraction").invoke(helper);
            final android.graphics.RectF current = (android.graphics.RectF) field(helper, "currentBounds");
            final var editText = layout.getEditText();
            final boolean collapsed = editText != null && (editText.getText().length() > 0 || editText.hasFocus());
            final float collapsedHeight = (Float) helper.getClass().getMethod("getCollapsedTextHeight").invoke(helper);
            final float expandedHeight = (Float) helper.getClass().getMethod("getExpandedTextHeight").invoke(helper);
            final int expandedLines = (Integer) field(helper, "expandedLineCount");
            final var textLayout = (Layout) field(helper, "textLayout");
            final float singleCollapsed = (Float) helper.getClass().getMethod("getCollapsedSingleLineHeight").invoke(helper);
            final float singleExpanded = (Float) helper.getClass().getMethod("getExpandedTextSingleLineHeight").invoke(helper);
            notes.add(name + ": hint \"" + hint + "\" collapsed=" + collapsed + " fraction=" + fraction + " expandedLines=" + expandedLines
                    + " layoutLines=" + (textLayout == null ? "single" : textLayout.getLineCount()) + " h(exp/col)=" + expandedHeight + "/" + collapsedHeight
                    + " bounds=" + current + " box=" + layout.getWidth() + "x" + layout.getHeight() + " drawn=\"" + shown + "\" collapsedText=\"" + collapsedText + "\"");
            if (collapsed ? fraction < 0.99f : fraction > 0.01f) bad.add(name + ": hint animation did not settle (fraction " + fraction + ", collapsed=" + collapsed + ")");
            final CharSequence drawn = collapsed ? collapsedText : shown;
            if (drawn == null || !hint.toString().contentEquals(drawn)) bad.add(name + ": the " + (collapsed ? "collapsed" : "expanded") + " hint is truncated: \"" + drawn + "\" for \"" + hint + "\"");
            if (textLayout != null && textLayout.getLineCount() > 1) bad.add(name + ": the drawn hint wraps over " + textLayout.getLineCount() + " lines");
            if (expandedLines > 1) bad.add(name + ": the expanded hint needs " + expandedLines + " lines");
            if (collapsed ? collapsedHeight > singleCollapsed * 1.3f : expandedHeight > singleExpanded * 1.3f) bad.add(name + ": the drawn hint is taller than one line (" + (collapsed ? collapsedHeight : expandedHeight) + ")");
            if (current.left < -1 || current.right > layout.getWidth() + 1) bad.add(name + ": the drawn hint " + current + " leaves its field width " + layout.getWidth());
            if (editText != null) {
                // box top inside the layout; the floating label is centred on it and must end above the first text line (caret)
                int top = 0;
                for (View p = editText; p != layout; p = (View) p.getParent()) top += p.getTop();
                final float textTop = top + editText.getCompoundPaddingTop();
                // currentBounds spans the whole input area, so the label's own bottom is its top plus one drawn text height
                final float labelBottom = current.top + (collapsed ? collapsedHeight : expandedHeight);
                if (collapsed && labelBottom > textTop + 1) bad.add(name + ": the collapsed hint bottom " + labelBottom + " overlaps the text/caret line at " + textTop);
                if (!collapsed && labelBottom > layout.getHeight()) bad.add(name + ": the expanded hint is taller than its field");
                // no blank band: the layout's top inset above the text must not exceed one collapsed line plus the box padding
                final float topBand = textTop - editText.getPaddingTop();
                notes.add(name + ": band above the editable text " + topBand + "px, label " + collapsedHeight + "px, expanded hint top " + current.top);
                if (topBand > collapsedHeight + 6 * layout.getResources().getDisplayMetrics().density)
                    bad.add(name + ": blank band above the field box (" + topBand + "px for a " + collapsedHeight + "px label)");
            }
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        final Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner);
    }
    private static int rid(Context context, String name) {
        final int id = context.getResources().getIdentifier(name, "id", context.getPackageName());
        assertTrue("missing id " + name, id != 0);
        return id;
    }
    private static String str(Context context, String name) {
        final int id = context.getResources().getIdentifier(name, "string", context.getPackageName());
        assertTrue("missing string " + name, id != 0);
        return context.getString(id);
    }

    // ---- commands: each control reaches its existing owner with the original intent contract ----

    @Test public void clearCommandsReachTheirOriginalOwners() {
        select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        final var controller = launch();
        final MainActivity activity = controller.get();
        assertStarts(activity, R.id.action_info, UserGuideActivity.class);
        assertStarts(activity, R.id.design_settings, SettingsActivity.class);
        assertStarts(activity, R.id.nav_saved, AddressBookActivity.class);
        assertStarts(activity, R.id.nav_browse, VisitActivity.class);
        assertStarts(activity, R.id.nav_library, PrivateLibraryActivity.class);
        final Intent live = assertStarts(activity, R.id.live_receive, PrivateLibraryActivity.class);
        assertTrue("Receive live opens the Library's live receive entry", live.getBooleanExtra(PrivateLibraryActivity.RECEIVE_LIVE, false));
        // the current destination is Clean: no self-launch
        activity.findViewById(R.id.nav_clean).performClick();
        assertNull(shadowOf(activity).getNextStartedActivity());
        assertTrue(((android.widget.CompoundButton) activity.findViewById(R.id.nav_clean)).isChecked());
        // Zorro-only controls do not exist in Clear (About and Exit live in the header overflow, see clearOverflowOffersAboutAndExitAndCancel)
        for (int id : new int[]{R.id.exit, R.id.about, R.id.address, R.id.archive, R.id.private_library}) assertNull(activity.getResources().getResourceEntryName(id), activity.findViewById(id));
        controller.pause().stop().destroy();
    }

    @Test public void zorroCommandsReachTheirOriginalOwners() {
        select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        final var controller = launch();
        final MainActivity activity = controller.get();
        assertStarts(activity, R.id.home_settings, SettingsActivity.class);
        assertStarts(activity, R.id.settings, SettingsActivity.class);
        assertStarts(activity, R.id.address, AddressBookActivity.class);
        final Intent archive = assertStarts(activity, R.id.archive, WebActivity.class);
        assertNull("no URL selects the archive-import mode", archive.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertNull(archive.getData());
        final Intent library = assertStarts(activity, R.id.private_library, PrivateLibraryActivity.class);
        assertFalse(library.getBooleanExtra(PrivateLibraryActivity.RECEIVE_LIVE, false));
        // the Send-or-receive tile enters the Library's own joined Send|Receive control: one direct launch, no Home dialog
        org.robolectric.shadows.ShadowDialog.reset();
        final Intent entry = assertStarts(activity, R.id.live_receive, PrivateLibraryActivity.class);
        assertTrue(entry.getBooleanExtra(PrivateLibraryActivity.RECEIVE_LIVE, false));
        assertNull("no Home dialog stands in front of the Library's own control", org.robolectric.shadows.ShadowDialog.getLatestDialog());
        assertStarts(activity, R.id.guide, UserGuideActivity.class);
        assertStarts(activity, R.id.about, AboutActivity.class);
        assertFalse(activity.isFinishing());
        activity.findViewById(R.id.exit).performClick();
        assertTrue("Exit finishes the Home screen as before", activity.isFinishing());
        for (int id : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.tips_hide, R.id.design_settings}) assertNull(activity.getResources().getResourceEntryName(id), activity.findViewById(id));
        controller.pause().stop().destroy();
    }

    @Test public void wideClearUsesTheRailForSettingsAndDestinations() {
        select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 900, 700, 1, true);
        final var controller = launch();
        final MainActivity activity = controller.get();
        final View content = activity.findViewById(android.R.id.content);
        content.measure(View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1400, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, 1800, 1400);
        int shownSettings = 0;
        for (View v : allViews(content)) if (v.getId() == R.id.nav_settings && shownWithin(v, content)) { shownSettings++; v.performClick(); }
        assertEquals(1, shownSettings);
        assertEquals(SettingsActivity.class.getName(), shadowOf(activity).getNextStartedActivity().getComponent().getClassName());
        controller.pause().stop().destroy();
    }

    private static Intent assertStarts(Context activity, int id, Class<?> target) {
        final View view = ((android.app.Activity) activity).findViewById(id);
        assertNotNull(activity.getResources().getResourceEntryName(id), view);
        view.performClick();
        final Intent started = shadowOf((android.app.Activity) activity).getNextStartedActivity();
        assertNotNull(activity.getResources().getResourceEntryName(id), started);
        assertEquals(new ComponentName(activity, target), started.getComponent());
        assertNull("no stray follow-up launch", shadowOf((android.app.Activity) activity).getNextStartedActivity());
        return started;
    }

    /** w600dp: both skins compose two panes (Clean | ways/tools); Clear adds the original "How cleaning works" steps. */
    @Test public void wideScreensComposeTwoPanesLikeTheirOriginals() {
        for (var skin : Appearance.Skin.values()) {
            select(skin, Appearance.Mode.LIGHT, "en", 900, 700, 1, true);
            final var controller = launch();
            final MainActivity activity = controller.get();
            final View content = activity.findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1400, View.MeasureSpec.EXACTLY));
            content.layout(0, 0, 1800, 1400);
            final View field = activity.findViewById(R.id.home_field);
            final View second = activity.findViewById(skin == Appearance.Skin.CLEAR ? R.id.tips_card : R.id.address);
            assertTrue(skin + ": the clean pane is left of the ways/tools pane", leftIn(field, content) + field.getWidth() <= leftIn(second, content));
            assertTrue(skin + ": both panes start near the top", topIn(second, content) < 700 && topIn(field, content) < 700);
            if (skin == Appearance.Skin.CLEAR) {
                final View how = findText(content, activity.getString(R.string.home_how));
                assertNotNull("How cleaning works", how);
                for (int title : new int[] {R.string.step1_t, R.string.step2_t, R.string.step3_t}) assertNotNull(activity.getString(title), findText(content, activity.getString(title)));
                assertTrue("the steps belong to the right pane under the ways", leftIn(how, content) >= leftIn(second, content));
            }
            controller.pause().stop().destroy();
        }
    }
    @Test public void phoneClearKeepsOriginalPhoneCompositionWithoutTheStepsCard() {
        select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        final var controller = launch();
        assertNull(findText(controller.get().findViewById(android.R.id.content), controller.get().getString(R.string.home_how)));
        controller.pause().stop().destroy();
    }
    @Test public void narrowLargeTextStacksZorroToolTilesAndKeepsEveryTile() {
        select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, "cs", 320, 891, 2, false);
        final var controller = launch();
        final MainActivity activity = controller.get();
        final View content = activity.findViewById(android.R.id.content);
        content.measure(View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1782, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, 640, 1782);
        final int[] tiles = {R.id.address, R.id.archive, R.id.private_library, R.id.live_receive, R.id.settings, R.id.guide};
        int previousTop = -1;
        for (int id : tiles) {
            final View tile = activity.findViewById(id);
            assertEquals(activity.getResources().getResourceEntryName(id) + " fills a whole row", ((View) tile.getParent()).getWidth(), tile.getWidth());
            assertTrue(topIn(tile, content) > previousTop);
            previousTop = topIn(tile, content);
        }
        controller.pause().stop().destroy();
        select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        final var normal = launch();
        final View a = normal.get().findViewById(R.id.address), b = normal.get().findViewById(R.id.archive);
        assertSame("ordinary text keeps the pairs", a.getParent(), b.getParent());
        normal.pause().stop().destroy();
    }
    @Test public void wideLargeTextStacksZorroToolTilesInTheToolsPaneWithoutBreakingWords() {
        select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, "ru", 900, 700, 2, true);
        final var controller = launch();
        final MainActivity activity = controller.get();
        final View content = activity.findViewById(android.R.id.content);
        layoutAt(content, 1800, 1400);
        idle();
        layoutAt(content, 1800, 1400);
        int previousTop = -1;
        for (int id : new int[] {R.id.address, R.id.archive, R.id.private_library, R.id.live_receive, R.id.settings, R.id.guide}) {
            final View tile = activity.findViewById(id);
            assertEquals(activity.getResources().getResourceEntryName(id) + " fills its pane row", ((View) tile.getParent()).getWidth(), tile.getWidth());
            assertTrue(topIn(tile, content) > previousTop);
            previousTop = topIn(tile, content);
        }
        controller.pause().stop().destroy();
        select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, "en", 900, 700, 1, true);
        final var normal = launch();
        layoutAt(normal.get().findViewById(android.R.id.content), 1800, 1400);
        idle();
        assertSame("ordinary wide text keeps the pairs", normal.get().findViewById(R.id.address).getParent(), normal.get().findViewById(R.id.archive).getParent());
        normal.pause().stop().destroy();
    }
    private static int leftIn(View v, View root) { int x = 0; for (View p = v; p != root; p = (View) p.getParent()) x += p.getLeft(); return x; }
    private static int topIn(View v, View root) { int y = 0; for (View p = v; p != root; p = (View) p.getParent()) y += p.getTop(); return y; }
    private static View findText(View view, String text) {
        if (view instanceof TextView t && t.getText().toString().equals(text)) return view;
        if (view instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { final View f = findText(g.getChildAt(i), text); if (f != null) return f; }
        return null;
    }

    // ---- typed link entry ----

    @Test public void typedLinkReachesTheEditorExactlyThroughButtonAndGoKeyInBothSkins() {
        for (var skin : Appearance.Skin.values()) {
            select(skin, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
            final var controller = launch();
            final MainActivity activity = controller.get();
            final EditText field = activity.findViewById(R.id.home_field);
            final String typed = "  https://example.org/a b?utm_source=x&q=é#f  ";
            field.setText(typed);
            activity.findViewById(R.id.manual).performClick();
            Intent started = shadowOf(activity).getNextStartedActivity();
            assertEquals(skin.name(), PurlActivity.class.getName(), started.getComponent().getClassName());
            assertEquals(skin.name() + ": the text is passed unchanged as internal manual entry", typed, started.getStringExtra(ViewUtils.URL_TYPED_ENTRY));
            assertFalse("typed text is never an external share", started.hasExtra(ViewUtils.URL_TO_PROCESS));
            // Go on the keyboard is the same command (single-line field) and any other action is not
            field.onEditorAction(EditorInfo.IME_ACTION_DONE);
            assertNull(skin + ": a non-Go action starts nothing", shadowOf(activity).getNextStartedActivity());
            field.onEditorAction(EditorInfo.IME_ACTION_GO);
            started = shadowOf(activity).getNextStartedActivity();
            assertEquals(typed, started.getStringExtra(ViewUtils.URL_TYPED_ENTRY));
            // an empty field opens the editor in the original manual mode
            field.setText("");
            activity.findViewById(R.id.manual).performClick();
            assertEquals("", shadowOf(activity).getNextStartedActivity().getStringExtra(ViewUtils.URL_TYPED_ENTRY));
            controller.pause().stop().destroy();
        }
    }

    @Test public void fieldKeepsTheEditorFieldPrivacyAndImeContractInBothSkins() {
        for (var skin : Appearance.Skin.values()) {
            select(skin, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
            final var controller = launch();
            final EditText field = controller.get().findViewById(R.id.home_field);
            final int type = field.getInputType();
            assertEquals(skin.name(), InputType.TYPE_TEXT_VARIATION_URI, type & InputType.TYPE_MASK_VARIATION);
            assertTrue(skin + ": the editor field's no-suggestions privacy flag is kept", (type & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0);
            assertTrue(skin + ": no extract/fullscreen IME", (field.getImeOptions() & EditorInfo.IME_FLAG_NO_EXTRACT_UI) != 0 && (field.getImeOptions() & EditorInfo.IME_FLAG_NO_FULLSCREEN) != 0);
            assertEquals(skin + ": Go key", EditorInfo.IME_ACTION_GO, field.getImeOptions() & EditorInfo.IME_MASK_ACTION);
            assertTrue(skin.name(), field.isSaveEnabled());
            assertEquals(skin.name(), "", field.getText().toString());
            controller.pause().stop().destroy();
        }
    }

    @Test public void enterOnTheMultilineZorroFieldIsGoNotANewline() {
        select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        final var controller = launch();
        final MainActivity activity = controller.get();
        final EditText field = activity.findViewById(R.id.home_field);
        field.setText("https://example.org/?q=1");
        field.requestFocus();
        assertTrue(field.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)));
        field.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        assertEquals("a URL never gains a newline from Enter", "https://example.org/?q=1", field.getText().toString());
        assertEquals("https://example.org/?q=1", shadowOf(activity).getNextStartedActivity().getStringExtra(ViewUtils.URL_TYPED_ENTRY));
        controller.pause().stop().destroy();
    }

    // ---- clipboard ----

    @Test public void clipboardIsReadOnlyWhenPasteIsTappedInBothSkins() {
        for (var skin : Appearance.Skin.values()) {
            final Application application = select(skin, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
            final ClipboardManager clipboard = (ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("synthetic", "https://clip.example/x?utm_source=clip"));
            final var controller = launch();
            final MainActivity activity = controller.get();
            final EditText field = activity.findViewById(R.id.home_field);
            // creation, start, resume, recreation never preview or copy the clipboard
            assertEquals(skin.name(), "", field.getText().toString());
            controller.pause().resume();
            assertEquals(skin.name(), "", field.getText().toString());
            assertNull("Paste does not start anything", shadowOf(activity).getNextStartedActivity());
            activity.findViewById(R.id.home_paste).performClick();
            assertEquals(skin.name(), "https://clip.example/x?utm_source=clip", field.getText().toString());
            assertNull("Paste fills the field and does not open the editor", shadowOf(activity).getNextStartedActivity());
            // an empty clipboard leaves the field as it is
            clipboard.clearPrimaryClip();
            field.setText("keep");
            activity.findViewById(R.id.home_paste).performClick();
            assertEquals("keep", field.getText().toString());
            assertEquals(skin + ": truthful feedback for an empty clipboard", str(activity, "home_clip_empty"), org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
            controller.pause().stop().destroy();
        }
    }

    @Test public void pasteDoesNotNeedAnyPersistedOrSharedCleaningState() {
        // Typing is local to this visit; nothing is written to preferences by the field or Paste.
        final Application application = select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        final var before = application.getSharedPreferences(application.getPackageName() + "_preferences", Context.MODE_PRIVATE).getAll();
        final var controller = launch();
        final EditText field = controller.get().findViewById(R.id.home_field);
        field.setText(LONG_LINK);
        controller.get().findViewById(R.id.home_paste).performClick();
        controller.get().findViewById(R.id.tips_hide).performClick();
        controller.pause().stop().destroy();
        assertEquals(before, application.getSharedPreferences(application.getPackageName() + "_preferences", Context.MODE_PRIVATE).getAll());
    }

    // ---- tips fold and recreation ----

    @Test public void tipsFoldIsAVisitOnlyViewStateAndSurvivesRecreation() {
        select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        ActivityController<MainActivity> controller = launch();
        MainActivity activity = controller.get();
        final View card = activity.findViewById(R.id.tips_card);
        final TextView toggle = activity.findViewById(R.id.tips_hide);
        assertEquals(View.VISIBLE, card.getVisibility());
        assertEquals(activity.getString(R.string.action_hide), toggle.getText().toString());
        assertEquals(activity.getString(R.string.cd_hide_tips), toggle.getContentDescription().toString());
        toggle.performClick();
        assertEquals(View.GONE, card.getVisibility());
        assertEquals(activity.getString(R.string.action_show), toggle.getText().toString());
        assertEquals(activity.getString(R.string.cd_show_tips), toggle.getContentDescription().toString());
        // the receive way is a command inside the folded card; it is simply not shown while folded
        final EditText field = activity.findViewById(R.id.home_field);
        field.setText("https://draft.example/?a=1");
        final Bundle state = new Bundle();
        controller.pause().saveInstanceState(state).stop().destroy();
        controller = track(Robolectric.buildActivity(MainActivity.class).create(state).start().restoreInstanceState(state).resume().visible());
        activity = controller.get();
        assertEquals("the fold survives recreation", View.GONE, activity.findViewById(R.id.tips_card).getVisibility());
        assertEquals(activity.getString(R.string.action_show), ((TextView) activity.findViewById(R.id.tips_hide)).getText().toString());
        assertEquals("the typed draft survives recreation", "https://draft.example/?a=1", ((EditText) activity.findViewById(R.id.home_field)).getText().toString());
        activity.findViewById(R.id.tips_hide).performClick();
        assertEquals(View.VISIBLE, activity.findViewById(R.id.tips_card).getVisibility());
        // a fresh visit is unfolded
        controller.pause().stop().destroy();
        controller = launch();
        assertEquals(View.VISIBLE, controller.get().findViewById(R.id.tips_card).getVisibility());
        controller.pause().stop().destroy();
    }

    @Test public void zorroDraftSurvivesRecreation() {
        select(Appearance.Skin.ZORRO, Appearance.Mode.DARK, "en", 411, 891, 1, false);
        ActivityController<MainActivity> controller = launch();
        ((EditText) controller.get().findViewById(R.id.home_field)).setText("https://draft.example/");
        final Bundle state = new Bundle();
        controller.pause().saveInstanceState(state).stop().destroy();
        controller = track(Robolectric.buildActivity(MainActivity.class).create(state).start().restoreInstanceState(state).resume().visible());
        assertEquals("https://draft.example/", ((EditText) controller.get().findViewById(R.id.home_field)).getText().toString());
        controller.pause().stop().destroy();
    }


    // ---- cycle 2: Send/Receive choice, Clear overflow, distinct text, bounded input ----

    private static androidx.appcompat.app.AlertDialog latestDialog() {
        final var dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull("a dialog is showing", dialog);
        assertTrue(dialog.isShowing());
        return (androidx.appcompat.app.AlertDialog) dialog;
    }
    private static List<TextView> rows(androidx.appcompat.app.AlertDialog dialog) {
        final List<TextView> found = new ArrayList<>();
        for (View v : allViews(dialog.getWindow().getDecorView())) if (v instanceof TextView t && "home.choice.row".equals(t.getTag())) found.add(t);
        return found;
    }
    private static void choose(androidx.appcompat.app.AlertDialog dialog, int index) { rows(dialog).get(index).performClick(); }

    /**
     * N-b: the Library's pre-start screen already owns the design's joined Send|Receive control (its own tests drive the Send segment to the
     * existing kept-item chooser), so Home's Zorro tile is ONE faithful entry: exactly the original RECEIVE_LIVE launch, with no Home-made
     * choice dialog and no second navigation extra left behind.
     */
    @Test public void zorroSendOrReceiveTileIsOneDirectEntryIntoTheLibrariesJoinedControl() throws Exception {
        select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        final var controller = launch();
        final MainActivity activity = controller.get();
        org.robolectric.shadows.ShadowDialog.reset();
        activity.findViewById(R.id.live_receive).performClick();
        assertNull("no Home choice dialog", org.robolectric.shadows.ShadowDialog.getLatestDialog());
        final Intent entry = shadowOf(activity).getNextStartedActivity();
        assertEquals(new ComponentName(activity, PrivateLibraryActivity.class), entry.getComponent());
        assertTrue(entry.getBooleanExtra(PrivateLibraryActivity.RECEIVE_LIVE, false));
        assertEquals("only the original RECEIVE_LIVE extra", 1, entry.getExtras().size());
        assertNull(shadowOf(activity).getNextStartedActivity());
        for (var f : PrivateLibraryActivity.class.getDeclaredFields())
            assertFalse("no Home-only Send navigation extra is left in the Library: " + f.getName(), f.getName().equals("SEND_KEPT") || f.getName().equals("sendEntry"));
        for (String gone : new String[] {"home_send_t", "home_send_d", "home_receive_t", "home_receive_d"})
            assertEquals("no resource kept only for a removed choice: " + gone, 0, activity.getResources().getIdentifier(gone, "string", activity.getPackageName()));
        assertEquals("the tile keeps its design label", activity.getString(R.string.design_send_receive), findLabelIn(activity.findViewById(R.id.live_receive)));
        controller.pause().stop().destroy();
    }
    private static String findLabelIn(View tile) {
        if (tile instanceof TextView t && t.getText().length() > 0) return t.getText().toString();
        if (tile instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { final String f = findLabelIn(g.getChildAt(i)); if (f != null && f.length() > 0) return f; }
        return null;
    }

    @Test public void clearKeepsReceiveAsItsDirectWayAndHasNoSendTile() {
        select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        final var controller = launch();
        controller.get().findViewById(R.id.live_receive).performClick();
        final Intent live = shadowOf(controller.get()).getNextStartedActivity();
        assertTrue(live.getBooleanExtra(PrivateLibraryActivity.RECEIVE_LIVE, false));
        assertFalse(live.hasExtra("crypto.crab.app.purl.SEND_KEPT"));
        controller.pause().stop().destroy();
    }

    @Test public void clearOverflowOffersAboutAndExitAndCancel() {
        select(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        var controller = launch();
        MainActivity activity = controller.get();
        final View overflow = activity.findViewById(rid(activity, "home_overflow"));
        assertEquals(activity.getString(R.string.address_more_actions), overflow.getContentDescription().toString());
        overflow.performClick();
        var dialog = latestDialog();
        assertEquals(2, rows(dialog).size());
        assertEquals(str(activity, "home_about"), rows(dialog).get(0).getText().toString());
        assertEquals(activity.getString(R.string.purl_exit), rows(dialog).get(1).getText().toString());
        dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick();
        idle();
        assertFalse("Cancel dismisses the menu", dialog.isShowing());
        assertNull(shadowOf(activity).getNextStartedActivity());
        assertFalse("Cancel does not exit", activity.isFinishing());
        overflow.performClick();
        choose(latestDialog(), 0);
        assertEquals(new ComponentName(activity, AboutActivity.class), shadowOf(activity).getNextStartedActivity().getComponent());
        assertFalse(activity.isFinishing());
        overflow.performClick();
        choose(latestDialog(), 1);
        assertTrue("Exit finishes the Home screen exactly as the original button did (finish, not finishAffinity)", activity.isFinishing());
        controller.pause().stop().destroy();
        // help and the rest of the header stay reachable beside it, and Zorro (About row + Exit button) gets no extra overflow
        select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
        controller = launch();
        assertNull("Zorro keeps its About row and Exit button", controller.get().findViewById(rid(controller.get(), "home_overflow")));
        controller.pause().stop().destroy();
    }

    @Test public void zorroTitleAndButtonAreDistinctAndCzechExitIsCzechInEveryLocale() {
        final java.util.Map<String, String> exits = new java.util.HashMap<>();
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, locale, 411, 891, 1, false);
            final var controller = launch();
            final MainActivity activity = controller.get();
            final View content = activity.findViewById(android.R.id.content);
            final String title = str(activity, "home_zorro_title");
            final String button = ((TextView) activity.findViewById(R.id.manual)).getText().toString();
            assertNotNull(locale + ": the heading is on screen", findText(content, title));
            assertNotEquals(locale + ": heading names the purpose, the button names the command", title, button);
            assertEquals(button, str(activity, "home_clean_link"));
            exits.put(locale, ((TextView) activity.findViewById(R.id.exit)).getText().toString());
            controller.pause().stop().destroy();
        }
        assertEquals("Exit", exits.get("en"));
        assertNotEquals("Czech must not show the English word", "Exit", exits.get("cs"));
        assertEquals("Ukončit", exits.get("cs"));
        assertEquals("Salir", exits.get("es"));
        assertEquals("Выход", exits.get("ru"));
    }

    private static String repeat(int length) { return "https://e.example/".concat("a".repeat(length - 18)); }

    @Test public void overlongTextIsRefusedWholeWithFeedbackAndTheCurrentInputStays() {
        for (var skin : Appearance.Skin.values()) {
            final Application application = select(skin, Appearance.Mode.LIGHT, "en", 411, 891, 1, false);
            final ClipboardManager clipboard = (ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE);
            final var controller = launch();
            final MainActivity activity = controller.get();
            final EditText field = activity.findViewById(R.id.home_field);
            // exactly at the bound is admitted unchanged and reaches the editor as manual typed text
            final String atBound = repeat(65_536);
            clipboard.setPrimaryClip(ClipData.newPlainText("synthetic", atBound));
            activity.findViewById(R.id.home_paste).performClick();
            assertEquals(skin.name(), 65_536, field.getText().length());
            activity.findViewById(R.id.manual).performClick();
            final Intent started = shadowOf(activity).getNextStartedActivity();
            assertEquals(skin.name(), atBound, started.getStringExtra(ViewUtils.URL_TYPED_ENTRY));
            assertFalse(started.hasExtra(ViewUtils.URL_TO_PROCESS));
            // the saved view state of the largest admitted text stays far below the Binder transaction limit
            final Bundle state = new Bundle();
            controller.pause().saveInstanceState(state);
            final android.os.Parcel parcel = android.os.Parcel.obtain();
            state.writeToParcel(parcel, 0);
            assertTrue(skin + ": saved state " + parcel.dataSize() + " bytes", parcel.dataSize() < 400_000);
            parcel.recycle();
            controller.resume();
            // one unit more: the whole paste is refused, nothing truncated, the existing text stays
            field.setText("keep https://x.example/?a=1");
            clipboard.setPrimaryClip(ClipData.newPlainText("synthetic", repeat(65_537)));
            activity.findViewById(R.id.home_paste).performClick();
            assertEquals("the current input is retained", "keep https://x.example/?a=1", field.getText().toString());
            assertEquals(String.format(str(activity, "home_too_long"), "65,536"), org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
            // typed/IME edits obey the same bound: an insertion that would exceed it changes nothing
            field.setText(atBound);
            field.getText().append("b");
            field.getText().insert(5, "zz");
            assertEquals(atBound, field.getText().toString());
            // replacing a selection by a longer text keeps the selection's text too
            field.setText("short");
            field.getText().replace(0, 5, repeat(70_000));
            assertEquals("short", field.getText().toString());
            assertNull(shadowOf(activity).getNextStartedActivity());
            controller.pause().stop().destroy();
        }
    }

    @Test public void nonTextOrEmptyClipboardGivesFeedbackAndKeepsTheDraftInBothSkins() {
        for (var skin : Appearance.Skin.values()) for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            final Application application = select(skin, Appearance.Mode.LIGHT, locale, 411, 891, 1, false);
            final ClipboardManager clipboard = (ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE);
            final var controller = launch();
            final MainActivity activity = controller.get();
            final EditText field = activity.findViewById(R.id.home_field);
            field.setText("https://draft.example/?q=1");
            clipboard.setPrimaryClip(ClipData.newRawUri("uri only", android.net.Uri.parse("content://synthetic/none")));
            activity.findViewById(R.id.home_paste).performClick();
            assertEquals(skin + "/" + locale + ": a clip without text", "https://draft.example/?q=1", field.getText().toString());
            assertEquals(str(activity, "home_clip_empty"), org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
            clipboard.setPrimaryClip(ClipData.newPlainText("blank", ""));
            org.robolectric.shadows.ShadowToast.reset();
            activity.findViewById(R.id.home_paste).performClick();
            assertEquals("https://draft.example/?q=1", field.getText().toString());
            assertEquals(1, org.robolectric.shadows.ShadowToast.shownToastCount());
            controller.pause().stop().destroy();
        }
    }

    /**
     * The one connected Home dialog is Clear's header overflow (About / Exit / Cancel); Zorro's About row and Exit button are in the page. Four locales,
     * both modes and the hard profiles: the real window decor is clamped to the screen height (what a window manager does to a wrap_content dialog),
     * drawn, and then EVERY row and Cancel is brought into the viewport through the dialog layout's single scroll container (the rows add none).
     */
    @Test public void clearOverflowDialogFitsAndEveryRowAndCancelIsReachableInAllLocalesModesAndProfiles() throws Exception {
        final File output = new File("build/actual-home-dialogs");
        assertTrue(output.isDirectory() || output.mkdirs());
        final List<String> violations = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        int captures = 0;
        for (String locale : new String[]{"en", "cs", "es", "ru"}) for (int profile : new int[]{0, 5, 1, 3, 2, 7, 8, 9}) {
            for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                final var skin = Appearance.Skin.CLEAR;
                select(skin, mode, locale, widthOf(profile), heightOf(profile), fontOf(profile), landOf(profile));
                final var controller = launch();
                try {
                    final MainActivity activity = controller.get();
                    final float density = activity.getResources().getDisplayMetrics().density;
                    activity.findViewById(rid(activity, "home_overflow")).performClick();
                    final var dialog = latestDialog();
                    final String name = "dialog-" + skin + "-" + mode + "-" + locale + "-p" + profile;
                    final int screenW = Math.round(widthOf(profile) * density), screenH = Math.round(heightOf(profile) * density);
                    final int dialogW = Math.min(screenW - Math.round(48 * density), Math.round(560 * density));
                    final View decor = dialog.getWindow().getDecorView();
                    for (int pass = 0; pass < 2; pass++) {
                        decor.measure(View.MeasureSpec.makeMeasureSpec(dialogW, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(screenH, View.MeasureSpec.AT_MOST));
                        decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                        idle();
                    }
                    final int w = decor.getWidth(), h = decor.getHeight();
                    if (h > screenH) violations.add(name + ": the dialog is taller than the screen (" + h + " > " + screenH + ")");
                    final var rows = rows(dialog);
                    if (rows.size() != 2) violations.add(name + ": " + rows.size() + " rows");
                    final View cancel = dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
                    final List<View> targets = new ArrayList<>(rows);
                    if (cancel == null || cancel.getVisibility() != View.VISIBLE) violations.add(name + ": Cancel missing"); else targets.add(cancel);
                    // exactly one scroll container above the rows: the dialog layout's own (no nested scrolling inside the sheet)
                    int containers = 0; View outer = null;
                    for (View p = rows.isEmpty() ? null : rows.get(0); p != null && p != decor; p = p.getParent() instanceof View parent ? parent : null)
                        if (p instanceof ScrollView || p instanceof androidx.core.widget.NestedScrollView) { containers++; outer = p; }
                    if (containers != 1) violations.add(name + ": " + containers + " scroll containers above the rows (nested scrolling)");
                    if (outer instanceof ScrollView sheet && sheet.getChildCount() > 0) {
                        final View column = sheet.getChildAt(0);
                        final int range = Math.max(0, column.getHeight() + sheet.getPaddingTop() + sheet.getPaddingBottom() - sheet.getHeight());
                        notes.add(name + ": decor " + w + "x" + h + " sheet viewport " + sheet.getHeight() + " content " + column.getHeight() + " scroll range " + range + " screen " + screenW + "x" + screenH);
                        for (View target : targets) {
                            final int top = topIn(target, column), bottom = top + target.getHeight();
                            if (bottom > column.getHeight()) violations.add(name + ": a target ends below the sheet content (" + bottom + " > " + column.getHeight() + ")");
                            if (target.getHeight() > sheet.getHeight()) violations.add(name + ": a target is taller than the viewport");
                            sheet.scrollTo(0, Math.min(top, range)); // as far as the sheet can scroll toward this target
                            final int shownTop = top - sheet.getScrollY() + sheet.getPaddingTop();
                            if (shownTop < 0 || shownTop + target.getHeight() > sheet.getHeight()) violations.add(name + ": a target cannot be scrolled fully into view (top " + shownTop + ", viewport " + sheet.getHeight() + ")");
                        }
                        sheet.scrollTo(0, 0);
                    } else violations.add(name + ": the sheet is not a ScrollView");
                    final View title = decor.findViewById(androidx.appcompat.R.id.alertTitle);
                    for (int i = 0; i < rows.size(); i++) {
                        final TextView row = rows.get(i);
                        if (row.getHeight() < Math.round(48 * density) - 1) violations.add(name + ": row " + i + " smaller than 48dp (" + row.getHeight() + "px)");
                        if (!row.isClickable() || row.getText().length() == 0) violations.add(name + ": row " + i + " is not a named target");
                        final Layout layout = row.getLayout();
                        if (layout != null) for (int line = 0; line < layout.getLineCount(); line++) if (layout.getEllipsisCount(line) > 0) violations.add(name + ": row " + i + " is ellipsized");
                        if (layout != null && row.getHeight() < layout.getHeight() + row.getCompoundPaddingTop() + row.getCompoundPaddingBottom() - 1) violations.add(name + ": row " + i + " glyphs clipped");
                        if (layout != null) HomeTextAudit.wholeText(row, name + ": row " + i, violations, new ArrayList<>());
                        // N-d: the row's text starts where the title's text starts (one indentation, the dialog panel's)
                        if (title != null) {
                            final int rowText = leftIn(row, decor) + row.getCompoundPaddingLeft(), titleText = leftIn(title, decor) + ((TextView) title).getCompoundPaddingLeft();
                            if (Math.abs(rowText - titleText) > 1) violations.add(name + ": row " + i + " text starts at " + rowText + "px but the title at " + titleText + "px (double indentation)");
                        }
                    }
                    if (title instanceof TextView titleText) HomeTextAudit.wholeText(titleText, name + ": title", violations, new ArrayList<>());
                    if (cancel instanceof TextView cancelText) HomeTextAudit.wholeText(cancelText, name + ": Cancel", violations, new ArrayList<>());
                    if (cancel != null && cancel.getVisibility() == View.VISIBLE) {
                        if (cancel.getHeight() < Math.round(48 * density) - 1) violations.add(name + ": Cancel smaller than 48dp");
                        else if (((TextView) cancel).getLayout() != null && ((TextView) cancel).getLayout().getEllipsisCount(0) > 0) violations.add(name + ": Cancel is ellipsized");
                    }
                    final var bitmap = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
                    final var canvas = new Canvas(bitmap);
                    canvas.drawColor(AppearanceResources.color(activity, R.attr.purlBackground));
                    decor.draw(canvas);
                    final File image = new File(output, name + ".png");
                    try (var stream = new FileOutputStream(image)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
                    finally { bitmap.recycle(); }
                    dialog.dismiss();
                    captures++;
                } finally { controller.pause().stop().destroy(); }
            }
        }
        Files.write(new File(output, "violations.txt").toPath(), violations, StandardCharsets.UTF_8);
        Files.write(new File(output, "notes.txt").toPath(), notes, StandardCharsets.UTF_8);
        assertEquals(4 * 8 * 2, captures); // 8 profiles incl. the two landscape-phone ones
        assertTrue("dialog violations (" + violations.size() + "): " + violations.subList(0, Math.min(violations.size(), 25)), violations.isEmpty());
    }

    /**
     * N-a: a window shorter than the sheet (a forced 70% of the natural height, in the hardest locale and size) really needs scrolling. The one
     * outer sheet scroll range must then bring the title, every row and Cancel fully into the viewport; the rows add no second scroller.
     */
    @Test public void aWindowShorterThanTheOverflowSheetScrollsEveryRowAndCancelIntoView() {
        for (String locale : new String[] {"ru", "cs"}) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            select(Appearance.Skin.CLEAR, mode, locale, 320, 480, 2, false);
            final var controller = launch();
            try {
                final MainActivity activity = controller.get();
                activity.findViewById(rid(activity, "home_overflow")).performClick();
                final var dialog = latestDialog();
                final View decor = dialog.getWindow().getDecorView();
                final int width = Math.round(272 * activity.getResources().getDisplayMetrics().density);
                // A window manager limits a wrap_content dialog to the screen: here the dialog layout's own sheet (the one ScrollView above the rows)
                // is measured at 70% of its natural height, exactly as such a clamp would measure it.
                ScrollView sheet = null;
                for (View v : allViews(decor)) if (v instanceof ScrollView sv && isAncestor(sv, rows(dialog).get(0))) sheet = sv;
                assertNotNull(locale + ": the sheet scrolls", sheet);
                decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(10_000, View.MeasureSpec.AT_MOST));
                decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                idle(); // the window's own traversal settles first; a later idle would re-measure the shown dialog and undo the manual clamp below
                decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(10_000, View.MeasureSpec.AT_MOST));
                decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                final int natural = sheet.getHeight(), clamp = natural * 7 / 10;
                assertTrue(locale + ": the sheet has a natural height", natural > 0);
                sheet.measure(View.MeasureSpec.makeMeasureSpec(sheet.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(clamp, View.MeasureSpec.AT_MOST));
                sheet.layout(sheet.getLeft(), sheet.getTop(), sheet.getLeft() + sheet.getMeasuredWidth(), sheet.getTop() + sheet.getMeasuredHeight());
                assertTrue(locale + ": the sheet is clamped (" + sheet.getHeight() + " <= " + clamp + ")", sheet.getHeight() <= clamp);
                final View column = sheet.getChildAt(0);
                final int range = column.getHeight() + sheet.getPaddingTop() + sheet.getPaddingBottom() - sheet.getHeight();
                assertTrue(locale + ": a clamped sheet needs a real scroll range (" + range + ")", range > 0);
                final List<View> targets = new ArrayList<>(rows(dialog));
                targets.add(dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE));
                targets.add(0, decor.findViewById(androidx.appcompat.R.id.alertTitle));
                for (View target : targets) {
                    final int top = topIn(target, column);
                    sheet.scrollTo(0, Math.max(0, Math.min(top, range)));
                    final int shownTop = top - sheet.getScrollY() + sheet.getPaddingTop();
                    assertTrue(locale + ": target at " + top + " is fully in the viewport after scrolling (" + shownTop + ".." + (shownTop + target.getHeight()) + " of " + sheet.getHeight() + ")",
                            shownTop >= 0 && shownTop + target.getHeight() <= sheet.getHeight());
                }
                // the last scroll position shows Cancel's bottom edge: nothing is hidden beyond the scroll range
                sheet.scrollTo(0, range);
                final View cancel = dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
                assertTrue(locale + ": Cancel's bottom is the end of the content", topIn(cancel, column) + cancel.getHeight() <= column.getHeight());
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ---- cycle 3: Clear navigation (rail and bar) at every size, copy ----

    @Test public void clearNavigationIsWholeNamedAndRoutedAtEverySizeEnglish() { navigation("en"); }
    @Test public void clearNavigationIsWholeNamedAndRoutedAtEverySizeCzech() { navigation("cs"); }
    @Test public void clearNavigationIsWholeNamedAndRoutedAtEverySizeSpanish() { navigation("es"); }
    @Test public void clearNavigationIsWholeNamedAndRoutedAtEverySizeRussian() { navigation("ru"); }

    private static final String[] NAV_NAMES = {"appearance_clean", "appearance_saved", "appearance_visit", "appearance_library"};
    private static final int[] NAV_IDS = {R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library};
    private static final Class<?>[] NAV_TARGETS = {null, AddressBookActivity.class, VisitActivity.class, PrivateLibraryActivity.class};

    /**
     * Facts that never lower with the size: every shown destination has its localized name (label or accessible name + tooltip), a >= 48dp target,
     * whole glyphs, the selected state, and its original route (the selected one starts nothing). Wide screens place the rail
     * (five items, Settings last) inside 30% of the screen; the phone bar is one row. Only where a full row of labels truly cannot fit is the
     * documented named selected-label fallback used (and it holds at every size); English at 411dp/200% must keep all four labels (B DESIGN: English fits at 200%).
     */
    private void navigation(final String locale) {
        for (int profile : new int[] {0, 6, 5, 1, 3, 2, 7, 4, 8, 9}) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            select(Appearance.Skin.CLEAR, mode, locale, widthOf(profile), heightOf(profile), fontOf(profile), landOf(profile));
            final var controller = launch();
            try {
                final MainActivity activity = controller.get();
                final float density = activity.getResources().getDisplayMetrics().density;
                final View content = activity.findViewById(android.R.id.content);
                final int w = widthOf(profile) * 2, h = heightOf(profile) * 2;
                layoutAt(content, w, h);
                idle();
                layoutAt(content, w, h);
                final String at = "CLEAR-" + mode + "-" + locale + "-p" + profile;
                final boolean wide = isWide(profile);
                final int[] ids = wide ? new int[] {R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings} : NAV_IDS;
                int labelled = 0, shown = 0; boolean selectedLabelled = false;
                final List<View> shownItems = new ArrayList<>();
                for (int i = 0; i < ids.length; i++) {
                    final List<View> found = new ArrayList<>();
                    for (View v : allViews(content)) if (v.getId() == ids[i] && shownWithin(v, content)) found.add(v);
                    assertEquals(at + ": exactly one shown " + idName(activity, ids[i]), 1, found.size());
                    shown++;
                    final TextView item = (TextView) found.get(0);
                    shownItems.add(item);
                    final String expected = i < NAV_NAMES.length ? str(activity, NAV_NAMES[i]) : activity.getString(R.string.purl_settings).trim();
                    final String name = item.getText().length() > 0 ? item.getText().toString() : String.valueOf(item.getContentDescription());
                    assertEquals(at + ": the destination keeps its localized name", expected, name.trim());
                    if (item.getText().length() == 0) {
                        assertNotNull(at + ": an icon-only destination has a tooltip name", item.getTooltipText());
                        assertEquals(expected, item.getTooltipText().toString().trim());
                    } else {
                        labelled++;
                        if (item.isSelected()) selectedLabelled = true;
                        final float need = item.getPaint().measureText(item.getText().toString());
                        final float room = item.getWidth() - item.getTotalPaddingLeft() - item.getTotalPaddingRight();
                        assertTrue(at + ": label \"" + item.getText() + "\" is whole (" + need + " > " + room + ")", need <= room + 1);
                        assertEquals(at + ": \"" + item.getText() + "\" stays on one line", 1, item.getLayout().getLineCount());
                        assertTrue(at + ": \"" + item.getText() + "\" glyphs are not clipped vertically",
                                item.getLayout().getHeight() + item.getCompoundPaddingTop() + item.getCompoundPaddingBottom() <= item.getHeight() + 1);
                    }
                    assertTrue(at + ": " + idName(activity, ids[i]) + " is a 48dp target (" + item.getWidth() + "x" + item.getHeight() + ")",
                            item.getWidth() >= Math.round(48 * density) && item.getHeight() >= Math.round(48 * density));
                    assertEquals(at + ": only Clean is the selected destination", i == 0, item.isSelected());
                    if (i < NAV_NAMES.length)
                        assertEquals(at, activity.getString(i == 0 ? R.string.appearance_selected : R.string.appearance_destination), String.valueOf(item.getStateDescription()));
                }
                assertEquals(wide ? 5 : 4, shown);
                // the phone bar is ONE row (an icon cell is 72dp wide, so a selected label must really fit beside them); the rail is one column
                int firstTop = -1, previousTop = -1;
                for (View item : shownItems) {
                    final int top = topIn(item, content);
                    if (!wide) { if (firstTop < 0) firstTop = top; assertEquals(at + ": every destination of the bar is on one row (" + idName(activity, item.getId()) + ")", firstTop, top); }
                    else { assertTrue(at + ": the rail stacks its destinations in order", top > previousTop); previousTop = top; }
                }
                if (profile == 5 && locale.equals("en")) assertEquals(at + ": English at 411dp/200% keeps all four labels", 4, labelled);
                if (profile == 0 || profile == 2 || profile == 4 || profile == 8 || profile == 6 && locale.equals("en")) assertEquals(at + ": ordinary text keeps every label", shown, labelled);
                if (profile == 7 && locale.equals("en")) assertEquals(at + ": English keeps every rail label at wide 200%", 5, labelled);
                if (labelled > 0 && labelled < shown) assertTrue(at + ": a partial row labels the selected destination", selectedLabelled);
                // The documented fallback holds at EVERY size, 320dp at 200% in cs/ru included: when not every label fits, the SELECTED item keeps its
                // label (B DESIGN "Known limits"); there is no all-icons case, so a destination row without any label is a violation.
                assertTrue(at + ": at least the selected destination keeps its label (labelled " + labelled + " of " + shown + ", selected labelled " + selectedLabelled + ")",
                        labelled >= 1 && selectedLabelled);
                if (wide) {
                    final View column = railColumn(activity.findViewById(R.id.nav_clean));
                    assertTrue(at + ": the rail is " + column.getWidth() + "px of " + w, column.getWidth() <= w * 0.3f + 1);
                    assertTrue(at + ": the rail is at least its design width", column.getWidth() >= Math.round(96 * density) - 1);
                }
                // routes: each non-selected destination starts its original owner (REORDER_TO_FRONT), the selected one nothing
                for (int i = 0; i < ids.length; i++) {
                    final View item = activity.findViewById(ids[i]);
                    item.performClick();
                    final Intent started = shadowOf(activity).getNextStartedActivity();
                    if (i == 0) assertNull(at + ": the current destination starts nothing", started);
                    else {
                        assertNotNull(at + ": " + idName(activity, ids[i]) + " starts its screen", started);
                        assertEquals(new ComponentName(activity, i < NAV_TARGETS.length ? NAV_TARGETS[i] : SettingsActivity.class), started.getComponent());
                        if (i < NAV_TARGETS.length) assertTrue(at, (started.getFlags() & Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0);
                    }
                }
                if (wide) railDestinationsAreReachable(activity, content, at, ids);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** The 96dp rail column (the vertical LinearLayout holding the logo and the item column), whether or not the items scroll. */
    private static View railColumn(View item) {
        View p = (View) item.getParent();
        while (p instanceof android.widget.RadioGroup || p instanceof ScrollView) p = (View) p.getParent();
        return p;
    }
    /** The scroller around the rail's items, or null when they do not scroll. */
    private static ScrollView railScroller(View item) {
        for (android.view.ViewParent p = item.getParent(); p instanceof View v; p = v.getParent()) {
            if (v instanceof ScrollView scroll) return scroll;
            if (!(v instanceof android.widget.RadioGroup)) return null;
        }
        return null;
    }
    /**
     * Every rail destination, Settings included, must be fully inside the rail's visible item area, directly or after the rail's own scroll is brought
     * to it (what focus or touch scrolling does on a device). A short window (a landscape phone is wide but only about 400dp tall) must scroll the
     * items, never clip them or make rotation the way back. When the items fit, nothing scrolls and Settings stays pinned at the bottom.
     */
    private static void railDestinationsAreReachable(MainActivity activity, View content, String at, int[] ids) {
        final float density = activity.getResources().getDisplayMetrics().density;
        final View first = activity.findViewById(ids[0]);
        final ScrollView scroll = railScroller(first);
        final View column = railColumn(first);
        final int columnBottom = topIn(column, content) + column.getHeight();
        for (int id : ids) {
            final View item = activity.findViewById(id);
            if (scroll == null) {
                final int bottom = topIn(item, content) + item.getHeight();
                assertTrue(at + ": " + idName(activity, id) + " is clipped by the window (bottom " + bottom + " > rail bottom " + columnBottom + ") and the rail does not scroll",
                        bottom <= columnBottom);
                continue;
            }
            item.requestRectangleOnScreen(new android.graphics.Rect(0, 0, item.getWidth(), item.getHeight()), true);
            final int top = topIn(item, scroll) - scroll.getScrollY(), bottom = top + item.getHeight();
            assertTrue(at + ": " + idName(activity, id) + " is not fully inside the rail viewport after scrolling (" + top + ".." + bottom + " of " + scroll.getHeight() + ", scrollY=" + scroll.getScrollY() + ")",
                    top >= 0 && bottom <= scroll.getHeight() + 1);
            assertTrue(at + ": " + idName(activity, id) + " keeps its 48dp target", item.getHeight() >= Math.round(48 * density) && item.getWidth() >= Math.round(48 * density));
        }
        if (scroll != null) {
            final int overflow = scroll.getChildAt(0).getHeight() - scroll.getHeight();
            if (overflow <= 0) {
                assertEquals(at + ": a rail that fits does not scroll", 0, scroll.getScrollY());
                final View settings = activity.findViewById(R.id.nav_settings);
                assertEquals(at + ": a rail that fits keeps Settings pinned at its bottom", scroll.getHeight(), topIn(settings, scroll) + settings.getHeight());
            }
        }
    }

    // ---- cycle 4: the selected label for EVERY selection, and short landscape reachability ----

    @Test public void barKeepsTheSelectedLabelForEverySelectionEnglish() throws Exception { selectedLabelForEverySelection("en"); }
    @Test public void barKeepsTheSelectedLabelForEverySelectionCzech() throws Exception { selectedLabelForEverySelection("cs"); }
    @Test public void barKeepsTheSelectedLabelForEverySelectionSpanish() throws Exception { selectedLabelForEverySelection("es"); }
    @Test public void barKeepsTheSelectedLabelForEverySelectionRussian() throws Exception { selectedLabelForEverySelection("ru"); }

    private static final int[] BAR_LAYOUTS = {R.layout.b_part_bar_clean, R.layout.b_part_bar_saved, R.layout.b_part_bar_browse, R.layout.b_part_bar_library};
    /** Smallest visible space between two drawn labels when every label is kept (B DESIGN: sensible gaps, never one run of text). */
    private static final int MIN_LABEL_GAP_DP = 12;

    /**
     * The production bar of each of the four screens (the selection differs per screen) is inflated at each large-text phone width and run through the
     * production destination adaptation. The requirement (B DESIGN "Known limits"): when not every label fits, the SELECTED item keeps its label and
     * stateless name; there is no all-icons case, no clipping, ellipsis or shrunk text, every target is >= 48dp and the four sit on one row.
     */
    private void selectedLabelForEverySelection(final String locale) throws Exception {
        final File output = new File("build/actual-home-nav");
        assertTrue(output.isDirectory() || output.mkdirs());
        final var adapt = AppearanceActivity.class.getDeclaredMethod("adaptDestinations", ViewGroup.class);
        adapt.setAccessible(true);
        final List<String> notes = new ArrayList<>();
        int cases = 0;
        for (int profile : new int[] {5, 1, 3, 6, 0}) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            select(Appearance.Skin.CLEAR, mode, locale, widthOf(profile), heightOf(profile), fontOf(profile), landOf(profile));
            final var controller = launch();
            try {
                final MainActivity activity = controller.get();
                final float density = activity.getResources().getDisplayMetrics().density;
                final int w = Math.round(widthOf(profile) * density);
                final var strip = new ArrayList<Bitmap>();
                for (int selection = 0; selection < 4; selection++) {
                    final String at = "CLEAR-" + mode + "-" + locale + "-p" + profile + "-sel" + selection;
                    final var host = new android.widget.FrameLayout(activity);
                    final View bar = activity.getLayoutInflater().inflate(BAR_LAYOUTS[selection], host, false);
                    host.addView(bar);
                    final TextView[] items = new TextView[4];
                    for (int i = 0; i < 4; i++) {
                        items[i] = bar.findViewById(NAV_IDS[i]);
                        items[i].setSelected(i == selection);
                        ((android.widget.CompoundButton) items[i]).setChecked(i == selection);
                        items[i].setStateDescription(activity.getString(i == selection ? R.string.appearance_selected : R.string.appearance_destination));
                    }
                    final float[] drawnSize = new float[4];
                    for (int i = 0; i < 4; i++) drawnSize[i] = items[i].getTextSize();
                    adapt.invoke(activity, items[0].getParent());
                    host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(4000, View.MeasureSpec.AT_MOST));
                    host.layout(0, 0, host.getMeasuredWidth(), host.getMeasuredHeight());
                    idle();
                    host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(4000, View.MeasureSpec.AT_MOST));
                    host.layout(0, 0, host.getMeasuredWidth(), host.getMeasuredHeight());
                    int labelled = 0, top = -1; boolean selectedLabelled = false;
                    for (int i = 0; i < 4; i++) {
                        final TextView item = items[i];
                        final String expected = str(activity, NAV_NAMES[i]);
                        final boolean bigText = fontOf(profile) >= 1.3f;
                        assertEquals(at + ": the destination keeps its localized name", expected, (item.getText().length() > 0 ? item.getText().toString() : String.valueOf(item.getContentDescription())).trim());
                        if (bigText) {
                            assertNotNull(at + ": " + expected + " has a tooltip name", item.getTooltipText());
                            assertEquals(expected, item.getTooltipText().toString().trim());
                        }
                        assertEquals(at + ": state description", activity.getString(i == selection ? R.string.appearance_selected : R.string.appearance_destination), String.valueOf(item.getStateDescription()));
                        assertTrue(at + ": " + expected + " is a 48dp target (" + item.getWidth() + "x" + item.getHeight() + ")",
                                item.getWidth() >= Math.round(48 * density) && item.getHeight() >= Math.round(48 * density));
                        if (top < 0) top = item.getTop();
                        assertEquals(at + ": the four destinations are on one row (" + expected + ")", top, item.getTop());
                        if (i > 0) assertTrue(at + ": " + expected + " does not overlap its neighbour", item.getLeft() >= items[i - 1].getRight());
                        assertTrue(at + ": " + expected + " stays inside the screen", item.getLeft() >= 0 && item.getRight() <= w);
                        if (item.getText().length() > 0) {
                            labelled++;
                            if (i == selection) selectedLabelled = true;
                            final float need = item.getPaint().measureText(item.getText().toString());
                            assertTrue(at + ": \"" + item.getText() + "\" is whole (" + need + " > " + (item.getWidth() - item.getTotalPaddingLeft() - item.getTotalPaddingRight()) + ")",
                                    need <= item.getWidth() - item.getTotalPaddingLeft() - item.getTotalPaddingRight() + 1);
                            assertEquals(at + ": \"" + item.getText() + "\" is one line", 1, item.getLayout().getLineCount());
                            assertEquals(at + ": \"" + item.getText() + "\" is not ellipsized", 0, item.getLayout().getEllipsisCount(0));
                            assertTrue(at + ": \"" + item.getText() + "\" is not clipped vertically",
                                    item.getLayout().getHeight() + item.getCompoundPaddingTop() + item.getCompoundPaddingBottom() <= item.getHeight() + 1);
                            assertEquals(at + ": the label is not shrunk", drawnSize[i], item.getTextSize(), 0.01f);
                        }
                    }
                    if (fontOf(profile) >= 1.3f) {
                        assertTrue(at + ": the selected destination keeps its label (labelled " + labelled + ")", selectedLabelled);
                        if (labelled == 4) for (int i = 1; i < 4; i++) {
                            final float gap = (items[i].getLeft() + items[i].getTotalPaddingLeft()) - (items[i - 1].getRight() - items[i - 1].getTotalPaddingRight());
                            final float visible = items[i].getLeft() + (items[i].getWidth() - items[i].getPaint().measureText(items[i].getText().toString())) / 2f
                                    - (items[i - 1].getRight() - (items[i - 1].getWidth() - items[i - 1].getPaint().measureText(items[i - 1].getText().toString())) / 2f);
                            assertTrue(at + ": labels " + (i - 1) + "/" + i + " are only " + visible / density + "dp apart", visible >= MIN_LABEL_GAP_DP * density);
                        }
                    } else assertEquals(at + ": ordinary text keeps every label", 4, labelled);
                    notes.add(at + ": labelled " + labelled + ", item widths dp " + java.util.Arrays.toString(java.util.Arrays.stream(items).mapToDouble(t -> Math.round(t.getWidth() / density)).toArray()) + ", bar " + host.getMeasuredHeight() / density + "dp high");
                    final var bitmap = Bitmap.createBitmap(w, host.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
                    final var canvas = new Canvas(bitmap);
                    canvas.drawColor(AppearanceResources.color(activity, R.attr.purlBackground));
                    host.draw(canvas);
                    strip.add(bitmap);
                    cases++;
                }
                int height = 0; for (var b : strip) height += b.getHeight() + 6;
                final var all = Bitmap.createBitmap(w, height, Bitmap.Config.ARGB_8888);
                final var canvas = new Canvas(all);
                canvas.drawColor(0xFF888888);
                int y = 0; for (var b : strip) { canvas.drawBitmap(b, 0, y, null); y += b.getHeight() + 6; b.recycle(); }
                try (var stream = new FileOutputStream(new File(output, "bar-" + mode.name().toLowerCase() + "-" + locale + "-p" + profile + ".png"))) { assertTrue(all.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
                finally { all.recycle(); }
            } finally { controller.pause().stop().destroy(); }
        }
        Files.write(new File(output, "notes-" + locale + ".txt").toPath(), notes, StandardCharsets.UTF_8);
        assertEquals(5 * 2 * 4, cases);
    }

    @Test public void shortLandscapeWindowsKeepEveryRailDestinationReachableEnglish() throws Exception { shortLandscape("en"); }
    @Test public void shortLandscapeWindowsKeepEveryRailDestinationReachableCzech() throws Exception { shortLandscape("cs"); }
    @Test public void shortLandscapeWindowsKeepEveryRailDestinationReachableSpanish() throws Exception { shortLandscape("es"); }
    @Test public void shortLandscapeWindowsKeepEveryRailDestinationReachableRussian() throws Exception { shortLandscape("ru"); }

    /**
     * Landscape phones are wide (rail) but short: 891x411 loses status/navigation bars, and 640x360 is a small phone. Every one of the five destinations
     * must be reachable at normal and 200% text, and Settings must start its screen after the rail scrolls to it (no rotation needed).
     */
    private void shortLandscape(final String locale) throws Exception {
        final File output = new File("build/actual-home-landscape");
        assertTrue(output.isDirectory() || output.mkdirs());
        final int[][] sizes = {{891, 363, 1}, {891, 363, 2}, {640, 360, 1}, {640, 360, 2}, {891, 411, 1}, {891, 411, 2}};
        final List<String> notes = new ArrayList<>();
        for (var size : sizes) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            select(Appearance.Skin.CLEAR, mode, locale, size[0], size[1], size[2], true);
            final var controller = launch();
            try {
                final MainActivity activity = controller.get();
                final View content = activity.findViewById(android.R.id.content);
                final int w = size[0] * 2, h = size[1] * 2;
                layoutAt(content, w, h); idle(); layoutAt(content, w, h);
                final String at = "CLEAR-" + mode + "-" + locale + "-" + size[0] + "x" + size[1] + "@" + size[2] * 100;
                final int[] ids = {R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings};
                final ScrollView scroll = railScroller(activity.findViewById(R.id.nav_clean));
                notes.add(at + ": rail scroller " + (scroll == null ? "none" : "viewport " + scroll.getHeight() + " content " + scroll.getChildAt(0).getHeight()));
                final String tag = at.replace("CLEAR-", "").toLowerCase().replace('@', '-');
                writeRender(activity, content, w, h, new File(output, "top-" + tag + ".png"));
                railDestinationsAreReachable(activity, content, at, ids);
                layoutAt(content, w, h);
                writeRender(activity, content, w, h, new File(output, "end-" + tag + ".png"));
                // keyboard/D-pad focus: from the top, focusing each destination (what Tab or the arrow keys do) scrolls it fully into view
                if (scroll != null) for (int id : ids) {
                    scroll.scrollTo(0, 0);
                    final View item = activity.findViewById(id);
                    item.setFocusableInTouchMode(true);
                    assertTrue(at + ": " + idName(activity, id) + " takes focus", item.requestFocus());
                    scroll.computeScroll();
                    final int top = topIn(item, scroll) - scroll.getScrollY();
                    assertTrue(at + ": focused " + idName(activity, id) + " is fully visible (" + top + ".." + (top + item.getHeight()) + " of " + scroll.getHeight() + ")",
                            top >= 0 && top + item.getHeight() <= scroll.getHeight() + 1);
                }
                // Settings starts its screen once the rail has been scrolled to it
                final View settings = activity.findViewById(R.id.nav_settings);
                settings.performClick();
                final Intent started = shadowOf(activity).getNextStartedActivity();
                assertNotNull(at + ": Settings starts its screen", started);
                assertEquals(new ComponentName(activity, SettingsActivity.class), started.getComponent());
                for (int id : ids) assertTrue(at + ": " + idName(activity, id) + " is shown", shownWithin(activity.findViewById(id), content));
            } finally { controller.pause().stop().destroy(); }
        }
        Files.write(new File(output, "notes-" + locale + ".txt").toPath(), notes, StandardCharsets.UTF_8);
    }
    private static void writeRender(MainActivity activity, View content, int w, int h, File file) throws Exception {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(activity, R.attr.purlBackground));
        content.draw(canvas);
        try (var stream = new FileOutputStream(file)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }

    // ---- cycle 3: copy across the four locales ----

    private static final String[] HOME_COPY = {"home_title", "home_sub", "manual_field", "paste_clip", "clip_note", "home_ways", "way_share_t", "way_share_d", "way_cut_t", "way_cut_d",
            "way_edit_t", "way_edit_d", "way_receive_t", "way_receive_d", "home_how", "step1_t", "step1_d", "step2_t", "step2_d", "step3_t", "step3_d", "home_clean_link",
            "home_zorro_title", "home_too_long", "home_clip_empty", "home_about"};

    @Test public void homeCopyIsConsistentAcrossLocalesAndAboutAndExitAreClear() {
        final java.util.Map<String, String> about = new java.util.HashMap<>();
        for (String locale : new String[] {"en", "cs", "es", "ru"}) {
            final Application application = select(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, locale, 411, 891, 1, false);
            final var controller = launch();
            final MainActivity activity = controller.get();
            about.put(locale, str(activity, "home_about"));
            // the About row of Zorro and the overflow row of Clear show the same Home-scoped label
            assertNotNull(locale + ": Zorro About row", findText(activity.findViewById(android.R.id.content), about.get(locale)));
            for (String id : HOME_COPY) {
                final String text = str(activity, id);
                assertFalse(locale + " " + id + " is not empty", text.trim().isEmpty());
                if (locale.equals("es")) assertFalse("es " + id + " mixes the formal register into Home's informal one: " + text,
                        text.matches("(?s).*\\b(Elija|Escriba|Introduzca|Pulse|Seleccione|su amigo|Su texto|Sus |le dicte|le diga)\\b.*"));
                // the Library is named with its capital in a sentence about it, in every locale
                assertFalse(locale + " " + id + " names the destination in lower case: " + text, text.matches("(?s).*(в библиотеке|v knihovně|en la biblioteca|en biblioteca).*"));
            }
            for (String id : new String[] {"way_receive_d"}) assertTrue(locale, str(activity, id).matches("(?s).*(Library|Knihovně|Biblioteca|Библиотеке)\\.?$"));
            controller.pause().stop().destroy();
        }
        assertEquals("About", about.get("en"));
        assertEquals("O aplikaci", about.get("cs"));
        assertEquals("Acerca de", about.get("es"));
        assertEquals("О pURL", about.get("ru"));
    }

    // ---- helpers ----

    private static String idName(Context context, int id) {
        try { return context.getResources().getResourceEntryName(id); } catch (RuntimeException e) { return "#" + id; }
    }
    private static ScrollView firstScroll(View root) {
        for (View v : allViews(root)) if (v instanceof ScrollView s) return s;
        return null;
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
    private static int bottomIn(View view, View ancestor) {
        int bottom = view.getHeight();
        for (View v = view; v != ancestor; v = (View) v.getParent()) bottom += v.getTop();
        return bottom;
    }
    private static void settle(View view) {
        view.jumpDrawablesToCurrentState();
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) settle(group.getChildAt(i));
    }
}
