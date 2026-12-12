package crypto.crab.app.purl.ui.web;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static crypto.crab.app.purl.ui.web.ViewerPresentation.setVisible;

/** Attached debugger controls. The Activity retains every command and the page keeps its renderer parent. */
final class InspectorWorkspace {
    final View root;
    final Context context;
    final boolean zorro;
    final InspectorLog log;
    private String ordinaryLabel = "";
    private boolean ordinarySent;
    private final LinearLayout sheet, advanced, headingRow, logBar, controls, clock, switchRow;
    private final TextView heading, state, request, empty, switchLabel, count;
    private final CompoundButton toggle;
    private final ImageButton help, warning, dismissFormsWarning;
    private final View normalHeader, dock, stage, stateBar, pane, originalSheetHeader, handle, logActions;
    private final TextView privacyNotice;
    private final View torWarningBanner;
    private final View formsNotice;
    private final boolean i2p;
    private final View legacyCommandBar, legacyCommandDivider;
    private final int[] savedStagePadding = new int[4], savedPagePadding = new int[4];
    private boolean savedPageClip;
    private int savedStageImportance;
    private final Drawable sheetBackground, pageBackground;
    private boolean dockRequested;
    private final LinearLayout commands, commandFooter;
    private ConstraintLayout.LayoutParams savedSheet, savedStage, savedBar;
    private boolean attached, torWarningRequired, formsNoticeRequired, keepPageControlsAvailable;
    private boolean torWarningDismissed, noticesCollapsed;
    private boolean formsConsent, formsReady, formsWarningDismissed, routeHandlesFormsRecovery;
    private int events;
    private record Disclosure(Dialog dialog, int title, TextView heading, TextView message) { }

    private Disclosure disclosure;
    private Dialog pageControls;
    private PageChoice formsChoice, scriptsChoice;
    private TextView formsDetail;
    private int formsActionLabel = R.string.native_forms_enable;

    static InspectorWorkspace find(View root) {
        return root.getTag(R.id.ux_viewer_workspace) instanceof InspectorWorkspace workspace ? workspace : null;
    }

    private final WebActivity owner;

    static InspectorWorkspace install(WebActivity owner, View root, boolean i2p) {
        final var workspace = new InspectorWorkspace(owner, root, i2p);
        root.setTag(R.id.ux_viewer_workspace, workspace);
        return workspace;
    }

    private InspectorWorkspace(WebActivity owner, View root, boolean i2p) {
        this.owner = owner;
        this.root = root;
        this.i2p = i2p;
        context = root.getContext();
        zorro = ViewerPresentation.zorro(root);
        sheet = root.findViewById(R.id.viewer_details_sheet);
        advanced = root.findViewById(R.id.advanced_layout);
        normalHeader = root.findViewById(R.id.viewer_top);
        dock = root.findViewById(R.id.viewer_task_bar_wrap);
        dockRequested = dock.getVisibility() == View.VISIBLE;
        stage = root.findViewById(R.id.viewer_stage);
        stateBar = root.findViewById(R.id.viewer_state_bar);
        privacyNotice = root.findViewById(R.id.tor_privacy_notice);
        torWarningRequired = privacyNotice.getVisibility() == View.VISIBLE;
        torWarningBanner = i2p ? privacyNotice : createTorWarningBanner();
        formsNotice = root.findViewById(R.id.native_forms_notice);
        formsNoticeRequired = formsNotice.getVisibility() == View.VISIBLE;
        dismissFormsWarning = i2p ? null : createFormsWarningDismissal();
        pane = root.findViewById(R.id.viewer_page_pane);
        pageBackground = pane.getBackground();
        sheetBackground = sheet.getBackground();
        originalSheetHeader = (View)root.findViewById(R.id.viewer_details_close).getParent();
        handle = sheet.getChildAt(0);
        legacyCommandBar = root.findViewById(R.id.inspector_command_bar);
        legacyCommandDivider = root.findViewById(R.id.inspector_command_divider);

        headingRow = row();
        headingRow.setPaddingRelative(dp(16),dp(4),dp(4),dp(4));
        heading = label(R.id.debugger_heading,16,R.attr.purlPrimary,true);
        if (zorro) heading.setTypeface(Typeface.SERIF,Typeface.BOLD_ITALIC);
        heading.setText(R.string.debugger_heading);
        heading.setMinimumHeight(dp(48));
        heading.setContentDescription(context.getString(R.string.debugger_collapse));
        heading.setAccessibilityHeading(true);
        heading.setFocusable(true);
        heading.setOnClickListener(v -> root.findViewById(R.id.viewer_details_close).performClick());
        LinearLayout titleSlot = row();
        headingRow.addView(titleSlot,weight());
        titleSlot.addView(heading,new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT));
        setArrow(heading, zorro ? R.drawable.e_ic_expand_more : R.drawable.b_ic_expand_more);
        help = icon(R.drawable.debugger_help,R.string.ux_debugger_help,false);
        help.setId(R.id.ux_debugger_help_button);
        warning = icon(R.drawable.debugger_warning,R.string.debugger_warning,true);
        warning.setId(R.id.ux_viewer_workspace_privacy_info);
        headingRow.addView(help,target());
        LinearLayout.LayoutParams caution = target(); caution.setMarginStart(dp(8));
        headingRow.addView(warning,caution);
        sheet.addView(headingRow,0,full());

