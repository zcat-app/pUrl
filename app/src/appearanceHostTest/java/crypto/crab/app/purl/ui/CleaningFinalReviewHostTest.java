package crypto.crab.app.purl.ui;
import android.app.Application;
import android.content.Intent;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.*;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CleaningFinalReviewHostTest {
    private Application setup(Appearance.Skin skin,boolean wide){
        RuntimeEnvironment.setQualifiers(wide?"en-w900dp-h700dp-land-notnight-xhdpi":"en-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        Application a=ApplicationProvider.getApplicationContext();
        SharedPreferencesUtils.setAppLanguage(a,"en");
        SharedPreferencesUtils.updateAppearance(a,x->x.select(skin).mode(Appearance.Mode.LIGHT));
        return a;
    }
    @Test public void explanationHasAFullTargetAndVisibleChevronInBothSkins() {
        for(var skin:Appearance.Skin.values()) for(int font:new int[]{1,2}) {
            Application a=setup(skin,false); RuntimeEnvironment.setFontScale(font);
            var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(a,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,"https://example.invalid/?a=1")).setup();
            try {
                final View row=CleaningTestRows.prepare(owner.get(),0);
                float d=row.getResources().getDisplayMetrics().density;
                int width=Math.round(411*d); row.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));row.layout(0,0,width,row.getMeasuredHeight());
                final TextView why=row.findViewById(R.id.cleaning_parameter_explanation);
                assertTrue(why.isShown() && why.isClickable());
                assertTrue(why.getWidth()>=48*d-1);assertTrue(why.getHeight()>=48*d-1);
                final var chevron=why.getCompoundDrawablesRelative()[2];
                assertNotNull(chevron);
                assertTrue(chevron.getBounds().width()>0 && chevron.getBounds().height()>0);
                assertTrue("chevron fits its target",chevron.getBounds().width()<=why.getCompoundPaddingEnd()
                        && chevron.getBounds().height()<=why.getHeight()-why.getPaddingTop()-why.getPaddingBottom());
                assertNotNull(why.getContentDescription());assertFalse(why.getContentDescription().toString().isBlank());
            } finally {owner.pause().stop().destroy();}
        }
    }
    @Test public void wideManualCommitMustKeepOriginalReachable(){
        List<String> bad=new ArrayList<>();
        for(var skin:Appearance.Skin.values()){
            Application a=setup(skin,true);
            var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(a,PurlActivity.class)).setup();
            try{
                var act=owner.get();
                assertTrue(act.getResources().getBoolean(R.bool.clean_original_expanded));
                ((EditText)act.findViewById(R.id.original_url)).setText("https://example.invalid/path?a=1");
                act.findViewById(R.id.entry_check).performClick();
                if(act.findViewById(R.id.original_source).getVisibility()!=View.VISIBLE)bad.add(skin+" source="+act.findViewById(R.id.original_source).getVisibility()+" toggle="+act.findViewById(R.id.original_toggle).getVisibility());
            }
            finally{
                owner.pause().stop().destroy();
            }
        }
        assertTrue(bad.toString(),bad.isEmpty());
    }
    @Test public void removalSpanMustMatchQueryInsteadOfPath()throws Exception{
        String source="https://example.invalid/&a=1&b?a=1";
        List<String> bad=new ArrayList<>();
        for(var skin:Appearance.Skin.values()){
            Application a=setup(skin,false);
            var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(a,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,source)).setup();
            try{
                var act=owner.get();
                var m=PurlActivity.class.getDeclaredMethod("strikeRemoved",String.class);
                m.setAccessible(true);
                Spanned text=(Spanned)m.invoke(act,source);
                var spans=text.getSpans(0,text.length(),StrikethroughSpan.class);
                assertEquals(1,spans.length);
                int start=text.getSpanStart(spans[0]);
                if(start!=source.lastIndexOf("a=1"))bad.add(skin+" actual="+start+" expected="+source.lastIndexOf("a=1"));
                assertEquals("https://example.invalid/&a=1&b",((EditText)act.findViewById(R.id.base_url)).getText().toString());
            }
            finally{
                owner.pause().stop().destroy();
            }
        }
        assertTrue(bad.toString(),bad.isEmpty());
    }
    @Test public void disclosureMustCloseActiveUndoFieldStep()throws Exception{
        List<String> bad=new ArrayList<>();
        for(var skin:Appearance.Skin.values()){
            Application a=setup(skin,false);
            var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(a,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,"https://example.invalid/?a=1")).setup();
            try{
                var act=owner.get();
                var f=PurlActivity.class.getDeclaredField("session");
                f.setAccessible(true);
                var session=(crypto.crab.app.purl.ui.cleaning.CleaningSession)f.get(act);
                EditText output=act.findViewById(R.id.base_url);
                output.requestFocus();
                output.setText("https://example.invalid/first");
                act.findViewById(R.id.original_toggle).performClick();
                output.setText("https://example.invalid/second");
                session.undo();
                if(!session.state().output.equals("https://example.invalid/first"))bad.add(skin+" undo="+session.state().output);
            }
            finally{
                owner.pause().stop().destroy();
            }
        }
        assertTrue(bad.toString(),bad.isEmpty());
    }

    @Test public void explicitTorVisitClosesTypingStep() throws Exception {
        Application app=setup(Appearance.Skin.ZORRO,true);
        assertTrue(SharedPreferencesUtils.setAppUseTor(app,false));
        var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,"https://example.invalid/?a=1")).setup();
        try {
            var activity=owner.get();
            var field=PurlActivity.class.getDeclaredField("session");field.setAccessible(true);
            var session=(crypto.crab.app.purl.ui.cleaning.CleaningSession)field.get(activity);
            EditText output=activity.findViewById(R.id.base_url);output.requestFocus();output.setText("https://example.invalid/first");
            assertTrue(activity.findViewById(R.id.clean_open_tor).performClick());
            final Intent launch=Shadows.shadowOf(activity).getNextStartedActivity();
            assertNotNull(launch);
            assertEquals(ExplicitVisitActivity.class.getName(),launch.getComponent().getClassName());
            assertTrue(launch.getBooleanExtra(ExplicitVisitActivity.WITH_TOR,false));
            assertEquals("https://example.invalid/first",launch.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            assertFalse(SharedPreferencesUtils.isAppUseTor(app));
            assertTrue("Click retains the typing field focus",output.hasFocus());
            output.setText("https://example.invalid/second");session.undo();
            assertEquals("https://example.invalid/first",session.state().output);
        } finally {owner.pause().stop().destroy();}
    }

    @Test public void rawRemovalSpansKeepDuplicateAndFragmentIdentity() throws Exception {
        String[] inputs={"https://example.invalid/&a=1?a=1&a=1#opaque&a=1",
                "https://www.novinky.cz/&a=1?a=1&a=1#a=1&a=1",
                "https://example.invalid/path?flag&&empty=&=v#opaque"};
        for(var skin:Appearance.Skin.values())for(int cell=0;cell<inputs.length;cell++) {
            String source=inputs[cell];Application app=setup(skin,false);
            var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,source)).setup();
            try {
                var activity=owner.get();var method=PurlActivity.class.getDeclaredMethod("strikeRemoved",String.class);method.setAccessible(true);
                List<Integer> expected=new ArrayList<>();int query=source.indexOf('?');
                if(cell==2){expected.add(source.indexOf("flag",query));expected.add(source.indexOf("empty=",query));expected.add(source.indexOf("=v",query));}
                else {int end=cell==0?source.indexOf('#'):source.length();for(int next=source.indexOf("a=1",query);next>=0&&next<end;next=source.indexOf("a=1",next+3))expected.add(next);}
                assertSpanStarts((Spanned)method.invoke(activity,source),expected);
                var field=PurlActivity.class.getDeclaredField("session");field.setAccessible(true);var session=(crypto.crab.app.purl.ui.cleaning.CleaningSession)field.get(activity);session.toggle(0);
                var render=PurlActivity.class.getDeclaredMethod("renderState",boolean.class);render.setAccessible(true);render.invoke(activity,false);
                assertSpanStarts((Spanned)method.invoke(activity,source),expected.subList(1,expected.size()));
            } finally {owner.pause().stop().destroy();}
        }
    }
    private static void assertSpanStarts(Spanned text,List<Integer> expected) {
        List<Integer> actual=new ArrayList<>();for(var span:text.getSpans(0,text.length(),StrikethroughSpan.class))actual.add(text.getSpanStart(span));assertEquals(expected,actual);
    }
    @Test public void visitHelpAndExplanationCloseTypingStep() throws Exception {
        for(var skin:Appearance.Skin.values())for(boolean why:new boolean[]{false,true}) {
            Application app=setup(skin,false);var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,"https://example.invalid/?a=1")).setup();
            try {
                var activity=owner.get();
                var field=PurlActivity.class.getDeclaredField("session");field.setAccessible(true);var session=(crypto.crab.app.purl.ui.cleaning.CleaningSession)field.get(activity);
                EditText output=activity.findViewById(R.id.base_url);output.requestFocus();output.setText("https://example.invalid/first");
                View action=why?CleaningTestRows.prepare(activity,0).findViewById(R.id.cleaning_parameter_explanation):activity.findViewById(R.id.clean_open_help);
                assertTrue(action.performClick());
                android.app.Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();assertNotNull(dialog);assertTrue(dialog.isShowing());dialog.dismiss();
                output.setText("https://example.invalid/second");session.undo();assertEquals("https://example.invalid/first",session.state().output);
                assertNull(org.robolectric.Shadows.shadowOf(activity).getNextStartedActivity());
            } finally {owner.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
        }
    }
}
