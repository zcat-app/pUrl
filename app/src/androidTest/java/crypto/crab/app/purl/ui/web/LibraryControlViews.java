package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.view.View;
import crypto.crab.app.purl.R;
import static org.junit.Assert.assertNotNull;

/** Test lookup scopes follow the actual pinned decisions; list-item controls stay in the list. */
final class LibraryControlViews {
    private LibraryControlViews() { }
    static boolean pinned(int id) {
        return id == R.id.library_keep || id == R.id.library_delete || id == R.id.library_prepare
                || id == R.id.live_save || id == R.id.live_accept || id == R.id.live_decline;
    }
    static boolean inline(Activity activity, int id) {
        final View bar = activity.findViewById(R.id.library_pinned_bar);
        return pinned(id) && bar != null && bar.getVisibility() != View.VISIBLE;
    }
    static View scope(Activity activity, int id) {
        final View scope = activity.findViewById(pinned(id) && !inline(activity, id) ? R.id.library_pinned_bar : R.id.library_rows);
        assertNotNull("Actual control container", scope);
        return scope;
    }
}
