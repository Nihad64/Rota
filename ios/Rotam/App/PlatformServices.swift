import SwiftUI
import UserNotifications
import AVFoundation
import AudioToolbox
@preconcurrency import Speech

@MainActor final class ReminderService:NSObject,UNUserNotificationCenterDelegate {
 static let shared=ReminderService()
 weak var model:RotamModel?
 var openPlan:((String)->Void)?
 private var rescheduling=false
 private var needsReschedule=false
 private var delivery:[String:ReminderDeliveryState]{
  get{guard let data=UserDefaults.standard.data(forKey:"reminder-delivery-v1")else{return [:]};return (try? JSONDecoder().decode([String:ReminderDeliveryState].self,from:data)) ?? [:]}
  set{if let data=try? JSONEncoder().encode(newValue){UserDefaults.standard.set(data,forKey:"reminder-delivery-v1")}}
 }
 func configure(_ model:RotamModel){
  self.model=model;let center=UNUserNotificationCenter.current();center.delegate=self
  center.setNotificationCategories([UNNotificationCategory(identifier:"rotam-slot",actions:[UNNotificationAction(identifier:"done",title:"İşaretle"),UNNotificationAction(identifier:"snooze",title:"30 dakika sonra")],intentIdentifiers:[],options:.customDismissAction),UNNotificationCategory(identifier:"rotam-plan",actions:[UNNotificationAction(identifier:"started",title:"Başladım"),UNNotificationAction(identifier:"done",title:"Tamamladım"),UNNotificationAction(identifier:"snooze",title:"30 dakika sonra")],intentIdentifiers:[],options:.customDismissAction)])
 }
 func request()async->Bool{do{return try await UNUserNotificationCenter.current().requestAuthorization(options:[.alert,.sound,.badge])}catch{model?.report(error);return false}}
 func reschedule()async {
  needsReschedule=true;guard !rescheduling else{return}
  rescheduling=true;defer{rescheduling=false}
  while needsReschedule{needsReschedule=false;await applySchedule()}
 }
 private func applySchedule()async {
  guard let model else{return}
  do{
   let center=UNUserNotificationCenter.current()
   if !model.datasetAccessible{center.removeAllPendingNotificationRequests();center.removeAllDeliveredNotifications();return}
   let settings=await center.notificationSettings()
   guard settings.authorizationStatus == .authorized||settings.authorizationStatus == .provisional else{return}
   let events=try ReminderRules.events(model.plans,settings:model.prefValues,delivery:delivery)
   let old=await center.pendingNotificationRequests();center.removePendingNotificationRequests(withIdentifiers:old.filter{$0.identifier.hasPrefix("rotam|")}.map(\.identifier))
   for event in events{
    guard let plan=model.plans.first(where:{$0.id==event.planID})else{continue}
    let content=UNMutableNotificationContent();content.title=plan.title;content.body=["after","last","checkin"].contains(event.key) ? "Yapabildin mi? Yanıtını bekliyor; yapılmadı sayılmadı.":event.key=="before" ? "\(plan.scheduleLabel) · Hazırlanmak için küçük bir adım.":"Zamanı geldi. Hazırsan başlayalım."
    content.categoryIdentifier=event.key.hasPrefix("slot:") ? "rotam-slot":"rotam-plan";content.sound = .default
    content.userInfo=["uid":plan.id,"signature":event.signature,"event":event.key]
    let trigger=UNCalendarNotificationTrigger(dateMatching:Calendar.current.dateComponents([.year,.month,.day,.hour,.minute,.second],from:event.at),repeats:false)
    try await center.add(UNNotificationRequest(identifier:"rotam|"+PlanActions.ownerHash(event.id),content:content,trigger:trigger))
   }
   for digest in try ReminderRules.digests(model.plans,settings:model.prefValues){
    let content=UNMutableNotificationContent();content.title=digest.title;content.body=digest.body;content.sound = .default;content.threadIdentifier="rotam-digest"
    let trigger=UNCalendarNotificationTrigger(dateMatching:Calendar.current.dateComponents([.year,.month,.day,.hour,.minute],from:digest.at),repeats:false)
    try await center.add(UNNotificationRequest(identifier:"rotam|digest|"+digest.id,content:content,trigger:trigger))
   }
  }catch{model.report(error)}
 }
 nonisolated func userNotificationCenter(_ center:UNUserNotificationCenter,didReceive response:UNNotificationResponse)async{
  let info=response.notification.request.content.userInfo,uid=info["uid"] as? String,signature=info["signature"] as? String,action=response.actionIdentifier
  await handle(uid:uid,signature:signature,action:action,event:info["event"] as? String ?? "")
 }
 private func handle(uid:String?,signature:String?,action:String,event:String)async{
  guard let uid,let model,let p=model.plans.first(where:{$0.id==uid}),signature==PlanActions.reminderSignature(p),!p.completed,!p.skipped else{return}
  if action==UNNotificationDefaultActionIdentifier{openPlan?(uid);return}
  if action=="done"{if event.hasPrefix("slot:"){_ = await model.goalAction{try await $0.routineSlot(p.record,time:String(event.dropFirst(5)),done:true)}}else if model.requiresGoalAmount(p){openPlan?(uid)}else{await model.outcome(p,"COMPLETED")}}
  else if action=="started"{await model.perform{try await model.store?.replace(PlanActions.markStarted(p),expected:p.record);await model.reload()}}
  else if action=="snooze"||action==UNNotificationDismissActionIdentifier{
   let current=PlanActions.reminderSignature(p)
   var states=delivery,local=states[uid].flatMap{$0.signature==current ? $0:nil} ?? ReminderDeliveryState(signature:current)
   if action=="snooze"{local.snooze(now:Date())}else if !event.hasPrefix("slot:"){local.muted=true;local.snoozeUntil=nil}
   states[uid]=local;delivery=states
  }
  await reschedule()
 }
 nonisolated func userNotificationCenter(_ center:UNUserNotificationCenter,willPresent notification:UNNotification)async->UNNotificationPresentationOptions{[.banner,.sound]}
}

// SpeechInput lives in SpeechInput.swift so audio callbacks stay outside UI isolation.
