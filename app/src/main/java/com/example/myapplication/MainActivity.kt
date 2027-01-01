// FIX: E-Mail & Worker gehärtet (Foreground-Services/Manifest/WifiLock Low-Latency, TLS-Zertifikats-/Hostname-Prüfung & getForegroundInfo in EmailFetchWorker, abbrechbares Sync-Overlay, sichere Share-Intents auf Dispatchers.IO und .tmp-Cleanup/AppLogger in AutoBackupWorker).
// FIX: Gemeinsames SettingsViewModel an AppNavHost & SettingsScreen übergeben, damit Design-/Filter-Ansichts-Änderungen ("Aufklappbar") sofort beim Zurückkehren greifen.
// FIX: SettingsRoute (In-App-Handbuch & App-Tour starten) sowie ReceiptScannerRoute (autoFetchEmails) funktionsfähig verdrahtet.
// FIX: handleIntent abgesichert (clipData.itemCount > 0, ACTION_SEND_MULTIPLE try/catch, copyUriToCacheSync auf Dispatchers.IO) und lokaler Abbruch-/Timeout-Fallback für isSyncing-Overlay ergänzt.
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
        } catch (e: Exception) {
            Log.w("StrictMode", e.javaClass.simpleName)
        }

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
        // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
        AppLogger.log(AppLogger.Level.INFO, AppLogger.Category.UI, "FridgeSave gestartet (v${BuildConfig.VERSION_NAME})")

        setContent {
            val context = LocalContext.current
            val database = remember { AppDatabase.getDatabase(context) }
            val factory = remember { FridgeViewModelFactory(database.fridgeItemDao(), context) }
            val fridgeViewModel: FridgeViewModel = viewModel(factory = factory)
            val navController = rememberNavController()

            val settingsFactory = remember { SettingsViewModelFactory(context) }
            val settingsViewModel: SettingsViewModel = viewModel(factory = settingsFactory)
            val uiConfig by settingsViewModel.uiAppearance.collectAsState()

            val mainSnackbarHostState = remember { SnackbarHostState() }
            val mainScope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                fridgeViewModel.loadProductLexicon()
            }

            com.example.myapplication.ui.theme.KuehlschrankProfiTheme(config = uiConfig) {
                com.example.myapplication.ui.theme.AppBackgroundContainer(config = uiConfig) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AppNavHost(
                            navController = navController,
                            fridgeViewModel = fridgeViewModel,
                            settingsViewModel = settingsViewModel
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
                        var syncOverlayDismissed by remember { mutableStateOf(false) }
                        var syncWatchJob by remember { mutableStateOf<Job?>(null) }

                        LaunchedEffect(isSyncing) {
                            syncWatchJob?.cancel()
                            if (isSyncing) {
                                syncOverlayDismissed = false
                                syncWatchJob = mainScope.launch {
                                    try {
                                        withTimeout(60_000L) {
                                            while (fridgeViewModel.isSyncing.value && !syncOverlayDismissed) {
                                                delay(250L)
                                            }
                                        }
                                    } catch (_: TimeoutCancellationException) {
                                        AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "Sync-Overlay Timeout (60s) – Vorgang lokal abgebrochen.")
                                        syncOverlayDismissed = true
                                        mainSnackbarHostState.showSnackbar("Zeitüberschreitung beim Import – Vorgang abgebrochen.")
                                    } catch (_: CancellationException) {
                                        // Regulärer Abbruch über Button oder State-Wechsel
                                    } finally {
                                        if (syncOverlayDismissed || fridgeViewModel.isSyncing.value) {
                                            fridgeViewModel.isSyncing.value = false
                                        }
                                    }
                                }
                            } else {
                                syncOverlayDismissed = false
                            }
                        }

                        if (isSyncing && !syncOverlayDismissed) {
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
                                        Spacer(Modifier.height(12.dp))
                                        TextButton(
                                            onClick = {
                                                syncOverlayDismissed = true
                                                syncWatchJob?.cancel()
                                                fridgeViewModel.isSyncing.value = false
                                                AppLogger.log(AppLogger.Level.INFO, AppLogger.Category.IMPORT, "Import-Overlay durch Nutzer abgebrochen.")
                                                mainScope.launch {
                                                    mainSnackbarHostState.showSnackbar("Vorgang abgebrochen.")
                                                }
                                            }
                                        ) {
                                            Text(stringResource(R.string.abbrechen))
                                        }
                                    }
                                }
                            }
                        }

                        val delivery by com.example.myapplication.data.quickShareDelivery.progress.collectAsState()
                        if (delivery.total > 0) {
                            androidx.compose.material3.Surface(
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = 40.dp),
                                tonalElevation = 6.dp
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("Quick Share · ${delivery.confirmed}/${delivery.total} Pakete empfangsbestätigt")
                                    LinearProgressIndicator(progress = { delivery.confirmed.toFloat() / delivery.total })
                                }
                            }
                        }

                        SnackbarHost(
                            hostState = mainSnackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 20.dp)
                        )
                    }
                }
            }

            LaunchedEffect(currentIntentState.value) {
                currentIntentState.value?.let { currentIntent ->
                    handleIntent(
                        intent = currentIntent,
                        context = context,
                        viewModel = fridgeViewModel,
                        navController = navController,
                        onShowMessage = { msg ->
                            mainScope.launch {
                                mainSnackbarHostState.showSnackbar(msg)
                            }
                        }
                    )
                }
            }
            
            LaunchedEffect(intent) {
                val shortcutAction = intent?.getStringExtra("shortcut_action")
                when (shortcutAction) {
                    "scan" -> {
                        navController.navigate(ReceiptScannerRoute())
                        intent.removeExtra("shortcut_action")
                    }
                    "shopping" -> {
                        navController.navigate(ShoppingRoute)
                        intent.removeExtra("shortcut_action")
                    }
                    // FIX: Duplikat-Warnung ('Hast du schon!') auf der Einkaufsliste und Startbildschirm-Widget für MHD & Einkäufe integriert.
                    "expiring" -> {
                        fridgeViewModel.targetSelectedTab.value = 0
                        fridgeViewModel.filterExpiryDays.intValue = 3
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

    private suspend fun handleIntent(
        intent: Intent?,
        context: Context,
        viewModel: FridgeViewModel,
        navController: NavHostController? = null,
        onShowMessage: (String) -> Unit = {}
    ) {
        if (intent == null || intent.action == null) return
        if (intent.getBooleanExtra("INTENT_PROCESSED", false)) return

        val shortcutAction = intent.getStringExtra("shortcut_action")
        if (shortcutAction != null) {
            intent.putExtra("INTENT_PROCESSED", true)
            when (shortcutAction) {
                "scan" -> {
                    navController?.navigate(ReceiptScannerRoute()) ?: run { viewModel.shouldOpenReceiptScanner.value = true }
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
            } else if (Intent.ACTION_SEND == action && type?.startsWith("text/") == true && intent.data == null && intent.clipData?.let { it.itemCount > 0 && it.getItemAt(0)?.uri != null } != true) {
                try {
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                        intent.putExtra("INTENT_PROCESSED", true)
                        viewModel.searchAndAddItems(it)
                    }
                } catch (e: Exception) {
                    AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.IMPORT, "Share-Text-Intent fehlgeschlagen (${e.javaClass.simpleName})")
                    onShowMessage("Geteilter Text konnte nicht verarbeitet werden.")
                }
            } else if (Intent.ACTION_SEND == action || Intent.ACTION_SEND_MULTIPLE == action || Intent.ACTION_VIEW == action) {
                try {
                    val uris = mutableListOf<Uri>()

                    if (Intent.ACTION_SEND_MULTIPLE == action) {
                        val streamUris = try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                            }
                        } catch (e: Exception) {
                            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "ACTION_SEND_MULTIPLE EXTRA_STREAM Fehler (${e.javaClass.simpleName})")
                            null
                        }
                        if (streamUris != null) {
                            uris.addAll(streamUris.filterNotNull())
                        }
                    }

                    if (uris.isEmpty()) {
                        val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            try {
                                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                            } catch (e: Exception) {
                                AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "EXTRA_STREAM Parcelable Fehler (${e.javaClass.simpleName})")
                                null
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            try {
                                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                            } catch (e: Exception) {
                                AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "EXTRA_STREAM Legacy Fehler (${e.javaClass.simpleName})")
                                null
                            }
                        }
                        val stringStreamUri = try {
                            intent.getStringExtra(Intent.EXTRA_STREAM)?.let { Uri.parse(it) }
                        } catch (e: Exception) {
                            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "EXTRA_STREAM String-URI Fehler (${e.javaClass.simpleName})")
                            null
                        }
                        val clip = intent.clipData
                        val clipFirstUri = if (clip != null && clip.itemCount > 0) clip.getItemAt(0)?.uri else null
                        val singleUri = intent.data ?: streamUri ?: stringStreamUri ?: clipFirstUri

                        if (singleUri != null) {
                            uris.add(singleUri)
                        }
                    }

                    val clipData = intent.clipData
                    if (uris.isEmpty() && clipData != null && clipData.itemCount > 0) {
                        for (i in 0 until clipData.itemCount) {
                            clipData.getItemAt(i)?.uri?.let { uris.add(it) }
                        }
                    }

                    if (uris.isNotEmpty()) {
                        intent.putExtra("INTENT_PROCESSED", true)
                        val cachedUris = withContext(Dispatchers.IO) {
                            val resultUris = mutableListOf<Uri>()
                            for ((index, uri) in uris.withIndex()) {
                                currentCoroutineContext().ensureActive()
                                try {
                                    context.grantUriPermission(context.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                } catch (e: Exception) {
                                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "URI-Berechtigung Hinweis (${e.javaClass.simpleName})")
                                }

                                val mimeType = try {
                                    context.contentResolver.getType(uri) ?: type ?: ""
                                } catch (e: Exception) {
                                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "MIME-Typ-Abfrage fehlgeschlagen (${e.javaClass.simpleName})")
                                    type ?: ""
                                }
                                val isPdf = mimeType == "application/pdf" ||
                                            uri.toString().lowercase().endsWith(".pdf") ||
                                            isPdfStream(context, uri)

                                val fileName = if (isPdf) "shared_receipt_$index.pdf" else "shared_receipt_$index.jpg"
                                val cachedFile = copyUriToCacheSync(context, uri, fileName)

                                if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0) {
                                    Log.d("ReceiptDebug", "Kassenbon erfolgreich gecacht: ${cachedFile.absolutePath} (${cachedFile.length()} Bytes)")
                                    resultUris.add(Uri.fromFile(cachedFile))
                                } else {
                                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "Geteilte Datei konnte nicht in den Cache kopiert werden.")
                                }
                            }
                            resultUris
                        }

                        // FIX: Redundante doppelte OCR-Verarbeitung über ReceiptScanViewModel entfernt
                        if (cachedUris.size == 1) {
                            val cachedUri = cachedUris.first()
                            val isPdf = withContext(Dispatchers.IO) {
                                isPdfStream(context, cachedUri) || cachedUri.toString().lowercase().endsWith(".pdf")
                            }
                            when {
                                isPdf -> viewModel.importFromPdf(context, cachedUri)
                                else -> viewModel.importFromImage(context, cachedUri)
                            }
                        } else if (cachedUris.size > 1) {
                            viewModel.importMultipleFiles(context, cachedUris)
                        } else {
                            onShowMessage("Geteilte Datei konnte nicht gelesen werden.")
                        }
                    }
                } catch (e: SecurityException) {
                    AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.IMPORT, "Share-Intent Zugriff verweigert (SecurityException)")
                    onShowMessage("Kein Zugriff auf die geteilte Datei.")
                } catch (e: IllegalArgumentException) {
                    AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.IMPORT, "Share-Intent ungültige Datei (IllegalArgumentException)")
                    onShowMessage("Ungültige Datei empfangen.")
                } catch (e: java.io.IOException) {
                    AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.IMPORT, "Share-Intent Lesefehler (IOException)")
                    onShowMessage("Datei konnte nicht gelesen werden.")
                } catch (e: OutOfMemoryError) {
                    AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.IMPORT, "Share-Intent Speicher knapp (OutOfMemoryError)")
                    onShowMessage("Datei ist zu groß zum Verarbeiten.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.IMPORT, "Share-Intent Fehler (${e.javaClass.simpleName})")
                    onShowMessage("Fehler beim Empfangen des Kassenbons.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.IMPORT, "Intent-Verarbeitung fehlgeschlagen (${e.javaClass.simpleName})")
            Log.w("ShareIntent", e.javaClass.simpleName)
            onShowMessage("Fehler beim Empfangen des Kassenbons.")
        }
    }

    private suspend fun copyUriToCacheSync(context: Context, uri: Uri, fileName: String): File? = withContext(Dispatchers.IO) {
        val cacheFile = File(context.cacheDir, fileName)
        try {
            currentCoroutineContext().ensureActive()
            if (cacheFile.exists()) {
                cacheFile.delete()
            }
            val openStream: () -> java.io.InputStream? = {
                // FIX: Pfad einmal lesen, sonst weiterhin den ContentResolver verwenden.
                val p = uri.path
                if (uri.scheme == "file" && p != null) {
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
                            } catch (e: Exception) {
                                AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "FileInputStream Fallback fehlgeschlagen (${e.javaClass.simpleName})")
                            }
                        }
                    }
                    stream ?: try {
                        context.contentResolver.openInputStream(uri)
                    } catch (e: Exception) {
                        AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "ContentResolver openInputStream fehlgeschlagen (${e.javaClass.simpleName})")
                        null
                    }
                } else {
                    context.contentResolver.openInputStream(uri)
                }
            }
            openStream()?.use { input ->
                FileOutputStream(cacheFile).use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead = input.read(buffer)
                    while (bytesRead != -1) {
                        currentCoroutineContext().ensureActive()
                        output.write(buffer, 0, bytesRead)
                        bytesRead = input.read(buffer)
                    }
                }
            }
            if (cacheFile.exists() && cacheFile.length() > 0) cacheFile else {
                if (cacheFile.exists()) cacheFile.delete()
                null
            }
        } catch (e: CancellationException) {
            try {
                if (cacheFile.exists() && !cacheFile.delete()) Log.w("ShareCache", "Cleanup failed")
            } catch (cleanup: Exception) {
                Log.w("ShareCache", cleanup.javaClass.simpleName)
            }
            throw e
        } catch (e: Throwable) {
            try {
                if (cacheFile.exists() && !cacheFile.delete()) Log.w("ShareCache", "Cleanup failed")
            } catch (cleanup: Exception) {
                Log.w("ShareCache", cleanup.javaClass.simpleName)
            }
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.IMPORT, "Cache-Kopie fehlgeschlagen (${e.javaClass.simpleName})")
            Log.w("ShareCache", e.javaClass.simpleName)
            null
        }
    }
}

