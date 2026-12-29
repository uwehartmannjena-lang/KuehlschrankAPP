// FIX: Altes Branding („Kühlschrank Profi“) durch „FoodRadar“ ersetzt und Angebots-Radar-Start bis nach Abschluss des Onboardings verzögert.
// FIX: App für Google Play Release vorbereitet und In-App-Billing (Abo-Modell/Paywall) integriert.
// FIX: Header-Umbruch verhindert, Paywall-Fallback ergänzt und Beta-Tester-Feedback integriert
package com.example.myapplication.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.myapplication.R
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.billing.BillingManager
import com.example.myapplication.billing.SubscriptionStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PaywallScreen(
    billingManager: BillingManager,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val subDetails by billingManager.subscriptionDetails.collectAsState()
    val subStatus by billingManager.subscriptionStatus.collectAsState()
    val remainingDays = remember { billingManager.getRemainingTrialDays() }
    var isProcessingClick by remember { mutableStateOf(false) }

    val formattedPrice = remember(subDetails) {
        val offer = subDetails?.subscriptionOfferDetails?.firstOrNull()?.pricingPhases?.pricingPhaseList?.firstOrNull()
        offer?.formattedPrice ?: "2,99 € / Monat"
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Header Icon
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WorkspacePremium,
                        contentDescription = "Premium Icon",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))

                // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
                Text(
                    text = stringResource(R.string.paywall_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (subStatus == SubscriptionStatus.EXPIRED) {
                        stringResource(R.string.paywall_expired_desc)
                    } else {
                        stringResource(R.string.paywall_trial_remaining_desc, remainingDays)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(24.dp))

                // Feature List
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PaywallFeatureRow(
                            icon = Icons.Outlined.DocumentScanner,
                            title = "Unbegrenzter Kassenbon-Scan",
                            description = "Echtzeit-KI-Erkennung für alle Quittungen"
                        )
                        PaywallFeatureRow(
                            icon = Icons.Outlined.NotificationsActive,
                            title = "Automatisches FridgeSave-Tracking",
                            description = "Rechtzeitige Benachrichtigungen vor Ablauf"
                        )
                        PaywallFeatureRow(
                            icon = Icons.Outlined.LocalOffer,
                            title = "Regionaler Angebots-Alarm",
                            description = "Automatische Schnäppchen lokaler Supermärkte"
                        )
                        PaywallFeatureRow(
                            icon = Icons.Outlined.Block,
                            title = "100% Werbefrei",
                            description = "Ungestörte Nutzung ohne Unterbrechungen"
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Price Tag
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    )
                ) {
                    Text(
                        text = "Abo: $formattedPrice (jederzeit kündbar)",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Buttons
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (isProcessingClick) return@Button
                        isProcessingClick = true
                        scope.launch {
                            try {
                                val activity = context as? Activity
                                if (subDetails == null) {
                                    billingManager.startConnection()
                                    Toast.makeText(
                                        context,
                                        "Google Play Abo-Angebot wird geladen (oder befindet sich noch in der Tester-Freigabe). Bitte kurz warten.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else if (activity != null) {
                                    billingManager.launchBillingFlow(activity)
                                } else {
                                    Toast.makeText(context, "Abrechnungsservice wird vorbereitet...", Toast.LENGTH_SHORT).show()
                                }
                            } catch (_: Exception) {
                                Toast.makeText(context, "Google Play Abrechnung aktuell nicht erreichbar.", Toast.LENGTH_SHORT).show()
                            } finally {
                                delay(900)
                                isProcessingClick = false
                            }
                        }
                    },
                    enabled = !isProcessingClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isProcessingClick) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Verbinde mit Google Play...",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    } else {
                        Text(
                            text = "Jetzt abonnieren",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (!isProcessingClick) {
                            billingManager.queryPurchases()
                            Toast.makeText(context, "Käufe werden geprüft & wiederhergestellt...", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !isProcessingClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Käufe wiederherstellen (Restore)")
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Später", color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

@Composable
fun PaywallDialog(
    billingManager: BillingManager,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp
        ) {
            PaywallScreen(
                billingManager = billingManager,
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
fun PaywallDialog(
    viewModel: FridgeViewModel,
    onDismiss: () -> Unit
) {
    PaywallDialog(
        billingManager = viewModel.billingManager,
        onDismiss = onDismiss
    )
}

@Composable
private fun PaywallFeatureRow(
    icon: ImageVector,
    title: String,
    description: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
