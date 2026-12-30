// FIX: Fortschrittsanzeige mit Live-Status ("Prüfe X von Y Artikeln...") beim Vorrats-Bereinigungs-Scan ergänzt.
// FIX: Vorschaugestützte Vorrats-Bereinigung (Tippfehler/Title-Case inkl. Feinwaschmittel, Eisbergsalat, Grauburgunder, strenger Fuzzy-Abgleich, verlustfreier Duplikat-Merge und UserLearnedCorrection-Speicherung) sowie Eingabe-Normalisierung ergänzt.
package com.example.myapplication.ui.cleanup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myapplication.CleanupApplySummary
import com.example.myapplication.CleanupConflictException
import com.example.myapplication.CleanupScanResult
import com.example.myapplication.CleanupSuggestionConfidence
import com.example.myapplication.InventoryCleanupHelper
import com.example.myapplication.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryCleanupDialog(
    onDismiss: () -> Unit,
    onCompleted: (CleanupApplySummary) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sameLocationOnly by remember { mutableStateOf(true) }
    var separateDifferentExpiry by remember { mutableStateOf(true) }
    var persistLearned by remember { mutableStateOf(true) }
    var isScanning by remember { mutableStateOf(true) }
    var isApplying by remember { mutableStateOf(false) }
    var scannedCount by remember { mutableIntStateOf(0) }
    var totalToScan by remember { mutableIntStateOf(0) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var scanGeneration by remember { mutableIntStateOf(0) }
    var scanResult by remember { mutableStateOf(CleanupScanResult(emptyList(), emptyList())) }

    val selectedRenameIds = remember { mutableStateMapOf<String, Boolean>() }
    val selectedMergeKeys = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(sameLocationOnly, separateDifferentExpiry, scanGeneration) {
        isScanning = true
        scanError = null
        scannedCount = 0
        totalToScan = 0
        scanResult = CleanupScanResult(emptyList(), emptyList())
        selectedRenameIds.clear()
        selectedMergeKeys.clear()
        try {
            val result = InventoryCleanupHelper.scanInventory(
                context = context,
                sameLocationOnly = sameLocationOnly,
                separateDifferentExpiry = separateDifferentExpiry,
                onProgress = { checked, total ->
                    scannedCount = checked
                    totalToScan = total
                }
            )
            scanResult = result
            selectedRenameIds.clear()
            result.renameSuggestions.forEach { s ->
                selectedRenameIds[s.itemId] = s.isExactOrKnownTypo
            }
            selectedMergeKeys.clear()
            result.duplicateGroups.forEach { g ->
                selectedMergeKeys[g.groupKey] = true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            android.util.Log.e("InventoryCleanupDialog", "Fehler beim Vorrats-Scan", e)
            scanError = "Der Vorrat konnte nicht vollständig geprüft werden."
        } finally {
            isScanning = false
        }
    }

    val chosenRenames = scanResult.renameSuggestions.filter { selectedRenameIds[it.itemId] == true }
    val chosenMerges = scanResult.duplicateGroups.filter { selectedMergeKeys[it.groupKey] == true }
    val totalSelected = chosenRenames.size + chosenMerges.size
    val dateFormatter = remember { SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN) }

    ModalBottomSheet(
        onDismissRequest = { if (!isApplying) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cleanup_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    enabled = !isApplying
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.email_guide_close))
                }
            }

            if (isScanning || isApplying) {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val statusLabel = when {
                        isApplying -> "Wende Bereinigung an…"
                        totalToScan > 0 -> "Prüfe $scannedCount von $totalToScan Artikeln…"
                        else -> "Analysiere Vorrat…"
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isScanning && totalToScan > 0) {
                        LinearProgressIndicator(
                            progress = { (scannedCount.toFloat() / totalToScan.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Filter-Schalter
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.cleanup_opt_same_location),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = sameLocationOnly,
                                onCheckedChange = {
                                    isScanning = true
                                    sameLocationOnly = it
                                },
                                enabled = !isApplying
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.cleanup_opt_separate_expiry),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = separateDifferentExpiry,
                                onCheckedChange = {
                                    isScanning = true
                                    separateDifferentExpiry = it
                                },
                                enabled = !isApplying
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.cleanup_opt_remember_typos),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = persistLearned,
                                onCheckedChange = { persistLearned = it },
                                enabled = !isApplying
                            )
                        }
                    }
                }

                scanError?.let { message ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
                            OutlinedButton(
                                onClick = {
                                    isScanning = true
                                    scanGeneration++
                                },
                                enabled = !isScanning && !isApplying
                            ) {
                                Text("Erneut prüfen")
                            }
                        }
                    }
                }

                if (!isScanning && scanError == null && scanResult.renameSuggestions.isEmpty() && scanResult.duplicateGroups.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.cleanup_nothing_found),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Bereich 1: Schreibweisen & Tippfehler
                if (scanResult.renameSuggestions.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.cleanup_sec_typos, scanResult.renameSuggestions.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    scanResult.renameSuggestions.forEach { suggestion ->
                        val checked = selectedRenameIds[suggestion.itemId] == true
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { selectedRenameIds[suggestion.itemId] = it },
                                    enabled = !isApplying
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${suggestion.originalName} → ${suggestion.suggestedName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val meta = if (suggestion.confidence == CleanupSuggestionConfidence.FUZZY) {
                                        "${suggestion.storageLocation} • ${stringResource(R.string.cleanup_fuzzy_hint)}"
                                    } else {
                                        suggestion.storageLocation
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Bereich 2: Doppelte Artikel zusammenführen
                if (scanResult.duplicateGroups.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.cleanup_sec_duplicates, scanResult.duplicateGroups.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    scanResult.duplicateGroups.forEach { group ->
                        val checked = selectedMergeKeys[group.groupKey] == true
                        val expLabel = group.earliestExpiryDate?.let { dateFormatter.format(Date(it)) } ?: "–"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { selectedMergeKeys[group.groupKey] = it },
                                    enabled = !isApplying
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${group.targetName} (${group.itemIds.size}× → ${group.mergedQuantity} ${group.unit})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${group.storageLocation} • MHD: $expLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isApplying,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.abbrechen))
                }
                Button(
                    onClick = {
                        if (!isScanning && !isApplying && scanError == null && totalSelected > 0) {
                            isApplying = true
                            coroutineScope.launch {
                                try {
                                    val summary = InventoryCleanupHelper.applyCleanup(
                                        context = context,
                                        selectedRenames = chosenRenames,
                                        selectedMerges = chosenMerges,
                                        persistLearnedCorrections = persistLearned
                                    )
                                    onCompleted(summary)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: CleanupConflictException) {
                                    scanError = "Der Vorrat oder die Produktauswahl hat sich verändert. Es wurde nichts zusammengeführt. Bitte erneut prüfen."
                                } catch (_: Exception) {
                                    scanError = "Die Bereinigung konnte nicht abgeschlossen werden. Bitte erneut prüfen."
                                } finally {
                                    isApplying = false
                                }
                            }
                        }
                    },
                    enabled = !isScanning && !isApplying && scanError == null && totalSelected > 0,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cleanup_apply_btn, totalSelected),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
