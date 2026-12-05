package com.nihad64.rotam.ui.home
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.nihad64.rotam.ui.TrFormat
import kotlin.math.abs
import com.nihad64.rotam.domain.usecase.ReviewGesture as Gesture
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.data.model.categoryLabel
import com.nihad64.rotam.domain.usecase.PlanOutcome
import com.nihad64.rotam.domain.usecase.PlanTime
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.newplan.RotamField
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable fun PendingPlanDeck(plans:List<Plan>,vm:HomeViewModel,onPostpone:((Long)->Unit)?=null,topPadding:Dp=0.dp,heading:String?=null){
 val busy by vm.reporting.collectAsStateWithLifecycle()
 val error by vm.outcomeError.collectAsStateWithLifecycle()
 val p=plans.firstOrNull()?:return
 val motion=rememberMotionEnabled()
 Column(Modifier.fillMaxWidth().padding(top=topPadding),horizontalAlignment=Alignment.CenterHorizontally){
  Text(heading?:"Gününe bir göz atalım",style=MaterialTheme.typography.titleLarge,color=Primary)
  Text("Yanıtını bekleyen ${plans.size} plan",style=MaterialTheme.typography.bodyMedium,color=SubtleText)
  Box(Modifier.fillMaxWidth().padding(top=24.dp,bottom=26.dp)){
   for(i in minOf(2,plans.lastIndex) downTo 1){
    Surface(Modifier.matchParentSize().graphicsLayer{rotationZ=if(i==1)-2.8f else 3f;translationY=i*7.dp.toPx();scaleX=1f-i*.018f},shape=RoundedCornerShape(24.dp),color=if(i==1)SurfaceVariant else HeroSurface,shadowElevation=2.dp){}
   }
   key(p.uid){PendingCard(p,busy,error,motion,{status,a,t->vm.report(p,status,a,t)},onPostpone,{date,time->vm.postpone(p,date,time)},{vm.delete(p)})}
  }
  error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
 }
}
@Composable internal fun PendingCard(p:Plan,busy:Boolean,error:String?,motion:Boolean,onReport:(PlanOutcome.Status,Double?,Double?)->Unit,onPostpone:((Long)->Unit)?,onMoveDate:(LocalDate,String?)->Unit,onDelete:()->Unit){
 var deleting by remember{mutableStateOf(false)};val sfx=rememberSfx()
 var direction by remember{mutableStateOf<Gesture.Direction?>(null)}
 var raw by remember{mutableStateOf(Offset.Zero)}
 var partial by remember{mutableStateOf(false)}
 var measure by remember{mutableStateOf(false)}
 val goalRows by com.nihad64.rotam.RotamApp.container.goalRepo.observeAll().collectAsStateWithLifecycle(emptyList())
 var postponing by remember{mutableStateOf(false)}
 var amount by remember{mutableStateOf("")};var target by remember{mutableStateOf("")}
 var menu by remember{mutableStateOf(false)}
 var drag by remember{mutableStateOf(Offset.Zero)}
 var exiting by remember{mutableStateOf(false)}
 var settling by remember{mutableStateOf<Job?>(null)}
 val scope=rememberCoroutineScope()
 val density=LocalDensity.current.density
 val threshold=92*density
 val down=direction==Gesture.Direction.DOWN
 val progress=if(exiting && down) 1f else ((if(down)raw.y else abs(raw.x))/threshold).coerceIn(0f,1f)
 val right=drag.x>=0
 val shade=if(down)ReviewDelete else if(right)ReviewYes else Danger
 val label=if(down)"Sil" else if(right)"Yaptım" else "Yapmadım"
 fun reset(){
  settling?.cancel()
  val start=drag;val startRaw=raw
  settling=scope.launch{Animatable(1f).animateTo(0f,tween(if(motion)170 else 0)){drag=start*value;raw=startRaw*value};drag=Offset.Zero;raw=Offset.Zero;direction=null;exiting=false}
 }
 fun commit(remove:Boolean,complete:Boolean){
  if(busy||exiting)return
  val goal=goalRows.firstOrNull{it.id==p.goalId}
  if(!remove&&complete&&org.json.JSONObject(p.extraData).optBoolean("goalTracking")&&goal!=null&&!org.json.JSONObject(p.extraData).has("goalStepUid")&&com.nihad64.rotam.data.repository.GoalGraph.planUnit(p,goal)!="oturum"){measure=true;reset();return}
  if(remove){deleting=true;reset();return}
  exiting=true
  val start=drag
  val end=if(remove)Offset(0f,threshold*1.2f) else Offset((if(complete)1 else -1)*threshold*1.05f,drag.y*.15f)
  scope.launch{
   Animatable(0f).animateTo(1f,tween(if(motion)170 else 0)){drag=start+(end-start)*value}
   if(remove)onDelete() else onReport(if(complete)PlanOutcome.Status.COMPLETED else PlanOutcome.Status.NOT_DONE,null,null)
  }
 }
 fun finish(){
  if(busy||exiting)return
  if(!Gesture.commits(direction,raw.x/density,raw.y/density)){reset();return}
  commit(direction==Gesture.Direction.DOWN,direction==Gesture.Direction.RIGHT)
 }
 val collapse by animateFloatAsState(if(exiting&&down)1f else 0f,tween(if(motion)170 else 0),label="discard")
 LaunchedEffect(error,busy){if(!busy&&error!=null)reset()}
 Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)),contentAlignment=Alignment.BottomCenter){
  Surface(Modifier.fillMaxWidth().testTag("pending-plan-card").graphicsLayer{
   translationX=drag.x;translationY=drag.y
   rotationZ=if(motion)(drag.x/threshold*3).coerceIn(-4f,4f) else 0f
   scaleX=1f;scaleY=1f
   transformOrigin=TransformOrigin(.5f,1f)
  }.pointerInput(p.uid,busy){if(!busy)detectDragGestures(onDragStart={settling?.cancel();raw=drag;if(drag.getDistance()<2f)direction=null},onDragCancel={if(!exiting)reset()},onDragEnd={finish()}){change,delta->
   change.consume()
   if(!exiting){raw+=delta;if(direction==null)direction=Gesture.direction(raw.x/density,raw.y/density);val distance=Gesture.travel(direction,raw.x/density,raw.y/density);val t=(if(distance<=48f)distance else 48f+24f*(1f-kotlin.math.exp(-(distance-48f)/48f)))*density;drag=when(direction){Gesture.Direction.RIGHT->Offset(t,0f);Gesture.Direction.LEFT->Offset(-t,0f);Gesture.Direction.DOWN->Offset(0f,t);else->Offset.Zero}}
  }},shape=RoundedCornerShape(28.dp),color=Surface,border=BorderStroke(1.dp,Outline.copy(alpha=.6f)),shadowElevation=8.dp){
   Box(Modifier.fillMaxWidth().heightIn(min=224.dp)){
    if(progress>0f)Canvas(Modifier.matchParentSize()){
     val radius=size.maxDimension*(.5f+.9f*progress)
     val center=if(down)Offset(size.width/2,size.height) else Offset(if(right)size.width else 0f,size.height*.5f)
     drawRect(Brush.radialGradient(listOf(shade.copy(alpha=(if(Appearance.night).35f else .55f)*progress),shade.copy(alpha=(if(Appearance.night).18f else .27f)*progress),Color.Transparent),center,radius))
    }
    Column(Modifier.padding(20.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){
      Text(TrFormat.dayMonth(LocalDate.parse(p.date))+" · "+PlanTime.label(p),Modifier.weight(1f),style=MaterialTheme.typography.labelMedium,color=SubtleText)
      Box{
       IconButton(onClick={menu=true},enabled=!busy&&!exiting){Icon(Icons.Outlined.MoreHoriz,"Kart seçenekleri")}
       DropdownMenu(menu,{menu=false}){
        listOf("Yaptım","Yapmadım","Kısmen yaptım","Sil").forEachIndexed{index,text->
         DropdownMenuItem(text={Text(text)},onClick={menu=false;when(index){0->commit(false,true);1->commit(false,false);2->{val goal=goalRows.firstOrNull{it.id==p.goalId};if(org.json.JSONObject(p.extraData).optBoolean("goalTracking")&&goal!=null&&!org.json.JSONObject(p.extraData).has("goalStepUid")&&com.nihad64.rotam.data.repository.GoalGraph.planUnit(p,goal)!="oturum")measure=true else partial=true};else->commit(true,false)}})
        }
       }
      }
     }
     Text(p.categoryLabel,style=MaterialTheme.typography.labelMedium,color=Accent)
     Spacer(Modifier.height(8.dp))
     Text(p.title,style=MaterialTheme.typography.headlineMedium)
     Spacer(Modifier.height(20.dp))
     BoxWithConstraints(Modifier.fillMaxWidth()){
      val stacked=maxWidth<330.dp||LocalDensity.current.fontScale>1.2f
      @Composable fun no(modifier:Modifier){OutlinedButton(onClick={commit(false,false)},enabled=!busy&&!exiting,modifier=modifier.heightIn(min=48.dp)){Text("Yapmadım",softWrap=false)}}
      @Composable fun yes(modifier:Modifier){Button(onClick={commit(false,true)},enabled=!busy&&!exiting,modifier=modifier.heightIn(min=48.dp)){Text("Yaptım",softWrap=false)}}
      if(stacked)Column(verticalArrangement=Arrangement.spacedBy(10.dp)){no(Modifier.fillMaxWidth());yes(Modifier.fillMaxWidth())}else Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){no(Modifier.weight(1f));yes(Modifier.weight(1f))}
     }
     Row(verticalAlignment=Alignment.CenterVertically){
      TextButton(onClick={postponing=true},enabled=!busy&&!exiting){Icon(Icons.Outlined.Schedule,null);Spacer(Modifier.width(6.dp));Text("Ertele")}
      Spacer(Modifier.weight(1f))

     }
    }
   }
  }
  if(progress>0f)Row(Modifier.align(Alignment.TopCenter).padding(top=12.dp).graphicsLayer{alpha=progress}.background(shade,RoundedCornerShape(22.dp)).padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
   val ink=if(Appearance.night)ActionInk else Color.White
   Icon(if(down)Icons.Outlined.DeleteOutline else if(right)Icons.Outlined.CheckCircle else Icons.Outlined.Cancel,null,Modifier.size(22.dp),tint=ink)
   Text(label,color=ink,style=MaterialTheme.typography.labelLarge,softWrap=false)
  }
 }
 if(deleting)AlertDialog(onDismissRequest={deleting=false;reset()},title={Text("Plan silinsin mi?")},text={Text(p.title)},confirmButton={TextButton(enabled=!busy,onClick={sfx(Sfx.DELETE);deleting=false;exiting=true;onDelete()}){Text("Sil",color=ReviewDelete)}},dismissButton={TextButton(onClick={deleting=false;reset()}){Text("Vazgeç")}})
 if(measure)com.nihad64.rotam.ui.goals.GoalMeasureDialog(com.nihad64.rotam.RotamApp.container,p){measure=false}
 if(partial)AlertDialog(onDismissRequest={partial=false},title={Text("Ne kadarını yaptın?")},text={Column{Text("Aynı birimle gir: örneğin 10 / 20 sayfa.");RotamField(amount,{amount=it},"Yaptığın miktar",number=true);RotamField(target,{target=it},"Toplam hedef",number=true)}},confirmButton={
  val a=amount.replace(',','.').toDoubleOrNull();val t=target.replace(',','.').toDoubleOrNull()
  TextButton(onClick={onReport(PlanOutcome.Status.PARTIAL,a,t);partial=false},enabled=!busy&&a!=null&&t!=null&&a.isFinite()&&t.isFinite()&&a>0&&t>a){Text("Kaydet")}
 },dismissButton={TextButton(onClick={partial=false}){Text("Vazgeç")}})
 if(postponing)PostponeChooser(p.title,busy,error,untimed=p.startTime==null&&p.endTime==null,onDismiss={postponing=false}){day,time->onMoveDate(day,time)}
}
