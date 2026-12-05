package com.nihad64.rotam.ui.theme

import androidx.compose.animation.animateContentSize
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.nihad64.rotam.ui.components.LocalRotamSettings

object RotamMotion {
 const val Feedback=80
 const val Replace=120
 const val Navigate=170
 const val Exit=100
}

/** Follow OS motion preferences without depending on animation completion for state. */
@Composable fun rememberMotionEnabled():Boolean {
 val resolver=LocalContext.current.contentResolver
 val preference=LocalRotamSettings.current.animations
 fun enabled()=Settings.Global.getFloat(resolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f
 var systemEnabled by remember(resolver){mutableStateOf(enabled())}
 DisposableEffect(resolver){
  val observer=object:ContentObserver(Handler(Looper.getMainLooper())){
   override fun onChange(selfChange:Boolean){systemEnabled=enabled()}
  }
  resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),false,observer)
  onDispose{resolver.unregisterContentObserver(observer)}
 }
 return preference&&systemEnabled
}

/** Shared disclosure motion. OS animator scale and in-app preference are always respected. */
@Composable fun androidx.compose.ui.Modifier.rotamContentMotion():androidx.compose.ui.Modifier {
 val enabled=rememberMotionEnabled()
 return if(enabled)this.then(androidx.compose.ui.Modifier.animateRotamSize())else this
}
private fun androidx.compose.ui.Modifier.animateRotamSize()=animateContentSize(
 animationSpec=androidx.compose.animation.core.spring(dampingRatio=1f,stiffness=1400f)
)
