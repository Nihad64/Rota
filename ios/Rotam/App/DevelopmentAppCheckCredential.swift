#if DEBUG
import Foundation
import Security

/// A local development credential, never included in the application bundle.
enum DevelopmentAppCheckCredential {
 static func prepare(appID:String){
  guard Bundle.main.bundleIdentifier == "com.nihadmehdiyev.rotam.mac.development" else{return}
  let query:[String:Any]=[kSecClass as String:kSecClassGenericPassword,
   kSecAttrService as String:"com.nihadmehdiyev.rotam.mac.development.appcheck",
   kSecAttrAccount as String:appID]
  if let token=ProcessInfo.processInfo.environment["AppCheckDebugToken"],UUID(uuidString:token) != nil {
   let value=[kSecValueData as String:Data(token.utf8)]
   let status=SecItemUpdate(query as CFDictionary,value as CFDictionary)
   if status==errSecItemNotFound {
    var item=query.merging(value){_,new in new}
    item[kSecAttrAccessible as String]=kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
    SecItemAdd(item as CFDictionary,nil)
   }
  }else{
   var lookup=query
   lookup[kSecReturnData as String]=true
   lookup[kSecMatchLimit as String]=kSecMatchLimitOne
   var result:CFTypeRef?
   guard SecItemCopyMatching(lookup as CFDictionary,&result)==errSecSuccess,
    let data=result as? Data,let token=String(data:data,encoding:.utf8),UUID(uuidString:token) != nil else{return}
   setenv("AppCheckDebugToken",token,1)
  }
 }
}
#endif
