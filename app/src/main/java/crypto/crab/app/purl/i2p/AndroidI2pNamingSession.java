package crypto.crab.app.purl.i2p;

import android.content.Context;
import java.io.IOException;
import java.util.concurrent.Executors;

/** Local-only process owner. Does not install any controller/observer or start network work. */
public final class AndroidI2pNamingSession {
    private static I2pNamingSession instance;
    public static synchronized I2pNamingSession get(Context context) {
        if (instance == null) {
            final var application = context.getApplicationContext();
            instance = new I2pNamingSession(new I2pNamingSession.Factory() {
                @Override public I2pNamingStore open() throws IOException {
                    return AndroidI2pNamingSession.open(application);
                }
                @Override public void requireFirstUse() throws IOException {
                    // Every production router requires a prior accepted list. A surviving router
                    // without one is ambiguous even if process death emptied the RouteUse set.
                    if (I2pWriterOwnership.identityAdmission(application, false)
                            != I2pWriterOwnership.IdentityAdmission.CONSENT_REQUIRED)
                        throw new IOException("Cannot establish a fresh naming namespace");
                }
            },
                    Executors.newSingleThreadExecutor(work -> {
                        final var thread = new Thread(work, "purl-i2p-names"); thread.setDaemon(true); return thread;
                    }));
        }
        return instance;
    }
    private static I2pNamingStore open(Context application) throws IOException {
        try { return AndroidI2pNamingFiles.open(application); }
        catch (IOException | RuntimeException failure) {
            // The reviewed backend suppresses its failed constructor-cleanup close on this failure.
            if (failure.getSuppressed().length != 0) throw new I2pNamingSession.OwnerCloseFailure(failure);
            throw failure;
        }
    }
    /** Package-private existing-owner seam for disposable-package actual file/UI lifecycle tests. */
    static synchronized I2pNamingSession setForTests(Context context, I2pNamingSession replacement) {
        if (!context.getPackageName().endsWith(".i2pnames") || (instance != null && !instance.isUnused())
                || (replacement != null && !replacement.isUnused())) throw new IllegalStateException("Unused disposable naming owner required");
        final var previous = instance; instance = replacement; return previous;
    }
    private AndroidI2pNamingSession() { }
}
