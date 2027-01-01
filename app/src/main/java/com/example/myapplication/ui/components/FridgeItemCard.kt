// FIX: Nährwerte in FridgeItemCard mit deutschem Zahlenformat (Komma, z.B. "20,0 g") ergänzt; Titelspalte verbreitert mit LineBreak.Heading + Hyphens.Auto.
// FIX: Produkt-Titelspalte verbreitert, sauberen Wortumbruch (LineBreak.Heading + Hyphens.Auto) aktiviert und Einheit über getLocalizedUnit normalisiert.
// FIX: Konfigurierbare Vorrats-Kacheln (Glasmorphismus, rundes Ablauf-Tachometer, Ticket, 2-Spalten-Raster, Gruppierung, Stapel & Schnell-Aktionen) im Design-Studio umgesetzt.
package com.example.myapplication.ui.components

import com.example.myapplication.data.CurrencyFormatter
import com.example.myapplication.data.ExpiryCalendar

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.FoodCategory
import com.example.myapplication.data.CategoryDetector
import com.example.myapplication.data.InventoryCardStyle
import com.example.myapplication.data.ExpiryIndicatorStyle
import com.example.myapplication.ui.ExpiryLabel
import java.util.*
import java.util.concurrent.TimeUnit
import androidx.compose.ui.res.stringResource
import com.example.myapplication.R

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FridgeItemCard(
    item: FridgeItem, 
    isSelected: Boolean, 
    isCompact: Boolean, 
    cornerRadius: Int, 
    favoriteIconName: String = "Star", 
    onDelete: () -> Unit, 
    onEdit: () -> Unit, 
    onConsume: () -> Unit, 
    onWaste: () -> Unit, 
    onToggleFav: () -> Unit, 
    onLongClick: () -> Unit, 
    onFreeze: (Int) -> Unit = {}, 
    onDefrost: () -> Unit = {}, 
    onDonate: () -> Unit = {}, 
    householdSize: Int = 1, 
    onInfo: () -> Unit = {}, 
    onImageClick: () -> Unit = {}, 
    onPrintQr: () -> Unit = {}, 
    onOpen: () -> Unit = {},
    hasRecall: Boolean = item.hasRecall,
    onRecallClick: () -> Unit = {},
    isFetchingImages: Boolean = false,
    showNutritionalDetails: Boolean = false,
    onExtendExpiry: () -> Unit = {},
    onAddToShoppingList: () -> Unit = {}
) {
    val zone = java.time.ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val days = item.expiryDate?.let { ExpiryCalendar.daysRemaining(it, now, zone) }
    val totalDays = item.expiryDate?.let { expiry ->
        if (item.purchaseDate > 0L) {
            ExpiryCalendar.daysRemaining(expiry, item.purchaseDate, zone).coerceAtLeast(1).toFloat()
        } else {
            14f
        }
    } ?: 1f
    val currentDays = days?.coerceAtLeast(0)?.toFloat() ?: 1f

    val progress = (currentDays / totalDays).coerceIn(0f, 1f)
    
    val seasonalTip = getSeasonalTip(item.name)
    val isLowConfidence = item.confidence < 0.85f
    val config = com.example.myapplication.data.LocalUiAppearanceConfig.current

    val statusColor = if (config.highContrastMode)
        com.example.myapplication.ui.contrastExpiryColor(days, 3) else when {
        days == null -> Color(0xFF9E9E9E)
        days < 0 -> Color(0xFFE53935) // Rot
        days <= 3 -> Color(0xFFFFB300) // Gelb / Bernstein
        else -> Color(0xFF4CAF50) // Grün
    }

    var showDrawerDialog by remember { mutableStateOf(false) }
    var showQuickMenu by remember { mutableStateOf(false) }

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
        com.example.myapplication.ui.ItemQuickMenuBottomSheet(
            item = item,
            onDismiss = { showQuickMenu = false },
            onConsume = onConsume,
            onExtendExpiry = onExtendExpiry,
            onAddToShoppingList = onAddToShoppingList,
            onFreeze = { showDrawerDialog = true }
        )
    }

    val cardBg = if (config.highContrastMode) {
        if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    } else when (config.inventoryCardStyle) {
        InventoryCardStyle.GLASSMORPHISM -> MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
        InventoryCardStyle.TICKET -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
        else -> when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            days != null && days < 0 -> Color(0xFFFFEBEE).copy(alpha = 0.6f)
            days != null && days <= 3 -> Color(0xFFFFFDE7).copy(alpha = 0.6f)
            isLowConfidence -> Color(0xFFFFF8E1)
            else -> MaterialTheme.colorScheme.surface
        }
    }

    val cardBorder = if (config.highContrastMode)
        BorderStroke(if (isSelected) 3.dp else 2.dp, MaterialTheme.colorScheme.outline) else when (config.inventoryCardStyle) {
        InventoryCardStyle.GLASSMORPHISM -> BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))
        InventoryCardStyle.TICKET -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        else -> if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    }

    val favIcon = when(favoriteIconName) {
        "Heart" -> Icons.Default.FavoriteBorder
        "Favorite" -> Icons.Default.Favorite
        "Bookmark" -> Icons.Default.Bookmark
        "PushPin" -> Icons.Default.PushPin
        "WorkspacePremium" -> Icons.Default.WorkspacePremium
        "LocalFireDepartment" -> Icons.Default.LocalFireDepartment
        "Lightbulb" -> Icons.Default.Lightbulb
        "CheckCircle" -> Icons.Default.CheckCircle
        "ShoppingBag" -> Icons.Default.ShoppingBag
        "LocalMall" -> Icons.Default.LocalMall
        "Loyalty" -> Icons.Default.Loyalty
        "Diamond" -> Icons.Default.Diamond
        "Celebration" -> Icons.Default.Celebration
        "Eco" -> Icons.Default.Eco
        else -> Icons.Default.Star
    }
    val favIconBorder = when(favoriteIconName) {
        "Heart" -> Icons.Default.FavoriteBorder
        "Favorite" -> Icons.Default.FavoriteBorder
        "Bookmark" -> Icons.Default.BookmarkBorder
        "PushPin" -> Icons.Default.PushPin
        "WorkspacePremium" -> Icons.Default.WorkspacePremium
        "LocalFireDepartment" -> Icons.Default.LocalFireDepartment
        "Lightbulb" -> Icons.Default.Lightbulb
        "CheckCircle" -> Icons.Default.CheckCircle
        "ShoppingBag" -> Icons.Default.ShoppingBag
        "LocalMall" -> Icons.Default.LocalMall
        "Loyalty" -> Icons.Default.Loyalty
        "Diamond" -> Icons.Default.Diamond
        "Celebration" -> Icons.Default.Celebration
        "Eco" -> Icons.Default.Eco
        else -> Icons.Default.StarBorder
    }

    val shape = RoundedCornerShape(config.cardCornerRadiusDp.coerceAtLeast(8).dp)

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                when {
                    cardBorder != null -> Modifier.border(cardBorder, shape)
                    else -> Modifier
                }
            )
            .combinedClickable(
                onClick = { onEdit() },
                onLongClick = {
                    showQuickMenu = true
                    try { onLongClick() } catch (_: Exception) {}
                }
            ),
        colors = CardDefaults.elevatedCardColors(containerColor = cardBg),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (config.inventoryCardStyle == InventoryCardStyle.GLASSMORPHISM) 8.dp else 4.dp),
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left vertical status line if LEFT_STRIPE or CLASSIC
            if (config.expiryIndicatorStyle == ExpiryIndicatorStyle.LEFT_STRIPE || config.inventoryCardStyle == InventoryCardStyle.CLASSIC) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(4.dp)
                        .background(statusColor)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = if (isCompact) 8.dp else 10.dp, vertical = if (isCompact) 8.dp else 11.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    if (config.productImageMode != com.example.myapplication.data.ProductImageMode.HIDDEN) {
                        val imgSize = if (config.productImageMode == com.example.myapplication.data.ProductImageMode.SMALL_THUMB || isCompact) 42.dp else 52.dp
                        Box(
                            modifier = Modifier
                                .size(imgSize)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (config.expiryIndicatorStyle == ExpiryIndicatorStyle.RADIAL_RING && item.expiryDate != null) {
                                CircularProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxSize().padding(2.dp),
                                    color = statusColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    strokeWidth = 3.dp
                                )
                            }
                            com.example.myapplication.FreestandingProduct3DImage(
                                imageUrl = if (!isCompact) item.imageUrl else null,
                                productName = item.name,
                                category = item.category,
                                isBackgroundFetching = isFetchingImages,
                                modifier = Modifier.fillMaxSize().padding(if (config.expiryIndicatorStyle == ExpiryIndicatorStyle.RADIAL_RING) 4.dp else 0.dp),
                                onClick = if (item.imageUrl != null) onImageClick else null
                            )
                            if (item.nutriScore.isNotBlank()) {
                                NutriScoreBadge(
                                    score = item.nutriScore,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(2.dp)
                                        .graphicsLayer(scaleX = 0.65f, scaleY = 0.65f)
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (hasRecall || item.hasRecall) {
                                IconButton(
                                    onClick = onRecallClick,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Produktrückruf",
                                        tint = Color.Red,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(2.dp))
                            }
                            Text(
                                text = item.name,
                                style = LocalTextStyle.current.copy(
                                    lineBreak = LineBreak.Heading,
                                    hyphens = Hyphens.Auto,
                                    lineHeight = if (isCompact) 18.sp else 20.sp
                                ),
                                fontWeight = if (config.highContrastText) FontWeight.ExtraBold else FontWeight.Bold,
                                fontSize = if (isCompact) 14.sp else 16.sp,
                                maxLines = Int.MAX_VALUE,
                                softWrap = true,
                                overflow = TextOverflow.Visible,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onToggleFav,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (item.isFavorite) favIcon else favIconBorder,
                                    contentDescription = null,
                                    tint = if (item.isFavorite) Color(0xFFFFB300) else Color.Gray,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        // Lagerort und Status als Pill-Chips
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            ) {
                                val daysRem = days
                                val expirySub = when {
                                    daysRem == null -> ""
                                    daysRem < 0 -> " • abgelaufen"
                                    daysRem == 0 -> " • heute"
                                    daysRem == 1 -> " • noch 1 Tag"
                                    else -> " • noch $daysRem Tage"
                                }
                                Text(
                                    text = "${com.example.myapplication.ui.getLocalizedLocation(item.storageLocation)}$expirySub",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            if (item.isOpened || item.openedDate != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Text(stringResource(R.string.status_opened), fontSize = 10.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.onTertiaryContainer)
                                }
                            }
                            if (isLowConfidence) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFFFECB3)
                                ) {
                                    Text(stringResource(R.string.status_check), fontSize = 10.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), color = Color(0xFF795548))
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Ticket style divider if TICKET
                if (config.inventoryCardStyle == InventoryCardStyle.TICKET) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }

                // Mengen-Badge und Preis in eigener Fußzeile
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                        ) {
                            Text(
                                text = "${com.example.myapplication.data.CurrencyFormatter.formatQuantity(item.quantity)} ${com.example.myapplication.ui.getLocalizedUnit(item.unit)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        // FIX: Null-sichere Anzeige der Marke ohne !!-Operator
                        item.brand?.takeIf { it.isNotBlank() }?.let { brand ->
                            Text(brand, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (item.kcal > 0) {
                            Text("• ${item.kcal} kcal", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (item.price > 0) {
                        Text(
                            text = CurrencyFormatter.formatPrice(item.price),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            textDecoration = androidx.compose.ui.text.style.TextDecoration.None
                        )
                    }
                }

                if (showNutritionalDetails && (item.protein > 0.0 || item.sugar > 0.0 || item.fat > 0.0)) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.protein > 0.0) {
                            Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    text = String.format(java.util.Locale.GERMANY, "%.1f g Protein", item.protein),
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (item.sugar > 0.0) {
                            Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    text = String.format(java.util.Locale.GERMANY, "%.1f g Zucker", item.sugar),
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (item.fat > 0.0) {
                            Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    text = String.format(java.util.Locale.GERMANY, "%.1f g Fett", item.fat),
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Expiry Indicator (Horizontal Bar if HORIZONTAL_BAR)
                if (config.expiryIndicatorStyle == ExpiryIndicatorStyle.HORIZONTAL_BAR && item.expiryDate != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = statusColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                        Box(modifier = Modifier.wrapContentWidth()) {
                            ExpiryLabel(item.expiryDate ?: 0L, householdSize)
                        }
                    }
                }

                if (config.showCardQuickActions && !isCompact) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(onClick = onConsume, modifier = Modifier.weight(1f), contentPadding = PaddingValues(2.dp)) {
                            Text("Verbraucht", fontSize = 11.sp)
                        }
                        if (!item.isOpened && item.openedDate == null) {
                            FilledTonalButton(onClick = onOpen, modifier = Modifier.weight(1f), contentPadding = PaddingValues(2.dp)) {
                                Text("Offen", fontSize = 11.sp)
                            }
                        }
                        FilledTonalButton(onClick = onToggleFav, modifier = Modifier.weight(1f), contentPadding = PaddingValues(2.dp)) {
                            Text("Favorit", fontSize = 11.sp)
                        }
                    }
                }

                if (seasonalTip != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(seasonalTip, fontSize = 9.sp, color = MaterialTheme.colorScheme.secondary, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                }

                if (!isCompact) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(onClick = onConsume, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("Verbraucht", fontSize = 10.sp) }
                        Button(onClick = onWaste, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), contentPadding = PaddingValues(0.dp)) { Text("Müll", fontSize = 10.sp) }

                        if (!item.isOpened && item.openedDate == null) {
                            Button(
                                onClick = onOpen,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Icon(Icons.Default.Timer, null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onTertiary)
                                Spacer(Modifier.width(4.dp))
                                Text("Öffnen", fontSize = 10.sp, color = MaterialTheme.colorScheme.onTertiary)
                            }
                        }

                        if (item.isFrozen) {
                            IconButton(onClick = onDefrost, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.WbSunny, "Auftauen", tint = Color(0xFFFF9800)) }
                        } else {
                            IconButton(onClick = { showDrawerDialog = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.AcUnit, stringResource(R.string.freeze_action), tint = Color(0xFF03A9F4)) }
                        }

                        IconButton(onClick = onDonate, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.VolunteerActivism, "Spenden", tint = if (item.isDonationCandidate) Color(0xFFE91E63) else Color.Gray)
                        }

                        IconButton(onClick = onPrintQr, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.QrCode, "Etikett", tint = MaterialTheme.colorScheme.primary) }
                        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Delete, stringResource(R.string.delete_item), modifier = Modifier.size(20.dp)) }
                    }
                }
            }
        }
    }
}

