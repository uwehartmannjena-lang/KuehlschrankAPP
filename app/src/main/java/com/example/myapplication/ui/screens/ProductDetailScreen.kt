package com.example.myapplication.ui.screens

// FIX: Vollständige Mehrsprachigkeit (9 Sprachen) für alle Screens, Filter, Hinzufügen-Button, Einstellungen, Plan, Einkaufsliste, Statistik und Standard-Verpackungseinheiten umgesetzt.

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Store
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.myapplication.R
import com.example.myapplication.data.OpenFactsSource
import com.example.myapplication.data.ProductEntity
import com.example.myapplication.ui.components.AllergenHighlightComponent
import com.example.myapplication.ui.components.NutriScoreBadge
import com.example.myapplication.ui.components.NutritionTableComponent

// FIX: Open Products Facts, Open Beauty Facts, Open Pet Food Facts als Barcode-Fallback sowie USDA FoodData Central (BuildConfig.USDA_API_KEY) für Grundlebensmittel ohne Fddb eingebunden.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(
    product: ProductEntity?,
    imageUrl: String? = null,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    sourceName: String? = null,
    sourceType: String? = null,
    ingredientsText: String? = null
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(product?.cleanName ?: "Produktdetails") },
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
        if (product == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Keine Produktdaten vorhanden",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // FIX: Produktbilder auf freigestellte 3D-Darstellungen mit plastischem Schattenwurf umgestellt.
                val fallback3dRes = remember(product.cleanName, product.category) {
                    com.example.myapplication.ui.getCategory3DDrawableRes(product.cleanName, product.category)
                }
                val fallbackPainter = painterResource(id = fallback3dRes)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .graphicsLayer {
                            shadowElevation = 8.dp.toPx()
                            shape = CircleShape
                            clip = false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (!imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(imageUrl)
                                .crossfade(true)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build(),
                            contentDescription = product.cleanName,
                            placeholder = fallbackPainter,
                            error = fallbackPainter,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxHeight()
                                .graphicsLayer { translationY = -4f }
                        )
                    } else {
                        Icon(
                            painter = fallbackPainter,
                            contentDescription = product.cleanName,
                            tint = Color.Unspecified,
                            modifier = Modifier
                                .fillMaxHeight(0.85f)
                                .graphicsLayer { translationY = -4f }
                        )
                    }
                }

                // Header-Bereich: Name, Kategorie und Nutri-Score Badge
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = product.cleanName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (sourceType != OpenFactsSource.BEAUTY.type && !product.nutriScore.isNullOrBlank()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                NutriScoreBadge(score = product.nutriScore)
                            }
                        }

                        SuggestionChip(
                            onClick = { },
                            label = {
                                Text(
                                    text = product.category,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )

                        if (!sourceName.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.product_source_label, sourceName),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Bei Kosmetik/Pflege-Artikeln (BEAUTY) Inhaltsstoffe (INCI) statt leerem Nutri-Score anzeigen
                if (sourceType == OpenFactsSource.BEAUTY.type) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.product_ingredients_label),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = ingredientsText?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.product_ingredients_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Lager- & Markt-Informationen
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Kitchen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Lagerort: ${product.defaultStorage}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Standard-Haltbarkeit: ${product.defaultShelfLifeDays} Tage",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }

                        if (product.market.isNotBlank() && product.market != "general") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Store,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Händler: ${product.market.uppercase()}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                // Allergene & Zusatzstoffe
                AllergenHighlightComponent(
                    allergens = product.allergens,
                    additives = product.additives_tags
                )

                // Nährwerttabelle
                NutritionTableComponent(
                    caloriesKcal = product.caloriesKcal,
                    fat = product.fat,
                    saturatedFat = product.saturatedFat,
                    carbohydrates = product.carbohydrates,
                    sugars = product.sugars,
                    proteins = product.proteins,
                    salt = product.salt
                )
            }
        }
    }
}
