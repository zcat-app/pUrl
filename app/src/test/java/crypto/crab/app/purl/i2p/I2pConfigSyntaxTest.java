package crypto.crab.app.purl.i2p;

import crypto.crab.app.purl.BuildConfig;
import net.i2p.data.Base64;
import org.junit.Test;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.Assert.*;

/** Staged JVM tests. Resource /i2p-persistent-config/router.config is the packet's 40-field asset.
 * All encoded bytes here are fixed synthetic values, never router identity or live transport keys.
 */
public final class I2pConfigSyntaxTest {
    @Test public void exactInitialAssetAndImmutableResult() throws Exception {
        byte[] bytes = asset();
        Map<String, String> parsed = I2pConfigSyntax.parse(bytes, I2pConfigSyntax.Phase.INITIAL_ASSET);
        assertEquals(40, parsed.size());
        Arrays.fill(bytes, (byte) 'x');
        assertEquals("ECIES_X25519", parsed.get("router.encType"));
        try { parsed.put("router.networkID", "3"); fail(); }
        catch (UnsupportedOperationException expected) { }
    }
    @Test public void initializedCompletenessNeverFallsBackToFirstStart() throws Exception {
        reject(asset(), I2pConfigSyntax.Phase.INITIALIZED_FIELDS, I2pConfigSyntax.Reason.COMPLETENESS);
        Map<String, String> values = initialized(1);
        assertEquals(49, I2pConfigSyntax.parse(encode(values), I2pConfigSyntax.Phase.INITIALIZED_FIELDS).size());
        values.remove("i2np.ntcp2.sp");
        reject(encode(values), I2pConfigSyntax.Phase.INITIALIZED_FIELDS, I2pConfigSyntax.Reason.COMPLETENESS);
        reject(encode(initialized(1)), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.COMPLETENESS);
    }
    @Test public void supportedMutableChangeDoesNotFreezeTransportOrOrderingKeys() throws Exception {
        Map<String, String> first = I2pConfigSyntax.parse(encode(initialized(1)), I2pConfigSyntax.Phase.INITIALIZED_FIELDS);
        Map<String, String> later = I2pConfigSyntax.parse(encode(initialized(2)), I2pConfigSyntax.Phase.INITIALIZED_FIELDS);
        assertNotEquals(first.get("i2np.ntcp2.sp"), later.get("i2np.ntcp2.sp"));
        assertNotEquals(first.get("router.inboundPool.randomKey"), later.get("router.inboundPool.randomKey"));
        assertEquals(first.get("router.sigType"), later.get("router.sigType"));
        // This tests syntax acceptance of supported fields, not upstream rotation timing or provenance.
    }
    @Test public void initializedStateAcceptsPreviousPinAndCurrentRouterMetadata() throws Exception {
        var fields = initialized(1);
        var phase = I2pConfigSyntax.Phase.INITIALIZED_FIELDS;
        assertEquals("2.13.0", I2pConfigSyntax.parse(encode(fields), phase).get("router.firstVersion"));
        fields.put("router.previousVersion", BuildConfig.I2P_RUNTIME_VERSION);
        assertEquals(fields, I2pConfigSyntax.parse(encode(fields), phase));
        fields.put("router.firstVersion", BuildConfig.I2P_RUNTIME_VERSION);
        assertEquals(fields, I2pConfigSyntax.parse(encode(fields), phase));
        for (String key : new String[]{"router.firstVersion", "router.previousVersion"}) {
            var unsupported = new LinkedHashMap<>(fields);
            unsupported.put(key, "9.99.0");
            reject(encode(unsupported), phase, I2pConfigSyntax.Reason.MUTABLE_VALUE);
        }
    }

