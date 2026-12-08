package crypto.crab.app.purl.ui;

import android.app.Activity;
import android.content.DialogInterface;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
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

    public FileLimitEditor(Activity activity, AlertDialog.Builder builder, String text, View help, boolean helpFirst) {
        final float density=activity.getResources().getDisplayMetrics().density;
        final var body=new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Math.round(20*density),Math.round(8*density),Math.round(20*density),Math.round(8*density));
        input=new EditText(activity);
        input.setId(R.id.live_limit_value);
        input.setSingleLine(true);
        input.setMinHeight(Math.round(48*density));
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        input.setContentDescription(activity.getText(R.string.live_limit_title));
        input.setText(text);
        feedback=new TextView(activity);
        feedback.setId(R.id.live_limit_feedback);
        feedback.setTextSize(15);
        feedback.setTextColor(AppearanceResources.color(activity,R.attr.purlText));
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        feedback.setVisibility(View.GONE);
        if(helpFirst)body.addView(help);
        body.addView(input);
        body.addView(feedback);
        if(!helpFirst)body.addView(help);
        final var scroll=new ScrollView(activity);
        scroll.addView(body,new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT,ScrollView.LayoutParams.WRAP_CONTENT));
        scroll.setVerticalScrollBarEnabled(false);
        dialog=builder.setTitle(R.string.live_limit_title).setView(scroll)
                .setPositiveButton(R.string.save,null).setNegativeButton(android.R.string.cancel,null).create();
    }

    public AlertDialog dialog(){return dialog;}
    public String draft(){return input.getText().toString();}

    public Integer requestedLimit(){
        try{
            final int mib=Integer.parseInt(draft());
            LiveFilePolicy.configuredBytes(mib);
            return mib;
        }catch(IllegalArgumentException invalid){
            input.setError(input.getContext().getString(R.string.live_limit_invalid));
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
