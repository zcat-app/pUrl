package crypto.crab.app.purl.i2p;

import android.view.View;
import android.widget.TextView;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import crypto.crab.app.purl.R;

/**
 * Presentation-only I2P state binding shared by {@link I2pVisitActivity} and host fixtures. The caller supplies the
 * decisions (enabled flags, texts) that the controller-derived logic already made; this class never starts, loads,
 * cancels or stops anything and grants no readiness.
 */
public final class I2pVisitPresentation {
    private I2pVisitPresentation() { }

    /**
     * One consistent panel state. {@code limit} is empty when no deadline notice is shown; {@code traffic} is empty when the owner
     * has no wire observation (the static details hint then stands alone); {@code startReason} is empty unless a visible Start is
     * disabled for the pending retirement. {@code blocked} is the owner's BLOCKED retirement and {@code retiring} any withdrawn,
     * not yet COMPLETE retirement. All are restatements of the snapshot the caller already read.
     */
    public record Panel(String stage, String reason, String elapsed, String limit, boolean startVisible, boolean startEnabled,
            boolean cancelEnabled, boolean loadEnabled, boolean stopEnabled, boolean checkEnabled, boolean progress,
            String traffic, String startReason, boolean blocked, boolean retiring, Tone tone) {
        /** The original eleven-input panel (no traffic line, Start reason, blocked card, retirement note or stage colour). */
        public Panel(String stage, String reason, String elapsed, String limit, boolean startVisible, boolean startEnabled,
                boolean cancelEnabled, boolean loadEnabled, boolean stopEnabled, boolean checkEnabled, boolean progress) {
            this(stage, reason, elapsed, limit, startVisible, startEnabled, cancelEnabled, loadEnabled, stopEnabled, checkEnabled,
                    progress, "", "", false, false, Tone.NEUTRAL);
        }
    }

    /**
     * The colour family of the stage line, as the original screen coloured it and as B-12 states it: amber while connecting, preparing,
     * stopping or recovery-blocked, green only for the viewer's own ready route, red only for a retired (off) generation. The word
     * and the pill beside it carry the state too; colour is never the only signal.
     */
    public enum Tone { NEUTRAL, PENDING, READY, OFF }

    public static void apply(View root, Panel panel) { apply(root, panel, false); }

    /** The owner identifies a specific refusal/cause; this flag changes presentation only. */
    public static void apply(View root, Panel panel, boolean specificReason) {
        root.findViewById(R.id.i2p_visit_load_reason).setTag(R.id.i2p_visit_load_reason, specificReason);
        text(root, R.id.i2p_visit_stage, plain(panel.stage()));
        tone(root, panel.tone());
        text(root, R.id.i2p_visit_load_reason, panel.reason());
        text(root, R.id.i2p_visit_elapsed, panel.elapsed());
        text(root, R.id.i2p_visit_notice, panel.limit());
        enable(root, R.id.i2p_visit_start, panel.startEnabled(), panel.startVisible());
        disabledAction(root, R.id.i2p_visit_start, panel.startReason().isEmpty()
                ? crypto.crab.app.purl.ui.DisabledActionStyle.Kind.UNAVAILABLE : crypto.crab.app.purl.ui.DisabledActionStyle.Kind.LATER);
        // Only the controls that can act are drawn: Cancel while preparing, Stop while active, Check while blocked.
        enable(root, R.id.i2p_visit_cancel, panel.cancelEnabled(), panel.cancelEnabled());
        enable(root, R.id.i2p_visit_load, panel.loadEnabled(), true);
        enable(root, R.id.i2p_visit_stop, panel.stopEnabled(), panel.stopEnabled());
        enable(root, R.id.i2p_visit_check_stop, panel.checkEnabled(), panel.checkEnabled());
        visible(root, R.id.i2p_visit_stop_scope, panel.stopEnabled());
        // The reason is always stated: a disabled Load's real cause, and, while Load is enabled, the ready route's own caveat (a ready
        // route does not prove the page is reachable or authentic). It is never withheld merely because Load can be pressed.
        visible(root, R.id.i2p_visit_load_reason, !panel.reason().isEmpty());
        text(root, R.id.i2p_visit_start_reason, panel.startReason());
        visible(root, R.id.i2p_visit_start_reason, !panel.startReason().isEmpty());
        visible(root, R.id.i2p_visit_blocked_card, panel.blocked());
        visible(root, R.id.i2p_visit_stop_note, panel.retiring());
        text(root, R.id.i2p_visit_traffic, panel.traffic());
        visible(root, R.id.i2p_visit_traffic, !panel.traffic().isEmpty());
        visible(root, R.id.i2p_visit_progress, panel.progress());
        visible(root, R.id.i2p_visit_limit_panel, !panel.limit().isEmpty());
        // As the opened references draw them: Clear's waiting Load carries the lock (B i2p_visit, "becomes available when the route is
        // ready"); Zorro's waiting actions carry the hourglass (E i2p_stopping's Start). Appearance only.
        disabledAction(root, R.id.i2p_visit_load, root.findViewById(R.id.viewer_sep1) != null
                ? crypto.crab.app.purl.ui.DisabledActionStyle.Kind.LATER : crypto.crab.app.purl.ui.DisabledActionStyle.Kind.UNAVAILABLE);
        for (final int id : new int[] {R.id.i2p_visit_names, R.id.i2p_visit_route_details}) asButton(root, root.findViewById(id));
        syncDetails(root);
        crypto.crab.app.purl.ui.web.ViewerPresentation.arrangeI2pFacts(root);
        crypto.crab.app.purl.ui.web.ViewerPresentation.arrangeStateBar(root);
    }

