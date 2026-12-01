package com.nihad64.rotam.data.repository

import androidx.room.withTransaction
import com.nihad64.rotam.data.db.AppDatabase
import com.nihad64.rotam.data.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Optional graph facts never replace the contribution ledger or invent a project percentage. */
object GoalGraph {
 fun strings(o:JSONObject,key:String):List<String> = o.optJSONArray(key)?.let{a->(0 until a.length()).map{a.getString(it)}}.orEmpty()
 fun parent(g:Goal)=GoalTracking.details(g).nullString("parentUid")
 fun available(g:Goal,goals:List<Goal>,seen:Set<String> = emptySet()):Boolean = g.uid !in seen && GoalTracking.state(g)=="active" && (parent(g)?.let{id->goals.firstOrNull{it.uid==id}?.let{available(it,goals,seen+g.uid)}?:false}?:true)
 fun children(g:Goal,goals:List<Goal>)=goals.filter{parent(it)==g.uid&&GoalTracking.state(it)!="deleted"}
 fun planUnit(p:Plan,g:Goal)=if(p.goalId==g.id)JSONObject(p.extraData).nullString("goalUnit")?:GoalTracking.unit(g) else GoalTracking.unit(g)
 fun linked(p:Plan,g:Goal)=p.goalId==g.id||links(p).any{it.optString("goalUid")==g.uid}
 fun links(p:Plan):List<JSONObject> = JSONObject(p.extraData).optJSONArray("goalLinks")?.let{a->(0 until a.length()).map{a.getJSONObject(it)}}.orEmpty()
 fun link(p:Plan,g:Goal):JSONObject? = if(p.goalId==g.id)JSONObject().put("goalUid",g.uid).put("target",JSONObject(p.extraData).optDouble("goalTarget",1.0)).also{JSONObject(p.extraData).nullString("goalStepUid")?.let{s->it.put("stepUid",s)}}else links(p).firstOrNull{it.optString("goalUid")==g.uid}
 fun amount(p:Plan,g:Goal,rows:List<GoalRecord>)=GoalTracking.logs(g,rows).filter{GoalTracking.live(it)&&GoalTracking.fields(it).optString("planUid")==p.uid}.sumOf{GoalTracking.fields(it).optDouble("amount")}
 fun completed(g:Goal,goals:List<Goal>,rows:List<GoalRecord>,plans:List<Plan>,seen:Set<String> = emptySet()):Boolean{
  if(g.uid in seen)return false
  if(GoalTracking.state(g)=="completed")return true
  val child=children(g,goals);val steps=GoalTracking.steps(g,rows)
  val measured=if(GoalTracking.mode(g)=="steps")steps.isNotEmpty()&&steps.all{GoalTracking.done(it,rows)}else GoalTracking.progress(g,rows,plans)>=GoalTracking.target(g,rows)
  return (measured||steps.isEmpty()&&child.isNotEmpty())&&child.all{completed(it,goals,rows,plans,seen+g.uid)}
 }
 fun eligible(step:GoalRecord,rows:List<GoalRecord>):Boolean{val f=GoalTracking.fields(step);return f.optString("blocker").isBlank()&&strings(f,"dependsOn").all{id->rows.firstOrNull{it.uid==id&&it.kind=="GOAL_STEP"}?.let{GoalTracking.done(it,rows)}==true}}
 fun next(g:Goal,rows:List<GoalRecord>,minutes:Int=Int.MAX_VALUE,skip:Set<String> = emptySet())=GoalTracking.steps(g,rows).firstOrNull{!GoalTracking.done(it,rows)&&it.uid !in skip&&eligible(it,rows)&&GoalTracking.fields(it).optInt("minutes",0)<=minutes}
 fun stateLabel(g:Goal,goals:List<Goal>,rows:List<GoalRecord>,plans:List<Plan>)=when(GoalTracking.state(g)){"idea"->"Fikir";"paused"->"Ara verildi";"archived"->"Arşivde";"completed"->"Tamamlandı";else->if(completed(g,goals,rows,plans))"Tamamlandı"else if(GoalTracking.details(g).optBoolean("focus"))"Odakta"else"Devam ediyor"}
 fun validatePlans(goals:List<Goal>,rows:List<GoalRecord>,plans:List<Plan>){
  val ids=goals.map{it.uid}.toSet();val steps=rows.filter{it.kind=="GOAL_STEP"}.associateBy{it.uid}
  for(p in plans){val links=links(p);require(links.size<=24&&links.map{it.getString("goalUid")}.distinct().size==links.size){"Hedef bağlantıları doğrulanamadı."};for(link in links){require(link.getString("goalUid") in ids);val n=link.optDouble("target",1.0);require(n.isFinite()&&n>0&&n<=1e12);link.nullString("stepUid")?.let{sid->require(steps[sid]?.let{GoalTracking.fields(it).getString("goalUid")==link.getString("goalUid")}==true)}};JSONObject(p.extraData).nullString("goalUnit")?.let{require(it.length in 1..40)}}
 }
 fun validate(goals:List<Goal>,rows:List<GoalRecord>){
  val index=goals.associateBy{it.uid};val steps=rows.filter{it.kind=="GOAL_STEP"}.associateBy{it.uid}
  fun walk(id:String,path:Set<String>){require(path.size<64&&id !in path){"Hedef bağlantısında döngü var."};val g=index[id]?:error("Bağlı hedef bulunamadı.");val d=GoalTracking.details(g);(listOfNotNull(parent(g))+strings(d,"dependsOnGoals")).forEach{walk(it,path+id)}}
  goals.forEach{walk(it.uid,emptySet());val d=GoalTracking.details(it);require(d.optString("blocker").length<=1000);d.nullString("deadline")?.takeIf{it.isNotBlank()}?.let{day->LocalDate.parse(day)}}
  fun walkStep(id:String,path:Set<String>){require(path.size<64&&id !in path){"Adım bağımlılıklarında döngü var."};val s=steps[id]?:error("Bağlı adım bulunamadı.");val f=GoalTracking.fields(s);require(f.optInt("minutes",0) in 0..1440);strings(f,"dependsOn").forEach{dep->require(steps.containsKey(dep)){"Bağlı adım yok."};walkStep(dep,path+id)}}
  steps.keys.forEach{walkStep(it,emptySet())}
 }
}

