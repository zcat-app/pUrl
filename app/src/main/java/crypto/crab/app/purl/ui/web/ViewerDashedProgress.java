package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import crypto.crab.app.purl.R;

/**
 * Zorro's indeterminate progress track (E DESIGN: a dashed track whose dashes travel; "dashed" is E's disabled meaning only when it does
 * not move). It states that work is running and nothing else: no percent, no estimate. The dash phase is a function of elapsed time and is
 * redrawn only while this view is attached, visible and animation is allowed; it stops on detach, hide or window loss and holds its
 * first frame (a still track) when the system's animation scale is off. Accessibility sees a progress bar with no value, so the owner's
 * live headline remains the spoken status.
 */
public final class ViewerDashedProgress extends View {
    private static final float DASH_DP = 14, GAP_DP = 10, HEIGHT_DP = 8, INSET_DP = 4, DASH_HEIGHT_DP = 5, PERIOD_MS = 1200;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), dash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF bounds = new RectF();
    private boolean running;
    private long startedAt;

    public ViewerDashedProgress(Context context) { this(context, null); }

    public ViewerDashedProgress(Context context, AttributeSet attributes) {
        super(context, attributes);
        track.setColor(context.getColor(R.color.e_surface_alt));
        dash.setColor(context.getColor(R.color.e_progress));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    /** True while the dashes are being redrawn over time (attached, visible, animation allowed). */
    boolean animating() { return running; }

    /** The current dash offset in dp within one period (0 while still). */
    float phaseDp() {
        if (!running) return 0;
        final float fraction = ((SystemClock.uptimeMillis() - startedAt) % (long) PERIOD_MS) / PERIOD_MS;
        return fraction * (DASH_DP + GAP_DP);
    }

    private boolean permitted() {
        return isAttachedToWindow() && getWindowVisibility() == VISIBLE && isShown()
                && Settings.Global.getFloat(getContext().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f;
    }

    private void sync() {
        final boolean want = permitted();
        if (want == running) return;
        running = want;
        if (running) { startedAt = SystemClock.uptimeMillis(); postInvalidateOnAnimation(); }
        else invalidate();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); sync(); }
    @Override protected void onDetachedFromWindow() { running = false; super.onDetachedFromWindow(); }
    @Override protected void onVisibilityChanged(View changed, int visibility) { super.onVisibilityChanged(changed, visibility); sync(); }
    @Override protected void onWindowVisibilityChanged(int visibility) { super.onWindowVisibilityChanged(visibility); sync(); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        final float density = getResources().getDisplayMetrics().density;
        setMeasuredDimension(resolveSize(Math.round(240 * density), widthSpec), resolveSize(Math.round(HEIGHT_DP * density), heightSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        final float density = getResources().getDisplayMetrics().density;
        final float h = Math.min(getHeight(), HEIGHT_DP * density);
        bounds.set(0, (getHeight() - h) / 2f, getWidth(), (getHeight() + h) / 2f);
        canvas.drawRoundRect(bounds, h / 2f, h / 2f, track);
        canvas.save();
        clip.reset();
        clip.addRoundRect(bounds, h / 2f, h / 2f, Path.Direction.CW);
        canvas.clipPath(clip);
        final float period = (DASH_DP + GAP_DP) * density, inset = INSET_DP * density, dashHeight = DASH_HEIGHT_DP * density;
        final float top = bounds.centerY() - dashHeight / 2f;
        for (float x = inset - period + phaseDp() * density; x < getWidth() - inset; x += period)
            canvas.drawRect(Math.max(x, inset), top, Math.min(x + DASH_DP * density, getWidth() - inset), top + dashHeight, dash);
        canvas.restore();
        if (running) postInvalidateOnAnimation();
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.ProgressBar.class.getName()); // an indeterminate progress bar: no range, no value
    }
}
