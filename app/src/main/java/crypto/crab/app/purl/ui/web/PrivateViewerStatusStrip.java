package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.text.Layout;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.constraintlayout.helper.widget.Flow;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pVisitPresentation;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Presents the existing Direct, Tor and I2P observations as one scrollable row. */
final class PrivateViewerStatusStrip extends RecyclerView.Adapter<PrivateViewerStatusStrip.StatusHolder> {
    private record Status(int id, String label, String spoken, boolean dot, boolean filled, int color, int action) { }

    private final View root;
    private final RecyclerView recycler;
    private final ViewerStatusScrollControls scrollControls;
    private final TextView sizingLabel;
    private ConstraintLayout compactBand;
    private TextView[] compactLabels;
    private boolean compact, pageControls, direct;
    private boolean hiddenForProviderFailure;
    private final TextView routeReason, pageReason;
    private final boolean zorro, i2p;
    private final int ink, inset;
    private final I2pVisitPresentation.RouteColors i2pMarkers;
    private final Runnable center = this::centerOnLayout;
    private Consumer<View> routeAction;
    private Consumer<View> scriptsAction;
    private int routeActionLabel = R.string.viewer_network_details;
    private int scriptsActionLabel;
    private Status route, page, scripts, requests;
    private boolean includeRequests;
    private List<Status> displayed = List.of();
    private List<Status> directChecks = List.of();

    static PrivateViewerStatusStrip find(View root) {
        final View view = root.findViewById(R.id.private_viewer_status_strip);
        return view == null ? null : (PrivateViewerStatusStrip) view.getTag(R.id.private_viewer_status_strip);
    }

    PrivateViewerStatusStrip(View root, boolean zorro, boolean i2p) {
        this.root = root;
        this.zorro = zorro;
        this.i2p = i2p;
        ink = color(R.color.b_on_bg, R.color.e_on_header_band);
        // Zorro's header remains dark in both modes. Keep these dots with the header ink.
        i2pMarkers = i2p ? I2pVisitPresentation.RouteColors.resolve(root.getContext(), zorro,
                zorro || androidx.core.graphics.ColorUtils.calculateLuminance(ink) > .5) : null;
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

        sizingLabel = new TextView(root.getContext());
        NymViewerStatusStrip.styleLabel(sizingLabel, ink);
        scrollControls = new ViewerStatusScrollControls(recycler, recycler, zorro, ink);
        header.addView(scrollControls.view(), 1, new LinearLayout.LayoutParams(-1, -2));
        scrollControls.view().addOnLayoutChangeListener((v, l, t, r, b, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (r - l != oldRight - oldLeft) v.post(this::publish);
        });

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

    private RecyclerView.ItemDecoration offlineEdges;

    private android.graphics.drawable.Drawable originalThumb;
    private int offlineFailure, offlineWarning;

    /** Keep the full label, measurements, focus and scroll distances. An incomplete
     * fact such as "DNS leak: No" must never masquerade as the complete verdict. */
    void showOfflineEdges(Context palette) {
        if (offlineEdges != null) {
            recycler.removeItemDecoration(offlineEdges);
            recycler.setHorizontalScrollbarThumbDrawable(originalThumb);
            offlineEdges = null;
        }
        if (palette != null) {
            // Parchment also has a dark masthead, independent of the page palette.
            final var markers = I2pVisitPresentation.RouteColors.resolve(palette, zorro,
                    zorro || androidx.core.graphics.ColorUtils.calculateLuminance(ink) > .5);
            offlineFailure = markers.off();
            offlineWarning = markers.pending();
            originalThumb = recycler.getHorizontalScrollbarThumbDrawable();
            final var thumb = new android.graphics.drawable.GradientDrawable();
            thumb.setSize(dp(4), dp(4));
            thumb.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(ink, 170));
            recycler.setHorizontalScrollbarThumbDrawable(thumb);
            offlineEdges = new WholeStatusEdges(palette.getColor(zorro ? R.color.e_header_band : R.color.b_surface_low));
            recycler.addItemDecoration(offlineEdges);
        }
        notifyItemRangeChanged(0, getItemCount());
    }

