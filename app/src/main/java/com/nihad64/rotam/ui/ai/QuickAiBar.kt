package com.nihad64.rotam.ui.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.*
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.*
import com.nihad64.rotam.ui.theme.*

/** The same recorder and Rotam AI transcription as the full Plan Ekle screen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable fun QuickAiBar(vm:AiViewModel,onExpand:()->Unit){
 val context=LocalContext.current;val s by vm.state.collectAsStateWithLifecycle();val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
 var open by remember{mutableStateOf(false)};var listening by remember{mutableStateOf(false)};var finishing by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf<String?>(null)};var level by remember{mutableFloatStateOf(0f)};var levels by remember{mutableStateOf(List(12){0f})};var held by remember{mutableStateOf(false)};var armed by remember{mutableStateOf(false)}
 var recorder by remember{mutableStateOf<android.media.MediaRecorder?>(null)}
 var audioFile by remember{mutableStateOf<java.io.File?>(null)}
 var active by remember{mutableStateOf(true)}
 val scope=rememberCoroutineScope()
 var preparing by remember{mutableStateOf(false)}
 var writing by remember{mutableStateOf(false)};var submitted by remember{mutableStateOf(false)}
 var transcribing by remember{mutableStateOf<kotlinx.coroutines.Job?>(null)}
 var editing by remember{mutableStateOf<Pair<Long,Int>?>(null)}
 var startJob by remember{mutableStateOf<kotlinx.coroutines.Job?>(null)}
 val owner by com.nihad64.rotam.RotamApp.container.account.account.collectAsStateWithLifecycle()
 val density=LocalDensity.current.density
 val motion=rememberMotionEnabled()
 fun stop(){transcribing?.cancel();transcribing=null;startJob?.cancel();startJob=null;preparing=false;recorder?.release();recorder=null;audioFile?.delete();audioFile=null;listening=false;finishing=false;level=0f;levels=List(12){0f}}
 fun finish(send:Boolean=false,after:(()->Unit)?=null){
  val file=audioFile?:return;if(transcribing!=null)return
  try{recorder?.stop()}catch(_:RuntimeException){stop();writing=true;error="Kayıt çok kısa. Yeniden deneyebilirsin.";return};recorder?.release();recorder=null;listening=false;finishing=true
  val capturedOwner=owner?.uid
  transcribing=scope.launch{try{val text=transcribeRecording(file);if(active&&open&&audioFile==file&&owner?.uid==capturedOwner){vm.setInput(listOf(vm.state.value.input,text).filter{it.isNotBlank()}.joinToString(" "));writing=true;if(send)vm.send();after?.invoke()}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){error="Ses metne çevrilemedi. Yeniden deneyebilir veya yazabilirsin.";writing=true}finally{file.delete();if(audioFile==file){audioFile=null;transcribing=null;finishing=false}}}
 }
 fun textMode(){if(listening)finish()else if(!finishing)stop();if(!open)vm.prepareQuickEntry();open=true;writing=true;held=false;armed=false}
 fun begin(){
  stop();if(!open||!active)return;writing=false;error=null
  try{val file=java.io.File.createTempFile("rotam-dikte-",".m4a",context.cacheDir);audioFile=file;recorder=rotamVoiceRecorder(context,file);listening=true}catch(_:Exception){stop();error="Mikrofon açılamadı. Yazarak devam edebilirsin.";writing=true}
 }
 LaunchedEffect(recorder){val source=recorder?:return@LaunchedEffect;val started=android.os.SystemClock.elapsedRealtime();while(recorder===source){level=(runCatching{source.maxAmplitude}.getOrDefault(0)/9000f).coerceIn(0f,1f);levels=levels.drop(1)+level;if(android.os.SystemClock.elapsedRealtime()-started>=300000){finish();break};kotlinx.coroutines.delay(85)}}
 LaunchedEffect(owner?.uid){stop()}
 val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(granted&&open&&active)begin()else if(open){error="Mikrofon izni kapalı. Yazarak devam edebilirsin.";writing=true}}
 fun start(){stop();if(!open)vm.prepareQuickEntry();open=true;writing=false;held=false;preparing=true;startJob=scope.launch {
  val ready=vm.awaitQuickEntry();preparing=false;startJob=null
  if(!ready || !open || !active)return@launch
  if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)begin()else permission.launch(Manifest.permission.RECORD_AUDIO)
 }}
 DisposableEffect(lifecycle){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP){active=false;stop()}else if(event==Lifecycle.Event.ON_START)active=true};lifecycle.addObserver(observer);onDispose{active=false;stop();lifecycle.removeObserver(observer)}}
 LaunchedEffect(s.applying,s.messages){if(submitted&&!s.applying&&s.applyError==null&&s.messages.any{it.suggestions.isNotEmpty()}&&s.messages.all{m->m.suggestions.indices.all{it in m.added}}){stop();open=false;submitted=false}}
 val latest=s.messages.lastOrNull{!it.isUser}

 androidx.activity.compose.BackHandler(open){stop();open=false;held=false}
 Column(Modifier.widthIn(max=520.dp).imePadding(),horizontalAlignment=Alignment.End,verticalArrangement=Arrangement.spacedBy(10.dp)){
  if(open){
   if(s.loading)Surface(shape=RoundedCornerShape(22.dp),color=Surface,shadowElevation=6.dp){Row(Modifier.padding(18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp);Text("Taslak hazırlanıyor…");IconButton(onClick=vm::cancelRequest){Icon(Icons.Outlined.Close,"İsteği durdur")}}}
   else if(latest!=null)Surface(shape=RoundedCornerShape(24.dp),color=Surface,shadowElevation=8.dp){Column(Modifier.fillMaxWidth().heightIn(max=360.dp).verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
    if(latest.suggestions.isEmpty())Text(latest.text,style=MaterialTheme.typography.bodyMedium,color=if(latest.isError)Danger else Primary)
    latest.suggestions.forEachIndexed{i,v->if(i !in latest.added){Text(v.plan.title,style=MaterialTheme.typography.titleLarge);Text(v.plan.date+" · "+com.nihad64.rotam.domain.usecase.PlanTime.label(v.plan),color=SubtleText);Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick={editing=latest.id to i},enabled=!s.applying){Text("Düzenle")};Spacer(Modifier.weight(1f));FilledIconButton(onClick={submitted=true;vm.addSuggestion(latest.id,i)},enabled=!s.applying,modifier=Modifier.testTag("quick-ai-approve")){Icon(Icons.Outlined.Check,"Planı onayla")}}}}
    s.applyError?.let{Text(it,color=Danger)}
   }}
   error?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=Danger)}
   FilledTonalIconButton(onClick={if(listening)finish(after={open=false;onExpand()})else if(!finishing){stop();open=false;onExpand()}},modifier=Modifier.size(44.dp).testTag("quick-ai-expand")){Icon(Icons.Outlined.OpenInFull,"Plan ekleme ekranını büyüt")}
  }
  Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
   AnimatedVisibility(open,modifier=Modifier.weight(1f),enter=expandHorizontally(tween(if(motion)220 else 0),expandFrom=Alignment.End)+fadeIn(),exit=shrinkHorizontally(tween(if(motion)140 else 0),shrinkTowards=Alignment.End)+fadeOut()){
    Surface(shape=RoundedCornerShape(28.dp),color=Surface,shadowElevation=5.dp,border=BorderStroke(1.dp,Outline)){
     Row(Modifier.heightIn(min=56.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
      if(writing)TextField(s.input,vm::setInput,modifier=Modifier.weight(1f).testTag("quick-ai-input"),placeholder={Text("Planını yaz…")},singleLine=true,enabled=!s.loading&&!s.applying,colors=TextFieldDefaults.colors(focusedContainerColor=androidx.compose.ui.graphics.Color.Transparent,unfocusedContainerColor=androidx.compose.ui.graphics.Color.Transparent,focusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent,unfocusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent))
      else Row(Modifier.weight(1f).height(48.dp).semantics{contentDescription=if(preparing)"Mikrofon hazırlanıyor"else"Mikrofon etkin. Dinlemeyi bitirmek için durdur."},horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){if(preparing||finishing)CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp)else repeat(18){i->Box(Modifier.padding(horizontal=2.dp).width(3.dp).height((3+25*levels[i%12]).dp).background(Accent,CircleShape))}}
      IconButton(onClick={textMode()},modifier=Modifier.testTag("quick-ai-write")){Icon(Icons.Outlined.Keyboard,"Yazı moduna geç")}
      IconButton(enabled=(listening||s.input.isNotBlank())&&!s.loading&&!s.applying&&!finishing,onClick={if(listening)finish(send=true)else{writing=true;vm.send()}}){Icon(Icons.Outlined.ArrowUpward,"Taslağı incele")}

     }
    }
   }
   Surface(shape=CircleShape,color=ActionFill,contentColor=ActionInk,modifier=Modifier.size(56.dp).testTag("quick-ai-trigger").semantics{contentDescription="Rotam AI"}.combinedClickable(onClick={if(open){if(listening){finish()}else if(finishing){stop();writing=true}else{stop();open=false}}else start()},onLongClick={textMode()}).pointerInput(Unit){var dy=0f;detectDragGesturesAfterLongPress(onDragStart={dy=0f;held=true},onDrag={change,delta->change.consume();dy+=delta.y;armed=dy < -40*density},onDragEnd={if(armed)textMode();armed=false},onDragCancel={armed=false;held=false})}){Box(contentAlignment=Alignment.Center){Icon(if(listening||finishing)Icons.Outlined.Stop else Icons.Outlined.AutoAwesome,if(listening||finishing)"Dinlemeyi durdur ve kapat"else"Rotam AI ile plan ekle")}}
  }
 }
 editing?.let{(mid,index)->val v=s.messages.firstOrNull{it.id==mid}?.suggestions?.getOrNull(index);if(v!=null)PlanSuggestionReview(v.plan,{editing=null}){p->vm.reviseSuggestion(mid,index,p).also{if(it==null)editing=null}}}
}
