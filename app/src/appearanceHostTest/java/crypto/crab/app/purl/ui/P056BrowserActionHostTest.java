package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ComponentName;
import android.graphics.Rect;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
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
                            assertEquals(activity.getString(R.string.clean_browser), action.getText().toString());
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

    @Test public void zorroOpeningInfoCancelsWithoutDispatchAndCommandsPinTheirOwnRoutes() {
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
                assertTrue(activity.findViewById(R.id.clean_open_help).performClick());
                final var info = ShadowDialog.getLatestDialog();
                assertTrue(info.isShowing()); info.cancel();
                assertNull("Cancelled Opening Info grants no launch", shadowOf(activity).getNextStartedActivity());
                assertEquals(globalTor, SharedPreferencesUtils.isAppUseTor(app));
                assertTrue(activity.findViewById(selectedTor ? R.id.clean_open_tor : R.id.action_preview).performClick());
                final var visit = shadowOf(activity).getNextStartedActivity();
                assertNotNull(visit);
                assertEquals(new ComponentName(app, ExplicitVisitActivity.class), visit.getComponent());
                assertEquals(selectedTor, visit.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !selectedTor));
                assertEquals(EDITED, visit.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                assertEquals("Per-visit choice never writes the global default", globalTor, SharedPreferencesUtils.isAppUseTor(app));
                assertNull("One explicit action yields one entry", shadowOf(activity).getNextStartedActivity());
                // Browser is explicitly external; no handler retains the approved Direct in-app fallback.
                assertTrue(activity.findViewById(R.id.action_open_link).performClick());
                final var browser = shadowOf(activity).getNextStartedActivity();
                assertEquals(new ComponentName(app, ExplicitVisitActivity.class), browser.getComponent());
                assertFalse(browser.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, true));
                assertEquals(EDITED, browser.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                assertEquals(globalTor, SharedPreferencesUtils.isAppUseTor(app));
                assertTrue(activity.findViewById(R.id.action_preview).performClick());
                final var preview = shadowOf(activity).getNextStartedActivity();
                assertEquals(new ComponentName(app, ExplicitVisitActivity.class), preview.getComponent());
                assertFalse("Web does not remember the preceding Tor command", preview.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, true));
                assertEquals(EDITED, preview.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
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
                assertTrue(activity.findViewById(R.id.clean_open_help).performClick());
                assertTrue(ShadowDialog.getLatestDialog().isShowing());
                // Recreating a pending explanatory dialog grants no launch or route choice.
                owner.recreate();
                activity = owner.get();
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                assertNull(shadowOf(activity).getNextStartedActivity());
                assertFalse(SharedPreferencesUtils.isAppUseTor(app));
                assertEquals(EDITED, ((EditText) activity.findViewById(R.id.base_url)).getText().toString());
                activity.findViewById(R.id.action_open_link).performClick();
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
            if (child.getVisibility() == View.GONE) continue;
            assertTrue("Child stays inside Browser section", child.getLeft() >= 0 && child.getRight() <= group.getWidth());
            if (child instanceof TextView text) {
                assertNotNull(text.getLayout());
                for (int line = 0; line < text.getLayout().getLineCount(); line++) assertEquals(0, text.getLayout().getEllipsisCount(line));
                assertTrue(text.getHeight() >= text.getLayout().getHeight() + text.getCompoundPaddingTop() + text.getCompoundPaddingBottom());
            }
        }
    }
}
