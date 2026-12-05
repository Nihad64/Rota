package com.nihad64.rotam.ui.components
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Rotam motion language, mirrored 1:1 in ios/Rotam/App/Motion.swift.
 * Springs are tuned for a soft, slightly elastic feel; with reduced motion everything snaps.
 */
object RotamSpring {
 val press=spring<Float>(dampingRatio=.55f,stiffness=700f)
 val settle=spring<Float>(dampingRatio=.78f,stiffness=380f)
 val pop=spring<Float>(dampingRatio=.42f,stiffness=520f)
}

/** Gentle squash on touch and an elastic release, for cards and buttons. */
fun Modifier.pressScale(interaction:MutableInteractionSource?=null,pressed:Float=.965f):Modifier=composed{
 val motion=rememberMotionEnabled()
 val source=interaction?:remember{MutableInteractionSource()}
 val down by source.collectIsPressedAsState()
 var local by remember{mutableStateOf(false)}
 val scale by animateFloatAsState(if((down||local)&&motion)pressed else 1f,RotamSpring.press,label="press")
 (if(interaction==null)pointerInput(Unit){awaitEachGesture{awaitFirstDown(requireUnconsumed=false);local=true;waitForUpOrCancellation();local=false}}else Modifier)
  .graphicsLayer{scaleX=scale;scaleY=scale}
}

/**
 * Completion control: the ring fills, a bloom ring radiates out, the check draws itself
 * and the whole mark pops. Unchecking rewinds quickly.
 */
@Composable fun RotamCheck(checked:Boolean,onToggle:()->Unit,modifier:Modifier=Modifier,size:Dp=26.dp,tint:Color=Accent,label:String=if(checked)"Tamamlamayı geri al" else "Tamamla"){
 val motion=rememberMotionEnabled()
 val sfx=rememberSfx()
 val fill by animateFloatAsState(if(checked)1f else 0f,if(motion)tween(if(checked)220 else 140,easing=FastOutSlowInEasing)else snap(),label="fill")
 val draw by animateFloatAsState(if(checked)1f else 0f,if(motion)tween(if(checked)260 else 100,delayMillis=if(checked)90 else 0,easing=FastOutSlowInEasing)else snap(),label="draw")
 val pop=remember{Animatable(1f)};val bloom=remember{Animatable(0f)}
 val scope=rememberCoroutineScope()
 var first by remember{mutableStateOf(true)}
 LaunchedEffect(checked){
  if(first){first=false;return@LaunchedEffect}
  if(checked&&motion){
   launch{bloom.snapTo(0f);bloom.animateTo(1f,tween(520,easing=LinearOutSlowInEasing))}
   pop.snapTo(.78f);pop.animateTo(1f,RotamSpring.pop)
  }
 }
 val ring=SubtleText
 val src=remember{MutableInteractionSource()};val pressed by src.collectIsPressedAsState()
 LaunchedEffect(pressed){if(pressed&&motion)pop.animateTo(.88f,RotamSpring.press) else if(!pressed&&pop.value<1f)pop.animateTo(1f,RotamSpring.pop)}
 Box(modifier.size(48.dp).clip(CircleShape).toggleable(value=checked,interactionSource=src,indication=null,role=Role.Checkbox){sfx(if(checked)Sfx.TAP else Sfx.COMPLETE);onToggle()}
  .semantics{stateDescription=if(checked)"Tamamlandı" else "Bekliyor";contentDescription=label},contentAlignment=Alignment.Center){
  Canvas(Modifier.size(size).graphicsLayer{scaleX=pop.value;scaleY=pop.value}){
   val r=this.size.minDimension/2
   if(bloom.value in 0.001f..0.999f)drawCircle(tint.copy(alpha=(1f-bloom.value)*.45f),radius=r*(1f+bloom.value*.9f),style=Stroke(width=2.dp.toPx()*(1f-bloom.value)+.5f))
   drawCircle(ring.copy(alpha=(1f-fill)*.9f),radius=r-1.dp.toPx(),style=Stroke(1.8.dp.toPx()))
   drawCircle(tint,radius=(r)*fill)
   if(draw>0f){
    val p=Path().apply{moveTo(r*.52f,r*1.02f);lineTo(r*.86f,r*1.36f);lineTo(r*1.5f,r*.68f)}
    val m=PathMeasure().apply{setPath(p,false)};val seg=Path();m.getSegment(0f,m.length*draw,seg,true)
    drawPath(seg,Color.White,style=Stroke(width=2.4.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
   }
  }
 }
}

enum class MorphState{IDLE,WORKING,DONE}
/**
 * Primary action that morphs: label → compact spinner → check with "done" text, like a
 * file upload pill. The caller drives the state; DONE plays the success sound once.
 */
@Composable fun MorphButton(text:String,state:MorphState,onClick:()->Unit,modifier:Modifier=Modifier,doneText:String="Kaydedildi",enabled:Boolean=true){
 val motion=rememberMotionEnabled();val sfx=rememberSfx()
 LaunchedEffect(state){if(state==MorphState.DONE)sfx(Sfx.COMPLETE)}
 val interaction=remember{MutableInteractionSource()}
 val container by animateColorAsState(when{state==MorphState.DONE->Accent;!enabled->SurfaceVariant;else->ActionFill},if(motion)tween(260)else snap(),label="container")
 BoxWithConstraints(modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
  val full=maxWidth
  val width by animateDpAsState(if(state==MorphState.WORKING)56.dp else full,if(motion)spring(dampingRatio=.8f,stiffness=420f)else snap(),label="width")
  Surface(onClick={if(state==MorphState.IDLE&&enabled){sfx(Sfx.TAP);onClick()}},enabled=enabled&&state==MorphState.IDLE,interactionSource=interaction,shape=RoundedCornerShape(28.dp),color=container,contentColor=if(enabled||state!=MorphState.IDLE)ActionInk else SubtleText,modifier=Modifier.width(width).height(56.dp).pressScale(interaction)){
   AnimatedContent(state,transitionSpec={(fadeIn(tween(160))+scaleIn(tween(220),initialScale=.7f)).togetherWith(fadeOut(tween(90)))},contentAlignment=Alignment.Center,label="morph"){s->
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){when(s){
     MorphState.IDLE->Text(text,style=MaterialTheme.typography.titleMedium)
     MorphState.WORKING->CircularProgressIndicator(Modifier.size(22.dp),strokeWidth=2.4.dp,color=ActionInk)
     MorphState.DONE->Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Outlined.Check,null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text(doneText,style=MaterialTheme.typography.titleMedium)}
    }}
   }
  }
 }
}

