package crypto.crab.purl.lab;

import org.junit.runner.RunWith;
import org.junit.runners.Suite;

/** One explicit runner target so no investigation class is silently omitted. */
@RunWith(Suite.class)
@Suite.SuiteClasses({ViewerLabTest.class, CdpFeasibilityTest.class, GeckoFeasibilityTest.class, PurlFitTest.class})
public final class ViewerLabSuite { }
