import Foundation

public enum GoalGraph {
 public static func strings(_ f:[String:JSONValue],_ key:String)->[String]{(f[key]?.items ?? []).compactMap(\.string)}
 public static func parent(_ g:WireRecord)->String?{GoalTracking.details(g)["parentUid"]?.string}
 public static func available(_ g:WireRecord,_ records:[WireRecord],seen:Set<String>=[])->Bool{if seen.contains(g.uid) || GoalTracking.state(g) != "active"{return false};guard let parent=parent(g)else{return true};return records.first{$0.kind == .goal && $0.uid==parent}.map{available($0,records,seen:seen.union([g.uid]))} ?? false}
 public static func children(_ g:WireRecord,_ records:[WireRecord])->[WireRecord]{records.filter{$0.kind == .goal && parent($0)==g.uid && GoalTracking.state($0) != "deleted"}}
 public static func links(_ p:PortablePlan)->[[String:JSONValue]]{(p.metadata["goalLinks"]?.items ?? []).compactMap(\.fields)}
 public static func planUnit(_ p:PortablePlan,_ g:WireRecord)->String{p.fields["goalUid"]?.string==g.uid ? p.metadata["goalUnit"]?.string ?? GoalTracking.unit(g):GoalTracking.unit(g)}
 public static func linked(_ p:PortablePlan,_ g:WireRecord)->Bool{p.fields["goalUid"]?.string==g.uid || links(p).contains{$0["goalUid"]?.string==g.uid}}
 public static func link(_ p:PortablePlan,_ g:WireRecord)->[String:JSONValue]?{if p.fields["goalUid"]?.string==g.uid{return ["goalUid":.string(g.uid),"target":p.metadata["goalTarget"] ?? .integer(1),"stepUid":p.metadata["goalStepUid"] ?? .null]};return links(p).first{$0["goalUid"]?.string==g.uid}}
 public static func amount(_ p:PortablePlan,_ g:WireRecord,_ records:[WireRecord])->Double{GoalTracking.logs(g,records).filter{GoalTracking.live($0) && (try? $0.fields()["planUid"]?.string)==p.id}.reduce(0){$0+GoalTracking.numeric(try? $1.fields()["amount"])}}
 public static func completed(_ g:WireRecord,_ records:[WireRecord],seen:Set<String>=[])->Bool{
  if seen.contains(g.uid){return false};if GoalTracking.state(g)=="completed"{return true}
  let child=children(g,records),steps=GoalTracking.steps(g,records)
  let measured=GoalTracking.mode(g)=="steps" ? !steps.isEmpty && steps.allSatisfy{GoalTracking.done($0,records)}:((try? GoalTracking.progress(g,records)) ?? 0)>=GoalTracking.target(g,records)
  return (measured || steps.isEmpty && !child.isEmpty) && child.allSatisfy{completed($0,records,seen:seen.union([g.uid]))}
 }
 public static func eligible(_ step:WireRecord,_ records:[WireRecord])->Bool{let f=(try? step.fields()) ?? [:];return (f["blocker"]?.string ?? "").isEmpty && strings(f,"dependsOn").allSatisfy{id in records.first{$0.kind == .goalStep && $0.uid==id}.map{GoalTracking.done($0,records)} ?? false}}
 public static func next(_ g:WireRecord,_ records:[WireRecord],minutes:Int=Int.max,skip:Set<String>=[])->WireRecord?{GoalTracking.steps(g,records).first{!GoalTracking.done($0,records) && !skip.contains($0.uid) && eligible($0,records) && ((try? $0.fields()["minutes"]?.integer) ?? 0)<=minutes}}
 public static func stateLabel(_ g:WireRecord,_ records:[WireRecord])->String{switch GoalTracking.state(g){case "idea":return "Fikir";case "paused":return "Ara verildi";case "archived":return "Arşivde";case "completed":return "Tamamlandı";default:return completed(g,records) ? "Tamamlandı":GoalTracking.details(g)["focus"]?.boolean==true ? "Odakta":"Devam ediyor"}}
 public static func validate(_ records:[WireRecord])throws{
  let goals=Dictionary(uniqueKeysWithValues:records.filter{$0.kind == .goal}.map{($0.uid,$0)}),steps=Dictionary(uniqueKeysWithValues:records.filter{$0.kind == .goalStep}.map{($0.uid,$0)})
  func walk(_ id:String,_ path:Set<String>)throws{guard path.count<64,!path.contains(id),let g=goals[id]else{throw RotamDataError.invalid("Hedef bağlantısı eksik veya döngü var.")};let d=GoalTracking.details(g);for dep in ([parent(g)].compactMap{$0}+strings(d,"dependsOnGoals")){try walk(dep,path.union([id]))};if let day=d["deadline"]?.string,!day.isEmpty{_ = try PlanDates.day(day)}}
  for id in goals.keys{try walk(id,[])}
  func walkStep(_ id:String,_ path:Set<String>)throws{guard path.count<64,!path.contains(id),let s=steps[id]else{throw RotamDataError.invalid("Adım bağımlılığı eksik veya döngü var.")};let f=try s.fields(),minutes=f["minutes"]?.integer ?? 0;guard (0...1440).contains(minutes)else{throw RotamDataError.invalid("Adım süresi geçersiz.")};for dep in strings(f,"dependsOn"){guard steps[dep] != nil else{throw RotamDataError.invalid("Bağımlı adım bulunamadı.")};try walkStep(dep,path.union([id]))}}
  for id in steps.keys{try walkStep(id,[])}
 }
}
extension RecordStore {
 public func setGoalGraph(_ goal:WireRecord,changes:[String:JSONValue])throws{var d=GoalTracking.details(goal);for(k,v)in changes{d[k]=v};let next=try goal.changing(["details":.object(d)]);try GoalGraph.validate(all().map{$0.key==goal.key ? next:$0});_ = try saveTrackedGoal(next,expected:goal)}
}

