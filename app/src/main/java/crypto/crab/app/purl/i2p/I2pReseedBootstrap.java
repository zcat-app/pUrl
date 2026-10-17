package crypto.crab.app.purl.i2p;

import net.i2p.I2PAppContext;
import net.i2p.crypto.SU3File;
import net.i2p.router.transport.ntcp.WireBudget;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ProtocolException;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

import okhttp3.Authenticator;
import okhttp3.Call;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** One fixed production HTTPS request, fresh signed SU3 admission, then blocking local import.
 * Standard platform TLS/hostname checks remain. The download limit bounds staged bytes, not socket
 * buffers. The caller's existing process authority/retirement remains the native cancellation barrier.
 */
final class I2pReseedBootstrap {
    static final String HTTPS = "https://reseed.stormycloud.org/i2pseeds.su3?netid=2";
    static final String SIGNER = "admin@stormycloud.org";
    static final int MAX_BYTES = 1024 * 1024, MAX_HEADERS = 16384;
    static final long FETCH_MS = 30000, MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000, MAX_FUTURE_MS = 24L * 60 * 60 * 1000;
    private I2pReseedBootstrap() { }

    interface Gate { void check() throws IOException; }
    interface Importer { int importSeeds(InputStream input) throws IOException; }

    static final class Result {
        final int importedCount;
        final long receivedBytes, signedEpoch;
        final String sha256;
        Result(int importedCount, Payload payload, long signedEpoch) {
            this.importedCount = importedCount; this.receivedBytes = payload.size;
            this.sha256 = payload.hash; this.signedEpoch = signedEpoch;
        }
    }

    /** Uncounted historical caller cannot activate the changed production transport. */
    static Result run(I2PAppContext owner, File root, Gate gate, Consumer<String> phase,
                      LongSupplier clock, Importer importer) throws IOException {
        throw new IOException("Counted reseed budget and independently owned fetch window required");
    }

    static Result run(I2PAppContext owner, File root, Gate gate, Consumer<String> phase,
                      LongSupplier clock, Importer importer, WireBudget budget,
                      I2pCountedTlsChannel.FetchOwner fetchOwner) throws IOException {
        try (Payload payload = fetchCounted(root, gate, phase, budget, fetchOwner)) {
            return verifyAndImport(owner, payload, SIGNER, gate, phase, clock, importer);
        }
    }

    private static Payload fetchCounted(File root, Gate gate, Consumer<String> phase,
                                        WireBudget budget, I2pCountedTlsChannel.FetchOwner fetchOwner) throws IOException {
        gate.check(); phase.accept("https-fetch");
        final var endpoint = HttpUrl.get(HTTPS);
        Payload payload = null; boolean complete = false; Throwable primary = null;
        try {
            try (var tls = I2pCountedTlsChannel.open(budget, fetchOwner, endpoint.host(), endpoint.port())) {
                tls.writeRequest(I2pCountedHttpsResponse.request(endpoint));
                gate.check(); phase.accept("https-framing");
                final var input = I2pCountedHttpsResponse.readHeaders(tls, phase);
                payload = Payload.mint(root); phase.accept("https-body");
                try (OutputStream output = payload.output()) {
                    byte[] bytes = new byte[8192]; long size = 0;
                    while (true) {
                        gate.check();
                        int count = input.read(bytes, 0, (int) Math.min(bytes.length, MAX_BYTES - size + 1));
                        if (count < 0) break;
                        require(count > 0 && count <= MAX_BYTES - size, "response-body-bound");
                        output.write(bytes, 0, count); size += count;
                    }
                    require(size > 0, "response-eof-length"); payload.size = size;
                }
                gate.check(); payload.seal(); phase.accept("https-eof");
            }
            // Successful transport includes actual channel/selector close before signed admission.
            complete = true; return payload;
        } catch (IOException | RuntimeException | Error failure) { primary = failure; throw failure; }
        finally {
            if (!complete && payload != null) {
                try { payload.close(); }
                catch (IOException cleanup) { if (primary != null) primary.addSuppressed(cleanup); else throw cleanup; }
            }
        }
    }

