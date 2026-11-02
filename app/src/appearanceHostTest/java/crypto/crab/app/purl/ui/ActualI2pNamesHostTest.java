package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import net.i2p.data.Base64;
import net.i2p.data.Destination;
import org.junit.AfterClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.HostNamingOwner;
import crypto.crab.app.purl.i2p.I2pNamingCodec;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;

/**
 * The I2P trusted-names screen through the REAL {@link I2pNamesActivity}: its production onCreate, setContentView/bindCommands, row
 * adapter, confirmation builder and every click listener, driven by real view commands (taps, typed text, row choice) into the
 * production {@code I2pNamingSession}/{@code I2pNamingStore}/{@code I2pNamingCodec}. Only the disk backend is a host seam
 * ({@link HostNamingOwner}: plain files in a throw-away directory, jobs drained by the test) because the Android backend refuses to run
 * outside the app process; that refusal is itself exercised as the genuine "storage unavailable" state through the untouched
 * production owner. Nothing here is a device claim: no fd/no-backup identity, fsync, process lifetime, TalkBack, insets or IME.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualI2pNamesHostTest {
    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide"};
    private static final String[] ALL = {"en", "cs", "es", "ru"}, SOME = {"en", "ru"};
    private static final int[] REQUIRED_IDS = {R.id.i2p_names_root, R.id.i2p_names_scroll, R.id.i2p_names_back, R.id.i2p_names_heading,
            R.id.i2p_names_refresh, R.id.i2p_names_notice, R.id.i2p_names_status, R.id.i2p_names_review_note, R.id.i2p_names_setup_empty, R.id.i2p_names_review_frame,
            R.id.i2p_names_confirmation, R.id.i2p_names_confirm, R.id.i2p_names_cancel, R.id.i2p_names_list_label, R.id.i2p_names_generation,
            R.id.i2p_names_entries_frame, R.id.i2p_names_entries, R.id.i2p_names_selected, R.id.i2p_names_edit_selected, R.id.i2p_names_delete,
            R.id.i2p_names_name_label, R.id.i2p_names_name, R.id.i2p_names_destination_label, R.id.i2p_names_destination,
            R.id.i2p_names_provenance_label, R.id.i2p_names_provenance, R.id.i2p_names_add, R.id.i2p_names_replace,
            R.id.i2p_names_review_title, R.id.i2p_names_review_kicker, R.id.i2p_names_old_label, R.id.i2p_names_old_container, R.id.i2p_names_new_label,
            R.id.i2p_names_new_container, R.id.i2p_names_dock, R.id.i2p_names_destination_count, R.id.i2p_names_derived, R.id.i2p_names_selected_name};
    /** Text that must never break inside a word (identities and the confirmation hold unbroken Destination/b32 strings). */
    private static final int[] WORD_WRAPPED = {R.id.i2p_names_heading, R.id.i2p_names_notice, R.id.i2p_names_status, R.id.i2p_names_list_label,
            R.id.i2p_names_generation, R.id.i2p_names_name_label, R.id.i2p_names_destination_label, R.id.i2p_names_provenance_label,
            R.id.i2p_names_setup_empty, R.id.i2p_names_edit_selected, R.id.i2p_names_delete, R.id.i2p_names_add,
            R.id.i2p_names_replace, R.id.i2p_names_confirm, R.id.i2p_names_cancel, R.id.i2p_names_add_entry};
    private static final List<String> REPORT = new ArrayList<>();
    private static int sequence;

    /** Non-asserting layout observations (mid-word breaks, orphans) kept for the reviewer; the hard geometry assertions are in the tests. */
    @AfterClass public static void writeReport() throws Exception {
        final File dir = new File("build/actual-i2p-names-renders"); dir.mkdirs();
        Files.write(new File(dir, "layout-observations.txt").toPath(), (String.join("\n", REPORT) + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ synthetic data (never shipped)
    static String destination(int identity) throws Exception {
        final var bytes = new byte[387]; new java.util.Random(identity).nextBytes(bytes); bytes[384] = 0; bytes[385] = 0; bytes[386] = 0; // key material, null certificate
        return new Destination(Base64.encode(bytes)).toBase64();
    }
    static I2pNamingCodec.Entry entry(String name, int identity, String provenance) throws Exception {
        return new I2pNamingCodec.Entry(name, destination(identity), provenance);
    }
    private static final String LONG_PROVENANCE = "Copied from a synthetic forum post that was written as one long sentence so that its unverified provenance wraps over "
            + "several lines in the list row and in the selected record. 2026-10-12";
    private static List<I2pNamingCodec.Entry> populated() throws Exception {
        return List.of(entry("alpha.i2p", 1, "Router console addressbook"), entry("bravo.i2p", 2, "Typed from a printed note"),
                entry("charlie-synthetic-example-with-a-long-name.i2p", 3, LONG_PROVENANCE));
    }
    private static HostNamingOwner owner() throws Exception {
        new File("build").mkdirs();
        return new HostNamingOwner(Files.createTempDirectory(Path.of("build"), "i2p-names-owner-" + (sequence++) + "-"));
    }

    // ------------------------------------------------------------------ driving helpers
    /** One pixel of the view exactly as it is drawn (background, stroke, foreground). */
    private static int paintAt(View v, int x, int y) {
        final var bitmap = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        try { v.draw(new Canvas(bitmap)); return bitmap.getPixel(x, y); } finally { bitmap.recycle(); }
    }
    private static String chain(Drawable d) {
        final var out = new StringBuilder();
        while (d != null) {
            out.append(d.getClass().getSimpleName()).append(java.util.Arrays.toString(d.getState())).append(" > ");
            d = d instanceof android.graphics.drawable.InsetDrawable i ? i.getDrawable() : d instanceof android.graphics.drawable.LayerDrawable l && l.getNumberOfLayers() > 0 ? l.getDrawable(0) : null;
        }
        return out.toString();
    }
    private static int opaque(int color) { return Color.rgb(Color.red(color), Color.green(color), Color.blue(color)); }
    private static int enabledColor(ColorStateList list) { return list.getColorForState(new int[] {android.R.attr.state_enabled}, list.getDefaultColor()); }
    private static int now(ColorStateList list, View v) { return list.getColorForState(v.getDrawableState(), list.getDefaultColor()); }
    /** Alpha mask of the glyph the button shows against the glyph resource at the same size (tint-independent). */
    private static boolean sameGlyph(MaterialButton button, int res) {
        final Drawable shown = button.getIcon(); if (shown == null) return false;
        final int size = Math.max(8, button.getIconSize());
        final Drawable expected = button.getContext().getDrawable(res).mutate();
        return alpha(shown, size).equals(alpha(expected, size));
    }
    private static List<Integer> alpha(Drawable d, int size) {
        final Rect keep = d.copyBounds(); d.setBounds(0, 0, size, size);
        final var bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); d.draw(new Canvas(bitmap)); d.setBounds(keep);
        final var out = new ArrayList<Integer>();
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) out.add(Color.alpha(bitmap.getPixel(x, y)) > 64 ? 1 : 0);
        bitmap.recycle(); return out;
    }
    private static void idle() { ShadowLooper.idleMainLooper(); }
    private static boolean shown(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null;
    }
    private static View view(I2pNamesActivity screen, int id) { return screen.findViewById(id); }
    private static String text(I2pNamesActivity screen, int id) { return ((TextView) screen.findViewById(id)).getText().toString(); }
    private static String name(I2pNamesActivity screen, int id) { return screen.getResources().getResourceEntryName(id); }
    /** A real tap: the control must be visible and enabled, then its click listener runs. */
    private static void tap(I2pNamesActivity screen, int id) {
        final View target = view(screen, id);
        assertTrue(name(screen, id) + " is shown", shown(target)); assertTrue(name(screen, id) + " is enabled", target.isEnabled());
        assertTrue(name(screen, id) + " has a click owner", target.performClick());
    }
    private static void type(I2pNamesActivity screen, int id, String value) { ((EditText) view(screen, id)).setText(value); }
    private static void draft(I2pNamesActivity screen, String name, String destination, String provenance) {
        type(screen, R.id.i2p_names_name, name); type(screen, R.id.i2p_names_destination, destination); type(screen, R.id.i2p_names_provenance, provenance);
    }
    private static View content(I2pNamesActivity screen) { return ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0); }
    private static void layOut(I2pNamesActivity screen, int w, int h) {
        final View root = content(screen);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }
    /** Layout, run the posted list fit/scroll requests, lay out again. */
    private static void settle(I2pNamesActivity screen, int w, int h) { for (int i = 0; i < 8; i++) { layOut(screen, w, h); idle(); content(screen).getViewTreeObserver().dispatchOnPreDraw(); } layOut(screen, w, h); layOut(screen, w, h); }
    /** Scrolls to the end of the page (what a reader does) so Zorro's reading gate opens; a no-op where there is no gate. */
    private static void openGate(I2pNamesActivity screen, int w, int h) {
        settle(screen, w, h);
        final var scroll = (ScrollView) view(screen, R.id.i2p_names_scroll);
        scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); idle();
    }
    private static void chooseRow(I2pNamesActivity screen, int position, int w, int h) {
        settle(screen, w, h);
        final ListView list = screen.findViewById(R.id.i2p_names_entries);
        assertTrue("row " + position + " is laid out", list.getChildAt(position) != null);
        assertTrue(list.performItemClick(list.getChildAt(position), position, list.getAdapter().getItemId(position)));
    }
    private static void awaitReal(String what, BooleanSupplier done) throws Exception {
        for (int i = 0; i < 2000; i++) { idle(); if (done.getAsBoolean()) return; Thread.sleep(5); }
        fail("Timed out: " + what);
    }
    private static I2pNamingCodec.Snapshot stored(HostNamingOwner owner) throws Exception { return I2pNamingCodec.decode(Files.readAllBytes(owner.currentFile())); }

    private static void configure(Application application, String locale, int[] profile, int p, Appearance.Skin skin, Appearance.Mode mode) {
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        RuntimeEnvironment.setQualifiers(locale + "-w" + profile[0] + "dp-h" + profile[1] + "dp-" + (profile[0] > profile[1] ? "land" : "port") + "-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(profile[2]);
        final var selected = Appearance.defaults().select(skin).mode(mode);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }
    private static ActivityController<I2pNamesActivity> launch(Application application) {
        final var controller = Robolectric.buildActivity(I2pNamesActivity.class, new Intent(application, I2pNamesActivity.class));
        controller.setup();
        return controller;
    }
    private static void retire(ActivityController<I2pNamesActivity> controller, HostNamingOwner owner) {
        controller.pause().stop().destroy();
        if (owner != null) owner.drain();
    }

    // ------------------------------------------------------------------ matrix
    private interface Seed { void run(HostNamingOwner owner) throws Exception; }
    private interface Drive { void run(I2pNamesActivity screen, HostNamingOwner owner, int w, int h) throws Exception; }
    private interface Verify { void run(String name, I2pNamesActivity screen, int p) throws Exception; }

    private static File output(String leaf) {
        final File dir = new File("build/" + leaf);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        return dir;
    }

    private static void matrix(String state, String[] locales, boolean dark, Seed seed, Drive drive, Verify verify) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File dir = output("actual-i2p-names-renders");
        for (String locale : locales) for (int p = 0; p < PROFILES.length; p++)
            for (var skin : Appearance.Skin.values()) for (var mode : dark ? Appearance.Mode.values() : new Appearance.Mode[]{Appearance.Mode.LIGHT}) {
                if (mode != Appearance.Mode.LIGHT && mode != Appearance.Mode.DARK) continue;
                configure(application, locale, PROFILES[p], p, skin, mode);
                try (var owner = state.startsWith("unavailable") ? null : owner()) {
                    if (owner != null) seed.run(owner);
                    final var controller = launch(application);
                    try {
                        final I2pNamesActivity screen = controller.get();
                        final float density = screen.getResources().getDisplayMetrics().density;
                        final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                        final String name = state + "-" + skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + PROFILE_NAMES[p];
                        drive.run(screen, owner, w, h);
                        settle(screen, w, h);
                        verify.run(name, screen, p);
                        assertScreen(name, screen, w, h, density, skin == Appearance.Skin.ZORRO);
                        draw(dir, name, screen, w, h, false);
                        // Content below the fold: also a picture of ALL of it (and a reachability proof for the last control).
                        final var scroll = (ScrollView) screen.findViewById(R.id.i2p_names_scroll);
                        final int extra = scroll.getChildAt(0).getHeight() - scroll.getHeight();
                        if (extra > 0) {
                            settle(screen, w, h + extra);
                            assertTrue(name + ": all content fits once the window is tall enough", scroll.getChildAt(0).getHeight() <= scroll.getHeight() + 1);
                            draw(dir, name + "-full", screen, w, h + extra, true);
                        }
                    } finally { retire(controller, owner); }
                }
            }
    }

    private static void draw(File dir, String name, I2pNamesActivity screen, int w, int h, boolean full) throws Exception {
        settle(screen, w, h);
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
        content(screen).draw(canvas);
        try (var stream = new FileOutputStream(new File(dir, name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }

    // ------------------------------------------------------------------ geometry / text checks (host layout only)
    private static boolean fullyDrawn(TextView text) {
        final Layout layout = text.getLayout();
        if (layout == null || layout.getLineCount() == 0) return false;
        for (int i = 0; i < layout.getLineCount(); i++) if (layout.getEllipsisCount(i) != 0) return false;
        // StaticLayout folds text beyond maxLines into the last line, so a clipped label shows as a last line wider than the view.
        return layout.getLineEnd(layout.getLineCount() - 1) >= text.getText().length()
                && layout.getLineWidth(layout.getLineCount() - 1) <= layout.getWidth() + 1;
    }
    private static String midWordBreak(TextView text) {
        final Layout layout = text.getLayout(); final CharSequence value = text.getText();
        for (int i = 0; i < layout.getLineCount() - 1; i++) {
            final int end = layout.getLineEnd(i);
            if (end > 0 && end < value.length() && Character.isLetterOrDigit(value.charAt(end - 1)) && Character.isLetterOrDigit(value.charAt(end)))
                return "'" + value.subSequence(Math.max(0, end - 6), Math.min(value.length(), end + 6)) + "'";
        }
        return null;
    }
    /**
     * An avoidable split: inside a word that a line could hold, or inside the .i2p / .b32.i2p suffix of an address token. Positions are
     * measured on the canonical text (break characters removed); random base32/Destination runs longer than a line are inherently splittable.
     */
    private static String avoidableSplit(TextView text) {
        final Layout layout = text.getLayout(); if (layout == null || layout.getLineCount() < 2) return null;
        final String canon = text.getText().toString(); // the view holds exactly the canonical text: layout offsets are text offsets
        for (int i = 0; i < layout.getLineCount() - 1; i++) {
            final int at = layout.getLineEnd(i); if (at <= 0 || at >= canon.length()) continue;
            int a = at, b = at; while (a > 0 && !Character.isWhitespace(canon.charAt(a - 1))) a--; while (b < canon.length() && !Character.isWhitespace(canon.charAt(b))) b++;
            final String token = canon.substring(a, b);
            for (String suffix : new String[] {".b32.i2p", ".i2p"}) if (token.endsWith(suffix) && !(suffix.equals(".i2p") && token.endsWith(".b32.i2p")) && laidOutWidth(text, suffix) <= layout.getWidth() * 0.98f && at > b - suffix.length() && at < b) return "splits inside '" + suffix + "' of '" + token + "'";
            // A Destination (or the random part of a b32) is a base64/base32 run, not a word.
            final boolean randomRun = token.length() >= 100 || token.endsWith(".b32.i2p");
            if (!randomRun && Character.isLetterOrDigit(canon.charAt(at - 1)) && Character.isLetterOrDigit(canon.charAt(at))) {
                int w0 = at, w1 = at; while (w0 > 0 && Character.isLetterOrDigit(canon.charAt(w0 - 1))) w0--; while (w1 < canon.length() && Character.isLetterOrDigit(canon.charAt(w1))) w1++;
                if (laidOutWidth(text, canon.substring(w0, w1)) <= layout.getWidth() * 0.98f) return "splits the word '" + canon.substring(w0, w1) + "' (word " + laidOutWidth(text, canon.substring(w0, w1)) + "px of " + layout.getWidth() + "px; lines=" + layout.getLineCount() + ", text='" + canon + "' at=" + at + " lines=" + lineDump(layout, text.getText()) + ")";
            }
        }
        return null;
    }
    /** Width of a word as the text layout itself measures it (same paint, typeface and fallback fonts), not a bare Paint.measureText. */
    private static float laidOutWidth(TextView text, String word) {
        return android.text.StaticLayout.Builder.obtain(word, 0, word.length(), text.getPaint(), 1 << 20).setIncludePad(false).build().getLineWidth(0);
    }
    private static String lineDump(Layout layout, CharSequence raw) {
        final var out = new StringBuilder();
        for (int i = 0; i < layout.getLineCount(); i++) out.append('[').append(raw.subSequence(layout.getLineStart(i), layout.getLineEnd(i))).append('|').append(layout.getLineWidth(i)).append(']');
        return out.toString();
    }
    private static int[] origin(View root, View view) {
        int left = 0, top = 0;
        for (View v = view; v != root; v = (View) v.getParent()) { left += v.getLeft() - v.getScrollX(); top += v.getTop() - v.getScrollY(); }
        return new int[]{left, top};
    }

    private static void assertScreen(String name, I2pNamesActivity screen, int w, int h, float density, boolean zorro) {
        final View root = content(screen);
        for (int id : REQUIRED_IDS) assertNotNull(name + ": production id " + screen.getResources().getResourceEntryName(id), view(screen, id));
        final int target = Math.round(48 * density) - 1;
        walk(name, root, root, w, target, zorro);
        for (int id : WORD_WRAPPED) {
            final TextView text = (TextView) view(screen, id);
            if (!shown(text) || text.getLayout() == null) continue;
            final String broken = midWordBreak(text);
            if (broken != null) REPORT.add(name + ": " + screen.getResources().getResourceEntryName(id) + " breaks inside a word near " + broken);
            if (text instanceof MaterialButton && text.getLayout().getLineCount() > 1) {
                final Layout layout = text.getLayout(); final int last = layout.getLineCount() - 1;
                final String lastLine = text.getText().subSequence(layout.getLineStart(last), layout.getLineEnd(last)).toString().trim();
                if (lastLine.indexOf(' ') < 0 && layout.getLineWidth(last) < 0.4f * layout.getLineWidth(0))
                    REPORT.add(name + ": " + screen.getResources().getResourceEntryName(id) + " ends with a short orphan word '" + lastLine + "'");
            }
        }
        // Heading semantics, label association and an action name on every icon-only control.
        for (int id : new int[]{R.id.i2p_names_heading, R.id.i2p_names_list_label})
            assertTrue(name + ": " + screen.getResources().getResourceEntryName(id) + " is a heading", view(screen, id).isAccessibilityHeading());
        assertEquals(name + ": name label", R.id.i2p_names_name, ((TextView) view(screen, R.id.i2p_names_name_label)).getLabelFor());
        assertEquals(name + ": destination label", R.id.i2p_names_destination, ((TextView) view(screen, R.id.i2p_names_destination_label)).getLabelFor());
        assertEquals(name + ": provenance label", R.id.i2p_names_provenance, ((TextView) view(screen, R.id.i2p_names_provenance_label)).getLabelFor());
        for (int id : new int[]{R.id.i2p_names_back, R.id.i2p_names_refresh}) {
            final var button = (ImageButton) view(screen, id);
            assertTrue(name + ": icon control has an action name", button.getContentDescription() != null && button.getContentDescription().length() > 0);
            assertTrue(name + ": icon control is >=48dp", button.getWidth() >= target && button.getHeight() >= target);
        }
        for (int id : new int[]{R.id.i2p_names_name, R.id.i2p_names_destination, R.id.i2p_names_provenance}) {
            final var field = (EditText) view(screen, id);
            // The labels are real TextViews (not a TextInputLayout hint), so no hint is drawn inside the field and none can clip.
            assertTrue(name + ": field has no drawn hint", field.getHint() == null || field.getHint().length() == 0);
            assertTrue(name + ": field is >=48dp", field.getHeight() >= target);
            assertTrue(name + ": field lies inside the screen", origin(root, field)[0] >= 0 && origin(root, field)[0] + field.getWidth() <= w + 1);
        }
        assertCommandRows(name, screen, density, zorro);
        assertListNameAndEmptyComposition(name, screen);
    }

    // ------------------------------------------------------------------ cycle 3: real coordinates of every command row, full-width Zorro commands, list name, empty composition
    private static final int[] COMMANDS = {R.id.i2p_names_setup_empty, R.id.i2p_names_add_entry, R.id.i2p_names_edit_selected,
            R.id.i2p_names_delete, R.id.i2p_names_add, R.id.i2p_names_replace, R.id.i2p_names_confirm, R.id.i2p_names_cancel};
    private static boolean contains(View ancestor, View view) { for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v == ancestor) return true; return false; }
    private static int visibleTop(View root, View v) { return origin(root, v)[1] + (v instanceof MaterialButton b ? b.getInsetTop() : 0); }
    private static int visibleBottom(View root, View v) { return origin(root, v)[1] + v.getHeight() - (v instanceof MaterialButton b ? b.getInsetBottom() : 0); }
    private static void scanAbove(String what, View root, View node, View command, int left, int right, int top, int bottom, int[] best, View[] bestView) {
        if (node.getVisibility() != View.VISIBLE) return;
        View ownScroll = null; // a command inside a scrolled page is only adjacent to content of that same page
        for (View up = command.getParent() instanceof View parent ? parent : null; up != null && up != root; up = up.getParent() instanceof View parent ? parent : null) if (up instanceof ScrollView) { ownScroll = up; break; }
        if (ownScroll != null && node != root && !contains(ownScroll, node) && !contains(node, ownScroll)) return;
        if (node != command && !contains(node, command) && !contains(command, node) && node.getWidth() > 0 && node.getHeight() > 0) {
            final boolean group = node instanceof ViewGroup g;
            final boolean drawsOwn = !group || node.getBackground() != null || node.getForeground() != null;
            if (drawsOwn && !(node instanceof ListView) && !(node instanceof androidx.constraintlayout.widget.ConstraintHelper)) { // a Flow helper is geometry, not content
                final int[] at = origin(root, node); int nTop = at[1], nBottom = at[1] + node.getHeight();
                // A node inside a ScrollView that does not hold the command only exists where that viewport shows it.
                for (View up = node.getParent() instanceof View parent ? parent : null; up != null && up != root; up = up.getParent() instanceof View parent ? parent : null)
                    if (up instanceof ScrollView && !contains(up, command)) { final int[] sat = origin(root, up); nTop = Math.max(nTop, sat[1]); nBottom = Math.min(nBottom, sat[1] + up.getHeight()); }
                if (nBottom <= nTop) { if (node instanceof ViewGroup g2) for (int i = 0; i < g2.getChildCount(); i++) scanAbove(what, root, g2.getChildAt(i), command, left, right, top, bottom, best, bestView); return; }
                final boolean horizontal = at[0] < right && at[0] + node.getWidth() > left;
                if (horizontal && nTop < bottom && nBottom > top && !(node instanceof android.widget.ImageView && node.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO && node.getHeight() < 4))
                    fail(what + ": command overlaps content " + node.getClass().getSimpleName() + " " + (node.getId() == View.NO_ID ? "" : root.getResources().getResourceEntryName(node.getId())) + " (" + nTop + ".." + nBottom + " vs " + top + ".." + bottom + ")");
                if (horizontal && nBottom <= top + 1 && nBottom > best[0]) { best[0] = nBottom; bestView[0] = node; }
            }
        }
        if (node instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) scanAbove(what, root, g.getChildAt(i), command, left, right, top, bottom, best, bestView);
    }
    /**
     * Every visible command row must really start below the content above it (coordinates, not "does not overlap"), by at least the original design's
     * spacing, and Zorro's selection / Review / dock commands are the original full-width stacked buttons with the original 10dp gap.
     */
    private static void assertCommandRows(String name, I2pNamesActivity screen, float density, boolean zorro) {
        final View root = content(screen); final int tolerance = 2;
        View previous = null;
        final var ordered = new ArrayList<View>();
        for (int id : COMMANDS) {
            final View c = view(screen, id);
            if (c != null && shown(c) && c.getWidth() > 0) {
                if (c instanceof TextView label) assertEquals(name + ": contextual command is one word: " + label.getText(),
                        1, label.getText().toString().trim().split("\\s+").length);
                ordered.add(c);
            }
        }
        ordered.sort((x, y) -> origin(root, x)[1] != origin(root, y)[1] ? Integer.compare(origin(root, x)[1], origin(root, y)[1]) : Integer.compare(origin(root, x)[0], origin(root, y)[0]));
        for (final View command : ordered) {
            final int id = command.getId();
            final String what = name + ": " + name(screen, id);
            final int[] at = origin(root, command); final int top = visibleTop(root, command), bottom = visibleBottom(root, command);
            final int[] best = {Integer.MIN_VALUE}; final View[] bestView = {null};
            scanAbove(what, root, root, command, at[0], at[0] + command.getWidth(), top, bottom, best, bestView);
            if (bestView[0] != null) {
                final float gap = (top - best[0]) / density;
                final int original = id == R.id.i2p_names_confirm && !zorro || id == R.id.i2p_names_add && !zorro ? 12 : 8; // original B review commands sit ~12dp below their text; every row at least 8dp
                assertTrue(what + " starts " + gap + "dp below the content above it (" + bestView[0].getClass().getSimpleName() + " "
                        + (bestView[0].getId() == View.NO_ID ? "" : root.getResources().getResourceEntryName(bestView[0].getId())) + "); needs >= " + original + "dp", gap >= original - tolerance / density);
            }
            if (zorro) {
                // Original Zorro commands: full width of their panel/dock, stacked, 10dp apart.
                if (id == R.id.i2p_names_edit_selected || id == R.id.i2p_names_confirm || id == R.id.i2p_names_cancel || id == R.id.i2p_names_add || id == R.id.i2p_names_replace || id == R.id.i2p_names_delete) {
                    final View parent = (View) command.getParent();
                    assertTrue(what + " is full width (" + command.getWidth() + " of " + (parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight()) + ")",
                            command.getWidth() >= parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight() - tolerance);
                    if (previous != null && previous.getParent() == command.getParent() && id != R.id.i2p_names_edit_selected) {
                        assertTrue(what + " is stacked under " + name(screen, previous.getId()), origin(root, command)[1] >= origin(root, previous)[1] + previous.getHeight() - tolerance);
                        final float stacked = (top - visibleBottom(root, previous)) / density;
                        assertTrue(what + " keeps the original 10dp gap from the command above (" + stacked + "dp)", Math.abs(stacked - 10) <= 1.5f);
                    }
                }
            }
            previous = command;
        }
    }
    private static void assertListNameAndEmptyComposition(String name, I2pNamesActivity screen) {
        final ListView list = screen.findViewById(R.id.i2p_names_entries);
        assertEquals(name + ": the list keeps its localized accessibility name", screen.getString(R.string.i2p_names_list), String.valueOf(list.getContentDescription()));
        final boolean rows = list.getAdapter() != null && list.getAdapter().getCount() > 0;
        final View block = view(screen, R.id.i2p_names_selection_block);
        assertNotNull(name + ": the selection block exists", block);
        // Zorro's review replaces the page (its original shows the notice and the review only), so the list panel is away while a review is up.
        final boolean expected = rows && !(AppearanceActivity.isZorro(screen) && shown(view(screen, R.id.i2p_names_review_frame)));
        assertEquals(name + ": the selected record and its commands exist only while there is a row", expected, shown(block));
        for (int id : new int[] {R.id.i2p_names_selected, R.id.i2p_names_edit_selected, R.id.i2p_names_delete}) if (!(AppearanceActivity.isZorro(screen) && id == R.id.i2p_names_delete)) assertEquals(name + ": " + name(screen, id), expected, shown(view(screen, id)));
    }

    private static void walk(String name, View root, View view, int width, int target, boolean zorro) {
        if (view.getVisibility() != View.VISIBLE) return;
        final int[] at = origin(root, view);
        if (view.getWidth() > 0 && !(view.getParent() instanceof ScrollView)) assertTrue(name + ": " + view.getClass().getSimpleName() + " lies inside the screen width ("
                + at[0] + ".." + (at[0] + view.getWidth()) + " of " + width + ")", at[0] >= -1 && at[0] + view.getWidth() <= width + 1);
        if (view instanceof MaterialButton button && view.getWidth() > 0) {
            assertTrue(name + ": button keeps a 48dp target (" + button.getText() + " " + button.getHeight() + ")", button.getHeight() >= target);
            assertTrue(name + ": button label fully drawn: " + button.getText(), fullyDrawn(button));
        } else if (view instanceof TextView text && !(view instanceof EditText) && text.getWidth() > 0 && !(view instanceof android.widget.CheckedTextView)) {
            final boolean cappedRowDetail = text.getId() == R.id.i2p_names_row_detail && zorro; // two lines, full text in the selected record
            if (!cappedRowDetail) assertTrue(name + ": text fully drawn: " + text.getText(), fullyDrawn(text));
            final String split = avoidableSplit(text);
            if (split != null) {
                final String entryName = root.getResources().getResourceEntryName(text.getId() == View.NO_ID ? R.id.i2p_names_status : text.getId());
                // Cycle 3: the selectable name/b32 values, the selected record and the selected-name label are hinted too (display-only breaks, canonical selection).
                final boolean hinted = text.getId() == R.id.i2p_names_row_name || text.getId() == R.id.i2p_names_review_title || text.getId() == R.id.i2p_names_derived
                        || text.getId() == R.id.i2p_names_row_detail && !zorro || text.getId() == R.id.i2p_names_entry_name || text.getId() == R.id.i2p_names_entry_b32
                        || text.getId() == R.id.i2p_names_selected || text.getId() == R.id.i2p_names_selected_name;
                if (hinted) fail(name + ": display-hinted " + entryName + " splits avoidably: " + split);
                REPORT.add(name + ": " + entryName + " (canonical selectable/prose text) " + split);
            }
        }
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) walk(name, root, group.getChildAt(i), width, target, zorro);
    }

    // ------------------------------------------------------------------ state definitions
    private static void commonStatus(I2pNamesActivity screen, int message) {
        assertEquals(screen.getString(message), text(screen, R.id.i2p_names_status));
    }
    /** Text of the separate Old/New wells (their real TextViews). */
    private static String wellText(I2pNamesActivity screen, int container) {
        final var out = new StringBuilder(); collect((ViewGroup) view(screen, container), out); return out.toString();
    }
    private static void collect(View v, StringBuilder out) {
        if (v instanceof TextView t) out.append(t.getText()).append('\n');
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
    }
    private static String wells(I2pNamesActivity screen) { return wellText(screen, R.id.i2p_names_old_container) + wellText(screen, R.id.i2p_names_new_container); }
    /** True when the viewport has reached the end of every well that holds a real mapping (the gate's own definition, recomputed here). */
    private static boolean mappingsReached(I2pNamesActivity screen) {
        final var scroll = (ScrollView) view(screen, R.id.i2p_names_scroll);
        final int bottom = scroll.getScrollY() + scroll.getHeight() - scroll.getPaddingBottom();
        for (int id : new int[]{R.id.i2p_names_old_container, R.id.i2p_names_new_container}) {
            final var c = (ViewGroup) view(screen, id);
            if (c.getChildCount() == 0 || c.getChildAt(0) instanceof TextView) continue;
            final var area = new android.graphics.Rect(0, 0, c.getWidth(), c.getHeight());
            scroll.offsetDescendantRectToMyCoords(c, area);
            if (area.bottom > bottom + 1) return false;
        }
        return true;
    }
    /** First presented frame only. Retained reading history is tested separately below. */
    private static void assertInitialGate(String name, I2pNamesActivity screen, boolean zorroSkin) {
        final boolean accept = view(screen, R.id.i2p_names_confirm).isEnabled();
        assertEquals(name + ": Accept follows reading only in Zorro", !zorroSkin || mappingsReached(screen), accept);
        assertTrue(name + ": Cancel is never gated", view(screen, R.id.i2p_names_cancel).isEnabled());
        assertEquals(name + ": the reason is visible while Accept waits", zorroSkin && !accept, shown(view(screen, R.id.i2p_names_dock_hint)));
    }
    private static void assertReview(String name, I2pNamesActivity screen, boolean shownExpected) {
        assertEquals(name + ": review frame", shownExpected, shown(view(screen, R.id.i2p_names_review_frame)));
        assertEquals(name + ": accept", shownExpected, shown(view(screen, R.id.i2p_names_confirm)));
        assertEquals(name + ": cancel", shownExpected, shown(view(screen, R.id.i2p_names_cancel)));
    }

    @Test public void populatedListAndSelectedRecordInEveryLocaleProfileSkinAndMode() throws Exception {
        matrix("populated", ALL, true, owner -> owner.seed(3, populated()), (screen, owner, w, h) -> owner.drain(), (name, screen, p) -> {
            commonStatus(screen, R.string.i2p_names_local);
            assertEquals(name, screen.getString(R.string.i2p_names_generation, 3L), text(screen, R.id.i2p_names_generation));
            assertTrue(name + ": list frame", shown(view(screen, R.id.i2p_names_entries_frame)));
            final ListView list = screen.findViewById(R.id.i2p_names_entries);
            assertEquals(name, 3, list.getAdapter().getCount()); assertEquals(ListView.CHOICE_MODE_SINGLE, list.getChoiceMode());
            assertEquals(name + ": first mapping chosen", 0, list.getCheckedItemPosition());
            assertEquals(name + ": all rows laid out (list is as tall as its rows) h=" + list.getHeight() + " w=" + list.getWidth() + " lp=" + list.getLayoutParams().height + " first=" + list.getFirstVisiblePosition(), 3, list.getChildCount());
            int rows = 0; for (int i = 0; i < list.getChildCount(); i++) rows += list.getChildAt(i).getHeight();
            assertTrue(name + ": no row is cut by the list (" + list.getHeight() + " for " + rows + ")", list.getHeight() >= rows);
            final String selected = ((TextView) view(screen, R.id.i2p_names_selected)).getText().toString();
            assertTrue(name, selected.contains(destination(1)) && selected.contains("alpha.i2p") && selected.contains("Router console addressbook"));
            assertTrue(name + ": b32 of the selected mapping", selected.contains(entry("alpha.i2p", 1, "").standardB32));
            assertReview(name, screen, false);
            assertFalse(name, shown(view(screen, R.id.i2p_names_setup_empty)));
            for (int id : new int[]{R.id.i2p_names_add, R.id.i2p_names_replace, R.id.i2p_names_delete, R.id.i2p_names_edit_selected, R.id.i2p_names_refresh})
                assertTrue(name + ": " + id + " enabled", view(screen, id).isEnabled());
            // The selected-mapping command is "Edit" (updated human decision); its accessible name is its visible text, and it stays one 48dp-target, fully drawn, unellipsized label.
            final String language = screen.getResources().getConfiguration().getLocales().get(0).getLanguage();
            final String editDetails = switch (language) { case "cs" -> "Upravit"; case "es" -> "Editar"; case "ru" -> "Изменить"; default -> "Edit"; };
            final TextView edit = (TextView) view(screen, R.id.i2p_names_edit_selected);
            assertEquals(name + ": Edit details label (" + language + ")", editDetails, edit.getText().toString());
            assertTrue(name + ": Edit details accessible name is its text", edit.getContentDescription() == null || editDetails.contentEquals(edit.getContentDescription()));
            assertEquals(name + ": Edit details accessible node text", editDetails, String.valueOf(edit.createAccessibilityNodeInfo().getText()));
            assertTrue(name + ": Edit details is >=48dp tall", edit.getHeight() >= Math.round(48 * screen.getResources().getDisplayMetrics().density) - 1);
            assertNotNull(name + ": Edit details laid out", edit.getLayout());
            assertEquals(name + ": Edit details fully drawn, no ellipsis", 0, edit.getLayout().getEllipsisCount(edit.getLayout().getLineCount() - 1));
            final var mascot = view(screen, R.id.i2p_names_mascot);
            if (mascot != null) assertFalse(name + ": mascot only for first use", shown(mascot));
            final View row0 = list.getChildAt(0), row1 = list.getChildAt(1);
            assertTrue(name + ": chosen row activated", row0.isActivated()); assertFalse(row1.isActivated());
            assertEquals(screen.getString(R.string.appearance_selected), row0.getStateDescription().toString());
        });
    }

    @Test public void replaceReviewShowsBothCompleteMappingsInEveryLocaleProfileSkinAndMode() throws Exception {
        final List<String> gateFailures = new ArrayList<>();
        matrix("replace-review", ALL, true, owner -> owner.seed(3, populated()), (screen, owner, w, h) -> {
            owner.drain(); chooseRow(screen, 1, w, h);
            tap(screen, R.id.i2p_names_edit_selected);
            // Finish the Edit UI turn before typing and opening its review.
            settle(screen, w, h);
            type(screen, R.id.i2p_names_destination, destination(4)); type(screen, R.id.i2p_names_provenance, "Replaced after checking the printed note again");
            tap(screen, R.id.i2p_names_replace); owner.drain();
        }, (name, screen, p) -> {
            assertReview(name, screen, true);
            final String old = wellText(screen, R.id.i2p_names_old_container), next = wellText(screen, R.id.i2p_names_new_container);
            assertTrue(name + ": old well holds the complete old Destination, b32 and provenance",
                    old.contains(destination(2)) && old.contains(entry("bravo.i2p", 2, "").standardB32) && old.contains("Typed from a printed note"));
            assertTrue(name + ": new well holds the complete new Destination, b32 and provenance",
                    next.contains(destination(4)) && next.contains(entry("bravo.i2p", 4, "").standardB32) && next.contains("Replaced after checking the printed note again"));
            assertFalse(name + ": the wells are separate", old.contains(destination(4)) || next.contains(destination(2)));
            assertTrue(name + ": character counts", old.contains(screen.getString(R.string.i2p_names_r_dest, destination(2).length())));
            assertEquals(name, screen.getString(R.string.i2p_names_title_replace, "bravo.i2p"), text(screen, R.id.i2p_names_review_title));
            assertEquals(name + ": accessible title is exact", screen.getString(R.string.i2p_names_title_replace, "bravo.i2p"), view(screen, R.id.i2p_names_review_title).createAccessibilityNodeInfo().getText().toString());
            assertEquals(name, screen.getString(R.string.i2p_names_warn), text(screen, R.id.i2p_names_confirmation));
            assertEquals(name + ": Zorro kicker only", name.contains("zorro"), shown(view(screen, R.id.i2p_names_review_kicker)));
            // Preserve the gate failure, but still measure copy and targets in every matrix cell.
            try { assertInitialGate(name, screen, name.contains("zorro")); }
            catch (AssertionError failure) { gateFailures.add(failure.getMessage()); }
            commonStatus(screen, R.string.i2p_names_review);
            assertFalse(name + ": refresh waits for the decision", view(screen, R.id.i2p_names_refresh).isEnabled());
            assertFalse(name + ": Edit details waits", view(screen, R.id.i2p_names_edit_selected).isEnabled());
            final var scroll = (ScrollView) screen.findViewById(R.id.i2p_names_scroll);
            if (scroll.getChildAt(0).getHeight() > scroll.getHeight() + 40) assertTrue(name + ": review scrolled into view (" + scroll.getScrollY() + ")", scroll.getScrollY() > 0);
        });
        assertTrue(String.join("\n", gateFailures), gateFailures.isEmpty());
    }

    @Test public void addAndDeleteReviewsAndFirstUseAndInvalidStates() throws Exception {
        matrix("add-review", SOME, false, owner -> owner.seed(3, populated()), (screen, owner, w, h) -> {
            owner.drain(); draft(screen, "delta.i2p", destination(5), "From a synthetic note"); tap(screen, R.id.i2p_names_add); owner.drain();
        }, (name, screen, p) -> {
            assertReview(name, screen, true);
            assertTrue(name, wellText(screen, R.id.i2p_names_new_container).contains(destination(5)) && wellText(screen, R.id.i2p_names_old_container).contains(screen.getString(R.string.i2p_names_none)));
            assertEquals(name, screen.getString(R.string.i2p_names_title_add, "delta.i2p"), text(screen, R.id.i2p_names_review_title));
            assertInitialGate(name, screen, name.contains("zorro"));
        });
        matrix("delete-review", ALL, true, owner -> owner.seed(3, populated()), (screen, owner, w, h) -> {
            owner.drain(); chooseRow(screen, 2, w, h); tap(screen, R.id.i2p_names_delete); owner.drain();
        }, (name, screen, p) -> {
            assertReview(name, screen, true);
            assertTrue(name + ": the selected full record is named, never editor text",
                    wellText(screen, R.id.i2p_names_old_container).contains(destination(3)) && wellText(screen, R.id.i2p_names_old_container).contains(LONG_PROVENANCE));
            assertTrue(name + ": the new well says the name is removed", wellText(screen, R.id.i2p_names_new_container).contains(screen.getString(R.string.i2p_names_removed)));
            assertEquals(name, screen.getString(R.string.i2p_names_warn_delete), text(screen, R.id.i2p_names_confirmation));
            assertEquals(name + ": Delete accept says what it does", screen.getString(R.string.i2p_names_delete_accept), text(screen, R.id.i2p_names_confirm));
            assertEquals(name, screen.getString(R.string.i2p_names_title_delete, "charlie-synthetic-example-with-a-long-name.i2p"), text(screen, R.id.i2p_names_review_title));
            assertInitialGate(name, screen, name.contains("zorro"));
        });
        matrix("first-use", SOME, false, owner -> { }, (screen, owner, w, h) -> owner.drain(), (name, screen, p) -> {
            commonStatus(screen, R.string.i2p_names_never);
            assertTrue(name, shown(view(screen, R.id.i2p_names_setup_empty)) && view(screen, R.id.i2p_names_setup_empty).isEnabled());
            assertFalse(name + ": no list frame without mappings", shown(view(screen, R.id.i2p_names_entries_frame)));
            assertEquals(name, screen.getString(R.string.i2p_names_none), text(screen, R.id.i2p_names_selected));
            assertFalse(name + ": no mapping to replace/delete/copy", view(screen, R.id.i2p_names_replace).isEnabled() || view(screen, R.id.i2p_names_delete).isEnabled()
                    || view(screen, R.id.i2p_names_edit_selected).isEnabled());
            assertTrue(name + ": add stays available for a first mapping", view(screen, R.id.i2p_names_add).isEnabled());
            assertFalse(name + ": no generation before any setup", shown(view(screen, R.id.i2p_names_generation)));
            assertEquals(name + ": mascot only in Zorro", name.contains("zorro"), view(screen, R.id.i2p_names_mascot) != null && shown(view(screen, R.id.i2p_names_mascot)));
        });
        matrix("first-use-consent", ALL, true, owner -> { }, (screen, owner, w, h) -> { owner.drain(); tap(screen, R.id.i2p_names_setup_empty); owner.drain(); }, (name, screen, p) -> {
            assertReview(name, screen, true);
            assertEquals(screen.getString(R.string.i2p_names_empty_consent), text(screen, R.id.i2p_names_confirmation));
            assertEquals(screen.getString(R.string.i2p_names_empty_accept), text(screen, R.id.i2p_names_confirm));
            commonStatus(screen, R.string.i2p_names_empty_review);
        });
        matrix("invalid", SOME, false, owner -> owner.seed(3, populated()), (screen, owner, w, h) -> {
            owner.drain(); draft(screen, "Bad Name.i2p", destination(6), "x"); tap(screen, R.id.i2p_names_add); owner.drain();
        }, (name, screen, p) -> {
            commonStatus(screen, R.string.i2p_names_invalid); assertReview(name, screen, false);
            assertEquals(name + ": the typed draft is retained, not normalised", "Bad Name.i2p", text(screen, R.id.i2p_names_name));
            assertTrue(name + ": the decision can be made again", view(screen, R.id.i2p_names_add).isEnabled());
        });
    }

    @Test public void storageStatesAreTruthfulAndBlockChanges() throws Exception {
        final byte[] garbage = "not a naming record".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        matrix("corrupt", SOME, false, owner -> owner.corrupt(garbage), (screen, owner, w, h) -> owner.drain(), (name, screen, p) -> {
            commonStatus(screen, R.string.i2p_names_corrupt); assertReview(name, screen, false);
            for (int id : new int[]{R.id.i2p_names_add, R.id.i2p_names_replace, R.id.i2p_names_delete}) assertFalse(name + ": change blocked", view(screen, id).isEnabled());
            assertTrue(name + ": refresh remains", view(screen, R.id.i2p_names_refresh).isEnabled());
            assertFalse(name, shown(view(screen, R.id.i2p_names_setup_empty)));
        });
        // The untouched production owner on the host: its Android file backend genuinely cannot open outside the app process.
        matrix("unavailable-production-owner", SOME, false, owner -> { }, (screen, owner, w, h) ->
                awaitReal("production owner reports storage unavailable", () -> text(screen, R.id.i2p_names_status).equals(screen.getString(R.string.i2p_names_unavailable))
                        && !crypto.crab.app.purl.i2p.AndroidI2pNamingSession.get(screen).isBusy()), (name, screen, p) -> {
            commonStatus(screen, R.string.i2p_names_unavailable); assertReview(name, screen, false);
            for (int id : new int[]{R.id.i2p_names_add, R.id.i2p_names_replace, R.id.i2p_names_delete, R.id.i2p_names_edit_selected}) assertFalse(name, view(screen, id).isEnabled());
            assertFalse(name, shown(view(screen, R.id.i2p_names_setup_empty)));
        });
    }

    @Test public void loadingAndBusyOwnerStatesKeepTheDraftAndDisableDecisions() throws Exception {
        matrix("loading", SOME, false, owner -> owner.seed(3, populated()), (screen, owner, w, h) -> { /* read job deliberately not drained */ }, (name, screen, p) -> {
            commonStatus(screen, R.string.i2p_names_loading);
            for (int id : new int[]{R.id.i2p_names_add, R.id.i2p_names_replace, R.id.i2p_names_delete, R.id.i2p_names_refresh}) assertFalse(name + ": no decision while reading", view(screen, id).isEnabled());
        });
        final Application application = ApplicationProvider.getApplicationContext();
        configure(application, "en", PROFILES[0], 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        try (var owner = owner()) {
            owner.seed(3, populated());
            final var holder = launch(application);
            try {
                owner.drain();
                final var second = launch(application);
                try {
                    final var screen = second.get(); draft(screen, "kept.i2p", destination(7), "kept draft");
                    commonStatus(screen, R.string.i2p_names_busy);
                    assertFalse(view(screen, R.id.i2p_names_add).isEnabled()); assertFalse(view(screen, R.id.i2p_names_refresh).isEnabled());
                    assertEquals("kept.i2p", text(screen, R.id.i2p_names_name));
                } finally { retire(second, owner); }
            } finally { retire(holder, owner); }
        }
    }

    // ------------------------------------------------------------------ behaviour through the real commands
    @Test public void realCommandsReachTheNamingOwnerAndWriteExactBytes() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            configure(application, "en", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain();
                    final int w = 822, h = 1782;
                    // First use: review, cancel -> nothing written, nothing enrolled.
                    tap(screen, R.id.i2p_names_setup_empty); owner.drain();
                    assertEquals(screen.getString(R.string.i2p_names_empty_consent), text(screen, R.id.i2p_names_confirmation));
                    tap(screen, R.id.i2p_names_cancel);
                    assertFalse(Files.exists(owner.currentFile())); assertFalse(owner.hasEnrolment()); assertFalse(shown(view(screen, R.id.i2p_names_review_frame)));
                    // Add: the review names the exact entry; the write happens only on accept.
                    draft(screen, "alpha.i2p", destination(1), "first"); tap(screen, R.id.i2p_names_add); owner.drain();
                    assertTrue(wells(screen).contains(destination(1)));
                    assertFalse("nothing is written by a review", Files.exists(owner.currentFile()));
                    // Editing the draft after the review withdraws that decision.
                    type(screen, R.id.i2p_names_provenance, "first, edited"); owner.drain();
                    assertFalse(shown(view(screen, R.id.i2p_names_review_frame))); assertFalse(Files.exists(owner.currentFile()));
                    tap(screen, R.id.i2p_names_add); owner.drain(); openGate(screen, w, h); tap(screen, R.id.i2p_names_confirm); owner.drain();
                    commonStatus(screen, R.string.i2p_names_saved);
                    var snapshot = stored(owner);
                    assertEquals(1, snapshot.generation); assertEquals("first, edited", snapshot.entries.get(0).provenance); assertTrue(owner.hasEnrolment());
                    // Refresh reads the committed record back; Replace via Edit details.
                    tap(screen, R.id.i2p_names_refresh); owner.drain(); settle(screen, w, h);
                    assertEquals(1, ((ListView) view(screen, R.id.i2p_names_entries)).getChildCount());
                    tap(screen, R.id.i2p_names_edit_selected);
                    assertEquals("alpha.i2p", text(screen, R.id.i2p_names_name)); assertEquals(destination(1), text(screen, R.id.i2p_names_destination));
                    draft(screen, "alpha.i2p", destination(2), "second");
                    tap(screen, R.id.i2p_names_replace); owner.drain();
                    final String review = wells(screen);
                    assertTrue(review.contains(destination(1)) && review.contains(destination(2)));
                    openGate(screen, w, h);
                    tap(screen, R.id.i2p_names_confirm); owner.drain();
                    snapshot = stored(owner); assertEquals(2, snapshot.generation); assertEquals(destination(2), snapshot.entries.get(0).destination);
                    // Delete names the selected stored record, never the editor text.
                    tap(screen, R.id.i2p_names_refresh); owner.drain(); settle(screen, w, h);
                    type(screen, R.id.i2p_names_name, "unrelated.i2p");
                    tap(screen, R.id.i2p_names_delete); owner.drain();
                    assertTrue(wells(screen).contains(destination(2)));
                    assertFalse(wells(screen).contains("unrelated.i2p"));
                    openGate(screen, w, h);
                    tap(screen, R.id.i2p_names_confirm); owner.drain();
                    snapshot = stored(owner); assertEquals(3, snapshot.generation); assertTrue(snapshot.entries.isEmpty());
                    tap(screen, R.id.i2p_names_refresh); owner.drain(); settle(screen, w, h);
                    assertFalse(shown(view(screen, R.id.i2p_names_entries_frame))); assertEquals(screen.getString(R.string.i2p_names_none), text(screen, R.id.i2p_names_selected));
                } finally { retire(controller, owner); }
            }
        }
    }

    @Test public void rowChoiceIsTheListViewsSingleChoiceAndCancelsAPendingReview() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            configure(application, "en", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, populated());
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain();
                    chooseRow(screen, 1, 822, 1782);
                    final ListView list = (ListView) view(screen, R.id.i2p_names_entries);
                    assertEquals(1, list.getCheckedItemPosition());
                    assertTrue(text(screen, R.id.i2p_names_selected).contains(destination(2)));
                    settle(screen, 822, 1782);
                    assertTrue(list.getChildAt(1).isActivated()); assertFalse(list.getChildAt(0).isActivated());
                    assertEquals(screen.getString(R.string.appearance_selected), list.getChildAt(1).getStateDescription().toString());
                    assertNull(list.getChildAt(0).getStateDescription());
                    int rows = 0; for (int i = 0; i < 3; i++) rows += list.getChildAt(i).getHeight();
                    assertTrue("rows are not cut after the choice moved (" + list.getHeight() + " vs " + rows + ")", list.getHeight() >= rows);
                    tap(screen, R.id.i2p_names_delete); owner.drain();
                    assertTrue(shown(view(screen, R.id.i2p_names_review_frame)));
                    chooseRow(screen, 2, 822, 1782); owner.drain();
                    assertFalse("choosing another mapping withdraws the review", shown(view(screen, R.id.i2p_names_review_frame)));
                    assertEquals(screen.getString(R.string.i2p_names_local), text(screen, R.id.i2p_names_status));
                } finally { retire(controller, owner); }
            }
        }
    }

    @Test public void recreationKeepsTheDraftAndTheExactReviewAndBackClosesTheEditor() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        configure(application, "en", PROFILES[0], 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        try (var owner = owner()) {
            owner.seed(3, populated());
            var controller = launch(application);
            try {
                owner.drain();
                draft(controller.get(), "delta.i2p", destination(5), "kept note"); tap(controller.get(), R.id.i2p_names_add); owner.drain();
                assertTrue(shown(view(controller.get(), R.id.i2p_names_review_frame)));
                controller.recreate(); owner.drain();
                final I2pNamesActivity again = controller.get();
                assertEquals("delta.i2p", text(again, R.id.i2p_names_name)); assertEquals("kept note", text(again, R.id.i2p_names_provenance));
                assertTrue("the exact pending review survives recreation", shown(view(again, R.id.i2p_names_review_frame)));
                assertTrue(wells(again).contains(destination(5)));
                assertEquals("recreation neither commits nor replays", 3, stored(owner).generation);
                tap(again, R.id.i2p_names_back);
                assertTrue(again.isFinishing());
            } finally { retire(controller, owner); }
            assertFalse("Back/destroy retires the unaccepted editor", owner.session().isBusy());
            assertEquals(3, stored(owner).generation);
        }
    }

    @Test public void inheritedOffsetAndStaleEditCallbackCannotReadANewCandidate() throws Exception {
        final Application app=ApplicationProvider.getApplicationContext();
        for (boolean settleEdit : new boolean[]{false,true}) for (int navigation = 0; navigation < 3; navigation++) {
            configure(app,"en",PROFILES[0],0,Appearance.Skin.ZORRO,Appearance.Mode.LIGHT);
            try(var owner=owner()) {
                owner.seed(3,populated()); final var controller=launch(app);
                try {
                    final var screen=controller.get(); owner.drain(); settle(screen,822,1782);
                    chooseRow(screen,1,822,1782); tap(screen,R.id.i2p_names_edit_selected);
                    if(settleEdit) settle(screen,822,1782);
                    type(screen,R.id.i2p_names_destination,destination(4));
                    if(settleEdit) {
                        settle(screen,822,1782);
                        final View cmd=view(screen,R.id.i2p_names_replace);
                        cmd.requestRectangleOnScreen(new Rect(0,0,cmd.getWidth(),cmd.getHeight()),true);
                        settle(screen,822,1782);
                    }
                    tap(screen,R.id.i2p_names_replace); owner.drain();
                    assertFalse("New decision is gated before presentation",view(screen,R.id.i2p_names_confirm).isEnabled());
                    settle(screen,822,1782);
                    assertFalse("Layout or stale draft scrolling did not count as reading",view(screen,R.id.i2p_names_confirm).isEnabled());
                    final var scroll=(ScrollView)view(screen,R.id.i2p_names_scroll);
                    if (navigation == 0) scroll.scrollTo(0,scroll.getChildAt(0).getHeight());
                    else {
                        scroll.setSmoothScrollingEnabled(false);
                        for (int step = 0; step < 24 && !view(screen,R.id.i2p_names_confirm).isEnabled(); step++) {
                            if (navigation == 1) assertTrue("Keyboard page scroll handled", scroll.executeKeyEvent(
                                    new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_PAGE_DOWN)));
                            else assertTrue("Accessibility page scroll handled", scroll.performAccessibilityAction(
                                    android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null));
                            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400));
                            scroll.computeScroll();
                            settle(screen,822,1782);
                        }
                    }
                    settle(screen,822,1782);
                    assertTrue("Actual review navigation offers Accept: " + navigation,view(screen,R.id.i2p_names_confirm).isEnabled());
                    scroll.scrollTo(0,0); settle(screen,822,1782);
                    assertTrue("Returning up retains the same candidate's reading",view(screen,R.id.i2p_names_confirm).isEnabled());
                    tap(screen,R.id.i2p_names_cancel); owner.drain(); settle(screen,822,1782);
                    type(screen,R.id.i2p_names_destination,destination(5));
                    tap(screen,R.id.i2p_names_replace); owner.drain(); settle(screen,822,1782);
                    assertFalse("A different candidate starts unread",view(screen,R.id.i2p_names_confirm).isEnabled());
                    assertTrue("Cancel is always available",view(screen,R.id.i2p_names_cancel).isEnabled());
                    assertEquals("No automatic write",3,stored(owner).generation);
                } finally { retire(controller,owner); }
            }
        }
    }

    @Test public void mappingContentEndUnlocksWithoutReadingDecorativePadding() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        for (boolean empty : new boolean[]{false, true}) for (int font : new int[]{1, 2}) {
            configure(app, "en", new int[]{320,480,font}, 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, populated()); final var controller = launch(app);
                try {
                    final var screen = controller.get(); owner.drain(); settle(screen, 640, 960);
                    chooseRow(screen, 1, 640, 960); tap(screen, R.id.i2p_names_edit_selected);
                    type(screen, R.id.i2p_names_destination, destination(4));
                    type(screen, R.id.i2p_names_provenance, empty ? "" : "Unverified source note. ".repeat(20));
                    tap(screen, R.id.i2p_names_replace); owner.drain(); settle(screen, 640, 960);
                    assertFalse("New review starts unread", view(screen, R.id.i2p_names_confirm).isEnabled());
                    final ViewGroup well = (ViewGroup)((ViewGroup)view(screen,R.id.i2p_names_new_container)).getChildAt(0);
                    final TextView last = well.findViewById(empty ? R.id.i2p_names_entry_prov_none : R.id.i2p_names_entry_prov);
                    final ScrollView scroll = screen.findViewById(R.id.i2p_names_scroll);
                    final Rect area = new Rect(0,0,last.getWidth(),last.getHeight());
                    scroll.offsetDescendantRectToMyCoords(last,area);
                    final int atEnd = area.bottom - scroll.getHeight() + scroll.getPaddingBottom();
                    scroll.scrollTo(0,atEnd-3); settle(screen,640,960);
                    assertFalse("Actual data still below view must not unlock",view(screen,R.id.i2p_names_confirm).isEnabled());
                    scroll.scrollTo(0,atEnd); settle(screen,640,960);
                    assertTrue("Complete data is sufficient; blank well padding is not data",view(screen,R.id.i2p_names_confirm).isEnabled());
                    if(empty) {
                        assertTrue("Keyboard can reach the explicit empty-source marker",last.isFocusable());
                        assertFalse("Marker remains separate from selectable mapping data",last.isTextSelectable());
                    }
                    assertEquals("Reading never accepts a mapping",3,stored(owner).generation);
                } finally {retire(controller,owner);}
            }
        }
    }

    @Test public void aSwipeInsideTheBoundedDestinationScrollsItsText() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            configure(app, "en", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, populated()); final var controller = launch(app);
                try {
                    final var screen = controller.get(); owner.drain();
                    draft(screen, "synthetic.i2p", destination(4), ""); settle(screen, 822, 1782);
                    final EditText field = screen.findViewById(R.id.i2p_names_destination);
                    field.requestFocus(); field.setSelection(0); settle(screen, 822, 1782);
                    field.requestRectangleOnScreen(new Rect(0, 0, field.getWidth(), field.getHeight()), true);
                    settle(screen, 822, 1782); field.scrollTo(0, 0);
                    final ScrollView scroll = screen.findViewById(R.id.i2p_names_scroll);
                    assertTrue("Long text has more content below its viewport", field.canScrollVertically(1));
                    final long directDown = android.os.SystemClock.uptimeMillis();
                    for (int step = 0; step <= 6; step++) {
                        final var event = android.view.MotionEvent.obtain(directDown, directDown + step * 60,
                                step == 0 ? android.view.MotionEvent.ACTION_DOWN : step == 6 ? android.view.MotionEvent.ACTION_UP : android.view.MotionEvent.ACTION_MOVE,
                                field.getWidth() / 2f, field.getHeight() * (.8f - Math.min(step, 5) * .08f), 0);
                        event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                        try { field.dispatchTouchEvent(event); } finally { event.recycle(); }
                    }
                    assertTrue("Positive control: the same gesture scrolls TextView itself", field.getScrollY() > 0);
                    field.scrollTo(0, 0);
                    final int pageY = scroll.getScrollY();
                    final int[] location = new int[2]; field.getLocationInWindow(location);
                    final View root = content(screen); final int[] origin = new int[2]; root.getLocationInWindow(origin);
                    final float x = location[0] - origin[0] + field.getWidth() / 2f;
                    final float y = location[1] - origin[1] + field.getHeight() * .8f;
                    final long down = android.os.SystemClock.uptimeMillis();
                    for (int step = 0; step <= 6; step++) {
                        final var event = android.view.MotionEvent.obtain(down, down + step * 60,
                                step == 0 ? android.view.MotionEvent.ACTION_DOWN : step == 6 ? android.view.MotionEvent.ACTION_UP : android.view.MotionEvent.ACTION_MOVE,
                                x, y - Math.min(step, 5) * field.getHeight() * .08f, 0);
                        event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                        try { root.dispatchTouchEvent(event); } finally { event.recycle(); }
                    }
                    assertTrue("A real parent-dispatched swipe scrolls the bounded text: " + skin, field.getScrollY() > 0);
                    assertEquals("The containing page does not steal the inner swipe", pageY, scroll.getScrollY());
                    final int last = Math.max(0, field.getLayout().getHeight() - field.getHeight()
                            + field.getCompoundPaddingTop() + field.getCompoundPaddingBottom());
                    field.scrollTo(0, last);
                    assertFalse("Inner viewport is at its bottom edge", field.canScrollVertically(1));
                    assertTrue("Page has content below the field", scroll.canScrollVertically(1));
                    final long edgeDown = android.os.SystemClock.uptimeMillis();
                    for (int step = 0; step <= 6; step++) {
                        final var event = android.view.MotionEvent.obtain(edgeDown, edgeDown + step * 60,
                                step == 0 ? android.view.MotionEvent.ACTION_DOWN : step == 6 ? android.view.MotionEvent.ACTION_UP : android.view.MotionEvent.ACTION_MOVE,
                                x, y - Math.min(step, 5) * field.getHeight() * .08f, 0);
                        event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                        try { root.dispatchTouchEvent(event); } finally { event.recycle(); }
                    }
                    assertTrue("A drag at the text edge returns scrolling to the page", scroll.getScrollY() > pageY);
                    assertEquals("Touch scrolling does not edit the full value", destination(4), field.getText().toString());
                } finally { retire(controller, owner); }
            }
        }
    }

    @Test public void longDraftFieldsStayBoundedWithoutTruncatingTheirValues() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (int profile = 0; profile < PROFILES.length; profile++) {
            configure(app, "en", PROFILES[profile], profile, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, populated()); final var controller = launch(app);
                try {
                    final var screen = controller.get(); owner.drain();
                    final float density = screen.getResources().getDisplayMetrics().density;
                    final int width = Math.round(PROFILES[profile][0] * density), height = Math.round(PROFILES[profile][1] * density);
                    final String value = destination(4), note = "Unverified source note. ".repeat(100);
                    draft(screen, "synthetic.i2p", value, note); settle(screen, width, height);
                    for (int id : new int[]{R.id.i2p_names_destination, R.id.i2p_names_provenance}) {
                        final EditText field = screen.findViewById(id);
                        assertTrue("Long editable content stays in at most five visible lines: " + skin + "/" + profile + "/" + id
                                        + " height=" + field.getHeight() + " line=" + field.getLineHeight() + " pad=" + (field.getCompoundPaddingTop()+field.getCompoundPaddingBottom()) + " min=" + field.getMinLines() + " max=" + field.getMaxLines(),
                                field.getHeight() <= field.getLayout().getLineTop(Math.min(5, field.getLayout().getLineCount()))
                                        + field.getCompoundPaddingTop() + field.getCompoundPaddingBottom() + 1);
                        assertNull("No ellipsis hides editable content", field.getEllipsize());
                        final String expected = id == R.id.i2p_names_destination ? value : note;
                        assertEquals("Complete value is retained", expected, field.getText().toString());
                        field.requestFocus(); field.setSelection(field.length()); settle(screen, width, height);
                        assertEquals("Caret can reach the full value's end", expected.length(), field.getSelectionEnd());
                        assertEquals("Caret navigation preserves the full value", expected, field.getText().toString());
                    }
                    assertEquals("Editing a long draft writes nothing", 3, stored(owner).generation);
                } finally { retire(controller, owner); }
            }
        }
    }

    /** An accessibility click must enter the review, not leave the service on the old draft command. */
    @Test public void accessibilityReplacementStartsAtTheNewReviewHeading() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        final var manager = (android.view.accessibility.AccessibilityManager) app.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
        final var access = Shadows.shadowOf(manager);
        access.setEnabled(true); access.setTouchExplorationEnabled(true);
        try {
            for (var skin : Appearance.Skin.values()) for (int profile : new int[]{0, 1}) {
                configure(app, "en", PROFILES[profile], profile, skin, Appearance.Mode.LIGHT);
                try (var owner = owner()) {
                    owner.seed(3, populated()); final var controller = launch(app);
                    try {
                        final var screen = controller.get(); owner.drain(); settle(screen, 822, 1782);
                        chooseRow(screen, 1, 822, 1782); tap(screen, R.id.i2p_names_edit_selected);
                        type(screen, R.id.i2p_names_destination, destination(4)); settle(screen, 822, 1782);
                        final View replace = view(screen, R.id.i2p_names_replace);
                        replace.requestRectangleOnScreen(new Rect(0, 0, replace.getWidth(), replace.getHeight()), true);
                        assertTrue("Old action can receive accessibility focus", replace.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
                        assertTrue("Accessibility activates Replace", replace.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null));
                        owner.drain(); settle(screen, 822, 1782);
                        final View heading = view(screen, R.id.i2p_names_review_title);
                        assertTrue("Review owns input focus rather than the old editor", heading.isFocused());
                        assertTrue("New review heading owns accessibility focus: " + skin + "/" + profile, heading.isAccessibilityFocused());
                        assertFalse("Disabled old action no longer owns accessibility focus", replace.isAccessibilityFocused());
                        final Rect visible = new Rect();
                        assertTrue("Review heading is visible", heading.getGlobalVisibleRect(visible));
                        assertEquals("Complete review heading is in view", heading.getHeight(), visible.height());
                        assertEquals("Focusing the heading never reads Zorro's identities", skin == Appearance.Skin.CLEAR, view(screen, R.id.i2p_names_confirm).isEnabled());
                        assertEquals("Navigation writes no mapping", 3, stored(owner).generation);
                    } finally { retire(controller, owner); }
                }
            }
        } finally { access.setTouchExplorationEnabled(false); access.setEnabled(false); }
    }

    // ------------------------------------------------------------------ Zorro reading gate + dock (presentation over the unchanged owner)
    @Test public void zorroOffersAcceptOnlyAfterTheMappingsWereScrolledThroughAndCancelIsAlwaysReachable() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (int p : new int[]{0, 2}) { // phone (sticky dock) and 320x480@200% (dock falls back to the end of the review)
            configure(application, "en", PROFILES[p], p, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, populated());
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain();
                    final float density = screen.getResources().getDisplayMetrics().density;
                    final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                    chooseRow(screen, 1, w, h); tap(screen, R.id.i2p_names_edit_selected);
                    // Finish the Edit UI turn before typing and opening its review.
                    settle(screen, w, h);
                    type(screen, R.id.i2p_names_destination, destination(4)); tap(screen, R.id.i2p_names_replace); owner.drain();
                    final var scroll = (ScrollView) view(screen, R.id.i2p_names_scroll);
                    scroll.scrollTo(0, 0); settle(screen, w, h); scroll.scrollTo(0, 0); idle(); settle(screen, w, h);
                    final View dock = view(screen, R.id.i2p_names_dock);
                    final boolean inline = dock.getParent() == view(screen, R.id.i2p_names_dock_inline);
                    assertEquals("dock is sticky on a phone and inline on a very short window", p == 2, inline);
                    assertFalse("Accept waits for reading", view(screen, R.id.i2p_names_confirm).isEnabled());
                    assertTrue(shown(view(screen, R.id.i2p_names_dock_hint)));
                    assertEquals(screen.getString(R.string.i2p_names_gate_both), text(screen, R.id.i2p_names_dock_hint));
                    assertTrue("Cancel reachable while Accept waits", view(screen, R.id.i2p_names_cancel).isEnabled() && shown(view(screen, R.id.i2p_names_cancel))
                            && view(screen, R.id.i2p_names_cancel).getHeight() >= Math.round(48 * density) - 1);
                    if (!inline) assertTrue("sticky dock sits below the scroll area", dock.getParent() == view(screen, R.id.i2p_names_dock_slot));
                    // A click that reaches the listener while the gate is closed is ignored: nothing is accepted or written.
                    assertTrue(view(screen, R.id.i2p_names_confirm).performClick());
                    owner.drain(); assertEquals(3, stored(owner).generation); assertTrue(shown(view(screen, R.id.i2p_names_review_frame)));
                    // Scrolling to the end of the review offers Accept; the Editor then accepts the exact displayed candidate.
                    scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); idle(); settle(screen, w, h);
                    scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); idle();
                    assertTrue("Accept offered after reading", view(screen, R.id.i2p_names_confirm).isEnabled());
                    scroll.scrollTo(0,0); settle(screen,w,h);
                    assertTrue("Reading stays valid after scrolling back", view(screen, R.id.i2p_names_confirm).isEnabled());
                    assertFalse(shown(view(screen, R.id.i2p_names_dock_hint)));
                    tap(screen, R.id.i2p_names_confirm); owner.drain();
                    assertEquals(4, stored(owner).generation); assertEquals(destination(4), stored(owner).entries.get(1).destination);
                } finally { retire(controller, owner); }
            }
        }
        // Delete has one real mapping (the new side is "None"), so only that one gates; Cancel withdraws the review and restores the page.
        configure(application, "en", PROFILES[3], 3, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        try (var owner = owner()) {
            owner.seed(3, populated());
            final var controller = launch(application);
            try {
                final I2pNamesActivity screen = controller.get(); owner.drain();
                tap(screen, R.id.i2p_names_delete); owner.drain();
                assertEquals(screen.getString(R.string.i2p_names_gate_one), text(screen, R.id.i2p_names_dock_hint) + "");
                assertFalse(shown(view(screen, R.id.i2p_names_section))); assertFalse(shown(view(screen, R.id.i2p_names_draft_panel)));
                tap(screen, R.id.i2p_names_cancel);
                assertTrue(shown(view(screen, R.id.i2p_names_section))); assertTrue(shown(view(screen, R.id.i2p_names_draft_panel)));
                assertEquals(3, stored(owner).generation);
            } finally { retire(controller, owner); }
        }
        // Clear has no reading gate: its Accept is offered with the review and sits inside the review card.
        configure(application, "en", PROFILES[0], 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        try (var owner = owner()) {
            owner.seed(3, populated());
            final var controller = launch(application);
            try {
                final I2pNamesActivity screen = controller.get(); owner.drain();
                tap(screen, R.id.i2p_names_delete); owner.drain();
                assertTrue(view(screen, R.id.i2p_names_confirm).isEnabled()); assertNull(view(screen, R.id.i2p_names_dock_slot));
            } finally { retire(controller, owner); }
        }
    }

    // ------------------------------------------------------------------ draft counter, truthful paste attribution, derived b32
    @Test public void counterPasteAttributionAndDerivedB32FollowTheActualDraft() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            configure(application, "en", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, populated());
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain();
                    final var field = (EditText) view(screen, R.id.i2p_names_destination);
                    assertFalse("no counter for an empty draft", shown(view(screen, R.id.i2p_names_destination_count)));
                    assertEquals(screen.getString(R.string.i2p_names_derived_none), text(screen, R.id.i2p_names_derived));
                    final String d = destination(9), b32 = entry("x.i2p", 9, "").standardB32;
                    // Typed text: counted, never called a paste.
                    type(screen, R.id.i2p_names_destination, d);
                    assertEquals(screen.getString(R.string.i2p_names_count, d.length()), text(screen, R.id.i2p_names_destination_count));
                    assertEquals(screen.getString(R.string.i2p_names_derived, b32), text(screen, R.id.i2p_names_derived));
                    // A clipboard paste reported by the framework is attributed...
                    field.setText("");
                    ViewCompat.performReceiveContent(field, new ContentInfoCompat.Builder(ClipData.newPlainText("t", d), ContentInfoCompat.SOURCE_CLIPBOARD).build());
                    assertEquals(d, field.getText().toString());
                    assertEquals(screen.getString(R.string.i2p_names_count_pasted, d.length()), text(screen, R.id.i2p_names_destination_count));
                    idle(); // a later edit is a separate message from the framework paste call
                    // ...until the next edit, which is not a paste.
                    field.getText().append("x");
                    assertEquals(screen.getString(R.string.i2p_names_count, d.length() + 1), text(screen, R.id.i2p_names_destination_count));
                    assertEquals("an invalid draft derives nothing", screen.getString(R.string.i2p_names_derived_none), text(screen, R.id.i2p_names_derived));
                    // Text from another source (drag and drop) is not called a paste, and neither is Edit details.
                    field.setText("");
                    ViewCompat.performReceiveContent(field, new ContentInfoCompat.Builder(ClipData.newPlainText("t", d), ContentInfoCompat.SOURCE_DRAG_AND_DROP).build());
                    assertEquals(screen.getString(R.string.i2p_names_count, d.length()), text(screen, R.id.i2p_names_destination_count));
                    chooseRow(screen, 0, 822, 1782); tap(screen, R.id.i2p_names_edit_selected);
                    assertEquals(screen.getString(R.string.i2p_names_count, destination(1).length()), text(screen, R.id.i2p_names_destination_count));
                    assertEquals(screen.getString(R.string.i2p_names_derived, entry("x.i2p", 1, "").standardB32), text(screen, R.id.i2p_names_derived));
                } finally { retire(controller, owner); }
            }
        }
    }

    // ------------------------------------------------------------------ original entries into the existing draft/copy flow and the Clear rail
    @Test public void reviewExplanationExistsInBothDesignsAndPhoneAndWideLayouts() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) for (final var locale : ALL) for (int p : new int[] {0, 1, 3}) {
            configure(application, locale, PROFILES[p], p, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, populated()); final var controller = launch(application);
                try {
                    final var screen = controller.get(); owner.drain();
                    final int w = PROFILES[p][0] * 2, h = PROFILES[p][1] * 2; settle(screen, w, h);
                    final TextView note = screen.findViewById(R.id.i2p_names_review_note);
                    assertNotNull(skin + " " + locale + " profile " + p, note);
                    assertTrue(shown(note)); assertEquals(screen.getString(R.string.i2p_names_review_note), note.getText().toString());
                    assertNotNull(note.getLayout()); assertEquals(note.length(), note.getLayout().getLineEnd(note.getLineCount() - 1));
                    for (int line = 0; line < note.getLineCount(); line++) assertEquals(0, note.getLayout().getEllipsisCount(line));
                    assertTrue(note.getWidth() <= ((View) note.getParent()).getWidth());
                } finally { retire(controller, owner); }
            }
        }
    }

    @Test public void oneEditEntryAndDistinctReviewCommandsPreserveChangesAndRefuseNoOps() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            configure(application, "en", PROFILES[1], 1, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, populated());
                final var controller = launch(application);
                try {
                    final var screen = controller.get(); owner.drain(); settle(screen, 822, 1782);
                    chooseRow(screen, 1, 822, 1782);
                    tap(screen, R.id.i2p_names_edit_selected);
                    assertEquals("bravo.i2p", text(screen, R.id.i2p_names_name));
                    assertEquals(destination(2), text(screen, R.id.i2p_names_destination));
                    assertTrue(view(screen, R.id.i2p_names_destination).hasFocus());
                    assertEquals("Replace", text(screen, R.id.i2p_names_replace));
                    assertEquals("Delete", text(screen, R.id.i2p_names_delete));
                    // The old ambiguous shortcut must not return beside Edit details.
                    final int obsolete = screen.getResources().getIdentifier("i2p_names_replace_entry", "id", screen.getPackageName());
                    assertTrue(obsolete == 0 || screen.findViewById(obsolete) == null);
                    tap(screen, R.id.i2p_names_replace); owner.drain();
                    assertEquals(screen.getString(R.string.i2p_names_unchanged), text(screen, R.id.i2p_names_status));
                    assertFalse(shown(view(screen, R.id.i2p_names_review_frame)));
                    draft(screen, "bravo.i2p", destination(5), "Changed source");
                    tap(screen, R.id.i2p_names_add); owner.drain();
                    assertEquals(screen.getString(R.string.i2p_names_invalid), text(screen, R.id.i2p_names_status));
                    tap(screen, R.id.i2p_names_replace); owner.drain();
                    assertTrue(shown(view(screen, R.id.i2p_names_review_frame)));
                    assertTrue(wells(screen).contains(destination(2)));
                    assertTrue(wells(screen).contains(destination(5)));
                    tap(screen, R.id.i2p_names_cancel); owner.drain();
                    assertEquals(destination(5), text(screen, R.id.i2p_names_destination));
                    assertEquals(3, stored(owner).generation);
                    tap(screen, R.id.i2p_names_delete); owner.drain();
                    assertTrue(shown(view(screen, R.id.i2p_names_review_frame)));
                    tap(screen, R.id.i2p_names_cancel); owner.drain();
                    assertEquals(3, stored(owner).generation);
                } finally { retire(controller, owner); }
            }
        }
    }

    @Test public void clearEntriesIntoTheDraftAndRailAndZorroLayoutDifferences() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        configure(application, "en", PROFILES[3], 3, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        try (var owner = owner()) {
            owner.seed(3, populated());
            final var controller = launch(application);
            try {
                final I2pNamesActivity screen = controller.get(); owner.drain(); settle(screen, 1800, 1200);
                final var visit = view(screen, R.id.nav_browse);
                assertNotNull("Clear wide shows the navigation rail", visit);
                assertTrue(visit.isSelected()); assertEquals(screen.getString(R.string.appearance_selected), visit.getStateDescription().toString());
                assertFalse(view(screen, R.id.nav_clean).isSelected());
                assertTrue(view(screen, R.id.i2p_names_edit_selected).isEnabled());
                tap(screen, R.id.i2p_names_add_entry);
                assertTrue("Add a name enters the existing draft", view(screen, R.id.i2p_names_name).hasFocus());
                chooseRow(screen, 1, 1800, 1200);
                tap(screen, R.id.i2p_names_edit_selected);
                assertEquals("bravo.i2p", text(screen, R.id.i2p_names_name)); assertEquals(destination(2), text(screen, R.id.i2p_names_destination));
                assertTrue("Edit details enters the Destination field of the copied draft", view(screen, R.id.i2p_names_destination).hasFocus());
                assertEquals(screen.getString(R.string.i2p_names_selected_name, "bravo.i2p"), text(screen, R.id.i2p_names_selected_name));
                assertEquals("nothing is reviewed or written by an entry", 3, stored(owner).generation);
                assertFalse(shown(view(screen, R.id.i2p_names_review_frame)));
            } finally { retire(controller, owner); }
        }
        configure(application, "en", PROFILES[3], 3, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        try (var owner = owner()) {
            final var controller = launch(application);
            try {
                final I2pNamesActivity screen = controller.get(); owner.drain();
                assertNull("Zorro tablet has no rail (as its original)", view(screen, R.id.nav_browse));
                assertNull(view(screen, R.id.i2p_names_add_entry));
                assertTrue("Zorro keeps Review Delete beside Add and Replace", view(screen, R.id.i2p_names_delete).getParent() == view(screen, R.id.i2p_names_add).getParent());
            } finally { retire(controller, owner); }
        }
    }

    // ------------------------------------------------------------------ cycle 2: what a button really paints, not only isEnabled()
    private enum Role { FILLED, TONAL, OUTLINED, TEXT, DANGER_TEXT, DANGER, DANGER_FILLED }

    private static void assertEnabledLook(String what, I2pNamesActivity screen, int id, boolean zorro, Role role) {
        final var b = (MaterialButton) view(screen, id); final var c = b.getContext(); final float density = c.getResources().getDisplayMetrics().density;
        assertTrue(what + " is enabled", b.isEnabled()); assertTrue(what + " is laid out", b.getWidth() > 0);
        final int p = paintAt(b, Math.round(6 * density), b.getHeight() / 2);
        final int bg, text; // bg 0 = nothing painted behind the label
        switch (role) {
            case FILLED: bg = zorro ? enabledColor(c.getColorStateList(R.color.e_btn_bg_primary)) : c.getColor(R.color.b_primary);
                text = zorro ? enabledColor(c.getColorStateList(R.color.e_btn_text_primary)) : c.getColor(R.color.b_on_primary); break;
            case TONAL: bg = enabledColor(c.getColorStateList(R.color.b_btn_tonal_bg)); text = enabledColor(c.getColorStateList(R.color.b_btn_tonal_fg)); break;
            case OUTLINED: bg = zorro ? enabledColor(c.getColorStateList(R.color.e_btn_bg_surface)) : 0;
                text = zorro ? enabledColor(c.getColorStateList(R.color.e_btn_text_ink)) : enabledColor(c.getColorStateList(R.color.b_btn_outlined_fg)); break;
            case TEXT: bg = zorro ? enabledColor(c.getColorStateList(R.color.e_btn_bg_surface)) : 0;
                text = zorro ? enabledColor(c.getColorStateList(R.color.e_btn_text_ink)) : c.getColor(R.color.b_primary); break;
            case DANGER_TEXT: bg = 0; text = c.getColor(R.color.b_error); break;
            case DANGER: bg = c.getColor(R.color.e_surface); text = c.getColor(R.color.e_danger_text); break;
            default: bg = c.getColor(R.color.b_error); text = c.getColor(R.color.b_on_error);
        }
        if (bg == 0) assertEquals(what + ": nothing painted behind an outlined/text label", 0, Color.alpha(p));
        else assertEquals(what + ": enabled button paints its own fill, not a disabled one (" + Integer.toHexString(p) + ") state=" + java.util.Arrays.toString(b.getDrawableState())
                + " tintNow=" + (b.getBackgroundTintList() == null ? null : Integer.toHexString(now(b.getBackgroundTintList(), b))) + " chain=" + chain(b.getBackground()), opaque(bg), opaque(p));
        assertEquals(what + ": enabled label colour", opaque(text), opaque(now(b.getTextColors(), b)));
        assertNull(what + ": no disabled dashed boundary", b.getForeground());
        if (role == Role.DANGER) { assertTrue(what + ": destructive stroke", b.getStrokeWidth() > 0); assertEquals(opaque(c.getColor(R.color.e_danger_stroke)), opaque(now(b.getStrokeColor(), b))); }
    }
    /** A command that lives in the selection block is not drawn at all while the list has no row (nothing to select); every other disabled command keeps its painted look. */
    private static void assertDisabledLookOrAbsent(String what, I2pNamesActivity screen, int id, boolean zorro, DisabledActionStyle.Kind reason) {
        final View command = view(screen, id);
        if (contains(view(screen, R.id.i2p_names_selection_block), command)) { assertFalse(what + " is not offered without a row", shown(command)); assertFalse(what + " stays disabled", command.isEnabled()); }
        else assertDisabledLook(what, screen, id, zorro, reason);
    }
    private static void assertDisabledLook(String what, I2pNamesActivity screen, int id, boolean zorro, DisabledActionStyle.Kind reason) {
        final var b = (MaterialButton) view(screen, id); final var c = b.getContext(); final float density = c.getResources().getDisplayMetrics().density;
        assertFalse(what + " is disabled", b.isEnabled()); assertTrue(what + " is laid out", b.getWidth() > 0);
        final int p = paintAt(b, Math.round(6 * density), b.getHeight() / 2);
        assertEquals(what + ": disabled fill", opaque(c.getColor(zorro ? R.color.e_paper : R.color.b_disabled_container)), opaque(p));
        assertEquals(what + ": disabled label", opaque(c.getColor(zorro ? R.color.e_disabled_text : R.color.b_on_disabled)), opaque(now(b.getTextColors(), b)));
        final int glyph = zorro ? (reason == DisabledActionStyle.Kind.LATER ? R.drawable.e_ic_wait : R.drawable.e_ic_lock) : (reason == DisabledActionStyle.Kind.LATER ? R.drawable.b_ic_hourglass : R.drawable.b_ic_lock);
        assertTrue(what + ": shows the " + reason + " glyph", sameGlyph(b, glyph));
        if (zorro) assertNotNull(what + ": dashed disabled boundary", b.getForeground());
        else { assertTrue(what + ": disabled boundary", b.getStrokeWidth() > 0); assertEquals(opaque(c.getColor(R.color.b_disabled_outline)), opaque(now(b.getStrokeColor(), b))); }
    }

    @Test public void buttonsPaintTheirActualStateNotJustTheEnabledFlag() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            final boolean zorro = skin == Appearance.Skin.ZORRO; final String at = skin + "/" + mode + ": ";
            configure(application, "en", PROFILES[0], 0, skin, mode);
            final int w = 822, h = 1782;
            try (var owner = owner()) {
                owner.seed(3, populated());
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain(); settle(screen, w, h);
                    assertEnabledLook(at + "Review Add", screen, R.id.i2p_names_add, zorro, Role.FILLED);
                    assertEnabledLook(at + "Review Replace", screen, R.id.i2p_names_replace, zorro, Role.OUTLINED);
                    assertEnabledLook(at + "Delete command", screen, R.id.i2p_names_delete, zorro, zorro ? Role.DANGER : Role.DANGER_TEXT);
                    assertEnabledLook(at + "Edit details", screen, R.id.i2p_names_edit_selected, zorro, zorro ? Role.OUTLINED : Role.TEXT);
                    if (!zorro) {
                        assertEnabledLook(at + "Add a name", screen, R.id.i2p_names_add_entry, false, Role.TONAL);

                    }
                    // Add review: Clear commits with a filled primary; Zorro waits (hourglass) until read, then is the filled commit.
                    draft(screen, "delta.i2p", destination(5), "From a synthetic note"); tap(screen, R.id.i2p_names_add); owner.drain();
                    final var scroll = (ScrollView) view(screen, R.id.i2p_names_scroll); scroll.scrollTo(0, 0); settle(screen, w, h); scroll.scrollTo(0, 0); idle(); settle(screen, w, h);
                    if (zorro) {
                        assertDisabledLook(at + "Accept while unread", screen, R.id.i2p_names_confirm, true, DisabledActionStyle.Kind.LATER);
                        assertEnabledLook(at + "Cancel", screen, R.id.i2p_names_cancel, true, Role.OUTLINED);
                        openGate(screen, w, h); settle(screen, w, h);
                    }
                    assertEnabledLook(at + "Accept Add", screen, R.id.i2p_names_confirm, zorro, Role.FILLED);
                    assertNull(at + "enabled Accept is text-only", ((MaterialButton) view(screen, R.id.i2p_names_confirm)).getIcon());
                    assertEquals(screen.getString(R.string.i2p_names_confirm), text(screen, R.id.i2p_names_confirm));
                    tap(screen, R.id.i2p_names_cancel); settle(screen, w, h);
                    assertEnabledLook(at + "Review Add after Cancel (restored)", screen, R.id.i2p_names_add, zorro, Role.FILLED);
                    // Delete review: destructive appearance on enabled Accept (filled error / outlined error), Delete wording.
                    chooseRow(screen, 1, w, h); tap(screen, R.id.i2p_names_delete); owner.drain(); settle(screen, w, h);
                    if (zorro) { scroll.scrollTo(0, 0); idle(); settle(screen, w, h); 
                        // One mapping that already fits in the viewport counts as reached; otherwise Accept waits with the hourglass look.
                        if (!view(screen, R.id.i2p_names_confirm).isEnabled()) assertDisabledLook(at + "Delete Accept while unread", screen, R.id.i2p_names_confirm, true, DisabledActionStyle.Kind.LATER);
                        openGate(screen, w, h); settle(screen, w, h); }
                    assertEnabledLook(at + "Accept Delete", screen, R.id.i2p_names_confirm, zorro, zorro ? Role.DANGER : Role.DANGER_FILLED);
                    assertNull(at + "enabled Delete confirmation is text-only", ((MaterialButton) view(screen, R.id.i2p_names_confirm)).getIcon());
                    assertEquals(screen.getString(R.string.i2p_names_delete_accept), text(screen, R.id.i2p_names_confirm));
                    tap(screen, R.id.i2p_names_cancel); settle(screen, w, h);
                    assertEnabledLook(at + "Delete command after Cancel (restored)", screen, R.id.i2p_names_delete, zorro, zorro ? Role.DANGER : Role.DANGER_TEXT);
                } finally { retire(controller, owner); }
            }
            // First use: nothing is selected yet, so Copy/Replace/Delete turn on LATER (hourglass); Add is available.
            try (var owner = owner()) {
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain(); settle(screen, w, h);
                    assertEnabledLook(at + "Add (first mapping)", screen, R.id.i2p_names_add, zorro, Role.FILLED);
                    for (int id : new int[] {R.id.i2p_names_replace, R.id.i2p_names_delete, R.id.i2p_names_edit_selected}) assertDisabledLookOrAbsent(at + name(screen, id), screen, id, zorro, DisabledActionStyle.Kind.LATER);
                    if (!zorro) { assertEnabledLook(at + "Add a name", screen, R.id.i2p_names_add_entry, false, Role.TONAL); }
                    assertEnabledLook(at + "Set up", screen, R.id.i2p_names_setup_empty, zorro, zorro ? Role.OUTLINED : Role.TONAL);
                    tap(screen, R.id.i2p_names_setup_empty); owner.drain(); settle(screen, w, h);
                    assertEnabledLook(at + "Set up accept (first use has no reading gate)", screen, R.id.i2p_names_confirm, zorro, Role.FILLED);
                    assertEquals(screen.getString(R.string.i2p_names_empty_accept), text(screen, R.id.i2p_names_confirm));
                } finally { retire(controller, owner); }
            }
            // Storage trouble is a lock ("not available here"), never the hourglass; reading is the hourglass.
            try (var owner = owner()) {
                owner.corrupt("not a naming record".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); settle(screen, w, h);
                    for (int id : new int[] {R.id.i2p_names_add, R.id.i2p_names_replace, R.id.i2p_names_delete}) assertDisabledLookOrAbsent(at + "reading " + name(screen, id), screen, id, zorro, DisabledActionStyle.Kind.LATER);
                    owner.drain(); settle(screen, w, h);
                    for (int id : new int[] {R.id.i2p_names_add, R.id.i2p_names_replace, R.id.i2p_names_delete, R.id.i2p_names_edit_selected}) assertDisabledLookOrAbsent(at + "corrupt " + name(screen, id), screen, id, zorro, DisabledActionStyle.Kind.UNAVAILABLE);
                    if (!zorro) { assertDisabledLook(at + "Add a name (corrupt)", screen, R.id.i2p_names_add_entry, false, DisabledActionStyle.Kind.UNAVAILABLE); }
                } finally { retire(controller, owner); }
            }
        }
    }

    // ------------------------------------------------------------------ cycle 4: break opportunities add no character; every view holds exactly the canonical text
    private static boolean noAddedCharacter(View v, StringBuilder offenders) {
        // The synthetic data holds no U+200B, so none may appear in any text (the old mechanism inserted them as break points).
        if (v instanceof TextView t && t.getText().toString().indexOf('\u200B') >= 0) offenders.append(t.getId()).append(' ');
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) noAddedCharacter(g.getChildAt(i), offenders);
        return offenders.length() == 0;
    }
    private static String copied(I2pNamesActivity screen, int id) {
        final var t = (TextView) view(screen, id);
        assertTrue(name(screen, id) + " is selectable", t.isTextSelectable());
        android.text.Selection.selectAll((android.text.Spannable) t.getText());
        assertTrue(t.onTextContextMenuItem(android.R.id.copy));
        final var manager = (android.content.ClipboardManager) screen.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        return manager.getPrimaryClip().getItemAt(0).getText().toString();
    }

    @Test public void breakOpportunitiesAddNoCharacterAndEveryViewHoldsExactText() throws Exception {
        // In the real Activity: every name/b32 view holds exactly the canonical text (no accessibility override needed); Copy gives exact values.
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            configure(application, "en", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, populated());
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain(); final int w = 822, h = 1782; settle(screen, w, h);
                    final ListView list = (ListView) view(screen, R.id.i2p_names_entries); final var rows = populated();
                    for (int i = 0; i < 3; i++) {
                        final View row = list.getChildAt(i); final var title = (TextView) row.findViewById(R.id.i2p_names_row_name);
                        assertEquals(rows.get(i).name, title.getText().toString());
                        assertEquals(rows.get(i).name, title.createAccessibilityNodeInfo().getText().toString());
                        if (skin == Appearance.Skin.CLEAR) {
                            final var detail = (TextView) row.findViewById(R.id.i2p_names_row_detail);
                            assertEquals(rows.get(i).standardB32, detail.getText().toString()); assertEquals(rows.get(i).standardB32, detail.createAccessibilityNodeInfo().getText().toString());
                        }
                    }
                    final var offenders = new StringBuilder();
                    assertTrue("no view holds an added character (selected record): " + offenders, noAddedCharacter(content(screen), offenders));
                    final var identity = screen.getString(R.string.i2p_names_identity, "alpha.i2p", destination(1), entry("alpha.i2p", 1, "").standardB32, "Router console addressbook");
                    assertEquals("Copy of the selected record is the exact canonical record", identity, copied(screen, R.id.i2p_names_selected));
                    chooseRow(screen, 1, w, h); tap(screen, R.id.i2p_names_edit_selected);
                    type(screen, R.id.i2p_names_destination, destination(4)); tap(screen, R.id.i2p_names_replace); owner.drain(); settle(screen, w, h);
                    final var more = new StringBuilder();
                    assertTrue("no review view holds an added character: " + more, noAddedCharacter(content(screen), more));
                    final var old = (ViewGroup) view(screen, R.id.i2p_names_old_container);
                    assertEquals("bravo.i2p", copiedChild(screen, old, R.id.i2p_names_entry_name));
                    assertEquals(destination(2), copiedChild(screen, old, R.id.i2p_names_entry_dest));
                    assertEquals(entry("bravo.i2p", 2, "").standardB32, copiedChild(screen, old, R.id.i2p_names_entry_b32));
                    assertEquals("Typed from a printed note", copiedChild(screen, old, R.id.i2p_names_entry_prov));
                    assertEquals(destination(4), copiedChild(screen, (ViewGroup) view(screen, R.id.i2p_names_new_container), R.id.i2p_names_entry_dest));
                    final var titleView = (TextView) view(screen, R.id.i2p_names_review_title);
                    assertEquals(screen.getString(R.string.i2p_names_title_replace, "bravo.i2p"), titleView.createAccessibilityNodeInfo().getText().toString());
                    type(screen, R.id.i2p_names_destination, destination(9)); settle(screen, w, h);
                    final var hint = (TextView) view(screen, R.id.i2p_names_derived);
                    assertEquals(screen.getString(R.string.i2p_names_derived, entry("x.i2p", 9, "").standardB32), hint.createAccessibilityNodeInfo().getText().toString());
                    // The draft fields hold exactly what was typed or copied (never a break character); the owner receives canonical text only.
                    tap(screen, R.id.i2p_names_edit_selected);
                    assertEquals("bravo.i2p", text(screen, R.id.i2p_names_name)); assertEquals(destination(2), text(screen, R.id.i2p_names_destination));
                    assertEquals("stored bytes still decode to the canonical names", "alpha.i2p", stored(owner).entries.get(0).name);
                    for (var e : stored(owner).entries) assertFalse(e.name.indexOf('\u200B') >= 0 || e.destination.indexOf('\u200B') >= 0);
                } finally { retire(controller, owner); }
            }
        }
    }
    private static String copiedChild(I2pNamesActivity screen, ViewGroup container, int id) {
        final var t = (TextView) container.findViewById(id);
        assertTrue(screen.getResources().getResourceEntryName(id) + " is selectable", t.isTextSelectable());
        android.text.Selection.selectAll((android.text.Spannable) t.getText());
        assertTrue(t.onTextContextMenuItem(android.R.id.copy));
        return ((android.content.ClipboardManager) screen.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText().toString();
    }

    // ------------------------------------------------------------------ cycle 2: phone-height Zorro/Clear Accept after the gate opens, in both modes (+ renders)
    @Test public void acceptAfterTheGateOpensAtPhoneHeightInBothSkinsAndModes() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext(); final File dir = output("actual-i2p-names-renders");
        for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) for (boolean delete : new boolean[] {false, true}) {
            final boolean zorro = skin == Appearance.Skin.ZORRO; final String tag = (delete ? "delete" : "add") + "-" + skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-en-phone";
            configure(application, "en", PROFILES[0], 0, skin, mode);
            try (var owner = owner()) {
                owner.seed(3, populated());
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain(); final int w = 822, h = 1782; settle(screen, w, h);
                    if (delete) { chooseRow(screen, 2, w, h); tap(screen, R.id.i2p_names_delete); } else { draft(screen, "delta.i2p", destination(5), "From a synthetic note"); tap(screen, R.id.i2p_names_add); }
                    owner.drain(); final var scroll = (ScrollView) view(screen, R.id.i2p_names_scroll);
                    scroll.scrollTo(0, 0); settle(screen, w, h); scroll.scrollTo(0, 0); idle(); settle(screen, w, h);
                    if (zorro) {
                        assertTrue(tag + ": sticky dock on a phone", view(screen, R.id.i2p_names_dock).getParent() == view(screen, R.id.i2p_names_dock_slot));
                        assertFalse(tag + ": Accept waits for the full mapping", view(screen, R.id.i2p_names_confirm).isEnabled());
                        assertTrue(shown(view(screen, R.id.i2p_names_dock_hint)));
                        draw(dir, "gate-closed-" + tag, screen, w, h, false);
                        scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); idle(); settle(screen, w, h); scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); idle(); settle(screen, w, h);
                        assertTrue(tag + ": Accept offered after reading", view(screen, R.id.i2p_names_confirm).isEnabled());
                        assertFalse(shown(view(screen, R.id.i2p_names_dock_hint)));
                        assertTrue(tag + ": dock still sticky", view(screen, R.id.i2p_names_dock).getParent() == view(screen, R.id.i2p_names_dock_slot));
                    }
                    assertEnabledLook(tag + " Accept", screen, R.id.i2p_names_confirm, zorro, delete ? (zorro ? Role.DANGER : Role.DANGER_FILLED) : Role.FILLED);
                    final int target = Math.round(48 * screen.getResources().getDisplayMetrics().density) - 1;
                    assertTrue(view(screen, R.id.i2p_names_confirm).getHeight() >= target && view(screen, R.id.i2p_names_cancel).getHeight() >= target);
                    assertScreen("accept-open-" + tag, screen, w, h, screen.getResources().getDisplayMetrics().density, zorro);
                    draw(dir, "accept-open-" + tag, screen, w, h, false);
                } finally { retire(controller, owner); }
            }
        }
    }

    // ------------------------------------------------------------------ cycle 2: paste caption truth (pure / partial / later edit / other source / copy to draft) + renders
    @Test public void pasteCaptionIsTruthfulForPureAndPartialInsertions() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext(); final File dir = output("actual-i2p-names-renders");
        for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            configure(application, "en", PROFILES[0], 0, skin, mode);
            final String tag = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-en-phone";
            try (var owner = owner()) {
                owner.seed(3, populated());
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain(); final int w = 822;
                    final var field = (EditText) view(screen, R.id.i2p_names_destination); final String d = destination(9);
                    final var count = R.id.i2p_names_destination_count;
                    // Pure paste into an empty field: the whole field came from the insertion.
                    ViewCompat.performReceiveContent(field, new ContentInfoCompat.Builder(ClipData.newPlainText("t", d), ContentInfoCompat.SOURCE_CLIPBOARD).build()); idle();
                    assertEquals(screen.getString(R.string.i2p_names_count_pasted, d.length()), text(screen, count));
                    draw(dir, "paste-pure-" + tag, screen, w, 4200, true);
                    // Pure paste that replaces a selection covering all earlier text.
                    field.setText("typed"); field.setSelection(0, 5);
                    ViewCompat.performReceiveContent(field, new ContentInfoCompat.Builder(ClipData.newPlainText("t", d), ContentInfoCompat.SOURCE_CLIPBOARD).build()); idle();
                    assertEquals(d, field.getText().toString()); assertEquals(screen.getString(R.string.i2p_names_count_pasted, d.length()), text(screen, count));
                    // Paste into the middle / end of typed text: only part of the field is from the clipboard.
                    field.setText("PRE"); field.setSelection(3);
                    ViewCompat.performReceiveContent(field, new ContentInfoCompat.Builder(ClipData.newPlainText("t", d), ContentInfoCompat.SOURCE_CLIPBOARD).build()); idle();
                    assertEquals("PRE" + d, field.getText().toString());
                    assertEquals("partial paste is not reported as a whole-field paste", screen.getString(R.string.i2p_names_count_partial, d.length() + 3), text(screen, count));
                    draw(dir, "paste-partial-" + tag, screen, w, 4200, true);
                    field.setText(d); field.setSelection(2);
                    ViewCompat.performReceiveContent(field, new ContentInfoCompat.Builder(ClipData.newPlainText("t", "QQ"), ContentInfoCompat.SOURCE_CLIPBOARD).build()); idle();
                    assertEquals(screen.getString(R.string.i2p_names_count_partial, d.length() + 2), text(screen, count));
                    // A later edit, another source and Edit details are never captioned as pasted.
                    field.getText().append("x"); idle();
                    assertEquals(screen.getString(R.string.i2p_names_count, d.length() + 3), text(screen, count));
                    field.setText("");
                    ViewCompat.performReceiveContent(field, new ContentInfoCompat.Builder(ClipData.newPlainText("t", d), ContentInfoCompat.SOURCE_DRAG_AND_DROP).build()); idle();
                    assertEquals(screen.getString(R.string.i2p_names_count, d.length()), text(screen, count));
                    chooseRow(screen, 0, w, 1782); tap(screen, R.id.i2p_names_edit_selected);
                    assertEquals(screen.getString(R.string.i2p_names_count, destination(1).length()), text(screen, count));
                    // Derived b32 hint: prose in the prose font, only the b32 value monospace; the text is exact.
                    final var hint = (TextView) view(screen, R.id.i2p_names_derived); final var spans = ((android.text.Spanned) hint.getText()).getSpans(0, hint.length(), android.text.style.TypefaceSpan.class);
                    assertEquals(1, spans.length); assertEquals("monospace", spans[0].getFamily());
                    final var spanned = (android.text.Spanned) hint.getText(); final String mono = hint.getText().subSequence(spanned.getSpanStart(spans[0]), spanned.getSpanEnd(spans[0])).toString();
                    assertEquals(entry("x.i2p", 1, "").standardB32, mono); assertTrue(hint.getText().length() > mono.length());
                    draw(dir, "derived-copy-to-draft-" + tag, screen, w, 4200, true);
                } finally { retire(controller, owner); }
            }
        }
    }

    // ------------------------------------------------------------------ cycle 3: command reachability at every profile (both skins), real coordinates
    @Test public void everyClearCommandRowIsReachableAndSpacedAtEveryProfile() throws Exception { commandRowsAtEveryProfile(Appearance.Skin.CLEAR); }
    @Test public void everyZorroCommandIsTheOriginalFullWidthStackedButtonReachableAndSpacedAtEveryProfile() throws Exception { commandRowsAtEveryProfile(Appearance.Skin.ZORRO); }
    private void commandRowsAtEveryProfile(Appearance.Skin skin) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (int p = 0; p < PROFILES.length; p++) for (String state : new String[] {"populated", "delete", "add", "consent", "setup-empty"}) {
            configure(application, "en", PROFILES[p], p, skin, Appearance.Mode.LIGHT);
            final boolean zorro = skin == Appearance.Skin.ZORRO; final String tag = state + "-" + skin.name().toLowerCase() + "-" + PROFILE_NAMES[p];
            try (var owner = owner()) {
                if (!state.equals("consent") && !state.equals("setup-empty")) owner.seed(3, populated());
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain();
                    final float density = screen.getResources().getDisplayMetrics().density;
                    final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                    settle(screen, w, h);
                    switch (state) {
                        case "delete": chooseRow(screen, 2, w, h); tap(screen, R.id.i2p_names_delete); break;
                        case "add": draft(screen, "delta.i2p", destination(5), "From a synthetic note"); tap(screen, R.id.i2p_names_add); break;
                        case "consent": tap(screen, R.id.i2p_names_setup_empty); break;
                        default: break;
                    }
                    owner.drain(); settle(screen, w, h);
                    final var scroll = (ScrollView) view(screen, R.id.i2p_names_scroll);
                    scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); idle(); settle(screen, w, h); scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); idle();
                    assertCommandRows(tag, screen, density, zorro); assertListNameAndEmptyComposition(tag, screen);
                    final View root = content(screen); final int target = Math.round(48 * density) - 1;
                    for (int id : COMMANDS) {
                        final View command = view(screen, id); if (command == null || !shown(command) || command.getWidth() == 0) continue;
                        // Reachable: at the end of the page (or in the sticky dock) the whole command is inside the window, and it is a 48dp target.
                        final int top = origin(root, command)[1], bottom = top + command.getHeight();
                        if (contains(scroll, command)) { // reachable by scrolling: the whole command lies inside the scrolled content and fits the viewport
                            final int inContent = top - origin(root, scroll.getChildAt(0))[1];
                            assertTrue(tag + ": " + name(screen, id) + " lies inside the scrolled content (" + inContent + ".." + (inContent + command.getHeight()) + " of " + scroll.getChildAt(0).getHeight() + ")",
                                    inContent >= 0 && inContent + command.getHeight() <= scroll.getChildAt(0).getHeight() && command.getHeight() <= scroll.getHeight());
                        } else assertTrue(tag + ": " + name(screen, id) + " (sticky dock) is inside the window (" + top + ".." + bottom + " of " + h + ")", top >= 0 && bottom <= h + 1);
                        assertTrue(tag + ": " + name(screen, id) + " is a 48dp target", command.getHeight() >= target);
                    }
                    if (zorro && (state.equals("delete") || state.equals("add"))) {
                        final View dock = view(screen, R.id.i2p_names_dock);
                        final boolean inline = dock.getParent() == view(screen, R.id.i2p_names_dock_inline);
                        REPORT.add(tag + ": Zorro dock is " + (inline ? "inline at the end of the review (compact fallback)" : "sticky") + "; dock height " + dock.getHeight() + "px of window " + h + "px");
                        if (p == 0 || p == 3) assertFalse(tag + ": phone/wide keep the sticky dock", inline);
                        assertTrue(tag + ": Accept is offered once the end of the page was read", view(screen, R.id.i2p_names_confirm).isEnabled());
                        assertTrue(tag + ": Cancel is reachable and enabled", view(screen, R.id.i2p_names_cancel).isEnabled());
                    }
                } finally { retire(controller, owner); }
            }
        }
    }

    // ------------------------------------------------------------------ cycle 4: selectable values wrap at real break points and every framework path reads the exact canonical text
    private static String reflectedSelectedText(TextView text) throws Exception { return (String) TextView.class.getMethod("getSelectedText").invoke(text); }
    private static String reflectedTransformed(TextView text, int start, int end) throws Exception {
        final var method = TextView.class.getDeclaredMethod("getTransformedText", int.class, int.class); method.setAccessible(true);
        return String.valueOf(method.invoke(text, start, end));
    }
    /** Selection offsets worth testing: both ends, the middle, every '-'/'.' with two characters either side, and both halves of each surrogate pair. */
    private static int[] boundaryOffsets(String text, int cap) {
        final var set = new java.util.TreeSet<Integer>(); set.add(0); set.add(text.length()); set.add(text.length() / 2);
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            if (c == '-' || c == '.' || c == '\u200B' || Character.isSurrogate(c)) for (int d = -2; d <= 2; d++) if (i + d >= 0 && i + d <= text.length()) set.add(i + d);
        }
        final var all = set.stream().mapToInt(Integer::intValue).toArray();
        if (all.length <= cap) return all;
        final var picked = new int[cap]; for (int i = 0; i < cap; i++) picked[i] = all[(int) ((long) i * (all.length - 1) / (cap - 1))];
        return picked;
    }
    /** Each framework path is checked independently; the first failure per view and path is kept so one run names every path that reads wrong text. */
    private static final java.util.Map<String, String> PATH_PROBLEMS = new java.util.LinkedHashMap<>();
    private interface Check { void run() throws Exception; }
    private static void path(String what, String path, Check check) {
        final String key = (what.indexOf(' ') < 0 ? what : what.substring(what.indexOf(' ') + 1)) + " | " + path;
        try { check.run(); } catch (AssertionError e) { PATH_PROBLEMS.putIfAbsent(key, String.valueOf(e.getMessage()).replace('\n', ' ')); } catch (Exception e) { PATH_PROBLEMS.putIfAbsent(key, e.toString()); }
    }
    private static void assertNoPathProblems() {
        final var all = new StringBuilder(); for (var e : PATH_PROBLEMS.entrySet()) all.append("\n  ").append(e.getKey()).append(": ").append(e.getValue(), 0, Math.min(260, e.getValue().length()));
        final int count = PATH_PROBLEMS.size(); PATH_PROBLEMS.clear();
        assertEquals("framework paths that do not read the exact canonical text (" + count + ")" + all, 0, count);
    }
    /** A CharSequence must agree with itself everywhere: length, charAt, toString, subSequence and getChars (the contract the old custom text broke on purpose). */
    private static void assertSelfConsistent(String what, CharSequence cs, String expected) {
        path(what, "CharSequence length/toString/charAt", () -> {
            assertEquals(what + ": length", expected.length(), cs.length());
            assertEquals(what + ": toString", expected, cs.toString());
            for (int i = 0; i < expected.length(); i++) assertEquals(what + ": charAt(" + i + ")", expected.charAt(i), cs.charAt(i));
        });
        final int[] offsets = boundaryOffsets(expected, 40);
        path(what, "CharSequence subSequence", () -> { for (int a : offsets) for (int b : offsets) {
            if (a > b) continue;
            final CharSequence slice = cs.subSequence(a, b);
            assertEquals(what + ": subSequence(" + a + "," + b + ") has end-start characters", b - a, slice.length());
            assertEquals(what + ": subSequence(" + a + "," + b + ")", expected.substring(a, b), slice.toString());
        } });
        path(what, "CharSequence getChars", () -> { for (int a : offsets) for (int b : offsets) {
            if (a > b) continue;
            final char[] dest = new char[b - a]; android.text.TextUtils.getChars(cs, a, b, dest, 0);
            assertEquals(what + ": getChars(" + a + "," + b + ")", expected.substring(a, b), new String(dest));
        } });
    }
    private static AccessibilityNodeInfo roundTripped(AccessibilityNodeInfo node) {
        final var parcel = android.os.Parcel.obtain();
        try { node.writeToParcel(parcel, 0); parcel.setDataPosition(0); return AccessibilityNodeInfo.CREATOR.createFromParcel(parcel); } finally { parcel.recycle(); }
    }
    /** Offsets/strings recorded by the framework's own Assist, ContentCapture and Autofill callers for the current selection. */
    private static void assertStructureCoherent(String what, TextView view, String expectedWhole, int a, int b) {
        for (int kind = 0; kind < 3; kind++) {
            final var structure = new RecordingViewStructure();
            if (kind == 0) view.onProvideStructure(structure);
            else if (kind == 1) view.onProvideContentCaptureStructure(structure, 0);
            else view.onProvideAutofillStructure(structure, 0);
            final String via = what + " [" + a + "," + b + ") structure kind " + kind;
            path(what, "structure kind " + kind + " (" + (kind == 0 ? "Assist" : kind == 1 ? "ContentCapture" : "Autofill") + ")", () -> checkStructure(via, view, expectedWhole, a, b, structure));
        }
    }
    private static void checkStructure(String via, TextView view, String expectedWhole, int a, int b, RecordingViewStructure structure) {
        {
            if (structure.text == null) return; // a view may report nothing; it must never report different text
            final String reported = structure.text.toString();
            // The reported text must be a slice of the canonical value at an offset that makes the reported selection true; line starts are offsets in the whole text.
            boolean coherent = false;
            for (int at = expectedWhole.indexOf(reported); at >= 0 && !coherent; at = expectedWhole.indexOf(reported, at + 1)) {
                final boolean selectionOk = structure.selStart < 0 || a < at || b > at + reported.length() ? true : structure.selStart == a - at && structure.selEnd == b - at;
                boolean linesOk = true;
                if (structure.lineOffsets != null) {
                    final var layout = view.getLayout(); final var starts = new java.util.HashSet<Integer>();
                    for (int i = 0; i < layout.getLineCount(); i++) starts.add(layout.getLineStart(i));
                    for (int off : structure.lineOffsets) linesOk &= starts.contains(off) && off <= expectedWhole.length(); // the framework reports line starts as offsets in the whole text
                }
                coherent = selectionOk && linesOk;
            }
            assertTrue(via + ": reported text/selection/line offsets are one true slice of the canonical value; reported=" + reported
                    + " sel=" + structure.selStart + ".." + structure.selEnd + " lines=" + java.util.Arrays.toString(structure.lineOffsets), coherent);
        }
    }
    /** The Accessibility service view of the node, its parcel (what actually crosses to a service), its events and its SET_SELECTION action. */
    private static void assertAccessibilityExact(String what, TextView view, String expectedWhole, int a, int b) throws Exception {
        android.text.Selection.setSelection((android.text.Spannable) view.getText(), a, b);
        final var node = view.createAccessibilityNodeInfo();
        path(what, "accessibility node text and selection", () -> {
            assertEquals(what + " [" + a + "," + b + "): node text is the exact canonical value", expectedWhole, String.valueOf(node.getText()));
            assertEquals(what + ": node selection start", a, node.getTextSelectionStart()); assertEquals(what + ": node selection end", b, node.getTextSelectionEnd());
        });
        path(what, "accessibility node parcel (what a service receives)", () -> {
            final var seen = roundTripped(node);
            assertEquals(what + " [" + a + "," + b + "): parceled node text", expectedWhole, String.valueOf(seen.getText()));
            assertEquals(what + ": parceled selection", a + ".." + b, seen.getTextSelectionStart() + ".." + seen.getTextSelectionEnd());
        });
        path(what, "accessibility event text and indexes", () -> {
            final var event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED);
            try {
                view.onInitializeAccessibilityEvent(event); view.dispatchPopulateAccessibilityEvent(event);
                assertEquals(what + ": event text", expectedWhole, event.getText().isEmpty() ? "" : event.getText().get(0).toString());
                assertEquals(what + ": event from", a, event.getFromIndex()); assertEquals(what + ": event to", b, event.getToIndex()); assertEquals(what + ": event item count", expectedWhole.length(), event.getItemCount());
            } finally { event.recycle(); }
        });
        // A service selecting through the node uses the node's own offsets; they must select the same characters.
        path(what, "accessibility ACTION_SET_SELECTION", () -> {
            android.text.Selection.setSelection((android.text.Spannable) view.getText(), 0, 0);
            final var args = new android.os.Bundle();
            args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, a); args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, b);
            assertTrue(what + ": ACTION_SET_SELECTION is accepted", view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args));
            assertEquals(what + ": ACTION_SET_SELECTION selects", a + ".." + b, view.getSelectionStart() + ".." + view.getSelectionEnd());
            assertEquals(what + ": the selected characters", expectedWhole.substring(a, b), reflectedSelectedText(view) == null ? "" : reflectedSelectedText(view));
        });
    }
    /** Every outgoing path of a selectable view for every partial selection. */
    private static void assertOutgoingIsCanonical(String what, I2pNamesActivity screen, TextView view, String expectedWhole) throws Exception {
        path(what, "text of the view", () -> assertEquals(what + ": the view holds exactly the canonical value", expectedWhole, view.getText().toString()));
        assertSelfConsistent(what + " text", view.getText(), expectedWhole);
        final var clipboard = (android.content.ClipboardManager) screen.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        final var spannable = (android.text.Spannable) view.getText(); final int[] offsets = boundaryOffsets(expectedWhole, 24); int pairs = 0, shares = 0, deep = 0;
        for (int a : offsets) for (int b : offsets) {
            if (a >= b) continue; pairs++;
            final String expected = expectedWhole.substring(a, b);
            final int pa = a, pb = b;
            android.text.Selection.setSelection(spannable, a, b);
            path(what, "Process-text and Share source (getSelectedText)", () -> assertEquals(what + " [" + pa + "," + pb + "): selected text", expected, reflectedSelectedText(view)));
            path(what, "drag source (getTransformedText)", () -> assertEquals(what + " [" + pa + "," + pb + "): drag source text", expected, reflectedTransformed(view, pa, pb)));
            path(what, "Copy", () -> {
                clipboard.clearPrimaryClip();
                assertTrue(view.onTextContextMenuItem(android.R.id.copy));
                final var clip = clipboard.getPrimaryClip();
                assertNotNull(what + " [" + pa + "," + pb + "): Copy wrote the clipboard", clip);
                assertEquals(what + " [" + pa + "," + pb + "): Copy writes exactly the slice", expected, clip.getItemAt(0).getText().toString());
                final var parceled = android.os.Parcel.obtain();
                try { clip.writeToParcel(parceled, 0); parceled.setDataPosition(0); assertEquals(what + ": the clip another app receives", expected, ClipData.CREATOR.createFromParcel(parceled).getItemAt(0).getText().toString()); } finally { parceled.recycle(); }
            });
            if (pairs % 9 == 0 && shares < 6 || a == 0 && b == expectedWhole.length()) {
                shares++; android.text.Selection.setSelection(spannable, a, b);
                path(what, "Share intent", () -> {
                    assertTrue(view.onTextContextMenuItem(android.R.id.shareText));
                    final Intent chooser = Shadows.shadowOf(screen).getNextStartedActivity();
                    assertNotNull(what + ": Share started a chooser", chooser);
                    assertEquals(what + " [" + pa + "," + pb + "): Share sends exactly the slice", expected, chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class).getStringExtra(Intent.EXTRA_TEXT));
                });
            }
            if (pairs % 7 == 0 && deep < 10 || a == 0 && b == expectedWhole.length()) {
                deep++;
                assertAccessibilityExact(what, view, expectedWhole, a, b);
                android.text.Selection.setSelection(spannable, a, b);
                assertStructureCoherent(what, view, expectedWhole, a, b);
            }
        }
        assertTrue(what + ": partial selections were exercised", pairs >= 6 && deep >= 2);
        android.text.Selection.removeSelection(spannable);
    }
    /** The break glyphs are one-character spans over a hyphen or dot that already exists: the only thing added to the text is an opportunity. */
    private static void assertBreakOpportunitiesOnly(String what, TextView view, String expectedWhole, boolean expectOffered) {
        final var spanned = (android.text.Spanned) view.getText(); int offered = 0;
        for (var span : spanned.getSpans(0, spanned.length(), android.text.style.ReplacementSpan.class)) {
            final int start = spanned.getSpanStart(span), end = spanned.getSpanEnd(span);
            assertEquals(what + ": a break glyph covers one character", start + 1, end);
            assertTrue(what + ": it covers an existing hyphen, dot or the last hash character", "-.".indexOf(expectedWhole.charAt(start)) >= 0 || Character.isLetterOrDigit(expectedWhole.charAt(start)));
            offered++;
        }
        if (expectOffered) assertTrue(what + ": the layout is offered real break points", offered > 0);
    }
    @Test public void selectableIdentitiesWrapAtBreakPointsAndEveryFrameworkPathReadsExactTextForPartialSelections() throws Exception {
        final String longName = "charlie-synthetic-example-with-a-long-name.i2p";
        // Real data: a U+200B and a surrogate pair inside the provenance must survive every path unchanged.
        final String provenance = "ab\u200Bcd \uD83D\uDE00 x\u200By - " + LONG_PROVENANCE;
        final var charlie = entry(longName, 3, provenance);
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (int p : new int[] {0, 2}) {
            configure(application, "en", PROFILES[p], p, skin, Appearance.Mode.LIGHT);
            final String tag = skin.name().toLowerCase() + "-" + PROFILE_NAMES[p];
            try (var owner = owner()) {
                owner.seed(3, List.of(entry("alpha.i2p", 1, "Router console addressbook"), entry("bravo.i2p", 2, "Typed from a printed note"), charlie));
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain();
                    final float density = screen.getResources().getDisplayMetrics().density;
                    final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                    chooseRow(screen, 2, w, h); settle(screen, w, h);
                    final TextView record = (TextView) view(screen, R.id.i2p_names_selected);
                    final String identity = screen.getString(R.string.i2p_names_identity, longName, charlie.destination, charlie.standardB32, provenance);
                    assertNull(tag + ": the selected record does not split a word or the suffix: " + record.getText(), avoidableSplit(record));
                    assertNull(tag + ": the selected-name label does not split a word", avoidableSplit((TextView) view(screen, R.id.i2p_names_selected_name)));
                    assertOutgoingIsCanonical(tag + " selected record", screen, record, identity);
                    // Edit details fills the editable draft with canonical bytes, and writes nothing.
                    tap(screen, R.id.i2p_names_edit_selected);
                    assertEquals(longName, text(screen, R.id.i2p_names_name)); assertEquals(charlie.destination, text(screen, R.id.i2p_names_destination));
                    assertEquals(provenance, text(screen, R.id.i2p_names_provenance)); assertEquals(3, stored(owner).generation);
                    tap(screen, R.id.i2p_names_delete); owner.drain(); settle(screen, w, h);
                    final var old = (ViewGroup) view(screen, R.id.i2p_names_old_container);
                    final TextView nameView = old.findViewById(R.id.i2p_names_entry_name), b32View = old.findViewById(R.id.i2p_names_entry_b32);
                    assertNull(tag + ": the review name does not split a word: " + lineDump(nameView.getLayout(), nameView.getText()), avoidableSplit(nameView));
                    assertNull(tag + ": the review b32 does not split its suffix", avoidableSplit(b32View));
                    assertOutgoingIsCanonical(tag + " review name", screen, nameView, longName);
                    assertOutgoingIsCanonical(tag + " review b32", screen, b32View, charlie.standardB32);
                    // Destination and provenance are plain selectable text; the provenance really holds U+200B and a surrogate pair.
                    final TextView dest = old.findViewById(R.id.i2p_names_entry_dest), prov = old.findViewById(R.id.i2p_names_entry_prov);
                    assertTrue(tag + ": selectable", dest.isTextSelectable() && prov.isTextSelectable());
                    assertOutgoingIsCanonical(tag + " review provenance", screen, prov, provenance);
                    assertOutgoingIsCanonical(tag + " review destination", screen, dest, charlie.destination);
                    path(tag + " review name", "break opportunities are spans over existing characters", () -> assertBreakOpportunitiesOnly(tag + " review name", nameView, longName, true));
                    tap(screen, R.id.i2p_names_cancel); settle(screen, w, h);
                    path(tag + " selected record", "break opportunities are spans over existing characters", () -> assertBreakOpportunitiesOnly(tag + " selected record", (TextView) view(screen, R.id.i2p_names_selected), identity, true));
                    assertNoPathProblems();
                } finally { retire(controller, owner); }
            }
        }
    }

    /** Smart-selection / classification input: the text and offsets the framework's own caller gives a TextClassifier for a canonical selectable value. */
    @Test public void textClassifierReceivesTheExactTextAndOffsets() throws Exception {
        final String longName = "charlie-synthetic-example-with-a-long-name.i2p"; final var charlie = entry(longName, 3, "ab\u200Bcd");
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            configure(application, "en", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, List.of(charlie));
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain(); final int w = 822, h = 1782; settle(screen, w, h);
                    chooseRow(screen, 0, w, h); settle(screen, w, h);
                    final TextView record = (TextView) view(screen, R.id.i2p_names_selected);
                    final String identity = screen.getString(R.string.i2p_names_identity, longName, charlie.destination, charlie.standardB32, "ab\u200Bcd");
                    final var seen = new java.util.concurrent.CopyOnWriteArrayList<String>();
                    record.setTextClassifier(new android.view.textclassifier.TextClassifier() {
                        @Override public android.view.textclassifier.TextSelection suggestSelection(android.view.textclassifier.TextSelection.Request request) {
                            seen.add("select|" + request.getStartIndex() + "|" + request.getEndIndex() + "|" + request.getText());
                            return new android.view.textclassifier.TextSelection.Builder(request.getStartIndex(), request.getEndIndex()).build();
                        }
                        @Override public android.view.textclassifier.TextClassification classifyText(android.view.textclassifier.TextClassification.Request request) {
                            seen.add("classify|" + request.getStartIndex() + "|" + request.getEndIndex() + "|" + request.getText());
                            return new android.view.textclassifier.TextClassification.Builder().setText(request.getText().subSequence(request.getStartIndex(), request.getEndIndex()).toString()).build();
                        }
                    });
                    // The framework's own path: a service (or a long press) selects through the node, which starts the smart-selection helper.
                    final var args = new android.os.Bundle();
                    final int at = identity.indexOf("synthetic");
                    args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, at); args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, at + "synthetic".length());
                    assertTrue(record.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args));
                    for (int i = 0; i < 200 && seen.isEmpty(); i++) { idle(); Thread.sleep(10); }
                    REPORT.add(skin + ": TextClassifier requests reached by the framework in the host: " + seen.size());
                    assertFalse("the framework asked the classifier about the selection (otherwise this host does not exercise that path)", seen.isEmpty());
                    boolean classified = false;
                    for (String request : seen) {
                        // The framework trims a long text to a window around the selection; the window must be a true slice of the canonical record, and the offsets must index it.
                        final String[] part = request.split("\\|", 4);
                        final int start = Integer.parseInt(part[1]), end = Integer.parseInt(part[2]);
                        assertTrue("classifier offsets index the text it was given", 0 <= start && start <= end && end <= part[3].length());
                        final int slice = identity.indexOf(part[3]);
                        assertTrue("classifier input is a slice of the exact canonical record (no added or changed character): " + part[3], slice >= 0);
                        if (part[0].equals("classify") && identity.substring(0, slice).length() + end <= identity.length()
                                && (slice + start) == at && part[3].substring(start, end).equals("synthetic") && identity.substring(slice + start, slice + end).equals("synthetic")) classified = true;
                    }
                    assertTrue("the classifier was asked about exactly the characters that are selected", classified);
                } finally { retire(controller, owner); }
            }
        }
    }

    // ------------------------------------------------------------------ cycle 3: an empty provenance is an empty value with a separate, non-selectable marker
    @Test public void emptyProvenanceIsNotACopyableNoneAndALiteralNoneStaysData() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (String locale : ALL) {
            configure(application, locale, PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(3, List.of(entry("empty.i2p", 7, ""), entry("literal.i2p", 8, "None")));
                final var controller = launch(application);
                try {
                    final I2pNamesActivity screen = controller.get(); owner.drain(); final int w = 822, h = 1782; settle(screen, w, h);
                    final String tag = skin.name().toLowerCase() + "-" + locale;
                    for (int row = 0; row < 2; row++) {
                        chooseRow(screen, row, w, h); tap(screen, R.id.i2p_names_delete); owner.drain(); settle(screen, w, h);
                        final var old = (ViewGroup) view(screen, R.id.i2p_names_old_container);
                        final TextView value = old.findViewById(R.id.i2p_names_entry_prov); final View marker = old.findViewById(R.id.i2p_names_entry_prov_none);
                        assertNotNull(tag + ": marker exists", marker);
                        if (row == 0) {
                            assertEquals(tag + ": empty data is an empty selectable value (nothing to copy)", "", value.getText().toString());
                            assertFalse(tag + ": the empty value is not shown as text", shown(value));
                            assertTrue(tag + ": a marker says so", shown(marker)); assertFalse(tag + ": the marker is not selectable", ((TextView) marker).isTextSelectable());
                            assertEquals(tag + ": marker text", screen.getString(R.string.i2p_names_prov_empty), ((TextView) marker).getText().toString());
                            assertNotEquals(tag + ": the marker is not the word None", screen.getString(R.string.i2p_names_none), ((TextView) marker).getText().toString());
                        } else {
                            assertEquals(tag + ": a literal None provenance is data", "None", value.getText().toString());
                            assertTrue(tag + ": literal value shown and selectable", shown(value) && value.isTextSelectable()); assertFalse(tag + ": no marker for real data", shown(marker));
                        }
                        tap(screen, R.id.i2p_names_cancel); settle(screen, w, h);
                    }
                } finally { retire(controller, owner); }
            }
        }
    }

    /** Non-asserting probe: which break strategy / hyphenation settings keep a canonical hyphenated name from splitting inside its words. */
    @Test public void hostLineBreakerProbeComparesStrategiesForCanonicalNames() {
        final Application application = ApplicationProvider.getApplicationContext();
        final String name = "charlie-synthetic-example-with-a-long-name.i2p";
        final int[] strategies = {android.text.Layout.BREAK_STRATEGY_SIMPLE, android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY, android.text.Layout.BREAK_STRATEGY_BALANCED};
        final String[] strategyNames = {"simple", "high_quality", "balanced"};
        final int[] hyphens = {android.text.Layout.HYPHENATION_FREQUENCY_NONE, android.text.Layout.HYPHENATION_FREQUENCY_NORMAL, android.text.Layout.HYPHENATION_FREQUENCY_FULL};
        final String[] hyphenNames = {"none", "normal", "full"};
        for (int si = 0; si < strategies.length; si++) for (int hi = 0; hi < hyphens.length; hi++) {
            int midWord = 0, frames = 0; final var where = new StringBuilder();
            for (int chars = 9; chars <= 44; chars++) {
                final var text = new TextView(application); text.setTextSize(16); text.setTypeface(android.graphics.Typeface.MONOSPACE); text.setText(name);
                text.setBreakStrategy(strategies[si]); text.setHyphenationFrequency(hyphens[hi]);
                text.measure(View.MeasureSpec.makeMeasureSpec(Math.round(text.getPaint().measureText("m") * chars + 1), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                text.layout(0, 0, text.getMeasuredWidth(), text.getMeasuredHeight());
                final var layout = text.getLayout(); frames++; boolean bad = false;
                for (int i = 0; i < layout.getLineCount() - 1; i++) {
                    final int end = layout.getLineEnd(i);
                    if (Character.isLetterOrDigit(name.charAt(end - 1)) && Character.isLetterOrDigit(name.charAt(end))) {
                        int a = end, b = end; while (a > 0 && Character.isLetterOrDigit(name.charAt(a - 1))) a--; while (b < name.length() && Character.isLetterOrDigit(name.charAt(b))) b++;
                        if (b - a <= chars) bad = true;
                    }
                }
                if (bad) { midWord++; where.append(chars).append(' '); }
            }
            REPORT.add("host break probe strategy=" + strategyNames[si] + " hyphenation=" + hyphenNames[hi] + ": avoidable mid-word splits at " + midWord + " of " + frames + " widths (chars/line: " + where + ")");
        }
    }

    /** Focused audit gap; real owners and decisions, intermediate and short windows. */
    @Test public void intermediateAndShortWindowsPreserveCompleteReviewsAndCommands() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        final int[][] profiles={{600,800,1},{600,800,2},{900,600,2},{800,360,2}};
        final File dir=output("actual-i2p-names-gap-renders");
        final List<String> failures=new ArrayList<>();
        for(String locale:ALL) for(int[] profile:profiles) for(Appearance.Skin skin:Appearance.Skin.values()) {
            configure(app,locale,profile,0,skin,Appearance.Mode.LIGHT);
            final String tag=skin.name().toLowerCase()+"-"+locale+"-"+profile[0]+"x"+profile[1]+"-font"+profile[2]*100;
            try(var owner=owner()) {
                owner.seed(3,populated()); final var controller=launch(app);
                try {
                    final I2pNamesActivity screen=controller.get(); owner.drain();
                    final float density=screen.getResources().getDisplayMetrics().density;
                    final int w=Math.round(profile[0]*density),h=Math.round(profile[1]*density);
                    for(String state:new String[]{"populated","replace","delete"}) {
                        settle(screen,w,h);
                        if(state.equals("replace")) {
                            chooseRow(screen,1,w,h); tap(screen,R.id.i2p_names_edit_selected);
                            type(screen,R.id.i2p_names_destination,destination(4));
                            type(screen,R.id.i2p_names_provenance,"Verified printed note");
                            tap(screen,R.id.i2p_names_replace); owner.drain();
                        } else if(state.equals("delete")) {
                            chooseRow(screen,2,w,h); tap(screen,R.id.i2p_names_delete); owner.drain();
                        }
                        settle(screen,w,h); final String label=tag+"-"+state;
                        try {
                            assertScreen(label,screen,w,h,density,skin==Appearance.Skin.ZORRO);
                            assertReview(label,screen,!state.equals("populated"));
                            if(state.equals("populated")&&skin==Appearance.Skin.CLEAR) {
                                final ListView list=screen.findViewById(R.id.i2p_names_entries);
                                for(int i=0;i<list.getChildCount();i++) {
                                    final View row=list.getChildAt(i), check=row.findViewById(R.id.i2p_names_row_pill);
                                    assertTrue(label+": selection indicator is an icon",check instanceof android.widget.ImageView);
                                    assertEquals(label+": check follows selection",row.isActivated()?View.VISIBLE:View.GONE,check.getVisibility());
                                    assertFalse(label+": check is not an extra action",check.isClickable()||check.isFocusable());
                                    assertEquals(label+": selection announced on row",View.IMPORTANT_FOR_ACCESSIBILITY_NO,check.getImportantForAccessibility());
                                }
                            }
                            for(int id:WORD_WRAPPED) {
                                final TextView prose=(TextView)view(screen,id);
                                if(shown(prose)&&prose.getLayout()!=null) assertNull(label+": avoidable prose break "+name(screen,id),avoidableSplit(prose));
                            }
                            for(int id:COMMANDS) {
                                final View command=view(screen,id);
                                if(!shown(command)||command.getWidth()==0) continue;
                                assertNull(label+": whole-word command "+name(screen,id),midWordBreak((TextView)command));
                                command.requestRectangleOnScreen(new android.graphics.Rect(0,0,command.getWidth(),command.getHeight()),true); idle();
                                final android.graphics.Rect visible=new android.graphics.Rect();
                                assertTrue(label+": command reachable "+name(screen,id),command.getGlobalVisibleRect(visible));
                                assertTrue(label+": full target reachable "+name(screen,id)+" "+visible+" / "+command.getHeight(),visible.height()>=command.getHeight()-1);
                            }
                            if(state.equals("replace")) {
                                assertTrue(label+": exact old mapping",wellText(screen,R.id.i2p_names_old_container).contains(destination(2)));
                                assertTrue(label+": exact new mapping",wellText(screen,R.id.i2p_names_new_container).contains(destination(4)));
                            } else if(state.equals("delete")) assertTrue(label+": exact deletion",wellText(screen,R.id.i2p_names_old_container).contains(destination(3)));
                        } catch(AssertionError failure) { failures.add(label+": "+failure.getMessage()); }
                        ((ScrollView)view(screen,R.id.i2p_names_scroll)).scrollTo(0,0);idle();
                        draw(dir,label,screen,w,h,false);
                        if(!state.equals("populated")) {
                            tap(screen,R.id.i2p_names_cancel); owner.drain(); settle(screen,w,h);
                            assertReview(label+" cancelled",screen,false);
                            assertEquals(label+": cancel keeps generation",3,stored(owner).generation);
                        }
                    }
                } finally { retire(controller,owner); }
            }
        }
        assertTrue(String.join("\n",failures),failures.isEmpty());
    }

    @Test public void clearReadingColumnsSwitchReversiblyWithoutLosingDraft() throws Exception {
        final Application app=ApplicationProvider.getApplicationContext();
        configure(app,"en",new int[]{900,800,1},0,Appearance.Skin.CLEAR,Appearance.Mode.LIGHT);
        try(var owner=owner()) {
            owner.seed(3,populated()); final var controller=launch(app);
            try {
                final I2pNamesActivity screen=controller.get(); owner.drain();settle(screen,1800,1600);
                chooseRow(screen,1,1800,1600);tap(screen,R.id.i2p_names_edit_selected);
                type(screen,R.id.i2p_names_provenance,"Unsaved draft");
                final android.widget.LinearLayout columns=screen.findViewById(R.id.i2p_names_column);
                final View field=view(screen,R.id.i2p_names_provenance);
                for(int width:new int[]{1800,1200,1800}) {
                    settle(screen,width,1600);
                    assertEquals("real pane width chooses arrangement",width==1200?android.widget.LinearLayout.VERTICAL:android.widget.LinearLayout.HORIZONTAL,columns.getOrientation());
                    assertSame("same editor View",field,view(screen,R.id.i2p_names_provenance));
                    assertEquals("draft survives reflow","Unsaved draft",text(screen,R.id.i2p_names_provenance));
                    assertEquals("selected mapping survives",destination(2),text(screen,R.id.i2p_names_destination));
                    assertEquals("reflow writes nothing",3,stored(owner).generation);
                }
            } finally {retire(controller,owner);}
        }
    }
}
