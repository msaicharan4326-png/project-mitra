package com.mitra.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object MitraColors {
    val Background = Color(0xFF050914)
    val Surface = Color(0xFF0B1324)
    val SurfaceElevated = Color(0xFF111D35)
    val SurfaceBorder = Color(0xFF1E3254)
    val Cyan = Color(0xFF00E5FF)
    val CyanSoft = Color(0xFF64FFDA)
    val ElectricBlue = Color(0xFF2979FF)
    val TextPrimary = Color(0xFFEAF6FF)
    val TextSecondary = Color(0xFF8AA4C8)
    val Amber = Color(0xFFFFB300)
    val Danger = Color(0xFFFF3D57)
    val Success = Color(0xFF00E676)
}

private val MitraDarkScheme = darkColorScheme(
    primary = MitraColors.Cyan,
    onPrimary = Color(0xFF00141A),
    secondary = MitraColors.ElectricBlue,
    onSecondary = Color.White,
    background = MitraColors.Background,
    onBackground = MitraColors.TextPrimary,
    surface = MitraColors.Surface,
    onSurface = MitraColors.TextPrimary,
    surfaceVariant = MitraColors.SurfaceElevated,
    onSurfaceVariant = MitraColors.TextSecondary,
    error = MitraColors.Danger,
    onError = Color.White,
    outline = MitraColors.SurfaceBorder
)

private val MitraTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        letterSpacing = 2.sp,
        color = MitraColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        letterSpacing = 0.6.sp,
        color = MitraColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = MitraColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = MitraColors.TextPrimary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp,
        color = MitraColors.TextSecondary
    )
)

@Composable
fun ProjectMitraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MitraDarkScheme,
        typography = MitraTypography,
        content = content
    )
}
