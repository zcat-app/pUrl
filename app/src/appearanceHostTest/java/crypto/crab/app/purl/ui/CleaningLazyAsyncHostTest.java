package crypto.crab.app.purl.ui;
import android.content.Intent;
import android.view.View;
import android.widget.ScrollView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=android.app.Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class CleaningLazyAsyncHostTest {
 @Test public void newerExplicitScrollWinsOverPendingHeightCompensation() throws Exception {
  CleaningLazyActivityHostTest.select(false,0);var owner=Robolectric.buildActivity(PurlActivity.class,new Intent().putExtra(ViewUtils.URL_TO_PROCESS,CleaningLazyActivityHostTest.source(1057))).setup();
  try {
   var a=owner.get();CleaningLazyActivityHostTest.layout(a,0);CleaningRowsLayout rows=a.findViewById(R.id.dynamicLayout);ScrollView scroll=a.findViewById(R.id.cleaning_scroll);
   var field=CleaningRowsLayout.class.getDeclaredField("starts");field.setAccessible(true);int[] before=((int[])field.get(rows)).clone();
   int origin=origin(rows,scroll);scroll.scrollTo(0,origin+before[500]+10);
   rows.forceLayout();rows.measure(View.MeasureSpec.makeMeasureSpec(rows.getWidth(),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
   int[] after=(int[])field.get(rows);assertNotEquals("real measured-height compensation was scheduled",before[500],after[500]);
   scroll.scrollTo(0,1000);int user=scroll.getScrollY();ShadowLooper.idleMainLooper();
   assertEquals("newer same-source scroll wins",user,scroll.getScrollY());
  }finally{owner.pause().stop().destroy();}
 }
 @Test public void newerExplicitScrollWinsOverPendingLogicalRestore() throws Exception {
  CleaningLazyActivityHostTest.select(false,0);var owner=Robolectric.buildActivity(PurlActivity.class,new Intent().putExtra(ViewUtils.URL_TO_PROCESS,CleaningLazyActivityHostTest.source(1057))).setup();
  try{
   var a=owner.get();CleaningLazyActivityHostTest.layout(a,0);CleaningLazyActivityHostTest.bottom(a,0);CleaningRowsLayout rows=a.findViewById(R.id.dynamicLayout);ScrollView scroll=a.findViewById(R.id.cleaning_scroll);
   var saved=(CleaningRowsLayout.SavedState)rows.onSaveInstanceState();assertTrue(saved.anchor>1000);CleaningLazyActivityHostTest.top(a,0);rows.onRestoreInstanceState(saved);rows.forceLayout();rows.measure(View.MeasureSpec.makeMeasureSpec(rows.getWidth(),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));rows.layout(rows.getLeft(),rows.getTop(),rows.getRight(),rows.getBottom());
   scroll.scrollTo(0,1000);int user=scroll.getScrollY();ShadowLooper.idleMainLooper();
   assertEquals("newer scroll wins over posted restore",user,scroll.getScrollY());
  }finally{owner.pause().stop().destroy();}
 }
 @Test public void preparingAnUnvisitedPreviousRowKeepsTheCurrentVisibleAnchor() throws Exception {
  CleaningLazyActivityHostTest.select(false,0);String source=CleaningLazyActivityHostTest.source(1057).replace("k500=value500", "k500="+"segment/".repeat(180));
  var owner=Robolectric.buildActivity(PurlActivity.class,new Intent().putExtra(ViewUtils.URL_TO_PROCESS,source)).setup();
  try{
   var a=owner.get();CleaningLazyActivityHostTest.layout(a,0);CleaningRowsLayout rows=a.findViewById(R.id.dynamicLayout);ScrollView scroll=a.findViewById(R.id.cleaning_scroll);
   var field=CleaningRowsLayout.class.getDeclaredField("starts");field.setAccessible(true);int[] starts=(int[])field.get(rows);
   scroll.scrollTo(0,origin(rows,scroll)+starts[500]+250);CleaningLazyActivityHostTest.layout(a,0);assertNotNull(rows.rowAt(500));assertNull("previous row genuinely unvisited",rows.rowAt(499));
   starts=(int[])field.get(rows);scroll.scrollTo(0,origin(rows,scroll)+starts[500]+500);CleaningLazyActivityHostTest.layout(a,0);
   var before=(CleaningRowsLayout.SavedState)rows.onSaveInstanceState();assertEquals(500,before.anchor);
   org.robolectric.Shadows.shadowOf((android.view.accessibility.AccessibilityManager)a.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE)).setEnabled(true);
   rows.requestSendAccessibilityEvent(rows.rowAt(500),android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED));
   assertNotNull(rows.rowAt(499));CleaningLazyActivityHostTest.layout(a,0);var after=(CleaningRowsLayout.SavedState)rows.onSaveInstanceState();
   assertEquals(before.anchor,after.anchor);assertEquals("same point in focused row",before.offset,after.offset);
  }finally{owner.pause().stop().destroy();}
 }
 static int origin(View v,ScrollView scroll){int y=v.getTop();for(var p=v.getParent();p instanceof View&&p!=scroll;p=p.getParent())y+=((View)p).getTop();return y;}
}
