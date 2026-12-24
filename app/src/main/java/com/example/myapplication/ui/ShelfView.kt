// FIX: Vollständige Mehrsprachigkeit (9 Sprachen) für alle Screens, Filter, Hinzufügen-Button, Einstellungen, Plan, Einkaufsliste, Statistik und Standard-Verpackungseinheiten umgesetzt.
// FIX: Kühlschrank-Ansicht auf eisblaues Glassmorphism-Design umgestellt und Speisekammer mit plastischen 3D-Regalböden sowie kontrastreichen Text-Plaketten neu gestaltet.
// FIX: Echte 3D-Zentralperspektive mit Seitenwänden, Tiefe, 3D-Regalböden und Kontakt-Schatten für stehende Produkte in Kühlschrank und Speisekammer umgesetzt.
package com.example.myapplication.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.ui.theme.FridgeGlassBorder
import com.example.myapplication.ui.theme.FridgeGlassLayer
import com.example.myapplication.ui.theme.FridgeGlassShelfTint
import com.example.myapplication.ui.theme.FridgeInteriorBackBlueGrey
import com.example.myapplication.ui.theme.FridgeInteriorFrontIce
import com.example.myapplication.ui.theme.FridgeTextAnthracite
import com.example.myapplication.ui.theme.PantryBackWallCream
import com.example.myapplication.ui.theme.PantryBackWallWarm
import com.example.myapplication.ui.theme.PantryPlaqueBackground
import com.example.myapplication.ui.theme.PantryPlaqueBorder
import com.example.myapplication.ui.theme.PantryTextSlate
import com.example.myapplication.ui.theme.PantryWoodDeckLight
import com.example.myapplication.ui.theme.PantryWoodDeckMid
import com.example.myapplication.ui.theme.PantryWoodFrontBottom
import com.example.myapplication.ui.theme.PantryWoodFrontEdge
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

enum class StorageZoneType(val title: String) {
    FRIDGE("Kühlschrank"),
    FREEZER("Gefrierfach"),
    PANTRY("Vorratskammer")
}

private data class ShelfGroup(
    val title: String,
    val items: List<FridgeItem>
)

