package crypto.crab.app.purl.ui.addressbook;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** Saved-only presentation. Callbacks and data authority stay with their original Activity/coordinator. */
final class SavedUi {
    enum MessageKind {
        NEUTRAL, WARNING, STATUS, LIMIT, EXPORT_ERROR
    }

    private SavedUi() { }
    static int dp(Context c, float value) { return Math.round(value*c.getResources().getDisplayMetrics().density); }
    static boolean z(Context c) { return AppearanceActivity.isZorro(c); }
    static int color(Context c,int attr) { return AppearanceResources.color(c,attr); }
    static LinearLayout column(Context c) {
        var v=new LinearLayout(c);v.setOrientation(LinearLayout.VERTICAL);v.setLayoutParams(new ViewGroup.LayoutParams(-1,-2));return v;
    }
    static TextView text(Context c, CharSequence value, boolean heading) {
        TextView v=(TextView)LayoutInflater.from(c).inflate(AppearanceActivity.skinLayout(c,R.layout.saved_ui_text),null,false);
        v.setText(value);
        if(heading){v.setTextSize(18);v.setTypeface(v.getTypeface(),Typeface.BOLD);v.setAccessibilityHeading(true);}
        return v;
    }
    static MaterialButton button(Context c,int id,int label,boolean primary) {
        MaterialButton v=(MaterialButton)LayoutInflater.from(c).inflate(AppearanceActivity.skinLayout(c,primary?R.layout.saved_ui_button:R.layout.saved_ui_secondary),null,false);
        v.setId(id);v.setText(label);return v;
    }
    static void space(View v,int top,int bottom) {
        var p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(v.getContext(),top);p.bottomMargin=dp(v.getContext(),bottom);v.setLayoutParams(p);
    }
    static void panel(View v, boolean warning) {
        Context c=v.getContext();var bg=new GradientDrawable();bg.setColor(c.getColor(z(c)?R.color.e_surface:warning?R.color.b_warn_container:R.color.b_surface));
        bg.setCornerRadius(dp(c,z(c)?5:16));bg.setStroke(dp(c,z(c)?2:1),c.getColor(z(c)?R.color.e_outline_soft:R.color.b_outline_variant));v.setBackground(bg);v.setPadding(dp(c,16),dp(c,16),dp(c,16),dp(c,16));
    }
    static ImageView art(Context c,int image,int size) {
        ImageView v=new ImageView(c);v.setImageResource(image);v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);v.setLayoutParams(new LinearLayout.LayoutParams(dp(c,size),dp(c,size)));return v;
    }
    static void speech(View bubble, boolean stacked) {
        speech(bubble, stacked, false, MessageKind.NEUTRAL);
    }

    static void statusSpeech(View bubble, boolean stacked) {
        speech(bubble, stacked, false, MessageKind.STATUS);
    }

    private static void speech(View bubble, boolean stacked, boolean centered, MessageKind kind) {
        Context context = bubble.getContext();
        boolean dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        boolean neutralDark = dark && kind == MessageKind.NEUTRAL;
        int fill = context.getColor(switch (kind) {
            case LIMIT -> R.color.e_bubble_limit;
            default -> neutralDark ? R.color.e_speech_neutral_fill : R.color.e_surface;
        });
        int outline = context.getColor(switch (kind) {
            case LIMIT -> R.color.e_bubble_border;
            case EXPORT_ERROR -> R.color.saved_export_error;
            default -> neutralDark ? R.color.e_speech_neutral_outline : R.color.e_outline_soft;
        });
        bubble.setBackground(new Speech(context, stacked, centered, fill, outline));
        bubble.setPadding(dp(context, stacked ? 16 : 28), dp(context, stacked ? 26 : 16),
                dp(context, 16), dp(context, 16));
        if (neutralDark) applySpeechInk(bubble, context.getColor(R.color.e_speech_neutral_ink));
        if (kind == MessageKind.LIMIT) applySpeechInk(bubble, context.getColor(R.color.e_on_bubble));
    }

    private static void applySpeechInk(View view, int ink) {
        if (view instanceof TextView text) text.setTextColor(ink);
        if (view instanceof ImageView image && image.getImageTintList() != null) {
            image.setImageTintList(ColorStateList.valueOf(ink));
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) applySpeechInk(group.getChildAt(i), ink);
        }
    }

    private static final class Speech extends android.graphics.drawable.Drawable {
        final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        final Context c;
        final boolean stacked, centered;
        final int fill, outline;

        Speech(Context context, boolean stacked, boolean centered, int fill, int outline) {
            this.c = context;
            this.stacked = stacked;
            this.centered = centered;
            this.fill = fill;
            this.outline = outline;
        }
        @Override public void draw(android.graphics.Canvas canvas){
            var b=getBounds();float tail=dp(c,10),r=dp(c,5),stroke=dp(c,2),left=b.left+(stacked?stroke:tail),top=b.top+(stacked?tail:stroke),right=b.right-stroke,bottom=b.bottom-stroke;
            var p=new android.graphics.Path();p.moveTo(left+r,top);
            if(stacked){float center=centered?(left+right)/2:left+30;p.lineTo(center-10,top);p.lineTo(center,top-tail);p.lineTo(center+10,top);}
            p.lineTo(right-r,top);p.quadTo(right,top,right,top+r);p.lineTo(right,bottom-r);p.quadTo(right,bottom,right-r,bottom);p.lineTo(left+r,bottom);p.quadTo(left,bottom,left,bottom-r);
            if(!stacked){float y=(top+bottom)/2;p.lineTo(left,y+tail);p.lineTo(left-tail,y);p.lineTo(left,y-tail);}
            p.lineTo(left,top+r);p.quadTo(left,top,left+r,top);p.close();paint.setStyle(android.graphics.Paint.Style.FILL);paint.setColor(fill);canvas.drawPath(p,paint);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(stroke);paint.setColor(outline);canvas.drawPath(p,paint);
        }
        @Override public void setAlpha(int a){paint.setAlpha(a);invalidateSelf();}@Override public void setColorFilter(android.graphics.ColorFilter f){paint.setColorFilter(f);invalidateSelf();}@Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
    }
    private static void exportErrorHeading(LinearLayout bubble, TextView heading) {
        final Context c = heading.getContext();
        final int red = c.getColor(R.color.saved_export_error);
        heading.setTextColor(red);
        // Keep the error cue and title on one heading node in both skins.
        heading.setContentDescription(c.getString(R.string.saved_export_error_heading, heading.getText()));
        if (z(c)) return; // The stop portrait and speech outline already identify this error.
        final var panel = (GradientDrawable) bubble.getBackground().mutate();
        panel.setStroke(dp(c, 1), red);
        final var icon = c.getDrawable(R.drawable.b_ic_error).mutate();
        icon.setTint(red);
        heading.setCompoundDrawablePadding(dp(c, 8));
        heading.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null);
    }

    static View message(Context c,int title,CharSequence body,int portrait,MessageKind kind) {
        var group=column(c);var bubble=column(c);panel(bubble,kind==MessageKind.WARNING);
        boolean stacked=false;
        if(z(c)){
            var row=new LinearLayout(c);row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setOrientation(c.getResources().getConfiguration().fontScale>=1.6f?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
            stacked=row.getOrientation()==LinearLayout.VERTICAL;
            var art=art(c,portrait,88);
            if(stacked)((LinearLayout.LayoutParams)art.getLayoutParams()).gravity=android.view.Gravity.CENTER_HORIZONTAL;
            row.addView(art);
            var p=new LinearLayout.LayoutParams(row.getOrientation()==LinearLayout.HORIZONTAL?0:-1,-2,row.getOrientation()==LinearLayout.HORIZONTAL?1:0);p.setMarginStart(dp(c,row.getOrientation()==LinearLayout.HORIZONTAL?12:0));p.topMargin=dp(c,row.getOrientation()==LinearLayout.VERTICAL?8:0);bubble.setLayoutParams(p);row.addView(bubble);group.addView(row);
        }else group.addView(bubble);
        if (title != 0) {
            final var heading = text(c, c.getString(title), true);
            if (kind == MessageKind.EXPORT_ERROR) exportErrorHeading(bubble, heading);
            else if (z(c)) heading.setTextColor(c.getColor(R.color.e_label_tip));
            bubble.addView(heading);
            space(heading, 0, 8);
        }
        var content=text(c,body,false);content.setTag("saved.message.body");bubble.addView(content);
        if (z(c)) speech(bubble, stacked, stacked, kind);
        return group;
    }
    static LinearLayout choice(Context c, int id,int label,int clearIcon,int portrait,Runnable command) {
        var row=new LinearLayout(c);row.setId(id);row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setPadding(dp(c,12),dp(c,10),dp(c,12),dp(c,10));row.setMinimumHeight(dp(c,64));panel(row,false);
        var icon=art(c,z(c)?portrait:clearIcon,z(c)?64:24);
        if(!z(c))icon.setImageTintList(android.content.res.ColorStateList.valueOf(c.getColor(R.color.b_primary)));row.addView(icon);
        var title=text(c,c.getString(label),false);title.setTextSize(18);title.setTypeface(title.getTypeface(),Typeface.BOLD);if(!z(c))title.setTextColor(c.getColor(R.color.b_primary));title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);var lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMarginStart(dp(c,16));title.setLayoutParams(lp);row.addView(title);
        row.setBackgroundResource(z(c)?R.drawable.e_home_menu_row:R.drawable.saved_menu_row);
        row.setFocusable(true);row.setClickable(true);row.setContentDescription(c.getString(label));ViewCompat.setAccessibilityDelegate(row,new androidx.core.view.AccessibilityDelegateCompat(){@Override public void onInitializeAccessibilityNodeInfo(View host,androidx.core.view.accessibility.AccessibilityNodeInfoCompat info){super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(android.widget.Button.class.getName());}});
        row.setOnClickListener(v->command.run());space(row,8,0);return row;
    }
    /** A refused menu command keeps its explanation and a visible lock, not an active-looking row. */
    static void disableChoice(LinearLayout row, int reason) {
        final Context c=row.getContext();
        final int ink=c.getColor(z(c)?R.color.e_disabled_text:R.color.b_on_disabled);
        row.setEnabled(false);
        row.setStateDescription(c.getString(reason));
        row.setBackgroundResource(z(c)?R.drawable.e_bg_button_disabled:R.drawable.saved_menu_disabled);
        ((TextView)row.getChildAt(1)).setTextColor(ink);
        if (!z(c)) ((ImageView)row.getChildAt(0)).setImageTintList(android.content.res.ColorStateList.valueOf(ink));
        final var lock=art(c,z(c)?R.drawable.e_ic_lock:R.drawable.b_ic_lock,24);
        lock.setImageTintList(android.content.res.ColorStateList.valueOf(ink));
        row.addView(lock);
    }
    static Dialog sheet(AppCompatActivity owner,int title,java.util.function.BiConsumer<LinearLayout,Dialog> populate) {
        var dialog=new BottomSheetDialog(owner);var root=column(owner);root.setBackgroundResource(z(owner)?R.drawable.e_home_menu_background:R.drawable.b_bg_dialog);
        // The comic background has a12dp outer inset. Set padding AFTER the
        // drawable, retaining16dp of space inside its painted border.
        final int side=dp(owner,z(owner)?28:16);
        root.setPadding(side,dp(owner,12),side,dp(owner,16));
        var handle=new View(owner);handle.setBackgroundColor(color(owner,R.attr.purlMuted));var hp=new LinearLayout.LayoutParams(dp(owner,40),dp(owner,4));hp.gravity=android.view.Gravity.CENTER_HORIZONTAL;hp.bottomMargin=dp(owner,12);root.addView(handle,hp);
        var header=text(owner,owner.getString(title),true);if(z(owner))header.setTypeface(android.graphics.Typeface.SERIF,android.graphics.Typeface.BOLD_ITALIC);root.addView(header);space(header,0,12);
        if(z(owner)){var rule=new View(owner);rule.setBackgroundColor(owner.getColor(R.color.e_header_rule));root.addView(rule,new LinearLayout.LayoutParams(-1,dp(owner,1)));}
        var scroll=new ScrollView(owner);scroll.setFillViewport(false);var content=column(owner);scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));populate.accept(content,dialog);
        var close=button(owner,android.R.id.closeButton,R.string.saved_ui_close,true);close.setOnClickListener(v->dialog.dismiss());space(close,12,0);root.addView(close);
        dialog.setContentView(root);ViewCompat.setAccessibilityPaneTitle(root,owner.getString(title));
        dialog.setOnShowListener(d->{var frame=dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);if(frame!=null){var p=frame.getLayoutParams();com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame).setMaxWidth(dp(owner,640));p.height=Math.min(dp(owner,760),Math.round(owner.getResources().getDisplayMetrics().heightPixels*.88f));frame.setLayoutParams(p);com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame).setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);}});
        ScreenCapturePolicy.showDialog(dialog,owner);return dialog;
    }
    /** The approved anchored dropdown, not a second tool sheet. Outside/Back dismiss without changing selection. */
    static Dialog dropdown(AppCompatActivity owner,View anchor,int title,boolean opaqueWindow,java.util.function.BiConsumer<LinearLayout,Dialog> populate){
        var dialog=new Dialog(owner);dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);dialog.setCanceledOnTouchOutside(true);var scroll=new ScrollView(owner);var body=column(owner);panel(body,false);scroll.addView(body);populate.accept(body,dialog);dialog.setContentView(scroll);ViewCompat.setAccessibilityPaneTitle(body,owner.getString(title));
        var visible=new android.graphics.Rect();anchor.getWindowVisibleDisplayFrame(visible);int availableWidth=visible.width()>0?visible.width():owner.getResources().getDisplayMetrics().widthPixels;int availableHeight=visible.height()>0?visible.height():owner.getResources().getDisplayMetrics().heightPixels;
        int width=Math.min(availableWidth-dp(owner,32),Math.max(dp(owner,240),anchor.getWidth()));scroll.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));int[] at=new int[2];anchor.getLocationOnScreen(at);
        var placement=SavedPopupPlacement.choose(scroll.getMeasuredHeight(),availableHeight,Math.max(0,at[1]-visible.top),Math.max(0,visible.bottom-at[1]-anchor.getHeight()));
        var window=dialog.getWindow();
        if (opaqueWindow) {
            var background = body.getBackground();
            body.setBackground(null);
            window.setBackgroundDrawable(background);
        } else {
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
        var lp=window.getAttributes();lp.width=width;lp.height=placement.height();
        if(placement.position()==SavedPopupPlacement.Position.CENTER)lp.gravity=android.view.Gravity.CENTER;
        else {lp.gravity=android.view.Gravity.TOP|android.view.Gravity.LEFT;lp.x=Math.max(0,Math.min(at[0]-visible.left,availableWidth-width));lp.y=placement.position()==SavedPopupPlacement.Position.ABOVE?Math.max(0,at[1]-visible.top-placement.height()):Math.max(0,at[1]+anchor.getHeight()-visible.top);}
        window.setAttributes(lp);dialog.setOnDismissListener(d->{if(anchor.isAttachedToWindow())anchor.requestFocus();});ScreenCapturePolicy.showDialog(dialog,owner);return dialog;
    }
    static Dialog info(AppCompatActivity owner,int title,java.util.function.Consumer<LinearLayout> populate) {
        var dialog=new Dialog(owner);dialog.setTitle(title);var root=column(owner);root.setPadding(dp(owner,16),dp(owner,16),dp(owner,16),dp(owner,16));panel(root,false);
        var heading=text(owner,owner.getString(title),true);root.addView(heading);space(heading,0,16);
        var scroll=new ScrollView(owner);var content=column(owner);scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));populate.accept(content);
        var close=button(owner,android.R.id.closeButton,R.string.saved_ui_close,true);space(close,12,0);root.addView(close);close.setOnClickListener(v->dialog.dismiss());dialog.setContentView(root);
        ScreenCapturePolicy.showDialog(dialog,owner);if(dialog.getWindow()!=null){dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);dialog.getWindow().setLayout(Math.min(dp(owner,560),owner.getResources().getDisplayMetrics().widthPixels-dp(owner,32)),Math.min(dp(owner,740),Math.round(owner.getResources().getDisplayMetrics().heightPixels*.85f)));}return dialog;
    }
}