    /** A late WebView resource lookup can see the system mode instead of the window's mode.
     * Resolve once against an explicit configuration and retain only the I2P status colours. */
    public record RouteColors(int neutral, int pending, int ready, int off) {
        public static RouteColors resolve(android.content.Context context, boolean zorro, boolean dark) {
            final var config = new android.content.res.Configuration();
            config.uiMode = dark ? android.content.res.Configuration.UI_MODE_NIGHT_YES
                    : android.content.res.Configuration.UI_MODE_NIGHT_NO;
            final var palette = context.getApplicationContext().createConfigurationContext(config);
            return new RouteColors(
                    palette.getColor(zorro ? R.color.i2p_zorro_neutral : R.color.b_on_surface_variant),
                    palette.getColor(zorro ? R.color.i2p_zorro_pending : R.color.i2p_visit_pending),
                    palette.getColor(zorro ? R.color.i2p_zorro_ready : R.color.i2p_visit_ready),
                    palette.getColor(zorro ? R.color.i2p_zorro_off : R.color.i2p_visit_off));
        }

        int forTone(Tone tone) {
            return switch (tone) {
                case NEUTRAL -> neutral;
                case PENDING -> pending;
                case READY -> ready;
                case OFF -> off;
            };
        }
    }

    private static void tone(View root, Tone tone) {
        if (!(root.findViewById(R.id.i2p_visit_stage) instanceof TextView view)) return;
        var colors = (RouteColors) view.getTag(R.id.i2p_visit_stage);
        if (colors == null) {
            final boolean zorro = root.findViewById(R.id.viewer_sep1) != null;
            // This original label is inflated with the panel, before any late status changes.
            final boolean dark = androidx.core.graphics.ColorUtils.calculateLuminance(view.getCurrentTextColor()) > .5;
            colors = RouteColors.resolve(view.getContext(), zorro, dark);
            view.setTag(R.id.i2p_visit_stage, colors);
        }
        view.setTextColor(colors.forTone(tone));
    }

    /**
     * A disabled action wears the skin's shared disabled-action look ({@link crypto.crab.app.purl.ui.DisabledActionStyle}) with its
     * reason stated beside it; enabled restores the original button. Appearance only: the enabled flag and click listener are the
     * original controller's.
     */
    private static void disabledAction(View root, int id, crypto.crab.app.purl.ui.DisabledActionStyle.Kind kind) {
        final View button = root.findViewById(id);
        if (button != null) crypto.crab.app.purl.ui.DisabledActionStyle.apply(button, root.findViewById(R.id.viewer_sep1) != null, kind);
    }

