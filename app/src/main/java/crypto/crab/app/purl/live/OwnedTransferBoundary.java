package crypto.crab.app.purl.live;

import java.io.IOException;

/** Fixed early transfer role: all descendants remain threads of the same process.
 * No path or descriptor is delegated by the byte-only transfer interfaces. */
public final class OwnedTransferBoundary {
    private static boolean attempted,ready;
    private OwnedTransferBoundary() { }
    public static synchronized void initialize() throws IOException {
        if(attempted)throw new IOException("Transfer admission repeated");
        attempted=true;
        try {System.loadLibrary("purl_owned_transfer");ready=nativeInitialize();}
        catch(LinkageError failure){throw new IOException("Transfer native admission unavailable",failure);}
        requireAdmitted();
    }
    public static synchronized void requireAdmitted() throws IOException {
        if(!ready || !nativeVerify())throw new IOException("Transfer native admission refused");
    }
    private static native boolean nativeInitialize();
    private static native boolean nativeVerify();
}
