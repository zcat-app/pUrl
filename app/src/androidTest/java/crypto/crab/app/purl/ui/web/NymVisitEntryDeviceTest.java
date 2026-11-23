package crypto.crab.app.purl.ui.web;

import android.app.Instrumentation;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;

import crypto.crab.app.purl.BoundedActivityAction;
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
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;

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
                                assertFalse(open.isEnabled());
                                field.onEditorAction(EditorInfo.IME_ACTION_GO);
                                assertTrue(launches.isEmpty());
                            }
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
                            assertTrue(activity.findViewById(R.id.action_preview).performClick());
                            final var first = routeSheet(activity);
                            first.findViewById(R.id.route_choice_nym).performClick();
                            assertEquals(R.id.route_choice_nym,
                                    ((RadioGroup) first.findViewById(R.id.route_sheet_group)).getCheckedRadioButtonId());
                            assertTrue(launches.isEmpty());
                            assertTrue(first.findViewById(R.id.route_sheet_cancel).performClick());
                            assertTrue(launches.isEmpty());
                            assertTrue(activity.findViewById(R.id.action_preview).performClick());
                            final var second = routeSheet(activity);
                            assertEquals(R.id.route_choice_tor,
                                    ((RadioGroup) second.findViewById(R.id.route_sheet_group)).getCheckedRadioButtonId());
                            second.findViewById(R.id.route_choice_nym).performClick();
                            assertEquals(R.id.route_choice_nym,
                                    ((RadioGroup) second.findViewById(R.id.route_sheet_group)).getCheckedRadioButtonId());
                            assertTrue(launches.isEmpty());
                            assertTrue(second.findViewById(R.id.route_sheet_confirm).performClick());
                            assertNymLaunch(context, launches, url, true);
                            for (String hidden : new String[]{ONION, EEPSITE}) {
                                ((EditText) activity.findViewById(R.id.base_url)).setText(hidden);
                                assertTrue(activity.findViewById(R.id.action_preview).performClick());
                                final var required = routeSheet(activity);
                                assertFalse(required.findViewById(R.id.route_choice_nym).isEnabled());
                                assertFalse(required.findViewById(R.id.route_nym_desc).isShown());
                                assertTrue(required.findViewById(R.id.route_sheet_confirm).performClick());
                                assertEquals(1, launches.size());
                                final var request = launches.remove(0);
                                assertEquals(RequestUtils.viewerIntent(context, hidden).getComponent(), request.getComponent());
                                assertEquals(hidden, request.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                            }
                            for (String refused : INELIGIBLE_WEB) {
                                ((EditText) activity.findViewById(R.id.base_url)).setText(refused);
                                assertTrue(activity.findViewById(R.id.action_preview).performClick());
                                final var sheet = routeSheet(activity);
                                assertFalse(sheet.findViewById(R.id.route_choice_nym).isEnabled());
                                final TextView description = sheet.findViewById(R.id.route_nym_desc);
                                assertTrue(description.isShown());
                                assertEquals(activity.getString(R.string.nym_destination_unavailable),
                                        description.getText().toString());
                                // A bad retained selector value must refuse even if injected past the disabled UI.
                                ((RadioGroup) sheet.findViewById(R.id.route_sheet_group)).check(R.id.route_choice_nym);
                                sheet.findViewById(R.id.route_sheet_confirm).performClick();
                                assertTrue(launches.isEmpty());
                                assertTrue(sheet.findViewById(R.id.route_sheet_cancel).performClick());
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
                            BoundedActivityAction.onActivity(editor, activity -> {
                                ((EditText) activity.findViewById(R.id.base_url)).setText(original);
                                assertTrue(activity.findViewById(R.id.action_preview).performClick());
                                final var sheet = routeSheet(activity);
                                sheet.findViewById(R.id.route_choice_nym).performClick();
                                assertTrue(((android.widget.RadioButton) sheet.findViewById(R.id.route_choice_nym)).isChecked());
                                assertTrue(sheet.findViewById(R.id.route_sheet_confirm).performClick());
                            });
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
                            final var sheet = routeSheet(activity);
                            ((RadioGroup) sheet.findViewById(R.id.route_sheet_group)).check(R.id.route_choice_direct);
                            beforeRoute.performClick();
                            assertTrue(sheet.findViewById(R.id.route_sheet_cancel).performClick());
                        });
                        instrumentation.waitForIdleSync();
                        assertTrue("Changing route retires the Cleaning decision", launches.isEmpty());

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
            assertTrue(activity.findViewById(R.id.action_preview).performClick());
            final var sheet = routeSheet(activity);
            final RadioGroup routes = sheet.findViewById(R.id.route_sheet_group);
            routes.check(R.id.route_choice_nym);
            assertEquals(R.id.route_choice_nym, routes.getCheckedRadioButtonId());
            assertTrue(sheet.findViewById(R.id.route_sheet_confirm).performClick());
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
        final String url = "https://example.org/exact-browser-link?a=1&a=2#kept";
        final var launches = new ArrayList<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                launches.add(new Intent(intent));
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
            for (Appearance.Skin skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> appearance.select(skin)));
                final var incoming = new Intent(context, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, url);
                try (final var editor = ActivityScenario.<PurlActivity>launch(incoming);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(editor)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        BoundedActivityAction.onActivity(editor, activity -> {
                            ((EditText) activity.findViewById(R.id.base_url)).setText(url);
                            assertTrue(activity.findViewById(R.id.action_open_link).performClick());
                            if (launches.isEmpty()) {
                                final var sheet = routeSheet(activity);
                                final var nym = sheet.findViewById(R.id.route_choice_nym);
                                assertEquals(View.GONE, nym.getVisibility());
                                assertFalse(nym.isEnabled());
                                assertTrue(sheet.findViewById(R.id.route_sheet_confirm).performClick());
                            }
                            assertBrowserLaunch(context, launches, url);
                        });
                    } finally { instrumentation.removeMonitor(monitor); }
                }
                try (final var about = ActivityScenario.launch(AboutActivity.class);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(about)) {
                    instrumentation.addMonitor(monitor);
                    try {
                        BoundedActivityAction.onActivity(about, activity -> {
                            assertTrue(activity.findViewById(R.id.web_button).performClick());
                            assertBrowserLaunch(context, launches, RequestUtils.WEBSITE_URL);
                        });
                    } finally { instrumentation.removeMonitor(monitor); }
                }
                assertFalse(SharedPreferencesUtils.isAppUseTor(context));
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, appearance -> oldAppearance));
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, oldTor));
        }
    }

    private static void assertBrowserLaunch(Context context, ArrayList<Intent> launches, String url) {
        assertEquals(1, launches.size());
        final var request = launches.remove(0);
        final Intent target = Intent.ACTION_CHOOSER.equals(request.getAction())
                ? request.getParcelableExtra(Intent.EXTRA_INTENT) : request;
        assertNotNull(target);
        assertNotNull(target.getComponent());
        if (context.getPackageName().equals(target.getComponent().getPackageName())) {
            assertEquals(new ComponentName(context, ExplicitVisitActivity.class), target.getComponent());
            assertEquals(url, target.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
            assertTrue(target.hasExtra(ExplicitVisitActivity.WITH_TOR));
            assertFalse(target.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, true));
        } else {
            assertEquals(Intent.ACTION_VIEW, target.getAction());
            assertEquals(url, target.getDataString());
        }
    }

    private static void assertNymLaunch(Context context, ArrayList<Intent> launches, String url, boolean savedDefaultTor) {
        assertEquals(1, launches.size());
        final var request = launches.remove(0);
        assertEquals(new ComponentName(context, NymVisitActivity.class), request.getComponent());
        assertEquals(url, request.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertEquals(savedDefaultTor, SharedPreferencesUtils.isAppUseTor(context));
    }

    private static Dialog routeSheet(PurlActivity activity) {
        try {
            final var field = PurlActivity.class.getDeclaredField("openSheet");
            field.setAccessible(true);
            final var dialog = (Dialog) field.get(activity);
            assertNotNull(dialog);
            return dialog;
        } catch (ReflectiveOperationException unavailable) {
            throw new AssertionError("Open route sheet unavailable", unavailable);
        }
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
                scenario.onActivity(activity -> assertRefused(activity, url, reason));
                scenario.recreate();
                scenario.onActivity(activity -> assertRefused(activity, url, reason));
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
