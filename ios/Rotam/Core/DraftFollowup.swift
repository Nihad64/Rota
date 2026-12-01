import Foundation
public enum DraftFollowup {
 public static func deadline(_ text:String,today:String)throws->String?{
  let n=PlanIntelligence.normalize(text),names=["pazartesi","sali","carsamba","persembe","cuma","cumartesi","pazar"]
  guard let index=names.firstIndex(where:{name in n.range(of:"\\b\(name)(?:ya|ye|a|e)? kadar\\b",options:.regularExpression) != nil || n.range(of:"son (?:gun|tarih) \(name)\\b",options:.regularExpression) != nil})else{return nil}
  var c=Calendar(identifier:.gregorian);c.timeZone=TimeZone(secondsFromGMT:0)!;let day=try PlanDates.day(today),weekday=(c.component(.weekday,from:day)+5)%7
  return try PlanDates.addDays(today,(index-weekday+7)%7)
 }
 public static func revise(_ text:String,previous:WireRecord,today:String)throws->WireRecord?{
  guard let due=try deadline(text,today:today)else{return nil}
  let p=try PortablePlan(previous),n=PlanIntelligence.normalize(text);var m=p.metadata;m["deadlineDate"] = .string(due)
  var changes:[String:JSONValue]=["extraData":.string(try JSONValue.object(m).canonical())]
  if n.contains("her gun") || n.contains("hergun"){changes["date"] = .string(today);changes["repeatType"] = .string("daily");changes["repeatUntil"] = .string(due)}
  else if p.date==due,p.start==nil,p.end==nil{changes["date"] = .string(today)}
  return try previous.changing(changes)
 }
}
