package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.drawable.Drawable;
import crypto.crab.app.purl.R;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Places the same illustration above prose when they cannot share a useful reading width. */
public final class ResponsiveIllustrationRow extends LinearLayout {
    private final int stackedProseBackground;
    private final boolean centerStackedProse;
    private final boolean useProseInsets;
    private Drawable sideBackground;
    private int sideTopPadding;
    private int sideBottomPadding;
    private int stackedProseTopInset;
    private int stackedProseBottomInset;
    private boolean capturedBackground;
    private Boolean backgroundStacked;
    public ResponsiveIllustrationRow(Context context, AttributeSet attrs) {
        super(context, attrs);
        centerStackedProse=true;
        useProseInsets=false;
        final var values=context.obtainStyledAttributes(attrs,R.styleable.ResponsiveIllustrationRow);
        try {
            stackedProseBackground = values.getResourceId(R.styleable.ResponsiveIllustrationRow_stackedProseBackground, 0);
            stackedProseTopInset = values.getDimensionPixelSize(R.styleable.ResponsiveIllustrationRow_stackedProseTopInset, 0);
        }
        finally {values.recycle();}
    }
    public ResponsiveIllustrationRow(Context context, int stackedProseBackground, boolean centerStackedProse) {
        super(context);
        this.stackedProseBackground=stackedProseBackground;
        this.centerStackedProse=centerStackedProse;
        useProseInsets=true;
    }
    /** Additional inset for the body of a top-tailed speech bubble. */
    public void setStackedProseTopInset(int inset) {
        setStackedProseInsets(inset,0);
    }
    public void setStackedProseInsets(int top,int bottom) {
        stackedProseTopInset=top;
        stackedProseBottomInset=bottom;
        backgroundStacked=null;
        requestLayout();
    }
    /** Opt-in speech panels switch their backdrop when the portrait is above the text. */
    private void proseBackground(TextView text,boolean stacked) {
        if(stackedProseBackground==0)return;
        if(!capturedBackground){
            sideBackground=text.getBackground();
            sideTopPadding=text.getPaddingTop();
            sideBottomPadding=text.getPaddingBottom();
            capturedBackground=true;
        }
        if(backgroundStacked!=null&&backgroundStacked==stacked)return;
        int start=text.getPaddingStart(),end=text.getPaddingEnd();
        text.setBackground(stacked?getContext().getDrawable(stackedProseBackground):sideBackground);
        text.setPaddingRelative(start,sideTopPadding+(stacked?stackedProseTopInset:0),end,
                sideBottomPadding+(stacked?stackedProseBottomInset:0));
        backgroundStacked=stacked;
    }
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if(getChildCount()==2 && getChildAt(1) instanceof TextView text) {
            View picture=getChildAt(0);
            int gap=Math.round(12*getResources().getDisplayMetrics().density);
            float word=0;
            for(String value:text.getText().toString().split("\\s+")) word=Math.max(word,android.text.Layout.getDesiredWidth(value,text.getPaint()));
            int imageWidth=Math.max(picture.getLayoutParams().width,picture.getMeasuredWidth());
            final int proseWidth=MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight()-imageWidth-gap
                -(useProseInsets?text.getPaddingLeft()+text.getPaddingRight():0);
            boolean stack=proseWidth<Math.max(word,12*text.getTextSize());
            proseBackground(text,stack);
            setOrientation(stack?VERTICAL:HORIZONTAL);
            setGravity(stack?Gravity.CENTER_HORIZONTAL:Gravity.CENTER_VERTICAL);
            text.setTextAlignment(stack && centerStackedProse?TEXT_ALIGNMENT_CENTER:TEXT_ALIGNMENT_VIEW_START);
            LayoutParams params=(LayoutParams)text.getLayoutParams();
            params.width=stack?-1:0;params.weight=stack?0:1;
            params.setMarginStart(stack?0:gap);params.topMargin=stack?gap:0;
            // The child may already have resolved its XML start margin during an earlier
            // horizontal measure. Re-resolve after changing it so a full-width stacked
            // panel does not keep that old absolute margin and clip its outer border.
            params.resolveLayoutDirection(getLayoutDirection());
        }
        super.onMeasure(widthSpec,heightSpec);
    }
}
