package crypto.crab.app.purl.ui;

import android.content.Context;
import android.content.ComponentCallbacks;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.UUID;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.AppearanceSession;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Shared presentation boundary. No lifecycle simulation, feature controller or network authority. */
public abstract class AppearanceActivity extends AppCompatActivity {
    private static final AppearanceSession SESSION = new AppearanceSession();
    private static final Set<AppearanceActivity> WINDOWS = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final String APPEARANCE_OWNER = "appearance.owner";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long APPEARANCE_HANDOFF_MS = 3000L;
    private static AppearanceSave pendingAppearanceSave;
    private static AppearanceChange applying;
    private Appearance.Effective presentation;
    private String appearanceOwner;
    private String attachedLanguage;
    private boolean changingLanguage;

    protected final boolean languageChanged() {
        return !attachedLanguage.equals(SharedPreferencesUtils.getAppLanguage(this));
    }

    /** Opt in only on screens with a complete draft handoff. Never recreate a live renderer. */
    protected final boolean refreshLanguage() {
        if (!changingLanguage && languageChanged() && !isFinishing() && !isDestroyed()) {
            changingLanguage = true;
            recreate();
        }
        return changingLanguage;
    }

    protected enum Preference { TOR, SCRIPTS, SAFE, LANGUAGE }

    // Only the active owners can consume a completion. Paused owners read again on resume.
    static void publishBrowsingChange(Preference key) {
        for (var window : new java.util.ArrayList<>(WINDOWS)) {
            if (window.resumed && liveWindow(window)) window.onBrowsingChange(key);
        }
    }

    protected void onBrowsingChange(Preference key) { }

    // A user may leave Settings before its worker publishes the new language.
    static void refreshVisibleDraftLanguages() {
        for (var window : new java.util.ArrayList<>(WINDOWS)) {
            if (window.resumed && (window instanceof MainActivity || window instanceof VisitActivity
                    || window instanceof PurlActivity
                    || window instanceof crypto.crab.app.purl.ui.addressbook.AddressBookActivity
                    || window instanceof crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity)) {
                window.refreshLanguage();
            }
        }
    }

    // REORDER_TO_FRONT selects the foremost instance of the component. Never reach through
    // a newer (possibly external) editor to an older matching draft.
    private static long foregroundSequence;
    private long foregroundOrder;

    final AppearanceActivity foremostWindow(Class<? extends AppearanceActivity> target) {
        AppearanceActivity latest = null;
        for (var window : WINDOWS) {
            if (window.getClass() != target || window.getTaskId() != getTaskId()) continue;
            if (window.isFinishing() || window.isDestroyed() || window.foregroundOrder == 0) return null;
            if (latest == null || latest.foregroundOrder < window.foregroundOrder) latest = window;
        }
        return latest;
    }

    final Intent foremostDraft(Class<? extends AppearanceActivity> target) {
        final AppearanceActivity latest = foremostWindow(target);
        return latest == null ? null : latest.getIntent();
    }

    private boolean stopped;
    private boolean postCreated;
    private boolean resumed;
    private View pendingNotice;
    private View statusInset;
    private static boolean systemDark;
    private static boolean systemObserverInstalled;

