package crypto.crab.app.purl.ui.addressbook;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/**
 * COMPOSITION ONLY: the PRODUCTION skin layouts of the Saved editor, the Saved transfer screen and the I2P trusted-names screen,
 * inflated with their shipped placeholder text and laid out in every locale/profile/skin/mode. No Activity, Realm DAO, naming
 * session or worker runs (none can run on the host and none is faked), so no list rows, validation messages, dialogs or
 * transaction states are shown or claimed; these frames only make the otherwise unviewed screens' static composition visible.
 * Asserts: every visible button keeps a 48dp target and lies inside the screen width, and no visible text is wider than the screen.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualSavedEditorTransferNamesHostTest {
    private static final int[] SCREENS = {R.layout.address_book_detail_activity, R.layout.bookmark_transfer_activity, R.layout.i2p_names_activity,
            R.layout.address_book_dialog_remove};
    // The last frame is the LEGACY delete layout, no longer used by any production screen: the editor's actual confirmation is
    // address_book_editor_delete_dialog (ActualEditorHostTest) and Saved's is address_book_delete_dialog (ActualSavedPopulatedHostTest).
    private static final String[] SCREEN_NAMES = {"saved-editor", "saved-transfer", "names", "legacy-unused-delete-layout"};

    @Test public void editorTransferAndNamesLayoutsComposeInEveryLocaleProfileSkinAndMode() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/actual-saved-editor-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        int captures = 0;
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            final int[][] profiles = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}};
            final String[] names = {"phone", "font200", "compact320x480-font200", "wide"};
            for (int p = 0; p < profiles.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + profiles[p][0] + "dp-h" + profiles[p][1] + "dp-" + (p == 3 ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(profiles[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
                    controller.setup();
                    try {
                        final AppearanceActivity host = controller.get();
                        for (int s = 0; s < SCREENS.length; s++) {
                            final View screen = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, SCREENS[s]), null, false);
                            host.setContentView(screen);
                            final float density = host.getResources().getDisplayMetrics().density;
                            final int w = Math.round(profiles[p][0] * density), h = Math.round(profiles[p][1] * density);
                            screen.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                            screen.layout(0, 0, w, h);
                            final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + names[p] + "-" + SCREEN_NAMES[s];
                            check(name, screen, w, density);
                            if (SCREEN_NAMES[s].equals("names")) {
                                // K3: with no accepted mapping the bordered/carded list frame is not drawn as a blank bar; the list itself is kept for the Activity.
                                assertNotNull(name, screen.findViewById(R.id.i2p_names_entries));
                                assertEquals(name + ": empty list frame hidden", View.GONE, screen.findViewById(R.id.i2p_names_entries_frame).getVisibility());
                            }
                            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            final var canvas = new Canvas(bitmap);
                            canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                            screen.draw(canvas);
                            try (var stream = new FileOutputStream(new File(output, name + ".png"))) {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                            } finally { bitmap.recycle(); }
                            captures++;
                        }
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
        assertEquals(4 * 4 * 4 * SCREENS.length, captures);
    }

    private static void check(String name, View screen, int width, float density) {
        walk(name, screen, screen, width, density);
    }

    private static void walk(String name, View root, View view, int width, float density) {
        if (view.getVisibility() != View.VISIBLE) return;
        int left = 0;
        for (View v = view; v != root; v = (View) v.getParent()) left += v.getLeft();
        if (view instanceof MaterialButton && view.getWidth() > 0) {
            assertTrue(name + ": button keeps a 48dp target (" + view.getHeight() + "px)", view.getHeight() >= Math.round(48 * density) - 1);
            assertTrue(name + ": button lies inside the screen width", left >= 0 && left + view.getWidth() <= width + 1);
        }
        if (view instanceof TextView text && text.getWidth() > 0 && !(view instanceof android.widget.EditText))
            assertTrue(name + ": text view is not wider than the screen", left + text.getWidth() <= width + 1);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) walk(name, root, group.getChildAt(i), width, density);
    }
}
