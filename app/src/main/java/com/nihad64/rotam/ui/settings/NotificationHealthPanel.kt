package com.nihad64.rotam.ui.settings
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nihad64.rotam.notification.ReminderReceiver
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.theme.*

/** Everything a phone can do to stop a reminder from arriving, checked in one place. */
object NotificationHealth {
 fun xiaomi()=listOf(Build.MANUFACTURER,Build.BRAND).any{it.equals("xiaomi",true)||it.equals("redmi",true)||it.equals("poco",true)}
 fun exact(ctx:Context)=Build.VERSION.SDK_INT<31||ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
 fun battery(ctx:Context)=ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
 /** True when something the app can detect will likely block or delay reminders. */
 fun atRisk(ctx:Context,allowed:Boolean)=!allowed||!exact(ctx)||(xiaomi()&&!battery(ctx))
 fun open(ctx:Context,vararg intents:Intent):Boolean{
  for(i in intents)try{ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return true}catch(_:Exception){}
  return false
 }
 @SuppressLint("BatteryLife")
 fun requestBattery(ctx:Context)=open(ctx,Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:${ctx.packageName}")),Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
 fun autostart(ctx:Context)=open(ctx,
  Intent().setComponent(ComponentName("com.miui.securitycenter","com.miui.permcenter.autostart.AutoStartManagementActivity")),
  Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
  appDetails(ctx))
 fun miuiOtherPermissions(ctx:Context)=open(ctx,
  Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter","com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname",ctx.packageName),
  appDetails(ctx))
 fun unusedApps(ctx:Context)=open(ctx,IntentCompat.createManageUnusedAppRestrictionsIntent(ctx,ctx.packageName),appDetails(ctx))
 fun appDetails(ctx:Context)=Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${ctx.packageName}"))
 /** A real alarm a minute from now: it only arrives if background delivery works. */
 fun scheduleTest(ctx:Context){
  val pi=PendingIntent.getBroadcast(ctx,2,Intent(ctx,ReminderReceiver::class.java).setAction("test").setData(Uri.parse("rotam://test")),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  val alarms=ctx.getSystemService(AlarmManager::class.java);val at=System.currentTimeMillis()+60_000
  if(exact(ctx))try{alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);return}catch(_:SecurityException){}
  alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi)
 }
}

@Composable private fun HealthRow(ok:Boolean,title:String,detail:String,action:String?,onAction:()->Unit){
 Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.Top){
  Icon(if(ok)Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,null,tint=if(ok)Accent else Danger,modifier=Modifier.padding(top=2.dp).size(22.dp))
  Spacer(Modifier.width(12.dp))
  Column(Modifier.weight(1f)){
   Text(title,style=MaterialTheme.typography.titleSmall)
   Text(detail,color=SubtleText,style=MaterialTheme.typography.bodySmall)
   if(action!=null)TextButton(onClick=onAction,contentPadding=PaddingValues(0.dp)){Text(action)}
  }
 }
}

