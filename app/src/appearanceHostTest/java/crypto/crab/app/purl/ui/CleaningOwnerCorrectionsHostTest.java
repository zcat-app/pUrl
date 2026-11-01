package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class CleaningOwnerCorrectionsHostTest {
    @Test public void removalNoteDescribesActualMarksAndSaveHasAnActionName() {
        final Application app = ApplicationProvider.getApplicationContext();
        for (String locale : new String[]{"en", "cs", "es", "ru"}) for (Appearance.Skin skin : Appearance.Skin.values())
            for (int profile : new int[]{0,3}) for (String url : new String[]{"https://example.com/path", "https://example.com/path?utm_source=test"}) {
                ActualCleaningHostTest.select(app, locale, profile, skin, Appearance.Mode.LIGHT);
                var owner = Robolectric.buildActivity(PurlActivity.class, new Intent(app, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, url)).setup();
                try {
                    PurlActivity activity = owner.get();
                    TextView original = activity.findViewById(R.id.original_view);
                    CharSequence value = original.getText();
                    boolean marked = value instanceof android.text.Spanned spans && spans.getSpans(0, value.length(), android.text.style.StrikethroughSpan.class).length > 0;
                    assertEquals(url, value.toString());
                    assertEquals(url.contains("utm_source"), marked);
                    assertEquals(marked ? View.VISIBLE : View.GONE, activity.findViewById(R.id.original_removed_note).getVisibility());
                    if (marked) {
                        assertTrue(activity.findViewById(R.id.parameter_name_add).performClick());
                        assertEquals("Keeping the only parameter removes the removal note", View.GONE, activity.findViewById(R.id.original_removed_note).getVisibility());
                    }
                    if (skin == Appearance.Skin.ZORRO && locale.equals("ru") && profile == 3) {
                        View panel = activity.findViewById(R.id.route_inline);
                        assertNotNull(panel);
                        assertTrue("Save needs a verb", containsName(panel, "Добавить в адресную книгу"));
                    }
                } finally { owner.pause().stop().destroy(); org.robolectric.shadows.ShadowDialog.reset(); }
            }
    }
    @Test public void zorroKeepsTheRowWhenWordsFitAndHidesEmptyOutputActions() {
        Application app=ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(app,"en",6,Appearance.Skin.ZORRO,Appearance.Mode.LIGHT);
        var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,"https://example.com/path")).setup();
        try {
            PurlActivity activity=owner.get();
            android.widget.GridLayout dock=activity.findViewById(R.id.clean_dock_grid);
            assertEquals("130% does not force a grid when words fit",4,dock.getColumnCount());
            ((android.widget.EditText)activity.findViewById(R.id.base_url)).setText("");
            assertEquals(View.GONE,activity.findViewById(R.id.clean_dock).getVisibility());
            ((android.widget.EditText)activity.findViewById(R.id.base_url)).setText("https://example.com/restored");
            assertEquals(View.VISIBLE,activity.findViewById(R.id.clean_dock).getVisibility());
        } finally {owner.pause().stop().destroy();}
    }
    @Test public void clearResultHasOneVisibleLabelAndRemainsEditable() {
        Application app=ApplicationProvider.getApplicationContext();
        for(String locale:new String[]{"en","cs","es","ru"}) for(int profile:new int[]{0,2,3,4}) {
            ActualCleaningHostTest.select(app,locale,profile,Appearance.Skin.CLEAR,Appearance.Mode.LIGHT);
            var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,"https://example.com/path")).setup();
            try {
                PurlActivity activity=owner.get();
                TextView heading=activity.findViewById(R.id.cleaning_output_label);
                android.widget.EditText field=activity.findViewById(R.id.base_url);
                assertEquals(View.VISIBLE,heading.getVisibility());
                assertEquals(field.getId(),heading.getLabelFor());
                assertEquals(View.GONE,activity.findViewById(R.id.cleaning_output_legend).getVisibility());
                assertNotNull(field.getKeyListener());
                field.setText("https://example.com/edited");
                assertEquals("https://example.com/edited",field.getText().toString());
            }finally{owner.pause().stop().destroy();org.robolectric.shadows.ShadowDialog.reset();}
        }
    }
    @Test public void parameterControlsAdaptToTheirPaneAndKeepTheSameState() {
        Application app=ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(app,"ru",4,Appearance.Skin.CLEAR,Appearance.Mode.LIGHT);
        var owner=Robolectric.buildActivity(PurlActivity.class,new Intent(app,PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS,"https://example.com/?utm_source=test")).setup();
        try {
            var activity=owner.get(); View why=activity.findViewById(R.id.parameter_why),toggle=activity.findViewById(R.id.parameter_name_add);
            android.widget.LinearLayout row=(android.widget.LinearLayout)((View)activity.findViewById(R.id.parameter_name).getParent()).getParent();float d=activity.getResources().getDisplayMetrics().density;
            for(int width:new int[]{360,800,360}) {
                for(int pass=0;pass<3;pass++){row.measure(View.MeasureSpec.makeMeasureSpec(Math.round(width*d),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(4000,View.MeasureSpec.AT_MOST));row.layout(0,0,row.getMeasuredWidth(),row.getMeasuredHeight());}
                assertEquals(width==800?android.widget.LinearLayout.HORIZONTAL:android.widget.LinearLayout.VERTICAL,row.getOrientation());
                assertSame(why,activity.findViewById(R.id.parameter_why));assertSame(toggle,activity.findViewById(R.id.parameter_name_add));
            }
            assertTrue(toggle.performClick());
            assertEquals(View.GONE,activity.findViewById(R.id.original_removed_note).getVisibility());
        }finally{owner.pause().stop().destroy();}
    }
    private static boolean containsName(View view, String name) {
        if (name.contentEquals(view.getContentDescription() == null ? "" : view.getContentDescription())) return true;
        if (view instanceof android.view.ViewGroup group) for (int i=0;i<group.getChildCount();i++) if (containsName(group.getChildAt(i), name)) return true;
        return false;
    }
}
