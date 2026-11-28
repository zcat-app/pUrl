package crypto.crab.app.purl.ui.addressbook;

import android.app.Application;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.BookmarkTransferPreview;
import crypto.crab.app.purl.model.BookmarkTransferRecord;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TransferPreviewScaleHostTest {
    private record Profile(int width, int height, float font) { }

    @Test public void lastCandidateCanBeDeselectedWithoutBindingEveryRow() throws Exception {
        Application application = ApplicationProvider.getApplicationContext();
        var coordinator = BookmarkTransferCoordinator.class.getDeclaredField("instance");
        coordinator.setAccessible(true);
        var profiles = new Profile[]{new Profile(411, 891, 1), new Profile(411, 891, 2),
                new Profile(900, 700, 1)};
        for (var skin : Appearance.Skin.values()) {
            for (var profile : profiles) {
                for (int count : new int[]{50, 100}) {
                    var direction = profile.width() > profile.height() ? "land" : "port";
                    RuntimeEnvironment.setQualifiers("en-w" + profile.width() + "dp-h" + profile.height()
                            + "dp-" + direction + "-notnight-xhdpi");
                    RuntimeEnvironment.setFontScale(profile.font());
                    assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
                    assertTrue(SharedPreferencesUtils.updateAppearance(application,
                            value -> value.select(skin).mode(Appearance.Mode.LIGHT)));
                    coordinator.set(null, null);
                    var session = BookmarkTransferCoordinator.get(application).create();
                    var rows = new ArrayList<BookmarkTransferRecord>(count);
                    for (int i = 0; i < count; i++) {
                        rows.add(new BookmarkTransferRecord("https://example.invalid/" + i, "Synthetic " + i,
                                "Topic", "Synthetic row", 1_700_000_000_000L, true));
                    }
                    session.preview = new BookmarkTransferPreview(rows, 0, Map.of());
                    session.selected = new boolean[count];
                    Arrays.fill(session.selected, true);
                    session.state = BookmarkTransferCoordinator.State.PREVIEW;
                    var state = new Bundle();
                    state.putString("bookmark_transfer_token", session.token);
                    var owner = Robolectric.buildActivity(BookmarkTransferActivity.class).setup(state);
                    try {
                        var activity = owner.get();
                        var content = (ViewGroup) activity.findViewById(android.R.id.content);
                        View root = content.getChildAt(0);
                        layout(root, profile);
                        RecyclerView list = activity.findViewById(R.id.transfer_rows);
                        assertEquals(count + 1, list.getAdapter().getItemCount());
                        assertNotNull(list.findViewHolderForAdapterPosition(0).itemView
                                .findViewById(R.id.saved_transfer_summary));
                        for (var parent = list.getParent(); parent != null; parent = parent.getParent()) {
                            assertFalse("Preview owns its scroll", parent instanceof ScrollView);
                        }
                        assertTrue("Initial display recycles", list.getChildCount() < count);

                        var manager = (LinearLayoutManager) list.getLayoutManager();
                        manager.scrollToPositionWithOffset(count, 0);
                        layout(root, profile);
                        var last = list.findViewHolderForAdapterPosition(count);
                        assertNotNull("Last candidate is reachable", last);
                        CheckBox choice = last.itemView.findViewById(R.id.transfer_row_choice);
                        assertEquals(count - 1, choice.getTag());
                        assertTrue(choice.isEnabled() && choice.isChecked());
                        choice.performClick();
                        assertFalse("The coordinator deselected the exact last candidate", session.selected[count - 1]);
                        assertTrue("End display also recycles", list.getChildCount() < count);
                    } finally {
                        owner.pause().stop().destroy();
                        coordinator.set(null, null);
                    }
                }
            }
        }
    }

    private static void layout(View root, Profile profile) {
        int width = profile.width() * 2;
        int height = profile.height() * 2;
        for (int pass = 0; pass < 3; pass++) {
            requestMeasure(root);
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, width, height);
        }
    }

    private static void requestMeasure(View view) {
        view.forceLayout();
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) requestMeasure(group.getChildAt(i));
        }
    }
}
