package com.nihad64.rotam.ui.ai

import android.util.AtomicFile
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class AiDraft(val input:String="",val pending:String="",val messages:List<ChatMessage> = emptyList())
/** Private device draft; never part of backup, sync, or automatic network requests. */
class AiDraftStore(private val directory:File) {
 val error=kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
 private val cache=ConcurrentHashMap<String,AiDraft>()
 private val written=mutableMapOf<String,AiDraft>()
 private val lock=Mutex()
 private val writer=CoroutineScope(SupervisorJob()+Dispatchers.IO)
 private fun key(owner:String?,routine:Boolean=false)=(owner?:"local-guest")+(if(routine)"|routine"else"")
 private fun file(owner:String?,routine:Boolean=false)=AtomicFile(File(directory,"ai-draft-"+MessageDigest.getInstance("SHA-256").digest(key(owner,routine).toByteArray()).joinToString(""){"%02x".format(it)}+".json"))
 suspend fun load(owner:String?,routine:Boolean=false):AiDraft=withContext(Dispatchers.IO){lock.withLock{
  cache[key(owner,routine)]?:run {
   val f=file(owner,routine)
   val draft=if(!f.baseFile.exists())AiDraft()else {
    require(f.baseFile.length()<=1024*1024){"AI taslağı çok büyük; kaynak dosya korundu."}
    val raw=String(f.readFully(),Charsets.UTF_8);com.nihad64.rotam.security.InputBounds.json(raw,1024*1024);val root=JSONObject(raw);require(root.getInt("version") in 1..2)
    AiDraft(root.getString("input"),root.getString("pending"),DraftConversationCodec.decode(root.optJSONArray("messages")?:org.json.JSONArray())).also{require(it.input.length<=5000&&it.pending.length<=5000)}
   }
   cache.putIfAbsent(key(owner,routine),draft)?:draft
  }
 }}
 fun update(owner:String?,draft:AiDraft,routine:Boolean=false) {
  require(draft.input.length<=5000&&draft.pending.length<=5000)
  cache[key(owner,routine)]=draft
  writer.launch{try{flush(owner,routine)}catch(e:CancellationException){throw e}catch(_:Exception){error.value="AI metni cihazda saklanamadı. Uygulamayı kapatmadan önce metnini kopyala ve boş alanı kontrol et."}}
 }
 suspend fun flush(owner:String?,routine:Boolean=false)=withContext(Dispatchers.IO){lock.withLock{
  val draft=cache[key(owner,routine)]?:return@withLock
  if(written[key(owner,routine)]==draft)return@withLock
  val bytes=JSONObject().put("version",2).put("input",draft.input).put("pending",draft.pending).put("messages",DraftConversationCodec.encode(draft.messages)).toString().toByteArray();require(bytes.size<=1024*1024){"Taslak sınırı aşıldı; eski taslak korundu."}
  val f=file(owner,routine);val stream=f.startWrite()
  try{stream.write(bytes);f.finishWrite(stream);written[key(owner,routine)]=draft;error.value=null}catch(e:Exception){f.failWrite(stream);throw e}
 }}
}
