package crypto.crab.app.purl.ui;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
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
    private final Runnable saved;
    private final EnumMap<Item,RadioButton> options = new EnumMap<>(Item.class);
    private final Dialog dialog;
    private final ScrollView scroll;
    private final Input url, ip;
    private final int errorInk;
    private final TextView error, save, cancel;
    private Item selected;

    public static TextView action(AppearanceActivity host, Scope scope,
                                  java.util.function.Supplier<String> active, Runnable saved) {
        var button = new SettingsSurfaces(host).button(R.string.web_dns_change, false);
        button.setOnClickListener(v -> show(host, scope, active.get(), saved));
        return button;
    }

    /** Tor and I2P warnings link to the global preference without implying route control. */
    public static TextView ordinaryVisitsAction(AppearanceActivity host) {
        var button = action(host, Scope.SETTINGS, () -> null, () -> {});
        button.setText(R.string.web_dns_ordinary);
        return button;
    }

    public static Dialog show(AppearanceActivity host, Scope scope, String active, Runnable saved) {
        return new WebDnsPicker(host, scope, active, saved).dialog;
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

    private WebDnsPicker(AppearanceActivity host, Scope scope, String active, Runnable saved) {
        this.host = host;
        this.saved = saved;
        ui = new SettingsSurfaces(host);
        errorInk = ui.dark ? android.graphics.Color.rgb(255, 171, 171) : android.graphics.Color.rgb(143, 12, 24);
        editor = new WebDnsEditor(host, scope);
        selected = editor.selected();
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
            ui.add(body, ui.text(active, 16, true, ui.ink));
            paragraph(body, R.string.web_dns_future);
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
        url = field(custom, R.string.web_dns_address, R.id.web_dns_address, editor.address());
        ip = field(custom, R.string.web_dns_ip, R.id.web_dns_ip, editor.ip());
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
        var lifecycle = host.getLifecycle();
        var cleanup = new androidx.lifecycle.DefaultLifecycleObserver() {
            @Override public void onDestroy(androidx.lifecycle.LifecycleOwner owner) { dialog.dismiss(); }
        };
        lifecycle.addObserver(cleanup);
        dialog.setOnDismissListener(d -> lifecycle.removeObserver(cleanup));
        ScreenCapturePolicy.showDialog(dialog, host);
    }

    private void paragraph(LinearLayout parent, int text) {
        var note = ui.text(ui.str(text), 15, false, ui.muted);
        note.setPadding(0, ui.dp(8), 0, ui.dp(12));
        ui.add(parent, note);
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
        dialog.setCancelable(false);
        scroll.setDescendantFocusability(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        disable(scroll);
        save.setEnabled(false);
        cancel.setEnabled(false);
        new Thread(() -> {
            var result = saveChoice(item, address, numeric);
            host.runOnUiThread(() -> {
                if (!dialog.isShowing() || host.isDestroyed() || host.isFinishing()) return;
                if (result == Status.READY) {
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
                refuse(reason(result));
            });
        }, "Web DNS preferences").start();
    }

    private Status saveChoice(Item item, String address, String numeric) {
        try {
            return editor.save(item, address, numeric);
        } catch (RuntimeException unavailable) {
            return Status.FAILED;
        }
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
