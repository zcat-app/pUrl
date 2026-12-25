package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.xml.parsers.DocumentBuilderFactory;
import crypto.crab.app.purl.tor.TorController;

public class ViewerNetworkDisplayTest {
    @Test public void bothLoadCommandsUseRefreshInEveryViewerLayout() throws Exception {
        final Path app = Files.isDirectory(Path.of("app/src/main/res")) ? Path.of("app") : Path.of(".");
        final var parser = DocumentBuilderFactory.newInstance().newDocumentBuilder();
        try (var layouts = Files.newDirectoryStream(app.resolve("src/main/res"), "layout*")) {
            for (var layout : layouts) {
                for (String skin : new String[]{"b", "e"}) {
                    final var file = layout.resolve(skin.equals("e") ? "e_webview_activity.xml" : "webview_activity.xml");
                    if (!Files.exists(file) && !layout.endsWith("layout")) continue;
                    final var views = parser.parse(file.toFile()).getElementsByTagName("*");
                    for (String id : new String[]{"tor_load_page", "action_reload", "action_reload_command"}) {
                        int found = 0;
                        for (int i = 0; i < views.getLength(); i++) {
                            final var view = (org.w3c.dom.Element) views.item(i);
                            if (!("@+id/" + id).equals(view.getAttribute("android:id"))) continue;
                            final String icon = id.equals("action_reload")
                                    ? ((org.w3c.dom.Element) view.getElementsByTagName("ImageView").item(0)).getAttribute("android:src")
                                    : view.getAttribute("app:icon");
                            assertEquals(file + " " + id, "@drawable/" + skin + "_ic_refresh", icon);
                            found++;
                        }
                        assertEquals(file + " " + id, 1, found);
                    }
                }
            }
        }
    }

    @Test public void torEngineReadyCannotStandInForCurrentViewerLeaseAndTransport() {
        assertEquals(ViewerNetworkDisplay.Stage.PREPARING, stage(true, true, false, true, false));
        assertEquals(ViewerNetworkDisplay.Stage.CONNECTING, stage(true, true, true, false, false));
        assertEquals(ViewerNetworkDisplay.Stage.READY, stage(true, true, true, true, false));
        assertEquals(ViewerNetworkDisplay.Stage.BLOCKED, stage(true, true, true, true, true));
        assertEquals(ViewerNetworkDisplay.Stage.CONNECTING, stage(true, false, false, false, false));
    }

    @Test public void directAdmissionNeverBecomesRoutinePreparingReadyOrEndingStage() {
        for (final var availability : NativeFormProxyCoordinator.Availability.values()) {
            final var result = ViewerNetworkDisplay.stage(false, TorController.State.STARTING, false, false, false, availability);
            assertEquals(availability == NativeFormProxyCoordinator.Availability.QUARANTINED
                    || availability == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                    ? ViewerNetworkDisplay.Stage.BLOCKED : ViewerNetworkDisplay.Stage.DIRECT, result);
        }
        assertEquals(ViewerNetworkDisplay.Stage.BLOCKED, stage(false, false, false, false, true));
    }

    @Test public void retirementAndAmbiguousRetirementAreDistinctEvenWhenEngineReady() {
        for (final var availability : new NativeFormProxyCoordinator.Availability[]{
                NativeFormProxyCoordinator.Availability.CLEARING, NativeFormProxyCoordinator.Availability.RETIRING})
            assertEquals(ViewerNetworkDisplay.Stage.RETIRING,
                    ViewerNetworkDisplay.stage(true, TorController.State.READY, false, true, false, availability));
        for (final var availability : new NativeFormProxyCoordinator.Availability[]{
                NativeFormProxyCoordinator.Availability.QUARANTINED, NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED})
            assertEquals(ViewerNetworkDisplay.Stage.BLOCKED,
                    ViewerNetworkDisplay.stage(true, TorController.State.READY, false, true, false, availability));
        assertEquals(ViewerNetworkDisplay.Stage.BLOCKED,
                ViewerNetworkDisplay.stage(true, TorController.State.FAILED, true, true, false, NativeFormProxyCoordinator.Availability.READY));
    }

