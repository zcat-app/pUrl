package crypto.crab.app.purl.ui.web;

import static android.view.View.GONE;
import static android.view.View.INVISIBLE;
import static android.view.View.VISIBLE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
import static androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET;

import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;

import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;

/** Owns only the visible panes and controls of the fixed-route Nym viewer. */
final class NymViewerLayout {
    private final WebActivity activity;
    private final ConstraintLayout root;
    private final boolean zorro;
    private final View stage, sheet, advanced, network, dock, stateBar, urlChevron, address;
    private final ShareScrollView notices;
    private final TextView pageTitle, next, scriptsNotice, queueHeading, queueCount;
    private final View scriptPanel, bodyNotice, queueCard;
    private boolean scriptsUnavailable, scriptsOff;
    private AlertDialog scriptDialog;
    private String nextRequest = "";
    private boolean networkFace;
    private final FrameLayout pageSwitch;
    private final ImageView direction;
    private final LinearLayout commands;
    private final View sheetHeading, sheetHandle;
    private final int wideSheetWidth;
    private final ImageButton tools, previewScriptInfo, floatingScriptInfo;
    private final NymNetworkPanel networkPanel;
    final NymRequestInspection inspection;
    private PopupWindow menu;
    private boolean debug, info, tracking, consuming;
    private Boolean drawnInfo;
    private float downX, downY;