fun getSeasonalTip(itemName: String): String? {
    val lower = itemName.lowercase()
    if (lower.contains("tomate")) return "💡 Tipp: Tomaten nicht im Kühlschrank lagern (verlieren Aroma)."
    if (lower.contains("kartoffel")) return "💡 Tipp: Kartoffeln dunkel und trocken lagern."
    if (lower.contains("banane")) return "💡 Tipp: Bananen nicht in den Kühlschrank legen."
    if (lower.contains("brot")) return "💡 Tipp: Brot im Brotkasten oder einfrieren."
    if (lower.contains("apfel")) return "💡 Tipp: Äpfel geben Ethylen ab, getrennt lagern."
    if (lower.contains("erdbeere")) return "💡 Saison: Mai bis Juli. Zügig verzehren."
    if (lower.contains("spargel")) return "💡 Saison: April bis Juni. In ein feuchtes Tuch gewickelt kühlen."
    return null
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun FridgeItemCardPreview() {
    MaterialTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            FridgeItemCard(
                item = FridgeItem(
                    name = "2 XXL Hähnchenschnitzel",
                    quantity = 1.0,
                    unit = "Stk.",
                    price = 3.99,
                    expiryDate = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1),
                    storageLocation = "Kühlschrank"
                ),
                isSelected = false,
                isCompact = false,
                cornerRadius = 12,
                onDelete = {},
                onEdit = {},
                onConsume = {},
                onWaste = {},
                onToggleFav = {},
                onLongClick = {}
            )
        }
    }
}
