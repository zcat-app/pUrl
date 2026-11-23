package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import java.util.function.BooleanSupplier;
import java.util.function.BiConsumer;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.NymVisitActivity;
import crypto.crab.app.purl.utils.ViewerDestination;
import crypto.crab.app.purl.utils.DestinationLabels;

/** Main-thread native link intent, tied to one displayed snapshot and foreground dialog. */
final class ArchiveLinksController {
    private final Activity activity;
    private final BooleanSupplier interactive;
    private final BiConsumer<String, NativeRouteIdentity.Policy> open;
    private final boolean tor;
    private final View links;
    private final TextView status;
    private ArchiveDocument document;
    private AlertDialog dialog;
    private long generation;

    ArchiveLinksController(Activity activity, boolean tor, BooleanSupplier interactive, BiConsumer<String, NativeRouteIdentity.Policy> open) {
        this(activity,tor,interactive,open,activity.findViewById(R.id.archive_links),activity.findViewById(R.id.archive_links_status));
    }
    ArchiveLinksController(Activity activity,boolean tor,BooleanSupplier interactive,BiConsumer<String, NativeRouteIdentity.Policy> open,View links,TextView status) {
        this.activity = activity; this.tor = tor; this.interactive = interactive; this.open = open;
        this.links=links;this.status=status;links.setOnClickListener(v -> show());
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
        dismiss();
        final ArchiveDocument selected = document;
        final long token = generation;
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

    private void confirm(ArchiveDocument selected, String destination) {
        dismiss();
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity);
        final var classification = ViewerDestination.classifyUrl(destination);
        final var policy = ArchiveChildRoute.select(destination, tor);
        if (policy == null) {
            Toast.makeText(activity, classification.kind() == ViewerDestination.Kind.UNSUPPORTED_I2P
                    ? R.string.i2p_visit_destination_refused : R.string.destination_invalid, Toast.LENGTH_LONG).show();
            return;
        }
        final long token = generation;
        String confirmation = confirmationFor(destination, policy);
        if (classification.kind() == ViewerDestination.Kind.ONION
                && !crypto.crab.app.purl.tor.TorController.get(activity.getApplicationContext()).hasStarted())
            confirmation += "\n\n" + activity.getString(R.string.onion_route_confirmation_message, destination)
                    + "\n\n" + activity.getString(R.string.tor_network_privacy_limits);
        final var chosen = new NativeRouteIdentity.Policy[]{policy};
        final var messageText = new ViewerUrlTextView(activity);
        messageText.setUrlsOnly(true); // the message is prose around the address; only the address follows the break rule
        messageText.setId(android.R.id.message);
        messageText.setTextSize(16);
        messageText.setTextIsSelectable(true);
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
            choices.check(policy == NativeRouteIdentity.Policy.DIRECT_HTTP ? direct.getId() : privateRoute.getId());
            choices.setOnCheckedChangeListener((group, id) -> {
                if (id == direct.getId()) chosen[0] = NativeRouteIdentity.Policy.DIRECT_HTTP;
                else if (id == privateRoute.getId()) chosen[0] = NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION;
                else if (id == R.id.archive_child_nym) chosen[0] = NativeRouteIdentity.Policy.NYM_HTTPS;
                else return;
                ViewerPresentation.styleArchiveMessage(messageText, confirmationFor(destination, chosen[0]),
                        destination, glyphFor(chosen[0], zorro));
            });
            final var choiceParams = new android.widget.LinearLayout.LayoutParams(-1, -2);
            choiceParams.topMargin = Math.round(8 * activity.getResources().getDisplayMetrics().density);
            content.addView(choices, choiceParams);
        }
        final var scroll = new android.widget.ScrollView(activity); scroll.addView(content);
        dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.archive_online_question)
                .setView(scroll)
                .setPositiveButton(R.string.archive_open_online, (source, which) -> {
                    if (source != dialog || token != generation || document != selected || !interactive.getAsBoolean()) return;
                    dismiss(); // Consume authorization before launching; duplicate callbacks are stale.
                    if (chosen[0] == NativeRouteIdentity.Policy.NYM_HTTPS && !NymVisitActivity.archiveEntryAvailable(activity)) {
                        Toast.makeText(activity, R.string.nym_start_unavailable, Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (ArchiveChildRoute.permits(destination, chosen[0])) open.accept(destination, chosen[0]);
                })
                .setNegativeButton(android.R.string.cancel, (source, which) -> { if (source == dialog) dismiss(); })
                .setOnCancelListener(source -> { if (source == dialog) dismiss(); })
                .create();
        ScreenCapturePolicy.showDialog(dialog, activity);
        ViewerPresentation.choiceLabel(dialog, policy == NativeRouteIdentity.Policy.I2P_ONLY ? R.string.archive_confirm_choice_i2p : R.string.archive_confirm_choice, R.id.archive_confirm_choice);
        // Both actions use plain labels. The named route and its glyph live in the body.
        // The body scrolls and the decision stays in view (E: under its divider, Open online and Cancel flowing side by side where they fit)
        if (zorro) ViewerPresentation.actionsDivider(dialog);
        ViewerPresentation.pinActions(dialog, null);
        if (zorro) ViewerPresentation.flowActions(dialog);
        ViewerPresentation.compactArchiveDecision(dialog, content);
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) { message.setTextDirection(View.TEXT_DIRECTION_LTR); message.setTextIsSelectable(true); }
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
