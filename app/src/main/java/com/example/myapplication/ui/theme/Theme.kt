// FIX: Altes Branding („Kühlschrank Profi“) durch „FoodRadar“ ersetzt und Angebots-Radar-Start bis nach Abschluss des Onboardings verzögert.
// FIX: Kühlschrank-Ansicht auf eisblaues Glassmorphism-Design umgestellt und Speisekammer mit plastischen 3D-Regalböden sowie kontrastreichen Text-Plaketten neu gestaltet.
// FIX: Echte 3D-Zentralperspektive mit Seitenwänden, Tiefe, 3D-Regalböden und Kontakt-Schatten für stehende Produkte in Kühlschrank und Speisekammer umgesetzt.
package com.example.myapplication.ui.theme

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.data.AppThemeMode
import com.example.myapplication.data.BackgroundPreset
import com.example.myapplication.data.LocalUiAppearanceConfig
import com.example.myapplication.data.UiAppearanceConfig

// Modern Fresh Palette - FoodRadar 🍏
val FridgeGlassGradientTop = Color(0xFFE8F6FF)
val FridgeGlassGradientBottom = Color(0xFFD0ECFF)
val FridgeInteriorFrontIce = Color(0xFFD6EFFF)
val FridgeInteriorBackBlueGrey = Color(0xFFB3D9F2)
val FridgeGlassLayer = Color.White.copy(alpha = 0.55f)
val FridgeGlassBorder = Color.White.copy(alpha = 0.85f)
val FridgeGlassShelfTint = Color(0xFF80DEEA).copy(alpha = 0.45f)
val FridgeTextAnthracite = Color(0xFF0F172A)

// Helle 3D-Speisekammer Palette
val PantryBackWallCream = Color(0xFFF6EFE6)
val PantryBackWallWarm = Color(0xFFE6D7C3)
val PantryWoodDeckLight = Color(0xFFF2DEC2)
val PantryWoodDeckMid = Color(0xFFE2BE93)
val PantryWoodFrontEdge = Color(0xFFD4A674)
val PantryWoodFrontBottom = Color(0xFFB4814F)
val PantryPlaqueBackground = Color.White.copy(alpha = 0.90f)
val PantryPlaqueBorder = Color(0xFFE2C9A8)
val PantryTextSlate = Color(0xFF0F172A)

// FIX: Warme Salbei-, Apricot- und Creme-Akzente für eine freundlichere Material-3-Oberfläche.
private val GreenPrimaryLight = Color(0xFF426B4A)
private val GreenOnPrimaryLight = Color(0xFFFFFFFF)
private val GreenPrimaryContainerLight = Color(0xFFD0E8CC)
private val GreenOnPrimaryContainerLight = Color(0xFF12351C)

private val GreenSecondaryLight = Color(0xFF9A5528)
private val GreenOnSecondaryLight = Color(0xFFFFFFFF)
private val GreenSecondaryContainerLight = Color(0xFFFFDCC8)
private val GreenOnSecondaryContainerLight = Color(0xFF351000)

private val BackgroundLight = Color(0xFFFAF7F2)
private val OnBackgroundLight = Color(0xFF2B2926)
private val SurfaceLight = Color(0xFFFFFDF9)
private val OnSurfaceLight = Color(0xFF2B2926)
private val SurfaceVariantLight = Color(0xFFF3EDE2)
private val OnSurfaceVariantLight = Color(0xFF51453C)

// Dark Theme Palette
private val GreenPrimaryDark = Color(0xFFB4D5AF)
private val GreenOnPrimaryDark = Color(0xFF1D3822)
private val GreenPrimaryContainerDark = Color(0xFF2C5032)
private val GreenOnPrimaryContainerDark = Color(0xFFD0E8CC)

private val GreenSecondaryDark = Color(0xFFFFB68A)
private val GreenOnSecondaryDark = Color(0xFF562000)
private val GreenSecondaryContainerDark = Color(0xFF713810)
private val GreenOnSecondaryContainerDark = Color(0xFFFFDCC8)

private val BackgroundDark = Color(0xFF1C1A17)
private val OnBackgroundDark = Color(0xFFECE5DD)
private val SurfaceDark = Color(0xFF26231F)
private val OnSurfaceDark = Color(0xFFECE5DD)
private val SurfaceVariantDark = Color(0xFF51453C)
private val OnSurfaceVariantDark = Color(0xFFD8C5B6)

val LightColorScheme: ColorScheme = lightColorScheme(
    primary = GreenPrimaryLight,
    onPrimary = GreenOnPrimaryLight,
    primaryContainer = GreenPrimaryContainerLight,
    onPrimaryContainer = GreenOnPrimaryContainerLight,
    secondary = GreenSecondaryLight,
    onSecondary = GreenOnSecondaryLight,
    secondaryContainer = GreenSecondaryContainerLight,
    onSecondaryContainer = GreenOnSecondaryContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight
)

val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = GreenPrimaryDark,
    onPrimary = GreenOnPrimaryDark,
    primaryContainer = GreenPrimaryContainerDark,
    onPrimaryContainer = GreenOnPrimaryContainerDark,
    secondary = GreenSecondaryDark,
    onSecondary = GreenOnSecondaryDark,
    secondaryContainer = GreenSecondaryContainerDark,
    onSecondaryContainer = GreenOnSecondaryContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark
)

