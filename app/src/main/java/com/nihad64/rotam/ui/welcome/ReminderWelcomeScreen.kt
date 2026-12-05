package com.nihad64.rotam.ui.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.nihad64.rotam.ui.components.*
import com.nihad64.rotam.ui.home.RotamLogo
import com.nihad64.rotam.ui.theme.*

@Composable fun ReminderWelcomeScreen(busy:Boolean=false,error:String?=null,onEnable:()->Unit,onSkip:()->Unit){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),verticalArrangement=Arrangement.spacedBy(24.dp)){
  RotamLogo(42.dp)
  Icon(Icons.Outlined.NotificationsNone,null,Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(Lilac).padding(12.dp),tint=Success)
  Text("Hatırlatmalar",style=MaterialTheme.typography.displaySmall,color=Primary)
  Text("Planının saati geldiğinde bildirim al. Sessiz saatlerini Ayarlar’dan seçebilirsin.",color=SubtleText,style=MaterialTheme.typography.bodyLarge)
  RotamCard(Modifier.fillMaxWidth(),highlight=true) {
   Text("Örnek bildirim",style=MaterialTheme.typography.labelSmall,color=SubtleText)
   Spacer(Modifier.height(12.dp))
   Text("Kitap oku",style=MaterialTheme.typography.titleLarge)
   Text("Bugün · 18.00",color=SubtleText)
  }
  error?.let{Text(it,color=Danger)}
  PrimaryButton(if(busy)"Devam ediliyor…"else"Hatırlatmaları etkinleştir",onEnable,Modifier.fillMaxWidth(),enabled=!busy)
  TextButton(onClick=onSkip,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Şimdi değil",color=SubtleText)}
 }
}
