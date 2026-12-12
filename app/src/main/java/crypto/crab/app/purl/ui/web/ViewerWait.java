package crypto.crab.app.purl.ui.web;

import android.text.StaticLayout;
import android.view.View;
import android.widget.TextView;

import java.util.Locale;

import crypto.crab.app.purl.R;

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

    static void show(View root, boolean page, long elapsedMs) {
        root.findViewById(R.id.activity_web_view_loading).setVisibility(View.VISIBLE);
        root.findViewById(R.id.viewer_slow_load).setVisibility(View.VISIBLE);
        root.findViewById(R.id.viewer_wait_line).setVisibility(View.VISIBLE);
        final TextView label = root.findViewById(R.id.viewer_wait_phase);
        final TextView elapsed = root.findViewById(R.id.viewer_wait_elapsed);
        final int source = page ? R.array.viewer_wait_page : R.array.viewer_wait_route;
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
        final String message = ((String[]) label.getTag(R.id.viewer_wait_line))[phase(page, elapsedMs)];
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
