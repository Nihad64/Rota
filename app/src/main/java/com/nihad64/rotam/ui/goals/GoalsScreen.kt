package com.nihad64.rotam.ui.goals
import androidx.compose.ui.draw.alpha

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihad64.rotam.AppContainer
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.data.repository.GoalTracking as GT
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.newplan.RotamField
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

data class GoalWorkspace(val goals:List<Goal> = emptyList(),val records:List<GoalRecord> = emptyList(),val plans:List<Plan> = emptyList())
class GoalsViewModel(val c:AppContainer):ViewModel(){
 val workspace=combine(c.goalRepo.observeAll(),c.goalLedger.observe(),c.planRepo.observeAll()){g,r,p->GoalWorkspace(g,r,p)}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),GoalWorkspace())
 val goals=workspace.map{w->w.goals.filter{GT.state(it)!="deleted"}.map{g->val n=GT.progress(g,w.records,w.plans);g.copy(currentCount=n.toInt(),isCompleted=GT.target(g,w.records)>0&&n>=GT.target(g,w.records))}}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
 val busy=MutableStateFlow(false);val error=MutableStateFlow<String?>(null)
 fun run(after:()->Unit={},action:suspend ()->Unit){if(busy.value)return;busy.value=true;error.value=null;viewModelScope.launch{try{action();c.scheduler.rescheduleAll();after()}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error.value=e.message?:"İşlem tamamlanamadı. Kayıtların korundu."}finally{busy.value=false}}}
 fun state(g:Goal,state:String)=run{c.goalLedger.saveGoal(g.copy(details=GT.details(g).put("state",state).toString()),g)}
 /** Removes the goal from every list and stops the daily routine it created. Plans and history stay. */
 fun delete(g:Goal,after:()->Unit)=run(after){
  c.goalLedger.saveGoal(g.copy(details=GT.details(g).put("state","deleted").toString()),g)
  c.db.seriesDao().all().filter{com.nihad64.rotam.data.model.PlanJson.decode(JSONObject(it.template)).goalId==g.id}.forEach{c.planRepo.deleteRoutine(it.id)}
 }
}

