package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.webkit.WebView;

import java.util.function.BiConsumer;
import java.util.function.Function;

/** Leaves WebView in charge of the touch stream, including DOM scrolling and selection. */
public final class ViewerWebView extends WebView {
    private Function<ViewerWebView, Object> refreshAnchor;
    private BiConsumer<ViewerWebView, Object> reload;
    private final int slop;
    private final float pullDistance;
    private Object anchor;
    private float downX, downY, fingerTravel;
    private boolean beyondSlop, rootOverscroll;

    public ViewerWebView(Context context) { this(context, null); }

    public ViewerWebView(Context context, AttributeSet attrs) {
        super(context, attrs);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        pullDistance = 72 * getResources().getDisplayMetrics().density;
    }

    void setRefresh(Function<ViewerWebView, Object> anchor, BiConsumer<ViewerWebView, Object> reload) {
        this.refreshAnchor = anchor;
        this.reload = reload;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (refreshAnchor == null) return super.onTouchEvent(event);
        final var action = event.getActionMasked();
        final var x = event.getX();
        final var y = event.getY();
        if (action == MotionEvent.ACTION_DOWN) {
            anchor = event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER && atTop()
                    ? refreshAnchor.apply(this) : null;
            downX = x;
            downY = y;
            fingerTravel = 0;
            beyondSlop = rootOverscroll = false;
        } else if (anchor != null) {
            final float dx = Math.abs(x - downX);
            final float dy = y - downY;
            fingerTravel = dy;
            if (event.getPointerCount() != 1 || !atTop() || action == MotionEvent.ACTION_CANCEL
                    || x < 0 || x >= getWidth() || y < 0 || y >= getHeight()
                    || dx > slop && dy < 2 * dx || dy < -slop
                    || !beyondSlop && event.getEventTime() - event.getDownTime() >= ViewConfiguration.getLongPressTimeout()) {
                anchor = null;
            } else if (dy > slop) {
                beyondSlop = true;
            }
        }
        final boolean handled = super.onTouchEvent(event);
        if (action == MotionEvent.ACTION_UP) {
            final var original = anchor;
            anchor = null;
            if (handled && original != null && rootOverscroll && y - downY >= pullDistance && atTop())
                reload.accept(this, original);
        }
        return handled;
    }

    @Override protected void onOverScrolled(int x, int y, boolean clampedX, boolean clampedY) {
        super.onOverScrolled(x, y, clampedX, clampedY);
        // Observe an early top-edge overscroll from the renderer, not merely a stationary outer view.
        if (anchor != null && beyondSlop && fingerTravel <= pullDistance / 2 && y == 0 && clampedY) rootOverscroll = true;
    }

    void cancelRefresh() { anchor = null; }

    private boolean atTop() { return getScrollY() == 0 && !canScrollVertically(-1); }
}
