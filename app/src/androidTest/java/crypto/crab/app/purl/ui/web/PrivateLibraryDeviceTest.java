package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ViewTapReadiness;
import crypto.crab.app.purl.i2p.I2pBrowsingDeviceTest;
import crypto.crab.app.purl.utils.DisplayBreaks;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.StartChoiceChecks;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.RootMatchers.withDecorView;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withTagValue;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;

/** Functional ordinary-package screens. Only generated test imports/items are changed;
 * no app-data clearing, existing-item deletion, system settings or transport changes. */
@RunWith(AndroidJUnit4.class)
public class PrivateLibraryDeviceTest {
    private android.content.Context context;
    @Before public void setup() throws Exception {
        android.util.Log.i("P053LibraryCell", "sdk=" + android.os.Build.VERSION.SDK_INT
                + ",abi=" + android.os.Build.SUPPORTED_ABIS[0] + ",is64Bit=" + android.os.Process.is64Bit()
                + ",page=" + android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                + ",hardware=" + android.os.Build.HARDWARE);
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();provider("reset");
    }
    @After public void release() throws Exception {provider("release");await(()->!hasOwner(),"Original UI/storage owner retired");}
    private android.os.Bundle provider(String method){return context.getContentResolver().call(ArchiveTransferProvider.uri("import"),method,null,null);}
    private static Object field(Object object,String name){try{final Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);}catch(Exception failure){throw new AssertionError(failure);}}
    private static PrivateLibrarySession owner(PrivateLibraryActivity activity){return (PrivateLibrarySession)field(activity,"session");}
    private static boolean hasOwner(){try{final Field f=PrivateLibrarySession.class.getDeclaredField("active");f.setAccessible(true);return f.get(null)!=null;}catch(Exception failure){throw new AssertionError(failure);}}
    private static <T> T read(ActivityScenario<PrivateLibraryActivity> scenario,Function<PrivateLibraryActivity,T> query){
        final var answer=new AtomicReference<T>();BoundedActivityAction.onActivity(scenario,a->answer.set(query.apply(a)));return answer.get();
    }
    private interface Check {boolean get() throws Exception;}
    private static void await(Check check,String label) throws Exception {
        final long deadline=SystemClock.uptimeMillis()+30000;
        while(SystemClock.uptimeMillis()<deadline){if(check.get())return;SystemClock.sleep(40);}fail(label);
    }
    private static void state(ActivityScenario<PrivateLibraryActivity> scenario,PrivateLibrarySession.State expected) throws Exception {
        await(()->read(scenario,a->!owner(a).busy && owner(a).state==expected),"Screen reached "+expected+"; current="+read(scenario,a->owner(a).state+" / "+owner(a).notice));
    }
    private ActivityScenario<PrivateLibraryActivity> launch() throws Exception {
        final var scenario=ActivityScenario.launch(PrivateLibraryActivity.class);state(scenario,PrivateLibrarySession.State.LIBRARY);return scenario;
    }
    private static View find(View view,int id,Object tag){
        if(view.getId()==id && (tag==null || tag.equals(view.getTag())))return view;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){final var match=find(group.getChildAt(i),id,tag);if(match!=null)return match;}return null;
    }
    private static void row(ActivityScenario<PrivateLibraryActivity> scenario,int position,int id,Object tag) throws Exception {
        BoundedActivityAction.onActivity(scenario,a->{if(!LibraryControlViews.pinned(id) || LibraryControlViews.inline(a,id)){final RecyclerView rows=a.findViewById(R.id.library_rows);rows.scrollToPosition(LibraryControlViews.inline(a,id)?rows.getAdapter().getItemCount()-1:position);}});
        await(()->read(scenario,a->{final var view=find(LibraryControlViews.scope(a,id),id,tag);return view!=null && view.isShown();}),"Native row/pinned control is reachable: "+id+" row "+position);
        BoundedActivityAction.onActivity(scenario,a->{final var view=find(LibraryControlViews.scope(a,id),id,tag);assertNotNull(view);view.requestRectangleOnScreen(new android.graphics.Rect(0,0,view.getWidth(),view.getHeight()),true);});
    }
    static void tap(ActivityScenario<PrivateLibraryActivity> scenario,int position,int id) throws Exception {
        row(scenario,position,id,null);onView(withId(id)).perform(click());
    }
    private static void tap(ActivityScenario<PrivateLibraryActivity> scenario,int position,int id,Object tag) throws Exception {
        row(scenario,position,id,tag);onView(allOf(withId(id),withTagValue(is(tag)))).perform(click());
    }
    private static void openCatalogItem(ActivityScenario<PrivateLibraryActivity> scenario,long id) throws Exception {
        tap(scenario,0,R.id.library_kept_card);
        onView(withId(R.id.library_catalog_search)).inRoot(isDialog()).perform(replaceText(Long.toString(id)));
        onView(allOf(withId(R.id.library_item),withTagValue(is(id)))).inRoot(isDialog()).perform(scrollTo(),click());
    }
    private static String visibleText(View view) {
        if (view instanceof TextView text) return text.getText().toString();
        final var joined=new StringBuilder();
        if (view instanceof ViewGroup group)
            for (int i=0;i<group.getChildCount();i++) joined.append(visibleText(group.getChildAt(i))).append('\n');
        return joined.toString();
    }
    private static androidx.appcompat.app.AlertDialog activeDialog(PrivateLibraryActivity activity) {
        return (androidx.appcompat.app.AlertDialog)field(activity,"confirmation");
    }
    private void importFixture(ActivityScenario<PrivateLibraryActivity> scenario,String path) throws Exception {
        // The actual picker intent is intercepted; its one original activity result uses the
        // same entry and remote provider as a user selection, never a direct session import.
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var filter=new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);filter.addCategory(Intent.CATEGORY_OPENABLE);filter.addDataType("*/*");
        final var monitor=instrumentation.addMonitor(filter,new android.app.Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(ArchiveTransferProvider.uri(path))),true);
        try {
            tap(scenario,0,R.id.library_import);assertEquals(1,monitor.getHits());
        } finally {instrumentation.removeMonitor(monitor);}
    }
    private static void range(ActivityScenario<PrivateLibraryActivity> scenario,int candidate,int from,int to) throws Exception {
        final int selected=read(scenario,a->owner(a).draft.count());final int position=selected+2+candidate;
        row(scenario,position,R.id.library_candidate,candidate);
        BoundedActivityAction.onActivity(scenario,a->{final var input=(EditText)find(a.findViewById(R.id.library_rows),R.id.library_candidate,candidate);assertNotNull(input);assertTrue(input.requestFocus());input.setSelection(from,to);});
        row(scenario,position,R.id.library_add_range,candidate);
        await(()->read(scenario,a->{final View button=find(a.findViewById(R.id.library_rows),R.id.library_add_range,candidate);if(button==null)return false;
            button.requestRectangleOnScreen(new android.graphics.Rect(0,0,button.getWidth(),button.getHeight()),true);
            final var visible=new android.graphics.Rect();return button.getGlobalVisibleRect(visible) && visible.width()==button.getWidth() && visible.height()==button.getHeight();}),"Add selected range is fully visible after scrolling");
        BoundedActivityAction.onActivity(scenario,a->{final var button=(TextView)find(a.findViewById(R.id.library_rows),R.id.library_add_range,candidate);
            assertEquals(a.getString(R.string.library_add_range_short),button.getText().toString());assertEquals(
                    a.getString(R.string.composer_action,a.getString(R.string.library_add_range),candidate+1),
                    button.getContentDescription().toString());});
        tap(scenario,position,R.id.library_add_range,candidate);
    }
    private static void cleanOwnDecision(ActivityScenario<PrivateLibraryActivity> scenario) throws Exception {
        if(read(scenario,a->owner(a).busy))return;
        if(read(scenario,a->owner(a).state)!=PrivateLibrarySession.State.LIBRARY){
            BoundedActivityAction.onActivity(scenario,a->owner(a).delete());state(scenario,PrivateLibrarySession.State.LIBRARY);
        }
    }
    private static android.graphics.Rect bounds(View view) {
        final int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new android.graphics.Rect(location[0], location[1],
                location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private static java.util.List<android.graphics.Rect> actionBounds(ActivityScenario<PrivateLibraryActivity> screen) {
        return read(screen, a -> java.util.List.of(bounds(a.findViewById(R.id.library_import)),
                bounds(a.findViewById(R.id.live_receive)), bounds(a.findViewById(R.id.library_send_kept)),
                bounds(a.findViewById(R.id.library_refresh))));
    }

    @Test public void clearRefreshKeepsReceiveTargetDuringCheckAndAfterCompletion() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var filter = new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        filter.addCategory(Intent.CATEGORY_OPENABLE);
        filter.addDataType("*/*");
        final var monitor = instrumentation.addMonitor(filter,
                new android.app.Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true);
        try (var screen = launch(); var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            org.junit.Assume.assumeTrue(read(screen, a -> a.presentation().skin()
                    == crypto.crab.app.purl.utils.Appearance.Skin.CLEAR));
            ViewTapReadiness.await(screen, a -> a.findViewById(R.id.live_receive), "Receive before Refresh");
            final var before = actionBounds(screen);
            final var point = before.get(1);
            final int x = point.contains(380, 454) ? 380 : point.centerX();
            final int y = point.contains(380, 454) ? 454 : point.centerY();
            final var release = new java.util.concurrent.CountDownLatch(1);
            final var worker = read(screen, a -> (java.util.concurrent.ThreadPoolExecutor) field(owner(a), "worker"));
            worker.execute(() -> {
                try { release.await(30, java.util.concurrent.TimeUnit.SECONDS); }
                catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
            });
            try {
                onView(withId(R.id.library_refresh)).perform(click());
                onView(withId(R.id.library_cancel)).check(matches(isDisplayed()));
                assertEquals(before, actionBounds(screen));
                assertFalse(read(screen, a -> a.findViewById(R.id.live_receive).isEnabled()));
                assertTrue(read(screen, a -> bounds(a.findViewById(R.id.library_cleanup_status)).top >= before.get(3).bottom));
            } finally { release.countDown(); }
            state(screen, PrivateLibrarySession.State.LIBRARY);
            ViewTapReadiness.await(screen, a -> a.findViewById(R.id.live_receive), "Receive after Refresh");
            assertEquals(PrivateLibrarySession.CleanupOutcome.CHECKED, read(screen, a -> owner(a).cleanupOutcome));
            assertEquals(before, actionBounds(screen));
            assertTrue(read(screen, a -> bounds(a.findViewById(R.id.library_cleanup_status)).top >= before.get(3).bottom));
            onView(withId(R.id.live_receive)).perform(new androidx.test.espresso.action.GeneralClickAction(
                    androidx.test.espresso.action.Tap.SINGLE, view -> new float[]{x, y},
                    androidx.test.espresso.action.Press.FINGER, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0));
            assertEquals(0, monitor.getHits());
            state(screen, PrivateLibrarySession.State.LIVE);
            assertTrue(read(screen, a -> owner(a).liveReceive && !owner(a).liveRunning && owner(a).liveCode.isEmpty()));
            androidx.test.espresso.Espresso.pressBack();
            state(screen, PrivateLibrarySession.State.LIBRARY);
            tap(screen, 0, R.id.library_import);
            assertEquals(1, monitor.getHits());
            await(() -> read(screen, a -> !owner(a).picker), "Cancelled Import returns to Library");
            assertNull(read(screen, a -> owner(a).original));
            assertEquals(0, provider("status").getInt("opened"));
        } finally { instrumentation.removeMonitor(monitor); }
    }

    @Test public void warningPositionTracksOverflowAndRemovalWithoutAddingAnAction() throws Exception {
        try(var screen=launch();var finish=BoundedActivityAction.finishBeforeClose(screen)){
            BoundedActivityAction.onActivity(screen,a->{
                final var first=new LibraryWarnings.Card(R.string.live_received_scan_title,"scan",true);
                final var second=new LibraryWarnings.Card(R.string.library_warning_file_limit_title,"limit",true);
                final var warnings=new LibraryWarnings(a,java.util.List.of(first,second),false,selection->fail());
                measureWarning(warnings,LibraryViews.dp(a,320),LibraryViews.dp(a,900));
                assertTrue(warnings.canScrollHorizontally(1));
                for(int index=0;index<2;index++){
                    final var frame=(ViewGroup)warnings.findViewHolderForAdapterPosition(index).itemView;
                    final var panel=frame.getChildAt(0);
                    final TextView position=panel.findViewById(R.id.library_warning_position);
                    assertEquals(View.VISIBLE,position.getVisibility());
                    assertEquals(a.getString(R.string.library_warning_position,index+1,2),position.getText().toString());
                    assertEquals(a.getString(R.string.library_warning_position_spoken,index+1,2),panel.getStateDescription());
                    assertTrue(panel.isClickable() && panel.isFocusable());
                    assertFalse(position.isClickable() || position.isFocusable());
                    assertEquals(a.getString(R.string.library_warning_action,a.getText(index==0?first.title():second.title()),
                            a.getText(R.string.library_warning_details)),panel.getContentDescription());
                }
                assertTrue(warnings.remove(first,null));
                measureWarning(warnings,LibraryViews.dp(a,320),LibraryViews.dp(a,900));
                final var frame=(ViewGroup)warnings.findViewHolderForAdapterPosition(0).itemView;
                assertEquals(View.GONE,frame.findViewById(R.id.library_warning_position).getVisibility());
                assertNull(frame.getChildAt(0).getStateDescription());
                final var wide=new LibraryWarnings(a,java.util.List.of(first,second),false,selection->fail());
                measureWarning(wide,LibraryViews.dp(a,720),LibraryViews.dp(a,900));
                final var counter=wide.findViewById(R.id.library_warning_position);
                assertEquals(wide.canScrollHorizontally(1)?View.VISIBLE:View.GONE,counter.getVisibility());
            });
        }
    }

    @Test public void warningDetailsRetainBodyAndActionsWhenHeightShrinks() throws Exception {
        try(var screen=launch();var finish=BoundedActivityAction.finishBeforeClose(screen)){
            BoundedActivityAction.onActivity(screen,a->{
                final int width=LibraryViews.dp(a,280);
                final var heading=new TextView(a);
                heading.setMinimumHeight(LibraryViews.dp(a,180));
                final String body=a.getString(R.string.live_copy_cancelled_detail).repeat(20);
                final var dialog=new LibraryWarningDialog(a,heading,body,true);
                final TextView message=dialog.findViewById(R.id.library_warning_message);
                final var column=(ViewGroup)message.getParent();
                final var scroll=(android.widget.ScrollView)column.getParent();
                final var footer=(ViewGroup)dialog.close.getParent();
                assertEquals(a.getString(R.string.live_limit_close_details),dialog.close.getText().toString());
                assertEquals(a.getString(R.string.live_limit_hide_warning),dialog.dismiss.getText().toString());
                measureWarning(dialog,width,LibraryViews.dp(a,1200));
                assertSame(dialog,heading.getParent());
                assertSame(dialog,footer.getParent());
                measureWarning(dialog,width,footer.getHeight()+LibraryViews.dp(a,120));
                assertSame(column,heading.getParent());
                assertSame(dialog,footer.getParent());
                assertTrue(scroll.getHeight()>0 && scroll.canScrollVertically(1));
                assertTrue(footer.getBottom()<=dialog.getHeight());
                measureWarning(dialog,width,LibraryViews.dp(a,80));
                assertSame(column,footer.getParent());
                assertEquals(DisplayBreaks.text(body),message.getText().toString());
                assertTrue(message.getHeight()>0 && scroll.canScrollVertically(1));
                scroll.scrollTo(0,column.getHeight());
                assertTrue(scroll.canScrollVertically(-1));
                assertEquals(footer.getBottom(),scroll.getScrollY()+scroll.getHeight());
                measureWarning(dialog,width,LibraryViews.dp(a,1200));
                assertSame(dialog,heading.getParent());
                assertSame(dialog,footer.getParent());
                assertEquals(0,scroll.getScrollY());
                final var raw=new LibraryWarningDialog(a,new TextView(a),body,false);
                assertNull(raw.dismiss);
                assertEquals(a.getString(R.string.close),raw.close.getText().toString());
            });
        }
    }

    private static void measureWarning(View dialog,int width,int height){
        dialog.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.AT_MOST));
        dialog.layout(0,0,width,dialog.getMeasuredHeight());
    }

    @Test public void draftBackAndKeepEditingPreserveSelectionUntilExplicitDiscard() throws Exception {
        try(var screen=launch();var finish=BoundedActivityAction.finishBeforeClose(screen)){
            importFixture(screen,"post");state(screen,PrivateLibrarySession.State.CHOICE);
            tap(screen,0,R.id.library_choose_post);state(screen,PrivateLibrarySession.State.SELECT);
            range(screen,0,0,5);
            final var original=read(screen,a->owner(a).original);
            final var selected=read(screen,a->owner(a).draft.selections());
            assertEquals(1,selected.size());
            for(boolean keep:new boolean[]{false,true}){
                BoundedActivityAction.onActivity(screen,a->assertTrue(a.findViewById(R.id.library_back).performClick()));
                final String warning=read(screen,a->DisplayBreaks.text(a.getString(R.string.library_abandon_question)).toString());
                onView(withId(android.R.id.message)).inRoot(isDialog()).check(matches(withText(warning)));
                if(keep)onView(withId(android.R.id.button1)).inRoot(isDialog())
                        .check(matches(withText(R.string.draft_keep_editing))).perform(click());
                else androidx.test.espresso.Espresso.pressBack();
                state(screen,PrivateLibrarySession.State.SELECT);
                assertSame(original,read(screen,a->owner(a).original));
                assertEquals(selected,read(screen,a->owner(a).draft.selections()));
            }
            BoundedActivityAction.onActivity(screen,a->assertTrue(a.findViewById(R.id.library_back).performClick()));
            onView(withId(android.R.id.button2)).inRoot(isDialog())
                    .check(matches(withText(R.string.library_delete_pending_short))).perform(click());
            state(screen,PrivateLibrarySession.State.LIBRARY);
            assertNull(read(screen,a->owner(a).draft));
        }
    }

    @Test public void scanDetailsCloseAndBackKeepBannerAndHideExpiresWithScope() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var card = androidx.test.espresso.matcher.ViewMatchers.withTagKey(
                R.id.library_warning_title, is(R.string.live_received_scan_title));
        try (var screen = launch(); var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            // Enter keyboard mode, focus warning card, open details via keyboard, and verify
            // Close and Back both return focus to the warning card without test-driven requestFocus().
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_TAB);
            BoundedActivityAction.onActivity(screen, a -> {
                final LibraryWarnings row = a.findViewById(R.id.library_main)
                        .findViewWithTag(PrivateLibrarySession.WarningScope.LIBRARY);
                assertNotNull("Library warnings row present", row);
                row.focusCard(R.string.live_received_scan_title);
            });
            await(() -> read(screen, a -> {
                final View f = a.getCurrentFocus();
                return f != null && Integer.valueOf(R.string.live_received_scan_title)
                        .equals(f.getTag(R.id.library_warning_title));
            }), "Warning card focused in keyboard mode");

            // 1. Open via DPAD_CENTER, verify Close button is shown/clickable, activate Close
            // without entering touch mode, and verify focus returns to the warning card without
            // any test-driven requestFocus().
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
            onView(withId(R.id.library_warning_close_action)).inRoot(isDialog())
                    .check(matches(withText(R.string.live_limit_close_details)));
            BoundedActivityAction.onActivity(screen, a -> {
                final var dialog = (android.app.Dialog) field(a, "warningDialog");
                assertNotNull("Warning dialog open", dialog);
                assertTrue("Close button clickable", dialog.findViewById(R.id.library_warning_close_action).performClick());
            });
            await(() -> read(screen, a -> {
                final View f = a.getCurrentFocus();
                return field(a, "warningDialog") == null && a.hasWindowFocus() && f != null
                        && Integer.valueOf(R.string.live_received_scan_title)
                        .equals(f.getTag(R.id.library_warning_title));
            }), "Close returned keyboard focus to warning card without test-driven requestFocus");

            // 2. Reopen directly from the restored focus via DPAD_CENTER, dismiss via Back,
            // and verify focus automatically returns to the warning card again.
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
            onView(withId(R.id.library_warning_close_action)).inRoot(isDialog())
                    .check(matches(withText(R.string.live_limit_close_details)));
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            await(() -> read(screen, a -> {
                final View f = a.getCurrentFocus();
                return field(a, "warningDialog") == null && a.hasWindowFocus() && f != null
                        && Integer.valueOf(R.string.live_received_scan_title)
                        .equals(f.getTag(R.id.library_warning_title));
            }), "Back returned keyboard focus to warning card without test-driven requestFocus");

            // 3. Verify Hide dismissal persists across recreation and resets on scope change.
            // API 36 can restore focus while the closing dialog's dim layer still blocks input.
            // Wait for the window transition before injecting the single touch. Keep the focus
            // assertion above independent of this wait and never retry a dropped tap.
            instrumentation.getUiAutomation().waitForIdle(1_000, 10_000);
            ViewTapReadiness.await(screen, a -> {
                final View focused = a.getCurrentFocus();
                return focused != null && card.matches(focused) ? focused : null;
            }, "Restored warning card after Back");
            onView(card).perform(click());
            onView(withId(R.id.library_warning_dismiss_action)).inRoot(isDialog())
                    .check(matches(withText(R.string.live_limit_hide_warning))).perform(click());
            onView(allOf(card, isDisplayed())).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            screen.recreate();
            state(screen, PrivateLibrarySession.State.LIBRARY);
            onView(allOf(card, isDisplayed())).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            tap(screen, 0, R.id.live_receive);
            state(screen, PrivateLibrarySession.State.LIVE);
            androidx.test.espresso.Espresso.pressBack();
            state(screen, PrivateLibrarySession.State.LIBRARY);
            onView(card).check(matches(isDisplayed()));
        }
    }

    @Test public void mainMenuReachesNativeLibraryWithoutAnImportOrRoute() throws Exception {
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var monitor=instrumentation.addMonitor(PrivateLibraryActivity.class.getName(),new android.app.Instrumentation.ActivityResult(Activity.RESULT_CANCELED,null),true);
        try(final var main=ActivityScenario.launch(crypto.crab.app.purl.ui.MainActivity.class);final var finish=BoundedActivityAction.finishBeforeClose(main)){
            onView(anyOf(withId(R.id.home_overflow), withId(R.id.home_tools))).perform(click());
            assertEquals("Opening Home Menu does not launch Library", 0, monitor.getHits());
            onView(withId(R.id.private_library)).inRoot(isDialog()).perform(scrollTo(), click());
            assertEquals(1, monitor.getHits());
        }finally{instrumentation.removeMonitor(monitor);}
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            assertNull(read(screen,a->owner(a).original));assertEquals(0,provider("status").getInt("opened"));
            assertFalse(context.getPackageManager().getActivityInfo(new android.content.ComponentName(context,PrivateLibraryActivity.class),0).exported);
        }
    }
    @Test public void explicitRangesEditsReorderFullFinalPixelsKeepAndDeleteSurviveRecreation() throws Exception {
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            try {
                final int baseline=read(screen,a->owner(a).items.size());importFixture(screen,"post");state(screen,PrivateLibrarySession.State.CHOICE);
                tap(screen,0,R.id.library_choose_post);state(screen,PrivateLibrarySession.State.SELECT);
                assertEquals(0,(int)read(screen,a->owner(a).draft.count()));
                assertEquals(4,(int)read(screen,a->owner(a).draft.candidates().size()));
                assertTrue(read(screen,a->owner(a).source.isEmpty() && owner(a).author.isEmpty() && owner(a).date.isEmpty()));
                range(screen,0,0,5);
                tap(screen,4,R.id.library_add_image,1);range(screen,2,0,16);
                tap(screen,3,R.id.library_move_up,2);
                row(screen,1,R.id.library_remove,0);
                final var oldRows=read(screen,a->((RecyclerView)a.findViewById(R.id.library_rows)).getAdapter());
                final var oldRemove=read(screen,a->find(a.findViewById(R.id.library_rows),R.id.library_remove,0));
                tap(screen,1,R.id.library_remove,0);
                BoundedActivityAction.onActivity(screen,a->{
                    final RecyclerView rows=a.findViewById(R.id.library_rows);
                    assertNotSame(oldRows,rows.getAdapter());
                    final var surviving=owner(a).draft.selections();assertEquals(2,surviving.size());
                    oldRemove.performClick();assertEquals(surviving,owner(a).draft.selections());
                    bindRetiredRows(oldRows,rows,3);
                    assertEquals(surviving,owner(a).draft.selections());
                });
                row(screen,1,R.id.library_selected_text,0);
                BoundedActivityAction.onActivity(screen,a->((EditText)find(a.findViewById(R.id.library_rows),R.id.library_selected_text,0)).setText("Edited Ω\ncomplete text"));
                final var exactOwner=read(screen,PrivateLibraryDeviceTest::owner);screen.recreate();state(screen,PrivateLibrarySession.State.SELECT);
                assertSame(exactOwner,read(screen,PrivateLibraryDeviceTest::owner));assertEquals("Edited Ω\ncomplete text",read(screen,a->owner(a).textEdits.get(0)));
                assertEquals(1,provider("status").getInt("opened"));range(screen,0,0,5);
                tap(screen,3,R.id.library_move_up,2);
                final int metadata=read(screen,a->2+owner(a).draft.count()+owner(a).draft.candidates().size());
                row(screen,metadata,R.id.library_source,null);
                BoundedActivityAction.onActivity(screen,a->{((EditText)a.findViewById(R.id.library_source)).setText("https://example.invalid/unverified");((EditText)a.findViewById(R.id.library_author)).setText("Unverified author");});
                tap(screen,0,R.id.library_prepare);state(screen,PrivateLibrarySession.State.POST);
                assertEquals(3,(int)read(screen,a->owner(a).description.records().size()));assertEquals("Edited Ω\ncomplete text",read(screen,a->owner(a).description.records().get(0).text()));
                assertEquals("Alpha",read(screen,a->owner(a).description.records().get(1).text()));
                assertEquals("https://example.invalid/unverified",read(screen,a->owner(a).description.source()));
                row(screen,0,R.id.library_record,null);assertEquals("Edited Ω\ncomplete text",read(screen,a->((TextView)a.findViewById(R.id.library_record)).getText().toString()));
                tap(screen,0,R.id.library_next);state(screen,PrivateLibrarySession.State.POST);
                row(screen,0,R.id.library_record,null);assertEquals("Alpha",read(screen,a->((TextView)a.findViewById(R.id.library_record)).getText().toString()));
                tap(screen,0,R.id.library_next);state(screen,PrivateLibrarySession.State.POST);
                row(screen,0,R.id.library_image,null);
                BoundedActivityAction.onActivity(screen,a->{final var image=(ImageView)a.findViewById(R.id.library_image);assertNotNull(image.getDrawable());final var bitmap=owner(a).picture.bitmap;assertEquals(android.graphics.Color.RED,bitmap.getPixel(0,0));assertEquals(android.graphics.Color.WHITE,bitmap.getPixel(1,1));});
                final var decision=read(screen,a->owner(a).review.id());final long identity=read(screen,a->owner(a).item.id());
                screen.recreate();state(screen,PrivateLibrarySession.State.POST);assertEquals(decision,read(screen,a->owner(a).review.id()));assertEquals(1,provider("status").getInt("opened"));
                tap(screen,0,R.id.library_keep);state(screen,PrivateLibrarySession.State.POST);
                assertTrue(read(screen,a->owner(a).kept));assertEquals(baseline+1,(int)read(screen,a->owner(a).items.size()));
                BoundedActivityAction.onActivity(screen,a->{final var keep=a.findViewById(R.id.library_keep);assertFalse(keep.isEnabled());keep.performClick();});
                assertEquals(identity,(long)read(screen,a->owner(a).item.id()));assertEquals(baseline+1,(int)read(screen,a->owner(a).items.size()));
                tap(screen,0,R.id.library_delete);onView(withId(android.R.id.button1)).perform(click());state(screen,PrivateLibrarySession.State.LIBRARY);
                assertEquals(baseline,(int)read(screen,a->owner(a).items.size()));
            } finally {cleanOwnDecision(screen);}
        }
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static void bindRetiredRows(RecyclerView.Adapter old,RecyclerView rows,int position){
        final var holder=old.onCreateViewHolder(rows,0);
        old.onBindViewHolder(holder,position);
        assertEquals("A retired binding contains no replacement private content",0,((ViewGroup)holder.itemView).getChildCount());
    }
    @Test public void asymmetricExifJpegsSelectDerivePreviewKeepAndReopenWithCorrectPixels() throws Exception {
        for(boolean progressive:new boolean[]{false,true})for(int orientation:new int[]{6,8}) {
            final byte[] jpeg=crypto.crab.app.purl.fixtures.JpegOrientationFixture.jpeg(progressive);
            // BitmapFactory's unrotated synthetic reference distinguishes the intended EXIF transform.
            final var reference=android.graphics.BitmapFactory.decodeByteArray(jpeg,0,jpeg.length);
            assertEquals(16,reference.getWidth());assertEquals(8,reference.getHeight());
            long identity=0;
            try {
                try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
                    try {
                        importFixture(screen,"post-jpeg?orientation="+orientation+"&progressive="+progressive);
                        state(screen,PrivateLibrarySession.State.CHOICE);tap(screen,0,R.id.library_choose_post);state(screen,PrivateLibrarySession.State.SELECT);
                        assertEquals(0,(int)read(screen,a->owner(a).draft.count()));assertEquals(1,(int)read(screen,a->owner(a).draft.candidates().size()));
                        final var candidate=read(screen,a->owner(a).draft.candidates().get(0));assertTrue(candidate.image());assertEquals(8,candidate.width());assertEquals(16,candidate.height());
                        tap(screen,2,R.id.library_add_image,0);tap(screen,0,R.id.library_prepare);state(screen,PrivateLibrarySession.State.POST);
                        assertOrientedPixels(screen,reference,orientation);
                        identity=read(screen,a->owner(a).item.id());tap(screen,0,R.id.library_keep);state(screen,PrivateLibrarySession.State.POST);assertTrue(read(screen,a->owner(a).kept));
                    } finally {if(!read(screen,a->owner(a).kept))cleanOwnDecision(screen);}
                }
                await(()->!hasOwner(),"Original oriented image owner retired");
                try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
                    final long saved=identity;
                    final int position=read(screen,a->{for(int i=0;i<owner(a).items.size();i++)if(owner(a).items.get(i).id()==saved)return i+1;return -1;});assertTrue(position>0);
                    openCatalogItem(screen,saved);state(screen,PrivateLibrarySession.State.POST);assertOrientedPixels(screen,reference,orientation);
                    tap(screen,0,R.id.library_delete);onView(withId(android.R.id.button1)).perform(click());state(screen,PrivateLibrarySession.State.LIBRARY);identity=0;
                }
                await(()->!hasOwner(),"Reopened oriented image owner retired");
            } finally {
                reference.recycle();java.util.Arrays.fill(jpeg,(byte)0);
                if(identity!=0){await(()->!hasOwner(),"Failed oriented image screen closed");try(final var client=new OwnedLibraryClient(context)){for(final var item:client.list())if(item.id()==identity)client.delete(item);}}
            }
        }
    }
    private static void assertOrientedPixels(ActivityScenario<PrivateLibraryActivity> screen,android.graphics.Bitmap reference,int orientation) throws Exception {
        row(screen,0,R.id.library_image,null);
        BoundedActivityAction.onActivity(screen,a->{
            final var bitmap=owner(a).picture.bitmap;assertEquals(8,bitmap.getWidth());assertEquals(16,bitmap.getHeight());
            assertEquals(1,owner(a).description.records().size());
            for(int y=0;y<16;y++)for(int x=0;x<8;x++){
                final int expected=orientation==6?reference.getPixel(y,7-x):reference.getPixel(15-y,x);
                final int actual=bitmap.getPixel(x,y);assertEquals(255,android.graphics.Color.alpha(actual));
                assertTrue(Math.abs(android.graphics.Color.red(expected)-android.graphics.Color.red(actual))<=3);
                assertTrue(Math.abs(android.graphics.Color.green(expected)-android.graphics.Color.green(actual))<=3);
                assertTrue(Math.abs(android.graphics.Color.blue(expected)-android.graphics.Color.blue(actual))<=3);
            }
        });
    }
    @Test public void originalBlockedProviderCancelAndRotationNeverStartReplacementImport() throws Exception {
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            importFixture(screen,"blocked");await(()->provider("status").getInt("opened")==1,"Original provider entered");
            screen.recreate();assertEquals(1,provider("status").getInt("opened"));
            BoundedActivityAction.onActivity(screen,a->{final View cancel=a.findViewById(R.id.library_cancel);assertNotNull(cancel);assertTrue(cancel.performClick());});
            assertTrue(read(screen,a->owner(a).busy));assertEquals(1,provider("status").getInt("opened"));
            provider("release");state(screen,PrivateLibrarySession.State.LIBRARY);assertNull(read(screen,a->owner(a).original));assertEquals(1,provider("status").getInt("opened"));
        }
    }
    @Test public void keptPostReopensThroughAFreshScreenAndStorageBinding() throws Exception {
        long identity=0;java.util.UUID oldReview=null;
        try {
            try(final var first=launch();final var finish=BoundedActivityAction.finishBeforeClose(first)){
                importFixture(first,"post");state(first,PrivateLibrarySession.State.CHOICE);tap(first,0,R.id.library_choose_post);state(first,PrivateLibrarySession.State.SELECT);
                range(first,0,0,5);tap(first,0,R.id.library_prepare);state(first,PrivateLibrarySession.State.POST);
                identity=read(first,a->owner(a).item.id());oldReview=read(first,a->owner(a).review.id());tap(first,0,R.id.library_keep);state(first,PrivateLibrarySession.State.POST);
            }
            await(()->!hasOwner(),"Original selection owner closed");
            try(final var second=launch();final var finish=BoundedActivityAction.finishBeforeClose(second)){
                final long saved=identity;final var before=oldReview;
                final int position=read(second,a->{for(int i=0;i<owner(a).items.size();i++)if(owner(a).items.get(i).id()==saved)return i+1;return -1;});assertTrue(position>0);
                openCatalogItem(second,saved);state(second,PrivateLibrarySession.State.POST);
                assertTrue(read(second,a->owner(a).kept));assertEquals(saved,(long)read(second,a->owner(a).item.id()));assertNotEquals(before,read(second,a->owner(a).review.id()));
                assertEquals("Alpha",read(second,a->owner(a).description.records().get(0).text()));assertEquals(1,provider("status").getInt("opened"));
                tap(second,0,R.id.library_delete);
                final var stale=new AtomicReference<View>();BoundedActivityAction.onActivity(second,a->stale.set(((androidx.appcompat.app.AlertDialog)field(a,"confirmation")).getButton(android.content.DialogInterface.BUTTON_POSITIVE)));
                onView(withId(android.R.id.button2)).perform(click());BoundedActivityAction.onActivity(second,a->stale.get().performClick());
                assertEquals(PrivateLibrarySession.State.POST,read(second,a->owner(a).state));assertTrue(read(second,a->owner(a).kept));
                tap(second,0,R.id.library_delete);onView(withId(android.R.id.button1)).perform(click());state(second,PrivateLibrarySession.State.LIBRARY);identity=0;
            }
        } finally {
            if(identity!=0){await(()->!hasOwner(),"Failed test's own screen closed");try(final var client=new OwnedLibraryClient(context)){
                for(final var item:client.list())if(item.id()==identity)client.delete(item);
            }}
        }
    }
    private static byte[] largeRawSourceFixture() {
        // Original cold-start reproducer. The per-item charge fits, but exceeds remaining aggregate capacity.
        final var ascii=java.nio.charset.StandardCharsets.US_ASCII;
        final byte[] head=("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=BOUND\r\n\r\n"
                +"--BOUND\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Location: https://example.org/\r\n\r\n"
                +"<html><body>small</body></html>\r\n--BOUND\r\nContent-Type: application/octet-stream\r\n"
                +"Content-Transfer-Encoding: base64\r\nContent-Location: https://example.org/test\r\n\r\n").getBytes(ascii);
        final byte[] row=("QUJD".repeat(19)+"\r\n").getBytes(ascii);
        final byte[] tail="--BOUND--\r\n".getBytes(ascii);
        final byte[] bytes=java.util.Arrays.copyOf(head,11_691_599);
        assertEquals(0,(bytes.length-head.length-tail.length)%row.length);
        for(int i=head.length;i<bytes.length-tail.length;i+=row.length)System.arraycopy(row,0,bytes,i,row.length);
        System.arraycopy(tail,0,bytes,bytes.length-tail.length,tail.length);
        return bytes;
    }
    private static void assertSourceRows(ActivityScenario<PrivateLibraryActivity> screen,
            java.util.Map<Long,OwnedLibraryClient.Item> own, boolean unavailable) {
        BoundedActivityAction.onActivity(screen,a->{
            final var session=owner(a);
            assertEquals(PrivateLibrarySession.Notice.NONE,session.notice);
            for(final var exact:own.values()) {
                final var displayed=session.items.stream().filter(item->item.id()==exact.id()).findFirst().orElseThrow();
                assertEquals(exact.length(),displayed.length());
                assertArrayEquals(exact.digest(),displayed.digest());
                assertTrue(session.sourceRows.get(exact.id()).matches(displayed));
                final var source=LibrarySourceProjection.source(session.sourceRows,displayed);
                if(unavailable && exact.length()==11_691_599)assertNull(source);
                else assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY,source);
            }
        });
    }
    @Test public void rawSourceMemoryLimitPreservesListAndOrdinarySource() throws Exception {
        final var own=new java.util.LinkedHashMap<Long,OwnedLibraryClient.Item>();
        try {
            for(final byte[] bytes:new byte[][]{largeRawSourceFixture(),labelFixture("https://example.invalid/")}) {
                try(final var client=new OwnedLibraryClient(context)) {
                    final var exact=client.store(OwnedLibraryClient.Kind.RAW_PAGE,bytes);
                    own.put(exact.id(),exact);
                    boolean kept=false;
                    try{assertEquals(exact.id(),client.keep(client.review(exact,1)));kept=true;}
                    finally{if(!kept)client.delete(exact);}
                }
            }
            assertEquals(2,own.size());
            try(final var client=new OwnedLibraryClient(context);
                    final var metadata=client.reserveMemory(LibrarySourceProjection.METADATA_BYTES)) {
                final long charge=8L*1024*1024+5L*11_691_599;
                assertTrue(charge<64L*1024*1024);
                try(final var unexpected=client.reserveMemory(charge)){fail("Expected aggregate capacity refusal");}
                catch(OwnedLibraryClient.MemoryLimit expected){assertTrue(client.isAlive());}
            }
            try(final var screen=ActivityScenario.launch(PrivateLibraryActivity.class);
                    final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
                state(screen,PrivateLibrarySession.State.LIBRARY);
                assertSourceRows(screen, own, false);
                final var session = read(screen, PrivateLibraryDeviceTest::owner);
                final var worker = (java.util.concurrent.ExecutorService) field(session, "worker");
                final var client = (OwnedLibraryClient) field(session, "client");
                final var baseline = worker.submit(client::refresh).get(10, java.util.concurrent.TimeUnit.SECONDS);
                final var held = worker.submit(() -> client.reserveMemory(56L * 1024 * 1024))
                        .get(10, java.util.concurrent.TimeUnit.SECONDS);
                try {
                    // Force a real cold category read for the larger page only. The 8 MiB
                    // storage workspace no longer fits, while the other label stays cached.
                    BoundedActivityAction.onActivity(screen, a -> {
                        final var cached = new java.util.LinkedHashMap<>(session.sourceRows);
                        assertNotNull(cached.remove(own.keySet().iterator().next()));
                        session.sourceRows = java.util.Collections.unmodifiableMap(cached);
                        session.reload();
                    });
                    state(screen, PrivateLibrarySession.State.LIBRARY);
                    assertSourceRows(screen, own, true);
                } finally {
                    worker.submit(() -> { held.close(); return null; }).get(10, java.util.concurrent.TimeUnit.SECONDS);
                }
                BoundedActivityAction.onActivity(screen, a -> session.reload());
                state(screen, PrivateLibrarySession.State.LIBRARY);
                assertSourceRows(screen, own, false);
                assertEquals(baseline, worker.submit(client::refresh).get(10, java.util.concurrent.TimeUnit.SECONDS));
            }
        } finally {
            await(()->!hasOwner(),"Library owner retired before fixture cleanup");
            try(final var client=new OwnedLibraryClient(context)) {
                for(final var current:client.list())if(own.containsKey(current.id())) {
                    final var exact=own.get(current.id());
                    assertEquals(exact.length(),current.length());
                    assertArrayEquals(exact.digest(),current.digest());
                    client.delete(current);
                }
            }
        }
    }
    @Test public void rawSourceLabelsComeFromExactKeptBytesAcrossColdLocalesAndReload() throws Exception {
        final var oldLanguage=crypto.crab.app.purl.utils.SharedPreferencesUtils.getAppLanguage(context);
        final boolean oldTor=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean torRunning=crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context,org.torproject.jni.TorService.class);
        final var own=new java.util.LinkedHashMap<Long,OwnedLibraryClient.Item>();
        final var payloads=new java.util.LinkedHashMap<Long,byte[]>();
        final var categories=new java.util.LinkedHashMap<Long,crypto.crab.app.purl.utils.ViewerDestination.Kind>();
        try {
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseTor(context,true));
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseJavascript(context,true));
            // Actual picker -> original Raw renderer -> explicit Keep exercises the seeded projection.
            PrivateLibrarySession firstOwner;Object firstMemory;
            try(final var first=launch();final var finish=BoundedActivityAction.finishBeforeClose(first)) {
                importFixture(first,"import");state(first,PrivateLibrarySession.State.CHOICE);
                tap(first,0,R.id.library_choose_raw);state(first,PrivateLibrarySession.State.RAW);
                await(()->read(first,a->owner(a).rawReady),"Original Raw preview before explicit Keep");
                final var exact=read(first,a->owner(a).item);
                own.put(exact.id(),exact);payloads.put(exact.id(),ArchiveResearchProvider.bytes(true));
                tap(first,0,R.id.library_keep);state(first,PrivateLibrarySession.State.RAW);
                categories.put(exact.id(),crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY);
                assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY,
                        read(first,a->LibrarySourceProjection.source(owner(a).sourceRows,exact)));
                firstOwner=read(first,PrivateLibraryDeviceTest::owner);firstMemory=field(firstOwner,"sourceMetadata");assertNotNull(firstMemory);
                BoundedActivityAction.onActivity(first,a->owner(a).backToLibrary());state(first,PrivateLibrarySession.State.LIBRARY);
                assertEquals(1,provider("status").getInt("opened"));
            }
            await(()->!hasOwner(),"Original seeded Library owner retired");
            assertEquals(Boolean.TRUE,field(firstMemory,"released"));
            assertTrue(((java.util.Map<?,?>)field(field(firstOwner,"client"),"memories")).isEmpty());
            final String onion="pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
            for(final String source:new String[]{"http://"+onion+"/","http://demo.i2p/",""}) {
                final byte[] bytes=labelFixture(source);final OwnedLibraryClient.Item exact;
                try(final var client=new OwnedLibraryClient(context)) {
                    exact=client.store(OwnedLibraryClient.Kind.RAW_PAGE,bytes);boolean kept=false;
                    own.put(exact.id(),exact);
                    try {assertEquals(exact.id(),client.keep(client.review(exact,1)));kept=true;}
                    finally{if(!kept)client.delete(exact);}
                }
                own.put(exact.id(),exact);payloads.put(exact.id(),bytes);
                categories.put(exact.id(),source.isEmpty()?crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID:
                        crypto.crab.app.purl.utils.ViewerDestination.classifyUrl(source).kind());
            }
            for(final String language:new String[]{"en","cs","es","ru"}) {
                assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppLanguage(context,language));
                PrivateLibrarySession originalOwner;Object originalMemory;
                try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
                    originalOwner=read(screen,PrivateLibraryDeviceTest::owner);originalMemory=field(originalOwner,"sourceMetadata");assertNotNull(originalMemory);
                    assertEquals(language,read(screen,a->a.getResources().getConfiguration().getLocales().get(0).getLanguage()));
                    final var originalLabels=read(screen,a->owner(a).sourceRows);
                    tap(screen,0,R.id.library_kept_card);
                    for(final var exact:own.values()) {
                        onView(withId(R.id.library_catalog_search)).inRoot(isDialog()).perform(replaceText(Long.toString(exact.id())));
                        BoundedActivityAction.onActivity(screen,a->{
                            final var displayed=owner(a).items.stream().filter(item->item.id()==exact.id()).findFirst().orElseThrow();
                            assertEquals(exact.length(),displayed.length());assertArrayEquals(exact.digest(),displayed.digest());
                            final var kind=categories.get(exact.id());assertEquals(kind,LibrarySourceProjection.source(owner(a).sourceRows,displayed));
                            final var row=find(activeDialog(a).getWindow().getDecorView(),R.id.library_item,exact.id());
                            assertNotNull(row);
                            final String label=withoutWrappingMarkers(visibleText(row));
                            assertTrue(label.contains(a.getString(R.string.destination_offline_snapshot)));
                            assertTrue(label.contains(crypto.crab.app.purl.utils.DestinationLabels.savedSource(a,kind)));
                            assertFalse(label.contains(a.getString(R.string.destination_source_unavailable)));
                        });
                        // This helper posts its own bounded main-thread observation.
                        assertNull(i2pPreparation());
                    }
                    onView(withId(R.id.library_catalog_close)).inRoot(isDialog()).perform(click());
                    screen.recreate();state(screen,PrivateLibrarySession.State.LIBRARY);
                    assertSame(originalOwner,read(screen,PrivateLibraryDeviceTest::owner));assertSame(originalMemory,field(originalOwner,"sourceMetadata"));
                    BoundedActivityAction.onActivity(screen,a->owner(a).reload());state(screen,PrivateLibrarySession.State.LIBRARY);
                    for(final long id:own.keySet())assertSame(originalLabels.get(id),read(screen,a->owner(a).sourceRows.get(id)));
                    assertEquals(1,provider("status").getInt("opened"));
                    assertEquals(torRunning,crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context,org.torproject.jni.TorService.class));
                }
                await(()->!hasOwner(),"Original cold Library owner retired");
                assertEquals(Boolean.TRUE,field(originalMemory,"released"));
                assertTrue(((java.util.Map<?,?>)field(field(originalOwner,"client"),"memories")).isEmpty());
            }
            try(final var client=new OwnedLibraryClient(context);final var memory=client.reserveMemory(65536)) {
                for(final var exact:own.values())assertArrayEquals(payloads.get(exact.id()),client.read(exact,memory));
            }
        } finally {
            try {
                await(()->!hasOwner(),"Only original test owner may retire before fixture cleanup");
                try(final var client=new OwnedLibraryClient(context)) {
                    for(final var current:client.list())if(own.containsKey(current.id())) {
                        final var exact=own.get(current.id());assertEquals(exact.length(),current.length());assertArrayEquals(exact.digest(),current.digest());client.delete(current);
                    }
                }
            } finally {
                assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppLanguage(context,oldLanguage));
                assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseTor(context,oldTor));
                assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseJavascript(context,oldJs));
            }
        }
    }
    private static byte[] labelFixture(String source) {
        final String html="<!doctype html><html><a href='http://outgoing.i2p/'>Unrelated link</a><body>Exact local bytes</body></html>";
        return (source.isEmpty()?html:"MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=owned\r\n\r\n--owned\r\nContent-Type: text/html; charset=utf-8\r\nContent-Location: "+source+"\r\n\r\n"+html+"\r\n--owned--\r\n")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
    @Test public void shippedLocalesReachSelectionPreviewAndLocalizedWarnings() throws Exception {
        final var previous=crypto.crab.app.purl.utils.SharedPreferencesUtils.getAppLanguage(context);
        try {
            for(final var locale:new String[]{"en","cs","es","ru"}){
                assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppLanguage(context,locale));
                try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
                    try {
                        assertEquals(locale,read(screen,a->a.getResources().getConfiguration().getLocales().get(0).getLanguage()));
                        final String title=read(screen,a->a.getString(a.presentation().skin()==crypto.crab.app.purl.utils.Appearance.Skin.CLEAR?R.string.appearance_library:R.string.library_title));
                        assertEquals(title,read(screen,a->((TextView)a.findViewById(R.id.library_title)).getText().toString()));
                        importFixture(screen,"post");state(screen,PrivateLibrarySession.State.CHOICE);tap(screen,0,R.id.library_choose_post);state(screen,PrivateLibrarySession.State.SELECT);
                        assertEquals(0,(int)read(screen,a->owner(a).draft.count()));range(screen,0,0,5);tap(screen,0,R.id.library_prepare);state(screen,PrivateLibrarySession.State.POST);
                        assertEquals("Alpha",read(screen,a->owner(a).description.records().get(0).text()));
                        row(screen,0,R.id.library_warning_row,null);
                        final var card = androidx.test.espresso.matcher.ViewMatchers.withTagKey(
                                R.id.library_warning_title, is(R.string.live_received_scan_title));
                        final String scanLabel = read(screen, a -> DisplayBreaks.text(a.getText(R.string.live_received_scan_title)));
                        onView(card).check(matches(hasDescendant(allOf(withText(scanLabel), isDisplayed())))).perform(click());
                        final String expected = read(screen, a -> a.getString(R.string.library_warning_risk)
                                + "\n\n" + a.getString(R.string.library_warning_selected_post));
                        onView(withId(R.id.library_warning_message)).inRoot(isDialog()).check((view, missing) -> {
                            if (missing != null) throw missing;
                            assertEquals(expected, withoutWrappingMarkers(((TextView) view).getText().toString()));
                        });
                        onView(withId(R.id.library_warning_dismiss_action)).inRoot(isDialog()).perform(click());
                        row(screen,0,R.id.library_retained_scan_status,null);
                        onView(withId(R.id.library_retained_scan_status)).check(matches(allOf(withText(scanLabel), isDisplayed())));
                        row(screen,0,R.id.library_keep,null);
                    } finally {cleanOwnDecision(screen);}
                }
                await(()->!hasOwner(),"Locale screen owner retired");
            }
        } finally {assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppLanguage(context,previous));}
    }
    private static String withoutWrappingMarkers(String value) {
        return value.replace(String.valueOf(DisplayBreaks.ZWSP), "")
                .replace(String.valueOf(DisplayBreaks.WJ), "").replace(DisplayBreaks.NBSP, ' ');
    }
    private static boolean containsText(View view,String text){
        if(view instanceof TextView label && text.contentEquals(label.getText()))return true;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)if(containsText(group.getChildAt(i),text))return true;return false;
    }
    @Test public void maximumSingleImageGetsACompleteNativePreviewWithoutOverlappingRetiredDecodeBudget() throws Exception {
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            try {
                importFixture(screen,"post-large");state(screen,PrivateLibrarySession.State.CHOICE);tap(screen,0,R.id.library_choose_post);state(screen,PrivateLibrarySession.State.SELECT);
                tap(screen,3,R.id.library_add_image,1);assertEquals(1,(int)read(screen,a->owner(a).draft.count()));
                tap(screen,0,R.id.library_prepare);state(screen,PrivateLibrarySession.State.POST);
                assertEquals(1,(int)read(screen,a->owner(a).description.records().size()));
                row(screen,0,R.id.library_image,null);
                BoundedActivityAction.onActivity(screen,a->{final var bitmap=owner(a).picture.bitmap;assertEquals(2000,bitmap.getWidth());assertEquals(2000,bitmap.getHeight());assertEquals(android.graphics.Color.RED,bitmap.getPixel(0,0));assertEquals(android.graphics.Color.RED,bitmap.getPixel(1999,1999));});
            } finally {cleanOwnDecision(screen);}
        }
    }
    @Test public void rawSetupBackAndCloseReusePageAndMemoryUntilDiscard() throws Exception {
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            for(String fixture:new String[]{"raw-http","raw-large"}){
                try {
                    importFixture(screen,fixture);state(screen,PrivateLibrarySession.State.CHOICE);
                    tap(screen,0,R.id.library_choose_raw);state(screen,PrivateLibrarySession.State.RAW);
                    await(()->read(screen,a->owner(a).rawReady),"Raw display ready");
                    final var page=read(screen,a->owner(a).raw);
                    final Object memory=read(screen,a->field(owner(a),"rawMemory"));
                    assertNotNull(memory);
                    for(int i=0;i<3;i++){
                        BoundedActivityAction.onActivity(screen,a->assertTrue(a.findViewById(R.id.live_send).performClick()));
                        state(screen,PrivateLibrarySession.State.LIVE);
                        assertTrue(read(screen,a->!owner(a).liveRunning && !owner(a).liveConsent && !page.hasRenderer()));
                        if(i==1){row(screen,0,R.id.live_back,null);BoundedActivityAction.onActivity(screen,a->assertTrue(a.findViewById(R.id.live_back).performClick()));}
                        else BoundedActivityAction.onActivity(screen,a->a.getOnBackPressedDispatcher().onBackPressed());
                        state(screen,PrivateLibrarySession.State.RAW);
                        await(()->read(screen,a->owner(a).rawReady),"Raw renderer rebound");
                        assertSame(page,read(screen,a->owner(a).raw));
                        assertSame(memory,read(screen,a->field(owner(a),"rawMemory")));
                    }
                } finally {cleanOwnDecision(screen);}
                assertNull(read(screen,a->field(owner(a),"rawMemory")));
                assertNull(read(screen,a->owner(a).raw));
            }
        }
    }

    @Test public void archiveNamesUseOnlyBoundedHostOrNeutralFallback() {
        for(String[] pair:new String[][]{
            {"https://example.org/path?key=private#hidden","example_org"},
            {"http://demo:sample@example.org:8080/a","example_org"},
            {"https://[::1]:8080/","page"},{"https://bad host/","page"},
            {"https://example.org:65536/","page"},{"file:///tmp/private","page"},
            {"https://"+"a.".repeat(65)+"org/","page"},{null,"page"}}){
            String name=crypto.crab.app.purl.utils.WebViewUtils.getExportFileName(pair[0],"mht");
            assertTrue(name,name.startsWith("website-"+pair[1]+"-v_") && name.endsWith(".mht"));
        }
    }

    @Test public void rawHttpIdentifiersStaySavedResourcesWithoutAnOnlineLease() throws Exception {
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            try {
                importFixture(screen,"raw-http");state(screen,PrivateLibrarySession.State.CHOICE);tap(screen,0,R.id.library_choose_raw);state(screen,PrivateLibrarySession.State.RAW);
                await(()->read(screen,a->owner(a).rawReady),"HTTP-identified raw root served locally");
                assertTrue(read(screen,a->owner(a).raw.base.startsWith("http://")));
                assertEquals("archive-probe",read(screen,a->((RawPageRenderer)field(a,"rawRenderer")).view.getTitle()));
                assertTrue(read(screen,a->((RawPageRenderer)field(a,"rawRenderer")).view.getSettings().getBlockNetworkLoads()));
            } finally {cleanOwnDecision(screen);}
        }
    }
    @Test public void providerAndFormatRefusalsAreDistinctFromZeroUsableCandidatesAndRemainRecoverable() throws Exception {
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            try {
                final int baseline=read(screen,a->owner(a).items.size());
                importFixture(screen,"fail-export");state(screen,PrivateLibrarySession.State.LIBRARY);assertEquals(PrivateLibrarySession.Notice.PROVIDER,read(screen,a->owner(a).notice));
                importFixture(screen,"bad-format");state(screen,PrivateLibrarySession.State.LIBRARY);assertEquals(PrivateLibrarySession.Notice.SOURCE,read(screen,a->owner(a).notice));
                importFixture(screen,"empty");state(screen,PrivateLibrarySession.State.CHOICE);tap(screen,0,R.id.library_choose_post);state(screen,PrivateLibrarySession.State.SELECT);
                assertTrue(read(screen,a->owner(a).draft.candidates().isEmpty()));assertEquals(PrivateLibrarySession.Notice.NONE,read(screen,a->owner(a).notice));
                // The availability message lives in the chapter after the metadata and selection.
                BoundedActivityAction.onActivity(screen,a->((RecyclerView)a.findViewById(R.id.library_rows)).scrollToPosition(1));
                await(()->read(screen,a->containsText(a.findViewById(R.id.library_rows),a.getString(R.string.library_no_candidates))),
                        "The empty available-content chapter explains why nothing can be added");
                tap(screen,0,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);
                importFixture(screen,"ambiguous");state(screen,PrivateLibrarySession.State.CHOICE);tap(screen,0,R.id.library_choose_post);state(screen,PrivateLibrarySession.State.CHOICE);
                assertEquals(PrivateLibrarySession.Notice.SOURCE,read(screen,a->owner(a).notice));assertNull(read(screen,a->owner(a).draft));
                tap(screen,0,R.id.library_delete);state(screen,PrivateLibrarySession.State.LIBRARY);assertEquals(baseline,(int)read(screen,a->owner(a).items.size()));
            } finally {cleanOwnDecision(screen);}
        }
    }
    @Test public void rawLinksCancelLocallyConfirmOneChildAndRecoverOnlyOnExplicitDisplay() throws Exception {
        final var browser=new WebActivityJavaScriptTest();browser.setUp();
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final var wire=new AtomicReference<okhttp3.Request>();
        final var clients=crypto.crab.app.purl.utils.TorUtils.class.getDeclaredField("httpClientNoTor");clients.setAccessible(true);
        final var builder=crypto.crab.app.purl.utils.TorUtils.getHttpClient(false).newBuilder();
        builder.interceptors().add(0,chain->{if(chain.request().url().encodedPath().equals("/fixture"))wire.set(chain.request());return chain.proceed(chain.request());});clients.set(null,builder.build());
        final var monitor=instrumentation.addMonitor(ArchiveOnlineActivity.class.getName(),null,false);
        WebActivity child=null;
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            try {
                importFixture(screen,"raw-links");state(screen,PrivateLibrarySession.State.CHOICE);tap(screen,0,R.id.library_choose_raw);state(screen,PrivateLibrarySession.State.RAW);
                await(()->read(screen,a->owner(a).rawReady),"Original raw local display ready");final var page=read(screen,a->owner(a).raw);
                final var controller=crypto.crab.app.purl.tor.TorController.get(context);final long generation=controller.snapshot().generation;
                tap(screen,0,R.id.archive_links);onView(withId(android.R.id.text1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
                assertNull(wire.get());
                await(() -> read(screen, a -> {
                    final var links = (ArchiveLinksController) field(a, "rawLinks");
                    final var dialog = (androidx.appcompat.app.AlertDialog) field(links, "dialog");
                    if (dialog == null) return false;
                    final View scope = rawConsentScope(dialog);
                    final View cancel = scope.findViewById(android.R.id.button2);
                    final var visible = new android.graphics.Rect();
                    if (cancel != null && cancel.isShown() && cancel.getHeight() > 0
                            && cancel.getGlobalVisibleRect(visible)
                            && visible.height() >= Math.round(cancel.getHeight() * .95f)) return true;
                    if (scope instanceof android.widget.ListView rows && rows.canScrollVertically(1)) {
                        // The Clear confirmation button is part of the list row, below the fold.
                        rows.scrollListBy(Math.max(1, rows.getHeight() / 4));
                    }
                    return false;
                }), "Raw Links Cancel can scroll fully into view");
                onView(allOf(withId(android.R.id.button2),isDisplayed())).inRoot(isDialog()).perform(click());
                if (read(screen, a -> !LibraryViews.zorro(a)))
                    onView(withId(R.id.library_raw_links_close)).inRoot(isDialog()).perform(click());
                awaitRawLinksClosed(screen);
                assertNull(wire.get());assertTrue(page.hasRenderer());assertEquals(generation,controller.snapshot().generation);
                // Changing the global setting cannot change the local session's frozen Direct choice.
                assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseTor(context,true));
                tap(screen,0,R.id.archive_links);onView(withId(android.R.id.text1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
                BoundedActivityAction.onActivity(screen,a->{
                    final var links=(ArchiveLinksController)field(a,"rawLinks");final var dialog=(androidx.appcompat.app.AlertDialog)field(links,"dialog");
                    final View consent=rawConsentScope(dialog);
                    assertEquals(a.getString(R.string.archive_online_confirmation,"https://purl.invalid/fixture",a.getString(R.string.archive_route_direct)),visibleRawConsent(consent));
                    final View yes=consent.findViewById(android.R.id.button1);assertTrue(yes.performClick());yes.performClick();
                });
                child=(WebActivity)instrumentation.waitForMonitorWithTimeout(monitor,10000);assertNotNull("Separate real child Activity",child);
                await(()->wire.get()!=null,"Confirmed child GET reached controlled adapter");assertFalse(page.hasRenderer());
                assertEquals("GET",wire.get().method());assertEquals("https://purl.invalid/fixture",wire.get().url().toString());assertNull(wire.get().body());
                for(final var header:new String[]{"Referer","Origin","Content-Location"})assertNull(wire.get().header(header));
                assertEquals(1,((java.util.concurrent.atomic.AtomicInteger)field(browser,"pageRequests")).get());
                final var shown=child;mainAction(shown::finish);await(shown::isDestroyed,"Original online child destroyed");child=null;
                state(screen,PrivateLibrarySession.State.RAW);assertFalse(page.hasRenderer());assertNull(read(screen,a->field(a,"rawRenderer")));
                tap(screen,0,R.id.library_display_raw);await(()->read(screen,a->owner(a).rawReady),"Explicit retained-byte recovery ready");assertSame(page,read(screen,a->owner(a).raw));
                assertEquals(1,provider("status").getInt("opened"));assertEquals(1,((java.util.concurrent.atomic.AtomicInteger)field(browser,"pageRequests")).get());
            } finally {if(child!=null){final var shown=child;mainAction(shown::finish);await(shown::isDestroyed,"Failed test child destroyed");child=null;}cleanOwnDecision(screen);}
        } finally {instrumentation.removeMonitor(monitor);browser.tearDown();}
    }
    @Test public void rawI2pLinkRetiresOriginalReaderAndRequiresExplicitLocalRecovery() throws Exception {
        I2pBrowsingDeviceTest.requireUnmapped("demo.i2p");
        checkRawI2pLink("raw-i2p-links", "http://demo.i2p/a?q=1#saved");
    }
    @Test public void rawFullAddressChildRequiresSeparateStartAndHasNoShortcut() throws Exception {
        checkRawI2pLink("raw-i2p-b32", "http://" + "a".repeat(52) + ".b32.i2p/a?q=1#saved");
    }
    private void checkRawI2pLink(String fixture, String target) throws Exception {
        final var instrumentation=InstrumentationRegistry.getInstrumentation();
        final boolean oldTor=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafe=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final boolean nativeTor=crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context,org.torproject.jni.TorService.class);
        final Object previous=i2pPreparation();final long torGeneration=crypto.crab.app.purl.tor.TorController.get(context).snapshot().generation;
        assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseTor(context,true));
        assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseJavascript(context,false));
        assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseSafeBrowsing(context,false));
        final var monitor=instrumentation.addMonitor(crypto.crab.app.purl.i2p.I2pVisitActivity.class.getName(),null,false);
        crypto.crab.app.purl.i2p.I2pVisitActivity child=null;
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            try {
                importFixture(screen,fixture);state(screen,PrivateLibrarySession.State.CHOICE);
                tap(screen,0,R.id.library_choose_raw);state(screen,PrivateLibrarySession.State.RAW);
                await(()->read(screen,a->owner(a).rawReady),"Original Raw renderer ready");
                final var page=read(screen,a->owner(a).raw);final var original=read(screen,a->(RawPageRenderer)field(a,"rawRenderer"));
                final var review=read(screen,a->owner(a).review);final long identity=read(screen,a->owner(a).item.id());
                final var blob=new java.io.File(context.getNoBackupFilesDir(),"owned-content-v1/p-"+String.format(java.util.Locale.ROOT,"%016x",identity));
                final byte[] exact=new String(ArchiveResearchProvider.bytes(true),java.nio.charset.StandardCharsets.UTF_8)
                        .replace("</body>","<a href='" + target + "'>I2P fixture</a></body>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                assertArrayEquals(exact,java.nio.file.Files.readAllBytes(blob.toPath()));
                assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY,page.document.sourceKind);
                assertTrue(read(screen,a->containsText(a.findViewById(R.id.library_rows),a.getString(R.string.destination_offline_snapshot))));
                assertTrue(read(screen, a -> {
                    final String source = crypto.crab.app.purl.utils.DestinationLabels.savedSource(a, page.document.sourceKind);
                    final String metadata = source + " · " + a.getString(R.string.live_bytes, (long) exact.length)
                            + " · " + a.getString(R.string.library_stamp_pending);
                    return containsText(a.findViewById(R.id.library_rows), DisplayBreaks.text(metadata));
                }));
                rawI2pConfirmation(screen,target,false);assertEquals(0,monitor.getHits());assertTrue(page.hasRenderer());assertSame(original,read(screen,a->field(a,"rawRenderer")));
                assertSame(previous,i2pPreparation());assertEquals(torGeneration,crypto.crab.app.purl.tor.TorController.get(context).snapshot().generation);
                rawI2pConfirmation(screen,target,true);
                child=(crypto.crab.app.purl.i2p.I2pVisitActivity)instrumentation.waitForMonitorWithTimeout(monitor,10000);assertNotNull("Actual fixed I2P entry",child);
                final var shown=child;
                mainAction(()->{
                    assertTrue((Boolean)field(original,"destroyed"));assertFalse(page.hasRenderer());
                    assertFalse(shown.isFinishing());assertNotNull(field(shown,"archiveEntry"));assertNull(field(shown,"preparation"));
                });
                final var ready = new AtomicBoolean();
                await(() -> {
                    mainAction(() -> ready.set(I2pBrowsingDeviceTest.offers(shown, fixture.equals("raw-i2p-links")
                            ? R.string.i2p_address_add : R.string.i2p_visit_start)
                            && shown.findViewById(R.id.activity_web_view) != null));
                    return ready.get();
                }, "The actual I2P child mounts its Start control");
                mainAction(() -> {
                    assertFalse(shown.isFinishing());assertNull(field(shown,"preparation"));
                    assertEquals("0",((TextView)shown.findViewById(R.id.request_counter_value)).getText().toString());
                    final android.webkit.WebView view=shown.findViewById(R.id.activity_web_view);
                    assertFalse(view.getSettings().getJavaScriptEnabled());assertTrue(view.getSettings().getBlockNetworkLoads());
                    assertFalse(shown.findViewById(R.id.i2p_visit_load).isEnabled());
                    final TextView start = shown.findViewById(R.id.i2p_visit_start);
                    if (fixture.equals("raw-i2p-links")) {
                        assertEquals(shown.getString(R.string.i2p_address_add), start.getText().toString());
                        assertNull(field(shown,"confirmation"));
                        assertEquals(shown.getString(R.string.i2p_address_missing),
                                shown.<TextView>findViewById(R.id.viewer_route_reason).getText().toString());
                    } else {
                        assertTrue(start.performClick());
                    }
                });
                if (!fixture.equals("raw-i2p-links")) await(() -> {
                    mainAction(() -> ready.set(StartChoiceChecks.ready(field(shown, "confirmation"))));
                    return ready.get();
                }, "Child identity observation");
                mainAction(() -> {
                    if (!fixture.equals("raw-i2p-links")) {
                        final var dialog=(androidx.appcompat.app.AlertDialog)field(shown,"confirmation");assertNotNull(dialog);
                        StartChoiceChecks.plain(dialog, R.string.i2p_visit_start_confirm);
                        assertTrue(dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick());
                    }
                    assertNull(field(shown,"preparation"));shown.finish();
                });
                await(shown::isDestroyed,"Original I2P entry destroyed");child=null;
                await(()->read(screen,Activity::hasWindowFocus),"Original Raw parent foreground");
                state(screen,PrivateLibrarySession.State.RAW);assertSame(page,read(screen,a->owner(a).raw));assertSame(review,read(screen,a->owner(a).review));
                assertFalse(page.hasRenderer());assertNull(read(screen,a->field(a,"rawRenderer")));
                screen.recreate();state(screen,PrivateLibrarySession.State.RAW);
                assertSame(page,read(screen,a->owner(a).raw));assertSame(review,read(screen,a->owner(a).review));assertFalse(page.hasRenderer());
                assertNull(read(screen,a->field(a,"rawRenderer")));assertArrayEquals(exact,java.nio.file.Files.readAllBytes(blob.toPath()));
                tap(screen,0,R.id.library_display_raw);await(()->read(screen,a->owner(a).rawReady),"Explicit original Raw byte recovery");
                final var reconstructed=read(screen,a->(RawPageRenderer)field(a,"rawRenderer"));assertNotSame(original,reconstructed);
                assertSame(page,read(screen,a->owner(a).raw));assertEquals(1,provider("status").getInt("opened"));assertEquals(1,monitor.getHits());
                assertSame(previous,i2pPreparation());assertEquals(torGeneration,crypto.crab.app.purl.tor.TorController.get(context).snapshot().generation);
                assertEquals(nativeTor,crypto.crab.app.purl.tor.TorActivity.isServiceRunning(context,org.torproject.jni.TorService.class));
                assertArrayEquals(exact,java.nio.file.Files.readAllBytes(blob.toPath()));
            } finally {if(child!=null){final var shown=child;mainAction(shown::finish);await(shown::isDestroyed,"Failed test's exact I2P entry closed");}cleanOwnDecision(screen);}
        } finally {
            instrumentation.removeMonitor(monitor);
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseTor(context,oldTor));
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseJavascript(context,oldJs));
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseSafeBrowsing(context,oldSafe));
        }
    }
    private static Object i2pPreparation() throws Exception {
        final var value=new AtomicReference<Object>();
        mainAction(()->{
            try {final var method=crypto.crab.app.purl.i2p.I2pController.class.getDeclaredMethod("get");method.setAccessible(true);
                value.set(field(method.invoke(null),"active"));}
            catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
        });return value.get();
    }
    static void rawI2pConfirmation(ActivityScenario<PrivateLibraryActivity> screen,String target,boolean positive) throws Exception {
        tap(screen,0,R.id.archive_links);
        BoundedActivityAction.onActivity(screen,a->{
            final var links=(ArchiveLinksController)field(a,"rawLinks");final var list=(androidx.appcompat.app.AlertDialog)field(links,"dialog");
            final android.widget.ListView rows=list.findViewById(R.id.library_raw_links_list);
            assertEquals(1,rows.getCount()-rows.getHeaderViewsCount()-rows.getFooterViewsCount());
        });
        onView(withId(android.R.id.text1)).inRoot(isDialog()).perform(click());
        final var dialog = read(screen, a -> {
            final var links = (ArchiveLinksController) field(a, "rawLinks");
            final var current = (androidx.appcompat.app.AlertDialog) field(links, "dialog");
            final View consent = rawConsentScope(current);
            assertEquals(a.getString(R.string.archive_i2p_confirmation,target,a.getString(R.string.i2p_visit_start),a.getString(R.string.load_page)),
                    visibleRawConsent(consent));
            return current;
        });
        final int command = positive ? android.R.id.button1 : android.R.id.button2;
        final boolean inline = read(screen, a -> rawConsentScope(dialog) instanceof android.widget.ListView);
        // Clear puts the decision inside a scrolling list row. Neither the presence of the
        // button nor performClick() proves that a user could reach the actual target.
        final View action = ViewTapReadiness.await(screen, a -> {
            final var links = (ArchiveLinksController) field(a, "rawLinks");
            if (field(links, "dialog") != dialog) return null;
            final View scope = rawConsentScope(dialog);
            final View button = scope.findViewById(command);
            if (scope instanceof android.widget.ListView rows) {
                final var visible = new android.graphics.Rect();
                if (button == null || !button.getGlobalVisibleRect(visible) || visible.height() < button.getHeight()) {
                    if (rows.canScrollVertically(1)) rows.scrollListBy(Math.max(1, rows.getHeight() / 4));
                    return null;
                }
            }
            return button;
        }, positive ? "Raw I2P confirmation" : "Raw I2P Cancel");
        tapRawDecision(action, positive ? "Confirm" : "Cancel");
        if (!positive) {
            if (inline) {
                final View close = ViewTapReadiness.await(screen, a -> {
                    final var links = (ArchiveLinksController) field(a, "rawLinks");
                    if (field(links, "dialog") != dialog || (int) field(links, "expandedLink") != -1
                            || rawConsentScope(dialog).findViewById(android.R.id.button2) != null) return null;
                    return dialog.findViewById(R.id.library_raw_links_close);
                }, "Close after the inline I2P confirmation collapses");
                tapRawDecision(close, "Close");
            }
            awaitRawLinksClosed(screen);
        }
    }

    private static void tapRawDecision(View button, String command) {
        final var events = new java.util.concurrent.atomic.AtomicInteger();
        final var location = new AtomicReference<String>();
        onView(sameInstance(button)).inRoot(withDecorView(sameInstance(button.getRootView()))).perform(
                new androidx.test.espresso.ViewAction() {
                    @Override public org.hamcrest.Matcher<View> getConstraints() { return isDisplayed(); }
                    @Override public String getDescription() { return "Observe touch delivery to Raw " + command; }
                    @Override public void perform(androidx.test.espresso.UiController ui, View view) {
                        final int[] xy = new int[2];
                        view.getLocationOnScreen(xy);
                        location.set(xy[0] + "," + xy[1] + " " + view.getWidth() + "x" + view.getHeight());
                        view.setOnTouchListener((target, event) -> {
                            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) events.getAndUpdate(v -> v | 1);
                            if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) events.getAndUpdate(v -> v | 2);
                            return false;
                        });
                    }
                }, click());
        assertEquals("Raw " + command + " must receive DOWN and UP at " + location.get(), 3, events.get());
    }

    private static void awaitRawLinksClosed(ActivityScenario<PrivateLibraryActivity> screen) throws Exception {
        try {
            await(() -> read(screen, a -> {
                final var links = (ArchiveLinksController) field(a, "rawLinks");
                return a.hasWindowFocus() && field(links, "dialog") == null;
            }), "Raw parent takes focus after the local dialog closes");
        } catch (AssertionError failure) {
            final String state = read(screen, a -> {
                final var links = (ArchiveLinksController) field(a, "rawLinks");
                final var dialog = (androidx.appcompat.app.AlertDialog) field(links, "dialog");
                return "parentFocus=" + a.hasWindowFocus() + " resumed=" + field(a, "resumed")
                        + " zorro=" + LibraryViews.zorro(a) + " expanded=" + field(links, "expandedLink")
                        + " dialog=" + (dialog == null ? "none" : "showing=" + dialog.isShowing()
                        + " focused=" + dialog.getWindow().getDecorView().hasWindowFocus());
            });
            throw new AssertionError("Raw dismissal " + state, failure);
        }
    }

    private static String visibleRawConsent(View scope) {
        // AppCompat can keep a hidden default message before the custom consent view.
        final var matches=new java.util.ArrayList<ViewerUrlTextView>();
        collectConsent(scope,matches);
        assertEquals("One displayed Raw destination and route",1,matches.size());
        return matches.get(0).getText().toString();
    }
    private static void collectConsent(View view,java.util.List<ViewerUrlTextView> matches) {
        if(!view.isShown())return;
        if(view instanceof ViewerUrlTextView text && text.getId()==android.R.id.message
                && text.getGlobalVisibleRect(new android.graphics.Rect()))matches.add(text);
        if(view instanceof ViewGroup group)
            for(int i=0;i<group.getChildCount();i++)collectConsent(group.getChildAt(i),matches);
    }
    private static View rawConsentScope(androidx.appcompat.app.AlertDialog dialog) {
        final View inline=dialog.findViewById(R.id.library_raw_links_list);
        return inline==null?dialog.getWindow().getDecorView():inline;
    }
    private static void mainAction(Runnable action) throws Exception {
        final var handler=new android.os.Handler(android.os.Looper.getMainLooper());final var task=new java.util.concurrent.FutureTask<Void>(action,null);
        assertTrue(handler.post(task));try{task.get(5,java.util.concurrent.TimeUnit.SECONDS);}finally{task.cancel(false);handler.removeCallbacks(task);}
    }
    @Test public void rawUsesOriginalOfflineBytesAndEmbeddedPixelsAcrossRecreationKeepAndDelete() throws Exception {
        final boolean oldTor=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldCapture=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppProtectScreenContent(context);
        assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseTor(context,false));
        assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseJavascript(context,true));
        assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppProtectScreenContent(context,false));
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)){
            try {
                final int baseline=read(screen,a->owner(a).items.size());importFixture(screen,"import");state(screen,PrivateLibrarySession.State.CHOICE);
                tap(screen,0,R.id.library_choose_raw);state(screen,PrivateLibrarySession.State.RAW);
                row(screen,0,R.id.library_raw_view,null);
                await(()->read(screen,a->owner(a).rawReady),"Original raw root rendered");
                BoundedActivityAction.onActivity(screen,a->{
                    final var renderer=(RawPageRenderer)field(a,"rawRenderer");final var settings=renderer.view.getSettings();
                    assertEquals("archive-probe",renderer.view.getTitle());assertFalse(settings.getJavaScriptEnabled());assertTrue(settings.getLoadsImagesAutomatically());
                    assertTrue(settings.getBlockNetworkLoads());assertFalse(settings.getAllowFileAccess());assertFalse(settings.getAllowContentAccess());assertFalse(settings.getDomStorageEnabled());
                    assertEquals(android.webkit.WebSettings.LOAD_NO_CACHE,settings.getCacheMode());
                    assertNull(owner(a).description);assertEquals(OwnedLibraryClient.Kind.RAW_PAGE,owner(a).item.kind());
                });
                final var originalRenderer=read(screen,a->field(a,"rawRenderer"));
                final var originalStatus=read(screen,a->field(a,"rawStatus"));
                BoundedActivityAction.onActivity(screen,a->{final RecyclerView list=a.findViewById(R.id.library_rows);list.setItemAnimator(null);list.getAdapter().notifyItemChanged(0);});
                await(()->read(screen,a->field(a,"rawStatus")!=originalStatus),"Raw row actually rebound");
                BoundedActivityAction.onActivity(screen,a->{final var renderer=(RawPageRenderer)field(a,"rawRenderer");assertSame("Rebinding keeps the original renderer",originalRenderer,renderer);
                    assertTrue("Renderer still owns the same local page",renderer.owns(owner(a).raw));assertNotNull("Renderer remains attached",renderer.view.getParent());assertTrue(owner(a).rawReady);});
                // Actual displayed saved SVG pixels, independently of script settings. No screenshot is persisted.
                row(screen,0,R.id.library_raw_view,null);
                await(()->greenPixels(screen)>100,"Saved embedded image actually displayed");
                final var originalPage=read(screen,a->owner(a).raw);final var originalReview=read(screen,a->owner(a).review.id());
                final long identity=read(screen,a->owner(a).item.id());
                final var blob=new java.io.File(context.getNoBackupFilesDir(),"owned-content-v1/p-"+String.format(java.util.Locale.ROOT,"%016x",identity));
                assertTrue(blob.isFile());assertArrayEquals(ArchiveResearchProvider.bytes(true),java.nio.file.Files.readAllBytes(blob.toPath()));
                assertEquals("crypto.crab.app.purl.model.PrivateContentBackupAgent",context.getApplicationInfo().backupAgentName);
                screen.recreate();state(screen,PrivateLibrarySession.State.RAW);assertSame(originalPage,read(screen,a->owner(a).raw));assertEquals(originalReview,read(screen,a->owner(a).review.id()));
                assertEquals(1,provider("status").getInt("opened"));await(()->read(screen,a->owner(a).rawReady),"Retained local bytes reconstructed");
                tap(screen,0,R.id.library_keep);state(screen,PrivateLibrarySession.State.RAW);assertTrue(read(screen,a->owner(a).kept));
                assertEquals(baseline+1,(int)read(screen,a->owner(a).items.size()));
                tap(screen,0,R.id.library_delete);onView(withId(android.R.id.button1)).perform(click());state(screen,PrivateLibrarySession.State.LIBRARY);
                assertFalse(blob.exists());assertFalse(originalPage.hasRenderer());assertThrows(java.io.IOException.class,originalPage::beginRenderer);
                assertEquals(baseline,(int)read(screen,a->owner(a).items.size()));
            } finally {cleanOwnDecision(screen);}
        } finally {
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseTor(context,oldTor));
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppUseJavascript(context,oldJs));
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppProtectScreenContent(context,oldCapture));
        }
    }
    private static int greenPixels(ActivityScenario<PrivateLibraryActivity> screen){
        final var bounds=new android.graphics.Rect();read(screen,a->{final View view=a.findViewById(R.id.library_raw_view);assertNotNull(view);view.getGlobalVisibleRect(bounds);return true;});
        final var image=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();assertNotNull(image);int count=0;
        try {for(int y=Math.max(0,bounds.top);y<Math.min(bounds.bottom,image.getHeight());y+=4)for(int x=Math.max(0,bounds.left);x<Math.min(bounds.right,image.getWidth());x+=4){
            final int c=image.getPixel(x,y);if(Math.abs(android.graphics.Color.red(c)-17)<8 && Math.abs(android.graphics.Color.green(c)-203)<8 && Math.abs(android.graphics.Color.blue(c)-119)<8)count++;
        }}finally{image.recycle();}return count;
    }
    @Test public void rawFailureStatesSurviveHeaderRebind() throws Exception {
        try(final var screen=launch();final var finish=BoundedActivityAction.finishBeforeClose(screen)) {
            try {
                importFixture(screen,"raw-http");state(screen,PrivateLibrarySession.State.CHOICE);tap(screen,0,R.id.library_choose_raw);state(screen,PrivateLibrarySession.State.RAW);
                await(()->read(screen,a->owner(a).rawReady),"Local Raw ready before controlled failure");
                final Object renderer=read(screen,a->field(a,"rawRenderer"));final Object page=read(screen,a->owner(a).raw);
                for(boolean limited:new boolean[]{false,true}){
                    BoundedActivityAction.onActivity(screen,a->{try{var failed=RawPageRenderer.class.getDeclaredField("failed");failed.setAccessible(true);failed.setBoolean(renderer,true);var limit=RawPageRenderer.class.getDeclaredField("limited");limit.setAccessible(true);limit.setBoolean(renderer,limited);@SuppressWarnings("unchecked") var ready=(java.util.function.Consumer<Boolean>)field(renderer,"ready");ready.accept(false);}catch(ReflectiveOperationException e){throw new AssertionError(e);}});
                    final int expected=limited?R.string.library_limit_error:R.string.library_raw_display_error;
                    assertEquals((String)read(screen,a->a.getString(expected)),(String)read(screen,a->((TextView)field(a,"rawStatus")).getText().toString()));
                    final Object before=read(screen,a->field(a,"rawStatus"));
                    BoundedActivityAction.onActivity(screen,a->{RecyclerView list=a.findViewById(R.id.library_rows);list.setItemAnimator(null);list.scrollToPosition(0);list.getAdapter().notifyItemChanged(0);});
                    await(()->read(screen,a->field(a,"rawStatus")!=before),"Raw failure header actually rebound");
                    BoundedActivityAction.onActivity(screen,a->{assertSame(renderer,field(a,"rawRenderer"));assertSame(page,owner(a).raw);assertFalse(owner(a).rawReady);assertEquals(a.getString(expected),((TextView)field(a,"rawStatus")).getText().toString());assertFalse(((android.widget.Button)field(a,"rawSend")).isEnabled());});
                    row(screen,0,R.id.library_keep,null);
                    BoundedActivityAction.onActivity(screen,a->{View keep=find(LibraryControlViews.scope(a,R.id.library_keep),R.id.library_keep,null);assertNotNull("Keep is present",keep);assertFalse("Keep remains disabled",keep.isEnabled());});
                    BoundedActivityAction.onActivity(screen,a->((RecyclerView)a.findViewById(R.id.library_rows)).scrollToPosition(0));
                    android.util.Log.i("P054LibraryFailure","controlled "+(limited?"limit":"failure")+" preserved after actual rebind");
                }
            } finally {cleanOwnDecision(screen);}
        }
    }

    private static String collectText(View root) {
        if (root == null) return "";
        final var sb = new StringBuilder();
        if (root instanceof TextView tv && tv.getText() != null) sb.append(tv.getText()).append('\n');
        if (root instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) sb.append(collectText(group.getChildAt(i)));
        }
        return sb.toString();
    }

    @Test public void refreshWithRetainedItemAndKeyboardFocusRestoresControls() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final byte[] rawBytes = labelFixture("https://example.invalid/");
        final OwnedLibraryClient.Item keptItem;
        try (final var client = new OwnedLibraryClient(context)) {
            final var stored = client.store(OwnedLibraryClient.Kind.RAW_PAGE, rawBytes);
            boolean kept = false;
            try {
                assertEquals(stored.id(), client.keep(client.review(stored, 1)));
                kept = true;
            } finally {
                if (!kept) client.delete(stored);
            }
            keptItem = stored;
        }
        final var notifyUi = PrivateLibrarySession.class.getDeclaredMethod("notifyUi");
        notifyUi.setAccessible(true);
        try {
            try (final var screen = launch(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
                await(() -> read(screen, a -> !owner(a).items.isEmpty()
                        && a.findViewById(R.id.library_refresh) != null
                        && a.findViewById(R.id.library_refresh).isShown()), "Kept item and Refresh visible");
                final int beforeCount = read(screen, a -> owner(a).items.size());
                assertTrue("At least one retained item present", beforeCount >= 1);
                final var beforeBounds = actionBounds(screen);

                // Enter keyboard mode, focus library_refresh, hold worker, activate via DPAD_CENTER.
                instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_TAB);
                BoundedActivityAction.onActivity(screen, a -> assertTrue(a.findViewById(R.id.library_refresh).requestFocus()));
                await(() -> read(screen, a -> a.findViewById(R.id.library_refresh).isFocused()), "Refresh focused via keyboard");

                final var release = new java.util.concurrent.CountDownLatch(1);
                final var worker = read(screen, a -> (java.util.concurrent.ThreadPoolExecutor) field(owner(a), "worker"));
                worker.execute(() -> {
                    try { release.await(30, java.util.concurrent.TimeUnit.SECONDS); }
                    catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
                });
                try {
                    instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
                    await(() -> read(screen, a -> a.findViewById(R.id.library_cancel) != null
                            && a.findViewById(R.id.library_cancel).isShown()), "Pending cleanup cancel shown during keyboard Refresh");
                    assertEquals("Action bounds preserved during CHECKING", beforeBounds, actionBounds(screen));
                    assertEquals("Retained item count preserved during cleanup", beforeCount, (int) read(screen, a -> owner(a).items.size()));
                } finally {
                    release.countDown();
                }
                await(() -> read(screen, a -> owner(a).cleanupOutcome == PrivateLibrarySession.CleanupOutcome.CHECKED
                        && a.findViewById(R.id.library_refresh).isEnabled()
                        && a.findViewById(R.id.live_receive).isEnabled()), "Refresh completed and controls restored");
                assertEquals("Action bounds preserved after CHECKED", beforeBounds, actionBounds(screen));
                assertEquals("Retained item preserved after cleanup", beforeCount, (int) read(screen, a -> owner(a).items.size()));

                // Observe settled keyboard focus BEFORE any test-driven requestFocus(), then reach
                // Receive and Refresh purely via real keyboard TAB navigation (zero requestFocus()).
                BoundedActivityAction.onActivity(screen, a -> {
                    final View settled = a.getCurrentFocus();
                    assertNotNull("Settled keyboard focus retained inside activity after cleanup", settled);
                    assertTrue("Settled focus view is attached and shown", settled.isAttachedToWindow() && settled.isShown());
                });
                boolean reachedReceive = false;
                boolean reachedRefresh = false;
                for (int step = 0; step < 30 && !(reachedReceive && reachedRefresh); step++) {
                    final int focusedId = read(screen, a -> a.getCurrentFocus() == null ? View.NO_ID : a.getCurrentFocus().getId());
                    if (focusedId == R.id.live_receive) reachedReceive = true;
                    if (focusedId == R.id.library_refresh) reachedRefresh = true;
                    if (!(reachedReceive && reachedRefresh)) {
                        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_TAB);
                    }
                }
                assertTrue("Receive reachable via real keyboard TAB after cleanup", reachedReceive);
                assertTrue("Refresh reachable via real keyboard TAB after cleanup", reachedRefresh);

                // Exercise all three remaining cleanup outcomes (PENDING, REFUSED, TRANSFER_FAILED)
                // with retained content, verifying stable action positions and distinct recovery controls.
                final var origStatus = read(screen, a -> owner(a).status);
                assertNotNull("Library status present", origStatus);
                final var pendingStatus = new OwnedLibraryClient.Status(
                        origStatus.pending(), origStatus.kept(), origStatus.items(), 1, false);

                // 1. PENDING (adding tombstone=1 introduces the pending-cleanup warning banner above
                // library_rows, so action positions stay identical across PENDING, REFUSED and
                // TRANSFER_FAILED and return to beforeBounds once retry clears tombstones to 0).
                assertEquals(PrivateLibrarySession.CleanupOutcome.PENDING,
                        PrivateLibrarySession.cleanupResult(PrivateLibrarySession.State.LIBRARY,
                                PrivateLibrarySession.Notice.NONE, pendingStatus));
                BoundedActivityAction.onActivity(screen, a -> {
                    final var s = owner(a);
                    s.status = pendingStatus;
                    s.cleanupOutcome = PrivateLibrarySession.CleanupOutcome.PENDING;
                    try { notifyUi.invoke(s); } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                });
                await(() -> read(screen, a -> {
                    final String txt = collectText(a.findViewById(R.id.library_cleanup_status));
                    return txt.contains(a.getString(R.string.library_cleanup_still_pending))
                            && txt.contains(a.getString(R.string.library_pending_cleanup, 1));
                }), "PENDING cleanup card rendered with pending count");
                final var pendingBounds = actionBounds(screen);
                assertTrue("PENDING status sits below landing actions",
                        read(screen, a -> bounds(a.findViewById(R.id.library_cleanup_status)).top >= pendingBounds.get(3).bottom));
                assertEquals("Retained item preserved in PENDING", beforeCount, (int) read(screen, a -> owner(a).items.size()));
                assertTrue("Refresh/retry enabled in PENDING", read(screen, a -> a.findViewById(R.id.library_refresh).isEnabled()));

                // 2. REFUSED
                assertEquals(PrivateLibrarySession.CleanupOutcome.REFUSED,
                        PrivateLibrarySession.cleanupResult(PrivateLibrarySession.State.LIBRARY,
                                PrivateLibrarySession.Notice.STORAGE, pendingStatus));
                BoundedActivityAction.onActivity(screen, a -> {
                    final var s = owner(a);
                    s.status = pendingStatus;
                    s.cleanupOutcome = PrivateLibrarySession.CleanupOutcome.REFUSED;
                    s.cleanupRefusal = PrivateLibrarySession.Notice.STORAGE;
                    try { notifyUi.invoke(s); } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                });
                await(() -> read(screen, a -> {
                    final String txt = collectText(a.findViewById(R.id.library_cleanup_status));
                    return txt.contains(a.getString(R.string.library_cleanup_still_pending))
                            && txt.contains(a.getString(R.string.library_storage_error));
                }), "REFUSED cleanup card rendered with storage error body");
                assertEquals("Action bounds preserved in REFUSED", pendingBounds, actionBounds(screen));
                assertTrue("REFUSED status sits below landing actions",
                        read(screen, a -> bounds(a.findViewById(R.id.library_cleanup_status)).top >= pendingBounds.get(3).bottom));
                assertEquals("Retained item preserved in REFUSED", beforeCount, (int) read(screen, a -> owner(a).items.size()));
                assertTrue("Refresh/retry enabled in REFUSED", read(screen, a -> a.findViewById(R.id.library_refresh).isEnabled()));

                // 3. TRANSFER_FAILED (driven through production PrivateLibrarySession.leaveLive())
                final var liveReturnField = PrivateLibrarySession.class.getDeclaredField("liveReturn");
                liveReturnField.setAccessible(true);
                BoundedActivityAction.onActivity(screen, a -> {
                    final var s = owner(a);
                    s.status = pendingStatus;
                    s.state = PrivateLibrarySession.State.LIVE;
                    try { liveReturnField.set(s, PrivateLibrarySession.State.LIBRARY); }
                    catch (IllegalAccessException e) { throw new AssertionError(e); }
                    s.liveRunning = false;
                    s.liveDone = true;
                    s.liveEnd = PrivateLibrarySession.LiveEnd.FAILED;
                    s.leaveLive();
                });
                assertEquals("leaveLive() sets TRANSFER_FAILED when cleanup retryable",
                        PrivateLibrarySession.CleanupOutcome.TRANSFER_FAILED,
                        read(screen, a -> owner(a).cleanupOutcome));
                await(() -> read(screen, a -> {
                    final View card = a.findViewById(R.id.library_cleanup_status);
                    final String txt = collectText(card);
                    final View retry = card == null ? null : card.findViewById(R.id.library_retry_cleanup);
                    return txt.contains(a.getString(R.string.library_transfer_failed))
                            && txt.contains(a.getString(R.string.library_cleanup_error))
                            && retry != null && retry.isShown() && retry.isEnabled();
                }), "TRANSFER_FAILED card rendered with inline retry control");
                assertEquals("Action bounds preserved in TRANSFER_FAILED", pendingBounds, actionBounds(screen));
                assertTrue("TRANSFER_FAILED status sits below landing actions",
                        read(screen, a -> bounds(a.findViewById(R.id.library_cleanup_status)).top >= pendingBounds.get(3).bottom));
                assertEquals("Retained item preserved in TRANSFER_FAILED", beforeCount, (int) read(screen, a -> owner(a).items.size()));

                // Activate inline retry control from TRANSFER_FAILED and verify real recovery to CHECKED.
                BoundedActivityAction.onActivity(screen, a -> {
                    final View retry = a.findViewById(R.id.library_cleanup_status).findViewById(R.id.library_retry_cleanup);
                    assertTrue("Inline retry control performs click", retry.performClick());
                });
                await(() -> read(screen, a -> owner(a).cleanupOutcome == PrivateLibrarySession.CleanupOutcome.CHECKED
                        && a.findViewById(R.id.library_refresh).isEnabled()), "TRANSFER_FAILED retry recovered to CHECKED");
                assertEquals("Action bounds return to baseline after TRANSFER_FAILED retry clears tombstones",
                        beforeBounds, actionBounds(screen));
                assertEquals("Retained item preserved after TRANSFER_FAILED retry", beforeCount, (int) read(screen, a -> owner(a).items.size()));
            }
        } finally {
            await(() -> !hasOwner(), "Library owner retired before fixture cleanup");
            try (final var client = new OwnedLibraryClient(context)) {
                client.delete(keptItem);
            }
        }
    }
}
