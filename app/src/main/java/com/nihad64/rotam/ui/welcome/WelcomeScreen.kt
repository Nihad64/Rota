package com.nihad64.rotam.ui.welcome

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nihad64.rotam.ui.home.RotamLogo
import com.nihad64.rotam.ui.settings.SettingsViewModel
import com.nihad64.rotam.ui.theme.*

@Composable fun WelcomeScreen(vm:SettingsViewModel,onContinue:()->Unit,onPrivacy:()->Unit){
 val context=LocalContext.current
 val account by vm.account.collectAsStateWithLifecycle()
 val busy by vm.authBusy.collectAsStateWithLifecycle()
 val error by vm.authMessage.collectAsStateWithLifecycle()
 LaunchedEffect(account){if(account!=null)onContinue()}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=28.dp,vertical=24.dp),verticalArrangement=Arrangement.spacedBy(22.dp)){
  RotamLogo(44.dp)
  androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.nihad64.rotam.R.drawable.welcome_route),null,Modifier.fillMaxWidth().aspectRatio(1.78f).clip(RoundedCornerShape(20.dp)),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
  Text("Hoş geldin",style=MaterialTheme.typography.displayMedium)
  Text("İlk planını oluştur, gününe yer aç.",style=MaterialTheme.typography.bodyLarge,color=SubtleText)
  Button(onClick={vm.signIn(context)},enabled=!busy&&vm.accountConfigured,modifier=Modifier.fillMaxWidth().heightIn(min=56.dp),colors=ButtonDefaults.buttonColors(containerColor=Accent,contentColor=Background)){
   if(busy){CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp);Spacer(Modifier.width(12.dp))}
   Text(if(busy)"Hesabın bağlanıyor…"else"Google ile devam et")
  }
  error?.let{Text(it,color=OnSurface,style=MaterialTheme.typography.bodyMedium)}
  TextButton(onClick=onContinue,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Önce uygulamaya göz at",color=SubtleText)}
  TextButton(onClick=onPrivacy,modifier=Modifier.fillMaxWidth()){Text("Verilerim nasıl kullanılıyor?",color=SubtleText)}
 }
}
