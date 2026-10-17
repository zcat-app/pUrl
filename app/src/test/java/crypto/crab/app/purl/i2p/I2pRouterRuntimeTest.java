package crypto.crab.app.purl.i2p;

import org.junit.Test;
import static org.junit.Assert.*;

public final class I2pRouterRuntimeTest {
    @Test public void cachedPeerRequiresFreshSignedNonlocalNetworkTwoAndSupportedTransport() throws Exception {
        final long now = 1_800_000_000_000L;
        final var local = new net.i2p.data.Hash(new byte[32]);
        final var good = peer(now, 2, "NTCP2");
        assertTrue(I2pRouterRuntime.reusablePeer(good, local, now));
        assertFalse(I2pRouterRuntime.reusablePeer(good, good.getIdentity().calculateHash(), now));
        assertFalse(I2pRouterRuntime.reusablePeer(peer(now - 24L * 60 * 60 * 1000 - 1, 2, "NTCP2"), local, now));
        assertFalse(I2pRouterRuntime.reusablePeer(peer(now + 10L * 60 * 1000 + 1, 2, "NTCP2"), local, now));
        assertFalse(I2pRouterRuntime.reusablePeer(peer(now, 3, "NTCP2"), local, now));
        assertFalse(I2pRouterRuntime.reusablePeer(peer(now, 2, "SSU2"), local, now));
        assertFalse(I2pRouterRuntime.reusablePeer(null, local, now));
        final var bytes = new java.io.ByteArrayOutputStream(); good.writeBytes(bytes);
        final byte[] corrupted = bytes.toByteArray(); corrupted[corrupted.length - 1] ^= 1;
        final var invalid = new net.i2p.data.router.RouterInfo();
        invalid.readBytes(new java.io.ByteArrayInputStream(corrupted), false);
        assertFalse(I2pRouterRuntime.reusablePeer(invalid, local, now));
    }

    private static net.i2p.data.router.RouterInfo peer(long published, int network, String transport) throws Exception {
        final var generator = net.i2p.crypto.KeyGenerator.getInstance();
        final var encryption = generator.generatePKIKeys(net.i2p.crypto.EncType.ECIES_X25519);
        final var signing = generator.generateSigningKeys(net.i2p.crypto.SigType.EdDSA_SHA512_Ed25519);
        final var publicSigning = (net.i2p.data.SigningPublicKey) signing[0];
        final var identity = new net.i2p.data.router.RouterIdentity();
        identity.setPublicKey(encryption.getPublic()); identity.setSigningPublicKey(publicSigning);
        identity.setCertificate(new net.i2p.data.KeyCertificate(publicSigning, encryption.getPublic()));
        identity.setPadding(new byte[320]);
        final var info = new net.i2p.data.router.RouterInfo(); info.setIdentity(identity); info.setPublished(published);
        final var address = new net.i2p.util.OrderedProperties(); address.setProperty("host", "192.0.2.1"); address.setProperty("port", "12345");
        info.setAddresses(java.util.List.of(new net.i2p.data.router.RouterAddress(transport, address, 10)));
        final var options = new java.util.Properties(); options.setProperty("netId", Integer.toString(network)); info.setOptions(options);
        info.sign((net.i2p.data.SigningPrivateKey) signing[1]); return info;
    }

    @Test public void productionSessionEnablesModernAndLegacyPeersAndPreservesUnpublishedTwoHopPolicy() {
        final var options = I2pRouterRuntime.sessionOptions();
        assertEquals("4,0", options.getProperty("i2cp.leaseSetEncType"));
        assertEquals("EdDSA_SHA512_Ed25519", options.getProperty("i2cp.destination.sigType"));
        assertEquals("true", options.getProperty("i2cp.dontPublishLeaseSet"));
        for (final var direction : new String[]{"inbound", "outbound"}) {
            assertEquals("2", options.getProperty(direction + ".length"));
            assertEquals("0", options.getProperty(direction + ".lengthVariance"));
            assertEquals("1", options.getProperty(direction + ".quantity"));
            assertEquals("0", options.getProperty(direction + ".backupQuantity"));
            assertEquals("false", options.getProperty(direction + ".allowZeroHop"));
        }
        options.clear();
        assertEquals("4,0", I2pRouterRuntime.sessionOptions().getProperty("i2cp.leaseSetEncType"));
    }
}
