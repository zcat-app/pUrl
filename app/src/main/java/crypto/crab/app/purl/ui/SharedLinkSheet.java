package crypto.crab.app.purl.ui;

import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.List;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.ViewUtils;

/** Selection only. The original message follows the links in the same scrollable list. */
final class SharedLinkSheet {
    private SharedLinkSheet() { }

    static void show(PurlActivity owner, View trigger, boolean zorro, String message,
                     List<String> links, Consumer<String> choose) {
        final var dialog = new BottomSheetDialog(owner);
        final var inflater = owner.getLayoutInflater();
        final View sheet = inflater.inflate(zorro ? R.layout.e_clean_shared_sheet : R.layout.clean_shared_sheet, null);
        dialog.setContentView(sheet);
        dialog.setTitle(R.string.clean_choose_link);
        dialog.setOnShowListener(ignored -> {
            final View frame = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (frame != null) {
                frame.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior.from(frame).setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });
        final RecyclerView list = sheet.findViewById(R.id.clean_shared_list);
        list.setLayoutManager(new LinearLayoutManager(owner));
        list.setAdapter(new RecyclerView.Adapter<Row>() {
            @Override public int getItemCount() { return links.size() + 1; }

            @Override public Row onCreateViewHolder(ViewGroup parent, int type) {
                return new Row(inflater.inflate(zorro ? R.layout.e_clean_shared_row
                        : R.layout.clean_shared_row, parent, false));
            }

            @Override public void onBindViewHolder(Row row, int position) {
                final boolean original = position == links.size();
                row.label.setVisibility(original ? View.VISIBLE : View.GONE);
                row.message.setVisibility(original ? View.VISIBLE : View.GONE);
                row.message.setText(original ? message : null);
                row.option.setVisibility(original ? View.GONE : View.VISIBLE);
                if (original) {
                    row.option.setOnClickListener(null);
                    return;
                }
                final String link = links.get(position);
                row.option.setText(link);
                row.option.setContentDescription(owner.getString(R.string.clean_link_position,
                        position + 1, links.size(), link));
                row.option.setOnClickListener(view -> {
                    if (!dialog.isShowing() || !ViewUtils.isSafeContext(owner)
                            || row.getBindingAdapterPosition() != position) return;
                    dialog.dismiss();
                    choose.accept(link);
                });
            }
        });
        sheet.findViewById(R.id.clean_choice_cancel).setOnClickListener(v -> dialog.dismiss());
        owner.trackCleaningSheet(dialog, trigger);
        ScreenCapturePolicy.showDialog(dialog, owner);
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final TextView label, message, option;

        Row(View item) {
            super(item);
            label = item.findViewById(R.id.clean_message_label);
            message = item.findViewById(R.id.clean_message_text);
            option = item.findViewById(R.id.clean_link_option);
            option.setEllipsize(null);
            option.setMaxLines(Integer.MAX_VALUE);
        }
    }
}