    /** Activity resources are pinned; observe the application configuration for the real system mode. */
    private static void observeSystemAppearance(Context context) {
        if (systemObserverInstalled) return;
        context.getApplicationContext().registerComponentCallbacks(new ComponentCallbacks() {
            @Override public void onConfigurationChanged(Configuration configuration) {
                systemDark = (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                appearanceSaved();
            }
            @Override public void onLowMemory() { }
        });
        systemObserverInstalled = true;
    }

    @Override protected void attachBaseContext(Context base) {
        attachedLanguage = base.getResources().getConfiguration().getLocales().get(0).getLanguage();
        observeSystemAppearance(base);
        systemDark = (base.getApplicationContext().getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        presentation = SESSION.attach(this, SharedPreferencesUtils.getAppearance(base), systemDark);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (presentation.dark() ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        super.attachBaseContext(base.createConfigurationContext(config));
    }

    @Override protected void onCreate(Bundle state) {
        // Local explicit night mode pins resource qualifiers. Never mutate global AppCompat mode.
        getDelegate().setLocalNightMode(presentation.dark()
                ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        setTheme(theme(presentation));
        super.onCreate(state);
        appearanceOwner = state == null ? null : state.getString(APPEARANCE_OWNER);
        if (appearanceOwner == null) appearanceOwner = UUID.randomUUID().toString();
        SESSION.created(this, appearanceOwner);
        WINDOWS.add(this);
        if (pendingAppearanceSave != null && !pendingAppearanceSave.owns(this)) pendingAppearanceSave.cancel();
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(presentation.skin() == Appearance.Skin.CLEAR && !presentation.dark()); // Zorro's inset is its ink masthead band
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightNavigationBars(!presentation.dark());
    }

    public static int theme(Appearance.Effective value) {
        return value.skin() == Appearance.Skin.CLEAR
                ? (value.dark() ? R.style.Theme_PUrl_Clear_Dark : R.style.Theme_PUrl_Clear_Light)
                : (value.dark() ? R.style.Theme_PUrl_Zorro_Dark : R.style.Theme_PUrl_Zorro_Light);
    }
    public final Appearance.Effective presentation() { return presentation; }

    /** Resolve paints against this window even if WebView startup changed the live resource mode.
     * Keep the Activity itself as the owner of views, dialogs and actions. */
    public final Context presentationPalette() {
        final var config = new Configuration(getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (presentation.dark() ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        return new android.view.ContextThemeWrapper(
                getApplicationContext().createConfigurationContext(config), theme(presentation));
    }
    public static void appearanceSaved() {
        for (var activity : WINDOWS.toArray(new AppearanceActivity[0])) activity.refreshAppearanceNotice();
    }

    /** Capture only the idle task that originated this write. A saved value alone grants no relaunch. */
    static AppearanceSave beginAppearanceSave(SettingsActivity settings) {
        if (pendingAppearanceSave != null) pendingAppearanceSave.cancel();
        if (applying != null || !settings.isAppearancePage() || !focused(settings)) return null;
        MainActivity home = null;
        for (var owner : WINDOWS) {
            if (owner == settings) continue;
            if (home != null || owner.getClass() != MainActivity.class || !stoppedHome(owner, settings)) return null;
            home = (MainActivity) owner;
        }
        if (home == null && !settings.isTaskRoot()) return null;
        pendingAppearanceSave = new AppearanceSave(settings, home);
        return pendingAppearanceSave;
    }

    private static boolean focused(AppearanceActivity owner) {
        return owner.resumed && owner.postCreated && owner.hasWindowFocus() && liveWindow(owner);
    }

    private static boolean liveWindow(AppearanceActivity owner) {
        return WINDOWS.contains(owner) && !owner.isFinishing() && !owner.isDestroyed();
    }

    private static boolean stoppedHome(AppearanceActivity home, SettingsActivity settings) {
        return home.stopped && home.postCreated && !home.hasWindowFocus()
                && home.getTaskId() == settings.getTaskId() && liveWindow(home);
    }

    static final class AppearanceSave {
        private final SettingsActivity settings;
        private final MainActivity home;
        private final int task;
        private final Runnable timeout = this::cancel;
        private Appearance accepted;
        private boolean returningHome;

        private AppearanceSave(SettingsActivity settings, MainActivity home) {
            this.settings = settings;
            this.home = home;
            task = settings.getTaskId();
        }

        void complete(Appearance accepted) {
            if (pendingAppearanceSave != this) return;
            if (accepted == null) {
                cancel();
                return;
            }
            this.accepted = accepted;
            tryApply();
            // Back can finish Settings before Android gives the original Home focus.
            if (pendingAppearanceSave == this) MAIN.postDelayed(timeout, APPEARANCE_HANDOFF_MS);
        }

        private boolean owns(AppearanceActivity owner) {
            return owner == settings || owner == home;
        }

        private void tryApply() {
            if (pendingAppearanceSave != this || accepted == null) return;
            if (!accepted.equals(SharedPreferencesUtils.getAppearance(settings)) || applying != null) {
                cancel();
                return;
            }
            if ((returningHome ? home : settings).getTaskId() != task) {
                cancel();
                return;
            }
            if (returningHome) {
                if (WINDOWS.contains(settings) || !focused(home)) return;
            } else if (!focused(settings) || home != null && !stoppedHome(home, settings)) {
                cancel();
                return;
            }
            final var desired = accepted.effective(systemDark);
            cancel();
            if (!SESSION.apply(Set.copyOf(WINDOWS), desired)) return;
            applying = new AppearanceChange(returningHome ? null : settings, home, desired);
            applying.start();
        }

        private void cancel() {
            if (pendingAppearanceSave != this) return;
            pendingAppearanceSave = null;
            MAIN.removeCallbacks(timeout);
        }
    }

    final void cancelAppearanceSave() {
        if (pendingAppearanceSave != null && pendingAppearanceSave.settings == this) pendingAppearanceSave.cancel();
    }

    final boolean isApplyingAppearance() {
        return applying != null && applying.owns(this);
    }

    /** Both Settings Back controls already arrive here after returning to the landing page. */
    final void finishAfterAppearance() {
        if (isApplyingAppearance() && !applying.homeReady()) {
            applying.finishRequested = true;
        } else {
            if (pendingAppearanceSave != null && pendingAppearanceSave.settings == this && pendingAppearanceSave.home != null)
                pendingAppearanceSave.returningHome = true;
            finish();
        }
    }

    private static final class AppearanceChange {
        private final AppearanceActivity settings;
        private final AppearanceActivity home;
        private final Appearance.Effective desired;
        private final Appearance.Effective previous;
        private final Runnable timeout = this::finishChange;
        private boolean settingsRequested;
        private boolean finishRequested;

        AppearanceChange(SettingsActivity settings, MainActivity home, Appearance.Effective desired) {
            this.settings = settings;
            this.home = home;
            this.desired = desired;
            previous = (home == null ? this.settings : this.home).presentation;
        }

        boolean owns(AppearanceActivity owner) {
            return settings != null && settings.appearanceOwner.equals(owner.appearanceOwner)
                    || home != null && home.appearanceOwner.equals(owner.appearanceOwner);
        }

        void start() {
            // An Android relaunch is asynchronous. Release a queued Back if the expected handoff never arrives.
            MAIN.postDelayed(timeout, APPEARANCE_HANDOFF_MS);
            recreate(home == null ? settings : home);
        }

        void ready(AppearanceActivity owner) {
            if (!owns(owner) || owner == home || owner == settings || !desired.equals(owner.presentation)) return;
            if (settings == null) {
                finishChange();
            } else if (home != null && home.appearanceOwner.equals(owner.appearanceOwner)) {
                // Finish the stopped Home's native transaction before requesting the foreground relaunch.
                MAIN.post(this::replaceSettings);
            } else if (homeReady()) {
                finishChange();
            }
        }

        private boolean homeReady() {
            if (home == null) return true;
            for (var window : WINDOWS) {
                if (window != home && window.postCreated && !window.isFinishing()
                        && home.appearanceOwner.equals(window.appearanceOwner) && desired.equals(window.presentation)) return true;
            }
            return false;
        }

        private void replaceSettings() {
            if (applying != this || !homeReady()) return;
            final var current = settingsWindow();
            if (current == null || finishRequested || desired.equals(current.presentation)) {
                finishChange();
            } else if (!settingsRequested) {
                settingsRequested = true;
                recreate(current);
            }
        }

        private void recreate(AppearanceActivity owner) {
            try {
                owner.recreate();
            } catch (IllegalStateException unavailable) {
                finishChange();
            }
        }

        private AppearanceActivity settingsWindow() {
            if (settings == null) return null;
            for (var window : WINDOWS) {
                if (settings.appearanceOwner.equals(window.appearanceOwner)
                        && !window.isFinishing() && !window.isDestroyed()) return window;
            }
            return null;
        }

        private void finishChange() {
            if (applying != this) return;
            applying = null;
            MAIN.removeCallbacks(timeout);
            if (WINDOWS.stream().noneMatch(window -> desired.equals(window.presentation))) {
                SESSION.restore(desired, previous);
            }
            appearanceSaved();
            SettingsActivity.refreshAppearanceOwners();
            if (finishRequested) {
                final var current = settingsWindow();
                if (current != null) current.finish();
            }
        }
    }

    @Override public void onConfigurationChanged(Configuration config) {
        systemDark = (getApplicationContext().getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        // AppCompat sees our original mode; this configuration event cannot recreate/retire work.
        final var pinned = new Configuration(config);
        pinned.uiMode = (pinned.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (presentation.dark() ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        super.onConfigurationChanged(pinned);
        appearanceSaved();
    }
    @Override protected void onStart() {
        super.onStart();
        stopped = false;
    }
    @Override protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        postCreated = true;
        if (applying != null) applying.ready(this);
    }
    @Override protected void onResume() {
        super.onResume();
        foregroundOrder = ++foregroundSequence;
        resumed = true;
        holdNavigationSelection(navigation);
        refreshAppearanceNotice();
        if (pendingAppearanceSave != null && pendingAppearanceSave.home == this) pendingAppearanceSave.tryApply();
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (pendingAppearanceSave == null) return;
        if (pendingAppearanceSave.home == this && focused) pendingAppearanceSave.tryApply();
        else if (pendingAppearanceSave.settings == this && !pendingAppearanceSave.returningHome && !focused)
            pendingAppearanceSave.cancel();
    }
    @Override protected void onPause() {
        resumed = false;
        if (pendingAppearanceSave != null && (pendingAppearanceSave.home == this
                || pendingAppearanceSave.settings == this && !pendingAppearanceSave.returningHome)) pendingAppearanceSave.cancel();
        super.onPause();
    }
    @Override protected void onStop() {
        stopped = true;
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(APPEARANCE_OWNER, appearanceOwner);
    }
    @Override protected void onDestroy() {
        WINDOWS.remove(this);
        SESSION.detach(this, isChangingConfigurations());
        if (!isChangingConfigurations() && applying != null && applying.owns(this)) applying.finishChange();
        final var pending = pendingAppearanceSave;
        if (pending != null && pending.owns(this)) {
            if (pending.settings == this && pending.returningHome && !isChangingConfigurations())
                MAIN.post(pending::tryApply);
            else pending.cancel();
        }
        super.onDestroy();
    }
    protected View attachAppearanceNotice(LinearLayout outer, TextView notice) {
        outer.addView(notice);
        return notice;
    }

    protected boolean usesGlobalAppearanceNotice() {
        return true;
    }

    protected final void refreshAppearanceNotice() {
        if (pendingNotice != null) {
            boolean show = usesGlobalAppearanceNotice() && !isApplyingAppearance()
                    && !presentation.equals(SharedPreferencesUtils.getAppearance(this).effective(systemDark));
            pendingNotice.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    @Override public void setContentView(int layout) {
        final int selectedLayout = presentation.skin() == Appearance.Skin.ZORRO ? zorroVariant(layout) : layout;
        final var content = getLayoutInflater().inflate(selectedLayout, null, false);
        setContentView(content);
    }
    /** Layout for a dynamic row, panel or dialog: the owning Activity's skin picks the matching resource. */
    public static int skinLayout(Context context, int layout) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper wrapper) {
            if (current instanceof AppearanceActivity activity)
                return activity.presentation().skin() == Appearance.Skin.ZORRO ? activity.zorroVariant(layout) : layout;
            current = wrapper.getBaseContext();
        }
        return layout;
    }
    public static boolean isZorro(Context context) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper wrapper) {
            if (current instanceof AppearanceActivity activity) return activity.presentation().skin() == Appearance.Skin.ZORRO;
            current = wrapper.getBaseContext();
        }
        return false;
    }
    /** Zorro compositions are separate resources named e_&lt;screen&gt;; Clear owns the base resource. */
    int zorroVariant(int layout) {
        final var name = getResources().getResourceEntryName(layout);
        final int variant = getResources().getIdentifier("e_" + name, "layout", getPackageName());
        return variant != 0 ? variant : layout;
    }
    /** The bound screen content: its destinations are held to the screen's own selection. */
    private View navigation;
    @Override public void setContentView(View content) {
        navigation = content;
        final var outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(AppearanceResources.color(this, R.attr.purlBackground));
        // App-owned status-inset band: Zorro's ink masthead colour (light icons in both modes) or the Clear
        // background (icon tone follows the mode). Android 15+ draws transparent system bars, so the legacy
        // theme statusBarColor cannot supply this background.
        statusInset = new View(this);
        statusInset.setId(R.id.appearance_status_inset);
        statusInset.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        statusInset.setBackgroundColor(presentation.skin() == Appearance.Skin.ZORRO
                ? getColor(R.color.e_header_band) : AppearanceResources.color(this, R.attr.purlBackground));
        outer.addView(statusInset, new LinearLayout.LayoutParams(-1, 0));
        var notice = new TextView(this);
        notice.setId(R.id.appearance_pending_notice);
        notice.setText(R.string.appearance_deferred);
        notice.setTextSize(14);
        notice.setTextColor(AppearanceResources.color(this, R.attr.purlText));
        notice.setBackgroundColor(AppearanceResources.color(this, R.attr.purlTonal));
        notice.setPadding(dp(12), dp(8), dp(12), dp(8));
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        pendingNotice = attachAppearanceNotice(outer, notice);
        outer.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        bindCommands(content);
        scrollShortRails(content);
        super.setContentView(outer);
        ViewCompat.setOnApplyWindowInsetsListener(outer, (view, insets) -> {
            final var edges = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(edges.left, 0, edges.right, edges.bottom);
            statusInset.getLayoutParams().height = edges.top;
            statusInset.requestLayout();
            // Inner legacy screens keep their original padding without doubling system insets.
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(outer);
        refreshAppearanceNotice();
    }
    private Class<?> cleanDestination() {
        // Resume an existing editor draft in this task. Only explicit entry from
        // the landing screen should create a new editor.
        for (var window : WINDOWS) {
            if (window instanceof PurlActivity && liveWindow(window) && window.getTaskId() == getTaskId())
                return PurlActivity.class;
        }
        return MainActivity.class;
    }

    private void bindCommands(View node) {
        Class<?> destination = node.getId() == R.id.nav_clean ? PurlActivity.class
                : node.getId() == R.id.nav_saved ? crypto.crab.app.purl.ui.addressbook.AddressBookActivity.class
                : node.getId() == R.id.nav_browse ? VisitActivity.class
                : node.getId() == R.id.nav_library ? crypto.crab.app.purl.ui.web.PrivateLibraryActivity.class : null;
        if (destination != null) {
            final Class<?> target = destination;
            final boolean selected = target.isInstance(this) || target == PurlActivity.class && this instanceof MainActivity;
            node.setSelected(selected);
            if (node instanceof android.widget.CompoundButton radio) radio.setChecked(selected);
            node.setStateDescription(getString(selected ? R.string.appearance_selected : R.string.appearance_destination));
            node.setSaveEnabled(false); // a restored button state must never override the selection the Activity binds
            node.setOnClickListener(view -> {
                holdNavigationSelection(navigation);
                if (!selected) {
                    var screen = target == PurlActivity.class ? cleanDestination() : target;
                    startActivity(new Intent(this, screen).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                }
            });
        }
        if (node.getId() == R.id.nav_settings) {
            node.setSelected(node instanceof android.widget.CompoundButton radio && radio.isChecked()); // the layout's own checked state is the screen's selection
            node.setSaveEnabled(false);
            node.setOnClickListener(view -> {
                holdNavigationSelection(navigation);
                startActivity(new Intent(this, SettingsActivity.class));
            });
        }
        if (node.getId() == R.id.design_settings)
            node.setOnClickListener(view -> startActivity(new Intent(this, SettingsActivity.class)));
        if (node instanceof com.google.android.material.button.MaterialButtonToggleGroup segments) stackSegmentsWhenTheyDoNotFit(segments);
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) bindCommands(group.getChildAt(i));
            adaptDestinations(group); // after the children: the group decides once, from every item's final selection and name
        }
    }
    /**
     * Clear's destinations are RadioButtons, so a real tap checks the tapped one BEFORE its owner starts the other screen, and a restored instance
     * state could do the same after recreation. The Activity owns the selection: a destination is checked exactly when the view is SELECTED (set when
     * bound, or by a screen that marks its own destination later). Called from every tap and from onResume; a RadioGroup is told through
     * check/clearCheck so it keeps its own record, and a screen with no selected destination stays without one.
     */
    private static void holdNavigationSelection(View node) {
        if (node instanceof android.widget.RadioGroup group) {
            boolean any = false;
            int selectedId = View.NO_ID;
            for (int i = 0; i < group.getChildCount(); i++)
                if (isDestination(group.getChildAt(i).getId()) && group.getChildAt(i) instanceof android.widget.CompoundButton) {
                    any = true;
                    if (group.getChildAt(i).isSelected() && selectedId == View.NO_ID) selectedId = group.getChildAt(i).getId();
                }
            if (any) { if (selectedId == View.NO_ID) group.clearCheck(); else group.check(selectedId); return; }
        } else if (node instanceof android.widget.CompoundButton radio && isDestination(node.getId())) {
            radio.setChecked(radio.isSelected());
            return;
        }
        if (node instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) holdNavigationSelection(group.getChildAt(i));
    }
    /**
     * A segmented control whose longest label word cannot fit its share of a phone row (at large text) stacks vertically, the same
     * buttons with the same ids, checked state and listeners, so a label is never cut to "Přímé s…". Estimated from the screen width and
     * each button's own paint, because the real row width is not known while the layout is being bound. Wide screens and fitting labels keep the row.
     */
    private void stackSegmentsWhenTheyDoNotFit(com.google.android.material.button.MaterialButtonToggleGroup group) {
        final var configuration = getResources().getConfiguration();
        if (configuration.fontScale < 1.3f || configuration.screenWidthDp >= 600 || group.getOrientation() == LinearLayout.VERTICAL || group.getChildCount() < 2) return;
        final float row = getResources().getDisplayMetrics().widthPixels - dp(96);
        final float share = row / group.getChildCount();
        boolean fits = true;
        for (int i = 0; i < group.getChildCount(); i++) {
            if (!(group.getChildAt(i) instanceof com.google.android.material.button.MaterialButton button) || button.getVisibility() == View.GONE) continue;
            // The whole label on one line: a segment button's label does not wrap in practice (it ends in an ellipsis), so the full width is what must fit.
            final float longest = button.getPaint().measureText(button.getText().toString());
            final float need = longest + button.getPaddingStart() + button.getPaddingEnd() + (button.getIconSize() + button.getIconPadding());
            if (need > share) fits = false;
        }
        if (fits) return;
        group.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < group.getChildCount(); i++)
            if (group.getChildAt(i).getLayoutParams() instanceof LinearLayout.LayoutParams params) {
                params.width = ViewGroup.LayoutParams.MATCH_PARENT; params.weight = 0;
                group.getChildAt(i).setLayoutParams(params);
            }
    }
    /**
     * Clear's wide rail stacks five 72dp+ items under the logo, about 450dp, but a landscape phone is wide (so it gets the rail) and only about
     * 360-410dp tall: Settings, pinned last, would be clipped. The item column is therefore wrapped in a scroller that fills the viewport. Where the
     * items fit nothing changes (nothing scrolls; the spacer still pins Settings to the bottom); where they do not, they scroll and focus
     * brings the focused destination into view. Wrapped after binding so the width decisions of {@link #adaptDestinations} saw the original parents.
     */
    private void scrollShortRails(View node) {
        if (!(node instanceof ViewGroup group)) return;
        if (node instanceof android.widget.RadioGroup items && items.findViewById(R.id.nav_settings) != null
                && items.getParent() instanceof LinearLayout column && column.getOrientation() == LinearLayout.VERTICAL) {
            final int index = column.indexOfChild(items);
            final var slot = items.getLayoutParams(); // height 0, weight 1: the rail's remaining height
            final var scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            scroll.setVerticalScrollBarEnabled(true);
            column.removeViewAt(index);
            scroll.addView(items, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            column.addView(scroll, index, slot);
            return;
        }
        for (int i = 0; i < group.getChildCount(); i++) scrollShortRails(group.getChildAt(i));
    }
    /** Smallest space between two drawn navigation labels for the bar to keep every label at large text. */
    private static final int MIN_LABEL_GAP_DP = 12;
    private static boolean isDestination(int id) {
        return id == R.id.nav_clean || id == R.id.nav_saved || id == R.id.nav_browse || id == R.id.nav_library || id == R.id.nav_settings;
    }
    /**
     * Clear's navigation at large text, decided once per group of destinations (the phone bar of four, or the wide rail of five with Settings).
     * Every destination keeps its name as accessible name and tooltip. The labels are MEASURED, never assumed:
     * <ul>
     * <li>Phone bar: when the labels of all destinations fit one row (their own widths, 72dp minimum each, within the bar's real width) every label stays,
     * e.g. English at 411dp and 200%; otherwise only the SELECTED item keeps its whole label and takes the width it needs (B DESIGN, "Known limits": cs/ru
     * fall back to the selected label) and the others are named icons. Where even that is wider than the row, the bar's side padding is given up and
     * the Flow wraps; no destination ever becomes label-less on a phone bar except by that selected-label fallback, and the selected label is never dropped.</li>
     * <li>Wide rail: ordinary text keeps the 96dp rail with a tighter side padding. At large text the rail grows to the widest whole label
     * (at most 30% of the screen) so every destination keeps its label; where that is more than 30% only the selected label is kept, with the rail
     * as wide as that label needs, and the other destinations are named icons. A label is never cut, shrunk or wrapped inside a word.</li>
     * </ul>
     * The state description keeps "Selected"/"Destination". Only paints and the configuration are read, so there is no layout feedback loop.
     */
    private void adaptDestinations(ViewGroup group) {
        final var items = new java.util.ArrayList<TextView>();
        for (int i = 0; i < group.getChildCount(); i++)
            if (group.getChildAt(i) instanceof TextView label && isDestination(label.getId()) && label.getVisibility() != View.GONE && label.getText().length() > 0) items.add(label);
        if (items.isEmpty()) return;
        final var configuration = getResources().getConfiguration();
        final boolean wide = configuration.screenWidthDp >= 600;
        final float density = getResources().getDisplayMetrics().density;
        final float screen = configuration.screenWidthDp * density;
        if (wide) for (TextView label : items) label.setPadding(dp(4), label.getPaddingTop(), dp(4), label.getPaddingBottom());
        if (!wide && configuration.fontScale < 1.3f) return;
        // the accessible name never depends on the drawn label
        final var names = new CharSequence[items.size()];
        for (int i = 0; i < items.size(); i++) {
            names[i] = items.get(i).getText();
            items.get(i).setContentDescription(names[i]);
            items.get(i).setTooltipText(names[i]);
        }
        final var widths = new float[items.size()];
        float widest = 0, selectedWidth = 0;
        for (int i = 0; i < items.size(); i++) {
            final TextView label = items.get(i);
            widths[i] = label.getPaint().measureText(names[i].toString()) + label.getPaddingLeft() + label.getPaddingRight();
            widest = Math.max(widest, widths[i]);
            if (isSelectedItem(label)) selectedWidth = widths[i];
        }
        if (wide) {
            final float cap = screen * 0.3f;
            final View rail = railColumn(group);
            final boolean everyLabel = widest <= cap;
            final float railWidth = everyLabel ? widest : selectedWidth;
            if (!everyLabel) for (TextView label : items) if (!isSelectedItem(label)) iconOnly(label);
            // the selected label is never given up: the rail is as wide as that whole label needs (a label is a single word, far below the screen)
            if (rail != null && railWidth > rail.getLayoutParams().width) { // railColumn() is positive-fixed, so this only widens: a rail is never narrowed
                rail.getLayoutParams().width = (int) Math.ceil(railWidth) + dp(2);
                rail.requestLayout();
            }
            return;
        }
        final boolean shortScreen = configuration.screenHeightDp < 600; // 320x480 at 200%: the bar stays within 20% of the screen
        final float row = screen - group.getPaddingLeft() - group.getPaddingRight();
        for (TextView label : items) {
            label.setPadding(dp(4), shortScreen ? dp(4) : label.getPaddingTop(), dp(4), shortScreen ? dp(6) : label.getPaddingBottom());
            if (shortScreen) label.setCompoundDrawablePadding(dp(1)); // the 4sp icon-to-label gap is 7dp at 200%; a short screen keeps the bar as low as before
            // Every destination gets the labelled item's height, so icon-only and labelled items sit on one row of the wrapping chain.
            final android.graphics.drawable.Drawable icon = label.getCompoundDrawables()[1];
            final int itemHeight = label.getPaddingTop() + (icon == null ? 0 : icon.getIntrinsicHeight()) + label.getCompoundDrawablePadding()
                    + label.getLineHeight() + label.getPaddingBottom();
            label.setMinimumHeight(shortScreen ? itemHeight : Math.max(label.getMinimumHeight(), itemHeight)); // View's minimum: it is the style's 72dp
        }
        // Re-measure with the padding now in place. Every label stays only when the row fits AND the drawn labels keep a readable space between
        // them (Flow spreads the slack evenly between the boxes, so the space between two drawn words also includes each box's own extra width).
        final int count = items.size();
        final var boxes = new float[count];
        float total = 0;
        for (int i = 0; i < count; i++) {
            final TextView item = items.get(i);
            boxes[i] = Math.max(item.getPaint().measureText(names[i].toString()) + item.getPaddingLeft() + item.getPaddingRight(), minWidth(item));
            total += boxes[i];
        }
        boolean readable = total <= row;
        for (int i = 1; i < count && readable; i++) {
            final float between = (row - total) / (count - 1)
                    + (boxes[i - 1] - items.get(i - 1).getPaint().measureText(names[i - 1].toString())) / 2f
                    + (boxes[i] - items.get(i).getPaint().measureText(names[i].toString())) / 2f;
            if (between < dp(MIN_LABEL_GAP_DP)) readable = false;
        }
        if (readable) {
            if (group instanceof ClearDestinationBar bar) bar.compactLargeIcons();
            return;
        }
        // B DESIGN "Known limits": cs/ru at large text show only the SELECTED item's label (state description kept). The other destinations are
        // named icons in compact 48dp+ cells, so the selected whole label fits one row. Where even that cannot (a 320dp screen at 200%), the bar's
        // side padding is given up first; the Flow then wraps rather than ever clipping, shrinking or dropping the label.
        float cells = 0;
        for (TextView label : items) {
            if (isSelectedItem(label)) continue;
            iconOnly(label);
        }
        for (int i = 0; i < count; i++) {
            final TextView label = items.get(i);
            final android.graphics.drawable.Drawable icon = label.getCompoundDrawables()[1];
            cells += isSelectedItem(label) ? Math.max(Math.max(label.getPaint().measureText(names[i].toString()), icon == null ? 0 : icon.getIntrinsicWidth())
                    + label.getPaddingLeft() + label.getPaddingRight(), minWidth(label))
                    : Math.max(Math.max(minWidth(label), label.getMinimumWidth()), (icon == null ? 0 : icon.getIntrinsicWidth()) + label.getPaddingLeft() + label.getPaddingRight());
        }
        if (cells > row && group.getPaddingLeft() + group.getPaddingRight() > 0) group.setPadding(0, group.getPaddingTop(), 0, group.getPaddingBottom());
    }
    /**
     * The rail column whose fixed width the destinations may widen: the nearest vertical LinearLayout above the group with a positive fixed width.
     * Wrappers between them (the rail's ScrollView, declared match_parent in the layout) are skipped and keep their own size; any other parent ends the
     * search, so a match_parent/wrap_content view is never given a fixed width and an unrelated ancestor is never resized.
     */
    private static LinearLayout railColumn(ViewGroup group) {
        for (var parent = group.getParent(); parent instanceof ViewGroup ancestor; parent = ancestor.getParent()) {
            if (ancestor instanceof LinearLayout column && column.getOrientation() == LinearLayout.VERTICAL
                    && column.getLayoutParams() != null && column.getLayoutParams().width > 0) return column;
            if (!(ancestor instanceof android.widget.FrameLayout)) return null; // ScrollView is a FrameLayout
        }
        return null;
    }
    /** The width an item will really take at least: the TextView minWidth the style sets (72dp) or the View minimum, whichever is larger. */
    private static int minWidth(TextView label) { return Math.max(label.getMinWidth(), label.getMinimumWidth()); }
    private static boolean isSelectedItem(TextView label) {
        return label.isSelected() || label instanceof android.widget.CompoundButton radio && radio.isChecked();
    }
    /**
     * The destination keeps a 48dp+ target and its accessible name/tooltip; its label is not drawn. The icon drawable is a 56sp x 32sp canvas with
     * the 24sp glyph in its middle (room for the selected pill); an unselected icon cell crops that canvas to the glyph plus the item's padding,
     * so it is a compact target instead of the oversized pill-wide cell (the glyph, its tint and size are unchanged).
     */
    private void iconOnly(TextView label) {
        label.setMinWidth(dp(48)); // the style's TextView minWidth (72dp) would otherwise decide the cell; the View minimum alone does not lower it
        label.setMinimumWidth(dp(48));
        label.setText("");
        label.setMaxLines(0); // an empty label would still reserve one 200%-text line under the icon
        final android.graphics.drawable.Drawable icon = label.getCompoundDrawables()[1];
        if (icon == null || icon.getIntrinsicWidth() <= 0) return;
        final int glyph = Math.round(icon.getIntrinsicWidth() * 24f / 56f); // the glyph is 24 of the canvas's 56 units wide
        final int crop = Math.max(0, (icon.getIntrinsicWidth() - glyph) / 2);
        label.setCompoundDrawablesWithIntrinsicBounds(null, new android.graphics.drawable.InsetDrawable(icon, -crop, 0, -crop, 0), null, null);
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
