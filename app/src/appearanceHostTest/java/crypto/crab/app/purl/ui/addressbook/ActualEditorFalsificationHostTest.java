package crypto.crab.app.purl.ui.addressbook;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import static org.junit.Assert.*;

/**
 * Falsification checks for the independent Editor review findings, through the REAL {@link AddressBookDetailActivity} (the read-only
 * record/topic seams of {@link ActualEditorHostTest.SyntheticEditorActivity}; every write goes to the production DAO, which fails for
 * real on the host). Commands are pressed with a real touch dispatched through the window's view hierarchy (hit testing, enabled
 * state, the queued click), not {@code performClick}, unless a step says it invokes the listener directly. Facts are written to
 * {@code build/editor-falsification/}. Host only: no Realm commit, IME, inset, TalkBack speech or device font fact.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualEditorFalsificationHostTest {
    static final String INVALID = ActualEditorHostTest.INVALID;
    static final String TOR_BLOG = ActualEditorHostTest.TOR_BLOG;
    static final String OTHER = "https://other.example.invalid/page";
    static final String SENTINEL = "sentinel-clip";
    private static final int[][] PROFILES = {{411, 891, 1}, {320, 480, 2}, {900, 600, 1}};
    private static final String[] PROFILE_NAMES = {"phone", "compact320x480-font200", "wide"};

    private static File out() {
        final File dir = new File("build/editor-falsification");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        return dir;
    }
    private static void fact(String file, String line) throws IOException {
        try (var writer = new FileWriter(new File(out(), file), true)) { writer.write(line + "\n"); }
    }

    private static void configure(String locale, int p, Appearance.Skin skin) {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-" + (p == 2 ? "land" : "port") + "-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(PROFILES[p][2]);
        final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }
    private static Intent add() {
        return new Intent(ApplicationProvider.getApplicationContext(), ActualEditorHostTest.SyntheticEditorActivity.class);
    }
    private static Intent edit(String url) {
        return add().putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, url).putExtra(AddressBookDetailActivity.EDIT_EXISTING, true);
    }
    private static ActivityController<ActualEditorHostTest.SyntheticEditorActivity> open(Intent intent, Bundle state, int p) {
        final var controller = Robolectric.buildActivity(ActualEditorHostTest.SyntheticEditorActivity.class, intent);
        if (state == null) controller.setup(); else controller.setup(new Bundle(state));
        layOut(controller.get(), p);
        return controller;
    }
    private static void close(ActivityController<?> controller) { ShadowDialog.reset(); controller.pause().stop().destroy(); }

    private static View root(AppearanceActivity screen) { return ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0); }
    private static int px(AppearanceActivity screen, float dp) { return Math.round(dp * screen.getResources().getDisplayMetrics().density); }
    private static float dp(AppearanceActivity screen, int px) { return px / screen.getResources().getDisplayMetrics().density; }
    private static void layOut(AppearanceActivity screen, int p) {
        final View root = root(screen);
        final int w = px(screen, PROFILES[p][0]), h = px(screen, PROFILES[p][1]);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }
    private static boolean visible(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return view != null;
    }
    private static int[] offsetIn(View view, View ancestor) {
        int x = 0, y = 0;
        for (View v = view; v != ancestor; v = (View) v.getParent()) { x += v.getLeft() - v.getScrollX(); y += v.getTop() - v.getScrollY(); }
        return new int[]{x, y};
    }

    /**
     * A user's tap: scroll the control into the editor's viewport if it is in the form, then dispatch DOWN/UP at its centre through
     * the window's root, so hit testing, enabled/clickable state and the queued click decide. Returns false when it was not tappable
     * (not visible or its centre outside the window).
     */
    static boolean tap(AppearanceActivity screen, int p, View view) {
        if (!visible(view)) return false;
        layOut(screen, p);
        final View root = root(screen);
        final ScrollView scroll = screen.findViewById(R.id.editor_scroll);
        View form = scroll.getChildAt(0);
        boolean inForm = false;
        for (View v = view; v != null; v = v.getParent() instanceof View parent ? parent : null) if (v == form) { inForm = true; break; }
        if (inForm) {
            scroll.scrollTo(0, 0);
            final int top = offsetIn(view, form)[1];
            scroll.scrollTo(0, Math.max(0, top - (scroll.getHeight() - view.getHeight()) / 2));
        }
        final int[] at = offsetIn(view, root);
        final float x = at[0] + view.getWidth() / 2f, y = at[1] + view.getHeight() / 2f;
        if (x < 0 || y < 0 || x > root.getWidth() || y > root.getHeight()) return false;
        final long now = SystemClock.uptimeMillis();
        final MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0);
        final MotionEvent up = MotionEvent.obtain(now, now + 60, MotionEvent.ACTION_UP, x, y, 0);
        root.dispatchTouchEvent(down);
        root.dispatchTouchEvent(up);
        down.recycle(); up.recycle();
        ShadowLooper.idleMainLooper();
        return true;
    }

    private static String state(View view) {
        if (!visible(view)) return "gone";
        final AccessibilityNodeInfo node = view.createAccessibilityNodeInfo();
        return "enabled=" + view.isEnabled() + ",clickable=" + view.isClickable() + ",a11yEnabled=" + node.isEnabled() + ",a11yClickable=" + node.isClickable();
    }
    private static String text(AppearanceActivity screen, int id) { return ((TextView) screen.findViewById(id)).getText().toString(); }

    /** Outcome of one command: what actually happened (started Activity / clipboard / finish / DAO reached / errors shown). */
    private static String outcome(AppearanceActivity screen, ClipboardManager clipboard) {
        final Intent started = Shadows.shadowOf(screen).getNextStartedActivity();
        final String clip = clipboard.getPrimaryClip().getItemAt(0).getText().toString();
        final boolean daoReached = visible(screen.findViewById(R.id.address_storage_card));
        return "started=" + (started == null ? "-" : started.getComponent().getShortClassName()) + ",clip=" + (SENTINEL.equals(clip) ? "unchanged" : clip)
                + ",finishing=" + screen.isFinishing() + ",daoReached=" + daoReached
                + ",nameError=" + visible(screen.findViewById(R.id.add_name_error)) + ",urlError=" + visible(screen.findViewById(R.id.add_url_error));
    }

    // ---- F1 / F7: the action availability matrix, real taps versus direct listener invocation ----

    @Test public void f1ActionAvailabilityAndOutcomes() throws Exception {
        ActualEditorHostTest.source = ActualEditorHostTest.Source.RECORD;
        ActualEditorHostTest.fixture = ActualEditorHostTest.record(TOR_BLOG, "Tor Project blog", "Privacy", "");
        final String file = "f1-action-matrix.tsv";
        fact(file, "skin\tmode\tname\turl\tcommand\tstate\ttap\toutcome-after-tap\tlistener-direct-outcome\treason");
        final int[] commands = {R.id.add_save, R.id.add_visit, R.id.add_clipboard};
        for (var skin : Appearance.Skin.values()) for (String mode : new String[]{"add", "edit"})
            for (String name : new String[]{"", "Named"}) for (String url : new String[]{"", INVALID, TOR_BLOG})
                for (int command : commands) {
                    configure("en", 0, skin);
                    final var controller = open(mode.equals("add") ? add() : edit(TOR_BLOG), null, 0);
                    try {
                        final var screen = controller.get();
                        final var clipboard = (ClipboardManager) screen.getSystemService(Context.CLIPBOARD_SERVICE);
                        clipboard.setPrimaryClip(ClipData.newPlainText("text", SENTINEL));
                        ((EditText) screen.findViewById(R.id.add_name)).setText(name);
                        ((EditText) screen.findViewById(R.id.add_url)).setText(url);
                        final View button = screen.findViewById(command);
                        final String state = state(button);
                        final String reason = visible(screen.findViewById(R.id.add_save_reason_row)) ? text(screen, R.id.add_save_reason) : "-";
                        final boolean tapped = tap(screen, 0, button);
                        final String afterTap = outcome(screen, clipboard);
                        String direct = "-";
                        if (visible(button) && !button.isEnabled()) { // the listener itself, as performClick reaches it regardless of enabled
                            button.performClick();
                            ShadowLooper.idleMainLooper();
                            direct = outcome(screen, clipboard);
                            // Root's claim: a command drawn unavailable could only have been refused.
                            assertTrue(skin + mode + url + ": no Activity from a blocked command", direct.contains("started=-"));
                            assertTrue(skin + mode + url + ": clipboard unchanged by a blocked command", direct.contains("clip=unchanged"));
                            assertTrue(skin + mode + url + ": a blocked command does not finish", direct.contains("finishing=false"));
                            assertTrue(skin + mode + url + ": a blocked Save never reaches the DAO", direct.contains("daoReached=false"));
                        }
                        if (visible(button) && !button.isEnabled()) assertTrue("a disabled command does nothing on a real tap", afterTap.contains("started=-")
                                && afterTap.contains("clip=unchanged") && afterTap.contains("finishing=false") && afterTap.contains("daoReached=false"));
                        fact(file, skin + "\t" + mode + "\t" + (name.isEmpty() ? "empty" : "named") + "\t" + (url.isEmpty() ? "empty" : url.equals(INVALID) ? "invalid" : "valid")
                                + "\t" + screen.getResources().getResourceEntryName(command) + "\t" + state + "\t" + tapped + "\t" + afterTap + "\t" + direct + "\t" + reason);
                    } finally { close(controller); }
                }
    }

    // ---- F2: the Clear Save reason names only actions that exist ----

    @Test public void f2ClearSaveReasonNamesOnlyPresentActions() throws Exception {
        ActualEditorHostTest.source = ActualEditorHostTest.Source.RECORD;
        ActualEditorHostTest.fixture = ActualEditorHostTest.record(INVALID, "Guardian", "News", "");
        for (String locale : new String[]{"en", "cs", "es", "ru"}) for (boolean editing : new boolean[]{false, true}) {
            configure(locale, 0, Appearance.Skin.CLEAR);
            final var controller = open(editing ? edit(INVALID) : add(), null, 0);
            try {
                final var screen = controller.get();
                if (!editing) ((EditText) screen.findViewById(R.id.add_url)).setText(INVALID);
                final String reason = text(screen, R.id.add_save_reason);
                final boolean visitShown = visible(screen.findViewById(R.id.add_visit)), copyShown = visible(screen.findViewById(R.id.add_clipboard));
                fact("f2-clear-reason.tsv", locale + "\t" + (editing ? "edit" : "add") + "\tvisit=" + visitShown + "\tcopy=" + copyShown + "\t" + reason);
                assertEquals(locale + (editing ? " edit" : " add") + ": Visit/Copy presence", editing, visitShown && copyShown);
                // Looked up by name so the before-fix run reports a failed check, not a compile error.
                final int addReason = screen.getResources().getIdentifier("editor_save_reason_add_clear", "string", R.class.getPackageName());
                assertTrue(locale + ": an Add-mode Clear reason exists", editing || addReason != 0);
                assertEquals(locale + (editing ? " edit" : " add") + ": the reason names exactly the present actions",
                        screen.getString(editing ? R.string.editor_save_reason_clear : addReason), reason);
            } finally { close(controller); }
        }
    }

    // ---- F3: the Clear storage banner's inset, and the Czech compact action ----

    @Test public void f3ClearBannerInsetMatchesTheCardPadding() throws Exception {
        ActualEditorHostTest.source = ActualEditorHostTest.Source.RECORD;
        ActualEditorHostTest.fixture = null;
        for (String locale : new String[]{"en", "cs", "es", "ru"}) for (int p : new int[]{0, 1}) {
            configure(locale, p, Appearance.Skin.CLEAR);
            final var controller = open(edit("https://example.invalid/tor-blog-old"), ActualEditorHostTest.conflictState(), p);
            try {
                final var screen = controller.get();
                final View card = screen.findViewById(R.id.address_storage_card);
                final TextView title = screen.findViewById(R.id.address_storage_title), body = screen.findViewById(R.id.address_storage_error);
                final TextView action = screen.findViewById(R.id.address_open_existing);
                final int[] icon = offsetIn((View) title.getParent(), card), bodyAt = offsetIn(body, card);
                final float start = dp(screen, icon[0]), top = dp(screen, icon[1]), end = dp(screen, card.getWidth() - bodyAt[0] - body.getWidth());
                fact("f3-clear-banner.tsv", locale + "\t" + PROFILE_NAMES[p] + "\tstartInsetDp=" + start + "\ttopInsetDp=" + top + "\tendInsetDp=" + end
                        + "\tbodyWidthDp=" + dp(screen, body.getWidth()) + "\topenExistingLines=" + action.getLineCount() + "\topenExistingHeightDp=" + dp(screen, action.getHeight()));
                assertTrue(locale + " " + PROFILE_NAMES[p] + ": banner start inset is the card padding (16dp), not doubled: " + start, start <= 16.5f);
                assertTrue(locale + " " + PROFILE_NAMES[p] + ": banner top inset is the card padding (16dp), not doubled: " + top, top <= 16.5f);
                assertTrue(locale + " " + PROFILE_NAMES[p] + ": banner end inset is the card padding (16dp), not doubled: " + end, end <= 16.5f);
            } finally { close(controller); }
        }
    }

    // ---- F4: Open the existing saved link only while it matches the visible link ----

    @Test public void f4OpenExistingFollowsTheVisibleLink() throws Exception {
        ActualEditorHostTest.source = ActualEditorHostTest.Source.RECORD;
        ActualEditorHostTest.fixture = null;
        for (var skin : Appearance.Skin.values()) {
            configure("en", 0, skin);
            final var controller = open(edit("https://example.invalid/tor-blog-old"), ActualEditorHostTest.conflictState(), 0);
            try {
                var screen = controller.get();
                final View open = screen.findViewById(R.id.address_open_existing);
                assertTrue(skin + ": offered for the link that conflicted", visible(open));
                ((EditText) screen.findViewById(R.id.add_url)).setText(OTHER);
                final boolean shownAfterEdit = visible(open);
                final boolean bannerAfterEdit = visible(screen.findViewById(R.id.address_storage_card));
                fact("f4-open-existing.tsv", skin + "\tvisible-url=OTHER\topenExistingShown=" + shownAfterEdit + "\tbannerShown=" + bannerAfterEdit);
                assertTrue(skin + ": the refusal banner itself stays (baseline behaviour, the draft is unchanged)", bannerAfterEdit);
                assertFalse(skin + ": no Open existing for a record that is not the visible link", shownAfterEdit);
                ((EditText) screen.findViewById(R.id.add_url)).setText(TOR_BLOG);
                assertTrue(skin + ": offered again for the conflicting link", visible(open));
                controller.recreate();
                screen = controller.get();
                layOut(screen, 0);
                assertTrue(skin + ": recreation keeps it", visible(screen.findViewById(R.id.address_open_existing)));
                assertTrue(skin + ": a real tap", tap(screen, 0, screen.findViewById(R.id.address_open_existing)));
                final Intent started = Shadows.shadowOf(screen).getNextStartedActivity();
                assertNotNull(skin + ": opens an editor", started);
                assertEquals(skin + ": exactly the conflicting record", TOR_BLOG, started.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
                assertTrue(skin + ": as an edit", started.getBooleanExtra(AddressBookDetailActivity.EDIT_EXISTING, false));
                assertFalse(skin + ": this draft stays", screen.isFinishing());
                ((EditText) screen.findViewById(R.id.add_url)).setText(OTHER);
                controller.recreate();
                screen = controller.get();
                assertFalse(skin + ": recreation with another visible link keeps it hidden", visible(screen.findViewById(R.id.address_open_existing)));
            } finally { close(controller); }
        }
    }

    // ---- F5: the selected Saved rail destination ----

    @Test public void f5SelectedSavedRailFacts() throws Exception {
        ActualEditorHostTest.source = ActualEditorHostTest.Source.RECORD;
        ActualEditorHostTest.fixture = ActualEditorHostTest.record(TOR_BLOG, "Tor Project blog", "Privacy", "");
        configure("en", 2, Appearance.Skin.CLEAR);
        final var controller = open(edit(TOR_BLOG), null, 2);
        try {
            final var screen = controller.get();
            final View saved = screen.findViewById(R.id.nav_saved), clean = screen.findViewById(R.id.nav_clean);
            final AccessibilityNodeInfo node = saved.createAccessibilityNodeInfo();
            final boolean tapped = tap(screen, 2, saved);
            final Intent fromSaved = Shadows.shadowOf(screen).getNextStartedActivity();
            final boolean checkedAfterOwnTap = ((CompoundButton) saved).isChecked();
            final int labelColor = ((TextView) saved).getCurrentTextColor();
            fact("f5-rail.tsv", "saved\tclass=" + node.getClassName() + "\tcheckable=" + node.isCheckable() + "\tchecked=" + node.isChecked() + "\tselected=" + node.isSelected()
                    + "\tclickable=" + node.isClickable() + "\tstate=" + node.getStateDescription() + "\ttapped=" + tapped + "\tstarted=" + (fromSaved == null ? "-" : fromSaved.getComponent().getShortClassName())
                    + "\tcheckedAfterOwnTap=" + checkedAfterOwnTap + "\tlabelColor=#" + Integer.toHexString(labelColor) + "\tb_primary=#" + Integer.toHexString(screen.getColor(R.color.b_primary)));
            assertTrue("Saved is announced as the checked/selected destination", node.isChecked() && saved.isSelected());
            assertEquals("the checked label colour (b_nav_label state_checked) is drawn", screen.getColor(R.color.b_primary), labelColor);
            assertNull("the selected destination starts nothing", fromSaved);
            assertTrue("a tap on it keeps it checked", checkedAfterOwnTap);
            // Another destination (shared AppearanceActivity binding, same in every rail screen): recorded, not asserted.
            final boolean cleanTapped = tap(screen, 2, clean);
            final Intent fromClean = Shadows.shadowOf(screen).getNextStartedActivity();
            fact("f5-rail.tsv", "clean\tstate=" + clean.getStateDescription() + "\ttapped=" + cleanTapped + "\tstarted=" + (fromClean == null ? "-" : fromClean.getComponent().getShortClassName())
                    + "\tflags=" + (fromClean == null ? "-" : Integer.toHexString(fromClean.getFlags())) + "\teditorFinishing=" + screen.isFinishing()
                    + "\tafterwards cleanChecked=" + ((CompoundButton) clean).isChecked() + " savedChecked=" + ((CompoundButton) saved).isChecked());
        } finally { close(controller); }
    }

    // ---- F6: title height at compact 200% (measurement only) ----

    @Test public void f6CompactTitleFacts() throws Exception {
        ActualEditorHostTest.source = ActualEditorHostTest.Source.RECORD;
        ActualEditorHostTest.fixture = ActualEditorHostTest.record(INVALID, "Guardian", "News", "");
        for (var skin : Appearance.Skin.values()) for (String locale : new String[]{"en", "cs", "es", "ru"}) for (boolean editing : new boolean[]{false, true}) {
            configure(locale, 1, skin);
            final var controller = open(editing ? edit(INVALID) : add(), null, 1);
            try {
                final var screen = controller.get();
                final TextView label = screen.findViewById(R.id.label);
                final ScrollView scroll = screen.findViewById(R.id.editor_scroll);
                final View header = (View) (skin == Appearance.Skin.CLEAR ? label.getParent() : label.getParent().getParent());
                fact("f6-compact-title.tsv", skin + "\t" + locale + "\t" + (editing ? "edit" : "add") + "\t'" + label.getText() + "'\tlines=" + label.getLineCount()
                        + "\theaderDp=" + dp(screen, header.getHeight()) + "\tscrollViewportDp=" + dp(screen, scroll.getHeight()) + "\twindowDp=480"
                        + "\tellipsized=" + (label.getLayout() != null && label.getLayout().getEllipsisCount(label.getLineCount() - 1) > 0));
            } finally { close(controller); }
        }
    }
}
