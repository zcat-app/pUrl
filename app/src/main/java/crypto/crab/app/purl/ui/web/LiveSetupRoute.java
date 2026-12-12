package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.SharingServerConfig;

/** Setup feedback only. Never grants a lease or starts a controller. */
enum LiveSetupRoute {
    DIRECT, ONION, OFF, STARTING, FAILED, RESTART, LOST, READY;

    static LiveSetupRoute direct(SharingServerConfig servers) {
        try {
            servers.requireRoute(false);
            return DIRECT;
        } catch (SharingServerConfig.Invalid invalid) {
            if (invalid.problem() != SharingServerConfig.Problem.ONION_REQUIRES_TOR) throw invalid;
            return ONION;
        }
    }

    static LiveSetupRoute tor(boolean started, TorController.State state,
                              TorController.Failure failure, boolean usable) {
        return switch (state) {
            case STARTING -> started ? STARTING : OFF;
            case FAILED -> failure == TorController.Failure.RESTART_REQUIRED ? RESTART : FAILED;
            case READY -> usable ? READY : LOST;
        };
    }

    boolean allowsReview() { return this == DIRECT || this == READY; }

    static boolean sameServers(SharingServerConfig original, SharingServerConfig saved) {
        return original.mode() == saved.mode() && original.mailboxUrl().equals(saved.mailboxUrl())
                && original.fileRelay().authority().equals(saved.fileRelay().authority());
    }
}
