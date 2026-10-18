package crypto.crab.app.purl.model;

import android.content.Context;
import java.io.IOException;

/** One exact isolated raster role: confinement, strict JPEG completion and terminal deadlines. */
public final class OwnedRasterNative {
    private static boolean attempted, ready;
    private OwnedRasterNative() { }
    public static synchronized void initialize(Context context) throws IOException {
        if (attempted) terminate();
        attempted = true;
        try {
            OwnedRasterBirth.requireIdentity(context);
            System.loadLibrary("purl_owned_raster");
            if (!nativeInitialize()) throw new IOException("Raster native admission unavailable");
            ready = true;
        } catch (IOException | RuntimeException | Error failure) {
            terminate();
            throw new IOException("Raster native guard unavailable", failure);
        }
    }
    static synchronized void requireReady() throws IOException {
        try {
            if (ready && nativeVerify()) return;
        } catch(RuntimeException|Error lost) { terminate(); }
        terminate();
        throw new IOException("Raster guard lost");
    }
    static void requireCompleteJpeg(byte[] bytes,int width,int height) throws IOException {
        requireReady();
        if(!nativeCompleteJpeg(bytes,width,height))throw new IOException("Incomplete JPEG entropy refused");
        requireReady();
    }
    static void terminate() {
        try { nativeTerminate(); }
        catch (RuntimeException | Error unavailable) { /* Kill fallback does not await native loading. */ }
        // Fail even if a broken native implementation returned. Never acknowledge terminal success.
        try { android.os.Process.killProcess(android.os.Process.myPid()); }
        finally { Runtime.getRuntime().halt(129); }
        throw new AssertionError("Raster terminal returned");
    }
    private static native boolean nativeCompleteJpeg(byte[] bytes,int width,int height);
    private static native boolean nativeInitialize();
    private static native boolean nativeVerify();
    private static native void nativeTerminate();
}
