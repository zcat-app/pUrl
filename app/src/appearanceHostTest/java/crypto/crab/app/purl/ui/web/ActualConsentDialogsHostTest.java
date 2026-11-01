package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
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
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/**
 * Consent dialogs with the skin AlertDialog layouts, the real localized bodies, and the PRODUCTION icon/body binder
 * ({@link ViewerPresentation#warnIcon}/{@link ViewerPresentation#warnBody}) that WebActivity calls around
 * {@code ScreenCapturePolicy.showDialog}. The builder arguments mirror WebActivity's (its builders sit inside methods
 * that need native routes, so they cannot run on the host). Nothing is consented or resolved: buttons stay inert.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualConsentDialogsHostTest {
    private static final String LONG_ONION = "http://syntheticonionaddressexamplesyntheticonionaddressexample234567abcdefg.onion/some-long-path-segment/another-long-path-segment/resource-name.html?x=1";
    private static final java.util.List<String> SCAN_FINDINGS = new java.util.ArrayList<>(), SCAN_UNAVOIDABLE = new java.util.ArrayList<>();

    private static AlertDialog build(AppearanceActivity host, String which) {
        return switch (which) {
            // The PRODUCTION builder (WebActivity.showTorJavaScriptChoice calls the same method with its deciding listeners).
            case "js" -> ViewerPresentation.jsChoiceDialog(host, false, null, null, null, null);
            case "i2p-js" -> ViewerPresentation.jsChoiceDialog(host, true, null, null, null, null);
            case "forms" -> new AlertDialog.Builder(host).setTitle(R.string.native_forms_warning_title)
                    .setView(ViewerPresentation.nativeFormsConsentView(host, host.presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO))
                    .setPositiveButton(R.string.native_forms_confirm, null).setNegativeButton(android.R.string.cancel, null).create();
            // The PRODUCTION builder (WebActivity.showNativeScriptExplanation calls the same method with its deciding listener).
            case "native-js", "native-js-private", "native-js-private-i2p" -> ViewerPresentation.nativeScriptDialog(host, host.presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO,
                    which.equals("native-js") ? 0 : which.endsWith("i2p") ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning, true, null);
            case "debug-prompt" -> new AlertDialog.Builder(host).setTitle(R.string.debug_prompt_title)
                    .setMessage(host.getString(R.string.debug_prompt_message, "GET " + ActualViewerSceneHostTest.LONG_URL))
                    .setPositiveButton(R.string.debug_prompt_keep, null).setNegativeButton(R.string.debug_prompt_drop, null)
                    .setNeutralButton(R.string.debug_prompt_run, null).create();
            // The PRODUCTION onion builder (WebActivity.showOnionOverride calls the same method with its deciding listeners).
            default -> ViewerPresentation.onionDialog(host, LONG_ONION, null, null, null);
        };
    }

    // Cycle 9 (V4): one method per locale (the single 640-cell method ran out of the test JVM's 2 GiB heap within ru; each method gets a fresh environment)
    @Test public void consentDialogsUseTheProductionIconAndWarningBodyBinderEnglish() throws Exception { consentDialogs("en"); }
    @Test public void consentDialogsUseTheProductionIconAndWarningBodyBinderCzech() throws Exception { consentDialogs("cs"); }
    @Test public void consentDialogsUseTheProductionIconAndWarningBodyBinderSpanish() throws Exception { consentDialogs("es"); }
    @Test public void consentDialogsUseTheProductionIconAndWarningBodyBinderRussian() throws Exception { consentDialogs("ru"); }

    private void consentDialogs(String only) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/actual-consent-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        int captures = 0;
        SCAN_FINDINGS.clear(); SCAN_UNAVOIDABLE.clear(); BANNERS.clear(); SETTLE.clear(); LABELS[0] = 0;
        for (String locale : new String[]{only}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            final int[][] profiles = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}};
            final String[] names = {"phone", "font200", "compact320x480-font200", "wide", "wide-font200"};
            for (int p = 0; p < profiles.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + profiles[p][0] + "dp-h" + profiles[p][1] + "dp-"
                        + (names[p].startsWith("wide") ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(profiles[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
                    controller.setup();
                    try {
                        final AppearanceActivity host = controller.get();
                        final boolean zorro = skin == Appearance.Skin.ZORRO;
                        for (String which : new String[]{"js", "i2p-js", "forms", "native-js", "native-js-private", "native-js-private-i2p", "onion", "debug-prompt"}) {
                            final AlertDialog dialog = build(host, which);
                            // WebActivity.showDebugPrompt: no warning icon or tonal body; only the large-text adaptation after show.
                            final boolean prompt = which.equals("debug-prompt");
                            final ViewerPresentation.Consent kind = which.equals("js") || which.equals("i2p-js") ? ViewerPresentation.Consent.JS_CHOICE
                                    : which.equals("forms") ? ViewerPresentation.Consent.FORMS
                                    : which.startsWith("native-js") ? ViewerPresentation.Consent.SCRIPT_EXPLANATION : ViewerPresentation.Consent.ONION;
                            // The PRODUCTION decorators WebActivity calls around ScreenCapturePolicy.showDialog (same Consent kind per dialog).
                            if (!prompt) ViewerPresentation.consentIcon(dialog, host, zorro, kind);
                            ScreenCapturePolicy.showDialog(dialog, host);
                            if (prompt) ViewerPresentation.adaptDialog(dialog, host); else ViewerPresentation.consentBody(dialog, host, zorro, kind);
                            // WebActivity marks the debug prompt's and the onion consent's message after show (the viewer's URL break rule; canonical text is the description).
                            if (prompt) { ViewerPresentation.markDialogMessage(dialog, ((TextView) dialog.findViewById(android.R.id.message)).getText()); ViewerPresentation.pinActions(dialog, null); }
                            final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + names[p] + "-" + which;
                            final float density = host.getResources().getDisplayMetrics().density;
                            final int w = Math.round(profiles[p][0] * density), h = Math.round(profiles[p][1] * density);
                            final View decor = dialog.getWindow().getDecorView();
                            // Cycle 9 (V4): measure and lay out until nothing in the window requests another layout (as the device's traversals do), bounded; then require it settled.
                            int passes = 0;
                            do {
                                decor.measure(View.MeasureSpec.makeMeasureSpec(ViewerJsDialogChoiceHostTest.dialogWidth(decor, w), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                                decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                            } while (++passes < 6 && requestsLayout(decor));
                            assertFalse(name + ": the window settles (no view requests another layout after " + passes + " passes: " + requester(decor) + ")", requestsLayout(decor));
                            SETTLE.merge(passes, 1, Integer::sum);
                            // every answer and the title show their whole text inside their own bounds (no clipped last line, no layout discarded after layout)
                            for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3, R.id.alertTitle}) {
                                if (!(decor.findViewById(id) instanceof TextView label) || label.getVisibility() != View.VISIBLE || label.getText().length() == 0) continue;
                                final android.text.Layout layout = label.getLayout();
                                assertNotNull(name + ": label " + id + " has its layout", layout);
                                assertEquals(name + ": label " + id + " ends at its text's end", label.getText().length(), layout.getLineEnd(layout.getLineCount() - 1));
                                assertTrue(name + ": label " + id + " lines fit its height (" + layout.getHeight() + " in " + (label.getHeight() - label.getCompoundPaddingTop() - label.getCompoundPaddingBottom()) + ")",
                                        layout.getHeight() <= label.getHeight() - label.getCompoundPaddingTop() - label.getCompoundPaddingBottom() + 1);
                                LABELS[0]++;
                            }
                            ViewerTextProbes.scan(name, decor, SCAN_FINDINGS, SCAN_UNAVOIDABLE);
                            // Hierarchy: icon beside the heading, a tonal warning body with padding, and full-width actions.
                            final android.widget.ImageView icon = decor.findViewById(android.R.id.icon);
                            assertNotNull(name + ": icon slot", icon);
                            if (!prompt && !zorro) {
                                assertNotNull(name + ": Clear heads the dialog with the template glyph", icon.getDrawable());
                                assertEquals(name + ": icon is shown", View.VISIBLE, icon.getVisibility());
                                if (kind != ViewerPresentation.Consent.JS_CHOICE && kind != ViewerPresentation.Consent.SCRIPT_EXPLANATION) assertNull(name + ": Clear draws no Your-choice label", decor.findViewById(R.id.consent_choice_label));
                            }
                            if (!prompt && zorro) {
                                // Zorro's template: the info label above the title, no glyph above it, the template glyph on the primary answer only where it has one.
                                final TextView label = decor.findViewById(R.id.consent_choice_label);
                                assertNotNull(name + ": the Your-choice label", label);
                                final int labelRes = kind == ViewerPresentation.Consent.FORMS ? R.string.consent_choice_forms
                                        : kind == ViewerPresentation.Consent.ONION ? R.string.consent_choice_onion
                                        : kind == ViewerPresentation.Consent.SCRIPT_EXPLANATION ? R.string.consent_choice_script : R.string.consent_choice_viewer;
                                if (kind != ViewerPresentation.Consent.JS_CHOICE && kind != ViewerPresentation.Consent.SCRIPT_EXPLANATION) assertEquals(name + ": label text", host.getString(labelRes), label.getText().toString());
                                int labelTop = 0, titleTop = 0;
                                for (View v = label; v != decor; v = (View) v.getParent()) labelTop += v.getTop();
                                for (View v = decor.findViewById(R.id.alertTitle); v != decor; v = (View) v.getParent()) titleTop += v.getTop();
                                assertTrue(name + ": the label is above the title (" + labelTop + " vs " + titleTop + ")", labelTop < titleTop);
                                assertTrue(name + ": the label is fully laid out", label.getLayout() != null && label.getHeight() >= label.getLayout().getLineBottom(label.getLineCount() - 1));
                                assertNull(name + ": no warning glyph above the title", icon.getDrawable());
                                final var primary = (com.google.android.material.button.MaterialButton) decor.findViewById(android.R.id.button1);
                                assertEquals(name + ": the primary answer carries its template glyph exactly where the template draws one", kind != ViewerPresentation.Consent.FORMS, primary.getIcon() != null);
                            }
                            final TextView message = decor.findViewById(android.R.id.message);
                            final boolean jsClear = !zorro && (which.equals("js") || which.equals("i2p-js"));
                            // the complete text the JavaScript dialogs' visible Details link must open (checked through a real click after the render below)
                            String detailsText = null;
                            if (!prompt && zorro) {
                                // Cycle 3 (E): the template rules the actions off from the body with a divider.
                                final View divider = decor.findViewById(R.id.consent_actions_divider);
                                assertNotNull(name + ": the divider above the actions", divider);
                                assertTrue(name + ": the divider spans the action panel and is drawn", divider.getHeight() >= 1 && divider.getWidth() >= decor.findViewById(R.id.buttonPanel).getWidth() - 1
                                        && divider.getVisibility() == View.VISIBLE);
                                final View first = decor.findViewById(android.R.id.button1);
                                int dividerTop = 0, buttonTop = 0;
                                for (View v = divider; v != decor; v = (View) v.getParent()) dividerTop += v.getTop();
                                for (View v = first; v != decor; v = (View) v.getParent()) buttonTop += v.getTop();
                                assertTrue(name + ": the divider is above the first action (" + dividerTop + " vs " + buttonTop + ")", dividerTop < buttonTop);
                            }
                            if (prompt) {
                                assertEquals(name + ": the prompt states the pause and that nothing is sent until the user decides",
                                        ((AlertDialog) dialog).getContext().getString(R.string.debug_prompt_message, "GET " + ActualViewerSceneHostTest.LONG_URL), message.getText().toString().replace("\u200B", "").replace("\u2060", ""));
                                assertEquals(name + ": the text is exactly the canonical prompt (no inserted character)", ((AlertDialog) dialog).getContext().getString(R.string.debug_prompt_message, "GET " + ActualViewerSceneHostTest.LONG_URL), message.getText().toString());
                                assertTrue(name + ": the whole prompt body is laid out", message.getLayout() != null
                                        && message.getHeight() >= message.getLayout().getLineBottom(message.getLineCount() - 1));
                                for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                                    final Button answer = decor.findViewById(id);
                                    assertEquals(name + ": answer " + id + " is shown", View.VISIBLE, answer.getVisibility());
                                    final var layout = answer.getLayout();
                                    // A break inside a word is only acceptable when the whole word cannot fit the button's text width.
                                    final String shown = answer.getText().toString();
                                    final int room = answer.getWidth() - answer.getCompoundPaddingLeft() - answer.getCompoundPaddingRight();
                                    for (int line = 0; layout != null && line < layout.getLineCount() - 1; line++) {
                                        final int end = layout.getLineEnd(line);
                                        if (end <= 0 || end >= shown.length() || Character.isWhitespace(shown.charAt(end - 1)) || Character.isWhitespace(shown.charAt(end))) continue;
                                        int from = end, to = end;
                                        while (from > 0 && !Character.isWhitespace(shown.charAt(from - 1))) from--;
                                        while (to < shown.length() && !Character.isWhitespace(shown.charAt(to))) to++;
                                        assertTrue(name + ": answer " + id + " splits \"" + shown.substring(from, to) + "\" although it fits a line (" + answer.getPaint().measureText(shown, from, to) + " <= " + room + ")",
                                                answer.getPaint().measureText(shown, from, to) > room);
                                    }
                                }
                            } else if (kind == ViewerPresentation.Consent.JS_CHOICE || kind == ViewerPresentation.Consent.SCRIPT_EXPLANATION) {
                                final ViewerJsDialogChoiceHostTest.Kind scriptKind = switch (which) {
                                    case "js" -> ViewerJsDialogChoiceHostTest.Kind.TOR_CHOICE;
                                    case "i2p-js" -> ViewerJsDialogChoiceHostTest.Kind.I2P_CHOICE;
                                    case "native-js-private" -> ViewerJsDialogChoiceHostTest.Kind.NATIVE_TOR;
                                    case "native-js-private-i2p" -> ViewerJsDialogChoiceHostTest.Kind.NATIVE_I2P;
                                    default -> ViewerJsDialogChoiceHostTest.Kind.NATIVE_DIRECT;
                                };
                                final java.util.List<String> issues = ViewerJsDialogChoiceHostTest.check(name, host, dialog, scriptKind, zorro, locale, w, h, new java.util.ArrayList<>());
                                assertTrue(name + ": actual script dialog " + issues, issues.isEmpty());
                                detailsText = ViewerJsDialogChoiceHostTest.full(locale, scriptKind);
                            } else if (kind == ViewerPresentation.Consent.ONION) {
                                // Cycle 8 (R4): the destination well with the address alone in the monospace face (E under its "Destination · Onion service" label), the question,
                                // and the complete warning (E: the small note; B: the rest as secondary text and its first sentence as the banner pinned above Open with Tor)
                                final android.view.ViewGroup well = decor.findViewById(R.id.onion_destination);
                                assertNotNull(name + ": the destination well", well);
                                assertNotNull(name + ": the well is drawn", well.getBackground());
                                final ViewerUrlTextView address = decor.findViewById(R.id.onion_destination_url);
                                assertEquals(name + ": the well holds exactly the destination", LONG_ONION, ViewerUrlBreaks.canonicalOf(address));
                                assertTrue(name + ": the destination is monospace", address.getTypeface() != null && address.getPaint().measureText("iiii") == address.getPaint().measureText("MMMM"));
                                assertTrue(name + ": the destination is selectable", address.isTextSelectable());
                                assertTrue(name + ": the whole destination is laid out", address.getLayout() != null && address.getLayout().getLineEnd(address.getLineCount() - 1) == LONG_ONION.length() && address.getHeight() >= address.getLayout().getHeight());
                                if (zorro) assertEquals(name + ": the well's label", host.getString(R.string.archive_confirm_destination, host.getString(R.string.destination_onion)), ((TextView) well.getChildAt(0)).getText().toString());
                                assertNotNull(name + ": the question", firstTextView(decor, host.getString(R.string.onion_route_confirmation_body)));
                                final String warning = host.getString(R.string.tor_network_privacy_limits);
                                final TextView note = decor.findViewById(R.id.onion_note);
                                if (zorro) assertEquals(name + ": the complete warning is the note", warning, note.getText().toString());
                                else {
                                    final android.view.ViewGroup banner = decor.findViewById(R.id.consent_warning);
                                    assertNotNull(name + ": the DNS banner", banner);
                                    assertBannerPlace(name, decor, banner, h);
                                    assertEquals(name + ": banner and secondary text are the complete warning", warning, ((TextView) banner.getChildAt(1)).getText() + " " + note.getText());
                                    assertEquals(name + ": B's Open with Tor", host.getString(R.string.onion_route_open_tor), ((Button) decor.findViewById(android.R.id.button1)).getText().toString());
                                    assertEquals(name + ": B's Cancel and close viewer is a text action", 0, ((com.google.android.material.button.MaterialButton) decor.findViewById(android.R.id.button2)).getStrokeWidth());
                                }
                                for (TextView part : new TextView[] {note}) assertTrue(name + ": the warning is fully laid out", part.getLayout() != null && part.getHeight() >= part.getLayout().getLineBottom(part.getLineCount() - 1));
                                if (zorro && names[p].equals("phone")) assertEquals(name + ": E's two short answers sit side by side", top(decor, decor.findViewById(android.R.id.button1)), top(decor, decor.findViewById(android.R.id.button2)));
                            } else if (message != null && message.getVisibility() == View.VISIBLE) {
                                if (zorro) assertNull(name + ": Zorro's choice body is plain text, not a tonal bubble", message.getBackground());
                                else {
                                    assertNotNull(name + ": message body background (tonal warning panel)", message.getBackground());
                                    assertTrue(name + ": body is padded", message.getPaddingLeft() >= Math.round(12 * density) - 1);
                                }
                                assertTrue(name + ": the localized body is present", message.getText().length() > 40);
                                if (which.equals("js") || which.equals("i2p-js")) {
                                    // Zorro's approved compact lead: its prose message is the short risk, then the recommendation; the Details link under it opens the warning
                                    final boolean i2p = which.equals("i2p-js");
                                    assertEquals(name + ": the message is the compact lead", host.getString(i2p ? R.string.js_compact_risk_i2p : R.string.js_compact_risk_tor) + " "
                                            + host.getString(R.string.js_compact_recommend), message.getText().toString());
                                    final TextView link = decor.findViewById(R.id.consent_details);
                                    assertNotNull(name + ": the Details link", link);
                                    assertEquals(name + ": the Details label", host.getString(R.string.js_details), link.getText().toString());
                                    detailsText = host.getString(i2p ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning);
                                }
                                assertTrue(name + ": the whole warning body is laid out, not squeezed to a sliver (" + message.getHeight() + "px for "
                                        + message.getLineCount() + " lines)", message.getLineCount() > 0
                                        && message.getHeight() >= message.getLayout().getLineBottom(message.getLineCount() - 1));
                            } else {
                                // Structured consent: the forms lead plus one icon row per fact; the Enable JavaScript explanation's approved compact lead, its Details link and
                                // (B, a private viewer) the short risk in the warning box pinned above the decisions. All laid out and none clipped.
                                final android.view.ViewGroup body = decor.findViewById(R.id.consent_body);
                                assertNotNull(name + ": structured consent body", body);
                                final boolean nativeJs = which.startsWith("native-js"), privateJs = which.startsWith("native-js-private"), i2pScript = which.endsWith("i2p");
                                final View pinnedFact = !zorro && privateJs ? decor.findViewById(R.id.consent_warning) : null;
                                if (nativeJs) {
                                    final String advice = host.getString(R.string.js_compact_recommend), risk = host.getString(!privateJs ? R.string.js_compact_native_direct
                                            : i2pScript ? R.string.js_compact_native_i2p : R.string.js_compact_native_tor);
                                    final String recommendation = host.getString(i2pScript ? R.string.js_recommend_i2p : R.string.js_recommend);
                                    // Details: the recommendation, the unchanged explanation and a private viewer's whole warning without its recommendation sentence
                                    detailsText = recommendation + "\n\n" + host.getString(R.string.native_forms_javascript_explanation) + (privateJs ? "\n\n" + ViewerPresentation.withoutSentence(
                                            host.getString(i2pScript ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning), recommendation) : "");
                                    assertNull(name + ": no spoken summary over the readable paragraphs", body.getContentDescription());
                                    assertEquals(name + ": the lead and the Details link (and B's warning box when it closes the body)", pinnedFact != null && isInside(pinnedFact, body) ? 3 : 2, body.getChildCount());
                                    assertEquals(name + ": the Details link follows the lead", R.id.consent_details, body.getChildAt(1).getId());
                                    assertEquals(name + ": the Details label", host.getString(R.string.js_details), ((TextView) body.getChildAt(1)).getText().toString());
                                    if (!zorro && privateJs) {
                                        assertNotNull(name + ": the pinned script warning", pinnedFact); assertBannerPlace(name, decor, pinnedFact, h);
                                        assertEquals(name + ": B's lead is the recommendation", advice, ((TextView) body.getChildAt(0)).getText().toString());
                                        assertEquals(name + ": B's warning box holds the short risk", risk, ((TextView) ((android.view.ViewGroup) pinnedFact).getChildAt(1)).getText().toString());
                                        assertNotNull(name + ": the warning box has its glyph", ((android.widget.ImageView) ((android.view.ViewGroup) pinnedFact).getChildAt(0)).getDrawable());
                                        final var enable = (com.google.android.material.button.MaterialButton) decor.findViewById(android.R.id.button1);
                                        final var cancel = (com.google.android.material.button.MaterialButton) decor.findViewById(android.R.id.button2);
                                        assertEquals(name + ": B fills the safe Cancel (viewer_enable_js)", host.getColor(R.color.b_primary), cancel.getBackgroundTintList().getDefaultColor());
                                        assertTrue(name + ": and outlines Enable JavaScript", enable.getStrokeWidth() > 0 && enable.getBackgroundTintList().getDefaultColor() != host.getColor(R.color.b_primary));
                                        assertTrue(name + ": Enable JavaScript stays above Cancel", top(decor, enable) < top(decor, cancel));
                                    } else {
                                        assertEquals(name + ": the lead is the risk, then the recommendation", risk + " " + advice, ((TextView) body.getChildAt(0)).getText().toString());
                                        assertNull(name + ": no warning box", decor.findViewById(R.id.consent_warning));
                                    }
                                    // E draws prose as its originals do: plain paragraphs, no glyph rows
                                    if (zorro) for (int i = 0; i < body.getChildCount(); i++) assertTrue(name + ": E paragraph " + i + " is plain text (no glyph row)", body.getChildAt(i) instanceof TextView);
                                } else {
                                    // Cycle 10 (O9-1): E draws the forms prose as one continuous paragraph (lead and the three facts, in order); B a lead plus three icon rows
                                    if (zorro) {
                                        assertEquals(name + ": E prose body paragraph", 1, body.getChildCount());
                                        assertEquals(name + ": the forms prose is the lead and every fact, in order", host.getString(R.string.native_forms_lead) + " " + host.getString(R.string.native_forms_fact_inspection)
                                                + " " + host.getString(R.string.native_forms_fact_rules) + " " + host.getString(R.string.native_forms_fact_future), ((TextView) body.getChildAt(0)).getText().toString());
                                    } else assertEquals(name + ": lead plus its facts", 4, body.getChildCount());
                                    assertEquals(name + ": spoken summary is the full sentence", host.getString(R.string.native_forms_warning), body.getContentDescription().toString());
                                }
                                for (int i = 0; i < body.getChildCount(); i++) {
                                    final View part = body.getChildAt(i);
                                    assertTrue(name + ": part " + i + " has height", part.getHeight() > 0);
                                    final TextView text = part instanceof TextView paragraph ? paragraph : (TextView) ((android.view.ViewGroup) part).getChildAt(1);
                                    assertTrue(name + ": part " + i + " text fully laid out", text.getLayout() != null
                                            && text.getHeight() >= text.getLayout().getLineBottom(text.getLineCount() - 1));
                                    if (!zorro && !nativeJs && i > 0) assertNotNull(name + ": fact " + i + " icon", ((android.widget.ImageView) ((android.view.ViewGroup) part).getChildAt(0)).getDrawable());
                                }
                            }
                            final android.widget.ScrollView dialogScroll = decor.findViewById(R.id.parentPanel) != null
                                    && decor.findViewById(R.id.parentPanel).getParent() instanceof android.widget.ScrollView sv ? sv : null;
                            assertNotNull(name + ": the dialog body scrolls when taller than the screen", dialogScroll);
                            // Cycle 8 (R3): the actions are pinned below the scrolling body, inside the window, at every profile (200%, 320x480 at 200% included)
                            final View actionsPanel = decor.findViewById(R.id.dialog_actions);
                            assertNotNull(name + ": the pinned action panel", actionsPanel);
                            for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                                final View action = decor.findViewById(id);
                                if (action == null || action.getVisibility() != View.VISIBLE) continue;
                                assertTrue(name + ": action " + id + " is in the pinned panel", isInside(action, actionsPanel));
                                assertFalse(name + ": action " + id + " is not inside the scrolling body", isInside(action, dialogScroll));
                                assertTrue(name + ": action " + id + " is wholly inside the window (" + (top(decor, action) + action.getHeight()) + " <= " + decor.getMeasuredHeight() + ")",
                                        top(decor, action) >= 0 && top(decor, action) + action.getHeight() <= decor.getMeasuredHeight() + 1);
                            }
                            final TextView title = decor.findViewById(R.id.alertTitle);
                            assertNotNull(name + ": title", title);
                            assertEquals(name + ": no ellipsized title", 0, title.getLayout().getEllipsisCount(title.getLineCount() - 1));
                            for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                                final Button button = decor.findViewById(id);
                                if (button == null || button.getVisibility() != View.VISIBLE) continue;
                                assertTrue(name + ": action keeps a 48dp target", button.getHeight() >= Math.round(48 * density) - 1);
                                assertTrue(name + ": action is inside the dialog", button.getRight() <= decor.getWidth());
                            }
                            // The body is in a scroller: a clipped long warning is reachable.
                            final var scroll = decor.findViewById(R.id.scrollView);
                            assertNotNull(name + ": scrolling body", scroll);
                            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            final var canvas = new Canvas(bitmap);
                            canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                            canvas.translate((w - decor.getMeasuredWidth()) / 2f, Math.max(0, (h - decor.getMeasuredHeight()) / 2f));
                            decor.draw(canvas);
                            try (var stream = new FileOutputStream(new File(output, name + ".png"))) {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                            } finally { bitmap.recycle(); }
                            if (detailsText != null) {
                                // the visible Details link, clicked: a separate dialog over the still pending one with the complete unchanged text (after the render, because
                                // idling the looper lets the host lay the pending window out again at its own size); its first traversal attaches the window, as on a device
                                // before any tap
                                org.robolectric.shadows.ShadowLooper.idleMainLooper();
                                final android.app.Dialog details = ViewerJsDialogChoiceHostTest.clickDetails(decor.findViewById(R.id.consent_details), dialog);
                                assertNotNull(name + ": the Details link opens Details", details);
                                final View detailsDecor = details.getWindow().getDecorView();
                                ViewerJsDialogChoiceHostTest.layout(detailsDecor, w, h);
                                assertEquals(name + ": Details shows the complete unchanged text", detailsText, ((TextView) detailsDecor.findViewById(android.R.id.message)).getText().toString());
                                assertTrue(name + ": the pending dialog stays under Details", dialog.isShowing());
                                ViewerTextProbes.scan(name + "-details", detailsDecor, SCAN_FINDINGS, SCAN_UNAVOIDABLE);
                                details.dismiss();
                            }
                            dialog.dismiss();
                            org.robolectric.shadows.ShadowDialog.reset();
                            captures++;
                        }
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
        assertEquals(5 * 4 * 8, captures);
        System.out.println("V4 " + only + " settle passes " + SETTLE + "; whole labels asserted " + LABELS[0]);
        java.nio.file.Files.write(new File(output, "banner-places-" + only + ".txt").toPath(), BANNERS, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "unavoidable-word-cases-" + only + ".txt").toPath(), SCAN_UNAVOIDABLE, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("consent dialog word/URL findings: " + SCAN_FINDINGS.size() + " " + SCAN_FINDINGS.subList(0, Math.min(40, SCAN_FINDINGS.size())), SCAN_FINDINGS.isEmpty());
    }

    /**
     * B's safety banner is pinned directly above the confirm action, unless the pinned panel would take more than half of the window (then it closes the scrolling body,
     * directly above the pinned actions). Either way it is whole and drawn; the place is recorded for the handoff.
     */
    static final java.util.List<String> BANNERS = new java.util.ArrayList<>();
    static final java.util.Map<Integer, Integer> SETTLE = new java.util.TreeMap<>();
    static final int[] LABELS = {0};

    /** A shown view (GONE views are never measured or laid out, so a request they hold is not pending work) still asks for another layout. */
    private static boolean requestsLayout(View view) { return requester(view) != null; }

    private static View requester(View view) {
        if (view.getVisibility() == View.GONE) return null;
        if (view.isLayoutRequested()) return view;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final View found = requester(group.getChildAt(i)); if (found != null) return found; }
        return null;
    }
    private static void assertBannerPlace(String name, View decor, View banner, int windowHeight) {
        final View actions = decor.findViewById(R.id.dialog_actions);
        final boolean pinned = isInside(banner, actions);
        final int panel = actions.getHeight() + (pinned ? 0 : banner.getHeight());
        BANNERS.add(name + " banner " + (pinned ? "pinned" : "at the end of the body") + " panel+banner " + panel + "px of window " + windowHeight + "px");
        // pinned while a quarter of the window (at least 96dp) remains for the body; the column's room is the window less the decor's insets: within 3% either place is right
        final int limit = windowHeight - Math.max(windowHeight / 4, Math.round(96 * decor.getResources().getDisplayMetrics().density));
        if (Math.abs(panel - limit) > windowHeight * 0.03f)
            assertEquals(name + ": the banner is pinned exactly while a quarter of the window remains for the body (" + panel + " of " + windowHeight + ")", panel <= limit, pinned);
        if (pinned) assertTrue(name + ": the banner sits directly above the confirm action", top(decor, banner) < top(decor, decor.findViewById(android.R.id.button1)));
        else assertTrue(name + ": the banner closes the scrolling body", isInside(banner, decor.findViewById(R.id.parentPanel)));
        assertTrue(name + ": the banner is laid out whole", banner.getHeight() > 0 && banner.getVisibility() == View.VISIBLE);
    }

    private static boolean isInside(View view, View ancestor) {
        for (android.view.ViewParent p = view == null ? null : view.getParent(); p != null; p = p.getParent()) if (p == ancestor) return true;
        return false;
    }

    private static int top(View root, View view) { int y = 0; for (View v = view; v != root && v != null; v = (View) v.getParent()) y += v.getTop() - (v.getParent() instanceof View parent ? parent.getScrollY() : 0); return y; }

    private static TextView firstTextView(View view, String exact) {
        if (view instanceof TextView text && text.getText().toString().equals(exact)) return text;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final TextView found = firstTextView(group.getChildAt(i), exact); if (found != null) return found; }
        return null;
    }
}
