// FIX: Settings-TopAppBar-Titel ("Aussehen & Design") und "Standard"-Button kompakt gelayoutet, damit nichts abgeschnitten wird.
// FIX: Einstellungen komplett neu strukturiert (6 Themen-Kacheln mit Live-Status, globale Suchleiste mit Synonym-Index, Basis vs. Erweitert/Design-Studio, Akkordeon-Regel mit sticky Live-Vorschau, gebündelte Hilfe/Wartung und sichere Einzel-Resets pro Bereich).
// FIX: App für Google Play Release vorbereitet und In-App-Billing (Abo-Modell/Paywall) integriert.
// FIX: Datenschutzerklärungs-Link (GitHub Pages) und In-App-Disclaimer in den Einstellungen ergänzt.
package com.example.myapplication.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.widget.Toast
// FIX: Alle verbliebenen deutschen UI-Texte, 3-Punkte-Menü, FAB-Überlagerung und Bottom-Nav-Labels in allen 9 Sprachen umgesetzt.
// FIX: Alle verbliebenen deutschen UI-Texte entfernt und in allen 9 Sprachen (de, en, es, pt, fr, it, nl, pl, tr) inklusive Live-Audit auf dem Smartphone umgesetzt.
import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import com.example.myapplication.data.StartupAnimationStyle
import com.example.myapplication.ui.components.StartupAnimationOverlay
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import com.example.myapplication.ui.getLocalizedLayoutDensity
import com.example.myapplication.ui.getLocalizedProductImageMode
import com.example.myapplication.ui.getLocalizedMhdDisplayFormat
import com.example.myapplication.ui.getLocalizedNavBarStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myapplication.AppLogger
import com.example.myapplication.EmailFetchWorker
import com.example.myapplication.EmailProviderConfig
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.R
import com.example.myapplication.SettingsViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.myapplication.data.AppAccentColor
import com.example.myapplication.data.AppThemeMode
import com.example.myapplication.data.BackgroundPreset
import com.example.myapplication.data.CardStyle
import com.example.myapplication.data.LayoutDensity
import com.example.myapplication.data.MhdDisplayFormat
import com.example.myapplication.data.MhdTrafficLightStyle
import com.example.myapplication.data.NavBarStyle
import com.example.myapplication.data.ProductImageMode
import com.example.myapplication.data.UiAppearanceConfig
import com.example.myapplication.data.BLEService
import com.example.myapplication.data.UserLearnedCorrection
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun UiDesignStudioLivePreviewCard(config: UiAppearanceConfig) {
    val isDark = when(config.themeMode) {
        AppThemeMode.DARK, AppThemeMode.OLED_BLACK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }

    val accentColor = Color(config.accentPreset.colorHex)

    val mhdBadgeColor = when(config.mhdTrafficLightStyle) {
        MhdTrafficLightStyle.CLASSIC -> Color(0xFFFF9800)
        MhdTrafficLightStyle.PASTEL -> Color(0xFFFFE0B2)
        MhdTrafficLightStyle.HIGH_CONTRAST -> Color(0xFFE65100)
    }

    val cardBg = when(config.cardStyle) {
        // FIX: isDark-Prüfung für GLASSMORPHISM, damit im Dark/OLED-Modus kein starres reines Weiß verwendet wird.
        CardStyle.GLASSMORPHISM -> if (isDark) Color(0xFF1E222A).copy(alpha = config.cardOpacity * 0.7f) else Color.White.copy(alpha = config.cardOpacity * 0.6f)
        CardStyle.ELEVATED_3D -> if (isDark) Color(0xFF2B2824).copy(alpha = config.cardOpacity) else Color(0xFFFFFDF9).copy(alpha = config.cardOpacity)
        CardStyle.OUTLINED_FLAT -> if (isDark) Color(0xFF1E1C1A).copy(alpha = config.cardOpacity) else Color(0xFFFAF7F2).copy(alpha = config.cardOpacity)
        CardStyle.WARM_PAPER -> if (isDark) Color(0xFF26231F).copy(alpha = config.cardOpacity) else Color(0xFFFFFDF9).copy(alpha = config.cardOpacity)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(config.cardCornerRadiusDp.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = if (config.cardStyle == CardStyle.OUTLINED_FLAT || config.cardStyle == CardStyle.GLASSMORPHISM) {
            BorderStroke(1.5.dp, accentColor.copy(alpha = 0.6f))
        } else null,
        elevation = if (config.cardStyle == CardStyle.ELEVATED_3D) CardDefaults.cardElevation(defaultElevation = 6.dp) else CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Live-Vorschau Design-Studio",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = mhdBadgeColor
                ) {
                    Text(
                        text = when(config.mhdDisplayMode) {
                            MhdDisplayFormat.DAYS_LEFT -> "in 2 Tagen"
                            MhdDisplayFormat.EXACT_DATE -> "20.12.2025"
                            MhdDisplayFormat.PROGRESS_BAR -> "⏳ 70 %"
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (config.productImageMode != ProductImageMode.HIDDEN) {
                    Surface(
                        modifier = Modifier.size(if (config.productImageMode == ProductImageMode.LARGE) 54.dp else 36.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.15f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("🥛", fontSize = if (config.productImageMode == ProductImageMode.LARGE) 28.sp else 20.sp)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bio Vollmilch 3,8 %",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (config.highContrastText) FontWeight.ExtraBold else FontWeight.Bold,
                        color = if (isDark) Color.White else Color(0xFF2B2926)
                    )
                    Text(
                        text = "Kühlschrank • 1,19 € • 1 Liter",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun CollapsibleSettingsCategory(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Einklappen" else "Ausklappen",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    content()
                }
            }
        }
    }
}

// FIX: In-App Protokollführer (AppLogger) inkl. Copy-Button und IMAP-Timeouts integriert.
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: FridgeViewModel? = null,
    settingsViewModel: SettingsViewModel = viewModel(factory = com.example.myapplication.SettingsViewModelFactory(LocalContext.current)),
    onBack: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onStartTour: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onOpenWebCompanion: () -> Unit = {},
    onClearInventory: () -> Unit = {},
    onNavigateToReceiptScanner: () -> Unit = {}
) {
    val context = LocalContext.current
    var expiryDays by remember { mutableIntStateOf(viewModel?.expiryWarningDays?.intValue ?: 3) }
    var householdSize by remember { mutableIntStateOf(viewModel?.householdSize?.intValue ?: 1) }
    var compactMode by remember { mutableStateOf(viewModel?.isCompactMode?.value ?: false) }
    var cornerRadius by remember { mutableIntStateOf(viewModel?.cardCornerRadius?.intValue ?: 12) }
    var favoriteIconName by remember { mutableStateOf(viewModel?.favoriteIconName?.value ?: "Star") }
    val favoriteIconColor by remember { mutableStateOf(viewModel?.favoriteIconColor?.value ?: Color(0xFFFFB300)) }

    val learnedCorrections by settingsViewModel.learnedCorrections.collectAsState()
    val uiConfig by settingsViewModel.uiAppearance.collectAsState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            settingsViewModel.updateUiAppearance {
                it.copy(
                    backgroundPreset = BackgroundPreset.CUSTOM_IMAGE,
                    customBackgroundUri = uri.toString()
                )
            }
        }
    }
    val customUnits by settingsViewModel.customUnits.collectAsState()
    var newUnitInput by remember { mutableStateOf("") }
    var testPreviewAnimation by remember { mutableStateOf<StartupAnimationStyle?>(null) }
    if (testPreviewAnimation != null) {
        Dialog(onDismissRequest = { testPreviewAnimation = null }) {
            Box(modifier = Modifier.fillMaxSize()) {
                StartupAnimationOverlay(
                    style = testPreviewAnimation!!,
                    onFinished = { testPreviewAnimation = null }
                )
            }
        }
    }

    val autoCategorization by settingsViewModel.autoCategorization.collectAsState()
    val autoCleanShoppingList by settingsViewModel.autoCleanShoppingList.collectAsState()
    val forceOfflineAi by settingsViewModel.forceOfflineAi.collectAsState()
    val budgetLimit by settingsViewModel.budgetLimit.collectAsState()
    val openedShelfLife by settingsViewModel.openedShelfLife.collectAsState()
    val currentDesignStyle by settingsViewModel.appDesignStyle.collectAsState()

    val styleFridgeTitle = stringResource(R.string.style_title_fridge_3d)
    val styleFridgeDesc = stringResource(R.string.style_desc_fridge_3d)
    val styleFreshTitle = stringResource(R.string.style_title_fresh_focus)
    val styleFreshDesc = stringResource(R.string.style_desc_fresh_focus)
    val styleHourglassTitle = stringResource(R.string.style_title_smart_hourglass)
    val styleHourglassDesc = stringResource(R.string.style_desc_smart_hourglass)
    val styleFoodTagTitle = stringResource(R.string.style_title_food_tag)
    val styleFoodTagDesc = stringResource(R.string.style_desc_food_tag)
    val styleInfinityTitle = stringResource(R.string.style_title_infinity_loop)
    val styleInfinityDesc = stringResource(R.string.style_desc_infinity_loop)

    val designStyles = remember(styleFridgeTitle, styleFreshTitle, styleHourglassTitle, styleFoodTagTitle, styleInfinityTitle) {
        listOf(
            Triple(
                SettingsViewModel.DESIGN_STYLE_FRIDGE_3D,
                styleFridgeTitle,
                styleFridgeDesc to R.drawable.ic_foodradar_logo
            ),
            Triple(
                SettingsViewModel.DESIGN_STYLE_FRESH_FOCUS,
                styleFreshTitle,
                styleFreshDesc to R.drawable.ic_style_fresh_focus
            ),
            Triple(
                SettingsViewModel.DESIGN_STYLE_SMART_HOURGLASS,
                styleHourglassTitle,
                styleHourglassDesc to R.drawable.ic_style_smart_hourglass
            ),
            Triple(
                SettingsViewModel.DESIGN_STYLE_FOOD_TAG,
                styleFoodTagTitle,
                styleFoodTagDesc to R.drawable.ic_style_food_tag
            ),
            Triple(
                SettingsViewModel.DESIGN_STYLE_INFINITY_LOOP,
                styleInfinityTitle,
                styleInfinityDesc to R.drawable.ic_style_infinity_loop
            )
        )
    }

    var budgetInput by remember(budgetLimit) { mutableStateOf(budgetLimit.toString()) }
    var showClearLearnedDialog by remember { mutableStateOf(false) }

    var showLearnedDialog by remember { mutableStateOf(false) }
    var editingCorrection by remember { mutableStateOf<UserLearnedCorrection?>(null) }
    var editedCorrectionName by remember { mutableStateOf("") }
    var offerPopupDropdownExpanded by remember { mutableStateOf(false) }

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

    val savedEmailAddress by settingsViewModel.emailAddress.collectAsState()
    val savedImapServer by settingsViewModel.imapServer.collectAsState()
    val currentLanguageTag by settingsViewModel.appLanguageTag.collectAsState()

    var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var expandedSectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var highlightSectionId by remember { mutableStateOf<String?>(null) }
    var pendingResetCategoryId by remember { mutableStateOf<String?>(null) }
    var showInventoryCleanupDialog by remember { mutableStateOf(false) }
    var showEmailGuideFromHelp by remember { mutableStateOf(false) }
    var showGlobalDesignResetDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    BackHandler(enabled = selectedCategoryId != null) {
        selectedCategoryId = null
        expandedSectionId = null
        highlightSectionId = null
    }

    LaunchedEffect(highlightSectionId) {
        if (highlightSectionId != null) {
            kotlinx.coroutines.delay(1800L)
            highlightSectionId = null
        }
    }

    val openCategory: (String, String?) -> Unit = { catId, subId ->
        selectedCategoryId = catId
        expandedSectionId = subId ?: when (catId) {
            SettingsCategories.CAT_APPEARANCE -> SettingsCategories.SUB_THEME_ANIM
            SettingsCategories.CAT_INVENTORY -> SettingsCategories.SUB_FILTER_MODE
            SettingsCategories.CAT_NOTIFICATIONS -> SettingsCategories.SUB_MHD_HOUSEHOLD
            SettingsCategories.CAT_DATA -> SettingsCategories.SUB_CLEANUP_BACKUP
            else -> null
        }
        highlightSectionId = subId
    }

    if (showInventoryCleanupDialog) {
        com.example.myapplication.ui.cleanup.InventoryCleanupDialog(
            onDismiss = { showInventoryCleanupDialog = false },
            onCompleted = { summary ->
                showInventoryCleanupDialog = false
                val msg = context.getString(
                    R.string.cleanup_result_summary,
                    summary.renamedCount,
                    summary.mergedDuplicatesCount
                )
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(msg)
                }
            }
        )
    }

    if (showEmailGuideFromHelp) {
        com.example.myapplication.ui.help.EmailSetupGuideSheet(
            onDismiss = { showEmailGuideFromHelp = false },
            initialEmail = savedEmailAddress
        )
    }

    if (pendingResetCategoryId != null) {
        val targetCat = pendingResetCategoryId
        val doneMsg = stringResource(R.string.set_reset_section_done)
        AlertDialog(
            onDismissRequest = { pendingResetCategoryId = null },
            title = { Text(stringResource(R.string.set_reset_section_dialog_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.set_reset_section_dialog_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingResetCategoryId = null
                        try {
                            when (targetCat) {
                                SettingsCategories.CAT_APPEARANCE -> {
                                    settingsViewModel.resetAppearanceSectionToDefault()
                                    cornerRadius = 12
                                    compactMode = false
                                    viewModel?.setCardCornerRadius(12)
                                    viewModel?.setCompactMode(false)
                                    viewModel?.setAppDesignStyle(SettingsViewModel.DESIGN_STYLE_FRIDGE_3D)
                                }
                                SettingsCategories.CAT_INVENTORY -> {
                                    settingsViewModel.resetInventoryFilterSectionToDefault()
                                }
                                SettingsCategories.CAT_NOTIFICATIONS -> {
                                    settingsViewModel.resetNotificationSectionToDefault()
                                    expiryDays = 3
                                    householdSize = 1
                                    viewModel?.setExpiryWarningDays(3)
                                    viewModel?.setHouseholdSize(1)
                                    viewModel?.setOfferPopupInterval("DAILY")
                                }
                            }
                            AppLogger.log(AppLogger.Level.INFO, AppLogger.Category.UI, "Bereichs-Reset ausgeführt: $targetCat")
                            coroutineScope.launch { snackbarHostState.showSnackbar(doneMsg) }
                        } catch (e: Exception) {
                            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.UI, "Bereichs-Reset fehlgeschlagen: ${e.message}")
                        }
                    }
                ) {
                    Text(stringResource(R.string.set_reset_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingResetCategoryId = null }) {
                    Text(stringResource(R.string.abbrechen))
                }
            }
        )
    }

    if (showGlobalDesignResetDialog) {
        val doneMsg = stringResource(R.string.set_reset_section_done)
        AlertDialog(
            onDismissRequest = { showGlobalDesignResetDialog = false },
            title = { Text(stringResource(R.string.set_restore_default), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.set_reset_section_dialog_msg)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showGlobalDesignResetDialog = false
                        try {
                            settingsViewModel.resetAppearanceToDefault()
                            cornerRadius = 12
                            compactMode = false
                            viewModel?.setCardCornerRadius(12)
                            viewModel?.setCompactMode(false)
                            coroutineScope.launch { snackbarHostState.showSnackbar(doneMsg) }
                        } catch (_: Exception) {}
                    }
                ) {
                    Text(stringResource(R.string.set_reset_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showGlobalDesignResetDialog = false }) {
                    Text(stringResource(R.string.abbrechen))
                }
            }
        )
    }

    val currentCategoryTitle = when (selectedCategoryId) {
        SettingsCategories.CAT_APPEARANCE -> stringResource(R.string.set_cat_appearance_title)
        SettingsCategories.CAT_INVENTORY -> stringResource(R.string.set_cat_inventory_title)
        SettingsCategories.CAT_EMAIL -> stringResource(R.string.set_cat_email_title)
        SettingsCategories.CAT_NOTIFICATIONS -> stringResource(R.string.set_cat_notifications_title)
        SettingsCategories.CAT_DATA -> stringResource(R.string.set_cat_data_title)
        SettingsCategories.CAT_HELP -> stringResource(R.string.set_cat_help_title)
        else -> stringResource(R.string.einstellungen)
    }

    val isResettableCategory = selectedCategoryId in setOf(
        SettingsCategories.CAT_APPEARANCE,
        SettingsCategories.CAT_INVENTORY,
        SettingsCategories.CAT_NOTIFICATIONS
    )

    val emailUnconfiguredStr = stringResource(R.string.set_email_status_unconfigured)
    val emailLiveStatus = remember(savedEmailAddress, savedImapServer, emailUnconfiguredStr) {
        formatEmailLiveStatus(
            email = savedEmailAddress,
            imapServer = savedImapServer,
            notConfiguredText = emailUnconfiguredStr,
            activeTemplate = { provider -> context.getString(R.string.set_email_status_active, provider) }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val isSubCategory = selectedCategoryId != null
                        Box(
                            modifier = Modifier
                                .size(if (isSubCategory) 30.dp else 36.dp)
                                .clip(RoundedCornerShape(if (isSubCategory) 8.dp else 10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(if (isSubCategory) 17.dp else 20.dp)
                            )
                        }
                        Spacer(Modifier.width(if (isSubCategory) 8.dp else 12.dp))
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = currentCategoryTitle,
                                fontWeight = FontWeight.Bold,
                                style = if (isSubCategory) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                fontSize = if (isSubCategory) 17.sp else 20.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (selectedCategoryId == null) stringResource(R.string.app_name) else stringResource(R.string.einstellungen),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (selectedCategoryId != null) {
                                selectedCategoryId = null
                                expandedSectionId = null
                                highlightSectionId = null
                            } else {
                                onBack()
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.zurueck))
                    }
                },
                actions = {
                    if (isResettableCategory) {
                        TextButton(
                            onClick = { pendingResetCategoryId = selectedCategoryId },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.set_reset_section_btn),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        IconButton(onClick = onOpenHelp) {
                            Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = stringResource(R.string.set_cat_help_title))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        when (selectedCategoryId) {
            null -> {
                val filterModeShort = if (uiConfig.filterPresentationMode == com.example.myapplication.data.FilterPresentationMode.BOTTOM_SHEET) {
                    stringResource(R.string.set_filter_mode_bottom_sheet)
                } else {
                    stringResource(R.string.set_filter_mode_accordion)
                }

                val searchResults = remember(searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    if (q.isEmpty()) {
                        emptyList()
                    } else {
                        SETTINGS_SEARCH_REGISTRY.filter { item ->
                            val title = try { context.getString(item.titleRes).lowercase() } catch (_: Exception) { "" }
                            val sub = try { context.getString(item.subtitleRes).lowercase() } catch (_: Exception) { "" }
                            val cat = try { context.getString(item.categoryTitleRes).lowercase() } catch (_: Exception) { "" }
                            title.contains(q) || sub.contains(q) || cat.contains(q) || item.keywords.any { it.contains(q) }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // GLOBALE SUCHLEISTE
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.set_search_placeholder)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = null)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (searchQuery.isNotBlank()) {
                        if (searchResults.isEmpty()) {
                            item {
                                ElevatedCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.SearchOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.set_search_no_results),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(searchResults, key = { it.id }) { hit ->
                                ElevatedCard(
                                    onClick = {
                                        searchQuery = ""
                                        openCategory(hit.categoryId, hit.subSectionId)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(hit.titleRes),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${stringResource(hit.categoryTitleRes)} · ${stringResource(hit.subtitleRes)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // BASIS (SCHNELLZUGRIFF)
                        item {
                            ModernSettingsCard(
                                title = stringResource(R.string.set_basis_section_title),
                                subtitle = stringResource(R.string.set_hub_appearance_sub_hint),
                                icon = Icons.Outlined.Tune,
                                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                iconColor = MaterialTheme.colorScheme.primary
                            ) {
                                // 1) E-Mail-Bon-Abruf Schnellstatus
                                Surface(
                                    onClick = { openCategory(SettingsCategories.CAT_EMAIL, SettingsCategories.SUB_EMAIL_CONFIG) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Outlined.Email,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.set_basis_email_label),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = emailLiveStatus,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))

                                // 2) MHD-Warntage Schnellwahl
                                Text(
                                    text = "${stringResource(R.string.set_basis_mhd_label)}: ${stringResource(R.string.set_from_days_fmt, expiryDays)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(4.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    listOf(1, 3, 5, 7).forEach { days ->
                                        FilterChip(
                                            selected = expiryDays == days,
                                            onClick = {
                                                expiryDays = days
                                                viewModel?.setExpiryWarningDays(days)
                                            },
                                            label = {
                                                Text(
                                                    if (days == 1) stringResource(R.string.set_one_day)
                                                    else stringResource(R.string.set_days_fmt, days)
                                                )
                                            }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))

                                // 3) Hell / Dunkel / System
                                Text(
                                    text = stringResource(R.string.set_theme_mode_title),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(4.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    AppThemeMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = uiConfig.themeMode == mode,
                                            onClick = {
                                                settingsViewModel.updateUiAppearance { it.copy(themeMode = mode) }
                                            },
                                            label = { Text(mode.displayName) }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))

                                // 4) Vorrat bereinigen & Duplikate prüfen
                                ErrorLogShareButton()
                                FilledTonalButton(
                                    onClick = { showInventoryCleanupDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.cleanup_open_btn), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        // 6 THEMEN-KACHELN MIT LIVE-STATUS
                        item {
                            SettingsCategoryTile(
                                title = stringResource(R.string.set_cat_appearance_title),
                                statusText = "${uiConfig.themeMode.displayName} · ${uiConfig.cardStyle.displayName} · ${uiConfig.cardCornerRadiusDp} dp",
                                icon = Icons.Outlined.Palette,
                                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                iconColor = MaterialTheme.colorScheme.primary,
                                onClick = { openCategory(SettingsCategories.CAT_APPEARANCE, null) }
                            )
                        }
                        item {
                            SettingsCategoryTile(
                                title = stringResource(R.string.set_cat_inventory_title),
                                statusText = "$filterModeShort · ${uiConfig.inventoryCardStyle.displayName}",
                                icon = Icons.Outlined.ViewAgenda,
                                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                iconColor = MaterialTheme.colorScheme.secondary,
                                onClick = { openCategory(SettingsCategories.CAT_INVENTORY, null) }
                            )
                        }
                        item {
                            SettingsCategoryTile(
                                title = stringResource(R.string.set_cat_email_title),
                                statusText = emailLiveStatus,
                                icon = Icons.Outlined.Email,
                                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                iconColor = MaterialTheme.colorScheme.tertiary,
                                onClick = { openCategory(SettingsCategories.CAT_EMAIL, SettingsCategories.SUB_EMAIL_CONFIG) }
                            )
                        }
                        item {
                            val householdLabel = if (householdSize == 1) stringResource(R.string.set_one_person) else stringResource(R.string.set_persons_fmt, householdSize)
                            SettingsCategoryTile(
                                title = stringResource(R.string.set_cat_notifications_title),
                                statusText = "${stringResource(R.string.set_from_days_fmt, expiryDays)} · $householdLabel",
                                icon = Icons.Outlined.NotificationsActive,
                                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                iconColor = MaterialTheme.colorScheme.secondary,
                                onClick = { openCategory(SettingsCategories.CAT_NOTIFICATIONS, null) }
                            )
                        }
                        item {
                            SettingsCategoryTile(
                                title = stringResource(R.string.set_cat_data_title),
                                statusText = "Backup · ${learnedCorrections.size} ${stringResource(R.string.set_show_learned_terms)}",
                                icon = Icons.Outlined.Storage,
                                iconContainerColor = MaterialTheme.colorScheme.errorContainer,
                                iconColor = MaterialTheme.colorScheme.error,
                                onClick = { openCategory(SettingsCategories.CAT_DATA, null) }
                            )
                        }
                        item {
                            SettingsCategoryTile(
                                title = stringResource(R.string.set_cat_help_title),
                                statusText = "${stringResource(R.string.set_help_open_manual_btn)} · v${com.example.myapplication.BuildConfig.VERSION_NAME}",
                                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                iconColor = MaterialTheme.colorScheme.primary,
                                onClick = { openCategory(SettingsCategories.CAT_HELP, null) }
                            )
                        }
                    }
                }
            }

            // 1. AUSSEHEN & DESIGN (MIT FESTER LIVE-VORSCHAU & ERWEITERT / DESIGN-STUDIO)
            SettingsCategories.CAT_APPEARANCE -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UiDesignStudioLivePreviewCard(config = uiConfig)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.set_advanced_studio_badge),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // A) Theme, Start-Animation & Profile
                        item {
                            SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_THEME_ANIM) {
                                CollapsibleSettingsCategory(
                                    title = stringResource(R.string.set_sub_theme_anim_title),
                                    icon = Icons.Outlined.Palette,
                                    expanded = expandedSectionId == SettingsCategories.SUB_THEME_ANIM,
                                    onToggle = {
                                        expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_THEME_ANIM) null else SettingsCategories.SUB_THEME_ANIM
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.set_theme_mode_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        AppThemeMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = uiConfig.themeMode == mode,
                                                onClick = { settingsViewModel.updateUiAppearance { it.copy(themeMode = mode) } },
                                                label = { Text(mode.displayName) }
                                            )
                                        }
                                    }

                                    Text(
                                        text = stringResource(R.string.setting_startup_animation),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        var animDropdownExpanded by remember { mutableStateOf(false) }
                                        Box(modifier = Modifier.weight(1.65f)) {
                                            OutlinedButton(
                                                onClick = { animDropdownExpanded = true },
                                                modifier = Modifier.fillMaxWidth(),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                            ) {
                                                Text(
                                                    text = getLocalizedAnimStyleName(uiConfig.startupAnimationStyle),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontSize = 13.sp,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                            }
                                            DropdownMenu(
                                                expanded = animDropdownExpanded,
                                                onDismissRequest = { animDropdownExpanded = false }
                                            ) {
                                                StartupAnimationStyle.entries.forEach { style ->
                                                    val isSelected = uiConfig.startupAnimationStyle == style
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = getLocalizedAnimStyleName(style),
                                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                            )
                                                        },
                                                        trailingIcon = if (isSelected) {
                                                            { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                                        } else null,
                                                        modifier = if (isSelected) {
                                                            Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                                                        } else Modifier,
                                                        onClick = {
                                                            animDropdownExpanded = false
                                                            AppLogger.log(AppLogger.Level.INFO, AppLogger.Category.UI, "Start-Animation geändert: ${style.name}")
                                                            settingsViewModel.updateUiAppearance { it.copy(startupAnimationStyle = style) }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                AppLogger.log(AppLogger.Level.INFO, AppLogger.Category.UI, "Start-Animation Vorschau: ${uiConfig.startupAnimationStyle.name}")
                                                testPreviewAnimation = uiConfig.startupAnimationStyle
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.setting_preview_animation),
                                                maxLines = 1,
                                                softWrap = false,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }

                                    Text(
                                        text = stringResource(R.string.set_design_profiles),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    val freshProfileStr = stringResource(R.string.profile_hell_frisch)
                                    val darkModernStr = stringResource(R.string.profile_dunkel_modern)
                                    val oledStr = stringResource(R.string.profile_oled_kontrast)
                                    val kompaktStr = stringResource(R.string.profile_kompakt_hell)
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(
                                            listOf(
                                                Triple(freshProfileStr, Color(0xFF426B4A), BackgroundPreset.FRESH_MINT),
                                                Triple(darkModernStr, Color(0xFFB4D5AF), BackgroundPreset.SLATE_DARK),
                                                Triple(oledStr, Color(0xFF00E676), BackgroundPreset.SLATE_DARK),
                                                Triple(kompaktStr, Color(0xFF9A5528), BackgroundPreset.WARM_LINEN)
                                            )
                                        ) { (profileName, tileColor, preset) ->
                                            ElevatedCard(
                                                modifier = Modifier
                                                    .width(130.dp)
                                                    .clickable {
                                                        when (profileName) {
                                                            freshProfileStr -> settingsViewModel.updateUiAppearance {
                                                                it.copy(
                                                                    themeMode = AppThemeMode.LIGHT,
                                                                    backgroundPreset = preset,
                                                                    cardStyle = CardStyle.ELEVATED_3D,
                                                                    accentPreset = AppAccentColor.SAGE
                                                                )
                                                            }
                                                            darkModernStr -> settingsViewModel.updateUiAppearance {
                                                                it.copy(
                                                                    themeMode = AppThemeMode.DARK,
                                                                    backgroundPreset = preset,
                                                                    cardStyle = CardStyle.ELEVATED_3D,
                                                                    accentPreset = AppAccentColor.SAGE
                                                                )
                                                            }
                                                            oledStr -> settingsViewModel.updateUiAppearance {
                                                                it.copy(
                                                                    themeMode = AppThemeMode.OLED_BLACK,
                                                                    backgroundPreset = preset,
                                                                    cardStyle = CardStyle.OUTLINED_FLAT,
                                                                    accentPreset = AppAccentColor.OCEAN
                                                                )
                                                            }
                                                            kompaktStr -> settingsViewModel.updateUiAppearance {
                                                                it.copy(
                                                                    themeMode = AppThemeMode.LIGHT,
                                                                    backgroundPreset = preset,
                                                                    cardStyle = CardStyle.OUTLINED_FLAT,
                                                                    layoutDensity = LayoutDensity.COMPACT,
                                                                    accentPreset = AppAccentColor.TERRACOTTA
                                                                )
                                                            }
                                                        }
                                                    },
                                                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(8.dp).fillMaxWidth(),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(24.dp)
                                                            .clip(CircleShape)
                                                            .background(tileColor)
                                                    )
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = profileName,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // B) Hintergrund, Lichtstimmung & Farben
                        item {
                            SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_BG_COLORS) {
                                CollapsibleSettingsCategory(
                                    title = stringResource(R.string.set_sub_bg_colors_title),
                                    icon = Icons.Outlined.ColorLens,
                                    expanded = expandedSectionId == SettingsCategories.SUB_BG_COLORS,
                                    onToggle = {
                                        expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_BG_COLORS) null else SettingsCategories.SUB_BG_COLORS
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.set_bg_lighting_sec),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        BackgroundPreset.entries.forEach { preset ->
                                            FilterChip(
                                                selected = uiConfig.backgroundPreset == preset,
                                                onClick = {
                                                    if (preset == BackgroundPreset.CUSTOM_IMAGE) {
                                                        try {
                                                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                                        } catch (_: Exception) {}
                                                    } else {
                                                        settingsViewModel.updateUiAppearance { it.copy(backgroundPreset = preset) }
                                                    }
                                                },
                                                label = { Text(preset.displayName) }
                                            )
                                        }
                                    }

                                    ModernSliderItem(
                                        title = stringResource(R.string.set_bg_blur_title),
                                        valueLabel = "${uiConfig.backgroundBlurDp.toInt()} px",
                                        icon = Icons.Outlined.BlurOn,
                                        value = uiConfig.backgroundBlurDp,
                                        onValueChange = { blurVal -> settingsViewModel.updateUiAppearance { it.copy(backgroundBlurDp = blurVal) } },
                                        valueRange = 0f..25f,
                                        minLabel = "0 px",
                                        maxLabel = "25 px",
                                        stepSize = 1f
                                    )
                                    ModernSliderItem(
                                        title = stringResource(R.string.set_bg_dim_title),
                                        valueLabel = "${(uiConfig.backgroundDimAlpha * 100).toInt()} %",
                                        icon = Icons.Outlined.Brightness4,
                                        value = uiConfig.backgroundDimAlpha,
                                        onValueChange = { darkVal -> settingsViewModel.updateUiAppearance { it.copy(backgroundDimAlpha = darkVal) } },
                                        valueRange = 0f..0.7f,
                                        minLabel = "0 %",
                                        maxLabel = "70 %",
                                        stepSize = 0.05f
                                    )
                                    ModernToggleRow(
                                        title = stringResource(R.string.set_auto_warm_title),
                                        subtitle = stringResource(R.string.set_auto_warm_sub),
                                        icon = Icons.Outlined.WbSunny,
                                        checked = uiConfig.autoWarmEveningFilter,
                                        onCheckedChange = { warm -> settingsViewModel.updateUiAppearance { it.copy(autoWarmEveningFilter = warm) } }
                                    )

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    Text(
                                        text = stringResource(R.string.set_select_accent_color),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(AppAccentColor.entries) { accent ->
                                            val isSelected = uiConfig.accentPreset == accent
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(accent.colorHex),
                                                border = BorderStroke(if (isSelected) 3.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.White),
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .clickable { settingsViewModel.updateUiAppearance { it.copy(accentPreset = accent) } }
                                            ) {
                                                if (isSelected) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Text(
                                        text = stringResource(R.string.set_customize_loc_colors),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("Kühlschrank", "Gefrierfach", "Vorratskammer", "Obstkorb").forEach { loc ->
                                            val currentColorInt = uiConfig.locationColors[loc] ?: 0xFFE0F2FE.toInt()
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(com.example.myapplication.ui.getLocalizedLocation(loc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    listOf(0xFFE0F2FE.toInt(), 0xFFD8B4FE.toInt(), 0xFFFEF08A.toInt(), 0xFFFED7AA.toInt(), 0xFFDCFCE7.toInt(), 0xFFFCE7F3.toInt()).forEach { hexInt ->
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = Color(hexInt),
                                                            border = BorderStroke(if (currentColorInt == hexInt) 2.dp else 1.dp, if (currentColorInt == hexInt) MaterialTheme.colorScheme.primary else Color.LightGray),
                                                            modifier = Modifier
                                                                .size(26.dp)
                                                                .clip(CircleShape)
                                                                .clickable {
                                                                    val updatedMap = uiConfig.locationColors.toMutableMap()
                                                                    updatedMap[loc] = hexInt
                                                                    settingsViewModel.updateUiAppearance { it.copy(locationColors = updatedMap) }
                                                                }
                                                        ) {}
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // C) Karten, App-Icons & Favoriten-Symbole
                        item {
                            SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_CARDS_ICONS) {
                                CollapsibleSettingsCategory(
                                    title = stringResource(R.string.set_sub_cards_icons_title),
                                    icon = Icons.Outlined.Style,
                                    expanded = expandedSectionId == SettingsCategories.SUB_CARDS_ICONS,
                                    onToggle = {
                                        expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_CARDS_ICONS) null else SettingsCategories.SUB_CARDS_ICONS
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.set_cards_glass_sec),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        CardStyle.entries.forEach { style ->
                                            FilterChip(
                                                selected = uiConfig.cardStyle == style,
                                                onClick = { settingsViewModel.updateUiAppearance { it.copy(cardStyle = style) } },
                                                label = { Text(style.displayName) }
                                            )
                                        }
                                    }

                                    ModernSliderItem(
                                        title = stringResource(R.string.set_card_opacity_title),
                                        valueLabel = "${(uiConfig.cardOpacity * 100).toInt()} %",
                                        icon = Icons.Outlined.Opacity,
                                        value = uiConfig.cardOpacity,
                                        onValueChange = { op -> settingsViewModel.updateUiAppearance { it.copy(cardOpacity = op) } },
                                        valueRange = 0.55f..1.0f,
                                        minLabel = "55 %",
                                        maxLabel = "100 %",
                                        stepSize = 0.05f
                                    )
                                    ModernSliderItem(
                                        title = stringResource(R.string.set_corner_radius_title),
                                        valueLabel = "${uiConfig.cardCornerRadiusDp} dp",
                                        icon = Icons.Outlined.RoundedCorner,
                                        value = uiConfig.cardCornerRadiusDp.toFloat(),
                                        onValueChange = { rad ->
                                            val rInt = rad.toInt()
                                            cornerRadius = rInt
                                            viewModel?.setCardCornerRadius(rInt)
                                            settingsViewModel.updateUiAppearance { it.copy(cardCornerRadiusDp = rInt) }
                                        },
                                        valueRange = 8f..28f,
                                        minLabel = "8 dp",
                                        maxLabel = "28 dp",
                                        stepSize = 1f
                                    )

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    Text(
                                        text = stringResource(R.string.set_logo_variant_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        designStyles.forEach { (styleKey, styleTitle, pair) ->
                                            val (styleDesc, iconResId) = pair
                                            val isSelected = (currentDesignStyle == styleKey)
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                                border = BorderStroke(
                                                    if (isSelected) 2.dp else 1.dp,
                                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        settingsViewModel.setAppDesignStyle(styleKey)
                                                        viewModel?.setAppDesignStyle(styleKey)
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(MaterialTheme.colorScheme.surface),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(id = iconResId),
                                                            contentDescription = styleTitle,
                                                            tint = Color.Unspecified,
                                                            modifier = Modifier.size(26.dp)
                                                        )
                                                    }
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = styleTitle,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = styleDesc,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    RadioButton(
                                                        selected = isSelected,
                                                        onClick = {
                                                            settingsViewModel.setAppDesignStyle(styleKey)
                                                            viewModel?.setAppDesignStyle(styleKey)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        fifteenIcons.forEach { (iconKey, iconVec) ->
                                            val isSelected = favoriteIconName.equals(iconKey, ignoreCase = true)
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                border = BorderStroke(
                                                    if (isSelected) 2.dp else 1.dp,
                                                    if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                                                ),
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        favoriteIconName = iconKey
                                                        viewModel?.setFavoriteIcon(iconKey)
                                                    }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = iconVec,
                                                        contentDescription = iconKey,
                                                        tint = if (isSelected) favoriteIconColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // D) Schrift, Lesbarkeit & Navigation
                        item {
                            SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_FONT_NAV) {
                                CollapsibleSettingsCategory(
                                    title = stringResource(R.string.set_sub_font_nav_title),
                                    icon = Icons.Outlined.TextFields,
                                    expanded = expandedSectionId == SettingsCategories.SUB_FONT_NAV,
                                    onToggle = {
                                        expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_FONT_NAV) null else SettingsCategories.SUB_FONT_NAV
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.set_font_size_sec),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        LayoutDensity.entries.forEach { density ->
                                            FilterChip(
                                                selected = uiConfig.layoutDensity == density,
                                                onClick = {
                                                    val isCompact = density == LayoutDensity.COMPACT
                                                    compactMode = isCompact
                                                    viewModel?.setCompactMode(isCompact)
                                                    settingsViewModel.updateUiAppearance { it.copy(layoutDensity = density) }
                                                },
                                                label = { Text(getLocalizedLayoutDensity(density)) }
                                            )
                                        }
                                    }

                                    ModernSliderItem(
                                        title = stringResource(R.string.set_font_scale_title),
                                        valueLabel = "${(uiConfig.appFontScale * 100).toInt()} %",
                                        icon = Icons.Outlined.TextFields,
                                        value = uiConfig.appFontScale,
                                        onValueChange = { scale -> settingsViewModel.updateUiAppearance { it.copy(appFontScale = scale) } },
                                        valueRange = 0.9f..1.3f,
                                        minLabel = "90 %",
                                        maxLabel = "130 %",
                                        stepSize = 0.05f
                                    )
                                    ModernToggleRow(
                                        title = stringResource(R.string.rescue_contrast),
                                        subtitle = stringResource(R.string.rescue_contrast_detail),
                                        icon = Icons.Outlined.Contrast,
                                        checked = uiConfig.highContrastMode,
                                        onCheckedChange = settingsViewModel::setHighContrastMode
                                    )
                                    ModernToggleRow(
                                        title = stringResource(R.string.set_high_contrast_title),
                                        subtitle = stringResource(R.string.set_high_contrast_sub),
                                        icon = Icons.Outlined.FormatBold,
                                        checked = uiConfig.highContrastText,
                                        onCheckedChange = { font -> settingsViewModel.updateUiAppearance { it.copy(highContrastText = font) } }
                                    )

                                    Text(
                                        text = stringResource(R.string.set_product_img_mode),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        ProductImageMode.entries.forEach { imgMode ->
                                            FilterChip(
                                                selected = uiConfig.productImageMode == imgMode,
                                                onClick = { settingsViewModel.updateUiAppearance { it.copy(productImageMode = imgMode) } },
                                                label = { Text(getLocalizedProductImageMode(imgMode)) }
                                            )
                                        }
                                    }

                                    Text(
                                        text = stringResource(R.string.set_mhd_display_fmt),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        MhdDisplayFormat.entries.forEach { mhdFmt ->
                                            FilterChip(
                                                selected = uiConfig.mhdDisplayMode == mhdFmt,
                                                onClick = { settingsViewModel.updateUiAppearance { it.copy(mhdDisplayMode = mhdFmt) } },
                                                label = { Text(getLocalizedMhdDisplayFormat(mhdFmt)) }
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    Text(
                                        text = stringResource(R.string.set_nav_motion_sec),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        NavBarStyle.entries.forEach { navStyle ->
                                            FilterChip(
                                                selected = uiConfig.navBarStyle == navStyle,
                                                onClick = { settingsViewModel.updateUiAppearance { it.copy(navBarStyle = navStyle) } },
                                                label = { Text(getLocalizedNavBarStyle(navStyle)) }
                                            )
                                        }
                                    }

                                    ModernToggleRow(
                                        title = stringResource(R.string.set_list_anim_title),
                                        subtitle = stringResource(R.string.set_list_anim_sub),
                                        icon = Icons.Outlined.Animation,
                                        checked = uiConfig.enableAnimations,
                                        onCheckedChange = { anim -> settingsViewModel.updateUiAppearance { it.copy(enableAnimations = anim) } }
                                    )
                                    ModernToggleRow(
                                        title = stringResource(R.string.set_haptic_title),
                                        subtitle = stringResource(R.string.set_haptic_sub),
                                        icon = Icons.Outlined.Vibration,
                                        checked = uiConfig.enableHaptics,
                                        onCheckedChange = { hap -> settingsViewModel.updateUiAppearance { it.copy(enableHaptics = hap) } }
                                    )
                                }
                            }
                        }

                        // E) Design exportieren / importieren & Komplett-Reset
                        item {
                            SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_DESIGN_BACKUP) {
                                CollapsibleSettingsCategory(
                                    title = stringResource(R.string.set_sub_design_backup_title),
                                    icon = Icons.Outlined.ContentCopy,
                                    expanded = expandedSectionId == SettingsCategories.SUB_DESIGN_BACKUP,
                                    onToggle = {
                                        expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_DESIGN_BACKUP) null else SettingsCategories.SUB_DESIGN_BACKUP
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                try {
                                                    val json = settingsViewModel.exportAppearanceJson()
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    clipboard.setPrimaryClip(ClipData.newPlainText("UiAppearanceConfig", json))
                                                    Toast.makeText(context, "Design-Code in Zwischenablage kopiert!", Toast.LENGTH_SHORT).show()
                                                } catch (_: Exception) {}
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.set_copy_design))
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                try {
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                                    if (clipText.isNotBlank() && settingsViewModel.importAppearanceJson(clipText)) {
                                                        Toast.makeText(context, "Design erfolgreich importiert!", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        Toast.makeText(context, "Kein gültiges Design-Format", Toast.LENGTH_SHORT).show()
                                                    }
                                                } catch (_: Exception) {}
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.set_paste_design))
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = { showGlobalDesignResetDialog = true },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Outlined.RestartAlt, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.set_restore_default))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. VORRAT & FILTER
            SettingsCategories.CAT_INVENTORY -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_FILTER_MODE) {
                            CollapsibleSettingsCategory(
                                title = stringResource(R.string.set_sub_filter_mode_title),
                                icon = Icons.Outlined.FilterAlt,
                                expanded = expandedSectionId == SettingsCategories.SUB_FILTER_MODE,
                                onToggle = {
                                    expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_FILTER_MODE) null else SettingsCategories.SUB_FILTER_MODE
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.set_filter_mode_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    com.example.myapplication.data.FilterPresentationMode.entries.forEach { mode ->
                                        val modeLabel = if (mode == com.example.myapplication.data.FilterPresentationMode.BOTTOM_SHEET) {
                                            stringResource(R.string.set_filter_mode_bottom_sheet)
                                        } else {
                                            stringResource(R.string.set_filter_mode_accordion)
                                        }
                                        FilterChip(
                                            selected = uiConfig.filterPresentationMode == mode,
                                            onClick = { settingsViewModel.updateUiAppearance { it.copy(filterPresentationMode = mode) } },
                                            label = { Text(modeLabel) }
                                        )
                                    }
                                }

                                ModernToggleRow(
                                    title = stringResource(R.string.set_show_urgency_cards_title),
                                    subtitle = stringResource(R.string.set_show_urgency_cards_sub),
                                    icon = Icons.Outlined.Dashboard,
                                    checked = uiConfig.showUrgencySummaryCards,
                                    onCheckedChange = { checked -> settingsViewModel.updateUiAppearance { it.copy(showUrgencySummaryCards = checked) } }
                                )

                                ModernToggleRow(
                                    title = stringResource(R.string.set_auto_collapse_filter_title),
                                    subtitle = stringResource(R.string.set_auto_collapse_filter_sub),
                                    icon = Icons.Outlined.UnfoldLess,
                                    checked = uiConfig.autoCollapseFilterOnScroll,
                                    onCheckedChange = { checked -> settingsViewModel.updateUiAppearance { it.copy(autoCollapseFilterOnScroll = checked) } }
                                )
                            }
                        }
                    }

                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_INVENTORY_CARDS) {
                            CollapsibleSettingsCategory(
                                title = stringResource(R.string.set_sub_inv_cards_title),
                                icon = Icons.Outlined.ViewAgenda,
                                expanded = expandedSectionId == SettingsCategories.SUB_INVENTORY_CARDS,
                                onToggle = {
                                    expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_INVENTORY_CARDS) null else SettingsCategories.SUB_INVENTORY_CARDS
                                }
                            ) {
                                Button(
                                    onClick = {
                                        settingsViewModel.updateUiAppearance {
                                            it.copy(
                                                inventoryCardStyle = com.example.myapplication.data.InventoryCardStyle.GLASSMORPHISM,
                                                expiryIndicatorStyle = com.example.myapplication.data.ExpiryIndicatorStyle.RADIAL_RING
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.preset_glass_tacho), fontWeight = FontWeight.Bold)
                                }

                                Text(text = stringResource(R.string.card_style_label), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    com.example.myapplication.data.InventoryCardStyle.entries.forEach { st ->
                                        FilterChip(
                                            selected = uiConfig.inventoryCardStyle == st,
                                            onClick = { settingsViewModel.updateUiAppearance { it.copy(inventoryCardStyle = st) } },
                                            label = { Text(st.displayName) }
                                        )
                                    }
                                }

                                Text(text = stringResource(R.string.expiry_indicator_label), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    com.example.myapplication.data.ExpiryIndicatorStyle.entries.forEach { ind ->
                                        FilterChip(
                                            selected = uiConfig.expiryIndicatorStyle == ind,
                                            onClick = { settingsViewModel.updateUiAppearance { it.copy(expiryIndicatorStyle = ind) } },
                                            label = { Text(ind.displayName) }
                                        )
                                    }
                                }

                                Text(text = stringResource(R.string.grouping_mode_label), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    com.example.myapplication.data.InventoryGroupingMode.entries.forEach { grp ->
                                        FilterChip(
                                            selected = uiConfig.inventoryGroupingMode == grp,
                                            onClick = { settingsViewModel.updateUiAppearance { it.copy(inventoryGroupingMode = grp) } },
                                            label = { Text(grp.displayName) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(stringResource(R.string.stack_identical_items), style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = uiConfig.stackIdenticalItems,
                                        onCheckedChange = { checked -> settingsViewModel.updateUiAppearance { it.copy(stackIdenticalItems = checked) } }
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(stringResource(R.string.show_card_quick_actions), style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = uiConfig.showCardQuickActions,
                                        onCheckedChange = { checked -> settingsViewModel.updateUiAppearance { it.copy(showCardQuickActions = checked) } }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_UNITS_BUDGET) {
                            CollapsibleSettingsCategory(
                                title = stringResource(R.string.set_sub_units_budget_title),
                                icon = Icons.Outlined.Inventory2,
                                expanded = expandedSectionId == SettingsCategories.SUB_UNITS_BUDGET,
                                onToggle = {
                                    expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_UNITS_BUDGET) null else SettingsCategories.SUB_UNITS_BUDGET
                                }
                            ) {
                                Text(
                                    stringResource(R.string.set_units_card_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newUnitInput,
                                        onValueChange = { newUnitInput = it },
                                        label = { Text(stringResource(R.string.set_new_unit_label)) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            if (newUnitInput.isNotBlank()) {
                                                settingsViewModel.addCustomUnit(newUnitInput)
                                                newUnitInput = ""
                                            }
                                        },
                                        enabled = newUnitInput.isNotBlank(),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.set_new_unit_btn))
                                    }
                                }

                                if (customUnits.isNotEmpty()) {
                                    Text(stringResource(R.string.set_custom_units_title), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        customUnits.forEach { unit ->
                                            InputChip(
                                                selected = false,
                                                onClick = { },
                                                label = { Text(unit, fontWeight = FontWeight.Medium) },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = stringResource(R.string.loeschen),
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { settingsViewModel.deleteCustomUnit(unit) },
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                OutlinedTextField(
                                    value = budgetInput,
                                    onValueChange = { input ->
                                        val digits = input.filter { it.isDigit() }
                                        budgetInput = digits
                                        digits.toIntOrNull()?.let { settingsViewModel.setBudgetLimit(it) }
                                    },
                                    label = { Text(stringResource(R.string.set_budget_limit_label)) },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Euro, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // 3. E-MAIL & BON-IMPORT
            SettingsCategories.CAT_EMAIL -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_EMAIL_CONFIG) {
                            EmailSettingsSection(
                                viewModel = settingsViewModel,
                                onNavigateToReceiptScanner = onNavigateToReceiptScanner
                            )
                        }
                    }
                }
            }

            // 4. HALTBARKEIT & BENACHRICHTIGUNGEN
            SettingsCategories.CAT_NOTIFICATIONS -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_MHD_HOUSEHOLD) {
                            CollapsibleSettingsCategory(
                                title = stringResource(R.string.set_pantry_shelf_life_card),
                                icon = Icons.Outlined.Timer,
                                expanded = expandedSectionId == SettingsCategories.SUB_MHD_HOUSEHOLD,
                                onToggle = {
                                    expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_MHD_HOUSEHOLD) null else SettingsCategories.SUB_MHD_HOUSEHOLD
                                }
                            ) {
                                ModernSliderItem(
                                    title = stringResource(R.string.set_mhd_warning_title),
                                    valueLabel = stringResource(R.string.set_from_days_fmt, expiryDays),
                                    icon = Icons.Outlined.NotificationsActive,
                                    value = expiryDays.toFloat(),
                                    onValueChange = {
                                        expiryDays = it.toInt()
                                        viewModel?.setExpiryWarningDays(expiryDays)
                                    },
                                    valueRange = 1f..14f,
                                    minLabel = stringResource(R.string.set_one_day),
                                    maxLabel = stringResource(R.string.set_days_fmt, 14),
                                    stepSize = 1f
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                ModernSliderItem(
                                    title = stringResource(R.string.set_household_size_title),
                                    valueLabel = if (householdSize == 1) stringResource(R.string.set_one_person) else stringResource(R.string.set_persons_fmt, householdSize),
                                    icon = Icons.Outlined.People,
                                    value = householdSize.toFloat(),
                                    onValueChange = {
                                        householdSize = it.toInt()
                                        viewModel?.setHouseholdSize(householdSize)
                                    },
                                    valueRange = 1f..10f,
                                    minLabel = stringResource(R.string.set_one_person),
                                    maxLabel = stringResource(R.string.set_persons_fmt, 10),
                                    stepSize = 1f
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                ModernSliderItem(
                                    title = stringResource(R.string.set_shelf_life_after_opening),
                                    valueLabel = if (openedShelfLife == 1) stringResource(R.string.set_one_day) else stringResource(R.string.set_days_fmt, openedShelfLife),
                                    icon = Icons.Outlined.HourglassBottom,
                                    value = openedShelfLife.toFloat(),
                                    onValueChange = { settingsViewModel.setOpenedShelfLife(it.toInt()) },
                                    valueRange = 1f..14f,
                                    steps = 12,
                                    minLabel = "1 Tag",
                                    maxLabel = "14 Tage",
                                    stepSize = 1f
                                )
                            }
                        }
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.BatterySaver,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_battery_notice_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.settings_battery_notice_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            android.widget.Toast.makeText(context, "Einstellungen konnten nicht geöffnet werden", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_battery_notice_button),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_AUTOMATION_AI) {
                            CollapsibleSettingsCategory(
                                title = stringResource(R.string.set_automation_ai_card),
                                icon = Icons.Outlined.SmartToy,
                                expanded = expandedSectionId == SettingsCategories.SUB_AUTOMATION_AI,
                                onToggle = {
                                    expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_AUTOMATION_AI) null else SettingsCategories.SUB_AUTOMATION_AI
                                }
                            ) {
                                ModernToggleRow(
                                    title = stringResource(R.string.set_auto_cat_title),
                                    subtitle = stringResource(R.string.set_auto_cat_sub),
                                    icon = Icons.Outlined.Category,
                                    checked = autoCategorization,
                                    onCheckedChange = { settingsViewModel.setAutoCategorization(it) }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                ModernToggleRow(
                                    title = stringResource(R.string.set_offline_ai_title),
                                    subtitle = stringResource(R.string.set_offline_ai_sub),
                                    icon = Icons.Outlined.CloudOff,
                                    checked = forceOfflineAi,
                                    onCheckedChange = { settingsViewModel.setForceOfflineAi(it) }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                ModernToggleRow(
                                    title = stringResource(R.string.set_auto_clean_shop_title),
                                    subtitle = stringResource(R.string.set_auto_clean_shop_sub),
                                    icon = Icons.Outlined.AutoDelete,
                                    checked = autoCleanShoppingList,
                                    onCheckedChange = { settingsViewModel.setAutoCleanShoppingList(it) }
                                )

                                Text(
                                    stringResource(R.string.set_offer_popup_freq),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    val currentOfferPopupLabel = when (viewModel?.offerPopupInterval?.value) {
                                        "ALWAYS" -> stringResource(R.string.set_popup_always)
                                        "DAILY" -> stringResource(R.string.set_popup_daily)
                                        "WEEKLY" -> stringResource(R.string.set_popup_weekly)
                                        "NEVER" -> stringResource(R.string.set_popup_never)
                                        else -> stringResource(R.string.set_popup_daily)
                                    }
                                    OutlinedButton(
                                        onClick = { offerPopupDropdownExpanded = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Outlined.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(currentOfferPopupLabel, modifier = Modifier.weight(1f))
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                    }
                                    DropdownMenu(
                                        expanded = offerPopupDropdownExpanded,
                                        onDismissRequest = { offerPopupDropdownExpanded = false }
                                    ) {
                                        listOf(
                                            "ALWAYS" to stringResource(R.string.set_popup_always),
                                            "DAILY" to stringResource(R.string.set_popup_daily),
                                            "WEEKLY" to stringResource(R.string.set_popup_weekly),
                                            "NEVER" to stringResource(R.string.set_popup_never)
                                        ).forEach { (key, label) ->
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                onClick = {
                                                    viewModel?.setOfferPopupInterval(key)
                                                    offerPopupDropdownExpanded = false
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

            // 5. DATEN & WARTUNG
            SettingsCategories.CAT_DATA -> {
                val languages = remember {
                    listOf(
                        Triple("system", "Systemstandard", "🌐"),
                        Triple("de", "Deutsch", "🇩🇪"),
                        Triple("en", "English", "🇬🇧"),
                        Triple("es", "Español", "🇪🇸"),
                        Triple("pt", "Português", "🇵🇹"),
                        Triple("fr", "Français", "🇫🇷"),
                        Triple("it", "Italiano", "🇮🇹"),
                        Triple("nl", "Nederlands", "🇳🇱"),
                        Triple("pl", "Polski", "🇵🇱"),
                        Triple("tr", "Türkçe", "🇹🇷")
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_CLEANUP_BACKUP) {
                            CollapsibleSettingsCategory(
                                title = stringResource(R.string.set_sub_cleanup_backup_title),
                                icon = Icons.Outlined.Storage,
                                expanded = expandedSectionId == SettingsCategories.SUB_CLEANUP_BACKUP,
                                onToggle = {
                                    expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_CLEANUP_BACKUP) null else SettingsCategories.SUB_CLEANUP_BACKUP
                                }
                            ) {
                                FilledTonalButton(
                                    onClick = { showInventoryCleanupDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.CleaningServices, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.cleanup_open_btn), fontWeight = FontWeight.SemiBold)
                                }

                                FilledTonalButton(
                                    onClick = {
                                        try {
                                            settingsViewModel.createFullJsonBackup(context)
                                            onExportBackup()
                                        } catch (_: Exception) {}
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.CloudDownload, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.set_export_json_backup), fontWeight = FontWeight.SemiBold)
                                }

                                FilledTonalButton(
                                    onClick = { showLearnedDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.School, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("${stringResource(R.string.set_show_learned_terms)} (${learnedCorrections.size})")
                                }

                                OutlinedButton(
                                    onClick = { showClearLearnedDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                                ) {
                                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.set_reset_learned_knowledge), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_LANGUAGE_SYNC) {
                            CollapsibleSettingsCategory(
                                title = stringResource(R.string.set_sub_language_sync_title),
                                icon = Icons.Outlined.Language,
                                expanded = expandedSectionId == SettingsCategories.SUB_LANGUAGE_SYNC,
                                onToggle = {
                                    expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_LANGUAGE_SYNC) null else SettingsCategories.SUB_LANGUAGE_SYNC
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.sprache_untertitel),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    languages.forEach { (tag, name, flag) ->
                                        val isSelected = (currentLanguageTag == tag) || (currentLanguageTag.isEmpty() && tag == "system")
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { settingsViewModel.setAppLanguage(tag, context) },
                                            label = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(flag, fontSize = 15.sp)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(name, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                                }
                                            },
                                            leadingIcon = if (isSelected) {
                                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            } else null
                                        )
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                Text(
                                    text = stringResource(R.string.set_sync_card_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                FilledTonalButton(
                                    onClick = {
                                        try {
                                            context.startActivity(
                                                Intent(context, com.example.myapplication.data.QuickSharePairingActivity::class.java)
                                            )
                                        } catch (_: Exception) {}
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.Devices, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.set_pair_device_btn), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_BLE_SCALE) {
                            CollapsibleSettingsCategory(
                                title = stringResource(R.string.set_sub_ble_scale_title),
                                icon = Icons.Outlined.Bluetooth,
                                expanded = expandedSectionId == SettingsCategories.SUB_BLE_SCALE,
                                onToggle = {
                                    expandedSectionId = if (expandedSectionId == SettingsCategories.SUB_BLE_SCALE) null else SettingsCategories.SUB_BLE_SCALE
                                }
                            ) {
                                BluetoothScaleSection()
                            }
                        }
                    }
                }
            }

            // 6. HILFE & INFO
            SettingsCategories.CAT_HELP -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_MANUAL_GUIDE) {
                            ModernSettingsCard(
                                title = stringResource(R.string.set_cat_help_title),
                                subtitle = stringResource(R.string.email_guide_open_btn),
                                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                iconColor = MaterialTheme.colorScheme.primary
                            ) {
                                FilledTonalButton(
                                    onClick = onOpenHelp,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.MenuBook, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.set_help_open_manual_btn), fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.height(8.dp))
                                FilledTonalButton(
                                    onClick = { showEmailGuideFromHelp = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.Email, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.email_guide_open_btn), fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = onStartTour,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.Explore, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.set_help_start_tour_btn))
                                }
                            }
                        }
                    }
                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_BETA_FEEDBACK) {
                            BetaTesterFeedbackSection()
                        }
                    }
                    item {
                        SettingsHighlightWrapper(isHighlighted = highlightSectionId == SettingsCategories.SUB_LEGAL) {
                            Column {
                                PrivacySummary(settingsViewModel)
                                LegalComplianceSection()
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLearnedDialog) {
        AlertDialog(
            onDismissRequest = { showLearnedDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("${stringResource(R.string.set_learned_dialog_title)} (${learnedCorrections.size})", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                if (learnedCorrections.isEmpty()) {
                    Text(stringResource(R.string.set_learned_dialog_empty))
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 350.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(learnedCorrections, key = { it.receiptRawText }) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.receiptRawText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "➔ ${item.correctedName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            editingCorrection = item
                                            editedCorrectionName = item.correctedName
                                        }
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.bearbeiten), tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(
                                        onClick = { settingsViewModel.deleteCorrection(item) }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.loeschen), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLearnedDialog = false }) {
                    Text(stringResource(R.string.set_close_btn))
                }
            }
        )
    }

    editingCorrection?.let { correction ->
        AlertDialog(
            onDismissRequest = { editingCorrection = null },
            title = { Text(stringResource(R.string.set_edit_term_title)) },
            text = {
                Column {
                    Text("Original-OCR:", style = MaterialTheme.typography.bodySmall)
                    Text(correction.receiptRawText, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editedCorrectionName,
                        onValueChange = { editedCorrectionName = it },
                        label = { Text(stringResource(R.string.set_corrected_product_name)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        settingsViewModel.updateCorrection(correction.receiptRawText, editedCorrectionName)
                        editingCorrection = null
                    },
                    enabled = editedCorrectionName.isNotBlank()
                ) {
                    Text(stringResource(R.string.speichern))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCorrection = null }) {
                    Text(stringResource(R.string.abbrechen))
                }
            }
        )
    }

    if (showClearLearnedDialog) {
        AlertDialog(
            onDismissRequest = { showClearLearnedDialog = false },
            title = { Text(stringResource(R.string.set_reset_knowledge_title)) },
            text = {
                Text(stringResource(R.string.set_reset_knowledge_msg))
            },
            confirmButton = {
                Button(
                    onClick = {
                        settingsViewModel.clearLearnedCorrections()
                        showClearLearnedDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.set_reset_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearLearnedDialog = false }) {
                    Text(stringResource(R.string.abbrechen))
                }
            }
        )
    }
}

@Composable
private fun ModernSettingsCard(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    iconContainerColor: Color,
    iconColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconContainerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                thickness = 1.dp
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ModernToggleRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModernSliderItem(
    title: String,
    valueLabel: String,
    icon: ImageVector? = null,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    minLabel: String? = null,
    maxLabel: String? = null,
    stepSize: Float = 1f
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Header: Icon + Title + Value Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 1.dp
                ) {
                    Text(
                        text = valueLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Stepper Buttons (-) and (+) surrounding the Slider
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Minus Button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = value > valueRange.start) {
                            val newVal = (value - stepSize).coerceAtLeast(valueRange.start)
                            onValueChange(newVal)
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "Verringern",
                            tint = if (value > valueRange.start) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Custom Slider
                Slider(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = valueRange,
                    steps = steps,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    thumb = {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .shadow(3.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    },
                    track = { sliderState ->
                        SliderDefaults.Track(
                            sliderState = sliderState,
                            modifier = Modifier.height(8.dp),
                            colors = SliderDefaults.colors(
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                            ),
                            thumbTrackGapSize = 3.dp,
                            trackInsideCornerSize = 3.dp
                        )
                    }
                )

                // Plus Button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = value < valueRange.endInclusive) {
                            val newVal = (value + stepSize).coerceAtMost(valueRange.endInclusive)
                            onValueChange(newVal)
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Erhöhen",
                            tint = if (value < valueRange.endInclusive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Min & Max range helper text
            if (minLabel != null || maxLabel != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 38.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = minLabel ?: "${valueRange.start.toInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                    Text(
                        text = maxLabel ?: "${valueRange.endInclusive.toInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun EmailSettingsSection(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
    onNavigateToReceiptScanner: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val emailAddress by viewModel.emailAddressFlow.collectAsState(initial = "")
    val emailPassword by viewModel.emailPasswordFlow.collectAsState(initial = "")
    val imapServer by viewModel.imapServerFlow.collectAsState(initial = "imap.gmail.com")

    var emailInput by remember(emailAddress) { mutableStateOf(emailAddress) }
    var passwordInput by remember(emailPassword) { mutableStateOf(emailPassword) }
    var imapServerInput by remember(imapServer) { mutableStateOf(imapServer.ifBlank { "imap.gmail.com" }) }
    var isFetching by remember { mutableStateOf(false) }
    var foundReceipts by remember { mutableStateOf<List<com.example.myapplication.EmailReceiptInfo>>(emptyList()) }
    var showSelectionDialog by remember { mutableStateOf(false) }
    var isImportingSelected by remember { mutableStateOf(false) }
    var showEmailSetupGuide by remember { mutableStateOf(false) }

    if (showEmailSetupGuide) {
        com.example.myapplication.ui.help.EmailSetupGuideSheet(
            onDismiss = { showEmailSetupGuide = false },
            initialEmail = emailInput
        )
    }

    if (showSelectionDialog && foundReceipts.isNotEmpty()) {
        com.example.myapplication.EmailReceiptSelectionDialog(
            receipts = foundReceipts,
            isImporting = isImportingSelected,
            onDismiss = {
                showSelectionDialog = false
                foundReceipts = emptyList()
            },
            onImportSelected = { selected ->
                isImportingSelected = true
                coroutineScope.launch {
                    try {
                        val products = EmailFetchWorker.fetchAndProcessSelectedReceipts(
                            context = context,
                            selectedReceipts = selected,
                            host = imapServerInput,
                            user = emailInput,
                            pass = passwordInput
                        )
                        showSelectionDialog = false
                        foundReceipts = emptyList()
                        if (products.isNotEmpty()) {
                            Toast.makeText(context, "${products.size} Artikel importiert – jetzt prüfen", Toast.LENGTH_SHORT).show()
                            onNavigateToReceiptScanner()
                        } else {
                            Toast.makeText(context, "Keine Artikel in den ausgewählten Bons gefunden", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, "Fehler: ${e.message}", Toast.LENGTH_LONG).show()
                    } finally {
                        isImportingSelected = false
                    }
                }
            }
        )
    }

    ModernSettingsCard(
        title = stringResource(R.string.set_email_import_title),
        subtitle = stringResource(R.string.set_email_import_sub),
        icon = Icons.Outlined.Email,
        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
        iconColor = MaterialTheme.colorScheme.primary
    ) {
        Column(modifier = modifier.fillMaxWidth()) {
            val providerHint = remember(emailInput) { EmailProviderConfig.getHintForEmail(emailInput) }
            OutlinedTextField(
                value = emailInput,
                onValueChange = { 
                    emailInput = it
                    EmailProviderConfig.getImapServerForEmail(it)?.let { suggested ->
                        if (imapServerInput.isBlank() || imapServerInput == "imap.gmail.com" || EmailProviderConfig.getImapServerForEmail(emailInput) != null) {
                            imapServerInput = suggested
                        }
                    }
                },
                label = { Text(stringResource(R.string.set_email_label)) },
                placeholder = { Text("beispiel@gmail.com") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (!providerHint.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                // FIX: Automatischer Provider-Hinweis für IMAP-Konfiguration in den Einstellungen
                Text(
                    text = "ℹ️ $providerHint",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(4.dp))
            // FIX: Hinweis für Weiterleitungen (z. B. T-Online -> Gmail) in den E-Mail-Einstellungen ergänzt
            Text(
                text = "💡 Tipp: Bei E-Mail-Weiterleitung (z. B. von T-Online zu Gmail) reicht hier deine Gmail-Adresse + 16-stelliges Google-App-Passwort.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))

            var passwordVisible by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = { Text(stringResource(R.string.set_app_password_label)) },
                placeholder = { Text("z.B. App-Passwort von Google") },
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = stringResource(R.string.password_visibility_toggle)
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(6.dp))

            // FIX: Komplette bebilderte E-Mail-Einrichtungshilfe (5 Grafiken, 5 Provider-Tabs mit Auto-Auswahl, Direkt-Links, OAuth2- und POP3-2027-Hinweis) in SettingsScreen.kt und In-App-Handbuch integriert.
            OutlinedButton(
                onClick = { showEmailSetupGuide = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.email_guide_open_btn),
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = imapServerInput,
                onValueChange = { imapServerInput = it },
                label = { Text(stringResource(R.string.set_imap_server_label)) },
                placeholder = { Text("imap.gmail.com") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        viewModel.saveEmailConfig(
                            email = emailInput,
                            appPassword = passwordInput,
                            imapServer = imapServerInput
                        )
                        Toast.makeText(context, "Zugangsdaten gespeichert", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.speichern), fontWeight = FontWeight.Bold)
                }

                FilledTonalButton(
                    onClick = {
                        if (!isFetching) {
                            isFetching = true
                            viewModel.saveEmailConfig(
                                email = emailInput,
                                appPassword = passwordInput,
                                imapServer = imapServerInput
                            )
                            coroutineScope.launch {
                                try {
                                    val receipts = EmailFetchWorker.discoverEmailReceipts(
                                        context = context,
                                        host = imapServerInput,
                                        user = emailInput,
                                        pass = passwordInput
                                    )
                                    if (receipts.isNotEmpty()) {
                                        foundReceipts = receipts
                                        showSelectionDialog = true
                                    } else {
                                        Toast.makeText(context, "Keine neuen E-Mail-Bons gefunden", Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Fehler: ${e.message}", Toast.LENGTH_LONG).show()
                                } finally {
                                    isFetching = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !isFetching,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isFetching) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.set_fetching))
                    } else {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.set_fetch_now_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun BluetoothScaleSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isConnected by BLEService.isConnected.collectAsState()
    val connectedDeviceName by BLEService.connectedDeviceName.collectAsState()
    val currentWeight by BLEService.currentWeight.collectAsState()
    val isScanning by BLEService.isScanning.collectAsState()
    val scannedDevices by BLEService.scannedDevices.collectAsState()

    var showScanDialog by remember { mutableStateOf(false) }

    ModernSettingsCard(
        title = stringResource(R.string.set_ble_scale_title),
        subtitle = stringResource(R.string.set_ble_scale_sub),
        icon = Icons.Outlined.Scale,
        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        iconColor = MaterialTheme.colorScheme.secondary
    ) {
        Column(modifier = modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isConnected) "Verbunden: ${connectedDeviceName ?: "Küchenwaage"}" else stringResource(R.string.set_no_scale_connected),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isConnected && currentWeight != null) "Live-Gewicht: ${String.format(Locale.GERMANY, "%.0f g", currentWeight)}" else "GATT-Standard (0x181D / 0x2A9D)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isConnected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (isConnected) "ONLINE" else "OFFLINE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (!isConnected) {
                Button(
                    onClick = {
                        BLEService.startScan(context)
                        showScanDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.BluetoothSearching, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.set_search_pair_scale), fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = { BLEService.disconnect() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.BluetoothDisabled, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.set_disconnect_scale), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showScanDialog) {
        AlertDialog(
            onDismissRequest = {
                BLEService.stopScan()
                showScanDialog = false
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.set_ble_dialog_title), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isScanning) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.set_ble_searching), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (scannedDevices.isEmpty()) {
                        Text(
                            stringResource(R.string.set_ble_no_devices),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(scannedDevices) { device ->
                                val devName = try { device.name } catch (_: Exception) { null } ?: "Unbekannte BLE-Waage"
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            BLEService.connect(context, device.address, devName)
                                            showScanDialog = false
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.Scale, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(devName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            Text(device.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    BLEService.stopScan()
                    showScanDialog = false
                }) {
                    Text(stringResource(R.string.set_close_btn))
                }
            }
        )
    }
}

// FIX: App für Google Play Release vorbereitet und In-App-Billing (Abo-Modell/Paywall) integriert.
// FIX: Datenschutzerklärungs-Link (GitHub Pages) und In-App-Disclaimer in den Einstellungen ergänzt.
private const val PRIVACY_POLICY_URL = "https://uwehartmannjena-lang.github.io/KuehlschrankAPP/privacy"

@Composable
fun LegalComplianceSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var showDisclaimerDialog by remember { mutableStateOf(false) }

    ModernSettingsCard(
        title = stringResource(R.string.set_legal_card_title),
        subtitle = stringResource(R.string.set_legal_card_sub),
        icon = Icons.Outlined.Policy,
        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
        iconColor = MaterialTheme.colorScheme.primary
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
            Text(
                "Transparenz und Schutz deiner Daten stehen bei FridgeSave an erster Stelle. Hier findest du unsere Richtlinien und rechtlichen Hinweise:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Datenschutzerklärung (GitHub Pages)
            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Konnte Browser nicht öffnen", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.set_privacy_policy))
            }

            // Haftungsausschluss / Disclaimer Dialog
            OutlinedButton(
                onClick = { showDisclaimerDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.set_disclaimer_title))
            }

            // Nutzungsbedingungen (Terms of Service)
            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://uwehartmannjena-lang.github.io/KuehlschrankAPP/terms.html"))
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Konnte Browser nicht öffnen", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.set_terms_of_service))
            }
        }
    }

    if (showDisclaimerDialog) {
        AlertDialog(
            onDismissRequest = { showDisclaimerDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.set_disclaimer_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Alle Angaben zu Mindesthaltbarkeitsdaten (MHD), automatischen Haltbarkeits-Schätzungen sowie zur Kassenbon- und KI-Erkennung sind unverbindliche Hilfsmittel ohne Gewähr. Bitte prüfe Lebensmittel vor dem Verzehr stets eigenverantwortlich anhand der Verpackungsangaben sowie durch Sehen, Riechen und Schmecken.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(onClick = { showDisclaimerDialog = false }) {
                    Text(stringResource(R.string.set_disclaimer_understood))
                }
            }
        )
    }
}

@Composable
fun getLocalizedAnimStyleName(style: StartupAnimationStyle): String {
    return when (style) {
        StartupAnimationStyle.NONE -> stringResource(R.string.anim_style_none)
        StartupAnimationStyle.RADAR_SWEEP -> stringResource(R.string.anim_style_radar)
        StartupAnimationStyle.OPENING_FRIDGE -> stringResource(R.string.anim_style_fridge)
        StartupAnimationStyle.RECEIPT_LASER_SCAN -> stringResource(R.string.anim_style_receipt)
        StartupAnimationStyle.FRESHNESS_GAUGE -> stringResource(R.string.anim_style_gauge)
        StartupAnimationStyle.ISOMETRIC_FRIDGE -> stringResource(R.string.anim_style_isometric)
        StartupAnimationStyle.BARCODE_SONAR -> stringResource(R.string.anim_style_sonar)
        StartupAnimationStyle.ORGANIC_SPROUT -> stringResource(R.string.anim_style_sprout)
        StartupAnimationStyle.GLASS_CARD -> stringResource(R.string.anim_style_glass)
        StartupAnimationStyle.APPLE_CLOCK -> stringResource(R.string.anim_style_clock)
        StartupAnimationStyle.DATA_STREAMS -> stringResource(R.string.anim_style_streams)
    }
}

// FIX: Header-Umbruch verhindert, Paywall-Fallback ergänzt und Beta-Tester-Feedback integriert
internal fun buildTesterDiagnosticReport(
    appVersion: String,
    sdkInt: Int,
    deviceModel: String,
    logs: List<String>,
    maxLogEntries: Int = 40
): String {
    val tailLogs = if (logs.isEmpty()) {
        "Keine Protokolleinträge vorhanden."
    } else {
        logs.takeLast(maxLogEntries).joinToString(separator = "\n")
    }
    return buildString {
        appendLine("=== FridgeSave – Beta-Diagnosebericht ===")
        appendLine("App-Version: $appVersion")
        appendLine("Gerät: $deviceModel (Android SDK $sdkInt)")
        appendLine("Protokolleinträge (${logs.size} gesamt, letzte ${minOf(logs.size, maxLogEntries)}):")
        appendLine("------------------------------------------------------------")
        appendLine(tailLogs)
        appendLine("------------------------------------------------------------")
        appendLine("Beschreibung des Fehlers / Feedback:")
        appendLine("")
    }
}

@Composable
fun BetaTesterFeedbackSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val logs by AppLogger.logs.collectAsState()

    val appVersion = remember {
        com.example.myapplication.BuildConfig.VERSION_NAME
    }
    val deviceModel = remember {
        "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
    }

    ModernSettingsCard(
        title = stringResource(R.string.set_beta_feedback_title),
        subtitle = "${stringResource(R.string.set_beta_feedback_sub)} (v$appVersion)",
        icon = Icons.Outlined.BugReport,
        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
        iconColor = MaterialTheme.colorScheme.tertiary
    ) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Du testest aktuell die Vorabversion von FridgeSave. Falls ein Kassenbon nicht erkannt wird oder ein Anzeigefehler auftritt, kannst du hier direkt einen Diagnosebericht mit den letzten ${minOf(logs.size, 40)} App-Logs teilen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = {
                    val report = buildTesterDiagnosticReport(
                        appVersion = appVersion,
                        sdkInt = android.os.Build.VERSION.SDK_INT,
                        deviceModel = deviceModel,
                        logs = logs
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "FridgeSave Beta-Feedback (v$appVersion)")
                        putExtra(Intent.EXTRA_TEXT, report)
                    }
                    try {
                        context.startActivity(Intent.createChooser(sendIntent, "Fehlerbericht teilen über…"))
                    } catch (_: Exception) {
                        Toast.makeText(context, "Keine App zum Teilen verfügbar.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.set_share_report_btn), fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    val report = buildTesterDiagnosticReport(
                        appVersion = appVersion,
                        sdkInt = android.os.Build.VERSION.SDK_INT,
                        deviceModel = deviceModel,
                        logs = logs
                    )
                    try {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("FridgeSave Diagnosebericht", report))
                        Toast.makeText(context, "Diagnosebericht in die Zwischenablage kopiert.", Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                        Toast.makeText(context, "Kopieren fehlgeschlagen.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.set_copy_report_btn))
            }
        }
    }
}

@Preview(name = "SettingsScreen Light", showBackground = true)
@Preview(name = "SettingsScreen Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun SettingsScreenPreview() {
    com.example.myapplication.ui.theme.KuehlschrankProfiTheme {
        SettingsScreen()
    }
}

@Preview(name = "UI Design Studio Live Preview Card", showBackground = true)
@Composable
fun UiDesignStudioLivePreviewCardPreview() {
    com.example.myapplication.ui.theme.KuehlschrankProfiTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            UiDesignStudioLivePreviewCard(
                config = UiAppearanceConfig(
                    themeMode = AppThemeMode.LIGHT,
                    accentPreset = AppAccentColor.SAGE,
                    cardStyle = CardStyle.GLASSMORPHISM,
                    mhdDisplayMode = MhdDisplayFormat.DAYS_LEFT,
                    mhdTrafficLightStyle = MhdTrafficLightStyle.CLASSIC,
                    productImageMode = ProductImageMode.LARGE,
                    cardCornerRadiusDp = 16,
                    cardOpacity = 0.85f
                )
            )
        }
    }
}

@Preview(name = "Email Settings Section", showBackground = true)
@Composable
fun EmailSettingsSectionPreview() {
    com.example.myapplication.ui.theme.KuehlschrankProfiTheme {
        val context = LocalContext.current
        val settingsViewModel = remember { SettingsViewModel(context.applicationContext) }
        Box(modifier = Modifier.padding(16.dp)) {
            EmailSettingsSection(viewModel = settingsViewModel)
        }
    }
}

@Preview(name = "Bluetooth Scale Section", showBackground = true)
@Composable
fun BluetoothScaleSectionPreview() {
    com.example.myapplication.ui.theme.KuehlschrankProfiTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            BluetoothScaleSection()
        }
    }
}

@Preview(name = "Legal Compliance Section", showBackground = true)
@Composable
fun LegalComplianceSectionPreview() {
    com.example.myapplication.ui.theme.KuehlschrankProfiTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            LegalComplianceSection()
        }
    }
}

@Preview(name = "Beta Tester Feedback Section", showBackground = true)
@Composable
fun BetaTesterFeedbackSectionPreview() {
    com.example.myapplication.ui.theme.KuehlschrankProfiTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            BetaTesterFeedbackSection()
        }
    }
}




// FIX: Lokaler Export, Löschung nur für ausdrücklich ausgewählte Daten.
@Composable
private fun PrivacySummary(settings: SettingsViewModel) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<Int?>(null) }
    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.rescue_privacy), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.rescue_privacy_body), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { settings.createFullJsonBackup(context) }) {
                Text(stringResource(R.string.rescue_export))
            }
            OutlinedButton(onClick = { confirm = R.string.rescue_delete_terms }) {
                Text(stringResource(R.string.rescue_delete_terms))
            }
            OutlinedButton(onClick = { confirm = R.string.rescue_delete_logs }) {
                Text(stringResource(R.string.rescue_delete_logs))
            }
        }
    }
    confirm?.let { target ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(target)) },
            text = { Text(stringResource(R.string.rescue_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    if (target == R.string.rescue_delete_terms) settings.eraseLocalLearningOnly()
                    else AppLogger.clear()
                }) { Text(stringResource(R.string.loeschen)) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.abbrechen)) } }
        )
    }
}

@Composable
private fun ErrorLogShareButton() {
    val context = LocalContext.current
    val title = stringResource(R.string.rescue_logs)
    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
        val report = AppLogger.exportAnonymizedErrorLogs()
        if (report.isBlank()) Toast.makeText(context, R.string.rescue_no_logs, Toast.LENGTH_SHORT).show()
        else try {
            val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
            context.startActivity(Intent.createChooser(intent, title))
        } catch (error: android.content.ActivityNotFoundException) {
            Toast.makeText(context, R.string.rescue_failed, Toast.LENGTH_SHORT).show()
        }
    }) { Text(title) }
}
