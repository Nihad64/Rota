package com.nihad64.rotam

import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.nihad64.rotam.ui.home.rememberReviewDismissed
import com.nihad64.rotam.ui.theme.RotamTheme
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.nihad64.rotam.domain.usecase.PlanReviewPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDateTime

/** Read-only regression using existing overdue plans. Never creates or answers a user plan. */
class ReviewForegroundTest {
 private val automation get()=InstrumentationRegistry.getInstrumentation().uiAutomation
 private fun find(n:AccessibilityNodeInfo?,label:String):AccessibilityNodeInfo?{
  if(n==null)return null
  if(n.text?.toString()==label)return n
  for(i in 0 until n.childCount)find(n.getChild(i),label)?.let{return it}
  return null
 }
 private fun await(label:String):AccessibilityNodeInfo{
  val until=SystemClock.elapsedRealtime()+12000
  while(SystemClock.elapsedRealtime()<until){find(automation.rootInActiveWindow,label)?.let{return it};SystemClock.sleep(100)}
  error("Ekranda bulunamadı: $label")
 }
 @Test fun closingLastsOnlyUntilNextForeground(){
  ActivityScenario.launch(MainActivity::class.java).use{scenario->
   scenario.onActivity{it.setContent{RotamTheme{
    var dismissed by rememberReviewDismissed{}
    if(!dismissed)TextButton(onClick={dismissed=true}){Text("Deneme kartını kapat")}
    else Text("Deneme ana sayfa")
   }}}
   val close=generateSequence(await("Deneme kartını kapat")){it.parent}.first{it.isClickable}
   check(close.performAction(AccessibilityNodeInfo.ACTION_CLICK));await("Deneme ana sayfa")
   scenario.moveToState(Lifecycle.State.CREATED);scenario.moveToState(Lifecycle.State.RESUMED)
   await("Deneme kartını kapat")
  }
 }
 @Test fun normalLaunchAndForegroundPresentReviewWithoutNotification(){
  val c=RotamApp.container
  val pending=runBlocking{c.initialize();c.planRepo.observeAll().first().any{PlanReviewPolicy.awaiting(it,LocalDateTime.now())}}
  assumeTrue("Gecikmiş kullanıcı planı bulunmuyor",pending)
  ActivityScenario.launch(MainActivity::class.java).use{scenario->
   val close=generateSequence(await("Daha sonra")){it.parent}.first{it.isClickable}
   check(close.performAction(AccessibilityNodeInfo.ACTION_CLICK))
   await("Günün planı")
   scenario.moveToState(Lifecycle.State.CREATED)
   scenario.moveToState(Lifecycle.State.RESUMED)
   await("Daha sonra")
  }
 }
}
