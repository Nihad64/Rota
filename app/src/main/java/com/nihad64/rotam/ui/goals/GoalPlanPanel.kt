package com.nihad64.rotam.ui.goals

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.AppContainer
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.data.repository.unlink
import com.nihad64.rotam.data.repository.GoalTracking as GT
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.newplan.RotamField
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable fun GoalPlanPanel(c:AppContainer,p:Plan){
 val goals by remember(c){c.goalRepo.observeAll()}.collectAsStateWithLifecycle(emptyList())
 val rows by remember(c){c.goalLedger.observe()}.collectAsStateWithLifecycle(emptyList())
 val goal=goals.firstOrNull{it.id==p.goalId};val scope=rememberCoroutineScope()
 var measuring by remember{mutableStateOf<String?>(null)}
 var requestId by remember(p.uid){mutableStateOf(UUID.randomUUID().toString())}
 var adding by remember{mutableStateOf(false)};var linking by remember{mutableStateOf(false)};var quantity by remember{mutableStateOf("")};var selected by remember{mutableStateOf<Long?>(null)};var stepUid by remember{mutableStateOf<String?>(null)};var target by remember{mutableStateOf("1")};var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)}
 fun perform(action:suspend ()->Unit){if(busy)return;busy=true;error=null;scope.launch{try{action();c.scheduler.rescheduleAll();adding=false;linking=false}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error=e.message?:"Kayıt tamamlanamadı."}finally{busy=false}}}
 if(goal!=null){
  RotamCard(Modifier.fillMaxWidth(),highlight=true){Text(goal.title,style=MaterialTheme.typography.titleMedium);Text(GT.summary(goal,rows,emptyList()),color=SubtleText)
   if(GT.mode(goal)!="legacy"&&JSONObject(p.extraData).optBoolean("goalTracking")){
    val n= com.nihad64.rotam.data.repository.GoalGraph.amount(p,goal,rows);val t=JSONObject(p.extraData).optDouble("goalTarget",1.0)
    Text("Bu plan · ${GT.number(n)} / ${GT.number(t)} ${com.nihad64.rotam.data.repository.GoalGraph.planUnit(p,goal)}",color=SubtleText)
    if(!JSONObject(p.extraData).has("goalStepUid")&&com.nihad64.rotam.data.repository.GoalGraph.planUnit(p,goal)!="oturum")TextButton(onClick={quantity="";requestId=UUID.randomUUID().toString();adding=true},enabled=!busy&&GT.state(goal)=="active"){Text("${com.nihad64.rotam.data.repository.GoalGraph.planUnit(p,goal).replaceFirstChar{it.uppercase()}} kaydet")}
    GT.logs(goal,rows).filter{GT.live(it)&&GT.fields(it).optString("planUid")==p.uid}.forEach{r->Row{Text("+${GT.number(GT.fields(r).getDouble("amount"))}",modifier=Modifier.weight(1f));TextButton(onClick={perform{c.goalLedger.correct(r,reversed=true)}},enabled=!busy){Text("Kaydı geri al")}}}
   }
  }
  TextButton(onClick={perform{c.goalLedger.unlink(c.db,p,goal)}},enabled=!busy){Text("Hedef bağlantısını kaldır")}
 }
 goals.filter{it.id!=goal?.id&&com.nihad64.rotam.data.repository.GoalGraph.linked(p,it)}.forEach{g->Column{Text("Bağlı hedef · ${g.title}",color=SubtleText);if(GT.mode(g)!="steps"&&goal!=null&&GT.unit(g)!=com.nihad64.rotam.data.repository.GoalGraph.planUnit(p,goal))TextButton(onClick={measuring=g.uid},enabled=!busy){Text("${GT.unit(g).replaceFirstChar{it.uppercase()}} kaydet")};TextButton(onClick={perform{c.goalLedger.unlink(c.db,p,g)}},enabled=!busy){Text("Bağlantıyı kaldır")}}}
 if(!p.isCompleted&&GT.amount(p.uid,rows)==0.0&&goals.any{GT.state(it)=="active"})TextButton(onClick={selected=goal?.id;stepUid=null;linking=true}){Text(if(goal==null)"Bir hedefe bağla"else"Başka hedefe bağla")}
 measuring?.let{uid->GoalMeasureDialog(c,p,goalUid=uid,onDismiss={measuring=null})}
 error?.let{Text(it,color=Danger)}
 if(adding&&goal!=null)AlertDialog(onDismissRequest={adding=false},title={Text("Kaç ${com.nihad64.rotam.data.repository.GoalGraph.planUnit(p,goal)} yaptın?")},text={Column{RotamField(quantity,{quantity=it},"Eklenecek gerçek miktar",Modifier.fillMaxWidth(),number=true);Text("Önceki kayıtların üzerine eklenir.",color=SubtleText);error?.let{Text(it,color=Danger)}}},confirmButton={TextButton(enabled=!busy&&(quantity.replace(',','.').toDoubleOrNull()?:0.0)>0,onClick={val uid=requestId;perform{c.goalLedger.record(goal,quantity.replace(',','.').toDouble(),p,uid=uid)}}){Text("Kaydet")}},dismissButton={TextButton(onClick={adding=false}){Text("Vazgeç")}})
 if(linking)AlertDialog(onDismissRequest={linking=false},title={Text(if(p.seriesId!=0L)"Rutinin hedef bağlantısı"else"Hedef bağlantısı")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
  FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){goals.filter{GT.state(it)=="active"}.forEach{g->SelectChip(g.title,selected==g.id,{selected=g.id;stepUid=null})}}
  if(p.seriesId!=0L)Text("Bu rutin ve sonraki açık oturumları bağlanır. Gelecek oturumlar tamamlanmadan ilerleme sayılmaz.",color=SubtleText)
  val g=goals.firstOrNull{it.id==selected}
  if(g!=null&&GT.mode(g)=="steps"&&p.seriesId==0L)GT.steps(g,rows).forEach{s->SelectChip(GT.fields(s).getString("title"),stepUid==s.uid,{stepUid=s.uid})}
  else if(g!=null&&GT.mode(g)!="legacy")RotamField(target,{target=it},"Planın miktarı · ${com.nihad64.rotam.data.repository.GoalGraph.planUnit(p,g)}",Modifier.fillMaxWidth(),number=true)
  error?.let{Text(it,color=Danger)}
 }},confirmButton={val g=goals.firstOrNull{it.id==selected};TextButton(enabled=g!=null&&!busy&&(GT.mode(g)!="steps"||p.seriesId!=0L||stepUid!=null),onClick={if(g!=null)perform{c.goalLedger.link(p,g,rows.firstOrNull{it.uid==stepUid},if(GT.mode(g)=="steps")1.0 else target.toDoubleOrNull()?:0.0)}}){Text("Bağla")}},dismissButton={TextButton(onClick={linking=false}){Text("Vazgeç")}})
}

