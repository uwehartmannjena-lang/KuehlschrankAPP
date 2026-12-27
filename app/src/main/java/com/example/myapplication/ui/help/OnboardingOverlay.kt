package com.example.myapplication.ui.help

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myapplication.R

enum class OnboardingCardPlacement { CENTER, ABOVE_TARGET, BELOW_TARGET }

fun onboardingCardPlacement(target: Rect?, viewportHeight: Float): OnboardingCardPlacement {
    if (target == null || target.isEmpty || viewportHeight <= 0 ||
        target.bottom <= 0 || target.top >= viewportHeight) return OnboardingCardPlacement.CENTER
    return if (target.center.y < viewportHeight / 2f) OnboardingCardPlacement.BELOW_TARGET
        else OnboardingCardPlacement.ABOVE_TARGET
}

@Composable
fun OnboardingOverlay(targetBounds: Map<String, Rect>, onFinish: () -> Unit, onSkip: () -> Unit) {
    val steps = AppHelpManager.onboardingSteps
    var currentStepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = steps.getOrNull(currentStepIndex) ?: return
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var zoomedImageRes by remember { mutableStateOf<Int?>(null) }
    val bodyScrollState = rememberScrollState()
    LaunchedEffect(currentStepIndex) { bodyScrollState.scrollTo(0) }
    val target = step.targetKey?.let { targetBounds[it] }?.translate(-overlayOrigin)
    val title = step.titleRes?.let { stringResource(it) } ?: step.title
    val description = step.descriptionRes?.let { stringResource(it) } ?: step.description

    BoxWithConstraints(
        Modifier.fillMaxSize().testTag("onboarding_overlay")
            .onGloballyPositioned { overlayOrigin = it.positionInRoot() }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
    ) {
        val cardMaxHeight = maxHeight * 0.86f
        val viewportHeight = with(LocalDensity.current) { maxHeight.toPx() }
        val alignment = when (onboardingCardPlacement(target, viewportHeight)) {
            OnboardingCardPlacement.CENTER -> Alignment.Center
            OnboardingCardPlacement.BELOW_TARGET -> Alignment.BottomCenter
            OnboardingCardPlacement.ABOVE_TARGET -> Alignment.TopCenter
        }
        Canvas(Modifier.fillMaxSize().testTag("onboarding_spotlight")) {
            drawRect(Color.Black.copy(alpha = 0.78f))
            if (target != null && !target.isEmpty) {
                val padding = 12.dp.toPx()
                val left = (target.left - padding).coerceAtLeast(0f)
                val top = (target.top - padding).coerceAtLeast(0f)
                val right = (target.right + padding).coerceAtMost(size.width)
                val bottom = (target.bottom + padding).coerceAtMost(size.height)
                if (right > left && bottom > top) drawRoundRect(
                    Color.Transparent, Offset(left, top), Size(right - left, bottom - top),
                    CornerRadius(16.dp.toPx()), blendMode = BlendMode.Clear
                )
            }
        }
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = alignment) {
            ElevatedCard(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = cardMaxHeight)
                    .testTag("onboarding_card"),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.elevatedCardElevation(12.dp)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        if (step.anchorIconRes != null) {
                            Image(painterResource(step.anchorIconRes), null, Modifier.size(44.dp))
                        } else {
                            Icon(step.icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        TextButton(onClick = onSkip) {
                            Icon(Icons.Default.Close, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.onboarding_btn_skip))
                        }
                    }
                    Column(Modifier.weight(1f, fill = false).verticalScroll(bodyScrollState),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(description, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        step.guideImageRes?.let { resource ->
                            Image(painterResource(resource), title,
                                Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp))
                                    .clickable { zoomedImageRes = resource }, contentScale = ContentScale.Fit)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        steps.indices.forEach { index ->
                            Box(Modifier.height(8.dp).width(if (index == currentStepIndex) 24.dp else 8.dp)
                                .clip(CircleShape).background(if (index == currentStepIndex)
                                    MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (currentStepIndex > 0) {
                            OutlinedButton(onClick = { currentStepIndex-- }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.onboarding_btn_back))
                            }
                        } else Spacer(Modifier.weight(1f))
                        val isLast = currentStepIndex == steps.lastIndex
                        Button(onClick = { if (isLast) onFinish() else currentStepIndex++ },
                            modifier = Modifier.weight(1f)) {
                            Text(stringResource(if (isLast) R.string.onboarding_btn_finish else R.string.onboarding_btn_next))
                            Spacer(Modifier.width(4.dp))
                            Icon(if (isLast) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                                null, Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
    zoomedImageRes?.let { GuideImageZoomDialog(it, onDismiss = { zoomedImageRes = null }) }
}
