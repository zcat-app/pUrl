package crypto.crab.app.purl.nymprobe;

final class NymNative {
    static { System.loadLibrary("purl_nym_probe"); }
    static native void initializeVerifier(android.content.Context context);
    static native String start();
    static native void stop();
    static native int stage();
    private NymNative() {}
}
