package com.nihad64.rotam.security
import org.json.JSONObject
/** Validate wire types before permissive JSONObject opt* decoders can coerce or discard them. */
object WireSchema {
 private val planStrings=setOf("uid","title","category","date","startTime","endTime","endDate","repeatType","repeatDays","repeatUntil","extraData","originalDate","reminderTime","goalUid","seriesUid")
 private val planBools=setOf("isCompleted","isSkipped","isDeleted","monthLastDay","reminderEnabled","remindAtEnd")
 private val planInts=setOf("repeatEvery","createdAt","focusSeconds","reminderMinutes")
 fun objectKeys(o:JSONObject,allowed:Set<String>){require(o.keys().asSequence().all{it in allowed}){"Kayıtta tanınmayan alan var; veri korunuyor."}}
 private fun strings(o:JSONObject,keys:Set<String>){for(k in keys)if(o.has(k)&&!o.isNull(k))require(o.get(k) is String){"$k metin olmalı."}}
 private fun booleans(o:JSONObject,keys:Set<String>){for(k in keys)if(o.has(k))require(o.get(k) is Boolean){"$k doğru/yanlış olmalı."}}
 private fun integers(o:JSONObject,keys:Set<String>){for(k in keys)if(o.has(k)){val n=o.get(k);require(n is Int||n is Long){"$k tam sayı olmalı."}}}
 fun localPlan(o:JSONObject){
  integers(o,setOf("id","seriesId"));if(o.has("goalId")&&!o.isNull("goalId"))integers(o,setOf("goalId"));strings(o,setOf("occurrenceKey"))
  val portable=JSONObject(o.toString());listOf("id","seriesId","goalId","occurrenceKey").forEach{portable.remove(it)}
  if(!portable.has("uid"))portable.put("uid","legacy-backup")
  plan(portable)
 }
 fun plan(o:JSONObject){objectKeys(o,planStrings+planBools+planInts);strings(o,planStrings);booleans(o,planBools);integers(o,planInts);o.getString("uid");o.getString("title");o.getString("date");if(o.has("extraData"))JSONObject(o.getString("extraData"))}
 fun record(kind:String,o:JSONObject){when(kind){
  "PLAN"->plan(o)
  "GOAL"->{objectKeys(o,setOf("uid","title","period","targetCount","currentCount","category","dueDate","isCompleted","details"));strings(o,setOf("uid","title","period","category","dueDate"));booleans(o,setOf("isCompleted"));integers(o,setOf("targetCount","currentCount"));require(o.getString("period") in setOf("daily","weekly","monthly","yearly"));if(o.has("details"))o.getJSONObject("details")}
  "SERIES"->{objectKeys(o,setOf("uid","anchor","untilDate","template"));strings(o,setOf("uid","anchor","untilDate"));plan(o.getJSONObject("template"))}
  "MEMORY"->{objectKeys(o,setOf("uid","ownerUid","text","createdAt","updatedAt","isDeleted"));strings(o,setOf("uid","ownerUid","text"));integers(o,setOf("createdAt","updatedAt"));booleans(o,setOf("isDeleted"))}
  "GOAL_STEP"->{objectKeys(o,setOf("uid","goalUid","title","position","minutes","blocker","criterion","dependsOn","deleted"));strings(o,setOf("uid","goalUid","title","blocker"));integers(o,setOf("position","minutes"));booleans(o,setOf("criterion","deleted"));if(o.has("dependsOn")){val a=o.getJSONArray("dependsOn");require(a.length()<=100);for(i in 0 until a.length())require(a.get(i) is String)}}
  "GOAL_LOG"->{objectKeys(o,setOf("uid","goalUid","stepUid","planUid","amount","unit","date","createdAt","reversed","deleted","planTitle","stepTitle","sourceLogUid"));strings(o,setOf("uid","goalUid","stepUid","planUid","unit","date","planTitle","stepTitle","sourceLogUid"));integers(o,setOf("createdAt"));booleans(o,setOf("reversed","deleted"));require(o.get("amount") is Number && o.getDouble("amount").isFinite())}
 }}
}
