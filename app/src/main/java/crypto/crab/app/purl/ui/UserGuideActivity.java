package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;

/**
 * Activity for User Guide Screen that tries to explain features of the app.
 *
 * todo: check if not obsolete
 */
public class UserGuideActivity extends AppCompatActivity {

    //enum for dedicated screen/section of the user guide
    enum Page {
        HOW_TO(R.layout.guide_trigger),
        ADJUST(R.layout.guide_adjust),
        DICTIONARY(R.layout.guide_dictionary);

        final int layoutId;

        Page(final int layoutId) {
            this.layoutId = layoutId;
        }
    }

    private final Page[] pages = {Page.HOW_TO, Page.ADJUST, Page.DICTIONARY};
    private int pageIndex;
    private Button next;
    private Button back;
    private LinearLayout dynamicLayout;
    private ScrollView scrollView;


    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);

        setContentView(R.layout.guide_activity);
        pageIndex = 0;

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });

        scrollView = findViewById(R.id.scroll_view);
        dynamicLayout = findViewById(R.id.dynamic_guide_layout);

        next = findViewById(R.id.next);
        next.setOnClickListener(v -> {
            setPage(pageIndex + 1);
        });

        back = findViewById(R.id.back);
        back.setOnClickListener(v->{
            setPage(pageIndex - 1);
        });

        setPage(pageIndex);
    }

    private void setPage(final int modifiedIndex) {
        if (modifiedIndex < 0 || modifiedIndex > 2) {
            return;
        }

        if (modifiedIndex == 0) {
            back.setVisibility(GONE);
        }
        else {
            back.setVisibility(VISIBLE);
        }

        if (modifiedIndex == 2) {
            next.setVisibility(GONE);
        }
        else {
            next.setVisibility(VISIBLE);
        }

        pageIndex = modifiedIndex;

        dynamicLayout.removeAllViews();
        View view = LayoutInflater.from(this).inflate(pages[pageIndex].layoutId, dynamicLayout, false);
        dynamicLayout.addView(view);

        scrollView.scrollTo(0,0);
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }

}
