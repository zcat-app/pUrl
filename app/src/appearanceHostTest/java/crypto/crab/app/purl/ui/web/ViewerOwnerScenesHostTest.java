package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Production resources and presentation only: no preview wording/geometry overrides. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerOwnerScenesHostTest {
    @Test public void english() throws Exception { run("en"); }
    @Test public void czech() throws Exception { run("cs"); }
    @Test public void spanish() throws Exception { run("es"); }
    @Test public void russian() throws Exception { run("ru"); }
    @Test public void darkEnglishAndRussian() throws Exception { run("en",Appearance.Mode.DARK);run("ru",Appearance.Mode.DARK); }
    void run(String locale) throws Exception {run(locale,Appearance.Mode.LIGHT);}
    void run(String locale, Appearance.Mode mode) throws Exception {
        Application app=ApplicationProvider.getApplicationContext();
        List<String> issues=new ArrayList<>(), rows=new ArrayList<>();
        File out=new File("build/responsive-viewer-scenes"); assertTrue(out.isDirectory() || out.mkdirs());
        for (int[] profile:new int[][]{{411,891,100},{411,891,200},{320,480,200},{600,800,100},{600,800,200},{900,600,200}})
            for (Appearance.Skin skin:Appearance.Skin.values()) {
                SharedPreferencesUtils.setAppLanguage(app,locale);
                RuntimeEnvironment.setQualifiers(locale+"-w"+profile[0]+"dp-h"+profile[1]+"dp-"+(profile[0]>600?"land":"port")+"-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(profile[2]/100f);
                SharedPreferencesUtils.updateAppearance(app, old->Appearance.defaults().select(skin).mode(mode));
                var controller=Robolectric.buildActivity(VisitActivity.class,new Intent(app,VisitActivity.class)).setup();
                try {
                    AppearanceActivity host=controller.get(); boolean zorro=skin==Appearance.Skin.ZORRO;
                    for(String sceneName:new String[]{"PAGE_READY_TOR","INSPECT_PAUSED","INSPECT_PROMPT"}) {
                        String cell=(mode==Appearance.Mode.DARK?"dark-":"")+skin+"-"+locale+"-"+profile[0]+"-"+profile[2]+"-"+sceneName;
                        Object scene=ViewerPreview3LabelsHostTest.sceneValue(sceneName);
                        View root=host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host,R.layout.webview_activity),null,false);
                        host.setContentView(root);
                        ViewerPreview3LabelsHostTest.method("bind",AppearanceActivity.class,View.class,scene.getClass(),boolean.class,float.class)
                            .invoke(new ActualViewerSceneHostTest(),host,root,scene,zorro,profile[2]/100f);
                        float d=host.getResources().getDisplayMetrics().density;int w=Math.round(profile[0]*d),h=Math.round(profile[1]*d);
                        for(int pass=0;pass<4;pass++) {
                            ViewerPresentation.apply(root,ViewerPresentation.observe(root,true));
                            root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);
                            ViewerPreview3LabelsHostTest.method("resolveButtonIcons",View.class).invoke(null,root);
                        }
                        for(int id:new int[]{R.id.action_step,R.id.action_drop,R.id.action_run,R.id.action_reload_command,R.id.debug_prompt_keep,R.id.debug_prompt_step,R.id.debug_prompt_drop,R.id.debug_prompt_run,
                                R.id.native_forms_enable,R.id.native_forms_javascript,R.id.action_reload_label,R.id.add_address_label,R.id.advanced_label,R.id.viewer_network_details_toggle_label}) {
                            View item=root.findViewById(id);if(!(item instanceof TextView text)||!visible(item,root))continue;
                            String name=host.getResources().getResourceEntryName(id),word=ViewerJsDialogChoiceHostTest.brokenWord(text);
                            rows.add(cell+"\t"+name+"\t"+text.getText()+"\t"+text.getLineCount()+"\t"+text.getWidth()/d+"\t"+text.getContentDescription());
                            if(word!=null)issues.add(cell+" "+name+" splits "+word);
                            if(text.getLayout()==null||text.getHeight()<text.getLayout().getLineBottom(text.getLineCount()-1)+text.getCompoundPaddingTop()+text.getCompoundPaddingBottom())issues.add(cell+" "+name+" text clipped");
                            if(text.isClickable() && (text.getWidth()<48*d-1||text.getHeight()<48*d-1))issues.add(cell+" "+name+" target under 48dp");
                            if(text.getContentDescription()!=null&&!text.getContentDescription().toString().toLowerCase(java.util.Locale.ROOT).contains(text.getText().toString().toLowerCase(java.util.Locale.ROOT)))issues.add(cell+" "+name+" label absent from name");
                        }
                        if(zorro && sceneName.equals("PAGE_READY_TOR")) {
                            View help=root.findViewById(R.id.native_forms_help),button=root.findViewById(R.id.native_forms_javascript);
                            int[] a=new int[2],b=new int[2];help.getLocationInWindow(a);button.getLocationInWindow(b);
                            assertTrue(cell+": help icon vertically centred beside action",Math.abs((a[1]+help.getHeight()/2f)-(b[1]+button.getHeight()/2f))<=1);
                        }
                        if(!zorro&&sceneName.equals("INSPECT_PAUSED")) {
                            int[] commands={R.id.action_step,R.id.action_drop,R.id.action_run,R.id.action_reload_command};
                            for(int a=0;a<commands.length;a++) for(int b=a+1;b<commands.length;b++) {
                                View first=root.findViewById(commands[a]),second=root.findViewById(commands[b]);
                                int[] x=new int[2],y=new int[2];first.getLocationInWindow(x);second.getLocationInWindow(y);
                                if(android.graphics.Rect.intersects(new android.graphics.Rect(x[0],x[1],x[0]+first.getWidth(),x[1]+first.getHeight()),new android.graphics.Rect(y[0],y[1],y[0]+second.getWidth(),y[1]+second.getHeight())))issues.add(cell+" debugger commands overlap");
                            }
                        }
                        if(sceneName.equals("INSPECT_PAUSED") || sceneName.equals("PAGE_READY_TOR") && (profile[0]==411 || profile[0]==320))
                            render(root,w,h,new File(out,cell+".png"));
                    }
                } finally {controller.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
            }
        Files.write(new File(out,"rows-"+mode+"-"+locale+".tsv").toPath(),rows);
        Files.write(new File(out,"findings-"+mode+"-"+locale+".txt").toPath(),issues);
        assertTrue(issues.toString(),issues.isEmpty());
    }
    static boolean visible(View v,View root){for(View p=v;p!=null;p=p.getParent() instanceof View next?next:null){if(p.getVisibility()!=View.VISIBLE)return false;if(p==root)return true;}return false;}
    static void render(View root,int w,int h,File file)throws Exception{var bitmap=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);root.draw(new android.graphics.Canvas(bitmap));try(var stream=new java.io.FileOutputStream(file)){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream);}finally{bitmap.recycle();}}
}