    /**
     * A whole clickable row announces itself as a button; its spoken name is its own text lines. The Network details row also
     * speaks whether the details are expanded or collapsed, read from the shared details view at query time. Appearance only.
     */
    private static void asButton(View root, View row) {
        if (row == null || row instanceof android.widget.Button || row.getTag(R.id.i2p_visit_start_reason) != null) return;
        row.setTag(R.id.i2p_visit_start_reason, Boolean.TRUE);
        final boolean details = row.getId() == R.id.i2p_visit_route_details;
        ViewCompat.setAccessibilityDelegate(row, new AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
                if (details) {
                    final boolean open = detailsOpen(root);
                    info.setStateDescription(host.getContext().getString(open ? R.string.i2p_visit_details_expanded : R.string.i2p_visit_details_collapsed));
                    info.addAction(new AccessibilityNodeInfoCompat.AccessibilityActionCompat(AccessibilityNodeInfoCompat.ACTION_CLICK,
                            host.getContext().getString(open ? R.string.viewer_network_details_hide : R.string.viewer_network_details)));
                }
            }
        });
    }

    /** The names row's hint: the known cached count, or (negative = unknown) the static hint. Never a guessed number. */
    public static void namesCount(View root, int count) {
        if (root.findViewById(R.id.i2p_visit_names_hint) instanceof TextView hint)
            text(root, R.id.i2p_visit_names_hint, hint.getContext().getString(count < 0 ? R.string.i2p_visit_names_hint : R.string.i2p_visit_names_count, count));
    }

    private static boolean detailsOpen(View root) {
        final View details = root.findViewById(R.id.viewer_network_details);
        return details != null && details.getVisibility() == View.VISIBLE;
    }

    /**
     * Draws the Network details row's chevron for the shared details view's current visibility (read only): Zorro's down chevron
     * turns up, Clear's right chevron turns down. Called with every apply, after the row's click, and when the details view is laid
     * out again (it can also be closed from inside its own pane). Appearance only.
     */
    public static void syncDetails(View root) {
        final View row = root.findViewById(R.id.i2p_visit_route_details), chevron = root.findViewById(R.id.i2p_visit_details_chevron);
        if (row == null || chevron == null) return;
        final boolean open = detailsOpen(root), zorro = root.findViewById(R.id.viewer_sep1) != null;
        final boolean rtl = root.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        chevron.setRotation(!open ? 0f : zorro ? 180f : rtl ? -90f : 90f);
        if (chevron.getTag(R.id.i2p_visit_details_chevron) == null) {
            chevron.setTag(R.id.i2p_visit_details_chevron, Boolean.TRUE);
            // Opening or closing the shared details view re-lays the screen out (also when it is closed from inside its own pane).
            root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                final boolean now = detailsOpen(root);
                final float turned = !now ? 0f : zorro ? 180f : rtl ? -90f : 90f;
                if (chevron.getRotation() != turned) chevron.setRotation(turned);
            });
        }
    }

    /**
     * The status strings begin with a decorative symbol (◇ ◌ ● ✓) that some fonts draw as tofu; the stage word beside it already
     * states the state, so the panel's own line drops only that leading symbol. Other surfaces keep the complete string.
     */
    static String plain(String stage) {
        if (stage.length() > 2 && stage.charAt(1) == ' ' && !Character.isLetterOrDigit(stage.charAt(0))) return stage.substring(2);
        return stage;
    }

    private static void text(View root, int id, String value) {
        if (root.findViewById(id) instanceof TextView view && !view.getText().toString().equals(value)) view.setText(value);
    }
    private static void visible(View root, int id, boolean visible) {
        final View view = root.findViewById(id);
        if (view != null) view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
    private static void enable(View root, int id, boolean enabled, boolean visible) {
        final View view = root.findViewById(id);
        if (view == null) return;
        view.setEnabled(enabled);
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
