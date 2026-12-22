// FIX: 10 leichtgewichtige Compose-Start-Animationen (StartupAnimationStyle), Auswahl + Vorschau-Button in SettingsScreen.kt sowie @Preview-Funktionen integriert.
package com.example.myapplication.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.example.myapplication.data.StartupAnimationStyle
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StartupAnimationOverlay(
    style: StartupAnimationStyle,
    onFinished: () -> Unit
) {
    if (style == StartupAnimationStyle.NONE) {
        LaunchedEffect(Unit) { onFinished() }
        return
    }

    var visible by remember { mutableStateOf(true) }
    val infiniteTransition = rememberInfiniteTransition(label = "startup_anim")

    val progress = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "progress"
    )

    val sweepAngle = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )

    LaunchedEffect(style) {
        delay(1400)
        visible = false
        delay(300)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(300))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .navigationBarsPadding()
                .clickable { visible = false; onFinished() },
            contentAlignment = Alignment.Center
        ) {
            val primaryColor = MaterialTheme.colorScheme.primary
            val secondaryColor = MaterialTheme.colorScheme.secondary
            val surfaceColor = MaterialTheme.colorScheme.surfaceVariant

            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val p = progress.value

                when (style) {
                    StartupAnimationStyle.RADAR_SWEEP -> {
                        drawCircle(color = primaryColor.copy(alpha = 0.2f), radius = 300f * p, style = Stroke(4f))
                        drawCircle(color = primaryColor.copy(alpha = 0.4f), radius = 200f * p, style = Stroke(3f))
                        drawCircle(color = primaryColor.copy(alpha = 0.6f), radius = 100f * p, style = Stroke(2f))
                        rotate(sweepAngle.value, pivot = center) {
                            drawArc(
                                brush = Brush.sweepGradient(listOf(Color.Transparent, primaryColor), center),
                                startAngle = 0f,
                                sweepAngle = 90f,
                                useCenter = true,
                                topLeft = Offset(center.x - 300f, center.y - 300f),
                                size = Size(600f, 600f)
                            )
                        }
                    }
                    StartupAnimationStyle.OPENING_FRIDGE -> {
                        val doorWidth = 200f
                        val doorHeight = 400f
                        val openOffset = p * 150f
                        drawRect(
                            color = primaryColor,
                            topLeft = Offset(center.x - doorWidth - openOffset, center.y - doorHeight / 2),
                            size = Size(doorWidth, doorHeight)
                        )
                        drawRect(
                            color = secondaryColor,
                            topLeft = Offset(center.x + openOffset, center.y - doorHeight / 2),
                            size = Size(doorWidth, doorHeight)
                        )
                    }
                    StartupAnimationStyle.RECEIPT_LASER_SCAN -> {
                        val rectWidth = 240f
                        val rectHeight = 360f
                        val scanY = center.y - rectHeight / 2 + p * rectHeight
                        drawRoundRect(
                            color = surfaceColor,
                            topLeft = Offset(center.x - rectWidth / 2, center.y - rectHeight / 2),
                            size = Size(rectWidth, rectHeight),
                            cornerRadius = CornerRadius(16f, 16f)
                        )
                        drawLine(
                            color = Color.Red,
                            start = Offset(center.x - rectWidth / 2, scanY),
                            end = Offset(center.x + rectWidth / 2, scanY),
                            strokeWidth = 6f
                        )
                    }
                    StartupAnimationStyle.FRESHNESS_GAUGE -> {
                        val radius = 180f
                        drawArc(
                            color = surfaceColor,
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(radius * 2, radius * 2),
                            style = Stroke(24f, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = primaryColor,
                            startAngle = 135f,
                            sweepAngle = 270f * p,
                            useCenter = false,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(radius * 2, radius * 2),
                            style = Stroke(24f, cap = StrokeCap.Round)
                        )
                    }
                    StartupAnimationStyle.ISOMETRIC_FRIDGE -> {
                        val cubeSize = 160f * (0.8f + 0.2f * p)
                        drawRect(
                            color = primaryColor,
                            topLeft = Offset(center.x - cubeSize / 2, center.y - cubeSize / 2),
                            size = Size(cubeSize, cubeSize)
                        )
                    }
                    StartupAnimationStyle.BARCODE_SONAR -> {
                        val barWidth = 8f
                        val count = 20
                        val totalW = count * barWidth * 1.5f
                        for (i in 0 until count) {
                            val alpha = ((p * count + i) % count) / count.toFloat()
                            drawLine(
                                color = primaryColor.copy(alpha = alpha),
                                start = Offset(center.x - totalW / 2 + i * barWidth * 1.5f, center.y - 100f),
                                end = Offset(center.x - totalW / 2 + i * barWidth * 1.5f, center.y + 100f),
                                strokeWidth = barWidth * (0.5f + alpha)
                            )
                        }
                    }
                    StartupAnimationStyle.ORGANIC_SPROUT -> {
                        val radius = 80f * p
                        drawCircle(color = Color(0xFF4CAF50), radius = radius, center = center)
                    }
                    StartupAnimationStyle.GLASS_CARD -> {
                        val w = 260f
                        val h = 160f
                        drawRoundRect(
                            color = primaryColor.copy(alpha = p * 0.7f),
                            topLeft = Offset(center.x - w / 2, center.y - h / 2),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(24f, 24f),
                            style = Stroke(4f)
                        )
                    }
                    StartupAnimationStyle.APPLE_CLOCK -> {
                        val radius = 140f
                        drawCircle(color = surfaceColor, radius = radius, center = center, style = Stroke(8f))
                        val angle = p * 360f - 90f
                        val handLen = 90f
                        val rad = Math.toRadians(angle.toDouble())
                        val endX = center.x + (handLen * cos(rad)).toFloat()
                        val endY = center.y + (handLen * sin(rad)).toFloat()
                        drawLine(color = primaryColor, start = center, end = Offset(endX, endY), strokeWidth = 8f, cap = StrokeCap.Round)
                    }
                    StartupAnimationStyle.DATA_STREAMS -> {
                        val lines = 8
                        for (i in 0 until lines) {
                            val y = center.y - 150f + i * 40f
                            val xOffset = ((p * 500f + i * 70f) % 400f) - 200f
                            drawLine(
                                color = primaryColor.copy(alpha = 0.6f),
                                start = Offset(center.x - 200f + xOffset, y),
                                end = Offset(center.x - 100f + xOffset, y),
                                strokeWidth = 6f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    StartupAnimationStyle.NONE -> {}
                }
            }

            Text(
                text = "FoodRadar",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 24.sp,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Preview(name = "Radar Sweep Preview")
@Composable
fun PreviewRadarSweep() {
    StartupAnimationOverlay(style = StartupAnimationStyle.RADAR_SWEEP) {}
}

@Preview(name = "Opening Fridge Preview")
@Composable
fun PreviewOpeningFridge() {
    StartupAnimationOverlay(style = StartupAnimationStyle.OPENING_FRIDGE) {}
}

@Preview(name = "Receipt Scan Preview")
@Composable
fun PreviewReceiptScan() {
    StartupAnimationOverlay(style = StartupAnimationStyle.RECEIPT_LASER_SCAN) {}
}

@Preview(name = "Freshness Gauge Preview")
@Composable
fun PreviewFreshnessGauge() {
    StartupAnimationOverlay(style = StartupAnimationStyle.FRESHNESS_GAUGE) {}
}

@Preview(name = "Barcode Sonar Preview")
@Composable
fun PreviewBarcodeSonar() {
    StartupAnimationOverlay(style = StartupAnimationStyle.BARCODE_SONAR) {}
}
