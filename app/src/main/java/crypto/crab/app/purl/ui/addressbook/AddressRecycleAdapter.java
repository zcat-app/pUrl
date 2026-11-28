package crypto.crab.app.purl.ui.addressbook;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.EDIT_URL_DETAIL;
import static crypto.crab.app.purl.utils.TextUtils.DD_MM_YY_HH_MM_DATE_FORMAT;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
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

    private int sortMode;
    private Context context;
    private List<UrlRecord> items;
    private Dialog deleteDialog;
    private Dialog menuDialog;
    private View menuAnchor;
    private Consumer<Void> refreshTopics;
    /** Wide Clear: tapping a card selects it for the detail pane instead of opening Edit. Null on a phone and in Zorro. */
    private Consumer<UrlRecord> onSelect;
    private String selectedUrl;
    private UrlRecord selectedRecord;

    public AddressRecycleAdapter(Context context, List<UrlRecord> items, Consumer<Void> refreshTopics) {
        this.context = context;
        this.items  = items;
        // Group by topic (then address) so each topic shows one header with its real count.
        items.sort(java.util.Comparator.comparing((UrlRecord r) -> topicKey(r), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(r -> r.url == null ? "" : r.url));
        this.refreshTopics = refreshTopics;
    }

    void sortBy(int mode) {
        sortMode=mode;
        java.util.Comparator<UrlRecord> order;
        if(mode==1||mode==2){
            final var alphabet=java.text.Collator.getInstance(context.getResources().getConfiguration().getLocales().get(0));
            order=java.util.Comparator.comparing(r->r.name==null?"":r.name,alphabet);
            if(mode==2)order=order.reversed();
        }
        else if(mode==3||mode==4){order=java.util.Comparator.comparingLong(r->r.timestamp);if(mode==3)order=order.reversed();}
        else order=java.util.Comparator.comparing(AddressRecycleAdapter::topicKey,String.CASE_INSENSITIVE_ORDER);
        items.sort(order.thenComparing(r->r.url==null?"":r.url));
    }

    /** Enables the selectable-card mode used beside a detail pane; the selected record is identified by its stored URL. */
    void enableSelection(final String url, final Consumer<UrlRecord> listener) {
        this.selectedUrl = url;
        this.onSelect = listener;
        resolveSelection();
    }

    /** The record shown in the detail pane: the remembered one when it is still listed, otherwise the first. */
    UrlRecord resolveSelection() {
        selectedRecord = items.isEmpty() ? null : items.get(0);
        for (final UrlRecord record : items) if (record.url != null && record.url.equals(selectedUrl)) { selectedRecord = record; break; }
        return selectedRecord;
    }

    void select(final UrlRecord record) {
        selectedUrl = record.url;
        selectedRecord = record;
        notifyDataSetChanged();
        if (onSelect != null) onSelect.accept(record);
    }

    @Override
    public AddressViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        // create a new view
        View v = LayoutInflater.from(parent.getContext())
                .inflate(crypto.crab.app.purl.ui.AppearanceActivity.skinLayout(parent.getContext(), R.layout.address_book_item), parent, false);
        return new AddressViewHolder(context, v);
    }

    // Replace the contents of a view (invoked by the layout manager)

    @Override
    public void onBindViewHolder(@NonNull AddressViewHolder holder, int position) {
        // A recycled or rebound row must not retain commands for its former record.
        if (holder.more != null && holder.more == menuAnchor) dismissMenu();
        final int adapterPosition = holder.getAdapterPosition();
        final UrlRecord urlRecord = items.get(adapterPosition);

        holder.name.setText(urlRecord.name);
        holder.description.setText(urlRecord.description);
        // An empty description reserves no blank line between the title and the address.
        holder.description.setVisibility(urlRecord.description == null || urlRecord.description.isBlank() ? View.GONE : View.VISIBLE);
        holder.url.setText(urlRecord.url);
        holder.destination.setText(DestinationLabels.destination(context, urlRecord.url));
        holder.topic.setText(urlRecord.topic != null && !urlRecord.topic.isBlank()
                ? urlRecord.topic : context.getString(R.string.ux_saved_no_topic));
        final String header = groupHeader(adapterPosition);
        holder.group.setText(header == null ? "" : header);
        holder.group.setVisibility(header == null ? View.GONE : View.VISIBLE);
        {
            // The type icon sits inside the destination chip for both skins (Clear's tonal chip, Zorro's outlined tag).
            // Web, onion, I2P and an invalid or unsupported address each get their own icon and surface.
            final var kind = crypto.crab.app.purl.utils.ViewerDestination.classifyUrl(urlRecord.url).kind();
            styleDestination(holder.destination, holder.typeIcon != null, kind);
            if (holder.typeIcon != null) holder.typeIcon.setVisibility(View.GONE);
        }
        final boolean selected = onSelect != null && urlRecord == selectedRecord;
        if (onSelect != null) {
            // Selection is carried by a stroke, fill and state description, not by colour alone.
            if (holder.card instanceof com.google.android.material.card.MaterialCardView card) {
                card.setCardBackgroundColor(context.getColor(selected ? R.color.b_primary_soft : R.color.b_surface));
                card.setStrokeColor(context.getColor(selected ? R.color.b_primary : R.color.b_outline_variant));
                card.setStrokeWidth(Math.round((selected ? 2 : 1) * context.getResources().getDisplayMetrics().density));
            }
            holder.card.setSelected(selected);
            androidx.core.view.ViewCompat.setStateDescription(holder.card, selected ? context.getString(R.string.appearance_selected) : null);
        }
        holder.date.setText(DD_MM_YY_HH_MM_DATE_FORMAT.format(new Date(urlRecord.timestamp)));


        // The only Delete entry is the row overflow (Clear and Zorro templates, and the wide detail pane); it opens confirmDelete.
        final Runnable confirmDelete = () -> confirmDelete(urlRecord);

        // Designed overflow (Clear and Zorro templates): one surface named for the record with the existing row commands.
        // Visit and Copy link are Detail's commands for the same stored URL, Edit opens that screen, and the only Delete entry
        // opens the confirmation. Its own dialog window carries the designed menu and screen-protection policy.
        if (holder.more != null) holder.more.setOnClickListener(v -> {
            dismissMenu();
            final View menu = LayoutInflater.from(context).inflate(
                    crypto.crab.app.purl.ui.AppearanceActivity.skinLayout(context, R.layout.address_book_menu), null, false);
            final String shownName = urlRecord.name == null || urlRecord.name.isBlank() ? urlRecord.url : urlRecord.name;
            menu.setAccessibilityPaneTitle(context.getString(R.string.address_menu_title, shownName));
            ((TextView)menu.findViewById(R.id.saved_record_name)).setText(shownName);
            final Rect visible = new Rect();
            v.getWindowVisibleDisplayFrame(visible);
            final int rootWidth = v.getRootView().getWidth() > 0 ? v.getRootView().getWidth() : context.getResources().getDisplayMetrics().widthPixels;
            final int width = menuWidth(menu, visible.width() > 0 ? Math.min(rootWidth, visible.width()) : rootWidth);
            menu.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            final int[] anchor = new int[2];
            v.getLocationOnScreen(anchor);
            final var placement = SavedPopupPlacement.choose(menu.getMeasuredHeight(),
                    visible.height() > 0 ? visible.height() : context.getResources().getDisplayMetrics().heightPixels,
                    Math.max(0, anchor[1] - visible.top), Math.max(0, visible.bottom - anchor[1] - v.getHeight()));
            final var popup = new Dialog(context);
            popup.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
            popup.setContentView(menu);
            popup.setCanceledOnTouchOutside(true);
            final View.OnAttachStateChangeListener attachment = new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) { }
                @Override public void onViewDetachedFromWindow(View view) { popup.dismiss(); }
            };
            v.addOnAttachStateChangeListener(attachment);
            menuAnchor = v;
            menuDialog = popup;
            popup.setOnDismissListener(ignored -> {
                v.removeOnAttachStateChangeListener(attachment);
                if (menuDialog == popup) { menuDialog = null; menuAnchor = null; }
            });
            final var window = popup.getWindow();
            if (window == null) throw new IllegalStateException("Saved menu window unavailable");
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            final var params = window.getAttributes();
            params.width = width;
            params.height = placement.height();
            if (placement.position() == SavedPopupPlacement.Position.CENTER) {
                params.gravity = android.view.Gravity.CENTER;
            } else {
                params.gravity = android.view.Gravity.TOP | android.view.Gravity.LEFT;
                final int endAligned = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
                        ? anchor[0] : anchor[0] + v.getWidth() - width;
                params.x = Math.max(0, Math.min(endAligned, visible.right - width) - visible.left);
                final int top = placement.position() == SavedPopupPlacement.Position.ABOVE
                        ? anchor[1] - placement.height() : anchor[1] + v.getHeight();
                params.y = Math.max(0, top - visible.top);
            }
            window.setAttributes(params);
            final java.util.Map<Integer, Runnable> commands = java.util.Map.of(
                    R.id.address_menu_visit, () -> visit(urlRecord.url),
                    R.id.address_menu_copy, () -> copy(urlRecord.url),
                    R.id.address_menu_edit, () -> edit(urlRecord), // never the card click: beside a detail pane that only selects
                    R.id.address_menu_delete, confirmDelete);
            commands.forEach((id, command) -> menu.findViewById(id).setOnClickListener(row -> { popup.dismiss(); command.run(); }));
            try { ScreenCapturePolicy.showDialog(popup, context); }
            catch (RuntimeException failure) {
                v.removeOnAttachStateChangeListener(attachment);
                if (menuDialog == popup) { menuDialog = null; menuAnchor = null; }
                throw failure;
            }
        });

        // Beside a detail pane a card selects; otherwise it opens the existing Edit screen. Edit stays in the menu and the pane.
        holder.card.setOnClickListener(v -> {
            if (onSelect != null) select(urlRecord);
            else edit(urlRecord);
        });
    }

    void dismissMenu() {
        if (menuDialog != null) menuDialog.dismiss();
    }

    void edit(final UrlRecord record) {
        final var intent = new Intent(context, AddressBookDetailActivity.class);
        intent.putExtra(EDIT_URL_DETAIL, record.url);
        intent.putExtra(AddressBookDetailActivity.EDIT_EXISTING, true);
        context.startActivity(intent);
    }

    private void styleDestination(final TextView chip, final boolean clear, final crypto.crab.app.purl.utils.ViewerDestination.Kind kind) {
        final boolean onion = kind == crypto.crab.app.purl.utils.ViewerDestination.Kind.ONION;
        final boolean i2p = kind == crypto.crab.app.purl.utils.ViewerDestination.Kind.UNSUPPORTED_I2P;
        final boolean invalid = kind == crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID;
        final var icon = context.getDrawable(clear
                ? (onion ? R.drawable.b_ic_tor_s : i2p ? R.drawable.b_ic_i2p_s : invalid ? R.drawable.b_ic_warning_s : R.drawable.b_ic_globe_s)
                : (onion ? R.drawable.e_ic_tor : i2p ? R.drawable.e_ic_i2p : invalid ? R.drawable.e_ic_warning : R.drawable.e_ic_globe));
        if (icon == null) return;
        if (clear) { // Clear's tonal type chip: web / onion / I2P / warning containers (text and icon share the "on" colour)
            chip.setBackgroundTintList(android.content.res.ColorStateList.valueOf(context.getColor(
                    onion ? R.color.b_tor_container : i2p ? R.color.b_i2p_container : invalid ? R.color.b_warn_container : R.color.b_direct_container)));
            chip.setTextColor(context.getColor(
                    onion ? R.color.b_on_tor_container : i2p ? R.color.b_on_i2p_container : invalid ? R.color.b_on_warn_container : R.color.b_on_direct_container));
        }
        final var tinted = icon.mutate();
        tinted.setTint(chip.getCurrentTextColor());
        // Direction-explicit so the icon also draws before the row is attached to a window.
        final boolean rtl = context.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        chip.setCompoundDrawablesWithIntrinsicBounds(rtl ? null : tinted, null, rtl ? tinted : null, null);
        chip.setCompoundDrawablePadding(Math.round(6 * context.getResources().getDisplayMetrics().density));
    }

    /** Destination chip for the detail pane, styled exactly like the card's. */
    void styleDestinationFor(final TextView chip, final boolean clear, final String url) {
        chip.setText(DestinationLabels.destination(context, url));
        styleDestination(chip, clear, crypto.crab.app.purl.utils.ViewerDestination.classifyUrl(url).kind());
    }

    /** The one Delete confirmation. The record is re-found by identity when confirmed, so a changed list never deletes another row. */
    void confirmDelete(final UrlRecord target) {
        if (deleteDialog != null) {
            deleteDialog.dismiss();
        }

        deleteDialog = new Dialog(context);
        final String shownName = target.name == null || target.name.isBlank() ? target.url : target.name;
        deleteDialog.setTitle(context.getString(R.string.address_delete_title_clear, shownName));
        deleteDialog.setContentView(crypto.crab.app.purl.ui.AppearanceActivity.skinLayout(context, R.layout.address_book_delete_dialog));
        deleteDialog.setCanceledOnTouchOutside(true);

        // Clear asks about the record by name in its title; Zorro shows name and URL in a well under a fixed question.
        final TextView removeTitle = deleteDialog.findViewById(R.id.address_remove_title);
        final TextView removeName = deleteDialog.findViewById(R.id.address_remove_name);
        if (removeName != null) removeName.setText(shownName);
        else removeTitle.setText(context.getString(R.string.address_delete_title_clear, shownName));
        ((TextView) deleteDialog.findViewById(R.id.address_remove_url)).setText(target.url);

        deleteDialog.findViewById(R.id.address_remove_yes).setOnClickListener(v1 -> {
            try {
                final int index = items.indexOf(target);
                if (index >= 0) removeAddress(index); // already gone from the list: nothing else to delete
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

        // The designed panels carry their own rounded surface: a transparent window, at most 420dp wide and always 16dp from each screen edge.
        final float density = context.getResources().getDisplayMetrics().density;
        deleteDialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        WindowManager.LayoutParams params = deleteDialog.getWindow().getAttributes();
        params.width = Math.min(Math.round(420 * density), context.getResources().getDisplayMetrics().widthPixels - Math.round(32 * density));
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        deleteDialog.getWindow().setAttributes(params);
        ScreenCapturePolicy.showDialog(deleteDialog, context);
    }

    void visit(final String url) {
        if (url == null || !crypto.crab.app.purl.utils.BookmarkUrlValidator.isValid(url)) {
            android.widget.Toast.makeText(context, R.string.error_add_not_valid_url, android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        context.startActivity(crypto.crab.app.purl.utils.RequestUtils.viewerIntent(context, url));
    }

    void copy(final String url) {
        if (url == null || !crypto.crab.app.purl.utils.BookmarkUrlValidator.isValid(url)) {
            android.widget.Toast.makeText(context, R.string.error_add_not_valid_url, android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        final var clipboard = (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("text", url));
        android.widget.Toast.makeText(context, crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppProtectScreenContent(context)
                ? context.getString(R.string.url_copied_private) : context.getString(R.string.copied_clipboard, url),
                android.widget.Toast.LENGTH_SHORT).show();
    }

    private static String topicKey(UrlRecord record) {
        return record.topic == null || record.topic.isBlank() ? "" : record.topic.trim();
    }

    private String groupHeader(int position) {
        if(sortMode!=0)return null;
        final String topic = topicKey(items.get(position));
        if (position > 0 && topicKey(items.get(position - 1)).equalsIgnoreCase(topic)) return null;
        int count = 0;
        for (int i = position; i < items.size() && topicKey(items.get(i)).equalsIgnoreCase(topic); i++) count++;
        return context.getString(R.string.saved_group_header, topic.isEmpty() ? context.getString(R.string.ux_saved_no_topic) : topic, count);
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

        public TextView name;
        public TextView description;
        public TextView topic;
        public TextView date;
        public TextView url;
        public TextView destination;
        public TextView group;
        public ImageView typeIcon;
        public View card;
        public View more;

        public AddressViewHolder(Context context, @NonNull View itemView) {
            super(itemView);

            //setItemBackground(context, itemView);
            name =itemView.findViewById(R.id.address_name);
            description=itemView.findViewById(R.id.address_description);
            topic=itemView.findViewById(R.id.address_topic);
            date=itemView.findViewById(R.id.address_timestamp);
            url = itemView.findViewById(R.id.address_url);
            destination = itemView.findViewById(R.id.address_destination);
            group = itemView.findViewById(R.id.address_group_header);
            typeIcon = itemView.findViewById(R.id.address_type_icon);
            card = itemView.findViewById(R.id.address_card);
            more = itemView.findViewById(R.id.address_more);

        }
    }

    /** Preserve the original popup while it fits; translated/large labels can use spare window width. */
    static int menuWidth(View menu, int windowWidth) {
        final float density = menu.getResources().getDisplayMetrics().density;
        final int available = Math.max(1, windowWidth - Math.round(32 * density));
        float wanted = (menu.getResources().getConfiguration().fontScale>=1.6f?360:320) * density;
        final int[] ids = {R.id.address_menu_visit, R.id.address_menu_copy, R.id.address_menu_edit, R.id.address_menu_delete};
        for (int id : ids) if (menu.findViewById(id) instanceof android.widget.LinearLayout row) {
            float width = row.getPaddingLeft() + row.getPaddingRight();
            for (int i = 0; i < row.getChildCount(); i++) {
                final View child = row.getChildAt(i);
                final var params = (android.widget.LinearLayout.LayoutParams) child.getLayoutParams();
                width += params.getMarginStart() + params.getMarginEnd();
                width += child instanceof android.widget.TextView text
                        ? android.text.Layout.getDesiredWidth(text.getText(), text.getPaint()) + text.getCompoundPaddingLeft() + text.getCompoundPaddingRight()
                        : Math.max(0, params.width);
            }
            wanted = Math.max(wanted, width + 2 * density);
        }
        return Math.min(available, (int) Math.ceil(wanted));
    }

}
