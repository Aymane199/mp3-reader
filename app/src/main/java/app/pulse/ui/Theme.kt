package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Brand {
    val violet = Color(0xFFA78BFA)
    val cyan = Color(0xFF22D3EE)
    val pink = Color(0xFFF472B6)
    val bg = Color(0xFF07070D)
    val accent = Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFFEC4899)))
    val cool = Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFF22D3EE)))
}

private val Aurora = darkColorScheme(
    primary = Brand.violet, onPrimary = Color(0xFF1E0B52), primaryContainer = Color(0xFF3B2A7A), onPrimaryContainer = Color(0xFFEBE3FF),
    secondary = Brand.cyan, onSecondary = Color(0xFF00363F), secondaryContainer = Color(0xFF0E4A56), onSecondaryContainer = Color(0xFFA6EEFF),
    tertiary = Brand.pink, onTertiary = Color(0xFF4A0F2C),
    background = Brand.bg, onBackground = Color(0xFFF2F0FB),
    surface = Brand.bg, onSurface = Color(0xFFF2F0FB),
    surfaceVariant = Color(0xFF232234), onSurfaceVariant = Color(0xFFA7A5BD),
    surfaceContainer = Color(0xFF12121C), surfaceContainerHigh = Color(0xFF1B1B29), surfaceContainerHighest = Color(0xFF242436),
    outline = Color(0xFF4A4960), outlineVariant = Color(0xFF2A2A3D),
    error = Color(0xFFFF8A9B),
)

private val base = Typography()
private val Type = base.copy(
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(letterSpacing = 0.2.sp),
)

/** Frosted-glass surface used for cards, chips and the floating bars. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), alpha: Float = 0.06f): Modifier =
    this.background(Color.White.copy(alpha = alpha), shape).border(1.dp, Color.White.copy(alpha = 0.09f), shape)

@Composable
fun PulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Aurora, typography = Type) {
        // Text/Icons outside a Surface would otherwise default to black on our dark background.
        androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides Aurora.onBackground, content = content)
    }
}
