package crypto.crab.app.purl.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.app.Instrumentation;
import android.content.Intent;
import android.widget.EditText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;

@RunWith(AndroidJUnit4.class)
public final class LongUrlEntryTest {
    private static String exact(int units) {
        final String prefix = "https://example.invalid/";
        final String tail = "?x=%2f#é🌍";
        return prefix + "x".repeat(units - prefix.length() - tail.length()) + tail;
    }

    private static void replacements(EditText field) {
        for (final int units : new int[]{4999, 5000, 5001, 6026, 65536}) {
            final String value = exact(units);
            field.getText().replace(0, field.length(), value);
            assertEquals(value, field.getText().toString());
        }
        field.setSelection(30, 35);
        field.getText().replace(field.getSelectionStart(), field.getSelectionEnd(), "123456");
        assertEquals(exact(65536), field.getText().toString());
        field.setText(exact(65537));
        assertEquals(exact(65536), field.getText().toString());
    }

    @Test public void homeRefusesWholeOversizedReplacement() {
        try (final var home = ActivityScenario.launch(MainActivity.class)) {
            home.onActivity(activity -> replacements(activity.findViewById(R.id.home_field)));
        }
    }

    @Test public void standaloneAndPrefilledVisitDispatchExactRecreatedDraft() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        final var dispatched = new AtomicReference<String>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!intent.hasExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW)) return null;
                dispatched.set(intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        instrumentation.addMonitor(monitor);
        try {
            for (final boolean prefilled : new boolean[]{false, true}) {
                dispatched.set(null);
                final var intent = prefilled
                        ? VisitActivity.intentForHomeDraft(context, exact(6026), R.id.visit_route_direct)
                        : new Intent(context, VisitActivity.class);
                try (final var visit = ActivityScenario.<VisitActivity>launch(intent)) {
                    visit.onActivity(activity -> {
                        final EditText field = activity.findViewById(R.id.visit_url);
                        assertEquals(prefilled ? exact(6026) : "", field.getText().toString());
                        replacements(field);
                    });
                    visit.recreate();
                    visit.onActivity(activity -> {
                        final EditText field = activity.findViewById(R.id.visit_url);
                        assertEquals(exact(65536), field.getText().toString());
                        activity.findViewById(R.id.visit_open).performClick();
                    });
                    assertNotNull(dispatched.get());
                    assertEquals(exact(65536), dispatched.get());
                }
            }
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }
}
