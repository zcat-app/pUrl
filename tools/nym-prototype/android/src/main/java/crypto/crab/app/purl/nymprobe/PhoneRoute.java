package crypto.crab.app.purl.nymprobe;

import android.content.Context;
import org.json.JSONObject;

/** One original Nym process and renderer; event callbacks only revoke this captured episode. */
final class PhoneRoute {
    final PhoneEpisode episode;
    final JSONObject facts=new JSONObject();
    private final Context context;
    private final NymGeneration generations;
    private final ViewerLease leases;
    private final PhoneNetworkWatch network;
    NymLifecycleSession nym;
    HeadlessViewer viewer;
    PhoneControls controls;
    PhoneRoute(Context context,NymGeneration generations,ViewerLease leases,PhoneEpisode episode,PhoneNetworkWatch network) {
        this.context=context;this.generations=generations;this.leases=leases;this.episode=episode;this.network=network;
    }
    void start(boolean holdHeaders) throws Exception {
        network.requireSelected();
        if(!episode.current())throw new IllegalStateException("Original owner already invalid");
        nym=NymLifecycleSession.prepareOwned(context,generations,episode,null);
        controls=new PhoneControls(episode,() -> nym.admits() && network.selectedCurrent());
        episode.bind(() -> controls.revoke(nym::closeAdmission));
        facts.put("client",nym.facts);
        nym.startOwned(network::requireSelected);
        nym.awaitReady();
        if(!episode.current())throw new IllegalStateException("Owner lost during startup");
        viewer=new HeadlessViewer(context,leases,nym,holdHeaders,false);
        facts.put("client",nym.facts).put("viewer",viewer.facts);
    }
    void retire() throws Exception {
        episode.invalidate("EXPLICIT_STOP");
        if(controls!=null && !controls.awaitRetired())throw new IllegalStateException("Original control revocation/callers not retired");
        if(controls!=null)facts.put("controls",new JSONObject().put("registered",controls.registered()).put("refused",controls.refused())
                .put("cancelled",controls.cancelled()).put("active",controls.active()).put("producers",controls.producers()).put("retired",true));
        if(viewer!=null)viewer.retire(); // Failure retains the original slot; caller falls back to abandon.
        if(nym!=null)nym.stop(false,true);
        facts.put("retired",true).put("invalidationReason",episode.reason());
    }
    void abandon() { episode.invalidate("ABANDON"); if(nym!=null)nym.abandon(); }
}
