package crypto.crab.app.purl.ui;

import android.app.Application;
import android.app.Dialog;
import android.content.Intent;
import android.content.DialogInterface;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.nym.NymVisitActivity;
import crypto.crab.app.purl.ui.cleaning.CleaningSession;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Focused falsification of the Cleaning review findings; actual callbacks, no endpoint/device. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class)
public final class CleaningReviewHostTest {
    private static final String SOURCE="https://example.invalid/p?a=1&a=2#raw";
    @Before public void policy()throws Exception {
        for(var pair:new Object[][]{{"screenCaptureLoaded",false},{"screenCaptureEnabled",true},{"screenCaptureReadFailed",false}}){var f=SharedPreferencesUtils.class.getDeclaredField((String)pair[0]);f.setAccessible(true);f.set(null,pair[1]);}
    }
    private static Application select(Appearance.Skin skin,String locale,boolean tor){
        RuntimeEnvironment.setQualifiers(locale+"-w411dp-h891dp-port-notnight-xhdpi");RuntimeEnvironment.setFontScale(1f);
        Application app=ApplicationProvider.getApplicationContext();assertTrue(SharedPreferencesUtils.setAppLanguage(app,locale));assertTrue(SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT)));assertTrue(SharedPreferencesUtils.setAppUseTor(app,tor));return app;
    }
    private static CleaningSession session(PurlActivity owner)throws Exception {var f=PurlActivity.class.getDeclaredField("session");f.setAccessible(true);return (CleaningSession)f.get(owner);}
    private static Object activeField(CleaningSession session)throws Exception {var f=CleaningSession.class.getDeclaredField("activeField");f.setAccessible(true);return f.get(session);}
    private static Dialog dialog(){Dialog d=ShadowDialog.getLatestDialog();assertNotNull(d);assertTrue(d.isShowing());return d;}
    private static void dismiss(){Dialog d=ShadowDialog.getLatestDialog();if(d!=null&&d.isShowing())d.dismiss();}
    private static void caption(PurlActivity owner,int id,int text){MaterialButton button=owner.findViewById(id);assertEquals(owner.getString(text),button.getText().toString());assertEquals(owner.getString(text),button.getContentDescription().toString());assertNull("approved text peers have no route icon",button.getIcon());}
    @Test public void ordinaryInitialAndResumedLabelsMatchDispatchAndIgnoreSavedDefault(){
        for(var skin:Appearance.Skin.values())for(boolean saved:new boolean[]{false,true}){
            Application app=select(skin,"en",saved);var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,SOURCE)).setup();
            try {PurlActivity a=ctl.get();String exact=((EditText)a.findViewById(R.id.base_url)).getText().toString();
                for(int phase=0;phase<2;phase++){
                    caption(a,R.id.action_preview,R.string.clean_route_web);caption(a,R.id.clean_open_tor,R.string.archive_route_tor);caption(a,R.id.action_open_link,R.string.clean_browser);assertNull("resume itself dispatches nothing",shadowOf(a).getNextStartedActivity());
                    for(int id:new int[]{R.id.action_preview,R.id.clean_open_tor,R.id.action_open_link}){assertTrue(a.findViewById(id).performClick());Intent next=shadowOf(a).getNextStartedActivity();assertNotNull(next);assertEquals(ExplicitVisitActivity.class.getName(),next.getComponent().getClassName());assertEquals(exact,next.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));assertEquals(id==R.id.clean_open_tor,next.getBooleanExtra(ExplicitVisitActivity.WITH_TOR,id!=R.id.clean_open_tor));assertEquals(saved,SharedPreferencesUtils.isAppUseTor(a));}
                    ctl.pause().resume();
                }
            }finally{ctl.pause().stop().destroy();}
        }
    }
    @Test public void forcedInitialAndResumedLabelsRemainExplicitWithoutAnyStart(){
        String onion="https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/";
        for(var skin:Appearance.Skin.values())for(String exact:new String[]{onion,"http://synthetic.i2p/path?x=%2f"}){
            Application app=select(skin,"cs",false);var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,exact)).setup();
            try {PurlActivity a=ctl.get();boolean i2p=exact.contains(".i2p/");
                for(int phase=0;phase<2;phase++){caption(a,R.id.action_preview,i2p?R.string.design_route_i2p:R.string.archive_route_tor);assertEquals(View.GONE,a.findViewById(R.id.clean_open_tor).getVisibility());assertEquals(View.GONE,a.findViewById(R.id.clean_open_nym).getVisibility());assertEquals(View.GONE,a.findViewById(R.id.action_open_link).getVisibility());assertNull(shadowOf(a).getNextStartedActivity());ctl.pause().resume();}
                assertTrue(a.findViewById(R.id.action_preview).performClick());Intent next=shadowOf(a).getNextStartedActivity();assertEquals((i2p?I2pVisitActivity.class:WebActivity.class).getName(),next.getComponent().getClassName());assertEquals(((EditText)a.findViewById(R.id.base_url)).getText().toString(),next.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));assertFalse(SharedPreferencesUtils.isAppUseTor(a));
            }finally{ctl.pause().stop().destroy();}
        }
    }
    @Test public void nymUsesCurrentExactOutputAndRetiresPendingCredentialDecisions() {
        for (var skin : Appearance.Skin.values()) {
            final Application app = select(skin, "en", true);
            final var controller = Robolectric.buildActivity(PurlActivity.class,
                    new Intent(app, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, SOURCE)).setup();
            try {
                var activity = controller.get();
                var nym = activity.findViewById(R.id.clean_open_nym);
                var output = activity.<EditText>findViewById(R.id.base_url);
                caption(activity, R.id.clean_open_nym, R.string.nym_route_name);
                assertFalse(nym.isEnabled());
                assertEquals(activity.getText(R.string.nym_destination_unavailable),
                        ViewCompat.getStateDescription(nym));
                nym.performClick();
                assertNull(shadowOf(activity).getNextStartedActivity());

                final String exact = "https://example.org/path?x=%2f&flag#raw";
                final String credentials = "https://user:synthetic@example.org/path?x=%2f&flag#raw";
                output.setText(exact);
                assertTrue(nym.isEnabled());
                assertNull(ViewCompat.getStateDescription(nym));
                assertNull(shadowOf(activity).getNextStartedActivity());
                assertTrue(nym.performClick());
                assertNymIntent(activity, exact);

                output.setText(credentials);
                assertTrue(nym.performClick());
                var decision = (AlertDialog) dialog();
                assertNull(shadowOf(activity).getNextStartedActivity());
                assertTrue(decision.getButton(DialogInterface.BUTTON_NEUTRAL).performClick());
                ShadowLooper.idleMainLooper();
                assertFalse(decision.isShowing());
                assertNull(shadowOf(activity).getNextStartedActivity());

                assertTrue(nym.performClick());
                decision = (AlertDialog) dialog();
                final View staleConfirm = decision.getButton(DialogInterface.BUTTON_POSITIVE);
                output.setText(exact);
                assertFalse(decision.isShowing());
                staleConfirm.performClick();
                ShadowLooper.idleMainLooper();
                assertNull(shadowOf(activity).getNextStartedActivity());

                output.setText(credentials);
                assertTrue(nym.performClick());
                assertTrue(((AlertDialog) dialog()).getButton(DialogInterface.BUTTON_POSITIVE).performClick());
                ShadowLooper.idleMainLooper();
                assertNymIntent(activity, exact);
                assertEquals(credentials, output.getText().toString());

                assertTrue(nym.performClick());
                decision = (AlertDialog) dialog();
                controller.recreate();
                assertFalse(decision.isShowing());
                activity = controller.get();
                assertEquals(credentials, activity.<EditText>findViewById(R.id.base_url).getText().toString());
                assertNull(shadowOf(activity).getNextStartedActivity());
                assertTrue(SharedPreferencesUtils.isAppUseTor(activity));
            } finally {
                dismiss();
                controller.pause().stop().destroy();
            }
        }
    }

    private static void assertNymIntent(PurlActivity activity, String expected) {
        final Intent next = shadowOf(activity).getNextStartedActivity();
        assertNotNull(next);
        assertEquals(NymVisitActivity.class.getName(), next.getComponent().getClassName());
        assertEquals(expected, next.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
    }

    @Test public void helpAndMenuCloseTheFieldStepBeforeOpening()throws Exception {
        for(var skin:Appearance.Skin.values())for(int trigger:new int[]{R.id.clean_open_help,R.id.clean_params_help,R.id.action_info}){
            if(skin==Appearance.Skin.CLEAR&&trigger==R.id.action_info)continue;
            Application app=select(skin,"en",false);var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,SOURCE)).setup();
            try {PurlActivity a=ctl.get();EditText output=a.findViewById(R.id.base_url);String initial=output.getText().toString();output.requestFocus();output.setText("https://example.invalid/first");CleaningSession history=session(a);assertEquals(CleaningSession.Field.OUTPUT,activeField(history));int steps=history.historySize();
                assertTrue(a.findViewById(trigger).performClick());dialog();assertNull("another editor control first ends the field step",activeField(history));assertEquals(steps,history.historySize());assertEquals("https://example.invalid/first",output.getText().toString());dismiss();assertEquals(steps,history.historySize());output.requestFocus();output.setText("https://example.invalid/second");assertTrue(a.findViewById(R.id.action_undo).performClick());assertEquals("https://example.invalid/first",output.getText().toString());assertTrue(a.findViewById(R.id.action_undo).performClick());assertEquals(initial,output.getText().toString());assertNull(shadowOf(a).getNextStartedActivity());
            }finally{dismiss();ctl.pause().stop().destroy();}
        }
    }
    @Test public void emptyOutputDoesNotBlockTheOriginalOccurrenceDisclosure()throws Exception {
        for(var skin:Appearance.Skin.values()){
            Application app=select(skin,"cs",false);var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,SOURCE)).setup();
            try {PurlActivity a=ctl.get();View heading=a.findViewById(R.id.clean_params_disclosure);assertTrue(heading.performClick());assertEquals(View.GONE,a.findViewById(R.id.dynamicLayout).getVisibility());EditText output=a.findViewById(R.id.base_url);output.requestFocus();output.setText("");CleaningSession history=session(a);int steps=history.historySize();var selected=history.state().occurrences.stream().map(o->o.selected).toList();
                for(boolean expanded:new boolean[]{true,false,true}){assertTrue(heading.performClick());assertEquals(expanded?View.VISIBLE:View.GONE,a.findViewById(R.id.dynamicLayout).getVisibility());assertEquals(SOURCE,((EditText)a.findViewById(R.id.original_url)).getText().toString());assertEquals("",output.getText().toString());assertEquals(selected,history.state().occurrences.stream().map(o->o.selected).toList());assertEquals(steps,history.historySize());assertFalse("a disclosure is not an empty-link dispatch",output.isActivated());}
                assertNull(shadowOf(a).getNextStartedActivity());
            }finally{ctl.pause().stop().destroy();}
        }
    }
    @Test public void oneHeadingNodeOwnsDisclosureAndInfoRemainsIndependent(){
        for(var skin:Appearance.Skin.values()){
            Application app=select(skin,"ru",false);var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,SOURCE)).setup();
            try {PurlActivity a=ctl.get();View heading=a.findViewById(R.id.clean_params_disclosure);
                for(boolean expanded:new boolean[]{true,false}){AccessibilityNodeInfo node=heading.createAccessibilityNodeInfo();try{var compat=AccessibilityNodeInfoCompat.wrap(node);assertTrue("the reachable disclosure retains heading navigation",compat.isHeading());assertTrue(node.isClickable());assertEquals(android.widget.Button.class.getName(),node.getClassName());assertEquals(a.getString(expanded?R.string.design_disclosure_expanded:R.string.design_disclosure_collapsed),String.valueOf(compat.getStateDescription()));}finally{node.recycle();}assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,a.findViewById(R.id.cleaning_actions_label).getImportantForAccessibility());assertTrue(a.findViewById(R.id.clean_params_help).isClickable());assertEquals(a.getString(R.string.clean_params_help_title),a.findViewById(R.id.clean_params_help).getContentDescription());assertTrue(heading.performClick());}
            }finally{ctl.pause().stop().destroy();}
        }
    }
    private static TextView findText(View view,String wanted){if(view instanceof TextView t&&wanted.contentEquals(t.getText()))return t;if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){TextView found=findText(group.getChildAt(i),wanted);if(found!=null)return found;}return null;}
    @Test public void zorroClipboardNoticeUsesItsActualLocalizedButtonName(){
        for(String locale:new String[]{"en","cs","es","ru"}){Application app=select(Appearance.Skin.ZORRO,locale,false);var ctl=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class)).setup();
            try {PurlActivity a=ctl.get();TextView paste=a.findViewById(R.id.entry_paste);String expected=a.getString(R.string.clean_clip_note,paste.getText());assertNotNull(locale+": clipboard notice names the actual button",findText(a.findViewById(R.id.clean_entry_panel),expected));assertEquals("",((EditText)a.findViewById(R.id.original_url)).getText().toString());assertNull(shadowOf(a).getNextStartedActivity());}finally{ctl.pause().stop().destroy();}
        }
    }
}
