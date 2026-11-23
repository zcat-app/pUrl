package crypto.crab.app.purl.nymprobe;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Base64;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;

/** Non-exported diagnostic surface. Captures draw only this owned view, never the phone screen. */
public final class NymPhoneActivity extends Activity {
    private PhoneActivityOwner owner;
    private LinearLayout root;
    private TextView status;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        PhoneActivityOwner installed=PhoneActivityOwner.INSTALLED.get();
        if(installed==null || !installed.nonce.equals(getIntent().getStringExtra("owner"))) { finish(); return; }
        owner=installed; owner.activity=this; owner.event("create");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root=content(this,getResources().getConfiguration().fontScale,getString(R.string.phone_initial));
        status=(TextView)root.getChildAt(2);
        setContentView(root);
    }
    @Override protected void onStart() { super.onStart(); if(owner!=null)owner.event("start"); }
    @Override protected void onResume() {
        super.onResume();
        if(owner!=null) { owner.event("resume"); owner.resumes.incrementAndGet(); owner.firstResume.countDown(); }
    }
    @Override protected void onPause() { if(owner!=null)owner.event("pause"); super.onPause(); }
    @Override protected void onStop() {
        if(owner!=null) { owner.event("stop"); owner.stops.incrementAndGet(); owner.listener.stopped(); }
        super.onStop();
    }
    @Override protected void onDestroy() {
        if(owner!=null) { owner.event("destroy"); owner.listener.destroyed(); owner.destroyed.countDown(); }
        super.onDestroy();
    }
    LinearLayout container() { return root; }
    void status(String text) { status.setText(text); }
    String preview(float scale) {
        int width=root.getWidth()>0?root.getWidth():getResources().getDisplayMetrics().widthPixels;
        int height=root.getHeight()>0?root.getHeight():getResources().getDisplayMetrics().heightPixels;
        LinearLayout view=content(this,scale,getString(R.string.phone_wait_network));
        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        view.layout(0,0,width,height);
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG,100,bytes); bitmap.recycle();
        return Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
    }
    private static LinearLayout content(Context original,float scale,String phase) {
        Configuration configuration=new Configuration(original.getResources().getConfiguration());
        configuration.fontScale=scale;
        Context context=new ContextThemeWrapper(original.createConfigurationContext(configuration),android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout layout=new LinearLayout(context);layout.setOrientation(LinearLayout.VERTICAL);layout.setBackgroundColor(Color.WHITE);
        int pad=(int)(24*context.getResources().getDisplayMetrics().density);layout.setPadding(pad,pad,pad,pad);
        add(layout,context,R.string.phone_title,24,true);
        add(layout,context,R.string.phone_caption,16,false);
        TextView status=add(layout,context,0,20,true);status.setText(phase);
        add(layout,context,R.string.phone_instruction,18,false);
        return layout;
    }
    private static TextView add(LinearLayout parent,Context context,int resource,int size,boolean bold) {
        TextView text=new TextView(context);text.setTextColor(Color.rgb(24,32,40));text.setTextSize(size);
        if(resource!=0)text.setText(resource);
        if(bold)text.setTypeface(null,android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.bottomMargin=(int)(20*context.getResources().getDisplayMetrics().density);
        parent.addView(text,params);return text;
    }
}
