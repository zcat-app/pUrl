#!/usr/bin/env python3
"""Excluded emulator trial: exact source pins and three original-owner adapter deltas."""
import hashlib,json,pathlib,sys
root=pathlib.Path(sys.argv[1]).resolve();out=pathlib.Path(sys.argv[2]).resolve()
base=root/'app/src/main/java/crypto/crab/app/purl/i2p'
pins={'I2pController.java':'7f99456dc9251e7028e5014edca0d72eaec4b283e020daf8ce9d1469723ee666',
'I2pPreparationService.java':'1426df633cecd043c1de37e5a49c7868c1492d0bd96b976cfb8febc1fab27993',
'I2pCountedTlsChannel.java':'10202e89c8a20e560235b5bb9544ee89dcc552e607c5340b7fe5a37baa1ef35d'}
changes={
'I2pController.java': [('data.putBinder("admissionBinder", value.runFence);','data.putBinder("admissionBinder", value.runFence);\n            data.putBinder("dnsSeedPermit", DnsVpnSeedPermit.claimRun(data));')],
'I2pPreparationService.java': [
('final boolean firstIdentity = data.getBoolean("explicitFirstIdentity", false);','final var dnsSeedPermit = data.getBinder("dnsSeedPermit");\n            if (dnsSeedPermit == null) selfRetire();\n            final boolean firstIdentity = data.getBoolean("explicitFirstIdentity", false);'),
('@Override public void requireAlive() throws java.io.IOException {','private I2pCountedTlsChannel.FetchWindow trialFetchWindow;\n                @Override public java.net.InetAddress[] resolveSeed(String host, int port) throws java.io.IOException {\n                    if (trialFetchWindow == null) throw new java.io.IOException("No original fetch window");\n                    return DnsVpnSeedPermit.resolve(dnsSeedPermit, host, port, trialFetchWindow);\n                }\n                @Override public void requireAlive() throws java.io.IOException {'),
('return new I2pCountedTlsChannel.FetchWindow() {','return trialFetchWindow = new I2pCountedTlsChannel.FetchWindow() {')],
'I2pCountedTlsChannel.java': [
('interface FetchOwner { FetchWindow beginFetch() throws IOException; }','interface FetchOwner {\n        FetchWindow beginFetch() throws IOException;\n        default InetAddress[] resolveSeed(String host, int port) throws IOException {\n            throw new IOException("No original trial resolver owner");\n        }\n    }'),
('return open(budget, owner, host, port, null, InetAddress::getAllByName);','return open(budget, owner, host, port, null, name -> owner.resolveSeed(name, port));')]
}
# Validate the complete closure before producing any replacement.
pins['DnsVpnTrialService.java']='da5d53357d7d70a0e70a794dbc26378f0fcf9b545ae081fc936b74ea6deea340'
changes['DnsVpnTrialService.java']=[
('final var builder = new Builder()', 'final var underlying = connectivity.getActiveNetwork();\n        final var builder = new Builder()'),
('final var tun = builder.establish();', 'builder.setUnderlyingNetworks(new android.net.Network[]{underlying});\n        final var tun = builder.establish();'),
('try { session.thread.start(); }', 'try { session.thread.start(); crypto.crab.app.purl.i2p.DnsVpnSeedPermit.guardStarted(this, session, underlying); }'),
('public void stop() { stopping.set(true); }', 'public void stop() { stopping.set(true); }\n        public boolean resolverGuardCurrent() { return !stopping.get() && thread.isAlive() && tun.getFileDescriptor().valid(); }')]
source={name:(base/name).read_bytes() for name in pins if name!='DnsVpnTrialService.java'}
source['DnsVpnTrialService.java']=(root/'app/src/dnsVpn/diagnostic/java/crypto/crab/app/purl/dnsvpn/DnsVpnTrialService.java').read_bytes()
for name,data in source.items():
    if hashlib.sha256(data).hexdigest()!=pins[name]:raise SystemExit('Original source drift: '+name)
result={}
for name,data in source.items():
    text=data.decode()
    for old,new in changes[name]:
        if text.count(old)!=1:raise SystemExit('Ambiguous original delta: '+name)
        text=text.replace(old,new)
    result[name]=text.encode()
out.mkdir(parents=True,exist_ok=True)
receipt=[]
for name,data in result.items():
    (out/name).write_bytes(data)
    receipt.append({'file':name,'original_sha256':pins[name],'trial_sha256':hashlib.sha256(data).hexdigest(),'replacements':len(changes[name])})
(out/'source-receipt.json').write_text(json.dumps(receipt,indent=2)+'\n')
print(json.dumps(receipt))