@Composable
fun ShelfView(
    items: List<FridgeItem>,
    viewModel: FridgeViewModel,
    onEdit: (FridgeItem) -> Unit,
    onLongClick: (FridgeItem) -> Unit
) {
    val lightProgress = remember { Animatable(0f) }
    var isDoorOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isDoorOpen = true
        lightProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = LinearOutSlowInEasing)
        )
    }

    val scrollState = rememberLazyListState()

    val fridgeShelves = remember(items) {
        val fridgeItems = items.filter { item ->
            val loc = item.storageLocation.lowercase()
            loc != "gefrierfach" && !loc.contains("vorrat") && !loc.contains("speise")
        }
        val order = listOf("Oberes Fach", "Mittleres Fach", "Unteres Fach (Kalt)", "Gemüsefach", "Türfächer")
        fridgeItems
            .groupBy { item ->
                when {
                    item.category.contains("gemüse", true) || item.category.contains("obst", true) -> "Gemüsefach"
                    item.category.contains("getränke", true) || item.category.contains("soße", true) -> "Türfächer"
                    item.category.contains("fleisch", true) || item.category.contains("fisch", true) -> "Unteres Fach (Kalt)"
                    item.category.contains("milch", true) || item.category.contains("molkerei", true) || item.category.contains("käse", true) -> "Mittleres Fach"
                    else -> "Oberes Fach"
                }
            }
            .entries
            .sortedBy { order.indexOf(it.key).takeIf { idx -> idx >= 0 } ?: 99 }
            .map { ShelfGroup(it.key, it.value) }
    }

    val pantryShelves = remember(items) {
        val pantryItems = items.filter { item ->
            val loc = item.storageLocation.lowercase()
            loc.contains("vorrat") || loc.contains("speise")
        }
        val order = listOf("Konserven", "Nudeln & Reis", "Backzutaten", "Getränke", "Snacks", "Sonstige Vorräte")
        pantryItems
            .groupBy { classifyPantryGroup(it) }
            .entries
            .sortedBy { order.indexOf(it.key).takeIf { idx -> idx >= 0 } ?: 99 }
            .map { ShelfGroup(it.key, it.value) }
    }

    val freezerGroups = remember(items) {
        items.filter { it.storageLocation.equals("gefrierfach", ignoreCase = true) }
            .groupBy { if (it.freezerDrawer in 1..4) it.freezerDrawer else 0 }
    }

    val ambientBackdrop = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFEDF4FA),
                Color(0xFFF6F2EC),
                Color(0xFFEDF3F8)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ambientBackdrop)
    ) {
        AnimatedVisibility(
            visible = isDoorOpen,
            enter = fadeIn(animationSpec = tween(420)) +
                scaleIn(initialScale = 0.97f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        ) {
            LazyColumn(
                state = scrollState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .graphicsLayer { alpha = lightProgress.value },
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(bottom = 120.dp)
            ) {
                if (fridgeShelves.isNotEmpty()) {
                    item(key = "section_3d_fridge") {
                        Fridge3DInteriorSection(
                            shelves = fridgeShelves,
                            viewModel = viewModel,
                            onEdit = onEdit,
                            onLongClick = onLongClick
                        )
                    }
                }

                if (pantryShelves.isNotEmpty()) {
                    item(key = "section_3d_pantry") {
                        Pantry3DChamberSection(
                            shelves = pantryShelves,
                            viewModel = viewModel,
                            onEdit = onEdit,
                            onLongClick = onLongClick
                        )
                    }
                }

                if (freezerGroups.isNotEmpty()) {
                    freezerGroups.toSortedMap().forEach { (drawerNum, drawerItems) ->
                        val shelfTitle = if (drawerNum in 1..4) "Gefrierfach • Schublade $drawerNum" else "Gefrierfach • Ohne Zuordnung"
                        item(key = "section_3d_freezer_$drawerNum") {
                            PhotorealisticShelfContainer(
                                zoneType = StorageZoneType.FREEZER,
                                shelfName = shelfTitle,
                                shelfItems = drawerItems,
                                scrollState = scrollState,
                                viewModel = viewModel,
                                onEdit = onEdit,
                                onLongClick = onLongClick
                            )
                        }
                    }
                }

                if (fridgeShelves.isEmpty() && pantryShelves.isEmpty() && freezerGroups.isEmpty()) {
                    item(key = "shelf_empty_state") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            shape = RoundedCornerShape(24.dp),
                            color = FridgeGlassLayer,
                            border = BorderStroke(1.5.dp, FridgeGlassBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Kitchen,
                                    contentDescription = null,
                                    tint = FridgeTextAnthracite.copy(alpha = 0.7f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Noch keine Artikel im Regal",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FridgeTextAnthracite
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }
}

internal fun classifyPantryGroup(item: FridgeItem): String {
    val combined = "${item.name} ${item.category}".lowercase()
    return when {
        listOf("konserv", "dose", "glas", "tomat", "suppe", "bohn", "mais", "thunfisch", "erbsen", "soße", "sauce", "pesto", "marmelade", "honig", "aufstrich", "öl", "essig", "senf", "ketchup")
            .any { combined.contains(it) } -> "Konserven"
        listOf("nudel", "pasta", "spaghetti", "penne", "fusilli", "reis", "couscous", "linsen", "quinoa", "kartoffel", "gnocchi", "bulgur", "hirse")
            .any { combined.contains(it) } -> "Nudeln & Reis"
        listOf("mehl", "zucker", "back", "hefe", "vanille", "kakao", "gewürz", "salz", "pfeffer", "hafer", "müsli", "brot", "brötchen", "toast", "cornflakes")
            .any { combined.contains(it) } -> "Backzutaten"
        listOf("getränk", "wasser", "saft", "cola", "limo", "bier", "wein", "kaffee", "tee", "milch", "drink", "flasche", "kiste", "eistee")
            .any { combined.contains(it) } -> "Getränke"
        listOf("snack", "chips", "schoko", "keks", "riegel", "nuss", "nüsse", "süß", "gummi", "knabber", "popcorn", "bonbon", "praline")
            .any { combined.contains(it) } -> "Snacks"
        else -> "Sonstige Vorräte"
    }
}

/**
 * 1. Echtes 3D-Innenraum-Gehäuse für den Kühlschrank (Zentralperspektive mit Seitenwänden,
 * LED-Deckenbeleuchtung, Boden-Tiefenkante, Türdichtungs-Rahmen und plastischen 3D-Glasböden).
 */
@Composable
private fun Fridge3DInteriorSection(
    shelves: List<ShelfGroup>,
    viewModel: FridgeViewModel,
    onEdit: (FridgeItem) -> Unit,
    onLongClick: (FridgeItem) -> Unit
) {
    val totalCount = remember(shelves) { shelves.sumOf { it.items.size } }
    val outerShape = RoundedCornerShape(26.dp)
    val sealShape = RoundedCornerShape(22.dp)
    val interiorShape = RoundedCornerShape(18.dp)

    // Äußeres gebürstetes Kühlschrank-Gehäuse + Türdichtungs-Rahmen
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(14.dp, outerShape, ambientColor = Color(0x3D0277BD), spotColor = Color(0x300277BD))
            .clip(outerShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFF3F8FC), Color(0xFFD5E6F2), Color(0xFFBBD3E5))
                )
            )
            .border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.95f)), outerShape)
            .padding(5.dp)
    ) {
        // Weiße Türdichtung (Gasket-Rahmen)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(sealShape)
                .background(Color(0xFFF9FCFF))
                .border(BorderStroke(1.5.dp, Color(0xFF9CBCD4)), sealShape)
                .padding(5.dp)
        ) {
            // 3D-Innenraum-Box in Zentralperspektive
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(interiorShape)
                    .border(BorderStroke(1.dp, Color(0xFF8BB6D6).copy(alpha = 0.7f)), interiorShape)
            ) {
                // Echtes One-Point-Perspective 3D-Canvas für Rückwand, Seitenwände, LED-Decke & Boden
                Fridge3DInteriorCanvas(
                    modifier = Modifier.matchParentSize()
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Kompakte Kühlschrank-Kopfzeile im Milchglas-Look
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.78f))
                            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.95f)), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF80DEEA).copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, Color.White),
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Kitchen,
                                        contentDescription = null,
                                        tint = FridgeTextAnthracite,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(9.dp))
                            Column {
                                Text(
                                    text = "Kühlschrank",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = FridgeTextAnthracite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "3D-Frischezonen • Innenansicht",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FridgeTextAnthracite.copy(alpha = 0.75f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, Color(0xFFBAE6FD))
                        ) {
                            Text(
                                text = "$totalCount Artikel",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = FridgeTextAnthracite,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 3D-Glasregalebenen direkt IM Innenraum
                    shelves.forEach { shelf ->
                        PerspectiveShelfTier(
                            zoneType = StorageZoneType.FRIDGE,
                            shelfTitle = shelf.title,
                            shelfItems = shelf.items,
                            viewModel = viewModel,
                            onEdit = onEdit,
                            onLongClick = onLongClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Fridge3DInteriorCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sideW = 24.dp.toPx().coerceAtMost(w * 0.14f)
        val topH = 30.dp.toPx().coerceAtMost(h * 0.14f)
        val botH = 26.dp.toPx().coerceAtMost(h * 0.12f)

        // 1. Rückwand (tiefes, kühles Eisblau-Grau)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFCDE9FC),
                    Color(0xFFBEE1F7),
                    FridgeInteriorBackBlueGrey
                )
            ),
            topLeft = Offset(sideW, topH),
            size = Size((w - sideW * 2f).coerceAtLeast(0f), (h - topH - botH).coerceAtLeast(0f))
        )

        // Dezente vertikale Kühlrippen-/Umluft-Struktur an der Rückwand
        val ventCenterX = w / 2f
        val ventHalfW = (w - sideW * 2f) * 0.16f
        drawRoundRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(ventCenterX - ventHalfW, topH + 14.dp.toPx()),
            size = Size(ventHalfW * 2f, (h - topH - botH - 28.dp.toPx()).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
        )

        // 2. Linke perspektivische Seitenwand (vorne helles Eisblau -> hinten tieferes Blaugrau)
        val leftWall = Path().apply {
            moveTo(0f, 0f)
            lineTo(sideW, topH)
            lineTo(sideW, h - botH)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = leftWall,
            brush = Brush.horizontalGradient(
                colors = listOf(FridgeInteriorFrontIce, FridgeInteriorBackBlueGrey),
                startX = 0f,
                endX = sideW
            )
        )

        // 3. Rechte perspektivische Seitenwand (vorne helles Eisblau -> hinten tieferes Blaugrau)
        val rightWall = Path().apply {
            moveTo(w, 0f)
            lineTo(w - sideW, topH)
            lineTo(w - sideW, h - botH)
            lineTo(w, h)
            close()
        }
        drawPath(
            path = rightWall,
            brush = Brush.horizontalGradient(
                colors = listOf(FridgeInteriorBackBlueGrey, FridgeInteriorFrontIce),
                startX = w - sideW,
                endX = w
            )
        )

        // 4. Perspektivische Decke
        val ceiling = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w - sideW, topH)
            lineTo(sideW, topH)
            close()
        }
        drawPath(
            path = ceiling,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFEAF7FF), Color(0xFFC4E4F8)),
                startY = 0f,
                endY = topH
            )
        )

        // Integrierte leuchtende LED-Kühlschrank-Innenbeleuchtung in der Decke
        val ledW = (w - sideW * 2f) * 0.56f
        val ledLeft = (w - ledW) / 2f
        val ledTop = topH * 0.34f
        val ledH = 7.dp.toPx()
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(ledLeft, ledTop),
            size = Size(ledW, ledH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )

        // Radialer LED-Lichtkegel sanft nach unten in den Innenraum
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.72f),
                    Color(0xFFE0F7FA).copy(alpha = 0.35f),
                    Color.Transparent
                ),
                center = Offset(w / 2f, topH * 0.6f),
                radius = (w * 0.65f).coerceAtLeast(1f)
            ),
            radius = (w * 0.65f).coerceAtLeast(1f),
            center = Offset(w / 2f, topH * 0.6f)
        )

        // 5. Plastischer Kühlschrank-Boden in Zentralperspektive mit Tiefenkante
        val floor = Path().apply {
            moveTo(sideW, h - botH)
            lineTo(w - sideW, h - botH)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = floor,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFA7D1EC), Color(0xFFD8F0FF), Color(0xFFEDF8FF)),
                startY = h - botH,
                endY = h
            )
        )
        // Vordere Boden-Tiefenkante
        drawRect(
            color = Color.White.copy(alpha = 0.78f),
            topLeft = Offset(0f, h - 4.dp.toPx()),
            size = Size(w, 4.dp.toPx())
        )

        // 6. Feine 3D-Raumkanten (Innenkanten der Box für echte Raumtiefe)
        val seamColor = Color(0x4033658A)
        val strokeW = 1.dp.toPx()
        drawLine(seamColor, Offset(0f, 0f), Offset(sideW, topH), strokeW)
        drawLine(seamColor, Offset(w, 0f), Offset(w - sideW, topH), strokeW)
        drawLine(seamColor, Offset(0f, h), Offset(sideW, h - botH), strokeW)
        drawLine(seamColor, Offset(w, h), Offset(w - sideW, h - botH), strokeW)
        drawRect(
            color = seamColor.copy(alpha = 0.22f),
            topLeft = Offset(sideW, topH),
            size = Size((w - sideW * 2f).coerceAtLeast(0f), (h - topH - botH).coerceAtLeast(0f)),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW)
        )
    }
}

