package crypto.crab.app.purl.ui.addressbook;

import android.content.Context;
import android.util.AttributeSet;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Keep topic and timestamp apart; use two complete rows when the actual text cannot fit. */
public final class SavedMetadataLayout extends LinearLayout {
    public SavedMetadataLayout(Context context,AttributeSet attributes){super(context,attributes);}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight();int gap=SavedUi.dp(getContext(),12);float wanted=gap;
        for(int i=0;i<getChildCount();i++){TextView text=(TextView)getChildAt(i);wanted+=android.text.Layout.getDesiredWidth(text.getText(),text.getPaint())+text.getCompoundPaddingLeft()+text.getCompoundPaddingRight();}
        boolean beside=wanted<=width;setOrientation(beside?HORIZONTAL:VERTICAL);
        for(int i=0;i<getChildCount();i++){
            TextView text=(TextView)getChildAt(i);LayoutParams params=(LayoutParams)text.getLayoutParams();int targetWidth=beside?(i==0?0:ViewGroup.LayoutParams.WRAP_CONTENT):ViewGroup.LayoutParams.MATCH_PARENT;float weight=beside&&i==0?1:0;int start=beside&&i>0?gap:0;int top=!beside&&i>0?SavedUi.dp(getContext(),4):0;
            if(params.width!=targetWidth||params.weight!=weight||params.getMarginStart()!=start||params.topMargin!=top){params.width=targetWidth;params.weight=weight;params.setMarginStart(start);params.topMargin=top;text.setLayoutParams(params);}
            text.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
        }
        super.onMeasure(widthSpec,heightSpec);
    }
}