    private final class WholeStatusEdges extends RecyclerView.ItemDecoration {
        private final Paint mask = new Paint();
        private final Paint continuation = new Paint(Paint.ANTI_ALIAS_FLAG);

        WholeStatusEdges(int background) {
            mask.setColor(background);
            continuation.setColor(ink);
            continuation.setTextSize(dp(16));
        }

        @Override public void onDrawOver(Canvas canvas, RecyclerView list, RecyclerView.State state) {
            final int left = list.canScrollHorizontally(-1) ? scrollControls.targetWidth() : list.getPaddingLeft();
            final int right = list.getWidth() - (list.canScrollHorizontally(1)
                    ? scrollControls.targetWidth() : list.getPaddingRight());
            boolean whole = false;
            for (int i = 0; i < list.getChildCount(); i++) {
                final View child = list.getChildAt(i);
                if (child.getLeft() >= left && child.getRight() <= right) whole = true;
            }
            for (int i = 0; i < list.getChildCount(); i++) {
                final View child = list.getChildAt(i);
                final int start = Math.max(left, child.getLeft()), end = Math.min(right, child.getRight());
                if (end <= start || start == child.getLeft() && end == child.getRight()) continue;
                if (whole && !child.isClickable() && !child.isFocused() && child.getWidth() <= right - left) {
                    canvas.drawRect(start, child.getTop(), end, child.getBottom(), mask);
                } else {
                    // A long translation or arbitrary drag can leave no whole item.
                    // Preserve readable overlap and explicitly mark every cut edge.
                    if (child.getLeft() < left) mark(canvas, child, start, end, false);
                    if (child.getRight() > right) mark(canvas, child, start, end, true);
                }
            }
        }

        private void mark(Canvas canvas, View child, int start, int end, boolean trailing) {
            final float width = continuation.measureText("…") + dp(6);
            float from = trailing ? Math.max(start, end - width) : start;
            if (trailing && child instanceof TextView text && text.getLayout() != null
                    && (child.getId() == R.id.viewer_strip_dns || child.getId() == R.id.viewer_strip_webrtc)) {
                // In an oversized fact, omit a cut word before the continuation mark.
                // A prefix of “Not tested” must not appear to be a negative result.
                final var line = text.getLayout();
                final float origin = child.getLeft() + text.getCompoundPaddingLeft();
                int offset = line.getOffsetForHorizontal(0, from - origin);
                while (offset > 0 && !Character.isWhitespace(text.getText().charAt(offset - 1))) offset--;
                final float boundary = origin + line.getPrimaryHorizontal(offset);
                if (boundary > start && boundary < from) from = boundary;
            }
            final float to = trailing ? end : Math.min(end, start + width);
            canvas.drawRect(from, child.getTop(), to, child.getBottom(), mask);
            if (to - from >= width - 1) canvas.drawText("…", from + dp(3),
                    (child.getTop() + child.getBottom() - continuation.ascent() - continuation.descent()) / 2, continuation);
        }
    }

    void setDirect(boolean direct) {
        this.direct = direct;
        publish();
    }

    void showDirectChecks(String vpn) {
        directChecks = List.of(check(R.id.viewer_strip_vpn, vpn),
                check(R.id.viewer_strip_dns, text(R.string.viewer_dns_not_tested)),
                check(R.id.viewer_strip_webrtc, text(R.string.viewer_webrtc_not_tested)));
        publish();
    }

