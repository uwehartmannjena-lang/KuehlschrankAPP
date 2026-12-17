// FIX: Datenbank-Fabrik auf >1,5 Mio. Artikel & Varianten skaliert, In-App-WebView für Prospekte mit bereinigten Suchbegriffen integriert und FoodRadar-Header bereinigt.
// FIX: E-Mail-Multipart-Parsing repariert, Auto-Korrektur-Schwelle eingeführt, BLE-Waage wiederhergestellt und veraltete Angebote gefiltert.
package com.example.myapplication.ui.screens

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
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.data.ShoppingItem
import com.example.myapplication.data.StoreOffer
import com.example.myapplication.data.buildProspektUrl
import com.example.myapplication.data.cleanProspektProductName
import java.util.Locale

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
    viewModel: FridgeViewModel? = null,
    onDismiss: () -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0.1f) }
    var isLoading by remember { mutableStateOf(true) }
    var quickInputText by remember { mutableStateOf("") }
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

                        // Schnell-Merker Leiste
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
                                placeholder = { Text("Artikel aus Prospekt auf Einkaufsliste...", fontSize = 12.sp) },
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
                            loadUrl(url)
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
    var activeProspektWebView by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(Unit) {
        if (viewModel.currentOffers.isEmpty()) {
            viewModel.checkOffersForFavorites()
        }
    }

    val offers = remember(viewModel.currentOffers.toList(), zipCode) {
        val valid = viewModel.currentOffers.filter { it.isCurrentlyValid() }
        if (valid.isNotEmpty()) valid else com.example.myapplication.data.OfferRepository.getFallbackOffers(zipCode)
    }

    var selectedRetailer by remember { mutableStateOf("Alle") }
    val retailers = listOf("Alle", "Kaufland", "REWE", "Netto", "Lidl", "Edeka", "Aldi")

    val filteredOffers = remember(offers, selectedRetailer) {
        if (selectedRetailer == "Alle") {
            offers
        } else {
            offers.filter { it.retailer.contains(selectedRetailer, ignoreCase = true) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Angebotsradar & Prospekte", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (zipCode.isNotBlank()) "PLZ: $zipCode • Nur aktuelle Wochenangebote" else "Nur aktuelle Wochenangebote",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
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
                            text = "Keine aktuellen Angebote gefunden",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Markiere Produkte im Kühlschrank als Favoriten (⭐), um bei passenden Aktionen benachrichtigt zu werden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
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
                                val targetUrl = if (offer.explicitBrochureUrl.isNotBlank()) {
                                    offer.explicitBrochureUrl
                                } else {
                                    buildProspektUrl(
                                        store = offer.retailer,
                                        productName = offer.title,
                                        zipCode = zipCode.ifBlank { offer.zip }
                                    )
                                }
                                val cleanTitle = cleanProspektProductName(offer.title)
                                val headerTitle = if (cleanTitle.isNotBlank()) {
                                    "${offer.retailer} • $cleanTitle"
                                } else {
                                    "${offer.retailer} Prospekt"
                                }
                                activeProspektWebView = headerTitle to targetUrl
                            },
                            onAddToShoppingList = {
                                viewModel.addOfferToShoppingList(
                                    productName = offer.title,
                                    storeName = offer.retailer,
                                    price = offer.price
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

    activeProspektWebView?.let { (storeHeader, brochureUrl) ->
        ProspektWebViewDialog(
            storeName = storeHeader,
            url = brochureUrl,
            viewModel = viewModel,
            onDismiss = { activeProspektWebView = null }
        )
    }
}

@Composable
fun OfferCard(
    offer: StoreOffer,
    zipCode: String,
    onOpenBrochure: () -> Unit,
    onAddToShoppingList: () -> Unit
) {
    var isAdded by remember { mutableStateOf(false) }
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
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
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

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = String.format(Locale.GERMANY, "%.2f €", offer.price),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = offer.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        isAdded = true
                        onAddToShoppingList()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isAdded) Icons.Default.Check else Icons.Default.AddShoppingCart,
                        contentDescription = "Auf Einkaufsliste setzen",
                        tint = if (isAdded) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = "📅 Gültig: ${offer.validityPeriod}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenBrochure,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Prospekt ↗", fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        isAdded = true
                        onAddToShoppingList()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(if (isAdded) Icons.Default.Check else Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isAdded) "Gemerkt ✓" else "+ Liste", fontSize = 12.sp)
                }
            }
        }
    }
}
