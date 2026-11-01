package crypto.crab.app.purl.ui.addressbook;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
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
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

/**
 * The Saved screen through the REAL {@link AddressBookActivity}: its production onCreate, {@code setContentView} and
 * {@code bindCommands}, the production adapters, menus, dialogs and state switching. The storage failure state is produced by
 * the production DAO itself (Realm is not initialised on the host), so no state is faked. Populated and empty states use the
 * activity's package-private storage-read seam with synthetic UNMANAGED records; nothing is written and Delete is only opened
 * to its confirmation. Host pixels do not prove runtime DAO behaviour, system insets or TalkBack.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualSavedPopulatedHostTest {
    enum Source { DATA, NULL_TOPIC, EMPTY, REAL_STORAGE }
    static volatile Source source = Source.DATA;

    /**
     * Same production screen; only where records come from differs, and only for excluded host tests. The fixture mirrors the DAO:
     * {@code findAllTopics} is the distinct stored topics (null for legacy/imported rows, "" from Detail) sorted nulls first, and
     * {@code findAllByTopics} is Realm's exact {@code in("topic", ...)} (null matches only null, "" only ""), with no normalisation.
     */
    public static final class SyntheticSavedActivity extends AddressBookActivity {
        @Override List<String> readTopics() {
            if (source == Source.REAL_STORAGE) return super.readTopics(); // genuine production failure on the host
            final List<String> topics = new ArrayList<>();
            if (source == Source.DATA || source == Source.NULL_TOPIC) {
                for (final UrlRecord record : dataset()) if (!topics.contains(record.topic)) topics.add(record.topic);
                topics.sort(java.util.Comparator.nullsFirst(java.util.Comparator.comparing(String::toLowerCase)));
            }
            return topics;
        }
        @Override List<UrlRecord> readRecords(Set<String> topics) {
            if (source == Source.REAL_STORAGE) return super.readRecords(topics);
            final List<UrlRecord> all = source == Source.DATA || source == Source.NULL_TOPIC ? dataset() : new ArrayList<>();
            all.removeIf(record -> !topics.contains(record.topic));
            return all;
        }
    }

    /** NULL_TOPIC: imported rows only ever carry a null topic (no Detail-saved "" rows), the case that used to duplicate All. */
    private static List<UrlRecord> dataset() {
        final List<UrlRecord> all = synthetic();
        if (source == Source.NULL_TOPIC) all.removeIf(record -> "".equals(record.topic));
        return all;
    }

    private static final String V3_ONION = "http://duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion/";
    private static final String INVALID_URL = "not a url, saved before validation existed";
    private static final int RECORDS = 8;

    private static UrlRecord record(String url, String name, String topic, String description, long time) {
        final var value = new UrlRecord();
        value.url = url; value.name = name; value.topic = topic; value.description = description; value.timestamp = time;
        return value;
    }
    private static List<UrlRecord> synthetic() {
        final List<UrlRecord> list = new ArrayList<>();
        list.add(record("https://example.invalid/privacy-guide?utm_source=x", "Synthetic privacy guide", "Privacy", "Synthetic description one, long enough to wrap onto a second line in the card.", 1_700_000_000_000L));
        list.add(record("https://example.invalid/tracking", "Synthetic tracking article", "Privacy", "", 1_700_100_000_000L));
        list.add(record(V3_ONION, "DuckDuckGo onion", "Tor", "Synthetic hidden service entry.", 1_700_200_000_000L));
        list.add(record("http://synthetic-site.i2p/", "Synthetic I2P site", "Tor", "Synthetic I2P entry.", 1_700_300_000_000L));
        list.add(record("https://example.invalid/recipe", "Synthetic recipe", "", "", 1_700_400_000_000L));     // Detail stores "" for no topic
        list.add(record("https://example.invalid/a-very-long/path/that/keeps/going/and/going/for/the/mono/url/line/to/wrap/or/ellipsize?x=1&y=2", "A synthetic entry with a very long title that has to wrap", "Reading", "Synthetic.", 1_700_500_000_000L));
        list.add(record("https://example.invalid/imported", "Imported bookmark", null, "Imported rows keep a null topic.", 1_700_600_000_000L)); // legacy/imported null topic
        list.add(record(INVALID_URL, "Legacy row with an unsupported address", "Reading", "", 1_700_700_000_000L));
        return list;
    }

    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}, {600,800,1}, {600,800,2}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide", "wide-font200", "fold600", "fold600-font200"};
    private static final Appearance.Mode[] MODES = {Appearance.Mode.LIGHT, Appearance.Mode.DARK};

    private interface Scene { void check(String name, AddressBookActivity screen, int profile) throws Exception; }

    private static File output(String leaf) {
        final File dir = new File("build/" + leaf);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        return dir;
    }

    private static final String[] ALL_LOCALES = {"en", "cs", "es", "ru"};

    private static void matrix(Source what, Class<? extends AddressBookActivity> type, String leaf, int[] profileIndexes, Scene scene) throws Exception {
        matrix(what, type, leaf, ALL_LOCALES, profileIndexes, scene);
    }

    private static void matrix(Source what, Class<? extends AddressBookActivity> type, String leaf, String[] locales, int[] profileIndexes, Scene scene) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File dir = output(leaf);
        source = what;
        for (String locale : locales) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (int p : profileIndexes) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (PROFILES[p][0] > PROFILES[p][1] ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : MODES) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    final ActivityController<? extends AddressBookActivity> controller = Robolectric.buildActivity(type, new Intent(application, type));
                    controller.setup();
                    try {
                        final AddressBookActivity screen = controller.get();
                        final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + PROFILE_NAMES[p];
                        final float density = screen.getResources().getDisplayMetrics().density;
                        final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                        layOut(screen, w, h);
                        scene.check(name, screen, p);
                        layOut(screen, w, h);
                        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                        final var canvas = new Canvas(bitmap);
                        canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
                        content(screen).draw(canvas);
                        try (var stream = new FileOutputStream(new File(dir, name + ".png"))) {
                            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                        } finally { bitmap.recycle(); }
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
    }

    /** The production screen exactly as AppearanceActivity.setContentView wrapped it (status band, notice, content). */
    private static View content(AppearanceActivity screen) {
        return ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0);
    }
    private static void layOut(AppearanceActivity screen, int w, int h) {
        final View root = content(screen);
        // A detached host frame does not resolve a relative compound drawable: place the declared search icon absolutely for the picture only.
        final var search = (TextView) screen.findViewById(R.id.address_search);
        final var startIcon = search.getCompoundDrawablesRelative()[0];
        assertNotNull("the Saved search field declares its search icon", startIcon);
        if (search.getCompoundDrawables()[0] == null) search.setCompoundDrawablesWithIntrinsicBounds(startIcon, null, null, null);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }
    private static boolean shown(View screen, int id) {
        final View view = screen.findViewById(id);
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null;
    }
    private static void assertTarget(String where, View view, float density) {
        assertTrue(where + " is a >=48dp target (" + view.getWidth() + "x" + view.getHeight() + ")",
                view.getWidth() >= Math.round(48 * density) - 1 && view.getHeight() >= Math.round(48 * density) - 1);
    }

    /** The overflow PopupWindow's content as attached to the (shadow) window manager, or null when no menu window is open. */
    @SuppressWarnings("unchecked")
    private static View openMenu() throws Exception {
        final var global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null);
        final var field = global.getClass().getDeclaredField("mViews");
        field.setAccessible(true);
        final var views = (java.util.List<View>) field.get(global);
        for (int i = views.size() - 1; i >= 0; i--) {
            final View menu = views.get(i).findViewById(R.id.address_menu);
            if (menu != null) return menu;
        }
        return null;
    }

    private static int dialogWidth(AppearanceActivity screen) {
        final float density = screen.getResources().getDisplayMetrics().density;
        return Math.min(Math.round(420 * density), screen.getResources().getDisplayMetrics().widthPixels - Math.round(32 * density));
    }

    /** The confirmation's own content drawn on the page background at the width its window really requests (a Robolectric dialog window is not composited). */
    private static void saveDialog(String name, String suffix, android.app.Dialog dialog, AppearanceActivity screen, int p) throws Exception {
        final float density = screen.getResources().getDisplayMetrics().density;
        assertEquals(name + ": the dialog window is capped (min(screen-32dp, 420dp)), never MATCH_PARENT", dialogWidth(screen), dialog.getWindow().getAttributes().width);
        final View root = ((ViewGroup) dialog.findViewById(android.R.id.content)).getChildAt(0);
        drawPopup(output("actual-saved-delete-renders"), name + suffix, root, screen, dialogWidth(screen), p);
        if (p == 2) { // a very short window: the dialog scrolls, so also draw ALL of its content to prove Delete and Cancel are reachable
            final int full = Math.round(2600 * density);
            root.measure(View.MeasureSpec.makeMeasureSpec(dialogWidth(screen), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(full, View.MeasureSpec.AT_MOST));
            assertTrue(name + ": the dialog root is a ScrollView, so Delete and Cancel stay reachable on a short window", root instanceof android.widget.ScrollView);
            final var scroll = (android.widget.ScrollView) root;
            drawFull(output("actual-saved-delete-renders"), name + suffix + "-full", scroll, screen, dialogWidth(screen), full);
        }
        for (int id : new int[]{R.id.address_remove_yes, R.id.address_remove_no})
            assertTrue(name + ": dialog button is a >=48dp target", dialog.findViewById(id).getHeight() >= Math.round(48 * density) - 1);
        assertTrue(name + ": dialog fits its window", root.getMeasuredWidth() <= dialogWidth(screen));
    }
    /** The overflow surface drawn over the real screen at the width the production PopupWindow gives it. */
    private static void saveMenu(String name, AppearanceActivity screen, View menu, int p) throws Exception {
        final float density = screen.getResources().getDisplayMetrics().density;
        final int width = Math.min(Math.round(240 * density), screen.getResources().getDisplayMetrics().widthPixels - Math.round(32 * density));
        drawPopup(output("actual-saved-menu-renders"), name, menu, screen, width, p);
    }
    private static void drawFull(File dir, String name, View root, AppearanceActivity screen, int w, int hMax) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hMax, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, w, root.getMeasuredHeight());
        final var bitmap = Bitmap.createBitmap(w, root.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
        root.draw(canvas);
        try (var stream = new FileOutputStream(new File(dir, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally { bitmap.recycle(); }
    }
    private static void drawPopup(File dir, String name, View root, AppearanceActivity screen, int fixedWidth, int p) throws Exception {
        final float density = screen.getResources().getDisplayMetrics().density;
        final int w = fixedWidth, h = Math.round(PROFILES[p][1] * density);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, w, root.getMeasuredHeight());
        final var bitmap = Bitmap.createBitmap(w, root.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
        root.draw(canvas);
        try (var stream = new FileOutputStream(new File(dir, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally { bitmap.recycle(); }
    }

    private static String text(View parent, int id) { return ((TextView) parent.findViewById(id)).getText().toString(); }

    /**
     * Binds EVERY record through the production adapter (the list is laid out tall enough for all rows) and checks each one's overflow
     * target is whole and beside, never under, the destination chip, and that the destination kinds are visibly distinct (D1, D2).
     */
    private static void assertEveryRowKeepsItsTarget(String name, AddressBookActivity screen, int w, int h) {
        final float density = screen.getResources().getDisplayMetrics().density;
        final RecyclerView list = screen.findViewById(R.id.address_list);
        layOut(screen, w, Math.max(h, 12000));
        try {
            assertEquals(name + ": every row is bound for the check", RECORDS, list.getChildCount());
            final java.util.Set<String> kinds = new java.util.HashSet<>();
            for (int i = 0; i < list.getChildCount(); i++) {
                final View item = list.getChildAt(i);
                final View more = item.findViewById(R.id.address_more);
                final TextView chip = item.findViewById(R.id.address_destination);
                final View host = (View) chip.getParent();
                final String where = name + ": row " + text(item, R.id.address_name);
                assertEquals(where + ": overflow visible", View.VISIBLE, more.getVisibility());
                assertTarget(where + ": overflow", more, density);
                assertTrue(where + ": overflow stays inside the card row", more.getRight() <= ((View) more.getParent()).getWidth());
                assertTrue(where + ": the destination label ends before the overflow target (" + host.getRight() + " vs " + more.getLeft() + ")", host.getRight() <= more.getLeft());
                assertTrue(where + ": the label is not wider than its host", chip.getRight() <= host.getWidth() + 1);
                assertTrue(where + ": destination text shown", chip.getText().length() > 0);
                if (item.findViewById(R.id.address_type_icon) != null) { // Clear's tonal chip: each kind has its own surface
                    final int tint = chip.getBackgroundTintList().getDefaultColor();
                    final String url = text(item, R.id.address_url);
                    final int expected = url.equals(V3_ONION) ? screen.getColor(R.color.b_tor_container)
                            : url.endsWith(".i2p/") ? screen.getColor(R.color.b_i2p_container)
                            : url.equals(INVALID_URL) ? screen.getColor(R.color.b_warn_container) : screen.getColor(R.color.b_direct_container);
                    assertEquals(where + ": destination surface follows the destination kind", expected, tint);
                    kinds.add(Integer.toHexString(tint));
                }
            }
            if (!AppearanceActivity.isZorro(screen)) assertEquals(name + ": web, onion, I2P and unsupported are four distinct surfaces", 4, kinds.size());
        } finally { layOut(screen, w, h); }
    }

    @Test public void destinationFixturesAreRealKinds() {
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ONION, crypto.crab.app.purl.utils.ViewerDestination.classifyUrl(V3_ONION).kind());
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID, crypto.crab.app.purl.utils.ViewerDestination.classifyUrl(INVALID_URL).kind());
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.UNSUPPORTED_I2P, crypto.crab.app.purl.utils.ViewerDestination.classifyUrl("http://synthetic-site.i2p/").kind());
    }

    /** Overflow menu, then Delete confirmation, failure and Cancel for the first row; {@code deep} adds the Visit/Edit/entry commands. */
    private static void overlays(String name, AddressBookActivity screen, RecyclerView list, int p, boolean deep) throws Exception {
        final View row = list.getChildAt(0);
        final String rowName = text(row, R.id.address_name), rowUrl = text(row, R.id.address_url);
        assertTrue(row.findViewById(R.id.address_more).performClick());
        final View menu = openMenu();
        assertNotNull(name + ": overflow opens", menu);
        assertEquals(name + ": menu is named for the record", screen.getString(R.string.address_menu_title, rowName), menu.getAccessibilityPaneTitle().toString());
        final int[] rows = {R.id.address_menu_visit, R.id.address_menu_copy, R.id.address_menu_edit, R.id.address_menu_delete};
        final int[] labelIds = {R.id.address_menu_visit_label, R.id.address_menu_copy_label, R.id.address_menu_edit_label, R.id.address_menu_delete_label};
        final int[] labels = {R.string.visit, R.string.address_menu_copy, R.string.address_menu_edit, R.string.address_menu_delete};
        for (int i = 0; i < 4; i++) {
            assertEquals(name + ": menu row " + i, screen.getString(labels[i]).trim(), text(menu, labelIds[i]).trim());
            assertTrue(name + ": menu row clickable", menu.findViewById(rows[i]).isClickable());
        }
        saveMenu(name, screen, menu, p);
        for (int i = 0; i < 4; i++) assertTrue(name + ": menu row is a >=56dp target", menu.findViewById(rows[i]).getHeight() >= Math.round(56 * screen.getResources().getDisplayMetrics().density) - 1);
        // Copy link: the existing clipboard command for the stored URL.
        menu.findViewById(R.id.address_menu_copy).performClick();
        assertNull(name + ": the menu closes after an action", openMenu());
        final var clip = ((android.content.ClipboardManager) screen.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).getPrimaryClip();
        assertNotNull(name + ": link copied", clip);
        assertEquals(name + ": copied exactly the stored URL", rowUrl, clip.getItemAt(0).getText().toString());
        if (deep) {
            row.findViewById(R.id.address_more).performClick();
            openMenu().findViewById(R.id.address_menu_visit).performClick();
            final Intent visit = Shadows.shadowOf(screen).getNextStartedActivity();
            assertNotNull(name + ": Visit starts an Activity", visit);
            assertEquals(name + ": Visit carries the stored URL", rowUrl, visit.getStringExtra(crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            row.findViewById(R.id.address_more).performClick();
            openMenu().findViewById(R.id.address_menu_edit).performClick();
            final Intent edit = Shadows.shadowOf(screen).getNextStartedActivity();
            assertEquals(name + ": Edit opens Detail in edit mode", AddressBookDetailActivity.class.getName(), edit.getComponent().getClassName());
            assertTrue(name + ": edit flag", edit.getBooleanExtra(AddressBookDetailActivity.EDIT_EXISTING, false));
            assertEquals(name + ": Edit carries the stored URL", rowUrl, edit.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
        }
        row.findViewById(R.id.address_more).performClick();
        openMenu().findViewById(R.id.address_menu_delete).performClick();
        deleteConfirmation(name, screen, list, p, rowName, rowUrl);
        if (deep) { // Add and transfer entries from this screen.
            screen.findViewById(R.id.add_address).performClick();
            assertEquals(AddressBookDetailActivity.class.getName(), Shadows.shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
            screen.findViewById(R.id.bookmark_transfer).performClick();
            assertEquals(BookmarkTransferActivity.class.getName(), Shadows.shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
        }
    }

    /** The open Delete confirmation: identity, real DAO failure (row and dialog kept), then Cancel. Shared by the menu and the wide pane. */
    private static void deleteConfirmation(String name, AddressBookActivity screen, RecyclerView list, int p, String rowName, String rowUrl) throws Exception {
        ShadowLooper.idleMainLooper();
        final android.app.Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull(name + ": Delete opens the confirmation", dialog);
        assertEquals(name + ": dialog shows the URL being deleted", rowUrl, text(dialog.getWindow().getDecorView(), R.id.address_remove_url));
        final String shownName = AppearanceActivity.isZorro(screen) ? text(dialog.getWindow().getDecorView(), R.id.address_remove_name) : text(dialog.getWindow().getDecorView(), R.id.address_remove_title);
        assertTrue(name + ": dialog names the record: " + shownName, shownName.contains(rowName));
        if (!AppearanceActivity.isZorro(screen)) assertEquals(name + ": B title is the designed question",
                screen.getString(R.string.address_delete_title_clear, rowName), text(dialog.getWindow().getDecorView(), R.id.address_remove_title));
        assertEquals(name + ": no failure shown before Delete", View.GONE, dialog.findViewById(R.id.address_remove_error).getVisibility());
        saveDialog(name, "", dialog, screen, p);
        dialog.findViewById(R.id.address_remove_yes).performClick();
        final TextView failure = dialog.findViewById(R.id.address_remove_error);
        assertEquals(name + ": delete failure is visible", View.VISIBLE, failure.getVisibility());
        assertEquals(name + ": delete failure wording", screen.getString(R.string.address_book_delete_failed), failure.getText().toString());
        assertTrue(name + ": dialog stays open after failure", dialog.isShowing());
        assertEquals(name + ": the row is kept", RECORDS, list.getAdapter().getItemCount());
        saveDialog(name, "-failed", dialog, screen, p);
        dialog.findViewById(R.id.address_remove_no).performClick();
        assertFalse(name + ": Cancel closes the dialog", dialog.isShowing());
        assertEquals(name + ": nothing was deleted", RECORDS, list.getAdapter().getItemCount());
    }

    /** Every topic chip is really drawn: a real width and height (>=48dp target), wholly inside the list, text not collapsed. */
    private static void assertChipsAreDrawn(String name, AddressBookActivity screen) {
        final float density = screen.getResources().getDisplayMetrics().density;
        final RecyclerView topics = screen.findViewById(R.id.topic_list);
        assertTrue(name + ": topic chips present", topics.getChildCount() >= 4);
        for (int i = 0; i < topics.getChildCount(); i++) {
            final View item = topics.getChildAt(i);
            final var chip = (com.google.android.material.chip.Chip) item.findViewById(R.id.topic);
            final String where = name + ": chip '" + chip.getText() + "'";
            assertTrue(where + " has a real width (" + item.getWidth() + ")", item.getWidth() >= Math.round(48 * density) && chip.getWidth() >= Math.round(40 * density));
            assertTrue(where + " is a >=48dp target tall", item.getHeight() >= Math.round(48 * density) - 1);
            assertTrue(where + " is inside the list horizontally (item " + item.getLeft() + "," + item.getRight() + " list " + topics.getWidth() + ")", item.getLeft() >= 0 && item.getRight() <= topics.getWidth());
            // Rows beyond the bounded height must stay reachable by scrolling inside the chip area (never silently clipped).
            if (item.getBottom() > topics.getHeight() + 1) assertTrue(where + " is below the visible chip area, so the area must scroll", topics.canScrollVertically(1));
            assertTrue(where + " keeps its whole label (" + chip.getWidth() + " >= " + chip.getPaint().measureText(chip.getText().toString()) + ")", chip.getWidth() >= chip.getPaint().measureText(chip.getText().toString()));
        }
    }

    private static void assertCommandsEnabled(String name, AddressBookActivity screen) {
        final View decor = screen.getWindow().getDecorView();
        assertTrue(name + ": Add enabled and visible", screen.findViewById(R.id.add_address).isEnabled() && shown(decor, R.id.add_address));
        assertTrue(name + ": transfer enabled and visible", screen.findViewById(R.id.bookmark_transfer).isEnabled() && shown(decor, R.id.bookmark_transfer));
    }

    @Test public void intermediatePaneMeasurement() throws Exception {
        matrix(Source.DATA,SyntheticSavedActivity.class,"responsive-saved-renders",ALL_LOCALES,new int[]{3,4,5,6},(name,screen,p)->{
            assertCommandsEnabled(name,screen);assertChipsAreDrawn(name,screen);
            RecyclerView list=screen.findViewById(R.id.address_list);
            assertEquals(RECORDS,list.getAdapter().getItemCount());
            assertTrue(name+": list has visible content",list.getChildCount()>0);
            if(p==3)assertNotNull(name+": roomy original two-pane composition remains",screen.findViewById(R.id.address_list_pane));
            else assertNull(name+": constrained panes use original single-column composition",screen.findViewById(R.id.address_list_pane));
        });
    }
    @Test public void populatedSavedListUsesTheRealScreenBindingAndMenus() throws Exception {
        matrix(Source.DATA, SyntheticSavedActivity.class, "actual-saved-populated-renders", new int[]{0, 1, 2, 3}, (name, screen, p) -> {
            final float density = screen.getResources().getDisplayMetrics().density;
            final RecyclerView list = screen.findViewById(R.id.address_list);
            final View decor = screen.getWindow().getDecorView();
            final boolean zorro = AppearanceActivity.isZorro(screen);
            assertTrue(name + ": list shown", shown(decor, R.id.address_list));
            assertFalse(name + ": no state panel over a populated list", shown(decor, R.id.address_state_scroll));
            assertCommandsEnabled(name, screen);
            assertChipsAreDrawn(name, screen);
            assertEquals(name + ": real adapter bound", RECORDS, list.getAdapter().getItemCount());
            int headers = 0;
            for (int i = 0; i < list.getChildCount(); i++) {
                final View item = list.getChildAt(i);
                final TextView header = item.findViewById(R.id.address_group_header);
                if (header.getVisibility() == View.VISIBLE) { headers++; assertTrue(name + ": header count " + header.getText(), header.getText().toString().matches(".*\\d+.*")); }
                assertTarget(name + ": overflow", item.findViewById(R.id.address_more), density);
                final var typeIcon = ((TextView) item.findViewById(R.id.address_destination)).getCompoundDrawables()[0];
                assertNotNull(name + ": destination chip type icon", typeIcon);
                assertTrue(name + ": icon sized", typeIcon.getBounds().width() > 0);
                assertTrue(name + ": URL shown", ((TextView) item.findViewById(R.id.address_url)).getText().length() > 0);
                if (zorro) {
                    final TextView title = item.findViewById(R.id.address_name);
                    assertFalse(name + ": E item name is bold sans, not the serif italic heading", title.getTypeface().isItalic());
                    assertTrue(name + ": E item name is bold", title.getTypeface().isBold());
                }
            }
            assertTrue(name + ": a group header is visible (list " + list.getWidth() + "x" + list.getHeight() + " at y=" + list.getTop() + ", children " + list.getChildCount() + ", topics h=" + ((View) screen.findViewById(R.id.topic_list)).getHeight() + ")", headers >= 1);
            final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
            assertEveryRowKeepsItsTarget(name, screen, w, h);
            final var title = (TextView) screen.findViewById(R.id.label);
            assertEquals(name + ": title is hyphenated/balanced", android.text.Layout.HYPHENATION_FREQUENCY_NORMAL, title.getHyphenationFrequency());
            if (zorro) assertEquals(name + ": E title is Saved links", screen.getString(R.string.saved_links_title), title.getText().toString());
            // Navigation selection comes from the production check on the real class hierarchy (the host subclass included).
            final View navSaved = screen.findViewById(R.id.nav_saved);
            if (navSaved != null) assertTrue(name + ": Saved is the selected destination", navSaved.isSelected());
            if (p == 3) wide(name, screen, list, p);
            else { assertNull(name + ": no detail pane on a phone", screen.findViewById(R.id.address_detail_pane)); assertNull(name + ": no transfer card on a phone", screen.findViewById(R.id.address_transfer_card)); }
            layOut(screen, w, h);
            final String language = name.split("-")[2];
            if (p == 0) overlays(name, screen, list, p, true);
            else if (language.equals("en") || language.equals("ru")) overlays(name, screen, list, p, false);
        });
    }

    /** Wide only: Clear's list + detail pane with selection, Zorro's Bookmark transfer card. Same commands as the card, menu and header. */
    private static void wide(String name, AddressBookActivity screen, RecyclerView list, int p) throws Exception {
        final View decor = screen.getWindow().getDecorView();
        final float density = screen.getResources().getDisplayMetrics().density;
        final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
        assertTrue(name + ": wide split shown", shown(decor, R.id.address_split));
        assertFalse(name + ": the centred state column is not shown over a populated list", shown(decor, R.id.address_full_state));
        if (AppearanceActivity.isZorro(screen)) {
            assertNull(name + ": Zorro has no detail pane (as the original)", screen.findViewById(R.id.address_detail_pane));
            final View card = screen.findViewById(R.id.address_transfer_card);
            assertTrue(name + ": Bookmark transfer card shown", shown(decor, R.id.address_transfer_card));
            assertTrue(name + ": card is a target", card.getHeight() >= Math.round(48 * density) && card.isClickable() && card.isEnabled());
            card.performClick();
            assertEquals(name + ": the card opens the existing transfer screen", BookmarkTransferActivity.class.getName(), Shadows.shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
            return;
        }
        assertNull(name + ": Clear has no transfer card", screen.findViewById(R.id.address_transfer_card));
        assertTrue(name + ": detail pane shown", shown(decor, R.id.address_detail_pane) && shown(decor, R.id.address_pane_card));
        assertFalse(name + ": placeholder hidden while a record is selected", shown(decor, R.id.address_pane_empty));
        View first = list.getChildAt(0);
        final String firstName = text(first, R.id.address_name), firstUrl = text(first, R.id.address_url);
        assertEquals(name + ": the first record is selected by default", firstName, text(decor, R.id.address_pane_name));
        assertEquals(name + ": pane shows its exact URL", firstUrl, text(decor, R.id.address_pane_url));
        assertTrue(name + ": the selected card is marked", first.findViewById(R.id.address_card).isSelected());
        assertEquals(name + ": selection also has a state description", screen.getString(R.string.appearance_selected), String.valueOf(first.findViewById(R.id.address_card).getStateDescription()));
        assertFalse(name + ": only one card is selected", list.getChildAt(1).findViewById(R.id.address_card).isSelected());
        assertTrue(name + ": the meta line names the destination", text(decor, R.id.address_pane_meta).contains(text(decor, R.id.address_pane_destination)));
        for (int id : new int[]{R.id.address_pane_visit, R.id.address_pane_copy, R.id.address_pane_edit, R.id.address_pane_delete}) {
            assertTrue(name + ": pane command shown", shown(decor, id));
            assertTarget(name + ": pane command", screen.findViewById(id), density);
        }
        // Selecting another card moves the pane and the mark; it does not open Edit.
        final View second = list.getChildAt(1);
        final String secondName = text(second, R.id.address_name);
        second.findViewById(R.id.address_card).performClick();
        layOut(screen, w, h);
        assertEquals(name + ": tapping a card selects it", secondName, text(decor, R.id.address_pane_name));
        assertNull(name + ": selecting does not start Edit", Shadows.shadowOf(screen).getNextStartedActivity());
        assertTrue(name + ": the new card is marked", list.getChildAt(1).findViewById(R.id.address_card).isSelected());
        assertFalse(name + ": the old card is unmarked", list.getChildAt(0).findViewById(R.id.address_card).isSelected());
        // The pane commands are the same ones as the menu and card.
        first = list.getChildAt(0);
        first.findViewById(R.id.address_card).performClick();
        layOut(screen, w, h);
        screen.findViewById(R.id.address_pane_copy).performClick();
        assertEquals(name + ": pane Copy link copies the stored URL", firstUrl,
                ((android.content.ClipboardManager) screen.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText().toString());
        screen.findViewById(R.id.address_pane_visit).performClick();
        assertEquals(name + ": pane Visit carries the stored URL", firstUrl, Shadows.shadowOf(screen).getNextStartedActivity().getStringExtra(crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        screen.findViewById(R.id.address_pane_edit).performClick();
        final Intent edit = Shadows.shadowOf(screen).getNextStartedActivity();
        assertEquals(name + ": pane Edit opens Detail in edit mode", AddressBookDetailActivity.class.getName(), edit.getComponent().getClassName());
        assertEquals(name + ": pane Edit carries the stored URL", firstUrl, edit.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
        screen.findViewById(R.id.address_pane_delete).performClick();
        deleteConfirmation(name + " (pane)", screen, list, p, firstName, firstUrl);
    }

    /** The part of {@code view} that is really visible inside {@code root}: every ancestor's bounds (and scroll) clip it. Empty when wholly cut off. */
    private static android.graphics.Rect visibleIn(View view, View root) {
        final android.graphics.Rect r = new android.graphics.Rect(0, 0, view.getWidth(), view.getHeight());
        for (View v = view; v != root; ) {
            final View parent = (View) v.getParent();
            r.offset(v.getLeft() - parent.getScrollX(), v.getTop() - parent.getScrollY());
            if (!r.intersect(0, 0, parent.getWidth(), parent.getHeight())) return new android.graphics.Rect();
            v = parent;
        }
        return r;
    }

    /** F2: on wide E every chip of the finite fixture is wholly drawn (its whole bounds and label visible in the window), or the area truly scrolls. */
    @Test public void wideZorroTopicChipsAreWhollyVisibleOrTrulyScrollable() throws Exception {
        matrix(Source.DATA, SyntheticSavedActivity.class, "saved-two-fixes-f2-renders", new int[]{3, 4}, (name, screen, p) -> {
            if (!AppearanceActivity.isZorro(screen)) return;
            final View root = content(screen);
            final float density = screen.getResources().getDisplayMetrics().density;
            final RecyclerView topics = screen.findViewById(R.id.topic_list);
            assertEquals(name + ": All, No topic, Privacy, Reading, Tor", 5, topics.getAdapter().getItemCount());
            final View card = screen.findViewById(R.id.address_transfer_card);
            if (card == null) {
                // At large text the production reading-measure check can select the
                // single-column composition. The topic flow keeps its own scrolling
                // viewport; transfer remains the header command, rather than a duplicate card.
                assertNull(name + ": responsive single column has no fixed side pane", screen.findViewById(R.id.address_list_pane));
                for (int position = 0; position < 5; position++) {
                    final var holder = topics.findViewHolderForAdapterPosition(position);
                    assertNotNull(name + ": topic is laid out " + position, holder);
                    topics.requestChildRectangleOnScreen(holder.itemView,
                            new android.graphics.Rect(0, 0, holder.itemView.getWidth(), holder.itemView.getHeight()), true);
                    layOut(screen, Math.round(PROFILES[p][0] * density), Math.round(PROFILES[p][1] * density));
                    final View chip = holder.itemView.findViewById(R.id.topic);
                    final var seen = visibleIn(chip, root);
                    assertEquals(name + ": reachable chip width " + position, chip.getWidth(), seen.width());
                    assertEquals(name + ": reachable chip height " + position, chip.getHeight(), seen.height());
                }
                final View transfer = screen.findViewById(R.id.bookmark_transfer);
                final var seen = visibleIn(transfer, root);
                assertEquals(name + ": transfer action width", transfer.getWidth(), seen.width());
                assertEquals(name + ": transfer action height", transfer.getHeight(), seen.height());
                assertTarget(name + ": responsive transfer action", transfer, density);
                assertTrue(transfer.performClick());
                assertEquals(BookmarkTransferActivity.class.getName(),
                        Shadows.shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
                return;
            }
            assertEquals(name + ": wide topics are all attached", 5, topics.getChildCount());
            final StringBuilder bounds = new StringBuilder();
            for (int i = 0; i < topics.getChildCount(); i++) {
                final var chip = (com.google.android.material.chip.Chip) topics.getChildAt(i).findViewById(R.id.topic);
                final var seen = visibleIn(chip, root);
                bounds.append(chip.getText()).append(seen.toShortString()).append(' ');
            }
            System.out.println("SavedTwoFixes " + name + " list=" + topics.getWidth() + "x" + topics.getHeight() + " scrollable=" + topics.canScrollVertically(1) + " chips " + bounds + " card=" + visibleIn(card, root).toShortString() + " cardH=" + card.getHeight() + " window=" + root.getWidth() + "x" + root.getHeight());
            final boolean ordinary = p == 3;
            final int shownCardHeight = card.getHeight();
            card.measure(View.MeasureSpec.makeMeasureSpec(card.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            final int naturalCardHeight = card.getMeasuredHeight();
            System.out.println("SavedTwoFixes " + name + " transferCardNaturalH=" + naturalCardHeight + " shownH=" + shownCardHeight);
            if (ordinary) assertFalse(name + ": at ordinary text the finite fixture fits the free column, so nothing needs scrolling", topics.canScrollVertically(1));
            if (!topics.canScrollVertically(1)) assertAllChipsWhole(name, topics, root);
            else { // genuine overflow: it must really scroll and then reveal the last chip entirely
                topics.scrollBy(0, 100000);
                assertFalse(name + ": scrolled to the end", topics.canScrollVertically(1));
                final var last = (com.google.android.material.chip.Chip) topics.getChildAt(topics.getChildCount() - 1).findViewById(R.id.topic);
                assertEquals(name + ": the last chip is wholly visible after scrolling", new android.graphics.Rect(0, 0, last.getWidth(), last.getHeight()).width() * last.getHeight(), visibleIn(last, root).width() * visibleIn(last, root).height());
                topics.scrollBy(0, -100000);
            }
            // The chips must not take the Bookmark transfer card's room: it keeps its natural height and stays wholly visible.
            final var cardSeen = visibleIn(card, root);
            assertEquals(name + ": the transfer card is not squeezed by the chips", naturalCardHeight, shownCardHeight);
            assertTrue(name + ": the Bookmark transfer card stays wholly visible (" + cardSeen.toShortString() + ")", cardSeen.width() == card.getWidth() && cardSeen.height() == shownCardHeight && card.getHeight() >= Math.round(48 * density));
        });
    }

    private static void assertAllChipsWhole(String name, RecyclerView topics, View root) {
        for (int i = 0; i < topics.getChildCount(); i++) {
            final var chip = (com.google.android.material.chip.Chip) topics.getChildAt(i).findViewById(R.id.topic);
            final var seen = visibleIn(chip, root);
            final String where = name + ": chip '" + chip.getText() + "'";
            assertTrue(where + " has a real size", chip.getWidth() > 0 && chip.getHeight() > 0);
            assertEquals(where + " is fully visible, width (" + seen.toShortString() + " of " + chip.getWidth() + "x" + chip.getHeight() + ")", chip.getWidth(), seen.width());
            assertEquals(where + " is fully visible, height (" + seen.toShortString() + " of " + chip.getWidth() + "x" + chip.getHeight() + ")", chip.getHeight(), seen.height());
            assertTrue(where + " keeps its whole label", chip.getWidth() >= chip.getPaint().measureText(chip.getText().toString()));
        }
    }

    /** F1: the REAL overflow menu's Edit row opens the exact record's editor once, whatever the card selection; cards keep their own contract. */
    @Test public void overflowMenuEditOpensTheExactEditorForSelectedAndUnselectedRows() throws Exception {
        matrix(Source.DATA, SyntheticSavedActivity.class, "saved-two-fixes-f1-renders", new String[]{"en", "ru"}, new int[]{0, 3}, (name, screen, p) -> {
            final RecyclerView list = screen.findViewById(R.id.address_list);
            final View decor = screen.getWindow().getDecorView();
            final boolean paneMode = screen.findViewById(R.id.address_detail_pane) != null;
            assertEquals(name + ": pane exists only on wide Clear", p == 3 && !AppearanceActivity.isZorro(screen), paneMode);
            final int w = Math.round(PROFILES[p][0] * screen.getResources().getDisplayMetrics().density), h = Math.round(PROFILES[p][1] * screen.getResources().getDisplayMetrics().density);
            while (Shadows.shadowOf(screen).getNextStartedActivity() != null) { /* drain */ }
            assertTrue(name + ": at least a selected-by-default and an unselected row are bound (" + list.getChildCount() + ")", list.getChildCount() >= 2);
            for (int index = 0; index < Math.min(3, list.getChildCount()); index++) { // 0 is the default selection on wide Clear; the rest are not selected
                final View row = list.getChildAt(index);
                final String rowUrl = text(row, R.id.address_url);
                final String paneBefore = paneMode ? text(decor, R.id.address_pane_name) : null;
                assertTrue(row.findViewById(R.id.address_more).performClick());
                final View menu = openMenu();
                assertNotNull(name + " row " + index + ": overflow opens", menu);
                assertTrue(menu.findViewById(R.id.address_menu_edit).performClick());
                assertNull(name + " row " + index + ": the menu closes", openMenu());
                final Intent edit = Shadows.shadowOf(screen).getNextStartedActivity();
                assertNotNull(name + " row " + index + ": menu Edit starts the editor", edit);
                assertEquals(name + " row " + index + ": editor class", AddressBookDetailActivity.class.getName(), edit.getComponent().getClassName());
                assertTrue(name + " row " + index + ": edit flag", edit.getBooleanExtra(AddressBookDetailActivity.EDIT_EXISTING, false));
                assertEquals(name + " row " + index + ": exact bookmark identity", rowUrl, edit.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
                assertNull(name + " row " + index + ": exactly one intent", Shadows.shadowOf(screen).getNextStartedActivity());
                if (paneMode) assertEquals(name + " row " + index + ": Edit does not move the selection", paneBefore, text(decor, R.id.address_pane_name));
                layOut(screen, w, h);
            }
            // The card's own contract: beside a pane it selects without an intent; otherwise it opens the same editor.
            final View second = list.getChildAt(1);
            final String secondUrl = text(second, R.id.address_url);
            second.findViewById(R.id.address_card).performClick();
            final Intent tapped = Shadows.shadowOf(screen).getNextStartedActivity();
            if (paneMode) {
                assertNull(name + ": wide Clear card tap selects without an intent", tapped);
                layOut(screen, w, h);
                assertTrue(name + ": tapped card is selected", list.getChildAt(1).findViewById(R.id.address_card).isSelected());
                screen.findViewById(R.id.address_pane_edit).performClick();
                final Intent pane = Shadows.shadowOf(screen).getNextStartedActivity();
                assertNotNull(name + ": pane Edit opens the editor", pane);
                assertEquals(name + ": pane Edit carries the selected record", secondUrl, pane.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
                assertNull(name + ": pane Edit is one intent", Shadows.shadowOf(screen).getNextStartedActivity());
            } else {
                assertNotNull(name + ": card tap opens the editor", tapped);
                assertEquals(name + ": card Edit carries the record", secondUrl, tapped.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
                assertTrue(name + ": card edit flag", tapped.getBooleanExtra(AddressBookDetailActivity.EDIT_EXISTING, false));
                assertNull(name + ": card tap is one intent", Shadows.shadowOf(screen).getNextStartedActivity());
            }
        });
    }

    @Test public void searchAndTopicFiltersDriveTheRealScreen() throws Exception {
        matrix(Source.DATA, SyntheticSavedActivity.class, "actual-saved-search-renders", new int[]{0}, (name, screen, p) -> {
            final RecyclerView list = screen.findViewById(R.id.address_list);
            final EditText search = screen.findViewById(R.id.address_search);
            search.setText("onion");
            assertEquals(name + ": search keeps the matching record", 1, list.getAdapter().getItemCount());
            search.setText("no-such-record");
            final View decor = screen.getWindow().getDecorView();
            assertTrue(name + ": search-empty message", shown(decor, R.id.address_no_match));
            assertFalse(name + ": search-empty is not the empty-book state", shown(decor, R.id.address_empty));
            assertFalse(name + ": list hidden", shown(decor, R.id.address_list));
            assertTrue(name + ": search stays so it can be cleared", shown(decor, R.id.address_search));
            search.setText("");
            assertEquals(name + ": clearing restores the list", RECORDS, list.getAdapter().getItemCount());
            // Topic chips: All, No topic, Privacy, Reading, Tor. Deselect All, then pick Tor through the real chip adapter.
            final RecyclerView topics = screen.findViewById(R.id.topic_list);
            final float density = screen.getResources().getDisplayMetrics().density;
            final int w = Math.round(PROFILES[0][0] * density), h = Math.round(PROFILES[0][1] * density);
            layOut(screen, w, h);
            assertEquals(name + ": All + No topic + 3 named topics", 5, topics.getChildCount());
            topics.getChildAt(0).findViewById(R.id.topic).performClick(); // All -> none
            layOut(screen, w, h);
            topics.getChildAt(4).findViewById(R.id.topic).performClick(); // Tor
            assertEquals(name + ": topic filter keeps the two Tor records", 2, list.getAdapter().getItemCount());
            search.setText("onion");
            assertEquals(name + ": search and topic compose", 1, list.getAdapter().getItemCount());
            search.setText("");
        });
    }

    /** D3: the topic list and filter follow the DAO contract (one All, one No topic, null and "" both reachable). */
    @Test public void topicChipsAndNoTopicFilterFollowTheDaoContract() throws Exception {
        for (final Source what : new Source[]{Source.DATA, Source.NULL_TOPIC}) {
            matrix(what, SyntheticSavedActivity.class, "actual-saved-topics-" + what.name().toLowerCase() + "-renders", new String[]{"en", "ru"}, new int[]{0, 2, 3}, (name, screen, p) -> {
                final RecyclerView list = screen.findViewById(R.id.address_list);
                final RecyclerView topics = screen.findViewById(R.id.topic_list);
                final float density = screen.getResources().getDisplayMetrics().density;
                final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                final int total = what == Source.DATA ? RECORDS : RECORDS - 1;
                layOut(screen, w, h);
                assertEquals(name + ": chip count (All, No topic, Privacy, Reading, Tor)", 5, topics.getAdapter().getItemCount());
                int all = 0, none = 0;
                for (int i = 0; i < topics.getChildCount(); i++) {
                    final String label = text(topics.getChildAt(i), R.id.topic);
                    if (label.equals(screen.getString(R.string.all))) all++;
                    if (label.equals(screen.getString(R.string.no_topic))) none++;
                }
                assertChipsAreDrawn(name, screen);
                assertEquals(name + ": a single All chip", 1, all);
                assertEquals(name + ": a single No topic chip", 1, none);
                assertEquals(name + ": All selects everything, including null and blank topics", total, list.getAdapter().getItemCount());
                final java.util.function.IntFunction<Boolean> checked = i -> ((com.google.android.material.chip.Chip) topics.getChildAt(i).findViewById(R.id.topic)).isChecked();
                for (int i = 0; i < 5; i++) assertTrue(name + ": All checked means every chip is checked", checked.apply(i));
                topics.getChildAt(0).findViewById(R.id.topic).performClick(); // All -> none selected
                layOut(screen, w, h);
                assertTrue(name + ": nothing selected is a filter with no match, not an empty book", shown(screen.getWindow().getDecorView(), R.id.address_no_match) && !shown(screen.getWindow().getDecorView(), R.id.address_empty));
                topics.getChildAt(1).findViewById(R.id.topic).performClick(); // No topic
                layOut(screen, w, h);
                final int noTopic = what == Source.DATA ? 2 : 1; // "" recipe + null imported (or just the null one)
                assertEquals(name + ": No topic reaches both '' and null rows", noTopic, list.getAdapter().getItemCount());
                topics.getChildAt(4).findViewById(R.id.topic).performClick(); // + Tor (multi-select)
                layOut(screen, w, h);
                assertEquals(name + ": No topic + Tor", noTopic + 2, list.getAdapter().getItemCount());
                topics.getChildAt(1).findViewById(R.id.topic).performClick(); // - No topic
                layOut(screen, w, h);
                assertEquals(name + ": deselecting No topic keeps Tor only", 2, list.getAdapter().getItemCount());
                topics.getChildAt(1).findViewById(R.id.topic).performClick(); topics.getChildAt(2).findViewById(R.id.topic).performClick(); topics.getChildAt(3).findViewById(R.id.topic).performClick();
                layOut(screen, w, h);
                assertEquals(name + ": selecting every topic returns to All", total, list.getAdapter().getItemCount());
                assertTrue(name + ": All is checked again", checked.apply(0));
                // End on the No topic filter so the saved frame shows the composition.
                topics.getChildAt(0).findViewById(R.id.topic).performClick(); layOut(screen, w, h);
                topics.getChildAt(1).findViewById(R.id.topic).performClick(); layOut(screen, w, h);
            });
        }
    }

    /** D7: a genuine no-match frame (search with no hit) with its own image, phone and wide. */
    @Test public void noMatchFrameKeepsSearchAndTopicsAndIsNotTheEmptyState() throws Exception {
        matrix(Source.DATA, SyntheticSavedActivity.class, "actual-saved-nomatch-renders", new int[]{0, 2, 3}, (name, screen, p) -> {
            final View decor = screen.getWindow().getDecorView();
            final float density = screen.getResources().getDisplayMetrics().density;
            ((EditText) screen.findViewById(R.id.address_search)).setText("no-such-record");
            layOut(screen, Math.round(PROFILES[p][0] * density), Math.round(PROFILES[p][1] * density));
            assertTrue(name + ": no-match message shown", shown(decor, R.id.address_no_match));
            assertEquals(name + ": production wording", screen.getString(R.string.address_no_match), text(decor, R.id.address_no_match));
            assertFalse(name + ": not the empty-book state", shown(decor, R.id.address_empty) || shown(decor, R.id.address_state_scroll) || shown(decor, R.id.address_full_state));
            assertFalse(name + ": not an error", shown(decor, R.id.address_error_card));
            assertTrue(name + ": search and topics stay", shown(decor, R.id.address_search) && shown(decor, R.id.topic_layout));
            assertFalse(name + ": no list", shown(decor, R.id.address_list));
            assertCommandsEnabled(name, screen);
            if (p == 3) assertTrue(name + ": the wide split stays", shown(decor, R.id.address_split));
            if (p == 3 && !AppearanceActivity.isZorro(screen)) assertTrue(name + ": no stale record and no misleading placeholder in the pane", !shown(decor, R.id.address_pane_empty) && !shown(decor, R.id.address_pane_card));
        });
    }

    /** Centre of the wide single state column inside the content area, within a pixel or two. */
    private static void assertCentredColumn(String name, AddressBookActivity screen) {
        final View decor = screen.getWindow().getDecorView();
        final View column = screen.findViewById(R.id.address_full_state);
        assertTrue(name + ": wide state column shown", shown(decor, R.id.address_full_state));
        assertFalse(name + ": the search/list/detail split is not shown in a full state", shown(decor, R.id.address_split));
        assertFalse(name + ": search and topics are not shown in a full state", shown(decor, R.id.address_search) || shown(decor, R.id.topic_layout));
        final View parent = (View) column.getParent();
        final int left = column.getLeft(), right = parent.getWidth() - column.getRight();
        assertTrue(name + ": state column is centred (" + left + " vs " + right + ")", Math.abs(left - right) <= 2);
        assertTrue(name + ": state column is a bounded single column", column.getWidth() < parent.getWidth());
    }

    @Test public void emptyBookShowsTheDesignedEmptyStateWithItsCommands() throws Exception {
        matrix(Source.EMPTY, SyntheticSavedActivity.class, "actual-saved-empty-renders", new int[]{0, 2, 3}, (name, screen, p) -> {
            final View decor = screen.getWindow().getDecorView();
            assertTrue(name + ": empty state shown", shown(decor, R.id.address_empty));
            assertFalse(name + ": not an error", shown(decor, R.id.address_error_card));
            assertFalse(name + ": list hidden", shown(decor, R.id.address_list));
            assertTrue(name + ": Add stays enabled", screen.findViewById(R.id.add_address).isEnabled());
            assertTrue(name + ": import shortcut", shown(decor, R.id.address_empty_import));
            if (p == 3) assertCentredColumn(name, screen);
            screen.findViewById(R.id.address_empty_import).performClick();
            assertEquals(BookmarkTransferActivity.class.getName(), Shadows.shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
            if (AppearanceActivity.isZorro(screen)) {
                assertTrue(name + ": E empty offers Add", shown(decor, R.id.address_empty_add));
                screen.findViewById(R.id.address_empty_add).performClick();
                assertEquals(AddressBookDetailActivity.class.getName(), Shadows.shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
            } else {
                assertTrue(name + ": B empty offers Go to Clean", shown(decor, R.id.address_empty_clean));
                screen.findViewById(R.id.address_empty_clean).performClick();
                assertEquals(crypto.crab.app.purl.ui.PurlActivity.class.getName(), Shadows.shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
            }
        });
    }

    @Test public void storageFailureIsAnErrorCardWithRetryAndLockedActionsFromTheProductionDao() throws Exception {
        matrix(Source.REAL_STORAGE, AddressBookActivity.class, "actual-saved-error-renders", new int[]{0, 2, 3}, (name, screen, p) -> {
            final View decor = screen.getWindow().getDecorView();
            final float density = screen.getResources().getDisplayMetrics().density;
            assertEquals(name + ": production message", screen.getString(R.string.address_book_unavailable),
                    ((TextView) screen.findViewById(R.id.address_list_info)).getText().toString());
            assertTrue(name + ": error card shown", shown(decor, R.id.address_error_card));
            assertFalse(name + ": failure is never presented as empty", shown(decor, R.id.address_empty) || shown(decor, R.id.address_no_match));
            assertFalse(name + ": list and topics hidden", shown(decor, R.id.address_list) || shown(decor, R.id.topic_layout));
            assertFalse(name + ": Add is disabled", screen.findViewById(R.id.add_address).isEnabled());
            assertFalse(name + ": the disabled Add is not offered as a live bar control", shown(decor, R.id.add_address));
            assertTrue(name + ": the transfer entry keeps its original availability", screen.findViewById(R.id.bookmark_transfer).isEnabled() && shown(decor, R.id.bookmark_transfer));
            assertTarget(name + ": transfer entry", screen.findViewById(R.id.bookmark_transfer), density);
            if (p == 3) assertCentredColumn(name, screen);
            screen.findViewById(R.id.bookmark_transfer).performClick();
            assertEquals(name + ": transfer entry still opens the transfer screen", BookmarkTransferActivity.class.getName(), Shadows.shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
            if (AppearanceActivity.isZorro(screen)) {
                // Approved by the user (screen-saved-list-02-user-decision.json): the entry stays available in both skins; E draws an enabled row with a truthful recheck explanation.
                final MaterialButton row = screen.findViewById(R.id.address_error_transfer);
                assertTrue(name + ": E error row shown and enabled", shown(decor, R.id.address_error_transfer) && row.isEnabled());
                assertEquals(name + ": E error row label", screen.getString(R.string.address_error_transfer), row.getText().toString());
                assertNotNull(name + ": E error row icon", row.getIcon());
                assertTarget(name + ": E error row", row, density);
                row.performClick();
                assertEquals(name + ": E error row opens the transfer screen", BookmarkTransferActivity.class.getName(), Shadows.shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
            } else assertNull(name + ": Clear keeps its header transfer entry only", screen.findViewById(R.id.address_error_transfer));
            for (int id : new int[]{R.id.address_locked_add}) {
                final MaterialButton locked = screen.findViewById(id);
                assertTrue(name + ": locked action shown", shown(decor, id));
                assertFalse(name + ": locked action is disabled", locked.isEnabled());
                assertNotNull(name + ": locked action carries its marker icon", locked.getIcon());
                assertTrue(name + ": locked action is wide and tall enough", locked.getHeight() >= Math.round(48 * density) - 1);
            }
            final View retry = screen.findViewById(R.id.address_retry);
            assertTrue(name + ": Try again shown and enabled", shown(decor, R.id.address_retry) && retry.isEnabled());
            assertTarget(name + ": Try again", retry, density);
            // Try again re-reads the same storage: still failing here, still an error (no reset, no crash, no empty state).
            retry.performClick();
            assertTrue(name + ": still an error after retry", shown(decor, R.id.address_error_card));
            assertFalse(name + ": still not empty after retry", shown(decor, R.id.address_empty));
            assertTrue(name + ": the transfer entry is still enabled after retry", screen.findViewById(R.id.bookmark_transfer).isEnabled());
            if (AppearanceActivity.isZorro(screen)) assertTrue(name + ": E header carries the refresh command", shown(decor, R.id.address_refresh));
        });
    }

    @Test public void retryRestoresEnabledCommandsWhenStorageRecovers() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (final int p : new int[]{0, 3}) {
            RuntimeEnvironment.setQualifiers("en-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (PROFILES[p][0] > PROFILES[p][1] ? "land" : "port") + "-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(1);
            for (var skin : Appearance.Skin.values()) {
                final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                source = Source.REAL_STORAGE;
                final var controller = Robolectric.buildActivity(SyntheticSavedActivity.class, new Intent(application, SyntheticSavedActivity.class));
                controller.setup();
                try {
                    final var screen = controller.get();
                    final View decor = screen.getWindow().getDecorView();
                    final String label = skin + "/" + PROFILE_NAMES[p];
                    assertTrue(label + ": starts in the error state", shown(decor, R.id.address_error_card));
                    assertFalse(label + ": Add disabled during failure", screen.findViewById(R.id.add_address).isEnabled());
                    assertTrue(label + ": transfer enabled during failure", screen.findViewById(R.id.bookmark_transfer).isEnabled());
                    source = Source.DATA; // the storage recovers
                    final View retry = screen.findViewById(skin == Appearance.Skin.ZORRO ? R.id.address_refresh : R.id.address_retry);
                    assertTrue(retry.performClick());
                    assertFalse(label + ": error card gone", shown(decor, R.id.address_error_card));
                    assertFalse(label + ": locked actions gone", shown(decor, R.id.address_locked_add));
                    assertFalse(label + ": E recheck row gone", shown(decor, R.id.address_error_transfer));
                    assertFalse(label + ": full-state column gone", shown(decor, R.id.address_full_state));
                    assertCommandsEnabled(label, screen);
                    assertTrue(label + ": search back", shown(decor, R.id.address_search));
                    assertEquals(label + ": records back", RECORDS, ((RecyclerView) screen.findViewById(R.id.address_list)).getAdapter().getItemCount());
                    if (p == 3) assertTrue(label + ": split back", shown(decor, R.id.address_split));
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }
}
