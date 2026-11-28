package crypto.crab.app.purl.ui.addressbook;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Seven complete count pairs: two columns where whole words fit, otherwise one. No text scaling. */
public final class SavedCountGrid extends ViewGroup {
    private int columns=1,gap;
    private int[] rowHeights=new int[0];
    public SavedCountGrid(Context context,AttributeSet attributes){super(context,attributes);gap=SavedUi.dp(context,16);}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec);int available=width-getPaddingLeft()-getPaddingRight();int half=(available-gap)/2;columns=2;
        for(int i=0;i<getChildCount();i++){
            ViewGroup item=(ViewGroup)getChildAt(i);TextView label=(TextView)item.getChildAt(0),count=(TextView)item.getChildAt(1);float longest=0;
            for(String word:label.getText().toString().split("\\s+"))longest=Math.max(longest,label.getPaint().measureText(word));
            if(longest+count.getPaint().measureText(count.getText().toString())+gap>half)columns=1;
        }
        rowHeights=new int[(getChildCount()+columns-1)/columns];int cell=columns==2?half:available;
        for(int i=0;i<getChildCount();i++){View child=getChildAt(i);child.measure(MeasureSpec.makeMeasureSpec(cell,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));rowHeights[i/columns]=Math.max(rowHeights[i/columns],child.getMeasuredHeight());}
        int height=getPaddingTop()+getPaddingBottom();for(int h:rowHeights)height+=h;setMeasuredDimension(width,resolveSize(height,heightSpec));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){int y=getPaddingTop(),cell=(getWidth()-getPaddingLeft()-getPaddingRight()-(columns-1)*gap)/columns;boolean rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;for(int i=0;i<getChildCount();i++){int column=i%columns;if(rtl)column=columns-1-column;int x=getPaddingLeft()+column*(cell+gap);View child=getChildAt(i);child.layout(x,y,x+cell,y+rowHeights[i/columns]);if(i%columns==columns-1)y+=rowHeights[i/columns];}}
    @Override protected LayoutParams generateDefaultLayoutParams(){return new LayoutParams(-1,-2);}
    @Override public LayoutParams generateLayoutParams(AttributeSet a){return new LayoutParams(getContext(),a);}
}
