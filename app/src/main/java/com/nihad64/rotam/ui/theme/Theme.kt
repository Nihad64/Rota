package com.nihad64.rotam.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.ExperimentalTextApi
import com.nihad64.rotam.R
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalTextApi::class)
private val Sans = FontFamily(listOf(400,500,600,700,800).map{weight->Font(R.font.manrope,weight=FontWeight(weight),variationSettings=FontVariation.Settings(FontVariation.weight(weight)))})

val RotamTypography = Typography(
    displayLarge = TextStyle(fontFamily=Sans,fontWeight=FontWeight.Bold,fontSize=52.sp,lineHeight=58.sp),
    displayMedium = TextStyle(fontFamily=Sans,fontWeight=FontWeight.Bold,fontSize=44.sp,lineHeight=50.sp),
    headlineLarge = TextStyle(fontFamily=Sans,fontWeight=FontWeight.SemiBold,fontSize=30.sp,lineHeight=36.sp),
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 38.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 19.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.6.sp)
)

val RotamShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private fun paperColors() = (if (Appearance.night) androidx.compose.material3.darkColorScheme() else lightColorScheme()).copy(
    primary = Accent,
    onPrimary = if(Appearance.night)ActionInk else androidx.compose.ui.graphics.Color.White,
    primaryContainer = HeroSurface,
    onPrimaryContainer = PrimaryVariant,
    secondary = Accent,
    background = Background,
    onBackground = OnBackground,
    surface = Surface,
    onSurface = OnSurface,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = SubtleText,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceVariant,
    secondaryContainer = Lilac,
    onSecondary = ActionInk,
    onSecondaryContainer = Primary,
    onError = Background,
    outline = Outline,
    outlineVariant = Outline,
    inverseSurface = SurfaceVariant,
    inverseOnSurface = Primary,
    inversePrimary = Accent,
    error = Danger
)

@Composable
fun RotamTheme(content: @Composable () -> Unit) {
    val systemNight=androidx.compose.foundation.isSystemInDarkTheme()
    androidx.compose.runtime.SideEffect{Appearance.updateSystem(systemNight)}
    MaterialTheme(colorScheme = paperColors(), typography = RotamTypography, shapes = RotamShapes, content = content)
}
