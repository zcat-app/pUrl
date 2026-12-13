package crypto.crab.app.purl.i2p;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.view.ViewCompat;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.web.ViewerChecklist;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import java.util.List;

/** Read-only connection surfaces and the explicit shared-generation Stop decision. */
final class I2pVisitSheets {
    private enum Page { OPTIONS, FACTS, CHECKS, PRIVACY, SCRIPTS, STOP }

    private final I2pVisitActivity host;
    private final boolean zorro;
    private final I2pVisitPresentation.RouteColors lightStatus, darkStatus;
    private final TextView title, guide, checkStatus;
    private final LinearLayout intro;
    private BottomSheetDialog dialog;
    private View returnFocus;
    private Page page;
    private LinearLayout body;
    private TextView phase, facts, factsReason;
    private TextView scriptSummary, scriptNotice;
    private LinearLayout scriptActionSlot;
    private int scriptActionLabel;
    private final LinearLayout formsNotice;
    private final TextView formsLimits;
    private final MaterialButton formsScriptButton;
    private LinearLayout formsSection, formsActionSlot;
    private TextView formsState;
    private int formsActionLabel;
    private MaterialButton confirmStop;
    private List<ViewerChecklist.Row> checks;
    private I2pVisitPresentation.Panel panel;
    private boolean navigationStarted;

