package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import java.util.function.BooleanSupplier;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.NymVisitActivity;
import crypto.crab.app.purl.utils.ViewerDestination;
import crypto.crab.app.purl.utils.DestinationLabels;

/** Main-thread native link intent, tied to one displayed snapshot and foreground dialog. */
final class ArchiveLinksController {
    private final Activity activity;
    private final BooleanSupplier interactive;
    private final BiConsumer<String, NativeRouteIdentity.Policy> open;
    private final Runnable onShow;
    private final boolean tor;
    private final View links;
    private final TextView status;
    private final boolean raw;
    private int expandedLink = -1;
    private long inlineRevision;
    private NativeRouteIdentity.Policy inlinePolicy;
    private ArchiveDocument document;
    private AlertDialog dialog;
    private long generation;

    ArchiveLinksController(Activity activity, boolean tor, BooleanSupplier interactive, BiConsumer<String, NativeRouteIdentity.Policy> open) {
        this(activity,tor,interactive,open,null,activity.findViewById(R.id.archive_links),activity.findViewById(R.id.archive_links_status),false);
    }
    ArchiveLinksController(Activity activity,boolean tor,BooleanSupplier interactive,BiConsumer<String, NativeRouteIdentity.Policy> open,View links,TextView status) {
        this(activity, tor, interactive, open, null, links, status, true);
    }
    ArchiveLinksController(Activity activity,boolean tor,BooleanSupplier interactive,BiConsumer<String, NativeRouteIdentity.Policy> open,Runnable onShow,View links,TextView status) {
        this(activity, tor, interactive, open, onShow, links, status, true);
    }

    private ArchiveLinksController(Activity activity, boolean tor, BooleanSupplier interactive,
                                   BiConsumer<String, NativeRouteIdentity.Policy> open, Runnable onShow,
                                   View links, TextView status, boolean raw) {
        this.activity = activity; this.tor = tor; this.interactive = interactive; this.open = open;
        this.onShow = onShow; this.raw=raw;this.links=links;this.status=status;links.setOnClickListener(v -> show());
    }

