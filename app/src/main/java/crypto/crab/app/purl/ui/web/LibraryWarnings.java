package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.AppearanceResources;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The compact warning row and its focusable titles. Dialog and decision ownership stay with the caller. */
final class LibraryWarnings extends RecyclerView {
    record Card(int title, CharSequence message, boolean dismissible) { }

    private final Cards cards;
    private final boolean single;
    private int rowWidth;
    private int cardWidth;
    private int cardHeight;
    private int retainedScanTitle;
    private View retainedScanStatus;

    LibraryWarnings(Context context, List<Card> visible, boolean single, Consumer<Selection> open) {
        super(context);
        this.single=single;
        setLayoutManager(new LinearLayoutManager(context,HORIZONTAL,false){
            @Override public void measureChildWithMargins(View child,int widthUsed,int heightUsed){
                // A cached holder can survive a resize or another warning being hidden.
                if(!single && child instanceof ViewGroup frame && frame.getChildAt(0) instanceof LinearLayout panel
                        && panel.getTag(R.id.library_warning_title) instanceof Integer title)
                    updatePosition(panel,title);
                final var size=child.getLayoutParams();
                size.width=single?LayoutParams.MATCH_PARENT:cardWidth>0?cardWidth:LayoutParams.WRAP_CONTENT;
                size.height=cardHeight>0?cardHeight:LayoutParams.WRAP_CONTENT;
                super.measureChildWithMargins(child,widthUsed,heightUsed);
            }
        });
        setLayoutParams(LibraryViews.match(context,8));
        setId(R.id.library_warning_row);
        setNestedScrollingEnabled(false);
        setItemAnimator(null);
        if(!single)setHorizontalScrollBarEnabled(true);
        cards=new Cards(visible,open);
        setAdapter(cards);
    }

    record Selection(Card card, View trigger) { }

    void retainScanStatus(int title, View status) {
        retainedScanTitle=title;
        retainedScanStatus=status;
    }

    boolean remove(Card card, View returnFocus) {
        final int position=position(card.title);
        if(position<0)return false;
        cards.items.remove(position);
        cards.notifyItemRemoved(position);
        if(cards.items.isEmpty())setVisibility(GONE);
        if(card.title==retainedScanTitle && retainedScanStatus!=null){
            retainedScanStatus.setVisibility(VISIBLE);
            final View status=retainedScanStatus;
            status.setFocusable(true);
            // Give the previously hidden fact a layout before scrolling to its bounds.
            status.post(()->{
                if(!status.isShown())return;
                status.requestFocus();
                status.requestRectangleOnScreen(new android.graphics.Rect(0,0,status.getWidth(),status.getHeight()),false);
            });
        }else if(returnFocus!=null){
            returnFocus.setFocusable(true);
            returnFocus.requestFocus();
            returnFocus.requestRectangleOnScreen(new android.graphics.Rect(0,0,returnFocus.getWidth(),returnFocus.getHeight()),false);
        }else if(!cards.items.isEmpty()){
            final int next=Math.min(position,cards.items.size()-1);
            focusPosition(next);
        }
        return true;
    }

    void focusCard(int title){
        final int position=position(title);
        if(position>=0)focusPosition(position);
    }

    private int position(int title){
        for(int i=0;i<cards.items.size();i++)if(cards.items.get(i).title==title)return i;
        return -1;
    }

