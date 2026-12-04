package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import crypto.crab.app.purl.BuildConfig;

import net.i2p.crypto.EncType;
import net.i2p.crypto.KeyGenerator;
import net.i2p.crypto.SigType;
import net.i2p.data.Base64;
import net.i2p.data.KeyCertificate;
import net.i2p.data.PrivateKeyFile;
import net.i2p.data.SigningPrivateKey;
import net.i2p.data.SigningPublicKey;
import net.i2p.data.router.RouterIdentity;
import net.i2p.data.router.RouterInfo;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/** Actual private-key/descriptor parsers and actual bounded filesystem refusals; no Router/network. */
public class I2pRouterStateTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();
    interface Work { void run() throws Exception; }
    private static void refuses(Work work) throws Exception {
        try { work.run(); fail("Expected persistent authority refusal"); } catch (IOException expected) { }
    }
    private static Map<String, String> bytes(Path root) throws Exception {
        final var result = new TreeMap<String, String>();
        try (final var paths = Files.walk(root)) {
            for (final var p : paths.toList()) if (Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                result.put(root.relativize(p).toString(), I2pRouterState.digest(Files.readAllBytes(p)));
        }
        return result;
    }
    @Test public void trulyAbsentFirstIdentityAndInterruptedInitializationAreDistinctAndPreserved() throws Exception {
        Path base = temporary.newFolder().toPath();
        refuses(() -> I2pRouterState.admit(base, false)); assertFalse(Files.exists(base.resolve("i2p-router-v1")));
        I2pRouterState first = I2pRouterState.admit(base, true); assertTrue(first.initializing);
        Map<String, String> before = bytes(first.root);
        refuses(() -> I2pRouterState.admit(base, true)); assertEquals(before, bytes(first.root));
        Files.write(first.root.resolve("router.keys.dat"), new byte[]{1,2,3}); before = bytes(first.root);
        refuses(() -> I2pRouterState.admit(base, true)); assertEquals(before, bytes(first.root));
        assertTrue(Files.exists(first.root.resolve("enrollment.intent")));
    }
    @Test public void persistedOverridesDuplicatesEscapesTypesAndMissingPairsRefuseBeforeConstructor() throws Exception {
        final byte[] initial = I2pRouterPolicy.initialConfig(); I2pRouterPolicy.parse(initial);
        final String text = new String(initial, StandardCharsets.US_ASCII);
        for (final var suffix : new String[]{"i2p.dir.router=/other\n", "router.rebuildKeys=true\n", "router.sigType=0\n",
                "router.encType=0\n", "jbigi.enable=true\n", "i2p.naming.impl=external\n", "router.keepHistory=true\n",
                "router.inboundPool.randomKey=" + Base64.encode(new byte[32]) + "\n", "unknown=1\n", "x\\u0079=1\n"})
            refuses(() -> I2pRouterPolicy.parse((text + suffix).getBytes(StandardCharsets.US_ASCII)));
        refuses(() -> I2pRouterPolicy.parse(text.replace("router.networkID=2", "router.networkID=3").getBytes(StandardCharsets.US_ASCII)));
        refuses(() -> I2pRouterPolicy.parse(text.replace("router.sigType=7\n", "").getBytes(StandardCharsets.US_ASCII)));
        final var fixture = fixture(); final byte[] old = Files.readAllBytes(fixture.root.resolve("router.config"));
        Files.write(fixture.root.resolve("router.config"), (new String(old, StandardCharsets.US_ASCII) + "i2p.dir.config=/borrowed\n").getBytes(StandardCharsets.US_ASCII));
        final var before = bytes(fixture.root); refuses(() -> I2pRouterState.admit(fixture.root.getParent(), true)); assertEquals(before, bytes(fixture.root));
    }
    @Test public void enrollmentAndReopenAcceptSelectedAndPreviousRuntimeMetadata() throws Exception {
        final var state = fixture();
        final var config = state.root.resolve("router.config");
        final String old = Files.readString(config);
        final String mixed = old.replace("router.previousVersion=2.13.0",
                "router.previousVersion=" + BuildConfig.I2P_RUNTIME_VERSION)
                + "router.previousFullVersion=" + BuildConfig.I2P_RUNTIME_VERSION + "-0\n";
        final String current = mixed.replace("router.firstVersion=2.13.0",
                "router.firstVersion=" + BuildConfig.I2P_RUNTIME_VERSION);
        for (final var text : new String[]{old, mixed, current}) {
            Files.writeString(config, text);
            final var before = bytes(state.root);
            state.validateInitialAuthorityWhenReady();
            assertTrue(state.validateInitialAuthorityWhenReady());
            I2pRouterState.admit(state.root.getParent(), false);
            assertEquals(before, bytes(state.root));
        }
        Files.writeString(config, current.replace("router.previousVersion=" + BuildConfig.I2P_RUNTIME_VERSION,
                "router.previousVersion=9.99.0"));
        final var before = bytes(state.root);
        refuses(state::validateInitialAuthorityWhenReady);
        refuses(() -> I2pRouterState.admit(state.root.getParent(), false));
        assertEquals(before, bytes(state.root));
    }

    @Test public void realKeyPairsAndSignedDescriptorAdmitButCorruptionTrailingAndConflictPreserveBytes() throws Exception {
        final var fixture = fixture(); I2pRouterState.admit(fixture.root.getParent(), false);
        final var keyPath = fixture.root.resolve("router.keys.dat"); final byte[] good = Files.readAllBytes(keyPath);
        for (final var bad : new byte[][]{Arrays.copyOf(good, good.length - 1), Arrays.copyOf(good, good.length + 1), corrupt(good, good.length - 1)}) {
            Files.write(keyPath, bad); final var before = bytes(fixture.root);
            refuses(() -> I2pRouterState.admit(fixture.root.getParent(), true)); assertEquals(before, bytes(fixture.root));
        }
        Files.write(keyPath, good); final var descriptor = fixture.root.resolve("router.info"); final byte[] info = Files.readAllBytes(descriptor);
        Files.write(descriptor, corrupt(info, info.length - 1)); final var before = bytes(fixture.root);
        refuses(() -> I2pRouterState.admit(fixture.root.getParent(), true)); assertEquals(before, bytes(fixture.root));
        Files.write(descriptor, info); I2pRouterState.admit(fixture.root.getParent(), false);
    }
    @Test public void enrollmentMismatchPartialBackupAndInterruptedConfigNeverResetKnownIdentity() throws Exception {
        final var f = fixture(); final var root = f.root;
        final var record = root.resolve("enrollment-v1"); byte[] original = Files.readAllBytes(record);
        String text = new String(original, StandardCharsets.US_ASCII); String[] lines = text.split("\n");
        byte[] wrong = Base64.decode(lines[3]); wrong[0] ^= 1;
        Files.write(record, text.replace(lines[3], Base64.encode(wrong)).getBytes(StandardCharsets.US_ASCII));
        var before = bytes(root); refuses(() -> I2pRouterState.admit(root.getParent(), true)); assertEquals(before, bytes(root));
        Files.write(record, original); final var backup = root.resolve("keyBackup/privateEncryption.key"); byte[] saved = Files.readAllBytes(backup);
        Files.write(backup, new byte[]{1}); before = bytes(root); refuses(() -> I2pRouterState.admit(root.getParent(), true)); assertEquals(before, bytes(root));
        Files.write(backup, saved);
        for (final var pending : new String[]{"router.config.tmp", "enrollment-v1.new", "router.keys"}) {
            Files.write(root.resolve(pending), new byte[]{9,8,7}); before = bytes(root);
            refuses(() -> I2pRouterState.admit(root.getParent(), true)); assertEquals(before, bytes(root)); Files.delete(root.resolve(pending));
        }
        I2pRouterState.admit(root.getParent(), false);
    }
    @Test public void aliasUnknownWorkingStateAndUnsupportedRuntimeRefuseWithoutEffects() throws Exception {
        final var f = fixture(); final var outside = temporary.newFile().toPath(); Files.write(outside, new byte[]{3});
        Files.createSymbolicLink(f.root.resolve("unknown"), outside); final var before = bytes(f.root);
        refuses(() -> I2pRouterState.admit(f.root.getParent(), true)); assertEquals(before, bytes(f.root));
        Files.delete(f.root.resolve("unknown")); Files.write(f.root.resolve("tmp/unknown"), new byte[]{1});
        final var cacheBefore = bytes(f.root); refuses(() -> I2pRouterState.admit(f.root.getParent(), true)); assertEquals(cacheBefore, bytes(f.root));
        assertEquals(I2pRunAdmission.Refusal.UNSUPPORTED_ANDROID_RUNTIME, I2pRunAdmission.firstMissing());
        refuses(I2pRunAdmission::requireAvailable); assertEquals(cacheBefore, bytes(f.root));
    }
    @Test public void supportedNetDbShardsAndSignedRecordsPreserveAuthority() throws Exception {
        final var f = fixture(); final var db = Files.createDirectory(f.root.resolve("netDb"));
        for (char c : Base64.ALPHABET_I2P.toCharArray()) Files.createDirectory(db.resolve("r" + c));
        var before = bytes(f.root); I2pRouterState.admit(f.root.getParent(), false); assertEquals(before, bytes(f.root));
        final String hash = new String(Files.readAllBytes(f.root.resolve("enrollment-v1")), StandardCharsets.US_ASCII).split("\n")[3];
        final String name = "routerInfo-" + hash + ".dat";
        final byte[] info = Files.readAllBytes(f.root.resolve("router.info"));
        Files.write(db.resolve(name), info); before = bytes(f.root);
        I2pRouterState.admit(f.root.getParent(), false); assertEquals(before, bytes(f.root));
        Files.move(db.resolve(name), db.resolve("r" + hash.charAt(0)).resolve(name)); before = bytes(f.root);
        I2pRouterState.admit(f.root.getParent(), false); assertEquals(before, bytes(f.root));
    }
    @Test public void netDbWrongShardDuplicatesAndCorruptionNeverChangeBytes() throws Exception {
        final var f = fixture(); final var db = Files.createDirectory(f.root.resolve("netDb"));
        final String hash = new String(Files.readAllBytes(f.root.resolve("enrollment-v1")), StandardCharsets.US_ASCII).split("\n")[3];
        final String name = "routerInfo-" + hash + ".dat"; final byte[] info = Files.readAllBytes(f.root.resolve("router.info"));
        final var shard = Files.createDirectory(db.resolve("r" + hash.charAt(0)));
        final var file = db.resolve(name); Files.write(file, info); Files.write(shard.resolve(name), info);
        var before = bytes(f.root); refuses(() -> I2pRouterState.admit(f.root.getParent(), false)); assertEquals(before, bytes(f.root));
        Files.delete(shard.resolve(name));
        final var wrong = Files.createDirectory(db.resolve("r" + (hash.charAt(0) == 'A' ? 'B' : 'A')));
        Files.move(file, wrong.resolve(name)); before = bytes(f.root);
        refuses(() -> I2pRouterState.admit(f.root.getParent(), false)); assertEquals(before, bytes(f.root));
        Files.move(wrong.resolve(name), file);
        final byte[] differentHash = Base64.decode(hash); differentHash[0] ^= 1;
        final var mismatch = db.resolve("routerInfo-" + Base64.encode(differentHash) + ".dat");
        Files.move(file, mismatch); before = bytes(f.root);
        refuses(() -> I2pRouterState.admit(f.root.getParent(), false)); assertEquals(before, bytes(f.root));
        Files.move(mismatch, file);
        for (final var bad : new byte[][]{corrupt(info, info.length - 1), Arrays.copyOf(info, info.length + 1),
                new byte[RouterInfo.MAX_UNCOMPRESSED_SIZE + 1]}) {
            Files.write(file, bad); before = bytes(f.root);
            refuses(() -> I2pRouterState.admit(f.root.getParent(), false)); assertEquals(before, bytes(f.root));
        }
    }
    @Test public void netDbAliasesSpecialShapesAndUnknownObjectsRemainBlocked() throws Exception {
        final var f = fixture(); final var db = Files.createDirectory(f.root.resolve("netDb"));
        final String hash = new String(Files.readAllBytes(f.root.resolve("enrollment-v1")), StandardCharsets.US_ASCII).split("\n")[3];
        final var file = db.resolve("routerInfo-" + hash + ".dat");
        final var authority = f.root.resolve("router.info"); final var before = bytes(f.root);
        Files.createSymbolicLink(file, authority); refuses(() -> I2pRouterState.admit(f.root.getParent(), false));
        Files.delete(file); assertEquals(before, bytes(f.root));
        Files.createLink(file, authority); final var linked = bytes(f.root);
        refuses(() -> I2pRouterState.admit(f.root.getParent(), false)); assertEquals(linked, bytes(f.root));
        Files.delete(file); Files.createDirectory(file); refuses(() -> I2pRouterState.admit(f.root.getParent(), false));
        Files.delete(file); Files.createDirectory(db.resolve("rA")); Files.createDirectory(db.resolve("rA/nested"));
        refuses(() -> I2pRouterState.admit(f.root.getParent(), false)); assertEquals(before, bytes(f.root));
    }
    @Test public void netDbInventoryBoundRefusesBeforeDescriptorParsing() throws Exception {
        final var db = temporary.newFolder().toPath();
        for (int i = 0; i <= I2pNetDbState.MAX_ROUTERS; i++) {
            byte[] hash = new byte[32]; java.nio.ByteBuffer.wrap(hash).putInt(i);
            Files.write(db.resolve("routerInfo-" + Base64.encode(hash) + ".dat"), new byte[0]);
        }
        try { I2pNetDbState.validate(db); fail("Expected bounded inventory refusal"); }
        catch (IOException expected) { assertEquals("netDb entry bound", expected.getMessage()); }
        try (final var entries = Files.list(db)) { assertEquals(I2pNetDbState.MAX_ROUTERS + 1, entries.count()); }
    }
    @Test public void knownCleanCachesPermitRepeatedSameIdentityAdmissionWithoutWrites() throws Exception {
        final var state = fixture(); final var root = state.root;
        Files.createDirectory(root.resolve("peerProfiles"));
        for (char c : Base64.ALPHABET_I2P.toCharArray()) Files.createDirectory(root.resolve("peerProfiles/p" + c));
        Files.createDirectories(root.resolve("tmp/i2p-ABCDEFGH.tmp"));
        Files.createDirectory(root.resolve("logs"));
        for (int slot = 0; slot <= 2; slot++) Files.writeString(root.resolve("logs/log-" + slot + ".txt"), "retained default log");
        final var profile = new ByteArrayOutputStream();
        try (final var gzip = new java.util.zip.GZIPOutputStream(profile)) {
            gzip.write("lastSentToSuccessfully=2\n".getBytes(StandardCharsets.UTF_8));
        }
        Files.write(root.resolve("peerProfiles/pA/profile-" + Base64.encode(new byte[32]) + ".txt.gz"), profile.toByteArray());
        final var before = bytes(root);
        final byte[] identity = Files.readAllBytes(root.resolve("router.keys.dat"));
        assertFalse(I2pRouterState.admit(root.getParent(), false).initializing);
        assertFalse(I2pRouterState.admit(root.getParent(), false).initializing);
        assertArrayEquals(identity, Files.readAllBytes(root.resolve("router.keys.dat")));
        assertEquals(before, bytes(root));
        refuses(I2pRunAdmission::requireAvailable); // Cache support cannot admit this non-Android runtime.
    }
    @Test public void initialIdentityBeforeNtcpPublicationWaitsForCompleteStableAuthority() throws Exception {
        final var state = fixture(); final var config = state.root.resolve("router.config");
        final String full = Files.readString(config, StandardCharsets.US_ASCII);
        final String early = full.replaceAll("(?m)^i2np\\.ntcp(?:2\\.(?:sp|iv)|\\.port)=.*\\n", "");
        assertNotEquals(full, early); Files.writeString(config, early, StandardCharsets.US_ASCII);
        final var before = bytes(state.root);
        // A real signed descriptor and all private/public backup files already exist.
        refuses(state::validateAuthority); // The former completion path rejects this valid earlier phase.
        assertFalse(state.validateInitialAuthorityWhenReady());assertFalse(state.validateInitialAuthorityWhenReady());
        assertEquals(before, bytes(state.root));
        Files.writeString(config, early + "i2np.ntcp.port=12345\n", StandardCharsets.US_ASCII);
        assertFalse(state.validateInitialAuthorityWhenReady());
        Files.writeString(config, full, StandardCharsets.US_ASCII);
        final var complete = bytes(state.root);
        assertFalse(state.validateInitialAuthorityWhenReady());assertTrue(state.validateInitialAuthorityWhenReady());
        assertEquals(complete, bytes(state.root));
    }
    @Test public void initialMissingArtifactsAndConfigPublicationNeverGrantCompletion() throws Exception {
        final var state = fixture(); final var before = bytes(state.root);
        for (final var name : new String[]{"router.keys.dat", "router.info", "keyBackup/privateEncryption.key",
                "keyBackup/publicEncryption.key", "keyBackup/privateSigning.key", "keyBackup/publicSigning.key"}) {
            final var file = state.root.resolve(name); final byte[] saved = Files.readAllBytes(file);
            Files.delete(file); assertFalse(state.validateInitialAuthorityWhenReady());
            Files.write(file, saved);assertFalse(state.validateInitialAuthorityWhenReady());
            assertTrue(state.validateInitialAuthorityWhenReady());
        }
        final var pending = state.root.resolve("router.config.tmp");Files.write(pending, new byte[]{1});
        assertFalse(state.validateInitialAuthorityWhenReady());assertFalse(state.validateInitialAuthorityWhenReady());
        Files.delete(pending);assertFalse(state.validateInitialAuthorityWhenReady());assertTrue(state.validateInitialAuthorityWhenReady());
        assertEquals(before, bytes(state.root));
    }
    @Test public void initialAuthorityChangeRequiresAnotherMatchingObservation() throws Exception {
        final var state = fixture();assertFalse(state.validateInitialAuthorityWhenReady());
        final var config = state.root.resolve("router.config");
        Files.writeString(config, Files.readString(config) + "# completed upstream publication\n", StandardCharsets.US_ASCII);
        final var before = bytes(state.root);
        assertFalse(state.validateInitialAuthorityWhenReady());assertTrue(state.validateInitialAuthorityWhenReady());
        assertEquals(before, bytes(state.root));
    }
    @Test public void malformedCompleteInitialAuthorityFailsInsteadOfRetrying() throws Exception {
        final var configState = fixture();final var config = configState.root.resolve("router.config");
        Files.writeString(config, Files.readString(config).replace("i2np.ntcp.port=12345", "i2np.ntcp.port=0"));
        final var configBefore = bytes(configState.root);
        refuses(configState::validateInitialAuthorityWhenReady);assertEquals(configBefore, bytes(configState.root));
        for (final var name : new String[]{"router.keys.dat", "router.info", "keyBackup/publicSigning.key"}) {
            final var state = fixture();final var file = state.root.resolve(name);final byte[] saved = Files.readAllBytes(file);
            Files.write(file, corrupt(saved, saved.length - 1));final var before = bytes(state.root);
            assertFalse(state.validateInitialAuthorityWhenReady());
            refuses(state::validateInitialAuthorityWhenReady);assertEquals(before, bytes(state.root));
        }
        final var unknown = fixture();Files.write(unknown.root.resolve("unknown"), new byte[]{7});final var before = bytes(unknown.root);
        assertFalse(unknown.validateInitialAuthorityWhenReady());refuses(unknown::validateInitialAuthorityWhenReady);
        assertEquals(before, bytes(unknown.root));
    }
    @Test public void initialAuthorityAliasIsNeverAReadinessSignal() throws Exception {
        final var state = fixture();final var file = state.root.resolve("keyBackup/publicSigning.key");
        final byte[] saved = Files.readAllBytes(file);final var outside = temporary.newFile().toPath();Files.write(outside, saved);
        Files.delete(file);Files.createSymbolicLink(file, outside);
        refuses(state::validateInitialAuthorityWhenReady);assertArrayEquals(saved, Files.readAllBytes(outside));
    }
    @Test public void retainedAuthorityStillRefusesMissingNtcpWithoutPendingAdmission() throws Exception {
        final var state = fixture();final var retained = I2pRouterState.admit(state.root.getParent(), false);
        refuses(retained::validateInitialAuthorityWhenReady);
        final var config = state.root.resolve("router.config");
        Files.writeString(config, Files.readString(config).replaceAll("(?m)^i2np\\.ntcp(?:2\\.(?:sp|iv)|\\.port)=.*\\n", ""));
        final var before = bytes(state.root);refuses(() -> I2pRouterState.admit(state.root.getParent(), false));
        assertEquals(before, bytes(state.root));
    }
    private static byte[] corrupt(byte[] bytes, int index) { byte[] result = bytes.clone(); result[index] ^= 1; return result; }
    private I2pRouterState fixture() throws Exception {
        Path base = temporary.newFolder().toPath(); final var state = I2pRouterState.admit(base, true); final var root = state.root;
        final var generator = KeyGenerator.getInstance(); final var encryption = generator.generatePKIKeys(EncType.ECIES_X25519);
        final var signing = generator.generateSigningKeys(SigType.EdDSA_SHA512_Ed25519);
        final var sp = (SigningPublicKey) signing[0]; final var sk = (SigningPrivateKey) signing[1];
        final var certificate = new KeyCertificate(sp, encryption.getPublic()); final byte[] padding = new byte[320]; Arrays.fill(padding, (byte)11);
        new PrivateKeyFile(root.resolve("router.keys.dat").toFile(), encryption.getPublic(), sp, certificate, encryption.getPrivate(), sk, padding).write();
        final var identity = new RouterIdentity(); identity.setPublicKey(encryption.getPublic()); identity.setSigningPublicKey(sp); identity.setCertificate(certificate); identity.setPadding(padding);
        final var info = new RouterInfo(); info.setIdentity(identity); info.setPublished(System.currentTimeMillis()); info.setAddresses(java.util.Collections.emptySet());
        final var options = new Properties(); options.setProperty("netId", "2"); info.setOptions(options); info.sign(sk);
        final var output = new ByteArrayOutputStream(); info.writeBytes(output); Files.write(root.resolve("router.info"), output.toByteArray());
        final byte[] nonzero = new byte[32]; Arrays.fill(nonzero, (byte)9); final byte[] iv = new byte[16]; Arrays.fill(iv, (byte)8);
        final var text = new String(I2pRouterPolicy.initialConfig(), StandardCharsets.US_ASCII)
                + "router.firstVersion=2.13.0\nrouter.previousVersion=2.13.0\nrouter.firstInstalled=1\nrouter.updateLastInstalled=1\n"
                + "router.inboundPool.randomKey=" + Base64.encode(nonzero) + "\nrouter.outboundPool.randomKey=" + Base64.encode(nonzero)
                + "\ni2np.ntcp.port=12345\ni2np.ntcp2.sp=" + Base64.encode(nonzero) + "\ni2np.ntcp2.iv=" + Base64.encode(iv) + "\n";
        Files.write(root.resolve("router.config"), text.getBytes(StandardCharsets.US_ASCII)); Files.createDirectory(root.resolve("keyBackup"));
        Files.write(root.resolve("keyBackup/privateEncryption.key"), encryption.getPrivate().getData()); Files.write(root.resolve("keyBackup/publicEncryption.key"), encryption.getPublic().getData());
        Files.write(root.resolve("keyBackup/privateSigning.key"), sk.getData()); Files.write(root.resolve("keyBackup/publicSigning.key"), sp.getData());
        final var record = "PURL-I2P-STATE-1\n" + I2pRouterState.intent(root) + "\n" + I2pRouterState.digest(I2pRouterPolicy.initialConfig()) + "\n" + identity.calculateHash().toBase64() + "\n";
        Files.write(root.resolve("enrollment-v1"), record.getBytes(StandardCharsets.US_ASCII)); return state;
    }
}
