package com.ihernux.a55opti.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Saf OLED Karbon + iOS 26 / Apple Liquid Glass palet tokenlari.
 * Akomatik platin birincil CTA ve yuksek kontrastli tipografi; renk yalnizca anlam/durum icindir.
 */
@Immutable
data class OptiPalette(
    val canvas: Color,
    val surfaceTop: Color,
    val surfaceMid: Color,
    val surfaceBottom: Color,
    val tier1Top: Color,
    val tier1Mid: Color,
    val tier1Bottom: Color,
    val surfaceSubtle: Color,
    val hairline: Color,
    val tickOff: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val ctaBg: Color,
    val ctaInk: Color,
    val blue: Color,
    val green: Color,
    val greenSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val red: Color,
    val redSoft: Color
)

private val DarkOptiPalette = OptiPalette(
    canvas = Color(0xFF000000),
    surfaceTop = Color(0xFF1E1E23),
    surfaceMid = Color(0xFF16161A),
    surfaceBottom = Color(0xFF111114),
    tier1Top = Color(0xFF26262C),
    tier1Mid = Color(0xFF1C1C21),
    tier1Bottom = Color(0xFF151519),
    surfaceSubtle = Color(0xFF1F1F24),
    hairline = Color(0x16FFFFFF),
    tickOff = Color(0x1FFFFFFF),
    ink = Color(0xFFF5F5F7),
    inkSecondary = Color(0xFF98989F),
    inkMuted = Color(0xFF63636A),
    ctaBg = Color(0xFFF5F5F7),
    ctaInk = Color(0xFF0B0B0C),
    blue = Color(0xFF0A84FF),
    green = Color(0xFF30D158),
    greenSoft = Color(0x1F30D158),
    amber = Color(0xFFFF9F0A),
    amberSoft = Color(0x1FFF9F0A),
    red = Color(0xFFFF453A),
    redSoft = Color(0x1FFF453A)
)

private val LightOptiPalette = OptiPalette(
    canvas = Color(0xFFF4F6F9),
    surfaceTop = Color(0xFFFFFFFF),
    surfaceMid = Color(0xFFF9FBFE),
    surfaceBottom = Color(0xFFF1F5FA),
    tier1Top = Color(0xFFFFFFFF),
    tier1Mid = Color(0xFFFAFCFF),
    tier1Bottom = Color(0xFFEEF3F9),
    surfaceSubtle = Color(0xFFEAEFF5),
    hairline = Color(0x1411151B),
    tickOff = Color(0x1A11151B),
    ink = Color(0xFF11151B),
    inkSecondary = Color(0xFF586270),
    inkMuted = Color(0xFF7B8596),
    ctaBg = Color(0xFF11151B),
    ctaInk = Color(0xFFFFFFFF),
    blue = Color(0xFF0071E3),
    green = Color(0xFF248A3D),
    greenSoft = Color(0x1A248A3D),
    amber = Color(0xFFC27300),
    amberSoft = Color(0x1AC27300),
    red = Color(0xFFD70015),
    redSoft = Color(0x1AD70015)
)

val LocalOptiPalette = staticCompositionLocalOf { DarkOptiPalette }
val LocalOptiDarkTheme = staticCompositionLocalOf { true }

private val OptiDarkScheme = darkColorScheme(
    primary = DarkOptiPalette.ctaBg,
    onPrimary = DarkOptiPalette.ctaInk,
    secondary = DarkOptiPalette.inkSecondary,
    background = DarkOptiPalette.canvas,
    surface = DarkOptiPalette.surfaceMid,
    surfaceVariant = DarkOptiPalette.surfaceSubtle,
    outline = DarkOptiPalette.hairline,
    onBackground = DarkOptiPalette.ink,
    onSurface = DarkOptiPalette.ink,
    onSurfaceVariant = DarkOptiPalette.inkSecondary,
    error = DarkOptiPalette.red
)

private val OptiLightScheme = lightColorScheme(
    primary = LightOptiPalette.ctaBg,
    onPrimary = LightOptiPalette.ctaInk,
    secondary = LightOptiPalette.inkSecondary,
    background = LightOptiPalette.canvas,
    surface = LightOptiPalette.surfaceMid,
    surfaceVariant = LightOptiPalette.surfaceSubtle,
    outline = LightOptiPalette.hairline,
    onBackground = LightOptiPalette.ink,
    onSurface = LightOptiPalette.ink,
    onSurfaceVariant = LightOptiPalette.inkSecondary,
    error = LightOptiPalette.red
)

private val OptiTypography = Typography(
    displayMedium = TextStyle(
        fontSize = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-1.0).sp,
        lineHeight = 40.sp,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        lineHeight = 32.sp
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.15).sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.08).sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun A55OptiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkOptiPalette else LightOptiPalette
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    CompositionLocalProvider(
        LocalOptiPalette provides palette,
        LocalOptiDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) OptiDarkScheme else OptiLightScheme,
            typography = OptiTypography,
            content = content
        )
    }
}
