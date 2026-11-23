package crypto.crab.app.purl.nymprobe;

/** One Activity's callback target. Never follows a later activity or route lookup. */
final class PhoneUiLifetime implements PhoneActivityOwner.Listener {
    final PhoneEpisode episode=new PhoneEpisode();
    PhoneNetworkWatch networkWatch;
    volatile Runnable controlCheckpoint;
    volatile PhoneRoute cancellationProbe;
    volatile boolean backgroundClaim;
    @Override public void stopped() {
        if(episode.current() && controlCheckpoint!=null)controlCheckpoint.run();
        if(episode.current() && cancellationProbe!=null)backgroundClaim=cancellationProbe.viewer.http.claimStop();
        episode.invalidate("BACKGROUND");
    }
    @Override public void destroyed() { episode.invalidate("ACTIVITY_DESTROYED"); }
}
