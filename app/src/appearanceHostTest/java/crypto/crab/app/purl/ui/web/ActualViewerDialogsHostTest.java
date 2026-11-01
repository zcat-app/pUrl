package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.Assert.*;

/**
 * Viewer dialogs that no earlier host group drew (P-054 round 10, Opus9 "missing evidence"): the console pane, the save dialog, the
 * processing/info dialog, and the archive-child Links list and online confirmation. The Links list and confirmation are the REAL
 * {@code ArchiveLinksController} dialogs driven by clicks on a synthetic parsed document; the console, save and info dialogs are the
 * PRODUCTION skin layouts (and, for the console, the real {@code WebConsoleRecycleAdapter}) in a {@code Dialog} built as
 * {@code WebActivity.showConsoleDialog} / {@code WebViewExportActivity.createSaveDialog/createInfoDialog} build them: those methods
 * sit inside Activities that need a live WebView and native routes, so only their view arguments are mirrored. Nothing is saved, exported,
 * opened or routed: no listener runs, and the synthetic console/link strings grant no authority.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualViewerDialogsHostTest {
    private static final java.util.List<String> FINDINGS = new java.util.ArrayList<>();
    private static final java.util.List<String> CANCEL_PROBE = new java.util.ArrayList<>();
    private static final java.util.List<String> UNAVOIDABLE = new java.util.ArrayList<>();
    private static String PROGRESS_NAME;
    private static final String LONG_PATH = "/storage/emulated/0/Download/website-very-long-subdomain-name.example.invalid-v_19-10-2026_14-03-55.mht";
    private static final String I2P_LINK = "http://stats.i2p/cgi-bin/newhosts.cgi";
    private static final String[] SCENARIOS = {"console", "console-empty", "save", "save-i2p", "info", "result", "result-failed", "result-long-path", "legacy-unused-delete",
            "progress-export", "progress-import", "failed-export", "failed-import",
            "archive-links", "archive-links-empty", "archive-links-limited", "archive-links-unavailable", "archive-links-failed",
            "archive-confirm", "archive-confirm-i2p", "archive-confirm-long"};
    private static final byte[] HTML = ("<!doctype html><html><body>"
            + "<a href=\"https://example.invalid/synthetic-one\">Synthetic first link</a>"
            + "<a href=\"https://example.invalid/synthetic-two\">Synthetic second link</a>"
            + "<a href=\"" + I2P_LINK + "\">Synthetic I2P link</a>"
            + "<a href=\"" + ActualViewerSceneHostTest.LONG_URL + "\">Synthetic long link</a></body></html>").getBytes(StandardCharsets.UTF_8);

    // Cycle 4: one method per locale. Robolectric keeps every shown dialog until the test ends, so a 21-scenario matrix per locale is the largest
    // body one test can hold without exhausting the test JVM heap; each run stays inside the six-minute bound.
    @Test public void viewerDialogsComposeForBothSkinsModesAndProfilesEnglish() throws Exception { renderDialogs(new String[]{"en"}, "en"); }

    @Test public void viewerDialogsComposeForBothSkinsModesAndProfilesCzech() throws Exception { renderDialogs(new String[]{"cs"}, "cs"); }

    @Test public void viewerDialogsComposeForBothSkinsModesAndProfilesSpanish() throws Exception { renderDialogs(new String[]{"es"}, "es"); }

    @Test public void viewerDialogsComposeForBothSkinsModesAndProfilesRussian() throws Exception { renderDialogs(new String[]{"ru"}, "ru"); }

    private void renderDialogs(String[] locales, String group) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/actual-viewer-dialog-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        FINDINGS.clear(); CANCEL_PROBE.clear(); UNAVOIDABLE.clear();
        int captures = 0;
        for (String locale : locales) {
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
                        final float density = host.getResources().getDisplayMetrics().density;
                        final int w = Math.round(profiles[p][0] * density), h = Math.round(profiles[p][1] * density);
                        for (String scenario : SCENARIOS) {
                            final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + names[p] + "-" + scenario;
                            final Dialog dialog = open(host, scenario, name);
                            final View decor = dialog.getWindow().getDecorView();
                            forceLtr(decor); // a detached dialog never resolves its direction: name it (every shipped locale is LTR) so button icons resolve like on a device
                            final boolean fullScreen = scenario.startsWith("console");
                            // The window's own frame: a sheet is bottom-gravity and as wide as its production params say; a card is centred inside the dialog margins.
                            final var windowParams = dialog.getWindow().getAttributes();
                            final boolean bottom = (windowParams.gravity & android.view.Gravity.VERTICAL_GRAVITY_MASK) == android.view.Gravity.BOTTOM;
                            final int frameWidth = fullScreen ? w : windowParams.width > 0 ? Math.min(windowParams.width, w) : bottom ? w : w - 96;
                            decor.measure(View.MeasureSpec.makeMeasureSpec(frameWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, fullScreen ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST));
                            decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                            CURRENT_WINDOW = dialog.getWindow();
                            try { check(name, scenario, decor, density, host); } catch (AssertionError failure) { FINDINGS.add(failure.getMessage()); }
                            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            final var canvas = new Canvas(bitmap);
                            canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                            if ((windowParams.flags & android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) canvas.drawColor(android.graphics.Color.argb(Math.round(255 * Math.min(1f, windowParams.dimAmount)), 0, 0, 0)); // the page behind a dialog is dimmed
                            canvas.translate(fullScreen ? 0 : (w - decor.getMeasuredWidth()) / 2f, fullScreen ? 0 : bottom ? Math.max(0, h - decor.getMeasuredHeight()) : Math.max(0, (h - decor.getMeasuredHeight()) / 2f));
                            decor.draw(canvas);
                            if (scenario.startsWith("archive-confirm")) try { probeCancel(name, decor, bitmap, Math.round((w - decor.getMeasuredWidth()) / 2f), Math.max(0, (h - decor.getMeasuredHeight()) / 2)); } catch (AssertionError failure) { FINDINGS.add(failure.getMessage()); }
                            try (var stream = new FileOutputStream(new File(output, name + ".png"))) {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                            } finally { bitmap.recycle(); }
                            if (scenario.equals("archive-confirm")) try { checkRouteToggle(name, decor, host); } catch (AssertionError failure) { FINDINGS.add(failure.getMessage()); }
                            if (scenario.startsWith("archive-confirm") || scenario.startsWith("result") || scenario.equals("save") || scenario.startsWith("progress")) try { checkCopyExact(name, decor, host); } catch (AssertionError failure) { FINDINGS.add(failure.getMessage()); }
                            dialog.dismiss();
                            captures++;
                        }
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
        assertEquals(locales.length * 5 * 4 * SCENARIOS.length, captures);
        java.nio.file.Files.write(new File(output, "unavoidable-word-cases-" + group + ".txt").toPath(), UNAVOIDABLE, StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "cancel-fill-probe-" + group + ".txt").toPath(), CANCEL_PROBE, StandardCharsets.UTF_8);
        assertTrue("dialog findings (all drawn, none hidden): " + FINDINGS, FINDINGS.isEmpty());
    }

    @Test public void compactArchiveDecisionShowsDestinationAndRoute() throws Exception {
        Application app=ApplicationProvider.getApplicationContext();
        java.util.List<String> failures=new java.util.ArrayList<>();
        File out=new File("build/responsive-archive-decision");out.mkdirs();
        for(String locale:new String[]{"en","cs","es","ru"}) for(int scale:new int[]{1,2}) for(var skin:Appearance.Skin.values()) {
            SharedPreferencesUtils.setAppLanguage(app,locale);
            RuntimeEnvironment.setQualifiers(locale+"-w320dp-h480dp-port-notnight-xhdpi");RuntimeEnvironment.setFontScale(scale);
            SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT));
            var owner=Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                var host=owner.get();float d=host.getResources().getDisplayMetrics().density;
                Dialog dialog=open(host,"archive-confirm","compact");View decor=dialog.getWindow().getDecorView();forceLtr(decor);
                int width=dialog.getWindow().getAttributes().width; if(width<=0)width=Math.round(272*d);
                for(int pass=0;pass<3;pass++){decor.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.round(480*d),View.MeasureSpec.AT_MOST));decor.layout(0,0,decor.getMeasuredWidth(),decor.getMeasuredHeight());}
                TextView message=firstText(decor,"example.invalid/synthetic-one");
                android.graphics.Rect visible=new android.graphics.Rect();boolean shown=message.getLocalVisibleRect(visible);
                String text=message.getText().toString();int routeEnd=text.indexOf("\n\n",text.indexOf("\n\n")+2);
                int bottom=message.getLayout().getLineBottom(message.getLayout().getLineForOffset(routeEnd-1))+message.getTotalPaddingTop();
                String cell=skin+"-"+locale+"-"+scale;
                System.out.println("ARCHIVE "+cell+" routeBottom="+bottom+" visible="+visible+" shown="+shown);
                if(!shown || visible.top!=0 || bottom>visible.bottom-Math.round(16*d))failures.add(cell+" route below first viewport: "+bottom+" > "+visible.bottom);
                assertEquals(host.getString(R.string.archive_online_confirmation,"https://example.invalid/synthetic-one",host.getString(R.string.archive_route_direct)),ViewerUrlBreaks.canonicalOf(message));
                checkPinned(cell,"archive-confirm",decor,d);
                for(int id:new int[]{android.R.id.button1,android.R.id.button2}) {
                    TextView button=decor.findViewById(id);
                    assertNull(cell+": both decision buttons are text only",((MaterialButton)button).getIcon());
                    System.out.println("ACTION "+cell+" "+button.getText()+" width="+button.getWidth()+" pad="+button.getPaddingLeft()+","+button.getPaddingRight()+" compound="+button.getCompoundPaddingLeft()+","+button.getCompoundPaddingRight()+" label="+button.getPaint().measureText(button.getText().toString())+" gravity="+((MaterialButton)button).getIconGravity()+" intrinsic="+(((MaterialButton)button).getIcon()==null?0:((MaterialButton)button).getIcon().getIntrinsicWidth()));
                    for(int line=0;line<button.getLineCount();line++) {
                        assertTrue(cell+": no clipped action",button.getLayout().getLineWidth(line)<=button.getWidth()-button.getCompoundPaddingLeft()-button.getCompoundPaddingRight());
                        int end=button.getLayout().getLineEnd(line);
                        if(end>0&&end<button.length())assertFalse(cell+": action word must stay whole: "+button.getText(),Character.isLetterOrDigit(button.getText().charAt(end-1))&&Character.isLetterOrDigit(button.getText().charAt(end)));
                    }
                }
                if(scale==1) {
                    View yes=decor.findViewById(android.R.id.button1),no=decor.findViewById(android.R.id.button2);
                    assertEquals(cell+": equal stacked button widths",yes.getWidth(),no.getWidth());
                    android.view.ViewGroup parent=(android.view.ViewGroup)yes.getParent();
                    assertEquals(cell+": stacked action fills reading width",parent.getWidth()-parent.getPaddingLeft()-parent.getPaddingRight(),yes.getWidth());
                }
                Bitmap bitmap=Bitmap.createBitmap(decor.getWidth(),decor.getHeight(),Bitmap.Config.ARGB_8888);decor.draw(new Canvas(bitmap));
                try(var stream=new java.io.FileOutputStream(new File(out,cell+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,stream);}bitmap.recycle();
                checkCopyExact(cell,decor,host);
                checkRouteToggle(cell,decor,host);
                dialog.dismiss();
            }finally{owner.pause().stop().destroy();ShadowDialog.reset();}
        }
        assertTrue(failures.toString(),failures.isEmpty());
    }

    private static Dialog open(AppearanceActivity host, String scenario, String name) throws Exception {
        switch (scenario) {
            case "console", "console-empty", "save", "save-i2p", "info", "result", "result-failed", "result-long-path", "legacy-unused-delete",
                    "progress-export", "progress-import", "failed-export", "failed-import" -> {
                final Dialog dialog = new Dialog(host);
                final boolean console = scenario.startsWith("console"), save = scenario.startsWith("save-") || scenario.equals("save");
                dialog.setContentView(AppearanceActivity.skinLayout(host, console ? R.layout.webview_console_dialog
                        // LEGACY layout no production screen uses any more (the editor's real dialog: ActualEditorHostTest).
                        : scenario.equals("legacy-unused-delete") ? R.layout.address_book_dialog_remove
                        : save ? R.layout.webview_save_dialog : R.layout.webview_info_dialog));
                if (console) {
                    final RecyclerView log = dialog.findViewById(R.id.dialog_console_log);
                    log.setLayoutManager(new LinearLayoutManager(host));
                    final List<WebConsoleItem> consoleRows = scenario.equals("console-empty") ? List.<WebConsoleItem>of() : List.of(
                            new WebConsoleItem("12:00:01", "Synthetic console message one"),
                            new WebConsoleItem("12:00:02", "Synthetic console message two, longer so that it wraps onto a second line at large text"),
                            new WebConsoleItem("12:00:03", "Synthetic console message three"));
                    log.setAdapter(new WebConsoleRecycleAdapter(consoleRows));
                    // Mirrors WebActivity.showConsoleDialog: the PRODUCTION Copy binder on the production layout's button (no sink: this test only draws it).
                    ConsoleCopy.bind(dialog.findViewById(R.id.console_copy), consoleRows, () -> true, null);
                    // Mirrors WebActivity.showConsoleDialog's bindings (the route word and the empty state).
                    ((TextView) dialog.findViewById(R.id.console_subtitle)).setText(R.string.console_subtitle_tor);
                    dialog.findViewById(R.id.console_empty).setVisibility(scenario.equals("console-empty") ? View.VISIBLE : View.GONE);
                }
                if (save) {
                    // Mirrors WebViewExportActivity.createSaveDialog's bindings: URL, suggested file name, and the I2P refusal instead of the archive command.
                    ViewerUrlBreaks.show(dialog.findViewById(R.id.save_sheet_url), ActualViewerSceneHostTest.LONG_URL, ViewerUrlBreaks.Kind.URL, false);
                    ViewerUrlBreaks.show(dialog.findViewById(R.id.save_sheet_file_name), crypto.crab.app.purl.utils.WebViewUtils.getExportFileName(ActualViewerSceneHostTest.LONG_URL, "mht"), ViewerUrlBreaks.Kind.FILE, false);
                    ViewerPresentation.saveSheetLargeText(dialog.findViewById(R.id.main)); // the production createSaveDialog calls the same rule
                    if (scenario.equals("save-i2p")) {
                        for (int id : new int[]{R.id.dialog_add_archive_mht, R.id.save_sheet_limit})
                            dialog.findViewById(id).setVisibility(View.GONE);
                        final View divider = dialog.findViewById(R.id.save_sheet_divider);
                        if (divider != null) divider.setVisibility(View.GONE);
                        dialog.findViewById(R.id.dialog_archive_unavailable).setVisibility(View.VISIBLE);
                    }
                }
                if (scenario.equals("legacy-unused-delete"))
                    ((TextView) dialog.findViewById(R.id.address_remove_label)).setText(host.getString(R.string.address_remove_label, "Synthetic saved link"));
                if (scenario.equals("info")) {
                    ((TextView) dialog.findViewById(R.id.info_label)).setText(R.string.library_working);
                    dialog.findViewById(R.id.info_close).setVisibility(View.VISIBLE);
                }
                if (scenario.startsWith("progress") || scenario.startsWith("failed")) {
                    // WebViewExportActivity.createInfoDialog/createFailureDialog/showArchiveProgress: the same production presenters on the production layout.
                    final boolean exporting = scenario.endsWith("export"), failed = scenario.startsWith("failed");
                    final String message = failed ? host.getString(exporting ? R.string.archive_export_fail : R.string.archive_import_failed)
                            : host.getString(exporting ? R.string.processing_mht : R.string.archive_import_progress);
                    ((TextView) dialog.findViewById(R.id.info_label)).setText(message);
                    if (failed) {
                        dialog.findViewById(R.id.info_close).setVisibility(View.VISIBLE);
                        ViewerPresentation.showArchiveFailure(dialog.findViewById(R.id.main), message, exporting);
                    } else {
                        PROGRESS_NAME = exporting ? crypto.crab.app.purl.utils.WebViewUtils.getExportFileName(ActualViewerSceneHostTest.LONG_URL, "mht") : null;
                        ViewerPresentation.showArchiveProgress(dialog.findViewById(R.id.main), exporting, PROGRESS_NAME);
                        final TextView cancel = dialog.findViewById(R.id.info_close);
                        cancel.setText(R.string.archive_cancel);
                        cancel.setVisibility(View.VISIBLE);
                    }
                }
                if (scenario.startsWith("result")) {
                    // The PRODUCTION result presenter (WebViewExportActivity.createResultDialog calls the same method) with synthetic inputs: the canonical messages.
                    final boolean ok = !scenario.equals("result-failed");
                    final String path = scenario.equals("result-long-path") ? LONG_PATH : "/storage/emulated/0/Download/synthetic-page.mht";
                    final String message = ok ? host.getString(R.string.processing_mht_ok, path) : host.getString(R.string.archive_export_fail);
                    ((TextView) dialog.findViewById(R.id.info_label)).setText(message);
                    dialog.findViewById(R.id.info_close).setVisibility(View.VISIBLE);
                    ViewerPresentation.showResult(dialog.findViewById(R.id.main), message, ok ? path : null, ok);
                }
                if (console) {
                    final var params = dialog.getWindow().getAttributes();
                    params.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
                    params.height = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
                    dialog.getWindow().setAttributes(params);
                } else if (save) ViewerPresentation.placeDialog(dialog, true); // the production createSaveDialog's own placement
                else ViewerPresentation.placeDialog(dialog, AppearanceActivity.isZorro(host)); // the production createInfoDialog's own placement (E: sheet, B: centred card)
                ScreenCapturePolicy.showDialog(dialog, host);
                ShadowLooper.idleMainLooper();
                return dialog;
            }
            default -> {
                final var links = new MaterialButton(host);
                final var status = new TextView(host);
                final var controller = new ArchiveLinksController(host, false, () -> true, (url, policy) -> { }, links, status);
                controller.replace(linksDocument(scenario));
                assertTrue(name + ": the Links entry is enabled for a parsed document", links.isEnabled());
                assertTrue(links.performClick());
                ShadowLooper.idleMainLooper();
                Dialog dialog = ShadowDialog.getLatestDialog();
                assertNotNull(name + ": real Links dialog", dialog);
                if (scenario.startsWith("archive-confirm")) {
                    final var list = firstList(dialog.getWindow().getDecorView());
                    list.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST));
                    list.layout(0, 0, list.getMeasuredWidth(), list.getMeasuredHeight());
                    assertEquals(name + ": all four links are listed", 4, list.getAdapter().getCount());
                    final int chosen = scenario.endsWith("i2p") ? 2 : scenario.endsWith("long") ? 3 : 0;
                    list.performItemClick(list.getAdapter().getView(chosen, null, list), chosen, 0);
                    ShadowLooper.idleMainLooper();
                    dialog = ShadowDialog.getLatestDialog();
                    assertNotNull(dialog);
                }
                return dialog;
            }
        }
    }

    private static android.view.Window CURRENT_WINDOW;

    private static void forceLtr(View view) {
        view.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) forceLtr(group.getChildAt(i));
    }

    private static void check(String name, String scenario, View decor, float density, AppearanceActivity host) {
        assertTrue(name + ": dialog has a size", decor.getMeasuredHeight() > 0 && decor.getMeasuredWidth() > 0);
        ViewerTextProbes.scan(name, decor, FINDINGS, UNAVOIDABLE);
        checkPinned(name, scenario, decor, density);
        final boolean zorroSkin = AppearanceActivity.isZorro(host);
        final boolean sheetScenario = scenario.startsWith("progress") || scenario.startsWith("failed") || scenario.startsWith("result") || scenario.equals("archive-links")
                || scenario.startsWith("archive-links-") || scenario.startsWith("save");
        final android.view.Window window = CURRENT_WINDOW;
        if (window != null && sheetScenario && !scenario.startsWith("save"))
            assertEquals(name + ": E draws this as a bottom sheet, B as a centred dialog", zorroSkin ? android.view.Gravity.BOTTOM : android.view.Gravity.CENTER,
                    window.getAttributes().gravity == 0 ? android.view.Gravity.CENTER : window.getAttributes().gravity);
        if (window != null && zorroSkin && sheetScenario) {
            // E's sheet as the design draws it (E DESIGN "Sheet vs dialog", screen_viewer_archiving): a panel at the bottom, at most 640dp wide, with the grabber and the ink edge.
            final int max = Math.round(640 * density);
            assertTrue(name + ": a sheet is at most 640dp wide (" + decor.getMeasuredWidth() + " <= " + max + ")", decor.getMeasuredWidth() <= max + 1);
            if (scenario.startsWith("archive-links")) assertTrue(name + ": the links sheet's window is the design's sheet panel", sameDrawable(host.getDrawable(R.drawable.e_bg_sheet), decor.getBackground()));
            else {
                final android.view.View main = decor.findViewById(R.id.main);
                assertNotNull(name, main);
                assertTrue(name + ": the panel is the design's sheet drawable (top-rounded, ink edge)", sameDrawable(host.getDrawable(R.drawable.e_bg_sheet), main.getBackground()));
                boolean handle = decor.findViewWithTag("e_sheet_handle") != null;
                if (!handle) handle = hasGrabber(decor, density);
                assertTrue(name + ": the grabber handle is drawn", handle);
            }
            assertTrue(name + ": the sheet fits the screen height (its own scroll serves a taller panel)", decor.getMeasuredHeight() <= host.getResources().getDisplayMetrics().heightPixels);
        }
        if (window != null && scenario.startsWith("archive-confirm"))
            assertNotEquals(name + ": the consent stays a centred dialog in both skins", android.view.Gravity.BOTTOM, window.getAttributes().gravity);
        switch (scenario) {
            case "console", "console-empty" -> {
                final RecyclerView log = decor.findViewById(R.id.dialog_console_log);
                final boolean empty = scenario.equals("console-empty");
                assertEquals(name + ": every synthetic message is an adapter row", empty ? 0 : 3, log.getAdapter().getItemCount());
                assertEquals(name + ": an empty log says so", empty ? View.VISIBLE : View.GONE, decor.findViewById(R.id.console_empty).getVisibility());
                assertNotNull(name + ": the route/order line", ((TextView) decor.findViewById(R.id.console_subtitle)).getText());
                assertNotNull(name + ": Close", decor.findViewById(R.id.close));
                final View copyCommand = decor.findViewById(R.id.console_copy);
                assertNotNull(name + ": Copy console log is drawn", copyCommand);
                assertEquals(name + ": Copy is enabled exactly when rows exist", !empty, copyCommand.isEnabled());
                assertTrue(name + ": Copy keeps a 48dp target", copyCommand.getHeight() >= Math.round(48 * density) - 1 && copyCommand.getWidth() >= Math.round(48 * density) - 1);
                assertTrue(name + ": the console fills the screen", decor.getMeasuredHeight() >= Math.round(host.getResources().getDisplayMetrics().heightPixels * 0.9f));
                if (!empty) {
                    // Cycle 1: the card hugs a short log (the template), and only the rows between others draw a divider.
                    // A RecyclerView binds only the rows that fit (a 320x480 screen at 200% shows two), so the divider rule is checked per bound row.
                    assertTrue(name + ": at least the first row is bound", log.getChildCount() >= 1);
                    for (int i = 0; i < log.getChildCount(); i++) {
                        final int position = log.getChildAdapterPosition(log.getChildAt(i));
                        assertEquals(name + ": row " + position + (position == 2 ? " (the last) has no trailing divider" : " keeps its divider"),
                                position == 2 ? View.GONE : View.VISIBLE, log.getChildAt(i).findViewById(R.id.console_divider).getVisibility());
                    }
                    if (log.getChildCount() == 3)
                        assertTrue(name + ": a three-row log hugs its rows instead of filling the card area (" + log.getHeight() + "px)", log.getHeight() < decor.getMeasuredHeight() * 0.7f);
                }
            }
            case "save", "save-i2p" -> {
                final boolean i2p = scenario.equals("save-i2p");
                for (int id : i2p ? new int[]{R.id.dialog_add_address_book, R.id.dialog_add_close} : new int[]{R.id.dialog_add_address_book, R.id.dialog_add_archive_mht, R.id.dialog_add_close}) {
                    final View action = decor.findViewById(id);
                    assertNotNull(name, action);
                    assertTrue(name + ": 48dp action " + id, action.getHeight() >= Math.round(48 * density) - 1);
                }
                assertEquals(name + ": the I2P refusal replaces the archive command", i2p ? View.VISIBLE : View.GONE, decor.findViewById(R.id.dialog_archive_unavailable).getVisibility());
                final TextView actionTitle = firstText(decor, host.getString(R.string.add_to_address_book));
                assertNotNull(name, actionTitle);
                assertTrue(name + ": the action title keeps a readable column (" + actionTitle.getWidth() + " of " + decor.getMeasuredWidth() + "px)",
                        actionTitle.getWidth() >= decor.getMeasuredWidth() * 0.5f);
                assertTrue(name + ": the sheet names its page", ((TextView) decor.findViewById(R.id.save_sheet_url)).getText().length() > 0);
            }
            case "legacy-unused-delete" -> {
                for (int id : new int[]{R.id.address_remove_yes, R.id.address_remove_no}) {
                    final View action = decor.findViewById(id);
                    assertNotNull(name, action);
                    assertTrue(name + ": 48dp action", action.getHeight() >= Math.round(48 * density) - 1);
                }
            }
            case "info" -> assertEquals(name + ": close is drawn when cancelable", View.VISIBLE, decor.findViewById(R.id.info_close).getVisibility());
            case "result", "result-failed", "result-long-path" -> checkResult(name, !scenario.equals("result-failed"), scenario.equals("result-long-path") ? LONG_PATH : "/storage/emulated/0/Download/synthetic-page.mht", decor, density, host);
            case "progress-export", "progress-import" -> checkProgress(name, scenario.endsWith("export"), decor, density, host);
            case "failed-export", "failed-import" -> checkFailure(name, scenario.endsWith("export"), decor, density, host);
            case "archive-links" -> {
                assertNotNull(name + ": title", decor.findViewById(R.id.alertTitle));
                checkLinksList(name, decor, density, host, 4);
            }
            case "archive-links-empty", "archive-links-limited", "archive-links-unavailable", "archive-links-failed" -> checkLinksState(name, scenario, decor, host);
            default -> {
                final boolean i2pChild = scenario.endsWith("i2p"), longChild = scenario.endsWith("long");
                final String target = i2pChild ? I2P_LINK : longChild ? ActualViewerSceneHostTest.LONG_URL : "https://example.invalid/synthetic-one";
                if (i2pChild) {
                    assertNull(name + ": an I2P destination offers no Direct/Tor choice", decor.findViewById(R.id.archive_child_direct));
                    final TextView choiceLabel = decor.findViewById(R.id.archive_confirm_choice);
                    assertEquals(name + ": the label names the one I2P visit", host.getString(R.string.archive_confirm_choice_i2p), choiceLabel.getText().toString());
                    final TextView message = firstText(decor, "stats.i2p");
                    assertNotNull(name + ": the I2P confirmation shows its destination", message);
                    assertEquals(name + ": the canonical I2P confirmation", host.getString(R.string.archive_i2p_confirmation, I2P_LINK, host.getString(R.string.i2p_visit_start), host.getString(R.string.load_page)),
                            ViewerUrlBreaks.canonicalOf(message));
                    assertEquals(name + ": the Route: I2P paragraph carries the I2P glyph", 1,
                            ((android.text.Spanned) message.getText()).getSpans(0, message.length(), ViewerPresentation.RouteGlyphSpan.class).length);
                    assertNull(name+": I2P action is text only",((MaterialButton)decor.findViewById(android.R.id.button1)).getIcon());
                    checkWell(name, decor, message, density, AppearanceActivity.isZorro(host));
                    return;
                }
                assertNotNull(name + ": route choice for an ordinary link", decor.findViewById(R.id.archive_child_direct));
                // The confirmation text shares android.R.id.message with the AlertDialog's own (unused) message view, so it is found by its content.
                final TextView message = firstText(decor, longChild ? "very-long-subdomain" : "example.invalid/synthetic-one");
                assertNotNull(name + ": confirmation names the destination", message);
                assertTrue(name + ": confirmation is laid out", message.getLayout() != null && message.getLineCount() > 0);
                // Cycle 1: the template's label and destination well frame ONE canonical message (exact text, selectable, display spans only).
                final TextView choice = decor.findViewById(R.id.archive_confirm_choice);
                assertNotNull(name + ": the one-fresh-visit label", choice);
                assertEquals(name + ": label text", host.getString(R.string.archive_confirm_choice), choice.getText().toString());
                final TextView kind = decor.findViewById(R.id.archive_confirm_destination);
                assertEquals(name + ": destination kind comes from the real parsed destination",
                        host.getString(R.string.archive_confirm_destination, host.getString(R.string.destination_web)), kind.getText().toString());
                final var radios = (android.widget.RadioGroup) decor.findViewById(R.id.archive_child_direct).getParent();
                final boolean tor = radios.getCheckedRadioButtonId() == R.id.archive_child_tor;
                assertEquals(name + ": the message is exactly the canonical confirmation (spans and break markers are display only)",
                        host.getString(R.string.archive_online_confirmation, target,
                                host.getString(tor ? R.string.archive_route_tor : R.string.archive_route_direct)), ViewerUrlBreaks.canonicalOf(message));
                assertNull(name + ": no separate description: the canonical text is what accessibility speaks", message.getContentDescription());
                assertTrue(name + ": the message is selectable", message.isTextSelectable());
                final var spans = ((android.text.Spanned) message.getText()).getSpans(0, message.length(), android.text.style.TypefaceSpan.class);
                assertEquals(name + ": the destination alone is monospace", 1, spans.length);
                assertEquals(name + ": monospace covers the destination", target,
                        message.getText().subSequence(((android.text.Spanned) message.getText()).getSpanStart(spans[0]), ((android.text.Spanned) message.getText()).getSpanEnd(spans[0])).toString().replace("\u200B", "").replace("\u2060", ""));
                assertTrue(name + ": the label is fully laid out (no clipped line)", choice.getLayout() != null
                        && choice.getHeight() >= choice.getLayout().getLineBottom(choice.getLineCount() - 1));
                assertEquals(name + ": no ellipsized label", 0, choice.getLayout().getEllipsisCount(choice.getLineCount() - 1));
                for (int id : new int[]{android.R.id.button1, android.R.id.button2}) {
                    final View action = decor.findViewById(id);
                    assertTrue(name + ": 48dp action " + id, action.getHeight() >= Math.round(48 * density) - 1);
                }
                // Ordinary windows keep the scope above the title; compact enlarged windows prioritize the destination.
                final TextView alertTitle = decor.findViewById(R.id.alertTitle);
                var config=host.getResources().getConfiguration();
                if(config.screenWidthDp>360 || config.fontScale<1.5f)
                    assertTrue(name + ": scope above title", top(decor,choice)<top(decor,alertTitle));
                else assertTrue(name+": compact scope follows destination",top(decor,choice)>top(decor,message));
                // Cycle 3: ONE route statement. No separate Route row; the glyph and bold are display spans on the canonical message's own Route paragraph.
                assertNull(name + ": no duplicate Route row", decor.findViewById(R.id.archive_confirm_route));
                final var margins = ((android.text.Spanned) message.getText()).getSpans(0, message.length(), ViewerPresentation.RouteGlyphSpan.class);
                assertEquals(name + ": the Route paragraph carries the route glyph in its leading margin", 1, margins.length);
                final var spanned = (android.text.Spanned) message.getText();
                // the canonical confirmation's own second paragraph (destination, ROUTE, explanation)
                final String routeWord = ViewerUrlBreaks.canonicalOf(message).split("\n\n")[1];
                assertTrue(name + ": the Route paragraph names the chosen route", routeWord.endsWith(host.getString(tor ? R.string.archive_route_tor : R.string.archive_route_direct)));
                assertEquals(name + ": the glyph's paragraph is exactly the Route paragraph (and its own line break)", routeWord + "\n",
                        message.getText().subSequence(spanned.getSpanStart(margins[0]), spanned.getSpanEnd(margins[0])).toString());
                assertTrue(name + ": the message draws its glyph margin on the first Route line", message.getLayout().getParagraphLeft(message.getLayout().getLineForOffset(spanned.getSpanStart(margins[0]))) >= 0);
                checkWell(name, decor, message, density, AppearanceActivity.isZorro(host));
                assertNull(name+": Online action is text only",((MaterialButton)decor.findViewById(android.R.id.button1)).getIcon());
            }
        }
    }

    /**
     * Cycle 9 (V3): the confirmation is ONE uncapped view in the scrolling body (no inner scroll). E (archive_open_online): the well is drawn behind the label, the destination
     * and the Route line only; the explanation lies below the well's edge, aligned with it (not inset), and the destination paragraph is inset like the well's content.
     */
    private static void checkWell(String name, View decor, TextView message, float density, boolean zorro) {
        assertTrue(name + ": the whole confirmation is laid out in the view (no capped inner scroll)", message.getLayout() != null
                && message.getHeight() >= message.getLayout().getHeight() + message.getTotalPaddingTop() + message.getTotalPaddingBottom() - 1 && !message.canScrollVertically(1));
        checkRouteGlyphSize(name, message, density, zorro);
        if (!zorro) return;
        assertTrue(name + ": E's partial well", message.getParent() instanceof ViewerPresentation.PartialWell);
        final ViewerPresentation.PartialWell well = (ViewerPresentation.PartialWell) message.getParent();
        final String text = message.getText().toString();
        final android.text.Layout layout = message.getLayout();
        final int routeEnd = ViewerPresentation.wellEnd(text);
        assertTrue(name + ": a Route paragraph ends the well", routeEnd > 0);
        final int explanationLine = layout.getLineForOffset(routeEnd + 2);
        final int bottom = well.wellBottom();
        assertTrue(name + ": the well ends below the Route line", bottom >= message.getTop() + message.getTotalPaddingTop() + layout.getLineBottom(layout.getLineForOffset(routeEnd)));
        assertTrue(name + ": the explanation starts below the well's edge (" + (message.getTop() + message.getTotalPaddingTop() + layout.getLineTop(explanationLine)) + " >= " + bottom + ")",
                message.getTop() + message.getTotalPaddingTop() + layout.getLineTop(explanationLine) >= bottom);
        assertTrue(name + ": the well is shorter than its view (the explanation is outside it)", bottom < well.getHeight());
        assertEquals(name + ": the explanation is aligned with the well's edge", 0, layout.getParagraphLeft(explanationLine));
        assertEquals(name + ": the destination is inset like the well's content", Math.round(12 * density), layout.getParagraphLeft(0));
    }

    /**
     * Cycle 10 (D9-3 of viewer-09-opus): the Route glyph is sized with the text, as both designs size icons inside text (B icon_route, E icon_inline: 20sp), and it stays
     * inside the first Route line's own height (line metrics unchanged: no overlap with the destination or the explanation).
     */
    static void checkRouteGlyphSize(String name, TextView message, float density, boolean zorro) {
        final var spanned = (android.text.Spanned) message.getText();
        final var margins = spanned.getSpans(0, message.length(), ViewerPresentation.RouteGlyphSpan.class);
        assertEquals(name + ": one Route glyph", 1, margins.length);
        final int inset = zorro ? Math.round(12 * density) : 0, gap = Math.round(8 * density);
        final int expected = message.getResources().getDimensionPixelSize(zorro ? R.dimen.e_icon_inline : R.dimen.b_icon_route);
        final int size = margins[0].getLeadingMargin(true) - inset - gap;
        assertEquals(name + ": the Route glyph is the text-scaled design size (" + size + " vs " + expected + ")", expected, size);
        final android.text.Layout layout = message.getLayout();
        final int line = layout.getLineForOffset(spanned.getSpanStart(margins[0]));
        assertTrue(name + ": the Route glyph fits its line (" + size + " <= " + (layout.getLineBottom(line) - layout.getLineTop(line)) + ")", size <= layout.getLineBottom(line) - layout.getLineTop(line));
    }

    /**
     * After the frame is captured (a radio mid-animation must not appear in it): choosing Tor changes the Route row and the exact canonical
     * message together, choosing Direct restores them, and nothing is opened. The actions stay text only.
     */
    private static void checkRouteToggle(String name, View decor, AppearanceActivity host) {
        final TextView message = firstText(decor, "example.invalid/synthetic-one");
        ((android.widget.RadioButton) decor.findViewById(R.id.archive_child_tor)).setChecked(true);
        assertNull(name+": Tor choice keeps the action text only",((MaterialButton)decor.findViewById(android.R.id.button1)).getIcon());
        assertEquals(name + ": choosing Tor changes the exact canonical message", host.getString(R.string.archive_online_confirmation, "https://example.invalid/synthetic-one",
                host.getString(R.string.archive_route_tor)), ViewerUrlBreaks.canonicalOf(message));
        assertEquals(name + ": the Route paragraph keeps one glyph span", 1, ((android.text.Spanned) message.getText()).getSpans(0, message.length(), ViewerPresentation.RouteGlyphSpan.class).length);
        ((android.widget.RadioButton) decor.findViewById(R.id.archive_child_direct)).setChecked(true);
        assertNull(name+": Direct choice keeps the action text only",((MaterialButton)decor.findViewById(android.R.id.button1)).getIcon());
        assertEquals(name + ": choosing Direct restores it", host.getString(R.string.archive_online_confirmation, "https://example.invalid/synthetic-one",
                host.getString(R.string.archive_route_direct)), ViewerUrlBreaks.canonicalOf(message));
    }

    /**
     * Cycle 8 (R3): every action of the family is pinned (E DESIGN "Dialogs ... actions pinned below it"; B Save pins Close under its divider): outside every scrolling body,
     * wholly inside the window at this profile, a whole 48dp target. A body that does not fit scrolls above them.
     */
    private static void checkPinned(String name, String scenario, View decor, float density) {
        final int[] ids = scenario.startsWith("console") || scenario.equals("legacy-unused-delete") ? new int[0]
                : scenario.startsWith("save") ? new int[]{R.id.dialog_add_close}
                : scenario.startsWith("archive") ? new int[]{android.R.id.button1, android.R.id.button2}
                : new int[]{R.id.info_open, R.id.info_close};
        int checked = 0;
        for (int id : ids) {
            final View action = decor.findViewById(id);
            if (action == null || action.getVisibility() != View.VISIBLE) continue;
            checked++;
            assertNull(name + ": action " + id + " is pinned, not inside a scrolling body", scrollerAbove(action));
            final int bottom = top(decor, action) + action.getHeight();
            assertTrue(name + ": action " + id + " is wholly inside the window (" + bottom + " <= " + decor.getMeasuredHeight() + ")", top(decor, action) >= 0 && bottom <= decor.getMeasuredHeight() + 1);
            assertTrue(name + ": action " + id + " is a whole 48dp target", action.getHeight() >= Math.round(48 * density) - 1);
        }
        if (ids.length > 0) assertTrue(name + ": the family's actions were found", checked > 0);
    }

    /** The archive result sheet as the designs draw it; all values are the production presenter's, the messages the canonical ones. */
    private static void checkResult(String name, boolean ok, String savedPath, View decor, float density, AppearanceActivity host) {
        final boolean zorro = AppearanceActivity.isZorro(host);
        if (zorro) {
            assertEquals(name + ": E's sheet is titled", host.getString(R.string.archive_result_title), ((TextView) decor.findViewById(R.id.info_title)).getText().toString());
            assertEquals(name + ": E's status band states the outcome", host.getString(ok ? R.string.archive_result_done : R.string.archive_result_failed),
                    ((TextView) decor.findViewById(R.id.info_status_label)).getText().toString());
            assertTrue(name + ": E's status band has its glyph", ((android.widget.ImageView) decor.findViewById(R.id.info_status_icon)).getDrawable() != null);
            // Cycle 8 (R7, viewer_archive_done): ONE bordered box holds the status, the message and the saved path (no "Saved file" label, no well of its own)
            final View box = decor.findViewById(R.id.info_status_box);
            assertNotNull(name + ": the status box", box);
            assertTrue(name + ": the message is inside the box", isInside(decor.findViewById(R.id.info_label), box));
            if (ok) {
                assertTrue(name + ": the saved path is inside the same box", isInside(decor.findViewById(R.id.info_path), box));
                assertNull(name + ": the path has no well of its own inside the box", decor.findViewById(R.id.info_path).getBackground());
                assertEquals(name + ": no separate Saved file label", View.GONE, decor.findViewById(R.id.info_path_label).getVisibility());
            }
        } else {
            assertEquals(name + ": B shows the centred status icon", View.VISIBLE, decor.findViewById(R.id.info_head_icon).getVisibility());
            assertTrue(name + ": B's icon is drawn", ((android.widget.ImageView) decor.findViewById(R.id.info_head_icon)).getDrawable() != null);
            assertEquals(name + ": B's headline states the outcome", host.getString(ok ? R.string.archive_result_saved_title : R.string.archive_result_not_saved_title),
                    ((TextView) decor.findViewById(R.id.info_headline)).getText().toString());
            assertEquals(name + ": B has no second title or band", View.GONE, decor.findViewById(R.id.info_status_band).getVisibility());
        }
        final TextView label = decor.findViewById(R.id.info_label), path = decor.findViewById(R.id.info_path);
        final String full = ok ? host.getString(R.string.processing_mht_ok, savedPath) : host.getString(R.string.archive_export_fail);
        assertNull(name + ": the label has no description of its own; the path well is its own spoken node", label.getContentDescription());
        if (ok) assertEquals(name + ": the path well is a spoken node of its own", View.IMPORTANT_FOR_ACCESSIBILITY_YES, path.getImportantForAccessibility());
        if (!ok) assertEquals(name + ": a failure shows its whole message", full, label.getText().toString());
        assertEquals(name + ": the path well exists exactly on success", ok ? View.VISIBLE : View.GONE, path.getVisibility());
        if (ok) {
            assertEquals(name + ": the well holds the exact saved path", savedPath, ViewerUrlBreaks.canonicalOf(path));
            assertTrue(name + ": the path is selectable and left-to-right", path.isTextSelectable() && path.getTextDirection() == View.TEXT_DIRECTION_LTR);
            assertTrue(name + ": the message before the well plus the path equals the canonical message", full.replace("\n", " ").contains(label.getText().toString().trim())
                    && full.endsWith(savedPath.substring(savedPath.lastIndexOf('/') + 1)));
            assertTrue(name + ": the whole path is laid out", path.getLayout() != null && path.getLayout().getLineEnd(path.getLineCount() - 1) == path.getText().length());
        }
        final View close = decor.findViewById(R.id.info_close);
        assertTrue(name + ": Close is a whole 48dp target", close.getHeight() >= Math.round(48 * density) - 1 && close.getVisibility() == View.VISIBLE);
        final View open = decor.findViewById(R.id.info_open);
        if (zorro) {
            assertEquals(name + ": E leads a successful result with Open snapshot", ok ? View.VISIBLE : View.GONE, open.getVisibility());
            if (ok) {
                assertEquals(name + ": its label is the existing Open snapshot", host.getString(R.string.archive_import_title_short), ((MaterialButton) open).getText().toString());
                assertTrue(name + ": it keeps the file glyph and a 48dp target", ((MaterialButton) open).getIcon() != null && open.getHeight() >= Math.round(48 * density) - 1);
                assertTrue(name + ": Open snapshot comes before Close", top(decor, open) < top(decor, close));
            }
        } else {
            assertNull(name + ": B's result has no Open action", open);
            assertEquals(name + ": B's Close is the filled action", host.getColor(R.color.b_on_primary), ((MaterialButton) close).getTextColors().getDefaultColor());
        }
    }

    /** Archiving/opening progress: indeterminate (no percent, time or invented file name), the real explanation, Cancel as the only action. */
    private static String describeRange(android.view.accessibility.AccessibilityNodeInfo.RangeInfo info) {
        return info == null ? "none" : "type " + info.getType() + " min " + info.getMin() + " max " + info.getMax() + " current " + info.getCurrent();
    }

    /** Two drawables paint the same pixels at the same bounds (constant states are not shared between inflations). */
    private static boolean sameDrawable(android.graphics.drawable.Drawable expected, android.graphics.drawable.Drawable actual) {
        if (expected == null || actual == null) return false;
        final android.graphics.Bitmap a = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888), b = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888);
        final android.graphics.drawable.Drawable e = expected.getConstantState().newDrawable().mutate(), g = actual.getConstantState().newDrawable().mutate();
        e.setBounds(0, 0, 96, 96); g.setBounds(0, 0, 96, 96);
        e.draw(new Canvas(a)); g.draw(new Canvas(b));
        return a.sameAs(b);
    }

    /** Save's layout draws its grabber in XML: a 40x5dp view with no id. */
    private static boolean hasGrabber(View root, float density) {
        if (root.getWidth() == Math.round(40 * density) && root.getHeight() == Math.round(5 * density) && !(root instanceof android.view.ViewGroup)) return true;
        if (root instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) if (hasGrabber(group.getChildAt(i), density)) return true;
        return false;
    }

    private static void checkProgress(String name, boolean exporting, View decor, float density, AppearanceActivity host) {
        final boolean zorro = AppearanceActivity.isZorro(host);
        final String head = host.getString(exporting ? R.string.processing_mht : R.string.archive_import_progress);
        final TextView headline = decor.findViewById(zorro ? R.id.info_title : R.id.info_headline);
        assertEquals(name + ": the progress headline is the existing message", head, headline.getText().toString());
        assertEquals(name + ": the headline is the polite live message", View.ACCESSIBILITY_LIVE_REGION_POLITE, headline.getAccessibilityLiveRegion());
        final View bar = decor.findViewById(R.id.info_progress);
        assertEquals(name + ": an indeterminate track is drawn", View.VISIBLE, bar.getVisibility());
        assertTrue(name + ": it is indeterminate (no invented percent)", !(bar instanceof android.widget.ProgressBar p) || p.isIndeterminate());
        assertTrue(name + ": the track is drawn with height", bar.getHeight() > 0 && bar.getWidth() > 0);
        // B4 (cycle 6): the bar's accessibility semantics. B names it with its headline, E says there is no time estimate; never a range, percent or ETA.
        final android.view.accessibility.AccessibilityNodeInfo barNode = bar.createAccessibilityNodeInfo();
        assertEquals(name + ": the bar is a progress bar", android.widget.ProgressBar.class.getName(), String.valueOf(barNode.getClassName()));
        // no range, value or percent: API 36 states "indeterminate" as a range TYPE with no current value; older platforms give no range at all
        assertTrue(name + ": an indeterminate bar announces no value or percent (range " + describeRange(barNode.getRangeInfo()) + ")",
                barNode.getRangeInfo() == null || barNode.getRangeInfo().getType() == android.view.accessibility.AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INDETERMINATE);
        final String expectedName = zorro ? host.getString(exporting ? R.string.archive_progress_a11y_export : R.string.archive_progress_a11y_import) : head;
        assertEquals(name + ": the bar's spoken name", expectedName, String.valueOf(barNode.getContentDescription()));
        assertEquals(name + ": the bar is not itself a live region (the headline is the one live message)", View.ACCESSIBILITY_LIVE_REGION_NONE, bar.getAccessibilityLiveRegion());
        assertTrue(name + ": the bar is exposed to accessibility", bar.isImportantForAccessibility());
        assertFalse(name + ": no percentage or ETA in the spoken name", expectedName.matches(".*(\\d+\\s*%|\\d+:\\d+).*"));
        if (zorro) assertNotEquals(name + ": E's spoken name is not just the headline (it states the absence of an estimate)", head, expectedName);
        if (!zorro) assertEquals(name + ": B's icon is the download glyph", View.VISIBLE, decor.findViewById(R.id.info_head_icon).getVisibility());
        final View note = decor.findViewById(zorro ? R.id.info_note : R.id.info_label);
        assertEquals(name + ": the capture explanation exists exactly for an export", exporting ? View.VISIBLE : View.GONE, note.getVisibility());
        final TextView file = decor.findViewById(R.id.info_path);
        assertEquals(name + ": a file name is shown exactly when the job has one (an export's suggested name)", exporting ? View.VISIBLE : View.GONE, file.getVisibility());
        if (exporting) assertEquals(name + ": it is the real suggested name the job holds", PROGRESS_NAME, ViewerUrlBreaks.canonicalOf(file));
        assertEquals(name + ": no Open or second action", View.GONE, decor.findViewById(R.id.info_open) == null ? View.GONE : decor.findViewById(R.id.info_open).getVisibility());
        final MaterialButton cancel = decor.findViewById(R.id.info_close);
        assertEquals(name + ": Cancel is the existing archive_cancel", host.getString(R.string.archive_cancel), cancel.getText().toString());
        assertTrue(name + ": Cancel is a whole 48dp target", cancel.getHeight() >= Math.round(48 * density) - 1 && cancel.getVisibility() == View.VISIBLE);
    }

    /** Capture/export/import failure: failure variant, the canonical message, no retry. */
    private static void checkFailure(String name, boolean exporting, View decor, float density, AppearanceActivity host) {
        final boolean zorro = AppearanceActivity.isZorro(host);
        final String message = host.getString(exporting ? R.string.archive_export_fail : R.string.archive_import_failed);
        assertEquals(name + ": the canonical failure message", message, ((TextView) decor.findViewById(R.id.info_label)).getText().toString());
        if (zorro) {
            assertEquals(name + ": E's stop band states the outcome", host.getString(exporting ? R.string.archive_result_failed : R.string.archive_import_not_opened),
                    ((TextView) decor.findViewById(R.id.info_status_label)).getText().toString());
            assertEquals(name + ": E says nothing is retried", host.getString(R.string.archive_failed_no_retry), ((TextView) decor.findViewById(R.id.info_note)).getText().toString());
            // viewer_archive_failed: the stop status and the message are one box, the no-retry note below it
            assertTrue(name + ": the failure message is inside the status box", isInside(decor.findViewById(R.id.info_label), decor.findViewById(R.id.info_status_box)));
            assertFalse(name + ": the no-retry note is below the box, not in it", isInside(decor.findViewById(R.id.info_note), decor.findViewById(R.id.info_status_box)));
        } else {
            assertEquals(name + ": B's headline states the outcome", host.getString(exporting ? R.string.archive_result_not_saved_title : R.string.archive_import_not_opened),
                    ((TextView) decor.findViewById(R.id.info_headline)).getText().toString());
            assertEquals(name + ": B's error icon is drawn", View.VISIBLE, decor.findViewById(R.id.info_head_icon).getVisibility());
        }
        assertEquals(name + ": no progress remains", View.GONE, decor.findViewById(R.id.info_progress).getVisibility());
        final View close = decor.findViewById(R.id.info_close);
        assertTrue(name + ": Close is a whole 48dp target", close.getHeight() >= Math.round(48 * density) - 1 && close.getVisibility() == View.VISIBLE);
    }

    private static ArchiveDocument linksDocument(String scenario) throws Exception {
        if (scenario.equals("archive-links-empty")) return ArchiveDocument.read(new ByteArrayInputStream("<!doctype html><html><body><p>No links</p></body></html>".getBytes(StandardCharsets.UTF_8)), () -> false);
        if (scenario.equals("archive-links-limited")) {
            final StringBuilder html = new StringBuilder("<!doctype html><html><body>");
            for (int i = 0; i < ArchiveDocument.LINK_LIMIT + 8; i++) html.append("<a href=\"https://example.invalid/l").append(i).append("\">L").append(i).append("</a>");
            return ArchiveDocument.read(new ByteArrayInputStream(html.append("</body></html>").toString().getBytes(StandardCharsets.UTF_8)), () -> false);
        }
        if (scenario.equals("archive-links-unavailable") || scenario.equals("archive-links-failed")) {
            // The other two index states cannot be produced by a small synthetic page; the document is constructed with exactly that state (no link).
            final var state = scenario.endsWith("failed") ? ArchiveDocument.IndexState.FAILED : ArchiveDocument.IndexState.UNAVAILABLE;
            final var constructor = ArchiveDocument.class.getDeclaredConstructor(ArchiveDocument.Format.class, ArchiveDocument.Result.class, okhttp3.HttpUrl.class);
            constructor.setAccessible(true);
            return constructor.newInstance(ArchiveDocument.Format.HTML, new ArchiveDocument.Result(state, java.util.Collections.emptyList(), 0, 0, 1, 0), null);
        }
        return ArchiveDocument.read(new ByteArrayInputStream(HTML), () -> false);
    }

    /** The painted shape (alpha mask) of a button icon equals the named drawable's: the glyph is the expected one, whatever its tint. */
    private static void assertSameGlyph(String message, AppearanceActivity host, android.graphics.drawable.Drawable shown, int expectedResource) {
        assertNotNull(message + " (an icon is set)", shown);
        final android.graphics.Rect old = shown.copyBounds();
        try { assertArrayEquals(message, alphaMask(host.getDrawable(expectedResource).mutate()), alphaMask(shown)); } finally { shown.setBounds(old); }
    }

    private static boolean[] alphaMask(android.graphics.drawable.Drawable drawable) {
        final Bitmap bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, 48, 48);
        drawable.draw(new android.graphics.Canvas(bitmap));
        final boolean[] mask = new boolean[48 * 48];
        for (int y = 0; y < 48; y++) for (int x = 0; x < 48; x++) mask[y * 48 + x] = (bitmap.getPixel(x, y) >>> 24) > 64;
        return mask;
    }

    /** The real Links list: every row reachable (the list scrolls), actions pinned inside the window, the full destination in each row. */
    private static void checkLinksList(String name, View decor, float density, AppearanceActivity host, int rows) {
        final android.widget.ListView list = firstList(decor);
        assertNotNull(name + ": the Links list", list);
        assertEquals(name + ": every link is a row of the list", rows, list.getAdapter().getCount());
        assertTrue(name + ": the list window has a real height (not a collapsed host window): " + list.getHeight() + "px", list.getHeight() >= Math.round(48 * density));
        assertTrue(name + ": at least the first row is drawn in the window", list.getChildCount() >= 1);
        final int shown = list.getLastVisiblePosition() - list.getFirstVisiblePosition() + 1;
        assertTrue(name + ": the rest of the rows are one scroll away inside the list (" + shown + " of " + rows + " visible)", shown >= rows || list.canScrollVertically(1));
        final View close = decor.findViewById(android.R.id.button2) != null ? decor.findViewById(android.R.id.button2) : decor.findViewById(android.R.id.button1);
        assertNotNull(name + ": the Close action follows the list", close);
        // Cycle 8 (R3): the list scrolls in the dialog's body and Close stays pinned below it (checkPinned asserts it is outside every scroller and inside the window).
        assertTrue(name + ": Close is a whole 48dp target (" + close.getHeight() + "px)", close.getHeight() >= Math.round(48 * density) - 1 && close.getVisibility() == View.VISIBLE);
        final View first = list.getAdapter().getView(0, null, list);
        assertEquals(name + ": a Links row is the view with the platform list row's id (android.R.id.text1), the stable matcher the device tests click", android.R.id.text1, first.getId());
        final View recycled = list.getAdapter().getView(1, first, list);
        assertSame(name + ": a recycled row is rebound in place, not rebuilt", first, recycled);
        assertNotEquals(name + ": the rebound row carries its own position's content", String.valueOf(list.getAdapter().getView(0, null, list).getContentDescription()), String.valueOf(recycled.getContentDescription()));
        for (int i = 0; i < list.getAdapter().getCount(); i++) {
            final View row = list.getAdapter().getView(i, null, list);
            row.measure(View.MeasureSpec.makeMeasureSpec(list.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            assertTrue(name + ": row " + i + " is a 48dp target", row.getMeasuredHeight() >= Math.round(48 * density));
            assertTrue(name + ": row " + i + " is spoken as its canonical kind, label and destination", String.valueOf(row.getContentDescription()).contains("example.invalid") || String.valueOf(row.getContentDescription()).contains("stats.i2p"));
        }
    }

    private static int countText(View view, String exact) {
        int count = view instanceof TextView text && text.getVisibility() == View.VISIBLE && text.getText().toString().equals(exact) ? 1 : 0;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) count += countText(group.getChildAt(i), exact);
        return count;
    }

    private static boolean isInside(View view, View ancestor) {
        for (android.view.ViewParent p = view == null ? null : view.getParent(); p != null; p = p.getParent()) if (p == ancestor) return true;
        return false;
    }

    private static android.widget.ScrollView scrollerAbove(View view) {
        for (android.view.ViewParent p = view.getParent(); p != null; p = p.getParent()) if (p instanceof android.widget.ScrollView scroll) return scroll;
        return null;
    }

    private static android.widget.ListView firstList(View view) {
        if (view instanceof android.widget.ListView list) return list;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final var found = firstList(group.getChildAt(i)); if (found != null) return found; }
        return null;
    }

    /** Unavailable/empty Links states: the state's own message in a tonal box and the four existing explanations. */
    private static void checkLinksState(String name, String scenario, View decor, AppearanceActivity host) {
        final int expected = switch (scenario) {
            case "archive-links-empty" -> R.string.archive_links_empty;
            case "archive-links-limited" -> R.string.archive_links_limited;
            case "archive-links-unavailable" -> R.string.archive_links_unavailable;
            default -> R.string.archive_links_failed;
        };
        assertNotNull(name + ": the state's own message is drawn", firstText(decor, host.getString(expected)));
        assertNotNull(name + ": the explanation heading", firstText(decor, host.getString(R.string.archive_links_why)));
        for (int reason : new int[] {R.string.archive_links_limited, R.string.archive_links_unavailable, R.string.archive_links_empty, R.string.archive_links_failed}) {
            final int shown = countText(decor, host.getString(reason));
            assertEquals(name + ": \"" + host.getString(reason) + "\" appears " + (reason == expected ? "once, as the state's own message, never repeated as an explanation" : "once, as an explanation of another state"), 1, shown);
        }
        assertNotNull(name + ": Close remains", decor.findViewById(android.R.id.button2) != null || decor.findViewById(android.R.id.button1) != null ? decor : null);
    }

    /**
     * Outgoing-text exactness (host): every address view's text IS the canonical characters (no marker was ever inserted), so a selection of
     * every character reads back exactly through the paths the platform uses for Copy, Share, process-text (including pURL's own edit entry),
     * drag and accessibility: getText(), the view's selected-text read, the clipboard through the view's own copy command and the
     * accessibility node's text. A subrange selection is exact too.
     */
    private static void checkCopyExact(String name, View decor, AppearanceActivity host) {
        final java.util.List<ViewerUrlTextView> views = new java.util.ArrayList<>();
        collect(decor, views);
        final var clipboard = (android.content.ClipboardManager) host.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        for (ViewerUrlTextView view : views) {
            if (view.length() == 0 || view.getVisibility() != View.VISIBLE) continue;
            final String canonical = view.getText().toString();
            assertEquals(name + ": the view text is its own canonical value", view.canonicalText(), canonical);
            assertTrue(name + ": no break character was inserted", canonical.indexOf('\u200B') < 0 && canonical.indexOf('\u2060') < 0);
            final android.view.accessibility.AccessibilityNodeInfo node = view.createAccessibilityNodeInfo();
            assertEquals(name + ": the accessibility node text is the canonical text", canonical, String.valueOf(node.getText()));
            if (!view.isTextSelectable()) continue;
            final android.text.Spannable text = (android.text.Spannable) view.getText();
            android.text.Selection.setSelection(text, 0, text.length());
            assertTrue(name + ": the view handles its own Copy", view.onTextContextMenuItem(android.R.id.copy));
            assertEquals(name + ": the clipboard holds exactly the canonical text", canonical, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
            final int from = canonical.length() / 3, to = Math.max(from + 1, canonical.length() * 2 / 3);
            android.text.Selection.setSelection(text, from, to);
            assertEquals(name + ": a selection subset reads back exactly (process-text / drag source)", canonical.substring(from, to),
                    text.subSequence(view.getSelectionStart(), view.getSelectionEnd()).toString());
        }
    }

    private static void collect(View view, java.util.List<ViewerUrlTextView> out) {
        if (view instanceof ViewerUrlTextView url) out.add(url);
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
    }

    private static int top(View ancestor, View view) {
        int top = 0;
        for (View v = view; v != ancestor; v = (View) v.getParent()) top += v.getTop();
        return top;
    }

    /**
     * Pixel diagnosis of the outlined Cancel in the archive confirmation (cycle 1 saw a brown fill where the template shows the panel colour):
     * records the button's own state flags and the sampled colours, and fails when the fill differs from the dialog surface beside it.
     */
    private static void probeCancel(String name, View decor, Bitmap bitmap, int dx, int dy) {
        final View cancel = decor.findViewById(android.R.id.button2);
        int left = 0, top = 0;
        for (View v = cancel; v != decor; v = (View) v.getParent()) { left += v.getLeft(); top += v.getTop(); }
        // A dialog taller than the screen scrolls; its lower buttons are not in this frame (they are reached by scrolling), so there is nothing to sample.
        if (dy + top + cancel.getHeight() > bitmap.getHeight() || dx + left + 10 >= bitmap.getWidth()) {
            CANCEL_PROBE.add(name + ": Cancel lies below this frame (dialog scrolls); not sampled");
            return;
        }
        final int x = dx + left + 10, y = dy + top + cancel.getHeight() / 2;
        final int above = Math.max(0, dy + top - 4);
        final int fill = bitmap.getPixel(x, y), surface = bitmap.getPixel(x, above);
        CANCEL_PROBE.add(name + ": fill=#" + Integer.toHexString(fill) + " surfaceAbove=#" + Integer.toHexString(surface) + " focused=" + cancel.isFocused()
                + " pressed=" + cancel.isPressed() + " hovered=" + cancel.isHovered() + " selected=" + cancel.isSelected() + " activated=" + cancel.isActivated()
                + " enabled=" + cancel.isEnabled() + " state=" + java.util.Arrays.toString(cancel.getDrawableState()) + " focusOwner=" + decor.findFocus()
                + " tint=" + (cancel instanceof MaterialButton b ? b.getBackgroundTintList() : null) + " elevation=" + cancel.getElevation()
                + " ancestorElevations=" + ancestorElevations(cancel) + " background=" + cancel.getBackground());
        final int dr = Math.abs(((fill >> 16) & 255) - ((surface >> 16) & 255)), dg = Math.abs(((fill >> 8) & 255) - ((surface >> 8) & 255)), db = Math.abs((fill & 255) - (surface & 255));
        assertTrue(name + ": the outlined Cancel fill matches the dialog surface (fill #" + Integer.toHexString(fill) + ", surface #" + Integer.toHexString(surface) + ")", dr + dg + db <= 24);
    }

    private static String ancestorElevations(View view) {
        final StringBuilder out = new StringBuilder();
        float sum = 0;
        for (android.view.ViewParent p = view.getParent(); p instanceof View v; p = v.getParent()) {
            sum += v.getElevation();
            if (v.getElevation() != 0) out.append(v.getClass().getSimpleName()).append('=').append(v.getElevation()).append(' ');
        }
        return "sum=" + sum + " [" + out + "]";
    }

    private static void hideRowDecorations(View view) {
        if (view == null) return;
        if ("b_row_icon".equals(view.getTag())) { view.setVisibility(View.GONE); return; }
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) hideRowDecorations(group.getChildAt(i));
    }
    private static TextView firstText(View view, String contains) {
        if (view instanceof TextView text && view.getVisibility() == View.VISIBLE && text.getText().toString().replace("\u200B", "").replace("\u2060", "").contains(contains)) return text;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            final TextView found = firstText(group.getChildAt(i), contains);
            if (found != null) return found;
        }
        return null;
    }
}
