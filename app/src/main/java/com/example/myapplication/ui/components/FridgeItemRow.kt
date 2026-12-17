// FIX: Smart Restock, Preisanstiegs-Badge, Shimmer-Loading und ExpiryWorker-Rezept-Action hinzugefügt
package com.example.myapplication.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.data.FridgeItem

@Composable
fun FridgeItemRow(
    item: FridgeItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.example.myapplication.FreestandingProduct3DImage(
            imageUrl = item.imageUrl,
            productName = item.name,
            category = item.category,
            modifier = Modifier.size(54.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                style = MaterialTheme.typography.titleMedium
            )
            item.brand?.let {
                Text(
                    text = it,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${item.quantity} ${item.unit} • ${item.storageLocation}",
                fontSize = 12.sp,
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
