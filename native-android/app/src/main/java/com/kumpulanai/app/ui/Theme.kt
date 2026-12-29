package com.kumpulanai.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object KumpulanColors {
    val Obsidian = Color(0xFF05080F)
    val SurfaceDark = Color(0xFF0D1320)
    val SurfaceDarkAlt = Color(0xFF11192B)
    val BorderDark = Color(0xFF1E293B)
    val Sky = Color(0xFF0EA5E9)
    val SkyLight = Color(0xFF38BDF8)
    val Indigo = Color(0xFF6366F1)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Rose = Color(0xFFF43F5E)
}

private val DarkColors = darkColorScheme(
    primary = KumpulanColors.Sky,
    onPrimary = Color.White,
    secondary = KumpulanColors.Indigo,
    onSecondary = Color.White,
    background = KumpulanColors.Obsidian,
    onBackground = Color(0xFFE2E8F0),
    surface = KumpulanColors.SurfaceDark,
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = KumpulanColors.SurfaceDarkAlt,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = KumpulanColors.BorderDark
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = KumpulanColors.Indigo,
    onSecondary = Color.White,
    background = Color(0xFFF3F6FB),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1)
)

@Composable
fun KumpulanAiTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
