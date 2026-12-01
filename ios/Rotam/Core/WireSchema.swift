import Foundation
public enum WireSchema {
 private static let planStrings:Set<String>=["uid","title","category","date","startTime","endTime","endDate","repeatType","repeatDays","repeatUntil","extraData","originalDate","reminderTime","goalUid","seriesUid"]
 private static let planBools:Set<String>=["isCompleted","isSkipped","isDeleted","monthLastDay","reminderEnabled","remindAtEnd"]
 private static let planInts:Set<String>=["repeatEvery","createdAt","focusSeconds","reminderMinutes"]
 private static func check(_ d:[String:JSONValue],allowed:Set<String>,strings:Set<String>=[],bools:Set<String>=[],ints:Set<String>=[])throws{
  guard Set(d.keys).isSubset(of:allowed)else{throw RotamDataError.invalid("Kayıtta tanınmayan alan var; veri korunuyor.")}
  for key in strings{if let v=d[key],v != .null,v.string==nil{throw RotamDataError.invalid("Kayıt metin türü geçersiz.")}}
  for key in bools{if let v=d[key],v.boolean==nil{throw RotamDataError.invalid("Kayıt doğru/yanlış türü geçersiz.")}}
  for key in ints{if let v=d[key],v.integer==nil{throw RotamDataError.invalid("Kayıt tam sayı türü geçersiz.")}}
 }
 public static func plan(_ d:[String:JSONValue])throws{try check(d,allowed:planStrings.union(planBools).union(planInts),strings:planStrings,bools:planBools,ints:planInts)}
 public static func record(_ kind:WireKind,_ d:[String:JSONValue])throws{switch kind{
 case .plan:try plan(d)
 case .goal:
  try check(d,allowed:["uid","title","period","targetCount","currentCount","category","dueDate","isCompleted","details"],strings:["uid","title","period","category","dueDate"],bools:["isCompleted"],ints:["targetCount","currentCount"])
  if let details=d["details"],details.fields==nil{throw RotamDataError.invalid("Hedef ayrıntısı geçersiz.")}
  for key in ["startingAmount","dailyTarget"]{if let value=d["details"]?.fields?[key]{guard value.integer != nil || {if case .number=value{return true};return false}() else{throw RotamDataError.invalid("Hedef miktarı sayı olmalı.")}}}
 case .series:
  try check(d,allowed:["uid","anchor","untilDate","template"],strings:["uid","anchor","untilDate"]);if let t=d["template"]?.fields{try plan(t)}
 case .memory:try check(d,allowed:["uid","ownerUid","text","createdAt","updatedAt","isDeleted"],strings:["uid","ownerUid","text"],bools:["isDeleted"],ints:["createdAt","updatedAt"])
 case .goalStep:
  try check(d,allowed:["uid","goalUid","title","position","minutes","blocker","criterion","dependsOn","deleted"],strings:["uid","goalUid","title","blocker"],bools:["criterion","deleted"],ints:["position","minutes"])
  if let v=d["dependsOn"]{guard let a=v.items,a.count<=100,a.allSatisfy({$0.string != nil})else{throw RotamDataError.invalid("Adım bağımlılığı geçersiz.")}}
 case .goalLog:
  try check(d,allowed:["uid","goalUid","stepUid","planUid","amount","unit","date","createdAt","reversed","deleted","planTitle","stepTitle","sourceLogUid"],strings:["uid","goalUid","stepUid","planUid","unit","date","planTitle","stepTitle","sourceLogUid"],bools:["reversed","deleted"],ints:["createdAt"])
  guard let amount=d["amount"],amount.integer != nil || {if case .number=amount{return true};return false}()else{throw RotamDataError.invalid("İlerleme miktarı sayı olmalı.")}
 case .preference:break
 }}
}
