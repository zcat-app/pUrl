package crypto.crab.app.purl.model;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Parcel;
import android.os.SystemClock;
import android.util.Log;
import android.view.DragEvent;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Checkable;
import android.widget.EditText;

import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.LongUrlEntryTest;
import crypto.crab.app.purl.ui.MainActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import io.realm.Realm;
import io.realm.RealmConfiguration;

@RunWith(AndroidJUnit4.class)
public final class LongUrlCompoundTest {
    private static final String ORIGINAL = "https://example.invalid/original";
    private File directory;
    private RealmConfiguration previous, fixture;

    @Before public void setUp() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        directory = Files.createTempDirectory(context.getCacheDir().toPath(), "compound-url-").toFile();
        previous = Realm.getDefaultConfiguration();
        fixture = AddressBookDatabase.configuration(directory, "fixture.realm");
        Realm.setDefaultConfiguration(fixture);
    }

    @After public void tearDown() {
        Realm.setDefaultConfiguration(previous);
        Realm.deleteRealm(fixture);
        final var files = directory.listFiles();
        if (files != null) for (final var file : files) file.delete();
        directory.delete();
    }

    private static ActivityScenario<AddressBookDetailActivity> edit(String exact) {
        final var row = new UrlRecord();
        row.url = exact;
        row.name = "original";
        row.timestamp = 123;
        UrlRecordDao.updateOrCreate(row); // Seed existing legacy keys independently of Save limits.
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        return ActivityScenario.launch(new Intent(context, AddressBookDetailActivity.class)
                .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, exact)
                .putExtra(AddressBookDetailActivity.EDIT_EXISTING, true));
    }

    private static void saveMetadata(AddressBookDetailActivity activity) {
        activity.<EditText>findViewById(R.id.add_name).setText("edited");
        activity.findViewById(R.id.add_save).performClick();
    }

    private static void assertSaved(String exact) {
        final var saved = UrlRecordDao.findByUrl(exact);
        assertNotNull(saved);
        assertEquals(exact, saved.url);
        assertEquals("edited", saved.name);
        assertTrue(saved.timestamp > 123);
    }

    @Test public void nativeMultiItemPasteRefusesEntireReplacement() {
        try (final var home = ActivityScenario.launch(MainActivity.class)) {
            checkPaste(home, R.id.home_field);
        }
        try (final var visit = ActivityScenario.launch(VisitActivity.class)) {
            checkPaste(visit, R.id.visit_url);
        }
        try (final var saved = edit(ORIGINAL)) {
            checkPaste(saved, R.id.add_url);
            saved.onActivity(LongUrlCompoundTest::saveMetadata);
        }
        assertSaved(ORIGINAL);
        assertNull(UrlRecordDao.findByUrl(LongUrlEntryTest.segmented(65536)));
    }

    private static <A extends Activity> void awaitFocus(ActivityScenario<A> scenario) {
        final var focused = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        do {
            scenario.onActivity(activity -> focused.set(activity.hasWindowFocus()));
            if (!focused.get()) SystemClock.sleep(25);
        } while (!focused.get() && SystemClock.elapsedRealtime() < deadline);
        assertTrue("Clipboard needs foreground focus", focused.get());
    }

    private static <A extends Activity> void checkPaste(ActivityScenario<A> scenario, int id) {
        awaitFocus(scenario);
        scenario.onActivity(activity -> {
            final EditText field = activity.findViewById(id);
            if (id != R.id.add_url) field.setText(ORIGINAL);
            assertTrue(field.requestFocus());
            field.selectAll();
            final var clipboard = activity.getSystemService(ClipboardManager.class);
            final var previousClip = clipboard.getPrimaryClip();
            try {
                final var data = ClipData.newPlainText("fixture", LongUrlEntryTest.segmented(65536));
                data.addItem(new ClipData.Item("tail"));
                clipboard.setPrimaryClip(data);
                for (int action : new int[]{android.R.id.paste, android.R.id.pasteAsPlainText}) {
                    assertTrue(field.onTextContextMenuItem(action));
                    assertOriginalSelection(field);
                }
                final var payload = new ContentInfoCompat.Builder(data, ContentInfoCompat.SOURCE_CLIPBOARD).build();
                assertNull(ViewCompat.performReceiveContent(field, payload));
                assertOriginalSelection(field);
                if (id == R.id.home_field) {
                    activity.findViewById(R.id.home_paste).performClick();
                    assertOriginalSelection(field);
                }
                final var small = ClipData.newPlainText("fixture", "one");
                small.addItem(new ClipData.Item("two"));
                assertNull(ViewCompat.performReceiveContent(field,
                        new ContentInfoCompat.Builder(small, ContentInfoCompat.SOURCE_CLIPBOARD).build()));
                assertEquals("one\ntwo", field.getText().toString());
                assertTrue(field.onTextContextMenuItem(android.R.id.undo));
                assertEquals(ORIGINAL, field.getText().toString());
            } finally {
                if (previousClip == null) clipboard.clearPrimaryClip();
                else clipboard.setPrimaryClip(previousClip);
            }
        });
    }

    @Test public void bothSkinsPasteAndDropWebUrisAtomicallyAndRefuseOversizedSave() {
        final var app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var original = SharedPreferencesUtils.getAppearance(app);
        try {
            for (final var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> original.select(skin)));
                final String value = LongUrlEntryTest.segmented(6026) + skin.name();
                try (final var home = ActivityScenario.launch(MainActivity.class)) {
                    checkUri(home, R.id.home_field, value);
                }
                try (final var visit = ActivityScenario.launch(VisitActivity.class)) {
                    checkUri(visit, R.id.visit_url, value);
                }
                try (final var saved = edit(ORIGINAL)) {
                    checkUri(saved, R.id.add_url, value);
                    saved.recreate();
                    saved.onActivity(activity -> assertRefused(activity, value));
                }
                assertNull(UrlRecordDao.findByUrl(value));
                assertEquals("original", UrlRecordDao.findByUrl(ORIGINAL).name);
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> original));
        }
    }

    private static void drop(EditText field, ClipData clip) {
        assertNull(ViewCompat.performReceiveContent(field,
                new ContentInfoCompat.Builder(clip, ContentInfoCompat.SOURCE_DRAG_AND_DROP).build()));
    }

    private static <A extends Activity> void checkUri(ActivityScenario<A> scenario, int id, String value) {
        awaitFocus(scenario);
        scenario.onActivity(activity -> {
            final EditText field = activity.findViewById(id);
            assertTrue(field.requestFocus());
            field.setText(ORIGINAL);
            field.selectAll();
            final var empty = ClipData.newPlainText("fixture", "");
            empty.addItem(new ClipData.Item(""));
            drop(field, empty);
            assertOriginalSelection(field);
            for (final var item : new ClipData.Item[]{
                    new ClipData.Item(Uri.parse("content://example.invalid/a")),
                    new ClipData.Item(Uri.parse("file:///example")),
                    new ClipData.Item(Uri.parse("android.resource://example.invalid/1")),
                    new ClipData.Item(Uri.parse("data:text/plain,example")),
                    new ClipData.Item(new Intent(Intent.ACTION_VIEW, Uri.parse(value)))}) {
                final var mixed = ClipData.newRawUri("fixture", Uri.parse(value));
                mixed.addItem(item);
                drop(field, mixed);
                assertOriginalSelection(field);
            }
            final var overflow = ClipData.newPlainText("fixture", "a");
            overflow.addItem(new ClipData.Item(Uri.parse(LongUrlEntryTest.segmented(65535))));
            drop(field, overflow);
            assertOriginalSelection(field);
            final String second = "HtTp://example.invalid/%2F#test";
            final var mixed = ClipData.newRawUri("fixture", Uri.parse(second));
            mixed.addItem(new ClipData.Item("text", null, Uri.parse(value)));
            field.setSelection(1, ORIGINAL.length() - 1);
            drop(field, mixed);
            assertEquals(ORIGINAL.substring(0, 1) + second + "\ntext"
                    + ORIGINAL.substring(ORIGINAL.length() - 1), field.getText().toString());
            if (id == R.id.home_field) {
                final String maximum = LongUrlEntryTest.segmented(65536);
                field.selectAll();
                drop(field, ClipData.newRawUri("fixture", Uri.parse(maximum)));
                assertEquals(maximum, field.getText().toString());
            }

            final var clipboard = activity.getSystemService(ClipboardManager.class);
            final var before = clipboard.getPrimaryClip();
            try {
                for (int action : new int[]{android.R.id.paste, android.R.id.pasteAsPlainText}) {
                    field.setText(ORIGINAL);
                    field.selectAll();
                    clipboard.setPrimaryClip(overflow);
                    assertTrue(field.onTextContextMenuItem(action));
                    assertOriginalSelection(field);
                    clipboard.setPrimaryClip(ClipData.newRawUri("fixture", Uri.parse(value)));
                    assertTrue(field.onTextContextMenuItem(action));
                    assertEquals(value, field.getText().toString());
                }
            } finally {
                if (before == null) clipboard.clearPrimaryClip();
                else clipboard.setPrimaryClip(before);
            }
            field.setText(ORIGINAL);
            field.selectAll();
            drop(field, ClipData.newRawUri("fixture", Uri.parse(value)));
            assertEquals(value, field.getText().toString());
        });
    }

    private static void assertOriginalSelection(EditText field) {
        assertEquals(ORIGINAL, field.getText().toString());
        assertEquals(0, field.getSelectionStart());
        assertEquals(ORIGINAL.length(), field.getSelectionEnd());
    }

    @Test public void nativeSameFieldDragAtLimitMovesExactlyOrRefusesWhole() throws Exception {
        final String exact = LongUrlEntryTest.segmented(65536);
        try (final var home = ActivityScenario.launch(MainActivity.class)) {
            checkDrag(home, R.id.home_field, exact);
        }
        try (final var visit = ActivityScenario.launch(VisitActivity.class)) {
            checkDrag(visit, R.id.visit_url, exact);
        }
        final String result;
        try (final var saved = edit(exact)) {
            result = checkDrag(saved, R.id.add_url, exact);
            if (result.equals(exact)) saved.onActivity(LongUrlCompoundTest::saveMetadata);
            else saved.onActivity(activity -> assertRefused(activity, result));
        }
        if (result.equals(exact)) assertSaved(exact);
        else {
            assertNull(UrlRecordDao.findByUrl(result));
            assertEquals("original", UrlRecordDao.findByUrl(exact).name);
        }
        assertNull(UrlRecordDao.findByUrl(exact.substring(0, 8) + exact.substring(12)));
    }

    // Mouse movement inside a selection starts Editor.startDragAndDrop with real local state.
    // A zero-size sibling witnesses the lifecycle without replacing any production listener.
    private static <A extends Activity> String checkDrag(ActivityScenario<A> scenario, int id,
                                                        String exact) throws Exception {
        final var started = new CountDownLatch(1);
        final var ended = new CountDownLatch(1);
        final var position = new float[4];
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        scenario.onActivity(activity -> {
            final EditText field = activity.findViewById(id);
            if (id != R.id.add_url) field.setText(exact);
            assertTrue(field.requestFocus());
            field.setSelection(8, 12);
            field.requestRectangleOnScreen(new Rect(0, 0, field.getWidth(), field.getHeight()), true);
            final var witness = new View(activity);
            activity.addContentView(witness, new ViewGroup.LayoutParams(0, 0));
            witness.setOnDragListener((view, event) -> {
                if (event.getAction() == DragEvent.ACTION_DRAG_STARTED && event.getLocalState() != null) {
                    started.countDown();
                    return true;
                }
                if (event.getAction() == DragEvent.ACTION_DRAG_ENDED) ended.countDown();
                return false;
            });
        });
        instrumentation.waitForIdleSync();
        scenario.onActivity(activity -> {
            final EditText field = activity.findViewById(id);
            final var visible = new Rect();
            final int[] location = new int[2];
            field.getLocationOnScreen(location);
            assertTrue(field.getLocalVisibleRect(visible));
            final float y = visible.centerY();
            final int[] offsets = {9, 11, 15};
            for (int i = 0; i < offsets.length; i++) {
                final float x = field.getTotalPaddingLeft() - field.getScrollX()
                        + field.getLayout().getPrimaryHorizontal(offsets[i]);
                assertTrue("Mouse point outside URL", visible.contains((int) x, (int) y));
                assertEquals(offsets[i], field.getOffsetForPosition(x, y));
                position[i] = location[0] + x;
            }
            position[3] = location[1] + y;
        });
        final long down = SystemClock.uptimeMillis();
        mouse(down, MotionEvent.ACTION_DOWN, position[0], position[3]);
        try {
            mouse(down, MotionEvent.ACTION_MOVE, position[1], position[3]);
            assertTrue("No native local drag started", started.await(5, TimeUnit.SECONDS));
            mouse(down, MotionEvent.ACTION_MOVE, position[2], position[3]);
            instrumentation.waitForIdleSync();
        } finally {
            mouse(down, MotionEvent.ACTION_UP, position[2], position[3]);
        }
        assertTrue("No native drag completion", ended.await(5, TimeUnit.SECONDS));
        final var result = new AtomicReference<String>();
        scenario.onActivity(activity -> {
            final EditText field = activity.findViewById(id);
            final String moved = exact.substring(0, 8) + exact.substring(12, 15)
                    + exact.substring(8, 12) + exact.substring(15);
            final String actual = field.getText().toString();
            assertTrue("Partial move: length " + actual.length(), exact.equals(actual) || moved.equals(actual));
            result.set(actual);
        });
        return result.get();
    }

    private static void mouse(long down, int action, float x, float y) {
        final var pointer = new MotionEvent.PointerProperties();
        pointer.id = 0;
        pointer.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        final var point = new MotionEvent.PointerCoords();
        point.x = x;
        point.y = y;
        point.pressure = action == MotionEvent.ACTION_UP ? 0 : 1;
        final var event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 1,
                new MotionEvent.PointerProperties[]{pointer}, new MotionEvent.PointerCoords[]{point},
                0, action == MotionEvent.ACTION_UP ? 0 : MotionEvent.BUTTON_PRIMARY, 1, 1, 0, 0,
                InputDevice.SOURCE_MOUSE, 0);
        try {
            assertTrue(InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .injectInputEvent(event, true));
        } finally {
            event.recycle();
        }
    }

    @Test public void legacyUndoRedoAndUndoAfterRefusalPreserveOriginalKey() {
        final String exact = LongUrlEntryTest.segmented(65540);
        final String missing = exact.substring(0, 30) + exact.substring(40);
        final String shortened = exact.substring(0, 30) + "r" + exact.substring(40);
        try (final var saved = edit(exact)) {
            saved.onActivity(activity -> {
                final EditText field = activity.findViewById(R.id.add_url);
                assertTrue(field.requestFocus());
                field.setSelection(30, 40);
                field.getText().replace(30, 40, "r");
                assertEquals(shortened, field.getText().toString());
                assertTrue(field.onTextContextMenuItem(android.R.id.undo));
                assertEquals(exact, field.getText().toString());
                assertEquals(30, field.getSelectionStart());
                assertTrue(field.onTextContextMenuItem(android.R.id.redo));
                assertEquals(shortened, field.getText().toString());
                assertEquals(31, field.getSelectionEnd());
                field.setSelection(30, 31);
                field.getText().replace(30, 31, "0123456789");
                assertEquals(shortened, field.getText().toString());
                final long now = SystemClock.uptimeMillis();
                assertTrue(field.onKeyShortcut(KeyEvent.KEYCODE_Z, new KeyEvent(now, now,
                        KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_Z, 0, KeyEvent.META_CTRL_ON)));
                assertEquals(exact, field.getText().toString());
                assertEquals(30, field.getSelectionStart());
                saveMetadata(activity);
            });
        }
        assertSaved(exact);
        assertNull(UrlRecordDao.findByUrl(missing));
        assertNull(UrlRecordDao.findByUrl(shortened));
    }

    @Test public void homeStateRetainsSelectionAndRoute() {
        try (final var home = ActivityScenario.launch(MainActivity.class)) {
            checkState(home, R.id.home_field);
        }
    }

    @Test public void visitStateRetainsSelectionAndRoute() {
        try (final var visit = ActivityScenario.launch(VisitActivity.class)) {
            checkState(visit, R.id.visit_url);
        }
    }

    @Test public void bookmarkStateRetainsSelectionDraftAndOriginalKey() {
        try (final var saved = edit(ORIGINAL)) {
            checkState(saved, R.id.add_url);
            assertEquals("original", UrlRecordDao.findByUrl(ORIGINAL).name);
            saved.onActivity(activity -> assertRefused(activity, large(4)));
        }
        assertEquals("original", UrlRecordDao.findByUrl(ORIGINAL).name);
        assertNull(UrlRecordDao.findByUrl(large(4)));
    }

    private static void assertRefused(AddressBookDetailActivity activity, String draft) {
        assertFalse(activity.findViewById(R.id.add_save).isEnabled());
        assertEquals(activity.getString(R.string.editor_url_limit),
                activity.<android.widget.TextView>findViewById(R.id.add_save_reason).getText().toString());
        saveMetadata(activity); // Exercise the listener directly despite disabled presentation.
        assertFalse(activity.isFinishing());
        assertEquals(draft, activity.<EditText>findViewById(R.id.add_url).getText().toString());
        assertEquals("edited", activity.<EditText>findViewById(R.id.add_name).getText().toString());
    }

    private static String large(int index) {
        final String value = LongUrlEntryTest.segmented(65536);
        return value.replace("page-123", "page-12" + index);
    }

    private static <A extends Activity> void checkState(ActivityScenario<A> scenario, int id) {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final int route = SharedPreferencesUtils.isAppUseTor(instrumentation.getTargetContext())
                ? R.id.visit_route_direct : R.id.visit_route_tor;
        scenario.onActivity(activity -> {
            final EditText field = activity.findViewById(id);
            for (int i = 0; i < 5; i++) {
                final String value = large(i);
                assertEquals(65536, value.length());
                field.getText().replace(0, field.length(), value);
                assertEquals(value, field.getText().toString());
            }
            if (id == R.id.home_field) activity.findViewById(R.id.home_route_toggle).performClick();
            if (id != R.id.add_url) {
                activity.findViewById(route).performClick();
                assertTrue(((Checkable) activity.findViewById(route)).isChecked());
            }
            assertTrue(field.requestFocus());
            field.setSelection(30, 40);
            final var state = new Bundle();
            instrumentation.callActivityOnSaveInstanceState(activity, state);
            final var parcel = Parcel.obtain();
            try {
                parcel.writeBundle(state);
                final int size = parcel.dataSize();
                Log.i("LongUrlCompound", activity.getClass().getSimpleName() + " stateBytes=" + size);
                assertTrue("Activity state alone reaches Binder capacity: " + size, size < 1024 * 1024);
            } finally {
                parcel.recycle();
            }
        });
        scenario.moveToState(Lifecycle.State.CREATED);
        scenario.moveToState(Lifecycle.State.RESUMED);
        assertRestored(scenario, id, route);
        scenario.recreate();
        assertRestored(scenario, id, route);
    }

    private static <A extends Activity> void assertRestored(ActivityScenario<A> scenario, int id, int route) {
        scenario.onActivity(activity -> {
            final EditText field = activity.findViewById(id);
            assertEquals(large(4), field.getText().toString());
            assertEquals(30, field.getSelectionStart());
            assertEquals(40, field.getSelectionEnd());
            if (id != R.id.add_url) assertTrue(((Checkable) activity.findViewById(route)).isChecked());
        });
    }
}
