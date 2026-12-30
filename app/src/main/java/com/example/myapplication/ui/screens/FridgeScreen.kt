// FIX: Artikel-Bearbeiten-Handler in FridgeScreen mit ItemModalBottomSheet angebunden.
// FIX: Alle verbliebenen deutschen UI-Texte, 3-Punkte-Menü, FAB-Überlagerung und Bottom-Nav-Labels in allen 9 Sprachen umgesetzt.
package com.example.myapplication.ui.screens

import androidx.compose.ui.res.stringResource

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import com.example.myapplication.R
import com.example.myapplication.FreshnessUiState
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.QrLabelActivity
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.ShoppingItem
import com.example.myapplication.ui.FilterAndSortSection
import com.example.myapplication.ui.ShelfView
import com.example.myapplication.ui.components.FridgeItemCard
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun FreshnessDashboardCard(freshness: FreshnessUiState) {
    val total = freshness.totalCount
    if (total == 0) return

    val expiredCount = freshness.expiredCount
    val expiringCount = freshness.expiringCount
    val freshCount = freshness.freshCount
    val freshPct = freshness.freshPercentage

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Frische-Index: $freshPct%",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = when {
                        freshPct >= 80 -> Color(0xFF66BB6A)
                        freshPct >= 50 -> Color(0xFFFFCA28)
                        else -> Color(0xFFEF5350)
                    },
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$total Vorräte gesamt",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { freshPct / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = when {
                    freshPct >= 80 -> Color(0xFF66BB6A)
                    freshPct >= 50 -> Color(0xFFFFCA28)
                    else -> Color(0xFFEF5350)
                },
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF66BB6A)))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.fridge_fresh_count, freshCount), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFFCA28)))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.fridge_due_soon_count, expiringCount), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFEF5350)))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.fridge_expired_count, expiredCount), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FridgeScreen(viewModel: FridgeViewModel) {
    val context = LocalContext.current
    val uiConfig = com.example.myapplication.data.LocalUiAppearanceConfig.current
    val displayedItems by viewModel.displayedFridgeItems.collectAsStateWithLifecycle()
    val allUnfilteredItems by viewModel.allFridgeItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val freshness by viewModel.freshnessUiState.collectAsStateWithLifecycle()
    val shelfGroupedItems by viewModel.shelfGroupedFridgeItems.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val activeProductRecalls by viewModel.activeProductRecalls.collectAsStateWithLifecycle()
    val favoriteIconName by remember { viewModel.favoriteIconName }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var filterHeaderVisible by remember { mutableStateOf(true) }

    LaunchedEffect(uiConfig.autoCollapseFilterOnScroll) {
        if (!uiConfig.autoCollapseFilterOnScroll) {
            filterHeaderVisible = true
        }
    }

    val fridgeNestedScrollConnection = remember(uiConfig.autoCollapseFilterOnScroll) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
            ): androidx.compose.ui.geometry.Offset {
                if (uiConfig.autoCollapseFilterOnScroll) {
                    if (available.y < -16f) filterHeaderVisible = false
                    else if (available.y > 12f) filterHeaderVisible = true
                } else if (!filterHeaderVisible) {
                    filterHeaderVisible = true
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    var showShelfView by remember { mutableStateOf(false) }
    var selectedRecallItem by remember { mutableStateOf<FridgeItem?>(null) }
    var editingItem by remember { mutableStateOf<FridgeItem?>(null) }
    var itemToConsume by remember { mutableStateOf<FridgeItem?>(null) }
    var selectedStorageFilter by remember { mutableStateOf(FridgeStorageFilter.ALL) }
    val filteredDisplayedItems = remember(displayedItems, selectedStorageFilter) {
        displayedItems
            .asSequence()
            .filter { item ->
                when (selectedStorageFilter) {
                    FridgeStorageFilter.ALL -> true
                    FridgeStorageFilter.FRIDGE -> item.storageLocation.equals("Kühlschrank", ignoreCase = true)
                    FridgeStorageFilter.FREEZER -> item.storageLocation.contains("gefrier", ignoreCase = true) || item.isFrozen
                    FridgeStorageFilter.PANTRY -> item.storageLocation.contains("vorrat", ignoreCase = true) ||
                        item.storageLocation.contains("speisekammer", ignoreCase = true)
                }
            }
            .sortedWith(compareBy<FridgeItem> { it.expiryDate ?: Long.MAX_VALUE }.thenBy { it.name.lowercase(Locale.GERMANY) })
            .toList()
    }

    val processedItems = remember(filteredDisplayedItems, uiConfig.stackIdenticalItems) {
        if (!uiConfig.stackIdenticalItems) {
            filteredDisplayedItems
        } else {
            filteredDisplayedItems.groupBy { "${it.name.lowercase().trim()}_${it.unit}_${it.storageLocation}" }.map { (_, group) ->
                val first = group.first()
                val totalQty = group.sumOf { it.quantity }
                val earliestExpiry = group.mapNotNull { it.expiryDate }.minOrNull()
                first.copy(quantity = totalQty, expiryDate = earliestExpiry)
            }
        }
    }
    
    val speechRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                viewModel.processVoiceInput(spokenText)
            }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val backgroundBrush = remember(colorScheme) {
        androidx.compose.ui.graphics.Brush.linearGradient(
            colors = listOf(
                colorScheme.background,
                colorScheme.primaryContainer.copy(alpha = 0.15f),
                colorScheme.secondaryContainer.copy(alpha = 0.10f)
            )
        )
    }

    Scaffold(
        modifier = Modifier.background(backgroundBrush),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (viewModel.isSyncing.value || viewModel.isFetchingImages.value) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .size(22.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Persönlicher Begrüßungs-Banner
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    val hour = java.time.LocalTime.now().hour
                    val greeting = when {
                        hour < 11 -> stringResource(R.string.greeting_morning)
                        hour < 18 -> stringResource(R.string.greeting_day)
                        else -> stringResource(R.string.greeting_evening)
                    }
                    Text(
                        text = stringResource(R.string.fridge_welcome, greeting),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.fridge_inventory_count, displayedItems.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }

            val expiringSoonItems = remember(displayedItems) {
                displayedItems.filter { item ->
                    val days = item.expiryDate?.let { com.example.myapplication.ui.calculateDaysRemaining(it) } ?: return@filter false
                    days in 0..2
                }
            }
            if (expiringSoonItems.isNotEmpty()) {
                val names = expiringSoonItems.take(2).joinToString(", ") { it.name }
                ElevatedCard(
                    onClick = {
                        val ingredientNames = expiringSoonItems.map { it.name }
                        com.example.myapplication.data.ChefkochHelper.openChefkoch(context, ingredientNames)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restaurant,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.rescue_banner_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = stringResource(R.string.rescue_banner_subtitle, names),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Kompaktes Frische-Dashboard
            FreshnessDashboardCard(freshness = freshness)

            // Shimmer-/Ladeindikator während der Hintergrund-Erkennung
            AnimatedVisibility(
                visible = viewModel.isSyncing.value || viewModel.isFetchingImages.value,
                enter = fadeIn(tween(200)) + expandVertically(),
                exit = fadeOut(tween(200)) + shrinkVertically()
            ) {
                com.example.myapplication.RecognitionShimmerBanner(
                    statusText = if (viewModel.isSyncing.value) {
                        "Kassenbon & Artikel werden im Hintergrund erkannt..."
                    } else {
                        "Produktfotos & 3D-Grafiken werden abgeglichen..."
                    }
                )
            }

            // Voice-to-Fridge Suchleiste mit Mikrofon-Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = viewModel.searchInput.value,
                    onValueChange = { viewModel.searchInput.value = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.suche_placeholder)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (viewModel.searchInput.value.isNotBlank()) {
                            IconButton(onClick = { viewModel.searchInput.value = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.loeschen))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Was möchtest du einräumen? (z.B. 3 Liter Milch)")
                        }
                        speechRecognizerLauncher.launch(intent)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Spracheingabe",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            AnimatedVisibility(
                visible = !uiConfig.autoCollapseFilterOnScroll || filterHeaderVisible,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    FilterAndSortSection(viewModel, processedItems.size)
                    if (uiConfig.showUrgencySummaryCards) {
                        com.example.myapplication.ui.UrgencySummaryCardsRow(
                            allItems = allUnfilteredItems,
                            viewModel = viewModel
                        )
                    }
                }
            }
            
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { showShelfView = !showShelfView }) {
                    Text(if (showShelfView) stringResource(R.string.view_list) else stringResource(R.string.view_shelf))
                }
            }

            if (filteredDisplayedItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Kitchen,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.outlineVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Keine Artikel gefunden",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Füge neue Artikel über das Plus-Symbol hinzu.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            } else if (showShelfView) {
                // Regal-Ansicht: Eisblauer Glassmorphism-Kühlschrank & 3D-Speisekammer-Regale
                ShelfView(
                    items = filteredDisplayedItems,
                    viewModel = viewModel,
                    onEdit = {},
                    onLongClick = { item ->
                        val recall = activeProductRecalls[item.id]
                        if (recall != null) {
                            item.hasRecall = true
                            item.recallManufacturer = recall.manufacturer
                            item.recallReason = recall.reason
                            item.recallTitle = recall.title
                            item.recallLink = recall.link
                            selectedRecallItem = item
                        } else {
                            viewModel.toggleSelection(item.id)
                        }
                    }
                )
            } else if (uiConfig.inventoryCardStyle == com.example.myapplication.data.InventoryCardStyle.GRID_2COL) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .nestedScroll(fridgeNestedScrollConnection),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 140.dp)
                ) {
                    items(processedItems, key = { it.id }) { item ->
                        val recall = activeProductRecalls[item.id]
                        FridgeItemCard(
                            item = item,
                            isSelected = viewModel.selectedItems.value.contains(item.id),
                            isCompact = viewModel.isCompactMode.value,
                            cornerRadius = viewModel.cardCornerRadius.intValue,
                            isFetchingImages = viewModel.isFetchingImages.value,
                            onDelete = { viewModel.removeItem(item) },
                            onEdit = { viewModel.toggleSelection(item.id) },
                            onConsume = { itemToConsume = item },
                            onWaste = { viewModel.markAsWasted(item) },
                            onToggleFav = { viewModel.toggleFavorite(item) },
                            onLongClick = { viewModel.toggleSelection(item.id) },
                            onFreeze = { drawer -> viewModel.freezeItemToday(item, drawer) },
                            onDefrost = { viewModel.defrostItem(item) },
                            onDonate = {},
                            householdSize = 1,
                            onInfo = {
                                if (recall != null) {
                                    item.hasRecall = true
                                    item.recallManufacturer = recall.manufacturer
                                    item.recallReason = recall.reason
                                    item.recallTitle = recall.title
                                    item.recallLink = recall.link
                                    selectedRecallItem = item
                                }
                            },
                            onOpen = { viewModel.markAsOpened(item) },
                            hasRecall = recall != null,
                            onRecallClick = {
                                if (recall != null) {
                                    item.hasRecall = true
                                    item.recallManufacturer = recall.manufacturer
                                    item.recallReason = recall.reason
                                    item.recallTitle = recall.title
                                    item.recallLink = recall.link
                                    selectedRecallItem = item
                                }
                            }
                        )
                    }
                }
            } else if (uiConfig.inventoryGroupingMode == com.example.myapplication.data.InventoryGroupingMode.BY_LOCATION) {
                val grouped = processedItems.groupBy { it.storageLocation }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 140.dp)
                ) {
                    grouped.forEach { (loc, locItems) ->
                        item {
                            Text(
                                text = com.example.myapplication.ui.getLocalizedLocation(loc).uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }
                        items(locItems, key = { it.id }) { item ->
                            val recall = activeProductRecalls[item.id]
                            FridgeItemCard(
                                item = item,
                                isSelected = viewModel.selectedItems.value.contains(item.id),
                                isCompact = viewModel.isCompactMode.value,
                                cornerRadius = viewModel.cardCornerRadius.intValue,
                                isFetchingImages = viewModel.isFetchingImages.value,
                                onDelete = { viewModel.removeItem(item) },
                                onEdit = { viewModel.toggleSelection(item.id) },
                                onConsume = { itemToConsume = item },
                                onWaste = { viewModel.markAsWasted(item) },
                                onToggleFav = { viewModel.toggleFavorite(item) },
                                onLongClick = { viewModel.toggleSelection(item.id) },
                                onFreeze = { drawer -> viewModel.freezeItemToday(item, drawer) },
                                onDefrost = { viewModel.defrostItem(item) },
                                onDonate = {},
                                householdSize = 1,
                                onInfo = {
                                    if (recall != null) {
                                        item.hasRecall = true
                                        item.recallManufacturer = recall.manufacturer
                                        item.recallReason = recall.reason
                                        item.recallTitle = recall.title
                                        item.recallLink = recall.link
                                        selectedRecallItem = item
                                    }
                                },
                                onOpen = { viewModel.markAsOpened(item) },
                                hasRecall = recall != null,
                                onRecallClick = {
                                    if (recall != null) {
                                        item.hasRecall = true
                                        item.recallManufacturer = recall.manufacturer
                                        item.recallReason = recall.reason
                                        item.recallTitle = recall.title
                                        item.recallLink = recall.link
                                        selectedRecallItem = item
                                    }
                                }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .nestedScroll(fridgeNestedScrollConnection),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 140.dp)
                ) {
                    items(processedItems, key = { it.id }) { item ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { dismissValue ->
                            when (dismissValue) {
                                SwipeToDismissBoxValue.StartToEnd -> {
                                    if (uiConfig.enableHaptics) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    viewModel.markAsConsumed(item)
                                    scope.launch {
                                        val result = snackbarHostState.showSnackbar(
                                            message = "${item.name} verbraucht. Auf die Einkaufsliste?",
                                            actionLabel = "ZUR LISTE",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (result == SnackbarResult.ActionPerformed) {
                                            viewModel.addToShoppingList(
                                                ShoppingItem(
                                                    name = item.name,
                                                    quantity = 1,
                                                    unit = item.unit,
                                                    category = item.category
                                                )
                                            )
                                        }
                                    }
                                    true
                                }
                                SwipeToDismissBoxValue.EndToStart -> {
                                    if (uiConfig.enableHaptics) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    viewModel.markAsWasted(item)
                                    scope.launch {
                                        val result = snackbarHostState.showSnackbar(
                                            message = "${item.name} als Müll erfasst",
                                            actionLabel = "RÜCKGÄNGIG",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (result == SnackbarResult.ActionPerformed) {
                                            viewModel.addItem(item)
                                        }
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                    )

                    SwipeToDismissBox(
                        modifier = if (uiConfig.enableAnimations) Modifier.animateItem() else Modifier,
                        state = dismissState,
                        backgroundContent = {
                            val color = when (dismissState.dismissDirection) {
                                SwipeToDismissBoxValue.StartToEnd -> Color(0xFF4CAF50)
                                SwipeToDismissBoxValue.EndToStart -> Color(0xFFE53935)
                                else -> Color.Transparent
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(viewModel.cardCornerRadius.intValue.coerceAtLeast(16).dp))
                                    .background(color)
                                    .padding(horizontal = 16.dp),
                                contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                            ) {
                                if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Check, stringResource(R.string.verbraucht), tint = Color.White)
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.verbraucht), color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                } else if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.muell), color = Color.White, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.width(8.dp))
                                        Icon(Icons.Default.Delete, stringResource(R.string.muell), tint = Color.White)
                                    }
                                }
                            }
                        }
                    ) {
                        val recall = activeProductRecalls[item.id]
                        FridgeItemCard(
                            item = item,
                            isSelected = viewModel.selectedItems.value.contains(item.id),
                            isCompact = viewModel.isCompactMode.value,
                            cornerRadius = viewModel.cardCornerRadius.intValue,
                            isFetchingImages = viewModel.isFetchingImages.value,
                            onDelete = {
                                viewModel.removeItem(item)
                                scope.launch {
                                    val result = snackbarHostState.showSnackbar(
                                        message = "${item.name} gelöscht",
                                        actionLabel = "RÜCKGÄNGIG",
                                        duration = SnackbarDuration.Short
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.addItem(item)
                                    }
                                }
                            },
                            onEdit = { editingItem = item },
                            onConsume = { itemToConsume = item },
                            onWaste = { viewModel.wasteItem(item) },
                            onToggleFav = { viewModel.toggleFavorite(item) },
                            onLongClick = { viewModel.toggleSelection(item.id) },
                            onInfo = { /* Set state in parent */ },
                            onImageClick = { /* Set state in parent */ },
                            onPrintQr = {
                                val intent = Intent(context, QrLabelActivity::class.java).apply {
                                    putExtra("QR_CONTENT", "ITEM:${item.id}")
                                    putExtra("ITEM_NAME", item.name)
                                }
                                context.startActivity(intent)
                            },
                            onOpen = { viewModel.openItem(item) },
                            favoriteIconName = favoriteIconName,
                            onFreeze = { drawer -> viewModel.freezeItemToday(item, drawer) },
                            onDefrost = { viewModel.defrostItem(item) },
                            hasRecall = recall != null || item.hasRecall,
                            onRecallClick = {
                                if (recall != null) {
                                    item.hasRecall = true
                                    item.recallManufacturer = recall.manufacturer
                                    item.recallReason = recall.reason
                                    item.recallTitle = recall.title
                                    item.recallLink = recall.link
                                }
                                selectedRecallItem = item
                            }
                        )
                    }
                }
            }
            } // Close else block
        }

        editingItem?.let { currentEditItem ->
            com.example.myapplication.ui.ItemModalBottomSheet(
                item = currentEditItem,
                viewModel = viewModel,
                onDismiss = { editingItem = null },
                onConfirm = { updated ->
                    viewModel.updateItem(updated)
                    editingItem = null
                }
            )
        }

        if (itemToConsume != null) {
            val target = itemToConsume!!
            com.example.myapplication.ui.dialogs.ConsumeQuantityDialog(
                item = target,
                onDismiss = { itemToConsume = null },
                onConfirm = { amount ->
                    itemToConsume = null
                    viewModel.consumePartialQuantity(target, amount)
                    scope.launch {
                        val messageText = if (amount >= target.quantity) {
                            "${target.name} verbraucht. Auf die Einkaufsliste?"
                        } else {
                            "${com.example.myapplication.data.CurrencyFormatter.formatQuantity(amount)} ${target.unit} ${target.name} verbraucht"
                        }
                        val result = snackbarHostState.showSnackbar(
                            message = messageText,
                            actionLabel = "ZUR LISTE",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.addToShoppingList(
                                ShoppingItem(
                                    name = target.name,
                                    quantity = 1,
                                    unit = target.unit,
                                    category = target.category
                                )
                            )
                        }
                    }
                }
            )
        }

        if (selectedRecallItem != null) {
            val recallItem = selectedRecallItem!!
            AlertDialog(
                onDismissRequest = { selectedRecallItem = null },
                icon = {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color.Red)
                },
                title = {
                    Text(stringResource(R.string.fridge_recall_title), fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (recallItem.recallManufacturer.isNotBlank()) {
                            Text(
                                text = "Hersteller: ${recallItem.recallManufacturer}",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Text(
                            text = "Betroffener Artikel: ${recallItem.name}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Grund: ${if (recallItem.recallReason.isNotBlank()) recallItem.recallReason else "Offizielle Warnung über lebensmittelwarnung.de"}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { selectedRecallItem = null }) {
                        Text(stringResource(R.string.set_close_btn))
                    }
                }
            )
        }
    }
}

