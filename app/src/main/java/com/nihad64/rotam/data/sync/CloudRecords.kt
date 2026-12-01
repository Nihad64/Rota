package com.nihad64.rotam.data.sync

import com.nihad64.rotam.data.backup.BackupData
import com.nihad64.rotam.data.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/** Local autoincrement ids never cross the device boundary. */
enum class RecordKind { PLAN, GOAL, SERIES, MEMORY, PREFERENCE, GOAL_STEP, GOAL_LOG }
data class RecordKey(val kind:RecordKind,val uid:String)
data class CloudRecord(val key:RecordKey,val body:String) {
 init {com.nihad64.rotam.security.InputBounds.json(body,256*1024);require(key.uid.isNotBlank()&&key.uid.length<=512);require(body.toByteArray().size<=256*1024)}
 val documentId:String get()=MessageDigest.getInstance("SHA-256").digest("${key.kind}:${key.uid}".toByteArray()).joinToString(""){"%02x".format(it)}
}
object CloudRecords {
 fun encode(data:BackupData):Map<RecordKey,CloudRecord> {
  val goals=data.goals.associateBy{it.id};val series=data.series.associateBy{it.id}
  fun portable(p:Plan):JSONObject=PlanJson.encode(p).apply{
   remove("id");remove("seriesId");remove("goalId");remove("occurrenceKey")
   if(p.seriesId!=0L)put("seriesUid",series[p.seriesId]?.uid?:error("Rutin bağlantısı eksik"))
   p.goalId?.let{put("goalUid",goals[it]?.uid?:error("Hedef bağlantısı eksik"))}
  }
  val all=mutableListOf<CloudRecord>()
  fun add(kind:RecordKind,uid:String,json:JSONObject){all+=CloudRecord(RecordKey(kind,uid),canonical(json))}
  data.goals.forEach{g->add(RecordKind.GOAL,g.uid,JSONObject().put("uid",g.uid).put("title",g.title).put("period",g.period).put("targetCount",g.targetCount).put("currentCount",g.currentCount).put("category",g.category).put("dueDate",g.dueDate).put("isCompleted",g.isCompleted).apply{if(JSONObject(g.details).length()>0)put("details",JSONObject(g.details))})}
  data.goalRecords.forEach{r->add(RecordKind.valueOf(r.kind),r.uid,JSONObject(r.body))}
  data.series.forEach{s->add(RecordKind.SERIES,s.uid,JSONObject().put("uid",s.uid).put("anchor",s.anchor).put("untilDate",s.untilDate).put("template",portable(PlanJson.decode(JSONObject(s.template))))) }
  data.plans.forEach{p->add(RecordKind.PLAN,p.uid,portable(p))}
  data.memories.filter{it.cloudApproved}.forEach{m->add(RecordKind.MEMORY,m.uid,com.nihad64.rotam.data.backup.BackupCodec.memoryJson(m).apply{remove("cloudApproved")})}
  require(all.map{it.key}.distinct().size==all.size){"Yinelenen bulut kimliği"}
  return all.associateBy{it.key}
 }
 fun decode(records:Map<RecordKey,CloudRecord>,existing:BackupData=BackupData(emptyList(),emptyList(),emptyList())):BackupData {
  require(records.keys.none{it.kind==RecordKind.PREFERENCE}){"Tercihler plan kaydına karıştırılamaz."}
  records.forEach{(key,value)->require(key==value.key&&JSONObject(value.body).getString("uid")==key.uid){"Bulut kayıt kimliği uyuşmuyor"}}
  records.values.forEach{com.nihad64.rotam.security.WireSchema.record(it.key.kind.name,JSONObject(it.body))}
  fun objects(kind:RecordKind)=records.values.filter{it.key.kind==kind}.sortedBy{it.key.uid}.map{JSONObject(it.body)}
  fun ids(existing:Map<String,Long>,uids:List<String>):Map<String,Long>{
   var next=(existing.values.maxOrNull()?:0L)+1
   return uids.associateWith{existing[it]?:next++}
  }
  val goalJson=objects(RecordKind.GOAL);val seriesJson=objects(RecordKind.SERIES);val planJson=objects(RecordKind.PLAN)
  val goalIds=ids(existing.goals.associate{it.uid to it.id},goalJson.map{it.getString("uid")})
  val seriesIds=ids(existing.series.associate{it.uid to it.id},seriesJson.map{it.getString("uid")})
  val planIds=ids(existing.plans.associate{it.uid to it.id},planJson.map{it.getString("uid")})
  fun local(json:JSONObject,id:Long):Plan {
   val copy=JSONObject(json.toString()).put("id",id)
   val sid=json.nullString("seriesUid")?.let{seriesIds[it]?:error("Bulut rutin kaydı henüz eksik")}?:0L
   copy.put("seriesId",sid)
   json.nullString("goalUid")?.let{copy.put("goalId",goalIds[it]?:error("Bulut hedef kaydı henüz eksik"))}
   if(sid!=0L)copy.put("occurrenceKey","$sid:${json.nullString("originalDate")?:json.getString("date")}")
   return PlanJson.decode(copy)
  }
  val goals=goalJson.map{g->Goal(goalIds.getValue(g.getString("uid")),g.getString("title"),g.getString("period"),g.getInt("targetCount"),g.getInt("currentCount"),g.getString("category"),g.getString("dueDate"),g.getBoolean("isCompleted"),g.getString("uid"),g.optJSONObject("details")?.toString()?:"{}")}
  val series=seriesJson.map{s->PlanSeries(seriesIds.getValue(s.getString("uid")),PlanJson.encode(local(s.getJSONObject("template"),0)).toString(),s.getString("anchor"),s.nullString("untilDate"),s.getString("uid"))}
  val plans=planJson.map{local(it,planIds.getValue(it.getString("uid")))}
  // Use the same validation contract as portable backups before touching Room.
  val memories=objects(RecordKind.MEMORY).map{com.nihad64.rotam.data.backup.BackupCodec.memoryFromJson(it.put("cloudApproved",true))}
  val goalRecords=records.values.filter{it.key.kind==RecordKind.GOAL_STEP||it.key.kind==RecordKind.GOAL_LOG}.map{GoalRecord(it.key.uid,it.key.kind.name,it.body)}
  val data=BackupData(plans,goals,series,memories,goalRecords)
  return com.nihad64.rotam.data.backup.BackupCodec.decode(com.nihad64.rotam.data.backup.BackupCodec.encode(data))
 }
 internal fun canonical(value:Any?):String=when(value){
  null,JSONObject.NULL->"null"
  is JSONObject->value.keys().asSequence().toList().sorted().joinToString(",","{","}"){JSONObject.quote(it)+":"+canonical(value.get(it))}
  is JSONArray->(0 until value.length()).joinToString(",","[","]"){canonical(value.get(it))}
  is String->JSONObject.quote(value)
  else->value.toString()
 }
}