/**
 * 2. Begehbare, warme 3D-Holzregal-Speisekammer in echter Zentralperspektive:
 * Seitenwände, Holz-Pfosten links/rechts, helle Creme-Rückwand, perspektivischer Kammerboden,
 * dezente Seitennischen und plastische 3D-Holzregalböden pro Warengruppe.
 */
@Composable
private fun Pantry3DChamberSection(
    shelves: List<ShelfGroup>,
    viewModel: FridgeViewModel,
    onEdit: (FridgeItem) -> Unit,
    onLongClick: (FridgeItem) -> Unit
) {
    val totalCount = remember(shelves) { shelves.sumOf { it.items.size } }
    val outerShape = RoundedCornerShape(26.dp)
    val chamberShape = RoundedCornerShape(20.dp)

    // Äußerer heller Eichenholz-Kammerrahmen
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(14.dp, outerShape, ambientColor = Color(0x3D8D6E63), spotColor = Color(0x308D6E63))
            .clip(outerShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFE7CCA7), Color(0xFFD5B186), Color(0xFFC19668))
                )
            )
            .border(BorderStroke(1.5.dp, Color(0xFFFFF6EA)), outerShape)
            .padding(6.dp)
    ) {
        // 3D-Kammer-Innenraum
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(chamberShape)
                .border(BorderStroke(1.dp, Color(0xFFC8A074)), chamberShape)
        ) {
            Pantry3DChamberCanvas(
                modifier = Modifier.matchParentSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Speisekammer-Kopfzeile als kontrastreiche Milchglas-Plakette
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PantryPlaqueBackground)
                        .border(BorderStroke(1.dp, PantryPlaqueBorder), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFF3DEC0),
                            border = BorderStroke(1.dp, Color(0xFFD8B589)),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Inventory2,
                                    contentDescription = null,
                                    tint = PantryTextSlate,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(9.dp))
                        Column {
                            Text(
                                text = "Speisekammer",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = PantryTextSlate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "3D-Holzregal nach Warengruppen",
                                style = MaterialTheme.typography.labelSmall,
                                color = PantryTextSlate.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFF8EC),
                        border = BorderStroke(1.dp, PantryPlaqueBorder)
                    ) {
                        Text(
                            text = "$totalCount Artikel",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = PantryTextSlate,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                // 3D-Holzregalböden nach Warengruppen direkt in der Kammer
                shelves.forEach { shelf ->
                    PerspectiveShelfTier(
                        zoneType = StorageZoneType.PANTRY,
                        shelfTitle = shelf.title,
                        shelfItems = shelf.items,
                        viewModel = viewModel,
                        onEdit = onEdit,
                        onLongClick = onLongClick
                    )
                }
            }
        }
    }
}

