package crypto.crab.app.purl.ui;

import android.app.Application;
import android.graphics.Rect;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.NymVisitActivity;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ExternalBrowserUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Actual Visit group geometry and local dispatch for the four explicit Cleaning actions. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningOpenSectionHostTest {
    private static final String URL = "https://example.org/needle/path?raw=%2f&flag#fragment";
    private static final int[] ACTIONS = {R.id.action_preview, R.id.clean_open_tor, R.id.clean_open_nym, R.id.action_open_link};
    private static final int[] LABELS = {R.string.clean_route_web, R.string.archive_route_tor, R.string.nym_route_name, R.string.clean_browser};

    @Test public void english() { layouts("en"); }
    @Test public void czech() { layouts("cs"); }
    @Test public void spanish() { layouts("es"); }
    @Test public void russian() { layouts("ru"); }

    private static void layouts(String locale) {
        final Application app = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (int profile : new int[]{0, 3, 5}) for (int scale : new int[]{100, 200}) {
            ActualCleaningHostTest.select(app, locale, profile, skin, Appearance.Mode.LIGHT);
            RuntimeEnvironment.setFontScale(scale / 100f);
            final var owner = ActualCleaningCycle5HostTest.launch(app, ViewUtils.URL_TO_PROCESS, "https://example.org/?utm_source=fixture");
            try {
                final PurlActivity activity = owner.get();
                activity.<TextView>findViewById(R.id.base_url).setText(URL);
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                final String cell = skin + " " + locale + " profile " + profile + " text " + scale;
                assertVisitGroup(activity, cell);
                assertNull(cell, shadowOf(activity).getNextStartedActivity());
                assertNull("No-browser fixture exercises the Direct fallback", ExternalBrowserUtils.createIntent(activity, Uri.parse(URL)));
                for (boolean savedTor : new boolean[]{false, true}) {
                    assertTrue(SharedPreferencesUtils.setAppUseTor(app, savedTor));
                    for (int id : ACTIONS) {
                        assertTrue(cell, activity.findViewById(id).performClick());
                        final var launched = shadowOf(activity).getNextStartedActivity();
                        assertNotNull(cell, launched);
                        assertEquals(cell, URL, launched.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                        if (id == R.id.clean_open_nym) {
                            assertEquals(cell, NymVisitActivity.class.getName(), launched.getComponent().getClassName());
                        } else {
                            assertEquals(cell, ExplicitVisitActivity.class.getName(), launched.getComponent().getClassName());
                            assertTrue(cell, launched.hasExtra(ExplicitVisitActivity.WITH_TOR));
                            assertEquals(cell, id == R.id.clean_open_tor, launched.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, false));
                        }
                        assertEquals(cell, savedTor, SharedPreferencesUtils.isAppUseTor(app));
                        assertNull(cell, shadowOf(activity).getNextStartedActivity());
                    }
                }
            } finally {
                owner.pause().stop().destroy();
            }
        }
    }

    private static void assertVisitGroup(PurlActivity activity, String cell) {
        final ViewGroup section = activity.findViewById(R.id.cleaning_browser_section);
        final ViewGroup group = activity.findViewById(R.id.cleaning_open_actions_flow);
        final int target = Math.round(48 * activity.getResources().getDisplayMetrics().density);
        assertTrue(cell, section.isShown());
        assertEquals(cell, ACTIONS.length, group.getChildCount());
        Rect prior = null;
        for (int index = 0; index < ACTIONS.length; index++) {
            final TextView action = activity.findViewById(ACTIONS[index]);
            final String label = activity.getString(LABELS[index]);
            assertSame(cell, action, group.getChildAt(index));
            assertTrue(cell, action.isShown() && action.isEnabled());
            assertTrue(cell, action.getWidth() >= target && action.getHeight() >= target);
            assertEquals(cell, label, action.getText().toString());
            assertEquals(cell, label, action.getContentDescription().toString());
            final var text = action.getLayout();
            assertNotNull(cell, text);
            assertEquals(cell, 1, text.getLineCount());
            assertEquals(cell, 0, text.getEllipsisCount(0));
            assertEquals(cell, label.length(), text.getLineEnd(0));
            assertTrue(cell, text.getLineMax(0) <= text.getWidth() + 1);
            final Rect bounds = new Rect(0, 0, action.getWidth(), action.getHeight());
            section.offsetDescendantRectToMyCoords(action, bounds);
            assertTrue(cell + " action contained by Visit", new Rect(0, 0, section.getWidth(), section.getHeight()).contains(bounds));
            if (prior != null) {
                assertTrue(cell + " reading order", bounds.top >= prior.bottom || bounds.top == prior.top && bounds.left >= prior.right);
            }
            prior = bounds;
        }
    }
}
