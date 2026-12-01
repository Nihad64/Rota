package com.nihad64.rotam.ui.goals

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.AppContainer
import com.nihad64.rotam.data.repository.*
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

@Composable fun FeaturedGoal(c:AppContainer,onGoal:(String?)->Unit,onPlan:(Long)->Unit){
 val workspace by remember(c){combine(c.goalRepo.observeAll(),c.goalLedger.observe(),c.planRepo.observeAll()){g,r,p->GoalWorkspace(g,r,p)}}.collectAsStateWithLifecycle<GoalWorkspace?>(null)
 val w=workspace?:return;val goals=w.goals;val rows=w.records;val plans=w.plans
 val prefs=remember(c){c.app.getSharedPreferences("featured_goal",0)}
 var selected by remember{mutableStateOf(prefs.getString("uid",null))};var choosing by remember{mutableStateOf(false)}
 val active=remember(goals){goals.filter{GoalGraph.available(it,goals)}.sortedWith(compareByDescending<Goal>{GoalTracking.details(it).optBoolean("focus")}.thenBy{it.uid})}
 val goal=active.firstOrNull{it.uid==selected}?:active.firstOrNull()
 if(goal==null){Surface(shape=RoundedCornerShape(22.dp),color=RouteSurface){Column(Modifier.fillMaxWidth().padding(24.dp)){Text("Ulaşmak istediğin ne var?",style=MaterialTheme.typography.titleLarge);TextButton(onClick={onGoal(null)}){Text("Hedef ekle")}}};return}
 key(goal.uid){FeaturedGoalContent(c,goal,goals,rows,plans,{onGoal(goal.uid)},{choosing=true},onPlan)}
 if(choosing)AlertDialog(onDismissRequest={choosing=false},title={Text("Öne çıkan hedef")},text={Column(Modifier.verticalScroll(rememberScrollState())){active.forEach{g->TextButton(onClick={selected=g.uid;prefs.edit().putString("uid",g.uid).apply();choosing=false}){Text(g.title)}}}},confirmButton={TextButton(onClick={choosing=false}){Text("Kapat")}})
}
@Composable private fun FeaturedGoalContent(c:AppContainer,g:Goal,goals:List<Goal>,rows:List<GoalRecord>,plans:List<Plan>,onGoal:()->Unit,onChoose:()->Unit,onPlan:(Long)->Unit){
 val gt=GoalTracking;val d=remember(g){gt.details(g)}
 val current=remember(g,rows,plans){gt.progress(g,rows,plans)};val target=remember(g,rows){gt.target(g,rows)}
 val measured=target>0 && !(gt.mode(g)=="steps"&&GoalGraph.children(g,goals).isNotEmpty())
 val ratio=if(measured)(current/target).toFloat().coerceIn(0f,1f)else 0f
 val largeText=LocalDensity.current.fontScale>1.2f
 val ringSize=(96f+80f*(LocalDensity.current.fontScale-1f).coerceAtLeast(0f)).dp
 val motion=rememberMotionEnabled();val animated=remember{Animatable(ratio)};var completedPulse by remember{mutableStateOf(false)}
 LaunchedEffect(ratio){val before=animated.value;completedPulse=false;animated.animateTo(ratio,tween(if(motion)450 else 0,easing=FastOutSlowInEasing));if(before<1&&ratio==1f&&motion){completedPulse=true;kotlinx.coroutines.delay(450);completedPulse=false}}
 val prefix=if(gt.mode(g)=="regular")when(g.period){"daily"->"Bugün ";"weekly"->"Bu hafta ";"monthly"->"Bu ay ";"yearly"->"Bu yıl ";else->""}else""
 val summary=prefix+if(!measured&&gt.mode(g)=="steps")if(target==0.0)"İlk adım bekliyor"else"${gt.number(current)} / ${gt.number(target)} adım"else gt.summary(g,rows,plans)
 val next=remember(g,rows){if(gt.mode(g)=="steps")GoalGraph.next(g,rows)else null};val day=LocalDate.now().toString()
 val linked=plans.firstOrNull{!it.isDeleted&&GoalGraph.linked(it,g)&&(if(next!=null)org.json.JSONObject(it.extraData).optString("goalStepUid")==next.uid else it.date==day)}
 var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)};var measuring by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope();val title=linked?.title?:next?.let{gt.fields(it).optString("title")}?:d.optString("nextTitle").ifBlank{g.title}
 Column(verticalArrangement=Arrangement.spacedBy(14.dp)){
  Surface(shape=RoundedCornerShape(22.dp),color=RouteSurface,modifier=Modifier.testTag("featured-goal")){
   Box(Modifier.fillMaxWidth().background(if(Appearance.night)Brush.linearGradient(listOf(RouteSurface,RouteSurface))else Brush.linearGradient(listOf(Color(0xFFF2D3B8),Color(0xFFF6DEC8),Color(0xFFFAEFE4))))){
    GoalRoute(animated.value,completedPulse,Modifier.align(Alignment.BottomEnd).fillMaxWidth(if(largeText).38f else .48f).height(180.dp).offset(y=20.dp))
    Column(Modifier.fillMaxWidth().padding(16.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){Text("Öne çıkan hedef",Modifier.weight(1f),style=MaterialTheme.typography.labelLarge);IconButton(onClick=onChoose){Icon(Icons.Outlined.UnfoldMore,"Öne çıkan hedefi değiştir")};IconButton(onClick=onGoal){Icon(Icons.Outlined.NorthEast,"Hedef ayrıntısını aç")}}
     Text(g.title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.fillMaxWidth(.7f).padding(bottom=8.dp))
     if(measured)Box(Modifier.size(ringSize),contentAlignment=Alignment.Center){
      GoalRing(animated.value,Modifier.matchParentSize())
      Column(Modifier.padding(12.dp).testTag("featured-goal-progress").semantics{contentDescription=summary},horizontalAlignment=Alignment.CenterHorizontally){
       BoxWithConstraints(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
        val a=gt.number(current);val b=gt.number(target)
        val style=MaterialTheme.typography.titleSmall;val measurer=androidx.compose.ui.text.rememberTextMeasurer();val fits=measurer.measure("$a / $b",style=style,maxLines=1).size.width<=constraints.maxWidth
        Text(if(fits)"$a / $b"else"$a /\n$b",style=MaterialTheme.typography.titleSmall,textAlign=androidx.compose.ui.text.style.TextAlign.Center,softWrap=false)
       }
       Text(if(gt.mode(g)=="steps")"adım"else gt.unit(g),style=MaterialTheme.typography.labelMedium)
      }
     }else Text(summary,style=MaterialTheme.typography.titleMedium,modifier=Modifier.fillMaxWidth(.55f))
     if(measured&&ratio>=1f)Text("Hedef tamamlandı",style=MaterialTheme.typography.labelMedium,modifier=Modifier.testTag("featured-goal-progress"))
    }
   }
  }
  Surface(shape=RoundedCornerShape(18.dp),color=Surface,border=BorderStroke(1.dp,Outline)){
   BoxWithConstraints(Modifier.fillMaxWidth().padding(14.dp)){
    val stacked=maxWidth<280.dp||LocalDensity.current.fontScale>1.2f
    @Composable fun info(modifier:Modifier){Column(modifier,verticalArrangement=Arrangement.spacedBy(3.dp)){
     Text("Sıradaki adım",style=MaterialTheme.typography.labelSmall,color=SubtleText)
     Text(if(gt.mode(g)=="steps"&&next==null)if(target==0.0)"İlk adımını belirle"else"Adımlar tamamlandı"else title,style=MaterialTheme.typography.titleSmall)
     if(linked!=null&&org.json.JSONObject(linked.extraData).optBoolean("goalTracking"))Text("${gt.number(GoalGraph.amount(linked,g,rows))} / ${gt.number(org.json.JSONObject(linked.extraData).optDouble("goalTarget",1.0))} ${GoalGraph.planUnit(linked,g)}",style=MaterialTheme.typography.bodySmall,color=SubtleText)
    }}
    @Composable fun action(){
     if(linked!=null){val amount=!linked.isCompleted&&org.json.JSONObject(linked.extraData).optBoolean("goalTracking")&&next==null&&gt.mode(g)!="steps"&&gt.unit(g)!="oturum"
      FilledTonalButton(onClick={if(amount)measuring=true else onPlan(linked.id)}){Text(if(amount)"${gt.unit(g).replaceFirstChar{it.uppercase()}} kaydet"else"Planı aç",softWrap=false)}
     }else if(gt.mode(g)=="legacy"||gt.mode(g)=="steps"&&next==null){TextButton(onClick=onGoal){Text(if(target==0.0)"İlk adımı ekle"else"Hedefi aç")}}
     else TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{val p=c.goalLedger.schedule(g,next,title,if(next!=null)1.0 else d.optDouble("planTarget",1.0));onPlan(p.id)}catch(e:Exception){error=e.message}finally{busy=false}}}){Text("Bugün’e ekle")}
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
     if(stacked){info(Modifier.fillMaxWidth());action()}
     else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){Icon(Icons.Outlined.MenuBook,null,Modifier.size(24.dp),tint=Accent);info(Modifier.weight(1f));action()}
     error?.let{Text(it,color=Danger)}
    }
   }
  }
 }
 if(measuring&&linked!=null)GoalMeasureDialog(c,linked,onDismiss={measuring=false})
}
@Composable private fun GoalRing(value:Float,modifier:Modifier=Modifier.size(136.dp)){val accent=Accent;val track=Primary.copy(alpha=.13f);Canvas(modifier.padding(4.dp).semantics{progressBarRangeInfo=ProgressBarRangeInfo(value,0f..1f)}){drawCircle(track,style=Stroke(7.dp.toPx()));drawArc(accent,-90f,360f*value,false,style=Stroke(7.dp.toPx(),cap=StrokeCap.Round))}}
/** Geometry follows route_illustration; the fill advances along the curved centreline. */
@Composable fun GoalRoute(value:Float,pulse:Boolean,modifier:Modifier=Modifier){val accent=Accent;Canvas(modifier){
 val sx=size.width/144;val sy=size.height/108
 fun path(a:Float,b:Float,c:Float,d:Float,e:Float,f:Float,h:Float,i:Float,j:Float,k:Float,l:Float,m:Float,n:Float,o:Float,p:Float,q:Float,r:Float,s:Float,t:Float,u:Float)=Path().apply{moveTo(a*sx,b*sy);cubicTo(c*sx,d*sy,e*sx,f*sy,h*sx,i*sy);cubicTo(j*sx,k*sy,l*sx,m*sy,n*sx,o*sy);cubicTo(p*sx,q*sy,r*sx,s*sy,t*sx,u*sy)}
 val a=path(-5f,111f,23f,99f,64f,85f,69f,69f,75f,51f,45f,43f,55f,31f,64f,21f,96f,18f,123f,12f)
 val b=path(22f,111f,50f,100f,83f,85f,89f,67f,95f,49f,67f,42f,74f,31f,81f,22f,107f,17f,123f,12f)
 val center=path(8.5f,111f,36.5f,99.5f,73.5f,85f,79f,68f,85f,50f,56f,42.5f,64.5f,31f,72.5f,21.5f,101.5f,17.5f,123f,12f)
 drawPath(a,accent.copy(alpha=.3f),style=Stroke(1.5.dp.toPx()));drawPath(b,accent.copy(alpha=.3f),style=Stroke(1.3.dp.toPx()))
 val measure=PathMeasure();measure.setPath(center,false);val distance=measure.length*value;val filled=Path();measure.getSegment(0f,distance,filled,true)
 val ribbon=Path().apply{moveTo(-5*sx,111*sy);cubicTo(23*sx,99*sy,64*sx,85*sy,69*sx,69*sy);cubicTo(75*sx,51*sy,45*sx,43*sy,55*sx,31*sy);cubicTo(64*sx,21*sy,96*sx,18*sy,123*sx,12*sy);cubicTo(107*sx,17*sy,81*sx,22*sy,74*sx,31*sy);cubicTo(67*sx,42*sy,95*sx,49*sy,89*sx,67*sy);cubicTo(83*sx,85*sy,50*sx,100*sy,22*sx,111*sy);close()}
 drawPath(ribbon,accent.copy(alpha=.055f))
 clipPath(ribbon){drawPath(filled,accent.copy(alpha=.38f),style=Stroke(35.dp.toPx(),cap=StrokeCap.Butt))}
 val point=measure.getPosition(distance)
 if(value>0){
  val radius=8.dp.toPx();val tip=point;val cy=tip.y-radius*1.5f
  val pin=Path().apply{moveTo(tip.x,tip.y);cubicTo(tip.x-radius*.5f,tip.y-radius*.7f,tip.x-radius,cy+radius*.5f,tip.x-radius,cy);cubicTo(tip.x-radius,cy-radius*1.3f,tip.x+radius,cy-radius*1.3f,tip.x+radius,cy);cubicTo(tip.x+radius,cy+radius*.5f,tip.x+radius*.5f,tip.y-radius*.7f,tip.x,tip.y);close()}
  drawCircle(accent.copy(alpha=.12f),radius*1.6f,Offset(tip.x,cy));drawPath(pin,accent);drawCircle(Color(0xFFFFF5E8),radius*.32f,Offset(tip.x,cy-radius*.1f))
 }
 drawCircle(accent.copy(alpha=if(pulse).25f else .12f),(if(pulse)10 else 7).dp.toPx(),Offset(123*sx,12*sy));drawCircle(accent,3.dp.toPx(),Offset(123*sx,12*sy))
}}
