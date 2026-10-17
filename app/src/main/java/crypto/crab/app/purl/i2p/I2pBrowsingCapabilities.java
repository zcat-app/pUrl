package crypto.crab.app.purl.i2p;

/** Explicit destination-port allowlist. HTTPS retains normal platform trust and hostname checks. */
public final class I2pBrowsingCapabilities {
    private I2pBrowsingCapabilities() { }
    public static boolean supportsPort(int port) { return port == 80 || port == 443; }
}
