import Foundation

/// Local fallback and personal examples need no network or tracking identifiers.
public enum PlanIntelligence {
 public static func retrospective(_ text:String)->Bool{
  let value=normalize(text)
  return value.range(of:"\\b(yaptim|ettim|okudum|bitirdim|tamamladim|calistim|gittim|hazirladim|hallettim|izledim|kostum|yurudum|ogrendim|completed|finished|did|bitti|tamamlanmis|bitmis|yaptiklarim|[a-z]+(?:dim|dum|tim|tum|dik|duk|tik|tuk))\\b",options:.regularExpression) != nil
 }
 public static func validCategory(_ raw:String)->String?{
  let value=raw.trimmingCharacters(in:.whitespacesAndNewlines)
  guard (2...32).contains(value.count),value.unicodeScalars.allSatisfy({CharacterSet.letters.contains($0)}) else{return nil}
  return value
 }
 public static func categoryLabel(_ raw:String)->String{
  ["kitap":"Okuma","is":"İş","video":"İçerik","spor":"Spor","ibadet":"İbadet","randevu":"Randevu","yemek":"Yemek","ogrenme":"Öğrenme","kisisel":"Kişisel"][raw] ?? raw
 }
 public static func quickCategory(_ title:String,history:[PortablePlan]=[])->String{
  if let prior=history.first(where:{normalize($0.title)==normalize(title)}){return prior.category}
  let text=normalize(title)
  for (word,label) in [("almanca","Almanca"),("ingilizce","İngilizce"),("sayfa","Okuma"),("oku","Okuma"),("temiz","Temizlik"),("sula","Bahçecilik"),("cicek","Bahçecilik"),("fotograf","Fotoğrafçılık"),("keman","Müzik"),("piyano","Müzik"),("alisveris","Alışveriş"),("meditasyon","Meditasyon"),("butce","Finans"),("ucak","Seyahat"),("seyahat","Seyahat"),("kod","Yazılım")]{if text.contains(word){return label}}
  return categoryLabel(category(title,history:history))
 }
 public struct GoalAdjustment:Sendable{public let message:String;public let before:WireRecord?;public let proposed:WireRecord?}
 public static func goalAdjustment(_ text:String,records:[WireRecord],today:String=PlanDates.key(Date()))throws->GoalAdjustment?{
  let normalized=normalize(text)
  guard !retrospective(text),normalized.contains("bugun"),let regex=try? NSRegularExpression(pattern:#"\b(\d+(?:[.,]\d+)?)\s*(sayfa|dakika)\b"#),let match=regex.firstMatch(in:normalized,range:NSRange(normalized.startIndex...,in:normalized)),let nr=Range(match.range(at:1),in:normalized),let ur=Range(match.range(at:2),in:normalized),let amount=Double(normalized[nr].replacingOccurrences(of:",",with:".")),amount>0,amount<=1e9 else{return nil}
  let unit=String(normalized[ur]);let goals=records.filter{$0.kind == .goal && GoalTracking.mode($0)=="amount" && GoalTracking.state($0)=="active" && GoalTracking.unit($0)==unit}
  guard !goals.isEmpty else{return nil}
  let scored=goals.map{g in (g,normalize((try? g.fields()["title"]?.string) ?? "").split(separator:" ").filter{$0.count>=4 && normalized.contains($0)}.count)}.sorted{$0.1>$1.1}
  guard scored.count==1 || scored[0].1>scored[1].1 else{return GoalAdjustment(message:"Hangi hedefin için \(GoalTracking.number(amount)) \(unit) yapmak istiyorsun? Hedefin adını da yaz.",before:nil,proposed:nil)}
  let goal=scored[0].0,title=(try? goal.fields()["title"]?.string) ?? "Hedef"
  let plans=try records.filter{$0.kind == .plan}.map(PortablePlan.init).filter{!$0.deleted && $0.date==today && $0.seriesUID != nil && $0.fields["goalUid"]?.string==goal.uid}
  guard plans.count==1 else{return GoalAdjustment(message:"\(title) için bugünkü rutini seçelim. Hedef ayrıntısından bağlı rutini açabilirsin; ikinci bir plan eklemedim.",before:nil,proposed:nil)}
  let before=plans[0]
  guard before.metadata["goalTracking"]?.boolean==true,!before.completed,!before.skipped else{return GoalAdjustment(message:"Bugünkü okuma zaten yanıtlanmış. Kaydı değiştirmek için planını açabilirsin.",before:nil,proposed:nil)}
  let proposed=try before.changingMetadata(["goalTarget":.number(amount),"goalDailyOverride":.bool(true)]).changing(["title":.string("\(GoalTracking.number(amount)) \(unit) · \(title)")])
  return GoalAdjustment(message:"Yalnız bugünkü miktar \(GoalTracking.number(amount)) \(unit) olacak. Sonraki günlerin rutini aynı kalacak.",before:before.record,proposed:proposed)
 }
 public static func briefAdvice(_ plans:[PortablePlan],order:[String])->String{
  guard let first=order.first.flatMap({id in plans.first{$0.id==id}}) else{return ""}
  let title=first.title.count>72 ? String(first.title.prefix(69))+"…":first.title
  return "“\(title)” ile başlayabilirsin."
 }
 public static let categories=["kitap","is","video","spor","ibadet","randevu","yemek","ogrenme","kisisel"]
 public static func category(_ title:String,history:[PortablePlan]=[])->String {
  let text=normalize(title)
  if let prior=history.first(where:{normalize($0.title)==text && !text.isEmpty}){return prior.category}
  let rules:[(String,[String])]=[("video",["reels","video","edit","kurgu","icerik","youtube","tiktok"]),("kitap",["kitap","okuma","roman"]),("ogrenme",["ders","odev","sinav","almanca","ingilizce","calisma","ogren"]),("spor",["spor","yuruyus","yuru","kosu","antrenman","yoga"]),("ibadet",["namaz","ibadet","kuran"]),("randevu",["doktor","randevu","disci","muayene"]),("yemek",["yemek","kahvalti","tarif","pisir"]),("is",["evrak","toplanti","fatura","proje","musteri","ofis","is basvur"])]
  return rules.first{_,words in words.contains{word in text.split(separator:" ").contains{String($0).hasPrefix(word)} || text.contains(word+" ")}}?.0 ?? "kisisel"
 }
 public static func normalize(_ value:String)->String{value.replacingOccurrences(of:"ı",with:"i").folding(options:[.diacriticInsensitive,.caseInsensitive],locale:Locale(identifier:"en_US_POSIX")).trimmingCharacters(in:.whitespacesAndNewlines)}
 public static func examples(_ history:[PortablePlan],seed:Int,routine:Bool=false)->[String]{
  let titles=Array(NSOrderedSet(array:history.sorted{$0.date>$1.date}.filter{!$0.deleted && $0.date<=PlanDates.key(Date())}.map{$0.title}).array as? [String] ?? []).prefix(12)
  let suffix=routine ? " için haftalık bir rutin hazırlayalım":" için yarın bir plan hazırlayalım"
  var pool=titles.filter{$0.count<=100}.map{$0+suffix}
  pool += routine ? ["Hafta içi sabahları yürüyüş yapmak istiyorum","Haftada üç gün okumaya zaman ayıralım","Pazartesi ve cuma dil çalışacağım"]:["Yarınki işlerimi birlikte düzenleyelim","Bu hafta kendime zaman ayırmak istiyorum","Aklımdaki işleri küçük adımlara bölelim","Yarın için sakin bir gün planlayalım"]
  guard !pool.isEmpty else{return []};let offset=abs(seed % pool.count)
  return (0..<min(2,pool.count)).map{pool[(offset+$0)%pool.count]}
 }
 /// AI can only reorder eligible untimed tasks. Fixed plans keep their exact slots.
 public static func ordered(_ plans:[PortablePlan],order:[String])->[PortablePlan]{
  let eligible=Set(plans.filter{$0.start==nil && $0.end==nil && !$0.completed && !$0.skipped}.map(\.id))
  var seen=Set<String>()
  let ids=order.filter{eligible.contains($0) && seen.insert($0).inserted}
  let byID=Dictionary(plans.map{($0.id,$0)},uniquingKeysWith:{first,_ in first})
  let ranked=ids.compactMap{byID[$0]}+plans.filter{eligible.contains($0.id) && !seen.contains($0.id)}
  var index=0
  return plans.map{p in guard eligible.contains(p.id) else{return p};defer{index+=1};return ranked[index]}
 }
}

public struct DayRecommendation:Sendable {
 public let text:String
 public let order:[String]
 public static func parse(_ raw:String,plans:[PortablePlan])throws->DayRecommendation {
  guard let fields=try JSONValue.parse(raw).fields,let text=fields["reply"]?.string,!text.isEmpty,text.count<=1200,
   let rows=fields["order"]?.items,rows.count<=150,
   (fields["plans"]?.items ?? []).isEmpty,(fields["remember"]?.items ?? []).isEmpty else{throw RotamDataError.invalid("Gün önerisi doğrulanamadı.")}
  let eligible=Set(plans.filter{$0.start==nil && $0.end==nil && !$0.completed && !$0.skipped}.map(\.id))
  let ids=rows.compactMap(\.string)
  guard ids.count==rows.count,Set(ids).count==ids.count,!ids.isEmpty,Set(ids).isSubset(of:eligible) else{throw RotamDataError.invalid("Gün önerisi güncel saatsiz planlarla eşleşmedi.")}
  return DayRecommendation(text:PlanIntelligence.briefAdvice(plans,order:ids),order:ids)
 }
}
