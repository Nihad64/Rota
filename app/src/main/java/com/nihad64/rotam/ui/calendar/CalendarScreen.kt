package com.nihad64.rotam.ui.calendar
import com.nihad64.rotam.data.model.categoryLabel
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.data.model.Category
import com.nihad64.rotam.ui.TrFormat
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.theme.*
import java.time.LocalDate
@OptIn(ExperimentalLayoutApi::class)
@Composable fun CalendarScreen(vm:CalendarViewModel,onNewPlan:()->Unit,onEdit:(Long)->Unit,onProgress:()->Unit={}){val s by vm.state.collectAsStateWithLifecycle()
 val motion=rememberMotionEnabled()
 var showFilters by remember{mutableStateOf(false)}
 var category by remember{mutableStateOf<String?>(null)};var status by remember{mutableIntStateOf(0)}
 val visible=s.selectedPlans.filter{p->(category==null||p.category==category)&&when(status){1->!p.isCompleted&&!p.isSkipped;2->p.isCompleted;3->p.isSkipped;else->true}}
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(24.dp,12.dp,24.dp,48.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
 item{PageHeader("Takvim",action={TextButton(onClick=onProgress){Text("Gün dökümü",color=Accent)}})}
 item{SegmentedToggle(CalendarMode.entries.map{it.label},s.mode.ordinal,{vm.setMode(CalendarMode.entries[it])})}
 item{Row(verticalAlignment=Alignment.CenterVertically){IconButton(onClick={vm.shift(-1)}){Icon(Icons.Outlined.ChevronLeft,"Önceki dönem")};Text(if(s.mode==CalendarMode.YEAR)s.anchor.year.toString()else TrFormat.monthYear(s.anchor),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));IconButton(onClick={vm.shift(1)}){Icon(Icons.Outlined.ChevronRight,"Sonraki dönem")}}}
 item(key="calendar-grid"){
  AnimatedContent(targetState=s.mode to s.anchor,transitionSpec={fadeIn(tween(if(motion)RotamMotion.Replace else 0)) togetherWith fadeOut(tween(if(motion)RotamMotion.Exit else 0)) using SizeTransform{_,_->tween(if(motion)RotamMotion.Navigate else 0)}},label="calendar-period"){(mode,anchor)->
   if(mode==CalendarMode.MONTH||mode==CalendarMode.WEEK){
  val start=if(mode==CalendarMode.MONTH)anchor.withDayOfMonth(1).minusDays((anchor.withDayOfMonth(1).dayOfWeek.value-1).toLong())else anchor.minusDays((anchor.dayOfWeek.value-1).toLong())
  val count=if(mode==CalendarMode.MONTH)42 else 7
  Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
   Row{TrFormat.dayShort.forEach{Text(it,style=MaterialTheme.typography.labelSmall,color=SubtleText,modifier=Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)}}
   repeat(count/7){week->Row{repeat(7){off->val d=start.plusDays((week*7+off).toLong());val isSelected=d==s.selected
    Column(Modifier.weight(1f).heightIn(min=48.dp).clip(RoundedCornerShape(16.dp)).background(if(isSelected)Accent else if(d==LocalDate.now())Surface else Background).clickable{vm.select(d)}.semantics(mergeDescendants=true){contentDescription=TrFormat.full(d)+(if(d in s.plannedDays)", tek seferlik plan var"else"");selected=isSelected}.padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally){Text(d.dayOfMonth.toString(),color=if(isSelected)Background else if(d.month!=anchor.month)SubtleText else Primary,style=MaterialTheme.typography.bodyMedium);Spacer(Modifier.height(4.dp));Box(Modifier.size(3.dp).clip(CircleShape).background(if(d in s.plannedDays){if(isSelected)Background else Accent}else androidx.compose.ui.graphics.Color.Transparent))}
   }}}
  }
 }
  }
 }
 if(s.mode==CalendarMode.YEAR)items((1..12).toList()){month->DetailRow(TrFormat.months[month-1],"${s.monthCounts[month]?:0} plan"){vm.openMonth(month)}}else{
 item{HorizontalDivider(color=Outline);Spacer(Modifier.height(8.dp));SectionTitle(TrFormat.dayMonth(s.selected),trailing={Row{IconButton(onClick={showFilters=!showFilters}){Icon(Icons.Outlined.FilterList,"Filtreler",tint=if(category!=null||status!=0)Accent else SubtleText)};TextButton(onClick=onNewPlan){Text("Plan ekle")}}})}
 if(showFilters)item{FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("Tümü","Bekleyen","Tamamlanan","Atlanan").forEachIndexed{i,label->SelectChip(label,status==i,{status=i})}}}
 if(showFilters)item{FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){SelectChip("Her kategori",category==null,{category=null});s.selectedPlans.map{it.category}.distinct().sortedBy{categoryLabel(it)}.forEach{cat->SelectChip(categoryLabel(cat),category==cat,{category=cat})}}}
 if(visible.isEmpty())item{EmptyState(if(s.selectedPlans.isEmpty())"Bu gün henüz boş."else"Bu filtrede plan yok.","Saatli veya saatsiz bir plan ekleyebilir ya da filtreyi değiştirebilirsin.","Plan ekle",onNewPlan)}
 items(visible,key={it.uid}){p->
  val color=if(p.isCompleted||p.seriesId!=0L)Lilac else HeroSurface
  PlanCard(p,{vm.toggle(p)},{onEdit(p.id)},Modifier.clip(RoundedCornerShape(14.dp)).background(color).padding(horizontal=12.dp))
 }
 if(s.mode==CalendarMode.DAY||s.mode==CalendarMode.WEEK)item{DayTimeline(visible,s.selected,onEdit)}
 }
 }
}
