import Foundation
/// Prepared off the UI actor alongside PlanPresentation. Window resizing never rebuilds the ledger.
public struct GoalSnapshot:Sendable {
 public let goal:WireRecord
 public let steps:[WireRecord]
 public let logs:[WireRecord]
 public let completedSteps:Set<String>
 public let next:WireRecord?
 public let progress:Double
 public let target:Double
 public let summary:String
 public let plans:[PortablePlan]
 public let eligible:[WireRecord]
 public let details:[String:JSONValue]
 public let children:[String]
 public let available:Bool
 public let completed:Bool
 public let stateLabel:String
 public let stepFields:[String:[String:JSONValue]]
 public init(_ goal:WireRecord,records:[WireRecord],plans:[PortablePlan],today:String){
  available=GoalGraph.available(goal,records);details=GoalTracking.details(goal);children=GoalGraph.children(goal,records).map(\.uid);completed=GoalGraph.completed(goal,records);stateLabel=GoalGraph.stateLabel(goal,records)
  self.goal=goal;steps=GoalTracking.steps(goal,records);logs=GoalTracking.logs(goal,records)
  let completed=Set(steps.filter{GoalTracking.done($0,records)}.map(\.uid));completedSteps=completed;next=GoalTracking.mode(goal)=="steps" ? GoalGraph.next(goal,records):nil
  eligible=steps.filter{!GoalTracking.done($0,records)&&GoalGraph.eligible($0,records)};stepFields=Dictionary(uniqueKeysWithValues:steps.map{($0.uid,(try? $0.fields()) ?? [:])})
  progress=(try? GoalTracking.progress(goal,records,today:today)) ?? 0;target=GoalTracking.target(goal,records)
  summary = !children.isEmpty && steps.isEmpty ? "\(GoalGraph.children(goal,records).filter{GoalGraph.completed($0,records)}.count) / \(children.count) alt hedef":target==0 ? "İlk adım bekliyor":"\(GoalTracking.number(progress)) / \(GoalTracking.number(target)) \(GoalTracking.unit(goal))"
  self.plans=plans.filter{GoalGraph.linked($0,goal)}
 }
}
public struct GoalPresentation:Sendable {
 public let goals:[WireRecord]
 public let byUID:[String:GoalSnapshot]
 public let amounts:[String:Double]
 public let day:String
 public init(records:[WireRecord]=[],plans:[PortablePlan]=[],today:String=PlanDates.key(Date())){
  day=today
  goals=records.filter{$0.kind == .goal && GoalTracking.state($0) != "deleted"}.sorted{let a=GoalTracking.state($0)=="archived",b=GoalTracking.state($1)=="archived";return a==b ? $0.uid<$1.uid:!a}
  byUID=Dictionary(uniqueKeysWithValues:goals.map{($0.uid,GoalSnapshot($0,records:records,plans:plans,today:today))})
  var totals:[String:Double]=[:]
  for r in records where r.kind == .goalLog && GoalTracking.live(r) && (try? r.fields()["sourceLogUid"])==nil{if let f=try? r.fields(),let uid=f["planUid"]?.string{totals[uid,default:0]+=GoalTracking.numeric(f["amount"])}}
  amounts=totals
 }
}
