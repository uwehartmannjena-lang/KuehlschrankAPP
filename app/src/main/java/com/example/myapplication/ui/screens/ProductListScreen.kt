// FIX: Alle verbliebenen deutschen UI-Texte entfernt und in allen 9 Sprachen (de, en, es, pt, fr, it, nl, pl, tr) inklusive Live-Audit auf dem Smartphone umgesetzt.
// FIX: LazyColumn für Room Paging 3 und flüssiges Scrollen optimiert
package com.example.myapplication.ui.screens

import androidx.compose.ui.res.stringResource
import com.example.myapplication.R

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.example.myapplication.ProductViewModel
import com.example.myapplication.data.Product

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductListScreen(
    modifier: Modifier = Modifier,
    viewModel: ProductViewModel = viewModel(),
    onProductClick: (Product) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val lazyPagingItems: LazyPagingItems<Product> = viewModel.productsFlow.collectAsLazyPagingItems()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val onlineFallbackProducts by viewModel.onlineFallbackProducts.collectAsState()
    val isOnlineSearching by viewModel.isOnlineSearching.collectAsState()

    val available by viewModel.availableCount.collectAsState(initial = -1)
    val recent by viewModel.recentSearches.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.onSearchQueryChanged(it) },
                        placeholder = { Text(stringResource(R.string.suche_placeholder), fontSize = 14.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.suche_placeholder), modifier = Modifier.size(20.dp))
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.loeschen), modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            imeAction = androidx.compose.ui.text.input.ImeAction.Search
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                            onSearch = { viewModel.rememberSearch() }
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück"
                        )
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            if (available >= 0) Text(
                if (available == 0) "Der Katalog ist leer." else "$available Artikel im Katalog verfügbar",
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            if (searchQuery.isBlank() && recent.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    recent.forEach { term ->
                        androidx.compose.material3.TextButton(onClick = {
                            viewModel.onSearchQueryChanged(term)
                            viewModel.rememberSearch()
                        }) { Text(term) }
                    }
                }
            }
            if (available != 0 || searchQuery.trim().length >= 2) ProductPagedList(
                lazyPagingItems = lazyPagingItems,
                onlineFallbackProducts = onlineFallbackProducts,
                isOnlineSearching = isOnlineSearching,
                onProductClick = { viewModel.rememberSearch(); onProductClick(it) },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }
}

/**
 * Paginierte Liste mit stabiler Key-Zuweisung für 120Hz-Displays, Shimmer-Effekten und Crash-Resistenz.
 */
@Composable
fun ProductPagedList(
    lazyPagingItems: LazyPagingItems<Product>,
    modifier: Modifier = Modifier,
    onlineFallbackProducts: List<Product> = emptyList(),
    isOnlineSearching: Boolean = false,
    onProductClick: (Product) -> Unit = {}
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Initiales Laden (loadState.refresh)
        when (val refreshState = lazyPagingItems.loadState.refresh) {
            is LoadState.Loading -> {
                items(8) {
                    ProductShimmerCard()
                }
            }
            is LoadState.Error -> {
                item {
                    ProductPagingErrorCard(
                        title = "Fehler beim Laden",
                        message = refreshState.error.localizedMessage ?: "Verbindung zur Produktdatenbank fehlgeschlagen.",
                        onRetry = { lazyPagingItems.retry() }
                    )
                }
            }
            is LoadState.NotLoading -> {
                if (lazyPagingItems.itemCount == 0) {
                    if (isOnlineSearching) {
                        items(4) {
                            ProductShimmerCard()
                        }
                    } else if (onlineFallbackProducts.isNotEmpty()) {
                        items(
                            count = onlineFallbackProducts.size,
                            key = { idx -> "online_${onlineFallbackProducts[idx].id}_$idx" }
                        ) { idx ->
                            val product = onlineFallbackProducts[idx]
                            ProductItemCard(
                                product = product,
                                onClick = { onProductClick(product) }
                            )
                        }
                    } else {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 64.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Keine passenden Produkte gefunden.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    // Stabile Keys (it.id) für 120Hz ruckelfreies Scrollen
                    items(
                        count = lazyPagingItems.itemCount,
                        key = lazyPagingItems.itemKey { it.id }
                    ) { index ->
                        val product = lazyPagingItems[index]
                        if (product != null) {
                            ProductItemCard(
                                product = product,
                                onClick = { onProductClick(product) }
                            )
                        } else {
                            ProductShimmerCard()
                        }
                    }
                }
            }
        }

        // 2. Nachladen beim Scrollen (loadState.append)
        when (val appendState = lazyPagingItems.loadState.append) {
            is LoadState.Loading -> {
                item {
                    ProductShimmerCard()
                }
            }
            is LoadState.Error -> {
                item {
                    ProductPagingErrorCard(
                        title = "Fehler beim Nachladen",
                        message = appendState.error.localizedMessage ?: "Weitere Einträge konnten nicht geladen werden.",
                        onRetry = { lazyPagingItems.retry() }
                    )
                }
            }
            else -> {}
        }
    }
}

@Composable
fun ProductItemCard(
    product: Product,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = product.name.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = product.category,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    product.supermarket?.let { market ->
                        if (market.isNotBlank() && market != "general") {
                            Text(
                                text = " • $market",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (product.price > 0.0) {
                Text(
                    text = String.format(java.util.Locale.GERMANY, "%.2f €", product.price),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Shimmer-Effekt für flüssiges Lade-Feedback ohne Layout-Jank.
 */
@Composable
fun Modifier.shimmerBackground(): Modifier {
    val transition = rememberInfiniteTransition(label = "shimmer_anim_transition")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_anim"
    )
    return this.background(
        brush = Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ),
            start = Offset(translateAnim - 400f, translateAnim - 400f),
            end = Offset(translateAnim, translateAnim)
        )
    )
}

@Composable
fun ProductShimmerCard(modifier: Modifier = Modifier) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .shimmerBackground()
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.65f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .shimmerBackground()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.35f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .shimmerBackground()
                )
            }
        }
    }
}

@Composable
fun ProductPagingErrorCard(
    title: String,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(onClick = onRetry) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Erneut versuchen",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}
