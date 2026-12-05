package com.nihad64.rotam

import com.nihad64.rotam.data.backup.BackupData
import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.data.sync.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28],application=android.app.Application::class)
class SyncEngineTest {
 @Test fun sameAnswerAtDifferentTimesPreservesAuditButDifferentAnswersStillConflict(){
  val p=Plan(id=1,title="Okuma",date="2026-11-10",createdAt=1000,uid="plan")
  fun rows(status:com.nihad64.rotam.domain.usecase.PlanOutcome.Status,minute:Int,amount:Double?=null)=CloudRecords.encode(BackupData(listOf(com.nihad64.rotam.domain.usecase.PlanOutcome.record(p,status,amount,if(amount!=null)20.0 else null,java.time.LocalDateTime.of(2026,11,10,12,minute))),emptyList(),emptyList()))
  val local=rows(com.nihad64.rotam.domain.usecase.PlanOutcome.Status.COMPLETED,1);val remote=rows(com.nihad64.rotam.domain.usecase.PlanOutcome.Status.COMPLETED,2)
  val merged=SyncMerge.merge(emptyMap(),local,remote);assertTrue(merged.canCommit)
  val plan=CloudRecords.decode(merged.records).plans.single();assertTrue(plan.isCompleted);assertEquals(2,org.json.JSONObject(plan.extraData).getJSONArray("outcomeHistory").length())
  assertEquals(merged.records,SyncMerge.merge(emptyMap(),remote,local).records)
  assertFalse(SyncMerge.merge(emptyMap(),local,rows(com.nihad64.rotam.domain.usecase.PlanOutcome.Status.NOT_DONE,2)).canCommit)
  assertFalse(SyncMerge.merge(emptyMap(),rows(com.nihad64.rotam.domain.usecase.PlanOutcome.Status.PARTIAL,1,7.0),rows(com.nihad64.rotam.domain.usecase.PlanOutcome.Status.PARTIAL,2,13.0)).canCommit)
 }
 private fun records(title:String,uid:String="plan")=CloudRecords.encode(BackupData(listOf(Plan(id=1,title=title,date="2026-11-10",createdAt=1000,uid=uid)),emptyList(),emptyList()))
 private class Local(var value:Map<RecordKey,CloudRecord>):SyncLocalStore {
  override suspend fun records()=value
  override suspend fun applyIfUnchanged(expected:Map<RecordKey,CloudRecord>,incoming:Map<RecordKey,CloudRecord>):Boolean {if(value!=expected)return false;value=incoming;return true}
 }
 private class Baseline(var value:SyncEnvelope=SyncEnvelope(0,emptyMap())):SyncBaselineStore {override fun read()=value;override fun write(value:SyncEnvelope){this.value=value}}
 private class Remote(var value:SyncEnvelope=SyncEnvelope(0,emptyMap()),var beforeWrite:()->Unit={}):SyncEndpoint {
  var writes=0
  override suspend fun read()=value
  override suspend fun write(expectedRevision:Long,records:Map<RecordKey,CloudRecord>):Long {if(expectedRevision!=value.revision)throw RemoteChangedException();beforeWrite();writes++;value=SyncEnvelope(value.revision+1,records);return value.revision}
 }
 @Test fun independentFieldsAndGeneratedCreationTimesMergeWithoutReview(){
  val base=records("Önce");val key=base.keys.single()
  fun change(record:CloudRecord,key:String,value:Any)=CloudRecord(record.key,CloudRecords.canonical(org.json.JSONObject(record.body).put(key,value)))
  val local=mapOf(key to change(base.getValue(key),"title","Yeni başlık"));val remote=mapOf(key to change(base.getValue(key),"category","Okuma"))
  val result=SyncMerge.merge(base,local,remote);assertTrue(result.canCommit)
  val fields=org.json.JSONObject(result.records.getValue(key).body);assertEquals("Yeni başlık",fields.getString("title"));assertEquals("Okuma",fields.getString("category"))
  val generated=SyncMerge.merge(emptyMap(),base,mapOf(key to change(base.getValue(key),"createdAt",2000)))
  assertTrue(generated.canCommit)
 }
 @Test fun aRealConflictDoesNotBlockAnotherPlansAutomaticRoundTrip()=runBlocking{
  val original=records("Başlık");val localData=records("Telefon")+records("Yeni yerel plan","new-local")
  val remoteData=records("Mac")+records("Yeni bulut planı","new-remote")
  val local=Local(localData);val remote=Remote(SyncEnvelope(2,remoteData));val baseline=Baseline(SyncEnvelope(1,original));val engine=SyncEngine(local,baseline,remote)
  val review=engine.synchronize() as SyncResult.Conflicts
  assertEquals(1,review.merged.conflicts.size);assertEquals(3,local.value.size);assertEquals(3,remote.value.records.size)
  assertEquals("Telefon",org.json.JSONObject(local.value.getValue(original.keys.single()).body).getString("title"))
  assertEquals("Mac",org.json.JSONObject(remote.value.records.getValue(original.keys.single()).body).getString("title"))
  assertEquals(1,remote.writes)
  engine.synchronize();assertEquals(1,remote.writes)
  assertTrue(engine.resolve(review,true) is SyncResult.Complete)
  assertEquals(local.value,remote.value.records)
 }
 @Test fun perRecordChoicesCanKeepDifferentDevicesAndRequireEveryDecision()=runBlocking{
  val base=records("İlk","a")+records("İkinci","b");val local=Local(records("Telefon A","a")+records("Telefon B","b"));val remote=Remote(SyncEnvelope(2,records("Mac A","a")+records("Mac B","b")));val engine=SyncEngine(local,Baseline(SyncEnvelope(1,base)),remote)
  val review=engine.synchronize() as SyncResult.Conflicts;val a=RecordKey(RecordKind.PLAN,"a");val b=RecordKey(RecordKind.PLAN,"b")
  try{engine.resolve(review,mapOf(a to true));fail()}catch(_:IllegalArgumentException){}
  assertTrue(engine.resolve(review,mapOf(a to true,b to false)) is SyncResult.Complete)
  assertEquals("Telefon A",org.json.JSONObject(local.value.getValue(a).body).getString("title"));assertEquals("Mac B",org.json.JSONObject(local.value.getValue(b).body).getString("title"))
 }
 @Test fun firstUploadAndSecondDeviceRestoreShareStableIdentity()=runBlocking {
  val remote=Remote();val first=Local(records("Korunan plan"));val firstBase=Baseline()
  assertTrue(SyncEngine(first,firstBase,remote).synchronize() is SyncResult.Complete)
  val second=Local(emptyMap());val secondBase=Baseline()
  assertTrue(SyncEngine(second,secondBase,remote).synchronize() is SyncResult.Complete)
  assertEquals(first.value,second.value);assertEquals(1,remote.writes)
 }
 @Test fun localEditDuringUploadIsNotOverwrittenAndBaselineIsNotFalselyAdvanced()=runBlocking {
  val original=records("Önce");val local=Local(original);val baseline=Baseline()
  val remote=Remote(beforeWrite={local.value=records("Ağ beklenirken düzenlendi")})
  assertEquals(SyncResult.LocalChanged,SyncEngine(local,baseline,remote).synchronize())
  assertEquals(records("Ağ beklenirken düzenlendi"),local.value);assertEquals(0,baseline.value.revision)
 }
 @Test fun conflictingVersionsRequireAChoiceAndStaleChoiceCannotOverwriteNewLocalEdit()=runBlocking {
  val base=records("Önce");val local=Local(records("Telefon"));val baseline=Baseline(SyncEnvelope(1,base));val remote=Remote(SyncEnvelope(2,records("Tablet")))
  val engine=SyncEngine(local,baseline,remote);val review=engine.synchronize() as SyncResult.Conflicts
  assertEquals(0,remote.writes);assertEquals(records("Telefon"),local.value)
  local.value=records("Sonraki düzenleme")
  assertEquals(SyncResult.LocalChanged,engine.resolve(review,false));assertEquals(0,remote.writes)
 }
 @Test fun offlineFailureDoesNotEraseLocalChangesOrBaseline()=runBlocking {
  val local=Local(records("Çevrimdışı"));val baseline=Baseline()
  val endpoint=object:SyncEndpoint {override suspend fun read():SyncEnvelope=throw java.io.IOException("offline");override suspend fun write(expectedRevision:Long,records:Map<RecordKey,CloudRecord>)=error("No write expected")}
  try{SyncEngine(local,baseline,endpoint).synchronize();fail()}catch(_:java.io.IOException){}
  assertEquals(records("Çevrimdışı"),local.value);assertEquals(0,baseline.value.revision)
 }
 @Test fun parentDeletionVersusNewLinkedPlanRequiresReviewOfConsistentVersions()=runBlocking {
  val goal=com.nihad64.rotam.data.model.Goal(id=7,uid="goal",title="Hedef",period="weekly",targetCount=3,dueDate="2026-11-16")
  val plan=Plan(id=1,title="Yeni bağlı plan",date="2026-11-11",goalId=7)
  val base=CloudRecords.encode(BackupData(emptyList(),listOf(goal),emptyList()))
  val local=Local(emptyMap())
  val remoteRecords=CloudRecords.encode(BackupData(listOf(plan),listOf(goal),emptyList()))
  val remote=Remote(SyncEnvelope(2,remoteRecords));val baseline=Baseline(SyncEnvelope(1,base))
  val engine=SyncEngine(local,baseline,remote)
  val review=engine.synchronize() as SyncResult.Conflicts
  assertEquals(0,remote.writes);assertEquals(2,review.merged.conflicts.size)
  assertTrue(engine.resolve(review,false) is SyncResult.Complete)
  assertEquals(remoteRecords,local.value)
 }

 @Test fun missingPreviouslySyncedCloudCopyDoesNotDeleteLocalRecords()=runBlocking {
  val data=records("Korunacak kayıt");val local=Local(data);val baseline=Baseline(SyncEnvelope(3,data));val remote=Remote()
  try{SyncEngine(local,baseline,remote).synchronize();fail()}catch(_:IllegalStateException){}
  assertEquals(data,local.value);assertEquals(3,baseline.value.revision);assertEquals(0,remote.writes)
 }

}
