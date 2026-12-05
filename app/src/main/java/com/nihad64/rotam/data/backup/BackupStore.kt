package com.nihad64.rotam.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.nihad64.rotam.data.db.AppDatabase
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.PlanTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.*
import java.io.File
import java.time.LocalDate

// Credentials and local notification delivery tokens never enter a portable backup.
data class BackupData(val plans:List<Plan>,val goals:List<Goal>,val series:List<PlanSeries>,val memories:List<UserMemory> = emptyList(),val goalRecords:List<GoalRecord> = emptyList()) {
    val visiblePlans get()=plans.count{!it.isDeleted}
}
object BackupCodec {
    fun memoryJson(m:UserMemory)=JSONObject().put("uid",m.uid).put("ownerUid",m.ownerUid).put("text",m.text).put("createdAt",m.createdAt).put("updatedAt",m.updatedAt).put("isDeleted",m.isDeleted).put("cloudApproved",m.cloudApproved)
    fun memoryFromJson(m:JSONObject)=UserMemory(m.getString("uid"),m.getString("ownerUid"),m.getString("text"),m.getLong("createdAt"),m.getLong("updatedAt"),m.getBoolean("isDeleted"),m.optBoolean("cloudApproved",false))
    fun encode(data:BackupData):String=JSONObject().put("format","rotam-backup").put("version",5)
        .put("plans",JSONArray(data.plans.map{PlanJson.encode(it)}))
        .put("goals",JSONArray(data.goals.map{g->JSONObject().put("id",g.id).put("uid",g.uid).put("title",g.title).put("period",g.period).put("targetCount",g.targetCount).put("currentCount",g.currentCount).put("category",g.category).put("dueDate",g.dueDate).put("isCompleted",g.isCompleted).put("details",JSONObject(g.details))}))
        .put("goalRecords",JSONArray(data.goalRecords.map{JSONObject().put("uid",it.uid).put("kind",it.kind).put("body",it.body)}))
        .put("memories",JSONArray(data.memories.map{memoryJson(it)}))
        .put("series",JSONArray(data.series.map{s->JSONObject().put("id",s.id).put("uid",s.uid).put("template",s.template).put("anchor",s.anchor).put("untilDate",s.untilDate)})).toString(2)

