package crypto.crab.app.purl.i2p;

import org.junit.runner.RunWith;
import org.junit.runners.Suite;
import crypto.crab.app.purl.tor.IsolatedTorProbe;

/** Opt-in ordinary-app entry, preservation and real I2P browsing checks. */
@RunWith(Suite.class)
@IsolatedTorProbe
@Suite.SuiteClasses({
        I2pVisitActivityTest.class,
        crypto.crab.app.purl.model.I2pBookmarkVisitDeviceTest.class,
        crypto.crab.app.purl.ui.web.NetworkLoggingTest.class,
        crypto.crab.app.purl.tor.TorTransportTest.class,
        crypto.crab.app.purl.utils.NativeFormForwardingTest.class,
        I2pBrowsingDeviceTest.class
})
public final class I2pIntegrationSuite { }
