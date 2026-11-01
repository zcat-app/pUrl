package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.text.LineBreaker;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSystemClock;
import static org.junit.Assert.*;

/**
 * Cycle 11, F1-b diagnosis (component level, diagnostic: prints PROBE lines; asserts only what each comparison relies on). Which property of a text makes the platform's
 * line breaking super-linear, with Clear's Original typography (monospace 14sp at xhdpi, 1.3 spacing, no hyphenation) at the phone Original width, and whether another
 * platform break strategy gives the same lines. Host native Minikin (Robolectric NATIVE), not device timing.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle11ProbeHostTest {
    static final int WIDTH = 694;

    static TextPaint paint() {
        final Application application = ApplicationProvider.getApplicationContext();
        final var paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        paint.density = application.getResources().getDisplayMetrics().density;
        paint.setTextSize(14 * application.getResources().getDisplayMetrics().scaledDensity);
        paint.setTypeface(Typeface.MONOSPACE);
        return paint;
    }

    static Layout layout(CharSequence text, TextPaint paint, int strategy) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, WIDTH).setBreakStrategy(strategy)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).setLineSpacing(0, 1.3f).setIncludePad(true).build();
    }

    static String fill(String head, String repeat, int n) { return (head + repeat.repeat(n / Math.max(1, repeat.length()) + 1)).substring(0, n); }

    /** A space every 64 characters (different characters: a control for the role of break opportunities). */
    static String spaced(String text) {
        final var b = new StringBuilder(text);
        for (int i = 64; i < b.length(); i += 64) b.setCharAt(i, ' ');
        return b.toString();
    }

    record Kind(String name, String head, String repeat) { }
    static final Kind[] KINDS = {
            new Kind("url-slash2", "https://example.com/", "a/"),                       // the cycle-7..10 "dense" link
            new Kind("noscheme-slash2", "example.com/", "a/"),                          // the same without "://"
            new Kind("url-letters", "https://example.com/", "a"),                       // no punctuation after the host
            new Kind("letters", "", "a"),
            new Kind("url-typical", "https://example.com/", "segment_name.part-"),
            new Kind("url-query", "https://example.com/p?", "utm_source=news&id=12345&"),
            new Kind("url-percent", "https://example.com/?q=", "%E2%9C%93"),
    };

    private static long ms(long since) { return (System.nanoTime() - since) / 1_000_000; }

    @Test public void whichTextsMakeTheLineBreakerSuperLinear() {
        final var paint = paint();
        layout(fill("https://example.com/", "a/", 4096), paint, LineBreaker.BREAK_STRATEGY_SIMPLE);     // JVM/native warm-up
        for (final var kind : KINDS)
            for (final int n : new int[]{16384, 32768, 65536, 131072}) {
                final String text = fill(kind.head, kind.repeat, n);
                long s = System.nanoTime();
                final Layout l = layout(text, paint, LineBreaker.BREAK_STRATEGY_SIMPLE);
                final long t = ms(s);
                s = System.nanoTime();
                final Layout c = layout(spaced(text), paint, LineBreaker.BREAK_STRATEGY_SIMPLE);
                final long tc = ms(s);
                System.out.println("PROBE-KIND " + kind.name + " n=" + n + " simpleMs=" + t + " lines=" + l.getLineCount() + " msPerKiloLine=" + 1000 * t / Math.max(1, l.getLineCount())
                        + " | spaceEvery64Ms=" + tc + " lines=" + c.getLineCount());
                assertTrue(l.getLineCount() > 1);
            }
    }

    @Test public void breakStrategiesOnTheDenseLink() {
        final var paint = paint();
        layout(fill("https://example.com/", "a/", 4096), paint, LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        for (final int n : new int[]{16384, 32768, 65536, 131072}) {
            final String text = fill("https://example.com/", "a/", n);
            final StringBuilder line = new StringBuilder("PROBE-STRATEGY n=" + n);
            Layout simple = null;
            for (final int strategy : new int[]{LineBreaker.BREAK_STRATEGY_SIMPLE, LineBreaker.BREAK_STRATEGY_HIGH_QUALITY, LineBreaker.BREAK_STRATEGY_BALANCED}) {
                final long s = System.nanoTime();
                final Layout l = layout(text, paint, strategy);
                final long t = ms(s);
                if (simple == null) simple = l;
                int firstDifferent = -1;
                if (l.getLineCount() == simple.getLineCount()) for (int i = 0; i < l.getLineCount() && firstDifferent < 0; i++) if (l.getLineEnd(i) != simple.getLineEnd(i)) firstDifferent = i;
                line.append(" | strategy=").append(strategy).append(" ms=").append(t).append(" lines=").append(l.getLineCount())
                        .append(" sameLinesAsSimple=").append(l.getLineCount() == simple.getLineCount() && firstDifferent < 0);
            }
            System.out.println(line);
        }
    }

    // ------------------------------------------------------------------------------------------------ stage 1b: the production path, isolated, against matched platform controls
    /** A tracking link of ordinary length (~140 characters) and longer query links of exactly {@code n} characters. */
    static final String SHORT = "https://www.example.com/products/item-12345?utm_source=newsletter&utm_medium=email&utm_campaign=spring_sale&fbclid=IwAR0abc123def456&ref=home";
    static String query(int n) { return fill("https://www.example.com/products/item-12345?", "utm_source=newsletter&id=12345&", n); }
    static String dense(int n) { return fill("https://example.com/", "a/", n); }

    private static long us(long since) { return (System.nanoTime() - since) / 1_000; }

    /** Counts the main thread's episodes inside the platform's native line breaking (sampled every millisecond) and who started each. */
    static final class Sampler extends Thread {
        final Thread main = Thread.currentThread();
        volatile boolean stop;
        int episodes, inside;
        final StringBuilder callers = new StringBuilder();
        Sampler() { setDaemon(true); start(); }
        @Override public void run() {
            boolean was = false;
            while (!stop) {
                final var stack = main.getStackTrace();
                final boolean in = stack.length > 0 && stack[0].getMethodName().contains("nComputeLineBreaks");
                if (in) {
                    inside++;
                    if (!was) {
                        episodes++;
                        String app = "", widget = "";
                        for (final var e : stack) {
                            if (widget.isEmpty() && e.getClassName().equals("android.widget.TextView")) widget = e.getMethodName();
                            if (e.getClassName().startsWith("crypto.crab.app.purl.ui.") && !e.getClassName().contains("Test")) { app = e.getClassName().replaceAll(".*\\.", "") + "." + e.getMethodName(); break; }
                        }
                        callers.append(app).append("/TextView.").append(widget).append(';');
                    }
                }
                was = in;
                try { Thread.sleep(1); } catch (InterruptedException e) { return; }
            }
        }
        String done() {
            stop = true;
            try { join(); } catch (InterruptedException e) { throw new AssertionError(e); }
            return "lineBreakEpisodes=" + episodes + " sampledMsInside~" + inside + " by=" + callers;
        }
    }

    /** Set during the timed part of {@link #gesture} (from DOWN to the end of the hold): {@link #profile} samples only then. */
    static volatile boolean timed;

    /** A gesture at a fixed point of {@code v}: DOWN, held {@code holdMs} on the platform's own timers, UP; returns the main-thread microseconds from DOWN to the end of the hold. */
    static long gesture(TextView v, float[] at, long holdMs) {
        ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
        final long down = SystemClock.uptimeMillis();
        timed = true;
        final long s = System.nanoTime();
        final var d = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, at[0], at[1], 0);
        d.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        v.dispatchTouchEvent(d);
        d.recycle();
        ShadowLooper.idleMainLooper(holdMs, TimeUnit.MILLISECONDS);
        final long held = us(s);
        timed = false;
        final var u = MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, at[0], at[1], 0);
        u.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        v.dispatchTouchEvent(u);
        u.recycle();
        ActualCleaningCycle8GestureHostTest.idle();
        return held;
    }
    static long longPress(TextView v, int target) { return gesture(v, ActualCleaningCycle8GestureHostTest.touchOf(v, target), ViewConfiguration.getLongPressTimeout() + 40); }
    /** A tap on another character: the platform collapses the selection and ends its action mode (the user's way out of a selection). Returns the microseconds to idle. */
    static long tapAway(TextView v, int target) {
        final float[] at = ActualCleaningCycle8GestureHostTest.touchOf(v, target);
        final long s = System.nanoTime();
        gesture(v, at, 40);
        return us(s);
    }

    /** A platform view with the configuration of {@code like} (the production view): typeface, size, spacing, break strategy, hyphenation, padding, direction, locales. */
    static <T extends TextView> T matched(T control, TextView like) {
        control.setTypeface(like.getTypeface());
        control.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, like.getTextSize());
        control.setLineSpacing(like.getLineSpacingExtra(), like.getLineSpacingMultiplier());
        control.setLetterSpacing(like.getLetterSpacing());
        control.setBreakStrategy(like.getBreakStrategy());
        control.setHyphenationFrequency(like.getHyphenationFrequency());
        control.setJustificationMode(like.getJustificationMode());
        control.setIncludeFontPadding(like.getIncludeFontPadding());
        control.setFallbackLineSpacing(like.isFallbackLineSpacing());
        control.setTextDirection(like.getTextDirection());
        control.setTextLocales(like.getTextLocales());
        control.setUseBoundsForWidth(like.getUseBoundsForWidth());
        control.setLineBreakStyle(like.getLineBreakStyle());
        control.setLineBreakWordStyle(like.getLineBreakWordStyle());
        control.setPadding(like.getPaddingLeft(), like.getPaddingTop(), like.getPaddingRight(), like.getPaddingBottom());
        if (like instanceof android.widget.EditText) control.setInputType(like.getInputType());
        else control.setTextIsSelectable(true);
        return control;
    }

    /** {@code control} alone in its own window at {@code width}, in a scroll view as the production column; returns the microseconds of setText through its measure and layout. */
    /** The control windows of the current cell, destroyed with it. */
    static final java.util.List<org.robolectric.android.controller.ActivityController<android.app.Activity>> CONTROLS = new java.util.ArrayList<>();

    static long attachAndSet(TextView control, int width, String text) {
        final var hostController = Robolectric.buildActivity(android.app.Activity.class).setup();
        CONTROLS.add(hostController);
        final var host = hostController.get();
        final var scroll = new android.widget.ScrollView(host);
        final var column = new android.widget.LinearLayout(host);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        column.addView(control, new android.widget.LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.addView(column, new android.widget.FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
        host.setContentView(scroll, new ViewGroup.LayoutParams(width, 1600));
        final Runnable pass = () -> {
            scroll.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY));
            scroll.layout(0, 0, width, 1600);
        };
        pass.run();
        ShadowLooper.idleMainLooper();
        final long s = System.nanoTime();
        control.setText(text);
        pass.run();
        final long t = us(s);
        ShadowLooper.idleMainLooper();
        return t;
    }

    static void sameLines(String cell, Layout expected, Layout actual) {
        assertEquals(cell + ": layout width", expected.getWidth(), actual.getWidth());
        assertEquals(cell + ": line count", expected.getLineCount(), actual.getLineCount());
        for (int i = 0; i < expected.getLineCount(); i++) assertEquals(cell + ": end of line " + i, expected.getLineEnd(i), actual.getLineEnd(i));
    }

    /**
     * One cell: launch, open the Original, then on the Original (a {@link UrlTextView}): the first long press (the switch to ordinary wrapping plus the platform's selection), a tap
     * away (selection ends; design wrapping returns), a second long press (same view again), the switch alone, a long press with ordinary wrapping already shown (the platform's
     * selection alone), and the matched platform TextView's own layout and long press at the same character. Asserted: the selection exists on ordinary wrapping, that wrapping is
     * line for line the platform control's, both select the same characters, and design wrapping returns after the tap. Zorro also its unfocused result field against a matched
     * platform EditText. Times in microseconds, host.
     */
    static void isolate(Appearance.Skin skin, String kind, String text, boolean sample, boolean print) {
        final Application application = ApplicationProvider.getApplicationContext();
        final int n = text.length();
        final int target = Math.min(30, n - 1), away = Math.max(0, n - 12);
        final String cell = skin + " " + kind + " n=" + n;
        ActualCleaningHostTest.select(application, "en", 0, skin, Appearance.Mode.LIGHT);
        long s = System.nanoTime();
        final var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, text));
        try {
            controller.create().start().postCreate(null).resume().visible();
            final PurlActivity activity = controller.get();
            final View content = activity.findViewById(android.R.id.content);
            ActualCleaningCycle5HostTest.layout(activity, 0, 3);
            final long launch = us(s);
            final var line = new StringBuilder("ISOLATE " + cell + " launchUs=" + launch);
            if (skin == Appearance.Skin.ZORRO) {
                final var field = (UrlEditText) activity.findViewById(R.id.base_url);
                assertTrue(cell + ": unfocused result field shows design wrapping", UrlBreaks.isShaped(field.getText()));
                final Sampler sampler = sample ? new Sampler() : null;
                final long press = longPress(field, target);
                final String episodes = sampler == null ? "" : " " + sampler.done();
                assertTrue(cell + ": the field long press selected", field.getSelectionStart() < field.getSelectionEnd());
                assertFalse(cell + ": ordinary wrapping while selecting", UrlBreaks.isShaped(field.getText()));
                final String fieldRange = field.getSelectionStart() + "-" + field.getSelectionEnd();
                final Layout fieldPlain = field.getLayout();
                final var fieldControl = matched(new android.widget.EditText(activity), field);
                final long controlLayout = attachAndSet(fieldControl, field.getWidth(), field.getText().toString());
                sameLines(cell + " field vs platform EditText", fieldControl.getLayout(), fieldPlain);
                final long controlPress = longPress(fieldControl, target);
                assertEquals(cell + ": field selects as the platform EditText", fieldControl.getSelectionStart() + "-" + fieldControl.getSelectionEnd(), fieldRange);
                line.append(" | fieldFirstLongPressUs=").append(press).append(episodes).append(" fieldSelected=").append(fieldRange)
                        .append(" controlEditTextLayoutUs=").append(controlLayout).append(" controlEditTextLongPressUs=").append(controlPress);
                field.clearFocus();
                ActualCleaningHostTest.layoutContent(content, 0);
                ShadowLooper.idleMainLooper();
                assertTrue(cell + ": the field shows design wrapping again", UrlBreaks.isShaped(field.getText()));
            }
            s = System.nanoTime();
            activity.findViewById(R.id.original_toggle).performClick();
            ActualCleaningHostTest.layoutContent(content, 0);
            line.append(" | openOriginalUs=").append(us(s));
            final var original = (UrlTextView) activity.findViewById(R.id.original_view);
            assertTrue(cell + ": the Original is shown", original.isShown());
            assertTrue(cell + ": design wrapping before the selection", UrlBreaks.isShaped(original.getText()) && !UrlBreaks.isPlainDisplay(original));
            final int designLines = original.getLayout().getLineCount();

            Sampler sampler = sample ? new Sampler() : null;
            final long first = longPress(original, target);
            String episodes = sampler == null ? "" : " " + sampler.done();
            assertTrue(cell + ": the first long press selected", original.getSelectionStart() < original.getSelectionEnd());
            assertTrue(cell + ": ordinary wrapping while selected", UrlBreaks.isPlainDisplay(original));
            final String range = original.getSelectionStart() + "-" + original.getSelectionEnd();
            final Layout ordinary = original.getLayout();

            final var control = matched(new androidx.appcompat.widget.AppCompatTextView(activity), original);
            final long controlLayout = attachAndSet(control, original.getWidth(), text);
            sameLines(cell + " ordinary wrapping vs platform TextView", control.getLayout(), ordinary);
            final long controlPress = longPress(control, target);
            assertEquals(cell + ": the Original selects as the platform TextView", control.getSelectionStart() + "-" + control.getSelectionEnd(), range);

            final long back = tapAway(original, away);
            assertTrue(cell + ": the tap ended the selection", original.getSelectionStart() == original.getSelectionEnd());
            assertTrue(cell + ": design wrapping returned", UrlBreaks.isShaped(original.getText()) && !UrlBreaks.isPlainDisplay(original));
            assertEquals(cell + ": design lines again", designLines, original.getLayout().getLineCount());

            final long second = longPress(original, target);
            assertEquals(cell + ": the second long press selects the same", range, original.getSelectionStart() + "-" + original.getSelectionEnd());
            tapAway(original, away);
            assertFalse(cell + ": design wrapping again", UrlBreaks.isPlainDisplay(original));

            s = System.nanoTime();
            assertTrue(UrlBreaks.setPlainDisplay(original, true));
            final long switchAlone = us(s);
            sameLines(cell + " switched alone", control.getLayout(), original.getLayout());
            sampler = sample ? new Sampler() : null;
            final long platformOnly = longPress(original, target);
            final String platformEpisodes = sampler == null ? "" : " " + sampler.done();
            assertEquals(cell + ": the platform's selection alone selects the same", range, original.getSelectionStart() + "-" + original.getSelectionEnd());
            tapAway(original, away);

            line.append(" originalWidthPx=").append(original.getWidth()).append(" designLines=").append(designLines).append(" ordinaryLines=").append(ordinary.getLineCount())
                    .append(" selected=").append(range)
                    .append(" | firstLongPressUs=").append(first).append(episodes)
                    .append(" | controlTextViewLayoutUs=").append(controlLayout).append(" controlTextViewLongPressUs=").append(controlPress)
                    .append(" | tapAwayAndDesignReturnUs=").append(back).append(" secondLongPressUs=").append(second)
                    .append(" | switchAloneUs=").append(switchAlone).append(" longPressOnOrdinaryUs=").append(platformOnly).append(platformEpisodes);
            final var runtime = Runtime.getRuntime();
            line.append(" | heapUsedMb=").append((runtime.totalMemory() - runtime.freeMemory()) >> 20);
            if (print) System.out.println(line);
        } finally {
            controller.pause().stop().destroy();
            for (final var c : CONTROLS) c.pause().stop().destroy();
            CONTROLS.clear();
        }
    }

    /** Every sample of the main thread during {@code work}, by its innermost app frame (or the top frame when no app frame is on the stack) and the top frame. */
    static String profile(Runnable work) {
        final Thread main = Thread.currentThread();
        final java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        final boolean[] stop = {false};
        final var sampler = new Thread(() -> {
            while (!stop[0]) {
                final var stack = timed ? main.getStackTrace() : new StackTraceElement[0];
                if (stack.length > 0) {
                    final var chain = new StringBuilder();
                    for (int i = stack.length - 1; i >= 0; i--) {
                        final var e = stack[i];
                        if (e.getClassName().startsWith("crypto.crab.app.purl.") && !e.getClassName().contains("Test")) chain.append(chain.length() == 0 ? "" : " > ").append(e.getClassName().replaceAll(".*\\.", "")).append('.').append(e.getMethodName());
                    }
                    final String key = (chain.length() == 0 ? "(platform only)" : chain.toString().replaceAll("(UrlBreaks\\.offsetForHorizontal)( > .*)?$", "$1"));
                    synchronized (counts) { counts.merge(key, 1, Integer::sum); }
                }
                try { Thread.sleep(1); } catch (InterruptedException e) { return; }
            }
        });
        sampler.setDaemon(true);
        sampler.start();
        work.run();
        stop[0] = true;
        try { sampler.join(); } catch (InterruptedException e) { throw new AssertionError(e); }
        final var out = new StringBuilder();
        synchronized (counts) { counts.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(14).forEach(e -> out.append("\n  ").append(e.getValue()).append(' ').append(e.getKey())); }
        return out.toString();
    }

    /** Where the first long press on the Original spends its time at an ordinary length, beyond the switch and the platform's own selection: 40 presses sampled together. */
    @Test public void whereAnOrdinaryLongPressSpendsItsTime() {
        warmUp();
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, "en", 0, skin, Appearance.Mode.LIGHT);
            final var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, SHORT)).setup();
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, 0, 3);
                activity.findViewById(R.id.original_toggle).performClick();
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), 0);
                final var original = (UrlTextView) activity.findViewById(R.id.original_view);
                final long[] total = {0};
                final String where = profile(() -> { for (int i = 0; i < 40; i++) { total[0] += longPress(original, 30); tapAway(original, SHORT.length() - 12); } });
                System.out.println("PROFILE " + skin + " n=" + SHORT.length() + " meanLongPressUs=" + total[0] / 40 + where);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** Where a launch with many parameters spends its time (264 rows from an 8,192-character query link), both skins, after a warm-up launch. */
    @Test public void whereALaunchWithManyParametersSpendsItsTime() {
        warmUp();
        final Application application = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, "en", 0, skin, Appearance.Mode.LIGHT);
            final var intent = new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, query(8192));
            final org.robolectric.android.controller.ActivityController<PurlActivity>[] controller = new org.robolectric.android.controller.ActivityController[1];
            final long s = System.nanoTime();
            final String where = profile(() -> {
                timed = true;
                controller[0] = Robolectric.buildActivity(PurlActivity.class, intent).setup();
                ActualCleaningCycle5HostTest.layout(controller[0].get(), 0, 3);
                timed = false;
            });
            System.out.println("PROFILE-LAUNCH " + skin + " n=8192 rows=" + ((android.view.ViewGroup) controller[0].get().findViewById(R.id.dynamicLayout)).getChildCount() + " launchUs=" + us(s) + where);
            controller[0].pause().stop().destroy();
        }
    }

    private static void warmUp() { isolate(Appearance.Skin.CLEAR, "warmup", dense(4096), false, false); isolate(Appearance.Skin.ZORRO, "warmup", dense(4096), false, false); }

    /** Ordinary lengths: two JVM rounds (round 1 right after a warm-up of the view classes, round 2 again). */
    @Test public void isolationAtOrdinaryLengths() {
        warmUp();
        for (int round = 1; round <= 2; round++) {
            System.out.println("ISOLATE round " + round);
            for (final var skin : Appearance.Skin.values()) {
                isolate(skin, "short", SHORT, false, true);
                for (final int n : new int[]{512, 2048, 8192}) isolate(skin, "query", query(n), false, true);
                isolate(skin, "dense", dense(8192), false, true);
            }
        }
    }

    @Test public void isolationClearAt32k() { warmUp(); isolate(Appearance.Skin.CLEAR, "query", query(32768), true, true); isolate(Appearance.Skin.CLEAR, "dense", dense(32768), true, true); }
    @Test public void isolationZorroAt32k() { warmUp(); isolate(Appearance.Skin.ZORRO, "query", query(32768), true, true); isolate(Appearance.Skin.ZORRO, "dense", dense(32768), true, true); }
    @Test public void isolationClearAt131k() { warmUp(); isolate(Appearance.Skin.CLEAR, "dense", dense(131072), true, true); }
    @Test public void isolationZorroAt131k() { warmUp(); isolate(Appearance.Skin.ZORRO, "dense", dense(131072), true, true); }
    @Test public void isolationClearAt262k() { warmUp(); isolate(Appearance.Skin.CLEAR, "dense", dense(262144), true, true); }
    @Test public void isolationZorroAt262k() { warmUp(); isolate(Appearance.Skin.ZORRO, "dense", dense(262144), true, true); }
}
