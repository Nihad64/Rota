package com.nihad64.rotam
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.nihad64.rotam.data.db.AppDatabase
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.data.repository.*
import com.nihad64.rotam.data.backup.*
import com.nihad64.rotam.data.sync.*
import com.nihad64.rotam.domain.usecase.*
import com.nihad64.rotam.ui.ai.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28],application=android.app.Application::class)
class GoalTrackingTest {
 private fun db()=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(),AppDatabase::class.java).allowMainThreadQueries().build()
 private fun goal(mode:String="amount",unit:String="sayfa",target:Int=240)=Goal(title="Kitabı bitir",uid="reading",period="weekly",targetCount=target,dueDate="2026-11-29",details=JSONObject().put("mode",mode).put("unit",unit).toString())
 @Test fun bookPositionAndDailyRoutineStayOneLinkedOccurrenceWhenTodayChanges()=runBlocking{
  val db=db();try{
   val ledger=GoalLedger(db);val start=goal(target=1040).copy(details=JSONObject().put("mode","amount").put("unit","sayfa").put("startingAmount",780).put("dailyTarget",20).toString())
   val id=ledger.saveGoal(start);val g=db.goalDao().byId(id)!!
   assertEquals(780.0,GoalTracking.progress(g,emptyList(),emptyList()),0.0)
   assertEquals(1,db.seriesDao().all().size)
   ledger.saveGoal(g,g);assertEquals(1,db.seriesDao().all().size)
   val today=LocalDate.now().toString();val before=db.planDao().all().single{it.date==today}
   val adjustment=PlanIntelligence.goalAdjustment("Kitap okuma hedefim için bugün 40 sayfa okuyacağım",listOf(g),db.planDao().all())!!
   assertEquals(before.uid,adjustment.proposed!!.uid);assertEquals(before,adjustment.before)
   PlanRepository(db).edit(before,adjustment.proposed,EditScope.THIS)
   ledger.saveGoal(g,g) // A goal edit must preserve an explicit one-day override.
   val next=db.planDao().all().single{it.date==today};assertEquals(40.0,JSONObject(next.extraData).getDouble("goalTarget"),0.0)
   assertEquals(20.0,JSONObject(db.planDao().all().first{it.date>today}.extraData).getDouble("goalTarget"),0.0)
   ledger.record(g,7.0,next,uid="unique-seven");ledger.record(g,7.0,next,uid="unique-seven")
   assertEquals(787.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0)
   assertEquals(7.0,JSONObject(db.planDao().byUid(next.uid)!!.extraData).getDouble("completedAmount"),0.0)
   assertEquals(1,db.planDao().all().count{it.date==today})
   ledger.record(g,253.0,uid="finish-book")
   assertFalse(GoalTracking.visiblePlans(db.planDao().all(),listOf(g),db.goalRecordDao().all()).any{it.date>today})
   val stored=db.planDao().all().size;ledger.correct(db.goalRecordDao().byUid("finish-book")!!,reversed=true)
   assertTrue(GoalTracking.visiblePlans(db.planDao().all(),listOf(g),db.goalRecordDao().all()).any{it.date>today});assertEquals(stored,db.planDao().all().size)
  }finally{db.close()}
 }
 @Test fun measuredPlanAddsSevenThenThirteenAndUndoRestoresBothProjections()=runBlocking {
  val db=db();try{val ledger=GoalLedger(db);val id=ledger.saveGoal(goal());val g=db.goalDao().byId(id)!!
   ledger.record(g,87.0,uid="base");val p=ledger.schedule(g,null,"20 sayfa oku",20.0)
   assertEquals(p.uid,ledger.schedule(g,null,"20 sayfa oku",20.0).uid)
   ledger.record(g,7.0,p,uid="seven");ledger.record(g,7.0,p,uid="seven")
   assertEquals(94.0,GoalTracking.progress(g,db.goalRecordDao().all(),db.planDao().all()),0.0)
   assertEquals(PlanOutcome.Status.PARTIAL,PlanOutcome.status(db.planDao().byUid(p.uid)!!))
   ledger.record(g,13.0,p,uid="thirteen");assertTrue(db.planDao().byUid(p.uid)!!.isCompleted)
   assertEquals(107.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0)
   ledger.correct(db.goalRecordDao().byUid("thirteen")!!,reversed=true)
   assertEquals(94.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0)
   assertEquals(7.0,JSONObject(db.planDao().byUid(p.uid)!!.extraData).getDouble("completedAmount"),0.0)
   ledger.record(g,300.0,uid="extra");assertEquals(394.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0)
  }finally{db.close()}
 }
 @Test fun titleOnlyStepsAdvanceWithoutProducingRoadmapInCalendar()=runBlocking {
  val db=db();try{val ledger=GoalLedger(db);val id=ledger.saveGoal(goal("steps","adım"));val g=db.goalDao().byId(id)!!
   assertNull(GoalTracking.next(g,db.goalRecordDao().all()));assertEquals(0,db.planDao().all().size)
   ledger.addStep(g,"Taslak yaz",uid="first");ledger.addStep(g,"Videoyu çek",uid="second")
   val first=GoalTracking.next(g,db.goalRecordDao().all())!!;val p=ledger.schedule(g,first,"Taslak yaz")
   PlanRepository(db).update(PlanOutcome.record(p,PlanOutcome.Status.COMPLETED))
   assertEquals("second",GoalTracking.next(g,db.goalRecordDao().all())!!.uid)
   PlanRepository(db).ensure(LocalDate.now(),LocalDate.now().plusDays(14));assertEquals(1,db.planDao().all().size)
   ledger.addStep(g,"Yayımla",uid="third");assertEquals(1.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0)
  }finally{db.close()}
 }
 @Test fun routineSessionsCountOncePerOccurrenceAndNewPeriodKeepsHistory()=runBlocking {
  val db=db();try{val ledger=GoalLedger(db);val id=ledger.saveGoal(goal("regular","oturum",3));val g=db.goalDao().byId(id)!!
   val repo=PlanRepository(db);val p=repo.create(Plan(title="Konuşma",date="2026-11-25",goalId=g.id,extraData="{\"goalTracking\":true,\"goalTarget\":1}")).single()
   repo.update(PlanOutcome.record(p,PlanOutcome.Status.COMPLETED));val latest=db.planDao().byUid(p.uid)!!;repo.update(PlanOutcome.record(latest,PlanOutcome.Status.COMPLETED))
   assertEquals(1,GoalTracking.logs(g,db.goalRecordDao().all()).size)
   assertEquals(1.0,GoalTracking.progress(g,db.goalRecordDao().all(),db.planDao().all(),LocalDate.parse("2026-11-26")),0.0)
   assertEquals(0.0,GoalTracking.progress(g,db.goalRecordDao().all(),db.planDao().all(),LocalDate.parse("2026-11-30")),0.0)
   assertEquals(1,GoalTracking.logs(g,db.goalRecordDao().all()).size)
   val fresh=db.planDao().byUid(p.uid)!!;val moved=PlanTime.moved(fresh,LocalDate.parse("2026-11-26"));repo.edit(fresh,moved,EditScope.THIS)
   assertEquals(g.id,db.planDao().byUid(p.uid)!!.goalId)
  }finally{db.close()}
 }
 @Test fun formatChangeRequiresExplicitHistoryPreservingRestartAndRoundTripsAllRecords()=runBlocking {
  val db=db();try{val ledger=GoalLedger(db);val id=ledger.saveGoal(goal());val g=db.goalDao().byId(id)!!;ledger.record(g,87.0,uid="base")
   val changed=g.copy(details="{\"mode\":\"regular\",\"unit\":\"oturum\"}")
   try{ledger.saveGoal(changed,g);fail()}catch(_:IllegalStateException){}
   val second=ledger.saveGoal(changed,g,restart=true);assertNotEquals(g.id,second);assertEquals("archived",GoalTracking.state(db.goalDao().byId(g.id)!!))
   val data=BackupData(db.planDao().all(),db.goalDao().all(),db.seriesDao().all(),goalRecords=db.goalRecordDao().all())
   val backup=BackupCodec.decode(BackupCodec.encode(data));assertEquals(data,backup)
   val cloud=CloudRecords.encode(data);assertEquals(cloud,CloudRecords.encode(CloudRecords.decode(SyncEnvelopeCodec.decode(SyncEnvelopeCodec.encode(cloud)))))
   assertEquals(87.0,GoalTracking.progress(db.goalDao().byId(g.id)!!,backup.goalRecords,emptyList()),0.0)
  }finally{db.close()}
 }
 @Test fun fourDailyTimesStayOneRoutineAndEachCheckedSlotStopsOnlyItsOwnReminder()=runBlocking {
  val db=db();try{val repo=PlanRepository(db);val p=ReminderPolicy.withMode(Plan(title="İlaç",date=LocalDate.now().toString(),repeatType="daily",extraData="{\"routineTimes\":[\"09:00\",\"13:00\",\"17:00\",\"21:00\"]}"),ReminderPolicy.Mode.AUTO)
   repo.create(p);assertEquals(1,db.seriesDao().all().size)
   val today=db.planDao().all().single{it.date==p.date};assertEquals(4,ReminderPolicy.events(today,com.nihad64.rotam.data.prefs.Settings()).size)
   repo.routineSlot(today,"09:00",true);val next=db.planDao().byUid(today.uid)!!
   assertEquals(3,ReminderPolicy.events(next,com.nihad64.rotam.data.prefs.Settings()).size);assertFalse(next.isCompleted)
   val template=PlanJson.decode(JSONObject(db.seriesDao().all().single().template));assertFalse(RoutineSlots.checked(template,"09:00"))
  }finally{db.close()}
 }
 @Test fun deadlineCorrectionKeepsDraftAndMakesOneBoundedRoutineWithoutNetwork(){
  val today=LocalDate.parse("2026-11-25");val p=PlanSuggestion(Plan(title="Berichtsheft",date="2026-11-29"))
  val revised=DraftFollowup.revise("pazara kadar bitmesi gerek, pazar yapacağım demek değil",p,today)!!
  assertEquals("2026-11-25",revised.plan.date);assertEquals("2026-11-29",JSONObject(revised.plan.extraData).getString("deadlineDate"))
  val repeated=DraftFollowup.revise("pazara kadar her gün hatırlat",revised,today)!!
  assertEquals("daily",repeated.plan.repeatType);assertEquals("2026-11-29",repeated.plan.repeatUntil)
 }
 @Test fun sharedAppleAndroidLedgerFixtureRoundTripsWithoutLosingStepsOrReversedHistory(){
  val root=JSONObject(javaClass.getResource("/goal-ledger-contract.json")!!.readText());val a=root.getJSONArray("records")
  val records=(0 until a.length()).map{val r=a.getJSONObject(it);CloudRecord(RecordKey(RecordKind.valueOf(r.getString("kind")),r.getString("uid")),r.getString("body"))}.associateBy{it.key}
  val data=CloudRecords.decode(records);val g=data.goals.single{it.uid=="book"}
  assertEquals(94.0,GoalTracking.progress(g,data.goalRecords,data.plans),0.0)
  assertEquals(7.0,GoalTracking.amount("book-today",data.goalRecords),0.0)
  assertEquals(records,CloudRecords.encode(data));assertEquals(records,SyncEnvelopeCodec.decode(SyncEnvelopeCodec.encode(records)))
 }
 @Test fun pausingAndResumingDoesNotDeleteApprovedPlansAndRoutineLinkCoversOnlyRealizedSessions()=runBlocking {
  val db=db();try{val ledger=GoalLedger(db);val id=ledger.saveGoal(goal("regular","oturum",3));val g=db.goalDao().byId(id)!!;val repo=PlanRepository(db)
   val instances=repo.create(Plan(title="Konuşma pratiği",date=LocalDate.now().toString(),repeatType="daily",repeatUntil=LocalDate.now().plusDays(4).toString()))
   ledger.link(instances.first(),g)
   assertTrue(db.planDao().bySeries(instances.first().seriesId).all{it.goalId==g.id})
   assertEquals(0.0,GoalTracking.progress(g,db.goalRecordDao().all(),db.planDao().all()),0.0)
   val p=db.planDao().byUid(instances.first().uid)!!;repo.update(PlanOutcome.record(p,PlanOutcome.Status.COMPLETED))
   assertEquals(1.0,GoalTracking.progress(g,db.goalRecordDao().all(),db.planDao().all()),0.0)
   val paused=g.copy(details=GoalTracking.details(g).put("state","paused").toString());ledger.saveGoal(paused,g)
   try{ledger.schedule(paused,null,"Yeni oturum");fail()}catch(_:IllegalStateException){}
   assertTrue(db.planDao().all().none{it.isDeleted});ledger.saveGoal(g,paused)
   assertEquals(1,GoalTracking.logs(g,db.goalRecordDao().all()).size)
  }finally{db.close()}
 }
 @Test fun repeatedAiTimeDraftsAreOneRoutine(){
  val rows=listOf("09:00","13:00","17:00","21:00").map{PlanSuggestion(Plan(title="İlaç",date="2026-11-26",repeatType="daily",startTime=it))}
  val grouped=AiResponseParser.groupRoutineTimes(rows);assertEquals(1,grouped.size);assertEquals(4,RoutineSlots.times(grouped.single().plan).size);assertNull(grouped.single().plan.startTime)
 }
 @Test fun independentOfflineAmountsMergeAndBothDevicesProjectTheSameResult()=runBlocking {
  val a=db();val b=db();try{
   suspend fun snapshot(db:AppDatabase)=CloudRecords.encode(BackupData(db.planDao().all(),db.goalDao().all(),db.seriesDao().all(),goalRecords=db.goalRecordDao().all()))
   val la=GoalLedger(a);val id=la.saveGoal(goal());val g=a.goalDao().byId(id)!!;val p=la.schedule(g,null,"20 sayfa oku",20.0);val base=snapshot(a)
   val imported=CloudRecords.decode(base);imported.goals.forEach{b.goalDao().insert(it)};b.planDao().insertAll(imported.plans)
   la.record(g,7.0,p,uid="offline-seven");val gb=b.goalDao().byUid(g.uid)!!;GoalLedger(b).record(gb,13.0,b.planDao().byUid(p.uid)!!,uid="offline-thirteen")
   val local=snapshot(a);val remote=snapshot(b);val merged=SyncMerge.merge(base,local,remote);assertTrue(merged.conflicts.isEmpty())
   val ctx=ApplicationProvider.getApplicationContext<Context>();assertTrue(RoomSyncStore(ctx,a).applyIfUnchanged(local,merged.records));assertTrue(RoomSyncStore(ctx,b).applyIfUnchanged(remote,merged.records))
   assertEquals(20.0,GoalTracking.progress(g,a.goalRecordDao().all(),a.planDao().all()),0.0);assertTrue(a.planDao().byUid(p.uid)!!.isCompleted)
   assertEquals(snapshot(a),snapshot(b))
  }finally{a.close();b.close()}
 }
 @Test fun lateReplayCannotUndoAReversalAndIndependentSevenIsStillIndependent()=runBlocking{
  val db=db();try{val l=GoalLedger(db);val id=l.saveGoal(goal());val g=db.goalDao().byId(id)!!;val p=l.schedule(g,null,"20 sayfa oku",20.0);l.record(g,7.0,p,uid="same-operation");l.record(g,7.0,p,uid="same-operation");assertEquals(7.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0);l.correct(db.goalRecordDao().byUid("same-operation")!!,reversed=true);l.record(g,7.0,p,uid="same-operation");assertEquals(0.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0);l.record(g,7.0,p,uid="new-operation");assertEquals(7.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0)}finally{db.close()}
 }

}
