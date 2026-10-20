package crypto.crab.app.purl.ui.addressbook;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.EDIT_URL_DETAIL;
import static crypto.crab.app.purl.utils.TextUtils.DD_MM_YY_HH_MM_DATE_FORMAT;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Date;
import java.util.List;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.model.AddressBookException;
import crypto.crab.app.purl.utils.DestinationLabels;

public class AddressRecycleAdapter extends RecyclerView.Adapter<AddressRecycleAdapter.AddressViewHolder> {

    private Context context;
    private List<UrlRecord> items;
    private Dialog deleteDialog;
    private Consumer<Void> refreshTopics;

    public AddressRecycleAdapter(Context context, List<UrlRecord> items, Consumer<Void> refreshTopics) {
        this.context = context;
        this.items  = items;
        this.refreshTopics = refreshTopics;
    }

    @Override
    public AddressViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        // create a new view
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.address_book_item, parent, false);
        return new AddressViewHolder(context, v);
    }

    // Replace the contents of a view (invoked by the layout manager)

    @Override
    public void onBindViewHolder(@NonNull AddressViewHolder holder, int position) {
        final int adapterPosition = holder.getAdapterPosition();
        final UrlRecord urlRecord = items.get(adapterPosition);

        holder.name.setText(urlRecord.name);
        holder.description.setText(urlRecord.description);
        holder.url.setText(urlRecord.url);
        holder.destination.setText(DestinationLabels.destination(context, urlRecord.url));
        holder.topic.setText(urlRecord.topic != null && !urlRecord.topic.isBlank()
                ? urlRecord.topic : context.getString(R.string.no_topic));
        holder.date.setText(DD_MM_YY_HH_MM_DATE_FORMAT.format(new Date(urlRecord.timestamp)));


        holder.delete.setOnClickListener(v -> {
            if (deleteDialog != null) {
                deleteDialog.dismiss();
            }

            deleteDialog = new Dialog(context);
            deleteDialog.setTitle(context.getString(R.string.address_dialog_remove));
            deleteDialog.setContentView(R.layout.address_book_dialog_remove);
            deleteDialog.setCanceledOnTouchOutside(true);

            ((TextView)deleteDialog.findViewById(R.id.address_remove_label)).setText(
                    context.getString(R.string.address_remove_label, items.get(adapterPosition).name)
            );

            deleteDialog.findViewById(R.id.address_remove_yes).setOnClickListener(v1 -> {
                try {
                    removeAddress(adapterPosition);
                    resetDeleteDialog();
                    refreshTopics.accept(null);
                } catch (AddressBookException failure) {
                    // Keep both the row and the dialog until the user retries or cancels.
                    final TextView error = deleteDialog.findViewById(R.id.address_remove_error);
                    error.setText(R.string.address_book_delete_failed);
                    error.setVisibility(View.VISIBLE);
                }
            });
            deleteDialog.findViewById(R.id.address_remove_no).setOnClickListener(v2 -> {
                resetDeleteDialog();
            });

            deleteDialog.setOnCancelListener(dialogLocal -> {
                resetDeleteDialog();
            });

            WindowManager.LayoutParams params = deleteDialog.getWindow().getAttributes();
            params.width = ViewGroup.LayoutParams.MATCH_PARENT;
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            deleteDialog.getWindow().setAttributes(params);
            ScreenCapturePolicy.showDialog(deleteDialog, context);
        });

        holder.itemView.setOnClickListener(v -> {
            final var intent = new Intent(context, AddressBookDetailActivity.class);
            intent.putExtra(EDIT_URL_DETAIL, urlRecord.url);
            intent.putExtra(AddressBookDetailActivity.EDIT_EXISTING, true);
            context.startActivity(intent);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private void removeAddress(int position) {
        UrlRecordDao.deleteAddress(items.get(position).url);
        items.remove(position);
        notifyItemRemoved(position);
        notifyItemRangeChanged(position, getItemCount());
        int newPosition = (position == 0)? 0 : position - 1;
        //command.performAction(items.size() == 1? null : items.get(newPosition).uuid);
        //safeShowSelectDialog();
    }

    public void resetDeleteDialog() {
        if (deleteDialog != null) {
            deleteDialog.dismiss();
            deleteDialog = null;
        }
    }

    public static class AddressViewHolder extends RecyclerView.ViewHolder {

        public ImageView delete;
        public TextView name;
        public TextView description;
        public TextView topic;
        public TextView date;
        public TextView url;
        public TextView destination;

        public AddressViewHolder(Context context, @NonNull View itemView) {
            super(itemView);

            //setItemBackground(context, itemView);
            name =itemView.findViewById(R.id.address_name);
            description=itemView.findViewById(R.id.address_description);
            topic=itemView.findViewById(R.id.address_topic);
            date=itemView.findViewById(R.id.address_timestamp);
            url = itemView.findViewById(R.id.address_url);
            destination = itemView.findViewById(R.id.address_destination);
            delete = itemView.findViewById(R.id.address_remove);

        }
    }

}