    private void focusPosition(int position){
        scrollToPosition(position);
        post(()->{
            final var holder=findViewHolderForAdapterPosition(position);
            if(holder!=null && holder.itemView instanceof ViewGroup group && group.getChildCount()!=0)
                group.getChildAt(0).requestFocus();
        });
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        final int width=MeasureSpec.getSize(widthSpec);
        if(width!=0 && rowWidth!=width && !cards.items.isEmpty()){
            rowWidth=width;
            cardHeight=0;
            final boolean large=getResources().getConfiguration().fontScale>=1.5f;
            cardWidth=single?width:Math.min(Math.round(width*(large?.84f:.78f)),large?width:LibraryViews.dp(getContext(),288));
            // Show both Library alerts in full where two readable columns fit.
            if(!large && !LibraryViews.zorro(getContext()) && cards.items.size()==2
                    && width>=dp(352) && getTag()==PrivateLibrarySession.WarningScope.LIBRARY)
                cardWidth=(width-2*dp(8))/2;
            final int exact=MeasureSpec.makeMeasureSpec(cardWidth,MeasureSpec.EXACTLY);
            for(final Card data:cards.items){
                final var probe=card(data);
                probe.measure(exact,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                cardHeight=Math.max(cardHeight,probe.getMeasuredHeight());
            }
        }
        // The RecyclerView's cross-axis auto measurement can adopt the available
        // height before it binds its first card. Its measured content already
        // supplies the uniform card height, including large and wrapped labels.
        final int height=cardHeight>0 && !cards.items.isEmpty()
            ?MeasureSpec.makeMeasureSpec(resolveSize(cardHeight+getPaddingTop()+getPaddingBottom(),heightSpec),MeasureSpec.EXACTLY)
            :heightSpec;
        super.onMeasure(widthSpec,height);
    }

    private LinearLayout card(Card value) {
        final Context c=getContext();
        final boolean z=LibraryViews.zorro(c);
        final int ink=AppearanceResources.color(c,R.attr.purlText);
        final int color=z?ink:c.getColor(R.color.b_on_warn_container);
        final var panel=new LinearLayout(c);
        final boolean large=getResources().getConfiguration().fontScale>=1.5f;
        final boolean sideBySide=single && !large;
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(dp(large?9:z?10:12),dp(7),dp(large?9:z?10:12),dp(7));
        panel.setMinimumHeight(dp(48));
        panel.setMinimumWidth(dp(48));
        panel.setFocusable(true);
        final var shape=new GradientDrawable();
        shape.setColor(c.getColor(z?R.color.library_warning_paper:R.color.b_warn_container));
        shape.setCornerRadius(dp(z?5:13));
        shape.setStroke(dp(z?2:1),c.getColor(z?R.color.e_outline:R.color.library_warning_utility_border));
        panel.setBackground(new RippleDrawable(ColorStateList.valueOf(color&0x22ffffff),shape,null));
        final var icon=warningIcon(c);
        final int iconSize=dp(large?24:20);
        final var iconParams=new LinearLayout.LayoutParams(iconSize,iconSize);
        if(!sideBySide){
            iconParams.gravity=Gravity.TOP;
            iconParams.topMargin=dp(large?7:1);
        }
        panel.addView(icon,iconParams);
        final var label=new LinearLayout(c);
        label.setOrientation(sideBySide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        label.setGravity(Gravity.CENTER_VERTICAL);
        final var lp=new LinearLayout.LayoutParams(0,LayoutParams.WRAP_CONTENT,1);
        lp.gravity=sideBySide?Gravity.CENTER_VERTICAL:Gravity.TOP;
        lp.setMarginStart(dp(large?7:z?8:9));
        panel.addView(label,lp);
        final var title=LibraryViews.line(c,c.getText(value.title),z?16:14,true,false);
        title.setTextColor(color);
        if(z)title.setTypeface(Typeface.create("serif",Typeface.BOLD_ITALIC));
        final var detail=LibraryViews.line(c,c.getText(R.string.library_warning_details),14,false,false);
        detail.setTextColor(color);
        detail.setPaintFlags(detail.getPaintFlags()|android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        label.addView(title,new LinearLayout.LayoutParams(sideBySide?0:LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT,sideBySide?1:0));
        if(single)label.addView(detail,new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
        else{
            final var links=new LinearLayout(c);
            links.setGravity(Gravity.CENTER_VERTICAL);
            links.setBaselineAligned(false);
            links.addView(detail,new LinearLayout.LayoutParams(0,LayoutParams.WRAP_CONTENT,1));
            final var counter=LibraryViews.line(c,"",14,false,false);
            counter.setId(R.id.library_warning_position);
            counter.setTextColor(color);
            counter.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            final var countParams=new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
            countParams.setMarginStart(dp(6));
            links.addView(counter,countParams);
            label.addView(links,new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
            updatePosition(panel,value.title);
        }
        panel.setContentDescription(c.getString(R.string.library_warning_action,c.getText(value.title),c.getText(R.string.library_warning_details)));
        panel.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        return panel;
    }

    private void updatePosition(LinearLayout panel,int title){
        final TextView counter=panel.findViewById(R.id.library_warning_position);
        final int count=cards.items.size();
        final int index=position(title);
        final boolean overflow=index>=0 && count>1 && (cardWidth+dp(8))*count>rowWidth;
        if(!overflow){
            counter.setVisibility(GONE);
            if(panel.getStateDescription()!=null){
                panel.setStateDescription(null);
                counter.setText("");
            }
            return;
        }
        counter.setVisibility(VISIBLE);
        final String text=getContext().getString(R.string.library_warning_position,index+1,count);
        if(!text.contentEquals(counter.getText())){
            counter.setText(text);
            panel.setStateDescription(getContext().getString(R.string.library_warning_position_spoken,index+1,count));
        }
    }

    static ImageView warningIcon(Context c) {
        final var icon=new ImageView(c);
        final boolean z=LibraryViews.zorro(c);
        icon.setImageResource(z?R.drawable.e_ic_warning:R.drawable.b_ic_warning);
        icon.setImageTintList(c.getColorStateList(z?R.color.library_warning_ink_icon:R.color.b_on_warn_container));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    private int dp(int value){return LibraryViews.dp(getContext(),value);}

    private final class Cards extends Adapter<Cards.Holder> {
        final List<Card> items;
        final Consumer<Selection> open;
        Cards(List<Card> visible,Consumer<Selection> open){items=new ArrayList<>(visible);this.open=open;}
        final class Holder extends ViewHolder {
            final android.widget.FrameLayout root;
            Holder(android.widget.FrameLayout root){super(root);this.root=root;}
        }
        @Override public Holder onCreateViewHolder(ViewGroup parent,int type){
            return new Holder(new android.widget.FrameLayout(getContext()));
        }
        @Override public void onBindViewHolder(Holder holder,int position){
            final Card value=items.get(position);
            final var params=new RecyclerView.LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
            if(!single)params.setMarginEnd(dp(8));
            holder.root.setLayoutParams(params);
            holder.root.removeAllViews();
            final var displayed=card(value);
            holder.root.addView(displayed,new android.widget.FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
            displayed.setTag(R.id.library_warning_title,value.title);
            displayed.setOnClickListener(v->{
                final int bound=holder.getBindingAdapterPosition();
                if(bound!=NO_POSITION && items.get(bound)==value && v.isAttachedToWindow())open.accept(new Selection(value,v));
            });
        }
        @Override public int getItemCount(){return items.size();}
    }
}
