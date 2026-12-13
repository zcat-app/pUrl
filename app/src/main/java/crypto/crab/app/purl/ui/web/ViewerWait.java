package crypto.crab.app.purl.ui.web;

import android.text.StaticLayout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.Locale;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorController;

/** Presentation only. Never infer a route milestone or ETA from elapsed time. */
final class ViewerWait {
    private ViewerWait() { }

    static int phase(boolean page, long ms) {
        final int base = ms < 5_000 ? 0 : ms < 15_000 ? 1 : ms < 30_000 ? 2 : ms < 60_000 ? 3 : 4;
        // Keep the existing 25-second slow-site notice between the new phases.
        return page && ms >= ViewerPageState.SLOW_SITE_MS ? base + 1 : base;
    }

    static String clock(long ms) {
        return String.format(Locale.ROOT, "%02d:%02d", ms / 60_000, ms / 1_000 % 60);
    }

    static int torStep(TorController.State engine, boolean verified) {
        if (engine == TorController.State.STARTING) return R.string.wait_tor_start;
        if (engine != TorController.State.READY) return 0;
        return verified ? R.string.wait_tor_viewer : R.string.wait_tor_check;
    }

    static VisitProgressPanel.Stage stage(int step, boolean page) {
        if (page) return VisitProgressPanel.Stage.PAGE;
        if (step == R.string.i2p_check_local) return VisitProgressPanel.Stage.LOCAL;
        if (step == R.string.wait_i2p_viewer || step == R.string.wait_tor_viewer || step == R.string.wait_nym_viewer)
            return VisitProgressPanel.Stage.VIEWER;
        if (step == R.string.wait_i2p_client) return VisitProgressPanel.Stage.CLIENT;
        if (step == R.string.wait_i2p_tunnels) return VisitProgressPanel.Stage.TUNNELS;
        if (step == R.string.wait_i2p_peers || step == R.string.wait_i2p_cached || step == R.string.wait_i2p_check
                || step == R.string.wait_tor_check)
            return VisitProgressPanel.Stage.CONNECTING;
        return VisitProgressPanel.Stage.STARTING;
    }

    static void steps(View root, int message) {
        final TextView steps = root.findViewById(R.id.viewer_wait_steps);
        if (message != 0 && !Integer.valueOf(message).equals(steps.getTag())) {
            // Install after the route-specific status rows have been arranged. Allow
            // large text to scroll without moving Stop or shrinking its touch target.
            if (steps.getTag() == null) {
                final ShareScrollView notices = root.findViewById(R.id.viewer_notices);
                ((ViewGroup) steps.getParent()).removeView(steps);
                ((ViewGroup) notices.getChildAt(0)).addView(steps, 0);
            }
            steps.setText(message);
            steps.setTag(message);
        }
        steps.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
    }

    static void show(View root, boolean page, long elapsedMs, boolean localCheck) {
        root.findViewById(R.id.activity_web_view_loading).setVisibility(View.VISIBLE);
        root.findViewById(R.id.viewer_slow_load).setVisibility(View.VISIBLE);
        root.findViewById(R.id.viewer_wait_line).setVisibility(View.VISIBLE);
        final TextView label = root.findViewById(R.id.viewer_wait_phase);
        final TextView elapsed = root.findViewById(R.id.viewer_wait_elapsed);
        final int source = localCheck ? R.array.i2p_check_phases : page ? R.array.viewer_wait_page : R.array.viewer_wait_route;
        if (label.getTag(R.id.viewer_wait_phase) == null) {
            label.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                if (r - l != oldR - oldL) reserveLines(label);
            });
        }
        if (!Integer.valueOf(source).equals(label.getTag(R.id.viewer_wait_phase))) {
            label.setTag(R.id.viewer_wait_phase, source);
            label.setTag(R.id.viewer_wait_line, root.getResources().getStringArray(source));
            reserveLines(label);
        }
        final int index = localCheck ? elapsedMs < 60_000 ? 0 : 1 : phase(page, elapsedMs);
        final String message = ((String[]) label.getTag(R.id.viewer_wait_line))[index];
        if (!message.contentEquals(label.getText())) label.setText(message);
        final String time = clock(elapsedMs);
        if (!time.contentEquals(elapsed.getText())) elapsed.setText(time);
    }

    // Reserve only what this translation and this font size need, keeping Stop in place.
    private static void reserveLines(TextView label) {
        final int width = label.getWidth() - label.getCompoundPaddingLeft() - label.getCompoundPaddingRight();
        if (width <= 0) return;
        int lines = 1;
        for (String message : (String[]) label.getTag(R.id.viewer_wait_line)) {
            final var layout = StaticLayout.Builder.obtain(message, 0, message.length(), label.getPaint(), width)
                    .setBreakStrategy(label.getBreakStrategy()).setHyphenationFrequency(label.getHyphenationFrequency()).build();
            lines = Math.max(lines, layout.getLineCount());
        }
        if (label.getMinLines() != lines) label.setMinLines(lines);
    }
}