    @Test public void i2pEngineReadinessCannotGreenAViewerWithoutItsOwnLease() {
        assertEquals(ViewerNetworkDisplay.Stage.CONNECTING, i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State.CONNECTING, false, false));
        assertEquals(ViewerNetworkDisplay.Stage.PREPARING, i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State.PREPARING_VIEWER, false, false));
        assertEquals(ViewerNetworkDisplay.Stage.READY, i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State.PREPARING_VIEWER, true, false));
        assertEquals(ViewerNetworkDisplay.Stage.BLOCKED, i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State.PREPARING_VIEWER, true, true));
    }

    @Test public void i2pStopAmbiguityAndVerifiedOffOverrideStaleRendererReadiness() {
        for (boolean staleLease : new boolean[]{false, true}) {
            assertEquals(ViewerNetworkDisplay.Stage.RETIRING, i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State.STOPPING, staleLease, false));
            assertEquals(ViewerNetworkDisplay.Stage.RECOVERY_BLOCKED, i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State.BLOCKED, staleLease, false));
            assertEquals(ViewerNetworkDisplay.Stage.OFF, i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State.OFF, staleLease, false));
            assertEquals(ViewerNetworkDisplay.Stage.NOT_STARTED, i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State.UNSTARTED, staleLease, false));
        }
        assertEquals(ViewerNetworkDisplay.Stage.BLOCKED, i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State.UNSTARTED, false, true));
    }

    @Test public void followingALinkKeepsAnAlreadyCollapsedViewerFoldedOnlyOnAnAvailableRoute() {
        for (final var stage : ViewerNetworkDisplay.Stage.values()) {
            final boolean available = stage == ViewerNetworkDisplay.Stage.READY || stage == ViewerNetworkDisplay.Stage.DIRECT;
            assertEquals(available, LoadedViewerNotices.staysCollapsedWhileNavigating(
                    true, true, ViewerPageState.Outcome.LOADING, stage));
            // A first Load (not yet collapsed), a hidden page, a failure or a finished/unloaded page never use this path.
            assertFalse(LoadedViewerNotices.staysCollapsedWhileNavigating(false, true, ViewerPageState.Outcome.LOADING, stage));
            assertFalse(LoadedViewerNotices.staysCollapsedWhileNavigating(true, false, ViewerPageState.Outcome.LOADING, stage));
            assertFalse(LoadedViewerNotices.staysCollapsedWhileNavigating(true, true, ViewerPageState.Outcome.FAILED, stage));
            assertFalse(LoadedViewerNotices.staysCollapsedWhileNavigating(true, true, ViewerPageState.Outcome.NOT_LOADED, stage));
        }
    }

    @Test public void diagnosticsYieldSpaceOnlyToAVisibleLoadedPageOnAnAvailableRoute() {
        for (final var stage : ViewerNetworkDisplay.Stage.values()) {
            final boolean available = stage == ViewerNetworkDisplay.Stage.READY || stage == ViewerNetworkDisplay.Stage.DIRECT;
            assertEquals(available, LoadedViewerNotices.canCollapse(true, ViewerPageState.Outcome.LOADED, stage));
            assertFalse(LoadedViewerNotices.canCollapse(false, ViewerPageState.Outcome.LOADED, stage));
            assertFalse(LoadedViewerNotices.canCollapse(true, ViewerPageState.Outcome.LOADING, stage));
            assertFalse(LoadedViewerNotices.canCollapse(true, ViewerPageState.Outcome.FAILED, stage));
            assertFalse(LoadedViewerNotices.canCollapse(true, ViewerPageState.Outcome.NOT_LOADED, stage));
        }
    }

    private ViewerNetworkDisplay.Stage i2p(crypto.crab.app.purl.i2p.I2pVisitDisplay.State state,
                                           boolean lease, boolean refused) {
        return ViewerNetworkDisplay.i2pStage(state, lease, refused);
    }

    private ViewerNetworkDisplay.Stage stage(boolean tor, boolean ready, boolean lease, boolean transport, boolean failure) {
        return ViewerNetworkDisplay.stage(tor, ready ? TorController.State.READY : TorController.State.STARTING,
                lease, transport, failure, NativeFormProxyCoordinator.Availability.READY);
    }
}
