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
import java.util.function.Consumer;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ViewerDestination;
import crypto.crab.app.purl.utils.DestinationLabels;

/** Main-thread native link intent, tied to one displayed snapshot and foreground dialog. */
final class ArchiveLinksController {
    private final Activity activity;
    private final BooleanSupplier interactive;
    private final Consumer<String> open;
    private final boolean tor;
    private final View links;
    private final TextView status;
    private ArchiveDocument document;
    private AlertDialog dialog;
    private long generation;

    ArchiveLinksController(Activity activity, boolean tor, BooleanSupplier interactive, Consumer<String> open) {
        this(activity,tor,interactive,open,activity.findViewById(R.id.archive_links),activity.findViewById(R.id.archive_links_status));
    }
    ArchiveLinksController(Activity activity,boolean tor,BooleanSupplier interactive,Consumer<String> open,View links,TextView status) {
        this.activity = activity; this.tor = tor; this.interactive = interactive; this.open = open;
        this.links=links;this.status=status;links.setOnClickListener(v -> show());
    }

    void replace(ArchiveDocument next) {
        dismiss(); document = next;
        links.setEnabled(next != null);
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
        if (selected.index.state != ArchiveDocument.IndexState.READY)
            builder.setMessage(stateMessage(selected.index.state));
        else if (selected.index.links.isEmpty()) builder.setMessage(R.string.archive_links_empty);
        else {
            String[] labels = new String[selected.index.links.size()];
            for (int i = 0; i < labels.length; i++) {
                ArchiveDocument.Link link = selected.index.links.get(i);
                labels[i] = DestinationLabels.destination(activity, link.url) + "\n" + link.label + "\n" + link.url;
            }
            var adapter = new ArrayAdapter<String>(activity, android.R.layout.simple_list_item_1, labels) {
                @Override public View getView(int position, View convert, ViewGroup parent) {
                    TextView row = (TextView) super.getView(position, convert, parent);
                    row.setSingleLine(false);
                    row.setEllipsize(null);
                    row.setTextDirection(View.TEXT_DIRECTION_LTR);
                    row.setContentDescription(getItem(position));
                    return row;
                }
            };
            builder.setAdapter(adapter, (source, position) -> {
                if (source == dialog && token == generation && document == selected && interactive.getAsBoolean())
                    confirm(selected, selected.index.links.get(position).url);
            });
        }
        dialog = builder.create();
        ScreenCapturePolicy.showDialog(dialog, activity);
    }

    private void confirm(ArchiveDocument selected, String destination) {
        dismiss();
        final var classification = ViewerDestination.classifyUrl(destination);
        final var policy = ArchiveChildRoute.select(destination, tor);
        if (policy == null) {
            Toast.makeText(activity, classification.kind() == ViewerDestination.Kind.UNSUPPORTED_I2P
                    ? R.string.i2p_visit_destination_refused : R.string.destination_invalid, Toast.LENGTH_LONG).show();
            return;
        }
        final long token = generation;
        final String route = activity.getString(policy == NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION ? R.string.archive_route_tor : R.string.archive_route_direct);
        String confirmation = policy == NativeRouteIdentity.Policy.I2P_ONLY
                ? activity.getString(R.string.archive_i2p_confirmation, destination,
                        activity.getString(R.string.i2p_visit_start), activity.getString(R.string.load_page))
                : activity.getString(R.string.archive_online_confirmation, destination, route);
        if (classification.kind() == ViewerDestination.Kind.ONION
                && !crypto.crab.app.purl.tor.TorController.get(activity.getApplicationContext()).hasStarted())
            confirmation += "\n\n" + activity.getString(R.string.onion_route_confirmation_message, destination)
                    + "\n\n" + activity.getString(R.string.tor_network_privacy_limits);
        dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.archive_online_question)
                .setMessage(confirmation)
                .setPositiveButton(R.string.archive_open_online, (source, which) -> {
                    if (source != dialog || token != generation || document != selected || !interactive.getAsBoolean()) return;
                    dismiss(); // Consume authorization before launching; duplicate callbacks are stale.
                    open.accept(destination);
                })
                .setNegativeButton(android.R.string.cancel, (source, which) -> { if (source == dialog) dismiss(); })
                .setOnCancelListener(source -> { if (source == dialog) dismiss(); })
                .create();
        ScreenCapturePolicy.showDialog(dialog, activity);
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) { message.setTextDirection(View.TEXT_DIRECTION_LTR); message.setTextIsSelectable(true); }
    }
}
