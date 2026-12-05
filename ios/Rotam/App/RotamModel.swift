import SwiftUI
import Combine
import FirebaseAuth
import FirebaseFirestore
import WidgetKit
import Network

struct SyncReview:Identifiable,Sendable {let id=UUID();let uid:String;let remoteRevision:Int64;let local:[WireRecord];let merged:WireMerge;let preferences:Bool}
struct AiPlanDraft:Identifiable,Sendable,Codable {var id=UUID();var plan:WireRecord;let before:WireRecord?;var saved=false}
struct AiMemoryDraft:Identifiable,Sendable,Codable {var id=UUID();let text:String;let before:WireRecord?;var saved=false}
struct AiMessage:Identifiable,Sendable,Codable {var id=UUID();let user:Bool;let text:String;var plans:[AiPlanDraft]=[];var memories:[AiMemoryDraft]=[];var error=false}

@MainActor final class RotamModel:ObservableObject {
 @Published var records:[WireRecord]=[]
 @Published var account:RotamAccount?
 @Published var datasetAccessible=true
 @Published var ready=false
 @Published var busy=false
 @Published var error:String?
 @Published private(set) var toastID=UUID()
 @Published var toast:String?{didSet{toastID=UUID()}}
 @Published var syncStatus="Planların bu cihazda saklanıyor."
 @Published var syncEnabled=false
 @Published var review:SyncReview?
 @Published var preferencesEnabled=false
 @Published var preferencesStatus="Tercihlerin bu cihazda saklanıyor."
 @Published var prefValues=PortableSettings.defaults
 @Published var messages:[AiMessage]=[]{didSet{saveDraft(owner:account?.uid)}}
 @Published var input=""
 var dayRecommendationCache:(key:String,value:DayRecommendation)?
 @Published var asking=false
 @Published var showWelcome=false
 @Published var notificationStep=false
 var store:RecordStore?
 var preferenceStore:PreferenceStore?
 private var preferenceWatch:ListenerRegistration?
 let gateway=FirebaseGateway()
 private var authHandle:AuthStateDidChangeListenerHandle?
 private var cloudWatch:ListenerRegistration?
 private var syncTask:Task<Void,Never>?
 private var requestTask:Task<Void,Never>?
 private var syncing=false,needsSync=false,profileSyncing=false
 private var conversationRoutine=false
 private var draftLoadTask:Task<Void,Never>?
 private var pendingInput=""
 private var draftRevision:Int64=0
 @Published private var draftWritable=false
 var aiDraftReady:Bool{draftWritable}
 private var inputGeneration:Int64=0
 private var undoRoutineValue:RoutineDeletionReceipt?
 private var undoValue:(before:WireRecord,after:WireRecord)?
 private var undoToast:String?
 var canUndo:Bool{toast != nil && toast==undoToast && (undoValue != nil || undoRoutineValue != nil)}
 let defaults:UserDefaults
 var expandingQuickEntry=false
 let directory:URL
 @Published private(set) var presentation=PlanPresentation()
 @Published private(set) var goalPresentation=GoalPresentation()
 var plans:[PortablePlan]{presentation.plans}
 var today:[PortablePlan]{presentation.today}
 var pending:[PortablePlan]{presentation.pending}
 private var reloadGeneration=UUID()
 private var starting=false
 private var presentationClock:Task<Void,Never>?
 private let networkMonitor=NWPathMonitor()
 private var networkStarted=false
 private var syncConfigurationTicket=UUID()
 private var configuredSyncUID:String?
 private var syncGeneration=UUID()
 private var retryTask:Task<Void,Never>?
 private var retryAttempt=0
 private var appliedRemoteRevision:Int64 = -1
 @Published private(set) var syncIssue=false
 @Published private(set) var lastSyncedAt:Date?
 var sharePlans:Bool{defaults.bool(forKey:"ai-share-plans")}
 var useMemory:Bool{defaults.object(forKey:"ai-use-memory") as? Bool ?? true}
 var motion:Bool{prefValues["animations"]?.boolean ?? true}
 @Published var memory:[WireRecord]=[]
 var selectedDay=PlanDates.key(Date())
 init(){
  let support=FileManager.default.urls(for:.applicationSupportDirectory,in:.userDomainMask)[0]
  #if DEBUG
  if ProcessInfo.processInfo.arguments.contains("-ui-testing") || Bundle.main.object(forInfoDictionaryKey:"RotamSecurityProbe") as? Bool == true {
   let args=ProcessInfo.processInfo.arguments;let runArg=args.firstIndex(of:"-ui-test-run").flatMap{args.indices.contains($0+1) ? args[$0+1]:nil}
   let run=(runArg ?? ProcessInfo.processInfo.environment["ROTAM_UI_TEST_RUN"]).flatMap(UUID.init(uuidString:)) ?? UUID(uuidString:"00000000-0000-0000-0000-000000000001")!
   defaults=UserDefaults(suiteName:"com.rota.app.uitests.\(run.uuidString)")!
   directory=Bundle.main.object(forInfoDictionaryKey:"RotamSecurityProbe") as? Bool == true ? FileManager.default.temporaryDirectory.appendingPathComponent("RotamSdkProbe/"+UUID().uuidString,isDirectory:true):support.appendingPathComponent("RotamUITests/\(run.uuidString)",isDirectory:true)
  } else {
   defaults = .standard
   directory=support.appendingPathComponent("Rotam",isDirectory:true)
  }
  #else
  defaults = .standard
  directory=support.appendingPathComponent("Rotam",isDirectory:true)
  #endif
  for(k,fallback)in PortableSettings.defaults{let key="portable-\(k)";if fallback.boolean != nil{prefValues[k] = .bool(defaults.object(forKey:key) as? Bool ?? fallback.boolean!)}else{prefValues[k] = .integer((defaults.object(forKey:key) as? NSNumber)?.int64Value ?? fallback.integer!)}}
  account=gateway.account
  authHandle=Auth.auth().addStateDidChangeListener{[weak self] _,user in
   let a=user.map{RotamAccount(uid:$0.uid,name:$0.displayName,email:$0.email,photoURL:$0.photoURL)}
   Task{@MainActor [weak self] in await self?.accountChanged(a)}
  }
 }
 func start()async {
  guard !ready,!starting else{return};starting=true;defer{starting=false}
  if defaults.string(forKey:"aiVoice")=="system"{defaults.set("Kore",forKey:"aiVoice")}
  do{
   let root=directory
   let marker=root.appendingPathComponent("install-consent-v1")
   if !FileManager.default.fileExists(atPath:marker.path){
    defaults.set(false,forKey:"ai-share-plans");defaults.removeObject(forKey:"active-sync-uid");defaults.removeObject(forKey:"active-preferences-uid")
    if !FileManager.default.fileExists(atPath:root.appendingPathComponent("records.json").path){defaults.set(false,forKey:"welcome-completed")}
   }
   let opened=try await Task.detached{try RecordStore(directory:root)}.value
   #if DEBUG
   // Isolated UI-test store only; no live account, personal records or cloud writes.
   if ProcessInfo.processInfo.arguments.contains("-ui-testing"),ProcessInfo.processInfo.arguments.contains("-book-flow-seed"),await opened.all().isEmpty{
    let goal=try WireRecord(kind:.goal,fields:["uid":.string("book-fixture"),"title":.string("Sözler kitabını bitir"),"period":.string("weekly"),"targetCount":.integer(1040),"currentCount":.integer(0),"category":.string("Okuma"),"dueDate":.string(PlanDates.key(Date())),"isCompleted":.bool(false),"details":.object(["mode":.string("amount"),"unit":.string("sayfa"),"startingAmount":.integer(780),"dailyTarget":.integer(20),"planTarget":.integer(20),"nextTitle":.string("20 sayfa oku")])])
    _ = try await opened.saveTrackedGoal(goal,expected:nil);defaults.set(true,forKey:"welcome-completed")
   }

   if ProcessInfo.processInfo.arguments.contains("-ui-testing"),(ProcessInfo.processInfo.arguments.contains("-review-seed") || ProcessInfo.processInfo.arguments.contains("-review-status-seed")),await opened.all().isEmpty{
    let statusTest=ProcessInfo.processInfo.arguments.contains("-review-status-seed")
    let day=statusTest ? PlanDates.key(Date()):try PlanDates.addDays(PlanDates.key(Date()),-1)
    try await opened.replaceMany([
     PortablePlan.make(title:"Seramik vazo yapımı",date:day,end:statusTest ? "00:00":nil,category:"Seramik",uid:"review-fixture-a",createdAt:1),
     PortablePlan.make(title:"Çiçekleri sulama",date:day,start:statusTest ? nil:"18:00",end:statusTest ? "00:00":"18:15",category:"Bahçecilik",uid:"review-fixture-b",createdAt:2)])
    defaults.set(true,forKey:"welcome-completed")
   }
   if ProcessInfo.processInfo.arguments.contains("-ui-testing"),ProcessInfo.processInfo.arguments.contains("-goals-seed"),await opened.all().isEmpty{
    let today=PlanDates.key(Date())
    func make(_ uid:String,_ title:String,_ mode:String,_ unit:String,_ target:Int64)throws->WireRecord{try WireRecord(kind:.goal,fields:["uid":.string(uid),"title":.string(title),"period":.string("weekly"),"dueDate":.string(today),"targetCount":.integer(target),"currentCount":.integer(0),"category":.string("kitap"),"isCompleted":.bool(false),"details":.object(["mode":.string(mode),"unit":.string(unit),"nextTitle":.string("20 sayfa oku"),"planTarget":.integer(20)])])}
    let reading=try make("fixture-reading","Kitabı bitir","amount","sayfa",240),video=try make("fixture-video","İlk videomu yayımla","steps","adım",1),speaking=try make("fixture-speaking","Almanca konuşma pratiği","regular","oturum",3)
    try await opened.replaceMany([reading,video,speaking]);try await opened.recordGoal(reading,amount:87,uid:"fixture-87");try await opened.recordGoal(speaking,amount:2,uid:"fixture-2")
    for title in ["Konuyu belirle","Kısa bir taslak yaz","Videoyu çek","Videoyu yayımla"]{try await opened.addGoalStep(video,title:title)}
    let rows=await opened.all();if let first=GoalTracking.next(video,rows){try await opened.recordGoal(video,amount:1,step:first,uid:"step:\(first.uid)")}
    defaults.set(true,forKey:"welcome-completed")
   }
   #endif
   if let uid=account?.uid{try await opened.claimLocalOwner(uid)}
   store=opened;try await opened.ensure(from:PlanDates.addDays(PlanDates.key(Date()),-7),to:PlanDates.addDays(PlanDates.key(Date()),400));preferenceStore=try PreferenceStore(directory:directory);try Data("1".utf8).write(to:marker,options:[.atomic,.completeFileProtectionUntilFirstUserAuthentication]);ready=true;await reload();await restoreDraft();await publishWidgets()
   showWelcome = !defaults.bool(forKey:"welcome-completed")&&plans.isEmpty
   notificationStep=account != nil
   await configureSync();startAutomaticServices()
  }catch{self.error="Cihaz kayıtları açılamadı. Dosyalar korundu. \(error.localizedDescription)"}
 }
 func reload()async {
  guard let store else{return}
  let generation=UUID();reloadGeneration=generation
  let goalsChanged=(try? await store.ensureGoals()) ?? false
  let dataset=await store.snapshot()
  let accessible=DatasetPolicy.allowed(bound:dataset.boundUID,active:account?.uid)
  datasetAccessible=accessible
  let values=accessible ? await store.all():[]
  let memories:[WireRecord]=if accessible,let uid=account?.uid{await store.memory(owner:uid)}else{[]}
  let enabled=(await store.snapshot()).syncEnabled
  guard reloadGeneration==generation else{return}
  if Set(values) != Set(records) || goalPresentation.day != PlanDates.key(Date()){
   let index=await Task.detached(priority:.userInitiated){let p=PlanPresentation(records:values);return (p,GoalPresentation(records:values,plans:p.plans))}.value
   guard reloadGeneration==generation else{return}
   records=values;presentation=index.0;goalPresentation=index.1
  }
  if memory != memories{memory=memories}
  if syncEnabled != enabled{syncEnabled=enabled}
  if goalsChanged{requestSync()}
 }
 private func startAutomaticServices(){
  guard !networkStarted else{return};networkStarted=true
  networkMonitor.pathUpdateHandler={ @Sendable [weak self] path in
   guard path.status == .satisfied else{return}
   Task{@MainActor [weak self] in
    guard let self,self.ready else{return}
    if self.cloudWatch==nil{await self.configureSync()}
    self.requestSync(immediate:true)
   }
  }
  networkMonitor.start(queue:DispatchQueue(label:"rotam.network"))
  presentationClock=Task{@MainActor [weak self] in
   var day=PlanDates.key(Date())
   while !Task.isCancelled{
    do{try await Task.sleep(for:.seconds(30))}catch{return}
    guard let self else{return}
    await self.refreshPresentation()
    let current=PlanDates.key(Date())
    if current != day{day=current;await self.ensureRange(from:current,to:(try? PlanDates.addDays(current,400)) ?? current);self.requestSync(immediate:true)}
   }
  }
 }
 private func refreshPresentation()async{
  let generation=reloadGeneration,value=presentation
  let result=await Task.detached{var next=value;let changed=next.refresh(now:Date());return (next,changed)}.value
  if generation==reloadGeneration,result.1{presentation=result.0}
  if goalPresentation.day != PlanDates.key(Date()){await reload()}
 }
 func becameActive(){
  requestSync(immediate:true)
  Task{await refreshPresentation()}
 }
 private func accountChanged(_ value:RotamAccount?)async{
  let previous=account?.uid
  if previous != value?.uid{stopSyncSession();review=nil;toast=nil;undoValue=nil;undoRoutineValue=nil;dayRecommendationCache=nil}
  if previous != value?.uid{saveDraft(owner:previous);datasetAccessible=false;requestTask?.cancel();asking=false;draftWritable=false;inputGeneration+=1;messages=[];pendingInput="";input="";defaults.set(false,forKey:"ai-share-plans")}
  if account != value{account=value}
  if ready{if let uid=value?.uid{do{try await store?.claimLocalOwner(uid)}catch{report(error)}};await reload();if previous != value?.uid{await restoreDraft()};await configureSync();await publishWidgets();await ReminderService.shared.reschedule()}
 }
 func signIn()async{await perform(allowLocked:true){try await self.gateway.signIn();await self.accountChanged(self.gateway.account);self.notificationStep=true}}
 func signOut()async{await perform(allowLocked:true){try self.gateway.signOut();await self.accountChanged(nil)}}
 func finishWelcome(){defaults.set(true,forKey:"welcome-completed");showWelcome=false}
 func setPreference(_ key:String,_ value:JSONValue){
  guard datasetAccessible else{return}
  guard PortableSettings.defaults[key] != nil else{return}
  var changed=prefValues;changed[key]=value
  do{try PortableSettings.validate(changed);prefValues=changed
   switch value{case .bool(let b):defaults.set(b,forKey:"portable-\(key)");case .integer(let n):defaults.set(n,forKey:"portable-\(key)");default:break}
   requestSync();Task{await syncPreferences();await ReminderService.shared.reschedule()}
  }catch{report(error)}
 }
 func setSharePlans(_ value:Bool){defaults.set(value,forKey:"ai-share-plans");objectWillChange.send()}
 func setUseMemory(_ value:Bool){defaults.set(value,forKey:"ai-use-memory");objectWillChange.send()}
 func create(_ plan:WireRecord)async{await perform{guard let store=self.store else{return};try await store.createPlan(plan);await self.changed(nil)}}
 func edit(_ proposal:WireRecord,before:WireRecord,future:Bool=false)async{await perform{guard let store=self.store else{return};if future{try await store.editFuture(proposal,before:before)}else{try await store.updatePlan(proposal,before:before)};await self.changed(nil)}}
 func outcome(_ plan:PortablePlan,_ status:String,amount:Double?=nil,target:Double?=nil)async{
  await perform{guard let store=self.store else{return};try await store.trackedOutcome(plan.record,status:status,amount:amount,target:target);await self.changed(nil,sound:status=="COMPLETED" ? .complete:.toggle)}
 }
 func delete(_ plan:PortablePlan)async{await perform{guard let store=self.store else{return};var e=plan.metadata;e.removeValue(forKey:"pausedByRoutine");let next=try plan.record.changing(["isDeleted":.bool(true),"extraData":.string(JSONValue.object(e).canonical())]);try await store.replace(next,expected:plan.record);self.undoRoutineValue=nil;self.undoValue=(plan.record,next);await self.changed("Plan silindi",undoable:true,sound:.delete)}}
 func undo()async{if let receipt=undoRoutineValue{await perform{try await self.store?.undoRoutineDeletion(receipt);self.undoRoutineValue=nil;self.toast=nil;await self.changed(nil)};return};await perform{guard let pair=self.undoValue,let store=self.store else{return};try await store.replace(pair.before,expected:pair.after);self.undoValue=nil;self.toast=nil;await self.changed(nil)}}
 func postpone(_ plan:PortablePlan,date:String,time:String?,future:Bool=false)async{await perform{guard let store=self.store else{return};let next=try PlanActions.postpone(plan.record,date:date,time:time);if future{try await store.editFuture(next,before:plan.record)}else{try await store.replace(next,expected:plan.record)};await self.changed(nil)}}
 func toggleSubtask(_ plan:PortablePlan,task:String,done:Bool)async{await perform{guard let store=self.store else{return};try await store.replace(PlanActions.subtask(plan.record,task:task,done:done),expected:plan.record);await self.changed(nil)}}
 func remember(_ text:String,cloud:Bool,before:WireRecord?=nil)async{await perform{guard let uid=self.account?.uid,let store=self.store else{throw RotamDataError.invalid("Önce Google hesabınla giriş yap.")};try await store.saveMemory(owner:uid,text:text,cloud:cloud,uid:before?.uid,expected:before);await self.changed("Hafızaya kaydedildi")}}
 func forget(_ record:WireRecord)async{await perform{guard let uid=self.account?.uid,let store=self.store else{return};try await store.forgetMemory(owner:uid,record:record);await self.changed("Bu bilgi unutuldu")}}
 func enableSync()async{await perform{guard let uid=self.account?.uid,let store=self.store else{throw RotamDataError.invalid("Önce Google hesabınla giriş yap.")};try await store.bind(uid);await self.configureSync();await self.sync()}}
 func pauseSync()async{await perform{
  try await self.store?.pauseSync();self.stopSyncSession();self.syncEnabled=false
  self.syncStatus="Otomatik eşitleme durdu. Kayıtların cihazında ve hesabında korunuyor."
 }}
 private func stopSyncSession(){
  syncGeneration=UUID();configuredSyncUID=nil
  syncTask?.cancel();syncTask=nil;retryTask?.cancel();retryTask=nil;needsSync=false
  cloudWatch?.remove();cloudWatch=nil;preferenceWatch?.remove();preferenceWatch=nil
  defaults.removeObject(forKey:"active-sync-uid");defaults.removeObject(forKey:"active-preferences-uid")
  preferencesEnabled=false
 }
 private func configureSync()async{
  let ticket=UUID();syncConfigurationTicket=ticket
  let uid=account?.uid,data=await store?.snapshot(),checkpoint=await preferenceStore?.snapshot()
  guard ticket==syncConfigurationTicket,uid==account?.uid else{return}
  guard let uid,let data,data.syncEnabled,data.boundUID==uid else{
   stopSyncSession()
   syncStatus=data?.boundUID != nil && data?.boundUID != uid ? "Bu cihazın kayıtları başka bir hesaba bağlı.":"Planların bu cihazda saklanıyor."
   return
  }
  let preferenceActive=checkpoint?.enabled==true && checkpoint?.uid==uid
  if configuredSyncUID==uid,cloudWatch != nil,preferencesEnabled==preferenceActive{requestSync();return}
  if configuredSyncUID != uid{retryAttempt=0;lastSyncedAt=nil}
  stopSyncSession();configuredSyncUID=uid;appliedRemoteRevision=data.baseline.revision
  defaults.set(uid,forKey:"active-sync-uid")
  let generation=syncGeneration
  cloudWatch=Firestore.firestore().document("users/\(uid)/sync/snapshot").addSnapshotListener(includeMetadataChanges:true){ @Sendable [weak self] snapshot,error in
   let revision=(snapshot?.data()?["revision"] as? NSNumber)?.int64Value ?? 0
   let fresh=snapshot.map{!$0.metadata.isFromCache && !$0.metadata.hasPendingWrites} ?? false
   let failed=error != nil
   Task{@MainActor [weak self] in
    guard let self,self.syncGeneration==generation,self.account?.uid==uid else{return}
    if failed{
     self.cloudWatch?.remove();self.cloudWatch=nil;self.syncIssue=true
     self.syncStatus="Bağlantı kesildi. Kayıtların korunuyor; otomatik yeniden bağlanılacak."
     self.scheduleSyncRetry()
    }else if fresh,revision != self.appliedRemoteRevision{self.requestSync()}
   }
  }
  if preferenceActive{
   preferencesEnabled=true;defaults.set(uid,forKey:"active-preferences-uid")
   preferenceWatch=Firestore.firestore().document("users/\(uid)/preferences/snapshot").addSnapshotListener{ @Sendable [weak self] snapshot,_ in
    let fresh=snapshot?.metadata.isFromCache==false && snapshot?.metadata.hasPendingWrites==false
    if fresh{Task{@MainActor [weak self] in guard self?.syncGeneration==generation else{return};await self?.syncPreferences()}}
   }
  }
  requestSync(immediate:true)
 }
 func requestSync(immediate:Bool=false){
  guard defaults.string(forKey:"active-sync-uid") != nil else{return}
  if syncing{needsSync=true;return}
  retryTask?.cancel();retryTask=nil
  syncTask?.cancel()
  syncTask=Task{@MainActor [weak self] in
   if !immediate{do{try await Task.sleep(for:.milliseconds(350))}catch{return}}
   guard let self,!Task.isCancelled else{return}
   self.syncTask=nil
   await self.sync()
  }
 }
 private func scheduleSyncRetry(){
  guard defaults.string(forKey:"active-sync-uid") != nil else{return}
  retryTask?.cancel();let generation=syncGeneration
  let delay=min(60,2 << min(retryAttempt,5));retryAttempt+=1
  retryTask=Task{@MainActor [weak self] in
   do{try await Task.sleep(for:.seconds(delay))}catch{return}
   guard let self,self.syncGeneration==generation else{return}
   self.retryTask=nil
   if self.cloudWatch==nil{await self.configureSync()}
   self.requestSync(immediate:true)
  }
 }
 func sync()async{
  if syncing{needsSync=true;return}
  guard let uid=account?.uid,let store,defaults.string(forKey:"active-sync-uid")==uid else{return}
  let generation=syncGeneration
  syncing=true;if syncIssue || lastSyncedAt==nil{syncStatus="Planların otomatik eşitleniyor…"}
  defer{syncing=false;if needsSync{needsSync=false;requestSync()}}
  do{
   let data=await store.snapshot();let before=await store.cloudRecords(owner:uid)
   let remote=try await gateway.read(uid:uid)
   guard generation==syncGeneration,account?.uid==uid else{return}
   guard remote.revision>=data.baseline.revision else{throw RotamDataError.invalid("Önceki bulut kopyası bulunamadı. Yerel kayıtlar korunarak eşitleme durdu.")}
   let merged=try await Task.detached(priority:.utility){try CoreValidator.merge(base:data.baseline.index(),local:SyncEnvelope(records:before).index(),remote:remote.index(),owner:uid)}.value
   guard generation==syncGeneration else{return}
   if !merged.conflicts.isEmpty{
    let cloud=Array(merged.choosingLocal(false).values),next=Array(merged.records.values)
    var checkpoint=merged.records
    for c in merged.conflicts{checkpoint[c.key]=c.base}
    if (try? CoreValidator.validate(cloud,owner:uid)) != nil,(try? CoreValidator.validate(next,owner:uid)) != nil{
     let revision=merged.choosingLocal(false) == (try remote.index()) ? remote.revision:try await gateway.write(uid:uid,expected:remote.revision,records:cloud)
     guard try await store.applyRemote(expected:before,incoming:next,baseline:SyncEnvelope(revision:revision,records:Array(checkpoint.values)),owner:uid)else{needsSync=true;return}
     if Set(before) != Set(next){await reload();await publishWidgets();await ReminderService.shared.reschedule()}
     if try SyncEnvelope(records:await store.cloudRecords(owner:uid)).index() != SyncEnvelope(records:next).index(){needsSync=true;return}
     appliedRemoteRevision=revision;lastSyncedAt=Date();syncIssue=false
     review=SyncReview(uid:uid,remoteRevision:revision,local:next,merged:merged,preferences:false)
    }else{review=SyncReview(uid:uid,remoteRevision:remote.revision,local:before,merged:merged,preferences:false)}
    syncStatus="Diğer kayıtlar eşitlendi. \(merged.conflicts.count) kayıt için seçim bekleniyor.";return
   }
   review=nil
   let next=Array(merged.records.values);let revision=merged.records == (try remote.index()) ? remote.revision:try await gateway.write(uid:uid,expected:remote.revision,records:next)
   let applied=try await store.applyRemote(expected:before,incoming:next,baseline:SyncEnvelope(revision:revision,records:next),owner:uid)
   if !applied{needsSync=true;syncStatus="Yeni yerel değişiklik korunuyor; tekrar eşitlenecek.";return}
   appliedRemoteRevision=revision;retryAttempt=0;syncIssue=false;lastSyncedAt=Date()
   let changed=Set(before) != Set(next)
   if changed{await reload();await publishWidgets();await ReminderService.shared.reschedule()}
   if syncStatus != "Planların güncel. Otomatik eşitleme açık."{syncStatus="Planların güncel. Otomatik eşitleme açık."}
   await syncPreferences()
  }catch{
   guard generation==syncGeneration else{return}
   syncIssue=true;syncStatus=friendly(error)
   if !(error is RotamDataError){syncStatus += " Otomatik yeniden denenecek.";scheduleSyncRetry()}
  }
 }
 func resolveSync(local:Bool,choices:[WireKey:Bool]?=nil,expected:[WireConflict]?=nil)async{
  guard let current=review,let store,account?.uid==current.uid else{return}
  if let expected,expected != current.merged.conflicts{error="Kayıtlar değişti. Güncel sürümleri yeniden seç.";return}
  if current.preferences{await resolvePreferences(current,local:local);return}
  await perform{
   let before=await store.cloudRecords(owner:current.uid)
   guard try SyncEnvelope(records:before).index()==SyncEnvelope(records:current.local).index()else{self.review=nil;self.requestSync();throw RotamDataError.invalid("Kayıtlar incelemeden sonra değişti. Güncel sürüm tekrar gösterilecek.")}
   let remote=try await self.gateway.read(uid:current.uid)
   guard remote.revision==current.remoteRevision else{self.review=nil;self.requestSync();throw RotamDataError.invalid("Diğer cihazın verisi değişti. Güncel hâlini yeniden incele.")}
   var selected=current.merged.choosingLocal(local)
   if let choices{selected=try current.merged.choosing(choices)}
   let chosen=Array(selected.values);try CoreValidator.validate(chosen,owner:current.uid)
   let revision=try await self.gateway.write(uid:current.uid,expected:remote.revision,records:chosen)
   guard try await store.applyRemote(expected:before,incoming:chosen,baseline:SyncEnvelope(revision:revision,records:chosen),owner:current.uid)else{throw RotamDataError.invalid("Yeni yerel değişiklik korunuyor. Yeniden eşitle.")}
   self.review=nil;await self.reload();await self.publishWidgets();await ReminderService.shared.reschedule();self.syncStatus="Planların güncel."
  }
 }
 func changed(_ message:String?,undoable:Bool=false,sound:Sfx = .toggle)async{
  await reload();requestSync();await publishWidgets();await ReminderService.shared.reschedule();WidgetCenter.shared.reloadAllTimelines();Feedback.shared.play(sound,prefValues)
  // Start the recovery deadline when the mutation is ready for undo, not while it is still busy.
  if let message{if !undoable{undoValue=nil;undoRoutineValue=nil};undoToast=undoable ? message:nil;toast=message}
 }
 func perform(allowLocked:Bool=false,_ action:@MainActor ()async throws->Void)async{guard allowLocked || datasetAccessible else{error="Bu cihazdaki kayıtlar bağlı hesabın için korunuyor.";return};if busy{return};busy=true;defer{busy=false};do{try await action()}catch is CancellationError{}catch{report(error)}}
 func report(_ error:Error){self.error=friendly(error)}
 func friendly(_ error:Error)->String{
  if error is RotamDataError{return error.localizedDescription}
  if (error as NSError).domain == "com.google.GIDSignIn",(error as NSError).code == -5{return "Google girişi iptal edildi. Planların bu cihazda korunuyor."}
  if (error as NSError).domain == AuthErrorDomain,(error as NSError).code == AuthErrorCode.keychainError.rawValue{return "Google kimliği cihazın anahtarlığına kaydedilemedi. Xcode’da Apple geliştirme takımı ve Keychain Sharing imzası tamamlanmalı. Planların korunuyor."}
  let text=(error.localizedDescription+" "+String(reflecting:error)).lowercased()
  if text.contains("high demand")||text.contains("httpresponsecode: 500")||text.contains("httpresponsecode: 503"){return "Rotam AI şu an yoğun. Biraz sonra yeniden deneyebilirsin; metnin burada korunuyor."}
  if text.contains("app check")||text.contains("attest"){return "Uygulama doğrulaması tamamlanamadı. Bu kurulumun güvenli bağlantısı kontrol edilmeli; yerel kayıtların korunuyor."}
  if text.contains("quota")||text.contains("429")||text.contains("resource_exhausted"){return "Hizmetin kullanım sınırına ulaşıldı. Bir süre sonra yeniden deneyebilirsin; kayıtların korunuyor."}
  if text.contains("permission")||text.contains("403"){return "Hizmet erişimi doğrulanamadı. Hesap ve uygulama bağlantısı kontrol edilmeli; yerel kayıtların korunuyor."}
  return "Bağlantı veya işlem tamamlanamadı. Yeniden deneyebilirsin. Yerel kayıtların korunuyor."
 }
 private func draftURL(_ owner:String?)->URL{directory.appendingPathComponent("draft-"+PlanActions.ownerHash((owner ?? "local-guest")+(conversationRoutine ? "|routine":""))+".json")}
 func setInput(_ value:String){inputGeneration+=1;input=String(value.prefix(5000));if !asking{pendingInput=""};saveDraft(owner:account?.uid)}
 private func saveDraft(owner:String?){
  guard draftWritable else{return}
  draftRevision+=1;let revision=draftRevision;let text=input,pending=pendingInput,url=draftURL(owner),conversation=try? JSONEncoder().encode(Array(messages.suffix(60)))
  Task{do{try await store?.saveDraft(url:url,input:text,pending:pending,revision:revision,conversation:conversation)}catch{report(error)}}
 }
 private func restoreDraft()async{
  guard let store else{return};let owner=account?.uid,generation=inputGeneration,channel=conversationRoutine
  do{let draft=try await store.loadDraft(url:draftURL(owner));guard !Task.isCancelled,account?.uid==owner,conversationRoutine==channel else{return};draftWritable=true;if inputGeneration==generation{
   if let data=draft.conversation{let restored=try JSONDecoder().decode([AiMessage].self,from:data);guard restored.count<=60,Set(restored.map(\.id)).count==restored.count,restored.allSatisfy({$0.text.utf16.count<=16000 && $0.plans.count<=20 && $0.memories.count<=5})else{throw RotamDataError.invalid("Özel taslak doğrulanamadı.")};for message in restored{for draft in message.plans{var graph=records.filter{$0.key != draft.plan.key};graph.append(draft.plan);try CoreValidator.validate(graph)}};messages=restored}
   input=draft.input.isEmpty ? draft.pending:draft.input;saveDraft(owner:owner)
  }else{saveDraft(owner:owner)}}
  catch{draftWritable=false;self.error="Önceki AI taslağı okunamadı. Dosya korundu; üzerine yazılmayacak. Yeni metin bu oturumda ekranda korunur. Uygulamayı yeniden açıp tekrar deneyebilirsin."}
 }
}


