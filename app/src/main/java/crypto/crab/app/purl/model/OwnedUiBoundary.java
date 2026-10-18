package crypto.crab.app.purl.model;

import android.content.Context;
import android.os.Process;
import java.io.IOException;

/** Fixed main-process copied-content boundary. It grants no file/FD access,
 * scanner result or user confirmation. Every UI copy still needs its own charge. */
public final class OwnedUiBoundary {
    private static boolean attempted,ready;
    private OwnedUiBoundary() { }
    public static synchronized void initialize(Context context) throws IOException {
        if(attempted){if(ready && nativeVerify())return;throw new IOException("Private preview boundary unavailable");}
        attempted=true;
        try {
            if(!context.getPackageName().equals(OwnedRasterBirth.processName(context)))
                throw new IOException("Private preview requires the main role");
            // Unsupported identity observations must refuse before the irreversible
            // main-process filter. No private binding/content has been granted yet.
            OwnedRasterBirth.boot();OwnedRasterBirth.ticks();
            if(android.os.Build.VERSION.SDK_INT<28)throw new IOException("Complete private image decoder unavailable");
            System.loadLibrary("purl_owned_ui");
            ready=nativeInitialize();
            if(!ready)throw new IOException("Private preview native admission refused");
        }catch(LinkageError|SecurityException failure){throw new IOException("Private preview native admission unavailable",failure);}
    }
    static synchronized OwnedContentJournal.UiHolder holder(Context context) throws IOException {
        initialize(context);
        if(!nativeVerify()) {ready=false;throw new IOException("Private preview native policy lost");}
        return new OwnedContentJournal.UiHolder(new OwnedContentJournal.ProcessIdentity(
            OwnedRasterBirth.boot(),Process.myPid(),OwnedRasterBirth.ticks()),OwnedContentJournal.UI_SERVICE);
    }
    private static native boolean nativeInitialize();
    private static native boolean nativeVerify();
}
