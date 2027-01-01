// FIX: Autonome 7-Phasen-Prüf- und Optimierungsschleife inkl. USB-ADB-Verifikation und In-App-Anleitung durchgeführt.
// FIX: Header-Layout für vollständige "FoodRadar"-Anzeige korrigiert, "+ Hinzufügen"-Button auf halbtransparentes Glassmorphism umgestellt und per ADB-Screenshot-Loop auf dem Handy verifiziert.
// FIX: Haptisches Feedback (Haptic Glass) für 3D-Buttons integriert
// FIX: Einfarbigen Tint aus der Navigation entfernt (Color.Unspecified), um echte mehrfarbige 3D-Icons anzuzeigen.
// FIX: Untere Navigationsleiste in ein modernes, schwebendes 3D-Design mit dynamischen Farben und Icons umgebaut.
// FIX: App Shortcuts (Quick Actions) für Kassenbon-Scan und Einkaufsliste via Manifest und Intent-Handling implementiert.
package com.example.myapplication.ui

import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.compose.ui.res.stringResource
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalMall
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.BakeryDining
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Egg
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SetMeal
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.InputChip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.navigation.NavHostController
import coil.compose.SubcomposeAsyncImage
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.data.InventoryFilters
import com.example.myapplication.MarketDictionaryHelper
import com.example.myapplication.R
import com.example.myapplication.ScannerActivity
import com.example.myapplication.SettingsViewModel
import com.example.myapplication.data.ChefkochHelper
import com.example.myapplication.data.ConsumedItem
import com.example.myapplication.data.FoodCategory
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.MealPlan
import com.example.myapplication.data.Product
import com.example.myapplication.data.SeasonHelper
import com.example.myapplication.data.ShoppingItem
import com.example.myapplication.data.StatisticsHelper
import com.example.myapplication.data.StatisticsTimeFrame
import com.example.myapplication.data.WastedItem
import com.example.myapplication.data.buildProspektUrl
import com.example.myapplication.navigation.DetailRoute
import com.example.myapplication.navigation.HomeRoute
import com.example.myapplication.navigation.OffersRoute
import com.example.myapplication.navigation.PlanRoute
import com.example.myapplication.navigation.ReceiptScannerRoute
import com.example.myapplication.navigation.SettingsRoute
import com.example.myapplication.navigation.ShoppingRoute
import com.example.myapplication.navigation.StatisticsRoute
import com.example.myapplication.ui.components.FloatingAddButton
import com.example.myapplication.ui.help.HelpDialog
import com.example.myapplication.ui.help.OnboardingOverlay
import com.example.myapplication.ui.screens.OffersScreen
import com.example.myapplication.ui.screens.ProspektWebViewDialog
import com.example.myapplication.ui.screens.ReceiptScannerScreen
import com.example.myapplication.ui.screens.SettingsScreen
import com.example.myapplication.ui.screens.openProspektInCustomTab
import com.example.myapplication.web.WebCompanionServer
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToInt

fun getFavoriteIconVector(iconName: String): ImageVector {
    return when (iconName) {
        "Star", "star" -> Icons.Default.Star
        "Heart", "heart" -> Icons.Default.FavoriteBorder
        "Favorite", "favorite" -> Icons.Default.Favorite
        "Bookmark", "bookmark" -> Icons.Default.Bookmark
        "PushPin", "pushpin" -> Icons.Default.PushPin
        "WorkspacePremium", "premium", "krone" -> Icons.Default.WorkspacePremium
        "LocalFireDepartment", "flamme", "fire" -> Icons.Default.LocalFireDepartment
        "Lightbulb", "lightbulb" -> Icons.Default.Lightbulb
        "CheckCircle", "check" -> Icons.Default.CheckCircle
        "ShoppingBag", "shopping_bag" -> Icons.Default.ShoppingBag
        "LocalMall", "mall" -> Icons.Default.LocalMall
        "Loyalty", "loyalty" -> Icons.Default.Loyalty
        "Diamond", "diamond" -> Icons.Default.Diamond
        "Celebration", "celebration" -> Icons.Default.Celebration
        "Eco", "eco" -> Icons.Default.Eco
        else -> Icons.Default.Star
    }
}

fun executeCardAction(action: String, item: FridgeItem, viewModel: FridgeViewModel, onEdit: () -> Unit) {
    when (action) {
        "Verbraucht" -> viewModel.consumeItem(item)
        "Müll" -> viewModel.wasteItem(item)
        "Löschen" -> viewModel.removeItem(item)
        "Geöffnet", "Offen" -> viewModel.markAsOpened(item)
        "Favorit" -> viewModel.toggleFavorite(item)
        "Bearbeiten" -> onEdit()
    }
}

fun getActionIconAndColor(action: String): Pair<ImageVector, Color> {
    return when (action) {
        "Verbraucht" -> Pair(Icons.Default.Check, Color(0xFF2E7D32))
        "Müll" -> Pair(Icons.Default.Delete, Color(0xFFD32F2F))
        "Löschen" -> Pair(Icons.Default.DeleteForever, Color(0xFFB71C1C))
        "Geöffnet", "Offen" -> Pair(Icons.Default.Schedule, Color(0xFFF57C00))
        "Favorit" -> Pair(Icons.Default.Star, Color(0xFFFFB300))
        "Bearbeiten" -> Pair(Icons.Default.Edit, Color(0xFF1976D2))
        else -> Pair(Icons.Default.Check, Color(0xFF2E7D32))
    }
}



