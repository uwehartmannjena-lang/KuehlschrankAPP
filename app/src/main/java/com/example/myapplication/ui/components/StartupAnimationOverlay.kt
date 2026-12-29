// FIX: Alle 10 Start-Animationen in StartupAnimationOverlay.kt als detaillierte Canvas-Animationen mit zentriertem FoodRadar-Branding neu gebaut, Start-Animation-Button (kein Wortumbruch), abgeschnittene Chip-Reihen (FlowRow), FAB-Padding, dynamische BuildConfig-Version und AppLogger-Ausgabe repariert.
package com.example.myapplication.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.data.StartupAnimationStyle
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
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

    var visible by remember(style) { mutableStateOf(true) }
    val progressAnim = remember(style) { Animatable(0f) }

    LaunchedEffect(style) {
        progressAnim.snapTo(0f)
        progressAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2050, easing = FastOutSlowInEasing)
        )
        delay(120)
        visible = false
        delay(260)
        onFinished()
    }

    val p = progressAnim.value
    val titleAlpha = ((p - 0.12f) / 0.35f).coerceIn(0f, 1f)
    val subtitleAlpha = ((p - 0.32f) / 0.35f).coerceIn(0f, 1f)
    val titleOffsetY = (1f - titleAlpha) * 18f

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(220)),
        exit = fadeOut(animationSpec = tween(260))
    ) {
        val primaryColor = MaterialTheme.colorScheme.primary
        val secondaryColor = MaterialTheme.colorScheme.secondary
        val tertiaryColor = MaterialTheme.colorScheme.tertiary
        val backgroundColor = MaterialTheme.colorScheme.background
        val surfaceColor = MaterialTheme.colorScheme.surface
        val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
        val onBackgroundColor = MaterialTheme.colorScheme.onBackground

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.20f),
                            secondaryColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        radius = 950f
                    )
                )
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    visible = false
                    onFinished()
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Box(
                    modifier = Modifier.size(204.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        when (style) {
                            StartupAnimationStyle.RADAR_SWEEP ->
                                drawRadarSweep(p, primaryColor, secondaryColor)
                            StartupAnimationStyle.OPENING_FRIDGE ->
                                drawOpeningFridge(p, primaryColor, surfaceColor, surfaceVariantColor, onBackgroundColor)
                            StartupAnimationStyle.RECEIPT_LASER_SCAN ->
                                drawReceiptLaserScan(p, primaryColor, surfaceColor, onBackgroundColor)
                            StartupAnimationStyle.FRESHNESS_GAUGE ->
                                drawFreshnessGauge(p, primaryColor, surfaceVariantColor, onBackgroundColor)
                            StartupAnimationStyle.ISOMETRIC_FRIDGE ->
                                drawFridgeOrbit(p, primaryColor, secondaryColor, surfaceColor, onBackgroundColor)
                            StartupAnimationStyle.BARCODE_SONAR ->
                                drawBarcodeSonar(p, primaryColor, onBackgroundColor)
                            StartupAnimationStyle.ORGANIC_SPROUT ->
                                drawLeafRadar(p, primaryColor)
                            StartupAnimationStyle.GLASS_CARD ->
                                drawGlassCard(p, primaryColor, secondaryColor, surfaceColor)
                            StartupAnimationStyle.APPLE_CLOCK ->
                                drawAppleClock(p, primaryColor, surfaceColor, onBackgroundColor)
                            StartupAnimationStyle.DATA_STREAMS ->
                                drawDataStreams(p, primaryColor, secondaryColor, tertiaryColor)
                            StartupAnimationStyle.NONE -> {}
                        }
                    }

                    // Sanft hochzählender Prozentwert beim Frische-Tacho
                    if (style == StartupAnimationStyle.FRESHNESS_GAUGE) {
                        val animatedPercent = ((p / 0.85f).coerceIn(0f, 1f) * 100f).toInt()
                        val badgeColor = when {
                            animatedPercent < 40 -> Color(0xFFD32F2F)
                            animatedPercent < 75 -> Color(0xFFF57C00)
                            else -> Color(0xFF2E7D32)
                        }
                        Text(
                            text = "$animatedPercent %",
                            color = badgeColor,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
                Text(
                    text = "FridgeSave",
                    color = onBackgroundColor,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.graphicsLayer {
                        alpha = titleAlpha
                        translationY = titleOffsetY
                        scaleX = 0.94f + 0.06f * titleAlpha
                        scaleY = 0.94f + 0.06f * titleAlpha
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Vorrat im Blick.",
                    color = onBackgroundColor.copy(alpha = 0.72f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.graphicsLayer {
                        alpha = subtitleAlpha
                        translationY = (1f - subtitleAlpha) * 10f
                    }
                )
            }
        }
    }
}

// 1) Radar-Sweep: Konzentrische Ringe, rotierender Leuchtkegel, Frische-Blips und Blatt-Zentrum
private fun DrawScope.drawRadarSweep(p: Float, primary: Color, secondary: Color) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val maxR = size.minDimension * 0.45f

    // Fadenkreuz
    drawLine(primary.copy(alpha = 0.14f), Offset(c.x - maxR, c.y), Offset(c.x + maxR, c.y), 1.5f)
    drawLine(primary.copy(alpha = 0.14f), Offset(c.x, c.y - maxR), Offset(c.x, c.y + maxR), 1.5f)

    // 4 konzentrische Ringe
    listOf(0.28f, 0.52f, 0.76f, 1.0f).forEachIndexed { idx, factor ->
        val r = maxR * factor
        drawCircle(
            color = primary.copy(alpha = 0.16f + (3 - idx) * 0.07f),
            radius = r,
            center = c,
            style = Stroke(width = if (idx == 3) 3f else 2f)
        )
    }

    // Rotierender Leuchtkegel
    val sweepRotation = p * 540f
    rotate(degrees = sweepRotation, pivot = c) {
        drawArc(
            brush = Brush.sweepGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.68f to Color.Transparent,
                    0.92f to primary.copy(alpha = 0.35f),
                    1.0f to primary.copy(alpha = 0.75f)
                ),
                center = c
            ),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = true,
            topLeft = Offset(c.x - maxR, c.y - maxR),
            size = Size(maxR * 2f, maxR * 2f)
        )
        drawLine(
            color = primary,
            start = c,
            end = Offset(c.x + maxR, c.y),
            strokeWidth = 3.5f,
            cap = StrokeCap.Round
        )
    }

    // 4 Frische-Blips (Grün / Gelb)
    val blips = listOf(
        Triple(42.0, 0.58f, Color(0xFF43A047)),
        Triple(138.0, 0.76f, Color(0xFFFBC02D)),
        Triple(225.0, 0.48f, Color(0xFF2E7D32)),
        Triple(310.0, 0.72f, Color(0xFF66BB6A))
    )
    blips.forEachIndexed { i, (deg, distF, col) ->
        val rad = Math.toRadians(deg)
        val bx = c.x + (maxR * distF * cos(rad)).toFloat()
        val by = c.y + (maxR * distF * sin(rad)).toFloat()
        val pulse = ((p * 2.5f - i * 0.22f).coerceIn(0f, 1f))
        val alpha = sin(pulse * PI).toFloat().coerceIn(0.25f, 1f)
        drawCircle(col.copy(alpha = alpha * 0.32f), radius = 12f + 6f * alpha, center = Offset(bx, by))
        drawCircle(col.copy(alpha = alpha), radius = 5.5f, center = Offset(bx, by))
    }

    // Zentrales stilisiertes Blatt-Badge
    drawCircle(color = primary.copy(alpha = 0.18f), radius = maxR * 0.22f, center = c)
    drawCircle(color = primary, radius = maxR * 0.16f, center = c)
    val leaf = Path().apply {
        moveTo(c.x, c.y - maxR * 0.09f)
        cubicTo(c.x + maxR * 0.09f, c.y - maxR * 0.04f, c.x + maxR * 0.08f, c.y + maxR * 0.06f, c.x, c.y + maxR * 0.09f)
        cubicTo(c.x - maxR * 0.08f, c.y + maxR * 0.06f, c.x - maxR * 0.09f, c.y - maxR * 0.04f, c.x, c.y - maxR * 0.09f)
        close()
    }
    drawPath(leaf, color = Color.White)
    drawLine(secondary, Offset(c.x, c.y - maxR * 0.05f), Offset(c.x, c.y + maxR * 0.07f), 2f, cap = StrokeCap.Round)
}

