package crypto.crab.app.purl.nymprobe;

import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/** Slice5 driver. Physical transitions are explicit; callbacks never Start or Load. */
public final class NymPhoneProbe extends Instrumentation {
    private Bundle args;
    private final JSONObject report=new JSONObject();
    private final JSONArray requests=new JSONArray(),routes=new JSONArray(),activities=new JSONArray(),networkAdmissions=new JSONArray();
    private final NymGeneration generations=new NymGeneration();
    private final ViewerLease leases=new ViewerLease();
    private final Proxy socks=new Proxy(Proxy.Type.SOCKS,new InetSocketAddress("127.0.0.1",31561));
    private PhoneActivityOwner activityOwner;
    private PhoneRoute route;
    private NymLifecycleSession bindingSession;
    private PhoneEpisode bindingOwner;
    private Thread bindingCaller;
    private PhoneBindingBarrier bindingCheckpoint;
    private HeadlessViewer directViewer;
    private String ipEndpoint;
    private int explicitLoads;
    @Override public void onCreate(Bundle input) { args=input;start(); }
    private void checkpoint() {
        AtomicFile file=new AtomicFile(new File(getTargetContext().getNoBackupFilesDir(),"slice1-report.json"));
        FileOutputStream stream=null;
        try { stream=file.startWrite();stream.write(report.toString(2).getBytes(StandardCharsets.UTF_8));file.finishWrite(stream); }
        catch(Exception error) { if(stream!=null)file.failWrite(stream);throw new IllegalStateException(error); }
    }
    private void phase(String value) throws Exception { report.put("phase",value);checkpoint(); }
    private void status(int resource) throws Exception {
        if(activityOwner!=null)ProbeMain.call(() -> { activityOwner.activity.status(getTargetContext().getString(resource));return null; });
    }
    private void startUi(PhoneUiLifetime lifetime) throws Exception { startUi(lifetime,report.optJSONObject("networkBefore")); }
    private void startUi(PhoneUiLifetime lifetime,JSONObject selected) throws Exception {
        if(!"preview".equals(args.getString("cell"))) {
            if(selected==null)throw new IOException("No selected Network");
            PhoneNetworkSelection selection=new PhoneNetworkSelection(selected.getString("network"),selected.getBoolean("wifi"),selected.getBoolean("vpn"));
            lifetime.networkWatch=new PhoneNetworkWatch(getTargetContext(),lifetime.episode,selection);
            JSONObject observed=PhoneMeasurements.network(getTargetContext());
            boolean matches=selection.matches(observed.getString("network"),observed.getBoolean("wifi"),observed.getBoolean("vpn"),observed.getBoolean("validated"))
                    && lifetime.networkWatch.expected().equals(selection.network) && lifetime.episode.current();
            networkAdmissions.put(new JSONObject().put("selected",selection.network).put("observed",observed).put("matched",matches).put("stage","before-ui-and-sdk"));
            try {
                if(!matches)throw new IOException("Selected Network changed before UI/SDK admission");
                lifetime.networkWatch.requireSelected();
            } catch(Exception error) { lifetime.episode.invalidate("SELECTED_NETWORK_CHANGED");lifetime.networkWatch.close();throw error; }
        }
        try { activityOwner=new PhoneActivityOwner(lifetime); }
        catch(Exception error) { if(lifetime.networkWatch!=null)lifetime.networkWatch.close();throw error; }
        PhoneActivityOwner original=activityOwner;
        ProbeMain.call(() -> { getTargetContext().startActivity(intent(original));return null; });
        if(!original.firstResume.await(15,TimeUnit.SECONDS))throw new IOException("Owned Activity did not resume");
    }
    private Intent intent(PhoneActivityOwner owner) {
        return new Intent(getTargetContext(),NymPhoneActivity.class).putExtra("owner",owner.nonce)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }
    private void closeUi() throws Exception {
        if(activityOwner==null)return;
        PhoneActivityOwner original=activityOwner;
        ProbeMain.call(() -> { if(original.activity!=null)original.activity.finish();return null; });
        if(!original.destroyed.await(10,TimeUnit.SECONDS))throw new IOException("Original Activity destruction unobserved");
        activities.put(new JSONObject().put("nonce",original.nonce).put("events",original.snapshot())
                .put("resumes",original.resumes.get()).put("stops",original.stops.get()).put("failure",original.failure));
        PhoneUiLifetime lifetime=(PhoneUiLifetime)original.listener;
        if(lifetime.networkWatch!=null) {
            JSONObject row=activities.getJSONObject(activities.length()-1);
            row.put("expectedDefaultNetwork",lifetime.networkWatch.expected()).put("networkEvents",lifetime.networkWatch.snapshot());
            lifetime.networkWatch.close();
        }
        original.release();activityOwner=null;
    }
    private PhoneRoute startRoute(PhoneUiLifetime owner,boolean headers) throws Exception {
        route=new PhoneRoute(getTargetContext(),generations,leases,owner.episode,owner.networkWatch);routes.put(route.facts);
        route.start(headers);checkpoint();return route;
    }
    private void closeRoute() throws Exception { if(route!=null) { route.retire();checkpoint();route=null; } }
    private JSONObject fetch(Proxy proxy,String label,int seconds) throws Exception {
        if(proxy.type()!=Proxy.Type.SOCKS) {
            if(activityOwner==null || activityOwner.stops.get()!=0)throw new IOException("No current foreground control owner");
            ((PhoneUiLifetime)activityOwner.listener).networkWatch.requireSelected();
            return ProbeRequests.fetch(okhttp3.HttpUrl.get(ipEndpoint),proxy,label,seconds,requests,this::checkpoint);
        }
        PhoneRoute original=route;
        if(original==null || original.controls==null)throw new IOException("No original control route");
        try(PhoneControls.Permit permit=original.controls.permit()) {
            try { return ProbeRequests.fetch(okhttp3.HttpUrl.get(ipEndpoint),proxy,label,seconds,requests,this::checkpoint,permit); }
            finally {
                requests.getJSONObject(requests.length()-1).put("generation",original.nym.generation)
                        .put("registrationRefused",permit.registrationRefused);checkpoint();
            }
        }
    }
    private static String ip(JSONObject row) throws Exception {
        return android.net.InetAddresses.parseNumericAddress(new JSONObject(row.getString("body")).getString("ip")).getHostAddress();
    }
    private void positive(PhoneRoute original,String expected) throws Exception {
        String nativeIp=HeadlessViewer.unique(ipEndpoint,"phone-native"),intercepted=HeadlessViewer.unique(ipEndpoint,"phone-intercepted");
        String root=HeadlessViewer.unique("https://api.ipify.org/__purl_phone_fixture","phone-root");
        String html="<!doctype html><html><body><iframe width=1000 height=250 src=\""+nativeIp.replace("&","&amp;")+"\"></iframe>"
                +"<iframe width=1000 height=250 src=\""+intercepted.replace("&","&amp;")+"\"></iframe></body></html>";
        explicitLoads++;
        var load=original.viewer.begin(root,root,Map.of(intercepted,"phone-intercepted"),Set.of(nativeIp),html);
        original.facts.put("renderedNymMatches",original.viewer.find(load,expected,2));
    }
    private void preview() throws Exception {
        startUi(new PhoneUiLifetime());
        report.put("preview100",ProbeMain.call(() -> activityOwner.activity.preview(1.0f)));
        report.put("preview200",ProbeMain.call(() -> activityOwner.activity.preview(2.0f)));
        report.put("result","PREVIEWS_READY");
    }
    private void functional(boolean vpn) throws Exception {
        JSONObject network=PhoneMeasurements.network(getTargetContext());report.put("networkBefore",network);
        if(network.getBoolean("vpn")!=vpn || !network.getBoolean("validated"))throw new IOException("Expected effective VPN/network state not present");
        PhoneUiLifetime firstOwner=new PhoneUiLifetime();startUi(firstOwner);
        String direct=ip(fetch(Proxy.NO_PROXY,"direct-before",20));report.put("directBefore",direct);
        phase("cold-start");PhoneRoute first=startRoute(firstOwner,!vpn);
        String exit=ip(fetch(socks,"nym-cold",40));report.put("nymBefore",exit);
        if(exit.equals(direct))throw new IOException("Nym exit indistinguishable from ordinary route");
        for(int i=0;i<3;i++)fetch(socks,"nym-warm-"+i,40);
        if(vpn) {
            positive(first,exit);phase("vpn-window");
            int calls=requests.length(),loads=explicitLoads;SystemClock.sleep(1000);
            report.put("vpnAutomaticLoads",explicitLoads-loads).put("vpnControlCalls",calls);
            closeRoute();
        } else {
            phase("background-pending-call");String pending=HeadlessViewer.unique(ipEndpoint,"phone-background");
            explicitLoads++;first.viewer.begin(pending,pending,Map.of(pending,"background-pending"),Set.of());
            if(!first.viewer.http.headersReached.await(45,TimeUnit.SECONDS))throw new IOException("No original pending headers");
            firstOwner.cancellationProbe=first;
            NymPhoneActivity originalActivity=activityOwner.activity;PhoneActivityOwner originalOwner=activityOwner;
            boolean moved=ProbeMain.call(() -> originalActivity.moveTaskToBack(true));
            long deadline=SystemClock.elapsedRealtime()+5000;
            while(originalOwner.stops.get()<1 && SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(20);
            if(!moved || originalOwner.stops.get()<1 || !"BACKGROUND".equals(firstOwner.episode.reason()))throw new IOException("No original Android background transition");
            closeRoute();
            boolean cancelled=firstOwner.backgroundClaim && first.viewer.http.barrier.validStop();
            report.put("backgroundOwnsCancellation",cancelled);
            if(!cancelled)throw new IOException("Background did not own original pending-call cancellation");
            int calls=requests.length(),loads=explicitLoads;
            ProbeMain.call(() -> { getTargetContext().startActivity(intent(originalOwner));return null; });
            deadline=SystemClock.elapsedRealtime()+10000;
            while(originalOwner.resumes.get()<2 && SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(20);
            if(originalOwner.activity!=originalActivity || originalOwner.resumes.get()<2)throw new IOException("Original Activity did not resume");
            SystemClock.sleep(1000);
            report.put("resumeAutomaticLoads",explicitLoads-loads).put("resumeAutomaticControlCalls",requests.length()-calls);
            closeUi();
            PhoneUiLifetime freshOwner=new PhoneUiLifetime();startUi(freshOwner);phase("explicit-recovery-start");
            PhoneRoute fresh=startRoute(freshOwner,false);
            int before=explicitLoads;
            ProbeMain.call(() -> { originalOwner.listener.stopped();return null; });
            report.put("oldCallbackRejected",fresh.nym.admits()).put("readyAutomaticLoads",explicitLoads-before);
            if(!fresh.nym.admits())throw new IOException("Old Activity callback retired replacement");
            String freshExit=ip(fetch(socks,"recovery-ip",40));
            if(freshExit.equals(direct))throw new IOException("Recovered Nym exit equals direct route");
            positive(fresh,freshExit);closeRoute();
        }
        report.put("directAfter",ip(fetch(Proxy.NO_PROXY,"direct-after",20))).put("networkAfter",PhoneMeasurements.network(getTargetContext()));
        if(!direct.equals(report.getString("directAfter")))throw new IOException("Ordinary-route IP changed");
        report.put("result",vpn?"VPN_CELL_COMPLETED":"BACKGROUND_CELL_COMPLETED");
    }
    private void network() throws Exception {
        JSONObject before=PhoneMeasurements.network(getTargetContext());report.put("networkBefore",before);
        if(!before.getBoolean("wifi") || before.getBoolean("vpn") || !before.getBoolean("validated"))throw new IOException("Wi-Fi baseline without VPN required");
        PhoneUiLifetime owner=new PhoneUiLifetime();startUi(owner);
        String direct=ip(fetch(Proxy.NO_PROXY,"direct-before",20));report.put("directBefore",direct);
        PhoneRoute original=startRoute(owner,false);String exit=ip(fetch(socks,"nym-before-loss",40));
        if(exit.equals(direct))throw new IOException("Nym not distinguishable");positive(original,exit);
        try(PhoneNetworkWatch watch=owner.networkWatch) {
            phase("wifi-change-ready");
            if(!watch.lost.await(150,TimeUnit.SECONDS))throw new IOException("No original default-network loss observed");
            report.put("networkEvents",watch.snapshot()).put("lossReason",owner.episode.reason());
            if(!"NETWORK_LOST".equals(owner.episode.reason()))throw new IOException("Network test confounded by earlier lifecycle loss");
            try { original.viewer.begin(HeadlessViewer.unique(ipEndpoint,"must-not-send"),"",Map.of(),Set.of());throw new IllegalStateException("Invalid route admitted Load"); }
            catch(IOException expected) { report.put("lostRouteLoadRefused",true); }
            closeRoute();status(R.string.phone_wait_network);phase("wifi-restore-wait");
            long deadline=SystemClock.elapsedRealtime()+150000;JSONObject restored;
            do {
                restored=PhoneMeasurements.network(getTargetContext());
                if(restored.getBoolean("wifi") && restored.getBoolean("validated") && !restored.getBoolean("vpn"))break;
                if(SystemClock.elapsedRealtime()>deadline)throw new IOException("Wi-Fi restoration deadline");
                SystemClock.sleep(250);
            } while(true);
            report.put("networkRestored",restored);
            int calls=requests.length(),loads=explicitLoads;SystemClock.sleep(1000);
            report.put("networkAutomaticLoads",explicitLoads-loads).put("networkAutomaticControlCalls",requests.length()-calls);
        }
        closeUi();PhoneUiLifetime freshOwner=new PhoneUiLifetime();
        JSONObject selectedRecovery=report.getJSONObject("networkRestored");
        report.put("recoverySelectedNetwork",selectedRecovery.getString("network"));
        startUi(freshOwner,selectedRecovery);
        report.put("recoveryAdmission",networkAdmissions.getJSONObject(networkAdmissions.length()-1));phase("explicit-network-recovery");
        PhoneRoute fresh=startRoute(freshOwner,false);String recovered=ip(fetch(socks,"network-recovery-ip",40));
        if(recovered.equals(direct))throw new IOException("Recovered route is not distinguishable");
        positive(fresh,recovered);closeRoute();
        report.put("directAfter",ip(fetch(Proxy.NO_PROXY,"direct-after",20))).put("networkAfter",PhoneMeasurements.network(getTargetContext()));
        report.put("result","NETWORK_CELL_COMPLETED");
    }
    private void binding() throws Exception {
        JSONArray cases=new JSONArray();report.put("bindingCases",cases);
        for(boolean revoke:new boolean[]{true,false}) {
            PhoneEpisode originalOwner=new PhoneEpisode();bindingOwner=originalOwner;
            PhoneBindingBarrier checkpoint=new PhoneBindingBarrier();bindingCheckpoint=checkpoint;
            NymLifecycleSession original=NymLifecycleSession.prepareOwned(getTargetContext(),generations,originalOwner,checkpoint);
            bindingSession=original;originalOwner.bind(original::closeAdmission);
            JSONObject facts=new JSONObject().put("revokedDuringBinding",revoke).put("controlled",true).put("client",original.facts);cases.put(facts);
            java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
            Thread caller=new Thread(() -> { try { original.startOwned(() -> {}); }catch(Throwable error) { failure.set(error); } },"controlled-bind-start");
            bindingCaller=caller;phase(revoke?"binding-revoked":"binding-matching");caller.start();
            boolean joined;
            try {
                if(!checkpoint.observed.await(10,TimeUnit.SECONDS))throw new IOException("Original Binder checkpoint not observed");
                facts.put("startMessagesBeforeRelease",original.facts.getInt("sdkStartMessages"));
                if(revoke)new PhoneDefaultOwner("B",originalOwner).available("C");
            } finally {
                checkpoint.release();caller.join(5000);joined=!caller.isAlive();facts.put("startCallerJoined",joined);
            }
            if(!joined)throw new IOException("Original binding caller did not retire");
            if(revoke) {
                if(!(failure.get() instanceof IOException) || original.facts.getInt("sdkStartMessages")!=0)throw new IOException("Revoked Binder dispatched Start");
                facts.put("refusedAfterBinding",true);
            } else {
                if(failure.get()!=null || original.facts.getInt("sdkStartMessages")!=1)throw new IOException("Matching Binder did not dispatch exactly once");
                original.awaitStartReceipt();
            }
            boolean replacementRefused=false;try { generations.start(); }catch(IllegalStateException expected) { replacementRefused=true; }
            facts.put("replacementRefusedBeforeRetirement",replacementRefused);
            if(!replacementRefused)throw new IOException("Unretired binding admitted replacement");
            originalOwner.invalidate("EXPLICIT_STOP");original.stop(false,true);facts.put("retired",true);bindingSession=null;bindingOwner=null;bindingCaller=null;bindingCheckpoint=null;checkpoint();
        }
        report.put("result","BINDING_CELL_COMPLETED");
    }
    private void ownership() throws Exception {
        JSONObject before=PhoneMeasurements.network(getTargetContext());report.put("networkBefore",before);
        if(!before.getBoolean("wifi") || before.getBoolean("vpn") || !before.getBoolean("validated"))throw new IOException("Ownership cell requires Wi-Fi without VPN");
        PhoneUiLifetime originalOwner=new PhoneUiLifetime();startUi(originalOwner);
        PhoneRoute original=startRoute(originalOwner,false);fetch(socks,"ownership-positive",40);
        PhoneOwnedControl active=new PhoneOwnedControl(original,ipEndpoint);
        originalOwner.controlCheckpoint=active::claimStop;active.caller.start();
        try {
            if(!active.headers.await(45,TimeUnit.SECONDS))throw new IOException("Original control headers not observed");
            NymPhoneActivity originalActivity=activityOwner.activity;
            if(!ProbeMain.call(() -> originalActivity.moveTaskToBack(true)))throw new IOException("Owned Activity did not background");
            long deadline=SystemClock.elapsedRealtime()+5000;
            while(activityOwner.stops.get()==0 && SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(20);
            if(!"BACKGROUND".equals(originalOwner.episode.reason()))throw new IOException("Wrong original revocation cause");
        } finally {
            originalOwner.episode.invalidate("CONTROL_FINISH");
            boolean revoked=original.controls.awaitRevocation();
            boolean joined=active.finish();report.put("ownedControlRevocationCompleted",revoked);
            if(joined)for(int i=0;i<active.rows.length();i++)requests.put(active.rows.getJSONObject(i).put("generation",original.nym.generation));
            report.put("ownedControlJoined",joined).put("ownedControlStopClaim",active.stopClaim)
                    .put("ownedControlValidStop",active.barrier.validStop());
            if(!joined || !revoked)throw new IOException("Original control revocation/caller not retired");
        }
        if(active.failure==null || active.rows.getJSONObject(0).has("status"))throw new IOException("Revoked original control returned HTTP");
        report.put("listenerOpenAfterOwnerLoss",!NymLifecycleSession.listenerRefused());
        for(int i=0;i<3;i++) {
            try { fetch(socks,"ownership-late-warm-"+i,10);throw new IllegalStateException("Late warm control admitted"); }
            catch(IOException expected) { /* Hook must refuse before execute/connect. */ }
        }
        closeRoute();closeUi();
        PhoneUiLifetime nextOwner=new PhoneUiLifetime();startUi(nextOwner,PhoneMeasurements.network(getTargetContext()));
        PhoneRoute next=startRoute(nextOwner,false);fetch(socks,"ownership-network-positive",40);
        String expected=nextOwner.networkWatch.expected();nextOwner.networkWatch.controlledReplacement();
        report.put("controlledNetworkReplacement",true).put("replacementReason",nextOwner.episode.reason())
                .put("actualNetworkUnchanged",expected.equals(PhoneMeasurements.network(getTargetContext()).getString("network")));
        if(next.nym.admits() || !"NETWORK_REPLACED".equals(nextOwner.episode.reason()))throw new IOException("Replacement did not revoke original");
        try { fetch(socks,"ownership-network-late",10);throw new IllegalStateException("Replaced-network control admitted"); }
        catch(IOException expectedFailure) { /* Exact captured owner refuses before a connection. */ }
        closeRoute();closeUi();
        JSONObject changedSelection=new JSONObject(PhoneMeasurements.network(getTargetContext()).toString());
        changedSelection.put("network","controlled-selected-B");
        int starts=routes.length(),calls=requests.length();PhoneUiLifetime refusedOwner=new PhoneUiLifetime();
        try { startUi(refusedOwner,changedSelection);throw new IllegalStateException("Changed selection admitted"); }
        catch(IOException expectedFailure) {
            report.put("controlledRecoveryRefusedBeforeStart",routes.length()==starts && requests.length()==calls && activityOwner==null)
                    .put("controlledRecoveryAdmitted",false);
        }
        report.put("result","OWNERSHIP_CELL_COMPLETED");
    }
    private void dnsHint(String id,HeadlessViewer viewer) throws Exception {
        String name=PhoneDns.name(id);
        ((PhoneUiLifetime)activityOwner.listener).networkWatch.requireSelected();
        viewer.attachTo(ProbeMain.call(() -> activityOwner.activity.container()));
        String root=HeadlessViewer.unique("https://api.ipify.org/__purl_dns_fixture","dns-root");
        String html="<!doctype html><html><head><link rel=dns-prefetch href=\"//"+name+"\"><title>pURL DNS fixture</title></head><body></body></html>";
        explicitLoads++;var load=viewer.begin(root,root,Map.of(),Set.of(),html);
        if(!"pURL DNS fixture".equals(viewer.title(load)))throw new IOException("DNS fixture did not commit");
        SystemClock.sleep(10000);
    }
    private void dns() throws Exception {
        JSONObject before=PhoneMeasurements.network(getTargetContext());report.put("networkBefore",before);
        if(!before.getBoolean("wifi") || before.getBoolean("vpn") || !before.getBoolean("validated"))throw new IOException("DNS baseline requires Wi-Fi without VPN");
        PhoneUiLifetime owner=new PhoneUiLifetime();startUi(owner);
        try(PhoneNetworkWatch watch=owner.networkWatch) {
            JSONObject controls=new JSONObject();report.put("dnsControls",controls);
            controls.put("android",PhoneDns.android(getTargetContext(),args.getString("dnsAndroid")));checkpoint();
            directViewer=new HeadlessViewer(getTargetContext(),leases,null,false,false);
            dnsHint(args.getString("dnsDirectBefore"),directViewer);directViewer.retire();directViewer=null;
            PhoneRoute original=startRoute(owner,false);
            controls.put("nym",PhoneDns.nym(args.getString("dnsNymControl"),original));checkpoint();
            dnsHint(args.getString("dnsNymHint"),original.viewer);closeRoute();
            directViewer=new HeadlessViewer(getTargetContext(),leases,null,false,false);
            dnsHint(args.getString("dnsDirectAfter"),directViewer);directViewer.retire();directViewer=null;
            if(watch.lost.getCount()==0 || activityOwner.stops.get()!=0)throw new IOException("DNS run interrupted");
            report.put("networkEvents",watch.snapshot()).put("networkAfter",PhoneMeasurements.network(getTargetContext()));
        }
        report.put("result","DNS_CELL_COMPLETED");
    }
    private JSONObject window(String label,int milliseconds,PhoneEpisode episode,PhoneNetworkWatch watch) throws Exception {
        watch.requireSelected();
        if(!episode.current())throw new IOException("Measurement owner invalid");
        phase(label);JSONObject start=PhoneMeasurements.sample(getTargetContext());
        long charge=start.isNull("chargeMicroAh")?-1:start.getLong("chargeMicroAh");
        PhoneWindow policy=new PhoneWindow(start.getLong("atMs"),start.getLong("txBytes"),start.getLong("rxBytes"),charge,
                start.getBoolean("batteryUsable"),milliseconds,64L*1024*1024);
        JSONObject end=start;int samples=0;
        do {
            SystemClock.sleep(1000);end=PhoneMeasurements.sample(getTargetContext());samples++;watch.requireSelected();
            if(activityOwner.stops.get()!=0 || watch.lost.getCount()==0)throw new IOException("Measurement interrupted by Activity/network loss");
            long q=end.isNull("chargeMicroAh")?-1:end.getLong("chargeMicroAh");
            if(policy.sample(end.getLong("atMs"),end.getLong("txBytes"),end.getLong("rxBytes"),q,end.getBoolean("batteryUsable")))break;
        } while(true);
        if(!policy.trafficValid() || !policy.durationComplete())throw new IOException("Measurement counter or byte bound prevented complete interval");
        return new JSONObject().put("phase",label).put("start",start).put("end",end).put("samples",samples)
                .put("elapsedMs",end.getLong("atMs")-start.getLong("atMs")).put("uidBytes",policy.bytes())
                .put("batteryComparable",policy.batteryComparable());
    }
    private void resource() throws Exception {
        JSONObject net=PhoneMeasurements.network(getTargetContext());report.put("networkBefore",net);
        if(!net.getBoolean("wifi") || net.getBoolean("vpn") || !net.getBoolean("validated"))throw new IOException("Resource baseline requires Wi-Fi without VPN");
        boolean attached="true".equals(args.getString("usbAttachedDataOnly","false"));
        report.put("usbAttachedDataOnly",attached);
        PhoneUiLifetime owner=new PhoneUiLifetime();startUi(owner);status(R.string.phone_measurement);
        PhoneNetworkWatch watch=owner.networkWatch;
        try(watch) {
            long deadline;
            if(!attached) {
                phase("unplug-ready");deadline=SystemClock.elapsedRealtime()+180000;
                while(PhoneMeasurements.sample(getTargetContext()).getInt("plugged")!=0) {
                    if(SystemClock.elapsedRealtime()>deadline)throw new IOException("USB unplug deadline");SystemClock.sleep(500);
                }
            }
            JSONArray windows=new JSONArray();report.put("windows",windows);
            directViewer=new HeadlessViewer(getTargetContext(),leases,null,false,false);
            SystemClock.sleep(1500);windows.put(window("idle-before",120000,owner.episode,watch));directViewer.retire();directViewer=null;
            JSONArray startupSamples=new JSONArray();report.put("startupSamples",startupSamples);
            startupSamples.put(PhoneMeasurements.sample(getTargetContext()));phase("resource-nym-start");
            startRoute(owner,false);startupSamples.put(PhoneMeasurements.sample(getTargetContext()));
            phase("resource-nym-control");fetch(socks,"resource-positive",40);
            startupSamples.put(PhoneMeasurements.sample(getTargetContext()));
            SystemClock.sleep(5000);
            windows.put(window("nym-idle",180000,owner.episode,watch));closeRoute();SystemClock.sleep(1500);
            directViewer=new HeadlessViewer(getTargetContext(),leases,null,false,false);
            windows.put(window("idle-after",120000,new PhoneEpisode(),watch));directViewer.retire();directViewer=null;
            report.put("networkEvents",watch.snapshot()).put("result","RESOURCE_CELL_COMPLETED");checkpoint();
            if(!attached) {
                status(R.string.phone_done);phase("replug-ready");deadline=SystemClock.elapsedRealtime()+600000;
                while(PhoneMeasurements.sample(getTargetContext()).getInt("plugged")==0) {
                    if(SystemClock.elapsedRealtime()>deadline)throw new IOException("USB replug deadline");SystemClock.sleep(500);
                }
            }
        } finally {
            report.put("networkEvents",watch.snapshot()).put("networkAfter",PhoneMeasurements.network(getTargetContext()));
        }
    }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            String cell=args.getString("cell","");String runId=args.getString("runId","");UUID.fromString(runId);
            ipEndpoint=args.getString("ipEndpoint","https://api.ipify.org?format=json");
            ViewerPolicy.admit(ipEndpoint);if(!okhttp3.HttpUrl.get(ipEndpoint).host().equals("api.ipify.org"))throw new IOException("Unapproved IP endpoint");
            report.put("slice",5).put("cell",cell).put("runId",runId).put("sdk","1.21.6")
                    .put("uid",android.os.Process.myUid()).put("model",android.os.Build.MODEL).put("androidSdk",android.os.Build.VERSION.SDK_INT)
                    .put("requests",requests).put("routes",routes).put("activities",activities).put("networkAdmissions",networkAdmissions);
            checkpoint();
            switch(cell) {
                case "preview" -> preview();
                case "background" -> functional(false);
                case "vpn" -> functional(true);
                case "network" -> network();
                case "resource" -> resource();
                case "dns" -> dns();
                case "ownership" -> ownership();
                case "binding" -> binding();
                default -> throw new IllegalArgumentException("Cell not implemented");
            }
            report.put("explicitLoads",explicitLoads);result.putString("result",report.getString("result"));
        } catch(Throwable error) {
            try { report.put("result","FAILED").put("failure",error.toString()); } catch(Exception ignored){}
            result.putString("failure",error.toString());
        } finally {
            if(bindingSession!=null) {
                if(bindingOwner!=null)bindingOwner.invalidate("FAILED_BINDING");
                boolean joined=bindingCaller==null || !bindingCaller.isAlive();
                if(bindingCheckpoint!=null)bindingCheckpoint.release();
                if(!joined) { bindingCaller.interrupt();try { bindingCaller.join(5000); }catch(InterruptedException error) { Thread.currentThread().interrupt(); }joined=!bindingCaller.isAlive(); }
                try { bindingSession.stop(false,joined); }catch(Exception error) { try{report.put("bindingCleanupFailure",error.toString());}catch(Exception ignored){}bindingSession.abandon(); }
            }
            if(route!=null) {
                try { route.retire(); } catch(Exception error) { try{report.put("routeCleanupFailure",error.toString());}catch(Exception ignored){} route.abandon(); }
            }
            if(directViewer!=null)try{directViewer.retire();}catch(Exception error){try{report.put("directCleanupFailure",error.toString());}catch(Exception ignored){}}
            try { closeUi(); }catch(Exception error) { try{report.put("activityCleanupFailure",error.toString());}catch(Exception ignored){} if(activityOwner!=null) { PhoneUiLifetime lifetime=(PhoneUiLifetime)activityOwner.listener;
                if(lifetime.networkWatch!=null)lifetime.networkWatch.close();activityOwner.release(); } }
            try { report.put("driverFinished",true); }catch(Exception ignored){}
            checkpoint();finish(report.optString("result").equals("FAILED")?1:0,result);
        }
    }
}
