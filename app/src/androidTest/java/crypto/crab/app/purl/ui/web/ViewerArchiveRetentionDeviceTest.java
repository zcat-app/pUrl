package crypto.crab.app.purl.ui.web;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.tor.IsolatedTorProbe;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Actual import/render/recreation; deliberately lost receipt is not an OS process-kill test. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class ViewerArchiveRetentionDeviceTest {
    private static final String ONION = "http://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/child?exact=1#saved";
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private NativeFormProxyCoordinator previous, coordinator;
    private TorFixtureController tor;
    private final AtomicInteger childRequests = new AtomicInteger(), destroys = new AtomicInteger();
    private final List<ActivityScenario<WebActivity>> scenarios = new ArrayList<>();
    private final List<String> childObservations = java.util.Collections.synchronizedList(new ArrayList<>());
    private final AtomicReference<AssertionError> childFixtureFailure = new AtomicReference<>();
    private final List<File> sources = new ArrayList<>();
    private final List<android.app.Instrumentation.ActivityMonitor> monitors = new ArrayList<>();

    @Before public void before() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context); oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false); SharedPreferencesUtils.setAppUseJavascript(context, true);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false); provider("reset");
        onMain(() -> { previous=NativeFormProxyCoordinator.getInstance(context);
            assertEquals("Fixture may only replace an idle process coordinator",NativeFormProxyCoordinator.Availability.IDLE,previous.availability());
            NativeFormProxyCoordinator.setInstanceForTests(null); });
    }

    @After public void after() throws Exception {
        WebViewExportActivity.deferArchiveAcceptanceForTests = false;
        WebViewExportActivity.omitArchiveRetentionForTests = false;
        WebActivity.deferChildLaunchForTests = false;
        List<Throwable> failures=new ArrayList<>();
        for(var scenario:new ArrayList<>(scenarios)) attemptCleanup(failures,() -> closeScenario(scenario));
        if(coordinator!=null) attemptCleanup(failures,() -> awaitState(() -> onMainRead(() ->
                coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE),"Proxy drain",false));
        attemptCleanup(failures,this::assertChildFixtureHealthy);
        WebActivity.afterRendererDestroyForTests = null;
        WebActivity.beforeArchiveChildLaunchForTests = null;
        for(var monitor:monitors) attemptCleanup(failures,() -> InstrumentationRegistry.getInstrumentation().removeMonitor(monitor));
        attemptCleanup(failures,() -> onMain(() -> NativeFormProxyCoordinator.setInstanceForTests(previous)));
        if(tor!=null) attemptCleanup(failures,tor::close);
        attemptCleanup(failures,() -> provider("release"));
        for(File source:sources) attemptCleanup(failures,() -> Files.deleteIfExists(source.toPath()));
        attemptCleanup(failures,() -> SharedPreferencesUtils.setAppUseTor(context,oldTor));
        attemptCleanup(failures,() -> SharedPreferencesUtils.setAppUseJavascript(context,oldJs));
        attemptCleanup(failures,() -> SharedPreferencesUtils.setAppUseSafeBrowsing(context,oldSafe));
        throwCleanupFailures(failures);
    }

    @Test public void readyCandidateCancellationRetainsExactAAndItsIndexAcrossActualRecreation() throws Exception {
        ActivityScenario<WebActivity> viewer=launch();
        select(viewer,ArchiveTransferProvider.uri("import")); title(viewer,"archive-probe");
        ArchiveSnapshotSession.Snapshot a=read(viewer,WebActivity::archiveSnapshotForTests);
        assertNotNull(a); byte[] exact=Files.readAllBytes(a.file.toPath());
        assertArrayEquals(ArchiveResearchProvider.bytes(true),exact);
        List<String> urls=index(a); int opened=provider("status").getInt("opened");
        File b=file("<html><title>CANDIDATE_B</title><a href='https://b.invalid/different'>B</a></html>");
        WebViewExportActivity.deferArchiveAcceptanceForTests=true;
        select(viewer,Uri.fromFile(b));
        await(() -> read(viewer,WebViewExportActivity::archiveCandidateReadyForTests),"Candidate B fully copied and indexed before UI acceptance");
        assertSame("Worker preparation cannot replace accepted A",a,read(viewer,WebActivity::archiveSnapshotForTests));
        BoundedActivityAction.onActivity(viewer,activity -> {
            Dialog progress=transferDialog(activity); assertNotNull(progress);
            assertTrue(progress.findViewById(R.id.info_close).performClick());
        });
        WebViewExportActivity.deferArchiveAcceptanceForTests=false;
        assertSame(a,read(viewer,WebActivity::archiveSnapshotForTests));
        WebView old=read(viewer,ViewerArchiveRetentionDeviceTest::web);
        AtomicReference<WebView> destroyed=new AtomicReference<>();
        List<ArchiveSnapshotOwners.Reader> exactReaders=read(viewer,activity -> {
            Object renderer=field(WebActivity.class,activity,"renderer");
            @SuppressWarnings("unchecked") List<ArchiveSnapshotOwners.Reader> readers=(List<ArchiveSnapshotOwners.Reader>)field(renderer.getClass(),renderer,"readers");
            return new ArrayList<>(readers);
        });
        assertEquals("One renderer reader for exact accepted A",1,exactReaders.size());
        assertSame(a,exactReaders.get(0).snapshot());
        AtomicReference<Boolean> exactReaderLiveAtDestroy=new AtomicReference<>();
        WebActivity.afterRendererDestroyForTests=view -> { destroyed.set(view);
            exactReaderLiveAtDestroy.set(!(Boolean)field(exactReaders.get(0).getClass(),exactReaders.get(0),"released")); };
        viewer.recreate(); title(viewer,"archive-probe");
        assertSame("Actual old WebView destroy completed",old,destroyed.get());
        assertEquals("Actual renderer destruction precedes its exact A Reader release",Boolean.TRUE,exactReaderLiveAtDestroy.get());
        assertEquals("Old exact reader releases after completed destruction",Boolean.TRUE,field(exactReaders.get(0).getClass(),exactReaders.get(0),"released"));
        assertNotSame(old,read(viewer,ViewerArchiveRetentionDeviceTest::web));
        ArchiveSnapshotSession.Snapshot retained=read(viewer,WebActivity::archiveSnapshotForTests);
        assertSame("Custom nonconfiguration receipt retains the exact immutable metadata",a,retained);
        assertArrayEquals(exact,Files.readAllBytes(retained.file.toPath())); assertEquals(urls,index(retained));
        assertEquals("Reconstruction never reopens source provider",opened,provider("status").getInt("opened"));
        assertSnapshotSettings(viewer); assertEquals(0,childRequests.get());
    }

    @Test public void recreationWhileReadyBCancelsBAndRetainsAWithoutProviderReplay() throws Exception {
        ActivityScenario<WebActivity> viewer=launch();
        File aSource=file("<html><title>COMMITTED_A</title><a href='https://a.invalid/exact'>A</a></html>");
        select(viewer,Uri.fromFile(aSource)); title(viewer,"COMMITTED_A");
        ArchiveSnapshotSession.Snapshot a=read(viewer,WebActivity::archiveSnapshotForTests);
        byte[] bytes=Files.readAllBytes(a.file.toPath());
        WebViewExportActivity.deferArchiveAcceptanceForTests=true;
        select(viewer,ArchiveTransferProvider.uri("import"));
        await(() -> read(viewer,WebViewExportActivity::archiveCandidateReadyForTests),"Ready content candidate B");
        int opened=provider("status").getInt("opened"); viewer.recreate();
        WebViewExportActivity.deferArchiveAcceptanceForTests=false;
        title(viewer,"COMMITTED_A");
        assertSame(a,read(viewer,WebActivity::archiveSnapshotForTests));
        assertArrayEquals(bytes,Files.readAllBytes(a.file.toPath()));
        assertEquals(List.of("https://a.invalid/exact"),index(a));
        assertEquals(opened,provider("status").getInt("opened"));
    }

    @Test public void savedBundleWithoutRetainedReceiptRequiresImportAgainAndCannotAutoload() throws Exception {
        final ActivityScenario<WebActivity> viewer = launch();
        final Uri source = ArchiveTransferProvider.uri("raw-links");
        select(viewer, source);
        title(viewer, "archive-probe");
        final var original = read(viewer, WebActivity::archiveSnapshotForTests);
        assertNotNull(original);
        final byte[] exact = Files.readAllBytes(original.file.toPath());
        final List<String> expectedLinks = List.of("https://purl.invalid/fixture");
        assertEquals(expectedLinks, index(original));
        final int opened = provider("status").getInt("opened");
        assertEquals(1, opened);
        final WebView oldRenderer = read(viewer, ViewerArchiveRetentionDeviceTest::web);
        final var destroyed = new AtomicReference<WebView>();
        WebActivity.afterRendererDestroyForTests = destroyed::set;
        WebViewExportActivity.omitArchiveRetentionForTests = true;
        try {
            viewer.recreate();
        } finally {
            WebViewExportActivity.omitArchiveRetentionForTests = false;
            WebActivity.afterRendererDestroyForTests = null;
        }
        assertSame("The renderer of the lost snapshot was destroyed", oldRenderer, destroyed.get());
        await(() -> read(viewer, activity -> {
            final TextView message = activity.findViewById(R.id.archive_recovery_status);
            return message.isShown() && activity.getString(R.string.archive_import_again)
                    .contentEquals(message.getText());
        }), "Visible saved-state import-again recovery");
        assertNull(read(viewer, WebActivity::archiveSnapshotForTests));
        assertEquals(opened, provider("status").getInt("opened"));
        assertEquals("Lost process authority never visits", 0, childRequests.get());
        assertTrue("Lost receipt may only show an empty renderer", read(viewer, activity ->
                !activity.hasRendererForTests() || web(activity).getUrl() == null
                        || "about:blank".equals(web(activity).getUrl())));

        // Route the actual Import again picker launch to a synthetic document selection.
        final var filter = new IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        filter.addCategory(Intent.CATEGORY_OPENABLE);
        filter.addDataType("*/*");
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var picker = instrumentation.addMonitor(filter,
                new android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_OK,
                        new Intent().setData(source)), true);
        try {
            BoundedActivityAction.onActivity(viewer, activity -> {
                final View importAgain = activity.findViewById(R.id.archive_import_again);
                assertTrue(importAgain.isShown());
                assertTrue(importAgain.performClick());
            });
            title(viewer, "archive-probe");
            assertEquals("Exactly one explicit document selection", 1, picker.getHits());
            assertEquals("Only explicit reselection reopens the provider", opened + 1,
                    provider("status").getInt("opened"));
            final var reimported = read(viewer, WebActivity::archiveSnapshotForTests);
            assertNotNull(reimported);
            assertNotSame(original, reimported);
            assertArrayEquals(exact, Files.readAllBytes(reimported.file.toPath()));
            assertEquals(expectedLinks, index(reimported));
            assertSnapshotSettings(viewer);
            assertEquals(0, childRequests.get());
        } finally {
            instrumentation.removeMonitor(picker);
        }
    }

    @Test public void localRecreationWithTorUnavailableDoesNotWaitForOrBootstrapRecovery() throws Exception {
        controlledTor(); tor.markUnavailable(); SharedPreferencesUtils.setAppUseTor(context,true);
        long generation=tor.controller().snapshot().generation;
        ActivityScenario<WebActivity> viewer=launch();
        select(viewer,ArchiveTransferProvider.uri("import")); title(viewer,"archive-probe");
        viewer.recreate(); title(viewer,"archive-probe");
        assertEquals(crypto.crab.app.purl.tor.TorController.State.FAILED,tor.controller().snapshot().state);
        assertEquals(generation,tor.controller().snapshot().generation);
        assertSnapshotSettings(viewer); assertEquals(0,childRequests.get());
    }

    @Test public void differentRouteSuspendsDestroyedParentThenCurrentChildUsesReceiptAndLocalRecovery() throws Exception {
        controlledTor(); SharedPreferencesUtils.setAppUseJavascript(context,false);
        ActivityScenario<WebActivity> parent=archiveWithOnionLink();
        ArchiveSnapshotSession.Snapshot a=read(parent,WebActivity::archiveSnapshotForTests);
        byte[] exact=Files.readAllBytes(a.file.toPath());
        WebView old=read(parent,ViewerArchiveRetentionDeviceTest::web);
        WebActivity.afterRendererDestroyForTests=destroyed -> { if(destroyed==old) destroys.incrementAndGet(); };
        WebActivity.deferChildLaunchForTests=true;
        confirm(parent);
        await(() -> read(parent,WebActivity::hasPendingArchiveChildForTests),"Confirmed current child operation held");
        await(() -> !read(parent,WebActivity::hasRendererForTests),"Parent renderer suspended");
        assertEquals("Actual WebView destroy completed before child admission",1,destroys.get());
        assertTrue(a.file.exists()); assertArrayEquals(exact,Files.readAllBytes(a.file.toPath()));
        assertEquals(0,childRequests.get());
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        var monitor=instrumentation.addMonitor(ArchiveOnlineActivity.class.getName(),null,false);
        WebActivity child=null; Throwable primary=null;
        try {
            WebActivity.deferChildLaunchForTests=false;
            BoundedActivityAction.onActivity(parent,WebActivity::continueArchiveChildForTests);
            child=(WebActivity)instrumentation.waitForMonitorWithTimeout(monitor,10000); assertNotNull("Actual child Activity",child);
            WebActivity shown=child;
            await(() -> childRequests.get()==1,"One fresh child GET through exact controlled transport");
            await(() -> onMainRead(() -> shown.hasRendererForTests() && "ONION_CHILD".equals(web(shown).getTitle())),"Child actual renderer");
            assertEquals(1,destroys.get());
            await(() -> onMainRead(() -> {
                final TorWarningLead notice=shown.findViewById(R.id.tor_privacy_notice);
                if(!notice.isShown() || notice.getWidth()<=0 || notice.getHeight()<=0 || notice.isLayoutRequested()) return false;
                ViewerDeviceDisclosures.assertTorLead(shown, notice);
                assertEquals(shown.getString(R.string.tor_network_privacy_limits),notice.getContentDescription().toString());
                notice.requestRectangleOnScreen(new android.graphics.Rect(0,0,notice.getWidth(),notice.getHeight()),true);
                final var rectangle=new android.graphics.Rect(); return notice.getGlobalVisibleRect(rectangle) && rectangle.width()>0 && rectangle.height()>0;
            }),"Archive-launched Tor child has a reachable privacy banner");
            onMain(() -> assertTrue(shown.findViewById(R.id.tor_privacy_notice).performClick()));
            await(() -> onMainRead(() -> {
                final TextView warning=shown.findViewById(R.id.viewer_privacy_full);
                assertEquals(shown.getString(R.string.tor_network_privacy_limits),warning.getText().toString());
                if(!warning.isShown() || warning.getWidth()<=0 || warning.getHeight()<=0) return false;
                warning.requestRectangleOnScreen(new android.graphics.Rect(0,0,warning.getWidth(),warning.getHeight()),true);
                final var rectangle=new android.graphics.Rect(); return warning.getGlobalVisibleRect(rectangle) && !rectangle.isEmpty();
            }),"The child banner opens Details with the complete original Tor warning");
            onMain(() -> assertTrue(shown.findViewById(R.id.viewer_details_close).performClick()));
            assertEquals("Viewing notice adds no destination request",1,childRequests.get());
            long childGeneration=tor.controller().snapshot().generation;
            WebActivity exactParent=read(parent,aParent -> aParent); int parentTask=exactParent.getTaskId();
            WebView exactChild=onMainRead(() -> web(shown));
            NativeFormProxyCoordinator.RouteLease childLease=onMainRead(() -> childLease(exactChild));
            assertNotNull(childLease); assertTrue(childLease.isCurrent());
            List<String> exactIndex=index(a); int providerOpened=provider("status").getInt("opened");
            BoundedActivityAction.onActivity(parent,ignored -> shown.startActivity(new Intent(shown,WebActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
            awaitParentForeground(parent,parentTask);
            BoundedActivityAction.onActivity(parent,aParent -> {
                assertSame("Reordering preserves the existing parent",exactParent,aParent); assertEquals(parentTask,aParent.getTaskId());
                assertEquals(parentTask,shown.getTaskId());
                assertFalse(shown.isDestroyed()); assertTrue(shown.hasRendererForTests()); assertSame(exactChild,web(shown));
                assertEquals(NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION,memberIdentity(exactChild));
                assertFalse("Paused child's per-navigation lease is revoked while member still owns route",childLease.isCurrent());
                android.util.Log.i("P049ViewerFixture","reorderedParent "+activityDiagnostic(aParent)+" child "+activityDiagnostic(shown));
            });
            assertEquals("Actual reorder cannot replay child visit",1,childRequests.get());
            parent.recreate(); awaitParentForeground(parent,parentTask);
            assertSame("Parent custom retention survives actual recreation with another route owned",a,read(parent,WebActivity::archiveSnapshotForTests));
            assertArrayEquals(exact,Files.readAllBytes(a.file.toPath())); assertEquals(exactIndex,index(a));
            assertEquals("Parent reconstruction never reopens provider",providerOpened,provider("status").getInt("opened"));
            assertEquals(childGeneration,tor.controller().snapshot().generation);
            BoundedActivityAction.onActivity(parent,aParent -> {
                assertNotSame("Framework actually replaced foreground parent",exactParent,aParent);
                assertEquals(parentTask,aParent.getTaskId()); assertTrue(aParent.hasWindowFocus());
                assertFalse(shown.isDestroyed()); assertSame(exactChild,web(shown));
                assertEquals(NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION,memberIdentity(exactChild));
                assertFalse(childLease.isCurrent());
            });
            assertEquals("No automatic parent renderer reacquisition while child owns Tor",false,read(parent,WebActivity::hasRendererForTests));
            ArchiveSnapshotSession.Snapshot retained = read(parent,WebActivity::archiveSnapshotForTests);
            BoundedActivityAction.onActivity(parent,aParent -> aParent.findViewById(R.id.archive_display_snapshot).performClick());
            assertSame("Local recovery while child owns Tor retains its exact snapshot",a,retained);
            assertEquals(1,childRequests.get());
            assertEquals(NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION,onMainRead(() -> memberIdentity(web(shown))));
            tor.markUnavailable();
            // Parent recovery is local and cannot cause a Tor retry or another child GET.
            onMain(shown::finish); await(shown::isDestroyed,"Child destroyed"); child=null;
            BoundedActivityAction.onActivity(parent,aParent -> assertTrue(aParent.findViewById(R.id.archive_display_snapshot).performClick()));
            title(parent,"LOCAL_A"); assertArrayEquals(exact,Files.readAllBytes(a.file.toPath()));
            assertSnapshotSettings(parent); assertEquals(1,childRequests.get());
            assertEquals(crypto.crab.app.purl.tor.TorController.State.FAILED,tor.controller().snapshot().state);
        } catch(Exception|AssertionError failure) { primary=failure; throw failure; }
        finally {
            List<Throwable> failures=new ArrayList<>();
            attemptCleanup(failures,() -> instrumentation.removeMonitor(monitor));
            if(child!=null && !child.isDestroyed()) {
                WebActivity close=child;
                attemptCleanup(failures,() -> {
                    BoundedActivityAction.onActivity(parent,ignored -> close.finish());
                    awaitState(close::isDestroyed,"Child cleanup",false);
                });
            }
            if(primary!=null) for(Throwable failure:failures) primary.addSuppressed(failure);
            else throwCleanupFailures(failures);
        }
    }

    @Test public void actualArchiveOnlineRecreationKeepsFixedRouteAndOnlyExplicitReloadUsesFreshTransport() throws Exception {
        controlledTor(); SharedPreferencesUtils.setAppUseJavascript(context,false);
        onMain(() -> coordinator=NativeFormProxyCoordinator.getInstance(context));
        NativeFormProxyCoordinator.Backend production=(NativeFormProxyCoordinator.Backend)field(NativeFormProxyCoordinator.class,coordinator,"backend");
        assertEquals("Completion seam delegates real provider operations","AndroidBackend",production.getClass().getSimpleName());
        HeldCompletionBackend held=new HeldCompletionBackend(production);
        onMain(() -> {
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE,coordinator.availability());
            NativeFormProxyCoordinator.setInstanceForTests(new NativeFormProxyCoordinator(held));
            coordinator=NativeFormProxyCoordinator.getInstance(context);
            assertSame(production,held.delegate);
        });
        ActivityScenario<WebActivity> parent=archiveWithOnionLink();
        ArchiveSnapshotSession.Snapshot accepted=read(parent,WebActivity::archiveSnapshotForTests);
        byte[] exact=Files.readAllBytes(accepted.file.toPath());
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        var monitor=instrumentation.addMonitor(ArchiveOnlineActivity.class.getName(),null,false);
        AtomicReference<ArchiveOnlineActivity> current=new AtomicReference<>();
        AtomicReference<androidx.test.runner.lifecycle.ActivityLifecycleCallback> observer=new AtomicReference<>();
        AtomicReference<String> recoveryState=new AtomicReference<>("not yet observed");
        Throwable primary=null;
        try {
            confirm(parent);
            ArchiveOnlineActivity initial=(ArchiveOnlineActivity)instrumentation.waitForMonitorWithTimeout(monitor,10000);
            assertNotNull("Actual confirmed child",initial); current.set(initial);
            await(() -> childRequests.get()==1,"Initial child GET");
            await(() -> onMainRead(() -> initial.hasRendererForTests() && "ONION_CHILD".equals(web(initial).getTitle())),"Initial actual child renderer");
            WebView retiredView=onMainRead(() -> web(initial));
            android.webkit.WebViewClient retiredClient=onMainRead(retiredView::getWebViewClient);
            NativeFormProxyCoordinator.RouteLease initialLease=onMainRead(() -> childLease(retiredView));
            assertNotNull(initialLease); assertTrue(initialLease.isCurrent());
            var originalTransport=tor.controller().requireReadyRoute();
            int task=initial.getTaskId(); long generation=originalTransport.generation;
            BoundedActivityAction.onActivity(parent,ignored -> {
                androidx.test.runner.lifecycle.ActivityLifecycleCallback callback=(changed,stage) -> {
                    if(changed instanceof ArchiveOnlineActivity && changed!=initial
                            && stage==androidx.test.runner.lifecycle.Stage.RESUMED) current.set((ArchiveOnlineActivity)changed);
                };
                observer.set(callback);
                androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
                assertNull(held.clearPending); assertEquals(0,held.clearHeldCount);
                held.holdNextClear=true;
                initial.recreate();
            });
            await(() -> initial.isDestroyed() && current.get()!=initial,"Framework child recreation and old destruction");
            ArchiveOnlineActivity recreated=current.get();
            assertEquals("Recreation retains actual child task",task,recreated.getTaskId());
            assertFalse("Global preference stays Direct",SharedPreferencesUtils.isAppUseTor(context));
            BoundedActivityAction.onActivity(parent,ignored -> {
                assertTrue("Child's fixed Tor route survives recreation",(Boolean)field(crypto.crab.app.purl.tor.TorActivity.class,recreated,"isTorEnabled"));
                assertEquals(ONION,field(WebViewExportActivity.class,recreated,"url"));
            });
            assertEquals("Recreation cannot bootstrap a new Tor generation",generation,tor.controller().requireReadyRoute().generation);
            SystemClock.sleep(350); assertEquals("Recreated child has no startup receipt and cannot autoload",1,childRequests.get());
            assertFalse("Destroyed renderer's exact lease is revoked",initialLease.isCurrent());
            var refusal=retiredClient.shouldInterceptRequest(retiredView,childRequest());
            assertNotNull("Late old-child renderer callback refuses",refusal);
            if(refusal.getData()!=null) refusal.getData().close();
            assertEquals("Late callback cannot use recreated child's transport",1,childRequests.get());
            await(() -> onMainRead(() -> {
                recoveryState.set(childRecoveryDiagnostic(recreated));
                View retry=recreated.findViewById(R.id.tor_retry);
                return held.clearPending!=null && !recreated.hasRendererForTests()
                        && androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(recreated)
                            ==androidx.test.runner.lifecycle.Stage.RESUMED
                        && recreated.hasWindowFocus() && (Boolean)field(WebActivity.class,recreated,"resumed")
                        && retry.isShown() && retry.isEnabled();
            }),"Actual clear completed; recreated child offers explicit Retry while delivery is held");
            BoundedActivityAction.onActivity(parent,ignored -> {
                recoveryState.set(childRecoveryDiagnostic(recreated));
                android.util.Log.i("P049ViewerFixture","heldClear "+recoveryState.get());
                assertTrue(initial.isDestroyed()); assertFalse(initialLease.isCurrent());
                assertEquals(1,held.clearHeldCount); assertNotNull(held.clearPending);
                assertSame(production,held.delegate);
                assertEquals(NativeFormProxyCoordinator.Availability.CLEARING,coordinator.availability());
                assertEquals("CLEARING",field(NativeFormProxyCoordinator.class,coordinator,"state").toString());
                assertTrue((Boolean)field(NativeFormProxyCoordinator.class,coordinator,"fixedRetired"));
                assertTrue(((IdentityHashMap<?,?>)field(NativeFormProxyCoordinator.class,coordinator,"members")).isEmpty());
                assertEquals(androidx.test.runner.lifecycle.Stage.RESUMED,
                        androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(recreated));
                assertTrue(recreated.hasWindowFocus());
                assertTrue((Boolean)field(WebActivity.class,recreated,"resumed"));
                assertTrue((Boolean)field(crypto.crab.app.purl.tor.TorActivity.class,recreated,"isTorEnabled"));
                assertNull(field(ArchiveOnlineActivity.class,recreated,"grant"));
                assertFalse("Route conflict retires the recreated renderer before Retry",recreated.hasRendererForTests());
                assertNull("No renderer can receive a lease while the clear is held",web(recreated));
                assertTrue((Boolean)field(WebActivity.class,recreated,"needsExplicitLoad"));
                assertFalse((Boolean)field(WebActivity.class,recreated,"initialNavigationPending"));
                assertFalse((Boolean)field(WebActivity.class,recreated,"explicitRouteWait"));
                assertFalse((Boolean)field(WebActivity.class,recreated,"routeAttemptAllowed"));
                assertEquals(R.string.viewer_route_conflict,field(WebActivity.class,recreated,"nativeFormsFailure"));
                View retry=recreated.findViewById(R.id.tor_retry);
                assertTrue(retry.isShown()); assertTrue(retry.isEnabled());
                assertFalse(recreated.findViewById(R.id.tor_load_page).isShown());
                assertEquals(1,childRequests.get());
                held.releaseOwnedClearCompletion();
            });
            await(() -> onMainRead(() -> {
                recoveryState.set(childRecoveryDiagnostic(recreated));
                NativeRouteRuntime runtime=(NativeRouteRuntime)field(NativeFormProxyCoordinator.class,coordinator,"runtime");
                return coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE
                        && ((IdentityHashMap<?,?>)field(NativeFormProxyCoordinator.class,coordinator,"members")).isEmpty()
                        && runtime.state()==NativeRouteRuntime.State.EMPTY;
            }),"Real proxy clear and old broker honestly drain before explicit Retry");
            BoundedActivityAction.onActivity(parent,ignored -> {
                recoveryState.set(childRecoveryDiagnostic(recreated));
                assertEquals(1,held.clearHeldCount); assertNull(held.clearPending);
                assertEquals(1,childRequests.get());
                assertNull(field(ArchiveOnlineActivity.class,recreated,"grant"));
                assertEquals(generation,recoveryTransport().generation);
                assertSame(originalTransport.client(),recoveryTransport().client());
                View retry=recreated.findViewById(R.id.tor_retry);
                assertTrue(retry.isShown()); assertTrue(retry.isEnabled()); assertTrue(retry.performClick());
                assertEquals("Retry prepares only, without visiting",1,childRequests.get());
            });
            await(() -> onMainRead(() -> {
                recoveryState.set(childRecoveryDiagnostic(recreated));
                return recreated.hasRendererForTests() && childLease(web(recreated))!=null
                    && coordinator.isRouteReady(web(recreated),childLease(web(recreated)))
                    && recreated.findViewById(R.id.tor_load_page).isShown()
                    && recreated.findViewById(R.id.tor_load_page).isEnabled();
            }),"Recreated current lease offers reachable explicit Load");
            BoundedActivityAction.onActivity(parent,ignored -> {
                recoveryState.set(childRecoveryDiagnostic(recreated));
                android.util.Log.i("P049ViewerFixture","recreatedLoadReady "+recoveryState.get());
                assertEquals("Recreation and Retry cannot replay before Load",1,childRequests.get());
                assertEquals(generation,recoveryTransport().generation);
                assertSame(originalTransport.client(),recoveryTransport().client());
                assertNull("Consumed startup grant stays absent",field(ArchiveOnlineActivity.class,recreated,"grant"));
                WebView replacement=web(recreated);
                assertNotSame(retiredView,replacement);
                assertNull("The replacement renderer has no committed navigation",replacement.getUrl());
                assertFalse(replacement.getSettings().getJavaScriptEnabled());
                assertTrue(replacement.getSettings().getBlockNetworkLoads());
                View load=recreated.findViewById(R.id.tor_load_page);
                assertTrue("Explicit Load shown; "+activityDiagnostic(recreated),load.isShown());
                assertTrue(load.isEnabled()); assertTrue(load.performClick());
            });
            await(() -> childRequests.get()==2,"Only first explicit Load visits after recreation");
            await(() -> onMainRead(() -> "ONION_CHILD".equals(web(recreated).getTitle())
                    && recreated.findViewById(R.id.action_reload).isEnabled()),"Completed actual page enables subsequent Reload");
            assertEquals(2,childRequests.get());
            BoundedActivityAction.onActivity(parent,ignored -> assertNull(field(ArchiveOnlineActivity.class,recreated,"grant")));
            // After a completed explicit page, Reload remains an actual reachable user action.
            tor.markUnavailable();
            await(() -> onMainRead(() -> coordinator.availability()==NativeFormProxyCoordinator.Availability.IDLE),"Old generation honestly drains before Retry");
            tor.recover(); var fresh=tor.controller().requireReadyRoute();
            assertTrue(fresh.generation>generation);
            BoundedActivityAction.onActivity(parent,ignored -> {
                held.holdNext=true;
                View retry=recreated.findViewById(R.id.tor_retry); assertTrue(retry.isShown()); assertTrue(retry.performClick());
            });
            await(() -> onMainRead(() -> held.pending!=null),"Actual AndroidBackend applied; only its completion delivery is held");
            BoundedActivityAction.onActivity(parent,ignored -> {
                assertEquals("Exactly one owned completion",1,held.heldCount);
                assertEquals(NativeFormProxyCoordinator.Availability.PREPARING,coordinator.availability());
                assertEquals("APPLYING",field(NativeFormProxyCoordinator.class,coordinator,"state").toString());
                assertFalse("Load is unavailable before route readiness",recreated.findViewById(R.id.tor_load_page).isShown());
                assertFalse((Boolean)field(WebActivity.class,recreated,"initialNavigationPending"));
                assertFalse((Boolean)field(WebActivity.class,recreated,"explicitRouteWait"));
                View advanced=recreated.findViewById(R.id.advanced);
                assertTrue("Actual Advanced control shown; "+activityDiagnostic(recreated),advanced.isShown());
                assertTrue(advanced.isEnabled()); assertTrue(advanced.performClick());
                assertFalse("Inspect replaces the dock Reload",recreated.findViewById(R.id.action_reload).isShown());
                View reload=recreated.findViewById(R.id.action_reload_command);
                assertTrue("User can request a load through visible Inspect during acquisition; "+activityDiagnostic(recreated),reload.isShown());
                assertTrue("Completed explicit page enabled real Reload; "+activityDiagnostic(recreated),reload.isEnabled());
                assertNull(field(ArchiveOnlineActivity.class,recreated,"grant"));
                android.util.Log.i("P049ViewerFixture","heldReload "+activityDiagnostic(recreated)+" held="+held.heldCount
                        +" nativeState="+field(NativeFormProxyCoordinator.class,coordinator,"state"));
                assertTrue(reload.performClick());
                assertTrue("Current explicit request waits for actual completion",(Boolean)field(WebActivity.class,recreated,"explicitRouteWait"));
                assertTrue((Boolean)field(WebActivity.class,recreated,"initialNavigationPending"));
                assertFalse(web(recreated).getSettings().getJavaScriptEnabled());
                assertTrue(web(recreated).getSettings().getBlockNetworkLoads());
            });
            SystemClock.sleep(350);
            assertEquals("Retry and current waiting Reload cannot replay the two authorized visits before completion",2,childRequests.get());
            assertSame(accepted,read(parent,WebActivity::archiveSnapshotForTests));
            assertArrayEquals(exact,Files.readAllBytes(accepted.file.toPath()));
            BoundedActivityAction.onActivity(parent,ignored -> held.releaseOwnedCompletion());
            await(() -> childRequests.get()==3,"Only the current explicit Reload sends exactly one GET after real completion");
            BoundedActivityAction.onActivity(parent,ignored -> {
                assertEquals(1,held.heldCount); assertNull(held.pending);
                assertSame(production,held.delegate);
                NativeFormProxyCoordinator.RouteLease lease=childLease(web(recreated));
                assertNotNull(lease); assertTrue(coordinator.isRouteReady(web(recreated),lease));
                assertEquals(NativeRouteIdentity.tor(fresh.generation,fresh.endpoint),lease.identity());
                assertTrue(lease.isCurrent());
                Object renderer=field(WebActivity.class,recreated,"renderer");
                var transport=(crypto.crab.app.purl.tor.TorController.ReadyRoute)field(renderer.getClass(),renderer,"transport");
                assertNotNull(transport); assertTrue(transport.isCurrent()); assertSame(fresh.client(),transport.client());
                assertFalse((Boolean)field(WebActivity.class,recreated,"explicitRouteWait"));
            });
            assertSame(accepted,read(parent,WebActivity::archiveSnapshotForTests));
            assertArrayEquals(exact,Files.readAllBytes(accepted.file.toPath()));
            await(() -> onMainRead(() -> "ONION_CHILD".equals(web(recreated).getTitle())),"Fresh child rendered exact HTML response");
            assertEquals(3,childRequests.get()); assertChildFixtureHealthy();
            assertSame(accepted,read(parent,WebActivity::archiveSnapshotForTests));
            assertArrayEquals(exact,Files.readAllBytes(accepted.file.toPath()));
            BoundedActivityAction.onActivity(parent,ignored -> recreated.finish());
            await(recreated::isDestroyed,"Current child destroys before parent's local recovery"); current.set(null);
            BoundedActivityAction.onActivity(parent,a -> assertTrue(a.findViewById(R.id.archive_display_snapshot).performClick()));
            title(parent,"LOCAL_A"); assertSnapshotSettings(parent);
            assertArrayEquals(exact,Files.readAllBytes(accepted.file.toPath()));
            assertEquals("Parent local recovery cannot send a child visit",3,childRequests.get());
        } catch(Exception|AssertionError failure) {
            try {
                BoundedActivityAction.onActivity(parent,ignored -> {
                    ArchiveOnlineActivity child=current.get();
                    if(child!=null) recoveryState.set(childRecoveryDiagnostic(child));
                    android.util.Log.i("P049ViewerFixture","childRecoveryFailure "+recoveryState.get());
                });
            } catch(Exception|AssertionError diagnosticFailure) { failure.addSuppressed(diagnosticFailure); }
            failure.addSuppressed(new AssertionError("Last child recovery operands before cleanup: "+recoveryState.get()));
            primary=failure; throw failure;
        }
        finally {
            List<Throwable> failures=new ArrayList<>();
            // Release only our held delivery; actual production clear and broker retirement still run.
            attemptCleanup(failures,() -> BoundedActivityAction.onActivity(parent,ignored -> held.releaseOwnedCompletion()));
            attemptCleanup(failures,() -> BoundedActivityAction.onActivity(parent,ignored -> held.releaseOwnedClearCompletion()));
            if(observer.get()!=null) attemptCleanup(failures,() -> BoundedActivityAction.onActivity(parent,ignored ->
                    androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(observer.get())));
            attemptCleanup(failures,() -> instrumentation.removeMonitor(monitor));
            if(current.get()!=null && !current.get().isDestroyed()) attemptCleanup(failures,() -> {
                ArchiveOnlineActivity child=current.get(); BoundedActivityAction.onActivity(parent,ignored -> child.finish());
                awaitState(child::isDestroyed,"Recreated child cleanup",false);
            });
            if(primary!=null) for(Throwable failure:failures) primary.addSuppressed(failure);
            else throwCleanupFailures(failures);
        }
    }

    @Test public void canceledPausedAndRecreatedPendingChildNeverLaunchesOrSendsLate() throws Exception {
        controlledTor();
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        var monitor=noChildMonitor();
        for(int cell=0;cell<3;cell++) {
            ActivityScenario<WebActivity> parent = archiveWithOnionLink();
            ArchiveSnapshotSession.Snapshot snapshot = read(parent, WebActivity::archiveSnapshotForTests);
            byte[] exact = Files.readAllBytes(snapshot.file.toPath());
            WebActivity.deferChildLaunchForTests = true;
            confirm(parent);
            awaitPendingChild(parent);
            assertFalse("Cross-route confirmation retires the snapshot renderer", read(parent, WebActivity::hasRendererForTests));
            if (cell == 0) tapArchiveAction(parent, R.id.archive_pending_cancel);
            else if (cell == 1) {
                parent.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
                parent.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
            } else parent.recreate();
            WebActivity.deferChildLaunchForTests = false;
            BoundedActivityAction.onActivity(parent,WebActivity::continueArchiveChildForTests);
            assertSuspendedSnapshotAndDisplay(parent, snapshot, exact, cell == 0
                    ? R.string.archive_child_cancelled : R.string.archive_recovery_not_shown);
            assertEquals("Stale/canceled operation cannot send cell="+cell,0,childRequests.get());
            assertEquals("No delayed actual child launch cell="+cell,0,monitor.getHits());
            closeScenario(parent);
        }
    }

    @Test public void sameRoutePauseClearsPendingChildAndKeepsSnapshotVisible() throws Exception {
        controlledTor();
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        ActivityScenario<WebActivity> parent = archiveWithOnionLink(true);
        ArchiveSnapshotSession.Snapshot snapshot = read(parent, WebActivity::archiveSnapshotForTests);
        byte[] exact = Files.readAllBytes(snapshot.file.toPath());
        WebView original = read(parent, ViewerArchiveRetentionDeviceTest::web);
        var monitor = noChildMonitor();
        WebActivity.deferChildLaunchForTests = true;
        confirm(parent);
        awaitPendingChild(parent);
        assertSame("Same-route preparation keeps the original reader", original, read(parent, ViewerArchiveRetentionDeviceTest::web));

        parent.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
        parent.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
        WebActivity.deferChildLaunchForTests = false;
        BoundedActivityAction.onActivity(parent, WebActivity::continueArchiveChildForTests);
        assertVisibleLocalSnapshot(parent, snapshot, exact);
        assertSame("Clearing the pending child keeps the actual snapshot renderer", original, read(parent, ViewerArchiveRetentionDeviceTest::web));
        assertEquals(0, monitor.getHits());
        assertEquals(0, childRequests.get());
    }

    @Test public void pendingChildCannotUseSamePortGenerationWithReplacedExactClient() throws Exception {
        controlledTor(); SharedPreferencesUtils.setAppUseJavascript(context,false);
        ActivityScenario<WebActivity> parent=archiveWithOnionLink(); WebActivity.deferChildLaunchForTests=true; confirm(parent);
        await(() -> read(parent,WebActivity::hasPendingArchiveChildForTests),"Captured one-use child transport");
        var transport=tor.controller().requireReadyRoute(); var monitor=noChildMonitor();
        try(var replaced=new ViewerTransportReplacement(tor.controller(),transport.client().newBuilder().build())) {
            assertEquals(transport.generation,tor.controller().requireReadyRoute().generation);
            assertEquals(transport.endpoint,tor.controller().requireReadyRoute().endpoint);
            WebActivity.deferChildLaunchForTests=false;
            BoundedActivityAction.onActivity(parent,WebActivity::continueArchiveChildForTests);
            await(() -> !read(parent,WebActivity::hasPendingArchiveChildForTests),"Stale exact transport refused");
            assertEquals(0,childRequests.get()); assertEquals("No child Activity for stale selected client",0,monitor.getHits());
            BoundedActivityAction.onActivity(parent,a -> assertTrue(a.findViewById(R.id.archive_display_snapshot).performClick()));
            title(parent,"LOCAL_A"); assertSnapshotSettings(parent);
        }
    }

    @Test public void actualParentSuspensionThenLaunchFailureKeepsLocalAAndNeverQueuesChild() throws Exception {
        assertLaunchFailureKeepsLocalA(false);
    }

    @Test public void blockedFormThenLaunchFailureShowsChildOutcomeAndKeepsLocalA() throws Exception {
        assertLaunchFailureKeepsLocalA(true);
    }

    @Test public void blockedFormRestoreCannotReviveParentDuringPendingChild() throws Exception {
        controlledTor();
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        ActivityScenario<WebActivity> parent = archiveWithBlockedForm();
        var snapshot = read(parent, WebActivity::archiveSnapshotForTests);
        byte[] exact = Files.readAllBytes(snapshot.file.toPath());
        var monitor = noChildMonitor();
        WebActivity.deferChildLaunchForTests = true;
        confirm(parent, true);
        awaitPendingChild(parent);
        BoundedActivityAction.onActivity(parent, a -> {
            assertNull("The confirmed child invalidated the pending local read", field(WebActivity.class, a, "localRead"));
            assertFalse("The parent renderer stays retired during child preparation", a.hasRendererForTests());
        });
        await(() -> read(parent, a -> a.archiveReadersForTests() == 0), "The cancelled local reader drains");
        tapArchiveAction(parent, R.id.archive_pending_cancel);
        WebActivity.deferChildLaunchForTests = false;
        BoundedActivityAction.onActivity(parent, WebActivity::continueArchiveChildForTests);
        assertSuspendedSnapshotAndDisplay(parent, snapshot, exact, R.string.archive_child_cancelled, true);
        assertEquals(0, monitor.getHits());
        assertEquals(0, childRequests.get());
    }

    private void assertLaunchFailureKeepsLocalA(boolean blockedForm) throws Exception {
        controlledTor(); SharedPreferencesUtils.setAppUseJavascript(context,false);
        ActivityScenario<WebActivity> parent=blockedForm ? archiveWithBlockedForm() : archiveWithOnionLink();
        ArchiveSnapshotSession.Snapshot accepted=read(parent,WebActivity::archiveSnapshotForTests);
        byte[] exact=Files.readAllBytes(accepted.file.toPath()); var monitor=noChildMonitor();
        AtomicInteger attempts=new AtomicInteger(); AtomicReference<Boolean> absentRenderer=new AtomicReference<>();
        WebActivity actualParent=read(parent,a -> a);
        WebActivity.beforeArchiveChildLaunchForTests=intent -> {
            attempts.incrementAndGet(); absentRenderer.set(!actualParent.hasRendererForTests());
            throw new android.content.ActivityNotFoundException("Explicit synthetic Android launch failure");
        };
        confirm(parent);
        await(() -> attempts.get()==1,"Actual launch boundary reached after suspension");
        WebActivity.beforeArchiveChildLaunchForTests=null;
        assertEquals(Boolean.TRUE,absentRenderer.get());
        BoundedActivityAction.onActivity(parent,WebActivity::continueArchiveChildForTests);
        assertSuspendedSnapshotAndDisplay(parent, accepted, exact, R.string.archive_child_cancelled, blockedForm);
        assertEquals(0, monitor.getHits());
        assertEquals(1, attempts.get());
        assertEquals(0, childRequests.get());
    }

    private void awaitPendingChild(ActivityScenario<WebActivity> parent) {
        await(() -> read(parent, a -> a.hasPendingArchiveChildForTests()
                && a.findViewById(R.id.archive_pending_cancel).isShown()
                && archiveRecoveryTextShown(a, R.string.archive_child_preparing)), "Visible pending child preparation");
    }

    private void assertSuspendedSnapshotAndDisplay(ActivityScenario<WebActivity> parent,
                                                   ArchiveSnapshotSession.Snapshot snapshot, byte[] exact,
                                                   int message) throws Exception {
        assertSuspendedSnapshotAndDisplay(parent, snapshot, exact, message, false);
    }

    private void assertSuspendedSnapshotAndDisplay(ActivityScenario<WebActivity> parent,
                                                   ArchiveSnapshotSession.Snapshot snapshot, byte[] exact,
                                                   int message, boolean blockedForm) throws Exception {
        final int status = blockedForm ? R.id.archive_form_recovery_status : R.id.archive_recovery_status;
        await(() -> read(parent, a -> {
            final TextView messageView = a.findViewById(status);
            return messageView != null && messageView.isShown()
                    && a.getString(message).contentEquals(messageView.getText());
        }), "Visible local recovery after child cancellation");
        BoundedActivityAction.onActivity(parent, a -> {
            assertFalse("No pending child remains", a.hasPendingArchiveChildForTests());
            assertFalse("Pending Cancel is retired", a.findViewById(R.id.archive_pending_cancel).isShown());
            assertFalse("The suspended page stays off until explicit Display", a.hasRendererForTests());
            assertSame(snapshot, a.archiveSnapshotForTests());
        });
        tapArchiveAction(parent, blockedForm ? R.id.archive_show_snapshot : R.id.archive_display_snapshot);
        assertVisibleLocalSnapshot(parent, snapshot, exact);
    }

    private void assertVisibleLocalSnapshot(ActivityScenario<WebActivity> parent,
                                            ArchiveSnapshotSession.Snapshot snapshot, byte[] exact) throws Exception {
        title(parent, "LOCAL_A");
        BoundedActivityAction.onActivity(parent, a -> {
            assertTrue("The retained snapshot is shown", web(a).isShown());
            assertTrue("The retained Links action is shown", a.findViewById(R.id.archive_links).isShown());
            assertFalse("Preparing and recovery notices are cleared", a.findViewById(R.id.archive_recovery_panel).isShown());
            assertFalse(a.findViewById(R.id.archive_pending_cancel).isShown());
            assertFalse(a.findViewById(R.id.archive_display_snapshot).isShown());
            assertFalse("No pending child remains", a.hasPendingArchiveChildForTests());
            assertSame(snapshot, a.archiveSnapshotForTests());
        });
        assertArrayEquals(exact, Files.readAllBytes(snapshot.file.toPath()));
        assertSnapshotSettings(parent);
    }

    private static boolean archiveRecoveryTextShown(WebActivity activity, int message) {
        final TextView status = activity.findViewById(R.id.archive_recovery_status);
        return status.isShown() && activity.getString(message).contentEquals(status.getText());
    }

    private void tapArchiveAction(ActivityScenario<WebActivity> parent, int actionId) {
        await(() -> read(parent, a -> {
            final View action = a.findViewById(actionId);
            if (!action.isShown() || !action.isEnabled() || !action.isClickable()
                    || action.getWidth() == 0 || action.getHeight() == 0) return false;
            final var bounds = new Rect(0, 0, action.getWidth(), action.getHeight());
            action.requestRectangleOnScreen(new Rect(bounds), true);
            final var visible = new Rect();
            return action.getLocalVisibleRect(visible) && visible.contains(bounds);
        }), "Entire archive action is reachable: " + context.getResources().getResourceEntryName(actionId));
        onView(withId(actionId)).perform(click());
    }

    private android.app.Instrumentation.ActivityMonitor noChildMonitor() { var monitor=InstrumentationRegistry.getInstrumentation().addMonitor(ArchiveOnlineActivity.class.getName(),null,false); monitors.add(monitor); return monitor; }

    private void controlledTor() {
        // Exact app-selected transport fixture; synthetic response only, no native readiness/TLS claim.
        tor=new TorFixtureController(new java.net.InetSocketAddress("127.0.0.1",19049),endpoint -> new OkHttpClient.Builder()
                .proxy(new java.net.Proxy(java.net.Proxy.Type.SOCKS,endpoint)).addInterceptor(chain -> {
                    final var request=chain.request();
                    childObservations.add("url="+request.url()+" method="+request.method()+" bodyPresent="+(request.body()!=null));
                    try {
                        // This is an application interceptor: it still receives the URL fragment.
                        assertEquals(ONION,request.url().toString());
                        assertEquals("GET",request.method()); assertNull(request.body());
                    } catch(AssertionError failure) {
                        childObservations.add("assertionFailure="+failure);
                        childFixtureFailure.compareAndSet(null,failure); throw failure;
                    }
                    childRequests.incrementAndGet();
                    return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("Owned fixture")
                            .header("Content-Type","text/html; charset=UTF-8").body(ResponseBody.create("<!doctype html><title>ONION_CHILD</title><link rel='icon' href='data:,'>",MediaType.parse("text/html"))).build();
                }).build());
    }
    private ActivityScenario<WebActivity> archiveWithOnionLink() throws Exception {
        return archiveWithOnionLink(false);
    }
    private ActivityScenario<WebActivity> archiveWithOnionLink(boolean torParent) throws Exception {
        SharedPreferencesUtils.setAppUseTor(context, torParent);
        ActivityScenario<WebActivity> parent=launch();
        select(parent,Uri.fromFile(file("<html><title>LOCAL_A</title><a href='"+ONION+"'>Live onion</a></html>")));
        title(parent,"LOCAL_A"); return parent;
    }

    private ActivityScenario<WebActivity> archiveWithBlockedForm() throws Exception {
        SharedPreferencesUtils.setAppUseTor(context, false);
        ActivityScenario<WebActivity> parent = launch();
        String html = "<!doctype html><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>LOCAL_A</title><form method='post' action='http://127.0.0.1:9/form'>"
                + "<button>Send POST</button></form><a href='" + ONION + "'>Live onion</a>";
        select(parent, Uri.fromFile(file(html)));
        title(parent, "LOCAL_A");
        await(() -> read(parent, a -> a.hasWindowFocus() && web(a).getProgress() == 100), "Saved form ready for touch");
        BoundedActivityAction.onActivity(parent, a -> {
            if (a.findViewById(R.id.viewer_notices) instanceof android.widget.ScrollView notices) {
                notices.fullScroll(View.FOCUS_DOWN);
            }
        });
        ArchiveSnapshotDeviceTest.tapPageControl("Send POST");
        await(() -> read(parent, a -> a.findViewById(R.id.archive_show_snapshot) != null
                && a.findViewById(R.id.archive_show_snapshot).isShown() && !a.hasRendererForTests()),
                "Blocked form retires the offline renderer and offers Show snapshot");
        return parent;
    }

    private void confirm(ActivityScenario<WebActivity> parent) {
        confirm(parent, false);
    }

    private void confirm(ActivityScenario<WebActivity> parent, boolean queueLocalRestore) {
        BoundedActivityAction.onActivity(parent,a -> assertTrue(a.findViewById(R.id.archive_links).performClick()));
        await(() -> read(parent, a -> {
            final AlertDialog dialog = linksDialog(a);
            final View row = dialog == null ? null : dialog.findViewById(android.R.id.text1);
            return dialog != null && dialog.isShowing() && row != null && row.isShown()
                    && row.getParent() instanceof ListView;
        }), "Native Links row in the custom list");
        BoundedActivityAction.onActivity(parent, a -> {
            final View row = linksDialog(a).findViewById(android.R.id.text1);
            final ListView list = (ListView) row.getParent();
            assertEquals(1, list.getCount());
            assertEquals(0, list.getPositionForView(row));
            assertTrue(row.getContentDescription().toString().contains(ONION));
            assertTrue(list.performItemClick(row, 0, list.getAdapter().getItemId(0)));
        });
        await(() -> read(parent, a -> linksDialog(a) != null
                && linksDialog(a).getButton(DialogInterface.BUTTON_POSITIVE) != null), "Exact destination confirmation");
        BoundedActivityAction.onActivity(parent, a -> {
            final AlertDialog dialog = linksDialog(a);
            final View custom = dialog.findViewById(androidx.appcompat.R.id.custom);
            final TextView message = custom.findViewById(android.R.id.message);
            final String torRoute = a.getString(R.string.archive_confirm_route, a.getString(R.string.archive_route_tor));
            assertTrue("The confirmation shows the exact address and Tor route",
                    message.getText().toString().startsWith(ONION + "\n\n" + torRoute + "\n"));
            assertTrue(dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick());
            if (queueLocalRestore) {
                // Queue the real confirmation handler ahead of the renderer's posted read completion.
                assertTrue(a.findViewById(R.id.archive_show_snapshot).performClick());
                assertNotNull("A local read is in flight before the confirmation handler runs", field(WebActivity.class, a, "localRead"));
            }
        });
    }
    private ActivityScenario<WebActivity> launch() {
        ActivityScenario<WebActivity> result=ActivityScenario.launch(new Intent(context,WebActivity.class)); scenarios.add(result);
        onMain(() -> coordinator=NativeFormProxyCoordinator.getInstance(context)); return result;
    }
    private File file(String html) throws Exception { File file=File.createTempFile("p049-owned-input-",".html",context.getCacheDir());
        Files.write(file.toPath(),html.getBytes(StandardCharsets.UTF_8)); sources.add(file); return file; }
    private void select(ActivityScenario<WebActivity> viewer,Uri uri) { BoundedActivityAction.onActivity(viewer,a -> a.onArchiveSelected(uri)); }
    private void title(ActivityScenario<WebActivity> viewer,String title) { await(() -> read(viewer,a -> a.hasRendererForTests() && title.equals(web(a).getTitle())),"Actual local document "+title); }
    private static List<String> index(ArchiveSnapshotSession.Snapshot snapshot) { List<String> result=new ArrayList<>(); for(var link:snapshot.document.index.links) result.add(link.url); return result; }
    private void assertSnapshotSettings(ActivityScenario<WebActivity> viewer) { BoundedActivityAction.onActivity(viewer,a -> {
        assertFalse(web(a).getSettings().getJavaScriptEnabled()); assertTrue(web(a).getSettings().getLoadsImagesAutomatically());
        assertTrue(web(a).getSettings().getBlockNetworkLoads()); assertFalse(web(a).getSettings().getAllowContentAccess());
        assertEquals("Local imported bytes have no online Tor notice",View.GONE,a.findViewById(R.id.tor_privacy_notice).getVisibility());
    }); }
    private void awaitParentForeground(ActivityScenario<WebActivity> scenario,int taskId) {
        AtomicReference<String> last=new AtomicReference<>("not observed");
        try { await(() -> read(scenario,a -> { last.set(activityDiagnostic(a)); return a.hasWindowFocus(); }),
                "Existing parent actually foreground task="+taskId); }
        catch(AssertionError failure) { throw new AssertionError("Parent foreground observation: "+last.get(),failure); }
    }
    private String activityDiagnostic(WebActivity a) {
        View reload=a.findViewById(R.id.action_reload),load=a.findViewById(R.id.tor_load_page);
        return "activity="+a.getClass().getSimpleName()+"@"+Integer.toHexString(System.identityHashCode(a))
                +" task="+a.getTaskId()+" lifecycle="+androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(a)
                +" focus="+a.hasWindowFocus()+" destroyed="+a.isDestroyed()+" renderer="+a.hasRendererForTests()
                +" reloadShown="+reload.isShown()+" reloadEnabled="+reload.isEnabled()
                +" loadShown="+load.isShown()+" loadEnabled="+load.isEnabled()+" proxy="+coordinator.availability();
    }
    private crypto.crab.app.purl.tor.TorController.ReadyRoute recoveryTransport() {
        try { return tor.controller().requireReadyRoute(); }
        catch (java.io.IOException unavailable) {
            throw new AssertionError("Current controlled route unavailable during explicit recovery", unavailable);
        }
    }

    private String childRecoveryDiagnostic(ArchiveOnlineActivity child) {
        Object owner=field(WebActivity.class,child,"renderer");
        WebView view=web(child);
        NativeFormProxyCoordinator.RouteLease memberLease=view==null?null:childLease(view);
        NativeFormProxyCoordinator.RouteLease rendererLease=owner==null?null:
                (NativeFormProxyCoordinator.RouteLease)field(owner.getClass(),owner,"lease");
        var transport=owner==null?null:(crypto.crab.app.purl.tor.TorController.ReadyRoute)field(owner.getClass(),owner,"transport");
        NativeRouteRuntime runtime=(NativeRouteRuntime)field(NativeFormProxyCoordinator.class,coordinator,"runtime");
        int reason=(Integer)field(WebActivity.class,child,"nativeFormsFailure");
        String failure=reason==0?"none":child.getResources().getResourceEntryName(reason);
        return activityDiagnostic(child)+" resumed="+field(WebActivity.class,child,"resumed")
                +" entry="+field(WebActivity.class,child,"entryAdmitted")+" rendererGeneration="+child.rendererGenerationForTests()
                +" rendererRetired="+(owner!=null && (Boolean)field(owner.getClass(),owner,"retired"))
                +" members="+((IdentityHashMap<?,?>)field(NativeFormProxyCoordinator.class,coordinator,"members")).size()
                +" memberLease="+(memberLease!=null)+" rendererLease="+(rendererLease!=null)
                +" sameLease="+(memberLease!=null && memberLease==rendererLease)
                +" leaseCurrent="+(memberLease!=null && memberLease.isCurrent())
                +" routeReady="+(view!=null && memberLease!=null && coordinator.isRouteReady(view,memberLease))
                +" nativeState="+field(NativeFormProxyCoordinator.class,coordinator,"state")+" runtime="+runtime.state()
                +" nativeReady="+field(WebActivity.class,child,"nativeFormsReady")
                +" preparing="+field(WebActivity.class,child,"nativeFormsPreparing")+" failure="+failure
                +" attemptAllowed="+field(WebActivity.class,child,"routeAttemptAllowed")
                +" needsLoad="+field(WebActivity.class,child,"needsExplicitLoad")
                +" initialPending="+field(WebActivity.class,child,"initialNavigationPending")
                +" attempted="+field(WebActivity.class,child,"navigationAttempted")
                +" explicitWait="+field(WebActivity.class,child,"explicitRouteWait")
                +" retryShown="+child.findViewById(R.id.tor_retry).isShown()+" retryEnabled="+child.findViewById(R.id.tor_retry).isEnabled()
                +" transportGeneration="+(transport==null?"none":transport.generation)
                +" transportCurrent="+(transport!=null && transport.isCurrent())
                +" transportClient="+(transport==null?"none":Integer.toHexString(System.identityHashCode(transport.client())))
                +" sends="+childRequests.get();
    }

    private NativeFormProxyCoordinator.RouteLease childLease(WebView view) {
        Object member=((IdentityHashMap<?,?>)field(NativeFormProxyCoordinator.class,coordinator,"members")).get(view);
        return member==null?null:(NativeFormProxyCoordinator.RouteLease)field(member.getClass(),member,"lease");
    }
    private static android.webkit.WebResourceRequest childRequest() {
        return new android.webkit.WebResourceRequest() {
            @Override public Uri getUrl() { return Uri.parse(ONION); }
            @Override public boolean isForMainFrame() { return true; }
            @Override public boolean isRedirect() { return false; }
            @Override public boolean hasGesture() { return false; }
            @Override public String getMethod() { return "GET"; }
            @Override public java.util.Map<String,String> getRequestHeaders() { return java.util.Map.of(); }
        };
    }
    private NativeRouteIdentity.Policy memberIdentity(WebView view) {
        Object member = ((IdentityHashMap<?,?>)field(NativeFormProxyCoordinator.class,coordinator,"members")).get(view);
        assertNotNull("Child retains actual WebView ownership during parent's local recovery",member);
        NativeRouteIdentity identity=(NativeRouteIdentity)field(NativeFormProxyCoordinator.class,coordinator,"routeIdentity");
        return identity.policy();
    }
    private Bundle provider(String method) { return context.getContentResolver().call(ArchiveTransferProvider.uri("import"),method,null,null); }
    private static Dialog transferDialog(WebActivity activity) { return (Dialog)field(WebViewExportActivity.class,activity,"dialog"); }
    private static AlertDialog linksDialog(WebActivity activity) { Object controller=field(WebActivity.class,activity,"archiveLinks"); return controller==null?null:(AlertDialog)field(ArchiveLinksController.class,controller,"dialog"); }
    private static Object field(Class<?> type,Object target,String name) { try { Field field=type.getDeclaredField(name); field.setAccessible(true); return field.get(target); } catch(ReflectiveOperationException failure) { throw new AssertionError(failure); } }
    private static WebView web(WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static <T> T read(ActivityScenario<WebActivity> viewer,Function<WebActivity,T> action) { AtomicReference<T> result=new AtomicReference<>(); BoundedActivityAction.onActivity(viewer,a -> result.set(action.apply(a))); return result.get(); }
    private static void onMain(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private static <T> T onMainRead(java.util.function.Supplier<T> action) { AtomicReference<T> result=new AtomicReference<>(); onMain(() -> result.set(action.get())); return result.get(); }
    private void assertChildFixtureHealthy() {
        AssertionError failure=childFixtureFailure.get();
        if(failure!=null) throw new AssertionError("Exact child fixture failed before send count: "+childObservations,failure);
    }
    private void await(BooleanSupplier condition,String what) { awaitState(condition,what,true); }
    private void awaitState(BooleanSupplier condition,String what,boolean checkFixture) {
        long deadline=SystemClock.elapsedRealtime()+12000;
        do { if(checkFixture) assertChildFixtureHealthy(); if(condition.getAsBoolean()) return; SystemClock.sleep(25); }
        while(SystemClock.elapsedRealtime()<deadline); fail(what+" did not complete; child observations="+childObservations);
    }
    private void closeScenario(ActivityScenario<WebActivity> scenario) throws Exception {
        List<Throwable> failures=new ArrayList<>();
        if(scenario.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED) attemptCleanup(failures,() -> {
            try { BoundedActivityAction.onActivity(scenario,WebActivity::finish); }
            catch(NullPointerException destroyedRace) {
                if(scenario.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED) throw destroyedRace;
            }
        });
        attemptCleanup(failures,() -> awaitState(() -> scenario.getState()==androidx.lifecycle.Lifecycle.State.DESTROYED,
                "Exact Activity destroy is observed before framework close",false));
        attemptCleanup(failures,scenario::close); scenarios.remove(scenario); throwCleanupFailures(failures);
    }
    private static final class HeldCompletionBackend implements NativeFormProxyCoordinator.Backend {
        final NativeFormProxyCoordinator.Backend delegate;
        boolean holdNext; Runnable pending; int heldCount;
        boolean holdNextClear; Runnable clearPending; int clearHeldCount;
        HeldCompletionBackend(NativeFormProxyCoordinator.Backend delegate) { this.delegate=delegate; }
        @Override public void assertMainThread() { delegate.assertMainThread(); }
        @Override public boolean isSupported() { return delegate.isSupported(); }
        @Override public void apply(java.net.InetSocketAddress endpoint,Runnable completion) {
            delegate.apply(endpoint,() -> {
                if(holdNext) {
                    assertNull("Only one test-owned delivery may be held",pending);
                    holdNext=false; pending=completion; heldCount++;
                } else completion.run();
            });
        }
        void releaseOwnedCompletion() {
            delegate.assertMainThread(); holdNext=false;
            Runnable owned=pending; pending=null; if(owned!=null) owned.run();
        }
        @Override public void clear(Runnable completion) {
            delegate.clear(() -> {
                if(holdNextClear) {
                    assertNull("Only one test-owned clear delivery may be held",clearPending);
                    assertEquals("Hold exactly one real clear completion",0,clearHeldCount);
                    holdNextClear=false; clearPending=completion; clearHeldCount++;
                } else completion.run();
            });
        }
        void releaseOwnedClearCompletion() {
            delegate.assertMainThread(); holdNextClear=false;
            Runnable owned=clearPending; clearPending=null; if(owned!=null) owned.run();
        }
        @Override public void post(Runnable action) { delegate.post(action); }
    }
    @FunctionalInterface private interface CleanupAction { void run() throws Exception; }
    private static void attemptCleanup(List<Throwable> failures,CleanupAction action) {
        try { action.run(); } catch(Exception|AssertionError failure) { failures.add(failure); }
    }
    private static void throwCleanupFailures(List<Throwable> failures) throws Exception {
        if(failures.isEmpty()) return; Throwable first=failures.get(0);
        for(int i=1;i<failures.size();i++) first.addSuppressed(failures.get(i));
        if(first instanceof Error) throw (Error)first; throw (Exception)first;
    }
}
