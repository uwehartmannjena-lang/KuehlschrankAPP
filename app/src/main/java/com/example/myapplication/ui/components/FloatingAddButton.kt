// FIX: Defekten Glass-Button repariert (BlurEffect mit TileMode.Clamp auf äußerem Container entfernt,
// da dieser Text/Icon unleserlich verwischte und rechteckige Farb-Artefakte erzeugte).
// FIX: Mehrschichtiges 3D-Glassmorphism-Design mit scharfem Vordergrund, Glanzkante und Haptik umgesetzt.
package com.example.myapplication.ui.components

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
@Composable
fun FloatingAddButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String = "Hinzufügen",
) {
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

    val infiniteTransition = rememberInfiniteTransition(label = "fab_glow_pulse")
    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.80f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_glow"
    )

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
                ambientColor = Color(0xFF0066EE).copy(alpha = if (isPressed) 0.85f else pulseGlow * 0.8f),
                spotColor = Color(0xFF00D4FF).copy(alpha = if (isPressed) 0.95f else pulseGlow)
            )
            .clip(CircleShape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF00C6FF).copy(alpha = glassAlpha),
                        Color(0xFF0072FF).copy(alpha = glassAlpha),
                        Color(0xFF0048B5).copy(alpha = (glassAlpha + 0.04f).coerceAtMost(1f))
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(320f, 220f)
                )
            )
            .drawWithCache {
                // Obere 3D-Glaskuppel-Lichtreflexion (Specular Highlight) & untere Kantenbrechung
                val topHighlightBrush = Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = if (isPressed) 0.44f else 0.34f),
                    0.46f to Color.White.copy(alpha = 0.06f),
                    0.55f to Color.Transparent,
                    1.0f to Color(0xFF80F8FF).copy(alpha = 0.20f)
                )
                val innerLensGlow = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF90F4FF).copy(alpha = 0.28f * pulseGlow),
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
                        Color.White.copy(alpha = if (isPressed) 0.95f else 0.65f),
                        Color(0xFF80EEFF).copy(alpha = if (isPressed) 0.85f else 0.50f),
                        Color.White.copy(alpha = if (isPressed) 0.90f else 0.65f)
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
            .padding(horizontal = 20.dp, vertical = 14.dp),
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
                    .size(24.dp)
                    .graphicsLayer { rotationZ = rotationOnPress }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.5.sp,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                style = LocalTextStyle.current.copy(
                    shadow = Shadow(
                        color = Color(0x88001A4D),
                        offset = Offset(0f, 1.5f),
                        blurRadius = adaptiveTextBlurRadius
                    )
                )
            )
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
