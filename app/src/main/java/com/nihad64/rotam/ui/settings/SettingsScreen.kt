package com.nihad64.rotam.ui.settings

import android.content.Intent
import android.Manifest
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.LocalTime
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import com.nihad64.rotam.data.sync.*
import org.json.JSONObject
import com.nihad64.rotam.ui.memory.MemoryDialog
import com.nihad64.rotam.data.model.UserMemory
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.BuildConfig
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.home.RotamLogo
import com.nihad64.rotam.ui.newplan.RotamField
import com.nihad64.rotam.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel, onStats: ()->Unit, onSearch: ()->Unit) {
    var reportText by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(page){vm.message.value=null}
    BackHandler(page!=null){page=null}
    val s by vm.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val pending by vm.pending.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val cloud by vm.cloudStatus.collectAsStateWithLifecycle()
    val preferenceStatus by vm.preferenceStatus.collectAsStateWithLifecycle()
    val preferencesEnabled by vm.preferencesEnabled.collectAsStateWithLifecycle()
    var confirmPreferences by remember{mutableStateOf(false)}
    var confirmCloud by remember { mutableStateOf(false) }
    var confirmAi by remember { mutableStateOf(false) }
    val memories by vm.memories.collectAsStateWithLifecycle()
    val memoryDraft by vm.memoryDraft.collectAsStateWithLifecycle()
    var deletingMemory by remember{mutableStateOf<UserMemory?>(null)}
    val authBusy by vm.authBusy.collectAsStateWithLifecycle()
    val authMessage by vm.authMessage.collectAsStateWithLifecycle()
    var quietTarget by remember { mutableStateOf<String?>(null) }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){it?.let(vm::export)}
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){it?.let(vm::preview)}
    var notificationsAllowed by remember{mutableStateOf(NotificationManagerCompat.from(ctx).areNotificationsEnabled())}
    val notificationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){notificationsAllowed=NotificationManagerCompat.from(ctx).areNotificationsEnabled()}
    val lifecycle=LocalLifecycleOwner.current
    DisposableEffect(lifecycle,ctx){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME)notificationsAllowed=NotificationManagerCompat.from(ctx).areNotificationsEnabled()};lifecycle.lifecycle.addObserver(observer);onDispose{lifecycle.lifecycle.removeObserver(observer)}}
    fun openNotificationSettings(){ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE,ctx.packageName))}
    fun clock(minutes:Int)="%02d:%02d".format(minutes/60,minutes%60)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeader(page ?: "Ayarlar",onBack=if(page!=null)({page=null})else null)
        if(page==null)Text("Rotam, senin istediğin gibi.",style=MaterialTheme.typography.bodyMedium,color=SubtleText)

        if(page=="Rotam hakkında") RotamCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RotamLogo(52.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Rotam", style = MaterialTheme.typography.titleLarge, color = OnBackground)
                    Text("Sürüm ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodySmall, color = SubtleText)
                }
            }
        }

        if(page==null) {
            Spacer(Modifier.height(4.dp))
            SettingsHero(Modifier.fillMaxWidth()) {
                Row(Modifier.testTag("account-settings-entry").clickable {page="Hesabım"}.padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    RotamLogo(44.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(account?.name ?: "Kendi ritmini kur.",style=MaterialTheme.typography.titleLarge)
                        Text(if(account!=null) "Google hesabınla bağlı" else "Hesabın ve sana ait tercihler",color=SubtleText,style=MaterialTheme.typography.bodyMedium)
                    }
                    Icon(Icons.Outlined.ChevronRight,"Hesabım",tint=Accent)
                }
            }
            SettingsGroup("TERCİHLER") {
                SettingsLink(Icons.Outlined.NotificationsActive,"Hatırlatmalar","Bildirimler ve sessiz saatler"){page="Hatırlatmalar"}
                HorizontalDivider(color=Outline)
                SettingsLink(Icons.Outlined.Palette,"Ses ve hareket","Onay sesi, titreşim ve animasyonlar"){page="Ses ve hareket"}
            }
            SettingsGroup("VERİLER VE GİZLİLİK") {
                SettingsLink(Icons.Outlined.CloudQueue,"Verilerim","Eşitleme ve yedekleme"){page="Verilerim"}
                HorizontalDivider(color=Outline)
                SettingsLink(Icons.Outlined.Shield,"Gizlilik ve hafıza","AI ile paylaşılanlar ve hatırlanan bilgiler"){page="Gizlilik"}
            }
            SettingsGroup("UYGULAMA") {
                SettingsLink(Icons.Outlined.Info,"Rotam hakkında","Sürüm ve yenilikler"){page="Rotam hakkında"}
                HorizontalDivider(color=Outline)
                SettingsLink(Icons.Outlined.ChatBubbleOutline,"Sorun bildir","Gördüğün sorunu paylaş"){page="Sorun bildir"}
            }
        }
        if(page=="Hesabım") {
        Section("Hesabım")
        Text(account?.email ?: "Planların bu cihazda saklanıyor.", color=SubtleText)
        DetailRow("Eşitleme ve yedekleme",when(cloud){is CloudStatus.Current->"Güncel";CloudStatus.Working->"Eşitleniyor…";is CloudStatus.Error->"Bağlantıyı kontrol et";else->"Yönet"}){page="Verilerim"}
        if(account==null) OutlinedButton(onClick={ vm.signIn(ctx) },enabled=!authBusy&&vm.accountConfigured) { Text(if(authBusy) "Google hesabı bekleniyor…" else "Google ile giriş yap") }
        else TextButton(onClick=vm::signOut,enabled=!busy) { Text("Çıkış yap") }
        if(authBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        authMessage?.let { Text(it, color=OnSurface, style=MaterialTheme.typography.bodyMedium) }
        if(!vm.accountConfigured) Text("Hesap hizmeti bu geliştirme derlemesinde henüz yapılandırılmadı.",color=SubtleText)

        }
        if(page=="Hatırlatmalar") {
        Section("Bildirimler")
        SwitchRow(Icons.Outlined.NotificationsActive, "Plan hatırlatmaları", "Her planın kendi hatırlatma seçimi uygulanır.", s.remindersEnabled, vm::setReminders)
        ActionRow(Icons.Outlined.Notifications,"Telefon bildirimleri",if(notificationsAllowed)"Bildirimler açık."else"Bildirim izni kapalı.",if(notificationsAllowed)"Yönet"else"İzin ver") {
            if(!notificationsAllowed&&Build.VERSION.SDK_INT>=33)notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)else openNotificationSettings()
        }
        if(!notificationsAllowed)TextButton(onClick={openNotificationSettings()}){Text("Telefon ayarlarını aç")}
        RotamCard(Modifier.fillMaxWidth()) {
            Text("Özel hatırlatmalarda varsayılan süre", style = MaterialTheme.typography.titleSmall, color = OnBackground)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5 to "5 dk", 15 to "15 dk", 30 to "30 dk", 60 to "1 saat").forEach { (m, l) ->
                    SelectChip("$l önce", s.reminderMinutes == m, { vm.setReminderMinutes(m) })
                }
            }
        }
        SwitchRow(Icons.Outlined.Bedtime, "Sessiz saatler", "${clock(s.quietStart)} – ${clock(s.quietEnd)} arası hatırlatmaları sessiz saatlerin sonuna taşı.", s.quietEnabled, vm::setQuiet)
        if(s.quietEnabled) {
            DetailRow("Sessiz saat başlangıcı",clock(s.quietStart)){quietTarget="start"}
            DetailRow("Sessiz saat bitişi",clock(s.quietEnd)){quietTarget="end"}
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val granted = vm.canScheduleExact()
            ActionRow(Icons.Outlined.AlarmOn, "Kesin bildirim zamanı",
                if (granted) "Kesin alarm izni açık. Telefonun pil ve bildirim ayarları da uygulanır." else "Bildirimlerin tam saatinde gelmesi için Android izni gerekli.",
                if (granted) "Açık" else "İzin ver") {
                ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
            }
        }


        val reminderError by vm.reminderError.collectAsStateWithLifecycle()
        reminderError?.let { Text(it,color=Danger);TextButton(onClick=vm::retryReminders){Text("Yeniden planla")} }

        }
        if(page=="Ses ve hareket") {
        Section("Geri bildirim")
        SwitchRow(Icons.Outlined.VolumeUp, "Onay sesleri", "Başarılı kayıtta kısa ses; telefonun sessiz modu korunur.", s.uiSounds, vm::setSounds)
        SwitchRow(Icons.Outlined.Vibration, "Titreşim", "Hafif dokunsal geri bildirim.", s.haptics, vm::setHaptics)

        SwitchRow(Icons.Outlined.Animation,"Animasyonlar","Kısa ekran ve grafik geçişleri.",s.animations,vm::setAnimations)

        }
        if(page=="Gizlilik") {
        Section("Rotam AI")
        Text("Nelerin paylaşılacağını sen seç. Öneriler onayın olmadan planlarını değiştirmez.",color=SubtleText)
        SwitchRow(Icons.Outlined.PrivacyTip,"Planları AI ile paylaş","İzin verirsen sorundaki tarih aralığından en fazla 150 planın başlık, kategori ve tarih/saat özeti AI hizmetine gönderilir. Yazdığın mesajlar her istekte gönderilir.",s.sharePlans,{if(it)confirmAi=true else vm.setSharePlans(false)})
        }
        if((page=="Rotam AI"||page=="Gizlilik")&&s.sharePlans&&s.aiContextVersion<2)TextButton(onClick={confirmAi=true}){Text("Geçmiş kayıtlar için paylaşımı gözden geçir")}
        if(page=="Gizlilik") {
            Section("Hatırlanan bilgiler")
            Text("Yalnız eklediğin veya onayladığın bilgiler kullanılır. Bir günlük istisnalar kendiliğinden kalıcı hafızaya dönüşmez.",color=SubtleText,style=MaterialTheme.typography.bodyMedium)
            SwitchRow(Icons.Outlined.AutoAwesome,"Hafızayı yanıtlarda kullan","Açıkken bu hesaba ait onaylı bilgiler AI isteğine eklenir. Kapatınca kayıtlar saklanır, AI'ya gönderilmez.",s.useMemory,vm::setUseMemory)
            if(account==null)Text("Hesabına ait hafızayı görmek için Google ile giriş yap.",color=SubtleText)
            else {
                Text("${memories.size} / 50 bilgi",color=SubtleText,style=MaterialTheme.typography.bodySmall)
                if(memories.isEmpty())Text("Henüz hatırlanan bilgi yok.",style=MaterialTheme.typography.bodyLarge)
                memories.forEach { memory->
                    Column(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(memory.text,style=MaterialTheme.typography.bodyLarge)
                        Text(if(memory.cloudApproved)"Eşitleme için onaylı"else"Bu cihazda saklanıyor",color=SubtleText,style=MaterialTheme.typography.bodySmall)
                        Row {TextButton(onClick={vm.editMemory(memory)},enabled=!busy){Text("Düzenle")};TextButton(onClick={deletingMemory=memory},enabled=!busy){Text("Unut",color=Danger)}}
                        HorizontalDivider(color=Outline)
                    }
                }
                OutlinedButton(onClick={vm.editMemory()},enabled=!busy&&memories.size<50,modifier=Modifier.fillMaxWidth()){Icon(Icons.Outlined.Add,null);Spacer(Modifier.width(8.dp));Text("Hatırlanacak bilgi ekle")}
            }
        }
        if(page=="Gizlilik"&&memoryDraft==null)message?.let{Text(it,color=Danger)}
        if(page=="Verilerim") {

        CloudSyncSection(cloud,account?.email,onEnable={confirmCloud=true},onDisable=vm::disableSync,onSync=vm::syncNow,onResolve=vm::resolveSync)
        if(account==null) OutlinedButton(onClick={page="Hesabım"}){Text("Google hesabını bağla")}
        PreferenceSyncSection(preferenceStatus,preferencesEnabled,onEnable={confirmPreferences=true},onDisable=vm::disablePreferences,onSync=vm::syncPreferences,onResolve=vm::resolvePreferences)
        Section("Yedekleme")
        Text("Planlarını, rutinlerini ve kayıtlı ilerlemeni bir dosyada sakla.",color=SubtleText,style=MaterialTheme.typography.bodySmall)
        PrimaryButton("Yedeği dışa aktar",{export.launch("Rotam-${java.time.LocalDate.now()}.json")},Modifier.fillMaxWidth(),enabled=!busy)
        OutlinedButton(onClick={import.launch(arrayOf("application/json","text/plain","application/octet-stream"))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Yedekten geri yükle")}
        TextButton(onClick={vm.previewRecovery()},enabled=!busy){Text("Son işlemden önceki kayıtlara dön")}
        message?.let{Text(it,color=SubtleText)}
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if(page=="Sorun bildir") {
            Text("Sorunu anlatırken ne yaptığını, ne beklediğini ve gördüğün hata mesajını ekle. Hesap şifreni veya giriş kodunu paylaşma.",color=SubtleText)
            RotamField(reportText,{reportText=it.take(4000)},"Karşılaştığın sorun",Modifier.fillMaxWidth(),singleLine=false,minLines=5)
            PrimaryButton("Paylaşmadan önce gözden geçir",{
                val intent=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"Rotam ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nAndroid ${Build.VERSION.RELEASE}\n\n${reportText.trim()}")
                ctx.startActivity(Intent.createChooser(intent,"Sorunu paylaş"))
            })
        }
    }

    memoryDraft?.let{draft->MemoryDialog(draft.before?.text.orEmpty(),previous=draft.before?.text,initialCloud=draft.before?.cloudApproved?:vm.syncActive(),canCloud=vm.canCloudMemory(),syncActive=vm.syncActive(),busy=busy,error=message,onDismiss=vm::dismissMemory,onSave=vm::saveMemory)}
    deletingMemory?.let{memory->AlertDialog(onDismissRequest={deletingMemory=null},title={Text("Bu bilgiyi unutsun mu?")},text={Text(memory.text+"\n\nAI bu bilgiyi artık kullanmayacak. Eşitleme açıksa diğer cihazlarına da silinmiş olarak aktarılacak.")},confirmButton={TextButton(onClick={deletingMemory=null;vm.deleteMemory(memory.uid)}){Text("Unut",color=Danger)}},dismissButton={TextButton(onClick={deletingMemory=null}){Text("Vazgeç")}})}
    if(confirmPreferences)AlertDialog(onDismissRequest={confirmPreferences=false},title={Text("Tercihlerini de eşitle?")},text={Text("Hatırlatma açık/kapalı, özel hatırlatma ön süresi, sessiz saatler, onay sesi, titreşim ve hareket seçimlerin ${account?.email?:"Google hesabın"} hesabıyla Frankfurt'ta saklanır. Yeni cihazda farklı seçimler varsa iki tarafı inceleyerek seçersin. Google oturumu, API anahtarı, AI paylaşım ve hafıza kullanım izinleri aktarılmaz. Telefonun sistem izinleri ayrıca yönetilir.")},confirmButton={TextButton(onClick={confirmPreferences=false;vm.enablePreferences()}){Text("Tercihlerimi eşitle")}},dismissButton={TextButton(onClick={confirmPreferences=false}){Text("Şimdi değil")}})
    if(confirmAi) AlertDialog(onDismissRequest={confirmAi=false},title={Text("Planları AI ile paylaş")},text={Text("Soruna göre geçmişten veya gelecekten seçilen en fazla 150 planın başlığı, kategorisi, tarih/saatleri ve tamamlanma bilgisi Google Gemini'ye gönderilir. Tüm arşiv her istekte gönderilmez. İstediğin zaman bu paylaşımı kapatabilirsin. Yerel arama ve sayım için bu izin gerekmez.")},confirmButton={TextButton(onClick={confirmAi=false;vm.setSharePlans(true)}){Text("Paylaşımı aç")}},dismissButton={TextButton(onClick={confirmAi=false}){Text("Vazgeç")}})
    if(confirmCloud) AlertDialog(onDismissRequest={confirmCloud=false},title={Text("Planlarını hesabına bağla?")},text={Text("Planların, notların, hedeflerin, rutinlerin, odak sürelerin ve ayrıca eşitlemeyi onayladığın hafıza bilgileri ${account?.email ?: "Google hesabın"} hesabına bağlı olarak Frankfurt'taki bulut veritabanında saklanır. Aynı hesapla diğer cihazlarında eşitlenir. Mevcut kayıtlar karşılaştırılarak birleştirilir; çakışan değişikliklerde seçim istenir. Ses ve bildirim tercihlerini eşitlemek için ayrıca Tercihlerim adımını açabilirsin. İstediğin zaman eşitlemeyi durdurabilirsin.")},confirmButton={TextButton(onClick={confirmCloud=false;vm.enableSync()}){Text("Bağla ve eşitle")}},dismissButton={TextButton(onClick={confirmCloud=false}){Text("Şimdi değil")}})
    if(quietTarget!=null) TimeChooser(if(quietTarget=="start")clock(s.quietStart) else clock(s.quietEnd),"Sessiz saat",{quietTarget=null}) { value->
        value?.let{val m=LocalTime.parse(it).toSecondOfDay()/60;if(quietTarget=="start")vm.setQuietTimes(m,s.quietEnd) else vm.setQuietTimes(s.quietStart,m)}
    }
    pending?.let { data-> AlertDialog(onDismissRequest={vm.dismissPreview()},title={Text("Yedeği geri yükle?")},text={Text("${data.visiblePlans} plan, ${data.goals.size} hedef ve ${data.series.size} tekrar kuralı ve ${data.memories.count{!it.isDeleted}} hafıza bilgisi bulundu. Mevcut kayıtlar bu yedekle değiştirilecek. İşlemden önce geri dönüş yedeği alınır.")},confirmButton={TextButton(onClick={vm.restore()},enabled=!busy){Text("Geri yükle")}},dismissButton={TextButton(onClick={vm.dismissPreview()},enabled=!busy){Text("Vazgeç")}}) }

}

