package com.actionpulse.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.actionpulse.app.core.storage.ThemeMode

data class StatusColors(
    val success: Color,
    val successContainer: Color,
    val failure: Color,
    val failureContainer: Color,
    val running: Color,
    val runningContainer: Color,
    val queued: Color,
    val queuedContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
    val cardBorder: Color,
    val logBackground: Color,
    val logGutter: Color
)

private val DarkStatusColors = StatusColors(
    success = Color(0xFF22C55E),
    successContainer = Color(0xFF072616),
    failure = Color(0xFFEF4444),
    failureContainer = Color(0xFF2A0C0E),
    running = Color(0xFF38BDF8),
    runningContainer = Color(0xFF072235),
    queued = Color(0xFFF59E0B),
    queuedContainer = Color(0xFF2A1C05),
    neutral = Color(0xFF94A3B8),
    neutralContainer = Color(0xFF121C2E),
    cardBorder = Color(0xFF1A2D4F),
    logBackground = Color(0xFF030712),
    logGutter = Color(0xFF0A1224)
)

private val LightStatusColors = StatusColors(
    success = Color(0xFF15803D),
    successContainer = Color(0xFFDCFCE7),
    failure = Color(0xFFDC2626),
    failureContainer = Color(0xFFFEE2E2),
    running = Color(0xFF0284C7),
    runningContainer = Color(0xFFE0F2FE),
    queued = Color(0xFFB45309),
    queuedContainer = Color(0xFFFEF3C7),
    neutral = Color(0xFF475569),
    neutralContainer = Color(0xFFE2E8F0),
    cardBorder = Color(0xFFCBD7EC),
    logBackground = Color(0xFFF8FAFC),
    logGutter = Color(0xFFEEF2F8)
)

val LocalStatusColors = staticCompositionLocalOf { DarkStatusColors }

private val OledSapphireDarkScheme = darkColorScheme(
    primary = Color(0xFF4F8EF7),
    onPrimary = Color(0xFF001844),
    primaryContainer = Color(0xFF102854),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF001E2E),
    secondaryContainer = Color(0xFF082D44),
    onSecondaryContainer = Color(0xFFBDE9FF),
    tertiary = Color(0xFF60A5FA),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF050A14),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF0D172B),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF070D1A),
    surfaceContainer = Color(0xFF0B1426),
    surfaceContainerHigh = Color(0xFF111E36),
    surfaceContainerHighest = Color(0xFF182948),
    outline = Color(0xFF28416E),
    outlineVariant = Color(0xFF172744),
    error = Color(0xFFEF4444),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF2B0B0E),
    onErrorContainer = Color(0xFFFECACA)
)

private val SapphireLightScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF0B2569),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF083344),
    tertiary = Color(0xFF2563EB),
    background = Color(0xFFF4F7FC),
    onBackground = Color(0xFF0A1428),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0A1428),
    surfaceVariant = Color(0xFFE8EEF8),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFE),
    surfaceContainer = Color(0xFFEEF3FB),
    surfaceContainerHigh = Color(0xFFE4ECF7),
    surfaceContainerHighest = Color(0xFFD7E2F2),
    outline = Color(0xFF94A9C9),
    outlineVariant = Color(0xFFCBD7EC),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val ActionPulseTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun ActionPulseTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) OledSapphireDarkScheme else SapphireLightScheme
    val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ActionPulseTypography,
            content = content
        )
    }
}
