package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.i2p.I2pVisitDisplay;

/** A derived display, never a second readiness controller or request capability. */
public final class ViewerNetworkDisplay {
    public enum Stage { DIRECT, CONNECTING, PREPARING, READY, RETIRING, RECOVERY_BLOCKED, BLOCKED, NOT_STARTED, OFF }
    private ViewerNetworkDisplay() { }

    /** Presentation only: terminal observations dominate a stale renderer flag. */
    public static Stage i2pStage(I2pVisitDisplay.State observed, boolean viewerReady, boolean refused) {
        return switch (observed) {
            case OFF -> Stage.OFF;
            case BLOCKED -> Stage.RECOVERY_BLOCKED;
            case STOPPING -> Stage.RETIRING;
            case UNSTARTED -> refused ? Stage.BLOCKED : Stage.NOT_STARTED;
            case CONNECTING, PREPARING_VIEWER -> refused ? Stage.BLOCKED
                    : viewerReady ? Stage.READY
                    : observed == I2pVisitDisplay.State.PREPARING_VIEWER ? Stage.PREPARING : Stage.CONNECTING;
        };
    }

    static Stage stage(boolean tor, TorController.State engine, boolean leaseCurrent,
                       boolean transportCurrent, boolean failure,
                       NativeFormProxyCoordinator.Availability availability) {
        if (availability == NativeFormProxyCoordinator.Availability.QUARANTINED
                || availability == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED || failure)
            return Stage.BLOCKED;
        if (!tor) return Stage.DIRECT;
        if (engine == TorController.State.FAILED) return Stage.BLOCKED;
        if (availability == NativeFormProxyCoordinator.Availability.CLEARING
                || availability == NativeFormProxyCoordinator.Availability.RETIRING) return Stage.RETIRING;
        if (engine == TorController.State.STARTING || !transportCurrent) return Stage.CONNECTING;
        return leaseCurrent ? Stage.READY : Stage.PREPARING;
    }
}
