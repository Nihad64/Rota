import XCTest
#if canImport(RotamDomain)
@testable import RotamDomain
#else
@testable import Rotam
#endif

@MainActor final class PlanIntelligenceTests:XCTestCase {
 func testReadingAndLanguageCategoriesWithoutNetwork(){XCTAssertEqual("Okuma",PlanIntelligence.quickCategory("20 sayfa oku"));XCTAssertEqual("Almanca",PlanIntelligence.quickCategory("Almanca konuşma pratiği"))}
 func testRankingNeverMovesOrChangesFixedPlans()throws{
  let day="2026-11-24"
  let fixed=try PortablePlan(PortablePlan.make(title:"Ders",date:day,start:"11:00",end:"14:00",uid:"fixed"))
  let a=try PortablePlan(PortablePlan.make(title:"Reels araştır",date:day,uid:"a"))
  let b=try PortablePlan(PortablePlan.make(title:"Evrak",date:day,uid:"b"))
  let done=try PortablePlan(PlanActions.outcome(PortablePlan.make(title:"Bitti",date:day,uid:"done"),status:"COMPLETED"))
  let original=[a,fixed,b,done]
  let result=PlanIntelligence.ordered(original,order:["b","unknown","fixed","done","b","a"])
  XCTAssertEqual(result.map(\.id),["b","fixed","a","done"])
  XCTAssertEqual(result[1].fields,fixed.fields)
  XCTAssertThrowsError(try DayRecommendation.parse(#"{"reply":"Önce evrak","order":["fixed"],"plans":[],"remember":[]}"#,plans:original))
  XCTAssertThrowsError(try DayRecommendation.parse(#"{"reply":"Önce evrak","order":["b","b"],"plans":[],"remember":[]}"#,plans:original))
 }
 func testRetrospectiveCompletionRequiresIntentAndApproval()async throws{
  let today=PlanDates.key(Date()),raw="{\"reply\":\"Hazır\",\"plans\":[{\"title\":\"Kitap okuma\",\"date\":\"\(today)\",\"category\":\"kitap\",\"outcome\":\"COMPLETED\"}]}"
  XCTAssertTrue(PlanIntelligence.retrospective("Bugün kitap okudum ve spor yaptım"))
  XCTAssertTrue(PlanIntelligence.retrospective("Çiçekleri suladım ve mutfağı temizledim"))
  XCTAssertFalse(PlanIntelligence.retrospective("Yarın kitap okuyacağım"))
  XCTAssertThrowsError(try AiDraftParser.parse(raw,existing:[],memories:[]))
  let draft=try AiDraftParser.parse(raw,existing:[],memories:[],allowCompleted:true)
  let p=try PortablePlan(XCTUnwrap(draft.plans.first).plan)
  XCTAssertTrue(p.completed);XCTAssertEqual(p.outcome,"COMPLETED");XCTAssertNil(p.start)
  XCTAssertEqual(p.metadata["outcomeHistory"]?.items?.count,1)
  let root=FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
  defer{try? FileManager.default.removeItem(at:root)}
  let store=try RecordStore(directory:root)
  let before=await store.all();XCTAssertTrue(before.isEmpty)
  try await store.approve(draft.plans)
  let after=await store.all();XCTAssertTrue(try PortablePlan(XCTUnwrap(after.first)).completed)
  let tomorrow=try PlanDates.addDays(today,1)
  XCTAssertThrowsError(try AiDraftParser.parse(raw.replacingOccurrences(of:today,with:tomorrow),existing:[],memories:[],allowCompleted:true))
 }
 func testCategoryAndExamplesUsePersonalHistory()throws{
  XCTAssertEqual(PlanIntelligence.category("Reels araştırması"),"video")
  XCTAssertEqual(PlanIntelligence.category("Ödevlerimi yap"),"ogrenme")
  XCTAssertEqual(PlanIntelligence.category("Evrak işlerini hallet"),"is")
  let plan=try PortablePlan(PortablePlan.make(title:"Keman pratiği",date:"2026-11-23",category:"ogrenme"))
  XCTAssertEqual(PlanIntelligence.category("Keman pratiği",history:[plan]),"ogrenme")
  let examples=PlanIntelligence.examples([plan],seed:0)
  XCTAssertTrue(examples.contains{$0.contains("Keman pratiği")})
  XCTAssertNotEqual(examples,PlanIntelligence.examples([plan],seed:1))
 }
 func testOpenCategoriesSurviveWireAndDraftParsing()throws{
  for label in ["Fotoğrafçılık","Bahçecilik","Seramik"]{
   XCTAssertEqual(PlanIntelligence.validCategory(label),label)
   let record=try PortablePlan.make(title:"Deneme",date:"2026-11-24",category:label)
   XCTAssertEqual(try PortablePlan(record).category,label)
   let synced=try SyncCodec.decode(SyncCodec.encode([record]))
   XCTAssertEqual(try PortablePlan(XCTUnwrap(synced.first)).category,label)
   let raw="{\"reply\":\"Hazır\",\"plans\":[{\"title\":\"Deneme\",\"date\":\"2026-11-24\",\"category\":\"\(label)\",\"outcome\":\"UNKNOWN\"}]}"
   XCTAssertEqual(try PortablePlan(XCTUnwrap(AiDraftParser.parse(raw,existing:[],memories:[]).plans.first).plan).category,label)
  }
  for invalid in ["İki kelime","Spor1","","İş\nSpor",String(repeating:"a",count:33)]{XCTAssertNil(PlanIntelligence.validCategory(invalid))}
  XCTAssertEqual(PlanIntelligence.quickCategory("Çiçekleri sula"),"Bahçecilik")
  XCTAssertEqual(PlanIntelligence.quickCategory("Keman çalış"),"Müzik")
 }
 func testAdviceHasOneBriefSentenceAndNeverRepeatsModelTypos()throws{
  let plan=try PortablePlan(PortablePlan.make(title:String(repeating:"Çiçek ",count:40),date:"2026-11-24",uid:"a"))
  let advice=try DayRecommendation.parse(#"{"reply":"uzuuun yanlis yazilmis metinn","order":["a"],"plans":[],"remember":[]}"#,plans:[plan])
  XCTAssertLessThanOrEqual(advice.text.count,100)
  XCTAssertTrue(advice.text.hasSuffix("ile başlayabilirsin."))
  XCTAssertFalse(advice.text.contains("metinn"))
 }
 func testReviewUsesKnownEndAndNeverReopensAnsweredOrDeletedPlans()throws{
  let now=try PlanDates.instant(day:"2026-11-24",time:"10:00")
  let record=try PortablePlan.make(title:"Okuma",date:"2026-11-24",start:"09:00",end:"10:00")
  XCTAssertTrue(try PortablePlan(record).awaiting(now:now))
  XCTAssertFalse(try PortablePlan(record).awaiting(now:now.addingTimeInterval(-1)))
  for status in ["COMPLETED","NOT_DONE","PARTIAL"]{
   let answered=try PlanActions.outcome(record,status:status,amount:status=="PARTIAL" ? 1:nil,target:status=="PARTIAL" ? 2:nil)
   XCTAssertFalse(try PortablePlan(answered).awaiting(now:now))
  }
  XCTAssertFalse(try PortablePlan(record.changing(["isDeleted":.bool(true)])).awaiting(now:now))
 }

}
