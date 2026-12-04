package crypto.crab.app.purl.i2p;

import crypto.crab.app.purl.BuildConfig;

import net.i2p.crypto.EncType;
import net.i2p.crypto.SigType;
import net.i2p.data.Base64;
import net.i2p.router.RouterContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Finite selected upstream configuration; no arbitrary paths, native/type fallback or rekey. */
final class I2pRouterPolicy {
    static final int MAX_CONFIG = 16384;
    private static final Map<String, String> FIXED;
    private static final Set<String> MUTABLE = Set.of("router.firstVersion", "router.firstInstalled",
            "router.updateLastInstalled", "router.previousVersion", "router.previousFullVersion",
            "router.inboundPool.randomKey", "router.outboundPool.randomKey", "i2np.ntcp.port",
            "i2np.ntcp2.sp", "i2np.ntcp2.iv");
    static {
        final var p = new LinkedHashMap<String, String>();
        p.put("i2p.naming.impl", "net.i2p.client.naming.DummyNamingService");
        for (final var k : new String[]{"i2p.dummyClientFacade", "i2p.dummyNetDb", "i2p.dummyPeerManager",
                "i2p.dummyTunnelManager", "i2p.vmCommSystem", "i2cp.disableLoopback", "router.reseedSSLDisable",
                "router.reseedProxyEnable", "router.reseedSSLProxyEnable", "eepget.useDNSOverHTTPS",
                "i2np.upnp.enable", "i2np.udp.enable", "routerconsole.geoip.enable", "router.floodfillParticipant"})
            p.put(k, "false");
        for (final var k : new String[]{"i2cp.disableInterface", "time.disabled", "router.reseedDisable",
                "router.reseedSSLRequired", "i2np.ntcp.enable"}) p.put(k, "true");
        p.put("router.networkID", "2"); p.put("router.maxParticipatingTunnels", "0");
        p.put("router.buildHandlerThreads", "1"); p.put("router.sigType", "7"); p.put("router.encType", "4");
        for (final var direction : new String[]{"inbound", "outbound"}) {
            p.put("router." + direction + "Pool.allowZeroHop", "false");
            p.put("router." + direction + "Pool.length", "2");
            p.put("router." + direction + "Pool.lengthVariance", "0");
            p.put("router." + direction + "Pool.quantity", "1");
            p.put("router." + direction + "Pool.backupQuantity", "0");
            p.put("i2np.bandwidth." + direction + "KBytesPerSecond", "64");
            p.put("i2np.bandwidth." + direction + "BurstKBytesPerSecond", "64");
            p.put("i2np.bandwidth." + direction + "BurstKBytes", "64");
        }
        FIXED = Map.copyOf(p);
    }
    private I2pRouterPolicy() { }
    static Properties parse(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_CONFIG) throw new IOException("Config bound");
        for (byte b : bytes) if ((b & 255) > 126 || (b & 255) < 32 && b != '\n' && b != '\r')
            throw new IOException("Noncanonical config text");
        final var p = new Properties();
        for (final var line : new String(bytes, StandardCharsets.US_ASCII).split("\\r?\\n", -1)) {
            if (line.length() > 512) throw new IOException("Config line bound");
            if (line.isEmpty() || line.startsWith("#")) continue;
            final int split = line.indexOf('=');
            if (split < 1 || line.indexOf('\\') >= 0) throw new IOException("Config syntax");
            final var key = line.substring(0, split); final var value = line.substring(split + 1);
            if (key.length() > 96 || value.length() > 128 || p.size() >= 64) throw new IOException("Config field/count bound");
            if (p.put(key, value) != null || !FIXED.containsKey(key) && !MUTABLE.contains(key))
                throw new IOException("Duplicate or unsupported config field");
            if (FIXED.containsKey(key) && !FIXED.get(key).equals(value)) throw new IOException("Fixed config changed");
            if (MUTABLE.contains(key)) validateMutable(key, value);
        }
        for (final var e : FIXED.entrySet()) if (!e.getValue().equals(p.getProperty(e.getKey())))
            throw new IOException("Missing fixed config");
        paired(p, "router.inboundPool.randomKey", "router.outboundPool.randomKey");
        paired(p, "i2np.ntcp2.sp", "i2np.ntcp2.iv");
        return p;
    }
    private static void paired(Properties p, String a, String b) throws IOException {
        if (p.containsKey(a) != p.containsKey(b)) throw new IOException("Partial mutable pair");
    }
    // Upgrades retain the first installed version and may update the previous version.
    static boolean supportsPersistedVersion(String version) {
        return "2.13.0".equals(version) || BuildConfig.I2P_RUNTIME_VERSION.equals(version);
    }

    private static void validateMutable(String key, String v) throws IOException {
        if (key.endsWith("Version")) {
            final int suffixStart = v.indexOf('-');
            final String version = suffixStart < 0 ? v : v.substring(0, suffixStart);
            if (!supportsPersistedVersion(version)
                    || (suffixStart >= 0 && !v.substring(suffixStart + 1).matches("[A-Za-z0-9._-]{1,48}")))
                throw new IOException("Version field refused");
        } else if (key.endsWith("Installed")) {
            if (!v.matches("[0-9]{1,16}")) throw new IOException("Install time refused");
            try { if (Long.parseLong(v) <= 0) throw new IOException("Install time refused"); }
            catch (NumberFormatException bad) { throw new IOException("Install time refused", bad); }
        } else if (key.equals("i2np.ntcp.port")) {
            try { int port = Integer.parseInt(v); if (port < 1024 || port > 65535 || !Integer.toString(port).equals(v))
                throw new IOException("NTCP port refused"); }
            catch (NumberFormatException bad) { throw new IOException("NTCP port refused", bad); }
        } else {
            byte[] decoded = Base64.decode(v); int size = key.endsWith(".iv") ? 16 : 32;
            if (decoded == null || decoded.length != size || !Base64.encode(decoded).equals(v))
                throw new IOException("Mutable key refused");
            int bits = 0; for (byte b : decoded) bits |= b;
            if (bits == 0) throw new IOException("Zero mutable key refused");
        }
    }
    static byte[] initialConfig() {
        final var text = new StringBuilder(); FIXED.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> text.append(e.getKey()).append('=').append(e.getValue()).append('\n'));
        return text.toString().getBytes(StandardCharsets.US_ASCII);
    }
    static Properties environment(Path root) {
        final var p = new Properties();
        for (final var name : new String[]{"base", "config", "router", "app", "log", "pid"})
            p.setProperty("i2p.dir." + name, root.toString());
        p.setProperty("i2p.dir.temp", root.resolve("tmp").toString());
        p.setProperty("router.configLocation", root.resolve("router.config").toString());
        return p;
    }
    static void requireConfigured(RouterContext c, Path root) throws IOException {
        for (final var e : FIXED.entrySet()) if (!e.getValue().equals(c.getProperty(e.getKey())))
            throw new IOException("Effective fixed policy changed");
        for (final var e : environment(root).entrySet()) if (!e.getValue().equals(c.getProperty((String)e.getKey())))
            throw new IOException("Effective owned path changed");
        if (!SigType.EdDSA_SHA512_Ed25519.isAvailable() || !EncType.ECIES_X25519.isAvailable())
            throw new IOException("Selected key types unavailable");
    }
    static void requireEffective(RouterContext c, Path root) throws IOException {
        requireConfigured(c, root);
        final var b = c.bandwidthLimiter();
        if (b == null) throw new IOException("Effective bandwidth limiter unavailable");
        if (b.getInboundKBytesPerSecond() != 64 || b.getOutboundKBytesPerSecond() != 64
                || b.getInboundBurstKBytesPerSecond() != 64 || b.getOutboundBurstKBytesPerSecond() != 64
                || b.getInboundBurstBytes() != 65536 || b.getOutboundBurstBytes() != 65536)
            throw new IOException("Effective rate/burst changed");
    }
}
