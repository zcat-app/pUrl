package crypto.crab.app.purl.nymprobe;

/** Like Zingo's post-await epoch fence: only a current original may claim one SDK Start. */
final class PhoneStartBoundary {
    @FunctionalInterface interface Check { void run() throws Exception; }
    static boolean afterBinding(PhoneEpisode original,Check selectedNetwork,Check dispatch) throws Exception {
        if(!original.current())return false;
        selectedNetwork.run();
        if(!original.claimStart())return false;
        // The claim linearizes admission before revocation; the already-admitted operation is then cancellable.
        dispatch.run();return true;
    }
    private PhoneStartBoundary() {}
}