@Composable
private fun Pantry3DChamberCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sideW = 28.dp.toPx().coerceAtMost(w * 0.16f)
        val topH = 28.dp.toPx().coerceAtMost(h * 0.12f)
        val botH = 34.dp.toPx().coerceAtMost(h * 0.14f)

        // 1. Warme, helle Rückwand (Creme -> warmes Sand-Beige)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(PantryBackWallCream, Color(0xFFEFE4D5), PantryBackWallWarm)
            ),
            topLeft = Offset(sideW, topH),
            size = Size((w - sideW * 2f).coerceAtLeast(0f), (h - topH - botH).coerceAtLeast(0f))
        )

        // Dezente vertikale Rückwand-Fugen für Handwerks-/Holzkammer-Optik
        val panelCount = 4
        val innerW = (w - sideW * 2f).coerceAtLeast(1f)
        for (i in 1 until panelCount) {
            val px = sideW + (innerW / panelCount) * i
            drawLine(
                color = Color(0x188D6E63),
                start = Offset(px, topH),
                end = Offset(px, h - botH),
                strokeWidth = 1.dp.toPx()
            )
        }

        // 2. Linke perspektivische Seitenwand
        val leftWall = Path().apply {
            moveTo(0f, 0f)
            lineTo(sideW, topH)
            lineTo(sideW, h - botH)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = leftWall,
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFF0E2CF), Color(0xFFDEC9AF)),
                startX = 0f,
                endX = sideW
            )
        )

        // 3. Rechte perspektivische Seitenwand
        val rightWall = Path().apply {
            moveTo(w, 0f)
            lineTo(w - sideW, topH)
            lineTo(w - sideW, h - botH)
            lineTo(w, h)
            close()
        }
        drawPath(
            path = rightWall,
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFDEC9AF), Color(0xFFF0E2CF)),
                startX = w - sideW,
                endX = w
            )
        )

        // Dezente Gewürz-/Flaschen-Seitennischen an linker & rechter Seitenwand
        val nicheCount = ((h - topH - botH) / 170.dp.toPx()).toInt().coerceIn(1, 3)
        for (i in 0 until nicheCount) {
            val ny = topH + 92.dp.toPx() + i * 165.dp.toPx()
            if (ny < h - botH - 40.dp.toPx()) {
                // Linke kleine Seitennische (Gewürzbrett)
                val leftNiche = Path().apply {
                    moveTo(3.dp.toPx(), ny + 6.dp.toPx())
                    lineTo(sideW - 3.dp.toPx(), ny)
                    lineTo(sideW - 3.dp.toPx(), ny + 5.dp.toPx())
                    lineTo(3.dp.toPx(), ny + 12.dp.toPx())
                    close()
                }
                drawPath(leftNiche, Color(0xFFCBA072))
                // Rechte kleine Seitennische (Flaschenbord)
                val rightNiche = Path().apply {
                    moveTo(w - 3.dp.toPx(), ny + 6.dp.toPx())
                    lineTo(w - sideW + 3.dp.toPx(), ny)
                    lineTo(w - sideW + 3.dp.toPx(), ny + 5.dp.toPx())
                    lineTo(w - 3.dp.toPx(), ny + 12.dp.toPx())
                    close()
                }
                drawPath(rightNiche, Color(0xFFCBA072))
            }
        }

        // 4. Perspektivische Kammer-Decke mit warmer Beleuchtung
        val ceiling = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w - sideW, topH)
            lineTo(sideW, topH)
            close()
        }
        drawPath(
            path = ceiling,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFAF3E8), Color(0xFFE7D7C2)),
                startY = 0f,
                endY = topH
            )
        )
        // Warmes Kammer-Deckenlicht
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFF8E1).copy(alpha = 0.72f),
                    Color(0xFFFFECB3).copy(alpha = 0.25f),
                    Color.Transparent
                ),
                center = Offset(w / 2f, topH * 0.55f),
                radius = (w * 0.62f).coerceAtLeast(1f)
            ),
            radius = (w * 0.62f).coerceAtLeast(1f),
            center = Offset(w / 2f, topH * 0.55f)
        )

        // 5. Perspektivischer 3D-Kammerboden (helles Eichen-/Steindielen-Muster mit Tiefenschatten)
        val floor = Path().apply {
            moveTo(sideW, h - botH)
            lineTo(w - sideW, h - botH)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = floor,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFCBB194), Color(0xFFE1CCB3), Color(0xFFEDE0CE)),
                startY = h - botH,
                endY = h
            )
        )
        // Konvergierende Boden-Perspektivlinien (Eichendielen / Fliesen)
        val plankCount = 5
        for (i in 1 until plankCount) {
            val t = i.toFloat() / plankCount
            val backX = sideW + (w - sideW * 2f) * t
            val frontX = w * t
            drawLine(
                color = Color(0x386D4C41),
                start = Offset(backX, h - botH),
                end = Offset(frontX, h),
                strokeWidth = 1.dp.toPx()
            )
        }
        // Horizontale Querfuge im Boden
        val midFloorY = h - botH * 0.48f
        val midFloorInset = sideW * 0.48f
        drawLine(
            color = Color(0x2A6D4C41),
            start = Offset(midFloorInset, midFloorY),
            end = Offset(w - midFloorInset, midFloorY),
            strokeWidth = 1.dp.toPx()
        )
        // Tiefenschatten an der Boden-Rückwand-Kante
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0x355D4037), Color.Transparent),
                startY = h - botH,
                endY = h - botH + 12.dp.toPx()
            ),
            topLeft = Offset(sideW, h - botH),
            size = Size((w - sideW * 2f).coerceAtLeast(0f), 12.dp.toPx())
        )

        // 6. Holz-Seitenstangen / Regalpfosten links und rechts
        val postW = 9.dp.toPx()
        val leftPostX = sideW - postW * 0.45f
        val rightPostX = w - sideW - postW * 0.55f
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFE2BE93), Color(0xFFC49260), Color(0xFFA97546)),
                startX = leftPostX,
                endX = leftPostX + postW
            ),
            topLeft = Offset(leftPostX, topH - 6.dp.toPx()),
            size = Size(postW, (h - topH - botH + 12.dp.toPx()).coerceAtLeast(0f))
        )
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFA97546), Color(0xFFC49260), Color(0xFFE2BE93)),
                startX = rightPostX,
                endX = rightPostX + postW
            ),
            topLeft = Offset(rightPostX, topH - 6.dp.toPx()),
            size = Size(postW, (h - topH - botH + 12.dp.toPx()).coerceAtLeast(0f))
        )

        // 7. Dezente 3D-Raumkanten
        val seamColor = Color(0x386D4C41)
        val strokeW = 1.dp.toPx()
        drawLine(seamColor, Offset(0f, 0f), Offset(sideW, topH), strokeW)
        drawLine(seamColor, Offset(w, 0f), Offset(w - sideW, topH), strokeW)
        drawLine(seamColor, Offset(0f, h), Offset(sideW, h - botH), strokeW)
        drawLine(seamColor, Offset(w, h), Offset(w - sideW, h - botH), strokeW)
    }
}

