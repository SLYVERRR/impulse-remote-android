package com.slyver.impulseremote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ImpulseBg = Color(0xFF090B0A)
val ImpulseSurface = Color(0xFF121614)
val ImpulseSurfaceHigh = Color(0xFF1A201C)
val ImpulseBorder = Color(0xFF26302A)
val ImpulseText = Color(0xFFEDF2EE)
val ImpulseTextDim = Color(0xFF8F9E94)
val ImpulseDanger = Color(0xFFFF5C6C)
val ImpulseDefaultAccent = Color(0xFFC6FF3D)

fun parseAccentHex(hex: String?): Color {
    if (hex.isNullOrBlank()) return ImpulseDefaultAccent
    return try {
        val clean = hex.trim().removePrefix("#")
        val parsed = when (clean.length) {
            6 -> android.graphics.Color.parseColor("#$clean")
            8 -> android.graphics.Color.parseColor("#$clean")
            else -> return ImpulseDefaultAccent
        }
        Color(parsed)
    } catch (_: Exception) {
        ImpulseDefaultAccent
    }
}

@Composable
fun ImpulseRemoteTheme(
    accentHex: String? = null,
    content: @Composable () -> Unit
) {
    val accent = parseAccentHex(accentHex)
    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = Color(0xFF090B0A),
        secondary = accent,
        onSecondary = Color(0xFF090B0A),
        background = ImpulseBg,
        onBackground = ImpulseText,
        surface = ImpulseSurface,
        onSurface = ImpulseText,
        surfaceVariant = ImpulseSurfaceHigh,
        onSurfaceVariant = ImpulseTextDim,
        outline = ImpulseBorder,
        error = ImpulseDanger,
        onError = Color.White
    )
    MaterialTheme(
        colorScheme = scheme,
        content = content
    )
}
