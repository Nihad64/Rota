import Foundation
import CryptoKit

/// Shared schema 5: steps and contributions are individual records, never inferred from titles.
public enum GoalTracking {
 public static func details(_ g:WireRecord)->[String:JSONValue]{(try? g.fields()["details"]?.fields) ?? [:]}
 public static func mode(_ g:WireRecord)->String{details(g)["mode"]?.string ?? "legacy"}
 public static func state(_ g:WireRecord)->String{details(g)["state"]?.string ?? "active"}
 public static func unit(_ g:WireRecord)->String{mode(g)=="steps" ? "adım":details(g)["unit"]?.string ?? "oturum"}
 public static func live(_ r:WireRecord)->Bool{let f=(try? r.fields()) ?? [:];return f["reversed"]?.boolean != true && f["deleted"]?.boolean != true}
 public static func related(_ g:WireRecord,_ records:[WireRecord])->[WireRecord]{records.filter{(try? $0.fields()["goalUid"]?.string)==g.uid}}
 public static func steps(_ g:WireRecord,_ records:[WireRecord])->[WireRecord]{related(g,records).filter{$0.kind == .goalStep && live($0)}.sorted{let a=(try? $0.fields()["position"]?.integer) ?? 0,b=(try? $1.fields()["position"]?.integer) ?? 0;return a==b ? $0.uid<$1.uid:a<b}}
 public static func logs(_ g:WireRecord,_ records:[WireRecord])->[WireRecord]{related(g,records).filter{$0.kind == .goalLog}.sorted{let a=(try? $0.fields()) ?? [:],b=(try? $1.fields()) ?? [:];let x=a["date"]?.string ?? "",y=b["date"]?.string ?? "";if x != y{return x>y};let t=a["createdAt"]?.integer ?? 0,u=b["createdAt"]?.integer ?? 0;return t==u ? $0.uid<$1.uid:t>u}}
 public static func done(_ step:WireRecord,_ records:[WireRecord])->Bool{records.contains{$0.kind == .goalLog && live($0) && (try? $0.fields()["stepUid"]?.string)==step.uid}}
 public static func next(_ g:WireRecord,_ records:[WireRecord])->WireRecord?{GoalGraph.next(g,records)}
 public static func numeric(_ v:JSONValue?)->Double{if case .number(let n)=v{return n};return Double(v?.integer ?? 0)}
 public static func amount(_ plan:String,_ records:[WireRecord])->Double{records.filter{$0.kind == .goalLog && live($0) && (try? $0.fields()["planUid"]?.string)==plan}.reduce(0){$0+numeric(try? $1.fields()["amount"])}}
 public static func progress(_ g:WireRecord,_ records:[WireRecord],today:String=PlanDates.key(Date()))throws->Double {
  if mode(g)=="legacy"{return Double(try GoalAgenda.progress(g,plans:records.filter{$0.kind == .plan}.map(PortablePlan.init),today:today))}
  if mode(g)=="steps"{return Double(steps(g,records).filter{done($0,records)}.count)}
  let end=mode(g)=="regular" ? try GoalAgenda.periodEnd(g,day:today):nil
  return (mode(g)=="amount" ? numeric(details(g)["startingAmount"]):0) + (try logs(g,records).filter{r in let f=try r.fields(),day=f["date"]?.string ?? "";let same = end == nil ? true : try GoalAgenda.periodEnd(g,day:day)==end;return live(r) && f["stepUid"]==nil && f["unit"]?.string==unit(g) && day<=today && same}.reduce(0){$0+numeric(try? $1.fields()["amount"])})
 }
 public static func target(_ g:WireRecord,_ records:[WireRecord])->Double{mode(g)=="steps" ? Double(steps(g,records).count):numeric(try? g.fields()["targetCount"])}
 public static func number(_ n:Double)->String{n.truncatingRemainder(dividingBy:1)==0 ? String(Int64(n)):String(format:"%.6f",n).replacingOccurrences(of:"0+$",with:"",options:.regularExpression).replacingOccurrences(of:"\\.$",with:"",options:.regularExpression)}
 public static func summary(_ g:WireRecord,_ records:[WireRecord])->String{let t=target(g,records);return t==0 ? "İlk adım bekliyor":"\(number((try? progress(g,records)) ?? 0)) / \(number(t)) \(unit(g))"}
 public static func project(_ record:WireRecord,_ records:[WireRecord])throws->WireRecord {
  let p=try PortablePlan(record);guard p.metadata["goalTracking"]?.boolean==true,RoutineSlots.times(p).isEmpty else{return record}
  let primary=p.fields["goalUid"]?.string ?? p.metadata["goalPrimaryUid"]?.string
  let n=records.filter{row in row.kind == .goalLog && live(row) && (try? row.fields()["planUid"]?.string)==p.id && (primary.map{uid in (try? row.fields()["goalUid"]?.string)==uid} ?? ((try? row.fields()["sourceLogUid"])==nil))}.reduce(0){$0+numeric(try? $1.fields()["amount"])},t=max(0.000001,numeric(p.metadata["goalTarget"] ?? .integer(1)))
  let status=n>=t ? "COMPLETED":n>0 ? "PARTIAL":["COMPLETED","PARTIAL"].contains(p.outcome) ? "UNKNOWN":p.outcome
  var m=p.metadata;m["outcome"] = .string(status);m["completedAmount"] = .number(n);m["targetAmount"] = .number(t)
  return try record.changing(["extraData":.string(JSONValue.object(m).canonical()),"isCompleted":.bool(status=="COMPLETED"),"isSkipped":.bool(status=="NOT_DONE")])
 }
 public static func validate(_ r:WireRecord,records:[WireRecord])throws{
  let f=try r.fields();guard let gid=f["goalUid"]?.string,records.contains(where:{$0.kind == .goal && $0.uid==gid}) else{throw RotamDataError.invalid("İlerleme kaydının hedefi eksik.")}
  if r.kind == .goalStep{guard let title=f["title"]?.string,!title.isEmpty,title.utf16.count<=300,(f["position"]?.integer ?? -1)>=0 else{throw RotamDataError.invalid("Hedef adımı doğrulanamadı.")}}
  else{if let sid=f["sourceLogUid"]?.string{guard records.contains(where:{$0.kind == .goalLog && $0.uid==sid && (try? $0.fields()["sourceLogUid"])==nil && (try? $0.fields()["planUid"])==f["planUid"]})else{throw RotamDataError.invalid("Kaynak ilerleme kaydı eksik veya geçersiz.")}};let n=numeric(f["amount"]);guard n.isFinite,n>0,n<=1e12,let day=f["date"]?.string,let unit=f["unit"]?.string,!unit.isEmpty else{throw RotamDataError.invalid("Hedef miktarı doğrulanamadı.")};_ = try PlanDates.day(day)
   if let sid=f["stepUid"]?.string{guard records.contains(where:{$0.kind == .goalStep && $0.uid==sid && (try? $0.fields()["goalUid"]?.string)==gid})else{throw RotamDataError.invalid("İlerleme kaydının adımı eksik.")}}
  }
 }
 public static func planUID(goal:String,token:String)->String {
  var b=Array(Insecure.MD5.hash(data:Data("rotam-goal-step/\(goal)/\(token)".utf8)));b[6]=(b[6]&0x0f)|0x30;b[8]=(b[8]&0x3f)|0x80
  let h=b.map{String(format:"%02x",$0)}.joined();return "\(h.prefix(8))-\(h.dropFirst(8).prefix(4))-\(h.dropFirst(12).prefix(4))-\(h.dropFirst(16).prefix(4))-\(h.suffix(12))"
 }
 public static func projected(_ records:[WireRecord])throws->[WireRecord]{let rows=try GoalGraph.materialized(records);let logs=Dictionary(grouping:rows.filter{$0.kind == .goalLog},by:{(try? $0.fields()["planUid"]?.string) ?? ""});return try rows.map{$0.kind == .plan ? try project($0,logs[$0.uid] ?? []):$0}}
}