// FIX: Navigation vollständig auf typensichere Jetpack Navigation 3 (@Serializable) migriert.
@Composable
fun RefrigeratorApp(fridgeViewModel: FridgeViewModel, navController: NavHostController? = null) {
    if (navController != null) {
        com.example.myapplication.AppNavHost(navController = navController, fridgeViewModel = fridgeViewModel)
    } else {
        MainScreenContent(fridgeViewModel = fridgeViewModel)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreenContent(
    fridgeViewModel: FridgeViewModel,
    navController: NavHostController? = null,
    initialTab: Int = 0
) {
    val context = LocalContext.current
    val tutorialCompleted = remember {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("tutorial_completed", false)
    }
    var showTutorial by remember { mutableStateOf(!tutorialCompleted) }
    // FIX: FAB auf Statistik und Plan/Reste ausgeblendet bzw. auf Heute kompakt, Budget-Anpassen & Filter/Sortieren-Chips ohne Abschneiden gelayoutet, Chefkoch-WebView mit ViewModel verknüpft.
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }
    var planSubTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(initialTab) {
        selectedTab = initialTab
    }
    val chefkochUrl by com.example.myapplication.data.ChefkochHelper.currentChefkochUrl.collectAsState()
    val activeChefkochUrl = chefkochUrl
    if (activeChefkochUrl != null) {
        com.example.myapplication.ui.screens.ProspektWebViewDialog(
            storeName = "Chefkoch.de",
            url = activeChefkochUrl,
            viewModel = fridgeViewModel,
            onDismiss = { com.example.myapplication.data.ChefkochHelper.currentChefkochUrl.value = null }
        )
    }
    var isBottomBarExpanded by rememberSaveable { mutableStateOf(true) }
    var showMenu by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showReceiptScanner by remember { mutableStateOf(false) }
    var showReceiptScannerAutoEmail by remember { mutableStateOf(false) }
    var showOffers by remember { mutableStateOf(false) }
    var showWebCompanion by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var itemForInfoDialog by remember { mutableStateOf<FridgeItem?>(null) }

    LaunchedEffect(fridgeViewModel.targetSelectedTab.value) {
        fridgeViewModel.targetSelectedTab.value?.let { target ->
            selectedTab = target
            fridgeViewModel.targetSelectedTab.value = null
        }
    }

    LaunchedEffect(fridgeViewModel.shouldOpenReceiptScanner.value) {
        if (fridgeViewModel.shouldOpenReceiptScanner.value) {
            showReceiptScannerAutoEmail = false
            showReceiptScanner = true
            fridgeViewModel.shouldOpenReceiptScanner.value = false
        }
    }

    // FIX: App-Tour aus Einstellungen/Handbuch direkt auf dem Dashboard starten
    LaunchedEffect(fridgeViewModel.shouldStartTour.value) {
        if (fridgeViewModel.shouldStartTour.value) {
            selectedTab = 0
            showTutorial = true
            fridgeViewModel.shouldStartTour.value = false
        }
    }

    val inventoryNow by produceState(System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(30_000L)
            value = System.currentTimeMillis()
        }
    }
    val allItems by fridgeViewModel.allFridgeItems.collectAsState(initial = emptyList())
    val displayedItems = remember(
        inventoryNow,
        fridgeViewModel.filterFavoritesOnly.value,
        allItems, 
        fridgeViewModel.currentHouseholdId.value,
        fridgeViewModel.searchInput.value,
        fridgeViewModel.filterExpiryDays.intValue,
        fridgeViewModel.filterCategory.value,
        fridgeViewModel.filterLocation.value,
        fridgeViewModel.sortOrder.value
    ) {
        allItems.filter { item ->
            val matchesHousehold = item.householdId == fridgeViewModel.currentHouseholdId.value || fridgeViewModel.currentHouseholdId.value == "default"
            val matchesSearch = InventoryFilters.matchesSearch(
                fridgeViewModel.searchInput.value, item.name, item.brand, item.barcode
            )
            val matchesExpiry = InventoryFilters.matchesExpiry(
                item.expiryDate, fridgeViewModel.filterExpiryDays.intValue, inventoryNow
            )

            val matchesCategoryFilter = when (fridgeViewModel.filterCategory.value) {
                null, "Alle Kategorien" -> true
                "Protein" -> item.protein >= 10.0
                "LowCarb" -> item.sugar in 0.0..5.0
                "Vegan" -> item.isVegan
                else -> item.category.equals(fridgeViewModel.filterCategory.value, ignoreCase = true)
            }
            
            val locFilter = fridgeViewModel.filterLocation.value
            val matchesLocation = if (locFilter == "BALD_ABLAUFEND") {
                InventoryFilters.matchesExpiry(item.expiryDate, 3, inventoryNow)
            } else {
                locFilter == null || item.storageLocation.equals(locFilter, ignoreCase = true)
            }
            
            matchesHousehold && matchesSearch && matchesExpiry && matchesCategoryFilter && matchesLocation &&
                InventoryFilters.matchesFavorite(fridgeViewModel.filterFavoritesOnly.value, item.isFavorite)
        }.let { filtered ->
            when (fridgeViewModel.sortOrder.value) {
                "name" -> filtered.sortedBy { it.name.lowercase() }
                "price" -> filtered.sortedByDescending { it.price }
                "category" -> filtered.sortedBy { it.category }
                "protein" -> filtered.sortedByDescending { it.protein }
                else -> filtered.sortedBy { it.expiryDate ?: Long.MAX_VALUE }
            }
        }
    }

    val wastedItems by fridgeViewModel.wastedItems.collectAsState(initial = emptyList())
    val consumedItems by fridgeViewModel.consumedItems.collectAsState(initial = emptyList())
    val mealPlans by fridgeViewModel.mealPlans.collectAsState(initial = emptyList())
    val shoppingItems by fridgeViewModel.allShoppingItems.collectAsState(initial = emptyList())

    val receiptScannerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val json = result.data?.getStringExtra("SCAN_RESULTS")
            val imagePaths = result.data?.getStringArrayListExtra("SCAN_BITMAP_PATHS")
            val imagePath = result.data?.getStringExtra("SCAN_BITMAP_PATH")
            val scannedTotal = result.data?.getDoubleExtra("SCAN_DETECTED_TOTAL", 0.0) ?: 0.0
            val scannedDeposit = result.data?.getDoubleExtra("SCAN_DEPOSIT_SUM", 0.0) ?: 0.0
            val scannedDiscount = result.data?.getDoubleExtra("SCAN_DISCOUNT_SUM", 0.0) ?: 0.0
            val scannedPurchaseDate = result.data?.getLongExtra("SCAN_PURCHASE_DATE", System.currentTimeMillis()) ?: System.currentTimeMillis()
            val scannedDateDetected = result.data?.getBooleanExtra("SCAN_DATE_DETECTED", false) ?: false
            val scannedOverlapRemoved = result.data?.getIntExtra("SCAN_OVERLAP_REMOVED", 0) ?: 0
            val scannedStitchedText = result.data?.getStringExtra("SCAN_STITCHED_TEXT") ?: ""

            val decodedPages = when {
                !imagePaths.isNullOrEmpty() -> imagePaths.mapNotNull { BitmapFactory.decodeFile(it) }
                imagePath != null -> listOfNotNull(BitmapFactory.decodeFile(imagePath))
                else -> emptyList()
            }
            if (decodedPages.isNotEmpty()) {
                fridgeViewModel.receiptBitmap.value = decodedPages.first()
                fridgeViewModel.receiptPageBitmaps.value = decodedPages
            }
            fridgeViewModel.detectedReceiptTotal.value = scannedTotal
            fridgeViewModel.detectedDepositSum.value = scannedDeposit
            fridgeViewModel.detectedDiscountSum.value = scannedDiscount
            fridgeViewModel.detectedPurchaseDate.value = scannedPurchaseDate
            fridgeViewModel.isPurchaseDateDetected.value = scannedDateDetected
            fridgeViewModel.removedOverlapCount.intValue = scannedOverlapRemoved
            fridgeViewModel.stitchedReceiptText.value = scannedStitchedText
            
            if (json != null) {
                val type = object : TypeToken<List<Product>>() {}.type
                val products: List<Product> = Gson().fromJson(json, type)
                
                // Wir nehmen einen Hash über alle Produkte, um den Beleg zu identifizieren
                val contentHash = products.joinToString { it.name }.hashCode().toString()
                fridgeViewModel.handleScannedProducts(products, "SCAN_$contentHash")
            }
        }
    }

    val tutorialTargets = remember { mutableStateMapOf<String, Rect>() }

    val scannerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val barcode = result.data?.getStringExtra("SCANNED_BARCODE")
            if (barcode != null) {
                fridgeViewModel.fetchProductDetails(barcode) { item ->
                    if (item != null) fridgeViewModel.addItem(item)
                    else Toast.makeText(context, "Unbekannter Artikel", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val multiScanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val barcodes = result.data?.getStringArrayListExtra("SCAN_RESULTS")
                ?: result.data?.getStringArrayExtra("SCANNED_BARCODES")?.toList()
            if (!barcodes.isNullOrEmpty()) {
                barcodes.forEach { code ->
                    fridgeViewModel.fetchProductDetails(code) { item ->
                        if (item != null) fridgeViewModel.addItem(item)
                        else Toast.makeText(context, "Barcode $code unbekannt", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val docScannerOptions = remember {
        GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
    }
    val docScanner = remember { GmsDocumentScanning.getClient(docScannerOptions) }

    val docScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pages = scanResult?.pages ?: emptyList()
            if (pages.isNotEmpty()) {
                val uris = pages.map { it.imageUri }
                if (uris.size == 1) {
                    fridgeViewModel.importFromImage(context, uris.first())
                } else {
                    fridgeViewModel.importMultipleFiles(context, uris)
                }
            }
        }
    }

    val photoScanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            fridgeViewModel.analyzePhotoForItems(bitmap)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            if (uris.size == 1) {
                val uri = uris.first()
                if (fridgeViewModel.isPdf(context, uri)) fridgeViewModel.importFromPdf(context, uri)
                else fridgeViewModel.importFromImage(context, uri)
            } else {
                fridgeViewModel.importMultipleFiles(context, uris)
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { fridgeViewModel.processVoiceInput(it) }
        }
    }

    val dealAlertItem = fridgeViewModel.dealAlertItem.value
    var showFabSheet by remember { mutableStateOf(false) }
    var isFabExpanded by remember { mutableStateOf(true) }
    var itemToEditForSheet by remember { mutableStateOf<FridgeItem?>(null) }
    var showItemSheet by remember { mutableStateOf(false) }
    // FIX: Automatisches Produktrückruf-Warnsystem (BVL) mit rotem Warndreieck und Detail-Dialog integriert.
    var selectedRecallItem by remember { mutableStateOf<FridgeItem?>(null) }
    
    val showOfferAlert by fridgeViewModel.showOfferAlert
    val currentOffers = fridgeViewModel.currentOffers

    var showLocationDialog by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { coarseGranted ->
        if (coarseGranted) {
            fridgeViewModel.refreshLocationFromGps(context)
        } else {
            Toast.makeText(context, "Standort-Berechtigung verweigert. Standard-PLZ (${fridgeViewModel.userZipCode.value}) aktiv.", Toast.LENGTH_SHORT).show()
        }
    }

    val backgroundState by com.example.myapplication.data.BackgroundTaskMonitor.state.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                Column {
                    TopBarWithSearch(
                        viewModel = fridgeViewModel,
                        onBarcodeClick = { scannerLauncher.launch(Intent(context, ScannerActivity::class.java)) },
                        onPositioned = { k, r -> tutorialTargets[k] = r },
                        onOpenSettings = {
                            if (navController != null) navController.navigate(SettingsRoute)
                            else showSettings = true
                        },
                        onOpenOffers = {
                            if (navController != null) navController.navigate(OffersRoute)
                            else showOffers = true
                        },
                        onOpenHelp = { showHelp = true },
                        onScanReceipt = {
                            if (navController != null) navController.navigate(ReceiptScannerRoute())
                            else {
                                showReceiptScannerAutoEmail = false
                                showReceiptScanner = true
                            }
                        }
                    )
                    BackgroundActivityBanner(state = backgroundState)
                }
            },
            bottomBar = {
                val viewConfig = remember { ViewConfiguration.get(context) }
                val touchSlop = remember { viewConfig.scaledTouchSlop.toFloat() }
                val minFlingVelocity = remember { viewConfig.scaledMinimumFlingVelocity.toFloat() }

                // FIX: Einfarbigen Tint aus der Navigation entfernt (Color.Unspecified), um echte mehrfarbige 3D-Icons anzuzeigen.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    // Ausgeklappte Navigationsleiste (Floating 3D Premium)
                    AnimatedVisibility(
                        visible = isBottomBarExpanded,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(animationSpec = tween(200)),
                        exit = shrinkVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) + fadeOut(animationSpec = tween(150))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(elevation = 16.dp, shape = RoundedCornerShape(24.dp), clip = false)
                                    .clip(RoundedCornerShape(24.dp))
                                    .border(
                                        BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        ),
                                        RoundedCornerShape(24.dp)
                                    ),
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 8.dp,
                                shadowElevation = 16.dp
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    // Eleganter Einklapp-Griff oberhalb der Navigationsleiste
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { isBottomBarExpanded = false }
                                            .padding(top = 6.dp, bottom = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(36.dp)
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                                        )
                                    }

                                    NavigationBar(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onGloballyPositioned { tutorialTargets["nav_bar"] = Rect(it.positionInRoot(), it.size.toSize()) }
                                            .pointerInput(Unit) {
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(requireUnconsumed = false)
                                                    val velocityTracker = VelocityTracker()
                                                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                                                    var totalDragY = 0f

                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                        val deltaY = change.position.y - change.previousPosition.y
                                                        totalDragY += deltaY
                                                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                                                        if (change.changedToUp()) {
                                                            val velocity = velocityTracker.calculateVelocity()
                                                            val vy = velocity.y
                                                            if (totalDragY < -touchSlop && (vy < -minFlingVelocity || abs(totalDragY) > touchSlop * 1.5f)) {
                                                                showFabSheet = true
                                                            } else if (totalDragY > touchSlop && (vy > minFlingVelocity || abs(totalDragY) > touchSlop * 1.5f)) {
                                                                isBottomBarExpanded = false
                                                            }
                                                            break
                                                        }
                                                    }
                                                }
                                            },
                                        containerColor = Color.Transparent,
                                        tonalElevation = 0.dp
                                    ) {
                                        val navItemColors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color.Unspecified,
                                            unselectedIconColor = Color.Unspecified,
                                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            unselectedTextColor = MaterialTheme.colorScheme.outline
                                        )

                                        val tab0Scale by animateFloatAsState(
                                            targetValue = if (selectedTab == 0) 1.15f else 1.0f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                            label = "tab0Scale"
                                        )
                                        val tab1Scale by animateFloatAsState(
                                            targetValue = if (selectedTab == 1) 1.15f else 1.0f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                            label = "tab1Scale"
                                        )
                                        val tab2Scale by animateFloatAsState(
                                            targetValue = if (selectedTab == 2) 1.15f else 1.0f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                            label = "tab2Scale"
                                        )
                                        val tab3Scale by animateFloatAsState(
                                            targetValue = if (selectedTab == 3) 1.15f else 1.0f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                            label = "tab3Scale"
                                        )

                                        NavigationBarItem(
                                            selected = selectedTab == 0,
                                            onClick = {
                                                selectedTab = 0
                                                navController?.navigate(HomeRoute) {
                                                    popUpTo<HomeRoute> { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_nav_vorrat),
                                                    contentDescription = null,
                                                    tint = Color.Unspecified,
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .scale(tab0Scale)
                                                )
                                            },
                                            label = {
                                                // FIX: stringResource mit maxLines = 1, softWrap = false und TextOverflow.Ellipsis zur Verhinderung von Zeilenumbrüchen (z.B. span. Estadísticas).
                                                Text(
                                                    text = stringResource(R.string.nav_vorrat),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            colors = navItemColors
                                        )
                                        NavigationBarItem(
                                            selected = selectedTab == 1,
                                            onClick = {
                                                selectedTab = 1
                                                fridgeViewModel.clearShoppingBadge()
                                                navController?.navigate(ShoppingRoute) {
                                                    popUpTo<HomeRoute> { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                val shoppingBadgeCount by fridgeViewModel.newlyAddedShoppingCount.collectAsState()
                                                BadgedBox(
                                                    badge = {
                                                        if (shoppingBadgeCount > 0) {
                                                            Badge {
                                                                Text(if (shoppingBadgeCount > 99) "99+" else shoppingBadgeCount.toString())
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        painter = painterResource(id = R.drawable.ic_nav_einkauf),
                                                        contentDescription = null,
                                                        tint = Color.Unspecified,
                                                        modifier = Modifier
                                                            .size(26.dp)
                                                            .scale(tab1Scale)
                                                    )
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(R.string.nav_einkauf),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            colors = navItemColors
                                        )
                                        NavigationBarItem(
                                            selected = selectedTab == 2,
                                            onClick = {
                                                selectedTab = 2
                                                navController?.navigate(PlanRoute) {
                                                    popUpTo<HomeRoute> { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_nav_plan),
                                                    contentDescription = null,
                                                    tint = Color.Unspecified,
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .scale(tab2Scale)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(R.string.nav_plan),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            colors = navItemColors
                                        )
                                        NavigationBarItem(
                                            selected = selectedTab == 3,
                                            onClick = {
                                                selectedTab = 3
                                                navController?.navigate(StatisticsRoute) {
                                                    popUpTo<HomeRoute> { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_nav_statistik),
                                                    contentDescription = null,
                                                    tint = Color.Unspecified,
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .scale(tab3Scale)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(R.string.nav_statistik),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            colors = navItemColors
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Eingeklappter Zustand: Extrem kompakter Floating-Pill für maximalen Platz
                    AnimatedVisibility(
                        visible = !isBottomBarExpanded,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(animationSpec = tween(200)),
                        exit = shrinkVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) + fadeOut(animationSpec = tween(150))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier
                                    .clickable { isBottomBarExpanded = true },
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
                                tonalElevation = 6.dp,
                                shadowElevation = 8.dp,
                                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    val currentTabDrawable = when (selectedTab) {
                                        0 -> R.drawable.ic_nav_vorrat
                                        1 -> R.drawable.ic_nav_einkauf
                                        2 -> R.drawable.ic_nav_plan
                                        else -> R.drawable.ic_nav_statistik
                                    }
                                    val currentTabTitle = when (selectedTab) {
                                        0 -> "Vorrat"
                                        1 -> "Einkauf"
                                        2 -> "Plan"
                                        else -> "Statistik"
                                    }

                                    Icon(
                                        painter = painterResource(id = currentTabDrawable),
                                        contentDescription = null,
                                        tint = Color.Unspecified,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = currentTabTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Default.ExpandLess,
                                        contentDescription = "Leiste ausklappen",
                                        tint = fridgeViewModel.themeColor.value,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                // FIX: FAB auf Statistik (Tab 3), Einkaufsliste (Tab 1) und Plan -> Reste (Tab 2/Sub 2) ausblenden; auf Plan -> Heute kompakt darstellen.
                val showFab = selectedTab == 0 || (selectedTab == 2 && planSubTab != 2)
                val fabExpanded = if (selectedTab == 2 && planSubTab == 0) false else isFabExpanded
                if (showFab) {
                    FloatingAddButton(
                        onClick = { showFabSheet = true },
                        modifier = Modifier.onGloballyPositioned {
                            tutorialTargets["scan_btn"] = Rect(it.positionInRoot(), it.size.toSize())
                        },
                        expanded = fabExpanded
                    )
                }
            }
        ) { paddingValues ->
            Column(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
                AnimatedContent(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    targetState = selectedTab,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                    },
                    label = "main_screen_tab_transition"
                ) { tab ->
                    when (tab) {
                    0 -> {
                        val listState = rememberLazyListState()
                        val uiConfig = com.example.myapplication.data.LocalUiAppearanceConfig.current
                        val allUnfilteredItems by fridgeViewModel.allFridgeItems.collectAsState(initial = emptyList())
                        val viewConfig = remember { ViewConfiguration.get(context) }
                        val touchSlop = remember { viewConfig.scaledTouchSlop.toFloat() }
                        val minFlingVelocity = remember { viewConfig.scaledMinimumFlingVelocity.toFloat() }
                        var accumulatedUpDrag by remember { mutableFloatStateOf(0f) }
                        var filterHeaderVisible by remember { mutableStateOf(true) }

                        LaunchedEffect(uiConfig.autoCollapseFilterOnScroll) {
                            if (!uiConfig.autoCollapseFilterOnScroll) {
                                filterHeaderVisible = true
                            }
                        }

                        LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
                            isFabExpanded = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60
                            if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 24) {
                                filterHeaderVisible = true
                            }
                        }

                        val listSwipeUpConnection = remember(listState, uiConfig.autoCollapseFilterOnScroll) {
                            object : NestedScrollConnection {
                                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                    if (uiConfig.autoCollapseFilterOnScroll) {
                                        if (available.y < -16f && listState.firstVisibleItemIndex > 0) {
                                            filterHeaderVisible = false
                                        } else if (available.y > 12f) {
                                            filterHeaderVisible = true
                                        }
                                    } else if (!filterHeaderVisible) {
                                        filterHeaderVisible = true
                                    }
                                    if (available.y > 0) {
                                        accumulatedUpDrag = 0f
                                    }
                                    return Offset.Zero
                                }

                                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                                    if (!listState.canScrollForward && available.y < 0) {
                                        accumulatedUpDrag += -available.y
                                        if (accumulatedUpDrag > touchSlop * 3.5f) {
                                            accumulatedUpDrag = 0f
                                            showFabSheet = true
                                        }
                                    }
                                    return Offset.Zero
                                }

                                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                                    if (!listState.canScrollForward && available.y < -minFlingVelocity) {
                                        showFabSheet = true
                                    }
                                    accumulatedUpDrag = 0f
                                    return super.onPostFling(consumed, available)
                                }
                            }
                        }

                        val effectiveHeaderVisible = !uiConfig.autoCollapseFilterOnScroll || filterHeaderVisible

                        Column(modifier = Modifier.fillMaxSize()) {
                            AnimatedVisibility(
                                visible = effectiveHeaderVisible,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onGloballyPositioned { tutorialTargets["storage_tiles"] = Rect(it.positionInRoot(), it.size.toSize()) },
                                        tonalElevation = 1.dp,
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        FilterAndSortSection(fridgeViewModel, displayedItems.size)
                                    }
                                    if (uiConfig.showUrgencySummaryCards) {
                                        UrgencySummaryCardsRow(
                                            allItems = allUnfilteredItems,
                                            viewModel = fridgeViewModel
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                when (fridgeViewModel.viewMode.value) {
                                    "grid" -> {
                                        LazyVerticalGrid(
                                            columns = GridCells.Fixed(2),
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            item(span = { GridItemSpan(2) }) { Spacer(Modifier.height(4.dp)) }
                                            items(displayedItems, key = { it.id }) { item ->
                                                FridgeItemGridCard(
                                                    item = item,
                                                    viewModel = fridgeViewModel,
                                                    onEdit = { itemToEditForSheet = item; showItemSheet = true },
                                                    onLongClick = { itemForInfoDialog = item }
                                                )
                                            }
                                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) { Spacer(Modifier.height(140.dp)) }
                                        }
                                    }
                                    "gallery" -> {
                                        LazyVerticalGrid(
                                            columns = GridCells.Adaptive(minSize = 120.dp),
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(4.dp)) }
                                            items(displayedItems, key = { it.id }) { item ->
                                                FridgeItemGalleryCard(
                                                    item = item,
                                                    viewModel = fridgeViewModel,
                                                    onEdit = { itemToEditForSheet = item; showItemSheet = true },
                                                    onLongClick = { itemForInfoDialog = item }
                                                )
                                            }
                                            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(140.dp)) }
                                        }
                                    }
                                    "kanban" -> {
                                        KanbanBoardView(
                                            items = displayedItems,
                                            viewModel = fridgeViewModel,
                                            onEdit = { itemToEditForSheet = it; showItemSheet = true },
                                            onLongClick = { itemForInfoDialog = it }
                                        )
                                    }
                                    "carousel" -> {
                                        CarouselView(
                                            items = displayedItems,
                                            viewModel = fridgeViewModel,
                                            onEdit = { itemToEditForSheet = it; showItemSheet = true },
                                            onLongClick = { itemForInfoDialog = it }
                                        )
                                    }
                                    "calendar" -> {
                                        CalendarView(
                                            items = displayedItems,
                                            viewModel = fridgeViewModel,
                                            onEdit = { itemToEditForSheet = it; showItemSheet = true },
                                            onLongClick = { itemForInfoDialog = it }
                                        )
                                    }
                                    "tree" -> {
                                        TreeView(
                                            items = displayedItems,
                                            viewModel = fridgeViewModel,
                                            onEdit = { itemToEditForSheet = it; showItemSheet = true },
                                            onLongClick = { itemForInfoDialog = it }
                                        )
                                    }
                                    "shelf" -> {
                                        // FIX: Echte 3D-Zentralperspektive mit Seitenwänden, Tiefe, 3D-Regalböden und Kontakt-Schatten für stehende Produkte in Kühlschrank und Speisekammer umgesetzt.
                                        ShelfView(
                                            items = displayedItems,
                                            viewModel = fridgeViewModel,
                                            onEdit = { itemToEditForSheet = it; showItemSheet = true },
                                            onLongClick = { itemForInfoDialog = it }
                                        )
                                    }
                                    // Default: "list"
                                    else -> {
                                        val firstItemId = remember(displayedItems) { displayedItems.firstOrNull()?.id }
                                        LazyColumn(
                                            state = listState,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 8.dp)
                                                .nestedScroll(listSwipeUpConnection),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            contentPadding = PaddingValues(top = 4.dp, bottom = 140.dp)
                                        ) {
                                            items(displayedItems, key = { item -> "fridge_item_${item.id}" }) { item ->
                                                val isFirst = (firstItemId == item.id)
                                                Box(
                                                    modifier = Modifier
                                                        .then(
                                                            if (isFirst) Modifier.onGloballyPositioned { tutorialTargets["item_card"] = Rect(it.positionInRoot(), it.size.toSize()) }
                                                            else Modifier
                                                        )
                                                ) {
                                                    val activeRecalls by fridgeViewModel.activeProductRecalls.collectAsState()
                                                    val recall = activeRecalls[item.id]
                                                    ModernFridgeItemCard(
                                                        item = item,
                                                        viewModel = fridgeViewModel,
                                                        isSelected = fridgeViewModel.selectedItems.value.contains(item.id),
                                                        onEdit = { itemToEditForSheet = item; showItemSheet = true },
                                                        onLongClick = {
                                                            if (navController != null) navController.navigate(DetailRoute(item.id))
                                                            else itemForInfoDialog = item
                                                        },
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
                                    }
                                }


                            }
                        }
                    }
                    1 -> ShoppingListScreen(viewModel = fridgeViewModel, items = shoppingItems)
                    2 -> PlanScreen(
                        viewModel = fridgeViewModel,
                        plans = mealPlans,
                        inventory = allItems,
                        onSelectedSubTabChanged = { planSubTab = it }
                    )
                    3 -> StatisticsView(fridgeViewModel, allItems, wastedItems, consumedItems)
                    }
                }
            }
        }

        var inAppProspektDialogState by remember { mutableStateOf<Pair<String, String>?>(null) }

        inAppProspektDialogState?.let { (storeHeader, brochureUrl) ->
            ProspektWebViewDialog(
                storeName = storeHeader,
                url = brochureUrl,
                onDismiss = { inAppProspektDialogState = null }
            )
        }

        if (showOfferAlert && currentOffers.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { fridgeViewModel.showOfferAlert.value = false },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocalOffer,
                                contentDescription = null,
                                tint = fridgeViewModel.themeColor.value,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Angebots-Radar",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.clickable { showLocationDialog = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Place,
                                    contentDescription = "Standort ändern",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Angebote für ${fridgeViewModel.userZipCode.value} ${fridgeViewModel.userCity.value}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Ändern",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                },
                text = {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp)
                    ) {
                        items(currentOffers) { offer ->
                            ElevatedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        inAppProspektDialogState = offer.retailer to offer.getBrochureUrl(fridgeViewModel.userZipCode.value)
                                    },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.elevatedCardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    // FIX: Unbestätigte Prospekt-Hinweise niemals als "0,00 €"-Angebot anzeigen
                                    val isConfirmedOffer = offer.isVerified && offer.price > 0.0
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = if (isConfirmedOffer) {
                                                "${offer.title} ist aktuell bei ${offer.retailer} für ${String.format(Locale.GERMANY, "%.2f €", offer.price)} im Angebot!"
                                            } else {
                                                "${offer.title}: Unbestätigter Hinweis bei ${offer.retailer} – Preis bitte im Prospekt prüfen."
                                            },
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                inAppProspektDialogState = offer.retailer to offer.getBrochureUrl(fridgeViewModel.userZipCode.value)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.padding(start = 6.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Prospekt", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = when (offer.retailer.lowercase()) {
                                                        "kaufland" -> Color(0xFFD32F2F)
                                                        "lidl" -> Color(0xFF1976D2)
                                                        "rewe" -> Color(0xFFC62828)
                                                        "edeka" -> Color(0xFFFBC02D)
                                                        "netto" -> Color(0xFFFF8F00)
                                                        else -> fridgeViewModel.themeColor.value
                                                    }
                                                ) {
                                                    Text(
                                                        text = offer.retailer,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = if (isConfirmedOffer) {
                                                        String.format(Locale.GERMANY, "%.2f €", offer.price)
                                                    } else {
                                                        "Preis unbestätigt"
                                                    },
                                                    color = if (isConfirmedOffer) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = if (isConfirmedOffer) FontWeight.ExtraBold else FontWeight.Medium,
                                                    style = if (isConfirmedOffer) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = if (isConfirmedOffer && offer.validityPeriod.isNotBlank()) {
                                                    "📅 Gültig: ${offer.validityPeriod} • Prospekt öffnen ↗"
                                                } else {
                                                    "ℹ️ ${offer.validityPeriod.ifBlank { "Unbestätigt – im Prospekt prüfen" }} • Prospekt öffnen ↗"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            fridgeViewModel.addToShoppingList(
                                                ShoppingItem(
                                                    name = offer.title,
                                                    priceEstimate = if (isConfirmedOffer) offer.price else 0.0,
                                                    store = offer.retailer
                                                )
                                            )
                                            Toast.makeText(context, "${offer.title} zur Einkaufsliste hinzugefügt", Toast.LENGTH_SHORT).show()
                                        }) {
                                            Icon(
                                                Icons.Default.AddShoppingCart,
                                                contentDescription = "Auf die Liste",
                                                tint = fridgeViewModel.themeColor.value
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { fridgeViewModel.showOfferAlert.value = false },
                        colors = ButtonDefaults.buttonColors(containerColor = fridgeViewModel.themeColor.value)
                    ) {
                        Text("Verstanden", color = Color.White)
                    }
                }
            )
        }

        if (showLocationDialog) {
            var editZip by remember { mutableStateOf(fridgeViewModel.userZipCode.value) }
            var editCity by remember { mutableStateOf(fridgeViewModel.userCity.value) }

            AlertDialog(
                onDismissRequest = { showLocationDialog = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Place, contentDescription = null, tint = fridgeViewModel.themeColor.value)
                        Spacer(Modifier.width(8.dp))
                        Text("Standort für Angebote", fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Wähle deine PLZ, um regionale Prospekte von Kaufland, Lidl, REWE, Netto und Edeka anzuzeigen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = editZip,
                            onValueChange = { editZip = it.filter { c -> c.isDigit() }.take(5) },
                            label = { Text("Postleitzahl (PLZ)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editCity,
                            onValueChange = { editCity = it },
                            label = { Text("Stadt / Ort (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                if (com.example.myapplication.data.LocationHelper.hasLocationPermission(context)) {
                                    fridgeViewModel.refreshLocationFromGps(context)
                                    showLocationDialog = false
                                } else {
                                    locationPermissionLauncher.launch(
                                        com.example.myapplication.data.LocationHelper.REQUIRED_LOCATION_PERMISSION
                                    )
                                    showLocationDialog = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Per GPS automatisch ermitteln")
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (editZip.isNotBlank()) {
                                fridgeViewModel.updateLocation(editZip.trim(), editCity.trim())
                            }
                            showLocationDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = fridgeViewModel.themeColor.value)
                    ) {
                        Text("Speichern")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLocationDialog = false }) {
                        Text("Abbrechen")
                    }
                }
            )
        }

        if (showFabSheet) {
            FabActionBottomSheet(
                onDismiss = { showFabSheet = false },
                onScanBarcode = {
                    showFabSheet = false
                    scannerLauncher.launch(Intent(context, ScannerActivity::class.java))
                },
                onManualInput = {
                    showFabSheet = false
                    itemToEditForSheet = null
                    showItemSheet = true
                },
                onReceiptPhoto = {
                    showFabSheet = false
                    val activity = context as? ComponentActivity
                    if (activity != null) {
                        docScanner.getStartScanIntent(activity)
                            .addOnSuccessListener { intentSender ->
                                docScannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                            }
                            .addOnFailureListener {
                                val intent = Intent(context, com.example.myapplication.KassenzettelScannerActivity::class.java)
                                context.startActivity(intent)
                            }
                    } else {
                        val intent = Intent(context, com.example.myapplication.KassenzettelScannerActivity::class.java)
                        context.startActivity(intent)
                    }
                },
                onReceiptFile = {
                    showFabSheet = false
                    filePickerLauncher.launch("*/*")
                },
                onReceiptEmail = {
                    showFabSheet = false
                    if (navController != null) navController.navigate(ReceiptScannerRoute(autoFetchEmails = true))
                    else {
                        showReceiptScannerAutoEmail = true
                        showReceiptScanner = true
                    }
                },
                onOpenOffers = {
                    showFabSheet = false
                    if (navController != null) navController.navigate(OffersRoute)
                    else showOffers = true
                }
            )
        }

        if (showItemSheet) {
            ItemModalBottomSheet(
                item = itemToEditForSheet,
                viewModel = fridgeViewModel,
                onDismiss = { showItemSheet = false },
                onConfirm = { 
                    if (itemToEditForSheet == null) fridgeViewModel.addItem(it) 
                    else fridgeViewModel.updateItem(it)
                    showItemSheet = false 
                }
            )
        }

        itemForInfoDialog?.let { item ->
            ProductInfoDialog(
                item = item,
                viewModel = fridgeViewModel,
                onDismiss = { itemForInfoDialog = null }
            )
        }

        selectedRecallItem?.let { recallItem ->
            AlertDialog(
                onDismissRequest = { selectedRecallItem = null },
                icon = {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color.Red)
                },
                title = {
                    Text("Produktrückruf", fontWeight = FontWeight.Bold)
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
                        Text("Schließen")
                    }
                }
            )
        }

        dealAlertItem?.let { (item, retailer) ->
            AlertDialog(
                onDismissRequest = { fridgeViewModel.dealAlertItem.value = null },
                title = { Text("Favorit im Angebot") },
                text = { Text("Dein Lieblingsprodukt '$item' ist diese Woche bei $retailer im Angebot!") },
                confirmButton = {
                    Button(onClick = {
                        inAppProspektDialogState = retailer to buildProspektUrl(retailer, item, fridgeViewModel.userZipCode.value)
                        fridgeViewModel.dealAlertItem.value = null
                    }) { Text("Zum Prospekt") }
                },
                dismissButton = {
                    TextButton(onClick = { fridgeViewModel.dealAlertItem.value = null }) { Text("Schließen") }
                }
            )
        }



        if (showSettings) {
            BackHandler { showSettings = false }
            SettingsScreen(
                viewModel = fridgeViewModel,
                onBack = { showSettings = false },
                onOpenHelp = { showSettings = false; showHelp = true },
                onStartTour = { showSettings = false; showTutorial = true },
                onExportBackup = { fridgeViewModel.exportBackup(context) },
                onOpenWebCompanion = { showWebCompanion = true },
                onClearInventory = { fridgeViewModel.clearInventory() },
                onNavigateToReceiptScanner = {
                    showSettings = false
                    showReceiptScanner = true
                }
            )
        }

        if (showReceiptScanner) {
            BackHandler {
                showReceiptScanner = false
                showReceiptScannerAutoEmail = false
            }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                ReceiptScannerScreen(
                    autoFetchEmails = showReceiptScannerAutoEmail,
                    onScanFinished = { products ->
                        if (products.isNotEmpty()) {
                            val contentHash = products.joinToString { it.name }.hashCode().toString()
                            fridgeViewModel.handleScannedProducts(products, "SCAN_$contentHash")
                        }
                        showReceiptScanner = false
                        showReceiptScannerAutoEmail = false
                    },
                    onDismiss = {
                        showReceiptScanner = false
                        showReceiptScannerAutoEmail = false
                    }
                )
            }
        }

        if (showOffers) {
            BackHandler { showOffers = false }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                OffersScreen(
                    viewModel = fridgeViewModel,
                    onBack = { showOffers = false }
                )
            }
        }

        if (showWebCompanion) {
            WebCompanionDialog(
                viewModel = fridgeViewModel,
                onDismiss = { showWebCompanion = false }
            )
        }
        if (showHelp) HelpDialog(
            onDismiss = { showHelp = false },
            onStartTour = {
                showHelp = false
                selectedTab = 0
                showTutorial = true
            }
        )
        if (showTutorial) OnboardingOverlay(
            targetBounds = tutorialTargets,
            onFinish = {
                showTutorial = false
                context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("tutorial_completed", true).apply()
            },
            onSkip = {
                showTutorial = false
                context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("tutorial_completed", true).apply()
            }
        )

        // FIX: App für Google Play Release vorbereitet und In-App-Billing (Abo-Modell/Paywall) integriert.
        val subscriptionStatus by fridgeViewModel.billingManager.subscriptionStatus.collectAsState()
        val isSubscribed by fridgeViewModel.billingManager.isSubscribed.collectAsState()
        var showPaywall by remember { mutableStateOf(false) }
        
        LaunchedEffect(subscriptionStatus) {
            // Zeige Paywall nur nach Ablauf der kostenlosen Testphase, wenn kein aktives Abo vorliegt
            if (subscriptionStatus == com.example.myapplication.billing.SubscriptionStatus.EXPIRED) {
                showPaywall = true
            }
        }

        if (showPaywall && !isSubscribed && !fridgeViewModel.showImportPreview.value) {
            PaywallDialog(
                viewModel = fridgeViewModel,
                onDismiss = { showPaywall = false }
            )
        }

        if (fridgeViewModel.showImportPreview.value) {
            ImportPreviewDialog(
                viewModel = fridgeViewModel,
                onDismiss = { fridgeViewModel.showImportPreview.value = false }
            )
        }

        fridgeViewModel.unknownBarcodeForPhoto.value?.let { barcode ->
            UnknownProductDialog(barcode) { fridgeViewModel.unknownBarcodeForPhoto.value = null }
        }
    }
}

