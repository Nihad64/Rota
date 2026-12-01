package com.nihad64.rotam.ui.settings
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.NotificationCompat
import com.nihad64.rotam.R
import com.nihad64.rotam.notification.Notifications
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.theme.*
@Composable fun NotificationHealthPanel(enabled:Boolean,onEnabled:(Boolean)->Unit,allowed:Boolean,request:()->Unit){
 val ctx=LocalContext.current
 var expanded by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)}
 fun open(intent:Intent){try{ctx.startActivity(intent)}catch(_:Exception){error="Bu telefon ilgili ayarı doğrudan açamıyor. Uygulama bilgileri → Pil bölümünden kontrol edebilirsin."}}
 RotamCard(Modifier.fillMaxWidth(),highlight=true){Row{Column(Modifier.weight(1f)){Text("Plan hatırlatmaları",style=MaterialTheme.typography.titleMedium);Text("Seçtiğin gün ve saatte hatırlatır.",color=SubtleText)};Switch(enabled,onEnabled)};Text(if(allowed)"Telefon bildirimlerine izin veriyor."else"Telefon bildirim izni gerekiyor.",color=SubtleText);if(!allowed)TextButton(onClick=request){Text("Bildirim izni ver")}}
 TextButton(onClick={expanded=!expanded}){Text(if(expanded)"Kontrolü kapat"else"Bildirim ulaşmıyorsa kontrol et")}
 if(expanded)RotamCard(Modifier.fillMaxWidth()){
  val exact=Build.VERSION.SDK_INT<31||ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
  Text("Zamanlama · "+if(exact)"Tam saat izni açık"else"Tam saat izni kapalı",style=MaterialTheme.typography.titleMedium)
  if(!exact)TextButton(onClick={open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:${ctx.packageName}")))}){Text("Zamanlama iznini aç")}
  val power=ctx.getSystemService(PowerManager::class.java)
  Text(if(power.isIgnoringBatteryOptimizations(ctx.packageName))"Pil kısıtlaması uygulanmıyor."else"Pil tasarrufu arka planda teslimi geciktirebilir.",color=SubtleText)
  TextButton(onClick={open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${ctx.packageName}")))}){Text("Telefonun uygulama ayarları")}
  if(Build.MANUFACTURER.equals("xiaomi",true)||Build.MANUFACTURER.equals("redmi",true)){
   Text("Redmi / Xiaomi: Uygulama bilgileri → Pil tasarrufu → Kısıtlama yok ve Arka planda otomatik başlat seçeneklerini kontrol et. Bu seçimler Android bildirim izninden ayrıdır.",color=SubtleText)
   TextButton(onClick={open(Intent().setComponent(android.content.ComponentName("com.miui.securitycenter","com.miui.permcenter.autostart.AutoStartManagementActivity")))}){Text("Otomatik başlat ayarları")}
  }
  TextButton(enabled=allowed,onClick={try{NotificationManagerCompat.from(ctx).notify("rotam-test",1,NotificationCompat.Builder(ctx,Notifications.CHANNEL_REMINDERS).setSmallIcon(R.drawable.ic_notification).setContentTitle("Rotam").setContentText("Test bildirimi ulaştı.").setAutoCancel(true).build())}catch(_:Exception){error="Telefon bildirim iznini kontrol et."}}){Text("Test bildirimi gönder")}
  Text("Bu test anlık teslimi kontrol eder. Arka plan kısıtları telefon tarafından yönetilir.",color=SubtleText,style=MaterialTheme.typography.bodySmall)
  error?.let{Text(it,color=Danger)}
 }
}
