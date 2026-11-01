package crypto.crab.app.purl.ui.web;
import android.app.Application;
import android.view.View;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.*;
import crypto.crab.app.purl.utils.*;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ViewerFinalReviewHostTest {
    @Test public void inlinePromptMustDescribeFullRunScope(){
        check(true);
    }
    @Test public void saveDockMustAnnounceSave(){
        check(false);
    }
    private void check(boolean prompt){
        List<String> bad=new ArrayList<>();
        Application a=ApplicationProvider.getApplicationContext();
        for(var skin:Appearance.Skin.values())for(String locale:new String[]{
            "en","cs","es","ru"
        }
        )for(boolean wide:new boolean[]{
            false,true
        }
        ){
            RuntimeEnvironment.setQualifiers(locale+(wide?"-w900dp-h700dp-land-notnight-xhdpi":"-w411dp-h891dp-port-notnight-xhdpi"));
            SharedPreferencesUtils.setAppLanguage(a,locale);
            SharedPreferencesUtils.updateAppearance(a,x->x.select(skin).mode(Appearance.Mode.LIGHT));
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try{
                var host=owner.get();
                View root=host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host,R.layout.webview_activity),null,false);
                host.setContentView(root);
                View action;
                int expected;
                if(prompt){
                    root.findViewById(R.id.advanced_layout).setVisibility(View.VISIBLE);
                    ViewerPresentation.showInlinePrompt(root,"Synthetic paused request");
                    action=root.findViewById(R.id.debug_prompt_run);
                    if(action==null)action=root.findViewById(R.id.action_run);
                    expected=R.string.viewer_run_description;
                    View drop=root.findViewById(R.id.debug_prompt_drop);
                    int expectedDrop=R.string.debug_prompt_drop_description;
                    if(drop==null){drop=root.findViewById(R.id.action_drop);expectedDrop=R.string.viewer_drop_description;}
                    assertEquals(host.getString(expectedDrop),drop.getContentDescription().toString());
                    assertEquals(host.getString(expectedDrop),drop.getTooltipText().toString());
                }
                else{
                    action=root.findViewById(R.id.add_address);
                    expected=R.string.design_save;
                }
                if(!host.getString(expected).contentEquals(action.getContentDescription()==null?"":action.getContentDescription()))bad.add(skin+"/"+locale+"/wide="+wide+" description="+action.getContentDescription());
            }
            finally{
                owner.pause().stop().destroy();
            }
        }
        assertTrue(bad.toString(),bad.isEmpty());
    }

    @Test public void measuredCompactDockLeavesRoomAndRestoresLabels() {
        Application app=ApplicationProvider.getApplicationContext();
        for(var skin:Appearance.Skin.values())for(String locale:new String[]{"en","cs","es","ru"}) {
            RuntimeEnvironment.setQualifiers(locale+"-w320dp-h640dp-port-notnight-mdpi");RuntimeEnvironment.setFontScale(2f);
            SharedPreferencesUtils.setAppLanguage(app,locale);SharedPreferencesUtils.updateAppearance(app,a->a.select(skin));
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                var host=owner.get();View root=host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host,R.layout.webview_activity),null,false);
                host.setContentView(root);android.widget.LinearLayout dock=root.findViewById(R.id.viewer_task_bar);
                ViewerPresentation.fitDockLabels(root,dock);
                dock.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));dock.layout(0,0,320,dock.getMeasuredHeight());
                System.out.println("DockBudget "+skin+"/"+locale+" font="+host.getResources().getConfiguration().fontScale+" dock="+dock.getMeasuredHeight());
                assertTrue(skin+"/"+locale+": dock leaves content room beside measured261px header/138px controls, height="+dock.getMeasuredHeight(),dock.getMeasuredHeight()<616-261-138);
                for(int id:new int[]{R.id.action_reload,R.id.add_address,R.id.advanced,R.id.viewer_network_details_toggle}) {
                    View action=root.findViewById(id);assertNotNull(action.getContentDescription());assertTrue(action.getContentDescription().length()>0);
                    assertTrue("Full target",action.getMeasuredHeight()>=48);assertTrue(action.isClickable());
                }
                dock.measure(View.MeasureSpec.makeMeasureSpec(1200,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));dock.layout(0,0,1200,dock.getMeasuredHeight());
                root.getViewTreeObserver().dispatchOnGlobalLayout();
                for(int id:new int[]{R.id.action_reload_label,R.id.add_address_label,R.id.advanced_label,R.id.viewer_network_details_toggle_label})assertEquals("Wide labels restored",View.VISIBLE,root.findViewById(id).getVisibility());
            }finally{owner.pause().stop().destroy();}
        }
    }

    @Test public void snapshotLabelRefitRetainsDenseDock() {
        Application app=ApplicationProvider.getApplicationContext();
        for(var skin:Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers("en-w320dp-h480dp-port-notnight-mdpi");RuntimeEnvironment.setFontScale(2f);
            SharedPreferencesUtils.setAppLanguage(app,"en");SharedPreferencesUtils.updateAppearance(app,a->a.select(skin));
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                var host=owner.get();View root=host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host,R.layout.webview_activity),null,false);host.setContentView(root);
                ViewerPresentation.arrangeTaskBar(root,2f);
                ((android.widget.TextView)root.findViewById(R.id.add_address_label)).setText(R.string.onion_route_open);
                ViewerPresentation.fitDockLabels(root,root.findViewById(R.id.viewer_task_bar));
                for(int id:new int[]{R.id.action_reload_label,R.id.add_address_label,R.id.advanced_label,R.id.viewer_network_details_toggle_label})assertEquals("Snapshot refit retains existing compact icon layout",View.GONE,root.findViewById(id).getVisibility());
            }finally{owner.pause().stop().destroy();}
        }
    }

    @Test public void measuredStateBudgetKeepsNoticeRoomAndRecoversOnWidening() {
        Application app=ApplicationProvider.getApplicationContext();
        for(var skin:Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers("cs-w320dp-h640dp-port-notnight-mdpi");RuntimeEnvironment.setFontScale(2f);
            SharedPreferencesUtils.setAppLanguage(app,"cs");SharedPreferencesUtils.updateAppearance(app,a->a.select(skin));
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                var host=owner.get();View root=host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host,R.layout.webview_activity),null,false);host.setContentView(root);
                // Actual API30 Zorro/Czech bounds from the failed no-INTERNET case:
                // its header and Start/Load bar leave only16px with the two-row dock.
                View header=root.findViewById(R.id.viewer_top),state=root.findViewById(R.id.viewer_state_bar);
                header.getLayoutParams().height=198;state.getLayoutParams().height=196;state.setVisibility(View.VISIBLE);
                ViewerPresentation.fitDockLabels(root,root.findViewById(R.id.viewer_task_bar));
                layoutBudget(root,320);
                assertTrue("Measured controls retain the existing96dp notice minimum",root.findViewById(R.id.viewer_stage).getHeight()>=96);
                for(int id:new int[]{R.id.action_reload_label,R.id.add_address_label,R.id.advanced_label,R.id.viewer_network_details_toggle_label})assertEquals(View.GONE,root.findViewById(id).getVisibility());
                layoutBudget(root,1200);
                for(int id:new int[]{R.id.action_reload_label,R.id.add_address_label,R.id.advanced_label,R.id.viewer_network_details_toggle_label})assertEquals("Budget recovery restores labels",View.VISIBLE,root.findViewById(id).getVisibility());
            }finally{owner.pause().stop().destroy();}
        }
    }
    private static void layoutBudget(View root,int width) {
        for(int pass=0;pass<5;pass++) {
            root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(616,View.MeasureSpec.EXACTLY));root.layout(0,0,width,616);root.getViewTreeObserver().dispatchOnGlobalLayout();
        }
    }

    @Test public void childCaptionUsesRestoredUrlAndFollowsCurrentAddress() {
        Application app=ApplicationProvider.getApplicationContext();
        String onion="http://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/page";
        for(var skin:Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
            SharedPreferencesUtils.setAppLanguage(app,"en");
            SharedPreferencesUtils.updateAppearance(app,old->old.select(skin).mode(Appearance.Mode.LIGHT));
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                var host=owner.get();
                View root=host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host,R.layout.webview_activity),null,false);
                host.setContentView(root);
                android.widget.TextView address=root.findViewById(R.id.web_url),caption=root.findViewById(R.id.label);
                address.setText("https://example.invalid/launch");
                ArchiveOnlineActivity.bindDestinationCaption(root,host,onion);
                assertEquals(DestinationLabels.destination(host,onion),caption.getText().toString());
                address.setText("https://example.invalid/next");
                assertEquals(DestinationLabels.destination(host,"https://example.invalid/next"),caption.getText().toString());
                address.setText(onion);
                assertEquals(DestinationLabels.destination(host,onion),caption.getText().toString());
            } finally {owner.pause().stop().destroy();}
        }
    }
}
