package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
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
                        assertTrue(CleaningTestRows.prepare(activity, 0).findViewById(R.id.parameter_name_add).performClick());
                        assertEquals("Keeping the only parameter removes the removal note", View.GONE, activity.findViewById(R.id.original_removed_note).getVisibility());
                    }
                    if (skin == Appearance.Skin.ZORRO && locale.equals("ru") && profile == 3) {
                        final View save = activity.findViewById(R.id.action_save);
                        final View dock = activity.findViewById(R.id.clean_dock_grid);
                        assertSame(dock, save.getParent());
                        assertEquals(activity.getString(R.string.design_save), save.getContentDescription());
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
            ActualCleaningCycle5HostTest.layout(activity, 6, 3);
            final ViewGroup dock = activity.findViewById(R.id.clean_dock_grid);
            final int[] ids = {R.id.action_copy, R.id.action_share, R.id.action_save};
            assertEquals("Three result actions", ids.length, dock.getChildCount());
            final int top = dock.getChildAt(0).getTop();
            final int minimum = Math.round(48 * activity.getResources().getDisplayMetrics().density);
            for (int index = 0; index < ids.length; index++) {
                final ViewGroup action = activity.findViewById(ids[index]);
                assertSame(action, dock.getChildAt(index));
                assertEquals("130% uses one row when all labels fit", top, action.getTop());
                assertTrue(action.isShown() && action.getWidth() >= minimum && action.getHeight() >= minimum);
                final TextView label = (TextView) action.getChildAt(1);
                assertTrue(label.isShown());
                assertEquals(1, label.getLayout().getLineCount());
                assertEquals(0, label.getLayout().getEllipsisCount(0));
                assertEquals(label.getText().length(), label.getLayout().getLineEnd(0));
            }
            ((android.widget.EditText)activity.findViewById(R.id.base_url)).setText("");
            assertEquals(View.GONE,activity.findViewById(R.id.clean_dock).getVisibility());
            ((android.widget.EditText)activity.findViewById(R.id.base_url)).setText("https://example.com/restored");
            assertEquals(View.VISIBLE,activity.findViewById(R.id.clean_dock).getVisibility());
            for (int id : ids) assertTrue(activity.findViewById(id).isShown());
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
            final PurlActivity activity = owner.get();
            final View row = CleaningTestRows.prepare(activity, 0);
            final View explanation = row.findViewById(R.id.cleaning_parameter_explanation);
            final View toggle = row.findViewById(R.id.parameter_name_add);
            final ViewGroup card = row.findViewById(R.id.cleaning_parameter_row);
            final float density = activity.getResources().getDisplayMetrics().density;
            for (int width : new int[]{360, 800, 360}) {
                card.measure(View.MeasureSpec.makeMeasureSpec(Math.round(width * density), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                card.layout(0, 0, card.getMeasuredWidth(), card.getMeasuredHeight());
                final Rect reasonBounds = boundsIn(card, explanation);
                final Rect toggleBounds = boundsIn(card, toggle);
                final Rect cardBounds = new Rect(0, 0, card.getWidth(), card.getHeight());
                assertTrue(cardBounds.contains(reasonBounds));
                assertTrue(cardBounds.contains(toggleBounds));
                assertFalse(Rect.intersects(reasonBounds, toggleBounds));
                assertSame(explanation, card.findViewById(R.id.cleaning_parameter_explanation));
                assertSame(toggle, card.findViewById(R.id.parameter_name_add));
            }
            assertTrue(toggle.performClick());
            assertEquals(View.GONE, activity.findViewById(R.id.original_removed_note).getVisibility());
        } finally { owner.pause().stop().destroy(); }
    }

    private static Rect boundsIn(ViewGroup parent, View child) {
        final Rect bounds = new Rect(0, 0, child.getWidth(), child.getHeight());
        parent.offsetDescendantRectToMyCoords(child, bounds);
        return bounds;
    }
}
