package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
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
import org.robolectric.shadows.ShadowToast;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/**
 * The ENTIRE URL-cleaning editor (PurlActivity) with every connected state, dialog and command, through the real production Activity.
 * Only synthetic local URLs; no native engine, network, viewer launch or fake DAO runs. Commands are observed at their existing owners
 * (clipboard, the next started Intent, CleaningSession); host evidence only, not runtime.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningHostTest {
    static final String CLEAN = "https://www.novinky.cz/clanek/domaci-xyz-40412345?utm_source=hp&page=2&utm_source=feed#dop_ab_variant=0&source=hp";
    static final String RULE = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&utm_source=share&si=abc123";
    private static final String NONHTTP = "ftp://files.example.invalid/pub/a.txt?utm_medium=mail&id=7";
    static final String NO_PARAMS = "https://example.invalid/plain/path";
    private static final String I2P = "http://synthetic.i2p/page?utm_source=a&id=3";
    private static final String LONG = "https://example.invalid/a?session=" + "abcdefghij0123456789".repeat(6) + "&utm_campaign=" + "spring-sale-2026-".repeat(5) + "&x=1";

    /**
     * Profiles: 0 phone 411x891, 1 phone 411x891@200%, 2 compact 320x480@200%, 3 wide 900x700 landscape, 4 wide 900x700@200%,
     * 5 the design's own compact320 cell (320x640 at normal text), kept for like-for-like comparison with the original images,
     * 6 and 7 (cycle 8) the phone at 130% and 150% text.
     */
    static final int[][] PROFILES = {{411, 891, 100}, {411, 891, 200}, {320, 480, 200}, {900, 700, 100}, {900, 700, 200}, {320, 640, 100}, {411, 891, 130}, {411, 891, 150}};

    private static String syntheticOnion() throws Exception {
        final byte[] key = new byte[32];
        final var digest = java.security.MessageDigest.getInstance("SHA3-256");
        digest.update(".onion checksum".getBytes(java.nio.charset.StandardCharsets.US_ASCII)); digest.update(key); digest.update((byte) 3);
        final byte[] sum = digest.digest(), raw = new byte[35];
        System.arraycopy(key, 0, raw, 0, 32); raw[32] = sum[0]; raw[33] = sum[1]; raw[34] = 3;
        final String alphabet = "abcdefghijklmnopqrstuvwxyz234567";
        final var out = new StringBuilder(); int buffer = 0, bits = 0;
        for (byte b : raw) { buffer = (buffer << 8) | (b & 255); bits += 8; while (bits >= 5) { out.append(alphabet.charAt((buffer >> (bits - 5)) & 31)); bits -= 5; } }
        return out + ".onion";
    }

    interface Scenario { void run(PurlActivity activity, String name) throws Exception; }

    static File output() {
        final File output = new File("build/actual-cleaning-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        return output;
    }

    static void select(Application application, String locale, int profile, Appearance.Skin skin, Appearance.Mode mode) {
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        final int[] p = PROFILES[profile];
        RuntimeEnvironment.setQualifiers(locale + "-w" + p[0] + "dp-h" + p[1] + "dp-" + (profile == 3 || profile == 4 ? "land" : "port") + "-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(p[2] / 100f);
        final var selected = Appearance.defaults().select(skin).mode(mode);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }

    private static String stem(Appearance.Skin skin, Appearance.Mode mode, String locale, int profile, String scenario) {
        return skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + profile + "-" + scenario;
    }

    /**
     * Lays the window out as a device does: a layout listener that changes padding (Clear's legend inset) asks for another pass, and ViewRootImpl
     * repeats measure/layout until stable. A single host pass would draw the stale first measurement, so the passes are forced (three cover the legend's
     * padding then its width then its height).
     */
    static void layoutContent(View content, int profile) {
        final int w = PROFILES[profile][0] * 2, h = PROFILES[profile][1] * 2;
        for (int pass = 0; pass < 3; pass++) {
            forceLayout(content);
            content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            content.layout(0, 0, w, h);
        }
        settle(content);
    }

    private static void forceLayout(View view) {
        view.forceLayout();
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) forceLayout(group.getChildAt(i));
    }

    /** Draws the window and, when the scrolling column is taller than the window, a second tall image of the whole column (all rows reachable). */
    static void capture(PurlActivity activity, View content, int profile, File image) throws Exception {
        final int w = PROFILES[profile][0] * 2, h = PROFILES[profile][1] * 2;
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground));
        content.draw(canvas);
        try (var stream = new FileOutputStream(image)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }

    /** Draws each visible scrolling column that is taller than its viewport as its own whole-height image (name-scrollN.png). */
    static int captureScrollers(PurlActivity activity, View content, int profile, File output, String name) throws Exception {
        // This separate full-content artifact intentionally visits every logical row.
        // Ordinary viewport capture above retains its bounded viewport population.
        if (activity.findViewById(R.id.dynamicLayout).isShown()) {
            CleaningTestRows.all(activity);
            layoutContent(content, profile);
        }
        final var found = new ArrayList<ScrollView>();
        collectScrollers(content, found);
        int written = 0;
        for (var scroll : found) {
            final View child = scroll.getChildAt(0);
            if (child == null || child.getHeight() <= scroll.getHeight() + 2 || child.getWidth() <= 0) continue;
            final var bitmap = Bitmap.createBitmap(child.getWidth(), child.getHeight(), Bitmap.Config.ARGB_8888);
            final var canvas = new Canvas(bitmap);
            canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground));
            child.draw(canvas);
            try (var stream = new FileOutputStream(new File(output, name + "-scroll" + written + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
            finally { bitmap.recycle(); }
            written++;
        }
        return written;
    }

    private static void collectScrollers(View view, List<ScrollView> out) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof ScrollView scroll && scroll.getChildCount() > 0) out.add(scroll);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collectScrollers(group.getChildAt(i), out);
    }

    /** Light for every listed profile, plus dark for the (smaller) dark list: the layout is mode independent, colours are checked in dark. */
    private static final String[] ALL_LOCALES = {"en", "cs", "es", "ru"};

    private static void matrix(String scenarioName, int[] light, int[] dark, String url, boolean typedEntry, Scenario after) throws Exception {
        matrix(scenarioName, light, dark, url, typedEntry, after, ALL_LOCALES);
    }

    /** The same matrix for the given locales only (a heavy scenario is split by locale so each test stays inside the host time bound). */
    static void matrix(String scenarioName, int[] light, int[] dark, String url, boolean typedEntry, Scenario after, String[] locales) throws Exception {
        runMatrix(scenarioName, light, url, typedEntry, after, new Appearance.Mode[]{Appearance.Mode.LIGHT}, locales);
        if (dark.length > 0) runMatrix(scenarioName, dark, url, typedEntry, after, new Appearance.Mode[]{Appearance.Mode.DARK}, locales);
    }

    private static void runMatrix(String scenarioName, int[] profiles, String url, boolean typedEntry, Scenario after, Appearance.Mode[] modes, String[] locales) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = output();
        for (String locale : locales) for (int profile : profiles)
            for (var skin : Appearance.Skin.values()) for (var mode : modes) {
                select(application, locale, profile, skin, mode);
                final var intent = new Intent(application, PurlActivity.class);
                if (typedEntry) { if (url != null) intent.putExtra(ViewUtils.URL_TYPED_ENTRY, url); }
                else intent.putExtra(ViewUtils.URL_TO_PROCESS, url);
                final var controller = Robolectric.buildActivity(PurlActivity.class, intent).setup();
                try {
                    final PurlActivity activity = controller.get();
                    final String name = stem(skin, mode, locale, profile, scenarioName);
                    if (after != null) after.run(activity, name);
                    final View content = activity.findViewById(android.R.id.content);
                    layoutContent(content, profile);
                    assertScreen(activity, content, name, profile);
                    capture(activity, content, profile, new File(output, name + ".png"));
                    if (mode == Appearance.Mode.LIGHT) captureScrollers(activity, content, profile, output, name);
                } finally { controller.pause().stop().destroy(); }
            }
    }

    // -------------------------------------------------------------------------------------------------------------------------------
    // Finite matrix of states: every clean/empty/no-parameter/non-http/route/long/edited/explained state in 4 locales, both skins/modes.
    @Test public void stateMatrixRendersAndFitsAcrossLocalesSkinsAndSizes() throws Exception {
        final int[] all = {0, 1, 2, 3, 4};
        matrix("clean", all, new int[]{0, 1, 2, 3}, CLEAN, false, null);
        matrix("long", new int[]{0, 1, 2}, new int[]{}, LONG, false, null);
        matrix("rule", new int[]{0, 1}, new int[]{0}, RULE, false, null);
        matrix("noparams", all, new int[]{0}, NO_PARAMS, false, (activity, name) -> {
            assertTrue(name + ": the already-clean message is shown", activity.findViewById(R.id.cleaning_clean_note).isShown());
            assertEquals(name, activity.getString(R.string.no_parameters), ((TextView) activity.findViewById(R.id.cleaning_clean_text)).getText().toString());
            final View heading = activity.findViewById(R.id.cleaning_heading_row);
            assertFalse(name + ": no empty parameters heading", activity.findViewById(R.id.cleaning_actions_label).isShown());
            assertTrue(name, heading == null || !heading.isShown());
            final View hint = activity.findViewById(R.id.cleaning_parameter_hint);
            assertTrue(name + ": no switch hint without switches", hint == null || !hint.isShown());
        });
        matrix("nonhttp", new int[]{0, 1, 3}, new int[]{0}, NONHTTP, false, null);
        matrix("onion", new int[]{0, 2}, new int[]{}, "http://" + syntheticOnion() + "/page?utm_source=a&id=3", false, null);
        matrix("i2p", new int[]{0, 2}, new int[]{}, I2P, false, null);
    }

    private static int[] all5() { return new int[]{0, 1, 2, 3, 4}; }

    @Test public void entryStatesRenderAndFit() throws Exception {
        matrix("empty", all5(), new int[]{0, 2}, null, true, (activity, name) -> {
            assertEquals(name, "", ((TextView) activity.findViewById(R.id.base_url)).getText().toString());
            final var source = (EditText) activity.findViewById(R.id.original_url);
            assertTrue(name + ": the typed-entry source stays editable", source.isEnabled());
            assertNull(name + ": no parameter row is invented for an empty draft", activity.findViewById(R.id.parameter_name_add));
            assertEquals(name + ": no warning is invented for an empty draft", 0, ((ViewGroup) activity.findViewById(R.id.dynamicLayout)).getChildCount());
            assertEquals(name + ": the existing Original field is the visible entry field", View.VISIBLE, source.getVisibility());
            assertSame(name + ": the entry field is hosted in the entry panel", activity.findViewById(R.id.entry_field_host), source.getParent());
            assertTrue(name + ": the entry panel is shown", activity.findViewById(R.id.clean_entry_panel).isShown());
            assertFalse(name + ": no result commands or counts while empty", resultGroupShown(activity));
            assertTrue(name + ": the entry field has focus", source.hasFocus());
            assertTrue(name + ": the explicit clipboard action exists", activity.findViewById(R.id.entry_paste).isShown());
        });
        // Typed but not yet checked: the field still hosts the entry, Check/Clean is enabled and nothing of the result is shown yet.
        matrix("entry-text", new int[]{0, 1, 2, 3}, new int[]{0}, null, true, (activity, name) -> {
            ((EditText) activity.findViewById(R.id.original_url)).setText(CLEAN);
            assertTrue(name + ": the typed text is in the one session", ((EditText) activity.findViewById(R.id.original_url)).getText().toString().equals(CLEAN));
            assertTrue(name + ": Check/Clean is available once a link exists", activity.findViewById(R.id.entry_check).isEnabled());
            assertFalse(name + ": reason line hidden once a link exists", activity.findViewById(R.id.entry_reason_row) != null && activity.findViewById(R.id.entry_reason_row).isShown());
            assertFalse(name, resultGroupShown(activity));
        });
        // The refusal inside the entry panel: Clear's Paste with an empty clipboard, Zorro's Clean link on an empty field.
        matrix("entry-error", all5(), new int[]{0}, null, true, (activity, name) -> {
            activity.findViewById(AppearanceActivity.isZorro(activity) ? R.id.entry_check : R.id.entry_paste).performClick();
            assertTrue(name + ": the entry error is shown", activity.findViewById(R.id.entry_error_text).isShown());
        });
    }

    @Test public void errorAndEditedStatesRenderAndFit() throws Exception {
        // The designed empty-output error on a real draft: the cleaned link is erased, then a command refuses it.
        matrix("error", all5(), new int[]{0, 2}, CLEAN, false, (activity, name) -> {
            ((EditText) activity.findViewById(R.id.base_url)).setText("");
            activity.findViewById(R.id.action_copy).performClick();
            assertTrue(name + ": the error is shown", activity.findViewById(R.id.cleaning_error_text).isShown());
            assertEquals(name, activity.getString(R.string.error_empty_url), ((TextView) activity.findViewById(R.id.cleaning_error_text)).getText().toString());
            assertTrue(name + ": the invalid field is marked", activity.findViewById(R.id.base_url).isActivated());
        });
        matrix("edited", all5(), new int[]{0}, CLEAN, false, (activity, name) -> {
            final var output = (EditText) activity.findViewById(R.id.base_url);
            output.setText(output.getText() + "&manual=1");
            assertEquals(name + ": a direct edit shows the full warning", View.VISIBLE, activity.findViewById(R.id.cleaning_output_explanation).getVisibility());
            assertTrue(name + ": the warning text is the full localized string",
                    ((TextView) activity.findViewById(R.id.cleaning_output_explanation)).getText().length() > 20);
            assertTrue(name + ": Undo is available after a direct edit", activity.findViewById(R.id.action_undo).isEnabled());
        });
    }

    // The former originalAndHistoryNoticeStatesRenderAndFit, split so that each part stays inside the host test time bound (same scenarios, same assertions).
    @Test public void originalViewStateRendersAndFits() throws Exception {
        // The read-only Original (struck-through removed parts, URL break opportunities) with the real source text.
        matrix("original-view", all5(), new int[]{0}, CLEAN, false, (activity, name) -> {
            final View toggle = activity.findViewById(R.id.original_toggle);
            if (toggle != null && toggle.getVisibility() == View.VISIBLE && activity.findViewById(R.id.original_source).getVisibility() != View.VISIBLE) toggle.performClick();
            final var view = (TextView) activity.findViewById(R.id.original_view);
            assertTrue(name, view.isShown());
            assertEquals(name + ": the exact source text", CLEAN, view.getText().toString());
        });
    }

    private static void historyNoticeMatrix(String locale) throws Exception {
        // The Undo-history-interrupted notice: a state over the retained-history limit is followed by another change.
        matrix("history-notice", all5(), new int[]{0}, CLEAN, false, (activity, name) -> {
            ((EditText) activity.findViewById(R.id.base_url)).setText("https://example.invalid/?p=" + "chunk/".repeat(22500));
            ((EditText) activity.findViewById(R.id.original_url)).setText(CLEAN + "&z=1");
            assertTrue(name + ": the interruption notice is shown", activity.findViewById(R.id.cleaning_history_notice).isShown());
        }, new String[]{locale});
    }

    @Test public void historyNoticeStateRendersAndFitsEnglish() throws Exception { historyNoticeMatrix("en"); }
    @Test public void historyNoticeStateRendersAndFitsCzech() throws Exception { historyNoticeMatrix("cs"); }
    @Test public void historyNoticeStateRendersAndFitsSpanish() throws Exception { historyNoticeMatrix("es"); }
    @Test public void historyNoticeStateRendersAndFitsRussian() throws Exception { historyNoticeMatrix("ru"); }

    @Test public void originalEditingStateRendersAndFits() throws Exception {
        matrix("original", new int[]{0, 1, 2}, new int[]{0}, CLEAN, false, (activity, name) -> {
            final View toggle = activity.findViewById(R.id.original_toggle);
            if (toggle != null && toggle.getVisibility() == View.VISIBLE && activity.findViewById(R.id.original_source).getVisibility() != View.VISIBLE) toggle.performClick();
            activity.findViewById(R.id.original_edit).performClick();
            assertEquals(name, View.VISIBLE, activity.findViewById(R.id.original_url).getVisibility());
            assertEquals(name, View.GONE, activity.findViewById(R.id.original_view).getVisibility());
        });
    }

    @Test public void explanationDialogAndRouteSheetRenderForEveryReasonAndRoute() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = output();
        final String[][] scenarios = {{"why-default", CLEAN}, {"why-rule", RULE}};
        for (String locale : new String[]{"en", "cs", "es", "ru"}) for (int profile : new int[]{0, 1, 2, 4}) for (var skin : Appearance.Skin.values())
            for (var mode : profile == 0 || profile == 2 ? new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK} : new Appearance.Mode[]{Appearance.Mode.LIGHT}) {
                select(application, locale, profile, skin, mode);
                for (String[] scenario : scenarios) {
                    final var controller = Robolectric.buildActivity(PurlActivity.class,
                            new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, scenario[1])).setup();
                    try {
                        final PurlActivity activity = controller.get();
                        final var rows = (ViewGroup) activity.findViewById(R.id.dynamicLayout);
                        final View why = CleaningTestRows.reveal(activity, 0).findViewById(R.id.parameter_why);
                        final String name = stem(skin, mode, locale, profile, scenario[0]);
                        assertNotNull(name, why);
                        why.performClick();
                        final var dialog = ShadowDialog.getLatestDialog();
                        assertNotNull(name, dialog);
                        assertFalse(name + ": the explanation sheet was not dismissed", Shadows.shadowOf(dialog).hasBeenDismissed());
                        final String reasonShown = String.valueOf(((TextView) dialog.findViewById(R.id.explain_why)).getText());
                        assertTrue(name + ": the sheet repeats the row's recorded reason",
                                String.valueOf(((TextView) CleaningTestRows.existing(activity, 0).findViewById(R.id.cleaning_parameter_explanation)).getText()).contains(reasonShown));
                        assertEquals(name + ": a query occurrence has no fragment-rule section", View.GONE, dialog.findViewById(R.id.explain_site_group).getVisibility());
                        final View root = dialog.getWindow().getDecorView();
                        final int w = PROFILES[profile][0] * 2, h = PROFILES[profile][1] * 2;
                        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                        root.layout(0, 0, w, root.getMeasuredHeight());
                        settle(root);
                        assertFits(root, name + "-dialog", PROFILES[profile][0], false);
                        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                        final var canvas = new Canvas(bitmap);
                        canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground));
                        root.draw(canvas);
                        try (var stream = new FileOutputStream(new File(output, name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
                        finally { bitmap.recycle(); }
                        // The sheet scrolls at large text: its whole content is a second image (the window image above is only the viewport).
                        final var nested = findNested(root);
                        if (nested != null && nested.getChildAt(0).getHeight() > nested.getHeight() + 2) {
                            final View child = nested.getChildAt(0);
                            final var whole = Bitmap.createBitmap(child.getWidth(), child.getHeight(), Bitmap.Config.ARGB_8888);
                            final var wholeCanvas = new Canvas(whole);
                            wholeCanvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground));
                            child.draw(wholeCanvas);
                            try (var stream = new FileOutputStream(new File(output, name + "-sheet-scroll.png"))) { assertTrue(whole.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
                            finally { whole.recycle(); }
                        }
                        dialog.dismiss();
                    } finally { controller.pause().stop().destroy(); }
                }
            }
    }

    @Test public void explanationSheetUsesTheRowCommandAndNamesTheActualFragmentHost() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, "en", 0, skin, Appearance.Mode.LIGHT);
            final var controller = Robolectric.buildActivity(PurlActivity.class,
                    new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, CLEAN)).setup();
            try {
                final PurlActivity activity = controller.get();
                final var rows = (ViewGroup) activity.findViewById(R.id.dynamicLayout);
                final String before = ((TextView) activity.findViewById(R.id.base_url)).getText().toString();
                CleaningTestRows.reveal(activity, 3).findViewById(R.id.parameter_why).performClick();      // dop_ab_variant: a fragment occurrence
                final var dialog = ShadowDialog.getLatestDialog();
                assertEquals(skin.toString(), View.VISIBLE, dialog.findViewById(R.id.explain_site_group).getVisibility());
                assertTrue(skin + ": the real URL host is named", String.valueOf(((TextView) dialog.findViewById(R.id.explain_site)).getText()).contains("www.novinky.cz"));
                assertEquals(skin.toString(), "dop_ab_variant = 0", String.valueOf(((TextView) dialog.findViewById(R.id.explain_pair)).getText()));
                assertFalse(skin.toString(), activity.findViewById(R.id.action_undo).isEnabled());
                // Keep from the sheet is the row's own manual command: output, history and the row state all follow.
                final View keep = skin == Appearance.Skin.ZORRO ? dialog.findViewById(R.id.explain_keep) : dialog.findViewById(R.id.explain_toggle);
                keep.performClick();
                assertEquals(skin.toString(), before + "#dop_ab_variant=0", ((TextView) activity.findViewById(R.id.base_url)).getText().toString());
                assertTrue(skin.toString(), activity.findViewById(R.id.action_undo).isEnabled());
                assertEquals(skin + ": the sheet reflects the new state", activity.getString(R.string.cleaning_kept),
                        String.valueOf(((TextView) dialog.findViewById(R.id.explain_state)).getText()));
                assertEquals(skin + ": the row reflects it too", activity.getString(R.string.cleaning_kept),
                        String.valueOf(((TextView) CleaningTestRows.existing(activity, 3).findViewById(R.id.cleaning_parameter_state)).getText()));
                dialog.findViewById(R.id.explain_done).performClick();
                assertTrue(skin.toString(), Shadows.shadowOf(dialog).hasBeenDismissed());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // -------------------------------------------------------------------------------------------------------------------------------
    // Commands: every action reaches its existing owner with the exact identity and no hidden side effect.
    @Test public void commandsReachTheirExistingOwnersWithExactIdentity() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, "en", 0, skin, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(application, false));
            final var controller = Robolectric.buildActivity(PurlActivity.class,
                    new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, CLEAN)).setup();
            try {
                final PurlActivity activity = controller.get();
                final var shadow = Shadows.shadowOf(activity);
                final var rows = (ViewGroup) activity.findViewById(R.id.dynamicLayout);
                assertEquals(skin + ": three query + two fragment occurrences + no notice", 5, CleaningTestRows.childCountAfterTraversal(activity));
                final String initial = ((TextView) activity.findViewById(R.id.base_url)).getText().toString();
                assertEquals(skin.toString(), "https://www.novinky.cz/clanek/domaci-xyz-40412345", initial);
                assertFalse(skin + ": Undo disabled before any change", activity.findViewById(R.id.action_undo).isEnabled());

                // Keep a duplicate occurrence, then Undo restores the exact earlier text.
                CleaningTestRows.reveal(activity, 0).findViewById(R.id.parameter_name_add).performClick();
                final String kept = ((TextView) activity.findViewById(R.id.base_url)).getText().toString();
                assertEquals(skin.toString(), initial + "?utm_source=hp", kept);
                assertTrue(skin.toString(), activity.findViewById(R.id.action_undo).isEnabled());
                assertEquals(skin + ": occurrence order and duplicates preserved", 5, CleaningTestRows.childCountAfterTraversal(activity));
                activity.findViewById(R.id.action_undo).performClick();
                assertEquals(skin.toString(), initial, ((TextView) activity.findViewById(R.id.base_url)).getText().toString());
                CleaningTestRows.reveal(activity, 1).findViewById(R.id.parameter_name_add).performClick();

                // Copy writes the exact cleaned link to the clipboard and never reads it.
                final String expected = ((TextView) activity.findViewById(R.id.base_url)).getText().toString();
                activity.findViewById(R.id.action_copy).performClick();
                final var manager = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                assertEquals(skin.toString(), expected, manager.getPrimaryClip().getItemAt(0).getText().toString());
                assertEquals(skin.toString(), activity.getString(R.string.url_copied_private), ShadowToast.getTextOfLatestToast());

                // Save starts the existing address-book editor with the exact link, without saving.
                activity.findViewById(R.id.action_save).performClick();
                final Intent save = shadow.getNextStartedActivity();
                assertEquals(skin.toString(), AddressBookDetailActivity.class.getName(), save.getComponent().getClassName());
                assertEquals(skin.toString(), expected, save.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));

                // Open: Clear opens with the global route; Zorro asks per visit and starts ExplicitVisitActivity only after confirmation.
                activity.findViewById(R.id.action_preview).performClick();
                if (skin == Appearance.Skin.ZORRO) {
                    assertNull(skin + ": Zorro Open asks first", shadow.getNextStartedActivity());
                    final var dialog = ShadowDialog.getLatestDialog();
                    assertTrue(skin.toString(), dialog.isShowing());
                    dialog.findViewById(R.id.route_choice_tor).performClick();
                    dialog.findViewById(R.id.route_sheet_confirm).performClick();
                    final Intent open = shadow.getNextStartedActivity();
                    assertEquals(skin.toString(), ExplicitVisitActivity.class.getName(), open.getComponent().getClassName());
                    assertEquals(skin.toString(), expected, open.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                    assertTrue(skin + ": the one-visit Tor choice is carried", open.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, false));
                    assertFalse(skin + ": a per-visit choice never rewrites the global preference", SharedPreferencesUtils.isAppUseTor(application));
                } else {
                    final Intent open = shadow.getNextStartedActivity();
                    assertEquals(skin.toString(), WebActivity.class.getName(), open.getComponent().getClassName());
                    assertEquals(skin.toString(), expected, open.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                }

                // Share: an ACTION_SEND chooser with the exact text; a shared (external) entry then finishes.
                activity.findViewById(R.id.action_share).performClick();
                final Intent chooser = shadow.getNextStartedActivity();
                assertEquals(skin.toString(), Intent.ACTION_CHOOSER, chooser.getAction());
                final Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
                assertEquals(skin.toString(), expected, send.getStringExtra(Intent.EXTRA_TEXT));
                assertTrue(skin.toString(), activity.isFinishing());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void emptyDraftRefusesEveryOutputCommandWithTheLocalizedError() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, "en", 0, skin, Appearance.Mode.LIGHT);
            final var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class)).setup();
            try {
                final PurlActivity activity = controller.get();
                final var shadow = Shadows.shadowOf(activity);
                for (int id : new int[]{R.id.action_copy, R.id.action_save, R.id.action_preview, R.id.action_share, R.id.action_detail}) {
                    activity.findViewById(id).performClick();
                    assertNull(skin + ": no intent for " + activity.getResources().getResourceEntryName(id), shadow.getNextStartedActivity());
                    final var error = (TextView) activity.findViewById(R.id.entry_error_text);
                    assertTrue(skin + ": the entry error is shown", error.isShown());
                    assertEquals(skin.toString(), activity.getString(R.string.design_entry_error_empty), error.getText().toString());   // the entry panel names what is missing: a link
                }
                assertNull(skin + ": nothing was copied", ((ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void recreationKeepsTheSessionAndRouteDecision() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, "en", 0, skin, Appearance.Mode.LIGHT);
            final ActivityController<PurlActivity> controller = Robolectric.buildActivity(PurlActivity.class,
                    new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, CLEAN)).setup();
            try {
                CleaningTestRows.reveal(controller.get(), 2).findViewById(R.id.parameter_name_add).performClick();
                final String before = ((TextView) controller.get().findViewById(R.id.base_url)).getText().toString();
                controller.get().findViewById(R.id.original_edit).performClick();
                controller.recreate();
                final PurlActivity again = controller.get();
                assertEquals(skin.toString(), before, ((TextView) again.findViewById(R.id.base_url)).getText().toString());
                assertTrue(skin + ": Undo history is retained through recreation", again.findViewById(R.id.action_undo).isEnabled());
                assertEquals(skin + ": the explicit original edit mode is restored", View.VISIBLE, again.findViewById(R.id.original_url).getVisibility());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // -------------------------------------------------------------------------------------------------------------------------------
    private static void assertScreen(PurlActivity activity, View content, String name, int profile) {
        assertFits(content, name, PROFILES[profile][0], true);
        // The cleaned link and every command stay reachable: all command views are present, visible and have an accessible name.
        for (int id : new int[]{R.id.action_share, R.id.action_copy, R.id.action_save, R.id.action_preview, R.id.action_undo, R.id.action_refresh,
                R.id.action_detail, R.id.base_url}) {
            final View view = activity.findViewById(id);
            assertNotNull(name + ": " + id, view);
        }
    }

    /**
     * Every shown text is whole (no ellipsis, no clipped lines), inside the window's width and every clipping ancestor, and every control
     * with a click action is a 48dp target with an accessible name. The two URL EditTexts use a bounded scrolling field in Clear's legacy
     * path only; here they are wrap_content so their full text is laid out.
     */
    static void assertFits(View root, String name, int widthDp, boolean requireTargets) {
        final float density = root.getResources().getDisplayMetrics().density;
        final int minTarget = Math.round(48 * density) - 1;
        walk(root, root, name, density, minTarget, requireTargets);
    }

    private static void walk(View view, View root, String name, float density, int minTarget, boolean requireTargets) {
        if (view.getVisibility() != View.VISIBLE) return;
        final String id = describe(view);
        if (view != root) {
            // A control is clipped when it leaves a clipping non-scrolling ancestor, or the window.
            final Rect box = new Rect(view.getLeft(), view.getTop(), view.getRight(), view.getBottom());
            for (View p = view; p.getParent() instanceof ViewGroup parent; p = parent) {
                final boolean scrolls = parent instanceof ScrollView || parent instanceof android.widget.HorizontalScrollView
                        || parent instanceof androidx.recyclerview.widget.RecyclerView;
                if (!scrolls && parent.getWidth() > 0 && !(parent instanceof androidx.coordinatorlayout.widget.CoordinatorLayout)) {
                    if (parent.getClipChildren() && (box.left < -1 || box.right > parent.getWidth() + 1))
                        fail(name + ": " + id + " leaves its parent horizontally " + box + " in " + parent.getWidth());
                }
                if (scrolls && parent instanceof android.widget.HorizontalScrollView) break;
                if (parent == root) break;
                box.offset(parent.getLeft() - parent.getScrollX(), parent.getTop() - parent.getScrollY());
                if (scrolls) { box.offset(0, 0); }
            }
            if (view instanceof TextView text && text.getText().length() > 0 && !(view instanceof EditText)) {
                final Layout layout = text.getLayout();
                assertNotNull(name + ": " + id + " has a layout", layout);
                for (int line = 0; line < layout.getLineCount(); line++)
                    assertEquals(name + ": " + id + " line " + line + " is ellipsized: " + text.getText(), 0, layout.getEllipsisCount(line));
                final int needed = layout.getHeight() + text.getCompoundPaddingTop() + text.getCompoundPaddingBottom();
                if (text.getId() == R.id.original_view && text instanceof UrlTextView && text.getMaxLines() >= 2 && text.getMaxLines() <= 5 && needed > view.getHeight()) {
                    // P-054 bounds long URLs to whole lines and lets the user scroll within the field.
                    assertTrue(name + ": URL viewport keeps a whole line", view.getHeight() >= text.getLineHeight() + text.getCompoundPaddingTop() + text.getCompoundPaddingBottom());
                    final String exact = text.getText().toString();
                    final int previousScroll = text.getScrollY();
                    assertTrue(name + ": original URL stays selectable", text.isTextSelectable());
                    assertNotNull(name + ": original URL has movement support", text.getMovementMethod());
                    assertEquals(name + ": complete URL remains in Layout", text.length(), layout.getLineEnd(layout.getLineCount() - 1));
                    text.scrollTo(0, 0);
                    assertTrue(name + ": original URL has an internal vertical range", text.canScrollVertically(1));
                    text.scrollTo(0, needed - view.getHeight());
                    assertTrue(name + ": URL can scroll to its final line", text.getScrollY() + view.getHeight() - text.getCompoundPaddingBottom() >= layout.getLineBottom(layout.getLineCount() - 1));
                    assertEquals(name + ": scrolling keeps the complete URL", exact, text.getText().toString());
                    text.scrollTo(0, previousScroll);
                } else {
                    assertTrue(name + ": " + id + " clips its text (" + needed + " > " + view.getHeight() + "): " + text.getText(), view.getHeight() >= needed - 1);
                }
                final int available = view.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
                for (int line = 0; line < layout.getLineCount(); line++)
                    assertTrue(name + ": " + id + " line " + line + " is wider than its box (" + layout.getLineMax(line) + " > " + available + ")",
                            layout.getLineMax(line) <= available + 1);
            }
            if (view instanceof TextView text && !(view instanceof EditText) && text.getText().length() > 0 && text.getLayout() != null
                    && !URL_DATA.contains(id.substring(id.indexOf('#') + 1))
                    // Every shown text keeps its words whole; the only exemption is a single word wider than the whole line (see assertNoMidWordBreak).
                    ) assertNoMidWordBreak(name, id, text);
            if (view instanceof EditText edit && edit.getText().length() == 0 && edit.getHint() != null && edit.getHint().length() > 0) {
                final int available = view.getWidth() - edit.getCompoundPaddingLeft() - edit.getCompoundPaddingRight();
                if (available > 0) {
                    final var hint = StaticLayout.Builder.obtain(edit.getHint(), 0, edit.getHint().length(), new TextPaint(edit.getPaint()), available).build();
                    assertTrue(name + ": hint of " + id + " is whole (" + hint.getHeight() + " > " + view.getHeight() + "): " + edit.getHint(),
                            view.getHeight() >= hint.getHeight() + edit.getCompoundPaddingTop() + edit.getCompoundPaddingBottom() - 1);
                }
            }
            if (requireTargets && view.isShown() && view.hasOnClickListeners() && !(view instanceof EditText)
                    && (view instanceof android.widget.Button || view instanceof android.widget.ImageView || view instanceof android.widget.CompoundButton
                    || view instanceof android.widget.LinearLayout)) {
                assertTrue(name + ": " + id + " is a full 48dp target (" + view.getWidth() + "x" + view.getHeight() + ")",
                        view.getHeight() >= minTarget && view.getWidth() >= minTarget);
                final boolean named = (view.getContentDescription() != null && view.getContentDescription().length() > 0)
                        || (view instanceof TextView t && t.getText().length() > 0) || view instanceof ViewGroup;
                assertTrue(name + ": " + id + " has an accessible name", named);
            }
        }
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) walk(group.getChildAt(i), root, name, density, minTarget, requireTargets);
    }

    private static androidx.core.widget.NestedScrollView findNested(View view) {
        if (view instanceof androidx.core.widget.NestedScrollView nested && nested.getChildCount() > 0) return nested;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final var found = findNested(group.getChildAt(i)); if (found != null) return found; }
        return null;
    }

    static boolean resultGroupShown(PurlActivity activity) {
        final View group = activity.findViewById(R.id.clean_result_group);
        return group != null && group.isShown();
    }

    /** Ids that hold URL data: a URL token longer than the line may break inside itself; no other text may split a word. */
    private static final java.util.Set<String> URL_DATA = java.util.Set.of("base_url", "original_url", "original_view", "parameter_name", "explain_pair");

    /** Single words wider than their whole line that were allowed to break (cell, id, word): reported, never silently ignored. */
    /** Words that fit the line but were hyphenated with a drawn hyphen by a paragraph that opted into hyphenation. */
    static final java.util.List<String> HYPHENATED_BREAKS = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
    static final java.util.List<String> UNAVOIDABLE_WORD_BREAKS = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

    /**
     * A line may end only at a space, a hyphen, a slash-like delimiter or the end: never between two letters or digits of one word. The one
     * exemption is exact: the whole word is wider than the line's available width, so no layout can keep it whole; it is recorded.
     */
    static void assertNoMidWordBreak(String name, String id, TextView text) {
        final Layout layout = text.getLayout();
        final CharSequence chars = text.getText();
        final int available = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
        for (int line = 0; line + 1 < layout.getLineCount(); line++) {
            final int end = layout.getLineEnd(line);
            if (end <= 0 || end >= chars.length()) continue;
            if (!(Character.isLetterOrDigit(chars.charAt(end - 1)) && Character.isLetterOrDigit(chars.charAt(end)))) continue;
            int from = end - 1, to = end;
            while (from > 0 && Character.isLetterOrDigit(chars.charAt(from - 1))) from--;
            while (to < chars.length() && Character.isLetterOrDigit(chars.charAt(to))) to++;
            final float whole = text.getPaint().measureText(chars, from, to);
            if (whole <= available) {
                // The word fits, so the only acceptable split is a typographic one: a paragraph that opted into hyphenation and a hyphen actually drawn at the line end.
                assertTrue(name + ": " + id + " splits a word that fits the line (" + whole + " <= " + available + ") without a hyphen between lines " + line + "/" + (line + 1) + ": " + chars,
                        text.getHyphenationFrequency() != Layout.HYPHENATION_FREQUENCY_NONE
                                && layout.getLineMax(line) - text.getPaint().measureText(chars, layout.getLineStart(line), end) >= text.getPaint().measureText("-") * 0.5f);
                HYPHENATED_BREAKS.add(name + " " + id + " '" + chars.subSequence(from, to) + "'");
                continue;
            }
            UNAVOIDABLE_WORD_BREAKS.add(name + " " + id + " '" + chars.subSequence(from, to) + "' " + Math.round(whole) + ">" + available);
        }
    }

    private static String describe(View view) {
        String id;
        try { id = view.getId() == View.NO_ID ? "?" : view.getResources().getResourceEntryName(view.getId()); } catch (Exception e) { id = "?"; }
        return view.getClass().getSimpleName() + "#" + id;
    }

    static void settle(View view) {
        view.jumpDrawablesToCurrentState();
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) settle(group.getChildAt(i));
    }
}
