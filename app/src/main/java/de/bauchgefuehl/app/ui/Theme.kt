package de.bauchgefuehl.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val Plum = Color(0xFF3D1F38)
val PlumNight = Color(0xFF2B1428)
val Apricot = Color(0xFFEF8A3C)
val Sage = Color(0xFF4F7D55)
val SageLight = Color(0xFF8FBB93)
val Brown = Color(0xFF8A5A3C)
val BrownLight = Color(0xFFB57B53)

data class Extra(val header: Color, val soft: Color, val good: Color, val warn: Color, val muted: Color, val line: Color)
val LocalExtra = staticCompositionLocalOf { Extra(Plum, Color(0xFFF4ECE4), Sage, Color(0xFFB3402A), Color(0xFF6F5D68), Color(0xFFEADFD6)) }

@Composable
fun BauchTheme(mode: String, content: @Composable () -> Unit) {
    val dark = when (mode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val cs = if (dark) darkColorScheme(
        primary = Apricot, onPrimary = Color(0xFF2A1406), primaryContainer = Color(0xFF4A2A16), onPrimaryContainer = Color(0xFFFFC79C),
        secondary = SageLight, onSecondary = Color(0xFF13240F), secondaryContainer = Color(0xFF2E4430), onSecondaryContainer = Color(0xFFD5EAD5),
        background = Color(0xFF17121A), onBackground = Color(0xFFF3EBE6), surface = Color(0xFF17121A), onSurface = Color(0xFFF3EBE6),
        surfaceContainer = Color(0xFF231B22), surfaceContainerLow = Color(0xFF1E171D), surfaceContainerHigh = Color(0xFF2C222A),
        surfaceVariant = Color(0xFF2C222A), onSurfaceVariant = Color(0xFFB5A5AE), outline = Color(0xFF5A4752), outlineVariant = Color(0xFF3A2D36),
        error = Color(0xFFFF8A70),
    ) else lightColorScheme(
        primary = Apricot, onPrimary = Color(0xFF2A1406), primaryContainer = Color(0xFFFDE3CF), onPrimaryContainer = Color(0xFF7A3309),
        secondary = Sage, onSecondary = Color.White, secondaryContainer = Color(0xFFDDEBDD), onSecondaryContainer = Color(0xFF1C3A20),
        background = Color(0xFFFBF7F2), onBackground = Color(0xFF2A1D26), surface = Color(0xFFFBF7F2), onSurface = Color(0xFF2A1D26),
        surfaceContainer = Color.White, surfaceContainerLow = Color(0xFFFFFDFB), surfaceContainerHigh = Color(0xFFF4ECE4),
        surfaceVariant = Color(0xFFF4ECE4), onSurfaceVariant = Color(0xFF6F5D68), outline = Color(0xFFCDBFB5), outlineVariant = Color(0xFFEADFD6),
        error = Color(0xFFB3402A),
    )
    val extra = if (dark) Extra(PlumNight, Color(0xFF2C222A), SageLight, Color(0xFFFF8A70), Color(0xFFB5A5AE), Color(0xFF3A2D36))
    else Extra(Plum, Color(0xFFF4ECE4), Sage, Color(0xFFB3402A), Color(0xFF6F5D68), Color(0xFFEADFD6))
    androidx.compose.runtime.CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(colorScheme = cs, content = content)
    }
}
