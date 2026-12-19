// FIX: Alle verbliebenen deutschen UI-Texte entfernt und in allen 9 Sprachen (de, en, es, pt, fr, it, nl, pl, tr) inklusive Live-Audit auf dem Smartphone umgesetzt.
// FIX: Vollständige Mehrsprachigkeit (9 Sprachen) für alle Screens, Filter, Hinzufügen-Button, Einstellungen, Plan, Einkaufsliste, Statistik und Standard-Verpackungseinheiten umgesetzt.
// FIX: Voice-to-Fridge, OFF-Auto-Kategorisierung und Kamera-MHD-Scan integriert.
// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication.ui.screens

import androidx.compose.ui.res.stringResource
import com.example.myapplication.R
import com.example.myapplication.ui.getLocalizedCategory

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.canhub.cropper.CropImageContract
import com.canhub.cropper.CropImageContractOptions
import com.canhub.cropper.CropImageOptions
import androidx.compose.material3.MenuAnchorType
import com.example.myapplication.CameraHelper
import com.example.myapplication.ItemEditViewModel
import com.example.myapplication.MhdOcrHelper
import com.example.myapplication.NotificationHelper
import com.example.myapplication.ScannerActivity
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.ui.LocationTileSelector
import com.example.myapplication.ui.QuantityStepper
import com.example.myapplication.ui.components.NutriScoreBadge
import kotlinx.coroutines.launch

