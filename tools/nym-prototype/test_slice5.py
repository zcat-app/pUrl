import importlib.util
import json
import copy
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

spec=importlib.util.spec_from_file_location('slice5',Path(__file__).with_name('run-slice5.py'))
slice5=importlib.util.module_from_spec(spec);spec.loader.exec_module(slice5)

class Slice5HostTest(unittest.TestCase):
    def test_malformed_preview_is_not_accepted(self):
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(RuntimeError):slice5.extract_previews({'result':'FAILED'},Path(directory))
    def install_failure(self,error,expected):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory);apk=root/'android/build/outputs/apk/debug/nymPrototype-debug.apk';apk.parent.mkdir(parents=True)
            with zipfile.ZipFile(apk,'w') as z:z.writestr('lib/arm64-v8a/libpurl_nym_probe.so',b'fixture')
            argv=['run-slice5.py','--adb','fixture-adb','--serial','fixture','--cell','preview','--output',str(root/'run')]
            with patch.object(slice5,'ROOT',root),patch.object(sys,'argv',argv), \
                 patch.object(slice5.phone,'probe_installed',return_value=False), \
                 patch.object(slice5.subprocess,'run',side_effect=error) as install, \
                 patch.object(slice5.phone,'cleanup_probe') as cleanup:
                with self.assertRaises(type(error)):slice5.main()
            cleanup.assert_not_called();self.assertIn('-R',install.call_args.args[0]);self.assertNotIn('-r',install.call_args.args[0])
            self.assertEqual(json.loads((root/'run/host.json').read_text())['installState'],expected)
    def test_collision_is_preserved(self):
        self.install_failure(subprocess.CalledProcessError(1,'install',stderr=b'Failure [INSTALL_FAILED_ALREADY_EXISTS]'),'rejected')
    def test_uncertain_install_is_preserved(self):
        self.install_failure(subprocess.TimeoutExpired('install',90),'indeterminate')


class DnsAssessmentTest(unittest.TestCase):
    def observations(self,android=('a',),nym=('n',),hint=(),before=('a',),after=('a',)):
        return {k:{'after':{'status':200 if ips else 404,'records':[{'ip':ip} for ip in ips]}} for k,ips in zip(slice5.DNS_KEYS,(android,before,nym,hint,after))}
    def test_missing_controls_are_inconclusive(self):
        self.assertEqual(slice5.dns_assessment(self.observations(android=())), 'INCONCLUSIVE_CONTROLS')
    def test_overlap_is_not_nym_attribution(self):
        self.assertEqual(slice5.dns_assessment(self.observations(nym=('a',),hint=('a',))), 'INCONCLUSIVE_RESOLVER_OVERLAP')
    def test_system_hint_observed_with_nym(self):
        self.assertEqual(slice5.dns_assessment(self.observations(hint=('a',))), 'SYSTEM_RESOLVER_OBSERVED_WITH_NYM')
    def test_silence_requires_both_hint_controls(self):
        self.assertEqual(slice5.dns_assessment(self.observations(before=())), 'INCONCLUSIVE_HINT_CALIBRATION')
        self.assertEqual(slice5.dns_assessment(self.observations()), 'NO_NYM_HINT_OBSERVED_IN_CALIBRATED_WINDOW')
    def test_unknown_resolver_not_assigned(self):
        self.assertEqual(slice5.dns_assessment(self.observations(hint=('other',))), 'INCONCLUSIVE_UNATTRIBUTED_RESOLVER')
    def test_bad_token_never_fetches(self):
        with patch.object(slice5.urllib.request,'urlopen') as fetch:
            with self.assertRaises(ValueError):slice5.observe_dns('../other')
            fetch.assert_not_called()

class ReceiptTest(unittest.TestCase):
    def test_missing_original_retirement_is_rejected(self):
        row={'slice':5,'cell':'dns','runId':'id','result':'DNS_CELL_COMPLETED','routes':[{'retired':True,'client':{'binderDead':True}}]}
        with self.assertRaisesRegex(RuntimeError,'retirement'):slice5.validate(row,'dns','id')
    def test_changed_vpn_is_not_coexistence(self):
        row={'slice':5,'cell':'vpn','runId':'id','result':'VPN_CELL_COMPLETED','networkBefore':{'vpn':True},'networkAfter':{'vpn':False}}
        with self.assertRaisesRegex(RuntimeError,'VPN'):slice5.validate(row,'vpn','id')

