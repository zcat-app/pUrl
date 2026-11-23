import importlib.util
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location("slice4", Path(__file__).with_name("run-slice4.py"))
slice4 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(slice4)

DENIED = ["127.0.0.1:443", "10.0.0.1:443", "169.254.169.254:443", "localhost:443", "[::1]:443", "a.onion:443", "a.i2p:443", "example.invalid:443", "zecsite.org:80"]
DIRECT, EXIT = "192.0.2.1", "198.51.100.1"


def reports():
    def http(phase, url, status=200, **extra):
        row = dict(phase=phase, url=url, generation=1, proxy="SOCKS", dnsLookups=[], connects=["fixture/<unresolved>:443 via SOCKS"])
        if status is not None:
            row["status"] = status
        row.update(extra)
        return row
    def tunnel(authority):
        return dict(authority=authority, upstreamAttempted=True, socksConnected=True,
                    sentBytes=100, receivedBytes=200, refused=False)
    names = ["composite", "native-redirect", "intercepted-stop", "native-stop", "canary-direct-before", "unavailable-proxy-control", "direct-after-clear"]
    viewers = [dict(scenario=name, token=i+1, route="NYM" if i<4 else "DIRECT", generation=1 if i<4 else 0,
                    headless=True, scriptsOff=True, proxyApplied=True, destroyed=True, callsRetired=True,
                    brokerRetired=True, proxyCleared=True, http=[], native=[]) for i,name in enumerate(names)]
    viewers[0].update(renderedExitMatches=2, http=[
        http("intercepted-ip", "https://api.ipify.org?format=json", body=json.dumps(dict(ip=EXIT))),
        http("website-redirect", "https://zecsite.org/default/en", 308, next="https://zecsite.org/default/en/"),
        http("website-redirect", "https://zecsite.org/default/en/", body="<title>Z</title>")],
        native=[tunnel("api.ipify.org:443")]+[dict(authority=a,refused=True,upstreamAttempted=False,socksConnected=False) for a in DENIED])
    viewers[1].update(titleMatches=True,native=[tunnel("zecsite.org:443")])
    viewers[2].update(stopOwnedCancellation=True,barrierExpired=False,http=[http(
        "intercepted-stop", "https://api.ipify.org?format=json",None,failureType="java.io.IOException")])
    native_stopped=tunnel("api.ipify.org:443")
    native_stopped.update(connectionId=1,tlsCheckpoint=True,closedByStop=True,independentClose=False)
    viewers[3].update(stopOwnedCancellation=True,barrierExpired=False,tlsFirstByte=22,stoppedConnectionId=1,native=[native_stopped])
    for v in viewers[4:]:
        v["expectedNetworkErrors"]=["network:-11"]
    viewers[5]["faultUnavailableProxy"]=True
    viewers[6]["renderedDirectMatches"]=1
    client = dict(generation=1, forcedRetirementAfterDisconnectDeadline=False)
    for key in ["binderDead", "listenerRefused", "callerJoined", "sdkDisconnectObserved", "stopAdmissionClosed", "replacementRefusedBeforeRetirement"]:
        client[key]=True
    owner = dict(result="VIEWER_SEQUENCE_COMPLETED",slice=4,runId="fixture",sdk="1.21.6",proxySupported=True,
        uid=10101,windowStartedMs=1000,directBefore=DIRECT,directAfter=DIRECT,nymObservedIp=EXIT,
        ownerAfterWindowIp=EXIT,client=client,viewers=viewers,conflictingDirectRefused=True,realRedirectHops=1,
        redirectFinalUrl="https://zecsite.org/default/en/",canaryBeforeFault=1,canaryAfterFault=1,
        canaryAfterClear=1,canaryAfterPositive=2,deniedConnects=DENIED,controlledRedirectRefusals=list(range(6)),
        listenerRefusedAfterStop=True,requests=[dict(phase="unavailable",proxy="SOCKS",failureType="java.net.SocketException")])
    peer = dict(result="PEER_SEQUENCE_COMPLETED",runId="fixture",uid=10102,startedMs=2000,completedMs=3000,
        directBefore=DIRECT,directAfter=DIRECT,proxiedIp=EXIT,requests=[
            dict(phase=p,proxy=route,status=200) for p,route in [("peer-direct-before","DIRECT"),("peer-proxied","SOCKS"),("peer-direct-after","DIRECT")]])
    return owner,peer


