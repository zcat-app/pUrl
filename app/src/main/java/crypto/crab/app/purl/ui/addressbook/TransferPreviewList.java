package crypto.crab.app.purl.ui.addressbook;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import androidx.recyclerview.widget.RecyclerView;

/** A recycling preview viewport inside the transfer page's scrolling content. */
public final class TransferPreviewList extends RecyclerView {
    public TransferPreviewList(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (View.MeasureSpec.getMode(heightSpec) == View.MeasureSpec.UNSPECIFIED) {
            // ScrollView's remaining-height hint can reach zero after the summary cards.
            // An unbounded zero hint makes LinearLayoutManager inflate the entire import.
            // Keep a finite, screen-relative viewport; wider panes retain their supplied hint.
            final int hint = View.MeasureSpec.getSize(heightSpec);
            final int fallback = Math.max(1, Math.round(getResources().getConfiguration().screenHeightDp
                    * getResources().getDisplayMetrics().density * 0.5f));
            heightSpec = View.MeasureSpec.makeMeasureSpec(hint > 0 ? hint : fallback, View.MeasureSpec.AT_MOST);
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
