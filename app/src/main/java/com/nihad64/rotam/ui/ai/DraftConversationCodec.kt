package com.nihad64.rotam.ui.ai
import com.nihad64.rotam.data.model.PlanJson
import com.nihad64.rotam.data.backup.BackupCodec
import com.nihad64.rotam.domain.usecase.PlanTime
import org.json.*
/** Private, device-only previews retain their original proposal IDs across restarts. */
object DraftConversationCodec {
 fun encode(messages:List<ChatMessage>):JSONArray {
  return JSONArray(messages.takeLast(60).map{m->
   val plans=JSONArray(m.suggestions.map{s->
    JSONObject().put("plan",PlanJson.encode(s.plan)).apply{s.before?.let{put("before",PlanJson.encode(it))}}
   })
   val memories=JSONArray(m.memories.map{s->
    JSONObject().put("text",s.text).apply{s.before?.let{put("before",BackupCodec.memoryJson(it))}}
   })
   JSONObject().put("id",m.id).put("user",m.isUser).put("text",m.text).put("error",m.isError)
    .put("plans",plans).put("added",JSONArray(m.added.toList()))
    .put("memories",memories).put("remembered",JSONArray(m.remembered.toList()))
  })
 }
 fun decode(rows:JSONArray):List<ChatMessage>{
  require(rows.length()<=60)
  val messages=(0 until rows.length()).map{i->val m=rows.getJSONObject(i);val text=m.getString("text");require(text.length<=16000)
   val plans=m.getJSONArray("plans");require(plans.length()<=20)
   val suggestions=(0 until plans.length()).map{n->val s=plans.getJSONObject(n);val p=PlanJson.decode(s.getJSONObject("plan"));require(PlanTime.validate(p)==null);PlanSuggestion(p,s.optJSONObject("before")?.let(PlanJson::decode))}
   val memories=m.optJSONArray("memories")?:JSONArray();require(memories.length()<=5)
   val saved=(m.optJSONArray("added")?:JSONArray()).let{a->(0 until a.length()).map{a.getInt(it)}.toSet()};require(saved.all{it in suggestions.indices})
   val memory=(0 until memories.length()).map{n->val r=memories.getJSONObject(n);val t=r.getString("text");require(t.length in 1..500);MemorySuggestion(t,r.optJSONObject("before")?.let(BackupCodec::memoryFromJson))}
   val remembered=(m.optJSONArray("remembered")?:JSONArray()).let{a->(0 until a.length()).map{a.getInt(it)}.toSet()};require(remembered.all{it in memory.indices})
   ChatMessage(m.getLong("id"),m.getBoolean("user"),text,suggestions,saved,m.optBoolean("error"),memory,remembered)
  };require(messages.map{it.id}.distinct().size==messages.size);return messages
 }
}