    /** Package-private fixture seam: only tests supply URI/TLS builder/call observation. Production
     * the historical fixture body is retained; production run() uses counted stock TLS and the frozen URI. */
    static Payload fetch(OkHttpClient.Builder builder, HttpUrl expected, File root, Gate gate,
                         Consumer<String> phase, long fetchMs, Consumer<Call> callReady) throws IOException {
        require(expected.isHttps() && fetchMs > 0 && fetchMs <= FETCH_MS, "fetch-configuration");
        gate.check(); phase.accept("https-fetch");
        final var client = builder.proxy(Proxy.NO_PROXY).cookieJar(CookieJar.NO_COOKIES)
                .authenticator(Authenticator.NONE).proxyAuthenticator(Authenticator.NONE)
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).fastFallback(false)
                .callTimeout(fetchMs, TimeUnit.MILLISECONDS).connectTimeout(fetchMs, TimeUnit.MILLISECONDS)
                .readTimeout(fetchMs, TimeUnit.MILLISECONDS).writeTimeout(fetchMs, TimeUnit.MILLISECONDS)
                .addNetworkInterceptor(chain -> {
                    gate.check();
                    require(chain.request().url().equals(expected) && chain.request().method().equals("GET"), "request-identity");
                    final var response = chain.proceed(chain.request());
                    // This runs before RetryAndFollowUp: even 503 zero/421 and malformed retry hints
                    // are terminal without exposing them to the vendor response-retry parser.
                    if (response.code() != 200) {
                        phase.accept("https-status-" + response.code()); response.close();
                        throw new ProtocolException("https-status-refused");
                    }
                    return response;
                }).build();
        final var request = new Request.Builder().url(expected).get()
                .header("Accept-Encoding", "identity").header("Connection", "close")
                .header("User-Agent", "Wget/1.11.4").build();
        final var call = client.newCall(request);
        Payload payload = null;
        boolean complete = false;
        Throwable primary = null;
        try {
            callReady.accept(call); gate.check();
            try (var response = call.execute()) {
                phase.accept("https-framing"); gate.check();
                require(response.request().url().equals(expected) && response.code() == 200, "response-identity");
                long headerBytes = 0;
                for (int i = 0; i < response.headers().size(); i++)
                    headerBytes += response.headers().name(i).getBytes(StandardCharsets.UTF_8).length
                            + response.headers().value(i).getBytes(StandardCharsets.UTF_8).length + 4L;
                require(headerBytes <= MAX_HEADERS, "response-headers-bound");
                final var encodings = response.headers("Content-Encoding");
                require(encodings.isEmpty() || encodings.size() == 1 && encodings.get(0).equalsIgnoreCase("identity"), "response-encoding");
                require(response.headers("Transfer-Encoding").isEmpty(), "response-transfer-encoding");
                final var lengths = response.headers("Content-Length");
                require(lengths.size() <= 1, "response-length-ambiguous");
                long declared = -1;
                if (!lengths.isEmpty()) {
                    final var value = lengths.get(0);
                    require(value.matches("[0-9]{1,7}"), "response-length-format");
                    declared = Long.parseLong(value);
                    require(declared > 0 && declared <= MAX_BYTES, "response-length-bound");
                }
                payload = Payload.mint(root);
                phase.accept("https-body");
                try (InputStream input = response.body().byteStream(); OutputStream output = payload.output()) {
                    byte[] buffer = new byte[8192]; long size = 0;
                    while (true) {
                        gate.check();
                        int count = input.read(buffer, 0, (int) Math.min(buffer.length, MAX_BYTES - size + 1));
                        if (count < 0) break;
                        require(count > 0 && count <= MAX_BYTES - size, "response-body-bound");
                        output.write(buffer, 0, count); size += count;
                    }
                    require(size > 0 && (declared < 0 || size == declared), "response-eof-length");
                    payload.size = size;
                }
                gate.check(); payload.seal(); phase.accept("https-eof");
            }
            complete = true; return payload;
        } catch (IOException | RuntimeException | Error failure) {
            primary = failure; throw failure;
        } finally {
            call.cancel(); client.connectionPool().evictAll();
            if (!complete && payload != null) {
                try { payload.close(); }
                catch (IOException cleanup) { if (primary != null) primary.addSuppressed(cleanup); else throw cleanup; }
            }
        }
    }

    static Result verifyAndImport(I2PAppContext owner, Payload payload, String expectedSigner,
                                  Gate gate, Consumer<String> phase, LongSupplier clock,
                                  Importer importer) throws IOException {
        gate.check(); phase.accept("su3-magic"); payload.unchanged();
        byte[] magic = new byte[6];
        try (InputStream input = payload.input()) {
            int position = 0;
            while (position < magic.length) {
                int count = input.read(magic, position, magic.length - position);
                require(count > 0, "su3-magic-short"); position += count;
            }
        }
        require(Arrays.equals(magic, "I2Psu3".getBytes(StandardCharsets.US_ASCII)), "su3-only");
        phase.accept("su3-signature");
        final var su3 = new SU3File(owner, payload.path.toFile());
        // Getters before verify trigger the pinned cached-header bug. Fresh verification FIRST.
        require(su3.verify(), "su3-signature-refused"); gate.check();
        phase.accept("su3-metadata");
        require(expectedSigner.equals(su3.getSignerString()), "su3-signer-refused");
        require(su3.getContentType() == SU3File.CONTENT_RESEED && su3.getFileType() == SU3File.TYPE_ZIP, "su3-content-refused");
        final var version = su3.getVersionString();
        require(version.matches("[0-9]{10,12}"), "su3-version-format");
        final long epoch = Long.parseLong(version);
        require(epoch >= 1400000000 && epoch <= Long.MAX_VALUE / 1000, "su3-version-range");
        long now = clock.getAsLong(), signedMs = epoch * 1000;
        require(now >= 0 && signedMs >= now - MAX_AGE_MS && signedMs <= now + MAX_FUTURE_MS, "su3-version-age");
        payload.unchanged(); gate.check(); phase.accept("su3-verified");
        // The phase observer cannot grant modified bytes authority. Recheck immediately before open.
        payload.unchanged(); phase.accept("signed-import"); gate.check(); payload.unchanged();
        int imported;
        try (InputStream input = payload.input()) { imported = importer.importSeeds(input); }
        payload.unchanged(); gate.check();
        require(imported >= 20, "signed-import-count");
        phase.accept("signed-import-complete"); return new Result(imported, payload, epoch);
    }

    /** Actual importer count is not synchronous in-memory RouterInfo admission. No extra fetch. */
    static int awaitPeers(IntSupplier peers, Gate gate, Consumer<String> phase) throws InterruptedException, IOException {
        phase.accept("peer-admission");
        while (true) {
            gate.check(); int count = peers.getAsInt(); require(count >= 0, "peer-count-invalid");
            if (count >= 20) return count;
            Thread.sleep(25);
        }
    }

    static final class Payload implements AutoCloseable {
        final Path root, path;
        final Object rootKey, fileKey;
        long size;
        String hash;
        boolean closed;
        private Payload(Path root, Path path, Object rootKey, Object fileKey) {
            this.root = root; this.path = path; this.rootKey = rootKey; this.fileKey = fileKey;
        }
        static Payload mint(File directory) throws IOException {
            Path root = directory.toPath().toAbsolutePath();
            require(root.toFile().getCanonicalFile().toPath().equals(root), "payload-root-alias");
            BasicFileAttributes parent = Files.readAttributes(root, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            require(parent.isDirectory() && parent.fileKey() != null, "payload-root-identity");
            Path file = Files.createTempFile(root, "reseed-fetch-", ".su3");
            BasicFileAttributes attrs = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            require(attrs.isRegularFile() && attrs.fileKey() != null, "payload-file-identity");
            Payload result = new Payload(root, file, parent.fileKey(), attrs.fileKey());
            result.identity(); return result;
        }
        private void identity() throws IOException {
            require(!closed && path.getParent().equals(root), "payload-owner-closed");
            BasicFileAttributes parent = Files.readAttributes(root, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            require(parent.isDirectory() && rootKey.equals(parent.fileKey()) && attrs.isRegularFile()
                    && fileKey.equals(attrs.fileKey()) && path.toFile().getCanonicalFile().toPath().equals(path), "payload-identity-changed");
        }
        OutputStream output() throws IOException {
            identity(); return Files.newOutputStream(path, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        }
        InputStream input() throws IOException {
            identity(); return Files.newInputStream(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
        }
        void seal() throws IOException {
            identity(); require(Files.size(path) == size, "payload-size-changed");
            require(path.toFile().setReadOnly(), "payload-readonly-failed"); hash = digest(path); unchanged();
        }
        void unchanged() throws IOException {
            identity(); require(hash != null && Files.size(path) == size && hash.equals(digest(path)), "payload-bytes-changed");
        }
        @Override public void close() throws IOException {
            if (closed) return;
            // Never delete a replaced file, symlink or unknown root. A refusal remains explicit.
            identity(); Files.delete(path); closed = true;
        }
    }

    private static String digest(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
                byte[] bytes = new byte[8192]; int count;
                long total = 0;
                while ((count = input.read(bytes)) != -1) {
                    require(count > 0 && count <= MAX_BYTES - total, "payload-hash-bound");
                    digest.update(bytes, 0, count); total += count;
                }
            }
            StringBuilder result = new StringBuilder();
            for (byte b : digest.digest()) result.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException failure) { throw new IOException("sha256-unavailable", failure); }
    }
    private static void require(boolean okay, String code) throws IOException { if (!okay) throw new IOException(code); }
}
