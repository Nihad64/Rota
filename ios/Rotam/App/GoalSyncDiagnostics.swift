#if DEBUG
import Foundation
/// Explicit opt-in acceptance test. Only these synthetic IDs are ever mutated.
@MainActor enum GoalSyncDiagnostics {
 static let root="verification-goal-20261126-3f725",child=root+"-child",step=root+"-step",thirteen=root+"-thirteen"
 static func run(_ model:RotamModel)async{
  var passed=false
  do{
   guard model.syncEnabled,let store=model.store,await wait(model,{model.lastSyncedAt != nil},seconds:25)else{throw RotamDataError.invalid("Önce eşitleme hazır olmalı.")}
   if model.records.contains(where:{$0.uid==root}){await cleanup(model);print("GOAL_SYNC previousRunRepaired=true");fflush(stdout)}
   let g=try WireRecord(kind:.goal,fields:["uid":.string(root),"title":.string("Doğrulama · kitap"),"period":.string("weekly"),"targetCount":.integer(240),"currentCount":.integer(0),"category":.string("kisisel"),"isCompleted":.bool(false),"dueDate":.string(PlanDates.key(Date())),"details":.object(["mode":.string("amount"),"unit":.string("sayfa")])])
   let c=try WireRecord(kind:.goal,fields:["uid":.string(child),"title":.string("Doğrulama · hazırlık"),"period":.string("weekly"),"targetCount":.integer(1),"currentCount":.integer(0),"category":.string("kisisel"),"isCompleted":.bool(false),"dueDate":.string(PlanDates.key(Date())),"details":.object(["mode":.string("steps"),"unit":.string("adım"),"parentUid":.string(root)])])
   let s=try WireRecord(kind:.goalStep,fields:["uid":.string(step),"goalUid":.string(child),"title":.string("Doğrulama adımı"),"position":.integer(0)])
   try await store.replaceMany([g,c,s]);let pid=try await store.scheduleGoal(g,step:nil,title:"Doğrulama · 20 sayfa",quantity:20);await model.changed(nil)
   print("GOAL_SYNC published=true");fflush(stdout)
   guard await wait(model,{progress(model)==7},seconds:100)else{throw RotamDataError.invalid("Telefon katkısı gelmedi.")}
   guard let plan=model.records.first(where:{$0.uid==pid})else{throw RotamDataError.invalid("Test planı bulunamadı.")}
   try await store.recordGoal(model.records.first{$0.kind == .goal && $0.uid==root} ?? g,amount:13,plan:plan,uid:thirteen);await model.changed(nil)
   print("GOAL_SYNC androidSevenObserved=true nativeThirteenAdded=true");fflush(stdout)
   guard await wait(model,{progress(model)==7 && model.records.contains{$0.uid==thirteen && !GoalTracking.live($0)}},seconds:100)else{throw RotamDataError.invalid("Telefondaki geri alma gelmedi.")}
   passed=true
  }catch{print("GOAL_SYNC valid=false reason=\(error is RotamDataError ? error.localizedDescription:"connection")");fflush(stdout)}
  await cleanup(model)
  print("GOAL_SYNC valid=\(passed)");fflush(stdout);exit(passed ? 0:1)
 }
 static func progress(_ model:RotamModel)->Double{guard let g=model.records.first(where:{$0.kind == .goal && $0.uid==root})else{return -1};return (try? GoalTracking.progress(g,model.records)) ?? -1}
 private static func cleanup(_ model:RotamModel)async{
  guard let store=model.store else{return};let original=await store.all();var updates:[WireRecord]=[]
  for row in original{
   guard let f=try? row.fields()else{continue}
   if row.kind == .goal && [root,child].contains(row.uid){var d=GoalTracking.details(row);d["state"] = .string("deleted");if let r=try? row.changing(["details":.object(d),"category":f["category"] ?? .string("kisisel"),"isCompleted":f["isCompleted"] ?? .bool(false)]){updates.append(r)}}
   else if row.kind == .goalStep && row.uid==step{if let r=try? row.changing(["deleted":.bool(true)]){updates.append(r)}}
   else if row.kind == .goalLog && f["goalUid"]?.string==root{if let r=try? row.changing(["reversed":.bool(true)]){updates.append(r)}}
   else if row.kind == .plan && f["goalUid"]?.string==root{if let r=try? row.changing(["isDeleted":.bool(true)]){updates.append(r)}}
  }
  do{try await store.replaceMany(GoalTracking.projected(original.filter{r in !updates.contains{$0.key==r.key}}+updates),expected:original);await model.changed(nil)
   let cleaned=await wait(model,{!model.syncIssue},seconds:10);_ = cleaned
   for _ in 0..<150{let baseline=await store.snapshot().baseline.records;if baseline.contains(where:{$0.uid==root && GoalTracking.state($0)=="deleted"}){print("GOAL_SYNC cleanupSynced=true");fflush(stdout);return};try? await Task.sleep(for:.milliseconds(200))}
  }catch{}
  print("GOAL_SYNC cleanupSynced=false");fflush(stdout)
 }
 private static func wait(_ model:RotamModel,_ condition:()->Bool,seconds:TimeInterval)async->Bool{let end=Date().addingTimeInterval(seconds);while Date()<end{if condition(){return true};if model.review != nil{return false};try? await Task.sleep(for:.milliseconds(200))};return false}
}
#endif