extension RecordStore {
 private func modeForFirst(_ g:WireRecord)->Bool{GoalTracking.mode(g) != "steps"}
 public func saveTrackedGoal(_ goal:WireRecord,expected:WireRecord?,firstStep:String="",restart:Bool=false)throws->String {
  let original=all();if let expected{guard original.contains(expected)else{throw RotamDataError.invalid("Hedef değişti. Yeniden aç.")}}
  var updates:[WireRecord]=[],g=goal
  if !firstStep.isEmpty,modeForFirst(goal){var d=GoalTracking.details(goal);d["nextTitle"] = .string(firstStep);g=try goal.changing(["details":.object(d)])}
  if let old=expected{
   let history=(!GoalTracking.logs(old,original).isEmpty || ((try? old.fields()["currentCount"]?.integer) ?? 0)>0 || original.contains{$0.kind == .plan && (try? $0.fields()["goalUid"]?.string)==old.uid && (try? $0.fields()["isCompleted"]?.boolean)==true})
   let changed=GoalTracking.mode(old) != GoalTracking.mode(goal) || GoalTracking.unit(old) != GoalTracking.unit(goal) || (try? old.fields()["period"]) != (try? goal.fields()["period"])
   if history && changed{
    guard restart else{throw RotamDataError.invalid("Geçmişi korumak için yeni takip başlat seçeneğini onayla.")}
    var d=GoalTracking.details(old);d["state"] = .string("archived");updates.append(try old.changing(["details":.object(d)]))
    var f=try goal.fields();f["uid"] = .string(UUID().uuidString.lowercased());f["currentCount"] = .integer(0);g=try WireRecord(kind:.goal,fields:f)
   }
  }
  var graph=Dictionary(uniqueKeysWithValues:original.map{($0.key,$0)});for row in updates+[g]{graph[row.key]=row};try GoalGraph.validate(Array(graph.values))
  updates.append(g)
  let inactive=Set(updates.filter{$0.kind == .goal && GoalTracking.state($0) != "active"}.map(\.uid))
  for r in original where r.kind == .plan{let p=try PortablePlan(r);if let gid=p.fields["goalUid"]?.string,inactive.contains(gid),GoalAgenda.isEntry(p),p.date>=PlanDates.key(Date()),!p.completed,!p.skipped,p.outcome != "PARTIAL"{updates.append(try p.changingMetadata(["agendaHidden":.bool(true)]).changing(["isDeleted":.bool(true)]))}}
  if GoalTracking.mode(g)=="steps",!firstStep.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty{updates.append(try makeGoalStep(g,title:firstStep,position:GoalTracking.steps(g,original).count))}
  let daily=GoalTracking.numeric(GoalTracking.details(g)["dailyTarget"])
  if GoalTracking.mode(g)=="amount",daily>0,GoalTracking.state(g)=="active"{
   let today=PlanDates.key(Date())
   let series=original.first{row in row.kind == .series && (try? row.fields()["template"]?.fields?["goalUid"]?.string)==g.uid}
   func withTarget(_ record:WireRecord)throws->WireRecord{let p=try PortablePlan(record);var m=p.metadata;m["goalTracking"] = .bool(true);m["goalTitle"] = try g.fields()["title"];m["goalTarget"] = .number(daily);m["goalUnit"] = .string(GoalTracking.unit(g));m["goalDaily"] = .bool(true);m.removeValue(forKey:"goalStepUid");return try record.changing(["goalUid":.string(g.uid),"extraData":.string(JSONValue.object(m).canonical())])}
   if let series,let template=try series.fields()["template"]?.fields{
    let next=try withTarget(WireRecord(kind:.plan,fields:template));updates.append(try series.changing(["template":.object(next.fields())]))
    for row in original where row.kind == .plan{let p=try PortablePlan(row);if p.seriesUID==series.uid,p.date>=today,!p.completed,!p.skipped,p.metadata["goalDailyOverride"]?.boolean != true,GoalGraph.amount(p,g,original)==0{updates.append(try withTarget(row))}}
   }else{
    let title="\(GoalTracking.number(daily)) \(GoalTracking.unit(g)) · \((try? g.fields()["title"]?.string) ?? "Okuma")"
    let plan=try PortablePlan.make(title:title,date:today,category:(try? g.fields()["category"]?.string) ?? "Okuma",uid:GoalTracking.planUID(goal:g.uid,token:"daily-routine"),createdAt:0).changing(["repeatType":.string("daily")]);updates += try RecurrenceRules.make(withTarget(plan),through:PlanDates.addDays(today,400))
   }
  }
  try replaceMany(updates,expected:original);return g.uid
 }
 private func makeGoalStep(_ goal:WireRecord,title:String,position:Int)throws->WireRecord{try WireRecord(kind:.goalStep,fields:["uid":.string(UUID().uuidString.lowercased()),"goalUid":.string(goal.uid),"title":.string(title.trimmingCharacters(in:.whitespacesAndNewlines)),"position":.integer(Int64(position))])}
 public func addGoalStep(_ goal:WireRecord,title:String)throws {
  guard GoalTracking.state(goal)=="active",!title.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty,title.utf16.count<=300 else{throw RotamDataError.invalid("Adım adı eksik veya hedefe ara verilmiş.")}
  try replace(makeGoalStep(goal,title:title,position:GoalTracking.steps(goal,all()).count))
 }
 public func editGoalStep(_ step:WireRecord,title:String)throws{guard !title.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty,title.utf16.count<=300 else{throw RotamDataError.invalid("Adım adı geçerli değil.")};try replace(step.changing(["title":.string(title.trimmingCharacters(in:.whitespacesAndNewlines))]),expected:step)}
 public func reorderGoalStep(_ goal:WireRecord,step:WireRecord,by offset:Int)throws{
  let original=all();var rows=GoalTracking.steps(goal,original);guard let i=rows.firstIndex(where:{$0.uid==step.uid}),rows.indices.contains(i+offset)else{return};rows.swapAt(i,i+offset)
  try replaceMany(rows.enumerated().map{try $0.element.changing(["position":.integer(Int64($0.offset))])},expected:original)
 }
 public func recordGoal(_ goal:WireRecord,amount:Double,plan:WireRecord?=nil,step:WireRecord?=nil,uid:String=UUID().uuidString.lowercased(),day:String=PlanDates.key(Date()),restore:Bool=false)throws {
  let original=all();guard let current=original.first(where:{$0.key==goal.key}),current==goal,(GoalTracking.state(current)=="active" || plan != nil && GoalTracking.state(current)=="paused") else{throw RotamDataError.invalid("Önce hedefe devam et.")}
  guard amount.isFinite,amount>0,amount<=1e12,day<=PlanDates.key(Date())else{throw RotamDataError.invalid("Gerçek miktarı ve geçmişteki kayıt gününü gir.")};_ = try PlanDates.day(day)
  if GoalTracking.mode(goal)=="steps"{guard (step != nil && amount==1 && original.contains(step!) && (try? step!.fields()["goalUid"]?.string)==goal.uid) || (plan != nil && (try? PortablePlan(plan!).metadata["goalActivity"]?.boolean)==true) else{throw RotamDataError.invalid("Adım hedefinde tamamlanan adımı seç.")}}
  let previous=original.first{$0.kind == .goalLog && $0.uid==uid}
  if let previous{let old=try previous.fields();guard old["goalUid"]?.string==goal.uid,old["planUid"]?.string==plan?.uid else{throw RotamDataError.invalid("İlerleme kimliği başka kayda ait.")}}
  let actualUnit=try plan.map{GoalGraph.planUnit(try PortablePlan($0),goal)} ?? GoalTracking.unit(goal)
  var f:[String:JSONValue]=["uid":.string(uid),"goalUid":.string(goal.uid),"amount":.number(amount),"unit":.string(step==nil ? actualUnit:"adım"),"date":.string(day),"createdAt":.integer(Int64(Date().timeIntervalSince1970*1000)),"reversed":.bool(false)]
  if let plan{guard let live=original.first(where:{$0.key==plan.key}),GoalGraph.linked(try PortablePlan(live),goal) else{throw RotamDataError.invalid("Planın hedefi değişmiş.")};f["planUid"] = .string(plan.uid);f["planTitle"] = try live.fields()["title"]}
  if let step{f["stepUid"] = .string(step.uid);f["stepTitle"] = try step.fields()["title"]}
  let entry=try previous?.changing(["reversed":.bool(false)]) ?? WireRecord(kind:.goalLog,fields:f)
  if let previous,(GoalTracking.live(previous) || !restore){return}
  let next=original.filter{$0.key != entry.key}+[entry]
  try replaceMany(GoalTracking.projected(next),expected:original)
 }
 public func correctGoalLog(_ log:WireRecord,amount:Double?=nil,reversed:Bool=false)throws {
  let original=all();guard original.contains(log)else{throw RotamDataError.invalid("Kayıt değişti. Geçmişi yeniden aç.")}
  guard (try log.fields()["sourceLogUid"])==nil else{throw RotamDataError.invalid("Bu kayıt kaynak planından güncellenir.")}
  var changes:[String:JSONValue]=["reversed":.bool(reversed)];if let amount{guard amount.isFinite,amount>0,amount<=1e12 else{throw RotamDataError.invalid("Miktar geçerli değil.")};changes["amount"] = .number(amount)}
  let entry=try log.changing(changes);try replaceMany(GoalTracking.projected(original.filter{$0.key != log.key}+[entry]),expected:original)
 }
 public func scheduleGoal(_ goal:WireRecord,step:WireRecord?,title:String,quantity:Double=1)throws->String {
  let original=all();guard GoalTracking.state(goal)=="active",quantity.isFinite,quantity>0 else{throw RotamDataError.invalid("Önce hedefe devam et ve miktarı kontrol et.")}
  let day=PlanDates.key(Date()),uid=GoalTracking.planUID(goal:goal.uid,token:step?.uid ?? day)
  if let existing=original.first(where:{$0.kind == .plan && $0.uid==uid}){if try PortablePlan(existing).deleted{let p=try PortablePlan(existing);let restored=try PlanActions.postpone(existing,date:day,time:p.start ?? p.end).changing(["isDeleted":.bool(false)]);try replace(restored,expected:existing)};return uid}
  var m:[String:JSONValue]=["goalTracking":.bool(true),"goalTitle":try goal.fields()["title"] ?? .string("Hedef"),"goalTarget":.number(step==nil ? quantity:1),"reminderMode":.string("auto")]
  if let step{m["goalStepUid"] = .string(step.uid)}
  let p=try PortablePlan.make(title:title,date:day,category:(try goal.fields()["category"]?.string) ?? "kisisel",uid:uid,createdAt:0)
  try replace(p.changing(["goalUid":.string(goal.uid),"extraData":.string(JSONValue.object(m).canonical())]));return uid
 }
 public func linkGoalPlan(_ plan:WireRecord,goal:WireRecord,step:WireRecord?=nil,target:Double=1)throws{
  let p=try PortablePlan(plan);guard !p.completed,GoalTracking.amount(plan.uid,all())==0,target.isFinite,target>0,GoalTracking.state(goal)=="active" else{throw RotamDataError.invalid("Geçmişi olan planın bağlantısı değiştirilemez. Önce sonucunu geri al.")}
  let original=all();guard original.contains(plan)else{throw RotamDataError.invalid("Plan değişti. Yeniden aç.")}
  let additional=p.fields["goalUid"]?.string != nil && p.fields["goalUid"]?.string != goal.uid
  func linkedRecord(_ row:WireRecord)throws->WireRecord{let q=try PortablePlan(row);var m=q.metadata
   if additional{var links=GoalGraph.links(q).filter{$0["goalUid"]?.string != goal.uid};var item:[String:JSONValue]=["goalUid":.string(goal.uid),"target":.number(target)];if let step{item["stepUid"] = .string(step.uid)};links.append(item);m["goalLinks"] = .array(links.map(JSONValue.object))}
   else{m["goalTracking"] = .bool(GoalTracking.mode(goal) != "legacy");m["goalTitle"] = try goal.fields()["title"];m["goalTarget"] = .number(target);m["goalStepUid"] = step.map{.string($0.uid)};if GoalTracking.mode(goal)=="steps",p.seriesUID != nil,step==nil{m["goalActivity"] = .bool(true);m["goalUnit"] = .string("oturum")}}
   return try row.changing(["goalUid":additional ? q.fields["goalUid"] ?? .null:.string(goal.uid),"extraData":.string(JSONValue.object(m).canonical())])
  }
  var changes=[try linkedRecord(plan)]
  if let sid=p.seriesUID{
   guard let series=original.first(where:{$0.kind == .series && $0.uid==sid}),let template=try series.fields()["template"]?.fields else{throw RotamDataError.invalid("Rutinler düzenli hedeflere bağlanabilir.")}
   let t=try WireRecord(kind:.plan,fields:template);changes.append(try series.changing(["template":.object(linkedRecord(t).fields())]))
   for r in original where r.kind == .plan && r.key != plan.key{let q=try PortablePlan(r);if q.seriesUID==sid,q.date>=PlanDates.key(Date()),!q.completed,GoalTracking.amount(q.id,original)==0{changes.append(try linkedRecord(r))}}
  }
  try replaceMany(changes,expected:original)
 }
 public func trackedOutcome(_ plan:WireRecord,status:String,amount:Double?=nil,target:Double?=nil)throws {
  let original=all(),p=try PortablePlan(plan)
  guard original.contains(plan) else{throw RotamDataError.invalid("Plan değişti. Yeniden aç.")}
  guard p.metadata["goalTracking"]?.boolean==true,let gid=p.fields["goalUid"]?.string,let goal=original.first(where:{$0.kind == .goal && $0.uid==gid}),GoalTracking.mode(goal) != "legacy" else{try replace(PlanActions.outcome(plan,status:status,amount:amount,target:target),expected:plan);return}
  if status=="COMPLETED" || status=="PARTIAL"{
   let step=original.first{$0.kind == .goalStep && $0.uid==p.metadata["goalStepUid"]?.string}
   if step != nil || GoalGraph.planUnit(p,goal)=="oturum"{try recordGoal(goal,amount:1,plan:plan,step:step,uid:step.map{"step:\($0.uid)"} ?? "session:\(goal.uid):\(plan.uid)",day:p.date,restore:true)}
   else{guard let amount,amount>GoalGraph.amount(p,goal,original) else{throw RotamDataError.invalid("\(GoalTracking.unit(goal)) miktarını İlerleme kaydet ile gir. Başlıktan miktar tahmin edilmez.")};try recordGoal(goal,amount:amount-GoalGraph.amount(p,goal,original),plan:plan,day:p.date)}
  }else{
   let logs=original.filter{$0.kind == .goalLog}.filter{(try? $0.fields()["planUid"]?.string)==plan.uid && GoalTracking.live($0)}
   let ids=Set(logs.map(\.key));let next=try original.map{ids.contains($0.key) ? try $0.changing(["reversed":.bool(true)]):$0.key==plan.key ? try PlanActions.outcome(plan,status:status):$0}
   try replaceMany(GoalTracking.projected(next),expected:original)
  }
  if !RoutineSlots.times(p).isEmpty,status=="COMPLETED",let latest=all().first(where:{$0.key==plan.key}){try replace(PlanActions.outcome(latest,status:"COMPLETED"),expected:latest)}
 }
}
