// FIX: Artikelnamen auf der Vorratsseite vollständig ohne "..." lesbar gemacht und Kachel-Layout (Status-Balken, Bild-Container, Nutri-Score-Overlay & Fußzeile) modernisiert.
package com.example.myapplication.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.R
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.ui.ItemQuickMenuBottomSheet

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FridgeItemRow(
    item: FridgeItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onConsume: () -> Unit = {},
    onExtendExpiry: () -> Unit = {},
    onAddToShoppingList: () -> Unit = {},
    onFreeze: (Int) -> Unit = {}
) {
    var showQuickMenu by remember { mutableStateOf(false) }
    var showDrawerDialog by remember { mutableStateOf(false) }

    if (showDrawerDialog) {
        AlertDialog(
            onDismissRequest = { showDrawerDialog = false },
            title = { Text(stringResource(R.string.freeze_drawer_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..4).forEach { drawerNum ->
                        OutlinedButton(
                            onClick = {
                                showDrawerDialog = false
                                onFreeze(drawerNum)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.freeze_drawer_num, drawerNum))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDrawerDialog = false }) { Text(stringResource(R.string.abbrechen)) }
            }
        )
    }

    if (showQuickMenu) {
        ItemQuickMenuBottomSheet(
            item = item,
            onDismiss = { showQuickMenu = false },
            onConsume = onConsume,
            onExtendExpiry = onExtendExpiry,
            onAddToShoppingList = onAddToShoppingList,
            onFreeze = { showDrawerDialog = true }
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { onClick() },
                onLongClick = { showQuickMenu = true }
            )
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            com.example.myapplication.FreestandingProduct3DImage(
                imageUrl = item.imageUrl,
                productName = item.name,
                category = item.category,
                modifier = Modifier.fillMaxSize()
            )
            if (item.nutriScore.isNotBlank()) {
                NutriScoreBadge(
                    score = item.nutriScore,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(1.dp)
                        .graphicsLayer(scaleX = 0.6f, scaleY = 0.6f)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = Int.MAX_VALUE,
                softWrap = true,
                overflow = TextOverflow.Visible,
                style = MaterialTheme.typography.titleMedium
            )
            item.brand?.let {
                if (it.isNotBlank()) {
                    Text(
                        text = it,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val daysRem = item.expiryDate?.let { com.example.myapplication.ui.calculateDaysRemaining(it) } ?: 0
            val expiryDesc = when {
                item.expiryDate == null -> ""
                daysRem < 0 -> " • abgelaufen"
                daysRem == 0 -> " • heute ablaufend"
                daysRem == 1 -> " • noch 1 Tag"
                else -> " • noch $daysRem Tage"
            }
            Text(
                text = "${com.example.myapplication.data.CurrencyFormatter.formatQuantity(item.quantity)} ${com.example.myapplication.ui.getLocalizedUnit(item.unit)} • ${com.example.myapplication.ui.getLocalizedLocation(item.storageLocation)}$expiryDesc",
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Sanfte AnimatedVisibility-Animationen beim Abbuchen, Verschieben und Löschen
@Composable
fun AnimatedFridgeItemRow(
    item: FridgeItem,
    modifier: Modifier = Modifier,
    isVisible: Boolean = true,
    onClick: () -> Unit = {}
) {
    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(250)) + expandVertically(animationSpec = tween(250)),
        exit = fadeOut(animationSpec = tween(200)) + shrinkVertically(animationSpec = tween(200))
    ) {
        FridgeItemRow(
            item = item,
            modifier = modifier,
            onClick = onClick
        )
    }
}

@Composable
fun QuickAddItemRow(
    modifier: Modifier = Modifier,
    storageLocations: List<String> = FridgeViewModel.STORAGE_LOCATIONS,
    onAddItem: (name: String, quantity: Double, unit: String, location: String) -> Unit = { _, _, _, _ -> }
) {
    var name by remember { mutableStateOf("") }
    var quantityText by remember { mutableStateOf("1") }
    var selectedLocation by remember { mutableStateOf(storageLocations.firstOrNull() ?: "Kühlschrank") }
    var expandedLocation by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Artikelname") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = quantityText,
            onValueChange = { quantityText = it },
            label = { Text("Anzahl") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(70.dp)
        )
        Box {
            FilterChip(
                selected = true,
                onClick = { expandedLocation = true },
                label = { Text(selectedLocation, fontSize = 12.sp) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) }
            )
            DropdownMenu(
                expanded = expandedLocation,
                onDismissRequest = { expandedLocation = false }
            ) {
                storageLocations.forEach { location ->
                    DropdownMenuItem(
                        text = { Text(location) },
                        onClick = {
                            selectedLocation = location
                            expandedLocation = false
                        }
                    )
                }
            }
        }
        IconButton(
            onClick = {
                if (name.isNotBlank()) {
                    // FIX: Komma durch Punkt für deutsche Mengenangaben ersetzen
                    val q = quantityText.replace(',', '.').toDoubleOrNull() ?: 1.0
                    onAddItem(name.trim(), q, "Stk.", selectedLocation)
                    name = ""
                    quantityText = "1"
                }
            }
        ) {
            Icon(Icons.Default.AddCircle, contentDescription = "Schnell hinzufügen", tint = MaterialTheme.colorScheme.primary)
        }
    }
}
