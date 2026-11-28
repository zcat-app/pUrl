package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Verifies responsive parameter rows and complete long text in the real Cleaning activity. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class CleaningResponsiveViewportHostTest {
 private static Rect bounds(View v){int[] p=new int[2];v.getLocationOnScreen(p);return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());}
 @Test public void parameterActionsAndLongFieldsAcrossSizesAndLanguages() throws Exception{
  Application app=ApplicationProvider.getApplicationContext();String source="https://example.invalid/"+"abcdefghijklmnopqrstuvxyz".repeat(50)+"/tail?utm_source=x";
  for(Appearance.Skin skin:Appearance.Skin.values())for(String locale:new String[]{"en","cs","es","ru"})for(int profile:new int[]{0,1,2,3}){
   String cell=skin+"/"+locale+"/"+profile;ActualCleaningHostTest.select(app,locale,profile,skin,Appearance.Mode.LIGHT);
   var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,source)).setup();
   try{PurlActivity a=owner.get();View content=a.findViewById(android.R.id.content);ActualCleaningHostTest.layoutContent(content,profile);
    View sourceContainer=a.findViewById(R.id.original_source);if(sourceContainer.getVisibility()!=View.VISIBLE)assertTrue(cell,a.findViewById(R.id.original_toggle).performClick());
    View row=CleaningTestRows.prepare(a,0);ActualCleaningHostTest.layoutContent(content,profile);
    TextView status=row.findViewById(R.id.cleaning_parameter_state);View action=row.findViewById(R.id.parameter_name_add);TextView position=row.findViewById(R.id.cleaning_parameter_label);
    assertNotNull(cell,status);assertNotNull(cell,action);assertNotNull(cell,position);assertTrue(cell,status.getWidth()>0&&action.getWidth()>0&&position.getWidth()>0);
    if(skin==Appearance.Skin.ZORRO){
     View[] candidates={a.findViewById(R.id.action_undo),a.findViewById(R.id.action_refresh),a.findViewById(R.id.original_toggle)};
     boolean[] seen=new boolean[candidates.length];
     for(int i=0;i<candidates.length;i++){View v=candidates[i];if(seen[i]||v==null||v.getVisibility()!=View.VISIBLE)continue;Rect first=bounds(v);int left=first.left,right=first.right;seen[i]=true;
      for(int j=i+1;j<candidates.length;j++){View next=candidates[j];if(next==null||next.getVisibility()!=View.VISIBLE)continue;Rect other=bounds(next);if(Math.min(first.bottom,other.bottom)>Math.max(first.top,other.top)){left=Math.min(left,other.left);right=Math.max(right,other.right);seen[j]=true;}}
      Rect parent=bounds((View)v.getParent());assertEquals(cell+" wrapped parameter actions centered",(parent.left+parent.right)/2f,(left+right)/2f,4.1f);
     }
    }
    if(skin==Appearance.Skin.ZORRO){View group=row.findViewById(R.id.cleaning_parameter_state_group);Rect g=bounds(group),b=bounds(action),parent=bounds((View)action.getParent());boolean same=Math.min(g.bottom,b.bottom)>Math.max(g.top,b.top);if(same){assertEquals(cell+" status starts at left",parent.left,g.left,4.1f);assertEquals(cell+" action ends at right",parent.right,b.right,4.1f);}else {assertEquals(cell+" wrapped status centered",(parent.left+parent.right)/2f,(g.left+g.right)/2f,4.1f);assertEquals(cell+" wrapped action centered",(parent.left+parent.right)/2f,(b.left+b.right)/2f,4.1f);}}
    assertFalse(cell+" state overlaps action",Rect.intersects(bounds(status),bounds(action)));
    assertFalse(cell+" position overlaps action",Rect.intersects(bounds(position),bounds(action)));
    if(skin==Appearance.Skin.ZORRO&&locale.equals("es")&&profile==0){Rect x=bounds(status),y=bounds(action);assertTrue(cell+" normal phone keeps status and action together",Math.min(x.bottom,y.bottom)>Math.max(x.top,y.top));}
    for(int id:new int[]{R.id.original_view,R.id.original_url,R.id.base_url}){TextView v=a.findViewById(id);assertNotNull(cell,v);assertTrue(cell+" bounded whole lines",v.getMaxLines()>=2&&v.getMaxLines()<=5);if(profile==0)assertEquals(cell+" ordinary phone offers five lines",5,v.getMaxLines());}
    TextView original=a.findViewById(R.id.original_view);assertEquals(cell,source,original.getText().toString());assertNotNull(cell,original.getLayout());assertTrue(cell+" full original layout",original.getLayout().getLineCount()>5);if(profile==2)assertTrue(cell+" compact large text leaves viewport room",original.getMaxLines()<5);
    if(locale.equals("es")&&(profile==0||profile==1||profile==2)){
     java.io.File out=new java.io.File("build/p054-cleaning-responsive-gallery");assertTrue(out.isDirectory()||out.mkdirs());
     ActualCleaningHostTest.capture(a,content,profile,new java.io.File(out,skin.name()+"-"+profile+"-top.png"));
     android.widget.ScrollView scroll=a.findViewById(R.id.cleaning_scroll);Rect rowRect=new Rect(0,0,row.getWidth(),row.getHeight());scroll.offsetDescendantRectToMyCoords(row,rowRect);scroll.scrollTo(0,Math.max(0,rowRect.top-30));
     ActualCleaningHostTest.capture(a,content,profile,new java.io.File(out,skin.name()+"-"+profile+"-row.png"));
    }
   }finally{owner.pause().stop().destroy();}
  }
 }
 @Test public void zorroParameterStatesRemainExplicitAndReadable() {
  final Application app = ApplicationProvider.getApplicationContext();
  for (Appearance.Mode mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
   ActualCleaningHostTest.select(app, "es", 0, Appearance.Skin.ZORRO, mode);
   final var owner = Robolectric.buildActivity(PurlActivity.class, new Intent(app, PurlActivity.class)
           .putExtra(ViewUtils.URL_TO_PROCESS, "https://example.invalid/?utm_source=x")).setup();
   try {
    final PurlActivity activity = owner.get();
    final View content = activity.findViewById(android.R.id.content);
    ActualCleaningHostTest.layoutContent(content, 0);
    final View row = CleaningTestRows.prepare(activity, 0);
    ActualCleaningHostTest.layoutContent(content, 0);
    final CompoundButton action = row.findViewById(R.id.parameter_name_add);
    assertNull(row.findViewById(R.id.cleaning_parameter_stamp).getBackground());
    assertZorroParameterState(activity, row, action, mode, false);
    assertTrue(action.performClick());
    assertZorroParameterState(activity, row, action, mode, true);
    assertTrue(action.performClick());
    assertZorroParameterState(activity, row, action, mode, false);
   } finally {
    owner.pause().stop().destroy();
   }
  }
 }

 private static void assertZorroParameterState(PurlActivity activity, View row, CompoundButton action,
                                                Appearance.Mode mode, boolean kept) {
  final String cell = mode + " kept=" + kept;
  final TextView state = row.findViewById(R.id.cleaning_parameter_state);
  final TextView reason = row.findViewById(R.id.cleaning_parameter_explanation);
  final TextView name = row.findViewById(R.id.parameter_name);
  final String expected = activity.getString(kept ? R.string.cleaning_kept : R.string.cleaning_dropped);
  assertEquals(cell, expected, state.getText().toString());
  assertEquals(cell, expected, ViewCompat.getStateDescription(action));
  assertEquals(cell, kept, action.isChecked());
  assertTrue(cell, action.isShown() && action.isEnabled());
  assertEquals(cell, activity.getString(kept ? R.string.cleaning_drop_parameter : R.string.cleaning_keep_parameter,
          1, 1, activity.getString(R.string.cleaning_query), "utm_source"), action.getContentDescription());
  assertEquals(cell, kept ? "https://example.invalid/?utm_source=x" : "https://example.invalid/",
          activity.<TextView>findViewById(R.id.base_url).getText().toString());
  assertTrue(cell, reason.getText().length() > 0);
  final int fill = ((GradientDrawable) row.getBackground()).getColor().getDefaultColor();
  for (TextView text : new TextView[]{reason, name, state}) {
   assertTrue(cell + " contrast for " + text.getText(), ColorUtils.calculateContrast(text.getCurrentTextColor(), fill) >= 7);
  }
 }

}