@Composable fun NotificationHealthPanel(enabled:Boolean,onEnabled:(Boolean)->Unit,allowed:Boolean,request:()->Unit){
 val ctx=LocalContext.current
 var tick by remember{mutableIntStateOf(0)}
 val lifecycle=LocalLifecycleOwner.current
 DisposableEffect(lifecycle){val o=LifecycleEventObserver{_,e->if(e==Lifecycle.Event.ON_RESUME)tick++};lifecycle.lifecycle.addObserver(o);onDispose{lifecycle.lifecycle.removeObserver(o)}}
 var testSent by remember{mutableStateOf(false)}
 val exact=remember(tick){NotificationHealth.exact(ctx)};val battery=remember(tick){NotificationHealth.battery(ctx)}
 RotamCard(Modifier.fillMaxWidth(),highlight=true){
  Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Plan hatırlatmaları",style=MaterialTheme.typography.titleMedium);Text("Saatli planlarda tam zamanında, saatsiz planlarda günde en fazla üç sakin özetle.",color=SubtleText,style=MaterialTheme.typography.bodySmall)};Switch(enabled,onEnabled)}
 }
 if(!enabled)return
 RotamCard(Modifier.fillMaxWidth()){
  Text("Bildirim kontrolü",style=MaterialTheme.typography.titleMedium)
  Text(if(NotificationHealth.atRisk(ctx,allowed))"Aşağıdaki işaretli ayarlar bildirimlerin gelmesini engelleyebilir."else"Telefonun hatırlatmalara hazır görünüyor.",color=SubtleText,style=MaterialTheme.typography.bodySmall)
  Spacer(Modifier.height(4.dp))
  HealthRow(allowed,"Bildirim izni",if(allowed)"Açık" else "Rotam bildirim gösteremiyor.",if(allowed)null else "İzin ver",request)
  HealthRow(exact,"Tam saatinde teslim",if(exact)"Açık" else "Hatırlatmalar gecikebilir.",if(exact)null else "Aç"){NotificationHealth.open(ctx,Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:${ctx.packageName}")),NotificationHealth.appDetails(ctx))}
  HealthRow(battery,"Pil kısıtlaması yok",if(battery)"Rotam arka planda durdurulmaz." else "Telefon, pil için Rotam'ı arka planda durdurabilir.",if(battery)null else "Kısıtlamayı kaldır"){NotificationHealth.requestBattery(ctx)}
  if(NotificationHealth.xiaomi()){
   HealthRow(false,"Otomatik başlatma (Xiaomi/Redmi)","Kapalıysa telefon yeniden başladığında veya Rotam kapatıldığında hatırlatmalar silinir. Listede Rotam'ı aç.","Otomatik başlatmayı aç"){NotificationHealth.autostart(ctx)}
   HealthRow(false,"Kilit ekranı ve arka plan (Xiaomi/Redmi)","Diğer izinler bölümünde \"Kilit ekranı\" ve \"Arka planda çalışırken yeni pencere aç\" izinlerini aç.","Diğer izinleri aç"){NotificationHealth.miuiOtherPermissions(ctx)}
  }
  HealthRow(false,"Kullanılmıyorsa duraklatma","Bu ayar açıksa telefon bir süre sonra izinleri geri alabilir. Kapalı olmalı.","Ayarı aç"){NotificationHealth.unusedApps(ctx)}
  Spacer(Modifier.height(6.dp))
  PrimaryButton(if(testSent)"Test 1 dakika içinde gelecek" else "Gerçek test başlat",{NotificationHealth.scheduleTest(ctx);testSent=true},Modifier.fillMaxWidth(),enabled=allowed&&!testSent)
  Text("Testi başlattıktan sonra ekranı kilitle. 1 dakika içinde bildirim gelirse hatırlatmalar çalışıyor demektir.",color=SubtleText,style=MaterialTheme.typography.bodySmall)
 }
}

/** Full page reached from the home warning, so a tester can fix delivery without hunting through settings. */
@Composable fun NotificationHealthScreen(vm:SettingsViewModel,onBack:()->Unit){
 val ctx=LocalContext.current
 val s by vm.settings.collectAsState()
 var allowed by remember{mutableStateOf(androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled())}
 val permission=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()){allowed=androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled()}
 val lifecycle=LocalLifecycleOwner.current
 DisposableEffect(lifecycle){val o=LifecycleEventObserver{_,e->if(e==Lifecycle.Event.ON_RESUME)allowed=androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled()};lifecycle.lifecycle.addObserver(o);onDispose{lifecycle.lifecycle.removeObserver(o)}}
 androidx.activity.compose.BackHandler(onBack=onBack)
 Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(start=20.dp,end=20.dp,top=16.dp,bottom=48.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  PageHeader("Hatırlatmalar",onBack=onBack)
  NotificationHealthPanel(s.remindersEnabled,vm::setReminders,allowed){
   if(!allowed&&Build.VERSION.SDK_INT>=33)permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
   else NotificationHealth.open(ctx,Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,ctx.packageName),NotificationHealth.appDetails(ctx))
  }
 }
}
