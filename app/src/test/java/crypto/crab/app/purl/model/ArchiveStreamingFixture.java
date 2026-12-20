package crypto.crab.app.purl.model;

import crypto.crab.app.purl.ui.web.ArchiveDocument;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.Arrays;

/** Host main for a small -Xmx. Arguments: exact 64/128 MiB flat MHT (one short
 * HTML root followed by Base64 image/png or application/octet-stream bodies),
 * new private scratch output path, and the input size in MiB. */
public final class ArchiveStreamingFixture {
    public static void main(String[] args) throws Exception {
        File input = new File(args[0]), output = new File(args[1]);
        var limits = ArchiveLimits.future(Integer.parseInt(args[2]));
        if (input.length() != limits.inputBytes || !output.createNewFile()) throw new AssertionError();
        var digest = MessageDigest.getInstance("SHA-256");
        byte[] chunk = new byte[ArchiveDocument.CHUNK_BYTES];
        try (var in = new FileInputStream(input)) {
            for (int n; (n = in.read(chunk)) != -1;) digest.update(chunk, 0, n);
        }
        byte[] expected = digest.digest();
        var browser = ArchiveDocument.read(input, limits, input.length(), expected, () -> false);
        try (var in = new FileInputStream(input)) {
            if (ArchiveDocument.validateStream(in, limits, limits.inputBytes, () -> false) != ArchiveDocument.Format.MHT)
                throw new AssertionError();
        }
        ArchiveDocument.Streamed result;
        try (var in = new FileInputStream(input); var out = new FileOutputStream(output)) {
            result = ArchiveDocument.stream(in, limits, limits.inputBytes, out, () -> false);
            out.getFD().sync();
        }
        if (!Arrays.equals(expected, result.sourceDigest()) || result.storedBytes != output.length()
                || browser.index.parts != result.resources.size() + 1 || result.resources.isEmpty())
            throw new AssertionError();
        int stored = 0, decoded = result.html.length;
        for (var part : result.resources) {
            decoded += part.length;
            if ("image/png".equals(part.mimeType)) {
                if (part.offset != stored) throw new AssertionError();
                stored += part.length;
            } else if (part.offset != -1 || !"application/octet-stream".equals(part.mimeType))
                throw new AssertionError();
        }
        if (stored != result.storedBytes || decoded != result.decodedBytes) throw new AssertionError();
        try (var in = new FileInputStream(output)) {
            int index = 0;
            for (int remaining = stored; remaining > 0;) {
                int n = Math.min(remaining, chunk.length);
                if (in.read(chunk, 0, n) != n) throw new AssertionError();
                digest.update(chunk, 0, n);
                if (!Arrays.equals(digest.digest(), result.chunkDigest(index++))) throw new AssertionError();
                remaining -= n;
            }
        }
        System.out.printf("input=%d parts=%d decoded=%d stored=%d heapLimit=%d%n",
                browser.index.bytes, browser.index.parts, decoded, stored, Runtime.getRuntime().maxMemory());
    }
}