// FIX: Navigation vollständig auf typensichere Jetpack Navigation 3 (@Serializable) migriert.
@Composable
fun AppNavHost(
    navController: NavHostController,
    fridgeViewModel: FridgeViewModel,
    settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModelFactory(LocalContext.current)),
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
                        salt = it.salt,
                        allergens = it.allergens.ifEmpty { null }
                    )
                }
            }
            val initialMeta = remember(item?.notes) {
                Triple(
                    com.example.myapplication.data.ProductSourceMetadata.extractSourceName(item?.notes),
                    com.example.myapplication.data.ProductSourceMetadata.extractSourceType(item?.notes),
                    com.example.myapplication.data.ProductSourceMetadata.extractIngredientsText(item?.notes)
                )
            }
            val resolvedMeta by androidx.compose.runtime.produceState(initialValue = initialMeta, item?.id, item?.notes, item?.barcode) {
                value = initialMeta
                if (item != null && initialMeta.first.isNullOrBlank() && !item.barcode.isNullOrBlank()) {
                    value = fridgeViewModel.resolveProductMetadataForDetail(item)
                }
            }
            ProductDetailScreen(
                product = productEntity,
                imageUrl = item?.imageUrl,
                onBack = { navController.popBackStack() },
                sourceName = resolvedMeta.first,
                sourceType = resolvedMeta.second,
                ingredientsText = resolvedMeta.third
            )
        }
        composable<SettingsRoute> {
            val context = LocalContext.current
            var showSettingsHelp by remember { mutableStateOf(false) }
            var showSettingsWebCompanion by remember { mutableStateOf(false) }
            SettingsScreen(
                viewModel = fridgeViewModel,
                settingsViewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
                onOpenHelp = { showSettingsHelp = true },
                onStartTour = {
                    fridgeViewModel.shouldStartTour.value = true
                    navController.popBackStack()
                },
                onExportBackup = { fridgeViewModel.exportBackup(context) },
                onOpenWebCompanion = { showSettingsWebCompanion = true },
                onClearInventory = { fridgeViewModel.clearInventory() },
                onNavigateToReceiptScanner = {
                    navController.navigate(ReceiptScannerRoute(autoFetchEmails = true))
                }
            )
            if (showSettingsWebCompanion) {
                com.example.myapplication.ui.WebCompanionDialog(
                    viewModel = fridgeViewModel,
                    onDismiss = { showSettingsWebCompanion = false }
                )
            }
            if (showSettingsHelp) {
                com.example.myapplication.ui.help.HelpDialog(
                    onDismiss = { showSettingsHelp = false },
                    onStartTour = {
                        showSettingsHelp = false
                        fridgeViewModel.shouldStartTour.value = true
                        navController.popBackStack()
                    }
                )
            }
        }
        composable<ReceiptScannerRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<ReceiptScannerRoute>()
            ReceiptScannerScreen(
                autoFetchEmails = route.autoFetchEmails,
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
