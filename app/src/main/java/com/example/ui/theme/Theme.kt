package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ForgeTealBright,
    onPrimary = ForgeNavyDeep,
    primaryContainer = ForgeTealDarkContainer,
    onPrimaryContainer = ForgeTealBright,
    secondary = ForgeAmberBright,
    onSecondary = ForgeNavyDeep,
    secondaryContainer = ForgeAmberDarkContainer,
    onSecondaryContainer = ForgeAmberBright,
    tertiary = ForgeSuccess,
    onTertiary = ForgeNavyDeep,
    background = ForgeNavyDeep,
    onBackground = ForgeTextLight,
    surface = ForgeNavySurface,
    onSurface = ForgeTextLight,
    surfaceVariant = ForgeNavyCard,
    onSurfaceVariant = ForgeTextMutedLight,
    surfaceContainerLow = ForgeNavySurface,
    surfaceContainer = ForgeNavyCard,
    surfaceContainerHigh = ForgeNavyElevated,
    outline = ForgeOutlineDark,
    outlineVariant = ForgeOutlineDark.copy(alpha = 0.6f),
    error = ForgeError,
    onError = Color.White,
    errorContainer = ForgeErrorDarkContainer,
    onErrorContainer = Color(0xFFFCA5A5)
)

private val LightColorScheme = lightColorScheme(
    primary = ForgeTeal,
    onPrimary = Color.White,
    primaryContainer = ForgeTealLightContainer,
    onPrimaryContainer = Color(0xFF0F3D3E),
    secondary = ForgeAmber,
    onSecondary = Color.White,
    secondaryContainer = ForgeAmberLightContainer,
    onSecondaryContainer = Color(0xFF422806),
    tertiary = ForgeSuccess,
    onTertiary = Color.White,
    background = ForgeIceBackground,
    onBackground = ForgeTextDark,
    surface = ForgeIceSurface,
    onSurface = ForgeTextDark,
    surfaceVariant = ForgeIceVariant,
    onSurfaceVariant = ForgeTextMutedDark,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = ForgeIceSurface,
    surfaceContainerHigh = ForgeIceVariant,
    outline = ForgeOutlineLight,
    outlineVariant = ForgeOutlineLight.copy(alpha = 0.7f),
    error = ForgeError,
    onError = Color.White,
    errorContainer = ForgeErrorLightContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ZipForgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