/**
 * Einzelne 3D-Regalebene IM Kühlschrank oder IN der Speisekammer:
 * Der perspektivische 3D-Regalboden verläuft durchgängig hinter/unter der LazyRow,
 * sodass jedes 3D-Produkt mit Kontakt-Schatten direkt AUF der Regaloberfläche steht
 * und die helle Milchglas-Plakette sauber unterhalb der Vorderkante sitzt.
 */
@Composable
private fun PerspectiveShelfTier(
    zoneType: StorageZoneType,
    shelfTitle: String,
    shelfItems: List<FridgeItem>,
    viewModel: FridgeViewModel,
    onEdit: (FridgeItem) -> Unit,
    onLongClick: (FridgeItem) -> Unit
) {
    val isPantry = zoneType == StorageZoneType.PANTRY
    val labelBg = if (isPantry) PantryPlaqueBackground else Color.White.copy(alpha = 0.84f)
    val labelBorder = if (isPantry) PantryPlaqueBorder else Color.White.copy(alpha = 0.95f)
    val labelTextColor = if (isPantry) PantryTextSlate else FridgeTextAnthracite

    Column(modifier = Modifier.fillMaxWidth()) {
        // Kompaktes Fach-/Warengruppen-Etikett
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = labelBg,
                border = BorderStroke(1.dp, labelBorder)
            ) {
                Text(
                    text = shelfTitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = labelTextColor,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = labelBg,
                border = BorderStroke(1.dp, labelBorder)
            ) {
                Text(
                    text = "${shelfItems.size}x",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = labelTextColor,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // 3D-Regalbühne: Kontinuierlicher 3D-Regalboden + darauf stehende Produkte
        Box(modifier = Modifier.fillMaxWidth()) {
            // Durchgängiger 3D-Regalboden (Deck liegt bei y = 48..76dp, Vorderkante bei y = 76..84dp, Kernschatten darunter)
            if (isPantry) {
                Wood3DPerspectiveShelfCanvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp)
                        .align(Alignment.TopCenter)
                )
            } else {
                Glass3DPerspectiveShelfCanvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(102.dp)
                        .align(Alignment.TopCenter)
                )
            }

            // Produkte stehen exakt AUF der perspektivischen Oberfläche (y = 4..74dp)
            // und ihre kontrastreiche Milchglas-Plakette hängt sauber UNTER der Vorderkante (y = 88..146dp)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(shelfItems, key = { _, item -> item.id }) { index, item ->
                    ShelfProductItem(
                        item = item,
                        index = index,
                        viewModel = viewModel,
                        zoneType = zoneType,
                        onEdit = { onEdit(item) },
                        onLongClick = { onLongClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun Glass3DPerspectiveShelfCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val sideBackInset = 24.dp.toPx().coerceAtMost(w * 0.14f)
        val sideFrontInset = 7.dp.toPx()
        val deckTopY = 48.dp.toPx()
        val deckBottomY = 76.dp.toPx()
        val edgeThickness = 5.5.dp.toPx()
        val shadowHeight = 16.dp.toPx()

        // 1. Schräg nach hinten verlaufende 3D-Glasfläche
        val glassDeck = Path().apply {
            moveTo(sideBackInset, deckTopY)
            lineTo(w - sideBackInset, deckTopY)
            lineTo(w - sideFrontInset, deckBottomY)
            lineTo(sideFrontInset, deckBottomY)
            close()
        }
        drawPath(
            path = glassDeck,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.55f),
                    FridgeGlassShelfTint,
                    Color(0xFF9BE7F2).copy(alpha = 0.52f)
                ),
                startY = deckTopY,
                endY = deckBottomY
            )
        )

        // Subtiler diagonaler Glas-Lichtreflex auf dem Boden
        val sheen = Path().apply {
            moveTo(w * 0.18f, deckTopY)
            lineTo(w * 0.42f, deckTopY)
            lineTo(w * 0.30f, deckBottomY)
            lineTo(w * 0.08f, deckBottomY)
            close()
        }
        drawPath(sheen, Color.White.copy(alpha = 0.32f))

        // Feine Rückkante des Glasbodens
        drawLine(
            color = Color.White.copy(alpha = 0.7f),
            start = Offset(sideBackInset, deckTopY),
            end = Offset(w - sideBackInset, deckTopY),
            strokeWidth = 1.dp.toPx()
        )

        // 2. Leuchtende, halbtransparente Glas-Vorderkante (5.5dp Dicke mit weißem Lichtreflex)
        val frontW = (w - sideFrontInset * 2f).coerceAtLeast(0f)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF64D8E8).copy(alpha = 0.65f),
                    Color.White.copy(alpha = 0.94f),
                    Color(0xFF80DEEA).copy(alpha = 0.72f),
                    Color.White.copy(alpha = 0.92f),
                    Color(0xFF64D8E8).copy(alpha = 0.65f)
                ),
                startX = sideFrontInset,
                endX = w - sideFrontInset
            ),
            topLeft = Offset(sideFrontInset, deckBottomY),
            size = Size(frontW, edgeThickness)
        )

        // Weißer oberer Lichtreflex auf der Vorderkante
        drawLine(
            color = Color.White.copy(alpha = 0.98f),
            start = Offset(sideFrontInset, deckBottomY),
            end = Offset(w - sideFrontInset, deckBottomY),
            strokeWidth = 1.5.dp.toPx()
        )
        // Zarte Unterkante der Glasplatte
        drawLine(
            color = Color(0x660288D1),
            start = Offset(sideFrontInset, deckBottomY + edgeThickness),
            end = Offset(w - sideFrontInset, deckBottomY + edgeThickness),
            strokeWidth = 1.dp.toPx()
        )

        // 3. Weicher Schlagschatten an der Rückwand darunter
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0x300C4A6E),
                    Color(0x140C4A6E),
                    Color.Transparent
                ),
                startY = deckBottomY + edgeThickness,
                endY = deckBottomY + edgeThickness + shadowHeight
            ),
            topLeft = Offset(sideBackInset, deckBottomY + edgeThickness),
            size = Size((w - sideBackInset * 2f).coerceAtLeast(0f), shadowHeight)
        )
    }
}