class AdditionalReceiptTest(unittest.TestCase):
    def row(self,cell='dns'):
        return {'slice':5,'cell':cell,'runId':'id','result':{'dns':'DNS_CELL_COMPLETED','background':'BACKGROUND_CELL_COMPLETED','vpn':'VPN_CELL_COMPLETED'}[cell],
                'routes':[{'retired':True,'client':{k:True for k in ('binderDead','listenerRefused','callerJoined','sdkDisconnectObserved')},
                           'viewer':{k:True for k in ('callsRetired','brokerRetired','destroyed','proxyCleared')}}]}
    def test_missing_clear_cannot_count_as_retired(self):
        row=self.row();row['routes'][0]['viewer']['proxyCleared']=False
        with self.assertRaisesRegex(RuntimeError,'renderer'):slice5.validate(row,'dns','id')
    def test_cleanup_failure_rejects_completed_result(self):
        row=self.row();row['activityCleanupFailure']='deadline'
        with self.assertRaisesRegex(RuntimeError,'cleanup'):slice5.validate(row,'dns','id')
    def test_replayed_load_is_not_background_success(self):
        row=self.row('background');row.update(backgroundOwnsCancellation=True,oldCallbackRejected=True,
                resumeAutomaticLoads=1,resumeAutomaticControlCalls=0,readyAutomaticLoads=0)
        with self.assertRaisesRegex(RuntimeError,'Background'):slice5.validate(row,'background','id')
    def test_lifecycle_overflow_cannot_certify_observations(self):
        row=self.row();row['activities']=[{'failure':'Lifecycle event bound'}]
        with self.assertRaisesRegex(RuntimeError,'Activity'):slice5.validate(row,'dns','id')
    def test_wrong_identity_is_rejected(self):
        with self.assertRaisesRegex(RuntimeError,'Wrong'):slice5.validate(self.row(),'dns','other')
    def test_healthy_vpn_endpoints_and_original_retirement(self):
        row=self.row('vpn');row.update(networkBefore={'vpn':True},networkAfter={'vpn':True},driverFinished=True)
        slice5.validate(row,'vpn','id')

class ResourceReceiptTest(unittest.TestCase):
    def valid_resource(self):
        row=AdditionalReceiptTest().row();row.update(cell='resource',result='RESOURCE_CELL_COMPLETED',uid=5,
                driverFinished=True,requests=[{'phase':'resource-positive','status':200,'dnsLookups':[],
                'body':'{"ip":"198.51.100.8"}'}],windows=[])
        for name,duration in zip(('idle-before','nym-idle','idle-after'),(120000,180000,120000)):
            row['windows'].append({'phase':name,'elapsedMs':duration,'uidBytes':0,
                'start':{'atMs':0,'txBytes':1,'rxBytes':1,'uid':5},'end':{'atMs':duration,'txBytes':1,'rxBytes':1,'uid':5}})
        return row
    def test_complete_resource_and_normal_stop_are_accepted(self):
        slice5.validate(self.valid_resource(),'resource','id')
    def test_premature_sdk_death_is_not_full_idle_measurement(self):
        row=self.valid_resource();row['routes'][0]['client']['sdkDisconnectObserved']=False
        with self.assertRaisesRegex(RuntimeError,'SDK liveness'):slice5.validate(row,'resource','id')

    def test_completed_label_without_windows_is_not_measurement(self):
        row={'slice':5,'cell':'resource','runId':'id','result':'RESOURCE_CELL_COMPLETED'}
        with self.assertRaisesRegex(RuntimeError,'resource windows'):slice5.validate(row,'resource','id')
    def test_http200_error_page_is_not_numeric_ip_control(self):
        row=AdditionalReceiptTest().row();row.update(cell='resource',result='RESOURCE_CELL_COMPLETED',uid=5,
                driverFinished=True,requests=[{'phase':'resource-positive','status':200,'dnsLookups':[],'body':'error page'}],windows=[])
        for name,duration in zip(('idle-before','nym-idle','idle-after'),(120000,180000,120000)):
            row['windows'].append({'phase':name,'elapsedMs':duration,'uidBytes':0,
                'start':{'atMs':0,'txBytes':1,'rxBytes':1,'uid':5},'end':{'atMs':duration,'txBytes':1,'rxBytes':1,'uid':5}})
        with self.assertRaisesRegex(RuntimeError,'numeric IP'):slice5.validate(row,'resource','id')
    def test_counter_regression_is_not_zero_cost(self):
        row={'slice':5,'cell':'resource','runId':'id','uid':5,'result':'RESOURCE_CELL_COMPLETED','windows':[]}
        for name,duration in zip(('idle-before','nym-idle','idle-after'),(120000,180000,120000)):
            row['windows'].append({'phase':name,'elapsedMs':duration,'uidBytes':-1,
                'start':{'atMs':0,'txBytes':1,'rxBytes':1,'uid':5},'end':{'atMs':duration,'txBytes':0,'rxBytes':1,'uid':5}})
        with self.assertRaisesRegex(RuntimeError,'counter interval'):slice5.validate(row,'resource','id')

