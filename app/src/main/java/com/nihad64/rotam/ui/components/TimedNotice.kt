package com.nihad64.rotam.ui.components

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nihad64.rotam.ui.theme.*
import kotlinx.coroutines.delay

/** Wall-clock expiry is independent of OS animator scale and the circular decoration. */
@Composable fun TimedNotice(data:SnackbarData){
 val motion=rememberMotionEnabled()
 val currentMotion by rememberUpdatedState(motion)
 var progress by remember(data){mutableFloatStateOf(0f)}
 var seconds by remember(data){mutableIntStateOf(3)}
 LaunchedEffect(data){
  val start=SystemClock.elapsedRealtime()
  while(true){
   val elapsed=SystemClock.elapsedRealtime()-start
   if(elapsed>=3000){data.dismiss();break}
   progress=elapsed/3000f;seconds=(3-elapsed.toInt()/1000).coerceAtLeast(1)
   delay(if(currentMotion)16L else 100L)
  }
 }
 Snackbar(modifier=Modifier.padding(horizontal=16.dp,vertical=8.dp).testTag("timed-notice"),
  containerColor=SurfaceVariant,contentColor=Primary,shape=RoundedCornerShape(18.dp),
  action={data.visuals.actionLabel?.let{label->TextButton(onClick={data.performAction()}){Text(label,color=Accent)}}},
  dismissAction={Row(verticalAlignment=Alignment.CenterVertically){
   Box(Modifier.size(25.dp).clearAndSetSemantics{},contentAlignment=Alignment.Center){
    Canvas(Modifier.fillMaxSize()){
     drawCircle(Outline,style=Stroke(2.dp.toPx()))
     if(motion)drawArc(Accent,-90f,360*progress,false,style=Stroke(2.dp.toPx(),cap=StrokeCap.Round))
    }
    Text(seconds.toString(),style=MaterialTheme.typography.labelSmall,color=Primary)
   }
   IconButton(onClick={data.dismiss()}){Icon(Icons.Outlined.Close,"Bildirimi kapat",tint=SubtleText)}
  }}
 ){Text(data.visuals.message)}
}
