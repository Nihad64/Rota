package com.nihad64.rotam.ui.components
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.nihad64.rotam.R
import com.nihad64.rotam.data.prefs.Settings
val LocalRotamSettings=staticCompositionLocalOf { Settings() }

/** The Rotam sound kit. The same files ship on Mac and iPhone so every action sounds identical. */
enum class Sfx(val res:Int,val volume:Float){
 TAP(R.raw.rotam_tap,.5f),TOGGLE(R.raw.rotam_toggle,.55f),COMPLETE(R.raw.rotam_complete,.6f),
 DELETE(R.raw.rotam_delete,.6f),SEND(R.raw.rotam_send,.5f),ERROR(R.raw.rotam_error,.55f),SWOOSH(R.raw.rotam_swoosh,.45f)
}

/** One shared pool, loaded once. Sounds respect silent/vibrate mode and the user's sound setting. */
object RotamSound {
 private var pool:SoundPool?=null
 private val ids=HashMap<Sfx,Int>();private val ready=HashSet<Int>()
 private var audio:AudioManager?=null
 @Synchronized fun init(context:Context){
  if(pool!=null)return
  audio=context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  pool=SoundPool.Builder().setMaxStreams(3).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build().also{p->
   p.setOnLoadCompleteListener{_,id,status->if(status==0)synchronized(this){ready+=id}}
   Sfx.entries.forEach{ids[it]=p.load(context.applicationContext,it.res,1)}
  }
 }
 fun play(s:Sfx,settings:Settings){
  if(!settings.uiSounds||audio?.ringerMode!=AudioManager.RINGER_MODE_NORMAL)return
  val id=ids[s]?:return;if(id !in ready)return
  pool?.play(id,s.volume,s.volume,1,0,1f)
 }
}

enum class Haptic{TICK,CONFIRM,REJECT,HEAVY}
fun View.rotamHaptic(kind:Haptic,settings:Settings){
 if(!settings.haptics)return
 val api30=android.os.Build.VERSION.SDK_INT>=30
 performHapticFeedback(when(kind){Haptic.TICK->HapticFeedbackConstants.CLOCK_TICK;Haptic.CONFIRM->if(api30)HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY;Haptic.REJECT->if(api30)HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS;Haptic.HEAVY->HapticFeedbackConstants.LONG_PRESS})
}

/** Sound and touch together, so every surface uses the same pairing. */
@Composable fun rememberSfx():(Sfx)->Unit{
 val context=LocalContext.current;val view=LocalView.current;val settings=LocalRotamSettings.current
 LaunchedEffect(context){RotamSound.init(context)}
 return remember(view,settings){{s->
  RotamSound.play(s,settings)
  view.rotamHaptic(when(s){Sfx.COMPLETE,Sfx.SEND->Haptic.CONFIRM;Sfx.DELETE->Haptic.HEAVY;Sfx.ERROR->Haptic.REJECT;else->Haptic.TICK},settings)
 }}
}

@Composable fun rememberFeedback():()->Unit {
 val sfx=rememberSfx()
 return { sfx(Sfx.TAP) }
}

/** Local, optional success sound. Never overrides silent/vibrate mode. */
@Composable fun rememberCompletionFeedback():()->Unit {
 val sfx=rememberSfx()
 return { sfx(Sfx.COMPLETE) }
}
