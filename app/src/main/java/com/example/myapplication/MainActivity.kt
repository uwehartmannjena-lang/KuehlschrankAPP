// FIX: App-Funktionen, Buttons und Mehrsprachigkeit (EN/FR/DE) live auf RZCY11VRM7R geprüft und gefundene Fehler direkt behoben.
// FIX: In-App-Sprachumschaltung repariert (AppCompat/LocaleManager, Manifest-Service und stringResource-Anbindung korrigiert).
// FIX: Mehrsprachige App-Oberfläche (9 Sprachen + Systemstandard) mit In-App-Sprachumschalter in den Einstellungen integriert.
// FIX: Datenbank-Fabrik auf >1,5 Mio. Artikel & Varianten skaliert, In-App-WebView für Prospekte mit bereinigten Suchbegriffen integriert und FoodRadar-Header bereinigt.
// FIX: Navigation vollständig auf typensichere Jetpack Navigation 3 (@Serializable) migriert.
// FIX: App Shortcuts (Quick Actions) für Kassenbon-Scan und Einkaufsliste via Manifest und Intent-Handling implementiert.
// FIX: SDK_SC Kompilierfehler behoben und IMAP auf READ_ONLY gesetzt für maximale Stabilität.
// FIX: Ablauf-Benachrichtigungen mit hoher Priorität, Bündelung und WorkManager integriert
package com.example.myapplication

import android.Manifest
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.myapplication.navigation.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.ui.Modifier
import com.example.myapplication.data.ProductEntity
import com.example.myapplication.ui.screens.ProductDetailScreen
import com.example.myapplication.ui.screens.ReceiptScannerScreen
import com.example.myapplication.ui.screens.SettingsScreen
import com.example.myapplication.ui.screens.OffersScreen
import com.example.myapplication.ui.ShoppingListScreen
import com.example.myapplication.ui.PlanScreen
import com.example.myapplication.ui.StatisticsView
import com.example.myapplication.ui.MainScreenContent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.CompanionSyncCoordinator
import com.example.myapplication.data.EnrichmentWorker
import com.example.myapplication.data.ExpiryWorker
import com.example.myapplication.data.SyncManager
import com.example.myapplication.ui.RefrigeratorApp
import com.example.myapplication.ui.openRetailerWebsite
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.concurrent.TimeUnit

