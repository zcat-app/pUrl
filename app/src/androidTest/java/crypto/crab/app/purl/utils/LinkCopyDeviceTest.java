package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import android.content.ClipData;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;

@RunWith(AndroidJUnit4.class)
public final class LinkCopyDeviceTest {
    @Test public void exactLongValueIsHandedOffOnceWithSensitiveHint() {
        final String exact = "https://example.invalid/" + "x".repeat(65536) + "?q=%2f&q=é#🌍";
        final var seen = new AtomicReference<ClipData>();
        assertEquals(R.string.url_copied_private, LinkCopy.write(exact, () -> clip -> {
            assertTrue(seen.compareAndSet(null, clip));
        }));
        final var clip = seen.get();
        assertEquals(1, clip.getItemCount());
        assertEquals(exact, clip.getItemAt(0).getText().toString());
        assertTrue(clip.getDescription().getExtras().getBoolean("android.content.extra.IS_SENSITIVE"));
    }

    @Test public void distinguishNoServiceAndIndeterminateWriteWithoutRetry() {
        final var calls = new AtomicInteger();
        final String url = "https://example.invalid/";
        assertEquals(R.string.link_copy_unavailable, LinkCopy.write(url, () -> null));
        assertEquals(R.string.link_copy_unavailable, LinkCopy.write(url, () -> { throw new SecurityException(); }));
        assertEquals(R.string.link_copy_uncertain, LinkCopy.write(url, () -> clip -> {
            calls.incrementAndGet();
            throw new SecurityException();
        }));
        assertEquals(1, calls.get());
    }
}
