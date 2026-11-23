package crypto.crab.app.purl.ui.web;

import static crypto.crab.app.purl.R.id;
import static crypto.crab.app.purl.R.layout;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;

public class WebConsoleRecycleAdapter extends RecyclerView.Adapter<WebConsoleRecycleAdapter.ConsoleLogViewHolder> {
    private List<WebConsoleItem> items;
    private final boolean showPhase, preview;
    private ConsoleFindIndex.Result matches = ConsoleFindIndex.Result.EMPTY;
    private int selected = -1;

    public WebConsoleRecycleAdapter(final List<WebConsoleItem> items) {
        this(items, false);
    }

    WebConsoleRecycleAdapter(List<WebConsoleItem> items, boolean showPhase) {
        this(items, showPhase, false);
    }

    WebConsoleRecycleAdapter(List<WebConsoleItem> items, boolean showPhase, boolean preview) {
        this.items = items;
        this.showPhase = showPhase;
        this.preview = preview;
    }

    List<WebConsoleItem> displayedRows() { return items; }

    void showRows(List<WebConsoleItem> rows) {
        items = rows;
        showMatches(ConsoleFindIndex.Result.EMPTY, -1);
    }

    void showMatches(ConsoleFindIndex.Result matches, int selected) {
        this.matches = matches;
        this.selected = selected;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ConsoleLogViewHolder onCreateViewHolder(final ViewGroup parent, final int viewType) {
        // create a new view
        final var view = LayoutInflater.from(parent.getContext())
                .inflate(AppearanceActivity.skinLayout(parent.getContext(), layout.webview_console_item), parent, false);
        final TextView phase = showPhase ? new TextView(parent.getContext()) : null;
        if (phase != null) {
            final boolean zorro = AppearanceActivity.isZorro(parent.getContext());
            phase.setTextAppearance(zorro ? R.style.E_Purl_Text_Label : R.style.B_Text_Label);
            phase.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            final float density = phase.getResources().getDisplayMetrics().density;
            final int inset = zorro ? 0 : Math.round(density * 8);
            final int vertical = zorro ? 0 : Math.round(density * 2);
            phase.setPaddingRelative(inset, vertical, inset, vertical);
            phase.setCompoundDrawablePadding(Math.round(density * 6));
            final var params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = Math.round(density * 3);
            ((LinearLayout) view).addView(phase, 0, params);
        }
        final var holder = new ConsoleLogViewHolder(view, phase);
        if (preview) {
            holder.timestamp.setVisibility(View.GONE);
            holder.message.setSingleLine(true);
            holder.message.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        return holder;
    }


    @Override
    public void onBindViewHolder(@NonNull final ConsoleLogViewHolder holder, final int position) {
        final WebConsoleItem consoleItem = items.get(position);

        holder.timestamp.setText(consoleItem.timestamp);
        final int lineEnd = preview ? consoleItem.message.indexOf('\n') : -1;
        holder.message.setText(lineEnd < 0 ? consoleItem.message : consoleItem.message.substring(0, lineEnd));
        if (holder.phase != null) {
            final var row = matches.byRow().get(position);
            final boolean phaseMatch = row != null && row.get(0).start() < 0;
            holder.phase.setVisibility(consoleItem.phase == null ? View.GONE : View.VISIBLE);
            if (consoleItem.phase != null) {
                stylePhaseLabel(holder.phase, phaseMatch, phaseMatch && row.get(0).position() == selected);
                holder.phase.setText(consoleItem.phase == WebConsoleItem.Phase.BEFORE_SEND
                        ? R.string.nym_viewer_phase_before_send : R.string.nym_viewer_phase_response);
            }
            if (row != null && !phaseMatch) bindFindHighlights(holder, consoleItem.message, row);
        }
        // The template draws dividers between rows only; the last row has none (presentation only, rebound on every list change).
        if (holder.divider != null) holder.divider.setVisibility(position == items.size() - 1 ? View.GONE : View.VISIBLE);
    }

    private void stylePhaseLabel(TextView phase, boolean match, boolean current) {
        final var context = phase.getContext();
        final boolean zorro = AppearanceActivity.isZorro(context);
        final float density = phase.getResources().getDisplayMetrics().density;
        phase.setSelected(current);
        if (zorro) {
            final int ink = context.getColor(R.color.nym_console_zorro_phase_ink);
            phase.setTextColor(ink);
            phase.setCompoundDrawablesRelative(match ? phaseMarker(density, ink, current) : null, null, null, null);
            return;
        }
        final var badge = new GradientDrawable();
        badge.setCornerRadius(density * 12);
        final int fill = current ? R.color.b_primary_container : match ? R.color.b_primary_soft : R.color.b_surface_low;
        badge.setColor(context.getColor(fill));
        phase.setTextColor(context.getColor(R.color.b_on_bg));
        badge.setStroke(Math.round(density * (current ? 2 : 1)), context.getColor(match ? R.color.b_primary : R.color.b_outline));
        phase.setBackground(badge);
    }

    private static GradientDrawable phaseMarker(float density, int ink, boolean current) {
        final var marker = new GradientDrawable();
        marker.setShape(GradientDrawable.OVAL);
        marker.setColor(current ? ink : Color.TRANSPARENT);
        marker.setStroke(Math.round(density), ink);
        final int size = Math.round(density * 9);
        marker.setBounds(0, 0, size, size);
        return marker;
    }

    private void bindFindHighlights(ConsoleLogViewHolder holder, String message, List<ConsoleFindIndex.Hit> row) {
        final var context = holder.message.getContext();
        final boolean zorro = AppearanceActivity.isZorro(context);
        final int emphasis = context.getColor(zorro ? R.color.nym_console_zorro_match_face : R.color.nym_console_clear_match_face);
        final int ink = context.getColor(zorro ? R.color.e_ink : R.color.b_on_bg);
        final var highlighted = new android.text.SpannableString(message);
        for (final var hit : row) {
            if (hit.end() > message.length()) continue;
            final int flags = android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
            highlighted.setSpan(new android.text.style.BackgroundColorSpan(emphasis), hit.start(), hit.end(), flags);
            highlighted.setSpan(new android.text.style.ForegroundColorSpan(ink), hit.start(), hit.end(), flags);
            highlighted.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), hit.start(), hit.end(), flags);
            if (hit.position() == selected)
                highlighted.setSpan(new android.text.style.UnderlineSpan(), hit.start(), hit.end(), flags);
        }
        holder.message.setText(highlighted);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class ConsoleLogViewHolder extends RecyclerView.ViewHolder {

        public final TextView timestamp;
        public final TextView message;
        public final android.view.View divider;
        final TextView phase;

        ConsoleLogViewHolder(@NonNull View itemView, TextView phase) {
            super(itemView);
            this.timestamp = itemView.findViewById(id.timestamp);
            this.message = itemView.findViewById(id.message);
            this.divider = itemView.findViewById(id.console_divider);
            this.phase = phase;

        }
    }

}
