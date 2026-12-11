package com.example.pantrypal.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF9BDBC1),
    onPrimary = Color(0xFF003829),
    primaryContainer = Color(0xFF10543F),
    onPrimaryContainer = Color(0xFFC1F5DC),
    secondary = Color(0xFFFFD07E),
    onSecondary = Color(0xFF422C00),
    secondaryContainer = Color(0xFF604207),
    onSecondaryContainer = Color(0xFFFFE3AD),
    tertiary = Color(0xFFFFB4A0),
    onTertiary = Color(0xFF621B0B),
    tertiaryContainer = Color(0xFF802F1C),
    onTertiaryContainer = Color(0xFFFFDBD1),
    background = Color(0xFF101B18),
    onBackground = Color(0xFFE4EAE3),
    surface = Color(0xFF101B18),
    onSurface = Color(0xFFE4EAE3),
    surfaceVariant = Color(0xFF394B44),
    onSurfaceVariant = Color(0xFFBDCFC5),
    surfaceDim = Color(0xFF101B18),
    surfaceBright = Color(0xFF364640),
    surfaceContainerLowest = Color(0xFF091310),
    surfaceContainerLow = Color(0xFF16231E),
    surfaceContainer = Color(0xFF1C2B25),
    surfaceContainerHigh = Color(0xFF26372F),
    surfaceContainerHighest = Color(0xFF32443B),
    outline = Color(0xFF8EA69A),
    outlineVariant = Color(0xFF42564C)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF104F3E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8EFDC),
    onPrimaryContainer = Color(0xFF092F25),
    secondary = Color(0xFF785100),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE2A1),
    onSecondaryContainer = Color(0xFF372300),
    tertiary = Color(0xFFB33D23),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDACD),
    onTertiaryContainer = Color(0xFF431406),
    background = Color(0xFFFFF9ED),
    onBackground = Color(0xFF202D25),
    surface = Color(0xFFFFF9ED),
    onSurface = Color(0xFF202D25),
    surfaceVariant = Color(0xFFEAE6D9),
    onSurfaceVariant = Color(0xFF49554C),
    surfaceDim = Color(0xFFE1DBCC),
    surfaceBright = Color(0xFFFFFBF3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFDF7),
    surfaceContainer = Color(0xFFF6EFDF),
    surfaceContainerHigh = Color(0xFFEFE7D4),
    surfaceContainerHighest = Color(0xFFE7DECA),
    outline = Color(0xFF71796E),
    outlineVariant = Color(0xFFCFCBBC)
)

private val BaseTypography = Typography()

private val PantryPalTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
    titleMedium = BaseTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = BaseTypography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = BaseTypography.bodyLarge,
    bodyMedium = BaseTypography.bodyMedium,
    bodySmall = BaseTypography.bodySmall,
    labelLarge = BaseTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = BaseTypography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
    labelSmall = BaseTypography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
)

private val PantryPalShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PantryPalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.surface.toArgb()
            window.navigationBarColor = colorScheme.surfaceContainer.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        typography = PantryPalTypography,
        shapes = PantryPalShapes,
        content = content
    )
}
