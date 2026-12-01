package com.nihad64.rotam.ui.ai
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.PlanIntelligence
import java.time.*
import java.time.temporal.TemporalAdjusters
import org.json.JSONObject
/** Clear edits to a pending draft don't need another network round trip. */
internal object DraftFollowup {
 fun deadline(text:String,today:LocalDate):LocalDate?{
  val n=PlanIntelligence.normalize(text)
  val names=listOf("pazartesi","sali","carsamba","persembe","cuma","cumartesi","pazar")
  val i=names.indexOfFirst{day->Regex("\\b${day}(?:ya|ye|a|e)? kadar\\b").containsMatchIn(n)||Regex("son (?:gun|tarih) $day\\b").containsMatchIn(n)}
  return if(i>=0)today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(i+1)))else null
 }
 fun revise(text:String,previous:PlanSuggestion,today:LocalDate):PlanSuggestion?{
  if(previous.before!=null)return null
  val due=deadline(text,today)?:return null
  val n=PlanIntelligence.normalize(text);var p=previous.plan
  val meta=JSONObject(p.extraData).put("deadlineDate",due.toString())
  p=p.copy(extraData=meta.toString())
  if("her gun" in n||"hergun" in n)p=p.copy(date=today.toString(),repeatType="daily",repeatUntil=due.toString())
  else if(p.date==due.toString()&&p.startTime==null&&p.endTime==null)p=p.copy(date=today.toString())
  return previous.copy(plan=p)
 }
 fun normalizeReply(reply:AiReply,text:String,today:LocalDate):AiReply {
  if(deadline(text,today)==null)return reply
  return reply.copy(suggestions=reply.suggestions.map{revise(text,it,today)?:it})
 }
 fun context(s:PlanSuggestion):String{
  val source=PlanJson.encode(s.plan);val plan=JSONObject()
  listOf("title","category","date","startTime","endTime","endDate","repeatType","repeatDays","repeatEvery","repeatUntil").forEach{key->if(source.has(key))plan.put(key,source.get(key))}
  val m=JSONObject(s.plan.extraData);listOf("note","subtasks","deadlineDate","routineTimes").forEach{key->if(m.has(key))plan.put(key,m.get(key))}
  return JSONObject().put("draft",true).put("saved",false).put("plan",plan).toString()
 }
}
