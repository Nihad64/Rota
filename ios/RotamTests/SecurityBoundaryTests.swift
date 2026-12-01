import XCTest
#if canImport(RotamDomain)
@testable import RotamDomain
#else
@testable import Rotam
#endif
@MainActor final class SecurityBoundaryTests:XCTestCase {
 func testBoundDatasetRejectsOtherAccountAndSignedOut(){XCTAssertTrue(DatasetPolicy.allowed(bound:nil,active:nil));XCTAssertTrue(DatasetPolicy.allowed(bound:"a",active:"a"));XCTAssertFalse(DatasetPolicy.allowed(bound:"a",active:"b"));XCTAssertFalse(DatasetPolicy.allowed(bound:"a",active:nil))}
 func testUnknownFieldsWrongTypesAndJsonNestingAreRejected()throws{
  let p=try PortablePlan.make(title:"Synthetic",date:"2026-11-28")
  for(k,v)in [("isCompleted",JSONValue.string("true")),("focusSeconds",.string("7")),("role",.string("admin")),("ownerUid",.string("other"))]{XCTAssertThrowsError(try CoreValidator.validate([p.changing([k:v])]))}
  XCTAssertThrowsError(try JSONValue.parse(String(repeating:"[",count:65)+"0"+String(repeating:"]",count:65)))
  XCTAssertNoThrow(try JSONValue.parse(#"{"text":"[[[[\"{{{{"}"#))
 }
 func testPrimaryPlanStepCannotReferToAnotherGoal()throws{
  func goal(_ uid:String)throws->WireRecord{try WireRecord(kind:.goal,fields:["uid":.string(uid),"title":.string(uid),"period":.string("weekly"),"targetCount":.integer(1),"currentCount":.integer(0),"dueDate":.string("2026-11-28"),"details":.object(["mode":.string("steps")])])}
  let a=try goal("a"),b=try goal("b"),step=try WireRecord(kind:.goalStep,fields:["uid":.string("step"),"goalUid":.string("b"),"title":.string("Synthetic"),"position":.integer(0)]),plan=try PortablePlan.make(title:"Synthetic",date:"2026-11-28").changing(["goalUid":.string("a"),"extraData":.string(#"{"goalStepUid":"step"}"#)])
  XCTAssertThrowsError(try CoreValidator.validate([a,b,step,plan]))
  XCTAssertNoThrow(try CoreValidator.validate([a,b,step,plan.changing(["goalUid":.string("b")])]))
 }
 func testBurstGateIsOwnerScopedAndExpires()throws{var gate=AiRequestGate();try gate.admit(owner:"a",kind:"category",now:0);XCTAssertThrowsError(try gate.admit(owner:"a",kind:"category",now:0));try gate.admit(owner:"b",kind:"category",now:0);try gate.admit(owner:"a",kind:"category",now:61)}
 func testSameReceiptDoesNotDoubleCountButIndependentReceiptsRemain()throws{
  func row(_ uid:String,_ time:Int64)throws->WireRecord{try WireRecord(kind:.goalLog,fields:["uid":.string(uid),"goalUid":.string("g"),"amount":.integer(7),"unit":.string("sayfa"),"date":.string("2026-11-28"),"createdAt":.integer(time),"reversed":.bool(false)])}
  let a=try row("same",1),b=try row("same",2),other=try row("other",2)
  let merged=ThreeWayMerge.merge(base:[:],local:[a.key:a],remote:[b.key:b]);XCTAssertTrue(merged.conflicts.isEmpty);XCTAssertEqual(1,merged.records.count)
  XCTAssertEqual(2,ThreeWayMerge.merge(base:[:],local:[a.key:a],remote:[other.key:other]).records.count)
 }
 func testPrivateDraftConversationSurvivesRestartAndDifferentUrlsRemainEmpty()async throws{
  let dir=FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString);defer{try? FileManager.default.removeItem(at:dir)};let store=try RecordStore(directory:dir);let a=dir.appendingPathComponent("draft-a.json"),b=dir.appendingPathComponent("draft-b.json"),data=Data("synthetic preview IDs".utf8)
  try await store.saveDraft(url:a,input:"followup",pending:"",revision:1,conversation:data);let reopened=try RecordStore(directory:dir),restored=try await reopened.loadDraft(url:a),foreign=try await reopened.loadDraft(url:b);XCTAssertEqual(data,restored.conversation);XCTAssertTrue(foreign.input.isEmpty);XCTAssertNil(foreign.conversation)
 }
 func testRoutineApprovalRetryDoesNotDuplicateOrResetCompletedOccurrence()async throws{
  let dir=FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString);defer{try? FileManager.default.removeItem(at:dir)};let store=try RecordStore(directory:dir)
  let proposal=try PortablePlan.make(title:"Synthetic routine",date:PlanDates.key(Date()),uid:"stable-proposal").changing(["repeatType":.string("daily")]);try await store.approve([PlanProposal(plan:proposal)]);var rows=await store.all();let count=rows.count,first=try XCTUnwrap(rows.first{$0.kind == .plan});try await store.trackedOutcome(first,status:"COMPLETED");try await store.approve([PlanProposal(plan:proposal)]);rows=await store.all();XCTAssertEqual(count,rows.count);XCTAssertEqual(1,rows.filter{$0.kind == .series}.count);XCTAssertTrue(try PortablePlan(XCTUnwrap(rows.first{$0.key==first.key})).completed)
 }
}