@Composable
private fun Section(text: String) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Accent, modifier = Modifier.padding(top = 10.dp))

@Composable
private fun SwitchRow(icon:ImageVector,title:String,subtitle:String,checked:Boolean,onChange:(Boolean)->Unit){
 Row(Modifier.fillMaxWidth().toggleable(value=checked,role=Role.Switch,onValueChange=onChange).padding(vertical=16.dp),verticalAlignment=Alignment.CenterVertically){
  Icon(icon,null,tint=Accent,modifier=Modifier.size(24.dp));Spacer(Modifier.width(16.dp))
  Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium);Text(subtitle,style=MaterialTheme.typography.bodySmall,color=SubtleText,modifier=Modifier.padding(top=4.dp))}
  Spacer(Modifier.width(8.dp));Switch(checked,null,colors=SwitchDefaults.colors(checkedTrackColor=Accent,checkedThumbColor=Background,uncheckedTrackColor=SurfaceVariant,uncheckedBorderColor=Outline))
 }
}
@Composable
private fun ActionRow(icon:ImageVector,title:String,subtitle:String,action:String,danger:Boolean=false,onClick:()->Unit){
 Row(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(vertical=16.dp),verticalAlignment=Alignment.CenterVertically){
  Icon(icon,null,tint=if(danger)Danger else Accent,modifier=Modifier.size(24.dp));Spacer(Modifier.width(16.dp))
  Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium);Text(subtitle,style=MaterialTheme.typography.bodySmall,color=SubtleText,modifier=Modifier.padding(top=4.dp))}
  Spacer(Modifier.width(8.dp));Text(action,color=if(danger)Danger else SubtleText,style=MaterialTheme.typography.labelMedium);Icon(Icons.Outlined.ChevronRight,null,tint=SubtleText)
 }
}

