package crypto.crab.app.purl.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import java.util.ArrayList;

/** Equal peer actions, reflowed from their complete measured labels rather than reduced text. */
public class CleaningActionsLayout extends ViewGroup {
    private final ArrayList<View> visible = new ArrayList<>();
    private final ArrayList<Integer> heights = new ArrayList<>();
    private int columns;
    public CleaningActionsLayout(Context context, AttributeSet attributes) { super(context, attributes); }
    @Override protected LayoutParams generateDefaultLayoutParams() { return new MarginLayoutParams(-2,-2); }
    @Override public LayoutParams generateLayoutParams(AttributeSet attrs) { return new MarginLayoutParams(getContext(),attrs); }
    @Override protected LayoutParams generateLayoutParams(LayoutParams value) { return new MarginLayoutParams(value); }
    @Override protected boolean checkLayoutParams(LayoutParams value) { return value instanceof MarginLayoutParams; }
    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        visible.clear(); heights.clear();
        int width=MeasureSpec.getSize(widthSpec), room=Math.max(0,width-getPaddingLeft()-getPaddingRight()), natural=dp(48);
        for(int i=0;i<getChildCount();i++) {
            View child=getChildAt(i); if(child.getVisibility()==GONE) continue;
            visible.add(child); child.measure(MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
            natural=Math.max(natural,child.getMeasuredWidth());
        }
        columns=Math.max(1,visible.size());
        while(columns>1 && columns*natural+(columns-1)*dp(8)>room) columns--;
        int total=0;
        for(int start=0;start<visible.size();start+=columns) {
            int n=Math.min(columns,visible.size()-start), cell=(room-(n-1)*dp(8))/n, row=dp(48);
            for(int i=0;i<n;i++) { View child=visible.get(start+i); child.measure(MeasureSpec.makeMeasureSpec(cell,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED)); row=Math.max(row,child.getMeasuredHeight()); }
            for(int i=0;i<n;i++) visible.get(start+i).measure(MeasureSpec.makeMeasureSpec(cell,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(row,MeasureSpec.EXACTLY));
            heights.add(row);total+=row+(start==0?0:dp(8));
        }
        setMeasuredDimension(resolveSize(width,widthSpec),resolveSize(total+getPaddingTop()+getPaddingBottom(),heightSpec));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        int top=getPaddingTop(),row=0;
        for(int start=0;start<visible.size();start+=columns) {
            int n=Math.min(columns,visible.size()-start),x=getPaddingLeft();
            for(int i=0;i<n;i++) { View child=visible.get(start+i);int left=getLayoutDirection()==LAYOUT_DIRECTION_RTL?getWidth()-x-child.getMeasuredWidth():x;child.layout(left,top,left+child.getMeasuredWidth(),top+child.getMeasuredHeight());x+=child.getMeasuredWidth()+dp(8); }
            top+=heights.get(row++)+dp(8);
        }
    }
    protected final int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
