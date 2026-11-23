package crypto.crab.app.purl.ui.web;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import java.util.ArrayList;
import java.util.List;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** The inspection choice is a read-only projection, separate from the debugger's queue decisions. */
final class NymRequestInspection {
    private record Choice(long request, String label, DebugRequestDetails details) { }

    private final WebActivity activity;
    private final boolean zorro;
    private final TextView button;
    private final View response;
    private final TextView method, url, agent, proxy, status, type, length, date;
    private List<Choice> live = List.of();
    private DebugRequestDetails latest;
    private Long selected;
    private boolean latestExplicit;
    private AlertDialog picker;

    NymRequestInspection(WebActivity activity, View root, boolean zorro) {
        this.activity = activity;
        this.zorro = zorro;
        final var request = (LinearLayout) root.findViewById(R.id.request_layout);
        response = root.findViewById(R.id.response_layout);
        final TextView heading = (TextView) request.getChildAt(0);
        heading.setText(R.string.nym_viewer_request_response);
        final var responseParent = (LinearLayout) response.getParent();
        final View responseCard = zorro ? responseParent : (View) responseParent.getParent();
        responseParent.removeView(response);
        responseCard.setVisibility(GONE);
        request.addView(response, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        method = root.findViewById(R.id.request_type);
        url = root.findViewById(R.id.request_url);
        agent = root.findViewById(R.id.request_user_agent);
        proxy = root.findViewById(R.id.request_proxy);
        status = root.findViewById(R.id.response_code);
        type = root.findViewById(R.id.response_type);
        length = root.findViewById(R.id.response_content_length);
        date = root.findViewById(R.id.response_date);
        button = ViewerPresentation.detailsLink(activity, zorro);
        button.setId(R.id.nym_debug_inspect_request);
        button.setText(R.string.nym_viewer_inspect_request);
        button.setMinHeight(Math.round(48 * activity.getResources().getDisplayMetrics().density));
        button.setOnClickListener(view -> open());
        request.addView(button, Math.min(1, request.getChildCount()), new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        refresh();
    }

    void queueChanged(List<RequestDebugger.Pause> queue) {
        final var choices = new ArrayList<Choice>();
        for (final var pause : queue) {
            if (pause.details == null) continue;
            final int phase = pause.sent ? R.string.nym_viewer_phase_response : R.string.nym_viewer_phase_before_send;
            choices.add(new Choice(pause.request, pause.label + " · " + activity.getString(phase), pause.details));
        }
        live = List.copyOf(choices);
        refresh();
    }

    void latest(DebugRequestDetails value) {
        latest = value;
        if (selected == null) refresh();
    }

    void clear() {
        selected = null;
        latestExplicit = false;
        latest = null;
        live = List.of();
        dismiss();
        refresh();
    }

    private void refresh() {
        final Choice chosen = choice(selected);
        final Choice active = chosen != null ? chosen : latestExplicit || live.isEmpty() ? null : live.get(0);
        selected = active == null ? null : active.request();
        button.setEnabled(!live.isEmpty());
        button.setStateDescription(active == null ? activity.getText(R.string.nym_viewer_latest_request) : active.label());
        final DebugRequestDetails details = active == null ? latest : active.details();
        method.setText(details == null ? "—" : details.method());
        url.setText(details == null ? "—" : details.url());
        agent.setText(details == null ? "—" : details.agent());
        proxy.setText(details == null ? "—" : details.proxy());
        final var received = details == null ? null : details.response();
        response.setVisibility(received == null ? GONE : VISIBLE);
        if (received != null) {
            status.setText(received.status());
            type.setText(received.contentType());
            length.setText(received.length());
            date.setText(received.date());
        }
    }

    private Choice choice(Long request) {
        if (request == null) return null;
        for (final var candidate : live) if (candidate.request() == request) return candidate;
        return null;
    }

    private void open() {
        if (live.isEmpty()) return;
        dismiss();
        final var options = live;
        final CharSequence[] labels = new CharSequence[options.size() + 1];
        labels[0] = activity.getText(R.string.nym_viewer_latest_request);
        int checked = 0;
        for (int index = 0; index < options.size(); index++) {
            final var value = options.get(index);
            labels[index + 1] = value.label();
            if (selected != null && value.request() == selected) checked = index + 1;
        }
        picker = new AlertDialog.Builder(activity, zorro ? R.style.E_Dialog_Pinned : R.style.B_Dialog_Pinned)
                .setTitle(R.string.nym_viewer_inspect_request)
                .setSingleChoiceItems(labels, checked, (dialog, index) -> {
                    final Long requested = index == 0 ? null : options.get(index - 1).request();
                    latestExplicit = index == 0;
                    selected = choice(requested) == null ? null : requested;
                    refresh();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        final var dialog = picker;
        picker.setOnDismissListener(ignored -> {
            if (picker == dialog) picker = null;
        });
        ScreenCapturePolicy.showDialog(picker, activity);
    }

    void dismiss() {
        if (picker != null) picker.dismiss();
        picker = null;
    }
}
