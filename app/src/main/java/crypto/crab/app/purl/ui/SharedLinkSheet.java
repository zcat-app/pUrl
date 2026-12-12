package crypto.crab.app.purl.ui;

import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;

import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.net.URI;
import java.util.List;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.ViewUtils;
import crypto.crab.app.purl.utils.ViewerDestination;

/** Transient, local selection only. No pending choice survives the owning Activity. */
final class SharedLinkSheet {
    private SharedLinkSheet() { }

    static void show(PurlActivity owner, View trigger, boolean zorro, String message,
                     List<String> links, Consumer<String> choose) {
        final var dialog = new Dialog(owner, AppearanceActivity.theme(owner.presentation()));
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final var inflater = owner.getLayoutInflater();
        final View sheet = inflater.inflate(zorro ? R.layout.e_clean_shared_sheet : R.layout.clean_shared_sheet, null);
        dialog.setContentView(sheet);
        dialog.setTitle(R.string.clean_choose_link);
        final var window = dialog.getWindow();
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        WindowCompat.setDecorFitsSystemWindows(window, false);
        final var bars = WindowCompat.getInsetsController(window, window.getDecorView());
        bars.setAppearanceLightStatusBars(!zorro && !owner.presentation().dark());
        bars.setAppearanceLightNavigationBars(!owner.presentation().dark());
        final View header = sheet.findViewById(R.id.clean_choice_title);
        final int top = header.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(sheet, (view, insets) -> {
            final var edges = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(edges.left, 0, edges.right, edges.bottom);
            header.setPadding(header.getPaddingLeft(), top + edges.top, header.getPaddingRight(), header.getPaddingBottom());
            return insets;
        });
        final RecyclerView list = sheet.findViewById(R.id.clean_shared_list);
        final var manager = new LinearLayoutManager(owner);
        list.setLayoutManager(manager);
        list.setAdapter(new RecyclerView.Adapter<Row>() {
            private boolean expanded = links.size() == 1;

            @Override public int getItemCount() { return links.size() + 1; }

            @Override public Row onCreateViewHolder(ViewGroup parent, int type) {
                return new Row(inflater.inflate(zorro ? R.layout.e_clean_shared_row
                        : R.layout.clean_shared_row, parent, false), zorro);
            }

            @Override public void onBindViewHolder(Row row, int position) {
                final boolean original = position == links.size();
                row.guide.setVisibility(position == 0 ? View.VISIBLE : View.GONE);
                if (position == 0) {
                    row.guidance.setText(zorro
                            ? (links.size() == 1 ? R.string.clean_pick_one_zorro : R.string.clean_pick_many_zorro)
                            : (links.size() == 1 ? R.string.clean_pick_one : R.string.clean_pick_many));
                }
                row.label.setVisibility(original ? View.VISIBLE : View.GONE);
                row.card.setVisibility(original ? View.GONE : View.VISIBLE);
                if (original) {
                    row.showMessage(message, expanded, zorro);
                    row.label.setOnClickListener(v -> {
                        if (!dialog.isShowing() || row.getBindingAdapterPosition() != position) return;
                        expanded = !expanded;
                        row.showMessage(message, expanded, zorro);
                        if (expanded) manager.scrollToPositionWithOffset(position, 0);
                    });
                    return;
                }
                row.message.setVisibility(View.GONE);
                final String link = links.get(position);
                row.number.setText(Integer.toString(position + 1));
                row.host.setText(hostLabel(owner, link));
                row.option.setText(link);
                row.card.setContentDescription(owner.getString(R.string.clean_link_position,
                        position + 1, links.size(), link));
                row.card.setOnClickListener(view -> {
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

    /** Never promote a substring of credentials, an ambiguous numeric name or a mapped lookalike. */
    private static String hostLabel(PurlActivity owner, String link) {
        final String host = ViewerDestination.classifyUrl(link).host();
        if (host != null) {
            final String literal = URI.create(link).getHost();
            final String display = host.indexOf(':') >= 0 ? "[" + host + "]" : host;
            if (display.equalsIgnoreCase(literal) || (display + ".").equalsIgnoreCase(literal)) return display;
        }
        return owner.getString(R.string.clean_shared_address);
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final TextView label, message, guidance, number;
        final View card, guide;
        final UrlTextView option, host;

        Row(View item, boolean zorro) {
            super(item);
            guidance = item.findViewById(R.id.clean_choice_guidance);
            guide = zorro ? item.findViewById(R.id.clean_choice_guide) : guidance;
            if (zorro && item.getResources().getConfiguration().fontScale >= 1.5f) {
                final var portrait = ((ViewGroup) guide).getChildAt(0).getLayoutParams();
                portrait.width = portrait.height = item.getResources().getDimensionPixelSize(R.dimen.e_mascot);
            }
            label = item.findViewById(R.id.clean_message_label);
            message = item.findViewById(R.id.clean_message_text);
            card = item.findViewById(R.id.clean_link_card);
            number = item.findViewById(R.id.clean_link_number);
            final int diameter = Math.max(number.getMinHeight(), number.getLineHeight()
                    + Math.round(8 * item.getResources().getDisplayMetrics().density));
            number.setMinWidth(diameter);
            number.setMinHeight(diameter);
            host = item.findViewById(R.id.clean_link_host);
            option = item.findViewById(R.id.clean_link_option);
            option.setExtendedBreaks(zorro);
            // The address and header activate the same card with one keyboard and spoken target.
            option.setOnClickListener(v -> card.performClick());
            // Let the card handle the entire touch area, including its pressed-state feedback.
            option.setClickable(false);
            option.setFocusable(false);
            final var buttonRole = new AccessibilityDelegateCompat() {
                @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(view, info);
                    info.setClassName(Button.class.getName());
                }
            };
            ViewCompat.setAccessibilityDelegate(card, buttonRole);
            ViewCompat.setAccessibilityDelegate(label, buttonRole);
        }

        void showMessage(String text, boolean expanded, boolean zorro) {
            label.setCompoundDrawablesRelativeWithIntrinsicBounds(zorro
                    ? (expanded ? R.drawable.e_ic_chevron_up : R.drawable.e_ic_chevron_down)
                    : (expanded ? R.drawable.b_ic_chevron_up : R.drawable.b_ic_chevron_down), 0, 0, 0);
            ViewCompat.setStateDescription(label, label.getContext().getString(expanded
                    ? R.string.design_disclosure_expanded : R.string.design_disclosure_collapsed));
            message.setText(expanded ? text : null);
            message.setVisibility(expanded ? View.VISIBLE : View.GONE);
        }
    }
}
