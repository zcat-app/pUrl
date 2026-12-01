package crypto.crab.app.purl.ui.web;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import crypto.crab.app.purl.R;

/** Scroll chevrons for both viewer scroll containers. The status layout and its actions stay with each viewer. */
final class ViewerStatusScrollControls {
    private final FrameLayout frame;
    private final ViewGroup scroller;
    private final ViewGroup items;
    private final boolean zorro;
    private final int ink;
    private final ScrollButton left, right;
    private final Runnable updateButtons = this::updateButtons;

    ViewerStatusScrollControls(ViewGroup scroller, ViewGroup items, boolean zorro, int ink) {
        this.scroller = scroller;
        this.items = items;
        this.zorro = zorro;
        this.ink = ink;
        frame = new FrameLayout(scroller.getContext());
        left = new ScrollButton(-1, R.id.viewer_strip_scroll_left, R.string.viewer_strip_scroll_left);
        right = new ScrollButton(1, R.id.viewer_strip_scroll_right, R.string.viewer_strip_scroll_right);
        frame.addView(scroller, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
        frame.addView(left, new FrameLayout.LayoutParams(targetWidth(), targetWidth(), Gravity.LEFT | Gravity.CENTER_VERTICAL));
        frame.addView(right, new FrameLayout.LayoutParams(targetWidth(), targetWidth(), Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        if (scroller instanceof RecyclerView list) {
            list.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override public void onScrolled(RecyclerView view, int dx, int dy) {
                    refresh();
                }
            });
        } else {
            scroller.setOnScrollChangeListener((view, x, y, oldX, oldY) -> refresh());
            items.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> refresh());
        }
        frame.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> refresh());
    }

    View view() {
        return frame;
    }

    int targetWidth() {
        return dp(48);
    }

    void setVisible(boolean visible) {
        ViewerPresentation.setVisible(frame, visible);
        refresh();
    }

    void refresh() {
        // RecyclerView can report a scroll from inside layout. Changing a GONE sibling
        // there can leave it visible with zero bounds after the current layout pass.
        frame.removeCallbacks(updateButtons);
        if (frame.isInLayout()) frame.post(updateButtons);
        else updateButtons();
    }

    private void updateButtons() {
        final boolean visible = frame.getVisibility() == View.VISIBLE;
        final boolean previous = visible && scroller.canScrollHorizontally(-1);
        final boolean next = visible && scroller.canScrollHorizontally(1);
        left.updateVisibility(previous || next, previous);
        right.updateVisibility(previous || next, next);
    }

    private void scrollStatus(int direction) {
        if (!scroller.canScrollHorizontally(direction)) return;
        // The themed edge buttons mask clipped items without resizing the scrolling row.
        final int clipLeft = Math.max(scroller.getPaddingLeft(), left.isShown() ? left.getWidth() : 0);
        final int clipRight = scroller.getWidth()
                - Math.max(scroller.getPaddingRight(), right.isShown() ? right.getWidth() : 0);
        final int itemOffset = items == scroller ? 0 : items.getLeft() - scroller.getScrollX();
        int distance = Integer.MAX_VALUE;
        for (int i = 0; i < items.getChildCount(); i++) {
            final View item = items.getChildAt(i);
            if (item.getVisibility() != View.VISIBLE) continue;
            final int clipped = direction > 0 ? item.getRight() + itemOffset - clipRight
                    : clipLeft - item.getLeft() - itemOffset;
            if (clipped > 0) distance = Math.min(distance, clipped);
        }

        if (scroller instanceof HorizontalScrollView horizontal) {
            horizontal.smoothScrollBy(direction * (distance == Integer.MAX_VALUE ? dp(8) : distance), 0);
        } else if (scroller instanceof RecyclerView list) {
            if (distance != Integer.MAX_VALUE) {
                list.smoothScrollBy(direction * distance, 0);
                return;
            }
            final var layout = (LinearLayoutManager) list.getLayoutManager();
            final boolean towardEnd = (direction > 0) != (list.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL);
            final int edge = towardEnd ? layout.findLastVisibleItemPosition() : layout.findFirstVisibleItemPosition();
            final int next = edge + (towardEnd ? 1 : -1);
            if (edge != RecyclerView.NO_POSITION && next >= 0 && next < layout.getItemCount()) list.smoothScrollToPosition(next);
        }
    }

    private final class ScrollButton extends AppCompatImageButton {
        private final int direction;
        private boolean tracking, holding;
        private final Runnable repeat = this::repeatScroll;

        ScrollButton(int direction, int id, int label) {
            super(scroller.getContext());
            this.direction = direction;
            setId(id);
            setVisibility(GONE);
            setContentDescription(getResources().getText(label));
            setFocusable(true);
            setScaleType(ImageView.ScaleType.FIT_CENTER);
            setPadding(dp(13), dp(13), dp(13), dp(13));
            setImageResource(direction < 0 ? R.drawable.e_ic_chevron_left : R.drawable.e_ic_chevron_right);
            setImageTintList(ColorStateList.valueOf(ink));

            final var face = new GradientDrawable();
            face.setColor(Color.TRANSPARENT);
            face.setCornerRadius(dp(zorro ? 3 : 16));
            face.setStroke(dp(1), color(R.color.b_outline_variant, R.color.e_outline_soft));
            final var button = new RippleDrawable(ColorStateList.valueOf((ink & 0x00ffffff) | 0x24000000),
                    new InsetDrawable(face, dp(9)), null);
            final var background = new ColorDrawable(color(R.color.b_surface_low, R.color.e_header_band));
            setBackground(new LayerDrawable(new Drawable[]{background, button}));
            setClickable(true);
        }

        @Override public boolean performClick() {
            super.performClick();
            scrollStatus(direction);
            return true;
        }

        void updateVisibility(boolean overflow, boolean available) {
            final int visibility = available ? VISIBLE : overflow ? INVISIBLE : GONE;
            if (getVisibility() == visibility) return;
            if (visibility != VISIBLE) {
                stopTracking();
                if (isFocused()) scroller.requestFocus();
            }
            setVisibility(visibility);
        }

        private void repeatScroll() {
            if (!tracking || !scroller.canScrollHorizontally(direction)) return;
            if (!holding && scroller instanceof RecyclerView list) list.stopScroll();
            holding = true;
            scroller.scrollBy(direction * dp(4), 0);
            if (tracking) postOnAnimation(repeat);
        }

        private void stopTracking() {
            tracking = holding = false;
            removeCallbacks(repeat);
            setPressed(false);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    tracking = true;
                    setPressed(true);
                    postDelayed(repeat, ViewConfiguration.getLongPressTimeout());
                }
                case MotionEvent.ACTION_MOVE -> {
                    if (event.getX() < 0 || event.getX() >= getWidth() || event.getY() < 0 || event.getY() >= getHeight()) {
                        stopTracking();
                    }
                }
                case MotionEvent.ACTION_UP -> {
                    final boolean tap = tracking && !holding;
                    stopTracking();
                    if (tap) performClick();
                }
                case MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> stopTracking();
            }
            return true;
        }

        @Override protected void onDetachedFromWindow() {
            stopTracking();
            super.onDetachedFromWindow();
        }
    }

    private int color(int clear, int comic) {
        return scroller.getContext().getColor(zorro ? comic : clear);
    }

    private int dp(int value) {
        return Math.round(value * scroller.getResources().getDisplayMetrics().density);
    }
}
