package crypto.crab.app.purl.ui;

import android.app.Application;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** Actual approved Cleaning widgets and original owners; no native engine, endpoint or device execution. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ApprovedCleaningHostTest {
    private static final File OUT=new File("build/approved-cleaning-renders");
    private static final String URL="https://www.youtube.com/watch?v=synthetic&utm_source=mail&x=%2f";
    private static final String EXACT="https://example.invalid/p?x=%2f&x=2&flag&empty=#raw";
    private static final int[][] PROFILES={{411,891,100},{411,891,200},{320,480,200},{900,600,200}};
    @Before public void resetPolicy()throws Exception {
        for(var pair:new Object[][]{{"screenCaptureLoaded",false},{"screenCaptureEnabled",true},{"screenCaptureReadFailed",false}}){var f=SharedPreferencesUtils.class.getDeclaredField((String)pair[0]);f.setAccessible(true);f.set(null,pair[1]);}
    }
    private static Application select(String locale,Appearance.Skin skin,Appearance.Mode mode,int[] p) {
        RuntimeEnvironment.setQualifiers(locale+"-w"+p[0]+"dp-h"+p[1]+"dp-"+(p[0]>p[1]?"land":"port")+"-notnight-xhdpi");RuntimeEnvironment.setFontScale(p[2]/100f);
        Application app=ApplicationProvider.getApplicationContext();assertTrue(SharedPreferencesUtils.setAppLanguage(app,locale));assertTrue(SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin).mode(mode)));return app;
    }
    private static void force(View v){v.forceLayout();if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)force(g.getChildAt(i));}
    private static void layout(View root,int w,int h){for(int n=0;n<4;n++){force(root);root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);ShadowLooper.idleMainLooper();}}
    private static void save(String name,View root,int w,int h,PurlActivity owner)throws Exception {
        assertTrue(OUT.isDirectory()||OUT.mkdirs());Bitmap im=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(im);canvas.drawColor(AppearanceResources.color(owner,R.attr.purlBackground));root.draw(canvas);if(name.endsWith("-result-top"))assertEquals(name+": draw retains the captured top viewport",0,((ScrollView)owner.findViewById(R.id.cleaning_scroll)).getScrollY());try(var s=new FileOutputStream(new File(OUT,name+".png"))){assertTrue(im.compress(Bitmap.CompressFormat.PNG,100,s));}finally{im.recycle();}
    }
    private static CleaningTipLayout findTip(View v){if(v instanceof CleaningTipLayout tip)return tip;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){CleaningTipLayout tip=findTip(g.getChildAt(i));if(tip!=null)return tip;}return null;}
    private static void fitButtons(View v,String context){
        if(v.getVisibility()!=View.VISIBLE)return;
        if(v instanceof android.widget.Button t && t.getWidth()>0 && t.getText().length()>0){
            assertNotNull(context+": button layout",t.getLayout());
            for(int i=0;i<t.getLayout().getLineCount();i++)assertEquals(context+": complete button words "+t.getText(),0,t.getLayout().getEllipsisCount(i));
            for(String word:t.getText().toString().split("\\s+"))assertTrue(context+": word fits "+word,t.getPaint().measureText(word)<=t.getWidth()-t.getCompoundPaddingLeft()-t.getCompoundPaddingRight()+2);
        }
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)fitButtons(g.getChildAt(i),context);
    }
    private static void end(PurlActivity activity,View root,int w,int h){ScrollView scroll=activity.findViewById(R.id.cleaning_scroll);for(int pass=0;pass<4;pass++){layout(root,w,h);org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1));scroll.computeScroll();scroll.scrollTo(0,100000);}layout(root,w,h);org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1));scroll.computeScroll();scroll.scrollTo(0,100000);}
    private static void start(PurlActivity activity,View root,int w,int h){root.setFocusableInTouchMode(true);root.requestFocus();ScrollView scroll=activity.findViewById(R.id.cleaning_scroll);for(int pass=0;pass<3;pass++){layout(root,w,h);scroll.scrollTo(0,0);}layout(root,w,h);org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1));scroll.computeScroll();scroll.scrollTo(0,0);assertEquals("first viewport capture",0,scroll.getScrollY());}
    private static Dialog pending(){Dialog d=ShadowDialog.getLatestDialog();assertNotNull(d);assertTrue(d.isShowing());return d;}
    private static TextView findText(View v,String text){if(v instanceof TextView t&&text.contentEquals(t.getText()))return t;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){TextView found=findText(g.getChildAt(i),text);if(found!=null)return found;}return null;}
    private static void dialog(String name,PurlActivity activity,int w,int h)throws Exception {
        Dialog d=pending();View root=d.getWindow().getDecorView();int dw=Math.min(w-80,1120),dh=Math.min(h-80,Math.max(300,d.getWindow().getAttributes().height));
        if(d instanceof BottomSheetDialog){root=d.findViewById(com.google.android.material.R.id.design_bottom_sheet);dw=Math.min(w,1280);force(root);root.measure(View.MeasureSpec.makeMeasureSpec(dw,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.round(h*.9f),View.MeasureSpec.AT_MOST));dh=root.getMeasuredHeight();}
        layout(root,dw,dh);fitButtons(root,name);save(name,root,dw,dh,activity);TextView close=findText(root,activity.getString(R.string.close));assertNotNull(name+": Close available",close);assertTrue(close.performClick());assertFalse(d.isShowing());
    }
    @Test public void english()throws Exception {matrix("en");}
    @Test public void czech()throws Exception {matrix("cs");}
    @Test public void spanish()throws Exception {matrix("es");}
    @Test public void russian()throws Exception {matrix("ru");}
    private static void matrix(String locale)throws Exception {
        for(var skin:Appearance.Skin.values())for(var mode:new Appearance.Mode[]{Appearance.Mode.LIGHT,Appearance.Mode.DARK})for(int[] p:PROFILES){
            Application app=select(locale,skin,mode,p);int w=p[0]*2,h=p[1]*2;String key=skin+"-"+mode+"-"+locale+"-"+p[0]+"x"+p[1]+"-font"+p[2];
            ((ClipboardManager)app.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("fixture",URL));
            var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class)).setup();
            try {
                PurlActivity a=ctl.get();View root=a.findViewById(android.R.id.content);layout(root,w,h);EditText input=a.findViewById(R.id.original_url);assertEquals("entry does not paste", "",input.getText().toString());
                assertTrue("native URL viewport remains bounded; short windows retain their existing adaptive cap",input.getMaxLines()>=2 && input.getMaxLines()<=5);
                if(skin==Appearance.Skin.CLEAR)assertFalse(a.findViewById(R.id.entry_check).isEnabled());
                else {assertTrue(a.findViewById(R.id.entry_check).isEnabled());assertEquals(View.VISIBLE,a.findViewById(R.id.clean_entry_ways).getVisibility());assertEquals(View.GONE,a.findViewById(R.id.clean_dock).getVisibility());}
                if(skin==Appearance.Skin.ZORRO && p[0]==411 && p[2]==200){CleaningTipLayout tip=findTip(root);assertNotNull(tip);assertTrue("approved full-width200 bubble below mascot",tip.getChildAt(1).getTop()>=tip.getChildAt(0).getBottom());}
                fitButtons(root,key);save(key+"-empty-top",root,w,h,a);
                ScrollView entry=a.findViewById(R.id.clean_entry_scroll);if(entry==null)entry=a.findViewById(R.id.cleaning_scroll);entry.scrollTo(0,100000);layout(root,w,h);save(key+"-empty-end",root,w,h,a);entry.scrollTo(0,0);
                assertTrue(a.findViewById(R.id.entry_paste).performClick());assertEquals(URL,input.getText().toString());layout(root,w,h);
                if(skin==Appearance.Skin.ZORRO)assertEquals(View.GONE,a.findViewById(R.id.clean_entry_ways).getVisibility());
                assertTrue(a.findViewById(R.id.entry_check).isEnabled());save(key+"-typed",root,w,h,a);assertTrue(a.findViewById(R.id.entry_check).performClick());layout(root,w,h);
                assertTrue(a.findViewById(R.id.dynamicLayout).isShown());start(a,root,w,h);save(key+"-result-top",root,w,h,a);fitButtons(root,key);
                CleaningTestRows.all(a);layout(root,w,h);
                if(skin==Appearance.Skin.ZORRO){View head=a.findViewById(R.id.cleaning_head),rows=a.findViewById(R.id.dynamicLayout);int[] hxy=new int[2],rxy=new int[2];head.getLocationInWindow(hxy);rows.getLocationInWindow(rxy);int gap=rxy[1]-hxy[1]-head.getHeight();assertTrue(key+": Parameters controls separated from list, gap="+gap,gap>=Math.round(14*a.getResources().getDisplayMetrics().density));View first=CleaningTestRows.prepare(a,0);assertTrue(key+": card horizontal inset",first.getPaddingStart()>=Math.round(14*a.getResources().getDisplayMetrics().density));assertTrue(key+": card top inset",first.getPaddingTop()>=Math.round(12*a.getResources().getDisplayMetrics().density));}
                View header=a.findViewById(R.id.cleaning_head);ScrollView pane=a.findViewById(R.id.cleaning_scroll);int[] hp=new int[2],pp=new int[2];header.getLocationInWindow(hp);pane.getLocationInWindow(pp);pane.scrollTo(0,pane.getScrollY()+hp[1]-pp[1]);layout(root,w,h);save(key+"-parameters-start",root,w,h,a);end(a,root,w,h);save(key+"-parameters-end",root,w,h,a);
                assertTrue(a.findViewById(R.id.clean_params_disclosure).performClick());layout(root,w,h);assertEquals(View.GONE,a.findViewById(R.id.dynamicLayout).getVisibility());start(a,root,w,h);save(key+"-collapsed",root,w,h,a);
                assertTrue(a.findViewById(R.id.clean_params_disclosure).performClick());layout(root,w,h);assertEquals(View.VISIBLE,a.findViewById(R.id.dynamicLayout).getVisibility());
                boolean primary=(skin==Appearance.Skin.CLEAR&&mode==Appearance.Mode.LIGHT)||(skin==Appearance.Skin.ZORRO&&mode==Appearance.Mode.DARK);
                if(primary&&p[0]==411){
                    assertTrue(a.findViewById(R.id.clean_open_help).performClick());dialog(key+"-opening-info",a,w,h);
                    assertTrue(a.findViewById(R.id.clean_params_help).performClick());dialog(key+"-parameter-info",a,w,h);
                    if(skin==Appearance.Skin.ZORRO){assertTrue(a.findViewById(R.id.action_info).performClick());assertNotNull(pending().findViewById(R.id.clean_menu_home));dialog(key+"-menu",a,w,h);}
                    View row=CleaningTestRows.prepare(a,0);assertTrue(row.findViewById(R.id.cleaning_parameter_explanation).performClick());Dialog why=pending();View sheet=why.getWindow().getDecorView();layout(sheet,Math.min(w,1120),Math.round(h*.85f));save(key+"-reason",sheet,Math.min(w,1120),Math.round(h*.85f),a);why.dismiss();
                    assertTrue(a.findViewById(R.id.original_toggle).performClick());layout(root,w,h);start(a,root,w,h);save(key+"-original",root,w,h,a);
                }
                assertNull("no automatic destination",Shadows.shadowOf(a).getNextStartedActivity());
            } finally {Dialog d=ShadowDialog.getLatestDialog();if(d!=null&&d.isShowing())d.dismiss();ctl.pause().stop().destroy();}
        }
    }

    @Test public void connectedResultStates()throws Exception {
        for(String locale:new String[]{"en","cs","es","ru"})for(var skin:Appearance.Skin.values())for(int scale:new int[]{100,200}) {
            int[] p={411,891,scale};Application app=select(locale,skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,p);
            String key=skin+"-"+(skin==Appearance.Skin.CLEAR?"LIGHT":"DARK")+"-"+locale+"-411x891-font"+scale;
            String[][] cases={{"already-clean","https://example.invalid/path"},{"invalid","not a link"},{"onion","https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/?x=1"},{"i2p","http://synthetic.i2p/path?x=1"},{"i2p-refused","http://demo.i2p:444/path?x=1"},{"edited",URL}};
            for(String[] item:cases){
                var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,item[1])).setup();
                try{PurlActivity a=ctl.get();View root=a.findViewById(android.R.id.content);layout(root,822,1782);
                    if(item[0].equals("edited")){((EditText)a.findViewById(R.id.base_url)).setText(EXACT);layout(root,822,1782);assertEquals(EXACT,((EditText)a.findViewById(R.id.base_url)).getText().toString());}
                    if(item[0].equals("onion")||item[0].startsWith("i2p")){assertEquals(View.GONE,a.findViewById(R.id.clean_open_tor).getVisibility());assertEquals(View.GONE,a.findViewById(R.id.action_open_link).getVisibility());}
                    if(item[0].equals("already-clean"))assertEquals(View.GONE,a.findViewById(R.id.cleaning_head).getVisibility());
                    fitButtons(root,key+item[0]);start(a,root,822,1782);save(key+"-"+item[0]+"-top",root,822,1782,a);end(a,root,822,1782);save(key+"-"+item[0]+"-end",root,822,1782,a);
                    assertNull("rendering grants no dispatch authority",Shadows.shadowOf(a).getNextStartedActivity());
                }finally{ctl.pause().stop().destroy();}
            }
        }
    }

    @Test public void parameterCommandsKeepExactUndoAndDisclosureAcrossRecreation()throws Exception {
        for(var skin:Appearance.Skin.values()) {
            Application app=select("cs",skin,Appearance.Mode.LIGHT,PROFILES[0]);var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,EXACT)).setup();
            try {
                PurlActivity a=ctl.get();View root=a.findViewById(android.R.id.content);layout(root,822,1782);EditText output=a.findViewById(R.id.base_url);String before=output.getText().toString();
                View row=CleaningTestRows.prepare(a,0);assertTrue(row.findViewById(R.id.parameter_name_add) instanceof CompoundButton);assertTrue(row.findViewById(R.id.parameter_name_add).performClick());assertEquals("https://example.invalid/p?x=%2f#raw",output.getText().toString());
                assertTrue(a.findViewById(R.id.action_undo).performClick());assertEquals(before,output.getText().toString());
                output.requestFocus();output.setText("https://example.invalid/edited?literal=%2F&x=2#fragment");assertTrue(a.findViewById(R.id.action_refresh).performClick());assertEquals(before,output.getText().toString());assertTrue(a.findViewById(R.id.action_undo).performClick());assertEquals("https://example.invalid/edited?literal=%2F&x=2#fragment",output.getText().toString());
                assertTrue(a.findViewById(R.id.clean_params_disclosure).performClick());ctl.recreate();a=ctl.get();layout(a.findViewById(android.R.id.content),822,1782);assertEquals(View.GONE,a.findViewById(R.id.dynamicLayout).getVisibility());assertEquals("https://example.invalid/edited?literal=%2F&x=2#fragment",((EditText)a.findViewById(R.id.base_url)).getText().toString());assertTrue(a.findViewById(R.id.clean_params_disclosure).performClick());assertEquals(View.VISIBLE,a.findViewById(R.id.dynamicLayout).getVisibility());
            }finally{ctl.pause().stop().destroy();}
            var fresh=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,EXACT)).setup();try{assertEquals("new session expanded",View.VISIBLE,fresh.get().findViewById(R.id.dynamicLayout).getVisibility());}finally{fresh.pause().stop().destroy();}
        }
    }
    @Test public void directAndTorUseExactOutputAndNeverChangeSavedChoice()throws Exception {
        for(var skin:Appearance.Skin.values()) {
            Application app=select("en",skin,Appearance.Mode.LIGHT,PROFILES[0]);var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,EXACT)).setup();
            try {PurlActivity a=ctl.get();String output="https://example.invalid/edited?x=%2f&flag#raw";((EditText)a.findViewById(R.id.base_url)).setText(output);boolean saved=SharedPreferencesUtils.isAppUseTor(a);
                for(int id:new int[]{R.id.action_preview,R.id.clean_open_tor}){assertTrue(a.findViewById(id).performClick());Intent next=Shadows.shadowOf(a).getNextStartedActivity();assertNotNull(next);assertEquals(ExplicitVisitActivity.class.getName(),next.getComponent().getClassName());assertEquals(output,next.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));assertEquals(id==R.id.clean_open_tor,next.getBooleanExtra(ExplicitVisitActivity.WITH_TOR,! (id==R.id.clean_open_tor)));assertEquals(saved,SharedPreferencesUtils.isAppUseTor(a));}
                assertTrue(a.findViewById(R.id.action_open_link).performClick());Intent fallback=Shadows.shadowOf(a).getNextStartedActivity();assertNotNull(fallback);assertEquals("original no-browser fallback",ExplicitVisitActivity.class.getName(),fallback.getComponent().getClassName());assertFalse(fallback.getBooleanExtra(ExplicitVisitActivity.WITH_TOR,true));assertEquals(output,fallback.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));assertEquals(saved,SharedPreferencesUtils.isAppUseTor(a));
                ((EditText)a.findViewById(R.id.base_url)).setText("http://synthetic.i2p/path?x=%2f");assertEquals(View.GONE,a.findViewById(R.id.clean_open_tor).getVisibility());assertEquals(View.GONE,a.findViewById(R.id.action_open_link).getVisibility());assertTrue(a.findViewById(R.id.action_preview).performClick());Intent i2p=Shadows.shadowOf(a).getNextStartedActivity();assertEquals(I2pVisitActivity.class.getName(),i2p.getComponent().getClassName());assertEquals("http://synthetic.i2p/path?x=%2f",i2p.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            }finally{ctl.pause().stop().destroy();}
        }
    }
    @Test public void menuUsesOriginalOwnersAndDismissedActionsCannotReplay()throws Exception {
        Application app=select("cs",Appearance.Skin.ZORRO,Appearance.Mode.DARK,PROFILES[1]);var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,EXACT)).setup();
        try {PurlActivity a=ctl.get();String before=((EditText)a.findViewById(R.id.base_url)).getText().toString();assertTrue(a.findViewById(R.id.action_info).performClick());Dialog menu=pending();View oldHome=menu.findViewById(R.id.clean_menu_home);assertTrue(menu.findViewById(R.id.clean_menu_close).performClick());assertTrue(oldHome.performClick());assertNull(Shadows.shadowOf(a).getNextStartedActivity());assertEquals(before,((EditText)a.findViewById(R.id.base_url)).getText().toString());
            assertTrue(a.findViewById(R.id.action_info).performClick());assertTrue(pending().findViewById(R.id.clean_menu_home).performClick());Intent home=Shadows.shadowOf(a).getNextStartedActivity();assertEquals(MainActivity.class.getName(),home.getComponent().getClassName());assertTrue((home.getFlags()&Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)!=0);
            assertTrue(a.findViewById(R.id.action_info).performClick());assertTrue(pending().findViewById(R.id.clean_menu_guide).performClick());assertEquals(UserGuideActivity.class.getName(),Shadows.shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        }finally{Dialog d=ShadowDialog.getLatestDialog();if(d!=null&&d.isShowing())d.dismiss();ctl.pause().stop().destroy();}
    }
}
