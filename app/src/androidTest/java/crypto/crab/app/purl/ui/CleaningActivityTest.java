package crypto.crab.app.purl.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.preprocess.ClipboardActivity;
import crypto.crab.app.purl.ui.preprocess.OpenLinkActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class CleaningActivityTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test
    public void droppingLastDefaultParameterStaysEmpty() {
        try (final var scenario = launch("https://www.youtube.com/watch?v=video&utm_source=x")) {
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://www.youtube.com/watch?v=video");
                toggle(activity, 0);
                assertOutput(activity, "https://www.youtube.com/watch");
                assertEquals(View.VISIBLE, activity.findViewById(R.id.dynamicLayout).getVisibility());
                assertTrue(activity.findViewById(R.id.clean_params_disclosure).performClick());
                assertEquals(View.GONE, activity.findViewById(R.id.dynamicLayout).getVisibility());
                assertOutput(activity, "https://www.youtube.com/watch");
                assertTrue(activity.findViewById(R.id.clean_params_disclosure).performClick());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.dynamicLayout).getVisibility());
                assertOutput(activity, "https://www.youtube.com/watch");
            });
        }
    }

    @Test
    public void flagsAndDuplicateSelectionsKeepTheirOriginalOrder() {
        try (final var scenario = launch("https://example.org/?flag&a=1&a=1&empty=")) {
            scenario.onActivity(activity -> {
                toggle(activity, 3);
                toggle(activity, 2);
                toggle(activity, 0);
                toggle(activity, 1);
                assertOutput(activity, "https://example.org/?flag&a=1&a=1&empty=");
                toggle(activity, 1);
                assertOutput(activity, "https://example.org/?flag&a=1&empty=");
            });
        }
    }

    @Test
    public void droppingQueryPreservesAnchor() {
        try (final var scenario = launch("https://example.org/p?utm_source=x#section")) {
            scenario.onActivity(activity -> assertOutput(activity, "https://example.org/p#section"));
        }
    }

    @Test
    public void editingSourceDoesNotReuseOldValuesOrSelections() {
        try (final var scenario = ActivityScenario.launch(PurlActivity.class)) {
            scenario.onActivity(activity -> {
                final EditText source = activity.findViewById(R.id.original_url);
                source.setText("https://www.youtube.com/watch?v=old");
                assertOutput(activity, "https://www.youtube.com/watch?v=old");
                source.setText("https://www.youtube.com/watch?v=new");
                assertOutput(activity, "https://www.youtube.com/watch?v=new");
                source.setText("https://example.org/?v=other");
                assertOutput(activity, "https://example.org/");
            });
        }
    }

    @Test
    public void emptySelectionSurvivesRecreationAndResetRestoresDefaults() {
        try (final var scenario = launch("https://www.youtube.com/watch?v=video&utm=x#section")) {
            scenario.onActivity(activity -> toggle(activity, 0));
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://www.youtube.com/watch#section");
                toggle(activity, 1);
                assertOutput(activity, "https://www.youtube.com/watch?utm=x#section");
                activity.findViewById(R.id.action_refresh).performClick();
                assertOutput(activity, "https://www.youtube.com/watch?v=video#section");
            });
        }
    }

    @Test
    public void manualOutputAndDuplicateChoicesSurviveRecreation() {
        try (final var scenario = launch("https://example.org/?a=1&a=1")) {
            scenario.onActivity(activity -> {
                toggle(activity, 1);
                final EditText output = activity.findViewById(R.id.base_url);
                output.setText("https://example.org/custom");
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://example.org/custom");
                toggle(activity, 0);
                assertOutput(activity, "https://example.org/?a=1&a=1");
            });
        }
    }

    @Test
    public void sourceEditRefreshesVisibleRowsAndControls() {
        try (final var scenario = ActivityScenario.launch(PurlActivity.class)) {
            scenario.onActivity(activity -> {
                final EditText source = activity.findViewById(R.id.original_url);
                source.setText("https://example.org/?old=first");
                activity.findViewById(R.id.action_detail).performClick();
                toggle(activity, 0);
                source.setText("https://example.org/?new=second");
                final LinearLayout rows = activity.findViewById(R.id.dynamicLayout);
                CleaningTestRows.prepare(activity, 0); // explicit preparation after source replacement
                final TextView value = CleaningTestRows.existing(activity, 0).findViewById(R.id.parameter_name);
                assertEquals("new = second", value.getText().toString());
                assertOutput(activity, "https://example.org/");
                toggle(activity, 0);
                assertOutput(activity, "https://example.org/?new=second");
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://example.org/?new=second");
                toggle(activity, 0);
                assertOutput(activity, "https://example.org/");
            });
        }
    }

    @Test
    public void queryAndFragmentRowsAreIndependentlySelectable() {
        try (final var scenario = launch("https://www.novinky.cz/clanek/fixture?x=query#x=fragment&empty=")) {
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://www.novinky.cz/clanek/fixture");
                toggle(activity, 1);
                toggle(activity, 0);
                toggle(activity, 2);
                assertOutput(activity, "https://www.novinky.cz/clanek/fixture?x=query#x=fragment&empty=");
                toggle(activity, 0);
                assertOutput(activity, "https://www.novinky.cz/clanek/fixture#x=fragment&empty=");
            });
        }
    }

    @Test
    public void clipboardAndOpenLinkRoutesAgreeWithEditorDefaults() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var fixtures = new String[][]{
                {"https://www.youtube.com/watch?v=video&utm=x#section", "https://www.youtube.com/watch?v=video#section"},
                {"https://example.org/?utm=x#x=1", "https://example.org/#x=1"},
                {"https://www.novinky.cz/clanek/fixture#dop_ab_variant=0&dop_req_id=synthetic", "https://www.novinky.cz/clanek/fixture"}
        };
        final var clipboardReference = new AtomicReference<ClipboardManager>();
        instrumentation.runOnMainSync(() -> clipboardReference.set(
                (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE)));
        final var clipboard = clipboardReference.get();
        for (final var fixture : fixtures) {
            try (final var scenario = launch(fixture[0])) {
                final var previousClip = new AtomicReference<ClipData>();
                awaitFocus(scenario);
                scenario.onActivity(activity -> {
                    assertOutput(activity, fixture[1]);
                    previousClip.set(clipboard.getPrimaryClip());
                    clipboard.setPrimaryClip(ClipData.newPlainText("fixture", "not-the-cleaned-url"));
                    activity.startActivity(new Intent(activity, ClipboardActivity.class)
                            .setAction(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                            .putExtra(Intent.EXTRA_PROCESS_TEXT, fixture[0]));
                });
                try {
                    final var result = new AtomicReference<String>();
                    final var deadline = SystemClock.elapsedRealtime() + 10000;
                    while (SystemClock.elapsedRealtime() < deadline) {
                        scenario.onActivity(activity -> {
                            if (activity.hasWindowFocus() && clipboard.getPrimaryClip() != null) {
                                result.set(clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                            }
                        });
                        if (fixture[1].equals(result.get())) { break; }
                        SystemClock.sleep(50);
                    }
                    assertEquals("Clipboard route produced the wrong result", fixture[1], result.get());
                } finally {
                    scenario.onActivity(activity -> {
                        if (previousClip.get() != null) {
                            clipboard.setPrimaryClip(previousClip.get());
                        } else {
                            clipboard.setPrimaryClip(ClipData.newPlainText("", ""));
                        }
                    });
                }
                final var monitor = instrumentation.addMonitor(PurlActivity.class.getName(), null, false);
                try {
                    scenario.onActivity(activity -> activity.startActivity(
                            new Intent(activity, OpenLinkActivity.class)
                                    .setAction(Intent.ACTION_VIEW).setData(Uri.parse(fixture[0]))));
                    final var routed = (PurlActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                    assertNotNull("Open-link route did not launch the editor", routed);
                    instrumentation.waitForIdleSync();
                    instrumentation.runOnMainSync(() -> {
                        try {
                            assertOutput(routed, fixture[1]);
                        } finally {
                            routed.finish();
                        }
                    });
                } finally {
                    instrumentation.removeMonitor(monitor);
                }
            }
        }
    }

    private static void awaitFocus(ActivityScenario<PurlActivity> scenario) {
        final var focused = new AtomicBoolean();
        final var deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            scenario.onActivity(activity -> focused.set(activity.hasWindowFocus()));
            if (focused.get()) { return; }
            SystemClock.sleep(50);
        }
        fail("Editor did not receive window focus");
    }

    private ActivityScenario<PurlActivity> launch(String url) {
        return ActivityScenario.launch(new Intent(context, PurlActivity.class).putExtra(URL_TO_PROCESS, url));
    }

    private static void assertOutput(PurlActivity activity, String expected) {
        final EditText output = activity.findViewById(R.id.base_url);
        assertEquals(expected, output.getText().toString());
    }

    private static void toggle(PurlActivity activity, int index) {
        final LinearLayout rows = activity.findViewById(R.id.dynamicLayout);
        final View action = CleaningTestRows.reveal(activity, index).findViewById(R.id.parameter_name_add);
        assertNotNull("Parameter action at row " + index, action);
        assertEquals(View.VISIBLE, action.getVisibility());
        assertTrue(action.performClick());
    }
}
