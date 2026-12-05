import Foundation
import CryptoKit

/// Uses the same period boundaries and agenda identity as Android GoalAgenda.
public enum GoalAgenda {
 private static var calendar:Calendar {var c=Calendar(identifier:.gregorian);c.timeZone=TimeZone(secondsFromGMT:0)!;return c}
 private static func shift(_ date:Date,period:String,by n:Int)->Date {
  calendar.date(byAdding:period == "daily" ? .day:period == "weekly" ? .weekOfYear:period == "monthly" ? .month:.year,value:n,to:date)!
 }
 public static func periodEnd(_ goal:WireRecord,day:String)throws->String {
  let f=try goal.fields(),period=f["period"]?.string ?? "daily"
  if period=="daily"{_ = try PlanDates.day(day);return day}
  let anchor=try PlanDates.day(f["dueDate"]?.string ?? ""),date=try PlanDates.day(day)
  if date<=anchor{return PlanDates.key(anchor,local:false)}
  let n:Int
  if period=="weekly"{n=Int(date.timeIntervalSince(anchor)/604800)}
  else{n=calendar.dateComponents([period=="monthly" ? .month:.year],from:anchor,to:date).value(for:period=="monthly" ? .month:.year) ?? 0}
  let candidate=shift(anchor,period:period,by:n)
  return PlanDates.key(candidate<date ? shift(anchor,period:period,by:n+1):candidate,local:false)
 }
 public static func isEntry(_ p:PortablePlan)->Bool {let marker=p.metadata["goalEntry"]?.string;return marker==p.id||marker==p.date}
 public static func progress(_ goal:WireRecord,plans:[PortablePlan],today:String)throws->Int {
  let f=try goal.fields(),end=try periodEnd(goal,day:today),period=f["period"]?.string ?? "daily"
  let first=try PlanDates.addDays(PlanDates.key(shift(PlanDates.day(end),period:period,by:-1),local:false),1)
  let completed=plans.filter{!$0.deleted&&$0.fields["goalUid"]?.string==goal.uid&&$0.completed&&$0.date>=first&&$0.date<=today}
  let target=Int(f["targetCount"]?.integer ?? 1)
  if completed.contains(where:isEntry){return target}
  let manual=f["dueDate"]?.string==end ? Int(f["currentCount"]?.integer ?? 0):0
  return min(target,manual+completed.count)
 }
 public static func entryUID(goal:String,day:String)->String {
  var bytes=Array(Insecure.MD5.hash(data:Data("rotam-goal/\(goal)/\(day)".utf8)))
  bytes[6]=(bytes[6]&0x0f)|0x30;bytes[8]=(bytes[8]&0x3f)|0x80
  let h=bytes.map{String(format:"%02x",$0)}.joined()
  return "\(h.prefix(8))-\(h.dropFirst(8).prefix(4))-\(h.dropFirst(12).prefix(4))-\(h.dropFirst(16).prefix(4))-\(h.suffix(12))"
 }
 public static func updates(_ records:[WireRecord],today:String,through:String)throws->[WireRecord] {
  let end=min(through,try PlanDates.addDays(today,14));if end<today{return []}
  let plans=try records.filter{$0.kind == .plan}.map(PortablePlan.init),known=Dictionary(uniqueKeysWithValues:plans.map{($0.id,$0)})
  var updates:[WireRecord]=[]
  for goal in records where goal.kind == .goal {
   if GoalTracking.mode(goal) != "legacy" || GoalTracking.state(goal) != "active"{continue}
   let f=try goal.fields(),linked=plans.filter{$0.fields["goalUid"]?.string==goal.uid && !isEntry($0)}
   var day=today
   while day<=end {
    let uid=entryUID(goal:goal.uid,day:day),scheduled=try day==periodEnd(goal,day:day)
    let covered=linked.contains{!$0.deleted&&$0.date<=day&&$0.endDate>=day}
    let manualDone=try scheduled&&progress(goal,plans:linked,today:day)>=Int(f["targetCount"]?.integer ?? 1)
    let visible=scheduled && !covered && !manualDone
    if let old=known[uid] {
     if !old.completed && !old.skipped && old.date==day {
      if !visible && !old.deleted{updates.append(try old.changingMetadata(["agendaHidden":.bool(true)]).changing(["isDeleted":.bool(true)]))}
      else if visible && old.deleted && old.metadata["agendaHidden"]?.boolean==true{var meta=old.metadata;meta.removeValue(forKey:"agendaHidden");updates.append(try old.record.changing(["isDeleted":.bool(false),"extraData":.string(JSONValue.object(meta).canonical())]))}
     }
    }else if visible {
     let p=try PortablePlan.make(title:f["title"]?.string ?? "Hedef",date:day,category:f["category"]?.string ?? "kisisel",uid:uid,createdAt:0)
     updates.append(try p.changing(["goalUid":.string(goal.uid),"extraData":.string(JSONValue.object(["goalEntry":.string(uid),"reminderMode":.string("auto")]).canonical())]))
    }
    day=try PlanDates.addDays(day,1)
   }
  }
  return updates
 }
}
extension RecordStore {
 @discardableResult public func ensureGoals(today:String=PlanDates.key(Date()),through:String?=nil)throws->Bool {
  let original=all(),updates=try GoalAgenda.updates(original,today:today,through:through ?? PlanDates.addDays(today,14))
  if updates.isEmpty{return false};try replaceMany(updates,expected:original);return true
 }
 public func adjustGoal(_ expected:WireRecord,amount:Int,today:String=PlanDates.key(Date()))throws {
  let original=all();guard original.first(where:{$0.key==expected.key})==expected else{throw RotamDataError.invalid("Hedef değişti. Güncel ilerlemeyi kontrol et.")}
  let f=try expected.fields(),plans=try original.filter{$0.kind == .plan}.map(PortablePlan.init)
  let current=try GoalAgenda.progress(expected,plans:plans,today:today),target=Int(f["targetCount"]?.integer ?? 1),end=try GoalAgenda.periodEnd(expected,day:today)
  let desired=max(0,min(target,current+amount))
  // Convert the chosen total back to the manual component without counting linked plans twice.
  let zero=try expected.changing(["currentCount":.integer(0),"dueDate":.string(end)])
  let linked=try GoalAgenda.progress(zero,plans:plans.filter{!GoalAgenda.isEntry($0)},today:today)
  var changes=[try expected.changing(["currentCount":.integer(Int64(max(0,desired-linked))),"dueDate":.string(end),"isCompleted":.bool(desired>=target)])]
  if amount<0 {
   for p in plans where p.fields["goalUid"]?.string==expected.uid && p.completed && GoalAgenda.isEntry(p) && p.date<=today {
    guard try GoalAgenda.periodEnd(expected,day:p.date)==end else{continue}
    changes.append(try PlanActions.outcome(p.record,status:"UNKNOWN"))
   }
  }
  try replaceMany(changes,expected:original);try ensureGoals(today:today)
 }
}
