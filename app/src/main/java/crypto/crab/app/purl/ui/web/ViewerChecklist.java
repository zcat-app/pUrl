package crypto.crab.app.purl.ui.web;

import java.util.ArrayList;
import java.util.List;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorController;

/**
 * Pure projection of observations the viewer and I2P screens already read into an ordered, honest check list. It reads no
 * controller, requests nothing and grants no readiness: every row restates one existing observation, and a step that was
 * never reached is shown as not reached rather than guessed.
 */
public final class ViewerChecklist {
    public enum Mark { DONE, PENDING, FAILED, NONE }
    public record Row(Mark mark, int label) { }

    private ViewerChecklist() { }

    /**
     * Tor viewer: engine state, verified current transport, this viewer's matching route (with any observed route failure),
     * then the page outcome. Mirrors the inputs of {@code ViewerNetworkDisplay.stage}.
     */
    public static List<Row> tor(TorController.State engine, boolean transportVerified, boolean routeMatching,
                                boolean routeFailed, ViewerPageState.Outcome page) {
        final boolean down = engine == TorController.State.FAILED;
        final List<Row> rows = new ArrayList<>();
        rows.add(down ? new Row(Mark.FAILED, R.string.checklist_tor_service_failed)
                : engine == TorController.State.STARTING ? new Row(Mark.PENDING, R.string.checklist_tor_service_starting)
                : new Row(Mark.DONE, R.string.checklist_tor_service_ready));
        rows.add(down ? new Row(Mark.NONE, R.string.checklist_transport_skipped)
                : transportVerified ? new Row(Mark.DONE, R.string.checklist_transport_ready)
                : new Row(Mark.PENDING, R.string.checklist_transport_waiting));
        rows.add(routeMatching ? new Row(Mark.DONE, R.string.checklist_route_ready)
                : routeFailed ? new Row(Mark.FAILED, R.string.checklist_route_failed)
                : down || !transportVerified ? new Row(Mark.NONE, R.string.checklist_route_skipped)
                : new Row(Mark.PENDING, R.string.checklist_route_waiting));
        rows.add(page == null ? new Row(Mark.NONE, R.string.viewer_page_not_loaded) : switch (page) {
            case LOADED -> new Row(Mark.DONE, R.string.viewer_page_loaded);
            case LOADING -> new Row(Mark.PENDING, R.string.viewer_page_loading);
            case FAILED -> new Row(Mark.FAILED, R.string.viewer_page_failed);
            default -> new Row(Mark.NONE, R.string.viewer_page_not_loaded);
        });
        return rows;
    }

    private static final int[] I2P_LABELS = {R.string.checklist_i2p_worker, R.string.checklist_i2p_router,
            R.string.checklist_i2p_names, R.string.checklist_i2p_bootstrap, R.string.checklist_i2p_client, R.string.checklist_i2p_tunnels};

    /** {@code step}: index of the observed current step (0..5), 6 when the engine reports its route ready, -1 when unknown. */
    public static List<Row> i2p(int step) {
        if (step < 0) return null;
        final List<Row> rows = new ArrayList<>();
        for (int i = 0; i < I2P_LABELS.length; i++)
            rows.add(new Row(i < step ? Mark.DONE : i == step ? Mark.PENDING : Mark.NONE, I2P_LABELS[i]));
        return rows;
    }
}
