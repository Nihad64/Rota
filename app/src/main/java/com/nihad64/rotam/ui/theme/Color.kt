package com.nihad64.rotam.ui.theme
import androidx.compose.ui.graphics.Color
import com.nihad64.rotam.data.model.Category
/** Semantic colors shared across screens; accent is reserved for actions and selection. */
object Appearance {
 private val selection = androidx.compose.runtime.mutableStateOf("system")
 private val systemNight = androidx.compose.runtime.mutableStateOf(false)
 val mode get() = selection.value
 val night get() = if(mode=="system")systemNight.value else mode=="dark"
 fun updateSystem(value:Boolean){systemNight.value=value}
 fun load(context:android.content.Context) {
  val prefs=context.getSharedPreferences("appearance",0)
  selection.value=prefs.getString("mode",null)?:if(prefs.contains("night")){if(prefs.getBoolean("night",false))"dark"else"light"}else"system"
  systemNight.value=context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK==android.content.res.Configuration.UI_MODE_NIGHT_YES
 }
 fun select(context:android.content.Context,night:Boolean)=selectMode(context,if(night)"dark"else"light")
 fun selectMode(context:android.content.Context,value:String) {
  require(value in listOf("light","dark","system"));selection.value=value
  context.getSharedPreferences("appearance",0).edit().putString("mode",value).putBoolean("night",night).apply()
  com.nihad64.rotam.widget.TodayWidget.refresh(context.applicationContext)
 }
}
val Primary get() = if (Appearance.night) Color(0xFFF5F5F7) else Color(0xFF1D1D1F)
val PrimaryVariant get() = Primary
// A darker text accent keeps small labels readable against white.
val Accent get() = if (Appearance.night) Color(0xFFFF9F0A) else Color(0xFFA84C00)
val Background get() = if (Appearance.night) Color(0xFF18181A) else Color(0xFFFFFFFF)
val Surface get() = if (Appearance.night) Color(0xFF252527) else Color(0xFFF5F5F7)
val HeroSurface get() = Surface
val RouteSurface get() = if(Appearance.night)Surface else Color(0xFFF5D5B7)
val ReviewYes get() = if(Appearance.night)Color(0xFF70D99A)else Color(0xFF16733B)
val ReviewDelete get() = if(Appearance.night)Color(0xFFF2A900)else Color(0xFFA85B00)
val SurfaceVariant get() = if (Appearance.night) Color(0xFF303034) else Color(0xFFEEEEF0)
val Outline get() = if (Appearance.night) Color(0xFF3B3B40) else Color(0xFFE4E4E7)
val OnBackground get()=Primary
val OnSurface get()=Primary
val SubtleText get() = if (Appearance.night) Color(0xFFA4A4AC) else Color(0xFF6D6D73)
val Lilac get() = Surface
val Success get() = Accent
val Danger get() = if (Appearance.night) Color(0xFFFFAAA1) else Color(0xFFB3261E)
val BrandAmber get()=if(Appearance.night)Color(0xFFFF9F0A)else Color(0xFFE88926)
val ActionFill get() = BrandAmber
val ActionInk get() = Color(0xFF241407)
val CategoryKitap=SubtleText;val CategoryIs=SubtleText;val CategoryVideoEdit=SubtleText;val CategorySpor=SubtleText
val CategoryIbadet=SubtleText;val CategoryRandevu=SubtleText;val CategoryYemek=SubtleText;val CategoryKisisel=SubtleText
fun Category.color()=SubtleText