        // Keep dynamic request/response values and the queue in their original owner even when a dialog is showing.
        log = new InspectorLog(this);
        controls = column();
        controls.setPaddingRelative(0,0,0,dp(4));
        advanced.addView(controls,0,full());
        switchLabel = root.findViewById(R.id.enable_debug);
        switchRow = (LinearLayout) switchLabel.getParent();
        toggle = root.findViewById(R.id.enable_debug_switch);
        move(controls,switchRow,full());
        switchRow.setPadding(0,0,0,0);
        switchLabel.setTextSize(14); switchLabel.setTextColor(color(R.attr.purlText));
        switchLabel.setTypeface(Typeface.DEFAULT);
        switchLabel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        toggle.setContentDescription(context.getString(R.string.viewer_debug_pause_title));
        move(controls,root.findViewById(R.id.i2p_debugger_unavailable),full());
        View prompt = root.findViewById(R.id.debug_prompt_panel);
        move(controls,prompt,full());
        TextView message = root.findViewById(R.id.debug_prompt_message);
        message.setTextSize(14);
        state = label(R.id.ux_viewer_workspace_state,14,R.attr.purlText,true);
        controls.addView(state,full());
        empty = label(View.NO_ID,14,R.attr.purlMuted,false);
        empty.setText(R.string.ux_viewer_queue_empty);
        controls.addView(empty,full());
        request = root.findViewById(R.id.debug_paused);
        move(controls,request,full());
        request.setTextColor(color(R.attr.purlMuted)); request.setTextSize(12);
        request.setPadding(0,dp(2),0,dp(4)); request.setTextIsSelectable(true);
        clock = row();
        TextView time = root.findViewById(R.id.i2p_debugger_time);
        move(clock,time,weight());
        ImageButton timeInfo = icon(R.drawable.b_ic_info,R.string.ux_viewer_time_info,false);
        timeInfo.setOnClickListener(v -> {
            if (time.isShown()) showText(timeInfo, R.string.ux_viewer_time_info, time.getText());
        });
        clock.addView(timeInfo,target());
        controls.addView(clock,full());
        commands = row(); commands.setBaselineAligned(false);
        LinearLayout.LayoutParams commandSize = full(); commandSize.topMargin = dp(6);
        controls.addView(commands,commandSize);
        int stepIcon = zorro ? R.drawable.e_ic_step : R.drawable.b_ic_step;
        int dropIcon = zorro ? R.drawable.e_ic_close : R.drawable.b_ic_close;
        int runIcon = zorro ? R.drawable.e_ic_play : R.drawable.b_ic_play;
        addCommand(R.id.action_step,R.string.viewer_step_description,stepIcon,true);
        addCommand(R.id.action_drop,R.string.viewer_drop_description,dropIcon,false);
        addCommand(R.id.action_run,R.string.viewer_run_description,runIcon,false);
        addCommand(R.id.action_reload_command,R.string.ux_debugger_reload,
                zorro ? R.drawable.e_ic_refresh : R.drawable.b_ic_refresh,false);
        addCommand(R.id.debug_prompt_keep,R.string.ux_debugger_wait,
                zorro ? R.drawable.e_ic_wait : R.drawable.b_ic_hourglass,true);
        addCommand(R.id.debug_prompt_step,R.string.viewer_step_description,stepIcon,false);
        addCommand(R.id.debug_prompt_drop,R.string.debug_prompt_drop_description,dropIcon,false);
        addCommand(R.id.debug_prompt_run,R.string.viewer_run_description,runIcon,false);
        for (int i=0; i<advanced.getChildCount(); i++) {
            View child = advanced.getChildAt(i);
            if (child != controls) child.setVisibility(View.GONE);
        }
        setVisible(legacyCommandBar, false);
        setVisible(legacyCommandDivider, false);
        TextView hint = root.findViewById(R.id.debug_pause_hint);
        help.setOnClickListener(v -> {
            StringBuilder text = new StringBuilder(hint.getText());
            for (int i=0; i<commands.getChildCount(); i++) {
                View action = commands.getChildAt(i);
                if (action.getVisibility() == View.VISIBLE) text.append("\n\n").append(action.getContentDescription());
            }
            showText(help,R.string.ux_debugger_help,text);
        });
        warning.setOnClickListener(v -> showText(warning, R.string.debugger_warning,
                privacyNotice.getContentDescription()));
        commandFooter = column();
        commandFooter.setVisibility(View.GONE);
        sheet.addView(commandFooter, full());
        logBar = row(); logBar.setId(R.id.debugger_log_bar);
        logBar.setMinimumHeight(dp(60)); logBar.setFocusable(true);
        logBar.setPaddingRelative(dp(16),0,dp(16),0);
        logBar.setBackground(clickFace(zorro ? color(R.attr.purlTonal) : color(R.attr.purlSurface),0,0));
        TextView logTitle = label(View.NO_ID,14,R.attr.purlText,true);
        logTitle.setText(R.string.debugger_log); logBar.addView(logTitle,weight());
        count = label(R.id.debugger_log_count,14,R.attr.purlMuted,false);
        setArrow(count,zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s);
        logBar.addView(count, offersConsoleShortcut()
                ? new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT) : weight());
        logBar.setOnClickListener(v -> log.open(log.selected()));
        logActions = offersConsoleShortcut() ? pairedLogActions() : logBar;
        sheet.addView(logActions,full());
        render();
    }

    boolean offersConsoleShortcut() { return !i2p; }

    private View pairedLogActions() {
        final var actions = row();
        actions.setGravity(Gravity.TOP);
        actions.setBaselineAligned(false);
        // Keep the separator out of height measurement so only the two labels size the row.
        final var divider = new GradientDrawable();
        divider.setColor(lineColor());
        divider.setSize(dp(1), dp(1));
        actions.setDividerDrawable(divider);
        actions.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);

        final var console = label(R.id.debugger_console_shortcut, 14, R.attr.purlPrimary, true);
        console.setText(R.string.ux_viewer_console_view);
        console.setMinimumHeight(dp(60));
        console.setMinWidth(dp(48));
        console.setFocusable(true);
        final boolean largeText = context.getResources().getConfiguration().fontScale >= 1.5f;
        console.setPaddingRelative(dp(12), dp(6), dp(largeText ? 6 : 12), dp(6));
        console.setBackground(clickFace(zorro ? color(R.attr.purlTonal) : color(R.attr.purlSurface), 0, 0));
        setArrow(console, zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s);
        if (largeText) console.setCompoundDrawablePadding(dp(2));
        console.setOnClickListener(log::openConsole);

        logBar.setMinimumWidth(dp(48));
        logBar.setPaddingRelative(dp(12), dp(6), dp(12), dp(6));
        logBar.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        count.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        describeAction(logBar);
        describeAction(console);
        console.setAccessibilityTraversalAfter(R.id.debugger_log_bar);

        actions.addView(logBar, new LinearLayout.LayoutParams(0, MATCH_PARENT, 55));
        actions.addView(console, new LinearLayout.LayoutParams(0, MATCH_PARENT, 45));
        return actions;
    }

    private static void describeAction(View view) {
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
    }

    private void addCommand(int id,int description,int icon,boolean primary) {
        MaterialButton button = root.findViewById(id);
        if (button == null) {
            // Zorro previously shared its ordinary actions with the reminder. The Activity
            // binds the compact reminder to its original named-pause callbacks.
            button = new MaterialButton(context);
            button.setId(id);
        }
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0,dp(48),1);
        if (id != R.id.action_step && id != R.id.debug_prompt_keep) size.setMarginStart(dp(8));
        move(commands,button,size);
        button.setCompoundDrawablesRelative(null,null,null,null);
        button.setIconResource(icon);
        button.setText(""); button.setContentDescription(context.getText(description));
        button.setTooltipText(context.getText(description)); button.setMinWidth(0); button.setMinHeight(0);
        button.setInsetTop(0); button.setInsetBottom(0); button.setIconPadding(0); button.setIconSize(dp(24));
        button.setGravity(Gravity.CENTER); button.setPaddingRelative(0,0,0,0);
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setCornerRadius(dp(zorro ? 4 : 24));
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? color(R.attr.purlPrimary) : panelColor()));
        button.setIconTint(ColorStateList.valueOf(color(primary ? R.attr.purlOnPrimary : R.attr.purlText)));
        button.setStrokeWidth(primary ? 0 : dp(1)); button.setStrokeColor(ColorStateList.valueOf(lineColor()));
    }

    void showPaused(String label, boolean sent) {
        ordinaryLabel = label;
        ordinarySent = sent;
        render();
    }

    private boolean isOpen() {
        return sheet.getVisibility() == View.VISIBLE && advanced.getVisibility() == View.VISIBLE;
    }

    void render() {
        boolean open = isOpen();
        if (!open) log.workspaceHidden();
        setVisible(headingRow,open); setVisible(logActions,open);
        setVisible(originalSheetHeader,!open); setVisible(handle,!open);
        boolean asking = ViewerPresentation.inlinePromptShown(root);
        placeCommands(open && (asking || showingI2pPreparation()));
        setVisible(switchRow,!asking);
        setText(switchLabel,context.getText(toggle.isChecked() ? R.string.debugger_enabled : R.string.debugger_disabled));
        String exact = ordinaryLabel;
        setVisible(empty,!asking && exact.isEmpty());
        setVisible(state,!asking && !exact.isEmpty());
        setText(state,context.getText(ordinarySent ? R.string.debugger_sent : R.string.debugger_pending));
        if (!exact.isEmpty() && !exact.contentEquals(request.getText())) ViewerUrlBreaks.show(request,exact,ViewerUrlBreaks.Kind.URL,true);
        setVisible(request,!asking && !exact.isEmpty());
        setVisible(clock,root.findViewById(R.id.i2p_debugger_time).getVisibility()==View.VISIBLE);
        for (int i=0; i<commands.getChildCount(); i++) setVisible(commands.getChildAt(i),asking == (i>=4));
        ViewerPresentation.commandState(root.findViewById(R.id.action_reload_command),root.findViewById(R.id.action_reload).isEnabled());
        setVisible(warning, warningRequired() && !TextUtils.isEmpty(privacyNotice.getContentDescription()));
        // arrange() snapshots the original dock before an attached panel acquires its space.
        if (open && attached) {
            setVisible(dock, false);
            syncPrivacyLead();
        }
        log.refresh();
    }

    private void placeCommands(boolean pinned) {
        LinearLayout parent = pinned ? commandFooter : controls;
        if (commands.getParent() != parent) {
            LinearLayout.LayoutParams size = full();
            size.topMargin = dp(6);
            size.bottomMargin = pinned ? dp(4) : 0;
            move(parent, commands, size);
        }
        setVisible(commandFooter, pinned);
        if (pinned) {
            View scrollContent = (View) advanced.getParent();
            int start = scrollContent.getPaddingStart() + advanced.getPaddingStart() + controls.getPaddingStart();
            int end = scrollContent.getPaddingEnd() + advanced.getPaddingEnd() + controls.getPaddingEnd();
            if (commandFooter.getPaddingStart() != start || commandFooter.getPaddingEnd() != end)
                commandFooter.setPaddingRelative(start, 0, end, 0);
        }
    }

    private static void setText(TextView view,CharSequence text) {
        if (!TextUtils.equals(view.getText(),text)) view.setText(text);
    }

    void eventCount(int number) {
        events = number;
        String full = context.getResources().getQuantityString(R.plurals.debugger_events,events,events);
        count.setText(offersConsoleShortcut() || context.getResources().getConfiguration().fontScale >= 1.5f
                ? String.valueOf(events) : full);
        logBar.setContentDescription(context.getString(R.string.debugger_log)+", "+full);
    }

    boolean warningRequired() {
        return i2p ? privacyNotice.getVisibility() == View.VISIBLE : torWarningRequired;
    }

    void setFormsNoticeRequired(boolean required, boolean consent, boolean ready, int actionLabel,
                                boolean routeHandlesRecovery) {
        formsNoticeRequired = required;
        formsConsent = consent;
        formsReady = ready;
        routeHandlesFormsRecovery = routeHandlesRecovery;
        formsActionLabel = actionLabel;
        setVisible(root.findViewById(R.id.viewer_forms_full), required && consent);
        syncPageControls();
    }

    boolean formsWarningDismissed() {
        return formsWarningDismissed;
    }

    void restoreFormsWarningDismissal(boolean dismissed) {
        formsWarningDismissed = dismissed;
        syncPageControls();
    }

    boolean offersPageControls() {
        return formsNoticeRequired && (hasVisiblePage() && (attached || keepPageControlsAvailable || noticesCollapsed)
                || formsReady && formsWarningDismissed);
    }

    void setNoticesCollapsed(boolean collapsed) {
        if (noticesCollapsed == collapsed) return;
        noticesCollapsed = collapsed;
        syncPageControls();
    }

    private boolean hasVisiblePage() {
        // A route Retry can retire the WebView and give the replacement the same ID.
        View current = pane.findViewById(R.id.activity_web_view);
        return current != null && current.getVisibility() == View.VISIBLE;
    }

    boolean showingI2pPreparation() {
        return i2p && isOpen() && !hasVisiblePage();
    }

    private void syncPageControls() {
        boolean available = offersPageControls();
        final boolean dismissed = formsReady && formsWarningDismissed;
        // The Tor route panel already describes the blocked connection and owns Retry.
        // Keep a standing limitations warning when forwarding is ready and the user kept it.
        final boolean showNotice = !routeHandlesFormsRecovery || formsReady;
        setVisible(formsNotice, showNotice && formsNoticeRequired && (!available || formsConsent) && !dismissed);
        setVisible(dismissFormsWarning, formsNoticeRequired && formsReady && !formsWarningDismissed);
        setVisible(root.findViewById(R.id.native_forms_actions), !available);
        var strip = PrivateViewerStatusStrip.find(root);
        // A visit can keep Page controls after Inspect closes. Only the open Inspector
        // uses the compact band. Return to the approved horizontal row on the page.
        if (strip != null) strip.setCompact(attached && hasVisiblePage(), available);
        if (pageControls == null) return;
        if (!available) {
            pageControls.dismiss();
            return;
        }
        setText(formsChoice.label(), context.getText(formsActionLabel));
        setVisible(formsChoice.summary(), formsActionLabel != R.string.native_forms_disable);
        formsChoice.target().setEnabled(root.findViewById(R.id.native_forms_enable).isEnabled());
        scriptsChoice.target().setEnabled(root.findViewById(R.id.native_forms_javascript).isEnabled());
        final TextView status = root.findViewById(R.id.native_forms_status);
        final CharSequence detail = status.getText();
        setVisible(formsDetail, !TextUtils.equals(context.getText(R.string.forms_choice_intro), detail));
        setText(formsDetail, formsConsent && !formsReady ? TextUtils.concat(detail, "\n\n",
                context.getText(R.string.native_forms_fact_inspection), " ",
                context.getText(R.string.native_forms_fact_rules)) : detail);
    }

    void showPageControls(View opener) {
        if (!offersPageControls() || pageControls != null) return;
        log.cancelFocusReturn();
        final Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        final int accent = pageControlColor(R.color.b_primary, R.color.e_primary);
        final int outline = pageControlColor(R.color.b_outline_variant, R.color.e_outline);

        final LinearLayout body = column();
        body.setPadding(dp(16), dp(16), dp(16), dp(16));
        body.setBackground(shape(pageControlColor(R.color.b_surface, R.color.e_surface_alt), zorro ? 0 : 22, outline));
        final TextView title = new TextView(context);
        title.setText(R.string.debugger_page_controls);
        title.setTextAppearance(zorro ? R.style.E_Purl_Text_Section : R.style.B_Text_TitleSmall);
        title.setTextColor(accent);
        if (zorro) title.setTypeface(title.getTypeface(), Typeface.BOLD_ITALIC);
        title.setAccessibilityHeading(true);
        body.addView(title, pageControlBlock(10));

        final ScrollView scroll = new ScrollView(context);
        scroll.setClipToPadding(false);
        final LinearLayout choices = column();
        scroll.addView(choices, new ScrollView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        body.addView(scroll, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1));
        formsChoice = pageChoice(dialog, R.id.native_forms_enable,
                zorro ? R.drawable.e_ic_file : R.drawable.b_ic_file, R.string.forms_section_description, accent);
        choices.addView(formsChoice.target(), pageControlBlock(8));
        formsDetail = new TextView(context);
        formsDetail.setId(R.id.viewer_forms_full);
        formsDetail.setTextAppearance(zorro ? R.style.E_Purl_Text_Body : R.style.B_Text_Body);
        formsDetail.setTextColor(pageControlColor(R.color.b_on_warn_container, R.color.e_ink));
        formsDetail.setBackground(shape(pageControlColor(R.color.b_warn_container, R.color.e_surface),
                zorro ? 3 : 12, zorro ? context.getColor(R.color.e_outline_soft) : 0));
        formsDetail.setPadding(dp(12), dp(10), dp(12), dp(10));
        choices.addView(formsDetail, pageControlBlock(10));
        scriptsChoice = pageChoice(dialog, R.id.native_forms_javascript,
                zorro ? R.drawable.e_ic_code : R.drawable.b_ic_code, R.string.scripts_section_description, accent);
        scriptsChoice.label().setText(R.string.native_forms_javascript);
        choices.addView(scriptsChoice.target(), full());

        final View rule = new View(context);
        rule.setBackgroundColor(pageControlColor(R.color.b_outline_variant, R.color.e_outline_soft));
        final var ruleBounds = new LinearLayout.LayoutParams(MATCH_PARENT, dp(1));
        ruleBounds.topMargin = dp(10);
        ruleBounds.bottomMargin = dp(10);
        body.addView(rule, ruleBounds);
        final MaterialButton close = new MaterialButton(context);
        close.setId(R.id.debugger_dialog_close);
        close.setText(R.string.close);
        close.setAllCaps(false);
        close.setTextSize(15);
        close.setTextColor(accent);
        close.setMinHeight(dp(48));
        close.setMinimumHeight(dp(48));
        close.setInsetTop(0);
        close.setInsetBottom(0);
        close.setCornerRadius(dp(zorro ? 3 : 24));
        close.setBackgroundTintList(ColorStateList.valueOf(pageControlColor(R.color.b_primary_soft, R.color.e_signal)));
        close.setStrokeWidth(dp(1));
        close.setStrokeColor(ColorStateList.valueOf(zorro ? outline : accent));
        close.setOnClickListener(v -> dialog.dismiss());
        body.addView(close, full());

        dialog.setContentView(body);
        dialog.setOnDismissListener(d -> {
            if (pageControls != dialog) return;
            pageControls = null;
            formsChoice = null;
            scriptsChoice = null;
            formsDetail = null;
            if (opener.isShown()) opener.requestFocus();
        });
        pageControls = dialog;
        syncPageControls();
        final int width = Math.min(dp(600), root.getWidth() - root.getPaddingLeft() - root.getPaddingRight());
        final int available = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom();
        final int measuredWidth = Math.max(1, width);
        body.measure(View.MeasureSpec.makeMeasureSpec(measuredWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        final int maxHeight = Math.round(available * .88f);
        final int fixedHeight = body.getMeasuredHeight() - scroll.getMeasuredHeight();
        final int height = Math.min(body.getMeasuredHeight(),
                Math.min(available, Math.max(maxHeight, fixedHeight + dp(48))));
        dialog.setTitle(R.string.debugger_page_controls);
        dialog.setCanceledOnTouchOutside(true);
        final var window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        window.setLayout(measuredWidth, Math.max(1, height));
        ScreenCapturePolicy.showDialog(dialog, context);
    }

    private record PageChoice(LinearLayout target, TextView label, TextView summary) { }

    private PageChoice pageChoice(Dialog dialog, int actionId, int icon, int summaryId, int accent) {
        final View action = root.findViewById(actionId);
        final LinearLayout target = row();
        target.setMinimumHeight(dp(54));
        target.setPaddingRelative(dp(10), dp(8), dp(10), dp(8));
        target.setBackground(clickFace(pageControlColor(R.color.b_surface, R.color.e_surface),
                zorro ? 3 : 14, pageControlColor(R.color.b_outline_variant, R.color.e_outline_soft)));
        target.setFocusable(true);
        target.setScreenReaderFocusable(true);
        target.setOnClickListener(v -> {
            if (pageControls != dialog || !offersPageControls() || !action.isEnabled()) return;
            dialog.dismiss();
            action.performClick();
        });
        ViewCompat.setAccessibilityDelegate(target, new AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(view, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });

        final ImageView badge = pageControlIcon(icon, accent);
        badge.setPadding(dp(8), dp(8), dp(8), dp(8));
        badge.setBackground(shape(pageControlColor(R.color.b_primary_soft, R.color.e_signal),
                zorro ? 3 : 18, zorro ? context.getColor(R.color.e_outline_soft) : 0));
        target.addView(badge, new LinearLayout.LayoutParams(dp(36), dp(36)));
        final LinearLayout copy = column();
        final var center = weight();
        center.setMarginStart(dp(12));
        center.setMarginEnd(dp(8));
        target.addView(copy, center);
        final TextView title = new TextView(context);
        title.setTextAppearance(zorro ? R.style.E_Purl_Text_Body : R.style.B_Text_Body);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        copy.addView(title, full());
        final TextView summary = new TextView(context);
        summary.setText(summaryId);
        summary.setTextAppearance(zorro ? R.style.E_Purl_Text_Small : R.style.B_Text_Secondary);
        copy.addView(summary, full());
        target.addView(pageControlIcon(zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s, accent),
                new LinearLayout.LayoutParams(dp(20), dp(20)));
        return new PageChoice(target, title, summary);
    }

    private ImageView pageControlIcon(int icon, int accent) {
        final ImageView image = new ImageView(context);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        image.setImageResource(icon);
        image.setColorFilter(accent);
        return image;
    }

    private int pageControlColor(int clear, int comic) {
        return context.getColor(zorro ? comic : clear);
    }

    private LinearLayout.LayoutParams pageControlBlock(int gap) {
        final var params = full();
        params.bottomMargin = dp(gap);
        return params;
    }

    void setTorWarningRequired(boolean required) {
        torWarningRequired = required;
        render();
        syncPrivacyLead();
    }

    boolean torWarningDismissed() {
        return torWarningDismissed;
    }

    void restoreTorWarningDismissal(boolean dismissed) {
        torWarningDismissed = dismissed;
        syncPrivacyLead();
    }

    private View createTorWarningBanner() {
        ViewGroup parent = (ViewGroup) privacyNotice.getParent();
        int index = parent.indexOfChild(privacyNotice);
        ViewGroup.LayoutParams originalSize = privacyNotice.getLayoutParams();
        int start = privacyNotice.getPaddingStart();
        int top = privacyNotice.getPaddingTop();
        int end = privacyNotice.getPaddingEnd();
        int bottom = privacyNotice.getPaddingBottom();
        Drawable warningFace = privacyNotice.getBackground();
        parent.removeView(privacyNotice);

        LinearLayout banner = new LinearLayout(context);
        banner.setId(R.id.tor_privacy_banner);
        banner.setBaselineAligned(false);
        banner.setBackground(warningFace);
        banner.setPaddingRelative(0, 0, dp(4), 0);
        banner.setVisibility(privacyNotice.getVisibility());
        privacyNotice.setBackground(null);
        privacyNotice.setPaddingRelative(start, top, end, bottom);
        banner.addView(privacyNotice, weight());

        ImageButton hide = warningDismissButton(R.id.tor_privacy_dismiss_button,
                R.string.tor_privacy_dismiss, privacyNotice.getCurrentTextColor());
        hide.setOnClickListener(v -> {
            if (!torWarningRequired || torWarningDismissed || !banner.isShown()) return;
            torWarningDismissed = true;
            syncPrivacyLead();
            root.findViewById(R.id.viewer_network_details_toggle).requestFocus();
        });
        LinearLayout.LayoutParams hideSize = target();
        hideSize.gravity = Gravity.TOP;
        banner.addView(hide, hideSize);
        parent.addView(banner, index, originalSize);
        return banner;
    }

    private ImageButton createFormsWarningDismissal() {
        final TextView status = root.findViewById(R.id.native_forms_status);
        final LinearLayout parent = (LinearLayout) status.getParent();
        final int index = parent.indexOfChild(status);
        final var size = status.getLayoutParams();
        parent.removeView(status);
        final LinearLayout lead = row();
        lead.setBaselineAligned(false);
        lead.addView(status, weight());
        final ImageButton hide = warningDismissButton(R.id.native_forms_dismiss, R.string.native_forms_dismiss_warning,
                status.getCurrentTextColor());
        hide.setVisibility(View.GONE);
        hide.setOnClickListener(v -> {
            if (!formsNoticeRequired || !formsReady || formsWarningDismissed || !hide.isShown()) return;
            final boolean restoreKeyboardFocus = hide.isFocused();
            formsWarningDismissed = true;
            syncPageControls();
            // The accessibility service owns its cursor. Restore keyboard focus only if the
            // dismissed button held it and the framework has not moved it to another control.
            if (restoreKeyboardFocus) root.post(() -> {
                final View focused = root.findFocus();
                if (focused != null && focused != root && focused != hide) return;
                final View scripts = root.findViewById(R.id.private_viewer_scripts_status);
                final View next = scripts != null && scripts.isShown() ? scripts
                        : root.findViewById(R.id.viewer_network_details_toggle);
                if (next.isShown() && next.hasWindowFocus()) next.requestFocus();
            });
        });
        final var hideSize = target();
        hideSize.gravity = Gravity.TOP;
        lead.addView(hide, hideSize);
        parent.addView(lead, index, size);
        return hide;
    }

    private ImageButton warningDismissButton(int id, int label, int tint) {
        final ImageButton button = icon(zorro ? R.drawable.e_ic_close : R.drawable.b_ic_close, label, false);
        button.setId(id);
        button.setBackground(clickFace(Color.TRANSPARENT, zorro ? 4 : 24, 0));
        button.setImageTintList(ColorStateList.valueOf(tint));
        final int inset = dp(15);
        button.setPadding(inset, inset, inset, inset);
        return button;
    }

    private void syncPrivacyLead() {
        // The approved ! disclosure may replace the standing Tor sentence in the
        // compact pane. Keep newer I2P warnings and every other notice/action visible.
        if (i2p) return;
        final boolean canDisclose = attached && warning.getVisibility() == View.VISIBLE && hasVisiblePage();
        final boolean showBanner = torWarningRequired && !torWarningDismissed && !canDisclose;
        setVisible(privacyNotice, showBanner);
        setVisible(torWarningBanner, showBanner);
    }

    private static void snapshotPadding(View view, int[] into) {
        into[0] = view.getPaddingLeft();
        into[1] = view.getPaddingTop();
        into[2] = view.getPaddingRight();
        into[3] = view.getPaddingBottom();
    }

    private static void restorePadding(View view, int[] saved) {
        view.setPadding(saved[0], saved[1], saved[2], saved[3]);
    }

    void setDockRequested(boolean visible) {
        dockRequested = visible;
        setVisible(dock, dockRequested && !attached);
    }

    void keepPageControls() {
        keepPageControlsAvailable = true;
    }

    boolean arrange() {
        boolean open = isOpen();
        // After closing Inspect, keep the same form entry point on a loaded online page.
        if (open && !i2p) keepPageControls();
        if (open != attached) {
            ConstraintLayout.LayoutParams panel = (ConstraintLayout.LayoutParams) sheet.getLayoutParams();
            ConstraintLayout.LayoutParams page = (ConstraintLayout.LayoutParams) stage.getLayoutParams();
            ConstraintLayout.LayoutParams bar = (ConstraintLayout.LayoutParams) stateBar.getLayoutParams();
            attached = open;
            if (open) {
                snapshotPadding(stage, savedStagePadding);
                snapshotPadding(pane, savedPagePadding);
                savedPageClip = pane.getClipToOutline();
                savedStageImportance = stage.getImportantForAccessibility();
                savedSheet = new ConstraintLayout.LayoutParams(panel);
                savedStage = new ConstraintLayout.LayoutParams(page);
                savedBar = new ConstraintLayout.LayoutParams(bar);
                ConstraintLayout.LayoutParams attachedPanel = new ConstraintLayout.LayoutParams(0,WRAP_CONTENT);
                attachedPanel.startToStart = attachedPanel.endToEnd = attachedPanel.bottomToBottom = 0;
                sheet.setLayoutParams(attachedPanel);
                bar.bottomToTop = R.id.viewer_details_sheet; stateBar.setLayoutParams(bar);
                page.endToStart = -1; page.endToEnd = 0;
                stage.setLayoutParams(page);
                sheet.setBackgroundColor(panelColor());
                sheet.setAccessibilityPaneTitle(context.getText(R.string.debugger_heading));
                pane.setBackground(shape(Color.TRANSPARENT,zorro ? 2 : 10,lineColor()));
                pane.setPadding(dp(1),dp(1),dp(1),dp(1));
                pane.setClipToOutline(true);
                if (stage.getTag(R.id.viewer_details_sheet) instanceof Integer importance) stage.setImportantForAccessibility(importance);
                eventCount(events);
            } else {
                dismissDialogs();
                sheet.setLayoutParams(savedSheet); stage.setLayoutParams(savedStage); stateBar.setLayoutParams(savedBar);
                sheet.setBackground(sheetBackground); sheet.setAccessibilityPaneTitle(context.getText(R.string.viewer_network_details));
                pane.setBackground(pageBackground);
                restorePadding(pane, savedPagePadding);
                pane.setClipToOutline(savedPageClip);
                restorePadding(stage, savedStagePadding);
                stage.setImportantForAccessibility(savedStageImportance);
                setVisible(dock, dockRequested);
                syncPrivacyLead();
                if (root.findViewById(R.id.advanced).isShown()) root.findViewById(R.id.advanced).requestFocus();
            }
        }
        if (open) {
            int h = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom();
            if (h<=0) h = dp(context.getResources().getConfiguration().screenHeightDp);
            int available = Math.max(dp(48), h - normalHeader.getHeight() - stateBar.getHeight());
            final boolean preparingI2p = showingI2pPreparation();
            if (preparingI2p) restorePadding(stage, savedStagePadding);
            else stage.setPadding(dp(7), dp(6), dp(7), dp(6));
            placeCommands(preparingI2p || ViewerPresentation.inlinePromptShown(root));
            final int stageSpace = preparingI2p ? preparationSpace(available) : Math.min(dp(170), available / 3);
            final int preparationLimit = preparingI2p ? available - Math.min(dp(48), available / 2) : 0;
            ((ViewerInspectorSheet)sheet).setInspectorLimit(
                    Math.max(dp(152), available - stageSpace), preparationLimit);
            int gutter = Math.max(0,(root.getWidth()-dp(600))/2);
            if (controls.getPaddingStart()!=gutter) controls.setPaddingRelative(gutter,0,gutter,dp(4));
            setVisible(dock, false);
            syncPrivacyLead();
        } else ((ViewerInspectorSheet)sheet).setInspectorLimit(0, 0);
        syncPageControls();
        return open;
    }

    private int preparationSpace(int available) {
        final View options = root.findViewById(R.id.i2p_connection_options);
        if (options == null || !options.isShown() || options.getHeight() == 0) return available / 2;
        final ShareScrollView notices = root.findViewById(R.id.viewer_notices);
        final Rect bounds = new Rect();
        options.getDrawingRect(bounds);
        notices.offsetDescendantRectToMyCoords(options, bounds);
        final int cardActions = bounds.bottom + stage.getPaddingTop() + stage.getPaddingBottom() + dp(12);
        // Prefer leaving the connection actions together. The sheet can reserve the additional space
        // its measured switch needs, with the remaining preparation actions reachable by scrolling.
        final int preferredInspector = Math.min(dp(224), available / 2);
        return Math.min(cardActions, available - preferredInspector);
    }

    void dismissDialogs() {
        log.close();
        if (disclosure != null) disclosure.dialog().dismiss();
        if (pageControls != null) pageControls.dismiss();
    }

    void closeTimeDisclosure() {
        if (disclosure != null && disclosure.title() == R.string.ux_viewer_time_info) {
            disclosure.dialog().dismiss();
        }
    }

    TextView updateTimeDisclosure(CharSequence text) {
        final var current = disclosure;
        if (current == null || current.title() != R.string.ux_viewer_time_info || !current.dialog().isShowing()) return null;
        final TextView message = current.message();
        if (!TextUtils.equals(message.getText(), text)) {
            message.setText(text);
            final var window = current.dialog().getWindow();
            final int width = window.getAttributes().width;
            final int height = disclosureHeight(current, width);
            if (height != window.getAttributes().height) window.setLayout(width, height);
        }
        return message;
    }

    void showText(View opener,int title,CharSequence text) {
        if (TextUtils.isEmpty(text)) return;
        log.cancelFocusReturn();
        if (disclosure != null) disclosure.dialog().dismiss();
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout body = dialogColumn(title);
        ScrollView scroll = new ScrollView(context);
        TextView message = label(android.R.id.message,14,R.attr.purlText,false);
        message.setText(text); message.setTextIsSelectable(true);
        if (opener == warning) {
            var content = column();
            content.addView(message, full());
            content.addView(crypto.crab.app.purl.ui.WebDnsPicker.ordinaryVisitsAction(owner), full());
            scroll.addView(content);
        } else scroll.addView(message);
        body.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        closeFooter(body,dialog);
        dialog.setContentView(body);
        final var opened = new Disclosure(dialog, title, (TextView) body.getChildAt(0), message);
        dialog.setOnDismissListener(d -> {
            if (disclosure != opened) return;
            disclosure = null;
            if (opener.isShown()) opener.requestFocus();
        });
        disclosure = opened;
        final int width = dialogWidth();
        showDialog(dialog, title, width, disclosureHeight(opened, width));
    }

    private int disclosureHeight(Disclosure current, int width) {
        final int textWidth = View.MeasureSpec.makeMeasureSpec(width - dp(32), View.MeasureSpec.EXACTLY);
        View content = current.title() == R.string.debugger_warning
                ? (View) current.message().getParent() : current.message();
        content.measure(textWidth, View.MeasureSpec.UNSPECIFIED);
        current.heading().measure(textWidth, View.MeasureSpec.UNSPECIFIED);
        return fitDialogHeight(content.getMeasuredHeight() + current.heading().getMeasuredHeight() + dp(112));
    }

    LinearLayout dialogColumn(int title) {
        LinearLayout body = column();
        body.setPadding(dp(16),dp(12),dp(16),dp(8));
        body.setBackground(shape(panelColor(), zorro ? 4 : 24,lineColor()));
        TextView name = label(View.NO_ID,20,R.attr.purlPrimary,true);
        name.setAccessibilityHeading(true); name.setText(title); name.setPadding(0,dp(4),0,dp(10));
        body.addView(name,full());
        return body;
    }

    void closeFooter(LinearLayout body,Dialog dialog) {
        divider(body,lineColor());
        TextView close = label(R.id.debugger_dialog_close,14,R.attr.purlPrimary,true);
        close.setText(R.string.close); close.setMinimumHeight(dp(56)); close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v -> dialog.dismiss()); close.setFocusable(true);
        close.setBackground(clickFace(Color.TRANSPARENT,8,0));
        body.addView(close,full());
    }

    int dialogWidth() { return Math.min(dp(600),Math.max(dp(200),root.getWidth()-root.getPaddingLeft()-root.getPaddingRight()-dp(24))); }
    void showDialog(Dialog dialog,int title,int width,int height) {
        dialog.setTitle(title); dialog.setCanceledOnTouchOutside(true);
        var window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setLayout(width, fitDialogHeight(height));
        ScreenCapturePolicy.showDialog(dialog,context);
    }

    private int fitDialogHeight(int height) {
        final int available = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom() - dp(24);
        return Math.min(height, Math.max(dp(144), available));
    }

    int dp(int size) { return Math.round(size*context.getResources().getDisplayMetrics().density); }
    int color(int attr) { return AppearanceResources.color(context,attr); }
    int panelColor() { return color(zorro ? R.attr.purlSurface : R.attr.purlBackground); }
    int lineColor() { return androidx.core.graphics.ColorUtils.blendARGB(panelColor(),color(R.attr.purlOutline),zorro ? .8f : .33f); }
    LinearLayout column() { LinearLayout box = new LinearLayout(context); box.setOrientation(LinearLayout.VERTICAL); return box; }
    private LinearLayout row() { LinearLayout box = new LinearLayout(context); box.setGravity(Gravity.CENTER_VERTICAL); return box; }
    static LinearLayout.LayoutParams full() { return new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT); }
    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0,WRAP_CONTENT,1); }
    private LinearLayout.LayoutParams target() { return new LinearLayout.LayoutParams(dp(48),dp(48)); }
    static void move(LinearLayout parent,View view,LinearLayout.LayoutParams params) {
        if (view.getParent() instanceof ViewGroup old) old.removeView(view);
        parent.addView(view,params);
    }
    TextView label(int id,int sp,int attr,boolean bold) {
        TextView text = new androidx.appcompat.widget.AppCompatTextView(context);
        text.setId(id); text.setTextSize(sp); text.setTextColor(color(attr)); text.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) text.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return text;
    }
    void setArrow(TextView text,int resource) {
        Drawable icon = context.getDrawable(resource).mutate();
        icon.setTint(color(R.attr.purlPrimary)); icon.setBounds(0,0,dp(18),dp(18));
        text.setCompoundDrawablesRelative(null,null,icon,null); text.setCompoundDrawablePadding(dp(6));
    }
    private ImageButton icon(int icon,int name,boolean caution) {
        ImageButton button = new androidx.appcompat.widget.AppCompatImageButton(context);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER); button.setPadding(dp(12),dp(12),dp(12),dp(12));
        button.setImageResource(icon); button.setContentDescription(context.getText(name));
        button.setTooltipText(context.getText(name));
        int fill = caution ? (zorro ? 0xffefc66a : 0xfff7e3b7) : color(R.attr.purlTonal);
        button.setBackground(clickFace(fill,24,zorro && !caution ? lineColor() : 0));
        button.setImageTintList(ColorStateList.valueOf(caution ? 0xff694200 : color(R.attr.purlPrimary)));
        return button;
    }
    GradientDrawable shape(int fill,int radius,int stroke) {
        GradientDrawable face = new GradientDrawable(); face.setColor(fill); face.setCornerRadius(dp(radius));
        if (stroke != 0) face.setStroke(dp(1),stroke);
        return face;
    }
    Drawable clickFace(int fill,int radius,int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x44888888),shape(fill,radius,stroke),null);
    }
    void divider(LinearLayout parent,int ink) {
        View rule = new View(context); rule.setBackgroundColor(ink);
        parent.addView(rule,new LinearLayout.LayoutParams(MATCH_PARENT,dp(1)));
    }
}
