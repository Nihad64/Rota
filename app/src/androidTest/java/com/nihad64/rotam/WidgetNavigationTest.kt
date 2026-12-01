package com.nihad64.rotam

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

/** Pure navigation regression: no plan creation, account changes or database reset. */
class WidgetNavigationTest {
 private val automation get()=InstrumentationRegistry.getInstrumentation().uiAutomation
 private fun find(node:AccessibilityNodeInfo?,label:String):AccessibilityNodeInfo?{
  if(node==null)return null
  if(node.text?.toString()==label||node.contentDescription?.toString()==label)return node
  for(i in 0 until node.childCount)find(node.getChild(i),label)?.let{return it}
  return null
 }
 private fun awaitLabel(label:String):AccessibilityNodeInfo{
  val until=SystemClock.elapsedRealtime()+12000
  while(SystemClock.elapsedRealtime()<until){find(automation.rootInActiveWindow,label)?.let{return it};SystemClock.sleep(100)}
  error("Ekranda bulunamadı: $label")
 }
 private fun tap(label:String){val node=generateSequence(awaitLabel(label)){it.parent}.first{it.isClickable};check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))}
 @Test fun calendarWidgetCanReturnHomeAndOpenAgainWhileRunning(){
  val context=InstrumentationRegistry.getInstrumentation().targetContext
  fun widget()=Intent(context,MainActivity::class.java).setData(Uri.parse("rotam://widget/calendar/2026-11-24")).putExtra("widgetDate","2026-11-24").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
  ActivityScenario.launch<MainActivity>(widget()).use{
   awaitLabel("Gün dökümü");tap("Sekme: Bugün");awaitLabel("Günün planı")
   context.startActivity(widget());awaitLabel("Gün dökümü");tap("Sekme: Bugün");awaitLabel("Günün planı")
   tap("Sekme: Takvim");awaitLabel("Gün dökümü");tap("Sekme: Bugün");awaitLabel("Günün planı")
  }
 }
}
