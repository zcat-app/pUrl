package crypto.crab.app.purl.ui;

import static org.junit.Assert.*;

import android.app.Application;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.button.MaterialButton;

import net.i2p.data.Base64;
import net.i2p.data.Destination;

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

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.HostNamingOwner;
import crypto.crab.app.purl.i2p.I2pNamingCodec;
import crypto.crab.app.purl.i2p.I2pNamingStore;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Production screens, views and naming transactions over the disposable host-file owner. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualI2pNamesHostTest {
    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact-font200", "wide"};
    private static final String[] ALL = {"en", "cs", "es", "ru"};
    private static final String LONG_PROVENANCE = "Copied from a synthetic forum post. The source is unverified. ".repeat(8);

    static String destination(int identity) throws Exception {
        final var bytes = new byte[387];
        new java.util.Random(identity).nextBytes(bytes);
        bytes[384] = 0;
        bytes[385] = 0;
        bytes[386] = 0;
        return new Destination(Base64.encode(bytes)).toBase64();
    }

    static I2pNamingCodec.Entry entry(String name, int identity, String provenance) throws Exception {
        return new I2pNamingCodec.Entry(name, destination(identity), provenance);
    }

    private static List<I2pNamingCodec.Entry> populated() throws Exception {
        return List.of(entry("alpha.i2p", 1, "Router console addressbook"), entry("bravo.i2p", 2, "Typed from a printed note"),
                entry("charlie-synthetic-example-with-a-long-name.i2p", 3, LONG_PROVENANCE));
    }

    private static HostNamingOwner owner() throws Exception {
        var build = Files.createDirectories(Path.of("build"));
        return new HostNamingOwner(Files.createTempDirectory(build, "i2p-names-owner-"));
    }

    private static void idle() { ShadowLooper.idleMainLooper(); }

    private static View content(I2pNamesActivity screen) {
        return ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0);
    }

    private static View view(I2pNamesActivity screen, int id) { return screen.findViewById(id); }

    private static TextView label(I2pNamesActivity screen, int id) { return screen.findViewById(id); }

    private static String text(I2pNamesActivity screen, int id) {
        assertNotNull(screen.getResources().getResourceEntryName(id), label(screen, id));
        return label(screen, id).getText().toString();
    }

    private static boolean shown(View view) { return view != null && view.isShown(); }

    private static void tap(I2pNamesActivity screen, int id) {
        View target = view(screen, id);
        assertTrue(screen.getResources().getResourceEntryName(id) + " must be enabled and shown", shown(target) && target.isEnabled());
        assertTrue(target.performClick());
        idle();
    }

    private static void type(I2pNamesActivity screen, int id, String value) {
        ((EditText) view(screen, id)).setText(value);
        idle();
    }

    private static void draft(I2pNamesActivity screen, String name, String address, String source) {
        type(screen, R.id.i2p_names_name, name);
        type(screen, R.id.i2p_names_destination, address);
        type(screen, R.id.i2p_names_provenance, source);
    }

    private static void layOut(View view, int w, int h) {
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, w, h);
    }

    private static void settle(I2pNamesActivity screen, int w, int h) {
        View view = content(screen);
        for (int i = 0; i < 5; i++) {
            idle();
            layOut(view, w, h);
            view.getViewTreeObserver().dispatchOnPreDraw();
        }
        layOut(view, w, h);
    }

    private static void chooseNamed(I2pNamesActivity screen, String name, int w, int h) {
        type(screen, R.id.i2p_names_search, name);
        settle(screen, w, h);
        chooseRow(screen, 0, w, h);
    }

    private static void chooseRow(I2pNamesActivity screen, int row, int w, int h) {
        var recycler = (RecyclerView) view(screen, R.id.i2p_names_entries);
        var layout = (LinearLayoutManager) recycler.getLayoutManager();
        var position = row + 1;
        settle(screen, w, h);
        var target = layout.findViewByPosition(position);
        if (target == null) {
            layout.scrollToPositionWithOffset(position, 0);
            settle(screen, w, h);
            target = layout.findViewByPosition(position);
        }
        assertNotNull("The requested address is laid out", target);
        assertTrue(target.performClick());
        settle(screen, w, h);
    }

    private static I2pNamingCodec.Snapshot stored(HostNamingOwner owner) throws Exception {
        return I2pNamingCodec.decode(Files.readAllBytes(owner.currentFile()));
    }

    private static void configure(Application application, String locale, int[] profile, int p,
                                  Appearance.Skin skin, Appearance.Mode mode) {
        RuntimeEnvironment.setQualifiers(locale + "-w" + profile[0] + "dp-h" + profile[1] + "dp-"
                + (profile[0] > profile[1] ? "land" : "port") + "-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(profile[2]);
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        final var selected = Appearance.defaults().select(skin).mode(mode);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }

    private static ActivityController<I2pNamesActivity> launch(Application application) {
        return Robolectric.buildActivity(I2pNamesActivity.class, new Intent(application, I2pNamesActivity.class)).setup().visible();
    }

    private static void retire(ActivityController<I2pNamesActivity> controller, HostNamingOwner owner) {
        controller.pause().stop().destroy();
        owner.drain();
        idle();
    }

    private static void openGate(I2pNamesActivity screen, int w, int h) {
        var page = (ScrollView) view(screen, R.id.i2p_names_scroll);
        page.fullScroll(View.FOCUS_DOWN);
        page.scrollTo(0, page.getChildAt(0).getHeight());
        settle(screen, w, h);
        assertTrue(view(screen, R.id.i2p_names_confirm).isEnabled());
    }

    private static void draw(String key, I2pNamesActivity screen, int w, int h, Dialog overlay) throws Exception {
        settle(screen, w, h);
        var directory = Files.createDirectories(Path.of("build", "i2p-addresses-native-host"));
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        try {
            final var canvas = new Canvas(bitmap);
            canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
            content(screen).draw(canvas);
            if (overlay != null) {
                var sheet = overlay.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                int sheetWidth = Math.min(w, 1280);
                sheet.measure(View.MeasureSpec.makeMeasureSpec(sheetWidth, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                sheet.layout(0, 0, sheetWidth, sheet.getMeasuredHeight());
                canvas.drawColor(0x66000000);
                canvas.save();
                canvas.translate((w - sheetWidth) / 2f, h - sheet.getMeasuredHeight());
                sheet.draw(canvas);
                canvas.restore();
            }
            try (var stream = new FileOutputStream(directory.resolve(key + ".png").toFile())) {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
            }
        } finally {
            bitmap.recycle();
        }
    }

    private static void drawBottom(String key, I2pNamesActivity screen, int w, int h, int page) throws Exception {
        var scroll = (ScrollView) view(screen, page);
        scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
        draw(key, screen, w, h, null);
        scroll.scrollTo(0, 0);
    }

    private static Dialog menu(I2pNamesActivity screen) {
        tap(screen, R.id.i2p_names_menu);
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
        return dialog;
    }

    private static void refresh(I2pNamesActivity screen, HostNamingOwner owner, int w, int h) {
        var dialog = menu(screen);
        View row = dialog.findViewById(R.id.i2p_names_refresh);
        assertTrue(row.isEnabled() && row.performClick());
        owner.drain();
        idle();
        owner.drain();
        settle(screen, w, h);
    }

    private static void reaches(View root, View view, int windowWidth, float density) {
        assertTrue(view.getHeight() + 1 >= Math.round(48 * density));
        final var bounds = new Rect(0, 0, view.getWidth(), view.getHeight());
        ((ViewGroup) root).offsetDescendantRectToMyCoords(view, bounds);
        assertTrue(bounds.toString(), bounds.left >= 0 && bounds.right <= windowWidth);
    }

    private static void assertMenuGeometry(Dialog dialog, boolean enabled) {
        var refresh = (MaterialButton) dialog.findViewById(R.id.i2p_names_refresh);
        var parent = (ViewGroup) refresh.getParent();
        var close = (MaterialButton) parent.getChildAt(parent.getChildCount() - 1);
        assertEquals(enabled, refresh.isEnabled());
        assertEquals(close.getLeft(), refresh.getLeft());
        assertEquals(close.getRight(), refresh.getRight());
        assertEquals(android.view.Gravity.START, refresh.getGravity() & android.view.Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK);
        assertEquals(MaterialButton.ICON_GRAVITY_START, refresh.getIconGravity());
        assertNotNull(refresh.getIcon());
    }

    @Test public void populatedFlowInEveryLocaleProfileSkinAndMode() throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        for (String locale : ALL) for (int p = 0; p < PROFILES.length; p++) {
            for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                configure(app, locale, PROFILES[p], p, skin, mode);
                final int w = PROFILES[p][0] * 2, h = PROFILES[p][1] * 2;
                final String variant = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + PROFILE_NAMES[p];
                final boolean capture = locale.equals("cs") && (p != 2 || mode == Appearance.Mode.LIGHT)
                        || locale.equals("en") && (p == 0 || p == 1);
                try (var owner = owner()) {
                    owner.seed(3, populated());
                    byte[] before = Files.readAllBytes(owner.currentFile());
                    var controller = launch(app);
                    try {
                        var screen = controller.get();
                        owner.drain();
                        settle(screen, w, h);
                        assertEquals(screen.getString(R.string.i2p_names_title), text(screen, R.id.i2p_names_heading));
                        assertFalse(shown(view(screen, R.id.i2p_names_selected)));
                        reaches(content(screen), view(screen, R.id.i2p_names_add_entry), w, 2);
                        if (capture) draw("01-overview-" + variant, screen, w, h, null);
                        if (capture) {
                            var dialog = menu(screen);
                            draw("02-menu-" + variant, screen, w, h, dialog);
                            assertMenuGeometry(dialog, true);
                            dialog.dismiss();
                        }

                        String b32 = entry("bravo.i2p", 2, "").standardB32;
                        String query = b32.substring(0, 10).toUpperCase(java.util.Locale.ROOT);
                        type(screen, R.id.i2p_names_search, query);
                        settle(screen, w, h);
                        assertEquals(3, ((RecyclerView) view(screen, R.id.i2p_names_entries)).getAdapter().getItemCount());
                        if (capture) draw("03-search-" + variant, screen, w, h, null);
                        chooseRow(screen, 0, w, h);
                        assertEquals("bravo.i2p", text(screen, R.id.i2p_names_detail_name));
                        assertEquals(destination(2), text(screen, R.id.i2p_names_selected));
                        assertEquals(b32, text(screen, R.id.i2p_names_detail_b32));
                        assertEquals("Typed from a printed note", text(screen, R.id.i2p_names_detail_provenance));
                        assertEquals(p == 3 ? 3 : p == 0 ? 9 : 7, label(screen, R.id.i2p_names_selected).getMaxLines());
                        assertTrue(label(screen, R.id.i2p_names_selected).isTextSelectable());
                        if (capture) {
                            draw("04-details-" + variant, screen, w, h, null);
                            if (p != 0) drawBottom("22-details-bottom-" + variant, screen, w, h, R.id.i2p_names_detail_scroll);
                        }
                        if (p != 3) {
                            tap(screen, R.id.i2p_names_address_help);
                            var dialog = ShadowDialog.getLatestDialog();
                            if (capture) draw("05-help-" + variant, screen, w, h, dialog);
                            assertTrue(dialog.isShowing());
                            dialog.dismiss();
                        }
                        if (p == 3) {
                            type(screen, R.id.i2p_names_search, "alpha");
                            assertFalse(shown(view(screen, R.id.i2p_names_selected)));
                            chooseNamed(screen, "bravo", w, h);
                        }
                        tap(screen, R.id.i2p_names_edit_selected);
                        settle(screen, w, h);
                        assertFalse(shown(view(screen, R.id.i2p_names_entries)));
                        assertEquals(destination(2), text(screen, R.id.i2p_names_destination));
                        assertEquals(p == 1 || p == 2 ? 7 : 9, label(screen, R.id.i2p_names_destination).getMaxLines());
                        assertEquals(screen.getString(R.string.i2p_names_save_after_review), text(screen, R.id.i2p_names_review_note));
                        assertTrue(view(screen, R.id.i2p_names_add).isEnabled());
                        assertTrue(view(screen, R.id.i2p_names_replace).isEnabled());
                        if (capture) {
                            draw("06-editor-" + variant, screen, w, h, null);
                            if (p != 0) drawBottom("23-editor-bottom-" + variant, screen, w, h, R.id.i2p_names_scroll);
                        }
                        type(screen, R.id.i2p_names_destination, destination(4));
                        tap(screen, R.id.i2p_names_replace);
                        owner.drain();
                        settle(screen, w, h);
                        assertFalse(shown(view(screen, R.id.i2p_names_name)));
                        assertEquals(destination(2), wellValue(screen, R.id.i2p_names_old_container, R.id.i2p_names_entry_dest));
                        assertEquals(destination(4), wellValue(screen, R.id.i2p_names_new_container, R.id.i2p_names_entry_dest));
                        if (skin == Appearance.Skin.ZORRO) assertFalse(view(screen, R.id.i2p_names_confirm).isEnabled());
                        if (capture) draw("07-replace-review-" + variant, screen, w, h, null);
                        openGate(screen, w, h);
                        if (capture) draw("08-ready-review-" + variant, screen, w, h, null);
                        tap(screen, R.id.i2p_names_cancel);
                        assertEquals(destination(4), text(screen, R.id.i2p_names_destination));
                        assertArrayEquals(before, Files.readAllBytes(owner.currentFile()));
                    } finally {
                        retire(controller, owner);
                    }
                }
            }
        }
    }

    private static String wellValue(I2pNamesActivity screen, int container, int field) {
        return ((TextView) view(screen, container).findViewById(field)).getText().toString();
    }

    @Test public void approvedAddressHelpRendersAtNormalAndLargeText() throws Exception {
        var app = ApplicationProvider.<Application>getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            for (int profile = 0; profile <= 1; profile++) {
                configure(app, "cs", PROFILES[profile], profile, skin, Appearance.Mode.LIGHT);
                try (var owner = owner()) {
                    owner.seed(1, populated());
                    var controller = launch(app);
                    try {
                        var screen = controller.get();
                        owner.drain();
                        chooseNamed(screen, "alpha", 822, 1782);
                        var prefix = "address-help-option-" + skin.name() + "-" + PROFILES[profile][2];
                        draw(prefix + "-details", screen, 822, 1782, null);
                        var help = view(screen, R.id.i2p_names_address_help);
                        assertTrue(help.isShown());
                        assertEquals(96, help.getWidth());
                        assertEquals(96, help.getHeight());
                        tap(screen, R.id.i2p_names_address_help);
                        var sheet = ShadowDialog.getLatestDialog();
                        assertTrue(sheet.isShowing());
                        draw(prefix + "-sheet", screen, 822, 1782, sheet);
                        sheet.dismiss();
                    } finally {
                        retire(controller, owner);
                    }
                }
            }
        }
    }

    @Test public void exactAddReplaceDeleteAndSetupOnlyAcceptOnce() throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        final int w = 822, h = 1782;
        for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            for (int p : new int[]{0, 1}) {
                configure(app, "cs", PROFILES[p], p, skin, mode);
                final var key = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-cs-" + PROFILE_NAMES[p];
                try (var owner = owner()) {
                    var controller = launch(app);
                    try {
                        var screen = controller.get();
                        owner.drain();
                        settle(screen, w, h);
                        draw("09-first-use-" + key, screen, w, h, null);
                        tap(screen, R.id.i2p_names_setup_empty);
                        owner.drain();
                        settle(screen, w, h);
                        draw("10-setup-review-" + key, screen, w, h, null);
                        assertEquals(screen.getString(R.string.i2p_names_empty_consent), text(screen, R.id.i2p_names_confirmation));
                        tap(screen, R.id.i2p_names_cancel);
                        assertFalse(owner.hasEnrolment());
                        tap(screen, R.id.i2p_names_setup_empty);
                        owner.drain();
                        settle(screen, w, h);
                        acceptAndReopen(screen, owner, w, h);
                        assertEquals(1, stored(owner).generation);
                        assertTrue(stored(owner).entries.isEmpty());
                        assertFalse(shown(view(screen, R.id.i2p_names_setup_empty)));
                        draw("11-empty-" + key, screen, w, h, null);

                        tap(screen, R.id.i2p_names_add_entry);
                        assertFalse(view(screen, R.id.i2p_names_replace).isEnabled());
                        draft(screen, "delta.i2p", destination(4), "Synthetic source");
                        draw("12-add-editor-" + key, screen, w, h, null);
                        if (p != 0) drawBottom("24-add-editor-bottom-" + key, screen, w, h, R.id.i2p_names_scroll);
                        tap(screen, R.id.i2p_names_add);
                        owner.drain();
                        settle(screen, w, h);
                        draw("13-add-review-" + key, screen, w, h, null);
                        assertTrue(shown(view(screen, R.id.i2p_names_confirm)));
                        assertTrue(shown(view(screen, R.id.i2p_names_cancel)));
                        assertEquals("delta.i2p", wellValue(screen, R.id.i2p_names_new_container, R.id.i2p_names_entry_name));
                        assertEquals(destination(4), wellValue(screen, R.id.i2p_names_new_container, R.id.i2p_names_entry_dest));
                        assertEquals(1, stored(owner).generation);
                        openGate(screen, w, h);
                        tap(screen, R.id.i2p_names_confirm);
                        assertFalse(view(screen, R.id.i2p_names_confirm).isEnabled());
                        draw("14-saving-" + key, screen, w, h, null);
                        assertEquals(screen.getString(R.string.i2p_names_saving), text(screen, R.id.i2p_names_saving_status));
                        assertEquals(1, stored(owner).generation);
                        owner.drain();
                        idle();
                        owner.drain();
                        settle(screen, w, h);
                        assertEquals(2, stored(owner).generation);
                        assertEquals("Synthetic source", stored(owner).entries.getFirst().provenance);
                        assertEquals(screen.getString(R.string.i2p_names_saved), text(screen, R.id.i2p_names_status));
                        assertTrue(view(screen, R.id.i2p_names_add_entry).isEnabled());
                        draw("15-saved-and-reopened-" + key, screen, w, h, null);
                        chooseNamed(screen, "delta.i2p", w, h);
                        tap(screen, R.id.i2p_names_edit_selected);
                        tap(screen, R.id.i2p_names_replace);
                        owner.drain();
                        settle(screen, w, h);
                        assertEquals(screen.getString(R.string.i2p_names_unchanged), text(screen, R.id.i2p_names_editor_message));
                        type(screen, R.id.i2p_names_name, "Bad name.i2p");
                        tap(screen, R.id.i2p_names_add);
                        owner.drain();
                        settle(screen, w, h);
                        assertEquals(screen.getString(R.string.i2p_names_invalid), text(screen, R.id.i2p_names_editor_message));
                        draw("25-editor-refusal-" + key, screen, w, h, null);
                        type(screen, R.id.i2p_names_name, "alias.i2p");
                        tap(screen, R.id.i2p_names_add);
                        owner.drain();
                        settle(screen, w, h);
                        assertEquals("alias.i2p", wellValue(screen, R.id.i2p_names_new_container, R.id.i2p_names_entry_name));
                        tap(screen, R.id.i2p_names_cancel);
                        assertEquals(2, stored(owner).generation);
                        type(screen, R.id.i2p_names_name, "delta.i2p");
                        type(screen, R.id.i2p_names_destination, destination(5));
                        tap(screen, R.id.i2p_names_replace);
                        owner.drain();
                        settle(screen, w, h);
                        acceptAndReopen(screen, owner, w, h);
                        assertEquals(3, stored(owner).generation);
                        assertEquals(destination(5), stored(owner).entries.getFirst().destination);
                        chooseNamed(screen, "delta.i2p", w, h);
                        tap(screen, R.id.i2p_names_delete);
                        owner.drain();
                        settle(screen, w, h);
                        draw("16-delete-review-" + key, screen, w, h, null);
                        assertTrue(shown(view(screen, R.id.i2p_names_confirm)));
                        assertTrue(shown(view(screen, R.id.i2p_names_cancel)));
                        assertEquals("delta.i2p", wellValue(screen, R.id.i2p_names_old_container, R.id.i2p_names_entry_name));
                        assertEquals(destination(5), wellValue(screen, R.id.i2p_names_old_container, R.id.i2p_names_entry_dest));
                        tap(screen, R.id.i2p_names_cancel);
                        assertTrue(shown(view(screen, R.id.i2p_names_selected)));
                        tap(screen, R.id.i2p_names_delete);
                        owner.drain();
                        settle(screen, w, h);
                        acceptAndReopen(screen, owner, w, h);
                        assertEquals(4, stored(owner).generation);
                        assertTrue(stored(owner).entries.isEmpty());
                    } finally {
                        retire(controller, owner);
                    }
                }
            }
        }
    }

    private static void acceptAndReopen(I2pNamesActivity screen, HostNamingOwner owner, int w, int h) {
        openGate(screen, w, h);
        tap(screen, R.id.i2p_names_confirm);
        owner.drain();
        idle();
        owner.drain();
        settle(screen, w, h);
        assertTrue(view(screen, R.id.i2p_names_add_entry).isEnabled());
        assertFalse(shown(view(screen, R.id.i2p_names_confirm)));
    }

    @Test public void queryRecyclesAllRowsAndBackKeepsQueryPositionAndFocus() throws Exception {
        var app = ApplicationProvider.<Application>getApplicationContext();
        configure(app, "en", PROFILES[0], 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        final int w = 822, h = 1782;
        try (var owner = owner()) {
            var full = new ArrayList<I2pNamingCodec.Entry>();
            for (int i = 0; i < I2pNamingCodec.MAX_MAPPINGS; i++)
                full.add(entry(String.format(java.util.Locale.ROOT, "entry-%04d.i2p", i), i + 1, ""));
            owner.seed(1, full);
            var controller = launch(app);
            try {
                var screen = controller.get();
                owner.drain();
                settle(screen, w, h);
                var entries = (RecyclerView) view(screen, R.id.i2p_names_entries);
                var layout = (LinearLayoutManager) entries.getLayoutManager();
                assertEquals(full.size() + 2, entries.getAdapter().getItemCount());
                assertTrue(entries.getChildCount() < 30);
                assertEquals("entry-0000.i2p", ((TextView) layout.findViewByPosition(1).findViewById(R.id.i2p_names_row_name)).getText().toString());
                chooseRow(screen, full.size() - 1, w, h);
                assertEquals("entry-1023.i2p", text(screen, R.id.i2p_names_detail_name));
                tap(screen, R.id.i2p_names_back);
                settle(screen, w, h);
                assertTrue(layout.findLastVisibleItemPosition() >= full.size());
                type(screen, R.id.i2p_names_search, "entry-07");
                settle(screen, w, h);
                layout.scrollToPositionWithOffset(36, 0);
                settle(screen, w, h);
                int before = layout.findFirstVisibleItemPosition();
                var selected = layout.findViewByPosition(before + 1);
                assertTrue(selected.performClick());
                tap(screen, R.id.i2p_names_back);
                settle(screen, w, h);
                assertEquals("entry-07", text(screen, R.id.i2p_names_search));
                assertEquals(before, layout.findFirstVisibleItemPosition());
                assertTrue(selected.isFocused());
                type(screen, R.id.i2p_names_search, "no-synthetic-match");
                settle(screen, w, h);
                assertEquals(screen.getString(R.string.i2p_names_no_results), text(screen, R.id.i2p_names_list_empty));
                assertEquals(2, entries.getAdapter().getItemCount());
            } finally {
                retire(controller, owner);
            }
        }
    }

    @Test public void backAndRecreationKeepDraftAndDelayedPreparationDoesNotReopenReview() throws Exception {
        var app = ApplicationProvider.<Application>getApplicationContext();
        final int w = 822, h = 1782;
        for (var skin : Appearance.Skin.values()) {
            configure(app, "cs", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            final var key = skin.name().toLowerCase() + "-light-cs-phone";
            try (var owner = owner()) {
                owner.seed(1, populated());
                var controller = launch(app);
                try {
                    var screen = controller.get();
                    owner.drain();
                    settle(screen, w, h);
                    chooseNamed(screen, "bravo", w, h);
                    tap(screen, R.id.i2p_names_edit_selected);
                    draft(screen, "bravo.i2p", destination(9), "kept");
                    tap(screen, R.id.i2p_names_replace);
                    tap(screen, R.id.i2p_names_back);
                    owner.drain();
                    settle(screen, w, h);
                    assertFalse(shown(view(screen, R.id.i2p_names_confirm)));
                    assertEquals("kept", text(screen, R.id.i2p_names_provenance));
                    tap(screen, R.id.i2p_names_replace);
                    owner.drain();
                    settle(screen, w, h);
                    openGate(screen, w, h);
                    controller.recreate();
                    screen = controller.get();
                    settle(screen, w, h);
                    assertEquals(destination(9), wellValue(screen, R.id.i2p_names_new_container, R.id.i2p_names_entry_dest));
                    assertEquals(skin == Appearance.Skin.CLEAR, view(screen, R.id.i2p_names_confirm).isEnabled());
                    tap(screen, R.id.i2p_names_cancel);
                    tap(screen, R.id.i2p_names_editor_cancel);
                    tap(screen, R.id.i2p_names_back);
                    settle(screen, w, h);
                    draw("17-kept-draft-" + key, screen, w, h, null);
                    tap(screen, R.id.i2p_names_add_entry);
                    var conflict = ShadowDialog.getLatestDialog();
                    draw("18-draft-conflict-" + key, screen, w, h, conflict);
                    assertTrue(conflict.isShowing());
                    conflict.dismiss();
                    tap(screen, R.id.i2p_names_resume_draft);
                    assertEquals("bravo.i2p", text(screen, R.id.i2p_names_name));
                    assertEquals(destination(9), text(screen, R.id.i2p_names_destination));
                    assertEquals(1, stored(owner).generation);
                } finally {
                    retire(controller, owner);
                }
            }
        }
    }

    @Test public void cancellingDeleteAndEditReturnsToTheSelectedAddressAcrossWindowSizes() throws Exception {
        var app = ApplicationProvider.<Application>getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            configure(app, "cs", PROFILES[3], 3, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(1, populated());
                byte[] accepted = Files.readAllBytes(owner.currentFile());
                var controller = launch(app);
                try {
                    owner.drain();
                    var screen = controller.get();
                    assertTrue(screen.getResources().getConfiguration().screenWidthDp >= 600);
                    chooseNamed(screen, "bravo", 1800, 1200);
                    tap(screen, R.id.i2p_names_delete);
                    owner.drain();
                    settle(screen, 1800, 1200);
                    draw("review-fix-01-wide-delete-" + skin.name(), screen, 1800, 1200, null);

                    configure(app, "cs", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
                    controller.recreate();
                    screen = controller.get();
                    settle(screen, 822, 1782);
                    assertTrue(screen.getResources().getConfiguration().screenWidthDp < 600);
                    tap(screen, R.id.i2p_names_cancel);
                    settle(screen, 822, 1782);
                    assertTrue(shown(view(screen, R.id.i2p_names_selected)));
                    assertEquals("bravo.i2p", text(screen, R.id.i2p_names_detail_name));
                    draw("review-fix-02-compact-details-" + skin.name(), screen, 822, 1782, null);
                    tap(screen, R.id.i2p_names_back);
                    settle(screen, 822, 1782);
                    assertEquals("bravo", text(screen, R.id.i2p_names_search));
                    var recycler = (RecyclerView) view(screen, R.id.i2p_names_entries);
                    assertTrue(recycler.findViewHolderForAdapterPosition(1).itemView.isFocused());
                    draw("review-fix-03-returned-list-" + skin.name(), screen, 822, 1782, null);

                    chooseNamed(screen, "bravo", 822, 1782);
                    tap(screen, R.id.i2p_names_edit_selected);
                    configure(app, "cs", PROFILES[3], 3, skin, Appearance.Mode.LIGHT);
                    controller.recreate();
                    settle(controller.get(), 1800, 1200);
                    configure(app, "cs", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
                    controller.recreate();
                    screen = controller.get();
                    settle(screen, 822, 1782);
                    tap(screen, R.id.i2p_names_editor_cancel);
                    assertTrue(shown(view(screen, R.id.i2p_names_selected)));
                    assertEquals("bravo.i2p", text(screen, R.id.i2p_names_detail_name));
                    assertArrayEquals(accepted, Files.readAllBytes(owner.currentFile()));
                } finally {
                    retire(controller, owner);
                }
            }
        }
    }

    @Test public void invalidFeedbackFollowsOnlyTheRejectedDraftVersion() throws Exception {
        var app = ApplicationProvider.<Application>getApplicationContext();
        int w = 822, h = 1782;
        for (var skin : Appearance.Skin.values()) {
            configure(app, "cs", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(1, populated());
                var controller = launch(app);
                try {
                    var screen = controller.get();
                    owner.drain();
                    settle(screen, w, h);
                    chooseNamed(screen, "bravo", w, h);
                    tap(screen, R.id.i2p_names_edit_selected);
                    type(screen, R.id.i2p_names_destination, "invalid");
                    tap(screen, R.id.i2p_names_replace);
                    owner.drain();
                    settle(screen, w, h);
                    var message = view(screen, R.id.i2p_names_editor_message);
                    assertTrue(shown(message));
                    var warning = screen.getString(R.string.i2p_names_invalid);
                    assertEquals(warning, text(screen, R.id.i2p_names_editor_message));
                    draw("review-fix-04-refused-draft-" + skin.name(), screen, w, h, null);

                    tap(screen, R.id.i2p_names_editor_cancel);
                    tap(screen, R.id.i2p_names_back);
                    assertFalse(shown(view(screen, R.id.i2p_names_status)));
                    chooseNamed(screen, "alpha", w, h);
                    assertEquals("alpha.i2p", text(screen, R.id.i2p_names_detail_name));
                    var warnings = new ArrayList<View>();
                    view(screen, R.id.i2p_names_selection_block).findViewsWithText(warnings, warning, View.FIND_VIEWS_WITH_TEXT);
                    assertFalse(warnings.stream().anyMatch(ActualI2pNamesHostTest::shown));
                    draw("review-fix-05-unrelated-details-" + skin.name(), screen, w, h, null);

                    tap(screen, R.id.i2p_names_back);
                    tap(screen, R.id.i2p_names_resume_draft);
                    assertTrue(shown(message));
                    assertEquals(warning, text(screen, R.id.i2p_names_editor_message));
                    type(screen, R.id.i2p_names_destination, destination(9));
                    assertFalse(shown(message));
                    assertEquals(1, stored(owner).generation);
                } finally {
                    retire(controller, owner);
                }
            }
        }
    }

    @Test public void staleAndDamagedStorageRequireExplicitRereadAndKeepTheOriginalDraftTarget() throws Exception {
        var app = ApplicationProvider.<Application>getApplicationContext();
        final int w = 822, h = 1782;
        for (var skin : Appearance.Skin.values()) {
            configure(app, "cs", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            final var key = skin.name().toLowerCase() + "-light-cs-phone";
            try (var owner = owner()) {
                owner.seed(1, populated());
                var controller = launch(app);
                try {
                    var screen = controller.get();
                    owner.drain();
                    settle(screen, w, h);
                    chooseNamed(screen, "bravo", w, h);
                    tap(screen, R.id.i2p_names_edit_selected);
                    draft(screen, "bravo.i2p", destination(5), "draft");
                    tap(screen, R.id.i2p_names_replace);
                    owner.drain();
                    settle(screen, w, h);
                    openGate(screen, w, h);
                    owner.seed(2, List.of(entry("bravo.i2p", 4, "External generation")));
                    byte[] bytes = Files.readAllBytes(owner.currentFile());
                    tap(screen, R.id.i2p_names_confirm);
                    owner.drain();
                    settle(screen, w, h);
                    assertEquals(screen.getString(R.string.i2p_names_stale), text(screen, R.id.i2p_names_status));
                    assertArrayEquals(bytes, Files.readAllBytes(owner.currentFile()));
                    draw("19-stale-" + key, screen, w, h, null);
                    refresh(screen, owner, w, h);
                    tap(screen, R.id.i2p_names_resume_draft);
                    assertEquals(destination(5), text(screen, R.id.i2p_names_destination));
                    assertFalse(view(screen, R.id.i2p_names_replace).isEnabled());
                    assertEquals(screen.getString(R.string.i2p_names_target_changed), text(screen, R.id.i2p_names_editor_message));
                    tap(screen, R.id.i2p_names_editor_cancel);
                    byte[] corrupt = {1, 2, 3};
                    owner.corrupt(corrupt);
                    refresh(screen, owner, w, h);
                    assertEquals(screen.getString(R.string.i2p_names_corrupt), text(screen, R.id.i2p_names_status));
                    assertFalse(view(screen, R.id.i2p_names_add_entry).isEnabled());
                    assertFalse(shown(view(screen, R.id.i2p_names_setup_empty)));
                    assertArrayEquals(corrupt, Files.readAllBytes(owner.currentFile()));
                    draw("20-damaged-" + key, screen, w, h, null);
                } finally {
                    retire(controller, owner);
                }
            }
        }
    }

    @Test public void routeBlockAndUncertainSaveStayDistinctFromAnInterveningStage() throws Exception {
        var app = ApplicationProvider.<Application>getApplicationContext();
        final int w = 822, h = 1782;
        for (var skin : Appearance.Skin.values()) {
            configure(app, "cs", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            final var key = skin.name().toLowerCase() + "-light-cs-phone";
            try (var owner = owner()) {
                owner.seed(1, populated());
                var initialReader = owner.session().tryOpen();
                owner.drain();
                initialReader.close();
                owner.drain();
                var route = owner.session().tryJoin(owner.session().revision(), 1);
                assertNotNull(route);
                var controller = launch(app);
                try {
                    var screen = controller.get();
                    owner.drain();
                    settle(screen, w, h);
                    tap(screen, R.id.i2p_names_add_entry);
                    draft(screen, "delta.i2p", destination(4), "example");
                    tap(screen, R.id.i2p_names_add);
                    owner.drain();
                    settle(screen, w, h);
                    openGate(screen, w, h);
                    tap(screen, R.id.i2p_names_confirm);
                    owner.drain();
                    settle(screen, w, h);
                    assertEquals(screen.getString(R.string.i2p_names_route_blocked), text(screen, R.id.i2p_names_status));
                    assertFalse(route.isCurrent());
                    assertEquals(1, stored(owner).generation);
                    draw("26-route-blocked-" + key, screen, w, h, null);

                    route.releaseAfterRetirement();
                    refresh(screen, owner, w, h);
                    tap(screen, R.id.i2p_names_resume_draft);
                    tap(screen, R.id.i2p_names_add);
                    owner.drain();
                    settle(screen, w, h);
                    owner.failSync = true;
                    openGate(screen, w, h);
                    tap(screen, R.id.i2p_names_confirm);
                    owner.drain();
                    settle(screen, w, h);
                    assertEquals(screen.getString(R.string.i2p_names_uncertain), text(screen, R.id.i2p_names_status));
                    assertEquals(2, stored(owner).generation); // The rename happened and the durability witness failed.
                    assertEquals(0, owner.pending());
                    draw("27-uncertain-" + key, screen, w, h, null);
                    owner.failSync = false;
                    refresh(screen, owner, w, h);
                    assertEquals(2, stored(owner).generation);
                    owner.keepInterruptedStage();
                    refresh(screen, owner, w, h);
                    assertEquals(screen.getString(R.string.i2p_names_ambiguous), text(screen, R.id.i2p_names_status));
                    assertFalse(view(screen, R.id.i2p_names_add_entry).isEnabled());
                    assertFalse(shown(view(screen, R.id.i2p_names_setup_empty)));
                    assertEquals(2, stored(owner).generation);
                    draw("28-ambiguous-" + key, screen, w, h, null);
                } finally {
                    retire(controller, owner);
                }
            }
        }
    }

    @Test public void blockedWriterLeavesMenuAvailableWithLeftAlignedDisabledRefresh() throws Exception {
        var app = ApplicationProvider.<Application>getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            for (int p : new int[]{0, 1}) {
                configure(app, "cs", PROFILES[p], p, skin, mode);
                int w = PROFILES[p][0] * 2, h = PROFILES[p][1] * 2;
                try (var owner = owner()) {
                    owner.seed(1, populated());
                    var writer = owner.session().tryOpen();
                    owner.drain();
                    owner.failClose = true;
                    writer.close();
                    owner.drain();
                    assertTrue(owner.session().isWriterBlocked());
                    var controller = launch(app);
                    try {
                        var screen = controller.get();
                        settle(screen, w, h);
                        assertEquals(screen.getString(R.string.i2p_names_close_failed), text(screen, R.id.i2p_names_status));
                        var dialog = menu(screen);
                        var variant = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-cs-" + PROFILE_NAMES[p];
                        draw("21-blocked-menu-" + variant, screen, w, h, dialog);
                        assertMenuGeometry(dialog, false);
                        var refresh = (MaterialButton) dialog.findViewById(R.id.i2p_names_refresh);
                        assertEquals(skin == Appearance.Skin.ZORRO ? 88 : 36, refresh.getIconSize());
                        if (skin == Appearance.Skin.ZORRO) assertNull(refresh.getIconTint());
                        refresh.performClick(); // The same guarded handler also refuses stale or programmatic entry.
                        assertEquals(0, owner.pending());
                        assertTrue(owner.session().isWriterBlocked());
                        assertEquals(1, stored(owner).generation);
                        dialog.dismiss();
                    } finally {
                        retire(controller, owner);
                    }
                }
            }
        }
    }

    @Test public void pasteAttributionAndDerivedB32UseExactEditorValues() throws Exception {
        var app = ApplicationProvider.<Application>getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            configure(app, "en", PROFILES[0], 0, skin, Appearance.Mode.LIGHT);
            try (var owner = owner()) {
                owner.seed(1, populated());
                var controller = launch(app);
                try {
                    var screen = controller.get();
                    owner.drain();
                    settle(screen, 822, 1782);
                    tap(screen, R.id.i2p_names_add_entry);
                    var field = (EditText) view(screen, R.id.i2p_names_destination);
                    var count = R.id.i2p_names_destination_count;
                    var exact = destination(9);
                    assertFalse(shown(view(screen, count)));
                    type(screen, R.id.i2p_names_destination, exact);
                    assertEquals(screen.getString(R.string.i2p_names_count, exact.length()), text(screen, count));
                    assertEquals(screen.getString(R.string.i2p_names_derived, entry("x.i2p", 9, "").standardB32),
                            text(screen, R.id.i2p_names_derived));
                    field.setText("typed");
                    field.setSelection(0, 5);
                    receive(field, exact, ContentInfoCompat.SOURCE_CLIPBOARD);
                    assertEquals(exact, field.getText().toString());
                    assertEquals(screen.getString(R.string.i2p_names_count_pasted, exact.length()), text(screen, count));
                    field.setText("PRE");
                    field.setSelection(3);
                    receive(field, exact, ContentInfoCompat.SOURCE_CLIPBOARD);
                    assertEquals("PRE" + exact, field.getText().toString());
                    assertEquals(screen.getString(R.string.i2p_names_count_partial, exact.length() + 3), text(screen, count));
                    assertEquals(screen.getString(R.string.i2p_names_derived_none), text(screen, R.id.i2p_names_derived));
                    field.getText().append("x");
                    assertEquals(screen.getString(R.string.i2p_names_count, exact.length() + 4), text(screen, count));
                    field.setText("");
                    receive(field, exact, ContentInfoCompat.SOURCE_DRAG_AND_DROP);
                    assertEquals(screen.getString(R.string.i2p_names_count, exact.length()), text(screen, count));
                    assertEquals(1, stored(owner).generation);
                } finally {
                    retire(controller, owner);
                }
            }
        }
    }

    private static void receive(EditText field, String exact, int source) {
        ViewCompat.performReceiveContent(field, new ContentInfoCompat.Builder(ClipData.newPlainText("fixture", exact), source).build());
        idle();
    }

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
                    assertOutgoingIsCanonical(tag + " details name", screen, label(screen, R.id.i2p_names_detail_name), longName);
                    assertOutgoingIsCanonical(tag + " details b32", screen, label(screen, R.id.i2p_names_detail_b32), charlie.standardB32);
                    assertOutgoingIsCanonical(tag + " details address", screen, label(screen, R.id.i2p_names_selected), charlie.destination);
                    assertOutgoingIsCanonical(tag + " details provenance", screen, label(screen, R.id.i2p_names_detail_provenance), provenance);
                    tap(screen, R.id.i2p_names_edit_selected);
                    assertEquals(longName, text(screen, R.id.i2p_names_name));
                    assertEquals(charlie.destination, text(screen, R.id.i2p_names_destination));
                    assertEquals(provenance, text(screen, R.id.i2p_names_provenance));
                    assertEquals(3, stored(owner).generation);
                    tap(screen, R.id.i2p_names_editor_cancel);
                    tap(screen, R.id.i2p_names_delete);
                    owner.drain();
                    settle(screen, w, h);
                    final var old = (ViewGroup) view(screen, R.id.i2p_names_old_container);
                    final TextView nameView = old.findViewById(R.id.i2p_names_entry_name), b32View = old.findViewById(R.id.i2p_names_entry_b32);
                    assertOutgoingIsCanonical(tag + " review name", screen, nameView, longName);
                    assertOutgoingIsCanonical(tag + " review b32", screen, b32View, charlie.standardB32);
                    // Destination and provenance are plain selectable text; the provenance really holds U+200B and a surrogate pair.
                    final TextView dest = old.findViewById(R.id.i2p_names_entry_dest), prov = old.findViewById(R.id.i2p_names_entry_prov);
                    assertTrue(tag + ": selectable", dest.isTextSelectable() && prov.isTextSelectable());
                    assertOutgoingIsCanonical(tag + " review provenance", screen, prov, provenance);
                    assertOutgoingIsCanonical(tag + " review destination", screen, dest, charlie.destination);
                    path(tag + " review name", "break opportunities are spans over existing characters", () -> assertBreakOpportunitiesOnly(tag + " review name", nameView, longName, true));
                    tap(screen, R.id.i2p_names_cancel); settle(screen, w, h);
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
                    final TextView record = label(screen, R.id.i2p_names_detail_name);
                    final String identity = longName;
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
                        tap(screen, R.id.i2p_names_cancel);
                        tap(screen, R.id.i2p_names_back);
                        settle(screen, w, h);
                    }
                } finally { retire(controller, owner); }
            }
        }
    }

}
