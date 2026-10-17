package crypto.crab.app.purl.utils;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Main-thread display policy only: no viewer, route, navigation or transfer operation. */
public final class ScreenCapturePolicy {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Window, Owner> WINDOWS = new WeakHashMap<>();
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "purl-screen-policy");
        thread.setDaemon(true);
        return thread;
    });
    private static boolean installed;
    private static boolean pending;
    private static boolean saveFailed;

    /** Only Settings implements this; the registry never stores its callback strongly. */
    public interface SettingsOwner { void renderScreenCaptureSetting(); }

    private static final class Owner {
        final WeakReference<Activity> activity;
        final boolean activityWindow;
        final View.OnAttachStateChangeListener attachment;
        Owner(Activity activity, boolean activityWindow, View.OnAttachStateChangeListener attachment) {
            this.activity = new WeakReference<>(activity);
            this.activityWindow = activityWindow;
            this.attachment = attachment;
        }
    }

    private ScreenCapturePolicy() { }

    public static void install(final Application application) {
        requireMain();
        if (installed) return;
        SharedPreferencesUtils.isAppProtectScreenContent(application);
        installed = true;
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle state) { }
            @Override public void onActivityStarted(Activity activity) { }
            @Override public void onActivityResumed(Activity activity) { attachActivity(activity); }
            @Override public void onActivityPaused(Activity activity) { }
            @Override public void onActivityStopped(Activity activity) { }
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) { }
            @Override public void onActivityDestroyed(Activity activity) {
                requireMain();
                final var iterator = WINDOWS.entrySet().iterator();
                while (iterator.hasNext()) {
                    final var entry = iterator.next();
                    final Activity owner = entry.getValue().activity.get();
                    if (owner == null || owner == activity) {
                        detachListener(entry.getKey(), entry.getValue());
                        iterator.remove();
                    }
                }
            }
        });
    }

    /** Explicit entry hooks call this before setContentView or router work. */
    public static void attachActivity(final Activity activity) {
        requireMain();
        if (activity.isDestroyed()) return;
        WINDOWS.put(activity.getWindow(), new Owner(activity, true, null));
        apply(activity.getWindow(), activity, true);
        render(activity);
    }

    /** Cover the actual separate Window; preserve every existing dialog listener. */
    public static void showDialog(final Dialog dialog, final Context context) {
        requireMain();
        final Activity activity = activity(context);
        if (activity == null || activity.isDestroyed()) {
            throw new IllegalArgumentException("A live Activity must own the dialog");
        }
        final Window window = dialog.getWindow();
        if (window == null) throw new IllegalStateException("Dialog window unavailable");
        final Owner prior = WINDOWS.remove(window);
        if (prior != null) detachListener(window, prior);
        final WeakReference<Activity> owner = new WeakReference<>(activity);
        final WeakReference<Window> target = new WeakReference<>(window);
        final View.OnAttachStateChangeListener listener = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {
                final Activity active = owner.get(); final Window current = target.get();
                if (active != null && current != null && !active.isDestroyed()) {
                    apply(current, active, false);
                }
            }
            @Override public void onViewDetachedFromWindow(View view) {
                final Window current = target.get();
                if (current != null) WINDOWS.remove(current);
                view.removeOnAttachStateChangeListener(this);
            }
        };
        WINDOWS.put(window, new Owner(activity, false, listener));
        window.getDecorView().addOnAttachStateChangeListener(listener);
        apply(window, activity, false);
        try { dialog.show(); }
        catch (RuntimeException failure) {
            WINDOWS.remove(window); window.getDecorView().removeOnAttachStateChangeListener(listener);
            throw failure;
        }
    }

    /** One global user action; closing Settings does not revoke an accepted save. No queue. */
    public static boolean requestChange(final Context context, final boolean enabled) {
        requireMain();
        if (pending) return false;
        pending = true; saveFailed = false;
        refreshAll();
        final Context application = context.getApplicationContext();
        try {
            WRITER.execute(() -> {
                boolean accepted = false;
                try { accepted = SharedPreferencesUtils.setAppProtectScreenContent(application, enabled); }
                catch (RuntimeException ignored) { /* Preserve effective state; fixed UI error only. */ }
                final boolean result = accepted;
                MAIN.post(() -> { pending = false; saveFailed = !result; refreshAll(); });
            });
        } catch (RuntimeException refused) {
            pending = false; saveFailed = true; refreshAll();
            return false;
        }
        return true;
    }

    public static boolean isPending() { requireMain(); return pending; }
    public static boolean didSaveFail() { requireMain(); return saveFailed; }

    /** Setter completion may originate off main; already-live owners must still update. */
    static void settingChanged() {
        // Notification is separate from durable acceptance, including a caller already on main.
        MAIN.post(ScreenCapturePolicy::refreshAll);
    }

    private static void refreshAll() {
        requireMain();
        final var activities = new ArrayList<Activity>();
        final var iterator = WINDOWS.entrySet().iterator();
        while (iterator.hasNext()) {
            final var entry = iterator.next();
            final Activity activity = entry.getValue().activity.get();
            if (activity == null || activity.isDestroyed()) {
                detachListener(entry.getKey(), entry.getValue()); iterator.remove(); continue;
            }
            apply(entry.getKey(), activity, entry.getValue().activityWindow);
            if (entry.getValue().activityWindow) activities.add(activity);
        }
        for (Activity activity : activities) render(activity);
    }

    private static void apply(Window window, Activity activity, boolean activityWindow) {
        final boolean enabled = SharedPreferencesUtils.isAppProtectScreenContent(activity);
        if (enabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (activityWindow && Build.VERSION.SDK_INT >= 33) {
            activity.setRecentsScreenshotEnabled(!enabled);
        }
    }

    private static void render(Activity activity) {
        if (activity instanceof SettingsOwner && ViewUtils.isSafeContext(activity)) {
            ((SettingsOwner) activity).renderScreenCaptureSetting();
        }
    }

    private static void detachListener(Window window, Owner owner) {
        if (owner.attachment != null) {
            window.getDecorView().removeOnAttachStateChangeListener(owner.attachment);
        }
    }

    private static Activity activity(Context context) {
        for (int depth = 0; context != null && depth < 32; depth++) {
            if (context instanceof Activity) return (Activity) context;
            if (!(context instanceof ContextWrapper)) return null;
            final Context next = ((ContextWrapper) context).getBaseContext();
            if (next == context) return null;
            context = next;
        }
        return null;
    }

    private static void requireMain() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            throw new IllegalStateException("Screen policy windows require main thread");
        }
    }
}