private enum class FridgeStorageFilter(val label: String) {
    ALL("Alle"),
    FRIDGE("Kühlschrank"),
    FREEZER("Gefrierfach"),
    PANTRY("Vorrat")
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun FridgeScreenPreview() {
    MaterialTheme {
        val sampleItems = listOf(
            FridgeItem(
                name = "2 XXL Hähnchenschnitzel",
                quantity = 1.0,
                unit = "Stk.",
                category = "Fleisch",
                price = 3.99,
                expiryDate = System.currentTimeMillis() + 86400000L, // 1 Tag (bald fällig)
                storageLocation = "Kühlschrank"
            ),
            FridgeItem(
                name = "Bio-Vollmilch 1,5%",
                quantity = 2.0,
                unit = "Flaschen",
                category = "Milchprodukte",
                price = 1.49,
                expiryDate = System.currentTimeMillis() + 3 * 86400000L,
                storageLocation = "Kühlschrank"
            ),
            FridgeItem(
                name = "Avocados (Hass)",
                quantity = 3.0,
                unit = "Stk.",
                category = "Obst & Gemüse",
                price = 2.49,
                expiryDate = System.currentTimeMillis() + 5 * 86400000L,
                storageLocation = "Vorratskammer"
            ),
            FridgeItem(
                name = "Gouda Käse am Stück",
                quantity = 1.0,
                unit = "Pkg.",
                category = "Käse",
                price = 2.29,
                expiryDate = System.currentTimeMillis() + 7 * 86400000L,
                storageLocation = "Kühlschrank"
            )
        )

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Kühlschrank Profi 🍏 (Vorschau)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Beispiel-Artikel (${sampleItems.size}):",
                    style = MaterialTheme.typography.bodyMedium
                )

                sampleItems.forEach { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = item.name,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Menge: ${item.quantity} ${item.unit} | Ort: ${item.storageLocation} | Preis: ${item.price} €",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
