package com.nihad64.rotam.ui.components
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.nihad64.rotam.data.model.*
import com.nihad64.rotam.domain.usecase.PlanTime
import com.nihad64.rotam.domain.usecase.PlanOutcome
import com.nihad64.rotam.ui.theme.*
fun Category.icon():ImageVector=when(this){Category.KITAP->Icons.AutoMirrored.Outlined.MenuBook;Category.IS->Icons.Outlined.WorkOutline;Category.VIDEO->Icons.Outlined.Movie;Category.SPOR->Icons.Outlined.FitnessCenter;Category.IBADET->Icons.Outlined.NightsStay;Category.RANDEVU->Icons.Outlined.Place;Category.YEMEK->Icons.Outlined.Restaurant;Category.OGRENME->Icons.Outlined.School;Category.KISISEL->Icons.Outlined.PersonOutline}
fun categorySymbol(raw:String):ImageVector{
 val label=com.nihad64.rotam.domain.usecase.PlanIntelligence.normalize(raw)
 return when{
  listOf("almanca","ingilizce","dil","konusma").any{it in label}->Icons.Outlined.Translate
  listOf("muzik","piyano","keman","gitar").any{it in label}->Icons.Outlined.MusicNote
  listOf("bahce","cicek","bitki").any{it in label}->Icons.Outlined.LocalFlorist
  listOf("finans","butce","para").any{it in label}->Icons.Outlined.AccountBalanceWallet
  listOf("yazilim","kod","programlama").any{it in label}->Icons.Outlined.Code
  listOf("seyahat","tatil","ucus").any{it in label}->Icons.Outlined.Flight
  "temiz" in label->Icons.Outlined.CleaningServices
  "alisveris" in label->Icons.Outlined.ShoppingBag
  "fotograf" in label->Icons.Outlined.CameraAlt
  listOf("seramik","resim","sanat").any{it in label}->Icons.Outlined.Brush
  else->{val known=Category.fromKey(raw);if(known!=Category.KISISEL)known.icon()else{val inferred=Category.fromKey(com.nihad64.rotam.domain.usecase.PlanIntelligence.category(raw));if(inferred!=Category.KISISEL)inferred.icon()else Icons.Outlined.AutoAwesome}}
 }
}
@Composable fun CategoryIcon(category:String,size:Dp=40.dp,modifier:Modifier=Modifier){Box(modifier.size(size),contentAlignment=Alignment.Center){Icon(categorySymbol(category),com.nihad64.rotam.data.model.categoryLabel(category),tint=SubtleText,modifier=Modifier.size(size*.55f))}}
@Composable fun CategoryIcon(category:Category,size:Dp=40.dp,modifier:Modifier=Modifier){Box(modifier.size(size),contentAlignment=Alignment.Center){Icon(category.icon(),category.label,tint=SubtleText,modifier=Modifier.size(size*.55f))}}
@Composable fun RotamCard(modifier:Modifier=Modifier,onClick:(()->Unit)?=null,highlight:Boolean=false,tint:Color=if(highlight)HeroSurface else Surface,content:@Composable ColumnScope.()->Unit){Column(modifier.rotamContentMotion().then(if(onClick!=null)Modifier.pressScale(pressed=.975f)else Modifier).clip(RoundedCornerShape(20.dp)).background(tint).then(if(onClick!=null)Modifier.clickable(onClick=onClick)else Modifier).padding(20.dp),content=content)}
@Composable fun ProgressRing(progress:Float,modifier:Modifier=Modifier,size:Dp=110.dp,stroke:Dp=10.dp,center:@Composable ()->Unit={}){Box(modifier.size(size),contentAlignment=Alignment.Center){Canvas(Modifier.fillMaxSize()){drawArc(Outline,-90f,360f,false,style=Stroke(stroke.toPx(),cap=StrokeCap.Round));drawArc(Primary,-90f,360f*progress.coerceIn(0f,1f),false,style=Stroke(stroke.toPx(),cap=StrokeCap.Round))};center()}}
@Composable fun LinearBar(progress:Float,modifier:Modifier=Modifier,color:Color=BrandAmber,height:Dp=6.dp){
 val enabled=rememberMotionEnabled()
 val value by androidx.compose.animation.core.animateFloatAsState(progress.coerceIn(0f,1f),androidx.compose.animation.core.tween(if(enabled)RotamMotion.Navigate else 0),label="progress")
 Canvas(modifier.fillMaxWidth().height(height)){
  drawRoundRect(Outline,cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.height/2))
  if(value>0f)drawRoundRect(color,size=androidx.compose.ui.geometry.Size(size.width*value,size.height),cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.height/2))
 }
}
@Composable fun PlanCard(plan:Plan,onToggle:()->Unit,onLongPress:()->Unit={},modifier:Modifier=Modifier,completionFirst:Boolean=false){
 val status=PlanOutcome.status(plan)
 val statusLabel=when(status){PlanOutcome.Status.COMPLETED->"Tamamlandı";PlanOutcome.Status.NOT_DONE->"Yapılmadı";PlanOutcome.Status.PARTIAL->"Kısmen yapıldı";PlanOutcome.Status.POSTPONED->"Ertelendi";else->null}
 val toggle: @Composable () -> Unit = {
  if(status==PlanOutcome.Status.NOT_DONE||status==PlanOutcome.Status.PARTIAL)IconButton(onClick=onToggle){Icon(if(status==PlanOutcome.Status.NOT_DONE)Icons.Outlined.DoNotDisturbOn else Icons.Outlined.Contrast,"Planı tamamla",tint=SubtleText,modifier=Modifier.size(23.dp))} else RotamCheck(plan.isCompleted,onToggle,size=23.dp,tint=Success,label=if(plan.isCompleted)"Tamamlamayı geri al"else"Planı tamamla")
 }
 Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick=onLongPress).padding(vertical=if(completionFirst)3.dp else 8.dp),verticalAlignment=Alignment.CenterVertically){
  if(completionFirst){if(com.nihad64.rotam.domain.usecase.RoutineSlots.times(plan).isEmpty())toggle() else Spacer(Modifier.width(48.dp));Icon(categorySymbol(plan.category),plan.categoryLabel,Modifier.padding(horizontal=6.dp).size(24.dp),tint=if(plan.isCompleted)SubtleText else Primary);Spacer(Modifier.width(10.dp))} else {
  Column(Modifier.width(65.dp)){Text(plan.startTime?:plan.endTime?:"Gün içi",style=MaterialTheme.typography.titleMedium,color=if(plan.isCompleted)SubtleText else Primary);if(plan.startTime==null&&plan.endTime!=null)Text("son teslim",style=MaterialTheme.typography.labelSmall,color=SubtleText)}
  Box(Modifier.width(2.dp).height(42.dp).background(Outline));Spacer(Modifier.width(16.dp))
  }
  Column(Modifier.weight(1f)){Text(plan.title,style=MaterialTheme.typography.titleMedium,color=if(plan.isCompleted||plan.isSkipped)SubtleText else Primary,maxLines=2,overflow=TextOverflow.Ellipsis,textDecoration=if(plan.isCompleted)TextDecoration.LineThrough else TextDecoration.None)
  if(completionFirst && (plan.goalId!=null || plan.seriesId!=0L)) {
   val kind=when { plan.seriesId!=0L && plan.goalId!=null -> "Hedefe bağlı rutin";plan.seriesId!=0L -> "Rutin";com.nihad64.rotam.data.repository.GoalAgenda.entry(plan) -> "Hedef";else -> "Hedefe bağlı plan" }
   val goalTitle=org.json.JSONObject(plan.extraData).optString("goalTitle").takeIf{it.isNotBlank()&&it!=plan.title}
   Text(goalTitle?:kind,style=MaterialTheme.typography.labelSmall,color=SubtleText)
  }
  if(completionFirst)Text(PlanTime.label(plan)+" · "+plan.categoryLabel,style=MaterialTheme.typography.bodySmall,color=SubtleText,maxLines=1,overflow=TextOverflow.Ellipsis)
  if(completionFirst && statusLabel!=null)Text(statusLabel,style=MaterialTheme.typography.bodySmall,color=if(plan.isCompleted)Success else SubtleText)
  if(!completionFirst) Text(when{plan.isCompleted->"Tamamlandı";plan.isSkipped->"Yapılmadı";PlanOutcome.status(plan)==PlanOutcome.Status.PARTIAL->"Kısmen yapıldı · %${((PlanOutcome.fraction(plan)?:0.0)*100).toInt()}";PlanOutcome.status(plan)==PlanOutcome.Status.POSTPONED->"Ertelendi";PlanTime.overdue(plan)->"Son teslim geçti";else->if(plan.startTime!=null&&plan.endTime!=null)PlanTime.label(plan)else plan.categoryLabel},style=MaterialTheme.typography.bodySmall,color=SubtleText)}
  if(completionFirst) Icon(Icons.Outlined.ChevronRight,null,Modifier.size(20.dp),tint=SubtleText) else if(com.nihad64.rotam.domain.usecase.RoutineSlots.times(plan).isEmpty())toggle()
 }
}
@Composable fun SegmentedToggle(options:List<String>,selected:Int,onSelect:(Int)->Unit,modifier:Modifier=Modifier){
 val motion=rememberMotionEnabled()
 BoxWithConstraints(modifier.fillMaxWidth().clip(CircleShape).background(SurfaceVariant).padding(4.dp)){
  val width=maxWidth/options.size.coerceAtLeast(1)
  val offset by androidx.compose.animation.core.animateDpAsState(width*selected,if(motion)androidx.compose.animation.core.spring(dampingRatio=0.95f,stiffness=1400f)else androidx.compose.animation.core.snap(),label="segment")
  Box(Modifier.offset(x=offset).width(width).height(44.dp).clip(CircleShape).background(Lilac))
  Row{options.forEachIndexed{i,t->Box(Modifier.weight(1f).heightIn(min=44.dp).clip(CircleShape).clickable{onSelect(i)},contentAlignment=Alignment.Center){Text(t,color=if(i==selected)Primary else SubtleText,style=MaterialTheme.typography.labelMedium)}}}
 }
}
@Composable fun SectionTitle(text:String,modifier:Modifier=Modifier,trailing:(@Composable ()->Unit)?=null){Row(modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(text,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));trailing?.invoke()}}
@Composable fun EmptyState(title:String,subtitle:String,action:String?,onAction:()->Unit){Column(Modifier.fillMaxWidth().padding(vertical=36.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Diamond(14.dp);Text(title,style=MaterialTheme.typography.headlineSmall);Text(subtitle,color=SubtleText,style=MaterialTheme.typography.bodyMedium);if(action!=null)TextButton(onClick=onAction){Text(action)}}}
@Composable fun PrimaryButton(text:String,onClick:()->Unit,modifier:Modifier=Modifier,icon:ImageVector?=null,enabled:Boolean=true){val feedback=rememberFeedback();Button({feedback();onClick()},modifier=modifier.heightIn(min=54.dp),enabled=enabled,colors=ButtonDefaults.buttonColors(containerColor=ActionFill,contentColor=ActionInk),shape=RoundedCornerShape(15.dp),contentPadding=PaddingValues(horizontal=24.dp,vertical=14.dp)){if(icon!=null){Icon(icon,null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp))};Text(text)}}
@Composable fun SelectChip(text:String,selected:Boolean,onClick:()->Unit,modifier:Modifier=Modifier){val feedback=rememberFeedback();FilterChip(selected,{feedback();onClick()},label={Text(text)},modifier=modifier.heightIn(min=48.dp),shape=CircleShape,colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Lilac,selectedLabelColor=Primary,containerColor=SurfaceVariant,labelColor=SubtleText),border=null)}
@Composable fun ConfettiBurst(trigger:Int,modifier:Modifier=Modifier){}
@Composable fun Diamond(size:Dp=10.dp){Box(Modifier.size(size).rotate(45f).clip(RoundedCornerShape(2.dp)).background(Accent))}
@Composable fun PageHeader(title:String,subtitle:String?=null,onBack:(()->Unit)?=null,action:(@Composable ()->Unit)?=null){
 Column(Modifier.fillMaxWidth().padding(bottom=8.dp)){Row(verticalAlignment=Alignment.CenterVertically){if(onBack!=null){IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Geri")};Spacer(Modifier.width(4.dp))};Text(title,style=MaterialTheme.typography.headlineMedium,modifier=Modifier.weight(1f));action?.invoke()};if(subtitle!=null)Text(subtitle,color=SubtleText,style=MaterialTheme.typography.bodyMedium,modifier=Modifier.padding(top=8.dp))}}
@Composable fun DetailRow(label:String,value:String,onClick:()->Unit)=DetailRow(label,value,null,onClick)
@Composable fun DetailRow(label:String,value:String,expanded:Boolean?,onClick:()->Unit){Row(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(vertical=16.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);Text(value,Modifier.weight(1f).padding(horizontal=8.dp),textAlign=TextAlign.End,style=MaterialTheme.typography.bodyMedium,color=SubtleText);Icon(if(expanded==null)Icons.Outlined.ChevronRight else if(expanded)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,null,tint=SubtleText)}}

@Composable fun SegmentedProgress(done:Int,total:Int,modifier:Modifier=Modifier){
 val enabled=rememberMotionEnabled()
 val target=if(total<=0)0f else done.toFloat()/total
 val value by androidx.compose.animation.core.animateFloatAsState(target,androidx.compose.animation.core.tween(if(enabled)RotamMotion.Navigate else 0),label="daily-progress")
 val segments=total.coerceIn(1,7)
 Canvas(modifier.fillMaxWidth().height(6.dp)) {
  val gap=5.dp.toPx();val width=(size.width-gap*(segments-1))/segments
  repeat(segments){i->
   val left=i*(width+gap);val fraction=(value*segments-i).coerceIn(0f,1f)
   drawRoundRect(Outline,androidx.compose.ui.geometry.Offset(left,0f),androidx.compose.ui.geometry.Size(width,size.height),androidx.compose.ui.geometry.CornerRadius(size.height/2))
   if(fraction>0f)drawRoundRect(Accent,androidx.compose.ui.geometry.Offset(left,0f),androidx.compose.ui.geometry.Size(width*fraction,size.height),androidx.compose.ui.geometry.CornerRadius(size.height/2))
  }
 }
}

/**
 * A full-screen page for create/edit flows. Unlike a bottom sheet it cannot be dragged away,
 * and closing with unsaved edits asks first.
 */
/** Hosts full pages above the whole app (tabs included) in the activity window, so the keyboard resizes them like any route. */
class FullPageHost{internal val pages=mutableStateListOf<Pair<Any,@Composable ()->Unit>>()}
val LocalFullPageHost=staticCompositionLocalOf<FullPageHost?>{null}
@Composable fun FullPageLayer(content:@Composable ()->Unit){
 val host=remember{FullPageHost()}
 CompositionLocalProvider(LocalFullPageHost provides host){
  Box(Modifier.fillMaxSize()){content();host.pages.forEach{(k,page)->key(k){page()}}}
 }
}

/**
 * A full-screen page with a back arrow, used for goal creation and editing so they behave like
 * "Plan ekle": nothing is lost to an accidental swipe, and unsaved text asks before leaving.
 */
@Composable fun FullPage(title:String,onClose:()->Unit,dirty:Boolean=false,action:(@Composable ()->Unit)?=null,content:@Composable ColumnScope.()->Unit){
 val host=LocalFullPageHost.current
 val settings=LocalRotamSettings.current
 val page:@Composable ()->Unit={CompositionLocalProvider(LocalRotamSettings provides settings){FullPageBody(title,onClose,dirty,action,content)}}
 if(host==null){page();return}
 val latest by rememberUpdatedState(page)
 val id=remember{Any()}
 DisposableEffect(host){val entry=id to @Composable {latest()};host.pages.add(entry);onDispose{host.pages.remove(entry)}}
}
@Composable private fun FullPageBody(title:String,onClose:()->Unit,dirty:Boolean,action:(@Composable ()->Unit)?,content:@Composable ColumnScope.()->Unit){
 var confirm by remember{mutableStateOf(false)}
 val close={if(dirty)confirm=true else onClose()}
 val motion=rememberMotionEnabled()
 val shown=remember{androidx.compose.animation.core.MutableTransitionState(!motion).apply{targetState=true}}
 androidx.activity.compose.BackHandler(onBack=close)
 androidx.compose.animation.AnimatedVisibility(shown,enter=androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio=.9f,stiffness=420f)){it/8}+androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180))){
  Surface(Modifier.fillMaxSize().pointerInput(Unit){},color=Background){
   Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start=12.dp,end=12.dp,top=8.dp)){
    PageHeader(title,onBack=close,action=action)
    Column(Modifier.weight(1f).fillMaxWidth(),content=content)
   }
  }
 }
 if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Değişiklikler kaydedilmedi")},text={Text("Çıkarsan yazdıkların kaybolur.")},confirmButton={TextButton(onClick={confirm=false;onClose()}){Text("Çık",color=Danger)}},dismissButton={TextButton(onClick={confirm=false}){Text("Düzenlemeye devam et")}})
}
