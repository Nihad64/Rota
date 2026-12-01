package com.nihad64.rotam

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.nihad64.rotam.domain.usecase.PlanIntelligence
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Synthetic titles only. Does not save plans or alter account/consent settings. */
class FastCategoryTest {
 @Test fun liveCategoryIsUnrestrictedAndCached()=runBlocking{
  val c=RotamApp.container;c.initialize()
  val owner=c.account.account.value?.uid
  assumeTrue("Google hesabı gerekli",owner!=null)
  val started=SystemClock.elapsedRealtime()
  val label=c.gemini.classify("Seramik vazo yapımı",owner!!)
  val elapsed=SystemClock.elapsedRealtime()-started
  assertNotNull(PlanIntelligence.validCategory(label))
  assertFalse(label in listOf("kitap","is","video","spor","ibadet","randevu","yemek","ogrenme","kisisel"))
  assertTrue("Kategori gecikmesi: $elapsed",elapsed<4500)
  val cachedAt=SystemClock.elapsedRealtime()
  assertEquals(label,c.gemini.classify("Seramik vazo yapımı",owner))
  assertTrue(SystemClock.elapsedRealtime()-cachedAt<100)
  InstrumentationRegistry.getInstrumentation().sendStatus(0,android.os.Bundle().apply{putString("stream","Kategori canlı testi: $label, ${elapsed}ms; önbellek <100ms\n")})
 }
}
