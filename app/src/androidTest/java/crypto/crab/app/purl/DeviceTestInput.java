package crypto.crab.app.purl;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Bounded fixture reads using APIs actually present on the minimum Android version. */
public final class DeviceTestInput {
    private DeviceTestInput() { }
    /** Caller retains stream ownership. No unbounded read, no progress retry, no truncation. */
    public static byte[] readBounded(InputStream input, int maximum) throws IOException {
        if (maximum < 1 || maximum > 65536) throw new IllegalArgumentException("Fixture read bound");
        final var output = new ByteArrayOutputStream(Math.min(maximum, 2048));
        final var buffer = new byte[2048];
        for (;;) {
            final int count = input.read(buffer, 0, Math.min(buffer.length, maximum - output.size() + 1));
            if (count == -1) return output.toByteArray();
            if (count <= 0 || count > maximum - output.size()) throw new IOException("Fixture exceeds bound or made no progress");
            output.write(buffer, 0, count);
        }
    }
}
