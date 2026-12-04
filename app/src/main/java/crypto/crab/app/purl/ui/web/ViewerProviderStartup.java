package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewOutcomeReceiver;
import androidx.webkit.WebViewStartUpConfig;
import androidx.webkit.WebViewStartUpResult;
import androidx.webkit.WebViewStartupException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** Main-thread process-wide provider startup. Ready grants no renderer or route authority. */
final class ViewerProviderStartup {
    enum State { NOT_STARTED, STARTING, READY, FAILED }

    interface Starter {
        void start(Context context, Runnable ready, Runnable failed);
    }

    static final ViewerProviderStartup PROCESS = new ViewerProviderStartup(ViewerProviderStartup::startProvider);

    private final Starter starter;
    private final Set<Runnable> observers = new LinkedHashSet<>();
    private State state = State.NOT_STARTED;

    ViewerProviderStartup(Starter starter) {
        this.starter = starter;
    }

    State state() { return state; }
    void observe(Runnable observer) {
        if (state == State.READY || state == State.FAILED) observer.run();
        else observers.add(observer);
    }
    void remove(Runnable observer) { observers.remove(observer); }

    void start(Context context) {
        // WebKit can throw or crash on further use after reporting a startup failure.
        if (state != State.NOT_STARTED) return;
        state = State.STARTING;
        try {
            starter.start(context.getApplicationContext(), () -> finish(State.READY), () -> finish(State.FAILED));
        } catch (RuntimeException | LinkageError unavailable) {
            finish(State.FAILED);
        }
    }

    private void finish(State terminal) {
        if (state != State.STARTING) return;
        state = terminal;
        final var pending = new ArrayList<>(observers);
        observers.clear();
        for (Runnable observer : pending) observer.run();
    }

    private static void startProvider(Context context, Runnable ready, Runnable failed) {
        final var main = new Handler(Looper.getMainLooper());
        final var config = new WebViewStartUpConfig.Builder(task -> {
            new Thread(() -> {
                try { task.run(); }
                catch (RuntimeException | LinkageError unavailable) { main.post(failed); }
            }, "purl-webview-startup").start();
        }).build();
        WebViewCompat.startUpWebView(context, config,
                new WebViewOutcomeReceiver<WebViewStartUpResult, WebViewStartupException>() {
                    @Override public void onResult(WebViewStartUpResult ignored) { ready.run(); }
                    @Override public void onError(WebViewStartupException unavailable) { failed.run(); }
                });
    }
}
