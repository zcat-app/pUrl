package crypto.crab.app.purl.i2p;

import net.i2p.I2PAppContext;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ProtocolException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.util.Arrays;
import java.util.Collections;
import java.util.Properties;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLServerSocket;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;

import static org.junit.Assert.*;

/** Owned wire/file fixtures only. No public router, global provider registration or real signer key.
 * Signed SU3 bytes use independent JCA SHA-512 + NONEwithRSA, not SU3File.write/verify.
 * Conventional SHA512withRSA is a deliberate verified fixture negative for this raw-digest format.
 * These tests prove helper admission/I/O; actual Router import/Stop remains a separate device gate. */
public final class I2pReseedBootstrapTest {
    private static final String SIGNER = "fixture@p046.invalid";
    private static final long NOW = System.currentTimeMillis();
    private static KeyPair keys;
    private static HeldCertificate certificate;
    private static byte[] zip;
    @BeforeClass public static void privateFixtureSigner() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(4096); keys = generator.generateKeyPair();
        certificate = new HeldCertificate.Builder().keyPair(keys).commonName(SIGNER).addSubjectAlternativeName("localhost").build();
        var output = new ByteArrayOutputStream();
        try (var archive = new ZipOutputStream(output)) {
            archive.putNextEntry(new ZipEntry("fixture.txt")); archive.write("signed owned fixture".getBytes(StandardCharsets.US_ASCII)); archive.closeEntry();
        }
        zip = output.toByteArray();
    }

    @Test(timeout = 30000) public void oneTlsGetFreshSignedPositiveImportAndExactReaderClosure() throws Exception {
        byte[] signed = signed(SIGNER, 0, 3, Long.toString(NOW / 1000));
        assertJcaSignature(signed, true);
        try (var owner = new Owner(); var wire = new Wire(reply(signed), false)) {
            var phase = new AtomicReference<String>(); var imports = new AtomicInteger(); var input = new AtomicReference<InputStream>();
            Path path;
            try (var payload = fetch(wire, owner, phase, 5000, call -> { })) {
                path = payload.path; assertArrayEquals(signed, Files.readAllBytes(path));
                var result = I2pReseedBootstrap.verifyAndImport(owner.context, payload, SIGNER, () -> { }, phase::set, () -> NOW, stream -> {
                    imports.incrementAndGet(); input.set(stream); assertArrayEquals(signed, all(stream)); return 20;
                });
                assertEquals(20, result.importedCount); assertEquals(signed.length, result.receivedBytes); assertEquals(NOW / 1000, result.signedEpoch);
                assertEquals(1, imports.get()); closed(input.get()); assertTrue(Files.exists(path));
            }
            assertFalse(Files.exists(path)); assertEquals(1, wire.gets.get()); assertEquals(1, wire.dials.get());
            assertTrue(wire.request.get().startsWith("GET /i2pseeds.su3?netid=2 HTTP/1.1\r\n"));
            assertTrue(wire.request.get().contains("Accept-Encoding: identity\r\n"));
            assertEquals(1, wire.request.get().split("(?i)\\r\\nUser-Agent: ", -1).length - 1);
            assertTrue(wire.request.get().contains("\r\nUser-Agent: Wget/1.11.4\r\n"));
            assertEquals("signed-import-complete", phase.get());
        }
    }

    @Test(timeout = 60000) public void allNon200ResponsesHaveExactlyOneGetAndZeroRedirectDestinationDnsOrDial() throws Exception {
        try (var owner = new Owner(); var destination = new Wire(reply(new byte[]{1}), false)) {
            int[] codes = {301, 302, 303, 307, 308, 401, 403, 407, 408, 421, 503, 503, 503};
            String[] retry = {"", "", "", "", "", "", "", "", "", "", "0", "00", "99999999999999999999999999"};
            for (int i = 0; i < codes.length; i++) {
                var dnsOther = new AtomicInteger(); var phase = new AtomicReference<String>();
                String header = "HTTP/1.1 " + codes[i] + " Refused\r\nLocation: " + destination.url("other.invalid")
                        + "\r\nRetry-After: " + retry[i] + "\r\nContent-Length: 1\r\nConnection: close\r\n\r\nx";
                try (var wire = new Wire(header.getBytes(StandardCharsets.US_ASCII), false)) {
                    OkHttpClient.Builder builder = trusted().dns(host -> {
                        if (!host.equals("localhost")) dnsOther.incrementAndGet();
                        return Collections.singletonList(InetAddress.getByName("127.0.0.1"));
                    });
                    IOException failure = refusal(() -> I2pReseedBootstrap.fetch(builder, wire.url("localhost"), owner.root.toFile(), () -> { }, phase::set, 5000, call -> { }));
                    assertTrue("case" + i + " wrong primitive", failure instanceof ProtocolException);
                    assertEquals("case" + i, "https-status-" + codes[i], phase.get());
                    assertEquals("case" + i, 1, wire.gets.get()); assertEquals("case" + i, 1, wire.dials.get());
                    assertEquals("case" + i, 1, wire.request.get().split("(?i)\\r\\nUser-Agent: ", -1).length - 1);
                    assertTrue("case" + i, wire.request.get().contains("\r\nUser-Agent: Wget/1.11.4\r\n"));
                    assertEquals("case" + i, 0, dnsOther.get()); assertEquals("case" + i, 0, destination.dials.get());
                    owner.noPayload();
                }
            }
        }
    }

    @Test(timeout = 30000) public void untrustedChainAndWrongHostnameRefuseBeforeHttpGet() throws Exception {
        try (var owner = new Owner(); var untrusted = new Wire(reply(new byte[]{1}), false)) {
            IOException failure = refusal(() -> I2pReseedBootstrap.fetch(new OkHttpClient.Builder(), untrusted.url("localhost"), owner.root.toFile(), () -> { }, code -> { }, 5000, call -> { }));
            assertTrue(failure.toString(), hasCause(failure, SSLHandshakeException.class));
            assertEquals(1, untrusted.dials.get()); assertEquals(0, untrusted.gets.get()); owner.noPayload();
        }
        try (var owner = new Owner(); var wrongHost = new Wire(reply(new byte[]{1}), false)) {
            var builder = trusted().dns(host -> Collections.singletonList(InetAddress.getByName("127.0.0.1")));
            IOException failure = refusal(() -> I2pReseedBootstrap.fetch(builder, wrongHost.url("wrong.invalid"), owner.root.toFile(), () -> { }, code -> { }, 5000, call -> { }));
            assertTrue(failure.toString(), hasCause(failure, SSLPeerUnverifiedException.class));
            assertEquals(1, wrongHost.dials.get()); assertEquals(0, wrongHost.gets.get()); owner.noPayload();
        }
    }

    @Test(timeout = 60000) public void encodingAmbiguousFramingTruncationAndBoundsRefuseWithoutRetainedBytes() throws Exception {
        String[] headers = {
                "Content-Encoding: gzip\r\nContent-Length: 1", "Transfer-Encoding: chunked", "Content-Length: 1\r\nContent-Length: 1",
                "Content-Length: -1", "Content-Length: 9999999", "Content-Length: 2", "X-Padding: " + String.join("", Collections.nCopies(17000, "a"))};
        String[] phases = {"https-framing", "https-framing", "https-framing", "https-framing", "https-framing", "https-body", "https-framing"};
        try (var owner = new Owner()) {
            for (int i = 0; i < headers.length; i++) {
                String response = "HTTP/1.1 200 OK\r\n" + headers[i] + "\r\nConnection: close\r\n\r\nx";
                try (var wire = new Wire(response.getBytes(StandardCharsets.US_ASCII), false)) {
                    var phase = new AtomicReference<String>(); refusal(() -> fetch(wire, owner, phase, 5000, call -> { }));
                    assertEquals("case" + i, phases[i], phase.get()); assertEquals("case" + i, 1, wire.gets.get()); owner.noPayload();
                }
            }
            byte[] over = new byte[I2pReseedBootstrap.MAX_BYTES + 1];
            var response = new ByteArrayOutputStream(); response.write("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII)); response.write(over);
            try (var wire = new Wire(response.toByteArray(), false)) {
                var phase = new AtomicReference<String>(); IOException failure = refusal(() -> fetch(wire, owner, phase, 5000, call -> { }));
                assertEquals("response-body-bound", failure.getMessage()); assertEquals("https-body", phase.get()); assertEquals(1, wire.gets.get()); owner.noPayload();
            }
        }
    }

    @Test(timeout = 30000) public void exactOneMiBAndCloseDelimitedBodyEofAreAccepted() throws Exception {
        byte[] body = new byte[I2pReseedBootstrap.MAX_BYTES];
        for (boolean declared : new boolean[]{true, false}) {
            var response = new ByteArrayOutputStream();
            response.write(("HTTP/1.1 200 OK\r\n" + (declared ? "Content-Length: " + body.length + "\r\n" : "")
                    + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII)); response.write(body);
            try (var owner = new Owner(); var wire = new Wire(response.toByteArray(), false)) {
                try (var payload = fetch(wire, owner, new AtomicReference<>(), 5000, call -> { })) {
                    assertEquals(body.length, payload.size); assertArrayEquals(body, Files.readAllBytes(payload.path));
                }
                assertEquals(1, wire.gets.get()); owner.noPayload();
            }
        }
    }

    @Test(timeout = 30000) public void slowBodyTimeoutAndExplicitCancelCloseRealSocketAndStaging() throws Exception {
        for (boolean cancel : new boolean[]{false, true}) {
            try (var owner = new Owner(); var wire = new Wire(new byte[0], true)) {
                var executor = Executors.newSingleThreadExecutor(); var call = new AtomicReference<Call>();
                try {
                    var future = executor.submit(() -> fetch(wire, owner, new AtomicReference<>(), cancel ? 5000 : 1000, call::set));
                    assertTrue("body not entered", wire.bodyStarted.await(5, TimeUnit.SECONDS));
                    if (cancel) { assertNotNull(call.get()); call.get().cancel(); }
                    try { future.get(6, TimeUnit.SECONDS); fail("slow/cancel result accepted"); }
                    catch (ExecutionException failed) {
                        assertTrue(failed.getCause().toString(), failed.getCause() instanceof IOException);
                        if (!cancel) assertTrue(hasCause(failed.getCause(), java.io.InterruptedIOException.class));
                    }
                    assertTrue("actual socket not closed", wire.peerClosed.await(5, TimeUnit.SECONDS));
                    assertEquals(1, wire.gets.get()); owner.noPayload();
                } finally { executor.shutdownNow(); assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS)); }
            }
        }
    }

    @Test(timeout = 30000) public void plainZipCorruptAndUnknownSignerNeverInvokeImporter() throws Exception {
        byte[] good = signed(SIGNER, 0, 3, Long.toString(NOW / 1000)); byte[] corrupt = good.clone(); corrupt[corrupt.length - 1] ^= 1;
        byte[] conventional = signed(SIGNER, 0, 3, Long.toString(NOW / 1000), false);
        assertJcaSignature(conventional, false); // Genuine conventional signature, wrong SU3 representation.
        byte[][] cases = {zip, corrupt, signed("unknown@p046.invalid", 0, 3, Long.toString(NOW / 1000)), conventional};
        for (int i = 0; i < cases.length; i++) {
            try (var owner = new Owner(); var payload = owner.payload(cases[i])) {
                var imports = new AtomicInteger(); var phase = new AtomicReference<String>();
                IOException failure = refusal(() -> I2pReseedBootstrap.verifyAndImport(owner.context, payload, SIGNER, () -> { }, phase::set, () -> NOW, input -> { imports.incrementAndGet(); return 20; }));
                assertEquals("case" + i, 0, imports.get());
                if (i == 0) assertEquals("su3-only", failure.getMessage());
                if (i == 1 || i == 3) assertEquals("su3-signature-refused", failure.getMessage());
                if (i == 2) assertTrue(failure.getMessage(), failure.getMessage().startsWith("unknown signer:"));
            }
        }
    }

    @Test(timeout = 60000) public void validSignaturesWithWrongSignerContentOrVersionRemainRefused() throws Exception {
        String[] versions = {Long.toString(NOW / 1000), Long.toString(NOW / 1000), "legacy", "1399999999",
                Long.toString((NOW - I2pReseedBootstrap.MAX_AGE_MS) / 1000 - 1), Long.toString((NOW + I2pReseedBootstrap.MAX_FUTURE_MS) / 1000 + 1)};
        String[] codes = {"su3-signer-refused", "su3-content-refused", "su3-version-format", "su3-version-range", "su3-version-age", "su3-version-age"};
        for (int i = 0; i < versions.length; i++) {
            try (var owner = new Owner(); var payload = owner.payload(signed(SIGNER, i == 1 ? 1 : 0, 3, versions[i]))) {
                var imports = new AtomicInteger(); String expectedSigner = i == 0 ? "another@p046.invalid" : SIGNER;
                IOException failure = refusal(() -> I2pReseedBootstrap.verifyAndImport(owner.context, payload, expectedSigner, () -> { }, code -> { }, () -> NOW, input -> { imports.incrementAndGet(); return 20; }));
                assertEquals("case" + i, codes[i], failure.getMessage()); assertEquals("case" + i, 0, imports.get());
            }
        }
        try (var owner = new Owner(); var payload = owner.payload(signed(SIGNER, 0, 1, Long.toString(NOW / 1000)))) {
            assertEquals("su3-content-refused", refusal(() -> I2pReseedBootstrap.verifyAndImport(owner.context, payload, SIGNER, () -> { }, code -> { }, () -> NOW, input -> { fail("wrong content imported"); return 20; })).getMessage());
        }
    }

    @Test(timeout = 30000) public void payloadReplacementAndSymlinkPreserveBorrowedBytesAndRefuseImport() throws Exception {
        // Early refusal must not pretend the post-verification swap occurred or delete the original.
        byte[] early = signed(SIGNER, 0, 3, Long.toString(NOW / 1000)); early[early.length - 1] ^= 1;
        try (var owner = new Owner(); var payload = owner.payload(early)) {
            Path moved = owner.root.resolve("held-owned.su3"); Path borrowed = Files.createTempFile("p046-borrowed-", ".bin");
            byte[] foreign = "borrowed must survive".getBytes(StandardCharsets.US_ASCII); Files.write(borrowed, foreign);
            var didMove = new AtomicBoolean(); Throwable primary = null;
            try {
                IOException failure = refusal(() -> I2pReseedBootstrap.verifyAndImport(owner.context, payload, SIGNER, () -> { }, code -> {
                    if (code.equals("su3-verified")) fail("early refusal reached swap phase");
                }, () -> NOW, input -> { fail("early refusal imported"); return 20; }));
                assertEquals("su3-signature-refused", failure.getMessage());
                assertFalse(didMove.get()); assertFalse(Files.exists(moved));
                assertArrayEquals(early, Files.readAllBytes(payload.path)); assertArrayEquals(foreign, Files.readAllBytes(borrowed));
            } catch (Exception | Error failure) { primary = failure; throw failure; }
            finally { rollbackSwap(payload, moved, borrowed, didMove.get(), primary); }
            assertArrayEquals(early, Files.readAllBytes(payload.path)); assertFalse(Files.exists(borrowed));
        }
        // Actual filesystem cleanup failure must be suppressed onto the original assertion.
        try (var owner = new Owner(); var payload = owner.payload(new byte[]{7})) {
            Path borrowed = Files.createTempFile("p046-retired-borrowed-", ".bin"); Files.delete(borrowed);
            var primary = new AssertionError("fixture-primary");
            try {
                try { throw primary; }
                finally { rollbackSwap(payload, owner.root.resolve("never-moved.su3"), borrowed, false, primary); }
            } catch (AssertionError observed) {
                assertSame(primary, observed); assertEquals(1, observed.getSuppressed().length);
                assertTrue(observed.getSuppressed()[0] instanceof java.nio.file.NoSuchFileException);
            }
            payload.unchanged(); assertArrayEquals(new byte[]{7}, Files.readAllBytes(payload.path));
        }
        for (boolean symlink : new boolean[]{false, true}) {
            try (var owner = new Owner(); var payload = owner.payload(signed(SIGNER, 0, 3, Long.toString(NOW / 1000)))) {
                Path moved = owner.root.resolve("held-owned.su3"); Path borrowed = Files.createTempFile("p046-borrowed-", ".bin");
                byte[] foreign = "borrowed must survive".getBytes(StandardCharsets.US_ASCII); Files.write(borrowed, foreign);
                var imports = new AtomicInteger(); var didMove = new AtomicBoolean(); Throwable primary = null;
                try {
                    IOException failure = refusal(() -> I2pReseedBootstrap.verifyAndImport(owner.context, payload, SIGNER, () -> { }, code -> {
                        if (code.equals("su3-verified")) {
                            try {
                                Files.move(payload.path, moved); didMove.set(true);
                                if (symlink) Files.createSymbolicLink(payload.path, borrowed); else Files.copy(borrowed, payload.path);
                            } catch (IOException failed) { throw new AssertionError(failed); }
                        }
                    }, () -> NOW, input -> { imports.incrementAndGet(); return 20; }));
                    assertEquals("payload-identity-changed", failure.getMessage()); assertEquals(0, imports.get());
                    assertTrue(didMove.get()); assertEquals("payload-identity-changed", refusal(payload::close).getMessage());
                    assertArrayEquals(foreign, Files.readAllBytes(borrowed)); assertTrue(Files.exists(moved));
                } catch (Exception | Error failure) { primary = failure; throw failure; }
                finally { rollbackSwap(payload, moved, borrowed, didMove.get(), primary); }
                assertFalse(Files.exists(moved)); assertFalse(Files.exists(borrowed)); payload.unchanged();
            }
        }
    }

    @Test(timeout = 30000) public void sameFileByteMutationAndImporterFailureCloseReadersWithoutAcceptance() throws Exception {
        for (String mutationPhase : new String[]{"su3-verified", "signed-import"}) {
            try (var owner = new Owner(); var payload = owner.payload(signed(SIGNER, 0, 3, Long.toString(NOW / 1000)))) {
                var imports = new AtomicInteger();
                IOException failure = refusal(() -> I2pReseedBootstrap.verifyAndImport(owner.context, payload, SIGNER, () -> { }, code -> {
                    if (code.equals(mutationPhase)) try { assertTrue(payload.path.toFile().setWritable(true)); Files.write(payload.path, new byte[]{1}); }
                    catch (IOException failed) { throw new AssertionError(failed); }
                }, () -> NOW, input -> { imports.incrementAndGet(); return 20; }));
                assertEquals(mutationPhase, "payload-bytes-changed", failure.getMessage()); assertEquals(mutationPhase, 0, imports.get());
            }
        }
        try (var owner = new Owner(); var payload = owner.payload(signed(SIGNER, 0, 3, Long.toString(NOW / 1000)))) {
            var cancelled = new AtomicBoolean(); var imports = new AtomicInteger();
            try {
                I2pReseedBootstrap.verifyAndImport(owner.context, payload, SIGNER,
                        () -> { if (cancelled.get()) throw new CancellationException("owned-import-cancel"); },
                        code -> { if (code.equals("signed-import")) cancelled.set(true); }, () -> NOW,
                        input -> { imports.incrementAndGet(); return 20; });
                fail("cancelled authority reached importer");
            } catch (CancellationException expected) { assertEquals("owned-import-cancel", expected.getMessage()); }
            assertEquals(0, imports.get());
        }
        for (boolean throwImport : new boolean[]{false, true}) {
            try (var owner = new Owner(); var payload = owner.payload(signed(SIGNER, 0, 3, Long.toString(NOW / 1000)))) {
                var input = new AtomicReference<InputStream>();
                IOException failure = refusal(() -> I2pReseedBootstrap.verifyAndImport(owner.context, payload, SIGNER, () -> { }, code -> { }, () -> NOW, stream -> {
                    input.set(stream); assertTrue(stream.read() >= 0); if (throwImport) throw new IOException("fixture-import-refusal"); return 19;
                }));
                assertEquals(throwImport ? "fixture-import-refusal" : "signed-import-count", failure.getMessage()); closed(input.get());
            }
        }
    }

    @Test(timeout = 30000) public void delayedPeerAdmissionAndCancelWaitDoNotFetchAgain() throws Exception {
        try (var owner = new Owner(); var wire = new Wire(reply(new byte[]{1}), false)) {
            try (var ignored = fetch(wire, owner, new AtomicReference<>(), 5000, call -> { })) { }
            var executor = Executors.newSingleThreadExecutor(); var admitted = new AtomicInteger(); var entered = new CountDownLatch(1); var cancelled = new AtomicBoolean();
            try {
                var future = executor.submit(() -> I2pReseedBootstrap.awaitPeers(() -> { entered.countDown(); return admitted.get(); }, () -> { if (cancelled.get()) throw new CancellationException("owned-gate"); }, code -> { }));
                assertTrue(entered.await(5, TimeUnit.SECONDS)); Thread.sleep(100); assertFalse(future.isDone()); assertEquals(1, wire.gets.get());
                admitted.set(20); assertEquals(20, (int) future.get(5, TimeUnit.SECONDS));
                admitted.set(0); var waiting = executor.submit(() -> I2pReseedBootstrap.awaitPeers(admitted::get, () -> { if (cancelled.get()) throw new CancellationException("owned-gate"); }, code -> { }));
                Thread.sleep(100); assertFalse(waiting.isDone()); cancelled.set(true);
                try { waiting.get(5, TimeUnit.SECONDS); fail("cancelled wait completed"); }
                catch (ExecutionException failure) { assertTrue(failure.getCause() instanceof CancellationException); }
                assertEquals(1, wire.gets.get()); owner.noPayload();
            } finally { executor.shutdownNow(); assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS)); }
        }
    }

    private static I2pReseedBootstrap.Payload fetch(Wire wire, Owner owner, AtomicReference<String> phase, long budget, java.util.function.Consumer<Call> callReady) throws IOException {
        return I2pReseedBootstrap.fetch(trusted(), wire.url("localhost"), owner.root.toFile(), () -> { }, phase::set, budget, callReady);
    }
    private static OkHttpClient.Builder trusted() {
        var trust = new HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate()).build();
        return new OkHttpClient.Builder().sslSocketFactory(trust.sslSocketFactory(), trust.trustManager());
    }
    private interface Action { void run() throws Exception; }
    private static IOException refusal(Action action) throws Exception {
        try { action.run(); fail("Expected actual refusal"); return null; } catch (IOException failure) { return failure; }
    }
    private static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        for (Throwable next = error; next != null; next = next.getCause()) if (type.isInstance(next)) return true; return false;
    }
    private static void closed(InputStream input) throws Exception {
        assertNotNull(input); refusal(() -> { input.read(); fail("reader still live"); });
    }
    private static byte[] all(InputStream stream) throws IOException {
        var output = new ByteArrayOutputStream(); byte[] buffer = new byte[8192]; int count;
        while ((count = stream.read(buffer)) != -1) output.write(buffer, 0, count); return output.toByteArray();
    }
    private static byte[] reply(byte[] body) throws IOException {
        var output = new ByteArrayOutputStream(); output.write(("HTTP/1.1 200 OK\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII)); output.write(body); return output.toByteArray();
    }
    /** Independent exact SU3 envelope. Its pinned raw-digest representation is not conventional RSA DigestInfo. */
    private static byte[] signed(String signer, int fileType, int contentType, String version) throws Exception {
        return signed(signer, fileType, contentType, version, true);
    }
    private static byte[] signed(String signer, int fileType, int contentType, String version, boolean raw) throws Exception {
        var output = new ByteArrayOutputStream(); var data = new DataOutputStream(output); byte[] identity = signer.getBytes(StandardCharsets.US_ASCII), versionBytes = version.getBytes(StandardCharsets.US_ASCII);
        int versionLength = Math.max(16, versionBytes.length);
        data.writeBytes("I2Psu3"); data.writeByte(0); data.writeByte(0); data.writeShort(6); data.writeShort(512);
        data.writeByte(0); data.writeByte(versionLength); data.writeByte(0); data.writeByte(identity.length); data.writeLong(zip.length);
        data.writeByte(0); data.writeByte(fileType); data.writeByte(0); data.writeByte(contentType); data.write(new byte[12]);
        data.write(versionBytes); data.write(new byte[versionLength - versionBytes.length]); data.write(identity); data.write(zip); data.flush();
        byte[] envelope = output.toByteArray();
        var signing = Signature.getInstance(raw ? "NONEwithRSA" : "SHA512withRSA"); signing.initSign(keys.getPrivate());
        signing.update(raw ? MessageDigest.getInstance("SHA-512").digest(envelope) : envelope);
        byte[] signature = signing.sign(); assertEquals(512, signature.length); data.write(signature); data.flush(); return output.toByteArray();
    }
    private static void assertJcaSignature(byte[] signed, boolean raw) throws Exception {
        byte[] envelope = Arrays.copyOf(signed, signed.length - 512);
        var verification = Signature.getInstance(raw ? "NONEwithRSA" : "SHA512withRSA");
        verification.initVerify(keys.getPublic());
        verification.update(raw ? MessageDigest.getInstance("SHA-512").digest(envelope) : envelope);
        assertTrue("independent fixture signature failed", verification.verify(Arrays.copyOfRange(signed, envelope.length, signed.length)));
    }
    /** Fixture rollback operates only after its actual successful move and never masks a primary failure. */
    private static void rollbackSwap(I2pReseedBootstrap.Payload payload, Path moved, Path borrowed,
                                     boolean didMove, Throwable primary) throws IOException {
        IOException cleanup = null;
        try {
            if (didMove) { Files.deleteIfExists(payload.path); Files.move(moved, payload.path); }
        } catch (IOException failure) { cleanup = failure; }
        // The borrowed fixture is separately minted by this test, never by production payload cleanup.
        try { Files.delete(borrowed); }
        catch (IOException failure) { if (cleanup == null) cleanup = failure; else cleanup.addSuppressed(failure); }
        if (cleanup != null) { if (primary != null) primary.addSuppressed(cleanup); else throw cleanup; }
    }
    private static final class Owner implements AutoCloseable {
        final Path root = Files.createTempDirectory("p046-bootstrap-owned-");
        final I2PAppContext context;
        Owner() throws Exception {
            // The wrong-content test must reach verified metadata refusal, rather than fail merely
            // because a different upstream trust-domain directory has no fixture certificate.
            for (String domain : new String[]{"reseed", "router"}) {
                Files.createDirectories(root.resolve("certificates/" + domain));
                Files.write(root.resolve("certificates/" + domain + "/fixture_at_p046.invalid.crt"), certificate.certificatePem().getBytes(StandardCharsets.US_ASCII));
            }
            var properties = new Properties(); properties.setProperty("i2p.dir.base", root.toString()); properties.setProperty("i2p.dir.config", root.toString()); context = new I2PAppContext(properties);
        }
        I2pReseedBootstrap.Payload payload(byte[] bytes) throws IOException {
            var payload = I2pReseedBootstrap.Payload.mint(root.toFile());
            try (var output = payload.output()) { output.write(bytes); } payload.size = bytes.length; payload.seal(); return payload;
        }
        void noPayload() throws IOException { try (var files = Files.list(root)) { assertFalse(files.anyMatch(file -> file.getFileName().toString().startsWith("reseed-fetch-"))); } }
        @Override public void close() throws Exception {
            // Test teardown owns only this freshly minted fixture tree; no production/cache sweep.
            try (var files = Files.walk(root)) { for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toArray(Path[]::new)) Files.delete(file); }
        }
    }
    private static final class Wire implements AutoCloseable {
        final SSLServerSocket server;
        final Thread thread;
        final AtomicInteger dials = new AtomicInteger(), gets = new AtomicInteger();
        final AtomicReference<String> request = new AtomicReference<>();
        final CountDownLatch bodyStarted = new CountDownLatch(1), peerClosed = new CountDownLatch(1);
        final AtomicReference<Throwable> error = new AtomicReference<>();
        volatile Socket active;
        Wire(byte[] response, boolean slow) throws Exception {
            var tls = new HandshakeCertificates.Builder().heldCertificate(certificate).build();
            server = (SSLServerSocket) tls.sslContext().getServerSocketFactory().createServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
            thread = new Thread(() -> {
                while (!server.isClosed() && dials.get() < 4) {
                    try (var socket = server.accept()) {
                        active = socket; dials.incrementAndGet(); socket.setSoTimeout(10000);
                        var headers = new ByteArrayOutputStream(); int tail = 0;
                        while (headers.size() < 16384) {
                            int value = socket.getInputStream().read(); if (value < 0) break;
                            headers.write(value); tail = tail << 8 | value;
                            if (tail == 0x0d0a0d0a) break;
                        }
                        if (tail != 0x0d0a0d0a) continue;
                        request.set(new String(headers.toByteArray(), StandardCharsets.US_ASCII)); gets.incrementAndGet();
                        if (slow) {
                            socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 1024\r\nConnection: close\r\n\r\nx".getBytes(StandardCharsets.US_ASCII));
                            socket.getOutputStream().flush(); bodyStarted.countDown();
                            try { while (socket.getInputStream().read() != -1) { } }
                            catch (java.net.SocketTimeoutException notRetired) { throw notRetired; }
                            catch (java.net.SocketException | SSLException retired) { }
                            peerClosed.countDown();
                        } else { socket.getOutputStream().write(response); socket.getOutputStream().flush(); }
                    } catch (SSLException expectedTlsRefusal) { }
                    catch (IOException close) {
                        if (!server.isClosed() && !(close instanceof java.net.SocketException)) { error.set(close); break; }
                    } catch (Throwable unexpected) { error.set(unexpected); break; }
                }
                if (!server.isClosed() && dials.get() == 4) error.set(new AssertionError("excess owned wire connections"));
            }, "p046-owned-https"); thread.setDaemon(true); thread.start();
        }
        HttpUrl url(String host) { return HttpUrl.get("https://" + host + ":" + server.getLocalPort() + "/i2pseeds.su3?netid=2"); }
        @Override public void close() throws Exception {
            server.close(); if (active != null) active.close(); thread.join(5000); assertFalse("owned wire thread leaked", thread.isAlive());
            if (error.get() != null) throw new AssertionError("owned wire failed", error.get());
        }
    }
}
