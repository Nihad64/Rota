package com.nihad64.rotam
import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.domain.usecase.*
import com.nihad64.rotam.ui.ai.AiResponseParser
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28],application=android.app.Application::class)
class PlanIntelligenceTest {
 @Test fun rankingPreservesEveryFixedSlotAndIgnoresUnknownOrDuplicateIds(){
  val a=Plan(id=1,title="Reels",date="2026-11-24")
  val fixed=Plan(id=2,title="Ders",date=a.date,startTime="11:00",endTime="14:00")
  val b=Plan(id=3,title="Evrak",date=a.date)
  val done=Plan(id=4,title="Bitti",date=a.date,isCompleted=true)
  val ordered=PlanIntelligence.ordered(listOf(a,fixed,b,done),listOf(3,99,2,4,3,1))
  assertEquals(listOf(3L,2L,1L,4L),ordered.map{it.id});assertEquals(fixed,ordered[1])
 }
 @Test fun retrospectiveRequiresIntentAndNeverAcceptsFutureCompletion(){
  val today=LocalDate.now().toString()
  val raw="""{"reply":"Hazır","plans":[{"title":"Kitap okuma","date":"$today","category":"kitap","outcome":"COMPLETED"}]}"""
  assertTrue(PlanIntelligence.retrospective("Bugün kitap okudum ve spor yaptım"))
  assertTrue(PlanIntelligence.retrospective("Çiçekleri suladım ve mutfağı temizledim"))
  assertFalse(PlanIntelligence.retrospective("Yarın kitap okuyacağım"))
  assertTrue(runCatching{AiResponseParser.parseText(raw)}.isFailure)
  val p=AiResponseParser.parseText(raw,allowCompleted=true).suggestions.single().plan
  assertTrue(p.isCompleted);assertNull(p.startTime);assertEquals(PlanOutcome.Status.COMPLETED,PlanOutcome.status(p))
  assertTrue(runCatching{AiResponseParser.parseText(raw.replace(today,LocalDate.now().plusDays(1).toString()),allowCompleted=true)}.isFailure)
 }
 @Test fun localCategoryAndExamplesReflectPastPlans(){
  assertEquals("video",PlanIntelligence.category("Reels araştırması"))
  assertEquals("ogrenme",PlanIntelligence.category("Ödevlerimi yap"))
  assertEquals("is",PlanIntelligence.category("Evrak işlerini hallet"))
  val history=listOf(Plan(title="Keman pratiği",date="2026-11-23",category="ogrenme"))
  assertEquals("ogrenme",PlanIntelligence.category("Keman pratiği",history))
  assertTrue(PlanIntelligence.examples(history,0).any{it.contains("Keman pratiği")})
  assertNotEquals(PlanIntelligence.examples(history,0),PlanIntelligence.examples(history,1))
 }
 @Test fun unlimitedCategoriesSurvivePersistenceAndValidateOneWord(){
  for(label in listOf("Fotoğrafçılık","Bahçecilik","Seramik")){
   assertEquals(label,PlanIntelligence.validCategory(label))
   val p=Plan(title="Deneme",date="2026-11-24",category=label)
   assertEquals(label,com.nihad64.rotam.data.model.PlanJson.decode(com.nihad64.rotam.data.model.PlanJson.encode(p)).category)
   val data=com.nihad64.rotam.data.backup.BackupData(listOf(p),emptyList(),emptyList())
   assertEquals(label,com.nihad64.rotam.data.sync.CloudRecords.decode(com.nihad64.rotam.data.sync.CloudRecords.encode(data)).plans.single().category)
   val raw="""{"reply":"Hazır","plans":[{"title":"Deneme","date":"2026-11-24","category":"$label","outcome":"UNKNOWN"}]}"""
   assertEquals(label,AiResponseParser.parseText(raw).suggestions.single().plan.category)
  }
  for(invalid in listOf("İki kelime","Spor1","","İş\nSpor","a".repeat(33)))assertNull(PlanIntelligence.validCategory(invalid))
  assertEquals("Bahçecilik",PlanIntelligence.quickCategory("Çiçekleri sula"))
  assertEquals("Müzik",PlanIntelligence.quickCategory("Keman çalış"))
 }
 @Test fun readingAndLanguageAreSpecificWithoutNetwork(){assertEquals("Okuma",PlanIntelligence.quickCategory("20 sayfa oku"));assertEquals("Almanca",PlanIntelligence.quickCategory("Almanca konuşma pratiği"))}
 @Test fun adviceIsBriefAndCorrectTurkish(){
  val p=Plan(id=1,title="Çiçek ".repeat(40),date="2026-11-24")
  val advice=PlanIntelligence.briefAdvice(listOf(p),listOf(1L))
  assertTrue(advice.length<=100);assertTrue(advice.endsWith("ile başlayabilirsin."))
 }

}
