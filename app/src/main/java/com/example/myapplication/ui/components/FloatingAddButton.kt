// FIX: Defekten Glass-Button repariert (BlurEffect mit TileMode.Clamp auf äußerem Container entfernt,
// da dieser Text/Icon unleserlich verwischte und rechteckige Farb-Artefakte erzeugte).
// FIX: Mehrschichtiges 3D-Glassmorphism-Design mit scharfem Vordergrund, Glanzkante und Haptik umgesetzt.
package com.example.myapplication.ui.components

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.R

/**
 * WindowSizeClass-Einteilung nach Android Material 3 Richtlinien.
 */
enum class WindowSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED;

    companion object {
        fun fromWidthDp(widthDp: Int): WindowSizeClass = when {
            widthDp < 600 -> COMPACT
            widthDp < 840 -> MEDIUM
            else -> EXPANDED
        }
    }
}

/**
 * 3D-Button im Tactile-Glassmorphism-Design mit haptischem Feedback, adaptivem Schatten
 * für Smartphones, Foldables und Tablets sowie gestochen scharfem Icon und Text.
 */
// FIX: Vorrats-Filter auf platzsparende 1-Zeilen-Steuerung mit aufklappbarem Filter-Sheet/Zähler umgestellt, Vorrats-Karten (volle Namen, Nutri-Score auf Bild, grüner kompakter FAB, Scroll-Keys) sowie Kontrast-Feinschliffe an Start-Animationen umgesetzt.
@Composable
fun FloatingAddButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String = stringResource(R.string.hinzufuegen),
    expanded: Boolean = true,
    enablePulseAnimation: Boolean = true,
) {
    val primaryColor = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val primaryDark = Color(
        red = (primaryColor.red * 0.72f).coerceIn(0f, 1f),
        green = (primaryColor.green * 0.72f).coerceIn(0f, 1f),
        blue = (primaryColor.blue * 0.72f).coerceIn(0f, 1f),
        alpha = 1f
    )
    val primaryLight = Color(
        red = (primaryColor.red + (1f - primaryColor.red) * 0.22f).coerceIn(0f, 1f),
        green = (primaryColor.green + (1f - primaryColor.green) * 0.22f).coerceIn(0f, 1f),
        blue = (primaryColor.blue + (1f - primaryColor.blue) * 0.22f).coerceIn(0f, 1f),
        alpha = 1f
    )
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val screenWidthDp = with(density) { containerSize.width.toDp().value.toInt() }
    val screenHeightDp = with(density) { containerSize.height.toDp().value.toInt() }

    // Adaptive Fenstergröße & Scharnier-Erkennung (Foldable / Hinge)
    val windowSizeClass = remember(screenWidthDp) {
        WindowSizeClass.fromWidthDp(screenWidthDp)
    }

    val isFoldableOrHinge = remember(screenWidthDp, screenHeightDp) {
        val ratio = screenWidthDp.toFloat() / screenHeightDp.coerceAtLeast(1).toFloat()
        val isSquareRatio = ratio in 0.75f..1.35f
        val isLargeScreen = (screenWidthDp >= 600) && (screenHeightDp >= 600)
        isSquareRatio || isLargeScreen
    }

    val baseShadowElevation = when (windowSizeClass) {
        WindowSizeClass.COMPACT -> if (isFoldableOrHinge) 10.dp else 8.dp
        WindowSizeClass.MEDIUM -> if (isFoldableOrHinge) 14.dp else 12.dp
        WindowSizeClass.EXPANDED -> 16.dp
    }

    val adaptiveTextBlurRadius = when (windowSizeClass) {
        WindowSizeClass.COMPACT -> if (isFoldableOrHinge) 4.5f else 3.5f
        WindowSizeClass.MEDIUM -> 5f
        WindowSizeClass.EXPANDED -> 6f
    }

    // Physisches Klick-Gefühl beim Herunterdrücken
    LaunchedEffect(isPressed) {
        if (isPressed) {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        }
    }

    val context = LocalContext.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
    }
    val isPowerSaveMode = remember(powerManager) {
        powerManager?.isPowerSaveMode == true
    }
    val animatorScale = remember(context) {
        try {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        } catch (_: Throwable) { 1f }
    }
    val animationsEnabled = animatorScale > 0f
    val lifecycleOwner = LocalLifecycleOwner.current
    val isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    val shouldAnimatePulse = enablePulseAnimation && !isPowerSaveMode && animationsEnabled && isResumed

    val pulseGlow by if (shouldAnimatePulse) {
        val infiniteTransition = rememberInfiniteTransition(label = "fab_glow_pulse")
        infiniteTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.80f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_glow"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.6f) }
    }

    val glassAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 0.50f,
        animationSpec = tween(durationMillis = 150),
        label = "fab_glass_alpha"
    )

    // Mechanisches Eindrücken mit straffer Feder
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "fab_scale"
    )

    val pressOffsetY by animateDpAsState(
        targetValue = if (isPressed) 3.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "fab_press_offset"
    )
    val pressOffsetYPx = with(density) { pressOffsetY.toPx() }

    val rotationOnPress by animateFloatAsState(
        targetValue = if (isPressed) 90f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "fab_rot"
    )

    val shadowElevation by animateDpAsState(
        targetValue = if (isPressed) 3.dp else (baseShadowElevation + (pulseGlow * 3f).dp),
        animationSpec = tween(120),
        label = "fab_shadow"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = pressOffsetYPx
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = shadowElevation,
                shape = CircleShape,
                ambientColor = primaryDark.copy(alpha = if (isPressed) 0.75f else pulseGlow * 0.55f),
                spotColor = primaryColor.copy(alpha = if (isPressed) 0.85f else pulseGlow * 0.7f)
            )
            .clip(CircleShape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        primaryLight.copy(alpha = (glassAlpha + 0.38f).coerceAtMost(0.96f)),
                        primaryColor.copy(alpha = (glassAlpha + 0.42f).coerceAtMost(0.98f)),
                        primaryDark.copy(alpha = (glassAlpha + 0.44f).coerceAtMost(1f))
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(320f, 220f)
                )
            )
            .drawWithCache {
                val topHighlightBrush = Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = if (isPressed) 0.36f else 0.26f),
                    0.46f to Color.White.copy(alpha = 0.05f),
                    0.55f to Color.Transparent,
                    1.0f to primaryLight.copy(alpha = 0.16f)
                )
                val innerLensGlow = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.20f * pulseGlow),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.28f, size.height * 0.25f),
                    radius = size.maxDimension * 0.7f
                )
                val cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                onDrawBehind {
                    drawRoundRect(
                        brush = innerLensGlow,
                        size = Size(size.width, size.height),
                        cornerRadius = cornerRadius
                    )
                    drawRoundRect(
                        brush = topHighlightBrush,
                        size = Size(size.width, size.height),
                        cornerRadius = cornerRadius
                    )
                }
            }
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isPressed) 0.85f else 0.55f),
                        primaryLight.copy(alpha = if (isPressed) 0.75f else 0.45f),
                        Color.White.copy(alpha = if (isPressed) 0.80f else 0.55f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(260f, 160f)
                ),
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                role = Role.Button,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = if (expanded) 16.dp else 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = text,
                tint = Color.White,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { rotationZ = rotationOnPress }
            )
            androidx.compose.animation.AnimatedVisibility(visible = expanded) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = text,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 0.2.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.copy(
                            shadow = Shadow(
                                color = Color(0x55000000),
                                offset = Offset(0f, 1f),
                                blurRadius = adaptiveTextBlurRadius
                            )
                        )
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF8F9FA)
@Composable
private fun FloatingAddButtonPreview() {
    Box(modifier = Modifier.padding(24.dp)) {
        FloatingAddButton(onClick = {})
    }
}
