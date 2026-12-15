package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pVisitPresentation;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Exercise the viewport boundary on the actual Android View implementation, without network access. */
@RunWith(AndroidJUnit4.class)
public final class ShareScrollViewDeviceTest {
    private static void attachViewer(VisitActivity activity, View root) {
        // Visit must retain its own controls for resume. Keep the fixture attached for isShown()
        // and give its unused Zorro back button a distinct ID from the live Visit button.
        View back = root.findViewById(R.id.back_arrow);
        if (back != null && activity.findViewById(R.id.back_arrow) != null) back.setId(View.generateViewId());
        activity.addContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Test public void productionFormsAndI2pPresentersKeepTargetsAndTimeWarning() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Appearance previous = SharedPreferencesUtils.getAppearance(context);
        String language = SharedPreferencesUtils.getAppLanguage(context);
        try {
            for (String locale : new String[]{"en", "cs", "es", "ru"}) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(context, locale));
                for (Appearance.Skin skin : Appearance.Skin.values()) {
                    assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(skin)));
                    try (ActivityScenario<VisitActivity> scenario = ActivityScenario.launch(new Intent(context, VisitActivity.class))) {
                        scenario.onActivity(activity -> {
                            assertEquals("selected skin", skin, activity.presentation().skin());
                            assertEquals("selected language", locale, activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                            Configuration configuration = new Configuration(activity.getResources().getConfiguration());
                            configuration.fontScale = 2f;
                            ContextThemeWrapper scaled = new ContextThemeWrapper(activity, AppearanceActivity.theme(activity.presentation()));
                            scaled.applyOverrideConfiguration(configuration);
                            LayoutInflater inflater = activity.getLayoutInflater().cloneInContext(scaled);
                            View root = inflater.inflate(AppearanceActivity.skinLayout(activity, R.layout.webview_activity), null, false);
                            assertEquals(2f, root.getResources().getConfiguration().fontScale, 0f);
                            attachViewer(activity, root);
                            root.findViewById(R.id.native_forms_notice).setVisibility(View.VISIBLE);
                            ViewerPresentation.arrangeFormsNotice(root);
                            float density = activity.getResources().getDisplayMetrics().density;
                            root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(411 * density), View.MeasureSpec.EXACTLY),
                                    View.MeasureSpec.makeMeasureSpec(Math.round(891 * density), View.MeasureSpec.EXACTLY));
                            root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
                            View help = root.findViewById(R.id.native_forms_help);
                            int minimum = Math.round(48 * density);
                            assertTrue(skin + " " + locale + " Help width", help.getWidth() >= minimum);
                            assertTrue(skin + " " + locale + " Help height", help.getHeight() >= minimum);

                            ViewGroup container = root.findViewById(R.id.i2p_controls_container);
                            inflater.inflate(AppearanceActivity.skinLayout(activity, R.layout.i2p_visit_activity), container, true);
                            container.setVisibility(View.VISIBLE);
                            ViewerPresentation.pinI2pActions(root);
                            String warning = activity.getString(R.string.i2p_visit_five_minutes);
                            String elapsedText = activity.getString(R.string.i2p_visit_elapsed, 95, 205);
                            I2pVisitPresentation.apply(root, new I2pVisitPresentation.Panel(activity.getString(R.string.i2p_visit_connecting),
                                    activity.getString(R.string.i2p_visit_load_unavailable), elapsedText, warning,
                                    false, false, true, false, true, false, true));
                            View notice = root.findViewById(R.id.i2p_visit_notice), elapsed = root.findViewById(R.id.i2p_visit_elapsed);
                            ViewGroup parent = (ViewGroup) elapsed.getParent();
                            assertTrue(skin + " " + locale + " urgent notice precedes elapsed time",
                                    parent.indexOfChild(root.findViewById(R.id.i2p_visit_limit_panel)) < parent.indexOfChild(elapsed));
                            assertEquals(warning, ((TextView) notice).getText().toString());
                            assertEquals(elapsedText, ((TextView) elapsed).getText().toString());
                        });
                    }
                }
            }
        } finally {
            SharedPreferencesUtils.updateAppearance(context, ignored -> previous);
            SharedPreferencesUtils.setAppLanguage(context, language);
        }
    }

    @Test public void minimumAndWholeRowBoundariesRemainUsable() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            for (boolean nested : new boolean[]{false, true}) {
                ShareScrollView scroll = new ShareScrollView(context);
                LinearLayout content = column(context);
                content.addView(row(context, 100));
                if (nested) {
                    LinearLayout card = column(context);
                    card.setId(View.generateViewId());
                    for (int n = 0; n < 3; n++) card.addView(row(context, 100));
                    content.addView(card);
                } else content.addView(row(context, 400));
                scroll.addView(content);
                scroll.setShare(.6f, 200);
                scroll.setSnap(true);
                scroll.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY));
                assertEquals(nested ? "whole rows inside card" : "minimum viewport", nested ? 300 : 360, scroll.getMeasuredHeight());
            }
        });
    }

    @Test public void activeWarningsShowTheNextCardAndScrollToItsEnd() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            final var scroll = new ViewerWarningRow(context);
            final var first = new TextView(context);
            first.setText("Short notice");
            final var next = new TextView(context);
            next.setText("A much longer notice ".repeat(12));
            for (TextView preview : new TextView[]{first, next}) {
                ViewerWarningRow.fitPreview(preview);
                preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
                scroll.addNotice(preview, preview, -1);
            }
            final int width = View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY);
            final int height = View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.AT_MOST);
            scroll.measure(width, height);
            scroll.layout(0, 0, scroll.getMeasuredWidth(), scroll.getMeasuredHeight());

            final var firstCard = (View) first.getParent();
            final var nextCard = (View) next.getParent();
            final int peek = Math.round(32 * context.getResources().getDisplayMetrics().density);
            final int stripHeight = scroll.getHeight();
            assertTrue(firstCard.getRight() < scroll.getWidth());
            assertEquals(peek, scroll.getWidth() - nextCard.getLeft());
            assertEquals(firstCard.getHeight(), nextCard.getHeight());
            assertEquals(2, first.getMinLines());
            assertEquals(2, next.getLayout().getLineCount());
            assertTrue(next.getLayout().getEllipsisCount(1) > 0);
            assertTrue(scroll.canScrollHorizontally(1));
            assertFalse(scroll.canScrollVertically(1));
            scroll.scrollTo(scroll.getChildAt(0).getWidth(), 0);
            assertEquals(stripHeight, scroll.getHeight());
            assertTrue(nextCard.getRight() <= scroll.getScrollX() + scroll.getWidth());
            assertFalse(scroll.canScrollHorizontally(1));

            first.setVisibility(View.GONE);
            scroll.measure(width, height);
            scroll.layout(0, 0, scroll.getMeasuredWidth(), scroll.getMeasuredHeight());
            assertFalse(scroll.canScrollHorizontally(-1));
            assertFalse(scroll.canScrollHorizontally(1));
            assertEquals(stripHeight, scroll.getHeight());
            next.setVisibility(View.GONE);
            scroll.measure(width, height);
            assertEquals(0, scroll.getMeasuredHeight());
            scroll.layout(0, 0, scroll.getMeasuredWidth(), scroll.getMeasuredHeight());
            first.setVisibility(View.VISIBLE);
            assertTrue(scroll.isLayoutRequested());
            scroll.measure(width, height);
            assertEquals(stripHeight, scroll.getMeasuredHeight());
        });
    }

    @Test public void loadedI2pKeepsExpiryAndFormsInTheActiveWarningsAndRestoresTheirOwners() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (ActivityScenario<VisitActivity> scenario = ActivityScenario.launch(new Intent(context, VisitActivity.class))) {
            scenario.onActivity(activity -> {
                final var inflater = activity.getLayoutInflater();
                final View root = inflater.inflate(AppearanceActivity.skinLayout(activity, R.layout.webview_activity), null);
                attachViewer(activity, root);
                final var loaded = new LoadedViewerNotices(root, WebActivity.ViewerRoute.I2P, view -> {});
                final ViewGroup controls = root.findViewById(R.id.i2p_controls_container);
                inflater.inflate(AppearanceActivity.skinLayout(activity, R.layout.i2p_visit_activity), controls, true);
                final View limit = root.findViewById(R.id.i2p_visit_limit_panel);
                final var oldOwner = limit.getParent();
                final String warning = activity.getString(R.string.i2p_visit_one_minute);
                final TextView label = root.findViewById(R.id.i2p_visit_notice);
                label.setText(warning);
                limit.setVisibility(View.VISIBLE);
                final var forms = new TextView(activity);
                forms.setId(R.id.i2p_connection_forms_notice);
                forms.setText(R.string.native_forms_enabled);
                controls.addView(forms);

                loaded.update(true, false, false);
                final var warnings = (ViewerWarningRow) root.findViewById(R.id.viewer_active_warnings);
                final var row = (LinearLayout) warnings.getChildAt(0);
                assertEquals(row, limit.getParent().getParent());
                assertEquals(row, forms.getParent().getParent());
                assertEquals(limit.getParent(), row.getChildAt(0));
                assertTrue(limit.isShown());
                assertTrue(forms.isShown());
                assertEquals(warning, label.getText().toString());

                loaded.update(false, false, false);
                assertEquals(oldOwner, limit.getParent());
                assertEquals(controls, forms.getParent());
                assertEquals(View.GONE, warnings.getVisibility());
            });
        }
    }

    @Test public void compactWarningDoesNotCloseAlreadyOpenDetails() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            final LinearLayout root = column(context);
            final var lead = new TorWarningLead(context, null);
            lead.setId(R.id.tor_privacy_notice);
            lead.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 26);
            root.addView(lead);
            final View details = new View(context);
            details.setId(R.id.viewer_network_details);
            root.addView(details);
            final View toggle = new View(context);
            toggle.setId(R.id.viewer_network_details_toggle);
            toggle.setOnClickListener(v -> details.setVisibility(View.GONE));
            root.addView(toggle);
            ViewerPresentation.showPrivacy(root, R.string.tor_network_privacy_lead, R.string.tor_network_privacy_limits);
            lead.setLoadedStageHeight(220);
            lead.measure(View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.AT_MOST));

            assertTrue(lead.isCompact());
            assertTrue(lead.performClick());
            assertEquals(View.VISIBLE, details.getVisibility());
            assertEquals(context.getString(R.string.tor_network_privacy_limits), lead.getContentDescription());
        });
    }

    private static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return layout;
    }

    private static View row(Context context, int height) {
        View view = new View(context);
        view.setId(View.generateViewId());
        view.setLayoutParams(new LinearLayout.LayoutParams(-1, height));
        return view;
    }

    @Test public void lookupFailureKeepsOneCorrectionActionAndRetiresWithItsVisit() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (var scenario = ActivityScenario.<VisitActivity>launch(new Intent(context, VisitActivity.class))) {
            scenario.onActivity(activity -> {
                View root = activity.getLayoutInflater().inflate(
                        AppearanceActivity.skinLayout(activity, R.layout.webview_activity), null);
                attachViewer(activity, root);
                var notices = new LoadedViewerNotices(root, WebActivity.ViewerRoute.DIRECT, view -> {});
                var actions = new java.util.concurrent.atomic.AtomicInteger();
                var action = new TextView(activity);
                action.setText(R.string.web_dns_change);
                action.setOnClickListener(v -> actions.incrementAndGet());
                notices.showLookupFailure(action, R.string.web_dns_lookup_failed);
                notices.update(true, false, false);
                for (int reason : new int[]{R.string.web_dns_proxy_destination, R.string.web_dns_proxy_resolver}) {
                    notices.showLookupFailure(action, reason);
                    TextView message = root.findViewById(R.id.web_dns_failure_message);
                    assertEquals(activity.getString(reason), message.getText().toString());
                    assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, message.getAccessibilityLiveRegion());
                }
                assertEquals(0, actions.get());
                assertEquals(action, root.findViewById(R.id.web_dns_failure_action));
                notices.update(false, false, false);
                assertEquals(0, actions.get());
                root.findViewById(R.id.web_dns_failure_action).performClick();
                assertEquals(1, actions.get());
                notices.update(true, false, false);
                notices.clearLookupFailure();
                assertTrue(root.findViewById(R.id.web_dns_failure_action) == null);
                assertTrue(root.findViewById(R.id.web_dns_failure_message) == null);
            });
        }
    }
}