extension RotamModel {
 func send(routineMode: Bool = false) {
  guard datasetAccessible else{error="Bağlı hesabınla giriş yap.";return}
  let text=input.trimmingCharacters(in:.whitespacesAndNewlines)
  guard !text.isEmpty,!asking else{return}
  if !routineMode,let adjustment=try? PlanIntelligence.goalAdjustment(text,records:records){
   let drafts=adjustment.proposed.map{[AiPlanDraft(plan:$0,before:adjustment.before)]} ?? []
   messages.append(AiMessage(user:true,text:text));messages.append(AiMessage(user:false,text:adjustment.message,plans:drafts));input="";pendingInput="";saveDraft(owner:account?.uid);return
  }
  let local=LocalSearch.search(text,plans:plans)
  if !routineMode,let answer=local.answer,!local.needsAI{messages.append(AiMessage(user:true,text:text));messages.append(AiMessage(user:false,text:answer));input="";saveDraft(owner:account?.uid);return}
  guard let owner=account?.uid else{error="Rotam AI için Google hesabınla giriş yap. Elle plan eklemek için hesap gerekmez.";return}
  guard draftWritable else{error="AI taslağı güvenle saklanamadı. Metnin ekranda korunuyor; önce taslak dosyası hatasını çözmeliyiz.";return}
  if messages.last?.error==true,let last=messages.lastIndex(where:{$0.user}),messages[last].text==text{messages=Array(messages.prefix(last))}
  let pendingDrafts=messages.reversed().first(where:{$0.plans.contains(where:{!$0.saved})})?.plans.filter{!$0.saved} ?? []
  if pendingDrafts.count==1,pendingDrafts[0].before==nil,let revised=try? DraftFollowup.revise(text,previous:pendingDrafts[0].plan,today:PlanDates.key(Date())){
   for i in messages.indices{messages[i].plans.removeAll{!$0.saved}}
   messages.append(AiMessage(user:true,text:text));messages.append(AiMessage(user:false,text:"Taslağını güncelledim. Onayını bekliyor.",plans:[AiPlanDraft(plan:revised,before:nil)]));input="";pendingInput="";saveDraft(owner:owner);return
  }
  pendingInput=text;input="";saveDraft(owner:owner);messages.append(AiMessage(user:true,text:text));asking=true
  let from=(try? PlanDates.addDays(PlanDates.key(Date()),-1)) ?? selectedDay,through=(try? PlanDates.addDays(selectedDay,14)) ?? selectedDay
  let context=sharePlans ? plans.filter{($0.date>=from && $0.date<=through) || text.localizedCaseInsensitiveContains($0.title)}:[],memoryContext=useMemory ? memory:[],day=selectedDay
  let requestDraftRevision=draftRevision,requestDraftURL=draftURL(owner),requestDraftConversation=try? JSONEncoder().encode(Array(messages.suffix(60)))
  let conversation=messages.filter{!$0.error}.suffix(12).map{m in (m.user ? "Kullanıcı: ":"Rotam: ")+m.text+(m.user ? "":"\nKaydedilmemiş taslaklar (gerçek planId değildir): "+m.plans.filter{!$0.saved}.map{AiDraftParser.context($0.plan)}.joined(separator:"\n"))},existing=records
  requestTask=Task {
   defer{if !Task.isCancelled && account?.uid==owner{asking=false}}
   do{
    guard let store else{throw RotamDataError.invalid("Taslak deposu henüz hazır değil. Metnin korundu.")}
    try await store.saveDraft(url:requestDraftURL,input:"",pending:text,revision:requestDraftRevision,conversation:requestDraftConversation)
    let raw=try await gateway.ask(messages:conversation,plans:context,memories:memoryContext,owner:owner,day:day,routineMode:routineMode)
    try Task.checkCancellation();guard account?.uid==owner else{return}
    let parsed=try AiDraftParser.parse(raw,existing:sharePlans ? existing:[],memories:memoryContext,allowCompleted:messages.contains{$0.user && PlanIntelligence.retrospective($0.text)})
    messages.append(AiMessage(user:false,text:parsed.text,plans:try parsed.plans.map{proposal in AiPlanDraft(plan:proposal.before==nil ? try DraftFollowup.revise(text,previous:proposal.plan,today:PlanDates.key(Date())) ?? proposal.plan:proposal.plan,before:proposal.before)},memories:parsed.memories.map{AiMemoryDraft(text:$0.text,before:$0.before)}))
    pendingInput="";saveDraft(owner:owner)
   }catch is CancellationError{}catch{
    guard !Task.isCancelled, account?.uid==owner else{return}
    messages.append(AiMessage(user:false,text:friendly(error),error:true))
    if input.isEmpty{input=text};pendingInput="";saveDraft(owner:owner)
   }
  }
 }
 func nextExampleSeed()->Int{let next=defaults.integer(forKey:"example-seed")+1;defaults.set(next,forKey:"example-seed");return next}
 func prepareEntry(routine:Bool){
  if expandingQuickEntry{expandingQuickEntry=false;return}
  draftLoadTask?.cancel();draftWritable=true;conversationRoutine=routine;inputGeneration+=1;beginConversation()
 }
 func prepareQuickEntry(){prepareEntry(routine:false)}
 func awaitQuickEntry()async->Bool{await draftLoadTask?.value;return !Task.isCancelled && draftWritable && !conversationRoutine}
 func beginConversation(){
  cancelAi()
  messages=[]
  setInput("")
 }
 func cancelAi(){requestTask?.cancel();requestTask=nil;asking=false;if input.isEmpty{input=pendingInput};pendingInput="";saveDraft(owner:account?.uid)}
 func approveMessage(_ id:UUID)async {
  await perform {
   guard let index=self.messages.firstIndex(where:{$0.id==id}),let store=self.store else{return}
   let drafts=self.messages[index].plans.filter{!$0.saved}
   try await store.approve(drafts.map{PlanProposal(plan:$0.plan,before:$0.before)})
   for i in self.messages[index].plans.indices{self.messages[index].plans[i].saved=true}
   await self.changed(nil)
  }
 }
 func reviseDraft(message:UUID,draft:UUID,plan:WireRecord){
  guard let m=messages.firstIndex(where:{$0.id==message}),let p=messages[m].plans.firstIndex(where:{$0.id==draft}),!messages[m].plans[p].saved else{return}
  messages[m].plans[p].plan=plan
 }
 func approveMemory(message:UUID,draft:UUID,cloud:Bool)async {
  guard let m=messages.firstIndex(where:{$0.id==message}),let d=messages[m].memories.firstIndex(where:{$0.id==draft}),!messages[m].memories[d].saved else{return}
  let proposal=messages[m].memories[d]
  await perform {
   guard let owner=self.account?.uid,let store=self.store else{return}
   try await store.saveMemory(owner:owner,text:proposal.text,cloud:cloud,uid:proposal.before?.uid,expected:proposal.before)
   self.messages[m].memories[d].saved=true;await self.changed("Bilgi onayınla hatırlandı")
  }
 }
}


