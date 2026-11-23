package crypto.crab.app.purl;

import android.app.Application;
import android.content.Context;
import android.app.ActivityManager;
import android.os.Build;
import android.os.Process;
import crypto.crab.app.purl.ui.web.WebViewExportActivity;

import java.util.Locale;
import java.util.Set;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.TorUtils;
import crypto.crab.app.purl.model.AddressBookDatabase;
import io.realm.Realm;

public class App extends Application {

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        // attachBaseContext precedes provider installation and every router-state open.
        if (crypto.crab.app.purl.i2p.I2pPreparationService.isWorkerProcess(base)) {
            try { crypto.crab.app.purl.i2p.I2pFdGuard.initializeRouterProcess(); }
            catch (java.io.IOException failure) { throw new IllegalStateException("I2P early admission failed", failure); }
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();

        if (crypto.crab.app.purl.model.OwnedRasterBirth.isRasterProcess(this)) {
            try { crypto.crab.app.purl.model.OwnedRasterNative.initialize(this); }
            catch (java.io.IOException failure) { throw new IllegalStateException("Raster admission failed", failure); }
            return;
        }

        // PREPARE owns a private incarnation only. No ordinary Realm/Tor/archive/preferences graph.
        if (crypto.crab.app.purl.i2p.I2pPreparationService.isWorkerProcess(this)) {
            try { crypto.crab.app.purl.i2p.I2pFdGuard.requireAdmitted(); }
            catch (java.io.IOException failure) { throw new IllegalStateException("I2P admission unavailable", failure); }
            return;
        }

        // This process owns private content only. Do this before preferences, Realm/native,
        // Tor, renderer or archive initialization. Providers remain in the main process.
        if (crypto.crab.app.purl.model.OwnedContentService.isStorageProcess(this)) {
            try { crypto.crab.app.purl.model.OwnedContentFdGuard.initializeStorageProcess(); }
            catch (java.io.IOException failure) { throw new IllegalStateException("Owned storage admission failed", failure); }
            return;
        }
        if (crypto.crab.app.purl.live.OwnedTransferService.isTransferProcess(this)) {
            try { crypto.crab.app.purl.live.OwnedTransferBoundary.initialize(); }
            catch (java.io.IOException failure) { throw new IllegalStateException("Transfer admission failed",failure); }
            // Filter precedes any owned native authority.
            return;
        }
        if (crypto.crab.app.purl.nym.NymWorkerService.isWorkerProcess(getPackageName())) return;
        if (!isMainProcess()) throw new IllegalStateException("Unknown application process");
        crypto.crab.app.purl.i2p.I2pController.install(this);
        final var context = getApplicationContext();
        ScreenCapturePolicy.install(this);

        Realm.init(getApplicationContext());
        Realm.setDefaultConfiguration(AddressBookDatabase.configuration());

        final var defaultLanguage = Locale.getDefault().getLanguage();
        final var savedLanguage = SharedPreferencesUtils.getAppLanguage(context);

        if (savedLanguage == null) {
            if (Set.of("cs", "en", "es", "ru").contains(defaultLanguage)) {
                SharedPreferencesUtils.setAppLanguage(context, defaultLanguage);
            }
            else {
                SharedPreferencesUtils.setAppLanguage(context, "en");
            }
        }

        WebViewExportActivity.bootstrapArchiveOwnership(context, isMainProcess());

        TorUtils.createHttpClientsInThread(SharedPreferencesUtils.isAppUseTor(context));

    }
    private boolean isMainProcess() {
        if (Build.VERSION.SDK_INT >= 28) return getPackageName().equals(Application.getProcessName());
        final var manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (manager == null || manager.getRunningAppProcesses() == null) return false;
        for (var process : manager.getRunningAppProcesses())
            if (process.pid == Process.myPid()) return getPackageName().equals(process.processName);
        return false;
    }
}
