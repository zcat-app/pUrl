package crypto.crab.app.purl.ui;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.EnumMap;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.WebDnsEditor;
import crypto.crab.app.purl.nym.WebDnsEditor.Item;
import crypto.crab.app.purl.nym.WebDnsEditor.Scope;
import crypto.crab.app.purl.nym.WebDnsEditor.Status;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** Shared offline editor. The owner callback refreshes presentation only. */
public final class WebDnsPicker {
    private final AppearanceActivity host;
    private final SettingsSurfaces ui;
    private final WebDnsEditor editor;
    private final Scope scope;

    /** Only an explicit, in-flight Save survives recreation. No draft or result enters a Bundle. */
    public static final class SaveState extends androidx.lifecycle.ViewModel {
        private Pending pending;
        private java.lang.ref.WeakReference<WebDnsPicker> activeNym = new java.lang.ref.WeakReference<>(null);
        @Override protected void onCleared() { pending = null; activeNym.clear(); }
    }

    private static final class Pending {
        final WebDnsEditor editor;
        final Scope scope;
        final Item item;
        final String address, numeric;
        Status result;
        java.lang.ref.WeakReference<WebDnsPicker> owner;

        Pending(WebDnsPicker picker, String address, String numeric) {
            editor = picker.editor;
            scope = picker.scope;
            item = picker.selected;
            this.address = address;
            this.numeric = numeric;
            owner = new java.lang.ref.WeakReference<>(picker);
        }