class DataOnlyModeTest(unittest.TestCase):
    def test_mode_cannot_extend_other_cells(self):
        with patch.object(sys,'argv',['run-slice5.py','--adb','fixture','--serial','fixture',
                                      '--cell','dns','--output','fixture','--usb-attached-data-only']), \
             patch.object(slice5.phone,'probe_installed') as phone_access:
            with self.assertRaises(SystemExit):slice5.main()
            phone_access.assert_not_called()

class NetworkEpochReceiptTest(unittest.TestCase):
    def test_new_default_without_lost_is_not_stable_interval(self):
        events=[{'event':'available','network':'A'},{'event':'available','network':'B'}]
        with self.assertRaisesRegex(RuntimeError,'replaced'):slice5.check_network_scope('A',events)
        with self.assertRaisesRegex(RuntimeError,'replaced'):slice5.check_network_scope('A',events,True)
    def test_recorded_disconnect_then_restoration_is_distinct(self):
        events=[{'event':'available','network':'A'},{'event':'original-lost','network':'A'},
                {'event':'default-replaced','network':'B'}]
        slice5.check_network_scope('A',events,True)
        with self.assertRaisesRegex(RuntimeError,'lost'):slice5.check_network_scope('A',events)
    def test_endpoint_change_without_callback_is_rejected(self):
        with self.assertRaisesRegex(RuntimeError,'endpoints'):
            slice5.check_network_receipt({'networkBefore':{'network':'A'},'networkAfter':{'network':'B'}},'resource')
    def test_loss_of_wrong_network_is_not_original_loss(self):
        with self.assertRaisesRegex(RuntimeError,'original Network'):
            slice5.check_network_scope('A',[{'event':'original-lost','network':'B'}],True)
    def test_saved_resource_counterexample_is_rejected_without_modifying_evidence(self):
        row=ResourceReceiptTest().valid_resource();row.update(networkBefore={'network':'A'},
                networkEvents=[{'event':'available','network':'A'},{'event':'available','network':'B'}])
        with self.assertRaisesRegex(RuntimeError,'replaced'):slice5.validate(row,'resource','id')

class OwnershipReceiptTest(unittest.TestCase):
    def row(self):
        row=AdditionalReceiptTest().row();row.update(cell='ownership',result='OWNERSHIP_CELL_COMPLETED',driverFinished=True,
            ownedControlJoined=True,ownedControlRevocationCompleted=True,ownedControlStopClaim=True,ownedControlValidStop=True,listenerOpenAfterOwnerLoss=True,
            controlledNetworkReplacement=True,actualNetworkUnchanged=True,controlledRecoveryRefusedBeforeStart=True,replacementReason='NETWORK_REPLACED')
        row['routes'].append(copy.deepcopy(row['routes'][0]))
        for index,pool in enumerate(((2,3,1),(1,1,0))):
            row['routes'][index]['client']['generation']=index+1
            row['routes'][index]['controls']=dict(zip(('registered','refused','cancelled'),pool),retired=True,active=0,producers=0)
        row['requests']=[{'phase':'ownership-late-warm-'+str(i),'generation':1,'registrationRefused':True,
                         'proxy':'SOCKS','connects':[],'dnsLookups':[]} for i in range(3)]
        row['requests'].append(dict(row['requests'][0],phase='ownership-network-late',generation=2))
        row['requests'].append({'phase':'ownership-active','generation':1,'proxy':'SOCKS',
                               'failureType':'java.io.IOException','connects':['owned SOCKS connection']})
        return row
    def test_exact_original_control_orderings_accepted(self):
        slice5.validate(self.row(),'ownership','id')
    def test_connected_late_call_is_rejected(self):
        row=self.row();row['requests'][0]['connects']=['unexpected']
        with self.assertRaisesRegex(RuntimeError,'Late control connected'):slice5.validate(row,'ownership','id')
    def test_wrong_generation_is_rejected(self):
        row=self.row();row['requests'][0]['generation']=2
        with self.assertRaisesRegex(RuntimeError,'original generation'):slice5.validate(row,'ownership','id')
    def test_boolean_generation_is_rejected(self):
        row=self.row();row['requests'][0]['generation']=True
        with self.assertRaisesRegex(RuntimeError,'original generation'):slice5.validate(row,'ownership','id')
    def test_natural_failure_without_owned_cancel_does_not_pass(self):
        row=self.row();row['routes'][0]['controls']['cancelled']=0
        with self.assertRaisesRegex(RuntimeError,'counts'):slice5.validate(row,'ownership','id')

