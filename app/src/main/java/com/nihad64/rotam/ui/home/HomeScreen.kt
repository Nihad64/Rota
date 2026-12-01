package com.nihad64.rotam.ui.home
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.R
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.PlanTime
import com.nihad64.rotam.ui.TrFormat
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.theme.*
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
 vm: HomeViewModel,
 onNewPlan: () -> Unit,
 onEdit: (Long) -> Unit,
 onFocus: (Long) -> Unit,
 onSearch: () -> Unit,
 onStats: () -> Unit,
 onPostpone: (Long) -> Unit = onEdit, notificationId:Long=-1L,onNotificationClosed:()->Unit={},noticeHost:SnackbarHostState?=null,onGoal:(String?)->Unit={},quickAi:@Composable ()->Unit={}
) {
 val state by vm.state.collectAsStateWithLifecycle()
 var reviewDismissed by rememberReviewDismissed(vm::refresh)
 var expandTomorrow by remember { mutableStateOf(false) }
 val next = state.hero
 fun goalRoutine(p:Plan)=p.seriesId!=0L&&org.json.JSONObject(p.extraData).let{it.optBoolean("goalDaily")||it.optBoolean("goalTracking")}
 val tomorrow=state.tomorrowPlans.filterNot{goalRoutine(it)}

 val agenda = com.nihad64.rotam.domain.usecase.PlanIntelligence.ordered(state.todayPlans,state.recommendedOrder)

 Box(Modifier.fillMaxSize()) {
  LazyColumn(
   Modifier.fillMaxSize().testTag("home-list"),
   contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 92.dp)
  ) {
   item {
    Row(verticalAlignment = Alignment.CenterVertically) {
     RotamLogo(36.dp)
     Text("rotam", Modifier.padding(start = 8.dp).weight(1f), style = MaterialTheme.typography.titleLarge)
     FilledTonalButton(onClick=onNewPlan,colors=ButtonDefaults.filledTonalButtonColors(containerColor=ActionFill.copy(alpha=.18f),contentColor=Accent)){Icon(Icons.Outlined.Add,null,Modifier.size(18.dp));Text("Plan Ekle")}
     IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, "Planlarda ara") }
    }
    Column(Modifier.padding(top = 18.dp, bottom = 22.dp)) {
     Text("Bugün", style = MaterialTheme.typography.displayMedium)
     Text("${TrFormat.dayMonth(state.today)} ${TrFormat.dayName(state.today)}", color = SubtleText)
    }
   }
   item{com.nihad64.rotam.ui.goals.FeaturedGoal(com.nihad64.rotam.RotamApp.container,onGoal,onEdit)}
   if (state.activeId != null) item {
    TextButton(onClick = { state.activeId?.let(onFocus) }) { Text("Açık odak oturumuna dön") }
   }
   item {
    SectionTitle("Bugünün planları", Modifier.padding(top = 22.dp, bottom = 6.dp)) {
     TextButton(onClick = onStats) {
      Text("${state.todayPlans.count{it.seriesId==0L&&it.isCompleted}} / ${state.todayPlans.count{it.seriesId==0L}} tamamlandı", color = SubtleText)
     }
    }
   }
   if (state.missed.isNotEmpty()) item {
    TextButton(onClick = { onNotificationClosed();reviewDismissed = false }) { Text("Yanıtını bekleyen ${state.missed.size} plan") }
   }
   if (agenda.none{it.seriesId==0L}) item {
    Text("Bugün için henüz plan yok.", color = SubtleText, modifier = Modifier.padding(vertical = 12.dp))
   }
   items(agenda.filter{it.seriesId==0L}, key = { it.uid }) { plan ->
    HorizontalDivider(color = Outline)
    PlanCard(plan, { if(org.json.JSONObject(plan.extraData).optBoolean("goalTracking")&&!plan.isCompleted)onEdit(plan.id) else vm.toggle(plan) }, { onEdit(plan.id) }, completionFirst = true)
    com.nihad64.rotam.ui.routines.RoutineSlotControls(com.nihad64.rotam.RotamApp.container,plan)
   }
   item{SectionTitle("Bugünkü rutinler",Modifier.padding(top=20.dp,bottom=8.dp))}
   if(agenda.none{it.seriesId!=0L&&!goalRoutine(it)})item{Text("Bugün için rutin yok.",color=SubtleText)}
   items(agenda.filter{it.seriesId!=0L&&!goalRoutine(it)},key={"routine-${it.uid}"}){plan->
    PlanCard(plan,{if(org.json.JSONObject(plan.extraData).optBoolean("goalTracking")&&!plan.isCompleted)onEdit(plan.id)else vm.toggle(plan)},{onEdit(plan.id)},completionFirst=true)
    com.nihad64.rotam.ui.routines.RoutineSlotControls(com.nihad64.rotam.RotamApp.container,plan)
   }
   if(tomorrow.isNotEmpty()) item { SectionTitle("Yarın", Modifier.padding(top = 24.dp, bottom = 8.dp)) }
   items(tomorrow.take(if (expandTomorrow) Int.MAX_VALUE else 3), key = { "tomorrow-${it.uid}" }) { plan ->
    PlanCard(plan, { onEdit(plan.id) }, { onEdit(plan.id) }, completionFirst = true)
    com.nihad64.rotam.ui.routines.RoutineSlotControls(com.nihad64.rotam.RotamApp.container,plan)
   }
   if (tomorrow.size > 3) item {
    TextButton(onClick = { expandTomorrow = !expandTomorrow }) {
     Text(if (expandTomorrow) "Daha az göster" else "${tomorrow.size - 3} planın daha var")
    }
   }
  }
  Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)){quickAi()}
 }
 val notified by remember(notificationId){if(notificationId>0)vm.notificationPlan(notificationId) else kotlinx.coroutines.flow.flowOf(null)}.collectAsStateWithLifecycle(null)
 val cards=if(notificationId>0)listOfNotNull(notified) else state.missed
 fun closeCards(){reviewDismissed=true;onNotificationClosed()}
 var opened by remember(notificationId){mutableStateOf(false)}
 LaunchedEffect(notificationId,notified){if(notified!=null)opened=true else if(opened)closeCards()}
 if (cards.isNotEmpty() && (notificationId>0 || !reviewDismissed)) {
  androidx.compose.ui.window.Dialog(onDismissRequest={closeCards()}) {
   Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Background).verticalScroll(rememberScrollState()).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally){
    PendingPlanDeck(cards,vm,{closeCards();onPostpone(it)},heading=if(notificationId>0)"Plan hatırlatması" else null)
    TextButton(onClick={closeCards()}){Text("Daha sonra",color=Primary)}
    noticeHost?.let{host->SnackbarHost(host){data->TimedNotice(data)}}
   }
  }
 }
}

@Composable
fun RotamLogo(size: Dp = 40.dp) {
 Box(Modifier.size(size).background(Color(0xFF28222C), RoundedCornerShape(size * .28f)), contentAlignment = Alignment.Center) {
  Icon(painterResource(R.drawable.rotam_mark_vector), "Rotam", Modifier.size(size * .64f), tint = Color.Unspecified)
 }
}

/** Closing cards lasts for this foreground visit, never for the next app activation. */
@Composable internal fun rememberReviewDismissed(onResume:()->Unit):MutableState<Boolean>{
 val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
 val dismissed=remember{mutableStateOf(false)}
 val refresh by rememberUpdatedState(onResume)
 DisposableEffect(lifecycle){
  val observer=androidx.lifecycle.LifecycleEventObserver{_,event->
   if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME){dismissed.value=false;refresh()}
  }
  lifecycle.addObserver(observer);onDispose{lifecycle.removeObserver(observer)}
 }
 return dismissed
}