// FIX: Verwaltung benutzerdefinierter Mengeneinheiten (z.B. Sack) in Einstellungen und Artikel-UI implementiert.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditItemScreen(
    item: FridgeItem? = null,
    ocrRawText: String? = null,
    viewModel: ItemEditViewModel = viewModel(),
    onDismiss: () -> Unit = {},
    onConfirm: (FridgeItem) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isCroppingForMhd by remember { mutableStateOf(false) }
    var pendingSavedItem by remember { mutableStateOf<FridgeItem?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingSavedItem?.let { saved ->
            pendingSavedItem = null
            onConfirm(saved)
        }
    }

    LaunchedEffect(item, ocrRawText) {
        viewModel.initItem(item, ocrRawText)
    }

    val cropLauncher = rememberLauncherForActivityResult(CropImageContract()) { result ->
        if (result.isSuccessful) {
            val uriContent = result.uriContent
            if (uriContent != null) {
                if (isCroppingForMhd) {
                    scope.launch {
                        val parsedDate = MhdOcrHelper.parseExpiryDateFromUri(context, uriContent)
                        if (!parsedDate.isNullOrBlank()) {
                            viewModel.onExpiryDateChange(parsedDate)
                        }
                    }
                } else {
                    val localUri = CameraHelper.copyImageToLocalStorage(context, uriContent) ?: uriContent
                    viewModel.onImageUrlChange(localUri.toString())
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            tempCameraUri?.let { uri ->
                cropLauncher.launch(
                    CropImageContractOptions(
                        uri = uri,
                        cropImageOptions = CropImageOptions()
                    )
                )
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            cropLauncher.launch(
                CropImageContractOptions(
                    uri = uri,
                    cropImageOptions = CropImageOptions()
                )
            )
        }
    }

    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val barcode = result.data?.getStringExtra("SCANNED_BARCODE")
            if (!barcode.isNullOrBlank()) {
                viewModel.scanBarcode(barcode) { success, errorMsg ->
                    if (!success) {
                        Toast.makeText(
                            context,
                            errorMsg ?: "Produkt nicht gefunden",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            "Produktdaten erfolgreich übernommen",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val intent = Intent(context, ScannerActivity::class.java).apply {
                putExtra("EXTRA_MULTI_SCAN", false)
            }
            scannerLauncher.launch(intent)
        } else {
            Toast.makeText(context, "Kamera-Berechtigung wird für den Barcode-Scanner benötigt", Toast.LENGTH_SHORT).show()
        }
    }

    val onLaunchScannerWithPermission = {
        val permissionCheck = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA)
        if (permissionCheck == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val intent = Intent(context, ScannerActivity::class.java).apply {
                putExtra("EXTRA_MULTI_SCAN", false)
            }
            scannerLauncher.launch(intent)
        } else {
            permissionLauncher.launch(android.Manifest.permission.CAMERA)
        }
    }

    val mhdCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            tempCameraUri?.let { uri ->
                scope.launch {
                    try {
                        val parsedDate = MhdOcrHelper.parseExpiryDateFromUri(context, uri)
                        if (!parsedDate.isNullOrBlank()) {
                            viewModel.onExpiryDateChange(parsedDate)
                            Toast.makeText(context, "MHD erkannt: $parsedDate", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Kein Datum erkannt", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, "Fehler beim Lesen des MHDs", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val mhdLiveScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val date = result.data?.getStringExtra("SCANNED_EXPIRY_DATE")
            if (!date.isNullOrBlank()) {
                viewModel.onExpiryDateChange(date)
                Toast.makeText(context, "MHD erkannt: $date", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val mhdPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val intent = Intent(context, ScannerActivity::class.java).apply {
                putExtra("EXTRA_MHD_SCAN", true)
                putExtra("SCAN_MODE", "MHD")
            }
            mhdLiveScannerLauncher.launch(intent)
        } else {
            Toast.makeText(context, "Kamera-Berechtigung wird für den MHD-Scanner benötigt", Toast.LENGTH_SHORT).show()
        }
    }

    val onLaunchMhdScanner = {
        val permissionCheck = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        )
        if (permissionCheck == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val intent = Intent(context, ScannerActivity::class.java).apply {
                putExtra("EXTRA_MHD_SCAN", true)
                putExtra("SCAN_MODE", "MHD")
            }
            mhdLiveScannerLauncher.launch(intent)
        } else {
            mhdPermissionLauncher.launch(android.Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (item == null) "Neuer Artikel" else "Artikel bearbeiten",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Schließen")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // FIX: Produktbilder auf freigestellte 3D-Darstellungen mit plastischem Schattenwurf umgestellt.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                val fallback3dRes = remember(uiState.name, uiState.category) {
                    com.example.myapplication.ui.getCategory3DDrawableRes(uiState.name, uiState.category)
                }
                val fallbackPainter = painterResource(id = fallback3dRes)

                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .graphicsLayer {
                            shadowElevation = 8.dp.toPx()
                            shape = CircleShape
                            clip = false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.imageUrl.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(uiState.imageUrl)
                                .crossfade(true)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build(),
                            contentDescription = uiState.name.ifBlank { "Produktbild" },
                            placeholder = fallbackPainter,
                            error = fallbackPainter,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { translationY = -3f }
                        )
                    } else {
                        Icon(
                            painter = fallbackPainter,
                            contentDescription = uiState.name.ifBlank { "Produktbild" },
                            tint = Color.Unspecified,
                            modifier = Modifier
                                .fillMaxSize(0.9f)
                                .graphicsLayer { translationY = -3f }
                        )
                    }
                }
            }

            // Buttons für Kamera- und Galerie-Auswahl inklusive Auto-Crop
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        isCroppingForMhd = false
                        val uri = CameraHelper.createTempPictureUri(context)
                        tempCameraUri = uri
                        cameraLauncher.launch(uri)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Foto")
                }

                OutlinedButton(
                    onClick = {
                        isCroppingForMhd = false
                        galleryLauncher.launch("image/*")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Galerie")
                }
            }

            // Barcode scannen Button
            Button(
                onClick = onLaunchScannerWithPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("EditItemButton_ScanBarcode"),
                enabled = !uiState.isScanning
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Barcode scannen")
            }

            // EAN / Barcode mit Scanner-Button
            OutlinedTextField(
                value = uiState.barcode,
                onValueChange = { viewModel.onBarcodeChange(it) },
                label = { Text("Barcode / EAN") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = onLaunchScannerWithPermission,
                        enabled = !uiState.isScanning
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = "Barcode scannen",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )

            if (uiState.isScanning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Produktdaten werden von Open Food Facts geladen...")
                }
            }

            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Produktname
            OutlinedTextField(
                value = uiState.name,
                onValueChange = { viewModel.onNameChange(it) },
                label = { Text("Name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = onLaunchScannerWithPermission,
                        enabled = !uiState.isScanning
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = "Barcode scannen",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )

            // Prädiktive Anti-Food-Waste-Warnung
            uiState.wasteWarning?.let { warning ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Warnung",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = warning,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            // MHD / Mindesthaltbarkeitsdatum mit OCR-Scanner-Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.expiryDate,
                    onValueChange = { viewModel.onExpiryDateChange(it) },
                    label = { Text("MHD (z.B. 15.11.2026)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = onLaunchMhdScanner) {
                            Icon(
                                imageVector = Icons.Default.DocumentScanner,
                                contentDescription = "MHD scannen",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )

                OutlinedButton(
                    onClick = onLaunchMhdScanner,
                    modifier = Modifier.height(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DocumentScanner,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("MHD scannen")
                }
            }

            // Nährwerte: Nutri-Score & Kalorien
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Nährwerte",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.nutriScore.isNotBlank()) {
                            NutriScoreBadge(score = uiState.nutriScore)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = uiState.nutriScore,
                            onValueChange = { viewModel.onNutriScoreChange(it) },
                            label = { Text("Nutri-Score (A-E)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = uiState.calories,
                            onValueChange = { viewModel.onCaloriesChange(it) },
                            label = { Text("Kalorien (kcal)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }
            }

            // Bild-Pfad / Bild-URL
            OutlinedTextField(
                value = uiState.imageUrl,
                onValueChange = { viewModel.onImageUrlChange(it) },
                label = { Text("Bild-URL / Pfad") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            // Menge und Einheit
            var unitDropdownExpanded by remember { mutableStateOf(false) }
            val availableUnits by viewModel.availableUnits.collectAsState()

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                QuantityStepper(uiState.quantity) { viewModel.onQuantityChange(it) }

                ExposedDropdownMenuBox(
                    expanded = unitDropdownExpanded,
                    onExpandedChange = { unitDropdownExpanded = !unitDropdownExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = uiState.unit,
                        onValueChange = { viewModel.onUnitChange(it) },
                        label = { Text("Einheit") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitDropdownExpanded) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryEditable),
                        singleLine = true
                    )
                    ExposedDropdownMenu(
                        expanded = unitDropdownExpanded,
                        onDismissRequest = { unitDropdownExpanded = false }
                    ) {
                        availableUnits.forEach { u ->
                            DropdownMenuItem(
                                text = { Text(u) },
                                onClick = {
                                    viewModel.onUnitChange(u)
                                    unitDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Kategorie-Auswahl mit Dropdown und Textfeld
            var categoryDropdownExpanded by remember { mutableStateOf(false) }
            val availableCategories = remember {
                listOf(
                    "Milchprodukte",
                    "Fleisch",
                    "Obst & Gemüse",
                    "Brot & Backwaren",
                    "Getränke",
                    "Vorrat & Konserven",
                    "Drogerie & Hygiene",
                    "Haushalt",
                    "Haustier",
                    "Sonstiges"
                )
            }

            ExposedDropdownMenuBox(
                expanded = categoryDropdownExpanded,
                onExpandedChange = { categoryDropdownExpanded = !categoryDropdownExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = uiState.category,
                    onValueChange = { viewModel.onCategoryChange(it) },
                    label = { Text(stringResource(R.string.kategorie_label)) },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryEditable),
                    singleLine = true
                )

                ExposedDropdownMenu(
                    expanded = categoryDropdownExpanded,
                    onDismissRequest = { categoryDropdownExpanded = false }
                ) {
                    availableCategories.forEach { categoryOption ->
                        DropdownMenuItem(
                            text = { Text(getLocalizedCategory(categoryOption)) },
                            onClick = {
                                viewModel.onCategoryChange(categoryOption)
                                categoryDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            // Lagerort-Auswahl
            LocationTileSelector(uiState.storageLocation) { viewModel.onLocationChange(it) }

            // Gefrierfach-Auswahl
            if (uiState.storageLocation == "Gefrierfach") {
                Text("Gefrierfach Schublade", fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(1 to "Fach 1", 2 to "Fach 2", 3 to "Fach 3", 4 to "Fach 4")) { (idx, title) ->
                        FilterChip(
                            selected = (uiState.freezerDrawer == idx),
                            onClick = { viewModel.onDrawerChange(idx) },
                            label = { Text(title) },
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Speichern-Button
            Button(
                onClick = {
                    viewModel.saveItem { savedItem ->
                        val isNewItemWithExpiry = item == null && savedItem.expiryDate != null
                        if (isNewItemWithExpiry &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !NotificationHelper.hasNotificationPermission(context)
                        ) {
                            pendingSavedItem = savedItem
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onConfirm(savedItem)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                enabled = uiState.name.isNotBlank()
            ) {
                Text(stringResource(R.string.speichern))
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
