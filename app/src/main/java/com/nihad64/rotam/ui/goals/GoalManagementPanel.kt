package com.nihad64.rotam.ui.goals
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.data.repository.*
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.newplan.RotamField
import com.nihad64.rotam.ui.theme.*
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable fun GoalManagementPanel(vm:GoalsViewModel,g:Goal,w:GoalWorkspace,onGoal:(String)->Unit){
 var expanded by remember{mutableStateOf(false)};var child by remember{mutableStateOf(false)};var childTitle by remember{mutableStateOf("")};var manage by remember{mutableStateOf(false)}
 var review by remember{mutableStateOf(false)}
 var ai by remember{mutableStateOf(false)}
 val d=GoalTracking.details(g)
 var dependencies by remember(g){mutableStateOf(GoalGraph.strings(d,"dependsOnGoals"))}
 var priority by remember(g){mutableIntStateOf(d.optInt("priority",1))}
 var parent by remember(g){mutableStateOf(GoalGraph.parent(g))};var reason by remember(g){mutableStateOf(d.optString("blocker"))};var focus by remember(g){mutableStateOf(d.optBoolean("focus"))};var minimum by remember(g){mutableStateOf(d.optString("minimum"))};var ideal by remember(g){mutableStateOf(d.optString("ideal"))}
 val children=GoalGraph.children(g,w.goals)
 if(children.isNotEmpty()){Text("Alt hedefler",style=MaterialTheme.typography.titleLarge);children.forEach{c->TextButton(onClick={onGoal(c.uid)},modifier=Modifier.fillMaxWidth()){Column(Modifier.fillMaxWidth()){Text(c.title);Text(GoalGraph.stateLabel(c,w.goals,w.records,w.plans),color=SubtleText)}}}}
 TextButton(onClick={expanded=!expanded}){Text(if(expanded)"Daha az göster"else"Yol haritası ve bağlantılar")}
 if(expanded){
  TextButton(onClick={review=true}){Text("Haftayı değerlendir")}
  TextButton(onClick={ai=true}){Text("Rotam AI ile yol haritasını gözden geçir")}
  Row{TextButton(onClick={childTitle="";child=true}){Text("Alt hedef ekle")};TextButton(onClick={manage=true}){Text("Odak ve ayrıntılar")}}
  d.optString("blocker").takeIf{it.isNotBlank()}?.let{Text("Bekleyen engel · $it",color=SubtleText)}
  val plans=w.plans.filter{!it.isDeleted&&GoalGraph.linked(it,g)};if(plans.isNotEmpty())Text("${plans.count{it.isCompleted}} tamamlanan · ${plans.count{!it.isCompleted&&it.date<=java.time.LocalDate.now().toString()}} açık iş",color=SubtleText)
  if(GoalTracking.mode(g)=="steps")Text("Adım sayısı yol haritasını gösterir; sonucun yüzdesi değildir.",color=SubtleText)
  if(GoalTracking.mode(g)=="regular"&&minimum.isNotBlank())Text("Minimum $minimum · Normal ${g.targetCount} · İdeal $ideal ${GoalTracking.unit(g)}",color=SubtleText)
  Text("Ara verme yeni önerileri durdurur. Takvimde onayladığın işler ve diğer hedeflere bağlı rutinler korunur.",color=SubtleText)
  FlowRow{listOf("idea" to "Fikir olarak sakla","completed" to "Sonucu tamamladım","active" to "Devam et").forEach{(key,label)->TextButton(onClick={vm.state(g,key)}){Text(label)}}}
 }
 if(review)GoalWeeklyReview(vm,g,w){review=false}
 if(ai)GoalCreationSheet(vm,{ai=false},{ai=false},{ai=false},existing=g)
 if(child)AlertDialog(onDismissRequest={child=false},title={Text("Alt hedef")},text={RotamField(childTitle,{childTitle=it},"Ulaşılacak sonuç",Modifier.fillMaxWidth())},confirmButton={TextButton(enabled=childTitle.isNotBlank(),onClick={vm.run({child=false}){val c=g.copy(id=0,uid=java.util.UUID.randomUUID().toString(),title=childTitle,currentCount=0,targetCount=1,details=JSONObject().put("mode","steps").put("unit","adım").put("state","active").put("parentUid",g.uid).toString());vm.c.goalLedger.saveGoal(c)}}){Text("Ekle")}},dismissButton={TextButton(onClick={child=false}){Text("Vazgeç")}})
 if(manage)ModalBottomSheet(onDismissRequest={manage=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=Background){Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Text("Odak ve ayrıntılar",style=MaterialTheme.typography.headlineSmall);Row{Checkbox(focus,{focus=it});Text("Şu anda odaklanıyorum")}
  Text("Bir üst hedef · isteğe bağlı",style=MaterialTheme.typography.titleSmall);SelectChip("Bağımsız",parent==null,{parent=null});w.goals.filter{it.uid!=g.uid&&GoalTracking.state(it)!="archived"}.forEach{p->SelectChip(p.title,parent==p.uid,{parent=p.uid})}
  Text("Öncelik",style=MaterialTheme.typography.titleSmall);FlowRow{listOf(1 to "Normal",2 to "Önemli",3 to "Öncelikli").forEach{(value,label)->SelectChip(label,priority==value,{priority=value})}}
  Text("Önce tamamlanması gereken hedefler",style=MaterialTheme.typography.titleSmall);w.goals.filter{it.uid!=g.uid}.forEach{other->Row{Checkbox(other.uid in dependencies,{dependencies=if(it)dependencies+other.uid else dependencies-other.uid});Text(other.title,Modifier.weight(1f))}}
  RotamField(reason,{reason=it},"Engel veya beklenen cevap · isteğe bağlı",Modifier.fillMaxWidth())
  if(GoalTracking.mode(g)=="regular"){RotamField(minimum,{minimum=it},"Minimum miktar · isteğe bağlı",Modifier.fillMaxWidth(),number=true);RotamField(ideal,{ideal=it},"İdeal miktar · isteğe bağlı",Modifier.fillMaxWidth(),number=true)}
  PrimaryButton("Kaydet",{vm.run({manage=false}){val min=minimum.toDoubleOrNull();val max=ideal.toDoubleOrNull();require(min==null||min>0&&min<=g.targetCount);require(max==null||max>=g.targetCount);vm.c.goalLedger.setGraph(vm.c.db,g,JSONObject().put("parentUid",parent?:JSONObject.NULL).put("dependsOnGoals",org.json.JSONArray(dependencies)).put("priority",priority).put("focus",focus).put("blocker",reason).put("minimum",minimum).put("ideal",ideal))}})
 }}
}
