package crypto.crab.app.purl.live;

/** Earlier trusted UI deadline carried into the original native currentness Gate. */
final class OwnedLiveDeadline {
    private OwnedLiveDeadline() { }
    static boolean start(boolean receiving,long deadline,long now) {
        return now>=0 && (receiving?deadline>now && deadline-now<=LiveFilePolicy.MAX_SESSION_MS:deadline==0);
    }
    static boolean current(long deadline,long now) {
        return now>=0 && (deadline==0 || now<deadline);
    }
}
