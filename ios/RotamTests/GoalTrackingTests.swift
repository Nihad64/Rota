import XCTest
#if canImport(RotamDomain)
@testable import RotamDomain
#else
@testable import Rotam
#endif
@MainActor final class GoalTrackingTests:XCTestCase {
 private func goal(_ mode:String="amount",unit:String="sayfa",target:Int64=240)throws->WireRecord{try WireRecord(kind:.goal,fields:["uid":.string("reading"),"title":.string("Kitabı bitir"),"period":.string("weekly"),"targetCount":.integer(target),"currentCount":.integer(0),"dueDate":.string("2026-11-29"),"isCompleted":.bool(false),"category":.string("kitap"),"details":.object(["mode":.string(mode),"unit":.string(unit)])])}
 private func root()->URL{FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)}
 func testBookPositionDailyRoutineAndTodayOverridePreserveOneOccurrence()async throws{
  let dir=root();defer{try? FileManager.default.removeItem(at:dir)}
  let store=try RecordStore(directory:dir)
  let g=try goal(target:1040).changing(["details":.object(["mode":.string("amount"),"unit":.string("sayfa"),"startingAmount":.integer(780),"dailyTarget":.integer(20)])])
  _ = try await store.saveTrackedGoal(g,expected:nil)
  let initialRows=await store.all();XCTAssertEqual(try GoalTracking.progress(g,initialRows),780)
  _ = try await store.saveTrackedGoal(g,expected:g)
  var records=await store.all();XCTAssertEqual(records.filter{$0.kind == .series}.count,1)
  let adjustment=try XCTUnwrap(PlanIntelligence.goalAdjustment("Kitap okuma hedefim için bugün 40 sayfa okuyacağım",records:records))
  let before=try XCTUnwrap(adjustment.before),proposed=try XCTUnwrap(adjustment.proposed)
  XCTAssertEqual(before.uid,proposed.uid)
  try await store.updatePlan(proposed,before:before)
  _ = try await store.saveTrackedGoal(g,expected:g) // Preserve today’s explicit override.
  records=await store.all();let plans=try records.filter{$0.kind == .plan}.map(PortablePlan.init),today=PlanDates.key(Date())
  XCTAssertEqual(plans.filter{$0.date==today}.count,1)
  XCTAssertEqual(GoalTracking.numeric(plans.first{$0.date==today}?.metadata["goalTarget"]),40)
  XCTAssertEqual(GoalTracking.numeric(plans.first{$0.date>today}?.metadata["goalTarget"]),20)
  let current=try XCTUnwrap(records.first{$0.key==before.key})
  try await store.recordGoal(g,amount:7,plan:current,uid:"same-seven");try await store.recordGoal(g,amount:7,plan:current,uid:"same-seven")
  let finalRows=await store.all();XCTAssertEqual(try GoalTracking.progress(g,finalRows),787)
  try await store.recordGoal(g,amount:253,uid:"finish-book");let finishedRows=await store.all()
  XCTAssertFalse(PlanPresentation(records:finishedRows).plans.contains{$0.date>today})
  let log=try XCTUnwrap(finishedRows.first{$0.uid=="finish-book"});try await store.correctGoalLog(log,reversed:true)
  let restoredRows=await store.all();XCTAssertTrue(PlanPresentation(records:restoredRows).plans.contains{$0.date>today});XCTAssertEqual(finishedRows.count,restoredRows.count)
 }
 func testSevenThirteenUndoAndRepeatedSendKeepBothTotals()async throws{
  let dir=root();defer{try? FileManager.default.removeItem(at:dir)}
  let store=try RecordStore(directory:dir),g=try goal();try await store.replace(g)
  try await store.recordGoal(g,amount:87,uid:"base")
  let uid=try await store.scheduleGoal(g,step:nil,title:"20 sayfa oku",quantity:20)
  let duplicate=try await store.scheduleGoal(g,step:nil,title:"20 sayfa oku",quantity:20);XCTAssertEqual(uid,duplicate)
  var rows=await store.all();let p=try XCTUnwrap(rows.first{$0.uid==uid})
  try await store.recordGoal(g,amount:7,plan:p,uid:"seven");try await store.recordGoal(g,amount:7,plan:p,uid:"seven")
  rows=await store.all();XCTAssertEqual(94,try GoalTracking.progress(g,rows));XCTAssertEqual("PARTIAL",try PortablePlan(XCTUnwrap(rows.first{$0.uid==uid})).outcome)
  try await store.recordGoal(g,amount:13,plan:p,uid:"thirteen");rows=await store.all()
  XCTAssertEqual(107,try GoalTracking.progress(g,rows));XCTAssertTrue(try PortablePlan(XCTUnwrap(rows.first{$0.uid==uid})).completed)
  try await store.correctGoalLog(XCTUnwrap(rows.first{$0.uid=="thirteen"}),reversed:true);rows=await store.all()
  XCTAssertEqual(94,try GoalTracking.progress(g,rows));XCTAssertEqual(7,GoalTracking.amount(uid,rows))
  try await store.recordGoal(g,amount:300,uid:"overflow");rows=await store.all();XCTAssertEqual(394,try GoalTracking.progress(g,rows))
  let reopened=try RecordStore(directory:dir),restored=await reopened.all();XCTAssertEqual(Set(rows),Set(restored))
 }
 func testTitleOnlyAndStepsNeverScheduleTheNextStepAutomatically()async throws{
  let dir=root();defer{try? FileManager.default.removeItem(at:dir)}
  let store=try RecordStore(directory:dir),g=try goal("steps",unit:"adım");_ = try await store.saveTrackedGoal(g,expected:nil)
  var rows=await store.all();XCTAssertNil(GoalTracking.next(g,rows));XCTAssertEqual(1,rows.count)
  try await store.addGoalStep(g,title:"Taslak yaz");try await store.addGoalStep(g,title:"Videoyu çek")
  rows=await store.all();let step=try XCTUnwrap(GoalTracking.next(g,rows));let uid=try await store.scheduleGoal(g,step:step,title:"Taslak yaz")
  rows=await store.all();let p=try XCTUnwrap(rows.first{$0.uid==uid});try await store.trackedOutcome(p,status:"COMPLETED")
  rows=await store.all();XCTAssertEqual("Videoyu çek",try GoalTracking.next(g,rows)?.fields()["title"]?.string)
  _ = try await store.ensureGoals();rows=await store.all();XCTAssertEqual(1,rows.filter{$0.kind == .plan}.count)
  try await store.addGoalStep(g,title:"Yayımla");rows=await store.all();XCTAssertEqual(3,GoalTracking.target(g,rows));XCTAssertEqual(1,try GoalTracking.progress(g,rows))
 }
 func testRoutineSessionIdentityWeeklyRolloverAndPostponeKeepHistory()async throws{
  let dir=root();defer{try? FileManager.default.removeItem(at:dir)}
  let store=try RecordStore(directory:dir),g=try goal("regular",unit:"oturum",target:3);try await store.replace(g)
  let p=try PortablePlan.make(title:"Konuşma",date:"2026-11-25",uid:"routine-session").changing(["goalUid":.string(g.uid),"extraData":.string("{\"goalTracking\":true,\"goalTarget\":1}")]);try await store.replace(p)
  try await store.trackedOutcome(p,status:"COMPLETED");var rows=await store.all();let done=try XCTUnwrap(rows.first{$0.uid==p.uid})
  try await store.trackedOutcome(done,status:"COMPLETED");rows=await store.all();XCTAssertEqual(1,GoalTracking.logs(g,rows).count)
  XCTAssertEqual(1,try GoalTracking.progress(g,rows,today:"2026-11-26"));XCTAssertEqual(0,try GoalTracking.progress(g,rows,today:"2026-11-30"))
  let moved=try PlanActions.postpone(done,date:"2026-11-26",time:nil);try await store.updatePlan(moved,before:done)
  rows=await store.all();XCTAssertEqual(g.uid,try rows.first{$0.uid==p.uid}?.fields()["goalUid"]?.string);XCTAssertEqual(1,GoalTracking.logs(g,rows).count)
 }
 func testChangingUnitRequiresExplicitRestartAndSyncRoundTripsEvents()async throws{
  let dir=root();defer{try? FileManager.default.removeItem(at:dir)}
  let store=try RecordStore(directory:dir),g=try goal();try await store.replace(g);try await store.recordGoal(g,amount:87,uid:"base")
  let changed=try g.changing(["details":.object(["mode":.string("regular"),"unit":.string("oturum")])])
  do{_ = try await store.saveTrackedGoal(changed,expected:g);XCTFail("Must confirm restart")}catch{}
  let uid=try await store.saveTrackedGoal(changed,expected:g,restart:true);let rows=await store.all()
  XCTAssertNotEqual(uid,g.uid);XCTAssertEqual("archived",GoalTracking.state(try XCTUnwrap(rows.first{$0.uid==g.uid})))
  XCTAssertEqual(Set(rows),Set(try SyncCodec.decode(SyncCodec.encode(rows))))
  XCTAssertEqual(87,try GoalTracking.progress(g,rows))
 }
 func testIndependentOfflineContributionsMergeAndDerivedPlanStatusIsRebuilt()async throws{
  let dirs=[root(),root()];defer{for d in dirs{try? FileManager.default.removeItem(at:d)}}
  let a=try RecordStore(directory:dirs[0]),b=try RecordStore(directory:dirs[1]),g=try goal();try await a.replace(g)
  let uid=try await a.scheduleGoal(g,step:nil,title:"20 sayfa oku",quantity:20),base=await a.all();try await b.replaceMany(base)
  let p=try XCTUnwrap(base.first{$0.uid==uid});try await a.recordGoal(g,amount:7,plan:p,uid:"a-seven");try await b.recordGoal(g,amount:13,plan:p,uid:"b-thirteen")
  let local=await a.all(),remote=await b.all(),merge=try CoreValidator.merge(base:SyncEnvelope(records:base).index(),local:SyncEnvelope(records:local).index(),remote:SyncEnvelope(records:remote).index())
  XCTAssertTrue(merge.conflicts.isEmpty)
  let joined=try GoalTracking.projected(Array(merge.records.values));XCTAssertEqual(20,try GoalTracking.progress(g,joined));XCTAssertTrue(try PortablePlan(XCTUnwrap(joined.first{$0.uid==uid})).completed)
 }
 func testFourTimesOneRoutineAndDeadlineFollowup()throws{
  let p=try PortablePlan(PortablePlan.make(title:"İlaç",date:"2026-11-25").changing(["repeatType":.string("daily"),"extraData":.string("{\"reminderMode\":\"auto\",\"routineTimes\":[\"09:00\",\"13:00\",\"17:00\",\"21:00\"]}")]))
  let all=try RecurrenceRules.make(p.record,through:"2026-11-26");XCTAssertEqual(1,all.filter{$0.kind == .series}.count);XCTAssertEqual(2,all.filter{$0.kind == .plan}.count)
  let day=try PortablePlan(XCTUnwrap(all.first{$0.kind == .plan})),changed=try PortablePlan(RoutineSlots.change(day,time:"09:00",done:true))
  let events=try ReminderRules.events([changed],settings:PortableSettings.defaults,now:PlanDates.instant(day:"2026-11-25",time:"00:00"));XCTAssertEqual(3,events.count);XCTAssertFalse(changed.completed)
  let draft=try PortablePlan.make(title:"Berichtsheft",date:"2026-11-29"),revised=try XCTUnwrap(DraftFollowup.revise("pazara kadar bitmesi gerek",previous:draft,today:"2026-11-25")),routine=try XCTUnwrap(DraftFollowup.revise("pazara kadar her gün hatırlat",previous:revised,today:"2026-11-25"))
  XCTAssertEqual("2026-11-25",try PortablePlan(revised).date);XCTAssertEqual("daily",try routine.fields()["repeatType"]?.string);XCTAssertEqual("2026-11-29",try routine.fields()["repeatUntil"]?.string)
 }
 func testSharedAndroidAppleLedgerFixturePreservesStepsAndReversedHistory()throws{
  #if SWIFT_PACKAGE
  let bundle=Bundle.module
  #else
  let bundle=Bundle(for:GoalTrackingTests.self)
  #endif
  let url=try XCTUnwrap(bundle.url(forResource:"goal-ledger-contract",withExtension:"json"))
  let root=try JSONValue.parse(String(contentsOf:url,encoding:.utf8)),rows=try XCTUnwrap(root.fields?["records"]?.items)
  let records=try rows.map{row->WireRecord in let f=try XCTUnwrap(row.fields);return try WireRecord(kind:XCTUnwrap(WireKind(rawValue:f["kind"]?.string ?? "")),uid:XCTUnwrap(f["uid"]?.string),body:XCTUnwrap(f["body"]?.string))}
  try CoreValidator.validate(records);let goal=try XCTUnwrap(records.first{$0.kind == .goal && $0.uid=="book"})
  XCTAssertEqual(94,try GoalTracking.progress(goal,records));XCTAssertEqual(7,GoalTracking.amount("book-today",records));XCTAssertEqual(Set(records),Set(try SyncCodec.decode(SyncCodec.encode(records))))
 }
 func testMultiTimeAiDraftsBecomeOneRoutine()throws{
  let rows=try ["09:00","13:00","17:00","21:00"].map{time in PlanProposal(plan:try PortablePlan.make(title:"İlaç",date:"2026-11-26",start:time).changing(["repeatType":.string("daily")]))}
  let grouped=try AiDraftParser.groupedRoutines(rows);XCTAssertEqual(1,grouped.count);let p=try PortablePlan(grouped[0].plan);XCTAssertEqual(4,RoutineSlots.times(p).count);XCTAssertNil(p.start)
 }
 func testLateReplayCannotUndoAReversal()async throws{
  let dir=root();defer{try? FileManager.default.removeItem(at:dir)};let store=try RecordStore(directory:dir),g=try goal();try await store.replace(g);let id=try await store.scheduleGoal(g,step:nil,title:"20 sayfa oku",quantity:20);var rows=await store.all();let p=try XCTUnwrap(rows.first{$0.uid==id});try await store.recordGoal(g,amount:7,plan:p,uid:"same-operation");try await store.recordGoal(g,amount:7,plan:p,uid:"same-operation");rows=await store.all();XCTAssertEqual(7,try GoalTracking.progress(g,rows));try await store.correctGoalLog(XCTUnwrap(rows.first{$0.uid=="same-operation"}),reversed:true);try await store.recordGoal(g,amount:7,plan:p,uid:"same-operation");rows=await store.all();XCTAssertEqual(0,try GoalTracking.progress(g,rows));try await store.recordGoal(g,amount:7,plan:p,uid:"new-operation");rows=await store.all();XCTAssertEqual(7,try GoalTracking.progress(g,rows))
 }

}
