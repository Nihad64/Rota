package com.nihad64.rotam.ui.ai
import androidx.lifecycle.*
import com.nihad64.rotam.AppContainer
import com.nihad64.rotam.data.model.EditScope
import com.nihad64.rotam.domain.search.PlanSearch
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.*
import java.time.LocalDate

data class ChatMessage(val id:Long,val isUser:Boolean,val text:String,val suggestions:List<PlanSuggestion> = emptyList(),val added:Set<Int> = emptySet(),val isError:Boolean=false,val memories:List<MemorySuggestion> = emptyList(),val remembered:Set<Int> = emptySet())
data class AiState(val messages:List<ChatMessage> = emptyList(),val loading:Boolean=false,val applying:Boolean=false,val input:String="",val applyError:String?=null,val restored:Boolean=false,val restoring:Boolean=true)
class AiViewModel(private val c:AppContainer):ViewModel(){
 private val drafts=AiDraftStore(c.app.noBackupFilesDir)
 private var owner=c.account.account.value?.uid
 private var conversationRoutine=false
 private var pendingInput=""
 private var request:Job?=null
 private var restoring:Job?=null
 private var generation=0L
 private var draftWritable=false
 private fun persist(){if(draftWritable)drafts.update(owner,AiDraft(state.value.input,pendingInput,state.value.messages),conversationRoutine)}
 private fun loadDraft(){val who=owner;val turn=generation;val channel=conversationRoutine;restoring=viewModelScope.launch{
  try{val draft=drafts.load(who,channel);if(owner==who&&turn==generation){draftWritable=true;pendingInput="";_state.value=AiState(messages=draft.messages,input=draft.input.ifBlank{draft.pending},restored=draft.input.isNotBlank()||draft.pending.isNotBlank(),restoring=false);id=(draft.messages.maxOfOrNull{it.id}?:0)+1}}
  catch(e:CancellationException){throw e}catch(_:Exception){if(owner==who)_state.value=AiState(restoring=false,applyError="Önceki AI taslağı okunamadı. Dosya korundu; yeni bir taslağı kaydetmeden önce yeniden açmayı deneyebilirsin.")}
 }}
 private val _state=MutableStateFlow(AiState());val state=_state.asStateFlow();private var id=1L
 val settings=c.settings.settings.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),com.nihad64.rotam.data.prefs.Settings())
 val memories=combine(c.memory.observeAll(),c.account.account){all,account->all.filter{!it.isDeleted&&it.ownerUid==account?.uid}}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
 val draftError=drafts.error
 val syncStatus=c.sync.status
 val memoryError=MutableStateFlow<String?>(null)
 val memoryBusy=MutableStateFlow(false)
 private fun needsStudyDetails(text:String):Boolean {
  val normalized=com.nihad64.rotam.domain.search.PlanSearch.normalize(text).trim().trimEnd('.', '?', '!')
  return Regex("""(?:(?:bu hafta(?: icin)?|haftalik) )?(?:bir )?(?:ders|calisma) (?:plani|programi)(?: (?:yapalim|yap|hazirlayalim|hairlayalim|hazirla|olustur|istiyorum))?""").matches(normalized)
 }
 val starters=MutableStateFlow<List<String>>(emptyList())
 private var exampleSeed=System.currentTimeMillis()
 private fun refreshExamples(){viewModelScope.launch{starters.value=com.nihad64.rotam.domain.usecase.PlanIntelligence.examples(c.db.planDao().all(),exampleSeed++,routineMode.value)}}
 private var editingPlanId:Long?=null
 val editingTitle=MutableStateFlow("")
 val editingSelection=MutableStateFlow(false)
 val routineMode=MutableStateFlow(false)
 init {
  viewModelScope.launch{state.debounce(160).collect{persist()}}
  loadDraft()
  viewModelScope.launch{routineMode.collect{refreshExamples()}}
  viewModelScope.launch{c.account.account.map{it?.uid}.distinctUntilChanged().collect{uid->if(uid!=owner){
   persist();generation++;request?.cancel();restoring?.cancel();owner=uid;draftWritable=false;pendingInput="";editingPlanId=null;planningDate=null;editingSelection.value=false;memoryError.value=null;_state.value=AiState();loadDraft()
  }}}
 }
 fun prepareEntry(routine:Boolean){conversationRoutine=routine;routineMode.value=routine;beginNewConversation()}
 suspend fun awaitQuickEntry():Boolean{restoring?.join();return !state.value.restoring && draftWritable}
 fun prepareQuickEntry(){prepareEntry(false)}
 fun beginNewConversation(){
  generation++
  refreshExamples()
  request?.cancel()
  restoring?.cancel()
  setEditingPlan(null)
  setPlanningDate(null)
  pendingInput=""
  draftWritable=true
  _state.value=AiState(restoring=false)
  persist()
 }
 fun setEditingPlan(id:Long?){editingPlanId=id;editingSelection.value=id!=null;editingTitle.value="";if(id!=null)viewModelScope.launch{val title=c.planRepo.byId(id)?.title.orEmpty();if(editingPlanId==id)editingTitle.value=title}}
 private var planningDate:LocalDate?=null
 fun setPlanningDate(date:LocalDate?){planningDate=date}
 fun setInput(v:String){if(state.value.restoring)restoring?.cancel();draftWritable=true;if(!state.value.loading)pendingInput="";_state.update{it.copy(input=v.take(5000),restored=false,restoring=false)};persist()}
 fun send(text:String=state.value.input){
  if(state.value.messages.lastOrNull()?.isError==true&&state.value.messages.lastOrNull{it.isUser}?.text==text.trim()){retry();return}
  sendInternal(text,false)
 }
 private fun sendInternal(text:String,keepInput:Boolean){if(text.isBlank()||text.length>5000||state.value.loading||state.value.restoring)return
  if(c.account.account.value?.uid!=owner)return
  val who=owner;val turn=generation;pendingInput=text.trim()
  _state.update{it.copy(messages=it.messages+ChatMessage(id++,true,text.trim()),input=if(keepInput)it.input else "",loading=true,applyError=null,restored=false)}
  persist()
  if(who!=null && !routineMode.value && editingPlanId==null && state.value.messages.size==1 &&
     needsStudyDetails(text)) {
   pendingInput=""
   _state.update{it.copy(loading=false,messages=it.messages+ChatMessage(id++,false,studyQuestion))}
   persist()
   return
  }
  request=viewModelScope.launch{try{try{drafts.flush(who,conversationRoutine)}catch(e:Exception){throw GeminiException("Metin cihazda taslak olarak saklanamadı. Boş alanı kontrol et; metnin ekranda korunuyor.",e)};check(c.account.account.value?.uid==who);val cfg=c.settings.current()
   val date=if(cfg.aiContextVersion>=2)PlanSearch.period(text)else null
   val ctx=if(editingPlanId!=null)listOfNotNull(c.planRepo.byId(editingPlanId!!)?.takeUnless{it.isDeleted})else if(cfg.sharePlans)c.planRepo.range(date?.from?:LocalDate.now().minusDays(1),date?.to?:LocalDate.now().plusDays(14)).take(150)else emptyList()
   val history=state.value.messages.filter{!it.isError}.map{m->m.isUser to (m.text+if(!m.isUser&&m.suggestions.isNotEmpty())"\nKaydedilmemiş taslaklar: "+m.suggestions.filterIndexed{i,_->i !in m.added}.joinToString("\n"){DraftFollowup.context(it)}else "")}.toMutableList()
   if(routineMode.value&&history.isNotEmpty()){val last=history.last();history[history.lastIndex]=last.first to (last.second+"\nBu isteği rutin olarak oluşturmak istiyorum. Tekrar günleri eksikse sor, varsayma.")}
   if(editingPlanId!=null){
    if(ctx.isEmpty())throw GeminiException("Bu plan artık bulunamıyor.")
    val last=history.last()
    history[history.lastIndex]=last.first to (last.second+"\nYalnız seçili planı güncelle. Döndüreceğin planId: "+ctx.single().id)
   }
   val weeklyDraft=if(!routineMode.value && editingPlanId==null && history.dropLast(1).lastOrNull()==(false to studyQuestion))
    StudyWeek.draft(text,planningDate?:LocalDate.now()) else null
   val local=if(editingPlanId==null&&PlanSearch.localQuestion(text))PlanSearch.search(text,c.planRepo.observeAll().first()).answer else null
   val relative=if(!routineMode.value && editingPlanId==null && planningDate==null && history.size==1)IntervalDraft.parse(text,java.time.LocalDateTime.now())else null
   val pending=state.value.messages.dropLast(1).asReversed().firstNotNullOfOrNull{m->m.suggestions.filterIndexed{i,_->i !in m.added}.singleOrNull()}
   val revised=if(pending!=null)DraftFollowup.revise(text,pending,LocalDate.now())else null
   val adjustment=if(!routineMode.value&&editingPlanId==null)com.nihad64.rotam.domain.usecase.PlanIntelligence.goalAdjustment(text,c.db.goalDao().all(),c.db.planDao().all())else null
   val adjusted=adjustment?.let{v->AiReply(v.message,if(v.before!=null&&v.proposed!=null)listOf(PlanSuggestion(v.proposed,v.before))else emptyList())}
   val r=DraftFollowup.normalizeReply(adjusted ?: revised?.let{AiReply(draftAnnouncement,listOf(it))} ?: relative ?: weeklyDraft ?: if(local!=null)AiReply(local,emptyList())else c.gemini.ask(history,ctx,planningDate,who),text,LocalDate.now());if(owner!=who||turn!=generation)return@launch
   if(editingPlanId!=null && r.suggestions.any{it.before?.id!=editingPlanId})throw GeminiException("Seçili plan için geçerli bir değişiklik alınamadı. Tekrar dene.")
   if(routineMode.value && r.suggestions.any{it.plan.repeatType=="none"}) throw GeminiException("Rutinin hangi günlerde tekrarlanacağını belirtir misin?")
   pendingInput="";_state.update{st->val prior=if(revised!=null)st.messages.map{m->if(m.isUser)m else m.copy(suggestions=m.suggestions.filterIndexed{i,_->i in m.added},added=emptySet())}else st.messages;st.copy(messages=prior+ChatMessage(id++,false,r.text,r.suggestions,memories=r.memories))}
  }catch(e:Exception){if(e is CancellationException && !isActive)throw e;if(owner!=who||turn!=generation)return@launch;_state.update{it.copy(input=if(it.input.isBlank())text else it.input,messages=it.messages+ChatMessage(id++,false,if(e is GeminiException)e.message.orEmpty()else"Bağlantı kurulamadı. İnternetini kontrol edip yeniden dene.",isError=true))}}finally{if(owner==who&&turn==generation){_state.update{it.copy(loading=false)};persist()}}}
 }
 fun cancelRequest(){
  if(!state.value.loading)return
  val original=pendingInput
  generation++;request?.cancel();pendingInput=""
  _state.update{it.copy(loading=false,input=it.input.ifBlank{original},messages=it.messages.dropLast(1))};persist()
 }
 fun retry(){if(state.value.loading||state.value.messages.lastOrNull()?.isError!=true)return
  val last=state.value.messages.lastOrNull{it.isUser}?:return
  _state.update{it.copy(messages=it.messages.takeWhile{m->m.id<last.id})};sendInternal(last.text,state.value.input.isNotBlank()&&state.value.input!=last.text)}
 fun reviseSuggestion(mid:Long,index:Int,plan:com.nihad64.rotam.data.model.Plan):String? {
  val m=state.value.messages.firstOrNull{it.id==mid}?:return "Öneri artık mevcut değil."
  val old=m.suggestions.getOrNull(index)?:return "Öneri bulunamadı."
  if(index in m.added||state.value.applying)return "Bu öneri zaten kaydedildi. Plan detayından düzenleyebilirsin."
  if(plan.isCompleted&&(plan.date>java.time.LocalDate.now().toString()||plan.repeatType!="none"))return "Tamamlanmış iş geleceğe veya rutine dönüştürülemez."
  val issue=com.nihad64.rotam.domain.usecase.PlanTime.validate(plan);if(issue!=null)return issue
  check(plan.uid==old.plan.uid&&plan.id==old.plan.id)
  _state.update{st->st.copy(messages=st.messages.map{msg->if(msg.id!=mid)msg else msg.copy(suggestions=msg.suggestions.mapIndexed{i,v->if(i==index)v.copy(plan=plan)else v})})}
  return null
 }
 fun discardSuggestion(messageId:Long,index:Int){
  if(state.value.applying)return
  _state.update{st->st.copy(messages=st.messages.map{m->if(m.id!=messageId||index in m.added||index !in m.suggestions.indices)m else m.copy(suggestions=m.suggestions.filterIndexed{i,_->i!=index},added=m.added.filter{it!=index}.map{if(it>index)it-1 else it}.toSet())})}
 }
 fun addSuggestion(messageId:Long,index:Int)=apply(messageId,setOf(index))
 fun addAll(messageId:Long){val m=state.value.messages.firstOrNull{it.id==messageId}?:return;apply(messageId,m.suggestions.indices.toSet())}
 private fun apply(mid:Long,indices:Set<Int>){if(state.value.applying||c.account.account.value?.uid!=owner)return;val who=owner;val turn=generation;_state.update{it.copy(applying=true,applyError=null)}
  viewModelScope.launch{try{for(index in indices){check(c.account.account.value?.uid==who&&generation==turn){"Hesap değişti. Yeni hesabında yeniden öneri iste."};val m=state.value.messages.firstOrNull{it.id==mid}?:break;if(index in m.added)continue;val s=m.suggestions.getOrNull(index)?:continue
   if(s.before!=null){if(c.planRepo.byId(s.before.id)!=s.before)throw GeminiException("Bu plan öneriden sonra değişmiş. Güncel haliyle yeni bir öneri iste.");c.focus.pauseIf(s.before.id);c.planRepo.edit(s.before,s.plan,EditScope.THIS)}else {require(!s.plan.isCompleted||(s.plan.date<=java.time.LocalDate.now().toString()&&s.plan.repeatType=="none"));c.planRepo.create(s.plan)}
   _state.update{st->st.copy(messages=st.messages.map{if(it.id==mid)it.copy(added=it.added+index)else it})}
  };c.scheduler.rescheduleAll()
  }catch(e:Exception){_state.update{it.copy(applyError=e.message?:"Öneri kaydedilemedi. Kaydedilenler işaretli; kalanları yeniden deneyebilirsin.")}}finally{_state.update{it.copy(applying=false)}}}
 }
 fun canCloudMemory()=c.sync.canApproveMemoryForCurrentAccount()
 fun syncActive()=c.sync.enabledForCurrentAccount()
 fun remember(mid:Long,index:Int,text:String,cloud:Boolean){
  if(memoryBusy.value)return
  val message=state.value.messages.firstOrNull{it.id==mid}?:return
  val suggestion=message.memories.getOrNull(index)?:return
  if(index in message.remembered)return
  memoryBusy.value=true;memoryError.value=null
  viewModelScope.launch{try{
   val uid=c.account.account.value?.uid?:error("Önce Google hesabınla giriş yap.")
   check(uid==owner){"Hesap değişti. Yeni hesabında yeniden öneri iste."}
   check(!cloud||canCloudMemory()){"Eşitleme başka bir hesaba bağlı."}
   c.memory.save(uid,text,cloud,suggestion.before?.uid,suggestion.before)
   _state.update{st->st.copy(messages=st.messages.map{if(it.id==mid)it.copy(remembered=it.remembered+index)else it})}
  }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){memoryError.value=e.message?:"Hafıza kaydedilemedi. Yeniden dene."}finally{memoryBusy.value=false}}
 }
 fun clear(){if(!state.value.loading&&!state.value.applying){draftWritable=true;pendingInput="";_state.value=AiState(restoring=false);persist()}}
}
