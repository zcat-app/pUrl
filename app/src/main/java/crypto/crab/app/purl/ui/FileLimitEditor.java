package crypto.crab.app.purl.ui;

import android.content.DialogInterface;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.live.LiveFilePolicy;
import crypto.crab.app.purl.utils.AppearanceResources;

/** Shared protected-dialog contents and validation. Each screen keeps its own save lifecycle. */
public final class FileLimitEditor {
    private final AlertDialog dialog;
    private final EditText input;
    private final TextView feedback;
    private final TextView validation;
    private final android.content.res.ColorStateList normalTint;

    public FileLimitEditor(AppearanceActivity activity, AlertDialog.Builder builder, String text) {
        final var ui=new SettingsSurfaces(activity);
        final float density=activity.getResources().getDisplayMetrics().density;
        final var body=new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0,ui.dp(4),0,ui.dp(4));
        input=new EditText(activity);
        input.setId(R.id.live_limit_value);
        normalTint=input.getBackgroundTintList();
        input.setSingleLine(true);
        input.setMinHeight(Math.round(48*density));
        // Hint only. DigitsKeyListener would silently turn a paste like "1x2" into "12".
        input.setRawInputType(InputType.TYPE_CLASS_NUMBER);
        // Keep invalid input editable, but never accept just the prefix of a large paste.
        input.setFilters(new InputFilter[]{(source,start,end,dest,from,to)->
                end-start>64-(dest.length()-(to-from))?dest.subSequence(from,to):null});
        input.setContentDescription(activity.getText(R.string.size_file_input));
        input.setPadding(0,input.getPaddingTop(),0,input.getPaddingBottom());
        input.setText(text);
        feedback=new TextView(activity);
        feedback.setId(R.id.live_limit_feedback);
        feedback.setTextSize(15);
        feedback.setTextColor(AppearanceResources.color(activity,R.attr.purlText));
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        feedback.setVisibility(View.GONE);
        final var inputLine=ui.row();
        inputLine.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        final var unit=ui.text(ui.str(R.string.size_mib),16,false,ui.muted);
        unit.setPadding(ui.dp(12),0,0,0);
        unit.setSingleLine(true);
        unit.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        inputLine.addView(unit,new LinearLayout.LayoutParams(-2,-2));
        ui.add(body,inputLine);
        // Keep validation separate from read/save failures reported by the owner.
        validation=ui.text(ui.str(ui.zorro?R.string.size_file_invalid:R.string.live_limit_invalid),15,false,
                AppearanceResources.color(activity,R.attr.purlDanger));
        validation.setVisibility(View.GONE);
        validation.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(body,validation);
        input.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                if(validation.getVisibility()==View.VISIBLE){
                    validation.setVisibility(View.GONE);
                    input.setBackgroundTintList(normalTint);
                }
            }
            @Override public void afterTextChanged(android.text.Editable s){}
        });
        ui.add(body,feedback);
        for(int id:new int[]{R.string.size_file_range,R.string.size_file_scope,R.string.size_file_time}){
            final var paragraph=ui.paragraph(ui.str(id),true);
            paragraph.setPadding(0,ui.dp(6),0,ui.dp(6));
            ui.add(body,paragraph);
        }
        final var scroll=new ScrollView(activity);
        scroll.addView(body,new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT,ScrollView.LayoutParams.WRAP_CONTENT));
        scroll.setVerticalScrollBarEnabled(ui.zorro);
        if(ui.zorro){
            scroll.setScrollbarFadingEnabled(false);
            scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
            scroll.setVerticalFadingEdgeEnabled(true);
            body.setPaddingRelative(0,ui.dp(4),ui.dp(6),ui.dp(4));
        }
        dialog=builder.setTitle(R.string.size_file_title).setView(scroll)
                .setPositiveButton(R.string.save,null).setNegativeButton(android.R.string.cancel,null).create();
        final var window=dialog.getWindow();
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        // A floating wrap-content window can measure past its IME-clipped frame.
        // Bound it only while needed so the pinned actions stay above the keyboard.
        final var frame=new Rect();
        scroll.getViewTreeObserver().addOnPreDrawListener(()->{
            scroll.getWindowVisibleDisplayFrame(frame);
            final int height=frame.height();
            if(height<=0)return true;
            final var params=window.getAttributes();
            final View panel=dialog.findViewById(androidx.appcompat.R.id.parentPanel);
            if(panel!=null && panel.getHeight()>height && params.height!=height)
                window.setLayout(params.width,height);
            else if(params.height>0 && height>params.height)
                window.setLayout(params.width,WindowManager.LayoutParams.WRAP_CONTENT);
            return true;
        });
    }

    public AlertDialog dialog(){return dialog;}
    public String draft(){return input.getText().toString();}

    public Bundle snapshot(){
        final var state=new Bundle();
        state.putString("text",draft());
        saveSelection(state,"selection",input);
        return state;
    }

    public void restore(Bundle state){
        input.setText(state.getString("text",""));
        restoreSelection(state,"selection",input);
    }

    static void saveSelection(Bundle state,String key,EditText field){
        state.putIntArray(key,new int[]{field.getSelectionStart(),field.getSelectionEnd()});
    }

    static void restoreSelection(Bundle state,String key,EditText field){
        final var range=state.getIntArray(key);
        if(range!=null && range.length==2 && range[0]>=0 && range[1]>=0
                && range[0]<=field.length() && range[1]<=field.length())field.setSelection(range[0],range[1]);
    }

    public Integer requestedLimit(){
        try{
            final String value=draft();
            if(value.length()>4 || !value.chars().allMatch(Character::isDigit))throw new IllegalArgumentException();
            final int mib=Integer.parseInt(value);
            LiveFilePolicy.configuredBytes(mib);
            return mib;
        }catch(IllegalArgumentException invalid){
            validation.setVisibility(View.VISIBLE);
            input.setBackgroundTintList(validation.getTextColors());
            input.requestFocus();
            input.getContext().getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(input.getWindowToken(),0);
            validation.post(()->validation.requestRectangleOnScreen(
                    new Rect(0,0,validation.getWidth(),validation.getHeight()),true));
            return null;
        }
    }

    public void busy(boolean saving){
        input.setEnabled(!saving);
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(!saving);
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(!saving);
        dialog.setCancelable(!saving);
    }

    public void feedback(CharSequence message){
        feedback.setText(message);
        feedback.setVisibility(message.length()==0?View.GONE:View.VISIBLE);
    }
}
