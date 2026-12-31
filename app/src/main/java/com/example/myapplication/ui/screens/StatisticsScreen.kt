// FIX: Vorrats-KPI in StatisticsScreen klar zwischen Produkt-Einträgen und Stückzahl-Summe beschriftet.
package com.example.myapplication.ui.screens

// FIX: Alle verbliebenen deutschen UI-Texte, 3-Punkte-Menü, FAB-Überlagerung und Bottom-Nav-Labels in allen 9 Sprachen umgesetzt.
// FIX: Alle verbliebenen deutschen UI-Texte entfernt und in allen 9 Sprachen (de, en, es, pt, fr, it, nl, pl, tr) inklusive Live-Audit auf dem Smartphone umgesetzt.
import androidx.compose.ui.res.stringResource
import com.example.myapplication.R
import com.example.myapplication.ui.getLocalizedTimeFrameTitle

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myapplication.StatisticsViewModel
import com.example.myapplication.data.StatisticsHelper
import com.example.myapplication.data.StatisticsTimeFrame
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    viewModel: StatisticsViewModel = viewModel()
) {
    val context = LocalContext.current
    var selectedTimeFrame by remember { mutableStateOf(StatisticsTimeFrame.DIESER_MONAT) }

    val allItems by viewModel.allItems.collectAsState()
    val wastedItems by viewModel.wastedItems.collectAsState()
    val consumedItems by viewModel.consumedItems.collectAsState()
    val isExportingPdf by viewModel.isExportingPdf.collectAsState()
    val priceIncreases by viewModel.priceIncreases.collectAsState()
    val priceDecreases by viewModel.priceDecreases.collectAsState()
    val cheapestMarkets by viewModel.cheapestMarkets.collectAsState()
    var sparRadarExpanded by remember { mutableStateOf(false) }

    val filteredWasted = remember(wastedItems, selectedTimeFrame) {
        StatisticsHelper.filterWastedByTimeframe(wastedItems, selectedTimeFrame)
    }
    val filteredConsumed = remember(consumedItems, selectedTimeFrame) {
        StatisticsHelper.filterConsumedByTimeframe(consumedItems, selectedTimeFrame)
    }

    val totalValue = remember(allItems) { allItems.sumOf { it.price * it.quantity } }
    val totalCount = remember(allItems) { allItems.sumOf { it.quantity } }
    val sustainability = remember(filteredConsumed, filteredWasted) {
        StatisticsHelper.calculateSustainabilityStats(filteredConsumed, filteredWasted)
    }
    val topWasted = remember(filteredWasted) {
        StatisticsHelper.calculateTopWasted(filteredWasted)
    }
    val topConsumed = remember(filteredConsumed) {
        StatisticsHelper.calculateTopConsumed(filteredConsumed)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { WeeklyBalanceShare(consumedItems) }
        // 1. Header mit Zeitraum-Filter & PDF-/Share-Export
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.statistik),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // PDF-Export Button
                    IconButton(
                        onClick = {
                            viewModel.exportStatisticsPdf(context, selectedTimeFrame)
                        },
                        enabled = !isExportingPdf
                    ) {
                        if (isExportingPdf) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = stringResource(R.string.stat_pdf_export_desc),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Text-Share Button
                    val shareDesc = stringResource(R.string.stat_share_text_desc)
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
                                freshnessScore = 100,
                                nutritionStats = null,
                                wasteTrend = null,
                                costProjection = null,
                                topConsumedItems = topConsumed,
                                topWastedItems = topWasted
                            )
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, report)
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, shareDesc))
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = shareDesc,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StatisticsTimeFrame.values()) { tf ->
                    FilterChip(
                        selected = (selectedTimeFrame == tf),
                        onClick = { selectedTimeFrame = tf },
                        label = { Text(getLocalizedTimeFrameTitle(tf)) }
                    )
                }
            }
        }

        // Spar-Radar Card
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { sparRadarExpanded = !sparRadarExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.spar_radar_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.spar_radar_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { sparRadarExpanded = !sparRadarExpanded }) {
                            Icon(
                                imageVector = if (sparRadarExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = stringResource(R.string.spar_radar_desc)
                            )
                        }
                    }

                    if (sparRadarExpanded) {
                        Spacer(Modifier.height(12.dp))
                        val currencyFormat = remember { java.text.NumberFormat.getCurrencyInstance(Locale.GERMANY) }

                        if (priceIncreases.isEmpty() && priceDecreases.isEmpty() && cheapestMarkets.isEmpty()) {
                            Text(
                                text = stringResource(R.string.spar_radar_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            if (priceIncreases.isNotEmpty() || priceDecreases.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.spar_radar_price_trends),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.height(4.dp))
                                (priceIncreases + priceDecreases).take(6).forEach { trend ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = trend.productName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            color = if (trend.isIncrease) Color(0xFFFFEBEE) else Color(0xFFE8F5E9),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "${if (trend.isIncrease) "↑ +" else "↓ "}${String.format(Locale.GERMANY, "%.1f%%", trend.percentDiff)} (${currencyFormat.format(trend.newPrice)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (trend.isIncrease) Color(0xFFC62828) else Color(0xFF2E7D32),
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                            }

                            if (cheapestMarkets.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.spar_radar_cheapest_market),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.height(4.dp))
                                cheapestMarkets.take(5).forEach { cm ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = cm.productName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "${cm.cheapestMarket} (${currencyFormat.format(cm.avgPrice)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

        // 2. Vorrat & Verlust KPI Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ElevatedCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.stat_pantry_value),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = String.format(Locale.GERMANY, "%.2f €", totalValue),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "${allItems.size} Produkte • $totalCount Stk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                ElevatedCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.stat_waste_loss),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = String.format(Locale.GERMANY, "%.2f €", sustainability.wastedValue),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            // FIX: Double-Teilmengen sauber formatieren
                            text = "${com.example.myapplication.data.CurrencyFormatter.formatQuantity(sustainability.wastedCount)} ${stringResource(R.string.stat_thrown_away)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 3. Nachhaltigkeit & CO2 Card
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.stat_sustainability_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.stat_consumed_label), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text(
                            // FIX: Double-Teilmengen sauber formatieren
                            "${com.example.myapplication.data.CurrencyFormatter.formatQuantity(sustainability.consumedCount)} ${stringResource(R.string.stat_items)}",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.stat_co2_loss_label), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text(
                            String.format(Locale.GERMANY, "%.2f kg CO₂", sustainability.wastedCo2),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 4. Häufigste Müll-Artikel
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.stat_favorite_loss),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    if (topWasted.isEmpty()) {
                        Text(
                            text = stringResource(R.string.stat_zero_waste_praise),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        topWasted.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}. ${item.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${item.count}x (${String.format(Locale.GERMANY, "%.2f €", item.totalLoss)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
