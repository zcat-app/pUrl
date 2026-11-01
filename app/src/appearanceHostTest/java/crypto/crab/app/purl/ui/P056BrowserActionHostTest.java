package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ComponentName;
import android.graphics.Rect;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ExternalBrowserUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** P-056 host regressions. Synthetic local geometry/intents, never real routing proof. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class P056BrowserActionHostTest {
    private static final String SOURCE = "https://example.invalid/?utm_source=synthetic";
    private static final String EDITED = "https://example.invalid/exact%2Fpath?v=kept&flag#part";

    @Test public void browserSectionAndOriginalCommandsExistAcrossSkinsModesLocalesAndWidths() {
        final Application app = ApplicationProvider.getApplicationContext();
        for (String locale : new String[]{"en", "cs", "es", "ru"})
            for (var skin : Appearance.Skin.values())
                for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK})
                    for (int profile : new int[]{0, 1, 2, 3, 4}) {
                        ActualCleaningHostTest.select(app, locale, profile, skin, mode);
                        assertTrue(SharedPreferencesUtils.setAppUseTor(app, false));
                        final var owner = ActualCleaningCycle5HostTest.launch(app, ViewUtils.URL_TO_PROCESS, SOURCE);
                        try {
                            final var activity = owner.get();
                            ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                            final ViewGroup section = activity.findViewById(R.id.cleaning_browser_section);
                            final TextView action = activity.findViewById(R.id.action_open_link);
                            assertNotNull(section); assertNotNull(action);
                            assertTrue(section.isShown()); assertTrue(action.isShown());
                            assertEquals(activity.getString(R.string.appearance_open), action.getText().toString());
                            assertTrue(action.getContentDescription().toString().contains(activity.getString(R.string.cleaning_browser_title)));
                            assertEquals(activity.getString(R.string.design_route_label, activity.getString(R.string.archive_route_direct)),
                                    ((TextView) activity.findViewById(R.id.cleaning_browser_route)).getText().toString());
                            final float density = activity.getResources().getDisplayMetrics().density;
                            assertTrue(action.getHeight() >= 48 * density - 1);
                            inspectSection(section);
                            action.requestRectangleOnScreen(new Rect(0, 0, action.getWidth(), action.getHeight()), true);
                            final Rect visible = new Rect();
                            assertTrue("Browser action is scroll-reachable", action.getGlobalVisibleRect(visible));
                            assertTrue(visible.width() >= action.getWidth() - 1 && visible.height() >= action.getHeight() - 1);
                            for (int id : new int[]{R.id.action_preview, R.id.action_copy, R.id.action_share, R.id.action_save,
                                    R.id.original_edit, R.id.base_url, R.id.dynamicLayout}) assertNotNull(activity.findViewById(id));
                            assertNull("Opening the editor must dispatch nothing", shadowOf(activity).getNextStartedActivity());
                        } finally { owner.pause().stop().destroy(); }
                    }
    }

    @Test public void zorroBrowserChoiceCancelsWithoutDispatchAndPinsBothOrdinaryOverrides() {
        final Application app = ApplicationProvider.getApplicationContext();
        for (int profile : new int[]{0, 3}) for (boolean selectedTor : new boolean[]{false, true}) {
            ActualCleaningHostTest.select(app, "en", profile, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            final boolean globalTor = !selectedTor;
            assertTrue(SharedPreferencesUtils.setAppUseTor(app, globalTor));
            assertNull("Controlled host fixture must contain no external browser", ExternalBrowserUtils.createIntent(app, Uri.parse(EDITED)));
            final var owner = ActualCleaningCycle5HostTest.launch(app, ViewUtils.URL_TO_PROCESS, SOURCE);
            try {
                final var activity = owner.get();
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                ((EditText) activity.findViewById(R.id.base_url)).setText(EDITED);
                assertNull(shadowOf(activity).getNextStartedActivity());
                if (profile == 0) {
                    activity.findViewById(R.id.action_open_link).performClick();
                    var dialog = ShadowDialog.getLatestDialog();
                    assertEquals(activity.getString(R.string.cleaning_browser_title), ((TextView) dialog.findViewById(R.id.route_sheet_title)).getText().toString());
                    dialog.findViewById(selectedTor ? R.id.route_choice_tor : R.id.route_choice_direct).performClick();
                    dialog.findViewById(R.id.route_sheet_cancel).performClick();
                    assertNull("Cancelled Browser choice sends nothing", shadowOf(activity).getNextStartedActivity());
                    assertEquals(globalTor, SharedPreferencesUtils.isAppUseTor(app));
                    activity.findViewById(R.id.action_open_link).performClick();
                    dialog = ShadowDialog.getLatestDialog();
                    assertEquals("Cancelled choice is not remembered", globalTor, ((RadioButton) dialog.findViewById(R.id.route_choice_tor)).isChecked());
                    dialog.findViewById(selectedTor ? R.id.route_choice_tor : R.id.route_choice_direct).performClick();
                    dialog.findViewById(R.id.route_sheet_confirm).performClick();
                } else {
                    assertTrue(activity.findViewById(R.id.route_inline).isShown());
                    activity.findViewById(selectedTor ? R.id.route_toggle_tor : R.id.route_toggle_direct).performClick();
                    activity.findViewById(R.id.action_open_link).performClick();
                }
                final var visit = shadowOf(activity).getNextStartedActivity();
                assertNotNull(visit);
                assertEquals(new ComponentName(app, ExplicitVisitActivity.class), visit.getComponent());
                assertEquals(selectedTor, visit.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !selectedTor));
                assertEquals(EDITED, visit.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                assertEquals("Per-visit choice never writes the global default", globalTor, SharedPreferencesUtils.isAppUseTor(app));
                assertNull("One explicit action yields one entry", shadowOf(activity).getNextStartedActivity());
                activity.findViewById(R.id.action_preview).performClick();
                if (profile == 0) ShadowDialog.getLatestDialog().findViewById(R.id.route_sheet_confirm).performClick();
                final var preview = shadowOf(activity).getNextStartedActivity();
                assertEquals(new ComponentName(app, ExplicitVisitActivity.class), preview.getComponent());
                assertEquals(selectedTor, preview.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !selectedTor));
            } finally { owner.pause().stop().destroy(); }
        }
    }

    @Test public void currentEditedOutputAndDraftSurviveRecreationWithoutBrowserReplay() {
        final Application app = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (int profile : new int[]{0, 3}) {
            ActualCleaningHostTest.select(app, "en", profile, skin, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(app, false));
            assertNull("Controlled no-browser fixture", ExternalBrowserUtils.createIntent(app, Uri.parse(EDITED)));
            final var owner = ActualCleaningCycle5HostTest.launch(app, ViewUtils.URL_TO_PROCESS, SOURCE);
            try {
                var activity = owner.get();
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                ((EditText) activity.findViewById(R.id.base_url)).setText(EDITED);
                if (skin == Appearance.Skin.ZORRO && profile == 0) {
                    activity.findViewById(R.id.action_open_link).performClick();
                    final var pending = ShadowDialog.getLatestDialog();
                    pending.findViewById(R.id.route_choice_tor).performClick();
                    // Recreating an unconfirmed route choice must not turn it into a launch.
                    owner.recreate();
                    activity = owner.get();
                    ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                    assertNull(shadowOf(activity).getNextStartedActivity());
                    assertFalse(SharedPreferencesUtils.isAppUseTor(app));
                }
                assertEquals(EDITED, ((EditText) activity.findViewById(R.id.base_url)).getText().toString());
                activity.findViewById(R.id.action_open_link).performClick();
                if (skin == Appearance.Skin.ZORRO && profile == 0) {
                    final var dialog = ShadowDialog.getLatestDialog();
                    assertTrue(((RadioButton) dialog.findViewById(R.id.route_choice_direct)).isChecked());
                    dialog.findViewById(R.id.route_sheet_confirm).performClick();
                }
                final var intent = shadowOf(activity).getNextStartedActivity();
                assertNotNull(intent);
                assertEquals(new ComponentName(app, ExplicitVisitActivity.class), intent.getComponent());
                assertEquals(EDITED, intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                assertFalse(intent.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, true));
                owner.recreate();
                activity = owner.get();
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                assertNull("Completed Browser command never replays", shadowOf(activity).getNextStartedActivity());
                assertEquals(EDITED, ((EditText) activity.findViewById(R.id.base_url)).getText().toString());
                ((EditText) activity.findViewById(R.id.base_url)).setText("");
                activity.findViewById(R.id.action_open_link).performClick();
                assertNull("Empty output never dispatches", shadowOf(activity).getNextStartedActivity());
            } finally { owner.pause().stop().destroy(); }
        }
    }

    private static void inspectSection(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            final View child = group.getChildAt(i);
            assertTrue("Child stays inside Browser section", child.getLeft() >= 0 && child.getRight() <= group.getWidth());
            if (child instanceof TextView text) {
                assertNotNull(text.getLayout());
                for (int line = 0; line < text.getLayout().getLineCount(); line++) assertEquals(0, text.getLayout().getEllipsisCount(line));
                assertTrue(text.getHeight() >= text.getLayout().getHeight() + text.getCompoundPaddingTop() + text.getCompoundPaddingBottom());
            }
        }
    }
}
