package crypto.crab.app.purl.ui.web;
import android.app.Application;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.*;
import android.text.Selection;
import android.text.Spannable;
import android.view.View;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.*;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LibraryFinalReviewHostTest {
    private Application setup(Appearance.Skin skin){
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        Application a=ApplicationProvider.getApplicationContext();
        SharedPreferencesUtils.setAppLanguage(a,"en");
        SharedPreferencesUtils.updateAppearance(a,x->x.select(skin).mode(Appearance.Mode.LIGHT));
        return a;
    }
    @Test public void selectableCodeCopyMustStayCanonical()throws Exception{
        String canonical="7-adroitness-aardvark-adviser-absurd-aftermath-accrue";
        List<String> bad=new ArrayList<>();
        for(var skin:Appearance.Skin.values()){
            Application a=setup(skin);
            var owner=Robolectric.buildActivity(PrivateLibraryActivity.class).setup();
            try{
                var act=owner.get();
                var m=PrivateLibraryActivity.class.getDeclaredMethod("mono",String.class);
                m.setAccessible(true);
                TextView code=(TextView)m.invoke(act,canonical);
                act.setContentView(code);
                code.setText(code.getText(),TextView.BufferType.SPANNABLE);
                Selection.setSelection((Spannable)code.getText(),0,code.length());
                assertTrue(code.onTextContextMenuItem(android.R.id.copy));
                var copied=((ClipboardManager)act.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText().toString();
                if(!copied.equals(canonical))bad.add(skin+" copied="+copied.replace("\u200b","[ZWSP]"));
            }
            finally{
                owner.pause().stop().destroy();
            }
        }
        assertTrue(bad.toString(),bad.isEmpty());
    }
    @Test public void linksListMustRespectParentHeight(){
        List<String> bad=new ArrayList<>();
        for(var skin:Appearance.Skin.values()){
            Application a=setup(skin);
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try{
                var host=owner.get();
                String[] data=new String[30];
                Arrays.fill(data,"Synthetic link");
                ListView list=ViewerLinksUi.list(host,new ArrayAdapter<String>(host,android.R.layout.simple_list_item_1,data));
                list.measure(View.MeasureSpec.makeMeasureSpec(500,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(160,View.MeasureSpec.AT_MOST));
                if(list.getMeasuredHeight()>160)bad.add(skin+" measured="+list.getMeasuredHeight()+" limit=160");
            }
            finally{
                owner.pause().stop().destroy();
            }
        }
        assertTrue(bad.toString(),bad.isEmpty());
    }
    @Test public void rawLinksStateMustScrollWithinPinnedBody(){
        List<String> bad=new ArrayList<>();
        for(var skin:Appearance.Skin.values()){
            Application a=setup(skin);
            RuntimeEnvironment.setQualifiers("ru-w640dp-h360dp-land-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(2);
            SharedPreferencesUtils.setAppLanguage(a,"ru");
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try{
                var host=owner.get();
                host.getTheme().applyStyle(skin==Appearance.Skin.ZORRO?R.style.LibraryPinnedDialogsE:R.style.LibraryPinnedDialogsB,true);
                View state=ViewerLinksUi.stateView(host,skin==Appearance.Skin.ZORRO,R.string.archive_links_empty);
                var dialog=new androidx.appcompat.app.AlertDialog.Builder(host).setTitle(R.string.archive_links).setView(state).setNegativeButton(R.string.close,(d,w)->{
                }
                ).create();
                dialog.show();
                try{
                    View root=dialog.findViewById(androidx.appcompat.R.id.parentPanel);
                    root.measure(View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(500,View.MeasureSpec.AT_MOST));
                    root.layout(0,0,root.getMeasuredWidth(),root.getMeasuredHeight());
                    boolean scroll=false;
                    android.view.ViewParent parent=state.getParent();
                    while(parent instanceof View v){
                        if(v instanceof ScrollView||v instanceof androidx.core.widget.NestedScrollView)scroll=true;
                        parent=v.getParent();
                    }
                    assertTrue("State explanation has a bounded scrolling owner",state instanceof ScrollView);
                    ScrollView scrollView=(ScrollView)state;
                    android.view.ViewGroup box=(android.view.ViewGroup)scrollView.getChildAt(0);
                    View last=box.getChildAt(box.getChildCount()-1);
                    assertTrue("Long explanation can scroll",scrollView.canScrollVertically(1));
                    scrollView.scrollTo(0,box.getHeight());
                    assertTrue("Last explanation bottom is reachable",last.getBottom()-scrollView.getScrollY()<=scrollView.getHeight());
                    scrollView.scrollTo(0,0);
                    assertEquals(0,scrollView.getScrollY());
                }
                finally{
                    dialog.dismiss();
                }
            }
            finally{
                owner.pause().stop().destroy();
            }
        }
        assertTrue(bad.toString(),bad.isEmpty());
    }
}
