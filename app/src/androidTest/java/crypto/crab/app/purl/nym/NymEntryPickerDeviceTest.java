package crypto.crab.app.purl.nym;

import static crypto.crab.app.purl.FirstLineAlignment.assertAligned;

import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ViewTapReadiness;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.withDecorView;
import static org.hamcrest.Matchers.sameInstance;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

/** Offline picker checks. Supply an in-flight directory only while the UI subscribes. */
@RunWith(AndroidJUnit4.class)
public final class NymEntryPickerDeviceTest {
    private static CompletableFuture<List<NymEntryCatalog.Gateway>> open(Runnable show) {
        final var result = new CompletableFuture<List<NymEntryCatalog.Gateway>>();
        synchronized (NymEntryCatalog.class) {
            try {
                final var field = NymEntryCatalog.class.getDeclaredField("currentFetch");
                field.setAccessible(true);
                final var original = field.get(null);
                field.set(null, result);
                try {
                    show.run();
                } finally {
                    field.set(null, original);
                }
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        }
        return result;
    }

    private static void notice(NymEntryPicker picker, int expected) {
        final TextView message = picker.findViewById(R.id.nym_picker_notice);
        assertEquals(android.view.View.VISIBLE, message.getVisibility());
        assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE, message.getAccessibilityLiveRegion());
        final var icon = picker.findViewById(R.id.nym_entry_failure_icon);
        if (expected == R.string.nym_entry_load_failed) {
            final var back = picker.findViewById(R.id.nym_exit_back).getContentDescription().toString().trim();
            final var entry = message.getContext().getString(R.string.nym_mixnet_entry);
            final var text = message.getText().toString();
            assertEquals(message.getContext().getString(expected, back, entry), text);
            assertTrue(text.contains(back) && text.indexOf(entry) > text.indexOf(back));
            assertEquals(android.view.View.VISIBLE, icon.getVisibility());
            assertEquals(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO, icon.getImportantForAccessibility());
            assertNull(message.getBackground());
            assertNotNull(picker.findViewById(R.id.nym_picker_notice_row).getBackground());
            final var lead = new android.text.SpannedString(message.getText());
            final var spans = lead.getSpans(0, lead.length(), android.text.style.StyleSpan.class);
            assertEquals(1, spans.length);
            assertEquals(text.indexOf('\n'), lead.getSpanEnd(spans[0]));
        } else {
            assertEquals(message.getContext().getString(expected), message.getText().toString());
            assertEquals(android.view.View.GONE, icon.getVisibility());
        }
    }

