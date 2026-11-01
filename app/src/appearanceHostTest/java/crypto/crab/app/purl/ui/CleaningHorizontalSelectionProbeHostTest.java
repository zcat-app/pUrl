package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Selection;
import android.text.Spannable;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.utils.Appearance;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Diagnostic only. Tests a changed selection layout, not an approved product remedy.
 * It keeps the original text and native selectable owner. No production setting changes. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class CleaningHorizontalSelectionProbeHostTest {
    @Test public void clearNormal() { probe(false,0); }
    @Test public void clearEnlarged() { probe(false,1); }
    @Test public void zorroNormal() { probe(true,0); }
    @Test public void zorroEnlarged() { probe(true,1); }
    @Test public void retainedIdleClearNormal() { retained(false,0); }
    @Test public void retainedIdleZorroEnlarged() { retained(true,1); }
    static void retained(boolean zorro,int profile) {
        Application app=ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(app,"en",profile,zorro?Appearance.Skin.ZORRO:Appearance.Skin.CLEAR,Appearance.Mode.LIGHT);
        var owner=Robolectric.buildActivity(VisitActivity.class).setup();
        try {
            var host=owner.get();var frame=new FrameLayout(host);host.setContentView(frame);
            for(String kind:new String[]{"dense","unicode"}) for(int n:new int[]{8192,262144}) {
                String pattern=kind.equals("dense")?"abc&":"abc&العربية/हिन्दी/中文/👩‍💻/á/";
                String text=("https://example.com/"+pattern.repeat(n/pattern.length()+1)).substring(0,n);
                if(Character.isHighSurrogate(text.charAt(text.length()-1)))text=text.substring(0,text.length()-1);
                UrlTextView idle=new UrlTextView(host);idle.setTypeface(Typeface.MONOSPACE);idle.setTextSize(zorro?15:14);idle.setLineSpacing(0,1.3f);idle.setExtendedBreaks(zorro);idle.setTextIsSelectable(true);idle.setTextDirection(View.TEXT_DIRECTION_LTR);idle.setText(text);
                frame.addView(idle,new FrameLayout.LayoutParams(694,-2));long t=System.nanoTime();measure(idle,694);long initial=(System.nanoTime()-t)/1_000_000;
                android.text.Layout retainedLayout=idle.getLayout();int[] retainedEnds=ends(idle);
                // A lazy native selector. No ordinary wrapping or second layout is prepared during idle display.
                t=System.nanoTime();var active=new androidx.appcompat.widget.AppCompatTextView(host);active.setTypeface(idle.getTypeface());active.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,idle.getTextSize());active.setLineSpacing(idle.getLineSpacingExtra(),idle.getLineSpacingMultiplier());active.setTextDirection(idle.getTextDirection());active.setTextIsSelectable(true);active.setHorizontallyScrolling(true);active.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);active.setText(text);
                frame.addView(active,new FrameLayout.LayoutParams(694,-2));idle.setVisibility(View.INVISIBLE);idle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);measure(active,694);long enter=(System.nanoTime()-t)/1_000_000;
                assertEquals(text,active.getText().toString());
                int middle=text.indexOf("abc&",text.length()/2),last=text.lastIndexOf("abc&");
                for(int start:new int[]{text.indexOf("abc&"),middle,last}) {
                    Bundle args=new Bundle();args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,start);args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,start+3);
                    assertTrue(active.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,args));assertEquals(start,active.getSelectionStart());assertEquals(start+3,active.getSelectionEnd());
                    assertTrue(active.onTextContextMenuItem(android.R.id.copy));assertEquals("abc",((ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText().toString());
                    assertEquals(text,active.getText().toString());
                }
                t=System.nanoTime();frame.removeView(active);idle.setVisibility(View.VISIBLE);idle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);measure(idle,694);long restore=(System.nanoTime()-t)/1_000_000;
                assertSame("idle native layout is retained",retainedLayout,idle.getLayout());assertArrayEquals(retainedEnds,ends(idle));assertEquals(text,idle.getText().toString());
                System.out.println("RETAINED_HORIZONTAL skin="+(zorro?"E":"B")+" profile="+profile+" kind="+kind+" chars="+text.length()+" idleMs="+initial+" entryMs="+enter+" restoreMs="+restore+" selectedLines="+active.getLineCount()+" sameIdleLayout=true");
                frame.removeView(idle);
            }
        }finally{owner.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
    }
    static void measure(View v,int width) {
        v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        v.layout(0,0,width,v.getMeasuredHeight());
    }
    static int[] ends(UrlTextView v) {int[] a=new int[v.getLineCount()];for(int i=0;i<a.length;i++)a[i]=v.getLayout().getLineEnd(i);return a;}
    static void probe(boolean zorro,int profile) {
        Application app=ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(app,"en",profile,zorro?Appearance.Skin.ZORRO:Appearance.Skin.CLEAR,Appearance.Mode.LIGHT);
        var owner=Robolectric.buildActivity(VisitActivity.class).setup();
        try {
            var host=owner.get();var frame=new FrameLayout(host);host.setContentView(frame);
            UrlTextView field=new UrlTextView(host);field.setTypeface(Typeface.MONOSPACE);field.setTextSize(zorro?15:14);
            field.setTextDirection(View.TEXT_DIRECTION_LTR);field.setTextIsSelectable(true);field.setExtendedBreaks(zorro);
            field.setLineSpacing(0,1.3f);final int originalStrategy=field.getBreakStrategy();frame.addView(field,new FrameLayout.LayoutParams(694,-2));
            for(int n:new int[]{8192,65536,262144}) {
                String text=("https://example.com/"+"a/".repeat(n/2)).substring(0,n);
                field.setHorizontallyScrolling(false);field.setText(text);measure(field,694);
                int[] idleEnds=ends(field);assertTrue(UrlBreaks.isShaped(field.getText()));
                long t=System.nanoTime();
                // Prototype only: switching scrolling clears the old native layout/controller.
                // Real gesture/state continuity is a separate acceptance requirement.
                field.setHorizontallyScrolling(true);field.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);UrlBreaks.setPlainDisplay(field,true);measure(field,694);
                long horizontal=(System.nanoTime()-t)/1_000_000;int lines=field.getLineCount();
                assertEquals(text,field.getText().toString());assertTrue(UrlBreaks.isPlainDisplay(field));
                for(int start:new int[]{29,n/2,n-7}) {
                    Bundle args=new Bundle();args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,start);args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,start+3);
                    assertTrue(field.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,args));
                    assertEquals(start,field.getSelectionStart());assertEquals(start+3,field.getSelectionEnd());
                    assertTrue(field.onTextContextMenuItem(android.R.id.copy));
                    assertEquals(text.substring(start,start+3),((ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText().toString());
                    // Copy may schedule restoration. Keep the next probe in the same diagnostic mode.
                    UrlBreaks.setPlainDisplay(field,true);
                }
                Selection.removeSelection((Spannable)field.getText());field.setHorizontallyScrolling(false);field.setBreakStrategy(originalStrategy);
                t=System.nanoTime();UrlBreaks.setPlainDisplay(field,false);measure(field,694);long restore=(System.nanoTime()-t)/1_000_000;
                assertEquals(text,field.getText().toString());assertArrayEquals(idleEnds,ends(field));
                // Matched native ordinary wrapping, same text/paint/width. It is intentionally timed separately.
                t=System.nanoTime();UrlBreaks.setPlainDisplay(field,true);measure(field,694);long ordinary=(System.nanoTime()-t)/1_000_000;
                System.out.println("HORIZONTAL_SIMPLE skin="+(zorro?"E":"B")+" profile="+profile+" chars="+n+" horizontalMs="+horizontal+" horizontalLines="+lines+" restoreMs="+restore+" ordinaryMs="+ordinary+" ordinaryLines="+field.getLineCount());
                UrlBreaks.setPlainDisplay(field,false);
            }
        } finally {owner.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
    }
}
