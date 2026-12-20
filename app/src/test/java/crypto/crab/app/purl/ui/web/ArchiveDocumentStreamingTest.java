package crypto.crab.app.purl.ui.web;

import static crypto.crab.app.purl.ui.web.ArchiveLinksCorpus.*;
import static org.junit.Assert.*;

import crypto.crab.app.purl.model.ArchiveLimits;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ArchiveDocumentStreamingTest {
    private static final ArchiveLimits LIMITS = ArchiveLimits.current();
    private static final String ROOT = part("<root>", "https://saved.invalid/page", "<html><a href='next'>Go</a>");
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static InputStream split(byte[] b, int size) {
        return new ByteArrayInputStream(b) {
            @Override public int read(byte[] out, int off, int len) {
                return super.read(out, off, Math.min(len, size));
            }
        };
    }

    private static String body(String type, String id, String encoding, String data) {
        return "Content-Type: " + type + "\r\nContent-ID: <" + id + ">\r\nContent-Location: " + id
                + "\r\nContent-Transfer-Encoding: " + encoding + "\r\n\r\n" + data;
    }

    private static ArchiveDocument.Streamed parse(byte[] b, int split, int decoded, OutputStream store) throws IOException {
        return ArchiveDocument.stream(split(b, split), LIMITS, decoded, store, () -> false);
    }

    private static byte[] hash(byte[] bytes) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(bytes);
    }

    @Test public void quotedPrintableUsesTheSameBytesAcrossProducerSplitsAndBudgets() throws Exception {
        var limits = crypto.crab.app.purl.model.ArchiveTestLimits.profile(64);
        for (int offset : new int[]{3996, 3997, 3998, 4095}) {
            String prefix = "x".repeat(offset);
            byte[] expected = (prefix + "=x").getBytes(StandardCharsets.US_ASCII);
            byte[] data = multipart("", body("text/html", "root", "quoted-printable", prefix + "==\r\nx"));
            for (int step : new int[]{1, 2, 3, 7, 3997, 4000, 4096, 9999}) {
                for (int bound = expected.length - 1; bound <= expected.length + 2; bound++) {
                    int budget = bound;
                    var output = new ByteArrayOutputStream();
                    if (budget < expected.length) {
                        assertThrows(ArchiveDocument.Limit.class, () -> ArchiveDocument.validateStream(
                                split(data, step), limits, budget, () -> false));
                        assertThrows(ArchiveDocument.Limit.class, () -> ArchiveDocument.stream(
                                split(data, step), limits, budget, output, () -> false));
                    } else {
                        assertEquals(ArchiveDocument.Format.MHT, ArchiveDocument.validateStream(
                                split(data, step), limits, budget, () -> false));
                        var stored = ArchiveDocument.stream(split(data, step), limits, budget, output, () -> false);
                        assertArrayEquals(expected, stored.html);
                        assertEquals(expected.length, stored.decodedBytes);
                    }
                }
            }
        }
    }

    @Test public void quotedPrintableResourceEmissionAndOmissionShareTheSameRule() throws Exception {
        String encoded = "a".repeat(3997) + "==\r\nx=3D=FF=\r\n z\t9\r\ny \t";
        byte[] expected = ("a".repeat(3997) + "=x=\u00ff z\t9\r\ny").getBytes(StandardCharsets.ISO_8859_1);
        byte[] data = multipart("", body("text/html", "root", "binary", "a"),
                body("text/css", "sheet", "quoted-printable", encoded),
                body("video/mp4", "unused", "quoted-printable", encoded));
        int exact = expected.length * 2 + 1;
        for (int split : new int[]{1, 7, 4096, 9999}) {
            var out = new ByteArrayOutputStream();
            assertEquals(ArchiveDocument.Format.MHT,
                    ArchiveDocument.validateStream(split(data, split), LIMITS, exact, () -> false));
            var stored = parse(data, split, exact, out);
            assertEquals(exact, stored.decodedBytes);
            assertArrayEquals(expected, out.toByteArray());
            assertArrayEquals(hash(expected), stored.chunkDigest(0));
            assertEquals(-1, stored.resources.get(1).offset);
            assertThrows(ArchiveDocument.Limit.class, () -> parse(data, split, exact - 1, new ByteArrayOutputStream()));
            assertThrows(ArchiveDocument.Limit.class, () -> ArchiveDocument.validateStream(
                    split(data, split), LIMITS, exact - 1, () -> false));
        }
    }

    @Test public void newQuotedPrintableWhitespaceBudgetAppliesEvenToDiscardedTails() throws Exception {
        for (int extra : new int[]{0, 1}) {
            byte[] data = multipart("", ROOT, body("text/css", "blank", "quoted-printable",
                    "a" + " ".repeat(ArchiveDocument.HTML_LIMIT + extra)));
            if (extra == 0) {
                var out = new ByteArrayOutputStream();
                parse(data, 4096, LIMITS.inputBytes, out);
                assertArrayEquals(new byte[]{'a'}, out.toByteArray());
                ArchiveDocument.validateStream(split(data, 4096), LIMITS, LIMITS.inputBytes, () -> false);
            } else {
                assertThrows(ArchiveDocument.Limit.class, () -> parse(data, 4096, LIMITS.inputBytes, new ByteArrayOutputStream()));
                assertThrows(ArchiveDocument.Limit.class, () -> ArchiveDocument.validateStream(
                        split(data, 4096), LIMITS, LIMITS.inputBytes, () -> false));
            }
        }
    }

    @Test public void newValidationAndStoreRefusePartBasesEvenWhenIgnoredByOrdinaryBrowser() throws Exception {
        for (String type : new String[]{"image/png", "video/mp4"}) {
            byte[] data = multipart("", ROOT, "Content-Base: https://other.invalid/\r\n"
                    + body(type, "pic", "binary", "data"));
            assertEquals(ArchiveDocument.Format.MHT, ArchiveDocument.read(split(data, 3), () -> false).format);
            assertEquals(ArchiveDocument.Format.MHT, ArchiveDocument.validateOwnedSnapshot(data, () -> false));
            assertThrows(IOException.class, () -> ArchiveDocument.validateStream(
                    split(data, 7), LIMITS, LIMITS.inputBytes, () -> false));
            assertThrows(IOException.class, () -> parse(data, 7, LIMITS.inputBytes, new ByteArrayOutputStream()));
        }
    }

    @Test public void offsetsHashesAndCountsSpanPartsAndIncludeDiscardedBodies() throws Exception {
        byte[] image = new byte[32767];
        new java.util.Random(1).nextBytes(image);
        byte[] data = multipart("", ROOT,
                body("image/png", "pic", "base64", Base64.getMimeEncoder().encodeToString(image)),
                body("video/mp4", "unused", "base64", "YWJjZA=="),
                body("text/css", "sheet", "quoted-printable", "=41=\r\n=42=43"));
        var expected = new ByteArrayOutputStream();
        expected.write(image);
        expected.write(new byte[]{65, 66, 67});
        int decoded = "<html><a href='next'>Go</a>".length() + expected.size() + 4;
        for (int step : new int[]{1, 2, 3, 4095, 8192}) {
            var out = new ByteArrayOutputStream();
            var result = parse(data, step, decoded, out);
            assertEquals(decoded, result.decodedBytes);
            assertEquals(expected.size(), result.storedBytes);
            assertEquals(0, result.resources.get(0).offset);
            assertEquals(-1, result.resources.get(1).offset);
            assertEquals(4, result.resources.get(1).length);
            assertEquals(image.length, result.resources.get(2).offset);
            assertArrayEquals(expected.toByteArray(), out.toByteArray());
            assertArrayEquals(hash(Arrays.copyOf(out.toByteArray(), 32768)), result.chunkDigest(0));
            assertArrayEquals(hash(new byte[]{66, 67}), result.chunkDigest(1));
            assertArrayEquals(hash(data), result.sourceDigest());
            assertEquals("https://saved.invalid/next", result.document.index.links.get(0).url);
            assertEquals(ArchiveDocument.Format.MHT,
                    ArchiveDocument.validateStream(split(data, step), LIMITS, decoded, () -> false));
            assertThrows(ArchiveDocument.Limit.class, () -> parse(data, step, decoded - 1, new ByteArrayOutputStream()));
            assertThrows(ArchiveDocument.Limit.class,
                    () -> ArchiveDocument.validateStream(split(data, step), LIMITS, decoded - 1, () -> false));
        }
    }

    @Test public void invalidBodiesAndAmbiguousIdentitiesNeverProduceAStore() {
        String omitted = body("video/mp4", "unused", "base64", "QQ==");
        byte[] full = multipart("", ROOT, omitted);
        for (byte[] bytes : new byte[][]{
                multipart("", ROOT, omitted, omitted.replace("Location: unused", "Location: other")),
                multipart("", ROOT, omitted, omitted.replace("<unused>", "<other>")),
                multipart("", ROOT, "Content-Base: https://other.invalid/\r\n" + omitted),
                multipart("", ROOT, omitted + "\r\n".repeat(9000) + "QQ=="),
                multipart("", ROOT, omitted.substring(0, omitted.length() - 1)),
                multipart("", ROOT, body("video/mp4", "v", "quoted-printable", "x\ny")),
                Arrays.copyOf(full, full.length - 12)}) {
            assertThrows(IOException.class, () -> parse(bytes, 7, LIMITS.inputBytes, new ByteArrayOutputStream()));
        }
    }

    @Test public void exactPartAndHtmlBoundaries() throws Exception {
        for (int count : new int[]{255, 256, 257}) {
            String[] parts = new String[count];
            parts[0] = ROOT;
            for (int i = 1; i < count; i++) parts[i] = body("video/mp4", "v" + i, "binary", "x");
            byte[] data = multipart("", parts);
            if (count > 256)
                assertThrows(IOException.class, () -> parse(data, 101, LIMITS.inputBytes, new ByteArrayOutputStream()));
            else assertEquals(count, parse(data, 101, LIMITS.inputBytes, new ByteArrayOutputStream()).document.index.parts);
        }
        for (int delta : new int[]{-1, 0, 1}) {
            int length = ArchiveDocument.HTML_LIMIT + delta;
            byte[] data = archive("x".repeat(length), "https://saved.invalid/");
            if (delta > 0)
                assertThrows(IOException.class, () -> parse(data, 4093, LIMITS.inputBytes, new ByteArrayOutputStream()));
            else assertEquals(length, parse(data, 4093, LIMITS.inputBytes, new ByteArrayOutputStream()).html.length);
        }
    }

    @Test public void epilogueIsHashedAndBoundedAndFileReceiptMustMatch() throws Exception {
        byte[] data = Arrays.copyOf(multipart("", ROOT), LIMITS.inputBytes);
        var file = temp.newFile();
        try (var out = new FileOutputStream(file)) { out.write(data); }
        var digest = hash(data);
        var doc = ArchiveDocument.read(file, LIMITS, data.length, digest, () -> false);
        assertEquals(data.length, doc.index.bytes);
        assertArrayEquals(digest, doc.sourceDigest());
        assertThrows(IOException.class, () -> ArchiveDocument.read(file, LIMITS, data.length - 1, digest, () -> false));
        digest[0] ^= 1;
        assertThrows(IOException.class, () -> ArchiveDocument.read(file, LIMITS, data.length, digest, () -> false));
        assertThrows(IOException.class, () -> ArchiveDocument.read(split(Arrays.copyOf(data, data.length + 1), 1024), () -> false));
    }

    @Test public void refusalOnWriteFailureCancellationAndNoProgress() {
        byte[] bytes = multipart("", ROOT, body("text/css", "s", "binary", "x".repeat(10000)));
        assertThrows(IOException.class, () -> parse(bytes, 13, LIMITS.inputBytes, new OutputStream() {
            @Override public void write(int b) throws IOException { throw new IOException("full"); }
        }));
        var cancel = new AtomicBoolean();
        assertThrows(InterruptedIOException.class, () -> ArchiveDocument.stream(split(bytes, 13), LIMITS,
                LIMITS.inputBytes, new OutputStream() {
                    @Override public void write(int b) { cancel.set(true); }
                }, cancel::get));
        assertThrows(IOException.class, () -> ArchiveDocument.read(new ByteArrayInputStream(bytes) {
            @Override public int read(byte[] out, int off, int len) { return 0; }
        }, () -> false));
    }

    @Test public void standaloneAndSavedWebViewAgreeAcrossPaths() throws Exception {
        try (var saved = getClass().getResourceAsStream("/p034/webview-synthetic.mht")) {
            for (byte[] bytes : new byte[][]{saved.readAllBytes(),
                    "<html><img src='https://missing.invalid/pic'>".getBytes(StandardCharsets.UTF_8)}) {
                var store = new ByteArrayOutputStream();
                var result = parse(bytes, 1, LIMITS.inputBytes, store);
                var legacy = ArchiveDocument.rawSource(bytes, () -> false);
                assertEquals(legacy.format, result.document.format);
                assertArrayEquals(legacy.root.html, result.html);
                assertEquals(legacy.parts.size(), result.document.index.parts);
                assertEquals(legacy.format, ArchiveDocument.validateOwnedSnapshot(bytes, () -> false));
                if (legacy.format == ArchiveDocument.Format.HTML) assertEquals(0, store.size());
            }
        }
    }
}