extension GoalGraph {
 public static func materialized(_ records:[WireRecord])throws->[WireRecord]{
  let byUID=Dictionary(uniqueKeysWithValues:records.filter{$0.kind == .goalLog}.map{($0.uid,$0)})
  let byPlan=Dictionary(grouping:records.filter{$0.kind == .goalLog},by:{(try? $0.fields()["planUid"]?.string) ?? ""})
  var result=Dictionary(uniqueKeysWithValues:records.map{($0.key,$0)})
  for row in records{var f=try row.fields();guard let sid=f["sourceLogUid"]?.string,let source=byUID[sid]else{continue};let sf=try source.fields();f["reversed"] = .bool(!GoalTracking.live(source));if f["unit"]==sf["unit"]{f["amount"] = sf["amount"]};result[row.key]=try WireRecord(kind:row.kind,fields:f)}
  let goals=records.filter{$0.kind == .goal}
  for r in records where r.kind == .plan{let p=try PortablePlan(r);if links(p).isEmpty{continue};guard let primary=goals.first(where:{$0.uid==p.fields["goalUid"]?.string})else{continue}
   let logs=(byPlan[p.id] ?? []).filter{(try? $0.fields()["goalUid"]?.string)==primary.uid};let source=logs.filter{(try? $0.fields()["sourceLogUid"])==nil}.sorted{let a=(try? $0.fields()) ?? [:],b=(try? $1.fields()) ?? [:];if a["date"]?.string != b["date"]?.string{return (a["date"]?.string ?? "")>(b["date"]?.string ?? "")};if a["createdAt"]?.integer != b["createdAt"]?.integer{return (a["createdAt"]?.integer ?? 0)>(b["createdAt"]?.integer ?? 0)};return $0.uid<$1.uid}
   let reached=logs.filter(GoalTracking.live).reduce(0){$0+GoalTracking.numeric(try? $1.fields()["amount"])}>=GoalTracking.numeric(p.metadata["goalTarget"] ?? .integer(1))
   for link in links(p){guard let g=goals.first(where:{$0.uid==link["goalUid"]?.string}),g.uid != primary.uid else{continue}
    let activity=GoalTracking.mode(g)=="steps" && link["stepUid"]?.string==nil
    if activity || (source.contains{(try? $0.fields()["unit"]?.string)==GoalTracking.unit(g)} && GoalTracking.mode(g) != "steps"){
     for log in source{guard activity || (try? log.fields()["unit"]?.string)==GoalTracking.unit(g)else{continue};let id="linked:\(g.uid):\(log.uid)";if GoalTracking.state(g) != "active",result[WireKey(.goalLog,id)]==nil{continue};var f=try log.fields();f["uid"] = .string(id);f["goalUid"] = .string(g.uid);f["sourceLogUid"] = .string(log.uid);f.removeValue(forKey:"stepUid");f.removeValue(forKey:"stepTitle");let row=try WireRecord(kind:.goalLog,fields:f);result[row.key]=row}
    }else if GoalTracking.unit(g)=="oturum" || GoalTracking.mode(g)=="steps"{
     let id="session:\(g.uid):\(p.id)";guard let latest=source.first(where:GoalTracking.live) ?? source.first else{continue}
     if reached && GoalTracking.state(g)=="active" || result[WireKey(.goalLog,id)] != nil{var f=try latest.fields();f["uid"] = .string(id);f["goalUid"] = .string(g.uid);f["unit"] = .string(GoalTracking.unit(g));f["amount"] = .integer(1);f["reversed"] = .bool(!reached);f["sourceLogUid"] = .string(latest.uid);f.removeValue(forKey:"stepUid");f.removeValue(forKey:"stepTitle");if let sid=link["stepUid"]?.string{f["stepUid"] = .string(sid);f["stepTitle"] = try records.first{$0.kind == .goalStep && $0.uid==sid}?.fields()["title"]};let row=try WireRecord(kind:.goalLog,fields:f);result[row.key]=row}
    }
   }
  }
  return Array(result.values)
 }
}
extension RecordStore {
 public func configureGoalStep(_ goal:WireRecord,step:WireRecord?,title:String,minutes:Int,blocker:String,dependencies:[String],criterion:Bool)throws{
  let original=all();guard GoalTracking.state(goal)=="active",original.contains(goal),step==nil || original.contains(step!),!title.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty,title.utf16.count<=300 else{throw RotamDataError.invalid("Adım değişti veya adı eksik.")}
  var f=try step?.fields() ?? ["uid":.string(UUID().uuidString.lowercased()),"goalUid":.string(goal.uid),"position":.integer(Int64(GoalTracking.steps(goal,original).count))];f["title"] = .string(title.trimmingCharacters(in:.whitespacesAndNewlines));f["minutes"] = .integer(Int64(minutes));f["blocker"] = .string(blocker);f["dependsOn"] = .array(dependencies.map(JSONValue.string));f["criterion"] = .bool(criterion)
  let row=try WireRecord(kind:.goalStep,fields:f);try GoalGraph.validate(original.filter{$0.key != row.key}+[row]);try replace(row,expected:step)
 }
}
extension RecordStore {
 public func unlinkGoalPlan(_ plan:WireRecord,goal:WireRecord)throws{
  let original=all();guard original.contains(plan)else{throw RotamDataError.invalid("Plan değişti. Yeniden aç.")}
  func detached(_ row:WireRecord)throws->WireRecord{let p=try PortablePlan(row);var m=p.metadata;let links=GoalGraph.links(p).filter{$0["goalUid"]?.string != goal.uid};m["goalLinks"] = .array(links.map(JSONValue.object));var gid=p.fields["goalUid"]
   if gid?.string==goal.uid{gid=nil;for key in ["goalStepUid","goalTitle","goalPrimaryUid","goalTarget","goalUnit","goalActivity"]{m.removeValue(forKey:key)};m["goalTracking"] = .bool(false)
    if let first=links.first,let next=original.first(where:{$0.kind == .goal && $0.uid==first["goalUid"]?.string}){gid = .string(next.uid);m["goalPrimaryUid"] = gid;m["goalTracking"] = .bool(GoalTracking.mode(next) != "legacy");m["goalTarget"] = first["target"] ?? .integer(1);m["goalTitle"] = try next.fields()["title"];m["goalStepUid"] = first["stepUid"];m["goalLinks"] = .array(links.dropFirst().map(JSONValue.object))}
   }
   return try row.changing(["goalUid":gid ?? .null,"extraData":.string(JSONValue.object(m).canonical())])
  }
  var updates=[try detached(plan)];let p=try PortablePlan(plan)
  if let sid=p.seriesUID,let series=original.first(where:{$0.kind == .series && $0.uid==sid}),let template=try series.fields()["template"]?.fields{updates.append(try series.changing(["template":.object(detached(WireRecord(kind:.plan,fields:template)).fields())]));for row in original where row.kind == .plan && row.key != plan.key{let q=try PortablePlan(row);if q.seriesUID==sid,q.date>=PlanDates.key(Date()),!q.completed{updates.append(try detached(row))}}}
  try replaceMany(updates,expected:original)
 }
}
