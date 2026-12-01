import XCTest
#if canImport(RotamDomain)
@testable import RotamDomain
#else
@testable import Rotam
#endif

@MainActor final class PresentationSyncTests:XCTestCase {
 func testExplicitPostponeTimeSchedulesAnUntimedPlanWithoutChangingItsIdentity()throws{
  let original=try PortablePlan.make(title:"Evrak",date:"2026-11-29",uid:"untimed",createdAt:0)
  let moved=try PortablePlan(PlanActions.postpone(original,date:"2026-11-30",time:"14:35"))
  XCTAssertEqual(moved.id,"untimed");XCTAssertEqual(moved.start,"14:35");XCTAssertNil(moved.end)
  XCTAssertNil(try PortablePlan(PlanActions.postpone(original,date:"2026-11-30",time:nil)).start)
 }
 func testSameAnswerAtDifferentTimesKeepsAuditAndRealDisagreements()throws{
  let p=try PortablePlan.make(title:"Okuma",date:"2026-11-29",uid:"same",createdAt:0)
  let a=try PlanActions.outcome(p,status:"COMPLETED",now:Date(timeIntervalSince1970:1000)),b=try PlanActions.outcome(p,status:"COMPLETED",now:Date(timeIntervalSince1970:1100))
  let merged=ThreeWayMerge.merge(base:[:],local:[a.key:a],remote:[b.key:b]);XCTAssertTrue(merged.conflicts.isEmpty)
  let result=try PortablePlan(XCTUnwrap(merged.records[p.key]));XCTAssertTrue(result.completed);XCTAssertEqual(result.metadata["outcomeHistory"]?.items?.count,2)
  XCTAssertEqual(merged.records,ThreeWayMerge.merge(base:[:],local:[b.key:b],remote:[a.key:a]).records)
  let no=try PlanActions.outcome(p,status:"NOT_DONE");XCTAssertEqual(ThreeWayMerge.merge(base:[:],local:[a.key:a],remote:[no.key:no]).conflicts.count,1)
  let seven=try PlanActions.outcome(p,status:"PARTIAL",amount:7,target:20),thirteen=try PlanActions.outcome(p,status:"PARTIAL",amount:13,target:20)
  XCTAssertEqual(ThreeWayMerge.merge(base:[:],local:[seven.key:seven],remote:[thirteen.key:thirteen]).conflicts.count,1)
 }
 func testIndependentFieldsAndRoutineCreationTimesMerge()throws{
  let p=try PortablePlan.make(title:"Önce",date:"2026-11-29",uid:"same",createdAt:0)
  let local=try p.changing(["title":.string("Yeni başlık")]),remote=try p.changing(["category":.string("Okuma")])
  let merged=ThreeWayMerge.merge(base:[p.key:p],local:[p.key:local],remote:[p.key:remote])
  XCTAssertTrue(merged.conflicts.isEmpty)
  XCTAssertEqual(try merged.records[p.key]?.fields()["title"]?.string,"Yeni başlık")
  XCTAssertEqual(try merged.records[p.key]?.fields()["category"]?.string,"Okuma")
  let generated=ThreeWayMerge.merge(base:[:],local:[p.key:p],remote:[p.key:try p.changing(["createdAt":.integer(1000)])])
  XCTAssertTrue(generated.conflicts.isEmpty)
 }
 func testEachRealConflictCanKeepADifferentDevicesVersion()throws{
  let a=try PortablePlan.make(title:"İlk",date:"2026-11-29",uid:"a",createdAt:0),b=try PortablePlan.make(title:"İkinci",date:"2026-11-29",uid:"b",createdAt:0)
  let la=try a.changing(["title":.string("Telefon A")]),lb=try b.changing(["title":.string("Telefon B")]),ra=try a.changing(["title":.string("Mac A")]),rb=try b.changing(["title":.string("Mac B")])
  let merged=ThreeWayMerge.merge(base:[a.key:a,b.key:b],local:[a.key:la,b.key:lb],remote:[a.key:ra,b.key:rb])
  XCTAssertEqual(merged.conflicts.count,2);XCTAssertThrowsError(try merged.choosing([a.key:true]))
  let chosen=try merged.choosing([a.key:true,b.key:false]);XCTAssertEqual(chosen[a.key],la);XCTAssertEqual(chosen[b.key],rb)
 }
 func testCachedAgendaAdvancesWithClockAndPreservesOrdering()throws{
  let day="2026-11-23",early=try PlanDates.instant(day:day,time:"08:00")
  let a=try PortablePlan.make(title:"A",date:day,start:"08:30",end:"09:00",uid:"a",createdAt:1)
  let b=try PortablePlan.make(title:"B",date:day,start:"08:30",end:"09:00",uid:"b",createdAt:1)
  let deleted=try a.changing(["uid":.string("deleted"),"isDeleted":.bool(true)])
  var index=PlanPresentation(records:[b,deleted,a],now:early)
  XCTAssertEqual(index.plans.map(\.id),["a","b"])
  XCTAssertEqual(index.today.map(\.id),["a","b"])
  XCTAssertTrue(index.pending.isEmpty)
  XCTAssertFalse(index.refresh(now:early.addingTimeInterval(30)))
  XCTAssertTrue(index.refresh(now:try PlanDates.instant(day:day,time:"09:01")))
  XCTAssertEqual(index.pending.map(\.id),["a","b"])
  XCTAssertTrue(index.refresh(now:try PlanDates.instant(day:"2026-11-24",time:"08:00")))
  XCTAssertTrue(index.today.isEmpty)
 }
 func testUnchangedCloudSnapshotDoesNotRewriteDiskOrBackup()async throws{
  let root=FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
  defer{try? FileManager.default.removeItem(at:root)}
  let store=try RecordStore(directory:root),p=try PortablePlan.make(title:"Plan",date:"2026-11-23")
  try await store.bind("test-owner");try await store.replace(p)
  let envelope=SyncEnvelope(revision:1,records:[p])
  let first=try await store.applyRemote(expected:[p],incoming:[p],baseline:envelope,owner:"test-owner")
  XCTAssertTrue(first)
  let file=root.appendingPathComponent("records.json")
  // A sentinel modification date detects even an identical atomic rewrite.
  let sentinel=Date(timeIntervalSince1970:1000)
  try FileManager.default.setAttributes([.modificationDate:sentinel],ofItemAtPath:file.path)
  let second=try await store.applyRemote(expected:[p],incoming:[p],baseline:envelope,owner:"test-owner")
  XCTAssertTrue(second)
  XCTAssertEqual(try FileManager.default.attributesOfItem(atPath:file.path)[.modificationDate] as? Date,sentinel)
  XCTAssertFalse(FileManager.default.fileExists(atPath:root.appendingPathComponent("before-cloud-sync.json").path))
  let changed=try p.changing(["title":.string("Yeni başlık")])
  let applied=try await store.applyRemote(expected:[p],incoming:[changed],baseline:SyncEnvelope(revision:2,records:[changed]),owner:"test-owner")
  XCTAssertTrue(applied)
  XCTAssertTrue(FileManager.default.fileExists(atPath:root.appendingPathComponent("before-cloud-sync.json").path))
 }
}
