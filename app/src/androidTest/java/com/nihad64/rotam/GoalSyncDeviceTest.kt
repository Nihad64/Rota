package com.nihad64.rotam
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nihad64.rotam.data.repository.GoalGraph
import com.nihad64.rotam.data.repository.GoalTracking as GT
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import com.nihad64.rotam.data.sync.CloudStatus
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class GoalSyncDeviceTest {
 @Test fun actualMacAndAndroidShareGraphPartialRecordsAndUndoAutomatically()=runBlocking{
  Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("rotamCrossDevice")=="true")
  check(BuildConfig.APPLICATION_ID=="com.rota.app")
  val c=RotamApp.container;c.initialize();val root="verification-goal-20261126-3f725";val thirteen=root+"-thirteen"
  suspend fun waitUntil(condition:suspend ()->Boolean){withTimeout(140000){var tries=0;while(!condition()){if(tries++%25==0){val status=c.sync.status.value;InstrumentationRegistry.getInstrumentation().sendStatus(0,android.os.Bundle().apply{putString("stream","GOAL_SYNC waiting status=${status.javaClass.simpleName} enabled=${c.sync.enabledForCurrentAccount()} testGoal=${c.db.goalDao().all().any{it.uid==root}} reason=${(status as? CloudStatus.Error)?.message.orEmpty()}\n")})};delay(200)}}}
  waitUntil{c.sync.enabledForCurrentAccount()&&c.db.goalDao().all().any{it.uid==root&&GT.state(it)=="active"}}
  val goal=c.db.goalDao().all().first{it.uid==root};val child=c.db.goalDao().all().first{it.uid==root+"-child"};Assert.assertEquals(root,GoalGraph.parent(child));Assert.assertTrue(c.db.goalRecordDao().all().any{it.uid==root+"-step"})
  val plan=c.db.planDao().all().first{it.goalId==goal.id};c.goalLedger.record(goal,7.0,plan,uid=root+"-seven")
  waitUntil{GT.progress(goal,c.db.goalRecordDao().all(),emptyList())==20.0}
  Assert.assertTrue(c.db.planDao().byUid(plan.uid)!!.isCompleted)
  c.goalLedger.correct(c.db.goalRecordDao().all().first{it.uid==thirteen},reversed=true)
  waitUntil{c.db.goalDao().all().firstOrNull{it.uid==root}?.let{GT.state(it)=="deleted"}==true}
  Assert.assertTrue(c.db.planDao().byUid(plan.uid)!!.isDeleted)
  InstrumentationRegistry.getInstrumentation().sendStatus(0,android.os.Bundle().apply{putString("stream","GOAL_SYNC androidGraphReceived=true macThirteenReceived=true cleanupReceived=true\n")})
 }
 @Test fun inspectReviewWithoutResolvingOrWriting()=runBlocking{
  Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("rotamSyncReview")=="true");check(BuildConfig.APPLICATION_ID=="com.rota.app");val c=RotamApp.container;c.initialize()
  val review=withTimeout(20000){c.sync.status.first{it is CloudStatus.Review}} as CloudStatus.Review
  fun keys(record:com.nihad64.rotam.data.sync.CloudRecord?)=record?.body?.let{org.json.JSONObject(it)}
  for(conflict in review.conflicts){val a=keys(conflict.local);val b=keys(conflict.remote);val fields=((a?.keys()?.asSequence()?.toList().orEmpty())+(b?.keys()?.asSequence()?.toList().orEmpty())).distinct().filter{a?.opt(it)?.toString()!=b?.opt(it)?.toString()};var metadata="";if("extraData" in fields){val x=org.json.JSONObject(a?.optString("extraData","{}")?:"{}");val y=org.json.JSONObject(b?.optString("extraData","{}")?:"{}");metadata=(x.keys().asSequence().toList()+y.keys().asSequence().toList()).distinct().filter{x.opt(it)?.toString()!=y.opt(it)?.toString()}.joinToString(",")}
   InstrumentationRegistry.getInstrumentation().sendStatus(0,android.os.Bundle().apply{putString("stream","GOAL_SYNC review kind=${conflict.key.kind} synthetic=${conflict.key.uid.startsWith("verification-goal-")} basePresent=${conflict.base!=null} localPresent=${a!=null} remotePresent=${b!=null} fields=$fields metadata=$metadata title=${a?.optString("title")?:b?.optString("title")} localDeleted=${a?.optBoolean("isDeleted")} remoteDeleted=${b?.optBoolean("isDeleted")} localDone=${a?.optBoolean("isCompleted")} remoteDone=${b?.optBoolean("isCompleted")} localSkipped=${a?.optBoolean("isSkipped")} remoteSkipped=${b?.optBoolean("isSkipped")} localDue=${a?.optString("dueDate")} remoteDue=${b?.optString("dueDate")}\n")})
  }
 }

}
