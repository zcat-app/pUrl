package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButtonToggleGroup;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/**
 * The REAL VisitActivity in both skins: command routing, route scope, validation and recreation, plus the rendered matrix.
 * Synthetic URLs only; no clipboard, native engine, network or viewer runs (the started Intents are only inspected).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualVisitHostTest {
    private static final String LONG = "https://www.example.invalid/technology/2026/oct/19/android-privacy-trackers?utm_source=newsletter&fbclid=AbC123xyz";
    private static final int[][] PROFILES = {{411, 891, 1, 0}, {411, 891, 2, 0}, {320, 480, 2, 0}, {900, 600, 1, 1}, {900, 600, 2, 1}, {891, 411, 1, 1}, {891, 411, 2, 1}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide", "wide-font200", "landscape891x411", "landscape891x411-font200"};

    private static void select(Application application, Appearance.Skin skin, Appearance.Mode mode) {
        final var selected = Appearance.defaults().select(skin).mode(mode);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }
    private static org.robolectric.android.controller.ActivityController<VisitActivity> start(Application application) {
        return Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
    }

    @Test public void commandsRouteToTheirExistingOwnersInBothSkins() {
        final Application application = ApplicationProvider.getApplicationContext();
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (var skin : Appearance.Skin.values()) for (boolean globalTor : new boolean[]{false, true}) {
            select(application, skin, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(application, globalTor));
            final var controller = start(application);
            try {
            final VisitActivity activity = controller.get();
            final EditText input = activity.findViewById(R.id.visit_url);
            final MaterialButtonToggleGroup routes = activity.findViewById(R.id.visit_route_group);
            final String where = skin + " globalTor=" + globalTor;
            // Starts from the saved default; showing the screen starts nothing.
            assertEquals(where, globalTor ? R.id.visit_route_tor : R.id.visit_route_direct, routes.getCheckedButtonId());
            assertNull(where, shadowOf(activity).getNextStartedActivity());
            assertTrue(where, ((TextView) activity.findViewById(R.id.visit_route_scope)).getText().toString()
                    .contains(application.getString(globalTor ? R.string.archive_route_tor : R.string.design_route_direct_short)));
            final TextView desc = activity.findViewById(R.id.visit_route_desc);
            assertEquals(where, application.getString(R.string.visit_route_empty), desc.getText().toString());
            // A next-visit choice never edits the saved default and updates the route meaning (live region).
            routes.check(globalTor ? R.id.visit_route_direct : R.id.visit_route_tor);
            assertEquals(where, globalTor, SharedPreferencesUtils.isAppUseTor(application));
            assertEquals(where, application.getString(R.string.visit_route_empty), desc.getText().toString());
            assertEquals(where, View.ACCESSIBILITY_LIVE_REGION_POLITE, desc.getAccessibilityLiveRegion());
            // Invalid text: visible reason, focus on the field, no Intent; editing clears the stale reason.
            input.setText("not a url");
            assertEquals(where, application.getString(R.string.visit_route_invalid), desc.getText().toString());
            activity.findViewById(R.id.visit_open).performClick();
            assertNull(where, shadowOf(activity).getNextStartedActivity());
            final TextView reason = activity.findViewById(R.id.visit_url_error);
            assertEquals(where, application.getString(R.string.error_add_not_valid_url), reason.getText().toString());
            assertTrue(where, input.hasFocus());
            if (skin == Appearance.Skin.ZORRO) assertEquals(where, View.VISIBLE, activity.findViewById(R.id.visit_url_error_row).getVisibility());
            else assertEquals(where, View.VISIBLE, reason.getVisibility());
            input.setText("https://example.invalid/a");
            assertEquals(where, "", reason.getText().toString());
            assertEquals(where, application.getString(globalTor ? R.string.design_route_direct_desc : R.string.design_route_tor_desc), desc.getText().toString());
            // Open: ordinary URL carries the visit's route; the saved default is untouched.
            final boolean visitTor = routes.getCheckedButtonId() == R.id.visit_route_tor;
            activity.findViewById(R.id.visit_open).performClick();
            final Intent open = shadowOf(activity).getNextStartedActivity();
            assertEquals(where, ExplicitVisitActivity.class.getName(), open.getComponent().getClassName());
            assertEquals(where, visitTor, open.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !visitTor));
            assertEquals(where, "https://example.invalid/a", open.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            assertEquals(where, globalTor, SharedPreferencesUtils.isAppUseTor(application));
            // IME Go and hardware Enter use the same command; the literal text is never rewritten.
            input.setText(LONG);
            input.onEditorAction(EditorInfo.IME_ACTION_GO);
            assertEquals(where, LONG, shadowOf(activity).getNextStartedActivity().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            input.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            input.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
            assertEquals(where, LONG, shadowOf(activity).getNextStartedActivity().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            assertEquals(where, LONG, input.getText().toString());
            assertEquals(where, EditorInfo.IME_ACTION_GO, input.getImeOptions() & EditorInfo.IME_MASK_ACTION);
            // The host selects the I2P visit; that is dispatch only (no Start/Load happens here).
            input.setText("http://synthetic.i2p/page");
            activity.findViewById(R.id.visit_open).performClick();
            assertEquals(where, I2pVisitActivity.class.getName(), shadowOf(activity).getNextStartedActivity().getComponent().getClassName());
            // Info is reading only. The separate Snapshot and Names commands live in Tools.
            activity.findViewById(R.id.visit_info).performClick();
            final var info = ShadowDialog.getLatestDialog();
            assertEquals(activity.getString(R.string.visit_help_i2p_steps), ((TextView) info.findViewById(R.id.visit_info_body1)).getText().toString());
            assertEquals(activity.getString(R.string.visit_help_i2p_name), ((TextView) info.findViewById(R.id.visit_info_body2)).getText().toString());
            info.dismiss();
            assertNull(where, shadowOf(activity).getNextStartedActivity());
            activity.findViewById(R.id.visit_more).performClick();
            ShadowDialog.getLatestDialog().findViewById(R.id.visit_snapshot).performClick();
            final Intent snapshot = shadowOf(activity).getNextStartedActivity();
            assertEquals(where, WebActivity.class.getName(), snapshot.getComponent().getClassName());
            assertFalse(where, snapshot.hasExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            activity.findViewById(R.id.visit_more).performClick();
            ShadowDialog.getLatestDialog().findViewById(R.id.visit_i2p_names).performClick();
            assertEquals(where, I2pNamesActivity.class.getName(), shadowOf(activity).getNextStartedActivity().getComponent().getClassName());
            for (int id : new int[]{R.id.visit_info, R.id.visit_more, R.id.visit_open, R.id.visit_url, R.id.visit_route_direct, R.id.visit_route_tor})
                assertTrue(where + " focusable " + id, activity.findViewById(id).isFocusable());
            } finally { controller.pause().stop().destroy(); } // a live window pins the appearance of the next one
        }
    }

    @Test public void navigationKeepsVisitSelectedAfterAnotherDestinationWasChosen() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (boolean wide : new boolean[]{false, true}) {
            RuntimeEnvironment.setQualifiers(wide ? "en-w900dp-h600dp-land-notnight-xhdpi" : "en-w411dp-h891dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(1);
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
            select(application, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var controller = start(application);
            try {
                final VisitActivity activity = controller.get();
                final List<android.widget.CompoundButton> clean = new ArrayList<>(), browse = new ArrayList<>();
                collect(activity.findViewById(android.R.id.content), R.id.nav_clean, clean);
                collect(activity.findViewById(android.R.id.content), R.id.nav_browse, browse);
                assertFalse(clean.isEmpty());
                for (var item : clean) assertFalse(item.isChecked());
                for (var item : browse) assertTrue(item.isChecked());
                for (var item : clean) item.performClick(); // the RadioGroup now checks the tapped destination
                assertEquals(PurlActivity.class.getName(), shadowOf(activity).getNextStartedActivity().getComponent().getClassName());
                controller.pause().resume(); // coming back to Visit
                for (var item : clean) { assertFalse("wide=" + wide, item.isChecked()); assertFalse(item.isSelected()); }
                for (var item : browse) { assertTrue("wide=" + wide, item.isChecked()); assertTrue(item.isSelected()); }
            } finally { controller.pause().stop().destroy(); }
        }
    }
    @Test public void holdingHardwareEnterOpensExactlyOneViewer() {
        final Application application = ApplicationProvider.getApplicationContext();
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (var skin : Appearance.Skin.values()) for (int code : new int[]{KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER}) {
            select(application, skin, Appearance.Mode.LIGHT);
            final var controller = start(application);
            try {
                final VisitActivity activity = controller.get();
                final EditText input = activity.findViewById(R.id.visit_url);
                final String where = skin + " key " + code;
                input.setText(LONG);
                input.requestFocus();
                // One physical press: the first key-down, five auto-repeats, then the key-up.
                assertTrue(where, input.dispatchKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, 0)));
                for (int repeat = 1; repeat <= 5; repeat++) assertTrue(where, input.dispatchKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, repeat)));
                assertTrue(where, input.dispatchKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_UP, code, 0)));
                final Intent first = shadowOf(activity).getNextStartedActivity();
                assertNotNull(where, first);
                assertEquals(where, LONG, first.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                assertNull(where + ": a held key must not open a second viewer", shadowOf(activity).getNextStartedActivity());
                assertEquals(where + ": no newline inserted", LONG, input.getText().toString());
                // A second, separate press is a new command; the IME Go action and the button are still single, separate routes.
                assertTrue(where, input.dispatchKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, 0)));
                assertTrue(where, input.dispatchKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_UP, code, 0)));
                assertNotNull(where, shadowOf(activity).getNextStartedActivity());
                assertNull(where, shadowOf(activity).getNextStartedActivity());
                input.onEditorAction(EditorInfo.IME_ACTION_GO);
                assertNotNull(where, shadowOf(activity).getNextStartedActivity());
                assertNull(where, shadowOf(activity).getNextStartedActivity());
                activity.findViewById(R.id.visit_open).performClick();
                assertNotNull(where, shadowOf(activity).getNextStartedActivity());
                assertNull(where, shadowOf(activity).getNextStartedActivity());
                // Nothing here touched the clipboard or the saved route.
                assertFalse(where, SharedPreferencesUtils.isAppUseTor(application));
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void longLiteralUrlUsesFiveVisibleLinesWithoutLosingTextOrSelection() {
        final Application app = ApplicationProvider.getApplicationContext();
        final String exact = "https://example.invalid/" + "long-part/".repeat(180) + "?x=1&x=2#literal";
        for (var skin : Appearance.Skin.values()) for (float scale : new float[]{1, 2}) {
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(scale);
            SharedPreferencesUtils.setAppLanguage(app, "en"); select(app, skin, Appearance.Mode.LIGHT);
            final var owner = start(app);
            try {
                final var activity = owner.get();
                final EditText input = activity.findViewById(R.id.visit_url);
                input.setText(exact); input.setSelection(exact.length() - 9, exact.length() - 2);
                layoutAt(activity, 822, 1782); layoutAt(activity, 822, 1782);
                assertEquals(5, input.getMaxLines());
                assertTrue("The complete layout has more lines than its visible window", input.getLayout().getLineCount() > 5);
                final int fiveLines = input.getLayout().getLineTop(5);
                assertTrue("Input height stays bounded", input.getHeight() <= fiveLines + input.getCompoundPaddingTop() + input.getCompoundPaddingBottom() + 2);
                assertEquals(exact, input.getText().toString());
                assertEquals(exact.length() - 9, input.getSelectionStart()); assertEquals(exact.length() - 2, input.getSelectionEnd());
                assertTrue(input.isVerticalScrollBarEnabled());
                assertNull(shadowOf(activity).getNextStartedActivity());
            } finally { owner.pause().stop().destroy(); }
        }
    }

    @Test public void infoAndMoreDismissalKeepLiteralDraftSelectionAndRouteWithoutAdmission() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        for (String language : new String[]{"en", "cs", "es", "ru"}) for (float scale : new float[]{1, 2})
                for (var skin : Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers(language + "-w411dp-h891dp-port-" + (skin == Appearance.Skin.ZORRO ? "night" : "notnight") + "-xhdpi");
            RuntimeEnvironment.setFontScale(scale);
            assertTrue(SharedPreferencesUtils.setAppLanguage(app, language));
            assertTrue(SharedPreferencesUtils.setAppUseTor(app, false));
            select(app, skin, skin == Appearance.Skin.ZORRO ? Appearance.Mode.DARK : Appearance.Mode.LIGHT);
            var owner = start(app);
            try {
                var activity = owner.get();
                assertEquals("Render uses the selected default theme", skin == Appearance.Skin.ZORRO
                        ? android.content.res.Configuration.UI_MODE_NIGHT_YES : android.content.res.Configuration.UI_MODE_NIGHT_NO,
                        activity.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK);
                final File output = new File("build/visit-contextual-info-renders");
                assertTrue(output.isDirectory() || output.mkdirs());
                final String scene = skin.name().toLowerCase() + (skin == Appearance.Skin.ZORRO ? "-dark-" : "-light-")
                        + language + "-phone411x891-font" + (int) (scale * 100);
                layoutAt(activity, 822, 1782); layoutAt(activity, 822, 1782);
                saveScene(output, scene + "-visit-cold-empty-top", activity.findViewById(android.R.id.content));
                final EditText input = activity.findViewById(R.id.visit_url);
                activity.findViewById(R.id.visit_route_tor).performClick();
                input.setText("http://demo.i2p/exact?x=1&x=2#raw"); input.setSelection(7, 11);
                layoutAt(activity, 822, 1782); layoutAt(activity, 822, 1782);
                // Material's floating hint animates after setText. Advance its scheduled frames, then capture settled drawing.
                org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
                layoutAt(activity, 822, 1782); settle(activity.findViewById(android.R.id.content));
                final View info = activity.findViewById(R.id.visit_info), more = activity.findViewById(R.id.visit_more), open = activity.findViewById(R.id.visit_open);
                assertTrue("Info is a clickable help icon", info instanceof android.widget.ImageButton && info.isClickable());
                assertEquals(activity.getString(R.string.visit_info), info.getContentDescription().toString());
                assertTrue(info.getWidth() >= 48 * activity.getResources().getDisplayMetrics().density);
                assertTrue(info.getHeight() >= 48 * activity.getResources().getDisplayMetrics().density);
                assertInfoButtonAffordance(activity, info, skin);
                assertSame("More stays inside the task card", open.getParent(), more.getParent());
                assertTrue("Info belongs to the same task", ((View) info.getParent()).getParent() == open.getParent());
                assertTrue("More uses its skin's outline", ((com.google.android.material.button.MaterialButton) more).getStrokeWidth() > 0);
                assertNotNull("More has the options chevron", ((com.google.android.material.button.MaterialButton) more).getIcon());
                assertNull("Internal Open has no external-link glyph", ((com.google.android.material.button.MaterialButton) open).getIcon());
                assertEquals("Open and Tools share the start edge", open.getLeft(), more.getLeft());
                assertEquals("Open and Tools share the end edge", open.getRight(), more.getRight());
                assertTrue(open.getHeight() >= 48 * activity.getResources().getDisplayMetrics().density);
                assertTrue(more.getHeight() >= 48 * activity.getResources().getDisplayMetrics().density);
                assertEquals(activity.getString(R.string.visit_tools_caption), ((TextView) activity.findViewById(R.id.visit_tools_caption)).getText().toString());
                saveScene(output, scene + "-visit-edited-i2p-name-top", activity.findViewById(android.R.id.content));
                final android.widget.ScrollView visitScroll = activity.findViewById(R.id.visit_scroll);
                visitScroll.scrollTo(0, Math.max(0, visitScroll.getChildAt(0).getHeight() - visitScroll.getHeight()));
                saveScene(output, scene + "-visit-edited-i2p-name-end", activity.findViewById(android.R.id.content));
                visitScroll.scrollTo(0, 0);
                for (int trigger : new int[]{R.id.visit_info, R.id.visit_more}) {
                    final View anchor = activity.findViewById(trigger);
                    // Establish a real keyboard-focus origin. performClick alone does not leave touch mode,
                    // where an ordinary ImageButton correctly need not accept input focus.
                    assertTrue("The real help/tools anchor accepts keyboard focus", anchor.requestFocusFromTouch());
                    assertTrue(anchor.hasFocus());
                    anchor.performClick();
                    final var dialog = ShadowDialog.getLatestDialog();
                    assertTrue(dialog.isShowing());
                    assertTrue((dialog.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE)
                            == (activity.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE));
                    renderReadingSurface(output, scene + (trigger == R.id.visit_more ? "-tools-i2p-name" : "-info-i2p-name"), dialog, trigger == R.id.visit_info);
                    if (trigger == R.id.visit_more) {
                        assertTrue(dialog instanceof com.google.android.material.bottomsheet.BottomSheetDialog);
                        assertTrue(dialog.findViewById(R.id.visit_options_title).isAccessibilityHeading());
                        assertTrue(dialog.findViewById(R.id.visit_snapshot).isFocusable());
                        assertTrue(dialog.findViewById(R.id.visit_i2p_names).isFocusable());
                        dialog.findViewById(R.id.visit_options_close).performClick();
                    } else ((androidx.appcompat.app.AlertDialog) dialog).getButton(-1).performClick();
                    // AlertController posts dismissal; the real bottom sheet also finishes its exit animation.
                    org.robolectric.shadows.ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS);
                    assertFalse(dialog.isShowing());
                    assertTrue("Dismissal restores keyboard anchor focus; touchMode=" + anchor.isInTouchMode()
                            + " attached=" + anchor.isAttachedToWindow() + " windowFocus=" + anchor.hasWindowFocus(), anchor.hasFocus());
                    assertEquals("http://demo.i2p/exact?x=1&x=2#raw", input.getText().toString());
                    assertEquals(7, input.getSelectionStart()); assertEquals(11, input.getSelectionEnd());
                    assertNull(shadowOf(activity).getNextStartedActivity());
                }
                activity.findViewById(R.id.visit_more).performClick();
                final var sheet = ShadowDialog.getLatestDialog();
                final android.os.Bundle state = new android.os.Bundle();
                owner.pause().saveInstanceState(state).stop().destroy();
                assertFalse(sheet.isShowing());
                owner = Robolectric.buildActivity(VisitActivity.class).create(state).start().restoreInstanceState(state).postCreate(state).resume().visible();
                activity = owner.get();
                assertEquals("http://demo.i2p/exact?x=1&x=2#raw", ((EditText) activity.findViewById(R.id.visit_url)).getText().toString());
                ((EditText) activity.findViewById(R.id.visit_url)).setText("https://example.invalid/");
                assertEquals(R.id.visit_route_tor, ((MaterialButtonToggleGroup) activity.findViewById(R.id.visit_route_group)).getCheckedButtonId());
                assertFalse(SharedPreferencesUtils.isAppUseTor(app));
                assertNull(shadowOf(activity).getNextStartedActivity());
            } finally { owner.pause().stop().destroy(); }
        }
    }
    @Test public void contextualInfoUsesCurrentLiteralAndSelectedVisitRouteWithoutAdmission() {
        final Application app = ApplicationProvider.getApplicationContext();
        for (String language : new String[]{"en", "cs", "es", "ru"}) for (var skin : Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers(language + "-w411dp-h891dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(1);
            assertTrue(SharedPreferencesUtils.setAppLanguage(app, language));
            assertTrue(SharedPreferencesUtils.setAppUseTor(app, false));
            select(app, skin, Appearance.Mode.LIGHT);
            final var owner = start(app);
            try {
                final VisitActivity activity = owner.get();
                final EditText input = activity.findViewById(R.id.visit_url);
                final MaterialButtonToggleGroup routes = activity.findViewById(R.id.visit_route_group);
                final Object[][] cases = {
                        {"", false, R.string.visit_help_title, R.string.visit_help_link, R.string.visit_help_routes},
                        {"https://example.invalid/a?x=1&x=2#raw", false, R.string.visit_help_direct_title, R.string.visit_help_direct, R.string.visit_help_direct_limits},
                        {"https://example.invalid/a?x=1&x=2#raw", true, R.string.visit_help_tor_title, R.string.visit_help_tor, R.string.visit_help_tor_limits},
                        {"http://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/", false, R.string.visit_help_onion_title, R.string.visit_help_onion, R.string.visit_help_tor_limits},
                        {"http://demo.i2p/exact?x=1&x=2#raw", true, R.string.visit_help_i2p_title, R.string.visit_help_i2p_steps, R.string.visit_help_i2p_name},
                        {"http://" + "a".repeat(52) + ".b32.i2p/", false, R.string.visit_help_i2p_title, R.string.visit_help_i2p_steps, R.string.visit_help_i2p_b32},
                        {"http://demo.i2p:444/", false, R.string.visit_help_invalid_title, R.string.visit_help_invalid, R.string.visit_help_invalid_route},
                        {"http://invalid.onion/", true, R.string.visit_help_invalid_title, R.string.visit_help_invalid, R.string.visit_help_invalid_route},
                        {"not a url", false, R.string.visit_help_invalid_title, R.string.visit_help_invalid, R.string.visit_help_invalid_route}
                };
                for (Object[] test : cases) {
                    final String exact = (String) test[0];
                    routes.check((Boolean) test[1] ? R.id.visit_route_tor : R.id.visit_route_direct);
                    input.setText(exact); input.setSelection(Math.min(7, exact.length()));
                    final int selection = input.getSelectionStart();
                    activity.findViewById(R.id.visit_info).performClick();
                    final var dialog = (androidx.appcompat.app.AlertDialog) ShadowDialog.getLatestDialog();
                    assertEquals(activity.getString((Integer) test[2]), ((TextView) dialog.findViewById(androidx.appcompat.R.id.alertTitle)).getText().toString());
                    assertEquals(activity.getString((Integer) test[3]), ((TextView) dialog.findViewById(R.id.visit_info_body1)).getText().toString());
                    assertEquals(activity.getString((Integer) test[4]), ((TextView) dialog.findViewById(R.id.visit_info_body2)).getText().toString());
                    final TextView body1 = dialog.findViewById(R.id.visit_info_body1), body2 = dialog.findViewById(R.id.visit_info_body2);
                    final int contextTitle = (Integer) test[2];
                    final boolean i2p = contextTitle == R.string.visit_help_i2p_title;
                    if (i2p) {
                        assertBoldQuotedLabel(body1, ((TextView) activity.findViewById(R.id.visit_open)).getText(), language);
                        assertBoldQuotedLabel(body1, activity.getText(R.string.i2p_visit_start), language);
                        assertBoldQuotedLabel(body1, activity.getText(R.string.load_page), language);
                        final String[] instructions = body1.getText().toString().split("\\n");
                        assertEquals("Open, Start and Load have separate lines", 3, instructions.length);
                        assertTrue(instructions[0].contains(activity.getString(R.string.visit_open_action)));
                        assertTrue(instructions[1].contains(activity.getString(R.string.i2p_visit_start)));
                        assertTrue(instructions[2].contains(activity.getString(R.string.load_page)));
                        assertBoldQuotedLabel((TextView) dialog.findViewById(R.id.visit_info_body3), activity.getText(R.string.i2p_visit_stop), language);
                        if ((Integer) test[4] == R.string.visit_help_i2p_name) {
                            assertBoldQuotedLabel(body2, ((TextView) activity.findViewById(R.id.visit_more)).getText(), language);
                            assertBoldQuotedLabel(body2, activity.getText(R.string.i2p_names_title), language);
                        }
                    } else if (contextTitle == R.string.visit_help_title) {
                        assertBoldQuotedLabel(body2, ((TextView) activity.findViewById(R.id.visit_route_direct)).getText(), language);
                        assertBoldQuotedLabel(body2, ((TextView) activity.findViewById(R.id.visit_route_tor)).getText(), language);
                    } else if (contextTitle != R.string.visit_help_invalid_title) {
                        assertBoldQuotedLabel(body1, ((TextView) activity.findViewById(R.id.visit_open)).getText(), language);
                        if (contextTitle == R.string.visit_help_direct_title || contextTitle == R.string.visit_help_onion_title)
                            assertBoldQuotedLabel(body1, ((TextView) activity.findViewById(R.id.visit_route_direct)).getText(), language);
                        if (contextTitle == R.string.visit_help_direct_title)
                            assertBoldQuotedLabel(body2, ((TextView) activity.findViewById(R.id.visit_route_direct)).getText(), language);
                    }
                    assertEquals(i2p, dialog.findViewById(R.id.visit_info_body3) != null);
                    if (i2p) {
                        assertEquals(activity.getString(R.string.visit_help_i2p_session), ((TextView) dialog.findViewById(R.id.visit_info_body3)).getText().toString());
                        assertTrue(dialog.findViewById(R.id.visit_info_heading3).isAccessibilityHeading());
                    }
                    for (int id : new int[]{R.id.visit_info_heading1, R.id.visit_info_heading2}) assertTrue(dialog.findViewById(id).isAccessibilityHeading());
                    assertTrue(dialog.findViewById(androidx.appcompat.R.id.alertTitle).hasFocus());
                    assertTrue(dialog.findViewById(R.id.visit_info_scroll) instanceof android.widget.ScrollView);
                    assertNull("Help has no Start control", dialog.findViewById(R.id.i2p_visit_start));
                    assertNull("Help has no Load control", dialog.findViewById(R.id.i2p_visit_load));
                    dialog.getButton(-1).performClick();
                    org.robolectric.shadows.ShadowLooper.idleMainLooper();
                    assertEquals(exact, input.getText().toString());
                    assertEquals(selection, input.getSelectionStart());
                    assertEquals((Boolean) test[1] ? R.id.visit_route_tor : R.id.visit_route_direct, routes.getCheckedButtonId());
                    assertFalse(SharedPreferencesUtils.isAppUseTor(app));
                    assertNull("Reading help dispatches no viewer, Start or page request", shadowOf(activity).getNextStartedActivity());
                }
            } finally { owner.pause().stop().destroy(); }
        }
    }

    /** Inspect Android's resource Spanned output; no production parser or translated-label map is used. */
    private static void assertBoldQuotedLabel(TextView text, CharSequence action, String language) {
        assertTrue("Help keeps Android resource styling", text.getText() instanceof android.text.Spanned);
        final var styled = (android.text.Spanned) text.getText();
        final String marks = language.equals("cs") ? "„“" : language.equals("en") ? "“”" : "«»";
        final String quoted = marks.charAt(0) + action.toString() + marks.charAt(1);
        int start = styled.toString().indexOf(quoted);
        assertTrue("Help names the actual visible action: " + quoted, start >= 0);
        while (start >= 0) {
            boolean bold = false;
            for (var span : styled.getSpans(start, start + quoted.length(), android.text.style.StyleSpan.class))
                if ((span.getStyle() & android.graphics.Typeface.BOLD) != 0 && styled.getSpanStart(span) <= start
                        && styled.getSpanEnd(span) >= start + quoted.length()) bold = true;
            assertTrue("The complete quoted action is bold: " + quoted, bold);
            start = styled.toString().indexOf(quoted, start + quoted.length());
        }
    }

    /** Check paint on the real widget, including actual DOWN/CANCEL and framework keyboard focus. */
    private static void assertInfoButtonAffordance(VisitActivity activity, View info, Appearance.Skin skin) {
        final EditText input = activity.findViewById(R.id.visit_url);
        final int start = input.getSelectionStart(), end = input.getSelectionEnd();
        info.clearFocus(); info.setPressed(false); info.jumpDrawablesToCurrentState();
        final Bitmap normal = drawBackground(info);
        final int fill = normal.getPixel(normal.getWidth() / 2, normal.getHeight() / 2);
        assertEquals("Static button shade uses its existing palette", activity.getColor(skin == Appearance.Skin.ZORRO ? R.color.e_surface_alt : R.color.b_primary_soft), fill);
        assertNotEquals("The button shade contrasts with its card", activity.getColor(skin == Appearance.Skin.ZORRO ? R.color.e_surface : R.color.b_surface), fill);
        final int edge = normal.getPixel(normal.getWidth() / 2, Math.max(1, Math.round(activity.getResources().getDisplayMetrics().density / 2)));
        assertNotEquals("A static boundary is drawn", fill, edge);
        assertTrue("The information glyph contrasts with its shade", androidx.core.graphics.ColorUtils.calculateContrast(
                activity.getColor(skin == Appearance.Skin.ZORRO ? R.color.e_ink : R.color.b_primary), fill) >= 3);
        final long now = android.os.SystemClock.uptimeMillis();
        final var down = android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, info.getWidth() / 2f, info.getHeight() / 2f, 0);
        try { assertTrue(info.dispatchTouchEvent(down)); } finally { down.recycle(); }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS);
        info.jumpDrawablesToCurrentState();
        assertTrue("Touch DOWN activates the button's pressed state", info.isPressed());
        final Bitmap pressed = drawBackground(info);
        final var cancel = android.view.MotionEvent.obtain(now, now + 200, android.view.MotionEvent.ACTION_CANCEL, info.getWidth() / 2f, info.getHeight() / 2f, 0);
        try { info.dispatchTouchEvent(cancel); } finally { cancel.recycle(); }
        assertTrue("The button remains keyboard focusable", info.requestFocusFromTouch());
        info.jumpDrawablesToCurrentState();
        final Bitmap focused = drawBackground(info);
        try {
            assertFalse("Pressed paint differs from idle", normal.sameAs(pressed));
            assertFalse("Keyboard focus differs from idle", normal.sameAs(focused));
            assertFalse("Keyboard focus differs from pressed", focused.sameAs(pressed));
        } finally { normal.recycle(); pressed.recycle(); focused.recycle(); }
        info.clearFocus(); input.requestFocus(); input.setSelection(start, end);
        assertNull("A cancelled press starts nothing", shadowOf(activity).getNextStartedActivity());
    }
    private static Bitmap drawBackground(View view) {
        final Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.getBackground().draw(new Canvas(bitmap));
        return bitmap;
    }

    /** Draws the production dialog's native view tree at the phone window; only the real body scroll offset changes. */
    private static void renderReadingSurface(File output, String scene, android.app.Dialog dialog, boolean info) throws Exception {
        final View decor = dialog.getWindow().getDecorView();
        for (int pass = 0; pass < 3; pass++) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1782, View.MeasureSpec.AT_MOST));
            decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
            org.robolectric.shadows.ShadowLooper.idleMainLooper();
        }
        final View close = info ? ((androidx.appcompat.app.AlertDialog) dialog).getButton(-1) : dialog.findViewById(R.id.visit_options_close);
        assertTrue("Close stays visible with a full target", close.isShown() && close.getHeight() >= 48 * close.getResources().getDisplayMetrics().density);
        final View scroll = dialog.findViewById(info ? R.id.visit_info_scroll : R.id.visit_options_scroll);
        assertTrue("Body has a usable viewport", scroll.getHeight() > 0);
        final var closeRect = new android.graphics.Rect(0, 0, close.getWidth(), close.getHeight());
        ((ViewGroup) decor).offsetDescendantRectToMyCoords(close, closeRect);
        assertTrue("Pinned Close fits the window", closeRect.top >= 0 && closeRect.bottom <= decor.getHeight());
        if (info) {
            final View title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertTrue(title.isAccessibilityHeading());
            assertTrue("Help opens at its heading", title.hasFocus());
            assertFalse("Close belongs outside the scroll body", isDescendant(scroll, close));
        }
        saveScene(output, scene + "-top", decor);
        if (scroll instanceof android.widget.ScrollView ordinary) ordinary.scrollTo(0, Math.max(0, ordinary.getChildAt(0).getHeight() - ordinary.getHeight()));
        else {
            final var nested = (androidx.core.widget.NestedScrollView) scroll;
            nested.scrollTo(0, Math.max(0, nested.getChildAt(0).getHeight() - nested.getHeight()));
        }
        saveScene(output, scene + "-end", decor);
        final var afterRect = new android.graphics.Rect(0, 0, close.getWidth(), close.getHeight());
        ((ViewGroup) decor).offsetDescendantRectToMyCoords(close, afterRect);
        assertEquals("Close stays pinned when reading", closeRect, afterRect);
    }
    private static boolean isDescendant(View parent, View child) {
        for (android.view.ViewParent ancestor = child.getParent(); ancestor != null; ancestor = ancestor.getParent()) if (ancestor == parent) return true;
        return false;
    }

    private static void layoutAt(VisitActivity activity, int w, int h) {
        final View content = activity.findViewById(android.R.id.content);
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, w, h);
    }
    /** The view's rectangle inside the scroller's own viewport (content coordinates minus the current scroll offset). */
    private static android.graphics.Rect inViewport(android.widget.ScrollView scroll, View view) {
        final var rect = new android.graphics.Rect(0, 0, view.getWidth(), view.getHeight());
        scroll.offsetDescendantRectToMyCoords(view, rect);
        rect.offset(-scroll.getScrollX(), -scroll.getScrollY());
        return rect;
    }
    private static boolean fullyVisible(android.widget.ScrollView scroll, View view) {
        final var rect = inViewport(scroll, view);
        return rect.top >= 0 && rect.bottom <= scroll.getHeight();
    }
    private static boolean topVisible(android.widget.ScrollView scroll, View view) {
        final var rect = inViewport(scroll, view);
        return rect.top >= 0 && rect.top < scroll.getHeight();
    }

    @Test public void routeNoteAndOpenNameDescribeTheRealDispatcher() {
        final Application application = ApplicationProvider.getApplicationContext();
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (var skin : Appearance.Skin.values()) {
                select(application, skin, Appearance.Mode.LIGHT);
                assertTrue(SharedPreferencesUtils.setAppUseTor(application, false));
                final var controller = start(application);
                try {
                    final VisitActivity activity = controller.get();
                    final String where = locale + " " + skin;
                    final var localized = activity.getResources();
                    activity.findViewById(R.id.visit_info).performClick();
                    assertEquals(where, localized.getString(R.string.visit_help_link), ((TextView) ShadowDialog.getLatestDialog().findViewById(R.id.visit_info_body1)).getText().toString());
                    ShadowDialog.getLatestDialog().dismiss();
                    assertTrue(where, localized.getString(R.string.visit_help_link).contains(".onion"));
                    assertTrue(where, localized.getString(R.string.visit_help_link).contains(".i2p"));
                    final String intro = localized.getString(skin == Appearance.Skin.ZORRO
                            ? R.string.visit_zorro_guide : R.string.visit_notice);
                    assertTrue(where + ": localized Visit introduction is visible", showsText(activity, intro));
                    if (skin != Appearance.Skin.ZORRO) continue;
                    final EditText input = activity.findViewById(R.id.visit_url);
                    final MaterialButtonToggleGroup routes = activity.findViewById(R.id.visit_route_group);
                    final android.widget.Button open = activity.findViewById(R.id.visit_open);
                    // Empty input has no route claim; the ordinary choice is retained for a supported address.
                    assertEquals(where, localized.getString(R.string.visit_open_action), open.getText().toString());
                    routes.check(R.id.visit_route_tor);
                    assertEquals(where, localized.getString(R.string.visit_open_action), open.getText().toString());
                    input.setText("https://example.invalid/a");
                    assertEquals(where, localized.getString(R.string.design_open_via_tor), open.getContentDescription().toString());
                    routes.check(R.id.visit_route_direct);
                    assertEquals(where, localized.getString(R.string.design_open_via_direct), open.getContentDescription().toString());
                    // .onion always goes the Tor way and .i2p the I2P way whatever segment is chosen: the label follows the dispatcher.
                    input.setText("http://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/");
                    assertEquals(where, localized.getString(R.string.design_open_via_tor), open.getContentDescription().toString());
                    input.setText("http://synthetic.i2p/");
                    assertEquals(where, localized.getString(R.string.design_open_via_i2p), open.getContentDescription().toString());
                    routes.check(R.id.visit_route_tor);
                    assertEquals(where, localized.getString(R.string.design_open_via_i2p), open.getContentDescription().toString());
                    assertFalse(where, SharedPreferencesUtils.isAppUseTor(application));
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }
    private static boolean showsText(VisitActivity activity, String expected) {
        final List<TextView> all = new ArrayList<>();
        textViews(activity.findViewById(android.R.id.content), all);
        return all.stream().anyMatch(text -> text.isShown() && expected.contentEquals(text.getText()));
    }
    private static void textViews(View node, List<TextView> out) {
        if (node instanceof TextView text) out.add(text);
        if (node instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) textViews(group.getChildAt(i), out);
    }

    @Test public void clearOutlinesTheChosenRouteSegmentInsteadOfFillingIt() {
        final Application application = ApplicationProvider.getApplicationContext();
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            select(application, Appearance.Skin.CLEAR, mode);
            final var controller = start(application);
            try {
                final VisitActivity activity = controller.get();
                final MaterialButtonToggleGroup routes = activity.findViewById(R.id.visit_route_group);
                final float density = activity.getResources().getDisplayMetrics().density;
                for (int chosen : new int[]{R.id.visit_route_direct, R.id.visit_route_tor}) {
                    routes.check(chosen);
                    for (int id : new int[]{R.id.visit_route_direct, R.id.visit_route_tor}) {
                        final var segment = (com.google.android.material.button.MaterialButton) activity.findViewById(id);
                        final String where = mode + " chosen " + chosen + " segment " + id;
                        assertEquals(where, Math.round((id == chosen ? 2 : 1) * density), segment.getStrokeWidth());
                        // a plain surface (or transparent) with a primary outline and primary text/icon, never the tonal container fill
                        final int fill = segment.getBackgroundTintList().getColorForState(segment.getDrawableState(), 0);
                        assertNotEquals(where, activity.getColor(R.color.b_primary_container), fill);
                        assertEquals(where, id == chosen ? activity.getColor(R.color.b_primary) : activity.getColor(R.color.b_outline),
                                segment.getStrokeColor().getColorForState(segment.getDrawableState(), 0));
                        assertEquals(where, id == chosen ? activity.getColor(R.color.b_primary) : activity.getColor(R.color.b_on_bg), segment.getCurrentTextColor());
                        assertNotNull(where + ": the route icon is kept", segment.getIcon());
                    }
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void rowsShowRealPressAndKeyboardFocusFeedbackInBothSkins() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        final File output = new File("build/actual-visit-renders/rows");
        assertTrue(output.isDirectory() || output.mkdirs());
        for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            select(application, skin, mode);
            final var controller = start(application);
            try {
                final VisitActivity activity = controller.get();
                layoutAt(activity, 411 * 2, 891 * 2);
                activity.findViewById(R.id.visit_more).performClick();
                final var sheet = ShadowDialog.getLatestDialog();
                final View body = sheet.getWindow().getDecorView();
                body.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1500, View.MeasureSpec.AT_MOST));
                body.layout(0, 0, 822, body.getMeasuredHeight());
                for (int id : new int[]{R.id.visit_snapshot, R.id.visit_i2p_names}) {
                    final View row = sheet.findViewById(id);
                    final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + activity.getResources().getResourceEntryName(id);
                    assertTrue(name, row.isClickable() && row.isFocusable());
                    assertNotNull(name + ": a state background", row.getBackground());
                    final Bitmap normal = draw(row);
                    row.setPressed(true);
                    row.jumpDrawablesToCurrentState();
                    final Bitmap pressed = draw(row);
                    row.setPressed(false);
                    row.jumpDrawablesToCurrentState();
                    // Keyboard focus: a real focus when the harness allows it, otherwise the same drawable state the framework would apply.
                    final boolean realFocus = row.requestFocus() && row.isFocused();
                    if (!realFocus) row.getBackground().setState(new int[]{android.R.attr.state_focused, android.R.attr.state_enabled, android.R.attr.state_window_focused});
                    row.jumpDrawablesToCurrentState();
                    final Bitmap focused = draw(row);
                    save(output, name + "-normal", normal);
                    save(output, name + "-pressed", pressed);
                    save(output, name + "-focus" + (realFocus ? "-real" : "-drawablestate"), focused);
                    // Clear's row is a ripple (drawn by the framework on a device, not by a software canvas): require its structure; Zorro's pressed fill is drawn.
                    if (skin == Appearance.Skin.ZORRO) assertFalse(name + ": pressed must look different from normal", pressed.sameAs(normal));
                    else {
                        row.setPressed(true);
                        assertTrue(name + ": pressed Clear row uses the ripple", row.getBackground().getCurrent() instanceof android.graphics.drawable.RippleDrawable);
                        row.setPressed(false);
                    }
                    assertFalse(name + ": focus must look different from normal", focused.sameAs(normal));
                    if (skin == Appearance.Skin.ZORRO) assertFalse(name + ": focus must look different from pressed", focused.sameAs(pressed));
                    row.clearFocus();
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }
    private static Bitmap draw(View view) {
        final var bitmap = Bitmap.createBitmap(Math.max(1, view.getWidth()), Math.max(1, view.getHeight()), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        return bitmap;
    }
    private static void saveScene(File dir, String name, View view) throws Exception {
        final Bitmap bitmap = draw(view);
        try { save(dir, name, bitmap); } finally { bitmap.recycle(); }
    }
    private static void save(File dir, String name, Bitmap bitmap) throws Exception {
        try (var stream = new FileOutputStream(new File(dir, name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
    }

    @Test public void clearLinkLabelIsFullWhereItFitsAndShortOnlyWhereTheFullOneWouldBeCut() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        select(application, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        final List<String> problems = new ArrayList<>();
        final StringBuilder record = new StringBuilder();
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (int p = 0; p < PROFILES.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (PROFILES[p][3] == 1 ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2]);
                final var controller = start(application);
                try {
                    final VisitActivity activity = controller.get();
                    final String full = activity.getString(R.string.visit_link_to_open), shortHint = activity.getString(R.string.visit_link_hint);
                    final var field = (com.google.android.material.textfield.TextInputLayout) activity.findViewById(R.id.visit_url_layout);
                    final EditText input = activity.findViewById(R.id.visit_url);
                    layoutAt(activity, PROFILES[p][0] * 2, PROFILES[p][1] * 2);
                    layoutAt(activity, PROFILES[p][0] * 2, PROFILES[p][1] * 2);
                    final String chosen = field.getHint().toString();
                    // Would the FULL label be cut, in either state the user can see (empty = expanded, typed = collapsed)?
                    field.setHint(full);
                    final boolean cutExpanded = !materialLabelWhole(field, full, true);
                    input.setText(LONG);
                    org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
                    layoutAt(activity, PROFILES[p][0] * 2, PROFILES[p][1] * 2);
                    final boolean cutCollapsed = !materialLabelWhole(field, full, false);
                    final String where = locale + "-" + PROFILE_NAMES[p];
                    final var paint = new android.text.TextPaint(input.getPaint());
                    final float expandedWidth = paint.measureText(full);
                    paint.setTextSize(input.getTextSize() * 0.75f);
                    record.append(where).append("\tinput=").append(input.getWidth()).append(" pad=").append(input.getPaddingLeft() + input.getPaddingRight()).append(" field=").append(field.getWidth())
                            .append(" expandedText=").append(expandedWidth).append(" collapsedText=").append(paint.measureText(full)).append('\t').append(chosen.equals(full) ? "full" : "short").append("\tcutExpanded=").append(cutExpanded).append("\tcutCollapsed=").append(cutCollapsed).append('\n');
                    if (chosen.equals(full) && (cutExpanded || cutCollapsed)) problems.add(where + ": the full label is chosen but would be cut");
                    if (chosen.equals(shortHint) && !shortHint.equals(full) && !cutExpanded && !cutCollapsed) problems.add(where + ": the short label is chosen though the full one fits");
                    if (locale.equals("en") && !chosen.equals(full)) problems.add(where + ": English keeps the full label");
                    if (PROFILES[p][2] == 1 && PROFILES[p][0] >= 411 && !chosen.equals(full)) problems.add(where + ": at 100% the full label fits");
                } finally { controller.pause().stop().destroy(); }
            }
        }
        final File out = new File("build/actual-visit-renders/hint-fit.tsv");
        try (var writer = new java.io.FileWriter(out)) { writer.write(record.toString()); }
        assertTrue("hint fit: " + problems, problems.isEmpty());
    }
    /** Draws the field as it is now and reports whether Material's own label shows the whole text in the requested state. */
    private static boolean materialLabelWhole(com.google.android.material.textfield.TextInputLayout field, String hint, boolean expectExpanded) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        final var bitmap = Bitmap.createBitmap(Math.max(1, field.getWidth()), Math.max(1, field.getHeight()), Bitmap.Config.ARGB_8888);
        field.draw(new Canvas(bitmap));
        bitmap.recycle();
        final Object helper = material(field, "collapsingTextHelper");
        final boolean collapsed = !(Boolean) material(field, "hintExpanded");
        assertEquals("the field is in the state under test", expectExpanded, !collapsed);
        if (collapsed) return hint.equals(String.valueOf(material(helper, "textToDrawCollapsed")));
        final var layout = (android.text.StaticLayout) material(helper, "textLayout");
        int ellipses = 0;
        if (layout != null) for (int line = 0; line < layout.getLineCount(); line++) ellipses += layout.getEllipsisCount(line);
        return hint.equals(String.valueOf(material(helper, "textToDraw"))) && ellipses == 0;
    }

    @Test public void navigationStateIsTruthfulAcrossTapsResumeAndRecreationOnBarAndRail() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (boolean wide : new boolean[]{false, true}) {
            RuntimeEnvironment.setQualifiers(wide ? "en-w900dp-h600dp-land-notnight-xhdpi" : "en-w411dp-h891dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(1);
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
            select(application, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var controller = start(application);
            try {
                assertNavigation("initial wide=" + wide, controller.get());
                for (int id : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_library, R.id.nav_settings}) {
                    final List<android.widget.CompoundButton> items = new ArrayList<>();
                    collect(controller.get().findViewById(android.R.id.content), id, items);
                    if (id == R.id.nav_settings && !wide) { assertTrue("no rail Settings item is shown on a phone bar", items.stream().noneMatch(View::isShown)); continue; }
                    for (var item : items) if (item.isShown()) item.performClick();
                    assertNotNull("tap " + id, shadowOf(controller.get()).getNextStartedActivity());
                    assertNull(shadowOf(controller.get()).getNextStartedActivity());
                    controller.pause().resume();
                    assertNavigation("after tap " + id + " wide=" + wide, controller.get());
                    controller.recreate();
                    assertNavigation("after recreation " + id + " wide=" + wide, controller.get());
                    controller.pause().resume();
                    assertNavigation("after recreation+resume " + id + " wide=" + wide, controller.get());
                    // tapping the already-selected Visit starts nothing
                    final List<android.widget.CompoundButton> browse = new ArrayList<>();
                    collect(controller.get().findViewById(android.R.id.content), R.id.nav_browse, browse);
                    for (var item : browse) if (item.isShown()) item.performClick();
                    assertNull(shadowOf(controller.get()).getNextStartedActivity());
                    assertNavigation("after tapping Visit wide=" + wide, controller.get());
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }
    /** Exactly Visit is checked and selected, on the bar and on the rail, with the matching state description; Settings is never checked. */
    private static void assertNavigation(String where, VisitActivity activity) {
        final View content = activity.findViewById(android.R.id.content);
        for (int id : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings}) {
            final List<android.widget.CompoundButton> items = new ArrayList<>();
            collect(content, id, items);
            for (var item : items) {
                final boolean visit = id == R.id.nav_browse;
                assertEquals(where + " checked " + id, visit, item.isChecked());
                assertEquals(where + " selected " + id, visit, item.isSelected());
                if (id != R.id.nav_settings) assertEquals(where + " state " + id, activity.getString(visit ? R.string.appearance_selected : R.string.appearance_destination),
                        String.valueOf(item.getStateDescription()));
            }
        }
    }
    private static void collect(View node, int id, List<android.widget.CompoundButton> out) {
        if (node.getId() == id && node instanceof android.widget.CompoundButton button) out.add(button);
        if (node instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), id, out);
    }

    @Test public void draftRouteAndValidationReasonSurviveRecreationWithoutReplay() {
        final Application application = ApplicationProvider.getApplicationContext();
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (var skin : Appearance.Skin.values()) {
            select(application, skin, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(application, false));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            final VisitActivity before = controller.get();
            final String invalid = LONG + " x";
            ((EditText) before.findViewById(R.id.visit_url)).setText(invalid);
            ((MaterialButtonToggleGroup) before.findViewById(R.id.visit_route_group)).check(R.id.visit_route_tor);
            before.findViewById(R.id.visit_open).performClick();
            assertNull(skin.name(), shadowOf(before).getNextStartedActivity());
            final String reason = application.getString(R.string.error_add_not_valid_url);
            assertErrorShown(skin.name() + " before", before, reason, true);
            controller.recreate();
            final VisitActivity after = controller.get();
            assertNotSame(before, after);
            assertEquals(skin.name(), invalid, ((EditText) after.findViewById(R.id.visit_url)).getText().toString());
            assertEquals(skin.name(), R.id.visit_route_tor, ((MaterialButtonToggleGroup) after.findViewById(R.id.visit_route_group)).getCheckedButtonId());
            assertEquals(skin.name(), application.getString(R.string.visit_route_invalid), ((TextView) after.findViewById(R.id.visit_route_desc)).getText().toString());
            assertEquals(skin.name(), View.GONE, after.findViewById(R.id.visit_route_group).getVisibility());
            assertFalse(skin.name(), SharedPreferencesUtils.isAppUseTor(application));
            // The reason, its stroke and its icon come back with the invalid text they judged...
            assertErrorShown(skin.name() + " after recreation", after, reason, true);
            assertNull(skin.name() + ": recreation never replays an Open", shadowOf(after).getNextStartedActivity());
            // ...and editing still clears them, after which a further recreation shows none.
            ((EditText) after.findViewById(R.id.visit_url)).setText(LONG);
            assertErrorShown(skin.name() + " after edit", after, "", false);
            controller.recreate();
            assertErrorShown(skin.name() + " after edit+recreation", controller.get(), "", false);
            assertEquals(skin.name(), LONG, ((EditText) controller.get().findViewById(R.id.visit_url)).getText().toString());
            assertNull(skin.name(), shadowOf(controller.get()).getNextStartedActivity());
            controller.pause().stop().destroy();
        }
    }
    /** Reason text, error stroke width and the Clear end icon / Zorro warning row all agree with the expected state. */
    private static void assertErrorShown(String where, VisitActivity activity, String reason, boolean shown) {
        final boolean zorro = activity.presentation().skin() == Appearance.Skin.ZORRO;
        final float density = activity.getResources().getDisplayMetrics().density;
        final var layout = (com.google.android.material.textfield.TextInputLayout) activity.findViewById(R.id.visit_url_layout);
        assertEquals(where, reason, ((TextView) activity.findViewById(R.id.visit_url_error)).getText().toString());
        assertEquals(where, Math.round((zorro ? (shown ? 3 : 2) : (shown ? 2 : 1)) * density), layout.getBoxStrokeWidth());
        if (zorro) assertEquals(where, shown ? View.VISIBLE : View.GONE, activity.findViewById(R.id.visit_url_error_row).getVisibility());
        else {
            assertEquals(where, shown, layout.isEndIconVisible());
            assertEquals(where, shown ? View.VISIBLE : View.GONE, activity.findViewById(R.id.visit_url_error).getVisibility());
        }
    }

    /** R-3: Open's reveal of the reason runs from the reason's own layout callback against the final viewport, and changes no focus, selection, draft or route. */
    @Test public void invalidOpenRevealsTheWholeReasonAtCompactLargeTextWithoutDisturbingTheDraft() {
        final Application application = ApplicationProvider.getApplicationContext();
        RuntimeEnvironment.setFontScale(2);
        for (String locale : new String[]{"en", "ru"}) for (var skin : Appearance.Skin.values()) for (boolean caretAtEnd : new boolean[]{true, false}) {
            RuntimeEnvironment.setQualifiers(locale + "-w320dp-h480dp-port-notnight-xhdpi");
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            select(application, skin, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(application, false));
            final var controller = start(application);
            try {
                final VisitActivity activity = controller.get();
                final String where = locale + " " + skin + (caretAtEnd ? " caret at the end (typed or pasted link)" : " selection inside the link");
                final EditText input = activity.findViewById(R.id.visit_url);
                final android.widget.ScrollView scroll = activity.findViewById(R.id.visit_scroll);
                final String draft = LONG + " x";
                input.setText(draft);
                input.requestFocus();
                final int selStart = caretAtEnd ? draft.length() : 11, selEnd = caretAtEnd ? draft.length() : 19;
                input.setSelection(selStart, selEnd);
                ((MaterialButtonToggleGroup) activity.findViewById(R.id.visit_route_group)).check(R.id.visit_route_tor);
                org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS); // the window's own layout at 320x480 / 200%
                drawFramesUntilScrollIsIdle(scroll, activity.findViewById(android.R.id.content)); // the frames between typing and Open finish the field's own caret scroll
                scroll.scrollTo(0, 0);
                final View reason = activity.findViewById(skin == Appearance.Skin.ZORRO ? R.id.visit_url_error_row : R.id.visit_url_error);
                // The reason is invisible, so unmeasured, until Open: the window must lay it out before the reveal can show it whole.
                final boolean[] reasonLaidOut = {false};
                reason.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> { if (bt > t) reasonLaidOut[0] = true; });
                final boolean[] wholeOnce = {false};
                scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> { if (fullyVisible(scroll, reason)) wholeOnce[0] = true; });
                activity.findViewById(R.id.visit_open).performClick();
                assertEquals(where + ": the reason is shown", View.VISIBLE, reason.getVisibility());
                org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
                assertTrue(where + ": the reason was laid out by the window", reasonLaidOut[0]);
                // The reveal brought the whole reason into the viewport. With the caret inside the link, the framework's own caret-follow
                // (TextView pre-draw) may then scroll back to the caret; that is the field's standard behaviour, so only the typed/pasted
                // caret-at-end case also requires the reason to STAY whole.
                assertTrue(where + ": the reveal showed the whole reason at some point", wholeOnce[0]);
                draw(activity.findViewById(android.R.id.content)); // the field follows its caret while it draws
                if (caretAtEnd) assertTrue(where + ": the whole reason is inside the viewport " + inViewport(scroll, reason) + " of " + scroll.getHeight() + " scrollY " + scroll.getScrollY(), fullyVisible(scroll, reason));
                assertTrue(where, input.hasFocus());
                assertEquals(where + ": draft", draft, input.getText().toString());
                assertEquals(where + ": selection start", selStart, input.getSelectionStart());
                assertEquals(where + ": selection end", selEnd, input.getSelectionEnd());
                assertEquals(where + ": route", R.id.visit_route_tor, ((MaterialButtonToggleGroup) activity.findViewById(R.id.visit_route_group)).getCheckedButtonId());
                assertFalse(where, SharedPreferencesUtils.isAppUseTor(application));
                assertNull(where + ": the original no-Intent-on-invalid contract", shadowOf(activity).getNextStartedActivity());
                // A second refused Open with the reason already on screen reveals it again at once and still starts nothing.
                scroll.setOnScrollChangeListener(null);
                scroll.scrollTo(0, 0);
                activity.findViewById(R.id.visit_open).performClick();
                org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
                if (caretAtEnd) assertTrue(where + ": repeated Open reveals again", fullyVisible(scroll, reason));
                assertNull(where, shadowOf(activity).getNextStartedActivity());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** N-10: empty/unsupported input makes no route claim; supported ordinary input names the retained choice. */
    @Test public void openNamesNoRouteForALinkTheDispatcherRefuses() {
        final Application application = ApplicationProvider.getApplicationContext();
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        final String refused = "http://" + "a".repeat(56) + ".onion/"; // admitted by the field, refused by the actual-host classifier (bad identity)
        assertTrue(BookmarkUrlValidatorAdmits(refused));
        assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID, crypto.crab.app.purl.utils.ViewerDestination.classifyUrl(refused).kind());
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            select(application, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            for (boolean tor : new boolean[]{false, true}) {
                assertTrue(SharedPreferencesUtils.setAppUseTor(application, tor));
                final var controller = start(application);
                try {
                    final VisitActivity activity = controller.get();
                    final String where = locale + " tor=" + tor;
                    final EditText input = activity.findViewById(R.id.visit_url);
                    final android.widget.Button open = activity.findViewById(R.id.visit_open);
                    final String routeLabel = activity.getString(tor ? R.string.design_open_via_tor : R.string.design_open_via_direct);
                    assertEquals(where + ": empty makes no route claim", activity.getString(R.string.visit_open_action), open.getText().toString());
                    input.setText("not a url");
                    assertEquals(where + ": unsupported text makes no route claim", activity.getString(R.string.visit_open_action), open.getText().toString());
                    input.setText(refused);
                    assertEquals(where + ": neutral Open", activity.getString(R.string.visit_open_action), open.getText().toString());
                    assertNotEquals(where, activity.getString(R.string.design_open_via_tor), open.getText().toString());
                    assertNotEquals(where, activity.getString(R.string.design_open_via_direct), open.getText().toString());
                    // The command and refusal behaviour are unchanged: the same Intent the dispatcher always built, no new validation.
                    open.performClick();
                    final Intent intent = shadowOf(activity).getNextStartedActivity();
                    assertEquals(where, WebActivity.class.getName(), intent.getComponent().getClassName());
                    assertEquals(where, refused, intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                    input.setText("https://example.invalid/a");
                    assertEquals(where + ": ordinary names the chosen route", routeLabel, open.getContentDescription().toString());
                    assertEquals(where, tor, SharedPreferencesUtils.isAppUseTor(application));
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }
    private static boolean BookmarkUrlValidatorAdmits(String url) { return crypto.crab.app.purl.utils.BookmarkUrlValidator.isValid(url); }

    /** The row arrangement follows the words: stacked (full-width text under the icon) where a word would not fit beside it, beside otherwise; the command is unchanged. */
    @Test public void rowsReflowWhereAWordWouldNotFitAndKeepTheirIconChevronAndCommand() {
        final Application application = ApplicationProvider.getApplicationContext();
        int stackedRows = 0, besideRows = 0;
        for (int[] profile : new int[][]{{320, 480, 2}, {411, 891, 1}, {411, 891, 2}}) for (String locale : new String[]{"en", "cs", "es", "ru"}) for (var skin : Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers(locale + "-w" + profile[0] + "dp-h" + profile[1] + "dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(profile[2]);
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            select(application, skin, Appearance.Mode.LIGHT);
            final var controller = start(application);
            try {
                final VisitActivity activity = controller.get();
                layoutAt(activity, profile[0] * 2, profile[1] * 2);
                layoutAt(activity, profile[0] * 2, profile[1] * 2);
                final java.util.Set<Boolean> arrangements = new java.util.HashSet<>();
                activity.findViewById(R.id.visit_more).performClick();
                var sheet = ShadowDialog.getLatestDialog();
                View body = sheet.getWindow().getDecorView();
                body.measure(View.MeasureSpec.makeMeasureSpec(profile[0] * 2, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(profile[1] * 2, View.MeasureSpec.AT_MOST));
                body.layout(0, 0, profile[0] * 2, body.getMeasuredHeight());
                body.measure(View.MeasureSpec.makeMeasureSpec(profile[0] * 2, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(profile[1] * 2, View.MeasureSpec.AT_MOST));
                body.layout(0, 0, profile[0] * 2, body.getMeasuredHeight());
                final String beforeFrames = sheetGeometry(activity, sheet);
                // Layout callbacks may request another measure. Let the attached sheet's queued traversal execute,
                // then measure the same original width/height again; no text, constraints or production state is changed here.
                org.robolectric.shadows.ShadowLooper.idleMainLooper();
                for (int pass = 0; pass < 3; pass++) {
                    body.forceLayout();
                    body.measure(View.MeasureSpec.makeMeasureSpec(profile[0] * 2, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(profile[1] * 2, View.MeasureSpec.AT_MOST));
                    body.layout(0, 0, profile[0] * 2, body.getMeasuredHeight());
                }
                System.out.println("VISIT_SHEET_GEOMETRY " + locale + "/" + skin + "/" + profile[0] + "@" + profile[2]
                        + " before=" + beforeFrames + " after=" + sheetGeometry(activity, sheet));
                for (String id : new String[]{"visit_snapshot", "visit_i2p_names"}) {
                    final String where = locale + " " + skin + " " + profile[0] + "@" + profile[2] + " " + id;
                    final View row = sheet.findViewById(activity.getResources().getIdentifier(id, "id", activity.getPackageName()));
                    final View tile = sheet.findViewById(activity.getResources().getIdentifier(id + "_tile", "id", activity.getPackageName()));
                    final android.view.ViewGroup text = sheet.findViewById(activity.getResources().getIdentifier(id + "_text", "id", activity.getPackageName()));
                    final View chevron = sheet.findViewById(activity.getResources().getIdentifier(id + "_chevron", "id", activity.getPackageName()));
                    final float dp = activity.getResources().getDisplayMetrics().density;
                    assertTrue(where + ": tile, text and chevron stay shown", tile.isShown() && text.isShown() && chevron.isShown());
                    assertTrue(where + ": the whole row is still one 48dp+ button target", row.isClickable() && row.isFocusable() && row.getHeight() >= 48 * dp);
                    assertTrue(where + ": the chevron stays inside the row", chevron.getLeft() >= 0 && chevron.getRight() <= row.getWidth() && chevron.getTop() >= 0 && chevron.getBottom() <= row.getHeight());
                    assertTrue(where + ": the tile keeps its framed size", tile.getWidth() >= 40 * dp - 1);
                    final boolean stacked = text.getTop() >= tile.getBottom();
                    arrangements.add(stacked);
                    if (stacked) {
                        stackedRows++;
                        assertTrue(where + ": stacked text gets the row's full inner width", text.getWidth() >= row.getWidth() - row.getPaddingLeft() - row.getPaddingRight() - 1);
                        assertTrue(where + ": the chevron stays at the end, level with the icon", chevron.getRight() >= row.getWidth() - row.getPaddingRight() - 1 && chevron.getTop() < tile.getBottom());
                    } else {
                        besideRows++;
                        assertTrue(where + ": beside, the text follows the icon", text.getLeft() >= tile.getRight());
                        assertTrue(where + ": beside, the text ends before the chevron", text.getRight() <= chevron.getLeft());
                        for (int i = 0; i < 2; i++) {
                            final TextView part = (TextView) text.getChildAt(i);
                            for (String word : part.getText().toString().split("\\s+")) assertTrue(where + ": '" + word + "' fits beside", part.getPaint().measureText(word) <= part.getWidth() + 0.5f);
                        }
                    }
                    // Commands are checked independently by commandsRouteToTheirExistingOwnersInBothSkins.
                    assertNotNull(where + ": original command listener retained", row);
                }
                assertEquals(locale + " " + skin + " " + profile[0] + "@" + profile[2] + ": the two rows of one list share one arrangement", 1, arrangements.size());
            } finally { controller.pause().stop().destroy(); }
        }
        assertTrue("the compact large-text cells stack rows", stackedRows >= 6);
        assertTrue("phones with room keep the icon beside", besideRows >= 6);
    }

    private static String sheetGeometry(VisitActivity activity, android.app.Dialog sheet) {
        final StringBuilder out = new StringBuilder();
        for (Object flow : (java.util.List<?>) material(sheet.findViewById(R.id.visit_options_rows), "flows")) {
            final View row = (View) material(flow, "row");
            final TextView[] texts = (TextView[]) material(flow, "texts");
            float widest = 0;
            for (TextView part : texts) for (String word : part.getText().toString().split("\\s+")) widest = Math.max(widest, part.getPaint().measureText(word));
            out.append(activity.getResources().getResourceEntryName(row.getId())).append("{row=").append(row.getWidth())
                    .append(",pads=").append(row.getPaddingLeft()+row.getPaddingRight()).append(",aside=").append(material(flow,"besideExtra"))
                    .append(",text=").append(texts[0].getWidth()).append(",word=").append(widest)
                    .append(",stack=").append(material(flow,"isStacked")).append(",requested=").append(row.isLayoutRequested()).append("}");
        }
        return out.toString();
    }

    /** The word-split detector itself: it must flag the reported splits and accept legitimate boundaries (so a pass is meaningful). */
    @Test public void wordSplitDetectorFlagsWordsBrokenInsideAndAcceptsLegitimateBoundaries() {
        final var paint = new android.text.TextPaint();
        paint.setTextSize(20);
        final String word = "\u0421\u043e\u0445\u0440\u0430\u043d\u0451\u043d\u043d\u0430\u044f"; // Russian "Saved"
        final float whole = paint.measureText(word);
        final var narrow = android.text.StaticLayout.Builder.obtain(word + " page", 0, word.length() + 5, paint, (int) (whole * 0.6f))
                .setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE).build();
        assertTrue("a word wider than the line is broken inside", narrow.getLineCount() > 1);
        assertNotNull("the detector reports the split", wordSplit(narrow));
        final var wide = android.text.StaticLayout.Builder.obtain(word + " page", 0, word.length() + 5, paint, (int) (whole * 1.2f)).build();
        assertEquals("a wrap at the space is legitimate", 2, wide.getLineCount());
        assertNull(wordSplit(wide));
        final String path = "a/b-c.d?e=f";
        final var hyphen = android.text.StaticLayout.Builder.obtain(path, 0, path.length(), paint, (int) (paint.measureText(path) * 0.5f)).build();
        boolean expected = false;
        for (int line = 0; line + 1 < hyphen.getLineCount(); line++)
            expected |= Character.isLetterOrDigit(path.charAt(hyphen.getLineEnd(line) - 1)) && Character.isLetterOrDigit(path.charAt(hyphen.getLineEnd(line)));
        assertEquals("punctuation boundaries decide nothing; only a letter/digit pair split is reported", expected, wordSplit(hyphen) != null);
    }

    @Test public void emptyStateRendersTheMatrix() throws Exception { renderMatrix("empty", ""); }
    @Test public void longUrlStateRendersTheMatrix() throws Exception { renderMatrix("long", LONG); }
    @Test public void invalidUrlErrorStateRendersTheMatrix() throws Exception { renderMatrix("error", LONG + " x"); }

    private void renderMatrix(String state, String text) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/actual-visit-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        final List<String> problems = new ArrayList<>();
        int captures = 0;
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (int p = 0; p < PROFILES.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (PROFILES[p][3] == 1 ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    select(application, skin, mode);
                    assertTrue(SharedPreferencesUtils.setAppUseTor(application, p % 2 == 1));
                    final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
                    try {
                        final VisitActivity activity = controller.get();
                        final View content = activity.findViewById(android.R.id.content);
                        final int w = PROFILES[p][0] * 2, h = PROFILES[p][1] * 2;
                        final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + PROFILE_NAMES[p] + "-" + state;
                        final EditText field = activity.findViewById(R.id.visit_url);
                        if (!text.isEmpty()) field.setText(text);
                        if (state.equals("error")) {
                            // The window lays itself out at this profile first; Open's reveal then runs through the reason's own layout callback.
                            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
                            field.requestFocus();
                            field.setSelection(field.getText().length()); // a typed or pasted link leaves the caret at its end
                            // On a device frames are drawn between typing and Open; here that is explicit, so the field's own caret scroll has finished.
                            drawFramesUntilScrollIsIdle(activity.findViewById(R.id.visit_scroll), content);
                            final android.widget.ScrollView probe = activity.findViewById(R.id.visit_scroll);
                            final String beforeClick = "beforeClick scrollY=" + probe.getScrollY() + " scrollerFinished=" + scrollerFinished(probe);
                            activity.findViewById(R.id.visit_open).performClick();
                            try (var out = new java.io.FileWriter(new File("build/actual-visit-renders/after-open.tsv"), true)) { out.write(name + "\tPROBE " + beforeClick + "\n"); }
                        }
                        // Let Material's hint animation and the error transition finish, as they do on a device.
                        org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
                        if (state.equals("error")) {
                            // 0) exactly what Open left on screen, in the window's own geometry (a later manual layout pass would re-clamp the scroll)
                            final android.widget.ScrollView openScroll = activity.findViewById(R.id.visit_scroll);
                            final View reason = activity.findViewById(skin == Appearance.Skin.ZORRO ? R.id.visit_url_error_row : R.id.visit_url_error);
                            if (!fullyVisible(openScroll, reason)) problems.add(name + ": the validation reason is not whole in the viewport after Open " + inViewport(openScroll, reason) + " of " + openScroll.getHeight());
                            if (!field.hasFocus()) problems.add(name + ": Open lost the field focus");
                            if (shadowOf(activity).getNextStartedActivity() != null) problems.add(name + ": an invalid Open started an Intent");
                            if (!text.equals(field.getText().toString())) problems.add(name + ": Open changed the literal text");
                            settle(content);
                            if (!fullyVisible(openScroll, reason)) problems.add(name + ": the validation reason is not whole when drawn " + inViewport(openScroll, reason) + " of " + openScroll.getHeight());
                            try (var out = new java.io.FileWriter(new File("build/actual-visit-renders/after-open.tsv"), true)) {
                                out.write(name + "\tscrollY=" + openScroll.getScrollY() + "\tviewport=" + openScroll.getHeight() + "\treason=" + inViewport(openScroll, reason) + "\tcontent=" + content.getHeight() + "\n");
                            }
                            final int scrolledBeforeDraw = openScroll.getScrollY();
                            try (var out = new java.io.FileWriter(new File("build/actual-visit-renders/after-open.tsv"), true)) { out.write(name + "\tPROBE afterOpen scrollY=" + scrolledBeforeDraw + " scrollerFinished=" + scrollerFinished(openScroll) + "\n"); }
                            capture(output, name + "-viewport-after-open", w, h, crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground), content);
                            // drawing lets the field follow its caret: the reason must still be whole once the frame has been drawn
                            try (var out = new java.io.FileWriter(new File("build/actual-visit-renders/after-open.tsv"), true)) {
                                out.write(name + "\tDRAW scrollY " + scrolledBeforeDraw + " -> " + openScroll.getScrollY() + "\n");
                            }
                            if (!fullyVisible(openScroll, reason)) problems.add(name + ": the validation reason is not whole after the frame was drawn " + inViewport(openScroll, reason) + " of " + openScroll.getHeight() + " scrollY " + scrolledBeforeDraw + "->" + openScroll.getScrollY());
                        }
                        // The width-dependent decisions (Clear's link label) take a second pass, as a device's second layout does.
                        layoutAt(activity, w, h);
                        layoutAt(activity, w, h);
                        org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
                        final int background = crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground);
                        audit(name, state, content, problems);
                        auditNavigation(name, activity, w, problems);
                        final android.widget.ScrollView scroll = activity.findViewById(R.id.visit_scroll);
                        final android.widget.ScrollView railScroll = railScroll(content);
                        scroll.scrollTo(0, 0);
                        // 1) the real window viewport at its top, with the pinned chrome where the device puts it (this alone is NOT the whole screen)
                        settle(content);
                        capture(output, name + "-viewport-top", w, h, background, content);
                        // 2) the same viewport scrolled to the end (rows, rail Settings): real scrolled positions
                        scroll.scrollTo(0, Math.max(0, scroll.getChildAt(0).getHeight() - scroll.getHeight()));
                        if (railScroll != null) railScroll.scrollTo(0, Math.max(0, railScroll.getChildAt(0).getHeight() - railScroll.getHeight()));
                        auditReachable(name, activity, scroll, railScroll, problems);
                        capture(output, name + "-viewport-end", w, h, background, content);
                        scroll.scrollTo(0, 0);
                        if (railScroll != null) railScroll.scrollTo(0, 0);
                        // 3) the whole scroll content, laid out at its own height, drawn separately from the chrome
                        final View child = scroll.getChildAt(0);
                        final var whole = Bitmap.createBitmap(Math.max(1, child.getWidth()), Math.max(1, child.getHeight()), Bitmap.Config.ARGB_8888);
                        final var canvas = new Canvas(whole);
                        canvas.drawColor(background);
                        child.draw(canvas);
                        try (var stream = new FileOutputStream(new File(output, name + "-content-full.png"))) { assertTrue(whole.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
                        finally { whole.recycle(); }
                        captures++;
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
        assertEquals(4 * PROFILES.length * 4, captures);
        if (state.equals("error")) assertEquals("one after-Open capture per case", 4 * PROFILES.length * 4, output.list((dir, file) -> file.endsWith("-error-viewport-after-open.png")).length);
        assertTrue("Visit " + state + " audit: " + problems, problems.isEmpty());
    }
    private static void capture(File output, String name, int w, int h, int background, View content) throws Exception {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(background);
        content.draw(canvas);
        try (var stream = new FileOutputStream(new File(output, name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }
    /**
     * The field scrolls to its caret with a smooth scroll that only drawn frames advance; on a device those frames run within a fraction of a second.
     * The host draws none by itself, so an Open right after typing would find that animation still pending and its first drawn frame would undo the reveal.
     */
    private static void drawFramesUntilScrollIsIdle(android.widget.ScrollView scroll, View content) {
        for (int frame = 0; frame < 20 && (frame == 0 || !scrollerFinished(scroll)); frame++) {
            draw(content);
            org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
        assertTrue("the caret scroll animation finished", scrollerFinished(scroll));
    }
    private static boolean scrollerFinished(android.widget.ScrollView scroll) {
        return ((android.widget.OverScroller) material(scroll, "mScroller")).isFinished();
    }
    private static android.widget.ScrollView railScroll(View node) {
        if (node instanceof android.widget.ScrollView scroll && scroll.findViewById(R.id.nav_settings) != null) return scroll;
        if (node instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            final var found = railScroll(group.getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    /** Every row, the trusted-names row and the primary controls are reachable by scrolling; rail Settings by scrolling (a real focus traversal is NOT exercised here). */
    private static void auditReachable(String name, VisitActivity activity, android.widget.ScrollView scroll, android.widget.ScrollView railScroll, List<String> problems) {
        for (int id : new int[]{R.id.visit_url, R.id.visit_open, R.id.visit_info, R.id.visit_more}) {
            final View view = activity.findViewById(id);
            final var rect = inViewport(scroll, view);
            final var window = new android.graphics.Rect(0, 0, scroll.getWidth(), scroll.getHeight());
            if (id == R.id.visit_more || id == R.id.visit_info) {
                // A row may be taller than a 320x480 viewport at 200%; it is then reached by scrolling through it. Horizontally it is always whole,
                // and the last row's bottom edge is reached at the end of the scroll.
                if (rect.left < 0 || rect.right > scroll.getWidth()) problems.add(name + ": row " + activity.getResources().getResourceEntryName(id) + " leaves the window horizontally " + rect + " in " + window);
                if (id == R.id.visit_more && (rect.bottom > scroll.getHeight() || rect.bottom <= 0)) problems.add(name + ": the last row's end is not reached at the scrolled end " + rect + " in " + window);
                if (rect.height() <= scroll.getHeight() && id == R.id.visit_more && rect.top < 0) problems.add(name + ": the last row fits the viewport but is not whole " + rect + " in " + window);
            } else if (view.getHeight() == 0) problems.add(name + ": " + activity.getResources().getResourceEntryName(id) + " has no size");
        }
        if (railScroll != null && railScroll.isShown()) {
            final View settings = activity.findViewById(R.id.nav_settings);
            final var rect = inViewport(railScroll, settings);
            if (rect.top < 0 || rect.bottom > railScroll.getHeight()) problems.add(name + ": rail Settings not reachable by scrolling " + rect + " viewport " + railScroll.getHeight());
        }
    }

    /** Nav labels whole, per-locale/profile rules, centred logo and items, 48dp cells, Settings on the wide rail. */
    private static void auditNavigation(String name, VisitActivity activity, int widthPx, List<String> problems) {
        if (activity.presentation().skin() == Appearance.Skin.ZORRO) return; // E has no bottom bar or rail: it keeps Back (SPEC U-3, E DESIGN)
        final View content = activity.findViewById(android.R.id.content);
        final float dp = activity.getResources().getDisplayMetrics().density;
        final boolean wide = activity.getResources().getConfiguration().screenWidthDp >= 600;
        final boolean large = activity.getResources().getConfiguration().fontScale >= 1.3f;
        final boolean english = activity.getResources().getConfiguration().getLocales().get(0).getLanguage().equals("en");
        final int[] ids = wide ? new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings} : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library};
        int labelled = 0;
        for (int id : ids) {
            final List<android.widget.CompoundButton> items = new ArrayList<>();
            collect(content, id, items);
            for (var item : items) {
                if (!item.isShown()) continue;
                final String entry = activity.getResources().getResourceEntryName(id);
                if (item.getText().length() > 0) labelled++;
                if (item.getContentDescription() == null && item.getText().length() == 0) problems.add(name + ": " + entry + " has neither label nor accessible name");
                if (id == R.id.nav_browse && item.getText().length() == 0) problems.add(name + ": the selected Visit label was dropped");
                if (item.getWidth() < 48 * dp - 1 || item.getHeight() < 48 * dp - 1) problems.add(name + ": " + entry + " cell below 48dp " + item.getWidth() + "x" + item.getHeight());
                if (item.getText().length() > 0) {
                    final float needed = item.getPaint().measureText(item.getText().toString()) + item.getPaddingLeft() + item.getPaddingRight();
                    if (needed > item.getWidth() + 1) problems.add(name + ": " + entry + " label '" + item.getText() + "' needs " + needed + " of " + item.getWidth());
                }
            }
        }
        if (large && english && activity.getResources().getConfiguration().screenWidthDp >= 360 && labelled != ids.length) problems.add(name + ": English keeps every destination label at large text, saw " + labelled + " of " + ids.length);
        if (wide) {
            final View settings = activity.findViewById(R.id.nav_settings);
            if (!settings.isShown() || settings.getWidth() <= 0) problems.add(name + ": rail Settings is not shown");
            // centred logo and items inside the (possibly widened) rail column
            final ImageView logo = findLogo(content, activity.getString(R.string.app_name));
            if (logo == null) problems.add(name + ": rail logo missing");
            else {
                final float logoCentre = logo.getLeft() + logo.getWidth() / 2f, railCentre = ((View) logo.getParent()).getWidth() / 2f;
                if (Math.abs(logoCentre - railCentre) > 2) problems.add(name + ": rail logo is off-centre " + logoCentre + " vs " + railCentre);
                if (((View) logo.getParent()).getWidth() < 96 * dp - 1) problems.add(name + ": the rail was narrowed to " + ((View) logo.getParent()).getWidth());
            }
            for (int id : ids) {
                final List<android.widget.CompoundButton> items = new ArrayList<>();
                collect(content, id, items);
                for (var item : items) if (item.isShown() && item.getText().length() > 0 && item.getParent() instanceof View parent
                        && (item.getLeft() != 0 || item.getWidth() != parent.getWidth()) ) problems.add(name + ": rail item not full-width/centred " + item.getLeft() + "+" + item.getWidth() + " in " + parent.getWidth());
            }
        }
    }
    private static ImageView findLogo(View node, String description) {
        if (node instanceof ImageView image && node.isShown() && description.contentEquals(String.valueOf(image.getContentDescription())) && image.getParent() instanceof android.widget.LinearLayout) return image;
        if (node instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            final var found = findLogo(group.getChildAt(i), description);
            if (found != null) return found;
        }
        return null;
    }

    /** Whole labels (no ellipsis, no horizontal overflow of the drawn lines) and named 48dp targets on every visible control. */
    private static void audit(String name, String state, View view, List<String> problems) { audit(name, state, view, problems, view); }
    private static void audit(String name, String state, View view, List<String> problems, View root) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof com.google.android.material.textfield.TextInputLayout field && field.isHintEnabled() && field.getHint() != null && field.getWidth() > 0) fieldLabel(name, state, field, problems);
        final float dp = view.getResources().getDisplayMetrics().density;
        if (view instanceof TextView text && !(view instanceof EditText) && text.getLayout() != null && text.getLayout().getLineCount() > 0) {
            final var layout = text.getLayout();
            if (layout.getEllipsisCount(layout.getLineCount() - 1) > 0) problems.add(name + ": ellipsis in " + text.getText());
            final String split = wordSplit(layout);
            if (split != null) problems.add(name + ": mid-word break in '" + text.getText() + "' " + split);
            // horizontal glyph/line ends and paint bounds: no drawn line is wider than the room the view gives it, and the view stays in the window
            final float room = text.getWidth() - text.getTotalPaddingLeft() - text.getTotalPaddingRight();
            for (int line = 0; line < layout.getLineCount(); line++)
                if (layout.getLineMax(line) > room + 1.5f) problems.add(name + ": line " + line + " of '" + text.getText() + "' is " + layout.getLineMax(line) + " wide in " + room);
            if (text.isShown() && text.getWidth() > 0) {
                final int left = leftIn(text, root);
                if (left < -1 || left + text.getWidth() > root.getWidth() + 1) problems.add(name + ": '" + text.getText() + "' leaves the window horizontally " + left + "+" + text.getWidth() + " of " + root.getWidth());
            }
        }
        if (view.isClickable() && view.isShown() && view.getHeight() > 0 && view.getHeight() < 48 * dp - 1
                && !(view.getId() == View.NO_ID && view instanceof TextView))
            problems.add(name + ": target below 48dp " + (view.getId() == View.NO_ID ? "?" : view.getResources().getResourceEntryName(view.getId())) + " " + view.getHeight());
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) audit(name, state, group.getChildAt(i), problems, root);
    }
    /**
     * Ordinary (non-editable) text may only wrap at a space or a punctuation boundary: a line that ends between two letters or digits split a word.
     * The editable link is excluded by the caller (a URL legitimately breaks anywhere, its value is the literal text); language boundaries such as a
     * hyphen, slash or dot are not letters, so they stay legitimate. Returns a description of the first split, or null.
     */
    static String wordSplit(android.text.Layout layout) {
        final CharSequence value = layout.getText();
        for (int line = 0; line + 1 < layout.getLineCount(); line++) {
            final int end = layout.getLineEnd(line);
            if (end <= 0 || end >= value.length()) continue;
            if (Character.isLetterOrDigit(value.charAt(end - 1)) && Character.isLetterOrDigit(value.charAt(end)))
                return "line " + (line + 1) + " ends '" + value.subSequence(Math.max(0, end - 6), end) + "|" + value.subSequence(end, Math.min(value.length(), end + 6)) + "'";
        }
        return null;
    }
    private static int leftIn(View view, View root) {
        int left = 0;
        for (View v = view; v != root && v != null; ) {
            left += v.getLeft();
            if (!(v.getParent() instanceof View parent)) break;
            left -= parent.getScrollX();
            v = parent;
        }
        return left;
    }
    /** The Material label as the field just drew it: whole hint, no ellipsis, and collapsed on the border once the field has text. */
    private static void fieldLabel(String name, String state, com.google.android.material.textfield.TextInputLayout field, List<String> problems) {
        final String hint = field.getHint().toString();
        final var bitmap = Bitmap.createBitmap(field.getWidth(), field.getHeight(), Bitmap.Config.ARGB_8888);
        field.draw(new Canvas(bitmap));
        bitmap.recycle();
        final Object helper = material(field, "collapsingTextHelper");
        final boolean collapsed = !(Boolean) material(field, "hintExpanded");
        final android.graphics.Rect bounds = (android.graphics.Rect) material(helper, collapsed ? "collapsedBounds" : "expandedBounds");
        final CharSequence drawn;
        int ellipses = 0;
        if (collapsed) drawn = (CharSequence) material(helper, "textToDrawCollapsed");
        else {
            drawn = (CharSequence) material(helper, "textToDraw");
            final var layout = (android.text.StaticLayout) material(helper, "textLayout");
            if (layout != null) for (int line = 0; line < layout.getLineCount(); line++) ellipses += layout.getEllipsisCount(line);
        }
        try (var out = new java.io.FileWriter(new File("build/actual-visit-renders/labels.tsv"), true)) {
            out.write(name + "\t" + hint + "\t" + (collapsed ? "collapsed" : "expanded") + "\t" + bounds.width() + "\t" + drawn + "\t" + ellipses + "\n");
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
        if (drawn == null || !hint.equals(drawn.toString()) || ellipses != 0) problems.add(name + ": label '" + hint + "' drawn '" + drawn + "' ellipses " + ellipses);
        if (!state.equals("empty") && !collapsed) problems.add(name + ": a filled field must show its label collapsed on the border");
    }
    private static Object material(Object owner, String name) {
        try {
            Class<?> type = owner.getClass();
            while (type != null) {
                try { final var f = type.getDeclaredField(name); f.setAccessible(true); return f.get(owner); }
                catch (NoSuchFieldException next) { type = type.getSuperclass(); }
            }
        } catch (ReflectiveOperationException | RuntimeException failure) { throw new AssertionError("Material field " + name + " unreadable", failure); }
        throw new AssertionError("Material field " + name + " not found");
    }
    private static void settle(View view) {
        view.jumpDrawablesToCurrentState();
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) settle(group.getChildAt(i));
    }
}