    NymViewerLayout(WebActivity activity, ConstraintLayout root, boolean zorro) {
        this.activity = activity;
        this.root = root;
        this.zorro = zorro;
        stage = root.findViewById(R.id.viewer_stage);
        notices = root.findViewById(R.id.viewer_notices);
        sheet = root.findViewById(R.id.viewer_details_sheet);
        sheetHeading = root.findViewById(R.id.viewer_details_heading);
        sheetHandle = root.findViewById(R.id.viewer_details_handle);
        wideSheetWidth = sheet.getLayoutParams().width;
        advanced = root.findViewById(R.id.advanced_layout);
        scriptPanel = root.findViewById(R.id.tor_javascript_panel);
        // The shared layout starts with sample controls that configureViewer replaces once WebView is ready.
        scriptPanel.setVisibility(GONE);
        root.findViewById(R.id.native_forms_notice).setVisibility(GONE);
        scriptsNotice = root.findViewById(R.id.tor_javascript_notice);
        bodyNotice = root.findViewById(R.id.request_body_inspection_notice);
        final var scriptContent = (LinearLayout) scriptsNotice.getParent();
        ((ViewGroup) bodyNotice.getParent()).removeView(bodyNotice);
        scriptContent.addView(bodyNotice);
        final var debugContent = (LinearLayout) advanced;
        final var queue = (LinearLayout) root.findViewById(R.id.debug_queue);
        ((ViewGroup) queue.getParent()).removeView(queue);
        final var card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(zorro ? R.drawable.e_bg_panel : R.drawable.b_bg_round16_outline);
        card.setPaddingRelative(dp(12), dp(8), dp(12), dp(10));
        queueHeading = label(16);
        queueHeading.setText(R.string.nym_viewer_paused_requests);
        queueHeading.setAccessibilityHeading(true);
        final var queueHeader = new LinearLayout(activity);
        queueHeader.setGravity(Gravity.CENTER_VERTICAL);
        queueHeader.addView(queueHeading, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        queueCount = label(14);
        queueCount.setGravity(Gravity.CENTER);
        queueCount.setMinWidth(dp(28));
        queueCount.setPaddingRelative(dp(6), dp(2), dp(6), dp(2));
        queueCount.setBackgroundResource(zorro ? R.drawable.e_bg_bubble_banner_limit : R.drawable.b_bg_pill);
        if (!zorro) queueCount.setBackgroundTintList(ColorStateList.valueOf(color(R.color.b_primary_container, R.color.e_bubble_limit)));
        queueCount.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        queueHeader.addView(queueCount);
        card.addView(queueHeader);
        card.addView(queue);
        final var queueParams = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        queueParams.topMargin = dp(8);
        final View pauseToggle = root.findViewById(R.id.enable_debug);
        View pauseCard = pauseToggle;
        while (pauseCard.getParent() != debugContent) pauseCard = (View) pauseCard.getParent();
        debugContent.addView(card, debugContent.indexOfChild(pauseCard) + 1, queueParams);
        queueCard = card;
        queueCard.setVisibility(GONE);
        final var hint = root.findViewById(R.id.debug_pause_hint);
        ((ViewGroup) hint.getParent()).removeView(hint);
        hint.setPaddingRelative(dp(8), dp(10), dp(8), dp(8));
        debugContent.addView(hint);
        inspection = new NymRequestInspection(activity, root, zorro);
        final TextView openConsole = root.findViewById(R.id.console_log_label);
        final var console = (LinearLayout) openConsole.getParent();
        final var previewLabel = label(16);
        previewLabel.setText(R.string.nym_viewer_console_preview);
        previewLabel.setAccessibilityHeading(true);
        final var consoleHeading = new ViewerWordRow(activity);
        consoleHeading.setGravity(Gravity.CENTER_VERTICAL);
        console.removeView(openConsole);
        console.addView(consoleHeading, 0, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        consoleHeading.addView(previewLabel, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        openConsole.setText(R.string.nym_viewer_open_console);
        openConsole.setTextSize(13);
        openConsole.setMinHeight(dp(48));
        openConsole.setGravity(Gravity.CENTER);
        openConsole.setPaddingRelative(dp(10), dp(3), dp(8), dp(3));
        openConsole.setBackgroundResource(zorro ? R.drawable.e_bg_bubble_banner_limit : R.drawable.b_bg_round16_outline);
        openConsole.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0,
                zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s, 0);
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(openConsole,
                ColorStateList.valueOf(openConsole.getCurrentTextColor()));
        consoleHeading.addView(openConsole, new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
        final LinearLayout networkDetails = root.findViewById(R.id.viewer_network_details);
        network = networkDetails;
        networkPanel = new NymNetworkPanel(activity, networkDetails, zorro);
        dock = root.findViewById(R.id.viewer_task_bar_wrap);
        stateBar = root.findViewById(R.id.viewer_state_bar);
        final TextView title = root.findViewById(R.id.viewer_details_title);
        title.setText(R.string.nym_viewer_network);
        final var subtitle = root.findViewById(R.id.viewer_details_subtitle);
        if (subtitle != null) subtitle.setVisibility(GONE);

        final View tabs = root.findViewById(R.id.inspector_sections);
        if (tabs != null) tabs.setVisibility(GONE);
        address = root.findViewById(R.id.viewer_header_text);
        final var heading = (ViewGroup) address.getParent();
        urlChevron = root.findViewById(R.id.viewer_url_chevron);
        urlChevron.setVisibility(GONE);
        root.findViewById(R.id.label).setVisibility(GONE);
        if (!zorro) {
            final ImageButton close = root.findViewById(R.id.back_arrow);
            close.setImageResource(R.drawable.b_ic_close);
            close.setContentDescription(activity.getText(R.string.close));
        }
        tools = new ImageButton(activity);
        tools.setId(R.id.nym_viewer_tools);
        tools.setImageResource(zorro ? R.drawable.e_ic_more : R.drawable.b_ic_more_vert);
        tools.setBackgroundResource(zorro ? R.drawable.e_bg_icon_button_bar : R.drawable.b_bg_icon_btn);
        tools.setImageTintList(ColorStateList.valueOf(color(R.color.b_on_bg, R.color.e_on_header_band)));
        tools.setContentDescription(activity.getText(R.string.nym_viewer_tools));
        tools.setTooltipText(tools.getContentDescription());
        heading.addView(tools, new LinearLayout.LayoutParams(dp(48), dp(48)));
        tools.setOnClickListener(view -> showMenu());
        root.findViewById(R.id.advanced).setVisibility(GONE);
        root.findViewById(R.id.viewer_network_details_toggle).setVisibility(GONE);

        pageSwitch = new FrameLayout(activity);
        pageSwitch.setId(R.id.nym_debug_view_switch);
        pageSwitch.setMinimumHeight(dp(48));
        pageSwitch.setPaddingRelative(dp(42), dp(5), dp(42), dp(5));
        pageTitle = label(15);
        if (zorro) {
            pageTitle.setTypeface(Typeface.SERIF, Typeface.BOLD_ITALIC);
            pageTitle.setBackgroundResource(R.drawable.e_bg_bubble_banner_limit);
            pageTitle.setPaddingRelative(dp(12), dp(3), dp(12), dp(3));
        }
        pageTitle.setGravity(Gravity.CENTER);
        pageTitle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        pageSwitch.addView(pageTitle, new FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER));
        direction = new ImageView(activity);
        direction.setImageTintList(ColorStateList.valueOf(color(R.color.b_primary, R.color.e_ink)));
        direction.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        pageSwitch.setFocusableInTouchMode(true);
        pageSwitch.setOnClickListener(view -> activity.switchNymDebugPane());
        final var pagerParams = constrained();
        pagerParams.topToBottom = R.id.viewer_top;
        root.addView(pageSwitch, pagerParams);
        final var arrowParams = constrained();
        arrowParams.width = dp(24);
        arrowParams.height = dp(24);
        arrowParams.topToTop = arrowParams.bottomToBottom = R.id.nym_debug_view_switch;
        arrowParams.setMarginStart(dp(14));
        arrowParams.setMarginEnd(dp(14));
        root.addView(direction, arrowParams);

        previewScriptInfo = scriptInfoButton(R.id.nym_preview_script_info, false);
        final var inlineInfo = new ConstraintLayout.LayoutParams(dp(48), dp(48));
        inlineInfo.startToStart = PARENT_ID;
        inlineInfo.topToTop = inlineInfo.bottomToBottom = R.id.nym_debug_view_switch;
        inlineInfo.setMarginStart(dp(3));
        root.addView(previewScriptInfo, inlineInfo);

        floatingScriptInfo = scriptInfoButton(R.id.nym_floating_script_info, true);
        final var floatingInfo = new ConstraintLayout.LayoutParams(dp(48), dp(48));
        floatingInfo.endToEnd = PARENT_ID;
        floatingInfo.bottomToTop = R.id.viewer_state_bar;
        floatingInfo.setMarginEnd(dp(12));
        floatingInfo.bottomMargin = dp(10);
        root.addView(floatingScriptInfo, floatingInfo);
        floatingScriptInfo.setElevation(dp(4));

        commands = new LinearLayout(activity);
        commands.setId(R.id.nym_debug_commands);
        commands.setOrientation(LinearLayout.HORIZONTAL);
        commands.setGravity(Gravity.CENTER_VERTICAL);
        commands.setPadding(dp(4), dp(4), dp(4), dp(5));
        commands.setBackgroundResource(zorro ? R.drawable.e_bg_dock : R.color.b_surface_low);
        final var commandsParams = constrained();
        commandsParams.bottomToBottom = PARENT_ID;
        root.addView(commands, commandsParams);
        moveCommand(R.id.action_step, R.string.step, R.drawable.b_ic_step, R.drawable.e_ic_step, true, false);
        moveCommand(R.id.action_drop, R.string.drop, R.drawable.b_ic_close, R.drawable.e_ic_close, false, true);
        moveCommand(R.id.action_run, R.string.run, R.drawable.b_ic_play, R.drawable.e_ic_play, false, false);
        moveCommand(R.id.action_reload_command, R.string.nym_viewer_reload, R.drawable.b_ic_refresh, R.drawable.e_ic_refresh, false, false);

        next = label(12);
        next.setId(R.id.nym_debug_next);
        next.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
        next.setMaxLines(2);
        next.setEllipsize(TextUtils.TruncateAt.END);
        next.setPaddingRelative(dp(12), dp(6), dp(12), dp(5));
        next.setBackgroundResource(zorro ? R.drawable.e_bg_nym_next_request : R.drawable.b_bg_nym_next_request);
        final var nextParams = constrained();
        nextParams.bottomToTop = R.id.nym_debug_commands;
        root.addView(next, nextParams);
        render(false);
    }

    private void moveCommand(int id, int text, int clearIcon, int zorroIcon, boolean primary, boolean destructive) {
        final MaterialButton button = root.findViewById(id);
        ((ViewGroup) button.getParent()).removeView(button);
        final var params = new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1);
        commands.addView(button, params);
        button.setText(text);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(zorro ? 66 : 60));
        button.setPaddingRelative(dp(1), dp(4), dp(1), dp(4));
        button.setTextSize(12);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setIcon(null);
        button.setStrokeWidth(0);
        button.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        final int foreground = color(R.color.b_primary, destructive ? R.color.e_danger_text : R.color.e_ink);
        button.setTextColor(zorro && destructive
                ? activity.getColor(R.color.nym_viewer_zorro_drop_caption) : foreground);
        final int width = dp(zorro ? 50 : 44), height = dp(zorro ? 30 : 26);
        final var key = new GradientDrawable();
        key.setSize(width, height);
        key.setCornerRadius(zorro ? dp(6) : height / 2f);
        key.setColor(primary ? foreground : Color.TRANSPARENT);
        key.setStroke(dp(zorro ? 2 : 1), foreground);
        final var glyph = androidx.appcompat.content.res.AppCompatResources.getDrawable(activity, zorro ? zorroIcon : clearIcon).mutate();
        glyph.setTint(primary ? color(R.color.b_on_primary, R.color.e_on_primary) : foreground);
        final var icon = new LayerDrawable(new android.graphics.drawable.Drawable[] {key, glyph});
        icon.setLayerSize(0, width, height);
        icon.setLayerSize(1, dp(20), dp(20));
        icon.setLayerGravity(1, Gravity.CENTER);
        icon.setBounds(0, 0, width, height);
        button.setCompoundDrawablesRelative(null, icon, null, null);
        button.setCompoundDrawablePadding(dp(4));
    }

