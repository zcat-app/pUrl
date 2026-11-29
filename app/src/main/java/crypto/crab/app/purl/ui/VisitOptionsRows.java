package crypto.crab.app.purl.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.constraintlayout.widget.ConstraintSet;
import crypto.crab.app.purl.R;

/** The two More-sheet actions choose their shared arrangement before their children are measured. Presentation only. */
public final class VisitOptionsRows extends LinearLayout {
    private final java.util.List<RowFlow> flows = new java.util.ArrayList<>();
    public VisitOptionsRows(Context context, AttributeSet attributes) { super(context, attributes); }

    @Override protected void onFinishInflate() {
        super.onFinishInflate();
        flows.add(new RowFlow(this, R.id.visit_snapshot, R.id.visit_snapshot_tile, R.id.visit_snapshot_text, R.id.visit_snapshot_chevron));
        flows.add(new RowFlow(this, R.id.visit_i2p_names, R.id.visit_i2p_names_tile, R.id.visit_i2p_names_text, R.id.visit_i2p_names_chevron));
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) {
            final int inner = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            boolean stack = false;
            for (RowFlow flow : flows) {
                final var margins = (ViewGroup.MarginLayoutParams) flow.row.getLayoutParams();
                stack |= flow.wordWouldSplit(inner - margins.leftMargin - margins.rightMargin);
            }
            for (RowFlow flow : flows) flow.arrange(stack);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private static final class RowFlow {
        final ConstraintLayout row;
        final TextView[] texts;
        final int besideExtra;
        final ConstraintSet beside = new ConstraintSet(), stacked = new ConstraintSet();
        boolean placed, isStacked;
        RowFlow(View root, int rowId, int tileId, int textId, int chevronId) {
            row = root.findViewById(rowId);
            final View tile = root.findViewById(tileId), chevron = root.findViewById(chevronId);
            final ViewGroup column = root.findViewById(textId);
            texts = new TextView[]{(TextView) column.getChildAt(0), (TextView) column.getChildAt(1)};
            final var margins = (ViewGroup.MarginLayoutParams) column.getLayoutParams();
            besideExtra = tile.getLayoutParams().width + chevron.getLayoutParams().width + margins.getMarginStart() + margins.getMarginEnd();
            beside.clone(row); stacked.clone(row);
            final int gap = Math.round(8 * root.getResources().getDisplayMetrics().density);
            stacked.clear(tileId, ConstraintSet.BOTTOM);
            stacked.connect(textId, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START, 0);
            stacked.connect(textId, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END, 0);
            stacked.connect(textId, ConstraintSet.TOP, tileId, ConstraintSet.BOTTOM, gap);
            stacked.connect(chevronId, ConstraintSet.TOP, tileId, ConstraintSet.TOP, 0);
            stacked.connect(chevronId, ConstraintSet.BOTTOM, tileId, ConstraintSet.BOTTOM, 0);
        }
        boolean wordWouldSplit(int width) {
            final int room = width - row.getPaddingLeft() - row.getPaddingRight() - besideExtra;
            for (TextView text : texts) for (String word : text.getText().toString().split("\\s+"))
                if (text.getPaint().measureText(word) + text.getCompoundPaddingLeft() + text.getCompoundPaddingRight() >= room - 1) return true;
            return false;
        }
        void arrange(boolean stack) {
            if (stack != isStacked || !placed) (stack ? stacked : beside).applyTo(row);
            isStacked = stack; placed = true;
        }
    }
}
