package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import static org.junit.Assert.*;

/**
 * The viewer layouts keep every announcement the pre-reskin viewer made (cycle 1: the direct VPN check line had silently lost its
 * polite live region in both skins and the wide variants). Inflates the PRODUCTION layouts of both skins, phone and wide, and checks
 * the live regions, headings and selectable status text that WebActivity's owners write into. No WebView, route or network exists here.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerAccessibilityContractHostTest {
    /** Live regions of the pre-reskin {@code webview_activity.xml}: every one is still announced in both skins. */
    private static final int[] ANNOUNCED = {R.id.archive_links_status, R.id.debug_paused, R.id.native_forms_status, R.id.tor_javascript_notice,
            R.id.viewer_page_summary, R.id.viewer_route_reason, R.id.viewer_route_summary, R.id.viewer_vpn_compact};

    @Test public void everyBaselineAnnouncementSurvivesInBothSkinsPhoneAndWide() {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        int checked = 0;
        for (String qualifiers : new String[]{"en-w411dp-h891dp-port-notnight-xhdpi", "en-w900dp-h600dp-land-notnight-xhdpi"}) {
            RuntimeEnvironment.setQualifiers(qualifiers);
            for (var skin : Appearance.Skin.values()) {
                final var selected = Appearance.defaults().select(skin);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
                controller.setup();
                try {
                    final AppearanceActivity host = controller.get();
                    final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                    for (int id : ANNOUNCED) {
                        final View view = root.findViewById(id);
                        assertNotNull(qualifiers + " " + skin + ": view " + host.getResources().getResourceEntryName(id), view);
                        assertEquals(qualifiers + " " + skin + ": " + host.getResources().getResourceEntryName(id) + " is a polite live region",
                                View.ACCESSIBILITY_LIVE_REGION_POLITE, view.getAccessibilityLiveRegion());
                        checked++;
                    }
                } finally { controller.pause().stop().destroy(); }
            }
        }
        assertEquals(2 * 2 * ANNOUNCED.length, checked);
    }

    /** A loaded snapshot keeps its replacement action outside the page; the empty entry remains intact. */
    @Test public void importEntryShowsItsIllustrationOnlyAsTheEntrySceneAndKeepsItsCommand() {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
            controller.setup();
            try {
                final AppearanceActivity host = controller.get();
                final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                final View deco = root.findViewById(R.id.archive_import_deco), intro = root.findViewById(R.id.archive_import_intro);
                assertNotNull(skin + ": the entry illustration", deco);
                assertNotNull(skin + ": the entry instruction", intro);
                root.findViewById(R.id.activity_web_view).setVisibility(View.GONE);
                ViewerPresentation.showImportMode(root);
                ViewerPresentation.arrangeImportEntry(root, ViewerPresentation.plan(false, false, false));
                assertEquals(skin + ": the empty pane shows the illustration", View.VISIBLE, deco.getVisibility());
                assertEquals(skin + ": the empty pane shows the instruction", View.VISIBLE, intro.getVisibility());
                assertEquals(View.VISIBLE, root.findViewById(R.id.open_archive).getVisibility());
                assertEquals(View.GONE, root.findViewById(R.id.add_address).getVisibility());
                root.findViewById(R.id.activity_web_view).setVisibility(View.VISIBLE);
                ViewerPresentation.arrangeImportEntry(root, ViewerPresentation.plan(true, false, false));
                assertEquals(skin + ": the page is not covered by the import entry", View.GONE, root.findViewById(R.id.open_archive).getVisibility());
                assertEquals(skin + ": the replacement action is in the dock", View.VISIBLE, root.findViewById(R.id.add_address).getVisibility());
                assertEquals(host.getString(R.string.archive_choose_file), String.valueOf(root.findViewById(R.id.add_address).getContentDescription()));
                assertEquals(host.getString(R.string.onion_route_open), ((android.widget.TextView) root.findViewById(R.id.add_address_label)).getText().toString());
                assertEquals(View.VISIBLE, root.findViewById(R.id.archive_snapshot_details).getVisibility());
                if (skin == Appearance.Skin.CLEAR) {
                    assertEquals(View.VISIBLE, root.findViewById(R.id.archive_snapshot_brief).getVisibility());
                    assertEquals(host.getString(R.string.archive_snapshot_brief), ((android.widget.TextView) root.findViewById(R.id.archive_snapshot_brief)).getText().toString());
                }
                assertEquals(View.GONE, root.findViewById(R.id.archive_snapshot_notice).getVisibility());
                assertEquals(View.GONE, root.findViewById(R.id.archive_links_status).getVisibility());
                assertEquals(host.getString(R.string.archive_links), String.valueOf(root.findViewById(R.id.archive_links).getContentDescription()));
                root.findViewById(R.id.activity_web_view).setVisibility(View.GONE);
                ViewerPresentation.arrangeImportEntry(root, ViewerPresentation.plan(false, false, false));
                assertEquals(View.VISIBLE, root.findViewById(R.id.open_archive).getVisibility());
                assertEquals(View.GONE, root.findViewById(R.id.add_address).getVisibility());
                assertEquals(View.GONE, root.findViewById(R.id.archive_snapshot_details).getVisibility());
                if (skin == Appearance.Skin.CLEAR) assertEquals(View.GONE, root.findViewById(R.id.archive_snapshot_brief).getVisibility());
                assertEquals(View.VISIBLE, root.findViewById(R.id.archive_snapshot_notice).getVisibility());
                assertEquals(View.VISIBLE, root.findViewById(R.id.archive_links_status).getVisibility());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** The address path shown under Clear's host is exactly the text after the host, never rewritten (odd forms included). */
    @Test public void displayPathIsTheExactTextAfterTheHost() {
        assertEquals("/a/b?x=1#f", ViewerPresentation.displayPath("https://example.invalid/a/b?x=1#f"));
        assertEquals("?x=1", ViewerPresentation.displayPath("https://example.invalid?x=1"));
        assertEquals("#frag", ViewerPresentation.displayPath("https://example.invalid#frag"));
        assertEquals("", ViewerPresentation.displayPath("https://example.invalid"));
        assertEquals("/p?q=https://other.invalid/z", ViewerPresentation.displayPath("https://user@example.invalid:8443/p?q=https://other.invalid/z"));
        assertEquals("/", ViewerPresentation.displayPath("http://[2001:db8::1]/"));
        assertEquals("", ViewerPresentation.displayPath("synthetic-snapshot.mht"));
        assertEquals("", ViewerPresentation.displayPath(""));
    }

    /**
     * The ids the cycle-2 presentation adds exist in the right skins, and the presenters' view-only state machines behave: the inline prompt
     * and Clear's command bar exclude each other, the import header claims nothing before a snapshot, the recovery panel follows its rules.
     */
    @Test public void headerPromptAndImportPresentersKeepTheirContracts() {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
            controller.setup();
            try {
                final AppearanceActivity host = controller.get();
                final boolean clear = skin == Appearance.Skin.CLEAR;
                final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                host.setContentView(root);
                for (int id : new int[] {R.id.viewer_url_chevron, R.id.debug_prompt_panel, R.id.debug_prompt_title, R.id.debug_prompt_message, R.id.debug_prompt_keep,
                        R.id.console_log_empty, R.id.action_step, R.id.action_drop, R.id.action_run, R.id.archive_import_deco})
                    assertNotNull(skin + ": " + host.getResources().getResourceEntryName(id), root.findViewById(id));
                for (int id : new int[] {R.id.viewer_url_path, R.id.inspector_command_bar, R.id.debug_prompt_step, R.id.debug_prompt_drop,
                        R.id.debug_prompt_run, R.id.archive_import_note_row})
                    assertEquals(skin + ": " + host.getResources().getResourceEntryName(id) + " exists in Clear only", clear, root.findViewById(id) != null);
                // Cycle 4: Reload is an entry in BOTH skins' debugger group (Clear's pinned bar, E's group); each is the existing Reload command's entry.
                assertNotNull(skin + ": action_reload_command", root.findViewById(R.id.action_reload_command));
                assertNotNull(skin + ": the dock's Reload remains the command owner", root.findViewById(R.id.action_reload));
                assertEquals(skin + ": the Inspector subtitle exists exactly in E", !clear, root.findViewById(R.id.viewer_details_subtitle) != null);
                ViewerPresentation.showRequestCount(root, 1, R.string.viewer_route_name_direct);
                if (!clear) assertEquals(skin + ": the subtitle names the actual route and the plural count",
                        host.getString(R.string.viewer_route_name_direct) + " · " + host.getResources().getQuantityString(R.plurals.viewer_requests_count, 1, 1),
                        ((android.widget.TextView) root.findViewById(R.id.viewer_details_subtitle)).getText().toString());
                // The console preview says it is empty until a row exists.
                assertEquals(View.VISIBLE, root.findViewById(R.id.console_log_empty).getVisibility());
                ViewerPresentation.syncConsoleEmpty(root, 2);
                assertEquals(View.GONE, root.findViewById(R.id.console_log_empty).getVisibility());
                ViewerPresentation.syncConsoleEmpty(root, 0);
                assertEquals(View.VISIBLE, root.findViewById(R.id.console_log_empty).getVisibility());
                // No Debugger section in view: the question stays a dialog (never lost).
                assertFalse(skin + ": a closed Inspect pane offers no inline slot", ViewerPresentation.inlinePromptVisible(root));
                root.findViewById(R.id.viewer_details_sheet).setVisibility(View.VISIBLE);
                root.findViewById(R.id.advanced_layout).setVisibility(View.VISIBLE);
                final int w = Math.round(411 * host.getResources().getDisplayMetrics().density), h = Math.round(891 * host.getResources().getDisplayMetrics().density);
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                root.layout(0, 0, w, h);
                assertTrue(skin + ": the open Debugger section offers the inline slot", ViewerPresentation.inlinePromptVisible(root));
                ViewerPresentation.syncInspectorBar(root);
                if (clear) assertEquals("the command bar is drawn while the Debugger is open", View.VISIBLE, root.findViewById(R.id.inspector_command_bar).getVisibility());
                ViewerPresentation.showInlinePrompt(root, "synthetic pause");
                assertTrue(ViewerPresentation.inlinePromptShown(root));
                assertEquals("synthetic pause", String.valueOf(((android.widget.TextView) root.findViewById(R.id.debug_prompt_message)).getText()));
                if (clear) assertEquals("no action appears twice: the bar is hidden while the prompt asks", View.GONE, root.findViewById(R.id.inspector_command_bar).getVisibility());
                ViewerPresentation.hideInlinePrompt(root);
                assertFalse(ViewerPresentation.inlinePromptShown(root));
                if (clear) assertEquals("the bar returns when the prompt is answered", View.VISIBLE, root.findViewById(R.id.inspector_command_bar).getVisibility());
                // The import header claims nothing before a snapshot exists and everything the Activity composes after.
                final String shortTitle = host.getString(R.string.archive_import_title_short), fullTitle = host.getString(R.string.archive_import_title);
                ViewerPresentation.bindHeader(root);
                ViewerPresentation.showImportMode(root);
                ViewerPresentation.showArchiveHeader(root, null, null);
                assertEquals(clear ? fullTitle : shortTitle, String.valueOf(((android.widget.TextView) root.findViewById(R.id.viewer_host_title)).getText()));
                assertEquals(View.GONE, root.findViewById(R.id.label).getVisibility());
                assertEquals(View.GONE, root.findViewById(R.id.archive_source_category).getVisibility());
                assertEquals(0, ((android.widget.TextView) root.findViewById(R.id.web_url)).length());
                assertEquals(View.GONE, root.findViewById(R.id.add_address).getVisibility());
                ViewerPresentation.showArchiveHeader(root, "Offline snapshot\nSource: Web", "synthetic.mht");
                assertEquals("the file name is the title (its display carries only the break markers)", "synthetic.mht",
                        String.valueOf(((android.widget.TextView) root.findViewById(R.id.viewer_host_title)).getText()).replace("\u200B", "").replace("\u2060", ""));
                assertEquals(host.getString(R.string.viewer_saved_page), String.valueOf(((android.widget.TextView) root.findViewById(R.id.label)).getText()));
                assertEquals(View.VISIBLE, root.findViewById(R.id.archive_source_category).getVisibility());
                ViewerPresentation.showArchiveRecovery(root, true, false, true);
                assertEquals(View.VISIBLE, root.findViewById(R.id.archive_recovery_panel).getVisibility());
                assertEquals(View.GONE, root.findViewById(R.id.archive_display_snapshot).getVisibility());
                assertEquals(View.VISIBLE, root.findViewById(R.id.archive_pending_cancel).getVisibility());
                assertEquals(View.GONE, root.findViewById(R.id.archive_import_again).getVisibility());
            } finally { controller.pause().stop().destroy(); }
        }
    }
}
