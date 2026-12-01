#if DEBUG
import Foundation
import FirebaseCore
@preconcurrency import FirebaseAuth
@preconcurrency import FirebaseFirestore

/// Opt-in two-SDK contract probe. Always local demo infrastructure, never personal/cloud data.
@MainActor enum SecurityEmulatorContract {
 private static func argument(_ flag:String)->String?{let args=ProcessInfo.processInfo.arguments;guard let i=args.firstIndex(of:flag),args.indices.contains(i+1)else{return nil};return args[i+1]}
 private static func emit(_ message:String,_ model:RotamModel){
  print("SECURITY_SDK "+message);fflush(stdout)
  let config=Bundle.main.url(forResource:"security-demo",withExtension:"json").flatMap{try? Data(contentsOf:$0)}.flatMap{try? JSONSerialization.jsonObject(with:$0) as? [String:String]}
  let path=config?["statusPath"]
  let url=(Bundle.main.object(forInfoDictionaryKey:"RotamSecurityProbe") as? Bool == true && path?.hasPrefix("/private/tmp/rotam-sdk-")==true) ? URL(fileURLWithPath:path!):model.directory.appendingPathComponent("contract-status.txt");var data=(try? Data(contentsOf:url)) ?? Data();data.append(Data(("SECURITY_SDK "+message+"\n").utf8));try? data.write(to:url,options:.atomic)
 }
 static func run(_ model:RotamModel)async{
  do{
   let probe=Bundle.main.object(forInfoDictionaryKey:"RotamSecurityProbe") as? Bool == true
   let config=probe ? Bundle.main.url(forResource:"security-demo",withExtension:"json").flatMap{try? Data(contentsOf:$0)}.flatMap{try? JSONSerialization.jsonObject(with:$0) as? [String:String]}:nil
   guard probe || ProcessInfo.processInfo.arguments.contains("-ui-testing"),let email=config?["email"] ?? argument("-security-demo-email"),let password=config?["password"] ?? argument("-security-demo-password")else{throw RotamDataError.invalid("Explicit demo contract configuration required.")}
   let options=FirebaseOptions(googleAppID:"1:123456789:ios:0123456789abcdef0123456789abcdef",gcmSenderID:"123456789");options.apiKey="demo-only-not-a-secret";options.projectID="demo-rotam-sync"
   FirebaseApp.configure(name:"security-contract",options:options)
   guard let app=FirebaseApp.app(name:"security-contract")else{throw RotamDataError.invalid("Demo SDK not ready.")}
   let auth=Auth.auth(app:app);auth.useEmulator(withHost:"127.0.0.1",port:9099)
   let user=try await auth.signIn(withEmail:email,password:password).user
   let database=Firestore.firestore(app:app);database.useEmulator(withHost:"127.0.0.1",port:8080)
   let settings=database.settings;settings.isSSLEnabled=false;settings.cacheSettings=MemoryCacheSettings();database.settings=settings
   let ref=database.document("users/\(user.uid)/sync/snapshot")
   let store=try RecordStore(directory:model.directory.appendingPathComponent("SDKContract"));try await store.bind(user.uid)
   let g=try WireRecord(kind:.goal,fields:["uid":.string("sdk-book"),"title":.string("Synthetic book"),"category":.string("Okuma"),"isCompleted":.bool(false),"period":.string("weekly"),"targetCount":.integer(240),"currentCount":.integer(0),"dueDate":.string(PlanDates.key(Date())),"details":.object(["mode":.string("amount"),"unit":.string("sayfa")])])
   try await store.replace(g);let pid=try await store.scheduleGoal(g,step:nil,title:"Synthetic 20 pages",quantity:20)
   var rows=await store.all();_ = try await write(database,ref,expected:0,rows:rows)
   emit("nativePublished=true",model)
   let received=try await wait(ref){rows in ((try? GoalTracking.progress(g,rows)) ?? 0)==7}
   guard try await store.applyRemote(expected:rows,incoming:received.records,baseline:received,owner:user.uid)else{throw RotamDataError.invalid("Demo local state changed.")}
   rows=await store.all();let current=try XCTRecord(rows,pid),currentGoal=try XCTRecord(rows,g.uid)
   try await store.recordGoal(currentGoal,amount:7,plan:current,uid:"same-seven")
   rows=await store.all();guard try GoalTracking.progress(currentGoal,rows)==7,rows.filter({$0.kind == .goalLog}).count==1 else{throw RotamDataError.invalid("Replay duplicated a contribution.")}
   try await store.recordGoal(currentGoal,amount:13,plan:current,uid:"native-thirteen")
   rows=await store.all();_ = try await write(database,ref,expected:received.revision,rows:rows)
   emit("duplicateSevenCountedOnce=true nativeThirteenAdded=true",model)
   let undone=try await wait(ref){rows in rows.contains{$0.uid=="native-thirteen" && !GoalTracking.live($0)}}
   guard try GoalTracking.progress(g,undone.records)==7,let p=undone.records.first(where:{$0.uid==pid}),try PortablePlan(p).outcome=="PARTIAL"else{throw RotamDataError.invalid("Undo projection mismatch.")}
   emit("nativeObservedUndo=true finalPages=7 valid=true",model);exit(0)
  }catch{emit("nativeValid=false type=\(type(of:error)) code=\((error as NSError).code) domain=\((error as NSError).domain)",model);exit(1)}
 }
 private static func XCTRecord(_ rows:[WireRecord],_ uid:String)throws->WireRecord{guard let r=rows.first(where:{$0.uid==uid})else{throw RotamDataError.invalid("Demo record missing.")};return r}
 private static func wait(_ ref:DocumentReference,_ condition:([WireRecord])throws->Bool)async throws->SyncEnvelope{
  let end=Date().addingTimeInterval(90)
  while Date()<end{let snapshot=try await ref.getDocument(source:.server);if let data=snapshot.data(),let payload=data["payload"] as? Data,let revision=data["revision"] as? NSNumber{let rows=try SyncCodec.decode(payload);try CoreValidator.validate(rows);if try condition(rows){return SyncEnvelope(revision:revision.int64Value,records:rows)}};try await Task.sleep(for:.milliseconds(250))}
  throw RotamDataError.invalid("Demo counterpart timed out.")
 }
 private static func write(_ db:Firestore,_ ref:DocumentReference,expected:Int64,rows:[WireRecord])async throws->Int64{
  try CoreValidator.validate(rows);let data=try SyncCodec.encode(rows)
  _ = try await db.runTransaction{@Sendable tx,errorPointer->Any? in do{let snapshot=try tx.getDocument(ref);let current=(snapshot.data()?["revision"] as? NSNumber)?.int64Value ?? 0;guard current==expected else{throw RotamDataError.invalid("Demo stale revision rejected.")};tx.setData(["schema":1,"revision":expected+1,"writer":"native-security-probe","updatedAt":FieldValue.serverTimestamp(),"payload":data],forDocument:ref);return expected+1}catch{errorPointer?.pointee=error as NSError;return nil}}
  return expected+1
 }
}
#endif
