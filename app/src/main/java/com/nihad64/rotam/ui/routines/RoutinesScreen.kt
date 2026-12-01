package com.nihad64.rotam.ui.routines

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.AppContainer
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.*
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate

@Composable fun RoutinesScreen(c:AppContainer,onNew:()->Unit,onEdit:(Long)->Unit,onGoals:(String?)->Unit) {

 val goals by androidx.lifecycle.viewmodel.compose.viewModel<com.nihad64.rotam.ui.goals.GoalsViewModel>{com.nihad64.rotam.ui.goals.GoalsViewModel(c)}.goals.collectAsStateWithLifecycle()
 val series by remember(c){c.db.seriesDao().observeAll()}.collectAsStateWithLifecycle(emptyList())
 val plans by remember(c){c.planRepo.observeAll()}.collectAsStateWithLifecycle(emptyList())
 val today=LocalDate.now();val monday=today.minusDays((today.dayOfWeek.value-1).toLong());val sunday=monday.plusDays(6)
 val scope=rememberCoroutineScope();var busy by remember{mutableStateOf<Long?>(null)};var error by remember{mutableStateOf<String?>(null)};var pausing by remember{mutableStateOf<PlanSeries?>(null)};var archive by remember{mutableStateOf(false)};var deleting by remember{mutableStateOf<PlanSeries?>(null)}
 fun pause(s:PlanSeries,value:Boolean){if(busy!=null)return;busy=s.id;error=null
  scope.launch{try{
   val active=c.focus.active.value?.let{c.planRepo.byId(it)}
   if(value&&active?.seriesId==s.id)c.focus.pauseIf(active.id)
   c.planRepo.setRoutinePaused(s.id,value);c.scheduler.rescheduleAll()
  }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error=e.message?:"Rutin güncellenemedi. Kayıtların korundu."}finally{busy=null}}
 }
 fun delete(s:PlanSeries){if(busy!=null)return;busy=s.id;error=null
  scope.launch{try{
   val active=c.focus.active.value?.let{c.planRepo.byId(it)};if(active?.seriesId==s.id)c.focus.pauseIf(active.id)
   val snapshot=c.planRepo.deleteRoutine(s.id)
   c.scheduler.rescheduleAll()
   if(snapshot!=null)c.notices.send(com.nihad64.rotam.Notice("Rutin silindi"){c.planRepo.undoRoutineDeletion(snapshot);c.scheduler.rescheduleAll()})
  }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error=e.message?:"Rutin silinemedi. Kayıtların korundu."}finally{busy=null}}
 }
 val visibleSeries=series.filter{runCatching{!RoutineState.deleted(PlanJson.decode(JSONObject(it.template)))}.getOrDefault(true)}
 LazyColumn(Modifier.fillMaxSize().testTag("routines-list"),contentPadding=PaddingValues(24.dp,20.dp,24.dp,48.dp),verticalArrangement=Arrangement.spacedBy(22.dp)) {
  item{PageHeader("Rutinler")}
  item{PrimaryButton("Yeni rutin oluştur",onNew,Modifier.fillMaxWidth(),icon=Icons.Outlined.Add)}
  if(visibleSeries.isEmpty())item{EmptyState("Tekrar eden şeylere yer aç.","Yaz veya söyle: ‘Haftada üç gün spor yapacağım.’ Günü gelen rutinler Bugün ve Takvim’de görünür.",null,{})}
  error?.let{message->item{Text(message,color=Danger)}}
  items(visibleSeries,key={it.uid}){s->
   val template=remember(s.template){runCatching{PlanJson.decode(JSONObject(s.template))}.getOrNull()}
   val paused=template?.let{RoutineState.paused(it)}?:false
   val instances=plans.filter{it.seriesId==s.id}
   val next=instances.filter{it.date>=today.toString()&&!it.isCompleted&&!it.isSkipped}.minWithOrNull(compareBy<Plan>{it.date}.thenBy{it.startTime?:"99:99"})
   val last=instances.maxByOrNull{it.date};val target=next?:last
   var menu by remember(s.uid){mutableStateOf(false)}
   RotamCard(Modifier.fillMaxWidth(),highlight=true) {
    Row(verticalAlignment=Alignment.CenterVertically){
     template?.let{CategoryIcon(it.categoryEnum,48.dp);Spacer(Modifier.width(12.dp))}
     Column(Modifier.weight(1f)){
      Text(template?.title?:"Rutin bilgisi okunamadı",style=MaterialTheme.typography.titleLarge)
      if(template!=null)Text(routineSchedule(template),color=SubtleText,style=MaterialTheme.typography.bodyMedium)
     }
     Box{IconButton(onClick={menu=true},enabled=busy==null,modifier=Modifier.testTag("routine-menu-${s.id}")){Icon(Icons.Outlined.MoreHoriz,"Rutin seçenekleri")}
      DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
       if(target!=null)DropdownMenuItem(text={Text("Plan ayrıntısını aç")},onClick={menu=false;onEdit(target.id)})
       if(template!=null)DropdownMenuItem(text={Text(if(paused)"Rutine devam et"else"Rutine ara ver")},onClick={menu=false;if(paused)pause(s,false)else pausing=s})
       DropdownMenuItem(text={Text("Rutini sil",color=Danger)},onClick={menu=false;deleting=s})
      }
     }
    }
    if(s.untilDate!=null&&s.untilDate<today.toString())Text("Dönem bitti · ${s.untilDate}",color=SubtleText,style=MaterialTheme.typography.bodySmall)
    instances.firstOrNull{it.date==today.toString()}?.let{RoutineSlotControls(c,it)}
    Spacer(Modifier.height(20.dp))
    if(paused){
     Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Outlined.PauseCircleOutline,null,tint=Accent);Spacer(Modifier.width(8.dp));Text("Ara verildi",color=Accent)}
     Text("Geçmişin korundu. Hazır olduğunda devam et.",color=SubtleText,style=MaterialTheme.typography.bodyMedium,modifier=Modifier.padding(top=8.dp))
     TextButton(onClick={pause(s,false)},enabled=busy==null){Text("Devam et")}
    }else {
     val week=instances.filter{it.date>=monday.toString()&&it.date<=sunday.toString()}
     Text("Bu hafta",style=MaterialTheme.typography.labelMedium,color=SubtleText,modifier=Modifier.padding(bottom=6.dp))
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
      val labels=listOf("Pzt","Sal","Çar","Per","Cum","Cmt","Paz")
      labels.forEachIndexed { index,label ->
       val day=monday.plusDays(index.toLong()).toString()
       val scheduled=week.filter{it.date==day}
       Column(horizontalAlignment=Alignment.CenterHorizontally){
        Text(label,style=MaterialTheme.typography.labelSmall,color=SubtleText)
        Icon(when {scheduled.isEmpty()->Icons.Outlined.Remove;scheduled.all{it.isCompleted}->Icons.Outlined.CheckCircle;else->Icons.Outlined.RadioButtonUnchecked},
         when {scheduled.isEmpty()->"Plan yok";scheduled.all{it.isCompleted}->"Tamamlandı";else->"Planlandı"},Modifier.padding(top=5.dp).size(16.dp),tint=if(scheduled.isEmpty())SubtleText else Accent)
       }
      }
     }
     Spacer(Modifier.height(16.dp))
     Text(if(next!=null)"Sıradaki · ${com.nihad64.rotam.ui.TrFormat.dayMonth(LocalDate.parse(next.date))} · ${PlanTime.label(next)}"else"Yaklaşan plan yok",color=SubtleText,style=MaterialTheme.typography.bodyMedium)
     if(target!=null)TextButton(onClick={onEdit(target.id)},enabled=busy==null){Text(if(next!=null)"Planı aç"else"Son kaydı aç")}
    }
    if(template!=null)goals.filter{com.nihad64.rotam.data.repository.GoalGraph.linked(template,it)}.forEach{g->TextButton(onClick={onGoals(g.uid)}){Text("Bağlı hedef · ${g.title}")}}
    if(busy==s.id)LinearProgressIndicator(Modifier.fillMaxWidth())
   }
  }

 }
 deleting?.let{s->AlertDialog(onDismissRequest={deleting=null},title={Text("Rutin silinsin mi?")},text={Text("Yanıtlanmamış tekrarlar ve hatırlatmaları kaldırılır. Tamamlanmış, kısmen yapılmış ve yapılmadı bildirdiğin kayıtların korunur. İşlemi geri alabilirsin.")},confirmButton={TextButton(onClick={deleting=null;delete(s)}){Text("Rutini sil",color=Danger)}},dismissButton={TextButton(onClick={deleting=null}){Text("Vazgeç")}})}
 pausing?.let{s->AlertDialog(onDismissRequest={pausing=null},title={Text("Bu rutine ara verilsin mi?")},text={Text("Bugünden itibaren bekleyen örnekler ve hatırlatmaları durur. Tamamlanan, kısmen yapılan ve geçmiş kayıtların korunur. Yeniden devam ettiğinde aradaki günler başarısız sayılmaz.")},confirmButton={TextButton(onClick={pausing=null;pause(s,true)}){Text("Ara ver")}},dismissButton={TextButton(onClick={pausing=null}){Text("Vazgeç")}})}
}
internal fun routineSchedule(p:Plan):String {
 val days=listOf("Pzt","Sal","Çar","Per","Cum","Cmt","Paz")
 val repeat=when(p.repeatType){
  "custom"->p.repeatDays.split(',').mapNotNull{it.toIntOrNull()?.takeIf{d->d in 1..7}?.let{d->days[d-1]}}.joinToString(" · ")
  "weekly"->(if(p.repeatEvery>1)"${p.repeatEvery} haftada bir · "else"")+days[LocalDate.parse(p.date).dayOfWeek.value-1]
  "interval"->"${p.repeatEvery} günde bir"
  else->RepeatType.fromKey(p.repeatType).label
 }
 return repeat+" · "+RoutineSlots.times(p).takeIf{it.isNotEmpty()}?.joinToString(" · ").orEmpty().ifBlank{p.startTime?:p.endTime?:"Gün içinde"}
}
