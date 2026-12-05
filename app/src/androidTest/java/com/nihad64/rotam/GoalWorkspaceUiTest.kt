package com.nihad64.rotam
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.data.repository.GoalTracking as GT
import com.nihad64.rotam.ui.goals.*
import com.nihad64.rotam.ui.newplan.*
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith
import java.time.LocalDate
@RunWith(AndroidJUnit4::class)
class GoalWorkspaceUiTest {
 @get:Rule val ui=createComposeRule()
 private val c get()=RotamApp.container
 @Before fun isolate()=runBlocking{
  androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync{androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).forEach{it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)}}

  check(BuildConfig.APPLICATION_ID.endsWith(".uitest")){"UI verification must run in its own app, never in personal data."}
  c.initialize();Appearance.select(c.app,false);c.db.goalRecordDao().clear();c.db.planDao().clear();c.db.seriesDao().clear();c.db.goalDao().clear()
 }
 private fun shot(name:String){ui.waitForIdle();val instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();instrumentation.uiAutomation.waitForIdle(300,3000);val file=java.io.File(instrumentation.targetContext.getExternalFilesDir(null),"$name.png");file.outputStream().use{checkNotNull(instrumentation.uiAutomation.takeScreenshot()).compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}}
 @Test fun titleOnlyAtLargeTextOnNarrowScreenReachesToday(){
  var opened=0L
  ui.setContent{val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.6f)){RotamTheme{Surface{Box(Modifier.width(320.dp).fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing)){GoalsScreen(remember{GoalsViewModel(c)},{},{_,_->},{opened=it})}}}}}
  ui.onNodeWithText("Hedef ekle").performClick();ui.onNodeWithText("Kendim oluşturacağım").performClick();ui.onNodeWithText("Hedef adı").performTextInput("İlk videomu yayımla")
  ui.onNodeWithText("Kaydet").performScrollTo().performClick()
  ui.waitUntil(10000){ui.onAllNodesWithText("İlk adımı ekle").fetchSemanticsNodes().isNotEmpty()}
  ui.onNodeWithTag("goal-detail-list").performScrollToNode(hasText("İlk adımı ekle"));ui.onNodeWithText("İlk adımı ekle").performClick()
  ui.onNodeWithText("Yapılabilir bir adım").performTextInput("Konuyu belirle");ui.onNodeWithText("Kaydet").performScrollTo().performClick()
  ui.waitUntil(10000){ui.onAllNodesWithText("Bugün’e ekle").fetchSemanticsNodes().isNotEmpty()}
  ui.onNodeWithTag("goal-detail-list").performScrollToNode(hasText("Bugün’e ekle"));ui.onNodeWithText("Bugün’e ekle").performClick();ui.waitUntil(10000){opened>0}
  runBlocking{Assert.assertEquals(1,c.db.planDao().all().size);Assert.assertEquals("Konuyu belirle",c.planRepo.byId(opened)!!.title)}
  shot("goals-narrow-large-text")
 }
 @Test fun sevenThenThirteenAndUndoWorkFromThePlanScreenInDarkMode(){
  Appearance.select(c.app,true)
  val pair=runBlocking{val id=c.goalLedger.saveGoal(Goal(title="Kitabı bitir",period="weekly",targetCount=240,dueDate=LocalDate.now().toString(),details="{\"mode\":\"amount\",\"unit\":\"sayfa\"}"));val g=c.db.goalDao().byId(id)!!;c.goalLedger.record(g,87.0);g to c.goalLedger.schedule(g,null,"20 sayfa oku",20.0)}
  ui.setContent{val plans by c.planRepo.observeAll().collectAsState(initial=emptyList());RotamTheme{Surface{Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)){plans.firstOrNull{it.uid==pair.second.uid}?.let{GoalPlanPanel(c,it)}}}}}
  ui.waitUntil(10000){ui.onAllNodesWithText("Sayfa kaydet").fetchSemanticsNodes().isNotEmpty()}
  fun add(n:String){ui.onNodeWithText("Sayfa kaydet").performScrollTo().performClick();ui.onNodeWithText("Eklenecek gerçek miktar").performTextInput(n);ui.onNodeWithText("Kaydet").performClick()}
  add("7");ui.waitUntil(10000){runBlocking{GT.progress(pair.first,c.db.goalRecordDao().all(),emptyList())==94.0}}
  add("13");ui.waitUntil(10000){runBlocking{c.db.planDao().byUid(pair.second.uid)!!.isCompleted}}
  ui.onAllNodesWithText("Kaydı geri al")[0].performScrollTo().performClick()
  ui.waitUntil(10000){runBlocking{GT.progress(pair.first,c.db.goalRecordDao().all(),emptyList())==94.0}}
  ui.waitUntil(10000){ui.onAllNodesWithText("94 / 240 sayfa").fetchSemanticsNodes().isNotEmpty()};Assert.assertFalse(runBlocking{c.db.planDao().byUid(pair.second.uid)!!.isCompleted});shot("goals-book-dark")
 }
 @Test fun reminderOptionsDoNotOverlapAtLargeText(){
  Appearance.select(c.app,true)
  ui.setContent{val density=LocalDensity.current;CompositionLocalProvider(LocalDensity provides Density(density.density,1.5f)){RotamTheme{Surface{Box(Modifier.width(320.dp).fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing)){NewPlanScreen(remember{NewPlanViewModel(c)}, {})}}}}}
  ui.waitUntil(10000){ui.onAllNodesWithText("Hatırlatma").fetchSemanticsNodes().isNotEmpty()}
  ui.onNodeWithText("Hatırlatma").performScrollTo().performClick();ui.waitForIdle()
  ui.onNodeWithText("Kapalı").performScrollTo()
  ui.onNodeWithText("Saat eklemezsen gün içinde sabah, öğlen ve akşam tek bir özette hatırlatır.").performScrollTo()
  val chip=ui.onNodeWithText("Kapalı").getUnclippedBoundsInRoot()
  val explanation=ui.onNodeWithText("Saat eklemezsen gün içinde sabah, öğlen ve akşam tek bir özette hatırlatır.").getUnclippedBoundsInRoot()
  Assert.assertTrue("Reminder explanation must be below the chips",explanation.top>=chip.bottom);shot("reminders-large-text-dark")
 }
 @Test fun editableAiPreviewSavesOnlyAfterApprovalAndKeepsRoadmapOutOfCalendar(){
  var saved:String?=null
  val draft=com.nihad64.rotam.data.repository.GoalDraft.parse("""{"reply":"Taslak","question":"","goals":[{"id":"g","title":"Kitabı bitir","mode":"amount","target":240,"unit":"sayfa","period":"weekly","deadline":"","reason":""}],"steps":[{"id":"s","goalId":"g","title":"Kitabı seç","minutes":5,"dependsOn":[]}],"routines":[]}""")
  ui.setContent{RotamTheme{Surface{GoalCreationSheet(remember{GoalsViewModel(c)},{},{},{saved=it},initialDraft=draft)}}}
  ui.waitForIdle();runBlocking{Assert.assertTrue(c.db.goalDao().all().isEmpty())}
  ui.onNode(hasText("Kitabı bitir") and hasSetTextAction()).performTextReplacement("Öykü kitabımı bitir")
  ui.onNodeWithText("Hedefi kaydet").performScrollTo().performClick();ui.waitUntil(10000){saved!=null}
  runBlocking{Assert.assertEquals("Öykü kitabımı bitir",c.db.goalDao().all().single().title);Assert.assertEquals(240,c.db.goalDao().all().single().targetCount);Assert.assertTrue(c.db.planDao().all().isEmpty());Assert.assertEquals(1,c.db.goalRecordDao().all().size)}
  shot("goals-ai-preview")
 }

 @Test fun onePlanAcceptsSeparatePageAndMinuteMeasurements(){
  val data=runBlocking{val a=c.goalLedger.saveGoal(Goal(title="Kitap",period="weekly",targetCount=240,dueDate=LocalDate.now().toString(),details="""{"mode":"amount","unit":"sayfa"}"""));val b=c.goalLedger.saveGoal(Goal(title="Okuma süresi",period="weekly",targetCount=60,dueDate=LocalDate.now().toString(),details="""{"mode":"regular","unit":"dakika"}"""));val book=c.db.goalDao().byId(a)!!;val minutes=c.db.goalDao().byId(b)!!;val p=c.goalLedger.schedule(book,null,"20 sayfa oku",20.0);c.goalLedger.link(p,minutes,target=30.0);Triple(book,minutes,p.uid)}
  ui.setContent{val plans by c.planRepo.observeAll().collectAsState(initial=emptyList());RotamTheme{Surface{Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)){plans.firstOrNull{it.uid==data.third}?.let{GoalPlanPanel(c,it)}}}}}
  ui.waitUntil(10000){ui.onAllNodesWithText("Sayfa kaydet").fetchSemanticsNodes().isNotEmpty()}
  fun add(label:String,n:String){ui.onNodeWithText(label).performScrollTo().performClick();ui.onNodeWithText("Eklenecek gerçek miktar").performTextInput(n);ui.onNodeWithText("Kaydet").performClick();ui.waitForIdle()}
  add("Sayfa kaydet","7");add("Dakika kaydet","15")
  ui.waitUntil(10000){runBlocking{GT.progress(data.second,c.db.goalRecordDao().all(),emptyList())==15.0}}
  runBlocking{val rows=c.db.goalRecordDao().all();Assert.assertEquals(7.0,GT.progress(data.first,rows,emptyList()),0.0);Assert.assertEquals(7.0,org.json.JSONObject(c.db.planDao().byUid(data.third)!!.extraData).getDouble("completedAmount"),0.0);Assert.assertFalse(c.db.planDao().byUid(data.third)!!.isCompleted)}
 }

}
