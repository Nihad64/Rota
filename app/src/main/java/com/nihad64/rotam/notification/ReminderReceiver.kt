package com.nihad64.rotam.notification

import android.app.*
import android.content.*
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.nihad64.rotam.*
import com.nihad64.rotam.domain.usecase.ReminderPolicy
import kotlinx.coroutines.*

class ReminderReceiver:BroadcastReceiver(){
 override fun onReceive(context:Context,intent:Intent){val pending=goAsync();CoroutineScope(SupervisorJob()+Dispatchers.IO).launch{try{
  val c=RotamApp.container;c.initialize()
  if(intent.action=="digest"){digest(context,intent);return@launch}
  if(intent.action=="test"){context.getSystemService(NotificationManager::class.java).notify("rotam-test",1,NotificationCompat.Builder(context,Notifications.CHANNEL_REMINDERS).setSmallIcon(R.drawable.ic_notification).setContentTitle("Rotam hatırlatmaları çalışıyor").setContentText("Bu test arka planda, zamanında ulaştı.").setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_REMINDER).build());return@launch}
  val id=intent.getLongExtra("id",-1);val p=c.planRepo.byId(id)?:return@launch
  if(p.isDeleted||p.uid!=intent.getStringExtra("uid")||ReminderPolicy.signature(p)!=intent.getStringExtra("signature"))return@launch
  if(!com.nihad64.rotam.security.DatasetAccess.allowed(context))return@launch
  val token=intent.getStringExtra("eventToken")
  if(intent.action!="show"&&!c.scheduler.validAction(p,intent.getStringExtra("uid"),intent.getStringExtra("signature"),token))return@launch
  when(intent.action){
   "done"->{val event=intent.getStringExtra("event").orEmpty();if(event.startsWith("slot:"))c.planRepo.routineSlot(p,event.removePrefix("slot:"),true)else c.completePlan(p,true)}
   "started"->{c.planRepo.setStarted(p.id,p.uid);c.scheduler.cancel(p.id)}
   "snooze"->c.scheduler.snooze(p)
   "dismiss"->c.scheduler.dismiss(p)
   "show"->{
    val event=intent.getStringExtra("event").orEmpty()
    fun action(name:String)=PendingIntent.getBroadcast(context,0,Intent(context,ReminderReceiver::class.java).setAction(name).setData(Uri.parse("rotam://$name/$id")).putExtra("id",id).putExtra("uid",p.uid).putExtra("signature",ReminderPolicy.signature(p)).putExtra("eventToken",token).putExtra("event",event),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val open=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).setData(Uri.parse("rotam://reminder/$id")).putExtra("planId",id).putExtra("planUid",p.uid),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val body=ReminderPolicy.body(p,event)
    val n=NotificationCompat.Builder(context,Notifications.CHANNEL_REMINDERS).setSmallIcon(R.drawable.ic_notification).setContentTitle(p.title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(open).setDeleteIntent(action("dismiss")).setAutoCancel(true).setOnlyAlertOnce(false).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setCategory(NotificationCompat.CATEGORY_REMINDER)
    val reviewing=event in setOf("after","last","checkin")||(event=="time"&&p.startTime==null&&p.endTime!=null)
    if(event.startsWith("slot:"))n.addAction(0,"İşaretle",action("done"))
    else if(reviewing)n.addAction(0,"Tamamladım",action("done")).addAction(0,"Durumu bildir",open)
    else n.addAction(0,"Planı aç",open)
    n.addAction(0,"Biraz sonra",action("snooze"))
    c.scheduler.deliver(p,token,event,intent.getLongExtra("at",0)){context.getSystemService(NotificationManager::class.java).notify("plan:$id",0,n.build())}
   }
  }
  c.scheduler.rescheduleAll()
 }catch(e:CancellationException){throw e}catch(_:Exception){RotamApp.container.scheduler.reportFailure();MissedPlanManager.enqueue(context)}finally{pending.finish()}}}
}
/** One calm notification gathers every untimed plan still open for that day. */
private suspend fun digest(context:Context,intent:Intent){
 val c=RotamApp.container
 val day=runCatching{java.time.LocalDate.parse(intent.getStringExtra("day"))}.getOrNull()?:return
 val slot=runCatching{ReminderPolicy.Digest.valueOf(intent.getStringExtra("slot").orEmpty())}.getOrNull()?:return
 val plans=c.scheduler.digestPlans(day)
 if(plans.isNotEmpty()){
  val (title,body)=ReminderPolicy.digestText(slot,plans)
  val open=PendingIntent.getActivity(context,1,Intent(context,MainActivity::class.java).setData(Uri.parse("rotam://today")),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  val n=NotificationCompat.Builder(context,Notifications.CHANNEL_REMINDERS).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(body.lineSequence().first()).setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setCategory(NotificationCompat.CATEGORY_REMINDER).addAction(0,"Planları aç",open)
  c.scheduler.deliverDigest(day,slot){context.getSystemService(NotificationManager::class.java).notify("digest",0,n.build())}
 }
 c.scheduler.rescheduleAll()
}
class BootReceiver:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent){val pending=goAsync();CoroutineScope(SupervisorJob()+Dispatchers.IO).launch{try{RotamApp.container.initialize();RotamApp.container.scheduler.rescheduleAll();MissedPlanManager.enqueue(context)}catch(e:CancellationException){throw e}catch(_:Exception){RotamApp.container.scheduler.reportFailure()}finally{pending.finish()}}}}
