package crypto.crab.app.purl.utils;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.EditText;
import crypto.crab.app.purl.R;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** Finds actual visible labels when a skin separates a control from its title. */
final class AppearanceTestViews {
    private AppearanceTestViews() { }
    static EditText originalEditor(Activity activity) {
        if (activity.findViewById(R.id.original_source).getVisibility() != View.VISIBLE)
            assertTrue(activity.findViewById(R.id.original_toggle).performClick());
        final EditText field = activity.findViewById(R.id.original_url);
        if (field.getVisibility() != View.VISIBLE)
            assertTrue(activity.findViewById(R.id.original_edit).performClick());
        assertTrue("Actual explicit original editor is shown", field.isShown());
        return field;
    }
    static TextView exactVisibleText(Activity activity, int stringResource) {
        final var matches = new ArrayList<TextView>();
        collect(activity.getWindow().getDecorView(), activity.getString(stringResource), matches);
        assertEquals("One real visible label for " + activity.getString(stringResource), 1, matches.size());
        return matches.get(0);
    }
    private static void collect(View view, String text, List<TextView> matches) {
        if (!view.isShown()) return;
        if (view instanceof TextView label && text.contentEquals(label.getText())) matches.add(label);
        if (view instanceof ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), text, matches);
    }
}
