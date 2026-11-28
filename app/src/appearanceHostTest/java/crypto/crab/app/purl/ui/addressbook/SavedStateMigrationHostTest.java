package crypto.crab.app.purl.ui.addressbook;

import android.app.Application;
import android.content.Intent;
import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.utils.Appearance;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import static crypto.crab.app.purl.ui.addressbook.SavedReviewRegressionHostTest.*;

/** Migration checks through original Activity callbacks; no device speech or provider claim. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SavedStateMigrationHostTest {
    private static boolean unreadable;
    public static class Book extends AddressBookActivity {
        @Override List<String> readTopics() { return List.of("Reading", "Work"); }
        @Override List<UrlRecord> readRecords(Set<String> topics) {
            if (unreadable) return super.readRecords(topics);
            var record=new UrlRecord();
            record.name="A synthetic bookmark with a long name that wraps onto several lines";
            record.url="https://example.invalid/"; record.topic="Reading";
            return new ArrayList<>(topics.contains("Reading")?List.of(record):List.of());
        }
    }
    /** Observes immediate visibility transitions, which a settled screenshot cannot see. */
    private static class VisibilityProbe extends ScrollView {
        int entered, left;
        VisibilityProbe(Context context) { super(context); }
        @Override public void setVisibility(int visibility) {
            if (getVisibility()!=visibility) {
                if (visibility==VISIBLE) entered++;
                else if (getVisibility()==VISIBLE) left++;
            }
            super.setVisibility(visibility);
        }
    }
    @Test public void searchMissHasOnePoliteOwnerAndDoesNotStealFocus() throws Exception {
        for(var skin:Appearance.Skin.values()) for(int[] profile:new int[][]{{411,1},{600,2},{900,1}}) {
            int width=profile[0]; unreadable=false; config("cs",skin,Appearance.Mode.LIGHT,profile[1],width,900);
            var controller=Robolectric.buildActivity(Book.class).setup();
            try {
                var activity=controller.get(); layout(root(activity),width,900);
                var status=(ScrollView)activity.findViewById(R.id.saved_no_match_card);
                assertEquals("The visibility owner carries the polite status",View.ACCESSIBILITY_LIVE_REGION_POLITE,status.getAccessibilityLiveRegion());
                var search=(EditText)activity.findViewById(R.id.address_search);
                search.requestFocus(); search.setText("no matching bookmark"); layout(root(activity),width,900);
                assertTrue(status.isShown()); assertTrue(search.hasFocus());
                assertEquals("No duplicate nested live region",View.ACCESSIBILITY_LIVE_REGION_NONE,activity.findViewById(R.id.address_no_match).getAccessibilityLiveRegion());
                search.setText(""); layout(root(activity),width,900);
                assertFalse(status.isShown()); assertTrue(search.hasFocus());
                assertEquals(1,((RecyclerView)activity.findViewById(R.id.address_list)).getAdapter().getItemCount());
            } finally { controller.pause().stop().destroy(); }
        }
    }
    @Test public void repeatedUnmatchedKeystrokesDoNotHideAndReshowTheSameStatus() throws Exception {
        unreadable=false; config("en",Appearance.Skin.CLEAR,Appearance.Mode.LIGHT,1,411,891);
        var controller=Robolectric.buildActivity(Book.class).setup();
        try {
            var activity=controller.get(); var original=(ScrollView)activity.findViewById(R.id.saved_no_match_card);
            var parent=(ViewGroup)original.getParent(); int index=parent.indexOfChild(original);
            var probe=new VisibilityProbe(activity); probe.setId(original.getId());
            probe.setVisibility(original.getVisibility()); parent.removeView(original);
            var content=original.getChildAt(0); original.removeView(content); probe.addView(content);
            parent.addView(probe,index,original.getLayoutParams()); probe.entered=probe.left=0;
            var search=(EditText)activity.findViewById(R.id.address_search); search.requestFocus();
            search.setText("no matching bookmark"); search.append("x"); search.append("y");
            assertEquals("One entrance, rather than repeated status resets",1,probe.entered);
            assertEquals("A visible miss stays visible while the query still misses",0,probe.left);
            assertTrue(search.hasFocus()); search.setText(""); assertEquals(1,probe.left);
            search.setText("no matching bookmark"); assertEquals(2,probe.entered);
        } finally { controller.pause().stop().destroy(); }
    }
    @Test public void storageFailureHasOnePoliteOwnerAndDismissesTheFilter() throws Exception {
        for(var skin:Appearance.Skin.values()) for(int width:new int[]{411,900}) {
            unreadable=false; config("cs",skin,Appearance.Mode.LIGHT,2,width,900);
            var controller=Robolectric.buildActivity(Book.class).setup();
            try {
                var activity=controller.get(); layout(root(activity),width,900);
                activity.findViewById(R.id.saved_topics).performClick(); Dialog choices=ShadowDialog.getLatestDialog();
                assertTrue(choices.isShowing()); unreadable=true;
                text(choices.getWindow().getDecorView(),"Work").performClick();
                assertFalse(choices.isShowing()); layout(root(activity),width,900);
                var error=activity.findViewById(R.id.address_error_card); assertTrue(error.isShown());
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE,error.getAccessibilityLiveRegion());
                assertEquals("Only the error container owns the status",View.ACCESSIBILITY_LIVE_REGION_NONE,activity.findViewById(R.id.address_list_info).getAccessibilityLiveRegion());
                assertTrue(activity.findViewById(R.id.address_retry).isShown());
            } finally { unreadable=false;controller.pause().stop().destroy(); }
        }
    }
    @Test public void missingTransferOwnerUsesSavedDirectionAndNeverReplays() throws Exception {
        for(String lang:List.of("en","cs","es","ru")) for(var skin:Appearance.Skin.values())
        for(var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))
        for(int scale:new int[]{1,2}) for(boolean export:new boolean[]{false,true}) {
            config(lang,skin,mode,scale,411,891);
            Bundle state=new Bundle();state.putString("bookmark_transfer_token","missing-owner");
            state.putBoolean("saved.exportOperation",export);state.putInt("bookmark_transfer_picker",export?392:391);
            var controller=Robolectric.buildActivity(BookmarkTransferActivity.class).create(state).start().postCreate(state).resume().visible();
            try {
                var activity=controller.get();
                int expected = export ? R.string.saved_ui_export_lost_body : R.string.saved_ui_lost_body;
                assertInterruptedTransfer(activity, expected);
                if(export) image(root(activity),skin.name().toLowerCase()+"-"+mode.name().toLowerCase()+"-"+lang+"-"+scale+"-lost-export",411,891);
                String replacement = session(activity).token;
                controller.recreate();
                activity = controller.get();
                assertEquals("Recreation keeps the idle replacement session", replacement, session(activity).token);
                assertInterruptedTransfer(activity, expected);
                assertTrue(activity.findViewById(R.id.transfer_import).performClick());
                var picker = shadowOf(activity).getNextStartedActivityForResult();
                assertNotNull(picker);
                assertEquals(Intent.ACTION_OPEN_DOCUMENT, picker.intent.getAction());
                assertNull(text(root(activity), activity.getString(R.string.saved_ui_lost)));
                assertNull("Only the explicit action starts a picker", shadowOf(activity).getNextStartedActivityForResult());
            } finally { controller.pause().stop().destroy(); }
        }
    }
    private static void assertInterruptedTransfer(BookmarkTransferActivity activity, int expectedBody) throws Exception {
        var body = (TextView) activity.findViewById(R.id.transfer_info);
        var heading = (TextView) text(root(activity), activity.getString(R.string.saved_ui_lost));
        assertNotNull("Uncertainty heading remains visible", heading);
        assertTrue(heading.isShown());
        assertTrue(body.isShown());
        assertEquals(heading.getText().toString(), heading.createAccessibilityNodeInfo().getText().toString());
        assertEquals(activity.getString(expectedBody), body.getText().toString());
        assertEquals(activity.getString(expectedBody), body.createAccessibilityNodeInfo().getText().toString());
        assertFalse(BookmarkTransferCoordinator.get(activity).snapshot(session(activity).token).busy);
        assertNull("Missing owners never replay the picker", shadowOf(activity).getNextStartedActivityForResult());
    }

    @Test public void recordMenuMeasuresItsBoundTitleBeforeChoosingWindowHeight() throws Exception {
        for(var skin:Appearance.Skin.values()) for(int scale:new int[]{1,2}) {
            unreadable=false;config("cs",skin,Appearance.Mode.LIGHT,scale,411,1200);
            var controller=Robolectric.buildActivity(Book.class).setup();
            try {
                var activity=controller.get();layout(root(activity),411,1200);
                activity.findViewById(R.id.address_more).performClick();var dialog=ShadowDialog.getLatestDialog();
                var menu=(ScrollView)dialog.findViewById(R.id.address_menu);
                int width=dialog.getWindow().getAttributes().width;
                menu.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                int natural=menu.getMeasuredHeight(),allocated=dialog.getWindow().getAttributes().height;
                System.out.println("MENU_HEIGHT "+skin+" font="+scale+" natural="+natural+" allocated="+allocated);
                assertTrue("With ample room, the menu does not needlessly scroll its own title/actions",allocated>=natural);
                image(menu,skin.name().toLowerCase()+"-cs-"+scale+"-wrapped-menu",Math.round(width/activity.getResources().getDisplayMetrics().density),Math.round(natural/activity.getResources().getDisplayMetrics().density));
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); }
        }
    }
}
