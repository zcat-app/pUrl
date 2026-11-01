package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.cleaning.CleaningSession;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** Actual production Activity, synthetic local input. No device/touch-handle/TalkBack or heap claim. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class CleaningLazyActivityHostTest {
    @Test public void clear1057Phone() throws Exception { large(false,0); }
    @Test public void zorro1057Phone() throws Exception { large(true,0); }
    @Test public void clear1057WideLargeText() throws Exception { large(false,4); }
    @Test public void zorro1057WideLargeText() throws Exception { large(true,4); }
    @Test public void clearEditingIdentityAndRecreation() throws Exception { editing(false); }
    @Test public void zorroEditingIdentityAndRecreation() throws Exception { editing(true); }

    static String source(int n) {
        var text=new StringBuilder("https://example.com/p?");
        for(int i=0;i<n;i++){if(i>0)text.append('&');text.append('k').append(i).append("=value").append(i);}
        return text.toString();
    }
    static CleaningSession session(PurlActivity a) throws Exception {var f=PurlActivity.class.getDeclaredField("session");f.setAccessible(true);return (CleaningSession)f.get(a);}
    static void layout(PurlActivity a,int profile) {
        View root=a.findViewById(android.R.id.content);
        for(int i=0;i<4;i++){ActualCleaningHostTest.layoutContent(root,profile);ShadowLooper.idleMainLooper();}
    }
    static void select(boolean zorro,int profile){ActualCleaningHostTest.select((Application)ApplicationProvider.getApplicationContext(),"en",profile,zorro?Appearance.Skin.ZORRO:Appearance.Skin.CLEAR,Appearance.Mode.LIGHT);}
    static void bottom(PurlActivity a,int profile){ScrollView s=a.findViewById(R.id.cleaning_scroll);s.scrollTo(0,s.getChildAt(0).getHeight());layout(a,profile);}
    static void top(PurlActivity a,int profile){((ScrollView)a.findViewById(R.id.cleaning_scroll)).scrollTo(0,0);layout(a,profile);}
    static boolean belongs(View root,View child){for(View v=child;v!=null;v=v.getParent() instanceof View p?p:null)if(v==root)return true;return false;}

    void large(boolean zorro,int profile) throws Exception {
        select(zorro,profile);String original=source(1057);long start=System.nanoTime();
        var controller=Robolectric.buildActivity(PurlActivity.class,new Intent().putExtra(ViewUtils.URL_TO_PROCESS,original)).setup();
        try {
            var a=controller.get();layout(a,profile);long setup=System.nanoTime()-start;
            CleaningRowsLayout rows=a.findViewById(R.id.dynamicLayout);ScrollView scroll=a.findViewById(R.id.cleaning_scroll);
            assertEquals(1057,rows.itemCount());assertEquals(original,session(a).state().source);assertEquals(1057,session(a).state().occurrences.size());
            int initial=rows.getChildCount();assertTrue("initial="+initial,initial<30);assertTrue(rows.getMeasuredHeight()>scroll.getHeight());
            // A full jump must reach the exact final occurrence, while all existing View owners remain attached.
            bottom(a,profile);View last=rows.rowAt(1056);assertNotNull("last reachable",last);
            assertEquals("k1056 = value1056",((TextView)last.findViewById(R.id.parameter_name)).getText().toString());
            View action=last.findViewById(R.id.parameter_name_add);assertTrue(action.requestFocusFromTouch());assertTrue(action.performClick());
            assertTrue("same action stays focused",action.isFocused());assertEquals("https://example.com/p?k1056=value1056",session(a).state().output);
            assertEquals(CleaningSession.Reason.MANUAL_KEEP,session(a).state().occurrences.get(1056).reason);
            assertTrue(((TextView)last.findViewById(R.id.cleaning_parameter_label)).getText().toString().contains("1057"));
            a.findViewById(R.id.action_copy).performClick();assertEquals(session(a).state().output,((ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText().toString());
            a.findViewById(R.id.action_undo).performClick();layout(a,profile);assertEquals("https://example.com/p",session(a).state().output);assertSame(last,rows.rowAt(1056));
            // Active native selected row is retained during a far scroll; Clear's shipped row is not selectable.
            UrlTextView text=last.findViewById(R.id.parameter_name);
            if(zorro){assertTrue(text.requestFocus());Bundle selection=new Bundle();selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,8);selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,13);assertTrue(text.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,selection));}
            top(a,profile);assertSame(last,rows.rowAt(1056));assertTrue(last.isAttachedToWindow());
            if(zorro){assertEquals(8,text.getSelectionStart());assertEquals(13,text.getSelectionEnd());assertTrue(text.onTextContextMenuItem(android.R.id.copy));assertEquals("value",((ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText().toString());}
            // Existing rows are reused on repeated far traversal; no full eager inflation.
            for(int i=0;i<3;i++){bottom(a,profile);top(a,profile);}assertTrue("visited rows="+rows.getChildCount(),rows.getChildCount()<50);
            // Keyboard boundary materializes logical neighbour, not the distant last retained row.
            View first=rows.rowAt(0);assertNotNull(first);View current=first.findViewById(R.id.parameter_name_add);assertTrue(current.requestFocusFromTouch());
            for(int i=0;i<12&&!belongs(rows.rowAt(1),current);i++){current=current.focusSearch(View.FOCUS_FORWARD);assertNotNull(current);assertTrue("no skipped occurrence",belongs(first,current)||belongs(rows.rowAt(1),current));}
            assertTrue(belongs(rows.rowAt(1),current));
            // Accessibility focus prepares both logical neighbours through the real parent event path.
            last.findViewById(R.id.parameter_name_add).sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);layout(a,profile);assertNotNull(rows.rowAt(1055));
            System.out.println("CLEANING_LAZY_ACTIVITY skin="+(zorro?"E":"B")+" profile="+profile+" count="+rows.itemCount()+" initial="+initial+" visited="+rows.getChildCount()+" setupMs="+setup/1e6+" exactLastToggleUndoCopy=true retainedSelectedOwner="+zorro);
        } finally {controller.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
    }

    void editing(boolean zorro) throws Exception {
        select(zorro,0);String original="https://www.novinky.cz/a?dup=one&dup=two&flag&empty=#dop_ab_variant=0&source=hp";
        var controller=Robolectric.buildActivity(PurlActivity.class,new Intent().putExtra(ViewUtils.URL_TO_PROCESS,original)).setup();
        try {
            var a=controller.get();layout(a,0);bottom(a,0);CleaningRowsLayout rows=a.findViewById(R.id.dynamicLayout);assertEquals(6,rows.itemCount());
            // Materialize all six through ordinary scrolling, preserving duplicate and fragment ordinals.
            top(a,0);bottom(a,0);View duplicate=rows.rowAt(1);assertNotNull(duplicate);View oldAction=duplicate.findViewById(R.id.parameter_name_add);
            oldAction.performClick();assertEquals("https://www.novinky.cz/a?dup=two",session(a).state().output);
            rows.rowAt(2).findViewById(R.id.parameter_name_add).performClick();rows.rowAt(3).findViewById(R.id.parameter_name_add).performClick();rows.rowAt(5).findViewById(R.id.parameter_name_add).performClick();
            assertEquals("https://www.novinky.cz/a?dup=two&flag&empty=#source=hp",session(a).state().output);
            ((EditText)a.findViewById(R.id.base_url)).setText("https://direct.example/raw?x=1");assertTrue(session(a).state().directOutput);assertSame(duplicate,rows.rowAt(1));
            a.findViewById(R.id.action_undo).performClick();assertFalse(session(a).state().directOutput);assertEquals("https://www.novinky.cz/a?dup=two&flag&empty=#source=hp",session(a).state().output);
            a.findViewById(R.id.action_refresh).performClick();assertEquals("https://www.novinky.cz/a",session(a).state().output);
            a.findViewById(R.id.action_undo).performClick();assertEquals("https://www.novinky.cz/a?dup=two&flag&empty=#source=hp",session(a).state().output);
            assertTrue(oldAction.requestFocusFromTouch());
            ((EditText)a.findViewById(R.id.original_url)).setText("https://www.youtube.com/watch?v=first&v=second");layout(a,0);
            assertEquals("https://www.youtube.com/watch?v=first",session(a).state().output);assertFalse(duplicate.isAttachedToWindow());oldAction.performClick();assertEquals("https://www.youtube.com/watch?v=first",session(a).state().output);
            assertEquals(CleaningSession.Reason.RULE_KEEP,session(a).state().occurrences.get(0).reason);assertEquals(CleaningSession.Reason.RULE_LATER,session(a).state().occurrences.get(1).reason);
            a.findViewById(R.id.action_undo).performClick();layout(a,0);assertEquals(original,session(a).state().source);
            String output=session(a).state().output;controller.recreate();a=controller.get();layout(a,0);assertEquals(original,session(a).state().source);assertEquals(output,session(a).state().output);assertTrue(session(a).canUndo());
        } finally {controller.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
    }
}
