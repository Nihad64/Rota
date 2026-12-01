package com.nihad64.rotam.data.repository
import androidx.room.withTransaction
import com.nihad64.rotam.data.db.*
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID
data class RoutineDeletion(val before:PlanSeries,val after:PlanSeries,val beforePlans:List<Plan>,val afterPlans:List<Plan>)
class PlanRepository(private val db:AppDatabase){
 private val dao=db.planDao();private val lock=Mutex()
 fun observeDay(d:LocalDate):Flow<List<Plan>> = flow{ensure(d.minusDays(7),d);emitAll(visible(dao.observeByDate(d.toString())))}
 fun observeRange(f:LocalDate,t:LocalDate):Flow<List<Plan>> = flow{ensure(f.minusDays(7),t);emitAll(visible(dao.observeRange(f.toString(),t.toString())))}
 fun observeAll()=dao.observeAll()
 fun observeVisibleAll()=visible(dao.observeAll())
 private fun visible(flow:Flow<List<Plan>>)=combine(flow,db.goalDao().observeAll(),db.goalRecordDao().observeAll()){p,g,r->GoalTracking.visiblePlans(p,g,r)}
 suspend fun visiblePlans(plans:List<Plan>)=GoalTracking.visiblePlans(plans,db.goalDao().all(),db.goalRecordDao().all())
 fun observeCompletedByCategory()=dao.observeCompletedByCategory();fun observeCompletedDays()=dao.observeCompletedDays()
 suspend fun range(f:LocalDate,t:LocalDate):List<Plan>{ensure(f,t);return visiblePlans(dao.range(f.toString(),t.toString()))}
 suspend fun byId(id:Long)=dao.byId(id)
 suspend fun upcoming(f:LocalDate)=dao.upcoming(f.toString())
 suspend fun pendingBetween(f:LocalDate,t:LocalDate)=visiblePlans(dao.pendingBetween(f.toString(),t.toString()))
 suspend fun update(p:Plan){require(PlanTime.validate(p)==null){PlanTime.validate(p).orEmpty()};db.withTransaction{val old=dao.byId(p.id);dao.update(if(old==null)p else GoalLedger(db).planOutcome(old,p))}}
 suspend fun routineSlot(expected:Plan,time:String,done:Boolean)=db.withTransaction{
  val p=dao.byId(expected.id)?:error("Rutin bulunamadı.");check(p==expected){"Rutin değişti. Güncel kartı kullan."};check(p.date<=LocalDate.now().toString()){"Gelecek oturumlar tamamlanamaz."}
  val next=RoutineSlots.change(p,time,done)
  if(next.isCompleted)dao.update(GoalLedger(db).planOutcome(p,next))else{
   if(p.isCompleted){GoalLedger(db).planOutcome(p,PlanOutcome.record(p,PlanOutcome.Status.UNKNOWN))}
   dao.update(next)
  }
 }
 suspend fun setStarted(id:Long,uid:String,value:Boolean=true)=db.withTransaction{
  val p=dao.byId(id)?:return@withTransaction
  check(p.uid==uid){"Plan değişmiş; güncel kaydı aç."}
  if(!p.isDeleted&&!p.isCompleted&&!p.isSkipped)dao.update(ReminderPolicy.markStarted(p,value))
 }
 suspend fun setFocusSeconds(id:Long,seconds:Long)=dao.setFocusSeconds(id,seconds)
 suspend fun recordFocusSegment(id:Long,uid:String,startedAt:Long,seconds:Long,total:Long)=db.withTransaction{
  val current=dao.byId(id)?:return@withTransaction
  dao.update(FocusLedger.record(current,uid,startedAt,seconds,total))
 }
 suspend fun restore(p:Plan)=dao.update(p)
 suspend fun delete(p:Plan)=dao.update(RoutineState.deliberateDeletion(p))
 suspend fun clear()=db.withTransaction{dao.clear();db.seriesDao().clear()}
 suspend fun create(p:Plan):List<Plan> = lock.withLock{db.withTransaction{
  require(PlanTime.validate(p)==null){PlanTime.validate(p).orEmpty()}
  val existing=dao.byUid(p.uid);if(existing!=null)return@withTransaction listOf(existing)
  val existingSeries=db.seriesDao().all().firstOrNull{PlanJson.decode(JSONObject(it.template)).uid==p.uid}
  if(existingSeries!=null)return@withTransaction dao.bySeries(existingSeries.id)
  if(p.repeatType=="none"){val id=dao.insert(p.copy(id=0));listOf(p.copy(id=id))}else{
   val id=db.seriesDao().insert(PlanSeries(template=PlanJson.encode(p).toString(),anchor=p.date,untilDate=p.repeatUntil,uid=java.util.UUID.nameUUIDFromBytes("rotam-goal-step/${p.uid}/routine-series".toByteArray()).toString()))
   generate(db.seriesDao().byId(id)!!,LocalDate.parse(p.date),maxOf(LocalDate.now().plusDays(400),LocalDate.parse(p.date).plusDays(60)))
   dao.bySeries(id)
  }
 }}
 suspend fun ensure(f:LocalDate,t:LocalDate)=lock.withLock{db.withTransaction{db.seriesDao().all().forEach{generate(it,f,t)};GoalAgenda.ensure(db,LocalDate.now(),t)}}
 private suspend fun generate(s:PlanSeries,f:LocalDate,t:LocalDate){
  val p=PlanOutcome.fresh(PlanJson.decode(JSONObject(s.template))).copy(repeatUntil=s.untilDate)
  if(RoutineState.deleted(p)||RoutineState.paused(p))return
  val days=Recurrence.dates(p,LocalDate.parse(s.anchor),f,t)
  val existing = dao.existingKeys(s.id).toHashSet()
  val missing = days.filterNot { "${s.id}:$it" in existing }
  if (missing.isEmpty()) return
  dao.insertAll(missing.map{d->val key="${s.id}:$d";PlanTime.moved(p,d).copy(id=0,uid=RecordIdentity.occurrence(s.uid,d.toString()),seriesId=s.id,occurrenceKey=key,originalDate=d.toString(),isCompleted=false,isSkipped=false,isDeleted=false,focusSeconds=0)})
 }
 suspend fun setRoutinePaused(id:Long,paused:Boolean,date:LocalDate=LocalDate.now())=lock.withLock{db.withTransaction{
  val series=db.seriesDao().byId(id)?:error("Rutin bulunamadı.")
  val template=PlanJson.decode(JSONObject(series.template))
  check(!RoutineState.deleted(template)){"Bu rutin silinmiş. Önce silme işlemini geri al."}
  if(RoutineState.paused(template)==paused)return@withTransaction
  db.seriesDao().update(series.copy(template=PlanJson.encode(RoutineState.change(template,paused,date)).toString()))
  val instances=dao.bySeries(id)
  if(paused){
   instances.filter{!it.isDeleted&&!it.isCompleted&&!it.isSkipped&&PlanOutcome.status(it)!=PlanOutcome.Status.PARTIAL&&it.date>=date.toString()}
    .forEach{dao.update(RoutineState.suspendOccurrence(it))}
  }else{
   instances.filter{it.isDeleted&&RoutineState.suspended(it)&&it.date>=date.toString()}.forEach{dao.update(RoutineState.resumeOccurrence(it))}
   generate(db.seriesDao().byId(id)!!,date,date.plusDays(400))
  }
 }}
 suspend fun deleteRoutine(id:Long,date:LocalDate=LocalDate.now()):RoutineDeletion?=lock.withLock{db.withTransaction{
  val before=db.seriesDao().byId(id)?:return@withTransaction null
  val template=PlanJson.decode(JSONObject(before.template))
  if(RoutineState.deleted(template))return@withTransaction null
  val after=before.copy(template=PlanJson.encode(RoutineState.deletion(template,date)).toString(),untilDate=minOf(before.untilDate?:date.minusDays(1).toString(),date.minusDays(1).toString()))
  val rows=dao.bySeries(id).filter{!it.isDeleted&&!it.isCompleted&&!it.isSkipped&&PlanOutcome.status(it)!=PlanOutcome.Status.PARTIAL}
  val changed=rows.map{RoutineState.deliberateDeletion(it)}
  db.seriesDao().update(after);changed.forEach{dao.update(it)}
  RoutineDeletion(before,after,rows,changed)
 }}
 suspend fun undoRoutineDeletion(snapshot:RoutineDeletion)=lock.withLock{db.withTransaction{
  check(db.seriesDao().byId(snapshot.before.id)==snapshot.after){"Rutin başka bir işlemde değişti. Eski silme işlemi geri alınamadı."}
  check(snapshot.afterPlans.all{dao.byId(it.id)==it}){"Rutin kayıtları değişti. Güncel kayıtlar korunarak geri alma durdu."}
  db.seriesDao().update(snapshot.before);snapshot.beforePlans.forEach{dao.update(it)}
 }}
 suspend fun edit(old:Plan,proposed:Plan,scope:EditScope)=lock.withLock{db.withTransaction{
  val current=dao.byId(old.id) ?: error("Plan bulunamadı.")
  check(current.copy(focusSeconds=old.focusSeconds,extraData=FocusLedger.withoutLedger(current.extraData))==old.copy(extraData=FocusLedger.withoutLedger(old.extraData))){"Plan öneriden sonra değişmiş. Güncel bilgileri kontrol edip yeniden dene."}
  val p=GoalTracking.projected(PlanOutcome.preserveSchedule(current,FocusLedger.retainLedger(proposed,current)),db.goalRecordDao().all(),current.goalId?.let{db.goalDao().byId(it)?.uid})
  require(PlanTime.validate(p)==null){PlanTime.validate(p).orEmpty()}
  if(scope!=EditScope.THIS&&p.repeatUntil!=null)require(p.repeatUntil>=p.date){"Tekrar bitişi yeni ilk günden önce olamaz."}
  val s=if(old.seriesId==0L)null else db.seriesDao().byId(old.seriesId)
  if(s==null){
   if(p.repeatType=="none"){dao.update(p.copy(id=old.id,uid=old.uid))}else{
    val sid=db.seriesDao().insert(PlanSeries(template=PlanJson.encode(p).toString(),anchor=p.date,untilDate=p.repeatUntil,uid=java.util.UUID.nameUUIDFromBytes("rotam-goal-step/${p.uid}/routine-series".toByteArray()).toString()))
    dao.update(p.copy(id=old.id,uid=RecordIdentity.occurrence(db.seriesDao().byId(sid)!!.uid,p.date),seriesId=sid,occurrenceKey="$sid:${p.date}",originalDate=p.date))
    generate(db.seriesDao().byId(sid)!!,LocalDate.parse(p.date),maxOf(LocalDate.now().plusDays(400),LocalDate.parse(p.date).plusDays(60)))
   }
  }else if(scope==EditScope.THIS){dao.update(p.copy(id=old.id,uid=old.uid,seriesId=old.seriesId,occurrenceKey=old.occurrenceKey,originalDate=old.originalDate,repeatType=old.repeatType))}
  else{
   val from=if(scope==EditScope.ALL)LocalDate.parse(s.anchor)else LocalDate.parse(old.originalDate?:old.date)
   val shift=java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(old.date),LocalDate.parse(p.date))
   val all=dao.bySeries(s.id);db.seriesDao().update(s.copy(untilDate=from.minusDays(1).toString()))
   all.filter{LocalDate.parse(it.originalDate?:it.date)>=from&&!it.isCompleted&&!it.isSkipped&&PlanOutcome.status(it)!=PlanOutcome.Status.PARTIAL}.forEach{dao.update(it.copy(isDeleted=true))}
   val anchor=from.plusDays(shift)
   val fresh=PlanOutcome.fresh(PlanTime.moved(p,anchor)).copy(id=0,uid=UUID.randomUUID().toString(),seriesId=0,occurrenceKey=null,originalDate=null,isCompleted=false,isSkipped=false,isDeleted=false,focusSeconds=0)
   if(fresh.repeatType=="none")dao.insert(fresh)else{
    val id=db.seriesDao().insert(PlanSeries(template=PlanJson.encode(fresh).toString(),anchor=anchor.toString(),untilDate=fresh.repeatUntil))
    // Completed/skipped history and deleted exceptions remain single occurrences.
    all.filter{LocalDate.parse(it.originalDate?:it.date)>=from&&(it.isCompleted||it.isSkipped||it.isDeleted||PlanOutcome.status(it)==PlanOutcome.Status.PARTIAL)}.forEach{
     val d=LocalDate.parse(it.originalDate?:it.date).plusDays(shift);val key="$id:$d"
     dao.insert(PlanTime.moved(fresh,d).copy(uid=RecordIdentity.occurrence(db.seriesDao().byId(id)!!.uid,d.toString()),seriesId=id,occurrenceKey=key,originalDate=d.toString(),isDeleted=true))
    }
    generate(db.seriesDao().byId(id)!!,anchor,maxOf(LocalDate.now().plusDays(400),anchor.plusDays(60)))
   }
  }
 }}
}
class GoalRepository(private val db:AppDatabase) {
 private val dao=db.goalDao()
 fun observeAll()=dao.observeAll()
 suspend fun create(g:Goal):Long { require(g.title.isNotBlank() && g.targetCount>0);return dao.insert(g) }
 suspend fun adjust(id:Long,delta:Int)=db.withTransaction {
  val g=dao.byId(id) ?: return@withTransaction
  val today=LocalDate.now().toString()
  val base=if(g.dueDate<today)0 else g.currentCount
  val count=(base.toLong()+delta.toLong()).coerceIn(0L,g.targetCount.toLong()).toInt()
  dao.update(g.copy(currentCount=count,isCompleted=count>=g.targetCount,dueDate=GoalAgenda.periodEnd(g,LocalDate.parse(today)).toString()))
 }
 suspend fun editDetails(id:Long,title:String,target:Int,period:String,category:String,due:String)=db.withTransaction {
  require(title.isNotBlank() && target>0)
  val old=dao.byId(id)?:error("Hedef bulunamadı.")
  db.planDao().all().filter{it.goalId==id && GoalAgenda.entry(it) && it.date>=LocalDate.now().toString() && !it.isCompleted}.forEach{db.planDao().update(it.copy(title=title.trim(),category=category))}
  dao.update(old.copy(title=title.trim(),targetCount=target,period=period,category=category,dueDate=if(old.period==period)old.dueDate else due,isCompleted=old.currentCount>=target))
 }
 suspend fun update(g:Goal)=dao.update(g)
 suspend fun delete(g:Goal)=db.withTransaction {
  if(GoalTracking.mode(g)!="legacy"||db.goalRecordDao().all().any{GoalTracking.fields(it).optString("goalUid")==g.uid}){dao.update(g.copy(details=GoalTracking.details(g).put("state","archived").toString()));return@withTransaction}
  db.planDao().all().filter{it.goalId==g.id}.forEach{db.planDao().update(it.copy(goalId=null,isDeleted=it.isDeleted || (GoalAgenda.entry(it) && !it.isCompleted && it.date>=LocalDate.now().toString())))}
  db.seriesDao().all().forEach{s->val p=PlanJson.decode(JSONObject(s.template));if(p.goalId==g.id)db.seriesDao().update(s.copy(template=PlanJson.encode(p.copy(goalId=null)).toString()))}
  dao.delete(g)
 }
 suspend fun clear()=dao.clear()
}
