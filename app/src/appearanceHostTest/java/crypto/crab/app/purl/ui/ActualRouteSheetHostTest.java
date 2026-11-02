package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/**
 * The REAL PurlActivity route sheet, bound through its production showRouteChoice for default Direct, default Tor and the
 * forced onion / I2P destinations. Synthetic URLs only; no native engine, network or viewer launch runs.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualRouteSheetHostTest {
    /** A checksum-valid but meaningless v3 onion name (all-zero public key): never resolved or contacted. */
    private static String syntheticOnion() throws Exception {
        final byte[] key = new byte[32];
        final var digest = java.security.MessageDigest.getInstance("SHA3-256");
        digest.update(".onion checksum".getBytes(java.nio.charset.StandardCharsets.US_ASCII)); digest.update(key); digest.update((byte) 3);
        final byte[] sum = digest.digest(), raw = new byte[35];
        System.arraycopy(key, 0, raw, 0, 32); raw[32] = sum[0]; raw[33] = sum[1]; raw[34] = 3;
        final String alphabet = "abcdefghijklmnopqrstuvwxyz234567";
        final var out = new StringBuilder(); int buffer = 0, bits = 0;
        for (byte b : raw) { buffer = (buffer << 8) | (b & 255); bits += 8; while (bits >= 5) { out.append(alphabet.charAt((buffer >> (bits - 5)) & 31)); bits -= 5; } }
        return out + ".onion";
    }
    @Test public void boundRouteSheetRendersDefaultAndForcedRoutes() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/actual-route-sheet-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        final String[][] scenarios = {{"default-direct", "https://example.invalid/page?id=1", "false"},
                {"default-tor", "https://example.invalid/page?id=1", "true"},
                {"forced-onion", "http://" + syntheticOnion() + "/page", "false"}, {"forced-i2p", "http://synthetic.i2p/page", "false"}};
        int captures = 0;
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            final int[][] profiles = {{411, 891, 1}, {320, 480, 2}, {900, 600, 1}};
            for (int p = 0; p < profiles.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + profiles[p][0] + "dp-h" + profiles[p][1] + "dp-" + (p == 2 ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(profiles[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    for (String[] scenario : scenarios) {
                        assertTrue(SharedPreferencesUtils.setAppUseTor(application, Boolean.parseBoolean(scenario[2])));
                        final var intent = new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, scenario[1]);
                        final var controller = Robolectric.buildActivity(PurlActivity.class, intent).setup();
                        android.app.Dialog dialog = null;
                        try {
                            final var method = PurlActivity.class.getDeclaredMethod("showRouteChoice", boolean.class);
                            method.setAccessible(true);
                            method.invoke(controller.get(), false);
                            dialog = ShadowDialog.getLatestDialog();
                            assertNotNull(dialog);
                            final View content = dialog.getWindow().getDecorView();
                            final int w = profiles[p][0] * 2, h = profiles[p][1] * 2;
                            content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                            content.layout(0, 0, w, content.getMeasuredHeight());
                            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            final var canvas = new Canvas(bitmap);
                            canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(controller.get(), R.attr.purlBackground));
                            canvas.translate(0, Math.max(0, h - content.getMeasuredHeight()));
                            content.draw(canvas);
                            try (var stream = new FileOutputStream(new File(output, skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + p + "-" + scenario[0] + ".png"))) {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                            } finally { bitmap.recycle(); }
                            captures++;
                        } finally {
                            if (dialog != null) dialog.dismiss();
                            controller.pause().stop().destroy();
                            // Robolectric retains shown-dialog history until reset; each cell is independent.
                            ShadowDialog.reset();
                        }
                    }
                }
            }
        }
        assertEquals(4 * 3 * 4 * 4, captures);
    }
}
