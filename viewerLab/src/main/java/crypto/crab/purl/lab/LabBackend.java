package crypto.crab.purl.lab;

import android.app.Activity;
import android.widget.FrameLayout;

/** Prototype boundary: events are checkpoints, not claims that all browser traffic is covered. */
public interface LabBackend {
    final class Config {
        public final String proxyHost;
        public final int proxyPort;
        public final boolean javaScript;
        public Config(String host, int port, boolean scripts) {
            proxyHost = host; proxyPort = port; javaScript = scripts;
        }
    }
    interface Listener {
        void ready();
        void checkpoint(String id, String stage, String method, String url, String details);
        void resolved(String id);
        void status(String text);
        void title(String title);
    }
    void attach(Activity activity, FrameLayout container, Config config, Listener listener);
    void load(String url);
    void reload();
    void back();
    /** Lab automation of the same synthetic page controls; never used to fabricate upload bytes. */
    void evaluate(String script);
    /** Pause at future checkpoints; RUN must resolve all existing holds. Starts in running mode. */
    void setPaused(boolean paused);
    void decide(String checkpointId, boolean allow);
    /** Deliberately remove the inspection controller for the loss-of-control experiment. */
    void disconnect();
    void close();
}