    I2pVisitSheets(I2pVisitActivity host) {
        this.host = host;
        zorro = AppearanceActivity.isZorro(host);
        lightStatus = I2pVisitPresentation.RouteColors.resolve(host, zorro, false);
        darkStatus = I2pVisitPresentation.RouteColors.resolve(host, zorro, true);
        final View start = host.findViewById(R.id.i2p_visit_start);
        final LinearLayout task = (LinearLayout) start.getParent();
        // The shared viewer URL and status strip already give the destination and route.
        final View stage = host.findViewById(R.id.i2p_visit_stage);
        ((View) stage.getParent().getParent()).setVisibility(View.GONE);
        intro = column();
        title = text(true);
        intro.addView(title, block());
        guide = message(intro, R.string.i2p_connection_start_guide, false);
        guide.setId(R.id.i2p_connection_guide);
        task.addView(intro, 0, block());

        final MaterialButton options = button(R.string.i2p_connection_options, false);
        options.setId(R.id.i2p_connection_options);
        final var tune = host.getDrawable(zorro ? R.drawable.e_ic_tune : R.drawable.b_ic_filter).mutate();
        final var more = host.getDrawable(zorro ? R.drawable.e_ic_chevron_down : R.drawable.b_ic_chevron_down).mutate();
        tune.setTint(options.getCurrentTextColor());
        more.setTint(options.getCurrentTextColor());
        options.setCompoundDrawablesRelativeWithIntrinsicBounds(tune, null, more, null);
        options.setBackgroundTintList(ColorStateList.valueOf(host.getColor(zorro
                ? R.color.e_surface_alt : R.color.b_primary_soft)));
        options.setOnClickListener(view -> open(Page.OPTIONS, view));
        final View load = host.findViewById(R.id.i2p_visit_load);
        ((TextView) load).setText(R.string.i2p_connection_load);
        final var optionSpacing = block();
        // Load is gone before Start, so Options owns the gap from whichever action is visible.
        optionSpacing.topMargin = dp(11);
        task.addView(options, task.indexOfChild(load) + 1, optionSpacing);

        final var loadedOptions = new ImageButton(host);
        loadedOptions.setId(R.id.i2p_loaded_options);
        loadedOptions.setVisibility(View.GONE);
        loadedOptions.setImageResource(zorro ? R.drawable.e_ic_more : R.drawable.b_ic_more_vert);
        loadedOptions.setBackgroundResource(zorro ? R.drawable.e_bg_icon_button_bar : R.drawable.b_bg_icon_btn);
        loadedOptions.setImageTintList(ColorStateList.valueOf(host.getColor(zorro ? R.color.e_on_header_band : R.color.b_on_bg)));
        loadedOptions.setContentDescription(host.getText(R.string.i2p_connection_options));
        loadedOptions.setTooltipText(loadedOptions.getContentDescription());
        loadedOptions.setOnClickListener(view -> open(Page.OPTIONS, view));
        final View heading = host.findViewById(R.id.viewer_header_text);
        ((ViewGroup) heading.getParent()).addView(loadedOptions, new LinearLayout.LayoutParams(dp(48), dp(48)));

        // The original notices remain owned by the viewer. Standalone disclosures open their themed sheets.
        for (int id : new int[]{R.id.i2p_visit_names, R.id.i2p_visit_route_details,
                R.id.i2p_visit_stop_scope, R.id.i2p_visit_resource_band}) {
            final View original = host.findViewById(id);
            if (original != null && original.getParent() == task) task.removeView(original);
        }
        for (int i = task.getChildCount() - 1; i >= 0; i--) {
            final View child = task.getChildAt(i);
            if (child.getClass() == View.class && child.getId() == View.NO_ID) task.removeViewAt(i);
        }
        host.findViewById(R.id.i2p_visit_elapsed).setVisibility(View.GONE);
        final LinearLayout disclosures = column();
        disclosures.setPadding(dp(8), dp(8), dp(8), 0);
        final LinearLayout panel = host.findViewById(R.id.i2p_visit_main);
        panel.addView(disclosures, block());
        checkStatus = row(disclosures, R.id.i2p_connection_checks, R.string.i2p_connection_checks,
                R.string.i2p_connection_unchecked, zorro ? R.drawable.e_ic_check : R.drawable.b_ic_check_circle,
                anchor -> open(Page.CHECKS, anchor));
        final TextView privacyLead = row(disclosures, R.id.i2p_connection_privacy, R.string.i2p_connection_privacy,
                R.string.i2p_connection_dns_lead, zorro ? R.drawable.e_ic_lock : R.drawable.b_ic_shield,
                anchor -> open(Page.PRIVACY, anchor));
        final View privacy = host.findViewById(R.id.i2p_connection_privacy);
        privacy.setContentDescription(host.getString(R.string.i2p_connection_privacy)
                + ". " + host.getString(R.string.i2p_visit_privacy_limits));
        privacyLead.setId(R.id.i2p_connection_dns_warning);
        privacyLead.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        formsNotice = column();
        formsNotice.setId(R.id.i2p_connection_forms_notice);
        formsNotice.setBackground(shape(zorro ? R.color.e_surface : R.color.b_surface,
                zorro ? R.color.e_outline_soft : R.color.b_outline_variant, zorro ? 3 : 14));
        formsNotice.setPadding(dp(12), dp(10), dp(12), dp(8));
        formsLimits = text(false);
        formsLimits.setId(R.id.i2p_connection_forms_limits);
        formsNotice.addView(formsLimits, block());
        formsScriptButton = button(R.string.native_forms_javascript, false);
        formsScriptButton.setId(R.id.i2p_connection_forms_script);
        formsScriptButton.setOnClickListener(view -> host.findViewById(R.id.native_forms_javascript).performClick());
        formsNotice.addView(formsScriptButton, block());
        formsNotice.setVisibility(View.GONE);
        final var formsSpacing = block();
        formsSpacing.topMargin = dp(8);
        disclosures.addView(formsNotice, formsSpacing);

        final MaterialButton cancel = host.findViewById(R.id.i2p_visit_cancel);
        cancel.setBackgroundTintList(ColorStateList.valueOf(host.getColor(
                zorro ? R.color.e_surface : R.color.b_surface)));

        final MaterialButton stop = host.findViewById(R.id.i2p_visit_stop);
        stop.setText(R.string.i2p_connection_stop_label);
        styleButton(stop, true);
        stop.setOnClickListener(view -> open(Page.STOP, view));
    }

    void optionsStatus(View anchor) {
        open(Page.FACTS, anchor);
    }

    void privacyDetails(View anchor) {
        open(Page.PRIVACY, anchor);
    }

    void scriptDetails(View anchor) {
        open(Page.SCRIPTS, anchor);
    }

    void update(I2pVisitPresentation.Panel next, List<ViewerChecklist.Row> rows, boolean specificReason) {
        // The shared viewer clock already carries motion during connection. Keep the
        // local indicator for the independent address check before the attempt.
        if (next.progress() && !next.elapsed().isEmpty())
            host.findViewById(R.id.i2p_visit_progress).setVisibility(View.GONE);
        panel = next;
        checks = rows;
        updateTask(specificReason);
        final View cancel = host.findViewById(R.id.i2p_visit_cancel);
        final boolean showCancel = next.cancelEnabled() || next.startEnabled() && next.tone() == I2pVisitPresentation.Tone.NEUTRAL;
        cancel.setEnabled(showCancel);
        cancel.setVisibility(showCancel ? View.VISIBLE : View.GONE);
        if (!specificReason) host.findViewById(R.id.i2p_visit_load_reason).setVisibility(View.GONE);
        final View load = host.findViewById(R.id.i2p_visit_load);
        load.setVisibility(next.startVisible() && !next.loadEnabled() && !specificReason ? View.GONE : View.VISIBLE);
        updatePhase(checkStatus, observedCheck());
        if (dialog != null) refresh();
    }

