package crypto.crab.app.purl.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import crypto.crab.app.purl.R;

/** Original mascot and speech bubble: choose the shorter readable composition at the actual width. */
public final class CleaningTipLayout extends ViewGroup {
    private boolean stacked;
    public CleaningTipLayout(Context context,AttributeSet attrs) { super(context,attrs); }
    @Override protected LayoutParams generateDefaultLayoutParams() { return new LayoutParams(-2,-2); }
    @Override public LayoutParams generateLayoutParams(AttributeSet attrs) { return new LayoutParams(getContext(),attrs); }
    @Override protected void onMeasure(int ws,int hs) {
        int width=MeasureSpec.getSize(ws);View art=getChildAt(0),bubble=getChildAt(1);int size=dp(84),gap=dp(12);
        art.measure(MeasureSpec.makeMeasureSpec(size,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(size,MeasureSpec.EXACTLY));
        bubble.measure(MeasureSpec.makeMeasureSpec(Math.max(0,width-size-gap),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));int side=Math.max(size,bubble.getMeasuredHeight());
        bubble.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));int stack=size+gap+bubble.getMeasuredHeight();
        // Keep an adequately wide reading column as text grows; the approved phone200 composition is stacked.
        stacked=stack<side || width-size-gap<dp(180)*getResources().getConfiguration().fontScale;
        int background=stacked?R.drawable.e_clean_tip_up:R.drawable.e_clean_tip_side;
        if(!Integer.valueOf(background).equals(bubble.getTag(R.id.clean_tip_background))) {bubble.setBackgroundResource(background);bubble.setTag(R.id.clean_tip_background,background);}
        bubble.measure(MeasureSpec.makeMeasureSpec(stacked?width:Math.max(0,width-size-gap),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
        int height=stacked?size+gap+bubble.getMeasuredHeight():Math.max(size,bubble.getMeasuredHeight());
        setMeasuredDimension(resolveSize(width,ws),resolveSize(height,hs));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        View art=getChildAt(0),bubble=getChildAt(1);int size=art.getMeasuredWidth(),height=getHeight();
        if(stacked) {int x=(getWidth()-size)/2;art.layout(x,0,x+size,size);bubble.layout(0,size+dp(12),getWidth(),height);}
        else {int x=getLayoutDirection()==LAYOUT_DIRECTION_RTL?getWidth()-size:0;art.layout(x,(height-size)/2,x+size,(height+size)/2);int bx=getLayoutDirection()==LAYOUT_DIRECTION_RTL?0:size+dp(12);bubble.layout(bx,(height-bubble.getMeasuredHeight())/2,bx+bubble.getMeasuredWidth(),(height+bubble.getMeasuredHeight())/2);}
    }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
