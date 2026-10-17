package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.os.Build;
import android.security.NetworkSecurityPolicy;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.tor.IsolatedTorProbe;

/** Opt-in unchanged-manifest baseline: fixed local policy reads, no renderer or network. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class CleartextPolicyBaselineDeviceTest {
    @Test public void recordsActualUnchangedManifestPolicyForExactSdk() {
        var arguments=InstrumentationRegistry.getArguments();
        assumeTrue("Explicit unchanged-manifest characterization only", "true".equals(arguments.getString("purlCleartextBaselineProbe")));
        String selected=arguments.getString("purlExpectedSdk");
        assertTrue("An exact API26 or API36 cell is required", "26".equals(selected) || "36".equals(selected));
        assertEquals("Actual SDK must match selected cell",Integer.parseInt(selected),Build.VERSION.SDK_INT);
        NetworkSecurityPolicy policy=NetworkSecurityPolicy.getInstance();
        boolean base=policy.isCleartextTrafficPermitted();
        String onion="pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
        String[] hosts={"example.com","ordinary.invalid","unsupported.i2p","127.0.0.1",onion,"news."+onion};
        StringBuilder fixed=new StringBuilder("SDK=").append(Build.VERSION.SDK_INT).append(" base=").append(base);
        for(String host:hosts) {
            boolean admitted=policy.isCleartextTrafficPermitted(host);
            fixed.append(' ').append(host).append('=').append(admitted);
            assertEquals("Unchanged manifest must retain the base policy for fixed host "+host,base,admitted);
        }
        Log.i("PurlCleartextBaseline",fixed.toString());
    }
}
