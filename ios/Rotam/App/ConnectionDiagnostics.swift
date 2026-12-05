#if DEBUG
import Foundation
import FirebaseCore
import FirebaseAppCheck

/// Explicit development-only connectivity check. Never serializes credentials.
@MainActor enum ConnectionDiagnostics {
 static func run()async {
  var result:[String:Any]=["projectMatches":FirebaseApp.app()?.options.projectID=="rotam-nihad64"]
  do {
   let token=try await AppCheck.appCheck().token(forcingRefresh:true)
   result["appCheckVerified"] = !token.token.isEmpty && token.expirationDate>Date()
  }catch {
   result["appCheckVerified"]=false
   result["errorDomain"]=(error as NSError).domain
   result["errorCode"]=(error as NSError).code
   var reason=error.localizedDescription
   if let secret=ProcessInfo.processInfo.environment["AppCheckDebugToken"]{reason=reason.replacingOccurrences(of:secret,with:"[redacted]")}
   result["reason"]=reason
   if let underlying=(error as NSError).userInfo[NSUnderlyingErrorKey] as? NSError{result["underlyingDomain"]=underlying.domain;result["underlyingCode"]=underlying.code}
  }
  guard let data=try? JSONSerialization.data(withJSONObject:result,options:[.sortedKeys]) else{return}
  FileHandle.standardOutput.write(data+Data("\n".utf8))
  guard let output=ProcessInfo.processInfo.environment["ROTAM_CONNECTION_RESULT"] else{return}
  try? data.write(to:URL(fileURLWithPath:output),options:.atomic)
 }
}
#endif