suspend fun GoalLedger.setGraph(db:AppDatabase,g:Goal,changes:JSONObject)=db.withTransaction{
 check(db.goalDao().byId(g.id)==g){"Hedef değişti. Yeniden aç."}
 val d=GoalTracking.details(g);changes.keys().forEach{d.put(it,changes.get(it))};val next=g.copy(details=d.toString())
 GoalGraph.validate(db.goalDao().all().map{if(it.id==g.id)next else it},db.goalRecordDao().all());saveGoal(next,g)
}

/** One actual measurement can support compatible goals; different units are never guessed. */
fun GoalGraph.materialized(goals:List<Goal>,plans:List<Plan>,records:List<GoalRecord>):List<GoalRecord>{
 val byUid=records.associateBy{it.uid};val byPlan=records.filter{it.kind=="GOAL_LOG"}.groupBy{GoalTracking.fields(it).optString("planUid")};val byGoal=goals.associateBy{it.id}
 val result=byUid.toMutableMap()
 for(row in records){val f=GoalTracking.fields(row);val source=f.nullString("sourceLogUid")?.let{sid->byUid[sid]}?:continue;val sf=GoalTracking.fields(source);f.put("reversed",!GoalTracking.live(source));if(f.optString("unit")==sf.optString("unit"))f.put("amount",sf.optDouble("amount"));result[row.uid]=row.copy(body=f.toString())}
 for(p in plans){if(links(p).isEmpty())continue;val primary=byGoal[p.goalId]?:continue
  val logs=byPlan[p.uid].orEmpty().filter{GoalTracking.fields(it).optString("goalUid")==primary.uid};val source=logs.filter{!GoalTracking.fields(it).has("sourceLogUid")}.sortedWith(compareByDescending<GoalRecord>{GoalTracking.fields(it).optString("date")}.thenByDescending{GoalTracking.fields(it).optLong("createdAt")}.thenBy{it.uid})
  val reached=logs.filter{GoalTracking.live(it)}.sumOf{GoalTracking.fields(it).optDouble("amount")}>=JSONObject(p.extraData).optDouble("goalTarget",1.0)
  for(link in links(p)){val g=goals.firstOrNull{it.uid==link.optString("goalUid")}?:continue;if(g.uid==primary.uid)continue
   val activity=GoalTracking.mode(g)=="steps"&&!link.has("stepUid")
   val compatible=activity||source.any{GoalTracking.fields(it).optString("unit")==GoalTracking.unit(g)}&&GoalTracking.mode(g)!="steps"
   if(compatible)for(log in source){if(!activity&&GoalTracking.fields(log).optString("unit")!=GoalTracking.unit(g))continue;val mirrorId="linked:${g.uid}:${log.uid}";if(GoalTracking.state(g)!="active"&&!result.containsKey(mirrorId))continue;val id="linked:${g.uid}:${log.uid}";val f=GoalTracking.fields(log).put("uid",id).put("goalUid",g.uid).put("sourceLogUid",log.uid);f.remove("stepUid");f.remove("stepTitle");result[id]=GoalRecord(id,"GOAL_LOG",f.toString())}
   else if(GoalTracking.unit(g)=="oturum"||GoalTracking.mode(g)=="steps"){
    val uid="session:${g.uid}:${p.uid}";val latest=source.firstOrNull{GoalTracking.live(it)}?:source.firstOrNull()?:continue
    if(reached&&GoalTracking.state(g)=="active"||result.containsKey(uid)){val f=GoalTracking.fields(latest).put("uid",uid).put("goalUid",g.uid).put("unit",GoalTracking.unit(g)).put("amount",1).put("reversed",!reached).put("sourceLogUid",latest.uid);f.remove("stepUid");f.remove("stepTitle");link.nullString("stepUid")?.let{id->f.put("stepUid",id);records.firstOrNull{it.uid==id}?.let{s->f.put("stepTitle",GoalTracking.fields(s).optString("title"))}};result[uid]=GoalRecord(uid,"GOAL_LOG",f.toString())}
   }
  }
 }
 return result.values.toList()
}
suspend fun GoalLedger.configureStep(db:AppDatabase,g:Goal,step:GoalRecord?,title:String,minutes:Int,blocker:String,dependencies:List<String>,criterion:Boolean)=db.withTransaction{
 check(db.goalDao().byId(g.id)==g&&GoalTracking.state(g)=="active");require(title.trim().length in 1..300)
 if(step!=null)check(db.goalRecordDao().byUid(step.uid)==step){"Adım değişti. Yeniden aç."}
 val id=step?.uid?:java.util.UUID.randomUUID().toString();val f=step?.let(GoalTracking::fields)?:JSONObject().put("uid",id).put("goalUid",g.uid).put("position",GoalTracking.steps(g,db.goalRecordDao().all()).size)
 f.put("title",title.trim()).put("minutes",minutes).put("blocker",blocker).put("dependsOn",JSONArray(dependencies)).put("criterion",criterion)
 val row=GoalRecord(id,"GOAL_STEP",f.toString());GoalGraph.validate(db.goalDao().all(),db.goalRecordDao().all().filter{it.uid!=id}+row);db.goalRecordDao().save(row)
}
suspend fun GoalLedger.unlink(db:AppDatabase,p:Plan,g:Goal)=db.withTransaction{
 check(db.planDao().byId(p.id)==p){"Plan değişti. Yeniden aç."}
 val goals=db.goalDao().all()
 fun detach(q:Plan):Plan{val m=JSONObject(q.extraData);val links=GoalGraph.links(q).filter{it.optString("goalUid")!=g.uid};m.put("goalLinks",JSONArray(links));if(q.goalId!=g.id)return q.copy(extraData=m.toString())
  m.remove("goalStepUid");m.remove("goalTitle");m.put("goalTracking",false);m.remove("goalPrimaryUid");m.remove("goalTarget");m.remove("goalUnit");m.remove("goalActivity")
  val first=links.firstOrNull();val next=goals.firstOrNull{it.uid==first?.optString("goalUid")}
  if(next!=null){m.put("goalPrimaryUid",next.uid).put("goalTracking",GoalTracking.mode(next)!="legacy").put("goalTarget",first!!.optDouble("target",1.0)).put("goalTitle",next.title).put("goalLinks",JSONArray(links.drop(1)));first.nullString("stepUid")?.let{m.put("goalStepUid",it)}}
  return q.copy(goalId=next?.id,extraData=m.toString())
 }
 val next=detach(p);db.planDao().update(next)
 // Retain all historical contributions; only future associations change.
 if(p.seriesId!=0L){val series=db.seriesDao().byId(p.seriesId)?:error("Rutin bulunamadı.");val template=PlanJson.decode(JSONObject(series.template));db.seriesDao().update(series.copy(template=PlanJson.encode(detach(template)).toString()));db.planDao().bySeries(p.seriesId).filter{it.id!=p.id&&it.date>=LocalDate.now().toString()&&!it.isCompleted}.forEach{q->db.planDao().update(detach(q))}}
}
