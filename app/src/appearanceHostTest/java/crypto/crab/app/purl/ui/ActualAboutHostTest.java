package crypto.crab.app.purl.ui;

import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Checkable;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/**
 * The About screen through the REAL {@link AboutActivity}: production onCreate, both layouts, the rail, the developer's-apps and
 * credits dialogs, and every command observed as the Intent the production owners start. Nothing is faked: the version is read
 * from the host's real package record, links go through the production route owner and the dialogs are the production builders.
 * Host pixels do not prove device behaviour, system insets, TalkBack or real process recreation. Tor routing is exercised only
 * by selecting the Activity's own fixed route; no native Tor is started on the host.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualAboutHostTest {
    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide", "wide-font200"};
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final Appearance.Mode[] MODES = {Appearance.Mode.LIGHT, Appearance.Mode.DARK};
    private static final int[] APP_ROWS = {R.id.about_zcat_ad, R.id.about_defi_ad, R.id.about_btc_maxi_ad, R.id.about_taprot_ad, R.id.about_witcher_ad, R.id.about_symbol_ad};
    private static final String[] APP_URLS = {RequestUtils.ZCAT_URL, RequestUtils.DEFI_URL, RequestUtils.BTC_MAXI_URL, RequestUtils.TAPROT_URL, RequestUtils.WITCHER_URL, RequestUtils.SYMBOL_SWAP_URL};

    private Application application;

    /**
     * Defect categories found across the whole matrix: each category keeps its first example and a count, the run goes on, and the
     * test fails afterwards listing every category. One bad cell therefore cannot hide the others.
     */
    private final java.util.Map<String, String> problems = new LinkedHashMap<>();
    private final java.util.Map<String, Integer> problemCounts = new java.util.HashMap<>();
    private interface Check { void run() throws Exception; }
    private void soft(String category, Check check) {
        try { check.run(); }
        catch (AssertionError | Exception failure) {
            problems.putIfAbsent(category, String.valueOf(failure.getMessage() == null ? failure : failure.getMessage()));
            problemCounts.merge(category, 1, Integer::sum);
        }
    }
    @After public void reportEveryProblem() {
        if (problems.isEmpty()) return;
        final StringBuilder all = new StringBuilder("\n" + problems.size() + " defect categories:\n");
        problems.forEach((category, example) -> all.append("  [").append(category).append(" x").append(problemCounts.get(category)).append("] ").append(example).append('\n'));
        fail(all.toString());
    }
    private String str(Context context, String name) {
        final int id = named(context, "string", name);
        if (id == 0) throw new AssertionError("missing About-owned string resource " + name);
        return context.getString(id);
    }

    /** Read-only seam: the installed-version source reports "not installed" (a PackageManager failure on a real device). */
    public static final class VersionlessAbout extends AboutActivity {
        @Override String installedVersionName() { return null; }
    }

    @Before public void setup() throws Exception {
        application = ApplicationProvider.getApplicationContext();
        // Host provider fixture: no Custom Tabs service exists, so binding must report "unavailable" as on a device without one.
        Shadows.shadowOf(application).declareActionUnbindable("android.support.customtabs.action.CustomTabsService");
        resetScreenCaptureStatics();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults()));
    }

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

    /** Resources introduced by this unit are looked up by name so the same checks can be run against an older source and fail on it. */
    private static int named(Context context, String type, String name) { return context.getResources().getIdentifier(name, type, context.getPackageName()); }
    private static View byName(View root, String name) { final int id = named(root.getContext(), "id", name); return id == 0 ? null : root.findViewById(id); }
    private static View byName(android.app.Activity screen, String name) { final int id = named(screen, "id", name); return id == 0 ? null : screen.findViewById(id); }
    private static View byName(Dialog dialog, String name) { final int id = named(dialog.getContext(), "id", name); return id == 0 ? null : dialog.findViewById(id); }

    private static Bitmap rendered(android.graphics.drawable.Drawable drawable, int size) {
        final var copy = drawable.getConstantState() != null ? drawable.getConstantState().newDrawable().mutate() : drawable.mutate();
        final var bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        copy.setBounds(0, 0, size, size);
        copy.draw(new Canvas(bitmap));
        return bitmap;
    }
    private static boolean sameImage(android.graphics.drawable.Drawable a, android.graphics.drawable.Drawable b) {
        if (a == null || b == null) return false;
        final Bitmap left = rendered(a, 96), right = rendered(b, 96);
        int ink = 0;
        for (int x = 0; x < 96; x++) for (int y = 0; y < 96; y++) if (android.graphics.Color.alpha(left.getPixel(x, y)) > 0) ink++;
        assertTrue("the compared drawable draws something (" + ink + " visible pixels), so equality is meaningful", ink > 96 * 96 / 50);
        return left.sameAs(right);
    }
    /** The very resource: both drawables come from one cached constant state, not merely look alike. */
    private static boolean sameResource(android.graphics.drawable.Drawable a, android.graphics.drawable.Drawable b) {
        return a != null && b != null && a.getConstantState() != null && a.getConstantState() == b.getConstantState();
    }

    private interface Scene { void check(String name, AboutActivity screen, int profile, int w, int h) throws Exception; }

    private void matrix(String leaf, String[] locales, int[] profiles, Scene scene) throws Exception {
        final File dir = new File("build/" + leaf);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        for (String locale : locales) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (int p : profiles) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (p >= 3 ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : MODES) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    resetScreenCaptureStatics();
                    final var controller = Robolectric.buildActivity(AboutActivity.class, new Intent(application, AboutActivity.class));
                    controller.setup();
                    try {
                        final AboutActivity screen = controller.get();
                        final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + PROFILE_NAMES[p];
                        final float density = screen.getResources().getDisplayMetrics().density;
                        final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                        layOut(content(screen), w, h);
                        scene.check(name, screen, p, w, h);
                        layOut(content(screen), w, h);
                        draw(new File(dir, name + ".png"), content(screen), w, h, screen);
                        final int full = fullHeight(screen, w);
                        layOut(content(screen), w, full);
                        assertWindow(name + " (full content)", content(screen), w, full);
                        draw(new File(dir, name + "-full.png"), content(screen), w, full, screen);
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
    }

    private static View content(AppearanceActivity screen) { return ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0); }
    /**
     * Measure and lay out as the view root does. A request made by a view's own layout listener is repeated on a device (the view
     * root re-lays-out after a layout that asked for another); an unattached host tree would drop it, so passes are repeated here
     * until every view keeps its size.
     */
    private static void layOut(View root, int w, int h) {
        long previous = Long.MIN_VALUE;
        for (int pass = 0; pass < 8; pass++) {
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
            final List<View> all = new ArrayList<>(); collect(root, all);
            long signature = 17;
            for (View view : all) signature = signature * 31 + view.getWidth() * 100003L + view.getHeight();
            if (signature == previous) return;
            previous = signature;
        }
        throw new AssertionError("layout did not settle in eight passes: a layout listener keeps changing the view");
    }
    private static void draw(File file, View root, int w, int h, AppearanceActivity screen) throws Exception {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
        root.draw(canvas);
        try (var stream = new FileOutputStream(file)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }
    private static int fullHeight(AboutActivity screen, int w) {
        final View root = content(screen);
        int height = 40000;
        for (int pass = 0; pass < 8; pass++) {
            layOut(root, w, height);
            int required = 0, laidOutBottom = 0;
            final List<View> all = new ArrayList<>(); collect(root, all);
            for (View v : all) if (v instanceof ScrollView scroll && scroll.getVisibility() == View.VISIBLE && scroll.getChildAt(0) != null && scroll.getHeight() > 0) {
                final View child = scroll.getChildAt(0);
                if (pass > 0) laidOutBottom = Math.max(laidOutBottom, inWindow(scroll).top + child.getHeight() + scroll.getPaddingBottom());
                child.measure(View.MeasureSpec.makeMeasureSpec(child.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                required = Math.max(required, inWindow(scroll).top + child.getMeasuredHeight() + scroll.getPaddingBottom());
            }
            if (pass > 0 && required <= height && laidOutBottom <= height) return height;
            height = Math.max(required, laidOutBottom) + 4;
        }
        throw new AssertionError("About full-content layout did not converge in eight passes");
    }

    // ---- global invariants --------------------------------------------------------------------------------------------------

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
    private void assertWindow(String name, View root, int w, int h) {
        final List<View> all = new ArrayList<>(); collect(root, all);
        for (View view : all) {
            if (!shown(view)) continue;
            final Rect box = inWindow(view);
            final String where = name + ": " + describe(view);
            assertTrue(where + " inside the window horizontally " + box + " / " + w, box.left >= -1 && box.right <= w + 1);
            assertTrue(where + " inside the full-content window vertically " + box + " / " + h, box.top >= -1 && box.bottom <= h + 1);
            if (view instanceof TextView text && text.getText().length() > 0) soft("glyphs/ellipsis/clipping", () -> assertText(where, text));
            if (view instanceof TextView any && any.getLayout() != null && any.getText().length() > 0) soft(any instanceof android.widget.Button ? "button word split" : "mid-word/orphan break", () -> assertNoMidWordBreak(where, any));
            if (view instanceof MaterialButton button && button.getText().length() > 0) soft("button word does not fit its text space", () -> assertButtonWordsFit(where, button));
            if (view instanceof MaterialButton button && button.getIcon() != null) soft("button icon actually drawn", () -> assertIconDrawn(where, button));
            if (view.isClickable() && view.isFocusable() && view.getImportantForAccessibility() != View.IMPORTANT_FOR_ACCESSIBILITY_NO) {
                soft("48dp named target", () -> {
                    assertTrue(where + " is a >=48dp target (" + view.getWidth() + "x" + view.getHeight() + ")",
                            view.getWidth() >= px(view, 48) - 1 && view.getHeight() >= px(view, 48) - 1);
                    assertTrue(where + " has an accessible name", nameOf(view).length() > 0);
                });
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
        for (int line = 0; line < layout.getLineCount(); line++) assertEquals(where + " is not ellipsized (view " + text.getWidth() + "x" + text.getHeight() + ")", 0, layout.getEllipsisCount(line));
        assertTrue(where + " is not clipped vertically (layout " + layout.getHeight() + " > view " + text.getHeight() + ")",
                layout.getHeight() + text.getCompoundPaddingTop() + text.getCompoundPaddingBottom() <= text.getHeight() + 2);
    }
    private static boolean inWord(char c, boolean plain) { return plain ? !Character.isWhitespace(c) && c != '\u200B' : Character.isLetter(c); }

    /**
     * Buttons never end a line inside a word: their label is short and its icon can move. Other text may end a line inside a word
     * only at a platform hyphenation point (two letters minimum each side) in a text that has a word wider than its line, or when
     * the word alone is wider than the line and no hyphenation was requested.
     */
    private static void assertNoMidWordBreak(String where, TextView text) {
        final Layout layout = text.getLayout();
        final CharSequence value = layout.getText();
        final float available = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
        for (int line = 0; line + 1 < layout.getLineCount(); line++) {
            final int end = layout.getLineEnd(line);
            if (end <= 0 || end >= value.length()) continue;
            if (!(Character.isLetter(value.charAt(end - 1)) && Character.isLetter(value.charAt(end)))) continue;
            // With hyphenation off a word is everything between spaces (or marked break points); with it on, a run of letters.
            final boolean plain = text.getHyphenationFrequency() == Layout.HYPHENATION_FREQUENCY_NONE;
            int start = end - 1, stop = end;
            while (start > 0 && inWord(value.charAt(start - 1), plain)) start--;
            while (stop < value.length() && inWord(value.charAt(stop), plain)) stop++;
            final float whole = text.getPaint().measureText(value, start, stop);
            final String shown = where + ": line " + (line + 1) + " breaks inside '" + value.subSequence(start, stop) + "' (word " + whole + " vs text space " + available + "; line '" + value.subSequence(layout.getLineStart(line), end) + "' | next '" + value.subSequence(end, Math.min(value.length(), end + 12)) + "')";
            if (text instanceof android.widget.Button) fail(shown + ": a button label must keep every word whole");
            if (text.getHyphenationFrequency() == Layout.HYPHENATION_FREQUENCY_NONE) { assertTrue(shown + ": unhyphenated text breaks only a word wider than the line", whole > available); continue; }
            // Hyphenation exists only because some word of this text is wider than its line (a narrower column cannot show it whole).
            float widest = 0;
            for (String word : value.toString().split("[\\s\\u200B]+")) widest = Math.max(widest, text.getPaint().measureText(word));
            assertTrue(shown + ": hyphenation is on although every word fits (widest " + widest + ")", widest > available);
            // The platform hyphenator's own minimum is two letters on each side of the hyphen; nothing shorter may be left over.
            final int next = Math.min(stop, layout.getLineEnd(line + 1));
            assertTrue(shown + ": hyphenated part before the break has >=2 letters", end - start >= 2);
            assertTrue(shown + ": hyphenated part after the break has >=2 letters", next - end >= 2);
        }
    }
    /** A detail line (address, host) may only wrap right after the first {@code mark} (where the display put its break), unless one unbroken piece is itself wider than the line. */
    private static void assertWrapsOnlyAfterFirst(String where, TextView text, char mark) {
        final Layout layout = text.getLayout();
        final String value = layout.getText().toString();
        final float available = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
        final int allowed = value.indexOf(mark) + 1;
        for (int line = 0; line + 1 < layout.getLineCount(); line++) {
            final int end = layout.getLineEnd(line);
            if (end <= 0 || end >= value.length() || end == allowed || end == allowed + 1) continue;
            final int from = end < allowed ? 0 : allowed, to = end < allowed ? allowed : value.length();
            assertTrue(where + ": '" + value.replace("\u200B", "|") + "' wraps after '" + value.substring(layout.getLineStart(line), end) + "', not right after the first '" + mark + "' (its unbroken piece is " + text.getPaint().measureText(value, from, to) + " of " + available + ")", text.getPaint().measureText(value, from, to) > available);
        }
    }
    /**
     * The icon's pixels are really painted inside the button: the button is drawn with its icon tint and again with a transparent
     * tint (same layout), and the difference must be a real glyph-sized patch wholly inside the button. A non-null icon is not proof.
     */
    private static void assertIconDrawn(String where, MaterialButton button) {
        final int w = button.getWidth(), h = button.getHeight();
        assertTrue(where + ": the icon has bounds inside the button " + button.getIcon().getBounds(), !button.getIcon().getBounds().isEmpty());
        final Bitmap with = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888), without = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        button.draw(new Canvas(with));
        final var tint = button.getIconTint();
        button.setIconTint(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        button.draw(new Canvas(without));
        button.setIconTint(tint);
        final Rect painted = new Rect(w, h, 0, 0);
        int count = 0;
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) if (with.getPixel(x, y) != without.getPixel(x, y)) { count++; painted.union(x, y); }
        final int minimum = Math.round(24 * button.getResources().getDisplayMetrics().density * 0.4f);
        assertTrue(where + ": the icon paints pixels inside the button (" + count + ", icon box " + painted + " of " + w + "x" + h + ", gravity " + button.getIconGravity() + ", compound " + button.getCompoundPaddingLeft() + ")", count >= minimum * minimum);
        assertTrue(where + ": the painted icon lies wholly inside the button " + painted, painted.left >= 0 && painted.top >= 0 && painted.right <= w && painted.bottom <= h);
        assertTrue(where + ": the icon is glyph sized, not a sliver " + painted, painted.width() >= minimum && painted.height() >= minimum);
        // the icon never sits on the label: its patch and the text lines do not overlap horizontally on the same row band
        final Layout layout = button.getLayout();
        if (layout != null && layout.getLineCount() > 0 && button.getIconGravity() != MaterialButton.ICON_GRAVITY_TEXT_TOP) {
            final float textLeft = button.getCompoundPaddingLeft() + layout.getLineLeft(0);
            assertTrue(where + ": the icon ends before the label starts (icon right " + painted.right + ", label " + textLeft + ")", painted.right <= textLeft + 1);
        }
    }
    /** Every word of a button label fits the text space left after its icon and padding (no excuse for avoidable icon/padding loss). */
    private static void assertButtonWordsFit(String where, MaterialButton button) {
        final float space = button.getWidth() - button.getCompoundPaddingLeft() - button.getCompoundPaddingRight();
        for (String word : button.getText().toString().split("\\s+"))
            assertTrue(where + ": '" + word + "' (" + button.getPaint().measureText(word) + ") fits the button's text space " + space + " (icon gravity " + button.getIconGravity() + "; button " + button.getWidth() + "px, padding " + button.getPaddingLeft() + "/" + button.getPaddingRight() + ", compound " + button.getCompoundPaddingLeft() + "/" + button.getCompoundPaddingRight() + ", icon " + button.getIconSize() + "+" + button.getIconPadding() + "; compound drawables start/top " + (androidx.core.widget.TextViewCompat.getCompoundDrawablesRelative(button)[0] != null) + "/" + (androidx.core.widget.TextViewCompat.getCompoundDrawablesRelative(button)[1] != null) + ")", button.getPaint().measureText(word) <= space + 0.5f);
    }

    // ---- the whole screen ---------------------------------------------------------------------------------------------------

    @Test public void everyElementOfTheRealScreenIsWholeInBothSkinsAndModes() throws Exception {
        final String versionName = application.getPackageManager().getPackageInfo(application.getPackageName(), 0).versionName;
        assertNotNull("the host package record has a real version", versionName);
        matrix("actual-about-renders", LOCALES, new int[]{0, 1, 2, 3, 4}, (name, screen, p, w, h) -> {
            final boolean zorro = AppearanceActivity.isZorro(screen);
            for (int id : new int[]{R.id.back_arrow, R.id.user_guide, R.id.twitter_button, R.id.email_button, R.id.web_button, R.id.about_more_apps, R.id.about_version})
                assertTrue(name + ": " + screen.getResources().getResourceEntryName(id) + " is shown", shown(screen.findViewById(id)));
            assertEquals(name + ": version is the real package version, localized",
                    screen.getString(R.string.about_version_format, versionName), ((TextView) screen.findViewById(R.id.about_version)).getText().toString());
            assertEquals(name, "zcat-app@tuta.io", ((TextView) screen.findViewById(R.id.about_email_detail)).getText().toString().replace("\u200B", ""));
            assertEquals(name, "cryptocrab.wz.cz", ((TextView) screen.findViewById(R.id.about_web_detail)).getText().toString().replace("\u200B", ""));
            assertEquals(name, "@zCat_App", ((TextView) screen.findViewById(R.id.about_twitter_detail)).getText().toString());
            assertNull(name + ": the six apps are not inline any more", screen.findViewById(R.id.about_zcat_ad));
            if (!zorro && p >= 3) soft("Clear rail items centred on the logo axis", () -> assertRailAxis(name, screen, content(screen), p >= 3 && PROFILES[p][2] == 1));
            soft("About-owned title and guide labels", () -> {
                assertEquals(name + ": About-owned title", str(screen, "about_title"), ((TextView) screen.findViewById(R.id.label)).getText().toString());
                assertEquals(name + ": About-owned guide label", str(screen, "about_user_guide"), ((TextView) screen.findViewById(R.id.user_guide)).getText().toString());
            });
            soft("e-mail wraps only after the @", () -> assertWrapsOnlyAfterFirst(name + " e-mail", (TextView) screen.findViewById(R.id.about_email_detail), '@'));
            soft("website wraps only after its first dot", () -> assertWrapsOnlyAfterFirst(name + " website", (TextView) screen.findViewById(R.id.about_web_detail), '.'));
            if (zorro) {
                assertNull(name + ": Zorro draws credits inline", screen.findViewById(R.id.about_credits));
                assertTrue(name + ": credits text shown", shown(screen.findViewById(R.id.about_credits_body)));
                assertEquals(name, screen.getString(R.string.about_credits_body), ((TextView) screen.findViewById(R.id.about_credits_body)).getText().toString());
                soft("Zorro reaches the licence notices", () -> assertTrue(name + ": Zorro reaches the licence notices inline", shown(byName(screen, "about_notices"))));
                // original design E: mascot (96dp, E.Purl.Mascot), its calm yellow spot, Small credits/tagline, 18dp header and 14dp panel gaps
                soft("Zorro mascot / calm yellow spot (E.Purl.Mascot, e_mascot_large)", () -> {
                    final ImageView mascot = (ImageView) byName(screen, "about_mascot");
                    assertNotNull(name + ": mascot present", mascot);
                    assertTrue(name + ": production calm mascot", sameImage(mascot.getDrawable(), screen.getDrawable(R.drawable.e_mascot_calm)));
                    assertNotNull(name + ": spot background", mascot.getBackground());
                    assertTrue(name + ": the calm yellow spot is drawn", sameImage(mascot.getBackground(), screen.getDrawable(R.drawable.e_deco_spot_calm)));
                    final String source = new String(Files.readAllBytes(new File("src/main/res/layout/e_about_activity.xml").toPath()), StandardCharsets.UTF_8);
                    for (String required : new String[]{"style=\"@style/E.Purl.Mascot\"", "@drawable/e_mascot_calm", "@drawable/e_deco_spot_calm", "@dimen/e_mascot_large"})
                        assertTrue(name + ": the Zorro layout names " + required, source.contains(required));
                    assertFalse(name + ": the Zorro layout no longer names the legacy mascot", source.contains("zorro_mascot_calm"));
                    assertEquals(name, px(mascot, 96), mascot.getWidth());
                    assertEquals(name + ": style padding", px(mascot, 4), mascot.getPaddingLeft());
                    assertEquals(name + ": decorative", View.IMPORTANT_FOR_ACCESSIBILITY_NO, mascot.getImportantForAccessibility());
                });
                soft("Zorro design spacing (header 18dp, panels 14dp)", () -> {
                    assertEquals(name + ": header gap 18dp", px(screen.findViewById(R.id.about_version), 18), ((ViewGroup.MarginLayoutParams) byName(screen, "about_header").getLayoutParams()).topMargin);
                    for (String panel : new String[]{"about_panel_what", "about_panel_contact", "about_panel_credits"})
                        assertEquals(name + ": " + panel + " gap 14dp", px(screen.findViewById(R.id.about_version), 14), ((ViewGroup.MarginLayoutParams) byName(screen, panel).getLayoutParams()).topMargin);
                });
                soft("Zorro design typography/colour (credits and tagline Small, soft ink)", () -> {
                    final TextView credits = screen.findViewById(R.id.about_credits_body);
                    assertEquals(name + ": credits in the design's Small size", screen.getResources().getDimension(R.dimen.e_type_small), credits.getTextSize(), 0.01f);
                    final TextView tagline = (TextView) byName(screen, "about_tagline");
                    assertEquals(name + ": tagline Small", screen.getResources().getDimension(R.dimen.e_type_small), tagline.getTextSize(), 0.01f);
                    assertEquals(name + ": tagline soft ink", screen.getResources().getColor(R.color.e_ink_soft, screen.getTheme()), tagline.getCurrentTextColor());
                });
            } else {
                assertTrue(name + ": Clear credits row", shown(screen.findViewById(R.id.about_credits)));
                assertNull(name + ": Clear opens notices from its credits dialog", byName(screen, "about_notices"));
                assertEquals(name + ": rail follows the width", p >= 3, shown(screen.findViewById(R.id.nav_settings)));
                if (p >= 3) soft("rail marks only Settings", () -> {
                    assertTrue(name + ": rail marks Settings", ((Checkable) screen.findViewById(R.id.nav_settings)).isChecked());
                    for (int other : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library}) assertFalse(name, ((Checkable) screen.findViewById(other)).isChecked());
                });
            }
            // everything of the screen is reachable: the scroll content ends inside the full-content window (asserted by the caller)
        });
    }

    @Test public void versionIsTruthfullyUnavailableWhenThePackageRecordHasNone() throws Exception {
        for (String locale : LOCALES) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            final var controller = Robolectric.buildActivity(VersionlessAbout.class, new Intent(application, VersionlessAbout.class)).setup();
            try {
                final var screen = controller.get();
                assertEquals(locale, screen.getString(R.string.about_version_unavailable), ((TextView) screen.findViewById(R.id.about_version)).getText().toString());
                assertFalse(locale + ": no invented number", ((TextView) screen.findViewById(R.id.about_version)).getText().toString().matches(".*\\d.*"));
            } finally { controller.pause().stop().destroy(); }
        }
    }


    // ---- commands -----------------------------------------------------------------------------------------------------------

    @Test public void everyCommandStartsExactlyTheProductionOwnersIntent() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(AboutActivity.class, new Intent(application, AboutActivity.class)).setup();
            try {
                final var screen = controller.get();
                final var shadow = Shadows.shadowOf(screen);
                screen.findViewById(R.id.user_guide).performClick();
                assertEquals(skin + ": guide", UserGuideActivity.class.getName(), shadow.getNextStartedActivity().getComponent().getClassName());
                screen.findViewById(R.id.email_button).performClick();
                final Intent chooser = shadow.getNextStartedActivity();
                assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
                final Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
                assertEquals(Intent.ACTION_SEND, send.getAction());
                assertEquals("plain/text", send.getType());
                assertArrayEquals(new String[]{"zcat-app@tuta.io"}, send.getStringArrayExtra(Intent.EXTRA_EMAIL));
                assertEquals("pURL", send.getStringExtra(Intent.EXTRA_SUBJECT));
                // Direct route (the saved global choice): the link leaves through the route owner's Custom Tabs launch
                screen.findViewById(R.id.twitter_button).performClick();
                assertOfflineFallback(shadow.getNextStartedActivity(), RequestUtils.TWITTER_URL, false);
                screen.findViewById(R.id.web_button).performClick();
                assertOfflineFallback(shadow.getNextStartedActivity(), RequestUtils.WEBSITE_URL, false);
                // The Activity's fixed route chosen at creation is Tor: the same owner opens the in-app viewer, never a direct launch
                final Field tor = crypto.crab.app.purl.tor.TorActivity.class.getDeclaredField("isTorEnabled");
                tor.setAccessible(true);
                tor.setBoolean(screen, true);
                screen.findViewById(R.id.web_button).performClick();
                final Intent viewer = shadow.getNextStartedActivity();
                assertOfflineFallback(viewer, RequestUtils.WEBSITE_URL, true);
                assertEquals(RequestUtils.WEBSITE_URL, viewer.getStringExtra(crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                tor.setBoolean(screen, false);
                // the dialog lists all six and each row is the same link command
                screen.findViewById(R.id.about_more_apps).performClick();
                final Dialog dialog = ShadowDialog.getLatestDialog();
                assertTrue(dialog.isShowing());
                for (int i = 0; i < APP_ROWS.length; i++) {
                    dialog.findViewById(APP_ROWS[i]).performClick();
                    assertOfflineFallback(shadow.getNextStartedActivity(), APP_URLS[i], false);
                }
                dialog.findViewById(R.id.about_dialog_close).performClick();
                assertFalse(dialog.isShowing());
                assertNull(shadow.getNextStartedActivity());
                screen.findViewById(R.id.back_arrow).performClick();
                assertTrue(skin + ": back finishes", screen.isFinishing());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void wideRailNavigatesThroughTheSharedOwnerAndSettingsReturnsInsteadOfStacking() throws Exception {
        RuntimeEnvironment.setQualifiers("w900dp-h600dp-land-notnight-xhdpi");
        final var controller = Robolectric.buildActivity(AboutActivity.class, new Intent(application, AboutActivity.class)).setup();
        try {
            final var screen = controller.get();
            final var shadow = Shadows.shadowOf(screen);
            screen.findViewById(R.id.nav_saved).performClick();
            assertEquals(crypto.crab.app.purl.ui.addressbook.AddressBookActivity.class.getName(), shadow.getNextStartedActivity().getComponent().getClassName());
            screen.findViewById(R.id.nav_settings).performClick();
            final Intent settings = shadow.getNextStartedActivity();
            assertEquals(SettingsActivity.class.getName(), settings.getComponent().getClassName());
            assertTrue(settings.getFlags() % (Intent.FLAG_ACTIVITY_REORDER_TO_FRONT * 2) >= Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        } finally { controller.pause().stop().destroy(); }
    }

    private static final int[] RAIL = {R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings};
    private static final String[] RAIL_NAMES = {"Clean", "Saved", "Visit", "Library", "Settings"};

    /** About owns exactly one selection: Settings. Every other destination is unchecked and unselected, in the views, the group and the accessibility node. */
    private static void assertAboutOwnsTheRailSelection(String where, AboutActivity screen) {
        final var group = (android.widget.RadioGroup) screen.findViewById(R.id.nav_settings).getParent();
        assertEquals(where + ": the rail group records Settings", R.id.nav_settings, group.getCheckedRadioButtonId());
        for (int i = 0; i < RAIL.length; i++) {
            final boolean owned = RAIL[i] == R.id.nav_settings;
            final var item = (android.widget.CompoundButton) screen.findViewById(RAIL[i]);
            assertEquals(where + ": " + RAIL_NAMES[i] + " checked", owned, item.isChecked());
            assertEquals(where + ": " + RAIL_NAMES[i] + " selected", owned, item.isSelected());
            final var info = item.createAccessibilityNodeInfo();
            assertEquals(where + ": " + RAIL_NAMES[i] + " accessible checked", owned, info.isChecked());
            assertEquals(where + ": " + RAIL_NAMES[i] + " accessible selected", owned, info.isSelected());
            assertTrue(where + ": " + RAIL_NAMES[i] + " keeps its accessible name", info.getText() != null && info.getText().length() > 0 || info.getContentDescription() != null);
            if (!owned) assertEquals(where + ": " + RAIL_NAMES[i] + " says Destination", screen.getString(R.string.appearance_destination), String.valueOf(info.getStateDescription()));
        }
    }

    @Test public void railTapsLeaveAboutAsTheOnlySelectionAfterReturnAndRecreation() throws Exception {
        final String[] locales = {"en", "cs", "es", "ru"};
        final int[] targetProfiles = {3, 4}; // wide, wide at 200% text: the rail is shown only here
        final Class<?>[] owners = {PurlActivity.class, crypto.crab.app.purl.ui.addressbook.AddressBookActivity.class, VisitActivity.class,
                crypto.crab.app.purl.ui.web.PrivateLibraryActivity.class, SettingsActivity.class};
        for (String locale : locales) for (int p : targetProfiles) for (var mode : MODES) {
            if (mode == Appearance.Mode.DARK && !(locale.equals("en") || locale.equals("ru"))) continue; // dark: the shortest and the longest labels
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-land-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(PROFILES[p][2]);
            final var selected = Appearance.defaults().select(Appearance.Skin.CLEAR).mode(mode);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            resetScreenCaptureStatics();
            final var controller = Robolectric.buildActivity(AboutActivity.class, new Intent(application, AboutActivity.class)).setup();
            try {
                final String cell = locale + "-" + PROFILE_NAMES[p] + "-" + mode;
                assertTrue(cell + ": the rail is shown", shown(controller.get().findViewById(R.id.nav_settings)));
                assertAboutOwnsTheRailSelection(cell + " initially", controller.get());
                assertNull(cell + ": opening starts nothing", Shadows.shadowOf(controller.get()).getNextStartedActivity());
                for (int i = 0; i < RAIL.length; i++) {
                    final String where = cell + " after tapping " + RAIL_NAMES[i];
                    final var shadow = Shadows.shadowOf(controller.get());
                    assertTrue(where + ": the tap reaches the item", controller.get().findViewById(RAIL[i]).performClick());
                    final Intent started = shadow.getNextStartedActivity();
                    assertNotNull(where + ": one Activity is started", started);
                    assertEquals(where, owners[i].getName(), started.getComponent().getClassName());
                    assertTrue(where + ": REORDER_TO_FRONT", (started.getFlags() & Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0);
                    assertNull(where + ": exactly one Activity", shadow.getNextStartedActivity());
                    assertAboutOwnsTheRailSelection(where, controller.get());
                    controller.pause().resume(); // return to About after the tapped screen
                    assertAboutOwnsTheRailSelection(where + ", resumed", controller.get());
                    controller.pause().stop().restart().start().resume();
                    assertAboutOwnsTheRailSelection(where + ", stopped and returned", controller.get());
                    assertNull(where + ": returning replays nothing", Shadows.shadowOf(controller.get()).getNextStartedActivity());
                    // tapped item's checked state is saved with the instance state; recreation must not restore it over the screen's selection
                    controller.get().findViewById(RAIL[i]).performClick();
                    Shadows.shadowOf(controller.get()).getNextStartedActivity();
                    controller.recreate();
                    assertAboutOwnsTheRailSelection(where + ", recreated", controller.get());
                    assertNull(where + ": recreation replays nothing", Shadows.shadowOf(controller.get()).getNextStartedActivity());
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ---- rail geometry (N-1): the shared width decision must keep every rail item on the logo's axis ----------------------------

    private static final int[] RAIL_LABELS = {R.string.appearance_clean, R.string.appearance_saved, R.string.appearance_visit, R.string.appearance_library, R.string.purl_settings};

    /** The rail column: the nearest vertical LinearLayout above the Settings item that holds the logo. */
    private static LinearLayout railColumnOf(View root) {
        View node = root.findViewById(R.id.nav_settings);
        while (node != null) {
            if (node instanceof LinearLayout column && column.getOrientation() == LinearLayout.VERTICAL)
                for (int i = 0; i < column.getChildCount(); i++) if (column.getChildAt(i) instanceof ImageView) return column;
            node = node.getParent() instanceof View parent ? parent : null;
        }
        throw new AssertionError("no rail column with a logo above the Settings item");
    }
    /** Ink the compound icon (selection pill and glyph) really paints in the item: drawn with the icon and again with a transparent stand-in of the same size. */
    private static Rect iconInk(TextView item) {
        final int w = item.getWidth(), h = item.getHeight();
        final var original = item.getCompoundDrawables();
        final var with = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        item.draw(new Canvas(with));
        final var blank = new android.graphics.drawable.ShapeDrawable();
        blank.setIntrinsicWidth(original[1].getIntrinsicWidth());
        blank.setIntrinsicHeight(original[1].getIntrinsicHeight());
        blank.getPaint().setColor(android.graphics.Color.TRANSPARENT);
        item.setCompoundDrawablesWithIntrinsicBounds(null, blank, null, null);
        final var without = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        item.draw(new Canvas(without));
        item.setCompoundDrawables(original[0], original[1], original[2], original[3]);
        final Rect ink = new Rect(w, h, 0, 0);
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) if (with.getPixel(x, y) != without.getPixel(x, y)) ink.union(x, y);
        return ink;
    }
    /**
     * Every item of the real rail is on the rail's centre line: the item column fills the rail, the rail never narrows below its 96dp (and is
     * exactly 96dp at ordinary text), any ScrollView in between fills the rail, and the logo, each item box, each drawn label line and each
     * painted icon/selection pill share one centre within 1dp. Targets stay 48dp and named.
     */
    private static void assertRailAxis(String where, AppearanceActivity screen, View root, boolean ordinaryText) {
        final LinearLayout column = railColumnOf(root);
        final Rect rail = inWindow(column);
        final int one = px(column, 1);
        final float axis = (rail.left + rail.right) / 2f;
        assertTrue(where + ": the rail never narrows below 96dp (" + rail.width() + "px)", rail.width() >= px(column, 96));
        float widest = 0; // the widest whole label with the item's own padding: the rail is 96dp unless a label needs more (ru at ordinary text)
        for (int id : RAIL) { final TextView item = (TextView) screen.findViewById(id); widest = Math.max(widest, item.getPaint().measureText(item.getText().toString()) + item.getPaddingLeft() + item.getPaddingRight()); }
        assertTrue(where + ": the rail holds the widest whole label (" + widest + "px of " + rail.width() + ")", rail.width() >= widest);
        float longest = 0; // About's documented rail rule: the longest whole label + 16dp + 2px (ru needs a little over 96dp at ordinary text)
        for (int id : RAIL) { final TextView item = (TextView) screen.findViewById(id); longest = Math.max(longest, item.getPaint().measureText(item.getText().toString())); }
        final int bound = Math.max(px(column, 96), Math.round(longest) + px(column, 16) + 2);
        if (ordinaryText) {
            assertTrue(where + ": ordinary text never grows the rail past what the longest label needs (" + rail.width() + " of " + bound + ")", rail.width() <= bound);
            if (bound == px(column, 96)) assertEquals(where + ": ordinary text keeps the 96dp rail", px(column, 96), rail.width());
        }
        final var group = (ViewGroup) screen.findViewById(R.id.nav_settings).getParent();
        for (View v = group; v != column; v = (View) v.getParent()) {
            assertEquals(where + ": " + describe(v) + " fills the rail", rail.width(), v.getWidth());
            assertEquals(where + ": " + describe(v) + " starts at the rail's edge", rail.left, inWindow(v).left);
            assertTrue(where + ": " + describe(v) + " keeps its declared width, never a pinned one", v.getLayoutParams().width <= 0);
        }
        final ImageView logo = (ImageView) column.getChildAt(0);
        assertEquals(where + ": logo centre", axis, (inWindow(logo).left + inWindow(logo).right) / 2f, one);
        for (int id : RAIL) {
            final TextView item = (TextView) screen.findViewById(id);
            final Rect box = inWindow(item);
            final String at = where + ": " + describe(item);
            assertEquals(at + " fills the item column", rail.width(), box.width());
            assertEquals(at + " item centre vs rail axis", axis, (box.left + box.right) / 2f, one);
            assertTrue(at + " is a >=48dp named target", box.width() >= px(item, 48) && box.height() >= px(item, 48) && nameOf(item).length() > 0);
            final Rect ink = iconInk(item);
            assertTrue(at + " paints an icon/pill (ink " + ink + ")", ink.width() >= px(item, 8) && ink.height() >= px(item, 8));
            assertEquals(at + " icon/pill centre vs rail axis", axis, box.left + (ink.left + ink.right) / 2f, one);
            final Layout layout = item.getLayout();
            if (item.getText().length() > 0 && layout != null)
                for (int line = 0; line < layout.getLineCount(); line++)
                    assertEquals(at + " label line " + line + " centre vs rail axis", axis,
                            box.left + item.getCompoundPaddingLeft() + layout.getLineLeft(line) + layout.getLineMax(line) / 2f, one);
        }
    }

    /** Hosts a rail in the real shared base class: either a production rail layout or a synthetic parent shape, bound by the production code. */
    public static final class RailFixture extends AppearanceActivity {
        static int shape;
        static final int DIRECT = 0, SCROLL = 1, WRAP = 2, WIDE_FIXED = 3, NARROW_FIXED = 4, NARROW_FIXED_SCROLL = 5;
        @Override protected void onCreate(android.os.Bundle state) {
            super.onCreate(state);
            if (shape == DIRECT) { setContentView(R.layout.b_part_rail_clean); return; }
            if (shape == SCROLL) { setContentView(R.layout.b_part_rail_settings); return; }
            final var root = new LinearLayout(this);
            final var column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            final var group = new android.widget.RadioGroup(this);
            group.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < RAIL.length; i++) {
                final var item = new android.widget.RadioButton(this);
                item.setId(RAIL[i]);
                item.setText(RAIL_LABELS[i]);
                group.addView(item, new LinearLayout.LayoutParams(-1, -2));
            }
            if (shape == NARROW_FIXED_SCROLL) {
                final var scroll = new ScrollView(this);
                scroll.addView(group, new android.widget.FrameLayout.LayoutParams(-1, -2));
                column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
            } else column.addView(group, new LinearLayout.LayoutParams(-1, 0, 1));
            final int width = shape == WRAP ? -2 : Math.round((shape == WIDE_FIXED ? 400 : 40) * getResources().getDisplayMetrics().density);
            root.addView(column, new LinearLayout.LayoutParams(width, -1));
            setContentView(root);
        }
    }

    @Test public void theSharedRailWidthDecisionKeepsEveryRailShapeCentredAndNeverNarrowsOrPinsAWrapper() throws Exception {
        final String[] shapes = {"direct RadioGroup->fixed column", "RadioGroup->match_parent ScrollView->fixed column"};
        for (String locale : LOCALES) for (int p : new int[]{3, 4}) for (var mode : MODES) for (int shape = 0; shape < 2; shape++) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-land-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(PROFILES[p][2]);
            final var selected = Appearance.defaults().select(Appearance.Skin.CLEAR).mode(mode);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            RailFixture.shape = shape;
            final var controller = Robolectric.buildActivity(RailFixture.class, new Intent(application, RailFixture.class)).setup();
            try {
                final var screen = controller.get();
                final View root = content(screen);
                final int w = Math.round(PROFILES[p][0] * screen.getResources().getDisplayMetrics().density), h = Math.round(PROFILES[p][1] * screen.getResources().getDisplayMetrics().density);
                layOut(root, w, h);
                final String where = shapes[shape] + " " + locale + "-" + PROFILE_NAMES[p] + "-" + mode;
                soft("shared rail geometry (production rail shapes)", () -> assertRailAxis(where, screen, root, p == 3));
            } finally { controller.pause().stop().destroy(); }
        }
        // synthetic parents: the contract of the helper itself
        for (int shape : new int[]{RailFixture.WRAP, RailFixture.WIDE_FIXED, RailFixture.NARROW_FIXED, RailFixture.NARROW_FIXED_SCROLL}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
            RuntimeEnvironment.setQualifiers("en-w900dp-h600dp-land-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(2);
            RailFixture.shape = shape;
            final var controller = Robolectric.buildActivity(RailFixture.class, new Intent(application, RailFixture.class)).setup();
            try {
                final var screen = controller.get();
                final var group = (ViewGroup) screen.findViewById(R.id.nav_settings).getParent();
                View above = (View) group.getParent(); // the production binding itself wraps a bare rail group in a ScrollView, so climb to the column
                while (!(above instanceof LinearLayout)) above = (View) above.getParent();
                final var column = (LinearLayout) above;
                final int declared = shape == RailFixture.WRAP ? -2 : Math.round((shape == RailFixture.WIDE_FIXED ? 400 : 40) * screen.getResources().getDisplayMetrics().density);
                float widest = 0;
                for (int id : RAIL) { final var item = (TextView) screen.findViewById(id); widest = Math.max(widest, item.getPaint().measureText(item.getText().toString()) + item.getPaddingLeft() + item.getPaddingRight()); }
                final String where = "synthetic shape " + shape;
                if (shape == RailFixture.WRAP) assertEquals(where + ": a wrap_content column is never pinned to a fixed width", -2, column.getLayoutParams().width);
                else if (shape == RailFixture.WIDE_FIXED) assertEquals(where + ": a wide fixed column is never narrowed", declared, column.getLayoutParams().width);
                else {
                    assertTrue(where + ": a narrow fixed column widens to the whole widest label (" + widest + "px) from " + declared, column.getLayoutParams().width >= widest && column.getLayoutParams().width > declared);
                    assertEquals(where + ": the ScrollView in between keeps match_parent", -1, ((View) group.getParent()).getLayoutParams().width);
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ---- connected dialogs --------------------------------------------------------------------------------------------------

    private void renderDialog(String leaf, String name, AboutActivity screen, Dialog dialog, int profile) throws Exception {
        final float density = screen.getResources().getDisplayMetrics().density;
        final int screenW = Math.round(PROFILES[profile][0] * density), screenH = Math.round(PROFILES[profile][1] * density);
        final int w = Math.min(Math.round(420 * density), screenW - Math.round(32 * density));
        final View root = ((ViewGroup) dialog.getWindow().findViewById(android.R.id.content)).getChildAt(0);
        // The panel is a ScrollView in a window of at most the screen height: measure it as the window does, then at full height.
        layOut(root, w, screenH);
        final View close = dialog.findViewById(R.id.about_dialog_close);
        final ScrollView scroll = root instanceof ScrollView sv ? sv : dialog.findViewById(R.id.about_notices_scroll);
        int full = screenH;
        final StringBuilder passes = new StringBuilder();
        boolean settled = false;
        // The window is exactly as tall as the laid-out content; a layout listener (icon placement, hyphenation) can still change it.
        for (int pass = 0; pass < 10 && !settled; pass++) {
            layOut(root, w, full);
            final int actual = scroll.getChildAt(0).getHeight() + (root == scroll ? 0 : root.getHeight() - scroll.getHeight());
            passes.append(actual).append(',');
            settled = actual == full;
            full = actual;
        }
        assertTrue(name + ": the dialog content height settled (passes " + passes + ")", settled);
        layOut(root, w, full);
        assertWindow(name, root, w, full);
        assertTrue(name + ": Close is whole and a full target (" + close.getWidth() + "x" + close.getHeight() + ")", close.getHeight() >= px(close, 48) - 1);
        final File dir = new File("build/" + leaf);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        draw(new File(dir, name + ".png"), root, w, full, screen);
    }

    private static void assertSecure(String name, Dialog dialog) {
        assertTrue(name + ": the dialog window carries the screen-capture policy's FLAG_SECURE",
                (dialog.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0);
    }

    /** Words per line of a description at its width: a column so thin that text is a stack of syllables is not readable. */
    private static void assertReadableColumn(String name, TextView text, int minimumChars) {
        final float width = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
        final float chars = width / text.getPaint().measureText("n");
        assertTrue(name + ": about " + chars + " characters per line, need " + minimumChars, chars >= minimumChars);
    }

    @Test public void developerAppsAndCreditsDialogsAreCompleteInEverySkinLocaleAndHardState() throws Exception {
        matrix("actual-about-dialog-renders", LOCALES, new int[]{0, 1, 2, 3, 4}, (name, screen, p, w, h) -> {
            screen.findViewById(R.id.about_more_apps).performClick();
            final Dialog apps = ShadowDialog.getLatestDialog();
            assertTrue(name, apps.isShowing());
            soft("FLAG_SECURE on dialog windows", () -> assertSecure(name + " apps", apps));
            final ViewGroup list = apps.findViewById(R.id.about_apps_list);
            assertEquals(name + ": every one of the six apps", 6, list.getChildCount());
            final int[] titles = {R.string.about_app_zcat, R.string.about_app_defi, R.string.about_app_btc_maxi, R.string.about_app_taprot, R.string.about_app_witcher, R.string.about_app_symbol};
            final int[] descriptions = {R.string.ad_zcat_desc, R.string.ad_defi_overview_desc, R.string.ad_btc_maxi_desc, R.string.ad_taprot_desc, R.string.ad_witcher_desc, R.string.ad_symbol_swap_desc};
            final int[] logos = {R.mipmap.zcat_round, R.mipmap.defi_round, R.mipmap.maxi_round, R.mipmap.taprot_round, R.mipmap.witcher_round, R.mipmap.symbol_round};
            final List<ImageView> seen = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                final View row = apps.findViewById(APP_ROWS[i]);
                assertEquals(name, screen.getString(titles[i]), ((TextView) row.findViewById(R.id.about_app_title)).getText().toString());
                final TextView description = row.findViewById(R.id.about_app_description);
                assertEquals(name + ": the complete original description", screen.getString(descriptions[i]), description.getText().toString());
                final int index = i;
                soft("app logo present, decorative and its own original mipmap", () -> {
                    final ImageView logo = (ImageView) byName(row, "about_app_logo");
                    assertNotNull(name + ": app " + index + " has its logo", logo);
                    assertTrue(name + ": app " + index + " shows its own original mipmap", sameImage(logo.getDrawable(), screen.getDrawable(logos[index])));
                    assertEquals(name + ": decorative logo", View.IMPORTANT_FOR_ACCESSIBILITY_NO, logo.getImportantForAccessibility());
                    seen.add(logo);
                });
            }
            soft("six distinct logos", () -> {
                assertEquals(name + ": six logos", 6, seen.size());
                for (int i = 0; i < 6; i++) for (int j = i + 1; j < 6; j++)
                    assertFalse(name + ": logos " + i + " and " + j + " are distinct", sameImage(seen.get(i).getDrawable(), seen.get(j).getDrawable()));
            });
            renderDialog("actual-about-dialog-renders", name + "-apps", screen, apps, p);
            for (int i = 0; i < 6; i++) {
                final View row = apps.findViewById(APP_ROWS[i]);
                final int index = i;
                soft("logo shown whole (>=32dp)", () -> assertTrue(name + ": logo shown whole at >=32dp", seen.get(index).getWidth() >= px(row, 32) && seen.get(index).getHeight() >= px(row, 32)));
                soft("readable text column (>=14 characters per line)", () -> assertReadableColumn(name + " app " + index, row.findViewById(R.id.about_app_description), 14));
            }
            apps.cancel();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertFalse(name + ": cancel closes", apps.isShowing());
            final View credits = screen.findViewById(R.id.about_credits);
            if (credits != null) {
                credits.performClick();
                final Dialog dialog = ShadowDialog.getLatestDialog();
                assertTrue(name, dialog.isShowing());
                soft("FLAG_SECURE on dialog windows", () -> assertSecure(name + " credits", dialog));
                assertEquals(name, screen.getString(R.string.about_credits_body), ((TextView) dialog.findViewById(R.id.about_credits_body)).getText().toString());
                soft("Clear credits dialog reaches the notices", () -> assertNotNull(name + ": credits dialog reaches the notices", byName(dialog, "about_notices")));
                renderDialog("actual-about-dialog-renders", name + "-credits", screen, dialog, p);
                dialog.findViewById(R.id.about_dialog_close).performClick();
                assertFalse(name, dialog.isShowing());
            }
            // licence notices (Clear: from the credits dialog; Zorro: from its credits panel): the largest bundled text opened
            soft("licence notices reachable, whole and closable", () -> {
            final View entry = credits != null ? null : byName(screen, "about_notices");
            if (credits != null) { credits.performClick(); byName(ShadowDialog.getLatestDialog(), "about_notices").performClick(); } else entry.performClick();
            final Dialog notices = ShadowDialog.getLatestDialog();
            assertTrue(name + ": notices dialog", notices.isShowing() && byName(notices, "about_notices_list") != null);
            soft("FLAG_SECURE on dialog windows", () -> assertSecure(name + " notices", notices));
            final ViewGroup noticeList = (ViewGroup) byName(notices, "about_notices_list");
            ViewGroup biggest = null;
            for (int i = 0; i < noticeList.getChildCount(); i++) {
                final ViewGroup row = (ViewGroup) noticeList.getChildAt(i);
                if (((TextView) byName(row, "about_notice_title")).getText().toString().replace(" / ", "/").replace("\u200B", "").equals(name.endsWith("-en-phone") ? "libjpeg-turbo" : "go-runtime/LICENSE")) biggest = row;
            }
            assertNotNull(name + ": notice listed", biggest);
            byName(biggest, "about_notice_header").performClick();
            assertTrue(name + ": notice text opened", byName(biggest, "about_notice_text").getVisibility() == View.VISIBLE);
            renderDialog("actual-about-dialog-renders", name + "-notices", screen, notices, p);
            notices.cancel();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertFalse(name + ": cancel closes the notices", notices.isShowing());
            });
        });
    }

    /** Every file the ordinary merged asset set holds, read through the host AssetManager that packages the real build's assets. */
    private TreeMap<String, byte[]> bundledAssets() throws Exception {
        final TreeMap<String, byte[]> files = new TreeMap<>();
        walkAssets(application.getAssets(), "", files);
        return files;
    }
    private static void walkAssets(android.content.res.AssetManager assets, String dir, TreeMap<String, byte[]> out) throws Exception {
        final String[] children = assets.list(dir);
        if (children == null) return;
        for (String child : children) {
            final String path = dir.isEmpty() ? child : dir + "/" + child;
            final String[] below = assets.list(path);
            if (below != null && below.length > 0) walkAssets(assets, path, out);
            else try (var in = assets.open(path)) { out.put(path, in.readAllBytes()); }
        }
    }
    /**
     * Independent rule for what is a licence/notice text among bundled files: its name says so (LICENSE*, LICENCE*, NOTICE*, PATENTS)
     * or it lives in a folder the build dedicates to notices (the app's licenses folder and the live-delivery module's notices folder, which also ships a component README). Provenance/status notes, inventories, certificates and the public-suffix list are
     * bundled but are not licence texts. This does not call the production constant.
     */
    private static boolean isLicenceText(String path) {
        final String name = path.substring(path.lastIndexOf('/') + 1).toLowerCase(java.util.Locale.ROOT);
        if (name.contains("inventory") || name.equals("status.md") || name.endsWith(".crt") || name.endsWith(".list")) return false;
        return path.startsWith("licenses/") || path.startsWith("purl-live-delivery-notices/") || name.startsWith("license") || name.startsWith("licence") || name.startsWith("notice") || name.equals("patents");
    }
    /** The mandatory licence documents the product must expose, named independently of the code and of the merged walk. */
    private static final String[] MANDATORY_NOTICES = {"licenses/libjpeg-turbo.txt", "purl-live-delivery-notices/NOTICE.txt", "purl-live-delivery-notices/go-runtime/LICENSE",
            "third-party/i2p/LICENSE-BSD.txt", "third-party/i2p/LICENSE-Bouncycastle.txt"};
    /** The notice files that really ship: licence texts among the actual bundled assets, bytes cross-checked with their source folders. */
    private TreeMap<String, byte[]> shippedNotices() throws Exception {
        final TreeMap<String, byte[]> bundled = bundledAssets();
        final TreeMap<String, byte[]> files = new TreeMap<>();
        for (var entry : bundled.entrySet()) if (isLicenceText(entry.getKey())) files.put(entry.getKey(), entry.getValue());
        for (String required : MANDATORY_NOTICES) assertTrue("the bundled assets contain " + required, files.containsKey(required));
        for (String excluded : new String[]{"third-party/i2p/STATUS.md", "third-party/i2p/upstream-license-inventory.txt", "PublicSuffixDatabase.list"})
            assertTrue("the actual build also bundles " + excluded + " (a non-licence file)", bundled.containsKey(excluded) && !files.containsKey(excluded));
        // the bytes of every displayed file equal the source folder the build merges, so a stale or altered merge would fail here
        final String[][] sources = {{"licenses/", "src/main/assets/licenses/"}, {"purl-live-delivery-notices/", "../liveDeliveryNative/src/main/assets/purl-live-delivery-notices/"}, {"third-party/i2p/", "../vendor/i2p/notices/third-party/i2p/"}};
        for (var entry : files.entrySet()) {
            boolean checked = false;
            for (String[] source : sources) if (entry.getKey().startsWith(source[0])) {
                assertArrayEquals(entry.getKey() + " bundled bytes equal the source file", Files.readAllBytes(new File(source[1] + entry.getKey().substring(source[0].length())).toPath()), entry.getValue());
                checked = true;
            }
            assertTrue(entry.getKey() + " has a source folder", checked);
        }
        System.out.println("ABOUT-NOTICES bundledAssets=" + bundled.size() + " licenceTexts=" + files.size() + " nonLicence=" + (bundled.size() - files.size()));
        return files;
    }

    /** Visible and accessible state of one notice row: chevron, body, spoken state and the single applicable EXPAND/COLLAPSE action. */
    private void assertNoticeState(String where, AboutActivity screen, ViewGroup list, ViewGroup row, boolean expanded) {
        final View header = byName(row, "about_notice_header");
        final View chevron = byName(row, "about_notice_chevron");
        assertNotNull(where + ": the row has a chevron", chevron);
        assertEquals(where + ": chevron cue", expanded ? 180f : 0f, chevron.getRotation(), 0.01f);
        assertEquals(where + ": chevron is decorative", View.IMPORTANT_FOR_ACCESSIBILITY_NO, chevron.getImportantForAccessibility());
        assertTrue(where + ": the chevron has a drawable", ((ImageView) chevron).getDrawable() != null);
        assertEquals(where + ": body visibility", expanded ? View.VISIBLE : View.GONE, byName(row, "about_notice_text").getVisibility());
        final var info = header.createAccessibilityNodeInfo();
        assertEquals(where + ": spoken state", screen.getString(named(screen, "string", expanded ? "about_notice_expanded" : "about_notice_collapsed")), String.valueOf(info.getStateDescription()));
        final var actions = new ArrayList<Integer>();
        for (var action : info.getActionList()) actions.add(action.getId());
        assertEquals(where + ": EXPAND offered only when collapsed", !expanded, actions.contains(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_EXPAND));
        assertEquals(where + ": COLLAPSE offered only when expanded", expanded, actions.contains(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_COLLAPSE));
        assertTrue(where + ": the header stays a clickable, focusable node (actions " + actions + ")", header.isClickable() && header.isFocusable() && header.hasOnClickListeners()); // the host node info omits the framework's own click action, so the view itself is checked
        for (var action : info.getActionList()) if (action.getId() == androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_EXPAND || action.getId() == androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_COLLAPSE)
            assertEquals(where + ": localized action label", screen.getString(named(screen, "string", expanded ? "about_notice_action_collapse" : "about_notice_action_expand")), String.valueOf(action.getLabel()));
        if (expanded) for (int i = 0; i < list.getChildCount(); i++) if (list.getChildAt(i) != row)
            assertEquals(where + ": every other notice is collapsed", View.GONE, byName(list.getChildAt(i), "about_notice_text").getVisibility());
    }
    /** WCAG contrast of a text view's colour against the pixel actually painted behind it. */
    private static void assertReadableOnPanel(String where, Dialog dialog, TextView text, int profile) {
        final View root = ((ViewGroup) dialog.getWindow().findViewById(android.R.id.content)).getChildAt(0);
        final float density = text.getResources().getDisplayMetrics().density;
        final int w = Math.min(Math.round(420 * density), Math.round(PROFILES[profile][0] * density) - Math.round(32 * density)), h = Math.round(PROFILES[profile][1] * density);
        layOut(root, w, h);
        final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        int left = 0, top = 0;
        for (View v = text; v != root; v = (View) v.getParent()) { left += v.getLeft(); top += v.getTop(); }
        final Rect box = new Rect(left, top, left + text.getWidth(), top + text.getHeight());
        // the panel's own paint in its padding just left of the text, on the text's row (the text view itself is transparent)
        final int back = bitmap.getPixel(Math.max(0, box.left - 4), Math.min(h - 1, box.top + box.height() / 2));
        assertEquals(where + ": the sampled panel pixel is opaque (box " + box + ")", 255, android.graphics.Color.alpha(back));
        final double a = luminance(text.getCurrentTextColor()), b = luminance(back);
        final double ratio = (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
        assertTrue(where + ": text colour " + Integer.toHexString(text.getCurrentTextColor()) + " on panel " + Integer.toHexString(back) + " has contrast " + ratio, ratio >= 4.5);
        assertTrue(where + ": the state text is shown and not empty", shown(text) && text.getText().length() > 0 && text.getHeight() > 0 && text.getWidth() > 0);
    }
    private static double luminance(int color) {
        double[] c = {android.graphics.Color.red(color) / 255.0, android.graphics.Color.green(color) / 255.0, android.graphics.Color.blue(color) / 255.0};
        for (int i = 0; i < 3; i++) c[i] = c[i] <= 0.03928 ? c[i] / 12.92 : Math.pow((c[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    public static final class UnreadableNotices extends AboutActivity {
        @Override String readNotice(String path) { return null; }
    }
    public static final class NoNotices extends AboutActivity {
        @Override java.util.List<String> noticeAssets() { return java.util.List.of(); }
    }

    @Test public void expandedLicenceKeepsClosePinnedAtEveryScrollPosition() throws Exception {
        for (var skin : Appearance.Skin.values()) for (var mode : MODES) for (String locale : LOCALES)
            for (int[] profile : new int[][]{{411,891,1},{411,891,2},{891,411,2},{320,480,2}}) {
                RuntimeEnvironment.setQualifiers(locale+"-w"+profile[0]+"dp-h"+profile[1]+"dp-"+(profile[0]>profile[1]?"land":"port")+"-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(profile[2]);
                assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(mode)));
                final var controller=Robolectric.buildActivity(AboutActivity.class,new Intent(application,AboutActivity.class)).setup();
                try {
                    final var screen=controller.get(); openNotices(screen); final Dialog dialog=ShadowDialog.getLatestDialog();
                    final View decor=dialog.getWindow().getDecorView();
                    final float density=screen.getResources().getDisplayMetrics().density;
                    int w=Math.round(Math.min(420,profile[0]-32)*density),h=Math.round((profile[1]-48)*density);
                    final ScrollView scroll=dialog.findViewById(R.id.about_notices_scroll);
                    final ViewGroup list=dialog.findViewById(R.id.about_notices_list);
                    final View close=dialog.findViewById(R.id.about_dialog_close);
                    assertNotNull(scroll); assertTrue(list.getChildCount()>0);
                    list.getChildAt(0).findViewById(R.id.about_notice_header).performClick();
                    for(int pass=0;pass<4;pass++){decor.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.AT_MOST));decor.layout(0,0,w,decor.getMeasuredHeight());org.robolectric.shadows.ShadowLooper.idleMainLooper();}
                    assertTrue("dialog respects available height",decor.getHeight()<=h);
                    assertTrue("text retains a scrolling viewport",scroll.getHeight()>=48*density);
                    int[] fixed=new int[2];close.getLocationOnScreen(fixed);
                    assertTrue(close.getHeight()>=48*density-1);
                    final Rect visible=new Rect();assertTrue(close.getGlobalVisibleRect(visible));assertTrue("whole Close target visible before scrolling",visible.height()>=close.getHeight()-1);
                    int range=Math.max(0,scroll.getChildAt(0).getHeight()-scroll.getHeight());assertTrue("real bundled licence overflows",range>0);
                    for(int y:new int[]{0,range/2,range}) {scroll.scrollTo(0,y);org.robolectric.shadows.ShadowLooper.idleMainLooper();int[] at=new int[2];close.getLocationOnScreen(at);assertArrayEquals("Close does not scroll with licence",fixed,at);assertTrue(close.getGlobalVisibleRect(visible));assertTrue(visible.height()>=close.getHeight()-1);}
                    close.performClick();assertFalse(dialog.isShowing());assertNull(Shadows.shadowOf(screen).getNextStartedActivity());
                } finally {controller.pause().stop().destroy();}
            }
    }

    @Test public void licenceNoticesShowExactlyTheBundledFilesAndTellTheTruthWhenUnreadable() throws Exception {
        final TreeMap<String, byte[]> shipped = shippedNotices();
        for (String required : MANDATORY_NOTICES) assertTrue(required + " is among the licence texts", shipped.containsKey(required));
        for (String locale : LOCALES) for (var skin : Appearance.Skin.values()) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(AboutActivity.class, new Intent(application, AboutActivity.class)).setup();
            try {
                final AboutActivity screen = controller.get();
                final String name = skin + "-" + locale;
                assertEquals(name + ": the screen lists exactly the shipped files", new ArrayList<>(shipped.keySet()), screen.noticeAssets());
                final View credits = screen.findViewById(R.id.about_credits);
                if (credits != null) { credits.performClick(); byName(ShadowDialog.getLatestDialog(), "about_notices").performClick(); } else byName(screen, "about_notices").performClick();
                final Dialog dialog = ShadowDialog.getLatestDialog();
                final ViewGroup list = (ViewGroup) byName(dialog, "about_notices_list");
                assertEquals(name, shipped.size(), list.getChildCount());
                assertEquals(name + ": the intro says the list is not exhaustive", screen.getString(named(screen, "string", "about_notices_intro")), ((TextView) byName(dialog, "about_notices_intro")).getText().toString());
                int index = 0;
                for (var entry : shipped.entrySet()) {
                    final ViewGroup row = (ViewGroup) list.getChildAt(index++);
                    final View header = byName(row, "about_notice_header");
                    assertNoticeState(name + " " + entry.getKey(), screen, list, row, false);
                    header.performClick();
                    assertNoticeState(name + " " + entry.getKey(), screen, list, row, true);
                    final TextView body = (TextView) byName(row, "about_notice_text");
                    assertEquals(name + " " + entry.getKey() + ": read-only text equals the bundled bytes", new String(entry.getValue(), StandardCharsets.UTF_8), body.getText().toString());
                    for (int other = 0; other < list.getChildCount(); other++)
                        assertEquals(name + ": one open at a time", other == index - 1 ? View.VISIBLE : View.GONE, byName(list.getChildAt(other), "about_notice_text").getVisibility());
                }
                // accessibility actions go through the same owner: EXPAND opens (closing the one open), COLLAPSE closes, a repeat is refused
                final ViewGroup first = (ViewGroup) list.getChildAt(0), second = (ViewGroup) list.getChildAt(1);
                final View firstHeader = byName(first, "about_notice_header"), secondHeader = byName(second, "about_notice_header");
                assertTrue(name + ": EXPAND opens the first", firstHeader.performAccessibilityAction(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_EXPAND, null));
                assertNoticeState(name + " expand action", screen, list, first, true);
                assertFalse(name + ": a repeated EXPAND changes nothing", firstHeader.performAccessibilityAction(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_EXPAND, null));
                assertTrue(name + ": EXPAND on another opens it", secondHeader.performAccessibilityAction(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_EXPAND, null));
                assertNoticeState(name + " second expanded", screen, list, second, true);
                assertNoticeState(name + " first collapsed by the second", screen, list, first, false);
                assertTrue(name + ": COLLAPSE closes it", secondHeader.performAccessibilityAction(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_COLLAPSE, null));
                assertNoticeState(name + " second collapsed", screen, list, second, false);
                assertNull(name + ": viewing a notice starts nothing", Shadows.shadowOf(screen).getNextStartedActivity());
            } finally { controller.pause().stop().destroy(); }
        }
        for (var skin : Appearance.Skin.values()) for (var mode : MODES) for (String locale : LOCALES) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            final var selected = Appearance.defaults().select(skin).mode(mode);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final String name = skin + "-" + mode + "-" + locale;
            final var unreadable = Robolectric.buildActivity(UnreadableNotices.class, new Intent(application, UnreadableNotices.class)).setup();
            try {
                final var screen = unreadable.get();
                openNotices(screen);
                final Dialog dialog = ShadowDialog.getLatestDialog();
                final ViewGroup list = (ViewGroup) byName(dialog, "about_notices_list");
                final ViewGroup first = (ViewGroup) list.getChildAt(0);
                byName(first, "about_notice_header").performClick();
                final TextView body = (TextView) byName(first, "about_notice_text");
                assertEquals(name, screen.getString(named(screen, "string", "about_notice_unavailable")), body.getText().toString());
                assertNoticeState(name + " unreadable", screen, list, first, true);
                assertReadableOnPanel(name + " unreadable notice", dialog, body, 0);
            } finally { unreadable.pause().stop().destroy(); }
            final var empty = Robolectric.buildActivity(NoNotices.class, new Intent(application, NoNotices.class)).setup();
            try {
                final var screen = empty.get();
                openNotices(screen);
                final Dialog dialog = ShadowDialog.getLatestDialog();
                final ViewGroup list = (ViewGroup) byName(dialog, "about_notices_list");
                assertEquals(name, 1, list.getChildCount());
                final TextView none = (TextView) list.getChildAt(0);
                assertEquals(name, screen.getString(named(screen, "string", "about_notices_none")), none.getText().toString());
                // N-2: the empty state claims only the selected set, never that the build bundles no notices at all
                assertEquals(name + ": truthful empty wording", EMPTY_NOTICES.get(locale), none.getText().toString());
                assertReadableOnPanel(name + " empty list", dialog, none, 0);
            } finally { empty.pause().stop().destroy(); }
        }
    }

    /** This host has no installed external browser; the current owner uses its explicit in-app fallback. */
    private static void assertOfflineFallback(Intent intent, String url, boolean tor) {
        assertNotNull(intent);
        assertEquals(crypto.crab.app.purl.ui.web.ExplicitVisitActivity.class.getName(), intent.getComponent().getClassName());
        assertEquals(url, intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertEquals(tor, intent.getBooleanExtra(crypto.crab.app.purl.ui.web.ExplicitVisitActivity.WITH_TOR, !tor));
    }

    private static final java.util.Map<String, String> EMPTY_NOTICES = java.util.Map.of(
            "en", "No selected notices are available.",
            "es", "No hay avisos seleccionados disponibles.",
            "cs", "Žádný vybraný licenční text není dostupný.",
            "ru", "Выбранные тексты лицензий недоступны.");

    /** Clear reaches the notices from its credits dialog, Zorro from its credits panel. */
    private static void openNotices(AboutActivity screen) {
        final View credits = screen.findViewById(R.id.about_credits);
        if (credits != null) { credits.performClick(); byName(ShadowDialog.getLatestDialog(), "about_notices").performClick(); }
        else byName(screen, "about_notices").performClick();
    }

    @Test public void anOpenCreditsOrNoticesDialogSurvivesRecreationAndStaysClosedWhenClosed() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(AboutActivity.class, new Intent(application, AboutActivity.class)).setup();
            try {
                final boolean clear = controller.get().findViewById(R.id.about_credits) != null;
                if (clear) {
                    controller.get().findViewById(R.id.about_credits).performClick();
                    final Dialog before = ShadowDialog.getLatestDialog();
                    assertTrue(before.isShowing());
                    controller.recreate();
                    final Dialog after = ShadowDialog.getLatestDialog();
                    assertNotSame(before, after);
                    assertTrue(skin + ": the credits dialog is back after recreation", after.isShowing() && after.findViewById(R.id.about_credits_body) != null);
                    soft("FLAG_SECURE on dialog windows", () -> assertSecure(skin + " restored credits", after));
                    assertNull(skin + ": recreation starts no visit", Shadows.shadowOf(controller.get()).getNextStartedActivity());
                    after.findViewById(R.id.about_dialog_close).performClick();
                    controller.recreate();
                    final Dialog closed = ShadowDialog.getLatestDialog();
                    assertFalse(skin + ": closed credits stay closed", closed != null && closed.isShowing() && closed.findViewById(R.id.about_credits_body) != null);
                    assertNull(skin + ": closed state starts no visit", Shadows.shadowOf(controller.get()).getNextStartedActivity());
                    controller.get().findViewById(R.id.about_credits).performClick();
                    byName(ShadowDialog.getLatestDialog(), "about_notices").performClick();
                } else byName(controller.get(), "about_notices").performClick();
                final Dialog notices = ShadowDialog.getLatestDialog();
                assertTrue(notices.isShowing());
                byName((ViewGroup) ((ViewGroup) byName(notices, "about_notices_list")).getChildAt(0), "about_notice_header").performClick();
                controller.recreate();
                final Dialog restored = ShadowDialog.getLatestDialog();
                assertNotSame(notices, restored);
                assertTrue(skin + ": the notices dialog is back", restored.isShowing() && byName(restored, "about_notices_list") != null);
                final ViewGroup restoredList = (ViewGroup) byName(restored, "about_notices_list");
                for (int i = 0; i < restoredList.getChildCount(); i++)
                    assertNoticeState(skin + ": restored notice " + i + " comes back collapsed", controller.get(), restoredList, (ViewGroup) restoredList.getChildAt(i), false);
                soft("FLAG_SECURE on dialog windows", () -> assertSecure(skin + " restored notices", restored));
                assertNull(skin + ": nothing started by restoring", Shadows.shadowOf(controller.get()).getNextStartedActivity());
                restored.findViewById(R.id.about_dialog_close).performClick();
                controller.recreate();
                final Dialog gone = ShadowDialog.getLatestDialog();
                assertFalse(skin + ": closed notices stay closed", gone != null && gone.isShowing() && byName(gone, "about_notices_list") != null);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void anOpenDialogSurvivesRecreationAndNothingIsReplayed() throws Exception {
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(AboutActivity.class, new Intent(application, AboutActivity.class)).setup();
            try {
                controller.get().findViewById(R.id.about_more_apps).performClick();
                final Dialog before = ShadowDialog.getLatestDialog();
                assertTrue(before.isShowing());
                controller.recreate();
                final Dialog after = ShadowDialog.getLatestDialog();
                assertNotSame(before, after);
                assertTrue(skin + ": the same dialog is back after recreation", after.isShowing() && after.findViewById(R.id.about_apps_list) != null);
                assertNull(skin + ": recreation starts no external visit", Shadows.shadowOf(controller.get()).getNextStartedActivity());
                after.findViewById(R.id.about_dialog_close).performClick();
                controller.recreate();
                final Dialog closed = ShadowDialog.getLatestDialog();
                assertFalse(skin + ": a closed dialog stays closed", closed != null && closed.isShowing());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void openDialogsRemainReadableAcrossNarrowWideAndShortRecreation() throws Exception {
        final File dir=new File("build/actual-about-resize-renders"); assertTrue(dir.isDirectory()||dir.mkdirs());
        for(Appearance.Skin skin:Appearance.Skin.values()) for(int font:new int[]{1,2}) for(String kind:new String[]{"apps","notices","credits"}) {
            if(kind.equals("credits")&&skin==Appearance.Skin.ZORRO) continue; // credits are inline in E
            assertTrue(SharedPreferencesUtils.setAppLanguage(application,"ru"));
            RuntimeEnvironment.setQualifiers("ru-w320dp-h480dp-port-notnight-xhdpi");RuntimeEnvironment.setFontScale(font);
            assertTrue(SharedPreferencesUtils.updateAppearance(application,old->Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT)));
            var controller=Robolectric.buildActivity(AboutActivity.class,new Intent(application,AboutActivity.class)).setup();
            try {
                if(kind.equals("apps")) controller.get().findViewById(R.id.about_more_apps).performClick();
                else if(kind.equals("notices")) openNotices(controller.get());
                else controller.get().findViewById(R.id.about_credits).performClick();
                for(int[] size:new int[][]{{600,800},{900,600},{800,360},{320,480}}) {
                    final Dialog before=ShadowDialog.getLatestDialog();assertTrue(before.isShowing());
                    RuntimeEnvironment.setQualifiers("ru-w"+size[0]+"dp-h"+size[1]+"dp-"+(size[0]>size[1]?"land":"port")+"-notnight-xhdpi");RuntimeEnvironment.setFontScale(font);
                    controller.recreate();final AboutActivity screen=controller.get();
                    final Dialog dialog=ShadowDialog.getLatestDialog();
                    final String tag=skin+"-"+kind+"-"+size[0]+"x"+size[1]+"-font"+font*100;
                    assertNotSame(tag+": restored dialog",before,dialog);assertTrue(tag,dialog.isShowing());
                    assertNull(tag+": no action replay",Shadows.shadowOf(screen).getNextStartedActivity());
                    final int contentId=kind.equals("apps")?R.id.about_apps_list:kind.equals("credits")?R.id.about_credits_body:named(screen,"id","about_notices_list");
                    assertNotNull(tag+": same content",dialog.findViewById(contentId));
                    final float density=screen.getResources().getDisplayMetrics().density;
                    final int w=Math.min(Math.round(420*density),Math.round((size[0]-32)*density)),h=Math.round(size[1]*density);
                    final View panel=((ViewGroup)dialog.getWindow().findViewById(android.R.id.content)).getChildAt(0);
                    final ScrollView root=panel instanceof ScrollView sv?sv:dialog.findViewById(R.id.about_notices_scroll);
                    // Measure the complete dialog window before reachability; expanding only its child for a diagnostic
                    // full-content PNG changes the ScrollView's measured range and is not a window traversal.
                    final View decor=dialog.getWindow().getDecorView();
                    for(int pass=0;pass<5;pass++) {
                        decor.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.AT_MOST));
                        decor.layout(0,0,w,decor.getMeasuredHeight());
                        org.robolectric.shadows.ShadowLooper.idleMainLooper();
                    }
                    if(kind.equals("credits")) {
                        final int wanted=size[0]<=360?android.view.Gravity.CENTER_HORIZONTAL:android.view.Gravity.START;
                        final TextView body=dialog.findViewById(R.id.about_credits_body);
                        assertEquals(tag+": compact alignment",wanted,body.getGravity()&android.view.Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK);
                        root.scrollTo(0,0);
                        draw(new File(dir,tag+"-initial.png"),decor,decor.getWidth(),decor.getHeight(),screen);
                    }
                    final View close=dialog.findViewById(R.id.about_dialog_close);
                    close.requestRectangleOnScreen(new Rect(0,0,close.getWidth(),close.getHeight()),true);
                    final Rect visible=new Rect();assertTrue(tag+": close reachable",close.getGlobalVisibleRect(visible));
                    draw(new File(dir,tag+".png"),decor,decor.getWidth(),decor.getHeight(),screen);
                    final List<View> boundedViews=new ArrayList<>();collect(root,boundedViews);
                    for(View child:boundedViews) if(child instanceof MaterialButton button&&shown(button)) {
                        assertText(tag+": bounded button",button);
                        assertNoMidWordBreak(tag+": bounded button",button);
                        assertButtonWordsFit(tag+": bounded button",button);
                        final Layout textLayout=button.getLayout();
                        for(int line=0;line<textLayout.getLineCount();line++) assertTrue(tag+": bounded button line fits "+button.getText(),textLayout.getLineWidth(line)<=textLayout.getWidth()+1);
                        assertEquals(tag+": bounded button keeps every character",button.getText().length(),textLayout.getLineEnd(textLayout.getLineCount()-1));
                    }
                    assertTrue(tag+": full close target "+visible+" expected="+close.getHeight(),visible.height()>=close.getHeight()-1);
                    // Only after checking the real bounded viewport, use the existing full-content helper for text/target bounds.
                    root.scrollTo(0,0); int full=Math.max(h,root.getChildAt(0).getHeight());boolean settled=false;
                    for(int pass=0;pass<10&&!settled;pass++) {
                        layOut(root,w,full);int next=Math.max(h,root.getChildAt(0).getHeight());settled=next==full;full=next;
                    }
                    assertTrue(tag+": full content converges",settled);layOut(root,w,full);assertWindow(tag,root,w,full);
                    if(kind.equals("credits")) draw(new File(dir,tag+"-full.png"),root,w,full,screen);
                }
                ShadowDialog.getLatestDialog().findViewById(R.id.about_dialog_close).performClick();controller.recreate();
                assertFalse("closed dialog stays closed",ShadowDialog.getLatestDialog().isShowing());
            } finally {controller.pause().stop().destroy();}
        }
    }

    @Test public void compactCreditsActionIsCompleteInEveryLanguage() throws Exception {
        for(String locale:LOCALES) for(int font:new int[]{1,2}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application,locale));
            RuntimeEnvironment.setQualifiers(locale+"-w320dp-h480dp-port-notnight-xhdpi");RuntimeEnvironment.setFontScale(font);
            assertTrue(SharedPreferencesUtils.updateAppearance(application,old->Appearance.defaults().select(Appearance.Skin.CLEAR).mode(Appearance.Mode.LIGHT)));
            final var controller=Robolectric.buildActivity(AboutActivity.class,new Intent(application,AboutActivity.class)).setup();
            try {
                controller.get().findViewById(R.id.about_credits).performClick();final Dialog dialog=ShadowDialog.getLatestDialog();
                final View decor=dialog.getWindow().getDecorView();final float density=controller.get().getResources().getDisplayMetrics().density;
                final int w=Math.round(288*density),h=Math.round(480*density);
                for(int pass=0;pass<5;pass++) {
                    decor.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.AT_MOST));
                    decor.layout(0,0,w,decor.getMeasuredHeight());org.robolectric.shadows.ShadowLooper.idleMainLooper();
                }
                final MaterialButton action=dialog.findViewById(R.id.about_notices);final String tag=locale+"-"+font;
                assertText(tag,action);assertNoMidWordBreak(tag,action);assertButtonWordsFit(tag,action);
                final Layout layout=action.getLayout();
                assertEquals(tag+": complete action text",action.getText().length(),layout.getLineEnd(layout.getLineCount()-1));
                for(int line=0;line<layout.getLineCount();line++) assertTrue(tag+": whole line",layout.getLineWidth(line)<=layout.getWidth()+1);
                assertTrue(tag+": full touch target",action.getHeight()>=Math.round(48*density)-1);
                action.performClick();assertNotSame(dialog,ShadowDialog.getLatestDialog());
                assertNotNull(tag+": original notices still open",byName(ShadowDialog.getLatestDialog(),"about_notices_list"));
                assertNull(tag+": no external action",Shadows.shadowOf(controller.get()).getNextStartedActivity());
            } finally {controller.pause().stop().destroy();}
        }
    }
}