    void replace(ArchiveDocument next) {
        dismiss(); document = next;
        links.setEnabled(next != null);
        crypto.crab.app.purl.ui.DisabledActionStyle.apply(links, crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity), crypto.crab.app.purl.ui.DisabledActionStyle.Kind.UNAVAILABLE);
        if (next == null) status.setText(R.string.archive_links_none_loaded);
        else if (next.index.state != ArchiveDocument.IndexState.READY) status.setText(stateMessage(next.index.state));
        else status.setText(activity.getString(R.string.archive_links_count, next.index.links.size(),
                next.index.omitted, next.index.duplicates));
    }

    void dismiss() {
        generation++;
        expandedLink = -1;
        inlinePolicy = null;
        AlertDialog prior = dialog; dialog = null;
        if (prior != null) prior.dismiss();
    }

    private static int stateMessage(ArchiveDocument.IndexState state) {
        return state == ArchiveDocument.IndexState.LIMITED ? R.string.archive_links_limited
                : state == ArchiveDocument.IndexState.FAILED ? R.string.archive_links_failed
                : R.string.archive_links_unavailable;
    }

    private void show() {
        if (!interactive.getAsBoolean() || document == null) return;
        if (onShow != null) onShow.run();
        if (!interactive.getAsBoolean() || document == null) return;
        dismiss();
        final ArchiveDocument selected = document;
        final long token = generation;
        if (raw) { showRaw(selected, token); return; }
        var builder = new AlertDialog.Builder(activity).setTitle(R.string.archive_links)
                .setNegativeButton(R.string.close, (source, which) -> { if (source == dialog) dismiss(); })
                .setOnCancelListener(source -> { if (source == dialog) dismiss(); });
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity);
        if (selected.index.state != ArchiveDocument.IndexState.READY)
            builder.setView(ViewerLinksUi.stateView(activity, zorro, stateMessage(selected.index.state)));
        else if (selected.index.links.isEmpty()) builder.setView(ViewerLinksUi.stateView(activity, zorro, R.string.archive_links_empty));
        else {
            String[] labels = new String[selected.index.links.size()];
            for (int i = 0; i < labels.length; i++) {
                ArchiveDocument.Link link = selected.index.links.get(i);
                labels[i] = DestinationLabels.destination(activity, link.url) + "\n" + link.label + "\n" + link.url;
            }
            var adapter = new ArrayAdapter<String>(activity, android.R.layout.simple_list_item_1, labels) {
                @Override public View getView(int position, View convert, ViewGroup parent) {
                    // The immutable index entry at this position is both the row's content and (below) the confirmation's canonical target.
                    final ArchiveDocument.Link link = selected.index.links.get(position);
                    return ViewerLinksUi.row(activity, zorro, convert, ViewerDestination.classifyUrl(link.url).kind(),
                            DestinationLabels.destination(activity, link.url), link.label, link.url);
                }
            };
            final var list = ViewerLinksUi.list(activity, adapter);
            list.setOnItemClickListener((parent, row, position, id) -> {
                if (dialog != null && token == generation && document == selected && interactive.getAsBoolean())
                    confirm(selected, selected.index.links.get(position).url);
            });
            builder.setView(list);
        }
        dialog = builder.create();
        if (zorro) { dialog.create(); ViewerPresentation.bottomSheet(dialog.getWindow()); } // E (the window is installed first: a floating window resets its size when its content is installed): choices about the current page's links are a sheet (E DESIGN); the consent below is a centred dialog
        ScreenCapturePolicy.showDialog(dialog, activity);
        ViewerPresentation.pinActions(dialog, null); // the list scrolls; Close stays in view
    }

    private void showRaw(ArchiveDocument selected, long token) {
        final boolean zorro = LibraryViews.zorro(activity);
        final var builder = new AlertDialog.Builder(activity, zorro ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned);
        final var header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPaddingRelative(dp(12), dp(8), dp(12), dp(4));
        if (!zorro) {
            final var handle = new View(activity);
            handle.setBackgroundResource(R.drawable.b_bg_pill);
            handle.setBackgroundTintList(activity.getColorStateList(R.color.b_outline));
            handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            final var handleParams = new LinearLayout.LayoutParams(dp(40), dp(4));
            handleParams.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            header.addView(handle, handleParams);
        }
        final var title = LibraryViews.section(activity, activity.getText(R.string.archive_links));
        title.setTextSize(zorro ? 24 : 18);
        if (!zorro) title.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlText));
        title.setPadding(0, dp(8), 0, dp(6));
        header.addView(title);
        builder.setCustomTitle(header);
        if (selected.index.state != ArchiveDocument.IndexState.READY || selected.index.links.isEmpty()) {
            final int notice = selected.index.state == ArchiveDocument.IndexState.READY
                    ? R.string.archive_links_empty : stateMessage(selected.index.state);
            builder.setView(ViewerLinksUi.stateView(activity, zorro, notice));
        } else {
            final var adapter = new ArrayAdapter<>(activity, android.R.layout.simple_list_item_1, selected.index.links) {
                @Override public View getView(int position, View convert, ViewGroup parent) {
                    final var link = getItem(position);
                    final var card = LibraryViews.card(activity, false);
                    card.setLayoutParams(rawListParams());
                    if (zorro) card.setBackgroundResource(R.drawable.e_bg_panel);
                    final boolean expanded = position == expandedLink;
                    final var initial = ArchiveChildRoute.select(link.url, tor);
                    final var row = rawRow(link, zorro, expanded);
                    row.setEnabled(initial != null);
                    if (initial != null) row.setOnClickListener(view -> {
                        if (!current(selected, token)) return;
                        if (zorro) { confirm(selected, link.url); return; }
                        expandedLink = expandedLink == position ? -1 : position;
                        inlinePolicy = expandedLink < 0 ? null : initial;
                        inlineRevision++;
                        notifyDataSetChanged();
                    });
                    card.addView(row);
                    if (initial == null) card.addView(rawUnavailable(link.url, zorro));
                    if (expanded) card.addView(inlineConsent(selected, token, position, link.url, this::notifyDataSetChanged));
                    return card;
                }
            };
            final ListView list = ViewerLinksUi.list(activity, null, 0.82f);
            list.setId(R.id.library_raw_links_list);
            list.setItemsCanFocus(true);
            list.setPaddingRelative(dp(12), 0, dp(12), 0);
            final View guidance;
            if (zorro) guidance = rawGuide(R.string.library_raw_links_guide);
            else {
                final var cue = LibraryViews.line(activity, activity.getText(R.string.library_raw_links_guide), 15, false, false);
                cue.setBackgroundResource(R.drawable.b_bg_round16_outline);
                cue.setPaddingRelative(dp(10), dp(8), dp(10), dp(8));
                guidance = cue;
            }
            guidance.setLayoutParams(rawListParams());
            list.addHeaderView(guidance, null, false);
            final var count = LibraryViews.line(activity, activity.getString(R.string.archive_links_count,
                    selected.index.links.size(), selected.index.omitted, selected.index.duplicates), 14, false, true);
            count.setLayoutParams(rawListParams());
            list.addFooterView(count, null, false);
            list.setAdapter(adapter);
            builder.setView(list);
        }
        dialog = builder.setPositiveButton(R.string.close, (source, which) -> { if (source == dialog) dismiss(); })
                .setOnCancelListener(source -> { if (source == dialog) dismiss(); }).create();
        ScreenCapturePolicy.showDialog(dialog, activity);
        final var window = dialog.getWindow();
        if (zorro) {
            ViewerPresentation.bottomSheet(window);
            window.setBackgroundDrawableResource(R.drawable.e_bg_panel_flat);
        } else ViewerPresentation.placeDialog(dialog, true);
        final var configuration = activity.getResources().getConfiguration();
        if (configuration.fontScale >= 1.5f && configuration.screenHeightDp >= 600) {
            final var layout = window.getAttributes();
            layout.height = dp(Math.round(configuration.screenHeightDp * 0.88f));
            window.setAttributes(layout);
        }
        final View shell = dialog.findViewById(androidx.appcompat.R.id.parentPanel);
        if (shell != null) shell.setPaddingRelative(dp(3), 0, dp(3), dp(6));
        final View footer = dialog.findViewById(androidx.appcompat.R.id.buttonPanel);
        if (footer != null) footer.setPaddingRelative(dp(12), dp(8), dp(12), 0);
        dialog.setOnDismissListener(source -> { if (source == dialog) dismiss(); });
        final var close = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        close.setId(R.id.library_raw_links_close);
        final int ink = crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlText);
        close.setTextColor(ink);
        final var outline = new android.graphics.drawable.GradientDrawable();
        outline.setColor(activity.getColor(zorro ? R.color.e_surface : R.color.b_surface));
        outline.setCornerRadius(dp(zorro ? 5 : 30));
        outline.setStroke(dp(zorro ? 2 : 1), activity.getColor(zorro ? R.color.e_outline : R.color.b_outline));
        close.setBackgroundTintList(null);
        close.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(ink & 0x24ffffff), outline, null));
        LibraryViews.closeGlyph(activity, close);
        if (close.getLayoutParams() instanceof LinearLayout.LayoutParams params) {
            params.width = zorro ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT;
            close.setLayoutParams(params);
        }
    }

    private static AbsListView.LayoutParams rawListParams() {
        return new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private View rawRow(ArchiveDocument.Link link, boolean zorro, boolean expanded) {
        final var row = new LinearLayout(activity);
        row.setId(android.R.id.text1);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setFocusable(true);
        LibraryViews.asButton(row);
        final var classification = ViewerDestination.classifyUrl(link.url);
        final var category = LibraryViews.line(activity, DestinationLabels.destination(activity, link.url), 13, true, false);
        final int glyph = ViewerLinksUi.kindGlyph(zorro, classification.kind());
        final var icon = activity.getDrawable(glyph).mutate();
        icon.setTint(category.getCurrentTextColor());
        icon.setBounds(0, 0, dp(16), dp(16));
        category.setCompoundDrawablesRelative(icon, null, null, null);
        category.setCompoundDrawablePadding(dp(5));
        category.setPaddingRelative(dp(8), dp(2), dp(8), dp(2));
        category.setBackgroundResource(zorro ? R.drawable.e_bg_well : R.drawable.b_bg_pill);
        row.addView(category, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!link.label.isBlank()) {
            final var label = LibraryViews.line(activity, link.label, zorro ? 18 : 16, true, false);
            if (zorro) label.setTypeface(android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD_ITALIC));
            row.addView(label);
        }
        if (!expanded && classification.host() != null) {
            final var host = new ViewerUrlTextView(activity);
            host.setTextSize(14);
            host.setTextColor(category.getCurrentTextColor());
            host.setText(java.net.URI.create(link.url).getRawAuthority());
            host.unbounded();
            row.addView(host);
        }
        if (!zorro) row.setStateDescription(activity.getString(expanded
                ? R.string.design_disclosure_expanded : R.string.design_disclosure_collapsed));
        return row;
    }

    private View rawUnavailable(String destination, boolean zorro) {
        final int port = java.net.URI.create(destination).getPort();
        final boolean i2p = ViewerDestination.classifyUrl(destination).kind() == ViewerDestination.Kind.UNSUPPORTED_I2P;
        final CharSequence message = i2p && port > 0 ? activity.getString(R.string.library_raw_port_unavailable, port)
                : activity.getText(i2p ? R.string.i2p_visit_destination_refused : R.string.destination_invalid);
        return LibraryViews.note(activity, LibraryViews.icon(activity, R.drawable.b_ic_info, R.drawable.e_ic_warning),
                message, zorro);
    }

    private View rawGuide(int message) {
        final var frame = new crypto.crab.app.purl.ui.ResponsiveIllustrationRow(activity, R.drawable.e_library_neutral_bubble_top, false);
        final var portrait = new android.widget.ImageView(activity);
        portrait.setImageResource(R.drawable.settings_zorro_calm);
        portrait.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(portrait, new LinearLayout.LayoutParams(dp(48), dp(48)));
        final var copy = LibraryViews.line(activity, activity.getText(message), 15, false, false);
        copy.setBackgroundResource(R.drawable.e_library_neutral_bubble);
        copy.setTextColor(activity.getColor(R.color.e_speech_neutral_ink));
        copy.setPaddingRelative(dp(22), dp(8), dp(10), dp(8));
        frame.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return frame;
    }

    private View inlineConsent(ArchiveDocument selected, long token, int position, String destination, Runnable refresh) {
        final var revision = inlineRevision;
        final var chosen = new NativeRouteIdentity.Policy[]{inlinePolicy};
        final var panel = LibraryViews.metadata(activity);
        panel.addView(LibraryViews.section(activity, activity.getText(R.string.library_raw_open_question)));
        panel.addView(consentBody(destination, chosen[0], chosen, false, policy -> {
            if (current(selected, token) && expandedLink == position && revision == inlineRevision) inlinePolicy = policy;
        }));
        panel.addView(inlineAction(android.R.id.button1, R.string.archive_open_online, R.style.B_ThemeOverlay_BtnFilled, () -> {
            if (expandedLink == position && revision == inlineRevision) commit(selected, token, destination, inlinePolicy);
        }));
        panel.addView(inlineAction(android.R.id.button2, android.R.string.cancel, R.style.B_ThemeOverlay_BtnOutlined, () -> {
            if (!current(selected, token) || expandedLink != position || revision != inlineRevision) return;
            expandedLink = -1;
            inlinePolicy = null;
            inlineRevision++;
            refresh.run();
        }));
        return panel;
    }

    private View inlineAction(int id, int label, int theme, Runnable action) {
        final var button = new com.google.android.material.button.MaterialButton(new android.view.ContextThemeWrapper(activity, theme));
        button.setId(id);
        button.setText(label);
        button.setAllCaps(false);
        button.setMinimumHeight(dp(48));
        button.setOnClickListener(view -> { if (view.isAttachedToWindow()) action.run(); });
        button.setLayoutParams(LibraryViews.match(activity, 4));
        return button;
    }

    private boolean current(ArchiveDocument selected, long token) {
        return dialog != null && token == generation && document == selected && interactive.getAsBoolean();
    }

    private void commit(ArchiveDocument selected, long token, String destination, NativeRouteIdentity.Policy policy) {
        if (!current(selected, token)) return;
        dismiss();
        if (policy == NativeRouteIdentity.Policy.NYM_HTTPS && !NymVisitActivity.archiveEntryAvailable(activity)) {
            Toast.makeText(activity, R.string.nym_start_unavailable, Toast.LENGTH_LONG).show();
            return;
        }
        if (ArchiveChildRoute.permits(destination, policy)) open.accept(destination, policy);
    }

    private void refuse(String destination) {
        Toast.makeText(activity, ViewerDestination.classifyUrl(destination).kind() == ViewerDestination.Kind.UNSUPPORTED_I2P
                ? R.string.i2p_visit_destination_refused : R.string.destination_invalid, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) { return LibraryViews.dp(activity, value); }

    private void confirm(ArchiveDocument selected, String destination) {
        dismiss();
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity);
        final var policy = ArchiveChildRoute.select(destination, tor);
        if (policy == null) { refuse(destination); return; }
        final long token = generation;
        final var chosen = new NativeRouteIdentity.Policy[]{policy};
        final var content = consentBody(destination, policy, chosen, zorro, ignored -> { });
        if (raw && zorro) content.addView(rawGuide(R.string.library_raw_route_guide), 0);
        final var scroll = new android.widget.ScrollView(activity);
        scroll.addView(content);
        final var builder = raw ? new AlertDialog.Builder(activity, R.style.E_Dialog_Pinned) : new AlertDialog.Builder(activity);
        dialog = builder.setTitle(raw ? R.string.library_raw_open_question : R.string.archive_online_question)
                .setView(scroll)
                .setPositiveButton(R.string.archive_open_online, (source, which) -> {
                    if (source == dialog) commit(selected, token, destination, chosen[0]);
                })
                .setNegativeButton(android.R.string.cancel, (source, which) -> { if (source == dialog) dismiss(); })
                .setOnCancelListener(source -> { if (source == dialog) dismiss(); })
                .create();
        ScreenCapturePolicy.showDialog(dialog, activity);
        ViewerPresentation.choiceLabel(dialog, policy == NativeRouteIdentity.Policy.I2P_ONLY ? R.string.archive_confirm_choice_i2p : R.string.archive_confirm_choice, R.id.archive_confirm_choice);
        if (zorro) ViewerPresentation.actionsDivider(dialog);
        ViewerPresentation.pinActions(dialog, null);
        if (zorro) ViewerPresentation.flowActions(dialog);
        ViewerPresentation.compactArchiveDecision(dialog, content);
    }

    private LinearLayout consentBody(String destination, NativeRouteIdentity.Policy policy,
                                     NativeRouteIdentity.Policy[] chosen, boolean zorro,
                                     Consumer<NativeRouteIdentity.Policy> onRouteChanged) {
        final var classification = ViewerDestination.classifyUrl(destination);
        String confirmation = confirmationFor(destination, policy);
        if (classification.kind() == ViewerDestination.Kind.ONION
                && !crypto.crab.app.purl.tor.TorController.get(activity.getApplicationContext()).hasStarted())
            confirmation += "\n\n" + activity.getString(R.string.onion_route_confirmation_message, destination)
                    + "\n\n" + activity.getString(R.string.tor_network_privacy_limits);
        final var messageText = new ViewerUrlTextView(activity);
        messageText.setUrlsOnly(true); // the message is prose around the address; only the address follows the break rule
        messageText.setId(android.R.id.message);
        messageText.setTextSize(16);
        messageText.setTextIsSelectable(true);
        messageText.setTextDirection(View.TEXT_DIRECTION_LTR);
        // The exact canonical confirmation stays the message; the template's label and destination well only frame it, and the route glyph is
        // drawn in the margin of its own Route paragraph (no second route row).
        final var content = ViewerPresentation.archiveConfirmation(activity, zorro, messageText, DestinationLabels.destination(activity, destination));
        ViewerPresentation.styleArchiveMessage(messageText, confirmation, destination, glyphFor(policy, zorro));
        if (classification.kind() == ViewerDestination.Kind.ORDINARY) {
            final var choices = new android.widget.RadioGroup(activity);
            final var direct = new com.google.android.material.radiobutton.MaterialRadioButton(activity);
            direct.setId(R.id.archive_child_direct); direct.setText(R.string.archive_route_direct);
            final var privateRoute = new com.google.android.material.radiobutton.MaterialRadioButton(activity);
            privateRoute.setId(R.id.archive_child_tor); privateRoute.setText(R.string.archive_route_tor);
            choices.addView(direct); choices.addView(privateRoute);
            if (ArchiveChildRoute.permits(destination, NativeRouteIdentity.Policy.NYM_HTTPS)
                    && NymVisitActivity.archiveEntryAvailable(activity)) {
                final var nym = new com.google.android.material.radiobutton.MaterialRadioButton(activity);
                nym.setId(R.id.archive_child_nym); nym.setText(R.string.nym_route_name);
                choices.addView(nym);
            }
            choices.check(switch (policy) {
                case DIRECT_HTTP -> direct.getId();
                case NYM_HTTPS -> R.id.archive_child_nym;
                default -> privateRoute.getId();
            });
            choices.setOnCheckedChangeListener((group, id) -> {
                if (id == direct.getId()) chosen[0] = NativeRouteIdentity.Policy.DIRECT_HTTP;
                else if (id == privateRoute.getId()) chosen[0] = NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION;
                else if (id == R.id.archive_child_nym) chosen[0] = NativeRouteIdentity.Policy.NYM_HTTPS;
                else return;
                onRouteChanged.accept(chosen[0]);
                ViewerPresentation.styleArchiveMessage(messageText, confirmationFor(destination, chosen[0]),
                        destination, glyphFor(chosen[0], zorro));
            });
            final var choiceParams = new android.widget.LinearLayout.LayoutParams(-1, -2);
            choiceParams.topMargin = Math.round(8 * activity.getResources().getDisplayMetrics().density);
            content.addView(choices, choiceParams);
        }
        return content;
    }

    private String confirmationFor(String destination, NativeRouteIdentity.Policy policy) {
        return switch (policy) {
            case I2P_ONLY -> activity.getString(R.string.archive_i2p_confirmation, destination,
                    activity.getString(R.string.i2p_visit_start), activity.getString(R.string.load_page));
            case NYM_HTTPS -> activity.getString(R.string.archive_nym_confirmation, destination,
                    activity.getString(R.string.nym_start), activity.getString(R.string.nym_load));
            case DIRECT_HTTP, TOR_HTTP_AND_ONION -> activity.getString(R.string.archive_online_confirmation,
                    destination, activity.getString(policy == NativeRouteIdentity.Policy.DIRECT_HTTP
                            ? R.string.archive_route_direct : R.string.archive_route_tor));
        };
    }

    private android.graphics.drawable.Drawable glyphFor(NativeRouteIdentity.Policy policy, boolean zorro) {
        return switch (policy) {
            case I2P_ONLY -> ViewerPresentation.i2pGlyph(activity, zorro);
            case NYM_HTTPS -> ViewerPresentation.nymGlyph(activity, zorro);
            case DIRECT_HTTP, TOR_HTTP_AND_ONION -> ViewerPresentation.routeGlyph(activity, zorro,
                    policy == NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION);
        };
    }

}
