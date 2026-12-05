package com.nihad64.rotam
import com.nihad64.rotam.security.*
import com.nihad64.rotam.data.sync.*
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.ui.ai.*
import com.nihad64.rotam.domain.usecase.PlanTime
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.nio.file.Files
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28],application=android.app.Application::class)
class SecurityBoundaryTest {
 @Test fun boundDatasetCannotCrossAccountOrSignOut(){Assert.assertTrue(DatasetPolicy.allowed(null,null));Assert.assertTrue(DatasetPolicy.allowed(null,"a"));Assert.assertTrue(DatasetPolicy.allowed("a","a"));Assert.assertFalse(DatasetPolicy.allowed("a","b"));Assert.assertFalse(DatasetPolicy.allowed("a",null))}
 @Test fun cloudTypesUnknownFieldsAndDepthAreRejected(){
  val base=CloudRecords.encode(com.nihad64.rotam.data.backup.BackupData(listOf(Plan(id=1,title="Synthetic",date="2026-11-28")),emptyList(),emptyList())).values.single()
  for((key,value)in listOf("isCompleted" to "true","focusSeconds" to "7","role" to "admin","ownerUid" to "other")){
   val poisoned=base.copy(body=JSONObject(base.body).put(key,value).toString());Assert.assertTrue(runCatching{CloudRecords.decode(mapOf(poisoned.key to poisoned))}.isFailure)
  }
  Assert.assertTrue(runCatching{InputBounds.json("[".repeat(65)+"0"+"]".repeat(65))}.isFailure)
  InputBounds.json("{\"text\":\"[[[[\\\"{{{{\"}")
 }
 @Test fun byteLimitsAcceptShortResponsesAndStopOversize(){Assert.assertArrayEquals(byteArrayOf(1,2),InputBounds.read(ByteArrayInputStream(byteArrayOf(1,2)),10));Assert.assertTrue(runCatching{InputBounds.read(ByteArrayInputStream(ByteArray(20)),10)}.isFailure)}
 @Test fun burstControlsAreOwnerScopedAndRecoverWithoutNetwork(){var clock=0L;val gate=AiRequestGate{clock};gate.admit("a","category");Assert.assertTrue(runCatching{gate.admit("a","category")}.isFailure);gate.admit("b","category");clock+=1000;gate.admit("a","category");clock+=61000;gate.admit("a","category")}
 @Test fun pendingPreviewRetainsProposalIdButNeverCrossesAccountOrMode()=runBlocking{
  val dir=Files.createTempDirectory("rotam-private-draft").toFile();try{
   val p=Plan(title="20 sayfa oku",date="2026-11-28",category="Okuma");val original=AiDraft("followup","",listOf(ChatMessage(1,false,"Taslak",listOf(PlanSuggestion(p)))))
   val store=AiDraftStore(dir);store.update("a",original);store.flush("a");store.update("a",AiDraft("rutin"),true);store.flush("a",true)
   val reopened=AiDraftStore(dir);Assert.assertEquals(p.uid,reopened.load("a").messages.single().suggestions.single().plan.uid);Assert.assertEquals("rutin",reopened.load("a",true).input);Assert.assertEquals(AiDraft(),reopened.load("b"));Assert.assertEquals(AiDraft(),reopened.load(null))
  }finally{dir.deleteRecursively()}
 }
 @Test fun oneOperationFromTwoDevicesMergesOnceButDifferentOperationsStaySeparate(){
  fun row(uid:String,time:Long)=CloudRecord(RecordKey(RecordKind.GOAL_LOG,uid),"""{"uid":"$uid","goalUid":"g","amount":7,"unit":"sayfa","date":"2026-11-28","createdAt":$time,"reversed":false}""")
  val a=row("same-operation",1);val b=row("same-operation",2);val merged=SyncMerge.merge(emptyMap(),mapOf(a.key to a),mapOf(b.key to b));Assert.assertTrue(merged.canCommit);Assert.assertEquals(1,merged.records.size)
  val other=row("another-operation",2);Assert.assertEquals(2,SyncMerge.merge(emptyMap(),mapOf(a.key to a),mapOf(other.key to other)).records.size)
 }
 @Test fun invalidBackupNeverClearsExistingDatabase()=runBlocking{
  val context=androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
  val db=androidx.room.Room.inMemoryDatabaseBuilder(context,com.nihad64.rotam.data.db.AppDatabase::class.java).allowMainThreadQueries().build()
  try{
   val keep=Plan(id=1,title="Keep offline",date="2026-11-28");db.planDao().insert(keep)
   val store=com.nihad64.rotam.data.backup.BackupStore(context,db)
   val invalid=com.nihad64.rotam.data.backup.BackupData(listOf(keep.copy(date="invalid")),emptyList(),emptyList())
   Assert.assertTrue(runCatching{store.restore(invalid)}.isFailure)
   Assert.assertEquals(listOf(keep),db.planDao().all())
  }finally{db.close()}
 }

}
