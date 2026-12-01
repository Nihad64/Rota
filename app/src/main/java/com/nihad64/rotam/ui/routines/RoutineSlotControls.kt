package com.nihad64.rotam.ui.routines
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nihad64.rotam.AppContainer
import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.domain.usecase.RoutineSlots
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.launch
@OptIn(ExperimentalLayoutApi::class)
@Composable fun RoutineSlotControls(c:AppContainer,p:Plan){
 val times=RoutineSlots.times(p);if(times.isEmpty())return
 val scope=rememberCoroutineScope();var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)}
 FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){times.forEach{time->FilterChip(selected=RoutineSlots.checked(p,time),onClick={if(!busy){busy=true;scope.launch{try{c.planRepo.routineSlot(p,time,!RoutineSlots.checked(p,time));c.scheduler.rescheduleAll()}catch(e:Exception){error=e.message}finally{busy=false}}}},enabled=!busy,label={Text(time)},leadingIcon={Checkbox(RoutineSlots.checked(p,time),null)},modifier=Modifier.heightIn(min=48.dp))}}
 error?.let{Text(it,color=Danger)}
}