@Composable
private fun SettingsGroup(title:String,content:@Composable ColumnScope.()->Unit) {
    Section(title)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(0.dp),content=content)
}
@Composable
private fun SettingsLink(icon:ImageVector,title:String,subtitle:String,onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(vertical=20.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,tint=Accent,modifier=Modifier.size(28.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title,style=MaterialTheme.typography.titleLarge)
            Text(subtitle,style=MaterialTheme.typography.bodyMedium,color=SubtleText)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Outlined.ChevronRight,null,tint=OnSurface)
    }
}
@Composable
private fun CloudSyncSection(status:CloudStatus,email:String?,onEnable:()->Unit,onDisable:()->Unit,onSync:()->Unit,onResolve:(Boolean)->Unit) {
    Section("Cihazlar arası eşitleme")
    val title=when(status){
        CloudStatus.Off->"Planların bu cihazda."
        CloudStatus.SignedOut->"Eşitleme için giriş yap."
        CloudStatus.DifferentAccount->"Bağlı hesabını kullan."
        CloudStatus.Working->"Planların eşitleniyor…"
        is CloudStatus.Current->"Planların güncel."
        is CloudStatus.Review->"İki farklı değişiklik var."
        is CloudStatus.Error->"Eşitleme bekliyor."
    }
    SettingsHero(Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.CloudQueue,null,tint=Accent,modifier=Modifier.size(32.dp))
        Spacer(Modifier.height(12.dp))
        Text(title,style=MaterialTheme.typography.headlineSmall)
        Text(when(status){
            CloudStatus.Off->"Aynı Google hesabıyla cihazların arasında devam et."
            CloudStatus.SignedOut->"Yerel kayıtların korundu. Bağlı Google hesabınla giriş yaptığında devam eder."
            CloudStatus.DifferentAccount->"Bu cihazın kayıtları başka bir hesaba bağlı. Hesaplar arasında otomatik aktarım yapılmaz."
            CloudStatus.Working->"Yerel kayıtların kullanılmaya devam eder."
            is CloudStatus.Current->"Son eşitleme: "+java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(status.time))
            is CloudStatus.Review->"Aynı kayıt başka cihazda da değişmiş. Aşağıdaki sürümleri incele ve korumak istediğini seç."
            is CloudStatus.Error->status.message
        },style=MaterialTheme.typography.bodyMedium,color=SubtleText)
        if(status==CloudStatus.Working){Spacer(Modifier.height(12.dp));LinearProgressIndicator(Modifier.fillMaxWidth())}
    }
    if(status is CloudStatus.Review){
        status.conflicts.forEach { conflict->
            fun label(record:CloudRecord?):String {
                if(record==null)return "Silinmiş kayıt"
                val json=JSONObject(record.body)
                val name=when(conflict.key.kind){RecordKind.SERIES->json.getJSONObject("template").optString("title");RecordKind.MEMORY->json.optString("text").ifBlank{"Silinmiş hafıza"};else->json.optString("title")}
                val date=json.optString("date","")
                val outcome=if(json.optBoolean("isDeleted"))" · Silindi" else if(json.optBoolean("isCompleted"))" · Tamamlandı" else ""
                return name+(if(date.isNotBlank())" · $date" else "")+outcome
            }
            Text("Bu cihaz: "+label(conflict.local),style=MaterialTheme.typography.bodyMedium)
            Text("Bulut: "+label(conflict.remote),style=MaterialTheme.typography.bodyMedium,color=SubtleText)
        }
        PrimaryButton("Bu cihazdaki sürümleri koru",{onResolve(true)},Modifier.fillMaxWidth())
        OutlinedButton(onClick={onResolve(false)},modifier=Modifier.fillMaxWidth()){Text("Buluttaki sürümleri kullan")}
        Text("Seçimin yalnız çakışan kayıtlara uygulanır. Diğer değişiklikler birleştirilir.",color=SubtleText,style=MaterialTheme.typography.bodySmall)
    }
    if(status==CloudStatus.Off)PrimaryButton("Eşitlemeyi etkinleştir",onEnable,Modifier.fillMaxWidth(),enabled=email!=null)
    else {
        OutlinedButton(onClick=onSync,enabled=status!=CloudStatus.Working&&status !is CloudStatus.Review,modifier=Modifier.fillMaxWidth()){Text("Şimdi eşitle")}
        TextButton(onClick=onDisable){Text("Eşitlemeyi durdur")}
    }
}

