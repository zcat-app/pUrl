package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.Configuration;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.live.LiveFilePolicy;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.model.SelectedPostCodec;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.DisplayBreaks;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Offline Receive limit wording checks across setup, confirmation, waiting, offer, Session details and receiving. */
@RunWith(AndroidJUnit4.class)
public final class LiveReceiveLimitsDeviceTest {
    private static final int MIB = 1024 * 1024;
    private static final String VALID_CODE = "7-adroitness-aardvark-adviser-absurd-aftermath-accrue";

    private Context context;
    private Appearance oldAppearance;
    private boolean oldTor;
    private File limitFile;
    private boolean hadLimitFile;
    private int oldLimitMiB;
    private boolean changedServers;
    private SharingServerConfig oldServers;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldAppearance = SharedPreferencesUtils.getAppearance(context);
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        limitFile = new File(context.getFilesDir(), "live-file-limit-v1");
        hadLimitFile = limitFile.exists();
        oldLimitMiB = hadLimitFile ? LiveFileSettings.read(context) : LiveFilePolicy.RECOMMENDED_MIB;
        oldServers = SharedPreferencesUtils.getSharingServerConfig(context);
        assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
        if (!LiveSetupRoute.direct(oldServers).allowsReview()) {
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, SharingServerConfig.official()));
            changedServers = true;
        }
    }

    @After public void tearDown() throws Exception {
        try {
            awaitOwnerRetired();
        } finally {
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.updateAppearance(context, ignored -> oldAppearance);
            if (hadLimitFile) LiveFileSettings.save(context, oldLimitMiB);
            else Files.deleteIfExists(limitFile.toPath());
            if (changedServers) SharedPreferencesUtils.setSharingServerConfig(context, oldServers);
        }
    }

    private interface Check { boolean get() throws Exception; }

    private static void await(Check check, String label) throws Exception {
        final long end = SystemClock.uptimeMillis() + 30_000L;
        while (SystemClock.uptimeMillis() < end) {
            if (check.get()) return;
            SystemClock.sleep(40);
        }
        fail(label);
    }

    private static void awaitOwnerRetired() throws Exception {
        final Field active = PrivateLibrarySession.class.getDeclaredField("active");
        active.setAccessible(true);
        await(() -> {
            synchronized (PrivateLibrarySession.class) {
                return active.get(null) == null;
            }
        }, "Library owner retired");
    }

    private static PrivateLibrarySession session(PrivateLibraryActivity activity) {
        try {
            final Field f = PrivateLibraryActivity.class.getDeclaredField("session");
            f.setAccessible(true);
            return (PrivateLibrarySession) f.get(activity);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static AlertDialog confirmation(PrivateLibraryActivity activity) {
        try {
            final Field f = PrivateLibraryActivity.class.getDeclaredField("confirmation");
            f.setAccessible(true);
            return (AlertDialog) f.get(activity);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static AlertDialog warningDialog(PrivateLibraryActivity activity) {
        try {
            final Field f = PrivateLibraryActivity.class.getDeclaredField("warningDialog");
            f.setAccessible(true);
            return (AlertDialog) f.get(activity);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static void redraw(PrivateLibrarySession owner) {
        try {
            final Method notify = PrivateLibrarySession.class.getDeclaredMethod("notifyUi");
            notify.setAccessible(true);
            notify.invoke(owner);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static <T> T read(ActivityScenario<PrivateLibraryActivity> screen, Function<PrivateLibrarySession, T> query) {
        final var result = new AtomicReference<T>();
        BoundedActivityAction.onActivity(screen, a -> result.set(query.apply(session(a))));
        return result.get();
    }

    private static View find(View view, int id) {
        if (view == null) return null;
        if (view.getId() == id) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                final var match = find(group.getChildAt(i), id);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static View findByTag(View view, int key, Object expected) {
        if (view == null) return null;
        if (expected.equals(view.getTag(key))) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                final var match = findByTag(group.getChildAt(i), key, expected);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static View findVisibleText(View view, String expected) {
        if (view == null || view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView text && expected.contentEquals(text.getText())) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                final var match = findVisibleText(group.getChildAt(i), expected);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static boolean containsVisibleText(View view, String expected) {
        return findVisibleText(view, expected) != null;
    }

    private static int viewOrder(View root, View target) {
        final int[] index = {0};
        return findOrder(root, target, index);
    }

    private static int findOrder(View current, View target, int[] index) {
        if (current == target) return index[0];
        index[0]++;
        if (current instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                final int found = findOrder(group.getChildAt(i), target, index);
                if (found >= 0) return found;
            }
        }
        return -1;
    }

    private static void assertOrdered(View root, String label, View... views) {
        int previous = -1;
        for (int i = 0; i < views.length; i++) {
            assertNotNull(label + " missing view #" + i, views[i]);
            final int current = viewOrder(root, views[i]);
            assertTrue(label + " view #" + i + " not under root", current >= 0);
            assertTrue(label + " order violated at #" + i + " (" + previous + " >= " + current + ")",
                    current > previous);
            previous = current;
        }
    }

    private static void profile(int mib) throws Exception {
        final String optIn = InstrumentationRegistry.getArguments().getString("purlRawLarge");
        org.junit.Assume.assumeTrue("true".equals(optIn) || ArchiveLimits.current().inputBytes == mib * MIB);
        crypto.crab.app.purl.model.ArchiveTestLimits.profile(mib);
    }

    @Test public void defaultPreservesSingleLimitAndFileOnlyInBothThemes() throws Exception {
        profile(64);
        verifyLocalizedSplitResources();
        verifyAllThemes(64, new int[]{16, 8});
    }

    @Test @IsolatedTorProbe public void profile64DistinguishesSplitLowerAndUnchangedLimitsInBothThemes() throws Exception {
        profile(64);
        verifyAllThemes(64, new int[]{128, 40, 16, 8});
    }

    @Test @IsolatedTorProbe public void profile128DistinguishesSplitLowerAndUnchangedLimitsInBothThemes() throws Exception {
        profile(128);
        verifyAllThemes(128, new int[]{200, 128, 64, 40, 16, 8});
    }

    @Test public void receiveGuideOrderingAndCollapsedDetailsHoldInBothThemes() throws Exception {
        for (Appearance.Skin skin : new Appearance.Skin[]{Appearance.Skin.CLEAR, Appearance.Skin.ZORRO}) {
            awaitOwnerRetired();
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(skin)));
            LiveFileSettings.save(context, LiveFilePolicy.RECOMMENDED_MIB);
            try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
                 var finish = BoundedActivityAction.finishBeforeClose(screen)) {
                await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.LIBRARY),
                        "Library ready in " + skin);
                BoundedActivityAction.onActivity(screen, a -> {
                    assertEquals(skin == Appearance.Skin.ZORRO, AppearanceActivity.isZorro(a));
                    session(a).openLive(true);
                });
                await(() -> {
                    final var ready = new AtomicReference<>(Boolean.FALSE);
                    BoundedActivityAction.onActivity(screen, a -> {
                        final var s = session(a);
                        ready.set(!s.busy && s.state == PrivateLibrarySession.State.LIVE
                                && s.liveOpening == PrivateLibrarySession.LiveOpening.NONE
                                && s.liveReceive && s.liveServers != null
                                && find(a.findViewById(R.id.library_rows), R.id.live_receive_guide) != null);
                    });
                    return ready.get();
                }, "Receive setup ready in " + skin);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                awaitRowsBound(screen, "Receive setup bound in " + skin);

                // Focused guide ordering, dynamic cue wording, and Transfer settings round-trip.
                BoundedActivityAction.onActivity(screen, a -> {
                    final var rows = a.findViewById(R.id.library_rows);
                    final boolean zorro = AppearanceActivity.isZorro(a);
                    final String prefix = zorro ? "" : a.getString(R.string.live_receive_next_label) + " · ";
                    final var guide = (TextView) find(rows, R.id.live_receive_guide);
                    final var code = (EditText) find(rows, R.id.live_code);
                    final var preview = find(rows, R.id.live_mode_preview);
                    final var file = (RadioButton) find(rows, R.id.live_file_only);
                    final var settings = find(rows, R.id.live_transfer_settings);
                    final var consent = (CheckBox) find(rows, R.id.live_consent);
                    final var review = (TextView) find(rows, R.id.live_start);
                    final var later = find(rows, R.id.live_later);
                    final var back = (TextView) find(rows, R.id.live_back);
                    assertOrdered(rows, "Receive setup order in " + skin,
                            guide, code, preview, file, settings, consent, review, later, back);
                    assertEquals(a.getString(R.string.live_entry_receive),
                            ((TextView) a.findViewById(R.id.library_title)).getText().toString());
                    assertEquals(DisplayBreaks.text(a.getString(R.string.live_review_connection)),
                            review.getText().toString());
                    assertFalse(later.isEnabled());
                    assertEquals(DisplayBreaks.text(a.getString(R.string.close)), back.getText().toString());
                    assertEquals(prefix + a.getString(R.string.live_receive_enter_code), guide.getText().toString());

                    code.setText(VALID_CODE);
                    assertEquals(prefix + a.getString(R.string.live_receive_check_guide), guide.getText().toString());
                    assertTrue(file.isEnabled());
                    file.performClick();
                    assertTrue(file.isChecked());
                    assertTrue(consent.isEnabled());
                    assertFalse(consent.isChecked());
                    consent.performClick();
                    assertTrue(consent.isChecked());
                    assertEquals(prefix + a.getString(R.string.live_receive_review_guide), guide.getText().toString());
                    assertNull(confirmation(a));
                    assertTrue(settings.performClick());
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                awaitRowsBound(screen, "Transfer settings bound in " + skin);

                BoundedActivityAction.onActivity(screen, a -> {
                    final var owner = session(a);
                    final var rows = a.findViewById(R.id.library_rows);
                    assertTrue(owner.transferSettingsOpen);
                    assertEquals(a.getString(R.string.live_transfer_settings),
                            ((TextView) a.findViewById(R.id.library_title)).getText().toString());
                    assertNull(find(rows, R.id.live_receive_guide));
                    assertNull(find(rows, R.id.live_code));
                    final var routeLine = find(rows, R.id.live_route_line);
                    final var tor = find(rows, R.id.live_tor);
                    final var servers = find(rows, R.id.live_servers_open);
                    final var limit = find(rows, R.id.live_limit);
                    final var storage = find(rows, R.id.library_preview_storage_details);
                    final var back = (TextView) find(rows, R.id.live_back);
                    assertOrdered(rows, "Transfer settings order in " + skin,
                            routeLine, tor, servers, limit, storage, back);
                    assertEquals(DisplayBreaks.text(a.getString(R.string.back)), back.getText().toString());
                    assertTrue(back.performClick());
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                awaitRowsBound(screen, "Receive setup restored after Transfer settings in " + skin);

                BoundedActivityAction.onActivity(screen, a -> {
                    final var owner = session(a);
                    final var rows = a.findViewById(R.id.library_rows);
                    assertFalse(owner.transferSettingsOpen);
                    assertEquals(VALID_CODE, owner.liveCode);
                    assertTrue(owner.liveFileOnly);
                    assertTrue(owner.liveConsent);
                    assertOrdered(rows, "Receive setup restored order in " + skin,
                            find(rows, R.id.live_receive_guide), find(rows, R.id.live_code),
                            find(rows, R.id.live_transfer_settings), find(rows, R.id.live_start));
                    assertTrue(find(rows, R.id.live_start).performClick());
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                await(() -> {
                    final var ready = new AtomicReference<>(Boolean.FALSE);
                    BoundedActivityAction.onActivity(screen, a -> {
                        final AlertDialog dialog = confirmation(a);
                        ready.set(dialog != null && dialog.isShowing()
                                && findByTag(dialog.getWindow().getDecorView(),
                                R.id.library_warning_title, R.string.live_receive_scan_title) != null);
                    });
                    return ready.get();
                }, "Receive review dialog and scan warning bound in " + skin);

                BoundedActivityAction.onActivity(screen, a -> {
                    final AlertDialog dialog = confirmation(a);
                    final View decor = dialog.getWindow().getDecorView();
                    final View warningRow = find(decor, R.id.library_warning_row);
                    final View retainedScan = find(decor, R.id.library_retained_scan_status);
                    final View detailsToggle = find(decor, R.id.live_review_details);
                    assertNotNull(retainedScan);
                    assertEquals(View.GONE, retainedScan.getVisibility());
                    if (AppearanceActivity.isZorro(a)) {
                        final View guidance = findVisibleText(decor,
                                DisplayBreaks.text(a.getString(R.string.live_receive_review_guidance)));
                        assertOrdered(decor, "Zorro receive review order",
                                guidance, warningRow, detailsToggle);
                    } else {
                        assertOrdered(decor, "Clear receive review order",
                                warningRow, detailsToggle);
                    }
                    final String afterConnect = DisplayBreaks.text(a.getString(R.string.live_receive_review_after_connect));
                    assertFalse("Technical details start collapsed", containsVisibleText(decor, afterConnect));
                    assertTrue(detailsToggle.performClick());
                    assertTrue("Technical details expand on toggle", containsVisibleText(decor, afterConnect));
                    assertTrue(detailsToggle.performClick());
                    assertFalse("Technical details collapse on second toggle", containsVisibleText(decor, afterConnect));

                    final View scanCard = findByTag(decor, R.id.library_warning_title, R.string.live_receive_scan_title);
                    assertNotNull(scanCard);
                    assertTrue(scanCard.performClick());
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                await(() -> {
                    final var shown = new AtomicReference<>(Boolean.FALSE);
                    BoundedActivityAction.onActivity(screen, a -> {
                        final AlertDialog warning = warningDialog(a);
                        shown.set(warning != null && warning.isShowing()
                                && warning.findViewById(R.id.library_warning_dismiss_action) != null);
                    });
                    return shown.get();
                }, "Receive scan warning dialog opened in " + skin);

                BoundedActivityAction.onActivity(screen, a -> {
                    final AlertDialog warning = warningDialog(a);
                    assertTrue(warning.findViewById(R.id.library_warning_dismiss_action).performClick());
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                BoundedActivityAction.onActivity(screen, a -> {
                    final AlertDialog dialog = confirmation(a);
                    assertNotNull(dialog);
                    assertTrue(dialog.isShowing());
                    final var retained = (TextView) find(dialog.getWindow().getDecorView(),
                            R.id.library_retained_scan_status);
                    assertNotNull(retained);
                    assertEquals(View.VISIBLE, retained.getVisibility());
                    assertEquals(DisplayBreaks.text(a.getString(R.string.live_receive_review_scan_status)),
                            retained.getText().toString());
                    assertFalse(session(a).liveRunning);
                    dialog.dismiss();
                    session(a).leaveLive();
                });
                await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.LIBRARY),
                        "Returned to Library in " + skin);
            }
        }
    }

    private void verifyLocalizedSplitResources() {
        for (String tag : new String[]{"en", "cs", "es", "ru"}) {
            final var config = new Configuration(context.getResources().getConfiguration());
            config.setLocale(Locale.forLanguageTag(tag));
            final var localized = context.createConfigurationContext(config);
            final String previewShort = localized.getString(R.string.live_mode_preview_short);
            final String fileShort = localized.getString(R.string.live_mode_file_short);
            assertFalse(tag + " preview short label empty", previewShort.isEmpty());
            assertFalse(tag + " file short label empty", fileShort.isEmpty());
            assertNotEquals(tag + " short mode labels distinct", previewShort, fileShort);

            final String splitOption = localized.getString(R.string.live_mode_preview_limit_split, 64, 16);
            final String splitCompact = localized.getString(R.string.live_mode_compact_preview_split, 64, 16);
            final String splitLimit = localized.getString(R.string.live_offer_limit_split, 64, 16);
            assertTrue(tag + " split option contains 64 and 16: " + splitOption,
                    splitOption.contains("64") && splitOption.contains("16"));
            assertTrue(tag + " split compact contains 64 and 16: " + splitCompact,
                    splitCompact.contains("64") && splitCompact.contains("16"));
            assertTrue(tag + " split limit contains 64 and 16: " + splitLimit,
                    splitLimit.contains("64") && splitLimit.contains("16"));
            assertNotEquals(localized.getString(R.string.live_mode_preview_limit, 64), splitOption);
            assertNotEquals(localized.getString(R.string.live_mode_compact_preview, 64), splitCompact);
            assertNotEquals(localized.getString(R.string.live_offer_limit_value, 64), splitLimit);
            assertTrue(tag + " file option contains 64",
                    localized.getString(R.string.live_mode_file_limit, 64).contains("64"));
            assertTrue(tag + " file compact contains 64",
                    localized.getString(R.string.live_mode_compact_file, 64).contains("64"));
        }
    }

    private void verifyAllThemes(int archiveMiB, int[] fileLimits) throws Exception {
        for (Appearance.Skin skin : new Appearance.Skin[]{Appearance.Skin.CLEAR, Appearance.Skin.ZORRO}) {
            awaitOwnerRetired();
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(skin)));
            LiveFileSettings.save(context, fileLimits[0]);
            try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
                 var finish = BoundedActivityAction.finishBeforeClose(screen)) {
                await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.LIBRARY),
                        "Library ready in " + skin);
                BoundedActivityAction.onActivity(screen,
                        a -> assertEquals(skin == Appearance.Skin.ZORRO, AppearanceActivity.isZorro(a)));
                for (int fileMiB : fileLimits) {
                    verifyFileLimit(screen, archiveMiB, fileMiB);
                }
            }
        }
    }

    private static void awaitRowsBound(ActivityScenario<PrivateLibraryActivity> screen, String label) throws Exception {
        await(() -> {
            final var bound = new AtomicReference<>(Boolean.FALSE);
            BoundedActivityAction.onActivity(screen, a -> {
                final androidx.recyclerview.widget.RecyclerView rows = a.findViewById(R.id.library_rows);
                bound.set(rows != null && rows.getChildCount() > 0 && !rows.hasPendingAdapterUpdates() && !rows.isLayoutRequested());
            });
            return bound.get();
        }, label);
    }

    private void verifyFileLimit(ActivityScenario<PrivateLibraryActivity> screen, int archiveMiB, int fileMiB) throws Exception {
        LiveFileSettings.save(context, fileMiB);
        BoundedActivityAction.onActivity(screen, a -> session(a).openLive(true));
        await(() -> {
            final var ready = new AtomicReference<>(Boolean.FALSE);
            BoundedActivityAction.onActivity(screen, a -> {
                final var s = session(a);
                ready.set(!s.busy && s.state == PrivateLibrarySession.State.LIVE
                        && s.liveOpening == PrivateLibrarySession.LiveOpening.NONE
                        && s.liveReceive && s.liveServers != null
                        && s.liveLimitAvailable && s.liveLimitMiB == fileMiB
                        && find(a.findViewById(R.id.library_rows), R.id.live_mode_preview) != null);
            });
            return ready.get();
        }, "Receive setup loaded file limit " + fileMiB);
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        awaitRowsBound(screen, "Receive setup rows bound for " + fileMiB);

        final int previewPageMiB = Math.min(fileMiB, archiveMiB);
        final int previewPostMiB = Math.min(previewPageMiB, SelectedPostCodec.MAX_PACKAGE_BYTES / MIB);
        final boolean previewSplit = previewPageMiB > previewPostMiB;

        for (boolean fileOnly : new boolean[]{false, true}) {
            final int effectiveMiB = fileOnly ? fileMiB : previewPageMiB;
            final int effectivePostMiB = fileOnly ? effectiveMiB : previewPostMiB;
            final boolean split = !fileOnly && previewSplit;

            // 1. Setup radio options: preview and file-only labels stay accurate regardless of active selection.
            BoundedActivityAction.onActivity(screen, a -> {
                final var owner = session(a);
                final var rows = a.findViewById(R.id.library_rows);
                final var preview = (RadioButton) find(rows, R.id.live_mode_preview);
                final var file = (RadioButton) find(rows, R.id.live_file_only);
                assertNotNull(preview);
                assertNotNull(file);
                final String expectedPreviewLimit = previewSplit
                        ? a.getString(R.string.live_mode_preview_limit_split, previewPageMiB, previewPostMiB)
                        : a.getString(R.string.live_mode_preview_limit, previewPageMiB);
                final CharSequence previewTitle = a.getText(R.string.live_mode_preview_short);
                assertEquals(DisplayBreaks.text(previewTitle) + "\n" + DisplayBreaks.text(expectedPreviewLimit),
                        preview.getText().toString());
                assertEquals(previewTitle + ". " + expectedPreviewLimit,
                        String.valueOf(preview.getContentDescription()));
                final String expectedFileLimit = a.getString(R.string.live_mode_file_limit, fileMiB);
                final CharSequence fileTitle = a.getText(R.string.live_mode_file_short);
                assertEquals(DisplayBreaks.text(fileTitle) + "\n" + DisplayBreaks.text(expectedFileLimit),
                        file.getText().toString());
                assertEquals(fileTitle + ". " + expectedFileLimit,
                        String.valueOf(file.getContentDescription()));
                if (fileOnly) file.performClick();
                else preview.performClick();
                assertEquals(fileOnly, owner.liveFileOnly);

                // 2. Confirmation dialog (Review connection -> reviewReceive).
                final var code = (EditText) find(rows, R.id.live_code);
                final var consent = (CheckBox) find(rows, R.id.live_consent);
                final var review = find(rows, R.id.live_start);
                assertNotNull(code);
                assertNotNull(consent);
                assertNotNull(review);
                code.setText(VALID_CODE);
                if (!consent.isChecked()) consent.performClick();
                assertTrue(review.isEnabled());
                assertTrue(review.performClick());
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            BoundedActivityAction.onActivity(screen, a -> {
                final AlertDialog dialog = confirmation(a);
                assertNotNull("Receive confirmation shown", dialog);
                assertTrue(dialog.isShowing());
                final View decor = dialog.getWindow().getDecorView();
                final String expectedMode = a.getString(fileOnly ? R.string.live_mode_file_short : R.string.live_mode_preview_short);
                assertTrue("Confirmation shows mode " + expectedMode,
                        containsVisibleText(decor, DisplayBreaks.text(expectedMode)));
                assertEquals(a.getString(R.string.live_receive_review_connect),
                        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).getText().toString());
                final String expectedLimit = expectedLimitText(a, split, effectiveMiB, effectivePostMiB);
                assertTrue("Confirmation shows " + expectedLimit,
                        containsVisibleText(decor, DisplayBreaks.text(expectedLimit)));
                if (split) {
                    assertFalse("Confirmation omits single-limit value",
                            containsVisibleText(decor, DisplayBreaks.text(a.getString(R.string.live_offer_limit_value, effectiveMiB))));
                } else {
                    assertFalse("Confirmation omits split limit value",
                            containsVisibleText(decor, DisplayBreaks.text(a.getString(R.string.live_offer_limit_split, effectiveMiB, effectivePostMiB))));
                }
                final View detailsToggle = find(decor, R.id.live_review_details);
                assertNotNull("Confirmation has Technical details disclosure", detailsToggle);
                final String afterConnect = DisplayBreaks.text(a.getString(R.string.live_receive_review_after_connect));
                assertFalse("Confirmation details start collapsed", containsVisibleText(decor, afterConnect));
                assertTrue(detailsToggle.performClick());
                assertTrue("Confirmation details expand on click", containsVisibleText(decor, afterConnect));
                final View retainedScan = find(decor, R.id.library_retained_scan_status);
                assertNotNull("Confirmation has retained scan status", retainedScan);
                assertEquals(View.GONE, retainedScan.getVisibility());
                dialog.dismiss();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            // 3-6. Waiting, Incoming offer, Session details and Receiving using frozen policy.
            verifyActiveSurfaces(screen, fileMiB, fileOnly, split, effectiveMiB, effectivePostMiB);
        }

        BoundedActivityAction.onActivity(screen, a -> session(a).leaveLive());
        await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.LIBRARY),
                "Returned to Library after file limit " + fileMiB);
    }

    private void verifyActiveSurfaces(ActivityScenario<PrivateLibraryActivity> screen, int fileMiB,
                                      boolean fileOnly, boolean split, int effectiveMiB, int effectivePostMiB) throws Exception {
        final Field activeMaxField = PrivateLibrarySession.class.getDeclaredField("activeReceiveMaximum");
        activeMaxField.setAccessible(true);
        final Field activeTransferField = PrivateLibrarySession.class.getDeclaredField("activeTransfer");
        activeTransferField.setAccessible(true);
        final var frozen = crypto.crab.app.purl.model.ArchiveLimitSettings.snapshot(
                InstrumentationRegistry.getInstrumentation().getTargetContext()).transfer(fileMiB, fileOnly);
        assertEquals((long) effectiveMiB * MIB, frozen.receiveBytes);
        final long wall = SystemClock.elapsedRealtime() + 240_000L;
        boolean changedExternalLimit = false;
        try {
            // 3. Waiting for an offer.
            BoundedActivityAction.onActivity(screen, a -> {
                final var owner = session(a);
                try {
                    activeTransferField.set(owner, frozen);
                    activeMaxField.setLong(owner, frozen.receiveBytes);
                } catch (IllegalAccessException error) {
                    throw new AssertionError(error);
                }
                owner.liveRunning = owner.busy = true;
                owner.liveOfferDecided = false;
                owner.liveCodeDetailsExpanded = false;
                owner.offerDetailsOpen = false;
                owner.liveOffer = "";
                owner.liveProgress = 0;
                owner.liveTotal = 0;
                owner.liveDeadline = owner.liveAbsoluteDeadline = wall;
                redraw(owner);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            awaitRowsBound(screen, "Waiting surface bound");
            BoundedActivityAction.onActivity(screen, a -> {
                final var owner = session(a);
                final View rows = a.findViewById(R.id.library_rows);
                assertModeSummary(a, rows, fileOnly, split, effectiveMiB, effectivePostMiB, "Waiting");
                final String expectedLimit = expectedLimitText(a, split, effectiveMiB, effectivePostMiB);
                assertFalse("Waiting Session details start collapsed", owner.liveCodeDetailsExpanded);
                assertFalse("Waiting hides limit while Session details collapsed",
                        containsVisibleText(rows, DisplayBreaks.text(expectedLimit)));
                final View detailsToggle = find(rows, R.id.live_code_ready_details);
                assertNotNull("Waiting has Session details toggle", detailsToggle);
                assertTrue(detailsToggle.performClick());
                assertTrue("Waiting Session details expanded", owner.liveCodeDetailsExpanded);
                assertTrue("Waiting Session details show " + expectedLimit,
                        containsVisibleText(rows, DisplayBreaks.text(expectedLimit)));
                assertTrue(detailsToggle.performClick());
                assertFalse("Waiting Session details collapsed again", owner.liveCodeDetailsExpanded);
            });

            // Mutate saved File limit externally while active to verify frozen policy display holds.
            if (split) {
                LiveFileSettings.save(context, 8);
                changedExternalLimit = true;
            }

            // 4 & 5. Incoming offer + Session details (collapsed by default, toggled open).
            BoundedActivityAction.onActivity(screen, a -> {
                final var owner = session(a);
                owner.liveOffer = "inert.mht";
                owner.liveTotal = MIB;
                owner.liveDeadline = wall - 180_000L;
                owner.offerDetailsOpen = false;
                redraw(owner);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            awaitRowsBound(screen, "Incoming offer surface bound");
            BoundedActivityAction.onActivity(screen, a -> {
                final var owner = session(a);
                final View rows = a.findViewById(R.id.library_rows);
                assertModeSummary(a, rows, fileOnly, split, effectiveMiB, effectivePostMiB, "Incoming offer");
                if (AppearanceActivity.isZorro(a)) {
                    assertOrdered(rows, "Zorro offer guidance precedes offer title",
                            findVisibleText(rows, DisplayBreaks.text(a.getString(R.string.live_offer_guidance))),
                            findVisibleText(rows, DisplayBreaks.text(a.getString(R.string.live_offer_title))));
                }
                final View offerScanStatus = find(rows, R.id.live_offer_not_scanned);
                assertNotNull("Offer has retained scan status", offerScanStatus);
                assertEquals(View.GONE, offerScanStatus.getVisibility());
                final String expectedLimit = expectedLimitText(a, split, effectiveMiB, effectivePostMiB);
                assertFalse("Offer Session details start collapsed", owner.offerDetailsOpen);
                assertFalse("Offer hides limit while Session details collapsed",
                        containsVisibleText(rows, DisplayBreaks.text(expectedLimit)));
                final View detailsToggle = find(rows, R.id.live_offer_session_details);
                assertNotNull("Offer has Session details toggle", detailsToggle);
                assertTrue(detailsToggle.performClick());
                assertTrue("Offer Session details expanded", owner.offerDetailsOpen);
                assertTrue("Session details shows " + expectedLimit,
                        containsVisibleText(rows, DisplayBreaks.text(expectedLimit)));
                if (split) {
                    assertFalse("Session details omits single-limit value",
                            containsVisibleText(rows, DisplayBreaks.text(a.getString(R.string.live_offer_limit_value, effectiveMiB))));
                } else {
                    assertFalse("Session details omits split limit value",
                            containsVisibleText(rows, DisplayBreaks.text(a.getString(R.string.live_offer_limit_split, effectiveMiB, effectivePostMiB))));
                }
            });

            // 6. Receiving.
            BoundedActivityAction.onActivity(screen, a -> {
                final var owner = session(a);
                owner.liveOfferDecided = true;
                owner.liveCodeDetailsExpanded = false;
                owner.liveOffer = "";
                owner.liveProgress = 1024L;
                owner.liveDeadline = wall;
                redraw(owner);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            awaitRowsBound(screen, "Receiving surface bound");
            BoundedActivityAction.onActivity(screen, a -> {
                final var owner = session(a);
                final View rows = a.findViewById(R.id.library_rows);
                assertModeSummary(a, rows, fileOnly, split, effectiveMiB, effectivePostMiB, "Receiving");
                final String expectedLimit = expectedLimitText(a, split, effectiveMiB, effectivePostMiB);
                assertFalse("Receiving Session details start collapsed", owner.liveCodeDetailsExpanded);
                assertFalse("Receiving hides limit while Session details collapsed",
                        containsVisibleText(rows, DisplayBreaks.text(expectedLimit)));
                final View detailsToggle = find(rows, R.id.live_code_ready_details);
                assertNotNull("Receiving has Session details toggle", detailsToggle);
                assertTrue(detailsToggle.performClick());
                assertTrue("Receiving Session details expanded", owner.liveCodeDetailsExpanded);
                assertTrue("Receiving Session details show " + expectedLimit,
                        containsVisibleText(rows, DisplayBreaks.text(expectedLimit)));
            });
        } finally {
            if (changedExternalLimit) LiveFileSettings.save(context, fileMiB);
            BoundedActivityAction.onActivity(screen, a -> {
                final var owner = session(a);
                try {
                    activeTransferField.set(owner, null);
                    activeMaxField.setLong(owner, 0L);
                } catch (IllegalAccessException error) {
                    throw new AssertionError(error);
                }
                owner.liveRunning = owner.busy = owner.liveOfferDecided = false;
                owner.offerDetailsOpen = owner.liveCodeDetailsExpanded = false;
                owner.liveOffer = "";
                owner.liveProgress = owner.liveTotal = owner.liveDeadline = owner.liveAbsoluteDeadline = 0L;
                redraw(owner);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            awaitRowsBound(screen, "Setup rows restored after active surfaces");
        }
    }

    private static String expectedModeText(Context c, boolean fileOnly, boolean split, int limitMiB, int postMiB) {
        if (fileOnly) return c.getString(R.string.live_mode_compact_file, limitMiB);
        return split
                ? c.getString(R.string.live_mode_compact_preview_split, limitMiB, postMiB)
                : c.getString(R.string.live_mode_compact_preview, limitMiB);
    }

    private static String expectedLimitText(Context c, boolean split, int limitMiB, int postMiB) {
        return split
                ? c.getString(R.string.live_offer_limit_split, limitMiB, postMiB)
                : c.getString(R.string.live_offer_limit_value, limitMiB);
    }

    private static void assertModeSummary(Context c, View rows, boolean fileOnly, boolean split,
                                          int limitMiB, int postMiB, String surface) {
        final String expected = expectedModeText(c, fileOnly, split, limitMiB, postMiB);
        assertTrue(surface + " shows " + expected, containsVisibleText(rows, DisplayBreaks.text(expected)));
        if (split) {
            assertFalse(surface + " omits single preview limit",
                    containsVisibleText(rows, DisplayBreaks.text(c.getString(R.string.live_mode_compact_preview, limitMiB))));
            assertFalse(surface + " omits 16 MiB single preview limit",
                    containsVisibleText(rows, DisplayBreaks.text(c.getString(R.string.live_mode_compact_preview, postMiB))));
        } else if (!fileOnly) {
            assertFalse(surface + " omits split preview wording",
                    containsVisibleText(rows, DisplayBreaks.text(c.getString(R.string.live_mode_compact_preview_split, limitMiB, postMiB))));
        }
    }
}
