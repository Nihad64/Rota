import Foundation

/// Built only when records change; resizing and unrelated UI state never decode JSON.
public struct PlanPresentation:Sendable {
 public let plans:[PortablePlan]
 public let independent:[PortablePlan]
 public private(set) var today:[PortablePlan]=[]
 public private(set) var pending:[PortablePlan]=[]
 public init(records:[WireRecord]=[],now:Date=Date()){
  let today=PlanDates.key(now)
  let resting=Set(records.filter{$0.kind == .goal && GoalTracking.mode($0)=="amount" && (GoalTracking.state($0) != "active" || ((try? GoalTracking.progress($0,records,today:today)) ?? 0)>=GoalTracking.target($0,records))}.map(\.uid))
  plans=records.filter{$0.kind == .plan}.compactMap{try? PortablePlan($0)}.filter{p in !p.deleted && (!resting.contains(p.fields["goalUid"]?.string ?? "") || p.metadata["goalDaily"]?.boolean != true || p.date<=today || p.completed || p.skipped || GoalTracking.amount(p.id,records)>0)}.sorted{
   ($0.date,$0.start ?? $0.end ?? "99:99",$0.fields["createdAt"]?.integer ?? 0,$0.id)<($1.date,$1.start ?? $1.end ?? "99:99",$1.fields["createdAt"]?.integer ?? 0,$1.id)
  }
  independent=plans.filter{$0.seriesUID==nil && $0.metadata["goalEntry"]==nil}
  refresh(now:now)
 }
 @discardableResult public mutating func refresh(now:Date)->Bool{
  let day=PlanDates.key(now),nextToday=plans.filter{$0.date<=day && $0.endDate>=day},nextPending=plans.filter{$0.awaiting(now:now)}
  let changed=nextToday.map(\.id) != today.map(\.id) || nextPending.map(\.id) != pending.map(\.id)
  today=nextToday;pending=nextPending;return changed
 }
}
