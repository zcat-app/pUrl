package crypto.crab.app.purl.ui.web;

import net.i2p.crypto.EncType;
import net.i2p.crypto.SigType;
import net.i2p.data.Base32;
import net.i2p.data.DataFormatException;
import net.i2p.data.Destination;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Immutable already-accepted local naming snapshot; no naming service, persistence or trust UI.
 * The caller must retain the exact naming generation as part of its currentness authority.
 */
public final class I2pRoutePolicy {
    private final Map<String, String> mappings;
    private final long namingGeneration;

    public I2pRoutePolicy(final long namingGeneration, final Map<String, String> acceptedMappings) {
        if (namingGeneration < 1 || acceptedMappings == null || acceptedMappings.size() > 1024)
            throw new IllegalArgumentException("Bounded naming snapshot required");
        final var copy = new HashMap<String, String>();
        for (final var entry : acceptedMappings.entrySet()) {
            final var name = entry.getKey();
            try { validateMapping(name, entry.getValue()); }
            catch (IOException invalid) { throw new IllegalArgumentException("Unsupported mapping", invalid); }
            copy.put(name, entry.getValue());
        }
        mappings = Collections.unmodifiableMap(copy);
        this.namingGeneration = namingGeneration;
    }

    /** Validates untrusted candidate data without accepting it; returns its standard b32 identity.
     * Persistence and confirmation owners reuse exactly the route's decoder and name policy.
     */
    public static String validateMapping(final String name, final String publicDestination) throws IOException {
        if (!readable(name)) throw new IOException("Exact readable name required");
        return decode(publicDestination).toBase32();
    }

    public long namingGeneration() { return namingGeneration; }

    /** Exact ASCII only. No trailing-dot/case/IDNA aliases, IPs, subdomain inheritance or ports. */
    public String admit(final String host, final int port) {
        if (port != 80 && port != 443) return null;
        if (standardHash(host) != null || mappings.containsKey(host)) return host;
        return null;
    }

    Destination mapped(final String host) throws IOException {
        final var text = mappings.get(host);
        return text == null ? null : decode(text); // new object; callers cannot mutate snapshot
    }

    static byte[] standardHash(final String host) {
        if (host == null || !host.matches("[a-z2-7]{52}\\.b32\\.i2p")) return null;
        final var label = host.substring(0, 52);
        final var hash = Base32.decode(label);
        return hash != null && hash.length == 32 && label.equals(Base32.encode(hash)) ? hash : null;
    }

    private static boolean readable(final String name) {
        if (name == null || name.length() > 253 || !name.endsWith(".i2p") || name.endsWith(".b32.i2p")) return false;
        final var labels = name.split("\\.", -1);
        if (labels.length < 2) return false;
        for (final var label : labels)
            if (label.length() > 63 || !label.matches("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?")) return false;
        return true;
    }

    static Destination decode(final String text) throws IOException {
        if (text == null || text.length() > 8192 || !text.matches("[A-Za-z0-9~=-]+"))
            throw new IOException("Destination refused");
        try {
            final var destination = new Destination(text);
            if (!text.equals(destination.toBase64())) throw new IOException("Noncanonical Destination");
            requireSupported(destination);
            return destination;
        } catch (DataFormatException | IllegalArgumentException invalid) {
            throw new IOException("Destination refused", invalid);
        }
    }

    static void requireSupported(final Destination destination) throws IOException {
        if (destination == null || destination.getPublicKey() == null || destination.getSigningPublicKey() == null)
            throw new IOException("Destination absent");
        if (destination.getCertificate() == null || (destination.getCertificate().getCertificateType() != 0
                && destination.getCertificate().getCertificateType() != 5))
            throw new IOException("Unsupported Destination certificate");
        final var encryption = destination.getPublicKey().getType();
        final var signing = destination.getSigningPublicKey().getType();
        if ((encryption != EncType.ELGAMAL_2048 && encryption != EncType.ECIES_X25519)
                || (signing != SigType.DSA_SHA1 && signing != SigType.EdDSA_SHA512_Ed25519))
            throw new IOException("Unsupported public Destination");
    }

    static void requireHash(final Destination destination, final byte[] expected) throws IOException {
        requireSupported(destination);
        if (expected == null || expected.length != 32
                || !MessageDigest.isEqual(expected, destination.calculateHash().getData()))
            throw new IOException("Destination identity mismatch");
    }
}
