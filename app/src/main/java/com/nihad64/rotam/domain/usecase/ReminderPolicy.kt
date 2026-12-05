package com.nihad64.rotam.domain.usecase

import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.data.prefs.Settings
import org.json.JSONObject
import java.security.MessageDigest
import java.time.*

/** A notification time is never written back as a plan's start or end time. */
object ReminderPolicy {
 enum class Mode { AUTO, CUSTOM, OFF }
 data class Event(val key:String,val at:LocalDateTime,val followUp:Boolean=false)
 const val MaxPerDay=6
 fun mode(p:Plan):Mode=when(JSONObject(p.extraData).optString("reminderMode")){"auto"->Mode.AUTO;"off"->Mode.OFF;else->if(p.reminderEnabled)Mode.CUSTOM else Mode.OFF}
 fun withMode(p:Plan,mode:Mode)=p.copy(reminderEnabled=mode==Mode.CUSTOM,extraData=JSONObject(p.extraData).put("reminderMode",mode.name.lowercase()).toString())
 fun signature(p:Plan):String {
  val text=listOf(p.uid,p.date,p.startTime,p.endTime,p.endDate,mode(p),p.reminderMinutes,p.reminderTime,p.remindAtEnd).joinToString("|")+(RoutineSlots.times(p).takeIf{it.isNotEmpty()}?.joinToString(",")?.let{"|slots=$it"}?:"")
  return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString(""){"%02x".format(it)}
 }
 fun started(p:Plan)=JSONObject(p.extraData).optString("startedSchedule")==signature(p)
 fun markStarted(p:Plan,value:Boolean=true):Plan {
  val e=JSONObject(p.extraData);if(value)e.put("startedSchedule",signature(p))else e.remove("startedSchedule")
  return p.copy(extraData=e.toString())
 }
 fun enabled(p:Plan)=!p.isDeleted&&!p.isCompleted&&!p.isSkipped&&!started(p)&&mode(p)!=Mode.OFF
 fun label(p:Plan)=when(mode(p)){Mode.AUTO->if(started(p))"Başlandı · takip durdu"else"Otomatik · planına göre";Mode.CUSTOM->PlanTime.reminder(p)?.let{"${it.toLocalDate()} · ${it.toLocalTime()}"}?:"Özel saat seç";Mode.OFF->"Kapalı"}
 // Explicit plan times always win. Legacy quiet settings remain readable but have no delivery effect.
 fun quietAdjusted(time:LocalDateTime,s:Settings)=time
 fun events(p:Plan,s:Settings,otherPlans:List<Plan> = emptyList()):List<Event> {
  if(!s.remindersEnabled||!enabled(p))return emptyList()
  val day=LocalDate.parse(p.date)
  val slots=RoutineSlots.times(p)
  if(slots.isNotEmpty())return slots.filterNot{RoutineSlots.checked(p,it)}.map{Event("slot:$it",day.atTime(LocalTime.parse(it)))}
  if(mode(p)==Mode.CUSTOM)return listOfNotNull(PlanTime.reminder(p)?.let{Event("custom",it)})
  // Untimed automatic plans get no alarm of their own; they are gathered into the calm daily check-ins below.
  val at=PlanTime.start(p)?:PlanTime.end(p)?:return emptyList()
  return listOf(Event("time",at))
 }

 /** A few gentle check-ins per day replace one alarm per untimed plan. Each is skipped when nothing is pending. */
 enum class Digest(val key:String,val time:LocalTime){MORNING("morning",LocalTime.of(9,0)),MIDDAY("midday",LocalTime.of(14,0)),EVENING("evening",LocalTime.of(20,30))}
 fun untimed(p:Plan)=enabled(p)&&mode(p)==Mode.AUTO&&RoutineSlots.times(p).isEmpty()&&PlanTime.start(p)==null&&PlanTime.end(p)==null
 fun digestPlans(plans:List<Plan>,day:LocalDate,s:Settings)=if(!s.remindersEnabled)emptyList()else plans.filter{it.date==day.toString()&&untimed(it)}.distinctBy{it.id}
 fun digestText(slot:Digest,plans:List<Plan>):Pair<String,String> {
  val names=plans.take(4).joinToString(" · "){it.title}+if(plans.size>4)" · +${plans.size-4}" else ""
  val n=plans.size
  return when(slot){
   Digest.MORNING->(if(n==1)"Bugün: ${plans.first().title}" else "Bugün için $n planın var") to (if(n==1)"Gün içinde sana uygun bir an seç." else "$names\nGün içinde sana uygun anları seç.")
   Digest.MIDDAY->(if(n==1)"${plans.first().title} hâlâ bekliyor" else "$n plan hâlâ bekliyor") to (if(n==1)"Kısa bir mola iyi bir fırsat olabilir." else "$names\nKısa bir mola iyi bir fırsat olabilir.")
   Digest.EVENING->"Günü kapatmadan" to (if(n==1)"${plans.first().title} · Tamamladıysan işaretleyebilirsin." else "$names\nTamamladıklarını işaretleyebilirsin.")
  }
 }
 fun body(p:Plan,event:String):String=if(event.startsWith("slot:"))"${event.removePrefix("slot:")} · Zamanı geldi. Bu oturumu işaretleyebilirsin."else when(event){
  "custom"->"${PlanTime.label(p)} · Seçtiğin hatırlatma zamanı."
  "before"->"${PlanTime.label(p)} · Hazırlanmak için küçük bir adım."
  "time"->if(PlanTime.kind(p)==TimeKind.DEADLINE)"Son teslim zamanı. Tamamlayabildin mi?"else"Zamanı geldi. Hazırsan başlayalım."
  "after","last","checkin"->if(PlanOutcome.status(p)==PlanOutcome.Status.PARTIAL)"Kaldığın yerden devam etmek ister misin?"else"Planını tamamladın mı?"
  else->"Biraz sonra demiştin. Şimdi uygun mu?"
 }
}
