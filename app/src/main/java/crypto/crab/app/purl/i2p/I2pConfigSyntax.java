package crypto.crab.app.purl.i2p;

import net.i2p.data.Base64;
import net.i2p.data.DataHelper;
import net.i2p.router.transport.TransportUtil;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Bounded pinned-runtime config syntax only. Never a Router/start/enrollment receipt.
 * No path, root, file descriptor, write, deletion, recovery or migration API is provided.
 */
public final class I2pConfigSyntax {
    public enum Phase { INITIAL_ASSET, INITIALIZED_FIELDS }
    public enum Reason { BOUNDS, UTF8, SYNTAX, DUPLICATE, FIELD, FIXED_VALUE, MUTABLE_VALUE,
        COMPLETENESS, UPSTREAM_DISAGREEMENT }
    public static final class Rejected extends IOException {
        public final Reason reason;
        private Rejected(Reason reason) { super("I2P config refused: " + reason); this.reason = reason; }
    }
    private static final int MAX_BYTES = 16384, MAX_RECORDS = 64, MAX_LINE_BYTES = 512;
    private static final Map<String, String> FIXED;
    private static final Set<String> MUTABLE = Set.of(
            "router.firstVersion", "router.firstInstalled", "router.updateLastInstalled",
            "router.previousVersion", "router.previousFullVersion", "router.inboundPool.randomKey",
            "router.outboundPool.randomKey", "i2np.ntcp.port", "i2np.ntcp2.sp", "i2np.ntcp2.iv");
    static {
        final var fixed = new LinkedHashMap<String, String>();
        fixed.put("i2p.naming.impl", "net.i2p.client.naming.DummyNamingService");
        fixed.put("i2p.dummyClientFacade", "false");
        fixed.put("i2p.dummyNetDb", "false");
        fixed.put("i2p.dummyPeerManager", "false");
        fixed.put("i2p.dummyTunnelManager", "false");
        fixed.put("i2p.vmCommSystem", "false");
        fixed.put("i2cp.disableInterface", "true");
        fixed.put("i2cp.disableLoopback", "false");
        fixed.put("time.disabled", "true");
        fixed.put("router.reseedDisable", "true");
        fixed.put("router.reseedSSLDisable", "false");
        fixed.put("router.reseedSSLRequired", "true");
        fixed.put("router.reseedProxyEnable", "false");
        fixed.put("router.reseedSSLProxyEnable", "false");
        fixed.put("eepget.useDNSOverHTTPS", "false");
        fixed.put("i2np.upnp.enable", "false");
        fixed.put("i2np.udp.enable", "false");
        fixed.put("i2np.ntcp.enable", "true");
        fixed.put("routerconsole.geoip.enable", "false");
        fixed.put("router.networkID", "2");
        fixed.put("router.maxParticipatingTunnels", "0");
        fixed.put("router.buildHandlerThreads", "1");
        fixed.put("router.inboundPool.allowZeroHop", "false");
        fixed.put("router.inboundPool.length", "2");
        fixed.put("router.inboundPool.lengthVariance", "0");
        fixed.put("router.inboundPool.quantity", "1");
        fixed.put("router.inboundPool.backupQuantity", "0");
        fixed.put("router.outboundPool.allowZeroHop", "false");
        fixed.put("router.outboundPool.length", "2");
        fixed.put("router.outboundPool.lengthVariance", "0");
        fixed.put("router.outboundPool.quantity", "1");
        fixed.put("router.outboundPool.backupQuantity", "0");
        fixed.put("i2np.bandwidth.inboundKBytesPerSecond", "64");
        fixed.put("i2np.bandwidth.outboundKBytesPerSecond", "64");
        fixed.put("i2np.bandwidth.inboundBurstKBytesPerSecond", "64");
        fixed.put("i2np.bandwidth.outboundBurstKBytesPerSecond", "64");
        fixed.put("i2np.bandwidth.inboundBurstKBytes", "64");
        fixed.put("i2np.bandwidth.outboundBurstKBytes", "64");
        fixed.put("router.sigType", "EdDSA_SHA512_Ed25519");
        fixed.put("router.encType", "ECIES_X25519");
        FIXED = Collections.unmodifiableMap(fixed);
    }
    private I2pConfigSyntax() { }

