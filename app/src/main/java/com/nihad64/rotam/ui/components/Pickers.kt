package com.nihad64.rotam.ui.components
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.font.FontWeight
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.*
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DateChooser(value:String,onDismiss:()->Unit,onSelect:(String)->Unit){val date=runCatching{LocalDate.parse(value)}.getOrDefault(LocalDate.now());val state=rememberDatePickerState(initialSelectedDateMillis=date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());DatePickerDialog(onDismissRequest=onDismiss,confirmButton={TextButton(onClick={state.selectedDateMillis?.let{onSelect(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString())};onDismiss()}){Text("Seç")}},dismissButton={TextButton(onClick=onDismiss){Text("Vazgeç")}}){DatePicker(state)}}

/** A real snapping selector. The highlighted row is the value that will be saved. */
@Composable private fun ClockWheel(value:Int,count:Int,label:String,onChange:(Int)->Unit){
 val state=rememberLazyListState(initialFirstVisibleItemIndex=value)
 val haptic=LocalHapticFeedback.current;val scope=rememberCoroutineScope()
 var primed by remember{mutableStateOf(false)}
 LaunchedEffect(state){snapshotFlow{val info=state.layoutInfo;info.visibleItemsInfo.minByOrNull{kotlin.math.abs((it.offset+it.size/2)-(info.viewportEndOffset+info.viewportStartOffset)/2)}?.index}.distinctUntilChanged().collect{index->if(index!=null){onChange(index);if(primed&&state.isScrollInProgress)haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);primed=true}}}
 Column(Modifier.width(100.dp).testTag(if(label=="Saat")"clock-hour"else"clock-minute"),horizontalAlignment=Alignment.CenterHorizontally){Text(label,style=MaterialTheme.typography.labelMedium,color=SubtleText)
  Box(Modifier.height(240.dp),contentAlignment=Alignment.Center){
   Box(Modifier.fillMaxWidth().height(48.dp).background(ActionFill.copy(alpha=.13f),RoundedCornerShape(14.dp)))
   LazyColumn(state=state,flingBehavior=rememberSnapFlingBehavior(state),contentPadding=PaddingValues(vertical=96.dp),modifier=Modifier.fillMaxSize()){
    items(count){i->Box(Modifier.fillMaxWidth().height(48.dp).clickable{scope.launch{state.animateScrollToItem(i)}},contentAlignment=Alignment.Center){Text("%02d".format(i),style=MaterialTheme.typography.headlineMedium,fontWeight=if(i==value)FontWeight.Bold else FontWeight.Normal,color=if(i==value)Primary else SubtleText.copy(alpha=.55f))}}
   }
  }
 }
}
@Composable fun WheelClock(hour:Int,minute:Int,onHour:(Int)->Unit,onMinute:(Int)->Unit){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){ClockWheel(hour,24,"Saat",onHour);Text(":",Modifier.padding(horizontal=12.dp),style=MaterialTheme.typography.headlineMedium,color=Accent);ClockWheel(minute,60,"Dakika",onMinute)}}
@Composable fun TimeChooser(value:String?,label:String,onDismiss:()->Unit,onSelect:(String?)->Unit){
 val initial=remember{runCatching{LocalTime.parse(value)}.getOrDefault(LocalTime.now())};var hour by remember{mutableIntStateOf(initial.hour)};var minute by remember{mutableIntStateOf(initial.minute)}
 AlertDialog(onDismissRequest=onDismiss,containerColor=Surface,shape=RoundedCornerShape(28.dp),title={Text(label)},text={Column{WheelClock(hour,minute,{hour=it},{minute=it});if(value!=null)TextButton(onClick={onSelect(null);onDismiss()}){Text("Saati kaldır")}}},confirmButton={TextButton(onClick={onSelect("%02d:%02d".format(hour,minute));onDismiss()}){Text("Seç")}},dismissButton={TextButton(onClick=onDismiss){Text("Vazgeç")}})
}
@Composable fun PostponeChooser(title:String,busy:Boolean=false,error:String?=null,untimed:Boolean=false,onDismiss:()->Unit,onConfirm:(LocalDate,String?)->Unit){
 val now=remember{LocalDateTime.now()};var withTime by remember{mutableStateOf(!untimed)};var day by remember{mutableStateOf(now.toLocalDate())};var hour by remember{mutableIntStateOf(now.hour)};var minute by remember{mutableIntStateOf(now.minute)};var calendar by remember{mutableStateOf(false)}
 AlertDialog(modifier=Modifier.testTag("postpone-dialog"),onDismissRequest={if(!busy)onDismiss()},containerColor=Surface,shape=RoundedCornerShape(28.dp),title={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Ne zamana?",style=MaterialTheme.typography.headlineSmall);Text(title,style=MaterialTheme.typography.bodyMedium,color=SubtleText)}},text={Column(horizontalAlignment=Alignment.CenterHorizontally){FilledTonalButton(onClick={calendar=true},enabled=!busy){Icon(Icons.Outlined.CalendarMonth,null);Spacer(Modifier.width(8.dp));Text(day.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM EEEE",java.util.Locale.forLanguageTag("tr"))))};Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){Text("Saat belirle",modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleSmall);Switch(withTime,{withTime=it},enabled=!busy)};if(withTime)WheelClock(hour,minute,{hour=it},{minute=it}) else Text("Gün içinde, saatsiz. Sabah, öğlen ve akşam özetlerinde hatırlatılır.",color=SubtleText,style=MaterialTheme.typography.bodySmall);error?.let{Text(it,color=Danger)}}},confirmButton={TextButton(onClick={onConfirm(day,if(withTime)"%02d:%02d".format(hour,minute) else null)},enabled=!busy){Text(if(busy)"Kaydediliyor…"else"Ertele")}},dismissButton={TextButton(onClick=onDismiss,enabled=!busy){Text("Vazgeç")}})
 if(calendar)DateChooser(day.toString(),{calendar=false}){day=LocalDate.parse(it)}
}
