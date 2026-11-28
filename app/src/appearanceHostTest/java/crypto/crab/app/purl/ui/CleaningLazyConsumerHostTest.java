package crypto.crab.app.purl.ui;
import android.content.Intent;
import android.graphics.Rect;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Representative full-content consumer check; deliberately distinct from initial-viewport construction tests. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=android.app.Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class CleaningLazyConsumerHostTest {
 @Test public void passiveRowObservationsDoNotNavigateOrMaterialize() throws Exception {
  for(boolean zorro:new boolean[]{false,true}){
   int profile=2;CleaningLazyActivityHostTest.select(zorro,profile);
   StringBuilder source=new StringBuilder("https://example.com/p?");
   for(int i=0;i<25;i++)source.append(i==0?"":"&").append("k").append(i).append("=").append(i==8?"long-part/".repeat(90):"value");
   var owner=Robolectric.buildActivity(PurlActivity.class,new Intent().putExtra(ViewUtils.URL_TO_PROCESS,source.toString())).setup();
   try{
    var a=owner.get();CleaningLazyActivityHostTest.layout(a,profile);CleaningRowsLayout rows=a.findViewById(R.id.dynamicLayout);ScrollView scroll=a.findViewById(R.id.cleaning_scroll);
    assertNull("Unvisited row is absent",CleaningTestRows.existing(a,24));
    assertPassiveObservations(a,24);
    View row=CleaningTestRows.prepare(a,8);CleaningLazyActivityHostTest.layout(a,profile);
    scroll.scrollTo(0,0);CleaningLazyActivityHostTest.layout(a,profile);
    assertSame(row,CleaningTestRows.existing(a,8));assertPassiveObservations(a,8);
    View action=row.findViewById(R.id.parameter_name_add);
    assertTrue("Fixture has a tall row",row.getHeight()>scroll.getHeight());
    action.requestRectangleOnScreen(new android.graphics.Rect(0,0,action.getWidth(),action.getHeight()),true);
    CleaningLazyActivityHostTest.layout(a,profile);
    assertTrue("Explicit control navigation moves the viewport",scroll.getScrollY()>0);
    assertTrue(action.getGlobalVisibleRect(new android.graphics.Rect()));
    action.setFocusableInTouchMode(true);assertTrue(action.requestFocus());CleaningLazyActivityHostTest.layout(a,profile);
    assertPassiveObservations(a,8);assertTrue(action.isFocused());
    assertSame(row,CleaningTestRows.reveal(a,8));CleaningLazyActivityHostTest.layout(a,profile);
    assertSame(action,row.findViewById(R.id.parameter_name_add));assertPassiveObservations(a,8);
   }finally{owner.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
  }
 }
 private static void assertPassiveObservations(PurlActivity activity,int index){
  CleaningRowsLayout rows=activity.findViewById(R.id.dynamicLayout);ScrollView scroll=activity.findViewById(R.id.cleaning_scroll);
  int y=scroll.getScrollY(),count=rows.getChildCount();View focused=activity.findViewById(android.R.id.content).findFocus(),owner=CleaningTestRows.existing(activity,index);
  for(int sample=0;sample<20;sample++){
   View row=CleaningTestRows.existing(activity,index);assertSame(owner,row);
   if(row!=null){View action=row.findViewById(R.id.parameter_name_add);action.getGlobalVisibleRect(new android.graphics.Rect());action.isFocused();row.getHeight();}
   assertEquals("Passive observation preserves scroll",y,scroll.getScrollY());assertEquals("Passive observation never materializes",count,rows.getChildCount());
   assertSame("Passive observation preserves focus",focused,activity.findViewById(android.R.id.content).findFocus());
  }
 }
 @Test public void coreCommandInspectionReturnsToTheInitialViewport() throws Exception {
  final String expectedOutput = "https://www.novinky.cz/clanek/domaci-xyz-40412345?page=2";
  for (boolean zorro : new boolean[]{false, true}) for (int profile : new int[]{2, 4}) {
   final String cell = "Zorro=" + zorro + " profile=" + profile;
   CleaningLazyActivityHostTest.select(zorro, profile);
   final var owner = Robolectric.buildActivity(PurlActivity.class,
           new Intent().putExtra(ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN)).setup();
   try {
    final PurlActivity activity = owner.get();
    CleaningLazyActivityHostTest.layout(activity, profile);
    final ScrollView scroll = activity.findViewById(R.id.cleaning_scroll);
    final TextView output = activity.findViewById(R.id.base_url);
    final int initialY = scroll.getScrollY();
    assertEquals(cell, 0, initialY);
    final boolean initiallyVisible = output.getGlobalVisibleRect(new Rect());
    ActualCoreScreensHostTest.checkCleaningBindings(activity);
    CleaningLazyActivityHostTest.layout(activity, profile);
    assertEquals(cell, initialY, scroll.getScrollY());
    assertEquals(cell, initiallyVisible, output.getGlobalVisibleRect(new Rect()));
    if (!initiallyVisible) {
     final Rect firstLine = new Rect(0, 0, output.getWidth(), output.getPaddingTop() + output.getLineHeight());
     assertTrue(cell, output.requestRectangleOnScreen(firstLine, true));
     CleaningLazyActivityHostTest.layout(activity, profile);
     assertTrue(cell, scroll.getScrollY() > initialY);
     final Rect visible = new Rect();
     assertTrue(cell, output.getGlobalVisibleRect(visible));
     assertTrue(cell, visible.height() >= output.getLineHeight());
    }
    assertEquals(cell, expectedOutput, output.getText().toString());
    assertEquals(cell, expectedOutput, CleaningLazyActivityHostTest.session(activity).state().output);
   } finally {
    owner.pause().stop().destroy();
    org.robolectric.shadows.ShadowDialog.reset();
   }
  }
 }
 @Test public void fullContentGeometryAndCommandsUseEveryLogicalRowInAFiniteViewport() throws Exception {
  for(boolean zorro:new boolean[]{false,true})for(int profile:new int[]{2,4}){
   CleaningLazyActivityHostTest.select(zorro,profile);String source="https://example.com/p?";String[] values=new String[8];
   for(int i=0;i<8;i++){values[i]="segment-name/part.value_".repeat(i+1)+"tail";source+=(i==0?"":"&")+"k"+i+"="+values[i];}
   var owner=Robolectric.buildActivity(PurlActivity.class,new Intent().putExtra(ViewUtils.URL_TO_PROCESS,source)).setup();
   try{
    var a=owner.get();CleaningLazyActivityHostTest.layout(a,profile);CleaningRowsLayout container=a.findViewById(R.id.dynamicLayout);ScrollView scroll=a.findViewById(R.id.cleaning_scroll);int viewport=scroll.getHeight(),position=scroll.getScrollY();
    assertTrue(ActualCleaningHostTest.captureScrollers(a,a.findViewById(android.R.id.content),profile,ActualCleaningHostTest.output(),"lazy-consumer-"+zorro+"-"+profile)>0);
    assertEquals(8,container.getChildCount());
    var rows=CleaningTestRows.all(a);assertEquals(8,rows.size());assertEquals(position,scroll.getScrollY());CleaningLazyActivityHostTest.layout(a,profile);assertEquals("full-content inspection keeps finite viewport",viewport,scroll.getHeight());
    for(int i=0;i<8;i++){
     View row=rows.get(i);assertEquals(i,row.getTag(R.id.cleaning_occurrence_index));assertSame(row,container.rowAt(i));TextView value=row.findViewById(R.id.parameter_name);assertEquals("k"+i+" = "+values[i],value.getText().toString());
     ActualCleaningCycle5HostTest.assertBreaksOnlyWhereAllowed("logical row "+i,value,zorro);assertNotNull(value.getContentDescription());assertNotNull(row.findViewById(R.id.parameter_name_add));
    }
    assertTrue(CleaningTestRows.reveal(a,7).findViewById(R.id.parameter_name_add).performClick());assertEquals("https://example.com/p?k7="+values[7],CleaningLazyActivityHostTest.session(a).state().output);
    a.findViewById(R.id.action_undo).performClick();assertEquals("https://example.com/p",CleaningLazyActivityHostTest.session(a).state().output);assertEquals(8,CleaningTestRows.childCountAfterTraversal(a));
   }finally{owner.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
  }
 }
}