// 2) Kühlschranktür: Abgerundeter Kühlschrank mit Perspektiv-Türöffnung, Innenlicht, Regalen & Lebensmitteln
private fun DrawScope.drawOpeningFridge(
    p: Float,
    primary: Color,
    surface: Color,
    surfaceVariant: Color,
    onBg: Color
) {
    val w = size.width * 0.56f
    val h = size.height * 0.80f
    val left = (size.width - w) / 2f
    val top = (size.height - h) / 2f
    val open = ((p - 0.12f) / 0.65f).coerceIn(0f, 1f)
    val corner = CornerRadius(22f, 22f)

    // Schatten
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.12f),
        topLeft = Offset(left + 6f, top + 10f),
        size = Size(w, h),
        cornerRadius = corner
    )

    // Korpus + warmes Innenlicht
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFF8E1).copy(alpha = 0.45f + 0.55f * open),
                Color(0xFFFFECB3).copy(alpha = 0.30f + 0.50f * open)
            ),
            startY = top,
            endY = top + h
        ),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = corner
    )

    // Regalböden & bunte Lebensmittel-Silhouetten im Inneren
    val shelf1Y = top + h * 0.34f
    val shelf2Y = top + h * 0.62f
    val shelf3Y = top + h * 0.84f
    listOf(shelf1Y, shelf2Y, shelf3Y).forEach { sy ->
        drawLine(
            color = onBg.copy(alpha = 0.25f * open),
            start = Offset(left + 12f, sy),
            end = Offset(left + w - 12f, sy),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
    }

    if (open > 0.08f) {
        val foodAlpha = ((open - 0.08f) / 0.45f).coerceIn(0f, 1f)
        // Milchflasche mit Etikett (Regal 2 links)
        drawRoundRect(
            color = Color(0xFF1E88E5).copy(alpha = foodAlpha),
            topLeft = Offset(left + w * 0.14f, shelf2Y - 40f),
            size = Size(22f, 38f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = foodAlpha * 0.92f),
            topLeft = Offset(left + w * 0.16f, shelf2Y - 26f),
            size = Size(18f, 12f),
            cornerRadius = CornerRadius(2f, 2f)
        )
        drawRoundRect(
            color = Color(0xFFBBDEFB).copy(alpha = foodAlpha),
            topLeft = Offset(left + w * 0.18f, shelf2Y - 48f),
            size = Size(14f, 10f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        // Roter Apfel mit Blatt (Regal 2 Mitte)
        drawCircle(
            color = Color(0xFFD32F2F).copy(alpha = foodAlpha),
            radius = 13f,
            center = Offset(left + w * 0.54f, shelf2Y - 14f)
        )
        drawLine(
            color = Color(0xFF5D4037).copy(alpha = foodAlpha),
            start = Offset(left + w * 0.54f, shelf2Y - 26f),
            end = Offset(left + w * 0.56f, shelf2Y - 33f),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
        drawOval(
            color = Color(0xFF43A047).copy(alpha = foodAlpha),
            topLeft = Offset(left + w * 0.55f, shelf2Y - 34f),
            size = Size(10f, 6f)
        )
        // Saft-Karton mit Ausgießer (Regal 3 rechts)
        drawRoundRect(
            color = Color(0xFFFF8F00).copy(alpha = foodAlpha),
            topLeft = Offset(left + w * 0.62f, shelf3Y - 36f),
            size = Size(24f, 34f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = foodAlpha * 0.85f),
            topLeft = Offset(left + w * 0.66f, shelf3Y - 41f),
            size = Size(10f, 6f),
            cornerRadius = CornerRadius(2f, 2f)
        )
        // Frischebox (Regal 1)
        drawRoundRect(
            color = Color(0xFF0288D1).copy(alpha = foodAlpha * 0.88f),
            topLeft = Offset(left + w * 0.22f, shelf1Y - 24f),
            size = Size(w * 0.56f, 22f),
            cornerRadius = CornerRadius(6f, 6f)
        )
    }

    // Außenrahmen des Korpus
    drawRoundRect(
        color = primary.copy(alpha = 0.85f),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = corner,
        style = Stroke(width = 4f)
    )

    // Perspektivisch aufschwingende Türen (Gefrierfach oben + Kühlfach unten)
    val doorScaleX = (1f - open * 0.76f).coerceIn(0.18f, 1f)
    val doorWidth = w * doorScaleX
    val perspectiveSkew = open * 16f
    val splitY = top + h * 0.34f

    fun drawDoor(yTop: Float, yBot: Float, handleTop: Float, handleHeight: Float) {
        val doorPath = Path().apply {
            moveTo(left, yTop)
            lineTo(left + doorWidth, yTop - perspectiveSkew * 0.45f)
            lineTo(left + doorWidth, yBot + perspectiveSkew * 0.45f)
            lineTo(left, yBot)
            close()
        }
        drawPath(
            path = doorPath,
            brush = Brush.horizontalGradient(
                colors = listOf(surface, surfaceVariant),
                startX = left,
                endX = left + doorWidth
            )
        )
        drawPath(doorPath, color = primary, style = Stroke(width = 3.5f, join = StrokeJoin.Round))
        // Metallgriff
        val handleX = left + doorWidth - (14f * doorScaleX).coerceAtLeast(5f)
        drawLine(
            color = Color(0xFF78909C),
            start = Offset(handleX, handleTop),
            end = Offset(handleX, handleTop + handleHeight),
            strokeWidth = 5f,
            cap = StrokeCap.Round
        )
    }

    drawDoor(top, splitY - 2f, top + h * 0.10f, h * 0.14f)
    drawDoor(splitY + 2f, top + h, splitY + h * 0.09f, h * 0.24f)
}

// 3) Bon-Scanner: Gezackter Kassenbon, Scan-Laser mit Lichtschein & aufgedeckte Häkchen
private fun DrawScope.drawReceiptLaserScan(p: Float, primary: Color, surface: Color, onBg: Color) {
    val w = size.width * 0.58f
    val h = size.height * 0.78f
    val slideIn = (p / 0.28f).coerceIn(0f, 1f)
    val left = (size.width - w) / 2f
    val top = (size.height - h) / 2f + (1f - slideIn) * 34f
    val teeth = 9
    val toothW = w / teeth
    val toothH = 8f

    val receiptPath = Path().apply {
        moveTo(left, top + toothH)
        for (i in 0 until teeth) {
            lineTo(left + i * toothW + toothW * 0.5f, top)
            lineTo(left + (i + 1) * toothW, top + toothH)
        }
        lineTo(left + w, top + h - toothH)
        for (i in teeth - 1 downTo 0) {
            lineTo(left + i * toothW + toothW * 0.5f, top + h)
            lineTo(left + i * toothW, top + h - toothH)
        }
        close()
    }

    // Schatten + Papier
    drawPath(receiptPath, color = surface)
    drawPath(receiptPath, color = onBg.copy(alpha = 0.22f), style = Stroke(width = 2.5f))

    // Kopfzeile
    drawRoundRect(
        color = primary.copy(alpha = 0.35f),
        topLeft = Offset(left + w * 0.22f, top + 20f),
        size = Size(w * 0.56f, 9f),
        cornerRadius = CornerRadius(4f, 4f)
    )

    val scanProgress = ((p - 0.18f) / 0.72f).coerceIn(0f, 1f)
    val laserY = top + 24f + scanProgress * (h - 48f)

    // Artikelzeilen + Preispunkte rechts + Häkchen nach Scan
    val rowCount = 5
    for (i in 0 until rowCount) {
        val ry = top + 46f + i * 24f
        val scanned = laserY >= ry
        val lineW = w * (0.42f + (i % 3) * 0.08f)
        drawRoundRect(
            color = if (scanned) primary.copy(alpha = 0.65f) else onBg.copy(alpha = 0.22f),
            topLeft = Offset(left + 16f, ry - 4f),
            size = Size(lineW, 7f),
            cornerRadius = CornerRadius(3.5f, 3.5f)
        )
        // Preisbalken rechts
        drawRoundRect(
            color = if (scanned) primary.copy(alpha = 0.55f) else onBg.copy(alpha = 0.18f),
            topLeft = Offset(left + w - 42f, ry - 4f),
            size = Size(20f, 7f),
            cornerRadius = CornerRadius(3.5f, 3.5f)
        )
        if (scanned) {
            val checkX = left + w - 14f
            val checkPath = Path().apply {
                moveTo(checkX - 5f, ry)
                lineTo(checkX - 1.5f, ry + 4f)
                lineTo(checkX + 5.5f, ry - 4f)
            }
            drawPath(checkPath, color = Color(0xFF2E7D32), style = Stroke(2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    // Leuchtender Scan-Laser mit breitem Lichtschein
    if (p in 0.15f..0.95f) {
        val beamH = 28f
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color(0xFF00E676).copy(alpha = 0.40f), Color.Transparent),
                startY = laserY - beamH,
                endY = laserY + beamH
            ),
            topLeft = Offset(left - 14f, laserY - beamH),
            size = Size(w + 28f, beamH * 2f)
        )
        drawLine(
            color = Color(0xFF00C853),
            start = Offset(left - 16f, laserY),
            end = Offset(left + w + 16f, laserY),
            strokeWidth = 4f,
            cap = StrokeCap.Round
        )
    }
}

// 4) Frische-Tacho: 270°-Tacho mit Ticks, Rot->Gelb->Grün-Verlauf und schwingender Nadel
private fun DrawScope.drawFreshnessGauge(p: Float, primary: Color, surfaceVariant: Color, onBg: Color) {
    val c = Offset(size.width / 2f, size.height * 0.53f)
    val radius = size.minDimension * 0.40f
    val arcTopLeft = Offset(c.x - radius, c.y - radius)
    val arcSize = Size(radius * 2f, radius * 2f)

    // Hintergrund-Bogen (270°)
    drawArc(
        color = surfaceVariant,
        startAngle = 135f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = Stroke(width = 18f, cap = StrokeCap.Round)
    )

    // Farbiger Verlauf (Rot -> Gelb -> Grün)
    val sweepP = (p / 0.85f).coerceIn(0f, 1f)
    drawArc(
        brush = Brush.sweepGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFF43A047),
                0.35f to Color(0xFFE53935),
                0.65f to Color(0xFFFBC02D),
                0.95f to Color(0xFF2E7D32)
            ),
            center = c
        ),
        startAngle = 135f,
        sweepAngle = 270f * sweepP,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = Stroke(width = 18f, cap = StrokeCap.Round)
    )

    // Teilstriche (Ticks) entlang des 270°-Bogens
    val tickCount = 19
    for (i in 0 until tickCount) {
        val deg = 135.0 + (270.0 / (tickCount - 1)) * i
        val rad = Math.toRadians(deg)
        val isMajor = i % 3 == 0
        val innerR = radius - (if (isMajor) 26f else 20f)
        val outerR = radius - 11f
        drawLine(
            color = onBg.copy(alpha = if (isMajor) 0.72f else 0.42f),
            start = Offset(c.x + (innerR * cos(rad)).toFloat(), c.y + (innerR * sin(rad)).toFloat()),
            end = Offset(c.x + (outerR * cos(rad)).toFloat(), c.y + (outerR * sin(rad)).toFloat()),
            strokeWidth = if (isMajor) 3.5f else 2f,
            cap = StrokeCap.Round
        )
    }

    // Nadel mit leichtem Überschwingen
    val needleAngle = 135f + 270f * sweepP + sin(p * PI * 3f).toFloat() * (1f - sweepP) * 8f
    val rad = Math.toRadians(needleAngle.toDouble())
    val needleLen = radius - 22f
    val tip = Offset(c.x + (needleLen * cos(rad)).toFloat(), c.y + (needleLen * sin(rad)).toFloat())

    drawLine(Color.Black.copy(alpha = 0.16f), Offset(c.x + 2f, c.y + 3f), Offset(tip.x + 2f, tip.y + 3f), 7f, cap = StrokeCap.Round)
    drawLine(primary, c, tip, 6.5f, cap = StrokeCap.Round)

    // Hub in der Mitte
    drawCircle(color = onBg.copy(alpha = 0.15f), radius = 14f, center = c)
    drawCircle(color = primary, radius = 10f, center = c)
    drawCircle(color = Color.White, radius = 4f, center = c)
}

// 5) Kühlschrank-Orbit: Mini-Kühlschrank in der Mitte + 2 elliptische Umlaufbahnen + 4 kreisende Elemente
private fun DrawScope.drawFridgeOrbit(p: Float, primary: Color, secondary: Color, surface: Color, onBg: Color) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val rx = size.minDimension * 0.44f
    val ry = size.minDimension * 0.21f
    val angles = listOf(-24f, 24f)

    // Hintere Bahn-Hälften
    angles.forEachIndexed { idx, tilt ->
        rotate(tilt, pivot = c) {
            drawArc(
                color = (if (idx == 0) primary else secondary).copy(alpha = 0.30f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(c.x - rx, c.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(2.5f)
            )
        }
    }

    // Mini-Kühlschrank im Zentrum mit Glow
    drawCircle(primary.copy(alpha = 0.16f), radius = size.minDimension * 0.24f, center = c)
    val fw = 56f
    val fh = 84f
    val fLeft = c.x - fw / 2f
    val fTop = c.y - fh / 2f
    drawRoundRect(surface, Offset(fLeft, fTop), Size(fw, fh), CornerRadius(12f, 12f))
    drawRoundRect(primary, Offset(fLeft, fTop), Size(fw, fh), CornerRadius(12f, 12f), style = Stroke(3.5f))
    drawLine(primary.copy(alpha = 0.65f), Offset(fLeft + 4f, fTop + fh * 0.36f), Offset(fLeft + fw - 4f, fTop + fh * 0.36f), 2.5f)
    drawLine(onBg.copy(alpha = 0.55f), Offset(fLeft + fw - 10f, fTop + 10f), Offset(fLeft + fw - 10f, fTop + 22f), 3.5f, cap = StrokeCap.Round)
    drawLine(onBg.copy(alpha = 0.55f), Offset(fLeft + fw - 10f, fTop + fh * 0.44f), Offset(fLeft + fw - 10f, fTop + fh * 0.72f), 3.5f, cap = StrokeCap.Round)

    // Vordere Bahn-Hälften + 4 orbitende Elemente mit Schweif
    val satellites = listOf(
        Triple(0, 0f, Color(0xFFE53935)),   // Apfel
        Triple(0, 180f, Color(0xFF43A047)), // Blatt
        Triple(1, 90f, Color(0xFF42A5F5)),  // Milch
        Triple(1, 270f, Color(0xFFFFB300))  // Stern
    )

    angles.forEachIndexed { idx, tilt ->
        rotate(tilt, pivot = c) {
            drawArc(
                color = (if (idx == 0) primary else secondary).copy(alpha = 0.55f),
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(c.x - rx, c.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(2.8f)
            )
            satellites.filter { it.first == idx }.forEach { (_, baseDeg, color) ->
                val theta = Math.toRadians((baseDeg + p * 360f).toDouble())
                // Schweif
                for (t in 1..4) {
                    val tailTheta = theta - t * 0.14
                    val tx = c.x + (rx * cos(tailTheta)).toFloat()
                    val ty = c.y + (ry * sin(tailTheta)).toFloat()
                    drawCircle(color.copy(alpha = (0.35f - t * 0.07f).coerceAtLeast(0.05f)), radius = 6f - t, center = Offset(tx, ty))
                }
                val sx = c.x + (rx * cos(theta)).toFloat()
                val sy = c.y + (ry * sin(theta)).toFloat()
                drawCircle(color.copy(alpha = 0.28f), radius = 12f, center = Offset(sx, sy))
                drawCircle(color, radius = 7f, center = Offset(sx, sy))
                drawCircle(Color.White.copy(alpha = 0.7f), radius = 2.2f, center = Offset(sx - 2f, sy - 2f))
            }
        }
    }
}

// 6) Barcode-Sonar: Realistischer EAN-Barcode mit Sonar-Impuls & konzentrischen Wellenringen
private fun DrawScope.drawBarcodeSonar(p: Float, primary: Color, onBg: Color) {
    val c = Offset(size.width / 2f, size.height / 2f)

    // Konzentrische Sonar-Wellenringe nach außen (klar sichtbar mit hohem Kontrast)
    for (wIdx in 0..2) {
        val wp = (p * 1.4f - wIdx * 0.26f).coerceIn(0f, 1f)
        if (wp > 0f) {
            val r = size.minDimension * (0.14f + 0.36f * wp)
            drawCircle(
                color = primary.copy(alpha = (1f - wp * 0.85f) * 0.82f),
                radius = r,
                center = c,
                style = Stroke(width = 4.8f)
            )
        }
    }

    // Realistische EAN-Balkenbreiten
    val pattern = listOf(2, 1, 2, 3, 1, 2, 1, 4, 1, 2, 2, 1, 3, 1, 2, 1, 2, 3, 1, 2, 1, 2)
    val unitW = 4.2f
    val totalUnits = pattern.sum() + pattern.size
    val totalW = totalUnits * unitW
    val startX = c.x - totalW / 2f
    val barTop = c.y - 46f
    val barH = 74f
    val sweepX = startX + p * totalW

    var cursor = startX
    pattern.forEachIndexed { idx, units ->
        val bw = units * unitW
        val isGuard = idx == 0 || idx == 2 || idx == pattern.lastIndex || idx == pattern.lastIndex - 2 || idx == pattern.size / 2
        val distToSweep = abs((cursor + bw / 2f) - sweepX)
        val highlight = (1f - distToSweep / 48f).coerceIn(0f, 1f)
        drawRect(
            color = if (highlight > 0.25f) primary else onBg.copy(alpha = 0.78f),
            topLeft = Offset(cursor, barTop),
            size = Size(bw, if (isGuard) barH + 10f else barH)
        )
        cursor += bw + unitW
    }

    // Ziffern-Andeutung unter dem Barcode
    for (d in 0..11) {
        val dx = startX + 12f + d * ((totalW - 24f) / 11f)
        drawRoundRect(
            color = onBg.copy(alpha = 0.45f),
            topLeft = Offset(dx - 3f, barTop + barH + 14f),
            size = Size(6f, 8f),
            cornerRadius = CornerRadius(2f, 2f)
        )
    }

    // Leuchtender vertikaler Sonar-Impuls
    drawLine(
        color = primary,
        start = Offset(sweepX, barTop - 16f),
        end = Offset(sweepX, barTop + barH + 26f),
        strokeWidth = 4f,
        cap = StrokeCap.Round
    )
}

// 7) Blatt-Radar: Zweifarbiges stilisiertes Blatt mit Mittelrippe, Seitenadern & pulsierenden Ringen
private fun DrawScope.drawLeafRadar(p: Float, primary: Color) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val leafGreen = Color(0xFF43A047)
    val leafDark = Color(0xFF2E7D32)

    // Pulsierende grüne Radar-Ringe (klarer Kontrast auf hellem Hintergrund)
    for (i in 0..2) {
        val rp = ((p * 1.35f) - i * 0.24f).coerceIn(0f, 1f)
        if (rp > 0f) {
            drawCircle(
                color = leafDark.copy(alpha = (1f - rp * 0.82f) * 0.78f),
                radius = size.minDimension * (0.16f + 0.32f * rp),
                center = c,
                style = Stroke(width = 4.5f)
            )
        }
    }

    val grow = (p / 0.55f).coerceIn(0f, 1f)
    val scale = 0.35f + 0.65f * grow
    val lh = size.minDimension * 0.50f * scale
    val lw = size.minDimension * 0.34f * scale

    // Linke Blatthälfte (heller)
    val leftLeaf = Path().apply {
        moveTo(c.x, c.y - lh * 0.52f)
        cubicTo(c.x - lw * 0.95f, c.y - lh * 0.25f, c.x - lw * 0.85f, c.y + lh * 0.32f, c.x, c.y + lh * 0.44f)
        close()
    }
    // Rechte Blatthälfte (dunkler)
    val rightLeaf = Path().apply {
        moveTo(c.x, c.y - lh * 0.52f)
        cubicTo(c.x + lw * 0.95f, c.y - lh * 0.25f, c.x + lw * 0.85f, c.y + lh * 0.32f, c.x, c.y + lh * 0.44f)
        close()
    }
    drawPath(leftLeaf, color = leafGreen)
    drawPath(rightLeaf, color = leafDark)

    // Stiel + Mittelrippe + Seitenadern
    drawLine(Color(0xFF1B5E20), Offset(c.x, c.y + lh * 0.44f), Offset(c.x - lw * 0.14f, c.y + lh * 0.60f), 4.5f, cap = StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.85f), Offset(c.x, c.y - lh * 0.42f), Offset(c.x, c.y + lh * 0.42f), 3f, cap = StrokeCap.Round)
    listOf(-0.18f, 0.04f, 0.22f).forEach { yF ->
        val vy = c.y + lh * yF
        drawLine(Color.White.copy(alpha = 0.65f), Offset(c.x, vy), Offset(c.x - lw * 0.34f, vy - lh * 0.12f), 2.2f, cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.65f), Offset(c.x, vy), Offset(c.x + lw * 0.34f, vy - lh * 0.12f), 2.2f, cap = StrokeCap.Round)
    }

    // Glanzpunkte
    listOf(Offset(-0.34f, -0.28f), Offset(0.36f, -0.18f), Offset(0.28f, 0.30f)).forEachIndexed { idx, rel ->
        val sp = ((p * 2f - idx * 0.3f).coerceIn(0f, 1f))
        val a = sin(sp * PI).toFloat()
        drawCircle(primary.copy(alpha = a * 0.8f), radius = 4.5f, center = Offset(c.x + size.minDimension * rel.x, c.y + size.minDimension * rel.y))
    }
}

