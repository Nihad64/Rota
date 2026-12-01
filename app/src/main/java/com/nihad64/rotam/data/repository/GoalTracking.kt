package com.nihad64.rotam.data.repository

import androidx.room.withTransaction
import com.nihad64.rotam.data.db.AppDatabase
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.PlanOutcome
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/** Portable event ledger. Quantities are explicit; titles never supply measurements. */
object GoalTracking {
 fun details(g:Goal)=JSONObject(g.details)
 fun mode(g:Goal)=details(g).optString("mode","legacy")
 fun state(g:Goal)=details(g).optString("state","active")
 fun unit(g:Goal)=if(mode(g)=="steps")"adım" else details(g).optString("unit","oturum")
 fun fields(r:GoalRecord)=JSONObject(r.body)
 fun live(r:GoalRecord)=!fields(r).optBoolean("reversed")&&!fields(r).optBoolean("deleted")
 fun related(g:Goal,records:List<GoalRecord>)=records.filter{fields(it).optString("goalUid")==g.uid}
 fun steps(g:Goal,records:List<GoalRecord>)=related(g,records).filter{it.kind=="GOAL_STEP"&&live(it)}.sortedWith(compareBy<GoalRecord>{fields(it).optInt("position")}.thenBy{it.uid})
 fun logs(g:Goal,records:List<GoalRecord>)=related(g,records).filter{it.kind=="GOAL_LOG"}.sortedWith(compareByDescending<GoalRecord>{fields(it).optString("date")}.thenByDescending{fields(it).optLong("createdAt")}.thenBy{it.uid})
 fun done(step:GoalRecord,records:List<GoalRecord>)=records.any{it.kind=="GOAL_LOG"&&live(it)&&fields(it).optString("stepUid")==step.uid}
 fun next(g:Goal,records:List<GoalRecord>)=GoalGraph.next(g,records)
 fun amount(planUid:String,records:List<GoalRecord>)=records.filter{it.kind=="GOAL_LOG"&&live(it)&&fields(it).optString("planUid")==planUid}.sumOf{fields(it).optDouble("amount",0.0)}
 fun progress(g:Goal,records:List<GoalRecord>,plans:List<Plan>,today:LocalDate=LocalDate.now()):Double {
  if(mode(g)=="legacy")return GoalAgenda.progress(g,plans,today).toDouble()
  if(mode(g)=="steps")return steps(g,records).count{done(it,records)}.toDouble()
  val end=if(mode(g)=="regular")GoalAgenda.periodEnd(g,today)else null
  return (if(mode(g)=="amount")details(g).optDouble("startingAmount",0.0)else 0.0)+logs(g,records).filter{live(it)&&!fields(it).has("stepUid")&&fields(it).optString("unit")==unit(g)&&fields(it).optString("date")<=today.toString()&&(end==null||GoalAgenda.periodEnd(g,LocalDate.parse(fields(it).getString("date")))==end)}.sumOf{fields(it).getDouble("amount")}
 }
 /** Future automatic daily occurrences rest when the amount goal is reached.
  * Stored plans and history remain untouched; undo makes future occurrences visible again. */
 fun visiblePlans(plans:List<Plan>,goals:List<Goal>,records:List<GoalRecord>,today:LocalDate=LocalDate.now()):List<Plan>{
  val resting=goals.filter{mode(it)=="amount"&&(state(it)!="active"||progress(it,records,plans,today)>=target(it,records))}.map{it.id}.toSet()
  return plans.filter{p->p.goalId !in resting || !JSONObject(p.extraData).optBoolean("goalDaily") || p.date<=today.toString() || p.isCompleted || p.isSkipped || amount(p.uid,records)>0}
 }
 fun target(g:Goal,records:List<GoalRecord>)=if(mode(g)=="steps")steps(g,records).size.toDouble()else g.targetCount.toDouble()
 fun summary(g:Goal,records:List<GoalRecord>,plans:List<Plan>):String {
  val target=target(g,records)
  return if(target==0.0)"İlk adım bekliyor" else "${number(progress(g,records,plans))} / ${number(target)} ${unit(g)}"
 }
 fun number(n:Double)=if(n%1.0==0.0)n.toLong().toString()else java.math.BigDecimal.valueOf(n).setScale(6,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
 fun validate(goals:List<Goal>,records:List<GoalRecord>) {
  require(records.map{it.uid}.distinct().size==records.size)
  val goalIds=goals.map{it.uid}.toSet()
  for(g in goals){val d=details(g);listOf("startingAmount","dailyTarget").forEach{key->if(d.has(key))require(d.get(key) is Number)};require(d.optDouble("dailyTarget",0.0).let{it.isFinite()&&it>=0&&it<=1e9});require(mode(g) in listOf("legacy","steps","amount","regular"));require(state(g) in listOf("active","paused","archived","deleted","idea","completed"));require(unit(g).length in 1..40);require(d.optString("reason").length<=1000);require(d.optDouble("startingAmount",0.0).let{it.isFinite()&&it>=0&&it<=1e12})}
  for(r in records){val f=fields(r);require(r.uid.isNotBlank()&&r.uid.length<=512&&r.body.toByteArray().size<=256*1024&&f.getString("uid")==r.uid&&f.getString("goalUid") in goalIds)
   when(r.kind){
    "GOAL_STEP"->{require(f.getString("title").isNotBlank()&&f.getString("title").length<=300);require(f.getInt("position")>=0)}
    "GOAL_LOG"->{f.nullString("sourceLogUid")?.let{sid->require(records.any{it.uid==sid&&it.kind=="GOAL_LOG"&&!fields(it).has("sourceLogUid")&&fields(it).optString("planUid")==f.optString("planUid")}){"Kaynak ilerleme kaydı eksik veya geçersiz."}};val n=f.getDouble("amount");require(n.isFinite()&&n>0&&n<=1e12);LocalDate.parse(f.getString("date"));require(f.getString("unit").isNotBlank());f.nullString("stepUid")?.let{sid->require(records.any{it.kind=="GOAL_STEP"&&it.uid==sid&&fields(it).getString("goalUid")==f.getString("goalUid")})}}
    else->error("Hedef kayıt biçimi desteklenmiyor.")
   }
  }
 }
 fun projected(p:Plan,records:List<GoalRecord>,primaryUid:String?=null):Plan {
  val meta=JSONObject(p.extraData)
  if(!meta.optBoolean("goalTracking")||com.nihad64.rotam.domain.usecase.RoutineSlots.times(p).isNotEmpty())return p
  val n=records.filter{it.kind=="GOAL_LOG"&&live(it)&&fields(it).optString("planUid")==p.uid&&(if(primaryUid!=null)fields(it).optString("goalUid")==primaryUid else if(meta.has("goalPrimaryUid"))fields(it).optString("goalUid")==meta.optString("goalPrimaryUid") else !fields(it).has("sourceLogUid"))}.sumOf{fields(it).optDouble("amount")};val target=meta.optDouble("goalTarget",1.0).coerceAtLeast(0.000001)
  val status=if(n>=target)PlanOutcome.Status.COMPLETED else if(n>0)PlanOutcome.Status.PARTIAL else if(PlanOutcome.status(p) in listOf(PlanOutcome.Status.COMPLETED,PlanOutcome.Status.PARTIAL))PlanOutcome.Status.UNKNOWN else PlanOutcome.status(p)
  meta.put("outcome",status.name).put("completedAmount",n).put("targetAmount",target)
  return p.copy(isCompleted=status==PlanOutcome.Status.COMPLETED,isSkipped=status==PlanOutcome.Status.NOT_DONE,extraData=meta.toString())
 }
}

/** All contribution writes and their plan projection commit in one Room transaction. */
class GoalLedger(private val db:AppDatabase) {
 fun observe()=db.goalRecordDao().observeAll()
 private suspend fun hideGenerated(g:Goal){db.planDao().all().filter{it.goalId==g.id&&GoalAgenda.entry(it)&&it.date>=LocalDate.now().toString()&&!it.isCompleted&&!it.isSkipped&&PlanOutcome.status(it)!=PlanOutcome.Status.PARTIAL}.forEach{db.planDao().update(it.copy(isDeleted=true,extraData=JSONObject(it.extraData).put("agendaHidden",true).toString()))}}
 private suspend fun reconcile(){val rows=GoalGraph.materialized(db.goalDao().all(),db.planDao().all(),db.goalRecordDao().all());val before=db.goalRecordDao().all().associateBy{it.uid};rows.filter{before[it.uid]!=it}.forEach{db.goalRecordDao().save(it)};val goals=db.goalDao().all().associateBy{it.id};val logs=rows.filter{it.kind=="GOAL_LOG"}.groupBy{GoalTracking.fields(it).optString("planUid")};for(p in db.planDao().all()){val n=GoalTracking.projected(p,logs[p.uid].orEmpty(),goals[p.goalId]?.uid);if(n!=p)db.planDao().update(n)}}
 suspend fun saveGoal(g:Goal,expected:Goal?=null,firstStep:String="",restart:Boolean=false):Long=db.withTransaction {
  val old=expected?.let{db.goalDao().byId(it.id)}
  if(expected!=null)check(old==expected){"Hedef başka cihazda değişti. Yeniden aç."}
  val history=old?.let{GoalTracking.logs(it,db.goalRecordDao().all()).isNotEmpty()||it.currentCount>0||db.planDao().all().any{p->p.goalId==it.id&&p.isCompleted}}?:false
  val changed=old!=null&&(GoalTracking.mode(g)!=GoalTracking.mode(old)||GoalTracking.unit(g)!=GoalTracking.unit(old)||g.period!=old.period)
  check(!history||!changed||restart){"Bu hedefin geçmişi var. Takip biçimini değiştirmek için geçmişi koruyarak yeni takip başlat."}
  require(g.title.trim().isNotEmpty()&&g.title.length<=300&&g.targetCount>0)
  var next=if(firstStep.isNotBlank()&&GoalTracking.mode(g)!="steps")g.copy(details=GoalTracking.details(g).put("nextTitle",firstStep.trim()).toString())else g
  if(history&&changed&&restart){hideGenerated(old!!);db.goalDao().update(old.copy(details=GoalTracking.details(old).put("state","archived").toString()));next=g.copy(id=0,uid=UUID.randomUUID().toString(),currentCount=0)}
  GoalTracking.validate(listOf(next),emptyList())
  GoalGraph.validate(db.goalDao().all().filter{it.id!=next.id}+next,db.goalRecordDao().all())
  if(GoalTracking.state(next)!="active")hideGenerated(next)
  val id=if(next.id==0L)db.goalDao().insert(next)else{db.goalDao().update(next);next.id}
  if(firstStep.isNotBlank()&&GoalTracking.mode(next)=="steps")addStep(db.goalDao().byId(id)!!,firstStep)
  val daily=GoalTracking.details(next).optDouble("dailyTarget",0.0)
  if(GoalTracking.mode(next)=="amount"&&daily>0&&GoalTracking.state(next)=="active"){
   val goal=db.goalDao().byId(id)!!;val today=LocalDate.now().toString()
   val existing=db.seriesDao().all().firstOrNull{PlanJson.decode(JSONObject(it.template)).goalId==id}
   fun withTarget(p:Plan):Plan{val m=JSONObject(p.extraData).put("goalTracking",true).put("goalPrimaryUid",goal.uid).put("goalTitle",goal.title).put("goalTarget",daily).put("goalUnit",GoalTracking.unit(goal)).put("goalDaily",true);m.remove("goalStepUid");return p.copy(goalId=id,extraData=m.toString())}
   if(existing==null){val p=withTarget(Plan(uid=UUID.nameUUIDFromBytes("rotam-goal-step/${goal.uid}/daily-routine".toByteArray()).toString(),title="${GoalTracking.number(daily)} ${GoalTracking.unit(goal)} · ${goal.title}",date=today,category=goal.category,repeatType="daily",createdAt=0));PlanRepository(db).create(p)}
   else{val template=withTarget(PlanJson.decode(JSONObject(existing.template)));db.seriesDao().update(existing.copy(template=PlanJson.encode(template).toString()));db.planDao().bySeries(existing.id).filter{it.date>=today&&!it.isCompleted&&!it.isSkipped&&!JSONObject(it.extraData).optBoolean("goalDailyOverride")&&GoalTracking.amount(it.uid,db.goalRecordDao().all())==0.0}.forEach{db.planDao().update(withTarget(it))}}
  }
  id
 }
 suspend fun addStep(g:Goal,title:String,uid:String=UUID.randomUUID().toString())=db.withTransaction {
  check(GoalTracking.state(g)=="active");require(title.trim().length in 1..300)
  if(db.goalRecordDao().byUid(uid)==null){val n=GoalTracking.steps(g,db.goalRecordDao().all()).size;val f=JSONObject().put("uid",uid).put("goalUid",g.uid).put("title",title.trim()).put("position",n);db.goalRecordDao().save(GoalRecord(uid,"GOAL_STEP",f.toString()))}
 }
 suspend fun editStep(step:GoalRecord,title:String,position:Int)=db.withTransaction {
  check(db.goalRecordDao().byUid(step.uid)==step){"Adım değişti. Yeniden aç."};require(title.trim().length in 1..300)
  db.goalRecordDao().save(step.copy(body=GoalTracking.fields(step).put("title",title.trim()).put("position",position.coerceAtLeast(0)).toString()))
 }
 suspend fun reorder(g:Goal,step:GoalRecord,direction:Int)=db.withTransaction {
  val steps=GoalTracking.steps(g,db.goalRecordDao().all()).toMutableList();val i=steps.indexOfFirst{it.uid==step.uid};val j=i+direction
  if(i>=0&&j in steps.indices){val a=steps[i];steps[i]=steps[j];steps[j]=a;steps.forEachIndexed{n,r->db.goalRecordDao().save(r.copy(body=GoalTracking.fields(r).put("position",n).toString()))}}
 }
 suspend fun record(g:Goal,amount:Double,plan:Plan?=null,step:GoalRecord?=null,uid:String=UUID.randomUUID().toString(),day:String=LocalDate.now().toString(),restore:Boolean=false)=db.withTransaction {
  check(db.goalDao().byId(g.id)==g){"Hedef değişti. Güncel hedefi yeniden aç."}
  check(GoalTracking.state(g)=="active"||plan!=null&&GoalTracking.state(g)=="paused"){"Hedefe ara verilmiş. Önce devam et."}
  require(amount.isFinite()&&amount>0&&amount<=1e12);require(day<=LocalDate.now().toString());LocalDate.parse(day)
  if(GoalTracking.mode(g)=="steps")require(step!=null&&amount==1.0||plan!=null&&JSONObject(plan.extraData).optBoolean("goalActivity")){"Adım hedefinde tamamlanan adımı seç."}
  if(step!=null)check(db.goalRecordDao().byUid(step.uid)==step&&GoalTracking.fields(step).getString("goalUid")==g.uid){"Adımın hedefi değişmiş."}
  val old=db.goalRecordDao().byUid(uid)
  if(old!=null)check(GoalTracking.fields(old).getString("goalUid")==g.uid&&GoalTracking.fields(old).nullString("planUid")==plan?.uid){"İlerleme kimliği başka kayda ait."}
  if(old==null){
   val current=plan?.let{db.planDao().byUid(it.uid)?:error("Plan bulunamadı.")}
   check(current==null||GoalGraph.linked(current,g)){"Planın hedefi değişmiş."}
   val f=JSONObject().put("uid",uid).put("goalUid",g.uid).put("amount",amount).put("unit",if(step!=null)"adım"else plan?.let{GoalGraph.planUnit(it,g)}?:GoalTracking.unit(g)).put("date",day).put("createdAt",System.currentTimeMillis()).put("reversed",false)
   current?.let{f.put("planUid",it.uid).put("planTitle",it.title)};step?.let{f.put("stepUid",it.uid).put("stepTitle",GoalTracking.fields(it).getString("title"))}
   db.goalRecordDao().save(GoalRecord(uid,"GOAL_LOG",f.toString()))
  }else if(restore&&GoalTracking.fields(old).optBoolean("reversed")){db.goalRecordDao().save(old.copy(body=GoalTracking.fields(old).put("reversed",false).toString()))}
  reconcile()
 }
 suspend fun correct(record:GoalRecord,amount:Double?=null,reversed:Boolean=false)=db.withTransaction {
  check(db.goalRecordDao().byUid(record.uid)==record){"Kayıt değişti. Geçmişi yeniden aç."}
  check(!GoalTracking.fields(record).has("sourceLogUid")){"Bu kayıt kaynak planından güncellenir."}
  if(amount!=null)require(amount.isFinite()&&amount>0&&amount<=1e12)
  val f=GoalTracking.fields(record).put("reversed",reversed);if(amount!=null)f.put("amount",amount)
  db.goalRecordDao().save(record.copy(body=f.toString()));reconcile()
 }
 suspend fun schedule(g:Goal,step:GoalRecord?,title:String,quantity:Double=1.0):Plan=db.withTransaction {
  check(GoalTracking.state(g)=="active"){"Önce hedefe devam et."};require(title.trim().length in 1..300&&quantity.isFinite()&&quantity>0)
  val token=step?.uid?:"${LocalDate.now()}"
  val uid=UUID.nameUUIDFromBytes("rotam-goal-step/${g.uid}/$token".toByteArray()).toString()
  db.planDao().byUid(uid)?.let{existing->if(existing.isDeleted){val restored=com.nihad64.rotam.domain.usecase.PlanTime.moved(existing,LocalDate.now()).copy(isDeleted=false);db.planDao().update(restored);return@withTransaction restored};return@withTransaction existing}
  val meta=JSONObject().put("goalTracking",true).put("goalPrimaryUid",g.uid).put("goalTarget",if(step!=null)1.0 else quantity).put("goalTitle",g.title).put("reminderMode","auto")
  step?.let{meta.put("goalStepUid",it.uid)}
  val p=Plan(uid=uid,title=title.trim(),date=LocalDate.now().toString(),createdAt=0,category=g.category,goalId=g.id,extraData=meta.toString())
  val id=db.planDao().insert(p);p.copy(id=id)
 }
 suspend fun link(p:Plan,g:Goal,step:GoalRecord?=null,target:Double=1.0)=db.withTransaction {
  require(target.isFinite()&&target>0);check(GoalTracking.state(g)=="active");check(GoalTracking.amount(p.uid,db.goalRecordDao().all())==0.0){"Bu planın ilerleme geçmişi var; bağlantı değiştirilemez."}
  check(!p.isCompleted){"Tamamlanmış planı bağlamak için önce sonucunu geri al."}
  val additional=p.goalId!=null&&p.goalId!=g.id
  fun metadata(q:Plan):JSONObject{val m=JSONObject(q.extraData);if(additional){val links=GoalGraph.links(q).filter{it.optString("goalUid")!=g.uid};val link=JSONObject().put("goalUid",g.uid).put("target",target);step?.let{link.put("stepUid",it.uid)};m.put("goalLinks",org.json.JSONArray(links+link))}else{m.put("goalTracking",GoalTracking.mode(g)!="legacy").put("goalPrimaryUid",g.uid).put("goalTarget",target).put("goalTitle",g.title);if(GoalTracking.mode(g)=="steps"&&p.seriesId!=0L&&step==null)m.put("goalActivity",true).put("goalUnit","oturum");m.remove("goalStepUid");step?.let{m.put("goalStepUid",it.uid)}};return m}
  val m=metadata(p)
  if(p.seriesId!=0L){
   val s=db.seriesDao().byId(p.seriesId)?:error("Rutin bulunamadı.");val t=PlanJson.decode(JSONObject(s.template));val tm=metadata(t)
   db.seriesDao().update(s.copy(template=PlanJson.encode(t.copy(goalId=if(additional)t.goalId else g.id,extraData=tm.toString())).toString()))
   db.planDao().bySeries(p.seriesId).filter{it.date>=LocalDate.now().toString()&&!it.isCompleted&&GoalTracking.amount(it.uid,db.goalRecordDao().all())==0.0}.forEach{q->db.planDao().update(q.copy(goalId=if(additional)q.goalId else g.id,extraData=metadata(q).toString()))}
  }
  db.planDao().update(p.copy(goalId=if(additional)p.goalId else g.id,extraData=m.toString()))
 }
 suspend fun planOutcome(old:Plan,next:Plan):Plan=db.withTransaction {
  val g=old.goalId?.let{db.goalDao().byId(it)}?:return@withTransaction next
  if(GoalTracking.mode(g)=="legacy"||!JSONObject(old.extraData).optBoolean("goalTracking"))return@withTransaction next
  val rows=db.goalRecordDao().all();val before=GoalGraph.amount(old,g,rows);val status=PlanOutcome.status(next)
  if(status==PlanOutcome.status(old)&&JSONObject(next.extraData).optDouble("completedAmount",0.0)==JSONObject(old.extraData).optDouble("completedAmount",0.0))return@withTransaction next
  if(status==PlanOutcome.Status.COMPLETED||status==PlanOutcome.Status.PARTIAL){
   val sid=JSONObject(old.extraData).nullString("goalStepUid");val step=rows.firstOrNull{it.uid==sid&&it.kind=="GOAL_STEP"}
   if(step!=null||GoalGraph.planUnit(old,g)=="oturum"){
    record(g,1.0,old,step,uid=if(step!=null)"step:${step.uid}"else"session:${g.uid}:${old.uid}",day=old.date,restore=true)
   }else{
    val n=JSONObject(next.extraData).optDouble("completedAmount",Double.NaN)
    check(n.isFinite()&&n>before){"${GoalTracking.unit(g)} miktarını İlerleme kaydet ile gir. Plan başlığından miktar tahmin edilmez."}
    record(g,n-before,old,day=old.date)
   }
  }else if(status==PlanOutcome.Status.UNKNOWN||status==PlanOutcome.Status.NOT_DONE){
   rows.filter{it.kind=="GOAL_LOG"&&GoalTracking.live(it)&&GoalTracking.fields(it).optString("planUid")==old.uid}.forEach{db.goalRecordDao().save(it.copy(body=GoalTracking.fields(it).put("reversed",true).toString()))}
  }
  GoalTracking.projected(next,db.goalRecordDao().all(),g.uid)
 }
}
