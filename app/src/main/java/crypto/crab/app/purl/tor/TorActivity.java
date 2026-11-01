package crypto.crab.app.purl.tor;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.RequestUtils.websiteVisitRequest;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Bundle;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Activities observe Tor; the application controller owns the native service. */
public abstract class TorActivity extends crypto.crab.app.purl.ui.AppearanceActivity {
    protected static final boolean WITH_TOR = true;
    protected static final boolean WITHOUT_TOR = false;
    protected Context context;
    // Routing is fixed for this viewer lifetime; returning from Settings cannot downgrade it.
    protected boolean isTorEnabled;
    protected boolean isTorReady;
    protected TorController torController;
    private boolean observing;
    private final TorController.Listener torListener = snapshot -> {
        if (observing && !isFinishing() && !isDestroyed()) {
            isTorReady = snapshot.state == TorController.State.READY;
            onTorStateChanged(snapshot);
        }
    };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        context = this;
        isTorEnabled = savedInstanceState == null
                ? initialTorSelection()
                : savedInstanceState.getBoolean("viewer.withTor", true);
        torController = TorController.get(getApplicationContext());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
            }
        });
    }

    /** Public entry points keep the global choice; trusted internal viewers may inherit a route. */
    protected boolean initialTorSelection() {
        return SharedPreferencesUtils.isAppUseTor(context);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("viewer.withTor", isTorEnabled);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (isTorEnabled && shouldStartTor()) beginTorObservation();
    }

    protected boolean shouldStartTor() { return true; }
    protected final void beginTorObservation() {
        if (!isTorEnabled || !shouldStartTor() || observing) return;
        observing = true; torController.addListener(torListener); torController.start();
    }

    @Override
    protected void onStop() {
        observing = false;
        torController.removeListener(torListener);
        super.onStop();
    }

    /** State observation does not itself authorize navigation or request replay. */
    protected void onTorStateChanged(TorController.Snapshot snapshot) { }

    protected void restCalls(boolean withTor) { }

    protected void torProtectedRestCalls() {
        if (!isTorEnabled) {
            restCalls(WITHOUT_TOR);
        } else if (torController.snapshot().state == TorController.State.READY) {
            restCalls(WITH_TOR);
        }
    }

    @Override
    protected void attachBaseContext(final Context newBase) {
        super.attachBaseContext(updateBaseContextLocale(newBase));
    }

    protected void visitLink(final String url) {
        websiteVisitRequest(context, url, isTorEnabled);
    }

    /** Diagnostic only; service existence is never a readiness decision. */
    public static synchronized boolean isServiceRunning(Context context, Class<?> serviceClass) {
        final var manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager != null) {
            for (var service : manager.getRunningServices(Integer.MAX_VALUE)) {
                if (serviceClass.getName().equals(service.service.getClassName())) {
                    return true;
                }
            }
        }
        return false;
    }
}
