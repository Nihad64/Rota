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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.R
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.PlanTime
import com.nihad64.rotam.ui.TrFormat
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.theme.*
import java.util.Locale
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun HomeScreen(vm:HomeViewModel,onNewPlan:()->Unit,onEdit:(Long)->Unit,onFocus:(Long)->Unit,onSearch:()->Unit,onStats:()->Unit,onSettings:()->Unit,onPostpone:(Long)->Unit={onEdit(it)}){
 val s by vm.state.collectAsStateWithLifecycle();var reviewDismissed by remember{mutableStateOf(false)};var expandTomorrow by remember{mutableStateOf(false)}
 LazyColumn(Modifier.fillMaxSize().testTag("home-list"),contentPadding=PaddingValues(start=24.dp,end=24.dp,top=18.dp,bottom=32.dp),verticalArrangement=Arrangement.spacedBy(24.dp)){
  item{Row(verticalAlignment=Alignment.CenterVertically){Icon(painterResource(R.drawable.rotam_mark_vector),"Rotam",Modifier.width(30.dp).height(34.dp),tint=Color.Unspecified);Text("rotam",fontSize=25.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(start=8.dp).weight(1f));IconButton(onClick=onSearch){Icon(Icons.Outlined.Search,"Planlarda ara",tint=SubtleText)}}}
  item {
   Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
    Text("${TrFormat.dayName(s.today)}, ${TrFormat.dayMonth(s.today)}".uppercase(Locale.forLanguageTag("tr")),color=SubtleText,letterSpacing=2.sp,style=MaterialTheme.typography.labelMedium)
    Text("Bugün,\nsenin ritmin.",fontSize=36.sp,lineHeight=40.sp,letterSpacing=(-1.2).sp,fontWeight=FontWeight.SemiBold)
    if(s.total>0) {
     Row(Modifier.fillMaxWidth().clickable(onClick=onStats).heightIn(min=48.dp).padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
      Text("${s.done} / ${s.total} tamamlandı",color=SubtleText,modifier=Modifier.weight(1f))
      Icon(Icons.Outlined.BarChart,"İstatistikler",tint=SubtleText,modifier=Modifier.size(20.dp))
     }
     SegmentedProgress(s.done,s.total)
    }
   }
  }
  item{Column{Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart=32.dp,topEnd=32.dp,bottomStart=32.dp,bottomEnd=70.dp)).background(Brush.linearGradient(listOf(HeroSurface,Surface))).padding(26.dp),verticalArrangement=Arrangement.spacedBy(18.dp)){
   Row(verticalAlignment=Alignment.CenterVertically){Diamond();Spacer(Modifier.width(10.dp));Text("BİRLİKTE PLANLAYALIM",color=SubtleText,style=MaterialTheme.typography.labelMedium)}
   Text("Planını yaz veya söyle.",color=Primary,style=MaterialTheme.typography.headlineMedium)
   Text("Yaz veya söyle. Eklenmeden önce sen onayla.",color=SubtleText,style=MaterialTheme.typography.bodyMedium)
   PrimaryButton("Plan ekle",onNewPlan,icon=Icons.Outlined.ArrowForward)
  }
  if(s.activeId!=null)TextButton(onClick={onFocus(s.activeId!!)}){Text("Açık odak oturumuna dön")}

  }}
  item{SectionTitle("Bugün")}
  if(s.missed.isNotEmpty())item{TextButton(onClick={reviewDismissed=false}){Text("Yanıtını bekleyen ${s.missed.size} plan",color=Accent)}}
  val visible=s.todayPlans.filter{!it.isCompleted&&!it.isSkipped&&!s.missed.any{m->m.uid==it.uid}}
  val timed=visible.filter{it.startTime!=null||it.endTime!=null}
  items(timed,key={it.uid}){p->Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
   val start=PlanTime.start(p);val end=PlanTime.end(p)
   val target=if(start!=null&&start>s.now)start else end?.takeIf{it>s.now}
   if(target!=null){val minutes=java.time.Duration.between(s.now,target).toMinutes().coerceAtLeast(0);Text((if(target==start)"Başlamasına "else "Bitmesine ")+(if(minutes>=60)"${minutes/60} sa ${minutes%60} dk"else "$minutes dk"),color=Accent,style=MaterialTheme.typography.labelMedium)}
   PlanCard(p,{vm.toggle(p)},{onEdit(p.id)})
  }}
  val untimed=visible.filter{it.startTime==null&&it.endTime==null}
  if(untimed.isNotEmpty())item{Text("BUGÜN İÇİNDE",style=MaterialTheme.typography.labelSmall,color=SubtleText,letterSpacing=1.5.sp)}
  items(untimed,key={it.uid}){p->PlanCard(p,{vm.toggle(p)},{onEdit(p.id)})}
  item{SectionTitle("Yarın")}
  if(s.tomorrowPlans.isEmpty())item{Text("Yarın için henüz plan yok.",color=SubtleText)}
  items(s.tomorrowPlans.take(if(expandTomorrow)Int.MAX_VALUE else 3),key={"tomorrow-${it.uid}"}){p->PlanCard(p,{onEdit(p.id)},{onEdit(p.id)})}
  if(s.tomorrowPlans.size>3)item{TextButton(onClick={expandTomorrow=!expandTomorrow}){Text(if(expandTomorrow)"Daha az göster"else "${s.tomorrowPlans.size-3} planın daha var",color=Accent)}}

 }
 if(s.missed.isNotEmpty()&&!reviewDismissed)ModalBottomSheet(onDismissRequest={reviewDismissed=true},containerColor=Surface,contentColor=Primary){Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)){
  PendingPlanDeck(s.missed,vm,{reviewDismissed=true;onPostpone(it)})
  TextButton(onClick={reviewDismissed=true}){Text("Daha sonra",color=Accent)}
 }}
}
@Composable fun RotamLogo(size:Dp=40.dp) { Icon(painterResource(R.drawable.rotam_mark_vector),"Rotam",Modifier.size(size),tint=Color.Unspecified) }
