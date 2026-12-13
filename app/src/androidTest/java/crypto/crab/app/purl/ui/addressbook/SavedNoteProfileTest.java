package crypto.crab.app.purl.ui.addressbook;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.ViewTreeObserver;
import android.widget.EditText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;

/** Opt-in synthetic legacy-note profiling. No Save, focus request, or layout overrides. */
@crypto.crab.app.purl.tor.IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public class SavedNoteProfileTest {
    private static final String TAG = "SavedNoteProfile";
    private static final int TIMEOUT_SECONDS = 210;

    @Test public void compareNoteLayout() throws Exception {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("purlSavedNoteProfile")));
        profile("spaced", "xxxxxxx ".repeat(8192));
        profile("unbroken", "x".repeat(65536));
    }

    private static void profile(String kind, String note) throws Exception {
        final var main = new Handler(Looper.getMainLooper());
        final var scenario = ActivityScenario.launch(AddressBookDetailActivity.class);
        final var owner = new AtomicReference<AddressBookDetailActivity>();
        final var done = new CountDownLatch(1);
        final var phase = new AtomicReference<>("queued");
        final var sampler = new Thread(() -> sample(kind, phase, done), TAG);
        sampler.setDaemon(true);
        boolean dispatched = false;
        try {
            scenario.onActivity(activity -> {
                owner.set(activity);
                activity.<EditText>findViewById(R.id.add_name).setText("Fixture");
                activity.<EditText>findViewById(R.id.add_url).setText("https://example.invalid/65536");
            });
            // Wait for the short fixture to settle before queueing the expensive edit.
            scenario.onActivity(activity -> owner.set(activity));
            sampler.start();
            dispatched = main.post(() -> {
                final EditText editor = owner.get().findViewById(R.id.add_description);
                Log.i(TAG, kind + " breakStrategy=" + editor.getBreakStrategy()
                        + " hyphenation=" + editor.getHyphenationFrequency()
                        + " widthPx=" + editor.getWidth() + " focused=" + editor.hasFocus());
                phase.set("setText");
                final long start = System.nanoTime();
                ((NoteEditText) editor).loadNote(note);
                final long returned = System.nanoTime();
                phase.set("layout");
                Log.i(TAG, kind + " synchronousUs=" + (returned - start) / 1000);
                final var tree = editor.getViewTreeObserver();
                tree.addOnDrawListener(new ViewTreeObserver.OnDrawListener() {
                    private boolean seen;
                    @Override public void onDraw() {
                        if (seen || !editor.isShown() || editor.length() != note.length()
                                || editor.getLayout() == null
                                || editor.getLayout().getText().length() != note.length()) return;
                        seen = true;
                        final long draw = System.nanoTime();
                        phase.set("draw");
                        Log.i(TAG, kind + " drawUs=" + (draw - start) / 1000
                                + " afterSetUs=" + (draw - returned) / 1000
                                + " lines=" + editor.getLayout().getLineCount());
                        // Tree draw start and return to the main queue, not compositor presentation.
                        main.post(() -> {
                            if (tree.isAlive()) tree.removeOnDrawListener(this);
                            Log.i(TAG, kind + " postDrawUs=" + (System.nanoTime() - start) / 1000);
                            done.countDown();
                        });
                    }
                });
                editor.invalidate();
            });
            assertTrue(dispatched);
            if (!done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                throw new AssertionError(kind + " timed out in " + phase.get());
        } finally {
            sampler.interrupt();
            if (dispatched && done.getCount() != 0) {
                // ActivityScenario.close waits on instrumentation idle. Avoid it on a stuck UI.
                main.post(() -> owner.get().finish());
            } else {
                scenario.close();
            }
        }
    }

    private static void sample(String kind, AtomicReference<String> phase, CountDownLatch done) {
        final Thread ui = Looper.getMainLooper().getThread();
        try {
            // Keep getStackTrace off the instrumentation thread too, in case ART stalls.
            for (int i = 0; i < 48; i++) {
                if (done.await(i < 4 ? 10 : 4500, TimeUnit.MILLISECONDS)) return;
                final String before = phase.get();
                final var frames = ui.getStackTrace();
                if (done.getCount() == 0 || Thread.currentThread().isInterrupted()) return;
                final var line = new StringBuilder(kind).append(" sample=").append(i)
                        .append(" phase=").append(before).append("->").append(phase.get());
                for (int j = 0; j < Math.min(20, frames.length); j++) {
                    line.append(' ').append(frames[j].getClassName()).append('.')
                            .append(frames[j].getMethodName());
                }
                Log.i(TAG, line.toString());
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }
}