    @Test public void failedEntryKeepsChoiceAndOnlyReopeningLoadsAgain() throws InterruptedException {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final String saved = NymEntryPicker.savedGateway(context);
        final String identity = "A".repeat(32);
        final var accepted = new ArrayList<String>();
        final var current = new AtomicReference<NymEntryPicker>();
        final var laidOut = new java.util.concurrent.CountDownLatch(1);
        try (var screen = ActivityScenario.launch(NymMixnetSettingsActivity.class)) {
            screen.onActivity(owner -> {
                final var picker = NymEntryPicker.forSettings(owner, () -> fail("Unexpected Save"));
                current.set(picker);
                final var result = open(picker::showForOwner);
                notice(picker, R.string.nym_entry_loading);
                picker.findViewById(R.id.nym_entry_failure_icon).addOnLayoutChangeListener(
                        (icon, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                            if (icon.isShown() && bottom > top) laidOut.countDown();
                        });
                result.completeExceptionally(new java.io.IOException());
            });
            assertTrue("Failure icon laid out", laidOut.await(5, java.util.concurrent.TimeUnit.SECONDS));
            screen.onActivity(owner -> {
                final var picker = current.get();
                notice(picker, R.string.nym_entry_load_failed);
                final TextView message = picker.findViewById(R.id.nym_picker_notice);
                final TextView entry = owner.findViewById(R.id.nym_mixnet_entry_open).findViewById(R.id.nym_mixnet_choice_title);
                assertTrue(message.getText().toString().contains(entry.getText()));
                final var icon = picker.findViewById(R.id.nym_entry_failure_icon);
                assertAligned(icon, message);
                final float center = icon.getY() + icon.getHeight() / 2f - message.getY();
                assertTrue("Icon aligns with first line", center > 0 && center < message.getBaseline());
                assertEquals(saved == null, picker.findViewById(R.id.nym_exit_apply).isEnabled());
                final EditText search = picker.findViewById(R.id.nym_exit_search);
                search.setText("unmatched-query");
                assertNull(search.getError());
                assertEquals(android.view.View.GONE, picker.findViewById(R.id.nym_exit_empty).getVisibility());
                assertFalse(picker.findViewById(R.id.nym_exit_apply).isEnabled());
                notice(picker, R.string.nym_entry_load_failed);
                search.setText("");
                assertEquals(1, ((ListView) picker.findViewById(R.id.nym_exit_list)).getCount());
                assertEquals(saved == null, picker.findViewById(R.id.nym_exit_apply).isEnabled());
                picker.dismiss();
                final var late = NymEntryPicker.forSession(owner, true, null, accepted::add);
                final var stale = open(late::showForOwner);
                late.dismiss();
                final var manual = NymEntryPicker.forSession(owner, true, identity, accepted::add);
                current.set(manual);
                open(manual::showForOwner).completeExceptionally(new java.io.IOException());
                stale.complete(List.of());
            });
            screen.onActivity(owner -> {
                final var picker = current.get();
                notice(picker, R.string.nym_entry_load_failed);
                assertFalse(picker.findViewById(R.id.nym_exit_apply).isEnabled());
                assertEquals(ListView.INVALID_POSITION,
                        ((ListView) picker.findViewById(R.id.nym_exit_list)).getCheckedItemPosition());
                picker.dismiss();
                final var empty = NymEntryPicker.forSession(owner, true, null, accepted::add);
                current.set(empty);
                open(empty::showForOwner).complete(List.of());
            });
            screen.onActivity(owner -> {
                final var picker = current.get();
                notice(picker, R.string.nym_entry_empty);
                assertTrue(picker.findViewById(R.id.nym_exit_apply).isEnabled());
                picker.dismiss();
                final var retry = NymEntryPicker.forSession(owner, true, identity, accepted::add);
                current.set(retry);
                open(retry::showForOwner).complete(List.of(new NymEntryCatalog.Gateway(identity, "CZ", "abc123")));
            });
            screen.onActivity(owner -> {
                final var picker = current.get();
                assertFalse(picker.findViewById(R.id.nym_picker_notice).isShown());
                final EditText search = picker.findViewById(R.id.nym_exit_search);
                search.setText("zzz-no-such-entry");
                assertTrue(picker.findViewById(R.id.nym_exit_empty).isShown());
                search.setText("");
                assertTrue(accepted.isEmpty());
                assertTrue(picker.findViewById(R.id.nym_exit_apply).isEnabled());
                picker.findViewById(R.id.nym_exit_apply).performClick();
                assertEquals(List.of(identity), accepted);
            });
        }
        assertEquals(saved, NymEntryPicker.savedGateway(context));
    }