@Composable
private fun Wood3DPerspectiveShelfCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val sideBackInset = 24.dp.toPx().coerceAtMost(w * 0.14f)
        val sideFrontInset = 8.dp.toPx()
        val deckTopY = 48.dp.toPx()
        val deckBottomY = 76.dp.toPx()
        val edgeThickness = 8.dp.toPx()
        val shadowHeight = 18.dp.toPx()

        // 1. Perspektivische Holz-Oberseite (auf der die Produkte stehen)
        val woodDeck = Path().apply {
            moveTo(sideBackInset, deckTopY)
            lineTo(w - sideBackInset, deckTopY)
            lineTo(w - sideFrontInset, deckBottomY)
            lineTo(sideFrontInset, deckBottomY)
            close()
        }
        drawPath(
            path = woodDeck,
            brush = Brush.verticalGradient(
                colors = listOf(PantryWoodDeckLight, PantryWoodDeckMid),
                startY = deckTopY,
                endY = deckBottomY
            )
        )

        // Subtile Holzmaserungs-Linien auf der Oberseite
        for (i in 1..3) {
            val t = i / 4f
            val y = deckTopY + (deckBottomY - deckTopY) * t
            val inset = sideBackInset + (sideFrontInset - sideBackInset) * t
            drawLine(
                color = Color(0x1E8D5B34),
                start = Offset(inset + 6.dp.toPx(), y),
                end = Offset(w - inset - 6.dp.toPx(), y),
                strokeWidth = 0.8.dp.toPx()
            )
        }

        // 2. Plastische 3D-Holzvorderkante mit Holzmaserungs-Gradient
        val frontW = (w - sideFrontInset * 2f).coerceAtLeast(0f)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(PantryWoodFrontEdge, Color(0xFFC69360), PantryWoodFrontBottom),
                startY = deckBottomY,
                endY = deckBottomY + edgeThickness
            ),
            topLeft = Offset(sideFrontInset, deckBottomY),
            size = Size(frontW, edgeThickness)
        )

        // Feine horizontale Holzmaserung an der Vorderkante
        drawLine(
            color = Color(0x285D3A1A),
            start = Offset(sideFrontInset + 4.dp.toPx(), deckBottomY + edgeThickness * 0.55f),
            end = Offset(w - sideFrontInset - 4.dp.toPx(), deckBottomY + edgeThickness * 0.55f),
            strokeWidth = 1.dp.toPx()
        )

        // Helle Holz-Oberkanten-Reflexion
        drawLine(
            color = Color(0xFFFFFAF2).copy(alpha = 0.9f),
            start = Offset(sideFrontInset, deckBottomY),
            end = Offset(w - sideFrontInset, deckBottomY),
            strokeWidth = 1.2.dp.toPx()
        )

        // 3. Realistischer Kernschatten unter dem Holzbrett
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0x424E342E),
                    Color(0x1C5D4037),
                    Color.Transparent
                ),
                startY = deckBottomY + edgeThickness,
                endY = deckBottomY + edgeThickness + shadowHeight
            ),
            topLeft = Offset(sideBackInset, deckBottomY + edgeThickness),
            size = Size((w - sideBackInset * 2f).coerceAtLeast(0f), shadowHeight)
        )
    }
}

