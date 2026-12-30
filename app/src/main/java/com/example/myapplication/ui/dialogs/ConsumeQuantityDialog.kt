package com.example.myapplication.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.R
import com.example.myapplication.data.CurrencyFormatter.formatQuantity
import com.example.myapplication.data.FridgeItem

@Composable
fun ConsumeQuantityDialog(
    item: FridgeItem,
    onDismiss: () -> Unit,
    onConfirm: (consumedAmount: Double) -> Unit
) {
    val step = remember(item.unit) {
        val u = item.unit.lowercase().trim()
        if (u == "g" || u == "ml") 50.0 else 0.5
    }

    val initialAmount = remember(item.quantity) {
        if (item.quantity < 1.0) item.quantity else 1.0
    }

    var amountText by remember { mutableStateOf(formatQuantity(initialAmount)) }

    val parsedAmount: Double? = remember(amountText) {
        amountText.replace(',', '.').toDoubleOrNull()?.let {
            kotlin.math.round(it * 100.0) / 100.0
        }
    }

    val isValid = parsedAmount != null && parsedAmount > 0.0 && parsedAmount <= (item.quantity + 0.0001)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.consume_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${item.name} (${stringResource(R.string.consume_dialog_available, formatQuantity(item.quantity), item.unit)})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = {
                            val current = parsedAmount ?: initialAmount
                            val next = (current - step).coerceAtLeast(0.1)
                            val rounded = kotlin.math.round(next * 100.0) / 100.0
                            amountText = formatQuantity(rounded)
                        },
                        enabled = (parsedAmount ?: 0.0) > 0.1
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Weniger")
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = LocalTextStyle.current.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    )

                    IconButton(
                        onClick = {
                            val current = parsedAmount ?: initialAmount
                            val next = (current + step).coerceAtMost(item.quantity)
                            val rounded = kotlin.math.round(next * 100.0) / 100.0
                            amountText = formatQuantity(rounded)
                        },
                        enabled = (parsedAmount ?: 0.0) < item.quantity
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Mehr")
                    }
                }

                val halfQty = remember(item.quantity) {
                    kotlin.math.round((item.quantity / 2.0) * 100.0) / 100.0
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (0.5 <= item.quantity) {
                        OutlinedButton(
                            onClick = { amountText = formatQuantity(0.5) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("0,5", fontSize = 11.sp, maxLines = 1)
                        }
                    }

                    if (1.0 <= item.quantity) {
                        OutlinedButton(
                            onClick = { amountText = formatQuantity(1.0) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("1", fontSize = 11.sp, maxLines = 1)
                        }
                    }

                    if (halfQty > 0.0 && halfQty < item.quantity && halfQty != 0.5 && halfQty != 1.0) {
                        OutlinedButton(
                            onClick = { amountText = formatQuantity(halfQty) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.consume_quick_half), fontSize = 11.sp, maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = { amountText = formatQuantity(item.quantity) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.consume_quick_all), fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    parsedAmount?.let { onConfirm(it) }
                },
                enabled = isValid
            ) {
                val qtyFormatted = parsedAmount?.let { formatQuantity(it) } ?: amountText
                Text(stringResource(R.string.consume_dialog_confirm, qtyFormatted))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.abbrechen))
            }
        }
    )
}
