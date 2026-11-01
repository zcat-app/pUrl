package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import java.lang.reflect.Field;
import static org.junit.Assert.*;

/**
 * P-054 Home entry contract into the real PrivateLibraryActivity (host only). The native engines are absent, so the real session starts
 * UNAVAILABLE; as in ActualLibraryStatesHostTest this TEST-ONLY harness sets the session's presentation state with synthetic ids and
 * lets the real Activity rebuild its real rows. No native readiness, storage, transfer or route is exercised or claimed.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualHomeLibraryEntryHostTest {
    private static Object get(Object target, String name) throws Exception {
        final Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(target);
    }
    private static void put(Object target, String name, Object value) throws Exception {
        final Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value);
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object constant(Class<?> owner, String enumName, String value) throws Exception {
        return Enum.valueOf((Class<Enum>) Class.forName(owner.getName() + "$" + enumName), value);
    }
    private ActivityController<PrivateLibraryActivity> open(Application application, Intent intent) throws Exception {
        // The previous real session closes asynchronously; retry until the singleton is free again.
        for (int attempt = 0; attempt < 300; attempt++) {
            final var controller = Robolectric.buildActivity(PrivateLibraryActivity.class, intent).setup();
            if (get(controller.get(), "session") != null) return controller;
            controller.pause().stop().destroy(); ShadowLooper.idleMainLooper(); Thread.sleep(20);
        }
        throw new AssertionError("session never became available");
    }
    private static void settleUnavailable(Object session) throws Exception {
        for (int i = 0; i < 200 && !"UNAVAILABLE".equals(String.valueOf(get(session, "state"))); i++) { ShadowLooper.idleMainLooper(); Thread.sleep(10); }
        assertEquals("the host session settles to its UNAVAILABLE baseline", "UNAVAILABLE", String.valueOf(get(session, "state")));
    }
    private static void retire(Object session) throws Exception {
        put(session, "liveRunning", false); put(session, "liveDone", false); put(session, "liveReceive", false); put(session, "busy", false);
        put(session, "state", constant(session.getClass(), "State", "UNAVAILABLE"));
    }
    private static void select(Appearance.Skin skin) {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }

    /**
     * N-c: Home's RECEIVE_LIVE entry is offered only at the FIRST non-busy result. When that result is not the idle library (here UNAVAILABLE),
     * the entry is consumed without opening anything, so a LATER idle library state (a return from a review, a refresh) can never pop Receive.
     */
    @Test public void receiveEntryIsConsumedByTheFirstIdleResultWhateverItIs() throws Exception {
        select(Appearance.Skin.ZORRO);
        final Application application = ApplicationProvider.getApplicationContext();
        final var controller = open(application, new Intent(application, PrivateLibraryActivity.class).putExtra(PrivateLibraryActivity.RECEIVE_LIVE, true));
        final Object session = get(controller.get(), "session");
        try {
            settleUnavailable(session);
            ShadowLooper.idleMainLooper();
            assertFalse("the entry is consumed by the first non-busy (unavailable) result", (Boolean) get(controller.get(), "receiveEntry"));
            // a later idle LIBRARY render must not start Receive
            put(session, "items", java.util.List.of());
            put(session, "busy", false);
            put(session, "state", constant(session.getClass(), "State", "LIBRARY"));
            final var render = PrivateLibraryActivity.class.getDeclaredMethod("render"); render.setAccessible(true);
            render.invoke(controller.get());
            assertEquals("a later library state stays the library", "LIBRARY", String.valueOf(get(session, "state")));
            assertFalse(controller.get().isFinishing());
        } finally { retire(session); controller.pause().stop().destroy(); }
    }

    /**
     * Positive first-idle path: the fresh RECEIVE_LIVE launch is still pending when the owner reports its first non-busy LIBRARY. That one render
     * consumes the entry and opens the existing Receive setup through the session (state LIVE, receive direction) without starting a transfer
     * or any network action: nothing is running, no code exists and the consent is unchecked.
     */
    @Test public void receiveEntryOpensReceiveSetupAtTheFirstIdleLibraryWithoutStartingAnything() throws Exception {
        select(Appearance.Skin.CLEAR);
        final Application application = ApplicationProvider.getApplicationContext();
        PrivateLibrarySession session = null;
        ActivityController<PrivateLibraryActivity> controller = null;
        for (int attempt = 0; attempt < 300 && session == null; attempt++) {
            controller = Robolectric.buildActivity(PrivateLibraryActivity.class, new Intent(application, PrivateLibraryActivity.class).putExtra(PrivateLibraryActivity.RECEIVE_LIVE, true)).create();
            session = (PrivateLibrarySession) get(controller.get(), "session");
            if (session == null) { controller.pause().stop().destroy(); ShadowLooper.idleMainLooper(); Thread.sleep(20); }
        }
        assertNotNull(session);
        try {
            assertTrue("a fresh launch holds the entry", (Boolean) get(controller.get(), "receiveEntry"));
            // The owner's first non-busy result is the idle library.
            session.items = java.util.List.of(); session.busy = false; session.notice = PrivateLibrarySession.Notice.NONE;
            session.state = PrivateLibrarySession.State.LIBRARY;
            final var render = PrivateLibraryActivity.class.getDeclaredMethod("render");             render.setAccessible(true); render.invoke(controller.get());
            assertFalse("that first idle result consumes the entry", (Boolean) get(controller.get(), "receiveEntry"));
            assertEquals(PrivateLibrarySession.State.LIVE, session.state);
            assertTrue("Receive direction", session.liveReceive);
            assertFalse("nothing is running", session.liveRunning);
            assertFalse("no consent is implied", session.liveConsent);
            assertEquals("no code exists", "", session.liveCode);
            // Draw the screen the entry opened without idling the looper: the host owner's own UNAVAILABLE result is still queued behind it.
            render.invoke(controller.get());
            final View content = controller.get().findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(3000, View.MeasureSpec.EXACTLY));
            content.layout(0, 0, 822, 3000);
            final androidx.recyclerview.widget.RecyclerView list = controller.get().findViewById(R.id.library_rows);
            assertNotNull("the real Receive setup is on screen (adapter " + (list.getAdapter() == null ? -1 : list.getAdapter().getItemCount()) + ", children " + list.getChildCount()
                    + ", state " + session.state + ", size " + list.getWidth() + "x" + list.getHeight() + ")", controller.get().findViewById(R.id.live_start));
        } finally { retire(session); controller.pause().stop().destroy(); }
    }

    /** The entry never replays after recreation (no fresh launch state). */
    @Test public void receiveEntryIsNotReplayedAfterRecreation() throws Exception {
        select(Appearance.Skin.ZORRO);
        final Application application = ApplicationProvider.getApplicationContext();
        final var controller = open(application, new Intent(application, PrivateLibraryActivity.class).putExtra(PrivateLibraryActivity.RECEIVE_LIVE, true));
        final Object session = get(controller.get(), "session");
        try {
            settleUnavailable(session);
            controller.recreate();
            assertFalse((Boolean) get(controller.get(), "receiveEntry"));
        } finally { retire(session); controller.pause().stop().destroy(); }
    }

    /**
     * N-b functional path: the Library the Zorro tile enters (live Receive, pre-start) offers the joined Send|Receive control; its Send segment runs
     * the real callback (leave live, back to the idle library) and opens the existing kept-item chooser with one real row per kept item, from which
     * nothing is selected or sent automatically. Cancel returns to the idle library without starting anything.
     */
    @Test public void zorroPrestartSendSegmentLeavesLiveAndOpensTheExistingKeptItemChooser() throws Exception {
        select(Appearance.Skin.ZORRO);
        final Application application = ApplicationProvider.getApplicationContext();
        final var controller = open(application, new Intent(application, PrivateLibraryActivity.class));
        final Object session = get(controller.get(), "session");
        try {
            settleUnavailable(session);
            final Class<?> type = session.getClass();
            final var post = new OwnedLibraryClient.Item(7, OwnedLibraryClient.Kind.SELECTED_POST, 48211, new byte[32]);
            final var raw = new OwnedLibraryClient.Item(9, OwnedLibraryClient.Kind.RAW_PAGE, 1794791, new byte[32]);
            put(session, "busy", false);
            put(session, "items", java.util.List.of(post, raw));
            put(session, "status", new OwnedLibraryClient.Status(post.length() + raw.length(), 0, 2, 0, false));
            put(session, "notice", constant(type, "Notice", "NONE"));
            put(session, "liveReturn", constant(type, "State", "LIBRARY"));
            type.getDeclaredField("liveReceive").setBoolean(session, true);
            put(session, "liveServers", SharingServerConfig.official());
            put(session, "liveCode", "");
            put(session, "state", constant(type, "State", "LIVE"));
            controller.recreate();
            final View send = controller.get().findViewById(R.id.live_direction_send), receive = controller.get().findViewById(R.id.live_direction_receive);
            assertNotNull("the pre-start screen has the joined Send segment", send);
            assertNotNull("and the Receive segment", receive);
            assertTrue("Receive is the selected direction", receive.isSelected());
            assertTrue(send.performClick());
            ShadowLooper.idleMainLooper();
            assertEquals("the Send callback left live mode through the session", "LIBRARY", String.valueOf(get(session, "state")));
            final android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull("the existing chooser shows", dialog);
            assertTrue(dialog.isShowing());
            assertEquals("one real row per kept item", 2, count(dialog.getWindow().getDecorView()));
            assertEquals("choosing nothing selects nothing", "LIBRARY", String.valueOf(get(session, "state")));
            ((androidx.appcompat.app.AlertDialog) dialog).getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick();
            ShadowLooper.idleMainLooper();
            assertEquals("Cancel keeps the idle library", "LIBRARY", String.valueOf(get(session, "state")));
        } finally { retire(session); controller.pause().stop().destroy(); }
    }
    private static int count(View view) {
        int found = view.getId() == R.id.library_item ? 1 : 0;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) found += count(group.getChildAt(i));
        return found;
    }
}
