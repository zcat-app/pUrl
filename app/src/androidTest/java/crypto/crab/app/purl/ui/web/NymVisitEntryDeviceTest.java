package crypto.crab.app.purl.ui.web;

import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.CleanupPreview;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pPreparationService;
import crypto.crab.app.purl.nym.NymVisitActivity;
import crypto.crab.app.purl.nym.NymWorkerService;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.ui.AboutActivity;
import crypto.crab.app.purl.ui.PurlActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ExternalBrowserUtils;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Local entry/refusal checks for the qualification build. No worker fixture or public destination. */
@RunWith(AndroidJUnit4.class)
public final class NymVisitEntryDeviceTest {
    private static final String ONION = "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/";
    private static final String EEPSITE = "https://demo.i2p/";
    private static final String[] INELIGIBLE_WEB = {
            "http://example.org/", "https://example.org:444/", "https://127.0.0.1/",
            "https://node.local/", "https://sample:fixture@node.local/"
    };

    @Test public void unverifiedReleaseLeavesTheFixedViewerUnavailableAcrossRecreation() {
        final var app = InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationInfo();
        assumeTrue("Use a debuggable build or a non-ARM64 test device for this refusal case",
                (app.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0
                        || Build.SUPPORTED_ABIS.length == 0 || !"arm64-v8a".equals(Build.SUPPORTED_ABIS[0]));
        checkRefusal("https://example.org/nym-entry", R.string.nym_start_unavailable);
    }

    @Test public void anOnionInAnExplicitNymEntryCannotStartTorOrLoad() {
        checkRefusal(ONION, R.string.nym_destination_unavailable);
    }

    @Test public void anEepsiteInAnExplicitNymEntryCannotStartI2pOrLoad() {
        checkRefusal(EEPSITE, R.string.nym_destination_unavailable);
    }

    @Test public void visitAndCleaningOpenTheExactUrlThroughTheFixedNymEntryInBothSkins() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        final var oldAppearance = SharedPreferencesUtils.getAppearance(context);
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final String url = "https://example.org/exact-nym-link?keep=1";
        final var launches = new ArrayList<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                launches.add(new Intent(intent));
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, true));
            for (Appearance.Skin skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> appearance.select(skin)));
                try (final var visit = ActivityScenario.launch(VisitActivity.class);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(visit)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        BoundedActivityAction.onActivity(visit, activity -> {
                            final EditText field = activity.findViewById(R.id.visit_url);
                            final MaterialButton nym = activity.findViewById(R.id.visit_route_nym);
                            final var open = activity.findViewById(R.id.visit_open);
                            field.setText(url);
                            assertTrue(nym.isEnabled());
                            nym.performClick();
                            assertTrue(nym.isChecked());
                            assertTrue(launches.isEmpty());
                            assertTrue(open.performClick());
                            assertNymLaunch(context, launches, url, true);
                            for (String hidden : new String[]{ONION, EEPSITE}) {
                                field.setText(hidden);
                                assertTrue(nym.isChecked());
                                assertFalse(nym.isEnabled());
                                assertEquals(View.GONE, activity.findViewById(R.id.visit_route_group).getVisibility());
                                assertTrue(open.isEnabled());
                                field.onEditorAction(EditorInfo.IME_ACTION_GO);
                                assertEquals(1, launches.size());
                                final Intent fixed = launches.remove(0);
                                final Class<?> expected = hidden.equals(ONION) ? WebActivity.class
                                        : crypto.crab.app.purl.i2p.I2pVisitActivity.class;
                                assertEquals(expected.getName(), fixed.getComponent().getClassName());
                                assertEquals(hidden, fixed.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                            }
                            field.setText(url);
                            assertTrue(nym.isChecked() && nym.isEnabled());
                            for (String refused : INELIGIBLE_WEB) {
                                field.setText(refused);
                                assertTrue(nym.isChecked());
                                assertFalse(nym.isEnabled());
                                assertFalse(open.isEnabled());
                                final TextView description = activity.findViewById(R.id.visit_route_desc);
                                assertEquals(activity.getString(R.string.nym_destination_unavailable),
                                        description.getText().toString());
                                field.onEditorAction(EditorInfo.IME_ACTION_GO);
                                open.performClick();
                                assertTrue(launches.isEmpty());
                            }
                            final MaterialButton tor = activity.findViewById(R.id.visit_route_tor);
                            tor.performClick();
                            assertTrue(tor.isChecked());
                            assertFalse(nym.isChecked());
                            assertTrue(open.isEnabled());
                            field.setText(url);
                            assertTrue(nym.isEnabled());
                        });
                    } finally { instrumentation.removeMonitor(monitor); }
                }
                final var incoming = new Intent(context, PurlActivity.class)
                        .putExtra(ViewUtils.URL_TO_PROCESS, "https://example.org/?utm_source=synthetic");
                try (final var editor = ActivityScenario.<PurlActivity>launch(incoming);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(editor)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        BoundedActivityAction.onActivity(editor, activity -> {
                            ((EditText) activity.findViewById(R.id.base_url)).setText(url);
                            assertTrue(launches.isEmpty());
                            final View nym = activity.findViewById(R.id.clean_open_nym);
                            assertTrue(nym.isShown() && nym.isEnabled());
                            assertTrue(nym.performClick());
                            assertNymLaunch(context, launches, url, true);
                            for (String hidden : new String[]{ONION, EEPSITE}) {
                                ((EditText) activity.findViewById(R.id.base_url)).setText(hidden);
                                assertEquals(View.GONE, nym.getVisibility());
                                assertEquals(View.GONE, activity.findViewById(R.id.action_open_link).getVisibility());
                                final var fixed = activity.<TextView>findViewById(R.id.action_preview);
                                assertEquals(activity.getString(EEPSITE.equals(hidden)
                                        ? R.string.design_route_i2p : R.string.archive_route_tor), fixed.getText().toString());
                                assertTrue(fixed.performClick());
                                assertEquals(1, launches.size());
                                final var request = launches.remove(0);
                                assertEquals(RequestUtils.viewerIntent(context, hidden).getComponent(), request.getComponent());
                                assertEquals(hidden, request.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                            }
                            for (String refused : INELIGIBLE_WEB) {
                                ((EditText) activity.findViewById(R.id.base_url)).setText(refused);
                                assertTrue(nym.isShown());
                                assertFalse(nym.isEnabled());
                                assertEquals(activity.getString(R.string.nym_destination_unavailable),
                                        String.valueOf(ViewCompat.getStateDescription(nym)));
                                // Calling the listener directly must still refuse an ineligible address.
                                nym.performClick();
                                assertTrue(launches.isEmpty());
                            }
                        });
                    } finally { instrumentation.removeMonitor(monitor); }
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> oldAppearance));
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, oldTor));
        }
    }

    @Test public void credentialDecisionOpensTheChosenExactLinkInBothSkins() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        final var oldAppearance = SharedPreferencesUtils.getAppearance(context);
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final String clean = "https://faß.example.org/%2f?q=a%40b#fragment";
        final String disclosedHost = "xn--fa-hia.example.org";
        final String original = "https://synthetic:fixture@" + clean.substring("https://".length());
        final var launches = new ArrayList<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                launches.add(new Intent(intent));
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        try {
            for (final Appearance.Skin skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> appearance.select(skin)));
                try (final var visit = ActivityScenario.launch(VisitActivity.class);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(visit)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        final java.util.function.Consumer<String> showVisitDecision = address -> BoundedActivityAction.onActivity(visit, activity -> {
                            ((EditText) activity.findViewById(R.id.visit_url)).setText(address);
                            activity.findViewById(R.id.visit_route_nym).performClick();
                            assertTrue(((com.google.android.material.button.MaterialButton) activity.findViewById(R.id.visit_route_nym)).isChecked());
                            assertTrue(activity.findViewById(R.id.visit_open).performClick());
                        });
                        showVisitDecision.accept("https://synthetic%3Afixture@example.org/");
                        assertSignInMessage(context, "example.org", false);
                        onView(withId(android.R.id.button3)).inRoot(isDialog()).perform(click());
                        assertTrue(launches.isEmpty());
                        showVisitDecision.accept(original);
                        assertSignInMessage(context, disclosedHost, true);
                        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                        assertNymLaunch(context, launches, clean, oldTor);
                        showVisitDecision.accept(original);
                        assertSignInMessage(context, disclosedHost, true);
                        onView(withId(R.id.consent_details)).inRoot(isDialog()).perform(click());
                        assertTrue(launches.isEmpty());
                        onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click());
                        assertNymLaunch(context, launches, original, oldTor);
                    } finally { instrumentation.removeMonitor(monitor); }
                }
                final var incoming = new Intent(context, PurlActivity.class)
                        .putExtra(ViewUtils.URL_TO_PROCESS, clean);
                try (final var editor = ActivityScenario.<PurlActivity>launch(incoming);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(editor)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        for (int action : new int[]{android.R.id.button1, android.R.id.button2}) {
                            showCleaningCredentialDialog(editor, original);
                            assertSignInMessage(context, disclosedHost, true);
                            onView(withId(R.id.consent_details)).inRoot(isDialog()).perform(click());
                            assertTrue(launches.isEmpty());
                            onView(withId(action)).inRoot(isDialog()).perform(click());
                            assertNymLaunch(context, launches, action == android.R.id.button1 ? clean : original, oldTor);
                        }
                    } finally { instrumentation.removeMonitor(monitor); }
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> oldAppearance));
        }
    }

    @Test public void pendingCredentialDecisionExpiresAndCanLaunchOnlyOnce() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        final var oldAppearance = SharedPreferencesUtils.getAppearance(context);
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final String original = "https://synthetic:fixture@example.org/one";
        final String changed = "https://synthetic:fixture@example.org/two";
        final var launches = new ArrayList<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                launches.add(new Intent(intent));
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        try {
            for (final Appearance.Skin skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> appearance.select(skin)));
                try (final var visit = ActivityScenario.launch(VisitActivity.class);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(visit)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        showVisitCredentialDialog(visit, original);
                        final View beforeEdit = continueButton();
                        BoundedActivityAction.onActivity(visit, activity -> {
                            ((EditText) activity.findViewById(R.id.visit_url)).setText(changed);
                            beforeEdit.performClick();
                        });
                        instrumentation.waitForIdleSync();
                        assertTrue("An address edit retires the Visit decision", launches.isEmpty());

                        showVisitCredentialDialog(visit, original);
                        final View beforeRoute = continueButton();
                        BoundedActivityAction.onActivity(visit, activity -> {
                            final MaterialButtonToggleGroup routes = activity.findViewById(R.id.visit_route_group);
                            routes.check(R.id.visit_route_direct);
                            assertEquals(R.id.visit_route_direct, routes.getCheckedButtonId());
                            beforeRoute.performClick();
                        });
                        instrumentation.waitForIdleSync();
                        assertTrue("A route change retires the Visit decision", launches.isEmpty());

                        showVisitCredentialDialog(visit, original);
                        final View beforeRecreate = continueButton();
                        visit.recreate();
                        BoundedActivityAction.onActivity(visit, activity -> beforeRecreate.performClick());
                        instrumentation.waitForIdleSync();
                        assertTrue("Recreation retires the Visit decision", launches.isEmpty());

                        showVisitCredentialDialog(visit, original);
                        final View fresh = continueButton();
                        BoundedActivityAction.onActivity(visit, activity -> {
                            fresh.performClick();
                            fresh.performClick();
                        });
                        instrumentation.waitForIdleSync();
                        assertNymLaunch(context, launches, original, oldTor);
                    } finally { instrumentation.removeMonitor(monitor); }
                }

                final var incoming = new Intent(context, PurlActivity.class)
                        .putExtra(ViewUtils.URL_TO_PROCESS, "https://example.org/");
                try (final var cleaning = ActivityScenario.<PurlActivity>launch(incoming);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(cleaning)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        showCleaningCredentialDialog(cleaning, original);
                        final View beforeEdit = continueButton();
                        BoundedActivityAction.onActivity(cleaning, activity -> {
                            ((EditText) activity.findViewById(R.id.base_url)).setText(changed);
                            beforeEdit.performClick();
                        });
                        instrumentation.waitForIdleSync();
                        assertTrue("An address edit retires the Cleaning decision", launches.isEmpty());

                        showCleaningCredentialDialog(cleaning, original);
                        final View beforeRoute = continueButton();
                        BoundedActivityAction.onActivity(cleaning, activity -> {
                            assertTrue(activity.findViewById(R.id.action_preview).performClick());
                            beforeRoute.performClick();
                        });
                        instrumentation.waitForIdleSync();
                        assertEquals("Only the explicit Web action launches", 1, launches.size());
                        final var web = launches.remove(0);
                        assertEquals(RequestUtils.viewerIntent(context, original, false).getComponent(), web.getComponent());
                        assertEquals(original, web.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                        assertEquals(oldTor, SharedPreferencesUtils.isAppUseTor(context));

                        showCleaningCredentialDialog(cleaning, original);
                        final View beforeRecreate = continueButton();
                        cleaning.recreate();
                        BoundedActivityAction.onActivity(cleaning, activity -> beforeRecreate.performClick());
                        instrumentation.waitForIdleSync();
                        assertTrue("Recreation retires the Cleaning decision", launches.isEmpty());

                        showCleaningCredentialDialog(cleaning, original);
                        final View fresh = continueButton();
                        BoundedActivityAction.onActivity(cleaning, activity -> {
                            fresh.performClick();
                            fresh.performClick();
                        });
                        instrumentation.waitForIdleSync();
                        assertNymLaunch(context, launches, original, oldTor);
                    } finally { instrumentation.removeMonitor(monitor); }
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> oldAppearance));
        }
    }

    private static void showVisitCredentialDialog(ActivityScenario<VisitActivity> scenario, String address) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            ((EditText) activity.findViewById(R.id.visit_url)).setText(address);
            final MaterialButtonToggleGroup routes = activity.findViewById(R.id.visit_route_group);
            routes.check(R.id.visit_route_nym);
            assertEquals(R.id.visit_route_nym, routes.getCheckedButtonId());
            assertTrue(activity.findViewById(R.id.visit_open).performClick());
        });
    }

    private static void showCleaningCredentialDialog(ActivityScenario<PurlActivity> scenario, String address) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            ((EditText) activity.findViewById(R.id.base_url)).setText(address);
            final View nym = activity.findViewById(R.id.clean_open_nym);
            assertTrue(nym.isEnabled());
            assertTrue(nym.performClick());
        });
    }

    private static View continueButton() {
        final var button = new java.util.concurrent.atomic.AtomicReference<View>();
        onView(withId(android.R.id.button2)).inRoot(isDialog()).check((view, missing) -> {
            if (missing != null) throw missing;
            button.set(view);
        });
        return button.get();
    }

    private static void assertSignInMessage(Context context, String host, boolean password) {
        final String notice = context.getString(password ? R.string.nym_sign_in_password : R.string.nym_sign_in_message);
        final String actions = context.getString(R.string.nym_sign_in_actions,
                context.getString(R.string.nym_sign_in_clean), context.getString(R.string.nym_sign_in_continue));
        onView(withId(R.id.nym_sign_in_host)).inRoot(isDialog()).check((view, missing) -> {
            if (missing != null) throw missing;
            final var hostname = (TextView) view;
            assertEquals(host, hostname.getText().toString());
            assertTrue(hostname.getTypeface().isBold());
        });
        onView(withId(android.R.id.message)).inRoot(isDialog()).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals(notice + "\n" + actions, ((TextView) view).getText().toString());
            assertEquals(View.GONE, view.getRootView().findViewById(R.id.nym_sign_in_details).getVisibility());
        });
    }

    @Test public void visitRecreationRetainsNymChoiceWithoutUsingTheNewDefault() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        final var oldAppearance = SharedPreferencesUtils.getAppearance(context);
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final String eligible = "https://example.org/recreated-nym-link?keep=1";
        final String ineligible = "http://example.org/recreated-nym-link?keep=1";
        final var launches = new ArrayList<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                launches.add(new Intent(intent));
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        try {
            for (Appearance.Skin skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.setAppUseTor(context, true));
                assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> appearance.select(skin)));
                try (final var visit = ActivityScenario.launch(VisitActivity.class);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(visit)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        BoundedActivityAction.onActivity(visit, activity -> {
                            final MaterialButtonToggleGroup routes = activity.findViewById(R.id.visit_route_group);
                            assertEquals(R.id.visit_route_tor, routes.getCheckedButtonId());
                            final EditText field = activity.findViewById(R.id.visit_url);
                            field.setText(eligible);
                            activity.findViewById(R.id.visit_route_nym).performClick();
                            assertEquals(R.id.visit_route_nym, routes.getCheckedButtonId());
                            field.setText(ineligible);
                            assertFalse(activity.findViewById(R.id.visit_open).isEnabled());
                        });
                        assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
                        visit.recreate();
                        BoundedActivityAction.onActivity(visit, activity -> {
                            assertTrue(launches.isEmpty());
                            final MaterialButtonToggleGroup routes = activity.findViewById(R.id.visit_route_group);
                            final EditText field = activity.findViewById(R.id.visit_url);
                            final View open = activity.findViewById(R.id.visit_open);
                            assertEquals(ineligible, field.getText().toString());
                            assertEquals(R.id.visit_route_nym, routes.getCheckedButtonId());
                            assertFalse(open.isEnabled());
                            field.onEditorAction(EditorInfo.IME_ACTION_GO);
                            assertTrue(launches.isEmpty());
                            field.setText(eligible);
                            assertEquals(R.id.visit_route_nym, routes.getCheckedButtonId());
                            assertTrue(open.isEnabled());
                            field.onEditorAction(EditorInfo.IME_ACTION_GO);
                            assertNymLaunch(context, launches, eligible, false);
                        });
                    } finally { instrumentation.removeMonitor(monitor); }
                }
                try (final var next = ActivityScenario.launch(VisitActivity.class);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(next)) {
                    BoundedActivityAction.onActivity(next, activity -> {
                        final MaterialButtonToggleGroup routes = activity.findViewById(R.id.visit_route_group);
                        assertEquals(R.id.visit_route_direct, routes.getCheckedButtonId());
                    });
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> oldAppearance));
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, oldTor));
        }
    }

    @Test public void browserAndAboutKeepTheirExistingOrdinaryDispatch() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        final var oldAppearance = SharedPreferencesUtils.getAppearance(context);
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean capture = CleanupPreview.enabled();
        final boolean oldScreenProtection = capture && SharedPreferencesUtils.isAppProtectScreenContent(context);
        final String url = "https://example.org/exact-browser-link?a=1&a=2#kept";
        final String github = "https://github.com/zcat-app/pUrl";
        final var launches = new ArrayList<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                launches.add(new Intent(intent));
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        try {
            if (capture) assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
            for (Appearance.Skin skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
                final Appearance.Mode mode = skin == Appearance.Skin.ZORRO ? Appearance.Mode.DARK : Appearance.Mode.LIGHT;
                assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance ->
                        capture ? appearance.select(skin).mode(mode) : appearance.select(skin)));
                final var incoming = new Intent(context, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, url);
                try (final var editor = ActivityScenario.<PurlActivity>launch(incoming);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(editor)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        BoundedActivityAction.onActivity(editor, activity -> {
                            ((EditText) activity.findViewById(R.id.base_url)).setText(url);
                            assertTrue(activity.findViewById(R.id.action_open_link).performClick());
                            assertBrowserLaunch(context, launches, url);
                        });
                    } finally { instrumentation.removeMonitor(monitor); }
                }
                assertFalse(SharedPreferencesUtils.isAppUseTor(context));
                for (boolean withTor : new boolean[]{false, true}) {
                    assertTrue(SharedPreferencesUtils.setAppUseTor(context, withTor));
                    try (final var about = ActivityScenario.launch(AboutActivity.class);
                         final var cleanup = BoundedActivityAction.finishBeforeClose(about)) {
                        if (capture && !withTor) captureAbout(about, context, skin);
                        instrumentation.addMonitor(monitor);
                        try {
                            BoundedActivityAction.onActivity(about, activity -> {
                                assertTrue(activity.findViewById(R.id.about_github).performClick());
                                if (withTor) {
                                    assertEquals("About opens exactly one Tor Visit", 1, launches.size());
                                    assertFixedVisit(context, launches.remove(0), github, true);
                                } else {
                                    assertBrowserLaunch(context, launches, github);
                                }
                            });
                        } finally { instrumentation.removeMonitor(monitor); }
                    }
                    assertEquals("About preserves the saved Tor choice", withTor,
                            SharedPreferencesUtils.isAppUseTor(context));
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> oldAppearance));
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, oldTor));
            if (capture) assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, oldScreenProtection));
        }
    }

    private static void captureAbout(ActivityScenario<AboutActivity> about, Context context, Appearance.Skin skin) {
        final String prefix = skin.name().toLowerCase(Locale.ROOT) + "-about";
        final var scene = new AtomicReference<View>();
        BoundedActivityAction.onActivity(about, activity -> scene.set(activity.getWindow().getDecorView()));
        CleanupPreview.capture(context, prefix, scene.get());
        BoundedActivityAction.onActivity(about, activity -> {
            final View destination = activity.findViewById(R.id.about_github);
            final var full = new Rect(0, 0, destination.getWidth(), destination.getHeight());
            destination.requestRectangleOnScreen(new Rect(full), true);
            final var visible = new Rect();
            assertTrue("The whole GitHub row is visible below the About header",
                    !full.isEmpty() && destination.isShown()
                            && destination.getLocalVisibleRect(visible) && visible.contains(full));
        });
        CleanupPreview.capture(context, prefix + "-github", scene.get());
        BoundedActivityAction.onActivity(about, activity -> {
            final View entry = activity.findViewById(skin == Appearance.Skin.ZORRO
                    ? R.id.about_notices : R.id.about_credits);
            assertNotNull(entry);
            assertTrue(entry.performClick());
        });
        if (skin == Appearance.Skin.CLEAR) {
            onView(withId(R.id.about_notices)).inRoot(isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.scrollTo(), click());
        }
        final var noticeDialog = new AtomicReference<View>();
        onView(withId(R.id.about_dialog_close)).inRoot(isDialog()).check((view, error) -> {
            assertNull(error);
            assertTrue(view.isShown() && view.getGlobalVisibleRect(new Rect()));
            noticeDialog.set(view.getRootView());
        });
        CleanupPreview.capture(context, prefix + "-notices-first", noticeDialog.get());

        final var listMatcher = onView(withId(R.id.about_notices_list)).inRoot(isDialog());
        listMatcher.check((view, error) -> {
            assertNull(error);
            final var list = (android.view.ViewGroup) view;
            final var scroll = (android.widget.ScrollView) noticeDialog.get().findViewById(R.id.about_notices_scroll);
            assertTrue(list.getChildCount() > 60);
            scroll.fullScroll(View.FOCUS_DOWN);
        });
        CleanupPreview.capture(context, prefix + "-notices-end", noticeDialog.get());
        for (String file : new String[]{"LICENSE-Wrapper.txt", "Text-Template-1.56/LICENSE"}) {
            final var targetRow = new AtomicReference<View>();
            listMatcher.check((view, error) -> {
                assertNull(error);
                final var list = (android.view.ViewGroup) view;
                View target = null;
                for (int i = 0; i < list.getChildCount(); i++) {
                    final View row = list.getChildAt(i);
                    if (row.getTag() instanceof String path && path.endsWith(file)) target = row;
                }
                assertNotNull(file, target);
                final View header = target.findViewById(R.id.about_notice_header);
                assertTrue(header.performClick());
                final var body = (TextView) target.findViewById(R.id.about_notice_text);
                assertTrue(body.getVisibility() == View.VISIBLE && body.length() > 100);
                targetRow.set(target);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            listMatcher.check((view, error) -> {
                assertNull(error);
                final var scroll = (android.widget.ScrollView) noticeDialog.get().findViewById(R.id.about_notices_scroll);
                final View header = targetRow.get().findViewById(R.id.about_notice_header);
                final var titleLocation = new int[2];
                final var viewportLocation = new int[2];
                header.getLocationOnScreen(titleLocation);
                scroll.getLocationOnScreen(viewportLocation);
                scroll.scrollBy(0, titleLocation[1] - viewportLocation[1] - scroll.getPaddingTop());
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            final var headingEnd = new AtomicInteger(0);
            final var headingHeight = new AtomicInteger(0);
            final String state = prefix + (file.startsWith("LICENSE") ? "-notices-longest" : "-notices-deepest");
            for (int position = 0; position < 8; position++) {
                final int precedingEnd = headingEnd.get();
                listMatcher.check((view, error) -> {
                    assertNull(error);
                    final TextView title = targetRow.get().findViewById(R.id.about_notice_title);
                    final var visible = new Rect();
                    assertTrue(file + " heading is readable without missing lines", title.getLocalVisibleRect(visible)
                            && visible.top <= precedingEnd && visible.bottom > precedingEnd);
                    headingHeight.set(title.getHeight());
                    headingEnd.set(visible.bottom);
                    final View close = noticeDialog.get().findViewById(R.id.about_dialog_close);
                    assertTrue(close.isShown() && close.getGlobalVisibleRect(new Rect()));
                });
                CleanupPreview.capture(context, position == 0 ? state : state + "-continuation-" + position, noticeDialog.get());
                if (headingEnd.get() >= headingHeight.get()) break;
                listMatcher.check((view, error) -> {
                    assertNull(error);
                    final var scroll = (android.widget.ScrollView) noticeDialog.get().findViewById(R.id.about_notices_scroll);
                    scroll.scrollBy(0, scroll.getHeight() / 2);
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            }
            assertEquals(file + " whole heading is reachable", headingHeight.get(), headingEnd.get());
            listMatcher.check((view, error) -> {
                assertNull(error);
                final var scroll = (android.widget.ScrollView) noticeDialog.get().findViewById(R.id.about_notices_scroll);
                final var body = (TextView) targetRow.get().findViewById(R.id.about_notice_text);
                final var bodyLocation = new int[2];
                final var scrollLocation = new int[2];
                body.getLocationOnScreen(bodyLocation);
                scroll.getLocationOnScreen(scrollLocation);
                scroll.scrollBy(0, bodyLocation[1] - scrollLocation[1] - scroll.getPaddingTop());
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            listMatcher.check((view, error) -> {
                assertNull(error);
                final var body = (TextView) targetRow.get().findViewById(R.id.about_notice_text);
                final var visible = new Rect();
                assertTrue(file + " opening licence text is reachable", body.getLocalVisibleRect(visible)
                        && visible.top == 0 && visible.bottom >= 2 * body.getLineHeight());
                final View close = noticeDialog.get().findViewById(R.id.about_dialog_close);
                assertTrue(close.isShown() && close.getGlobalVisibleRect(new Rect()));
            });
            CleanupPreview.capture(context, state + "-body", noticeDialog.get());
        }
        onView(withId(R.id.about_dialog_close)).inRoot(isDialog()).perform(click());

    }

    private static void assertBrowserLaunch(Context context, ArrayList<Intent> launches, String url) {
        assertEquals(1, launches.size());
        final var request = launches.remove(0);
        // Browser candidate selection is covered separately. Here compare the actual
        // Activity dispatch with the selected installed browser or explicit Direct fallback.
        final Intent candidate = ExternalBrowserUtils.createIntent(context, Uri.parse(url));
        if (candidate == null) {
            assertFixedVisit(context, request, url, false);
            return;
        }
        assertEquals(candidate.getAction(), request.getAction());
        if (Intent.ACTION_CHOOSER.equals(request.getAction())) {
            assertExternalTarget(context, candidate.getParcelableExtra(Intent.EXTRA_INTENT),
                    request.getParcelableExtra(Intent.EXTRA_INTENT), url);
            final var expected = candidate.getParcelableArrayExtra(Intent.EXTRA_ALTERNATE_INTENTS);
            final var actual = request.getParcelableArrayExtra(Intent.EXTRA_ALTERNATE_INTENTS);
            assertNotNull(expected);
            assertNotNull(actual);
            assertEquals(expected.length, actual.length);
            for (int i = 0; i < actual.length; i++) {
                assertExternalTarget(context, (Intent) expected[i], (Intent) actual[i], url);
            }
        } else {
            assertExternalTarget(context, candidate, request, url);
        }
    }

    private static void assertExternalTarget(Context context, Intent candidate, Intent target, String url) {
        assertNotNull(candidate);
        assertNotNull(target);
        assertNotNull(target.getComponent());
        assertEquals(candidate.getComponent(), target.getComponent());
        assertNotEquals(context.getPackageName(), target.getComponent().getPackageName());
        assertEquals(Intent.ACTION_VIEW, target.getAction());
        assertTrue(target.hasCategory(Intent.CATEGORY_BROWSABLE));
        assertEquals(url, target.getDataString());
    }

    private static void assertFixedVisit(Context context, Intent target, String url, boolean withTor) {
        assertEquals(new ComponentName(context, ExplicitVisitActivity.class), target.getComponent());
        assertEquals(url, target.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertTrue(target.hasExtra(ExplicitVisitActivity.WITH_TOR));
        assertEquals(withTor, target.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !withTor));
    }

    private static void assertNymLaunch(Context context, ArrayList<Intent> launches, String url, boolean savedDefaultTor) {
        assertEquals(1, launches.size());
        final var request = launches.remove(0);
        assertEquals(new ComponentName(context, NymVisitActivity.class), request.getComponent());
        assertEquals(url, request.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertEquals(savedDefaultTor, SharedPreferencesUtils.isAppUseTor(context));
    }

    private static void checkRefusal(String url, int reason) {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean originalDefault = SharedPreferencesUtils.isAppUseTor(context);
        final var tor = TorController.get(context);
        final var before = tor.snapshot();
        assertFalse(TorActivity.isServiceRunning(context, NymWorkerService.class));
        assertFalse(TorActivity.isServiceRunning(context, I2pPreparationService.class));
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, true));
            final var intent = RequestUtils.nymViewerIntent(context, url);
            assertEquals(NymVisitActivity.class.getName(), intent.getComponent().getClassName());
            try (ActivityScenario<NymVisitActivity> scenario = ActivityScenario.launch(intent)) {
                assertRefusedWhenRendererReady(scenario, url, reason);
                scenario.recreate();
                assertRefusedWhenRendererReady(scenario, url, reason);
            }
            final var after = tor.snapshot();
            assertEquals(before.state, after.state);
            assertEquals(before.generation, after.generation);
            assertFalse(TorActivity.isServiceRunning(context, NymWorkerService.class));
            assertFalse(TorActivity.isServiceRunning(context, I2pPreparationService.class));
            assertTrue(SharedPreferencesUtils.isAppUseTor(context));
        } finally {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, originalDefault));
        }
    }

    private static void assertRefusedWhenRendererReady(ActivityScenario<NymVisitActivity> scenario,
                                                       String url, int reason) {
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        final var checked = new AtomicBoolean();
        do {
            BoundedActivityAction.onActivity(scenario, activity -> {
                if (activity.getWebView() == null) return;
                assertRefused(activity, url, reason);
                checked.set(true);
            });
            if (checked.get()) return;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("The refused Nym viewer did not finish creating its blocked renderer");
    }

    private static void assertRefused(WebActivity activity, String url, int reason) {
        assertEquals(WebActivity.ViewerRoute.NYM, activity.viewerRoute());
        assertEquals(url, ((TextView) activity.findViewById(R.id.web_url)).getText().toString());
        assertEquals(activity.getString(R.string.nym_viewer_route_blocked),
                ((TextView) activity.findViewById(R.id.viewer_route_summary)).getText().toString());
        final TextView explanation = activity.findViewById(R.id.viewer_route_reason);
        assertTrue(explanation.isShown());
        assertEquals(activity.getString(reason), explanation.getText().toString());
        assertFalse(activity.findViewById(R.id.nym_visit_start).isEnabled());
        assertFalse(activity.findViewById(R.id.nym_visit_load).isEnabled());
        assertFalse(activity.findViewById(R.id.nym_visit_stop).isEnabled());
        assertTrue(activity.getWebView().getSettings().getBlockNetworkLoads());
        assertFalse(activity.getWebView().getSettings().getJavaScriptEnabled());
        assertNull(activity.getWebView().getUrl());
    }
}
