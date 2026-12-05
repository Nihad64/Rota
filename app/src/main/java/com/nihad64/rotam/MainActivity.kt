package com.nihad64.rotam
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.nihad64.rotam.ui.RotamRoot
import com.nihad64.rotam.ui.theme.RotamTheme
class MainActivity:ComponentActivity(){
 private var launchRequest by androidx.compose.runtime.mutableStateOf<android.content.Intent?>(null)
 override fun onNewIntent(intent:android.content.Intent){super.onNewIntent(intent);setIntent(intent);launchRequest=android.content.Intent(intent)}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);launchRequest=intent;com.nihad64.rotam.ui.theme.Appearance.load(this);setContent{val night=com.nihad64.rotam.ui.theme.Appearance.night;androidx.compose.runtime.SideEffect { val bars=if(night)SystemBarStyle.dark(0) else SystemBarStyle.light(0,0);enableEdgeToEdge(statusBarStyle=bars,navigationBarStyle=bars) };RotamTheme{com.nihad64.rotam.ui.components.FullPageLayer{RotamRoot(launchRequest)}}}}
 override fun onResume(){super.onResume();lifecycleScope.launch{runCatching{RotamApp.container.initialize();RotamApp.container.scheduler.clearDelivered();RotamApp.container.scheduler.rescheduleAll();RotamApp.container.sync.request()}}}
}
