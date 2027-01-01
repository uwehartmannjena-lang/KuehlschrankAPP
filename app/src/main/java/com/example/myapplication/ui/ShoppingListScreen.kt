// FIX: Lokalisierte Anzeige, bestehende Datenwerte beibehalten.
// FIX: Supermarkt-Tour-Kopfbereich komprimiert, Kassensturz-Text "im Wagen" / "Wagen:" zweizeilig getrennt und Einheiten über getLocalizedUnit ("Packung") normalisiert.
// FIX: Einkaufsliste-Layout repariert (LazyColumn mit weight(1f) direkt unter Eingabefeld, Budget-/Smart-Stock-Karten scrollbar integriert) und EditShoppingItemDialog-States per remember(item.id) abgesichert.
// FIX: Alle verbliebenen deutschen UI-Texte, 3-Punkte-Menü, FAB-Überlagerung und Bottom-Nav-Labels in allen 9 Sprachen umgesetzt.
package com.example.myapplication.ui

import androidx.compose.ui.res.stringResource

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import com.example.myapplication.data.CurrencyFormatter
import com.example.myapplication.data.PurchaseHistoryEntry
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.R
import com.example.myapplication.ShoppingListViewModel
import com.example.myapplication.data.CategoryDetector
import com.example.myapplication.data.FoodCategory
import com.example.myapplication.data.ShoppingItem
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListScreen(
    viewModel: ShoppingListViewModel = viewModel()
) {
    val haptic = LocalHapticFeedback.current
    val items by viewModel.shoppingItems.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var newItemName by remember { mutableStateOf("") }
    // FIX: Duplikat-Warnung ('Hast du schon!') auf der Einkaufsliste und Startbildschirm-Widget für MHD & Einkäufe integriert.
    val duplicateHint by viewModel.duplicateWarningHint.collectAsState()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Schnelleingabe mit Hinzufügen-Button
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newItemName,
                            onValueChange = {
                                newItemName = it
                                viewModel.checkDuplicateAsync(it)
                            },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.shop_add_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                if (newItemName.isNotBlank()) {
                                    viewModel.addItem(newItemName.trim())
                                    newItemName = ""
                                    viewModel.checkDuplicateAsync("")
                                }
                            })
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (newItemName.isNotBlank()) {
                                    viewModel.addItem(newItemName.trim())
                                    newItemName = ""
                                    viewModel.checkDuplicateAsync("")
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = stringResource(R.string.hinzufuegen),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    duplicateHint?.let { hint ->
                        DuplicateStockHintBanner(
                            hint = hint,
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Liste oder freundlicher Empty State
            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(96.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCart,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.shop_leere_hinweis),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.fr_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                val groupedByAisle = remember(items) {
                    items.groupBy { CategoryDetector.detectCategory(it.name) }
                        .toSortedMap(compareBy<FoodCategory> { it.aisleOrder })
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 140.dp)
                ) {
                    groupedByAisle.forEach { (category, categoryItems) ->
                        item(key = "header_${category.name}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = category.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = category.displayName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                androidx.compose.material3.HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                )
                            }
                        }

                        items(categoryItems, key = { it.id }) { item ->
                            var isChecked by remember { mutableStateOf(false) }

                            ElevatedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.elevatedCardColors(
                                    containerColor = if (isChecked) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.surface
                                ),
                                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (checked) {
                                                isChecked = true
                                                viewModel.onItemChecked(item) { msg ->
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar(msg)
                                                    }
                                                }
                                            }
                                        }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None
                                            ),
                                            color = if (isChecked) MaterialTheme.colorScheme.onSurfaceVariant
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                        val cat = CategoryDetector.detectCategory(item.name)
                                        Text(
                                            text = "${item.quantity} ${getLocalizedUnit(item.unit)} • ${cat.displayName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { viewModel.updateQuantity(item, item.quantity - 1) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.RemoveCircleOutline,
                                                contentDescription = stringResource(R.string.fr_less),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Text(
                                            text = "${item.quantity}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        )
                                        IconButton(
                                            onClick = { viewModel.updateQuantity(item, item.quantity + 1) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.AddCircleOutline,
                                                contentDescription = stringResource(R.string.fr_more),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteItem(item) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = stringResource(R.string.loeschen),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Modernisierte Einkaufsliste für FoodRadar 🍏
 * Bietet:
 * 1. Intelligente Verknüpfung mit Kühlschrank & Vorrat ("Gekauft & Einräumen" Dialog)
 * 2. Supermarkt-Laufweg & Smarte Gruppierung nach Gang/Kategorie
 * 3. Moderner Supermarkt-Modus (Fokus-Ansicht mit haptischer Rückmeldung)
 * 4. Live-Kassensturz & Budget-Schätzung
 * 5. Schnelleingabe (Komma-getrennt) & WhatsApp-Teilen
 * 6. Modernes Compose Design (Mengen-Counter, Notizen, Dringlichkeits-Ampel)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListScreen(viewModel: FridgeViewModel, items: List<ShoppingItem>) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var newItemInput by remember { mutableStateOf("") }
    var isSupermarketMode by remember { mutableStateOf(false) }
    var showQuickInputDialog by remember { mutableStateOf(false) }
    var showCleanupMenu by remember { mutableStateOf(false) }

    val barcodeScanner = rememberBarcodeScanner { scanned ->
        newItemInput = scanned.productName
    }

    // State for Transfer-Dialog ("Gekauft & Einräumen")
    var itemToTransfer by remember { mutableStateOf<ShoppingItem?>(null) }
    
    // State for Edit-Item Dialog (Notizen, Preis, Dringlichkeit)
    var itemToEdit by remember { mutableStateOf<ShoppingItem?>(null) }

    var isCheckedSectionExpanded by remember { mutableStateOf(true) }

    // Collect predictive shopping list directly from the ViewModel
    val predictiveList by viewModel.predictiveShoppingList.collectAsState(initial = emptyList())
    
    // Collect consumed and low stock items for refill recommendations
    val consumedItems by viewModel.consumedItems.collectAsState(initial = emptyList())
    val allFridgeItems by viewModel.allFridgeItems.collectAsState(initial = emptyList())

    val refillSuggestions = remember(consumedItems, allFridgeItems, items, predictiveList) {
        // FIX: Locale.ROOT für interne Vergleiche/Deduplizierung
        val existingNames = items.map { it.name.lowercase(Locale.ROOT) }.toSet()
        val lowStockNames = allFridgeItems
            .filter { it.quantity <= it.minStock }
            .map { Pair(it.name, it.unit) }
        val consumedNames = consumedItems
            .take(15)
            .map { Pair(it.name, it.unit) }
        val predictiveNames = predictiveList
            .map { Pair(it.name, it.unit) }

        (predictiveNames + lowStockNames + consumedNames)
            .distinctBy { it.first.lowercase(Locale.ROOT) }
            .filter { !existingNames.contains(it.first.lowercase(Locale.ROOT)) }
            .take(12)
    }

    // Split checked vs unchecked
    val uncheckedItems = remember(items) { items.filter { !it.isChecked } }
    val checkedItems = remember(items) { items.filter { it.isChecked } }

    // Total price calculations
    val totalCost = remember(items) { items.sumOf { it.quantity * it.priceEstimate } }
    val openCost = remember(uncheckedItems) { uncheckedItems.sumOf { it.quantity * it.priceEstimate } }
    val inCartCost = remember(checkedItems) { checkedItems.sumOf { it.quantity * it.priceEstimate } }
    val missingPriceCount = remember(uncheckedItems) { uncheckedItems.count { it.priceEstimate <= 0.0 } }
    val monthYear = remember { SimpleDateFormat("yyyy-MM", Locale.GERMANY).format(Date()) }
    val monthlyBudget by viewModel.getBudget(monthYear).collectAsState(initial = null)

    // Group unchecked items by category sorted along supermarket aisle route
    val groupedUnchecked = remember(uncheckedItems) {
        uncheckedItems.groupBy { CategoryDetector.detectCategory(it.name) }
            .toSortedMap(compareBy<FoodCategory> { it.aisleOrder })
    }

    val speechRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                viewModel.parseSpeechInputToShoppingList(spokenText)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
        // --- 1. TOP HEADER & MODE SWITCHER ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            // Mode Switcher (Standard vs. Supermarkt-Modus)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isSupermarketMode,
                    onClick = { isSupermarketMode = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = Color(0xFFE8F5E9),
                        activeContentColor = Color(0xFF1B5E20)
                    ),
                    icon = {}
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Checklist,
                            contentDescription = stringResource(R.string.shortcut_shopping_short),
                            tint = if (!isSupermarketMode) Color(0xFF2E7D32) else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.shortcut_shopping_short),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (!isSupermarketMode) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                SegmentedButton(
                    selected = isSupermarketMode,
                    onClick = {
                        isSupermarketMode = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    icon = {}
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShoppingCart,
                            contentDescription = stringResource(R.string.shop_supermarket_tour),
                            tint = if (isSupermarketMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.shop_supermarket_tour),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!isSupermarketMode) {
                Spacer(Modifier.height(8.dp))

                // Quick Action Buttons (nur im Standard-Modus fixiert, damit Supermarkt-Tour maximalen Platz hat)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Mikrofon (Speech-to-Text)
                    IconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.fr_prompt))
                            }
                            speechRecognizerLauncher.launch(intent)
                        },
                        modifier = Modifier.background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape
                        )
                    ) {
                        Icon(Icons.Default.Mic, stringResource(R.string.fr_voice), tint = viewModel.themeColor.value)
                    }

                    // Schnelleingabe Button
                    IconButton(
                        onClick = { showQuickInputDialog = true },
                        modifier = Modifier.background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape
                        )
                    ) {
                        Icon(Icons.Default.Speed, stringResource(R.string.fr_quick), tint = viewModel.themeColor.value)
                    }

                    // Messenger Teilen
                    IconButton(
                        onClick = { viewModel.shareShoppingList(context, items) },
                        modifier = Modifier.background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape
                        )
                    ) {
                        Icon(Icons.Default.Share, stringResource(R.string.shop_teilen), tint = viewModel.themeColor.value)
                    }

                    // Options / Aufräumen Menu
                    Box {
                        IconButton(
                            onClick = { showCleanupMenu = true },
                            modifier = Modifier.background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                CircleShape
                            )
                        ) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.fr_opts))
                        }
                        DropdownMenu(
                            expanded = showCleanupMenu,
                            onDismissRequest = { showCleanupMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.shop_clean_up)) },
                                onClick = {
                                    viewModel.clearCheckedShoppingItems()
                                    showCleanupMenu = false
                                },
                                leadingIcon = { Icon(Icons.Outlined.DeleteSweep, null) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.shop_store_all_checked)) },
                                onClick = {
                                    viewModel.transferAllCheckedShoppingItemsToInventory()
                                    showCleanupMenu = false
                                },
                                leadingIcon = { Icon(Icons.Outlined.Archive, null) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.shop_copy_clipboard)) },
                                onClick = {
                                    viewModel.copyShoppingListToClipboard(context, items)
                                    showCleanupMenu = false
                                },
                                leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) }
                            )
                        }
                    }
                }
            }
        }

        // --- 2. INPUT FIELD (Pinned cleanly above list in standard mode) ---
        if (!isSupermarketMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newItemInput,
                    onValueChange = { newItemInput = it },
                    label = { Text(stringResource(R.string.shop_add_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (newItemInput.isNotBlank()) {
                            val currentBarcode = barcodeScanner.lastScannedBarcode
                            if (!currentBarcode.isNullOrBlank()) {
                                barcodeScanner.saveLearnedMapping(
                                    barcode = currentBarcode,
                                    finalName = newItemInput.trim()
                                )
                            }
                            viewModel.addQuickInputShoppingItems(newItemInput)
                            newItemInput = ""
                        }
                    }),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BarcodeScannerIconButton(controller = barcodeScanner)
                            if (newItemInput.isNotBlank()) {
                                IconButton(onClick = { newItemInput = "" }) {
                                    Icon(Icons.Default.Close, stringResource(R.string.loeschen))
                                }
                            }
                        }
                    }
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (newItemInput.isNotBlank()) {
                            val currentBarcode = barcodeScanner.lastScannedBarcode
                            if (!currentBarcode.isNullOrBlank()) {
                                barcodeScanner.saveLearnedMapping(
                                    barcode = currentBarcode,
                                    finalName = newItemInput.trim()
                                )
                            }
                            viewModel.addQuickInputShoppingItems(newItemInput)
                            newItemInput = ""
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Icon(Icons.Default.Add, stringResource(R.string.hinzufuegen))
                }
            }
            // FIX: Duplikat-Warnung ('Hast du schon!') auf der Einkaufsliste asynchron auf Dispatchers.IO prüfen
            var mainDuplicateHint by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(newItemInput, allFridgeItems) {
                val query = newItemInput.trim()
                if (query.length < 2) {
                    mainDuplicateHint = null
                } else {
                    mainDuplicateHint = try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.example.myapplication.ShoppingListViewModel.buildDuplicateHint(query, allFridgeItems)
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            mainDuplicateHint?.let { hint ->
                Spacer(Modifier.height(6.dp))
                DuplicateStockHintBanner(hint = hint)
            }
            Spacer(Modifier.height(8.dp))
        }

        // --- 3. SCROLLABLE SHOPPING LIST MAIN CONTENT (Always visible & scrollable below input) ---
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 140.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (isSupermarketMode) {
                item(key = "live_budget_supermarket") {
                    LiveBudgetCard(
                        totalCost = totalCost,
                        openCost = openCost,
                        inCartCost = inCartCost,
                        checkedCount = checkedItems.size,
                        totalCount = items.size,
                        shoppingLimit = monthlyBudget?.limit,
                        missingPriceCount = missingPriceCount,
                        isSupermarketMode = isSupermarketMode,
                        themeColor = viewModel.themeColor.value
                    )
                }
            }

            if (items.isEmpty()) {
                item(key = "empty_shopping_list") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Premium3DIcon(
                                R.drawable.ic_nav_einkauf,
                                isSelected = false,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                stringResource(R.string.shop_leere_hinweis),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.fr_refill),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // A) UNCHECKED ITEMS GROUPED BY AISLE/CATEGORY
                var stationIndex = 1
                groupedUnchecked.forEach { (category, categoryItems) ->
                    val currentStation = stationIndex++
                    item(key = "header_${category.name}") {
                        AisleCategoryHeader(
                            category = category,
                            stationNumber = currentStation,
                            totalStations = groupedUnchecked.size,
                            itemCount = categoryItems.size,
                            themeColor = viewModel.themeColor.value
                        )
                    }

                    items(categoryItems, key = { it.id }) { item ->
                        Box(modifier = Modifier.animateItem()) {
                            ModernShoppingItemCard(
                                item = item,
                                viewModel = viewModel,
                                isSupermarketMode = isSupermarketMode,
                                onToggle = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!item.isChecked) {
                                        // When checking off, trigger "Gekauft & Einräumen" dialog prompt
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        itemToTransfer = item
                                    } else {
                                        viewModel.toggleShoppingItem(item)
                                    }
                                },
                                onEdit = { itemToEdit = item }
                            )
                        }
                    }
                }

                // B) CHECKED / COMPLETED ITEMS SECTION (COLLAPSIBLE)
                if (checkedItems.isNotEmpty()) {
                    item(key = "checked_header") {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { isCheckedSectionExpanded = !isCheckedSectionExpanded }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (isCheckedSectionExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                    null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.shop_in_cart_fmt_count, checkedItems.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { viewModel.clearCheckedShoppingItems() }) {
                                    // FIX: Zeilenumbruch-Schutz ergänzt
                                    Text(stringResource(R.string.shop_cleanup_btn), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    if (isCheckedSectionExpanded) {
                        items(checkedItems, key = { it.id }) { item ->
                            Box(modifier = Modifier.animateItem()) {
                                ModernShoppingItemCard(
                                    item = item,
                                    viewModel = viewModel,
                                    isSupermarketMode = isSupermarketMode,
                                    onToggle = { viewModel.toggleShoppingItem(item) },
                                    onEdit = { itemToEdit = item }
                                )
                            }
                        }
                    }
                }
            }

            // C) LIVE-KASSENSTURZ & BUDGET CARD (Scrollable inside LazyColumn in standard mode)
            if (!isSupermarketMode) {
                item(key = "live_budget_standard") {
                    Spacer(Modifier.height(4.dp))
                    LiveBudgetCard(
                        totalCost = totalCost,
                        openCost = openCost,
                        inCartCost = inCartCost,
                        checkedCount = checkedItems.size,
                        totalCount = items.size,
                        shoppingLimit = monthlyBudget?.limit,
                        missingPriceCount = missingPriceCount,
                        isSupermarketMode = isSupermarketMode,
                        themeColor = viewModel.themeColor.value
                    )
                }
            }

            // D) INTELLIGENTE NACHKAUF-VORSCHLÄGE (SMART STOCK)
            if (!isSupermarketMode && refillSuggestions.isNotEmpty()) {
                item(key = "smart_stock_suggestions") {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = viewModel.themeColor.value,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.shop_smart_stock),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = viewModel.themeColor.value
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(refillSuggestions) { (suggestName, suggestUnit) ->
                                SuggestionChip(
                                    onClick = {
                                        viewModel.addToShoppingList(ShoppingItem(name = suggestName, quantity = 1, unit = suggestUnit))
                                    },
                                    label = {
                                        Text(
                                            suggestName,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    icon = { Icon(Icons.Default.Add, null, modifier = Modifier.size(14.dp)) },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") { Spacer(Modifier.height(80.dp)) }
        }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }

    // --- DIALOGS ---

    // 1. "Gekauft & Einräumen" Transfer Dialog
    itemToTransfer?.let { item ->
        TransferToInventoryDialog(
            item = item,
            onDismiss = { itemToTransfer = null },
            onTransfer = { location, customDays ->
                viewModel.transferShoppingItemToInventory(item, location, customDays)
                itemToTransfer = null
            },
            onJustCheckOff = {
                viewModel.setShoppingItemChecked(item, checked = true)
                itemToTransfer = null
                coroutineScope.launch {
                    if (snackbarHostState.showSnackbar(
                            message = context.getString(R.string.fr_checked, item.name),
                            actionLabel = context.getString(R.string.freeze_undo)
                        ) == SnackbarResult.ActionPerformed
                    ) {
                        viewModel.setShoppingItemChecked(item, checked = false)
                    }
                }
            }
        )
    }

    // 2. Edit Item Dialog (Notes, Price, Urgency)
    itemToEdit?.let { item ->
        EditShoppingItemDialog(
            item = item,
            viewModel = viewModel,
            onDismiss = { itemToEdit = null }
        )
    }

    // 3. Quick Input Dialog (Comma separated / WhatsApp style)
    if (showQuickInputDialog) {
        QuickInputDialog(
            onDismiss = { showQuickInputDialog = false },
            onConfirm = { text ->
                viewModel.addQuickInputShoppingItems(text)
                showQuickInputDialog = false
            }
        )
    }
}

// --- SUB-COMPONENTS ---

@Composable
fun LiveBudgetCard(
    totalCost: Double,
    openCost: Double,
    inCartCost: Double,
    checkedCount: Int,
    totalCount: Int,
    shoppingLimit: Double?,
    missingPriceCount: Int,
    isSupermarketMode: Boolean,
    themeColor: Color
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isSupermarketMode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Default.Calculate,
                        contentDescription = null,
                        tint = if (isSupermarketMode) MaterialTheme.colorScheme.primary else themeColor
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isSupermarketMode) stringResource(R.string.shop_checkout_title) else stringResource(R.string.shop_estimated_value),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (totalCost > 0) {
                    Text(
                        stringResource(R.string.fr_approx, totalCost),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSupermarketMode) MaterialTheme.colorScheme.primary else themeColor,
                        maxLines = 1,
                        softWrap = false
                    )
                } else {
                    Text(
                        stringResource(R.string.shop_no_prices),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (totalCount > 0) {
                Spacer(Modifier.height(8.dp))
                val progress = (checkedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (isSupermarketMode) MaterialTheme.colorScheme.primary else themeColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.shop_items_in_cart_fmt, checkedCount, totalCount, (progress * 100).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (isSupermarketMode && totalCost > 0) {
                        Text(
                            text = stringResource(R.string.fr_cart, inCartCost, openCost),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (shoppingLimit != null && shoppingLimit > 0.0) {
                    val remaining = shoppingLimit - totalCost
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (remaining >= 0.0) {
                            stringResource(R.string.fr_left, remaining)
                        } else {
                            stringResource(R.string.fr_over, -remaining)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (remaining >= 0.0) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
                    )
                }

                if (missingPriceCount > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.shop_items_without_price_fmt, missingPriceCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun AisleCategoryHeader(
    category: FoodCategory,
    stationNumber: Int,
    totalStations: Int,
    itemCount: Int,
    themeColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = themeColor.copy(alpha = 0.15f),
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(category.icon, null, tint = themeColor, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    category.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = themeColor
                )
                Text(
                    stringResource(R.string.fr_station, stationNumber, totalStations),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Badge(containerColor = themeColor.copy(alpha = 0.2f), contentColor = themeColor) {
            Text("$itemCount", modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        }
    }
}

@Composable
fun ModernShoppingItemCard(
    item: ShoppingItem,
    viewModel: FridgeViewModel,
    isSupermarketMode: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit
) {
    val config = com.example.myapplication.data.LocalUiAppearanceConfig.current
    val shape = RoundedCornerShape(config.cardCornerRadiusDp.coerceAtLeast(8).dp)
    val urgencyColor = when (item.urgency) {
        "URGENT" -> Color(0xFFE53935) // Red
        "STOCK" -> Color(0xFF757575)  // Gray
        else -> Color.Transparent
    }

    var latestHistory by remember(item.name) { mutableStateOf<PurchaseHistoryEntry?>(null) }
    LaunchedEffect(item.name) {
        try {
            latestHistory = viewModel.getLatestPurchaseHistory(item.name)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("ShoppingList", "Kaufverlauf nicht verfügbar: ${e.javaClass.simpleName}")
        }
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clip(shape)
            .then(
                if (urgencyColor != Color.Transparent && !item.isChecked) {
                    Modifier.border(1.5.dp, urgencyColor.copy(alpha = 0.7f), shape)
                } else Modifier
            ),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (item.isChecked) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = config.cardOpacity * 0.5f) else MaterialTheme.colorScheme.surface.copy(alpha = config.cardOpacity)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(if (isSupermarketMode) 16.dp else 12.dp)
        ) {
            // Line 1: Checkbox + full article name + favorite icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = item.isChecked,
                        onCheckedChange = { onToggle() },
                        modifier = if (isSupermarketMode) Modifier.size(28.dp) else Modifier
                    )
                    Spacer(Modifier.width(8.dp))
                    if (item.urgency == "URGENT" && !item.isChecked) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        item.name,
                        style = if (isSupermarketMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                        fontWeight = if (item.isChecked) FontWeight.Normal else if (config.highContrastText) FontWeight.ExtraBold else FontWeight.Bold,
                        textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (item.isChecked) {
                    IconButton(
                        onClick = { viewModel.removeFromShoppingList(item) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.loeschen),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = { viewModel.toggleShoppingItemFavorite(item) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = getFavoriteIconVector(viewModel.favoriteIconName.value),
                            contentDescription = if (item.isFavorite) stringResource(R.string.fr_remove) else stringResource(R.string.fr_fav),
                            tint = if (item.isFavorite) viewModel.favoriteIconColor.value else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            latestHistory?.let { history ->
                if (history.price > 0 && !history.storeName.isBlank()) {
                    Text(
                        text = stringResource(R.string.shop_last_price_fmt, CurrencyFormatter.formatPrice(history.price), history.storeName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }

            // Line 2: Notes & price left, compact quantity stepper & edit icon right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Spacer(Modifier.width(if (isSupermarketMode) 36.dp else 32.dp))

                    if (item.quantity > 1 || item.unit != "Stk.") {
                        Text(
                            "${item.quantity} ${getLocalizedUnit(item.unit)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (!item.note.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                item.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (item.priceEstimate > 0) {
                        Text(
                            stringResource(R.string.fr_approx, item.priceEstimate * item.quantity),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (!isSupermarketMode && !item.isChecked) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.updateShoppingItemQuantity(item, item.quantity - 1) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.RemoveCircleOutline, stringResource(R.string.fr_less), modifier = Modifier.size(18.dp))
                        }

                        Text(
                            "${item.quantity}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )

                        IconButton(
                            onClick = { viewModel.updateShoppingItemQuantity(item, item.quantity + 1) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.AddCircleOutline, stringResource(R.string.fr_more), modifier = Modifier.size(18.dp))
                        }

                        IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Edit, stringResource(R.string.bearbeiten), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else if (isSupermarketMode && !item.isChecked) {
                    IconButton(onClick = onToggle) {
                        Icon(Icons.Default.ShoppingCart, stringResource(R.string.fr_bought), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

// --- DIALOG COMPOSABLES ---

@Composable
fun TransferToInventoryDialog(
    item: ShoppingItem,
    onDismiss: () -> Unit,
    onTransfer: (targetLocation: String, customExpiryDays: Int?) -> Unit,
    onJustCheckOff: () -> Unit
) {
    var selectedLocation by remember { mutableStateOf("Kühlschrank") }
    val detectedCategory = remember(item.name) { CategoryDetector.detectCategory(item.name) }
    var expiryDays by remember { mutableStateOf(detectedCategory.expiryDays) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.shop_bought_dialog_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.fr_store, item.name, item.quantity, getLocalizedUnit(item.unit)),
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(Modifier.height(12.dp))

                Text(stringResource(R.string.shop_select_location), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Kühlschrank" to R.string.kuehlschrank, "Gefrierfach" to R.string.gefrierfach,
                        "Vorratskammer" to R.string.vorratskammer).forEach { (loc, labelId) ->
                        FilterChip(
                            selected = selectedLocation == loc,
                            onClick = { selectedLocation = loc },
                            label = { Text(stringResource(labelId), style = MaterialTheme.typography.bodySmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.fr_life),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.fr_days, expiryDays, detectedCategory.displayName),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onTransfer(selectedLocation, expiryDays) },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Archive, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                // FIX: Zeilenumbruch-Schutz ergänzt
                Text(stringResource(R.string.shop_store_in_pantry), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onJustCheckOff,
                shape = RoundedCornerShape(12.dp)
            ) {
                // FIX: Zeilenumbruch-Schutz ergänzt
                Text(stringResource(R.string.shop_just_check), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    )
}

@Composable
fun EditShoppingItemDialog(
    item: ShoppingItem,
    viewModel: FridgeViewModel,
    onDismiss: () -> Unit
) {
    var noteInput by remember(item.id) { mutableStateOf(item.note ?: "") }
    var priceInput by remember(item.id) { mutableStateOf(if (item.priceEstimate > 0) String.format(Locale.US, "%.2f", item.priceEstimate) else "") }
    var selectedUrgency by remember(item.id) { mutableStateOf(item.urgency) }

    LaunchedEffect(item) {
        noteInput = item.note ?: ""
        priceInput = if (item.priceEstimate > 0) String.format(Locale.US, "%.2f", item.priceEstimate) else ""
        selectedUrgency = item.urgency
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shop_edit_item_title, item.name), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Notiz
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text(stringResource(R.string.shop_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Geschätzter Einzelpreis
                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { priceInput = it },
                    label = { Text(stringResource(R.string.shop_estimated_price_label) + " (€)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Dringlichkeit (Urgency Traffic Light)
                Text(stringResource(R.string.shop_urgency_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = selectedUrgency == "URGENT",
                        onClick = { selectedUrgency = "URGENT" },
                        leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFE53935))) },
                        label = { Text(stringResource(R.string.shop_urgency_high)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedUrgency == "NORMAL",
                        onClick = { selectedUrgency = "NORMAL" },
                        leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFB8C00))) },
                        label = { Text(stringResource(R.string.shop_urgency_normal)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedUrgency == "STOCK",
                        onClick = { selectedUrgency = "STOCK" },
                        leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF757575))) },
                        label = { Text(stringResource(R.string.shop_urgency_stock)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val price = priceInput.replace(',', '.').toDoubleOrNull() ?: 0.0
                    viewModel.updateShoppingItemNote(item, noteInput)
                    viewModel.updateShoppingItemPrice(item, price)
                    viewModel.updateShoppingItemUrgency(item, selectedUrgency)
                    onDismiss()
                }
            ) {
                // FIX: Zeilenumbruch-Schutz ergänzt
                Text(stringResource(R.string.speichern), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                // FIX: Zeilenumbruch-Schutz ergänzt
                Text(stringResource(R.string.abbrechen), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    )
}

@Composable
fun QuickInputDialog(
    onDismiss: () -> Unit,
    onConfirm: (text: String) -> Unit
) {
    var inputText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Speed, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.shop_quick_input_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.fr_multi),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(stringResource(R.string.shop_quick_input_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (inputText.isNotBlank()) {
                        onConfirm(inputText)
                    }
                },
                enabled = inputText.isNotBlank()
            ) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.shop_add_all))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.abbrechen))
            }
        }
    )
}

// FIX: Duplikat-Warnung ('Hast du schon!') auf der Einkaufsliste und Startbildschirm-Widget für MHD & Einkäufe integriert.
@Composable
private fun DuplicateStockHintBanner(
    hint: String,
    modifier: Modifier = Modifier
) {
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun Premium3DIcon(resId: Int, isSelected: Boolean, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(id = resId),
        contentDescription = null,
        modifier = modifier,
        tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    )
}
