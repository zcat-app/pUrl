package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** A heading aligned to the painted help face; the separate help hit area stays 48dp. */
public final class CleaningSectionHeader extends ViewGroup {
    private int centre;
    public CleaningSectionHeader(Context context,AttributeSet attrs) { super(context,attrs); }
    @Override protected LayoutParams generateDefaultLayoutParams() { return new LayoutParams(-2,-2); }
    @Override public LayoutParams generateLayoutParams(AttributeSet attrs) { return new LayoutParams(getContext(),attrs); }
    @Override protected void onMeasure(int ws,int hs) {
        int width=MeasureSpec.getSize(ws);TextView title=(TextView)getChildAt(0);View help=getChildAt(1);
        title.measure(MeasureSpec.makeMeasureSpec(Math.max(0,width-dp(56)),MeasureSpec.AT_MOST),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
        help.measure(MeasureSpec.makeMeasureSpec(dp(48),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(dp(48),MeasureSpec.EXACTLY));
        Rect reference=new Rect();title.getPaint().getTextBounds("Parametry",0,"Parametry".length(),reference);
        int inkHeight=reference.height();
        if(title.getLayout()!=null && title.getLayout().getLineCount()>1) {
            var textLayout=title.getLayout();String text=title.getText().toString();Rect ink=new Rect();int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
            for(int line=0;line<textLayout.getLineCount();line++){int start=textLayout.getLineStart(line),end=textLayout.getLineEnd(line);if(start==end)continue;title.getPaint().getTextBounds(text,start,end,ink);min=Math.min(min,textLayout.getLineBaseline(line)+ink.top);max=Math.max(max,textLayout.getLineBaseline(line)+ink.bottom);}
            if(min!=Integer.MAX_VALUE)inkHeight=Math.max(inkHeight,max-min);
        }
        centre=Math.max(dp(24),dp(16)+inkHeight/2);
        setMeasuredDimension(resolveSize(width,ws),resolveSize(Math.max(centre+dp(28),title.getMeasuredHeight()+dp(20)),hs));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        TextView title=(TextView)getChildAt(0);View help=getChildAt(1);int x=getLayoutDirection()==LAYOUT_DIRECTION_RTL?dp(56):0;
        title.layout(x,0,x+title.getMeasuredWidth(),title.getMeasuredHeight());
        if(title.getLayout()!=null) {
            var layout=title.getLayout();String text=title.getText().toString();Rect ink=new Rect();int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
            for(int line=0;line<layout.getLineCount();line++) {int start=layout.getLineStart(line),end=layout.getLineEnd(line);if(start==end)continue;title.getPaint().getTextBounds(text,start,end,ink);min=Math.min(min,layout.getLineBaseline(line)+ink.top);max=Math.max(max,layout.getLineBaseline(line)+ink.bottom);}
            if(min!=Integer.MAX_VALUE)title.offsetTopAndBottom(Math.round(centre-title.getCompoundPaddingTop()-(min+max)/2f));
        }
        int hx=getLayoutDirection()==LAYOUT_DIRECTION_RTL?0:getWidth()-dp(48);help.layout(hx,centre-dp(24),hx+dp(48),centre+dp(24));
    }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
