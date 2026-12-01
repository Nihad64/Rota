package com.nihad64.rotam.data.repository

import androidx.room.withTransaction
import com.nihad64.rotam.data.db.AppDatabase
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.ReminderPolicy
import org.json.*
import java.time.LocalDate
import java.util.UUID

/** An editable, bounded proposal. Constructing or validating it never writes user data. */
class GoalDraft(val json:JSONObject,val uid:String=UUID.randomUUID().toString()){
 fun rows(key:String)=json.optJSONArray(key)?.let{a->(0 until a.length()).map{a.getJSONObject(it)}}.orEmpty()
 val goals get()=rows("goals");val steps get()=rows("steps");val routines get()=rows("routines")
 fun identity(kind:String,id:String)=UUID.nameUUIDFromBytes("rotam-goal-step/$uid/$kind/$id".toByteArray()).toString()
 fun validate(){
  com.nihad64.rotam.security.WireSchema.objectKeys(json,setOf("reply","question","goals","steps","routines"))
  listOf("goals","steps","routines").forEach{key->if(json.has(key))require(json.get(key) is JSONArray)}
  goals.forEach{g->listOf("current","dailyTarget").forEach{k->if(g.has(k))require(g.get(k) is Number)};com.nihad64.rotam.security.WireSchema.objectKeys(g,setOf("id","parentId","title","mode","target","unit","period","deadline","reason","current","dailyTarget","category"));if(g.optString("mode")!="steps")require(g.opt("target") is Int || g.opt("target") is Long);require(g.optString("period","weekly") in setOf("daily","weekly","monthly","yearly"))}
  steps.forEach{s->if(s.has("minutes"))require(s.get("minutes") is Int||s.get("minutes") is Long);if(s.has("criterion"))require(s.get("criterion") is Boolean)}
  require(goals.size in 1..12&&steps.size<=60&&routines.size<=8){"Taslak boyutu doğrulanamadı."}
  fun unique(rows:List<JSONObject>){require(rows.map{it.getString("id")}.distinct().size==rows.size);rows.forEach{require(it.getString("id").length in 1..100&&it.getString("title").trim().length in 1..300)}}
  unique(goals);unique(steps);unique(routines)
  require(goals.all{it.optString("mode")=="steps"||it.optInt("target",0)>0})
  val data=asData();GoalTracking.validate(data.first,data.second);GoalGraph.validate(data.first,data.second)
  require(goals.count{it.nullString("parentId")==null}==1){"Taslağın tek bir ana hedefi olmalı."}
  for(r in routines){require(r.getString("repeatType") in listOf("daily","weekdays","weekly","custom"));val ids=GoalGraph.strings(r,"goalIds");require(ids.isNotEmpty()&&ids.all{id->goals.any{it.getString("id")==id}});require(r.optDouble("target",1.0)>0);if(r.getString("repeatType")=="custom")require(r.optString("repeatDays").split(',').all{it.toIntOrNull() in 1..7})}
 }
 fun asData():Pair<List<Goal>,List<GoalRecord>>{
  val today=LocalDate.now()
  val gs=goals.map{o->val mode=o.optString("mode","steps");val d=JSONObject().put("mode",mode).put("state","active").put("unit",if(mode=="steps")"adım"else o.optString("unit","oturum")).put("reason",o.optString("reason")).put("deadline",o.nullString("deadline")?:"")
   if(mode=="amount"){val current=o.optDouble("current",0.0);val daily=o.optDouble("dailyTarget",0.0);require(current.isFinite()&&current>=0&&current<=1e12&&daily.isFinite()&&daily>=0&&daily<=1e9);d.put("startingAmount",current);if(daily>0)d.put("dailyTarget",daily).put("planTarget",daily).put("nextTitle","${GoalTracking.number(daily)} ${o.optString("unit")} · ${o.getString("title")}")}
   o.nullString("parentId")?.let{d.put("parentUid",identity("goal",it))};val end=when(o.optString("period","weekly")){"daily"->today;"monthly"->today.withDayOfMonth(today.lengthOfMonth());"yearly"->today.withDayOfYear(today.lengthOfYear());else->today.plusDays((7-today.dayOfWeek.value).toLong())}
   Goal(uid=identity("goal",o.getString("id")),title=o.getString("title").trim(),period=o.optString("period","weekly"),targetCount=if(mode=="steps")1 else o.getInt("target"),dueDate=end.toString(),category=com.nihad64.rotam.domain.usecase.PlanIntelligence.validCategory(o.optString("category"))?:com.nihad64.rotam.domain.usecase.PlanIntelligence.quickCategory(o.getString("title")),details=d.toString())}
  val ss=steps.mapIndexed{index,o->val id=identity("step",o.getString("id"));val f=JSONObject().put("uid",id).put("goalUid",identity("goal",o.getString("goalId"))).put("title",o.getString("title").trim()).put("position",index).put("minutes",o.optInt("minutes",0)).put("criterion",o.optBoolean("criterion")).put("dependsOn",JSONArray(GoalGraph.strings(o,"dependsOn").map{identity("step",it)}));GoalRecord(id,"GOAL_STEP",f.toString())}
  return gs to ss
 }
 suspend fun approve(db:AppDatabase,acceptedRoutines:Set<String>,scheduled:Map<String,String> = emptyMap(),existing:Goal?=null):String=db.withTransaction{
  validate();val data=asData();val proposedRoot=data.first.first{GoalGraph.parent(it)==null}
  if(existing!=null){val current=db.goalDao().byId(existing.id)?:error("Hedef bulunamadı.");if(GoalGraph.strings(GoalTracking.details(current),"appliedDrafts").contains(uid))return@withTransaction existing.uid;check(current==existing){"Hedef taslaktan sonra değişti. Yeniden değerlendir."}}
  val rootUid=existing?.uid?:proposedRoot.uid
  val goals=data.first.map{g->if(g.uid==proposedRoot.uid&&existing!=null){val d=GoalTracking.details(existing).put("appliedDrafts",JSONArray((GoalGraph.strings(GoalTracking.details(existing),"appliedDrafts")+uid).takeLast(100))).put("reason",GoalTracking.details(g).optString("reason")).put("deadline",GoalTracking.details(g).optString("deadline"));existing.copy(title=g.title,details=d.toString())}else if(GoalGraph.parent(g)==proposedRoot.uid)g.copy(details=GoalTracking.details(g).put("parentUid",rootUid).toString())else g}
  val steps=data.second.map{r->if(GoalTracking.fields(r).optString("goalUid")==proposedRoot.uid)r.copy(body=GoalTracking.fields(r).put("goalUid",rootUid).toString())else r}
  val root=goals.first{it.uid==rootUid};if(existing==null&&db.goalDao().byUid(root.uid)!=null)return@withTransaction root.uid
  val ids=goals.associate{g->g.uid to if(existing!=null&&g.id==existing.id){db.goalDao().update(g);g.id}else db.goalDao().insert(g)};steps.forEach{db.goalRecordDao().save(it)}
  for((id,day) in scheduled){require(LocalDate.parse(day) in LocalDate.now()..LocalDate.now().plusDays(14)){"Takvime yalnız önümüzdeki iki haftadan bir gün seç."};val step=steps.first{it.uid==identity("step",id)};val f=GoalTracking.fields(step);val g=goals.first{it.uid==f.getString("goalUid")};val meta=JSONObject().put("goalTracking",true).put("goalPrimaryUid",g.uid).put("goalTarget",1).put("goalTitle",g.title).put("goalStepUid",step.uid).put("reminderMode","auto");db.planDao().insert(Plan(uid=identity("plan",id),title=f.getString("title"),date=day,goalId=ids[g.uid],createdAt=0,extraData=meta.toString()))}
  for(r in routines.filter{it.getString("id") in acceptedRoutines}){
   val linked=GoalGraph.strings(r,"goalIds").map{id->goals.first{it.uid==(if(identity("goal",id)==proposedRoot.uid)rootUid else identity("goal",id))}};val first=linked.first();val m=JSONObject().put("goalTracking",true).put("goalPrimaryUid",first.uid).put("goalTitle",first.title).put("goalTarget",r.optDouble("target",1.0)).put("goalUnit",r.optString("unit","oturum")).put("goalActivity",GoalTracking.mode(first)=="steps").put("reminderMode","auto");m.put("goalLinks",JSONArray(linked.drop(1).map{g->JSONObject().put("goalUid",g.uid).put("target",r.optDouble("target",1.0))}))
   PlanRepository(db).create(ReminderPolicy.withMode(Plan(uid=identity("routine",r.getString("id")),title=r.getString("title"),date=LocalDate.now().toString(),goalId=ids[first.uid],repeatType=r.getString("repeatType"),repeatDays=r.optString("repeatDays"),extraData=m.toString(),createdAt=0),ReminderPolicy.Mode.AUTO))
  }
  for(g in goals){val daily=GoalTracking.details(g).optDouble("dailyTarget",0.0);val id=ids[g.uid]?:continue
   if(GoalTracking.mode(g)=="amount"&&daily>0&&db.seriesDao().all().none{PlanJson.decode(JSONObject(it.template)).goalId==id}){
    val m=JSONObject().put("goalTracking",true).put("goalPrimaryUid",g.uid).put("goalTarget",daily).put("goalTitle",g.title).put("goalUnit",GoalTracking.unit(g)).put("goalDaily",true).put("reminderMode","auto")
    PlanRepository(db).create(Plan(uid=java.util.UUID.nameUUIDFromBytes("rotam-goal-step/${g.uid}/daily-routine".toByteArray()).toString(),title="${GoalTracking.number(daily)} ${GoalTracking.unit(g)} · ${g.title}",date=LocalDate.now().toString(),repeatType="daily",goalId=id,createdAt=0,category=g.category,extraData=m.toString()))
   }
  };root.uid
 }
 companion object {
  fun parse(raw:String,uid:String=UUID.randomUUID().toString()):GoalDraft{require(raw.length<=100000);com.nihad64.rotam.security.InputBounds.json(raw,100000);val d=GoalDraft(JSONObject(raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```")),uid);if(d.goals.isNotEmpty())d.validate()else require(d.json.optString("question").isNotBlank());return d}
  val instruction="""Sen Rotam AI'sın. Kitap örneğinde 1040 toplam=target, 780 mevcut sayfa=current, her gün 20 sayfa=dailyTarget; current bir adım değildir. Bilinmeyen current/dailyTarget 0. amount ve dailyTarget varsa bağlı günlük rutin otomatik hazırlanır, ayrıca aynı işi ikinci rutin veya yapay adım olarak üretme. category uygun tek Türkçe kelime. Türkçe, kısa ve doğru yaz. Kullanıcının hedefine uygun, sade ve uygulanabilir bir taslak hazırla. Gereksiz alt hedef, adım veya rutin üretme. Kullanıcı yeterli bilgi verdiyse doğrudan taslak; yalnız kritik bir eksik varsa tek kısa question ve goals boş. Tarih zorunlu değildir, tarih/saat/başlangıç seviyesi/para veya müsaitlik uydurma. Mevcut takvimi değiştirme. Hiçbir şeyi kaydettiğini söyleme; kullanıcı önizlemeyi düzenleyip onaylayacak.
JSON sözleşmesi: {"reply":"en fazla iki kısa cümle","question":"yalnız gerekirse","goals":[{"id":"g1","parentId":null,"title":"sonuç","mode":"steps|amount|regular","target":1,"unit":"adım|sayfa|€|dakika|oturum veya uygun birim","period":"daily|weekly|monthly|yearly","deadline":"YYYY-MM-DD veya boş","reason":"kısa veya boş"}],"steps":[{"id":"s1","goalId":"g1","title":"yapılabilir adım","minutes":0,"criterion":false,"dependsOn":[]}],"routines":[{"id":"r1","goalIds":["g1"],"title":"eylem","repeatType":"daily|weekdays|weekly|custom","repeatDays":"1,3,5 veya boş","target":1,"unit":"oturum"}]}.
Tek ana hedef, isteğe bağlı alt hedefler; en çok 12 hedef,60 adım,8 rutin. parentId ve goalId yalnız aynı taslaktaki kimlikler. Döngü yok, bağımlı adımlar aynı veya başka alt hedefte olabilir. Sonuç/proje/öğrenme için steps: adım sayısı dil seviyesi veya proje yüzdesi değildir. Gerçek başarı kriterlerini criterion=true adımlarda tut. Kitap/para toplamı amount; dönemlik okuma/konuşma regular. Aynı hedefte yol haritası ve ölçüm birlikte olabilir. Rutin doğrudan amount, regular veya steps hedefine bağlanabilir. steps hedefinde rutin gerçekleşmesi yalnız somut çalışma geçmişidir, yol haritası adımını veya sonucu kendiliğinden bitirmez; para biriktirme rutinini işaretlemek para eklemez, gerçek € girilir. target pozitif tam sayı. Kullanıcının mevcut konumu (780. sayfa gibi) current alanıdır, bir adım değildir. Toplam kitap sayfası target, günlük okuma dailyTarget (bilinmiyorsa 0). amount hedefinde günlük miktar varsa rutin aynı hedefe bağlıdır; ayrıca ikinci rutin veya 780. sayfadan sonrasını oku gibi yapay adım üretme. category uygun tek Türkçe kelimedir. Dakika tahmini bilinmiyorsa 0. Tarihsiz yol haritası takvime aktarılmaz. En yakın birkaç adım yeterli; aylarca plan üretme. B2 gibi öğrenme hedefinde kanıtsız seviye/yüzde iddia etme."""
 }
}

fun GoalDraft.removeGoal(id:String){
 val removed=mutableSetOf(id);while(true){val children=goals.filter{it.nullString("parentId") in removed}.map{it.getString("id")}.toSet();if(removed.containsAll(children))break;removed.addAll(children)}
 val removedSteps=steps.filter{it.optString("goalId") in removed}.map{it.getString("id")}.toSet()
 json.put("goals",JSONArray(goals.filter{it.getString("id") !in removed}));val kept=steps.filter{it.getString("id") !in removedSteps};kept.forEach{it.put("dependsOn",JSONArray(GoalGraph.strings(it,"dependsOn").filter{dep->dep !in removedSteps}))};json.put("steps",JSONArray(kept));json.put("routines",JSONArray(routines.mapNotNull{r->val ids=GoalGraph.strings(r,"goalIds").filter{it !in removed};if(ids.isEmpty())null else r.put("goalIds",JSONArray(ids))}))
}
