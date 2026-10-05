package crypto.crab.app.purl;

import android.util.Log;

import org.junit.runner.Description;
import org.junit.runner.notification.RunListener;

import java.util.Map;

/**
 * Opt-in diagnostic (instrumentation argument {@code listener}): if one test runs longer
 * than the threshold, log every Java thread's stack once. Stacks contain class/method names
 * only, never request data.
 */
public class HangDumpListener extends RunListener {
    private static final String TAG = "PurlHangDump";
    private static final long THRESHOLD_MS = 90_000;
    private volatile Thread watchdog;

    @Override public void testStarted(final Description description) {
        final var name = description.getMethodName();
        final var thread = new Thread(() -> {
            try { Thread.sleep(THRESHOLD_MS); } catch (InterruptedException finished) { return; }
            dumpThreads("Test exceeded " + THRESHOLD_MS + " ms: " + name);
        }, "purl-hang-watchdog");
        thread.setDaemon(true);
        watchdog = thread;
        thread.start();
    }

    /** Also callable from a test's own timeout path. */
    public static void dumpThreads(final String reason) {
        Log.e(TAG, reason);
        // Pending main-queue messages, including any sync barrier ("barrier=N", null target).
        android.os.Looper.getMainLooper().dump(line -> Log.e(TAG, "mainQueue " + line), "");
        for (final Map.Entry<Thread, StackTraceElement[]> entry : Thread.getAllStackTraces().entrySet()) {
            final var stack = new StringBuilder("thread=").append(entry.getKey().getName())
                    .append(" state=").append(entry.getKey().getState());
            for (final var frame : entry.getValue()) stack.append("\n  at ").append(frame);
            Log.e(TAG, stack.toString());
        }
    }

    /** Synthetic-fixture viewer state: WebView URL/title/progress and visible text rows. */
    public static String describeViewer(final android.app.Activity activity) {
        final var out = new StringBuilder();
        final android.webkit.WebView web = activity.findViewById(crypto.crab.app.purl.R.id.activity_web_view);
        if (web != null) out.append("url=").append(web.getUrl()).append(" title=").append(web.getTitle())
                .append(" progress=").append(web.getProgress()).append(' ');
        appendText(activity.getWindow().getDecorView(), out);
        return out.toString();
    }
    private static void appendText(final android.view.View view, final StringBuilder out) {
        if (view.getVisibility() != android.view.View.VISIBLE) return;
        if (view instanceof android.widget.TextView && ((android.widget.TextView) view).length() > 0)
            out.append(((android.widget.TextView) view).getText()).append('|');
        if (view instanceof android.view.ViewGroup) {
            final var group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) appendText(group.getChildAt(i), out);
        }
    }

    @Override public void testFinished(final Description description) {
        final var thread = watchdog;
        if (thread != null) thread.interrupt();
    }
}
