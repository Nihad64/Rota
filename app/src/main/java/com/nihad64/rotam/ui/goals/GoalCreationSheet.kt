package com.nihad64.rotam.ui.goals
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip

import androidx.compose.foundation.layout.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.data.repository.GoalDraft
import com.nihad64.rotam.data.repository.removeGoal
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.newplan.RotamField
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun GoalCreationSheet(vm:GoalsViewModel,onDismiss:()->Unit,onManual:()->Unit,onSaved:(String)->Unit,existing:com.nihad64.rotam.data.model.Goal?=null,initialDraft:GoalDraft?=null){
 var ai by rememberSaveable{mutableStateOf(true)};var text by rememberSaveable{mutableStateOf("")};var conversation by rememberSaveable{mutableStateOf("")};var raw by rememberSaveable{mutableStateOf(initialDraft?.json?.toString()?:"")};var draftUid by rememberSaveable{mutableStateOf(initialDraft?.uid?:"")}
 var working by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)};var accepted by rememberSaveable{mutableStateOf(listOf<String>())};var scheduled by rememberSaveable{mutableStateOf(listOf<String>())};var revision by remember{mutableIntStateOf(0)};var dates by rememberSaveable{mutableStateOf(mapOf<String,String>())}
 val context=LocalContext.current
 val voice=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){result->result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let{heard->text=listOf(text,heard).filter{it.isNotBlank()}.joinToString(" ")}}
 val scope=rememberCoroutineScope();val w by vm.workspace.collectAsStateWithLifecycle();val draft=remember(raw,revision){if(raw.isBlank())null else runCatching{GoalDraft(org.json.JSONObject(raw),draftUid)}.getOrNull()}
 fun update(d:GoalDraft){raw=d.json.toString();revision++}
 FullPage(if(existing!=null)"Yol haritasını güncelle" else "Hedef ekle",onClose={if(!working)onDismiss()},dirty=text.isNotBlank()||raw.isNotBlank(),action={TextButton(onClick=onManual,enabled=!working){Text("Kendin oluştur",color=Accent)}}){
  val sendSfx=rememberSfx()
  val composing=ai&&(draft==null||draft.goals.isEmpty())
  val send:()->Unit={val owner=vm.c.account.account.value?.uid;if(owner==null){error="Rotam AI için hesabınla giriş yap. Elle oluşturma çevrimdışıyken de kullanılabilir."}else{working=true;error=null;scope.launch{try{val facts=existing?.let{g->"Seçilen hedefin yol haritasını güncellemek için yalnız yeni yararlı adımlar ve isteğe bağlı rutinler öner. Mevcut işleri silme/çoğaltma. Ana hedefin mode ve unit değerini koru. Mevcut veri: ${g.title}; ${g.details}; ${com.nihad64.rotam.data.repository.GoalTracking.summary(g,w.records,w.plans)}; adımlar ${com.nihad64.rotam.data.repository.GoalTracking.steps(g,w.records).map{com.nihad64.rotam.data.repository.GoalTracking.fields(it).optString("title")}}\n"}?:"";val request=facts+conversation+"\n"+text;val d=vm.c.gemini.goalDraft(request,w.plans,owner);conversation=request+"\n"+d.json.optString("question");draftUid=d.uid;raw=d.json.toString();accepted=emptyList();scheduled=emptyList()}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error=e.message?:"AI bağlantısı kurulamadı. Yazdıkların korunuyor."}finally{working=false}}}}
  Column(Modifier.fillMaxSize()){
  Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=12.dp).padding(top=8.dp,bottom=24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
   if(draft==null){Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(HeroSurface).padding(24.dp),verticalArrangement=Arrangement.spacedBy(18.dp)){Icon(Icons.Outlined.Flag,null,tint=Accent);Text("Neye ulaşmak istiyorsun?",style=MaterialTheme.typography.headlineLarge);Text("Hedefini, şu an nerede olduğunu ve ne sıklıkla çalışabileceğini anlat. Kaydetmeden önce her şeyi düzenleyebilirsin.",color=SubtleText,style=MaterialTheme.typography.bodyLarge)}
    if(ai&&text.isBlank()){Text("Hedef örnekleri",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(top=12.dp));listOf("Bu ay bir kitabı bitirmek istiyorum, günde 20 sayfa okuyabilirim","3 ayda 300 euro biriktirmek istiyorum","Haftada 3 gün 30 dakika yürüyüş yapmak istiyorum").forEach{q->OutlinedButton(onClick={text=q},modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(16.dp),shape=RoundedCornerShape(20.dp)){Text(q,modifier=Modifier.weight(1f),color=Accent);Icon(Icons.Outlined.NorthWest,null,Modifier.size(18.dp),tint=Accent)}}}}
   if(!ai){Text("Bir fikirle başla, ayrıntıları sonra ekle.",color=SubtleText);PrimaryButton("Rotam AI ile oluştur",{ai=true});OutlinedButton(onClick=onManual,modifier=Modifier.fillMaxWidth()){Text("Kendim oluşturacağım")}}
   else if(draft==null||draft.goals.isEmpty()){
    draft?.json?.optString("question")?.takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.titleMedium)}

    if(working)Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp);Text("Yol haritan hazırlanıyor…",color=SubtleText)}


   }else{
    Text("Taslak · henüz kaydedilmedi",color=SubtleText)
    draft.goals.forEach{g->val id=g.getString("id");RotamField(g.getString("title"),{g.put("title",it);update(draft)},if(g.isNull("parentId")||!g.has("parentId"))"Ana hedef"else"Alt hedef",Modifier.fillMaxWidth());if(g.optString("mode")!="steps")Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){RotamField(g.optInt("target",1).toString(),{g.put("target",it.toIntOrNull()?:0);update(draft)},"Hedef miktarı",Modifier.weight(1f),number=true);RotamField(g.optString("unit"),{g.put("unit",it);update(draft)},"Birim",Modifier.weight(1f))};RotamField(g.optString("deadline"),{g.put("deadline",it);update(draft)},"Bitiş tarihi · isteğe bağlı",Modifier.fillMaxWidth());if(g.nullStringCompat("parentId")!=null)TextButton(onClick={draft.removeGoal(id);update(draft)}){Text("Alt hedefi kaldır")}}
    TextButton(onClick={val root=draft.goals.first{it.nullStringCompat("parentId")==null};draft.json.put("goals",JSONArray(draft.goals+org.json.JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("parentId",root.getString("id")).put("title","Yeni alt hedef").put("mode","steps").put("target",1).put("unit","adım").put("period","weekly").put("deadline","").put("reason","")));update(draft)}){Text("Alt hedef ekle")}
    draft.goals.filter{it.optString("mode")=="amount"}.forEach{g->RotamField(g.optString("current","0"),{g.put("current",it.toDoubleOrNull()?:0);update(draft)},"Şu anki miktar · ${g.optString("unit")}",Modifier.fillMaxWidth(),number=true);RotamField(g.optString("dailyTarget","0"),{g.put("dailyTarget",it.toDoubleOrNull()?:0);update(draft)},"Her gün · ${g.optString("unit")}",Modifier.fillMaxWidth(),number=true)}
    if(draft.steps.isNotEmpty())Text("Adımlar",style=MaterialTheme.typography.titleLarge)
    draft.steps.forEach{s->val id=s.getString("id");Column{var menu by remember(id){mutableStateOf(false)};Box{TextButton(onClick={menu=true}){Text(draft.goals.firstOrNull{it.optString("id")==s.optString("goalId")}?.optString("title")?:"Bağlı hedef")};DropdownMenu(menu,{menu=false}){draft.goals.forEach{g->DropdownMenuItem(text={Text(g.getString("title"))},onClick={s.put("goalId",g.getString("id"));s.put("dependsOn",JSONArray());menu=false;update(draft)})}}};RotamField(s.getString("title"),{s.put("title",it);update(draft)},if(s.optBoolean("criterion"))"Başarı ölçütü"else"Adım",Modifier.fillMaxWidth());Row{TextButton(onClick={scheduled=if(id in scheduled)scheduled-id else scheduled+id}){Text(if(id in scheduled)"Bugün’e eklenecek"else"Bugün’e al")};TextButton(onClick={val next=draft.steps.filter{it.getString("id")!=id};next.forEach{r->r.put("dependsOn",JSONArray(com.nihad64.rotam.data.repository.GoalGraph.strings(r,"dependsOn").filter{it!=id}))};draft.json.put("steps",JSONArray(next));scheduled=scheduled-id;update(draft)}){Text("Kaldır")}};if(id in scheduled)RotamField(dates[id]?:LocalDate.now().toString(),{dates=dates+(id to it)},"Plan günü · YYYY-MM-DD",Modifier.fillMaxWidth())}}
    TextButton(onClick={draft.json.put("steps",JSONArray(draft.steps+org.json.JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("goalId",draft.goals.first().getString("id")).put("title","Yeni adım").put("minutes",0).put("dependsOn",JSONArray())));update(draft)}){Text("Adım ekle")}
    if(draft.routines.isNotEmpty()){Text("Önerilen rutinler",style=MaterialTheme.typography.titleLarge);draft.routines.forEach{r->val id=r.getString("id");Row{Checkbox(id in accepted,{accepted=if(it)accepted+id else accepted-id});Text(r.getString("title"),modifier=Modifier.weight(1f))}}}
    PrimaryButton(if(working)"Kaydediliyor…"else"Hedefi kaydet",{working=true;error=null;scope.launch{try{draft.validate();val id=draft.approve(vm.c.db,accepted.toSet(),scheduled.filter{id->draft.steps.any{it.optString("id")==id}}.associateWith{dates[it]?:LocalDate.now().toString()},existing);vm.c.scheduler.rescheduleAll();onSaved(id)}catch(e:Exception){error=e.message?:"Taslak kaydedilemedi. Hiçbir eksik kayıt oluşturulmadı."}finally{working=false}}},enabled=!working)
    TextButton(onClick={raw=""},enabled=!working){Text("İsteği yeniden düzenle")}
   }
   error?.let{Text(it,color=Danger)}
  }
  if(composing)Row(Modifier.padding(start=12.dp,end=12.dp,bottom=20.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
   RotamField(text,{text=it},"Yaz veya söyle…",Modifier.weight(1f).heightIn(max=156.dp),singleLine=false,minLines=1)
   IconButton(enabled=!working,onClick={try{voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"tr-TR"))}catch(_:Exception){error="Ses tanıma kullanılamıyor. Yazarak devam edebilirsin."}}){Icon(Icons.Outlined.Mic,"Hedefini sesle anlat")}
   FilledIconButton(onClick={sendSfx(Sfx.SEND);send()},enabled=text.isNotBlank()&&!working,colors=IconButtonDefaults.filledIconButtonColors(containerColor=Accent,contentColor=Background)){if(working)CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp,color=Background)else Icon(Icons.Outlined.ArrowUpward,"Taslak hazırla")}
  }
  }
 }
}

private fun org.json.JSONObject.nullStringCompat(key:String):String?=if(!has(key)||isNull(key)||optString(key).isBlank())null else optString(key)
