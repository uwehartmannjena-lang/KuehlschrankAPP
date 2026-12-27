package com.example.myapplication.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myapplication.R
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.ExpiryCalendar

/**
 * Berechnet die verbleibenden Tage bis zum Ablaufdatum (Kalendertage, minSdk 26).
 */
fun calculateDaysRemaining(expiryDateMs: Long): Int =
    ExpiryCalendar.daysRemaining(expiryDateMs)

// FIX: Dunkle Ampel auf hellen Karten, helle Ampel im Nachtmodus.
@Composable
internal fun contrastExpiryColor(days: Int?, threshold: Int): Color {
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    return when {
        days == null -> if (light) Color(0xFF334155) else Color(0xFFE2E8F0)
        days < 0 -> if (light) Color(0xFF930019) else Color(0xFFFFA4AE)
        days <= threshold -> if (light) Color(0xFF714000) else Color(0xFFFFDA70)
        else -> if (light) Color(0xFF005331) else Color(0xFF82F6BD)
    }
}

@Composable
fun ExpiryLabel(expiryDateMs: Long, householdSize: Int = 1) {
    // Tage berechnen
    val daysRemaining = calculateDaysRemaining(expiryDateMs)
    
    // Dynamische Warnschwelle: Singles haben mehr Zeit, Familien muessen schneller verbrauchen
    val warningThreshold = if (householdSize >= 4) 2 else if (householdSize >= 2) 3 else 5

    // 1. Text und Farbe je nach Dringlichkeit bestimmen
    val absoluteDays = Math.abs(daysRemaining)
    val labelText = when {
        daysRemaining < 0 -> stringResource(R.string.mhd_expired_ago, absoluteDays)
        daysRemaining == 0 -> stringResource(R.string.mhd_expired_today)
        daysRemaining == 1 -> stringResource(R.string.mhd_tomorrow)
        else -> stringResource(R.string.mhd_days_left, daysRemaining)
    }

    val labelColor = if (com.example.myapplication.data.LocalUiAppearanceConfig.current.highContrastMode)
        contrastExpiryColor(daysRemaining, warningThreshold) else when {
        daysRemaining < 0 -> Color(0xFFD32F2F) // Dunkelrot
        daysRemaining <= warningThreshold -> Color(0xFFF57C00) // Orange
        else -> Color(0xFF388E3C) // Grün
    }

    // 2. Die Textzeile in der Produktkarte anzeigen
    Text(
        text = labelText,
        color = labelColor,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = Modifier.padding(vertical = 2.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemQuickMenuBottomSheet(
    item: FridgeItem,
    onDismiss: () -> Unit,
    onConsume: () -> Unit,
    onExtendExpiry: () -> Unit,
    onAddToShoppingList: () -> Unit,
    onFreeze: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    try { onConsume() } catch (_: Exception) {}
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Check, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.quick_menu_consume))
            }
            OutlinedButton(
                onClick = {
                    try { onExtendExpiry() } catch (_: Exception) {}
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Update, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.quick_menu_extend))
            }
            OutlinedButton(
                onClick = {
                    try { onAddToShoppingList() } catch (_: Exception) {}
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.ShoppingCart, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.quick_menu_shop))
            }
            OutlinedButton(
                onClick = {
                    try { onFreeze() } catch (_: Exception) {}
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.AcUnit, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.quick_menu_freeze))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
