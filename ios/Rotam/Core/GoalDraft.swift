import Foundation

/// Typed boundaries around an editable proposal; approval is a single atomic local commit.
public struct GoalDraft:Sendable {
 public var fields:[String:JSONValue]
 public let uid:String
 public init(raw:String,uid:String=UUID().uuidString.lowercased())throws{guard raw.utf8.count<=100000,let f=try JSONValue.parse(raw.trimmingCharacters(in:.whitespacesAndNewlines).replacingOccurrences(of:"```json",with:"").replacingOccurrences(of:"```",with:"")).fields else{throw RotamDataError.invalid("AI taslağının biçimi doğrulanamadı.")};fields=f;self.uid=uid;if !rows("goals").isEmpty{try validate()}else if (f["question"]?.string ?? "").isEmpty{throw RotamDataError.invalid("AI geçerli bir hedef taslağı üretmedi.")}}
 public func rows(_ key:String)->[[String:JSONValue]]{(fields[key]?.items ?? []).compactMap(\.fields)}
 public func identity(_ kind:String,_ id:String)->String{GoalTracking.planUID(goal:uid,token:"\(kind)/\(id)")}
 public func records()throws->[WireRecord]{
  let today=PlanDates.key(Date())
  var records=try rows("goals").map{f->WireRecord in let id=f["id"]?.string ?? "",mode=f["mode"]?.string ?? "steps",period=f["period"]?.string ?? "weekly"
   var d:[String:JSONValue]=["mode":.string(mode),"state":.string("active"),"unit":mode=="steps" ? .string("adım"):f["unit"] ?? .string("oturum"),"reason":f["reason"] ?? .string(""),"deadline":f["deadline"] ?? .string("")]
   if mode=="amount"{let current=GoalTracking.numeric(f["current"]),daily=GoalTracking.numeric(f["dailyTarget"]);guard current.isFinite,current>=0,current<=1e12,daily.isFinite,daily>=0,daily<=1e9 else{throw RotamDataError.invalid("Mevcut ve günlük miktar geçerli değil.")};d["startingAmount"] = .number(current);if daily>0{d["dailyTarget"] = .number(daily);d["planTarget"] = .number(daily);d["nextTitle"] = .string("\(GoalTracking.number(daily)) \(f["unit"]?.string ?? "") · \(f["title"]?.string ?? "")")}}
   if let parent=f["parentId"]?.string{d["parentUid"] = .string(identity("goal",parent))}
   var end=today;let calendar=Calendar(identifier:.gregorian),date=try PlanDates.day(today)
   if period=="weekly"{let weekday=calendar.component(.weekday,from:date);end=try PlanDates.addDays(today,(8-weekday)%7)}
   if period=="monthly"{end=PlanDates.key(calendar.date(bySetting:.day,value:calendar.range(of:.day,in:.month,for:date)!.count,of:date)!)}
   if period=="yearly"{end=String(today.prefix(4))+"-12-31"}
   return try WireRecord(kind:.goal,fields:["uid":.string(identity("goal",id)),"title":f["title"] ?? .string(""),"period":.string(period),"targetCount":mode=="steps" ? .integer(1):f["target"] ?? .integer(1),"currentCount":.integer(0),"category":.string(PlanIntelligence.validCategory(f["category"]?.string ?? "") ?? PlanIntelligence.quickCategory(f["title"]?.string ?? "")),"dueDate":.string(end),"isCompleted":.bool(false),"details":.object(d)])
  }
  records += try rows("steps").enumerated().map{index,f in try WireRecord(kind:.goalStep,fields:["uid":.string(identity("step",f["id"]?.string ?? "")),"goalUid":.string(identity("goal",f["goalId"]?.string ?? "")),"title":f["title"] ?? .string(""),"position":.integer(Int64(index)),"minutes":f["minutes"] ?? .integer(0),"criterion":f["criterion"] ?? .bool(false),"dependsOn":.array(GoalGraph.strings(f,"dependsOn").map{.string(identity("step",$0))})])}
  return records
 }
 public func validate()throws{
  guard Set(fields.keys).isSubset(of:["reply","question","goals","steps","routines"])else{throw RotamDataError.invalid("Taslakta tanınmayan alan var.")}
  for key in ["goals","steps","routines"]{if let value=fields[key]{guard let items=value.items,items.allSatisfy({$0.fields != nil})else{throw RotamDataError.invalid("Taslak listesi geçersiz.")}}}
  let goals=rows("goals"),steps=rows("steps"),routines=rows("routines")
  guard (1...12).contains(goals.count),steps.count<=60,routines.count<=8,goals.filter({$0["parentId"]?.string==nil}).count==1 else{throw RotamDataError.invalid("Hedef taslağının boyutu veya ana hedefi doğrulanamadı.")}
  for rows in [goals,steps,routines]{let ids=rows.compactMap{$0["id"]?.string};guard ids.count==rows.count,Set(ids).count==ids.count,rows.allSatisfy({let title=$0["title"]?.string ?? "";return !title.isEmpty && title.utf16.count<=300 && ($0["id"]?.string ?? "").count<=100})else{throw RotamDataError.invalid("Taslakta eksik veya yinelenen kayıt var.")}}
  for goal in goals{for key in ["current","dailyTarget"]{if let value=goal[key]{guard value.integer != nil || {if case .number=value{return true};return false}()else{throw RotamDataError.invalid("Hedef miktarı sayı olmalı.")}}}}
  let data=try records();try CoreValidator.validate(data);try GoalGraph.validate(data)
  for r in routines{let ids=GoalGraph.strings(r,"goalIds");guard !ids.isEmpty,ids.allSatisfy({id in goals.contains{$0["id"]?.string==id}}),["daily","weekdays","weekly","custom"].contains(r["repeatType"]?.string ?? ""),GoalTracking.numeric(r["target"] ?? .integer(1))>0 else{throw RotamDataError.invalid("Rutin ve hedef bağlantısı doğrulanamadı.")};if r["repeatType"]?.string=="custom"{guard !(r["repeatDays"]?.string ?? "").isEmpty,(r["repeatDays"]?.string ?? "").split(separator:",").allSatisfy({Int($0).map{(1...7).contains($0)} ?? false})else{throw RotamDataError.invalid("Rutin günleri doğrulanamadı.")}}}
 }
 public static let instruction="""
 Sen Rotam AI'sın. Mevcut konum (780. sayfa) current alanıdır, adım değildir. Kitabın tamamı target, günlük okuma dailyTarget (bilinmiyorsa 0), category uygun tek Türkçe kelimedir. amount ve dailyTarget varsa buna bağlı günlük rutin oluşturulur; ayrıca ikinci rutin veya mevcut sayfadan sonrasını okumak gibi yapay adım üretme. Kısa, doğru Türkçe yaz. Hedefe uygun sade uygulanabilir taslak oluştur; gereksiz alt hedef, adım veya rutin üretme. Bilgi yeterliyse taslak oluştur, yalnız kritik bilgi eksikse tek question ve goals boş. Tarih zorunlu değil; seviye, mevcut para, müsaitlik veya tarih uydurma. Kullanıcı önizlemeyi düzenleyip onaylayacak; kayıt yaptığını söyleme. Mevcut takvimi değiştirme.
 JSON: {"reply":"iki kısa cümle","question":"gerekirse","goals":[{"id":"g1","parentId":null,"title":"sonuç","mode":"steps|amount|regular","target":1,"unit":"uygun birim","period":"daily|weekly|monthly|yearly","deadline":"YYYY-MM-DD veya boş","reason":"kısa veya boş"}],"steps":[{"id":"s1","goalId":"g1","title":"yapılabilir adım","minutes":0,"criterion":false,"dependsOn":[]}],"routines":[{"id":"r1","goalIds":["g1"],"title":"eylem","repeatType":"daily|weekdays|weekly|custom","repeatDays":"1,3,5 veya boş","target":1,"unit":"oturum"}]}.
 Tek ana hedef; en fazla 12 hedef,60 adım,8 rutin. Kimlikler yalnız aynı taslağa ait, döngü yok; bağımlı adımlar aynı veya başka alt hedefte olabilir. Proje/öğrenme steps: adım sayısı gerçek proje/dil seviyesi yüzdesi değildir. Başarı kriterleri criterion=true adımlardır. Kitap/para toplamı amount; dönemlik okuma/konuşma regular. Aynı hedefin hem ölçümü hem yol haritası olabilir. Rutin doğrudan amount, regular veya steps hedefine bağlanabilir. steps hedefinde rutin somut çalışma geçmişidir; kendiliğinden bir adımı veya sonucu tamamlamaz. Rutin işaretlemek para/sayfa eklemez; gerçek değer girilir. target pozitif tam sayı. Bilinmeyen süre 0. Takvime plan yazma; yakın birkaç adım yeterli, aylarca görev üretme. Kanıtsız seviye/yüzde iddia etme.
 """
}

