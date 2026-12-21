package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.constraintlayout.helper.widget.Flow;

import crypto.crab.app.purl.R;

/**
 * Presentation-only viewer scene binding shared by {@link WebActivity}, {@code I2pVisitActivity} and the host
 * fixtures. It reads and writes views only: it has no route, renderer, consent, lease or request authority, never
 * moves or recreates the WebView, and a fixture that calls it grants no native readiness.
 *
 * <p>Viewport contract: the stage between header and task bar holds a bounded notices scroller and the page body.
 * While a page is displayed the scroller takes at most {@link #PAGE_SHARE} of that stage; while a state panel
 * (connecting, blocked, Load pending, I2P controls, archive recovery) owns the screen and no page exists, the
 * scroller takes the whole stage and the empty page body is not reserved.
 */
public final class ViewerPresentation {
    public static final float PAGE_SHARE = 0.45f, PAGE_SHARE_LARGE = 0.60f, PAGE_SHARE_DENSE = 0.95f, PAGE_SHARE_SHORT = 0.55f, PAGE_SHARE_PANE = 0.68f, SHEET_SHARE = 0.5f, PAGE_SHARE_FAILED = 0.75f;
    private static final int MINIMUM_DP = 96;
    static final float IMPORT_ENTRY_NOTICE_SHARE = 0.5f;
    /** Zorro's {@code screen_viewer_largetext} variant starts here: one-word status line and a one-row icon dock. */
    public static final float LARGEST_TEXT = 1.5f;

    private ViewerPresentation() { }

    public enum Scene { PAGE, STATE }

    /** Immutable allocation decision; pure, so it is unit-testable without views. */
    public record Plan(Scene scene, float noticeShare, boolean bodyVisible, boolean closeVisible) { }

    public static Plan plan(boolean pageDisplayed, boolean statePanelShown, boolean sheetOpen) {
        final boolean state = statePanelShown && !pageDisplayed;
        if (!state) return new Plan(Scene.PAGE, PAGE_SHARE, true, false);
        return new Plan(Scene.STATE, sheetOpen ? SHEET_SHARE : 1f, sheetOpen, true);
    }

    /** The phone Details sheet borrows the recovery bar's space (and the one existing Tor checklist when Details has no own route-checks slot). */
    static final class BlockedTorDetails {
        private final LinearLayout details, checklist;
        private final ViewGroup originalParent;
        private final int originalIndex, originalBarVisibility;
        private final ViewGroup.LayoutParams originalLayout;
        private final View recoveryBar;
        private final DockArrangement dock;
        private final boolean zorro, movedChecklist;

        BlockedTorDetails(View root) {
            details = root.findViewById(R.id.viewer_network_details);
            checklist = root.findViewById(R.id.viewer_checklist);
            movedChecklist = root.findViewById(R.id.viewer_details_route_checks) == null && checklist != null;
            originalParent = movedChecklist ? (ViewGroup) checklist.getParent() : null;
            originalIndex = movedChecklist ? originalParent.indexOfChild(checklist) : -1;
            originalLayout = movedChecklist ? checklist.getLayoutParams() : null;
            recoveryBar = root.findViewById(R.id.viewer_state_bar);
            originalBarVisibility = recoveryBar.getVisibility();
            dock = root.findViewById(R.id.viewer_task_bar).getTag(R.id.viewer_task_bar) instanceof DockArrangement prior
                    ? prior : null;
            zorro = zorro(root);

            if (movedChecklist) {
                originalParent.removeView(checklist);
                details.addView(checklist, 0, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                if (zorro) applyBlockedTorChecklistInk(checklist, true);
            }
            if (dock != null) dock.coverRecoveryBar(recoveryBar);
            recoveryBar.setVisibility(View.GONE);
            root.findViewById(R.id.viewer_details_scroll).scrollTo(0, 0);
        }

        void restore() {
            if (movedChecklist) {
                if (zorro) applyBlockedTorChecklistInk(checklist, false);
                details.removeView(checklist);
                originalParent.addView(checklist, originalIndex, originalLayout);
            }
            recoveryBar.setVisibility(originalBarVisibility);
            if (dock != null) dock.coverRecoveryBar(null);
        }
    }

    /** A side pane needs room for a useful page beside it; otherwise use the existing phone-style overlay. */
    static void arrangeDetailsPane(View root) {
        if (root.findViewById(R.id.nym_debug_view_switch) != null) return;
        final var compact = InspectorWorkspace.find(root);
        if (compact != null && compact.arrange()) return;
        final View stage = root.findViewById(R.id.viewer_stage), sheet = root.findViewById(R.id.viewer_details_sheet);
        if (stage == null || sheet == null || !(stage.getLayoutParams() instanceof androidx.constraintlayout.widget.ConstraintLayout.LayoutParams page)
                || !(sheet.getLayoutParams() instanceof androidx.constraintlayout.widget.ConstraintLayout.LayoutParams panel)) return;
        final float density = root.getResources().getDisplayMetrics().density;
        final int available = root.getWidth() > 0 ? root.getWidth() : Math.round(root.getResources().getConfiguration().screenWidthDp * density);
        final int pane = Math.round(400 * density);
        final float reading = root.findViewById(R.id.native_forms_status) instanceof TextView status ? 12 * status.getTextSize() : 0;
        final boolean side = available - pane >= Math.max(320 * density, reading);
        final int end = side ? R.id.viewer_details_sheet : androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET;
        if (page.endToStart != end || panel.width != (side ? pane : 0)) {
            page.endToStart = end;
            page.endToEnd = side ? androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET : androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
            panel.width = side ? pane : 0;
            panel.startToStart = side ? androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET : androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
            // Full-height overlay in intermediate windows; ordinary phones keep their bottom sheet's natural height.
            if (root.getResources().getConfiguration().screenWidthDp >= 600) panel.height = 0;
            stage.setLayoutParams(page); sheet.setLayoutParams(panel);
        }
        final boolean covered = !side && sheet.getVisibility() == View.VISIBLE;
        if (!(stage.getTag(R.id.viewer_details_sheet) instanceof Integer)) stage.setTag(R.id.viewer_details_sheet,stage.getImportantForAccessibility());
        final int importance = covered ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : (Integer)stage.getTag(R.id.viewer_details_sheet);
        if(stage.getImportantForAccessibility()!=importance)stage.setImportantForAccessibility(importance);
    }

    /** Reads the visible state panels from the views the controllers already maintain. */
    public static Plan observe(View root, boolean pageDisplayed) {
        final boolean panel = shown(root, R.id.tor_connection_panel) || shown(root, R.id.tor_connection_message)
                || shown(root, R.id.tor_javascript_panel)
                || shown(root, R.id.archive_recovery_panel) || shown(root, R.id.i2p_controls_container);
        final Plan plan = plan(pageDisplayed, panel, shown(root, R.id.viewer_details_sheet));
        // The I2P panel's own Cancel/Load bar and the header close already leave the visit; a second Close would only duplicate them.
        return shown(root, R.id.i2p_controls_container) ? new Plan(plan.scene(), plan.noticeShare(), plan.bodyVisible(), false) : plan;
    }

    private static boolean shown(View root, int id) {
        View view = root.findViewById(id);
        if (view == null) return false;
        for (; view != null && view != root; view = view.getParent() instanceof View parent ? parent : null)
            if (view.getVisibility() != View.VISIBLE) return false;
        return true;
    }

    /**
     * Notice share while a page is displayed: large text, and a landscape/short screen, get more of the stage because the same
     * notices wrap to more lines or the stage is shorter. The share is only a cap; short notices take what they need. At large text
     * it leaves at least 40% of the stage to the page (round 9: it was 0.92, which left 9-22%); a notice that does not fit under the cap
     * is wholly below the fold and reached by scrolling the window ({@link ShareScrollView#setSnap}).
     */
    public static float pageShare(Context context) {
        final var configuration = context.getResources().getConfiguration();
        // 320x480 at 200%: the status pills and the complete lead sentence alone need about 93% of the stage (a measured limit, no page strip is left).
        if (dense(context)) return PAGE_SHARE_DENSE;
        if (configuration.fontScale >= 1.3f) return PAGE_SHARE_LARGE;
        return configuration.screenHeightDp < 700 ? PAGE_SHARE_SHORT : PAGE_SHARE;
    }

    /**
     * Beside an open wide Inspect/Details side pane the stage is narrower, so its notices need more of the height to keep their
     * commands whole; on a phone the sheet covers the stage and the ordinary share applies.
     */
    public static float pageShare(View root) {
        float base = pageShare(root.getContext());
        // A page that failed to load has no content for the page strip to show: at large text the status pills, its reason lines and the
        // compact DNS warning (which must stay wholly drawn) take what they need instead of cutting the warning off below the first window.
        final View page = root.findViewById(R.id.viewer_page_summary);
        if (page != null && page.getTag(R.id.viewer_page_summary) == ViewerPageState.Outcome.FAILED
                && root.getResources().getConfiguration().fontScale >= 1.3f) base = Math.max(base, PAGE_SHARE_FAILED);
        return root.findViewById(R.id.viewer_stage) != null && root.findViewById(R.id.viewer_stage).getLayoutParams() instanceof androidx.constraintlayout.widget.ConstraintLayout.LayoutParams lp
                && lp.endToStart == R.id.viewer_details_sheet && shown(root, R.id.viewer_details_sheet)
                ? Math.max(base, PAGE_SHARE_PANE) : base;
    }

    /**
     * While the import entry is the pane's content (no snapshot displayed yet) the notices may take at most half the stage, so the
     * entry's choose command keeps a first-frame place at large text and on a 320x480 screen; longer notices scroll in their window.
     */
    static float importEntryCap(View root) {
        final View page = root.findViewById(R.id.activity_web_view);
        return shown(root, R.id.open_archive) && !shown(root, R.id.archive_form_recovery)
                && (page == null || page.getVisibility() != View.VISIBLE) ? IMPORT_ENTRY_NOTICE_SHARE : Float.MAX_VALUE;
    }

    public static void apply(View root, Plan plan) {
        apply(root, plan, false, false);
    }

    static void apply(View root, Plan plan, boolean formsRecovery, boolean compactRecovery) {
        arrangeDetailsPane(root);
        final var notices = (ShareScrollView) root.findViewById(R.id.viewer_notices);
        final float density = root.getResources().getDisplayMetrics().density;
        final var inspector = InspectorWorkspace.find(root);
        final boolean preparingI2p = plan.scene() == Scene.STATE && inspector != null && inspector.showingI2pPreparation();
        final float share = preparingI2p ? 1f
                : plan.scene() != Scene.PAGE ? plan.noticeShare() : Math.min(pageShare(root), importEntryCap(root));
        notices.setShare(share, Math.round(MINIMUM_DP * density));
        // A displayed page: the window ends between notices/rows, never through a button row. Not on a 320x480@200% screen, where the page
        // has no strip anyway and the cut must keep the (long) lead visible at the top of the window instead of dropping it below the fold.
        notices.setSnap(plan.scene() == Scene.PAGE && !dense(root.getContext()));
        setVisible(root.findViewById(R.id.viewer_body), !preparingI2p && plan.bodyVisible());
        // Over a state scene there is no page to show: the sheet floats on the stage instead of on an empty white page pane.
        setVisible(root.findViewById(R.id.viewer_page_pane), plan.scene() == Scene.PAGE);
        final View close = root.findViewById(R.id.viewer_close);
        if (close != null) setVisible(close, plan.closeVisible()
                && (!formsRecovery || !shown(root, R.id.back_arrow)));
        fitRecoveryAction(root.findViewById(R.id.tor_retry), compactRecovery);
        arrangeStateBar(root);
        arrangeFormsNotice(root);
        arrangeNoticeOrder(root, plan);
        syncPrivacyDetails(root);
        placeNetworkPanel(root);
        arrangeI2pFacts(root);
        arrangeStatusBand(root);
        arrangeImportEntry(root, plan);
        syncInspectorBar(root);
        syncRequestCount(root);
        if (inlinePromptShown(root)) { arrangePromptActions(root); revealInlinePrompt(root); }
        decorateBlocked(root, plan, false);
        for (final int id : new int[] {R.id.viewer_vpn_compact, R.id.viewer_dns_compact, R.id.viewer_webrtc_compact})
            if (root.findViewById(id) instanceof TextView check) hangingIndent(check);
    }

    /** The process cannot display a page or snapshot. Reuse the themed error and Close from the viewer. */
    static void showProviderFailure(View root) {
        final View sheet = root.findViewById(R.id.viewer_details_sheet);
        if (sheet.getVisibility() == View.VISIBLE) {
            // Detach an open Inspector before hiding the ordinary notices and dock it reconciles.
            sheet.setVisibility(View.GONE);
            arrangeDetailsPane(root);
        }
        final var strip = PrivateViewerStatusStrip.find(root);
        if (strip != null) strip.hideForProviderFailure();
        final View failurePanel = root.findViewById(R.id.tor_connection_panel);
        final ViewGroup noticeColumn = (ViewGroup) failurePanel.getParent();
        for (int i = 0; i < noticeColumn.getChildCount(); i++) {
            final View notice = noticeColumn.getChildAt(i);
            setVisible(notice, notice == failurePanel);
        }
        for (int id : new int[]{R.id.viewer_body, R.id.viewer_task_bar_wrap, R.id.viewer_network_details,
                R.id.advanced_layout, R.id.viewer_network_panel, R.id.viewer_url_chevron,
                R.id.tor_retry, R.id.tor_load_page, R.id.viewer_cancel_loading, R.id.viewer_checklist,
                R.id.viewer_state_details, R.id.web_url}) {
            setVisible(root.findViewById(id), false);
        }
        final View header = root.findViewById(R.id.viewer_header_text);
        if (header.getTag(R.id.viewer_host_title) instanceof String
                && root.findViewById(R.id.viewer_host_title) instanceof ViewerUrlTextView title
                && title.getEllipsize() != null) {
            // The offline entry title is prose, so let it wrap at the existing text size.
            title.wrapUpTo(1);
            title.setKind(ViewerUrlBreaks.Kind.URL);
            title.setSingleLine(false);
            title.setMaxLines(3);
            title.setEllipsize(null);
            title.setHorizontallyScrolling(false);
        }
        if (header.isClickable()) {
            header.setOnClickListener(null);
            header.setClickable(false);
            header.setFocusable(false);
            header.setStateDescription(null);
            header.setContentDescription(null);
        }
        root.findViewById(R.id.open_archive).setEnabled(false);
        root.findViewById(R.id.archive_choose_visual).setEnabled(false);
        final View close = root.findViewById(R.id.viewer_close);
        close.setFocusable(true);
        setVisible(close, true);
        final var notices = (ShareScrollView) root.findViewById(R.id.viewer_notices);
        final float density = root.getResources().getDisplayMetrics().density;
        notices.setShare(1f, Math.round(MINIMUM_DP * density));
        notices.setSnap(false);
        final View message = root.findViewById(R.id.tor_connection_message);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        changed(message, root.getContext().getString(R.string.viewer_provider_start_failed));
        setVisible(message, true);
        arrangeStateBar(root);
        decorateBlocked(root, plan(false, true, false), true);
    }

    /**
     * The import entry lives in the page pane and (as in the original) stays beside a displayed snapshot, so only the empty pane shows
     * the illustration, instruction, limits and card; beside a page it shrinks to the choose command. Views only; the click owner is unchanged.
     * The illustration (B's folder disc, E's calm mascot) is dropped only when the whole entry would not fit the pane WITH it: the decision
     * compares the laid-out content, counting the illustration whether or not it is drawn now, with the pane, so it never flaps and a
     * pane that can hold it always draws it (a 411x891 phone does; a 320x480 screen at 200% text scrolls the entry instead).
     */
    static void arrangeImportEntry(View root, Plan plan) {
        final View page = root.findViewById(R.id.activity_web_view);
        final boolean entry = !shown(root, R.id.archive_form_recovery)
                && (page == null || page.getVisibility() != View.VISIBLE);
        if (shown(root, R.id.archive_panel)) snapshotControls(root, !entry);
        for (final int id : new int[] {R.id.archive_import_intro, R.id.archive_import_limits, R.id.archive_import_note, R.id.archive_import_note_row})
            setVisible(root.findViewById(id), entry);
        final View pane = root.findViewById(R.id.viewer_page_pane), deco = root.findViewById(R.id.archive_import_deco);
        final View scroll = root.findViewById(R.id.open_archive);
        boolean fits = true;
        if (entry && deco != null && scroll instanceof android.widget.ScrollView sv && sv.getChildCount() > 0 && pane != null
                && pane.getHeight() > 0 && sv.getChildAt(0).getHeight() > 0) {
            final float density = root.getResources().getDisplayMetrics().density;
            final int illustration = deco.getLayoutParams().height + Math.round(12 * density);
            final int needed = sv.getChildAt(0).getHeight() + (deco.getVisibility() == View.VISIBLE ? 0 : illustration)
                    + sv.getPaddingTop() + sv.getPaddingBottom();
            fits = needed <= pane.getHeight();
        }
        setVisible(deco, entry && fits);
        final View card = root.findViewById(R.id.archive_import_card);
        if (card != null) {
            if (entry) card.setBackgroundResource(R.drawable.b_bg_dashed); else card.setBackground(null);
        }
    }

    /** Keep the loaded page clear and put its replacement-file action in the existing dock. */
    private static void snapshotControls(View root, boolean displayed) {
        setVisible(root.findViewById(R.id.open_archive), !displayed);
        final View open = root.findViewById(R.id.add_address);
        setVisible(open, displayed);
        if (open != null) {
            CharSequence description = root.getContext().getText(R.string.archive_choose_file);
            open.setContentDescription(description);
            if (open.getTooltipText() != null) open.setTooltipText(description);
        }
        if (root.findViewById(R.id.add_address_label) instanceof TextView label) {
            final CharSequence text = root.getContext().getText(R.string.onion_route_open);
            if (!android.text.TextUtils.equals(label.getText(), text)) {
                label.setText(text);
                if (root.findViewById(R.id.viewer_task_bar) instanceof LinearLayout dock) fitDockLabels(root, dock);
            }
        }
        if (root.findViewById(R.id.add_address_icon) instanceof android.widget.ImageView icon) {
            final int resource = zorro(root) ? R.drawable.e_ic_folder : R.drawable.b_ic_folder;
            if (!Integer.valueOf(resource).equals(icon.getTag(R.id.add_address_icon))) {
                icon.setImageResource(resource);
                icon.setTag(R.id.add_address_icon, resource);
            }
        }
        setVisible(root.findViewById(R.id.archive_snapshot_notice), !displayed);
        // Clear has no offline status band; keep the concise safety summary visible.
        setVisible(root.findViewById(R.id.archive_snapshot_brief), displayed);
        setVisible(root.findViewById(R.id.archive_links_status), !displayed);
        setVisible(root.findViewById(R.id.archive_snapshot_details), displayed);
        if (root.findViewById(R.id.archive_links) instanceof com.google.android.material.button.MaterialButton links) {
            if (displayed && links.isEnabled() && links.getIcon() != null) links.setIcon(null);
            else if (!displayed && links.isEnabled() && links.getIcon() == null)
                links.setIconResource(zorro(root) ? R.drawable.e_ic_link : R.drawable.b_ic_link);
        }
    }

    /** The disabled-to-enabled Links transition must restore the same outlined face as Details. */
    static void restoreSnapshotLinkFace(View root) {
        final View links = root.findViewById(R.id.archive_links), details = root.findViewById(R.id.archive_snapshot_details);
        if (links == null || !links.isEnabled() || details == null || details.getBackground() == null) return;
        final Drawable.ConstantState state = details.getBackground().getConstantState();
        if (state != null) links.setBackground(state.newDrawable(root.getResources()).mutate());
        View page = root.findViewById(R.id.activity_web_view);
        if (page != null && page.getVisibility() == View.VISIBLE
                && links instanceof com.google.android.material.button.MaterialButton button) button.setIcon(null);
    }

    /**
     * A check line that starts with a state glyph ("△ WebRTC leak: Not tested") keeps its wrapped lines under the text, not
     * under the glyph. Presentation only: the characters, the live region and the localized string are unchanged.
     */
    public static void hangingIndent(TextView view) {
        final CharSequence text = view.getText();
        if (text.length() < 3 || Character.isLetterOrDigit(text.charAt(0)) || text.charAt(1) != ' ') return;
        if (text instanceof android.text.Spanned spanned
                && spanned.getSpans(0, text.length(), android.text.style.LeadingMarginSpan.class).length > 0) return;
        final int indent = Math.round(android.text.Layout.getDesiredWidth(text, 0, 2, view.getPaint()));
        final var hanging = new android.text.SpannableString(text);
        hanging.setSpan(new android.text.style.LeadingMarginSpan.Standard(0, indent), 0, hanging.length(),
                android.text.Spanned.SPAN_INCLUSIVE_INCLUSIVE | android.text.Spanned.SPAN_PARAGRAPH);
        view.setText(hanging);
    }

    /**
     * Over a state scene (connecting, blocked, I2P controls, archive recovery) the state's own facts and reason come first and the
     * standing DNS warning and forms notice follow them; over a page they keep their layout order above the state panels. Only the
     * children's order within their parent changes: ids, text, listeners and each notice's visibility rule belong to the Activity.
     * Idempotent.
     */
    static void arrangeNoticeOrder(View root, Plan plan) {
        final View banner = root.findViewById(R.id.tor_privacy_banner);
        final View dns = banner == null ? root.findViewById(R.id.tor_privacy_notice) : banner;
        final View forms = root.findViewById(R.id.native_forms_notice);
        final View panel = root.findViewById(R.id.tor_connection_panel), anchor = root.findViewById(R.id.archive_panel);
        final View after = root.findViewById(R.id.request_body_inspection_notice);
        if (dns == null || forms == null || panel == null || anchor == null || after == null
                || !(dns.getParent() instanceof android.view.ViewGroup parent) || forms.getParent() != parent
                || panel.getParent() != parent || anchor.getParent() != parent || after.getParent() != parent) return;
        final boolean state = plan.scene() == Scene.STATE;
        if (state == parent.indexOfChild(dns) > parent.indexOfChild(anchor)) return;
        parent.removeView(dns);
        parent.removeView(forms);
        if (state) {
            parent.addView(dns);
            parent.addView(forms);
        } else {
            parent.addView(dns, parent.indexOfChild(panel));
            parent.addView(forms, parent.indexOfChild(after));
        }
    }

    /**
     * Zorro keeps the masthead status band in the fixed header, as its template does. On a short screen at large text a Direct
     * viewer's three compact checks would make that header more than half of the screen, so the whole panel (children and ids
     * untouched; visibility stays the Activity's) is carried by the notices scroller there instead. Idempotent.
     */
    static void placeNetworkPanel(View root) {
        if (root.findViewById(R.id.nym_viewer_status_strip) != null
                || PrivateViewerStatusStrip.find(root) != null) return;
        final View panel = root.findViewById(R.id.viewer_network_panel);
        if (panel == null || !(panel.getParent() instanceof android.view.ViewGroup now)) return;
        final boolean zorro = zorro(root);
        final boolean inScroller = dense(root.getContext());
        final View notices = root.findViewById(R.id.viewer_notices), top = root.findViewById(R.id.viewer_top);
        if (!(notices instanceof android.view.ViewGroup scroller) || !(scroller.getChildAt(0) instanceof LinearLayout content) || !(top instanceof LinearLayout header)) return;
        final android.view.ViewGroup target = inScroller ? content : header;
        if (now == target) return;
        final float density = root.getResources().getDisplayMetrics().density;
        now.removeView(panel);
        target.addView(panel, inScroller ? 0 : target.getChildCount(), new LinearLayout.LayoutParams(-1, -2));
        if (!zorro) {
            // Clear (B DESIGN, viewer): the route, page and scripts pills share the header's tonal region, so an open Inspect/Details sheet,
            // which starts below the header, never covers them. The Direct viewer's three check pills are notices: they stay in the notices
            // window (a Direct row of three could not be allowed to grow the header past its bound). A short screen at large text keeps all of
            // it in the notices window instead.
            final int gutter = root.getResources().getDimensionPixelSize(R.dimen.b_gutter);
            final int side = inScroller ? 0 : gutter;
            panel.setPaddingRelative(side, Math.round((inScroller ? 8 : 0) * density), side, Math.round((inScroller ? 0 : 8) * density));
            final View checks = root.findViewById(R.id.viewer_direct_checks);
            if (checks != null && checks.getParent() instanceof android.view.ViewGroup owner && panel instanceof LinearLayout box) {
                if (!inScroller && owner == box) {
                    box.removeView(checks);
                    content.addView(checks, 1); // right after the (now relocated) pills' old place: first notice in the window
                } else if (inScroller && owner == content) {
                    content.removeView(checks);
                    box.addView(checks);
                }
            }
            return;
        }
        panel.setBackgroundResource(inScroller ? R.drawable.e_bg_header : 0);
        final int side = Math.round((inScroller ? 16 : 8) * density);
        panel.setPaddingRelative(side, Math.round((inScroller ? 6 : 2) * density), side, Math.round((inScroller ? 14 : 2) * density));
    }

    /**
     * The standing Tor/I2P DNS warning in its approved compact form (SPEC U-3.7): one complete localized lead sentence with a
     * chevron that opens the existing Network details command, where the COMPLETE unchanged warning is also drawn
     * ({@code viewer_privacy_full}); the notice's description is the complete warning, so nothing is withheld from accessibility.
     * The Activity keeps owning the notice's visibility rule; this writes text, description, the forwarding click and the icon.
     * Idempotent.
     */
    public static void showPrivacy(View root, int lead, int full) {
        if (!(root.findViewById(R.id.tor_privacy_notice) instanceof TextView notice)) return;
        final Context c = root.getContext();
        final String fullText = c.getString(full);
        if (notice instanceof TorWarningLead torLead) torLead.setLead(c.getText(lead));
        else changed(notice, c.getString(lead));
        if (!fullText.contentEquals(notice.getContentDescription() == null ? "" : notice.getContentDescription())) notice.setContentDescription(fullText);
        changed(root.findViewById(R.id.viewer_privacy_full), fullText);
        if (c.getResources().getConfiguration().fontScale >= 1.3f) {
            // The user's text size and the layout's 13sp base are kept; only the band's vertical padding tightens (the 48dp target stays).
            final int vertical = Math.round(4 * c.getResources().getDisplayMetrics().density);
            notice.setPaddingRelative(notice.getPaddingStart(), vertical, notice.getPaddingEnd(), vertical);
        }
        notice.setMinHeight(Math.round(48 * c.getResources().getDisplayMetrics().density));
        notice.setGravity(android.view.Gravity.CENTER_VERTICAL);
        // A long localized word breaks at a syllable with a hyphen (like the dock and inspector), and lines fill the width instead of balancing short.
        if (!(notice instanceof TorWarningLead torLead) || !torLead.isCompact()) {
            notice.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
            notice.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        }
        final Drawable[] now = notice.getCompoundDrawablesRelative();
        if (now[2] == null) {
            final Drawable chevron = c.getDrawable(zorro(root) ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s);
            if (chevron != null) { chevron.setAutoMirrored(true); notice.setCompoundDrawablesRelativeWithIntrinsicBounds(now[0], null, chevron, null); }
        }
        final View toggle = root.findViewById(R.id.viewer_network_details_toggle);
        notice.setClickable(toggle != null);
        notice.setFocusable(toggle != null);
        if (toggle != null && notice.getTag(R.id.tor_privacy_notice) == null) {
            notice.setTag(R.id.tor_privacy_notice, Boolean.TRUE);
            notice.setOnClickListener(v -> {
                if (notice instanceof TorWarningLead torLead && torLead.isCompact()) {
                    if (!shown(root, R.id.viewer_network_details)) toggle.performClick();
                    revealPrivacyWarning(root);
                } else toggle.performClick();
            });
        }
        syncPrivacyDetails(root);
    }

