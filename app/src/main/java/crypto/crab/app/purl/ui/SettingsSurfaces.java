package crypto.crab.app.purl.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.core.view.ViewCompat;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** Scoped Settings presentation. No preference, route, storage or consent authority. */
final class SettingsSurfaces {
    final AppearanceActivity activity;
    private final Context palette;
    final boolean zorro, dark;
    final int background, panel, ink, muted, primary, outline, stripe, dialogSurface, infoSurface;
    Dialog dialog;
    String modal;
    // A reading position restored into the open dialog. It is state until the owned content has a real viewport and the
    // position has been applied: a save before that layout writes it, not the dialog's own zero offset.
    private Dialog restoredPositionOwner;
    private int restoredPosition;

    SettingsSurfaces(AppearanceActivity activity) {
        this(activity, activity);
    }

    SettingsSurfaces(AppearanceActivity activity, Context palette) {
        this.palette = palette;
        this.activity = activity;
        zorro = activity.presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO;
        dark = activity.presentation().dark();
        background = color(zorro ? R.color.e_paper : R.color.b_bg);
        panel = zorro && !dark ? Color.WHITE : color(zorro ? R.color.e_surface : R.color.b_surface);
        ink = color(zorro ? R.color.e_ink : R.color.b_on_bg);
        muted = color(zorro ? R.color.e_ink_soft : R.color.b_on_surface_variant);
        primary = color(zorro ? R.color.e_ink : R.color.b_primary);
        outline = zorro && !dark ? Color.rgb(64,55,56) : color(zorro ? R.color.e_outline_soft : R.color.b_outline_variant);
        stripe = Color.parseColor(dark ? (zorro ? "#2A2326" : "#1E1F24") : (zorro ? "#F9F9F6" : "#F8F9FC"));
        dialogSurface = Color.parseColor(dark ? (zorro ? "#1B1519" : "#1B1C20") : (zorro ? "#E5E4DF" : "#FFFFFF"));
        infoSurface = Color.parseColor(dark ? (zorro ? "#362D33" : "#292E3C") : (zorro ? "#FFFFFF" : "#F0F2F8"));
    }
    int color(int id) { return palette.getColor(id); }
    int dp(float value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    String str(int id) { return activity.getString(id).trim(); }
    LinearLayout column() { var v = new LinearLayout(activity); v.setOrientation(LinearLayout.VERTICAL); return v; }
    LinearLayout row() { var v = new LinearLayout(activity); v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL); v.setBaselineAligned(false); return v; }
    void add(ViewGroup parent, View child) { parent.addView(child, new ViewGroup.LayoutParams(-1,-2)); }
    void gap(LinearLayout parent, int size) { var v = new View(activity); v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); parent.addView(v,new LinearLayout.LayoutParams(1,dp(size))); }
    GradientDrawable shape(int fill, int stroke, int radius) {
        var d = new GradientDrawable(); d.setColor(fill); d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(zorro ? 1.5f : 1),stroke);
        return d;
    }
    void surface(View view, int fill) {
        surface(view, fill, outline);
    }
    void surface(View view, int fill, int stroke) {
        var front = shape(fill, stroke, zorro ? 6 : 20);
        if (zorro) {
            var layers = new LayerDrawable(new android.graphics.drawable.Drawable[]{shape(color(R.color.e_panel_shadow),0,6), front});
            layers.setLayerInset(0,dp(2),dp(4),0,0); layers.setLayerInset(1,0,0,dp(2),dp(4)); view.setBackground(layers);
        } else view.setBackground(front);
    }
    TextView text(CharSequence value, int sp, boolean bold, int tone) {
        var t = new TextView(activity); t.setText(value); t.setTextSize(sp); t.setTextColor(tone);
        t.setTypeface(Typeface.create("sans-serif",bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER_VERTICAL);
        t.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY); t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        return t;
    }
    TextView heading(int title) {
        var t = text(str(title),zorro ? 18 : 16,true,zorro ? ink : primary); t.setAccessibilityHeading(true);
        if (zorro) t.setTypeface(Typeface.create("serif",Typeface.BOLD_ITALIC));
        t.setPadding(0,dp(8),0,dp(12)); return t;
    }
    LinearLayout group(LinearLayout parent, int title, boolean info) {
        var wrapper = column(); add(parent, wrapper); gap(wrapper,12);
        var box = column(); surface(box,info ? infoSurface : panel); box.setPadding(dp(16),dp(16),dp(16),dp(16));
        var caption=heading(title);caption.setTag("settings.group.heading");
        if (!zorro) add(wrapper,caption);
        add(wrapper,box); if(zorro) add(box,caption); gap(wrapper,6); return box;
    }
    void groupVisible(View contents, boolean visible) {
        ((View)contents.getParent()).setVisibility(visible ? View.VISIBLE : View.GONE);
    }
    TextView paragraph(CharSequence value, boolean secondary) {
        var t = text(value,secondary ? 14 : 16,false,secondary ? muted : ink); t.setPadding(0,dp(8),0,dp(8)); return t;
    }
    ImageButton icon(int drawable, int id, int label, boolean help) {
        var b = new androidx.appcompat.widget.AppCompatImageButton(activity); b.setId(id);
        b.setImageDrawable(androidx.appcompat.content.res.AppCompatResources.getDrawable(activity,drawable).mutate()); b.setImageTintList(ColorStateList.valueOf(primary)); b.setContentDescription(str(label));
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE); b.setMinimumWidth(dp(48)); b.setMinimumHeight(dp(48)); b.setPadding(dp(12),dp(12),dp(12),dp(12));
        if(help) {
            // One bare glyph inside a 28dp face, within a separate 48dp hit target.
            var face = shape(color(zorro ? R.color.e_surface_alt : R.color.b_primary_container),zorro ? outline : 0,zorro ? 5 : 14);
            var inset = new android.graphics.drawable.InsetDrawable(face,dp(10)); b.setBackground(inset); b.setImageResource(R.drawable.settings_help_glyph);
            b.setPadding(dp(15),dp(15),dp(15),dp(15));
        } else b.setBackground(shape(Color.TRANSPARENT,zorro ? outline : 0,zorro ? 24 : 12));
        return b;
    }
    TextView button(int title, boolean filled) {return button(title,filled,panel);}
    TextView button(int title, boolean filled,int fill) {
        var b = new androidx.appcompat.widget.AppCompatButton(activity); b.setText(str(title)); b.setTextSize(16); b.setAllCaps(false);
        b.setTypeface(Typeface.create("sans-serif",Typeface.BOLD)); b.setTextColor(filled && !zorro ? background : primary);
        b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48)); b.setGravity(Gravity.CENTER); b.setPadding(dp(16),dp(12),dp(16),dp(12));
        b.setBackground(shape(filled && !zorro ? primary : fill,zorro ? outline : primary,zorro ? 6 : 28)); return b;
    }
    LinearLayout header(int title, int backId, Runnable back, boolean menu, Runnable openMenu) {
        var h = row(); h.setPadding(dp(12),dp(8),dp(12),dp(8)); h.setMinimumHeight(dp(64));
        h.setBackgroundColor(zorro ? color(R.color.e_header_band) : background);
        var b = icon(zorro ? R.drawable.e_ic_chevron_left : R.drawable.b_ic_arrow_back,backId,R.string.back,false);
        if(zorro)b.setImageTintList(ColorStateList.valueOf(color(R.color.e_on_header_band)));
        h.addView(b,new LinearLayout.LayoutParams(dp(48),dp(48))); b.setOnClickListener(v->back.run());
        var t=text(str(title),24,true,zorro ? color(R.color.e_on_header_band) : primary); t.setAccessibilityHeading(true);
        var p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginStart(dp(10));p.setMarginEnd(dp(8));h.addView(t,p);
        if(menu){var more=icon(R.drawable.b_ic_more_vert,R.id.settings_sections_menu,R.string.settings_section_menu,false);if(zorro){more.setImageTintList(ColorStateList.valueOf(color(R.color.e_on_header_band)));more.setBackground(shape(Color.TRANSPARENT,outline,6));}h.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));more.setOnClickListener(v->openMenu.run());}
        if(zorro){
            var band=new android.graphics.drawable.ColorDrawable(color(R.color.e_header_band));
            var rule=new android.graphics.drawable.ColorDrawable(color(R.color.e_header_rule));
            var layers=new LayerDrawable(new android.graphics.drawable.Drawable[]{band,rule});
            layers.setLayerGravity(1,Gravity.BOTTOM);layers.setLayerHeight(1,dp(3));h.setBackground(layers);
        }
        h.setTag("settings.header");return h;
    }
    ScrollView scroller(LinearLayout body) {
        var scroll=new ScrollView(activity);scroll.setFillViewport(false);scroll.setClipToPadding(false);
        var centered=new LinearLayout(activity){@Override protected void onMeasure(int w,int h){
            int available=MeasureSpec.getSize(w),max=dp(720); View child=getChildAt(0); if(child!=null)child.getLayoutParams().width=Math.min(available,max);super.onMeasure(w,h);
        }};
        centered.setGravity(Gravity.CENTER_HORIZONTAL); centered.addView(body,new LinearLayout.LayoutParams(-1,-2));
        body.setPadding(dp(16),dp(16),dp(16),dp(28));scroll.addView(centered,new ScrollView.LayoutParams(-1,-2));return scroll;
    }
    View withWideRail(View content){
        if(zorro||activity.getResources().getConfiguration().screenWidthDp<600)return content;
        var outer=row();View rail=activity.getLayoutInflater().inflate(R.layout.b_part_rail_settings,outer,false);outer.addView(rail);
        outer.addView(content,new LinearLayout.LayoutParams(0,-1,1));
        // Retain the existing wide navigation and its full-label accommodation.
        int width=dp(96);
        for(int id:new int[]{R.id.nav_clean,R.id.nav_saved,R.id.nav_browse,R.id.nav_library,R.id.nav_settings}){
            if(rail.findViewById(id) instanceof TextView label)width=Math.max(width,Math.round(label.getPaint().measureText(label.getText().toString()))+dp(16));
        }
        if(rail instanceof ViewGroup group&&group.getChildCount()>0)group.getChildAt(0).getLayoutParams().width=width;
        return outer;
    }
    androidx.appcompat.widget.SwitchCompat toggle(int id,int label){
        var toggle=new androidx.appcompat.widget.SwitchCompat(activity);toggle.setId(id);toggle.setSaveEnabled(false);
        toggle.setContentDescription(str(label));toggle.setMinHeight(dp(48));toggle.setSwitchMinWidth(dp(52));
        toggle.setMinimumWidth(dp(52));toggle.setThumbTintList(null);toggle.setTrackTintList(null);toggle.setSplitTrack(false);
        toggle.setThumbDrawable(new SwitchPart(false));toggle.setTrackDrawable(new SwitchPart(true));return toggle;
    }
    private final class SwitchPart extends android.graphics.drawable.Drawable{
        private final boolean track;
        SwitchPart(boolean track){this.track=track;}
        @Override public boolean isStateful(){return true;}
        @Override protected boolean onStateChange(int[] state){invalidateSelf();return true;}
        @Override public int getIntrinsicWidth(){return dp(track?52:22);}
        @Override public int getIntrinsicHeight(){return dp(track?32:22);}
        @Override public boolean getPadding(android.graphics.Rect padding){padding.set(track?dp(4):0,0,track?dp(4):0,0);return track;}
        @Override public void draw(android.graphics.Canvas canvas){
            boolean on=false;for(int state:getState())if(state==android.R.attr.state_checked)on=true;
            var paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);var box=new android.graphics.RectF(getBounds());
            if(!track){float x=box.centerX(),y=box.centerY();box.set(x-dp(11),y-dp(11),x+dp(11),y+dp(11));}
            paint.setColor(track?color(on?(zorro?R.color.e_surface_selected:R.color.b_primary_container):(zorro?R.color.e_surface_alt:R.color.b_surface_container)):(on?primary:muted));
            canvas.drawRoundRect(box,dp(track?16:11),dp(track?16:11),paint);
            if(track){paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(outline);box.inset(dp(.5f),dp(.5f));canvas.drawRoundRect(box,dp(16),dp(16),paint);}
            else if(on){paint.setColor(panel);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1.5f));paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);float x=box.centerX(),y=box.centerY();var check=new android.graphics.Path();check.moveTo(x-dp(5),y);check.lineTo(x-dp(1),y+dp(4));check.lineTo(x+dp(6),y-dp(4));canvas.drawPath(check,paint);}
        }
        @Override public void setAlpha(int alpha){}
        @Override public void setColorFilter(android.graphics.ColorFilter filter){}
        @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
    }
    void divider(LinearLayout parent){
        var line=new View(activity);line.setTag("settings.row.divider");line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);line.setBackgroundColor(outline);
        var params=new LinearLayout.LayoutParams(-1,dp(1));params.setMarginStart(dp(40));parent.addView(line,params);
    }
    void finishRows(LinearLayout parent){if(parent.getChildCount()>0&&"settings.row.divider".equals(parent.getChildAt(parent.getChildCount()-1).getTag()))parent.removeViewAt(parent.getChildCount()-1);}
    RadioButton choice(RadioGroup parent,int id,CharSequence label,int index) {
        var radio=new androidx.appcompat.widget.AppCompatRadioButton(activity);radio.setId(id);radio.setText(label);radio.setTextSize(16);radio.setTextColor(ink);
        radio.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));radio.setGravity(Gravity.CENTER_VERTICAL);
        radio.setButtonTintList(ColorStateList.valueOf(primary));radio.setBackgroundColor(index%2==0 ? stripe : panel);
        radio.setPadding(dp(10),dp(12),dp(16),dp(12));radio.setCompoundDrawablePadding(dp(12));radio.setMinHeight(dp(56));radio.setSaveEnabled(false);
        parent.addView(radio,new RadioGroup.LayoutParams(-1,-2));return radio;
    }
    LinearLayout message(CharSequence value,int portrait,Runnable info) { return message(value,portrait,info,false); }
    LinearLayout message(CharSequence value,int portrait,Runnable info,boolean compact) {
        return message(value,portrait,info,compact,false);
    }
    LinearLayout message(CharSequence value,int portrait,Runnable info,boolean compact,boolean neutral) {
        var message=new SpeechRow(activity,compact,neutral);message.setClipChildren(false);message.setClipToPadding(false);var image=new ImageView(activity);image.setImageResource(portrait);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        message.addView(image,new LinearLayout.LayoutParams(dp(compact?56:72),dp(compact?56:72)));
        var bubble=row();bubble.setPadding(dp(16),dp(16),dp(16),dp(20));
        var t=text(value,16,false,neutral?color(R.color.e_speech_neutral_ink):ink);t.setTag("settings.speech.text");bubble.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        if(info!=null){var help=icon(R.drawable.settings_help_glyph,View.generateViewId(),R.string.settings_section_info,true);
            if(neutral){
                var face=shape(color(R.color.e_speech_neutral_fill),color(R.color.e_speech_neutral_outline),5);
                help.setBackground(new android.graphics.drawable.InsetDrawable(face,dp(10)));
                help.setImageTintList(ColorStateList.valueOf(color(R.color.e_speech_neutral_ink)));
            }
            help.setOnClickListener(v->info.run());bubble.addView(help,new LinearLayout.LayoutParams(dp(48),dp(48)));}
        message.addView(bubble,new LinearLayout.LayoutParams(0,-2,1));message.setPadding(0,0,0,dp(18));return message;
    }
    private final class SpeechRow extends LinearLayout {
        private Boolean previousStack;
        private final boolean compact,neutral;
        SpeechRow(android.content.Context c,boolean compact,boolean neutral){super(c);this.compact=compact;this.neutral=neutral;setGravity(Gravity.CENTER_VERTICAL);setBaselineAligned(false);}
        @Override protected void onMeasure(int w,int h){
            boolean stack=getResources().getConfiguration().fontScale>=1.5f || MeasureSpec.getSize(w)<dp(compact?260:320);
            if(previousStack==null||previousStack!=stack){View bubble=getChildAt(1);bubble.setBackground(new SpeechBubble(stack,neutral?color(R.color.e_speech_neutral_fill):compact?infoSurface:panel,neutral?color(R.color.e_speech_neutral_outline):outline));bubble.setPadding(dp(16),dp(16),dp(16),dp(16));previousStack=stack;}
            setOrientation(stack?VERTICAL:HORIZONTAL);setGravity(stack?Gravity.CENTER_HORIZONTAL:Gravity.CENTER_VERTICAL);
            var p=(LinearLayout.LayoutParams)getChildAt(1).getLayoutParams();p.width=stack?-1:0;p.weight=stack?0:1;p.topMargin=stack?dp(14):0;p.setMarginStart(stack?0:dp(12));p.resolveLayoutDirection(getLayoutDirection());
            super.onMeasure(w,h);
        }
    }
    private final class SpeechBubble extends android.graphics.drawable.Drawable {
        private final boolean stacked;
        private final int fill,outline;
        SpeechBubble(boolean stacked,int fill,int outline){this.stacked=stacked;this.fill=fill;this.outline=outline;}
        @Override public void draw(android.graphics.Canvas canvas){
            var bounds=getBounds();float left=0,top=0;
            var rect=new android.graphics.RectF(left,top,bounds.right,bounds.bottom);
            var paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            paint.setColor(color(R.color.e_panel_shadow));canvas.drawRoundRect(rect.left+dp(2),rect.top+dp(4),rect.right+dp(2),rect.bottom+dp(4),dp(6),dp(6),paint);
            paint.setColor(fill);canvas.drawRoundRect(rect,dp(6),dp(6),paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1.5f));paint.setColor(outline);canvas.drawRoundRect(rect,dp(6),dp(6),paint);
            var tail=new android.graphics.Path();float center=stacked?rect.centerX():rect.centerY();
            if(stacked){tail.moveTo(center-dp(8),rect.top);tail.lineTo(center,-dp(10));tail.lineTo(center+dp(8),rect.top);}
            else{tail.moveTo(rect.left,center-dp(8));tail.lineTo(-dp(9),center);tail.lineTo(rect.left,center+dp(8));}
            paint.setStyle(android.graphics.Paint.Style.FILL);paint.setColor(fill);canvas.drawPath(tail,paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setColor(outline);canvas.drawPath(tail,paint);
        }
        @Override public void setAlpha(int alpha){}
        @Override public void setColorFilter(android.graphics.ColorFilter filter){}
        @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
    }
    void info(String key,int title,int[] headings,CharSequence[] descriptions) {
        var body=column();
        for(int i=0;i<headings.length;i++){
            CharSequence description=descriptions[i];
            if(i==0&&zorro){String s=description.toString();int end=s.indexOf(". ");String lead=end<0?s:s.substring(0,end+1);add(body,message(lead,R.drawable.settings_zorro_calm,null,true,dark));description=end<0?"":s.substring(end+2);}
            if(description.length()>0)add(group(body,headings[i],true),paragraph(description,false));
        }
        show(key,title,body,false,null);
    }
    void show(String key,int title,View body,boolean sheet,Runnable dismissed) {
        dismiss();modal=key;
        // Plain app-owned window: no AlertDialog chrome or second platform scroller around our content.
        var frame=new LinearLayout(activity){@Override protected void onMeasure(int w,int h){
            int limit=Math.max(dp(160),activity.getResources().getDisplayMetrics().heightPixels-dp(64));
            if(MeasureSpec.getMode(h)!=MeasureSpec.UNSPECIFIED)limit=Math.min(limit,MeasureSpec.getSize(h));
            super.onMeasure(w,MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST));
        }};
        frame.setTag("settings.modal.frame");frame.setOrientation(LinearLayout.VERTICAL);surface(frame,dialogSurface);
        var heading=text(str(title),20,true,ink);heading.setAccessibilityHeading(true);heading.setPadding(dp(16),dp(16),dp(16),dp(16));add(frame,heading);
        var content=column();content.setPadding(dp(16),0,dp(16),dp(8));add(content,body);
        var scroll=new ScrollView(activity);scroll.setTag("settings.modal.scroll");scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        frame.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
        var footer=column();footer.setPadding(dp(16),dp(16),dp(16),dp(16));
        var close=button(R.string.close,true,sheet?panel:infoSurface);add(footer,close);add(frame,footer);
        Dialog opened=sheet?new BottomSheetDialog(activity):new Dialog(activity);opened.setTitle(str(title));dialog=opened;
        if(sheet){
            var gutter=new FrameLayout(activity);gutter.setPadding(dp(16),0,dp(16),dp(8));gutter.addView(frame,new FrameLayout.LayoutParams(-1,-2));
            ((BottomSheetDialog)opened).setContentView(gutter);
        }else{opened.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);opened.setContentView(frame);}
        close.setOnClickListener(v->opened.dismiss());
        opened.setOnDismissListener(d->{if(dialog==opened){dialog=null;modal=null;if(restoredPositionOwner==opened)restoredPositionOwner=null;}if(dismissed!=null)dismissed.run();});
        opened.setOnShowListener(d->{
            if(opened.getWindow()!=null){opened.getWindow().setBackgroundDrawableResource(android.R.color.transparent);if(!sheet)opened.getWindow().setLayout(Math.min(activity.getResources().getDisplayMetrics().widthPixels-dp(32),dp(720)),-2);}
            if(sheet){View target=opened.findViewById(com.google.android.material.R.id.design_bottom_sheet);if(target!=null){target.setBackgroundColor(Color.TRANSPARENT);var behavior=com.google.android.material.bottomsheet.BottomSheetBehavior.from(target);behavior.setSkipCollapsed(true);behavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);}}
        });
        ScreenCapturePolicy.showDialog(opened,activity);
    }
    void saveModal(Bundle state,String prefix){
        final Dialog opened = dialog;
        final String modalKey = prefix + "modal";
        final String scrollKey = prefix + "modal.scroll";
        // Dismiss removes the actual window before its listener releases this reference.
        if (opened == null || !opened.isShowing()) {
            state.remove(modalKey);
            state.remove(scrollKey);
            return;
        }
        state.putString(modalKey, modal);
        final View view = opened.getWindow().getDecorView().findViewWithTag("settings.modal.scroll");
        if (view instanceof ScrollView scroll) {
            state.putInt(scrollKey, opened == restoredPositionOwner ? restoredPosition : scroll.getScrollY());
        }
    }
    void restoreModalScroll(int position){
        if(dialog==null||position<=0)return;
        Dialog owner=dialog;View view=owner.getWindow().getDecorView().findViewWithTag("settings.modal.scroll");
        if(!(view instanceof ScrollView scroll))return;
        restoredPositionOwner=owner;restoredPosition=position;
        // Restore once the owned content has a real viewport; no command or preference is replayed. Until then the position
        // stays state (see saveModal).
        scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                if(dialog!=owner){v.removeOnLayoutChangeListener(this);if(restoredPositionOwner==owner)restoredPositionOwner=null;return;}
                if(scroll.getHeight()>0&&scroll.getChildCount()>0&&scroll.getChildAt(0).getHeight()>0){
                    scroll.scrollTo(0,position);v.removeOnLayoutChangeListener(this);if(restoredPositionOwner==owner)restoredPositionOwner=null;
                }
            }
        });
        scroll.requestLayout();
    }
    void dismiss(){if(dialog!=null)dialog.dismiss();}
}