data class SyncConflict(val key:RecordKey,val base:CloudRecord?,val local:CloudRecord?,val remote:CloudRecord?)
data class MergeResult(val records:Map<RecordKey,CloudRecord>,val conflicts:List<SyncConflict>){val canCommit:Boolean get()=conflicts.isEmpty()}
object SyncMerge {
 private fun ledgerProjection(l:CloudRecord?,r:CloudRecord?):CloudRecord? {
  if(l==null||r==null)return null
  val a=JSONObject(l.body);val b=JSONObject(r.body)
  if(l.key.kind==RecordKind.GOAL_LOG&&a.has("sourceLogUid")&&b.has("sourceLogUid")&&a.optString("sourceLogUid")==b.optString("sourceLogUid")&&a.optString("goalUid")==b.optString("goalUid")&&a.optString("planUid")==b.optString("planUid"))return if(l.body<r.body)l else r
  if(l.key.kind==RecordKind.GOAL_LOG&&!a.has("sourceLogUid")&&!b.has("sourceLogUid")){a.remove("createdAt");b.remove("createdAt");if(CloudRecords.canonical(a)==CloudRecords.canonical(b))return if(l.body<r.body)l else r}
  if(l.key.kind!=RecordKind.PLAN)return null
  run{val x=JSONObject(l.body);val y=JSONObject(r.body);x.remove("createdAt");y.remove("createdAt");if(CloudRecords.canonical(x)==CloudRecords.canonical(y))return if(l.body<r.body)l else r}
  // Two devices can record the same answer at different instants. Preserve both
  // audit events, but do not ask which identical result should win. Amounts,
  // schedules, focus and all other fields must still match exactly.
  run{
   val x=JSONObject(l.body);val y=JSONObject(r.body)
   val xm=JSONObject(x.optString("extraData","{}"));val ym=JSONObject(y.optString("extraData","{}"))
   val lh=xm.optJSONArray("outcomeHistory");val rh=ym.optJSONArray("outcomeHistory")
   fun semantic(h:JSONArray):List<String>?=runCatching{(0 until h.length()).map{val e=JSONObject(h.getJSONObject(it).toString());require(e.optString("at").isNotBlank());e.remove("at");CloudRecords.canonical(e)}}.getOrNull()
   if(lh!=null&&rh!=null&&lh.length()>0&&semantic(lh)!=null&&semantic(lh)==semantic(rh)){
    xm.remove("outcomeHistory");ym.remove("outcomeHistory");x.put("extraData",CloudRecords.canonical(xm));y.put("extraData",CloudRecords.canonical(ym));x.remove("createdAt");y.remove("createdAt")
    if(CloudRecords.canonical(x)==CloudRecords.canonical(y)){
     val result=JSONObject((if(l.body<r.body)l else r).body)
     val history=((0 until lh.length()).map{lh.getJSONObject(it)}+(0 until rh.length()).map{rh.getJSONObject(it)}).distinctBy{CloudRecords.canonical(it)}.sortedWith(compareBy({it.optString("at")},{CloudRecords.canonical(it)}))
     val metadata=JSONObject(result.optString("extraData","{}"));metadata.put("outcomeHistory",JSONArray(history));result.put("extraData",CloudRecords.canonical(metadata))
     return CloudRecord(l.key,CloudRecords.canonical(result))
    }
   }
  }
  fun stripped(f:JSONObject):String?{val m=JSONObject(f.optString("extraData","{}"));if(!m.optBoolean("goalTracking"))return null;listOf("outcome","completedAmount","targetAmount","outcomeHistory").forEach{m.remove(it)};f.put("extraData",CloudRecords.canonical(m));listOf("isCompleted","isSkipped","createdAt").forEach{f.remove(it)};return CloudRecords.canonical(f)}
  val x=stripped(a)?:return null;return if(x==stripped(b))l else null
 }
 /** Merge independent fields, including metadata encoded as JSON strings. An actual
  * disagreement on the same value remains reviewable; no device wins by clock. */
 private fun fields(base:CloudRecord?,local:CloudRecord?,remote:CloudRecord?):CloudRecord? {
  if(base==null||local==null||remote==null)return null
  fun mergeValue(b:Any?,l:Any?,r:Any?,key:String):Any? {
   fun canon(v:Any?)=CloudRecords.canonical(v)
   if(canon(l)==canon(r))return l
   if(canon(l)==canon(b))return r
   if(canon(r)==canon(b))return l
   if(key in listOf("extraData","details")&&b is String&&l is String&&r is String){
    val value=mergeValue(JSONObject(b),JSONObject(l),JSONObject(r),"")?:throw IllegalStateException()
    return CloudRecords.canonical(value)
   }
   if(b is JSONObject&&l is JSONObject&&r is JSONObject){
    val out=JSONObject()
    for(k in (b.keys().asSequence().toList()+l.keys().asSequence().toList()+r.keys().asSequence().toList()).distinct()){
     val value=mergeValue(b.opt(k),l.opt(k),r.opt(k),k)
     if(value!=null)out.put(k,value)
    }
    return out
   }
   throw IllegalStateException("Concurrent value")
  }
  return runCatching{
   val b=JSONObject(base.body);val l=JSONObject(local.body);val r=JSONObject(remote.body)
   // Outcome flags are a single decision. Never combine completed and skipped.
   if(local.key.kind==RecordKind.PLAN){
    fun state(v:JSONObject)=listOf(v.optBoolean("isCompleted"),v.optBoolean("isSkipped"))
    if(state(l)!=state(r)&&state(l)!=state(b)&&state(r)!=state(b))return null
   }
   CloudRecord(local.key,CloudRecords.canonical(mergeValue(b,l,r,"")))
  }.getOrNull()
 }
 /** Three-way merge. Concurrent edits/deletion are surfaced, never silently overwritten. */
 fun merge(base:Map<RecordKey,CloudRecord>,local:Map<RecordKey,CloudRecord>,remote:Map<RecordKey,CloudRecord>):MergeResult {
  val out=mutableMapOf<RecordKey,CloudRecord>();val conflicts=mutableListOf<SyncConflict>()
  for(key in base.keys+local.keys+remote.keys){
   val b=base[key];val l=local[key];val r=remote[key]
   val projected=ledgerProjection(l,r)
   val chosen=when{l==r->l;l==b->r;r==b->l;projected!=null->projected;fields(b,l,r)!=null->fields(b,l,r);else->{conflicts+=SyncConflict(key,b,l,r);l}}
   chosen?.let{out[key]=it}
  }
  return MergeResult(out,conflicts)
 }
}
