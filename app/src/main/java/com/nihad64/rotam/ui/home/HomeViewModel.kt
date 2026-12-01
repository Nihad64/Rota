package com.nihad64.rotam.ui.home
import androidx.lifecycle.*
import com.nihad64.rotam.AppContainer
import com.nihad64.rotam.data.model.UserMemory
import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.domain.usecase.PlanTime
import com.nihad64.rotam.domain.usecase.PlanIntelligence
import com.nihad64.rotam.domain.usecase.PlanOutcome
import com.nihad64.rotam.domain.usecase.PlanReviewPolicy
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.*
data class HomeState(val userName:String="",val today:LocalDate=LocalDate.now(),val now:LocalDateTime=LocalDateTime.now(),val todayPlans:List<Plan> = emptyList(),val missed:List<Plan> = emptyList(),val activeId:Long?=null,val hasAnyPlans:Boolean=false,val tomorrowPlans:List<Plan> = emptyList(),val recommendation:String?=null,val recommendedOrder:List<Long> = emptyList(),val recommendationFailed:Boolean=false){
 val total get()=todayPlans.size;val done get()=todayPlans.count{it.isCompleted};val remaining get()=todayPlans.count{!it.isCompleted&&!it.isSkipped}
 val progress get()=if(total==0)0f else done.toFloat()/total
 val hero:Plan? get(){val p=todayPlans.filter{!it.isCompleted&&!it.isSkipped&&(it.id==activeId||(!PlanReviewPolicy.awaiting(it,now)&&missed.none{m->m.uid==it.uid}))};return p.firstOrNull{it.id==activeId}?:p.firstOrNull{PlanTime.start(it)?.let{t->t<=now}==true&&(PlanTime.end(it)==null||PlanTime.end(it)!!>now)}?:p.filter{(PlanTime.start(it)?:PlanTime.end(it))?.let{t->t>=now}==true}.filter{(PlanTime.start(it)?:PlanTime.end(it)!!)<=now.plusMinutes(15)}.minByOrNull{PlanTime.start(it)?:PlanTime.end(it)!!}?:PlanIntelligence.ordered(p,recommendedOrder).firstOrNull{it.startTime==null&&it.endTime==null&&!missed.any{m->m.uid==it.uid}}?:p.filter{(PlanTime.start(it)?:PlanTime.end(it))?.let{t->t>=now}==true}.minByOrNull{PlanTime.start(it)?:PlanTime.end(it)!!}}
 fun label(p:Plan)=when{p.id==activeId->"ODAKTASIN";PlanTime.overdue(p,now)->"SON TESLİM GEÇTİ";p.startTime==null&&p.endTime!=null->"SON TESLİM";PlanTime.start(p)?.let{it<=now}==true->"ŞİMDİ";p.startTime!=null->"SIRADAKİ";else->"BUGÜN İÇİN"}
}
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val c:AppContainer):ViewModel(){
 private val refreshClock=MutableSharedFlow<Unit>(extraBufferCapacity=1)
 fun refresh(){refreshClock.tryEmit(Unit)}
 private val clock=merge(refreshClock.map{LocalDateTime.now()},flow{while(true){emit(LocalDateTime.now());delay(30000)}})
 private val today=clock.map{it.toLocalDate()}.distinctUntilChanged()
 private val base=combine(c.settings.settings,today.flatMapLatest{c.planRepo.observeRange(it,it.plusDays(1))},c.planRepo.observeVisibleAll(),clock,c.focus.active){s,p,all,now,active->HomeState(s.userName,now.toLocalDate(),now,p.filter{it.date==now.toLocalDate().toString()||it.endDate?.let{d->d>=now.toLocalDate().toString()&&it.date<now.toLocalDate().toString()}==true},all.filter{it.id!=active&&PlanReviewPolicy.awaiting(it,now)},active,all.isNotEmpty(),p.filter{it.date==now.toLocalDate().plusDays(1).toString()&&!it.isCompleted&&!it.isSkipped})}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),HomeState())
 private data class AdviceInput(val home:HomeState,val share:Boolean,val owner:String?,val attempt:Int,val memories:List<UserMemory>)
 private data class AdviceCacheKey(val owner:String,val plans:List<Plan>,val period:LocalDateTime,val memories:List<UserMemory>)
 private var adviceCache:Pair<AdviceCacheKey,Pair<String,List<Long>>>?=null
 private val adviceAttempt=MutableStateFlow(0)
 fun retryRecommendation(){adviceAttempt.value++}
 private val recommendation=combine(base,c.settings.settings,c.account.account,adviceAttempt,c.memory.observeAll()){s,cfg,a,attempt,memory->AdviceInput(s,cfg.sharePlans,a?.uid,attempt,if(cfg.useMemory)memory.filter{!it.isDeleted&&it.ownerUid==a?.uid}else emptyList())}
  .distinctUntilChangedBy{(s,share,uid,attempt,memory)->listOf(uid,share,attempt,memory,s.todayPlans.map{listOf(it.id,it.title,it.date,it.startTime,it.endTime,it.extraData,it.isCompleted,it.isSkipped)},s.now.hour,s.now.minute/30)}
  .transformLatest{(s,share,uid,_,memory)->
   emit(null as Pair<String,List<Long>>?)
   if(!share||uid==null)return@transformLatest
   val plans=s.todayPlans.filter{!it.isCompleted&&!it.isSkipped}.take(150)
   val eligible=plans.filter{it.startTime==null&&it.endTime==null}.map{it.id}.toSet()
   if(eligible.isEmpty())return@transformLatest
   val cacheKey=AdviceCacheKey(uid,plans,s.now.withMinute(s.now.minute/30*30).withSecond(0).withNano(0),memory)
   adviceCache?.takeIf{it.first==cacheKey}?.let{emit(it.second);return@transformLatest}
   delay(650)
   try{
    val r=c.gemini.ask(listOf(true to "Gün akışı önerisi istiyorum. Yalnız saatsiz işlerimin sırasını order alanında öner. Saatli işler sabit. reply içinde hangi işle neden başlayabileceğimi ve ne zaman ara vermeyi düşünebileceğimi kısaca anlat. Süre bilinmiyorsa kesin saat veya süre verme, boşluk yeterli de deme. plans ve remember boş olsun."),plans,s.today,uid)
    require(r.suggestions.isEmpty()&&r.memories.isEmpty()&&r.order.isNotEmpty()&&r.order.all{it in eligible}&&r.text.length<=1200)
    if(c.account.account.value?.uid==uid&&c.settings.current().sharePlans){val value=PlanIntelligence.briefAdvice(plans,r.order) to r.order;adviceCache=cacheKey to value;emit(value)}
   }catch(cancel:CancellationException){throw cancel}catch(_:Exception){emit("" to emptyList())}
  }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),null)
 val state=combine(base,recommendation){s,r->s.copy(recommendation=r?.first?.takeIf{it.isNotBlank()},recommendedOrder=r?.second.orEmpty(),recommendationFailed=r?.first=="")}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),HomeState())
 fun notificationPlan(id:Long)=c.planRepo.observeVisibleAll().map{plans->plans.firstOrNull{it.id==id && !it.isDeleted && !it.isCompleted && !it.isSkipped}}.distinctUntilChanged()
 fun toggle(p:Plan)=viewModelScope.launch{c.completePlan(p)}
 val outcomeError=MutableStateFlow<String?>(null)
 val reporting=MutableStateFlow(false)
 fun delete(p:Plan){
  if(reporting.value)return
  reporting.value=true
  outcomeError.value=null
  viewModelScope.launch {
   try {
    check(c.planRepo.byId(p.id)==p){"Plan değişti. Güncel kartı kontrol et."}
    c.deletePlan(p)
    c.offerUndo("Plan silindi",p)
   } catch(e:Exception){outcomeError.value=e.message?:"Plan silinemedi."}
   finally{reporting.value=false}
  }
 }
 fun report(p:Plan,status:PlanOutcome.Status,amount:Double?=null,target:Double?=null){if(reporting.value)return;reporting.value=true;outcomeError.value=null
  viewModelScope.launch{try{
   val current=c.planRepo.byId(p.id)?:error("Plan bulunamadı.")
   check(current==p){"Plan değişti. Güncel kartı kontrol et."}
   c.focus.pauseIf(p.id)
   val updated=PlanOutcome.record(c.planRepo.byId(p.id)?:current,status,amount,target)
   c.planRepo.update(updated);c.scheduler.cancel(p.id)
  }catch(e:Exception){outcomeError.value=e.message?:"Durum kaydedilemedi."}finally{reporting.value=false}}
 }
 fun postpone(p:Plan,date:LocalDate,time:String?=null){if(reporting.value)return;reporting.value=true;outcomeError.value=null
  viewModelScope.launch{try{val current=c.planRepo.byId(p.id)?:error("Plan bulunamadı.");check(current==p){"Plan değişti. Güncel kartı kontrol et."}
   c.focus.pauseIf(p.id)
   val moved=com.nihad64.rotam.domain.usecase.ReschedulePlan.propose(c.planRepo.byId(p.id)?:current,date,time)
   c.planRepo.update(moved);c.scheduler.schedule(moved)
  }catch(e:Exception){outcomeError.value=e.message?:"Erteleme kaydedilemedi."}finally{reporting.value=false}}
 }
 fun moveMissed()=viewModelScope.launch{state.value.missed.forEach{c.movePlanToTomorrow(it)}}
}
