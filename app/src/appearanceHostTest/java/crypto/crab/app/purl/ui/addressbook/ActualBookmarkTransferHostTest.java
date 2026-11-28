package crypto.crab.app.purl.ui.addressbook;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowContentResolver;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.BookmarkTransferCodec;
import crypto.crab.app.purl.model.BookmarkTransferPreview;
import crypto.crab.app.purl.model.BookmarkTransferRecord;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/**
 * The Bookmark transfer screen through the REAL {@link BookmarkTransferActivity}: production onCreate/setContentView/bindCommands,
 * the production coordinator (worker thread, staging files, codec, cancellation) and the production preview classifier. Two kinds of
 * state are used and labelled in the scene names:
 * <ul>
 * <li><b>real</b>: reached only through UI commands and the real coordinator: the picker intents, a real provider stream (blocked
 * stream = a real worker waiting for a provider), the real malformed/missing provider failures and the real storage failure (Realm is
 * not initialised on the host, so {@code UrlRecordDao} itself refuses).</li>
 * <li><b>fixture</b>: states the host cannot reach because no Realm database exists (Export-ready, Preview, Applying, Complete).
 * They are written into a coordinator {@code Session} with the same package-private fields the production worker writes; the preview is
 * built by the production {@link BookmarkTransferPreview} from synthetic UNMANAGED records. No DAO result, SUCCESS or native
 * authority is faked; the commands pressed afterwards (select, Apply, Destination, Cancel) run the real owners.</li>
 * </ul>
 * Host pixels do not prove runtime picker/provider behaviour, system insets, TalkBack or device results.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualBookmarkTransferHostTest {
    private static final String TOKEN = "bookmark_transfer_token";
    private static final int[][] PROFILES = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {600, 800, 1}, {600, 800, 2}, {900, 600, 2}};
    private static final String[] PROFILE_NAMES = {"phone", "font200", "compact320x480-font200", "wide", "fold600", "fold600-font200", "wide-font200"};

    private CountDownLatch release;
    private final List<ActivityController<BookmarkTransferActivity>> open = new ArrayList<>();

    @Before public void freshCoordinator() throws Exception { resetCoordinator(); release = new CountDownLatch(1); }
    @After public void closeEverything() throws Exception {
        release.countDown();
        for (final var controller : open) {
            try { controller.pause().stop().destroy(); } catch (RuntimeException ignored) { }
        }
        open.clear();
        resetCoordinator();
    }
    /** The coordinator is an application singleton holding the first Context; every Robolectric test has a new Application. */
    private static void resetCoordinator() throws Exception {
        final var field = BookmarkTransferCoordinator.class.getDeclaredField("instance");
        field.setAccessible(true);
        field.set(null, null);
    }

    // ---------------------------------------------------------------- fixtures

    private static BookmarkTransferRecord record(String url, String name, String topic, String description, long time) {
        return new BookmarkTransferRecord(url, name, topic, description, time, true);
    }
    private static final String LONG_DESCRIPTION = "Synthetic description that is deliberately long so the row shows its whole text on several lines and the 256 character bound ends it with an ellipsis mark: "
            + "abcdefghijklmnopqrstuvwxyz abcdefghijklmnopqrstuvwxyz abcdefghijklmnopqrstuvwxyz abcdefghijklmnopqrstuvwxyz";

    private static BookmarkTransferPreview syntheticPreview() {
        final var same = record("https://example.invalid/saved", "Already saved", "Privacy", "", 5);
        final var oldConflict = record("https://example.invalid/conflict", "Saved name", "News", "old", 6);
        final Map<String, BookmarkTransferRecord> saved = new HashMap<>();
        saved.put(same.url, same); saved.put(oldConflict.url, oldConflict);
        final List<BookmarkTransferRecord> rows = new ArrayList<>();
        rows.add(record("https://example.invalid/privacy-guide?x=1", "Synthetic privacy guide", "Privacy", LONG_DESCRIPTION, 1_700_000_000_000L));
        rows.add(record("https://example.invalid/a-very-long/path/that/keeps/going/for/the/mono/url/line/to/wrap?x=1&y=2", "A synthetic entry with a very long title that has to wrap", "Reading", "Synthetic.", 1_700_500_000_000L));
        rows.add(new BookmarkTransferRecord("https://example.invalid/imported", "Imported bookmark", null, null, 1, true));
        rows.add(record(same.url, same.name, same.topic, same.description, same.timestamp));
        rows.add(record(oldConflict.url, "Renamed in the file", "News", "new", 7));
        rows.add(record("https://example.invalid/privacy-guide?x=1", "Synthetic privacy guide", "Privacy", LONG_DESCRIPTION, 1_700_000_000_000L));
        rows.add(record("https://example.invalid/clash", "One", "A", "", 8));
        rows.add(record("https://example.invalid/clash", "Two", "B", "", 9));
        rows.add(new BookmarkTransferRecord("not a url, written before validation", "Legacy row", "Reading", "", 10, true));
        return new BookmarkTransferPreview(rows, 3, saved);
    }

    enum Scene {
        IDLE(false), CANCELLED(false), LOST(false),
        EXPORT_READY(true), EXPORT_LEGACY(true), PREVIEW(true), PREVIEW_NONE_SELECTED(true), RECONFIRM(true), APPLYING(true),
        IMPORT_DONE(true), EXPORT_DONE(true),
        READING(false), SLOW(false), BUSY(false),
        STORAGE(false), FORMAT(false), PROVIDER(false);
        final boolean fixture;
        Scene(boolean fixture) { this.fixture = fixture; }
    }

    private static final class Arranged { Bundle state; List<Runnable> afterLaunch = new ArrayList<>(); }

    private BookmarkTransferCoordinator coordinator(Application application) { return BookmarkTransferCoordinator.get(application); }

    private Bundle fixture(Application application, Scene scene) throws Exception {
        final var coordinator = coordinator(application);
        final var session = coordinator.create();
        switch (scene) {
            case EXPORT_READY: case EXPORT_LEGACY:
                session.state = BookmarkTransferCoordinator.State.PICK_EXPORT; session.legacyInvalid = scene == Scene.EXPORT_LEGACY;
                session.stage = stagedExport(application); break;
            case PREVIEW: case PREVIEW_NONE_SELECTED: case RECONFIRM: case APPLYING: case IMPORT_DONE: {
                final var preview = syntheticPreview();
                session.preview = preview; session.selected = new boolean[preview.records.size()];
                final boolean none = scene != Scene.PREVIEW && scene != Scene.RECONFIRM;
                for (int i = 0; i < session.selected.length; i++)
                    session.selected[i] = !none && preview.statuses.get(i) == BookmarkTransferPreview.Status.NEW && i != 1;
                session.state = scene == Scene.APPLYING ? BookmarkTransferCoordinator.State.APPLYING
                        : scene == Scene.IMPORT_DONE ? BookmarkTransferCoordinator.State.COMPLETE : BookmarkTransferCoordinator.State.PREVIEW;
                if (scene == Scene.RECONFIRM) session.refreshed = true;
                if (scene == Scene.IMPORT_DONE) session.added = 2;
                break;
            }
            case EXPORT_DONE: session.state = BookmarkTransferCoordinator.State.COMPLETE; break;
            default: throw new AssertionError(scene);
        }
        final var state = new Bundle(); state.putString(TOKEN, session.token); return state;
    }

    private File stagedExport(Application application) throws IOException {
        final File file = File.createTempFile("purl-bookmarks-", ".json", application.getCacheDir());
        try (var out = new FileOutputStream(file); var writer = BookmarkTransferCodec.writer(out)) {
            BookmarkTransferCodec.start(writer);
            BookmarkTransferCodec.writeRecord(writer, record("https://example.invalid/x", "Exported", "T", "d", 1), false);
            BookmarkTransferCodec.finish(writer);
        }
        return file;
    }

    private static byte[] validImport() throws IOException {
        final var bytes = new ByteArrayOutputStream();
        try (var writer = BookmarkTransferCodec.writer(bytes)) {
            BookmarkTransferCodec.start(writer);
            BookmarkTransferCodec.writeRecord(writer, record("https://example.invalid/one", "One", "T", "d", 1), false);
            BookmarkTransferCodec.finish(writer);
        }
        return bytes.toByteArray();
    }

    /** A real provider whose read waits until released or interrupted: the production worker is genuinely blocked on a provider. */
    private InputStream blockedProvider() {
        return new InputStream() {
            @Override public int read() throws IOException { return block(); }
            @Override public int read(byte[] bytes, int offset, int length) throws IOException { return block(); }
            private int block() throws IOException {
                try { release.await(); } catch (InterruptedException interrupted) { throw new InterruptedIOException("cancelled"); }
                return -1;
            }
        };
    }

    // ---------------------------------------------------------------- driving

    private ActivityController<BookmarkTransferActivity> launch(Bundle state) {
        final Application application = ApplicationProvider.getApplicationContext();
        final var controller = Robolectric.buildActivity(BookmarkTransferActivity.class, new Intent(application, BookmarkTransferActivity.class));
        open.add(controller);
        controller.create(state).start().postCreate(state).resume().visible();
        return controller;
    }
    private static void pump(long millis) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis)); }
    private static void await(String what, BooleanSupplier condition) throws Exception {
        final long end = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > end) fail("timeout waiting for " + what);
            Thread.sleep(5); pump(20);
        }
    }
    private static String token(Activity activity) throws Exception {
        final var field = BookmarkTransferActivity.class.getDeclaredField("token"); field.setAccessible(true); return (String) field.get(activity);
    }
    private BookmarkTransferCoordinator.Snapshot snapshot(Activity activity) throws Exception {
        return coordinator(ApplicationProvider.getApplicationContext()).snapshot(token(activity));
    }
    private void awaitState(BookmarkTransferActivity activity, BookmarkTransferCoordinator.State state) throws Exception {
        await("state " + state, () -> { try { return snapshot(activity).state == state; } catch (Exception e) { throw new AssertionError(e); } });
        pump(600);
    }
    private void awaitFailure(BookmarkTransferActivity activity, BookmarkTransferCoordinator.Failure failure) throws Exception {
        await("failure " + failure, () -> { try { return snapshot(activity).failure == failure && !snapshot(activity).busy; } catch (Exception e) { throw new AssertionError(e); } });
        pump(600);
    }
    private void awaitNotBusy(BookmarkTransferActivity activity) throws Exception {
        await("worker retired", () -> { try { return !snapshot(activity).busy; } catch (Exception e) { throw new AssertionError(e); } });
        pump(600);
    }

    /** Reaches a scene and returns its running Activity; returns the expected info-text resource for the scene's assertions. */
    private int arrange(Scene scene, Application application, ActivityController<BookmarkTransferActivity>[] out, Object[] expectedArgs) throws Exception {
        final var resolver = shadowOf(application.getContentResolver());
        ActivityController<BookmarkTransferActivity> controller;
        BookmarkTransferActivity activity;
        switch (scene) {
            case IDLE: out[0] = launch(null); return R.string.saved_ui_entry_notice;
            case LOST: { final var state = new Bundle(); state.putString(TOKEN, "lost-process-session"); out[0] = launch(state); return R.string.saved_ui_lost_body; }
            case CANCELLED:
                controller = launch(null); activity = controller.get();
                activity.findViewById(R.id.transfer_import).performClick();
                shadowOf(activity).receiveResult(shadowOf(activity).getNextStartedActivityForResult().intent, Activity.RESULT_CANCELED, null);
                pump(600); out[0] = controller; return R.string.saved_ui_cancelled_body;
            case READING: case SLOW: {
                final Uri uri = Uri.parse("content://synthetic.provider/blocked-" + scene);
                resolver.registerInputStream(uri, blockedProvider());
                controller = launch(null); activity = controller.get();
                activity.findViewById(R.id.transfer_import).performClick();
                final var request = shadowOf(activity).getNextStartedActivityForResult();
                shadowOf(activity).receiveResult(request.intent, Activity.RESULT_OK, new Intent().setData(uri));
                awaitState(activity, BookmarkTransferCoordinator.State.READING);
                if (scene == Scene.SLOW) { slowDown(activity); pump(600); }
                out[0] = controller; return scene == Scene.SLOW ? R.string.saved_ui_slow_body : R.string.saved_ui_reading_body;
            }
            case BUSY: {
                final Uri uri = Uri.parse("content://synthetic.provider/blocked-busy");
                resolver.registerInputStream(uri, blockedProvider());
                final var first = launch(null).get();
                first.findViewById(R.id.transfer_import).performClick();
                shadowOf(first).receiveResult(shadowOf(first).getNextStartedActivityForResult().intent, Activity.RESULT_OK, new Intent().setData(uri));
                awaitState(first, BookmarkTransferCoordinator.State.READING);
                controller = launch(null); pump(600); out[0] = controller; return R.string.saved_ui_busy_body;
            }
            case STORAGE: {
                controller = launch(null); activity = controller.get();
                activity.findViewById(R.id.transfer_export).performClick();
                awaitFailure(activity, BookmarkTransferCoordinator.Failure.STORAGE);
                out[0] = controller; return R.string.saved_ui_export_storage_body;
            }
            case FORMAT: case PROVIDER: {
                final Uri uri = Uri.parse("content://synthetic.provider/" + scene);
                if (scene == Scene.FORMAT) resolver.registerInputStream(uri, new ByteArrayInputStream("{\"not\":\"a bookmark file\"".getBytes(StandardCharsets.UTF_8)));
                controller = launch(null); activity = controller.get();
                activity.findViewById(R.id.transfer_import).performClick();
                shadowOf(activity).receiveResult(shadowOf(activity).getNextStartedActivityForResult().intent, Activity.RESULT_OK, new Intent().setData(uri));
                awaitFailure(activity, scene == Scene.FORMAT ? BookmarkTransferCoordinator.Failure.FORMAT : BookmarkTransferCoordinator.Failure.PROVIDER);
                out[0] = controller; return scene == Scene.FORMAT ? R.string.saved_ui_format_body : R.string.saved_ui_import_provider_error_body;
            }
            default: {
                out[0] = launch(fixture(application, scene));
                switch (scene) {
                    case EXPORT_READY: return R.string.saved_ui_ready_body;
                    case EXPORT_LEGACY: return R.string.saved_ui_ready_body;
                    case PREVIEW: case PREVIEW_NONE_SELECTED: return R.string.saved_ui_preview_intro;
                    case RECONFIRM: return R.string.transfer_reconfirm;
                    case APPLYING: return R.string.saved_ui_applying_body;
                    case IMPORT_DONE: expectedArgs[0] = 2; return R.string.transfer_import_success;
                    default: return R.string.saved_ui_done_body;
                }
            }
        }
    }

    /** The session started more than 30 s ago: the production snapshot derives the slow warning from this timestamp. */
    private void slowDown(Activity activity) throws Exception {
        final var current = BookmarkTransferCoordinator.class.getDeclaredField("current"); current.setAccessible(true);
        final var session = (BookmarkTransferCoordinator.Session) current.get(coordinator(ApplicationProvider.getApplicationContext()));
        session.started = System.nanoTime() - Duration.ofSeconds(40).toNanos();
    }

    // ---------------------------------------------------------------- layout / render

    private static View content(Activity screen) { return ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0); }
    private static void layOut(Activity screen, int w, int h) {
        final View root = content(screen);
        for (int pass = 0; pass < 3; pass++) { // the tile grid re-arranges itself after its first width is known
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
        }
    }
    private static File output(String leaf) {
        final File dir = new File("build/" + leaf);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        return dir;
    }
    private static void png(File file, Activity screen, int w, int h) throws IOException {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(screen, R.attr.purlBackground));
        content(screen).draw(canvas);
        try (var stream = new FileOutputStream(file)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }
    private static boolean shown(View view) {
        if (view == null) return false;
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return true;
    }

    /**
     * Whole-screen checks of the drawn tree: every shown view lies inside each non-scrolling ancestor and the window width; interactive
     * controls keep a 48dp target and a name; no text is ellipsized, clipped vertically or broken inside a word (URL/detail text aside);
     * a scroll viewport keeps a usable part of the window.
     */
    private void check(String name, Activity screen, int w, int h, float density) {
        final View root = content(screen);
        walk(name, screen, root, root, w, density);
        final View scroll = screen.findViewById(screen.findViewById(R.id.transfer_import) == null ? R.id.transfer_rows : R.id.transfer_scroll);
        final View bar = screen.findViewById(R.id.transfer_bar);
        assertTrue(name + ": scroll viewport keeps >= 20% of the window (" + scroll.getHeight() + "/" + h + ")", scroll.getHeight() >= h * 0.20f);
        if (bar != null && shown(bar)) assertTrue(name + ": pinned bar <= 55% of the window (" + bar.getHeight() + "/" + h + ")", bar.getHeight() <= h * 0.55f);
    }
    private void walk(String name, Activity screen, View root, View view, int w, float density) {
        if (view.getVisibility() != View.VISIBLE || view.getWidth() == 0 && view.getHeight() == 0) return;
        final String id = view.getId() == View.NO_ID ? view.getClass().getSimpleName() : screen.getResources().getResourceEntryName(view.getId());
        // containment in the direct parent (a scrolling parent is exempt vertically)
        final View parent = view == root ? null : (View) view.getParent();
        if (parent != null && !(parent instanceof RecyclerView)) {
            assertTrue(name + ": " + id + " inside its parent horizontally (" + view.getLeft() + "," + view.getRight() + " of " + parent.getWidth() + ")",
                    view.getLeft() >= -1 && view.getRight() <= parent.getWidth() + 1);
            if (!(parent instanceof ScrollView))
                assertTrue(name + ": " + id + " inside its parent vertically (" + view.getTop() + "," + view.getBottom() + " of " + parent.getHeight() + ")",
                        view.getTop() >= -1 && view.getBottom() <= parent.getHeight() + 1);
        }
        int left = 0;
        for (View v = view; v != root; v = (View) v.getParent()) left += v.getLeft();
        assertTrue(name + ": " + id + " inside the window width", left >= -1 && left + view.getWidth() <= w + 1);
        if (view instanceof Button || view instanceof CheckBox || view instanceof ImageButton) {
            assertTrue(name + ": " + id + " keeps a 48dp target (" + view.getWidth() + "x" + view.getHeight() + ")",
                    view.getWidth() >= Math.round(48 * density) - 1 && view.getHeight() >= Math.round(48 * density) - 1);
            if (view instanceof ImageButton) assertNotNull(name + ": " + id + " has a name", view.getContentDescription());
            else assertTrue(name + ": " + id + " has a name", view instanceof TextView t && (t.getText().length() > 0 || view.getContentDescription() != null));
        }
        if (view instanceof TextView text && text.getLayout() != null && text.getText().length() > 0) {
            final Layout layout = text.getLayout();
            for (int line = 0; line < layout.getLineCount(); line++)
                assertEquals(name + ": " + id + " has no ellipsis (line " + line + ")", 0, layout.getEllipsisCount(line));
            final int available = text.getHeight() - text.getTotalPaddingTop() - text.getTotalPaddingBottom();
            if (view.getId() == R.id.saved_row_url && layout.getHeight() > available + 2) {
                assertEquals(name + ": URL keeps its bounded viewport", 4, text.getMaxLines());
                assertTrue(name + ": URL contents can scroll",
                        text.getMovementMethod() instanceof android.text.method.ScrollingMovementMethod
                                && (text.canScrollVertically(-1) || text.canScrollVertically(1)));
            } else {
                assertTrue(name + ": " + id + " is not clipped vertically (" + layout.getHeight() + " > " + available + ")",
                        layout.getHeight() <= available + 2);
            }
            assertTrue(name + ": " + id + " fits its width", layout.getWidth() <= text.getWidth() + 1);
            if (view.getId() == R.id.transfer_row_detail) assertTimeUnitStaysWithItsNumber(name, text, layout);
            if (view.getId() != R.id.transfer_row_detail && view.getId() != R.id.saved_row_url && view.getId() != R.id.saved_row_name) {
                final CharSequence value = layout.getText();
                for (int line = 0; line < layout.getLineCount() - 1; line++) {
                    final int end = layout.getLineEnd(line);
                    if (end <= 0 || end >= value.length()) continue;
                    final char before = value.charAt(end - 1), after = value.charAt(end);
                    assertTrue(name + ": " + id + " does not break inside a word at '" + value.subSequence(Math.max(0, end - 8), Math.min(value.length(), end + 8)) + "' width=" + text.getWidth() + " textArea=" + layout.getWidth() + " fullTextPx=" + text.getPaint().measureText(value.toString()),
                            Character.isWhitespace(before) || Character.isWhitespace(after) || before == '-' || before == '—' || before == '/' || before == '…' || after == '\n');
                }
            }
        }
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) walk(name, screen, root, group.getChildAt(i), w, density);
    }


    /** The exact-ms figure and its unit are joined by a no-break space, and no wrapped line ever starts at or inside "<unit>)". */
    private static void assertTimeUnitStaysWithItsNumber(String name, TextView text, Layout layout) {
        final String value = layout.getText().toString();
        final int newline = value.lastIndexOf('\n');
        final int join = value.lastIndexOf('\u00A0');
        assertTrue(name + ": number and unit are joined by a no-break space on the exact-ms line", join > newline && join > 0);
        assertFalse(name + ": the exact-ms line is not split from its unit", value.substring(newline + 1).contains(" "));
        for (int line = 1; line < layout.getLineCount(); line++) {
            final int start = layout.getLineStart(line);
            assertFalse(name + ": a wrapped line must not start with the orphaned unit (line " + line + " starts at '" + value.substring(start, Math.min(value.length(), start + 4)) + "')",
                    start >= join && start < value.length());
        }
    }

    /** Scene-specific expectations of the commands and the status text, taken from the production strings. */
    private void expect(String name, BookmarkTransferActivity screen, Scene scene, int info, Object[] args) throws Exception {
        final var snapshot = snapshot(screen);
        if (snapshot.state == BookmarkTransferCoordinator.State.PREVIEW) {
            final String expected = snapshot.refreshed ? screen.getString(R.string.transfer_reconfirm) + "\n\n" + screen.getString(R.string.saved_ui_preview_intro)
                    : screen.getString(R.string.saved_ui_preview_intro);
            assertEquals(name + ": review notice", expected, ((TextView) screen.findViewById(R.id.transfer_info)).getText().toString());
            assertPreview(name, screen, snapshot);
            return;
        }
        final String expected = scene == Scene.IMPORT_DONE ? screen.getResources().getQuantityString(R.plurals.transfer_imported_bookmarks, 2, 2)
                : args[0] == null ? screen.getString(info) : screen.getString(info, args[0]);
        assertEquals(name + ": status text", expected, ((TextView) screen.findViewById(R.id.transfer_info)).getText().toString());
        assertTrue(name + ": status banner is polite live region", screen.findViewById(R.id.saved_transfer_message).getAccessibilityLiveRegion() == View.ACCESSIBILITY_LIVE_REGION_POLITE);
        final boolean idle = snapshot.state == BookmarkTransferCoordinator.State.IDLE || snapshot.state == BookmarkTransferCoordinator.State.COMPLETE
                || snapshot.state == BookmarkTransferCoordinator.State.FAILED || snapshot.state == BookmarkTransferCoordinator.State.CANCELLED;
        final View start = screen.findViewById(R.id.transfer_import);
        assertEquals(name + ": Import enabled iff startable", idle && !snapshot.busy, start.isEnabled());
        assertEquals(name + ": Export enabled iff startable", idle && !snapshot.busy, screen.findViewById(R.id.transfer_export).isEnabled());
        if (!start.isEnabled()) assertEquals(name + ": disabled reason", screen.getString(R.string.transfer_unavailable_now), start.getStateDescription().toString());
        final View cancel = screen.findViewById(R.id.transfer_cancel);
        assertEquals(name + ": Cancel shown iff a transfer is in progress", !idle, shown(cancel));
        if (!idle) assertEquals(name + ": Cancel enabled except while applying", snapshot.state != BookmarkTransferCoordinator.State.APPLYING, cancel.isEnabled());
        if (!idle && !cancel.isEnabled()) assertEquals(screen.getString(R.string.transfer_cancel_unavailable), cancel.getStateDescription().toString());
        if (!idle && !AppearanceActivity.isZorro(screen)) assertEquals(name + ": Cancel looks " + (cancel.isEnabled() ? "enabled" : "disabled"), cancel.isEnabled(),
                ((Button) cancel).getCurrentTextColor() == screen.getColor(R.color.b_primary));
        assertEquals(name + ": destination step", snapshot.state == BookmarkTransferCoordinator.State.PICK_EXPORT, shown(screen.findViewById(R.id.transfer_destination_panel)));
        final boolean preview = snapshot.state == BookmarkTransferCoordinator.State.PREVIEW;
        assertEquals(name + ": preview section", preview, shown(screen.findViewById(R.id.transfer_preview_head)));
        assertEquals(name + ": rows", preview, shown(screen.findViewById(R.id.transfer_rows_frame)));
        assertEquals(name + ": Apply", preview, shown(screen.findViewById(R.id.transfer_apply)));
        assertEquals(name + ": Done", snapshot.state == BookmarkTransferCoordinator.State.COMPLETE, shown(screen.findViewById(R.id.transfer_done)));
        final boolean working = snapshot.state == BookmarkTransferCoordinator.State.READING || snapshot.state == BookmarkTransferCoordinator.State.APPLYING;
        assertEquals(name + ": progress", working, shown(screen.findViewById(R.id.transfer_progress)));
        if (!preview) assertNoSelectedLine(name + " (not a preview)", screen);
        if(snapshot.state==BookmarkTransferCoordinator.State.PICK_EXPORT) {
            assertEquals(name+": suggested filename","purl-bookmarks.json",((TextView)screen.findViewById(R.id.transfer_destination_hint)).getText().toString());
            assertNotNull(name+": preparation title",SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.saved_ui_ready)));
            assertNotNull(name+": complete provider warning",SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.saved_ui_provider)));
            if(snapshot.legacyInvalid)assertNotNull(name+": legacy export warning",SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.transfer_export_legacy)));
        }
        if(snapshot.state==BookmarkTransferCoordinator.State.COMPLETE) {
            assertNotNull(name+": truthful completion heading",SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(snapshot.preview==null?R.string.saved_ui_export_done:R.string.saved_ui_import_done)));
            if(snapshot.preview!=null)assertNotNull(name+": existing links preserved",SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.saved_ui_import_done_body)));
        }
    }

    private void assertPreview(String name, BookmarkTransferActivity screen, BookmarkTransferCoordinator.Snapshot snapshot) {
        int selected = 0;
        for (final boolean value : snapshot.selected) if (value) selected++;
        final Button apply = screen.findViewById(R.id.transfer_apply);
        assertEquals(name + ": contextual Import label", screen.getString(R.string.transfer_import_short), apply.getText().toString());
        assertEquals(name + ": Apply enabled iff something is selected", selected != 0, apply.isEnabled());
        if (selected == 0) assertEquals(screen.getString(R.string.transfer_apply_unavailable), apply.getStateDescription().toString());
        final TextView line = screen.findViewById(R.id.transfer_selected);
        assertTrue(name + ": selected line shown in both skins", shown(line));
        assertEquals(name + ": one contextual selected count", screen.getString(R.string.transfer_selected_count,selected),line.getText().toString());
        assertEquals(name + ": selected count is polite live region",View.ACCESSIBILITY_LIVE_REGION_POLITE,line.getAccessibilityLiveRegion());
        final int[] counts = snapshot.preview.counts;
        assertArrayEquals(name + ": production classifier counts",new int[]{3,1,1,1,2,1},counts);
        for(int i=0;i<7;i++)assertEquals(name+": classification "+i,
                Integer.toString(i==6?snapshot.preview.ignoredFields:snapshot.preview.counts[i]),
                ((TextView)screen.findViewById(BookmarkTransferPresentation.COUNT_IDS[i])).getText().toString());
        assertNull(name + ": no duplicate selected tile",screen.findViewById(R.id.transfer_count_7));
        assertNull(name + ": chooser commands belong to the other task stage",screen.findViewById(R.id.transfer_import));
        assertNull(name + ": export command belongs to the other task stage",screen.findViewById(R.id.transfer_export));
        assertTrue(name + ": Cancel shown and enabled",shown(screen.findViewById(R.id.transfer_cancel))&&screen.findViewById(R.id.transfer_cancel).isEnabled());
        assertTrue(name + ": original record viewport shown",shown(screen.findViewById(R.id.transfer_rows_frame)));
        assertFalse(name + ": no destination picker step during review",shown(screen.findViewById(R.id.transfer_destination_panel)));
        assertFalse(name + ": no working indicator during review",shown(screen.findViewById(R.id.transfer_progress)));
        assertFalse(name + ": no premature Done action",shown(screen.findViewById(R.id.transfer_done)));
        final RecyclerView list=screen.findViewById(R.id.transfer_rows);
        assertEquals(name + ": summary plus every original record",snapshot.preview.records.size()+1,list.getAdapter().getItemCount());
        for(android.view.ViewParent parent=list.getParent();parent!=null;parent=parent.getParent())
            assertFalse(name + ": one primary scroll owner",parent instanceof ScrollView);
    }
    private static String summaryText(Activity screen,BookmarkTransferPreview preview) {
        final var result=new StringBuilder();
        for(int i=0;i<7;i++){
            if(i!=0)result.append('\n');
            result.append(screen.getString(BookmarkTransferPresentation.TILE_LABELS[i])).append(": ").append(i==6?preview.ignoredFields:preview.counts[i]);
        }
        return result.toString();
    }

    // ---------------------------------------------------------------- tests

    private void closeAll() throws Exception {
        release.countDown();
        for (final var controller : open) { try { controller.pause().stop().destroy(); } catch (RuntimeException ignored) { } }
        open.clear();
        resetCoordinator(); release = new CountDownLatch(1);
    }
    private void appearance(Application application, String locale, Appearance.Skin skin, Appearance.Mode mode, int profile) throws Exception {
        closeAll();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[profile][0] + "dp-h" + PROFILES[profile][1] + "dp-" + (PROFILES[profile][0] > PROFILES[profile][1] ? "land" : "port") + "-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(PROFILES[profile][2]);
        final var selected = Appearance.defaults().select(skin).mode(mode);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }

    @Test public void intermediatePaneMeasurement() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        File dir=output("responsive-transfer-renders");
        for(String locale:new String[]{"en","cs","es","ru"}) for(int p:new int[]{3,4,5,6}) for(var skin:Appearance.Skin.values()) for(Scene scene:new Scene[]{Scene.IDLE,Scene.PREVIEW,Scene.EXPORT_READY}) {
            appearance(application,locale,skin,Appearance.Mode.LIGHT,p);
            resetCoordinator();release=new CountDownLatch(1);
            final ActivityController<BookmarkTransferActivity>[] holder=new ActivityController[1];Object[] args=new Object[1];
            int info=arrange(scene,application,holder,args);
            try {
                BookmarkTransferActivity screen=holder[0].get();float d=screen.getResources().getDisplayMetrics().density;
                int w=Math.round(PROFILES[p][0]*d),h=Math.round(PROFILES[p][1]*d);
                String name=skin+"-"+locale+"-"+PROFILE_NAMES[p]+"-"+scene;
                layOut(screen,w,h);expect(name,screen,scene,info,args);
                View previewPane=screen.findViewById(R.id.transfer_rows_scroll);
                if(previewPane!=null) {
                    assertEquals(name+": idle has no empty pane",scene==Scene.IDLE?View.GONE:View.VISIBLE,previewPane.getVisibility());
                    if(scene==Scene.IDLE) assertTrue(name+": reading pane uses available space",
                            screen.findViewById(R.id.transfer_scroll).getWidth()>w/2);
                }
                if(scene!=Scene.PREVIEW) for(int id:new int[]{R.id.transfer_import,R.id.transfer_export}) {
                    TextView action=screen.findViewById(id);
                    assertFalse(name+": one-word action",action.getText().toString().contains(" "));
                    assertTrue(name+": visible action retained in spoken name",action.getContentDescription().toString().toLowerCase(java.util.Locale.ROOT).contains(action.getText().toString().toLowerCase(java.util.Locale.ROOT)));
                }
                png(new File(dir,name+".png"),screen,w,h);check(name,screen,w,h,d);
            }finally{release.countDown();holder[0].pause().stop().destroy();open.remove(holder[0]);}
        }
    }

    /** Finite matrix: every scene in en/light on all four profiles in both skins, plus the hardest scenes in all locales and modes. */
    @Test public void everySceneIsComposedAndMeasuredInTheChosenMatrix() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File dir = output("actual-bookmark-transfer-renders");
        final Scene[] hardest = {Scene.PREVIEW, Scene.EXPORT_LEGACY, Scene.SLOW, Scene.RECONFIRM, Scene.STORAGE, Scene.IMPORT_DONE, Scene.EXPORT_READY};
        int captures = 0;
        final List<String[]> plan = new ArrayList<>();
        for (final Scene scene : Scene.values()) plan.add(new String[]{scene.name(), "en", "light"});
        for (final Scene scene : hardest) for (final String locale : new String[]{"cs", "es", "ru"}) for (final String mode : new String[]{"light", "dark"})
            plan.add(new String[]{scene.name(), locale, mode});
        for (final Scene scene : hardest) plan.add(new String[]{scene.name(), "en", "dark"});
        for (final String[] entry : plan) for (int p = 0; p < 4; p++) for (final var skin : Appearance.Skin.values()) {
            final Scene scene = Scene.valueOf(entry[0]);
            final var mode = entry[2].equals("dark") ? Appearance.Mode.DARK : Appearance.Mode.LIGHT;
            appearance(application, entry[1], skin, mode, p);
            resetCoordinator(); release = new CountDownLatch(1);
            final ActivityController<BookmarkTransferActivity>[] holder = new ActivityController[1];
            final Object[] args = new Object[1];
            final int info = arrange(scene, application, holder, args);
            final BookmarkTransferActivity screen = holder[0].get();
            final float density = screen.getResources().getDisplayMetrics().density;
            final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
            final String name = (skin == Appearance.Skin.ZORRO ? "zorro" : "clear") + "-" + entry[2] + "-" + entry[1] + "-" + PROFILE_NAMES[p] + "-" + scene.name().toLowerCase();
            layOut(screen, w, h);
            expect(name, screen, scene, info, args);
            check(name, screen, w, h, density);
            png(new File(dir, name + ".png"), screen, w, h);
            if (scene == Scene.PREVIEW && p != 3 && entry[1].equals("en") && entry[2].equals("light")) {
                // the whole page: everything must be reachable by scrolling, so draw it in a window as tall as its content
                final RecyclerView scroll = screen.findViewById(R.id.transfer_rows);
                final int tall = h + scroll.getChildAt(0).getHeight() * 2;
                layOut(screen, w, tall);
                check(name + "-tall", screen, w, tall, density);
                png(new File(dir, name + "-tall.png"), screen, w, tall);
            }
            release.countDown();
            holder[0].pause().stop().destroy(); open.remove(holder[0]);
            captures++;
        }
        assertEquals(plan.size() * 4 * 2, captures);
    }

    @Test public void importCommandsUseTheRealPickerAndCoordinator() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            resetCoordinator();
            final BookmarkTransferActivity screen = launch(null).get();
            final ShadowActivity shadow = shadowOf(screen);
            assertTrue(screen.findViewById(R.id.transfer_import).performClick());
            final var request = shadow.getNextStartedActivityForResult();
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, request.intent.getAction());
            assertEquals("application/json", request.intent.getType());
            assertTrue(request.intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false));
            assertTrue(request.intent.hasCategory(Intent.CATEGORY_OPENABLE));
            assertEquals(BookmarkTransferCoordinator.State.PICK_IMPORT, snapshot(screen).state);
            assertFalse("Import is unavailable while the picker is open", screen.findViewById(R.id.transfer_import).isEnabled());
            assertTrue("Cancel is offered", shown(screen.findViewById(R.id.transfer_cancel)) && screen.findViewById(R.id.transfer_cancel).isEnabled());
            shadow.receiveResult(request.intent, Activity.RESULT_CANCELED, null);
            pump(600);
            assertEquals(BookmarkTransferCoordinator.State.CANCELLED, snapshot(screen).state);
            assertEquals(screen.getString(R.string.saved_ui_cancelled_body), ((TextView) screen.findViewById(R.id.transfer_info)).getText().toString());
            assertTrue(screen.findViewById(R.id.transfer_import).isEnabled());
            assertNull("no second picker was started", shadow.getNextStartedActivityForResult());
        }
    }

    @Test public void realStorageFormatAndProviderFailuresReachTheStatusBanner() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            for (final Scene scene : new Scene[]{Scene.STORAGE, Scene.FORMAT, Scene.PROVIDER}) {
                resetCoordinator();
                final ActivityController<BookmarkTransferActivity>[] holder = new ActivityController[1];
                final Object[] args = new Object[1];
                final int info = arrange(scene, application, holder, args);
                final var screen = holder[0].get();
                expect(skin + " " + scene, screen, scene, info, args);
                assertTrue("the failed import deleted its staged copy", stagedLeft(application) == 0);
                assertTrue("Import can start again", screen.findViewById(R.id.transfer_import).isEnabled());
            }
        }
    }
    private static int stagedLeft(Application application) {
        final String[] names = application.getCacheDir().list((dir, file) -> file.startsWith("purl-bookmarks-"));
        return names == null ? 0 : names.length;
    }

    @Test public void exportDestinationWritesTheStagedBytesAndFinishesThroughTheDoneCommand() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            resetCoordinator();
            final var controller = launch(fixture(application, Scene.EXPORT_READY));
            final BookmarkTransferActivity screen = controller.get();
            final byte[] staged = Files.readAllBytes(coordinatorStage(application, screen).toPath());
            final TextView hint = screen.findViewById(R.id.transfer_destination_hint);
            assertEquals("purl-bookmarks.json", hint.getText().toString());
            assertNotNull("Provider/cancellation warning stays in its own message",
                    SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.saved_ui_provider)));
            assertTrue(screen.findViewById(R.id.transfer_destination).performClick());
            final var request = shadowOf(screen).getNextStartedActivityForResult();
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, request.intent.getAction());
            assertEquals("purl-bookmarks.json", request.intent.getStringExtra(Intent.EXTRA_TITLE));
            assertTrue(request.intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false));
            assertFalse("the destination button is blocked while its picker is open", screen.findViewById(R.id.transfer_destination).isEnabled());
            final Uri uri = Uri.parse("content://synthetic.provider/export-" + skin);
            final var written = new ByteArrayOutputStream();
            shadowOf(application.getContentResolver()).registerOutputStream(uri, written);
            shadowOf(screen).receiveResult(request.intent, Activity.RESULT_OK, new Intent().setData(uri));
            awaitState(screen, BookmarkTransferCoordinator.State.COMPLETE);
            assertArrayEquals("exactly the staged export bytes reached the provider", staged, written.toByteArray());
            assertEquals(screen.getString(R.string.saved_ui_done_body), ((TextView) screen.findViewById(R.id.transfer_info)).getText().toString());
            assertEquals("staged copy deleted", 0, stagedLeft(application));
            assertTrue(shown(screen.findViewById(R.id.transfer_done)));
            screen.findViewById(R.id.transfer_done).performClick();
            assertTrue("Done is the same as Back", screen.isFinishing());
        }
    }
    private File coordinatorStage(Application application, Activity screen) throws Exception {
        final var current = BookmarkTransferCoordinator.class.getDeclaredField("current"); current.setAccessible(true);
        return ((BookmarkTransferCoordinator.Session) current.get(coordinator(application))).stage;
    }

    @Test public void previewSelectionApplyCancelAndRecreationUseTheRealOwners() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            resetCoordinator();
            final var controller = launch(fixture(application, Scene.PREVIEW));
            BookmarkTransferActivity screen = controller.get();
            final var before = snapshot(screen).preview;
            final RecyclerView list = screen.findViewById(R.id.transfer_rows);
            layOut(screen, 1000, 6000);
            // rows: 0 New (selected), 1 New (deselected by the fixture), 2 New (selected), 3 Saved ... 8 Invalid
            CheckBox first = list.findViewHolderForAdapterPosition(1).itemView.findViewById(R.id.transfer_row_choice);
            assertEquals(0, first.getTag());
            assertTrue(first.isEnabled() && first.isChecked());
            assertEquals(screen.getString(R.string.saved_ui_new), first.getText().toString());
            final TextView detail = list.findViewHolderForAdapterPosition(1).itemView.findViewById(R.id.transfer_row_detail);
            final View firstRow=list.findViewHolderForAdapterPosition(1).itemView;
            assertEquals("Synthetic privacy guide",((TextView)firstRow.findViewById(R.id.saved_row_name)).getText().toString());
            assertEquals("https://example.invalid/privacy-guide?x=1",((TextView)firstRow.findViewById(R.id.saved_row_url)).getText().toString());
            assertTrue("Topic retains its field label",detail.getText().toString().startsWith(screen.getString(R.string.editor_topic)+": Privacy\n"));
            assertEquals(View.GONE,detail.getVisibility());firstRow.findViewById(R.id.saved_row_more).performClick();pump(30);
            final String text = detail.getText().toString();
            assertTrue("localized time line, then the exact ms with its unit kept together: " + text, text.contains("\nTime: ") && text.endsWith("\n1700000000000\u00A0ms") && !text.endsWith("\n1700000000000"));
            assertTrue("Full admitted description remains available in Details",detail.getText().toString().contains(before.records.get(0).description));
            firstRow.findViewById(R.id.saved_row_more).performClick();pump(350);layOut(screen,1000,6000);
            first=list.findViewHolderForAdapterPosition(1).itemView.findViewById(R.id.transfer_row_choice);
            final TextView nullRow = list.findViewHolderForAdapterPosition(3).itemView.findViewById(R.id.transfer_row_detail);
            assertTrue("Null topic keeps its label and marker",nullRow.getText().toString().contains(screen.getString(R.string.editor_topic)+": "+screen.getString(R.string.transfer_null)));
            assertTrue("Null description keeps its label and marker",nullRow.getText().toString().contains(screen.getString(R.string.editor_description)+": "+screen.getString(R.string.transfer_null)));
            final int[] excluded = {3, 4, 5, 6, 7, 8};
            final int[] labels = {R.string.saved_ui_saved, R.string.saved_ui_conflict, R.string.saved_ui_duplicate, R.string.saved_ui_ambiguous, R.string.saved_ui_ambiguous, R.string.saved_ui_invalid};
            for (int i = 0; i < excluded.length; i++) {
                final CheckBox box = list.findViewHolderForAdapterPosition(excluded[i]+1).itemView.findViewById(R.id.transfer_row_choice);
                assertFalse("excluded rows cannot be selected", box.isEnabled());
                assertFalse(box.isChecked());
                assertEquals(screen.getString(labels[i]), box.getText().toString());
                assertTrue("the excluded state is in the accessible name", box.getContentDescription().toString().startsWith(screen.getString(labels[i])));
            }
            // deselect, apply disabled with its reason, reselect, apply
            first.performClick();
            assertFalse(snapshot(screen).selected[0]);
            final CheckBox third = list.findViewHolderForAdapterPosition(3).itemView.findViewById(R.id.transfer_row_choice);
            third.performClick();
            assertFalse(screen.findViewById(R.id.transfer_apply).isEnabled());
            assertEquals(screen.getString(R.string.transfer_apply_unavailable), screen.findViewById(R.id.transfer_apply).getStateDescription().toString());
            first.performClick(); third.performClick();
            assertTrue(snapshot(screen).selected[0] && snapshot(screen).selected[2]);
            assertEquals(screen.getString(R.string.transfer_import_short), ((Button) screen.findViewById(R.id.transfer_apply)).getText().toString());
            assertEquals(screen.getString(R.string.transfer_selected_count,2), ((TextView)screen.findViewById(R.id.transfer_selected)).getText().toString());
            // recreation keeps the same retained preview and token: no replay, no loss
            final String token = token(screen);
            controller.recreate();
            screen = controller.get();
            assertEquals(token, token(screen));
            assertSame(before, snapshot(screen).preview);
            layOut(screen,1000,6000);
            assertEquals(screen.getString(R.string.saved_ui_preview_intro), ((TextView) screen.findViewById(R.id.transfer_info)).getText().toString());
            assertEquals(10, ((RecyclerView) screen.findViewById(R.id.transfer_rows)).getAdapter().getItemCount());
            // Apply runs the real DAO, which refuses on the host (no Realm): a localized storage failure, nothing added
            assertTrue(screen.findViewById(R.id.transfer_apply).performClick());
            awaitFailure(screen, BookmarkTransferCoordinator.Failure.STORAGE);
            assertEquals(screen.getString(R.string.saved_ui_storage_body), ((TextView) screen.findViewById(R.id.transfer_info)).getText().toString());
            assertFalse(shown(screen.findViewById(R.id.transfer_rows_frame)));
            assertTrue(screen.findViewById(R.id.transfer_import).isEnabled());
        }
    }

    @Test public void cancelAndBackAbandonTheSessionWithoutApplying() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            resetCoordinator();
            BookmarkTransferActivity screen = launch(fixture(application, Scene.PREVIEW)).get();
            assertTrue(screen.findViewById(R.id.transfer_cancel).performClick());
            assertEquals(BookmarkTransferCoordinator.State.CANCELLED, snapshot(screen).state);
            assertNull(snapshot(screen).preview);
            assertEquals(screen.getString(R.string.saved_ui_cancelled_body), ((TextView) screen.findViewById(R.id.transfer_info)).getText().toString());
            assertFalse(shown(screen.findViewById(R.id.transfer_rows_frame)));
            // Back while a preview is open: finish() then onDestroy cancels the retained session
            resetCoordinator();
            final var controller = launch(fixture(application, Scene.PREVIEW));
            screen = controller.get();
            final String token = token(screen);
            screen.findViewById(R.id.transfer_back).performClick();
            assertTrue(screen.isFinishing());
            controller.pause().stop().destroy(); open.remove(controller);
            assertNotNull(coordinator(application));
            assertNull("a finished screen leaves no retained session to confirm", coordinator(application).snapshot(token) == null ? null : (snapshot0(application, token).preview));
        }
    }
    private BookmarkTransferCoordinator.Snapshot snapshot0(Application application, String token) { return coordinator(application).snapshot(token); }

    @Test public void blockedProviderCancelAndBusyRefusalAreReal() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            resetCoordinator(); release = new CountDownLatch(1);
            final ActivityController<BookmarkTransferActivity>[] holder = new ActivityController[1];
            arrange(Scene.READING, application, holder, new Object[1]);
            final var screen = holder[0].get();
            assertTrue(snapshot(screen).busy);
            // a second screen is refused while the first worker waits for its provider
            final var second = launch(null).get();
            pump(600);
            assertEquals(screen.getString(R.string.saved_ui_busy_body), ((TextView) second.findViewById(R.id.transfer_info)).getText().toString());
            // the refusal also cancelled the first session, whose worker is interrupted and retires
            release.countDown();
            awaitNotBusy(second);
            assertTrue("the worker retired", !snapshot(second).busy);
        }
    }

    @Test public void cancelInterruptsABlockedProviderWorker() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            resetCoordinator(); release = new CountDownLatch(1);
            final ActivityController<BookmarkTransferActivity>[] holder = new ActivityController[1];
            arrange(Scene.READING, application, holder, new Object[1]);
            final var screen = holder[0].get();
            assertEquals(screen.getString(R.string.saved_ui_reading_body), ((TextView) screen.findViewById(R.id.transfer_info)).getText().toString());
            assertTrue(screen.findViewById(R.id.transfer_cancel).performClick());
            assertEquals(BookmarkTransferCoordinator.State.CANCELLED, snapshot(screen).state);
            awaitNotBusy(screen);
            assertEquals(0, stagedLeft(application));
            assertTrue(screen.findViewById(R.id.transfer_import).isEnabled());
        }
    }

    @Test public void clearWideRailKeepsSavedSelectedAndNavigatesThroughTheExistingOwners() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        appearance(application, "en", Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, 3);
        final var controller = launch(null);
        BookmarkTransferActivity screen = controller.get();
        final android.widget.RadioButton saved = screen.findViewById(R.id.nav_saved);
        assertTrue("rail shown on wide", shown(saved));
        assertTrue("checked=" + saved.isChecked() + " selected=" + saved.isSelected() + " class=" + saved.getClass(), saved.isChecked() && saved.isSelected());
        assertEquals(screen.getString(R.string.appearance_selected), saved.getStateDescription().toString());
        for (final int id : new int[]{R.id.nav_clean, R.id.nav_browse, R.id.nav_library, R.id.nav_settings}) assertTrue(shown(screen.findViewById(id)));
        screen.findViewById(R.id.nav_browse).performClick();
        assertEquals(crypto.crab.app.purl.ui.VisitActivity.class.getName(), shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
        assertFalse("other destinations do not close the screen", screen.isFinishing());
        saved.performClick();
        assertEquals(AddressBookActivity.class.getName(), shadowOf(screen).getNextStartedActivity().getComponent().getClassName());
        assertTrue(screen.isFinishing());
        closeAll();
        appearance(application, "en", Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, 0);
        assertNull("no rail on phones", launch(null).get().findViewById(R.id.nav_saved));
    }

    @Test public void lostSessionShowsUncertaintyAndNeverReplaysATransfer() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) for (final boolean export : new boolean[]{false,true}) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            resetCoordinator();
            final var state = new Bundle(); state.putString(TOKEN, "lost-process-session");state.putBoolean("saved.exportOperation",export);
            final var screen = launch(state).get();
            assertEquals(screen.getString(export?R.string.saved_ui_export_lost_body:R.string.saved_ui_lost_body), ((TextView) screen.findViewById(R.id.transfer_info)).getText().toString());
            assertFalse(snapshot(screen).busy);
            assertNull(shadowOf(screen).getNextStartedActivity());
            assertTrue(screen.findViewById(R.id.transfer_import).isEnabled());
        }
    }

    // ---------------------------------------------------------------- cycle 2 regressions

    private BookmarkTransferCoordinator.Session session(Application application) throws Exception {
        final var current = BookmarkTransferCoordinator.class.getDeclaredField("current"); current.setAccessible(true);
        return (BookmarkTransferCoordinator.Session) current.get(coordinator(application));
    }
    private static void assertNoSelectedLine(String step, Activity screen) {
        final TextView line = screen.findViewById(R.id.transfer_selected);
        if (line == null) return;
        assertFalse(step + ": the selected-count line is not shown", shown(line));
        assertEquals(step + ": no stale count text is retained", "", line.getText().toString());
    }
    /** Writes a fresh preview into the SAME Activity's session with the fixture seam (no DAO result is faked). */
    private void reseedPreview(Application application, boolean everyNewSelected) throws Exception {
        final var coordinator = coordinator(application);
        synchronized (coordinator) {
            final var session = session(application);
            final var preview = syntheticPreview();
            session.preview = preview; session.selected = new boolean[preview.records.size()];
            for (int i = 0; i < session.selected.length; i++)
                session.selected[i] = preview.statuses.get(i) == BookmarkTransferPreview.Status.NEW && (everyNewSelected || i != 1);
            session.failure = BookmarkTransferCoordinator.Failure.NONE; session.cancelled = false;
            session.state = BookmarkTransferCoordinator.State.PREVIEW;
        }
        pump(600);
    }

    /** F1: a state change inside ONE running Activity must never leave the previous preview's selected count on screen. */
    @Test public void selectedCountNeverOutlivesThePreviewInTheSameActivity() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            resetCoordinator();
            final BookmarkTransferActivity screen = launch(fixture(application, Scene.PREVIEW)).get();
            final TextView line = screen.findViewById(R.id.transfer_selected);
            assertTrue("the preview shows its own selected line", shown(line));
            assertEquals(screen.getString(R.string.transfer_selected_count,2), line.getText().toString());
            // Preview -> Cancel -> Export
            assertTrue(screen.findViewById(R.id.transfer_cancel).performClick());
            assertNoSelectedLine(skin + " after Cancel", screen);
            assertTrue(screen.findViewById(R.id.transfer_export).performClick());
            assertNoSelectedLine(skin + " Export just started", screen);
            awaitFailure(screen, BookmarkTransferCoordinator.Failure.STORAGE);
            assertNoSelectedLine(skin + " after the Export storage failure", screen);
            // Import picker open (the pinned bar is shown for Cancel)
            assertTrue(screen.findViewById(R.id.transfer_import).performClick());
            assertEquals(BookmarkTransferCoordinator.State.PICK_IMPORT, snapshot(screen).state);
            assertTrue(shown(screen.findViewById(R.id.transfer_cancel)));
            assertNoSelectedLine(skin + " Import picker open", screen);
            assertTrue(screen.findViewById(R.id.transfer_cancel).performClick());
            assertNoSelectedLine(skin + " Import cancelled", screen);
            // a NEW preview in the same Activity shows its own, current numbers
            reseedPreview(application, true);
            assertEquals(BookmarkTransferCoordinator.State.PREVIEW, snapshot(screen).state);
            assertEquals(screen.getString(R.string.transfer_selected_count,3), ((TextView)screen.findViewById(R.id.transfer_selected)).getText().toString());
            // Preview -> Apply (the real DAO refuses on the host) -> storage failure -> next action
            assertTrue(screen.findViewById(R.id.transfer_apply).performClick());
            awaitFailure(screen, BookmarkTransferCoordinator.Failure.STORAGE);
            assertNoSelectedLine(skin + " after the Apply storage failure", screen);
            assertTrue(screen.findViewById(R.id.transfer_import).performClick());
            assertNoSelectedLine(skin + " Import after a failed Apply", screen);
        }
    }

    /** Prepared bytes and provider warning precede the real successful write/close. */
    @Test public void exportReadyKeepsItsDisclosureAndOnlyTheRealWriteIsDone() throws Exception {
        final Application application=ApplicationProvider.getApplicationContext();
        for(String locale:new String[]{"en","cs","es","ru"})for(var skin:Appearance.Skin.values())for(var mode:new Appearance.Mode[]{Appearance.Mode.LIGHT,Appearance.Mode.DARK}) {
            appearance(application,locale,skin,mode,0);resetCoordinator();
            var screen=launch(fixture(application,Scene.EXPORT_READY)).get();
            assertEquals("purl-bookmarks.json",((TextView)screen.findViewById(R.id.transfer_destination_hint)).getText().toString());
            assertNotNull(SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.saved_ui_provider)));
            assertNotNull(SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.saved_ui_ready)));
            assertFalse("Prepared is not saved",shown(screen.findViewById(R.id.transfer_done)));
            if(!locale.equals("en")||mode!=Appearance.Mode.LIGHT)continue;
            screen.findViewById(R.id.transfer_destination).performClick();var request=shadowOf(screen).getNextStartedActivityForResult();
            var uri=Uri.parse("content://synthetic.provider/export-ready-"+skin);var bytes=new ByteArrayOutputStream();
            shadowOf(application.getContentResolver()).registerOutputStream(uri,bytes);
            shadowOf(screen).receiveResult(request.intent,Activity.RESULT_OK,new Intent().setData(uri));
            awaitState(screen,BookmarkTransferCoordinator.State.COMPLETE);
            assertTrue(bytes.size()>0);assertTrue(shown(screen.findViewById(R.id.transfer_done)));
            assertEquals(screen.getString(R.string.saved_ui_done_body),((TextView)screen.findViewById(R.id.transfer_info)).getText().toString());
            assertNotNull(SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.saved_ui_export_done)));
        }
    }

    /** Import completion names added records and separately identifies preserved existing links. */
    @Test public void zorroDoneKeepsTheApprovedResultAndDoneInBothModes() throws Exception {
        final Application application=ApplicationProvider.getApplicationContext();
        for(var mode:new Appearance.Mode[]{Appearance.Mode.LIGHT,Appearance.Mode.DARK}) {
            appearance(application,"en",Appearance.Skin.ZORRO,mode,0);resetCoordinator();
            var screen=launch(fixture(application,Scene.IMPORT_DONE)).get();
            assertNotNull(SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.saved_ui_import_done)));
            assertNotNull(SavedReviewRegressionHostTest.text(screen.findViewById(R.id.main),screen.getString(R.string.saved_ui_import_done_body)));
            assertTrue(shown(screen.findViewById(R.id.transfer_done)));
            assertFalse(shown(screen.findViewById(R.id.transfer_import)));
            assertEquals(screen.getResources().getQuantityString(R.plurals.transfer_imported_bookmarks,2,2),((TextView)screen.findViewById(R.id.transfer_info)).getText().toString());
        }
    }

    /** Which pixels the drawable paints (tint and alpha ignored), so two different vector resources can be told apart. */
    private static boolean[] mask(android.graphics.drawable.Drawable drawable) {
        final int size = 96;
        final var bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        final Rect old = drawable.copyBounds();
        drawable.setBounds(0, 0, size, size); drawable.draw(new Canvas(bitmap)); drawable.setBounds(old);
        final boolean[] painted = new boolean[size * size];
        for (int i = 0; i < painted.length; i++) painted[i] = (bitmap.getPixel(i % size, i / size) >>> 24) != 0;
        bitmap.recycle();
        return painted;
    }

    /** F5: Zorro excluded rows show the original disabled empty checkbox; Clear keeps its block glyph. */
    @Test public void excludedRowsKeepTheirOriginalMarkerPerSkin() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application, "en", skin, Appearance.Mode.LIGHT, 0);
            resetCoordinator();
            final BookmarkTransferActivity screen = launch(fixture(application, Scene.PREVIEW)).get();
            layOut(screen, 1000, 6000);
            final RecyclerView list = screen.findViewById(R.id.transfer_rows);
            final CheckBox open = list.findViewHolderForAdapterPosition(1).itemView.findViewById(R.id.transfer_row_choice);
            final CheckBox emptyBox = list.findViewHolderForAdapterPosition(2).itemView.findViewById(R.id.transfer_row_choice); // NEW, deselected
            assertTrue(emptyBox.isEnabled() && !emptyBox.isChecked());
            final boolean[] box = mask(emptyBox.getButtonDrawable());
            final boolean[] block = mask(androidx.appcompat.content.res.AppCompatResources.getDrawable(screen,
                    skin == Appearance.Skin.ZORRO ? R.drawable.e_ic_block : R.drawable.b_ic_block));
            assertFalse("the empty box and the block glyph are different images", java.util.Arrays.equals(box, block));
            for (final int index : new int[]{3, 4, 5, 6, 7, 8}) {
                final CheckBox excluded = list.findViewHolderForAdapterPosition(index+1).itemView.findViewById(R.id.transfer_row_choice);
                assertFalse(skin + " excluded row " + index + " is disabled", excluded.isEnabled());
                assertFalse(skin + " excluded row " + index + " is unchecked", excluded.isChecked());
                final boolean[] shown = mask(excluded.getButtonDrawable());
                if (skin == Appearance.Skin.ZORRO) assertTrue("Zorro excluded row " + index + " is the original empty checkbox", java.util.Arrays.equals(box, shown));
                else assertTrue("Clear excluded row " + index + " keeps its block glyph", java.util.Arrays.equals(block, shown));
            }
            assertTrue("a selectable row is untouched", open.isEnabled() && open.isChecked());
        }
    }

    /** Approved Clear actions fill their card's content column, preserving48dp targets. */
    @Test public void clearEntryActionsFillTheirCardContent() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (int profile = 0; profile < PROFILES.length; profile++) {
            appearance(application, "en", Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, profile);
            resetCoordinator();
            final BookmarkTransferActivity screen = launch(null).get();
            final float density = screen.getResources().getDisplayMetrics().density;
            layOut(screen, Math.round(PROFILES[profile][0] * density), Math.round(PROFILES[profile][1] * density));
            for (final int id : new int[]{R.id.transfer_export, R.id.transfer_import}) {
                final View button = screen.findViewById(id);
                final View card = (View) button.getParent();
                assertEquals(PROFILE_NAMES[profile]+": full card content width",card.getWidth()-card.getPaddingLeft()-card.getPaddingRight(),button.getWidth());
                assertTrue("48dp height", button.getHeight() >= Math.round(48 * density) - 1);
                assertEquals("start aligned like the original", ((ViewGroup) card).getPaddingStart(), button.getLeft());
            }
        }
    }

    /** Measured both-skin/four-locale comparison: normal/200% phone, compact,
     * wide and short landscape. Keep whole words, centered labels and full targets. */
    @Test public void previewFooterUsesMeasuredRowsAcrossLocalesAndProfiles() throws Exception {
        final Application application=ApplicationProvider.getApplicationContext();
        final int[][] profiles={{320,480,1},{320,480,2},{411,891,1},{411,891,2},{900,600,1},{900,600,2},{800,320,1},{800,320,2}};
        for(final var skin:Appearance.Skin.values())for(final String locale:new String[]{"en","cs","es","ru"})for(final int[] profile:profiles){
            closeAll();
            assertTrue(SharedPreferencesUtils.setAppLanguage(application,locale));
            RuntimeEnvironment.setQualifiers(locale+"-w"+profile[0]+"dp-h"+profile[1]+"dp-"+(profile[0]>profile[1]?"land":"port")+"-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(profile[2]);
            assertTrue(SharedPreferencesUtils.updateAppearance(application,value->value.select(skin).mode(Appearance.Mode.LIGHT)));
            resetCoordinator();
            final BookmarkTransferActivity screen=launch(fixture(application,Scene.PREVIEW)).get();
            final float density=screen.getResources().getDisplayMetrics().density;
            final int width=Math.round(profile[0]*density),height=Math.round(profile[1]*density);
            layOut(screen,width,height);
            final String name=skin+"/"+locale+"/"+java.util.Arrays.toString(profile);
            final android.widget.LinearLayout actions=screen.findViewById(R.id.transfer_actions);
            final int gap=Math.round(8*density),available=actions.getWidth()-actions.getPaddingLeft()-actions.getPaddingRight();
            final int share=(available-gap)/2;
            for(final int id:new int[]{R.id.transfer_apply,R.id.transfer_cancel}){
                final Button button=screen.findViewById(id);
                float word=0;
                for(final String part:button.getText().toString().split("\\s+"))word=Math.max(word,button.getPaint().measureText(part));
                final float needed=word+button.getCompoundPaddingLeft()+button.getCompoundPaddingRight();
                System.out.println("FOOTER "+name+" "+button.getText()+" rowWidth="+available+" share="+share+" needed="+needed+" actual="+button.getWidth()+"x"+button.getHeight());
                assertEquals(name+": each contextual word remains on one actual line",1,button.getLayout().getLineCount());
                assertEquals(name+": labels remain centered",android.view.Gravity.CENTER_HORIZONTAL,button.getGravity()&android.view.Gravity.HORIZONTAL_GRAVITY_MASK);
                final int[] point=new int[2];button.getLocationOnScreen(point);
                assertTrue(name+": complete footer target stays inside window",point[0]>=0&&point[1]>=0&&point[0]+button.getWidth()<=width&&point[1]+button.getHeight()<=height);
                if(actions.getOrientation()==android.widget.LinearLayout.VERTICAL)assertEquals(name+": stacked action uses full width",available,button.getWidth());
            }
            if(actions.getOrientation()==android.widget.LinearLayout.HORIZONTAL){
                final View apply=screen.findViewById(R.id.transfer_apply),cancel=screen.findViewById(R.id.transfer_cancel);
                assertTrue(name+": side-by-side actions are balanced",Math.abs(apply.getWidth()-cancel.getWidth())<=1);
                assertEquals(name+": centered row uses its available width",available,apply.getWidth()+cancel.getWidth()+gap);
            }
            check(name,screen,width,height,density); // Original word-break/target/viewport assertions remain intact.
        }
    }

    /** The native failure had 402dp available app content after system chrome,
     * not the 480dp physical display used by earlier renders. Model that available
     * main height directly; retain/report any host-supplied outer insets separately. */
    @Test public void availableContentFitsWholeSelectionTargetAndNameInEveryLocale() throws Exception {
        final Application application=ApplicationProvider.getApplicationContext();
        final String[][] legacy={{"en","Import preview","%d bookmark selected","%d bookmarks selected"},
                {"cs","Náhled importu","Vybrána %d záložka","Vybráno %d záložek"},
                {"es","Vista previa de la importación","%d marcador seleccionado","%d marcadores seleccionados"},
                {"ru","Предпросмотр импорта","Выбрана %d закладка","Выбрано %d закладок"}};
        for(final var skin:Appearance.Skin.values())for(final String[] language:legacy)for(final int appHeight:new int[]{402,480})
            for(final int font:new int[]{1,2})for(final int selected:new int[]{1,10000}){
                closeAll();assertTrue(SharedPreferencesUtils.setAppLanguage(application,language[0]));
                RuntimeEnvironment.setQualifiers(language[0]+"-w320dp-h"+appHeight+"dp-port-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(font);
                assertTrue(SharedPreferencesUtils.updateAppearance(application,value->value.select(skin).mode(Appearance.Mode.LIGHT)));
                resetCoordinator();
                final var session=coordinator(application).create();
                final List<BookmarkTransferRecord> rows=new ArrayList<>();
                for(int i=0;i<selected;i++)rows.add(record("https://example.invalid/viewport/"+i,"Row "+i,"","",1));
                session.preview=new BookmarkTransferPreview(rows,0,new HashMap<>());
                session.selected=new boolean[selected];java.util.Arrays.fill(session.selected,true);
                session.state=BookmarkTransferCoordinator.State.PREVIEW;
                final var state=new Bundle();state.putString(TOKEN,session.token);
                final BookmarkTransferActivity screen=launch(state).get();
                final float density=screen.getResources().getDisplayMetrics().density;
                final int width=Math.round(320*density),available=Math.round(appHeight*density);
                layOut(screen,width,available);
                final View main=screen.findViewById(R.id.main);
                final int outerChrome=content(screen).getHeight()-main.getHeight();
                final int totalHeight=available+outerChrome;
                layOut(screen,width,totalHeight);
                assertEquals("402/480dp is AVAILABLE app content, without subtracting insets twice",available,main.getHeight());
                final RecyclerView list=screen.findViewById(R.id.transfer_rows);
                final TextView title=screen.findViewById(R.id.transfer_title_text),count=screen.findViewById(R.id.transfer_selected);
                final String currentTitle=title.getText().toString(),currentCount=count.getText().toString();
                final float titleSize=title.getTextSize(),countSize=count.getTextSize();
                final String name=skin+"/"+language[0]+"/available320x"+appHeight+"/font"+font+"/selected"+selected;
                // Positive control uses the preserved pre-fix words on the same real
                // views. It measures the cause, without faking a DAO or product result.
                title.setText(language[1]);count.setText(String.format(java.util.Locale.forLanguageTag(language[0]),language[selected==1?2:3],selected));
                layOut(screen,width,totalHeight);
                final int previousViewport=list.getHeight();
                System.out.println("VIEWPORT BEFORE "+name+" "+previewChrome(screen)+" outerChrome="+outerChrome);
                if(skin==Appearance.Skin.CLEAR&&language[0].equals("es")&&appHeight==402&&font==2&&selected==10000)
                    png(new File(output("bookmark-viewport-renders"),"clear-es-402-font200-before.png"),screen,width,totalHeight);
                title.setText(currentTitle);count.setText(currentCount);layOut(screen,width,totalHeight);
                final int[] minimum=selectionMinimum(list);
                System.out.println("VIEWPORT AFTER "+name+" "+previewChrome(screen)+" outerChrome="+outerChrome
                        +" targetPx="+minimum[0]+" nameLinePx="+minimum[1]+" paddingPx="+minimum[2]+" minimumPx="+minimum[3]);
                assertEquals(name+": actual title font unchanged",titleSize,title.getTextSize(),0);
                assertEquals(name+": actual count font unchanged",countSize,count.getTextSize(),0);
                assertEquals(name+": short contextual title remains whole",1,title.getLayout().getLineCount());
                assertEquals(name+": selected count remains whole through the admitted10000 bound",1,count.getLayout().getLineCount());
                assertTrue(name+": concise fixed chrome does not reduce the viewport",list.getHeight()>=previousViewport);
                assertTrue(name+": list must fit the complete48dp+actual name line+padding; actual="+list.getHeight()+" minimum="+minimum[3],list.getHeight()>=minimum[3]);
                assertEquals(name+": real selected count",screen.getString(R.string.transfer_selected_count,selected),count.getText().toString());
                assertEquals(name+": every record and all counts remain available",selected+1,list.getAdapter().getItemCount());
                check(name,screen,width,totalHeight,density);
                if(skin==Appearance.Skin.CLEAR&&language[0].equals("es")&&appHeight==402&&font==2&&selected==10000)
                    png(new File(output("bookmark-viewport-renders"),"clear-es-402-font200-after.png"),screen,width,totalHeight);
            }
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static int[] selectionMinimum(RecyclerView list){
        final RecyclerView.Adapter adapter=list.getAdapter();
        final var holder=adapter.createViewHolder(list,adapter.getItemViewType(1));adapter.bindViewHolder(holder,1);
        final View row=holder.itemView;
        row.measure(View.MeasureSpec.makeMeasureSpec(list.getWidth()-list.getPaddingLeft()-list.getPaddingRight(),View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        row.layout(0,0,row.getMeasuredWidth(),row.getMeasuredHeight());
        final View choice=row.findViewById(R.id.transfer_row_choice);
        final TextView detail=row.findViewById(R.id.saved_row_name);
        final int target=Math.max(Math.round(48*list.getResources().getDisplayMetrics().density),choice.getHeight());
        final int name=detail.getLayout().getLineBottom(0);
        final int padding=detail.getTotalPaddingTop()+row.getPaddingTop()+list.getPaddingTop()+list.getPaddingBottom();
        adapter.onViewRecycled(holder);return new int[]{target,name,padding,target+name+padding};
    }
    private static Rect viewBounds(View view){
        final int[] point=new int[2];view.getLocationOnScreen(point);
        return new Rect(point[0],point[1],point[0]+view.getWidth(),point[1]+view.getHeight());
    }
    private static String previewChrome(Activity screen){
        final TextView title=screen.findViewById(R.id.transfer_title_text),count=screen.findViewById(R.id.transfer_selected);
        return "main="+viewBounds(screen.findViewById(R.id.main))+" header="+viewBounds(screen.findViewById(R.id.transfer_heading))
                +" titleLines="+title.getLineCount()+" footer="+viewBounds(screen.findViewById(R.id.transfer_bar))
                +" countLines="+count.getLineCount()+" list="+viewBounds(screen.findViewById(R.id.transfer_rows))
                +" statusBand="+screen.findViewById(R.id.appearance_status_inset).getHeight();
    }

    /** Selected count is the sole polite live region; complete classification text stays
     * readable and unchanged by selection. This checks metadata, not installed speech. */
    @Test public void selectedCountIsAPoliteLiveRegionAndClassificationStaysComplete() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            appearance(application,"en",skin,Appearance.Mode.LIGHT,0);resetCoordinator();
            final BookmarkTransferActivity screen=launch(fixture(application,Scene.PREVIEW)).get();
            layOut(screen,1000,6000);
            final TextView count=screen.findViewById(R.id.transfer_selected);
            final var expected=snapshot(screen).preview;
            final var summary=new ArrayList<String>();
            for(int i=0;i<7;i++)summary.add(Integer.toString(i==6?expected.ignoredFields:expected.counts[i]));
            assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE,count.getAccessibilityLiveRegion());
            assertTrue(count.isImportantForAccessibility());
            for(int i=0;i<7;i++)assertEquals(summary.get(i),((TextView)screen.findViewById(BookmarkTransferPresentation.COUNT_IDS[i])).getText().toString());
            final RecyclerView list=screen.findViewById(R.id.transfer_rows);
            for(final int[] action:new int[][]{{1,1},{3,0}}){
                ((CheckBox)list.findViewHolderForAdapterPosition(action[0]).itemView.findViewById(R.id.transfer_row_choice)).performClick();
                assertEquals(screen.getString(R.string.transfer_selected_count,action[1]),count.getText().toString());
                for(int i=0;i<7;i++)assertEquals("Selection preserves classification "+i,summary.get(i),((TextView)screen.findViewById(BookmarkTransferPresentation.COUNT_IDS[i])).getText().toString());
            }
            assertNull("No duplicate selected tile",screen.findViewById(R.id.transfer_count_7));
            assertEquals(screen.getString(R.string.transfer_apply_unavailable),screen.findViewById(R.id.transfer_apply).getStateDescription().toString());
            assertTrue(screen.findViewById(R.id.transfer_cancel).performClick());
            assertNoSelectedLine("Cancelled review",screen);
            assertNull("Inactive summary is detached from the accessible tree",screen.findViewById(R.id.transfer_count_0));
        }
    }
}
