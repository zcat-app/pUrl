package crypto.crab.app.purl.ui.web;

import static crypto.crab.app.purl.R.id;
import static crypto.crab.app.purl.R.layout;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class WebConsoleRecycleAdapter extends RecyclerView.Adapter<WebConsoleRecycleAdapter.ConsoleLogViewHolder> {
    private final List<WebConsoleItem> items;

    public WebConsoleRecycleAdapter(final List<WebConsoleItem> items) {
        this.items  = items;
    }

    @NonNull
    @Override
    public ConsoleLogViewHolder onCreateViewHolder(final ViewGroup parent, final int viewType) {
        // create a new view
        final var view = LayoutInflater.from(parent.getContext())
                .inflate(crypto.crab.app.purl.ui.AppearanceActivity.skinLayout(parent.getContext(), layout.webview_console_item), parent, false);
        return new ConsoleLogViewHolder(view);
    }


    @Override
    public void onBindViewHolder(@NonNull final ConsoleLogViewHolder holder, final int position) {
        final int adapterPosition = holder.getAdapterPosition();
        final WebConsoleItem consoleItem = items.get(adapterPosition);

        holder.timestamp.setText(consoleItem.timestamp);
        holder.message.setText(consoleItem.message);
        // The template draws dividers between rows only; the last row has none (presentation only, rebound on every list change).
        if (holder.divider != null) holder.divider.setVisibility(adapterPosition == items.size() - 1 ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class ConsoleLogViewHolder extends RecyclerView.ViewHolder {

        public final TextView timestamp;
        public final TextView message;
        public final android.view.View divider;

        public ConsoleLogViewHolder(@NonNull final View itemView) {
            super(itemView);
            this.timestamp = itemView.findViewById(id.timestamp);
            this.message = itemView.findViewById(id.message);
            this.divider = itemView.findViewById(id.console_divider);

        }
    }

}