    private static void revealPrivacyWarning(View root) {
        if (!shown(root, R.id.viewer_network_details)
                || !(root.findViewById(R.id.viewer_details_scroll) instanceof android.widget.ScrollView scroll)) return;
        final View warning = root.findViewById(R.id.viewer_privacy_full);
        if (warning == null) return;
        androidx.core.view.OneShotPreDrawListener.add(scroll, () -> {
            if (!shown(root, R.id.viewer_network_details) || !warning.isShown()) return;
            final var position = new android.graphics.Rect();
            warning.getDrawingRect(position);
            scroll.offsetDescendantRectToMyCoords(warning, position);
            scroll.scrollTo(0, Math.max(0, position.top));
        });
        // The pane can already be open and idle, including when activated by accessibility.
        scroll.postInvalidateOnAnimation();
    }

    /** The complete warning stays available in Details while the viewer requires the warning. */
    static void syncPrivacyDetails(View root) {
        final View notice = root.findViewById(R.id.tor_privacy_notice);
        final var compact = InspectorWorkspace.find(root);
        if (notice != null) setVisible(root.findViewById(R.id.viewer_privacy_full),
                compact == null ? notice.getVisibility() == View.VISIBLE : compact.warningRequired());
        if (notice != null && notice.hasOnClickListeners()) detailsAction(root, notice);
    }

    /**
     * The accessibility label of a view whose tap forwards to the Network details toggle follows that toggle: it says what the tap will
     * do ("Network details" to open, "Hide network details" while the details are open), because the toggle also closes them.
     */
    static void detailsAction(View root, View forwarder) {
        final View details = root.findViewById(R.id.viewer_network_details);
        final boolean open = details != null && details.getVisibility() == View.VISIBLE;
        final boolean warningJump = forwarder instanceof TorWarningLead torLead && torLead.isCompact();
        final int label = open && !warningJump ? R.string.viewer_network_details_hide : R.string.viewer_network_details;
        if (Integer.valueOf(label).equals(forwarder.getTag(R.id.viewer_network_details))) return;
        forwarder.setTag(R.id.viewer_network_details, label);
        androidx.core.view.ViewCompat.replaceAccessibilityAction(forwarder,
                androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                root.getContext().getString(label), null);
    }

    /** Keep the Tor and Nym route, page, and script statuses visible as peers, including at large text. */
    static void alignIndependentStatuses(View root) {
        if (independentStatuses(root)) return;
        final Flow flow = root.findViewById(R.id.viewer_status_flow);
        root.setTag(R.id.viewer_status_flow, Boolean.TRUE);
        flow.setVerticalAlign(Flow.VERTICAL_ALIGN_BASELINE);
        if (!zorro(root)) {
            final int inset = Math.round(6 * root.getResources().getDisplayMetrics().density);
            for (final int id : new int[]{R.id.viewer_route_summary, R.id.viewer_page_summary, R.id.viewer_scripts_pill}) {
                final View label = root.findViewById(id);
                label.setPaddingRelative(inset, label.getPaddingTop(), inset, label.getPaddingBottom());
            }
        }
    }

    private static boolean independentStatuses(View root) {
        return Boolean.TRUE.equals(root.getTag(R.id.viewer_status_flow));
    }

    /**
     * Zorro's large-text variant keeps the route shortcut to Details. Outside the Tor and Nym layouts,
     * the template's masthead status is the route line, ending in the
     * template's chevron to the existing Network details. The page status is not dropped: its text stays in the view, and the route
     * line's description and polite live region carry route and page ("route, page"). The scripts pill stays drawn beside the route line
     * (it is a second entry to the guarded Enable JavaScript command and, at large text, the forms notice is usually below the first
     * frame). Only visibility, description and a click that forwards to the existing details command change. Idempotent; a font-scale
     * change recreates the viewer, so no inverse is needed.
     */
    static void arrangeStatusBand(View root) {
        if (root.findViewById(R.id.nym_viewer_status_strip) != null
                || PrivateViewerStatusStrip.find(root) != null) return;
        trimSeparators(root);
        if (root.findViewById(R.id.i2p_connection_options) != null
                || !zorro(root) || root.getResources().getConfiguration().fontScale < LARGEST_TEXT
                || !(root.findViewById(R.id.viewer_route_summary) instanceof TextView route)
                || !(root.findViewById(R.id.viewer_page_summary) instanceof TextView page)
                || !(root.findViewById(R.id.viewer_scripts_pill) instanceof TextView scripts) || page.getText().length() == 0) return;
        // Only a plain fact (loaded / not loaded) folds into the route line. A page that is loading or failed keeps its own visible status
        // (and the reason lines beneath the band): the visible text, not only the spoken description, must say the page failed.
        final Object outcome = page.getTag(R.id.viewer_page_summary);
        final boolean fold = outcome == ViewerPageState.Outcome.LOADED || outcome == ViewerPageState.Outcome.NOT_LOADED;
        final boolean hidePage = fold && !independentStatuses(root);
        if (!hidePage && Boolean.TRUE.equals(page.getTag(R.id.viewer_sep1))) {
            for (final int id : new int[] {R.id.viewer_page_summary, R.id.viewer_sep1, R.id.viewer_sep2}) setVisible(root.findViewById(id), true);
            page.setTag(R.id.viewer_sep1, null);
            route.setContentDescription(null);
        }
        if (!fold) return;
        // The scripts pill, the guarded dialog's other entry, stays drawn: at large text the forms notice (and its Enable JavaScript)
        // is usually below the first frame of a loaded page, and the pill shares the route line's row.
        if (hidePage) {
            page.setTag(R.id.viewer_sep1, Boolean.TRUE);
            for (final int id : new int[] {R.id.viewer_page_summary, R.id.viewer_sep1, R.id.viewer_sep2})
                setVisible(root.findViewById(id), false);
            final String full = route.getText().toString().replace('\n', ' ') + ", " + page.getText();
            if (!full.contentEquals(route.getContentDescription() == null ? "" : route.getContentDescription())) route.setContentDescription(full);
        }
        final View toggle = root.findViewById(R.id.viewer_network_details_toggle);
        final boolean details = toggle != null && toggle.getVisibility() == View.VISIBLE;
        route.setClickable(details);
        if (details && route.getTag(R.id.viewer_route_summary) == null) {
            route.setTag(R.id.viewer_route_summary, Boolean.TRUE);
            route.setOnClickListener(v -> toggle.performClick());
        }
        if (details) detailsAction(root, route);
        if (details) {
            final boolean rtl = route.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            final Drawable[] now = route.getCompoundDrawables();
            final Drawable start = rtl ? now[2] : now[0];
            final Drawable chevron = route.getContext().getDrawable(R.drawable.e_ic_chevron_right);
            if (chevron != null) {
                chevron.mutate().setTint(route.getCurrentTextColor());
                if (rtl) chevron.setAutoMirrored(true);
                route.setCompoundDrawablesWithIntrinsicBounds(rtl ? chevron : start, null, rtl ? start : chevron, null);
            }
        }
    }

    /**
     * Zorro's "·" separators sit between status items that wrap in a chain; one that would end a row (or begin the next) is made
     * invisible rather than dangling. INVISIBLE keeps the item's width, so this never changes the layout it reads and cannot flap.
     * Needs a laid-out band (the viewer's layout listener and the host's second pass); before layout nothing changes. Idempotent.
     */
    static void trimSeparators(View root) {
        if (!zorro(root)) return;
        final int[][] chain = {{R.id.viewer_route_summary, R.id.viewer_sep1, R.id.viewer_page_summary},
                {R.id.viewer_page_summary, R.id.viewer_sep2, R.id.viewer_scripts_pill},
                {R.id.viewer_scripts_pill, R.id.viewer_sep3, R.id.viewer_requests_summary}};
        for (final int[] ids : chain) {
            final View before = root.findViewById(ids[0]), sep = root.findViewById(ids[1]), after = root.findViewById(ids[2]);
            if (before == null || sep == null || after == null || sep.getVisibility() == View.GONE || sep.getHeight() == 0
                    || before.getVisibility() != View.VISIBLE || after.getVisibility() != View.VISIBLE) continue;
            final boolean sameRow = before.getTop() < sep.getBottom() && sep.getTop() < before.getBottom()
                    && after.getTop() < sep.getBottom() && sep.getTop() < after.getBottom();
            final int want = sameRow ? View.VISIBLE : View.INVISIBLE;
            if (sep.getVisibility() != want) sep.setVisibility(want);
        }
    }

    /** Give each action its own named section; concise buttons never carry the explanation. */
    static void arrangeFormsNotice(View root) {
        if (!(root.findViewById(R.id.native_forms_enable) instanceof TextView enable)
                || !(root.findViewById(R.id.native_forms_javascript) instanceof TextView scripts)) return;
        final Context context = root.getContext();
        final int[][] labels = {{R.string.native_forms_enable, R.string.viewer_action_enable},
                {R.string.native_forms_disable, R.string.viewer_action_disable}, {R.string.native_forms_retry, R.string.viewer_action_retry}};
        for (int[] label : labels) if (enable.getText().toString().equals(context.getString(label[0]))) {
            enable.setContentDescription(enable.getText()); enable.setText(label[1]); break;
        }
        if (!scripts.getText().toString().equals(context.getString(R.string.viewer_action_enable))) {
            scripts.setContentDescription(context.getString(R.string.native_forms_javascript));
            scripts.setText(R.string.viewer_action_enable);
        }
        enable.setContentDescription(enable.getText() + ": " + context.getString(R.string.forms_section_title));
        scripts.setContentDescription(scripts.getText() + ": " + context.getString(R.string.js_title));
        if (root.findViewById(R.id.native_forms_status) instanceof TextView status
                && status.getText().toString().equals(context.getString(R.string.native_forms_blocked))) status.setText(R.string.forms_choice_intro);
        if (Boolean.TRUE.equals(enable.getTag(R.id.native_forms_notice)) || !(enable.getParent() instanceof LinearLayout row)) return;
        final View help = root.findViewById(R.id.native_forms_help);
        row.removeView(enable);
        if (scripts.getParent() instanceof android.view.ViewGroup parent) parent.removeView(scripts);
        if (help != null && help.getParent() instanceof android.view.ViewGroup parent) parent.removeView(help);
        row.removeAllViews(); row.setOrientation(LinearLayout.VERTICAL);
        row.setId(R.id.native_forms_actions);
        row.addView(formChoice(root, enable, R.string.forms_section_title, R.string.forms_section_description, null), new LinearLayout.LayoutParams(-1, -2));
        final View separator = new View(context);
        separator.setBackgroundColor(context.getColor(zorro(root) ? R.color.e_outline_soft : R.color.b_outline_variant));
        final var line = new LinearLayout.LayoutParams(-1, Math.max(1, Math.round(context.getResources().getDisplayMetrics().density)));
        line.topMargin = line.bottomMargin = Math.round(12 * context.getResources().getDisplayMetrics().density);
        row.addView(separator, line);
        row.addView(formChoice(root, scripts, R.string.js_title, R.string.scripts_section_description, help), new LinearLayout.LayoutParams(-1, -2));
        enable.setTag(R.id.native_forms_notice, Boolean.TRUE);
    }

    private static View formChoice(View root, TextView action, int titleId, int descriptionId, View help) {
        final Context context = root.getContext();
        final float density = context.getResources().getDisplayMetrics().density;
        final var row = new FormChoiceRow(context);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL); row.setBaselineAligned(false);
        final var prose = new LinearLayout(context); prose.setOrientation(LinearLayout.VERTICAL);
        final var heading = new LinearLayout(context); heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
        final var title = new TextView(context); title.setText(titleId); title.setTextAppearance(zorro(root) ? R.style.E_Purl_Text_Section : R.style.B_Text_TitleSmall);
        title.setTextColor(context.getColor(zorro(root) ? R.color.e_ink : R.color.b_on_bg)); title.setAccessibilityHeading(true);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        final int helpTarget = Math.round(48 * density);
        if (help != null && !zorro(root)) heading.addView(help, new LinearLayout.LayoutParams(helpTarget, helpTarget));
        prose.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        final var description = new TextView(context); description.setText(descriptionId); description.setTextAppearance(zorro(root) ? R.style.E_Purl_Text_Small : R.style.B_Text_Secondary); description.setLineSpacing(0, 1.2f);
        description.setTextColor(title.getCurrentTextColor()); prose.addView(description, new LinearLayout.LayoutParams(-1, -2));
        row.addView(prose, new LinearLayout.LayoutParams(0, -2, 1));
        final var command = new LinearLayout.LayoutParams(-2, -2); command.setMarginStart(Math.round(12 * density));
        if (help != null && zorro(root)) {
            final var commands = new LinearLayout(context); commands.setGravity(android.view.Gravity.CENTER_VERTICAL); commands.setBaselineAligned(false);
            final var icon = new LinearLayout.LayoutParams(helpTarget, helpTarget); icon.setMarginEnd(Math.round(12 * density)); commands.addView(help, icon);
            commands.addView(action, new LinearLayout.LayoutParams(-2, -2, 1));
            row.addView(commands, command);
        } else row.addView(action, command);
        row.title = title; row.description = description;
        return row;
    }

    private static final class FormChoiceRow extends LinearLayout {
        TextView title, description;
        FormChoiceRow(Context context) { super(context); }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            final View prose = getChildAt(0), action = getChildAt(1);
            action.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            final int gap = Math.round(12 * getResources().getDisplayMetrics().density);
            final int reading = Math.max(ViewerWordRow.longestWord(title), ViewerWordRow.longestWord(description));
            final boolean stack = reading + action.getMeasuredWidth() + gap + 48 * getResources().getDisplayMetrics().density > MeasureSpec.getSize(widthSpec);
            setOrientation(stack ? VERTICAL : HORIZONTAL);
            final var textParams = (LinearLayout.LayoutParams) prose.getLayoutParams(); textParams.width = stack ? -1 : 0; textParams.weight = stack ? 0 : 1;
            final var buttonParams = (LinearLayout.LayoutParams) action.getLayoutParams(); buttonParams.width = stack ? -1 : -2;
            buttonParams.setMarginStart(stack ? 0 : gap); buttonParams.topMargin = stack ? gap : 0;
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    /**
     * Moves the I2P Start/Cancel/Load/Check buttons the inflated I2P panel owns into the pinned bar below the stage, so the
     * state's primary actions stay in view. Only parents change: ids, listeners, enabled flags and visibility are the
     * original controller's. Idempotent.
     */
    public static void pinI2pActions(View root) { pinI2pActions(root, false); }

    public static void pinI2pActions(View root, boolean taskActions) {
        if (!(root.findViewById(R.id.viewer_state_bar) instanceof LinearLayout bar)) return;
        final float density = root.getResources().getDisplayMetrics().density;
        final int[] pinned = taskActions ? new int[] {R.id.i2p_visit_stop, R.id.i2p_visit_cancel, R.id.i2p_visit_check_stop}
                : new int[] {R.id.i2p_visit_start, R.id.i2p_visit_cancel, R.id.i2p_visit_load, R.id.i2p_visit_check_stop};
        for (final int id : pinned) {
            final View button = root.findViewById(id);
            if (button == null || button.getParent() == bar || !(button.getParent() instanceof android.view.ViewGroup old)) continue;
            old.removeView(button);
            final var params = new LinearLayout.LayoutParams(0, -2, 1);
            params.setMargins(Math.round(4 * density), Math.round(8 * density), Math.round(4 * density), Math.round(8 * density));
            bar.addView(button, params);
        }
        arrangeI2pFacts(root);
        arrangeStateBar(root);
    }

    /**
     * Keep the Route checks after the disabled Load's reason, rather than letting the longer list push important facts away.
     * A specific refusal precedes duplicate route status, including the status band in a compact notices window.
     * At large text, put a visible time-sensitive notice first when there is no specific refusal.
     * Only view order changes; the Activity owns the text, visibility and actions. Idempotent and reversible.
     */
    public static void arrangeI2pFacts(View root) {
        final View checklist = root.findViewById(R.id.i2p_visit_checklist), reason = root.findViewById(R.id.i2p_visit_load_reason);
        if (checklist == null || reason == null || !(checklist.getParent() instanceof android.view.ViewGroup parent) || reason.getParent() != parent) return;
        final View elapsed = root.findViewById(R.id.i2p_visit_elapsed), limit = root.findViewById(R.id.i2p_visit_limit_panel);
        if (elapsed == null || limit == null || elapsed.getParent() != parent || limit.getParent() != parent) return;
        final boolean specificReason = shown(root, R.id.i2p_controls_container)
                && Boolean.TRUE.equals(reason.getTag(R.id.i2p_visit_load_reason));
        final View actions = root.findViewById(R.id.viewer_online_actions);
        final View after = root.findViewById(R.id.request_body_inspection_notice);
        if (actions != null && actions.getParent() instanceof android.view.ViewGroup content
                && after != null && after.getParent() == content) {
            if (specificReason) {
                moveBefore(content, actions, content.getChildAt(0));
                actions.setTag(R.id.viewer_online_actions, Boolean.TRUE);
            } else if (Boolean.TRUE.equals(actions.getTag(R.id.viewer_online_actions))) {
                moveAfter(content, actions, after);
                actions.setTag(R.id.viewer_online_actions, null);
            }
        }
        // Zorro wraps its notice cards once more than Clear. Promote that existing branch as well,
        // so the compact header's relocated status band cannot precede the actual refusal.
        final View notices = root.findViewById(R.id.viewer_notices);
        if (actions != null && notices instanceof android.view.ViewGroup scroll
                && scroll.getChildAt(0) instanceof android.view.ViewGroup content) {
            View branch = actions;
            while (branch.getParent() instanceof View owner && owner != content) branch = owner;
            if (branch != actions && branch.getParent() == content) {
                if (specificReason) {
                    moveBefore(content, branch, content.getChildAt(0));
                    branch.setTag(R.id.viewer_online_actions, Boolean.TRUE);
                } else if (Boolean.TRUE.equals(branch.getTag(R.id.viewer_online_actions))) {
                    final View network = root.findViewById(R.id.viewer_network_panel);
                    if (network != null && network.getParent() == content) moveAfter(content, branch, network);
                    branch.setTag(R.id.viewer_online_actions, null);
                }
            }
        }
        final View startReason = root.findViewById(R.id.i2p_visit_start_reason);
        if (!specificReason && startReason != null && startReason.getParent() == parent) moveAfter(parent, reason, startReason);
        if (specificReason) moveBefore(parent, reason, parent.getChildAt(0));
        if (root.getResources().getConfiguration().fontScale >= 1.3f) {
            if (specificReason) moveAfter(parent, limit, reason);
            else moveBefore(parent, limit, parent.getChildAt(0));
        } else {
            moveAfter(parent, limit, elapsed);
        }
        if (specificReason) {
            moveAfter(parent, checklist, parent.getChildAt(parent.getChildCount() - 1));
        } else moveAfter(parent, checklist, reason);
    }

    private static void moveBefore(android.view.ViewGroup parent, View child, View before) {
        int from = parent.indexOfChild(child), target = parent.indexOfChild(before);
        if (from < 0 || target < 0 || child == before) return;
        if (from < target) target--;
        if (from == target) return;
        parent.removeView(child);
        parent.addView(child, target);
    }

    private static void moveAfter(android.view.ViewGroup parent, View child, View after) {
        int from = parent.indexOfChild(child), target = parent.indexOfChild(after);
        if (from < 0 || target < 0 || child == after) return;
        if (from > target) target++;
        if (from == target) return;
        parent.removeView(child);
        parent.addView(child, target);
    }

    private static void compactButton(View button, float density) {
        if (button instanceof TextView text) {
            text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13); // B's minimum text size is 13sp everywhere
            text.setMaxLines(3); // a long localized label wraps at syllables; it is never cut off
            text.setPaddingRelative(Math.round(6 * density), text.getPaddingTop(), Math.round(6 * density), text.getPaddingBottom());
            text.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
            text.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        }
        // Dense bar: the label is the content (a complete localized word beats a glyph at 200% on 480dp), so the icon is dropped.
        if (button instanceof com.google.android.material.button.MaterialButton material) material.setIcon(null);
        if (button.getLayoutParams() instanceof LinearLayout.LayoutParams params) {
            params.topMargin = params.bottomMargin = Math.round(4 * density);
            button.setLayoutParams(params);
        }
    }

    /** Side by side while at most two actions fit at normal text; stacked full-width otherwise. Idempotent. */
    public static void arrangeStateBar(View root) { arrangeStateBar(root, -1); }

    /** The bar supplies its incoming measure width before Android measures its children. */
    static boolean arrangeStateBar(View root, int measureWidth) {
        if (!(root.findViewById(R.id.viewer_state_bar) instanceof LinearLayout bar)) return false;
        int visible = 0;
        for (int i = 0; i < bar.getChildCount(); i++) if (bar.getChildAt(i).getVisibility() == View.VISIBLE) visible++;
        // The blocked/Load-pending commands (Retry or Load page beside Close) are full-width rows as in the templates, so a long localized label
        // keeps its glyph (a wrapped MaterialButton label drops it); the I2P Start/Cancel/Load bar keeps its own two-up arrangement.
        final View retry = root.findViewById(R.id.tor_retry), load = root.findViewById(R.id.tor_load_page);
        final boolean routeCommands = retry != null && retry.getVisibility() == View.VISIBLE || load != null && load.getVisibility() == View.VISIBLE;
        boolean stacked = visible > 2 || (visible > 1 && shown(root, R.id.i2p_connection_options)) || (visible > 1 && (routeCommands || root.getResources().getConfiguration().fontScale >= 1.3f) && !dense(root.getContext()));
        if (dense(root.getContext()))
            for (int i = 0; i < bar.getChildCount(); i++) if (bar.getChildAt(i).getTag(R.id.viewer_state_bar) == null) {
                bar.getChildAt(i).setTag(R.id.viewer_state_bar, Boolean.TRUE);
                compactButton(bar.getChildAt(i), root.getResources().getDisplayMetrics().density);
            }
        if (visible > 1 && shown(root,R.id.i2p_controls_container)) {
            final int width=measureWidth >= 0 ? measureWidth : bar.getWidth()>0?bar.getWidth():Math.round(root.getResources().getConfiguration().screenWidthDp*root.getResources().getDisplayMetrics().density);
            final int share=(width-bar.getPaddingLeft()-bar.getPaddingRight())/visible;
            for(int i=0;i<bar.getChildCount();i++) if(bar.getChildAt(i) instanceof TextView text && text.getVisibility()==View.VISIBLE) {
                final var params=(LinearLayout.LayoutParams)text.getLayoutParams();
                final float needed=android.text.Layout.getDesiredWidth(text.getText(),text.getPaint())+text.getCompoundPaddingLeft()+text.getCompoundPaddingRight();
                if(needed>share-params.leftMargin-params.rightMargin) stacked=true;
            }
        }
        final int orientation = stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL;
        boolean changed = bar.getOrientation() != orientation;
        if (changed) bar.setOrientation(orientation);
        // Newly pinned children arrive with horizontal weights even when the bar was already vertical.
        // Reconcile each child independently; an unchanged orientation does not establish its parameters.
        for (int i = 0; i < bar.getChildCount(); i++) {
            final var params = (LinearLayout.LayoutParams) bar.getChildAt(i).getLayoutParams();
            final int width = stacked ? -1 : 0;
            final float weight = stacked ? 0 : 1;
            if (params.width == width && params.weight == weight) continue;
            params.width = width; params.weight = weight;
            bar.getChildAt(i).setLayoutParams(params);
            changed = true;
        }
        return changed;
    }

    /** Icon at the start edge, direction-explicit so it also draws before the view is attached to a window. */
    static void startIcon(TextView text, Drawable icon) {
        final boolean rtl = text.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        text.setCompoundDrawablesWithIntrinsicBounds(rtl ? null : icon, null, rtl ? icon : null, null);
    }

    /**
     * Draws an observed check list into {@code container} (null/empty rows hide it). Pure view writing: each row states one
     * existing observation with a skin icon and a spoken state; nothing here can start, retry or load anything.
     */
    public static void showChecklist(View root, int containerId, java.util.List<ViewerChecklist.Row> rows) {
        showChecklist(root, containerId, rows, zorro(root), true);
    }

    public static void showChecklist(View root, int containerId, java.util.List<ViewerChecklist.Row> rows,
            boolean zorro, boolean showTitle) {
        if (!(root.findViewById(containerId) instanceof LinearLayout box)) return;
        final Context c = root.getContext();
        final String key = rows == null ? "" : rows.toString() + zorro + c.getResources().getConfiguration().getLocales();
        if (key.equals(box.getTag(R.id.viewer_state_details))) return;
        box.setTag(R.id.viewer_state_details, key);
        box.removeAllViews();
        box.setVisibility(rows == null || rows.isEmpty() ? View.GONE : View.VISIBLE);
        if (rows == null || rows.isEmpty()) return;
        final float density = c.getResources().getDisplayMetrics().density;
        if (showTitle) {
            final var title = new TextView(c);
            title.setText(R.string.checklist_title);
            title.setTextAppearance(zorro ? R.style.E_Purl_Text_Label : R.style.B_Text_TitleSmall);
            title.setAccessibilityHeading(true);
            box.addView(title, new LinearLayout.LayoutParams(-1, -2));
        }
        for (final var row : rows) {
            final var line = new TextView(c);
            line.setText(plain(c.getString(row.label())));
            line.setTextAppearance(zorro ? R.style.E_Purl_Text_Body : R.style.B_Text_Body);
            line.setCompoundDrawablePadding(Math.round(12 * density));
            line.setGravity(android.view.Gravity.CENTER_VERTICAL);
            line.setMinHeight(Math.round(32 * density));
            final int icon = switch (row.mark()) {
                case DONE -> zorro ? R.drawable.e_ic_check : R.drawable.b_ic_check_circle;
                case PENDING -> zorro ? R.drawable.e_ic_wait : R.drawable.b_ic_hourglass;
                case FAILED -> zorro ? R.drawable.e_ic_block : R.drawable.b_ic_error;
                case NONE -> zorro ? R.drawable.e_ic_remove : R.drawable.b_ic_remove_circle;
            };
            final int tint = switch (row.mark()) {
                case DONE -> zorro ? R.color.e_kept_text : R.color.b_ok;
                case FAILED -> zorro ? R.color.e_stop_border : R.color.b_on_error_container;
                case PENDING -> zorro ? R.color.e_ink : R.color.b_on_warn_container;
                case NONE -> zorro ? R.color.e_ink_soft : R.color.b_on_surface_variant;
            };
            final Drawable drawable = c.getDrawable(icon);
            if (drawable != null) {
                final Drawable tinted = drawable.mutate();
                tinted.setTint(c.getColor(tint));
                startIcon(line, tinted);
            }
            final int state = switch (row.mark()) {
                case DONE -> R.string.checklist_state_done;
                case PENDING -> R.string.checklist_state_pending;
                case FAILED -> R.string.checklist_state_failed;
                case NONE -> R.string.checklist_state_none;
            };
            line.setContentDescription(plain(c.getString(row.label())) + ", " + c.getString(state));
            box.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }
        if (zorro && (containerId == R.id.viewer_details_route_checks
                || containerId == R.id.viewer_checklist && box.getParent() instanceof View parent
                        && parent.getId() == R.id.viewer_network_details)) applyBlockedTorChecklistInk(box, true);
    }

    private static void applyBlockedTorChecklistInk(LinearLayout checklist, boolean inDetails) {
        final int ink = checklist.getContext().getColor(R.color.e_ink);
        for (int i = 0; i < checklist.getChildCount(); i++) {
            final TextView label = (TextView) checklist.getChildAt(i);
            if (inDetails) {
                label.setTag(R.id.viewer_checklist, label.getTextColors());
                label.setTextColor(ink);
            } else if (label.getTag(R.id.viewer_checklist) instanceof ColorStateList original) {
                label.setTextColor(original);
                label.setTag(R.id.viewer_checklist, null);
            }
        }
    }

    /** A short screen at large text: the task bar becomes one icon row and the header drops its overline. */
    public static boolean dense(Context context) {
        final var configuration = context.getResources().getConfiguration();
        return configuration.fontScale >= 1.3f && configuration.screenHeightDp < 600;
    }

    static boolean zorro(View root) { return root.findViewById(R.id.viewer_sep1) != null; }

