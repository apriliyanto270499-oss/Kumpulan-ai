package com.kumpulanai.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object KumpulanColors {
    val Obsidian = Color(0xFF05080F)
    val SurfaceDark = Color(0xFF0B1320)
    val SurfaceDarkAlt = Color(0xFF131D2E)
    val CodeSurface = Color(0xFF080D17)
    val BorderDark = Color(0xFF1E2D45)
    val Sky = Color(0xFF0284C7)
    val SkyLight = Color(0xFF38BDF8)
    val CyanGlow = Color(0xFF22D3EE)
    val Indigo = Color(0xFF6366F1)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Rose = Color(0xFFF43F5E)
}

private val DarkColors = darkColorScheme(
    primary = KumpulanColors.SkyLight,
    onPrimary = Color.White,
    secondary = KumpulanColors.CyanGlow,
    onSecondary = Color(0xFF05080F),
    background = KumpulanColors.Obsidian,
    onBackground = Color(0xFFF1F5F9),
    surface = KumpulanColors.SurfaceDark,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = KumpulanColors.SurfaceDarkAlt,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = KumpulanColors.BorderDark
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = KumpulanColors.Indigo,
    onSecondary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFCBD5E1)
)

@Composable
fun KumpulanAiTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