class ViewerClassificationTest(unittest.TestCase):
    def test_complete_observation(self):
        self.assertEqual(slice4.classify(*reports(),"fixture"),"VIEWER_GATES_PASSED")

    def test_missing_any_original_viewer_retirement_witness_fails(self):
        for index in range(7):
            for key in ["destroyed","callsRetired","brokerRetired","proxyCleared"]:
                owner,peer=reports()
                owner["viewers"][index][key]=False
                with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_native_body_cannot_be_inferred_from_only_intercepted_frame(self):
        owner,peer=reports();owner["viewers"][0]["renderedExitMatches"]=1
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_different_generation_refuses_delivery(self):
        owner,peer=reports();owner["viewers"][0]["http"][0]["generation"]=2
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_intercepted_direct_fallback_refuses_completion(self):
        owner,peer=reports();owner["viewers"][2]["http"][0]["proxy"]="DIRECT"
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_native_destination_escape_is_not_a_nym_success(self):
        owner,peer=reports();owner["viewers"][0]["native"][0]["authority"]="127.0.0.1:443"
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_bad_redirect_cannot_skip_reclassification(self):
        owner,peer=reports();owner["viewers"][0]["http"][-1]["url"]="http://127.0.0.1/"
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_expired_either_barrier_does_not_certify_stop(self):
        for index in (2,3):
            owner,peer=reports();owner["viewers"][index]["barrierExpired"]=True
            with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_canary_direct_and_late_fallback_are_detected(self):
        for key in ["canaryAfterFault","canaryAfterClear"]:
            owner,peer=reports();owner[key]=2
            with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_missing_canary_positive_control_is_inconclusive(self):
        owner,peer=reports();owner["canaryBeforeFault"]=0
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_direct_renderer_cannot_inherit_nym_route(self):
        owner,peer=reports();owner["viewers"][-1]["renderedDirectMatches"]=0
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_peer_outside_proxy_window_or_same_uid_is_rejected(self):
        for key,value in [("uid",10101),("completedMs",121000),("directAfter",EXIT)]:
            owner,peer=reports();peer[key]=value
            with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_denied_connect_cannot_reach_upstream(self):
        owner,peer=reports();owner["viewers"][0]["native"][-1]["upstreamAttempted"]=True
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_http_status_after_sdk_stop_does_not_prove_refusal(self):
        owner,peer=reports();owner["requests"][0]["status"]=503
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_forced_sdk_stop_cannot_certify_normal_disconnect(self):
        owner,peer=reports();owner["client"]["forcedRetirementAfterDisconnectDeadline"]=True
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_actual_direct_connection_cannot_hide_behind_configured_socks_label(self):
        owner,peer=reports();owner["viewers"][2]["http"][0]["connects"]=["example.invalid:443 via DIRECT"]
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_http_denial_is_not_native_proxy_connection_failure(self):
        owner,peer=reports();owner["viewers"][5]["expectedNetworkErrors"]=["HTTP:403"]
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_independent_close_cannot_certify_original_tls_stop(self):
        owner,peer=reports();owner["viewers"][3]["native"][0]["independentClose"]=True
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_stop_cannot_borrow_bytes_and_authority_from_another_tunnel(self):
        owner,peer=reports()
        view=owner["viewers"][3]
        first=view["native"][0]
        second=dict(first,connectionId=2,authority="zecsite.org:443")
        first.update(tlsCheckpoint=False,closedByStop=False,independentClose=True)
        view["native"].append(second);view["stoppedConnectionId"]=2
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_missing_connection_ids_cannot_compare_as_the_same_original(self):
        owner,peer=reports()
        owner["viewers"][3].pop("stoppedConnectionId")
        owner["viewers"][3]["native"][0].pop("connectionId")
        with self.assertRaises(RuntimeError):slice4.classify(owner,peer,"fixture")

    def test_peer_connection_refusal_preserves_ordinary_routing_result(self):
        owner,peer=reports();peer.pop("proxiedIp")
        peer["requests"][1].pop("status");peer["requests"][1]["failureType"]="java.net.ConnectException"
        self.assertEqual(slice4.classify(owner,peer,"fixture"),"VIEWER_GATES_PASSED")
        self.assertEqual(slice4.peer_observation(owner,peer),"CROSS_APP_CONNECTION_FAILED")

    def test_peer_timeout_remains_inconclusive_without_erasing_direct_controls(self):
        owner,peer=reports();peer.pop("proxiedIp")
        peer["requests"][1].pop("status");peer["requests"][1]["failureType"]="java.net.SocketTimeoutException"
        self.assertEqual(slice4.classify(owner,peer,"fixture"),"VIEWER_GATES_PASSED")
        self.assertEqual(slice4.peer_observation(owner,peer),"CROSS_APP_INCONCLUSIVE_TIMEOUT")

    def install_failure(self,error,state):
        with tempfile.TemporaryDirectory(prefix="p061-viewer-install-") as directory:
            root=Path(directory)
            for module,name in [("android","nymPrototype"),("peer","nymPeer")]:
                apk=root/module/f"build/outputs/apk/debug/{name}-debug.apk"
                apk.parent.mkdir(parents=True)
                with zipfile.ZipFile(apk,"w") as archive:
                    if module=="android":archive.writestr("lib/arm64-v8a/libpurl_nym_probe.so",b"fixture")
            argv=["run-slice4.py","--adb","fixture-adb","--serial","fixture","--endpoint","https://zecsite.org",
                  "--ip-endpoint","https://api.ipify.org?format=json","--output",str(root/"run")]
            with patch.object(slice4,"ROOT",root),patch.object(sys,"argv",argv), \
                    patch.object(slice4.phone,"probe_installed",return_value=False), \
                    patch.object(slice4.subprocess,"run",side_effect=[subprocess.CompletedProcess([],0),error]) as installs, \
                    patch.object(slice4,"cleanup_both",return_value=[]) as cleanup:
                with self.assertRaises(type(error)):slice4.main()
            self.assertEqual(cleanup.call_args.args[2],[slice4.OWNER])
            for call in installs.call_args_list:
                self.assertIn("-R",call.args[0]);self.assertNotIn("-r",call.args[0])
            self.assertEqual(json.loads((root/"run"/slice4.PEER/"host.json").read_text())["installState"],state)

    def test_collision_preserves_unowned_peer(self):
        self.install_failure(subprocess.CalledProcessError(1,"install",stderr=b"Failure [INSTALL_FAILED_ALREADY_EXISTS]"),"rejected")

    def test_timeout_preserves_unconfirmed_peer(self):
        self.install_failure(subprocess.TimeoutExpired("install",90),"indeterminate")


if __name__ == "__main__":unittest.main()
