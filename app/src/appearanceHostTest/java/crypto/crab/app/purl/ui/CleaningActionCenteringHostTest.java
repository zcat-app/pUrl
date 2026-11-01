package crypto.crab.app.purl.ui;

import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.File;
import java.util.ArrayList;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class CleaningActionCenteringHostTest {
    private static final File OUT=new File("/home/ubuntu5/Projects/open/android/pUrl/.scratch/p054-clean-action-centering-20261028/gallery");
    @Test public void english()throws Exception{check("en");}
    @Test public void czech()throws Exception{check("cs");}
    @Test public void spanish()throws Exception{check("es");}
    @Test public void russian()throws Exception{check("ru");}
    private void check(String locale)throws Exception{
        Application app=ApplicationProvider.getApplicationContext();
        for(var skin:Appearance.Skin.values())for(int profile:new int[]{5,0,3})for(boolean large:new boolean[]{false,true}){
            ActualCleaningHostTest.select(app,locale,profile,skin,Appearance.Mode.LIGHT);RuntimeEnvironment.setFontScale(large?2f:1f);
            var owner=ActualCleaningCycle5HostTest.launch(app,ViewUtils.URL_TO_PROCESS,"https://example.invalid/needle/path");
            try{
                var a=owner.get();ActualCleaningCycle5HostTest.layout(a,profile,3);
                String cell=skin+"-"+locale+"-"+ActualCleaningHostTest.PROFILES[profile][0]+"-"+(large?200:100);
                ArrayList<View> actions=new ArrayList<>();
                for(int[] ids:new int[][]{{R.id.action_share,R.id.action_share_round},{R.id.action_copy,R.id.action_copy_round},{R.id.action_save,R.id.action_save_round}}){
                    View v=a.findViewById(ids[1]);if(v==null||!v.isShown())v=a.findViewById(ids[0]);
                    assertNotNull(cell,v);assertTrue(cell,v.isShown());assertTrue(cell+" target width",v.getWidth()>=96);assertTrue(cell+" target height",v.getHeight()>=96);actions.add(v);
                }
                if(skin==Appearance.Skin.CLEAR){
                    actions.add(a.findViewById(R.id.editor_route));actions.add(a.findViewById(R.id.action_preview));
                    for(int id:new int[]{R.id.cleaning_open_heading,R.id.route_scope_note}){
                        var text=(android.widget.TextView)a.findViewById(id);var layout=text.getLayout();assertNotNull(cell,layout);
                        for(int line=0;line<layout.getLineCount();line++){
                            if(profile!=3)assertEquals(cell+" Open copy line centred",layout.getWidth()/2f,(layout.getLineLeft(line)+layout.getLineRight(line))/2f,1.1f);
                            else assertEquals(cell+" wide Open copy retains start alignment",0f,layout.getLineLeft(line),1f);
                        }
                    }
                }
                if(skin==Appearance.Skin.ZORRO&&profile!=3){
                    View open=a.findViewById(R.id.action_preview);assertTrue(cell,open.isShown());actions.add(open);
                    for(View v:actions){View icon=((ViewGroup)v).getChildAt(0);assertEquals(cell+" visible icon centred in its action",v.getWidth()/2f,icon.getLeft()+icon.getWidth()/2f,1f);}
                }
                if(profile!=3){
                    ArrayList<ArrayList<View>> rows=new ArrayList<>();
                    for(View v:actions){ArrayList<View> row=null;
                        for(var r:rows){View first=r.get(0);if(first.getParent()==v.getParent()&&Math.min(first.getBottom(),v.getBottom())>Math.max(first.getTop(),v.getTop())){row=r;break;}}
                        if(row==null){row=new ArrayList<>();rows.add(row);}row.add(v);
                    }
                    for(var row:rows){ViewGroup parent=(ViewGroup)row.get(0).getParent();int left=Integer.MAX_VALUE,right=0;
                        for(View v:row){left=Math.min(left,v.getLeft());right=Math.max(right,v.getRight());}
                        float centre=parent.getPaddingLeft()+(parent.getWidth()-parent.getPaddingLeft()-parent.getPaddingRight())/2f;
                        assertEquals(cell+" each wrapped action row is centred",centre,(left+right)/2f,4.1f);
                    }
                }else if(skin==Appearance.Skin.CLEAR){
                    int left=actions.stream().mapToInt(View::getLeft).min().orElseThrow();
                    assertEquals(cell+" wide layout retains its start alignment",((ViewGroup)actions.get(0).getParent()).getPaddingLeft(),left,1);
                }
                if(profile!=3&&(locale.equals("en")||locale.equals("ru"))){assertTrue(OUT.isDirectory()||OUT.mkdirs());ActualCleaningHostTest.capture(a,a.findViewById(android.R.id.content),profile,new File(OUT,cell+".png"));}
            }finally{owner.pause().stop().destroy();}
        }
    }
}