@Composable
fun PhotorealisticShelfContainer(
    zoneType: StorageZoneType,
    shelfName: String,
    shelfItems: List<FridgeItem>,
    scrollState: LazyListState,
    viewModel: FridgeViewModel,
    onEdit: (FridgeItem) -> Unit,
    onLongClick: (FridgeItem) -> Unit
) {
    when (zoneType) {
        StorageZoneType.FRIDGE -> {
            Fridge3DInteriorSection(
                shelves = listOf(ShelfGroup(shelfName, shelfItems)),
                viewModel = viewModel,
                onEdit = onEdit,
                onLongClick = onLongClick
            )
        }
        StorageZoneType.PANTRY -> {
            Pantry3DChamberSection(
                shelves = listOf(ShelfGroup(shelfName, shelfItems)),
                viewModel = viewModel,
                onEdit = onEdit,
                onLongClick = onLongClick
            )
        }
        StorageZoneType.FREEZER -> {
            val containerShape = RoundedCornerShape(24.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, containerShape, ambientColor = Color(0x3300838F)),
                shape = containerShape,
                color = Color.Transparent,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.92f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFFE0F7FA), Color(0xFFBFEBF5))
                            )
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.78f))
                                .border(BorderStroke(1.dp, Color.White), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.AcUnit,
                                    contentDescription = null,
                                    tint = Color(0xFF006064),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = shelfName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = FridgeTextAnthracite
                                )
                            }
                            Text(
                                text = "${shelfItems.size} Artikel",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = FridgeTextAnthracite
                            )
                        }

                        PerspectiveShelfTier(
                            zoneType = StorageZoneType.FREEZER,
                            shelfTitle = "Tiefkühl-Fach",
                            shelfItems = shelfItems,
                            viewModel = viewModel,
                            onEdit = onEdit,
                            onLongClick = onLongClick
                        )
                    }
                }
            }
        }
    }
}

