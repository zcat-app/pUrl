package crypto.crab.app.purl.live;

/** Earlier trusted UI deadline carried into the original native currentness Gate. */
public final class OwnedLiveDeadline {
    private OwnedLiveDeadline() { }
    public static boolean start(boolean receiving,long deadline,long now,long maxMillis) {
        return now>=0 && maxMillis>0 && maxMillis<=LiveFilePolicy.MAX_SESSION_MS
                && (receiving?deadline>now && deadline-now<=maxMillis:deadline==0);
    }
    static boolean start(boolean receiving,long deadline,long now) {
        return start(receiving,deadline,now,LiveFilePolicy.MAX_SESSION_MS);
    }
    public static boolean current(long deadline,long now) {
        return now>=0 && (deadline==0 || now<deadline);
    }
    public static boolean sendCodeRemaining(long payloadBytes,int remainingMillis) {
        if(payloadBytes<0 || payloadBytes>LiveFilePolicy.MAX_BYTES)return false;
        return remainingMillis>0 && remainingMillis<=LiveFilePolicy.sendSessionMillis(payloadBytes);
    }
    public static boolean offerRemaining(int remainingMillis) {
        return remainingMillis>0 && remainingMillis<=LiveFilePolicy.OFFER_DECISION_MS;
    }
    /** Receiver offer cutoff is bounded by both the 60s offer window and the Connect absolute deadline. */
    public static long offerCutoff(long now,int remainingMillis,long absoluteDeadline) {
        if(now<0 || !offerRemaining(remainingMillis) || absoluteDeadline<=now)
            throw new IllegalArgumentException("Offer deadline outside bounds");
        final long candidate=now>Long.MAX_VALUE-remainingMillis?Long.MAX_VALUE:now+remainingMillis;
        return Math.min(absoluteDeadline,candidate);
    }
}
