package com.nihad64.rotam.ui.ai

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.data.model.categoryEnum
import com.nihad64.rotam.domain.usecase.PlanTime
import com.nihad64.rotam.ui.TrFormat
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.memory.MemoryDialog
import com.nihad64.rotam.ui.newplan.RotamField
import com.nihad64.rotam.ui.theme.*
import java.time.LocalDate
import java.util.Locale

@Composable fun AiScreen(vm:AiViewModel,onManual:()->Unit={},onBack:(()->Unit)?=null) {
 val s by vm.state.collectAsStateWithLifecycle();val settings by vm.settings.collectAsStateWithLifecycle()
 val routine by vm.routineMode.collectAsStateWithLifecycle()
 val editTitle by vm.editingTitle.collectAsStateWithLifecycle()
 val selectedPlan by vm.editingSelection.collectAsStateWithLifecycle();val memories by vm.memories.collectAsStateWithLifecycle()
 val memoryBusy by vm.memoryBusy.collectAsStateWithLifecycle();val memoryError by vm.memoryError.collectAsStateWithLifecycle()
 val cloudStatus by vm.syncStatus.collectAsStateWithLifecycle();val draftError by vm.draftError.collectAsStateWithLifecycle()
 val context=LocalContext.current;val motion=rememberMotionEnabled();val focusManager=LocalFocusManager.current;val keyboard=LocalSoftwareKeyboardController.current
 val voiceScope=rememberCoroutineScope()
 val voiceOwner by com.nihad64.rotam.RotamApp.container.account.account.collectAsStateWithLifecycle()
 var reading by remember { mutableStateOf<Job?>(null) }
 var preparingVoice by remember { mutableStateOf(false) }
 var speechError by remember{mutableStateOf<String?>(null)};var sharingInfo by remember{mutableStateOf(false)}
 var remembering by remember{mutableStateOf<Pair<Long,Int>?>(null)};var reviewing by remember{mutableStateOf<Pair<Long,Int>?>(null)}
 val feedback=rememberCompletionFeedback();val sendSfx=rememberSfx();val added=s.messages.sumOf{it.added.size+it.remembered.size}
 var previouslyAdded by remember(vm){mutableIntStateOf(added)}
 LaunchedEffect(added){if(added>previouslyAdded)feedback();previouslyAdded=added}
 var recorder by remember {mutableStateOf<android.media.MediaRecorder?>(null)}
 var audioFile by remember {mutableStateOf<java.io.File?>(null)}
 var transcribing by remember {mutableStateOf<Job?>(null)}
 var bars by remember {mutableStateOf(List(32){0f})}
 var seconds by remember {mutableIntStateOf(0)}
 var spokenId by remember { mutableStateOf<Long?>(null) }
 fun stopReading() {
  spokenId=null
  reading?.cancel()
  reading=null
  preparingVoice=false
 }
 fun endSpeech() {
  transcribing?.cancel();transcribing=null
  recorder?.release();recorder=null
  audioFile?.delete();audioFile=null
 }
 fun finishRecording(){
  val file=audioFile?:return
  if(transcribing!=null)return
  recorder?.let{source->
   try{source.stop()}catch(e:RuntimeException){endSpeech();speechError="Kayıt çok kısa. Yeniden deneyebilirsin.";return}
   source.release();recorder=null
  }
  speechError=null
  transcribing=voiceScope.launch {
   try {
    val text=transcribeRecording(file)
    if(audioFile==file){
     vm.setInput(listOf(vm.state.value.input,text).filter(String::isNotBlank).joinToString(" "))
     file.delete();audioFile=null
    }
   }catch(cancel:CancellationException){throw cancel}
   catch(e:Exception){speechError="Ses metne çevrilemedi. Tekrar deneyebilir veya kaydı silebilirsin."}
   finally{if(audioFile==file||audioFile==null)transcribing=null}
  }
 }
 fun beginSpeech(){
  if(audioFile!=null)return
  stopReading();speechError=null;focusManager.clearFocus();keyboard?.hide()
  try{
   val file=java.io.File.createTempFile("rotam-dikte-",".m4a",context.cacheDir)
   audioFile=file
   recorder=rotamVoiceRecorder(context,file)
   bars=List(32){0f};seconds=0
  }catch(e:Exception){endSpeech();speechError="Mikrofon açılamadı. Mikrofon iznini kontrol et."}
 }
 LaunchedEffect(recorder){
  val source=recorder?:return@LaunchedEffect
  val start=android.os.SystemClock.elapsedRealtime()
  while(recorder===source){
   val level=(runCatching{source.maxAmplitude}.getOrDefault(0)/9000f).coerceIn(0f,1f)
   bars=bars.drop(1)+level
   seconds=((android.os.SystemClock.elapsedRealtime()-start)/1000).toInt()
   if(seconds>=300){runCatching{source.stop()};source.release();recorder=null;break}
   kotlinx.coroutines.delay(85)
  }
 }
 val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
  if (granted) beginSpeech() else speechError = "Mikrofon izni kapalı. Yazarak devam edebilirsin."
 }
 LaunchedEffect(voiceOwner?.uid){endSpeech();stopReading();clearSpeechCache()}
 val lifecycle = LocalLifecycleOwner.current.lifecycle
 DisposableEffect(lifecycle) {
  val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) {endSpeech();stopReading()} }
  lifecycle.addObserver(observer)
  onDispose { lifecycle.removeObserver(observer); endSpeech();stopReading() }
 }
 androidx.activity.compose.BackHandler(enabled = audioFile != null) { endSpeech() }
 Column(Modifier.fillMaxSize().imePadding().padding(horizontal=24.dp)) {
  PageHeader(if(selectedPlan)"Planı düzenle"else if(routine)"Rutin oluştur"else"Plan ekle",onBack=onBack,action={if(!selectedPlan)TextButton(onClick=onManual){Text("Kendin oluştur",color=Accent)}})
  val starters by vm.starters.collectAsStateWithLifecycle()
  val list=rememberLazyListState()
  LaunchedEffect(s.messages.size,s.loading){if(s.messages.isNotEmpty()){if(motion)list.animateScrollToItem(if(s.loading)s.messages.size else s.messages.lastIndex)else list.scrollToItem(if(s.loading)s.messages.size else s.messages.lastIndex)}}
  LazyColumn(state=list,modifier=Modifier.weight(1f),contentPadding=PaddingValues(vertical=20.dp),verticalArrangement=Arrangement.spacedBy(22.dp)) {
   if(s.messages.isEmpty())item {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if(routine)Lilac else HeroSurface).padding(24.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
     Icon(if(routine) Icons.Outlined.Repeat else Icons.Outlined.EventNote,null,tint=Accent);Text(if(selectedPlan)editTitle.ifBlank{"Seçili plan"} else if(routine)"Nasıl bir rutin kurmak istiyorsun?" else "Ne planlıyorsun?",style=MaterialTheme.typography.headlineLarge)
     Text(if(selectedPlan)"Bu planda neyi değiştirmek istiyorsun?" else if(routine)"Ne yapmak istediğini ve hangi günler tekrarlayacağını anlat." else "Planını yaz veya söyle. Tarihi ve saati kaydetmeden önce düzenleyebilirsin.",color=SubtleText,style=MaterialTheme.typography.bodyLarge)
    }
    Text(if(selectedPlan)"Değişiklik önerileri" else if(routine)"Rutin örnekleri" else "Plan örnekleri",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(top=28.dp,bottom=12.dp))
    (if(selectedPlan)listOf("Başlangıç saatini 18.00 yap","Planı bir gün sonraya taşı") else starters).forEach{q->OutlinedButton(onClick={vm.setInput(q)},modifier=Modifier.fillMaxWidth().padding(bottom=8.dp),contentPadding=PaddingValues(16.dp),shape=RoundedCornerShape(20.dp)){Text(q,modifier=Modifier.weight(1f));Icon(Icons.Outlined.NorthWest,null,Modifier.size(18.dp))}}
   }
   items(s.messages,key={it.id}) {m->Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
    if(m.isUser)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
     Text(m.text,modifier=Modifier.widthIn(max=340.dp).clip(RoundedCornerShape(topStart=24.dp,topEnd=24.dp,bottomStart=24.dp,bottomEnd=6.dp)).background(SurfaceVariant).padding(18.dp),style=MaterialTheme.typography.bodyLarge)
    }else {
     Row(verticalAlignment=Alignment.CenterVertically){Diamond(9.dp);Text("ROTAM",style=MaterialTheme.typography.labelSmall,color=SubtleText,modifier=Modifier.padding(start=10.dp))}
     var visible by remember(m.id){mutableStateOf(!motion)};LaunchedEffect(m.id){visible=true}
     AnimatedVisibility(visible,enter=fadeIn(tween(if(motion)RotamMotion.Navigate else 0))+slideInVertically(tween(if(motion)RotamMotion.Replace else 0)){it/8}){Text(m.text,color=if(m.isError)Danger else Primary,style=MaterialTheme.typography.bodyLarge)}
     if(!m.isError)TextButton(onClick={
      val wasReading=spokenId==m.id
      stopReading()
      if (!wasReading) {
       endSpeech()
       speechError=null
       spokenId=m.id
       preparingVoice=true
       reading=voiceScope.launch {
        try { readWithGemini(context,m.text){preparingVoice=false} }
        catch(cancel:CancellationException){throw cancel}
        catch(error:Exception){if(spokenId==m.id)speechError=if(error is VoiceQuotaException)error.message else "Rotam AI sesi açılamadı. Bağlantını kontrol edip tekrar deneyebilirsin."}
        finally {if(isActive && spokenId==m.id){spokenId=null;preparingVoice=false}}
       }
      }
     }){
      Icon(if(spokenId==m.id)Icons.Outlined.StopCircle else Icons.Outlined.VolumeUp,null,Modifier.size(20.dp))
      Spacer(Modifier.width(6.dp));Text(if(spokenId==m.id && preparingVoice)"Ses hazırlanıyor · İptal" else if(spokenId==m.id)"Okumayı durdur" else "Sesli oku")
     }
    }
    m.suggestions.forEachIndexed{i,item->RotamCard(Modifier.fillMaxWidth(),tint=if(routine)Lilac else HeroSurface) {
     Row(verticalAlignment=Alignment.CenterVertically) {
      Icon(item.plan.categoryEnum.icon(),null,tint=Primary,modifier=Modifier.size(28.dp));Spacer(Modifier.width(14.dp))
      Column(Modifier.weight(1f)){Text(item.plan.title,style=MaterialTheme.typography.titleLarge);Text("${TrFormat.full(LocalDate.parse(item.plan.date))} · ${if(item.plan.isCompleted)"Tamamlandı"else PlanTime.label(item.plan)}",color=SubtleText,style=MaterialTheme.typography.bodyMedium,modifier=Modifier.padding(top=6.dp))}
      if(i !in m.added){var menu by remember(m.id,i){mutableStateOf(false)};Box{IconButton(onClick={menu=true},enabled=!s.applying){Icon(Icons.Outlined.MoreHoriz,"Taslak seçenekleri")};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){DropdownMenuItem(text={Text("Taslağı çıkar")},onClick={menu=false;vm.discardSuggestion(m.id,i)})}}}

     }
     val details=org.json.JSONObject(item.plan.extraData);val note=details.optString("note");val tasks=details.optString("subtasks")
     details.optString("deadlineDate").takeIf{it.isNotBlank()}?.let{Text("Son gün · "+TrFormat.full(LocalDate.parse(it)),color=SubtleText,modifier=Modifier.padding(top=8.dp))}
     if(note.isNotBlank())Text(note,color=SubtleText,style=MaterialTheme.typography.bodyMedium,modifier=Modifier.padding(top=12.dp))
     if(tasks.isNotBlank())Text(tasks.lines().joinToString("\n"){"• $it"},color=SubtleText,style=MaterialTheme.typography.bodyMedium,modifier=Modifier.padding(top=8.dp))
     if(item.before!=null)Text("Önce · ${item.before.title} · ${TrFormat.full(LocalDate.parse(item.before.date))} · ${PlanTime.label(item.before)}",style=MaterialTheme.typography.bodySmall,color=SubtleText,modifier=Modifier.padding(top=14.dp))
     if(item.plan.repeatType!="none")Text(com.nihad64.rotam.ui.routines.routineSchedule(item.plan),color=SubtleText,modifier=Modifier.padding(top=10.dp))
     Row(Modifier.fillMaxWidth().padding(top=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
      TextButton(onClick={reviewing=m.id to i},enabled=i !in m.added&&!s.applying){Icon(Icons.Outlined.Tune,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text("Düzenle")}
      TextButton(onClick={vm.addSuggestion(m.id,i)},enabled=i !in m.added&&!s.applying){Icon(if(i in m.added)Icons.Outlined.CheckCircle else Icons.Outlined.Check,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(if(i in m.added)"Kaydedildi"else if(routine)"Rutini kaydet" else if(item.before==null)"Onayla ve ekle"else"Değişikliği onayla")}
     }
    }}
    m.memories.forEachIndexed{index,memory->RotamCard(Modifier.fillMaxWidth()) {
     Text(if(memory.before==null)"Bunu sonraki seferler için hatırlayayım mı?"else"Hatırlanan bilgiyi güncelleyelim mi?",style=MaterialTheme.typography.titleMedium)
     Spacer(Modifier.height(10.dp));Text(memory.text,style=MaterialTheme.typography.bodyLarge)
     TextButton(onClick={vm.memoryError.value=null;remembering=m.id to index},enabled=index !in m.remembered&&!memoryBusy){Text(if(index in m.remembered)"Hafızaya kaydedildi"else"İncele ve onayla")}
    }}
    if(m.suggestions.size>1)PrimaryButton("Kalan önerileri onayla",{vm.addAll(m.id)},enabled=!s.applying&&m.added.size<m.suggestions.size)
   }}
   if(s.loading)item{Row(verticalAlignment=Alignment.CenterVertically){CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp);Text("Planın hazırlanıyor…",modifier=Modifier.weight(1f).padding(start=12.dp),color=SubtleText);TextButton(onClick=vm::cancelRequest){Text("İptal")}}}
  }
  if(s.restored)Text("Yarım kalan metnin geri geldi. Kendiliğinden gönderilmedi.",color=SubtleText,style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(bottom=8.dp))
  draftError?.let{Text(it,color=Danger,style=MaterialTheme.typography.bodySmall)}
  s.applyError?.let{Text(it,color=Danger,style=MaterialTheme.typography.bodySmall)}
  speechError?.let{Text(it,color=SubtleText,style=MaterialTheme.typography.bodySmall)}
  if(s.messages.lastOrNull()?.isError==true)TextButton(onClick={focusManager.clearFocus();keyboard?.hide();vm.retry()},enabled=!s.loading){Text("Yeniden dene")}
  if(s.input.length>=4900)Text("${s.input.length} / 5000",style=MaterialTheme.typography.bodySmall,color=SubtleText)
  if(audioFile!=null){
   Surface(shape=RoundedCornerShape(22.dp),color=Lilac,modifier=Modifier.fillMaxWidth().padding(bottom=14.dp)){
    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){
      Text(if(transcribing!=null)"Metne çevriliyor…" else if(recorder!=null)"Dinleniyor" else "Kayıt hazır",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
      Text("%d:%02d".format(seconds/60,seconds%60),style=MaterialTheme.typography.labelMedium)
     }
     androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(32.dp)){
      val step=size.width/bars.size
      bars.forEachIndexed{i,value->val h=(.07f+.92f*value)*size.height/2
       drawLine(Success,androidx.compose.ui.geometry.Offset(step*(i+.5f),size.height/2-h),androidx.compose.ui.geometry.Offset(step*(i+.5f),size.height/2+h),3.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)}
     }
     Text("Ses kaydını Rotam AI ile metne çevir.",style=MaterialTheme.typography.bodySmall,color=SubtleText)
     Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){
      TextButton(onClick={endSpeech()}){Text("Vazgeç")}
      Button(onClick={finishRecording()},enabled=transcribing==null){Text("Metne çevir")}
     }
    }
   }
  } else {
   Row(Modifier.padding(bottom=20.dp),verticalAlignment=Alignment.CenterVertically) {
    RotamField(s.input,vm::setInput,"Yaz veya söyle…",Modifier.weight(1f).heightIn(max=156.dp),singleLine=false,minLines=1)
    IconButton(onClick={
     if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginSpeech()
     else microphone.launch(Manifest.permission.RECORD_AUDIO)
    },enabled=!s.loading&&!s.restoring){Icon(Icons.Outlined.Mic,"Planını sesle anlat")}
    FilledIconButton(onClick={sendSfx(Sfx.SEND);focusManager.clearFocus();keyboard?.hide();vm.send()},enabled=!s.loading&&!s.restoring&&s.input.isNotBlank(),colors=IconButtonDefaults.filledIconButtonColors(containerColor=Accent,contentColor=Background)){Icon(Icons.Outlined.ArrowUpward,"Mesajı gönder")}
   }
  }
 }
 reviewing?.let{(mid,index)->s.messages.firstOrNull{it.id==mid}?.suggestions?.getOrNull(index)?.let{suggestion->PlanSuggestionReview(suggestion.plan,{reviewing=null}){vm.reviseSuggestion(mid,index,it)}}}
 remembering?.let{(mid,index)->val message=s.messages.firstOrNull{it.id==mid};val suggestion=message?.memories?.getOrNull(index)
  if(suggestion!=null){LaunchedEffect(message.remembered){if(index in message.remembered)remembering=null};MemoryDialog(suggestion.text,previous=suggestion.before?.text,initialCloud=suggestion.before?.cloudApproved?:vm.syncActive(),canCloud=vm.canCloudMemory(),syncActive=vm.syncActive(),busy=memoryBusy,error=memoryError,onDismiss={remembering=null},onSave={value,cloud->vm.remember(mid,index,value,cloud)})}
 }
}
