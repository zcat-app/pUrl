package crypto.crab.app.purl.ui;

import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Parcel;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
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
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=android.app.Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class CleaningLazyBoundaryHostTest {
    @Test public void clearNarrowLargeTextAllRowsViaAccessibilityPaging() throws Exception { pages(false); }
    @Test public void zorroNarrowLargeTextAllRowsViaAccessibilityPaging() throws Exception { pages(true); }

    void pages(boolean zorro) throws Exception {
        CleaningLazyActivityHostTest.select(zorro,2);
        String source="https://example.com/p?k0="+"chunk/".repeat(180)+"&k1=a&k2=b&k3=c&k4=d&k5=e&k6=f&k7=g";
        var owner=Robolectric.buildActivity(PurlActivity.class,new Intent().putExtra(ViewUtils.URL_TO_PROCESS,source)).setup();
        try {
            var a=owner.get();CleaningLazyActivityHostTest.layout(a,2);CleaningRowsLayout rows=a.findViewById(R.id.dynamicLayout);ScrollView scroll=a.findViewById(R.id.cleaning_scroll);
            int pages=0;boolean moved=false;
            while(scroll.canScrollVertically(1)&&pages++<80){
                int before=scroll.getScrollY();assertTrue("a11y page admitted",scroll.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,null));
                for(int tick=0;tick<20;tick++){ShadowLooper.idleMainLooper(50,java.util.concurrent.TimeUnit.MILLISECONDS);scroll.computeScroll();}
                CleaningLazyActivityHostTest.layout(a,2);moved|=scroll.getScrollY()>before;
            }
            assertTrue("actual accessibility scroll movement",moved);assertTrue("finite page traversal",pages<80);assertEquals(8,rows.itemCount());assertEquals("all logical rows materialized through paging",8,rows.getChildCount());
            assertEquals(source,CleaningLazyActivityHostTest.session(a).state().source);
            int lastBottom=0;
            for(int i=0;i<8;i++){
                View row=rows.rowAt(i);assertNotNull(row);assertTrue("ordered non-overlap",row.getTop()>=lastBottom);lastBottom=row.getBottom();
                View action=row.findViewById(R.id.parameter_name_add);float density=a.getResources().getDisplayMetrics().density;
                assertTrue("full action width",action.getWidth()>=48*density);assertTrue("full action height",action.getHeight()>=48*density);
                TextView value=row.findViewById(R.id.parameter_name);assertTrue(value.getHeight()>=value.getLayout().getHeight()+value.getCompoundPaddingTop()+value.getCompoundPaddingBottom());
                Rect rect=new Rect(0,0,action.getWidth(),action.getHeight());((ViewGroup)row).offsetDescendantRectToMyCoords(action,rect);assertTrue(rect.left>=0&&rect.right<=row.getWidth());
            }
            assertEquals("k0 = "+"chunk/".repeat(180),((TextView)rows.rowAt(0).findViewById(R.id.parameter_name)).getText().toString());
            assertTrue(((TextView)rows.rowAt(0).findViewById(R.id.parameter_name)).getLineCount()>10);
            CleaningLazyActivityHostTest.top(a,2);rows.rowAt(0).requestRectangleOnScreen(new Rect(0,0,rows.rowAt(0).getWidth(),Math.min(600,rows.rowAt(0).getHeight())),true);CleaningLazyActivityHostTest.layout(a,2);
            ActualCleaningHostTest.capture(a,a.findViewById(android.R.id.content),2,new java.io.File(ActualCleaningHostTest.output(),"lazy-"+(zorro?"e":"b")+"-narrow200.png"));
            System.out.println("LAZY_A11Y_PAGES skin="+zorro+" pages="+pages+" all8=true longRowUntruncated=true targets48dp=true");
        }finally{owner.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
    }

    @Test public void logicalScrollAnchorSurvivesRecreationAndParcel() throws Exception {
        for(boolean zorro:new boolean[]{false,true}){
            CleaningLazyActivityHostTest.select(zorro,0);var owner=Robolectric.buildActivity(PurlActivity.class,new Intent().putExtra(ViewUtils.URL_TO_PROCESS,CleaningLazyActivityHostTest.source(1057))).setup();
            try{
                var a=owner.get();CleaningLazyActivityHostTest.layout(a,0);CleaningLazyActivityHostTest.bottom(a,0);CleaningRowsLayout rows=a.findViewById(R.id.dynamicLayout);
                CleaningRowsLayout.SavedState before=(CleaningRowsLayout.SavedState)rows.onSaveInstanceState();assertTrue(before.anchor>1000);assertEquals(1057,before.count);
                Parcel parcel=Parcel.obtain();parcel.writeParcelable(before,0);parcel.setDataPosition(0);CleaningRowsLayout.SavedState decoded=parcel.readParcelable(CleaningRowsLayout.class.getClassLoader());parcel.recycle();assertEquals(before.anchor,decoded.anchor);assertEquals(before.offset,decoded.offset);
                owner.recreate();a=owner.get();CleaningLazyActivityHostTest.layout(a,0);rows=a.findViewById(R.id.dynamicLayout);CleaningRowsLayout.SavedState after=(CleaningRowsLayout.SavedState)rows.onSaveInstanceState();
                assertEquals("same logical anchor",before.anchor,after.anchor);assertEquals("same pixel within row",before.offset,after.offset);assertTrue(rows.getChildCount()<30);
            }finally{owner.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
        }
    }

    @Test public void emptyEntryAndNonWebNoticeKeepOriginalOwners() throws Exception {
        for (boolean zorro : new boolean[]{false, true}) {
            CleaningLazyActivityHostTest.select(zorro, 0);
            final var owner = Robolectric.buildActivity(PurlActivity.class,
                    new Intent().putExtra(ViewUtils.URL_TYPED_ENTRY, "")).setup();
            try {
                final PurlActivity activity = owner.get();
                CleaningLazyActivityHostTest.layout(activity, 0);
                final CleaningRowsLayout rows = activity.findViewById(R.id.dynamicLayout);
                final View entry = activity.findViewById(R.id.clean_entry_panel);
                assertEquals(0, rows.itemCount());
                assertTrue(entry.isShown());

                final EditText input = activity.findViewById(R.id.original_url);
                input.setText("ftp://example.com/file?a=1&b=2");
                assertEquals(2, rows.itemCount());
                assertTrue(entry.isShown());
                assertTrue(activity.findViewById(R.id.entry_check).performClick());
                CleaningLazyActivityHostTest.layout(activity, 0);
                CleaningLazyActivityHostTest.bottom(activity, 0);
                final View first = rows.rowAt(0);
                assertNotNull(first);
                final TextView feedback = activity.findViewById(R.id.cleaning_input_feedback);
                assertTrue(feedback.isShown());
                assertEquals(activity.getString(R.string.feedback_output_invalid), feedback.getText().toString());

                activity.<EditText>findViewById(R.id.base_url).setText("https://example.com/direct");
                assertSame(first, rows.rowAt(0));
                assertTrue(feedback.isShown());
                assertEquals(activity.getString(R.string.feedback_source_invalid), feedback.getText().toString());
                final View keep = first.findViewById(R.id.parameter_name_add);
                assertTrue(keep.performClick());
                assertEquals("ftp://example.com/file?a=1", CleaningLazyActivityHostTest.session(activity).state().output);
                assertEquals(activity.getString(R.string.feedback_output_invalid), feedback.getText().toString());

                final View reason = first.findViewById(R.id.cleaning_parameter_explanation);
                assertTrue(reason.performClick());
                final var dialog = ShadowDialog.getLatestDialog();
                assertNotNull(dialog);
                assertTrue(dialog.isShowing());
                input.setText("https://example.com/new?other=2");
                assertFalse("source replacement dismisses the old explanation", dialog.isShowing());
                assertFalse(feedback.isShown());
                keep.performClick();
                reason.performClick();
                assertSame("the old reason cannot open another sheet", dialog, ShadowDialog.getLatestDialog());
                assertFalse(dialog.isShowing());
                assertEquals("https://example.com/new", CleaningLazyActivityHostTest.session(activity).state().output);
            } finally {
                owner.pause().stop().destroy();
                ShadowDialog.reset();
            }
        }
    }
}