@Composable
private fun SettingsHero(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit) {
 Column(modifier.clip(RoundedCornerShape(topStart=28.dp,topEnd=28.dp,bottomStart=28.dp,bottomEnd=52.dp)).background(Brush.linearGradient(listOf(HeroSurface,Surface))).padding(24.dp),content=content)
}

@Composable private fun PreferenceSyncSection(status:CloudStatus,enabled:Boolean,onEnable:()->Unit,onDisable:()->Unit,onSync:()->Unit,onResolve:(Boolean)->Unit){
 Section("Tercihlerim")
 Text("Bildirim, ses, titreşim ve hareket seçimlerini de aynı hesabında koru. AI paylaşım izinleri her cihazda ayrı kalır.",color=SubtleText,style=MaterialTheme.typography.bodyMedium)
 when(status){
  CloudStatus.Working->Row(verticalAlignment=Alignment.CenterVertically){CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp);Spacer(Modifier.width(10.dp));Text("Tercihler eşitleniyor…",color=SubtleText)}
  is CloudStatus.Current->Text("Tercihlerin güncel.",color=Primary)
  is CloudStatus.Error->Text(status.message,color=Danger)
  is CloudStatus.Review->{
   Text("Cihazında ve bulutta farklı seçimler var. Hangisi kullanılsın?",style=MaterialTheme.typography.titleMedium)
   status.conflicts.forEach{conflict->
    Column(Modifier.fillMaxWidth().padding(vertical=8.dp)){
     Text(com.nihad64.rotam.data.prefs.PortablePreferences.label(conflict.key.uid),style=MaterialTheme.typography.titleSmall)
     Text("Bu cihaz · ${PreferenceRecords.display(conflict.local)}\nBulut · ${PreferenceRecords.display(conflict.remote)}",style=MaterialTheme.typography.bodyMedium,color=SubtleText)
    }
   }
   PrimaryButton("Buluttaki seçimleri kullan",{onResolve(false)},Modifier.fillMaxWidth())
   OutlinedButton(onClick={onResolve(true)},modifier=Modifier.fillMaxWidth()){Text("Bu cihazın seçimlerini kullan")}
  }
  CloudStatus.SignedOut->Text("Bağlı Google hesabına giriş yaptığında devam eder.",color=SubtleText)
  else->Text(if(enabled)"Tercih eşitlemesi için plan eşitlemesini ve bağlı hesabını kontrol et."else"Şimdilik bu cihazda saklanıyor.",color=SubtleText)
 }
 if(!enabled)OutlinedButton(onClick=onEnable,modifier=Modifier.fillMaxWidth()){Text("Tercihlerimi de eşitle")}
 else {Row{TextButton(onClick=onSync,enabled=status !is CloudStatus.Working&&status !is CloudStatus.Review){Text("Şimdi eşitle")};TextButton(onClick=onDisable){Text("Tercih eşitlemesini durdur")}}}
}
