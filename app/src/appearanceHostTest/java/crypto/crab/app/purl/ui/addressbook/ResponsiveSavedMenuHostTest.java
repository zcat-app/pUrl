package crypto.crab.app.purl.ui.addressbook;
import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.*;
import crypto.crab.app.purl.utils.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ResponsiveSavedMenuHostTest {
 @Test public void translatedMenusUseAvailableWidthAndKeepEveryWord() throws Exception {
  Application app=ApplicationProvider.getApplicationContext();
  for(String locale:new String[]{"en","cs","es","ru"}) for(int w:new int[]{320,411,600,900}) for(int scale:new int[]{1,2}) for(var skin:Appearance.Skin.values()) {
   RuntimeEnvironment.setQualifiers(locale+"-w"+w+"dp-h800dp-port-notnight-xhdpi"); RuntimeEnvironment.setFontScale(scale);
   SharedPreferencesUtils.setAppLanguage(app,locale); SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin));
   var controller=Robolectric.buildActivity(VisitActivity.class,new Intent(app,VisitActivity.class)).setup();
   try {
    var host=controller.get(); float d=host.getResources().getDisplayMetrics().density;
    View menu=host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host,R.layout.address_book_menu),null,false);
    int width=AddressRecycleAdapter.menuWidth(menu,Math.round(w*d));
    assertTrue(width<=Math.round((w-32)*d));
    menu.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2000,View.MeasureSpec.AT_MOST));
    menu.layout(0,0,width,menu.getMeasuredHeight());
    for(int id:new int[]{R.id.address_menu_visit_label,R.id.address_menu_copy_label,R.id.address_menu_edit_label,R.id.address_menu_delete_label}) {
     TextView text=menu.findViewById(id);var layout=text.getLayout();String value=text.getText().toString();
     for(int line=0;line<layout.getLineCount()-1;line++) {int end=layout.getLineEnd(line);assertFalse(locale+"/"+skin+"/"+w+"/"+scale+": broken "+value,end>0&&end<value.length()&&Character.isLetter(value.charAt(end-1))&&Character.isLetter(value.charAt(end)));}
     assertEquals(value.length(),layout.getLineEnd(layout.getLineCount()-1));
     assertTrue(((View)text.getParent()).getHeight()>=48*d-1);
    }
   }finally{controller.pause().stop().destroy();}
  }
 }
}
