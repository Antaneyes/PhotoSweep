package com.josh.photosweep.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Fondo violeta noche con superficies escalonadas.
val Ink = Color(0xFF0E0B1A)
val InkElevated = Color(0xFF15112A)
val Surface = Color(0xFF1C1735)
val SurfaceHigh = Color(0xFF272045)
val SurfaceBorder = Color(0xFF362D5E)

// Acentos: cian/índigo para conservar, rosa/naranja para la cesta, ámbar como aviso.
val Accent = Color(0xFF4CD4FF)
val AccentSoft = Color(0xFFB7ECFF)
val AccentDim = Color(0x294CD4FF)
val Toss = Color(0xFFFF5A8A)
val TossDim = Color(0x29FF5A8A)
val Violet = Color(0xFFA77BFF)
val Amber = Color(0xFFFFC24D)
val AmberDim = Color(0x29FFC24D)
val TextHi = Color(0xFFF6F3FF)
val Muted = Color(0xFFA39CC4)
val ScrimDark = Color(0xB30E0B1A)

val KeepStart = Color(0xFF38E1FF)
val KeepEnd = Color(0xFF6C7BFF)
val TossStart = Color(0xFFFF4D8D)
val TossEnd = Color(0xFFFF9A4D)
val BrandStart = Color(0xFFFF4D8D)
val BrandEnd = Color(0xFF8B5CFF)

val KeepGradient = Brush.linearGradient(listOf(KeepStart, KeepEnd))
val TossGradient = Brush.linearGradient(listOf(TossStart, TossEnd))
val BrandGradient = Brush.linearGradient(listOf(BrandStart, BrandEnd))
val NightGradient = Brush.verticalGradient(listOf(InkElevated, Ink))

private val PhotoSweepColors = darkColorScheme(
    primary = Accent,
    onPrimary = Ink,
    primaryContainer = SurfaceHigh,
    onPrimaryContainer = AccentSoft,
    secondary = Violet,
    onSecondary = Ink,
    tertiary = Toss,
    background = Ink,
    onBackground = TextHi,
    surface = Surface,
    onSurface = TextHi,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = Muted,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerLow = InkElevated,
    outline = SurfaceBorder,
    outlineVariant = Color(0xFF2A2349),
    error = Toss,
    onError = Color.White
)

private val PhotoSweepTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Black,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-1).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Black,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.8.sp
    )
)

@Composable
fun PhotoSweepTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PhotoSweepColors,
        typography = PhotoSweepTypography,
        content = content
    )
}