    /** Caller must independently establish phase from durable owned authority before using data.
     * The private input copy prevents caller mutation during parse; returned values may contain
     * private NTCP material. Callers must not log/dump/serialize them into diagnostic output.
     */
    public static Map<String, String> parse(byte[] supplied, Phase phase) throws Rejected {
        if (supplied == null || phase == null || supplied.length == 0 || supplied.length > MAX_BYTES)
            throw refused(Reason.BOUNDS);
        final byte[] bytes = supplied.clone();
        final String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException invalid) { throw refused(Reason.UTF8); }
        // Upstream writers terminate every record. A partial final line is never silently healed.
        if (bytes[bytes.length - 1] != '\n') throw refused(Reason.SYNTAX);
        final var parsed = new LinkedHashMap<String, String>();
        int records = 0;
        for (String raw : text.split("\n", -1)) {
            if (++records > MAX_RECORDS + 1) throw refused(Reason.BOUNDS); // Last empty split is not a record.
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.getBytes(StandardCharsets.UTF_8).length > MAX_LINE_BYTES) throw refused(Reason.BOUNDS);
            for (int i = 0; i < line.length(); i++)
                if (line.charAt(i) < 32 || line.charAt(i) == 127) throw refused(Reason.SYNTAX);
            if (line.isEmpty() || line.charAt(0) == '#' || line.charAt(0) == ';') continue;
            final int split = line.indexOf('=');
            if (split <= 0) throw refused(Reason.SYNTAX);
            final String key = line.substring(0, split), value = line.substring(split + 1);
            if (key.length() > 96 || value.length() > 128) throw refused(Reason.BOUNDS);
            if (!key.matches("[A-Za-z0-9._-]+") || !value.equals(value.trim())
                    || value.indexOf('#') >= 0 || value.indexOf('\\') >= 0)
                throw refused(Reason.SYNTAX);
            if (parsed.putIfAbsent(key, value) != null) throw refused(Reason.DUPLICATE);
            if (FIXED.containsKey(key)) {
                if (!FIXED.get(key).equals(value)) throw refused(Reason.FIXED_VALUE);
            } else if (!MUTABLE.contains(key)) throw refused(Reason.FIELD);
            else if (phase == Phase.INITIAL_ASSET) throw refused(Reason.COMPLETENESS);
            else validateMutable(key, value);
        }
        if (!parsed.keySet().containsAll(FIXED.keySet())) throw refused(Reason.COMPLETENESS);
        if (phase == Phase.INITIALIZED_FIELDS) {
            for (String key : MUTABLE)
                if (!"router.previousFullVersion".equals(key) && !parsed.containsKey(key))
                    throw refused(Reason.COMPLETENESS);
        }
        // Compare with the actual pinned reader, including comments/trimming, rather than java.util.Properties.
        final var upstream = new Properties();
        try { DataHelper.loadProps(upstream, new ByteArrayInputStream(bytes)); }
        catch (IOException invalid) { throw refused(Reason.UPSTREAM_DISAGREEMENT); }
        if (!upstream.equals(parsed)) throw refused(Reason.UPSTREAM_DISAGREEMENT);
        return Collections.unmodifiableMap(new LinkedHashMap<>(parsed));
    }

    private static void validateMutable(String key, String value) throws Rejected {
        switch (key) {
            case "router.firstVersion": case "router.previousVersion":
                if (!I2pRouterPolicy.supportsPersistedVersion(value))
                    throw refused(Reason.MUTABLE_VALUE);
                break;
            case "router.previousFullVersion":
                if (!value.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")) throw refused(Reason.MUTABLE_VALUE);
                break;
            case "router.firstInstalled": case "router.updateLastInstalled":
                positiveDecimal(value); break;
            case "i2np.ntcp.port":
                final long port = positiveDecimal(value);
                if (port > 65535 || !TransportUtil.isValidPort((int) port)) throw refused(Reason.MUTABLE_VALUE);
                break;
            case "router.inboundPool.randomKey": case "router.outboundPool.randomKey": case "i2np.ntcp2.sp":
                canonicalBase64(value, 32, false); break;
            case "i2np.ntcp2.iv": canonicalBase64(value, 16, true); break;
            default: throw refused(Reason.FIELD);
        }
    }
    private static long positiveDecimal(String value) throws Rejected {
        if (!value.matches("[1-9][0-9]{0,18}")) throw refused(Reason.MUTABLE_VALUE);
        try { return Long.parseLong(value); }
        catch (NumberFormatException invalid) { throw refused(Reason.MUTABLE_VALUE); }
    }
    private static void canonicalBase64(String value, int length, boolean nonzero) throws Rejected {
        final byte[] decoded = Base64.decode(value);
        if (decoded == null || decoded.length != length || !Base64.encode(decoded).equals(value))
            throw refused(Reason.MUTABLE_VALUE);
        int union = 0;
        for (byte b : decoded) union |= b;
        if (nonzero && union == 0) throw refused(Reason.MUTABLE_VALUE);
    }
    private static Rejected refused(Reason reason) { return new Rejected(reason); }
}