@Composable fun GoalsScreen(vm:GoalsViewModel,onBack:()->Unit,onLink:(Long,Boolean)->Unit,onPlan:(Long)->Unit={},initialGoal:String?=null){
 val w by vm.workspace.collectAsStateWithLifecycle();val busy by vm.busy.collectAsStateWithLifecycle();val error by vm.error.collectAsStateWithLifecycle()
 var creation by rememberSaveable{mutableStateOf(false)};var showArchive by rememberSaveable{mutableStateOf(false)}
 var selected by rememberSaveable{mutableStateOf<String?>(initialGoal)};var editing by remember{mutableStateOf<Goal?>(null)};var editor by rememberSaveable{mutableStateOf(false)}
 val list=androidx.compose.foundation.lazy.rememberLazyListState()
 val goal=w.goals.firstOrNull{it.uid==selected&&GT.state(it)!="deleted"}
 Column(Modifier.fillMaxSize().imePadding()){
  androidx.activity.compose.BackHandler(goal!=null){selected=null}
  if(goal!=null)Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){IconButton(onClick={selected=null}){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Hedeflere dön")};Text("Hedefler",style=MaterialTheme.typography.titleMedium,color=SubtleText)}
  else Column(Modifier.fillMaxWidth().padding(start=24.dp,end=24.dp,top=20.dp,bottom=4.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
   Text("Hedefler",style=MaterialTheme.typography.headlineLarge)
   PrimaryButton("Yeni hedef oluştur",{editing=null;creation=true},Modifier.fillMaxWidth(),icon=Icons.Outlined.Add)
  }
  error?.let{Text(it,color=Danger,modifier=Modifier.padding(horizontal=24.dp))}
  if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
  if(goal==null){
   LazyColumn(state=list,contentPadding=PaddingValues(24.dp,16.dp,24.dp,100.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
    if(w.goals.none{GT.state(it)!="deleted"})item{EmptyState("Ulaşmak istediğin ne var?","Bir başlıkla başla. İlk adımı sonra da ekleyebilirsin.",null,{})}
    val roots=w.goals.filter{GT.state(it)!="deleted"&&com.nihad64.rotam.data.repository.GoalGraph.parent(it)==null}
    items(roots.filter{GT.state(it)!="archived"},key={it.uid}){g->GoalRow(g,w){selected=g.uid}}
    val archived=roots.filter{GT.state(it)=="archived"}
    if(archived.isNotEmpty())item(key="archive-toggle"){TextButton(onClick={showArchive=!showArchive}){Text(if(showArchive)"Arşivi gizle" else "Arşiv · ${archived.size}",color=SubtleText)}}
    if(showArchive)items(archived,key={it.uid}){g->GoalRow(g,w,Modifier.alpha(.72f)){selected=g.uid}}
   }
  }else GoalDetail(vm,goal,w,{editing=goal;editor=true},onLink,onPlan,{selected=it})
 }
 if(creation)GoalCreationSheet(vm,{creation=false},{creation=false;editing=null;editor=true},{id->selected=id;creation=false})
 if(editor)GoalEditor(vm,editing,{editor=false},{id->selected=id;editor=false})
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun GoalDetail(vm:GoalsViewModel,g:Goal,w:GoalWorkspace,onEdit:()->Unit,onLink:(Long,Boolean)->Unit,onPlan:(Long)->Unit,onGoal:(String)->Unit){
 val busy by vm.busy.collectAsStateWithLifecycle()
 var stepDialog by remember(g.uid){mutableStateOf(false)};var stepEdit by remember{mutableStateOf<GoalRecord?>(null)};var stepTitle by remember{mutableStateOf("")}
 var recordRequestId by remember(g.uid){mutableStateOf(java.util.UUID.randomUUID().toString())}
 var recordDialog by remember{mutableStateOf(false)};var recordEdit by remember{mutableStateOf<GoalRecord?>(null)};var amount by remember{mutableStateOf("")};var recordDay by remember{mutableStateOf(LocalDate.now().toString())}
 var options by remember{mutableStateOf(false)}
 val sfx=rememberSfx();var scheduling by remember{mutableStateOf(false)};var taskTitle by remember{mutableStateOf("")};var taskTarget by remember{mutableStateOf("1")};var deleting by remember{mutableStateOf(false)}
 val steps=GT.steps(g,w.records);val next=if(GT.mode(g)=="steps")GT.next(g,w.records)else null;val current=GT.progress(g,w.records,w.plans);val target=GT.target(g,w.records);val active=GT.state(g)=="active"
 val linked=w.plans.firstOrNull{com.nihad64.rotam.data.repository.GoalGraph.linked(it,g)&&!it.isDeleted&&(if(next!=null)JSONObject(it.extraData).optString("goalStepUid")==next.uid else it.date==LocalDate.now().toString())}
 LazyColumn(modifier=Modifier.testTag("goal-detail-list"),contentPadding=PaddingValues(24.dp,16.dp,24.dp,100.dp),verticalArrangement=Arrangement.spacedBy(20.dp)){
  item{Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
   Row(verticalAlignment=Alignment.Top){Text(g.title,style=MaterialTheme.typography.headlineLarge,modifier=Modifier.weight(1f));Box{IconButton(onClick={options=true}){Icon(Icons.Outlined.MoreHoriz,"Hedef seçenekleri")};DropdownMenu(options,{options=false}){DropdownMenuItem(text={Text("Düzenle")},onClick={options=false;onEdit()});DropdownMenuItem(text={Text(if(active)"Ara ver"else"Devam et")},onClick={options=false;vm.state(g,if(active)"paused"else"active")});if(GT.state(g)!="archived")DropdownMenuItem(text={Text("Arşivle")},onClick={options=false;vm.state(g,"archived")});DropdownMenuItem(text={Text("Sil",color=Danger)},onClick={options=false;deleting=true})}}}
   Text(GT.summary(g,w.records,w.plans),style=MaterialTheme.typography.titleLarge)
   if(target>0&&GT.mode(g)!="steps")LinearBar((current/target).toFloat().coerceIn(0f,1f))
   Text(com.nihad64.rotam.data.repository.GoalGraph.stateLabel(g,w.goals,w.records,w.plans),color=SubtleText)
   GT.details(g).optString("reason").takeIf{it.isNotBlank()}?.let{Text(it,color=SubtleText)}
  }}
  if(active)item{
   RotamCard(Modifier.fillMaxWidth(),highlight=true){
    Text("Sıradaki adım",style=MaterialTheme.typography.labelLarge,color=OnBackground)
    Spacer(Modifier.height(10.dp))
    Text(linked?.title?:if(GT.mode(g)=="steps")next?.let{GT.fields(it).getString("title")}?:if(steps.isEmpty())"İlk adımını yaz" else if(steps.any{!GT.done(it,w.records)})"Açık adımlar beklemede"else"Bütün adımlar tamamlandı" else GT.details(g).optString("nextTitle").ifBlank{"Bugün küçük bir adım at"},style=MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(12.dp))
    if(GT.mode(g)=="steps"&&next==null){PrimaryButton("İlk adımı ekle",{stepEdit=null;stepTitle="";stepDialog=true},enabled=!busy)}
    else if(GT.mode(g)=="legacy"){PrimaryButton("Bugün’e ekle",{onLink(g.id,false)},enabled=!busy);TextButton(onClick={amount="";recordEdit=null;recordRequestId=java.util.UUID.randomUUID().toString();recordDialog=true}){Text("İlerleme kaydet")}}
    else{
     PrimaryButton(if(linked!=null)"Bugün’de gör"else"Bugün’e ekle",{
      if(linked!=null)onPlan(linked.id)else if(next!=null)vm.run{val p=vm.c.goalLedger.schedule(g,next,GT.fields(next).getString("title"));onPlan(p.id)}else{taskTitle=GT.details(g).optString("nextTitle");taskTarget=GT.details(g).optString("planTarget","1");scheduling=true}
     },enabled=!busy)
     TextButton(onClick={if(next!=null)vm.run{vm.c.goalLedger.record(g,1.0,linked,next,uid="step:${next.uid}",restore=true)}else{amount="";recordEdit=null;recordRequestId=java.util.UUID.randomUUID().toString();recordDialog=true}},enabled=!busy){Text(if(next!=null)"Adımı tamamla"else "${GT.unit(g).replaceFirstChar{it.uppercase()}} kaydet")}
    }
   }
  }
  if(GT.mode(g)=="steps"||steps.isNotEmpty()){
   item{FlowRow(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){Text("Adımlar",style=MaterialTheme.typography.titleLarge);TextButton(onClick={stepEdit=null;stepTitle="";stepDialog=true},enabled=active&&!busy){Text("Adım ekle")}}}
   items(steps,key={it.uid}){s->Column{
    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(GT.done(s,w.records),{done->vm.run{if(done){val p=w.plans.firstOrNull{JSONObject(it.extraData).optString("goalStepUid")==s.uid};vm.c.goalLedger.record(g,1.0,p,s,uid="step:${s.uid}",restore=true)}else GT.logs(g,w.records).filter{GT.live(it)&&GT.fields(it).optString("stepUid")==s.uid}.forEach{vm.c.goalLedger.correct(it,reversed=true)}}},enabled=active&&!busy);Text(GT.fields(s).getString("title"),modifier=Modifier.weight(1f));IconButton(onClick={stepEdit=s;stepTitle=GT.fields(s).getString("title");stepDialog=true},enabled=active&&!busy){Icon(Icons.Outlined.Edit,"Adım adını değiştir")}}
    Row{TextButton(onClick={vm.run{vm.c.goalLedger.reorder(g,s,-1)}},enabled=active&&!busy&&steps.first()!=s){Text("Yukarı")};TextButton(onClick={vm.run{vm.c.goalLedger.reorder(g,s,1)}},enabled=active&&!busy&&steps.last()!=s){Text("Aşağı")}}
   }}
  }
  item{GoalManagementPanel(vm,g,w,onGoal)}
  item{Text("İlerleme geçmişi",style=MaterialTheme.typography.titleLarge)}
  if(GT.logs(g,w.records).isEmpty())item{Text(if(GT.mode(g)=="legacy")"Eski sayaç kaydın korundu. Birimli takip için Düzenle’den yeni takip başlatabilirsin."else"İlk kaydın burada görünecek.",color=SubtleText)}
  items(GT.logs(g,w.records),key={it.uid}){r->val f=GT.fields(r);Column(Modifier.fillMaxWidth()){
   Text("${f.getString("date")} · ${GT.number(f.getDouble("amount"))} ${f.getString("unit")}"+(if(GT.live(r))""else" · Geri alındı"),style=MaterialTheme.typography.titleSmall)
   f.nullString("planTitle")?.let{title->val p=w.plans.firstOrNull{it.uid==f.optString("planUid")};TextButton(onClick={if(p!=null)onPlan(p.id)},enabled=p!=null){Text(title)}}
   f.nullString("stepTitle")?.let{Text(it,color=SubtleText)}
   if(f.has("sourceLogUid"))Text("Kaynak planın ilerleme kaydıyla birlikte güncellenir.",color=SubtleText)else if(GT.live(r))Row{if(GT.mode(g)!="steps")TextButton(onClick={recordEdit=r;amount=GT.number(f.getDouble("amount"));recordDay=f.getString("date");recordRequestId=java.util.UUID.randomUUID().toString();recordDialog=true},enabled=!busy){Text("Düzelt")};TextButton(onClick={vm.run{vm.c.goalLedger.correct(r,reversed=true)}},enabled=!busy){Text("Kaydı geri al")}}else TextButton(onClick={vm.run{vm.c.goalLedger.correct(r,reversed=false)}},enabled=!busy){Text("Kaydı yeniden uygula")}
  }}
  item{TextButton(onClick={deleting=true},enabled=!busy){Text("Hedefi sil",color=Danger)}}
 }
 if(stepDialog)GoalStepSheet(vm,g,stepEdit,w.records){stepDialog=false}
 if(recordDialog)AlertDialog(onDismissRequest={recordDialog=false},title={Text("${GT.unit(g).replaceFirstChar{it.uppercase()}} kaydet")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){RotamField(amount,{amount=it},"Gerçekte yaptığın miktar",Modifier.fillMaxWidth(),number=true);Text("Bu kayıt doğrudan hedefe eklenir. Başka bir planı tamamlamaz.",color=SubtleText);if(recordEdit==null)RotamField(recordDay,{recordDay=it},"Kayıt günü · YYYY-MM-DD",Modifier.fillMaxWidth())}},confirmButton={TextButton(enabled=(amount.replace(',','.').toDoubleOrNull()?:0.0)>0&&!busy,onClick={vm.run({recordDialog=false}){val n=amount.replace(',','.').toDouble();if(recordEdit!=null)vm.c.goalLedger.correct(recordEdit!!,n)else if(GT.mode(g)=="legacy")vm.c.goalRepo.adjust(g.id,n.toInt())else vm.c.goalLedger.record(g,n,uid=recordRequestId,day=recordDay)}}){Text("Kaydet")}},dismissButton={TextButton(onClick={recordDialog=false}){Text("Vazgeç")}})
 if(scheduling)AlertDialog(onDismissRequest={scheduling=false},title={Text("Bugün ne yapacaksın?")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){RotamField(taskTitle,{taskTitle=it},"Adım adı",Modifier.fillMaxWidth());RotamField(taskTarget,{taskTarget=it},"Bugün için miktar · ${GT.unit(g)}",Modifier.fillMaxWidth(),number=true)}},confirmButton={TextButton(enabled=taskTitle.isNotBlank()&&(taskTarget.toDoubleOrNull()?:0.0)>0&&!busy,onClick={vm.run({scheduling=false}){val p=vm.c.goalLedger.schedule(g,null,taskTitle,taskTarget.toDouble());onPlan(p.id)}}){Text("Bugün’e ekle")}},dismissButton={TextButton(onClick={scheduling=false}){Text("Vazgeç")}})
 if(deleting)AlertDialog(onDismissRequest={deleting=false},title={Text("“${g.title}” silinsin mi?")},text={Text("Hedef listelerden kalkar ve kendi oluşturduğu günlük rutin durur. Geçmiş planların silinmez. Sadece ara vermek istiyorsan Arşivle'yi seç.")},confirmButton={TextButton(onClick={sfx(Sfx.DELETE);deleting=false;vm.delete(g){onGoal("")}}){Text("Sil",color=Danger)}},dismissButton={Row{TextButton(onClick={deleting=false;vm.state(g,"archived")}){Text("Arşivle")};TextButton(onClick={deleting=false}){Text("Vazgeç")}}})
}

@OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class)
@Composable private fun GoalEditor(vm:GoalsViewModel,old:Goal?,onDismiss:()->Unit,onSaved:(String)->Unit){
 var title by remember{mutableStateOf(old?.title?:"")};var first by remember{mutableStateOf("")};var mode by remember{mutableStateOf(old?.let(GT::mode)?:"steps")};var target by remember{mutableStateOf(old?.targetCount?.toString()?:"")};var unit by remember{mutableStateOf(old?.let(GT::unit)?:"oturum")};var period by remember{mutableStateOf(old?.period?:"weekly")};var details by remember{mutableStateOf(false)};var reason by remember{mutableStateOf(old?.let{GT.details(it).optString("reason") }?:"")};var due by remember{mutableStateOf(old?.let{GT.details(it).optString("deadline") }?:"")};var restart by remember{mutableStateOf(false)}
 var position by remember{mutableStateOf(old?.let{GT.number(GT.progress(it,vm.workspace.value.records,vm.workspace.value.plans))}?:"0")}
 var daily by remember{mutableStateOf(old?.let{GT.details(it).optString("dailyTarget","") }?:"")}
 var category by remember{mutableStateOf(old?.category?:"")};var categoryEdited by remember{mutableStateOf(false)}
 LaunchedEffect(title){if(title.isNotBlank()&&!categoryEdited&&(old==null||title!=old.title)){val captured=title;category=com.nihad64.rotam.domain.usecase.PlanIntelligence.quickCategory(title);kotlinx.coroutines.delay(400);try{val owner=vm.c.account.account.value?.uid;if(owner!=null&&vm.c.settings.current().sharePlans){val suggested=vm.c.gemini.classify(captured,owner);if(title==captured&&!categoryEdited&&vm.c.account.account.value?.uid==owner&&vm.c.settings.current().sharePlans)category=suggested}}catch(_:Exception){}}}
 val busy by vm.busy.collectAsStateWithLifecycle();val error by vm.error.collectAsStateWithLifecycle()
 val dirty=title!=(old?.title?:"")||first.isNotBlank()||reason!=(old?.let{GT.details(it).optString("reason")}?:"")||target!=(old?.targetCount?.toString()?:"")
 FullPage(if(old==null)"Yeni hedef"else"Hedefi düzenle",onClose=onDismiss,dirty=dirty&&!busy){Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal=12.dp).padding(bottom=32.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  RotamField(title,{title=it},"Hedef adı",Modifier.fillMaxWidth())
  if(category.isNotBlank())RotamField(category,{category=it;categoryEdited=true},"Kategori",Modifier.fillMaxWidth())
  if(old==null)RotamField(first,{first=it},"İlk adım · isteğe bağlı",Modifier.fillMaxWidth())
  TextButton(onClick={details=!details}){Text(if(details)"Ayrıntıları kapat"else"Takip ve ayrıntılar")}
  FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){listOf("steps" to "Adımlarla bitir","amount" to "Bir miktara ulaş","regular" to "Düzenli yap").forEach{(key,label)->SelectChip(label,mode==key,{mode=key;if(key=="amount"&&unit in listOf("adım","oturum"))unit="sayfa"})};if(mode=="legacy")Text("Eski sayaç takibi",color=SubtleText)}
  if(mode!="steps"){
   RotamField(target,{target=it},"Hedef miktarı",Modifier.fillMaxWidth(),number=true)
   if(target.isNotBlank()&&(target.toIntOrNull()?:0)<=0)Text("Pozitif bir tam sayı gir · en çok 2.147.483.647",color=Danger)
   if(mode=="amount"){RotamField(position,{position=it},if(unit=="sayfa")"Şu anki sayfa"else"Şimdiye kadar yaptığın miktar",Modifier.fillMaxWidth(),number=true);RotamField(daily,{daily=it},if(unit=="sayfa")"Günlük sayfa · isteğe bağlı"else"Günlük miktar · isteğe bağlı",Modifier.fillMaxWidth(),number=true)}
   RotamField(unit,{unit=it},"Birim · sayfa, dakika, oturum…",Modifier.fillMaxWidth())
   if(mode=="regular"||mode=="legacy")FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){GoalPeriod.entries.forEach{p->SelectChip(p.label,period==p.key,{period=p.key})}}
  }
  if(details){RotamField(reason,{reason=it},"Neden önemli?",Modifier.fillMaxWidth());RotamField(due,{due=it},"Bitiş tarihi · YYYY-MM-DD",Modifier.fillMaxWidth())
  }
  if(old!=null&&(mode!=GT.mode(old)||unit!=GT.unit(old)||period!=old.period)){Row(verticalAlignment=Alignment.CenterVertically){Checkbox(restart,{restart=it});Text("Geçmişi arşivleyerek yeni takip başlat",modifier=Modifier.weight(1f))};Text("Eski kayıtlar eski birimleri ve plan bağlantılarıyla korunur.",color=SubtleText)}
  error?.let{Text(it,color=Danger)}
  Button(modifier=Modifier.fillMaxWidth(),enabled=title.isNotBlank()&&!busy&&(mode=="steps"||(target.toIntOrNull()?:0)>0),onClick={vm.run{
  if(due.isNotBlank())LocalDate.parse(due)
  val d=old?.let(GT::details)?:JSONObject();d.put("mode",mode).put("unit",if(mode=="steps")"adım"else unit.trim()).put("reason",reason.trim()).put("deadline",due).put("state",old?.let(GT::state)?:"active")
  if(mode=="amount"){
   val current=position.replace(',','.').toDoubleOrNull()?:error("Şu anki miktarı yaz.")
   val logs=old?.let{GT.progress(it,vm.workspace.value.records,vm.workspace.value.plans)-GT.details(it).optDouble("startingAmount",0.0)}?:0.0
   require(current.isFinite()&&current>=logs){"Şu anki miktar kayıtlı ilerlemeden az olamaz. Yanlış kaydı geçmişten düzeltebilirsin."}
   d.put("startingAmount",current-logs)
   if(daily.isNotBlank()){val n=daily.replace(',','.').toDoubleOrNull()?:0.0;require(n>0&&n.isFinite());d.put("dailyTarget",n).put("planTarget",n).put("nextTitle","${GT.number(n)} ${unit.trim()} · ${title.trim()}")}
  }
  val end=old?.takeIf{it.period==period}?.dueDate?:when(period){"daily"->LocalDate.now();"weekly"->LocalDate.now().plusDays((7-LocalDate.now().dayOfWeek.value).toLong());"monthly"->LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth());else->LocalDate.now().withDayOfYear(LocalDate.now().lengthOfYear())}.toString()
  val g=Goal(id=old?.id?:0,uid=old?.uid?:UUID.randomUUID().toString(),title=title.trim(),period=period,targetCount=if(mode=="steps")1 else target.toInt(),category=category.ifBlank{"Kişisel"},currentCount=old?.currentCount?:0,dueDate=end,details=d.toString())
  val id=vm.c.goalLedger.saveGoal(g,old,first,restart);onSaved(vm.c.db.goalDao().byId(id)!!.uid)
 }}){Text(if(busy)"Kaydediliyor…"else"Kaydet")}
  TextButton(onClick=onDismiss,enabled=!busy){Text("Vazgeç")}
 }}
}