class RecoverySelectionReceiptTest(unittest.TestCase):
    def row(self):
        wifi={'network':'B','wifi':True,'vpn':False,'validated':True}
        return {'networkRestored':wifi,'recoverySelectedNetwork':'B','recoveryAdmission':{'selected':'B','observed':wifi,'matched':True},
                'activities':[{}, {'expectedDefaultNetwork':'B','networkEvents':[{'event':'available','network':'B'}]}],
                'networkAfter':wifi}
    def test_matching_selected_wifi_is_accepted(self):slice5.check_network_recovery(self.row())
    def test_self_consistent_cellular_recovery_cannot_replace_selected_wifi(self):
        row=self.row();c={'network':'C','wifi':False,'vpn':False,'validated':True}
        row.update(recoveryAdmission={'selected':'C','observed':c,'matched':True},networkAfter=c)
        row['activities'][1]={'expectedDefaultNetwork':'C','networkEvents':[{'event':'available','network':'C'}]}
        with self.assertRaisesRegex(RuntimeError,'selected Wi-Fi'):slice5.check_network_recovery(row)
    def test_same_identity_wrong_conditions_are_rejected(self):
        row=self.row();row['networkAfter']=dict(row['networkAfter'],vpn=True)
        with self.assertRaisesRegex(RuntimeError,'conditions'):slice5.check_network_recovery(row)
    def test_old_receipt_does_not_prove_new_recovery_admission(self):
        with self.assertRaisesRegex(RuntimeError,'Missing selected'):slice5.check_network_recovery({'networkRestored':{'network':'B'}})

class DnsReplayTest(unittest.TestCase):
    def test_app_completion_cannot_supply_missing_remote_control(self):
        observations=DnsAssessmentTest().observations(nym=())
        facts={'dns':observations,'dnsAssessment':'INCONCLUSIVE_CONTROLS'}
        observer={'observations':observations,'assessment':'INCONCLUSIVE_CONTROLS'}
        self.assertEqual(slice5.replay_dns(facts,observer),'INCONCLUSIVE_CONTROLS')
    def test_claimed_positive_with_missing_control_is_rejected(self):
        observations=DnsAssessmentTest().observations(nym=())
        with self.assertRaisesRegex(RuntimeError,'assessment'):
            slice5.replay_dns({'dns':observations,'dnsAssessment':'SYSTEM_RESOLVER_OBSERVED_WITH_NYM'},
                             {'observations':observations,'assessment':'INCONCLUSIVE_CONTROLS'})

class BindingReceiptTest(unittest.TestCase):
    def row(self):
        receipt={'slice':5,'cell':'binding','runId':'id','result':'BINDING_CELL_COMPLETED','driverFinished':True,'bindingCases':[]}
        for index in (0,1):
            client={k:True for k in ('bindingAttempted','replyThreadStarted','binderObservedBeforeStart','binderDead','callerJoined','replyThreadJoined')}
            client.update(sdkStartMessages=index,startAdmissionCurrent=bool(index))
            client.update({k:True for k in (('unstartedRetirementReceipt','neverOwnedSdkListener','unstartedResourcesRetired','replyThreadJoined') if index==0 else ('listenerRefused','startReceipt'))})
            receipt['bindingCases'].append({'client':client,'controlled':True,'revokedDuringBinding':not bool(index),
                'startMessagesBeforeRelease':0,'startCallerJoined':True,'replacementRefusedBeforeRetirement':True,'retired':True,'refusedAfterBinding':not bool(index)})
        return receipt
    def test_exact_binder_orderings_are_accepted(self):slice5.validate(self.row(),'binding','id')
    def test_stale_start_is_not_unstarted_retirement(self):
        row=self.row();row['bindingCases'][0]['client']['sdkStartMessages']=1
        with self.assertRaisesRegex(RuntimeError,'START count'):slice5.validate(row,'binding','id')
    def test_dead_binder_without_positive_unstarted_receipt_is_insufficient(self):
        row=self.row();row['bindingCases'][0]['client']['unstartedRetirementReceipt']=False
        with self.assertRaisesRegex(RuntimeError,'witnesses'):slice5.validate(row,'binding','id')
    def test_live_original_caller_cannot_free_slot(self):
        row=self.row();row['bindingCases'][0]['startCallerJoined']=False
        with self.assertRaisesRegex(RuntimeError,'not retired'):slice5.validate(row,'binding','id')

if __name__=='__main__':unittest.main()