    void render(boolean debugging) {
        if (!debugging) info = false;
        debug = debugging;
        final boolean networkOpen = network.getVisibility() == VISIBLE;
        if (zorro && networkFace != networkOpen) {
            networkFace = networkOpen;
            if (networkOpen) sheet.setBackground(activity.presentationPalette().getDrawable(R.drawable.e_bg_nym_network_sheet));
            else sheet.setBackgroundResource(R.drawable.e_bg_sheet);
        }
        final boolean fullNetwork = networkOpen
                && root.getResources().getConfiguration().fontScale >= ViewerPresentation.LARGEST_TEXT;
        final boolean pager = debug && !networkOpen;
        final boolean inspector = pager && info;
        final View page = root.findViewById(R.id.activity_web_view);
        final boolean pageVisible = page != null && page.getVisibility() == VISIBLE;
        notices.setCollapseWhenEmpty(pager && !inspector && pageVisible);
        advanced.setVisibility(inspector ? VISIBLE : GONE);
        final var status = NymViewerStatusStrip.find(root);
        if (status != null) status.placeReasons(inspector ? (LinearLayout) advanced : null);
        urlChevron.setVisibility(GONE);
        address.setClickable(false);
        address.setFocusable(false);
        sheet.setVisibility(networkOpen || inspector ? VISIBLE : GONE);
        sheetHeading.setVisibility(networkOpen ? VISIBLE : GONE);
        if (sheetHandle != null) sheetHandle.setVisibility(networkOpen ? VISIBLE : GONE);
        final var paneTitle = activity.getText(networkOpen ? R.string.nym_viewer_network : R.string.nym_viewer_debug_info);
        if (!android.text.TextUtils.equals(sheet.getAccessibilityPaneTitle(), paneTitle))
            sheet.setAccessibilityPaneTitle(paneTitle);
        stage.setVisibility(inspector || fullNetwork ? INVISIBLE : VISIBLE);
        stateBar.setImportantForAccessibility(networkOpen
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        stage.setImportantForAccessibility(networkOpen || inspector
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        dock.setVisibility(!debug && !networkOpen && pageVisible ? VISIBLE : GONE);
        pageSwitch.setVisibility(pager ? VISIBLE : GONE);
        direction.setVisibility(pager ? VISIBLE : GONE);
        commands.setVisibility(pager ? VISIBLE : GONE);
        updateNextVisibility();
        updateScriptInfoVisibility();
        if (drawnInfo == null || drawnInfo != info) {
            drawnInfo = info;
            if (info) pageSwitch.setBackgroundResource(zorro ? R.drawable.e_bg_dock : R.color.b_surface_low);
            else pageSwitch.setBackgroundResource(zorro ? R.drawable.e_bg_nym_preview_switch : R.drawable.b_bg_nym_preview_switch);
            pageTitle.setText(info ? R.string.nym_viewer_debug_info : R.string.preview);
            pageSwitch.setContentDescription(pageTitle.getText());
            ViewCompat.replaceAccessibilityAction(pageSwitch, AccessibilityActionCompat.ACTION_CLICK,
                    activity.getText(info ? R.string.nym_viewer_show_preview : R.string.nym_viewer_show_debug_info),
                    (view, arguments) -> view.performClick());
            direction.setImageResource(info ? R.drawable.e_ic_chevron_left : R.drawable.e_ic_chevron_right);
            final var arrow = (ConstraintLayout.LayoutParams) direction.getLayoutParams();
            arrow.startToStart = info ? PARENT_ID : UNSET;
            arrow.endToEnd = info ? UNSET : PARENT_ID;
            direction.setLayoutParams(arrow);
        }
        if (wideSheetWidth > 0) arrangeWidePane(pager || fullNetwork);
        constrain(stage, pager ? R.id.nym_debug_view_switch : R.id.viewer_top, R.id.viewer_state_bar, 0);
        constrain(sheet, inspector ? R.id.nym_debug_view_switch : R.id.viewer_top,
                inspector ? R.id.viewer_state_bar : PARENT_ID, inspector || fullNetwork ? 0 : WRAP_CONTENT);
        constrain(stateBar, UNSET, pager ? R.id.nym_debug_next : R.id.viewer_task_bar_wrap, WRAP_CONTENT);
    }

    private void arrangeWidePane(boolean fullWidth) {
        final var panel = (ConstraintLayout.LayoutParams) sheet.getLayoutParams();
        final int width = fullWidth ? 0 : wideSheetWidth;
        if (panel.width == width) return;
        panel.width = width;
        panel.startToStart = fullWidth ? PARENT_ID : UNSET;
        sheet.setLayoutParams(panel);

        final var page = (ConstraintLayout.LayoutParams) stage.getLayoutParams();
        page.endToStart = fullWidth ? UNSET : R.id.viewer_details_sheet;
        page.endToEnd = fullWidth ? PARENT_ID : UNSET;
        stage.setLayoutParams(page);
    }

    private void constrain(View view, int top, int bottom, int height) {
        final var lp = (ConstraintLayout.LayoutParams) view.getLayoutParams();
        final int toTop = bottom == PARENT_ID ? UNSET : bottom;
        final int toBottom = bottom == PARENT_ID ? PARENT_ID : UNSET;
        if (lp.topToBottom == top && lp.bottomToTop == toTop && lp.bottomToBottom == toBottom && lp.height == height
                && (height != 0 || lp.matchConstraintDefaultHeight == ConstraintLayout.LayoutParams.MATCH_CONSTRAINT_SPREAD)) return;
        if (height == 0) lp.matchConstraintDefaultHeight = ConstraintLayout.LayoutParams.MATCH_CONSTRAINT_SPREAD;
        lp.topToBottom = top;
        lp.bottomToTop = toTop;
        lp.bottomToBottom = toBottom;
        lp.height = height;
        view.setLayoutParams(lp);
    }

    void switchPane() {
        if (!debug || network.getVisibility() == VISIBLE) return;
        info = !info;
    }

    void focusDebugPager() { pageSwitch.requestFocus(); }

    void showNext(String request) {
        if (!nextRequest.equals(request)) {
            nextRequest = request;
            final var caption = new SpannableStringBuilder();
            if (!request.isEmpty()) {
                caption.append(activity.getString(R.string.nym_viewer_next_for_commands,
                        activity.getString(R.string.step).trim(), activity.getString(R.string.drop).trim()));
                caption.setSpan(new StyleSpan(Typeface.BOLD), 0, caption.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                caption.append("  ").append(request);
            }
            next.setText(caption);
        }
        updateNextVisibility();
    }

    private void updateNextVisibility() {
        next.setVisibility(debug && !info && network.getVisibility() != VISIBLE && !nextRequest.isEmpty() ? VISIBLE : GONE);
    }

    /** The caller cancels the child's gesture before changing pane. */
    boolean swipe(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                consuming = false;
                downX = event.getRawX();
                downY = event.getRawY();
                final var bounds = new Rect();
                final View pane = info ? sheet : stage;
                tracking = debug && network.getVisibility() != VISIBLE && pane.getGlobalVisibleRect(bounds)
                        && bounds.contains((int) downX, (int) downY);
            }
            case MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> tracking = false;
            case MotionEvent.ACTION_MOVE -> {
                if (tracking) {
                    final float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                    if (Math.abs(dy) > dp(24) && Math.abs(dy) >= Math.abs(dx)) tracking = false;
                    if (Math.abs(dx) >= dp(60) && Math.abs(dx) > 1.5f * Math.abs(dy)) {
                        tracking = false;
                        final View page = root.findViewById(R.id.activity_web_view);
                        if ((info ? dx > 0 : dx < 0) && (info || page == null || !page.canScrollHorizontally(1))) return true;
                    }
                }
            }
            default -> { }
        }
        return false;
    }

    void consumeSwipe() { consuming = true; }
    boolean consuming() { return consuming; }

    private void showMenu() {
        dismissMenu();
        final var content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(5), dp(4), dp(5), dp(4));
        content.setBackgroundResource(zorro ? R.drawable.e_bg_sheet : R.drawable.b_bg_sheet);
        final View start = root.findViewById(R.id.nym_visit_start), stop = root.findViewById(R.id.nym_visit_stop);
        if (stop != null && stop.isEnabled()) menuItem(content, R.string.nym_stop, stop, true);
        else if (start != null) menuItem(content, R.string.nym_start, start, start.isEnabled());
        menuAction(content, R.string.nym_viewer_debug, activity::openNymDebug, debug || activity.hasNymRendererLease());
        if (debug) menuAction(content, R.string.nym_viewer_close_debug, activity::closeNymDebug, true);
        menuItem(content, R.string.nym_viewer_network, root.findViewById(R.id.viewer_network_details_toggle), true);
        menu = new PopupWindow(content, dp(220), WRAP_CONTENT, true);
        menu.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        menu.setElevation(dp(zorro ? 3 : 7));
        menu.setOutsideTouchable(true);
        menu.showAsDropDown(tools, 0, 0, Gravity.END);
    }

