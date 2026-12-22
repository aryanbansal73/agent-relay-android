package dev.agentrelay.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// The dashboard's palette: calm neutrals, one blue accent, status colours used sparingly.
@Immutable
data class StatusColors(val ok: Color, val okSoft: Color, val warn: Color, val warnSoft: Color,
                        val bad: Color, val badSoft: Color, val info: Color, val infoSoft: Color, val line: Color, val muted: Color)

val LocalStatus = staticCompositionLocalOf {
    StatusColors(Color.Green, Color.Green, Color.Yellow, Color.Yellow, Color.Red, Color.Red, Color.Blue, Color.Blue, Color.Gray, Color.Gray)
}

private val Light = lightColorScheme(
    primary = Color(0xFF1F1E1E), onPrimary = Color.White, secondary = Color(0xFF4B6BFB), onSecondary = Color.White,
    background = Color(0xFFFAFAF9), onBackground = Color(0xFF1F1E1E), surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1F1E1E),
    surfaceVariant = Color(0xFFF5F5F4), onSurfaceVariant = Color(0xFF6F6C6A), outline = Color(0xFFE7E5E4),
    outlineVariant = Color(0xFFE7E5E4), surfaceContainer = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF), primaryContainer = Color(0xFFEEF1FF), onPrimaryContainer = Color(0xFF1F1E1E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFF2F1F0), onPrimary = Color(0xFF161514), secondary = Color(0xFF7A8CFF), onSecondary = Color(0xFF0D0D1A),
    background = Color(0xFF161514), onBackground = Color(0xFFF2F1F0), surface = Color(0xFF1F1E1D), onSurface = Color(0xFFF2F1F0),
    surfaceVariant = Color(0xFF292725), onSurfaceVariant = Color(0xFFA8A29E), outline = Color(0xFF2E2C2B),
    outlineVariant = Color(0xFF2E2C2B), surfaceContainer = Color(0xFF1F1E1D), surfaceContainerLow = Color(0xFF1F1E1D),
    surfaceContainerHigh = Color(0xFF292725), primaryContainer = Color(0xFF23264A), onPrimaryContainer = Color(0xFFF2F1F0),
)

@Composable
fun RelayTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val status = if (dark) StatusColors(Color(0xFF4ADE80), Color(0xFF16301F), Color(0xFFFBBF24), Color(0xFF33270F),
        Color(0xFFF87171), Color(0xFF3A1A1A), Color(0xFF7AA2FF), Color(0xFF1A2440), Color(0xFF2E2C2B), Color(0xFFA8A29E))
    else StatusColors(Color(0xFF16A34A), Color(0xFFE8F7EE), Color(0xFFB45309), Color(0xFFFDF3E4),
        Color(0xFFDC2626), Color(0xFFFDECEC), Color(0xFF2563EB), Color(0xFFE9F0FE), Color(0xFFE7E5E4), Color(0xFF6F6C6A))
    val base = Typography()
    val type = base.copy(
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 26.sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp),
    )
    CompositionLocalProvider(LocalStatus provides status) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = type, content = content)
    }
}
