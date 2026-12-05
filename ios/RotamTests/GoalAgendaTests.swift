import XCTest
#if canImport(RotamDomain)
@testable import RotamDomain
#else
@testable import Rotam
#endif

@MainActor final class GoalAgendaTests:XCTestCase {
 private func goal(_ period:String="daily",due:String="2026-11-21",count:Int64=0)throws->WireRecord {
  try WireRecord(kind:.goal,fields:["uid":.string("reading"),"title":.string("20 sayfa oku"),"period":.string(period),"dueDate":.string(due),"targetCount":.integer(20),"currentCount":.integer(count),"category":.string("kitap"),"isCompleted":.bool(false)])
 }
 func testAndroidIdentityAndPeriodBoundaries()throws {
  XCTAssertEqual("69baa3b3-e5de-3186-b972-533f947c73fa",GoalAgenda.entryUID(goal:"reading",day:"2026-11-21"))
  XCTAssertEqual("2026-11-28",try GoalAgenda.periodEnd(goal("weekly"),day:"2026-11-22"))
  XCTAssertEqual("2026-02-28",try GoalAgenda.periodEnd(goal("monthly",due:"2026-01-31"),day:"2026-02-28"))
  XCTAssertEqual("2026-03-31",try GoalAgenda.periodEnd(goal("monthly",due:"2026-01-31"),day:"2026-03-01"))
 }
 func testAgendaCompletionResetsByDayAndLinkedPlanSuppressesDuplicate()throws {
  let g=try goal(),entries=try GoalAgenda.updates([g],today:"2026-11-21",through:"2026-11-22")
  XCTAssertEqual(2,entries.count)
  let completed=try PortablePlan(PlanActions.outcome(entries[0],status:"COMPLETED"))
  XCTAssertEqual(20,try GoalAgenda.progress(g,plans:[completed],today:"2026-11-21"))
  XCTAssertEqual(0,try GoalAgenda.progress(g,plans:[completed],today:"2026-11-22"))
  let linked=try PortablePlan.make(title:"Kütüphanede oku",date:"2026-11-21").changing(["goalUid":.string(g.uid)])
  let hidden=try GoalAgenda.updates([g,entries[0],linked],today:"2026-11-21",through:"2026-11-21")
  XCTAssertEqual(true,try PortablePlan(XCTUnwrap(hidden.first)).deleted)
 }
 func testProgressAndAutomaticAgendaPersistWithoutDuplicating()async throws {
  let root=FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
  defer{try? FileManager.default.removeItem(at:root)}
  let store=try RecordStore(directory:root),g=try goal()
  try await store.replace(g);try await store.ensureGoals(today:"2026-11-21",through:"2026-11-22")
  try await store.ensureGoals(today:"2026-11-21",through:"2026-11-22")
  var rows=await store.all();XCTAssertEqual(3,rows.count)
  try await store.adjustGoal(g,amount:5,today:"2026-11-21")
  rows=await store.all();let changed=try XCTUnwrap(rows.first{$0.kind == .goal})
  XCTAssertEqual(5,try GoalAgenda.progress(changed,plans:rows.filter{$0.kind == .plan}.map(PortablePlan.init),today:"2026-11-21"))
  XCTAssertThrowsError(try CoreValidator.validate([g]+rows.filter{$0.kind == .plan}.map{try $0.changing(["goalUid":.string("missing")])}))
  let reopened=try RecordStore(directory:root),same=await reopened.all();XCTAssertEqual(Set(rows.map(\.key)),Set(same.map(\.key)))
 }
 func testGoalEditAndDeleteKeepCompletedHistoryAndClearLinks()async throws {
  let root=FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
  defer{try? FileManager.default.removeItem(at:root)}
  let store=try RecordStore(directory:root),g=try goal()
  try await store.replace(g);try await store.ensureGoals(today:"2026-11-21",through:"2026-11-22")
  var rows=await store.all()
  let entry=try XCTUnwrap(rows.first{$0.kind == .plan && (try? $0.fields()["date"]?.string)=="2026-11-21"})
  let completed=try PlanActions.outcome(entry,status:"COMPLETED");try await store.replace(completed,expected:entry)
  let edited=try g.changing(["title":.string("Yeni hedef")]);try await store.saveGoal(edited,expected:g,today:"2026-11-21")
  rows=await store.all()
  XCTAssertEqual("20 sayfa oku",try PortablePlan(XCTUnwrap(rows.first{$0.key==completed.key})).title)
  XCTAssertEqual("Yeni hedef",try PortablePlan(XCTUnwrap(rows.first{$0.kind == .plan && (try? $0.fields()["date"]?.string)=="2026-11-22"})).title)
  do{try await store.deleteGoal(g,today:"2026-11-21");XCTFail("Stale deletion must fail")}catch{}
  try await store.deleteGoal(edited,today:"2026-11-21")
  rows=await store.all();try CoreValidator.validate(rows)
  XCTAssertFalse(rows.contains{$0.kind == .goal})
  let plans=try rows.filter{$0.kind == .plan}.map(PortablePlan.init)
  XCTAssertTrue(plans.contains{$0.completed && !$0.deleted});XCTAssertTrue(plans.allSatisfy{$0.fields["goalUid"]==nil})
  XCTAssertTrue(plans.filter{$0.date>="2026-11-22"}.allSatisfy(\.deleted))
 }

}