// 8) Glaskarte: Glassmorphism-Karte mit weichem Schatten, hellem Rahmen, Icon-Motiv & diagonalem Shimmer
private fun DrawScope.drawGlassCard(p: Float, primary: Color, secondary: Color, surface: Color) {
    val w = size.width * 0.84f
    val h = size.height * 0.56f
    val left = (size.width - w) / 2f
    val top = (size.height - h) / 2f
    val radius = CornerRadius(24f, 24f)

    // Weicher Schatten
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.14f),
        topLeft = Offset(left + 4f, top + 10f),
        size = Size(w, h),
        cornerRadius = radius
    )

    // Frosted Glass Hintergrund
    val cardPath = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset(left, top), Size(w, h)), radius))
    }
    drawPath(
        path = cardPath,
        brush = Brush.linearGradient(
            colors = listOf(
                surface.copy(alpha = 0.88f),
                primary.copy(alpha = 0.22f),
                secondary.copy(alpha = 0.18f)
            ),
            start = Offset(left, top),
            end = Offset(left + w, top + h)
        )
    )

    // FoodRadar Blatt-/Kühlschrank-Emblem innen
    val iconC = Offset(left + 40f, top + h / 2f)
    drawCircle(primary.copy(alpha = 0.22f), radius = 24f, center = iconC)
    drawCircle(primary, radius = 17f, center = iconC)
    val emblemLeaf = Path().apply {
        moveTo(iconC.x, iconC.y - 10f)
        cubicTo(iconC.x + 10f, iconC.y - 4f, iconC.x + 9f, iconC.y + 7f, iconC.x, iconC.y + 10f)
        cubicTo(iconC.x - 9f, iconC.y + 7f, iconC.x - 10f, iconC.y - 4f, iconC.x, iconC.y - 10f)
        close()
    }
    drawPath(emblemLeaf, color = Color.White)
    drawLine(primary, Offset(iconC.x, iconC.y - 5f), Offset(iconC.x, iconC.y + 7f), 2f, cap = StrokeCap.Round)

    // Mini-Kühlschrank-Symbol + Status-Pill rechts daneben
    val miniLeft = left + 76f
    val miniTop = top + h * 0.28f
    drawRoundRect(primary.copy(alpha = 0.85f), Offset(miniLeft, miniTop), Size(24f, 36f), CornerRadius(5f, 5f), style = Stroke(2.5f))
    drawLine(primary.copy(alpha = 0.7f), Offset(miniLeft + 2f, miniTop + 13f), Offset(miniLeft + 22f, miniTop + 13f), 2f)
    drawRoundRect(primary.copy(alpha = 0.78f), Offset(miniLeft + 34f, miniTop + 4f), Size(w * 0.32f, 10f), CornerRadius(5f, 5f))
    drawRoundRect(secondary.copy(alpha = 0.52f), Offset(miniLeft + 34f, miniTop + 20f), Size(w * 0.22f, 8f), CornerRadius(4f, 4f))

    // Diagonaler Shimmer-Lichtreflex geclippt auf die Karte
    clipPath(cardPath) {
        val shimmerX = left - w * 0.5f + p * (w * 2.1f)
        val shimmerPath = Path().apply {
            moveTo(shimmerX, top - 10f)
            lineTo(shimmerX + 46f, top - 10f)
            lineTo(shimmerX + 10f, top + h + 10f)
            lineTo(shimmerX - 36f, top + h + 10f)
            close()
        }
        drawPath(
            path = shimmerPath,
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                startX = shimmerX - 36f,
                endX = shimmerX + 46f
            )
        )
    }

    // Feiner heller Glasrahmen
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color.White.copy(alpha = 0.85f), primary.copy(alpha = 0.5f)),
            start = Offset(left, top),
            end = Offset(left + w, top + h)
        ),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = radius,
        style = Stroke(width = 3f)
    )
}

