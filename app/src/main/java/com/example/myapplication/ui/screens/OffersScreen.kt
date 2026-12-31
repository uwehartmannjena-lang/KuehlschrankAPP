// FIX: Chefkoch-WebView zeigt passenden Rezept-Platzhalter ("Zutat auf Einkaufsliste hinzufügen...") statt Prospekt-Text.
// FIX: Fehlende Märkte (Globus, Nahkauf, tegut, Norma, Marktkauf, HIT, Drogerien) ergänzt sowie direkte Angebotsbild-Vorschau, lokalen Prospekt-PDF-OCR-Scan und Chrome-Custom-Tabs-Fallback umgesetzt.
package com.example.myapplication.ui.screens

import androidx.compose.ui.res.stringResource
import com.example.myapplication.R

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.PdfReceiptHelper
import com.example.myapplication.data.ShoppingItem
import com.example.myapplication.data.StoreOffer
import com.example.myapplication.data.buildProspektUrl
import com.example.myapplication.data.cleanProspektProductName
import com.example.myapplication.ui.offers.OfferLinkResolver
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.Share
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

fun openProspektInCustomTab(context: Context, url: String) {
    val uri = Uri.parse(url)
    try {
        val customTabsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            val sessionExtras = Bundle().apply {
                putBinder("android.support.customtabs.extra.SESSION", null)
            }
            putExtras(sessionExtras)
            putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF059669.toInt())
            putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
            putExtra("android.support.customtabs.extra.SHARE_STATE", 1)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(customTabsIntent)
    } catch (_: Exception) {
        try {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(fallbackIntent)
        } catch (_: Exception) {
            Toast.makeText(context, "Konnte Prospekt nicht öffnen", Toast.LENGTH_SHORT).show()
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ProspektWebViewDialog(
    storeName: String,
    url: String,
    offer: StoreOffer? = null,
    zipCode: String = "",
    viewModel: FridgeViewModel? = null,
    onDismiss: () -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0.1f) }
    var isLoading by remember { mutableStateOf(true) }
    var quickInputText by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf(url) }
    val context = LocalContext.current

    DisposableEffect(Unit) {
        onDispose {
            try {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            } catch (_: Exception) {}
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        BackHandler(enabled = canGoBack) {
            if (webViewRef?.canGoBack() == true) {
                webViewRef?.goBack()
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    tonalElevation = 3.dp,
                    shadowElevation = 2.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (webViewRef?.canGoBack() == true) {
                                        webViewRef?.goBack()
                                    } else {
                                        onDismiss()
                                    }
                                },
                                enabled = true
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Zurück",
                                    tint = if (canGoBack) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = storeName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Schließen"
                                )
                            }
                        }

                        if (isLoading) {
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0.05f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // FIX: Direkte Artikelsuche und Angebots-Aktionsleiste im Prospekt-Dialog ergänzt.
                        offer?.let { storeOffer ->
                            Surface(
                                tonalElevation = 1.dp,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = storeOffer.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        // FIX: Unbekannten Preis (<= 0.0) als "Preis unbekannt" statt 0,00 € anzeigen
                                        Text(
                                            text = if (storeOffer.price > 0.0) {
                                                String.format(Locale.GERMANY, "%.2f €", storeOffer.price)
                                            } else {
                                                "Preis unbekannt"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    Spacer(Modifier.width(8.dp))

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val searchUrl = buildProspektUrl(storeOffer.retailer, storeOffer.title, zipCode)
                                                currentUrl = searchUrl
                                                webViewRef?.loadUrl(searchUrl)
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.prospekt_search_article), style = MaterialTheme.typography.labelSmall)
                                        }

                                        Button(
                                            onClick = {
                                                viewModel?.addOfferToShoppingList(
                                                    productName = storeOffer.title,
                                                    storeName = storeOffer.retailer,
                                                    // FIX: Bei unbekanntem Preis null statt fiktivem Preis übergeben
                                                    price = storeOffer.price.takeIf { it > 0.0 }
                                                )
                                                Toast.makeText(context, "${storeOffer.title} zur Einkaufsliste hinzugefügt", Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.prospekt_add_to_list), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }

                        // Schnell-Merker Leiste
                        val isRecipeWebView = storeName.contains("chefkoch", ignoreCase = true) ||
                            url.contains("chefkoch", ignoreCase = true)
                        val inputPlaceholder = if (isRecipeWebView) {
                            "Zutat auf Einkaufsliste hinzufügen..."
                        } else {
                            "Artikel aus Prospekt auf Einkaufsliste..."
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = quickInputText,
                                onValueChange = { quickInputText = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text(inputPlaceholder, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    val textToSave = quickInputText.trim()
                                    if (textToSave.isNotBlank()) {
                                        viewModel?.addOfferToShoppingList(
                                            productName = textToSave,
                                            storeName = storeName
                                        )
                                        Toast.makeText(context, "\"$textToSave\" gemerkt ($storeName)", Toast.LENGTH_SHORT).show()
                                        quickInputText = ""
                                    }
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Merken", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }

                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            try {
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            } catch (_: Exception) {}

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                loadsImagesAutomatically = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                    super.onPageStarted(view, pageUrl, favicon)
                                    isLoading = true
                                    canGoBack = view?.canGoBack() == true
                                }

                                override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                    super.onPageFinished(view, pageUrl)
                                    isLoading = false
                                    canGoBack = view?.canGoBack() == true
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, pageUrl: String?, isReload: Boolean) {
                                    super.doUpdateVisitedHistory(view, pageUrl, isReload)
                                    canGoBack = view?.canGoBack() == true
                                }

                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val targetUri = request?.url ?: return false
                                    val scheme = targetUri.scheme?.lowercase(Locale.ROOT).orEmpty()
                                    return if (scheme == "http" || scheme == "https") {
                                        false
                                    } else {
                                        true
                                    }
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress / 100f
                                    isLoading = newProgress < 100
                                }
                            }

                            webViewRef = this
                            loadUrl(currentUrl)
                        }
                    },
                    update = { view ->
                        canGoBack = view.canGoBack()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffersScreen(
    viewModel: FridgeViewModel,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val zipCode by viewModel.userZipCode
    var activeProspektWebView by remember { mutableStateOf<Triple<String, String, StoreOffer?>?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val pdfPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val contextRef = context
            coroutineScope.launch(Dispatchers.IO) {
                val products = PdfReceiptHelper.processPdfUri(contextRef, uri)
                if (products.isNotEmpty()) {
                    val newOffers = products.map { prod ->
                        StoreOffer(
                            title = prod.name,
                            // FIX: Kein fiktiver 1.99-Fallback bei unbekanntem PDF-Preis (0.0 -> "Preis unbekannt")
                            price = prod.price.takeIf { it > 0.0 } ?: 0.0,
                            retailer = prod.supermarket ?: "Supermarkt",
                            validityPeriod = "Aktuelle Woche",
                            zip = zipCode
                        )
                    }
                    viewModel.currentOffers.addAll(newOffers)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (viewModel.currentOffers.isEmpty()) {
            viewModel.checkOffersForFavorites()
        }
    }

    val offers = remember(viewModel.currentOffers.toList(), zipCode) {
        val valid = viewModel.currentOffers.filter { it.isCurrentlyValid() }
        if (valid.isNotEmpty()) valid else com.example.myapplication.data.OfferRepository.getFallbackOffers(zipCode)
    }

    val allLabel = stringResource(R.string.filter_alle)
    var selectedRetailer by remember(allLabel) { mutableStateOf(allLabel) }
    // FIX: Lokale Multi-Wort-Suche über Produktname und Händler ohne zusätzliche Netzwerkabfragen
    var searchQuery by remember { mutableStateOf("") }
    val isRetailerFiltered = selectedRetailer != allLabel && selectedRetailer != "Alle"
    val hasActiveFilters = isRetailerFiltered || searchQuery.isNotBlank()
    val retailers = remember(allLabel) { 
        listOf(
            allLabel, "Kaufland", "REWE", "Lidl", "Edeka", "Netto", "Penny", "Aldi",
            "Globus", "Tegut", "Norma", "Marktkauf", "HIT", "DM", "Rossmann", "Müller"
        ) 
    }

    // FIX: Kombinierte lokale Filterung (Händlerfilter + Multi-Wort-Suche über Titel & Händler)
    val filteredOffers = remember(offers, selectedRetailer, searchQuery, allLabel) {
        val tokens = searchQuery
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        offers.filter { offer ->
            val matchesRetailer = selectedRetailer == allLabel ||
                selectedRetailer == "Alle" ||
                offer.retailer.contains(selectedRetailer, ignoreCase = true)
            val matchesSearch = tokens.isEmpty() || tokens.all { token ->
                offer.title.contains(token, ignoreCase = true) ||
                    offer.retailer.contains(token, ignoreCase = true)
            }
            matchesRetailer && matchesSearch
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.offers_title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (zipCode.isNotBlank()) stringResource(R.string.offers_sub_zip, zipCode) else stringResource(R.string.offers_sub_no_zip),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.zurueck))
                    }
                },
                actions = {
                    IconButton(onClick = { pdfPickerLauncher.launch("application/pdf") }) {
                        Icon(Icons.Default.DocumentScanner, contentDescription = stringResource(R.string.scan_brochure), tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            val recentOffers = remember { OfferLinkResolver.getRecentOffers(context) }
            if (recentOffers.isNotEmpty()) {
                Text(
                    text = "Zuletzt angesehen",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(recentOffers) { recent ->
                        AssistChip(
                            onClick = { OfferLinkResolver.openOffer(context, recent, zipCode) },
                            label = { Text("${recent.retailer}: ${recent.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // FIX: Material-3-Suchfeld für lokale Multi-Wort-Suche über Produktname und Händler
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.prospekt_search_article)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.filter_reset_btn)
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            // Filter-Chips für Supermärkte
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(retailers) { retailer ->
                    FilterChip(
                        selected = selectedRetailer == retailer,
                        onClick = { selectedRetailer = retailer },
                        label = { Text(retailer) },
                        leadingIcon = if (selectedRetailer == retailer) {
                            { Icon(Icons.Default.LocalOffer, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (filteredOffers.isEmpty()) {
                // FIX: Unterscheidung zwischen leerem Angebotspool und aktivem Filter mit 1-Tap-Zurücksetzen
                val isFilteredEmpty = offers.isNotEmpty() && hasActiveFilters
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocalOffer,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = if (isFilteredEmpty) {
                                stringResource(R.string.filter_no_matches_hint)
                            } else {
                                stringResource(R.string.offers_empty_title)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                        if (isFilteredEmpty) {
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = {
                                    selectedRetailer = allLabel
                                    searchQuery = ""
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(stringResource(R.string.filter_reset_all_btn))
                            }
                        } else {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.offers_empty_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 32.dp)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredOffers) { offer ->
                        OfferCard(
                            offer = offer,
                            zipCode = zipCode,
                            onOpenBrochure = {
                                val targetUrl = offer.getBrochureUrl(zipCode.ifBlank { offer.zip })
                                val cleanTitle = cleanProspektProductName(offer.title)
                                val headerTitle = if (cleanTitle.isNotBlank()) {
                                    "${offer.retailer} • $cleanTitle"
                                } else {
                                    "${offer.retailer} Prospekt"
                                }
                                activeProspektWebView = Triple(headerTitle, targetUrl, offer)
                            },
                            onAddToShoppingList = {
                                viewModel.addOfferToShoppingList(
                                    productName = offer.title,
                                    storeName = offer.retailer,
                                    // FIX: Bei unbekanntem Preis null statt 0.0/Fallback übergeben
                                    price = offer.price.takeIf { it > 0.0 }
                                )
                                Toast.makeText(context, "${offer.title} auf der Einkaufsliste gespeichert", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    activeProspektWebView?.let { (storeHeader, brochureUrl, offerItem) ->
        ProspektWebViewDialog(
            storeName = storeHeader,
            url = brochureUrl,
            offer = offerItem,
            zipCode = zipCode,
            viewModel = viewModel,
            onDismiss = { activeProspektWebView = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OfferCard(
    offer: StoreOffer,
    zipCode: String,
    onOpenBrochure: () -> Unit,
    onAddToShoppingList: () -> Unit
) {
    val context = LocalContext.current
    var isAdded by remember { mutableStateOf(false) }
    var showLongPressMenu by remember { mutableStateOf(false) }

    val retailerColor = when (offer.retailer.lowercase().trim()) {
        "kaufland" -> Color(0xFFD32F2F)
        "rewe" -> Color(0xFFCC0000)
        "netto" -> Color(0xFFF9A825)
        "lidl" -> Color(0xFF1976D2)
        "edeka" -> Color(0xFF00796B)
        "aldi", "aldi süd", "aldi sued" -> Color(0xFF0D47A1)
        else -> MaterialTheme.colorScheme.primary
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { OfferLinkResolver.openOffer(context, offer, zipCode) },
                onLongClick = { showLongPressMenu = true }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = retailerColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = offer.retailer.uppercase(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = retailerColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (!offer.isVerified) {
                        // FIX: Unbestätigte Prospekt-Vorlagen klar kennzeichnen
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "UNBESTÄTIGT",
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (offer.discountPercent != null && offer.discountPercent > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFD32F2F)
                        ) {
                            Text(
                                text = "-${offer.discountPercent}%",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (offer.price > 0.0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        // FIX: Unbekannter Preis (<= 0.0) wird als "Preis unbekannt" statt 0,00 € angezeigt
                        Text(
                            text = if (offer.price > 0.0) {
                                String.format(Locale.GERMANY, "%.2f €", offer.price)
                            } else {
                                "Preis unbekannt"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (offer.price > 0.0) 14.sp else 11.sp,
                            color = if (offer.price > 0.0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (!offer.basePriceText.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = offer.basePriceText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = offer.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(4.dp))

            val validityStr = if (offer.validityPeriod.isNotBlank()) {
                if (offer.isVerified) {
                    stringResource(R.string.offers_valid_until, offer.validityPeriod)
                } else {
                    offer.validityPeriod
                }
            } else {
                stringResource(R.string.offers_valid_this_week)
            }
            val pageStr = offer.brochurePage?.let { " • S. $it im Prospekt" } ?: ""
            Text(
                text = "📅 $validityStr$pageStr",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { OfferLinkResolver.openOffer(context, offer, zipCode) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Zum Angebot ↗", fontSize = 11.sp, maxLines = 1)
                }

                Button(
                    onClick = {
                        isAdded = true
                        onAddToShoppingList()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(if (isAdded) Icons.Default.Check else Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isAdded) "Gemerkt ✓" else "Einkaufsliste", fontSize = 11.sp, maxLines = 1)
                }

                IconButton(
                    onClick = {
                        // FIX: Bei unbekanntem Preis (null/<=0) keinen fiktiven Preis im Teilen-Text ausgeben
                        val sharePrice = offer.price.takeIf { it > 0.0 }
                        val priceSuffix = sharePrice?.let { " für ${String.format(Locale.GERMANY, "%.2f €", it)}" } ?: ""
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, "Top Angebot bei ${offer.retailer}: ${offer.title}$priceSuffix! ${OfferLinkResolver.resolveOfferUrl(context, offer, zipCode)}")
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Angebot teilen"))
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Teilen", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    if (showLongPressMenu) {
        AlertDialog(
            onDismissRequest = { showLongPressMenu = false },
            title = { Text(offer.title) },
            text = { Text("Aktion für dieses Angebot auswählen:") },
            confirmButton = {
                TextButton(onClick = {
                    showLongPressMenu = false
                    OfferLinkResolver.openOffer(context, offer, zipCode)
                }) {
                    Text("Im externen Browser öffnen")
                }
            },
            dismissButton = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        showLongPressMenu = false
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        val clip = android.content.ClipData.newPlainText("Angebots-Link", OfferLinkResolver.resolveOfferUrl(context, offer, zipCode))
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Link in die Zwischenablage kopiert", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Link kopieren")
                    }
                    TextButton(onClick = { showLongPressMenu = false }) {
                        Text("Abbrechen")
                    }
                }
            }
        )
    }
}
