package crypto.crab.app.purl.nym;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.FileOutputStream;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.TorBrowserContainment;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Verifies live Nym capability refresh and the updated script-unavailable notice across skins and locales. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class, shadows = P078NymCapabilityHostTest.ControlledAdmission.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class P078NymCapabilityHostTest {
    private static final String URL = "https://example.org/nym-capability-host";

    @Implements(NymReleaseAdmission.class)
    public static final class ControlledAdmission {
        static volatile boolean formsPermitted;
        static volatile boolean scriptsPermitted;

        @Implementation
        protected static boolean permitsNativeForms(Context context) {
            return formsPermitted;
        }

        @Implementation
        protected static boolean permitsScriptNetwork(Context context) {
            return scriptsPermitted && !TorBrowserContainment.isDocumentStartDisabledForTests();
        }
    }

    private Object priorProviderState;

    @org.junit.Before
    public void markProviderReady() throws Exception {
        final Class<?> startupClass = Class.forName("crypto.crab.app.purl.ui.web.ViewerProviderStartup");
        final Class<?> stateClass = Class.forName("crypto.crab.app.purl.ui.web.ViewerProviderStartup$State");
        final Object process = ReflectionHelpers.getStaticField(startupClass, "PROCESS");
        priorProviderState = ReflectionHelpers.getField(process, "state");
        final Object ready = Enum.valueOf(stateClass.asSubclass(Enum.class), "READY");
        ReflectionHelpers.setField(process, "state", ready);
    }

    @After
    public void resetFlags() throws Exception {
        ControlledAdmission.formsPermitted = false;
        ControlledAdmission.scriptsPermitted = false;
        if (priorProviderState != null) {
            final Class<?> startupClass = Class.forName("crypto.crab.app.purl.ui.web.ViewerProviderStartup");
            final Object process = ReflectionHelpers.getStaticField(startupClass, "PROCESS");
            ReflectionHelpers.setField(process, "state", priorProviderState);
            priorProviderState = null;
        }
    }

    @Test
    public void rendererCapabilitiesRefreshAfterTransientProbeFailure() {
        final Application app = configure(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 1);
        ControlledAdmission.formsPermitted = false;
        ControlledAdmission.scriptsPermitted = false;
        final var controller = Robolectric.buildActivity(NymVisitActivity.class, RequestUtils.nymViewerIntent(app, URL))
                .create().start().resume().visible();
        try {
            final NymVisitActivity activity = controller.get();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            final Object renderer = ReflectionHelpers.getField(activity, "renderer");
            assertNotNull("Expected initial blocked Nym renderer", renderer);
            // Force document-start containable so the nym_javascript_unverified branch is directly exercised.
            ReflectionHelpers.setField(activity, "torScriptsContainable", true);
            ReflectionHelpers.callInstanceMethod(activity, "configureViewer");
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            assertFalse((boolean) ReflectionHelpers.getField(renderer, "nativeFormsSupported"));
            assertFalse((boolean) ReflectionHelpers.getField(renderer, "scriptNetworkSupported"));
            final TextView notice = activity.findViewById(R.id.tor_javascript_notice);
            assertEquals(activity.getString(R.string.nym_javascript_unverified), notice.getText().toString());

            // Simulate a later successful probe in the same viewer (basic browsing + forms + scripts).
            ControlledAdmission.formsPermitted = true;
            ControlledAdmission.scriptsPermitted = true;
            ReflectionHelpers.callInstanceMethod(activity, "render");
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            assertTrue((boolean) ReflectionHelpers.getField(renderer, "nativeFormsSupported"));
            assertTrue((boolean) ReflectionHelpers.getField(renderer, "scriptNetworkSupported"));
            assertEquals(activity.getString(R.string.nym_javascript_off_notice), notice.getText().toString());

            // Simulate losing DOCUMENT_START_SCRIPT while PROXY_OVERRIDE remains supported.
            ControlledAdmission.scriptsPermitted = false;
            ReflectionHelpers.callInstanceMethod(activity, "render");
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            assertTrue((boolean) ReflectionHelpers.getField(renderer, "nativeFormsSupported"));
            assertFalse((boolean) ReflectionHelpers.getField(renderer, "scriptNetworkSupported"));
            assertEquals(activity.getString(R.string.nym_javascript_unverified), notice.getText().toString());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    @Test
    public void updatedScriptUnavailableNoticeRendersCleanlyInBothSkinsAndAllLocales() throws Exception {
        ControlledAdmission.formsPermitted = false;
        ControlledAdmission.scriptsPermitted = false;
        for (final String locale : new String[]{"en", "cs", "es", "ru"}) {
            for (final Appearance.Skin skin : Appearance.Skin.values()) {
                final Appearance.Mode mode = skin == Appearance.Skin.CLEAR ? Appearance.Mode.LIGHT : Appearance.Mode.DARK;
                for (final int scale : new int[]{1, 2}) {
                    final Application app = configure(skin, mode, locale, scale);
                    final var controller = Robolectric.buildActivity(NymVisitActivity.class,
                            RequestUtils.nymViewerIntent(app, URL)).create().start().resume().visible();
                    try {
                        final NymVisitActivity activity = controller.get();
                        Shadows.shadowOf(Looper.getMainLooper()).idle();
                        ReflectionHelpers.setField(activity, "torScriptsContainable", true);
                        ReflectionHelpers.callInstanceMethod(activity, "configureViewer");
                        Shadows.shadowOf(Looper.getMainLooper()).idle();

                        final String expected = activity.getString(R.string.nym_javascript_unverified);
                        final TextView notice = activity.findViewById(R.id.tor_javascript_notice);
                        assertEquals(locale + " " + skin, expected, notice.getText().toString());

                        final View infoButton = activity.findViewById(R.id.nym_floating_script_info);
                        assertNotNull(infoButton);
                        assertTrue(locale + " " + skin + " script info clickable", infoButton.performClick());
                        Shadows.shadowOf(Looper.getMainLooper()).idle();

                        final Object layout = ReflectionHelpers.getField(activity, "nymViewerLayout");
                        final AlertDialog dialog = ReflectionHelpers.getField(layout, "scriptDialog");
                        assertNotNull(locale + " " + skin + " script dialog shown", dialog);
                        assertTrue(dialog.isShowing());
                        final View decor = dialog.getWindow().getDecorView();
                        layoutDialog(decor);
                        final TextView message = findText(decor, expected);
                        assertNotNull(locale + " " + skin + " rendered message contains updated notice", message);
                        assertTrue(message.isShown());
                        if (message.getLayout() != null) {
                            for (int line = 0; line < message.getLineCount(); line++) {
                                assertEquals(locale + " " + skin + "@" + (scale * 100) + " line " + line,
                                        0, message.getLayout().getEllipsisCount(line));
                            }
                        }

                        if ("en".equals(locale) || scale == 1) {
                            capture(decor, skin.name().toLowerCase() + "-" + mode.name().toLowerCase()
                                    + "-" + locale + "-" + (scale * 100));
                        }
                        dialog.dismiss();
                    } finally {
                        controller.pause().stop().destroy();
                    }
                }
            }
        }
    }

    private static Application configure(Appearance.Skin skin, Appearance.Mode mode, String locale, int scale) {
        RuntimeEnvironment.setQualifiers(locale + "-w411dp-h891dp-port-"
                + (mode == Appearance.Mode.DARK ? "night" : "notnight") + "-xhdpi");
        RuntimeEnvironment.setFontScale(scale);
        final var app = ApplicationProvider.<Application>getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(app, locale));
        assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin).mode(mode)));
        SharedPreferencesUtils.setAppUseTor(app, false);
        return app;
    }

    private static TextView findText(View view, String expected) {
        if (view instanceof TextView text && text.getText() != null && text.getText().toString().contains(expected)) {
            return text;
        }
        if (view instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                final TextView found = findText(group.getChildAt(i), expected);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void layoutDialog(View decor) {
        for (int pass = 0; pass < 3; pass++) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(760, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST));
            decor.layout(0, 0, Math.max(1, decor.getMeasuredWidth()), Math.max(1, decor.getMeasuredHeight()));
            ShadowLooper.idleMainLooper();
        }
    }

    private static void capture(View view, String name) throws Exception {
        final String output = System.getProperty("purl.p078.previews", System.getenv("PURL_P078_PREVIEWS"));
        if (output == null || output.isEmpty()) return;
        final var dir = new File(output);
        if (!dir.isDirectory()) assertTrue(dir.mkdirs());
        final int width = Math.max(1, view.getWidth());
        final int height = Math.max(1, view.getHeight());
        final Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try (var stream = new FileOutputStream(new File(dir, name + ".png"))) {
            view.draw(new Canvas(bitmap));
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            bitmap.recycle();
        }
    }
}