    @Test public void shortLandscapeFailureKeepsAutomaticAndSaveReachable() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var originalAppearance = crypto.crab.app.purl.utils.SharedPreferencesUtils.getAppearance(context);
        final String identity = "B".repeat(32);
        try {
            for (final var skin : crypto.crab.app.purl.utils.Appearance.Skin.values()) {
                assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.updateAppearance(context,
                        a -> a.select(skin).mode(crypto.crab.app.purl.utils.Appearance.Mode.LIGHT)));
                final var accepted = new ArrayList<String>();
                final var current = new AtomicReference<NymEntryPicker>();
                final var failed = new java.util.concurrent.CountDownLatch(1);
                try (var screen = ActivityScenario.launch(NymMixnetSettingsActivity.class)) {
                    screen.onActivity(owner -> {
                        final var picker = NymEntryPicker.forSession(owner, true, identity, accepted::add);
                        current.set(picker);
                        final var fetch = open(picker::showForOwner);
                        final int constrainedPx = Math.round(300 * owner.getResources().getDisplayMetrics().density);
                        picker.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, constrainedPx);
                        picker.findViewById(R.id.nym_entry_failure_icon).addOnLayoutChangeListener(
                                (icon, l, t, r, b, ol, ot, or, ob) -> {
                                    if (icon.isShown() && b > t) failed.countDown();
                                });
                        fetch.completeExceptionally(new java.io.IOException("Offline directory"));
                    });
                    assertTrue(skin + " failure notice laid out", failed.await(5, java.util.concurrent.TimeUnit.SECONDS));
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        notice(picker, R.string.nym_entry_load_failed);
                        final ListView list = picker.findViewById(R.id.nym_exit_list);
                        final TextView apply = picker.findViewById(R.id.nym_exit_apply);
                        assertFalse(skin + " Apply stays disabled while saved manual choice is absent", apply.isEnabled());
                        assertEquals(1, list.getCount());
                        assertTrue(skin + " ListView does not collapse to zero height", list.getHeight() > 0);
                        final android.view.View automaticRow = list.getChildAt(0);
                        assertNotNull(skin + " Automatic row is materialized", automaticRow);
                        assertTrue(skin + " Automatic row has positive height", automaticRow.getHeight() > 0);
                        automaticRow.requestRectangleOnScreen(
                                new android.graphics.Rect(0, 0, automaticRow.getWidth(), automaticRow.getHeight()), true);
                        final var visible = new android.graphics.Rect();
                        assertTrue(skin + " Automatic row scrolls into view", automaticRow.getGlobalVisibleRect(visible));
                        assertEquals(skin + " whole Automatic row visible", automaticRow.getHeight(), visible.height());
                        assertTrue(list.performItemClick(automaticRow, 0, list.getItemIdAtPosition(0)));
                        assertTrue(skin + " tapping Automatic enables Apply", apply.isEnabled());
                        apply.requestRectangleOnScreen(new android.graphics.Rect(0, 0, apply.getWidth(), apply.getHeight()), true);
                        assertTrue(skin + " Apply scrolls into view", apply.getGlobalVisibleRect(visible));
                        assertEquals(skin + " whole Apply button visible", apply.getHeight(), visible.height());
                        // Back preserves original choice without accepting Automatic or retrying.
                        picker.findViewById(R.id.nym_exit_back).performClick();
                        assertTrue(skin + " Back preserves saved choice", accepted.isEmpty());
                    });
                    // Reopen, tap Automatic, and confirm Apply accepts Automatic (null).
                    final var secondFailed = new java.util.concurrent.CountDownLatch(1);
                    screen.onActivity(owner -> {
                        final var picker = NymEntryPicker.forSession(owner, true, identity, accepted::add);
                        current.set(picker);
                        final var fetch = open(picker::showForOwner);
                        final int constrainedPx = Math.round(300 * owner.getResources().getDisplayMetrics().density);
                        picker.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, constrainedPx);
                        picker.findViewById(R.id.nym_entry_failure_icon).addOnLayoutChangeListener(
                                (icon, l, t, r, b, ol, ot, or, ob) -> {
                                    if (icon.isShown() && b > t) secondFailed.countDown();
                                });
                        fetch.completeExceptionally(new java.io.IOException("Offline directory"));
                    });
                    assertTrue(skin + " second failure notice laid out", secondFailed.await(5, java.util.concurrent.TimeUnit.SECONDS));
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final ListView list = picker.findViewById(R.id.nym_exit_list);
                        final TextView apply = picker.findViewById(R.id.nym_exit_apply);
                        final android.view.View automaticRow = list.getChildAt(0);
                        assertNotNull(automaticRow);
                        automaticRow.requestRectangleOnScreen(
                                new android.graphics.Rect(0, 0, automaticRow.getWidth(), automaticRow.getHeight()), true);
                        assertTrue(list.performItemClick(automaticRow, 0, list.getItemIdAtPosition(0)));
                        assertTrue(apply.isEnabled());
                        apply.requestRectangleOnScreen(new android.graphics.Rect(0, 0, apply.getWidth(), apply.getHeight()), true);
                        assertTrue(apply.performClick());
                        assertEquals(1, accepted.size());
                        assertNull(skin + " Apply accepts Automatic", accepted.get(0));
                    });
                }
            }
        } finally {
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.updateAppearance(context, a -> originalAppearance));
        }
    }

    @Test public void realTouchKeyboardAndPopulatedListHandoffInBothOwners() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var originalAppearance = crypto.crab.app.purl.utils.SharedPreferencesUtils.getAppearance(context);
        final String originalSaved = NymEntryPicker.savedGateway(context);
        final String seededIdentity = "C".repeat(32);
        final var prefs = crypto.crab.app.purl.utils.SharedPreferencesUtils.getSharedPreferences(context);
        try {
            for (final var skin : crypto.crab.app.purl.utils.Appearance.Skin.values()) {
                assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.updateAppearance(context,
                        a -> a.select(skin).mode(crypto.crab.app.purl.utils.Appearance.Mode.LIGHT)));

                // 1. Settings owner (forSettings) with previously saved manual gateway + directory failure at 300dp:
                // real touch drag through DecorView/BodyScrollView, keyboard search typing & clearing,
                // Back preservation, and real touch tap on Automatic + Save persisting null to SharedPreferences.
                prefs.edit().putString("APP_NYM_DEFAULT_GATEWAY", seededIdentity).commit();
                assertEquals(seededIdentity, NymEntryPicker.savedGateway(context));
                final var savedCallbacks = new java.util.concurrent.atomic.AtomicInteger();
                final var current = new AtomicReference<NymEntryPicker>();
                final var failed = new java.util.concurrent.CountDownLatch(1);
                try (var screen = ActivityScenario.launch(NymMixnetSettingsActivity.class)) {
                    screen.onActivity(owner -> {
                        final var picker = NymEntryPicker.forSettings(owner, savedCallbacks::incrementAndGet);
                        current.set(picker);
                        final var fetch = open(picker::showForOwner);
                        final int constrainedPx = Math.round(300 * owner.getResources().getDisplayMetrics().density);
                        picker.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, constrainedPx);
                        picker.findViewById(R.id.nym_entry_failure_icon).addOnLayoutChangeListener(
                                (icon, l, t, r, b, ol, ot, or, ob) -> {
                                    if (icon.isShown() && b > t) failed.countDown();
                                });
                        fetch.completeExceptionally(new java.io.IOException("Offline directory"));
                    });
                    assertTrue(skin + " Settings failure laid out", failed.await(5, java.util.concurrent.TimeUnit.SECONDS));
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                    // Exercise real keyboard focus + IME toggle + search typing/clearing, then real touch drag & tap.
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final EditText search = picker.findViewById(R.id.nym_exit_search);
                        assertTrue(search.requestFocus());
                        final var imm = owner.getSystemService(android.view.inputmethod.InputMethodManager.class);
                        if (imm != null) imm.showSoftInput(search, 0);
                        search.setText("zzz");
                        assertEquals(0, ((ListView) picker.findViewById(R.id.nym_exit_list)).getCount());
                        search.setText("");
                        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
                        search.clearFocus();
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final var scroller = findScrollView(picker.findViewById(R.id.nym_exit_root));
                        assertNotNull(skin + " adaptive BodyScrollView installed", scroller);
                        final android.view.View decor = picker.getWindow().getDecorView();
                        final TextView apply = picker.findViewById(R.id.nym_exit_apply);
                        assertFalse(apply.isEnabled());
                        // Real touch drag through DecorView scrolls BodyScrollView down to reveal Automatic.
                        dragVertical(decor, scroller, -180);
                        assertTrue(skin + " BodyScrollView scrolled on real touch drag", scroller.getScrollY() > 0);
                        final ListView list = picker.findViewById(R.id.nym_exit_list);
                        final android.view.View autoRow = list.getChildAt(0);
                        assertNotNull(autoRow);
                        for (int i = 0; i < 4 && !isFullyVisibleIn(decor, autoRow); i++) {
                            dragVertical(decor, scroller, -160);
                        }
                        assertTrue(skin + " Automatic row fully visible before tap", isFullyVisibleIn(decor, autoRow));
                        tapView(decor, autoRow);
                    });
                    // AbsListView posts PerformClick after pressed-state duration (~64ms); let the Looper deliver it.
                    android.os.SystemClock.sleep(150);
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final android.view.View decor = picker.getWindow().getDecorView();
                        final TextView apply = picker.findViewById(R.id.nym_exit_apply);
                        assertTrue(skin + " real tap on Automatic enables Save", apply.isEnabled());
                        // Back button preserves saved manual gateway with zero callback and no retry.
                        tapView(decor, picker.findViewById(R.id.nym_exit_back));
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        assertFalse(picker.isShowing());
                        assertEquals(0, savedCallbacks.get());
                        assertEquals(seededIdentity, NymEntryPicker.savedGateway(context));
                    });

                    // Reopen forSettings, drag & tap Automatic + Save via real touch -> persists Automatic (null).
                    final var secondFailed = new java.util.concurrent.CountDownLatch(1);
                    screen.onActivity(owner -> {
                        final var picker = NymEntryPicker.forSettings(owner, savedCallbacks::incrementAndGet);
                        current.set(picker);
                        final var fetch = open(picker::showForOwner);
                        final int constrainedPx = Math.round(300 * owner.getResources().getDisplayMetrics().density);
                        picker.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, constrainedPx);
                        picker.findViewById(R.id.nym_entry_failure_icon).addOnLayoutChangeListener(
                                (icon, l, t, r, b, ol, ot, or, ob) -> {
                                    if (icon.isShown() && b > t) secondFailed.countDown();
                                });
                        fetch.completeExceptionally(new java.io.IOException("Offline directory"));
                    });
                    assertTrue(skin + " Settings reopen laid out", secondFailed.await(5, java.util.concurrent.TimeUnit.SECONDS));
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final var scroller = findScrollView(picker.findViewById(R.id.nym_exit_root));
                        final android.view.View decor = picker.getWindow().getDecorView();
                        final ListView list = picker.findViewById(R.id.nym_exit_list);
                        for (int i = 0; i < 4 && !isFullyVisibleIn(decor, list.getChildAt(0)); i++) {
                            dragVertical(decor, scroller, -160);
                        }
                        tapView(decor, list.getChildAt(0));
                    });
                    android.os.SystemClock.sleep(150);
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final var scroller = findScrollView(picker.findViewById(R.id.nym_exit_root));
                        final android.view.View decor = picker.getWindow().getDecorView();
                        final TextView apply = picker.findViewById(R.id.nym_exit_apply);
                        assertTrue(apply.isEnabled());
                        for (int i = 0; i < 4 && !isFullyVisibleIn(decor, apply); i++) {
                            dragVertical(decor, scroller, -160);
                        }
                    });
                    tapAction(screen, current.get(), skin + " picker action after scrolling");
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        assertFalse(picker.isShowing());
                        assertEquals(1, savedCallbacks.get());
                        assertNull(skin + " Settings Save persisted Automatic", NymEntryPicker.savedGateway(context));
                    });

                    // 2. Populated-list edge handoff in forSession (14 gateways, shared by NymExitPicker):
                    // real touch drag inside ListView scrolls the list, and drag on body scrolls to Apply.
                    final var accepted = new ArrayList<String>();
                    final var gateways = new ArrayList<NymEntryCatalog.Gateway>();
                    for (int i = 0; i < 14; i++) {
                        String id = String.format(java.util.Locale.ROOT, "%032d", i + 1);
                        gateways.add(new NymEntryCatalog.Gateway(id, i < 7 ? "CZ" : "DE", "gw" + i));
                    }
                    screen.onActivity(owner -> {
                        final var picker = NymEntryPicker.forSession(owner, true, null, accepted::add);
                        current.set(picker);
                        final var fetch = open(picker::showForOwner);
                        final int constrainedPx = Math.round(300 * owner.getResources().getDisplayMetrics().density);
                        picker.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, constrainedPx);
                        fetch.complete(gateways);
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final var scroller = findScrollView(picker.findViewById(R.id.nym_exit_root));
                        final android.view.View decor = picker.getWindow().getDecorView();
                        final ListView list = picker.findViewById(R.id.nym_exit_list);
                        final TextView apply = picker.findViewById(R.id.nym_exit_apply);
                        assertTrue(skin + " populated ListView has >10 items", list.getCount() > 10);
                        assertTrue(skin + " populated ListView can scroll vertically", list.canScrollVertically(1));
                        final int initialFirst = list.getFirstVisiblePosition();
                        final int initialTop = list.getChildAt(0).getTop();
                        dragVertical(decor, list, -140);
                        assertTrue(skin + " real touch drag inside ListView scrolls list",
                                list.getFirstVisiblePosition() > initialFirst
                                        || list.getChildAt(0).getTop() < initialTop);
                        // Scroll populated list to its bottom edge, then start ONE continuous drag INSIDE
                        // the ListView to verify BodyScrollView intercepts and scrolls the outer body on
                        // boundary handoff (requires ACTION_DOWN super.onInterceptTouchEvent state init).
                        list.setSelection(list.getCount() - 1);
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final var scroller = findScrollView(picker.findViewById(R.id.nym_exit_root));
                        final android.view.View decor = picker.getWindow().getDecorView();
                        final ListView list = picker.findViewById(R.id.nym_exit_list);
                        final TextView apply = picker.findViewById(R.id.nym_exit_apply);
                        // Ensure list is at its exact bottom boundary.
                        for (int i = 0; i < 6 && list.canScrollVertically(1); i++) {
                            dragVertical(decor, list, -180);
                        }
                        assertFalse(skin + " populated ListView reached bottom edge", list.canScrollVertically(1));
                        final int scrollYBeforeHandoff = scroller.getScrollY();
                        dragVertical(decor, list, -180);
                        assertTrue(skin + " single gesture starting inside bottomed ListView hands off to BodyScrollView",
                                scroller.getScrollY() > scrollYBeforeHandoff);
                        for (int i = 0; i < 4 && !isFullyVisibleIn(decor, apply); i++) {
                            dragVertical(decor, list, -160);
                        }
                        assertTrue(skin + " Apply visible after list-edge handoff", isFullyVisibleIn(decor, apply));
                    });
                    tapAction(screen, current.get(), skin + " picker action after scrolling");
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        assertEquals(1, accepted.size());
                        assertNull(skin + " Apply accepted Automatic", accepted.get(0));
                    });

                    // 3. Direct NymExitPicker dialog verification (shared NymNodePicker + BodyScrollView):
                    final var exitAccepted = new ArrayList<String>();
                    final var exitCurrent = new AtomicReference<NymExitPicker>();
                    screen.onActivity(owner -> {
                        final var exitPicker = NymExitPicker.forSession(owner, WebDnsPreferences.from(owner).read(), exitAccepted::add);
                        exitCurrent.set(exitPicker);
                        exitPicker.showForOwner();
                        final int constrainedPx = Math.round(300 * owner.getResources().getDisplayMetrics().density);
                        exitPicker.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, constrainedPx);
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var exitPicker = exitCurrent.get();
                        final var scroller = findScrollView(exitPicker.findViewById(R.id.nym_exit_root));
                        assertNotNull(skin + " NymExitPicker shares BodyScrollView", scroller);
                        final android.view.View decor = exitPicker.getWindow().getDecorView();
                        final ListView list = exitPicker.findViewById(R.id.nym_exit_list);
                        final TextView apply = exitPicker.findViewById(R.id.nym_exit_apply);
                        assertTrue(skin + " NymExitPicker ListView non-zero height", list.getHeight() > 0);
                        for (int i = 0; i < 4 && !isFullyVisibleIn(decor, list.getChildAt(0)); i++) {
                            dragVertical(decor, scroller, -160);
                        }
                        tapView(decor, list.getChildAt(0));
                    });
                    android.os.SystemClock.sleep(150);
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        final var exitPicker = exitCurrent.get();
                        final var scroller = findScrollView(exitPicker.findViewById(R.id.nym_exit_root));
                        final android.view.View decor = exitPicker.getWindow().getDecorView();
                        final TextView apply = exitPicker.findViewById(R.id.nym_exit_apply);
                        for (int i = 0; i < 4 && !isFullyVisibleIn(decor, apply); i++) {
                            dragVertical(decor, scroller, -160);
                        }
                        assertTrue(apply.isEnabled());
                    });
                    tapAction(screen, exitCurrent.get(), skin + " picker action after scrolling");
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    screen.onActivity(owner -> {
                        assertFalse(exitCurrent.get().isShowing());
                        assertEquals(1, exitAccepted.size());
                        assertNull(skin + " NymExitPicker accepted Automatic", exitAccepted.get(0));
                    });
                }
            }
        } finally {
            prefs.edit().putString("APP_NYM_DEFAULT_GATEWAY", originalSaved).commit();
            assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.updateAppearance(context, a -> originalAppearance));
        }
    }

    @Test public void realVisibleImeResizesPickerKeepsAutomaticReachableAndRecoversOnDismiss() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final String originalSaved = NymEntryPicker.savedGateway(context);
        final String seededIdentity = "D".repeat(32);
        final var prefs = crypto.crab.app.purl.utils.SharedPreferencesUtils.getSharedPreferences(context);
        try {
            prefs.edit().putString("APP_NYM_DEFAULT_GATEWAY", seededIdentity).commit();
            final var savedCallbacks = new java.util.concurrent.atomic.AtomicInteger();
            final var current = new AtomicReference<NymEntryPicker>();
            final var failed = new java.util.concurrent.CountDownLatch(1);
            try (var screen = ActivityScenario.launch(NymMixnetSettingsActivity.class)) {
                screen.onActivity(owner -> {
                    final var picker = NymEntryPicker.forSettings(owner, savedCallbacks::incrementAndGet);
                    current.set(picker);
                    final var fetch = open(picker::showForOwner);
                    picker.findViewById(R.id.nym_entry_failure_icon).addOnLayoutChangeListener(
                            (icon, l, t, r, b, ol, ot, or, ob) -> {
                                if (icon.isShown() && b > t) failed.countDown();
                            });
                    fetch.completeExceptionally(new java.io.IOException("Offline directory"));
                });
                assertTrue("Failure laid out", failed.await(5, java.util.concurrent.TimeUnit.SECONDS));
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                final int[] heights = new int[3]; // [beforeIme, duringIme, afterIme]
                final int[] paddingBeforeIme = new int[1];
                final int[] imeBottom = new int[1];
                screen.onActivity(owner -> {
                    final var picker = current.get();
                    final var pane = picker.findViewById(R.id.nym_exit_root);
                    final var outer = (android.view.View) pane.getParent();
                    final var scroller = findScrollView(pane);
                    heights[0] = scroller.getHeight();
                    paddingBeforeIme[0] = outer.getPaddingBottom();
                    assertTrue("Positive picker body height before IME", heights[0] > 0);
                    final EditText search = picker.findViewById(R.id.nym_exit_search);
                    search.requestFocus();
                    tapView(picker.getWindow().getDecorView(), search);
                    final var controller = picker.getWindow().getInsetsController();
                    if (controller != null) controller.show(android.view.WindowInsets.Type.ime());
                    final var imm = owner.getSystemService(android.view.inputmethod.InputMethodManager.class);
                    if (imm != null) imm.showSoftInput(search, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                });

                // Poll until real IME insets exceed the pre-IME bottom bar inset and the resized layout settles.
                final long showDeadline = android.os.SystemClock.elapsedRealtime() + 8000;
                final var imeShown = new java.util.concurrent.atomic.AtomicBoolean();
                while (android.os.SystemClock.elapsedRealtime() < showDeadline) {
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final var decor = picker.getWindow().getDecorView();
                        final var pane = picker.findViewById(R.id.nym_exit_root);
                        final var outer = (android.view.View) pane.getParent();
                        final var scroller = findScrollView(pane);
                        final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(decor);
                        if (insets != null && insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())) {
                            final int b = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom;
                            if (b > paddingBeforeIme[0] && outer.getPaddingBottom() >= b && scroller.getHeight() < heights[0]) {
                                imeBottom[0] = b;
                                imeShown.set(true);
                            }
                        }
                    });
                    if (imeShown.get()) break;
                    android.os.SystemClock.sleep(50);
                }
                assertTrue("Real IME became visible above navigation bar and resized picker",
                        imeShown.get() && imeBottom[0] > paddingBeforeIme[0]);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                // Verify resized geometry and Automatic recovery while IME is actually open.
                screen.onActivity(owner -> {
                    final var picker = current.get();
                    final var pane = picker.findViewById(R.id.nym_exit_root);
                    final var outer = (android.view.View) pane.getParent();
                    final var scroller = findScrollView(pane);
                    heights[1] = scroller.getHeight();
                    assertTrue("Outer wrapper applied IME bottom inset", outer.getPaddingBottom() >= imeBottom[0]);
                    assertTrue("Body scroller shrank under real IME (" + heights[1] + " < " + heights[0] + ")",
                            heights[1] < heights[0]);
                    final ListView list = picker.findViewById(R.id.nym_exit_list);
                    assertTrue("ListView stayed non-zero height while IME open", list.getHeight() > 0);
                    final android.view.View decor = picker.getWindow().getDecorView();
                    for (int i = 0; i < 5 && !isFullyVisibleIn(decor, list.getChildAt(0)); i++) {
                        dragVertical(decor, scroller, -160);
                    }
                    assertTrue("Automatic reachable while IME open", isFullyVisibleIn(decor, list.getChildAt(0)));
                    tapView(decor, list.getChildAt(0));
                });
                android.os.SystemClock.sleep(150);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                screen.onActivity(owner -> {
                    final var picker = current.get();
                    assertTrue("Tapping Automatic while IME open enables Save",
                            picker.findViewById(R.id.nym_exit_apply).isEnabled());
                    // Dismiss real IME and verify layout recovers.
                    final EditText search = picker.findViewById(R.id.nym_exit_search);
                    final var controller = picker.getWindow().getInsetsController();
                    if (controller != null) controller.hide(android.view.WindowInsets.Type.ime());
                    final var imm = owner.getSystemService(android.view.inputmethod.InputMethodManager.class);
                    if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
                });

                final long hideDeadline = android.os.SystemClock.elapsedRealtime() + 8000;
                final var imeHidden = new java.util.concurrent.atomic.AtomicBoolean();
                while (android.os.SystemClock.elapsedRealtime() < hideDeadline) {
                    screen.onActivity(owner -> {
                        final var picker = current.get();
                        final var pane = picker.findViewById(R.id.nym_exit_root);
                        final var scroller = findScrollView(pane);
                        final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(picker.getWindow().getDecorView());
                        if (insets != null && !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
                                && scroller.getHeight() > heights[1]) {
                            imeHidden.set(true);
                        }
                    });
                    if (imeHidden.get()) break;
                    android.os.SystemClock.sleep(50);
                }
                assertTrue("Real IME dismissed and picker layout recovered", imeHidden.get());
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                screen.onActivity(owner -> {
                    final var picker = current.get();
                    final var scroller = findScrollView(picker.findViewById(R.id.nym_exit_root));
                    heights[2] = scroller.getHeight();
                    assertTrue("Body scroller recovered after IME dismissal (" + heights[2] + " > " + heights[1] + ")",
                            heights[2] > heights[1]);
                    picker.dismiss();
                });
            }
        } finally {
            prefs.edit().putString("APP_NYM_DEFAULT_GATEWAY", originalSaved).commit();
        }
    }

    private static android.widget.ScrollView findScrollView(android.view.View root) {
        if (root instanceof android.widget.ScrollView sv) return sv;
        if (root instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                final var found = findScrollView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean isFullyVisibleIn(android.view.View decor, android.view.View target) {
        if (target == null || !target.isShown() || target.getHeight() <= 0) return false;
        final var vis = new android.graphics.Rect();
        return target.getGlobalVisibleRect(vis) && vis.height() >= target.getHeight() - 1;
    }

    private static void dragVertical(android.view.View decor, android.view.View target, float deltaY) {
        final int[] decorLoc = new int[2];
        final int[] targetLoc = new int[2];
        decor.getLocationOnScreen(decorLoc);
        target.getLocationOnScreen(targetLoc);
        final float x = (targetLoc[0] - decorLoc[0]) + target.getWidth() / 2f;
        final float startY = (targetLoc[1] - decorLoc[1]) + target.getHeight() / 2f;
        final long downTime = android.os.SystemClock.uptimeMillis();
        decor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                downTime, downTime, android.view.MotionEvent.ACTION_DOWN, x, startY, 0));
        final int steps = 8;
        for (int i = 1; i <= steps; i++) {
            final float y = startY + (deltaY * i) / steps;
            decor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                    downTime, downTime + i * 24L, android.view.MotionEvent.ACTION_MOVE, x, y, 0));
        }
        // Hold briefly at the final position so ScrollView/ListView finishes without residual fling velocity.
        decor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                downTime, downTime + (steps + 4) * 24L, android.view.MotionEvent.ACTION_MOVE, x, startY + deltaY, 0));
        decor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                downTime, downTime + (steps + 6) * 24L, android.view.MotionEvent.ACTION_UP, x, startY + deltaY, 0));
    }

    private static void tapAction(ActivityScenario<?> screen, android.app.Dialog dialog, String description) {
        // Inject through the focused Android window after the drag, with real event times.
        ViewTapReadiness.await(screen, a -> dialog.findViewById(R.id.nym_exit_apply), description);
        onView(withId(R.id.nym_exit_apply))
                .inRoot(withDecorView(sameInstance(dialog.getWindow().getDecorView()))).perform(click());
    }

    private static void tapView(android.view.View decor, android.view.View target) {
        final int[] decorLoc = new int[2];
        final int[] targetLoc = new int[2];
        decor.getLocationOnScreen(decorLoc);
        target.getLocationOnScreen(targetLoc);
        final float x = (targetLoc[0] - decorLoc[0]) + target.getWidth() / 2f;
        final float y = (targetLoc[1] - decorLoc[1]) + target.getHeight() / 2f;
        final long downTime = android.os.SystemClock.uptimeMillis();
        decor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                downTime, downTime, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        decor.dispatchTouchEvent(android.view.MotionEvent.obtain(
                downTime, downTime + 40L, android.view.MotionEvent.ACTION_UP, x, y, 0));
    }
}
