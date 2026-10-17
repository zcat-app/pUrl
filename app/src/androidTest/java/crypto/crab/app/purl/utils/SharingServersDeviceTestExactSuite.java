package crypto.crab.app.purl.utils;

import org.junit.runner.RunWith;
import org.junit.runners.Suite;

import crypto.crab.app.purl.tor.IsolatedTorProbe;

/** Exact original8 plus paste2 and revised lifetime3; comma-free transport through the pinned AGP test engine. */
@RunWith(Suite.class)
@Suite.SuiteClasses({SharingServersDeviceTest.class, SharingServersSaveLifetimeDeviceTest.class})
@IsolatedTorProbe
public class SharingServersDeviceTestExactSuite { }
