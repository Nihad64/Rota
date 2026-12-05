import Foundation
/// Device-local delivery choices. They never change a plan's outcome or sync.
public struct ReminderDeliveryState:Codable,Equatable,Sendable {
 public let signature:String
 public var muted=false
 public var snoozeCount=0
 public var snoozeUntil:Date?
 public init(signature:String){self.signature=signature}
 public mutating func snooze(now:Date){
  guard snoozeCount<3 else{muted=true;snoozeUntil=nil;return}
  snoozeCount+=1;snoozeUntil=now.addingTimeInterval(1800)
 }
}
public struct ReminderEvent:Sendable,Identifiable {
 public var id:String{planID+"|"+signature+"|"+key}
 public let planID:String;public let signature:String;public let key:String;public var at:Date;public let custom:Bool
}
public enum ReminderRules {
 public static func events(_ plans:[PortablePlan],settings:[String:JSONValue],now:Date=Date(),delivery:[String:ReminderDeliveryState]=[:])throws->[ReminderEvent] {
  try PortableSettings.validate(settings);guard settings["reminders"]?.boolean==true else{return []}
  var calendar=Calendar(identifier:.gregorian);calendar.timeZone = .current
  func quiet(_ date:Date)->Date{date}
  var events:[ReminderEvent]=[]
  for p in plans where !p.deleted && !p.completed && !p.skipped && !PlanActions.started(p) {
   let mode=p.metadata["reminderMode"]?.string ?? (p.fields["reminderEnabled"]?.boolean==true ? "custom":"off")
   if mode=="off"{continue}
   let signature=PlanActions.reminderSignature(p)
   if let local=delivery[p.id],local.signature==signature{
    if local.muted{continue}
    if let until=local.snoozeUntil,until>now{
     events.append(ReminderEvent(planID:p.id,signature:signature,key:"snooze\(local.snoozeCount)",at:quiet(until),custom:true));continue
    }
   }
   let start=try p.start.map{try PlanDates.instant(day:p.date,time:$0)},end=try p.end.map{try PlanDates.instant(day:p.endDate,time:$0)}
   let slots=RoutineSlots.times(p)
   if !slots.isEmpty{
    for time in slots where !RoutineSlots.checked(p,time){let at=try PlanDates.instant(day:p.date,time:time);if at>now{events.append(ReminderEvent(planID:p.id,signature:signature,key:"slot:\(time)",at:at,custom:true))}}
    continue
   }
   if mode=="custom"{
    let base:Date?
    if let t=p.fields["reminderTime"]?.string{base=try PlanDates.instant(day:p.date,time:t)}
    else if p.fields["remindAtEnd"]?.boolean==true{base=end}else{base=start}
    if let base{let at=quiet(p.fields["reminderTime"]?.string != nil ? base:base.addingTimeInterval(-Double(p.fields["reminderMinutes"]?.integer ?? 15)*60));if at>now{events.append(ReminderEvent(planID:p.id,signature:signature,key:"custom",at:at,custom:true))}}
    continue
   }
   // Untimed automatic plans get no alarm of their own; ReminderRules.digests gathers them.
   guard let at=start ?? end else{continue}
   if at>now{events.append(ReminderEvent(planID:p.id,signature:signature,key:"time",at:at,custom:false))}
  }
  let accepted=events.sorted{$0.at<$1.at}
  return Array(accepted.prefix(60))
 }

 /// Calm daily check-ins: morning, midday and evening. A slot with nothing pending is skipped.
 public enum DigestSlot:String,CaseIterable,Sendable{case morning,midday,evening
  public var time:String{switch self{case .morning:"09:00";case .midday:"14:00";case .evening:"20:30"}}
 }
 public struct DigestEvent:Sendable,Identifiable{
  public var id:String{day+"|"+slot.rawValue}
  public let day:String;public let slot:DigestSlot;public let at:Date;public let title:String;public let body:String;public let planIDs:[String]
 }
 public static func untimed(_ p:PortablePlan)->Bool{
  let mode=p.metadata["reminderMode"]?.string ?? (p.fields["reminderEnabled"]?.boolean==true ? "custom":"off")
  return mode=="auto" && !p.deleted && !p.completed && !p.skipped && !PlanActions.started(p) && RoutineSlots.times(p).isEmpty && p.start==nil && p.end==nil
 }
 public static func digestText(_ slot:DigestSlot,titles:[String])->(String,String){
  let n=titles.count,names=titles.prefix(4).joined(separator:" · ")+(n>4 ? " · +\(n-4)":"")
  switch slot{
  case .morning:return (n==1 ? "Bugün: \(titles[0])":"Bugün için \(n) planın var", n==1 ? "Gün içinde sana uygun bir an seç.":"\(names)\nGün içinde sana uygun anları seç.")
  case .midday:return (n==1 ? "\(titles[0]) hâlâ bekliyor":"\(n) plan hâlâ bekliyor", n==1 ? "Kısa bir mola iyi bir fırsat olabilir.":"\(names)\nKısa bir mola iyi bir fırsat olabilir.")
  case .evening:return ("Günü kapatmadan", n==1 ? "\(titles[0]) · Tamamladıysan işaretleyebilirsin.":"\(names)\nTamamladıklarını işaretleyebilirsin.")
  }
 }
 public static func digests(_ plans:[PortablePlan],settings:[String:JSONValue],now:Date=Date(),days:Int=2)throws->[DigestEvent]{
  try PortableSettings.validate(settings);guard settings["reminders"]?.boolean==true else{return []}
  var calendar=Calendar(identifier:.gregorian);calendar.timeZone = .current
  var out:[DigestEvent]=[]
  for offset in 0..<days{
   guard let date=calendar.date(byAdding:.day,value:offset,to:now)else{continue}
   let c=calendar.dateComponents([.year,.month,.day],from:date),day=String(format:"%04d-%02d-%02d",c.year!,c.month!,c.day!)
   let open=plans.filter{$0.date==day && untimed($0)}
   if open.isEmpty{continue}
   for slot in DigestSlot.allCases{
    let at=try PlanDates.instant(day:day,time:slot.time);guard at>now else{continue}
    let text=digestText(slot,titles:open.map(\.title))
    out.append(DigestEvent(day:day,slot:slot,at:at,title:text.0,body:text.1,planIDs:open.map(\.id)))
   }
  }
  return out
 }
}
