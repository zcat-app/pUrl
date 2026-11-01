package crypto.crab.app.purl.ui.addressbook;
import android.app.Application;
import android.content.Intent;
import android.view.View;
import androidx.recyclerview.widget.*;
import androidx.test.core.app.ApplicationProvider;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.*;
import crypto.crab.app.purl.model.UrlRecord;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SavedFinalReviewHostTest {
    private Application setup(Appearance.Skin skin){
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        Application a=ApplicationProvider.getApplicationContext();
        SharedPreferencesUtils.setAppLanguage(a,"en");
        SharedPreferencesUtils.updateAppearance(a,x->x.select(skin).mode(Appearance.Mode.LIGHT));
        return a;
    }
    @Test public void actualChipActivationMustReachFilterOwner(){
        List<String> bad=new ArrayList<>();
        for(var skin:Appearance.Skin.values()){
            Application a=setup(skin);
            var owner=Robolectric.buildActivity(VisitActivity.class,new Intent(a,VisitActivity.class)).setup();
            try{
                var host=owner.get();
                RecyclerView list=new RecyclerView(host);
                list.setLayoutManager(new LinearLayoutManager(host));
                AtomicInteger calls=new AtomicInteger();
                Set<String> selected=new HashSet<>();
                list.setAdapter(new AddressTopicRecycleAdapter(host,Arrays.asList(null,"News","Privacy"),selected,t->calls.incrementAndGet()));
                host.setContentView(list);
                list.measure(View.MeasureSpec.makeMeasureSpec(800,1073741824),View.MeasureSpec.makeMeasureSpec(1200,1073741824));
                list.layout(0,0,800,1200);
                View chip=list.getChildAt(1).findViewById(R.id.topic);
                assertNotNull(chip);
                assertFalse("Spacing wrapper is not another keyboard action",list.getChildAt(1).isFocusable());
                assertFalse("Spacing wrapper is not another click action",list.getChildAt(1).isClickable());
                chip.performClick();
                if(calls.get()!=1||!selected.contains("News"))bad.add(skin+" callback="+calls.get()+" selected="+selected);
            }
            finally{
                owner.pause().stop().destroy();
            }
        }
        assertTrue(bad.toString(),bad.isEmpty());
    }
    @Test public void interleavedGroupsAreAlreadySorted()throws Exception{
        Application a=setup(Appearance.Skin.CLEAR);
        var records=new ArrayList<UrlRecord>();
        for(String t:new String[]{
            "Privacy","News","Privacy"
        }
        ){
            UrlRecord r=new UrlRecord();
            r.topic=t;
            r.url="https://example.invalid/"+records.size();
            records.add(r);
        }
        AddressRecycleAdapter adapter=new AddressRecycleAdapter(a,records,x->{
        }
        );
        assertEquals("News",records.get(0).topic);
        assertEquals("Privacy",records.get(1).topic);
        assertEquals("Privacy",records.get(2).topic);
        var m=AddressRecycleAdapter.class.getDeclaredMethod("groupHeader",int.class);
        m.setAccessible(true);
        assertTrue(m.invoke(adapter,1).toString().contains("2"));
        assertNull(m.invoke(adapter,2));
    }
}