    void namingAction(boolean checking, int reason) {
        final boolean add = reason == R.string.i2p_address_missing;
        final boolean manual = reason == R.string.i2p_visit_naming_setup_required;
        final boolean refresh = reason == R.string.i2p_addresses_busy || reason == R.string.i2p_addresses_refresh
                || reason == R.string.i2p_visit_naming_unavailable || reason == R.string.i2p_names_corrupt
                || reason == R.string.i2p_first_use_blocked
                || reason == R.string.i2p_names_ambiguous || reason == R.string.i2p_names_close_failed;
        final MaterialButton start = host.findViewById(R.id.i2p_visit_start);
        setText(start, host.getText(add ? R.string.i2p_address_add : manual ? R.string.i2p_names_title
                : refresh ? R.string.i2p_names_refresh : R.string.i2p_visit_start));
        if (start.isEnabled()) {
            start.setIconResource(add || manual ? (zorro ? R.drawable.e_ic_key : R.drawable.b_ic_i2p)
                    : refresh ? (zorro ? R.drawable.e_ic_refresh : R.drawable.b_ic_refresh)
                    : zorro ? R.drawable.e_ic_play : R.drawable.b_ic_play);
        }
        if (checking || add || manual || refresh)
            host.findViewById(R.id.i2p_visit_load).setVisibility(View.GONE);
    }

    void setNavigationStarted(boolean started) {
        if (started == navigationStarted) return;
        navigationStarted = started;
        if (dialog != null && page == Page.OPTIONS) updateInspectOption();
        if (panel == null) return;
        final var reason = host.findViewById(R.id.i2p_visit_load_reason);
        updateTask(Boolean.TRUE.equals(reason.getTag(R.id.i2p_visit_load_reason)));
    }

    private void updateTask(boolean specificReason) {
        final int text = host.checkingStartAuthority() ? R.string.i2p_check_before_network
                : panel.retiring() ? R.string.i2p_connection_stopping_guide
                : panel.progress() ? R.string.i2p_connection_connecting_guide : R.string.i2p_connection_start_guide;
        setText(title, host.getText(panel.loadEnabled() ? R.string.i2p_connection_page_waiting
                : panel.retiring() ? R.string.i2p_connection_stopping : R.string.i2p_connection_title));
        setText(guide, panel.loadEnabled() ? panel.reason() : host.getText(text));
        intro.setVisibility(!navigationStarted && (!specificReason || panel.retiring()) ? View.VISIBLE : View.GONE);
    }

