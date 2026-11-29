package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.AppearanceResources;

/** A title, a bounded message scroller, and the warning's own actions. */
final class LibraryWarningDialog extends ViewGroup {
    private final View header;
    private final ScrollView message;
    private final Actions actions;
    final Button close;
    final Button dismiss;

    LibraryWarningDialog(Context context, View header, CharSequence body, boolean canDismiss) {
        super(context);
        this.header=header;
        header.setPadding(dp(14),dp(12),dp(14),dp(12));
        addView(header);
        final var prose=LibraryViews.line(context,body,14,false,false);
        prose.setId(R.id.library_warning_message);
        prose.setPadding(dp(14),dp(13),dp(14),dp(13));
        prose.setLineSpacing(0,1.18f);
        message=new ScrollView(context);
        message.addView(prose,new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        addView(message);
        actions=new Actions(context);
        dismiss=canDismiss?action(R.id.library_warning_dismiss_action,R.string.library_warning_dismiss,false):null;
        close=action(R.id.library_warning_close_action,R.string.close,true);
        if(dismiss!=null)actions.addView(dismiss);
        actions.addView(close);
        addView(actions);
    }

    private Button action(int id,int label,boolean closeAction){
        final Context c=getContext();
        final boolean z=LibraryViews.zorro(c);
        final var button=new Button(c,null,0);
        final var shape=new GradientDrawable();
        shape.setColor(c.getColor(z?(closeAction?R.color.library_warning_paper:R.color.e_surface)
            :closeAction?R.color.b_warn_container:R.color.b_surface));
        shape.setStroke(dp(z?2:1),c.getColor(z?R.color.e_bubble_border:R.color.b_outline));
        shape.setCornerRadius(dp(z?5:10));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),shape,null));
        button.setId(id);
        button.setText(c.getText(label).toString().trim());
        button.setAllCaps(false);
        button.setTextColor(AppearanceResources.color(c,R.attr.purlText));
        button.setTypeface(Typeface.DEFAULT);
        button.setTextSize(14);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(dp(48));
        button.setMinHeight(dp(48));
        button.setPadding(dp(12),dp(4),dp(12),dp(4));
        button.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
        return button;
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec){
        final int width=MeasureSpec.getSize(widthSpec);
        final int full=MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY);
        final int unlimited=MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED);
        header.measure(full,unlimited);
        actions.measure(full,unlimited);
        final int fixed=header.getMeasuredHeight()+actions.getMeasuredHeight()+2*dp(1);
        final int bodyHeight=MeasureSpec.getMode(heightSpec)==MeasureSpec.UNSPECIFIED?unlimited:
            MeasureSpec.makeMeasureSpec(Math.max(0,MeasureSpec.getSize(heightSpec)-fixed),MeasureSpec.AT_MOST);
        message.measure(full,bodyHeight);
        setMeasuredDimension(width,resolveSize(fixed+message.getMeasuredHeight(),heightSpec));
    }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        final int w=r-l;
        int top=header.getMeasuredHeight();
        header.layout(0,0,w,top);
        top+=dp(1);
        final int bottom=top+message.getMeasuredHeight();
        message.layout(0,top,w,bottom);
        actions.layout(0,bottom+dp(1),w,bottom+dp(1)+actions.getMeasuredHeight());
    }

    @Override protected void dispatchDraw(android.graphics.Canvas canvas){
        super.dispatchDraw(canvas);
        final var paint=new android.graphics.Paint();
        paint.setColor(getContext().getColor(LibraryViews.zorro(getContext())?R.color.e_outline_soft:R.color.b_outline_variant));
        for(final int y:new int[]{header.getBottom(),message.getBottom()})
            canvas.drawRect(0,y,getWidth(),y+dp(1),paint);
    }

    private int dp(int value){return LibraryViews.dp(getContext(),value);}

    private final class Actions extends LinearLayout {
        Actions(Context context){
            super(context);
            setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            setBaselineAligned(false);
            setPadding(dp(14),dp(9),dp(14),dp(9));
        }
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            final int available=Math.max(0,MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight());
            final int limit=MeasureSpec.makeMeasureSpec(available,MeasureSpec.AT_MOST);
            final int unconstrained=MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED);
            int requested=0;
            int tallest=0;
            for(int i=0;i<getChildCount();i++){
                final View button=getChildAt(i);
                button.measure(limit,unconstrained);
                requested+=button.getMeasuredWidth();
                tallest=Math.max(tallest,button.getMeasuredHeight());
            }
            final boolean stacked=getChildCount()>1 && requested+dp(8)>available;
            setOrientation(stacked?VERTICAL:HORIZONTAL);
            for(int i=0;i<getChildCount();i++){
                final var lp=(LayoutParams)getChildAt(i).getLayoutParams();
                lp.height=stacked?LayoutParams.WRAP_CONTENT:tallest;
            }
            if(getChildCount()>1){
                final var lp=(LayoutParams)getChildAt(1).getLayoutParams();
                lp.setMarginStart(stacked?0:dp(8));
                lp.resolveLayoutDirection(getLayoutDirection());
                lp.topMargin=stacked?dp(8):0;
            }
            super.onMeasure(widthSpec,heightSpec);
        }
    }
}
