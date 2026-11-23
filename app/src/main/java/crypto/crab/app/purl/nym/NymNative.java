package crypto.crab.app.purl.nym;

import android.content.Context;

/** Original native client for the lifetime of one private worker process. */
final class NymNative {
    static final int ENTRY_UNAVAILABLE = -8;
    static { System.loadLibrary("purl_nym_native"); }

    static native boolean initializeVerifier(Context context);
    /** A positive port requires the original listener. Negative codes carry only a fixed failure category. */
    static native int start(String exactRequester);
    static native int startAtGateway(String exactRequester, String exactGateway);
    static native String entryGatewayCatalog();
    static native int boundPort();
    static native void stop();

    private NymNative() { }
}