    /** Give the localized Retry label the available width on the compact recovery bar. */
    private static void fitRecoveryAction(View view, boolean compactRecovery) {
        if (!(view instanceof ViewerWordButton button)) return;
        final var previous = (Drawable) button.getTag(R.id.tor_retry);
        if (compactRecovery && button.getIcon() != null) {
            button.setTag(R.id.tor_retry, button.getIcon());
            button.setIcon(null);
        } else if (!compactRecovery && previous != null) {
            button.setTag(R.id.tor_retry, null);
            if (!dense(button.getContext())) button.setIcon(previous);
        }
    }

    /**
     * A blocked route gets the selected design's severity panel (Clear: tonal red with an error icon; Zorro: the
     * red-outlined stop bubble); with no page behind it the panel also gets its heading and the no-fallback footnote.
     * Reads the retry button the controller already shows; it changes no state and no click target.
     */
    private static void decorateBlocked(View root, Plan plan, boolean providerUnavailable) {
        if (!(root.findViewById(R.id.tor_connection_message) instanceof TextView message)) return;
        final View retry = root.findViewById(R.id.tor_retry);
        final boolean blocked = providerUnavailable
                || shown(root, R.id.tor_connection_panel) && retry != null && retry.getVisibility() == View.VISIBLE;
        final boolean zorro = zorro(root);
        final Context c = root.getContext();
        // The drawable setters request layout, so apply them only when the decoration changes.
        final var previous = (RouteMessageDecoration) message.getTag(R.id.tor_connection_message);
        if (previous == null || previous.blocked() != blocked) {
            final var original = previous == null
                    ? new RouteMessageDecoration(message.getTextColors(), message.getPaddingLeft(), blocked)
                    : new RouteMessageDecoration(previous.textColors(), previous.padding(), blocked);
            message.setTag(R.id.tor_connection_message, original);
            if (blocked) {
                final int pad = Math.round(12 * c.getResources().getDisplayMetrics().density);
                message.setBackgroundResource(zorro ? R.drawable.e_bg_bubble_banner_stop : R.drawable.b_bg_round12);
                if (!zorro) message.setBackgroundTintList(ColorStateList.valueOf(c.getColor(R.color.b_error_container)));
                message.setTextColor(c.getColor(zorro ? R.color.e_on_bubble : R.color.b_on_error_container));
                message.setPadding(pad, pad, pad, pad);
                if (!zorro) {
                    final Drawable icon = c.getDrawable(R.drawable.b_ic_error);
                    if (icon != null) {
                        final Drawable tinted = icon.mutate();
                        tinted.setTint(c.getColor(R.color.b_on_error_container));
                        final boolean rtl = c.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                        message.setCompoundDrawablesWithIntrinsicBounds(rtl ? null : tinted, null, rtl ? tinted : null, null);
                        message.setCompoundDrawablePadding(pad);
                    }
                }
            } else {
                message.setBackground(null);
                message.setBackgroundTintList(null);
                message.setTextColor(original.textColors());
                message.setPadding(original.padding(), 0, original.padding(), 0);
                message.setCompoundDrawables(null, null, null, null);
            }
        }
        final boolean showRouteDetails = blocked && !providerUnavailable && plan.scene() == Scene.STATE;
        setVisible(root.findViewById(R.id.viewer_state_title), showRouteDetails);
        setVisible(root.findViewById(R.id.viewer_state_footnote), showRouteDetails);
        setVisible(root.findViewById(R.id.viewer_state_mascot), showRouteDetails && !dense(c));
    }

    private record RouteMessageDecoration(ColorStateList textColors, int padding, boolean blocked) { }

