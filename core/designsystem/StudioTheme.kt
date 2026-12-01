package com.rexity.mobilestudio.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class StudioThemeMode { DARK, AMOLED, LIGHT }

object StudioPalette {
    val ElectricBlue = Color(0xFF2979FF)
    val ElectricBlueGlow = Color(0xFF448AFF)
    val DarkBg = Color(0xFF0D1117)
    val DarkSurface = Color(0xFF161B22)
    val DarkElevated = Color(0xFF1F2630)
    val AmoledBg = Color(0xFF000000)
    val AmoledSurface = Color(0xFF0A0D12)
    val GlassBorderDark = Color(0x26FFFFFF)
    val TextPrimary = Color(0xFFE6EDF3)
    val TextSecondary = Color(0xFF8B949E)
    val SuccessGreen = Color(0xFF3FB950)
    val WarningAmber = Color(0xFFD29922)
    val ErrorRed = Color(0xFFF85149)
}

@Composable
fun MobileStudioTheme(
    mode: StudioThemeMode = StudioThemeMode.DARK,
    accentColor: Color = StudioPalette.ElectricBlue,
    content: @Composable () -> Unit
) {
    val colorScheme = when (mode) {
        StudioThemeMode.DARK -> darkColorScheme(
            primary = accentColor,
            secondary = StudioPalette.ElectricBlueGlow,
            background = StudioPalette.DarkBg,
            surface = StudioPalette.DarkSurface,
            surfaceVariant = StudioPalette.DarkElevated,
            onBackground = StudioPalette.TextPrimary,
            onSurface = StudioPalette.TextPrimary,
            onSurfaceVariant = StudioPalette.TextSecondary,
            outline = StudioPalette.GlassBorderDark
        )
        StudioThemeMode.AMOLED -> darkColorScheme(
            primary = accentColor,
            secondary = StudioPalette.ElectricBlueGlow,
            background = StudioPalette.AmoledBg,
            surface = StudioPalette.AmoledSurface,
            surfaceVariant = Color(0xFF12161F),
            onBackground = StudioPalette.TextPrimary,
            onSurface = StudioPalette.TextPrimary,
            onSurfaceVariant = StudioPalette.TextSecondary,
            outline = StudioPalette.GlassBorderDark
        )
        StudioThemeMode.LIGHT -> lightColorScheme(
            primary = accentColor,
            background = Color(0xFFF3F6FA),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFE6ECF5)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val glassGradient = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        )
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(glassGradient)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape),
        content = content
    )
}