/**
 * Destructive action that needs a deliberate hold: a red fill sweeps across while pressed,
 * releasing early springs it back. Accessibility users get a plain click.
 */
@Composable fun HoldToConfirm(text:String,onConfirm:()->Unit,modifier:Modifier=Modifier,holdMillis:Int=900,color:Color=Danger){
 val motion=rememberMotionEnabled();val sfx=rememberSfx()
 val progress=remember{Animatable(0f)};val scope=rememberCoroutineScope()
 var done by remember{mutableStateOf(false)}
 val view=androidx.compose.ui.platform.LocalView.current;val settings=LocalRotamSettings.current
 Box(modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(color.copy(alpha=.12f))
  .drawBehind{drawRoundRect(color,size=size.copy(width=size.width*progress.value),cornerRadius=androidx.compose.ui.geometry.CornerRadius(28.dp.toPx()))}
  .semantics(mergeDescendants=true){role=Role.Button;contentDescription=text;onClick{if(!done){done=true;sfx(Sfx.DELETE);onConfirm()};true}}
  .pointerInput(done){if(done)return@pointerInput;awaitEachGesture{
   awaitFirstDown().consume();view.rotamHaptic(Haptic.TICK,settings)
   val job=scope.launch{progress.animateTo(1f,tween(if(motion)holdMillis else 1,easing=LinearEasing));done=true;sfx(Sfx.DELETE);onConfirm()}
   waitForUpOrCancellation()?.consume();if(!done){job.cancel();scope.launch{progress.animateTo(0f,spring(dampingRatio=.7f,stiffness=300f))}}
  }},contentAlignment=Alignment.Center){
  val ink=if(progress.value>.55f)Color.White else color
  Row(verticalAlignment=Alignment.CenterVertically){if(done){Icon(Icons.Outlined.Check,null,tint=Color.White,modifier=Modifier.size(20.dp));Spacer(Modifier.width(8.dp))};Text(if(done)"Silindi" else if(progress.value>0f)"Bırakma…" else text,color=if(done)Color.White else ink,style=MaterialTheme.typography.titleMedium)}
 }
}

/** Numbers roll instead of jumping. */
@Composable fun RollingNumber(value:String,modifier:Modifier=Modifier,style:androidx.compose.ui.text.TextStyle=MaterialTheme.typography.titleMedium,color:Color=Color.Unspecified){
 AnimatedContent(value,modifier,transitionSpec={(slideInVertically(spring(dampingRatio=.8f,stiffness=420f)){it/2}+fadeIn()).togetherWith(slideOutVertically{-it/2}+fadeOut())},label="number"){Text(it,style=style,color=color)}
}

/** Content that rises softly into place the first time it appears. */
@Composable fun Reveal(index:Int=0,content:@Composable ()->Unit){
 val motion=rememberMotionEnabled()
 val state=remember{MutableTransitionState(!motion).apply{targetState=true}}
 AnimatedVisibility(state,enter=fadeIn(tween(260,delayMillis=40*index.coerceAtMost(6)))+slideInVertically(spring(dampingRatio=.85f,stiffness=380f)){it/6}){content()}
}
