package digital.kete.cadro.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Black, white and grey. Red only while recording, orange only for what goes over or needs a look. */
@Immutable
data class Palette(
    val panel: Color, val text: Color, val text2: Color, val text3: Color, val line: Color, val line2: Color,
    val soft: Color, val softer: Color, val accent: Color, val onAccent: Color, val badInk: Color,
    val orange: Color, val orangeSoft: Color, val dash: Color, val dark: Boolean,
) {
    val red = Color(0xFFD92D20)
}

private val Light = Palette(
    panel = Color.White, text = Color(0xFF2B2B2B), text2 = Color(0xFF626466), text3 = Color(0xFF6B6D6F), line = Color(0xFFECEDEC), line2 = Color(0xFFD5D7D6),
    soft = Color(0xFFF3F3F2), softer = Color(0xFFE4E5E4), accent = Color(0xFF1C1C1E), onAccent = Color.White, badInk = Color(0xFFB42318),
    orange = Color(0xFF94470A), orangeSoft = Color(0xFFFBEEDF), dash = Color(0xFFA9ACAB), dark = false,
)
private val Dark = Palette(
    panel = Color(0xFF161617), text = Color(0xFFF4F4F5), text2 = Color(0xFFB4B4BA), text3 = Color(0xFF9C9CA2), line = Color(0xFF2A2A2C), line2 = Color(0xFF434347),
    soft = Color(0xFF242426), softer = Color(0xFF38383B), accent = Color(0xFFF4F4F5), onAccent = Color(0xFF161617), badInk = Color(0xFFFF9184),
    orange = Color(0xFFF3B36B), orangeSoft = Color(0xFF3B2A17), dash = Color(0xFF77777D), dark = true,
)
/** The camera is always dark: it is read from a distance. */
private val Camera = Dark.copy(panel = Color(0xFF0A0A0B), text = Color.White, text2 = Color(0xFFE2E2E5), accent = Color.White, soft = Color(0xFF262628), dash = Color(0xA6FFFFFF))

val LocalPalette = staticCompositionLocalOf { Light }

@OptIn(ExperimentalTextApi::class)
val Manrope = FontFamily(listOf(500, 600, 700, 800).map { Font(R.font.manrope, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })
val GeistMono = FontFamily(Font(R.font.geist_mono, FontWeight.Medium))

/** Text sizes of the mockup. */
object Type {
    private fun of(size: Double, weight: Int, tracking: Double = 0.0, line: Double = 1.4) =
        TextStyle(fontFamily = Manrope, fontSize = size.sp, fontWeight = FontWeight(weight), letterSpacing = tracking.em, lineHeight = (size * line).sp)
    val body = of(15.0, 500)
    val strong = of(15.0, 600)
    val small = of(14.0, 500)
    val label = of(14.0, 600)
    val tiny = of(12.5, 600)
    val button = of(16.0, 600, line = 1.2)
    val heading = of(16.0, 700, -.025, 1.2)
    val title = of(19.0, 700, -.025, 1.2)
    val page = of(25.0, 700, -.03, 1.2)
    val big = of(27.0, 700, -.03, 1.2)
    val hero = of(32.0, 700, -.035, 1.12)
    val name = of(33.0, 700, -.035, 1.1)
    val say = of(22.0, 700, -.02, 1.3)
    val info = of(18.0, 500, line = 1.35)
    val huge = of(200.0, 700, -.06, 0.95)
    val mono = TextStyle(fontFamily = GeistMono, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
}

@Composable
fun CadroTheme(camera: Boolean = false, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (camera) Camera else if (dark) Dark else Light
    MaterialTheme(colorScheme = palette.material()) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalContentColor provides palette.text,
            LocalTextStyle provides Type.body,
            LocalTextSelectionColors provides TextSelectionColors(palette.accent, palette.accent.copy(alpha = .25f)),
            content = content,
        )
    }
}

private fun Palette.material(): ColorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = accent, onPrimary = onAccent, surface = panel, onSurface = text, background = panel, onBackground = text,
    surfaceVariant = soft, onSurfaceVariant = text2, outline = line2, error = badInk, surfaceContainer = panel, surfaceContainerHigh = panel, surfaceContainerLow = panel,
)

val palette: Palette @Composable get() = LocalPalette.current
