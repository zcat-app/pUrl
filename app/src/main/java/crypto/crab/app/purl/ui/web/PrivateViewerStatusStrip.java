package crypto.crab.app.purl.ui.web;

import android.text.Layout;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import crypto.crab.app.purl.R;
import java.util.List;
import java.util.function.Consumer;

/** Presents the existing Tor and I2P observations as one scrollable row. */
final class PrivateViewerStatusStrip extends RecyclerView.Adapter<PrivateViewerStatusStrip.StatusHolder> {
    private record Status(int id, String label, String spoken, boolean dot, boolean filled, int color, int action) { }

    private final View root;
    private final RecyclerView recycler;
    private final TextView routeReason, pageReason;
    private final boolean zorro, i2p;
    private final int ink, inset;
    private final Runnable center = this::centerOnLayout;
    private Consumer<View> routeAction;
    private Consumer<View> scriptsAction;
    private int routeActionLabel = R.string.viewer_network_details;
    private int scriptsActionLabel;
    private Status route, page, scripts, requests;
    private boolean includeRequests;
    private List<Status> displayed = List.of();

    static PrivateViewerStatusStrip find(View root) {
        final View view = root.findViewById(R.id.private_viewer_status_strip);
        return view == null ? null : (PrivateViewerStatusStrip) view.getTag(R.id.private_viewer_status_strip);
    }

    PrivateViewerStatusStrip(View root, boolean zorro, boolean i2p) {
        this.root = root;
        this.zorro = zorro;
        this.i2p = i2p;
        ink = color(R.color.b_on_bg, R.color.e_on_header_band);
        inset = dp(8);
        includeRequests = !i2p;

        // These views still carry the full observations for Details, Forms, and the shared viewer code.
        final View oldBand = (View) root.findViewById(R.id.viewer_status_flow).getParent();
        oldBand.setVisibility(View.GONE);
        ((View) oldBand.getParent()).setPadding(0, 0, 0, 0);

        final LinearLayout header = root.findViewById(R.id.viewer_top);
        recycler = (RecyclerView) LayoutInflater.from(root.getContext())
                .inflate(R.layout.private_viewer_status_strip, header, false);
        recycler.setTag(R.id.private_viewer_status_strip, this);
        recycler.setLayoutManager(new LinearLayoutManager(root.getContext(), RecyclerView.HORIZONTAL, false) {
            @Override public void onLayoutCompleted(RecyclerView.State state) {
                super.onLayoutCompleted(state);
                recycler.removeCallbacks(center);
                recycler.post(center);
            }
        });
        recycler.setItemAnimator(null);
        setHasStableIds(true);
        recycler.setAdapter(this);
        header.addView(recycler, 1);

        final var notices = (ViewGroup) root.findViewById(R.id.viewer_notices);
        final var content = (LinearLayout) notices.getChildAt(0);
        routeReason = root.findViewById(R.id.viewer_route_reason);
        ((ViewGroup) routeReason.getParent()).removeView(routeReason);
        addReason(content, routeReason, 0);
        pageReason = new TextView(root.getContext());
        pageReason.setTextAppearance(zorro ? R.style.E_Purl_Text_Small : R.style.B_Text_Secondary);
        addReason(content, pageReason, 1);

        showRequests(0);
    }

    private void addReason(LinearLayout content, TextView reason, int index) {
        reason.setTextColor(color(R.color.b_on_bg, R.color.e_ink));
        reason.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        reason.setVisibility(View.GONE);
        final var params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(6);
        content.addView(reason, index, params);
    }

    void bindRouteAction(Consumer<View> action) {
        routeAction = action;
        showRouteActionLabel(routeActionLabel);
    }

    void showRouteActionLabel(int label) {
        routeActionLabel = label;
        if (route != null) {
            route = withAction(route, routeAction == null ? 0 : label);
            publish();
        }
    }

    void bindScriptsAction(Consumer<View> action, int label) {
        scriptsAction = action;
        scriptsActionLabel = action == null ? 0 : label;
        if (scripts != null) {
            scripts = withAction(scripts, scriptsActionLabel);
            publish();
        }
    }

    void showRouteAndScripts(String routeText, ViewerNetworkDisplay.Stage stage, String scriptsText, boolean scriptsOn) {
        final String full = ViewerPresentation.plain(routeText);
        final int breakAt = full.indexOf('\n');
        final String firstLine = breakAt < 0 ? full : full.substring(0, breakAt);
        final String label = i2p ? switch (stage) {
            case CONNECTING -> text(R.string.i2p_connection_compact_connecting);
            case READY -> text(R.string.i2p_connection_compact_ready);
            default -> firstLine;
        } : firstLine;
        final int marker = switch (stage) {
            case READY -> color(R.color.b_ok, R.color.e_route_ready);
            case BLOCKED, OFF -> color(R.color.b_error, R.color.e_route_blocked);
            case CONNECTING, PREPARING, RETIRING, RECOVERY_BLOCKED -> color(R.color.b_warn, R.color.e_route_pending);
            default -> ink;
        };
        route = new Status(R.id.private_viewer_route_status, label, full, true,
                stage != ViewerNetworkDisplay.Stage.NOT_STARTED, marker,
                routeAction == null ? 0 : routeActionLabel);
        scripts = new Status(R.id.private_viewer_scripts_status, scriptsText, scriptsText, true, scriptsOn,
                scriptsOn ? color(R.color.b_warn, R.color.e_route_pending) : ink,
                scriptsActionLabel);
        // I2P already exposes its specific refusals beside the connection controls.
        if (!i2p) setReason(routeReason, breakAt < 0 ? "" : full.substring(breakAt + 1));
        publish();
    }

