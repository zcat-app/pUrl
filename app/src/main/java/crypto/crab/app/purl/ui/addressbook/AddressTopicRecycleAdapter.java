package crypto.crab.app.purl.ui.addressbook;

import static crypto.crab.app.purl.R.*;
import static crypto.crab.app.purl.utils.TextUtils.getTopic;
import static crypto.crab.app.purl.utils.ViewUtils.getColor;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;

public class AddressTopicRecycleAdapter extends RecyclerView.Adapter<AddressTopicRecycleAdapter.AddressViewHolder> {

    private Context context;
    private List<String> items;
    private Set<String> selected;
    private Consumer<String> selectConsumer;


    public AddressTopicRecycleAdapter(Context context, List<String> items, Set<String> selected, Consumer<String> selectConsumer) {
        this.context = context;
        this.items  = items;
        this.selected = selected;
        this.selectConsumer = selectConsumer;
    }

    @Override
    public AddressViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        // create a new view
        View v = LayoutInflater.from(parent.getContext())
                .inflate(crypto.crab.app.purl.ui.AppearanceActivity.skinLayout(parent.getContext(), R.layout.address_book_topic_item), parent, false);
        return new AddressViewHolder(context, v);
    }


    @Override
    public void onBindViewHolder(@NonNull AddressViewHolder holder, int position) {
        final int adapterPosition = holder.getAdapterPosition();
        final String topic = items.get(adapterPosition);

        holder.topic.setText(MetadataEditText.preview(getTopic(context, topic), 60));
        // The Chip owns touch, keyboard and accessibility activation. Its wrapper is spacing only.
        holder.itemView.setOnClickListener(null);
        holder.itemView.setClickable(false);
        holder.itemView.setFocusable(false);
        holder.itemView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        holder.topic.setOnClickListener(v -> {
            if (topic == null) { // process click on all
                if (selected.contains(null)) {
                    selected.clear();
                    style(holder, false);
                }
                else {
                    selected.addAll(items);
                    style(holder, true);
                }
                notifyDataSetChanged();
                selectConsumer.accept(topic);
                return;
            }
            processTopic(holder, topic);
            selectConsumer.accept(topic);
        });

        if (selected.isEmpty() || !selected.contains(topic)) {
            style(holder, false);
        }
        else if (selected.contains(null) || selected.contains(topic)) {
            style(holder, true);
        }

    }

    private void processTopic(final AddressViewHolder holder, final String topic) {
        if (selected.contains(topic)) {
            selected.remove(topic);
            style(holder, false);
            if (selected.contains(null)) {
                selected.remove(null);
                notifyItemRangeChanged(0,1);
            }
        }
        else {
            selected.add(topic);
            style(holder, true);
            if (!selected.contains(null) && selected.size() == items.size()-1) {
                selected.add(null);
                notifyItemRangeChanged(0,1);
            }
        }

    }

    /** The topic is a checkable chip: selection is carried by the checked state (check mark + fill), not colour alone. */
    private static void style(final AddressViewHolder holder, final boolean selected) {
        if (holder.topic instanceof com.google.android.material.chip.Chip chip) {
            chip.setChecked(selected);
            androidx.core.view.ViewCompat.setStateDescription(chip, selected
                    ? chip.getContext().getString(R.string.appearance_selected) : null);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class AddressViewHolder extends RecyclerView.ViewHolder {

        public TextView topic;
        public View itemView;

        public AddressViewHolder(Context context, @NonNull View itemView) {
            super(itemView);
            //setItemBackground(context, itemView);
            this.itemView = itemView;
            this.topic = itemView.findViewById(R.id.topic);

        }
    }

}