    fun decode(raw:String):BackupData {
        require(raw.toByteArray(Charsets.UTF_8).size<=20*1024*1024){"Yedek 20 MB sınırını aşıyor."}
        com.nihad64.rotam.security.InputBounds.json(raw)
        val obj=JSONObject(raw)
        require(obj.getString("format")=="rotam-backup" && obj.getInt("version") in 1..5){"Bu yedek biçimi desteklenmiyor."}
        fun array(key:String)=obj.getJSONArray(key).also{require(it.length()<=100000){"Yedek çok büyük."}}
        val pa=array("plans");val ga=array("goals");val sa=array("series")
        val ma=obj.optJSONArray("memories")?:JSONArray();require(ma.length()<=100000);val memories=(0 until ma.length()).map{memoryFromJson(ma.getJSONObject(it))}
        require(memories.map{it.uid}.distinct().size==memories.size)
        memories.forEach{require(it.uid.isNotBlank()&&it.uid.length<=512&&it.ownerUid.isNotBlank()&&it.ownerUid.length<=128);require((it.isDeleted&&it.text.isEmpty())||(!it.isDeleted&&it.text.isNotBlank()&&it.text.length<=500));require(it.createdAt>=0&&it.updatedAt>=0)}
        for(i in 0 until pa.length())com.nihad64.rotam.security.WireSchema.localPlan(pa.getJSONObject(i))
        var plans=(0 until pa.length()).map{PlanJson.decode(pa.getJSONObject(it))}
        val goals=(0 until ga.length()).map { i->val g=ga.getJSONObject(i);val wire=JSONObject(g.toString());wire.remove("id");if(!wire.has("uid"))wire.put("uid","legacy-backup");com.nihad64.rotam.security.WireSchema.record("GOAL",wire);Goal(g.getLong("id"),g.getString("title"),g.getString("period"),g.getInt("targetCount"),g.getInt("currentCount"),g.getString("category"),g.getString("dueDate"),g.getBoolean("isCompleted"),g.nullString("uid")?:RecordIdentity.legacyGoal(g.getLong("id"),g.getString("title"),g.getString("dueDate")),g.optJSONObject("details")?.toString()?:"{}") }
        val series=(0 until sa.length()).map { i->val s=sa.getJSONObject(i);PlanSeries(s.getLong("id"),s.getString("template"),s.getString("anchor"),s.nullString("untilDate"),s.nullString("uid")?:RecordIdentity.legacySeries(JSONObject(s.getString("template")).getString("uid"))) }
        if(obj.getInt("version")==1) plans=plans.map{p->
            val seriesUid=series.firstOrNull{it.id==p.seriesId}?.uid
            if(seriesUid!=null)p.copy(uid=RecordIdentity.occurrence(seriesUid,p.originalDate?:p.date))else p
        }
        require(goals.all{it.uid.isNotBlank()}&&series.all{it.uid.isNotBlank()})
        require(goals.map{it.uid}.distinct().size==goals.size&&series.map{it.uid}.distinct().size==series.size)
        require(plans.map{it.id}.distinct().size==plans.size && plans.map{it.uid}.distinct().size==plans.size){"Yedekte yinelenen kayıt var."}
        val keys=plans.mapNotNull{it.occurrenceKey};require(keys.distinct().size==keys.size){"Yedekte yinelenen tekrar var."}
        require(goals.map{it.id}.distinct().size==goals.size && series.map{it.id}.distinct().size==series.size)
        goals.forEach { require(it.id>0 && it.title.isNotBlank() && it.targetCount>0 && it.currentCount>=0);LocalDate.parse(it.dueDate) }
        series.forEach { s->require(s.id>0);val template=JSONObject(s.template);com.nihad64.rotam.security.WireSchema.localPlan(template);val p=PlanJson.decode(template);require(PlanTime.validate(p)==null);require(p.focusSeconds>=0);JSONObject(p.extraData);require(p.goalId==null || goals.any{it.id==p.goalId}){"Yedekte rutin şablonunun hedefi eksik."};require(LocalDate.parse(s.anchor)==LocalDate.parse(p.date));s.untilDate?.let{LocalDate.parse(it)} }
        plans.forEach { p->require(p.id>0 && p.uid.isNotBlank() && p.focusSeconds>=0);require(PlanTime.validate(p)==null){"Yedekte geçersiz bir plan var."};JSONObject(p.extraData)
            require(p.seriesId==0L || series.any{it.id==p.seriesId}){"Yedekte bir tekrar kuralı eksik."}
            require(p.goalId==null || goals.any{it.id==p.goalId}){"Yedekte bir hedef eksik."}
            if(p.seriesId!=0L){val original=p.originalDate ?: error("Tekrar tarihi eksik");LocalDate.parse(original);require(p.occurrenceKey=="${p.seriesId}:$original")}
        }
        val gr=obj.optJSONArray("goalRecords")?:JSONArray()
        require(gr.length()<=100000)
        val records=(0 until gr.length()).map{val r=gr.getJSONObject(it);GoalRecord(r.getString("uid"),r.getString("kind"),r.getString("body"))}
        records.forEach{com.nihad64.rotam.security.WireSchema.record(it.kind,JSONObject(it.body))}
        com.nihad64.rotam.data.repository.GoalTracking.validate(goals,records)
        com.nihad64.rotam.data.repository.GoalGraph.validate(goals,records)
        com.nihad64.rotam.data.repository.GoalGraph.validatePlans(goals,records,plans+series.map{PlanJson.decode(JSONObject(it.template))})
        return BackupData(plans,goals,series,memories,records)
    }
}
class BackupStore(private val context:Context,private val db:AppDatabase) {
    suspend fun export():String=db.withTransaction{BackupCodec.encode(BackupData(db.planDao().all(),db.goalDao().all(),db.seriesDao().all(),db.memoryDao().all(),db.goalRecordDao().all()))}
    suspend fun checkpoint():File=withContext(Dispatchers.IO) {
        val raw=export();val file=File(context.noBackupFilesDir,"before-restore-${System.currentTimeMillis()}.json")
        file.writeText(raw);check(file.length()>0);file
    }
    suspend fun restore(data:BackupData) {
        com.nihad64.rotam.security.DatasetAccess.require(context)
        val verified=BackupCodec.decode(BackupCodec.encode(data))
        val owner=com.google.firebase.FirebaseApp.getApps(context).firstOrNull{it.name==com.google.firebase.FirebaseApp.DEFAULT_APP_NAME}?.let{com.google.firebase.auth.FirebaseAuth.getInstance(it).currentUser?.uid}
        require(verified.memories.all{it.ownerUid==owner}){"Yedekteki özel hafıza bu hesaba ait değil."}
        checkpoint()
        db.withTransaction {
            db.planDao().clear();db.seriesDao().clear();db.goalDao().clear();db.memoryDao().clear();db.goalRecordDao().clear()
            verified.goals.forEach{db.goalDao().insert(it)}
            verified.goalRecords.forEach{db.goalRecordDao().save(it)}
            verified.series.forEach{db.seriesDao().insert(it)}
            check(db.planDao().insertAll(verified.plans).all{it>0}){"Kayıt eklenemedi; işlem geri alındı."}
            verified.memories.forEach{db.memoryDao().save(it)}
        }
    }
    suspend fun recovery():String=withContext(Dispatchers.IO){
        val file=context.noBackupFilesDir.listFiles()?.filter{it.name.startsWith("before-restore-") && it.extension=="json"}?.maxByOrNull{it.lastModified()} ?: error("Henüz geri dönüş yedeği yok.")
        file.readText()
    }
}
