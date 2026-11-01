package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.graphics.Rect;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;

/** Measures the loaded snapshot, which is distinct from empty and recovery scenes. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class SnapshotLayoutHostTest {
    @Test public void loadedSnapshotKeepsPageAndActionsReachableAtPhoneCompactAndWideSizes() {
        Application app = ApplicationProvider.getApplicationContext();
        for (String language : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(app, language));
            for (int[] profile : new int[][]{{432, 879}, {320, 480}, {900, 600}}) {
                RuntimeEnvironment.setQualifiers(language + "-w" + profile[0] + "dp-h" + profile[1] + "dp-"
                        + (profile[0] > profile[1] ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(2f);
                for (Appearance.Skin skin : Appearance.Skin.values()) for (Appearance.Mode mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    assertTrue(SharedPreferencesUtils.updateAppearance(app, a -> a.select(skin).mode(mode)));
                    var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(app, VisitActivity.class)).setup();
                    try {
                        AppearanceActivity host = controller.get();
                        View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                        host.setContentView(root);
                        for (int id : new int[]{R.id.tor_privacy_notice, R.id.tor_connection_panel, R.id.tor_javascript_panel,
                                R.id.redirect_cookie_notice, R.id.request_body_failure_notice, R.id.native_forms_notice,
                                R.id.request_body_inspection_notice, R.id.viewer_route_reason, R.id.viewer_details_sheet,
                                R.id.advanced_layout, R.id.viewer_network_details, R.id.tor_retry, R.id.tor_load_page,
                                R.id.viewer_cancel_loading, R.id.archive_recovery_panel, R.id.i2p_controls_container, R.id.status_row})
                            root.findViewById(id).setVisibility(View.GONE);
                        root.findViewById(R.id.archive_panel).setVisibility(View.VISIBLE);
                        // Robolectric's uninitialized WebView measures 0x0 here. The presenter only
                        // consumes View visibility; a same-params placeholder measures the page pane.
                        View web = root.findViewById(R.id.activity_web_view);
                        android.view.ViewGroup owner = (android.view.ViewGroup) web.getParent();
                        int index = owner.indexOfChild(web);
                        android.view.ViewGroup.LayoutParams params = web.getLayoutParams();
                        owner.removeView(web);
                        View pagePlaceholder = new View(host);
                        pagePlaceholder.setId(R.id.activity_web_view);
                        owner.addView(pagePlaceholder, index, params);
                        ViewerPresentation.arrangeTaskBar(root, 2f);
                        ViewerPresentation.showImportMode(root);
                        ViewerPresentation.showArchiveHeader(root, host.getString(R.string.destination_offline_snapshot) + "\n"
                                + crypto.crab.app.purl.utils.DestinationLabels.savedSource(host, crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID), "synthetic.html");
                        ViewerPresentation.showArchiveRecovery(root, false, true, false);
                        ViewerPresentation.apply(root, ViewerPresentation.plan(true, false, false));
                        float density = host.getResources().getDisplayMetrics().density;
                        int width = Math.round(profile[0] * density), height = Math.round(profile[1] * density);
                        for (int n = 0; n < 3; n++) {
                            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
                            root.layout(0, 0, width, height);
                            ViewerPresentation.apply(root, ViewerPresentation.plan(true, false, false));
                        }
                        String cell = language + " " + skin + " " + mode + " " + profile[0] + "x" + profile[1];
                        assertEquals(cell, View.GONE, root.findViewById(R.id.open_archive).getVisibility());
                        View page = root.findViewById(R.id.activity_web_view);
                        assertTrue(cell + " page has visible room: page=" + page.getWidth() + "x" + page.getHeight()
                                + " stage=" + root.findViewById(R.id.viewer_stage).getHeight()
                                + " notices=" + root.findViewById(R.id.viewer_notices).getHeight()
                                + " body=" + root.findViewById(R.id.viewer_body).getWidth() + "x" + root.findViewById(R.id.viewer_body).getHeight()
                                + " pane=" + root.findViewById(R.id.viewer_page_pane).getWidth() + "x" + root.findViewById(R.id.viewer_page_pane).getHeight()
                                + " paneVisibility=" + root.findViewById(R.id.viewer_page_pane).getVisibility(), page.getWidth() > 0 && page.getHeight() > 0);
                        View open = root.findViewById(R.id.add_address);
                        assertTrue(cell + " replacement action visible", open.isShown());
                        assertTrue(cell + " replacement target >=48dp", open.getHeight() >= Math.round(48 * density));
                        assertEquals(cell, host.getString(R.string.archive_choose_file), String.valueOf(open.getContentDescription()));
                        if (ViewerPresentation.dense(host)) {
                            assertNotNull(cell + " compact tooltip", open.getTooltipText());
                            assertEquals(cell + " tooltip", host.getString(R.string.archive_choose_file), open.getTooltipText().toString());
                        }
                        com.google.android.material.button.MaterialButton links = root.findViewById(R.id.archive_links);
                        links.setEnabled(true);
                        links.setIconResource(R.drawable.b_ic_link);
                        ViewerPresentation.arrangeImportEntry(root, ViewerPresentation.plan(true, false, false));
                        assertNull(cell + " replacement cannot restore a Links icon", links.getIcon());
                        if (skin == Appearance.Skin.CLEAR) {
                            TextView brief = root.findViewById(R.id.archive_snapshot_brief);
                            assertEquals(cell, View.VISIBLE, brief.getVisibility());
                            assertEquals(cell, host.getString(R.string.archive_snapshot_brief), brief.getText().toString());
                        }
                        ScrollView notices = root.findViewById(R.id.viewer_notices);
                        for (int id : new int[]{R.id.archive_snapshot_details, R.id.archive_links}) {
                            View action = root.findViewById(id);
                            assertTrue(cell + " action exists and is visible", action.isShown());
                            // Robolectric does not provide a real phone window for global visible
                            // rectangles. Measure against the laid-out scroller's actual content.
                            Rect visible = new Rect();
                            action.getDrawingRect(visible);
                            notices.offsetDescendantRectToMyCoords(action, visible);
                            int maxScroll = Math.max(0, notices.getChildAt(0).getHeight() - notices.getHeight());
                            assertTrue(cell + " " + host.getResources().getResourceEntryName(id)
                                    + " action fits and is reachable in the notice scroller; bounds=" + visible
                                    + " viewport=" + notices.getHeight() + " maxScroll=" + maxScroll,
                                    visible.height() <= notices.getHeight() && visible.top >= 0 && visible.bottom <= maxScroll + notices.getHeight());
                            assertTrue(cell + " action target >=48dp", action.getHeight() >= Math.round(48 * density));
                            assertTrue(cell + " label remains present", ((TextView) action).length() > 0);
                        }
                        assertTrue(cell + " notice viewport exists", notices.getHeight() > 0);
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
    }
}