@Composable fun GoalMeasureDialog(c:AppContainer,p:Plan,goalUid:String?=null,onDismiss:()->Unit){
 val goals by remember(c){c.goalRepo.observeAll()}.collectAsStateWithLifecycle(emptyList());val g=goals.firstOrNull{if(goalUid==null)it.id==p.goalId else it.uid==goalUid}?:return
 val requestId=remember(p.uid,g.uid){UUID.randomUUID().toString()};val scope=rememberCoroutineScope();var quantity by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Kaç ${com.nihad64.rotam.data.repository.GoalGraph.planUnit(p,g)} yaptın?")},text={Column{RotamField(quantity,{quantity=it},"Eklenecek gerçek miktar",Modifier.fillMaxWidth(),number=true);error?.let{Text(it,color=Danger)}}},confirmButton={TextButton(enabled=!busy&&(quantity.replace(',','.').toDoubleOrNull()?:0.0)>0,onClick={busy=true;val uid=requestId;scope.launch{try{c.goalLedger.record(g,quantity.replace(',','.').toDouble(),p,uid=uid);c.scheduler.rescheduleAll();onDismiss()}catch(e:Exception){error=e.message}finally{busy=false}}}){Text("Kaydet")}},dismissButton={TextButton(onClick=onDismiss){Text("Vazgeç")}})
}
