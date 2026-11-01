package crypto.crab.app.purl.ui;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** The new Open grouping/short labels: actual Activity geometry and local dispatch, no network. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningOpenSectionHostTest {
    private static final String URL="https://example.invalid/needle/path";
    private static final File OUT=new File("/home/ubuntu5/Projects/open/android/pUrl/.scratch/p054-clean-open-section-20261028/gallery");
    @Test public void english()throws Exception{layouts("en");}
    @Test public void czech()throws Exception{layouts("cs");}
    @Test public void spanish()throws Exception{layouts("es");}
    @Test public void russian()throws Exception{layouts("ru");}
    private void layouts(String locale)throws Exception{
        Application app=ApplicationProvider.getApplicationContext();
        for(var skin:Appearance.Skin.values())for(boolean wide:new boolean[]{false,true})for(boolean large:new boolean[]{false,true}){
            int profile=wide?3:5;
            ActualCleaningHostTest.select(app,locale,profile,skin,Appearance.Mode.LIGHT);
            RuntimeEnvironment.setFontScale(large?2f:1f);
            assertTrue(SharedPreferencesUtils.setAppUseTor(app,false));
            var owner=ActualCleaningCycle5HostTest.launch(app,ViewUtils.URL_TO_PROCESS,URL);
            try{
                var a=owner.get();ActualCleaningCycle5HostTest.layout(a,profile,3);
                String cell=skin+" "+locale+" "+(wide?900:320)+" "+(large?200:100);
                String verb=a.getString(R.string.appearance_open);
                View open=a.findViewById(R.id.action_preview_round);
                if(open==null||!open.isShown())open=a.findViewById(R.id.action_preview);
                assertNotNull(cell,open);assertTrue(cell,open.isShown());
                TextView label=open instanceof TextView t?t:(TextView)a.findViewById(open.getId()==R.id.action_preview_round?R.id.action_preview_round_label:R.id.action_preview_label);
                assertWord(cell,label,verb);
                assertTrue(cell+" Open target",open.getHeight()>=96);
                assertEquals(cell+" full accessible route",a.getString(R.string.design_open_via_direct),open.getContentDescription().toString());
                if(skin==Appearance.Skin.CLEAR){
                    ViewGroup section=a.findViewById(R.id.cleaning_open_section);assertNotNull(cell,section);
                    TextView route=a.findViewById(R.id.editor_route);
                    assertWord(cell+" route",route,a.getString(R.string.design_route_direct_short));
                    assertEquals(cell+" route label in accessible name",a.getString(R.string.design_route_label,route.getText()),route.getContentDescription().toString());
                    assertTrue(cell+" route target",route.getHeight()>=96);
                    assertTrue(cell+" route and Open share one group",route.getParent()==open.getParent());
                    for(View child:new View[]{route,open,a.findViewById(R.id.route_scope_note)}){
                        Rect box=new Rect(0,0,child.getWidth(),child.getHeight());section.offsetDescendantRectToMyCoords(child,box);
                        assertTrue(cell+" child inside section "+box,box.left>=0&&box.right<=section.getWidth()&&box.top>=0&&box.bottom<=section.getHeight());
                    }
                    assertTrue(cell+" scope explanation retained",((TextView)a.findViewById(R.id.route_scope_note)).getText().length()>0);
                    if(locale.equals("en")||locale.equals("ru")){
                        png(section,cell.replace(' ','-')+"-section.png");
                        ActualCleaningHostTest.capture(a,a.findViewById(android.R.id.content),profile,new File(OUT,cell.replace(' ','-')+"-viewport.png"));
                    }
                    // The dropdown still changes the global default, not the URL or a per-visit override.
                    assertTrue(route.performClick());var dialog=ShadowDialog.getLatestDialog();assertNotNull(dialog);
                    dialog.findViewById(R.id.route_choice_tor).performClick();dialog.findViewById(R.id.route_sheet_confirm).performClick();
                    assertTrue(cell,SharedPreferencesUtils.isAppUseTor(app));
                    assertTrue(open.performClick());var intent=shadowOf(a).getNextStartedActivity();assertNotNull(cell,intent);
                    assertEquals(cell,URL,intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                    assertEquals(cell,WebActivity.class.getName(),intent.getComponent().getClassName());
                }else{
                    if(locale.equals("en")||locale.equals("ru")){
                        assertTrue(OUT.isDirectory()||OUT.mkdirs());
                        ActualCleaningHostTest.capture(a,a.findViewById(android.R.id.content),profile,new File(OUT,cell.replace(' ','-')+"-viewport.png"));
                    }
                    assertTrue(open.performClick());var dialog=ShadowDialog.getLatestDialog();assertNotNull(cell,dialog);assertTrue(cell,dialog.isShowing());
                    layoutDialog(dialog,(wide?900:320)*2,(wide?700:640)*2,3);
                    TextView confirm=dialog.findViewById(R.id.route_sheet_confirm);assertWord(cell+" confirm",confirm,verb);
                    if(locale.equals("en")||locale.equals("ru"))png(dialog.getWindow().getDecorView(),cell.replace(' ','-')+"-confirmation.png");
                    TextView caption=dialog.findViewById(R.id.route_sheet_open_route);assertEquals(cell,View.VISIBLE,caption.getVisibility());
                    assertTrue(cell,caption.getText().toString().contains(a.getString(R.string.archive_route_direct)));
                    dialog.findViewById(R.id.route_choice_tor).performClick();
                    assertTrue(cell+" caption follows selected Tor",caption.getText().toString().contains(a.getString(R.string.archive_route_tor)));
                    assertEquals(cell,verb,confirm.getText().toString());assertEquals(cell,a.getString(R.string.design_open_via_tor),confirm.getContentDescription().toString());confirm.performClick();
                    assertFalse(cell+" per-visit choice leaves global default",SharedPreferencesUtils.isAppUseTor(app));
                    var intent=shadowOf(a).getNextStartedActivity();assertNotNull(cell,intent);
                    assertEquals(cell,URL,intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                    assertEquals(cell,ExplicitVisitActivity.class.getName(),intent.getComponent().getClassName());
                    assertTrue(cell,intent.getBooleanExtra(ExplicitVisitActivity.WITH_TOR,false));
                }
            }finally{owner.pause().stop().destroy();}
        }
    }
    private static void layoutDialog(android.app.Dialog dialog,int width,int height,int passes){
        View root=dialog.getWindow().getDecorView();
        for(int i=0;i<passes;i++){root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.AT_MOST));root.layout(0,0,width,root.getMeasuredHeight());ShadowLooper.idleMainLooper();}
    }
    private static void assertWord(String cell,TextView label,String expected){
        assertNotNull(cell,label);assertEquals(cell,expected,label.getText().toString());assertNotNull(cell,label.getLayout());
        assertEquals(cell+" one whole word",1,label.getLayout().getLineCount());
        assertEquals(cell+" no ellipsis",0,label.getLayout().getEllipsisCount(0));
        assertEquals(cell+" complete text",expected.length(),label.getLayout().getLineEnd(0));
        assertTrue(cell+" full width",label.getLayout().getLineMax(0)<=label.getWidth()-label.getCompoundPaddingLeft()-label.getCompoundPaddingRight()+1);
    }
    private static void png(View v,String name)throws Exception{
        assertTrue(OUT.isDirectory()||OUT.mkdirs());var image=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        try(var out=new FileOutputStream(new File(OUT,name))){v.draw(new Canvas(image));assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));}finally{image.recycle();}
    }
}
