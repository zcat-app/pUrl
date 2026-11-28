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
                final boolean zorro = skin == Appearance.Skin.ZORRO;
                final ViewGroup result = a.findViewById(zorro ? R.id.clean_dock_grid : R.id.cleaning_primary_actions_flow);
                assertActionRows(cell + " result", result, zorro,
                        zorro ? new int[]{R.id.action_copy, R.id.action_share, R.id.action_save}
                                : new int[]{R.id.action_share, R.id.action_copy, R.id.action_save});
                assertActionRows(cell + " Visit", a.findViewById(R.id.cleaning_open_actions_flow), false,
                        new int[]{R.id.action_preview, R.id.clean_open_tor, R.id.clean_open_nym, R.id.action_open_link});
                if(profile!=3&&(locale.equals("en")||locale.equals("ru"))){assertTrue(OUT.isDirectory()||OUT.mkdirs());ActualCleaningHostTest.capture(a,a.findViewById(android.R.id.content),profile,new File(OUT,cell+".png"));}
            }finally{owner.pause().stop().destroy();}
        }
    }

    private static void assertActionRows(String cell, ViewGroup group, boolean dock, int[] ids) {
        assertNotNull(cell, group);
        assertEquals(cell, ids.length, group.getChildCount());
        final int target = Math.round(group.getResources().getDisplayMetrics().density * 48);
        final float centre = (group.getPaddingLeft() + group.getWidth() - group.getPaddingRight()) / 2f;
        final ArrayList<View> row = new ArrayList<>();
        for (int index = 0; index < ids.length; index++) {
            final View action = group.getChildAt(index);
            assertEquals(cell, ids[index], action.getId());
            assertTrue(cell, action.isShown() && action.getWidth() >= target && action.getHeight() >= target);
            if (dock) {
                final View icon = ((ViewGroup) action).getChildAt(0);
                assertEquals(cell + " dock icon centred", action.getWidth() / 2f,
                        icon.getLeft() + icon.getWidth() / 2f, 1f);
            }
            if (!row.isEmpty() && action.getTop() != row.get(0).getTop()) {
                assertCentredRow(cell, row, centre);
                row.clear();
            }
            row.add(action);
        }
        assertCentredRow(cell, row, centre);
    }

    private static void assertCentredRow(String cell, ArrayList<View> row, float centre) {
        assertEquals(cell + " action row centred", centre,
                (row.get(0).getLeft() + row.get(row.size() - 1).getRight()) / 2f, 2f);
    }
}
