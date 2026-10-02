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
                .inflate(R.layout.address_book_topic_item, parent, false);
        return new AddressViewHolder(context, v);
    }


    @Override
    public void onBindViewHolder(@NonNull AddressViewHolder holder, int position) {
        final int adapterPosition = holder.getAdapterPosition();
        final String topic = items.get(adapterPosition);

        holder.topic.setText(getTopic(context, topic));
        holder.itemView.setOnClickListener(v -> {
            if (topic == null) { // process click on all
                if (selected.contains(null)) {
                    selected.clear();
                    holder.itemView.setBackground(AppCompatResources.getDrawable(context, R.drawable.background_rounded_violet));
                    holder.topic.setTextColor(getColor(context, color.cloud));
                }
                else {
                    selected.addAll(items);
                    holder.itemView.setBackground(AppCompatResources.getDrawable(context, R.drawable.background_rounded_violet_pushed));
                    holder.topic.setTextColor(getColor(context, color.cloud));
                }
                notifyDataSetChanged();
                selectConsumer.accept(topic);
                return;
            }
            processTopic(holder, topic);
            selectConsumer.accept(topic);
        });

        if (selected.isEmpty() || !selected.contains(topic)) {
            holder.itemView.setBackground(AppCompatResources.getDrawable(context, R.drawable.background_rounded_violet));
            holder.topic.setTextColor(getColor(context, color.cloud));
        }
        else if (selected.contains(null) || selected.contains(topic)) {
            holder.itemView.setBackground(AppCompatResources.getDrawable(context, R.drawable.background_rounded_violet_pushed));
            holder.topic.setTextColor(getColor(context, color.cloud));
        }

    }

    private void processTopic(final AddressViewHolder holder, final String topic) {
        if (selected.contains(topic)) {
            selected.remove(topic);
            holder.itemView.setBackground(AppCompatResources.getDrawable(context, R.drawable.background_rounded_violet));
            holder.topic.setTextColor(getColor(context, color.cloud));
            if (selected.contains(null)) {
                selected.remove(null);
                notifyItemRangeChanged(0,1);
            }
        }
        else {
            selected.add(topic);
            holder.itemView.setBackground(AppCompatResources.getDrawable(context, R.drawable.background_rounded_violet_pushed));
            holder.topic.setTextColor(getColor(context, color.cloud));
            if (!selected.contains(null) && selected.size() == items.size()-1) {
                selected.add(null);
                notifyItemRangeChanged(0,1);
            }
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