/**
 * 3. Stehendes 3D-Produkt IM Regal:
 * - Unterkante des freigestellten 3D-Icons sitzt direkt auf der perspektivischen Regaloberseite auf
 * - Weicher, ovaler radialer Kontakt- und Bodenschatten direkt unter dem Produkt
 * - Kontrastreiche Milchglas-Plakette (90% Weiß, Anthrazit #0F172A, Menge & MHD-Balken) sauber unter der Vorderkante
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShelfProductItem(
    item: FridgeItem,
    index: Int = 0,
    viewModel: FridgeViewModel,
    zoneType: StorageZoneType = StorageZoneType.FRIDGE,
    onEdit: () -> Unit,
    onLongClick: () -> Unit
) {
    val daysLeft = remember(item.expiryDate) {
        item.expiryDate?.let {
            TimeUnit.MILLISECONDS.toDays(it - System.currentTimeMillis()).toInt()
        }
    }

    val statusColor = when {
        daysLeft == null -> Color(0xFF475569)
        daysLeft < 0 -> Color(0xFFDC2626)
        daysLeft <= 3 -> Color(0xFFEA580C)
        else -> Color(0xFF16A34A)
    }

    val mhdProgress = when {
        daysLeft == null -> 0.5f
        daysLeft < 0 -> 0.14f
        daysLeft <= 3 -> 0.38f
        daysLeft <= 7 -> 0.68f
        else -> 1f
    }

    val isPantry = zoneType == StorageZoneType.PANTRY
    val shadowCenterColor = if (isPantry) Color(0x5A3E2723) else Color(0x521E3A5F)
    val shadowMidColor = if (isPantry) Color(0x243E2723) else Color(0x201E3A5F)
    val plaqueBorderColor = if (isPantry) PantryPlaqueBorder else Color(0xFFBAE6FD)

    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        delay((index * 35L).coerceAtMost(210L))
        isVisible = true
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(300)) +
            scaleIn(initialScale = 0.88f, animationSpec = tween(300, easing = FastOutSlowInEasing)) +
            slideInVertically(initialOffsetY = { 16 }, animationSpec = tween(300, easing = FastOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(220)) +
            scaleOut(targetScale = 0.3f, animationSpec = tween(220, easing = FastOutLinearInEasing))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(104.dp)
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    onClick = onEdit,
                    onLongClick = onLongClick
                )
        ) {
            val fallback3dRes = remember(item.name, item.category) {
                getCategory3DDrawableRes(item.name, item.category)
            }

            // Produkt-Zone (y = 0..76dp): Icon sitzt mit Unterkante direkt auf dem 3D-Regalboden (y = 48..76dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                // Weicher, ovaler Kontakt- und Bodenschatten direkt auf der Regaloberseite
                Canvas(
                    modifier = Modifier
                        .width(66.dp)
                        .height(14.dp)
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                ) {
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                shadowCenterColor,
                                shadowMidColor,
                                Color.Transparent
                            ),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = (size.width * 0.52f).coerceAtLeast(1f)
                        ),
                        topLeft = Offset.Zero,
                        size = size
                    )
                }

                // Freigestelltes 3D-Produkt, geerdet auf dem Kontakt-Schatten
                val fallback3dPainter = com.example.myapplication.ProductImageResolver.rememberProduct3DPainter(
                    productName = item.name,
                    category = item.category
                )
                Box(
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .size(66.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    coil.compose.AsyncImage(
                        model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                            .data(item.imageUrl?.takeIf { it.isNotBlank() })
                            .crossfade(true)
                            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                            .build(),
                        contentDescription = item.name,
                        fallback = fallback3dPainter,
                        error = fallback3dPainter,
                        placeholder = fallback3dPainter,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )

                    // Frische-Punkt dezent oben links
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(2.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                }
            }

            // Platzhalter für die durchgängige 3D-Regal-Vorderkante (damit das Glas-/Holzbrett sichtbar bleibt)
            Spacer(Modifier.height(12.dp))

            // Kontrastreiche Milchglas-Plakette unterhalb der Vorderkante (Name, Menge & MHD-Balken)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, plaqueBorderColor),
                shadowElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${item.quantity} ${item.unit}",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF334155),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = when {
                                daysLeft == null -> "–"
                                daysLeft < 0 -> "Abgel."
                                daysLeft == 0 -> "Heute"
                                else -> "$daysLeft T."
                            },
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            maxLines = 1
                        )
                    }

                    // Kompakter MHD-Frische-Balken
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0xFFE2E8F0))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(mhdProgress)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(statusColor)
                        )
                    }
                }
            }
        }
    }
}
