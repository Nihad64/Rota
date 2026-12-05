import Foundation

public struct PlanProposal:Sendable {
 public let plan:WireRecord
 public let before:WireRecord?
 public init(plan:WireRecord,before:WireRecord?=nil){self.plan=plan;self.before=before}
}
public struct MemoryProposal:Sendable {public let text:String;public let before:WireRecord?}
public struct ParsedAiReply:Sendable {public let text:String;public let plans:[PlanProposal];public let memories:[MemoryProposal]}
public enum AiDraftParser {
 public static func context(_ record:WireRecord)->String{
  guard let p=try? PortablePlan(record)else{return ""};var f:[String:JSONValue]=[:]
  for key in ["title","category","date","startTime","endTime","endDate","repeatType","repeatDays","repeatEvery","repeatUntil"]{f[key]=p.fields[key]}
  for key in ["note","subtasks","deadlineDate","routineTimes"]{f[key]=p.metadata[key]}
  return (try? JSONValue.object(["draft":.bool(true),"saved":.bool(false),"plan":.object(f)]).canonical()) ?? ""
 }

 public static func groupedRoutines(_ rows:[PlanProposal])throws->[PlanProposal]{
  func key(_ r:PlanProposal)->String?{guard r.before==nil,let p=try? PortablePlan(r.plan),p.fields["repeatType"]?.string != "none",p.start != nil,p.end==nil else{return nil};return [p.title.lowercased(),p.date,p.category,p.fields["repeatType"]?.string ?? "",p.fields["repeatDays"]?.string ?? "",String(p.fields["repeatEvery"]?.integer ?? 1),p.fields["repeatUntil"]?.string ?? "",p.metadata["note"]?.string ?? "",p.metadata["subtasks"]?.string ?? ""].joined(separator:"|")}
  let groups=Dictionary(grouping:rows.compactMap{r in key(r).map{($0,r)}},by:{$0.0});var used=Set<String>(),output:[PlanProposal]=[]
  for row in rows{guard let k=key(row),let group=groups[k],group.count>1 else{output.append(row);continue};if !used.insert(k).inserted{continue};let p=try PortablePlan(row.plan),times=Set(group.compactMap{try? PortablePlan($0.1.plan).start}).sorted();var m=p.metadata;m["routineTimes"] = .array(times.map(JSONValue.string));output.append(PlanProposal(plan:try row.plan.changing(["startTime":.null,"extraData":.string(JSONValue.object(m).canonical())]),before:nil))}
  return output
 }
 public static func parse(_ raw:String,existing:[WireRecord],memories:[WireRecord],allowCompleted:Bool=false) throws->ParsedAiReply {
  guard raw.utf8.count<=250000 else{throw RotamDataError.invalid("AI yanıtı çok büyük.")}
  var text=raw.trimmingCharacters(in:.whitespacesAndNewlines)
  if text.hasPrefix("```json"){text=String(text.dropFirst(7))}else if text.hasPrefix("```"){text=String(text.dropFirst(3))}
  if text.hasSuffix("```"){text=String(text.dropLast(3))}
  guard let root=try JSONValue.parse(text).fields else{throw RotamDataError.invalid("AI yanıtının biçimi doğrulanamadı. Hiçbir plan kaydedilmedi.")}
  if let plans=root["plans"],plans.items==nil{throw RotamDataError.invalid("AI plan listesi geçersiz.")}
  let rows=root["plans"]?.items ?? [];guard rows.count<=20 else{throw RotamDataError.invalid("Tek yanıtta çok fazla plan var. Daha küçük bir bölüm iste.")}
  var proposals:[PlanProposal]=[],seen=Set<String>()
  for row in rows {
   guard let d=row.fields,let title=d["title"]?.string,let date=d["date"]?.string else{throw RotamDataError.invalid("AI planın başlığını veya gününü eksik verdi. Hiçbir plan kaydedilmedi.")}
   guard Set(d.keys).isSubset(of:["planId","title","date","category","startTime","endTime","endDate","deadlineDate","repeatType","repeatDays","repeatEvery","repeatUntil","note","subtasks","outcome","routineTimes"])else{throw RotamDataError.invalid("AI taslağında tanınmayan alan var.")}
   let before:WireRecord?
   if let uid=d["planId"]?.string{guard seen.insert(uid).inserted,let found=existing.first(where:{$0.kind == .plan&&$0.uid==uid}),try !PortablePlan(found).deleted else{throw RotamDataError.invalid("Değiştirilecek plan bulunamadı veya yinelenmiş. Hiçbir değişiklik yapılmadı.")};before=found}else{guard d["planId"]==nil||d["planId"] == .null else{throw RotamDataError.invalid("AI plan kimliği doğrulanamadı.")};before=nil}
   for key in ["startTime","endTime","endDate"] {
    if before != nil&&d[key]==nil{throw RotamDataError.invalid("AI mevcut planın saatlerini eksik verdi. Eski saatler korundu; yeniden iste.")}
    guard d[key]==nil||d[key] == .null||d[key]?.string != nil else{throw RotamDataError.invalid("AI saat bilgisi geçerli değil.")}
   }
   let base=try before ?? PortablePlan.make(title:title,date:date)
   var changes:[String:JSONValue]=["title":.string(title),"date":.string(date),"category":.string(PlanIntelligence.validCategory(d["category"]?.string ?? "") ?? "Kişisel")]
   for key in ["startTime","endTime","endDate"]{changes[key]=d[key] ?? .null}
   if before==nil{for key in ["repeatType","repeatDays","repeatEvery","repeatUntil"]{if let v=d[key],v != .null{changes[key]=v}}}
   var metadata=try PortablePlan(base).metadata
   if let due=d["deadlineDate"]?.string{_ = try PlanDates.day(due);metadata["deadlineDate"] = .string(due)}
   if let times=d["routineTimes"]?.items{guard times.count<=12 else{throw RotamDataError.invalid("Çok fazla rutin saati var.")};for time in times{guard let value=time.string else{throw RotamDataError.invalid("Rutin saati doğrulanamadı.")};_ = try PlanDates.time(value)};metadata["routineTimes"] = .array(times)}
   if let note=d["note"],note != .null{guard let value=note.string,value.utf16.count<=5000 else{throw RotamDataError.invalid("AI plan notu doğrulanamadı.")};metadata["note"] = .string(value)}
   if let tasks=d["subtasks"]{guard let rows=tasks.items,rows.count<=30 else{throw RotamDataError.invalid("AI alt adımları doğrulanamadı.")};let values=try rows.map{row->String in guard let value=row.string?.trimmingCharacters(in:.whitespacesAndNewlines),!value.isEmpty,value.utf16.count<=300,!value.contains("\n")else{throw RotamDataError.invalid("AI alt adımı doğrulanamadı.")};return value};metadata["subtasks"] = .string(values.joined(separator:"\n"))}
   if d["note"] != nil||d["subtasks"] != nil||d["routineTimes"] != nil||d["deadlineDate"] != nil{changes["extraData"] = .string(try JSONValue.object(metadata).canonical())}
   var proposed=try base.changing(changes)
   if d["outcome"]?.string == "COMPLETED" {
    guard allowCompleted,before == nil,date<=PlanDates.key(Date()),(changes["repeatType"]?.string ?? "none")=="none" else{throw RotamDataError.invalid("Tamamlanmış kayıt yalnız geçmişteki veya bugünkü yeni, tek seferlik bir iş için önerilebilir.")}
    proposed=try PlanActions.outcome(proposed,status:"COMPLETED")
   }
   var graph=existing.filter{$0.key != proposed.key};graph.append(proposed);try CoreValidator.validate(graph)
   proposals.append(PlanProposal(plan:proposed,before:before))
  }
  let memoryRows=root["remember"]?.items ?? [];guard memoryRows.count<=5 else{throw RotamDataError.invalid("Çok fazla hafıza önerisi var. Hiçbiri kaydedilmedi.")}
  let memory=try memoryRows.map{row->MemoryProposal in
   guard let d=row.fields,let value=d["text"]?.string?.trimmingCharacters(in:.whitespacesAndNewlines),!value.isEmpty,value.utf16.count<=500 else{throw RotamDataError.invalid("Hafıza önerisi doğrulanamadı.")}
   let before:WireRecord?
   if let uid=d["replaceUid"]?.string{guard let found=memories.first(where:{$0.uid==uid})else{throw RotamDataError.invalid("Değiştirilecek hafıza bulunamadı.")};before=found}else{before=nil}
   return MemoryProposal(text:value,before:before)
  }
  let reply = !proposals.isEmpty ? "\(proposals.count) plan taslağı hazır. Henüz kaydedilmedi; düzenleyip onaylayabilirsin.":!memory.isEmpty ? "Hatırlanacak bilgi önerisi hazır. Kaydetmeden önce onayını bekliyor.":root["reply"]?.string ?? "Taslakları inceleyebilirsin."
  return ParsedAiReply(text:reply,plans:try groupedRoutines(proposals),memories:memory)
 }
}
extension RecordStore {
 public func approve(_ proposals:[PlanProposal])throws {
  let original=all();var result:[WireRecord]=[]
  for p in proposals{
   if let before=p.before{guard original.first(where:{$0.key==before.key})==before else{throw RotamDataError.invalid("Önizlemeden sonra plan değişti. Güncel planla tekrar iste.")};result.append(try PlanActions.preserveSchedule(before,proposed:p.plan))}
   else{
    let candidate=try PortablePlan(p.plan)
    guard !candidate.completed || (candidate.date<=PlanDates.key(Date()) && candidate.fields["repeatType"]?.string=="none") else{throw RotamDataError.invalid("Tamamlanmış iş geleceğe veya rutine dönüştürülemez.")}
    if original.contains(where:{$0.key==p.plan.key || $0.kind == .series && (try? $0.fields()["template"]?.fields?["uid"]?.string)==p.plan.uid}){continue}
    let fields=try p.plan.fields()
    if fields["repeatType"]?.string != "none",fields["repeatType"] != nil{
     result += try RecurrenceRules.make(p.plan,through:max(PlanDates.addDays(PlanDates.key(Date()),400),PlanDates.addDays(fields["date"]?.string ?? "",60)))
    }else{result.append(p.plan)}
   }
  }
  try replaceMany(result,expected:original)
 }
}
