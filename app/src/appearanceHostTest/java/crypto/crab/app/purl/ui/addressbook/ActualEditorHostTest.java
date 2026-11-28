package crypto.crab.app.purl.ui.addressbook;

import android.app.Application;
import android.app.Dialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/**
 * The Add/Edit saved link screen through the REAL {@link AddressBookDetailActivity}: production onCreate, AppearanceActivity skin
 * selection and command binding, the production listeners, dialog and saved-state restoration. Only the two READ seams
 * ({@code readRecord}, {@code readTopics}) may answer with immutable synthetic detached records/topics; every write (Save, Delete)
 * goes to the production DAO, which fails for real on the host (Realm is not initialised), so the failure states are genuine and no
 * success is faked. The conflict appearance is entered through the production saved-state restoration path with a synthetic bundle
 * (the CONFLICT/MISSING DAO results and real commits are device-only evidence). User commands go through press(), which requires
 * the control to be visible, enabled and clickable; a direct listener call on a disabled control is marked as such. Host pixels prove no runtime, IME, inset or TalkBack fact.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualEditorHostTest {
    enum Source { RECORD, MISSING, REAL_STORAGE }
    static volatile Source source = Source.RECORD;
    static volatile UrlRecord fixture;
    static final List<String> TOPICS = List.of("News", "Privacy", "Shopping");

    /** Same production screen; only where the read-only record and topics come from differs. */
    public static final class SyntheticEditorActivity extends AddressBookDetailActivity {
        @Override UrlRecord readRecord(String url) {
            if (source == Source.REAL_STORAGE) return super.readRecord(url);
            if (source == Source.MISSING || fixture == null || !fixture.url.equals(url)) return null;
            final var copy = new UrlRecord(); // detached, like the DAO's copyFromRealm
            copy.url = fixture.url; copy.name = fixture.name; copy.topic = fixture.topic; copy.description = fixture.description; copy.timestamp = fixture.timestamp;
            return copy;
        }
        @Override List<String> readTopics() {
            if (source == Source.REAL_STORAGE) return super.readTopics();
            final List<String> topics = new ArrayList<>();
            topics.add(null); topics.add(""); topics.addAll(TOPICS); // stored "no topic" values are never offered
            return topics;
        }
    }

    static final String INVALID = "theguardian.com/technology/2026/oct/19/android-privacy-trackers";
    static final String TOR_BLOG = "https://blog.torproject.org/";
    static final String I2P = "http://synthetic-site.i2p/";
    static final long SAVED_AT = 1_760_875_500_000L;

    static UrlRecord record(String url, String name, String topic, String description) {
        final var value = new UrlRecord();
        value.url = url; value.name = name; value.topic = topic; value.description = description; value.timestamp = SAVED_AT;
        return value;
    }

    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {600,800,1}, {600,800,2}, {900,600,2}, {800,360,2}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide", "fold600", "fold600-font200", "wide-font200", "short-landscape-font200"};
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final Appearance.Mode[] MODES = {Appearance.Mode.LIGHT, Appearance.Mode.DARK};

    private interface Scene { void run(String name, ActivityController<SyntheticEditorActivity> controller, int profile) throws Exception; }

    private static File output(String leaf) {
        final File dir = new File("build/actual-editor-renders/" + leaf);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        return dir;
    }

    private static void configure(String locale, int p, Appearance.Skin skin, Appearance.Mode mode) {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (PROFILES[p][0] > PROFILES[p][1] ? "land" : "port") + "-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(PROFILES[p][2]);
        final var selected = Appearance.defaults().select(skin).mode(mode);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }

    private static Intent edit(String url) {
        final Application application = ApplicationProvider.getApplicationContext();
        return new Intent(application, SyntheticEditorActivity.class)
                .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, url).putExtra(AddressBookDetailActivity.EDIT_EXISTING, true);
    }

    private static void matrix(String leaf, String[] locales, int[] profiles, Appearance.Skin[] skins, Appearance.Mode[] modes,
                               java.util.function.Supplier<Intent> intent, Bundle restored, Scene scene) throws Exception {
        for (String locale : locales) for (int p : profiles) for (var skin : skins) for (var mode : modes) {
            configure(locale, p, skin, mode);
            final ActivityController<SyntheticEditorActivity> controller = Robolectric.buildActivity(SyntheticEditorActivity.class, intent.get());
            if (restored == null) controller.setup(); else controller.setup(new Bundle(restored));
            try {
                final String name = leaf + "-" + skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + PROFILE_NAMES[p];
                layOut(controller.get(), p);
                scene.run(name, controller, p);
            } finally { ShadowDialog.reset(); controller.pause().stop().destroy(); }
        }
    }

    // ---- geometry / drawing helpers (whole window, as AppearanceActivity.setContentView wrapped it) ----

    private static View root(AppearanceActivity screen) { return ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0); }
    private static int px(AppearanceActivity screen, int dp) { return Math.round(dp * screen.getResources().getDisplayMetrics().density); }
    private static void layOut(AppearanceActivity screen, int p) {
        final View root = root(screen);
        final int w = px(screen, PROFILES[p][0]), h = px(screen, PROFILES[p][1]);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }
    private static void draw(File dir, String name, View view, AppearanceActivity screen, int w, int h) throws Exception {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
        view.draw(canvas);
        try (var stream = new FileOutputStream(new File(dir, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally { bitmap.recycle(); }
    }
    /** The window as drawn, then the whole scrolled form (every control, as reached by scrolling) laid out at full height. */
    private static void render(String leaf, String name, AppearanceActivity screen, int p) throws Exception {
        layOut(screen, p);
        draw(output(leaf), name, root(screen), screen, px(screen, PROFILES[p][0]), px(screen, PROFILES[p][1]));
        final ScrollView scroll = screen.findViewById(R.id.editor_scroll);
        final View form = scroll.getChildAt(0);
        final int w = scroll.getWidth();
        form.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        form.layout(0, 0, w, form.getMeasuredHeight());
        draw(output(leaf + "-full"), name, form, screen, w, form.getMeasuredHeight());
        layOut(screen, p);
    }

    private static boolean shown(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null && view.getWidth() > 0 && view.getHeight() > 0;
    }
    private static Rect inWindow(View view) {
        final int[] at = new int[2];
        view.getLocationInWindow(at);
        return new Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
    }

    /**
     * Global checks for every visible view of the window: wholly inside the window horizontally; every TextView's text has real
     * glyphs, no ellipsis and no vertical clipping; every clickable control is a >=48dp target with an accessible name, and is either
     * wholly inside the visible window or inside the scrolled form (so scrolling reaches all of it, not just its top).
     */
    private static void assertWindow(String name, AppearanceActivity screen, int p) {
        final View root = root(screen);
        final ScrollView scroll = screen.findViewById(R.id.editor_scroll);
        final Rect window = inWindow(root);
        final Rect scrollBox = inWindow(scroll);
        final View form = scroll.getChildAt(0);
        final List<View> all = new ArrayList<>();
        collect(root, all);
        for (View view : all) {
            if (!shown(view)) continue;
            final Rect box = inWindow(view);
            final String where = name + ": " + describe(screen, view);
            assertTrue(where + " inside the window horizontally " + box + " / " + window, box.left >= window.left - 1 && box.right <= window.right + 1);
            final boolean inForm = isDescendant(view, form);
            ScrollView otherScroll=null;
            for(android.view.ViewParent parent=view.getParent();parent instanceof View;parent=parent.getParent())
                if(parent instanceof ScrollView found){otherScroll=found;break;}
            if (!inForm && otherScroll==null) assertTrue(where + " (outside any scroll) inside the window vertically " + box + " / " + window, box.top >= window.top - 1 && box.bottom <= window.bottom + 1);
            else if(inForm) assertTrue(where + " ends inside the scrolled form", relativeBottom(view, form) <= form.getHeight() + 1);
            else {
                Rect viewport=inWindow(otherScroll);
                assertTrue(where+": navigation viewport stays inside window",viewport.top>=window.top && viewport.bottom<=window.bottom);
                assertTrue(where+": navigation has a usable viewport",otherScroll.getHeight()>=px(screen,48));
                assertTrue(where+": navigation content remains reachable",relativeBottom(view,otherScroll.getChildAt(0))<=otherScroll.getChildAt(0).getHeight()+1);
            }
            if (view instanceof TextView text && !(view instanceof EditText) && text.getText().length() > 0) assertText(where, text);
            if (view instanceof MaterialButton button && button.getText().length() > 0) assertNoMidWordBreak(where, button);
            if (view.isClickable() && view.isFocusable() && !(view instanceof EditText)
                    && view.getImportantForAccessibility() != View.IMPORTANT_FOR_ACCESSIBILITY_NO) {
                assertTrue(where + " is a >=48dp target (" + view.getWidth() + "x" + view.getHeight() + ")",
                        view.getWidth() >= px(screen, 48) - 1 && view.getHeight() >= px(screen, 48) - 1);
                final CharSequence label = view.getContentDescription() != null ? view.getContentDescription()
                        : view instanceof TextView t ? t.getText() : null;
                assertTrue(where + " has an accessible name", label != null && label.toString().trim().length() > 0);
            }
        }
        if (!inScrollFits(scroll)) assertTrue(name + ": a form taller than its viewport scrolls", scroll.canScrollVertically(1) || scroll.getScrollY() > 0);
        assertTrue(name + ": the scroll viewport has real height", scrollBox.height() > px(screen, 120));
    }
    private static boolean inScrollFits(ScrollView scroll) { return scroll.getChildAt(0).getHeight() <= scroll.getHeight(); }
    private static int relativeBottom(View view, View ancestor) {
        int y = view.getHeight();
        for (View v = view; v != ancestor; v = (View) v.getParent()) y += v.getTop();
        return y;
    }
    private static boolean isDescendant(View view, View ancestor) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v == ancestor) return true;
        return false;
    }
    private static void collect(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
    }
    private static String describe(AppearanceActivity screen, View view) {
        String id = "";
        try { if (view.getId() != View.NO_ID) id = screen.getResources().getResourceEntryName(view.getId()); }
        catch (android.content.res.Resources.NotFoundException generated) { id = "#" + view.getId(); }
        return view.getClass().getSimpleName() + "#" + id + (view instanceof TextView t ? " '" + t.getText() + "'" : "");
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
        for (int line = 0; line < layout.getLineCount(); line++) assertEquals(where + " is not ellipsized", 0, layout.getEllipsisCount(line));
        assertTrue(where + " is not clipped vertically (" + layout.getHeight() + " + padding > " + text.getHeight() + ")",
                layout.getHeight() + text.getCompoundPaddingTop() + text.getCompoundPaddingBottom() <= text.getHeight() + 2);
    }

    /**
     * A button label wraps between words: no line ends inside a word (letter on both sides of the break, no hyphen), which is what
     * left the lone "ю" of "существующую" on its own line. Only button labels are held to this; URLs may break anywhere.
     */
    private static void assertNoMidWordBreak(String where, TextView button) {
        final Layout layout = button.getLayout();
        if (layout == null) return;
        final CharSequence value = layout.getText();
        for (int line = 0; line + 1 < layout.getLineCount(); line++) {
            final int end = layout.getLineEnd(line);
            if (end <= 0 || end >= value.length()) continue;
            final char before = value.charAt(end - 1), after = value.charAt(end);
            assertFalse(where + ": line " + (line + 1) + " breaks inside a word ('" + value.subSequence(layout.getLineStart(line), end) + "' / '"
                    + value.subSequence(end, layout.getLineEnd(line + 1)).toString().trim() + "')", Character.isLetter(before) && Character.isLetter(after));
        }
    }

    private static String text(View parent, int id) { return ((TextView) parent.findViewById(id)).getText().toString(); }
    private static String text(AppearanceActivity screen, int id) { return ((TextView) screen.findViewById(id)).getText().toString(); }
    private static void assertError(String name, AppearanceActivity screen, int id, int message) {
        final View view = screen.findViewById(id);
        assertTrue(name + ": error " + screen.getResources().getResourceEntryName(id) + " is shown", visible(view));
        assertEquals(name + ": error wording", screen.getString(message), text(screen, id));
    }
    private static void assertGone(String name, AppearanceActivity screen, int id) {
        assertFalse(name + ": " + screen.getResources().getResourceEntryName(id) + " is not shown", visible(screen.findViewById(id)));
    }
    /**
     * A command a user can actually press: visible, enabled and clickable, then its click. ({@code performClick} alone reaches the
     * listener even for a disabled button; real touch dispatch is exercised in {@link ActualEditorFalsificationHostTest}.)
     */
    private static void press(String name, View view) {
        assertTrue(name + ": pressable (visible, enabled, clickable)", visible(view) && view.isEnabled() && view.isClickable());
        view.performClick();
    }
    /** Visibility of the view and every ancestor (state check without a new layout pass). */
    private static boolean visible(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null;
    }

    // ---- Material field labels (drawn by the TextInputLayout itself, invisible to the TextView checks) ----

    /**
     * Test-only reflection into Material 1.14.0 ({@code TextInputLayout.collapsingTextHelper} and the private
     * {@code CollapsingTextHelper} state it fills while drawing). Any missing class, field or type fails the test, so a Material change
     * cannot silently turn this check into a pass. Production code reads nothing through reflection.
     */
    private static Object materialField(Object owner, String name) {
        try {
            Class<?> type = owner.getClass();
            while (type != null) {
                try {
                    final var field = type.getDeclaredField(name);
                    field.setAccessible(true);
                    return field.get(owner);
                } catch (NoSuchFieldException next) { type = type.getSuperclass(); }
            }
        } catch (ReflectiveOperationException | RuntimeException failure) { throw new AssertionError("Material field " + name + " is unreadable", failure); }
        throw new AssertionError("Material field " + name + " not found in " + owner.getClass());
    }

    /**
     * The label of every hint-enabled Material field as the field just drew it: the whole hint must be what is drawn, with no
     * ellipsis, in the state the field is in (expanded inside an empty field, collapsed on the border once it has text or focus).
     * Returns the number of labels checked; a line per label goes to {@code build/editor-russian-fixes/labels.tsv}.
     */
    private static int assertFieldLabels(String name, String state, AppearanceActivity screen) throws Exception {
        final List<View> all = new ArrayList<>();
        collect(root(screen), all);
        int checked = 0;
        for (View view : all) {
            if (!(view instanceof TextInputLayout field) || !shown(field) || !field.isHintEnabled() || field.getHint() == null) continue; // Zorro labels are TextViews
            final String hint = field.getHint().toString();
            final String where = name + " [" + state + "] " + describe(screen, field) + " label '" + hint + "'";
            assertTrue(where + ": a real label", hint.trim().length() > 0);
            final var bitmap = Bitmap.createBitmap(field.getWidth(), field.getHeight(), Bitmap.Config.ARGB_8888);
            field.draw(new Canvas(bitmap)); // fills the helper's drawn text and bounds from the real layout
            bitmap.recycle();
            final Object helper = materialField(field, "collapsingTextHelper");
            final boolean collapsed = !(Boolean) materialField(field, "hintExpanded");
            final Rect bounds = (Rect) materialField(helper, collapsed ? "collapsedBounds" : "expandedBounds");
            assertTrue(where + ": the label has real room " + bounds, bounds.width() > px(screen, 24));
            final CharSequence drawn;
            int ellipses = 0, lines = 1;
            if (collapsed) drawn = (CharSequence) materialField(helper, "textToDrawCollapsed");
            else {
                drawn = (CharSequence) materialField(helper, "textToDraw");
                final var layout = (android.text.StaticLayout) materialField(helper, "textLayout");
                if (layout != null) {
                    lines = layout.getLineCount();
                    for (int line = 0; line < lines; line++) ellipses += layout.getEllipsisCount(line);
                }
            }
            assertNotNull(where + ": drawn text known", drawn);
            labelFact(name, state, hint, collapsed, bounds, drawn, lines, ellipses);
            if (!hint.equals(drawn.toString()) || ellipses != 0) LABEL_FAILURES.add(where + ": drawn '" + drawn + "' (collapsed=" + collapsed + ", room " + bounds.width() + "px, ellipsized lines " + ellipses + ")");
            checked++;
        }
        return checked;
    }

    private static final List<String> LABEL_FAILURES = new ArrayList<>();

    private static void labelFact(String name, String state, String hint, boolean collapsed, Rect bounds, CharSequence drawn, int lines, int ellipses) throws Exception {
        final File dir = new File("build/editor-russian-fixes");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        try (var out = new java.io.FileWriter(new File(dir, "labels.tsv"), true)) {
            out.write(name + "\t" + state + "\t" + hint + "\t" + (collapsed ? "collapsed" : "expanded") + "\t" + bounds.width() + "\t" + drawn + "\t" + lines + "\t" + ellipses + "\n");
        }
    }

    // ---- the Delete confirmation ----

    private static Dialog openDelete(String name, AppearanceActivity screen) {
        assertTrue(name + ": Delete entry shown", shown(screen.findViewById(R.id.remove_address)));
        press(name, screen.findViewById(R.id.remove_address));
        ShadowLooper.idleMainLooper();
        final Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull(name + ": Delete opens the confirmation", dialog);
        assertTrue(name + ": confirmation showing", dialog.isShowing());
        return dialog;
    }
    private static Dialog openTopics(String name, AppearanceActivity screen) {
        View arrow = AppearanceActivity.isZorro(screen)
                ? screen.findViewById(R.id.saved_topic_arrow)
                : screen.findViewById(R.id.add_topic_layout)
                        .findViewById(com.google.android.material.R.id.text_input_end_icon);
        press(name, arrow);
        Dialog chooser = ShadowDialog.getLatestDialog();
        assertTrue(name + ": Topics chooser opened", chooser != null && chooser.isShowing());
        return chooser;
    }

    private static View topicOption(Dialog dialog, String name) {
        var views = new ArrayList<View>();
        collect(dialog.getWindow().getDecorView(), views);
        return views.stream().filter(view -> view instanceof TextView option
                && option.isClickable() && name.contentEquals(option.getText())).findFirst().orElse(null);
    }

    private static void renderDialog(String leaf, String name, Dialog dialog, AppearanceActivity screen, int p) throws Exception {
        final int width = Math.min(px(screen, 420), screen.getResources().getDisplayMetrics().widthPixels - px(screen, 32));
        assertEquals(name + ": dialog window capped at min(screen-32dp, 420dp)", width, dialog.getWindow().getAttributes().width);
        final View content = ((ViewGroup) dialog.findViewById(android.R.id.content)).getChildAt(0);
        var structure = new ArrayList<View>();
        collect(content, structure);
        var scrollers = structure.stream().filter(ScrollView.class::isInstance).map(ScrollView.class::cast).toList();
        assertEquals(name + ": one scrolling confirmation body", 1, scrollers.size());
        ScrollView scroll = scrollers.getFirst();
        assertTrue(name + ": original URL sits within the scrolling body",
                isDescendant(content.findViewById(R.id.editor_delete_url), scroll));
        final int h = px(screen, PROFILES[p][1]) - px(screen, 32);
        content.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        content.layout(0, 0, width, content.getMeasuredHeight());
        draw(output(leaf), name, content, screen, width, content.getMeasuredHeight());
        // Whole content at full height: both actions exist, are 48dp targets, and the texts are whole.
        final View inner = scroll.getChildAt(0);
        final int innerWidth = scroll.getWidth();
        assertTrue(name + ": scrolling body has a usable viewport", innerWidth > 0 && scroll.getHeight() > 0);
        inner.measure(View.MeasureSpec.makeMeasureSpec(innerWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        inner.layout(0, 0, innerWidth, inner.getMeasuredHeight());
        final List<View> all = new ArrayList<>();
        collect(inner, all);
        for (View view : all) {
            if (view.getVisibility() != View.VISIBLE || view.getWidth() == 0) continue;
            assertTrue(name + ": dialog " + describe(screen, view) + " inside the panel", view.getRight() <= inner.getWidth() + 1);
            if (view instanceof TextView t && t.getText().length() > 0) assertText(name + ": dialog " + describe(screen, view), t);
        }
        for (int id : new int[]{R.id.address_remove_yes, R.id.address_remove_no}) {
            View action = dialog.findViewById(id);
            assertFalse(name + ": dialog action stays outside the scroller", isDescendant(action, scroll));
            assertTrue(name + ": dialog action is a >=48dp target", action.getHeight() >= px(screen, 48) - 1);
            assertTrue(name + ": dialog action is inside the panel", inWindow(content).contains(inWindow(action)));
        }
        if (inner.getMeasuredHeight() > scroll.getHeight()) {
            assertTrue(name + ": the long confirmation can scroll to the remaining text", scroll.canScrollVertically(1));
            draw(output(leaf + "-full"), name, inner, screen, innerWidth, inner.getMeasuredHeight());
        }
    }

    // =====================================================================================================================
    // Visual matrix: both skins and modes, four locales, phone / 200% / compact 320x480 at 200% / wide, on the hardest states.
    // =====================================================================================================================

    /** The designed edit state: a saved legacy link that fails validation, existing topics, Save waiting with its reason. */
    @Test public void editorAndDeleteAtIntermediateAndShortWidths() throws Exception {
        source=Source.RECORD;fixture=record(INVALID,"Guardian – Android trackers","News","Read later");
        final List<String> issues=new ArrayList<>();LABEL_FAILURES.clear();
        matrix("responsive-continuation",LOCALES,new int[]{4,5,6,7},Appearance.Skin.values(),new Appearance.Mode[]{Appearance.Mode.LIGHT},()->edit(INVALID),null,(name,controller,p)->{
            var screen=controller.get();render("responsive-continuation",name,screen,p);
            try {
                assertWindow(name,screen,p);assertFieldLabels(name,"filled-invalid",screen);
                assertEquals(INVALID,text(screen,R.id.add_url));
                assertFalse(name+": invalid draft keeps Save disabled",screen.findViewById(R.id.add_save).isEnabled());
                assertEquals(name+": Copy contract",AppearanceActivity.isZorro(screen),screen.findViewById(R.id.add_clipboard).isEnabled());
                if (p == 7) {
                    assertEquals(name + ": the short-window footer follows the fields", screen.findViewById(R.id.editor_form),
                            screen.findViewById(R.id.add_footer).getParent());
                    ScrollView scroll = screen.findViewById(R.id.editor_scroll);
                    scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                    Rect save = new Rect();
                    View command = screen.findViewById(R.id.add_save);
                    assertTrue(name + ": Save fully reachable", command.getGlobalVisibleRect(save)
                            && save.height() >= command.getHeight() - 1);
                    draw(output("short-landscape-controls"), name, root(screen), screen,
                            px(screen, PROFILES[p][0]), px(screen, PROFILES[p][1]));
                    scroll.scrollTo(0, 0);
                }
                View settings=screen.findViewById(R.id.nav_settings);
                if(settings!=null && shown(settings)) {
                    settings.requestRectangleOnScreen(new Rect(0,0,settings.getWidth(),settings.getHeight()),true);
                    Rect visible=new Rect();assertTrue(name+": Settings is scroll-reachable",settings.getGlobalVisibleRect(visible));
                    assertTrue(name+": full Settings target is reachable",visible.height()>=settings.getHeight()-1);
                }
            }catch(AssertionError failure){issues.add(failure.getMessage());}
            Dialog dialog=openDelete(name,screen);
            try {renderDialog("responsive-delete",name,dialog,screen,p);}
            catch(AssertionError failure){issues.add(failure.getMessage());}
            dialog.cancel();ShadowLooper.idleMainLooper();
            assertEquals(name+": cancelling keeps draft",INVALID,text(screen,R.id.add_url));
            assertFalse(name+": cancelling stays in editor",screen.isFinishing());
        });
        issues.addAll(LABEL_FAILURES);assertTrue(String.join("\n",issues),issues.isEmpty());
    }

    @Test public void editWithInvalidLinkMatchesTheDesignedStateInEveryProfile() throws Exception {
        source = Source.RECORD;
        fixture = record(INVALID, "Guardian – Android trackers", "News", "Read later; cleaned of utm_*");
        matrix("edit-invalid", LOCALES, new int[]{0, 1, 2, 3}, Appearance.Skin.values(), MODES, () -> edit(INVALID), null, (name, controller, p) -> {
            final var screen = controller.get();
            final boolean zorro = AppearanceActivity.isZorro(screen);
            assertEquals(name + ": Edit title", screen.getString(R.string.editor_title_edit), text(screen, R.id.label));
            assertEquals(name + ": window title names the screen", screen.getString(R.string.editor_title_edit), screen.getTitle().toString());
            assertError(name, screen, R.id.add_url_error, R.string.error_add_not_valid_url);
            final TextInputLayout url = screen.findViewById(R.id.add_url_layout);
            final int errorColor = screen.getColor(zorro ? R.color.e_cut_text : R.color.b_error);
            assertEquals(name + ": link field draws the error stroke", errorColor, url.getBoxStrokeColor());
            assertTrue(name + ": error stroke is heavier than normal", url.getBoxStrokeWidth() >= px(screen, 2));
            if (zorro) {
                assertTrue(name + ": E warning row", shown(screen.findViewById(R.id.add_url_error_row)));
                assertEquals(name + ": E URL label turns cut colour", errorColor, ((TextView) screen.findViewById(R.id.add_url_label)).getCurrentTextColor());
            } else assertTrue(name + ": B end error mark", url.isEndIconVisible());
            final MaterialButton save = screen.findViewById(R.id.add_save);
            assertFalse(name + ": Save waits while the link is invalid", save.isEnabled());
            assertEquals(name + ": Save reason", screen.getString(zorro ? R.string.editor_save_reason_zorro : R.string.editor_save_reason_clear), text(screen, R.id.add_save_reason));
            assertTrue(name + ": Save reason shown", shown(screen.findViewById(R.id.add_save_reason)));
            assertEquals(name + ": Visit availability (B locks, E stays)", zorro, screen.findViewById(R.id.add_visit).isEnabled());
            assertEquals(name + ": Copy availability (B locks, E stays)", zorro, screen.findViewById(R.id.add_clipboard).isEnabled());
            assertEquals(name + ": destination from the visible link", screen.getString(R.string.destination_unknown), text(screen, R.id.address_destination));
            assertEquals(name + ": the exact topic is displayed", "News", text(screen, R.id.add_topic));
            Dialog topics = openTopics(name, screen);
            for (String topic : TOPICS) assertNotNull(name + ": option " + topic, topicOption(topics, topic));
            topics.dismiss();
            assertEquals(name + ": dismiss keeps topic", "News", text(screen, R.id.add_topic));
            assertTrue(name + ": Saved time shown in Edit", text(screen, R.id.address_meta).contains(
                    crypto.crab.app.purl.utils.TextUtils.DD_MM_YY_HH_MM_DATE_FORMAT.format(new java.util.Date(SAVED_AT))));
            boolean scrollsWithForm = screen.findViewById(R.id.editor_form)
                    == screen.findViewById(R.id.add_footer).getParent();
            assertEquals(name + ": the compact large-text profile scrolls the footer with the form",
                    p == 2, scrollsWithForm);
            final View rail = screen.findViewById(R.id.nav_saved);
            if (!zorro && p == 3) {
                assertTrue(name + ": wide rail shown", shown(rail));
                assertTrue(name + ": Saved is the selected destination", rail.isSelected());
                assertEquals(name + ": rail state", screen.getString(R.string.appearance_selected), rail.getStateDescription().toString());
            } else if (rail != null) assertFalse(name + ": no rail on phones", shown(rail));
            assertWindow(name, screen, p);
            render("edit-invalid", name, screen, p);
            if (p == 2) {
                ScrollView scroll = screen.findViewById(R.id.editor_scroll);
                scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                Rect visible = new Rect();
                assertTrue(name + ": the full Save target is reachable",
                        save.getGlobalVisibleRect(visible) && visible.height() >= save.getHeight() - 1);
                draw(output("compact-editor-controls"), name, root(screen), screen,
                        px(screen, PROFILES[p][0]), px(screen, PROFILES[p][1]));
                scroll.scrollTo(0, 0);
            }
            final Dialog dialog = openDelete(name, screen);
            assertEquals(name + ": dialog shows the saved URL", INVALID, text(dialog.getWindow().getDecorView(), R.id.editor_delete_url));
            renderDialog("delete", name, dialog, screen, p);
            press(name, dialog.findViewById(R.id.address_remove_no));
            assertFalse(name + ": Cancel closes", dialog.isShowing());
        });
    }

    /** A Save refused because the URL already belongs to another record, entered through the production restoration path. */
    @Test public void conflictBannerKeepsTheDraftAndOffersTheExistingRecordInEveryProfile() throws Exception {
        source = Source.RECORD;
        fixture = null;
        final Bundle state = conflictState();
        matrix("conflict", LOCALES, new int[]{0, 1, 2, 3}, Appearance.Skin.values(), MODES, () -> edit("https://example.invalid/tor-blog-old"), state, (name, controller, p) -> {
            final var screen = controller.get();
            final boolean zorro = AppearanceActivity.isZorro(screen);
            assertError(name, screen, R.id.address_storage_error, R.string.saved_ui_conflict_body);
            assertEquals(name + ": banner title", screen.getString(R.string.editor_not_saved), text(screen, R.id.address_storage_title));
            assertTrue(name + ": banner shown", shown(screen.findViewById(R.id.address_storage_card)));
            assertTrue(name + ": open existing shown", shown(screen.findViewById(R.id.address_open_existing)));
            assertEquals(name + ": draft kept", "Tor blog", text(screen, R.id.add_name));
            assertEquals(name + ": draft URL kept", TOR_BLOG, text(screen, R.id.add_url));
            assertTrue(name + ": Save available again", screen.findViewById(R.id.add_save).isEnabled());
            assertGone(name, screen, R.id.add_save_reason_row);
            assertEquals(name + ": destination", screen.getString(R.string.destination_web), text(screen, R.id.address_destination));
            assertEquals(name + ": Save label", screen.getString(R.string.saved_ui_save), ((MaterialButton) screen.findViewById(R.id.add_save)).getText().toString());
            assertWindow(name, screen, p);
            render("conflict", name, screen, p);
        });
    }

    static Bundle conflictState() {
        final Bundle state = new Bundle();
        state.putBoolean("bookmark.edit", true);
        state.putString("bookmark.originalUrl", "https://example.invalid/tor-blog-old");
        state.putString("bookmark.originalName", "Tor blog (old)");
        state.putBoolean("bookmark.available", true);
        state.putLong("bookmark.timestamp", SAVED_AT);
        state.putString("bookmark.name", "Tor blog");
        state.putString("bookmark.topic", "Privacy");
        state.putString("bookmark.url", TOR_BLOG);
        state.putString("bookmark.description", "");
        state.putInt("bookmark.storageError", R.string.address_book_url_conflict);
        state.putString("bookmark.conflictUrl", TOR_BLOG);
        state.putInt("bookmark.nameError", 0);
        state.putInt("bookmark.urlError", 0);
        return state;
    }

    /** Add with nothing typed, then Save: the original required-field errors (name + link), drawn in every profile. */
    @Test public void addRequiredErrorsInEveryProfile() throws Exception {
        source = Source.RECORD;
        fixture = null;
        final Application application = ApplicationProvider.getApplicationContext();
        matrix("add-required", LOCALES, new int[]{0, 1, 2, 3}, Appearance.Skin.values(), MODES, () -> new Intent(application, SyntheticEditorActivity.class), null, (name, controller, p) -> {
            final var screen = controller.get();
            assertEquals(name + ": Add title", screen.getString(R.string.editor_title_add), text(screen, R.id.label));
            for (int id : new int[]{R.id.add_visit, R.id.add_clipboard, R.id.remove_address}) assertGone(name, screen, id);
            assertTrue(name + ": Save available", screen.findViewById(R.id.add_save).isEnabled());
            press(name, screen.findViewById(R.id.add_save));
            assertFalse(name + ": nothing saved, editor stays", screen.isFinishing());
            assertError(name, screen, R.id.add_name_error, R.string.error_add_empty_name);
            assertError(name, screen, R.id.add_url_error, R.string.error_add_empty_url);
            layOut(screen, p);
            assertWindow(name, screen, p);
            render("add-required", name, screen, p);
        });
    }

    /**
     * Material labels in Add (B Clear): empty (expanded inside the field), after Save with nothing typed (error state) and once every
     * field has text (collapsed on the border), for every locale, the four profiles and both modes. Zorro draws its labels as
     * TextViews (checked by assertWindow) and has no Material hint, so only B contributes labels here.
     */
    @Test public void materialFieldLabelsAreWholeInEveryLocaleProfileAndState() throws Exception {
        source = Source.RECORD;
        fixture = null;
        final Application application = ApplicationProvider.getApplicationContext();
        LABEL_FAILURES.clear();
        matrix("labels", LOCALES, new int[]{0, 1, 2, 3}, Appearance.Skin.values(), MODES, () -> new Intent(application, SyntheticEditorActivity.class), null, (name, controller, p) -> {
            final var screen = controller.get();
            final boolean zorro = AppearanceActivity.isZorro(screen);
            final int expected = zorro ? 0 : 4; // Name, Topic, Link, Description
            assertEquals(name + ": empty", expected, assertFieldLabels(name, "empty", screen));
            press(name, screen.findViewById(R.id.add_save));
            layOut(screen, p);
            assertEquals(name + ": required errors", expected, assertFieldLabels(name, "error", screen));
            ((EditText) screen.findViewById(R.id.add_name)).setText("Tor blog");
            ((EditText) screen.findViewById(R.id.add_topic)).setText("Privacy");
            ((EditText) screen.findViewById(R.id.add_url)).setText(TOR_BLOG);
            ((EditText) screen.findViewById(R.id.add_description)).setText("Notes");
            layOut(screen, p);
            assertEquals(name + ": filled", expected, assertFieldLabels(name, "filled", screen));
        });
        assertTrue("every Material label is drawn whole (" + LABEL_FAILURES.size() + " not): " + String.join("\n", LABEL_FAILURES), LABEL_FAILURES.isEmpty());
    }

    // =====================================================================================================================
    // Command paths (one locale/profile per skin and mode; the visual matrix above covers the rest).
    // =====================================================================================================================

    @Test public void copyAndVisitUseOnlyTheValidatedVisibleLinkAndSaveStillNeedsAName() throws Exception {
        source = Source.RECORD;
        fixture = record(TOR_BLOG, "Tor Project blog", "Privacy", "");
        matrix("commands", new String[]{"en"}, new int[]{0}, Appearance.Skin.values(), MODES, () -> edit(TOR_BLOG), null, (name, controller, p) -> {
            final var screen = controller.get();
            final var clipboard = (ClipboardManager) screen.getSystemService(Context.CLIPBOARD_SERVICE);
            ((EditText) screen.findViewById(R.id.add_name)).setText(""); // URL-only rule: Copy/Visit never need the name
            press(name, screen.findViewById(R.id.add_clipboard));
            assertEquals(name + ": Copy puts the exact visible URL", TOR_BLOG, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
            assertEquals(name + ": private toast (Protect screen content default on)", screen.getString(R.string.url_copied_private), ShadowToast.getTextOfLatestToast());
            assertGone(name, screen, R.id.add_name_error);
            press(name, screen.findViewById(R.id.add_visit));
            Intent visit = Shadows.shadowOf(screen).getNextStartedActivity();
            assertEquals(name + ": Visit opens the viewer", WebActivity.class.getName(), visit.getComponent().getClassName());
            assertEquals(name + ": Visit carries the visible URL", TOR_BLOG, visit.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            ((EditText) screen.findViewById(R.id.add_url)).setText(I2P);
            assertEquals(name + ": I2P label from the edited link", screen.getString(R.string.destination_eepsite), text(screen, R.id.address_destination));
            press(name, screen.findViewById(R.id.add_visit));
            visit = Shadows.shadowOf(screen).getNextStartedActivity();
            assertEquals(name + ": I2P Visit goes to the I2P owner", crypto.crab.app.purl.i2p.I2pVisitActivity.class.getName(), visit.getComponent().getClassName());
            // An invalid edit: Clear draws Copy/Visit disabled (a tap does not reach them), Zorro keeps them pressable. Either way
            // their LISTENERS, invoked directly here, refuse and leave the clipboard untouched.
            ((EditText) screen.findViewById(R.id.add_url)).setText("ftp://example.invalid/");
            final boolean zorro = AppearanceActivity.isZorro(screen);
            assertEquals(name + ": Copy pressable only in Zorro", zorro, screen.findViewById(R.id.add_clipboard).isEnabled());
            assertEquals(name + ": Visit pressable only in Zorro", zorro, screen.findViewById(R.id.add_visit).isEnabled());
            screen.findViewById(R.id.add_clipboard).performClick(); // listener directly
            screen.findViewById(R.id.add_visit).performClick(); // listener directly
            assertNull(name + ": no Visit for an invalid link", Shadows.shadowOf(screen).getNextStartedActivity());
            assertEquals(name + ": clipboard untouched", TOR_BLOG, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
            assertError(name, screen, R.id.add_url_error, R.string.error_add_not_valid_url);
            // Clearing the link: no stale "invalid" error until a command asks; Save then names both required fields.
            ((EditText) screen.findViewById(R.id.add_url)).setText("");
            assertGone(name, screen, R.id.add_url_error);
            assertTrue(name + ": Save enabled for an empty link (it reports on press)", screen.findViewById(R.id.add_save).isEnabled());
            press(name, screen.findViewById(R.id.add_save));
            assertError(name, screen, R.id.add_name_error, R.string.error_add_empty_name);
            assertError(name, screen, R.id.add_url_error, R.string.error_add_empty_url);
            ((EditText) screen.findViewById(R.id.add_name)).setText("Named again");
            assertGone(name, screen, R.id.add_name_error);
        });
    }

    /** Valid draft + Save: the production DAO really fails on the host, so the draft stays with the "Not saved" banner. */
    @Test public void realSaveFailureKeepsTheDraft() throws Exception {
        source = Source.RECORD;
        fixture = record(TOR_BLOG, "Tor Project blog", "Privacy", "Release notes");
        matrix("save-failed", new String[]{"en", "ru"}, new int[]{0}, Appearance.Skin.values(), MODES, () -> edit(TOR_BLOG), null, (name, controller, p) -> {
            final var screen = controller.get();
            ((EditText) screen.findViewById(R.id.add_name)).setText("Edited name");
            press(name, screen.findViewById(R.id.add_save));
            assertFalse(name + ": not finished", screen.isFinishing());
            assertError(name, screen, R.id.address_storage_error, R.string.address_book_save_failed);
            assertEquals(name + ": banner title", screen.getString(R.string.editor_not_saved), text(screen, R.id.address_storage_title));
            assertGone(name, screen, R.id.address_open_existing);
            assertEquals(name + ": draft kept", "Edited name", text(screen, R.id.add_name));
            layOut(screen, p);
            assertWindow(name, screen, p);
            render("save-failed", name, screen, p);
        });
    }

    /** Delete names the SAVED record and key even after the draft changed; the real DAO fails on the host: "Not deleted". */
    @Test public void deleteConfirmationIdentityCancelAndRealFailure() throws Exception {
        source = Source.RECORD;
        fixture = record(TOR_BLOG, "Tor Project blog", "Privacy", "");
        matrix("delete-failed", new String[]{"en", "cs"}, new int[]{0, 2}, Appearance.Skin.values(), MODES, () -> edit(TOR_BLOG), null, (name, controller, p) -> {
            final var screen = controller.get();
            ((EditText) screen.findViewById(R.id.add_name)).setText("Draft name");
            ((EditText) screen.findViewById(R.id.add_url)).setText("https://draft.example.invalid/");
            Dialog dialog = openDelete(name, screen);
            final View decor = dialog.getWindow().getDecorView();
            assertEquals(name + ": deletes the original key", TOR_BLOG, text(decor, R.id.editor_delete_url));
            assertEquals(name + ": dialog names the saved record", "Tor Project blog", text(decor, R.id.editor_delete_name));
            assertEquals(name + ": dialog title", screen.getString(R.string.saved_ui_delete_title), text(decor, R.id.editor_delete_title));
            assertEquals(name + ": accessibility title", screen.getString(R.string.saved_ui_delete_title), Shadows.shadowOf(dialog).getTitle().toString());
            dialog.cancel();
            ShadowLooper.idleMainLooper(); // the queued cancel callback runs before the next tap, as on a device
            assertFalse(name + ": cancel closes", dialog.isShowing());
            dialog = openDelete(name, screen);
            press(name, dialog.findViewById(R.id.address_remove_yes));
            assertFalse(name + ": dialog closed after the failure", dialog.isShowing());
            assertFalse(name + ": not finished", screen.isFinishing());
            assertError(name, screen, R.id.address_storage_error, R.string.address_book_delete_failed);
            assertEquals(name + ": banner title", screen.getString(R.string.editor_not_deleted), text(screen, R.id.address_storage_title));
            assertEquals(name + ": draft kept", "https://draft.example.invalid/", text(screen, R.id.add_url));
            layOut(screen, p);
            assertWindow(name, screen, p);
            render("delete-failed", name, screen, p);
        });
    }

    /** The real read failure: unavailable banner, Save disabled with its reason, no Visit/Copy/Delete. */
    @Test public void realStorageUnavailable() throws Exception {
        source = Source.REAL_STORAGE;
        matrix("unavailable", new String[]{"en", "es"}, new int[]{0, 1}, Appearance.Skin.values(), MODES, () -> edit(TOR_BLOG), null, (name, controller, p) -> {
            final var screen = controller.get();
            assertError(name, screen, R.id.address_storage_error, R.string.address_book_unavailable);
            assertEquals(name + ": banner title", screen.getString(R.string.editor_unavailable_title), text(screen, R.id.address_storage_title));
            assertFalse(name + ": Save disabled", screen.findViewById(R.id.add_save).isEnabled());
            assertEquals(name + ": Save reason", screen.getString(R.string.editor_save_unavailable), text(screen, R.id.add_save_reason));
            for (int id : new int[]{R.id.add_visit, R.id.add_clipboard, R.id.remove_address, R.id.add_topic_suggestions}) assertGone(name, screen, id);
            assertWindow(name, screen, p);
            render("unavailable", name, screen, p);
        });
    }

    /** Edit of a record deleted before launch: missing-original banner, still Edit with its key and commands. */
    @Test public void missingOriginalStaysAnEdit() throws Exception {
        source = Source.MISSING;
        final Application application = ApplicationProvider.getApplicationContext();
        matrix("missing", new String[]{"en"}, new int[]{0}, Appearance.Skin.values(), MODES,
                () -> edit(TOR_BLOG).putExtra(AddressBookDetailActivity.EDIT_URL_NAME, "Tor Project blog"), null, (name, controller, p) -> {
            final var screen = controller.get();
            assertError(name, screen, R.id.address_storage_error, R.string.address_book_missing_original);
            assertEquals(name + ": still Edit", screen.getString(R.string.editor_title_edit), text(screen, R.id.label));
            assertEquals(name + ": draft from the launch", "Tor Project blog", text(screen, R.id.add_name));
            assertTrue(name + ": Save available", screen.findViewById(R.id.add_save).isEnabled());
            assertTrue(name + ": Delete offered for the original key", shown(screen.findViewById(R.id.remove_address)));
            assertWindow(name, screen, p);
        });
    }

    /** Recreation keeps draft, original key, errors, conflict and the topic selection; Open existing opens exactly the conflicting record. */
    @Test public void recreationKeepsDraftIdentityAndConflict() throws Exception {
        source = Source.RECORD;
        fixture = null;
        matrix("recreate", new String[]{"en"}, new int[]{0, 3}, Appearance.Skin.values(), MODES, () -> edit("https://example.invalid/tor-blog-old"), conflictState(), (name, controller, p) -> {
            var screen = controller.get();
            ((EditText) screen.findViewById(R.id.add_description)).setText("draft description\nsecond line");
            Dialog topics = openTopics(name, screen);
            press(name, topicOption(topics, "Shopping"));
            assertEquals(name + ": dropdown fills in the topic", "Shopping", text(screen, R.id.add_topic));
            controller.recreate();
            screen = controller.get();
            layOut(screen, p);
            assertEquals(name + ": name", "Tor blog", text(screen, R.id.add_name));
            assertEquals(name + ": topic", "Shopping", text(screen, R.id.add_topic));
            assertEquals(name + ": description", "draft description\nsecond line", text(screen, R.id.add_description));
            assertEquals(name + ": still Edit", screen.getString(R.string.editor_title_edit), text(screen, R.id.label));
            assertError(name, screen, R.id.address_storage_error, R.string.saved_ui_conflict_body);
            ((EditText) screen.findViewById(R.id.add_url)).setText("https://");
            controller.recreate();
            screen = controller.get();
            assertError(name, screen, R.id.add_url_error, R.string.error_add_not_valid_url);
            assertFalse(name + ": Save still waits", screen.findViewById(R.id.add_save).isEnabled());
            ((EditText) screen.findViewById(R.id.add_url)).setText(TOR_BLOG);
            press(name, screen.findViewById(R.id.address_open_existing));
            final Intent open = Shadows.shadowOf(screen).getNextStartedActivity();
            assertEquals(name + ": opens the editor", AddressBookDetailActivity.class.getName(), open.getComponent().getClassName());
            assertEquals(name + ": for the conflicting URL", TOR_BLOG, open.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
            assertTrue(name + ": as an edit", open.getBooleanExtra(AddressBookDetailActivity.EDIT_EXISTING, false));
            assertFalse(name + ": this draft stays", screen.isFinishing());
            // Back is the original Back (finish, no save).
            press(name, screen.findViewById(R.id.back_arrow));
            assertTrue(name + ": Back finishes", screen.isFinishing());
        });
    }
}
