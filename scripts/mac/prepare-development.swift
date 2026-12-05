import Foundation
let fm=FileManager.default,root=URL(fileURLWithPath:fm.currentDirectoryPath),base=root.appendingPathComponent(".toolchain/MacProfileCheck")
// A separate build variant keeps production identities and capabilities intact.
try fm.createDirectory(at:base,withIntermediateDirectories:true)
let project=base.appendingPathComponent("Rotam.xcodeproj")
if !fm.fileExists(atPath:project.path){try fm.copyItem(at:root.appendingPathComponent("ios/Rotam.xcodeproj"),to:project)}
for folder in ["Rotam","RotamTests","RotamUITests","RotamWidget","MacSigning"] {
 let link=base.appendingPathComponent(folder)
 if !fm.fileExists(atPath:link.path){try fm.createSymbolicLink(at:link,withDestinationURL:root.appendingPathComponent("ios/"+folder))}
}
let p=project.appendingPathComponent("project.pbxproj")
var document=try PropertyListSerialization.propertyList(from:Data(contentsOf:root.appendingPathComponent("ios/Rotam.xcodeproj/project.pbxproj")),format:nil) as! [String:Any]
var objects=document["objects"] as! [String:[String:Any]]
let appID=objects.first{$0.value["isa"] as? String=="PBXNativeTarget" && $0.value["name"] as? String=="Rotam"}!.key
var app=objects[appID]!
app["dependencies"]=[String]()
app["buildPhases"]=(app["buildPhases"] as! [String]).filter{objects[$0]?["isa"] as? String != "PBXCopyFilesBuildPhase"}
objects[appID]=app
let configs=objects[app["buildConfigurationList"] as! String]!["buildConfigurations"] as! [String]
for id in configs {
 var config=objects[id]!,settings=config["buildSettings"] as! [String:Any]
 settings["PRODUCT_BUNDLE_IDENTIFIER"]="com.nihadmehdiyev.rotam.mac.development"
 guard let team=ProcessInfo.processInfo.environment["ROTAM_APPLE_TEAM"] ?? settings["DEVELOPMENT_TEAM"] as? String,!team.isEmpty else{fatalError("Xcode’da önce Apple geliştirme takımını seç.")}
 settings["DEVELOPMENT_TEAM"]=team
 settings["CODE_SIGN_STYLE"]="Automatic"
 settings["CODE_SIGN_ENTITLEMENTS"]="Development.entitlements"
 settings["CODE_SIGN_ENTITLEMENTS[sdk=macosx*]"]="Development.entitlements"
 settings["INFOPLIST_FILE"]="Development-Info.plist"
 settings["DERIVE_MACCATALYST_PRODUCT_BUNDLE_IDENTIFIER"]="NO"
 // Keep DEBUG App Check setup while optimizing the app used day to day.
 settings["SWIFT_OPTIMIZATION_LEVEL"]="-O"
 settings["SWIFT_COMPILATION_MODE"]="wholemodule"
 config["buildSettings"]=settings;objects[id]=config
}
document["objects"]=objects
try PropertyListSerialization.data(fromPropertyList:document,format:.xml,options:0).write(to:p)
var info=try PropertyListSerialization.propertyList(from:Data(contentsOf:root.appendingPathComponent("ios/Rotam/Info.plist")),format:nil) as! [String:Any]
info["RotamLocalPreview"]=true
info["CFBundleDisplayName"]="Rotam"
let firebase=try PropertyListSerialization.propertyList(from:Data(contentsOf:root.appendingPathComponent("ios/Rotam/GoogleService-MacDevelopment.plist")),format:nil) as! [String:Any]
info["CFBundleURLTypes"]=[["CFBundleURLSchemes":[firebase["REVERSED_CLIENT_ID"] as! String,"rotam-dev"]]]
try PropertyListSerialization.data(fromPropertyList:info,format:.xml,options:0).write(to:base.appendingPathComponent("Development-Info.plist"))
let entitlements:[String:Any]=["com.apple.security.app-sandbox":true,"com.apple.security.network.client":true,"com.apple.security.device.audio-input":true,"com.apple.security.device.microphone":true,"com.apple.security.files.user-selected.read-write":true,"keychain-access-groups":["$(AppIdentifierPrefix)$(PRODUCT_BUNDLE_IDENTIFIER)"]]
try PropertyListSerialization.data(fromPropertyList:entitlements,format:.xml,options:0).write(to:base.appendingPathComponent("Development.entitlements"))
print("Isolated Mac development signing project prepared")