    private Status check(int id, String text) {
        return new Status(id, text, text, false, false, ink, 0);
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
            case READY -> i2p ? i2pMarkers.ready() : color(R.color.b_ok, R.color.e_route_ready);
            case BLOCKED, OFF -> i2p ? i2pMarkers.off() : color(R.color.b_error, R.color.e_route_blocked);
            case CONNECTING, PREPARING, RETIRING, RECOVERY_BLOCKED ->
                    i2p ? i2pMarkers.pending() : color(R.color.b_warn, R.color.e_route_pending);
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

    void hideForProviderFailure() {
        if (hiddenForProviderFailure) return;
        hiddenForProviderFailure = true;
        scrollControls.setVisible(false);
        ViewerPresentation.setVisible(compactBand, false);
    }

    /** Direct keeps its status row when Inspect opens. */
    void setCompact(boolean active, boolean pageControls) {
        if (hiddenForProviderFailure) return;
        final boolean wrap = active && !direct;
        if (compact == wrap && this.pageControls == pageControls) return;
        compact = wrap;
        this.pageControls = pageControls;
        if (wrap && compactBand == null) {
            final LinearLayout header = (LinearLayout) scrollControls.view().getParent();
            compactBand = new ConstraintLayout(root.getContext());
            compactBand.setPaddingRelative(dp(12), 0, dp(12), dp(4));
            final Flow flow = new Flow(root.getContext());
            flow.setId(View.generateViewId());
            flow.setWrapMode(Flow.WRAP_CHAIN);
            flow.setHorizontalStyle(ConstraintLayout.LayoutParams.CHAIN_PACKED);
            flow.setHorizontalBias(0f);
            flow.setHorizontalGap(dp(root.getResources().getConfiguration().fontScale >= 1.5f ? 16 : 8));
            final var width = new ConstraintLayout.LayoutParams(0, -2);
            width.startToStart = width.endToEnd = width.topToTop = width.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID;
            compactBand.addView(flow, width);
            int[] ids = {R.id.private_viewer_route_status, R.id.private_viewer_scripts_status,
                    R.id.private_viewer_page_status, R.id.private_viewer_requests};
            compactLabels = new TextView[ids.length];
            for (int i = 0; i < ids.length; i++) {
                final TextView label = new TextView(root.getContext());
                NymViewerStatusStrip.styleLabel(label, ink);
                label.setSingleLine(false);
                label.setTextSize(12);
                label.setTypeface(android.graphics.Typeface.DEFAULT);
                label.setId(ids[i]);
                compactLabels[i] = label;
                compactBand.addView(label, new ConstraintLayout.LayoutParams(-2, -2));
            }
            flow.setReferencedIds(ids);
            header.addView(compactBand, header.indexOfChild(scrollControls.view()));
        }
        scrollControls.setVisible(!wrap);
        ViewerPresentation.setVisible(compactBand, wrap);
        if (wrap) renderCompact();
        publish();
    }

    private void renderCompact() {
        if (route == null || page == null || scripts == null || requests == null) return;
        final Status shortScripts = new Status(scripts.id(),
                text(scripts.filled() ? R.string.debugger_js_on : R.string.debugger_js_off),
                scripts.spoken(), scripts.dot(), scripts.filled(), scripts.color(),
                pageControls ? R.string.debugger_page_controls : scripts.action());
        final Status[] items = {route, shortScripts, page, requests};
        for (int i = 0; i < items.length; i++) {
            final TextView label = compactLabels[i];
            ViewerPresentation.setVisible(label, i != 3 || includeRequests);
            bindLabel(label, items[i], true);
            label.setMinimumWidth(items[i].action() == 0 ? 0 : dp(48));
            label.setMinimumHeight(items[i].action() == 0 ? dp(28) : dp(48));
        }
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
        final Status scriptItem = pageControls
                ? withAction(scripts, R.string.debugger_page_controls) : scripts;
        final var next = new ArrayList<>(List.of(route, page, scriptItem));
        if (includeRequests) next.add(requests);
        if (direct) next.addAll(directChecks);
        prioritizeDirectPageControls(next);
        final List<Status> previous = displayed;
        if (previous.equals(next)) return;
        displayed = next;
        if (compact) renderCompact();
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
        }, direct).dispatchUpdatesTo(this);
    }

    private void prioritizeDirectPageControls(List<Status> items) {
        final int width = scrollControls.view().getWidth();
        if (direct && pageControls && width > 0 && rowWidth(items) > width
                && rowWidth(items.subList(0, 3)) > width - scrollControls.targetWidth()) {
            // Keep the actionable Page controls ahead of the passive page status when it would be clipped.
            final Status pageStatus = items.remove(1);
            items.add(2, pageStatus);
        }
    }

    private int rowWidth(List<Status> items) {
        int width = 2 * inset + Math.max(0, items.size() - 1) * dp(12);
        for (Status item : items) {
            bindLabel(sizingLabel, item, false);
            width += itemWidth(sizingLabel, item);
        }
        return width;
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
        scrollControls.refresh();
    }

    @Override public StatusHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        final TextView label = new TextView(parent.getContext());
        NymViewerStatusStrip.styleLabel(label, ink);
        return new StatusHolder(label);
    }

    @Override public void onBindViewHolder(StatusHolder holder, int position) {
        final Status item = displayed.get(position);
        final TextView label = (TextView) holder.itemView;
        bindLabel(label, item, false);
        label.setMinimumHeight(hasAction(displayed) ? dp(48) : 0);
        final var params = new RecyclerView.LayoutParams(itemWidth(label, item), -2);
        if (position > 0) params.setMarginStart(dp(12));
        label.setLayoutParams(params);
    }

    private int itemWidth(TextView label, Status item) {
        int width = (int) Math.ceil(Layout.getDesiredWidth(label.getText(), label.getPaint()));
        if (item.id() == R.id.viewer_strip_vpn || item.id() == R.id.viewer_strip_dns
                || item.id() == R.id.viewer_strip_webrtc) {
            // Reserve the trailing antialias pixel when the final glyph outgrows its advance.
            final Rect ink = new Rect();
            label.getPaint().getTextBounds(item.label(), 0, item.label().length(), ink);
            width = Math.max(width, ink.right + 1);
        }
        for (final var drawable : label.getCompoundDrawablesRelative())
            if (drawable != null) width += drawable.getBounds().width() + label.getCompoundDrawablePadding();
        return item.action() == R.string.debugger_page_controls || direct && item.action() != 0
                ? Math.max(width, dp(48)) : width;
    }

    private void offlineGlyph(TextView label, int drawable, int color) {
        final var glyph = root.getContext().getDrawable(drawable).mutate();
        glyph.setColorFilter(new android.graphics.BlendModeColorFilter(color, android.graphics.BlendMode.SRC_IN));
        glyph.setBounds(0, 0, dp(16), dp(16));
        label.setCompoundDrawablePadding(dp(5));
        label.setCompoundDrawablesRelative(glyph, null, null, null);
    }

    private void bindLabel(TextView label, Status item, boolean wrapped) {
        label.setId(item.id());
        if (!item.label().contentEquals(label.getText())) label.setText(item.label());
        if (!item.spoken().equals(label.getContentDescription())) label.setContentDescription(item.spoken());
        label.setAccessibilityLiveRegion(item.dot() || item.id() == R.id.viewer_strip_vpn
                ? View.ACCESSIBILITY_LIVE_REGION_POLITE : View.ACCESSIBILITY_LIVE_REGION_NONE);
        if (offlineEdges != null && item.id() == R.id.private_viewer_route_status)
            offlineGlyph(label, zorro ? R.drawable.e_ic_globe : R.drawable.b_ic_globe_s, ink);
        else if (offlineEdges != null && item.id() == R.id.private_viewer_page_status)
            offlineGlyph(label, zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_error_s, offlineFailure);
        else if (offlineEdges != null && item.id() == R.id.private_viewer_scripts_status && item.filled())
            NymViewerStatusStrip.statusDot(label, true, offlineWarning);
        else if (item.dot()) NymViewerStatusStrip.statusDot(label, item.filled(), item.color());
        else label.setCompoundDrawablesRelative(null, null, null, null);
        if ((wrapped || direct || item.action() == R.string.debugger_page_controls) && item.action() != 0) {
            final var icon = root.getContext().getDrawable(zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_chevron_right_s).mutate();
            // TextView clears compound tint when installing the pair. Tint only the
            // chevron with a filter so the route dot keeps its independent severity.
            icon.setColorFilter(new android.graphics.BlendModeColorFilter(ink, android.graphics.BlendMode.SRC_IN));
            icon.setBounds(0, 0, dp(16), dp(16));
            label.setCompoundDrawablesRelative(label.getCompoundDrawablesRelative()[0], null, icon, null);
        }
        label.setOnClickListener(item.action() == 0 ? null : clicked -> {
            final boolean onRoute = item.id() == R.id.private_viewer_route_status;
            if (item.id() == R.id.private_viewer_scripts_status) {
                final var workspace = InspectorWorkspace.find(root);
                // The current viewer state owns this choice even during a queued strip rebind.
                if (workspace != null && workspace.offersPageControls()) {
                    workspace.showPageControls(clicked);
                    return;
                }
            }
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
