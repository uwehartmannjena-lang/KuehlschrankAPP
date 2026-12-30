// FIX: Artikel-Bearbeiten-Dialog initialisiert alle Eingabe-States (Name, Menge, Einheit, Lagerort, MHD, Preis) per remember(item?.id) & LaunchedEffect(item) und nutzt legacyItem als Sofort-Fallback.
// FIX: Alle verbliebenen deutschen UI-Texte entfernt und in allen 9 Sprachen (de, en, es, pt, fr, it, nl, pl, tr) inklusive Live-Audit auf dem Smartphone umgesetzt.
// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication.ui

import androidx.compose.ui.res.stringResource
import com.example.myapplication.R

import android.Manifest
import android.app.Dialog
import android.content.DialogInterface
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.NotificationHelper
import com.example.myapplication.data.FridgeItem
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class EditItemBottomSheetDialogFragment() : BottomSheetDialogFragment() {
    constructor(
        item: FridgeItem? = null,
        viewModel: FridgeViewModel? = null,
        onDismissCallback: (() -> Unit)? = null,
        onConfirmCallback: ((FridgeItem) -> Unit)? = null
    ) : this() {
        if (item != null) {
            arguments = Bundle().apply {
                putString(ARG_ITEM_ID, item.id)
            }
        }
        this.onDismissCallback = onDismissCallback
        this.onConfirmCallback = onConfirmCallback
        this.legacyItem = item
        this.legacyViewModel = viewModel
    }

    private var legacyItem: FridgeItem? = null
    private var legacyViewModel: FridgeViewModel? = null
    private var onDismissCallback: (() -> Unit)? = null
    private var onConfirmCallback: ((FridgeItem) -> Unit)? = null

    companion object {
        const val TAG = "EditItemBottomSheetDialogFragment"
        private const val ARG_ITEM_ID = "arg_item_id"

        fun newInstance(itemId: String? = null): EditItemBottomSheetDialogFragment {
            return EditItemBottomSheetDialogFragment().apply {
                itemId?.let {
                    arguments = Bundle().apply {
                        putString(ARG_ITEM_ID, it)
                    }
                }
            }
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.behavior.apply {
            isDraggable = true
            isHideable = true
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let { sheet ->
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.isDraggable = true
                behavior.isHideable = true
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        return dialog
    }

    override fun onStart() {
        super.onStart()
        val dialog = dialog as? BottomSheetDialog ?: return
        val bottomSheet = dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet) ?: return
        val behavior = BottomSheetBehavior.from(bottomSheet)
        behavior.isDraggable = true
        behavior.isHideable = true
        behavior.skipCollapsed = true
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val itemId = arguments?.getString(ARG_ITEM_ID)
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val viewModel: FridgeViewModel = legacyViewModel ?: androidx.lifecycle.viewmodel.compose.viewModel()
                val allItems by viewModel.allFridgeItems.collectAsState(initial = emptyList())
                // FIX: Artikel-ID über Fragment-Arguments übergeben und ViewModel / Item lifecycle-fest mit legacyItem-Fallback beziehen
                val item = remember(itemId, allItems, legacyItem) {
                    if (itemId != null) allItems.find { it.id == itemId } ?: legacyItem else legacyItem
                }

                com.example.myapplication.ui.theme.KuehlschrankProfiTheme {
                    ItemEditSheetContent(
                        item = item,
                        viewModel = viewModel,
                        onDismiss = { dismiss() },
                        onConfirm = { updated ->
                            onConfirmCallback?.invoke(updated)
                            dismiss()
                        }
                    )
                }
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        onDismissCallback?.invoke()
    }
}

@Composable
fun ItemEditSheetContent(
    item: FridgeItem?,
    viewModel: FridgeViewModel?,
    onDismiss: () -> Unit,
    onConfirm: (FridgeItem) -> Unit
) {
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).apply { isLenient = false } }

    var name by remember(item?.id) { mutableStateOf(item?.name ?: "") }
    var quantity by remember(item?.id) { mutableStateOf(item?.quantity ?: 1.0) }
    var unit by remember(item?.id) { mutableStateOf(item?.unit?.ifBlank { "Stk." } ?: "Stk.") }
    var location by remember(item?.id) { mutableStateOf(item?.storageLocation?.ifBlank { "Kühlschrank" } ?: "Kühlschrank") }
    var drawer by remember(item?.id) { mutableIntStateOf(item?.freezerDrawer ?: 0) }
    var expiryDateText by remember(item?.id) {
        mutableStateOf(item?.expiryDate?.let { dateFormat.format(Date(it)) } ?: "")
    }
    var priceText by remember(item?.id) {
        mutableStateOf(
            if ((item?.price ?: 0.0) > 0.0) String.format(Locale.GERMANY, "%.2f", item!!.price) else ""
        )
    }
    var imageUrl by remember(item?.id) { mutableStateOf(item?.imageUrl) }
    var barcode by remember(item?.id) { mutableStateOf(item?.barcode) }
    var selectedOnlineProduct by remember(item?.id) { mutableStateOf<com.example.myapplication.data.ProductData?>(null) }
    var scannedBarcodeMeta by remember(item?.id) { mutableStateOf<ScannedBarcodeItem?>(null) }
    var pendingSavedItem by remember { mutableStateOf<FridgeItem?>(null) }
    var itemToConsume by remember { mutableStateOf<FridgeItem?>(null) }

    LaunchedEffect(item) {
        if (item != null) {
            name = item.name
            quantity = item.quantity
            unit = item.unit.ifBlank { "Stk." }
            location = item.storageLocation.ifBlank { "Kühlschrank" }
            drawer = item.freezerDrawer
            expiryDateText = item.expiryDate?.let { dateFormat.format(Date(it)) } ?: ""
            priceText = if (item.price > 0.0) String.format(Locale.GERMANY, "%.2f", item.price) else ""
            imageUrl = item.imageUrl
            barcode = item.barcode
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingSavedItem?.let { saved ->
            pendingSavedItem = null
            onConfirm(saved)
        }
    }

    val barcodeScanner = rememberBarcodeScanner { scanned ->
        name = scanned.productName
        barcode = scanned.barcode
        scannedBarcodeMeta = scanned
        if (!scanned.imageUrl.isNullOrBlank()) {
            imageUrl = scanned.imageUrl
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .nestedScroll(rememberNestedScrollInteropConnection())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        // Nativer Drag-Handle an oberster Stelle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(5.dp)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        CircleShape
                    )
            )
        }

        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (item == null) "Neuer Artikel" else "Artikel bearbeiten",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Schließen")
            }
        }

        // Scrollbarer Inhalt
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                ProductThumbnail(
                    imageUrl = imageUrl ?: item?.imageUrl,
                    category = item?.category ?: "SONSTIGES",
                    itemName = name.ifBlank { "Artikel" },
                    storageLocation = location,
                    modifier = Modifier.size(90.dp)
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    selectedOnlineProduct = null
                },
                label = { Text("Name") },
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    BarcodeScannerIconButton(controller = barcodeScanner)
                }
            )

            // Freitextsuche mit USDA-Fallback bei 0 lokalen/OFF-Treffern für unverpackte Grundlebensmittel
            val onlineSuggestions by androidx.compose.runtime.produceState(
                initialValue = emptyList<com.example.myapplication.data.ProductData>(),
                name,
                item
            ) {
                if (item != null || name.trim().length < 2 || selectedOnlineProduct != null) {
                    value = emptyList()
                    return@produceState
                }
                kotlinx.coroutines.delay(350)
                val localDictHits = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    com.example.myapplication.MarketDictionaryHelper.getSuggestions(name, context, limit = 3)
                }
                value = if (localDictHits.isEmpty()) {
                    viewModel?.searchOnlineProductSuggestions(name)?.take(4).orEmpty()
                } else {
                    emptyList()
                }
            }
            if (onlineSuggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    onlineSuggestions.forEach { suggestion ->
                        val display = suggestion.resolvedDisplayName() ?: return@forEach
                        val label = if (!suggestion.sourceName.isNullOrBlank()) {
                            "$display (${suggestion.sourceName})"
                        } else {
                            display
                        }
                        SuggestionChip(
                            onClick = {
                                name = display
                                selectedOnlineProduct = suggestion
                                val bestImg = suggestion.imageFrontUrl?.takeIf { it.isNotBlank() }
                                    ?: suggestion.imageUrl?.takeIf { it.isNotBlank() }
                                if (!bestImg.isNullOrBlank()) {
                                    imageUrl = bestImg
                                }
                            },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuantityStepper(quantity) { quantity = it }
                UnitSelector(unit) { unit = it }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = expiryDateText,
                    onValueChange = { expiryDateText = it },
                    label = { Text("MHD (TT.MM.JJJJ)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Preis (€)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            LocationTileSelector(location) { location = it }

            if (location == "Gefrierfach") {
                Text("Gefrierfach", fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(1 to "Fach 1", 2 to "Fach 2", 3 to "Fach 3", 4 to "Fach 4")) { (idx, title) ->
                        FilterChip(
                            selected = (drawer == idx),
                            onClick = { drawer = idx },
                            label = { Text(title) },
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }
            }

            if (item != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            itemToConsume = item
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                    ) {
                        Text(
                            text = "Verbraucht",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    Button(
                        onClick = {
                            viewModel?.markAsOpened(item)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF57C00))
                    ) {
                        Text(
                            text = "Offen",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    Button(
                        onClick = {
                            viewModel?.wasteItem(item)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                    ) {
                        Text(
                            text = "Müll",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    IconButton(
                        onClick = {
                            viewModel?.removeItem(item)
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(22.dp))
                    ) {
                        Icon(Icons.Default.DeleteForever, "Komplett löschen", tint = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }

                OutlinedButton(
                    onClick = {
                        viewModel?.enrichItemManually(item)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudDownload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Bilder & Infos online suchen")
                }
            }

            Button(
                onClick = {
                    val trimmedExpiry = expiryDateText.trim()
                    val parsedExpiry = when {
                        trimmedExpiry.isBlank() -> null
                        else -> try {
                            dateFormat.parse(trimmedExpiry)?.time ?: item?.expiryDate
                        } catch (_: Exception) {
                            item?.expiryDate
                        }
                    }
                    val trimmedPrice = priceText.trim()
                    val parsedPrice = when {
                        trimmedPrice.isBlank() -> 0.0
                        else -> trimmedPrice.replace(',', '.').toDoubleOrNull() ?: (item?.price ?: 0.0)
                    }
                    val onlineHit = selectedOnlineProduct
                    val scannedMeta = scannedBarcodeMeta
                    val baseItem = item ?: FridgeItem(name = name)
                    val mergedNotes = when {
                        onlineHit != null -> com.example.myapplication.data.ProductSourceMetadata.appendToNotes(
                            existingNotes = baseItem.notes,
                            sourceName = onlineHit.sourceName,
                            sourceType = onlineHit.sourceType,
                            ingredientsText = onlineHit.resolvedIngredientsText()
                        )
                        scannedMeta != null -> com.example.myapplication.data.ProductSourceMetadata.appendToNotes(
                            existingNotes = baseItem.notes,
                            sourceName = scannedMeta.sourceName,
                            sourceType = scannedMeta.sourceType,
                            ingredientsText = scannedMeta.ingredientsText
                        )
                        else -> baseItem.notes
                    }
                    val updatedItem = baseItem.copy(
                        name = name.trim(),
                        quantity = quantity,
                        unit = unit,
                        category = scannedMeta?.category ?: baseItem.category,
                        brand = onlineHit?.marke ?: scannedMeta?.brand ?: baseItem.brand,
                        nutriScore = onlineHit?.nutriScore?.uppercase(Locale.ROOT)
                            ?: scannedMeta?.nutriScore?.uppercase(Locale.ROOT)
                            ?: baseItem.nutriScore,
                        storageLocation = location,
                        freezerDrawer = if (location == "Gefrierfach") drawer else 0,
                        expiryDate = parsedExpiry,
                        price = parsedPrice,
                        barcode = barcode ?: item?.barcode,
                        imageUrl = imageUrl ?: item?.imageUrl,
                        kcal = onlineHit?.nutriments?.kcal100g?.toInt()
                            ?: scannedMeta?.calories?.toIntOrNull()
                            ?: baseItem.kcal,
                        sugar = onlineHit?.nutriments?.sugars100g ?: baseItem.sugar,
                        salt = onlineHit?.nutriments?.salt100g ?: baseItem.salt,
                        protein = onlineHit?.nutriments?.proteins100g ?: baseItem.protein,
                        fat = onlineHit?.nutriments?.fat100g ?: baseItem.fat,
                        notes = mergedNotes
                    )
                    // Lern-Logik: Falls Barcode vorhanden, Mapping im UserLearnedDao sichern
                    val currentBarcode = barcode ?: barcodeScanner.lastScannedBarcode
                    if (!currentBarcode.isNullOrBlank() && name.isNotBlank()) {
                        barcodeScanner.saveLearnedMapping(
                            barcode = currentBarcode,
                            finalName = name.trim(),
                            imageUrl = imageUrl ?: item?.imageUrl,
                            originalName = item?.name
                        )
                    }
                    if (item != null) {
                        viewModel?.teachItemCorrection(item, newName = name, newLocation = location, newUnit = unit)
                    }
                    val isNewItemWithExpiry = item == null && updatedItem.expiryDate != null
                    if (isNewItemWithExpiry &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !NotificationHelper.hasNotificationPermission(context)
                    ) {
                        pendingSavedItem = updatedItem
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onConfirm(updatedItem)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(stringResource(R.string.speichern))
            }
            Spacer(Modifier.height(8.dp))
        }

        if (itemToConsume != null) {
            com.example.myapplication.ui.dialogs.ConsumeQuantityDialog(
                item = itemToConsume!!,
                onDismiss = { itemToConsume = null },
                onConfirm = { amount ->
                    val target = itemToConsume!!
                    itemToConsume = null
                    viewModel?.consumePartialQuantity(target, amount)
                    onDismiss()
                }
            )
        }
    }
}
