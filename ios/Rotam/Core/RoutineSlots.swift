import Foundation
public enum RoutineSlots {
 public static func times(_ p:PortablePlan)->[String]{Array(Set(p.metadata["routineTimes"]?.items?.compactMap(\.string) ?? [])).sorted()}
 public static func checked(_ p:PortablePlan,_ time:String)->Bool{p.metadata["routineChecks"]?.fields?[time]?.boolean==true}
 public static func change(_ p:PortablePlan,time:String,done:Bool)throws->WireRecord{
  let times=times(p);guard times.contains(time)else{throw RotamDataError.invalid("Rutinin saati değişmiş.")}
  var m=p.metadata,checks=m["routineChecks"]?.fields ?? [:];checks[time] = .bool(done);m["routineChecks"] = .object(checks)
  let n=times.filter{checks[$0]?.boolean==true}.count,status=n==times.count ? "COMPLETED":n>0 ? "PARTIAL":"UNKNOWN"
  m["outcome"] = .string(status);m["completedAmount"] = .integer(Int64(n));m["targetAmount"] = .integer(Int64(times.count))
  return try p.record.changing(["extraData":.string(JSONValue.object(m).canonical()),"isCompleted":.bool(n==times.count),"isSkipped":.bool(false)])
 }
}
extension RecordStore {
 public func routineSlot(_ expected:WireRecord,time:String,done:Bool)throws{
  let original=all();guard original.contains(expected)else{throw RotamDataError.invalid("Rutin değişti. Güncel kartı aç.")}
  let p=try PortablePlan(expected);guard p.date<=PlanDates.key(Date())else{throw RotamDataError.invalid("Gelecek oturumlar tamamlanamaz.")}
  let next=try RoutineSlots.change(p,time:time,done:done)
  if try PortablePlan(next).completed{try trackedOutcome(expected,status:"COMPLETED");let latest=all().first{$0.key==expected.key} ?? expected;var m=try PortablePlan(latest).metadata;m["routineChecks"] = try PortablePlan(next).metadata["routineChecks"];try replace(latest.changing(["extraData":.string(JSONValue.object(m).canonical())]),expected:latest)}
  else{if p.completed{try trackedOutcome(expected,status:"UNKNOWN")};try replace(next)}
 }
}
