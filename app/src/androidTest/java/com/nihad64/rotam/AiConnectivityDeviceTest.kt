package com.nihad64.rotam
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nihad64.rotam.ui.ai.GeminiService
import com.nihad64.rotam.domain.usecase.RoutineSlots
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.*
import org.junit.runner.RunWith
import java.time.LocalDate
@RunWith(AndroidJUnit4::class)
class AiConnectivityDeviceTest {
 @Test fun signedInConnectionProducesOneFourTimeRoutineWithoutSavingAnyPlan()=runBlocking {
  check(BuildConfig.APPLICATION_ID=="com.rota.app"){"This read-only probe uses the existing signed-in installation."}
  val c=RotamApp.container;c.initialize();val account=withTimeoutOrNull(10000){c.account.account.filterNotNull().first()}
  Assume.assumeNotNull(account)
  // Never supply personal plans or memory to a connectivity probe; never approve its draft.
  val service=GeminiService(c.settings,c.account,null);val started=System.currentTimeMillis()
  val reply=try{service.ask(listOf(true to "Sentetik bağlantı testi: her gün aynı rutin için 09:00, 13:00, 17:00, 21:00 saatlerinde vitamin hatırlatması taslağı hazırla. Tek rutin, dört saat. Henüz kaydetme."),emptyList(),LocalDate.now(),account!!.uid)}catch(e:Exception){Assert.fail("Live AI probe failed (${e.javaClass.simpleName}); no plan was saved.");return@runBlocking}
  Assert.assertEquals(1,reply.suggestions.size);Assert.assertEquals(4,RoutineSlots.times(reply.suggestions.single().plan).size)
  InstrumentationRegistry.getInstrumentation().sendStatus(0,android.os.Bundle().apply{putString("stream","AI_PROBE valid=true elapsed_ms=${System.currentTimeMillis()-started}\n")})
 }
 @Test fun signedInGoalDraftsHandleBookAndCompositeProjectWithoutWritingData()=runBlocking {
  check(BuildConfig.APPLICATION_ID=="com.rota.app")
  val c=RotamApp.container;c.initialize();val account=withTimeoutOrNull(10000){c.account.account.filterNotNull().first()};Assume.assumeNotNull(account)
  val service=GeminiService(c.settings,c.account,null)
  for((kind,request)in listOf("book" to "240 sayfalık kitabı bitirmek istiyorum. Şu anda başlamadım. Tarih belirlemek istemiyorum. Bu bir sentetik test; yalnız taslak hazırla.","project" to "Bir uygulamayı yayımlamak istiyorum. Tasarım, geliştirme, test ve yayın hazırlığını ayrı alt hedefler yap. Her gün 30 dakika geliştirme rutini öner. Başlangıç aşamasındayım, bitiş tarihi yok. Sentetik test; yalnız taslak.")){
   val started=System.currentTimeMillis();val d=try{service.goalDraft(request,emptyList(),account!!.uid)}catch(e:Exception){Assert.fail("Goal AI $kind probe failed (${e.javaClass.simpleName} ${e.stackTrace.firstOrNull{it.className.startsWith("com.nihad64")}} ${if(e is IllegalArgumentException)e.message else ""}); no records were saved.");return@runBlocking}
   d.validate();if(kind=="book")Assert.assertTrue(d.goals.any{it.optString("mode")=="amount"&&it.optInt("target")==240})else{Assert.assertTrue(d.goals.size>=2);Assert.assertTrue(d.steps.isNotEmpty());Assert.assertTrue(d.routines.isNotEmpty())}
   InstrumentationRegistry.getInstrumentation().sendStatus(0,android.os.Bundle().apply{putString("stream","GOAL_AI_PROBE kind=$kind valid=true elapsed_ms=${System.currentTimeMillis()-started}\n")})
  }
 }

}
