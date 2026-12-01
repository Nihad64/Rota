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
   let at=try start ?? end ?? PlanDates.instant(day:p.date,time:"19:00")
   if at>now{events.append(ReminderEvent(planID:p.id,signature:signature,key:start==nil && end==nil ? "checkin":"time",at:at,custom:false))}
  }
  let accepted=events.sorted{$0.at<$1.at}
  return Array(accepted.prefix(60))
 }
}
