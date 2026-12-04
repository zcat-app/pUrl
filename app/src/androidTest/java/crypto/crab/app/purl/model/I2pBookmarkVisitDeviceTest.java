package crypto.crab.app.purl.model;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import org.junit.Before;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import io.realm.Realm;
import io.realm.RealmConfiguration;

/** Actual bookmark button dispatch; isolated production schema. Does not start an I2P router. */
@RunWith(AndroidJUnit4.class)
public final class I2pBookmarkVisitDeviceTest {
    private static final String URL = "http://purl-unmapped.i2p/a?q=%2f#saved";
    private Context context;
    private File directory;
    private RealmConfiguration previous, fixture;
    private boolean oldJs;
    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context); SharedPreferencesUtils.setAppUseJavascript(context, false);
        directory = Files.createTempDirectory(context.getCacheDir().toPath(), "i2p-bookmark-visit-").toFile();
        previous = Realm.getDefaultConfiguration(); fixture = AddressBookDatabase.configuration(directory, "fixture.realm");
        Realm.setDefaultConfiguration(fixture);
        final var record = new UrlRecord(); record.url = URL; record.name = "Owned I2P bookmark";
        record.topic = "fixture"; record.description = "local-only"; record.timestamp = 17;
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record));
    }
    @After public void after() {
        Realm.setDefaultConfiguration(previous);
        if (fixture != null) Realm.deleteRealm(fixture);
        if (directory != null) {
            final var files = directory.listFiles(); if (files != null) for (final var file : files) file.delete();
            directory.delete();
        }
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
    }
    @Test public void actualBookmarkVisitOpensFixedI2pViewerAndPreservesLocalRecordAndTorChoice() throws Exception {
        final boolean tor = SharedPreferencesUtils.isAppUseTor(context);
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var monitor = instrumentation.addMonitor(I2pVisitActivity.class.getName(), null, false);
        final var child = new AtomicReference<I2pVisitActivity>();
        final var parent = new AtomicReference<AddressBookDetailActivity>();
        final var intent = new Intent(context, AddressBookDetailActivity.class)
                .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, URL)
                .putExtra(AddressBookDetailActivity.EDIT_EXISTING, true);
        try (final var scenario = ActivityScenario.<AddressBookDetailActivity>launch(intent);
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            try {
                BoundedActivityAction.onActivity(scenario, editor -> {
                    parent.set(editor);
                    assertTrue(editor.findViewById(R.id.add_visit).performClick());
                });
                child.set((I2pVisitActivity) instrumentation.waitForMonitorWithTimeout(monitor, 5000));
                assertNotNull("Bookmark Visit must select the actual I2P host", child.get());
                awaitLaidOutPreparation(scenario, child.get());
                BoundedActivityAction.onActivity(scenario, editor -> {
                    final var viewer = child.get();
                    assertEquals(URL, viewer.getIntent().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                    final View load = viewer.findViewById(R.id.i2p_visit_load);
                    assertFalse("The mounted Load action is disabled before Start", load.isEnabled());
                    assertFalse("The unavailable Load action stays out of the initial preparation view", load.isShown());
                    final TextView stage = viewer.findViewById(R.id.private_viewer_route_status);
                    assertTrue("The visible I2P route status is in the status strip", stage != null && stage.isShown());
                    assertEquals(viewer.getString(R.string.i2p_visit_not_started).replaceFirst("^◇ ", ""),
                            stage.getText().toString());
                    final TextView address = viewer.findViewById(R.id.web_url);
                    if (!address.isShown()) assertTrue(viewer.findViewById(R.id.viewer_header_text).performClick());
                    assertTrue(address.isShown());
                    assertEquals(URL, address.getText().toString());
                    assertEquals(tor, SharedPreferencesUtils.isAppUseTor(context));
                    final var saved = UrlRecordDao.findByUrl(URL);
                    assertNotNull(saved);
                    assertEquals(URL, saved.url);
                    assertEquals("Owned I2P bookmark", saved.name);
                    assertEquals("fixture", saved.topic);
                    assertEquals("local-only", saved.description);
                    assertEquals(17L, saved.timestamp);
                });
            } finally {
                try {
                    if (child.get() != null) awaitChildDestructionAndParentResume(scenario, parent.get(), child.get());
                } finally { instrumentation.removeMonitor(monitor); }
            }
        }
        assertNotNull("Actual bookmark parent remains identified", parent.get());
        assertTrue("Scenario close destroys the actual bookmark parent", parent.get().isDestroyed());
    }

    private static void awaitLaidOutPreparation(ActivityScenario<AddressBookDetailActivity> scenario,
                                                I2pVisitActivity child) {
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        final var ready = new AtomicBoolean();
        do {
            BoundedActivityAction.onActivity(scenario, parent -> {
                // The first focused frame already binds the route strip. The real controls mount after it.
                final TextView stage = child.findViewById(R.id.private_viewer_route_status);
                final View start = child.findViewById(R.id.i2p_visit_start);
                final View load = child.findViewById(R.id.i2p_visit_load);
                ready.set(laidOut(stage) && stage.length() > 0
                        && laidOut(start) && start.hasOnClickListeners()
                        && load != null && load.hasOnClickListeners());
            });
            if (ready.get()) return;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("The original I2P child must lay out its route status and bound preparation controls");
    }

    private static boolean laidOut(View view) {
        return view != null && view.isShown() && view.isLaidOut() && view.getWidth() > 0 && view.getHeight() > 0;
    }

    private static void awaitChildDestructionAndParentResume(
            ActivityScenario<AddressBookDetailActivity> scenario, AddressBookDetailActivity parent,
            I2pVisitActivity child) throws Exception {
        final var settled = new CountDownLatch(1);
        final var lifecycle = ActivityLifecycleMonitorRegistry.getInstance();
        final ActivityLifecycleCallback observer = (changed, stage) -> {
            if ((changed == child || changed == parent) && child.isDestroyed()
                    && lifecycle.getLifecycleStageOf(child) == Stage.DESTROYED
                    && !parent.isFinishing() && !parent.isDestroyed()
                    && lifecycle.getLifecycleStageOf(parent) == Stage.RESUMED) settled.countDown();
        };
        try {
            BoundedActivityAction.onActivity(scenario, editor -> {
                assertSame("Exact bookmark parent", parent, editor);
                lifecycle.addLifecycleCallback(observer);
                if (!child.isDestroyed() && !child.isFinishing()) child.finish();
                observer.onActivityLifecycleChanged(editor, lifecycle.getLifecycleStageOf(editor));
            });
            assertTrue("Actual child destruction and parent resume precede parent finish",
                    settled.await(5, TimeUnit.SECONDS));
            BoundedActivityAction.onActivity(scenario, editor -> {
                assertSame(parent, editor);
                assertTrue("Exact I2P child is destroyed", child.isDestroyed());
                assertEquals(Stage.DESTROYED, lifecycle.getLifecycleStageOf(child));
                assertFalse(editor.isFinishing()); assertFalse(editor.isDestroyed());
                assertEquals(Stage.RESUMED, lifecycle.getLifecycleStageOf(editor));
            });
        } finally {
            BoundedActivityAction.onActivity(scenario, editor -> lifecycle.removeLifecycleCallback(observer));
        }
    }
}
