package com.nihad64.rotam.ui.goals
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.AppContainer
import com.nihad64.rotam.data.repository.*
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.launch
import java.time.*

@OptIn(ExperimentalLayoutApi::class)
@Composable fun GoalNextAction(c:AppContainer,onPlan:(Long)->Unit){
 val goals by remember(c){c.goalRepo.observeAll()}.collectAsStateWithLifecycle(emptyList());val records by remember(c){c.goalLedger.observe()}.collectAsStateWithLifecycle(emptyList());val plans by remember(c){c.planRepo.observeAll()}.collectAsStateWithLifecycle(emptyList())
 var capacity by rememberSaveable{mutableIntStateOf(45)};var skipped by rememberSaveable{mutableStateOf(listOf<String>())};var expanded by rememberSaveable{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)};var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope()
 val now=LocalDateTime.now();val day=now.toLocalDate().toString()
 val nextTime=plans.filter{it.date==day&&!it.isCompleted&&it.startTime!=null}.mapNotNull{runCatching{LocalTime.parse(it.startTime)}.getOrNull()}.filter{it>now.toLocalTime()}.minOrNull()
 val available=minOf(capacity,nextTime?.let{Duration.between(now.toLocalTime(),it).toMinutes().toInt().coerceAtLeast(0)}?:capacity)
 val candidates=remember(goals,records,plans,available,skipped){goals.filter{GoalGraph.available(it,goals)&&GoalTracking.details(it).optString("blocker").isBlank()&&GoalGraph.strings(GoalTracking.details(it),"dependsOnGoals").all{id->goals.firstOrNull{it.uid==id}?.let{g->GoalGraph.completed(g,goals,records,plans)}==true}}.sortedWith(compareByDescending<com.nihad64.rotam.data.model.Goal>{GoalTracking.details(it).optBoolean("focus")}.thenByDescending{GoalTracking.details(it).optInt("priority",1)}.thenBy{GoalTracking.details(it).optString("deadline").ifBlank{"9999"}}).mapNotNull{g->GoalGraph.next(g,records,available,skipped.toSet())?.let{g to it}}}
 val candidate=candidates.firstOrNull()?:return
 val (g,step)=candidate;val f=GoalTracking.fields(step)
 Column(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text("Hedefinden bir adım",style=MaterialTheme.typography.labelLarge,color=Accent)
  Text(f.getString("title"),style=MaterialTheme.typography.titleMedium);Text(g.title+(if(f.optInt("minutes")>0)" · yaklaşık ${f.optInt("minutes")} dk"else""),color=SubtleText,style=MaterialTheme.typography.bodySmall)
  FlowRow{TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{val p=c.goalLedger.schedule(g,step,f.getString("title"));onPlan(p.id)}catch(e:Exception){error=e.message}finally{busy=false}}}){Text("Bugün’e al")};TextButton(onClick={skipped=skipped+step.uid}){Text("Başka adım")};TextButton(onClick={expanded=!expanded}){Text("Bugünkü zamanım")}}
  if(expanded)FlowRow{listOf(15 to "Yoğun",45 to "Normal",90 to "Müsait").forEach{(value,label)->SelectChip(label,capacity==value,{capacity=value})}}
  error?.let{Text(it,color=Danger)}
 }
}
