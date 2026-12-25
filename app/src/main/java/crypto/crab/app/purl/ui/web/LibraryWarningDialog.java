package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;

/** A title, a bounded message scroller, and the warning's own actions. */
final class LibraryWarningDialog extends LinearLayout {
    private final View header;
    private final ScrollView message;
    private final Actions actions;
    private final LinearLayout scrollContent;
    private final View prose;
    private final View above,below;
    private enum Mode { BODY, HEADING_AND_BODY, ALL }
    private Mode mode;
    final Button close;
    final Button dismiss;

    LibraryWarningDialog(Context context, View header, CharSequence body, boolean canDismiss) {
        super(context);
        setOrientation(VERTICAL);
        scrollContent=new LinearLayout(context);
        scrollContent.setOrientation(VERTICAL);
        above=divider(context);
        below=divider(context);
        this.header=header;
        header.setPadding(dp(14),dp(12),dp(14),dp(12));
        final var text=LibraryViews.line(context,body,14,false,false);
        text.setId(R.id.library_warning_message);
        text.setPadding(dp(14),dp(13),dp(14),dp(13));
        text.setLineSpacing(0,1.18f);
        prose=text;
        message=new ScrollView(context);
        message.addView(scrollContent,new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        actions=new Actions(context);
        dismiss=canDismiss?action(R.id.library_warning_dismiss_action,R.string.live_limit_hide_warning,false):null;
        close=action(R.id.library_warning_close_action,canDismiss?R.string.live_limit_close_details:R.string.close,true);
        if(dismiss!=null)actions.addView(dismiss);
        actions.addView(close);
        arrange(Mode.BODY);
    }

    private Button action(int id,int label,boolean closeAction){
        final Context c=getContext();
        final boolean z=LibraryViews.zorro(c);
        final int style=z?(closeAction?R.style.E_ThemeOverlay_Btn_Primary:R.style.E_ThemeOverlay_Btn_Outlined)
                :(closeAction?R.style.B_ThemeOverlay_BtnFilled:R.style.B_ThemeOverlay_BtnOutlined);
        final var button=new MaterialButton(new ContextThemeWrapper(c,style));
        button.setId(id);
        button.setText(label);
        button.setSingleLine(false);
        button.setEllipsize(null);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(dp(48));
        button.setMinHeight(dp(48));
        button.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
        return button;
    }

    private View divider(Context context){
        final var rule=new View(context);
        rule.setBackgroundColor(context.getColor(LibraryViews.zorro(context)?R.color.e_outline_soft:R.color.b_outline_variant));
        rule.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT,dp(1)));
        return rule;
    }

    // One scroll owner. Keep the same controls and listeners when the viewport changes.
    private void arrange(Mode next){
        if(mode==next)return;
        mode=next;
        removeAllViews();
        scrollContent.removeAllViews();
        final LinearLayout heading=mode==Mode.BODY?this:scrollContent;
        heading.addView(header,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        heading.addView(above);
        scrollContent.addView(prose,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        addView(message,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        final LinearLayout footer=mode==Mode.ALL?scrollContent:this;
        footer.addView(below);
        footer.addView(actions,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        message.scrollTo(0,0);
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec){
        final int full=MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthSpec),MeasureSpec.EXACTLY);
        final int unlimited=MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED);
        header.measure(full,unlimited);
        actions.measure(full,unlimited);
        final int footer=actions.getMeasuredHeight()+dp(1);
        final int fixed=header.getMeasuredHeight()+dp(1)+footer;
        final boolean bounded=MeasureSpec.getMode(heightSpec)!=MeasureSpec.UNSPECIFIED;
        final int height=MeasureSpec.getSize(heightSpec);
        // Keep space for readable prose. Unpin the actions only if even the footer
        // alone would consume the useful viewport (e.g. large type in landscape).
        arrange(!bounded || height>=fixed+dp(96)?Mode.BODY:
                height>=footer+dp(96)?Mode.HEADING_AND_BODY:Mode.ALL);
        final int reserved=switch(mode){
            case BODY -> fixed;
            case HEADING_AND_BODY -> footer;
            case ALL -> 0;
        };
        message.measure(full,bounded?MeasureSpec.makeMeasureSpec(height-reserved,MeasureSpec.AT_MOST):unlimited);
        message.getLayoutParams().height=message.getMeasuredHeight();
        super.onMeasure(full,heightSpec);
    }

    private int dp(int value){return LibraryViews.dp(getContext(),value);}

    private final class Actions extends LinearLayout {
        Actions(Context context){
            super(context);
            setGravity(Gravity.CENTER);
            setBaselineAligned(false);
            final int vertical=dp(14);
            setPadding(dp(14),vertical,dp(14),vertical);
        }
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            final int available=Math.max(0,MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight());
            final int limit=MeasureSpec.makeMeasureSpec(available,MeasureSpec.AT_MOST);
            final int unconstrained=MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED);
            int widest=0;
            int tallest=0;
            for(int i=0;i<getChildCount();i++){
                final View button=getChildAt(i);
                button.measure(limit,unconstrained);
                widest=Math.max(widest,button.getMeasuredWidth());
                tallest=Math.max(tallest,button.getMeasuredHeight());
            }
            final int gap=dp(12);
            final boolean stacked=getChildCount()>1 && 2*widest+gap>available;
            setOrientation(stacked?VERTICAL:HORIZONTAL);
            for(int i=0;i<getChildCount();i++){
                final var lp=(LayoutParams)getChildAt(i).getLayoutParams();
                lp.width=stacked?LayoutParams.MATCH_PARENT:getChildCount()==1?LayoutParams.WRAP_CONTENT:(available-gap)/2;
                lp.height=stacked?LayoutParams.WRAP_CONTENT:tallest;
            }
            if(getChildCount()>1){
                final var lp=(LayoutParams)getChildAt(1).getLayoutParams();
                lp.setMarginStart(stacked?0:gap);
                lp.resolveLayoutDirection(getLayoutDirection());
                lp.topMargin=stacked?gap:0;
            }
            super.onMeasure(widthSpec,heightSpec);
        }
    }
}