extension RotamModel {
 func enablePreferences()async{await perform{guard let uid=self.account?.uid,self.defaults.string(forKey:"active-sync-uid")==uid else{throw RotamDataError.invalid("Önce planlarını hesabına bağla ve eşitle.")};try await self.preferenceStore?.enable(uid);await self.configureSync();await self.syncPreferences()}}
 func pausePreferences()async{await perform{try await self.preferenceStore?.pause();self.preferencesEnabled=false;self.defaults.removeObject(forKey:"active-preferences-uid");self.preferenceWatch?.remove();self.preferenceWatch=nil;self.preferencesStatus="Tercih eşitleme durdu. Cihaz seçimlerin korundu."}}
 func syncPreferences()async{
  guard !profileSyncing,review==nil,let uid=account?.uid,defaults.string(forKey:"active-preferences-uid")==uid,let preferenceStore else{return}
  profileSyncing=true;defer{profileSyncing=false}
  do{
   let checkpoint=await preferenceStore.snapshot(),values=prefValues,local=try PortableSettings.encode(values),remote=try await gateway.read(uid:uid,preferences:true)
   guard remote.revision>=checkpoint.baseline.revision else{throw RotamDataError.invalid("Tercih bulut sürümü geriye gitti. Seçimlerin korundu.")}
   let merged=try ThreeWayMerge.merge(base:checkpoint.baseline.index(),local:SyncEnvelope(records:local).index(),remote:remote.index())
   if !merged.conflicts.isEmpty{review=SyncReview(uid:uid,remoteRevision:remote.revision,local:local,merged:merged,preferences:true);preferencesStatus="Tercih farkları onayını bekliyor.";return}
   let records=Array(merged.records.values),next=try PortableSettings.decode(records),revision=merged.records == (try remote.index()) ? remote.revision:try await gateway.write(uid:uid,expected:remote.revision,records:records,preferences:true)
   guard prefValues==values,account?.uid==uid,defaults.string(forKey:"active-preferences-uid")==uid else{preferencesStatus="Yeni yerel tercih korundu. Tekrar eşitle.";return}
   applyPreferences(next);try await preferenceStore.checkpoint(SyncEnvelope(revision:revision,records:records),uid:uid);preferencesStatus="Tercihlerin güncel."
  }catch{preferencesStatus=friendly(error)}
 }
 private func applyPreferences(_ values:[String:JSONValue]){
  guard values != prefValues else{return}
  prefValues=values
  for(k,v)in values{switch v{case .bool(let b):defaults.set(b,forKey:"portable-"+k);case .integer(let n):defaults.set(n,forKey:"portable-"+k);default:break}}
  Task{await ReminderService.shared.reschedule()}
 }
 private func resolvePreferences(_ current:SyncReview,local:Bool)async{
  await perform{
   guard self.account?.uid==current.uid,try SyncEnvelope(records:PortableSettings.encode(self.prefValues)).index()==SyncEnvelope(records:current.local).index()else{self.review=nil;throw RotamDataError.invalid("Tercihler incelemeden sonra değişti. Yeniden eşitle.")}
   let remote=try await self.gateway.read(uid:current.uid,preferences:true)
   guard remote.revision==current.remoteRevision else{self.review=nil;throw RotamDataError.invalid("Diğer cihazın tercihleri değişti. Yeniden eşitle.")}
   let rows=Array(current.merged.choosingLocal(local).values),values=try PortableSettings.decode(rows),before=self.prefValues
   let revision=try await self.gateway.write(uid:current.uid,expected:remote.revision,records:rows,preferences:true)
   guard self.prefValues==before,self.account?.uid==current.uid,self.defaults.string(forKey:"active-preferences-uid")==current.uid else{self.review=nil;throw RotamDataError.invalid("Yeni cihaz tercihi korundu. Yeniden eşitle.")}
   self.applyPreferences(values);try await self.preferenceStore?.checkpoint(SyncEnvelope(revision:revision,records:rows),uid:current.uid);self.review=nil;self.preferencesStatus="Tercihlerin güncel."
  }
 }
}