    private void menuItem(LinearLayout list, int label, View action, boolean enabled) {
        menuAction(list, label, () -> { if (action.isEnabled()) action.performClick(); }, enabled);
    }

    private void menuAction(LinearLayout list, int label, Runnable action, boolean enabled) {
        final var item = label(16);
        item.setText(label);
        item.setMinHeight(dp(48));
        item.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        item.setPaddingRelative(dp(12), dp(3), dp(12), dp(3));
        item.setEnabled(enabled);
        if (!enabled) item.setAlpha(.55f);
        item.setFocusable(enabled);
        item.setOnClickListener(view -> {
            dismissMenu();
            action.run();
        });
        list.addView(item, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
    }

    void dismissMenu() {
        if (menu != null) menu.dismiss();
        menu = null;
    }

    void showRequestInspection(CharSequence notice) {
        networkPanel.showRequestInspection(notice);
    }

    void showConnection(String route, String resolver, String resolution, VpnObservation.Result vpn) {
        networkPanel.showConnection(route, resolver, resolution, vpn);
    }

    void showQueue(int count) {
        final String number = java.text.NumberFormat.getIntegerInstance(activity.getResources().getConfiguration().getLocales().get(0)).format(count);
        if (!number.contentEquals(queueCount.getText())) {
            final String announcement = activity.getString(R.string.nym_viewer_paused_count, number);
            queueCount.setText(number);
            queueHeading.setContentDescription(announcement);
            if (advanced.isShown() && (count > 0 || queueCard.isShown())) advanced.announceForAccessibility(announcement);
        }
        queueCard.setVisibility(count > 0 ? VISIBLE : GONE);
    }

    void showScriptCompatibility(boolean unavailable, boolean off) {
        if (scriptsUnavailable != unavailable || scriptsOff != off) dismissScriptCompatibility();
        scriptsUnavailable = unavailable;
        scriptsOff = off;
        scriptPanel.setVisibility(unavailable || off ? GONE : VISIBLE);
        bodyNotice.setVisibility(off ? VISIBLE : GONE);
        final CharSequence description = activity.getText(scriptInfoTitle());
        for (ImageButton button : new ImageButton[]{previewScriptInfo, floatingScriptInfo}) {
            button.setContentDescription(description);
            button.setTooltipText(description);
        }
        updateScriptInfoVisibility();
    }

    void showScriptsWithoutRenderer() {
        dismissScriptCompatibility();
        root.findViewById(R.id.tor_javascript_choice).setVisibility(GONE);
        scriptsNotice.setText(R.string.nym_javascript_off_notice);
        showScriptCompatibility(false, true);
    }

    private int scriptInfoTitle() {
        return scriptsUnavailable ? R.string.nym_viewer_scripts_unavailable : R.string.viewer_scripts_off;
    }

    private ImageButton scriptInfoButton(int id, boolean floating) {
        final boolean compactPreview = !zorro && !floating;
        final var button = new ImageButton(activity);
        button.setId(id);
        // The themed button already draws the boundary for the Info mark.
        button.setImageResource(R.drawable.nym_ic_info_mark);
        button.setImageTintList(ColorStateList.valueOf(color(R.color.b_primary, R.color.e_ink)));
        button.setContentDescription(activity.getText(R.string.nym_viewer_scripts_unavailable));
        button.setTooltipText(button.getContentDescription());
        button.setFocusable(true);
        final int surface = color(R.color.b_surface, R.color.e_surface_alt);
        final var faces = new StateListDrawable();
        // Draw focus over the face, so the underlying webpage cannot obscure the ring.
        faces.addState(new int[]{android.R.attr.state_focused},
                scriptInfoFace(surface, dp(5), color(R.color.b_on_bg, R.color.e_ink)));
        faces.addState(new int[0], scriptInfoFace(floating ? ColorUtils.setAlphaComponent(surface, 218) : surface,
                dp(zorro ? 2 : 1), color(R.color.b_outline, R.color.e_outline)));
        final var pressTint = new ColorStateList(new int[][]{{android.R.attr.state_pressed}, {}},
                new int[]{ColorUtils.setAlphaComponent(color(R.color.b_primary, R.color.e_ink), 45), Color.TRANSPARENT});
        final var background = new android.graphics.drawable.RippleDrawable(pressTint, faces, null);
        button.setBackground(new InsetDrawable(background, dp(compactPreview ? 11 : 4)));
        if (compactPreview) {
            final int glyphInset = dp(16.5f);
            button.setPadding(glyphInset, glyphInset, glyphInset, glyphInset);
            button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }
        button.setVisibility(GONE);
        button.setOnClickListener(view -> openScriptCompatibility());
        return button;
    }

    private GradientDrawable scriptInfoFace(int surface, int strokeWidth, int strokeColor) {
        final var face = new GradientDrawable();
        face.setCornerRadius(dp(zorro ? 7 : 24));
        face.setColor(surface);
        face.setStroke(strokeWidth, strokeColor);
        return face;
    }

    private void updateScriptInfoVisibility() {
        final boolean visible = scriptsOff && network.getVisibility() != VISIBLE;
        previewScriptInfo.setVisibility(visible && debug && !info ? VISIBLE : GONE);
        floatingScriptInfo.setVisibility(visible && !debug ? VISIBLE : GONE);
    }

    private void openScriptCompatibility() {
        if (!scriptsOff || scriptDialog != null || activity.isFinishing() || activity.isDestroyed()) return;
        final AlertDialog dialog = activity.createNymScriptInfoDialog(zorro, scriptInfoTitle(),
                TextUtils.concat(scriptsNotice.getText(), "\n\n", ((TextView) bodyNotice).getText()), !scriptsUnavailable);
        scriptDialog = dialog;
        dialog.setOnDismissListener(ignored -> { if (scriptDialog == dialog) scriptDialog = null; });
        ViewerPresentation.showScriptCompatibilityDialog(dialog, activity, zorro);
    }

    boolean closeCurrentScriptInfo(DialogInterface dialog) {
        if (scriptDialog != dialog) return false;
        dismissScriptCompatibility();
        return true;
    }

    void dismissScriptCompatibility() {
        if (scriptDialog != null) scriptDialog.dismiss();
        scriptDialog = null;
    }

    private TextView label(float sp) {
        final var view = new TextView(activity);
        view.setTextSize(sp);
        view.setTextColor(color(R.color.b_on_bg, R.color.e_ink));
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private ConstraintLayout.LayoutParams constrained() {
        final var lp = new ConstraintLayout.LayoutParams(0, WRAP_CONTENT);
        lp.startToStart = lp.endToEnd = PARENT_ID;
        return lp;
    }

    private int color(int clear, int comic) { return activity.getColor(zorro ? comic : clear); }
    private int dp(float value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
}