val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp
    )
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KuehlschrankProfiTheme(
    config: UiAppearanceConfig = LocalUiAppearanceConfig.current,
    darkTheme: Boolean = when(config.themeMode) {
        AppThemeMode.DARK, AppThemeMode.OLED_BLACK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    },
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val primaryColor = Color(config.accentPreset.colorHex)
    val baseScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val isPrimaryLight = androidx.core.graphics.ColorUtils.calculateLuminance(primaryColor.toArgb()) > 0.5
    val onPrimaryColor = if (isPrimaryLight) Color.Black else Color.White

    val colorScheme = if (config.themeMode == AppThemeMode.OLED_BLACK) {
        DarkColorScheme.copy(
            background = Color.Black,
            surface = Color(0xFF121212),
            primary = primaryColor,
            onPrimary = onPrimaryColor
        )
    } else {
        baseScheme.copy(primary = primaryColor, onPrimary = onPrimaryColor)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val currentDensity = androidx.compose.ui.platform.LocalDensity.current
    val customDensity = androidx.compose.ui.unit.Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale * config.appFontScale
    )

    androidx.compose.runtime.CompositionLocalProvider(
        // FIX: Kontrast nur zur Darstellung anwenden.
        LocalUiAppearanceConfig provides if (config.highContrastMode) config.copy(
            mhdTrafficLightStyle = com.example.myapplication.data.MhdTrafficLightStyle.HIGH_CONTRAST,
            highContrastText = true, cardOpacity = 1f
        ) else config,
        androidx.compose.ui.platform.LocalDensity provides customDensity
    ) {
        MaterialTheme(
            colorScheme = if (config.highContrastMode && !darkTheme) colorScheme.copy(
                surface = Color.White, onSurface = Color.Black, onSurfaceVariant = Color(0xFF151B24),
                outline = Color(0xFF253246), outlineVariant = Color(0xFF475569),
                primary = Color(0xFF003D72), onPrimary = Color.White
            ) else colorScheme,
            typography = AppTypography,
            shapes = Shapes(
                small = RoundedCornerShape((config.cardCornerRadiusDp * 0.4f).toInt().coerceAtLeast(4).dp),
                medium = RoundedCornerShape((config.cardCornerRadiusDp * 0.7f).toInt().coerceAtLeast(8).dp),
                large = RoundedCornerShape(config.cardCornerRadiusDp.dp),
                extraLarge = RoundedCornerShape((config.cardCornerRadiusDp * 1.3f).toInt().coerceAtLeast(24).dp)
            ),
            content = content
        )
    }
}

@Composable
fun AppBackgroundContainer(
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    config: UiAppearanceConfig = LocalUiAppearanceConfig.current,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = when(config.themeMode) {
        AppThemeMode.DARK, AppThemeMode.OLED_BLACK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    Box(modifier = modifier.fillMaxSize()) {
        // FIX: Wenn OLED_BLACK gewählt ist, echtes Schwarz (#000000) statt Farbverläufen rendern.
        if (config.themeMode == AppThemeMode.OLED_BLACK) {
            Box(
                modifier = androidx.compose.ui.Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        } else if (config.backgroundPreset == BackgroundPreset.CUSTOM_IMAGE && !config.customBackgroundUri.isNullOrBlank()) {
            coil.compose.AsyncImage(
                model = config.customBackgroundUri,
                contentDescription = "Hintergrundbild",
                modifier = androidx.compose.ui.Modifier
                    .fillMaxSize()
                    .then(if (config.backgroundBlurDp > 0f) androidx.compose.ui.Modifier.blur(config.backgroundBlurDp.dp) else androidx.compose.ui.Modifier),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                onError = {
                    // Fallback on invalid URI / SecurityException
                }
            )
        } else {
            val bgGradient = when(config.backgroundPreset) {
                BackgroundPreset.WARM_LINEN -> if (isDark) listOf(Color(0xFF23201C), Color(0xFF181613)) else listOf(Color(0xFFFAF7F2), Color(0xFFF3ECE1))
                BackgroundPreset.FRESH_MINT -> if (isDark) listOf(Color(0xFF16251C), Color(0xFF0F1A13)) else listOf(Color(0xFFF0FDF4), Color(0xFFDCFCE7))
                BackgroundPreset.ICE_BLUE -> if (isDark) listOf(Color(0xFF142230), Color(0xFF0C1620)) else listOf(Color(0xFFF0F9FF), Color(0xFFE0F2FE))
                BackgroundPreset.SLATE_DARK -> if (isDark) listOf(Color(0xFF1E293B), Color(0xFF0F172A)) else listOf(Color(0xFFF1F5F9), Color(0xFFE2E8F0))
                BackgroundPreset.SAGE_KITCHEN -> if (isDark) listOf(Color(0xFF1C221D), Color(0xFF131814)) else listOf(Color(0xFFF4F7F4), Color(0xFFE2EBE2))
                BackgroundPreset.TERRACOTTA_WARM -> if (isDark) listOf(Color(0xFF281E19), Color(0xFF1B1310)) else listOf(Color(0xFFFDF6F0), Color(0xFFFBE8DB))
                BackgroundPreset.CUSTOM_IMAGE -> if (isDark) listOf(Color(0xFF1C1A17), Color(0xFF12100E)) else listOf(Color(0xFFFAF7F2), Color(0xFFF3ECE1))
            }
            Box(
                modifier = androidx.compose.ui.Modifier
                    .fillMaxSize()
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(bgGradient))
            )
        }

        if (config.backgroundDimAlpha > 0f) {
            Box(
                modifier = androidx.compose.ui.Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = config.backgroundDimAlpha))
            )
        }

        content()
    }
}
