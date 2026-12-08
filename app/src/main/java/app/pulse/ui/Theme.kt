package app.pulse.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Dark = darkColorScheme(
    primary = Color(0xFFB69DFF), onPrimary = Color(0xFF2A1060), primaryContainer = Color(0xFF42308A),
    onPrimaryContainer = Color(0xFFE6DDFF), secondary = Color(0xFF7EE8D2), onSecondary = Color(0xFF00382E),
    secondaryContainer = Color(0xFF145247), onSecondaryContainer = Color(0xFFA0F5E0),
    background = Color(0xFF0F0D15), onBackground = Color(0xFFE8E2F0),
    surface = Color(0xFF0F0D15), onSurface = Color(0xFFE8E2F0),
    surfaceVariant = Color(0xFF2A2536), onSurfaceVariant = Color(0xFFC9C2D6),
    surfaceContainer = Color(0xFF1A1724), surfaceContainerHigh = Color(0xFF241F31),
    error = Color(0xFFFFB4AB),
)
private val Light = lightColorScheme(
    primary = Color(0xFF6A45D8), onPrimary = Color.White, primaryContainer = Color(0xFFE6DDFF),
    onPrimaryContainer = Color(0xFF220F6B), secondary = Color(0xFF006B5A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFA0F5E0), onSecondaryContainer = Color(0xFF00201A),
    background = Color(0xFFFBF8FF), onBackground = Color(0xFF1B1B22),
    surface = Color(0xFFFBF8FF), onSurface = Color(0xFF1B1B22),
    surfaceVariant = Color(0xFFE6E0F0), onSurfaceVariant = Color(0xFF49454F),
    surfaceContainer = Color(0xFFF1ECF8), surfaceContainerHigh = Color(0xFFEAE4F2),
)

@Composable
fun PulseTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
