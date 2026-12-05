package com.nihad64.rotam.ui.goals
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nihad64.rotam.data.model.Goal
import com.nihad64.rotam.data.repository.*
import com.nihad64.rotam.ui.components.PrimaryButton
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.launch
import org.json.*
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun GoalWeeklyReview(vm:GoalsViewModel,g:Goal,w:GoalWorkspace,onDismiss:()->Unit){
 val from=LocalDate.now().minusDays(6).toString();val today=LocalDate.now().toString();val logs=GoalTracking.logs(g,w.records).filter{GoalTracking.live(it)&&GoalTracking.fields(it).optString("date") in from..today}
 val plans=w.plans.filter{GoalGraph.linked(it,g)&&!it.isDeleted&&it.date in from..today}
 val facts=JSONObject().put("goal",g.title).put("tracking",g.details).put("summary",GoalTracking.summary(g,w.records,w.plans)).put("logs",JSONArray(logs.map{GoalTracking.fields(it)})).put("plans",JSONArray(plans.map{p->JSONObject().put("title",p.title).put("date",p.date).put("outcome",com.nihad64.rotam.domain.usecase.PlanOutcome.status(p).name)})).toString()
 var reply by remember{mutableStateOf("")};var working by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)};var roadmap by remember{mutableStateOf(false)};val scope=rememberCoroutineScope()
 ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=Background){Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
  Text("Son yedi gün",style=MaterialTheme.typography.headlineSmall);Text(g.title,style=MaterialTheme.typography.titleMedium)
  if(logs.isEmpty())Text("Bu aralıkta ilerleme kaydı yok. Önceki geçmişin korunuyor.",color=SubtleText)
  logs.groupBy{GoalTracking.fields(it).optString("unit")}.forEach{(unit,rows)->Text("${GoalTracking.number(rows.sumOf{GoalTracking.fields(it).optDouble("amount")})} $unit kaydedildi")}
  Text("${plans.count{it.isCompleted}} tamamlanan · ${plans.count{com.nihad64.rotam.domain.usecase.PlanOutcome.status(it).name=="PARTIAL"}} kısmi · ${plans.count{com.nihad64.rotam.domain.usecase.PlanOutcome.status(it).name=="UNKNOWN"}} yanıt bekleyen iş",color=SubtleText)
  if(reply.isNotBlank())Text(reply)
  if(working)LinearProgressIndicator(Modifier.fillMaxWidth())
  TextButton(enabled=!working,onClick={val owner=vm.c.account.account.value?.uid;if(owner==null){error="AI değerlendirmesi için giriş yap."}else{working=true;scope.launch{try{reply=vm.c.gemini.goalInsight(facts,owner);error=null}catch(e:Exception){error=e.message}finally{working=false}}}}){Text("Rotam AI ile değerlendir")}
  if(reply.isNotBlank())TextButton(onClick={roadmap=true}){Text("Gelecek adımlar için taslak hazırla")}
  error?.let{Text(it,color=Danger)}
 }}
 if(roadmap)GoalCreationSheet(vm,{roadmap=false},{roadmap=false},{roadmap=false},existing=g)
}