fun getCategoryVectorIcon(itemName: String, category: String): ImageVector {
    val lower = itemName.lowercase()
    val catLower = category.lowercase()
    return when {
        catLower.contains("tier") || lower.contains("katze") || lower.contains("hund") || lower.contains("perle") || lower.contains("tiernahrung") || lower.contains("whiskas") || lower.contains("felix") -> Icons.Outlined.Pets
        catLower.contains("fleisch") || catLower.contains("wurst") || lower.contains("schinken") || lower.contains("salami") || lower.contains("wurst") || lower.contains("fleisch") || lower.contains("hack") || lower.contains("steak") -> Icons.Outlined.SetMeal
        catLower.contains("milch") || catLower.contains("käse") || catLower.contains("kaese") || catLower.contains("molkerei") || lower.contains("käse") || lower.contains("joghurt") || lower.contains("butter") || lower.contains("quark") || lower.contains("schmand") || lower.contains("milch") -> Icons.Outlined.Egg
        catLower.contains("feinkost") || lower.contains("salat") || lower.contains("dip") || lower.contains("aufstrich") || lower.contains("antipasti") || lower.contains("hummus") || lower.contains("tsatsiki") -> Icons.Outlined.Eco
        catLower.contains("konserv") || catLower.contains("vorrat") || lower.contains("dose") || lower.contains("nudeln") || lower.contains("reis") || lower.contains("konserve") || lower.contains("bohnen") || lower.contains("mais") -> Icons.Outlined.Inventory2
        catLower.contains("obst") || catLower.contains("gemüse") || lower.contains("apfel") || lower.contains("banane") || lower.contains("tomate") || lower.contains("gurke") || lower.contains("beeren") -> Icons.Outlined.Eco
        catLower.contains("getränk") || lower.contains("wasser") || lower.contains("bier") || lower.contains("cola") || lower.contains("saft") || lower.contains("wein") -> Icons.Outlined.LocalDrink
        catLower.contains("brot") || catLower.contains("back") || lower.contains("brot") || lower.contains("brötchen") || lower.contains("toast") -> Icons.Outlined.BakeryDining
        else -> Icons.Outlined.ShoppingBag
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorrectArticleDialog(
    item: FridgeItem,
    viewModel: FridgeViewModel,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val context = LocalContext.current
    val ocrText = remember(item) {
        item.notes.lineSequence().firstOrNull { it.startsWith("RAW:") }?.substringAfter("RAW:")?.substringBefore("@")?.trim() ?: item.name
    }
    var searchQuery by remember { mutableStateOf(ocrText) }
    var showCatalog by remember { mutableStateOf(false) }
    if (showCatalog) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showCatalog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            com.example.myapplication.ui.screens.ProductListScreen(
                onProductClick = { product ->
                    searchQuery = product.name
                    showCatalog = false
                },
                onBack = { showCatalog = false }
            )
        }
    }
    var imageUrlInput by remember { mutableStateOf(item.imageUrl ?: "") }
    var isSearching by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

    val barcodeScanner = rememberBarcodeScanner { scanned ->
        searchQuery = scanned.productName
        if (!scanned.imageUrl.isNullOrBlank()) {
            imageUrlInput = scanned.imageUrl
        }
    }

    // Suche mit Debounce: lokale Wörterbücher + Online-Fallback (Open Food Facts -> USDA FoodData Central bei 0 lokalen Treffern).
    val suggestions: List<String> by produceState(initialValue = emptyList<String>(), searchQuery) {
        delay(250)
        val localHits = withContext(Dispatchers.Default) {
            MarketDictionaryHelper.getSuggestions(searchQuery, context, limit = 5)
        }
        value = if (localHits.isNotEmpty() || searchQuery.trim().length < 2) {
            localHits
        } else {
            viewModel.searchOnlineProductSuggestions(searchQuery)
                .mapNotNull { it.resolvedDisplayName() }
                .distinct()
                .take(5)
        }
    }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Artikel korrigieren", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Original OCR-Text: \"$ocrText\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { 
                            searchQuery = it
                            expanded = true
                        },
                        label = { Text("Produkt-Suchbegriff / EAN") },
                        singleLine = true,
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BarcodeScannerIconButton(controller = barcodeScanner)
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                            }
                        },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable)
                    )

                    if (suggestions.isNotEmpty()) {
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            suggestions.forEach { suggestion ->
                                DropdownMenuItem(
                                    text = { Text(suggestion, fontWeight = FontWeight.Medium) },
                                    onClick = {
                                        searchQuery = suggestion
                                        expanded = false
                                    },
                                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                )
                            }
                        }
                    }
                }

                androidx.compose.material3.TextButton(onClick = {
                    expanded = false
                    showCatalog = true
                }) { Text("Produktkatalog durchsuchen") }

                Button(
                    onClick = {
                        isSearching = true
                        scope.launch {
                            val fetchedUrl = viewModel.fetchProductImage(searchQuery)
                            if (fetchedUrl.isNotBlank()) {
                                imageUrlInput = fetchedUrl
                            }
                            isSearching = false
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isSearching && searchQuery.isNotBlank()
                ) {
                    if (isSearching) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.ImageSearch, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Bild online suchen")
                        }
                    }
                }
                // FIX: Produktbilder auf freigestellte 3D-Darstellungen mit plastischem Schattenwurf umgestellt.
                val fallback3dRes = remember(searchQuery, item.category) {
                    getCategory3DDrawableRes(searchQuery, item.category)
                }
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .align(Alignment.CenterHorizontally)
                        .graphicsLayer {
                            shadowElevation = 8.dp.toPx()
                            shape = CircleShape
                            clip = false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (imageUrlInput.isNotBlank()) {
                        SubcomposeAsyncImage(
                            model = imageUrlInput,
                            contentDescription = searchQuery,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { translationY = -2f },
                            contentScale = ContentScale.Fit,
                            error = {
                                Icon(
                                    painter = painterResource(id = fallback3dRes),
                                    contentDescription = searchQuery,
                                    tint = Color.Unspecified,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = fallback3dRes),
                            contentDescription = searchQuery,
                            tint = Color.Unspecified,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { translationY = -2f }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (searchQuery.isNotBlank()) {
                        val currentBarcode = barcodeScanner.lastScannedBarcode
                        if (!currentBarcode.isNullOrBlank()) {
                            barcodeScanner.saveLearnedMapping(
                                barcode = currentBarcode,
                                finalName = searchQuery.trim(),
                                imageUrl = imageUrlInput.takeIf { it.isNotBlank() },
                                originalName = ocrText
                            )
                        }
                        viewModel.updateCandidateName(item.id, searchQuery)
                        viewModel.teachItemCorrection(item, newName = searchQuery)
                    }
                    onSave(imageUrlInput)
                },
                shape = RoundedCornerShape(12.dp),
                enabled = searchQuery.isNotBlank()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Save, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Speichern & Lernen")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPreviewDialog(viewModel: FridgeViewModel, onDismiss: () -> Unit) {
    val candidates = viewModel.importCandidates.value
    val isProcessing = viewModel.isSyncing.value || viewModel.isPreparingImport.value
    val context = LocalContext.current
    var showFullReceiptImage by remember { mutableStateOf(false) }
    var selectedCandidateForCorrection by remember { mutableStateOf<FridgeItem?>(null) }
    var focusedCandidateId by remember { mutableStateOf<String?>(null) }
    val focusedCandidate = remember(candidates, focusedCandidateId) {
        candidates.firstOrNull { it.id == focusedCandidateId }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    val titleText = if (isProcessing) "Kassenbon wird analysiert..." else "Vorschau (${viewModel.recognizedCount.intValue} Artikel)"
                    Text(titleText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    // FIX: Einheitliche Anzeige der Auswertungs-Herkunft konsistent zur Vollbild-Vorschau
                    val analysisMode = viewModel.receiptAnalysisMode.value
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = when (analysisMode) {
                            com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_NANO -> MaterialTheme.colorScheme.tertiaryContainer
                            com.example.myapplication.data.ReceiptAnalysisMode.CLOUD_EXPLICIT -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        },
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = "Bon-Auswertung: ${analysisMode.label}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when (analysisMode) {
                                com.example.myapplication.data.ReceiptAnalysisMode.LOCAL_NANO -> MaterialTheme.colorScheme.onTertiaryContainer
                                com.example.myapplication.data.ReceiptAnalysisMode.CLOUD_EXPLICIT -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (!isProcessing && candidates.isNotEmpty()) {
                    IconButton(onClick = {
                        val reportText = buildString {
                            appendLine("🧾 Kassenbon (${SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date())})")
                            appendLine("─────────────────")
                            candidates.forEach {
                                appendLine("${it.quantity}x ${it.name} (${String.format(Locale.GERMANY, "%.2f €", it.price)})")
                            }
                            appendLine("─────────────────")
                            val total = candidates.sumOf { it.price }
                            appendLine("Gesamt: ${String.format(Locale.GERMANY, "%.2f €", total)}")
                        }
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, reportText)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Kassenbon teilen"))
                    }) {
                        Icon(Icons.Default.Share, "Bon teilen", tint = viewModel.themeColor.value)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.confirmAndImport() },
                enabled = !isProcessing && candidates.isNotEmpty()
            ) { Text("Speichern") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (viewModel.canUndoAiReanalysis.value) {
                    OutlinedButton(
                        onClick = { viewModel.undoLastAiReanalysis() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Korrektur rückgängig", fontSize = 12.sp)
                    }
                }
                OutlinedButton(
                    onClick = {
                        val reportText = buildString {
                            appendLine("🧾 Erkannte Artikel (${SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date())}):")
                            appendLine("─────────────────")
                            candidates.forEach {
                                val unitPrice = if (it.quantity > 0) it.price / it.quantity else it.price
                                val diffStr = if (it.lastPrice > 0.0) {
                                    val d = unitPrice - it.lastPrice
                                    if (d > 0.005) " [▲ +${String.format(Locale.GERMANY, "%.2f €", d)}]"
                                    else if (d < -0.005) " [▼ ${String.format(Locale.GERMANY, "%.2f €", d)}]"
                                    else ""
                                } else ""
                                appendLine("• ${it.quantity}x ${it.name} (${String.format(Locale.GERMANY, "%.2f €", it.price)})$diffStr")
                            }
                            appendLine("─────────────────")
                            val total = candidates.sumOf { it.price }
                            appendLine("Gesamt: ${String.format(Locale.GERMANY, "%.2f €", total)}")
                        }
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, reportText)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Einkauf teilen"))
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Einkauf teilen", fontSize = 12.sp)
                }
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
            }
        },
        text = {
            Column {
                val previewPages = remember(viewModel.receiptPageBitmaps.value, viewModel.receiptBitmap.value) {
                    val pages = viewModel.receiptPageBitmaps.value
                    if (pages.isNotEmpty()) pages else listOfNotNull(viewModel.receiptBitmap.value)
                }
                if (previewPages.isNotEmpty()) {
                    com.example.myapplication.ReceiptPagesPreviewPager(
                        pages = previewPages,
                        focusedPageIndex = focusedCandidate?.pageIndex,
                        focusedBoundingBox = focusedCandidate?.boundingBox,
                        focusedNormalizedBox = focusedCandidate?.normalizedBox,
                        focusedNormalizedY = focusedCandidate?.normalizedY,
                        focusedArticleName = focusedCandidate?.name,
                        onResetZoom = { focusedCandidateId = null },
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                if (!isProcessing && candidates.isNotEmpty()) {
                    val selectedCandidates = candidates.filter { viewModel.selectedItems.value.contains(it.id) }
                        .ifEmpty { candidates }
                    val candidateSum = selectedCandidates.sumOf { it.price }
                    var showPurchaseDatePicker by remember { mutableStateOf(false) }
                    val effectivePurchaseDate = candidates.firstOrNull()?.purchaseDate ?: viewModel.detectedPurchaseDate.value
                    val isDateDetected = viewModel.isPurchaseDateDetected.value
                    val overlapRemoved = viewModel.removedOverlapCount.intValue
                    val purchaseDateLabel = remember(effectivePurchaseDate) {
                        SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date(effectivePurchaseDate))
                    }

                    // FIX: Kaufdatum-Chip mit DatePicker, Überlappungs-Hinweis und 1-Klick KI-Neuauswertung im aktiven ImportPreviewDialog ergänzt.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.AssistChip(
                            onClick = { showPurchaseDatePicker = true },
                            label = {
                                Text(
                                    text = if (isDateDetected) {
                                        "Kaufdatum: $purchaseDateLabel"
                                    } else {
                                        "Kaufdatum: $purchaseDateLabel • Prüfen"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (isDateDetected) FontWeight.Medium else FontWeight.Bold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.DateRange,
                                    contentDescription = "Kaufdatum ändern",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = if (!isDateDetected) {
                                androidx.compose.material3.AssistChipDefaults.assistChipColors(
                                    containerColor = Color(0xFFFFF3E0),
                                    labelColor = Color(0xFFE65100),
                                    leadingIconContentColor = Color(0xFFE65100)
                                )
                            } else {
                                androidx.compose.material3.AssistChipDefaults.assistChipColors()
                            }
                        )
                        if (overlapRemoved > 0) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "$overlapRemoved überlappende ${if (overlapRemoved == 1) "Zeile" else "Zeilen"} entfernt",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (showPurchaseDatePicker) {
                        val datePickerState = androidx.compose.material3.rememberDatePickerState(
                            initialSelectedDateMillis = effectivePurchaseDate
                        )
                        androidx.compose.material3.DatePickerDialog(
                            onDismissRequest = { showPurchaseDatePicker = false },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        datePickerState.selectedDateMillis?.let { selected ->
                                            viewModel.updateImportPurchaseDate(selected)
                                        }
                                        showPurchaseDatePicker = false
                                    }
                                ) {
                                    Text("Übernehmen")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showPurchaseDatePicker = false }) {
                                    Text("Abbrechen")
                                }
                            }
                        ) {
                            androidx.compose.material3.DatePicker(state = datePickerState)
                        }
                    }

                    // FIX: Schließbaren Inline-Hinweis für KI-Auswertung oben im Banner statt Toast über Speichern-Button anzeigen.
                    com.example.myapplication.ReceiptTotalComparisonBanner(
                        itemsSum = candidateSum,
                        detectedTotal = viewModel.detectedReceiptTotal.value,
                        depositSum = viewModel.detectedDepositSum.value,
                        discountSum = viewModel.detectedDiscountSum.value,
                        isAiReanalyzing = viewModel.isAiReanalyzing.value,
                        onReanalyzeWithAi = { viewModel.reanalyzeWithGemini() },
                        aiNoticeMessage = viewModel.aiReanalysisNotice.value,
                        analysisSource = viewModel.reanalysisSource.value,
                        canUndo = viewModel.canUndoReanalysis.value,
                        onUndo = viewModel::undoLastReanalysis,
                        onCloudReanalysis = { key -> viewModel.reanalyzeWithGemini(key) },
                        onDismissAiNotice = { viewModel.dismissAiReanalysisNotice() },
                        modifier = Modifier.padding(bottom = 6.dp)
                    )

                    // FIX: Einklappbares lokales Änderungsprotokoll auch im ImportPreviewDialog
                    com.example.myapplication.ReceiptReanalysisChangeLogSection(
                        changes = viewModel.reanalysisChanges.value,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                // FIX: Prüfchip mit Live-Anzahl & zyklischem Sprung „Nächste prüfen“ im ImportPreviewDialog
                var showReviewOnly by remember { mutableStateOf(false) }
                val importListState = androidx.compose.foundation.lazy.rememberLazyListState()
                val importScope = rememberCoroutineScope()
                val unclearCandidates = remember(candidates) {
                    candidates.filter { it.confidence < 0.85f }
                }
                val visibleCandidates = remember(candidates, showReviewOnly) {
                    if (showReviewOnly) unclearCandidates else candidates
                }
                
                if (isProcessing) {
                    val backgroundState by com.example.myapplication.data.BackgroundTaskMonitor.state.collectAsState()
                    com.example.myapplication.RecognitionShimmerBanner(
                        statusText = if (backgroundState.title.isNotBlank()) backgroundState.title else "8-Stufen-Texterkennung & Analyse läuft...",
                        progress = backgroundState.progress,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else if (candidates.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            viewModel.importFailureMessage.value
                                ?: "Keine Artikel erkannt. Bitte erneut einlesen oder den Originalbeleg verwenden.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (viewModel.canRetryReceiptImport.value) {
                        OutlinedButton(
                            onClick = { viewModel.retryReceiptRecognition() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Erneut einlesen")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = !showReviewOnly,
                            onClick = { showReviewOnly = false },
                            label = { Text(stringResource(R.string.receipt_filter_all)) }
                        )
                        FilterChip(
                            selected = showReviewOnly,
                            onClick = { showReviewOnly = !showReviewOnly },
                            label = { Text(stringResource(R.string.receipt_filter_review, unclearCandidates.size)) }
                        )
                        if (unclearCandidates.isNotEmpty()) {
                            val nextReviewCd = stringResource(R.string.receipt_next_review_cd)
                            androidx.compose.material3.AssistChip(
                                onClick = {
                                    val currentPos = focusedCandidateId?.let { id ->
                                        unclearCandidates.indexOfFirst { it.id == id }
                                    } ?: -1
                                    val nextCandidate = unclearCandidates[(currentPos + 1) % unclearCandidates.size]
                                    focusedCandidateId = nextCandidate.id
                                    val targetList = if (showReviewOnly) unclearCandidates else candidates
                                    val visiblePos = targetList.indexOfFirst { it.id == nextCandidate.id }
                                    if (visiblePos >= 0) {
                                        importScope.launch { importListState.animateScrollToItem(visiblePos) }
                                    }
                                },
                                label = { Text(stringResource(R.string.receipt_next_review)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = nextReviewCd,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                    LazyColumn(
                        state = importListState,
                        modifier = Modifier.heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(visibleCandidates, key = { it.id }) { candidate ->
                            val isSelected = viewModel.selectedItems.value.contains(candidate.id)
                            val isLowConfidence = candidate.confidence < 0.85f
                            val isFocusedItem = focusedCandidateId == candidate.id
                            val cardBg = when {
                                isFocusedItem -> MaterialTheme.colorScheme.primaryContainer
                                isLowConfidence -> Color(0xFFFFF8E1)
                                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.surface
                            }
                            ElevatedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusedCandidateId = if (focusedCandidateId == candidate.id) null else candidate.id
                                    }
                                    .then(
                                        when {
                                            isFocusedItem -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                                            isLowConfidence -> Modifier.border(1.dp, Color(0xFFFFCA28), RoundedCornerShape(12.dp))
                                            else -> Modifier
                                        }
                                    ),
                                colors = CardDefaults.elevatedCardColors(
                                    containerColor = cardBg
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp).fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { viewModel.toggleSelection(candidate.id) },
                                        modifier = Modifier.scale(0.85f)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    ProductThumbnail(
                                        imageUrl = candidate.imageUrl,
                                        category = candidate.category,
                                        itemName = candidate.name,
                                        storageLocation = candidate.storageLocation,
                                        modifier = Modifier.size(34.dp).clickable {
                                            selectedCandidateForCorrection = candidate
                                        }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        var editName by remember(candidate.name) { mutableStateOf(candidate.name) }
                                        var isEditing by remember { mutableStateOf(false) }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            BasicTextField(
                                                value = editName,
                                                onValueChange = { editName = it; isEditing = true },
                                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .onFocusChanged { focusState ->
                                                        if (focusState.isFocused) {
                                                            focusedCandidateId = candidate.id
                                                        }
                                                    }
                                            )
                                            if (isEditing && editName.isNotBlank() && editName != candidate.name) {
                                                IconButton(
                                                    onClick = {
                                                        viewModel.updateCandidateName(candidate.id, editName)
                                                        viewModel.teachItemCorrection(candidate, newName = editName)
                                                        isEditing = false
                                                        Toast.makeText(context, "Korrektur gelernt!", Toast.LENGTH_SHORT).show()
                                                    },
                                                    modifier = Modifier.size(24.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                                                ) {
                                                    Icon(Icons.Default.Check, "Korrektur übernehmen", tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${candidate.quantity}x • ${String.format(Locale.GERMANY, "%.2f €", candidate.price)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isLowConfidence) {
                                                Surface(
                                                    color = Color(0xFFFFECB3),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "Prüfen",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(0xFF795548),
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            if (candidate.lastPrice > 0.0 && candidate.price > 0.0) {
                                                val divisor = if (candidate.quantity >= 1.0 && candidate.quantity <= 98.0) candidate.quantity else 1.0
                                                val currentUnit = candidate.price / divisor
                                                val diff = currentUnit - candidate.lastPrice
                                                if (kotlin.math.abs(diff) >= 0.01) {
                                                    val isHigher = diff > 0
                                                    val diffBadgeText = if (isHigher) {
                                                        "+${String.format(Locale.GERMANY, "%.2f €", diff)}"
                                                    } else {
                                                        "${String.format(Locale.GERMANY, "%.2f €", diff)}"
                                                    }
                                                    Surface(
                                                        color = if (isHigher) Color(0xFFFFEBEE) else Color(0xFFE8F5E9),
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text(
                                                            text = diffBadgeText,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isHigher) Color(0xFFC62828) else Color(0xFF2E7D32),
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        val pDateStr = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date(candidate.purchaseDate ?: System.currentTimeMillis()))
                                        Text("Kaufdatum: $pDateStr", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                        
                                        if (candidate.isDuplicate) {
                                            Text("🔄 Bereits vorhanden (überschreibt)", color = Color(0xFFF57C00), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    val receiptUri = candidate.notes.lineSequence().firstOrNull { it.startsWith("URI:") }?.substringAfter("URI:")?.trim()
                                    if (!receiptUri.isNullOrBlank()) {
                                        IconButton(
                                            onClick = {
                                                try {
                                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                                        data = Uri.parse(receiptUri)
                                                        flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                    }
                                                    context.startActivity(intent)
                                                } catch (e: Exception) {
                                                    e.printStackTrace()
                                                }
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.List, "Beleg anzeigen", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            focusedCandidateId = candidate.id
                                            selectedCandidateForCorrection = candidate
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, "Bearbeiten & Katalog-Suche", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { viewModel.discardImportCandidate(candidate) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Close, "Verwerfen", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    )

    selectedCandidateForCorrection?.let { candidate ->
        CorrectArticleDialog(
            item = candidate,
            viewModel = viewModel,
            onDismiss = { selectedCandidateForCorrection = null },
            onSave = { newImageUrl ->
                val ocrText = candidate.notes.lineSequence().firstOrNull { it.startsWith("RAW:") }?.substringAfter("RAW:")?.substringBefore("@")?.trim() ?: candidate.name
                viewModel.saveUserCorrection(ocrText, newImageUrl)
                viewModel.updateCandidateImageUrl(candidate.id, newImageUrl)
                selectedCandidateForCorrection = null
                Toast.makeText(context, "Korrektur gelernt & gespeichert!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // FIX: Dieselbe Bonaufnahme prüfen und anzeigen.
    val fullReceipt = viewModel.receiptBitmap.value
    if (showFullReceiptImage && fullReceipt != null) {
        AlertDialog(
            onDismissRequest = { showFullReceiptImage = false },
            confirmButton = { TextButton(onClick = { showFullReceiptImage = false }) { Text("Schließen") } },
            text = {
                Image(
                    bitmap = fullReceipt.asImageBitmap(),
                    contentDescription = "Vollbild Bon",
                    modifier = Modifier.fillMaxWidth().heightIn(max = 450.dp),
                    contentScale = ContentScale.Fit
                )
            }
        )
    }
}

// FIX: App für Google Play Release vorbereitet und In-App-Billing (Abo-Modell/Paywall) integriert.
@Composable
fun PaywallDialog(viewModel: FridgeViewModel, onDismiss: () -> Unit) {
    com.example.myapplication.ui.screens.PaywallDialog(
        viewModel = viewModel,
        onDismiss = onDismiss
    )
}

@Composable
fun UnknownProductDialog(barcode: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            Toast.makeText(context, "Foto empfangen! (Upload-Simulation)", Toast.LENGTH_LONG).show()
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Produkt unbekannt") },
        text = { Text("Der Barcode $barcode ist nicht in der Datenbank. Möchtest du ein Foto machen, um der Community zu helfen?") },
        confirmButton = {
            Button(
                shape = RoundedCornerShape(12.dp),
                onClick = { photoLauncher.launch(null) }
            ) {
                Icon(Icons.Default.PhotoCamera, null)
                Spacer(Modifier.width(8.dp))
                Text("Foto machen")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

// FIX: Einstellungs-Option und dynamische Umschaltung für die 5 verschiedenen App-Design-Stile implementiert.
@Composable
fun AnimatedFoodRadarHeader(
    modifier: Modifier = Modifier,
    designStyle: String? = null
) {
    val context = LocalContext.current
    val currentStyle by produceState(
        initialValue = designStyle ?: context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getString(SettingsViewModel.PREF_APP_DESIGN_STYLE, SettingsViewModel.DESIGN_STYLE_FRIDGE_3D)
            ?: SettingsViewModel.DESIGN_STYLE_FRIDGE_3D,
        key1 = designStyle
    ) {
        if (designStyle != null) {
            value = designStyle
        } else {
            val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            value = prefs.getString(SettingsViewModel.PREF_APP_DESIGN_STYLE, SettingsViewModel.DESIGN_STYLE_FRIDGE_3D)
                ?: SettingsViewModel.DESIGN_STYLE_FRIDGE_3D
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
                if (key == SettingsViewModel.PREF_APP_DESIGN_STYLE) {
                    value = p.getString(SettingsViewModel.PREF_APP_DESIGN_STYLE, SettingsViewModel.DESIGN_STYLE_FRIDGE_3D)
                        ?: SettingsViewModel.DESIGN_STYLE_FRIDGE_3D
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
    }

    // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
    val (iconResId, iconDesc) = when (currentStyle) {
        SettingsViewModel.DESIGN_STYLE_FRESH_FOCUS -> Pair(R.drawable.ic_style_fresh_focus, "FridgeSave Frische-Fokus Logo")
        SettingsViewModel.DESIGN_STYLE_SMART_HOURGLASS -> Pair(R.drawable.ic_style_smart_hourglass, "FridgeSave Smart-Sanduhr Logo")
        SettingsViewModel.DESIGN_STYLE_FOOD_TAG -> Pair(R.drawable.ic_style_food_tag, "FridgeSave Food-Tag Logo")
        SettingsViewModel.DESIGN_STYLE_INFINITY_LOOP -> Pair(R.drawable.ic_style_infinity_loop, "FridgeSave Infinity-Schleife Logo")
        else -> Pair(R.drawable.ic_foodradar_logo, "FridgeSave 3D Leuchtkühlschrank Logo")
    }

    // Sanfte, lebendige Atmungs- & Intro-Animation für das 3D-Logo
    val infiniteTransition = rememberInfiniteTransition(label = "fridge_logo_anim")
    val logoPulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_pulse"
    )

    var introTriggered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(100)
        introTriggered = true
    }
    val logoScale by animateFloatAsState(
        targetValue = if (introTriggered) 1.0f else 0.4f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessLow
        ),
        label = "logo_scale"
    )
    val textSpringScale by animateFloatAsState(
        targetValue = if (introTriggered) 1.0f else 0.85f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessLow
        ),
        label = "text_scale"
    )

    // FIX: Header-Layout für vollständige "FoodRadar"-Anzeige korrigiert, "+ Hinzufügen"-Button auf halbtransparentes Glassmorphism umgestellt und per ADB-Screenshot-Loop auf dem Handy verifiziert.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .scale(logoScale * logoPulse),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = iconResId),
                contentDescription = iconDesc,
                tint = Color.Unspecified,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(Modifier.width(6.dp))

        Text(
            text = stringResource(R.string.app_name),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 20.sp,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier.graphicsLayer {
                scaleX = textSpringScale
                scaleY = textSpringScale
            },
            style = LocalTextStyle.current.copy(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF059669),
                        Color(0xFF0284C7)
                    )
                )
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBarWithSearch(
    viewModel: FridgeViewModel,
    onBarcodeClick: () -> Unit,
    onPositioned: (String, Rect) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOffers: () -> Unit = {},
    onOpenHelp: () -> Unit,
    onScanReceipt: () -> Unit
) {
    var showWatchlistDialog by remember { mutableStateOf(false) }
    var isSearchActive by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    TopAppBar(
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.statusBarsPadding().padding(top = 8.dp),
        title = { 
            if (isSearchActive) {
                OutlinedTextField(
                    value = viewModel.searchInput.value,
                    onValueChange = { viewModel.searchInput.value = it },
                    placeholder = { Text("Name, Marke, Barcode") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
                    trailingIcon = {
                        IconButton(onClick = {
                            viewModel.searchInput.value = ""
                            isSearchActive = false
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Schließen")
                        }
                    }
                )
            } else {
                AnimatedFoodRadarHeader(designStyle = viewModel.appDesignStyle.value)
            }
        },
        actions = {
            if (!isSearchActive) {
                IconButton(
                    onClick = { isSearchActive = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Search, "Suchen", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { showWatchlistDialog = true },
                    modifier = Modifier
                        .size(32.dp)
                        .onGloballyPositioned { onPositioned("watchlist_btn", Rect(it.positionInRoot(), it.size.toSize())) }
                ) {
                    Icon(Icons.Default.Favorite, "Watchlist", modifier = Modifier.size(20.dp))
                }
                if (viewModel.isFetchingImages.value) {
                    Box(
                        modifier = Modifier.size(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(20.dp)
                                .padding(1.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    IconButton(
                        onClick = { viewModel.fetchMissingImages() },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Refresh, "Bilder aktualisieren", modifier = Modifier.size(20.dp))
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(32.dp)
                        .onGloballyPositioned { onPositioned("settings_btn", Rect(it.positionInRoot(), it.size.toSize())) }
                ) {
                    Icon(Icons.Outlined.Settings, "Einstellungen", modifier = Modifier.size(20.dp))
                }
            }
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.MoreVert, "Menü", modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Einstellungen") },
                        leadingIcon = { Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(20.dp)) },
                        onClick = { showMenu = false; onOpenSettings() }
                    )
                    DropdownMenuItem(
                        text = { Text("Hilfe & Tour") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.HelpOutline, null, modifier = Modifier.size(20.dp)) },
                        onClick = { showMenu = false; onOpenHelp() }
                    )
                    DropdownMenuItem(
                        text = { Text("Kassenbon scannen") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ReceiptLong, null, modifier = Modifier.size(20.dp)) },
                        onClick = {
                            showMenu = false
                            onScanReceipt()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Angebotsradar & Prospekte") },
                        leadingIcon = { Icon(Icons.Default.LocalOffer, null, modifier = Modifier.size(20.dp)) },
                        onClick = {
                            showMenu = false
                            onOpenOffers()
                        }
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    )

    if (showWatchlistDialog) {
        WatchlistDialog(viewModel) { showWatchlistDialog = false }
    }
}

@Composable
fun WatchlistDialog(viewModel: FridgeViewModel, onDismiss: () -> Unit) {
    var newItem by remember { mutableStateOf("") }
    val watchlist = viewModel.watchlist.value.toList()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Angebots-Watchlist", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("Diese Produkte werden dauerhaft bei lokalen Händlern auf Angebote geprüft.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newItem,
                        onValueChange = { newItem = it },
                        label = { Text("Neues Produkt") },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        if (newItem.isNotBlank()) {
                            viewModel.toggleWatchlist(newItem.trim())
                            newItem = ""
                        }
                    }) { Icon(Icons.Default.Add, "Hinzufügen") }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(watchlist) { item ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(item)
                            IconButton(onClick = { viewModel.toggleWatchlist(item) }) {
                                Icon(Icons.Default.Delete, "Entfernen", tint = Color.Red)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDismiss() }) { Text("Schließen") } }
    )
}

@Composable
fun UrgencySummaryCardsRow(
    allItems: List<FridgeItem>,
    viewModel: FridgeViewModel,
    modifier: Modifier = Modifier
) {
    val (expiredCount, soonCount, totalCount) = remember(allItems) {
        try {
            val now = System.currentTimeMillis()
            var expired = 0
            var soon = 0
            for (item in allItems) {
                val exp = item.expiryDate
                if (exp != null) {
                    // FIX: Dashboard-Zähler auf lokale Kalendertage vereinheitlicht (MHD == heute zählt als bald fällig, nicht abgelaufen)
                    if (com.example.myapplication.data.ExpiryDateHelper.isExpired(exp, now)) expired++
                    else if (com.example.myapplication.data.ExpiryDateHelper.isExpiringSoon(exp, 3, now)) soon++
                }
            }
            Triple(expired, soon, allItems.size)
        } catch (_: Exception) {
            Triple(0, 0, allItems.size)
        }
    }

    val isExpiredSelected = viewModel.filterExpiryDays.intValue == -1
    val isSoonSelected = viewModel.filterExpiryDays.intValue == 3
    val isAllSelected = viewModel.filterExpiryDays.intValue == 0 &&
        viewModel.filterLocation.value == null &&
        viewModel.filterCategory.value == null &&
        !viewModel.filterFavoritesOnly.value

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        UrgencyCounterCard(
            label = stringResource(R.string.urgency_card_expired),
            count = expiredCount,
            accentColor = Color(0xFFD32F2F),
            selected = isExpiredSelected,
            onClick = {
                if (isExpiredSelected) {
                    viewModel.filterExpiryDays.intValue = 0
                } else {
                    viewModel.filterExpiryDays.intValue = -1
                    if (viewModel.filterLocation.value == "BALD_ABLAUFEND") viewModel.filterLocation.value = null
                }
            },
            modifier = Modifier.weight(1f)
        )
        UrgencyCounterCard(
            label = stringResource(R.string.urgency_card_soon),
            count = soonCount,
            accentColor = Color(0xFFF57C00),
            selected = isSoonSelected,
            onClick = {
                if (isSoonSelected) {
                    viewModel.filterExpiryDays.intValue = 0
                } else {
                    viewModel.filterExpiryDays.intValue = 3
                    if (viewModel.filterLocation.value == "BALD_ABLAUFEND") viewModel.filterLocation.value = null
                }
            },
            modifier = Modifier.weight(1f)
        )
        UrgencyCounterCard(
            label = stringResource(R.string.urgency_card_all),
            count = totalCount,
            accentColor = MaterialTheme.colorScheme.primary,
            selected = isAllSelected,
            onClick = {
                viewModel.filterExpiryDays.intValue = 0
                viewModel.filterLocation.value = null
                viewModel.filterCategory.value = null
                viewModel.filterFavoritesOnly.value = false
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun UrgencyCounterCard(
    label: String,
    count: Int,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accentColor else accentColor.copy(alpha = 0.30f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterGroupsPanelContent(
    viewModel: FridgeViewModel,
    matchingCount: Int,
    onResetAll: () -> Unit,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Gruppe 1: Lagerort
        Text(stringResource(R.string.filter_group_location), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(null to "Alle", "Kühlschrank" to "Kühlschrank", "Vorratskammer" to "Vorratskammer", "Gefrierfach" to "Gefrierfach").forEach { (locVal, label) ->
                val selected = viewModel.filterLocation.value == locVal
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.filterLocation.value = locVal },
                    label = { Text(label) }
                )
            }
        }

        // Gruppe 2: Haltbarkeit
        Text(stringResource(R.string.filter_group_expiry), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = viewModel.filterExpiryDays.intValue == 0 && viewModel.filterLocation.value != "BALD_ABLAUFEND",
                onClick = {
                    viewModel.filterExpiryDays.intValue = 0
                    if (viewModel.filterLocation.value == "BALD_ABLAUFEND") viewModel.filterLocation.value = null
                },
                label = { Text("Alle") }
            )
            FilterChip(
                selected = viewModel.filterExpiryDays.intValue == -1,
                onClick = { viewModel.filterExpiryDays.intValue = if (viewModel.filterExpiryDays.intValue == -1) 0 else -1 },
                label = { Text("Abgelaufen") }
            )
            FilterChip(
                selected = viewModel.filterExpiryDays.intValue == 3,
                onClick = { viewModel.filterExpiryDays.intValue = if (viewModel.filterExpiryDays.intValue == 3) 0 else 3 },
                label = { Text("< 3 Tage") }
            )
            FilterChip(
                selected = viewModel.filterExpiryDays.intValue == 7,
                onClick = { viewModel.filterExpiryDays.intValue = if (viewModel.filterExpiryDays.intValue == 7) 0 else 7 },
                label = { Text("< 7 Tage") }
            )
            FilterChip(
                selected = viewModel.filterExpiryDays.intValue == -2,
                onClick = { viewModel.filterExpiryDays.intValue = if (viewModel.filterExpiryDays.intValue == -2) 0 else -2 },
                label = { Text("Ohne MHD") }
            )
            FilterChip(
                selected = viewModel.filterLocation.value == "BALD_ABLAUFEND",
                onClick = { viewModel.filterLocation.value = if (viewModel.filterLocation.value == "BALD_ABLAUFEND") null else "BALD_ABLAUFEND" },
                label = { Text("Bald ablaufend") }
            )
        }

        // Gruppe 3: Kategorie
        Text(stringResource(R.string.filter_group_category), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = viewModel.filterCategory.value == null,
                onClick = { viewModel.filterCategory.value = null },
                label = { Text("Alle") }
            )
            FoodCategory.values().forEach { cat ->
                FilterChip(
                    selected = viewModel.filterCategory.value == cat.displayName,
                    onClick = {
                        viewModel.filterCategory.value = if (viewModel.filterCategory.value == cat.displayName) null else cat.displayName
                    },
                    label = { Text(cat.displayName) }
                )
            }
        }

        // Gruppe 4: Anzeige
        Text(stringResource(R.string.filter_group_display), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.filter_show_nutrition), style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = viewModel.showNutritionalDetails.value,
                onCheckedChange = { viewModel.showNutritionalDetails.value = it }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.filter_only_favorites), style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = viewModel.filterFavoritesOnly.value,
                onCheckedChange = { viewModel.filterFavoritesOnly.value = it }
            )
        }

        if (matchingCount == 0) {
            Text(
                text = stringResource(R.string.filter_no_matches_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onResetAll,
                modifier = Modifier.weight(1.05f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.filter_reset_all_btn),
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onApply,
                modifier = Modifier.weight(1.15f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.filter_show_count_btn, matchingCount),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FilterAndSortSection(viewModel: FridgeViewModel, matchingCount: Int = 0) {
    val uiConfig = com.example.myapplication.data.LocalUiAppearanceConfig.current
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var accordionExpanded by rememberSaveable { mutableStateOf(false) }
    var lastToggleTimestamp by remember { mutableStateOf(0L) }
    var expandedSort by remember { mutableStateOf(false) }
    var expandedViewMode by remember { mutableStateOf(false) }

    val viewModes = listOf(
        "list" to Pair(Icons.AutoMirrored.Default.List, "Listenansicht"),
        "grid" to Pair(Icons.Default.GridView, "Kachelansicht"),
        "gallery" to Pair(Icons.Default.PhotoLibrary, "Galerieansicht"),
        "carousel" to Pair(Icons.Default.ViewCarousel, "Karussell"),
        "kanban" to Pair(Icons.Default.ViewColumn, "Board (Kanban)"),
        "tree" to Pair(Icons.Default.AccountTree, "Baumansicht"),
        "calendar" to Pair(Icons.Default.CalendarMonth, "Kalender"),
        "shelf" to Pair(Icons.Default.Kitchen, "Regal-Ansicht")
    )

    val activeFilterCount = listOf(
        viewModel.filterLocation.value != null,
        viewModel.filterExpiryDays.intValue != 0,
        viewModel.filterCategory.value != null,
        viewModel.filterFavoritesOnly.value,
        viewModel.showNutritionalDetails.value
    ).count { it }

    val sortLabel = when (viewModel.sortOrder.value) {
        "expiry" -> "MHD"
        "name" -> "Name"
        "price" -> "Preis"
        "location" -> "Lagerort"
        else -> "MHD"
    }

    val resetAllFilters = {
        viewModel.filterLocation.value = null
        viewModel.filterCategory.value = null
        viewModel.filterExpiryDays.intValue = 0
        viewModel.filterFavoritesOnly.value = false
        viewModel.showNutritionalDetails.value = false
    }

    LaunchedEffect(uiConfig.filterPresentationMode) {
        if (uiConfig.filterPresentationMode == com.example.myapplication.data.FilterPresentationMode.ACCORDION) {
            showFilterSheet = false
        } else {
            accordionExpanded = false
        }
    }

    val onFilterButtonClick = {
        val now = System.currentTimeMillis()
        if (now - lastToggleTimestamp > 280L) {
            lastToggleTimestamp = now
            if (uiConfig.filterPresentationMode == com.example.myapplication.data.FilterPresentationMode.ACCORDION) {
                accordionExpanded = !accordionExpanded
            } else {
                showFilterSheet = true
            }
        }
    }

    if (showFilterSheet && uiConfig.filterPresentationMode == com.example.myapplication.data.FilterPresentationMode.BOTTOM_SHEET) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.filter_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { showFilterSheet = false }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.email_guide_close))
                    }
                }

                FilterGroupsPanelContent(
                    viewModel = viewModel,
                    matchingCount = matchingCount,
                    onResetAll = resetAllFilters,
                    onApply = { showFilterSheet = false }
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Kompakte 1-Zeilen-Steuerleiste: Filter (N) + Sortieren + optional Zurücksetzen-Icon + Ansicht
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onFilterButtonClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (activeFilterCount > 0) "${stringResource(R.string.filter_btn_label)} ($activeFilterCount)" else stringResource(R.string.filter_btn_label),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
                if (uiConfig.filterPresentationMode == com.example.myapplication.data.FilterPresentationMode.ACCORDION) {
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = if (accordionExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { expandedSort = true },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Default.Sort, contentDescription = stringResource(R.string.filter_sort_prefix), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (activeFilterCount > 0) sortLabel else "${stringResource(R.string.filter_sort_prefix)}: $sortLabel",
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = expandedSort, onDismissRequest = { expandedSort = false }) {
                    DropdownMenuItem(text = { Text("Nach MHD") }, onClick = { viewModel.sortOrder.value = "expiry"; expandedSort = false })
                    DropdownMenuItem(text = { Text("Nach Name") }, onClick = { viewModel.sortOrder.value = "name"; expandedSort = false })
                    DropdownMenuItem(text = { Text("Nach Preis") }, onClick = { viewModel.sortOrder.value = "price"; expandedSort = false })
                    DropdownMenuItem(text = { Text("Nach Lagerort") }, onClick = { viewModel.sortOrder.value = "location"; expandedSort = false })
                }
            }

            if (activeFilterCount > 0) {
                IconButton(
                    onClick = resetAllFilters,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.filter_reset_btn),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { expandedViewMode = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    val currentIcon = viewModes.find { it.first == viewModel.viewMode.value }?.second?.first ?: Icons.AutoMirrored.Default.List
                    Icon(currentIcon, contentDescription = "Ansicht wechseln")
                }
                DropdownMenu(expanded = expandedViewMode, onDismissRequest = { expandedViewMode = false }) {
                    viewModes.forEach { (key, info) ->
                        DropdownMenuItem(
                            text = { Text(info.second) },
                            leadingIcon = { Icon(info.first, null) },
                            onClick = { viewModel.viewMode.value = key; expandedViewMode = false }
                        )
                    }
                }
            }
        }

        // Aufklappbarer Filterblock direkt unter der Zeile, falls ACCORDION gewählt wurde
        AnimatedVisibility(
            visible = uiConfig.filterPresentationMode == com.example.myapplication.data.FilterPresentationMode.ACCORDION && accordionExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    FilterGroupsPanelContent(
                        viewModel = viewModel,
                        matchingCount = matchingCount,
                        onResetAll = resetAllFilters,
                        onApply = { accordionExpanded = false }
                    )
                }
            }
        }

        // Aktive Filter als abwählbare Chips nur wenn mindestens ein Filter aktiv ist
        if (activeFilterCount > 0) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                viewModel.filterLocation.value?.let { loc ->
                    item(key = "active_loc") {
                        InputChip(
                            selected = true,
                            onClick = { viewModel.filterLocation.value = null },
                            label = { Text(if (loc == "BALD_ABLAUFEND") "Bald ablaufend" else loc) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                }
                if (viewModel.filterExpiryDays.intValue != 0) {
                    item(key = "active_exp") {
                        val expLabel = when (viewModel.filterExpiryDays.intValue) {
                            -1 -> "MHD überschritten"
                            -2 -> "Ohne MHD"
                            else -> "< ${viewModel.filterExpiryDays.intValue} Tage"
                        }
                        InputChip(
                            selected = true,
                            onClick = { viewModel.filterExpiryDays.intValue = 0 },
                            label = { Text(expLabel) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                }
                viewModel.filterCategory.value?.let { cat ->
                    item(key = "active_cat") {
                        InputChip(
                            selected = true,
                            onClick = { viewModel.filterCategory.value = null },
                            label = { Text(cat) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                }
                if (viewModel.filterFavoritesOnly.value) {
                    item(key = "active_fav") {
                        InputChip(
                            selected = true,
                            onClick = { viewModel.filterFavoritesOnly.value = false },
                            label = { Text("Favoriten") },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                }
                if (viewModel.showNutritionalDetails.value) {
                    item(key = "active_nutri") {
                        InputChip(
                            selected = true,
                            onClick = { viewModel.showNutritionalDetails.value = false },
                            label = { Text("Nährwerte") },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                }
            }
        }
    }
}

// FIX: Produktbilder auf freigestellte 3D-Darstellungen mit plastischem Schattenwurf umgestellt.
fun getCategory3DDrawableRes(itemName: String, category: String): Int {
    val lower = itemName.lowercase()
    val catLower = category.lowercase()
    return when {
        catLower.contains("milch") || catLower.contains("käse") || catLower.contains("kaese") || catLower.contains("molkerei") || catLower.contains("joghurt") || lower.contains("käse") || lower.contains("joghurt") || lower.contains("butter") || lower.contains("quark") || lower.contains("schmand") || lower.contains("milch") || lower.contains("sahne") -> R.drawable.ic_3d_food_milk
        catLower.contains("obst") || catLower.contains("gemüse") || catLower.contains("frucht") || lower.contains("apfel") || lower.contains("banane") || lower.contains("tomate") || lower.contains("gurke") || lower.contains("beeren") || lower.contains("salat") || lower.contains("kartoffel") || lower.contains("zwiebel") || lower.contains("paprika") -> R.drawable.ic_3d_food_vegetables
        catLower.contains("fleisch") || catLower.contains("wurst") || catLower.contains("fisch") || lower.contains("schinken") || lower.contains("salami") || lower.contains("wurst") || lower.contains("fleisch") || lower.contains("hack") || lower.contains("steak") || lower.contains("hähnchen") || lower.contains("lachs") -> R.drawable.ic_3d_food_meat
        catLower.contains("getränk") || catLower.contains("drink") || lower.contains("wasser") || lower.contains("bier") || lower.contains("cola") || lower.contains("saft") || lower.contains("wein") || lower.contains("limonade") || lower.contains("tee") || lower.contains("kaffee") -> R.drawable.ic_3d_food_drink
        catLower.contains("brot") || catLower.contains("back") || lower.contains("brot") || lower.contains("brötchen") || lower.contains("toast") || lower.contains("kuchen") || lower.contains("croissant") -> R.drawable.ic_3d_food_bread
        catLower.contains("konserv") || catLower.contains("vorrat") || catLower.contains("dose") || lower.contains("dose") || lower.contains("nudeln") || lower.contains("reis") || lower.contains("konserve") || lower.contains("bohnen") || lower.contains("mais") || lower.contains("thunfisch") || lower.contains("linsen") -> R.drawable.ic_3d_food_can
        else -> R.drawable.ic_3d_food_general
    }
}

// FIX: Produktbilder auf freigestellte 3D-Darstellungen mit plastischem Schattenwurf umgestellt.
@Composable
fun ProductThumbnail(
    imageUrl: String?,
    category: String,
    itemName: String,
    storageLocation: String,
    modifier: Modifier = Modifier,
    isBackgroundFetching: Boolean = false
) {
    com.example.myapplication.FreestandingProduct3DImage(
        imageUrl = imageUrl,
        productName = itemName,
        category = category,
        isBackgroundFetching = isBackgroundFetching,
        modifier = modifier
    )
}

@Composable
fun ModernFridgeItemCard(
    item: FridgeItem,
    viewModel: FridgeViewModel,
    isSelected: Boolean,
    onEdit: () -> Unit,
    onLongClick: () -> Unit,
    onRecallClick: () -> Unit = {}
) {
    val daysLeft = item.expiryDate?.let { calculateDaysRemaining(it) }
    
    // Farbliches Ampelsystem: Grün (haltbar), Gelb (bald ablaufend in den nächsten 2 Tagen), Rot (abgelaufen)
    val contrastMode = com.example.myapplication.data.LocalUiAppearanceConfig.current.highContrastMode
    val indicatorColor = if (contrastMode) contrastExpiryColor(daysLeft, 2) else when {
        daysLeft == null -> Color(0xFF9E9E9E)
        daysLeft < 0 -> Color(0xFFE53935)       // Rot (abgelaufen)
        daysLeft <= 2 -> Color(0xFFFBC02D)      // Gelb (bald ablaufend: <= 2 Tage)
        else -> Color(0xFF4CAF50)               // Grün (haltbar: > 2 Tage)
    }

    var offsetX by remember { mutableFloatStateOf(0f) }

    val rightAction = viewModel.swipeRightAction.value
    val leftAction = viewModel.swipeLeftAction.value

    val (rightIcon, rightColor) = remember(rightAction) { getActionIconAndColor(rightAction) }
    val (leftIcon, leftColor) = remember(leftAction) { getActionIconAndColor(leftAction) }

    val draggableState = rememberDraggableState { delta ->
        offsetX += delta
    }

    val cornerRadius = viewModel.cardCornerRadius.intValue
    val cardShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius.dp) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(cardShape)
    ) {
        // Swipe Hintergrund & Symbol-Anzeige (Horizontal für Karten-Aktionen)
        if (offsetX != 0f) {
            val isSwipingRight = offsetX > 0f
            val isSwipingLeft = offsetX < 0f

            val currentAction = if (isSwipingRight) rightAction else leftAction
            val currentIcon = if (isSwipingRight) rightIcon else leftIcon
            val currentColor = if (isSwipingRight) rightColor else leftColor
            val alignment = if (isSwipingRight) Alignment.CenterStart else Alignment.CenterEnd

            val thresholdReached = abs(offsetX) > 100f
            val alphaVal = (abs(offsetX) / 100f).coerceIn(0.3f, 1f)

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(if (thresholdReached) currentColor else currentColor.copy(alpha = 0.4f))
                    .padding(20.dp),
                contentAlignment = alignment
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isSwipingLeft) {
                        Text(
                            text = currentAction,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.alpha(alphaVal)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Icon(
                        imageVector = currentIcon,
                        contentDescription = currentAction,
                        tint = Color.White,
                        modifier = Modifier
                            .size(28.dp)
                            .scale(if (thresholdReached) 1.25f else 1.0f)
                            .alpha(alphaVal)
                    )
                    if (isSwipingRight) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = currentAction,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.alpha(alphaVal)
                        )
                    }
                }
            }
        }

        @OptIn(ExperimentalFoundationApi::class)
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .then(if (contrastMode) Modifier.border(2.dp, MaterialTheme.colorScheme.outline, cardShape) else Modifier)
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        if (offsetX > 100f) {
                            executeCardAction(rightAction, item, viewModel, onEdit)
                        } else if (offsetX < -100f) {
                            executeCardAction(leftAction, item, viewModel, onEdit)
                        }
                        offsetX = 0f
                    }
                )
                .combinedClickable(onClick = onEdit, onLongClick = onLongClick),
            shape = cardShape,
            colors = CardDefaults.elevatedCardColors(
                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp)
        ) {
        Row(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(indicatorColor))
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.size(50.dp)) {
                ProductThumbnail(
                    imageUrl = item.imageUrl,
                    category = item.category,
                    itemName = item.name,
                    storageLocation = item.storageLocation,
                    modifier = Modifier.fillMaxSize()
                )
                val nutriUpper = item.nutriScore.uppercase().trim()
                if (nutriUpper.isNotBlank() && nutriUpper in listOf("A", "B", "C", "D", "E")) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = when (nutriUpper) {
                            "A" -> Color(0xFF1B5E20)
                            "B" -> Color(0xFF4CAF50)
                            "C" -> Color(0xFFFFB300)
                            "D" -> Color(0xFFF57C00)
                            "E" -> Color(0xFFD32F2F)
                            else -> Color.Gray
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                    ) {
                        Text(
                            text = nutriUpper,
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Top) {
                    val activeRecalls by viewModel.activeProductRecalls.collectAsState()
                    val recall = activeRecalls[item.id]
                    if (item.hasRecall || recall != null) {
                        IconButton(
                            onClick = onRecallClick,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Produktrückruf",
                                tint = Color.Red,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 3,
                        softWrap = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                val statusText = when {
                    item.openedDate != null -> "Geöffnet! Noch $daysLeft Tage"
                    daysLeft == null -> "Ohne Datum"
                    daysLeft < 0 -> "Abgelaufen!"
                    daysLeft == 0 -> "Läuft heute ab"
                    daysLeft == 1 -> "Noch 1 Tag"
                    daysLeft <= 3 -> "Bald fällig (noch $daysLeft Tage)"
                    else -> "Haltbar (noch $daysLeft Tage)"
                }
                Text(
                    text = buildString {
                        append(item.storageLocation)
                        if (item.isFrozen) append(" (Fach ${item.freezerDrawer})")
                        if (!item.brand.isNullOrBlank()) append(" • ${item.brand}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    softWrap = true
                )
                Spacer(modifier = Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = indicatorColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (contrastMode) indicatorColor else if (daysLeft != null && daysLeft < 0) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                    
                    // FIX: Nährwerte mit deutschem Zahlenformat (Komma statt Punkt, z.B. "20,0 g") formatiert.
                    if (viewModel.showNutritionalDetails.value) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (item.kcal > 0) {
                                Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Text("${item.kcal} kcal", fontSize = 9.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                }
                            }
                            if (item.protein > 0) {
                                Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Text(String.format(Locale.GERMANY, "%.1f g Protein", item.protein), fontSize = 9.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                }
                            }
                            if (item.sugar > 0) {
                                Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Text(String.format(Locale.GERMANY, "%.1f g Zucker", item.sugar), fontSize = 9.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                }
                            }
                            if (item.fat > 0) {
                                Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Text(String.format(Locale.GERMANY, "%.1f g Fett", item.fat), fontSize = 9.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                }
                            }
                        }
                    }

                    // MHD-Fortschrittsbalken (Ampel-Farben)
                    val expiry = item.expiryDate
                    if (expiry != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val totalDuration = (expiry - item.purchaseDate).coerceAtLeast(1L)
                        val passedDuration = (System.currentTimeMillis() - item.purchaseDate).coerceAtLeast(0L)
                        val progress = (1f - (passedDuration.toFloat() / totalDuration.toFloat())).coerceIn(0f, 1f)
                        val barColor = if (contrastMode) indicatorColor else when {
                            daysLeft == null -> Color(0xFF9E9E9E)
                            daysLeft < 0 -> Color(0xFFE53935)
                            daysLeft <= 2 -> Color(0xFFFBC02D)
                            else -> Color(0xFF4CAF50)
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth(0.6f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Vorratsschutz-Icon
                    if (item.minStock > 0) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Vorratsschutz aktiv",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = { viewModel.toggleFavorite(item) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = getFavoriteIconVector(viewModel.favoriteIconName.value),
                            contentDescription = if (item.isFavorite) "Favorit entfernen" else "Als Favorit markieren",
                            tint = if (item.isFavorite) viewModel.favoriteIconColor.value else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(text = "${item.quantity} ${item.unit}", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (item.price > 0.0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format(Locale.GERMANY, "%.2f €", item.price),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textDecoration = androidx.compose.ui.text.style.TextDecoration.None
                        )
                        if (item.lastPrice > 0.0) {
                            val currentUnit = if (item.quantity > 0) item.price / item.quantity else item.price
                            val diff = currentUnit - item.lastPrice
                            if (kotlin.math.abs(diff) >= 0.01) {
                                Spacer(modifier = Modifier.width(3.dp))
                                val isHigher = diff > 0
                                Text(
                                    text = if (isHigher) "▲+${String.format(Locale.GERMANY, "%.2f", diff)}" else "▼${String.format(Locale.GERMANY, "%.2f", diff)}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isHigher) Color(0xFFD32F2F) else Color(0xFF388E3C)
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

@Composable
fun QuickActionDragHandle(
    onSwipeUp: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val viewConfig = remember { ViewConfiguration.get(context) }
    val touchSlop = remember { viewConfig.scaledTouchSlop.toFloat() }
    val minFlingVelocity = remember { viewConfig.scaledMinimumFlingVelocity.toFloat() }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var totalDragY = 0f
                    var isDrag = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val deltaY = change.position.y - change.previousPosition.y
                        totalDragY += deltaY
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        if (!isDrag && abs(totalDragY) > touchSlop) {
                            isDrag = true
                        }

                        if (change.changedToUp()) {
                            val velocity = velocityTracker.calculateVelocity()
                            val vy = velocity.y
                            if (totalDragY < -touchSlop && (vy < -minFlingVelocity || abs(totalDragY) > touchSlop * 1.5f)) {
                                onSwipeUp()
                            } else if (!isDrag && abs(totalDragY) < touchSlop) {
                                onClick()
                            }
                            break
                        }
                    }
                }
            },
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        CircleShape
                    )
            )
            Spacer(Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.KeyboardArrowUp,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Schnellmenü ▲",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

// FIX: Alle verstreuten Buttons (QR, Kassenbon, Manuell) nach Material 3 Standard in einem zentralen Hinzufügen-FAB und Universal-BottomSheet gebündelt.
@Composable
fun UniversalSheetActionTile(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (description.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FabActionBottomSheet(
    onDismiss: () -> Unit,
    onScanBarcode: () -> Unit,
    onManualInput: () -> Unit,
    onReceiptPhoto: () -> Unit,
    onReceiptFile: () -> Unit,
    onReceiptEmail: () -> Unit,
    onOpenOffers: () -> Unit = {}
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Hinzufügen & Importieren",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(4.dp))

            // SEKTION 1: Artikel einzeln erfassen
            Text(
                text = "Artikel einzeln erfassen",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            UniversalSheetActionTile(
                icon = Icons.Rounded.QrCodeScanner,
                title = "Barcode / QR-Code scannen",
                description = "Artikel schnell per EAN-Code erfassen",
                onClick = onScanBarcode
            )

            UniversalSheetActionTile(
                icon = Icons.Rounded.Edit,
                title = "Manuell eintragen",
                description = "Name, Menge und Haltbarkeit händisch anlegen",
                onClick = onManualInput
            )

            Spacer(Modifier.height(8.dp))

            // SEKTION 2: Kassenbon importieren
            Text(
                text = "Kassenbon importieren",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            UniversalSheetActionTile(
                icon = Icons.Rounded.CameraAlt,
                title = "Foto aufnehmen",
                description = "Kassenbon fotografieren und mit KI erkennen",
                onClick = onReceiptPhoto
            )

            UniversalSheetActionTile(
                icon = Icons.AutoMirrored.Rounded.InsertDriveFile,
                title = "Datei / Galerie",
                description = "Foto oder PDF-Beleg vom Gerät auswählen",
                onClick = onReceiptFile
            )

            UniversalSheetActionTile(
                icon = Icons.Rounded.Email,
                title = "E-Mail-Postfach",
                description = "Digitale Belege (eBons) automatisch abrufen",
                onClick = onReceiptEmail
            )

            Spacer(Modifier.height(8.dp))

            // SEKTION 3: Angebote & Sparen
            Text(
                text = "Angebote & Sparen",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            UniversalSheetActionTile(
                icon = Icons.Rounded.LocalOffer,
                title = "Angebotsradar & Prospekte",
                description = "Wochenangebote lokaler Supermärkte durchstöbern",
                onClick = onOpenOffers
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun ItemModalBottomSheet(
    item: FridgeItem?,
    viewModel: FridgeViewModel,
    onDismiss: () -> Unit,
    onConfirm: (FridgeItem) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    DisposableEffect(item?.id) {
        val activity = context as? androidx.fragment.app.FragmentActivity
        val dialog = EditItemBottomSheetDialogFragment(
            item = item,
            viewModel = viewModel,
            onDismissCallback = onDismiss,
            onConfirmCallback = onConfirm
        )
        if (activity != null && !activity.supportFragmentManager.isStateSaved) {
            val existing = activity.supportFragmentManager.findFragmentByTag(EditItemBottomSheetDialogFragment.TAG)
            if (existing is androidx.fragment.app.DialogFragment) {
                existing.dismissAllowingStateLoss()
            }
            dialog.show(activity.supportFragmentManager, "${EditItemBottomSheetDialogFragment.TAG}_${item?.id ?: "new"}")
        }
        onDispose {
            if (dialog.isAdded) {
                dialog.dismissAllowingStateLoss()
            }
        }
    }
}


@Composable
fun QuantityStepper(value: Double, step: Double, onValueChange: (Double) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            val next = (value - step).coerceAtLeast(0.1)
            onValueChange(kotlin.math.round(next * 100.0) / 100.0)
        }) { Icon(Icons.Default.Remove, "Weniger") }
        Text(com.example.myapplication.data.CurrencyFormatter.formatQuantity(value), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
        IconButton(onClick = {
            val next = value + step
            onValueChange(kotlin.math.round(next * 100.0) / 100.0)
        }) { Icon(Icons.Default.Add, "Mehr") }
    }
}

@Composable
fun QuantityStepper(value: Double, onValueChange: (Double) -> Unit) {
    QuantityStepper(value = value, step = 0.5, onValueChange = onValueChange)
}

@Composable
fun UnitSelector(selected: String, onSelect: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val dynamicUnits = remember { com.example.myapplication.SettingsViewModel.getCombinedUnits(context) }
    val extraUnits = listOf("Pack.", "Kiste", "Flasche", "Dose", "Glas", "Becher", "Beutel", "Netz", "Schale", "Bund", "Tafel", "Rolle", "l")
    val units = (dynamicUnits + extraUnits).distinct()
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(selected) }
        DropdownMenu(
            expanded = expanded, 
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 300.dp)
        ) {
            units.forEach { u -> DropdownMenuItem(text = { Text(u) }, onClick = { onSelect(u); expanded = false }) }
        }
    }
}

@Composable
fun LocationTileSelector(selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        LocationTile("Kühlschrank", Icons.Default.Kitchen, selected == "Kühlschrank", Modifier.weight(1f)) { onSelect("Kühlschrank") }
        LocationTile("Gefrierfach", Icons.Default.AcUnit, selected == "Gefrierfach", Modifier.weight(1f)) { onSelect("Gefrierfach") }
        LocationTile("Vorratskammer", Icons.Default.Inventory, selected == "Vorratskammer", Modifier.weight(1f)) { onSelect("Vorratskammer") }
    }
}

@Composable
fun LocationTile(label: String, icon: ImageVector, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun ShoppingList(viewModel: FridgeViewModel, items: List<ShoppingItem>) {
    ShoppingListScreen()
}

@Composable
fun MealPlanView(viewModel: FridgeViewModel, plans: List<MealPlan>, inventory: List<FridgeItem>) {
    var showRecipeIdeas by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = { showRecipeIdeas = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Lightbulb, null)
            Spacer(Modifier.width(8.dp))
            Text("Rezept-Vorschläge aus Vorräten")
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(plans, key = { it.id }) { plan ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            val dateStr = SimpleDateFormat("EEEE, dd.MM.yyyy", Locale.GERMANY).format(Date(plan.date))
                            Text(dateStr, fontWeight = FontWeight.Bold, color = viewModel.themeColor.value)
                            Text(plan.recipeTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(onClick = { viewModel.deleteMealPlan(plan.id) }) { Icon(Icons.Default.Delete, "Löschen", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
    if (showRecipeIdeas) {
        RecipeIdeasDialog(viewModel, inventory, onDismiss = { showRecipeIdeas = false }) { suggestion ->
            viewModel.addMealPlan(MealPlan(date = System.currentTimeMillis(), recipeTitle = suggestion))
            showRecipeIdeas = false
        }
    }
}

@Composable
fun StatisticsView(
    viewModel: FridgeViewModel,
    items: List<FridgeItem>,
    wastedItems: List<WastedItem>,
    consumedItems: List<ConsumedItem>
) {
    val context = LocalContext.current
    var selectedTimeFrame by remember { mutableStateOf(StatisticsTimeFrame.DIESER_MONAT) }
    val currentMonthYear = remember { SimpleDateFormat("yyyy-MM", Locale.GERMANY).format(Date()) }
    val formattedMonthYear = remember(currentMonthYear) {
        try {
            val date = SimpleDateFormat("yyyy-MM", Locale.GERMANY).parse(currentMonthYear)
            if (date != null) SimpleDateFormat("MMMM yyyy", Locale.GERMANY).format(date) else currentMonthYear
        } catch (_: Exception) { currentMonthYear }
    }
    val budget by viewModel.getBudget(currentMonthYear).collectAsState(initial = null)
    var showBudgetDialog by remember { mutableStateOf(false) }

    val statisticsViewModel: com.example.myapplication.StatisticsViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val isExportingPdf by statisticsViewModel.isExportingPdf.collectAsState()

    val filteredWasted = remember(wastedItems, selectedTimeFrame) {
        StatisticsHelper.filterWastedByTimeframe(wastedItems, selectedTimeFrame)
    }
    val filteredConsumed = remember(consumedItems, selectedTimeFrame) {
        StatisticsHelper.filterConsumedByTimeframe(consumedItems, selectedTimeFrame)
    }

    val totalValue = remember(items) { items.sumOf { it.price * it.quantity } }
    val totalCount = remember(items) { items.sumOf { it.quantity } }
    val sustainability = remember(filteredConsumed, filteredWasted) {
        StatisticsHelper.calculateSustainabilityStats(filteredConsumed, filteredWasted)
    }
    val freshness = remember(items) {
        StatisticsHelper.calculateFreshnessOverview(items)
    }
    val locationStats = remember(items) {
        StatisticsHelper.calculateLocationStats(items)
    }
    val categoryStats = remember(items) {
        StatisticsHelper.calculateCategoryStats(items)
    }
    val wasteByCategory = remember(filteredWasted) {
        StatisticsHelper.calculateWasteByCategory(filteredWasted)
    }
    val topWasted = remember(filteredWasted) {
        StatisticsHelper.calculateTopWasted(filteredWasted)
    }
    val topConsumed = remember(filteredConsumed) {
        StatisticsHelper.calculateTopConsumed(filteredConsumed)
    }
    val nutritionStats = remember(items) {
        StatisticsHelper.calculateNutritionStats(items)
    }
    val wasteTrend = remember(wastedItems, selectedTimeFrame) {
        StatisticsHelper.calculateWasteTrend(wastedItems, selectedTimeFrame)
    }
    val costProjection = remember(wastedItems, selectedTimeFrame) {
        StatisticsHelper.calculateCostProjection(wastedItems, selectedTimeFrame)
    }

    val limitVal = budget?.limit ?: 500.0
    val budgetRatio = if (limitVal > 0.0) (totalValue / limitVal).toFloat().coerceIn(0f, 1.5f) else 0f
    val budgetColor = when {
        budgetRatio > 1.0f -> Color(0xFFD32F2F)
        budgetRatio > 0.75f -> Color(0xFFF57C00)
        else -> Color(0xFF2E7D32)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // FIX: Auch der Statistik-Reiter der Hauptnavigation nutzt die Wochenkarte.
        item { com.example.myapplication.ui.screens.WeeklyBalanceShare(consumedItems) }
        // 1. Zeitraum-Filter & Teilen
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.BarChart, null, tint = viewModel.themeColor.value, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Statistik & Analyse",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            statisticsViewModel.exportStatisticsPdf(context, selectedTimeFrame)
                        },
                        enabled = !isExportingPdf
                    ) {
                        if (isExportingPdf) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = viewModel.themeColor.value
                            )
                        } else {
                            Icon(
                                Icons.Default.PictureAsPdf,
                                contentDescription = "PDF-Bericht exportieren",
                                tint = viewModel.themeColor.value
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val report = StatisticsHelper.generateShareReport(
                                timeFrameTitle = selectedTimeFrame.title,
                                inventoryCount = totalCount.toInt(),
                                inventoryValue = totalValue,
                                consumedCount = sustainability.consumedCount,
                                wastedCount = sustainability.wastedCount,
                                wastedValue = sustainability.wastedValue,
                                wastedCo2 = sustainability.wastedCo2,
                                freshnessScore = freshness.freshnessScore,
                                nutritionStats = nutritionStats,
                                wasteTrend = wasteTrend,
                                costProjection = costProjection,
                                topConsumedItems = topConsumed,
                                topWastedItems = topWasted
                            )
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, report)
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Statistikbericht teilen"))
                        }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Bericht teilen", tint = viewModel.themeColor.value)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StatisticsTimeFrame.values()) { tf ->
                    FilterChip(
                        selected = (selectedTimeFrame == tf),
                        onClick = { selectedTimeFrame = tf },
                        label = { Text(tf.title) }
                    )
                }
            }
        }

        // 2. KPI Grid (4 Hero Kacheln)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                // Vorratswert
                ElevatedCard(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Kitchen, null, tint = viewModel.themeColor.value, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Vorratswert", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = String.format(Locale.GERMANY, "%.2f €", totalValue),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "${items.size} Produkte • $totalCount Stk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Rettungs-Quote
                ElevatedCard(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Eco, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Verwertung", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = String.format(Locale.GERMANY, "%.1f %%", sustainability.rescueRate),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (sustainability.rescueRate >= 80.0) Color(0xFF2E7D32) else Color(0xFFF57C00),
                            maxLines = 1,
                            softWrap = false
                        )
                        // FIX: Double-Teilmengen sauber formatieren
                        Text("${com.example.myapplication.data.CurrencyFormatter.formatQuantity(sustainability.consumedCount)} verbraucht", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, maxLines = 1, softWrap = false)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                // Müll / Verlust
                ElevatedCard(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Delete, null, tint = Color(0xFFD32F2F), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Müll-Verlust", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = String.format(Locale.GERMANY, "%.2f €", sustainability.wastedValue),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (sustainability.wastedValue > 0.0) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        // FIX: Double-Teilmengen sauber formatieren
                        Text("${com.example.myapplication.data.CurrencyFormatter.formatQuantity(sustainability.wastedCount)} weggeworfen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, maxLines = 1, softWrap = false)
                    }
                }

                // CO2
                ElevatedCard(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Public, null, tint = Color(0xFF1976D2), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CO₂-Verlust", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = String.format(Locale.GERMANY, "%.1f kg", sustainability.wastedCo2),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text("CO₂e Belastung", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // 3. Monats-Budget & Tracker
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Monats-Budget ($formattedMonthYear)",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { showBudgetDialog = true },
                            modifier = Modifier.widthIn(min = 104.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Anpassen", maxLines = 1, softWrap = false)
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { budgetRatio.coerceAtMost(1f) },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                        color = budgetColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Aktueller Wert: ${String.format(Locale.GERMANY, "%.2f €", totalValue)}", style = MaterialTheme.typography.bodySmall)
                        Text("Limit: ${String.format(Locale.GERMANY, "%.2f €", limitVal)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    val diff = limitVal - totalValue
                    val diffText = if (diff >= 0) "Noch ${String.format(Locale.GERMANY, "%.2f €", diff)} verfügbar" else "Budget um ${String.format(Locale.GERMANY, "%.2f €", -diff)} überschritten!"
                    Text(
                        text = diffText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = budgetColor
                    )
                }
            }
        }

        // 4. Frische-Score & MHD Ampel
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Frische-Gesundheit", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                freshness.freshnessScore >= 80 -> Color(0xFF2E7D32)
                                freshness.freshnessScore >= 50 -> Color(0xFFF57C00)
                                else -> Color(0xFFD32F2F)
                            }
                        ) {
                            Text(
                                text = "${freshness.freshnessScore} %",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF2E7D32)))
                                Spacer(Modifier.width(4.dp))
                                Text("Frisch", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text("${freshness.freshCount}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFF57C00)))
                                Spacer(Modifier.width(4.dp))
                                Text("Bald fällig", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text("${freshness.expiringSoonCount}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = Color(0xFFF57C00))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFD32F2F)))
                                Spacer(Modifier.width(4.dp))
                                Text("Abgelaufen", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text("${freshness.expiredCount}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = Color(0xFFD32F2F))
                        }
                    }
                }
            }
        }

        // Ernährungs-Analyse
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ernährungs-Analyse", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Total kcal", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text("${nutritionStats.totalKcal} kcal", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = viewModel.themeColor.value)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Ø Protein", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text(String.format(Locale.GERMANY, "%.1f g", nutritionStats.averageProtein), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Vegan %", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text("${nutritionStats.veganPercentage}%", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = Color(0xFF2E7D32))
                        }
                    }
                }
            }
        }

        // 5. Lagerort-Verteilung
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Lagerort-Verteilung", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    locationStats.forEach { loc ->
                        val locPct = if (totalValue > 0.0) (loc.totalValue / totalValue).toFloat() else 0f
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${loc.location} (${loc.count} Artikel)", style = MaterialTheme.typography.bodySmall)
                                Text(String.format(Locale.GERMANY, "%.2f €", loc.totalValue), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { locPct },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = viewModel.themeColor.value,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 6. Top Kategorien im Vorrat
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Top Kategorien im Vorrat", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    if (categoryStats.isEmpty()) {
                        Text("Noch keine Artikel im Vorrat vorhanden.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    } else {
                        categoryStats.take(4).forEach { cat ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val displayCatName = FoodCategory.values().find {
                                        it.displayName.equals(cat.category, ignoreCase = true) ||
                                        it.name.replace("_", " ").equals(cat.category, ignoreCase = true)
                                    }?.displayName ?: cat.category
                                    
                                    Text(displayCatName, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                                    Text("${cat.count} Artikel • ${cat.percentage} %", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                }
                                Text(String.format(Locale.GERMANY, "%.2f €", cat.totalValue), fontWeight = FontWeight.Bold)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                    }
                }
            }
        }

        // 7. Verschwendungs-Analyse (Müll-Kategorien & Top-Verluste)
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Lieblingsprodukte & Verlust (${selectedTimeFrame.title})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)

                    // Trend-Anzeige
                    if (selectedTimeFrame != StatisticsTimeFrame.GESAMT && wasteTrend.previousPeriodLoss > 0.0) {
                        val trendIcon = if (wasteTrend.isImproving) Icons.AutoMirrored.Filled.TrendingDown else Icons.AutoMirrored.Filled.TrendingUp
                        val trendColor = if (wasteTrend.isImproving) Color(0xFF2E7D32) else Color(0xFFD32F2F)
                        val trendText = if (wasteTrend.trendPercentage > 0) "+${wasteTrend.trendPercentage}%" else "${wasteTrend.trendPercentage}%"
                        
                        Surface(
                            color = trendColor.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(trendIcon, contentDescription = null, tint = trendColor, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Verlust-Trend zur Vorperiode", style = MaterialTheme.typography.labelMedium)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(trendText, fontWeight = FontWeight.Bold, color = trendColor)
                                        Text(" (${String.format(Locale.GERMANY, "%.2f €", wasteTrend.previousPeriodLoss)} → ${String.format(Locale.GERMANY, "%.2f €", wasteTrend.currentPeriodLoss)})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    
                    if (costProjection.isProjectionApplicable && selectedTimeFrame == StatisticsTimeFrame.DIESER_MONAT) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.TrendingUp, contentDescription = "Prognose", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Verlust-Prognose für diesen Monat", style = MaterialTheme.typography.labelMedium)
                                    Text("~ ${String.format(Locale.GERMANY, "%.2f €", costProjection.projectedWasteValue)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    if (topConsumed.isNotEmpty()) {
                        Text("Meist verbrauchte Artikel:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        topConsumed.forEach { item ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("• ${item.name}", style = MaterialTheme.typography.bodyMedium)
                                Text("${item.count}x", style = MaterialTheme.typography.bodySmall, color = Color(0xFF2E7D32))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    if (filteredWasted.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                            Icon(Icons.Default.Celebration, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ausgezeichnet! In diesem Zeitraum wurde nichts weggeworfen.", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        Text("Häufigste Müll-Kategorien:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        wasteByCategory.take(3).forEach { wc ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                val displayWcName = FoodCategory.values().find {
                                    it.displayName.equals(wc.category, ignoreCase = true) ||
                                    it.name.replace("_", " ").equals(wc.category, ignoreCase = true)
                                }?.displayName ?: wc.category
                                
                                Text("• $displayWcName (${wc.count}x)", style = MaterialTheme.typography.bodyMedium)
                                Text("${String.format(Locale.GERMANY, "%.2f €", wc.totalLoss)} (-${wc.totalCo2} kg CO₂)", style = MaterialTheme.typography.bodySmall, color = Color(0xFFD32F2F))
                            }
                        }

                        if (topWasted.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("Häufigste weggeworfene Artikel:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            topWasted.forEach { item ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("• ${item.name}", style = MaterialTheme.typography.bodyMedium)
                                    Text("${item.count}x (${String.format(Locale.GERMANY, "%.2f €", item.totalLoss)})", style = MaterialTheme.typography.bodySmall, color = Color(0xFFD32F2F))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 8. Nachhaltigkeits-Tipps
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lightbulb, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.width(8.dp))
                        Text("Spar- & Frische-Tipp", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    val tipText = when {
                        freshness.expiredCount > 0 -> "Du hast ${freshness.expiredCount} abgelaufene Produkte. Prüfe vor dem Wegwerfen mit Geruch & Geschmack, ob sie noch gut sind!"
                        freshness.expiringSoonCount > 0 -> "${freshness.expiringSoonCount} Artikel laufen bald ab. Nutze die Rezept-Ideen im 'Plan'-Tab, um sie zeitnah zu verwerten!"
                        wasteByCategory.any { it.category.contains("Obst", true) || it.category.contains("Gemüse", true) } -> "Obst & Gemüse landen bei dir am häufigsten im Müll. Lagere Bananen und Äpfel getrennt voneinander, um Nachreifen zu stoppen!"
                        else -> "Toll gemacht! Durch deine Vorrats-Organisation sparst du bares Geld und schützt die Umwelt."
                    }
                    Text(tipText, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(80.dp))
        }
    }

    if (showBudgetDialog) {
        BudgetEditDialog(currentMonthYear, budget?.limit ?: 500.0, onDismiss = { showBudgetDialog = false }) { newLimit ->
            viewModel.setBudgetLimit(currentMonthYear, newLimit)
            showBudgetDialog = false
        }
    }
}

@Composable
fun BudgetEditDialog(monthYear: String, currentLimit: Double, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) {
    var limitInput by remember { mutableStateOf(currentLimit.toString()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Budget für $monthYear") }, text = { OutlinedTextField(value = limitInput, onValueChange = { limitInput = it }, label = { Text("Limit (€)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) }, confirmButton = { Button(onClick = { limitInput.toDoubleOrNull()?.let { onConfirm(it) } }) { Text("Speichern") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsDialog(
    viewModel: FridgeViewModel,
    onDismiss: () -> Unit,
    onStartTour: () -> Unit = {},
    onOpenHelp: () -> Unit = {}
) {
    val context = LocalContext.current
    var tempExpiryDays by remember { mutableIntStateOf(viewModel.expiryWarningDays.intValue) }
    var tempHouseholdSize by remember { mutableIntStateOf(viewModel.householdSize.intValue) }
    var tempCompactMode by remember { mutableStateOf(viewModel.isCompactMode.value) }
    var tempCornerRadius by remember { mutableIntStateOf(viewModel.cardCornerRadius.intValue) }
    var tempThemeColor by remember { mutableStateOf(viewModel.themeColor.value) }
    var tempFavoriteIconName by remember { mutableStateOf(viewModel.favoriteIconName.value) }
    var tempFavoriteIconColor by remember { mutableStateOf(viewModel.favoriteIconColor.value) }
    var tempAppIconIndex by remember { mutableIntStateOf(viewModel.currentIconIndex.intValue) }
    var tempDietProfile by remember { mutableStateOf(viewModel.selectedDietProfile.value) }
    var tempSwipeLeft by remember { mutableStateOf(viewModel.swipeLeftAction.value) }
    var tempSwipeRight by remember { mutableStateOf(viewModel.swipeRightAction.value) }
    var tempSwipeUp by remember { mutableStateOf(viewModel.swipeUpAction.value) }
    var tempSwipeDown by remember { mutableStateOf(viewModel.swipeDownAction.value) }
    var tempShareCorrections by remember { mutableStateOf(viewModel.shareCorrectionsEnabled.value) }
    var tempUseGeminiNano by remember { mutableStateOf(viewModel.useGeminiNano.value) }
    val isGeminiNanoSupported by viewModel.isGeminiNanoSupported.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.updatePendingCorrectionsCount()
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.restoreBackup(context, it) }
    }

    val themeColorPalette = listOf(
        Color(0xFF4CAF50), Color(0xFF2196F3), Color(0xFF009688), Color(0xFF9C27B0),
        Color(0xFFFF9800), Color(0xFFE53935), Color(0xFFFFB300), Color(0xFFE91E63)
    )

    val favoriteIconPalette = listOf(
        Color(0xFFFFB300), Color(0xFFE53935), Color(0xFF4CAF50), Color(0xFF2196F3),
        Color(0xFF9C27B0), Color(0xFFFF9800), Color(0xFFE91E63)
    )

    val fifteenIcons = listOf(
        "Star" to Icons.Default.Star,
        "Heart" to Icons.Default.FavoriteBorder,
        "Favorite" to Icons.Default.Favorite,
        "Bookmark" to Icons.Default.Bookmark,
        "PushPin" to Icons.Default.PushPin,
        "WorkspacePremium" to Icons.Default.WorkspacePremium,
        "LocalFireDepartment" to Icons.Default.LocalFireDepartment,
        "Lightbulb" to Icons.Default.Lightbulb,
        "CheckCircle" to Icons.Default.CheckCircle,
        "ShoppingBag" to Icons.Default.ShoppingBag,
        "LocalMall" to Icons.Default.LocalMall,
        "Loyalty" to Icons.Default.Loyalty,
        "Diamond" to Icons.Default.Diamond,
        "Celebration" to Icons.Default.Celebration,
        "Eco" to Icons.Default.Eco
    )

    val actionOptions = listOf("Verbraucht", "Müll", "Löschen", "Geöffnet", "Favorit", "Bearbeiten")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Settings, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text("Einstellungen", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            }
        },
        confirmButton = {
            Button(onClick = {
                viewModel.setExpiryWarningDays(tempExpiryDays)
                viewModel.setHouseholdSize(tempHouseholdSize)
                viewModel.setCompactMode(tempCompactMode)
                viewModel.setCardCornerRadius(tempCornerRadius)
                viewModel.setThemeColor(tempThemeColor)
                viewModel.setFavoriteIcon(tempFavoriteIconName)
                viewModel.setFavoriteIconColor(tempFavoriteIconColor)
                viewModel.setAppIcon(context, tempAppIconIndex)
                viewModel.setDietProfile(tempDietProfile)
                viewModel.setSwipeLeftAction(tempSwipeLeft)
                viewModel.setSwipeRightAction(tempSwipeRight)
                viewModel.setSwipeUpAction(tempSwipeUp)
                viewModel.setSwipeDownAction(tempSwipeDown)
                viewModel.setShareCorrectionsEnabled(tempShareCorrections)
                viewModel.setUseGeminiNano(tempUseGeminiNano)
                onDismiss()
            }) { Text("Speichern") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Sektion 1: Erscheinungsbild
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Palette, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("1. Erscheinungsbild", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))

                    Text("Akzentfarbe:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        themeColorPalette.forEach { color ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (tempThemeColor.toArgb() == color.toArgb()) 3.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape
                                    )
                                    .clickable { tempThemeColor = color }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Karten-Abrundung: ${tempCornerRadius} dp", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = tempCornerRadius.toFloat(),
                        onValueChange = { tempCornerRadius = it.toInt() },
                        valueRange = 4f..24f
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Kompaktmodus aktivieren", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = tempCompactMode, onCheckedChange = { tempCompactMode = it })
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Favoriten-Symbol (15 Optionen):", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(fifteenIcons) { (iconKey, vector) ->
                            val isSelected = (tempFavoriteIconName == iconKey)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .border(if (isSelected) 2.dp else 0.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                    .clickable { tempFavoriteIconName = iconKey }
                            ) {
                                Icon(
                                    imageVector = vector,
                                    contentDescription = iconKey,
                                    tint = if (isSelected) tempFavoriteIconColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("Symbolfarbe:", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        favoriteIconPalette.forEach { color ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (tempFavoriteIconColor.toArgb() == color.toArgb()) 3.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape
                                    )
                                    .clickable { tempFavoriteIconColor = color }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("App-Icon Design (20 Varianten):", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))

                    val iconTints = listOf(
                        Color(0xFF4CAF50), Color(0xFF2196F3), Color(0xFFE53935), Color(0xFF9C27B0),
                        Color(0xFFFF9800), Color(0xFF009688), Color(0xFFFFB300), Color(0xFFE91E63),
                        Color(0xFF3F51B5), Color(0xFF00BCD4), Color(0xFF8BC34A), Color(0xFFCDDC39),
                        Color(0xFFFF5722), Color(0xFF795548), Color(0xFF607D8B), Color(0xFF00E676),
                        Color(0xFFFF1744), Color(0xFF651FFF), Color(0xFF00E5FF), Color(0xFFFFC400)
                    )
                    val iconNames = listOf(
                        "Classic", "Ocean Blue", "Ruby Red", "Neon Purple",
                        "Sunset Gold", "Emerald", "Amber", "Pink Blossom",
                        "Deep Indigo", "Cyan Ice", "Lime Fresh", "Citrus",
                        "Fiery Orange", "Wood Warm", "Slate Minimal", "Mint Bio",
                        "Crimson", "Royal Violet", "Electric Cyan", "Gold Premium"
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items((1..20).toList()) { index ->
                            val isSelected = (tempAppIconIndex == index)
                            val tintColor = iconTints.getOrElse(index - 1) { MaterialTheme.colorScheme.primary }
                            val iconName = iconNames.getOrElse(index - 1) { "Variant $index" }
                            val resId = remember(index) {
                                context.resources.getIdentifier(
                                    "ic_launcher_variant_%02d".format(Locale.US, index),
                                    "mipmap",
                                    context.packageName
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .border(
                                        width = if (isSelected) 2.5.dp else 0.dp,
                                        color = tintColor,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { tempAppIconIndex = index }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(8.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                    ) {
                                        if (resId != 0) {
                                            Image(
                                                painter = painterResource(id = resId),
                                                contentDescription = iconName,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Kitchen,
                                                contentDescription = iconName,
                                                tint = tintColor,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = iconName,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Sektion 2: Kassenbon & Community
                item {
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DocumentScanner, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("2. Kassenbon & Community", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Lokale On-Device-KI (Gemini Nano)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isGeminiNanoSupported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    )
                                    if (!isGeminiNanoSupported) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            "Auf diesem Gerät nicht verfügbar (erfordert Android 14+ mit AICore-Unterstützung, z. B. Pixel 8+, Galaxy S24+)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                                Switch(
                                    checked = if (isGeminiNanoSupported) tempUseGeminiNano else false,
                                    onCheckedChange = { tempUseGeminiNano = it },
                                    enabled = isGeminiNanoSupported
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Erkennung automatisch verbessern",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Anonyme Belegkorrekturen teilen, um das Beleg-Lernen dauerhaft zu verbessern",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = tempShareCorrections,
                                    onCheckedChange = { tempShareCorrections = it }
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CloudDone, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Synchronisiert: ${viewModel.syncedCorrectionsCount.intValue}", style = MaterialTheme.typography.bodySmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Schedule, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Warteschlange: ${viewModel.pendingCorrectionsCount.intValue}", style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.syncPendingCorrections() },
                                    enabled = !viewModel.isSyncingCorrections.value,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    if (viewModel.isSyncingCorrections.value) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Sync...", fontSize = 11.sp)
                                    } else {
                                        Icon(Icons.Outlined.Sync, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Sofort-Sync", fontSize = 11.sp, maxLines = 1)
                                    }
                                }

                                OutlinedButton(
                                    onClick = { viewModel.exportCorrectionsJson(context) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Outlined.FileDownload, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export (.json)", fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Sektion 3: Benachrichtigungen & Haushalt
                item {
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Notifications, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("3. Benachrichtigungen & Haushalt", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))

                    Text("MHD-Vorwarnung: ab $tempExpiryDays Tage vor Ablauf", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = tempExpiryDays.toFloat(),
                        onValueChange = { tempExpiryDays = it.toInt() },
                        valueRange = 1f..14f
                    )

                    Text("Haushaltsgröße: $tempHouseholdSize Personen", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = tempHouseholdSize.toFloat(),
                        onValueChange = { tempHouseholdSize = it.toInt() },
                        valueRange = 1f..10f
                    )

                    Spacer(Modifier.height(4.dp))
                    Text("Wischgesten & Aktionen:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))

                    var expLeft by remember { mutableStateOf(false) }
                    var expRight by remember { mutableStateOf(false) }
                    var expUp by remember { mutableStateOf(false) }
                    var expDown by remember { mutableStateOf(false) }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wischen Links", style = MaterialTheme.typography.bodySmall)
                            Box {
                                OutlinedButton(onClick = { expLeft = true }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 4.dp)) {
                                    Text(tempSwipeLeft, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(expanded = expLeft, onDismissRequest = { expLeft = false }) {
                                    actionOptions.forEach { act ->
                                        DropdownMenuItem(text = { Text(act) }, onClick = { tempSwipeLeft = act; expLeft = false })
                                    }
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wischen Rechts", style = MaterialTheme.typography.bodySmall)
                            Box {
                                OutlinedButton(onClick = { expRight = true }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 4.dp)) {
                                    Text(tempSwipeRight, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(expanded = expRight, onDismissRequest = { expRight = false }) {
                                    actionOptions.forEach { act ->
                                        DropdownMenuItem(text = { Text(act) }, onClick = { tempSwipeRight = act; expRight = false })
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wischen Oben", style = MaterialTheme.typography.bodySmall)
                            Box {
                                OutlinedButton(onClick = { expUp = true }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 4.dp)) {
                                    Text(tempSwipeUp, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(expanded = expUp, onDismissRequest = { expUp = false }) {
                                    actionOptions.forEach { act ->
                                        DropdownMenuItem(text = { Text(act) }, onClick = { tempSwipeUp = act; expUp = false })
                                    }
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wischen Unten", style = MaterialTheme.typography.bodySmall)
                            Box {
                                OutlinedButton(onClick = { expDown = true }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 4.dp)) {
                                    Text(tempSwipeDown, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(expanded = expDown, onDismissRequest = { expDown = false }) {
                                    actionOptions.forEach { act ->
                                        DropdownMenuItem(text = { Text(act) }, onClick = { tempSwipeDown = act; expDown = false })
                                    }
                                }
                            }
                        }
                    }
                }

                // Sektion 4: Daten, Support & System
                item {
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Storage, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("4. Daten, Support & Export", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))

                    var showWebCompanion by remember { mutableStateOf(false) }
                    if (showWebCompanion) {
                        WebCompanionDialog(viewModel = viewModel, onDismiss = { showWebCompanion = false })
                    }

                    OutlinedButton(
                        onClick = { showWebCompanion = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Computer, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Mit PC verbinden (WLAN-Modus)", fontWeight = FontWeight.SemiBold)
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.exportBackup(context) }, modifier = Modifier.weight(1f)) {
                            Text("Backup sichern", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                            Text("Backup laden", fontSize = 12.sp, maxLines = 1)
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenHelp()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.HelpOutline, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Handbuch & FAQ", fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onStartTour()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tour starten", fontSize = 11.sp, maxLines = 1)
                        }
                    }

                    // FIX: Datenschutzerklärungs-Link (GitHub Pages) und In-App-Disclaimer in den Einstellungen ergänzt.
                    var showLegalDisclaimerDialog by remember { mutableStateOf(false) }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://uwehartmannjena-lang.github.io/KuehlschrankAPP/privacy"))
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(context, "Konnte Browser nicht öffnen", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Text("Datenschutz", fontSize = 11.sp)
                        }
                        TextButton(onClick = { showLegalDisclaimerDialog = true }) {
                            Text("Haftungsausschluss", fontSize = 11.sp)
                        }
                    }

                    if (showLegalDisclaimerDialog) {
                        AlertDialog(
                            onDismissRequest = { showLegalDisclaimerDialog = false },
                            title = { Text("Haftungsausschluss", fontWeight = FontWeight.Bold) },
                            text = {
                                Text(
                                    "Alle Angaben zu Mindesthaltbarkeitsdaten (MHD) sowie zur Kassenbon- und KI-Erkennung sind unverbindliche Hilfsmittel ohne Gewähr. Bitte prüfe Lebensmittel vor dem Verzehr stets selbst.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            confirmButton = {
                                Button(onClick = { showLegalDisclaimerDialog = false }) {
                                    Text("Verstanden")
                                }
                            }
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { viewModel.clearInventory() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Alle Artikel löschen", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    )
}



@Composable
fun RecipeIdeasDialog(viewModel: FridgeViewModel, inventory: List<FridgeItem>, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.getRecipeSuggestions() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rezept-Ideen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (viewModel.isRecipeLoading.value) CircularProgressIndicator()
                else viewModel.recipeSuggestions.forEach { Text("• $it", modifier = Modifier.clickable { onSelect(it) }) }
                Button(onClick = { 
                    ChefkochHelper.openChefkoch(context, inventory.filter { it.expiryDate != null }.map { it.name })
                }, modifier = Modifier.fillMaxWidth()) { Text("Auf Chefkoch suchen") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } }
    )
}

@Composable
fun ImageZoomDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { }, text = { Text("Bild-Vorschau") })
}

@Composable
fun ProductInfoDialog(item: FridgeItem, viewModel: FridgeViewModel, onDismiss: () -> Unit) {
    val daysLeft = item.expiryDate?.let { calculateDaysRemaining(it) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ProductThumbnail(
                        imageUrl = item.imageUrl,
                        category = item.category,
                        itemName = item.name,
                        storageLocation = item.storageLocation,
                        modifier = Modifier.size(100.dp)
                    )
                }

                // Status info (Ampelsystem)
                val opened = item.openedDate
                val (statusColor, statusInfo) = when {
                    opened != null -> {
                        val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(Date(opened))
                        Pair(Color(0xFFFBC02D), if (daysLeft == null) stringResource(R.string.fr_opened, date)
                            else stringResource(R.string.fr_opened_days, date, daysLeft))
                    }
                    daysLeft == null -> Pair(Color(0xFF9E9E9E), "Kein Ablaufdatum")
                    daysLeft < 0 -> Pair(Color(0xFFE53935), "Abgelaufen!")
                    daysLeft <= 2 -> Pair(Color(0xFFFBC02D), if (daysLeft == 0) "Läuft heute ab" else "Bald fällig (noch $daysLeft Tage)")
                    else -> Pair(Color(0xFF4CAF50), "Haltbar (noch $daysLeft Tage)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                    Spacer(Modifier.width(6.dp))
                    Text(statusInfo, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }

                // Lagertipp
                val storageTip = remember(item.name) { SeasonHelper.getStorageTip(item.name) }
                if (storageTip != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Row(modifier = Modifier.padding(8.dp)) {
                            Icon(Icons.Default.Lightbulb, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(storageTip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = { viewModel.consumeItem(item); onDismiss() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                    ) {
                        Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Verbraucht", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = { viewModel.markAsOpened(item); onDismiss() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF57C00))
                    ) {
                        Icon(Icons.Default.Schedule, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Offen", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = { viewModel.wasteItem(item); onDismiss() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                    ) {
                        Icon(Icons.Default.Delete, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Müll", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }
                
                OutlinedButton(
                    onClick = { viewModel.enrichItemManually(item); onDismiss() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudDownload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Bilder & Infos online suchen")
                }

                Text("Lagerort: ${item.storageLocation}")
                Text("Menge & Einheit: ${item.quantity} ${item.unit}")
                val formattedPurchaseDate = remember(item.purchaseDate) {
                    SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date(item.purchaseDate))
                }
                Text("Gekauft am: $formattedPurchaseDate")

                val purchaseHistory by viewModel.getPurchaseHistoryForProduct(item.name).collectAsState(initial = emptyList())
                if (purchaseHistory.isNotEmpty()) {
                    Text("Kaufhistorie:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp)
                    ) {
                        purchaseHistory.take(5).forEach { entry ->
                            val displayStore = if (entry.storeName.isBlank() || entry.storeName == "Supermarkt") "Kaufland" else entry.storeName
                            Text(
                                text = "• ${entry.purchaseDate} – $displayStore – ${String.format(Locale.GERMANY, "%.2f €", entry.price)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (!item.receiptId.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            viewModel.showImportPreview.value = true
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Icon(Icons.Default.Receipt, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Zugehörigen Kassenbon ansehen")
                    }
                }
                if (!item.brand.isNullOrBlank()) Text("Marke: ${item.brand}")
                if (item.kcal > 0) Text("Kalorien: ${item.kcal} kcal/100g")
                if (item.nutriScore.isNotBlank()) {
                    val scoreUpper = item.nutriScore.uppercase().trim()
                    val displayScore = when {
                        scoreUpper in listOf("A", "B", "C", "D", "E") -> scoreUpper
                        scoreUpper.contains("NOT") || scoreUpper.contains("N/A") -> "Nicht anwendbar"
                        else -> scoreUpper
                    }
                    Text("Nutri-Score: $displayScore")
                }
                if (item.ecoScore.isNotBlank()) {
                    val ecoUpper = item.ecoScore.uppercase().trim()
                    val displayEco = when {
                        ecoUpper in listOf("A", "B", "C", "D", "E") -> ecoUpper
                        ecoUpper.contains("NOT") || ecoUpper.contains("N/A") -> "Nicht anwendbar"
                        else -> ecoUpper
                    }
                    Text("Eco-Score: $displayEco")
                }
                val priceHistory by viewModel.getPriceHistory(item.id).collectAsState(initial = emptyList())
                if (priceHistory.isNotEmpty()) {
                    Text("Preisverlauf:", fontWeight = FontWeight.Bold)
                    priceHistory.forEach { Text("${String.format(Locale.GERMANY, "%.2f", it.price)} € am ${SimpleDateFormat("dd.MM", Locale.GERMANY).format(Date(it.date))}") }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("OK") } }
    )
}

fun openRetailerWebsite(context: Context, retailer: String, productName: String? = null, zip: String = "") {
    // FIX: Gespeicherte PLZ des Nutzers aus SharedPreferences übergeben, falls zip leer ist.
    val effectiveZip = if (zip.isNotBlank()) zip else {
        val prefs = context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
        prefs.getString("user_zip_code", "07743") ?: "07743"
    }
    val url = buildProspektUrl(
        store = retailer,
        productName = productName.orEmpty(),
        zipCode = effectiveZip
    )
    openProspektInCustomTab(context, url)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebCompanionDialog(
    viewModel: FridgeViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isServerRunning by remember { mutableStateOf(WebCompanionServer.isRunning) }
    var ipAddress by remember { mutableStateOf(WebCompanionServer.getLocalIpAddress(context)) }
    var pin by remember { mutableStateOf(WebCompanionServer.currentPin) }
    var port by remember { mutableStateOf(WebCompanionServer.currentPort) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val url = "http://$ipAddress:$port"

    LaunchedEffect(isServerRunning, ipAddress, port) {
        if (isServerRunning) {
            qrBitmap = QrUtils.generateQrCode(url, 400)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mit PC verbinden (WLAN-Modus)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isServerRunning) {
                    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                    Text(
                        text = "1. Öffne folgende Adresse im Browser auf deinem PC:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    SelectionContainer {
                        Text(
                            text = url,
                            style = MaterialTheme.typography.titleMedium.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                try {
                                    uriHandler.openUri(url)
                                } catch (e: Exception) {
                                    android.util.Log.w("ProductLink", "Link konnte nicht geöffnet werden: ${e.javaClass.simpleName}")
                                }
                            }
                        )
                    }

                    Text(
                        text = "Alternativ über USB: adb reverse tcp:$port tcp:$port\nAufruf am PC: http://localhost:$port",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )

                    qrBitmap?.let { bitmap ->
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "QR Code",
                            modifier = Modifier.size(180.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Sicherheits-PIN für PC-Browser:", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = pin,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 4.sp
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val stopIntent = Intent(context, com.example.myapplication.web.WebServerService::class.java).apply {
                                action = "STOP"
                            }
                            context.startService(stopIntent)
                            WebCompanionServer.stopServer()
                            isServerRunning = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Stop, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Server Stoppen")
                    }
                } else {
                    Text(
                        text = "Starte den lokalen Webserver, um deinen Kühlschrank bequem vom PC aus zu verwalten.",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Button(
                        onClick = {
                            WebCompanionServer.startServer(context, viewModel)
                            val startIntent = Intent(context, com.example.myapplication.web.WebServerService::class.java)
                            try {
                                androidx.core.content.ContextCompat.startForegroundService(context, startIntent)
                            } catch (e: SecurityException) {
                                com.example.myapplication.AppLogger.log(com.example.myapplication.AppLogger.Level.ERROR, com.example.myapplication.AppLogger.Category.UI, "WebServerService Start fehlgeschlagen (SecurityException)")
                            } catch (e: Exception) {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                                    com.example.myapplication.AppLogger.log(com.example.myapplication.AppLogger.Level.WARN, com.example.myapplication.AppLogger.Category.UI, "WebServerService Foreground-Start blockiert")
                                } else {
                                    com.example.myapplication.AppLogger.log(com.example.myapplication.AppLogger.Level.WARN, com.example.myapplication.AppLogger.Category.UI, "WebServerService Start fehlgeschlagen (${e.javaClass.simpleName})")
                                }
                            }
                            isServerRunning = true
                            ipAddress = WebCompanionServer.getLocalIpAddress(context)
                            pin = WebCompanionServer.currentPin
                            port = WebCompanionServer.currentPort
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Webserver Starten")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Schließen")
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FridgeItemGridCard(
    item: FridgeItem,
    viewModel: FridgeViewModel,
    onEdit: () -> Unit,
    onLongClick: () -> Unit
) {
    val daysLeft = item.expiryDate?.let { calculateDaysRemaining(it) }
    val indicatorColor = when {
        daysLeft == null -> Color(0xFF9E9E9E)
        daysLeft < 0 -> Color(0xFFE53935)
        daysLeft <= 2 -> Color(0xFFFBC02D)
        else -> Color(0xFF4CAF50)
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onEdit, onLongClick = onLongClick),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                ProductThumbnail(item.imageUrl, item.category, item.name, item.storageLocation, Modifier.size(60.dp))
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(indicatorColor)
                        .align(Alignment.TopEnd)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(item.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${item.quantity} ${item.unit}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FridgeItemGalleryCard(
    item: FridgeItem,
    viewModel: FridgeViewModel,
    onEdit: () -> Unit,
    onLongClick: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().aspectRatio(1f).combinedClickable(onClick = onEdit, onLongClick = onLongClick),
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            ProductThumbnail(item.imageUrl, item.category, item.name, item.storageLocation, Modifier.fillMaxSize())
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                color = Color.Black.copy(alpha = 0.6f)
            ) {
                Text(
                    text = item.name,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier.padding(4.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun KanbanBoardView(items: List<FridgeItem>, viewModel: FridgeViewModel, onEdit: (FridgeItem) -> Unit, onLongClick: (FridgeItem) -> Unit) {
    val grouped = items.groupBy { it.storageLocation }
    val locations = listOf("Kühlschrank", "Gefrierfach", "Vorratskammer", "Haushalt")
    
    LazyRow(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(locations) { loc ->
            val columnItems = grouped[loc] ?: emptyList()
            ElevatedCard(
                modifier = Modifier.width(280.dp).fillMaxHeight(),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(loc, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(columnItems, key = { it.id }) { item ->
                            FridgeItemGridCard(item, viewModel, { onEdit(item) }, { onLongClick(item) })
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CarouselView(items: List<FridgeItem>, viewModel: FridgeViewModel, onEdit: (FridgeItem) -> Unit, onLongClick: (FridgeItem) -> Unit) {
    LazyRow(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        items(items, key = { it.id }) { item ->
            ElevatedCard(
                modifier = Modifier.width(200.dp).height(250.dp).combinedClickable(onClick = { onEdit(item) }, onLongClick = { onLongClick(item) })
            ) {
                Column(modifier = Modifier.padding(16.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    ProductThumbnail(item.imageUrl, item.category, item.name, item.storageLocation, Modifier.size(100.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${item.quantity} ${item.unit}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun CalendarView(items: List<FridgeItem>, viewModel: FridgeViewModel, onEdit: (FridgeItem) -> Unit, onLongClick: (FridgeItem) -> Unit) {
    val grouped = items.mapNotNull { item ->
        item.expiryDate?.let { date -> SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date(date)) to item }
    }.groupBy({ it.first }, { it.second }).toSortedMap(compareBy { SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).parse(it)?.time ?: 0L })


    LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        grouped.forEach { (dateStr, items) ->
            item {
                Text("Ablaufdatum: $dateStr", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            }
            items(items, key = { it.id }) { item ->
                ModernFridgeItemCard(item, viewModel, false, { onEdit(item) }, { onLongClick(item) })
            }
        }
    }
}

@Composable
fun TreeView(items: List<FridgeItem>, viewModel: FridgeViewModel, onEdit: (FridgeItem) -> Unit, onLongClick: (FridgeItem) -> Unit) {
    val grouped = items.groupBy { it.category }
    var expandedCategories by remember { mutableStateOf(setOf<String>()) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        grouped.forEach { (category, categoryItems) ->
            item {
                val isExpanded = expandedCategories.contains(category)
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { 
                        expandedCategories = if (isExpanded) expandedCategories - category else expandedCategories + category
                    }.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("$category (${categoryItems.size})", fontWeight = FontWeight.Bold)
                        Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    }
                }
            }
            if (expandedCategories.contains(category)) {
                items(categoryItems, key = { it.id }) { item ->
                    ModernFridgeItemCard(item, viewModel, false, { onEdit(item) }, { onLongClick(item) })
                }
            }
        }
    }
}

@Composable
fun BackgroundActivityBanner(
    state: com.example.myapplication.data.BackgroundTaskState,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = state.isRunning,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
    ) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(12.dp),
            color = if (state.isSuccess) androidx.compose.ui.graphics.Color(0xFF1B5E20) else MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (state.isSuccess) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Erfolg",
                                tint = androidx.compose.ui.graphics.Color.Green,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp
                            )
                        }
                        Column {
                            Text(
                                text = state.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (state.isSuccess) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (state.detail.isNotBlank()) {
                                Text(
                                    text = state.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (state.isSuccess) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                if (state.progress != null) {
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = if (state.isSuccess) androidx.compose.ui.graphics.Color.Green else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = if (state.isSuccess) androidx.compose.ui.graphics.Color.Green else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }
}