    private void open(Page requested, View anchor) {
        if (dialog != null) dismiss();
        returnFocus = anchor;
        final BottomSheetDialog sheet = new BottomSheetDialog(host);
        dialog = sheet;
        final LinearLayout frame = column();
        frame.setId(R.id.i2p_connection_sheet);
        frame.setBackground(shape(zorro ? R.color.e_surface_alt : R.color.b_surface,
                zorro ? R.color.e_outline : R.color.b_outline_variant, zorro ? 0 : 22));
        frame.setPadding(dp(16), dp(16), dp(16), dp(10));
        final TextView heading = text(true);
        frame.addView(heading, block());
        final ScrollView scroll = new ScrollView(host) {
            @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w, h, oldw, oldh);
                if (oldh > h && h > 0 && getScrollY() > 0) scrollBy(0, oldh - h);
            }
        };
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(8), 0, dp(6));
        body = column();
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        frame.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));
        final LinearLayout footer = column();
        frame.addView(footer, block());
        final MaterialButton close = button(R.string.visit_close, false);
        close.setId(R.id.i2p_connection_close);
        close.setOnClickListener(view -> sheet.dismiss());
        footer.addView(close, block());
        sheet.setContentView(frame);
        final View bottom = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (bottom != null) {
            bottom.setBackgroundColor(Color.TRANSPARENT);
            final var behavior = BottomSheetBehavior.from(bottom);
            final int available = host.getWindowManager().getCurrentWindowMetrics().getBounds().height();
            behavior.setMaxHeight(Math.round(available * .88f));
            behavior.setSkipCollapsed(true);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
        sheet.setOnDismissListener(ignored -> {
            if (dialog != sheet) return;
            dialog = null;
            if (returnFocus != null) returnFocus.post(this::restoreOpenerFocus);
        });
        showPage(requested, heading, footer, close);
        ScreenCapturePolicy.showDialog(sheet, host);
    }

    private void showPage(Page requested, TextView heading, LinearLayout footer, MaterialButton close) {
        page = requested;
        phase = facts = factsReason = null;
        scriptSummary = scriptNotice = null;
        scriptActionSlot = null;
        scriptActionLabel = -1;
        formsSection = formsActionSlot = null;
        formsState = null;
        formsActionLabel = 0;
        confirmStop = null;
        body.removeAllViews();
        final int title = switch (page) {
            case OPTIONS -> R.string.i2p_connection_options;
            case FACTS -> R.string.viewer_network_details;
            case CHECKS -> R.string.i2p_connection_checks;
            case PRIVACY -> R.string.i2p_connection_privacy;
            case SCRIPTS -> R.string.enable_javascript;
            case STOP -> R.string.i2p_visit_stop_title;
        };
        heading.setText(title);
        ViewCompat.setAccessibilityPaneTitle((View) body.getParent().getParent(), host.getText(title));
        final boolean stopping = page == Page.STOP;
        close.setText(stopping ? R.string.i2p_visit_cancel : R.string.visit_close);
        if (footer.getChildCount() > 1) footer.removeViewAt(0);
        switch (page) {
            case OPTIONS -> {
                final LinearLayout controls = optionsSection(R.string.debugger_page_controls);
                scriptSummary = option(controls, R.id.i2p_connection_scripts, R.string.enable_javascript, 0,
                        zorro ? R.drawable.e_ic_code : R.drawable.b_ic_code,
                        anchor -> showPage(Page.SCRIPTS, heading, footer, close));
                scriptSummary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                option(controls, R.id.i2p_connection_inspect, R.string.viewer_inspect, 0,
                        zorro ? R.drawable.e_ic_tune : R.drawable.b_ic_bug, anchor -> {
                            final View opener = returnFocus;
                            dismiss();
                            host.openInspectFromOptions(opener);
                        });
                updateInspectOption();

                final LinearLayout connection = optionsSection(R.string.settings_section_connection);
                final int count = host.namedAddressCount();
                final TextView names = option(connection, View.NO_ID, R.string.i2p_names_title,
                        R.string.i2p_visit_names_hint, zorro ? R.drawable.e_ic_key : R.drawable.b_ic_i2p, anchor -> {
                            dismiss();
                            host.openI2pNames();
                        });
                if (count >= 0) names.setText(host.getString(R.string.i2p_visit_names_count, count));
                option(connection, R.id.i2p_connection_facts, R.string.viewer_network_details,
                        R.string.i2p_connection_details_summary, zorro ? R.drawable.e_ic_info : R.drawable.b_ic_info,
                        anchor -> showPage(Page.FACTS, heading, footer, close));
            }
            case FACTS -> {
                final LinearLayout statusCard = column();
                statusCard.setBackground(shape(zorro ? R.color.e_surface_alt : R.color.b_primary_soft,
                        zorro ? R.color.e_outline_soft : R.color.b_outline_variant, zorro ? 3 : 14));
                statusCard.setPadding(dp(14), dp(12), dp(14), dp(12));
                phase = text(false);
                phase.setId(R.id.i2p_connection_phase);
                phase.setTypeface(phase.getTypeface(), Typeface.BOLD);
                phase.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                statusCard.addView(phase, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                factsReason = text(false);
                factsReason.setVisibility(View.GONE);
                final var reasonParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                reasonParams.topMargin = dp(6);
                statusCard.addView(factsReason, reasonParams);
                final var statusSpace = block();
                statusSpace.bottomMargin = dp(12);
                body.addView(statusCard, statusSpace);

                row(body, R.id.i2p_connection_checks, R.string.i2p_connection_checks, 0,
                        zorro ? R.drawable.e_ic_check : R.drawable.b_ic_check_circle,
                        anchor -> showPage(Page.CHECKS, heading, footer, close));

                final LinearLayout factsCard = column();
                factsCard.setBackground(shape(zorro ? R.color.e_surface : R.color.b_surface,
                        zorro ? R.color.e_outline_soft : R.color.b_outline_variant, zorro ? 3 : 14));
                factsCard.setPadding(dp(14), dp(14), dp(14), dp(14));
                facts = text(false);
                facts.setId(R.id.i2p_connection_facts_text);
                facts.setLineSpacing(0, 1.25f);
                factsCard.addView(facts, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                final var factsSpace = block();
                factsSpace.topMargin = dp(4);
                factsSpace.bottomMargin = dp(12);
                body.addView(factsCard, factsSpace);
            }
            case CHECKS -> {
                phase = addPhase();
                final LinearLayout list = column();
                list.setId(R.id.i2p_visit_checklist);
                list.setDividerDrawable(shape(zorro ? R.color.e_outline_soft : R.color.b_outline_variant, 0, 0));
                list.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
                body.addView(list, block());
            }
            case PRIVACY -> {
                message(body, R.string.i2p_visit_privacy_limits, true).setId(R.id.i2p_connection_privacy_full);
                body.addView(crypto.crab.app.purl.ui.WebDnsPicker.ordinaryVisitsAction(host), block());
                addScriptNotice();
            }
            case SCRIPTS -> scriptChoices();
            case STOP -> {
                final TextView scope = text(false);
                scope.setId(android.R.id.message);
                scope.setText(I2pVisitDialogs.stopMessage(host, zorro));
                scope.setBackground(shape(zorro ? R.color.e_bubble_stop : R.color.b_error_container,
                        zorro ? R.color.e_stop_border : R.color.b_error, zorro ? 3 : 12));
                scope.setPadding(dp(12), dp(10), dp(12), dp(10));
                body.addView(scope, block());
                confirmStop = button(R.string.i2p_connection_stop_label, true);
                if (!zorro) confirmStop.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
                confirmStop.setId(R.id.i2p_connection_confirm_stop);
                confirmStop.setOnClickListener(view -> {
                    dismiss();
                    host.stopI2pFromSheet();
                });
                footer.addView(confirmStop, 0, block());
            }
        }
        ((ScrollView) body.getParent()).scrollTo(0, 0);
        refreshScriptControls();
        refresh();
    }

    private void addScriptNotice() {
        scriptNotice = text(false);
        scriptNotice.setId(R.id.i2p_connection_script_notice);
        scriptNotice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(scriptNotice, block());
    }

    private void scriptChoices() {
        addScriptNotice();
        scriptActionSlot = column();
        // The row already owns its gap. An unavailable command leaves no empty row.
        body.addView(scriptActionSlot, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        formsSection = column();
        final var formsSpace = block();
        formsSpace.topMargin = dp(8);
        addSectionHeading(formsSection, R.string.forms_section_title);
        formsState = text(false);
        formsState.setId(R.id.i2p_connection_forms_state);
        formsState.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        formsSection.addView(formsState, block());
        formsActionSlot = column();
        formsSection.addView(formsActionSlot, block());
        body.addView(formsSection, formsSpace);
    }

    void refreshScriptControls() {
        final int scriptAction = host.scriptActionLabel();
        formsScriptButton.setVisibility(scriptAction == 0 ? View.GONE : View.VISIBLE);
        if (dialog != null) {
            if (scriptSummary != null) setText(scriptSummary, host.scriptStatus());
            if (scriptNotice != null) {
                final TextView currentNotice = host.findViewById(R.id.tor_javascript_notice);
                setText(scriptNotice, currentNotice.getText());
                scriptNotice.setVisibility(page == Page.PRIVACY || scriptAction == 0 ? View.VISIBLE : View.GONE);
            }
            if (scriptActionSlot != null && scriptActionLabel != scriptAction) {
                scriptActionLabel = scriptAction;
                scriptActionSlot.removeAllViews();
                if (scriptAction != 0) {
                    row(scriptActionSlot, R.id.i2p_connection_script_action, scriptAction, R.string.scripts_section_description,
                            zorro ? R.drawable.e_ic_code : R.drawable.b_ic_code, anchor -> {
                                if (dialog != null && anchor.getParent() == scriptActionSlot)
                                    host.activateScriptAction(scriptAction, this::dismiss);
                            });
                }
            }
        }
        refreshForms();
    }

    private void refreshForms() {
        final CharSequence limits = host.formsLimitation();
        setText(formsLimits, limits);
        final int noticeVisibility = limits.length() == 0 ? View.GONE : View.VISIBLE;
        if (formsNotice.getVisibility() != noticeVisibility) formsNotice.setVisibility(noticeVisibility);
        if (dialog == null || formsSection == null) return;

        formsSection.setVisibility(host.showsForms() ? View.VISIBLE : View.GONE);
        final TextView currentStatus = host.findViewById(R.id.native_forms_status);
        setText(formsState, currentStatus.getText());

        final int action = host.formsActionLabel();
        if (action != formsActionLabel) {
            formsActionLabel = action;
            // Replace the target when its command changes. A pending tap belongs to the old row.
            formsActionSlot.removeAllViews();
            row(formsActionSlot, R.id.i2p_connection_forms_action, action, 0,
                    zorro ? R.drawable.e_ic_file : R.drawable.b_ic_file, anchor -> {
                        if (formsSection != null && anchor.getParent() == formsActionSlot && formsSection.isShown())
                            host.activateFormsAction(action, this::dismiss);
                    });
        }
        formsActionSlot.getChildAt(0).setEnabled(host.formsActionEnabled());
    }

    private void refresh() {
        if (panel == null) return;
        if (phase != null) updatePhase(phase, page == Page.FACTS
                ? I2pVisitPresentation.plain(panel.stage()) : observedCheck());
        if (page == Page.CHECKS) {
            crypto.crab.app.purl.ui.web.ViewerPresentation.showChecklist(body, R.id.i2p_visit_checklist, checks,
                    zorro, false);
        }
        refreshConnectionFacts();
        if (confirmStop != null) confirmStop.setEnabled(panel.stopEnabled());
    }

    void refreshConnectionFacts() {
        if (dialog != null && panel != null) {
            if (factsReason != null) {
                final String reason = panel.reason();
                setText(factsReason, reason);
                factsReason.setVisibility(reason.isEmpty() ? View.GONE : View.VISIBLE);
            }
            if (facts != null) setText(facts, host.connectionFacts(panel));
        }
    }

    private String observedCheck() {
        return (checks == null || checks.isEmpty()) && panel.tone() == I2pVisitPresentation.Tone.NEUTRAL
                ? host.getString(R.string.i2p_connection_unchecked) : I2pVisitPresentation.plain(panel.stage());
    }

    private void updatePhase(TextView view, String state) {
        setText(view, state);
        if (view.getTag(R.id.i2p_connection_phase) == panel.tone()) return;
        view.setTag(R.id.i2p_connection_phase, panel.tone());
        final int tint = statusColors(view).forTone(panel.tone());
        view.setTextColor(tint);
        final var icon = host.getDrawable(toneIcon(panel.tone(), zorro)).mutate();
        icon.setTint(tint);
        icon.setBounds(0, 0, dp(16), dp(16));
        view.setCompoundDrawablesRelative(icon, null, null, null);
        view.setCompoundDrawablePadding(dp(6));
    }

    private TextView addPhase() {
        final TextView line = text(false);
        line.setId(R.id.i2p_connection_phase);
        line.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        line.setPadding(dp(8), dp(6), dp(8), dp(6));
        body.addView(line, block());
        return line;
    }

    private void updateInspectOption() {
        body.findViewById(R.id.i2p_connection_inspect).setVisibility(navigationStarted ? View.GONE : View.VISIBLE);
    }

    private void addSectionHeading(LinearLayout parent, int label) {
        final TextView heading = text(false);
        heading.setText(label);
        heading.setTypeface(heading.getTypeface(), Typeface.BOLD);
        heading.setAccessibilityHeading(true);
        parent.addView(heading, block());
    }

    private LinearLayout optionsSection(int label) {
        addSectionHeading(body, label);
        final LinearLayout group = column();
        final int border = zorro ? R.color.e_outline_soft : R.color.b_outline_variant;
        group.setBackground(shape(zorro ? R.color.e_surface : R.color.b_surface, border, zorro ? 3 : 14));
        group.setDividerDrawable(shape(border, 0, 0));
        group.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        final var spacing = block();
        spacing.bottomMargin = dp(16);
        body.addView(group, spacing);
        return group;
    }

    private TextView option(LinearLayout parent, int id, int label, int summary, int icon,
            java.util.function.Consumer<View> action) {
        return row(parent, id, label, summary, icon, action, true);
    }

    private TextView row(LinearLayout parent, int id, int label, int summary, int icon,
            java.util.function.Consumer<View> action) {
        return row(parent, id, label, summary, icon, action, false);
    }

    private TextView row(LinearLayout parent, int id, int label, int summary, int icon,
            java.util.function.Consumer<View> action, boolean grouped) {
        final LinearLayout target = new LinearLayout(host);
        target.setId(id);
        target.setMinimumHeight(dp(54));
        target.setGravity(Gravity.CENTER_VERTICAL);
        target.setPaddingRelative(dp(10), dp(8), dp(10), dp(8));
        if (!grouped) target.setBackground(shape(zorro ? R.color.e_surface : R.color.b_surface,
                zorro ? R.color.e_outline_soft : R.color.b_outline_variant, zorro ? 3 : 14));
        final var value = new android.util.TypedValue();
        if (host.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true) && value.resourceId != 0)
            target.setForeground(host.getDrawable(value.resourceId));
        target.setFocusable(true);
        target.setScreenReaderFocusable(true);
        target.setOnClickListener(action::accept);
        ViewCompat.setAccessibilityDelegate(target, new androidx.core.view.AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,
                    androidx.core.view.accessibility.AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        final var config = host.getResources().getConfiguration();
        final boolean showBadge = !grouped || config.screenWidthDp > 360 || config.fontScale < 1.5f;
        if (showBadge) {
            final ImageView badge = new ImageView(host);
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            badge.setImageResource(icon);
            badge.setColorFilter(host.getColor(zorro ? R.color.e_primary : R.color.b_primary));
            badge.setBackground(shape(zorro ? R.color.e_signal : R.color.b_primary_soft,
                    zorro ? R.color.e_outline_soft : 0, zorro ? 3 : 18));
            badge.setPadding(dp(8), dp(8), dp(8), dp(8));
            target.addView(badge, new LinearLayout.LayoutParams(dp(36), dp(36)));
        }
        final LinearLayout copy = column();
        final var center = new LinearLayout.LayoutParams(0, -2, 1);
        if (showBadge) center.setMarginStart(dp(12));
        center.setMarginEnd(dp(8));
        target.addView(copy, center);
        final TextView title = text(false);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setText(label);
        copy.addView(title);
        final TextView detail = text(false);
        detail.setTextAppearance(zorro ? R.style.E_Purl_Text_Small : R.style.B_Text_Secondary);
        if (summary != 0) {
            detail.setText(summary);
            copy.addView(detail);
        } else if (label == R.string.enable_javascript) copy.addView(detail);
        final ImageView chevron = new ImageView(host);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        chevron.setImageResource(zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s);
        chevron.setColorFilter(host.getColor(zorro ? R.color.e_primary : R.color.b_primary));
        target.addView(chevron, new LinearLayout.LayoutParams(dp(20), dp(20)));
        parent.addView(target, grouped ? new LinearLayout.LayoutParams(-1, -2) : block());
        return detail;
    }

    private TextView message(LinearLayout parent, int label, boolean warning) {
        final TextView words = text(false);
        words.setText(label);
        if (!zorro) {
            words.setPadding(dp(2), dp(4), dp(2), dp(4));
            parent.addView(words, block());
            return words;
        }
        final boolean stacked = host.getResources().getConfiguration().fontScale >= 1.3f
                || host.getResources().getConfiguration().screenWidthDp < 360;
        final LinearLayout pair = new LinearLayout(host);
        pair.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        pair.setGravity(Gravity.CENTER);
        final ImageView portrait = new ImageView(host);
        portrait.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        portrait.setImageResource(warning ? R.drawable.e_i2p_portrait_warning : R.drawable.e_i2p_portrait_info);
        pair.addView(portrait, new LinearLayout.LayoutParams(dp(56), dp(62)));
        final int ink = warning ? R.color.e_on_signal : R.color.e_speech_neutral_ink;
        words.setTextColor(host.getColor(ink));
        words.setBackgroundResource(warning
                ? stacked ? R.drawable.e_bg_bubble_limit_top : R.drawable.e_bg_bubble_limit
                : stacked ? R.drawable.e_i2p_neutral_bubble_top : R.drawable.e_i2p_neutral_bubble);
        words.setPadding(dp(stacked ? 12 : 21), dp(stacked ? 18 : 10), dp(12), dp(10));
        pair.addView(words, new LinearLayout.LayoutParams(stacked ? -1 : 0, -2, stacked ? 0 : 1));
        parent.addView(pair, block());
        return words;
    }

    private MaterialButton button(int label, boolean danger) {
        final MaterialButton button = new MaterialButton(host);
        button.setText(label);
        styleButton(button, danger);
        return button;
    }

    private void styleButton(MaterialButton button, boolean danger) {
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setCornerRadius(dp(zorro ? 3 : 24));
        final int accent = danger ? zorro ? R.color.e_stop_border : R.color.b_error
                : zorro ? R.color.e_primary : R.color.b_primary;
        button.setTextColor(host.getColor(accent));
        button.setIconTint(ColorStateList.valueOf(host.getColor(accent)));
        button.setBackgroundTintList(ColorStateList.valueOf(host.getColor(zorro ? R.color.e_surface : R.color.b_surface)));
        button.setStrokeColor(ColorStateList.valueOf(host.getColor(danger ? accent
                : zorro ? R.color.e_outline : R.color.b_primary)));
        button.setStrokeWidth(dp(danger ? 2 : 1));
    }

    private TextView text(boolean heading) {
        final TextView label = new TextView(host);
        label.setTextAppearance(zorro ? heading ? R.style.E_Purl_Text_Section : R.style.E_Purl_Text_Body
                : heading ? R.style.B_Text_TitleSmall : R.style.B_Text_Body);
        if (heading) {
            label.setAccessibilityHeading(true);
            label.setTextColor(host.getColor(zorro ? R.color.e_primary : R.color.b_primary));
            if (zorro) label.setTypeface(label.getTypeface(), Typeface.BOLD_ITALIC);
        }
        label.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        return label;
    }

    private LinearLayout column() {
        final LinearLayout layout = new LinearLayout(host);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout.LayoutParams block() {
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        return params;
    }

    private GradientDrawable shape(int fill, int border, int radius) {
        final GradientDrawable shape = new GradientDrawable();
        shape.setColor(host.getColor(fill));
        shape.setCornerRadius(dp(radius));
        if (border != 0) shape.setStroke(dp(1), host.getColor(border));
        else shape.setSize(-1, dp(1));
        return shape;
    }

    private int dp(int size) { return Math.round(size * host.getResources().getDisplayMetrics().density); }

    private I2pVisitPresentation.RouteColors statusColors(TextView caption) {
        // The inline row and the later Checks and Facts sheets can be built on opposite
        // sides of WebView startup. Match the actual solid fill already on this surface.
        for (var parent = caption.getParent(); parent instanceof View view; parent = view.getParent()) {
            if (view.getBackground() instanceof GradientDrawable shape && shape.getColor() != null) {
                final int fill = shape.getColor().getDefaultColor();
                if (Color.alpha(fill) == 255)
                    return androidx.core.graphics.ColorUtils.calculateLuminance(fill) < .5 ? darkStatus : lightStatus;
            }
        }
        return host.presentation().dark() ? darkStatus : lightStatus;
    }

    static int toneIcon(I2pVisitPresentation.Tone tone, boolean zorro) {
        return switch (tone) {
            case NEUTRAL -> zorro ? R.drawable.e_ic_remove : R.drawable.b_ic_remove_circle_s;
            case PENDING -> zorro ? R.drawable.e_ic_wait : R.drawable.b_ic_hourglass_s;
            case READY -> zorro ? R.drawable.e_ic_check : R.drawable.b_ic_check_circle_s;
            case OFF -> zorro ? R.drawable.e_ic_stop : R.drawable.b_ic_stop_s;
        };
    }

    private static void setText(TextView target, CharSequence value) {
        if (!android.text.TextUtils.equals(target.getText(), value)) target.setText(value);
    }

    void restoreOpenerFocus() {
        if (dialog != null || returnFocus == null || !host.hasWindowFocus()) return;
        final View anchor = returnFocus;
        returnFocus = null;
        if (!anchor.isShown() || !anchor.isAttachedToWindow()) return;
        anchor.requestFocus();
        anchor.performAccessibilityAction(
                android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
    }

    void dismiss() {
        returnFocus = null;
        if (dialog != null) dialog.dismiss();
    }
}
