"""Opt-in actual Mac/Android SDK round trip on local demo Auth + Firestore only.
Run under firebase emulators:exec --project demo-rotam-sync --only auth,firestore.
Build the Debug Catalyst app; build and install the isolated rotamUiTest APK/test runner first.
"""
import json
import os
from pathlib import Path
import subprocess
import urllib.request
import uuid
import time
import plistlib
import tempfile
import shutil

assert os.environ.get('FIRESTORE_EMULATOR_HOST') in ('127.0.0.1:8080', 'localhost:8080')
assert os.environ.get('FIREBASE_AUTH_EMULATOR_HOST') in ('127.0.0.1:9099', 'localhost:9099')
root=Path(__file__).resolve().parents[2]
adb=root/'.toolchain/android-sdk/platform-tools/adb'
run=uuid.uuid4().hex
email=f'contract-{run}@example.invalid'
password='demo-'+uuid.uuid4().hex
body=json.dumps({'email':email,'password':password,'returnSecureToken':True}).encode()
req=urllib.request.Request('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo-only-not-a-secret',data=body,headers={'Content-Type':'application/json'})
with urllib.request.urlopen(req,timeout=10) as response:
    created=json.load(response)
assert created.get('localId')
logdir=root/'.toolchain'
env=os.environ.copy();env.update(ROTAM_MAC_APP=str(root/'.toolchain/RotamMacProfile/Build/Products/Debug-maccatalyst/Rotam.app'),ROTAM_UI_TEST_RUN=str(uuid.uuid4()),ROTAM_SECURITY_EMAIL=email,ROTAM_SECURITY_PASSWORD=password)
# A signed disposable copy uses the existing development Keychain entitlement,
# isolated demo Firebase apps and a temporary store. Launch directly for SDK tests
# (no microphone/TCC), without opening or mutating the installed application.
probe=root/'.toolchain/RotamSdkProbe.app'
if probe.exists():shutil.rmtree(probe)
subprocess.run(['ditto',env['ROTAM_MAC_APP'],str(probe)],check=True)
info=probe/'Contents/Info.plist';data=plistlib.loads(info.read_bytes());data.pop('CFBundleURLTypes',None);data.update(CFBundleDisplayName='Rotam SDK Test',CFBundleName='Rotam SDK Test',RotamSecurityProbe=True);info.write_bytes(plistlib.dumps(data))
# Keep the valid development profile and private Keychain access group.
(probe/'Contents/embedded.mobileprovision').unlink(missing_ok=True)
status_file=Path('/private/tmp')/('rotam-sdk-'+uuid.uuid4().hex+'.status');status_file.touch(mode=0o600)
(probe/'Contents/Resources/security-demo.json').write_text(json.dumps({'email':email,'password':password,'statusPath':str(status_file)}))
signature=subprocess.run(['codesign','-d','--verbose=4',env['ROTAM_MAC_APP']],capture_output=True,text=True,check=True).stderr
identity=next(x.removeprefix('Authority=') for x in signature.splitlines() if x.startswith('Authority=Apple Development:'))
entitlements=logdir/'security-probe-entitlements.plist'
entitlements.write_bytes(subprocess.run(['codesign','-d','--entitlements',':-',env['ROTAM_MAC_APP']],capture_output=True,check=True).stdout)
subprocess.run(['codesign','--force','--deep','--sign',identity,'--entitlements',str(entitlements),str(probe)],check=True,capture_output=True)
existing=subprocess.check_output([str(adb),'reverse','--list'],text=True)
added=[]
mac=None
(logdir/"security-contract-mac-stderr.log").touch()
try:
    for port in (8080,9099):
        if f'tcp:{port} tcp:{port}' not in existing:
            subprocess.run([str(adb),'reverse',f'tcp:{port}',f'tcp:{port}'],check=True,capture_output=True);added.append(port)
    with (logdir/'security-contract-mac.log').open('w') as native_log, (logdir/'security-contract-android.log').open('w') as android_log:
        mac=subprocess.Popen([str(probe/'Contents/MacOS/Rotam')],cwd=root,env=env,stdout=native_log,stderr=(logdir/'security-contract-mac-stderr.log').open('w'))
        for _ in range(150):
            status=(logdir/'security-contract-mac.log').read_text()
            if 'nativePublished=true' in status:break
            if mac.poll() is not None:raise RuntimeError('Mac demo SDK rejected the fixture; see local SDK status log.')
            time.sleep(0.2)
        else:raise RuntimeError('Mac demo SDK did not publish; no Android mutation started.')
        android=subprocess.run([str(adb),'shell','am','instrument','-w','-r','-e','rotamSecurityContract','true','-e','email',email,'-e','password',password,'-e','class','com.nihad64.rotam.SecurityEmulatorContractTest','com.rota.app.uitest.test/androidx.test.runner.AndroidJUnitRunner'],stdout=android_log,stderr=subprocess.STDOUT,timeout=180)
        mac_code=mac.wait(timeout=100)
    a=(logdir/'security-contract-android.log').read_text();m=(logdir/'security-contract-mac.log').read_text()
    result={'androidSdk':android.returncode==0 and 'OK (1 test)' in a and 'androidValid=true' in a,'macSdk':mac_code==0 and 'valid=true' in m,'onlyDemoInfrastructure':True}
    (logdir/'security-contract-result.json').write_text(json.dumps(result,indent=2))
    print(json.dumps(result));assert all(result.values())
finally:
    if mac is not None and mac.poll() is None:
        mac.terminate();mac.wait(timeout=10)
    for port in added:subprocess.run([str(adb),'reverse','--remove',f'tcp:{port}'],capture_output=True)
