package crypto.crab.app.purl.ui;

import android.app.Application;
import android.os.Looper;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButtonToggleGroup;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
public class VisitFinalReviewHostTest {
    @Test public void settingsReturnRefreshesDefaultWithoutReplacingThisVisit() {
        Application app=ApplicationProvider.getApplicationContext();
        for(var skin:Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
            SharedPreferencesUtils.setAppLanguage(app,"en");
            SharedPreferencesUtils.setAppUseTor(app,false);
            SharedPreferencesUtils.updateAppearance(app,old->old.select(skin).mode(Appearance.Mode.LIGHT));
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                ((EditText)owner.get().findViewById(R.id.visit_url)).setText("https://example.invalid/draft");
                owner.pause().stop();
                SharedPreferencesUtils.setAppUseTor(app,true);
                owner.start().resume();
                VisitActivity activity=owner.get();
                assertEquals(R.id.visit_route_direct,((MaterialButtonToggleGroup)activity.findViewById(R.id.visit_route_group)).getCheckedButtonId());
                assertEquals(activity.getString(R.string.design_sheet_route_global,activity.getString(R.string.archive_route_tor)),
                        ((TextView)activity.findViewById(R.id.visit_route_scope)).getText().toString());
                assertEquals("https://example.invalid/draft",((EditText)activity.findViewById(R.id.visit_url)).getText().toString());
                assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
            } finally {owner.pause().stop().destroy();}
        }
    }

    @Test public void languageReturnRecreatesAndRetainsDraftAndPerVisitRoute() {
        Application app=ApplicationProvider.getApplicationContext();
        for(var skin:Appearance.Skin.values())for(String[] languages:new String[][]{{"en","es"},{"cs","ru"}}) {
            RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
            SharedPreferencesUtils.setAppLanguage(app,languages[0]);
            SharedPreferencesUtils.setAppUseTor(app,false);
            SharedPreferencesUtils.updateAppearance(app,old->old.select(skin).mode(Appearance.Mode.LIGHT));
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                ((EditText)owner.get().findViewById(R.id.visit_url)).setText("https://example.invalid/draft");
                ((MaterialButtonToggleGroup)owner.get().findViewById(R.id.visit_route_group)).check(R.id.visit_route_tor);
                owner.pause().stop();
                SharedPreferencesUtils.setAppLanguage(app,languages[1]);
                owner.start().resume();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                VisitActivity activity=owner.get();
                assertEquals(languages[1],activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                assertEquals("https://example.invalid/draft",((EditText)activity.findViewById(R.id.visit_url)).getText().toString());
                assertEquals(R.id.visit_route_tor,((MaterialButtonToggleGroup)activity.findViewById(R.id.visit_route_group)).getCheckedButtonId());
                assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
            } finally {owner.pause().stop().destroy();}
        }
    }
}