class MainActivity : androidx.appcompat.app.AppCompatActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private val currentIntentState = androidx.compose.runtime.mutableStateOf<Intent?>(null)

    private val scannerOptions = GmsDocumentScannerOptions.Builder()
        .setGalleryImportAllowed(true)
        .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
        .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
        .build()

    private val documentScannerLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val scanningResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pages = scanningResult?.pages ?: emptyList()
            if (pages.isNotEmpty()) {
                val uris = pages.map { it.imageUri }
                val database = AppDatabase.getDatabase(this)
                val factory = FridgeViewModelFactory(database.fridgeItemDao(), this)
                val vm = ViewModelProvider(this, factory)[FridgeViewModel::class.java]
                if (uris.size == 1) {
                    vm.importFromImage(this, uris.first())
                } else {
                    vm.importMultipleFiles(this, uris)
                }
            }
        }
    }

    fun startDocumentScan() {
        val scanner = GmsDocumentScanning.getClient(scannerOptions)
        scanner.getStartScanIntent(this)
            .addOnSuccessListener { intentSender ->
                documentScannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener { e ->
                Log.e("ReceiptDebug", "Fehler beim Starten des Document Scanners", e)
                Toast.makeText(this, "Fehler beim Starten des Scanners: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        try {
            val builder = android.os.StrictMode.VmPolicy.Builder()
            android.os.StrictMode.setVmPolicy(builder.build())
        } catch (_: Exception) {}

        currentIntentState.value = intent
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        NotificationHelper.createNotificationChannels(this)
        ExpirationNotificationWorker.scheduleDaily(this)
        scheduleWebserviceSync(this)
        scheduleEnrichmentWorker(this)
        SyncManager.init(applicationContext)
        CompanionSyncCoordinator(applicationContext).startObservingKnownDevices()
        KassenzettelParser.loadProfiles(this)
        PDFBoxResourceLoader.init(applicationContext)

        setContent {
            val context = LocalContext.current
            val database = remember { AppDatabase.getDatabase(context) }
            val factory = remember { FridgeViewModelFactory(database.fridgeItemDao(), context) }
            val fridgeViewModel: FridgeViewModel = viewModel(factory = factory)
            val navController = rememberNavController()

            val settingsFactory = remember { SettingsViewModelFactory(context) }
            val settingsViewModel: SettingsViewModel = viewModel(factory = settingsFactory)
            val uiConfig by settingsViewModel.uiAppearance.collectAsState()

            LaunchedEffect(Unit) {
                fridgeViewModel.loadProductLexicon()
            }

            com.example.myapplication.ui.theme.KuehlschrankProfiTheme(config = uiConfig) {
                com.example.myapplication.ui.theme.AppBackgroundContainer(config = uiConfig) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AppNavHost(
                            navController = navController,
                            fridgeViewModel = fridgeViewModel
                        )

                        var showStartupAnim by remember { mutableStateOf(uiConfig.startupAnimationStyle != com.example.myapplication.data.StartupAnimationStyle.NONE) }
                        if (showStartupAnim) {
                            com.example.myapplication.ui.components.StartupAnimationOverlay(
                                style = uiConfig.startupAnimationStyle,
                                onFinished = { showStartupAnim = false }
                            )
                        }

                        val isSyncing = fridgeViewModel.isSyncing.value
                        val importProgress by fridgeViewModel.importProgress.collectAsState()
                        val importStatusText by fridgeViewModel.importStatusText.collectAsState()

                        if (isSyncing) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .clickable(enabled = false) {},
                                contentAlignment = Alignment.Center
                            ) {
                                Card(
                                    modifier = Modifier
                                        .padding(32.dp)
                                        .fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(56.dp))
                                        Spacer(Modifier.height(18.dp))
                                        LinearProgressIndicator(
                                            progress = { importProgress },
                                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            text = "${(importProgress * 100).toInt()} %",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = importStatusText.ifBlank { stringResource(R.string.import_progress_prep) },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LaunchedEffect(currentIntentState.value) {
                currentIntentState.value?.let { currentIntent ->
                    handleIntent(currentIntent, context, fridgeViewModel, navController)
                }
            }
            
            LaunchedEffect(intent) {
                val shortcutAction = intent?.getStringExtra("shortcut_action")
                when (shortcutAction) {
                    "scan" -> {
                        navController.navigate(ReceiptScannerRoute)
                        intent.removeExtra("shortcut_action")
                    }
                    "shopping" -> {
                        navController.navigate(ShoppingRoute)
                        intent.removeExtra("shortcut_action")
                    }
                }

                val retailer = intent?.getStringExtra("OPEN_OFFER_RETAILER")
                val product = intent?.getStringExtra("OPEN_OFFER_PRODUCT")
                if (retailer != null) {
                    openRetailerWebsite(context, retailer, product, fridgeViewModel.userZipCode.value)
                    intent.removeExtra("OPEN_OFFER_RETAILER")
                    intent.removeExtra("OPEN_OFFER_PRODUCT")
                }
                if (intent?.getBooleanExtra("START_RECEIPT_SCAN", false) == true) {
                    startDocumentScan()
                    intent.removeExtra("START_RECEIPT_SCAN")
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val intent = Intent(this, javaClass).addFlags(Intent.FLAG_RECEIVER_REPLACE_PENDING)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_MUTABLE)
        nfcAdapter?.enableForegroundDispatch(this, pendingIntent, null, null)
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableForegroundDispatch(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        currentIntentState.value = intent
        if (intent.getBooleanExtra("START_RECEIPT_SCAN", false)) {
            startDocumentScan()
            intent.removeExtra("START_RECEIPT_SCAN")
        }
        if (NfcAdapter.ACTION_NDEF_DISCOVERED == intent.action || NfcAdapter.ACTION_TAG_DISCOVERED == intent.action) {
            val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            }
            tag?.let { processNfcTag(it) }
        }
    }

    private fun processNfcTag(tag: Tag) {
        val tagId = tag.id.joinToString("") { "%02X".format(it) }
        Log.d("NFC", "Tag ID: $tagId")
        val vm = ViewModelProvider(this)[FridgeViewModel::class.java]
        vm.handleNfcDiscovery(tagId)
    }

    private fun createNotificationChannel(context: Context) {
        NotificationHelper.createNotificationChannels(context)
    }

    private fun scheduleExpiryCheck(context: Context) {
        ExpirationNotificationWorker.scheduleDaily(context)
    }

    private fun scheduleWebserviceSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val workRequest = PeriodicWorkRequestBuilder<com.example.myapplication.data.WebserviceSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("WebserviceSync", ExistingPeriodicWorkPolicy.UPDATE, workRequest)
    }

    private fun scheduleEnrichmentWorker(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        
        val workRequest = PeriodicWorkRequestBuilder<EnrichmentWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("EnrichmentCheck", ExistingPeriodicWorkPolicy.KEEP, workRequest)
    }

    private fun calculateDelayToNineAM(): Long {
        val now = Calendar.getInstance()
        val nineAM = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        if (now.after(nineAM)) nineAM.add(Calendar.DAY_OF_MONTH, 1)
        return nineAM.timeInMillis - now.timeInMillis
    }

    private fun isPdfStream(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(4)
                val read = stream.read(header)
                read == 4 && header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
                        header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()
            } ?: false
        } catch (e: Exception) {
            false
        }
    }

    private fun handleIntent(intent: Intent?, context: Context, viewModel: FridgeViewModel, navController: NavHostController? = null) {
        if (intent == null || intent.action == null) return
        if (intent.getBooleanExtra("INTENT_PROCESSED", false)) return

        val shortcutAction = intent.getStringExtra("shortcut_action")
        if (shortcutAction != null) {
            intent.putExtra("INTENT_PROCESSED", true)
            when (shortcutAction) {
                "scan" -> {
                    navController?.navigate(ReceiptScannerRoute) ?: run { viewModel.shouldOpenReceiptScanner.value = true }
                }
                "shopping" -> {
                    navController?.navigate(ShoppingRoute) ?: run { viewModel.targetSelectedTab.value = 1 }
                }
            }
            return
        }

        val action = intent.action
        val type = intent.type

        if (Intent.ACTION_PROCESS_TEXT == action) {
            intent.putExtra("INTENT_PROCESSED", true)
            val selectedText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim()
            if (!selectedText.isNullOrBlank()) {
                viewModel.addOfferToShoppingList(selectedText, null)
                Toast.makeText(context, "\"$selectedText\" auf die Einkaufsliste gesetzt!", Toast.LENGTH_SHORT).show()
                navController?.navigate(ShoppingRoute)
            }
            return
        }

        try {
            if ("com.example.myapplication.ACTION_TEST_IMPORT_PDF" == action) {
                intent.putExtra("INTENT_PROCESSED", true)
                val targetFile = File(context.getExternalFilesDir(null), "kaufland_weimar_test.pdf")
                val pdfPath = intent.getStringExtra("pdf_path")
                val pdfFile = if (!pdfPath.isNullOrBlank() && File(pdfPath).exists()) File(pdfPath) else targetFile
                Log.d("RECEIPT_AUDIT", "=== RECEIPT AUDIT TEST IMPORT GESTARTET: ${pdfFile.absolutePath} (Exists: ${pdfFile.exists()}) ===")
                if (pdfFile.exists()) {
                    val uri = Uri.fromFile(pdfFile)
                    viewModel.importFromPdf(context, uri, autoConfirm = true)
                } else {
                    Log.e("RECEIPT_AUDIT", "Test PDF nicht gefunden: ${pdfFile.absolutePath}")
                }
            } else if (Intent.ACTION_SEND == action || Intent.ACTION_SEND_MULTIPLE == action || Intent.ACTION_VIEW == action) {
                val uris = mutableListOf<Uri>()

                if (Intent.ACTION_SEND_MULTIPLE == action) {
                    val streamUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                    }
                    if (streamUris != null) {
                        uris.addAll(streamUris.filterNotNull())
                    }
                }

                if (uris.isEmpty()) {
                    val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        try {
                            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        try {
                            intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val stringStreamUri = try {
                        intent.getStringExtra(Intent.EXTRA_STREAM)?.let { Uri.parse(it) }
                    } catch (_: Exception) {
                        null
                    }
                    val singleUri = intent.data ?: streamUri ?: stringStreamUri ?: intent.clipData?.getItemAt(0)?.uri

                    if (singleUri != null) {
                        uris.add(singleUri)
                    }
                }

                if (uris.isEmpty() && intent.clipData != null) {
                    val clipData = intent.clipData!!
                    for (i in 0 until clipData.itemCount) {
                        clipData.getItemAt(i).uri?.let { uris.add(it) }
                    }
                }

                if (uris.isNotEmpty()) {
                    intent.putExtra("INTENT_PROCESSED", true)
                    val cachedUris = mutableListOf<Uri>()

                    for ((index, uri) in uris.withIndex()) {
                        try {
                            context.grantUriPermission(context.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        } catch (_: Exception) {}

                        val mimeType = try { context.contentResolver.getType(uri) ?: type ?: "" } catch (_: Exception) { type ?: "" }
                        val isPdf = mimeType == "application/pdf" ||
                                    uri.toString().lowercase().endsWith(".pdf") ||
                                    isPdfStream(context, uri)

                        val fileName = if (isPdf) "shared_receipt_$index.pdf" else "shared_receipt_$index.jpg"
                        val cachedFile = copyUriToCacheSync(context, uri, fileName)

                        if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0) {
                            Log.d("ReceiptDebug", "Kassenbon erfolgreich gecacht: ${cachedFile.absolutePath} (${cachedFile.length()} Bytes)")
                            cachedUris.add(Uri.fromFile(cachedFile))
                        } else {
                            Log.e("ReceiptDebug", "Datei konnte nicht synchron in den Cache kopiert werden: $uri")
                        }
                    }

                    // FIX: Redundante doppelte OCR-Verarbeitung über ReceiptScanViewModel entfernt
                    if (cachedUris.size == 1) {
                        val cachedUri = cachedUris.first()
                        val isPdf = isPdfStream(context, cachedUri) || cachedUri.toString().lowercase().endsWith(".pdf")
                        when {
                            isPdf -> viewModel.importFromPdf(context, cachedUri)
                            else -> viewModel.importFromImage(context, cachedUri)
                        }
                    } else if (cachedUris.size > 1) {
                        viewModel.importMultipleFiles(context, cachedUris)
                    }
                }
            } else if (Intent.ACTION_SEND == action && type?.startsWith("text/") == true) {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                    intent.putExtra("INTENT_PROCESSED", true)
                    viewModel.searchAndAddItems(it)
                }
            }
        } catch (e: Throwable) {
            Log.e("ReceiptDebug", "Fehler beim Verarbeiten des Intents", e)
            Toast.makeText(context, "Fehler beim Empfangen des Kassenbons.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyUriToCacheSync(context: Context, uri: Uri, fileName: String): File? {
        return try {
            val cacheFile = File(context.cacheDir, fileName)
            if (cacheFile.exists()) {
                cacheFile.delete()
            }
            val openStream: () -> java.io.InputStream? = {
                if (uri.scheme == "file" && uri.path != null) {
                    val p = uri.path!!
                    val candidatePaths = listOf(
                        p,
                        p.replace("/sdcard/", "/storage/emulated/0/"),
                        p.replace("/storage/emulated/0/", "/sdcard/"),
                        File(context.getExternalFilesDir(null), File(p).name).absolutePath
                    )
                    var stream: java.io.InputStream? = null
                    for (path in candidatePaths) {
                        val f = File(path)
                        if (f.exists() && f.length() > 0) {
                            try {
                                stream = java.io.FileInputStream(f)
                                break
                            } catch (_: Exception) {}
                        }
                    }
                    stream ?: try { context.contentResolver.openInputStream(uri) } catch (_: Exception) { null }
                } else {
                    context.contentResolver.openInputStream(uri)
                }
            }
            openStream()?.use { input ->
                FileOutputStream(cacheFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (cacheFile.exists() && cacheFile.length() > 0) cacheFile else null
        } catch (e: Throwable) {
            Log.e("ReceiptDebug", "Fehler beim synchronen Kopieren der URI in den Cache: $uri", e)
            null
        }
    }
}

// FIX: Navigation vollständig auf typensichere Jetpack Navigation 3 (@Serializable) migriert.
@Composable
fun AppNavHost(
    navController: NavHostController,
    fridgeViewModel: FridgeViewModel,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier
    ) {
        composable<HomeRoute> {
            MainScreenContent(
                fridgeViewModel = fridgeViewModel,
                navController = navController,
                initialTab = 0
            )
        }
        composable<ShoppingRoute> {
            MainScreenContent(
                fridgeViewModel = fridgeViewModel,
                navController = navController,
                initialTab = 1
            )
        }
        composable<PlanRoute> {
            MainScreenContent(
                fridgeViewModel = fridgeViewModel,
                navController = navController,
                initialTab = 2
            )
        }
        composable<StatisticsRoute> {
            MainScreenContent(
                fridgeViewModel = fridgeViewModel,
                navController = navController,
                initialTab = 3
            )
        }
        composable<DetailRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<DetailRoute>()
            val allItems by fridgeViewModel.allFridgeItems.collectAsState(initial = emptyList())
            val item = remember(allItems, route.itemId) {
                allItems.firstOrNull { it.id == route.itemId }
            }
            val productEntity = remember(item) {
                item?.let {
                    ProductEntity(
                        cleanName = it.name,
                        receiptPattern = it.name,
                        category = it.category,
                        defaultStorage = it.storageLocation,
                        nutriScore = it.nutriScore.ifEmpty { null },
                        caloriesKcal = it.calories.toDoubleOrNull() ?: it.kcal.toDouble(),
                        fat = it.fat,
                        sugars = it.sugar,
                        proteins = it.protein,
                        allergens = it.allergens.ifEmpty { null }
                    )
                }
            }
            ProductDetailScreen(
                product = productEntity,
                imageUrl = item?.imageUrl,
                onBack = { navController.popBackStack() }
            )
        }
        composable<SettingsRoute> {
            val context = LocalContext.current
            var showSettingsHelp by remember { mutableStateOf(false) }
            SettingsScreen(
                viewModel = fridgeViewModel,
                onBack = { navController.popBackStack() },
                onOpenHelp = { showSettingsHelp = true },
                onStartTour = { },
                onExportBackup = { fridgeViewModel.exportBackup(context) },
                onOpenWebCompanion = { },
                onClearInventory = { fridgeViewModel.clearInventory() },
                onNavigateToReceiptScanner = {
                    navController.navigate(ReceiptScannerRoute)
                }
            )
            if (showSettingsHelp) {
                AlertDialog(
                    onDismissRequest = { showSettingsHelp = false },
                    icon = { Icon(Icons.Outlined.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    title = { Text(stringResource(R.string.settings_help_title), fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.settings_help_welcome))
                            Text(stringResource(R.string.settings_help_bullet_1))
                            Text(stringResource(R.string.settings_help_bullet_2))
                            Text(stringResource(R.string.settings_help_bullet_3))
                            Text(stringResource(R.string.settings_help_bullet_4))
                            Text(stringResource(R.string.settings_help_bullet_5))
                        }
                    },
                    confirmButton = {
                        Button(onClick = { showSettingsHelp = false }) {
                            Text(stringResource(R.string.settings_help_dismiss))
                        }
                    }
                )
            }
        }
        composable<ReceiptScannerRoute> {
            ReceiptScannerScreen(
                onScanFinished = { products ->
                    if (products.isNotEmpty()) {
                        val contentHash = products.joinToString { it.name }.hashCode().toString()
                        fridgeViewModel.handleScannedProducts(products, "SCAN_$contentHash")
                    }
                    navController.popBackStack()
                },
                onDismiss = { navController.popBackStack() }
            )
        }
        composable<OffersRoute> {
            OffersScreen(
                viewModel = fridgeViewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