        void write(SaveState state) {
            Status status;
            try {
                status = editor.save(item, address, numeric);
            } catch (RuntimeException unavailable) {
                status = Status.FAILED;
            }
            final var completed = status;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (state.pending != this) return;
                result = completed;
                var picker = owner.get();
                if (picker != null) picker.deliver(state);
            });
        }
    }

    private static SaveState state(AppearanceActivity host) {
        return new androidx.lifecycle.ViewModelProvider(host).get(SaveState.class);
    }

    /** Retirement changes only the disclosure on the current dialog, including during Save. */
    public static void nymVisitStopped(AppearanceActivity host) {
        var active = state(host).activeNym;
        var picker = active.get();
        if (picker == null || picker.host != host || !picker.dialog.isShowing()) return;
        active.clear();
        picker.activeProvider.setVisibility(View.GONE);
        picker.futureVisits.setVisibility(View.GONE);
    }

    /** Rebind only the local Save operation. Never restore a Start dialog or its callback. */
    public static void resumeSave(AppearanceActivity host, Scope scope,
                                  java.util.function.Supplier<String> active, Runnable saved) {
        var pending = state(host).pending;
        if (pending == null || pending.scope != scope || host.isFinishing()) return;
        var current = pending.owner.get();
        if (current != null && current.host == host && current.dialog.isShowing()) return;
        new WebDnsPicker(host, scope, active.get(), saved, pending, null);
    }
    private final Runnable saved;
    private final EnumMap<Item,RadioButton> options = new EnumMap<>(Item.class);
    private final Dialog dialog;
    private final ScrollView scroll;
    private final Input url, ip;
    private final int errorInk;
    private final TextView error, save, cancel;
    private TextView activeProvider, futureVisits;
    private Item selected;

    public static TextView action(AppearanceActivity host, Scope scope,
                                  java.util.function.Supplier<String> active, Runnable saved) {
        var button = new SettingsSurfaces(host, host.presentationPalette()).button(R.string.web_dns_change, false);
        button.setOnClickListener(v -> showFrom(host, scope, active.get(), saved, v));
        return button;
    }

    public static Dialog show(AppearanceActivity host, Scope scope, String active, Runnable saved) {
        return showFrom(host, scope, active, saved, null);
    }

    static Dialog showFrom(AppearanceActivity host, Scope scope, String active, Runnable saved, View opener) {
        var pending = state(host).pending;
        if (pending != null) {
            var current = pending.owner.get();
            if (current != null && current.host == host && current.dialog.isShowing()) return current.dialog;
        }
        return new WebDnsPicker(host, scope, active, saved, pending, pending == null ? opener : null).dialog;
    }

    static int title(Item item) {
        return switch (item) {
            case DEFAULTS -> R.string.web_dns_defaults;
            case QUAD9 -> R.string.web_dns_quad9;
            case CLOUDFLARE -> R.string.web_dns_cloudflare;
            case GOOGLE -> R.string.web_dns_google;
            case CUSTOM -> R.string.web_dns_custom;
            case INVALID -> R.string.web_dns_broken;
        };
    }

    private static int reason(Status status) {
        return switch (status) {
            case READY -> 0;
            case DIRECT_ONLY -> R.string.web_dns_direct_only;
            case NYM_ONLY -> R.string.web_dns_nym_only;
            case UNAVAILABLE -> R.string.web_dns_unavailable;
            case INVALID -> R.string.web_dns_invalid;
            case FAILED -> R.string.web_dns_failed;
            case CHANGED -> R.string.web_dns_changed;
            case EXIT -> R.string.web_dns_exit;
        };
    }

    private WebDnsPicker(AppearanceActivity host, Scope scope, String active, Runnable saved, Pending pending,
                         View opener) {
        this.host = host;
        this.scope = scope;
        this.saved = saved;
        ui = new SettingsSurfaces(host, host.presentationPalette());
        errorInk = ui.dark ? android.graphics.Color.rgb(255, 171, 171) : android.graphics.Color.rgb(143, 12, 24);
        editor = pending == null ? new WebDnsEditor(host.getApplicationContext(), scope) : pending.editor;
        selected = pending == null ? editor.selected() : pending.item;
        dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(R.string.web_dns_title);
        var frame = ui.column();
        frame.setBackgroundColor(ui.background);
        var body = ui.column();
        scroll = ui.scroller(body);
        scroll.setId(R.id.web_dns_scroll);
        frame.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        var heading = ui.text(ui.str(R.string.web_dns_title), ui.zorro ? 27 : 25, true, ui.ink);
        heading.setAccessibilityHeading(true);
        if (ui.zorro) heading.setTypeface(Typeface.SERIF, Typeface.BOLD_ITALIC);
        ui.add(body, heading);
        if (ui.zorro) {
            var rule = new View(host);
            rule.setBackgroundColor(ui.color(R.color.e_header_rule));
            body.addView(rule, new LinearLayout.LayoutParams(-1, ui.dp(3)));
        }
        ui.gap(body, 14);
        if (active != null) {
            activeProvider = ui.text(active, 16, true, ui.ink);
            ui.add(body, activeProvider);
            futureVisits = paragraph(body, R.string.web_dns_future);
        }
        var guidance = ui.str(R.string.web_dns_guidance);
        if (ui.zorro) ui.add(body, ui.message(guidance, R.drawable.settings_zorro_calm, null, false, ui.dark));
        else ui.add(body, ui.text(guidance, 16, false, ui.ink));
        paragraph(body, R.string.web_dns_note);
        if (selected == Item.INVALID) paragraph(body, R.string.web_dns_broken);
        var presets = panel();
        ui.add(body, presets);
        option(presets, Item.DEFAULTS, R.string.web_dns_default_info);
        option(presets, Item.QUAD9, R.string.web_dns_quad_info);
        option(presets, Item.CLOUDFLARE, R.string.web_dns_cloud_info);
        option(presets, Item.GOOGLE, R.string.web_dns_google_info);
        var details = ui.column();
        paragraph(details, R.string.web_dns_visibility);
        paragraph(details, R.string.web_dns_quad_detail);
        paragraph(details, R.string.web_dns_cloud_detail);
        paragraph(details, R.string.web_dns_google_detail);
        section(body, details, R.string.web_dns_privacy, R.id.web_dns_privacy, false);
        var custom = panel();
        option(custom, Item.CUSTOM, 0);
        paragraph(custom, R.string.web_dns_trust);
        url = field(custom, R.string.web_dns_address, R.id.web_dns_address, pending == null ? editor.address() : pending.address);
        ip = field(custom, R.string.web_dns_ip, R.id.web_dns_ip, pending == null ? editor.ip() : pending.numeric);
        paragraph(custom, R.string.web_dns_keep);
        section(body, custom, R.string.web_dns_advanced, R.id.web_dns_advanced, selected == Item.CUSTOM);
        error = ui.text("", 16, true, ui.ink);
        error.setVisibility(View.GONE);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE);
        ui.add(body, error);
        select(selected);
        var config = host.getResources().getConfiguration();
        boolean stack = config.fontScale >= 1.5f && config.screenHeightDp > 440;
        var footer = stack ? ui.column() : ui.row();
        footer.setBackgroundColor(ui.panel);
        footer.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
        save = ui.button(R.string.sharing_save, true);
        save.setId(R.id.web_dns_save);
        if (ui.zorro) {
            save.setBackground(ui.shape(ui.ink, ui.outline, 6));
            save.setTextColor(ui.panel);
        }
        cancel = ui.button(R.string.transfer_cancel, false);
        if (stack) {
            ui.add(footer, save);
            ui.gap(footer, 8);
            ui.add(footer, cancel);
        } else {
            footer.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1));
            footer.addView(new View(host), new LinearLayout.LayoutParams(ui.dp(12), 1));
            footer.addView(save, new LinearLayout.LayoutParams(0, -2, 1));
        }
        ui.add(frame, footer);
        cancel.setOnClickListener(v -> dialog.dismiss());
        save.setOnClickListener(v -> commit());
        frame.setFocusableInTouchMode(true);
        frame.requestFocus();
        dialog.setContentView(frame);
        var window = dialog.getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        window.setLayout(Math.min(host.getResources().getDisplayMetrics().widthPixels, ui.dp(720)), -1);
        if (pending != null) {
            pending.owner = new java.lang.ref.WeakReference<>(this);
            lockForSave();
        }
        var lifecycle = host.getLifecycle();
        var cleanup = new androidx.lifecycle.DefaultLifecycleObserver() {
            @Override public void onResume(androidx.lifecycle.LifecycleOwner owner) { deliver(state(host)); }
            @Override public void onDestroy(androidx.lifecycle.LifecycleOwner owner) { dialog.dismiss(); }
        };
        // Keep the opener local to this dialog. A recreated Save has no original view to focus.
        var token = opener != null && opener.hasWindowFocus() ? opener.getWindowToken() : null;
        var state = state(host);
        if (scope == Scope.NYM && active != null)
            state.activeNym = new java.lang.ref.WeakReference<>(this);
        dialog.setOnDismissListener(d -> {
            if (state.activeNym.get() == this) state.activeNym.clear();
            lifecycle.removeObserver(cleanup);
            if (token != null) returnFocus(host, opener, token);
        });
        ScreenCapturePolicy.showDialog(dialog, host);
        lifecycle.addObserver(cleanup);
    }

    private static void returnFocus(AppearanceActivity host, View opener, android.os.IBinder token) {
        var manager = host.getSystemService(AccessibilityManager.class);
        var lifecycle = host.getLifecycle();
        if (manager == null || !manager.isTouchExplorationEnabled() || !opener.isAttachedToWindow()
                || !lifecycle.getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return;

        // Dismiss can precede window focus transfer. Wait only for this transition, then let
        // the original window finish its own focus handling before requesting TalkBack focus.
        class Restore implements Runnable, androidx.lifecycle.DefaultLifecycleObserver,
                android.view.ViewTreeObserver.OnWindowFocusChangeListener, View.OnAttachStateChangeListener {
            final android.view.ViewTreeObserver tree = opener.getViewTreeObserver();
            final Runnable expire = this::cancel;
            boolean cancelled;

            void start() {
                lifecycle.addObserver(this);
                opener.addOnAttachStateChangeListener(this);
                opener.postDelayed(expire, 350);
                tree.addOnWindowFocusChangeListener(this);
                if (opener.hasWindowFocus()) opener.postOnAnimation(this);
            }

            @Override public void onWindowFocusChanged(boolean focused) {
                if (!focused) { cancel(); return; }
                opener.postOnAnimation(this);
            }

            @Override public void run() {
                if (cancelled) return;
                cancel();
                if (host.isFinishing() || host.isDestroyed() || host.isChangingConfigurations()
                        || !lifecycle.getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
                        || !opener.isAttachedToWindow() || opener.getWindowToken() != token
                        || !opener.hasWindowFocus() || !opener.isEnabled() || !opener.isShown()
                        || !opener.isImportantForAccessibility() || !opener.getGlobalVisibleRect(new android.graphics.Rect())
                        || !manager.isEnabled() || !manager.isTouchExplorationEnabled()) return;
                opener.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            }

            @Override public void onPause(androidx.lifecycle.LifecycleOwner owner) { cancel(); }
            @Override public void onViewAttachedToWindow(View view) { }
            @Override public void onViewDetachedFromWindow(View view) { cancel(); }

            void cancel() {
                cancelled = true;
                opener.removeCallbacks(this);
                opener.removeCallbacks(expire);
                if (tree.isAlive()) tree.removeOnWindowFocusChangeListener(this);
                opener.removeOnAttachStateChangeListener(this);
                lifecycle.removeObserver(this);
            }
        }
        new Restore().start();
    }

    private TextView paragraph(LinearLayout parent, int text) {
        var note = ui.text(ui.str(text), 15, false, ui.muted);
        note.setPadding(0, ui.dp(8), 0, ui.dp(12));
        ui.add(parent, note);
        return note;
    }

    private LinearLayout panel() {
        var panel = ui.column();
        ui.surface(panel, ui.panel);
        panel.setPadding(ui.dp(14), ui.dp(4), ui.dp(14), ui.dp(8));
        return panel;
    }

    private void section(LinearLayout body, LinearLayout content, int label, int id, boolean open) {
        var trigger = ui.button(label, false);
        trigger.setId(id);
        trigger.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        trigger.setBackgroundResource(android.R.drawable.list_selector_background);
        trigger.setPadding(0, ui.dp(12), 0, ui.dp(12));
        Runnable refresh = () -> {
            boolean shown = content.getVisibility() == View.VISIBLE;
            trigger.setText((shown ? "▾  " : "▸  ") + ui.str(label));
            trigger.setContentDescription(ui.str(label));
            trigger.setStateDescription(ui.str(shown ? R.string.web_dns_expanded : R.string.web_dns_collapsed));
        };
        content.setVisibility(open ? View.VISIBLE : View.GONE);
        refresh.run();
        trigger.setOnClickListener(v -> {
            content.setVisibility(content.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            refresh.run();
            if (content.getVisibility() == View.VISIBLE)
                scroll.post(() -> scroll.smoothScrollTo(0, trigger.getTop()));
        });
        ui.add(body, trigger);
        ui.add(body, content);
    }

    private void option(LinearLayout panel, Item item, int description) {
        if (panel.getChildCount() != 0) ui.divider(panel);
        var row = ui.row();
        row.setGravity(Gravity.TOP);
        row.setMinimumHeight(ui.dp(48));
        row.setPadding(0, ui.dp(10), 0, ui.dp(10));
        var radio = new RadioButton(host);
        options.put(item, radio);
        radio.setButtonTintList(ColorStateList.valueOf(ui.primary));
        radio.setClickable(false);
        radio.setFocusable(false);
        radio.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(radio, new LinearLayout.LayoutParams(ui.dp(40), -2));
        var labels = ui.column();
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        Status status = item == Item.CUSTOM ? Status.READY : editor.status(item, "", "");
        boolean enabled = editor.allowed(status);
        ui.add(labels, ui.text(ui.str(title(item)), 17, true, enabled ? ui.ink : ui.muted));
        if (description != 0) ui.add(labels, ui.text(ui.str(description), 15, false, ui.muted));
        if (status != Status.READY) ui.add(labels, ui.text(ui.str(reason(status)), 14, true, ui.muted));
        row.setBackgroundResource(android.R.drawable.list_selector_background);
        row.setOnClickListener(v -> select(item));
        row.setFocusable(true);
        row.setEnabled(enabled);
        radio.setEnabled(enabled);
        androidx.core.view.ViewCompat.setScreenReaderFocusable(row, true);
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(view, info);
                info.setClassName(RadioButton.class.getName());
                info.setCheckable(true);
                info.setChecked(radio.isChecked());
            }
        });
        ui.add(panel, row);
    }

    private record Input(TextView caption, EditText field, TextView remedy) {}

    private Input field(LinearLayout panel, int label, int id, String value) {
        var caption = ui.text(ui.str(label), 16, true, ui.ink);
        caption.setLabelFor(id);
        ui.add(panel, caption);
        var field = new EditText(host);
        field.setId(id);
        field.setSaveEnabled(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setTextDirection(View.TEXT_DIRECTION_LTR);
        field.setTextSize(16);
        field.setTextColor(ui.ink);
        field.setMaxLines(5);
        field.setText(value);
        field.setMinimumHeight(ui.dp(48));
        field.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        field.setBackground(ui.shape(ui.background, ui.outline, ui.zorro ? 5 : 12));
        var remedy = ui.text("", 15, true, errorInk);
        remedy.setId(id == R.id.web_dns_address ? R.id.web_dns_address_error : R.id.web_dns_ip_error);
        remedy.setPadding(0, ui.dp(6), 0, 0);
        remedy.setVisibility(View.GONE);
        var input = new Input(caption, field, remedy);
        field.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(view, info);
                if (remedy.getVisibility() == View.VISIBLE) {
                    info.setContentInvalid(true);
                    info.setError(remedy.getText());
                }
            }
        });
        field.setOnClickListener(v -> select(Item.CUSTOM));
        field.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                mark(input, 0, false);
                select(Item.CUSTOM);
            }
            public void afterTextChanged(android.text.Editable s) {}
        });
        ui.add(panel, field);
        ui.add(panel, remedy);
        ui.gap(panel, 12);
        return input;
    }

    private void mark(Input input, int message, boolean announce) {
        var remedy = input.remedy();
        boolean invalid = message != 0;
        if (!invalid && remedy.getVisibility() != View.VISIBLE) return;
        input.caption().setTextColor(invalid ? errorInk : ui.ink);
        var border = ui.shape(ui.background, ui.outline, ui.zorro ? 5 : 12);
        if (invalid) border.setStroke(ui.dp(2), errorInk);
        input.field().setBackground(border);
        remedy.setAccessibilityLiveRegion(announce ? View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE
                : View.ACCESSIBILITY_LIVE_REGION_NONE);
        remedy.setVisibility(invalid ? View.VISIBLE : View.GONE);
        remedy.setText(invalid ? ui.str(message) : "");
        remedy.setContentDescription(invalid ? input.caption().getText() + ". " + remedy.getText() : null);
    }

    private void explainCustom(String address, String numeric) {
        var problems = WebDnsEditor.problems(address, numeric);
        int message = switch (problems.address()) {
            case NONE -> 0;
            case HTTPS -> R.string.web_dns_https_error;
            case HOST -> R.string.web_dns_host_error;
            case PORT -> R.string.web_dns_port_error;
            case CREDENTIALS -> R.string.web_dns_credentials_error;
            case QUERY -> R.string.web_dns_query_error;
            case FRAGMENT -> R.string.web_dns_fragment_error;
            case PATH -> R.string.web_dns_path_error;
            case PRESET -> R.string.web_dns_preset_error;
            case LENGTH -> R.string.web_dns_length_error;
        };
        error.setVisibility(View.GONE);
        var panel = (View) url.field().getParent();
        if (panel.getVisibility() != View.VISIBLE) dialog.findViewById(R.id.web_dns_advanced).performClick();
        mark(url, message, message != 0);
        mark(ip, problems.invalidIp() ? R.string.web_dns_ip_remedy : 0, message == 0);
        var first = message != 0 ? url : ip;
        // Scroll the label, original draft and remedy together. Never substitute or repeat input in an error.
        androidx.core.view.OneShotPreDrawListener.add(scroll, () -> {
            var bounds = new android.graphics.Rect();
            first.caption().getDrawingRect(bounds);
            scroll.offsetDescendantRectToMyCoords(first.caption(), bounds);
            scroll.smoothScrollTo(0, Math.max(0, bounds.top - ui.dp(8)));
        });
        scroll.postInvalidateOnAnimation();
    }

    private void select(Item item) {
        selected = item;
        if (item != Item.CUSTOM) {
            mark(url, 0, false);
            mark(ip, 0, false);
        }
        options.forEach((key, radio) -> radio.setChecked(key == item));
        error.setVisibility(View.GONE);
    }

    private void commit() {
        Item item = selected;
        String address = url.field().getText().toString();
        String numeric = ip.field().getText().toString();
        if (item == Item.INVALID) { refuse(R.string.web_dns_broken); return; }
        Status status = editor.status(item, address, numeric);
        if (item == Item.CUSTOM && status == Status.INVALID) {
            explainCustom(address, numeric);
            return;
        }
        if (!editor.allowed(status)) { refuse(reason(status)); return; }
        var state = state(host);
        if (state.pending != null || !dialog.isShowing() || host.isDestroyed() || host.isFinishing()) return;
        var pending = new Pending(this, address, numeric);
        state.pending = pending;
        lockForSave();
        new Thread(() -> pending.write(state), "Web DNS preferences").start();
    }

    private void lockForSave() {
        dialog.setCancelable(false);
        scroll.setDescendantFocusability(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        disable(scroll);
        save.setEnabled(false);
        cancel.setEnabled(false);
    }

    private void deliver(SaveState state) {
        var pending = state.pending;
        if (pending == null || pending.owner.get() != this || pending.result == null
                || !dialog.isShowing() || host.isDestroyed() || host.isFinishing()
                || !host.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return;
        state.pending = null;
        if (pending.result == Status.READY) {
            dialog.dismiss();
            saved.run();
            return;
        }
        dialog.setCancelable(true);
        scroll.setDescendantFocusability(android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
        disabled.forEach(view -> view.setEnabled(true));
        disabled.clear();
        save.setEnabled(true);
        cancel.setEnabled(true);
        refuse(reason(pending.result));
    }

    private final java.util.List<View> disabled = new java.util.ArrayList<>();

    private void disable(View view) {
        if (!view.isEnabled()) return;
        disabled.add(view);
        view.setEnabled(false);
        if (view instanceof android.view.ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++) disable(group.getChildAt(i));
    }

    private void refuse(int message) {
        error.setText(message);
        error.setVisibility(View.VISIBLE);
        scroll.post(() -> scroll.smoothScrollTo(0, error.getTop()));
    }
}
