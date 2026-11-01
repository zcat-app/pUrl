package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import androidx.test.core.app.ApplicationProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowToast;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/**
 * Host checks of the console Copy command (SPEC B-5a) with the PRODUCTION text builder, binder and layouts, a Robolectric ClipboardManager and
 * injected sinks. Host callbacks only: nothing here reads or proves the real device clipboard, its confirmation UI, or other applications.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ConsoleCopyHostTest {
    private static List<WebConsoleItem> rows(String... messages) {
        final List<WebConsoleItem> list = new ArrayList<>();
        for (int i = 0; i < messages.length; i++) list.add(new WebConsoleItem("19.10.26 14:02:1" + i, messages[i]));
        return list;
    }

    @Test public void theBuiltTextIsExactlyWhatTheProductionAdapterDisplaysRowByRow() {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> old.select(Appearance.Skin.ZORRO).mode(Appearance.Mode.LIGHT)));
        final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
        try {
            final AppearanceActivity host = controller.get();
            final var items = rows("Sending GET request to https://example.invalid/a?x=1", "DEBUG: two\nlines", "DEBUG: STEP - the oldest paused request continues.");
            // The real list view of the production console: rows are bound by the production adapter and read back from the drawn views.
            final var list = new androidx.recyclerview.widget.RecyclerView(host);
            list.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(host));
            list.setAdapter(new WebConsoleRecycleAdapter(items));
            list.measure(View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(6000, View.MeasureSpec.EXACTLY));
            list.layout(0, 0, 1200, 6000);
            assertEquals(items.size(), list.getChildCount());
            final var displayed = new StringBuilder();
            for (int i = 0; i < list.getChildCount(); i++) {
                if (i > 0) displayed.append('\n');
                displayed.append(((android.widget.TextView) list.getChildAt(i).findViewById(R.id.timestamp)).getText()).append(' ')
                        .append(((android.widget.TextView) list.getChildAt(i).findViewById(R.id.message)).getText());
            }
            assertEquals(displayed.toString(), ConsoleCopy.build(items).text());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void theClipCarriesTheTextLabelAndTheSensitiveHintOnApi36() {
        final Application application = ApplicationProvider.getApplicationContext();
        final var manager = (ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE);
        final var items = rows("alpha", "beta");
        final var outcome = ConsoleCopy.copy(items, "pURL console log", 36, manager::setPrimaryClip);
        assertEquals(ConsoleCopy.Outcome.COPIED, outcome);
        final ClipData clip = manager.getPrimaryClip(); // test-side read of the Robolectric shadow only
        assertEquals(1, clip.getItemCount());
        assertEquals("19.10.26 14:02:10 alpha\n19.10.26 14:02:11 beta", clip.getItemAt(0).getText().toString());
        assertEquals("pURL console log", clip.getDescription().getLabel().toString());
        assertTrue(clip.getDescription().getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE));
    }

    @Test public void beforeApi33TheClipHasNoSensitiveHint() {
        final var captured = new ArrayList<ClipData>();
        assertEquals(ConsoleCopy.Outcome.COPIED, ConsoleCopy.copy(rows("alpha"), "label", 32, captured::add));
        assertEquals(1, captured.size());
        final var extras = captured.get(0).getDescription().getExtras();
        assertTrue(extras == null || !extras.containsKey(ClipDescription.EXTRA_IS_SENSITIVE));
    }

    @Test public void outcomesAreDistinguishedAndNoSinkIsCalledWhenNothingIsToBeCopied() {
        final var calls = new AtomicInteger();
        assertEquals(ConsoleCopy.Outcome.EMPTY, ConsoleCopy.copy(rows(), "l", 36, clip -> calls.incrementAndGet()));
        final var huge = rows("q".repeat(ConsoleCopy.MAX_UNITS));
        assertEquals(ConsoleCopy.Outcome.TOO_LONG, ConsoleCopy.copy(huge, "l", 36, clip -> calls.incrementAndGet()));
        assertEquals(0, calls.get());
        assertEquals(ConsoleCopy.Outcome.NOT_COPIED, ConsoleCopy.copy(rows("a"), "l", 36, null)); // no clipboard service: nothing handed over
        assertEquals(ConsoleCopy.Outcome.UNCONFIRMED, ConsoleCopy.copy(rows("a"), "l", 36, clip -> { calls.incrementAndGet(); throw new IllegalStateException("platform"); }));
        assertEquals("a platform exception is one attempt, never retried", 1, calls.get());
    }

    @Test public void theCommandIsPresentEnabledAndForwardsInBothSkinsAndModesAndDisabledWhenEmpty() {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> old.select(skin).mode(mode)));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final String name = skin + "/" + mode;
                final View console = LayoutInflater.from(host).inflate(AppearanceActivity.skinLayout(host, R.layout.webview_console_dialog), null, false);
                final View copy = console.findViewById(R.id.console_copy);
                assertNotNull(name + ": Copy console log is drawn in this skin", copy);
                assertEquals(host.getString(R.string.console_copy_description), String.valueOf(copy.getContentDescription()));

                final var items = rows("Sending GET request to https://example.invalid/page", "second");
                final var sunk = new ArrayList<ClipData>();
                final boolean[] valid = {true};
                ConsoleCopy.bind(copy, items, () -> valid[0], sunk::add);
                assertTrue(name + ": enabled with rows", copy.isEnabled());
                ShadowToast.reset();
                assertTrue(copy.performClick());
                assertEquals(name, 1, sunk.size());
                assertEquals(ConsoleCopy.build(items).text(), sunk.get(0).getItemAt(0).getText().toString());
                assertEquals(host.getString(R.string.console_copied), ShadowToast.getTextOfLatestToast());

                valid[0] = false; // invalid context: no clipboard call and no message
                ShadowToast.reset();
                copy.performClick();
                assertEquals(1, sunk.size());
                assertEquals(0, ShadowToast.shownToastCount());
                valid[0] = true;

                final List<WebConsoleItem> live = new ArrayList<>();
                ConsoleCopy.bind(copy, live, () -> true, sunk::add);
                assertFalse(name + ": disabled with no rows", copy.isEnabled());
                final int before = sunk.size();
                copy.performClick(); // a programmatic click on the disabled command (touch and accessibility cannot reach it) still makes no clipboard call
                assertEquals("an empty console never reaches the clipboard", before, sunk.size());
                live.add(new WebConsoleItem("t", "arrived while open"));
                ConsoleCopy.refresh(copy, live);
                assertTrue(name + ": enabled once a row arrives", copy.isEnabled());
                live.clear();
                ConsoleCopy.refresh(copy, live);
                assertFalse(copy.isEnabled());

                final List<WebConsoleItem> huge = rows("w".repeat(ConsoleCopy.MAX_UNITS));
                final var sunkHuge = new ArrayList<ClipData>();
                ConsoleCopy.bind(copy, huge, () -> true, sunkHuge::add);
                ShadowToast.reset();
                copy.performClick();
                assertEquals(0, sunkHuge.size());
                assertEquals(host.getString(R.string.console_copy_too_long), ShadowToast.getTextOfLatestToast());
                assertEquals("the refused log is untouched", 1, huge.size());

                ConsoleCopy.bind(copy, items, () -> true, clip -> { throw new SecurityException("platform"); });
                ShadowToast.reset();
                copy.performClick();
                assertEquals(host.getString(R.string.console_copy_unconfirmed), ShadowToast.getTextOfLatestToast());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void theCommandNeverReadsTheClipboardNorLogs() throws Exception {
        for (String file : new String[] {"ConsoleCopy.java"}) {
            final String source = Files.readString(Path.of("src/main/java/crypto/crab/app/purl/ui/web/" + file));
            assertFalse(file + " reads the clipboard", source.contains("getPrimaryClip") || source.contains("hasPrimaryClip"));
            assertFalse(file + " logs", source.contains("Log.") || source.contains("System.out") || source.contains("printStackTrace"));
        }
        final String owner = Files.readString(Path.of("src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java"));
        final int at = owner.indexOf("ConsoleCopy.bind(");
        assertTrue(at > 0);
        assertFalse("the console wiring reads the clipboard", owner.substring(at - 400, at + 400).contains("getPrimaryClip"));
    }
}
