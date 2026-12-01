package com.nihad64.rotam

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.nihad64.rotam.data.db.AppDatabase
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.data.repository.*
import com.nihad64.rotam.domain.usecase.ReminderPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28],application=android.app.Application::class)
class GoalAgendaTest {
 @Test fun clearStudyWeekEndsOnSundayAndCustomInstructionsGoToGemini() {
     val start=LocalDate.of(2026,11,19)
     val study=com.nihad64.rotam.ui.ai.StudyWeek
     val draft=study.draft("Matematik, her gün 30 dakika.",start)!!.suggestions.single().plan
     assertEquals("daily",draft.repeatType)
     assertEquals("2026-11-22",draft.repeatUntil)
     assertNull(draft.startTime)
     assertNull(study.draft("Matematik, her gün 30 dakika ama cuma hariç.",start))
     assertEquals("none",study.draft("Fizik her gün 1 saat",start.plusDays(3))!!.suggestions.single().plan.repeatType)
 }
 @Test fun dailyReadingAndWednesdaySchoolShareOneAgendaAndResetByDay() = runBlocking {
    val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(),AppDatabase::class.java).allowMainThreadQueries().build()
    try {
        val day=LocalDate.now().with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.WEDNESDAY))
        val goal=Goal(title="20 sayfa oku",period="daily",targetCount=20,dueDate=day.toString())
        val id=db.goalDao().insert(goal)
        val repo=PlanRepository(db)
        repo.ensure(day,day.plusDays(2))
        val reading=repo.range(day,day).single()
        assertEquals(ReminderPolicy.Mode.AUTO,ReminderPolicy.mode(reading))
        repo.update(reading.copy(isCompleted=true))
        assertEquals(20,GoalAgenda.progress(goal.copy(id=id),repo.range(day,day),day))
        assertEquals(0,GoalAgenda.progress(goal.copy(id=id),repo.range(day,day),day.plusDays(1)))
        repo.create(ReminderPolicy.withMode(Plan(title="Okul",date=day.toString(),repeatType="weekly"),ReminderPolicy.Mode.AUTO))
        assertEquals(setOf("Okul","20 sayfa oku"),repo.range(day,day).map{it.title}.toSet())
        val next=day.plusWeeks(1)
        repo.create(Plan(title="Kütüphanede oku",date=next.toString(),goalId=id))
        assertEquals(setOf("Okul","Kütüphanede oku"),repo.range(next,next).map{it.title}.toSet())
        assertEquals(1,repo.range(day.plusDays(1),day.plusDays(1)).size)
    } finally { db.close() }
 }
}