extension RotamModel {
 func setRoutinePaused(_ uid:String,paused:Bool)async{await perform{try await self.store?.pauseRoutine(uid,paused:paused);await self.changed(nil)}}
 func ensureRange(from:String,to:String)async{
  do{if try await store?.ensure(from:from,to:to)==true{await reload();requestSync();await publishWidgets();await ReminderService.shared.reschedule()}}catch{report(error)}
 }
}

extension RotamModel {
 func deleteRoutine(_ uid:String)async{await perform{guard let store=self.store else{return};let receipt=try await store.deleteRoutine(uid);self.undoRoutineValue=receipt;self.undoValue=nil;await self.changed("Rutin silindi",undoable:true,sound:.delete)}}
}

#if targetEnvironment(macCatalyst)
extension RotamModel {
 func deleteGoal(_ goal:WireRecord)async{await perform{try await self.store?.deleteGoal(goal);await self.changed("Hedef silindi",sound:.delete)}}
 func adjustGoal(_ goal:WireRecord,amount:Int)async{await perform{try await self.store?.adjustGoal(goal,amount:amount);await self.changed(nil)}}
 func saveDesktopGoal(_ goal: WireRecord, expected: WireRecord?) async -> Bool {
  guard let store, !busy else { return false }
  busy = true
  defer { busy = false }
  do {
   try await store.saveGoal(goal, expected: expected)
   await changed(nil)
   return true
  } catch {
   report(error)
   return false
  }
 }
}
#endif

extension RotamModel {
 func requiresGoalAmount(_ p:PortablePlan)->Bool{guard p.metadata["goalTracking"]?.boolean==true,let goal=records.first(where:{$0.kind == .goal && $0.uid==p.fields["goalUid"]?.string})else{return false};return p.metadata["goalStepUid"]==nil && GoalTracking.mode(goal) != "legacy" && GoalGraph.planUnit(p,goal) != "oturum"}
}