extension RecordStore {
 private func draftRoot(_ records:[WireRecord],id:String)throws->WireRecord{guard let root=records.first(where:{$0.kind == .goal && $0.uid==id})else{throw RotamDataError.invalid("Ana hedef eksik.")};return root}
 public func approveGoalDraft(_ draft:GoalDraft,routines:Set<String>,scheduled:[String:String]=[:],existing:WireRecord?=nil)throws->String{
  try draft.validate();let original=all();var created=try draft.records();guard let proposedRoot=created.first(where:{$0.kind == .goal && GoalGraph.parent($0)==nil})else{throw RotamDataError.invalid("Ana hedef eksik.")}
  let rootID=existing?.uid ?? proposedRoot.uid
  if let existing{guard let current=original.first(where:{$0.key==existing.key})else{throw RotamDataError.invalid("Hedef bulunamadı.")};if GoalGraph.strings(GoalTracking.details(current),"appliedDrafts").contains(draft.uid){return rootID};guard current==existing else{throw RotamDataError.invalid("Hedef taslaktan sonra değişti. Yeniden değerlendir.")}
   created=try created.map{r in
    if r.key==proposedRoot.key{var d=GoalTracking.details(existing);d["appliedDrafts"] = .array((GoalGraph.strings(d,"appliedDrafts")+[draft.uid]).suffix(100).map(JSONValue.string));d["reason"] = GoalTracking.details(r)["reason"];d["deadline"] = GoalTracking.details(r)["deadline"];return try existing.changing(["title":r.fields()["title"] ?? .string("Hedef"),"details":.object(d)])}
    if r.kind == .goal,GoalGraph.parent(r)==proposedRoot.uid{var d=GoalTracking.details(r);d["parentUid"] = .string(rootID);return try r.changing(["details":.object(d)])}
    if r.kind == .goalStep,(try r.fields()["goalUid"]?.string)==proposedRoot.uid{return try r.changing(["goalUid":.string(rootID),"position":.integer(((try r.fields()["position"]?.integer) ?? 0)+Int64(GoalTracking.steps(existing,original).count))])};return r
   }
  }else if original.contains(where:{$0.key==proposedRoot.key}){return rootID}
  let root=try draftRoot(created,id:rootID)
  for(id,day)in scheduled{guard day>=PlanDates.key(Date()),day<=(try PlanDates.addDays(PlanDates.key(Date()),14)),let step=created.first(where:{$0.kind == .goalStep && $0.uid==draft.identity("step",id)}),let gid=try step.fields()["goalUid"]?.string,let goal=created.first(where:{$0.kind == .goal && $0.uid==gid})else{throw RotamDataError.invalid("Yakın dönem planı doğrulanamadı.")};_ = try PlanDates.day(day);let p=try PortablePlan.make(title:step.fields()["title"]?.string ?? "Adım",date:day,uid:draft.identity("plan",id),createdAt:0);created.append(try p.changing(["goalUid":.string(gid),"extraData":.string(JSONValue.object(["goalTracking":.bool(true),"goalTarget":.integer(1),"goalTitle":goal.fields()["title"] ?? .string(""),"goalStepUid":.string(step.uid),"reminderMode":.string("auto")]).canonical())]))}
  for r in draft.rows("routines") where routines.contains(r["id"]?.string ?? ""){
   let ids=GoalGraph.strings(r,"goalIds").map{let id=draft.identity("goal",$0);return id==proposedRoot.uid ? rootID:id};guard let first=ids.first,let goal=created.first(where:{$0.kind == .goal && $0.uid==first})else{throw RotamDataError.invalid("Rutinin hedefi eksik.")}
   let m:[String:JSONValue]=["goalTracking":.bool(true),"goalTitle":try goal.fields()["title"] ?? .string(""),"goalTarget":r["target"] ?? .integer(1),"goalUnit":r["unit"] ?? .string("oturum"),"goalActivity":.bool(GoalTracking.mode(goal)=="steps"),"reminderMode":.string("auto"),"goalLinks":.array(ids.dropFirst().map{.object(["goalUid":.string($0),"target":r["target"] ?? .integer(1)])})]
   let p=try PortablePlan.make(title:r["title"]?.string ?? "Rutin",date:PlanDates.key(Date()),uid:draft.identity("routine",r["id"]?.string ?? ""),createdAt:0).changing(["goalUid":.string(first),"repeatType":r["repeatType"] ?? .string("daily"),"repeatDays":r["repeatDays"] ?? .string(""),"extraData":.string(JSONValue.object(m).canonical())]);created += try RecurrenceRules.make(p,through:PlanDates.addDays(PlanDates.key(Date()),400))
  }
  for goal in created.filter({$0.kind == .goal}){
   let daily=GoalTracking.numeric(GoalTracking.details(goal)["dailyTarget"])
   if GoalTracking.mode(goal)=="amount",daily>0,!created.contains(where:{$0.kind == .series && (try? $0.fields()["template"]?.fields?["goalUid"]?.string)==goal.uid}){
    let title=(try? goal.fields()["title"]?.string) ?? "Okuma",unit=GoalTracking.unit(goal)
    let metadata:JSONValue = .object(["goalTracking":.bool(true),"goalTitle":.string(title),"goalTarget":.number(daily),"goalUnit":.string(unit),"goalDaily":.bool(true),"reminderMode":.string("auto")])
    let plan=try PortablePlan.make(title:"\(GoalTracking.number(daily)) \(unit) · \(title)",date:PlanDates.key(Date()),category:(try? goal.fields()["category"]?.string) ?? "Okuma",uid:GoalTracking.planUID(goal:goal.uid,token:"daily-routine"),createdAt:0).changing(["goalUid":.string(goal.uid),"repeatType":.string("daily"),"extraData":.string(metadata.canonical())]);created += try RecurrenceRules.make(plan,through:PlanDates.addDays(PlanDates.key(Date()),400))
   }
  }
  try replaceMany(created,expected:original);return root.uid
 }
}
extension GoalDraft {
 public mutating func removeGoal(_ id:String){var removed:Set<String>=[id];while true{let children=Set(rows("goals").filter{removed.contains($0["parentId"]?.string ?? "")}.compactMap{$0["id"]?.string});if removed.isSuperset(of:children){break};removed.formUnion(children)}
  let removedSteps=Set(rows("steps").filter{removed.contains($0["goalId"]?.string ?? "")}.compactMap{$0["id"]?.string})
  fields["goals"] = .array(rows("goals").filter{!removed.contains($0["id"]?.string ?? "")}.map(JSONValue.object))
  fields["steps"] = .array(rows("steps").filter{!removedSteps.contains($0["id"]?.string ?? "")}.map{row in var r=row;r["dependsOn"] = .array(GoalGraph.strings(r,"dependsOn").filter{!removedSteps.contains($0)}.map(JSONValue.string));return .object(r)})
  fields["routines"] = .array(rows("routines").compactMap{row in var r=row;let ids=GoalGraph.strings(r,"goalIds").filter{!removed.contains($0)};if ids.isEmpty{return nil};r["goalIds"] = .array(ids.map(JSONValue.string));return .object(r)})
 }
}
