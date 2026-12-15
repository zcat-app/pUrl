package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.AddressWrap;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import crypto.crab.app.purl.utils.SharingServerSaveGate;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.SettingsSectionsHostTest.*;

/**
 * The Sharing servers screen through the REAL {@link SharingServersActivity}: production onCreate, the single-thread settings
 * worker, the save gate and the real {@code SharingServerStore} on the host file system. No DAO, native or storage result is
 * faked: the load failure is a corrupt record on disk, the save failure is a pending path the atomic writer cannot use, "saved"
 * is the real atomic install, "pending" is a real gate lease. Nothing opens a network connection (the Activity never does).
 * Host pixels prove neither runtime insets, IME, TalkBack nor device storage behaviour.
 *
 * <p>Adapted to the approved P-065 composition; the second independent review found this class still wired only into the
 * appearance opt-in and never run. Retired here: the on-page status kicker and icon rows, Clear's floating field hints and its
 * radio card, the combined Saved sentence, the provider statements on the page and Zorro's labelled saved slot. Each is mapped
 * to the approved surface: the one status owner (quiet, or each skin's own Saved text), labels above the original fields, the
 * visible Official/Custom selector sheet, contextual Info and the approved saved card. The official addresses are shown while
 * the draft is Official; the approved Custom view shows the draft's effective addresses instead. Every validation, selection,
 * persistence, failure, pending, recreation, limit, paste, byte-exactness and reachability check is kept.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualSharingServersHostTest {
    private static final String STORE = "sharing-servers-v1";
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}, {600, 800, 1}, {600, 800, 2}, {800, 360, 1}, {800, 360, 2}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide", "wide-font200", "fold600", "fold600-font200", "short-landscape", "short-landscape-font200"};
    private static final int PHONE = 0, FONT200 = 1, COMPACT = 2, WIDE = 3, WIDE200 = 4;
    private static final Appearance.Mode LIGHT = Appearance.Mode.LIGHT, DARK = Appearance.Mode.DARK;
    private static final int[] FIELDS = {R.id.sharing_mailbox, R.id.sharing_host, R.id.sharing_port};
    private static final int[] LABELS = {R.id.sharing_mailbox_label, R.id.sharing_host_label, R.id.sharing_port_label};
    private static final int[] ERROR_ROWS = {R.id.sharing_mailbox_error_row, R.id.sharing_host_error_row, R.id.sharing_port_error_row};
    private static final int[] ERROR_TEXTS = {R.id.sharing_mailbox_error, R.id.sharing_host_error, R.id.sharing_port_error};
    private static final int[] SAVED_VALUES = {R.id.sharing_saved_mailbox, R.id.sharing_saved_mailbox_host, R.id.sharing_saved_relay};
    private static final int[] PAIR_LABELS = {R.string.settings_section_mailbox, R.string.settings_section_mailbox_host, R.string.settings_section_files};

    private enum Scene { OFFICIAL, CUSTOM, ERRORS, LOAD_FAILED, SAVED, SAVE_FAILED, PENDING }

    private static final List<String> METRICS = new ArrayList<>();
    private SharingServerSaveGate.Lease held;

    @After public void release() throws Exception {
        if (held != null) { held.close(); held = null; }
        final File file = new File("build/actual-sharing-renders/metrics.txt"); // rewritten after every test with everything recorded so far
        file.getParentFile().mkdirs();
        try (var out = new PrintWriter(file, "UTF-8")) { synchronized (METRICS) { for (String line : METRICS) out.println(line); } }
    }

    // ---- storage fixtures: real files only ----
    private static File store(Application application) { return new File(application.getFilesDir(), STORE); }
    private static void deleteAll(File file) {
        final File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteAll(child);
        file.delete();
    }
    private static void prepare(Application application, Scene scene) throws Exception {
        deleteAll(store(application)); deleteAll(new File(store(application).getPath() + ".pending"));
        if (scene == Scene.CUSTOM || scene == Scene.ERRORS || scene == Scene.SAVED || scene == Scene.SAVE_FAILED || scene == Scene.PENDING)
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(application, SharingServerConfig.custom("wss://wormhole.example.org/v1", "transit.example.org", "4001")));
        if (scene == Scene.LOAD_FAILED) Files.write(store(application).toPath(), "not a canonical sharing record".getBytes(StandardCharsets.US_ASCII));
        if (scene == Scene.SAVE_FAILED) {
            final File pending = new File(store(application).getPath() + ".pending");
            assertTrue(pending.mkdirs()); assertTrue(new File(pending, "keep").createNewFile()); // a non-empty directory: the atomic writer cannot create its pending file
        }
    }

    // ---- the real Activity ----
    private static void pump() { ShadowLooper.idleMainLooper(); }
    private static void await(String what, java.util.function.BooleanSupplier condition) throws Exception {
        final long end = System.nanoTime() + 20_000_000_000L;
        while (System.nanoTime() < end) { pump(); if (condition.getAsBoolean()) return; Thread.sleep(10); }
        fail("timed out waiting for " + what);
    }
    /** The screen's presentation owner (a private field of the real Activity). */
    private static SharingServersPresentation presentation(SharingServersActivity screen) {
        try { final Field field = SharingServersActivity.class.getDeclaredField("sections"); field.setAccessible(true); return (SharingServersPresentation) field.get(screen); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    /**
     * The screen's one status text owner. A quiet notice (the local or draft note) leaves this view out of the window, so a window
     * lookup is null; Saving, Saved and every failure are shown by this same view.
     */
    private static TextView statusOwner(SharingServersActivity screen) {
        try { final Field field = SharingServersActivity.class.getDeclaredField("status"); field.setAccessible(true); return (TextView) field.get(screen); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static String statusText(SharingServersActivity screen) { return statusOwner(screen).getText().toString(); }
    /** The Saved text this skin shows: Zorro's saved composition, or Clear's short result under its Saved heading. */
    private static String savedText(SharingServersActivity screen) {
        return screen.getString(zorro(screen) ? R.string.settings_section_server_saved : R.string.settings_section_saved_result);
    }
    private static boolean statusIs(SharingServersActivity screen, int resource) { return statusText(screen).equals(screen.getString(resource)); }
    private static boolean statusShown(SharingServersActivity screen) { return statusOwner(screen).isShown(); }
    /** The mode the screen itself holds (its mode radios are the owner; the user reaches them through the visible selector). */
    private static int checkedMode(SharingServersActivity screen) {
        final boolean official = ((CompoundButton) screen.findViewById(R.id.sharing_official)).isChecked(), custom = ((CompoundButton) screen.findViewById(R.id.sharing_custom)).isChecked();
        assertFalse("never both modes at once", official && custom);
        return official ? R.id.sharing_official : custom ? R.id.sharing_custom : 0;
    }
    private static boolean draftCustom(SharingServersActivity screen) { return checkedMode(screen) == R.id.sharing_custom; }
    private static String visibleMode(SharingServersActivity screen) { return text(screen, R.id.sharing_selector); }
    /** The rows of the open selector sheet, or null when no selector is showing. */
    private static RadioGroup sheet(SharingServersActivity screen) {
        final var owner = presentation(screen);
        return owner.ui.dialog == null ? null : findRadios(owner.ui.dialog.getWindow().getDecorView());
    }
    private static TextView closeButton(SharingServersActivity screen) {
        final String label = screen.getString(R.string.close);
        final List<View> all = new ArrayList<>(); collect(presentation(screen).ui.dialog.getWindow().getDecorView(), all);
        for (View view : all) if (view instanceof TextView candidate && candidate.isShown() && label.contentEquals(candidate.getText())) return candidate;
        return null;
    }
    /**
     * A mode chosen the way a user chooses it: the visible selector's sheet. The tapped row is accepted and dismisses the sheet.
     * The row that is already selected reports no change, so that sheet waits for its own Close; neither path saves anything.
     */
    private static void choose(SharingServersActivity screen, boolean customChosen) {
        final boolean already = draftCustom(screen) == customChosen;
        screen.findViewById(R.id.sharing_selector).performClick(); pump();
        assertEquals("servers", presentation(screen).ui.modal);
        RadioGroup rows = sheet(screen); assertNotNull(rows);
        assertTrue("the sheet holds the draft's own row", ((CompoundButton) rows.getChildAt(customChosen == already ? 1 : 0)).isChecked());
        rows.getChildAt(customChosen ? 1 : 0).performClick(); pump();
        if (already) {
            assertNotNull("the already-selected row keeps the sheet open", presentation(screen).ui.dialog);
            TextView close = closeButton(screen); assertNotNull(close); close.performClick();
        }
        pump();
        assertNull("the sheet is closed", presentation(screen).ui.dialog);
        assertEquals("exactly the chosen mode is held", customChosen, draftCustom(screen));
        assertEquals("the selector names the chosen mode", screen.getString(customChosen ? R.string.settings_section_custom : R.string.settings_section_official), visibleMode(screen));
    }
    private static boolean shown(SharingServersActivity screen, int id) { final View view = screen.findViewById(id); return view != null && visible(view, content(screen)); }
    private static String text(View parent, int id) { return ((TextView) parent.findViewById(id)).getText().toString(); }
    private static String text(android.app.Activity parent, int id) { return ((TextView) parent.findViewById(id)).getText().toString(); }
    private static boolean zorro(SharingServersActivity screen) { return screen.presentation().skin() == Appearance.Skin.ZORRO; }
    private static void type(SharingServersActivity screen, int id, String value) { ((EditText) screen.findViewById(id)).setText(value); pump(); }
    private static void click(SharingServersActivity screen, int id) { final View view = screen.findViewById(id); assertTrue("enabled control " + id, view.isEnabled() && view.getVisibility() == View.VISIBLE); view.performClick(); pump(); }
    private static View content(SharingServersActivity screen) { return ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0); }
    private static void layOut(SharingServersActivity screen, int w, int h) {
        final View root = content(screen);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, h == 0 ? View.MeasureSpec.UNSPECIFIED : View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, root.getMeasuredHeight());
    }
    private static File output(String leaf) {
        final File dir = new File("build/actual-sharing-renders/" + leaf);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        return dir;
    }
    private static void draw(File dir, String name, SharingServersActivity screen, int w, int h) throws Exception {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
        content(screen).jumpDrawablesToCurrentState(); // host only: show the final checked state of animated radios, not a mid-animation frame
        content(screen).draw(canvas);
        try (var stream = new FileOutputStream(new File(dir, name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }

    private interface Driver { void drive(SharingServersActivity screen) throws Exception; }
    private interface Verifier { void verify(String name, SharingServersActivity screen, Application application) throws Exception; }

    /** One finite scene over an intentional matrix; every combination is a fresh real Activity on a fresh real record. */
    private void run(Scene scene, String[] locales, int[] profiles, Appearance.Mode[] modes, Driver driver, Verifier verifier) throws Exception {
        run(scene, scene.name().toLowerCase(), locales, profiles, modes, driver, verifier);
    }
    /** {@code leaf} names the render folder, so the long-host scenes never overwrite the normal-value frames of the same scene. */
    private void run(Scene scene, String leaf, String[] locales, int[] profiles, Appearance.Mode[] modes, Driver driver, Verifier verifier) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File dir = output(leaf);
        int count = 0;
        for (String locale : locales) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (int p : profiles) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (PROFILES[p][0] > PROFILES[p][1] ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : modes) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    prepare(application, scene);
                    if (scene == Scene.PENDING) held = SharingServerSaveGate.tryAcquire();
                    final ActivityController<SharingServersActivity> controller = Robolectric.buildActivity(SharingServersActivity.class, new Intent(application, SharingServersActivity.class));
                    controller.setup();
                    try {
                        final SharingServersActivity screen = controller.get();
                        final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + PROFILE_NAMES[p];
                        await("the settings worker to finish loading", () -> !statusIs(screen, R.string.sharing_loading));
                        driver.drive(screen);
                        final float density = screen.getResources().getDisplayMetrics().density;
                        final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                        layOut(screen, w, h);
                        assertEquals(name + ": skin chosen by the real Activity", skin == Appearance.Skin.ZORRO, zorro(screen));
                        verifier.verify(name, screen, application);
                        common(name, screen, w, h, density, p);
                        draw(dir, name, screen, w, h);
                        layOut(screen, w, 0); // the complete content on one tall frame
                        final View root = content(screen);
                        draw(dir, name + "-full", screen, w, root.getMeasuredHeight());
                        layOut(screen, w, h);
                        count++;
                    } finally { controller.pause().stop().destroy(); if (held != null) { held.close(); held = null; } }
                }
            }
        }
        assertTrue(count > 0);
    }

    // ---- bounds / glyphs / targets / names, over EVERY visible view of the real screen ----
    private static boolean visible(View view, View root) {
        for (View v = view; ; v = (View) v.getParent()) {
            if (v.getVisibility() != View.VISIBLE) return false;
            if (v == root) return true;
            if (!(v.getParent() instanceof View)) return false;
        }
    }
    private static Rect bounds(View view, View root) {
        int left = 0, top = 0;
        for (View v = view; v != root; v = (View) v.getParent()) { left += v.getLeft() - (v.getParent() instanceof ScrollView s ? s.getScrollX() : 0); top += v.getTop() - (v.getParent() instanceof ScrollView s ? s.getScrollY() : 0); }
        return new Rect(left, top, left + view.getWidth(), top + view.getHeight());
    }
    /** The screen title: the one shown heading that names the screen. */
    private static TextView title(SharingServersActivity screen) {
        final String name = screen.getString(R.string.settings_section_servers);
        TextView found = null; int count = 0;
        for (View view : views(content(screen))) if (view instanceof TextView candidate && visible(candidate, content(screen)) && name.contentEquals(candidate.getText())) { found = candidate; count++; }
        assertEquals("one title names the screen", 1, count);
        return found;
    }
    private void common(String name, SharingServersActivity screen, int w, int h, float density, int profile) {
        final View root = content(screen);
        final int dp48 = Math.round(48 * density) - 1;
        final List<View> targets = new ArrayList<>();
        walk(name, screen, root, root, w, dp48, targets);
        // No two interactive targets overlap. Scrolled targets are compared in content coordinates (a viewport clips them, it never lets
        // them cover each other); chrome outside the scroll area (back, pinned bar) is compared in window coordinates.
        final View scrollView = screen.findViewById(R.id.sharing_scroll);
        for (int i = 0; i < targets.size(); i++) for (int j = i + 1; j < targets.size(); j++) {
            final boolean scrolledA = isInside(targets.get(i), scrollView), scrolledB = isInside(targets.get(j), scrollView);
            if (scrolledA != scrolledB) continue; // different clip regions: the viewport separates them by construction
            final Rect a = bounds(targets.get(i), root), b = bounds(targets.get(j), root);
            assertFalse(name + ": interactive targets overlap: " + id(screen, targets.get(i)) + " " + a + " / " + id(screen, targets.get(j)) + " " + b, Rect.intersects(a, b));
        }
        // The rail composed by this Activity (Clear, wide windows): all five destinations are inside the window (reachable), only Settings is selected.
        final View railSettings = screen.findViewById(R.id.nav_settings);
        if (railSettings != null && visible(railSettings, root)) for (int id : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings}) {
            final View destination = screen.findViewById(id);
            destination.requestRectangleOnScreen(new Rect(0,0,destination.getWidth(),destination.getHeight()),true);
            final Rect rail = new Rect();
            assertTrue(name + ": rail destination reachable " + id(screen,destination),destination.getGlobalVisibleRect(rail));
            assertTrue(name + ": complete rail target " + id(screen, destination) + " " + rail,rail.height() >= destination.getHeight()-1);
            assertEquals(name + ": only Settings is the selected destination " + id(screen, screen.findViewById(id)), id == R.id.nav_settings, ((android.widget.RadioButton) screen.findViewById(id)).isChecked());
        }
        // The pinned Save area never takes more than a third of the window; otherwise the Activity moved it inline (still reachable).
        final View actions = screen.findViewById(R.id.sharing_form_actions);
        final View scroll = screen.findViewById(R.id.sharing_scroll);
        if (actions != null && visible(actions, root) && actions.getParent() == screen.findViewById(R.id.sharing_main)) {
            assertTrue(name + ": pinned Save area (" + actions.getHeight() + "px of " + h + ") is at most 1/3 of the window", actions.getHeight() * 3 <= h);
            assertTrue(name + ": the pinned area ends inside the window", bounds(actions, root).bottom <= h + 1);
        }
        assertTrue(name + ": the scroll area keeps usable height (" + scroll.getHeight() + "px of " + h + ")", scroll.getHeight() * 4 >= h);
        // Everything is reachable: the scrolled content is exactly as wide as the window (no horizontal clipping or scrolling).
        final View content = ((ScrollView) scroll).getChildAt(0);
        assertTrue(name + ": scroll content is not wider than the window", content.getWidth() <= w + 1);
        // The Custom panel holds the original fields and their error rows; the mode itself is chosen through the visible selector.
        final View panel = screen.findViewById(R.id.sharing_custom_card);
        if (panel != null) {
            final Rect panelBounds = bounds(panel, root);
            if (visible(panel, root)) {
                for (int id : concat(FIELDS, ERROR_ROWS)) if (visible(screen.findViewById(id), root))
                    assertTrue(name + ": the custom panel encloses " + id, panelBounds.contains(bounds(screen.findViewById(id), root)));
                assertFalse(name + ": the backing mode radios are not offered as controls", shown(screen, R.id.sharing_custom) || shown(screen, R.id.sharing_official));
                assertTrue(name + ": the visible selector is shown with the form", shown(screen, R.id.sharing_selector));
            }
        }
        assertAddressesReadable(name, screen, root);
        // Names and states of the controls.
        assertNotNull(name + ": back has a name", screen.findViewById(R.id.sharing_back).getContentDescription());
        assertTrue(name + ": the title is a heading", title(screen).isAccessibilityHeading());
        final View reason = screen.findViewById(R.id.sharing_save_reason_row);
        assertEquals(name + ": a disabled Save always shows its reason, an enabled one does not", !screen.findViewById(R.id.sharing_save).isEnabled(), reason.getVisibility() == View.VISIBLE);
        // Every original field has its own shown label naming it, in both skins.
        for (int id : FIELDS) if (shown(screen, id)) assertTrue(name + ": field is labelled " + id, labelled(screen, id));
    }
    private static int[] concat(int[] first, int[] second) {
        final int[] out = java.util.Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, out, first.length, second.length); return out;
    }
    private static final String BREAK_AFTER = "/?&#=._-";
    /** The pixels of the line box of an address view (the Layout wraps at this width). */
    static int available(TextView tv) { return tv.getWidth() - tv.getTotalPaddingLeft() - tv.getTotalPaddingRight(); }
    /**
     * Clipping and loss, independent of any break rule: every line (without trailing white space) lies inside the line box, nothing is
     * ellipsized, and the lines are exactly the whole text. A replacement span wider than the box passes none of these.
     */
    static List<String> clipped(TextView tv) {
        final String text = tv.getText().toString();
        final Layout layout = tv.getLayout();
        final int available = available(tv);
        final List<String> bad = new ArrayList<>();
        final StringBuilder all = new StringBuilder();
        for (int line = 0; line < layout.getLineCount(); line++) {
            final String shown = text.substring(layout.getLineStart(line), layout.getLineEnd(line));
            if (layout.getLineMax(line) > available + 0.01f) bad.add("LINE-WIDER-THAN-VIEW " + layout.getLineMax(line) + " > " + available + " [" + shown + "]");
            if (layout.getEllipsisCount(line) != 0) bad.add("ELLIPSIS line " + line);
            all.append(shown);
        }
        if (!all.toString().equals(text)) bad.add("LOST-CHARACTERS [" + all + "] of [" + text + "]");
        return bad;
    }
    /** Glyph ink may overhang its advance by a few pixels (side bearings, anti-aliasing); only ink further out than this is counted as clipped. */
    static final int INK_OVERHANG = 3;
    /** Ink the layout draws to the right of the line box plus the overhang (what a clip at the padding edge would remove); drawn unclipped. */
    static int inkBeyond(TextView tv) {
        final Layout layout = tv.getLayout();
        final int available = available(tv);
        float widest = available;
        for (int line = 0; line < layout.getLineCount(); line++) widest = Math.max(widest, layout.getLineMax(line));
        final Bitmap bitmap = Bitmap.createBitmap((int) Math.ceil(widest) + 16 + INK_OVERHANG, Math.max(1, layout.getHeight()), Bitmap.Config.ARGB_8888);
        try {
            layout.draw(new Canvas(bitmap));
            int ink = 0;
            for (int x = available + INK_OVERHANG; x < bitmap.getWidth(); x++) for (int y = 0; y < bitmap.getHeight(); y++) if ((bitmap.getPixel(x, y) >>> 24) != 0) ink++;
            return ink;
        } finally { bitmap.recycle(); }
    }
    /**
     * The design's break rule, written independently of the production code: inside an address token a line may begin only after
     * one of / ? &amp; # = . _ - ; never with a hyphen, never inside a run of letters or digits (so never inside a port number),
     * never inside a digit-hyphen-digit group, never inside or right after scheme://, and only after . or - inside a URL host.
     * Also: no line made only of punctuation and no line beginning with . : , ; -.
     * One honest exception: a legal piece (the characters between two allowed breaks) that is wider than the line box by itself cannot
     * be shown otherwise, so a line may begin inside it. Nothing else is excused; narrow widths are not skipped. Returns readable findings.
     */
    static List<String> badBreaks(TextView tv) {
        final String text = tv.getText().toString();
        final Layout layout = tv.getLayout();
        final int available = available(tv);
        final List<String> bad = new ArrayList<>();
        for (int line = 0; line < layout.getLineCount(); line++) {
            final int start = layout.getLineStart(line), end = layout.getLineEnd(line);
            final boolean atToken = start < text.length() && !Character.isWhitespace(text.charAt(start));
            int from = start;
            while (from > 0 && !Character.isWhitespace(text.charAt(from - 1))) from--;
            int to = start;
            while (to < text.length() && !Character.isWhitespace(text.charAt(to))) to++;
            final String token = atToken ? text.substring(from, to) : "";
            final int rel = start - from;
            // A legal piece wider than the line box has to be split by its own characters: every line of it is exempt, nothing else is.
            if (atToken && pieceTooWide(tv, token, rel, available)) continue;
            final String shown = text.substring(start, end).replace("\n", "\\n");
            final String trimmed = text.substring(start, end).trim();
            if (!trimmed.isEmpty() && trimmed.chars().noneMatch(Character::isLetterOrDigit)) bad.add("ORPHAN-PUNCTUATION line [" + shown + "]");
            if (!trimmed.isEmpty() && ".:,;-".indexOf(trimmed.charAt(0)) >= 0) bad.add("LINE-STARTS-WITH-PUNCTUATION [" + shown + "]");
            if (line == 0 || !atToken || rel == 0) continue; // the line begins at a word boundary, not inside an address token
            final char prev = token.charAt(rel - 1), next = token.charAt(rel);
            final String where = " in '" + token + "' before '" + token.substring(rel) + "'";
            if (BREAK_AFTER.indexOf(prev) < 0)
                bad.add((Character.isDigit(prev) && Character.isDigit(next) ? "PORT-OR-NUMBER-SPLIT" : "WORD-SPLIT") + where);
            if (next == '-') bad.add("LINE-STARTS-WITH-HYPHEN" + where);
            if (prev == '-' && rel >= 2 && Character.isDigit(token.charAt(rel - 2)) && Character.isDigit(next)) bad.add("NUMBER-GROUP-SPLIT" + where);
            final int scheme = token.indexOf("://");
            if (scheme >= 0 && rel <= scheme + 3) bad.add("SCHEME-SPLIT" + where);
            if (scheme >= 0 && rel > scheme + 3) {
                int hostEnd = scheme + 3;
                while (hostEnd < token.length() && "/?#".indexOf(token.charAt(hostEnd)) < 0) hostEnd++;
                if (rel <= hostEnd && prev != '.' && prev != '-') bad.add("HOST-BREAK-AFTER-NON-DOT" + where);
            }
        }
        return bad;
    }
    /** True when {@code rel} lies in a legal piece of {@code token} (from its first character on) whose own width exceeds the line box. */
    static boolean pieceTooWide(TextView tv, String token, int rel, int available) {
        final int[] cuts = AddressWrap.cuts(token);
        int from = 0, to = token.length();
        for (int cut : cuts) { if (cut <= rel) from = cut; else { to = cut; break; } }
        return Math.ceil(tv.getPaint().measureText(token, from, to)) > available;
    }
    /** As {@link #pieceTooWide}, but only for a position strictly inside the piece (a line that begins in the middle of it). */
    static boolean insideOversizePiece(TextView tv, String token, int rel, int available) {
        final int[] cuts = AddressWrap.cuts(token);
        int from = 0;
        for (int cut : cuts) { if (cut <= rel) from = cut; else break; }
        return rel > from && pieceTooWide(tv, token, rel, available);
    }
    /**
     * Address texts keep their literal characters and obey the design's break rule on the real layout, in every scene frame and profile;
     * a violation fails the frame (nothing is excused because the unspaced run is wide). The official pair is shown while the draft is
     * Official and the draft's pair while it is Custom (the approved compositions), and no long text is repeated on screen.
     */
    private void assertAddressesReadable(String name, SharingServersActivity screen, View root) {
        final boolean saved = zorro(screen) && shown(screen, R.id.sharing_saved_group);
        if (!saved && !draftCustom(screen)) assertOfficialAddresses(name, screen);
        if (!saved && draftCustom(screen)) assertTrue(name + ": the Custom draft shows its own effective addresses", shown(screen, R.id.sharing_effective));
        for (int id : new int[]{R.id.sharing_official_addresses, R.id.sharing_effective, R.id.sharing_saved_mailbox, R.id.sharing_saved_mailbox_host, R.id.sharing_saved_relay}) {
            if (!shown(screen, id)) continue;
            final TextView tv = screen.findViewById(id);
            final String text = tv.getText().toString();
            assertTrue(name + ": " + id(screen, tv) + " keeps its literal characters (no hidden format characters)", text.chars().noneMatch(c -> c == 0x200b || c == 0x00ad || c == 0x2060 || c == 0xfeff));
            final List<String> bad = badBreaks(tv);
            final Layout layout = tv.getLayout();
            final StringBuilder lines = new StringBuilder();
            for (int line = 0; line < layout.getLineCount(); line++) lines.append('[').append(text, layout.getLineStart(line), layout.getLineEnd(line)).append(']');
            synchronized (METRICS) { METRICS.add(name + " " + id(screen, tv) + " lines " + lines + (bad.isEmpty() ? "" : " VIOLATIONS " + bad)); }
            assertTrue(name + ": " + id(screen, tv) + " breaks against the design's rule " + bad + " in " + lines, bad.isEmpty());
            final List<String> clip = clipped(tv);
            assertTrue(name + ": " + id(screen, tv) + " is clipped, ellipsized or loses characters " + clip + " in " + lines, clip.isEmpty());
            assertEquals(name + ": " + id(screen, tv) + " draws nothing beyond its line box", 0, inkBeyond(tv));
        }
        final java.util.Set<String> seen = new java.util.HashSet<>();
        for (View v : views(root)) {
            if (!(v instanceof TextView tv) || v instanceof EditText || !visible(v, root) || tv.getText().length() < 40) continue;
            final int vid = v.getId();
            if (vid == R.id.sharing_official_addresses || vid == R.id.sharing_effective) continue;
            assertTrue(name + ": text shown twice: " + tv.getText(), seen.add(tv.getText().toString()));
        }
    }
    private static boolean isInside(View view, View ancestor) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v == ancestor) return true;
        return false;
    }
    private static boolean labelled(SharingServersActivity screen, int field) {
        final int label = field == R.id.sharing_mailbox ? R.id.sharing_mailbox_label : field == R.id.sharing_host ? R.id.sharing_host_label : R.id.sharing_port_label;
        return ((TextView) screen.findViewById(label)).getLabelFor() == field && text(screen, label).length() > 0 && shown(screen, label);
    }
    private void walk(String name, SharingServersActivity screen, View root, View view, int width, int dp48, List<View> targets) {
        if (!visible(view, root)) return;
        final Rect b = bounds(view, root);
        if (view.getWidth() > 0) assertTrue(name + ": " + id(screen, view) + " lies inside the window width " + b + " of " + width, b.left >= -1 && b.right <= width + 1);
        // A target is a button, an icon button, a radio, a field or the visible selector; selectable address text is not a command.
        final boolean target = view instanceof android.widget.Button || view instanceof ImageButton || view instanceof RadioButton || view instanceof EditText || view.getId() == R.id.sharing_selector;
        if (target && view.getWidth() > 0) {
            assertTrue(name + ": " + id(screen, view) + " is a full >=48dp target (" + view.getWidth() + "x" + view.getHeight() + ")", view.getWidth() >= dp48 && view.getHeight() >= dp48);
            targets.add(view);
        }
        if (view instanceof TextView tv && !(view instanceof EditText) && tv.getWidth() > 0 && tv.getText().length() > 0) {
            final Layout layout = tv.getLayout();
            assertNotNull(name + ": " + id(screen, view) + " has a layout", layout);
            for (int line = 0; line < layout.getLineCount(); line++)
                assertEquals(name + ": " + id(screen, view) + " has no ellipsis on line " + line + ": " + tv.getText(), 0, layout.getEllipsisCount(line));
            assertTrue(name + ": " + id(screen, view) + " shows all its lines (" + layout.getLineCount() + " of " + tv.getMaxLines() + ")", tv.getMaxLines() == Integer.MAX_VALUE || layout.getLineCount() <= tv.getMaxLines());
            // The rail composed by this Activity is part of it: a destination label is shown whole on one line, inside its own button, never cut mid-word.
            if (id(screen, view).startsWith("nav_")) {
                final String label = tv.getText().toString();
                assertEquals(name + ": " + id(screen, view) + " label is not broken", 1, layout.getLineCount());
                assertEquals(name + ": " + id(screen, view) + " label is complete", label.length(), layout.getLineEnd(0));
                assertTrue(name + ": " + id(screen, view) + " label fits its button (" + layout.getLineWidth(0) + " of " + (tv.getWidth() - tv.getTotalPaddingLeft() - tv.getTotalPaddingRight()) + ")",
                        layout.getLineWidth(0) <= tv.getWidth() - tv.getTotalPaddingLeft() - tv.getTotalPaddingRight() + 0.5f);
                synchronized (METRICS) { METRICS.add(name + " rail-label " + id(screen, view) + " width " + tv.getWidth() + " text " + label); }
            }
            if (view instanceof MaterialButton button) buttonShape(name, button, layout);
        }
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) walk(name, screen, root, group.getChildAt(i), width, dp48, targets);
    }
    /** A text button never breaks a word in the middle when it is wrapped; its line shape is recorded for review (orphans are judged on the PNG). */
    private static void buttonShape(String name, MaterialButton button, Layout layout) {
        final String s = button.getText().toString();
        final StringBuilder shape = new StringBuilder();
        for (int line = 0; line < layout.getLineCount(); line++) {
            final int end = layout.getLineEnd(line), start = layout.getLineStart(line);
            shape.append('[').append(s, start, end).append(']');
            if (line < layout.getLineCount() - 1) {
                final char last = end > 0 ? s.charAt(end - 1) : ' ';
                final boolean wordBoundary = last == ' ' || last == '\n' || last == '-' || last == '­' || last == '–' || (end < s.length() && s.charAt(end) == ' ');
                assertTrue(name + ": button '" + s + "' breaks inside a word: " + shape, wordBoundary);
            }
        }
        synchronized (METRICS) { METRICS.add(name + " button '" + s + "' lines=" + layout.getLineCount() + " " + shape); }
    }
    private static String id(SharingServersActivity screen, View view) {
        try { return view.getId() == View.NO_ID ? view.getClass().getSimpleName() : screen.getResources().getResourceEntryName(view.getId()); }
        catch (Exception e) { return view.getClass().getSimpleName() + "#" + view.getId(); }
    }
    private static void collect(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
    }
    private static List<View> views(View root) { final List<View> out = new ArrayList<>(); collect(root, out); return out; }

    // ---- error / status helpers over both skins ----
    /** The visible error of a field in either skin: its own Error row under the field. Null when none is shown. */
    private static String fieldError(SharingServersActivity screen, int field) {
        int index = -1;
        for (int i = 0; i < FIELDS.length; i++) if (FIELDS[i] == field) index = i;
        assertTrue("a field of this screen " + field, index >= 0);
        return screen.findViewById(ERROR_ROWS[index]).getVisibility() == View.VISIBLE ? text(screen, ERROR_TEXTS[index]) : null;
    }
    private static String expectedError(SharingServersActivity screen, int resource) {
        return screen.getString(R.string.sharing_field_error, screen.getString(resource));
    }
    private static SharingServerConfig stored(Application application) throws Exception { return SharedPreferencesUtils.getSharingServerConfig(application); }

    /** The approved labelled pair, written independently of the production code: each label on its own line above its value. */
    private static String pairText(SharingServersActivity screen, SharingServerConfig config) {
        return screen.getString(PAIR_LABELS[0]).trim() + "\n" + config.mailboxUrl() + "\n\n"
                + screen.getString(PAIR_LABELS[1]).trim() + "\n" + config.mailbox().authority() + "\n\n"
                + screen.getString(PAIR_LABELS[2]).trim() + "\n" + config.fileRelay().authority();
    }
    /** The official pair is its own visible, selectable text with the full canonical values, never part of a control's name. */
    private static void assertOfficialAddresses(String name, SharingServersActivity screen) {
        final TextView addresses = screen.findViewById(R.id.sharing_official_addresses);
        assertTrue(name + ": official addresses are shown", shown(screen, R.id.sharing_official_addresses) && addresses.getWidth() > 0 && addresses.getHeight() > 0);
        assertTrue(name + ": official addresses are selectable", addresses.isTextSelectable());
        assertEquals(name + ": the full official values", pairText(screen, SharingServerConfig.official()), addresses.getText().toString());
        assertFalse(name + ": not part of the selector's name", visibleMode(screen).contains(SharingServerConfig.OFFICIAL_FILE_HOST));
    }

    // ---- scenes ----
    @Test public void officialPairLoadsReadOnlyWithItsAddresses() throws Exception {
        run(Scene.OFFICIAL, LOCALES, new int[]{PHONE, FONT200, COMPACT, WIDE, WIDE200}, new Appearance.Mode[]{LIGHT, DARK}, screen -> { },
                (name, screen, application) -> {
            assertEquals(name, R.id.sharing_official, checkedMode(screen));
            for (int id : FIELDS) assertFalse(name + ": official pair is read only", screen.findViewById(id).isEnabled());
            assertEquals(name, SharingServerConfig.OFFICIAL_MAILBOX, text(screen, R.id.sharing_mailbox));
            assertOfficialAddresses(name, screen);
            assertFalse(name + ": the draft's effective panel belongs to a Custom draft", shown(screen, R.id.sharing_effective));
            assertEquals(name, screen.getString(R.string.settings_section_official), visibleMode(screen));
            assertTrue(name, statusIs(screen, R.string.sharing_local_notice));
            assertTrue(name + ": the quiet notice is not shown as a status", !statusShown(screen));
            assertEquals(name + ": the quiet feedback panel is hidden", View.GONE, screen.findViewById(R.id.sharing_status_panel).getVisibility());
            assertTrue(name, screen.findViewById(R.id.sharing_save).isEnabled());
        });
    }

    @Test public void savedCustomPairLoadsEditable() throws Exception {
        run(Scene.CUSTOM, LOCALES, new int[]{PHONE, COMPACT}, new Appearance.Mode[]{LIGHT}, screen -> { }, (name, screen, application) -> {
            assertEquals(name, R.id.sharing_custom, checkedMode(screen));
            assertEquals(name, screen.getString(R.string.settings_section_custom), visibleMode(screen));
            assertEquals(name, "wss://wormhole.example.org:443/v1", text(screen, R.id.sharing_mailbox));
            assertEquals(name, "4001", text(screen, R.id.sharing_port));
            for (int id : FIELDS) assertTrue(name, screen.findViewById(id).isEnabled());
            assertTrue(name, shown(screen, R.id.sharing_effective) && text(screen, R.id.sharing_effective).contains("wormhole.example.org:443"));
            assertTrue(name, screen.findViewById(R.id.sharing_save).isEnabled());
        });
    }

    @Test public void everyInvalidFieldShowsItsOwnErrorAndLocksSave() throws Exception {
        run(Scene.ERRORS, LOCALES, new int[]{PHONE, FONT200, COMPACT, WIDE, WIDE200}, new Appearance.Mode[]{LIGHT, DARK}, screen -> {
            type(screen, R.id.sharing_mailbox, "http://wormhole.example.org/v1");
            type(screen, R.id.sharing_host, "bad host name");
            type(screen, R.id.sharing_port, "70000");
        }, (name, screen, application) -> {
            // updateDraft keeps only the first problem of the pair (the production candidate check); the port is the last typed field.
            // The per-field texts are exercised separately in everyFieldProblemUsesItsOwnLocalizedText.
            final int shownErrors = (fieldError(screen, R.id.sharing_mailbox) == null ? 0 : 1) + (fieldError(screen, R.id.sharing_host) == null ? 0 : 1) + (fieldError(screen, R.id.sharing_port) == null ? 0 : 1);
            assertEquals(name + ": exactly the first invalid field is flagged", 1, shownErrors);
            assertEquals(name, expectedError(screen, R.string.sharing_mailbox_invalid), fieldError(screen, R.id.sharing_mailbox));
            assertTrue(name + ": the flagged field's error row is shown", screen.findViewById(R.id.sharing_mailbox_error_row).getVisibility() == View.VISIBLE);
            assertFalse(name, screen.findViewById(R.id.sharing_save).isEnabled());
            assertEquals(name, screen.getString(R.string.sharing_save_reason_invalid), text(screen, R.id.sharing_save_reason));
            assertEquals(name, screen.getString(R.string.sharing_invalid_pair), text(screen, R.id.sharing_effective));
            assertTrue(name, screen.findViewById(R.id.sharing_restore).isEnabled());
        });
    }

    @Test public void everyFieldProblemUsesItsOwnLocalizedText() throws Exception {
        final String[][] cases = {
                {"mailbox", "ftp://x.example/v1", "ok.example.org", "4001"},
                {"mailbox", "wss://" + "a".repeat(2100) + ".example/v1", "ok.example.org", "4001"},
                {"mailbox", "wss://x.example.i2p/v1", "ok.example.org", "4001"},
                {"host", "wss://x.example/v1", "bad host", "4001"},
                {"host", "wss://x.example/v1", "h".repeat(300), "4001"},
                {"host", "wss://x.example/v1", "x.i2p", "4001"},
                {"port", "wss://x.example/v1", "ok.example.org", "70000"},
                {"port", "wss://x.example/v1", "ok.example.org", "12ab"}};
        final int[] expected = {R.string.sharing_mailbox_invalid, R.string.sharing_mailbox_too_long, R.string.sharing_i2p_unavailable,
                R.string.sharing_host_invalid, R.string.sharing_host_too_long, R.string.sharing_i2p_unavailable, R.string.sharing_port_invalid, R.string.sharing_port_invalid};
        final Application application = ApplicationProvider.getApplicationContext();
        for (String skinName : new String[]{"CLEAR", "ZORRO"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi"); RuntimeEnvironment.setFontScale(1);
            final var selected = Appearance.defaults().select(Appearance.Skin.valueOf(skinName)).mode(LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            prepare(application, Scene.CUSTOM);
            final var controller = Robolectric.buildActivity(SharingServersActivity.class, new Intent(application, SharingServersActivity.class)); controller.setup();
            try {
                final SharingServersActivity screen = controller.get();
                await("load", () -> !statusIs(screen, R.string.sharing_loading));
                for (int i = 0; i < cases.length; i++) {
                    type(screen, R.id.sharing_mailbox, cases[i][1]); type(screen, R.id.sharing_host, cases[i][2]); type(screen, R.id.sharing_port, cases[i][3]);
                    final int field = cases[i][0].equals("mailbox") ? R.id.sharing_mailbox : cases[i][0].equals("host") ? R.id.sharing_host : R.id.sharing_port;
                    assertEquals(skinName + " case " + i, expectedError(screen, expected[i]), fieldError(screen, field));
                    assertFalse(skinName + " case " + i + ": Save locked", screen.findViewById(R.id.sharing_save).isEnabled());
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void corruptRecordIsReportedKeptAndRecoverable() throws Exception {
        run(Scene.LOAD_FAILED, LOCALES, new int[]{PHONE, FONT200, COMPACT}, new Appearance.Mode[]{LIGHT, DARK}, screen -> { }, (name, screen, application) -> {
            assertTrue(name, statusIs(screen, R.string.sharing_load_failed));
            assertTrue(name + ": the failure is shown by the status owner", statusShown(screen));
            assertEquals(name, View.VISIBLE, screen.findViewById(R.id.sharing_status_panel).getVisibility());
            assertEquals(name, R.id.sharing_custom, checkedMode(screen));
            assertEquals(name, screen.getString(R.string.settings_section_custom), visibleMode(screen));
            assertTrue(name + ": Restore stays available", screen.findViewById(R.id.sharing_restore).isEnabled());
            assertEquals(name + ": the unreadable record is untouched", "not a canonical sharing record", new String(Files.readAllBytes(store(application).toPath()), StandardCharsets.US_ASCII));
        });
    }

    @Test public void saveInstallsTheEditedPairAndReportsSaved() throws Exception {
        run(Scene.SAVED, LOCALES, new int[]{PHONE, FONT200, COMPACT, WIDE, WIDE200}, new Appearance.Mode[]{LIGHT, DARK}, screen -> {
            type(screen, R.id.sharing_port, "4002");
            click(screen, R.id.sharing_save);
            await("the real atomic save", () -> statusText(screen).equals(savedText(screen)));
        }, (name, screen, application) -> {
            assertTrue(name + ": this skin's Saved text is shown by the status owner", statusShown(screen) && statusText(screen).equals(savedText(screen)));
            assertEquals(name, 4002, stored(application).fileRelay().port());
            assertEquals(name, SharingServerConfig.Mode.CUSTOM, stored(application).mode());
            assertEquals(name, "4002", text(screen, R.id.sharing_port));
            assertFalse(name + ": no stale pending file", new File(store(application).getPath() + ".pending").exists());
            assertTrue(name + ": Restore and Save/Edit owners are enabled", screen.findViewById(R.id.sharing_restore).isEnabled());
            if (zorro(screen)) assertSavedComposition(name, screen, "transit.example.org:4002");
            else {
                assertTrue(name + ": Clear keeps its form and Save", shown(screen, R.id.sharing_port) && shown(screen, R.id.sharing_save) && screen.findViewById(R.id.sharing_save).isEnabled());
                // (Looked up inside the feedback panel: Clear's wide rail also has a "Saved" destination.)
                TextView heading = textNamed(screen.findViewById(R.id.sharing_status_panel), screen.getString(R.string.sharing_state_saved));
                assertTrue(name + ": Clear's Saved heading is shown above the result", heading != null && heading.isShown()
                        && bounds(heading, content(screen)).bottom <= bounds(statusOwner(screen), content(screen)).top);
            }
        });
    }
    /** The one shown TextView inside {@code root} whose text is exactly {@code text}, or null. */
    private static TextView textNamed(View root, String text) {
        TextView found = null;
        for (View view : views(root)) if (view instanceof TextView candidate && visible(candidate, root) && text.contentEquals(candidate.getText())) {
            assertNull("one view carries " + text, found); found = candidate;
        }
        return found;
    }

    /** The approved saved composition: the saved card with labelled, selectable addresses replaces the form; Edit and Restore sit below it; the Saved speech owns the status. */
    private static void assertSavedComposition(String name, SharingServersActivity screen, String relay) {
        assertTrue(name, shown(screen, R.id.sharing_saved_group));
        assertFalse(name + ": the form is not shown in the saved composition", shown(screen, R.id.sharing_form_group));
        assertFalse(name + ": Save is not shown", shown(screen, R.id.sharing_save));
        assertTrue(name + ": the Saved speech is the status owner", shown(screen, R.id.sharing_status_panel) && statusShown(screen));
        assertTrue(name + ": Restore is shown in the composition", shown(screen, R.id.sharing_restore));
        assertTrue(name, shown(screen, R.id.sharing_edit) && screen.findViewById(R.id.sharing_edit).isEnabled());
        for (int id : SAVED_VALUES) assertTrue(name + ": a saved address is selectable text", ((TextView) screen.findViewById(id)).isTextSelectable());
        assertEquals(name + ": the relay is exactly the canonical authority, no added characters", relay, text(screen, R.id.sharing_saved_relay));
        assertTrue(name, text(screen, R.id.sharing_saved_mailbox).startsWith("wss://") && text(screen, R.id.sharing_saved_mailbox).indexOf('\u200b') < 0);
        // The original arrangement, kept: each label on its own line above its mono value, left aligned with it.
        final View root = content(screen);
        for (int i = 0; i < SAVED_VALUES.length; i++) {
            final View value = screen.findViewById(SAVED_VALUES[i]);
            final ViewGroup parent = (ViewGroup) value.getParent();
            final TextView label = (TextView) parent.getChildAt(parent.indexOfChild(value) - 1);
            assertEquals(name + ": the label above saved value " + i, screen.getString(PAIR_LABELS[i]).trim(), label.getText().toString());
            final Rect labelBox = bounds(label, root), valueBox = bounds(value, root);
            assertTrue(name + ": label " + labelBox + " is above its value " + valueBox, labelBox.bottom <= valueBox.top && labelBox.left == valueBox.left && visible(label, content(screen)));
        }
        // Edit sits above Restore with the approved gap.
        final View edit = screen.findViewById(R.id.sharing_edit), restore = screen.findViewById(R.id.sharing_restore);
        assertTrue(name + ": Restore follows Edit below it", bounds(restore, root).top >= bounds(edit, root).bottom);
        // The provider, privacy, matching and purpose statements stay reachable from the saved composition: in its contextual Info.
        View info = null;
        for (View view : views(screen.findViewById(R.id.sharing_status_panel))) if (view instanceof ImageButton button && button.isShown()) info = button;
        assertNotNull(name + ": the Saved speech offers Info", info);
        info.performClick(); pump();
        final var presentation = presentation(screen); assertEquals("server-info", presentation.ui.modal);
        dialogLayout(presentation.ui.dialog);
        final String all = SettingsSectionsHostTest.text(presentation.ui.dialog.getWindow().getDecorView());
        // Zorro speaks the lead sentence of the provider statement and shows the rest under its heading: every sentence must be present.
        for (int resource : new int[]{R.string.settings_section_provider_info, R.string.sharing_privacy_help, R.string.sharing_matching_help, R.string.sharing_roles_help})
            for (String sentence : screen.getString(resource).split("\\n|(?<=\\.) ")) assertTrue(name + ": statement is in Info: '" + sentence + "' in '" + all + "'", all.contains(sentence));
        TextView close = closeButton(screen); assertNotNull(close); close.performClick(); pump();
        assertNull(name + ": Close leaves Info", presentation.ui.dialog);
    }

    @Test public void zorroSavedCompositionKeepsEditRestoreAndSurvivesRecreation() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi"); RuntimeEnvironment.setFontScale(1);
        final var selected = Appearance.defaults().select(Appearance.Skin.ZORRO).mode(LIGHT);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
        prepare(application, Scene.CUSTOM);
        var controller = Robolectric.buildActivity(SharingServersActivity.class, new Intent(application, SharingServersActivity.class)); controller.setup();
        try {
            var screen = controller.get();
            await("load", () -> !statusIs(screen, R.string.sharing_loading));
            layOut(screen, Math.round(411 * screen.getResources().getDisplayMetrics().density), Math.round(891 * screen.getResources().getDisplayMetrics().density));
            assertTrue("opening shows the form, never the saved composition", shown(screen, R.id.sharing_form_group) && !shown(screen, R.id.sharing_saved_group));
            type(screen, R.id.sharing_port, "4002"); click(screen, R.id.sharing_save);
            await("save", () -> statusText(screen).equals(savedText(screen)));
            assertSavedComposition("saved", screen, "transit.example.org:4002");
            // Recreation keeps the saved composition without writing or re-reading a different pair.
            controller = controller.recreate();
            final var again = controller.get();
            await("reload", () -> !statusIs(again, R.string.sharing_loading));
            assertSavedComposition("recreated", again, "transit.example.org:4002");
            assertEquals(savedText(again), statusText(again));
            assertEquals(4002, stored(application).fileRelay().port());
            // Edit returns to the same form and draft through the existing owners; nothing is saved by it.
            click(again, R.id.sharing_edit);
            assertTrue(shown(again, R.id.sharing_form_group) && shown(again, R.id.sharing_save) && !shown(again, R.id.sharing_saved_group));
            assertEquals("4002", text(again, R.id.sharing_port));
            assertTrue(statusIs(again, R.string.sharing_draft_notice));
            assertTrue("Restore is back in its form position", shown(again, R.id.sharing_restore) && isInside(again.findViewById(R.id.sharing_restore), again.findViewById(R.id.sharing_restore_home)));
            // Edit, change, Save again: the composition returns with the new pair.
            type(again, R.id.sharing_port, "4003"); click(again, R.id.sharing_save);
            await("second save", () -> statusText(again).equals(savedText(again)));
            assertSavedComposition("second", again, "transit.example.org:4003");
            // Restore from the saved composition uses the same gate/worker and shows the official pair composition.
            click(again, R.id.sharing_restore);
            await("restore", () -> statusText(again).equals(savedText(again)) && shown(again, R.id.sharing_saved_group));
            assertEquals(SharingServerConfig.Mode.OFFICIAL, stored(application).mode());
            assertSavedComposition("restored", again, SharingServerConfig.official().fileRelay().authority());
        } finally { controller.pause().stop().destroy(); }
    }

    /** The mode is chosen through the visible selector in both skins; the Custom panel holds the original fields; choosing never writes. */
    @Test public void customPanelHoldsTheFieldsAndTheVisibleSelectorKeepsMutualExclusion() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            final View panel = screen.findViewById(R.id.sharing_custom_card);
            assertTrue("the Custom panel is shown for a Custom draft", shown(screen, R.id.sharing_custom_card)); assertTrue(panel.isActivated());
            for (int id : concat(FIELDS, ERROR_ROWS)) assertTrue("the custom panel holds " + id, isInside(screen.findViewById(id), panel));
            assertFalse("the backing mode radios are not offered as controls", shown(screen, R.id.sharing_custom) || shown(screen, R.id.sharing_official));
            assertEquals(R.id.sharing_custom, checkedMode(screen));
            choose(screen, false);
            assertEquals(R.id.sharing_official, checkedMode(screen)); assertFalse(panel.isActivated());
            assertFalse("official fields are read only", screen.findViewById(R.id.sharing_mailbox).isEnabled());
            assertEquals(skin, pairText(screen, SharingServerConfig.official()), text(screen, R.id.sharing_official_addresses));
            choose(screen, true);
            assertEquals(R.id.sharing_custom, checkedMode(screen)); assertTrue(panel.isActivated());
            assertTrue(screen.findViewById(R.id.sharing_mailbox).isEnabled());
            assertEquals("choosing modes never writes", SharingServerConfig.Mode.CUSTOM, stored(application).mode());
            assertEquals("transit.example.org", stored(application).fileRelay().host());
        });
    }

    /** Opens the real Activity in one skin on a fresh record and hands it to the body (both skins, light, phone, en). */
    private interface Body { void run(String skin, SharingServersActivity screen, Application application) throws Exception; }
    private void inBothSkins(Scene scene, Body body) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String skinName : new String[]{"CLEAR", "ZORRO"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi"); RuntimeEnvironment.setFontScale(1);
            final var selected = Appearance.defaults().select(Appearance.Skin.valueOf(skinName)).mode(LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            prepare(application, scene);
            if (scene == Scene.PENDING) held = SharingServerSaveGate.tryAcquire();
            final var controller = Robolectric.buildActivity(SharingServersActivity.class, new Intent(application, SharingServersActivity.class)); controller.setup();
            try {
                final SharingServersActivity screen = controller.get();
                await("load", () -> !statusIs(screen, R.string.sharing_loading));
                body.run(skinName, screen, application);
            } finally { controller.pause().stop().destroy(); if (held != null) { held.close(); held = null; } }
        }
    }

    /** F1: the user chooses Official -> Custom through the visible selector, then Save installs CUSTOM with the values on screen. */
    @Test public void officialThenCustomChosenThenSaveInstallsCustomInBothSkins() throws Exception {
        inBothSkins(Scene.OFFICIAL, (skin, screen, application) -> {
            assertEquals(skin, SharingServerConfig.Mode.OFFICIAL, stored(application).mode());
            assertEquals(skin, R.id.sharing_official, checkedMode(screen));
            choose(screen, true);
            assertEquals(skin + ": Custom is the one held mode", R.id.sharing_custom, checkedMode(screen));
            assertTrue(skin + ": fields are editable in Custom", screen.findViewById(R.id.sharing_mailbox).isEnabled());
            assertEquals(skin + ": the fields keep the official pair text the user sees", SharingServerConfig.OFFICIAL_MAILBOX, text(screen, R.id.sharing_mailbox));
            assertTrue(skin + ": Save is enabled", screen.findViewById(R.id.sharing_save).isEnabled());
            click(screen, R.id.sharing_save);
            await("save", () -> statusText(screen).equals(savedText(screen)));
            final SharingServerConfig installed = stored(application);
            assertEquals(skin + ": the installed mode is what the user chose", SharingServerConfig.Mode.CUSTOM, installed.mode());
            assertEquals(skin, SharingServerConfig.OFFICIAL_MAILBOX, installed.mailboxUrl());
            assertEquals(skin, SharingServerConfig.OFFICIAL_FILE_HOST, installed.fileRelay().host());
            assertEquals(skin, SharingServerConfig.OFFICIAL_FILE_PORT, installed.fileRelay().port());
        });
    }

    /** F1, from a stored Custom pair: Custom -> Official -> Custom (the user's last choice wins) and the reverse direction. */
    @Test public void everyChosenOrderInstallsTheLastChosenMode() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            choose(screen, false);
            choose(screen, true);
            assertEquals(skin, R.id.sharing_custom, checkedMode(screen));
            click(screen, R.id.sharing_save);
            await("save custom", () -> statusText(screen).equals(savedText(screen)));
            assertEquals(skin, SharingServerConfig.Mode.CUSTOM, stored(application).mode());
            if (zorro(screen)) click(screen, R.id.sharing_edit);
            choose(screen, false);
            assertEquals(skin, R.id.sharing_official, checkedMode(screen));
            assertFalse(skin + ": official fields are read only", screen.findViewById(R.id.sharing_mailbox).isEnabled());
            assertTrue(skin, text(screen, R.id.sharing_effective).contains(SharingServerConfig.OFFICIAL_MAILBOX));
            click(screen, R.id.sharing_save);
            await("save official", () -> statusText(screen).equals(savedText(screen)));
            assertEquals(skin, SharingServerConfig.Mode.OFFICIAL, stored(application).mode());
        });
    }

    /** F2, in the approved composition: the official pair is its own selectable text while the draft is Official (also after a failed read the draft turns Custom); a Custom draft shows its own effective addresses. */
    @Test public void officialAddressesStayVisibleAndSelectableWhileOfficialAndACustomDraftShowsItsOwn() throws Exception {
        for (Scene scene : new Scene[]{Scene.CUSTOM, Scene.LOAD_FAILED}) inBothSkins(scene, (skin, screen, application) -> {
            final String name = skin + "/" + scene;
            layOut(screen, Math.round(411 * screen.getResources().getDisplayMetrics().density), Math.round(891 * screen.getResources().getDisplayMetrics().density));
            assertEquals(name, R.id.sharing_custom, checkedMode(screen));
            assertTrue(name + ": a Custom draft shows its effective addresses, not the official card", shown(screen, R.id.sharing_effective) && !shown(screen, R.id.sharing_official_addresses));
            final String typed = text(screen, R.id.sharing_mailbox);
            choose(screen, false);
            assertOfficialAddresses(name, screen);
            for (String value : new String[]{"wss://relay.magic-wormhole.io:443/v1", "relay.magic-wormhole.io:443", "transit.magic-wormhole.io:4001"})
                assertTrue(name + ": shows " + value, text(screen, R.id.sharing_official_addresses).contains(value));
            choose(screen, true);
            assertEquals(name + ": back on Custom", R.id.sharing_custom, checkedMode(screen));
            assertEquals(name + ": Custom keeps its draft, including an empty field", typed, text(screen, R.id.sharing_mailbox));
        });
    }

    /** F3: the visible selector is one single-choice collection (2x1, indexed rows, selected = checked) in both skins. */
    @Test public void theVisibleSelectorIsOneSingleChoiceGroupInBothSkins() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            for (boolean customChosen : new boolean[]{true, false, true}) {
                screen.findViewById(R.id.sharing_selector).performClick(); pump();
                final RadioGroup group = sheet(screen); assertNotNull(skin, group);
                assertTrue(skin + ": the group is part of the accessibility tree", group.isImportantForAccessibility());
                final var groupInfo = group.createAccessibilityNodeInfo();
                assertEquals(skin, android.widget.RadioGroup.class.getName(), groupInfo.getClassName().toString());
                assertNotNull(skin, groupInfo.getCollectionInfo());
                assertEquals(skin + ": rows", 2, groupInfo.getCollectionInfo().getRowCount());
                assertEquals(skin + ": columns", 1, groupInfo.getCollectionInfo().getColumnCount());
                assertEquals(skin + ": single selection", android.view.accessibility.AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE, groupInfo.getCollectionInfo().getSelectionMode());
                // The sheet holds the draft's row before anything is tapped.
                final int draftRow = draftCustom(screen) ? 1 : 0;
                for (int row = 0; row < 2; row++) {
                    final var info = group.getChildAt(row).createAccessibilityNodeInfo();
                    assertNotNull(skin + ": row " + row, info.getCollectionItemInfo());
                    assertEquals(skin + ": row index", row, info.getCollectionItemInfo().getRowIndex());
                    assertEquals(skin + ": column index", 0, info.getCollectionItemInfo().getColumnIndex());
                    assertEquals(skin + ": row span", 1, info.getCollectionItemInfo().getRowSpan());
                    assertEquals(skin + ": selected = the draft's row", row == draftRow, info.getCollectionItemInfo().isSelected());
                    assertEquals(skin + ": checked = the draft's row", row == draftRow, info.isChecked());
                    final CharSequence radioName = info.getText() != null && info.getText().length() > 0 ? info.getText() : info.getContentDescription();
                    assertTrue(skin + ": the radio keeps its own name", radioName != null && radioName.toString().startsWith(screen.getString(row == 0 ? R.string.settings_section_official : R.string.settings_section_custom)));
                }
                // Tapping a row applies that choice and closes the sheet.
                group.getChildAt(customChosen ? 1 : 0).performClick(); pump();
                if (customChosen == (draftRow == 1)) { TextView close = closeButton(screen); assertNotNull(close); close.performClick(); pump(); }
                assertNull(skin + ": the sheet is closed", presentation(screen).ui.dialog);
                assertEquals(skin + ": the tapped row is the held mode", customChosen, draftCustom(screen));
            }
        });
    }

    /** N9: a recreated saved composition is shown only while it is still the installed pair; a different stored pair leaves the kept draft in the form. */
    @Test public void recreatedSavedCompositionNeverShowsAPairThatIsNoLongerInstalled() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi"); RuntimeEnvironment.setFontScale(1);
        final var selected = Appearance.defaults().select(Appearance.Skin.ZORRO).mode(LIGHT);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
        prepare(application, Scene.CUSTOM);
        var controller = Robolectric.buildActivity(SharingServersActivity.class, new Intent(application, SharingServersActivity.class)); controller.setup();
        try {
            final var screen = controller.get();
            await("load", () -> !statusIs(screen, R.string.sharing_loading));
            type(screen, R.id.sharing_port, "4002"); click(screen, R.id.sharing_save);
            await("save", () -> statusText(screen).equals(savedText(screen)));
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(application, SharingServerConfig.custom("wss://wormhole.example.org/v1", "transit.example.org", "4003"))); // another writer
            controller = controller.recreate();
            final var again = controller.get();
            await("reload", () -> !statusIs(again, R.string.sharing_loading));
            layOut(again, Math.round(411 * again.getResources().getDisplayMetrics().density), Math.round(891 * again.getResources().getDisplayMetrics().density));
            assertFalse("the superseded pair is not presented as Saved", shown(again, R.id.sharing_saved_group));
            assertTrue(shown(again, R.id.sharing_form_group));
            assertEquals("the kept draft is untouched", "4002", text(again, R.id.sharing_port));
            assertEquals("nothing was written", 4003, stored(application).fileRelay().port());
        } finally { controller.pause().stop().destroy(); }
    }

    /** N1: a recreated saved composition never survives a failed read of the store; the failure and the kept draft are shown. */
    @Test public void recreatedSavedCompositionShowsACurrentReadFailureAndKeepsTheDraft() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi"); RuntimeEnvironment.setFontScale(1);
        final var selected = Appearance.defaults().select(Appearance.Skin.ZORRO).mode(LIGHT);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
        prepare(application, Scene.CUSTOM);
        var controller = Robolectric.buildActivity(SharingServersActivity.class, new Intent(application, SharingServersActivity.class)); controller.setup();
        try {
            var screen = controller.get();
            await("load", () -> !statusIs(screen, R.string.sharing_loading));
            type(screen, R.id.sharing_port, "4002"); click(screen, R.id.sharing_save);
            await("save", () -> statusText(screen).equals(savedText(screen)));
            assertSavedComposition("saved", screen, "transit.example.org:4002");
            // The record becomes unreadable while the screen is away.
            Files.write(store(application).toPath(), "not a canonical sharing record".getBytes(StandardCharsets.US_ASCII));
            controller = controller.recreate();
            final var again = controller.get();
            await("failed reload", () -> !statusIs(again, R.string.sharing_loading));
            layOut(again, Math.round(411 * again.getResources().getDisplayMetrics().density), Math.round(891 * again.getResources().getDisplayMetrics().density));
            assertTrue("the current failure is shown", statusIs(again, R.string.sharing_load_failed) && statusShown(again));
            assertTrue("the form with the kept draft, not Saved", shown(again, R.id.sharing_form_group) && !shown(again, R.id.sharing_saved_group) && shown(again, R.id.sharing_status_panel));
            assertEquals("4002", text(again, R.id.sharing_port));
            assertEquals(R.id.sharing_custom, checkedMode(again));
            assertTrue("Restore stays available", again.findViewById(R.id.sharing_restore).isEnabled());
            assertEquals("nothing was written or replayed", "not a canonical sharing record", new String(Files.readAllBytes(store(application).toPath()), StandardCharsets.US_ASCII));
        } finally { controller.pause().stop().destroy(); }
    }

    /** N3: the approved short local-change note is on screen exactly once; the complete statement is in Info, once; neither is a status. */
    @Test public void theLocalChangeNoteIsShownOnce() throws Exception {
        inBothSkins(Scene.OFFICIAL, (skin, screen, application) -> {
            layOut(screen, Math.round(411 * screen.getResources().getDisplayMetrics().density), Math.round(891 * screen.getResources().getDisplayMetrics().density));
            int copies = 0;
            for (View v : views(content(screen))) if (v instanceof TextView tv && visible(v, content(screen)) && tv.getText().toString().equals(screen.getString(R.string.settings_section_local))) copies++;
            assertEquals(skin + ": the local-change note is on screen exactly once", 1, copies);
            assertTrue(skin, statusIs(screen, R.string.sharing_local_notice));
            assertFalse(skin + ": the note is not repeated as a status", statusShown(screen));
            int statements = 0;
            for (View v : views(content(screen))) if (v instanceof TextView tv && visible(v, content(screen)) && tv.getText().toString().equals(screen.getString(R.string.sharing_local_notice))) statements++;
            assertEquals(skin + ": the complete statement is not on the page", 0, statements);
            presentation(screen).info(); pump(); dialogLayout(presentation(screen).ui.dialog);
            final String all = SettingsSectionsHostTest.text(presentation(screen).ui.dialog.getWindow().getDecorView());
            assertEquals(skin + ": the complete statement is in Info once", 1, all.split(java.util.regex.Pattern.quote(screen.getString(R.string.sharing_local_notice)), -1).length - 1);
            TextView close = closeButton(screen); assertNotNull(close); close.performClick(); pump();
            assertNull(presentation(screen).ui.dialog);
        });
    }

    /** N4: Clear's disabled Save keeps the design's check glyph for invalid input and the hourglass only for a pending step. */
    @Test public void clearDisabledSaveIconFollowsItsReason() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            if (zorro(screen)) return;
            type(screen, R.id.sharing_port, "70000");
            assertFalse(screen.findViewById(R.id.sharing_save).isEnabled());
            assertSameDrawable("invalid input shows the check", R.drawable.b_ic_check, ((MaterialButton) screen.findViewById(R.id.sharing_save)).getIcon(), screen);
            type(screen, R.id.sharing_port, "4002");
            assertTrue("a valid draft enables Save", screen.findViewById(R.id.sharing_save).isEnabled());
            held = SharingServerSaveGate.tryAcquire(); // a real lease held elsewhere: the gate's own observer re-evaluates the controls
            await("pending", () -> statusIs(screen, R.string.sharing_save_pending));
            assertSameDrawable("a pending step shows the hourglass", R.drawable.b_ic_hourglass, ((MaterialButton) screen.findViewById(R.id.sharing_save)).getIcon(), screen);
        });
    }
    private static void assertSameDrawable(String what, int resource, android.graphics.drawable.Drawable actual, SharingServersActivity screen) {
        assertNotNull(what, actual);
        final var expected = screen.getDrawable(resource);
        // Drawable instances never share a state object on the host: compare what is drawn.
        final Bitmap a = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888), b = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        expected.mutate().setBounds(0, 0, 48, 48); expected.setTint(0xff000000); expected.draw(new Canvas(a));
        actual.mutate().setBounds(0, 0, 48, 48); actual.setTint(0xff000000); actual.draw(new Canvas(b));
        assertTrue(what, a.sameAs(b));
        final Bitmap other = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        final var hourglass = screen.getDrawable(R.drawable.b_ic_hourglass).mutate(); hourglass.setBounds(0, 0, 48, 48); hourglass.setTint(0xff000000); hourglass.draw(new Canvas(other));
        final var check = screen.getDrawable(R.drawable.b_ic_check).mutate(); final Bitmap checkBits = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888); check.setBounds(0, 0, 48, 48); check.setTint(0xff000000); check.draw(new Canvas(checkBits));
        assertFalse("the two glyphs are drawn differently, so the comparison can tell them apart", other.sameAs(checkBits));
    }

    @Test public void failedRestoreKeepsTheEntireCustomDraftAndSelection() throws Exception {
        inBothSkins(Scene.SAVE_FAILED, (skin, screen, application) -> {
            type(screen, R.id.sharing_mailbox, "wss://draft.example/path");
            type(screen, R.id.sharing_host, "other.example");
            type(screen, R.id.sharing_port, "4x01");
            final EditText port = screen.findViewById(R.id.sharing_port);
            port.setSelection(1, 3);
            choose(screen, false);
            assertTrue(screen.findViewById(R.id.sharing_save).isEnabled());
            choose(screen, true);
            assertFalse(screen.findViewById(R.id.sharing_save).isEnabled());
            click(screen, R.id.sharing_restore);
            await("restore failed", () -> statusIs(screen, R.string.sharing_save_failed));
            assertTrue(draftCustom(screen));
            assertEquals("wss://draft.example/path", text(screen, R.id.sharing_mailbox));
            assertEquals("other.example", text(screen, R.id.sharing_host));
            assertEquals("4x01", port.getText().toString());
            assertEquals(1, port.getSelectionStart());
            assertEquals(3, port.getSelectionEnd());
            assertEquals("transit.example.org", stored(application).fileRelay().host());
        });
    }

    @Test public void unavailableStorageKeepsThePreviousPairAndTheDraft() throws Exception {
        run(Scene.SAVE_FAILED, new String[]{"en", "cs", "es", "ru"}, new int[]{PHONE, FONT200}, new Appearance.Mode[]{DARK}, screen -> {
            type(screen, R.id.sharing_port, "4002");
            click(screen, R.id.sharing_save);
            await("the failed save", () -> statusIs(screen, R.string.sharing_save_failed));
        }, (name, screen, application) -> {
            assertTrue(name + ": the failure is shown by the status owner", statusShown(screen));
            assertEquals(name + ": the previous atomic record is still authority", 4001, stored(application).fileRelay().port());
            assertEquals(name + ": the draft stays for retry", "4002", text(screen, R.id.sharing_port));
            assertTrue(name + ": Save is available again", screen.findViewById(R.id.sharing_save).isEnabled());
            assertFalse(name + ": the gate is free", SharingServerSaveGate.isBusy());
            if (zorro(screen)) assertTrue(name + ": a failure is shown in the form, not as a saved composition", shown(screen, R.id.sharing_form_group) && !shown(screen, R.id.sharing_saved_group));
        });
    }

    @Test public void aSaveHeldByAnotherInstanceDisablesSaveAndRestoreWithAReason() throws Exception {
        run(Scene.PENDING, new String[]{"en", "ru"}, new int[]{PHONE, COMPACT}, new Appearance.Mode[]{LIGHT, DARK}, screen -> { }, (name, screen, application) -> {
            assertTrue(name, statusIs(screen, R.string.sharing_save_pending));
            assertTrue(name + ": the pending step is shown by the status owner", statusShown(screen));
            assertFalse(name, screen.findViewById(R.id.sharing_save).isEnabled());
            assertFalse(name, screen.findViewById(R.id.sharing_restore).isEnabled());
            assertEquals(name, screen.getString(R.string.sharing_save_reason_wait), text(screen, R.id.sharing_save_reason));
            assertTrue(name + ": the draft stays editable while waiting", screen.findViewById(R.id.sharing_mailbox).isEnabled());
        });
    }

    // ---- commands and lifecycle on the real Activity ----
    @Test public void commandsReachTheirOwnersAndLifecycleKeepsTheDraft() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String skinName : new String[]{"CLEAR", "ZORRO"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi"); RuntimeEnvironment.setFontScale(1);
            final var selected = Appearance.defaults().select(Appearance.Skin.valueOf(skinName)).mode(LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            prepare(application, Scene.CUSTOM);
            var controller = Robolectric.buildActivity(SharingServersActivity.class, new Intent(application, SharingServersActivity.class)); controller.setup();
            try {
                var screen = controller.get();
                await("load", () -> !statusIs(screen, R.string.sharing_loading));
                // Opening and editing never write.
                type(screen, R.id.sharing_mailbox, "wss://draft.example/v1");
                assertEquals(skinName, 4001, stored(application).fileRelay().port());
                assertEquals(skinName, "wss://wormhole.example.org:443/v1", stored(application).mailboxUrl());
                // Recreation keeps the unsaved draft (restored from the saved state) without reading it back from storage.
                controller = controller.recreate();
                final var again = controller.get();
                await("reload after recreate", () -> !statusIs(again, R.string.sharing_loading));
                assertEquals(skinName, "wss://draft.example/v1", text(again, R.id.sharing_mailbox));
                // Only the effective pair changes. Restore is available from the Custom form.
                choose(again, false);
                assertTrue(text(again, R.id.sharing_official_addresses).contains(SharingServerConfig.OFFICIAL_MAILBOX));
                assertFalse(skinName, again.findViewById(R.id.sharing_mailbox).isEnabled());
                assertEquals(skinName, SharingServerConfig.Mode.CUSTOM, stored(application).mode());
                choose(again, true);
                assertEquals("wss://draft.example/v1", text(again, R.id.sharing_mailbox));
                // Restore official defaults goes through the same gate and installs the official pair.
                click(again, R.id.sharing_restore);
                await("restore", () -> statusText(again).equals(savedText(again)));
                assertEquals(skinName, SharingServerConfig.Mode.OFFICIAL, stored(application).mode());
                // Back finishes the screen.
                click(again, R.id.sharing_back);
                assertTrue(skinName, again.isFinishing());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void settingsRowOpensTheScreenWithoutAnyOperation() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        final var controller = Robolectric.buildActivity(SettingsActivity.class, new Intent(application, SettingsActivity.class)); controller.setup();
        try {
            final SettingsActivity settings = controller.get();
            settings.findViewById(R.id.sharing_servers_open).performClick();
            final Intent started = Shadows.shadowOf(settings).getNextStartedActivity();
            assertNotNull(started);
            assertEquals(new ComponentName(settings, SharingServersActivity.class), started.getComponent());
        } finally { controller.pause().stop().destroy(); }
    }

    // ---- address text leaves the view byte exact; the width-aware line breaking sweep is in AddressWrapWidthHostTest ----
    // ---- R1: a valid long address (v3 onion label 56, DNS label 63) wraps by its own characters when a legal piece cannot fit ----
    private static final String ONION = "aaaqeayeaudaocajbifqydiob4ibceqtcqkrmfyydenbwha5dyp3kead"; // 56 characters, valid v3 identity and checksum
    private static final String LABEL63 = "abcdefghij0123456789".repeat(4).substring(0, 63);
    private static final String LONG_MAILBOX = "wss://" + ONION + ".onion/v1", LONG_HOST = LABEL63 + ".example.org";
    /** The canonical form the Activity shows and stores: the default port is explicit. */
    private static final String LONG_MAILBOX_CANONICAL = "wss://" + ONION + ".onion:443/v1";
    private static void typeLong(SharingServersActivity screen) {
        type(screen, R.id.sharing_mailbox, LONG_MAILBOX); type(screen, R.id.sharing_host, LONG_HOST); type(screen, R.id.sharing_port, "4001");
    }
    private static int oversizePieces(TextView tv) {
        int count = 0;
        final String text = tv.getText().toString();
        int i = 0;
        while (i < text.length()) {
            if (Character.isWhitespace(text.charAt(i))) { i++; continue; }
            int end = i;
            while (end < text.length() && !Character.isWhitespace(text.charAt(end))) end++;
            final String token = text.substring(i, end);
            int from = 0;
            final int[] cuts = AddressWrap.cuts(token);
            for (int k = 0; k <= cuts.length; k++) {
                final int to = k == cuts.length ? token.length() : cuts[k];
                if (Math.ceil(tv.getPaint().measureText(token, from, to)) > available(tv)) count++;
                from = to;
            }
            i = end;
        }
        return count;
    }
    /** The two long values in Custom: Save stays enabled (both are valid), and every address view lies inside its box with all characters. */
    @Test public void validLongOnionAndDnsLabelAddressesAreNeverClippedInAnyProfileOrSkin() throws Exception {
        run(Scene.CUSTOM, "custom-longhost", LOCALES, new int[]{PHONE, FONT200, COMPACT, WIDE, WIDE200}, new Appearance.Mode[]{LIGHT}, ActualSharingServersHostTest::typeLong, (name, screen, application) -> {
            assertTrue(name + ": the long pair is valid", screen.findViewById(R.id.sharing_save).isEnabled());
            assertNull(name, fieldError(screen, R.id.sharing_mailbox)); assertNull(name, fieldError(screen, R.id.sharing_host));
            final TextView effective = screen.findViewById(R.id.sharing_effective);
            assertTrue(name + ": the onion appears in full", effective.getText().toString().contains(LONG_MAILBOX_CANONICAL));
            assertTrue(name + ": the DNS label appears in full", effective.getText().toString().contains(LABEL63 + ".example.org:4001"));
            if (!name.endsWith("wide")) assertTrue(name + ": the case is real, a legal piece is wider than the box", oversizePieces(effective) >= 2);
            assertTrue(name, clipped(effective).isEmpty()); assertEquals(name, 0, inkBeyond(effective));
            synchronized (METRICS) { METRICS.add(name + " long-address effective oversize pieces " + oversizePieces(effective) + " lines " + effective.getLayout().getLineCount()); }
        });
    }
    @Test public void validLongAddressesInZorroSavedCompositionAreNeverClipped() throws Exception {
        run(Scene.SAVED, "saved-longhost", new String[]{"en", "ru"}, new int[]{PHONE, FONT200, COMPACT, WIDE, WIDE200}, new Appearance.Mode[]{LIGHT, DARK}, screen -> {
            typeLong(screen); click(screen, R.id.sharing_save); await("the real atomic save", () -> statusText(screen).equals(savedText(screen)));
        }, (name, screen, application) -> {
            assertEquals(name, 4001, stored(application).fileRelay().port());
            assertEquals(name, LABEL63 + ".example.org", stored(application).fileRelay().host());
            if (!zorro(screen)) {
                assertTrue(name + ": Clear keeps the draft's long values on screen", shown(screen, R.id.sharing_effective) && text(screen, R.id.sharing_effective).contains(LABEL63 + ".example.org:4001"));
                return;
            }
            assertTrue(name, shown(screen, R.id.sharing_saved_group));
            for (int id : SAVED_VALUES) {
                final TextView value = screen.findViewById(id);
                assertTrue(name + ": " + id(screen, value) + " has no clipped or lost characters " + clipped(value), clipped(value).isEmpty());
                assertEquals(name + ": " + id(screen, value), 0, inkBeyond(value));
            }
            assertEquals(name, LONG_MAILBOX_CANONICAL, text(screen, R.id.sharing_saved_mailbox));
            assertEquals(name, ONION + ".onion:443", text(screen, R.id.sharing_saved_mailbox_host));
            assertEquals(name, LABEL63 + ".example.org:4001", text(screen, R.id.sharing_saved_relay));
        });
    }
    /** Canonical bytes, partial selection, Copy, Share, process-text and accessibility are unchanged when the fallback is in use. */
    @Test public void longAddressFallbackKeepsCanonicalBytesAndPartialSelection() throws Exception {
        run(Scene.SAVED, "saved-longhost-b", new String[]{"en"}, new int[]{COMPACT, PHONE}, new Appearance.Mode[]{LIGHT}, screen -> {
            typeLong(screen); click(screen, R.id.sharing_save); await("the real atomic save", () -> statusText(screen).equals(savedText(screen)));
        }, (name, screen, application) -> {
            final SharingServerConfig config = stored(application);
            if (zorro(screen)) {
                assertTrue(name + ": the case is real, a legal piece is wider than the box", oversizePieces(screen.findViewById(R.id.sharing_saved_mailbox)) >= 1);
                assertExternalBytes(name + " saved mailbox", application, screen.findViewById(R.id.sharing_saved_mailbox), config.mailboxUrl(), 1);
                assertExternalBytes(name + " saved host", application, screen.findViewById(R.id.sharing_saved_mailbox_host), config.mailbox().authority(), 1);
                assertExternalBytes(name + " saved relay", application, screen.findViewById(R.id.sharing_saved_relay), config.fileRelay().authority(), 1);
            } else {
                assertTrue(name + ": the case is real, a legal piece is wider than the box", oversizePieces(screen.findViewById(R.id.sharing_effective)) >= 1);
                assertExternalBytes(name + " effective", application, screen.findViewById(R.id.sharing_effective), pairText(screen, config), 1);
            }
        });
    }

    // ---- R2: the original app's input limits, IME and state attributes ----
    @Test public void fieldsKeepTheOriginalLimitsExtractUiSaveStateAndLineCounts() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            final int[] ids = FIELDS;
            final int[] limits = {2050, 257, 2050};
            final android.util.SparseArray<android.os.Parcelable> saved = new android.util.SparseArray<>();
            screen.getWindow().getDecorView().saveHierarchyState(saved);
            for (int i = 0; i < ids.length; i++) {
                final EditText field = screen.findViewById(ids[i]);
                final String what = skin + " " + id(screen, field);
                int max = -1, filters = 0;
                for (android.text.InputFilter filter : field.getFilters()) if (filter instanceof android.text.InputFilter.LengthFilter length) { max = length.getMax(); filters++; }
                assertEquals(what + ": one length filter", 1, filters);
                assertEquals(what + ": the original maxLength", limits[i], max);
                assertTrue(what + ": no extract UI", (field.getImeOptions() & android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI) != 0);
                assertFalse(what + ": saveEnabled=false (the Activity owns draft state)", field.isSaveEnabled());
                assertNull(what + ": the field writes nothing into the view hierarchy state", saved.get(ids[i]));
                if (i < 2) {
                    // Compact boxes: one line to start with (C4-2 of cycle 4: no blank reserved line); growth is tested separately.
                    assertTrue(what + ": no reserved minimum height in lines (" + field.getMinLines() + ")", field.getMinLines() <= 1); assertEquals(what + ": maxLines", 4, field.getMaxLines());
                    assertTrue(what + ": multi-line URI input", (field.getInputType() & android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0);
                } else {
                    assertEquals(what + ": the port is one line", 1, field.getMaxLines());
                    assertTrue(what + ": the port has no minimum lines of its own (" + field.getMinLines() + ")", field.getMinLines() <= 1);
                }
            }
            assertTrue(skin + ": positive control, other views do write hierarchy state", saved.size() > 0);
        });
    }
    /** C4-1: the compact boxes start as one line and grow when the value needs it; the text stays whole, editable and inspectable up to the 4-line cap. */
    @Test public void compactFieldsStartAsOneLineAndGrowForLongValuesInBothSkins() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            final int w = Math.round(411 * screen.getResources().getDisplayMetrics().density), h = Math.round(891 * screen.getResources().getDisplayMetrics().density);
            final String[] values = {"wss://" + ONION + ".onion/v1", LABEL63 + "." + LABEL63 + "." + LABEL63 + ".example.org", null};
            final int[] ids = {R.id.sharing_mailbox, R.id.sharing_host};
            final int[] limits = {2050, 257};
            for (int i = 0; i < ids.length; i++) {
                type(screen, R.id.sharing_mailbox, "wss://relay.example/v1"); type(screen, R.id.sharing_host, "file.example"); type(screen, R.id.sharing_port, "4001");
                layOut(screen, w, h);
                final EditText field = screen.findViewById(ids[i]);
                final String what = skin + " " + id(screen, field);
                assertEquals(what + ": a short value is one line", 1, field.getLayout().getLineCount());
                final int oneLine = field.getHeight();
                assertTrue(what + ": initial box is a single-line box (" + oneLine + ")", oneLine < field.getLineHeight() * 2 + field.getCompoundPaddingTop() + field.getCompoundPaddingBottom());
                // A value of several lines.
                final String longer = values[i].substring(0, Math.min(values[i].length(), 100));
                field.setText(longer); pump(); layOut(screen, w, h);
                assertTrue(what + ": grows to several lines (" + field.getLayout().getLineCount() + ")", field.getLayout().getLineCount() >= 2 && field.getLayout().getLineCount() <= 4);
                assertTrue(what + ": the box grew (" + oneLine + " -> " + field.getHeight() + ")", field.getHeight() > oneLine);
                assertEquals(what + ": every character is in the laid out lines", longer.length(), field.getLayout().getLineEnd(field.getLayout().getLineCount() - 1));
                assertEquals(what + ": the value is whole and unchanged", longer, field.getText().toString());
                assertTrue(what + ": editable", field.isEnabled() && field.onCheckIsTextEditor());
                field.setSelection(longer.length()); field.getText().append("x"); pump();
                assertEquals(what + ": still editable at the end", longer + "x", field.getText().toString());
                // Back to one line when the value is short again.
                field.setText("a.example"); pump(); layOut(screen, w, h);
                // A line-count decrease must not drop the field below the composition's minimum: Material's retired field
                // container restores its original zero minimum on that path, and the screen re-applies its own afterwards.
                if (!zorro(screen)) assertEquals(what + ": keeps its minimum height after shrinking", Math.round(60 * screen.getResources().getDisplayMetrics().density), field.getMinimumHeight());
                assertEquals(what + ": shrinks back to one line", 1, field.getLayout().getLineCount()); assertEquals(what + ": and to the single-line height", oneLine, field.getHeight());
                // The bound itself: the longest value the field accepts is whole in the layout and the box stops at the 4-line cap.
                final String capped = i == 0 ? "wss://" + "a".repeat(limits[i] - 6) : "b".repeat(limits[i]);
                field.setText(capped); pump(); layOut(screen, w, h);
                assertEquals(what + ": length capped by the original filter", Math.min(capped.length(), limits[i]), field.length());
                assertTrue(what + ": more lines than the cap are laid out, none are dropped (" + field.getLayout().getLineCount() + ")", field.getLayout().getLineCount() > 4);
                assertEquals(what + ": the cap is four visible lines", 4, field.getMaxLines());
                assertTrue(what + ": box height stops at four lines", field.getHeight() <= 4 * field.getLineHeight() + field.getCompoundPaddingTop() + field.getCompoundPaddingBottom() + field.getExtendedPaddingTop() + field.getExtendedPaddingBottom());
                assertEquals(what + ": every character is in the laid out lines", field.length(), field.getLayout().getLineEnd(field.getLayout().getLineCount() - 1));
            }
            // The port: one line, never a growing box.
            final EditText port = screen.findViewById(R.id.sharing_port);
            port.setText("1".repeat(40)); pump(); layOut(screen, w, h);
            assertEquals(skin + ": the port stays one line", 1, port.getLayout().getLineCount());
        });
    }
    /** C4-2: the effective addresses keep the original polite live region in both skins and update with the draft (not only the status panel). */
    @Test public void effectiveAddressesKeepThePoliteLiveRegionAndUpdateWhileTypingAndChangingMode() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            final TextView effective = screen.findViewById(R.id.sharing_effective);
            assertEquals(skin + ": the original polite live region", View.ACCESSIBILITY_LIVE_REGION_POLITE, effective.getAccessibilityLiveRegion());
            assertEquals(skin + ": the status panel is its own, separate live announcement", View.ACCESSIBILITY_LIVE_REGION_POLITE, screen.findViewById(R.id.sharing_status_panel).getAccessibilityLiveRegion());
            final String before = effective.getText().toString();
            type(screen, R.id.sharing_host, "relay2.example.org");
            final String typed = effective.getText().toString();
            assertNotEquals(skin + ": the effective text follows the typed host", before, typed);
            assertTrue(skin + ": and carries it", typed.contains("relay2.example.org:4001"));
            type(screen, R.id.sharing_port, "99999");
            assertEquals(skin + ": an invalid draft replaces it with the instruction", screen.getString(R.string.sharing_invalid_pair), effective.getText().toString());
            assertEquals(skin + ": the region survives", View.ACCESSIBILITY_LIVE_REGION_POLITE, effective.getAccessibilityLiveRegion());
            choose(screen, false);
            assertTrue(skin + ": the official pair is shown", text(screen, R.id.sharing_official_addresses).contains(SharingServerConfig.OFFICIAL_MAILBOX));
            assertFalse(skin + ": the draft's effective panel is hidden for an Official draft", shown(screen, R.id.sharing_effective));
            assertEquals(skin + ": a changed property reaches the node", View.ACCESSIBILITY_LIVE_REGION_POLITE, effective.getAccessibilityLiveRegion());
        });
    }
    /** N13: the port keeps the original text key listener (letters reach validation); the IME hint stays numeric, paste is bounded, and invalid input is still refused. */
    @Test public void portKeepsTheOriginalTextKeyListenerSoLettersReachValidationInBothSkins() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            final EditText port = screen.findViewById(R.id.sharing_port);
            assertFalse(skin + ": not a digits-only key listener", port.getKeyListener() instanceof android.text.method.DigitsKeyListener);
            // AppCompat wraps the platform listener in an emoji listener, so the class is not asserted; the real key path below is.
            assertEquals(skin + ": numeric IME hint", android.text.InputType.TYPE_CLASS_NUMBER, port.getInputType() & android.text.InputType.TYPE_MASK_CLASS);
            type(screen, R.id.sharing_port, "");
            port.requestFocus();
            // A hardware 'a' and then '4' through the real key path.
            final long now = android.os.SystemClock.uptimeMillis();
            final android.view.KeyEvent a = new android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_A, 0, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0);
            assertTrue(skin + ": the letter is handled by the field", port.onKeyDown(android.view.KeyEvent.KEYCODE_A, a)); pump();
            assertEquals(skin + ": the letter reaches the field (not silently dropped)", "a", port.getText().toString());
            assertEquals(skin + ": validation refuses it with the original message", expectedError(screen, R.string.sharing_port_invalid), fieldError(screen, R.id.sharing_port));
            assertFalse(skin + ": Save locked", screen.findViewById(R.id.sharing_save).isEnabled());
            final android.view.KeyEvent four = new android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_4, 0, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0);
            port.setText(""); pump();
            assertTrue(port.onKeyDown(android.view.KeyEvent.KEYCODE_4, four)); pump();
            assertEquals(skin, "4", port.getText().toString());
        });
    }

    /** The device test's oversize paste, on the host through the real paste command: the clipped text is still longer than the limit, so validation refuses it. */
    @Test public void pastedOversizeTextIsBoundedAndStillRefusedInBothSkins() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            final ClipboardManager clipboard = (ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE);
            final Object[][] cases = {{R.id.sharing_mailbox, SharingServerConfig.MAILBOX_LIMIT, R.string.sharing_mailbox_too_long, "wss://relay.example:443/" + "a".repeat(SharingServerConfig.MAILBOX_LIMIT)},
                    {R.id.sharing_host, SharingServerConfig.FILE_HOST_LIMIT, R.string.sharing_host_too_long, "a".repeat(10000)},
                    {R.id.sharing_port, SharingServerConfig.MAILBOX_LIMIT, R.string.sharing_port_invalid, "0".repeat(10000) + "1"}};
            for (Object[] c : cases) {
                type(screen, R.id.sharing_mailbox, "wss://relay.example/v1"); type(screen, R.id.sharing_host, "file.example"); type(screen, R.id.sharing_port, "5001");
                final EditText field = screen.findViewById((int) c[0]);
                clipboard.setPrimaryClip(ClipData.newPlainText(null, (String) c[3]));
                Selection.selectAll(field.getText());
                assertTrue(skin + ": paste handled", field.onTextContextMenuItem(android.R.id.paste)); pump();
                final int limit = (int) c[1];
                assertTrue(skin + " " + id(screen, field) + ": clipped to the bound (" + field.length() + ")", field.length() > limit && field.length() <= limit + 2);
                assertEquals(skin + " " + id(screen, field), expectedError(screen, (int) c[2]), fieldError(screen, (int) c[0]));
                assertFalse(skin + ": Save locked", screen.findViewById(R.id.sharing_save).isEnabled());
            }
            // The bound is the field's own, also for programmatic text: the 257th character of the host is kept, the 258th is not.
            type(screen, R.id.sharing_host, "h".repeat(400));
            assertEquals(skin, 257, ((EditText) screen.findViewById(R.id.sharing_host)).length());
        });
    }

    private static String clipboardText(Application application) {
        final ClipData clip = ((ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip();
        return clip == null ? null : clip.getItemAt(0).getText().toString();
    }
    private static void assertExternalBytes(String name, Application application, TextView tv, String expected) throws Exception {
        assertExternalBytes(name, application, tv, expected, 0);
    }
    private static void assertExternalBytes(String name, Application application, TextView tv, String expected, int minPieces) throws Exception {
        final ClipboardManager clipboard = (ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE);
        assertEquals(name + ": getText is the canonical string", expected, tv.getText().toString());
        assertArrayEquals(name + ": UTF-8 bytes", expected.getBytes(StandardCharsets.UTF_8), tv.getText().toString().getBytes(StandardCharsets.UTF_8));
        assertEquals(expected.length(), tv.length());
        final Spanned spanned = (Spanned) tv.getText();
        int pieces = 0;
        for (Object span : spanned.getSpans(0, spanned.length(), Object.class)) if (span instanceof ReplacementSpan) pieces++;
        assertTrue(name + ": the display pieces are spans, not characters (" + pieces + ")", pieces >= minPieces);
        final int a = Math.max(0, expected.indexOf("example") + 2), b = Math.min(expected.length(), a + 7);
        final int[][] ranges = {{0, expected.length()}, {a, b}, {a + 1, a + 2}, {expected.length() - 4, expected.length()}, {Math.max(0, expected.indexOf('-')), Math.max(0, expected.indexOf('-')) + 3}, {Math.max(0, expected.lastIndexOf(':')), expected.length()}};
        for (int[] range : ranges) {
            if (range[0] >= range[1] || range[1] > expected.length()) continue;
            final String want = expected.substring(range[0], range[1]);
            Selection.setSelection((Spannable) tv.getText(), range[0], range[1]);
            assertEquals(name + ": selection offsets are canonical offsets", range[0], tv.getSelectionStart()); assertEquals(range[1], tv.getSelectionEnd());
            clipboard.setPrimaryClip(ClipData.newPlainText(null, "sentinel"));
            assertTrue(tv.onTextContextMenuItem(android.R.id.copy));
            assertEquals(name + ": copy of [" + range[0] + "," + range[1] + ")", want, clipboardText(application));
            assertArrayEquals(want.getBytes(StandardCharsets.UTF_8), clipboardText(application).getBytes(StandardCharsets.UTF_8));
            Selection.setSelection((Spannable) tv.getText(), range[0], range[1]); // copy collapses the selection
            Shadows.shadowOf(application).clearNextStartedActivities();
            assertTrue(tv.onTextContextMenuItem(android.R.id.shareText));
            final Intent chooser = Shadows.shadowOf(application).getNextStartedActivity();
            assertNotNull(name + ": share opened a chooser", chooser);
            final Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
            assertEquals(name + ": share text of [" + range[0] + "," + range[1] + ")", want, send.getCharSequenceExtra(Intent.EXTRA_TEXT).toString());
            // The text the selection menu hands to Process text and web search.
            Selection.setSelection((Spannable) tv.getText(), range[0], range[1]);
            final var selected = TextView.class.getDeclaredMethod("getSelectedText"); selected.setAccessible(true);
            assertEquals(name + ": selected text for process-text", want, String.valueOf(selected.invoke(tv)));
            final var info = tv.createAccessibilityNodeInfo();
            assertEquals(name + ": accessibility text", expected, info.getText().toString());
            assertEquals(name + ": accessibility selection start", range[0], info.getTextSelectionStart()); assertEquals(range[1], info.getTextSelectionEnd());
            assertNull(name + ": no content description replaces the text", info.getContentDescription());
            info.recycle();
        }
        // Hit-testing (selection handles, long press, cursor): the platform treats a replacement run as one unit, so a touch inside a display piece resolves to
        // that piece's nearest canonical edge; text outside the pieces (labels, spaces) stays exact. Every result is a canonical offset on the touched line.
        final Layout layout = tv.getLayout();
        int snapped = 0;
        for (int i = 0; i < expected.length(); i++) {
            if (expected.charAt(i) == '\n') continue;
            final int line = layout.getLineForOffset(i);
            if (layout.getLineEnd(line) == i + 1 && i + 1 < expected.length()) continue; // last character of a wrapped line: its right edge is the next line's offset
            final float left = layout.getPrimaryHorizontal(i), right = layout.getPrimaryHorizontal(i + 1);
            if (right <= left) continue;
            final float y = tv.getTotalPaddingTop() + (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f;
            final int leftHit = tv.getOffsetForPosition(tv.getTotalPaddingLeft() + left + (right - left) / 4, y), rightHit = tv.getOffsetForPosition(tv.getTotalPaddingLeft() + left + 3 * (right - left) / 4, y);
            final ReplacementSpan[] piece = spanned.getSpans(i, i + 1, ReplacementSpan.class);
            if (piece.length == 0) {
                assertEquals(name + ": left quarter of plain '" + expected.charAt(i) + "' at " + i, i, leftHit);
                assertEquals(name + ": right quarter of plain '" + expected.charAt(i) + "' at " + i, i + 1, rightHit);
            } else {
                final int from = spanned.getSpanStart(piece[0]), to = spanned.getSpanEnd(piece[0]);
                assertTrue(name + ": a touch in piece [" + from + "," + to + ") resolves to its edge, got " + leftHit + "/" + rightHit, (leftHit == from || leftHit == to) && (rightHit == from || rightHit == to));
                if (leftHit != i || rightHit != i + 1) snapped++;
            }
        }
        synchronized (METRICS) { METRICS.add(name + " hit-test inside display pieces resolves to the piece edge (characters not resolved to themselves: " + snapped + " of " + expected.length() + ")"); }
    }
    /** Every external byte path of every address view is the exact canonical text, in both skins, with real selections (whole, inside a piece, across pieces). */
    @Test public void addressTextLeavesTheViewByteExactThroughCopyShareProcessTextAccessibilityAndSelection() throws Exception {
        inBothSkins(Scene.CUSTOM, (skin, screen, application) -> {
            layOut(screen, Math.round(411 * screen.getResources().getDisplayMetrics().density), Math.round(891 * screen.getResources().getDisplayMetrics().density));
            // Official first: the official card is shown while the draft is Official.
            choose(screen, false);
            assertExternalBytes(skin + " official", application, screen.findViewById(R.id.sharing_official_addresses), pairText(screen, SharingServerConfig.official()));
            // Then the Custom draft the user types.
            choose(screen, true);
            type(screen, R.id.sharing_mailbox, "wss://wormhole.example.org/v1"); type(screen, R.id.sharing_host, "transit.example.org"); type(screen, R.id.sharing_port, "4001");
            final SharingServerConfig custom = SharingServerConfig.custom("wss://wormhole.example.org/v1", "transit.example.org", "4001");
            layOut(screen, Math.round(411 * screen.getResources().getDisplayMetrics().density), Math.round(891 * screen.getResources().getDisplayMetrics().density));
            assertExternalBytes(skin + " effective", application, screen.findViewById(R.id.sharing_effective), pairText(screen, custom));
            if (zorro(screen)) {
                click(screen, R.id.sharing_save);
                await("the real atomic save", () -> statusText(screen).equals(savedText(screen)));
                layOut(screen, Math.round(411 * screen.getResources().getDisplayMetrics().density), Math.round(891 * screen.getResources().getDisplayMetrics().density));
                assertExternalBytes(skin + " saved mailbox", application, screen.findViewById(R.id.sharing_saved_mailbox), custom.mailboxUrl());
                assertExternalBytes(skin + " saved host", application, screen.findViewById(R.id.sharing_saved_mailbox_host), custom.mailbox().authority());
                assertExternalBytes(skin + " saved relay", application, screen.findViewById(R.id.sharing_saved_relay), custom.fileRelay().authority());
            }
        });
    }

    /** The former floating hints are retired: Clear now names each original field with a shown label above it, whole, in every locale and profile, for empty and filled fields. */
    @Test public void clearFieldLabelsAreDrawnWholeForEmptyAndFilledFields() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final int[] words = {R.string.settings_section_wss, R.string.settings_section_host, R.string.settings_section_port};
        for (String locale : LOCALES) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (int p : new int[]{PHONE, FONT200, COMPACT, WIDE, WIDE200}) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (PROFILES[p][0] > PROFILES[p][1] ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2]);
                final var selected = Appearance.defaults().select(Appearance.Skin.CLEAR).mode(LIGHT);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                prepare(application, Scene.CUSTOM);
                final var controller = Robolectric.buildActivity(SharingServersActivity.class, new Intent(application, SharingServersActivity.class)); controller.setup();
                try {
                    final SharingServersActivity screen = controller.get();
                    await("load", () -> !statusIs(screen, R.string.sharing_loading));
                    final float density = screen.getResources().getDisplayMetrics().density;
                    final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                    for (boolean filled : new boolean[]{false, true}) {
                        if (filled) { type(screen, R.id.sharing_mailbox, "wss://relay.example/v1"); type(screen, R.id.sharing_host, "file.example"); type(screen, R.id.sharing_port, "4001"); }
                        else for (int id : FIELDS) type(screen, id, "");
                        layOut(screen, w, 0); // measured tall: every field is laid out, nothing depends on the scroll position
                        for (int i = 0; i < FIELDS.length; i++) {
                            final TextView label = screen.findViewById(LABELS[i]);
                            final String what = locale + "-" + PROFILE_NAMES[p] + (filled ? "-filled " : "-empty ") + i;
                            assertTrue(what + ": the label is shown above its field", shown(screen, LABELS[i]) && label.getBottom() <= screen.findViewById(FIELDS[i]).getTop());
                            assertEquals(what + ": the approved label", screen.getString(words[i]), label.getText().toString());
                            assertEquals(what + ": the label names its field for accessibility", FIELDS[i], label.getLabelFor());
                            assertTrue(what + ": wraps instead of being cut", label.getEllipsize() == null && label.getMaxLines() > 1);
                            final Layout layout = label.getLayout();
                            for (int line = 0; line < layout.getLineCount(); line++) assertEquals(what + ": no ellipsis on line " + line, 0, layout.getEllipsisCount(line));
                            assertEquals(what + ": every character is laid out", label.length(), layout.getLineEnd(layout.getLineCount() - 1));
                            assertTrue(what + ": the label is not clipped vertically", layout.getHeight() + label.getCompoundPaddingTop() + label.getCompoundPaddingBottom() <= label.getHeight() + 1);
                        }
                    }
                    layOut(screen, w, h);
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }

    @Test public void intermediateAndShortWindowsKeepDraftAndFullCommands() throws Exception {
        run(Scene.CUSTOM,"responsive-gap",LOCALES,new int[]{5,6,7,8},new Appearance.Mode[]{LIGHT},
            screen -> type(screen,R.id.sharing_mailbox,"wss://draft.example/v1"),
            (name,screen,app) -> {
                assertEquals(name+": draft preserved","wss://draft.example/v1",text(screen,R.id.sharing_mailbox));
                assertEquals(name+": no implicit save","wss://wormhole.example.org:443/v1",stored(app).mailboxUrl());
                for(int id:new int[]{R.id.sharing_save,R.id.sharing_restore}) {
                    final View command=screen.findViewById(id);
                    command.requestRectangleOnScreen(new Rect(0,0,command.getWidth(),command.getHeight()),true);pump();
                    final Rect visible=new Rect();
                    assertTrue(name+": command reachable "+id,command.getGlobalVisibleRect(visible));
                    assertTrue(name+": full command target "+id,visible.height()>=command.getHeight()-1);
                }
            });
    }
}
