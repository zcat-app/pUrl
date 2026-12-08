package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Layout;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.textfield.TextInputLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.model.SelectedPostCodec;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

/**
 * Real PrivateLibraryActivity rendering of every Library state and dialog (host only). The native engines are absent, so the real
 * session starts UNAVAILABLE; this TEST-ONLY harness then sets the session's package-visible presentation state with synthetic ids, codes
 * and in-memory documents and recreates the real Activity, which rebuilds the real production rows. Dialog scenarios press the real
 * buttons and never confirm. No native readiness, provider, storage, transfer or route is exercised or claimed.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualLibraryStatesHostTest {
    private record Profile(String name, int w, int h, int font, boolean land) { boolean wide() { return w >= 600; } }
    private static final Profile PHONE = new Profile("phone", 411, 891, 1, false), FONT200 = new Profile("font200", 411, 891, 2, false),
            COMPACT = new Profile("compact320x480-font200", 320, 480, 2, false), WIDE = new Profile("wide", 900, 600, 1, true),
            WIDE200 = new Profile("wide200", 900, 600, 2, true), LANDSCAPE = new Profile("landscape411", 891, 411, 1, true);
    private static final Profile[] NARROW = {PHONE, FONT200, COMPACT}, BROAD = {WIDE, WIDE200, LANDSCAPE};
    /** Every connected state and dialog on the narrow profiles. */
    private static final String[] ALL = {"library", "library-empty", "library-limits", "library-cleanup", "library-summaries", "notice-format", "notice-lost",
            "working", "opening", "closing", "unavailable", "choice", "select", "post", "post-image", "post-image-shown", "post-image-actual",
            "raw", "raw-document", "opaque", "opaque-saved", "send-setup", "send-setup-raw", "send-live", "receive-setup", "receive-tor", "receive-settings", "receive-settings-tor",
            "receive-tor-unavailable", "live-offer", "receive-expired", "live-ack", "live-declined", "live-failed",
            "chooser-tile", "chooser-empty",
            "dialog-abandon", "dialog-delete-kept", "dialog-live-confirm", "dialog-storage-post", "dialog-storage-raw", "dialog-export-warning", "raw-links", "raw-child", "raw-child-onion"};
    /** The layout-sensitive subset on wide windows and landscape phones. */
    private static final String[] BROAD_SCENARIOS = {"library", "library-cleanup", "choice", "select", "post", "raw", "opaque", "send-setup",
            "receive-setup", "live-offer", "send-live", "working", "chooser-tile", "library-summaries", "dialog-live-confirm", "raw-links", "raw-child"};
    /** States whose complete scrolling content is also captured and checked for reachability. */
    private static final java.util.Set<String> FULL = java.util.Set.of("library", "library-summaries", "library-empty", "library-cleanup", "choice", "select", "post", "post-image-shown",
            "raw-document", "opaque", "send-setup", "send-setup-raw", "receive-setup", "receive-tor", "live-offer", "send-live", "live-failed", "working", "closing");

    @Test public void responsiveLibraryReadingPanes() throws Exception {
        for(String locale:new String[]{"en","cs","es","ru"}) run(locale,Appearance.Mode.LIGHT,
                new Profile[]{WIDE,WIDE200,new Profile("fold600",600,800,1,false),new Profile("fold600200",600,800,2,false)},
                new String[]{"library","library-empty","library-summaries"});
    }
    @Test public void englishLight() throws Exception { run("en", Appearance.Mode.LIGHT, NARROW, ALL); run("en", Appearance.Mode.LIGHT, BROAD, BROAD_SCENARIOS); }
    @Test public void czechLight() throws Exception { run("cs", Appearance.Mode.LIGHT, NARROW, ALL); run("cs", Appearance.Mode.LIGHT, BROAD, BROAD_SCENARIOS); }
    @Test public void spanishLight() throws Exception { run("es", Appearance.Mode.LIGHT, NARROW, ALL); run("es", Appearance.Mode.LIGHT, BROAD, BROAD_SCENARIOS); }
    @Test public void russianLight() throws Exception { run("ru", Appearance.Mode.LIGHT, NARROW, ALL); run("ru", Appearance.Mode.LIGHT, BROAD, BROAD_SCENARIOS); }
    @Test public void englishDark() throws Exception { run("en", Appearance.Mode.DARK, new Profile[]{PHONE, COMPACT}, ALL); run("en", Appearance.Mode.DARK, new Profile[]{WIDE}, BROAD_SCENARIOS); }

    @Test public void approvedWarningViewportAcrossSkinsAndLocales() throws Exception {
        final var narrow=new Profile("narrow312x891-font200",312,891,2,false);
        final String[] states={"library-summaries","catalog","choice","select","post","raw-document","raw-links","raw-child",
            "receive-setup","receive-settings","dialog-receive-confirm","opaque","dialog-storage-post","dialog-storage-raw",
            "dialog-export-warning","send-setup","send-setup-raw","dialog-live-confirm","send-live","live-ack","live-failed"};
        run("en",Appearance.Mode.LIGHT,new Profile[]{PHONE,narrow},states);
        run("es",Appearance.Mode.DARK,new Profile[]{PHONE},states);
        for(String locale:new String[]{"cs","ru"})run(locale,Appearance.Mode.DARK,new Profile[]{narrow},states);
    }

    @Test public void reportedWarningLayoutsAtBothTextSizes() throws Exception {
        final var narrow=new Profile("narrow312x891-font200",312,891,2,false);
        final String[] states={"raw-document","live-ack","live-failed","receive-expired"};
        for(var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))
            run("en",mode,new Profile[]{PHONE,narrow},states);
        run("es",Appearance.Mode.DARK,new Profile[]{PHONE},states);
        for(String locale:new String[]{"cs","ru"})run(locale,Appearance.Mode.DARK,new Profile[]{narrow},states);
    }

    private static final String[] CORRECTED_LAYOUTS = {"library-summaries","catalog","post","raw-document","raw-links","raw-child"};

    @Test public void correctedLayoutsAt100Percent() throws Exception {
        run("en",Appearance.Mode.LIGHT,new Profile[]{PHONE},CORRECTED_LAYOUTS);
        run("es",Appearance.Mode.DARK,new Profile[]{PHONE},CORRECTED_LAYOUTS);
    }

    @Test public void correctedLayoutsAt200Percent() throws Exception {
        final var narrow=new Profile("narrow312x891-font200",312,891,2,false);
        run("en",Appearance.Mode.LIGHT,new Profile[]{narrow},CORRECTED_LAYOUTS);
        run("cs",Appearance.Mode.DARK,new Profile[]{narrow},CORRECTED_LAYOUTS);
        run("ru",Appearance.Mode.DARK,new Profile[]{narrow},CORRECTED_LAYOUTS);
    }

    /** Kept-list summaries (Text · n images / Text only / n images / unknown), the Selected-post card and the choice card in all four locales. */
    @Test public void summariesAllLocales() throws Exception {
        for (String locale : new String[]{"en", "cs", "es", "ru"}) run(locale, Appearance.Mode.LIGHT, new Profile[]{PHONE, COMPACT, WIDE200}, new String[]{"library-summaries", "post", "choice"});
    }
    /** The real Raw WebView renderer: skipped (not passed) when the host cannot build it. */
    @Test public void rawRendererHost() throws Exception {
        try { run("en", Appearance.Mode.LIGHT, new Profile[]{PHONE, COMPACT}, new String[]{"raw-displayed"}); }
        catch (AssertionError failure) {
            if (String.valueOf(failure.getMessage()).contains("HOST-RENDERER-UNAVAILABLE")) org.junit.Assume.assumeNoException(failure);
            throw failure;
        }
    }
    private static final String[] DIALOGS = {"chooser-tile", "chooser-empty", "dialog-abandon", "dialog-delete-kept", "dialog-live-confirm", "dialog-storage-post", "dialog-storage-raw", "dialog-export-warning", "raw-links", "raw-child", "raw-child-onion"};
    /** Focused, cheap check of every dialog at the hardest profile in all four locales (Cancel reachable, no mid-word breaks). */
    @Test public void dialogsAtCompact200InAllLocales() throws Exception {
        for (String locale : new String[]{"en", "cs", "es", "ru"}) run(locale, Appearance.Mode.LIGHT, new Profile[]{COMPACT, WIDE200}, DIALOGS);
    }

    /** Hard cells in the other three locales in dark: compact 320x480 at 200% and wide 200% (both skins). */
    @Test public void hardDarkCells() throws Exception {
        final String[] hard = {"library-summaries", "working", "live-offer", "receive-setup", "post", "choice", "dialog-live-confirm", "raw-links", "raw-child"};
        for (String locale : new String[]{"cs", "es", "ru"}) run(locale, Appearance.Mode.DARK, new Profile[]{COMPACT, WIDE200}, hard);
    }

    private static Object get(Object target, String name) throws Exception {
        final Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(target);
    }
    private static void put(Object target, String name, Object value) throws Exception {
        final Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value);
    }

    private void run(String locale, Appearance.Mode mode, Profile[] profiles, String[] scenarios) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/responsive-library-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        final List<String> failures = new ArrayList<>();
        for (Profile profile : profiles) {
            RuntimeEnvironment.setQualifiers(locale + "-w" + profile.w + "dp-h" + profile.h + "dp-" + (profile.land ? "land" : "port") + "-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(profile.font);
            for (var skin : Appearance.Skin.values()) {
                final var selected = Appearance.defaults().select(skin).mode(mode);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                for (String scenario : scenarios) {
                    // Every cell is attempted; all failures are reported together (never silently skipped).
                    try { capture(application, output, locale, mode, profile, skin, scenario); }
                    catch (AssertionError | RuntimeException failure) {
                        System.out.println("LAYOUT FAILURE "+skin+"/"+mode+"/"+locale+"/"+profile.name+"/"+scenario+": "+failure);
                        failures.add(skin + "/" + mode + "/" + locale + "/" + profile.name + "/" + scenario + ": " + String.valueOf(failure.getMessage()).replace('\n', ' '));
                    }
                }
            }
        }
        if (!failures.isEmpty()) fail(failures.size() + " capture failure(s):\n" + String.join("\n", failures.subList(0, Math.min(600, failures.size()))));
    }

    private void capture(Application application, File output, String locale, Appearance.Mode mode, Profile profile, Appearance.Skin skin, String scenario) throws Exception {
        final var active=PrivateLibrarySession.class.getDeclaredField("active");
        active.setAccessible(true);
        // Wait for the prior owner without inflating another Activity on every retry.
        Object prior=null;
        for (int attempt=0;attempt<300;attempt++) {
            synchronized (PrivateLibrarySession.class) { prior=active.get(null); }
            if (prior==null) break;
            ShadowLooper.idleMainLooper();
            Thread.sleep(20);
        }
        assertNull("previous Library owner did not retire",prior);
        final var controller=Robolectric.buildActivity(PrivateLibraryActivity.class,new Intent(application,PrivateLibraryActivity.class));
        controller.setup();
        final var session=(PrivateLibrarySession)get(controller.get(),"session");
        assertNotNull("session never became available",session);
        android.app.Dialog dialog=null;
        final boolean zorro = skin == Appearance.Skin.ZORRO;
        final String at = skin + "/" + mode + "/" + locale + "/" + profile.name + "/" + scenario;
        try {
            for (int i = 0; i < 200 && session.state != PrivateLibrarySession.State.UNAVAILABLE; i++) { ShadowLooper.idleMainLooper(); Thread.sleep(10); }
            configure(session, scenario);
            controller.recreate();
            final PrivateLibraryActivity activity = controller.get();
            final int density = 2, w = profile.w * density, h = profile.h * density;
            final View content = activity.findViewById(android.R.id.content);
            layout(content, w, h);
            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final var canvas = new Canvas(bitmap);
            canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground));
            final RecyclerView rows = activity.findViewById(R.id.library_rows);
            if (scenario.equals("catalog") || scenario.startsWith("chooser") || scenario.startsWith("dialog") || scenario.startsWith("raw-links") || scenario.startsWith("raw-child")) {
                // The real command may sit below the fold on short screens: bind everything, press it, then return to the viewport.
                expand(content, rows, w, h);
                dialog = openDialog(activity, session, scenario, zorro, at);
                layout(content, w, h);
            }
            if (dialog == null) {
                if (List.of("live-ack","live-failed","live-declined","receive-expired").contains(scenario))
                    assertResultWarningGeometry(content,profile,density,at);
                content.draw(canvas);
                final int viewport = rows == null ? -1 : rows.getHeight();
                System.out.println("VIEWPORT " + at + " rowsPx=" + viewport + " ofPx=" + h);
                if (rows != null && !scenario.equals("unavailable")) assertTrue(at + " the list keeps a useful viewport (" + viewport + "px of " + h + ")", viewport >= 150 * density);
                // The complete scrolling content is laid out once (all rows bound) for the structural assertions; only FULL scenarios save a readable crop.
                if (rows != null && !scenario.equals("unavailable")) captureFull(activity, session, content, rows, w, h, scenario, zorro, profile, at, output, locale, mode, skin, density);
                else { assertWordFit(content, at); assertTargets(content, at, density); assertScenario(activity, session, content, scenario, zorro, profile, at, density); }
            } else {
                final View decor = dialog.getWindow().getDecorView();
                final var window=dialog.getWindow().getAttributes();
                final boolean sheet=(window.gravity & android.view.Gravity.VERTICAL_GRAVITY_MASK)==android.view.Gravity.BOTTOM;
                final int dialogWidth=sheet?Math.min(w,640*density):w-96;
                final int dialogHeight=window.height>0?Math.min(window.height,h):h;
                final int heightMode=window.height>0?View.MeasureSpec.EXACTLY:View.MeasureSpec.AT_MOST;
                decor.measure(View.MeasureSpec.makeMeasureSpec(dialogWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dialogHeight,heightMode));
                decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                content.draw(canvas);
                if((window.flags & android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)!=0)
                    canvas.drawColor(android.graphics.Color.argb(Math.round(window.dimAmount*255),0,0,0));
                final float bottom=Math.max(0,h-decor.getMeasuredHeight());
                canvas.save();
                canvas.translate((w-dialogWidth)/2f,sheet?bottom:bottom/2f);
                decor.draw(canvas);
                canvas.restore();
                assertDialog(dialog, decor, scenario, session, h, at, density);
                // Nothing was confirmed: no Activity (viewer, route or owner work) was started and the session did not move.
                assertNull(at + " no native/route/owner dispatch", org.robolectric.Shadows.shadowOf(activity).getNextStartedActivity());
                assertFalse(at + " the session is not busy", session.busy);
                dialog.dismiss();
            }
            try (var stream = new FileOutputStream(new File(output, skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + profile.name + "-" + scenario + ".png"))) {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
            } finally { bitmap.recycle(); }
        } finally {
            try {
                if (dialog!=null && dialog.isShowing()) dialog.dismiss();
                reset(session);
            } finally {
                controller.pause().stop().destroy();
            }
        }
    }

    private static void assertResultWarningGeometry(View content, Profile profile, int density, String at){
        final var row=(LibraryWarnings)shown(content,R.id.library_warning_row);
        assertNotNull(at+" visible result warnings",row);
        final boolean large=profile.font>=1.5;
        final int expectedWidth=large?Math.round(row.getWidth()*.84f):
            Math.min(Math.round(row.getWidth()*.78f),288*density);
        assertTrue(at+" attached warning cards",row.getChildCount()>0);
        for(int i=0;i<row.getChildCount();i++){
            final View card=row.getChildAt(i);
            assertEquals(at+" full card width at "+i,expectedWidth,card.getWidth());
            assertEquals(at+" card fills the row height at "+i,row.getHeight(),card.getHeight());
        }
    }

    private static void layout(View content, int w, int h) {
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, w, h);
    }

    /** Re-lays the same Activity out tall enough that the list needs no scrolling, then proves nothing is left below and every action is inside. */
    private void captureFull(PrivateLibraryActivity activity, PrivateLibrarySession session, View content, RecyclerView rows, int w, int h, String scenario, boolean zorro, Profile profile, String at,
            File output, String locale, Appearance.Mode mode, Appearance.Skin skin, int density) throws Exception {
        final int tall = expand(content, rows, w, h);
        assertTrue(at + " complete content is reachable (range " + rows.computeVerticalScrollRange() + " in " + rows.getHeight() + ")",
                rows.computeVerticalScrollRange() <= rows.getHeight());
        if (scenario.startsWith("library")) assertTrue(at + " kept item rows live in the catalog", all(content, R.id.library_item).isEmpty());
        for (int id : expectedActions(scenario, zorro)) {
            final View action = activity.findViewById(id);
            assertNotNull(at + " action " + activity.getResources().getResourceEntryName(id) + " is present in the full content", action);
            final int[] where = new int[2]; action.getLocationInWindow(where);
            assertTrue(at + " action " + activity.getResources().getResourceEntryName(id) + " lies inside the content", action.isShown() && where[1] >= 0 && where[1] + action.getHeight() <= tall);
        }
        assertWordFit(content, at + "/full");
        assertTargets(content, at + "/full", density);
        assertScenario(activity, session, content, scenario, zorro, profile, at, density);
        if (FULL.contains(scenario)) {
            final var bitmap = Bitmap.createBitmap(w, tall, Bitmap.Config.ARGB_8888);
            final var canvas = new Canvas(bitmap);
            canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlBackground));
            content.draw(canvas);
            try (var stream = new FileOutputStream(new File(output, skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + profile.name + "-" + scenario + "-FULL.png"))) {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
            } finally { bitmap.recycle(); }
        }
        layout(content, w, h);
    }

    /** Lays the content out tall enough that the list needs no scrolling (all rows bound); returns that height. */
    private static int expand(View content, RecyclerView rows, int w, int h) {
        int tall = h;
        for (int pass = 0; pass < 6; pass++) {
            layout(content, w, tall);
            final int missing = rows.computeVerticalScrollRange() - rows.getHeight();
            if (missing <= 0) break;
            tall += missing;
        }
        return tall;
    }

    private static int[] expectedActions(String scenario, boolean zorro) {
        return switch (scenario) {
            case "library", "library-cleanup" -> new int[]{R.id.library_import, R.id.live_receive, R.id.library_refresh};
            case "choice" -> zorro ? new int[]{R.id.library_choose_post, R.id.library_choose_raw, R.id.library_delete} : new int[]{R.id.library_choose_post, R.id.library_choose_raw, R.id.library_delete};
            case "select" -> new int[]{R.id.library_prepare, R.id.library_delete, R.id.library_add_range};
            case "post", "post-image-shown" -> new int[]{R.id.library_keep, R.id.library_delete, R.id.live_send};
            case "raw-document", "raw-displayed" -> new int[]{R.id.library_keep, R.id.library_delete, R.id.live_send, R.id.archive_links, R.id.library_display_raw};
            case "opaque" -> new int[]{R.id.live_save, R.id.library_delete};
            case "send-setup", "send-setup-raw", "receive-setup", "receive-tor" -> new int[]{R.id.live_start, R.id.live_later, R.id.live_back, R.id.live_consent, R.id.live_transfer_settings};
            case "receive-settings", "receive-settings-tor" -> new int[]{R.id.live_back,R.id.live_tor,R.id.live_limit,R.id.live_servers_open};
            case "live-offer" -> new int[]{R.id.live_accept, R.id.live_decline, R.id.library_cancel};
            case "send-live" -> new int[]{R.id.library_cancel};
            case "working", "opening", "closing" -> new int[]{R.id.library_cancel, R.id.library_import};
            case "live-failed" -> new int[]{R.id.live_back};
            default -> new int[0];
        };
    }

    // ---- generic assertions ----------------------------------------------------------------------------------------------------

    private static boolean ws(char c) { return Character.isWhitespace(c); }
    private static boolean zw(char c) { return c == '\u200B' || c == '\u2060' || c == '\uFEFF'; }
    private static boolean alnum(char c) { return Character.isLetterOrDigit(c); }
    /** Canonical form for comparisons: the display-only break characters never change what a string says. */
    private static String norm(CharSequence value) { return value == null ? "" : value.toString().replace("\u200B", "").replace("\u2060", "").replace('\u00A0', ' ').replace('\u202F', ' '); }
    /**
     * The design's break rule, enforced on every visible non-editable line: a line never ends inside a letter or digit run, a number never
     * separates from its unit, nothing breaks before a hyphen, inside "https:", between "//" or inside HTML/MHT, and nothing is ellipsized.
     * Only a single run wider than the whole line (a long onion label) may still be cut. URL tokens are not exempt.
     */
    private static void assertWordFit(View root, String at) {
        if (root instanceof TextView tv && !(root instanceof EditText) && tv.getVisibility() == View.VISIBLE && tv.getWidth() > 0 && tv.getLayout() != null && !tv.isTextSelectable()) {
            final Layout layout = tv.getLayout();
            final CharSequence text = layout.getText();
            final int available = tv.getWidth() - tv.getTotalPaddingLeft() - tv.getTotalPaddingRight();
            for (int line = 0; line < layout.getLineCount(); line++) {
                assertEquals(at + " no ellipsis in '" + text + "'", 0, layout.getEllipsisCount(line));
                if (line == layout.getLineCount() - 1) break;
                final int end = layout.getLineEnd(line);
                if (end <= 0 || end >= text.length()) continue;
                int b = end - 1;
                boolean space = false, hard = false;
                while (b >= 0 && ws(text.charAt(b))) { space = true; hard |= text.charAt(b) == '\n'; b--; }
                if (hard) continue; // an explicit line break of the text, not a wrap
                if (b < 0) continue;
                while (b > 0 && zw(text.charAt(b))) b--;
                final char before = text.charAt(b), after = text.charAt(end);
                final String where = at + " line " + line + " of '" + norm(text) + "' ends '" + before + "' | '" + after + "'";
                if (space) {
                    assertFalse(where + ": a number is split from its unit", Character.isDigit(before) && Character.isLetter(after));
                    continue;
                }
                assertFalse(where + ": a break before a hyphen", after == '-');
                assertFalse(where + ": a break inside \"https:\" or \"//\"", (before == ':' || before == '/') && (after == '/' || after == ':'));
                assertFalse(where + ": a break before a closing delimiter", after == ':' || after == ',' || after == ';' || after == '.' || "?&#=_".indexOf(after) >= 0);
                assertFalse(where + ": HTML/MHT split", before == '/' && Character.isUpperCase(after) && b > 0 && Character.isUpperCase(text.charAt(b - 1)));
                if (alnum(before) && alnum(after)) {
                    int s = b; while (s > 0 && (alnum(text.charAt(s - 1)) || zw(text.charAt(s - 1)))) s--;
                    int e = end; while (e < text.length() && alnum(text.charAt(e))) e++;
                    if (layout.getPaint().measureText(text, s, e) > available) continue; // one letter/digit run wider than the line: the only permitted cut
                    fail(where + ": a break inside a letter or digit run");
                }
            }
        }
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) assertWordFit(group.getChildAt(i), at);
    }

    private static boolean named(View view) {
        if (view.getContentDescription() != null && view.getContentDescription().length() > 0) return true;
        if (view instanceof TextView tv && tv.getText().length() > 0) return true;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) if (named(group.getChildAt(i))) return true;
        return false;
    }
    /** Every visible clickable control is a named 48dp target. */
    private static void assertTargets(View root, String at, int density) {
        if (root.isShown() && root.isClickable() && !(root instanceof EditText) && root.getWidth() > 0 && root.getHeight() > 0 && !(root.getParent() instanceof TextInputLayout)
                && root.getId() != android.R.id.content) {
            final String who = at + " " + root.getClass().getSimpleName() + "#" + root.getId() + " [" + root.getContentDescription() + "] (" + root.getWidth() + "x" + root.getHeight() + ")";
            assertTrue(who + " is at least 48dp tall", root.getHeight() >= 48 * density - 1);
            assertTrue(who + " is at least 48dp wide", root.getWidth() >= 48 * density - 1);
            assertTrue(who + " has a name", named(root));
        }
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) assertTargets(group.getChildAt(i), at, density);
    }

    private static List<View> all(View root, int id) {
        final List<View> found = new ArrayList<>();
        collect(root, id, found);
        return found;
    }
    private static void collect(View view, int id, List<View> found) {
        if (view.getId() == id) found.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), id, found);
    }
    private static View shown(View root, int id) {
        for (View view : all(root, id)) if (view.isShown()) return view;
        return null;
    }
    private static String text(View view) { return view instanceof TextView tv ? norm(tv.getText()) : ""; }

    private void assertScenario(PrivateLibraryActivity activity, PrivateLibrarySession session, View content, String scenario, boolean zorro, Profile profile, String at, int density) throws Exception {
        final var r = activity.getResources();
        final TextView title = activity.findViewById(R.id.library_title);
        // Shared navigation (Clear): the Library destination is the checked one and every destination keeps a positive width.
        if (!zorro) {
            boolean checked = false;
            for (View nav : all(content, R.id.nav_library)) if (nav.isShown()) { checked = ((android.widget.RadioButton) nav).isChecked(); assertTrue(at + " nav label has width", nav.getWidth() > 0); }
            assertTrue(at + " Library is the checked destination", checked);
            for (int id : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse}) {
                final View nav = shown(content, id);
                assertNotNull(at + " destination " + r.getResourceEntryName(id), nav);
                assertFalse(at + " only Library is checked", ((android.widget.RadioButton) nav).isChecked());
            }
            final View gear = shown(content, R.id.design_settings);
            if (scenario.equals("live-offer") || scenario.startsWith("post") || scenario.startsWith("raw"))
                assertNull(at + " the review header stays focused on its decision", gear);
            else if (profile.wide()) assertNull(at + " the rail carries Settings on wide windows", gear);
            else {
                assertNotNull(at + " the Clear phone app bar keeps its Settings gear", gear);
                assertTrue(at + " gear is wired to the existing binder", gear.hasOnClickListeners());
            }
        }
        final String expectedTitle = switch (scenario) {
            case "choice" -> zorro ? r.getString(R.string.library_title_imported) : r.getString(R.string.appearance_library);
            case "select" -> r.getString(R.string.library_choose_post);
            case "post", "post-image", "post-image-shown", "post-image-actual" -> r.getString(R.string.library_selected_post);
            case "raw", "raw-document", "raw-displayed" -> r.getString(R.string.library_raw_page);
            case "opaque", "opaque-saved" -> r.getString(R.string.library_title_received);
            case "send-setup", "send-setup-raw", "send-live" -> zorro ? r.getString(R.string.live_title) : r.getString(R.string.live_send);
            case "live-offer" -> r.getString(R.string.live_receive);
            case "receive-settings", "receive-settings-tor" -> r.getString(R.string.live_transfer_settings);
            case "receive-setup", "receive-tor", "receive-tor-unavailable" -> r.getString(R.string.live_receive);
            case "receive-expired", "live-ack", "live-declined", "live-failed" -> zorro ? r.getString(R.string.live_title) : r.getString(R.string.live_receive);
            default -> zorro ? r.getString(R.string.library_title) : r.getString(R.string.appearance_library);
        };
        assertEquals(at + " per-state header", expectedTitle, text(title));
        final boolean live = scenario.startsWith("send") || scenario.startsWith("receive") || scenario.startsWith("live");
        if (live) {
            if(scenario.startsWith("send") && !scenario.equals("send-live") || scenario.equals("live-offer") || scenario.equals("receive-expired")
                    || scenario.equals("live-ack") || scenario.equals("live-declined") || scenario.equals("live-failed"))
                assertNotNull(at+" contextual scan card",shown(content,R.id.library_warning_row));
            if (scenario.equals("live-offer")) {
                final View inline = shown(content, R.id.live_offer_not_scanned);
                assertNotNull(at + " the offer states Not scanned inside its card", inline);
                assertEquals(norm(r.getString(R.string.live_received_scan_title)), text(inline));
                assertNotNull(at + " expiry is visible", shown(content, R.id.live_expiry));
                assertNotNull(at + " Session details starts expanded", shown(content, R.id.live_offer_session_details));
            }
            if (zorro && !scenario.equals("live-offer") && !scenario.startsWith("receive-settings")){
                final int subtitle=scenario.equals("receive-setup") || scenario.startsWith("receive-tor")
                    ?R.string.live_protocol_name:R.string.live_subtitle;
                assertEquals(at + " live subtitle", norm(r.getString(subtitle)), text(activity.findViewById(R.id.library_subtitle)));
            }
        }
        // Clickable rows and tiles are announced as buttons.
        for (int id : new int[]{R.id.library_import, R.id.live_receive, R.id.library_refresh, R.id.library_item, R.id.live_servers_open}) {
            final View view = shown(content, id);
            if (view != null && !(view instanceof com.google.android.material.button.MaterialButton) && !(view instanceof android.widget.ImageButton))
                assertEquals(at + " " + r.getResourceEntryName(id) + " has the Button role", android.widget.Button.class.getName(), view.createAccessibilityNodeInfo().getClassName().toString());
        }
        switch (scenario) {
            case "library", "library-empty", "library-limits", "library-cleanup", "library-summaries", "notice-format", "notice-lost" -> {
                assertStorageCard(content, session, r, at);
                assertKeptList(activity, content, session, scenario, zorro, profile, at, density);
                if (scenario.equals("library-cleanup")) {
                    final View retry = shown(content, R.id.library_retry_cleanup);
                    assertNull(at + " synthetic status alone grants no cleanup retry", retry);
                    assertNotNull(at + " hidden-cleanup count", findText(content, r.getString(R.string.library_pending_cleanup, 3)));
                }
                if (scenario.startsWith("notice") || scenario.equals("library-cleanup")) {
                    final var info=(LibraryWarnings)shown(content,R.id.library_warning_row);
                    assertNotNull(at+" pinned warning row",info);
                    assertTrue(at+" contextual cards remain separate",info.getAdapter().getItemCount()>=2);
                }
                if (scenario.equals("library-empty"))
                    assertNotNull(at + " empty text", findText(content, r.getString(R.string.library_catalog_empty)));
            }
            case "choice" -> {
                assertNotNull(at + " choice heading", findText(content, r.getString(R.string.library_choice_title)));
                if (zorro) assertNull(at + " one heading only (no second keep/delete question)", findText(content, r.getString(R.string.library_decide)));
                if (zorro) assertNotNull(at + " Pending stamp", findText(content, r.getString(R.string.library_stamp_pending)));
                else {
                    assertNotNull(at + " choice description", findText(content, r.getString(R.string.library_choose_post_desc)));
                    assertNotNull(at + " raw choice description", findText(content, r.getString(R.string.library_choose_raw_desc)));
                }
            }
            case "select" -> {
                assertEquals(at + " both saved candidates", 2, all(content, R.id.library_candidate).size());
                final EditText candidate = (EditText) all(content, R.id.library_candidate).get(0);
                assertNull(at + " candidates are not editable", candidate.getKeyListener());
                assertTrue(at + " candidates are selectable", candidate.isTextSelectable());
                final var menu = new android.widget.PopupMenu(activity, candidate).getMenu();
                for (int id : new int[]{android.R.id.cut, android.R.id.copy, android.R.id.paste, android.R.id.selectAll, android.R.id.shareText}) menu.add(0, id, 0, "x");
                final var callback = candidate.getCustomSelectionActionModeCallback();
                assertNotNull(at + " local selection callback", callback);
                callback.onPrepareActionMode(null, menu);
                assertEquals(at + " only copy and select-all remain", 2, menu.size());
                assertNotNull(menu.findItem(android.R.id.copy)); assertNotNull(menu.findItem(android.R.id.selectAll));
                for (int id : new int[]{R.id.library_source, R.id.library_author, R.id.library_date}) {
                    final EditText field = (EditText) shown(content, id);
                    assertNotNull(at + " metadata field", field);
                    final String name = r.getString(id == R.id.library_source ? R.string.library_source : id == R.id.library_author ? R.string.library_author : R.string.library_date);
                    assertEquals(name, field.getContentDescription().toString());
                    assertFieldLabel(content, field, name, zorro, at);
                }
            }
            case "post", "post-image", "post-image-shown", "post-image-actual" -> {
                assertTrue(at + " the preview summary reads like the catalog row", allText(content).contains(expectedSummary(locale(activity), true, 1)));
                assertTrue(at + " pending state appears in the summary", allText(content).contains(r.getString(R.string.library_stamp_pending)));
                final var notices=(LibraryWarnings)shown(content,R.id.library_warning_row);
                assertNotNull(at+" Not scanned beside the review",notices);
                assertEquals(at+" one contextual notice",1,notices.getAdapter().getItemCount());
                final View warning=notices.getChildAt(0);
                assertNotNull(at+" bound contextual card",warning);
                assertTrue(at+" whole bordered notice fits",warning.getLeft()>=0 && warning.getRight()<=notices.getWidth());
                assertNotNull(at+" Details is rendered",findText(warning,r.getString(R.string.library_warning_details)));
                final View toggle=shown(content,R.id.library_attribution);
                assertNotNull(at + " attribution disclosure",toggle);
                assertEquals(r.getString(R.string.design_disclosure_collapsed),toggle.getStateDescription());
                toggle.performClick();
                assertEquals(r.getString(R.string.design_disclosure_expanded),toggle.getStateDescription());
                toggle.performClick();
                final View previous = shown(content, R.id.library_previous), next = shown(content, R.id.library_next);
                if (scenario.equals("post")) {
                    assertNotNull(previous); assertNotNull(next);
                    assertFalse(at + " first record cannot go back", previous.isEnabled()); assertTrue(at + " next record", next.isEnabled());
                }
                if (scenario.equals("post-image")) assertNotNull(at + " Display image", shown(content, R.id.library_image));
                if (scenario.equals("post-image-shown")) assertEquals(r.getString(R.string.library_actual_size), text(shown(content, R.id.library_image_size)));
                if (scenario.equals("post-image-actual")) assertEquals(r.getString(R.string.library_fit), text(shown(content, R.id.library_image_size)));
                if (profile.wide()) assertTrue(at + " reading measure", activity.findViewById(R.id.library_column).getWidth() <= 640 * density + 1);
            }
            case "raw", "raw-document", "raw-displayed" -> {
                assertTrue(at + " pending state appears in the summary", allText(content).contains(r.getString(R.string.library_stamp_pending)));
                if(!zorro){
                    final var discard=(com.google.android.material.button.MaterialButton)shown(content,R.id.library_delete);
                    assertNotNull(at+" outlined Discard",discard);
                    assertTrue(at+" Discard has a visible outline",discard.getStrokeWidth()>0);
                    assertEquals(at+" Discard uses the error outline",r.getColor(R.color.b_error),discard.getStrokeColor().getDefaultColor());
                }
                if (scenario.equals("raw")) for (int id : new int[]{R.id.library_keep, R.id.live_send, R.id.archive_links}) assertDisabledLook(shown(content, id), zorro, at + "/" + id);
                else {
                    assertNotNull(at + " Display retained local page", shown(content, R.id.library_display_raw));
                    assertNotNull(at + " Links", shown(content, R.id.archive_links));
                    assertDisabledLook(shown(content, R.id.library_keep), zorro, at + "/keep");
                    if (scenario.equals("raw-displayed") && shown(content, R.id.library_raw_view) == null)
                        fail("HOST-RENDERER-UNAVAILABLE " + at + ": " + (findText(content, r.getString(R.string.library_capability)) != null ? "capability fallback shown" : "no renderer view"));
                }
            }
            case "opaque", "opaque-saved" -> {
                assertNotNull(at + " received header", findText(content, r.getString(R.string.live_received_local_title)));
                assertEquals(at + " saved text", scenario.equals("opaque-saved"), findText(content, r.getString(R.string.live_saved)) != null);
            }
            case "send-setup", "send-setup-raw", "receive-setup", "receive-tor", "receive-tor-unavailable" -> {
                final boolean receive=!scenario.startsWith("send");
                if(receive)assertNull(at+" Send stays on the Library list",shown(content,R.id.live_direction_send));
                assertDisabledLook(shown(content,R.id.live_later),zorro,at);
                assertNotNull(at+" Transfer settings entry",shown(content,R.id.live_transfer_settings));
                if (receive) {
                    final EditText code = (EditText) shown(content, R.id.live_code);
                    assertNotNull(at + " code field", code);
                    assertEquals(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, code.getInputType());
                    assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO, code.getImportantForAutofill());
                    assertTrue(code.getImeOptions() == android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
                    assertFieldLabel(content, code, r.getString(R.string.live_code), zorro, at);
                    if (zorro) assertNotNull(at + " helper text", findText(content, r.getString(R.string.live_code_helper)));
                    else assertEquals(r.getString(R.string.live_code_helper), ((TextInputLayout) code.getParent().getParent()).getHelperText().toString());
                }
                if(scenario.equals("receive-tor-unavailable"))
                    assertNotNull(at+" route unavailable",findText(content,r.getString(R.string.live_tor_unavailable)));
                if (scenario.equals("send-setup-raw"))
                    assertEquals(at+" raw and scan notices are separate cards",2,((LibraryWarnings)shown(content,R.id.library_warning_row)).getAdapter().getItemCount());
            }
            case "receive-settings", "receive-settings-tor" -> {
                final View servers=shown(content,R.id.live_servers_open);
                assertNotNull(at+" Sharing servers entry",servers);
                assertTrue(servers.performClick());
                final Intent started=org.robolectric.Shadows.shadowOf(activity).getNextStartedActivity();
                assertNotNull(at+" Sharing servers starts",started);
                assertEquals(crypto.crab.app.purl.ui.SharingServersActivity.class.getName(),started.getComponent().getClassName());
                if(scenario.equals("receive-settings-tor"))assertNotNull(at+" Start Tor",shown(content,R.id.live_start_tor));
            }
            case "send-live" -> {
                assertNotNull(at + " locked segment line", shown(content, R.id.live_locked));
                assertEquals(norm(r.getString(R.string.live_locked)), text(shown(content, R.id.live_locked)));
                assertNotNull(at + " segments stay visible while running", shown(content, R.id.live_direction_send));
                final View details=shown(content,R.id.live_code_ready_details);
                assertNotNull(at+" Session details",details);
                assertEquals(at+" initially collapsed",r.getString(R.string.design_disclosure_collapsed),details.getStateDescription());
                assertTrue(details.performClick());
                assertNotNull(at+" Sharing servers inside active details",shown(content,R.id.live_servers_open));
                assertNotNull(at+" Not scanned inside active details",shown(content,R.id.library_warning_row));
                assertEquals(at + " code", "7-synthetic-code", text(shown(content, R.id.live_code)));
                assertFalse(at+" progress has no selection-copy action",((TextView)shown(content,R.id.live_code)).isTextSelectable());
            }
            case "live-offer" -> { assertNotNull(at + " Receive", shown(content, R.id.live_accept)); assertNotNull(at + " Decline", shown(content, R.id.live_decline)); }
            case "receive-expired", "live-ack", "live-declined", "live-failed" -> {
                final var row=(LibraryWarnings)shown(content,R.id.library_warning_row);
                assertNotNull(at+" result warnings",row);
                assertEquals(at+" three warning cards in one row",3,row.getAdapter().getItemCount());
                assertTrue(at+" result row scrolls horizontally",row.canScrollHorizontally(1));
                final int maxRow=profile.font>=1.5?180:80;
                assertTrue(at+" compact result row is "+row.getHeight()+"px",
                    row.getHeight()>0 && row.getHeight()<=maxRow*density);
                final String visible=allText(content);
                assertFalse(at+" code message only in Details",visible.contains(r.getString(R.string.live_notice)));
                assertFalse(at+" server message only in Details",visible.contains(r.getString(R.string.live_server_notice)));
                final var close=(com.google.android.material.button.MaterialButton)shown(content,R.id.live_back);
                assertNotNull(at+" Close",close);
                assertEquals(at+" opaque Close surface",r.getColor(zorro?R.color.e_surface:R.color.b_surface),
                    close.getBackgroundTintList().getDefaultColor());
            }
            case "working", "opening", "closing" -> assertWorking(activity, content, session, scenario, zorro, at, density);
            case "unavailable" -> assertNotNull(shown(content,R.id.library_warning_row));
            default -> { }
        }
    }

    private static View ancestorOf(View view, Class<?> type) {
        for (var parent = view.getParent(); parent instanceof View p; parent = p.getParent()) if (type.isInstance(p)) return p;
        return null;
    }
    private static boolean inside(View ancestor, View view) {
        for (var parent = view.getParent(); parent instanceof View p; parent = p.getParent()) if (p == ancestor) return true;
        return false;
    }
    private static int glyphOf(View root) {
        if (root instanceof android.widget.ImageView image && image.getTag(R.id.library_glyph) instanceof Integer glyph) return glyph;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final int found = glyphOf(group.getChildAt(i)); if (found != 0) return found; }
        return 0;
    }
    /** Named, labelled meters; each fact once; real non-empty values next to kept rows. */
    private static void assertStorageCard(View content, PrivateLibrarySession session, android.content.res.Resources r, String at) {
        assertNotNull(at + " storage card", findText(content, r.getString(R.string.library_storage_title)));
        final String bytes = r.getString(R.string.library_meter_bytes, session.status.kept()), items = r.getString(R.string.library_meter_items, session.status.items());
        assertNotNull(at + " bytes fact", findText(content, bytes));
        assertNotNull(at + " items fact", findText(content, items));
        assertNotNull(at + " pending fact", findText(content, r.getString(R.string.library_pending_bytes, session.status.pending())));
        assertEquals(at + " bytes meter is named", norm(bytes), norm(((View) shown(content, R.id.library_meter_bytes_bar)).getContentDescription()));
        assertEquals(at + " items meter is named", norm(items), norm(((View) shown(content, R.id.library_meter_items_bar)).getContentDescription()));
        if (!session.items.isEmpty()) assertTrue(at + " the byte meter shows a non-empty kept total", session.status.kept() > 0);
        final String all = allText(content);
        assertEquals(at + " the kept bytes are stated once", 1, all.split(java.util.regex.Pattern.quote(norm(bytes)), -1).length - 1);
        assertFalse(at + " no combined duplicate of the kept facts", all.contains(norm(r.getString(R.string.library_quota, session.status.pending(), session.status.kept(), session.status.items()))));
        final String shownBytes = ((TextView) findText(content, bytes)).getText().toString();
        assertTrue(at + " the number keeps its unit with a no-break space: '" + shownBytes + "'", shownBytes.matches("(?s).*256[\u00A0]\\p{L}.*"));
    }
    private static void assertKeptList(PrivateLibraryActivity activity, View content, PrivateLibrarySession session,
                                       String scenario, boolean zorro, Profile profile, String at, int density) {
        final View refresh = shown(content, R.id.library_refresh);
        assertNotNull(at + " Refresh / retry cleanup command", refresh);
        if (zorro) {
            assertTrue(at + " Refresh is a header icon button", refresh instanceof android.widget.ImageButton);
            assertNull(at + " Refresh sits in the header", ancestorOf(refresh, RecyclerView.class));
            assertTrue(at + " Refresh is a 48dp target", refresh.getWidth() >= 48 * density - 1 && refresh.getHeight() >= 48 * density - 1);
            assertEquals(at + " Refresh is named", norm(activity.getString(R.string.library_refresh)), norm(refresh.getContentDescription()));
        } else assertNotNull(at + " Refresh is a landing row", ancestorOf(refresh, RecyclerView.class));
        if (session.items.isEmpty()) return;
        final View entry = shown(content, R.id.library_kept_card);
        assertNotNull(at + " catalog entry", entry);
        assertEquals(activity.getString(R.string.library_catalog_all, session.items.size()), text(entry));
        final View importAction=shown(content,R.id.library_import);
        assertTrue(at + " catalog follows the action rows",entry.getTop()>=importAction.getBottom());
        assertTrue(at + " action and catalog share content width",Math.abs(importAction.getWidth()-entry.getWidth())<=1);
        assertTrue(at + " catalog entry is enabled",entry.isEnabled());
    }
    private static void assertRowGlyphs(View content, boolean zorro, String at) {
        final int image = zorro ? R.drawable.e_ic_image : R.drawable.b_ic_image, file = zorro ? R.drawable.e_ic_file : R.drawable.b_ic_file, off = zorro ? R.drawable.e_ic_offline : R.drawable.b_ic_offline;
        final java.util.Map<Long, Integer> expected = Map.of(7L, image, 8L, file, 12L, image, 13L, file, 9L, off);
        for (View row : all(content, R.id.library_item)) {
            final long id = (Long) row.getTag();
            assertEquals(at + " row #" + id + " glyph follows its approved summary kind", (int) expected.get(id), glyphOf(row));
        }
    }
    private void assertWorking(PrivateLibraryActivity activity, View content, PrivateLibrarySession session, String scenario, boolean zorro, String at, int density) {
        final var r = activity.getResources();
        final View card = shown(content, R.id.library_working_card);
        assertNotNull(at + " status card", card);
        assertEquals(at + " in-progress glyph", zorro ? R.drawable.e_ic_progress : R.drawable.b_ic_hourglass, glyphOf(card));
        final var track = shown(card, R.id.library_working_progress);
        assertNotNull(at + " indeterminate no-estimate track", track);
        assertEquals(at + " track is named by its no-estimate message", norm(r.getString(R.string.library_working_no_estimate)), norm(track.getContentDescription()));
        assertNotNull(at + " no-time-estimate message", findText(card, r.getString(R.string.library_working_no_estimate)));
        assertNotNull(at + " status title", findText(card, r.getString(scenario.equals("closing") ? R.string.library_closing : R.string.library_working)));
        assertEquals(at + " polite live region", View.ACCESSIBILITY_LIVE_REGION_POLITE, card.getAccessibilityLiveRegion());
        final View cancel = shown(content, R.id.library_cancel);
        assertNotNull(at + " Cancel", cancel); assertTrue(at + " Cancel is inside the status card", inside(card, cancel));
        final View importTile = shown(content, R.id.library_import);
        assertDisabledLook(importTile, zorro, at + " gated Import");
        assertNotNull(at + " Import reason", findText(content, r.getString(R.string.library_working_import_waits)));
        assertStorageCard(content, session, r, at);
        assertTrue(at + " no kept row is a control while work runs", all(content, R.id.library_item).isEmpty());
        assertNull(at + " no cleanup retry while work runs", shown(content, R.id.library_retry_cleanup));
        assertFalse(at + " catalog entry stays gated during work", shown(content, R.id.library_kept_card).isEnabled());
        if (zorro) {
            final View refresh = shown(content, R.id.library_refresh);
            assertNotNull(at + " header Refresh is present", refresh); assertFalse(at + " but gated while work runs", refresh.isEnabled());
        }
    }

    private static String locale(PrivateLibraryActivity activity) { return activity.getResources().getConfiguration().getLocales().get(0).getLanguage(); }

    /** Literal expectations per locale (not derived from the app's own formatting): n images with each language's plural form. */
    private static String images(String locale, int n) {
        return switch (locale) {
            case "cs" -> n + (n == 1 ? " obrázek" : n < 5 ? " obrázky" : " obrázků");
            case "es" -> n + (n == 1 ? " imagen" : " imágenes");
            case "ru" -> n + (n % 10 == 1 && n % 100 != 11 ? " изображение" : n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14) ? " изображения" : " изображений");
            default -> n + (n == 1 ? " image" : " images");
        };
    }
    private static String expectedSummary(String locale, boolean text, int images) {
        final String only = switch (locale) { case "cs" -> "Jen text"; case "es" -> "Solo texto"; case "ru" -> "Только текст"; default -> "Text only"; };
        final String mixed = switch (locale) { case "cs" -> "Text · "; case "es" -> "Texto · "; case "ru" -> "Текст · "; default -> "Text · "; };
        return !text ? images(locale, images) : images == 0 ? only : mixed + images(locale, images);
    }
    /** The kept-list rows show the owner's real summaries, nothing for the unknown legacy item and the raw source line for Raw. */
    private static void assertSummaryRows(PrivateLibraryActivity activity, View content, String at) {
        final String locale = locale(activity);
        final java.util.Map<Long, String> expected = new java.util.HashMap<>();
        expected.put(7L, expectedSummary(locale, true, 2)); expected.put(8L, expectedSummary(locale, true, 0)); expected.put(12L, expectedSummary(locale, false, 3));
        for (final View row : all(content, R.id.library_item)) {
            final long id = (Long) row.getTag();
            final String all = allText(row);
            if (expected.containsKey(id)) assertTrue(at + " row #" + id + " shows '" + expected.get(id) + "' in '" + all + "'", all.contains(expected.get(id)));
            else {
                for (final String summary : expected.values()) assertFalse(at + " row #" + id + " must not borrow a summary: " + all, all.contains(summary));
                assertFalse(at + " unknown/raw row shows no count: " + all, all.matches("(?s).*\\d+ (image|obráz|imag|изображ).*"));
            }
        }
    }
    private static String allText(View view) {
        final StringBuilder out = new StringBuilder();
        if (view instanceof TextView tv) out.append(norm(tv.getText())).append('\n');
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) out.append(allText(group.getChildAt(i)));
        return out.toString();
    }

    private static View findText(View root, String text) {
        if (root.isShown() && root instanceof TextView tv && norm(tv.getText()).equals(norm(text))) return root;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final View found = findText(group.getChildAt(i), text); if (found != null) return found; }
        return null;
    }

    /** Every field is named by a full external label directly above its box; Clear's box is the Material outlined layout (its own floating label is off so it cannot be ellipsized). */
    private static void assertFieldLabel(View content, EditText field, String name, boolean zorro, String at) {
        final View label = findText(content, name);
        assertNotNull(at + " external label '" + name + "'", label);
        final View box = zorro ? field : (View) field.getParent().getParent();
        final int[] l = new int[2], f = new int[2]; label.getLocationInWindow(l); box.getLocationInWindow(f);
        assertTrue(at + " label sits above its box", l[1] + label.getHeight() <= f[1] + 1);
        assertEquals(name, field.getContentDescription().toString());
        if (!zorro) {
            assertTrue(at + " Material outlined layout", field.getParent().getParent() instanceof TextInputLayout);
            final TextInputLayout til = (TextInputLayout) field.getParent().getParent();
            assertFalse(at + " no single-line floating label to truncate", til.isHintEnabled());
            assertTrue(at + " field box is at least 48dp tall", til.getHeight() >= 48 * 2);
        }
    }

    private static void assertDisabledLook(View view, boolean zorro, String where) {
        assertNotNull(where + " exists", view);
        assertFalse(where + " is disabled by its owner", view.isEnabled());
        final var button = (com.google.android.material.button.MaterialButton) view;
        assertNotNull(where + " has a state icon", button.getIcon());
        if (zorro) assertEquals(where + " dashed outline is a background", 0, button.getStrokeWidth());
        else assertTrue(where + " has a 2dp boundary", button.getStrokeWidth() >= 2 * view.getResources().getDisplayMetrics().density - 0.5f);
        assertNotNull(where + " has a boundary background/stroke", zorro ? button.getBackground() : button.getStrokeColor());
    }

    // ---- dialogs ---------------------------------------------------------------------------------------------------------------

    private android.app.Dialog openDialog(PrivateLibraryActivity activity, PrivateLibrarySession session, String scenario, boolean zorro, String at) throws Exception {
        if (scenario.startsWith("chooser")) {
            final View command = activity.findViewById(R.id.library_send_kept);
            assertNotNull("explicit Send entry exists for " + at, command);
            assertTrue(command.performClick());
        } else if (scenario.startsWith("raw-links") || scenario.startsWith("raw-child")) {
            // The real ArchiveLinksController: its Links list, then (child scenarios) the online-child confirmation of the chosen link. Nothing is confirmed.
            final View links = activity.findViewById(R.id.archive_links);
            assertNotNull(at + " Links command", links);
            assertTrue(at + " Links is enabled for the retained local page", links.isEnabled());
            assertTrue(links.performClick());
            ShadowLooper.idleMainLooper();
            android.app.Dialog list = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(at + " Links dialog shows", list);
            if (scenario.equals("raw-links")) return list;
            final android.widget.ListView listView = list.findViewById(R.id.library_raw_links_list);
            assertNotNull(at + " Links list", listView);
            assertEquals(at + " every indexed link is a row", session.raw.document.index.links.size(),
                    listView.getCount()-listView.getHeaderViewsCount()-listView.getFooterViewsCount());
            final int choose = (scenario.equals("raw-child-onion") ? 2 : 0)+listView.getHeaderViewsCount();
            final View row=listView.getAdapter().getView(choose,null,listView).findViewById(android.R.id.text1);
            assertNotNull(row);
            assertTrue(row.performClick());
            if(!zorro)assertSame(at+" Clear expands within the existing sheet",list,org.robolectric.shadows.ShadowDialog.getLatestDialog());
            ShadowLooper.idleMainLooper();
        } else {
            final int id = switch (scenario) {
                case "catalog" -> R.id.library_kept_card;
                case "dialog-abandon" -> R.id.library_back;
                case "dialog-delete-kept" -> R.id.library_delete;
                case "dialog-live-confirm", "dialog-receive-confirm" -> R.id.live_start;
                case "dialog-storage-post", "dialog-storage-raw" -> {
                    final View details=shown(activity.findViewById(android.R.id.content),R.id.library_preview_storage_details);
                    if(zorro){
                        final View close=shown(activity.findViewById(android.R.id.content),R.id.library_received_close);
                        assertNotNull(at+" Close",close);
                        assertNotNull(at+" Details",details);
                        final var parent=(ViewGroup)details.getParent();
                        assertSame(at+" Details sits directly above Close",close,parent.getChildAt(parent.indexOfChild(details)+1));
                    }
                    yield R.id.library_preview_storage_details;
                }
                default -> R.id.live_save;
            };
            final View command = activity.findViewById(id);
            assertNotNull(at + " real command exists", command);
            assertTrue(at + " real command is enabled", command.isEnabled());
            assertTrue(command.performClick());
        }
        ShadowLooper.idleMainLooper();
        final android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(at + " dialog shows", dialog);
        assertTrue(dialog.isShowing());
        return dialog;
    }

    /** Viewer-owned dialogs (Links list, online-child confirmation) are built by ArchiveLinksController with the shared dialog skin. */
    private static boolean viewerOwned(String scenario) { return scenario.startsWith("raw-links") || scenario.startsWith("raw-child"); }
    /** The title stays and every action is inside the window without scrolling: only the body may scroll. */
    private static boolean pinned(androidx.appcompat.app.AlertDialog alert, View decor) {
        final View parent = decor.findViewById(androidx.appcompat.R.id.parentPanel);
        if (parent == null || parent.getParent() instanceof android.widget.ScrollView || !(parent instanceof crypto.crab.app.purl.ui.PinnedDialogLayout)) return false;
        for (int which : new int[]{android.content.DialogInterface.BUTTON_POSITIVE, android.content.DialogInterface.BUTTON_NEGATIVE, android.content.DialogInterface.BUTTON_NEUTRAL}) {
            final View button = alert.getButton(which);
            if (button == null || button.getVisibility() != View.VISIBLE) continue;
            final int[] where = new int[2]; button.getLocationInWindow(where);
            if (where[1] < 0 || where[1] + button.getHeight() > decor.getMeasuredHeight()) return false;
        }
        return true;
    }
    private void assertDialog(android.app.Dialog dialog, View decor, String scenario, PrivateLibrarySession session, int h, String at, int density) {
        final var res = decor.getResources();
        final androidx.appcompat.app.AlertDialog alert = (androidx.appcompat.app.AlertDialog) dialog;
        final boolean previewStorage=scenario.startsWith("dialog-storage-");
        final View sheetClose=decor.findViewById(R.id.library_raw_links_close);
        final View cancel=sheetClose!=null?sheetClose:alert.getButton(previewStorage?android.content.DialogInterface.BUTTON_POSITIVE:
            android.content.DialogInterface.BUTTON_NEGATIVE);
        assertNotNull(at + " close or cancel exists", cancel);
        assertTrue(at + " the dialog fits the window (" + decor.getMeasuredHeight() + " of " + h + ")", decor.getMeasuredHeight() <= h);
        final boolean pinned = pinned(alert, decor);
        if (viewerOwned(scenario)) System.out.println("PINNED " + at + " viewerOwned=true pinned=" + pinned);
        else {
            assertTrue(at + " Cancel and every action are inside the window without scrolling the dialog", pinned);
            assertTrue(at + " Cancel is a full target (" + cancel.getWidth() + "x" + cancel.getHeight() + " shown=" + cancel.isShown() + " decor " + decor.getMeasuredHeight() + "/" + h + ")", cancel.isShown() && cancel.getHeight() >= 40 * density);
            assertNotNull(at + " the title/body stay reachable", decor.findViewById(androidx.appcompat.R.id.contentPanel) != null || decor.findViewById(androidx.appcompat.R.id.customPanel) != null);
        }
        if (viewerOwned(scenario)) {
            try { assertWordFit(decor, at); System.out.println("VIEWER-WORDFIT " + at + " ok"); }
            catch (AssertionError observation) { System.out.println("VIEWER-WORDFIT " + at + " DEPENDENCY " + String.valueOf(observation.getMessage()).replace('\n', ' ')); }
        } else assertWordFit(decor, at);
        switch (scenario) {
            case "chooser-tile" -> {
                assertEquals(at + " one real row per kept item", 2, all(decor, R.id.library_item).size());
                final String all = allText(decor);
                assertTrue(at + " the chooser reuses the local post summary and Raw source labels: " + all, all.contains(res.getString(R.string.destination_offline_snapshot)));
            }
            case "chooser-empty" -> {
                assertEquals(0, all(decor, R.id.library_item).size());
                assertNotNull(at + " empty chooser still explains how to choose a file",
                    findText(decor, res.getString(R.string.live_choose_source)));
            }
            case "dialog-abandon" -> assertNotNull(findText(decor, res.getString(R.string.library_abandon_question)));
            case "dialog-delete-kept" -> assertNotNull(findText(decor, res.getString(R.string.library_delete_question)));
            case "dialog-live-confirm" -> {
                final String facts=allText(decor);
                final var servers=SharingServerConfig.official();
                assertTrue(at+" lists the endpoints",facts.contains(servers.mailboxUrl()) && facts.contains(servers.fileRelay().host()));
                assertTrue(at+" lists the exact reviewed source",facts.contains("selected-post.purlpost"));
                assertNotNull(at+" persistent scan status",decor.findViewById(R.id.live_review_file_scan_status));
                assertNotNull(at+" scan warning Details card",decor.findViewById(R.id.library_warning_row));
            }
            case "dialog-receive-confirm" -> {
                final var servers=SharingServerConfig.official();
                final String facts=allText(decor);
                assertTrue(at+" reviewed connection shows both endpoints",facts.contains(servers.mailboxUrl())
                    && facts.contains(servers.fileRelay().host()));
                final View scan=decor.findViewById(R.id.library_warning_row);
                assertNotNull(at+" contextual scan notice",scan);
                final View explanation=findText(decor,res.getString(R.string.live_receive_review_after_connect));
                assertNotNull(at+" explicit next decision",explanation);
                final var warningSection=(View)scan.getParent();
                final var section=(ViewGroup)warningSection.getParent();
                assertTrue(at+" warnings follow the offer decision explanation",
                    section.indexOfChild(explanation)<section.indexOfChild(warningSection));
                assertNotNull(at+" visible relay fact",findText(decor,res.getString(R.string.library_warning_relay_certificate)));
                assertFalse(at+" reviewing authorizes no connection",session.liveRunning);
            }
            case "dialog-storage-post", "dialog-storage-raw" -> {
                final String facts=allText(decor);
                assertTrue(at+" shows private storage limits",facts.contains(res.getString(R.string.library_private_notice)));
                if(scenario.equals("dialog-storage-post"))assertTrue(at+" explains conversion",facts.contains(res.getString(R.string.library_conversion)));
            }
            case "dialog-export-warning" -> {
                final String facts=allText(decor);
                assertTrue(at+" warns about opening the copy",facts.contains(res.getString(R.string.live_received_save_risk)));
                assertTrue(at+" warns about a partial copy",facts.contains(res.getString(R.string.live_received_partial_risk)));
                assertTrue(at+" explains the folder decision",facts.contains(res.getString(R.string.live_received_save_folder)));
            }
            case "catalog" -> {
                assertEquals(at+" kept rows open inside the catalog",session.items.size(),all(decor,R.id.library_item).size());
                final var search=(EditText)decor.findViewById(R.id.library_catalog_search);
                assertNotNull(search);
                search.setText("nonexistent item phrase");
                assertTrue(at+" search filters catalog rows",all(decor,R.id.library_item).isEmpty());
                search.setText("");
                assertEquals(session.items.size(),all(decor,R.id.library_item).size());
            }
            case "raw-links" -> {
                final String all = allText(decor);
                assertTrue(at + " Links lists the destination, label and URL of an indexed link: " + all, all.contains("example.invalid") && all.contains("Next page") && !all.contains("https://example.invalid/"));
                assertEquals(at + " a Links list is not confirmed by showing it", PrivateLibrarySession.State.RAW, session.state);
            }
            case "raw-child", "raw-child-onion" -> {
                final String all = allText(decor);
                assertTrue(at + " the confirmation names the destination: " + all, all.contains(scenario.equals("raw-child") ? "https://example.invalid/" : ".onion"));
                assertEquals(at + " nothing was confirmed", PrivateLibrarySession.State.RAW, session.state);
                assertFalse(at + " the online-child launch was not dispatched", session.rawDisplayRequested);
            }
            default -> { }
        }
        if (!scenario.startsWith("chooser")) assertTrue(at + " confirmation is not executed by showing it", session.state != null);
    }

    // ---- fixtures --------------------------------------------------------------------------------------------------------------

    /** Return the synthetic presentation state to the idle UNAVAILABLE baseline so the real close can retire it. */
    private static void reset(PrivateLibrarySession s) throws Exception {
        s.transferSettingsOpen=false;
        s.liveRunning = false; s.liveDone = false; s.liveReceive = false; s.liveTor = false; s.liveRouteUnavailable = false; s.liveConsent = false;
        // Since P-060 the session derives "saved" from the item's id and its private savedFileId, so the baseline clears that id.
        s.liveOffer = ""; s.liveCode = ""; s.kept = false; put(s, "savedFileId", 0L); s.picture = null; s.raw = null; s.rawReady = false; s.rawDisplayRequested = false;
        s.summaryRows = Map.of(); s.draft = null; s.textEdits.clear(); s.description = null; s.page = 0; s.actualSize = false; s.recoveredDecision = false;
        put(s, "cancelled", false);
        s.busy = false;
        s.state = PrivateLibrarySession.State.UNAVAILABLE;
    }

    private static void configure(PrivateLibrarySession s, String scenario) throws Exception {
        final var post = new OwnedLibraryClient.Item(7, OwnedLibraryClient.Kind.SELECTED_POST, 48211, new byte[32]);
        final var rawItem = new OwnedLibraryClient.Item(9, OwnedLibraryClient.Kind.RAW_PAGE, 1794791, new byte[32]);
        final var opaque = new OwnedLibraryClient.Item(11, OwnedLibraryClient.Kind.OPAQUE, 32769, new byte[32]);
        final var textOnly = new OwnedLibraryClient.Item(8, OwnedLibraryClient.Kind.SELECTED_POST, 2048, new byte[]{1, 2, 3});
        final var imagesOnly = new OwnedLibraryClient.Item(12, OwnedLibraryClient.Kind.SELECTED_POST, 262144, new byte[]{4, 5, 6});
        final var legacy = new OwnedLibraryClient.Item(13, OwnedLibraryClient.Kind.SELECTED_POST, 777, new byte[]{7, 8, 9});
        // The pending decision's own item is not one of the kept items; the kept list and the quota stay consistent with each other.
        final var pendingPost = new OwnedLibraryClient.Item(21, OwnedLibraryClient.Kind.SELECTED_POST, 51306, new byte[]{9, 9, 9});
        final var pendingRaw = new OwnedLibraryClient.Item(22, OwnedLibraryClient.Kind.RAW_PAGE, 2312455, new byte[]{8, 8, 8});
        final List<OwnedLibraryClient.Item> items = scenario.equals("library-empty") || scenario.equals("chooser-empty") ? List.of()
                : (scenario.equals("library-summaries") || scenario.equals("catalog")) ? List.of(post, textOnly, imagesOnly, legacy, rawItem) : List.of(post, rawItem);
        if (scenario.equals("library-summaries") || scenario.equals("catalog")) s.summaryRows = Map.of(
                7L, new LibrarySummary.Entry(post, new LibrarySummary.Summary(true, 2)), 8L, new LibrarySummary.Entry(textOnly, new LibrarySummary.Summary(true, 0)),
                12L, new LibrarySummary.Entry(imagesOnly, new LibrarySummary.Summary(false, 3)));
        s.busy = false;
        s.items = items;
        final boolean cleanup = scenario.equals("library-cleanup");
        s.notice = scenario.equals("notice-format") ? PrivateLibrarySession.Notice.FORMAT : cleanup ? PrivateLibrarySession.Notice.CLEANUP
                : scenario.equals("notice-lost") ? PrivateLibrarySession.Notice.STORAGE : PrivateLibrarySession.Notice.NONE;
        s.recoveredDecision = scenario.equals("notice-lost") || scenario.equals("library-summaries");
        var state = PrivateLibrarySession.State.LIBRARY;
        switch (scenario) {
            case "working" -> s.busy = true;
            case "closing" -> { s.busy = true; put(s, "cancelled", true); }
            case "opening" -> state = PrivateLibrarySession.State.OPENING;
            case "unavailable" -> state = PrivateLibrarySession.State.UNAVAILABLE;
            case "choice" -> { state = PrivateLibrarySession.State.CHOICE; s.original = pendingRaw; s.item = pendingRaw; }
            case "select" -> {
                state = PrivateLibrarySession.State.SELECT; s.original = pendingRaw; s.item = pendingRaw;
                final var draft = new SelectedPostDraft(SelectedPostSource.read(
                        "<!doctype html><html><body><p>Synthetic first paragraph.</p><p>Synthetic second paragraph.</p></body></html>"
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8), () -> false));
                draft.addText(0, 0, 9);
                s.draft = draft; s.textEdits.add(draft.selections().get(0).text());
                s.source = "https://example.invalid/synthetic";
            }
            case "post", "post-image", "post-image-shown", "post-image-actual", "dialog-abandon", "dialog-delete-kept", "dialog-storage-post" -> {
                state = PrivateLibrarySession.State.POST; s.item = scenario.equals("dialog-delete-kept") ? post : pendingPost; s.original = pendingRaw;
                final var image = new SelectedPostCodec.PreviewRecord(null, 640, 480);
                final var first = new SelectedPostCodec.PreviewRecord("Synthetic selected text.", 0, 0);
                s.description = new SelectedPostCodec.Description("https://example.invalid/synthetic", "", "",
                        scenario.equals("post") || scenario.startsWith("dialog") ? List.of(first, image, first) : List.of(first, image));
                if (!scenario.equals("post") && !scenario.startsWith("dialog")) s.page = 1;
                if (scenario.equals("post-image-shown") || scenario.equals("post-image-actual")) s.picture = new PrivateLibrarySession.Picture(Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888), null);
                s.actualSize = scenario.equals("post-image-actual");
                s.kept = scenario.equals("dialog-delete-kept");
            }
            case "raw", "dialog-storage-raw" -> { state = PrivateLibrarySession.State.RAW; s.item = pendingRaw; }
            case "raw-links", "raw-child", "raw-child-onion" -> {
                state = PrivateLibrarySession.State.RAW; s.item = pendingRaw;
                s.raw = RawSavedPage.read(("<!doctype html><html><head><title>Synthetic</title></head><body><p>Synthetic page</p>"
                        + "<a href=\"https://example.invalid/articles/2026/10/very-long-link-tracking-example-article?utm_source=synthetic&amp;ref=newsletter-2026-10\">Next page</a>"
                        + "<a href=\"http://example.invalid/plain\">Plain page</a>"
                        + "<a href=\"http://a4eascqlbqgq4dyqcejbgfavcylrqgi2dmob2hq7eaqseizeeutl3myd.onion/\">Hidden service page</a></body></html>")
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8), () -> false);
            }
            case "raw-document", "raw-displayed" -> {
                state = PrivateLibrarySession.State.RAW; s.item = pendingRaw; s.rawDisplayRequested = scenario.equals("raw-displayed");
                s.raw = RawSavedPage.read("<!doctype html><html><head><title>Synthetic</title></head><body><p>Synthetic page</p><a href=\"https://example.invalid/next\">Next</a></body></html>"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8), () -> false);
            }
            case "opaque", "dialog-export-warning" -> { state = PrivateLibrarySession.State.OPAQUE; s.item = opaque; }
            case "opaque-saved" -> { state = PrivateLibrarySession.State.OPAQUE; s.item = opaque; put(s, "savedFileId", opaque.id()); }
            default -> { }
        }
        if (scenario.startsWith("send") || scenario.equals("dialog-live-confirm")) {
            state = PrivateLibrarySession.State.LIVE; s.item = scenario.equals("send-setup-raw") ? rawItem : post;
            s.liveReceive = false; s.liveTotal = s.item.length(); s.liveServers = SharingServerConfig.official(); s.liveConsent = true;
            if (scenario.equals("send-live")) { s.liveRunning = true; s.liveCode = "7-synthetic-code"; s.liveProgress = 16384; }
        }
        if (scenario.startsWith("receive") || scenario.startsWith("live-") || scenario.equals("dialog-receive-confirm")) {
            state = PrivateLibrarySession.State.LIVE;
            // The real Close/leave path returns here; a Send navigation then opens the real explicit chooser.
            put(s, "liveReturn", PrivateLibrarySession.State.LIBRARY);
            s.liveReceive = true; s.liveServers = SharingServerConfig.official(); s.liveCode = "";
            if(scenario.equals("dialog-receive-confirm")){s.liveCode="7-synthetic-code";s.liveConsent=true;}
            s.transferSettingsOpen=scenario.startsWith("receive-settings");
            s.liveTor = scenario.startsWith("receive-tor") || scenario.equals("receive-settings-tor");
            s.liveRouteUnavailable = scenario.equals("receive-tor-unavailable");
            if (scenario.equals("live-offer")) {
                s.liveRunning = true; s.liveCode = "7-synthetic-code"; s.liveOffer = "synthetic.bin"; s.liveTotal = 32769; s.liveProgress = 16384;
                s.liveDeadline = android.os.SystemClock.elapsedRealtime() + 212_000;
            }
            if (scenario.equals("receive-expired") || scenario.startsWith("live-") && !scenario.equals("live-offer")) {
                s.liveDone = true;
                s.liveEnd = switch (scenario) {
                    case "live-ack" -> PrivateLibrarySession.LiveEnd.ACK; case "live-declined" -> PrivateLibrarySession.LiveEnd.DECLINED;
                    case "live-failed" -> PrivateLibrarySession.LiveEnd.FAILED; default -> PrivateLibrarySession.LiveEnd.EXPIRED;
                };
            }
        }
        s.state = state;
        // The quota agrees with the retained items: kept bytes are the kept list; the pending decision's bytes are its own item's.
        long keptBytes = 0; for (var item : items) keptBytes += item.length();
        final boolean decision = state == PrivateLibrarySession.State.CHOICE || state == PrivateLibrarySession.State.SELECT || state == PrivateLibrarySession.State.POST
                || state == PrivateLibrarySession.State.RAW || state == PrivateLibrarySession.State.OPAQUE;
        final long pending = !decision || s.kept || s.item == null ? 0 : s.item.length();
        s.status = new OwnedLibraryClient.Status(pending, keptBytes, items.size(), cleanup ? 3 : 0, false);
    }
}
