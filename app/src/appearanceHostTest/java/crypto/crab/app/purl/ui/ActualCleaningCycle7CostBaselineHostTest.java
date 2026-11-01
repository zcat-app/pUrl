package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import java.util.IdentityHashMap;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * Matched-baseline evidence for the Clear whole-Activity cost (cycle 7, Root steering): the ORIGINAL cleaning screen's editable fields are built from the ORIGINAL attributes
 * (original app `purl_activity.xml`: an EditText inside a ScrollView inside a fixed 75dp RelativeLayout, textUri|textMultiLine|textNoSuggestions, gravity top|start, 16sp,
 * 4dp padding, platform default font, break strategy and hyphenation) and measured with the same forced passes as the current screen; Clear's current field attributes are
 * measured alone for the cost of one layout. Test-only counting subclass, no production class is touched. Numbers are printed (COSTBASE lines); only structural relations are asserted.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle7CostBaselineHostTest {
    /** Counts onMeasure calls and distinct layout objects of one field. */
    static final class CountingEdit extends AppCompatEditText {
        int measures;
        final Map<Object, Boolean> layouts = new IdentityHashMap<>();
        CountingEdit(Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) { measures++; super.onMeasure(w, h); if (getLayout() != null) layouts.put(getLayout(), true); }
    }

    static final int WIDTH = 822;      // 411dp at xhdpi, the phone profile

    /** The original screen's field, attribute for attribute. */
    static CountingEdit originalField(Context ctx, String text) {
        final float d = ctx.getResources().getDisplayMetrics().density;
        final var e = new CountingEdit(ctx);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setBackground(null);
        e.setHint("hint");
        e.setPadding(Math.round(4 * d), Math.round(4 * d), Math.round(4 * d), Math.round(4 * d));
        e.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
        e.setText(text);
        final var lp = new ViewGroup.MarginLayoutParams(-1, -2);
        lp.setMarginEnd(Math.round(5 * d));
        e.setLayoutParams(lp);
        return e;
    }

    /** RelativeLayout(75dp, margins) > ScrollView > EditText, twice, in a vertical column: the original screen's two editable boxes. */
    static LinearLayout originalColumn(Context ctx, String text, CountingEdit[] fields) {
        final float d = ctx.getResources().getDisplayMetrics().density;
        final var column = new LinearLayout(ctx);
        column.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < 2; i++) {
            final var box = new RelativeLayout(ctx);
            final var lp = new LinearLayout.LayoutParams(-1, Math.round(75 * d));
            lp.setMargins(Math.round(5 * d), Math.round(5 * d), Math.round(5 * d), 0);
            box.setLayoutParams(lp);
            final var scroll = new ScrollView(ctx);
            fields[i] = originalField(ctx, text);
            scroll.addView(fields[i]);
            box.addView(scroll, new RelativeLayout.LayoutParams(-1, -1));
            column.addView(box);
        }
        return column;
    }

    static void forcePasses(View root, int passes) {
        for (int i = 0; i < passes; i++) {
            force(root);
            root.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, WIDTH, 1600);
        }
    }
    static void force(View v) { v.forceLayout(); if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) force(g.getChildAt(i)); }

    @Test public void originalOwnerCostOfTheTwoEditableFields() {
        // cycle 9: at the phone profile's own density (WIDTH is its 411dp at xhdpi); before, the host default density 1.0 gave half the phone's lines
        ActualCleaningHostTest.select((Application) ApplicationProvider.getApplicationContext(), "en", 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
        final var ctx = new android.view.ContextThemeWrapper((Application) ApplicationProvider.getApplicationContext(), androidx.appcompat.R.style.Theme_AppCompat_Light);
        for (final int n : new int[]{4096, 32768, 262144}) {
            final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(n - 20);
            final var fields = new CountingEdit[2];
            final var column = originalColumn(ctx, text, fields);
            final long start = System.nanoTime();
            forcePasses(column, 4);        // the first layout plus the same three forced passes the current screen is given
            final long ms = (System.nanoTime() - start) / 1_000_000;
            System.out.println("COSTBASE original-structure n=" + n + " fields=2 passes=4 totalMs=" + ms + " onMeasure(field0)=" + fields[0].measures + " distinctLayouts(field0)=" + fields[0].layouts.size()
                    + " lines=" + fields[0].getLayout().getLineCount() + " breakStrategy=" + fields[0].getBreakStrategy() + " hyphenation=" + fields[0].getHyphenationFrequency());
        }
    }

    /** One layout of Clear's CURRENT field (its production attributes) at its production width, fresh view each time: the cost the platform charges per rebuild. */
    @Test public void clearFieldCostOfOneLayoutAndTheCurrentScreenInSitu() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (final int n : new int[]{4096, 32768}) {
            final String text = "https://example.com/" + ActualCleaningCycle7HostTest.dense(n - 20);
            ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final long t0 = System.nanoTime();
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, text);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, 0, 3);
                final long wholeMs = (System.nanoTime() - t0) / 1_000_000;
                final var field = (EditText) activity.findViewById(crypto.crab.app.purl.R.id.base_url);
                final int w = field.getWidth();
                long sum = 0;
                for (int i = 0; i < 3; i++) {
                    final var fresh = new EditText(field.getContext());
                    fresh.setInputType(field.getInputType()); fresh.setTypeface(field.getTypeface()); fresh.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, field.getTextSize());
                    fresh.setLineSpacing(field.getLineSpacingExtra(), field.getLineSpacingMultiplier()); fresh.setBreakStrategy(field.getBreakStrategy()); fresh.setHyphenationFrequency(field.getHyphenationFrequency());
                    fresh.setPadding(field.getPaddingLeft(), field.getPaddingTop(), field.getPaddingRight(), field.getPaddingBottom());
                    fresh.setText(text);
                    final long s = System.nanoTime();
                    fresh.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    sum += System.nanoTime() - s;
                }
                final long oneLayoutMs = sum / 3_000_000;
                System.out.println("COSTBASE clear-current n=" + n + " wholeActivityLaunchAndLayoutMs=" + wholeMs + " oneLayoutOfTheCurrentFieldMs=" + oneLayoutMs + " impliedLayoutsInTheScreen="
                        + (oneLayoutMs == 0 ? -1 : wholeMs / oneLayoutMs) + " fieldWidth=" + w + " breakStrategy=" + field.getBreakStrategy() + " hyphenation=" + field.getHyphenationFrequency() + " lineSpacingMult=" + field.getLineSpacingMultiplier() + " textSize=" + field.getTextSize());
            } finally { controller.pause().stop().destroy(); }
        }
    }
}
