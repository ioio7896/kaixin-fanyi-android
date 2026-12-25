package com.localtranslate.hymt2

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.localtranslate.hymt2.data.AppThemeMode

// 方案 1：极致现代灵动风 (Modern Minimalist & Clean AI Tech)
private val ModernAILightColors = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEEF2FF),
    onPrimaryContainer = Color(0xFF312E81),
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF4F46E5),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
)

private val ModernAIDarkColors = darkColorScheme(
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF312E81),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondaryContainer = Color(0xFF3730A3),
    onSecondaryContainer = Color(0xFFE0E7FF),
    background = Color(0xFF0F172A),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF1E293B),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF334155),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF334155),
)

// 方案 2：Material 3 动态柔和风 (Material You Emerald Teal)
private val MaterialYouLightColors = lightColorScheme(
    primary = Color(0xFF006A60),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF9CF1E5),
    onPrimaryContainer = Color(0xFF00201C),
    secondaryContainer = Color(0xFFDAE5E1),
    onSecondaryContainer = Color(0xFF006A60),
    background = Color(0xFFF4F5F0),
    onBackground = Color(0xFF191C1B),
    surface = Color.White,
    onSurface = Color(0xFF191C1B),
    surfaceVariant = Color(0xFFE1E4DF),
    onSurfaceVariant = Color(0xFF3F4946),
    outline = Color(0xFF6F7976),
    outlineVariant = Color(0xFFBEC9C5),
)

private val MaterialYouDarkColors = darkColorScheme(
    primary = Color(0xFF80D5C9),
    onPrimary = Color(0xFF003732),
    primaryContainer = Color(0xFF005048),
    onPrimaryContainer = Color(0xFF9CF1E5),
    secondaryContainer = Color(0xFF394B47),
    onSecondaryContainer = Color(0xFFBCECE3),
    background = Color(0xFF191C1B),
    onBackground = Color(0xFFE1E3E0),
    surface = Color(0xFF232827),
    onSurface = Color(0xFFE1E3E0),
    surfaceVariant = Color(0xFF3F4946),
    onSurfaceVariant = Color(0xFFBEC9C5),
    outline = Color(0xFF89938F),
    outlineVariant = Color(0xFF3F4946),
)

// 方案 3：极客沉浸深色风 (Cyber Minimalist OLED Cyan)
private val CyberDarkColors = darkColorScheme(
    primary = Color(0xFF00F2FE),
    onPrimary = Color(0xFF0B0F17),
    primaryContainer = Color(0xFF162438),
    onPrimaryContainer = Color(0xFF00F2FE),
    secondaryContainer = Color(0xFF1E2B40),
    onSecondaryContainer = Color(0xFF80F9FF),
    background = Color(0xFF0B0F17),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF131924),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E2738),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E2738),
)

@Composable
internal fun HyTranslatorTheme(
    themeMode: AppThemeMode = AppThemeMode.MODERN_AI,
    content: @Composable () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val colors = when (themeMode) {
        AppThemeMode.MODERN_AI -> if (dark) ModernAIDarkColors else ModernAILightColors
        AppThemeMode.MATERIAL_YOU -> if (dark) MaterialYouDarkColors else MaterialYouLightColors
        AppThemeMode.CYBER_DARK -> CyberDarkColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
