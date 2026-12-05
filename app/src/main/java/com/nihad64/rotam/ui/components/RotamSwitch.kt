package com.nihad64.rotam.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nihad64.rotam.ui.theme.*

/** Decorative switch; the containing full-width SwitchRow owns the accessible toggle action. */
@Composable fun RotamSwitch(checked:Boolean){
 val motion=rememberMotionEnabled()
 val offset by animateDpAsState(if(checked)22.dp else 2.dp,if(motion)spring(dampingRatio=0.95f,stiffness=1400f)else snap(),label="switch-thumb")
 val track by animateColorAsState(if(checked)Accent else SurfaceVariant,tween(if(motion)RotamMotion.Feedback else 0),label="switch-track")
 Box(Modifier.size(52.dp,44.dp),contentAlignment=Alignment.Center){
  Box(Modifier.size(50.dp,30.dp).background(track,CircleShape).border(1.dp,if(checked)Color.Transparent else Outline,CircleShape)){
   Box(Modifier.align(Alignment.CenterStart).offset(x=offset).size(26.dp).background(Color.White,CircleShape))
  }
 }
}
