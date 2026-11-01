package crypto.crab.app.purl.ui.addressbook;
import android.app.Application;
import android.os.Bundle;
import android.view.*;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.*;
import crypto.crab.app.purl.model.*;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TransferPreviewScaleHostTest {
    @Test public void measureProductionPreviewRecycling()throws Exception{
        Application a=ApplicationProvider.getApplicationContext();
        for(var skin:Appearance.Skin.values())for(int[] profile:new int[][]{
            {
                411,891,1
            }
            ,{
                411,891,2
            }
            ,{
                900,700,1
            }
        }
        )for(int n:new int[]{
            50,100
        }
        ){
            RuntimeEnvironment.setQualifiers("en-w"+profile[0]+"dp-h"+profile[1]+"dp-"+(profile[0]>600?"land":"port")+"-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(profile[2]);
            SharedPreferencesUtils.setAppLanguage(a,"en");
            SharedPreferencesUtils.updateAppearance(a,x->x.select(skin).mode(Appearance.Mode.LIGHT));
            var single=BookmarkTransferCoordinator.class.getDeclaredField("instance");
            single.setAccessible(true);
            single.set(null,null);
            var session=BookmarkTransferCoordinator.get(a).create();
            List<BookmarkTransferRecord> rows=new ArrayList<>();
            for(int i=0;i<n;i++)rows.add(new BookmarkTransferRecord("https://example.invalid/"+i,"Synthetic "+i,"Topic","Synthetic row",1700000000000L,true));
            session.preview=new BookmarkTransferPreview(rows,0,new HashMap<>());
            session.selected=new boolean[n];
            Arrays.fill(session.selected,true);
            session.state=BookmarkTransferCoordinator.State.PREVIEW;
            Bundle state=new Bundle();
            state.putString("bookmark_transfer_token",session.token);
            var owner=Robolectric.buildActivity(BookmarkTransferActivity.class).create(state).start().postCreate(state).resume().visible();
            try{
                var act=owner.get();
                View root=((ViewGroup)act.findViewById(android.R.id.content)).getChildAt(0);
                int w=profile[0]*2,h=profile[1]*2;
                for(int pass=0;pass<3;pass++){
                    force(root);
                    root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                    root.layout(0,0,w,h);
                }
                RecyclerView list=act.findViewById(R.id.transfer_rows);
                System.out.println("SCALE "+skin+" "+Arrays.toString(profile)+" rows="+n+" children="+list.getChildCount()+" listHeight="+list.getHeight()+" screen="+h+" applyY="+act.findViewById(R.id.transfer_apply).getY());
                assertEquals(n,list.getAdapter().getItemCount());
                assertTrue("Preview must recycle rather than bind the full admitted collection",list.getChildCount()<n);
            }
            finally{
                owner.pause().stop().destroy();
                single.set(null,null);
            }
        }
    }
    private void force(View view){
        view.forceLayout();
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)force(g.getChildAt(i));
    }
}
