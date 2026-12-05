package com.nihad64.rotam

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

/** Synthetic notices only: never deletes or changes a user's plan. */
class TimedNoticeTest {
 private val automation get()=InstrumentationRegistry.getInstrumentation().uiAutomation
 private fun find(node:AccessibilityNodeInfo?,label:String):AccessibilityNodeInfo?{
  if(node==null)return null
  if(node.text?.toString()==label||node.contentDescription?.toString()==label)return node
  for(i in 0 until node.childCount)find(node.getChild(i),label)?.let{return it}
  return null
 }
 private fun visible(label:String)=find(automation.rootInActiveWindow,label)!=null
 private fun awaitVisible(label:String){val end=SystemClock.elapsedRealtime()+12000;while(SystemClock.elapsedRealtime()<end){if(visible(label))return;SystemClock.sleep(50)};error("Bildirim görünmedi: $label")}
 private fun send(text:String,undo:(suspend()->Unit)?=null)=runBlocking{RotamApp.container.notices.send(Notice(text,undo))}
 @Test fun noticeExpiresAfterThreeSecondsAndANewNoticeRestartsTheClock(){
  ActivityScenario.launch(MainActivity::class.java).use{
   val text="Bildirim süre denemesi"
   send(text);awaitVisible(text);val start=SystemClock.elapsedRealtime()
   while(visible(text)&&SystemClock.elapsedRealtime()-start<4500)SystemClock.sleep(50)
   val elapsed=SystemClock.elapsedRealtime()-start
   assertFalse(visible(text));assertTrue("Süre: $elapsed",elapsed in 2400..3800)
   send(text);awaitVisible(text);SystemClock.sleep(1400);send(text)
   SystemClock.sleep(1900);assertTrue("Yeni işlem kendi üç saniyesini almalı",visible(text))
   SystemClock.sleep(1500);assertFalse(visible(text))
  }
 }
 @Test fun expiryDoesNotCancelAnAlreadyRequestedUndo(){
  ActivityScenario.launch(MainActivity::class.java).use{
   val finished=AtomicBoolean(false)
   send("Geri alma süre denemesi"){delay(3500);finished.set(true)};awaitVisible("Geri al")
   val action=generateSequence(find(automation.rootInActiveWindow,"Geri al")){it.parent}.first{it.isClickable}
   assertTrue(action.performAction(AccessibilityNodeInfo.ACTION_CLICK))
   SystemClock.sleep(4000);assertTrue("Panel süresi geri alma işlemini iptal etmemeli",finished.get())
  }
 }
}
