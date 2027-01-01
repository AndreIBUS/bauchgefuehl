package de.bauchgefuehl.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import de.bauchgefuehl.app.R

/** Nunito: rund und freundlich, fest in der App (kein Laden aus dem Netz). */
val Nunito = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal), Font(R.font.nunito_semibold, FontWeight.Medium),
    Font(R.font.nunito_semibold, FontWeight.SemiBold), Font(R.font.nunito_bold, FontWeight.Bold), Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

/** Entwurf: Kopfbereich „hell“ (ohne Balken) oder „verlauf“ (sanfter Farbverlauf). */
object Look { var header = "verlauf" }

/** Eine frische Farbe je Bereich: zieht sich durch Kacheln, Tagebuch und Auswertung. */
object Cat { val meal = Color(0xFFFF8A3D); val stool = Color(0xFFE09A2D); val mood = Color(0xFF1FAF8B); val med = Color(0xFF8B5CF6); val urine = Color(0xFF3B9FD8) }

val HeaderGradient = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF3A2A66), Color(0xFF7B3F78), Color(0xFFE9804F)),
    start = androidx.compose.ui.geometry.Offset(0f, 0f), end = androidx.compose.ui.geometry.Offset(1400f, 500f))
val WarmGradient = androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFFFFA45C), Color(0xFFFF7A59)))

/** Einheitliche Abstände (dp) für die ganze App. */
object Space { val xs = 4.dp; val s = 8.dp; val m = 12.dp; val l = 16.dp; val xl = 20.dp; val xxl = 28.dp }

private val base = Typography()
private fun TextStyle.n(w: FontWeight? = null) = copy(fontFamily = Nunito, fontWeight = w ?: fontWeight)
val BauchType = Typography(
    displayLarge = base.displayLarge.n(FontWeight.ExtraBold), displayMedium = base.displayMedium.n(FontWeight.ExtraBold), displaySmall = base.displaySmall.n(FontWeight.ExtraBold),
    headlineLarge = base.headlineLarge.n(FontWeight.ExtraBold), headlineMedium = base.headlineMedium.n(FontWeight.ExtraBold), headlineSmall = base.headlineSmall.n(FontWeight.Bold),
    titleLarge = base.titleLarge.n(FontWeight.ExtraBold).copy(fontSize = 22.sp), titleMedium = base.titleMedium.n(FontWeight.Bold).copy(fontSize = 18.sp, lineHeight = 24.sp),
    titleSmall = base.titleSmall.n(FontWeight.Bold).copy(fontSize = 15.sp),
    bodyLarge = base.bodyLarge.n().copy(fontSize = 16.sp, lineHeight = 23.sp), bodyMedium = base.bodyMedium.n().copy(fontSize = 15.sp, lineHeight = 21.sp), bodySmall = base.bodySmall.n(),
    labelLarge = base.labelLarge.n(FontWeight.Bold).copy(fontSize = 15.sp), labelMedium = base.labelMedium.n(FontWeight.SemiBold), labelSmall = base.labelSmall.n(FontWeight.SemiBold),
)
val BauchShapes = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp))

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
        secondary = SageLight, onSecondary = Color(0xFF13240F), secondaryContainer = Color(0xFF4A2A16), onSecondaryContainer = Color(0xFFFFC79C),
        background = Color(0xFF121319), onBackground = Color(0xFFF0F1F6), surface = Color(0xFF121319), onSurface = Color(0xFFF0F1F6),
        surfaceContainer = Color(0xFF1D1E27), surfaceContainerLow = Color(0xFF181920), surfaceContainerHigh = Color(0xFF262833),
        surfaceVariant = Color(0xFF2C222A), onSurfaceVariant = Color(0xFFB5A5AE), outline = Color(0xFF5A4752), outlineVariant = Color(0xFF3A2D36),
        error = Color(0xFFFF8A70),
    ) else lightColorScheme(
        primary = Color(0xFFFF8A3D), onPrimary = Color.White, primaryContainer = Color(0xFFFFE7D6), onPrimaryContainer = Color(0xFF8A3A0A),
        secondary = Color(0xFF1FAF8B), onSecondary = Color.White, secondaryContainer = Color(0xFFFFE7D6), onSecondaryContainer = Color(0xFF8A3A0A),
        background = Color(0xFFF4F5F9), onBackground = Color(0xFF1F1D2B), surface = Color(0xFFF4F5F9), onSurface = Color(0xFF1F1D2B),
        surfaceContainer = Color.White, surfaceContainerLow = Color.White, surfaceContainerHigh = Color(0xFFECEEF4),
        surfaceVariant = Color(0xFFECEEF4), onSurfaceVariant = Color(0xFF6A6E80), outline = Color(0xFFD3D6E0), outlineVariant = Color(0xFFE5E7EE),
        error = Color(0xFFE0484D),
    )
    val extra = if (dark) Extra(PlumNight, Color(0xFF2C222A), SageLight, Color(0xFFFF8A70), Color(0xFFB5A5AE), Color(0xFF3A2D36))
    else Extra(Color(0xFF3A2A66), Color(0xFFECEEF4), Color(0xFF1FAF8B), Color(0xFFE0484D), Color(0xFF6A6E80), Color(0xFFE5E7EE))
    androidx.compose.runtime.CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(colorScheme = cs, typography = BauchType, shapes = BauchShapes) {
            // Standardschrift auch für Text ohne eigenen Stil
            androidx.compose.runtime.CompositionLocalProvider(LocalTextStyle provides BauchType.bodyLarge, content = content)
        }
    }
}
