package com.nihad64.rotam.ui.goals
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.data.repository.*
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.newplan.RotamField
import com.nihad64.rotam.ui.theme.*
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun GoalStepSheet(vm:GoalsViewModel,g:Goal,step:GoalRecord?,rows:List<GoalRecord>,onDismiss:()->Unit){
 var title by remember{mutableStateOf(step?.let{GoalTracking.fields(it).optString("title")}?:"")};var minutes by remember{mutableStateOf(step?.let{GoalTracking.fields(it).optInt("minutes",0).takeIf{it>0}?.toString()}?:"")};var blocker by remember{mutableStateOf(step?.let{GoalTracking.fields(it).optString("blocker")}?:"")};var deps by remember{mutableStateOf(step?.let{GoalGraph.strings(GoalTracking.fields(it),"dependsOn")}?:emptyList())};var criterion by remember{mutableStateOf(step?.let{GoalTracking.fields(it).optBoolean("criterion")}?:false)};var more by remember{mutableStateOf(false)}
 val busy by vm.busy.collectAsStateWithLifecycle();val error by vm.error.collectAsStateWithLifecycle()
 ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=Background){Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Text(if(step==null)"İlk adım"else"Adımı düzenle",style=MaterialTheme.typography.headlineSmall);RotamField(title,{title=it},"Yapılabilir bir adım",Modifier.fillMaxWidth())
  TextButton(onClick={more=!more}){Text("Süre, engel ve bağımlılıklar")}
  if(more){RotamField(minutes,{minutes=it},"Tahmini dakika · isteğe bağlı",Modifier.fillMaxWidth(),number=true);RotamField(blocker,{blocker=it},"Bekleyen engel · isteğe bağlı",Modifier.fillMaxWidth());Row{Checkbox(criterion,{criterion=it});Text("Bu, sonucun başarı ölçütü")};rows.filter{it.kind=="GOAL_STEP"&&it.uid!=step?.uid&&GoalTracking.live(it)}.forEach{s->Row{Checkbox(s.uid in deps,{deps=if(it)deps+s.uid else deps-s.uid});Text("Önce ${GoalTracking.fields(s).getString("title")}",Modifier.weight(1f))}}}
  error?.let{Text(it,color=Danger)}
  PrimaryButton("Kaydet",{vm.run(onDismiss){vm.c.goalLedger.configureStep(vm.c.db,g,step,title,minutes.toIntOrNull()?:0,blocker,deps,criterion)}},enabled=title.isNotBlank()&&!busy)
 }}
}
