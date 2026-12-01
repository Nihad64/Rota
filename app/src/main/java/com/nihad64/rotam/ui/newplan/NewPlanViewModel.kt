package com.nihad64.rotam.ui.newplan
import androidx.lifecycle.*
import com.nihad64.rotam.AppContainer
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.ReminderPolicy
import com.nihad64.rotam.domain.usecase.PlanTime
import com.nihad64.rotam.domain.usecase.PlanOutcome
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import org.json.*
import java.time.LocalDate
import java.util.UUID

data class FormState(val plan:Plan=Plan(title="",date=LocalDate.now().toString()),val step:Int=0,val editing:Boolean=false,val busy:Boolean=false,val loading:Boolean=true,val error:String?=null,val restored:Boolean=false,val scope:EditScope=EditScope.THIS,val conflicts:List<String> = emptyList())
class NewPlanViewModel(private val c:AppContainer,date:LocalDate?=null,private val editId:Long?=null,copyId:Long?=null,val routine:Boolean=false,goalId:Long?=null):ViewModel(){
 private val draftOwner=java.security.MessageDigest.getInstance("SHA-256").digest((c.account.account.value?.uid?:"local-guest").toByteArray()).joinToString(""){"%02x".format(it)}
 private val draftKey=(if(routine)"routine" else "new") + (goalId?.let{"-goal-$it"} ?: "")+"-"+draftOwner
 private val prefs=c.app.getSharedPreferences("rotam_drafts",0)
 private val _state=MutableStateFlow(FormState());val state=_state.asStateFlow()
 private var original:Plan?=null
 val events=Channel<String>(Channel.BUFFERED)
 val goals=c.goalRepo.observeAll().map{it.filter{g->com.nihad64.rotam.data.repository.GoalTracking.state(g)=="active"}}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
 val templates=MutableStateFlow(loadTemplates())
 init{viewModelScope.launch{
  try{val old=editId?.let{c.planRepo.byId(it)};original=old
   if(editId!=null&&old==null){_state.value=FormState(loading=false,error="Plan bulunamadı.");return@launch}
   val copy=copyId?.let{c.planRepo.byId(it)}
   val draft:JSONObject?=null // A new entry is always a new plan; templates remain explicit.

   val plan=old?:copy?.let{PlanOutcome.fresh(it)}?.copy(id=0,uid=UUID.randomUUID().toString(),seriesId=0,occurrenceKey=null,originalDate=null,isCompleted=false,isSkipped=false,isDeleted=false,focusSeconds=0)?:draft?.getJSONObject("plan")?.let{PlanJson.decode(it)}?:ReminderPolicy.withMode(Plan(title="",goalId=goalId,repeatType=if(routine)"daily" else "none",date=(date?:LocalDate.now()).toString(),reminderMinutes=c.settings.current().reminderMinutes),ReminderPolicy.Mode.AUTO)
   _state.value=FormState(plan=plan,step=draft?.optInt("step",0)?.coerceIn(0,4)?:0,editing=old!=null,loading=false,restored=draft!=null)
  }catch(_:Exception){_state.update{it.copy(loading=false,error="Plan yüklenemedi. Geri dönüp yeniden dene.")}}
 }}
 private var categoryManual=false
 private var categoryRevision=0L
 private var categoryJob:kotlinx.coroutines.Job?=null
 fun change(f:(Plan)->Plan){
  if(state.value.busy)return
  val before=state.value.plan;var next=f(before)
  if(next.title==before.title&&next.category!=before.category){categoryManual=true;categoryRevision++;categoryJob?.cancel()}
  if(next.title!=before.title&&!categoryManual)next=next.copy(category=com.nihad64.rotam.domain.usecase.PlanIntelligence.quickCategory(next.title))
  _state.update{it.copy(plan=next,error=null)};persist()
  if(next.title!=before.title&&!categoryManual){categoryJob?.cancel();val title=next.title;val revision=categoryRevision;categoryJob=viewModelScope.launch{
   kotlinx.coroutines.delay(250)
   val cfg=c.settings.current();val owner=c.account.account.value?.uid
   if(!cfg.sharePlans||owner==null||title.trim().length<3)return@launch
   try{val label=c.gemini.classify(title,owner)
    if(!categoryManual&&categoryRevision==revision&&state.value.plan.title==title&&c.account.account.value?.uid==owner&&c.settings.current().sharePlans){_state.update{it.copy(plan=it.plan.copy(category=label))};persist()}
   }catch(cancel:kotlinx.coroutines.CancellationException){throw cancel}catch(_:Exception){}
  }}
 }
 fun extra(key:String,value:String)=change{p->val o=JSONObject(p.extraData);o.put(key,value);p.copy(extraData=o.toString())}
 fun scope(s:EditScope){_state.update{it.copy(scope=s)}}
 fun step(n:Int){_state.update{it.copy(step=n.coerceIn(0,4),error=null)};persist()}
 fun next(){if(state.value.step==0&&state.value.plan.title.isBlank()){_state.update{it.copy(error="Planına bir ad ver.")};return};step(state.value.step+1)}
 fun persist(){if(!state.value.editing&&!state.value.loading)prefs.edit().putString(draftKey,JSONObject().put("plan",PlanJson.encode(state.value.plan)).put("step",state.value.step).toString()).apply()}
 fun discard(){prefs.edit().remove(draftKey).apply()}
 fun dismissConflicts(){_state.update{it.copy(conflicts=emptyList())}}
 fun save(allowConflict:Boolean=false){val st=state.value;if(st.busy||st.loading)return;val error=if(st.plan.category!=original?.category&&com.nihad64.rotam.domain.usecase.PlanIntelligence.validCategory(st.plan.category)==null)"Kategori tek bir Türkçe kelime olmalı."else PlanTime.validate(st.plan);if(error!=null){_state.update{it.copy(error=error)};return}
  _state.update{it.copy(busy=true,error=null,conflicts=emptyList())};viewModelScope.launch{try{
  if(!allowConflict) {
   val day=LocalDate.parse(st.plan.date)
   val conflicts=c.planRepo.range(day,LocalDate.parse(st.plan.endDate?:st.plan.date)).filter{PlanTime.overlaps(st.plan,it)}
   if(conflicts.isNotEmpty()){_state.update{it.copy(conflicts=conflicts.map{p->"${p.title} · ${PlanTime.label(p)}"})};return@launch}
  }
  val old=original;val prepared=withGoal(st.plan.copy(title=st.plan.title.trim()));if(old==null)c.createPlan(prepared)else{c.focus.pauseIf(old.id);c.planRepo.edit(old,prepared,st.scope);c.scheduler.rescheduleAll()};discard();events.send("saved")}catch(e:Exception){_state.update{it.copy(error=e.message?:"Kaydedilemedi. Bilgilerin korunuyor.")}}finally{_state.update{it.copy(busy=false)}}}}
 private suspend fun withGoal(p:Plan):Plan{
  val m=JSONObject(p.extraData)
  if(original?.goalId!=p.goalId&&original!=null)check(com.nihad64.rotam.data.repository.GoalTracking.amount(p.uid,c.db.goalRecordDao().all())==0.0){"Bu planın ilerleme geçmişi var. Önce kayıtlarını geri al."}
  val g=p.goalId?.let{c.db.goalDao().byId(it)}
  if(g==null){m.remove("goalTracking");m.remove("goalTarget");m.remove("goalStepUid");m.remove("goalTitle");return p.copy(extraData=m.toString())}
  val gt=com.nihad64.rotam.data.repository.GoalTracking
  if(gt.mode(g)=="legacy")return p
  check(gt.state(g)=="active"){"Önce hedefe devam et."}
  if(p.repeatType!="none")check(gt.mode(g)=="regular"){"Rutinler düzenli hedeflere bağlanabilir."}
  m.put("goalTracking",true).put("goalPrimaryUid",g.uid).put("goalTitle",g.title)
  if(gt.mode(g)=="steps"){val next=gt.next(g,c.db.goalRecordDao().all())?:error("Hedefe önce açık bir adım ekle.");m.put("goalStepUid",next.uid).put("goalTarget",1.0)}
  else{m.remove("goalStepUid");val n=if(gt.unit(g)=="oturum")1.0 else m.optDouble("goalTarget",Double.NaN);check(n.isFinite()&&n>0){"Bu plan için ${gt.unit(g)} miktarını Hedef bağlantısı bölümünde gir."};m.put("goalTarget",n)}
  return p.copy(extraData=m.toString())
 }
 fun action(name:String){val p=original?:return;if(state.value.busy)return;_state.update{it.copy(busy=true)};viewModelScope.launch{try{when(name){"done"->c.completePlan(p);"skip"->c.skipPlan(p);"tomorrow"->c.movePlanToTomorrow(p);"delete"->c.deletePlan(p)};if(name=="delete")c.offerUndo("Plan silindi",p);events.send("saved")}catch(_:Exception){_state.update{it.copy(error="İşlem tamamlanamadı.")}}finally{_state.update{it.copy(busy=false)}}}}
 fun dirty()=if(original!=null)state.value.plan!=original else state.value.plan.title.isNotBlank()
 private fun loadTemplates():List<Plan> = runCatching{val a=JSONArray(prefs.getString("templates-"+draftOwner,"[]"));(0 until a.length()).map{PlanJson.decode(a.getJSONObject(it))}}.getOrDefault(emptyList())
 fun saveTemplate(){val p=state.value.plan;if(p.title.isBlank())return;val list=(loadTemplates().filter{it.title!=p.title}+p).takeLast(20);prefs.edit().putString("templates-"+draftOwner,JSONArray(list.map{PlanJson.encode(it)}).toString()).apply();templates.value=list;_state.update{it.copy(error="Şablon kaydedildi.")}}
 fun useTemplate(t:Plan){change{PlanOutcome.fresh(PlanTime.moved(t,LocalDate.parse(it.date))).copy(id=0,uid=UUID.randomUUID().toString(),seriesId=0,occurrenceKey=null,originalDate=null,isCompleted=false,isSkipped=false,isDeleted=false,focusSeconds=0)};step(1)}
}
