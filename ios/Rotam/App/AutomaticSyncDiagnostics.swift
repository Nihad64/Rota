#if DEBUG
import Foundation
import FirebaseFirestore

/// Explicit opt-in development check. Never edits cloud records or emits account data.
@MainActor enum AutomaticSyncDiagnostics {
 static func run(_ model:RotamModel)async{
  var result:[String:Bool]=[:]
  let database=Firestore.firestore()
  do{
   guard model.syncEnabled else{throw RotamDataError.invalid("Eşitleme açık olmalı.")}
   guard await wait({model.lastSyncedAt != nil},seconds:20) else{throw RotamDataError.invalid("İlk eşitleme tamamlanmadı.")}
   try await Task.sleep(for:.seconds(1))
   let initial=model.lastSyncedAt,records=Set(model.records),revision=await model.store?.snapshot().baseline.revision
   try await database.disableNetwork()
   model.requestSync(immediate:true)
   let failed=await wait({model.syncIssue},seconds:8)
   // Restoring the SDK transport must recover through its listener/retry service.
   // Do not invoke sync() or requestSync() after reconnecting.
   try await database.enableNetwork()
   let recovered=await wait({!model.syncIssue && model.lastSyncedAt != initial},seconds:20)
   result["offlineFailureObserved"]=failed
   result["recoveredAutomatically"]=recovered
   result["recordsUnchanged"]=Set(model.records)==records
   result["cloudRevisionUnchanged"]=await model.store?.snapshot().baseline.revision==revision
  }catch{
   try? await database.enableNetwork()
   result["recoveredAutomatically"]=false
  }
  if let bytes=try? JSONSerialization.data(withJSONObject:result,options:.sortedKeys){FileHandle.standardOutput.write(bytes+Data("\n".utf8))}
  exit(result.count==4 && result.values.allSatisfy{$0} ? EXIT_SUCCESS:EXIT_FAILURE)
 }
 private static func wait(_ condition:()->Bool,seconds:TimeInterval)async->Bool{
  let end=Date().addingTimeInterval(seconds)
  while Date()<end{
   if condition(){return true}
   do{try await Task.sleep(for:.milliseconds(100))}catch{return false}
  }
  return false
 }
}
#endif