    static void setVisible(View view, boolean visible) {
        if (view != null && (view.getVisibility() == View.VISIBLE) != visible) view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    /** Route and scripts write: live-region-safe text plus the Clear tonal severity; Zorro keeps its masthead line. */
    public static void showStatus(View root, boolean zorro, String routeText, ViewerNetworkDisplay.Stage stage,
            String scriptsText, boolean scriptsOn) {
        final var strip = NymViewerStatusStrip.find(root);
        if (strip != null) {
            strip.showRoute(routeText, stage);
            strip.showScripts(scriptsText, scriptsOn);
            scriptsChevron(root);
            return;
        }
        final var privateStrip = PrivateViewerStatusStrip.find(root);
        if (privateStrip != null) {
            changed(root.findViewById(R.id.viewer_route_summary), plain(routeText));
            changed(root.findViewById(R.id.viewer_scripts_pill), scriptsText);
            privateStrip.showRouteAndScripts(routeText, stage, scriptsText, scriptsOn);
            return;
        }
        if (zorro) {
            // One severity icon replaces the text glyph prefixes ("! ", "✓ ", "— "), as in the template's masthead line.
            changed(root.findViewById(R.id.viewer_route_summary), plain(routeText));
            if (root.findViewById(R.id.viewer_route_summary) instanceof TextView route) {
                final Drawable icon = root.getContext().getDrawable(stage == ViewerNetworkDisplay.Stage.BLOCKED ? R.drawable.e_ic_block
                        : stage == ViewerNetworkDisplay.Stage.READY ? R.drawable.e_ic_check
                        : stage == ViewerNetworkDisplay.Stage.DIRECT ? R.drawable.e_ic_globe
                        : stage == ViewerNetworkDisplay.Stage.NOT_STARTED || stage == ViewerNetworkDisplay.Stage.OFF ? R.drawable.e_ic_remove
                        : R.drawable.e_ic_warning);
                if (icon != null) { icon.mutate().setTint(route.getCurrentTextColor()); startIcon(route, icon); route.setCompoundDrawablePadding(Math.round(6 * root.getResources().getDisplayMetrics().density)); }
            }
            changed(root.findViewById(R.id.viewer_scripts_pill), scriptsText);
            scriptsChevron(root);
            // A route that carries its own reason lines is a block of its own: no dangling separator on the next line.
            setVisible(root.findViewById(R.id.viewer_sep1), routeText.indexOf('\n') < 0 && !dense(root.getContext()));
            arrangeStatusBand(root);
            return;
        }
        routeBase(root, plain(routeText));
        changed(root.findViewById(R.id.viewer_scripts_pill), scriptsText);
        final Context c = root.getContext();
        // A pill that carries a reason on further lines is a rounded panel, not a stretched oval.
        final View routePill = root.findViewById(R.id.viewer_route_summary);
        if (routePill != null) {
            final int shape = routeText.indexOf('\n') >= 0 ? R.drawable.b_bg_round12 : R.drawable.b_bg_pill;
            if (!Integer.valueOf(shape).equals(routePill.getTag(R.id.viewer_route_summary))) {
                routePill.setBackgroundResource(shape);
                routePill.setTag(R.id.viewer_route_summary, shape);
            }
        }
        tint(c, root.findViewById(R.id.viewer_route_summary),
                stage == ViewerNetworkDisplay.Stage.DIRECT ? R.color.b_direct_container
                : stage == ViewerNetworkDisplay.Stage.READY ? R.color.b_ok_container
                : stage == ViewerNetworkDisplay.Stage.BLOCKED ? R.color.b_error_container : R.color.b_warn_container,
                stage == ViewerNetworkDisplay.Stage.DIRECT ? R.color.b_on_direct_container
                : stage == ViewerNetworkDisplay.Stage.READY ? R.color.b_on_ok_container
                : stage == ViewerNetworkDisplay.Stage.BLOCKED ? R.color.b_on_error_container : R.color.b_on_warn_container);
        final int routeInk = c.getColor(stage == ViewerNetworkDisplay.Stage.DIRECT ? R.color.b_on_direct_container
                : stage == ViewerNetworkDisplay.Stage.READY ? R.color.b_on_ok_container
                : stage == ViewerNetworkDisplay.Stage.BLOCKED ? R.color.b_on_error_container : R.color.b_on_warn_container);
        pillIcon((TextView) routePill, stage == ViewerNetworkDisplay.Stage.DIRECT ? R.drawable.b_ic_globe_s
                : stage == ViewerNetworkDisplay.Stage.READY ? R.drawable.b_ic_check_circle_s
                : stage == ViewerNetworkDisplay.Stage.BLOCKED ? R.drawable.b_ic_error_s
                : stage == ViewerNetworkDisplay.Stage.NOT_STARTED || stage == ViewerNetworkDisplay.Stage.OFF ? R.drawable.b_ic_remove_circle_s
                : R.drawable.b_ic_hourglass_s, routeInk);
        final TextView scripts = root.findViewById(R.id.viewer_scripts_pill);
        if (independentStatuses(root) && !scriptsOn) clearStatusIcon(scripts);
        else pillIcon(scripts, R.drawable.b_ic_code_s,
                c.getColor(scriptsOn ? R.color.b_on_warn_container : R.color.b_on_bg));
        tint(c, root.findViewById(R.id.viewer_scripts_pill), scriptsOn ? R.color.b_warn_container : R.color.b_surface_high,
                scriptsOn ? R.color.b_on_warn_container : R.color.b_on_bg);
        scriptsChevron(root);
    }


    private static void routeBase(View root, String text) {
        final View route = root.findViewById(R.id.viewer_route_summary);
        if (route == null) return;
        route.setTag(R.id.viewer_scripts_pill, text);
        combineStatus(root);
    }

    /**
     * Clear at the largest text (B DESIGN, "Large-text arrangements": one combined route + page status pill): while the route is a
     * single phrase and the page outcome is a plain fact (loaded / not loaded), the route pill carries "route · page" and the page pill
     * is not drawn, so two stacked pills do not take a second row of a short screen. A reason line (multi-line route), a loading or a
     * failed page keep their own pills, because their severity is not the route's. The page text, tint and icon stay in the view,
     * visibility returns when the combination ends, and no state is read or changed. Idempotent.
     */
    static void combineStatus(View root) {
        if (zorro(root) || !(root.findViewById(R.id.viewer_route_summary) instanceof TextView route)
                || !(root.findViewById(R.id.viewer_page_summary) instanceof TextView page)
                || !(route.getTag(R.id.viewer_scripts_pill) instanceof String base)) return;
        final Object outcome = page.getTag(R.id.viewer_page_summary);
        final boolean combine = root.findViewById(R.id.i2p_connection_options) == null && !independentStatuses(root)
                && root.getResources().getConfiguration().fontScale >= LARGEST_TEXT && base.indexOf('\n') < 0
                && (outcome == ViewerPageState.Outcome.LOADED || outcome == ViewerPageState.Outcome.NOT_LOADED);
        changed(route, combine ? base + " · " + page.getText() : base);
        final boolean hidden = Boolean.TRUE.equals(page.getTag(R.id.viewer_state_bar));
        if (combine && page.getVisibility() == View.VISIBLE) { page.setVisibility(View.GONE); page.setTag(R.id.viewer_state_bar, Boolean.TRUE); }
        else if (!combine && hidden) { page.setVisibility(View.VISIBLE); page.setTag(R.id.viewer_state_bar, null); }
    }

    /**
     * The scripts pill is a second entry to the viewer's existing Enable JavaScript command (the listener is set by the
     * Activity and forwards to the same click as the adjacent button). It is actionable exactly while that button's notice is
     * shown, so a pill that states a fact never looks pressable. Clear adds the template's chevron; Zorro keeps its masthead text.
     */
    public static void scriptsAction(View root, boolean actionable) {
        final View pill = root.findViewById(R.id.viewer_scripts_pill);
        if (pill == null) return;
        final var strip = NymViewerStatusStrip.find(root);
        if (strip != null)
            strip.scriptAction(actionable);
        pill.setClickable(actionable);
        pill.setFocusable(actionable);
        pill.setTag(R.id.viewer_scripts_pill, actionable ? Boolean.TRUE : null);
        androidx.core.view.ViewCompat.replaceAccessibilityAction(pill,
                androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                actionable ? root.getContext().getString(R.string.native_forms_javascript) : null, null);
        scriptsChevron(root);
    }

    private static void scriptsChevron(View root) {
        final View pill = root.findViewById(R.id.viewer_scripts_pill);
        if (!(pill instanceof TextView text)) return;
        final boolean on = Boolean.TRUE.equals(pill.getTag(R.id.viewer_scripts_pill));
        final boolean rtl = text.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        final Drawable[] now = text.getCompoundDrawables(); // absolute: startIcon() draws absolute left/right
        final Drawable start = rtl ? now[2] : now[0], end = rtl ? now[0] : now[2];
        final Drawable chevron = on ? text.getContext().getDrawable(zorro(root) ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s) : null;
        if (chevron != null) { chevron.mutate().setTint(text.getCurrentTextColor()); if (rtl) chevron.setAutoMirrored(true); }
        if (end == null && chevron == null || end != null && chevron != null && end.getConstantState() == chevron.getConstantState()) return;
        text.setCompoundDrawablesWithIntrinsicBounds(rtl ? chevron : start, null, rtl ? start : chevron, null);
    }

    /** Page write: text plus the Clear tonal severity of the page outcome. */
    static void showPage(View root, boolean zorro, String pageText, ViewerPageState.Outcome outcome) {
        if (root.findViewById(R.id.viewer_page_summary) != null) root.findViewById(R.id.viewer_page_summary).setTag(R.id.viewer_page_summary, outcome);
        final var strip = NymViewerStatusStrip.find(root);
        if (strip != null) {
            strip.showPage(pageText, outcome);
            return;
        }
        final var privateStrip = PrivateViewerStatusStrip.find(root);
        if (privateStrip != null) {
            final String full = plain(pageText);
            changed(root.findViewById(R.id.viewer_page_summary), full);
            privateStrip.showPage(full, outcome);
            return;
        }
        if (zorro) { changed(root.findViewById(R.id.viewer_page_summary), plain(pageText)); arrangeStatusBand(root); return; }
        changed(root.findViewById(R.id.viewer_page_summary), plain(pageText));
        combineStatus(root);
        final TextView page = root.findViewById(R.id.viewer_page_summary);
        if (independentStatuses(root) && outcome == ViewerPageState.Outcome.NOT_LOADED) clearStatusIcon(page);
        else pillIcon(page, outcome == ViewerPageState.Outcome.LOADED ? R.drawable.b_ic_check_circle_s
                : outcome == ViewerPageState.Outcome.FAILED ? R.drawable.b_ic_error_s
                : outcome == ViewerPageState.Outcome.LOADING ? R.drawable.b_ic_hourglass_s : R.drawable.b_ic_remove_circle_s,
                root.getContext().getColor(outcome == ViewerPageState.Outcome.LOADED ? R.color.b_on_ok_container
                : outcome == ViewerPageState.Outcome.FAILED ? R.color.b_on_error_container
                : outcome == ViewerPageState.Outcome.LOADING ? R.color.b_on_warn_container : R.color.b_on_bg));
        tint(root.getContext(), root.findViewById(R.id.viewer_page_summary),
                outcome == ViewerPageState.Outcome.LOADED ? R.color.b_ok_container
                : outcome == ViewerPageState.Outcome.FAILED ? R.color.b_error_container
                : outcome == ViewerPageState.Outcome.LOADING ? R.color.b_warn_container : R.color.b_surface_high,
                outcome == ViewerPageState.Outcome.LOADED ? R.color.b_on_ok_container
                : outcome == ViewerPageState.Outcome.FAILED ? R.color.b_on_error_container
                : outcome == ViewerPageState.Outcome.LOADING ? R.color.b_on_warn_container : R.color.b_on_bg);
    }

    private static void tint(Context c, View view, int container, int on) {
        if (!(view instanceof TextView text)) return;
        text.setBackgroundTintList(ColorStateList.valueOf(c.getColor(container)));
        text.setTextColor(c.getColor(on));
    }

    /** Drops a leading one-symbol glyph ("✓ ", "! ", "— ", "◌ ") that the shared strings carry; skins draw their own icon. */
    static String plain(String text) {
        if (text.length() > 2 && text.charAt(1) == ' ' && !Character.isLetterOrDigit(text.charAt(0))) return text.substring(2);
        if (text.length() > 3 && text.charAt(2) == ' ' && Character.isSurrogate(text.charAt(0)) ) return text.substring(3);
        return text;
    }

    private static void clearStatusIcon(TextView label) {
        final boolean rtl = label.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        if (label.getCompoundDrawables()[rtl ? 2 : 0] != null) startIcon(label, null);
    }

    private static void pillIcon(TextView pill, int drawable, int tintColor) {
        if (pill == null) return;
        final Drawable icon = pill.getContext().getDrawable(drawable);
        if (icon == null) return;
        final Drawable tinted = icon.mutate();
        tinted.setTint(tintColor);
        startIcon(pill, tinted);
        pill.setCompoundDrawablePadding(Math.round(6 * pill.getResources().getDisplayMetrics().density));
    }

    static void changed(View view, String value) {
        if (view instanceof TextView text && !value.contentEquals(text.getText())) text.setText(value);
    }

    /**
     * Compact host title with a visible disclosure for the full address. The host is the title; Clear also draws the address path
     * under it in monospace (middle-ellipsized for display only), Zorro keeps the host alone as its masthead does. The chevron at the end
     * of the row, the tap on the title block and the state description all drive the same existing expansion: the full visited URL view
     * ({@code web_url}) keeps its exact text, selection and ids and replaces the path line while expanded. No canonical value is rewritten.
     */
    public static void bindHeader(View root) {
        final TextView url = root.findViewById(R.id.web_url), host = root.findViewById(R.id.viewer_host_title);
        final View box = root.findViewById(R.id.viewer_header_text);
        if (url == null || host == null || box == null) return;
        // "Network details" in a blocked/connecting panel opens the same details sheet as the task-bar command.
        final View detailsRow = root.findViewById(R.id.viewer_state_details);
        if (detailsRow != null) detailsRow.setOnClickListener(v -> {
            final View toggle = root.findViewById(R.id.viewer_network_details_toggle);
            if (toggle != null) toggle.performClick();
        });
        if (dense(root.getContext())) {
            // The destination is the identity cue: a smaller title wraps before it ellipsizes, and the status lines
            // stop competing with the recovery content for a 480dp-tall screen.
            host.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
            // A host that fits two lines wraps by labels; a longer one stays one middle-ellipsized line (start and registrable end visible,
            // the whole address in the expander and Details), never a two-line clip that hides the domain.
            if (host instanceof ViewerUrlTextView title) title.wrapUpTo(2);
            for (final int id : new int[] {R.id.viewer_route_summary, R.id.viewer_page_summary, R.id.viewer_scripts_pill})
                if (root.findViewById(id) instanceof TextView status) status.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            setVisible(root.findViewById(R.id.viewer_sep1), false);
            setVisible(root.findViewById(R.id.viewer_sep2), false);
            setVisible(root.findViewById(R.id.viewer_sep3), false);
        }
        final TextView path = root.findViewById(R.id.viewer_url_path);
        final View chevron = root.findViewById(R.id.viewer_url_chevron);
        final Runnable sync = () -> {
            final String title = box.getTag(R.id.viewer_host_title) instanceof String override ? override : null;
            final String hostText = title != null ? title : hostOf(ViewerUrlBreaks.canonicalOf(url));
            // Details also carries the complete address (B and E designs), mirrored from the same canonical value.
            if (root.findViewById(R.id.viewer_details_url) instanceof TextView details && !ViewerUrlBreaks.canonicalOf(url).equals(ViewerUrlBreaks.canonicalOf(details))) details.setText(ViewerUrlBreaks.canonicalOf(url));
            if (root.findViewById(R.id.nym_viewer_tools) != null) {
                final String pathText = displayPath(ViewerUrlBreaks.canonicalOf(url));
                final float room = host.getWidth() - host.getCompoundPaddingStart() - host.getCompoundPaddingEnd()
                        - host.getPaint().measureText(hostText);
                final CharSequence suffix = room > 0 && !dense(root.getContext())
                        && root.getResources().getConfiguration().fontScale < LARGEST_TEXT
                        ? android.text.TextUtils.ellipsize(pathText, host.getPaint(), room, android.text.TextUtils.TruncateAt.END) : "";
                ViewerUrlBreaks.show(host, hostText + suffix, ViewerUrlBreaks.Kind.HOST, false);
                box.setClickable(false);
                box.setFocusable(false);
                box.setStateDescription(null);
                box.setContentDescription(null);
                setVisible(path, false);
                setVisible(chevron, false);
                syncOverline(root);
                return;
            }
            // The host/file name is shown with the viewer's break rule; the description below and the Activity use the canonical text.
            ViewerUrlBreaks.show(host, hostText, ViewerUrlBreaks.Kind.HOST, false);
            final boolean open = url.getVisibility() == View.VISIBLE;
            // The empty import entry has no address to disclose: a plain title, no disclosure.
            box.setClickable(title == null);
            box.setFocusable(title == null);
            setVisible(chevron, title == null);
            if (title != null) {
                box.setStateDescription(null);
                box.setContentDescription(null);
                if (path != null) setVisible(path, false);
            } else {
                box.setStateDescription(root.getResources().getString(open ? R.string.viewer_url_hide : R.string.viewer_url_show));
                box.setContentDescription(hostText + ", " + root.getResources().getString(R.string.viewer_url_state));
                if (path != null) {
                    final String shown = displayPath(ViewerUrlBreaks.canonicalOf(url));
                    // Large text keeps the host on one line with just the disclosure (B DESIGN, large-text arrangements).
                    changed(path, shown);
                    setVisible(path, !open && !shown.isEmpty() && !dense(root.getContext()) && root.getResources().getConfiguration().fontScale < LARGEST_TEXT);
                }
            }
            if (chevron != null) chevron.setRotation(open ? 180f : 0f);
            syncOverline(root);
        };
        box.setTag(R.id.viewer_header_text, sync);
        if (NymViewerStatusStrip.find(root) != null)
            host.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                if (r - l != oldR - oldL) sync.run();
            });
        url.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { sync.run(); }
        });
        box.setOnClickListener(v -> {
            url.setVisibility(url.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            sync.run();
        });
        if (chevron != null) {
            chevron.setOnClickListener(v -> box.performClick());
            chevron.setFocusable(false); // the title block is the named, focusable target; the chevron only extends its touch area
            chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        sync.run();
    }

    /** The decorative overline yields at large text and on a short screen, and the empty import entry has none (its title says what it is). */
    private static void syncOverline(View root) {
        final View overline = root.findViewById(R.id.label), box = root.findViewById(R.id.viewer_header_text);
        if (overline == null) return;
        if (root.findViewById(R.id.nym_viewer_tools) != null) {
            setVisible(overline, false);
            return;
        }
        final boolean empty = box != null && box.getTag(R.id.viewer_host_title) instanceof String;
        setVisible(overline, !empty && !dense(root.getContext()) && root.getResources().getConfiguration().fontScale < LARGEST_TEXT);
    }

    /** The address path (and query/fragment) exactly as written after the host, for the collapsed path line; "" when there is none. */
    static String displayPath(String address) {
        final int scheme = address.indexOf("://");
        if (scheme < 0) return "";
        int start = address.indexOf('/', scheme + 3);
        for (final int mark : new int[] {address.indexOf('?', scheme + 3), address.indexOf('#', scheme + 3)})
            if (mark >= 0 && (start < 0 || mark < start)) start = mark;
        return start < 0 ? "" : address.substring(start);
    }

    /**
     * Archive import header, shared by {@code WebActivity.archiveCommittedChanged} and the host fixtures. Nothing committed: the
     * designed entry title with no overline, no source category and no file name (no claim about a snapshot that does not exist yet).
     * Committed: the saved-page overline, the source category line the Activity composes, and the snapshot's own name as the address.
     */
    public static void showArchiveHeader(View root, String sourceCategory, String name) {
        final boolean committed = sourceCategory != null;
        final TextView source = root.findViewById(R.id.archive_source_category);
        if (source != null) {
            setVisible(source, committed);
            if (committed) changed(source, sourceCategory);
        }
        if (root.findViewById(R.id.label) instanceof TextView overline) overline.setText(committed ? R.string.viewer_saved_page : R.string.preview);
        if (committed && root.findViewById(R.id.web_url) instanceof TextView url)
            url.setText(name == null ? root.getContext().getString(R.string.archive_snapshot) : name);
        final View box = root.findViewById(R.id.viewer_header_text);
        if (box == null) return;
        box.setTag(R.id.viewer_host_title, committed ? null : root.getContext().getString(zorro(root) ? R.string.archive_import_title_short : R.string.archive_import_title));
        if (box.getTag(R.id.viewer_header_text) instanceof Runnable sync) sync.run();
    }

    /**
     * The archive recovery panel's visibility rules: the panel itself, Display snapshot only while a snapshot is committed, Cancel only
     * while a child visit is pending, and Import again otherwise. Visibility only; every click is the Activity's.
     */
    public static void showArchiveRecovery(View root, boolean panel, boolean committed, boolean pendingChild) {
        // The designed empty import is just the entry: the snapshot panel (notice, Links) exists once a snapshot is committed or recovery is offered.
        setVisible(root.findViewById(R.id.archive_panel), committed || panel || pendingChild);
        setVisible(root.findViewById(R.id.archive_recovery_panel), panel);
        setVisible(root.findViewById(R.id.archive_display_snapshot), committed);
        setVisible(root.findViewById(R.id.archive_pending_cancel), pendingChild);
        setVisible(root.findViewById(R.id.archive_import_again), !pendingChild);
    }

    /**
     * The local-snapshot (import) viewer's chrome, one owner for {@code WebActivity.onCreate} and {@code updateNetworkDisplay}: no Save, no
     * online actions, no Inspect or Network details, the import entry and the snapshot panel. Zorro states the fixed snapshot policy in
     * its masthead band (offline, scripts off, no network resources: SPEC B-4); Clear has no status band for a local snapshot.
     */
    public static void showImportMode(View root) {
        // Renderer setup can finish after the first frame. Hide online controls immediately.
        setVisible(root.findViewById(R.id.tor_javascript_panel), false);
        setVisible(root.findViewById(R.id.native_forms_notice), false);
        setVisible(root.findViewById(R.id.action_reload), false);
        final View page = root.findViewById(R.id.activity_web_view);
        snapshotControls(root, shown(root, R.id.archive_form_recovery)
                || page != null && page.getVisibility() == View.VISIBLE);
        setVisible(root.findViewById(R.id.viewer_online_actions), false);
        setVisible(root.findViewById(R.id.advanced), false);
        setVisible(root.findViewById(R.id.viewer_network_details_toggle), false);
        final View panel = root.findViewById(R.id.viewer_network_panel);
        // The Direct viewer's check pills are online notices: a local snapshot never draws them, wherever the skin hosts them (Clear keeps them in the notices window).
        setVisible(root.findViewById(R.id.viewer_direct_checks), false);
        if (!zorro(root) || panel == null || !(root.findViewById(R.id.viewer_route_summary) instanceof TextView route)) { setVisible(panel, false); return; }
        setVisible(panel, true);
        for (final int id : new int[] {R.id.viewer_page_summary, R.id.viewer_scripts_pill, R.id.viewer_sep1, R.id.viewer_sep2,
                R.id.viewer_sep3, R.id.viewer_requests_summary, R.id.viewer_route_reason, R.id.viewer_direct_checks})
            setVisible(root.findViewById(id), false);
        changed(route, root.getContext().getString(R.string.archive_import_status));
        final Drawable icon = root.getContext().getDrawable(R.drawable.e_ic_offline);
        if (icon != null) { icon.mutate().setTint(route.getCurrentTextColor()); startIcon(route, icon); route.setCompoundDrawablePadding(Math.round(6 * root.getResources().getDisplayMetrics().density)); }
        route.setClickable(false);
        route.setContentDescription(null);
    }

    public static String hostOf(String address) {
        final String host = address.isEmpty() ? null : Uri.parse(address).getHost();
        return host == null || host.isEmpty() ? address : host;
    }

    /**
     * Arrange the original dock actions using their existing compact and large-text modes.
     * The Direct and Tor Viewer actions share each row equally.
     */
    public static void arrangeTaskBar(View root, float fontScale) {
        for (final int id : new int[] {R.id.action_reload_label, R.id.add_address_label, R.id.advanced_label,
                R.id.viewer_network_details_toggle_label}) {
            if (!(root.findViewById(id) instanceof TextView label)) continue;
            label.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
            label.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        }
        // Zorro's request count is a corner badge on the icon disc's rim at every size (the template shows no count over the glyph).
        if (root.findViewById(R.id.request_counter_value) instanceof TextView counter && counter.getParent() instanceof android.widget.FrameLayout
                && root.findViewById(R.id.viewer_task_bar) instanceof LinearLayout dock) cornerBadge(counter, dock.getParent());
        if (dense(root.getContext()) && root.findViewById(R.id.viewer_task_bar) instanceof LinearLayout row) {
            // One row of four 48dp+ icon targets: labels stay as content descriptions and tooltips, so the stage keeps its height.
            for (final int id : new int[] {R.id.action_reload_label, R.id.add_address_label, R.id.advanced_label,
                    R.id.viewer_network_details_toggle_label}) {
                final View label = root.findViewById(id);
                if (label instanceof TextView text) {
                    ((View) label.getParent()).setTooltipText(((View) label.getParent()).getContentDescription());
                    label.setVisibility(View.GONE);
                }
            }
            for (int i = 0; i < row.getChildCount(); i++) row.getChildAt(i).setMinimumHeight(Math.round(48 * root.getResources().getDisplayMetrics().density));
            // With no label the Inspect count rides the icon's top-right corner instead of covering the glyph.
            if (root.findViewById(R.id.request_counter_value) instanceof TextView badge) {
                if (badge.getParent() instanceof android.widget.FrameLayout) cornerBadge(badge, row.getParent()); // Zorro: a corner badge; Clear keeps the count beside the icon
                else badge.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
            }
            return;
        }
        if (!(root.findViewById(R.id.viewer_task_bar) instanceof LinearLayout bar) || bar.getChildCount() != 4) return;
        fitDockLabels(root, bar);
    }

    static void fitDockLabels(View root, LinearLayout bar) {
        fitDockLabels(root, bar, false);
    }

    static void fitDockLabels(View root, LinearLayout bar, boolean compactRecovery) {
        if (bar == null) return;
        DockArrangement arrangement = bar.getTag(R.id.viewer_task_bar) instanceof DockArrangement prior ? prior : null;
        if (arrangement == null) {
            if (bar.getChildCount() != 4) return;
            arrangement = new DockArrangement(root, bar);
            bar.setTag(R.id.viewer_task_bar, arrangement);
            final DockArrangement current = arrangement;
            root.getViewTreeObserver().addOnGlobalLayoutListener(current::afterLayout);
        }
        arrangement.compactRecovery = compactRecovery;
        arrangement.arrange(bar.getWidth() > 0 ? bar.getWidth() : Math.round(root.getResources().getConfiguration().screenWidthDp
                * root.getResources().getDisplayMetrics().density));
    }

    /** Measured labels and content height choose the arrangement, retaining the existing dense icon mode.
     * Original items, callbacks, ids and targets survive every narrow/wide transition. */
    private static final class DockArrangement {
        private final View root;
        private final LinearLayout bar;
        private final boolean equalWeights;
        private final View[] items = new View[4];
        private final int[] ids = {R.id.action_reload_label, R.id.add_address_label, R.id.advanced_label,
                R.id.viewer_network_details_toggle_label};
        private final int[] originalMinimumHeights = new int[4];
        private final CharSequence[] measuredLabels = new CharSequence[4];
        private int columns = -1, measuredWidth, labelledHeight;
        private boolean compactRecovery;
        private int coveredRecoveryHeight = -1, coveredDockWidth;
        DockArrangement(View root, LinearLayout bar) {
            this.root = root;
            this.bar = bar;
            final var workspace = InspectorWorkspace.find(root);
            equalWeights = workspace != null && workspace.offersConsoleShortcut();
            for (int i = 0; i < items.length; i++) {
                items[i] = bar.getChildAt(i);
                originalMinimumHeights[i] = items[i].getMinimumHeight();
            }
        }
        void afterLayout() {
            final int width = bar.getWidth();
            if (width <= 0) return;
            if (measuredWidth != width) { measuredWidth = width; labelledHeight = 0; }
            if (columns > 0) labelledHeight = bar.getHeight();
            arrange(width);
        }
        void coverRecoveryBar(View state) {
            // Details borrows the recovery space. Keep that space out of the dock's height budget.
            coveredRecoveryHeight = state == null || state.getVisibility() == View.GONE ? -1 : state.getHeight();
            coveredDockWidth = bar.getWidth();
        }

        private boolean leavesNoticeRoom(float density, int width) {
            if (root.getHeight() <= 0 || labelledHeight <= 0) return true; // measure the labelled composition first
            final View header = root.findViewById(R.id.viewer_top), state = root.findViewById(R.id.viewer_state_bar);
            final View wrapper = root.findViewById(R.id.viewer_task_bar_wrap);
            final int chrome = wrapper == null ? 0 : Math.max(0, wrapper.getHeight() - bar.getHeight());
            final int recoveryHeight = width == coveredDockWidth && coveredRecoveryHeight >= 0
                    ? coveredRecoveryHeight : state == null || state.getVisibility() == View.GONE ? 0 : state.getHeight();
            final int remaining = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom() - chrome
                    - (header == null || header.getVisibility() == View.GONE ? 0 : header.getHeight())
                    - recoveryHeight - labelledHeight;
            return remaining >= Math.round(MINIMUM_DP * density);
        }
        void arrange(int width) {
            if (measuredWidth != width) { measuredWidth = width; labelledHeight = 0; }
            final float density = bar.getResources().getDisplayMetrics().density;
            final float available = width - bar.getPaddingLeft() - bar.getPaddingRight();
            if (available <= 0) return;
            final float[] needs = new float[4];
            float sum = 0, longest = 0;
            for (int i = 0; i < items.length; i++) {
                if (!(items[i].findViewById(ids[i]) instanceof TextView label)) return;
                if (!android.text.TextUtils.equals(measuredLabels[i], label.getText())) {
                    measuredLabels[i] = label.getText().toString(); labelledHeight = 0;
                }
                if (label.getHyphenationFrequency() != android.text.Layout.HYPHENATION_FREQUENCY_NONE) label.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                if (label.getMaxLines() != Integer.MAX_VALUE) label.setMaxLines(Integer.MAX_VALUE);
                // Keep the row breakpoint when the closed caption is shortened or Tor Details covers recovery.
                final CharSequence breakpointLabel = equalWeights && ids[i] == R.id.viewer_network_details_toggle_label
                        && (!items[i].isSelected() || coveredRecoveryHeight >= 0)
                        ? label.getContext().getText(R.string.viewer_details_short) : label.getText();
                needs[i] = Math.max(48 * density, android.text.Layout.getDesiredWidth(breakpointLabel, label.getPaint())
                        + label.getCompoundPaddingLeft() + label.getCompoundPaddingRight()
                        + items[i].getPaddingLeft() + items[i].getPaddingRight() + 4 * density);
                sum += needs[i]; longest = Math.max(longest, needs[i]);
            }
            // Four pinned labelled rows can consume the entire content stage.
            // Reuse the existing compact icon row when even two labels cannot fit.
            // Their complete command names remain on the original targets/tooltips.
            final int next = compactRecovery || dense(bar.getContext()) || !leavesNoticeRoom(density, width) ? 0
                    : sum <= available ? 4 : longest * 2 <= available ? 2 : 0;
            final int rowColumns = next == 0 ? 4 : next;
            for (int i = 0; i < items.length; i++) {
                final View label = items[i].findViewById(ids[i]);
                final int visibility = next == 0 ? View.GONE : View.VISIBLE;
                if (label.getVisibility() != visibility) label.setVisibility(visibility);
                final int minimum = next == 0 ? Math.round(48 * density) : originalMinimumHeights[i];
                if (items[i].getMinimumHeight() != minimum) items[i].setMinimumHeight(minimum);
                if (next == 0) items[i].setTooltipText(items[i].getContentDescription());
            }
            if (next != columns) {
                for (View item : items) if (item.getParent() instanceof android.view.ViewGroup parent) parent.removeView(item);
                bar.removeAllViews();
                bar.setOrientation(rowColumns == 4 ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                for (int n = 0; n < items.length; n += rowColumns) {
                    final LinearLayout row;
                    if (rowColumns == 4) row = bar;
                    else {
                        row = new LinearLayout(bar.getContext());
                        row.setBaselineAligned(false);
                        final var rp = new LinearLayout.LayoutParams(-1, -2);
                        rp.topMargin = n == 0 ? 0 : Math.round(8 * density);
                        bar.addView(row, rp);
                    }
                    for (int i = n; i < n + rowColumns; i++) row.addView(items[i], new LinearLayout.LayoutParams(0, -2, 1));
                }
                columns = next;
            }
            for (int i = 0; i < items.length; i++) {
                final var params = (LinearLayout.LayoutParams) items[i].getLayoutParams();
                final float weight = next == 4 && !equalWeights ? needs[i] : 1;
                if (params.weight != weight) { params.weight = weight; items[i].setLayoutParams(params); }
            }
        }
    }

    /**
     * The Inspect request count as a corner badge on the icon disc: gravity top-end, a fixed dp size (the count is a decoration; scaling it
     * with the text size let it grow over the glyph at 200%), shifted so only the disc's rim is covered. Never over the 24dp glyph.
     */
    static void cornerBadge(TextView badge, android.view.ViewParent stop) {
        final float density = badge.getResources().getDisplayMetrics().density;
        // Readable at large text: the count follows the user's text size up to 1.5x (it is a numeral on a 48dp disc, so beyond that it would cover the glyph).
        final float scale = Math.max(1f, Math.min(badge.getResources().getConfiguration().fontScale, 1.5f));
        badge.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 11 * scale);
        badge.setMinWidth(Math.round(18 * density * scale));
        badge.setIncludeFontPadding(false);
        if (badge.getLayoutParams() instanceof android.widget.FrameLayout.LayoutParams params) {
            params.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
            badge.setLayoutParams(params);
        }
        badge.setTranslationX(8 * density); badge.setTranslationY(-2 * density);
        if (badge.getTag(R.id.request_counter_value) == null) {
            // A wider count (two or three digits, or a larger text size) grows to the END, never over the 24dp glyph: the disc's rim stays the anchor.
            // The listener belongs to the corner placement only: it is detached (releaseCornerBadge) when the badge leaves the icon disc, and it
            // acts only while the disc is still the badge's parent.
            final View.OnLayoutChangeListener keepAtRim = (v, l, t, r, b, ol, ot, or, ob) -> {
                if (!(v.getParent() instanceof android.widget.FrameLayout)) return;
                final float want = Math.max(8 * density, (r - l) - 12 * density);
                if (v.getTranslationX() != want) v.setTranslationX(want);
            };
            badge.setTag(R.id.request_counter_value, keepAtRim);
            badge.addOnLayoutChangeListener(keepAtRim);
        }
        for (var parent = badge.getParent(); parent instanceof android.view.ViewGroup group && group != stop; parent = group.getParent())
            group.setClipChildren(false);
    }

    /** Ends the corner placement: the badge sits wherever its new parent puts it, with no translation and no rim listener left behind. */
    static void releaseCornerBadge(TextView badge) {
        if (badge.getTag(R.id.request_counter_value) instanceof View.OnLayoutChangeListener keepAtRim) badge.removeOnLayoutChangeListener(keepAtRim);
        badge.setTag(R.id.request_counter_value, null);
        badge.setTranslationX(0); badge.setTranslationY(0);
    }

    /**
     * At large text the debugger's Step/Drop/Run follow the paused summary and come BEFORE the queue rows (E's 200% template puts them
     * straight after the summary; the rows are observation, the commands act on the first of them), so they are in the first frame
     * instead of below a tall queue. Only the commands' parent row moves within its card; ids, listeners, enabled flags and the queue
     * are untouched. At ordinary text the queue comes first as before. Idempotent.
     */
    static void arrangeInspectorCommands(View root) {
        final View step = root.findViewById(R.id.action_step), queue = root.findViewById(R.id.debug_queue);
        if (step == null || queue == null || !(queue.getParent() instanceof android.view.ViewGroup card)) return;
        View commands = step;
        while (commands != null && commands.getParent() != card) commands = commands.getParent() instanceof View p ? p : null;
        if (commands == null) return;
        final boolean first = root.getResources().getConfiguration().fontScale >= 1.3f;
        // Zorro's Step/Drop row at large text (1.3 and up):
        if (root.getResources().getConfiguration().fontScale >= 1.3f && root.findViewById(R.id.action_drop) instanceof View drop
                && step.getParent() == drop.getParent() && step.getParent() instanceof LinearLayout pair
                && step.getLayoutParams() instanceof LinearLayout.LayoutParams stepParams
                && drop.getLayoutParams() instanceof LinearLayout.LayoutParams dropParams && stepParams.width == 0 && dropParams.width == 0 && pair.getChildCount() == 2
                && !dropFitsHalfRow(root, drop)) {
            // Step and Drop stack as full-width rows (only when Drop's one-line label does not fit its half of the row): a half-width Drop wraps its label to two lines and MaterialButton then leaves the glyph
            // without a slot (host probe: round10 drop-icon-probe.txt, compoundPaddingStart == paddingStart), so the template's x icon vanished.
            // Full width keeps every label on one line with its icon, like Run. Same buttons, ids, listeners and order.
            pair.setOrientation(LinearLayout.VERTICAL);
            stepParams.width = dropParams.width = LinearLayout.LayoutParams.MATCH_PARENT;
            stepParams.weight = dropParams.weight = 0;
            stepParams.setMarginEnd(0); dropParams.setMarginStart(0);
            dropParams.topMargin = Math.round(2 * root.getResources().getDisplayMetrics().density);
            step.setLayoutParams(stepParams); drop.setLayoutParams(dropParams);
            // Three stacked rows would push Run below the task bar by a few pixels; their vertical padding tightens (each stays >= 48dp).
            final int vertical = Math.round(5 * root.getResources().getDisplayMetrics().density);
            for (final int id : new int[] {R.id.action_step, R.id.action_drop, R.id.action_run})
                if (root.findViewById(id) instanceof View command)
                    command.setPaddingRelative(command.getPaddingStart(), vertical, command.getPaddingEnd(), vertical);
        }
        // A word that still does not fit its half breaks at a syllable with a hyphen, like the dock labels, never in the middle of the word.
        if (first) for (final int id : new int[] {R.id.action_step, R.id.action_drop, R.id.action_run})
            if (root.findViewById(id) instanceof TextView text) {
                text.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
                text.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
            }
        final int queueAt = card.indexOfChild(queue), commandsAt = card.indexOfChild(commands);
        if (first != commandsAt < queueAt) {
            card.removeView(commands);
            card.addView(commands, first ? card.indexOfChild(queue) : card.indexOfChild(queue) + 1);
        }
        // At large text the explanation of the switch ("paused requests wait until you decide...") follows the commands instead of preceding them, so the
        // commands the person acts with are in the first frame; the text stays in the pane, whole, directly below them.
        final View hint = card.findViewById(R.id.debug_pause_hint), after = card.findViewById(R.id.debug_paused);
        if (hint != null && hint.getParent() == card && after != null && after.getParent() == card) {
            final boolean below = card.indexOfChild(hint) > card.indexOfChild(commands);
            if (first && !below) { card.removeView(hint); card.addView(hint, card.indexOfChild(commands) + 1); }
            else if (!first && below) { card.removeView(hint); card.addView(hint, card.indexOfChild(after)); }
        }
    }

    /**
     * Whether Drop's one-line label (glyph, gap, paddings) fits the half row it gets beside Step at the largest text. A wrapped
     * two-line Drop loses its glyph in MaterialButton (host probe), so a label that would wrap is given a full-width row instead.
     * The row width is estimated from the screen (the inspector card's side insets); the label is measured with the button's own paint.
     */
    private static boolean dropFitsHalfRow(View root, View drop) {
        if (!(drop instanceof TextView label)) return true;
        final float density = root.getResources().getDisplayMetrics().density;
        final float row = root.getResources().getDisplayMetrics().widthPixels - 76 * density; // Step + Drop share this row in equal halves
        final float glyph = label instanceof com.google.android.material.button.MaterialButton button ? button.getIconSize() + button.getIconPadding() : 0;
        final float need = label.getPaint().measureText(label.getText().toString()) + glyph + label.getPaddingStart() + label.getPaddingEnd();
        return need <= row / 2f;
    }

    /**
     * Clear's three section buttons share one row at ordinary text. At the largest text each label would be a third of the width and
     * end in an ellipsis, so the same control (same buttons, ids, check state and listeners) stacks vertically and every label is whole.
     */
    private static void arrangeInspectorSections(com.google.android.material.button.MaterialButtonToggleGroup group) {
        if (group.getResources().getConfiguration().fontScale < LARGEST_TEXT
                || group.getOrientation() == LinearLayout.VERTICAL) return;
        group.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < group.getChildCount(); i++)
            if (group.getChildAt(i).getLayoutParams() instanceof LinearLayout.LayoutParams params) {
                params.width = -1; params.weight = 0;
                group.getChildAt(i).setLayoutParams(params);
            }
    }

    /**
     * Clear's Inspector section control: Debugger, Console and Requests jump to the matching pane of the one existing scroll.
     * Nothing is hidden or reordered, every pane stays reachable, and no debugger/console/request command changes. Idempotent.
     */
    public static void bindInspectorSections(View root) {
        for (final int id : new int[] {R.id.enable_debug, R.id.debug_pause_hint}) // long localized words break at syllables, never mid-word
            if (root.findViewById(id) instanceof TextView text) {
                text.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
                text.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
            }
        arrangeInspectorCommands(root);
        if (!(root.findViewById(R.id.inspector_sections) instanceof com.google.android.material.button.MaterialButtonToggleGroup group)
                || !(root.findViewById(R.id.viewer_details_scroll) instanceof android.widget.ScrollView scroll)) return;
        arrangeInspectorSections(group);
        group.clearOnButtonCheckedListeners();
        group.addOnButtonCheckedListener((owner, id, checked) -> { if (checked) jumpToInspectorSection(root, id); });
        if (group.getCheckedButtonId() == View.NO_ID) group.check(R.id.inspector_section_debugger);
    }

    // ---- Inline "Request still paused" prompt and Clear's pinned debugger command bar (views only) ----

    /**
     * Whether the prompt can be asked inline: this layout has the slot and the Inspect pane that holds it is open. The slot's actual place
     * inside the pane is made visible by {@link #revealInlinePrompt} when it is drawn, so an open pane never hides the question; with the
     * pane closed the Activity keeps its modal dialog.
     */
    public static boolean inlinePromptVisible(View root) {
        return root.findViewById(R.id.debug_prompt_panel) != null && shown(root, R.id.advanced_layout);
    }

    /** Draws the prompt in the Debugger section with the Activity's message; the answers are the Activity's listeners on the same ids. */
    public static void showInlinePrompt(View root, CharSequence message) {
        final View panel = root.findViewById(R.id.debug_prompt_panel);
        if (panel == null) return;
        final boolean fresh = panel.getVisibility() != View.VISIBLE;
        if (root.findViewById(R.id.debug_prompt_message) instanceof TextView promptText && !message.toString().equals(promptText.getText().toString()))
            ViewerUrlBreaks.show(promptText, message, ViewerUrlBreaks.Kind.URL, true);
        setVisible(panel, true);
        setVisible(root.findViewById(R.id.debug_prompt_keep), true);
        // Zorro's single Run button is the prompt's third answer: while asked it states its whole consequence, as the canonical dialog does.
        if (InspectorWorkspace.find(root) == null && root.findViewById(R.id.inspector_command_bar) == null && root.findViewById(R.id.action_run) instanceof TextView run)
            changed(run, root.getContext().getString(R.string.debug_prompt_run));
        arrangePromptActions(root);
        if (fresh) {
            final var compact = InspectorWorkspace.find(root);
            if (compact != null) compact.dismissDialogs();
            panel.setTag(R.id.debug_prompt_panel, Boolean.TRUE); // reveal once, when the first laid-out frame knows the slot's bounds
            if (panel.isAttachedToWindow()) panel.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                @Override public void onGlobalLayout() {
                    if (panel.getTag(R.id.debug_prompt_panel) != null && panel.getHeight() > 0) { arrangePromptActions(root); revealInlinePrompt(root); }
                    if (panel.getTag(R.id.debug_prompt_panel) == null && panel.getViewTreeObserver().isAlive())
                        panel.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                }
            });
        }
        syncInspectorBar(root);
    }

    public static void hideInlinePrompt(View root) {
        final View panel = root.findViewById(R.id.debug_prompt_panel);
        if (panel != null) panel.setTag(R.id.debug_prompt_panel, null);
        setVisible(panel, false);
        setVisible(root.findViewById(R.id.debug_prompt_keep), false);
        if (InspectorWorkspace.find(root) == null && root.findViewById(R.id.inspector_command_bar) == null && root.findViewById(R.id.action_run) instanceof TextView run)
            changed(run, root.getContext().getString(R.string.run_all));
        syncInspectorBar(root);
    }

    public static boolean inlinePromptShown(View root) {
        final View panel = root.findViewById(R.id.debug_prompt_panel);
        return panel != null && panel.getVisibility() == View.VISIBLE;
    }

    /**
     * Scrolls the Inspect pane, once per presentation, so the asking prompt lies inside its visible window: wholly when it fits, from its top
     * when it is taller than the window. Needs a laid-out prompt (called after layout by the viewer's layout listener and by the host's second
     * pass); the user's later scrolling is never undone. Returns whether the prompt is now inside the window.
     */
    public static boolean revealInlinePrompt(View root) {
        final View panel = root.findViewById(R.id.debug_prompt_panel), scroll = root.findViewById(R.id.viewer_details_scroll);
        if (panel == null || !(scroll instanceof android.widget.ScrollView sv) || sv.getChildCount() == 0
                || panel.getVisibility() != View.VISIBLE || panel.getHeight() == 0 || sv.getHeight() == 0) return false;
        int y = 0;
        for (View v = panel; v != null && v != sv.getChildAt(0); v = v.getParent() instanceof View p ? p : null) y += v.getTop();
        int bottom = y + panel.getHeight();
        // Zorro's answers follow the bubble in the command group below it (Keep waiting last): keep them with the question when they fit.
        final View keep = root.findViewById(R.id.debug_prompt_keep);
        int span = bottom;
        if (keep != null && keep.getVisibility() == View.VISIBLE && keep.getHeight() > 0
                && isInside(keep, sv) && !isInside(keep, panel)) {
            int ky = 0;
            for (View v = keep; v != null && v != sv.getChildAt(0); v = v.getParent() instanceof View p ? p : null) ky += v.getTop();
            span = Math.max(span, ky + keep.getHeight());
        }
        if (panel.getTag(R.id.debug_prompt_panel) != null) {
            // The presentation stays pending through the layouts its own scroll causes and ends at the first layout that needs no further scroll.
            final int before = sv.getScrollY();
            final int margin = Math.round(8 * root.getResources().getDisplayMetrics().density);
            if (y < sv.getScrollY() || span - y > sv.getHeight()) sv.scrollTo(0, Math.max(0, y - margin));
            else if (span > sv.getScrollY() + sv.getHeight()) sv.scrollTo(0, Math.max(0, span + margin - sv.getHeight()));
            if (sv.getScrollY() == before) panel.setTag(R.id.debug_prompt_panel, null);
        }
        return y >= sv.getScrollY() && y < sv.getScrollY() + sv.getHeight();
    }

    private static boolean isInside(View child, View ancestor) {
        for (View v = child; v != null; v = v.getParent() instanceof View p ? p : null) if (v == ancestor) return true;
        return false;
    }

    /**
     * Clear's four prompt answers share two rows (Keep waiting and Step; Drop oldest and Run all, debug off). A button whose whole one-line
     * label does not fit its half of the row takes a full-width row instead, so no label wraps (a wrapped button loses its glyph) and each
     * stays a whole 48dp target. Same buttons, ids and listeners; nothing here answers the question. Idempotent.
     */
    static void arrangePromptActions(View root) {
        if (!(root.findViewById(R.id.debug_prompt_actions) instanceof LinearLayout box)
                || !(root.findViewById(R.id.debug_prompt_row1) instanceof LinearLayout row1)
                || !(root.findViewById(R.id.debug_prompt_row2) instanceof LinearLayout row2)) return;
        final float density = root.getResources().getDisplayMetrics().density;
        // The row's own width once laid out; before that the pane's (a wide side pane is 400dp; a phone's is the screen less the sheet gutters and the panel padding).
        final boolean wide = root.getResources().getConfiguration().screenWidthDp >= 600;
        final int available = box.getWidth() > 0 ? box.getWidth()
                : Math.round(((wide ? 400 : Math.max(root.getResources().getConfiguration().screenWidthDp, 0)) - 56) * density);
        boolean stacked = false;
        for (final int id : new int[] {R.id.debug_prompt_keep, R.id.debug_prompt_step, R.id.debug_prompt_drop, R.id.debug_prompt_run})
            if (root.findViewById(id) instanceof com.google.android.material.button.MaterialButton button) {
                final float need = button.getPaint().measureText(button.getText().toString()) + button.getIconSize() + button.getIconPadding()
                        + button.getPaddingStart() + button.getPaddingEnd() + Math.round(6 * density) + 2;
                stacked |= need > available / 2f;
            }
        for (final LinearLayout row : new LinearLayout[] {row1, row2}) {
            row.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            for (int i = 0; i < row.getChildCount(); i++)
                if (row.getChildAt(i).getLayoutParams() instanceof LinearLayout.LayoutParams params) {
                    params.width = stacked ? -1 : 0;
                    params.weight = stacked ? 0 : 1;
                    row.getChildAt(i).setLayoutParams(params);
                }
        }
        box.setOrientation(LinearLayout.VERTICAL);
    }

    /** The Tor dock can restart an in-flight or stopped load. Leave its command and enabled state alone. */
    static void torDockReload(View dock, boolean reload) {
        if (reload == Boolean.TRUE.equals(dock.getTag(R.id.action_reload_label))) return;
        dock.setTag(R.id.action_reload_label, reload);
        final TextView label = dock.findViewById(R.id.action_reload_label);
        label.setText(reload ? R.string.nym_viewer_reload : R.string.reload);
        final String description = dock.getContext().getString(dockDescription(dock));
        dock.setContentDescription(description);
        androidx.core.view.ViewCompat.setTooltipText(dock, description);
    }

    private static int dockDescription(View dock) {
        return dock != null && Boolean.TRUE.equals(dock.getTag(R.id.action_reload_label))
                ? R.string.nym_viewer_reload_description : R.string.viewer_load_description;
    }

    /**
     * Clear's pinned Step oldest / Drop oldest / Run all / Reload row sits at the foot of the Inspect pane while the Debugger is open and
     * no inline prompt is asking (the prompt carries the same decisions, so no action appears twice). The three debugger buttons are the
     * original views with their ids and listeners; Reload forwards to the dock's Reload command and copies its enabled look. Idempotent.
     */
    public static void syncInspectorBar(View root) {
        final var compact = InspectorWorkspace.find(root);
        if (compact != null) {
            compact.render();
            return;
        }
        final boolean nym = root.findViewById(R.id.nym_debug_commands) != null;
        for (int[] item : new int[][] {{R.id.action_step, R.string.viewer_step_description}, {R.id.action_drop, R.string.viewer_drop_description},
                {R.id.action_run, R.string.viewer_run_description}, {R.id.debug_prompt_step, R.string.viewer_step_description},
                {R.id.debug_prompt_drop, R.string.debug_prompt_drop_description}, {R.id.debug_prompt_run, R.string.viewer_run_description},
                {R.id.action_reload_command, nym ? R.string.nym_viewer_reload_description : R.string.viewer_load_description},
                {R.id.action_reload, dockDescription(root.findViewById(R.id.action_reload))}}) {
            final View action = root.findViewById(item[0]);
            if (action != null) { action.setContentDescription(root.getContext().getString(item[1])); androidx.core.view.ViewCompat.setTooltipText(action, root.getContext().getString(item[1])); }
        }
        final View bar = root.findViewById(R.id.inspector_command_bar);
        if (bar == null && !nym) return;
        if (bar != null && !nym) {
            pillCommands(bar);
            arrangeInspectorBar(bar);
            final View prompt = root.findViewById(R.id.debug_prompt_panel);
            final boolean show = shown(root, R.id.advanced_layout) && (prompt == null || prompt.getVisibility() != View.VISIBLE);
            setVisible(bar, show);
            setVisible(root.findViewById(R.id.inspector_command_divider), show);
        }
        final View dock = root.findViewById(R.id.action_reload), command = root.findViewById(R.id.action_reload_command);
        if (dock != null && command != null) {
            if (command.isEnabled() != dock.isEnabled()) command.setEnabled(dock.isEnabled());
            if (command.getAlpha() != dock.getAlpha()) command.setAlpha(dock.getAlpha());
        }
    }

    /**
     * B DESIGN "Debugger bar" ({@code viewer_debugger}): a pinned row of four (its 200% original keeps one row with multi-line labels; see arrangeInspectorBar); each of the four
     * actions is a small icon pill (Step oldest filled, the others outlined) with its label BELOW the pill, in the primary colour, using the whole column's width; a label is
     * never drawn inside the pill's outline. The same MaterialButtons keep their ids, texts,
     * listeners, enabled looks and whole-column 48dp targets: only the button's own fill and outline move into its icon. Done once per button.
     */
    private static void pillCommands(View barView) {
        final int[][] commands = {{R.id.action_step, R.drawable.b_ic_step}, {R.id.action_drop, R.drawable.b_ic_delete}, {R.id.action_run, R.drawable.b_ic_play}, {R.id.action_reload_command, R.drawable.b_ic_refresh}};
        for (final int[] command : commands) {
            if (!(barView.findViewById(command[0]) instanceof com.google.android.material.button.MaterialButton button) || button.getTag(R.id.inspector_command_bar) != null) continue;
            final Context c = button.getContext();
            final float density = c.getResources().getDisplayMetrics().density;
            final boolean primary = command[0] == R.id.action_step;
            final Drawable glyph = c.getDrawable(command[1]);
            if (glyph == null) continue;
            button.setTag(R.id.inspector_command_bar, Boolean.TRUE);
            if (c.getResources().getConfiguration().screenWidthDp <= 360) {
                button.setPaddingRelative(Math.round(density), button.getPaddingTop(), Math.round(density), button.getPaddingBottom());
                if (button.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams lp) { lp.setMarginStart(Math.round(density)); lp.setMarginEnd(Math.round(density)); }
            }
            final int size = button.getIconSize() > 0 ? button.getIconSize() : Math.round(20 * density);
            final android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
            final int width = size + Math.round(32 * density), height = size + Math.round(10 * density);
            pill.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            pill.setCornerRadius(height / 2f);
            pill.setSize(width, height);
            if (primary) pill.setColor(c.getColorStateList(R.color.b_btn_filled_bg));
            else { pill.setColor(ColorStateList.valueOf(android.graphics.Color.TRANSPARENT)); pill.setStroke(Math.max(1, Math.round(density)), c.getColorStateList(R.color.b_btn_outlined_stroke)); }
            final Drawable mark = glyph.mutate();
            // the glyph follows the button's state like its pill and label (a disabled command is unavailable as a whole); the button passes its state to the compound drawable
            mark.setTintList(c.getColorStateList(primary ? R.color.b_btn_filled_fg : R.color.b_btn_outlined_fg));
            final android.graphics.drawable.LayerDrawable icon = new android.graphics.drawable.LayerDrawable(new Drawable[] {pill, mark});
            icon.setLayerSize(0, width, height);
            icon.setLayerSize(1, size, size);
            icon.setLayerGravity(1, android.view.Gravity.CENTER);
            icon.setBounds(0, 0, width, height);
            // the pill is the button's top compound drawable with explicit bounds (MaterialButton sizes its own icon square, which would not be the pill), above the label
            button.setIcon(null);
            button.setCompoundDrawablesRelative(null, icon, null, null);
            button.setCompoundDrawablePadding(Math.round(4 * density));
            button.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
            button.setStrokeWidth(0);
            button.setTextColor(c.getColorStateList(R.color.b_btn_outlined_fg));
            button.setTag(R.id.whole_words, Boolean.TRUE); // (a ViewerWordButton then hyphenates only a word wider than its column)
        }
    }

    /** Keep the original row when its words fit; otherwise use two rows with the same four commands.
     * No font or target changes. Reversible from the actual pane width. */
    private static void arrangeInspectorBar(View barView) {
        if (!(barView instanceof LinearLayout bar)) return;
        final boolean grouped = bar.getOrientation() == LinearLayout.VERTICAL;
        final java.util.List<View> commands = new java.util.ArrayList<>();
        if (grouped) { for (int r = 0; r < bar.getChildCount(); r++) if (bar.getChildAt(r) instanceof LinearLayout row) for (int i = 0; i < row.getChildCount(); i++) commands.add(row.getChildAt(i)); }
        else for (int i = 0; i < bar.getChildCount(); i++) commands.add(bar.getChildAt(i));
        if (commands.size() != 4) return;
        final float density = bar.getResources().getDisplayMetrics().density;
        final android.content.res.Configuration configuration = bar.getResources().getConfiguration();
        // before layout: a phone's sheet is the screen's width, a wide window's Inspect pane 400dp (as arrangePromptActions)
        final int width = bar.getWidth() > 0 ? bar.getWidth() : Math.round((configuration.screenWidthDp >= 600 ? 400 : Math.max(configuration.screenWidthDp, 0)) * density);
        final int quarter = (width - bar.getPaddingLeft() - bar.getPaddingRight()) / 4;
        boolean fits = quarter > 0;
        for (final View command : commands) {
            if (!fits) break;
            if (!(command instanceof TextView label) || label.getText().length() == 0) continue;
            final int margins = command.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams m ? m.leftMargin + m.rightMargin : 0;
            final int room = quarter - margins - label.getCompoundPaddingLeft() - label.getCompoundPaddingRight();
            if (room <= 0) { fits = false; break; }
            // the label's own rule (ViewerWordButton): whole words; only a word wider than its column hyphenates
            final CharSequence text = label.getText();
            final int hyphenation = ViewerWordRow.longestWord(label) > room ? android.text.Layout.HYPHENATION_FREQUENCY_NORMAL : android.text.Layout.HYPHENATION_FREQUENCY_NONE;
            final int lines = android.text.StaticLayout.Builder.obtain(text, 0, text.length(), label.getPaint(), room).setBreakStrategy(label.getBreakStrategy())
                    .setHyphenationFrequency(hyphenation).setIncludePad(label.getIncludeFontPadding()).setLineSpacing(label.getLineSpacingExtra(), label.getLineSpacingMultiplier())
                    .setTextDirection(android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR).build().getLineCount();
            fits = ViewerWordRow.longestWord(label) <= room && lines <= Math.max(1, label.getMaxLines() == Integer.MAX_VALUE ? 3 : label.getMaxLines());
        }
        if (fits == !grouped) return;
        if (grouped) for (int r = bar.getChildCount() - 1; r >= 0; r--) if (bar.getChildAt(r) instanceof LinearLayout row) row.removeAllViews();
        bar.removeAllViews();
        if (fits) {
            bar.setOrientation(LinearLayout.HORIZONTAL);
            for (final View command : commands) bar.addView(command);
            return;
        }
        final var first = new LinearLayout(bar.getContext());
        final var second = new LinearLayout(bar.getContext());
        first.setBaselineAligned(false);
        second.setBaselineAligned(false);
        for (int n = 0; n < 4; n++) (n < 2 ? first : second).addView(commands.get(n));
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.addView(first, new LinearLayout.LayoutParams(-1, -2));
        bar.addView(second, new LinearLayout.LayoutParams(-1, -2));
    }

    /**
     * The Inspect request count in every place the designs show it: the dock's count (beside the icon in Clear, on the disc in Zorro), the
     * Inspect command's spoken name ("Inspect, 37 requests"), Zorro's status-line item and Inspector subtitle, and Clear's request pill in the
     * Inspector header. Display only: the number is the Activity's own counter and nothing here counts, opens or sends anything.
     */
    /**
     * The count write with the Inspector header's route subtitle (E: "Tor viewer · 37 requests", with the route's own word, so a Direct or
     * I2P viewer never says Tor). The subtitle is the same plural count the pills and the spoken Inspect name use.
     */
    public static void showRequestCount(View root, int count, int routeName) {
        showRequestCount(root, count);
        if (root.findViewById(R.id.nym_viewer_tools) != null) return;
        if (root.findViewById(R.id.viewer_details_subtitle) instanceof TextView subtitle) {
            final Context c = root.getContext();
            final String text = c.getString(routeName) + " · " + c.getResources().getQuantityString(R.plurals.viewer_requests_count, count, count);
            changed(subtitle, text);
            syncDetailsSubtitle(root);
        }
    }

    static void syncDetailsSubtitle(View root) {
        if (root.findViewById(R.id.nym_viewer_tools) == null)
            setVisible(root.findViewById(R.id.viewer_details_subtitle), !shown(root, R.id.viewer_details_connection));
    }

    static int inspectorDockLabel(View root) {
        final var workspace = InspectorWorkspace.find(root);
        return workspace != null && workspace.offersConsoleShortcut()
                ? R.string.debugger_heading : R.string.viewer_inspect;
    }

    public static void showRequestCount(View root, int count) {
        final Context c = root.getContext();
        final var strip = NymViewerStatusStrip.find(root);
        if (strip != null)
            strip.showRequests(count);
        final var privateStrip = PrivateViewerStatusStrip.find(root);
        if (privateStrip != null) privateStrip.showRequests(count);
        final String label = c.getResources().getQuantityString(R.plurals.viewer_requests_count, count, count);
        changed(root.findViewById(R.id.request_counter_value), String.valueOf(count));
        changed(root.findViewById(R.id.viewer_requests_summary), label);
        final View advanced = root.findViewById(R.id.advanced);
        final String spoken = c.getString(inspectorDockLabel(root)) + ", " + label;
        if (advanced != null && !spoken.contentEquals(advanced.getContentDescription() == null ? "" : advanced.getContentDescription()))
            advanced.setContentDescription(spoken);
        final View summary = root.findViewById(R.id.viewer_requests_summary);
        if (summary != null && !label.contentEquals(summary.getContentDescription() == null ? "" : summary.getContentDescription()))
            summary.setContentDescription(label);
        syncRequestCount(root);
    }

    /** Keeps the request displays complete for hosts that only write the counter, and arranges them for the open pane and the text size. */
    static void syncRequestCount(View root) {
        final View summary = root.findViewById(R.id.viewer_requests_summary);
        if (root.findViewById(R.id.request_counter_value) instanceof TextView counter && summary instanceof TextView text && text.getText().length() == 0) {
            int count = 0;
            try { count = Integer.parseInt(counter.getText().toString().trim()); } catch (NumberFormatException ignored) { }
            final String label = root.getResources().getQuantityString(R.plurals.viewer_requests_count, count, count);
            changed(summary, label);
            summary.setContentDescription(label);
            final View advanced = root.findViewById(R.id.advanced);
            if (advanced != null) advanced.setContentDescription(root.getContext().getString(inspectorDockLabel(root)) + ", " + label);
        }
        if (summary == null) return;
        final boolean inspecting = shown(root, R.id.advanced_layout), dense = dense(root.getContext());
        if (PrivateViewerStatusStrip.find(root) != null) return;
        if (!zorro(root)) {
            setVisible(summary, inspecting && !dense);
            if (summary.getTag(R.id.viewer_requests_summary) == null) {
                summary.setTag(R.id.viewer_requests_summary, Boolean.TRUE);
                summary.setOnClickListener(v -> openInspectorSection(root, R.id.inspector_section_requests));
                androidx.core.view.ViewCompat.replaceAccessibilityAction(summary,
                        androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                        root.getContext().getString(R.string.viewer_requests), null);
            }
            return;
        }
        // The masthead count can yield to the dock wherever the dock is still shown.
        final View sep = root.findViewById(R.id.viewer_sep3);
        final boolean beforeI2pLoad = shown(root, R.id.i2p_controls_container) && !shown(root, R.id.viewer_task_bar_wrap);
        final boolean squeeze = beforeI2pLoad || dense
                || inspecting && root.getResources().getConfiguration().fontScale >= LARGEST_TEXT;
        final boolean yielded = Boolean.TRUE.equals(summary.getTag(R.id.viewer_sep3));
        if (squeeze && summary.getVisibility() == View.VISIBLE) {
            summary.setTag(R.id.viewer_sep3, Boolean.TRUE);
            setVisible(summary, false);
            setVisible(sep, false);
        } else if (!squeeze && yielded) {
            summary.setTag(R.id.viewer_sep3, null);
            setVisible(summary, true);
            setVisible(sep, true);
        }
    }

    /** Selects an Inspector section and scrolls to it (the same movement as tapping its button); a section already selected is scrolled to again. */
    static void openInspectorSection(View root, int sectionButton) {
        final var compact = InspectorWorkspace.find(root);
        if (compact != null) {
            if (sectionButton != R.id.inspector_section_debugger)
                compact.log.open(sectionButton == R.id.inspector_section_console ? InspectorLog.CONSOLE : InspectorLog.REQUESTS);
            return;
        }
        if (root.findViewById(R.id.inspector_sections) instanceof com.google.android.material.button.MaterialButtonToggleGroup group) {
            if (group.getCheckedButtonId() == sectionButton) jumpToInspectorSection(root, sectionButton);
            else group.check(sectionButton);
        }
    }

    private static void jumpToInspectorSection(View root, int id) {
        final View scrollView = root.findViewById(R.id.viewer_details_scroll);
        if (!(scrollView instanceof android.widget.ScrollView scroll)) return;
        final View anchor = root.findViewById(id == R.id.inspector_section_debugger ? R.id.enable_debug
                : id == R.id.inspector_section_console ? R.id.console_log_label : R.id.request_layout);
        if (anchor == null || scroll.getChildCount() == 0) return;
        int y = 0;
        for (View v = anchor; v != scroll.getChildAt(0) && v != null; v = v.getParent() instanceof View p ? p : null) y += v.getTop();
        final int margin = Math.round(24 * root.getResources().getDisplayMetrics().density);
        final int target = Math.max(0, y - margin);
        scroll.post(() -> scroll.smoothScrollTo(0, target));
    }

    /**
     * One owner of a command's enabled look (alpha .6 and not clickable while it cannot act), shared by the Activity's debugger buttons and the
     * host fixtures so a disabled Step/Drop/Run/Reload is drawn from the same rule.
     */
    public static void commandState(View button, boolean enabled) {
        button.setAlpha(enabled ? 1f : 0.6f);
        button.setEnabled(enabled);
        button.setClickable(enabled);
    }

    /**
     * The archive result sheet's success/failure presentation. B ({@code screen_viewer_archive_result}/{@code _failed}): a centred status
     * icon, the "Archive saved"/"Archive not saved" headline, the message and the saved path in a monospace well, a filled Close. E
     * ({@code screen_viewer_archive_done}/{@code _failed}): title, then ONE bordered box with the status, the message and the saved path, then a filled
     * Open snapshot (success) above an outlined Close. A saved path is its own selectable, spoken node; any other message, a failure's
     * included, is shown whole, so no part of the canonical message is withheld from sight, speech or selection. Display only; the Activity
     * owns every command.
     */
    public static void showResult(View content, String message, String path, boolean success) {
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(content.getContext());
        if (zorro) {
            if (content.findViewById(R.id.info_title) instanceof TextView title) { title.setText(R.string.archive_result_title); setVisible(title, true); }
            statusBand(content, success, success ? R.string.archive_result_done : R.string.archive_result_failed);
        } else {
            headline(content, success ? R.drawable.b_ic_check_circle : R.drawable.b_ic_error, success ? R.color.b_ok : R.color.b_error,
                    success ? R.string.archive_result_saved_title : R.string.archive_result_not_saved_title);
        }
        final TextView text = content.findViewById(R.id.info_label);
        final int at = path == null || path.isEmpty() ? -1 : message.lastIndexOf(path);
        if (text != null) {
            // The part of the canonical message before the path; the path itself is the well below. The description stays the whole message.
            // (When the path is shown below it is its own, focusable node, so the label no longer repeats it in its description.)
            text.setText(at > 0 && success ? message.substring(0, at).trim() : message);
            text.setContentDescription(null);
        }
        final boolean well = at > 0 && success;
        setVisible(content.findViewById(R.id.info_path_label), well && !zorro);
        setVisible(content.findViewById(R.id.info_path), well);
        if (well) {
            if (content.findViewById(R.id.info_path) instanceof TextView mono) { ViewerUrlBreaks.show(mono, path, ViewerUrlBreaks.Kind.PATH, false); mono.setTextDirection(View.TEXT_DIRECTION_LTR); mono.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES); }
        }
        // E (viewer_archive_done): the status, the message and the saved path are one bordered box; the path is set in the message's face right under it, and stays its
        // own selectable, spoken node (no well, no label)
        if (zorro) {
            intoStatusBox(content, text, success);
            if (well && content.findViewById(R.id.info_path) instanceof TextView inline) {
                inline.setBackground(null);
                inline.setPadding(0, 0, 0, 0);
                inline.setTypeface(android.graphics.Typeface.SANS_SERIF);
                inline.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, content.getResources().getDimension(R.dimen.e_type_body));
                inline.setLineSpacing(0, 1.3f);
                inline.setTextColor(content.getContext().getColor(R.color.e_ink));
                intoStatusBox(content, inline, true);
            }
        }
        // B's only action is a filled Close; E leads with its filled Open snapshot and keeps Close outlined (the Activity wires Open).
        if (!zorro) filledClose(content);
        setVisible(content.findViewById(R.id.info_open), zorro && success);
    }

    /**
     * The viewer's own archiving/opening progress (B {@code screen_viewer_archiving}, E {@code screen_viewer_archiving}): headline, an
     * indeterminate bar (B) or dashed track (E) with no percent or time estimate, the capture explanation when exporting, and the file
     * name only when the job really has one (an export's suggested name; an import has none yet). The Activity owns Cancel, its listener
     * and the job.
     */
    public static void showArchiveProgress(View content, boolean exporting, String fileName) {
        showArchiveProgress(content, exporting, fileName, false);
    }

    static void showArchiveProgress(View content, boolean exporting, String fileName, boolean extracting) {
        final Context c = content.getContext();
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(c);
        final int head = extracting ? R.string.save_extract_progress : exporting ? R.string.processing_mht : R.string.archive_import_progress;
        final TextView title = content.findViewById(zorro ? R.id.info_title : R.id.info_headline);
        if (zorro) { if (title != null) { title.setText(head); setVisible(title, true); } }
        else headline(content, R.drawable.b_ic_download, R.color.b_primary, head);
        if (title != null) title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        final View bar = content.findViewById(R.id.info_progress);
        setVisible(bar, true);
        // The bar is an indeterminate progress bar with a name and no range: B names it with the job's headline (its template's own description);
        // E states, as its template does, that there is no time estimate. The headline above stays the one live message, so nothing is spoken twice.
        if (bar != null) {
            bar.setContentDescription(zorro && !extracting ? c.getString(exporting ? R.string.archive_progress_a11y_export : R.string.archive_progress_a11y_import) : c.getString(head));
            bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            bar.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
        }
        final TextView body = content.findViewById(R.id.info_label), note = content.findViewById(R.id.info_note);
        // The progress headline is the one spoken message: the body below is the explanation (B) or hidden (E, whose explanation is the note).
        if (body != null) { body.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE); body.setText(exporting && !extracting && !zorro ? c.getString(R.string.archive_progress_explain) : ""); setVisible(body, exporting && !extracting && !zorro); }
        // E's note carries the design's second sentence too: the saved archive may hold sensitive information (the archive notices say so as well)
        if (note != null) { note.setText(R.string.archive_progress_note); setVisible(note, exporting && !extracting && zorro); }
        final boolean named = fileName != null && !fileName.isEmpty();
        if (content.findViewById(R.id.info_path_label) instanceof TextView label) { label.setText(R.string.archive_progress_file); setVisible(label, named && zorro); }
        if (content.findViewById(R.id.info_path) instanceof TextView mono) {
            setVisible(mono, named);
            // E's archiving template sets the file name as plain monospaced text under its label; the bordered well is the result dialog's (its layout default)
            if (zorro) { mono.setBackground(null); mono.setPadding(0, 0, 0, 0); }
            if (named) { ViewerUrlBreaks.show(mono, fileName, ViewerUrlBreaks.Kind.FILE, false); mono.setTextDirection(View.TEXT_DIRECTION_LTR); mono.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES); }
        }
    }

    /**
     * A failed capture, export or import (B {@code screen_viewer_archive_failed}, E {@code screen_viewer_archive_failed}): B's error icon and
     * headline with the canonical message and a filled Close; E's title, a stop banner, the message and the "nothing is retried" note above
     * an outlined Close. The message is the existing localized failure text; no retry is offered or implied.
     */
    public static void showArchiveFailure(View content, String message, boolean exporting) {
        showFailure(content, message,
                exporting ? R.string.archive_result_title : R.string.archive_import_title_short,
                exporting ? R.string.archive_result_failed : R.string.archive_import_not_opened,
                exporting ? R.string.archive_result_not_saved_title : R.string.archive_import_not_opened);
    }

    public static void showExtractionFailure(View content, int message) {
        showExtractionFailure(content, content.getContext().getString(message));
    }

    static void showExtractionFailure(View content, String message) {
        showFailure(content, message,
                R.string.save_extract_selected, R.string.save_extract_failure_title, R.string.save_extract_failure_title);
    }

    private static void showFailure(View content, String message, int sheetTitle, int status, int headlineText) {
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(content.getContext());
        if (zorro) {
            if (content.findViewById(R.id.info_title) instanceof TextView title) { title.setText(sheetTitle); setVisible(title, true); }
            statusBand(content, false, status);
        } else {
            headline(content, R.drawable.b_ic_error, R.color.b_error, headlineText);
            filledClose(content);
        }
        if (content.findViewById(R.id.info_label) instanceof TextView text) {
            text.setText(message); text.setContentDescription(null);
            // E (viewer_archive_failed): the stop status and the message are one bordered box; "nothing is retried" stays below it
            if (zorro) intoStatusBox(content, text, false);
        }
        if (content.findViewById(R.id.info_note) instanceof TextView note) { note.setText(R.string.archive_failed_no_retry); setVisible(note, zorro); }
    }

    /** E: moves {@code view} into the status box, under its status row (once); the message on the stop banner takes the banner's ink. */
    private static void intoStatusBox(View content, TextView view, boolean success) {
        if (view == null || !(content.findViewById(R.id.info_status_box) instanceof LinearLayout box) || view.getParent() == box) return;
        if (view.getParent() instanceof android.view.ViewGroup parent) parent.removeView(view);
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = Math.round(4 * content.getResources().getDisplayMetrics().density);
        box.addView(view, params);
        if (!success) view.setTextColor(content.getContext().getColor(R.color.e_on_bubble));
    }

    /** B's centred icon and headline (the templates' dialog head); the Activity's own message view follows it. */
    private static void headline(View content, int drawable, int color, int text) {
        final Context c = content.getContext();
        if (content.findViewById(R.id.info_head_icon) instanceof android.widget.ImageView icon) {
            final Drawable glyph = c.getDrawable(drawable);
            if (glyph != null) { glyph.mutate().setTint(c.getColor(color)); icon.setImageDrawable(glyph); }
            setVisible(icon, true);
        }
        if (content.findViewById(R.id.info_headline) instanceof TextView head) { head.setText(text); setVisible(head, true); }
    }

    /** E's status banner (tip when it succeeded, stop when not): glyph plus one word label, never colour alone. */
    private static void statusBand(View content, boolean success, int label) {
        final Context c = content.getContext();
        // the box that holds the status row (and, for a result or failure, the message and path)
        final View box = content.findViewById(R.id.info_status_box) != null ? content.findViewById(R.id.info_status_box) : content.findViewById(R.id.info_status_band);
        if (box == null) return;
        setVisible(box, true);
        setVisible(content.findViewById(R.id.info_status_band), true);
        box.setBackgroundResource(success ? R.drawable.e_bg_bubble_banner_tip : R.drawable.e_bg_bubble_banner_stop);
        final int ink = c.getColor(success ? R.color.e_kept_text : R.color.e_on_bubble);
        if (content.findViewById(R.id.info_status_icon) instanceof android.widget.ImageView icon) {
            final Drawable glyph = c.getDrawable(success ? R.drawable.e_ic_check : R.drawable.e_ic_block);
            if (glyph != null) { glyph.mutate().setTint(ink); icon.setImageDrawable(glyph); }
        }
        if (content.findViewById(R.id.info_status_label) instanceof TextView text) { text.setText(label); text.setTextColor(ink); }
    }

    private static void filledClose(View content) {
        final Context c = content.getContext();
        if (content.findViewById(R.id.info_close) instanceof com.google.android.material.button.MaterialButton close) {
            close.setStrokeWidth(0);
            close.setBackgroundTintList(ColorStateList.valueOf(c.getColor(R.color.b_primary)));
            close.setTextColor(c.getColor(R.color.b_on_primary));
        }
    }

    /** The empty console preview states what it is instead of drawing an empty card; hidden once a row exists. */
    public static void syncConsoleEmpty(View root, int rows) {
        setVisible(root.findViewById(R.id.console_log_empty), rows == 0);
    }

    // ---- Consent / confirmation framing shared by the Activity and the host fixtures (views only) ----

    /** The label row of the templates ("Your choice · …") with its info glyph, drawn above a dialog's title. */
    public static void choiceLabel(AlertDialog dialog, int labelRes, int labelId) {
        choiceLabel(dialog, labelRes, labelId, dialog.getContext());
    }

    private static void choiceLabel(AlertDialog dialog, int labelRes, int labelId, Context palette) {
        final Context context = dialog.getContext();
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(context);
        if (!(dialog.findViewById(R.id.topPanel) instanceof LinearLayout top)) return;
        final float density = context.getResources().getDisplayMetrics().density;
        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, Math.round(8 * density)); // the dialog panel already pads the column: the label shares the title's and body's left edge
        final android.widget.ImageView info = new android.widget.ImageView(context);
        final Drawable glyph = context.getDrawable(zorro ? R.drawable.e_ic_info : R.drawable.b_ic_info_s);
        if (glyph != null) { glyph.mutate().setTint(palette.getColor(zorro ? R.color.e_label_tip : R.color.b_primary)); info.setImageDrawable(glyph); }
        info.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(context.getResources().getDimensionPixelSize(zorro ? R.dimen.e_icon_inline : R.dimen.b_icon_route), context.getResources().getDimensionPixelSize(zorro ? R.dimen.e_icon_inline : R.dimen.b_icon_route));
        infoParams.topMargin = Math.round(1 * density);
        row.addView(info, infoParams);
        final TextView label = new TextView(context);
        label.setId(labelId);
        label.setText(labelRes);
        label.setTextSize(14);
        label.setTypeface(null, android.graphics.Typeface.BOLD);
        label.setTextColor(palette.getColor(zorro ? R.color.e_ink_soft : R.color.b_on_surface_variant));
        label.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        final LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, -2, 1);
        labelParams.setMarginStart(Math.round(8 * density));
        row.addView(label, labelParams);
        top.addView(row, 0);
    }

    /** A dialog action's leading glyph (the design's check on "Disable", globe on "Open online"); the click owner is unchanged. */
    public static void buttonIcon(AlertDialog dialog, int which, int drawable) {
        if (!(dialog.getButton(which) instanceof com.google.android.material.button.MaterialButton button)) return;
        final Drawable icon = dialog.getContext().getDrawable(drawable);
        if (icon == null) return;
        button.setIcon(icon);
        button.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconPadding(Math.round(8 * dialog.getContext().getResources().getDisplayMetrics().density));
        button.setIconTint(button.getTextColors());
    }

    /**
     * Forms consent body: a one-line lead and three facts, each with its own icon, in the selected skin's language. The full
     * original sentence stays as the view's spoken description; consent behaviour and wording are unchanged.
     */
    public static View nativeFormsConsentView(Context context, boolean zorro) {
        return nativeFormsConsentView(context, zorro, false);
    }

    public static View nativeFormsConsentView(Context context, boolean zorro, boolean nym) {
        final String disclosure = nym ? " " + context.getString(R.string.nym_native_sign_in_disclosure) : "";
        final String lead = context.getString(R.string.native_forms_lead);
        final int summary = R.string.native_forms_warning;
        final View body;
        if (zorro) {
            body = consentFacts(context, true, summary, lead + " " + context.getString(R.string.native_forms_fact_inspection)
                    + " " + context.getString(R.string.native_forms_fact_rules) + " "
                    + context.getString(R.string.native_forms_fact_future) + disclosure, new int[0], new int[0]);
        } else {
            final int[] icons = {R.drawable.b_ic_visibility_s, R.drawable.b_ic_link_s, R.drawable.b_ic_schedule_s};
            final int[] facts = {R.string.native_forms_fact_inspection, R.string.native_forms_fact_rules,
                    R.string.native_forms_fact_future};
            if (nym) {
                final int[] nymIcons = java.util.Arrays.copyOf(icons, icons.length + 1);
                final int[] nymFacts = java.util.Arrays.copyOf(facts, facts.length + 1);
                nymIcons[icons.length] = R.drawable.b_ic_warning_s;
                nymFacts[facts.length] = R.string.nym_native_sign_in_disclosure;
                body = consentFacts(context, false, summary, lead, nymIcons, nymFacts);
            } else {
                body = consentFacts(context, false, summary, lead, icons, facts);
            }
        }
        if (nym) body.setContentDescription(context.getString(summary) + disclosure);
        return body;
    }

    /** Enable JavaScript consent: the existing explanation as a lead, plus its Tor/I2P warning as a fact when the viewer is private. */
    public static View consentFacts(Context context, boolean zorro, int summary, String lead, int[] icons, int[] facts) {
        final CharSequence[] texts = new CharSequence[facts.length];
        for (int i = 0; i < facts.length; i++) texts[i] = context.getString(facts[i]);
        return consentFacts(context, zorro, summary, lead, icons, texts);
    }

    /** The same body with already composed fact texts (the Enable JavaScript dialog states the private warning without its recommendation, which its lead carries). */
    static View consentFacts(Context context, boolean zorro, int summary, String lead, int[] icons, CharSequence[] facts) {
        final float density = context.getResources().getDisplayMetrics().density;
        final int pad = Math.round(12 * density);
        final LinearLayout box = new LinearLayout(context);
        box.setId(R.id.consent_body);
        box.setOrientation(LinearLayout.VERTICAL);
        // The templates align the body with the title column, the banner and the actions (no inset of its own), at every text size; a gap before the actions.
        box.setPadding(0, pad, 0, pad);
        box.setContentDescription(context.getString(summary));
        final TextView head = new TextView(context);
        head.setText(lead);
        head.setTextSize(16);
        head.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        head.setLineSpacing(0, zorro ? 1.3f : 1.35f); // B DESIGN: facts and lead are set at x1.35; E prose as its other dialog bodies (the onion question)
        box.addView(head, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < facts.length; i++) {
            if (zorro) {
                // E (viewer_enable_js): a further fact is its own plain paragraph in the small size under the body, without a glyph
                final TextView fact = new TextView(context);
                fact.setText(facts[i]);
                fact.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, context.getResources().getDimension(R.dimen.e_type_small));
                fact.setTextColor(context.getColor(R.color.e_ink));
                fact.setLineSpacing(0, 1.25f); // as E's small note (the onion warning)
                final LinearLayout.LayoutParams factParams = new LinearLayout.LayoutParams(-1, -2);
                factParams.topMargin = pad;
                box.addView(fact, factParams);
                continue;
            }
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.TOP);
            final android.widget.ImageView icon = new android.widget.ImageView(context);
            final Drawable glyph = context.getDrawable(icons[i]);
            if (glyph != null) { glyph.mutate().setTint(context.getColor(zorro ? R.color.e_ink : R.color.b_primary)); icon.setImageDrawable(glyph); }
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            final LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(Math.round(24 * density), Math.round(24 * density));
            iconParams.topMargin = Math.round(2 * density);
            row.addView(icon, iconParams);
            final TextView fact = new TextView(context);
            fact.setText(facts[i]);
            fact.setTextSize(14);
            fact.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_surface_variant));
            if (!zorro) fact.setLineSpacing(0, 1.35f);
            final LinearLayout.LayoutParams factParams = new LinearLayout.LayoutParams(0, -2, 1);
            factParams.setMarginStart(pad);
            row.addView(fact, factParams);
            final LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.topMargin = pad;
            box.addView(row, rowParams);
        }
        return box;
    }

    /**
     * Paused-request queue: one row per live pause, oldest first, the oldest marked "Next" (it is the one Step and Drop act on),
     * the others numbered. Observation only; the rows hold text, never a Pause, and no row is a command.
     */
    public static void showQueue(View root, java.util.List<String> labels) {
        final var compact = InspectorWorkspace.find(root);
        final LinearLayout box = compact == null ? root.findViewById(R.id.debug_queue) : compact.log.queue;
        if (box == null) return;
        final Context c = root.getContext();
        final boolean zorro = zorro(root);
        final float density = c.getResources().getDisplayMetrics().density;
        box.removeAllViews();
        box.setVisibility(labels.isEmpty() ? View.GONE : View.VISIBLE);
        for (int i = 0; i < labels.size(); i++) {
            final LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            final TextView mark = new TextView(c);
            mark.setText(i == 0 ? c.getString(R.string.debug_queue_next) : Integer.toString(i + 1));
            mark.setTextSize(13);
            mark.setGravity(android.view.Gravity.CENTER);
            mark.setTextColor(c.getColor(zorro ? R.color.e_ink : i == 0 ? R.color.b_on_primary_container : R.color.b_on_bg));
            mark.setBackgroundResource(zorro ? R.drawable.e_bg_bubble_banner_limit : R.drawable.b_bg_pill);
            if (!zorro) mark.setBackgroundTintList(ColorStateList.valueOf(c.getColor(i == 0 ? R.color.b_primary_container : R.color.b_surface_high)));
            final int padH = Math.round(8 * density), padV = Math.round(2 * density);
            mark.setPadding(padH, padV, padH, padV);
            mark.setMinWidth(Math.round(28 * density));
            row.addView(mark, new LinearLayout.LayoutParams(-2, -2));
            final ViewerUrlTextView label = new ViewerUrlTextView(c);
            label.unbounded(); // a queue row shows its whole request; the Inspector scrolls
            ViewerUrlBreaks.show(label, labels.get(i), ViewerUrlBreaks.Kind.URL, true);
            label.setTextSize(13);
            label.setTypeface(android.graphics.Typeface.MONOSPACE);
            label.setTextColor(c.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMarginStart(Math.round(10 * density));
            row.addView(label, lp);
            final LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.topMargin = Math.round(6 * density);
            box.addView(row, rp);
        }
    }

    /**
     * Archive-child "Open online?" body in the selected skin: the template's "Your choice" label with its info icon, a destination
     * well (kind label, then the one canonical confirmation text, selectable and left-to-right) and the caller's route choice below.
     * The message view is the caller's own ({@code android.R.id.message}); it keeps its exact text, selection and speech, and only
     * gains display spans through {@link #styleArchiveMessage}. Nothing here opens, routes or authorizes anything.
     */
    public static LinearLayout archiveConfirmation(Context context, boolean zorro, TextView message, String destinationLabel) {
        final float density = context.getResources().getDisplayMetrics().density;
        final int pad = Math.round(12 * density);
        final LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Math.round(4 * density), 0, Math.round(4 * density), Math.round(4 * density));
        // the dialog body scrolls the whole confirmation (a capped field inside it would scroll on its own and hide the route and the explanation)
        if (message instanceof ViewerUrlTextView owner) owner.unbounded();
        // E (archive_open_online): the well holds the label, the destination and the Route line; the explanation follows BELOW the well, aligned with its edge. The
        // message stays ONE canonical view: the well is drawn behind its first two paragraphs only, which are inset like the well's content (WellInsetSpan).
        final LinearLayout well = zorro ? new PartialWell(context, message, Math.round(10 * density)) : new LinearLayout(context);
        well.setOrientation(LinearLayout.VERTICAL);
        if (zorro) message.setTag(R.id.archive_confirm_destination, pad);
        else {
            well.setBackgroundResource(R.drawable.b_bg_round12);
            well.setBackgroundTintList(ColorStateList.valueOf(context.getColor(R.color.b_surface_container)));
        }
        if (zorro) well.setPadding(0, Math.round(10 * density), 0, 0); else well.setPadding(pad, Math.round(10 * density), pad, Math.round(10 * density));
        final TextView kind = new TextView(context);
        if (zorro) kind.setPadding(pad, 0, pad, 0);
        kind.setId(R.id.archive_confirm_destination);
        kind.setText(context.getString(R.string.archive_confirm_destination, destinationLabel));
        kind.setTextSize(14);
        kind.setTypeface(null, android.graphics.Typeface.BOLD);
        kind.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        well.addView(kind, new LinearLayout.LayoutParams(-1, -2));
        message.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        message.setPadding(0, Math.round(6 * density), zorro ? pad : 0, 0);
        message.setLineSpacing(0, 1.2f);
        message.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        well.addView(message, new LinearLayout.LayoutParams(-1, -2));
        final LinearLayout.LayoutParams wellParams = new LinearLayout.LayoutParams(-1, -2);
        wellParams.topMargin = pad;
        box.addView(well, wellParams);
        return box;
    }

    /**
     * E's destination well behind the first two paragraphs (destination, Route) of the confirmation {@code message} and the label above them: the well's own drawable
     * is drawn from the top to {@code below} under the Route paragraph's last line, so the explanation that follows in the same view lies outside it. Display only.
     */
    static final class PartialWell extends LinearLayout {
        private final TextView message;
        private final int below;
        private final Drawable well;
        PartialWell(Context context, TextView message, int below) {
            super(context);
            this.message = message; this.below = below;
            well = context.getDrawable(R.drawable.e_bg_well);
            setWillNotDraw(false);
            // the well's edge follows the message's lines (a route change, the switch of wrapping while selecting)
            message.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> invalidate());
        }
        /** Where the well ends in this view: under the Route paragraph's last line, or the whole view when the message has no such paragraph or no layout yet. */
        int wellBottom() {
            final android.text.Layout layout = message.getLayout();
            if (layout == null || message.getParent() != this) return getHeight();
            final int end = wellEnd(message.getText().toString());
            if (end < 0) return getHeight();
            return message.getTop() + message.getTotalPaddingTop() + layout.getLineBottom(layout.getLineForOffset(end)) + below;
        }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            if (well != null) { well.setBounds(0, 0, getWidth(), Math.min(getHeight(), wellBottom())); well.draw(canvas); }
            super.onDraw(canvas);
        }
    }

    /** The end of the confirmation's Route paragraph (the first character of the blank line after it), or -1 when the text has no destination/Route/explanation form. */
    static int wellEnd(String canonical) {
        final int start = canonical.indexOf("\n\n");
        return start < 0 ? -1 : canonical.indexOf("\n\n", start + 2);
    }

    /** E: the inset of the well's content for the destination paragraph (the Route paragraph's {@link RouteGlyphSpan} carries the same inset). Display only. */
    static final class WellInsetSpan implements android.text.style.LeadingMarginSpan {
        private final int inset;
        WellInsetSpan(int inset) { this.inset = inset; }
        @Override public int getLeadingMargin(boolean first) { return inset; }
        @Override public void drawLeadingMargin(android.graphics.Canvas c, android.graphics.Paint p, int x, int dir, int top, int baseline, int bottom,
                CharSequence text, int start, int end, boolean first, android.text.Layout layout) { }
    }

    /** The route's glyph for the confirmation's Route paragraph (Tor onion, Direct globe); a fresh tinted drawable, display only. */
    /** A dialog's own message shown with the viewer's URL break rule; its canonical text is the spoken description. */
    public static void markDialogMessage(AlertDialog dialog, CharSequence canonical) {
        if (dialog.findViewById(android.R.id.message) instanceof TextView message) ViewerUrlBreaks.show(adoptMessage(message), canonical, ViewerUrlBreaks.Kind.URL, true);
    }

    /**
     * The dialog's message view as a {@link ViewerUrlTextView} (the same id, position, look and live region), so its address follows the
     * break rule through spans while its text stays canonical. A view that already is one is returned as it is.
     */
    private static TextView adoptMessage(TextView message) {
        if (message instanceof ViewerUrlTextView || !(message.getParent() instanceof android.view.ViewGroup parent)) return message;
        final ViewerUrlTextView adopted = new ViewerUrlTextView(message.getContext());
        adopted.setId(message.getId());
        adopted.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, message.getTextSize());
        adopted.setTypeface(message.getTypeface());
        adopted.setTextColor(message.getTextColors());
        adopted.setGravity(message.getGravity());
        adopted.setPadding(message.getPaddingLeft(), message.getPaddingTop(), message.getPaddingRight(), message.getPaddingBottom());
        adopted.setLineSpacing(message.getLineSpacingExtra(), message.getLineSpacingMultiplier());
        adopted.setHyphenationFrequency(message.getHyphenationFrequency());
        adopted.setBreakStrategy(message.getBreakStrategy());
        adopted.setAccessibilityLiveRegion(message.getAccessibilityLiveRegion());
        adopted.setTextIsSelectable(message.isTextSelectable());
        adopted.setIncludeFontPadding(message.getIncludeFontPadding());
        adopted.setMinHeight(message.getMinHeight());
        adopted.setTextAlignment(message.getTextAlignment());
        // the tonal body a consent gives its message (its background and tint) moves with the text
        if (message.getBackground() != null) {
            final Drawable.ConstantState state = message.getBackground().getConstantState();
            adopted.setBackground(state == null ? message.getBackground() : state.newDrawable(message.getResources()).mutate());
        }
        adopted.setBackgroundTintList(message.getBackgroundTintList());
        adopted.unbounded(); // the dialog scrolls
        final int index = parent.indexOfChild(message);
        final android.view.ViewGroup.LayoutParams params = message.getLayoutParams();
        parent.removeViewAt(index);
        parent.addView(adopted, index, params);
        return adopted;
    }

    /**
     * The Save sheet's large-text rule for its two command rows. Clear (as in Settings) drops the decorative icon tiles and chevrons at large
     * text on a phone so each title and note uses the whole row. Zorro keeps its icon and chevron (its 200% frame does) and drops only the
     * leading icon on a narrow screen at large text (a 320dp screen at 150% or more), where a long translated note word would otherwise be
     * cut mid-word; the chevron stays as the row's affordance and the notes hyphenate where the platform has a dictionary.
     */
    public static void saveSheetLargeText(View main) {
        if (main == null) return;
        final android.content.res.Configuration configuration = main.getResources().getConfiguration();
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(main.getContext());
        final boolean drop = zorro ? configuration.screenWidthDp < 360 && configuration.fontScale >= 1.5f
                : configuration.fontScale >= 1.3f && configuration.screenWidthDp < 600;
        if (drop) hideRowIcons(main, zorro ? "e_row_icon" : "b_row_icon");
    }

    private static void hideRowIcons(View view, String tag) {
        if (view == null) return;
        if (tag.equals(view.getTag())) { view.setVisibility(View.GONE); return; }
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) hideRowIcons(group.getChildAt(i), tag);
    }

    /** A sheet's widest drawn width (E DESIGN: "Dialogs are at most 560dp and sheets at most 640dp"). */
    private static final int SHEET_MAX_DP = 640;

    /** A sheet at the bottom of the screen: as wide as the screen up to 640dp, its own panel (a plain list dialog gets the sheet panel as its window). */
    public static void bottomSheet(android.view.Window window) {
        if (window == null) return;
        sheetWindow(window);
        window.setBackgroundDrawableResource(R.drawable.e_bg_sheet);
    }

    private static void sheetWindow(android.view.Window window) {
        final android.view.WindowManager.LayoutParams params = window.getAttributes();
        final android.util.DisplayMetrics metrics = window.getContext().getResources().getDisplayMetrics();
        params.width = Math.min(metrics.widthPixels, Math.round(SHEET_MAX_DP * metrics.density));
        params.height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
        params.gravity = android.view.Gravity.BOTTOM;
        window.setAttributes(params);
    }

    /**
     * Places a viewer dialog the way the designs draw it. A sheet (E's archiving, result, failure and Save; B's Save) sits at the bottom;
     * E's sheet is also drawn as the design draws it: a top-rounded panel with its ink edge, the grabber handle, at most 640dp wide, with the
     * page dimmed behind. A B info dialog stays a centred card. The dialog's content, ids and listeners are unchanged.
     */
    public static void placeDialog(android.app.Dialog dialog, boolean sheet) {
        final android.view.Window window = dialog.getWindow();
        if (window == null) return;
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(dialog.getContext());
        if (!sheet) {
            final android.view.WindowManager.LayoutParams params = window.getAttributes();
            params.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
            params.height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
            params.gravity = android.view.Gravity.CENTER;
            window.setAttributes(params);
            return;
        }
        if (!zorro) {
            final android.view.WindowManager.LayoutParams params = window.getAttributes();
            params.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
            params.height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
            params.gravity = android.view.Gravity.BOTTOM;
            window.setAttributes(params);
            return;
        }
        sheetWindow(window);
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        if (dialog.findViewById(R.id.main) instanceof android.widget.LinearLayout main && main.findViewWithTag("e_sheet_handle") == null && main.findViewById(R.id.save_sheet_title) == null) sheetPanel(main);
    }

    /** E's sheet panel for a dialog whose layout is a card: the sheet background, its padding and the grabber handle first. */
    private static void sheetPanel(android.widget.LinearLayout main) {
        final Context c = main.getContext();
        final float d = c.getResources().getDisplayMetrics().density;
        main.setBackgroundResource(R.drawable.e_bg_sheet);
        main.setPadding(Math.round(20 * d), Math.round(12 * d), Math.round(20 * d), Math.round(20 * d));
        final View handle = new View(c);
        handle.setTag("e_sheet_handle");
        handle.setBackgroundResource(R.drawable.e_bg_handle);
        handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(Math.round(40 * d), Math.round(5 * d));
        params.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        params.bottomMargin = Math.round(8 * d);
        main.addView(handle, 0, params);
    }

    /** The I2P route's glyph for the I2P child confirmation's Route paragraph (the same size and ink as the other route glyphs). */
    public static Drawable i2pGlyph(Context context, boolean zorro) {
        final Drawable glyph = context.getDrawable(zorro ? R.drawable.e_ic_i2p : R.drawable.b_ic_i2p);
        if (glyph == null) return null;
        final Drawable tinted = glyph.mutate();
        tinted.setTint(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        return tinted;
    }

    static Drawable nymGlyph(Context context, boolean zorro) {
        final Drawable glyph = context.getDrawable(R.drawable.ic_nym_mixnet);
        if (glyph == null) return null;
        final Drawable tinted = glyph.mutate();
        tinted.setTint(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        return tinted;
    }

    public static Drawable routeGlyph(Context context, boolean zorro, boolean torRoute) {
        final Drawable glyph = context.getDrawable(torRoute ? (zorro ? R.drawable.e_ic_tor : R.drawable.b_ic_tor)
                : (zorro ? R.drawable.e_ic_direct : R.drawable.b_ic_globe));
        if (glyph == null) return null;
        final Drawable tinted = glyph.mutate();
        tinted.setTint(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        return tinted;
    }

    /** Draws the route glyph in the leading margin of the "Route: ..." paragraph, so the glyph and the route text are one paragraph, not two rows. */
    static final class RouteGlyphSpan implements android.text.style.LeadingMarginSpan {
        private final Drawable glyph; private final int size, gap, inset;
        RouteGlyphSpan(Drawable glyph, int size, int gap, int inset) { this.glyph = glyph; this.size = size; this.gap = gap; this.inset = inset; }
        @Override public int getLeadingMargin(boolean first) { return inset + size + gap; }
        @Override public void drawLeadingMargin(android.graphics.Canvas c, android.graphics.Paint p, int x, int dir, int top, int baseline, int bottom,
                CharSequence text, int start, int end, boolean first, android.text.Layout layout) {
            if (!first || glyph == null) return;
            final int left = dir > 0 ? x + inset : x - inset - size, mid = (top + bottom) / 2;
            glyph.setBounds(left, mid - size / 2, left + size, mid + size / 2);
            glyph.draw(c);
        }
    }

    /**
     * Display spans for the confirmation text: the destination in the monospace face and, for the ordinary two-route form, the
     * "Route" paragraph in bold. The characters are exactly {@code canonical}; {@code getText().toString()} is unchanged.
     */
    public static void styleArchiveMessage(TextView message, String canonical, String destination, Drawable routeGlyph) {
        final android.text.SpannableString styled = new android.text.SpannableString(canonical);
        // E's well inset (archiveConfirmation): the destination paragraph is inset like the well's content; the Route paragraph's glyph span carries the same inset
        final int inset = message.getTag(R.id.archive_confirm_destination) instanceof Integer px ? px : 0;
        final int destinationEnd = canonical.indexOf("\n\n");
        if (inset > 0 && destinationEnd > 0)
            styled.setSpan(new WellInsetSpan(inset), 0, destinationEnd + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE | android.text.Spanned.SPAN_PARAGRAPH);
        final int at = destination.isEmpty() ? -1 : canonical.indexOf(destination);
        if (at >= 0) styled.setSpan(new android.text.style.TypefaceSpan("monospace"), at, at + destination.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (routeGlyph != null) {
            // The ordinary two-route form: the "Route: ..." paragraph is bold and carries the route glyph in its leading margin.
            final int start = canonical.indexOf("\n\n");
            final int end = start < 0 ? -1 : canonical.indexOf("\n\n", start + 2);
            if (start >= 0 && end > start + 2) {
                styled.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start + 2, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                final float density = message.getResources().getDisplayMetrics().density;
                // the glyph is sized with the text, as both designs size icons inside text (B icon_route, E icon_inline: 20sp, so 20dp at the default size)
                final int size = message.getResources().getDimensionPixelSize(crypto.crab.app.purl.ui.AppearanceActivity.isZorro(message.getContext()) ? R.dimen.e_icon_inline : R.dimen.b_icon_route);
                // a paragraph span ends just after the paragraph's own line break (the first of the two newlines)
                styled.setSpan(new RouteGlyphSpan(routeGlyph, size, Math.round(8 * density), inset), start + 2, end + 1,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE | android.text.Spanned.SPAN_PARAGRAPH);
            }
        }
        // The canonical blank line between paragraphs is drawn short (display only; the characters stay).
        // (E: the blank line after the Route paragraph keeps its full height: the well ends inside it and the explanation starts below the well's edge)
        final int wellGap = inset > 0 ? wellEnd(canonical) : -1;
        for (int gap = canonical.indexOf("\n\n"); gap >= 0; gap = canonical.indexOf("\n\n", gap + 2))
            if (gap != wellGap) styled.setSpan(new android.text.style.RelativeSizeSpan(0.45f), gap, gap + 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        final var config=message.getResources().getConfiguration();
        if(config.screenWidthDp<=360 && config.fontScale>=1.5f) {
            int gapHeight=Math.round(8*message.getResources().getDisplayMetrics().density);
            for(int gap=canonical.indexOf("\n\n");gap>=0;gap=canonical.indexOf("\n\n",gap+2)) {
                styled.setSpan(new CompactParagraphGap(gap==wellGap?2*gapHeight:gapHeight),gap+1,gap+2,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        message.setText(styled);
    }

    /** Space between paragraphs is an 8dp gap, not an extra enlarged empty text line.
     * The glyph-bearing lines and exact selectable characters retain their metrics. */
    private static final class CompactParagraphGap implements android.text.style.LineHeightSpan {
        private final int height;
        CompactParagraphGap(int height){this.height=height;}
        @Override public void chooseHeight(CharSequence text,int start,int end,int spanstartv,int v,android.graphics.Paint.FontMetricsInt fm) {
            if(end==start+1 && text.charAt(start)=='\n') {fm.top=fm.ascent=-height;fm.bottom=fm.descent=0;fm.leading=0;}
        }
    }

    /** Consent hierarchy: a warning icon beside the heading and a tonal warning body, before show() and after show(). */
    public static void warnIcon(AlertDialog dialog, Context context, boolean zorro) {
        final Drawable icon = context.getDrawable(zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_warning);
        if (icon == null) return;
        final Drawable tinted = icon.mutate();
        tinted.setTint(context.getColor(zorro ? R.color.e_ink : R.color.b_on_warn_container));
        dialog.setIcon(tinted);
    }

    /** Large text: the heading takes the whole row (icon above it) and every dialog text may hyphenate at syllables. */
    public static void adaptDialog(AlertDialog dialog, Context context) {
        final boolean large = context.getResources().getConfiguration().fontScale >= 1.3f;
        // Consent heading as in the templates: the warning icon above a centred title (also the large-text arrangement).
        if (dialog.findViewById(R.id.title_template) instanceof LinearLayout head && head.getChildCount() == 2
                && head.getChildAt(1) instanceof TextView titleText) titleText.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        if (dialog.findViewById(R.id.title_template) instanceof LinearLayout head
                && head.getChildCount() == 2 && head.getChildAt(1).getLayoutParams() instanceof LinearLayout.LayoutParams titleParams) {
            head.setOrientation(LinearLayout.VERTICAL);
            head.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            titleParams.width = -1; titleParams.weight = 0;
            head.getChildAt(1).setLayoutParams(titleParams);
            if (head.getChildAt(0).getLayoutParams() instanceof LinearLayout.LayoutParams iconParams) {
                iconParams.setMarginEnd(0);
                iconParams.bottomMargin = Math.round(6 * context.getResources().getDisplayMetrics().density);
                head.getChildAt(0).setLayoutParams(iconParams);
            }
        }
        if (!large) return; // at normal size the platform defaults keep whole words
        for (final int id : new int[] {R.id.alertTitle, android.R.id.message, android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
            if (dialog.findViewById(id) instanceof TextView text) {
                text.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
                text.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
                // Short answers and the heading keep whole words on the next line (the templates never hyphenate "destination" when it fits a line); only a word wider
                // than the line may hyphenate.
                if (id == android.R.id.button1 || id == android.R.id.button2 || id == android.R.id.button3 || id == R.id.alertTitle) wholeWordsUnlessTooLong(text);
            }
        }
    }

    /**
     * Presentation only: no hyphenation while every word of the label fits the text width. The label is marked here and decided by the dialog's {@link PinnedColumn} while
     * it MEASURES (a change then measures again in the same pass), never after layout: a hyphenation change discards the text's layout, so deciding it in a layout callback
     * left a laid-out label without a layout and a button sized for the old lines.
     */
    static void wholeWordsUnlessTooLong(TextView text) {
        text.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        text.setTag(R.id.whole_words, Boolean.TRUE);
    }

    /** The hyphenation a {@link #wholeWordsUnlessTooLong} label needs at its measured width: NORMAL only when one of its words is wider than its text width. */
    static int wholeWordsHyphenation(TextView text) {
        final int room = text.getMeasuredWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
        if (room <= 0) return text.getHyphenationFrequency();
        final CharSequence label = text.getText();
        for (int i = 0, start = 0; i <= label.length(); i++) {
            if (i < label.length() && !Character.isWhitespace(label.charAt(i))) continue;
            if (i > start && text.getPaint().measureText(label, start, i) > room) return android.text.Layout.HYPHENATION_FREQUENCY_NORMAL;
            start = i + 1;
        }
        return android.text.Layout.HYPHENATION_FREQUENCY_NONE;
    }

    /**
     * A marked answer of a JavaScript dialog with a leading glyph (Zorro's check on Disable, code on Enable) keeps its longest word whole beside the glyph, decided from the
     * current width at every measure and from the design's side padding {@code start}/{@code end}: the design's padding where the word fits; else the sides tighten to 10dp
     * (Zorro's Russian "Выключить" at 200% on a 320dp screen); else the glyph moves above the word. The word stays whole (no hyphenation, no cut), the glyph keeps its size,
     * the 52dp target only grows, and a wider measure returns the design's own arrangement. True when it changed something (the button measures again).
     */
    static boolean fitWordBesideGlyph(com.google.android.material.button.MaterialButton button, int start, int end) {
        if (button.getIcon() == null || button.getMeasuredWidth() <= 0) return false;
        final CharSequence label = button.getText();
        float widest = 0;
        for (int i = 0, from = 0; i <= label.length(); i++) {
            if (i < label.length() && !Character.isWhitespace(label.charAt(i))) continue;
            if (i > from) widest = Math.max(widest, button.getPaint().measureText(label, from, i));
            from = i + 1;
        }
        final int glyph = (button.getIconSize() > 0 ? button.getIconSize() : button.getIcon().getIntrinsicWidth()) + button.getIconPadding();
        final int side = Math.round(10 * button.getResources().getDisplayMetrics().density), width = button.getMeasuredWidth();
        final boolean designFits = widest <= width - start - end - glyph;
        final int wantStart = designFits ? start : Math.min(start, side), wantEnd = designFits ? end : Math.min(end, side);
        final int gravity = designFits || widest <= width - wantStart - wantEnd - glyph
                ? com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START : com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_TOP;
        boolean changed = false;
        if (button.getPaddingStart() != wantStart || button.getPaddingEnd() != wantEnd) { button.setPaddingRelative(wantStart, button.getPaddingTop(), wantEnd, button.getPaddingBottom()); changed = true; }
        if (button.getIconGravity() != gravity) { button.setIconGravity(gravity); changed = true; }
        return changed;
    }

    /** Decides every marked label under {@code view} at its measured width; true when one changed (its parent measures again). */
    static boolean decideWholeWords(View view) {
        boolean changed = false;
        if (view instanceof TextView text && Boolean.TRUE.equals(text.getTag(R.id.whole_words)) && text.getVisibility() != View.GONE) {
            final int wanted = wholeWordsHyphenation(text);
            if (text.getHyphenationFrequency() != wanted) { text.setHyphenationFrequency(wanted); changed = true; }
        }
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) changed |= decideWholeWords(group.getChildAt(i));
        return changed;
    }

    /**
     * The JavaScript-with-Tor/I2P choice dialog's structure and wording, shared by {@code WebActivity.showTorJavaScriptChoice} (which supplies the
     * deciding listeners) and the host fixtures (which supply none). The positive answer keeps JavaScript off (Disable); the recommendation to leave it
     * disabled is stated once in the compact lead, never in an answer. The first screen is the approved compact lead (the risk and the recommendation; the
     * title names JavaScript and the route) with a visible Details link to the complete unchanged warning ({@link #openScriptDetails}).
     */
    public static AlertDialog jsChoiceDialog(Context context, boolean i2p, android.content.DialogInterface.OnClickListener keepOff,
            android.content.DialogInterface.OnClickListener turnOn, android.content.DialogInterface.OnClickListener cancel,
            android.content.DialogInterface.OnCancelListener onCancel) {
        return jsChoiceDialog(context, i2p ? "I2P" : "Tor",
                i2p ? R.string.i2p_javascript_warning_title : R.string.tor_javascript_warning_title,
                i2p ? R.string.js_compact_risk_i2p : R.string.js_compact_risk_tor,
                i2p ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning,
                keepOff, turnOn, cancel, onCancel);
    }

    static AlertDialog nymJsChoiceDialog(Context context, android.content.DialogInterface.OnClickListener keepOff,
            android.content.DialogInterface.OnClickListener turnOn, android.content.DialogInterface.OnClickListener cancel,
            android.content.DialogInterface.OnCancelListener onCancel) {
        return jsChoiceDialog(context, context.getString(R.string.nym_route_name),
                R.string.nym_javascript_warning_title, R.string.nym_javascript_network_risk,
                R.string.nym_javascript_warning, keepOff, turnOn, cancel, onCancel);
    }

    private static AlertDialog jsChoiceDialog(Context context, String route, int title, int riskText, int warningText,
            android.content.DialogInterface.OnClickListener keepOff, android.content.DialogInterface.OnClickListener turnOn,
            android.content.DialogInterface.OnClickListener cancel, android.content.DialogInterface.OnCancelListener onCancel) {
        final var builder = new AlertDialog.Builder(context)
                .setTitle(title)
                .setPositiveButton(R.string.tor_javascript_choose_off, keepOff)
                .setNegativeButton(R.string.tor_javascript_continue, turnOn)
                .setNeutralButton(android.R.string.cancel, cancel)
                .setOnCancelListener(onCancel);
        final String risk = context.getString(riskText) + (warningText == R.string.nym_javascript_warning
                ? " " + context.getString(R.string.nym_native_sign_in_disclosure) : "");
        final String advice = context.getString(R.string.js_compact_recommend);
        // Zorro: its prose message is the lead (the risk, then the recommendation) with the Details link under it. Clear: the recommendation is the lead, then
        // the link, and the risk is the template's warning box (consentBody pins it directly above the decisions).
        final View link;
        if (crypto.crab.app.purl.ui.AppearanceActivity.isZorro(context)) { final LinearLayout body = scriptBody(context, true, risk + " " + advice, null); builder.setView(body); link = body.findViewById(R.id.consent_details); }
        else {
            final LinearLayout body = scriptBody(context, false, advice, risk);
            builder.setView(body);
            link = body.findViewById(R.id.consent_details);
        }
        final AlertDialog dialog = builder.create();
        ((View) link.getParent()).setTag(R.id.consent_choice_label, context.getString(R.string.js_scope) + " · " + route);
        link.setOnClickListener(v -> openScriptDetails(dialog, context, context.getText(title),
                context.getString(warningText), Consent.JS_CHOICE));
        return dialog;
    }

    /** A WebView may reset the live resource night mode. Resolve only the paints against
     * the selected window palette. Views, dimensions, dialogs and actions keep their owner. */
    private static Context scriptPalette(Context context) {
        return activityOf(context) instanceof crypto.crab.app.purl.ui.AppearanceActivity owner
                ? owner.presentationPalette() : context;
    }

    /**
     * The compact body of a JavaScript dialog: the lead, the visible Details link to the complete text, and (Clear, when {@code risk} is given) the short risk in
     * the template's warning box, which consentBody pins directly above the decisions. The body has no spoken summary of its own: each visible paragraph is read
     * once. Display only.
     */
    static LinearLayout scriptBody(Context context, boolean zorro, CharSequence lead, CharSequence risk) {
        final Context palette = scriptPalette(context);
        final float density = context.getResources().getDisplayMetrics().density;
        final int pad = Math.round(12 * density);
        final LinearLayout box = new LinearLayout(context);
        box.setId(R.id.consent_body);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, pad, 0, 0); // aligned with the banner and the actions, as in the template; the link's own target closes the body
        // A reading paragraph followed by a separate labelled disclosure. No recommendation is clickable.
        final TextView introduction = scriptParagraph(context, palette, zorro, lead);
        box.addView(introduction, new LinearLayout.LayoutParams(-1, -2));
        box.addView(detailsLink(context, palette, zorro), new LinearLayout.LayoutParams(-2, -2));
        if (risk == null) return box;
        final LinearLayout warning = new LinearLayout(context);
        warning.setId(R.id.consent_warning); // pinned above the decisions after show (consentBody)
        warning.setOrientation(LinearLayout.HORIZONTAL);
        warning.setGravity(android.view.Gravity.TOP);
        warning.setBackgroundResource(R.drawable.b_bg_round12);
        warning.setBackgroundTintList(ColorStateList.valueOf(palette.getColor(R.color.b_warn_container)));
        warning.setPadding(pad, pad, pad, pad);
        final android.widget.ImageView icon = new android.widget.ImageView(context);
        final Drawable glyph = palette.getDrawable(R.drawable.b_ic_warning);
        if (glyph != null) { glyph.mutate().setTint(palette.getColor(R.color.b_on_warn_container)); icon.setImageDrawable(glyph); }
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(Math.round(24 * density), Math.round(24 * density));
        iconParams.topMargin = Math.round(2 * density);
        warning.addView(icon, iconParams);
        final TextView fact = new TextView(context);
        fact.setText(risk);
        fact.setTextSize(14);
        fact.setLineSpacing(0, 1.35f);
        fact.setTextColor(palette.getColor(R.color.b_on_warn_container));
        final LinearLayout.LayoutParams factParams = new LinearLayout.LayoutParams(0, -2, 1);
        factParams.setMarginStart(pad);
        warning.addView(fact, factParams);
        final LinearLayout.LayoutParams warningParams = new LinearLayout.LayoutParams(-1, -2);
        warningParams.topMargin = Math.round(4 * density);
        box.addView(warning, warningParams);
        return box;
    }

    private static TextView scriptParagraph(Context context, Context palette, boolean zorro, CharSequence value) {
        final TextView text = new TextView(context);
        text.setText(value);
        text.setTextSize(16);
        text.setTextColor(palette.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        text.setLineSpacing(0, zorro ? 1.3f : 1.35f);
        return text;
    }

    /**
     * The visible disclosure of a JavaScript dialog: "Details" with the skin's chevron (as the compact DNS notice opens its details), a 48dp target read as a
     * button. Its click is set by the factory and only opens {@link #openScriptDetails}.
     */
    public static TextView detailsLink(Context context, boolean zorro) {
        return detailsLink(context, context, zorro);
    }

    private static TextView detailsLink(Context context, Context palette, boolean zorro) {
        final float density = context.getResources().getDisplayMetrics().density;
        final TextView link = new TextView(context);
        link.setId(R.id.consent_details);
        link.setText(R.string.js_details);
        if (zorro) {
            link.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, context.getResources().getDimension(R.dimen.e_type_label));
            link.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
        } else {
            link.setTextSize(14);
            link.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        }
        final int color = palette.getColor(zorro ? R.color.e_ink : R.color.b_primary);
        link.setTextColor(color);
        link.setGravity(android.view.Gravity.CENTER_VERTICAL);
        link.setMinHeight(Math.round(48 * density));
        link.setMinWidth(Math.round(48 * density));
        link.setCompoundDrawablePadding(Math.round(4 * density));
        final Drawable chevron = palette.getDrawable(zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s);
        if (chevron != null && !(context.getResources().getConfiguration().screenWidthDp <= 360 && context.getResources().getConfiguration().fontScale >= 1.5f)) {
            final Drawable tinted = chevron.mutate();
            tinted.setTint(color);
            tinted.setAutoMirrored(true);
            link.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, tinted, null);
        }
        final android.util.TypedValue ripple = new android.util.TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true) && ripple.resourceId != 0) link.setBackgroundResource(ripple.resourceId);
        link.setClickable(true);
        link.setFocusable(true);
        androidx.core.view.ViewCompat.setAccessibilityDelegate(link, new androidx.core.view.AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, androidx.core.view.accessibility.AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        return link;
    }

    /**
     * Details of a pending JavaScript dialog: the complete localized {@code text} in its own reading dialog over it (the skin's frame, the text scrolling, one OK
     * pinned under it; screen protection as every viewer dialog). It only displays: no listener of the pending dialog runs, and the choice is neither resolved,
     * dismissed nor replayed, nor any preference or route changed. Closing it (OK, Back, outside) returns to the same pending dialog. It opens only while that
     * dialog is shown in a live Activity, one at a time, and closes with that dialog's window (a decision, or the Activity dismissing its dialogs on pause).
     */
    static void openScriptDetails(AlertDialog pending, Context context, CharSequence title, CharSequence text, Consent kind) {
        openScriptDetails(pending, context, title, text, kind, false);
    }

    private static void openScriptDetails(AlertDialog pending, Context context, CharSequence title, CharSequence text,
            Consent kind, boolean nymHelp) {
        final android.app.Activity activity = activityOf(context);
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || !pending.isShowing() || pending.getWindow() == null) return;
        final View anchor = pending.getWindow().getDecorView();
        if (!anchor.isAttachedToWindow() || (anchor.getTag(R.id.consent_details) instanceof android.app.Dialog open && open.isShowing())) return;
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(context);
        final boolean speech = nymHelp && zorro;
        final var builder = new AlertDialog.Builder(context, speech ? R.style.E_Dialog_Pinned : 0)
                .setTitle(title).setPositiveButton(android.R.string.ok, null);
        if (speech) builder.setView(zorroScriptBubble(context, text));
        else builder.setMessage(text);
        if (zorro) builder.setIcon(R.drawable.e_mascot_alert);
        final AlertDialog details = builder.create();
        final View.OnAttachStateChangeListener closeWithChoice = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) { }
            @Override public void onViewDetachedFromWindow(View view) { view.removeOnAttachStateChangeListener(this); details.dismiss(); }
        };
        details.setOnDismissListener(d -> {
            anchor.removeOnAttachStateChangeListener(closeWithChoice);
            if (anchor.getTag(R.id.consent_details) == details) anchor.setTag(R.id.consent_details, null);
        });
        anchor.setTag(R.id.consent_details, details);
        anchor.addOnAttachStateChangeListener(closeWithChoice);
        crypto.crab.app.purl.utils.ScreenCapturePolicy.showDialog(details, activity);
        adaptDialog(details, context);
        final var palette = scriptPalette(context);
        if (details.findViewById(android.R.id.message) instanceof TextView message)
            message.setTextColor(palette.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        if (speech) {
            styleZorroScriptSpeech(details);
        } else {
            if (zorro) {
                styleZorroWarningPortrait(details, R.drawable.e_deco_spot_alert);
                actionsDivider(details);
                if (details.findViewById(R.id.alertTitle) instanceof TextView heading) heading.setGravity(android.view.Gravity.START);
                if (details.findViewById(R.id.title_template) instanceof LinearLayout head) head.setGravity(android.view.Gravity.START);
            }
            pinActions(details, null);
        }
        keepScriptWords(details, kind);
    }

    private static android.app.Activity activityOf(Context context) {
        for (Context c = context; c != null; c = c instanceof android.content.ContextWrapper wrapper ? wrapper.getBaseContext() : null)
            if (c instanceof android.app.Activity activity) return activity;
        return null;
    }

    private static AlertDialog nymScriptHelpDialog(Context context, boolean zorro) {
        final String introduction = context.getString(R.string.nym_script_help_state) + "\n"
                + context.getString(R.string.nym_script_help_action, context.getString(R.string.native_forms_javascript));
        final View body;
        final TextView disclosure;
        if (zorro) {
            body = zorroScriptBubble(context, introduction);
            disclosure = detailsLink(context, scriptPalette(context), true);
            body.setTag(R.id.consent_details, disclosure);
        } else {
            final LinearLayout panel = scriptBody(context, false, introduction, null);
            styleWarningText((TextView) panel.getChildAt(0), scriptPalette(context), false);
            body = panel;
            disclosure = panel.findViewById(R.id.consent_details);
        }
        final var dialog = new AlertDialog.Builder(context, zorro ? R.style.E_Dialog_Pinned : 0)
                .setTitle(R.string.nym_javascript_warning_title)
                .setView(body)
                .setPositiveButton(R.string.close, null)
                .create();
        disclosure.setOnClickListener(view -> openScriptDetails(dialog, context,
                context.getText(R.string.nym_javascript_warning_title), context.getText(R.string.nym_script_help_details),
                Consent.SCRIPT_EXPLANATION, true));
        return dialog;
    }

    static void showNymScriptHelp(AlertDialog dialog, android.app.Activity activity, boolean zorro) {
        if (zorro) dialog.setIcon(R.drawable.e_mascot_alert);
        else warnIcon(dialog, scriptPalette(activity), false);
        crypto.crab.app.purl.utils.ScreenCapturePolicy.showDialog(dialog, activity);
        adaptDialog(dialog, activity);
        if (zorro) {
            styleZorroScriptSpeech(dialog);
            final View body = dialog.findViewById(R.id.consent_body);
            final LinearLayout footer = dialog.findViewById(R.id.buttonPanel);
            footer.addView((View) body.getTag(R.id.consent_details), 0, new LinearLayout.LayoutParams(-2, -2));
        } else {
            pinActions(dialog, null);
        }
        keepScriptWords(dialog, Consent.SCRIPT_EXPLANATION);
    }

    static AlertDialog.Builder scriptInfoDialog(Context context, boolean zorro, int title, CharSequence detail) {
        final View body;
        if (zorro) {
            body = zorroScriptBubble(context, detail);
        } else {
            final var scroll = new android.widget.ScrollView(context);
            final var palette = scriptPalette(context);
            final var message = scriptParagraph(context, palette, false, detail);
            final int pad = Math.round(14 * context.getResources().getDisplayMetrics().density);
            message.setPaddingRelative(pad, pad, pad, pad);
            message.setBackground(palette.getDrawable(R.drawable.b_bg_round16_outline));
            scroll.addView(message, new android.widget.FrameLayout.LayoutParams(-1, -2));
            body = scroll;
        }
        return new AlertDialog.Builder(context, zorro ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned)
                .setTitle(title)
                .setView(body)
                .setPositiveButton(R.string.close, null);
    }

    static void showScriptCompatibilityDialog(AlertDialog dialog, android.app.Activity activity, boolean zorro) {
        if (zorro) dialog.setIcon(R.drawable.e_mascot_alert);
        else warnIcon(dialog, scriptPalette(activity), false);
        crypto.crab.app.purl.utils.ScreenCapturePolicy.showDialog(dialog, activity);
        adaptDialog(dialog, activity);
        if (zorro) styleZorroScriptSpeech(dialog);
        else pinActions(dialog, null);
    }

    private static android.widget.ScrollView zorroScriptBubble(Context context, CharSequence text) {
        final float density = context.getResources().getDisplayMetrics().density;
        final var bubble = new android.widget.ScrollView(context);
        bubble.setId(R.id.consent_body);
        final var palette = scriptPalette(context);
        bubble.setBackground(palette.getDrawable(R.drawable.e_bg_bubble_limit_top));
        bubble.setPaddingRelative(Math.round(12 * density), Math.round(22 * density),
                Math.round(12 * density), Math.round(12 * density));
        bubble.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        final String copy = text.toString();
        final var paragraphs = new android.text.SpannableString(copy);
        final int gapHeight = Math.round(8 * density);
        for (int gap = copy.indexOf("\n\n"); gap >= 0; gap = copy.indexOf("\n\n", gap + 2)) {
            paragraphs.setSpan(new CompactParagraphGap(gapHeight), gap + 1, gap + 2,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        final TextView message = scriptParagraph(context, palette, true, paragraphs);
        message.setLineSpacing(0, 1.15f);
        message.setTextColor(palette.getColor(R.color.e_on_bubble));
        bubble.addView(message, new android.widget.FrameLayout.LayoutParams(-1, -2));
        return bubble;
    }

    private static void styleZorroScriptSpeech(AlertDialog dialog) {
        styleZorroWarningPortrait(dialog, R.drawable.e_deco_spot_script_warning);
        final LinearLayout heading = dialog.findViewById(R.id.title_template);
        final View portrait = dialog.findViewById(android.R.id.icon);
        final var position = (LinearLayout.LayoutParams) portrait.getLayoutParams();
        position.topMargin = position.bottomMargin;
        position.bottomMargin = 0;
        portrait.setLayoutParams(position);
        heading.bringChildToFront(portrait);
        actionsDivider(dialog);
    }

    private static void styleZorroWarningPortrait(AlertDialog dialog, int backdrop) {
        if (dialog.findViewById(android.R.id.icon) instanceof android.widget.ImageView portrait) {
            final int size = Math.round(56 * portrait.getResources().getDisplayMetrics().density);
            final var params = portrait.getLayoutParams();
            params.width = size;
            params.height = size;
            portrait.setLayoutParams(params);
            portrait.setBackgroundResource(backdrop);
        }
    }

    /**
     * The Enable JavaScript explanation, shared by {@code WebActivity.showNativeScriptExplanation} (which supplies the deciding listener) and the host fixtures
     * (which supply none). {@code privateWarning} is the Tor or I2P warning string, or 0 for an ordinary viewer. The first screen is the approved compact lead: the
     * risk (a private viewer's names its route, as the title does not) and the recommendation; Clear shows a private viewer's risk in its warning box pinned above
     * the decisions. The visible Details link opens the complete text: the recommendation, the unchanged explanation and a private viewer's whole warning without
     * its recommendation sentence (stated once). The answer is the short Enable; the dialog title keeps the full "Enable JavaScript".
     */
    public static AlertDialog nativeScriptDialog(Context context, boolean zorro, int privateWarning, boolean enableChoice,
            android.content.DialogInterface.OnClickListener enable) {
        final boolean i2p = privateWarning == R.string.i2p_javascript_warning;
        final boolean nym = privateWarning == R.string.nym_javascript_warning;
        if (nym && !enableChoice) return nymScriptHelpDialog(context, zorro);
        final String advice = context.getString(R.string.js_compact_recommend);
        final String risk = nym ? context.getString(R.string.nym_javascript_network_risk) + " "
                + context.getString(R.string.nym_native_sign_in_disclosure)
                : context.getString(privateWarning == 0 ? R.string.js_compact_native_direct
                    : i2p ? R.string.js_compact_native_i2p : R.string.js_compact_native_tor);
        final boolean banner = !zorro && privateWarning != 0;
        final LinearLayout body = scriptBody(context, zorro, banner ? advice : risk + " " + advice, banner ? risk : null);
        final var builder = new AlertDialog.Builder(context).setTitle(R.string.native_forms_javascript).setView(body);
        if (enableChoice) builder.setPositiveButton(R.string.native_forms_javascript_enable, enable).setNegativeButton(android.R.string.cancel, null);
        else {
            builder.setPositiveButton(android.R.string.ok, null);
            if (zorro) builder.setIcon(R.drawable.e_mascot_alert);
        }
        final AlertDialog dialog = builder.create();
        if (!enableChoice && !zorro) warnIcon(dialog, scriptPalette(context), false);
        final String scope = context.getString(R.string.js_scope);
        final String route = nym ? context.getString(R.string.nym_route_name) : i2p ? "I2P" : "Tor";
        body.setTag(R.id.consent_choice_label, privateWarning == 0 ? scope : scope + " · " + route);
        final StringBuilder full = new StringBuilder(context.getString(i2p ? R.string.js_recommend_i2p : R.string.js_recommend))
                .append("\n\n").append(context.getString(R.string.native_forms_javascript_explanation));
        if (privateWarning != 0) full.append("\n\n").append(warningWithoutRecommendation(context, privateWarning));
        body.findViewById(R.id.consent_details).setOnClickListener(v -> openScriptDetails(dialog, context, context.getText(R.string.native_forms_javascript),
                full.toString(), Consent.SCRIPT_EXPLANATION));
        return dialog;
    }

    /** A private viewer's complete JavaScript warning without its recommendation sentence (the Enable JavaScript Details state that sentence once, first). */
    static String warningWithoutRecommendation(Context context, int warning) {
        return withoutSentence(context.getString(warning), context.getString(warning == R.string.i2p_javascript_warning ? R.string.js_recommend_i2p : R.string.js_recommend));
    }

    /** {@code text} without one sentence (and the space it leaves); the text itself when the sentence is not in it. */
    static String withoutSentence(CharSequence text, String sentence) {
        final String all = text.toString();
        final int at = all.indexOf(sentence);
        if (at < 0) return all;
        return (all.substring(0, at) + " " + all.substring(at + sentence.length())).replaceAll("\\s{2,}", " ").trim();
    }

    /**
     * After show(): the short Enable/Disable answers keep their visible word first in a spoken name that says what they apply to (label in name), because the
     * word alone no longer carries "JavaScript". Only the JavaScript choice and the Enable JavaScript explanation have these answers.
     */
    static void describeScriptActions(AlertDialog dialog, Context context, Consent kind) {
        if (kind == Consent.JS_CHOICE) {
            describeAction(dialog, android.app.Dialog.BUTTON_POSITIVE, context.getString(R.string.js_choice_disable_description));
            describeAction(dialog, android.app.Dialog.BUTTON_NEGATIVE, context.getString(R.string.native_forms_javascript));
        } else if (kind == Consent.SCRIPT_EXPLANATION && dialog.getButton(android.app.Dialog.BUTTON_NEGATIVE) != null
                && dialog.getButton(android.app.Dialog.BUTTON_NEGATIVE).getVisibility() == View.VISIBLE) {
            describeAction(dialog, android.app.Dialog.BUTTON_POSITIVE, context.getString(R.string.native_forms_javascript));
        }
    }

    private static void describeAction(AlertDialog dialog, int which, String spoken) {
        final var button = dialog.getButton(which);
        if (button != null) button.setContentDescription(spoken);
    }

    /** The viewer's consent/choice dialogs that share one frame in both templates. */
    public enum Consent { JS_CHOICE, FORMS, SCRIPT_EXPLANATION, ONION }

    /**
     * Consent hierarchy, before show(). Clear heads each dialog with the template's glyph (code for the JavaScript dialogs, file for forms,
     * the onion for the Tor destination); Zorro draws no glyph above its title and states the choice in a label instead.
     */
    public static void consentIcon(AlertDialog dialog, Context context, boolean zorro, Consent kind) {
        if (zorro) return;
        final Drawable icon = context.getDrawable(switch (kind) {
            case JS_CHOICE, SCRIPT_EXPLANATION -> R.drawable.b_ic_code;
            case FORMS -> R.drawable.b_ic_file;
            case ONION -> R.drawable.b_ic_tor;
        });
        if (icon == null) return;
        final Context palette = kind == Consent.JS_CHOICE || kind == Consent.SCRIPT_EXPLANATION
                ? scriptPalette(context) : context;
        icon.mutate().setTint(palette.getColor(R.color.b_primary));
        dialog.setIcon(icon);
    }

    /**
     * After show(): Zorro's "Your choice · This viewer only · ..." label above the title, a plain body, and the template's glyph on the
     * primary answer (check on the Disable answer, code on Enable JavaScript, the onion on Open); Clear keeps its amber warning body.
     * Wording, answers and every listener are the Activity's.
     */
    public static void consentBody(AlertDialog dialog, Context context, boolean zorro, Consent kind) {
        describeScriptActions(dialog, context, kind);
        final boolean script = kind == Consent.JS_CHOICE || kind == Consent.SCRIPT_EXPLANATION;
        final Context palette = script ? scriptPalette(context) : context;
        if (!zorro) {
            warnBody(dialog, palette, false);
            // The template's Cancel is a plain text action under the decisions, not another outlined pill (the onion's Cancel too: "Cancel and close viewer").
            for (final int which : kind == Consent.ONION ? new int[] {android.app.Dialog.BUTTON_NEGATIVE} : new int[] {android.app.Dialog.BUTTON_NEUTRAL}) {
                if (dialog.getButton(which) instanceof com.google.android.material.button.MaterialButton cancel) textAction(cancel, palette);
            }
            if (kind == Consent.ONION) buttonIcon(dialog, android.app.Dialog.BUTTON_POSITIVE, R.drawable.b_ic_tor);
            // The B safety rule: the short warning is pinned directly above the confirm action (JavaScript with Tor/I2P, Enable JavaScript in a private viewer, onion);
            // the JavaScript dialogs' compact bodies already hold that warning box (scriptBody).
            // B's Enable JavaScript (viewer_enable_js): the safe Cancel is the filled action and Enable JavaScript the outlined one (same buttons, order and listeners)
            if (kind == Consent.SCRIPT_EXPLANATION && dialog.getButton(android.app.Dialog.BUTTON_POSITIVE) instanceof com.google.android.material.button.MaterialButton enable
                    && dialog.getButton(android.app.Dialog.BUTTON_NEGATIVE) instanceof com.google.android.material.button.MaterialButton cancel && cancel.getVisibility() == View.VISIBLE)
                swapEmphasis(enable, cancel);
            if (script) scriptScopeAndSpacing(dialog, context, false, kind);
            pinActions(dialog, dialog.findViewById(R.id.consent_warning));
            keepScriptWords(dialog, kind);
            return;
        }
        adaptDialog(dialog, context);
        actionsDivider(dialog);
        // The template's consent title is left-aligned under its label (the centred icon-over-title heading is the warning arrangement).
        if (dialog.findViewById(R.id.alertTitle) instanceof TextView title) title.setGravity(android.view.Gravity.START);
        if (dialog.findViewById(R.id.title_template) instanceof LinearLayout head) head.setGravity(android.view.Gravity.START);
        choiceLabel(dialog, switch (kind) {
            case JS_CHOICE -> R.string.consent_choice_viewer;
            case FORMS -> R.string.consent_choice_forms;
            case SCRIPT_EXPLANATION -> R.string.consent_choice_script;
            case ONION -> R.string.consent_choice_onion;
        }, R.id.consent_choice_label, script ? palette : dialog.getContext());
        switch (kind) {
            case JS_CHOICE -> buttonIcon(dialog, android.app.Dialog.BUTTON_POSITIVE, R.drawable.e_ic_check);
            case SCRIPT_EXPLANATION -> {
                if (dialog.getButton(android.app.Dialog.BUTTON_NEGATIVE) instanceof android.widget.Button cancel
                        && cancel.getVisibility() == View.VISIBLE) {
                    buttonIcon(dialog, android.app.Dialog.BUTTON_POSITIVE, R.drawable.e_ic_code);
                } else {
                    styleZorroWarningPortrait(dialog, R.drawable.e_deco_spot_alert);
                }
            }
            case ONION -> buttonIcon(dialog, android.app.Dialog.BUTTON_POSITIVE, R.drawable.e_ic_tor);
            case FORMS -> { }
        }
        if (script) scriptScopeAndSpacing(dialog, context, true, kind);
        // E's dialogs keep the body scrolling and the actions pinned under the divider; two short answers sit side by side (onion), longer decisions stack full width.
        pinActions(dialog, null);
        keepScriptWords(dialog, kind);
        if (kind == Consent.ONION) flowActions(dialog);
    }

    /** Short scope above the title; compact spacing changes no type size, action order or target. */
    private static void scriptScopeAndSpacing(AlertDialog dialog, Context context, boolean zorro, Consent kind) {
        final View body = dialog.findViewById(R.id.consent_body);
        final CharSequence scope = body != null && body.getTag(R.id.consent_choice_label) instanceof CharSequence text ? text : context.getString(R.string.js_scope);
        if (!zorro && dialog.findViewById(R.id.topPanel) instanceof LinearLayout top) {
            final TextView label = new TextView(context);
            label.setId(R.id.consent_choice_label);
            label.setTextSize(14);
            label.setTextColor(scriptPalette(context).getColor(R.color.b_on_surface_variant));
            label.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            top.addView(label, new LinearLayout.LayoutParams(-1, -2));
        }
        final var config = context.getResources().getConfiguration();
        final boolean compact = config.screenWidthDp <= 360;
        if (dialog.findViewById(R.id.consent_choice_label) instanceof TextView label) label.setText(compact ? scope : context.getString(zorro
                ? (kind == Consent.JS_CHOICE ? R.string.consent_choice_viewer : R.string.consent_choice_script) : R.string.js_scope_full));
        if (!compact) {
            if (dialog.getWindow() != null) dialog.getWindow().setLayout(Math.round(Math.min(560, config.screenWidthDp - 48) * context.getResources().getDisplayMetrics().density), -2);
            return;
        }
        dialog.setTitle(R.string.js_title);
        final float d = context.getResources().getDisplayMetrics().density;
        // Compact Clear has an icon beside the heading, freeing a row without shrinking either token.
        if (!zorro && dialog.findViewById(R.id.title_template) instanceof LinearLayout head) {
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            if (dialog.findViewById(R.id.alertTitle) instanceof TextView title && title.getLayoutParams() instanceof LinearLayout.LayoutParams lp) {
                lp.width = 0; lp.weight = 1; title.setLayoutParams(lp); title.setGravity(android.view.Gravity.START);
            }
            if (dialog.findViewById(android.R.id.icon) instanceof View icon && icon.getLayoutParams() instanceof LinearLayout.LayoutParams lp) {
                lp.bottomMargin = 0; lp.setMarginEnd(Math.round(8*d)); icon.setLayoutParams(lp);
            }
        }
        // E's dialog contract allows the window minus 16dp; use the same compact margin for B.
        if (dialog.getWindow() != null) dialog.getWindow().setLayout(Math.round((config.screenWidthDp - 16) * d), -2);
        if (dialog.findViewById(R.id.parentPanel) instanceof View panel) panel.setPadding(Math.round(12*d), Math.round(8*d), Math.round(12*d), Math.round(8*d));
        if (body != null) body.setPadding(0, Math.round(4*d), 0, 0);
        if (dialog.findViewById(R.id.consent_warning) instanceof View warning) warning.setPadding(Math.round(8*d), Math.round(8*d), Math.round(8*d), Math.round(8*d));
        if (dialog.findViewById(R.id.buttonPanel) instanceof LinearLayout buttons) {
            buttons.setPadding(0, Math.round(4*d), 0, 0);
            for (int i = 0; i < buttons.getChildCount(); i++) {
                final View child = buttons.getChildAt(i);
                if (child instanceof android.widget.Button && child.getLayoutParams() instanceof LinearLayout.LayoutParams lp) lp.topMargin = Math.round(4*d);
            }
        }
    }

    /** In short, enlarged windows, put the destination ahead of supplementary scope
     * prose. Keep the same canonical selectable message and the same decision owners. */
    public static void compactArchiveDecision(AlertDialog dialog, LinearLayout content) {
        Context context=dialog.getContext();
        var config=context.getResources().getConfiguration();
        if(config.screenWidthDp>360) return;
        if(config.fontScale<1.5f) {
            // In a narrow window the stacked answers share the full reading width.
            // Retain the same buttons and gutters; do not leave a ragged half-width stack.
            for(int id:new int[]{android.R.id.button1,android.R.id.button2}) {
                View button=dialog.findViewById(id);
                if(button!=null) {var lp=button.getLayoutParams();lp.width=android.view.ViewGroup.LayoutParams.MATCH_PARENT;button.setLayoutParams(lp);}
            }
            return;
        }
        float d=context.getResources().getDisplayMetrics().density;
        if(dialog.getWindow()!=null) dialog.getWindow().setLayout(Math.round((config.screenWidthDp-16)*d),-2);
        if(dialog.findViewById(R.id.parentPanel) instanceof View panel)
            panel.setPadding(Math.round(12*d),Math.round(8*d),Math.round(12*d),Math.round(8*d));
        // pinActions copied the ordinary window gutters before this compact arrangement.
        // Align its footer to the same reading column instead of retaining the wider inset.
        if(dialog.findViewById(R.id.dialog_actions) instanceof View footer)
            footer.setPaddingRelative(Math.round(12*d),0,Math.round(12*d),Math.round(8*d));
        // Compact spacing uses the same 8dp rhythm as the body, preserving the divider.
        View divider=dialog.findViewById(R.id.consent_actions_divider);
        if(divider!=null && divider.getLayoutParams() instanceof LinearLayout.LayoutParams lp)lp.bottomMargin=Math.round(8*d);
        // The full "new visit, not opened yet" label stays in the scrollable explanation.
        View scope=dialog.findViewById(R.id.archive_confirm_choice);
        if(scope!=null && scope.getParent() instanceof LinearLayout row && row.getParent() instanceof android.view.ViewGroup parent) {
            parent.removeView(row);
            content.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
        // Destination kind is supplementary to the exact address and named route.
        View kind=content.findViewById(R.id.archive_confirm_destination);
        if(kind!=null && kind.getParent() instanceof android.view.ViewGroup parent) {
            parent.removeView(kind);
            content.addView(kind,new LinearLayout.LayoutParams(-1,-2));
        }
        if(dialog.findViewById(R.id.buttonPanel) instanceof LinearLayout buttons) {
            buttons.setPadding(0,Math.round(4*d),0,0);
            for(int i=0;i<buttons.getChildCount();i++) if(buttons.getChildAt(i).getLayoutParams() instanceof LinearLayout.LayoutParams lp)
                lp.topMargin=Math.round(4*d);
        }
        if(dialog.findViewById(R.id.buttonPanel) instanceof LinearLayout panel) {
            final var row=new CompactDecisionActions(context);
            for(int id:new int[]{android.R.id.button1,android.R.id.button2}) {
                View button=dialog.findViewById(id);
                if(button==null) continue;
                ((android.view.ViewGroup)button.getParent()).removeView(button);
                row.addView(button,new LinearLayout.LayoutParams(-1,-2));
            }
            View old=panel.findViewWithTag("e_button_flow");
            if(old!=null) panel.removeView(old);
            panel.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
    }

    /** The same two choices: beside each other when their actual labels fit,
     * otherwise full-width rows. Never scale the text. */
    private static final class CompactDecisionActions extends LinearLayout {
        private final java.util.IdentityHashMap<View,int[]> originalPadding=new java.util.IdentityHashMap<>();
        CompactDecisionActions(Context context){super(context);setGravity(android.view.Gravity.CENTER_VERTICAL);}
        @Override protected void onMeasure(int widthSpec,int heightSpec) {
            int room=MeasureSpec.getSize(widthSpec),gap=Math.round(8*getResources().getDisplayMetrics().density);
            int column=(room-gap)/Math.max(1,getChildCount());boolean side=true;
            for(int i=0;i<getChildCount();i++) if(getChildAt(i) instanceof com.google.android.material.button.MaterialButton b) {
                float label=b.getPaint().measureText(b.getText().toString());
                int[] saved=originalPadding.computeIfAbsent(b,key->new int[]{b.getPaddingStart(),b.getPaddingEnd()});
                int start=room<Math.round(360*getResources().getDisplayMetrics().density)?gap:saved[0];
                int end=room<Math.round(360*getResources().getDisplayMetrics().density)?gap:saved[1];
                if(b.getPaddingStart()!=start || b.getPaddingEnd()!=end)b.setPaddingRelative(start,b.getPaddingTop(),end,b.getPaddingBottom());
                int padding=start+end;
                side &= label+padding<=column;
            }
            setOrientation(side?HORIZONTAL:VERTICAL);
            for(int i=0;i<getChildCount();i++) if(getChildAt(i) instanceof com.google.android.material.button.MaterialButton b) {
                int minimum=Math.round(48*getResources().getDisplayMetrics().density);
                if(b.getMinWidth()!=minimum)b.setMinWidth(minimum);
                if(b.getHyphenationFrequency()!=android.text.Layout.HYPHENATION_FREQUENCY_NONE)b.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                LayoutParams lp=(LayoutParams)b.getLayoutParams();lp.width=side?0:-1;lp.weight=side?1:0;lp.setMarginStart(side&&i>0?gap:0);lp.topMargin=!side&&i>0?gap:0;
            }
            super.onMeasure(widthSpec,heightSpec);
        }
    }

    /** E: the template rules off the actions from the body with a divider (the first view of the button panel). */
    public static void actionsDivider(AlertDialog dialog) {
        final Context context = dialog.getContext();
        if (dialog.findViewById(R.id.buttonPanel) instanceof LinearLayout actions && actions.findViewById(R.id.consent_actions_divider) == null) {
            final View divider = new View(context);
            divider.setId(R.id.consent_actions_divider);
            divider.setBackgroundColor(context.getColor(R.color.e_outline_soft));
            divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            final LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, Math.max(1, Math.round(2 * context.getResources().getDisplayMetrics().density)));
            dividerParams.bottomMargin = Math.round(14 * context.getResources().getDisplayMetrics().density);
            actions.addView(divider, 0, dividerParams);
        }
    }

    /** Exchanges the drawn emphasis (fill, outline, text and ripple colours) of two dialog actions; their texts, order, ids and listeners stay. */
    static void swapEmphasis(com.google.android.material.button.MaterialButton a, com.google.android.material.button.MaterialButton b) {
        final ColorStateList fill = a.getBackgroundTintList(), text = a.getTextColors(), stroke = a.getStrokeColor(), ripple = a.getRippleColor();
        final int width = a.getStrokeWidth();
        a.setBackgroundTintList(b.getBackgroundTintList()); a.setTextColor(b.getTextColors()); a.setStrokeColor(b.getStrokeColor()); a.setStrokeWidth(b.getStrokeWidth()); a.setRippleColor(b.getRippleColor());
        b.setBackgroundTintList(fill); b.setTextColor(text); b.setStrokeColor(stroke); b.setStrokeWidth(width); b.setRippleColor(ripple);
    }

    /** A dialog action drawn as the template's text action (no outline, no fill); its click owner is unchanged. */
    public static void textAction(com.google.android.material.button.MaterialButton button, Context context) {
        button.setStrokeWidth(0);
        button.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        button.setTextColor(context.getColor(R.color.b_primary));
    }

    /** B's amber warning banner (glyph and text on the warning container) made of a consent fact row; it is then pinned above the actions. */
    static void warningBanner(LinearLayout row, Context context) {
        final float density = context.getResources().getDisplayMetrics().density;
        row.setId(R.id.consent_warning);
        row.setBackgroundResource(R.drawable.b_bg_round12);
        row.setBackgroundTintList(ColorStateList.valueOf(context.getColor(R.color.b_warn_container)));
        row.setPadding(Math.round(14 * density), Math.round(12 * density), Math.round(14 * density), Math.round(12 * density));
        for (int i = 0; i < row.getChildCount(); i++) {
            if (row.getChildAt(i) instanceof android.widget.ImageView icon && icon.getDrawable() != null) icon.getDrawable().mutate().setTint(context.getColor(R.color.b_on_warn_container));
            if (row.getChildAt(i) instanceof TextView text) text.setTextColor(context.getColor(R.color.b_on_warn_container));
        }
    }

    /**
     * Pins a viewer dialog's actions under its scrolling body (E DESIGN "Dialogs": the body grows to the window before it scrolls and the actions are pinned below it; B's
     * safety rule pins the short {@code banner} directly above the confirm action). The skin's alert layout scrolls as a whole; here its body keeps scrolling (now with a
     * fading edge) and the button panel (with E's divider) moves below it, in a column that the window bounds. Every view, id, listener and label stays the dialog's own;
     * nothing is decided here. Done once per dialog.
     */
    public static void pinActions(AlertDialog dialog, View banner) {
        if (dialog.findViewById(R.id.dialog_actions) != null || !(dialog.findViewById(R.id.parentPanel) instanceof LinearLayout panel)
                || !(panel.getParent() instanceof android.widget.ScrollView body) || !(body.getParent() instanceof android.view.ViewGroup host)) return;
        final Context context = dialog.getContext();
        final float density = context.getResources().getDisplayMetrics().density;
        final PinnedColumn column = new PinnedColumn(context);
        column.setOrientation(LinearLayout.VERTICAL);
        final int index = host.indexOfChild(body);
        final android.view.ViewGroup.LayoutParams params = body.getLayoutParams();
        host.removeViewAt(index);
        host.addView(column, index, params);
        column.addView(body, new LinearLayout.LayoutParams(-1, -2, 1f));
        final LinearLayout actions = new LinearLayout(context);
        actions.setId(R.id.dialog_actions);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setPadding(panel.getPaddingStart(), 0, panel.getPaddingEnd(), panel.getPaddingBottom());
        panel.setPaddingRelative(panel.getPaddingStart(), panel.getPaddingTop(), panel.getPaddingEnd(), Math.round(4 * density));
        if (banner != null && banner.getParent() instanceof android.view.ViewGroup owner) {
            column.banner(banner, owner, owner.indexOfChild(banner), actions);
            owner.removeView(banner);
            final LinearLayout.LayoutParams bannerParams = new LinearLayout.LayoutParams(-1, -2);
            bannerParams.topMargin = Math.round(8 * density);
            actions.addView(banner, bannerParams);
        }
        if (panel.findViewById(R.id.buttonPanel) instanceof View buttons && buttons.getParent() instanceof android.view.ViewGroup owner) {
            owner.removeView(buttons);
            actions.addView(buttons, new LinearLayout.LayoutParams(-1, -2));
        }
        column.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        body.setVerticalFadingEdgeEnabled(true);
        body.setFadingEdgeLength(Math.round(32 * density));
    }

    /**
     * The column of a pinned dialog. Its warning banner is pinned with the actions (B's safety rule, also at 200% on a phone) while a quarter of the window, at least 96dp,
     * remains for the scrolling body; where it would not (a 320x480 screen at 200% text, a long warning and three two-line answers) the banner goes back to the end of the
     * scrolling body, directly above the still pinned actions, so the answers stay whole 48dp targets in view and the warning stays whole one scroll away. Measured, not
     * guessed; it returns when there is room again.
     */
    static final class PinnedColumn extends LinearLayout {
        private static final int[] ANSWERS = {android.R.id.button1, android.R.id.button2, android.R.id.button3};
        private View banner;
        private android.view.ViewGroup home, pinned;
        private int homeIndex;
        private int[][] answerDesign; // the JavaScript dialogs: each answer's own side padding and glyph place (keepAnswerWords)
        PinnedColumn(Context context) { super(context); }
        void banner(View banner, android.view.ViewGroup home, int homeIndex, android.view.ViewGroup pinned) { this.banner = banner; this.home = home; this.homeIndex = homeIndex; this.pinned = pinned; }
        boolean bannerPinned() { return banner != null && banner.getParent() == pinned; }
        /** The JavaScript dialogs: each marked answer keeps its whole word beside its glyph ({@link ViewerPresentation#fitWordBesideGlyph}), decided at every measure from the design kept here. */
        void keepAnswerWords() {
            answerDesign = new int[ANSWERS.length][];
            for (int i = 0; i < ANSWERS.length; i++)
                if (findViewById(ANSWERS[i]) instanceof com.google.android.material.button.MaterialButton button)
                    answerDesign[i] = new int[] {button.getPaddingStart(), button.getPaddingEnd(), button.getIconGravity()};
        }
        private boolean fitAnswers() {
            boolean changed = false;
            for (int i = 0; answerDesign != null && i < ANSWERS.length; i++)
                if (answerDesign[i] != null && answerDesign[i][2] == com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START
                        && findViewById(ANSWERS[i]) instanceof com.google.android.material.button.MaterialButton button && Boolean.TRUE.equals(button.getTag(R.id.whole_words)) && button.getVisibility() != View.GONE)
                    changed |= fitWordBesideGlyph(button, answerDesign[i][0], answerDesign[i][1]);
            return changed;
        }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            super.onMeasure(widthSpec, heightSpec);
            // a JavaScript dialog's answers keep their whole word beside a glyph, then the marked texts' whole-word rule is decided at the widths just measured (a label whose
            // width depends on its own lines settles in a later pass)
            for (int pass = 0; pass < 3 && (fitAnswers() || decideWholeWords(this)); pass++) super.onMeasure(widthSpec, heightSpec);
            if (banner == null || MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) return;
            final int room = MeasureSpec.getSize(heightSpec);
            final int body = Math.max(room / 4, Math.round(96 * getResources().getDisplayMetrics().density));
            final boolean fits = pinned.getMeasuredHeight() + (bannerPinned() ? 0 : banner.getMeasuredHeight()) <= room - body;
            if (fits == bannerPinned()) return;
            final android.view.ViewGroup.LayoutParams params = banner.getLayoutParams();
            ((android.view.ViewGroup) banner.getParent()).removeView(banner);
            if (fits) pinned.addView(banner, 0, params); else home.addView(banner, Math.min(homeIndex, home.getChildCount()), params);
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    /**
     * The JavaScript dialogs (the Tor/I2P choice and the Enable JavaScript explanation) keep whole words: every text (label, title, intro, warning) hyphenates only a word
     * wider than its line, and each answer keeps its word beside its glyph; {@link PinnedColumn} decides both at the measured width of every pass (a wider measure returns
     * the design's own arrangement). Nothing else of the dialog changes. Display only.
     */
    static void keepScriptWords(AlertDialog dialog, Consent kind) {
        if ((kind != Consent.JS_CHOICE && kind != Consent.SCRIPT_EXPLANATION) || dialog.getWindow() == null) return;
        wholeWordTexts(dialog.getWindow().getDecorView());
        if (dialog.findViewById(R.id.dialog_actions) instanceof View actions && actions.getParent() instanceof PinnedColumn column) column.keepAnswerWords();
    }

    private static void wholeWordTexts(View view) {
        if (view instanceof android.widget.Button) return; // the answers keep adaptDialog's own rule
        if (view instanceof TextView text && text.getText().length() > 0) wholeWordsUnlessTooLong(text);
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) wholeWordTexts(group.getChildAt(i));
    }

    /**
     * E's two short answers side by side (E DESIGN "Buttons wrap, never break": whole buttons flow and wrap onto the next line where they do not fit; a label longer than the
     * line takes the whole line). The buttons, their order and listeners are the dialog's; only their row changes.
     */
    public static void flowActions(AlertDialog dialog) {
        if (!(dialog.findViewById(R.id.buttonPanel) instanceof LinearLayout panel) || panel.findViewWithTag("e_button_flow") != null) return;
        final Context context = dialog.getContext();
        final float density = context.getResources().getDisplayMetrics().density;
        final com.google.android.material.chip.ChipGroup flow = new com.google.android.material.chip.ChipGroup(context);
        flow.setTag("e_button_flow");
        flow.setChipSpacingHorizontal(Math.round(10 * density));
        flow.setChipSpacingVertical(Math.round(10 * density));
        final java.util.List<View> buttons = new java.util.ArrayList<>();
        for (int i = 0; i < panel.getChildCount(); i++) if (panel.getChildAt(i) instanceof android.widget.Button button && button.getVisibility() == View.VISIBLE) buttons.add(button);
        int at = -1;
        for (final View button : buttons) { if (at < 0) at = panel.indexOfChild(button); panel.removeView(button); }
        for (final View button : buttons) {
            if (button instanceof android.widget.Button b) b.setMinWidth(Math.round(148 * density));
            flow.addView(button, new android.view.ViewGroup.MarginLayoutParams(-2, -2));
        }
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = Math.round(6 * density);
        panel.addView(flow, Math.max(0, at), params);
    }

    /**
     * The onion confirmation (B and E {@code screen_viewer_onion}), shared by {@code WebActivity.showOnionOverride} (which supplies the deciding listeners) and the host fixture.
     * The destination is shown on its own, in a well and in the monospace face, selectable and spoken as itself (E: under its "Destination · Onion service" label); the question
     * follows; the complete routing/DNS/Safe Browsing warning is shown whole: E as the small note, B split at its first sentence, the rest as secondary text and the first
     * sentence as the warning banner pinned directly above "Open with Tor" (the warning's two parts are the existing complete text).
     */
    public static AlertDialog onionDialog(Context context, String destination, android.content.DialogInterface.OnClickListener open,
            android.content.DialogInterface.OnClickListener cancel, android.content.DialogInterface.OnCancelListener onCancel) {
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(context);
        return new AlertDialog.Builder(context).setTitle(R.string.onion_route_confirmation_title)
                .setView(onionBody(context, zorro, destination))
                .setPositiveButton(zorro ? R.string.onion_route_open : R.string.onion_route_open_tor, open)
                .setNegativeButton(zorro ? android.R.string.cancel : R.string.onion_route_cancel_close, cancel)
                .setOnCancelListener(onCancel).create();
    }

    static View onionBody(Context context, boolean zorro, String destination) {
        final android.content.res.Resources res = context.getResources();
        final float density = res.getDisplayMetrics().density;
        final LinearLayout box = new LinearLayout(context);
        box.setId(R.id.consent_body);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Math.round(12 * density), 0, Math.round(4 * density));
        final LinearLayout well = new LinearLayout(context);
        well.setId(R.id.onion_destination);
        well.setOrientation(LinearLayout.VERTICAL);
        well.setBackgroundResource(zorro ? R.drawable.e_bg_well : R.drawable.b_bg_round12);
        if (!zorro) well.setBackgroundTintList(ColorStateList.valueOf(context.getColor(R.color.b_surface_container)));
        well.setPadding(Math.round(12 * density), Math.round(10 * density), Math.round(12 * density), Math.round(10 * density));
        if (zorro) {
            final TextView kind = new TextView(context);
            kind.setText(context.getString(R.string.archive_confirm_destination, context.getString(R.string.destination_onion))); // this confirmation exists only for onion destinations
            kind.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, res.getDimension(R.dimen.e_type_label));
            kind.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            kind.setTextColor(context.getColor(R.color.e_ink));
            kind.setLineSpacing(0, 1.15f);
            kind.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
            well.addView(kind, new LinearLayout.LayoutParams(-1, -2));
        }
        final ViewerUrlTextView url = new ViewerUrlTextView(context);
        url.setId(R.id.onion_destination_url);
        url.setTypeface(android.graphics.Typeface.MONOSPACE);
        url.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, zorro ? res.getDimension(R.dimen.e_type_mono) : 14 * res.getDisplayMetrics().scaledDensity);
        url.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        url.setLineSpacing(0, zorro ? 1.25f : 1.3f);
        url.setTextIsSelectable(true);
        url.unbounded(); // the dialog body scrolls
        ViewerUrlBreaks.show(url, destination, ViewerUrlBreaks.Kind.URL, false);
        well.addView(url, new LinearLayout.LayoutParams(-1, -2));
        box.addView(well, new LinearLayout.LayoutParams(-1, -2));
        final TextView question = new TextView(context);
        question.setText(R.string.onion_route_confirmation_body);
        question.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, zorro ? res.getDimension(R.dimen.e_type_body) : 16 * res.getDisplayMetrics().scaledDensity);
        question.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg));
        question.setLineSpacing(0, zorro ? 1.3f : 1.35f);
        final LinearLayout.LayoutParams questionParams = new LinearLayout.LayoutParams(-1, -2);
        questionParams.topMargin = Math.round(12 * density);
        box.addView(question, questionParams);
        // the complete warning (one existing string): E shows it whole as the note; B splits it after its first sentence (that sentence is the existing lead string)
        final String warning = context.getString(R.string.tor_network_privacy_limits), lead = context.getString(R.string.tor_network_privacy_lead);
        final boolean split = !zorro && warning.startsWith(lead) && warning.length() > lead.length();
        final TextView note = new TextView(context);
        note.setId(R.id.onion_note);
        note.setText(split ? warning.substring(lead.length()).trim() : warning);
        note.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, zorro ? res.getDimension(R.dimen.e_type_small) : 14 * res.getDisplayMetrics().scaledDensity);
        note.setTextColor(context.getColor(zorro ? R.color.e_ink : R.color.b_on_surface_variant));
        note.setLineSpacing(0, zorro ? 1.25f : 1.35f);
        final LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2);
        noteParams.topMargin = Math.round(10 * density);
        box.addView(note, noteParams);
        if (split) {
            // B's banner: the warning's first sentence with the warning glyph; consentBody pins it above the actions
            final LinearLayout banner = new LinearLayout(context);
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(android.view.Gravity.TOP);
            final android.widget.ImageView icon = new android.widget.ImageView(context);
            final Drawable glyph = context.getDrawable(R.drawable.b_ic_warning);
            if (glyph != null) { glyph.mutate().setTint(context.getColor(R.color.b_on_warn_container)); icon.setImageDrawable(glyph); }
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            final LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(Math.round(20 * res.getDisplayMetrics().scaledDensity), Math.round(20 * res.getDisplayMetrics().scaledDensity));
            iconParams.topMargin = Math.round(2 * density);
            banner.addView(icon, iconParams);
            final TextView first = new TextView(context);
            first.setText(lead);
            first.setTextSize(14);
            first.setLineSpacing(0, 1.35f);
            final LinearLayout.LayoutParams firstParams = new LinearLayout.LayoutParams(0, -2, 1);
            firstParams.setMarginStart(Math.round(12 * density));
            banner.addView(first, firstParams);
            warningBanner(banner, context);
            box.addView(banner, new LinearLayout.LayoutParams(-1, -2));
        }
        return box;
    }

    public static void warnBody(AlertDialog dialog, Context context, boolean zorro) {
        adaptDialog(dialog, context);
        if (dialog.findViewById(android.R.id.message) instanceof TextView message) styleWarningText(message, context, zorro);
    }

    private static void styleWarningText(TextView message, Context context, boolean zorro) {
        final float density = context.getResources().getDisplayMetrics().density;
        final int pad = Math.round(12 * density);
        message.setBackgroundResource(zorro ? R.drawable.e_bg_bubble_banner_limit : R.drawable.b_bg_round12);
        if (!zorro) message.setBackgroundTintList(ColorStateList.valueOf(context.getColor(R.color.b_warn_container)));
        message.setTextColor(context.getColor(zorro ? R.color.e_on_bubble : R.color.b_on_warn_container));
        message.setPadding(pad, pad, pad, pad);
    }
}