/** A goal at a glance: title, a progress line and where it stands. */
@Composable private fun GoalRow(g:Goal,w:GoalWorkspace,modifier:Modifier=Modifier,onClick:()->Unit){
 val current=GT.progress(g,w.records,w.plans);val target=GT.target(g,w.records)
 val steps=GT.steps(g,w.records);val fraction=when{GT.mode(g)=="steps"&&steps.isNotEmpty()->steps.count{GT.done(it,w.records)}.toFloat()/steps.size;target>0->(current/target).toFloat();else->0f}.coerceIn(0f,1f)
 RotamCard(modifier.fillMaxWidth(),onClick=onClick){
  Row(verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f)){Text(g.title,style=MaterialTheme.typography.titleLarge,maxLines=2);Text(GT.summary(g,w.records,w.plans),color=SubtleText,style=MaterialTheme.typography.bodyMedium)}
   Text("${(fraction*100).toInt()}%",style=MaterialTheme.typography.titleMedium,color=Accent)
  }
  Spacer(Modifier.height(10.dp));LinearBar(fraction)
  Spacer(Modifier.height(6.dp));Text(com.nihad64.rotam.data.repository.GoalGraph.stateLabel(g,w.goals,w.records,w.plans),color=SubtleText,style=MaterialTheme.typography.bodySmall)
 }
}
