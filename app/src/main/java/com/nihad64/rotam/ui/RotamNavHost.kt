package com.nihad64.rotam.ui
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.*
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import com.nihad64.rotam.*
import com.nihad64.rotam.ui.ai.*
import androidx.navigation.compose.dialog
import com.nihad64.rotam.ui.calendar.*
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.goals.*
import com.nihad64.rotam.ui.home.*
import com.nihad64.rotam.ui.newplan.*
import com.nihad64.rotam.ui.settings.*
import com.nihad64.rotam.ui.stats.*
import com.nihad64.rotam.ui.focus.*
import com.nihad64.rotam.ui.plan.*
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.launch
import java.time.LocalDate
private data class Tab(val route:String,val label:String,val icon:ImageVector)
private val tabs=listOf(Tab("home","Bugün",Icons.Outlined.Home),Tab("calendar","Takvim",Icons.Outlined.CalendarMonth),Tab("routines","Rutinler",Icons.Outlined.Layers),Tab("goals?selected={selected}","Hedefler",Icons.Outlined.TrackChanges),Tab("settings","Ayarlar",Icons.Outlined.Settings))
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun RotamRoot(launchIntent:android.content.Intent?=null){
 val settings by RotamApp.container.settings.settings.collectAsStateWithLifecycle(initialValue=com.nihad64.rotam.data.prefs.Settings())
 CompositionLocalProvider(LocalRotamSettings provides settings){RotamContent(launchIntent)}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RotamContent(launchIntent:android.content.Intent?){
 val c=RotamApp.container;val ready by c.ready.collectAsStateWithLifecycle();val error by c.startupError.collectAsStateWithLifecycle();val scope=rememberCoroutineScope()
 if(!ready){Box(Modifier.fillMaxSize().background(Background).safeDrawingPadding().padding(28.dp),contentAlignment=Alignment.Center){if(error==null)CircularProgressIndicator()else Column(verticalArrangement=Arrangement.spacedBy(20.dp)){Text(error!!);PrimaryButton("Yeniden dene",{scope.launch{runCatching{c.initialize()}}})}};return}
 var welcome by remember{mutableStateOf<Boolean?>(null)}
 var welcomeStage by rememberSaveable{mutableIntStateOf(0)}
 var welcomeBusy by remember{mutableStateOf(false)}
 var welcomeError by remember{mutableStateOf<String?>(null)}
 var privacy by remember{mutableStateOf(false)}
 LaunchedEffect(Unit){welcome=!c.settings.current().welcomeCompleted&&c.db.planDao().all().isEmpty();if(welcome==true&&c.account.account.value!=null)welcomeStage=1}
 if(welcome==null){Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()};return}
 if(welcome==true){
  fun finishWelcome(enable:Boolean){
   welcomeBusy=true;welcomeError=null
   scope.launch{try{if(enable)c.settings.setReminders(true);c.settings.completeWelcome();welcome=false
    try{c.scheduler.rescheduleAll()}catch(_:Exception){c.scheduler.reportFailure()}
   }catch(_:Exception){welcomeError="Tercihin kaydedilemedi. Yeniden deneyebilirsin."}finally{welcomeBusy=false}}
  }
  val requestNotifications=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->finishWelcome(granted)}
  val motionWelcome=rememberMotionEnabled()
  Box(Modifier.fillMaxSize().background(Background).safeDrawingPadding()){
   AnimatedContent(welcomeStage,transitionSpec={fadeIn(tween(if(motionWelcome)RotamMotion.Navigate else 0)) togetherWith fadeOut(tween(if(motionWelcome)RotamMotion.Exit else 0))},label="welcome-step"){step->
    if(step==0)com.nihad64.rotam.ui.welcome.WelcomeScreen(viewModel{SettingsViewModel(c)},onContinue={welcomeStage=1},onPrivacy={privacy=true})
    else com.nihad64.rotam.ui.welcome.ReminderWelcomeScreen(welcomeBusy,welcomeError,onEnable={
     if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(c.app,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){welcomeBusy=true;requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)}else finishWelcome(true)
    },onSkip={finishWelcome(false)})
   }
  }
  if(privacy)AlertDialog(onDismissRequest={privacy=false},title={Text("Verilerin senin kontrolünde")},text={Text("Planların cihazında saklanır. Rotam AI’ya gönderdiğin mesajlar yanıt üretmek için Google Gemini tarafından işlenir. Mevcut planlarını paylaşmak ayrıca senin tercihine bağlıdır. Cihazlar arası eşitleme, Verilerim bölümünden ayrıca onaylayarak açılabilir.")},confirmButton={TextButton(onClick={privacy=false}){Text("Anladım")}})
  return
 }
 val boundaryAccount by c.account.account.collectAsStateWithLifecycle()
 val boundarySync by c.sync.status.collectAsStateWithLifecycle()
 val accessible=remember(boundaryAccount,boundarySync){com.nihad64.rotam.security.DatasetAccess.allowed(c.app)}
 if(!accessible){
  val activity=LocalContext.current as? android.app.Activity
  var boundaryError by remember{mutableStateOf<String?>(null)}
  Column(Modifier.fillMaxSize().background(Background).safeDrawingPadding().padding(28.dp),verticalArrangement=Arrangement.Center){
   Icon(Icons.Outlined.Lock,null,tint=Accent);Text("Kayıtların hesabına bağlı",style=MaterialTheme.typography.headlineMedium)
   Text("Bu cihazdaki veriler korundu. Görmek için onları bağladığın Google hesabıyla giriş yap.",color=SubtleText)
   PrimaryButton("Bağlı hesabımla giriş yap",{if(activity!=null)scope.launch{try{c.account.signIn(activity)}catch(_:Exception){boundaryError="Google girişi tamamlanamadı. Kayıtların korundu."}}},Modifier.fillMaxWidth())
   boundaryError?.let{Text(it,color=Danger)}
  };return
 }
 val motion=rememberMotionEnabled()
 val nav=rememberNavController();val entry by nav.currentBackStackEntryAsState();val route=entry?.destination?.route
 val ai:AiViewModel=viewModel{AiViewModel(c)}
 val snackbar=remember{SnackbarHostState()};val showBar=route in tabs.map{it.route}
 val planEditor=route.orEmpty().startsWith("new?")||route.orEmpty().startsWith("edit/")
 val focusManager=LocalFocusManager.current;val keyboard=LocalSoftwareKeyboardController.current
 LaunchedEffect(route){focusManager.clearFocus();keyboard?.hide()}
 var notificationId by rememberSaveable {mutableLongStateOf(-1L)}
 LaunchedEffect(launchIntent){val id=launchIntent?.getLongExtra("planId",-1)?:-1;if(launchIntent?.data?.pathSegments?.firstOrNull()=="calendar")nav.navigate("calendar"){popUpTo("home");launchSingleTop=true} else if(id>0 && launchIntent?.data?.host in setOf("plan","reminder")){notificationId=id;launchIntent?.removeExtra("planId");nav.navigate("home"){launchSingleTop=true}} else if(id>0)nav.navigate("detail/$id")else if(launchIntent?.getBooleanExtra("newPlan",false)==true){ai.prepareEntry(false);nav.navigate("plan?date=")};launchIntent?.data=null;launchIntent?.removeExtra("planId");launchIntent?.removeExtra("newPlan")}
 LaunchedEffect(Unit){
  var display:kotlinx.coroutines.Job?=null
  for(n in c.notices){
   display?.cancel()
   display=launch{
    val result=snackbar.showSnackbar(n.text,if(n.undo!=null)"Geri al"else null,withDismissAction=true,duration=SnackbarDuration.Indefinite)
    if(result==SnackbarResult.ActionPerformed)scope.launch{
     try{n.undo?.invoke()}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){snackbar.showSnackbar(e.message?:"İşlem geri alınamadı. Güncel kayıtların korundu.",withDismissAction=true,duration=SnackbarDuration.Indefinite)}
    }
   }
  }
 }
 fun manual(date:LocalDate?=null){nav.navigate("new?date=${date?:""}&copy=-1")}
 fun new(date:LocalDate?=null){ai.prepareEntry(false);nav.navigate("plan?date=${date?:""}")}
 Scaffold(containerColor=Background,contentWindowInsets=WindowInsets.safeDrawing,
  snackbarHost={SnackbarHost(snackbar,modifier=Modifier.padding(bottom=when{planEditor->80.dp;route.orEmpty().startsWith("plan?")->112.dp;else->0.dp})){data->TimedNotice(data)}},bottomBar={if(showBar)Column{HorizontalDivider(color=Outline);Row(Modifier.fillMaxWidth().background(Background).navigationBarsPadding().padding(vertical=5.dp)){
   tabs.forEach{t->val selected=t.route==route;Column(Modifier.weight(1f).semantics{contentDescription="Sekme: ${t.label}"}.clip(RoundedCornerShape(16.dp)).clickable{nav.navigate(if(t.label=="Hedefler")"goals?selected=" else t.route){popUpTo(nav.graph.findStartDestination().id){saveState=false};launchSingleTop=true;restoreState=false}}.padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(t.icon,t.label,tint=if(selected)Accent else SubtleText,modifier=Modifier.size(25.dp));Text(t.label,style=MaterialTheme.typography.labelSmall,color=if(selected)Primary else SubtleText,modifier=Modifier.padding(top=5.dp))}}
  }}}){padding->
  NavHost(nav,startDestination="home",modifier=Modifier.padding(padding).consumeWindowInsets(padding),enterTransition={fadeIn(tween(if(motion)RotamMotion.Navigate else 0))+slideInHorizontally(tween(if(motion)RotamMotion.Navigate else 0)){it/14}},exitTransition={fadeOut(tween(if(motion)RotamMotion.Exit else 0))},popEnterTransition={fadeIn(tween(if(motion)RotamMotion.Replace else 0))},popExitTransition={fadeOut(tween(if(motion)RotamMotion.Exit else 0))+slideOutHorizontally(tween(if(motion)RotamMotion.Exit else 0)){it/14}}){
   composable("home"){HomeScreen(viewModel{HomeViewModel(c)},{new()},{nav.navigate("detail/$it")},{nav.navigate("focus/$it")},{nav.navigate("search")},{nav.navigate("stats")},onPostpone={nav.navigate("postpone/$it")},notificationId=notificationId,onNotificationClosed={notificationId=-1L},noticeHost=snackbar,onGoal={nav.navigate("goals?selected=${it.orEmpty()}")},quickAi={QuickAiBar(ai){nav.navigate("plan?date=")}},onNotificationHealth={nav.navigate("notification-health")})}
   composable("calendar"){val vm:CalendarViewModel=viewModel{CalendarViewModel(c)}
    LaunchedEffect(vm,launchIntent){val intent=launchIntent
     intent?.getStringExtra("widgetDate")?.let{raw->runCatching{LocalDate.parse(raw)}.getOrNull()?.let(vm::selectFromWidget);intent.removeExtra("widgetDate")}
    }
    CalendarScreen(vm,{new(vm.state.value.selected)},{nav.navigate("detail/$it")},onProgress={nav.navigate("stats")})}
   composable("routines"){com.nihad64.rotam.ui.routines.RoutinesScreen(c,onNew={ai.prepareEntry(true);nav.navigate("routine-ai")},onEdit={nav.navigate("detail/$it")},onGoals={nav.navigate("goals?selected=${it.orEmpty()}")})}
   composable("routine-ai"){
    LaunchedEffect(Unit){ai.routineMode.value=true}
    AiScreen(ai,onManual={nav.navigate("routine-create")},onBack={nav.popBackStack()})
   }
   composable("routine-create"){
    NewPlanScreen(viewModel{NewPlanViewModel(c,routine=true)},{nav.popBackStack()})
   }
   composable("plan?date={date}&edit={edit}",arguments=listOf(navArgument("date"){defaultValue=""},navArgument("edit"){type=NavType.LongType;defaultValue=-1L})){e->
    val d=e.arguments?.getString("date")?.let{runCatching{LocalDate.parse(it)}.getOrNull()}
    val edit=e.arguments?.getLong("edit")?.takeIf{it>0}
    LaunchedEffect(d,edit){ai.routineMode.value=false;ai.setPlanningDate(d);ai.setEditingPlan(edit)}
    AiScreen(ai,onManual={nav.popBackStack();manual(d)},onBack={nav.popBackStack()})
   }
   composable("goals?selected={selected}",arguments=listOf(navArgument("selected"){defaultValue=""})){e->GoalsScreen(viewModel{GoalsViewModel(c)},onBack={nav.popBackStack()},onLink={id,routine->nav.navigate("goal-entry/$id/$routine")},onPlan={id->nav.navigate("detail/$id")},initialGoal=e.arguments?.getString("selected")?.takeIf{it.isNotBlank()})}
   composable("goal-entry/{goal}/{routine}",arguments=listOf(navArgument("goal"){type=NavType.LongType},navArgument("routine"){type=NavType.BoolType})){e->
    NewPlanScreen(viewModel{NewPlanViewModel(c,routine=e.arguments!!.getBoolean("routine"),goalId=e.arguments!!.getLong("goal"))},{nav.popBackStack()})
   }
   composable("settings"){SettingsScreen(viewModel{SettingsViewModel(c)},onStats={nav.navigate("stats")},onSearch={nav.navigate("search")})}
   composable("notification-health"){com.nihad64.rotam.ui.settings.NotificationHealthScreen(viewModel{SettingsViewModel(c)},onBack={nav.popBackStack()})}
   composable("stats"){StatsScreen(viewModel{StatsViewModel(c)},onBack={nav.popBackStack()},onPlan={nav.navigate("detail/$it")})}
   composable("search"){SearchScreen(c,{nav.popBackStack()},{nav.navigate("detail/$it")},onAsk={question->ai.prepareEntry(false);ai.setInput(question);nav.navigate("plan?date=");ai.send(question)})}
   composable("new?date={date}&copy={copy}",arguments=listOf(navArgument("date"){defaultValue=""},navArgument("copy"){type=NavType.LongType;defaultValue=-1L})){e->val d=e.arguments?.getString("date")?.let{runCatching{LocalDate.parse(it)}.getOrNull()};val id=e.arguments?.getLong("copy")?.takeIf{it>0};NewPlanScreen(viewModel{NewPlanViewModel(c,d,copyId=id)},{nav.popBackStack()})}
   composable("edit/{id}",arguments=listOf(navArgument("id"){type=NavType.LongType})){e->NewPlanScreen(viewModel{NewPlanViewModel(c,editId=e.arguments!!.getLong("id"))},{nav.popBackStack()},{id->nav.navigate("new?date=&copy=$id")})}
   composable("detail/{id}",arguments=listOf(navArgument("id"){type=NavType.LongType})){e->
    val id=e.arguments!!.getLong("id")
    PlanDetailScreen(viewModel{PlanDetailViewModel(c,id)},{nav.popBackStack()},{nav.navigate("edit/$id")},{nav.navigate("focus/$id")},{nav.navigate("postpone/$id")},{ai.prepareEntry(false);nav.navigate("plan?date=&edit=$id")})
   }
   dialog("postpone/{id}",arguments=listOf(navArgument("id"){type=NavType.LongType})){e->
    val vm:PlanDetailViewModel=viewModel{PlanDetailViewModel(c,e.arguments!!.getLong("id"))};val p by vm.plan.collectAsStateWithLifecycle();val busy by vm.busy.collectAsStateWithLifecycle();val error by vm.error.collectAsStateWithLifecycle();val saved by vm.saved.collectAsStateWithLifecycle();LaunchedEffect(saved){if(saved)nav.popBackStack()};p?.let{plan->com.nihad64.rotam.ui.components.PostponeChooser(plan.title,busy,error,untimed=plan.startTime==null&&plan.endTime==null,onDismiss={nav.popBackStack()}){day,time->vm.postpone(day,time,com.nihad64.rotam.data.model.EditScope.THIS)}}
   }
   composable("focus/{id}",arguments=listOf(navArgument("id"){type=NavType.LongType})){e->FocusScreen(viewModel{FocusViewModel(c,e.arguments!!.getLong("id"))},{nav.popBackStack()})}
  }
 }
}
