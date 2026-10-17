package crypto.crab.app.purl.utils;

import org.junit.runner.RunWith;
import org.junit.runners.Suite;

import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.ScreenCaptureViewerDeviceTest;

/** Single AGP selector; host XML independently requires all seven policy and two viewer methods. */
@IsolatedTorProbe
@RunWith(Suite.class)
@Suite.SuiteClasses({ScreenCapturePolicyDeviceTest.class, ScreenCaptureViewerDeviceTest.class})
public final class ScreenCapturePrimarySuite { }
