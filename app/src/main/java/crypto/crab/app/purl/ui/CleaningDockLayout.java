package crypto.crab.app.purl.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Zorro's three circular result actions, with a centred final row when labels require reflow. */
public final class CleaningDockLayout extends ViewGroup {
    private int columns,rowHeight;
    public CleaningDockLayout(Context context,AttributeSet attrs) { super(context,attrs); }
    @Override protected LayoutParams generateDefaultLayoutParams() { return new LayoutParams(-2,-2); }
    @Override public LayoutParams generateLayoutParams(AttributeSet attrs) { return new LayoutParams(getContext(),attrs); }
    @Override protected void onMeasure(int ws,int hs) {
        int width=MeasureSpec.getSize(ws),room=width-getPaddingLeft()-getPaddingRight(),natural=dp(64);
        for(int i=0;i<getChildCount();i++) {
            View child=getChildAt(i);if(child.getVisibility()==GONE)continue;
            if(child instanceof ViewGroup group && group.getChildAt(1) instanceof TextView label) {
                label.setVisibility(VISIBLE);natural=Math.max(natural,(int)Math.ceil(label.getPaint().measureText(label.getText().toString()))+dp(16));
            }
        }
        columns=3;while(columns>1 && columns*natural>room)columns--;
        boolean shortWindow=columns<3 && getResources().getConfiguration().screenHeightDp<600;
        if(shortWindow)columns=3;
        rowHeight=dp(48);
        for(int i=0;i<getChildCount();i++) {
            View child=getChildAt(i);if(shortWindow && child instanceof ViewGroup group)group.getChildAt(1).setVisibility(GONE);
            child.setTooltipText(child.getContentDescription());
            child.measure(MeasureSpec.makeMeasureSpec(room/columns,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));rowHeight=Math.max(rowHeight,child.getMeasuredHeight());
        }
        setMeasuredDimension(resolveSize(width,ws),resolveSize(getPaddingTop()+getPaddingBottom()+((getChildCount()+columns-1)/columns)*rowHeight,hs));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        int room=getWidth()-getPaddingLeft()-getPaddingRight(),cell=room/columns;
        for(int start=0;start<getChildCount();start+=columns) {
            int n=Math.min(columns,getChildCount()-start),left=getPaddingLeft()+(room-n*cell)/2;
            for(int i=0;i<n;i++) {View child=getChildAt(start+i);int x=left+i*cell;if(getLayoutDirection()==LAYOUT_DIRECTION_RTL)x=getWidth()-x-cell;int y=getPaddingTop()+(start/columns)*rowHeight;child.layout(x,y,x+cell,y+rowHeight);}
        }
    }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
