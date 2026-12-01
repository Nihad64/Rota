package com.nihad64.rotam
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.data.repository.GoalTracking as GT
import com.nihad64.rotam.ui.goals.FeaturedGoal
import com.nihad64.rotam.ui.home.PendingCard
import com.nihad64.rotam.ui.ai.*
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import java.time.LocalDate
class TodayWorkspaceTest {
 @get:Rule val ui=createComposeRule()
 private val c get()=RotamApp.container
 @Before fun isolate()=runBlocking{
  androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync{androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).forEach{it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)}}
check(BuildConfig.APPLICATION_ID.endsWith(".uitest"));c.initialize();c.db.goalRecordDao().clear();c.db.planDao().clear();c.db.seriesDao().clear();c.db.goalDao().clear();Appearance.select(c.app,false)}
 private fun shot(name:String){ui.waitForIdle();val i=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();i.uiAutomation.waitForIdle(350,3000);val f=java.io.File(i.targetContext.getExternalFilesDir(null),"$name.png");f.outputStream().use{i.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}}
 @Test fun featuredBookSevenPagesUndoAndCompletionShareRealLedgerAtLargeText(){
  val g=runBlocking{val id=c.goalLedger.saveGoal(Goal(title="Kitabı bitir",period="weekly",targetCount=240,dueDate=LocalDate.now().toString(),details="""{"mode":"amount","unit":"sayfa","nextTitle":"20 sayfa oku","planTarget":20}"""));val goal=c.db.goalDao().byId(id)!!;c.goalLedger.record(goal,87.0,uid="baseline");goal}
  ui.setContent{val d=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(d.density,1.5f)){RotamTheme{Surface{Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp)){FeaturedGoal(c,{},{})}}}}}
  ui.waitUntil(10000){ui.onAllNodesWithContentDescription("87 / 240 sayfa").fetchSemanticsNodes().isNotEmpty()}
  ui.onNodeWithText("Bugün’e ekle").performScrollTo().performClick();ui.waitUntil(10000){ui.onAllNodesWithText("Sayfa kaydet").fetchSemanticsNodes().isNotEmpty()}
  ui.onNodeWithText("Sayfa kaydet").performScrollTo().performClick();ui.onNodeWithText("Eklenecek gerçek miktar").performTextInput("7");ui.onNodeWithText("Kaydet").performClick()
  ui.waitUntil(10000){ui.onAllNodesWithContentDescription("94 / 240 sayfa").fetchSemanticsNodes().isNotEmpty()};ui.onNodeWithTag("featured-goal").performScrollTo();shot("today-featured-day-large")
  runBlocking{val p=c.db.planDao().all().single();Assert.assertEquals(7.0,org.json.JSONObject(p.extraData).getDouble("completedAmount"),0.0);c.goalLedger.correct(c.db.goalRecordDao().all().first{it.uid!="baseline"},reversed=true)}
  ui.waitUntil(10000){ui.onAllNodesWithContentDescription("87 / 240 sayfa").fetchSemanticsNodes().isNotEmpty()}
  runBlocking{c.goalLedger.record(g,153.0,uid="finish")};ui.waitUntil(10000){ui.onAllNodesWithText("Hedef tamamlandı").fetchSemanticsNodes().isNotEmpty()};ui.runOnIdle{Appearance.select(c.app,true)};ui.waitForIdle();ui.mainClock.advanceTimeBy(600);ui.waitForIdle();capture("today-featured-night-complete","featured-goal")
 }
 @Test fun reviewDragIsLockedAndDeleteRequiresConfirmationAtLargeText(){
  var removed=0;var reported=0
  ui.setContent{val d=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(d.density,1.5f)){RotamTheme{Surface{Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp)){PendingCard(Plan(title="Kontrol kartı",date=LocalDate.now().toString()),false,null,true,{_,_,_->reported++},null,{_,_->}, {removed++})}}}}}
  val card=ui.onNodeWithTag("pending-plan-card")
  card.performTouchInput{val start=Offset(centerX,70f);swipe(start,start+Offset(10f,8f),250)};Assert.assertEquals(0,reported)
  card.performTouchInput{val start=Offset(centerX,70f);swipe(start,start+Offset(180f,180f),400)};Assert.assertEquals(0,reported);Assert.assertEquals(0,removed)
  card.performTouchInput{swipeDown()};ui.onNodeWithText("Plan silinsin mi?").assertExists();Assert.assertEquals(0,removed)
  ui.onNodeWithText("Vazgeç").performClick();ui.onNodeWithText("Yapmadım").assertExists();shot("today-review-large")
  card.performTouchInput{swipeDown()};ui.onNodeWithText("Sil",useUnmergedTree=true).performClick();Assert.assertEquals(1,removed)
 }
 private fun capture(name:String,tag:String?=null){ui.waitForIdle();val bitmap=(if(tag==null)ui.onAllNodes(isRoot()).onLast()else ui.onNodeWithTag(tag)).captureToImage().asAndroidBitmap();val f=java.io.File(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"$name.png");f.outputStream().use{bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}}
 @Test fun gestureColorDirectionsAndWheelPostponeRemainCompact(){
  var moved:Pair<LocalDate,String>?=null
  ui.setContent{RotamTheme{Surface{Box(Modifier.width(360.dp).fillMaxHeight().padding(20.dp).windowInsetsPadding(WindowInsets.safeDrawing)){PendingCard(Plan(title="Kitap okuma",date=LocalDate.now().toString()),false,null,true,{_,_,_->},null,{day,time->moved=day to time},{})}}}}
  val card=ui.onNodeWithTag("pending-plan-card")
  for((name,x,y) in listOf(Triple("right",1f,0f),Triple("left",-1f,0f),Triple("down",0f,1f))){
   card.performTouchInput{val start=Offset(centerX,100f);down(start);moveTo(start+Offset(x*width,y*height),delayMillis=400)}
   capture("review-direction-$name")
   card.performTouchInput{cancel()};ui.waitForIdle()
  }
  ui.onNodeWithText("Ertele").performClick();ui.onNodeWithText("Ne zamana?").assertExists()
  capture("compact-postpone-current-time","postpone-dialog")
  ui.onNodeWithTag("clock-hour").performTouchInput{swipeUp()};ui.waitForIdle()
  ui.onAllNodesWithText("Ertele").onLast().performClick()
  ui.waitUntil(3000){moved!=null};Assert.assertEquals(LocalDate.now(),moved!!.first)
 }
 @Test fun quickAiWriteAndExpandKeepInputWithoutSavingPlans(){
  lateinit var vm:AiViewModel;var expanded=false
  ui.setContent{vm=remember{AiViewModel(c)};RotamTheme{Surface{Box(Modifier.width(360.dp).fillMaxHeight()){QuickAiBar(vm){expanded=true}}}}}
  ui.onNodeWithTag("quick-ai-trigger").performTouchInput{longClick()};ui.onNodeWithTag("quick-ai-write").performClick()
  ui.onNodeWithTag("quick-ai-input").performTextReplacement("Yarın 20 sayfa oku")
  ui.onNodeWithContentDescription("Plan ekleme ekranını büyüt").performClick();Assert.assertTrue(expanded);Assert.assertEquals("Yarın 20 sayfa oku",vm.state.value.input)
  runBlocking{Assert.assertTrue(c.db.planDao().all().isEmpty())}
 }
 @Test fun quickAiPreviewsAndApprovesTodayOverrideWithoutExpansionOrDuplicate() {
  val g=runBlocking{val id=c.goalLedger.saveGoal(Goal(title="Sözler kitabını bitir",period="weekly",targetCount=1040,dueDate=LocalDate.now().toString(),details="""{"mode":"amount","unit":"sayfa","startingAmount":780,"dailyTarget":20}"""));c.db.goalDao().byId(id)!!}
  lateinit var vm:AiViewModel;var expanded=false
  ui.setContent{vm=remember{AiViewModel(c)};RotamTheme{Surface{Box(Modifier.width(360.dp).fillMaxHeight()){QuickAiBar(vm){expanded=true}}}}}
  ui.onNodeWithTag("quick-ai-trigger").performTouchInput{longClick()}
  ui.onNodeWithTag("quick-ai-input").performTextReplacement("Bugün kitap okuma hedefim için 40 sayfa okuyacağım")
  ui.onNodeWithContentDescription("Taslağı incele").performClick()
  ui.waitUntil(10000){ui.onAllNodesWithTag("quick-ai-approve").fetchSemanticsNodes().isNotEmpty()}
  Assert.assertFalse(expanded)
  runBlocking{Assert.assertEquals(20.0,org.json.JSONObject(c.db.planDao().all().single{it.date==LocalDate.now().toString()}.extraData).getDouble("goalTarget"),0.0)}
  shot("quick-inline-goal-preview")
  ui.onNodeWithTag("quick-ai-approve").performClick()
  ui.waitUntil(10000){!vm.state.value.applying&&vm.state.value.messages.any{it.added.isNotEmpty()}}
  ui.waitForIdle();Assert.assertFalse(expanded)
  runBlocking{val plans=c.db.planDao().all();val today=plans.single{it.date==LocalDate.now().toString()};Assert.assertEquals(40.0,org.json.JSONObject(today.extraData).getDouble("goalTarget"),0.0);Assert.assertEquals(20.0,org.json.JSONObject(plans.first{it.date>today.date}.extraData).getDouble("goalTarget"),0.0);Assert.assertEquals(780.0,GT.progress(g,c.db.goalRecordDao().all(),plans),0.0)}
  ui.onNodeWithTag("quick-ai-trigger").performTouchInput{longClick()}
  ui.waitForIdle();Assert.assertTrue(vm.state.value.input.isBlank());Assert.assertTrue(vm.state.value.messages.isEmpty())
 }
 @Test fun quickAiDeniedMicrophoneKeepsTextEntryAvailable(){
  lateinit var vm:AiViewModel
  ui.setContent{vm=remember{AiViewModel(c)};RotamTheme{Surface{Box(Modifier.width(360.dp).fillMaxHeight()){QuickAiBar(vm){}}}}}
  ui.onNodeWithTag("quick-ai-trigger").performClick()
  val automation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
  automation.serviceInfo=automation.serviceInfo.apply{flags=flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS}
  fun deny(n:android.view.accessibility.AccessibilityNodeInfo?):Boolean{
   if(n==null)return false
   if(n.viewIdResourceName?.contains("permission_deny")==true && n.isClickable)return n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
   for(i in 0 until n.childCount)if(deny(n.getChild(i)))return true
   return false
  }
  val end=android.os.SystemClock.elapsedRealtime()+5000
  while(android.os.SystemClock.elapsedRealtime()<end){if(deny(automation.rootInActiveWindow))break;android.os.SystemClock.sleep(100)}
  ui.waitUntil(10000){ui.onAllNodesWithText("Mikrofon izni kapalı. Yazarak devam edebilirsin.").fetchSemanticsNodes().isNotEmpty()}
  ui.onNodeWithTag("quick-ai-input").performTextReplacement("Çevrimdışı metin korunuyor")
  Assert.assertEquals("Çevrimdışı metin korunuyor",vm.state.value.input)
  runBlocking{Assert.assertTrue(c.db.planDao().all().isEmpty())}
 }

 @Test fun measuredReviewDragRequiresAmountAndAddsOnlyTheActualSeven(){
  val pair=runBlocking{val id=c.goalLedger.saveGoal(Goal(title="Kitap",period="weekly",targetCount=240,dueDate=LocalDate.now().toString(),details="""{"mode":"amount","unit":"sayfa"}"""));val g=c.db.goalDao().byId(id)!!;c.goalLedger.record(g,87.0,uid="baseline");g to c.goalLedger.schedule(g,null,"20 sayfa oku",20.0)}
  var reports=0
  ui.setContent{RotamTheme{Surface{Box(Modifier.fillMaxSize().padding(20.dp)){PendingCard(pair.second,false,null,true,{_,_,_->reports++},null,{_,_->}, {})}}}}
  ui.onNodeWithTag("pending-plan-card").performTouchInput{swipeRight()}
  ui.onNodeWithText("Eklenecek gerçek miktar").assertExists();Assert.assertEquals(0,reports)
  runBlocking{Assert.assertEquals(87.0,GT.progress(pair.first,c.db.goalRecordDao().all(),emptyList()),0.0)}
  ui.onNodeWithText("Eklenecek gerçek miktar").performTextInput("7");ui.onNodeWithText("Kaydet").performClick()
  ui.waitUntil(5000){runBlocking{GT.progress(pair.first,c.db.goalRecordDao().all(),emptyList())==94.0}}
  runBlocking{val p=c.db.planDao().byUid(pair.second.uid)!!;Assert.assertFalse(p.isCompleted);Assert.assertEquals(7.0,org.json.JSONObject(p.extraData).getDouble("completedAmount"),0.0)}
 }
 @Test fun failedReviewWriteReturnsTheCardAndAllowsAnotherAnswer(){
  var error by mutableStateOf<String?>(null);var calls=0
  ui.setContent{RotamTheme{Surface{Box(Modifier.fillMaxSize().padding(20.dp)){PendingCard(Plan(title="Synthetic retry",date=LocalDate.now().toString()),false,error,true,{_,_,_->calls++;error="İşlem kaydedilemedi"},null,{_,_->}, {})}}}}
  val card=ui.onNodeWithTag("pending-plan-card");val initial=card.getUnclippedBoundsInRoot()
  card.performTouchInput{swipeRight()};ui.waitUntil(5000){calls==1};ui.waitForIdle()
  Assert.assertEquals(initial.left.value,card.getUnclippedBoundsInRoot().left.value,1f)
  card.performTouchInput{swipeLeft()};ui.waitUntil(5000){calls==2}
 }

}