// 9) Apfel-Uhr: Apfel-Silhouette mit Stiel & Blatt + Zifferblatt (12 Ticks) + Zeiger auf 12:00 / Häkchen
private fun DrawScope.drawAppleClock(p: Float, primary: Color, surface: Color, onBg: Color) {
    val c = Offset(size.width / 2f, size.height * 0.56f)
    val r = size.minDimension * 0.36f

    // Stilisierte Apfel-Silhouette
    val applePath = Path().apply {
        moveTo(c.x, c.y - r * 0.82f)
        cubicTo(c.x + r * 0.55f, c.y - r * 1.15f, c.x + r * 1.25f, c.y - r * 0.45f, c.x + r * 0.96f, c.y + r * 0.35f)
        cubicTo(c.x + r * 0.78f, c.y + r * 0.98f, c.x + r * 0.25f, c.y + r * 1.05f, c.x, c.y + r * 0.86f)
        cubicTo(c.x - r * 0.25f, c.y + r * 1.05f, c.x - r * 0.78f, c.y + r * 0.98f, c.x - r * 0.96f, c.y + r * 0.35f)
        cubicTo(c.x - r * 1.25f, c.y - r * 0.45f, c.x - r * 0.55f, c.y - r * 1.15f, c.x, c.y - r * 0.82f)
        close()
    }
    drawPath(applePath, color = Color(0xFF43A047).copy(alpha = 0.18f))
    drawPath(applePath, color = Color(0xFF2E7D32), style = Stroke(width = 4f, join = StrokeJoin.Round))

    // Stiel + Blatt oben
    drawLine(Color(0xFF6D4C41), Offset(c.x, c.y - r * 0.82f), Offset(c.x + 4f, c.y - r * 1.18f), 4.5f, cap = StrokeCap.Round)
    val tinyLeaf = Path().apply {
        moveTo(c.x + 5f, c.y - r * 1.06f)
        cubicTo(c.x + r * 0.36f, c.y - r * 1.28f, c.x + r * 0.46f, c.y - r * 0.92f, c.x + 5f, c.y - r * 0.90f)
        close()
    }
    drawPath(tinyLeaf, color = Color(0xFF43A047))

    // Zifferblatt innen
    val dialR = r * 0.66f
    drawCircle(surface, radius = dialR, center = c)
    drawCircle(primary.copy(alpha = 0.45f), radius = dialR, center = c, style = Stroke(2.5f))

    // 12 Stunden-Striche auf dem Zifferblatt
    for (h in 0 until 12) {
        val rad = Math.toRadians(h * 30.0 - 90.0)
        val isQuarter = h % 3 == 0
        val inner = dialR - (if (isQuarter) 11f else 7f)
        val outer = dialR - 2.5f
        drawLine(
            color = onBg.copy(alpha = if (isQuarter) 0.85f else 0.52f),
            start = Offset(c.x + (inner * cos(rad)).toFloat(), c.y + (inner * sin(rad)).toFloat()),
            end = Offset(c.x + (outer * cos(rad)).toFloat(), c.y + (outer * sin(rad)).toFloat()),
            strokeWidth = if (isQuarter) 3.2f else 2f,
            cap = StrokeCap.Round
        )
    }

    // Minuten- und kürzerer Stundenzeiger drehen geschmeidig auf 12:00
    val spin = (p / 0.72f).coerceIn(0f, 1f)
    val minAngle = Math.toRadians((-90f - (1f - spin) * 300f).toDouble())
    val hrAngle = Math.toRadians((-90f - (1f - spin) * 110f).toDouble())
    drawLine(primary, c, Offset(c.x + (dialR * 0.64f * cos(minAngle)).toFloat(), c.y + (dialR * 0.64f * sin(minAngle)).toFloat()), 3.5f, cap = StrokeCap.Round)
    drawLine(onBg, c, Offset(c.x + (dialR * 0.42f * cos(hrAngle)).toFloat(), c.y + (dialR * 0.42f * sin(hrAngle)).toFloat()), 5f, cap = StrokeCap.Round)
    drawCircle(primary, radius = 4.5f, center = c)

    if (p > 0.72f) {
        val checkAlpha = ((p - 0.72f) / 0.2f).coerceIn(0f, 1f)
        val badgeC = Offset(c.x + r * 0.62f, c.y + r * 0.56f)
        drawCircle(Color(0xFF2E7D32).copy(alpha = checkAlpha), radius = 15f, center = badgeC)
        val check = Path().apply {
            moveTo(badgeC.x - 6f, badgeC.y)
            lineTo(badgeC.x - 1.5f, badgeC.y + 4.5f)
            lineTo(badgeC.x + 6.5f, badgeC.y - 4.5f)
        }
        drawPath(check, color = Color.White.copy(alpha = checkAlpha), style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// 10) Datenströme: 26 abgestufte Lichtspuren/Kapseln, die in ein FoodRadar-Zentrum konvergieren
private fun DrawScope.drawDataStreams(p: Float, primary: Color, secondary: Color, tertiary: Color) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val palette = listOf(primary, secondary, tertiary, Color(0xFF43A047))
    val streamCount = 26

    for (i in 0 until streamCount) {
        val col = palette[i % palette.size]
        val angleDeg = (i * 360f / streamCount) + (i % 3) * 5f
        val rad = Math.toRadians(angleDeg.toDouble())
        val phase = ((p * 1.45f) + (i % 5) * 0.14f) % 1f
        val outerR = size.minDimension * 0.49f
        val headR = outerR * (1f - phase * 0.76f)
        val tailLen = 24f + (i % 4) * 10f
        val tailR = (headR + tailLen).coerceAtMost(outerR)
        val alpha = sin(phase * PI).toFloat().coerceIn(0.32f, 0.98f)

        val start = Offset(c.x + (tailR * cos(rad)).toFloat(), c.y + (tailR * sin(rad)).toFloat())
        val end = Offset(c.x + (headR * cos(rad)).toFloat(), c.y + (headR * sin(rad)).toFloat())

        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(col.copy(alpha = 0.18f), col.copy(alpha = alpha)),
                start = start,
                end = end
            ),
            start = start,
            end = end,
            strokeWidth = if (i % 3 == 0) 8.5f else 6f,
            cap = StrokeCap.Round
        )
    }

    // Konvergierendes Zentrum-Emblem
    val coreScale = (0.5f + 0.5f * (p / 0.7f).coerceIn(0f, 1f))
    drawCircle(primary.copy(alpha = 0.22f * coreScale), radius = 34f * coreScale, center = c)
    drawCircle(primary, radius = 22f * coreScale, center = c)
    drawCircle(Color.White.copy(alpha = 0.92f), radius = 9f * coreScale, center = c)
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
