package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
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
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import static org.junit.Assert.*;

/**
 * The JavaScript dialogs (the Tor/I2P choice and the native Enable JavaScript explanation) in both skins and all four locales, built by the PRODUCTION factories
 * {@link ViewerPresentation#jsChoiceDialog} and {@link ViewerPresentation#nativeScriptDialog} (the methods WebActivity calls) and decorated by the production
 * {@code consentIcon}/{@code ScreenCapturePolicy.showDialog}/{@code consentBody} sequence. The first screen is the user-approved compact lead (the risk and the
 * recommendation, nothing of the long prose) with a visible Details link; the complete canonical text is checked in the REAL dialog that a click on that link
 * opens. Expected copy is written out here, independent of the resources under test. Host Robolectric only: not an Android device, TalkBack or WebView run.
 * <p>
 * The checkers return their findings instead of asserting, so the negative controls can run the SAME checkers on deliberately wrong dialogs and require them to
 * complain. The first-frame rule is required in EVERY profile, 320x480dp at 200% included; nothing is exempted.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerJsDialogChoiceHostTest {
    enum Kind { TOR_CHOICE, I2P_CHOICE, NATIVE_TOR, NATIVE_I2P, NATIVE_DIRECT;
        boolean choice() { return this == TOR_CHOICE || this == I2P_CHOICE; }
        boolean i2p() { return this == I2P_CHOICE || this == NATIVE_I2P; }
        boolean priv() { return this != NATIVE_DIRECT; }
    }
    record Profile(String name, int w, int h, float font) { }
    static final Profile[] PROFILES = {new Profile("phone-100", 411, 891, 1f), new Profile("phone-200", 411, 891, 2f),
            new Profile("compact-100", 320, 480, 1f), new Profile("compact-200", 320, 480, 2f),
            new Profile("fold-100", 600, 800, 1f), new Profile("fold-200", 600, 800, 2f),
            new Profile("tablet-100", 900, 700, 1f), new Profile("tablet-200", 900, 700, 2f)};

    // ---------------------------------------------------------------- expected copy, per locale (en, cs, es, ru)
    static final Map<String, String> DISABLE = Map.of("en", "Disable", "cs", "Zakázat", "es", "Desactivar", "ru", "Выключить");
    static final Map<String, String> ENABLE = Map.of("en", "Enable", "cs", "Povolit", "es", "Activar", "ru", "Включить");
    static final Map<String, String> CANCEL = Map.of("en", "Cancel", "cs", "Zrušit", "es", "Cancelar", "ru", "Отмена");
    /** Spoken names: the visible word first, then what it applies to. */
    static final Map<String, String> DISABLE_JS = Map.of("en", "Disable JavaScript", "cs", "Zakázat JavaScript", "es", "Desactivar JavaScript", "ru", "Выключить JavaScript");
    static final Map<String, String> ENABLE_JS = Map.of("en", "Enable JavaScript", "cs", "Povolit JavaScript", "es", "Activar JavaScript", "ru", "Включить JavaScript");
    static final Map<String, String> TITLE_TOR = Map.of("en", "JavaScript with Tor", "cs", "JavaScript s Torem", "es", "JavaScript con Tor", "ru", "JavaScript с Tor");
    static final Map<String, String> TITLE_I2P = Map.of("en", "JavaScript with I2P", "cs", "JavaScript s I2P", "es", "JavaScript con I2P", "ru", "JavaScript с I2P");
    /** The complete canonical warnings, unchanged: FACT + REC + REST + SECONDARY. They are shown whole only in Details. */
    static final Map<String, String[]> TOR = Map.of(
            "en", new String[] {"Some page connections can bypass Tor and reveal your IP address when JavaScript is enabled.", "We recommend leaving JavaScript disabled.",
                    "Enabling it may help sites work, but reduces protection.", "JavaScript off does not guarantee anonymity. This choice applies only to this viewer."},
            "cs", new String[] {"Pokud je JavaScript zapnutý, některá připojení stránky mohou obejít Tor a odhalit vaši IP adresu.", "Doporučujeme nechat JavaScript vypnutý.",
                    "Zapnutí může pomoci funkčnosti stránek, ale snižuje ochranu.", "Vypnutý JavaScript nezaručuje anonymitu. Volba platí pouze pro tento prohlížeč."},
            "es", new String[] {"Con JavaScript activado, algunas conexiones de la página pueden eludir Tor y revelar tu dirección IP.", "Recomendamos mantener JavaScript desactivado.",
                    "Activarlo puede ayudar a que los sitios funcionen, pero reduce la protección.", "Desactivar JavaScript no garantiza el anonimato. Esta elección solo se aplica a este visor."},
            "ru", new String[] {"Когда JavaScript включён, некоторые соединения страницы могут обходить Tor и раскрывать ваш IP-адрес.", "Рекомендуем оставить JavaScript выключенным.",
                    "Включение может улучшить работу сайтов, но снижает защиту.", "Выключение JavaScript не гарантирует анонимность. Выбор действует только в этом окне просмотра."});
    static final Map<String, String[]> I2P = Map.of(
            "en", new String[] {"JavaScript can expose additional browser and system network paths, identifying data and fingerprinting.", "We recommend leaving JavaScript disabled for I2P.",
                    "Enabling it is a choice for this viewer only and waits for its verified I2P route and document-start WebRTC removal.",
                    "Scripts off does not guarantee anonymity. DNS hints, Safe Browsing and other unverified paths remain separate limitations."},
            "cs", new String[] {"JavaScript může zpřístupnit další síťové cesty prohlížeče a systému, identifikační údaje a otisky.", "Pro I2P doporučujeme ponechat JavaScript vypnutý.",
                    "Zapnutí platí jen pro tento prohlížeč a čeká na ověřenou trasu I2P a odstranění WebRTC při zahájení dokumentu.",
                    "Vypnuté skripty nezaručují anonymitu. DNS podněty, Bezpečné prohlížení a další neověřené cesty zůstávají samostatnými omezeními."},
            "es", new String[] {"JavaScript puede exponer más rutas de red del navegador y del sistema, datos identificativos y huellas.", "Recomendamos mantener JavaScript desactivado en I2P.",
                    "Activarlo es una elección solo para este visor y espera su ruta I2P verificada y la eliminación de WebRTC al inicio del documento.",
                    "Desactivar scripts no garantiza anonimato. Las sugerencias DNS, navegación segura y otras rutas no verificadas siguen siendo limitaciones separadas."},
            "ru", new String[] {"JavaScript может открывать другие сетевые пути браузера и системы, раскрывать данные о личности и отпечатки.", "Для I2P рекомендуем оставить JavaScript выключенным.",
                    "Включение относится только к этому просмотру и ожидает проверенный маршрут I2P и удаление WebRTC в начале документа.",
                    "Выключенные скрипты не гарантируют анонимности. Подсказки DNS, безопасный просмотр и другие непроверенные пути остаются отдельными ограничениями."});
    /** The unchanged Enable JavaScript explanation (native-form/body-inspection, scope and no-reload facts); shown whole only in Details. */
    static final Map<String, String> EXPLANATION = Map.of(
            "en", "JavaScript lets websites run code and lets pURL inspect supported request bodies through its HTTP adapter. This restores adapter cookie, redirect and response controls for supported requests. Enable it only for sites you trust. The choice applies to this viewer, not your app-wide preference. Enabling scripts does not reload the page or resend a form.",
            "cs", "JavaScript umožňuje webům spouštět kód a pURL kontrolovat podporovaná těla požadavků přes HTTP adaptér. Pro podporované požadavky obnoví kontrolu cookies, přesměrování a odpovědí. Povolujte jej pouze důvěryhodným webům. Volba platí pro toto okno, ne pro nastavení celé aplikace. Povolení skriptů nenačte stránku znovu ani neodešle formulář.",
            "es", "JavaScript permite que los sitios ejecuten código y que pURL inspeccione los cuerpos compatibles mediante su adaptador HTTP. Restaura los controles de cookies, redirecciones y respuestas para solicitudes compatibles. Actívelo solo para sitios de confianza. Esta elección se aplica al visor, no a la preferencia general. Activar scripts no recarga la página ni reenvía formularios.",
            "ru", "JavaScript позволяет сайтам выполнять код, а pURL — проверять совместимые тела запросов через HTTP-адаптер. Это возвращает настройки cookies, переадресаций и ответов для совместимых запросов. Включайте его только для доверенных сайтов. Выбор действует в этом окне, а не во всём приложении. Включение скриптов не перезагружает страницу и не отправляет форму повторно.");
    /** The approved compact lead: one recommendation (the title supplies "JavaScript"), the short risk of each dialog, and the disclosure's label. */
    static final Map<String, String> REC = Map.of("en", "Best disabled.", "cs", "Raději vypnout.", "es", "Mejor sin él.", "ru", "Лучше без него.");
    static final Map<String, String> RISK_TOR = Map.of("en", "May reveal your IP.", "cs", "Může odhalit IP.", "es", "Puede revelar tu IP.", "ru", "IP может утечь.");
    static final Map<String, String> RISK_I2P = Map.of("en", "May identify you.", "cs", "Může vás odhalit.", "es", "Puede identificarte.", "ru", "Вас могут узнать.");
    static final Map<String, String> RISK_NATIVE_TOR = Map.of("en", "May reveal your IP.", "cs", "Může odhalit IP.", "es", "Puede revelar tu IP.", "ru", "IP может утечь.");
    static final Map<String, String> RISK_NATIVE_I2P = Map.of("en", "May identify you.", "cs", "Může vás odhalit.", "es", "Puede identificarte.", "ru", "Вас могут узнать.");
    static final Map<String, String> RISK_DIRECT = Map.of("en", "Runs website code.", "cs", "Spouští kód webu.", "es", "Ejecuta código web.", "ru", "Запускает код сайта.");
    static final Map<String, String> DETAILS = Map.of("en", "Details", "cs", "Více", "es", "Detalles", "ru", "Подробнее");
    /** A recommendation anywhere in the text (a stem per locale) and the words an answer must not carry (the old "Keep off", "Continue", "(recommended)" family). */
    static final Pattern RECOMMEND = Pattern.compile("(?iu)recommend|doporuč|recomend|рекоменд|raději|mejor|советуем|лучше|best disabled");
    static final Pattern NOT_IN_AN_ANSWER = Pattern.compile("(?iu)recommend|doporuč|recomend|рекоменд|keep|continue|nechat|ponechat|pokračovat|mantener|continuar|оставить|продолжить|[()]");

    static String[] warning(String locale, Kind kind) { return (kind.i2p() ? I2P : TOR).get(locale); }
    static String whole(String locale, Kind kind) { return String.join(" ", warning(locale, kind)); }
    static String risk(String locale, Kind kind) {
        return (switch (kind) { case TOR_CHOICE -> RISK_TOR; case I2P_CHOICE -> RISK_I2P; case NATIVE_TOR -> RISK_NATIVE_TOR; case NATIVE_I2P -> RISK_NATIVE_I2P;
            case NATIVE_DIRECT -> RISK_DIRECT; }).get(locale);
    }
    static int riskRes(Kind kind) {
        return switch (kind) { case TOR_CHOICE -> R.string.js_compact_risk_tor; case I2P_CHOICE -> R.string.js_compact_risk_i2p; case NATIVE_TOR -> R.string.js_compact_native_tor;
            case NATIVE_I2P -> R.string.js_compact_native_i2p; case NATIVE_DIRECT -> R.string.js_compact_native_direct; };
    }
    /** What Details shows: the choice's canonical warning; the native recommendation, explanation and a private viewer's warning without its recommendation. */
    static String full(String locale, Kind kind) {
        if (kind.choice()) return whole(locale, kind);
        final String[] w = warning(locale, kind);
        return w[1] + "\n\n" + EXPLANATION.get(locale) + (kind.priv() ? "\n\n" + w[0] + " " + w[2] + " " + w[3] : "");
    }
    /** The long text that belongs only to Details: every sentence of the warning and (native) of the explanation. */
    static List<String> longSentences(String locale, Kind kind) {
        final List<String> out = new ArrayList<>(List.of(whole(locale, kind).split("(?<=[.!?])\\s+")));
        if (!kind.choice()) out.addAll(List.of(EXPLANATION.get(locale).split("(?<=[.!?])\\s+")));
        return out;
    }
    /** The texts of the first screen, in drawing order (the title aside): Zorro's label; the lead; Details; Clear's risk box in a private viewer. */
    static List<String> firstScreen(AppearanceActivity host, String locale, Kind kind, boolean zorro) {
        final List<String> out = new ArrayList<>();
        out.add(host.getResources().getConfiguration().screenWidthDp <= 360 ? host.getString(R.string.js_scope) + (!kind.priv() ? "" : kind.i2p() ? " · I2P" : " · Tor")
                : host.getString(zorro ? (kind.choice() ? R.string.consent_choice_viewer : R.string.consent_choice_script) : R.string.js_scope_full));
        final boolean box = !zorro && kind.priv();
        out.add(box ? REC.get(locale) : risk(locale, kind) + " " + REC.get(locale));
        out.add(DETAILS.get(locale));
        if (box) out.add(risk(locale, kind));
        return out;
    }

    // ---------------------------------------------------------------- build (the production sequence WebActivity runs)
    static AlertDialog show(AppearanceActivity host, Kind kind, StringBuilder rec, boolean swapListeners) { return show(host, kind, rec, swapListeners, null); }

    /** {@code afterShow} (negative controls only) edits the shown dialog's own content before the production decoration runs, so the arrangement is built from the wrong content. */
    static AlertDialog show(AppearanceActivity host, Kind kind, StringBuilder rec, boolean swapListeners, java.util.function.Consumer<AlertDialog> afterShow) {
        final boolean zorro = AppearanceActivity.isZorro(host);
        final AlertDialog dialog;
        final ViewerPresentation.Consent consent;
        if (kind.choice()) {
            final DialogInterface.OnClickListener keepOff = ViewerActionSpacingProbe2HostTest.record(rec, "keepOff"), turnOn = ViewerActionSpacingProbe2HostTest.record(rec, "turnOn");
            dialog = ViewerPresentation.jsChoiceDialog(host, kind.i2p(), swapListeners ? turnOn : keepOff, swapListeners ? keepOff : turnOn,
                    ViewerActionSpacingProbe2HostTest.record(rec, "cancel"), d -> rec.append("onCancel;"));
            consent = ViewerPresentation.Consent.JS_CHOICE;
        } else {
            dialog = ViewerPresentation.nativeScriptDialog(host, zorro, !kind.priv() ? 0 : kind.i2p() ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning, true,
                    ViewerActionSpacingProbe2HostTest.record(rec, "enable"));
            consent = ViewerPresentation.Consent.SCRIPT_EXPLANATION;
        }
        ViewerPresentation.consentIcon(dialog, host, zorro, consent);
        ScreenCapturePolicy.showDialog(dialog, host);
        if (afterShow != null) afterShow.accept(dialog);
        ViewerPresentation.consentBody(dialog, host, zorro, consent);
        ShadowLooper.idleMainLooper(); // the window's first traversal attaches it, as on a device before any tap; the checks lay it out again at their own size
        return dialog;
    }

    static void layout(View decor, int w, int h) {
        int passes = 0;
        do {
            decor.measure(View.MeasureSpec.makeMeasureSpec(dialogWidth(decor, w), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
            decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
        } while (++passes < 6 && requestsLayout(decor));
    }

    static int dialogWidth(View decor, int width) {
        return decor.getLayoutParams() instanceof android.view.WindowManager.LayoutParams lp && lp.width > 0 ? lp.width : width - 96;
    }

    private static boolean requestsLayout(View view) {
        if (view.getVisibility() == View.GONE) return false;
        if (view.isLayoutRequested()) return true;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) if (requestsLayout(group.getChildAt(i))) return true;
        return false;
    }

    static void render(AppearanceActivity host, View decor, int w, int h, File file) {
        final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final var canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
        canvas.translate((w - decor.getMeasuredWidth()) / 2f, Math.max(0, (h - decor.getMeasuredHeight()) / 2f));
        decor.draw(canvas);
        try (var stream = new FileOutputStream(file)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        finally { bitmap.recycle(); }
    }

    // ---------------------------------------------------------------- the first-screen checker
    /** Everything this pass promises about one shown, laid-out dialog's first screen. Returns the findings (empty = all hold) and appends TSV rows to {@code rows}. */
    static List<String> check(String cell, AppearanceActivity host, AlertDialog dialog, Kind kind, boolean zorro, String loc, int w, int h, List<String> rows) {
        final List<String> bad = new ArrayList<>();
        final View decor = dialog.getWindow().getDecorView();
        final float density = host.getResources().getDisplayMetrics().density;
        final Button[] answers = {decor.findViewById(android.R.id.button1), decor.findViewById(android.R.id.button2), decor.findViewById(android.R.id.button3)};
        final String[] want = kind.choice() ? new String[] {DISABLE.get(loc), ENABLE.get(loc), CANCEL.get(loc)} : new String[] {ENABLE.get(loc), CANCEL.get(loc), null};
        final String[] spoken = kind.choice() ? new String[] {DISABLE_JS.get(loc), ENABLE_JS.get(loc), null} : new String[] {ENABLE_JS.get(loc), null, null};
        final String[] fromResource = kind.choice()
                ? new String[] {host.getString(R.string.tor_javascript_choose_off), host.getString(R.string.tor_javascript_continue), host.getString(android.R.string.cancel)}
                : new String[] {host.getString(R.string.native_forms_javascript_enable), host.getString(android.R.string.cancel), null};

        // ---- answers: exact short labels, no recommendation/keep/continue word, spoken names with the label first, unambiguous, role/emphasis/icon kept
        final List<String> names = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            final Button b = answers[i];
            if (want[i] == null) { if (b != null && b.getVisibility() == View.VISIBLE) bad.add(cell + ": answer " + (i + 1) + " should not be shown"); continue; }
            if (b == null || b.getVisibility() != View.VISIBLE) { bad.add(cell + ": answer " + (i + 1) + " is not shown"); continue; }
            final String text = b.getText().toString();
            if (!want[i].equals(text)) bad.add(cell + ": answer " + (i + 1) + " reads \"" + text + "\", expected \"" + want[i] + "\"");
            if (!want[i].equals(fromResource[i])) bad.add(cell + ": answer " + (i + 1) + " resource \"" + fromResource[i] + "\" differs from the expected \"" + want[i] + "\"");
            final CharSequence description = b.getContentDescription();
            if (spoken[i] == null) { if (description != null) bad.add(cell + ": Cancel gained a description \"" + description + "\""); }
            else if (description == null || !spoken[i].equals(description.toString())) bad.add(cell + ": answer " + (i + 1) + " spoken name is \"" + description + "\", expected \"" + spoken[i] + "\"");
            final String name = description == null ? text : description.toString();
            if (!name.toLowerCase(java.util.Locale.ROOT).startsWith(text.toLowerCase(java.util.Locale.ROOT))) bad.add(cell + ": label-in-name fails: \"" + name + "\" does not start with \"" + text + "\"");
            if (NOT_IN_AN_ANSWER.matcher(text).find()) bad.add(cell + ": answer " + (i + 1) + " text carries a forbidden word: \"" + text + "\"");
            if (NOT_IN_AN_ANSWER.matcher(name).find()) bad.add(cell + ": answer " + (i + 1) + " spoken name carries a forbidden word: \"" + name + "\"");
            if (names.contains(name)) bad.add(cell + ": answer " + (i + 1) + " name \"" + name + "\" is ambiguous");
            names.add(name);
            final AccessibilityNodeInfo node = b.createAccessibilityNodeInfo();
            // Host limit: this Robolectric build leaves the node's content description empty although the view carries it (checked above on the view itself,
            // which is what the platform copies into the node on a device); the node's text and class are real.
            if (node.getText() == null || !text.equals(node.getText().toString())) bad.add(cell + ": accessibility node text differs for answer " + (i + 1));
            // Host limit: Robolectric reports every Button node (even a plain one) as not enabled and without a click action, so the node's enabled state and
            // actions are not asserted; the view's own state is, and the callbacks test performs the real clicks.
            if (!b.isClickable() || !b.isEnabled()) bad.add(cell + ": answer " + (i + 1) + " is not an enabled clickable view");
            if (b.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO) bad.add(cell + ": answer " + (i + 1) + " is hidden from accessibility");
            // whole text, no ellipsis, inside its own bounds, 48 dp (B) / 52 dp (E) target in both axes, wholly inside the window, in the pinned action panel
            final android.text.Layout layout = b.getLayout();
            if (layout == null) { bad.add(cell + ": answer " + (i + 1) + " has no layout"); continue; }
            if (layout.getLineEnd(layout.getLineCount() - 1) != text.length() || layout.getEllipsisCount(layout.getLineCount() - 1) != 0) bad.add(cell + ": answer " + (i + 1) + " text is cut");
            if (layout.getHeight() > b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1) bad.add(cell + ": answer " + (i + 1) + " lines overflow the button");
            final int min = Math.round((zorro ? 52 : 48) * density) - 1;
            if (b.getHeight() < min || b.getWidth() < Math.round(48 * density)) bad.add(cell + ": answer " + (i + 1) + " target is " + dp(b.getWidth(), density) + "x" + dp(b.getHeight(), density) + " dp");
            final int x = left(decor, b), y = top(decor, b);
            if (x < 0 || x + b.getWidth() > decor.getMeasuredWidth() + 1 || y < 0 || y + b.getHeight() > decor.getMeasuredHeight() + 1) bad.add(cell + ": answer " + (i + 1) + " is outside the window");
            if (!isInside(b, decor.findViewById(R.id.dialog_actions)) || isInside(b, scrollerOf(decor))) bad.add(cell + ": answer " + (i + 1) + " is not in the pinned action panel");
            // one word per label: it takes one line at every size (a label that breaks inside its word, hyphenated or not, is a finding)
            if (layout.getLineCount() != 1) bad.add(cell + ": answer " + (i + 1) + " \"" + text + "\" takes " + layout.getLineCount() + " lines (broken inside its word)");
            if (text.indexOf('-') >= 0 || text.indexOf('­') >= 0) bad.add(cell + ": answer " + (i + 1) + " text contains a hyphen");
            final var material = (MaterialButton) b;
            if (material.getIcon() != null && material.getIconSize() < host.getResources().getDimensionPixelSize(R.dimen.e_icon_button)) bad.add(cell + ": answer " + (i + 1) + " glyph is smaller than the design's " + host.getResources().getDimensionPixelSize(R.dimen.e_icon_button) + "px");
            rows.add(String.join("\t", cell, "answer" + (i + 1), text, name, dp(x, density) + "," + dp(y, density), dp(b.getWidth(), density) + "x" + dp(b.getHeight(), density),
                    String.valueOf(layout.getLineCount()), material.getIcon() != null ? "icon" : "-", "stroke=" + material.getStrokeWidth(),
                    "fill=" + (material.getBackgroundTintList() == null ? "none" : String.format("%08x", material.getBackgroundTintList().getDefaultColor()))));
        }
        // order: the answers keep their sequence (positive, negative, neutral) top-to-bottom / left-to-right
        long previous = Long.MIN_VALUE;
        for (Button b : answers) {
            if (b == null || b.getVisibility() != View.VISIBLE) continue;
            final long key = (long) top(decor, b) * 100000L + left(decor, b);
            if (key < previous) bad.add(cell + ": the answers changed order");
            previous = key;
        }
        // emphasis and glyphs (display only; the same as before the label change)
        final var first = (MaterialButton) answers[0];
        if (kind.choice()) {
            final var enable = (MaterialButton) answers[1];
            if (zorro) { if (first.getIcon() == null) bad.add(cell + ": Disable lost its check glyph"); if (enable.getIcon() != null) bad.add(cell + ": Enable gained a glyph"); }
            else {
                if (first.getIcon() != null) bad.add(cell + ": Clear's Disable gained a glyph");
                if (first.getBackgroundTintList().getDefaultColor() != host.getColor(R.color.b_primary)) bad.add(cell + ": Disable is no longer Clear's filled primary action");
                if (enable.getStrokeWidth() <= 0) bad.add(cell + ": Enable is no longer outlined");
                final var cancel = (MaterialButton) answers[2];
                if (cancel.getStrokeWidth() != 0 || cancel.getBackgroundTintList().getDefaultColor() != android.graphics.Color.TRANSPARENT) bad.add(cell + ": Cancel is no longer Clear's text action");
            }
        } else {
            if (zorro && first.getIcon() == null) bad.add(cell + ": Enable lost its code glyph");
            if (!zorro) {
                final var cancel = (MaterialButton) answers[1];
                if (cancel.getBackgroundTintList().getDefaultColor() != host.getColor(R.color.b_primary)) bad.add(cell + ": Clear's safe Cancel is no longer the filled action");
                if (first.getStrokeWidth() <= 0) bad.add(cell + ": Clear's Enable is no longer outlined");
            }
        }

        // ---- the compact first screen: exactly the approved lead (risk and recommendation) and the Details link; the recommendation once; no long prose; nothing spoken twice
        final TextView title = decor.findViewById(R.id.alertTitle);
        final String wantTitle = host.getResources().getConfiguration().screenWidthDp <= 360 ? "JavaScript" : kind.choice() ? (kind.i2p() ? TITLE_I2P : TITLE_TOR).get(loc) : ENABLE_JS.get(loc);
        if (title == null || !wantTitle.equals(title.getText().toString())) bad.add(cell + ": title is \"" + (title == null ? null : title.getText()) + "\", expected \"" + wantTitle + "\"");
        final android.view.ViewGroup scroll = scrollerOf(decor);
        final View actions = decor.findViewById(R.id.dialog_actions);
        final List<TextView> texts = new ArrayList<>();
        collectTexts(decor, texts);
        final List<String> drawn = new ArrayList<>();
        for (TextView t : texts) if (t != title && !(t instanceof Button)) drawn.add(plain(t));
        final String visible = String.join("\n", drawn);
        final String rec = REC.get(loc), risk = risk(loc, kind), details = DETAILS.get(loc);
        if (!rec.equals(host.getString(R.string.js_compact_recommend))) bad.add(cell + ": the compact recommendation resource is not the expected sentence");
        if (!risk.equals(host.getString(riskRes(kind)))) bad.add(cell + ": the compact risk resource is not the expected sentence");
        if (!details.equals(host.getString(R.string.js_details))) bad.add(cell + ": the Details resource is not the expected label");
        if (count(Pattern.compile(Pattern.quote(rec)), visible) != 1) bad.add(cell + ": the recommendation sentence is not shown exactly once in the lead");
        final int stems = count(RECOMMEND, visible);
        if (stems != 1) bad.add(cell + ": " + stems + " recommendation words are visible (expected exactly 1)");
        if (!visible.contains(risk)) bad.add(cell + ": the compact risk is not shown");
        for (String sentence : longSentences(loc, kind)) if (visible.contains(sentence)) bad.add(cell + ": the long text is drawn on the first screen: " + sentence);
        final List<String> wantDrawn = firstScreen(host, loc, kind, zorro);
        if (!wantDrawn.equals(drawn)) bad.add(cell + ": the first screen draws " + drawn + ", expected the compact lead " + wantDrawn);
        spokenTwice(cell, decor, loc, kind, bad);
        final TextView recView = sentenceView(texts, rec), riskView = sentenceView(texts, risk);
        TextView link = null;
        if (!(decor.findViewById(R.id.consent_details) instanceof TextView l) || !shown(l, decor) || !plain(l).endsWith(details)) bad.add(cell + ": the Details link is not shown");
        else {
            link = l;
            if (!l.isClickable() || !l.isEnabled() || !l.isFocusable() || !l.hasOnClickListeners()) bad.add(cell + ": the Details link is not an enabled, focusable, clickable view");
            final AccessibilityNodeInfo node = l.createAccessibilityNodeInfo();
            if (node.getClassName() == null || !Button.class.getName().contentEquals(node.getClassName())) bad.add(cell + ": the Details link is not read as a button (" + node.getClassName() + ")");
            if (node.getText() == null || !plain(l).equals(node.getText().toString())) bad.add(cell + ": the Details link's accessibility text differs");
            if (l.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO) bad.add(cell + ": the Details link is hidden from accessibility");
            if (l.getHeight() < Math.round(48 * density) - 1 || l.getWidth() < Math.round(48 * density) - 1) bad.add(cell + ": the Details target is " + dp(l.getWidth(), density) + "x" + dp(l.getHeight(), density) + " dp");
            if (scroll == null || !isInside(l, scroll) || isInside(l, actions)) bad.add(cell + ": the Details link is not in the scrolling body");
            if (recView != null && (recView.isClickable() || recView.hasOnClickListeners() || recView instanceof Button)) bad.add(cell + ": recommendation became a button");
            if (!details.equals(plain(l))) bad.add(cell + ": Details button contains more than its short label");
            if (recView != null && top(decor, l) < top(decor, recView) + recView.getHeight()) bad.add(cell + ": Details is not below the introduction");
            if (RECOMMEND.matcher(plain(l)).find()) bad.add(cell + ": recommendation is on the Details button");
        }

        // ---- each design's own structure, at every size: Clear's glyph above the title, Zorro's scope label above the title, the answers pinned outside the scrolling body,
        // and Clear's short warning box directly above the confirm action (or, where the window leaves no room for it, at the end of the body, directly above the pinned answers)
        final View icon = decor.findViewById(android.R.id.icon);
        final View label = decor.findViewById(R.id.consent_choice_label);
        if (!zorro) {
            if (!(icon instanceof android.widget.ImageView glyph) || glyph.getDrawable() == null || !shown(icon, decor)) bad.add(cell + ": Clear's glyph above the title is not shown");
            else if (title == null) bad.add(cell + ": Clear has no title");
            else if (host.getResources().getConfiguration().screenWidthDp > 360 && top(decor, icon) + icon.getHeight() > top(decor, title)) bad.add(cell + ": Clear's glyph is not above the title");
            else if (host.getResources().getConfiguration().screenWidthDp <= 360 && icon.getRight() > title.getLeft()) bad.add(cell + ": compact Clear glyph overlaps its title");
            if (label == null || !shown(label, decor)) bad.add(cell + ": Clear is missing its viewer-only scope");
        } else {
            if (label == null || !shown(label, decor)) bad.add(cell + ": Zorro's scope label is not shown");
            else if (title == null || top(decor, label) + label.getHeight() > top(decor, title)) bad.add(cell + ": Zorro's scope label is not above the title");
            if (icon instanceof android.widget.ImageView glyph && glyph.getDrawable() != null && shown(icon, decor)) bad.add(cell + ": Zorro draws a glyph above the title");
        }
        if (actions == null || scroll == null || isInside(actions, scroll)) bad.add(cell + ": the answers are not pinned outside the scrolling body");
        final View banner = decor.findViewById(R.id.consent_warning);
        String bannerPlace = "-";
        if (!zorro && kind.priv()) {
            if (banner == null || !shown(banner, decor)) bad.add(cell + ": Clear's warning banner is missing");
            else {
                if (riskView == null || !isInside(riskView, banner)) bad.add(cell + ": Clear's warning banner does not hold the risk");
                if (actions != null && isInside(banner, actions)) {
                    bannerPlace = "pinned";
                    final int gap = top(decor, answers[0]) - (top(decor, banner) + banner.getHeight());
                    if (gap < 0 || gap > Math.round(32 * density)) bad.add(cell + ": Clear's pinned banner is not directly above the confirm action (gap " + dp(gap, density) + "dp)");
                } else if (isInside(banner, scroll)) { bannerPlace = "end-of-body"; bad.add(cell + ": Clear warning is not pinned"); }
                else bad.add(cell + ": Clear's banner is neither pinned above the answers nor at the end of the body");
            }
        } else if (banner != null && shown(banner, decor)) bad.add(cell + ": a warning banner is drawn where the design has none");

        // ---- whole words: in Russian no text of the dialog (label, title, lead, link, banner) ends a line inside a word, hyphenated or not; other locales are recorded
        for (TextView t : texts) {
            if (t instanceof Button) continue;
            final String broken = brokenWord(t);
            if (broken == null) continue;
            final String excerpt = abbreviate(t.getText().toString());
            if (loc.equals("ru")) bad.add(cell + ": \"" + excerpt + "\" breaks the word \"" + broken + "\" at a line end");
            else rows.add(String.join("\t", cell, "word-break", broken, excerpt));
        }

        // ---- reachability (positive scroll)
        if (scroll == null || scroll.getChildCount() == 0 || scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom() <= 0) { bad.add(cell + ": no scrolling body viewport"); return bad; }
        final View content = scroll.getChildAt(0);
        final int viewport = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
        for (TextView t : texts) {
            if (t == title || t instanceof Button || t.getLayout() == null || t.getText().length() == 0 || !isInside(t, scroll)) continue;
            final android.text.Layout lay = t.getLayout();
            int tallest = 0;
            for (int line = 0; line < lay.getLineCount(); line++) tallest = Math.max(tallest, lay.getLineBottom(line) - lay.getLineTop(line));
            final int y = offsetIn(content, t);
            if (viewport < tallest) bad.add(cell + ": a text line (" + tallest + "px) is taller than the " + viewport + "px viewport");
            if (y < 0 || y + t.getHeight() > content.getHeight() + 1) bad.add(cell + ": a body text lies outside the scrolling content");
        }
        // every answer is wholly visible, pinned in the window
        for (int i = 0; i < 3; i++) {
            if (answers[i] == null || answers[i].getVisibility() != View.VISIBLE) continue;
            final int[] seen = visible(decor, answers[i], 0, answers[i].getHeight(), 0);
            if (seen[1] - seen[0] != answers[i].getHeight() || answers[i].getHeight() <= 0) bad.add(cell + ": answer " + (i + 1) + " is not wholly visible (" + (seen[1] - seen[0]) + " of " + answers[i].getHeight() + "px)");
        }

        // ---- the first frame (scroll position 0): every line of the recommendation, of the risk and of the Details link inside the visible viewport, not behind the
        // fading edge, a pinned panel or the window. Required in EVERY profile, 320x480dp at 200% included; a cell that does not show all of it is a finding.
        final int fade = scroll instanceof android.widget.ScrollView sv && sv.canScrollVertically(1) ? scroll.getVerticalFadingEdgeLength() : 0;
        final int[][] riskRect = riskView == null ? null : textRect(decor, riskView, risk, scroll, fade);
        final int[][] recRect = recView == null ? null : textRect(decor, recView, rec, scroll, fade);
        final int[][] linkRect = link == null ? null : textRect(decor, link, details, scroll, fade);
        if (riskRect == null) bad.add(cell + ": the risk is not on the screen");
        else if (!whollyVisible(riskRect)) bad.add(cell + ": first frame: the risk is clipped or hidden (lines " + riskRect[0][0] + ".." + riskRect[0][1] + "px, visible " + riskRect[1][0] + ".." + riskRect[1][1] + "px)");
        if (recRect == null) bad.add(cell + ": the recommendation is not on the screen");
        else if (!whollyVisible(recRect)) bad.add(cell + ": first frame: the recommendation is clipped or hidden (lines " + recRect[0][0] + ".." + recRect[0][1] + "px, visible " + recRect[1][0] + ".." + recRect[1][1] + "px)");
        if (linkRect != null && !whollyVisible(linkRect)) bad.add(cell + ": first frame: the Details link is clipped or hidden (lines " + linkRect[0][0] + ".." + linkRect[0][1] + "px, visible " + linkRect[1][0] + ".." + linkRect[1][1] + "px)");
        final int[] port = visible(decor, scroll, 0, scroll.getHeight(), 0);
        int lowest = port[0];
        if (recRect != null && isInside(recView, scroll)) lowest = Math.max(lowest, recRect[0][1]);
        if (riskRect != null && isInside(riskView, scroll)) lowest = Math.max(lowest, riskRect[0][1]);
        if (linkRect != null && isInside(link, scroll)) lowest = Math.max(lowest, linkRect[0][1]);
        final int needed = lowest - port[0] + fade, available = port[1] - port[0];
        rows.add(String.join("\t", cell, "frame", "banner=" + bannerPlace, "viewport=" + dp(available, density) + "dp@" + dp(port[0], density), "fade=" + dp(fade, density) + "dp",
                "risk=" + rectText(riskRect, density), "rec=" + rectText(recRect, density), "details=" + rectText(linkRect, density), "needed=" + dp(needed, density) + "dp",
                "short=" + dp(Math.max(0, needed - available), density) + "dp", "pinned=" + (actions == null ? 0 : dp(actions.getHeight(), density)) + "dp",
                "content=" + dp(content.getHeight(), density) + "dp", "window=" + dp(decor.getMeasuredWidth(), density) + "x" + dp(decor.getMeasuredHeight(), density) + "dp"));
        // the measured place of every element of the first screen (decor dp, top..bottom), for the handoff
        final View labelRow = label == null ? null : (View) label.getParent();
        rows.add(String.join("\t", cell, "elements", "label=" + span(decor, labelRow, density), "glyph=" + span(decor, icon != null && shown(icon, decor) ? icon : null, density),
                "title=" + span(decor, title, density) + "/" + (title == null ? 0 : title.getLineCount()) + "l", "lead=" + span(decor, recView, density) + "/" + (recView == null ? 0 : recView.getLineCount()) + "l",
                "details=" + span(decor, link, density), "banner=" + span(decor, banner != null && shown(banner, decor) ? banner : null, density) + "@" + bannerPlace,
                "actions=" + span(decor, actions, density), "scroll=" + span(decor, scroll, density), "window=" + dp(decor.getMeasuredHeight(), density)));
        return bad;
    }

    /** No view other than an answer carries a spoken description that repeats a drawn paragraph or the long text: each paragraph is read once, from its own text. */
    static void spokenTwice(String cell, View view, String loc, Kind kind, List<String> bad) {
        if (view.getVisibility() != View.VISIBLE) return;
        final CharSequence description = view.getContentDescription();
        if (!(view instanceof Button) && description != null && description.length() > 0) {
            final String said = description.toString();
            boolean repeats = said.contains(REC.get(loc)) || said.contains(risk(loc, kind));
            for (String sentence : longSentences(loc, kind)) repeats |= said.contains(sentence);
            if (repeats) bad.add(cell + ": a paragraph is spoken twice (a " + view.getClass().getSimpleName() + " describes \"" + abbreviate(said) + "\")");
        }
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) spokenTwice(cell, group.getChildAt(i), loc, kind, bad);
    }

    // ---------------------------------------------------------------- the disclosure checker (a real click on the visible link)
    /**
     * Clicks the visible Details link of a shown, laid-out dialog as a user would. It must open a separate dialog over the still pending one with the complete
     * canonical text (the unchanged warning; natively the recommendation, the explanation and a private viewer's warning), the recommendation once, one pinned OK
     * and whole Russian words; it must run no listener of the pending dialog; OK must close it back to the same pending dialog. Reopened, it must close with that
     * dialog (a decision, or WebActivity's dismissal on pause), and the link of a closed dialog must open nothing. Ends with the pending dialog dismissed.
     */
    static List<String> details(String cell, AppearanceActivity host, AlertDialog dialog, Kind kind, boolean zorro, String loc, int w, int h, StringBuilder rec, List<String> rows, File png) {
        final List<String> bad = new ArrayList<>();
        final float density = host.getResources().getDisplayMetrics().density;
        final View link = dialog.getWindow().getDecorView().findViewById(R.id.consent_details);
        final String recorded = rec.toString();
        final android.app.Dialog opened = clickDetails(link, dialog);
        if (!rec.toString().equals(recorded)) bad.add(cell + ": Details ran a listener of the pending dialog (\"" + rec.substring(recorded.length()) + "\")");
        if (!dialog.isShowing()) bad.add(cell + ": the pending dialog is no longer shown after Details");
        if (opened == null) { bad.add(cell + ": Details did not open a dialog"); if (dialog.isShowing()) dialog.dismiss(); return bad; }
        try {
            if (!(opened instanceof AlertDialog shownDetails)) { bad.add(cell + ": Details is not an alert dialog"); return bad; }
            final View dd = shownDetails.getWindow().getDecorView();
            layout(dd, w, h);
            final TextView title = dd.findViewById(R.id.alertTitle);
            final String wantTitle = kind.choice() ? (kind.i2p() ? TITLE_I2P : TITLE_TOR).get(loc) : ENABLE_JS.get(loc);
            if (title == null || !wantTitle.equals(title.getText().toString())) bad.add(cell + ": Details title is \"" + (title == null ? null : title.getText()) + "\", expected \"" + wantTitle + "\"");
            final TextView message = dd.findViewById(android.R.id.message);
            final String want = full(loc, kind);
            if (message == null || !shown(message, dd) || !want.equals(plain(message))) bad.add(cell + ": Details text is not the complete canonical text (\"" + (message == null ? null : abbreviate(plain(message))) + "\")");
            if (kind.priv() && !host.getString(kind.i2p() ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning).equals(whole(loc, kind))) bad.add(cell + ": the warning resource is not the expected full copy");
            if (!kind.choice() && !host.getString(R.string.native_forms_javascript_explanation).equals(EXPLANATION.get(loc))) bad.add(cell + ": the explanation resource is not the expected full copy");
            if (!kind.choice() && !host.getString(kind.i2p() ? R.string.js_recommend_i2p : R.string.js_recommend).equals(warning(loc, kind)[1])) bad.add(cell + ": the recommendation resource is not the expected sentence");
            final List<TextView> texts = new ArrayList<>();
            collectTexts(dd, texts);
            final StringBuilder joined = new StringBuilder();
            for (TextView t : texts) if (t != title && !(t instanceof Button)) joined.append(plain(t)).append('\n');
            final String visible = joined.toString();
            for (String sentence : want.split("(?<=[.!?])\\s+")) if (!visible.contains(sentence.trim())) bad.add(cell + ": Details misses the sentence: " + sentence);
            final int stems = count(RECOMMEND, visible);
            if (stems != 1) bad.add(cell + ": " + stems + " recommendation words are visible in Details (expected exactly 1)");
            // one OK, pinned outside the scrolling text, a whole target in the window; no second answer
            final Button ok = dd.findViewById(android.R.id.button1);
            final android.view.ViewGroup scroll = scrollerOf(dd);
            if (ok == null || !shown(ok, dd) || !host.getString(android.R.string.ok).equals(ok.getText().toString())) bad.add(cell + ": Details has no shown OK");
            else {
                if (NOT_IN_AN_ANSWER.matcher(ok.getText()).find()) bad.add(cell + ": Details' OK carries a forbidden word");
                if (ok.getHeight() < Math.round((zorro ? 52 : 48) * density) - 1 || ok.getWidth() < Math.round(48 * density)) bad.add(cell + ": Details' OK target is " + dp(ok.getWidth(), density) + "x" + dp(ok.getHeight(), density) + " dp");
                if (!isInside(ok, dd.findViewById(R.id.dialog_actions)) || scroll == null || isInside(ok, scroll)) bad.add(cell + ": Details' OK is not pinned outside its scrolling text");
                final int[] seen = visible(dd, ok, 0, ok.getHeight(), 0);
                if (seen[1] - seen[0] != ok.getHeight()) bad.add(cell + ": Details' OK is not wholly visible");
            }
            for (int id : new int[] {android.R.id.button2, android.R.id.button3}) if (dd.findViewById(id) instanceof Button other && other.getVisibility() == View.VISIBLE) bad.add(cell + ": Details shows a second answer");
            // the whole text is reachable by scrolling: inside the scrolling content, no line taller than the viewport
            if (scroll == null || scroll.getChildCount() == 0) bad.add(cell + ": Details has no scrolling text");
            else if (message != null && message.getLayout() != null) {
                final View content = scroll.getChildAt(0);
                final int viewport = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
                final int y = offsetIn(content, message);
                if (!isInside(message, scroll) || y < 0 || y + message.getHeight() > content.getHeight() + 1) bad.add(cell + ": Details text lies outside its scrolling content");
                if (message.getLayout().getLineEnd(message.getLineCount() - 1) != message.getText().length() || message.getHeight() < message.getLayout().getLineBottom(message.getLineCount() - 1)) bad.add(cell + ": Details text is not laid out whole");
                for (int line = 0; line < message.getLineCount(); line++) if (message.getLayout().getLineBottom(line) - message.getLayout().getLineTop(line) > viewport) bad.add(cell + ": a Details line is taller than its viewport");
                rows.add(String.join("\t", cell, "details", "content=" + dp(content.getHeight(), density) + "dp", "viewport=" + dp(viewport, density) + "dp", "lines=" + message.getLineCount(),
                        "pinned=" + dp(dd.findViewById(R.id.dialog_actions).getHeight(), density) + "dp", "window=" + dp(dd.getMeasuredHeight(), density) + "dp"));
            }
            for (TextView t : texts) {
                if (t instanceof Button) continue;
                final String broken = brokenWord(t);
                if (broken == null) continue;
                if (loc.equals("ru")) bad.add(cell + ": Details: \"" + abbreviate(t.getText().toString()) + "\" breaks the word \"" + broken + "\" at a line end");
                else rows.add(String.join("\t", cell, "details-word-break", broken, abbreviate(t.getText().toString())));
            }
            if (png != null) render(host, dd, w, h, png);
            // OK closes Details and returns to the same pending dialog; nothing of it ran
            if (ok != null) { ok.performClick(); ShadowLooper.idleMainLooper(); }
            if (shownDetails.isShowing()) bad.add(cell + ": OK did not close Details");
            if (!dialog.isShowing()) bad.add(cell + ": closing Details closed the pending dialog");
            if (!rec.toString().equals(recorded)) bad.add(cell + ": closing Details ran a listener of the pending dialog (\"" + rec.substring(recorded.length()) + "\")");
        } finally { if (opened.isShowing()) opened.dismiss(); }
        // a reopened Details closes with its pending dialog; the link of a closed dialog opens nothing
        final android.app.Dialog again = dialog.isShowing() ? clickDetails(link, dialog) : null;
        dialog.dismiss();
        ShadowLooper.idleMainLooper();
        if (again != null && again.isShowing()) { bad.add(cell + ": Details outlived its pending dialog"); again.dismiss(); }
        final android.app.Dialog stale = clickDetails(link, dialog);
        if (stale != null) { bad.add(cell + ": the Details link of a closed dialog opened a dialog"); if (stale.isShowing()) stale.dismiss(); }
        if (!rec.toString().equals(recorded)) bad.add(cell + ": Details ran a listener of the pending dialog (\"" + rec.substring(recorded.length()) + "\")");
        return bad;
    }

    /** Clicks {@code link} and returns the dialog that click showed (not {@code pending}, not the one shown before), or null when none opened. */
    static android.app.Dialog clickDetails(View link, AlertDialog pending) {
        if (link == null) return null;
        final android.app.Dialog before = ShadowDialog.getLatestDialog();
        link.performClick();
        ShadowLooper.idleMainLooper();
        final android.app.Dialog after = ShadowDialog.getLatestDialog();
        return after == null || after == before || after == pending || !after.isShowing() ? null : after;
    }

    /** Back on Details returns to the same pending dialog, which still decides with its own answer; a second tap while Details is open opens nothing more. */
    static List<String> lifecycle(AppearanceActivity host, Kind kind, String cell) {
        final List<String> bad = new ArrayList<>();
        final StringBuilder rec = new StringBuilder();
        final AlertDialog dialog = show(host, kind, rec, false);
        final View link = dialog.findViewById(R.id.consent_details);
        final android.app.Dialog details = clickDetails(link, dialog);
        if (details == null) { bad.add(cell + ": Details did not open a dialog"); dialog.dismiss(); return bad; }
        if (clickDetails(link, dialog) != null) bad.add(cell + ": a second tap opened a second Details");
        details.onBackPressed();
        ShadowLooper.idleMainLooper();
        if (details.isShowing()) { bad.add(cell + ": Back did not close Details"); details.dismiss(); }
        if (!dialog.isShowing()) bad.add(cell + ": Back on Details closed the pending dialog");
        if (rec.length() != 0) bad.add(cell + ": Back on Details recorded \"" + rec + "\"");
        final Button first = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        if (first == null || !first.performClick()) bad.add(cell + ": the pending dialog's first answer is not clickable after Details");
        ShadowLooper.idleMainLooper();
        final String expected = kind.choice() ? "keepOff/-1;" : "enable/-1;";
        if (!expected.equals(rec.toString())) bad.add(cell + ": after Details the pending answer recorded \"" + rec + "\", expected \"" + expected + "\"");
        if (dialog.isShowing()) dialog.dismiss();
        return bad;
    }

    /** {first line top, last line bottom} (decor y) of {@code sentence} inside {@code view}, and its visible part (see {@link #visible}). Null when the view does not hold it. */
    static int[][] textRect(View decor, TextView view, String sentence, android.view.ViewGroup scroll, int fade) {
        final String all = plain(view);
        final int at = all.indexOf(sentence);
        if (at < 0 || view.getLayout() == null) return null;
        final android.text.Layout lay = view.getLayout();
        // (the total top padding includes the vertical-gravity offset of a text centred in a taller target, such as the 48dp Details link)
        final int top = lay.getLineTop(lay.getLineForOffset(at)) + view.getTotalPaddingTop(), bottom = lay.getLineBottom(lay.getLineForOffset(at + sentence.length() - 1)) + view.getTotalPaddingTop();
        final int[] seen = visible(decor, view, top, bottom, isInside(view, scroll) ? fade : 0);
        final int origin = top(decor, view); // decor y of the lines before any clipping: the view's own y (scroll offsets included by top()) plus the line offsets
        return new int[][] {{origin + top, origin + bottom}, {seen[0], seen[1]}};
    }

    /** The word around the first line end that falls inside a word (between two letters or digits, hyphenated or not); null when every line ends between words. */
    static String brokenWord(TextView t) {
        final android.text.Layout lay = t.getLayout();
        if (lay == null) return null;
        final CharSequence c = t.getText();
        for (int line = 0; line < lay.getLineCount() - 1; line++) {
            final int end = lay.getLineEnd(line);
            if (end <= 0 || end >= c.length() || !Character.isLetterOrDigit(c.charAt(end - 1)) || !Character.isLetterOrDigit(c.charAt(end))) continue;
            int from = end, to = end;
            while (from > 0 && !Character.isWhitespace(c.charAt(from - 1))) from--;
            while (to < c.length() && !Character.isWhitespace(c.charAt(to))) to++;
            return c.subSequence(from, end) + "|" + c.subSequence(end, to);
        }
        return null;
    }

    /** Whether {@code view} and every ancestor up to {@code root} are visible, with a height. */
    static boolean shown(View view, View root) {
        if (view.getHeight() <= 0) return false;
        for (View v = view; v != null && v != root; v = v.getParent() instanceof View parent ? parent : null) if (v.getVisibility() != View.VISIBLE) return false;
        return true;
    }

    /** The first visible non-button, non-title text holding {@code sentence}. */
    static TextView sentenceView(List<TextView> texts, String sentence) {
        for (TextView t : texts) if (!(t instanceof Button) && t.getId() != R.id.alertTitle && plain(t).contains(sentence)) return t;
        return null;
    }

    static boolean whollyVisible(int[][] r) { return r[0][1] > r[0][0] && r[1][0] == r[0][0] && r[1][1] == r[0][1]; }
    static String rectText(int[][] r, float density) { return r == null ? "none" : dp(r[0][0], density) + ".." + dp(r[0][1], density) + "dp visible " + dp(r[1][0], density) + ".." + dp(r[1][1], density) + "dp"; }
    static String span(View decor, View view, float density) { return view == null ? "-" : dp(top(decor, view), density) + ".." + dp(top(decor, view) + view.getHeight(), density) + "dp(" + dp(view.getHeight(), density) + ")"; }

    /**
     * The part of {@code [y0, y1]} (view coordinates) of {@code view} that is visible in the window, as decor y: the rectangle moved into decor coordinates (the scroll offsets of
     * every ancestor included) and cut by the window and by each ancestor scroller's padded viewport ({@code fade} px less at the bottom of the nearest one).
     */
    static int[] visible(View decor, View view, int y0, int y1, int fade) {
        final int origin = top(decor, view);
        int lo = origin + y0, hi = origin + y1;
        lo = Math.max(lo, 0); hi = Math.min(hi, decor.getMeasuredHeight());
        boolean first = true;
        for (android.view.ViewParent parent = view.getParent(); parent instanceof View v; parent = v.getParent()) {
            if (v == decor) break;
            if (v instanceof android.widget.ScrollView || v instanceof androidx.core.widget.NestedScrollView) {
                final int viewTop = top(decor, v);
                lo = Math.max(lo, viewTop + v.getPaddingTop());
                hi = Math.min(hi, viewTop + v.getHeight() - v.getPaddingBottom() - (first ? fade : 0));
                first = false;
            }
        }
        return new int[] {lo, Math.max(lo, hi)};
    }

    // ---------------------------------------------------------------- callbacks (semantic mapping of each answer)
    static List<String> callbacks(AppearanceActivity host, Kind kind, boolean swap, String cell) {
        final List<String> bad = new ArrayList<>();
        final String[][] expect = kind.choice()
                ? new String[][] {{"1", "keepOff/-1;"}, {"2", "turnOn/-2;"}, {"3", "cancel/-3;"}}
                : new String[][] {{"1", "enable/-1;"}, {"2", ""}};
        for (String[] e : expect) {
            final StringBuilder rec = new StringBuilder();
            final AlertDialog dialog = show(host, kind, rec, swap);
            final Button button = dialog.findViewById(e[0].equals("1") ? android.R.id.button1 : e[0].equals("2") ? android.R.id.button2 : android.R.id.button3);
            if (!button.performClick()) bad.add(cell + ": answer " + e[0] + " is not clickable");
            ShadowLooper.idleMainLooper();
            if (!rec.toString().equals(e[1])) bad.add(cell + ": answer " + e[0] + " recorded \"" + rec + "\", expected \"" + e[1] + "\"");
            if (dialog.isShowing()) bad.add(cell + ": answer " + e[0] + " left the dialog showing");
            dialog.dismiss();
        }
        if (kind.choice()) {
            final StringBuilder rec = new StringBuilder();
            final AlertDialog dialog = show(host, kind, rec, swap);
            dialog.cancel();
            ShadowLooper.idleMainLooper();
            if (!rec.toString().equals("onCancel;")) bad.add(cell + ": Back/outside recorded \"" + rec + "\", expected the cancel callback");
        }
        return bad;
    }

    // ---------------------------------------------------------------- tests
    @Test public void ownerResponsiveEnglish() throws Exception { run("en", false); }
    @Test public void ownerResponsiveCzech() throws Exception { run("cs", false); }
    @Test public void ownerResponsiveSpanish() throws Exception { run("es", false); }
    @Test public void ownerResponsiveRussian() throws Exception { run("ru", false); }

    @Test public void ownerCompactRussian() throws Exception { ownerCompact("ru"); }
    @Test public void ownerCompactSpanish() throws Exception { ownerCompact("es"); }
    @Test public void ownerCompactCzech() throws Exception { ownerCompact("cs"); }
    @Test public void ownerCompactProbe() throws Exception { ownerCompact("en"); }
    private void ownerCompact(String locale) throws Exception {
        System.setProperty("p054.profile", "compact-200");
        try { run(locale, false); } finally { System.clearProperty("p054.profile"); }
    }

    @Test public void jsDialogsEnglish() throws Exception { run("en"); }
    @Test public void jsDialogsCzech() throws Exception { run("cs"); }
    @Test public void jsDialogsSpanish() throws Exception { run("es"); }
    @Test public void jsDialogsRussian() throws Exception { run("ru"); }

    private void run(String loc) throws Exception { run(loc, true); }
    private void run(String loc, boolean controlsEnabled) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/js-dialog-choice");
        assertTrue(output.isDirectory() || output.mkdirs());
        final List<String> rows = new ArrayList<>(), findings = new ArrayList<>(), controls = new ArrayList<>();
        int cells = 0;
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, loc));
        for (Profile p : PROFILES) {
            if (System.getProperty("p054.profile") != null && !p.name().equals(System.getProperty("p054.profile"))) continue;
            RuntimeEnvironment.setQualifiers(loc + "-w" + p.w() + "dp-h" + p.h() + "dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(p.font());
            for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                final var selected = Appearance.defaults().select(skin).mode(mode);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
                controller.setup();
                try {
                    final AppearanceActivity host = controller.get();
                    final boolean zorro = skin == Appearance.Skin.ZORRO;
                    assertEquals(p.font(), host.getResources().getConfiguration().fontScale, 0.001f);
                    assertEquals(loc, host.getResources().getConfiguration().getLocales().get(0).getLanguage());
                    final float density = host.getResources().getDisplayMetrics().density;
                    final int w = Math.round(p.w() * density), h = Math.round(p.h() * density);
                    for (Kind kind : Kind.values()) {
                        final String cell = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + loc + "-" + p.name() + "-" + kind.name().toLowerCase();
                        final StringBuilder rec = new StringBuilder();
                        final AlertDialog dialog = show(host, kind, rec, false);
                        final View decor = dialog.getWindow().getDecorView();
                        layout(decor, w, h);
                        findings.addAll(check(cell, host, dialog, kind, zorro, loc, w, h, rows));
                        render(host, decor, w, h, new File(output, cell + ".png"));
                        // the connected disclosure in the same cell: the real Details the visible link opens (it ends with the pending dialog dismissed)
                        findings.addAll(details(cell, host, dialog, kind, zorro, loc, w, h, rec, rows, new File(output, cell + "-details.png")));
                        if (dialog.isShowing()) dialog.dismiss();
                        ShadowDialog.reset();
                        cells++;
                    }
                    if (controlsEnabled && p.name().equals("phone-100") && mode == Appearance.Mode.LIGHT) {
                        for (Kind kind : Kind.values()) findings.addAll(callbacks(host, kind, false, skin + "-" + loc + "-" + kind + "-callbacks"));
                        for (Kind kind : Kind.values()) findings.addAll(lifecycle(host, kind, skin + "-" + loc + "-" + kind + "-details-lifecycle"));
                        controls.addAll(negativeControls(host, zorro, loc, skin + "-" + loc, w, h));
                    }
                    if (controlsEnabled && p.name().equals("compact-200") && mode == Appearance.Mode.LIGHT) controls.addAll(negativeControls(host, zorro, loc, skin + "-" + loc + "-compact-200", w, h));
                } finally { controller.pause().stop().destroy(); ShadowDialog.reset(); }
            }
        }
        assertEquals((System.getProperty("p054.profile") == null ? PROFILES.length : 1) * 2 * 2 * Kind.values().length, cells);
        Files.write(new File(output, "rows-" + loc + ".tsv").toPath(), rows, StandardCharsets.UTF_8);
        Files.write(new File(output, "negative-controls-" + loc + ".txt").toPath(), controls, StandardCharsets.UTF_8);
        Files.write(new File(output, "findings-" + loc + ".txt").toPath(), findings, StandardCharsets.UTF_8);
        final List<String> missed = new ArrayList<>();
        for (String control : controls) if (control.contains("\tcaught=false\t")) missed.add(control);
        assertTrue("negative controls not caught for their intended reason (" + missed.size() + "): " + missed.subList(0, Math.min(10, missed.size())), missed.isEmpty());
        assertTrue("JavaScript dialog findings (" + findings.size() + "): " + findings.subList(0, Math.min(30, findings.size())), findings.isEmpty());
    }

    /**
     * The same checkers and callback test on deliberately wrong dialogs: each must be reported for its intended reason. Returns one line per control (caught=true/false);
     * {@link #run} fails when one is not caught, after writing the evidence. (Where the unmodified dialog itself already fails the first frame, as measured at
     * 320x480dp/200%, the first-frame controls are caught but do not discriminate.)
     */
    private List<String> negativeControls(AppearanceActivity host, boolean zorro, String loc, String label, int w, int h) {
        final List<String> out = new ArrayList<>();
        final float density = host.getResources().getDisplayMetrics().density;
        final String[] names = {"old-keep-off-recommended-label", "old-continue-label", "recommendation-in-answer-name", "no-recommendation-in-lead", "duplicated-recommendation",
                "label-not-in-name", "swapped-callbacks", "risk-removed", "undersized-answer", "recommendation-below-first-frame", "risk-below-first-frame",
                "risk-hidden", "answer-word-broken", "paragraph-spoken-twice", "answer-glyph-removed", "clear-glyph-hidden", "zorro-label-below-body", "answers-unpinned",
                "ru-text-word-broken", "clear-banner-away-from-confirm", "long-prose-on-first-screen", "details-link-missing", "details-link-not-a-button",
                "details-link-undersized", "details-text-altered", "details-resolves-the-choice", "details-unreachable", "details-recommendation-twice", "details-outlives-its-dialog"};
        final String[] intended = {" reads \"", " reads \"", "spoken name is", "recommendation sentence is not shown exactly once", "recommendation sentence is not shown exactly once",
                "spoken name is", "recorded \"", "the compact risk is not shown", "target is", "first frame: the recommendation is clipped or hidden", "first frame: the risk is clipped or hidden",
                "the risk is not on the screen|the risk is clipped or hidden", "lines (broken inside its word)", "is spoken twice", "lost its",
                "glyph above the title is not shown", "scope label is not above the title", "not pinned outside the scrolling body", "at a line end",
                "Clear warning is not pinned|banner is neither pinned above the answers nor at the end of the body", "the long text is drawn on the first screen", "the Details link is not shown",
                "is not read as a button", "the Details target is", "Details text is not the complete canonical text", "Details ran a listener of the pending dialog",
                "Details did not open a dialog", "recommendation words are visible in Details", "Details outlived its pending dialog"};
        final boolean[] choiceOnly = new boolean[names.length];
        for (int control : new int[] {0, 1, 2, 5, 6, 8}) choiceOnly[control] = true;
        for (final Kind kind : new Kind[] {Kind.TOR_CHOICE, Kind.NATIVE_TOR}) {
            final String rec = REC.get(loc), risk = risk(loc, kind), whole = whole(loc, kind), full = full(loc, kind);
            final CharSequence titleText = kind.choice() ? TITLE_TOR.get(loc) : ENABLE_JS.get(loc);
            for (int control = 0; control < names.length; control++) {
                if (choiceOnly[control] && !kind.choice()) continue;
                if (control == 14 && !zorro) continue; // only Zorro's answers carry a glyph (Clear's Disable is a filled text pill)
                if ((control == 15 || control == 19) && zorro) continue; // Clear's glyph and banner
                if (control == 16 && !zorro) continue; // Zorro's label
                if (control == 18 && !loc.equals("ru")) continue; // the whole-word rule is required in Russian, recorded elsewhere
                final List<String> bad;
                if (control == 6) bad = callbacks(host, Kind.TOR_CHOICE, true, label + "-control");
                else {
                    // 3, 4, 7 and 20 edit the content the production decoration is built from; 9-11, 13 and 19 move or hide views of the final arrangement without measuring
                    // again (19 first detaches the column's banner rule, which would put a moved banner back); 24-28 replace what the link's click does; the rest change the
                    // dialog and measure again
                    final java.util.function.Consumer<AlertDialog> edit = switch (control) {
                        case 3 -> d -> { final TextView t = findText(d.getWindow().getDecorView(), rec); t.setText(plain(t).replace(rec, "").trim()); };
                        case 4 -> d -> { final TextView t = findText(d.getWindow().getDecorView(), rec); t.setText(t.getText() + " " + rec); };
                        case 7 -> d -> { final TextView t = findText(d.getWindow().getDecorView(), risk); t.setText(plain(t).replace(risk, "").trim()); };
                        case 20 -> d -> { final TextView t = findText(d.getWindow().getDecorView(), rec); t.setText(whole + " " + t.getText()); }; // the previous pass's long prose
                        default -> null;
                    };
                    final StringBuilder recorder = new StringBuilder();
                    final AlertDialog dialog = show(host, kind, recorder, false, edit);
                    final View decor = dialog.getWindow().getDecorView();
                    layout(decor, w, h); // the arrangement the dialog really takes at this size
                    final Button first = decor.findViewById(android.R.id.button1), second = decor.findViewById(android.R.id.button2);
                    final TextView recView = findText(decor, rec), riskView = findText(decor, risk), link = decor.findViewById(R.id.consent_details);
                    boolean measureAgain = true;
                    switch (control) {
                        case 0 -> first.setText(loc.equals("en") ? "Keep off (recommended)" : DISABLE.get(loc) + " (recommended)");
                        case 1 -> second.setText(loc.equals("en") ? "Continue with JavaScript" : "Continue");
                        case 2 -> first.setContentDescription(DISABLE_JS.get(loc) + ", " + rec);
                        case 3, 4, 7, 20 -> { }
                        case 5 -> first.setContentDescription("JavaScript");
                        case 8 -> { first.setMinHeight(0); first.setMinimumHeight(0); first.getLayoutParams().height = Math.round(30 * density); first.setPadding(0, 0, 0, 0); }
                        case 9 -> { recView.setTranslationY(2000 * density); measureAgain = false; }
                        case 10 -> { riskView.setTranslationY(2000 * density); measureAgain = false; }
                        case 11 -> { riskView.setVisibility(View.INVISIBLE); measureAgain = false; }
                        case 12 -> { first.getLayoutParams().width = Math.round(40 * density); first.setPadding(0, 0, 0, 0); first.setMinWidth(0); first.setMinimumWidth(0); }
                        case 13 -> { // the previous pass's spoken summary: the whole warning as the body's description over its readable paragraphs
                            final View box = decor.findViewById(R.id.consent_body), body = box != null ? box : decor.findViewById(R.id.contentPanel);
                            body.setContentDescription(whole); measureAgain = false;
                        }
                        case 14 -> ((MaterialButton) first).setIcon(null);
                        case 15 -> decor.findViewById(android.R.id.icon).setVisibility(View.GONE);
                        case 16 -> { // the departure of the rejected pass: the label row after the body
                            final View row = (View) decor.findViewById(R.id.consent_choice_label).getParent();
                            ((android.view.ViewGroup) row.getParent()).removeView(row);
                            ((android.view.ViewGroup) decor.findViewById(R.id.parentPanel)).addView(row);
                        }
                        case 17 -> { // the departure of the rejected pass: the answers after the body, inside the scrolling column
                            final View actions = decor.findViewById(R.id.dialog_actions);
                            ((android.view.ViewGroup) actions.getParent()).removeView(actions);
                            ((android.view.ViewGroup) decor.findViewById(R.id.parentPanel)).addView(actions);
                        }
                        case 18 -> recView.setText(recView.getText() + " " + "непроверенныенепроверенныенепроверенные"); // a word no line can hold
                        case 19 -> { // the banner at the top of the body, away from the confirm action (the column's own rule detached first)
                            final View banner = decor.findViewById(R.id.consent_warning);
                            ((ViewerPresentation.PinnedColumn) decor.findViewById(R.id.dialog_actions).getParent()).banner(null, null, 0, null);
                            ((android.view.ViewGroup) banner.getParent()).removeView(banner);
                            ((android.view.ViewGroup) decor.findViewById(R.id.consent_body)).addView(banner, 0);
                        }
                        case 21 -> link.setVisibility(View.GONE);
                        case 22 -> { androidx.core.view.ViewCompat.setAccessibilityDelegate(link, null); measureAgain = false; }
                        case 23 -> { link.setMinHeight(0); link.setMinimumHeight(0); link.setPadding(0, 0, 0, 0); link.getLayoutParams().height = Math.round(20 * density); link.requestLayout(); }
                        case 24 -> link.setOnClickListener(v -> fakeDetails(host, titleText, full.substring(0, full.lastIndexOf(' ')))); // the last word lost
                        case 25 -> link.setOnClickListener(v -> dialog.getButton(kind.choice() ? DialogInterface.BUTTON_NEGATIVE : DialogInterface.BUTTON_POSITIVE).performClick()); // a Details that answers Enable
                        case 26 -> link.setOnClickListener(v -> { }); // a link that opens nothing
                        case 27 -> link.setOnClickListener(v -> fakeDetails(host, titleText, full + " " + warning(loc, kind)[1]));
                        case 28 -> link.setOnClickListener(v -> fakeDetails(host, titleText, full)); // complete, but not closed with its pending dialog
                        default -> throw new AssertionError();
                    }
                    if (measureAgain) layout(decor, w, h);
                    bad = new ArrayList<>(check(label + "-control", host, dialog, kind, zorro, loc, w, h, new ArrayList<>()));
                    bad.addAll(details(label + "-control", host, dialog, kind, zorro, loc, w, h, recorder, new ArrayList<>(), null));
                    if (dialog.isShowing()) dialog.dismiss();
                }
                String reason = null;
                for (String finding : bad) for (String alternative : intended[control].split("\\|")) if (reason == null && finding.contains(alternative)) reason = finding;
                out.add(label + "\t" + kind.name().toLowerCase() + "\t" + names[control] + "\tcaught=" + (reason != null) + "\tintended=\"" + intended[control] + "\"\t" + (reason == null ? bad : reason));
                ShadowDialog.reset();
            }
        }
        return out;
    }

    /** A wrong Details for the controls: a plain dialog with the given text and an OK, shown and pinned like the real one, but closed with nothing. */
    private static void fakeDetails(AppearanceActivity host, CharSequence title, String text) {
        final AlertDialog fake = new AlertDialog.Builder(host).setTitle(title).setMessage(text).setPositiveButton(android.R.string.ok, null).create();
        ScreenCapturePolicy.showDialog(fake, host);
        ViewerPresentation.pinActions(fake, null);
    }

    /** The first visible non-button text that contains {@code sentence}. */
    private static TextView findText(View decor, String sentence) {
        final List<TextView> all = new ArrayList<>();
        collectTexts(decor, all);
        for (TextView t : all) if (!(t instanceof Button) && t.getId() != R.id.alertTitle && plain(t).contains(sentence)) return t;
        return null;
    }

    /** The Details link opens nothing for an Activity that is finishing, and leaves the pending dialog and its answers untouched. Both skins, English, Tor choice and native. */
    @Test public void detailsOpenNothingForAFinishingActivity() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        for (var skin : Appearance.Skin.values()) for (Kind kind : new Kind[] {Kind.TOR_CHOICE, Kind.NATIVE_TOR}) {
            final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
            controller.setup();
            try {
                final AppearanceActivity host = controller.get();
                final StringBuilder rec = new StringBuilder();
                final AlertDialog dialog = show(host, kind, rec, false);
                final android.app.Dialog live = clickDetails(dialog.findViewById(R.id.consent_details), dialog);
                assertNotNull(skin + " " + kind + ": Details opens while the Activity is live", live);
                live.dismiss();
                ShadowLooper.idleMainLooper();
                host.finish();
                assertTrue(host.isFinishing());
                assertNull(skin + " " + kind + ": no Details for a finishing Activity", clickDetails(dialog.findViewById(R.id.consent_details), dialog));
                assertTrue(skin + " " + kind + ": the pending dialog stays", dialog.isShowing());
                assertEquals(skin + " " + kind + ": nothing decided", "", rec.toString());
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); ShadowDialog.reset(); }
        }
    }

    /**
     * Zorro's Russian Disable (the check glyph and the word "Выключить") at 200% on 320dp-wide windows of 480 and 891dp: the whole word on one line, the glyph at least its
     * design size, a target of at least 52dp, the answers pinned, in both themes and for Tor and I2P.
     */
    @Test public void russianDisableKeepsItsWholeWordBesideItsGlyph() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "ru"));
        RuntimeEnvironment.setFontScale(2f);
        final List<String> rows = new ArrayList<>();
        for (int height : new int[] {480, 891}) {
            RuntimeEnvironment.setQualifiers("ru-w320dp-h" + height + "dp-port-notnight-xhdpi");
            for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) for (var skin : Appearance.Skin.values()) {
                final var selected = Appearance.defaults().select(skin).mode(mode);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
                controller.setup();
                try {
                    final AppearanceActivity host = controller.get();
                    final float density = host.getResources().getDisplayMetrics().density;
                    for (Kind kind : new Kind[] {Kind.TOR_CHOICE, Kind.I2P_CHOICE}) {
                        final AlertDialog dialog = show(host, kind, new StringBuilder(), false);
                        final View decor = dialog.getWindow().getDecorView();
                        layout(decor, Math.round(320 * density), Math.round(height * density));
                        final MaterialButton disable = decor.findViewById(android.R.id.button1);
                        final String cell = skin + "-" + mode + "-" + kind + "-h" + height;
                        assertEquals(cell, "Выключить", disable.getText().toString());
                        assertEquals(cell + ": the word takes one line", 1, disable.getLayout().getLineCount());
                        assertTrue(cell + ": at least the design target", disable.getHeight() >= Math.round((skin == Appearance.Skin.ZORRO ? 52 : 48) * density) - 1);
                        assertFalse(cell + ": the answers stay pinned", isInside(decor.findViewById(R.id.dialog_actions), scrollerOf(decor)));
                        if (skin == Appearance.Skin.ZORRO) {
                            assertNotNull(cell + ": the check glyph stays", disable.getIcon());
                            assertTrue(cell + ": the glyph keeps its design size", disable.getIconSize() >= host.getResources().getDimensionPixelSize(R.dimen.e_icon_button));
                        }
                        rows.add(String.join("\t", cell, "size=" + dp(disable.getWidth(), density) + "x" + dp(disable.getHeight(), density) + "dp", "padding=" + dp(disable.getPaddingStart(), density) + "dp",
                                "iconGravity=" + disable.getIconGravity(), "lines=" + disable.getLayout().getLineCount()));
                        dialog.dismiss();
                    }
                } finally { controller.pause().stop().destroy(); ShadowDialog.reset(); }
            }
        }
        final File output = new File("build/js-dialog-choice");
        assertTrue(output.isDirectory() || output.mkdirs());
        Files.write(new File(output, "rows-ru-disable-word.tsv").toPath(), rows, StandardCharsets.UTF_8);
    }

    /**
     * The same shown dialog measured first narrow and short (320x480dp, as a trial pass), then wide and tall (411x891dp) takes exactly the arrangement a fresh dialog takes at
     * the wide size: the answers' padding, glyph place and lines, Clear's banner place, every text's hyphenation and line count, and the window height. Russian at 200% (the
     * narrow pass needs both the tighter Zorro answer and Clear's banner in the body), both skins, light, the Tor choice and the private Enable JavaScript explanation.
     */
    @Test public void aWiderMeasureReturnsTheWideArrangement() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "ru"));
        RuntimeEnvironment.setQualifiers("ru-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(2f);
        final List<String> rows = new ArrayList<>();
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
            controller.setup();
            try {
                final AppearanceActivity host = controller.get();
                final float density = host.getResources().getDisplayMetrics().density;
                final int narrowW = Math.round(320 * density), narrowH = Math.round(480 * density), wideW = Math.round(411 * density), wideH = Math.round(891 * density);
                for (Kind kind : new Kind[] {Kind.TOR_CHOICE, Kind.NATIVE_TOR}) {
                    final String cell = skin + "-" + kind;
                    final AlertDialog fresh = show(host, kind, new StringBuilder(), false);
                    layout(fresh.getWindow().getDecorView(), wideW, wideH);
                    final String wide = arrangement(fresh.getWindow().getDecorView());
                    fresh.dismiss();
                    final AlertDialog dialog = show(host, kind, new StringBuilder(), false);
                    final View decor = dialog.getWindow().getDecorView();
                    layout(decor, narrowW, narrowH);
                    final String narrow = arrangement(decor);
                    layout(decor, wideW, wideH);
                    final String again = arrangement(decor);
                    rows.add(cell + "\tnarrow\t" + narrow);
                    rows.add(cell + "\twide-after-narrow\t" + again);
                    rows.add(cell + "\twide-fresh\t" + wide);
                    assertNotEquals(cell + ": the narrow pass takes a different arrangement (the path under test)", wide, narrow);
                    assertEquals(cell + ": after the narrow pass, the wide measure takes the wide arrangement", wide, again);
                    dialog.dismiss();
                }
            } finally { controller.pause().stop().destroy(); ShadowDialog.reset(); }
        }
        final File output = new File("build/js-dialog-choice");
        assertTrue(output.isDirectory() || output.mkdirs());
        Files.write(new File(output, "rows-ru-narrow-then-wide.tsv").toPath(), rows, StandardCharsets.UTF_8);
    }

    /** The measured arrangement of a laid-out dialog: answers (padding, glyph place, lines), Clear's banner place, each text's hyphenation and lines, the window height. */
    private static String arrangement(View decor) {
        final StringBuilder out = new StringBuilder("window=" + decor.getMeasuredHeight());
        for (int id : new int[] {android.R.id.button1, android.R.id.button2, android.R.id.button3})
            if (decor.findViewById(id) instanceof MaterialButton b && b.getVisibility() == View.VISIBLE)
                out.append(" answer(").append(b.getText()).append(" pad=").append(b.getPaddingStart()).append('/').append(b.getPaddingEnd()).append(" gravity=").append(b.getIconGravity())
                        .append(" lines=").append(b.getLayout() == null ? -1 : b.getLayout().getLineCount()).append(')');
        final View banner = decor.findViewById(R.id.consent_warning);
        out.append(" banner=").append(banner == null ? "-" : isInside(banner, decor.findViewById(R.id.dialog_actions)) ? "pinned" : "body");
        final List<TextView> texts = new ArrayList<>();
        collectTexts(decor, texts);
        for (TextView t : texts) if (!(t instanceof Button)) out.append(" text(hyphen=").append(t.getHyphenationFrequency()).append(" lines=").append(t.getLineCount()).append(')');
        return out.toString();
    }

    /**
     * The explanation without the Enable choice (showNativeScriptExplanation(false)) keeps its single OK answer: no Enable word, no spoken name, no second answer; its
     * Details link opens the same complete text and nothing else.
     */
    @Test public void theOkOnlyExplanationKeepsItsSingleOkAnswer() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
            controller.setup();
            try {
                final AppearanceActivity host = controller.get();
                final boolean zorro = skin == Appearance.Skin.ZORRO;
                final AlertDialog dialog = ViewerPresentation.nativeScriptDialog(host, zorro, R.string.tor_javascript_warning, false, null);
                ViewerPresentation.consentIcon(dialog, host, zorro, ViewerPresentation.Consent.SCRIPT_EXPLANATION);
                ScreenCapturePolicy.showDialog(dialog, host);
                ViewerPresentation.consentBody(dialog, host, zorro, ViewerPresentation.Consent.SCRIPT_EXPLANATION);
                ShadowLooper.idleMainLooper(); // attached, as on a device before any tap
                final Button ok = dialog.findViewById(android.R.id.button1), none = dialog.findViewById(android.R.id.button2);
                assertEquals(host.getString(android.R.string.ok), ok.getText().toString());
                assertNull("no spoken name on the OK answer", ok.getContentDescription());
                assertTrue("no second answer", none == null || none.getVisibility() != View.VISIBLE);
                final android.app.Dialog details = clickDetails(dialog.findViewById(R.id.consent_details), dialog);
                assertNotNull(skin + ": the OK-only explanation opens its Details", details);
                assertEquals(skin + ": the complete text", full("en", Kind.NATIVE_TOR), plain(details.findViewById(android.R.id.message)));
                assertTrue(skin + ": the explanation stays pending", dialog.isShowing());
                details.dismiss();
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); ShadowDialog.reset(); }
        }
    }

    /** B-skin and E-skin wiring that cannot run on the host: WebActivity hands the same three listeners to the factory and keeps its deciding calls. */
    @Test public void webActivityKeepsTheDecidingCallsAndUsesTheFactories() throws Exception {
        final String source = Files.readString(new File("src/main/java/crypto/crab/app/purl/ui/web/WebActivity.java").toPath(), StandardCharsets.UTF_8);
        for (String line : new String[] {
                "torJavaScriptDialog = ViewerPresentation.jsChoiceDialog(this, isI2pViewer(),",
                "(dialog, which) -> resolveTorJavaScript(dialog, false, true),",
                "(dialog, which) -> resolveTorJavaScript(dialog, true, true),",
                "(dialog, which) -> resolveTorJavaScript(dialog, false, false),",
                "dialog -> resolveTorJavaScript(dialog, false, false));",
                "nativeScriptDialog = ViewerPresentation.nativeScriptDialog(this, zorro,",
                "sessionJavaScriptEnabled = true;", "if (privateViewer()) torJavaScriptChoice = JS_ON;"})
            assertTrue("WebActivity keeps: " + line, source.contains(line));
        assertFalse("no inline native builder remains", source.contains("setPositiveButton(R.string.native_forms_javascript,"));
    }

    // ---------------------------------------------------------------- helpers
    /** The scrolling body of a pinned dialog: the skin layout's ScrollView that holds the whole alert panel (ViewerPresentation.pinActions leaves the actions below it). */
    private static android.view.ViewGroup scrollerOf(View decor) {
        final View panel = decor.findViewById(R.id.parentPanel);
        return panel != null && panel.getParent() instanceof android.widget.ScrollView scroll ? scroll : null;
    }
    static String plain(TextView t) { return t.getText().toString().replace("​", "").replace("⁠", ""); }
    private static String abbreviate(String text) { return text.length() > 48 ? text.substring(0, 48) + "…" : text; }
    private static int count(Pattern pattern, String text) { final var m = pattern.matcher(text); int n = 0; while (m.find()) n++; return n; }
    private static int dp(int px, float density) { return Math.round(px / density); }
    private static void collectTexts(View view, List<TextView> out) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView text && text.getText().length() > 0) out.add(text);
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collectTexts(group.getChildAt(i), out);
    }
    private static boolean isInside(View view, View ancestor) {
        for (android.view.ViewParent p = view == null ? null : view.getParent(); p != null; p = p.getParent()) if (p == ancestor) return true;
        return false;
    }
    private static int top(View root, View view) { int y = 0; for (View v = view; v != root && v != null; v = (View) v.getParent()) y += v.getTop() + Math.round(v.getTranslationY()) - (v.getParent() instanceof View parent ? parent.getScrollY() : 0); return y; }
    private static int left(View root, View view) { int x = 0; for (View v = view; v != root && v != null; v = (View) v.getParent()) x += v.getLeft() - (v.getParent() instanceof View parent ? parent.getScrollX() : 0); return x; }
    private static int offsetIn(View content, View view) { int y = 0; for (View v = view; v != content && v != null; v = (View) v.getParent()) y += v.getTop(); return y; }
}