    void showPage(String full, ViewerPageState.Outcome outcome) {
        final int caption = switch (outcome) {
            case NOT_LOADED -> R.string.nym_viewer_page_not_loaded;
            case LOADING -> R.string.nym_viewer_page_loading;
            case LOADED -> R.string.nym_viewer_page_loaded;
            case FAILED -> R.string.nym_viewer_page_failed;
        };
        final int marker = switch (outcome) {
            case NOT_LOADED -> ink;
            case LOADING -> color(R.color.b_warn, R.color.e_route_pending);
            case LOADED -> color(R.color.b_ok, R.color.e_route_ready);
            case FAILED -> color(R.color.b_error, R.color.e_route_blocked);
        };
        page = new Status(R.id.private_viewer_page_status, text(caption), full, true,
                outcome != ViewerPageState.Outcome.NOT_LOADED, marker, 0);
        if (i2p) includeRequests = outcome != ViewerPageState.Outcome.NOT_LOADED;
        final int breakAt = full.indexOf('\n');
        setReason(pageReason, breakAt < 0 ? "" : full.substring(breakAt + 1));
        publish();
    }

    void showRequests(int count) {
        final String label = root.getResources().getString(R.string.nym_viewer_requests, count);
        requests = new Status(R.id.private_viewer_requests, label, label, false, false, ink, 0);
        publish();
    }

    private static void setReason(TextView view, String detail) {
        if (!detail.contentEquals(view.getText())) view.setText(detail);
        view.setVisibility(detail.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private static Status withAction(Status value, int action) {
        return new Status(value.id(), value.label(), value.spoken(), value.dot(), value.filled(), value.color(), action);
    }

    private void publish() {
        if (route == null || page == null || scripts == null || requests == null) return;
        final List<Status> next = includeRequests ? List.of(route, page, scripts, requests) : List.of(route, page, scripts);
        final List<Status> previous = displayed;
        if (previous.equals(next)) return;
        displayed = next;
        final boolean heightChanged = hasAction(previous) != hasAction(next);
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return previous.size(); }
            @Override public int getNewListSize() { return next.size(); }
            @Override public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return previous.get(oldPosition).id() == next.get(newPosition).id();
            }
            @Override public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return !heightChanged && previous.get(oldPosition).equals(next.get(newPosition));
            }
        }, false).dispatchUpdatesTo(this);
    }

    private static boolean hasAction(List<Status> items) {
        return items.stream().anyMatch(status -> status.action() != 0);
    }

    private void centerOnLayout() {
        final var first = recycler.findViewHolderForAdapterPosition(0);
        final var last = recycler.findViewHolderForAdapterPosition(getItemCount() - 1);
        int extra = 0;
        if (first != null && last != null) {
            final int right = Math.max(first.itemView.getRight(), last.itemView.getRight());
            final int left = Math.min(first.itemView.getLeft(), last.itemView.getLeft());
            extra = Math.max(0, (recycler.getWidth() - right + left - 2 * inset) / 2);
        }
        final int padding = inset + extra;
        if (recycler.getPaddingStart() != padding)
            recycler.setPaddingRelative(padding, 0, padding, dp(6));
    }

    @Override public StatusHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        final TextView label = new TextView(parent.getContext());
        NymViewerStatusStrip.styleLabel(label, ink);
        return new StatusHolder(label);
    }

    @Override public void onBindViewHolder(StatusHolder holder, int position) {
        final Status item = displayed.get(position);
        final TextView label = (TextView) holder.itemView;
        label.setId(item.id());
        if (!item.label().contentEquals(label.getText())) label.setText(item.label());
        if (!item.spoken().equals(label.getContentDescription())) label.setContentDescription(item.spoken());
        label.setAccessibilityLiveRegion(item.dot() ? View.ACCESSIBILITY_LIVE_REGION_POLITE : View.ACCESSIBILITY_LIVE_REGION_NONE);
        label.setMinimumHeight(hasAction(displayed) ? dp(48) : 0);
        if (item.dot()) NymViewerStatusStrip.statusDot(label, item.filled(), item.color());
        else label.setCompoundDrawablesRelative(null, null, null, null);
        // A status item keeps its full intrinsic width, including the marker.
        final int dotWidth = item.dot() ? label.getCompoundDrawablesRelative()[0].getIntrinsicWidth()
                + label.getCompoundDrawablePadding() : 0;
        final int width = (int) Math.ceil(Layout.getDesiredWidth(label.getText(), label.getPaint())) + dotWidth;
        final var params = new RecyclerView.LayoutParams(width, -2);
        if (position > 0) params.setMarginStart(dp(12));
        label.setLayoutParams(params);
        label.setOnClickListener(item.action() == 0 ? null : clicked -> {
            final boolean onRoute = item.id() == R.id.private_viewer_route_status;
            final Status current = onRoute ? route : scripts;
            if (current == null || current.action() != item.action()) return;
            final Consumer<View> action = onRoute ? routeAction : scriptsAction;
            if (action != null) action.accept(clicked);
        });
        label.setClickable(item.action() != 0);
        label.setFocusable(item.action() != 0);
        ViewCompat.replaceAccessibilityAction(label, AccessibilityActionCompat.ACTION_CLICK,
                item.action() == 0 ? null : text(item.action()), null);
    }

    @Override public long getItemId(int position) { return displayed.get(position).id(); }
    @Override public int getItemCount() { return displayed.size(); }

    static final class StatusHolder extends RecyclerView.ViewHolder {
        StatusHolder(TextView label) { super(label); }
    }

    private String text(int id) { return root.getResources().getString(id); }
    private int color(int clear, int comic) { return root.getContext().getColor(zorro ? comic : clear); }
    private int dp(int value) { return Math.round(value * root.getResources().getDisplayMetrics().density); }
}
