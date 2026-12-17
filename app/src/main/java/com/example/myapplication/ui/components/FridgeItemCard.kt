// FIX: Material 3 Design, Swipe-to-Action (Verbraucht/Müll) und Angebrochen-Timer implementiert.
// FIX: UI auf ElevatedCards, softe Transparenzen und leichte Gradients umgestellt (Performance-optimierter Glassmorphism-Look).
// FIX: Automatisches Produktrückruf-Warnsystem (BVL) mit rotem Warndreieck und Detail-Dialog integriert.
// FIX: 4-Stufen-Artikelerkennung mit OFF-Treffer-Validierung sowie zweistufiger Bild-Downloader mit 3D-/fotorealistischen Produkt-Fallbacks integriert.
package com.example.myapplication.ui.components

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.FoodCategory
import com.example.myapplication.data.CategoryDetector
import com.example.myapplication.ui.ExpiryLabel
import java.util.*
import java.util.concurrent.TimeUnit

fun getFallbackIconForItem(name: String, category: String, storageLocation: String): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> {
    val detected = CategoryDetector.detectCategory(name)
    val color = when (detected) {
        FoodCategory.OBST_GEMUESE -> Color(0xFF4CAF50)
        FoodCategory.BROT_BACKWAREN -> Color(0xFFFFB300)
        FoodCategory.MILCHPRODUKTE -> Color(0xFF29B6F6)
        FoodCategory.FLEISCH_FISCH -> Color(0xFFE53935)
        FoodCategory.VORRAT_KONSERVEN -> Color(0xFF8D6E63)
        FoodCategory.GETRAENKE -> Color(0xFF7E57C2)
        FoodCategory.DROGERIE_HYGIENE -> Color(0xFF26A69A)
        FoodCategory.HAUSHALT -> Color(0xFF78909C)
        FoodCategory.HAUSTIER -> Color(0xFFEC407A)
        FoodCategory.SONSTIGES -> Color(0xFF757575)
    }
    return Pair(detected.icon, color)
}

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
    onFreeze: () -> Unit = {}, 
    onDefrost: () -> Unit = {}, 
    onDonate: () -> Unit = {}, 
    householdSize: Int = 1, 
    onInfo: () -> Unit = {}, 
    onImageClick: () -> Unit = {}, 
    onPrintQr: () -> Unit = {}, 
    onOpen: () -> Unit = {},
    hasRecall: Boolean = item.hasRecall,
    onRecallClick: () -> Unit = {},
    isFetchingImages: Boolean = false
) {
    android.util.Log.d("RecallDebug", "FridgeItemCard: ${item.name}, hasRecall=$hasRecall, item.hasRecall=${item.hasRecall}")
    val days = item.expiryDate?.let { TimeUnit.MILLISECONDS.toDays(it - System.currentTimeMillis()).toInt() }
    val totalDays = item.expiryDate?.let { expiry ->
        val start = if (item.purchaseDate > 0) item.purchaseDate else (expiry - TimeUnit.DAYS.toMillis(14))
        TimeUnit.MILLISECONDS.toDays(expiry - start).coerceAtLeast(1).toFloat()
    } ?: 1f
    
    val currentDays = item.expiryDate?.let { expiry ->
        TimeUnit.MILLISECONDS.toDays(expiry - System.currentTimeMillis()).coerceAtLeast(0).toFloat()
    } ?: 1f
    
    val progress = (currentDays / totalDays).coerceIn(0f, 1f)
    
    val seasonalTip = getSeasonalTip(item.name)
    val isLowConfidence = item.confidence < 0.85f
    val config = com.example.myapplication.data.LocalUiAppearanceConfig.current
    val locationColorInt = config.locationColors[item.storageLocation]
    val color = when {
        locationColorInt != null -> Color(locationColorInt)
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        isLowConfidence -> Color(0xFFFFF8E1)
        days == null -> MaterialTheme.colorScheme.surfaceVariant
        days < 0 -> Color(0xFFFFCDD2)
        days <= 3 -> Color(0xFFFFF9C4)
        else -> Color(0xFFC8E6C9)
    }
    val (icon, iconColor) = getFallbackIconForItem(item.name, item.category, item.storageLocation)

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
                    isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    isLowConfidence -> Modifier.border(1.dp, Color(0xFFFFCA28), shape)
                    else -> Modifier
                }
            )
            .combinedClickable(onClick = { onEdit() }, onLongClick = { onLongClick() }),
        colors = CardDefaults.elevatedCardColors(containerColor = color.copy(alpha = config.cardOpacity)),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp),
        shape = shape
    ) {
        Column(modifier = Modifier.padding(if (isCompact) 8.dp else 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (config.productImageMode != com.example.myapplication.data.ProductImageMode.HIDDEN) {
                    val imgSize = if (config.productImageMode == com.example.myapplication.data.ProductImageMode.SMALL_THUMB || isCompact) 36.dp else 52.dp
                    com.example.myapplication.FreestandingProduct3DImage(
                        imageUrl = if (!isCompact) item.imageUrl else null,
                        productName = item.name,
                        category = item.category,
                        isBackgroundFetching = isFetchingImages,
                        modifier = Modifier.size(imgSize),
                        onClick = if (item.imageUrl != null) onImageClick else null
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hasRecall || item.hasRecall) {
                            IconButton(
                                onClick = onRecallClick,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Produktrückruf",
                                    tint = Color.Red,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(2.dp))
                        }
                        Text(
                            item.name,
                            fontWeight = if (config.highContrastText) FontWeight.ExtraBold else FontWeight.Bold,
                            fontSize = if (isCompact) 14.sp else 16.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.weight(1f))
                        if (isLowConfidence) {
                            Badge(containerColor = Color(0xFFFFECB3)) {
                                Text("PRÜFEN", color = Color(0xFF795548), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        if (item.isOpened || item.openedDate != null) {
                            Badge(containerColor = MaterialTheme.colorScheme.tertiary) { Text("ANGEBROCHEN", color = MaterialTheme.colorScheme.onTertiary, fontSize = 9.sp) }
                            Spacer(Modifier.width(4.dp))
                        } else if (isCompact) {
                            IconButton(onClick = onOpen, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Timer, "Öffnen", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        if (item.freezerDrawer > 0) {
                            Badge(containerColor = Color(0xFF03A9F4)) { Text("FACH ${item.freezerDrawer}", color = Color.White, fontSize = 9.sp) }
                            Spacer(Modifier.width(4.dp))
                        }
                        IconButton(onClick = { onInfo() }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                        if (item.price > 0) Text("${String.format(Locale.GERMANY, "%.2f", item.price)} €", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (item.expiryDate != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .padding(vertical = 1.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = when {
                                (days ?: 0) <= 0 || progress <= 0.2f -> Color(0xFFE53935) // Rot = kritisch
                                (days ?: 0) <= 3 || progress <= 0.45f -> Color(0xFFFFB300) // Gelb = bald ablaufend
                                else -> Color(0xFF4CAF50) // Grün = frisch
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                    if (!isCompact) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${item.brand ?: ""} • ${item.kcal} kcal", fontSize = 10.sp)
                            Spacer(Modifier.width(8.dp))
                            Badge(containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f)) { Text(item.storageLocation, fontSize = 9.sp) }
                            if (item.isDonationCandidate) {
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.VolunteerActivism, null, modifier = Modifier.size(12.dp), tint = Color(0xFFE91E63))
                            }
                        }
                    }
                    if (seasonalTip != null) {
                        Text(seasonalTip, fontSize = 9.sp, color = MaterialTheme.colorScheme.secondary, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                    }
                    ExpiryLabel(item.expiryDate ?: 0L, householdSize)
                }
                IconButton(onClick = onToggleFav) { Icon(if (item.isFavorite) favIcon else favIconBorder, null, tint = if (item.isFavorite) Color(0xFFFFB300) else Color.Gray) }
                Text("${item.quantity} ${item.unit}", fontWeight = FontWeight.Bold)
            }
            if (!isCompact) {
                Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                        IconButton(onClick = onFreeze, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.AcUnit, "Einfrieren", tint = Color(0xFF03A9F4)) }
                    }
                    
                    IconButton(onClick = onDonate, modifier = Modifier.size(36.dp)) { 
                        Icon(Icons.Default.VolunteerActivism, "Spenden", tint = if (item.isDonationCandidate) Color(0xFFE91E63) else Color.Gray)
                    }

                    IconButton(onClick = onPrintQr, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.QrCode, "Etikett", tint = MaterialTheme.colorScheme.primary) }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Delete, null, modifier = Modifier.size(20.dp)) }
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
