package com.nihad64.rotam
import android.app.NotificationManager
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.domain.usecase.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime
@RunWith(AndroidJUnit4::class)
class RoutineReminderDeviceTest {
 private fun await(condition:()->Boolean){val end=SystemClock.elapsedRealtime()+12000;while(!condition()&&SystemClock.elapsedRealtime()<end)SystemClock.sleep(100);Assert.assertTrue(condition())}
 @Test fun fourSlotsDeliverInBackgroundAndEachActionChecksOnlyItsSlot()=runBlocking{
  check(BuildConfig.APPLICATION_ID.endsWith(".uitest"))
  val c=RotamApp.container;c.initialize();c.settings.setReminders(true)
  val today=LocalDate.now().toString();val now=LocalTime.now().withNano(0);val times=listOf(7L,15L,23L,31L).map{now.plusSeconds(it).toString()}
  val p=c.planRepo.create(ReminderPolicy.withMode(Plan(title="Rotam test · dört saat",date=today,repeatType="daily",repeatUntil=today,extraData=JSONObject().put("routineTimes",JSONArray(times)).toString()),ReminderPolicy.Mode.AUTO)).single()
  val manager=c.app.getSystemService(NotificationManager::class.java)
  try{
   Assert.assertTrue("Test needs phone notification permission",c.scheduler.notificationsAllowed())
   c.scheduler.rescheduleAll()
   val instrument=InstrumentationRegistry.getInstrumentation();android.os.ParcelFileDescriptor.AutoCloseInputStream(instrument.uiAutomation.executeShellCommand("input keyevent KEYCODE_HOME")).use{it.readBytes()}
   times.forEachIndexed{i,time->
    await{manager.activeNotifications.any{it.tag=="plan:${p.id}"&&it.notification.extras.getCharSequence("android.text").toString().startsWith(time)}}
    val note=manager.activeNotifications.single{it.tag=="plan:${p.id}"};val action=note.notification.actions.single{it.title.toString()=="İşaretle"};action.actionIntent.send()
    await{runBlocking{c.planRepo.byId(p.id)?.let{RoutineSlots.checked(it,time)}==true}}
    val current=c.planRepo.byId(p.id)!!;Assert.assertEquals(i==times.lastIndex,current.isCompleted)
   }
  }finally{c.planRepo.deleteRoutine(p.seriesId);c.scheduler.rescheduleAll();manager.cancelAll()}
 }
}
