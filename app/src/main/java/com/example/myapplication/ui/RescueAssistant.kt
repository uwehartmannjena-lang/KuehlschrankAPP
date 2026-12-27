package com.example.myapplication.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.R
import com.example.myapplication.ReceiptImportSanitizer
import com.example.myapplication.data.*

// FIX: Zutaten lokal auswählen. Chefkoch erhält erst nach einem ausdrücklichen Tipp Daten.
internal fun rescueStock(inventory: List<FridgeItem>) = inventory.filter {
    !it.isDeleted && it.quantity > 0 && it.name.isNotBlank() &&
        !ReceiptImportSanitizer.isNonFood(it.name) && !ReceiptImportSanitizer.isPetFood(it.name)
}.sortedBy { it.expiryDate ?: Long.MAX_VALUE }

@Composable
internal fun SoonestInventory(inventory: List<FridgeItem>) {
    val context = LocalContext.current
    val urgent = remember(inventory) { rescueStock(inventory).filter { it.expiryDate != null }.take(5) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (urgent.isEmpty()) item { Text(stringResource(R.string.rescue_empty)) }
        items(urgent, key = { it.id }) { item ->
            ElevatedCard(onClick = { ChefkochHelper.openChefkoch(context, listOf(item.name)) }) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        item.expiryDate?.let { ExpiryLabel(it) }
                    }
                    Text(stringResource(R.string.fr_search), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

private data class Idea(val title: Int, val basics: List<String>)

@Composable
internal fun RescueAssistant(model: FridgeViewModel, inventory: List<FridgeItem>, close: () -> Unit) {
    val stock = remember(inventory) { rescueStock(inventory) }
    val shopping by model.allShoppingItems.collectAsState(initial = emptyList())
    var choice by remember { mutableStateOf(stock.filter {
        it.expiryDate?.let { date -> calculateDaysRemaining(date) in 0..5 } == true
    }.map { it.id }.toSet()) }
    var step by remember { mutableIntStateOf(0) }
    var ideaIndex by remember { mutableIntStateOf(0) }
    var extras by remember { mutableStateOf(emptySet<String>()) }
    val selected = stock.filter { it.id in choice }
    val ideas = listOf(
        Idea(R.string.rescue_pan, listOf("Öl", "Zwiebel", "Pfeffer")),
        Idea(R.string.rescue_soup, listOf("Gemüsebrühe", "Knoblauch", "Kartoffeln")),
        Idea(R.string.rescue_bowl, listOf("Joghurt", "Haferflocken", "Honig"))
    )
    fun available(name: String) = stock.firstOrNull { it.name.contains(name, ignoreCase = true) }
    val missing = ideas[ideaIndex].basics.filter { basic ->
        available(basic) == null && shopping.none { !it.isChecked && it.name.contains(basic, true) }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.rescue_step, step + 1)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Text(stringResource(when (step) {
                    0 -> R.string.rescue_select
                    1 -> R.string.rescue_combine
                    else -> R.string.rescue_extras
                })) }
                if (step == 0) {
                    if (stock.isEmpty()) item { Text(stringResource(R.string.rescue_empty)) }
                    items(stock, key = { it.id }) { food ->
                        val checked = food.id in choice
                        Row(Modifier.fillMaxWidth().toggleable(checked) {
                            choice = if (it) choice + food.id else choice - food.id
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked, null)
                            Column(Modifier.weight(1f).padding(8.dp)) {
                                Text(food.name)
                                food.expiryDate?.let { ExpiryLabel(it) }
                            }
                        }
                    }
                } else if (step == 1) {
                    items(ideas.size) { index ->
                        val idea = ideas[index]
                        val ingredients = (selected + idea.basics.mapNotNull { available(it) }).distinctBy { it.id }
                        Row(Modifier.fillMaxWidth().toggleable(index == ideaIndex) { ideaIndex = index },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(index == ideaIndex, null)
                            Column(Modifier.weight(1f).padding(8.dp)) {
                                Text(stringResource(idea.title), style = MaterialTheme.typography.titleSmall)
                                Text(ingredients.joinToString { it.name }, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                } else {
                    item { Text(stringResource(ideas[ideaIndex].title)) }
                    if (missing.isEmpty()) item { Text(stringResource(R.string.rescue_ready)) }
                    items(missing) { name ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(name in extras) {
                            extras = if (it) extras + name else extras - name
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(name in extras, null)
                            Text(name, Modifier.padding(start = 10.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = selected.isNotEmpty(), onClick = {
                if (step < 2) {
                    if (step == 1) extras = missing.toSet()
                    step++
                } else {
                    missing.filter { it in extras }.forEach { model.addToShoppingList(ShoppingItem(name = it)) }
                    close()
                }
            }) { Text(stringResource(when {
                step < 2 -> R.string.rescue_next
                missing.none { it in extras } -> R.string.email_guide_close
                else -> R.string.fr_shopping
            })) }
        },
        dismissButton = {
            TextButton(onClick = { if (step == 0) close() else step-- }) {
                Text(stringResource(if (step == 0) R.string.abbrechen else R.string.zurueck))
            }
        }
    )
}
