"""Check requested local deliverables without printing credential values.
Use --apk and --mac-app after building; it never changes credentials or Git history.
"""
import argparse
import json
from pathlib import Path
import re
import subprocess
import zipfile

parser=argparse.ArgumentParser();parser.add_argument('--apk',type=Path);parser.add_argument('--mac-app',type=Path);args=parser.parse_args()
root=Path(__file__).resolve().parents[2]
secrets={}
props=root/'local.properties'
if props.exists():
    for line in props.read_text().splitlines():
        if line.startswith(('ROTAM_STORE_PASSWORD=','ROTAM_KEY_PASSWORD=')):
            key,value=line.split('=',1)
            if len(value)>=8:secrets[key]=value.encode()
registration=root/'.toolchain/mac-development-appcheck-registration.json'
if registration.exists():
    value=json.loads(registration.read_text()).get('result')
    if isinstance(value,str) and len(value)>10:secrets['App Check debug credential']=value.encode()
keystore=root/'rotam-stable.jks'
if keystore.exists():secrets['private signing keystore']=keystore.read_bytes()
findings=[]
def inspect(name,data):
    for kind,value in secrets.items():
        if value in data:findings.append({'location':name,'kind':kind})
    if re.search(rb'-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----\s+[A-Za-z0-9+/=\r\n]{80,}',data):findings.append({'location':name,'kind':'PEM private key'})
if args.apk:
    with zipfile.ZipFile(args.apk) as z:
        for name in z.namelist():inspect('APK/'+name,z.read(name))
        assert not any('debug_network_security' in n for n in z.namelist()),'Release APK contains debug network config'
    aapt=root/'.toolchain/android-sdk/build-tools/35.0.0/aapt'
    metadata=subprocess.check_output([str(aapt),'dump','badging',str(args.apk)],text=True)
    assert "package: name='com.rota.app' " in metadata,'Wrong application identity'
    assert 'application-debuggable' not in metadata,'APK is debuggable'
if args.mac_app:
    for path in args.mac_app.rglob('*'):
        if path.is_file():inspect('Mac/'+str(path.relative_to(args.mac_app)),path.read_bytes())
    subprocess.run(['codesign','--verify','--deep','--strict',str(args.mac_app)],check=True)
result={'secretValuesPrinted':False,'packagedSecretFindings':findings,'releaseApkChecked':bool(args.apk),'signedMacPackageChecked':bool(args.mac_app),'historicalSigningKeyExposureStillRequiresRotation':True}
print(json.dumps(result,indent=2));assert not findings,'Packaged secrets detected (values suppressed)'
