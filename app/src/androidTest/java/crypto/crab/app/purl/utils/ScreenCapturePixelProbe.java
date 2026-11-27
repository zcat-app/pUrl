package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;

/** Synthetic-only system screenshot evidence; no View.draw or production capture hook. */
public final class ScreenCapturePixelProbe {
    private ScreenCapturePixelProbe() { }

    record WindowLabel(int windowId, Rect bounds) { }

    /** Exact owned application-window label used by the viewer probes. */
    public static Rect exactTextBounds(Context context, String text) {
        final WindowLabel label = exactOwnedLabel(context, text, null);
        return label == null ? null : label.bounds();
    }

    /** Exact label in a separate owned popup; the editor itself has its own Paste button. */
    static WindowLabel exactPopupTextBounds(Context context, String text, int editorWindow) {
        return exactOwnedLabel(context, text, editorWindow);
    }

    private static WindowLabel exactOwnedLabel(Context context, String text, Integer excludedWindow) {
        assertTrue(context.getPackageName().endsWith(".screencapture"));
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        final var info = automation.getServiceInfo(); assertNotNull(info);
        assertTrue("Interactive-window retrieval enabled",
                (info.flags & AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS) != 0);
        final var windows = automation.getWindows();
        WindowLabel exact = null;
        int visited = 0, traced = 0;
        final var descriptions = new ArrayList<WindowLabel>();
        try {
            assertTrue("Bounded interactive window inventory", windows.size() <= 16);
            for (AccessibilityWindowInfo window : windows) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION
                        || (excludedWindow != null && window.getId() == excludedWindow)) continue;
                final var root = window.getRoot();
                if (root == null) continue;
                if (!context.getPackageName().contentEquals(root.getPackageName() == null ? "" : root.getPackageName())) {
                    root.recycle(); continue;
                }
                final var pending = new ArrayDeque<AccessibilityNodeInfo>(); pending.add(root);
                try {
                    while (!pending.isEmpty()) {
                        final var node = pending.removeFirst();
                        try {
                            assertTrue("Bounded owned hierarchy traversal", ++visited <= 512);
                            final boolean textMatch = text.contentEquals(node.getText() == null ? "" : node.getText());
                            final boolean descriptionMatch = text.contentEquals(node.getContentDescription() == null ? "" : node.getContentDescription());
                            if (textMatch || descriptionMatch) {
                                final Rect bounds = new Rect(); node.getBoundsInScreen(bounds);
                                final boolean owned = context.getPackageName().contentEquals(node.getPackageName() == null ? "" : node.getPackageName());
                                if (traced++ < 16) {
                                    Log.i("P050PopupFixture", "candidate label=" + knownLabel(text) + " window=" + window.getId()
                                            + " package=" + (owned ? "owned" : node.getPackageName() == null ? "missing" : "foreign")
                                            + " class=" + bounded(node.getClassName()) + " visible=" + node.isVisibleToUser()
                                            + " enabled=" + node.isEnabled() + " textMatch=" + textMatch + " descriptionMatch=" + descriptionMatch
                                            + " bounds=" + bounds.toShortString());
                                }
                                if (owned && node.isVisibleToUser() && node.isEnabled() && !bounds.isEmpty()) {
                                    final var candidate = new WindowLabel(window.getId(), bounds);
                                    if (textMatch) {
                                        assertNull("Ambiguous exact text in owned interactive windows", exact);
                                        exact = candidate;
                                    } else {
                                        descriptions.add(candidate);
                                    }
                                }
                            }
                            final int children = node.getChildCount();
                            assertTrue("Bounded complete owned hierarchy inventory", children <= 512 - visited - pending.size());
                            for (int index = 0; index < children; index++) {
                                final var child = node.getChild(index); if (child != null) pending.addLast(child);
                            }
                        } finally { node.recycle(); }
                    }
                } finally { while (!pending.isEmpty()) pending.removeFirst().recycle(); }
            }
            if (exact != null) {
                // A button may describe its single text child; unrelated description matches are ambiguous.
                for (WindowLabel description : descriptions) {
                    assertTrue("Exact description must enclose the same owned text label",
                            description.windowId() == exact.windowId() && description.bounds().contains(exact.bounds()));
                }
                return exact;
            }
            assertTrue("Ambiguous exact description across owned interactive windows", descriptions.size() <= 1);
            return descriptions.isEmpty() ? null : descriptions.get(0);
        } finally { for (AccessibilityWindowInfo window : windows) window.recycle(); }
    }
    /** Actual current-time native pointer gesture; the caller measures the visible owned control. */
    public static void touch(float x, float y, boolean longPress) {
        assertTrue(Float.isFinite(x) && Float.isFinite(y));
        final int threshold = ViewConfiguration.getLongPressTimeout();
        assertTrue("Bounded platform long-press setting", threshold > 0 && threshold <= 2000);
        final long down = SystemClock.uptimeMillis();
        pointer(down, MotionEvent.ACTION_DOWN, x, y);
        try { SystemClock.sleep(longPress ? threshold + 100L : 60L); }
        finally { pointer(down, MotionEvent.ACTION_UP, x, y); }
    }
    private static void pointer(long down, int action, float x, float y) {
        final MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try {
            final boolean accepted = InstrumentationRegistry.getInstrumentation().getUiAutomation().injectInputEvent(event, true);
            Log.i("P050PopupFixture", "touch action=" + action + " down=" + down + " event=" + event.getEventTime()
                    + " point=" + x + "," + y + " accepted=" + accepted);
            assertTrue("Native current-time touch accepted", accepted);
        } finally { event.recycle(); }
    }
    /** Failure evidence only; unknown/private labels never enter routine Logcat. */
    public static void recordFailure(Context context, String kind, boolean ownedFixtureVisible, Throwable primary) {
        try {
            assertTrue(context.getPackageName().endsWith(".screencapture"));
            assertTrue("selection".equals(kind) || "html-select".equals(kind));
            Log.i("P050PopupFixture", "failed kind=" + kind + " ownedVisible=" + ownedFixtureVisible);
            final var windows = InstrumentationRegistry.getInstrumentation().getUiAutomation().getWindows();
            try {
                final int reported = Math.min(16, windows.size());
                final int perRoot = reported == 0 ? 0 : 128 / reported;
                Log.i("P050PopupFixture", "windows=" + windows.size() + " truncated=" + (reported < windows.size()));
                for (int index = 0; index < reported; index++) {
                    final var window = windows.get(index);
                    final Rect bounds = new Rect(); window.getBoundsInScreen(bounds);
                    final var root = window.getRoot();
                    Log.i("P050PopupFixture", "window=" + index + " id=" + window.getId() + " type=" + window.getType()
                            + " active=" + window.isActive() + " focused=" + window.isFocused()
                            + " owned=" + (root != null && context.getPackageName().contentEquals(root.getPackageName() == null ? "" : root.getPackageName()))
                            + " bounds=" + bounds.toShortString() + " rootAvailable=" + (root != null));
                    dumpRoot(root, index, perRoot);
                }
            } finally { for (AccessibilityWindowInfo window : windows) window.recycle(); }
            final File savedOff = new File(context.getCacheDir(), "p050-capture-evidence/" + kind + "-off.png");
            Log.i("P050PopupFixture", "existingOffPreserved=" + savedOff.isFile());
            if (ownedFixtureVisible && !savedOff.exists()) {
                final Bitmap image = capture(context, kind + "-off");
                if (image != null) image.recycle();
            }
        } catch (AssertionError | Exception diagnostic) { primary.addSuppressed(diagnostic); }
    }
    private static void dumpRoot(AccessibilityNodeInfo root, int window, int limit) {
        final var pending = new ArrayDeque<AccessibilityNodeInfo>();
        if (root != null) pending.add(root);
        int count = 0;
        try {
            while (!pending.isEmpty() && count < limit) {
                final var node = pending.removeFirst();
                try {
                    final Rect bounds = new Rect(); node.getBoundsInScreen(bounds);
                    Log.i("P050PopupFixture", "window=" + window + " node=" + count++ + " class=" + bounded(node.getClassName())
                            + " visible=" + node.isVisibleToUser() + " enabled=" + node.isEnabled()
                            + " clickable=" + node.isClickable() + " focused=" + node.isFocused()
                            + " text=" + knownLabel(node.getText()) + " description=" + knownLabel(node.getContentDescription())
                            + " bounds=" + bounds.toShortString());
                    for (int index = 0; index < node.getChildCount() && pending.size() + count < limit; index++) {
                        final var child = node.getChild(index); if (child != null) pending.addLast(child);
                    }
                } finally { node.recycle(); }
            }
            Log.i("P050PopupFixture", "window=" + window + " nodes=" + count + " truncated=" + !pending.isEmpty());
        } finally { while (!pending.isEmpty()) pending.removeFirst().recycle(); }
    }
    private static String knownLabel(CharSequence value) {
        if (value == null) return "none";
        for (String allowed : new String[]{"Paste", "Copy", "Cut", "Select all", "P050_SELECT", "P050_CURRENT",
                "P050_PRIVATE_OPTION_HJQ482", "P050_PRIVATE_PASTE_HJQ482"}) {
            if (allowed.contentEquals(value)) return allowed;
        }
        return "other";
    }
    private static String bounded(CharSequence value) {
        if (value == null) return "none";
        final String text = value.toString().replace('\n', '_').replace('\r', '_');
        return text.length() <= 64 ? text : text.substring(0, 64);
    }
    public static Bitmap capture(Context context, String name) throws Exception {
        final Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        if (bitmap != null) {
            final File directory = new File(context.getCacheDir(), "p050-capture-evidence");
            assertTrue(directory.isDirectory() || directory.mkdir());
            try (FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
        }
        return bitmap;
    }
    /** Match distinctive text edges, not whitespace which may survive in a theme-only surface. */
    public static double survivingTextEdges(Bitmap control, Bitmap measured, Rect bounds) {
        assertNotNull("Off capture must be real", control);
        final Rect valid = new Rect(bounds); assertTrue(valid.intersect(0, 0, control.getWidth()-1, control.getHeight()-1));
        int edges = 0, survived = 0;
        for (int y = valid.top; y < valid.bottom; y++) for (int x = valid.left; x < valid.right; x++) {
            final int left = control.getPixel(x, y), right = control.getPixel(x+1, y);
            if (distance(left, right) < 100) continue;
            edges++;
            if (measured != null && x+1 < measured.getWidth() && y < measured.getHeight()
                    && distance(left, measured.getPixel(x, y)) < 24
                    && distance(right, measured.getPixel(x+1, y)) < 24) survived++;
        }
        assertTrue("Off capture must contain actual glyph edges, not blank/placeholder pixels", edges > 20);
        return (double) survived / edges;
    }
    public static void awaitMatch(Context context, String name, Bitmap off, Rect bounds, boolean visible) throws Exception {
        final long until = SystemClock.elapsedRealtime()+5000;
        double last = -1;
        while (SystemClock.elapsedRealtime()<until) {
            final Bitmap measured = capture(context, name);
            try {
                last = survivingTextEdges(off, measured, bounds);
                if ((visible && measured != null && last > .9) || (!visible && last < .1)) return;
            } finally { if (measured != null) measured.recycle(); }
            SystemClock.sleep(60);
        }
        fail("Actual system capture glyph evidence " + name + " visible=" + visible + " last=" + last);
    }
    private static int distance(int one, int two) {
        return Math.max(Math.abs(Color.red(one)-Color.red(two)), Math.max(Math.abs(Color.green(one)-Color.green(two)), Math.abs(Color.blue(one)-Color.blue(two))));
    }
}
