package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.view.View;
import android.widget.LinearLayout;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/** The notices window must retain usable height while respecting the stage cap. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class ShareScrollViewHostTest {
    @Test public void snapUsesAvailableWholeRowsWithoutShrinkingBelowMinimum() {
        Application context = ApplicationProvider.getApplicationContext();
        ShareScrollView scroll = new ShareScrollView(context);
        LinearLayout content = column(context);
        content.addView(row(context, 100));
        LinearLayout card = column(context);
        card.setId(View.generateViewId());
        for (int n = 0; n < 3; n++) card.addView(row(context, 100));
        content.addView(card);
        scroll.addView(content);
        scroll.setShare(.6f, 200);
        scroll.setSnap(true);
        measure(scroll);
        assertEquals("use whole rows under the cap instead of a 100px viewport", 300, scroll.getMeasuredHeight());
        assertTrue(scroll.getMeasuredHeight() >= 200);
        assertTrue(scroll.getMeasuredHeight() <= 360);
    }

    @Test public void snapKeepsMinimumWhenNoWholeBoundaryFitsIt() {
        Application context = ApplicationProvider.getApplicationContext();
        ShareScrollView scroll = new ShareScrollView(context);
        LinearLayout content = column(context);
        content.addView(row(context, 100));
        content.addView(row(context, 400));
        scroll.addView(content);
        scroll.setShare(.6f, 200);
        scroll.setSnap(true);
        measure(scroll);
        assertEquals("keep the capped viewport if its only earlier boundary is too short", 360, scroll.getMeasuredHeight());
    }

    private static LinearLayout column(Application context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return layout;
    }

    private static View row(Application context, int height) {
        View view = new View(context);
        view.setId(View.generateViewId());
        view.setLayoutParams(new LinearLayout.LayoutParams(-1, height));
        return view;
    }

    private static void measure(ShareScrollView scroll) {
        scroll.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY));
    }
}
