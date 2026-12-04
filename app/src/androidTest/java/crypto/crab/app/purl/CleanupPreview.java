package crypto.crab.app.purl;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Base64;
import android.view.Choreographer;
import android.view.View;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assert;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Opt-in full-screen captures from the synthetic cleanup device tests. */
public final class CleanupPreview {
    private static final String STATUS_KEY = "purlPngChunk";
    private static final int CAPTURE_STATUS = 7;
    private static final int MAX_PNG_BYTES = 16 * 1024 * 1024;
    private static final int CHUNK_BYTES = 12 * 1024;

    private CleanupPreview() { }

    public static boolean enabled() {
        return "true".equals(InstrumentationRegistry.getArguments().getString("purlCleanupCapture"));
    }

    public static void capture(Context context, String name) {
        capture(context, name, null);
    }

    /** The caller observes its requested scene. When supplied, its window commits that scene before capture. */
    public static void capture(Context context, String name, View scene) {
        if (!enabled()) return;
        final String selection = InstrumentationRegistry.getArguments().getString("purlCleanupCaptureOnly");
        if (selection != null && !java.util.Arrays.asList(selection.split(",")).contains(name)) return;
        final Bitmap image = takeSettledScreenshot(scene);
        try {
            final int scale = Math.round(context.getResources().getConfiguration().fontScale * 100);
            streamScreenshot(image, "purl-cleanup-previews", name + "-" + scale + ".png");
        } finally {
            image.recycle();
        }
    }

    /** Writes the capture to am instrument -w -r without depending on shell file access. */
    public static void streamScreenshot(Bitmap image, String folder, String name) {
        Assert.assertTrue("Unexpected capture folder", folder.equals("purl-cleanup-previews")
                || folder.equals("webview-provider-failure"));
        Assert.assertTrue("Unsafe capture name", name.matches("[A-Za-z0-9_-]{1,120}\\.png"));
        final var encoded = new ByteArrayOutputStream();
        Assert.assertTrue("Could not encode " + name, image.compress(Bitmap.CompressFormat.PNG, 100, encoded));
        final byte[] png = encoded.toByteArray();
        Assert.assertTrue("Capture exceeds the instrumentation transfer limit: " + name,
                png.length > 0 && png.length <= MAX_PNG_BYTES);
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException failure) {
            throw new AssertionError("SHA-256 unavailable", failure);
        }
        final String pngHash = DeviceTestDigest.hex(digest.digest(png));
        final int count = (png.length + CHUNK_BYTES - 1) / CHUNK_BYTES;
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        for (int index = 0; index < count; index++) {
            final int offset = index * CHUNK_BYTES;
            final int length = Math.min(CHUNK_BYTES, png.length - offset);
            digest.update(png, offset, length);
            final String chunkHash = DeviceTestDigest.hex(digest.digest());
            final String data = Base64.encodeToString(png, offset, length, Base64.NO_WRAP);
            final var status = new Bundle();
            status.putString(STATUS_KEY, folder + " " + name + " " + (index + 1) + " " + count + " "
                    + pngHash + " " + chunkHash + " " + data);
            instrumentation.sendStatus(CAPTURE_STATUS, status);
        }
    }

    public static Bitmap takeSettledScreenshot(View scene) {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        if (scene == null) instrumentation.waitForIdleSync();
        return stableScreenshot(instrumentation, scene);
    }

    private static Bitmap stableScreenshot(Instrumentation instrumentation, View scene) {
        final var automation = instrumentation.getUiAutomation();
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        Bitmap previous = null;
        int matchingFrames = 0;
        try {
            while (SystemClock.elapsedRealtime() < deadline) {
                awaitFrame(instrumentation, scene);
                final Bitmap current = automation.takeScreenshot();
                Assert.assertNotNull("Device screenshot unavailable", current);
                matchingFrames = previous != null && previous.sameAs(current) ? matchingFrames + 1 : 0;
                if (matchingFrames == 2) return current;
                if (previous != null) previous.recycle();
                previous = current;
            }
        } finally {
            if (previous != null) previous.recycle();
        }
        throw new AssertionError("The composed screenshot did not settle on three consecutive frames");
    }

    private static void awaitFrame(Instrumentation instrumentation, View scene) {
        final var committed = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> {
            if (scene != null) {
                Assert.assertTrue("The captured window is attached and showing", scene.isAttachedToWindow() && scene.isShown());
                if (scene.isHardwareAccelerated()) {
                    scene.getViewTreeObserver().registerFrameCommitCallback(committed::countDown);
                    scene.invalidate();
                    return;
                }
            }
            // Software and callers without an explicit window still sample distinct display frames.
            final var choreographer = Choreographer.getInstance();
            choreographer.postFrameCallback(time -> choreographer.postFrameCallback(next -> committed.countDown()));
        });
        try {
            Assert.assertTrue("The captured scene drew a frame", committed.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for the preview frame", interrupted);
        }
    }
}