    @Test public void optionalFullVersionIsTheOnlyOptionalMutableField() throws Exception {
        var fields = initialized(1);
        fields.put("router.previousFullVersion", "2.13.0-0");
        assertEquals(50, I2pConfigSyntax.parse(encode(fields), I2pConfigSyntax.Phase.INITIALIZED_FIELDS).size());
        fields.put("router.previousFullVersion", "2.13.0\nrouter.networkID=3");
        reject(encode(fields), I2pConfigSyntax.Phase.INITIALIZED_FIELDS, I2pConfigSyntax.Reason.DUPLICATE);
    }
    @Test public void duplicateAndReaderAmbiguitiesRefuse() throws Exception {
        String valid = new String(asset(), StandardCharsets.UTF_8);
        reject(utf8(valid + "router.networkID=2\n"), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.DUPLICATE);
        reject(utf8(valid.replace("router.networkID=2", "router.networkID= 2")), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.SYNTAX);
        reject(utf8(valid.replace("router.networkID=2", "router.networkID=2#ignored")), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.SYNTAX);
        reject(utf8(valid.replace("router.networkID=2", "router.networkID=\\2")), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.SYNTAX);
        reject(utf8(valid.substring(0, valid.length() - 1)), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.SYNTAX);
    }
    @Test public void unsafePolicyPathsTyposAndWeakTypesRefuse() throws Exception {
        for (String field : new String[]{"i2p.dir.config", "loggerConfigLocation", "i2np.allowLocal",
                "router.floodfillParticipant", "netDb.floodfillParticipant", "jbigi.loadedResource",
                "i2cp.leaseSetKey", "router.keyBackupDir"}) {
            reject(utf8(new String(asset(), StandardCharsets.UTF_8) + field + "=true\n"),
                    I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.FIELD);
        }
        var fields = initialized(1);
        fields.put("router.sigType", "DSA_SHA1");
        reject(encode(fields), I2pConfigSyntax.Phase.INITIALIZED_FIELDS, I2pConfigSyntax.Reason.FIXED_VALUE);
        fields = initialized(1); fields.put("i2np.udp.enable", "true");
        reject(encode(fields), I2pConfigSyntax.Phase.INITIALIZED_FIELDS, I2pConfigSyntax.Reason.FIXED_VALUE);
    }
    @Test public void malformedUtf8AndFiniteBoundsRefuse() throws Exception {
        byte[] invalid = asset(); invalid[0] = (byte) 0xc0;
        reject(invalid, I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.UTF8);
        reject(new byte[16385], I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.BOUNDS);
        String valid = new String(asset(), StandardCharsets.UTF_8);
        reject(utf8("#" + "x".repeat(512) + "\n" + valid), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.BOUNDS);
        reject(utf8("# short\n".repeat(25) + valid), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.BOUNDS);
        reject(utf8(valid + "x".repeat(97) + "=x\n"), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.BOUNDS);
        reject(utf8(valid + "x=" + "x".repeat(129) + "\n"), I2pConfigSyntax.Phase.INITIAL_ASSET, I2pConfigSyntax.Reason.BOUNDS);
    }
    @Test public void mutableCanonicalityAndPinnedPortRulesRefuse() throws Exception {
        String[][] invalid = {{"router.firstInstalled", "01"}, {"router.firstInstalled", "9223372036854775808"},
                {"router.firstInstalled", "0"}, {"router.previousVersion", "2.12.0"},
                {"i2np.ntcp.port", "1023"}, {"i2np.ntcp.port", "7650"}, {"i2np.ntcp.port", "65536"},
                {"i2np.ntcp2.iv", Base64.encode(new byte[16])}, {"i2np.ntcp2.sp", "bad"},
                {"router.inboundPool.randomKey", Base64.encode(new byte[31])}};
        for (String[] entry : invalid) {
            var fields = initialized(1); fields.put(entry[0], entry[1]);
            reject(encode(fields), I2pConfigSyntax.Phase.INITIALIZED_FIELDS, I2pConfigSyntax.Reason.MUTABLE_VALUE);
        }
        var fields = initialized(1);
        fields.put("i2np.ntcp2.sp", fields.get("i2np.ntcp2.sp").replace("=", ""));
        reject(encode(fields), I2pConfigSyntax.Phase.INITIALIZED_FIELDS, I2pConfigSyntax.Reason.MUTABLE_VALUE);
    }
    @Test public void writerCommentsAndCrlfMatchPinnedReader() throws Exception {
        String text = "# NOTE: This I2P config file must use UTF-8 encoding\n# Last saved: synthetic\n"
                + new String(encode(initialized(1)), StandardCharsets.UTF_8);
        assertEquals(49, I2pConfigSyntax.parse(utf8(text.replace("\n", "\r\n")),
                I2pConfigSyntax.Phase.INITIALIZED_FIELDS).size());
    }
    @Test public void rejectionMessageDoesNotDisclosePrivateInput() throws Exception {
        var fields = initialized(1); final String sentinel = "private-synthetic-sentinel";
        fields.put("i2np.ntcp2.sp", sentinel);
        try { I2pConfigSyntax.parse(encode(fields), I2pConfigSyntax.Phase.INITIALIZED_FIELDS); fail(); }
        catch (I2pConfigSyntax.Rejected rejected) {
            assertEquals(I2pConfigSyntax.Reason.MUTABLE_VALUE, rejected.reason);
            assertFalse(rejected.getMessage().contains(sentinel));
            assertNull(rejected.getCause());
        }
    }
    private static Map<String, String> initialized(int pattern) throws Exception {
        var fields = new LinkedHashMap<>(I2pConfigSyntax.parse(asset(), I2pConfigSyntax.Phase.INITIAL_ASSET));
        fields.put("router.firstVersion", "2.13.0"); fields.put("router.previousVersion", "2.13.0");
        fields.put("router.firstInstalled", "1791676800000"); fields.put("router.updateLastInstalled", "1791676800000");
        fields.put("i2np.ntcp.port", "12345");
        byte[] seed = new byte[32], iv = new byte[16]; Arrays.fill(seed, (byte) pattern); Arrays.fill(iv, (byte) pattern);
        fields.put("router.inboundPool.randomKey", Base64.encode(seed));
        fields.put("router.outboundPool.randomKey", Base64.encode(seed));
        fields.put("i2np.ntcp2.sp", Base64.encode(seed)); fields.put("i2np.ntcp2.iv", Base64.encode(iv));
        return fields;
    }
    private static byte[] asset() throws Exception {
        try (InputStream stream = I2pConfigSyntaxTest.class.getResourceAsStream("/i2p-persistent-config/router.config")) {
            assertNotNull(stream);
            final byte[] bytes = new byte[16385];
            int count = 0, read;
            while ((read = stream.read(bytes, count, bytes.length - count)) != -1) {
                assertTrue("Asset fixture read exceeds bound or makes no progress", read > 0 && count + read <= 16384);
                count += read;
            }
            return Arrays.copyOf(bytes, count);
        }
    }
    private static byte[] encode(Map<String, String> fields) {
        var text = new StringBuilder(); fields.forEach((key, value) -> text.append(key).append('=').append(value).append('\n'));
        return utf8(text.toString());
    }
    private static byte[] utf8(String value) { return value.getBytes(StandardCharsets.UTF_8); }
    private static void reject(byte[] bytes, I2pConfigSyntax.Phase phase, I2pConfigSyntax.Reason reason) throws Exception {
        try { I2pConfigSyntax.parse(bytes, phase); fail("Expected refusal"); }
        catch (I2pConfigSyntax.Rejected rejected) { assertEquals(reason, rejected.reason); }
    }
}
