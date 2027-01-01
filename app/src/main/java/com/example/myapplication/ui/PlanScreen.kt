// FIX: Lokalisierte Anzeige, bestehende Datenwerte beibehalten.
// FIX: Wochenplan-Buttons (Gekocht/Rezept) und Reste-Roulette einzeilig ohne Abschneiden gestaltet, Bottom-Padding für Heute-Tab erhöht und Sub-Tab-Callback für FAB-Steuerung ergänzt.
package com.example.myapplication.ui

// FIX: Alle verbliebenen deutschen UI-Texte entfernt und in allen 9 Sprachen (de, en, es, pt, fr, it, nl, pl, tr) inklusive Live-Audit auf dem Smartphone umgesetzt.
// FIX: Vollständige Mehrsprachigkeit (9 Sprachen) für alle Screens, Filter, Hinzufügen-Button, Einstellungen, Plan, Einkaufsliste, Statistik und Standard-Verpackungseinheiten umgesetzt.
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.example.myapplication.R

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.myapplication.RescuePlanDay
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.FridgeViewModel
import com.example.myapplication.MealPlanViewModel
import com.example.myapplication.data.ChefkochHelper
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.MealPlan
import com.example.myapplication.data.SeasonHelper
import com.example.myapplication.data.ShoppingItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun PlanScreen(
    viewModel: FridgeViewModel,
    plans: List<MealPlan>,
    inventory: List<FridgeItem>,
    mealPlanViewModel: MealPlanViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    onSelectedSubTabChanged: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedTab) {
        onSelectedSubTabChanged(selectedTab)
    }

    // Filter expiring / overdue items sorted by urgency (<= 3 Tage oder abgelaufen)
    val expiringItems = remember(inventory) {
        val now = System.currentTimeMillis()
        inventory
            .filter { item ->
                item.expiryDate?.let { exp ->
                    // FIX: MHD-Berechnung auf lokale Kalendertage vereinheitlicht
                    val daysLeft = com.example.myapplication.data.ExpiryCalendar.daysRemaining(exp, now)
                    daysLeft <= 3
                } ?: false
            }
            .sortedBy { it.expiryDate }
    }

    val topExpiring = remember(expiringItems) { expiringItems.take(2) }

    var showCookedDialog by remember { mutableStateOf<MealPlan?>(null) }
    var showAddMissingDialog by remember { mutableStateOf<String?>(null) }
    var showRouletteDialog by remember { mutableStateOf(false) }
    var showPlanMealDialog by remember { mutableStateOf(false) }
    var rouletteIngredients by remember { mutableStateOf<List<FridgeItem>>(emptyList()) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Navigation Tabs
        // FIX: Zusätzliche Planerziele bleiben auch bei großer Schrift erreichbar.
        var assistant by remember { mutableStateOf(false) }
        if (assistant) RescueAssistant(viewModel, inventory) { assistant = false }
        ScrollableTabRow(
            edgePadding = 4.dp,
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(stringResource(R.string.plan_heute), fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Outlined.Today, contentDescription = null, modifier = Modifier.size(20.dp)) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(stringResource(R.string.plan_woche), fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(20.dp)) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text(stringResource(R.string.plan_reste), fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Outlined.Restaurant, contentDescription = null, modifier = Modifier.size(20.dp)) }
            )
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 },
                text = { Text(stringResource(R.string.rescue_soon)) },
                icon = { Icon(Icons.Outlined.Eco, null, Modifier.size(20.dp)) })
        }
        androidx.compose.material3.FilledTonalButton(
            onClick = { assistant = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
        ) { Text(stringResource(R.string.rescue_wizard)) }

        Spacer(Modifier.height(8.dp))

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(150))
            },
            label = "plan_tab_transition"
        ) { tab ->
            when (tab) {
                3 -> SoonestInventory(inventory)
                0 -> TodayPlanTab(
                    viewModel = viewModel,
                    mealPlanViewModel = mealPlanViewModel,
                    plans = plans,
                    topExpiring = topExpiring,
                    onCooked = { showCookedDialog = it },
                    onAddMissing = { showAddMissingDialog = it },
                    onOpenPlanDialog = { showPlanMealDialog = true },
                    onTriggerRoulette = {
                        // FIX: Roulette-Dialog mit zufälligen Vorräten öffnen
                        if (inventory.isNotEmpty()) {
                            rouletteIngredients = inventory.shuffled().take(3)
                            showRouletteDialog = true
                        } else {
                            Toast.makeText(context, context.getString(R.string.fr_empty), Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                1 -> WeeklyPlanTab(
                    viewModel = viewModel,
                    plans = plans,
                    onCooked = { showCookedDialog = it },
                    onAddMissing = { showAddMissingDialog = it }
                )
                2 -> ChefkochLeftoversTab(
                    viewModel = viewModel,
                    inventory = inventory,
                    onTriggerRoulette = {
                        // FIX: Roulette-Dialog mit zufälligen Vorräten öffnen
                        if (inventory.isNotEmpty()) {
                            rouletteIngredients = inventory.shuffled().take(3)
                            showRouletteDialog = true
                        } else {
                            Toast.makeText(context, context.getString(R.string.fr_empty), Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }

    // Dialog 1: Gekocht & Abbuchen
    showCookedDialog?.let { plan ->
        CookedDeductDialog(
            plan = plan,
            inventory = inventory,
            onDismiss = { showCookedDialog = null },
            onConfirmDeduct = { itemsToDeduct ->
                itemsToDeduct.forEach { item ->
                    viewModel.consumeItem(item)
                }
                viewModel.deleteMealPlan(plan.id)
                Toast.makeText(context, context.getString(R.string.fr_cooked, plan.recipeTitle), Toast.LENGTH_SHORT).show()
                showCookedDialog = null
            }
        )
    }

    // Dialog 2: Fehlende Zutaten zur Einkaufsliste
    showAddMissingDialog?.let { recipeTitle ->
        AddMissingIngredientsDialog(
            recipeTitle = recipeTitle,
            onDismiss = { showAddMissingDialog = null },
            onAdd = { ingredientName ->
                viewModel.addToShoppingList(ShoppingItem(name = ingredientName, quantity = 1, isChecked = false))
                Toast.makeText(context, context.getString(R.string.fr_added, ingredientName), Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Dialog 3: Reste-Roulette Popup
    if (showRouletteDialog) {
        AlertDialog(
            onDismissRequest = { showRouletteDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Casino, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.fr_roulette), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text(stringResource(R.string.fr_random), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    rouletteIngredients.forEach { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            val color = getItemUrgencyColor(item.expiryDate)
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("${item.name} (${item.quantity} ${item.unit})", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    ChefkochHelper.openChefkoch(context, rouletteIngredients.map { it.name })
                    showRouletteDialog = false
                }) {
                    Icon(Icons.Default.Restaurant, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.fr_search))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    val recipeTitle = context.getString(R.string.fr_pan, rouletteIngredients.joinToString(", ") { it.name })
                    viewModel.addMealPlan(MealPlan(date = System.currentTimeMillis(), recipeTitle = recipeTitle))
                    Toast.makeText(context, context.getString(R.string.fr_planned), Toast.LENGTH_SHORT).show()
                    showRouletteDialog = false
                }) {
                    Text(stringResource(R.string.fr_today))
                }
            }
        )
    }

    if (showPlanMealDialog) {
        PlanMealDialog(
            onDismiss = { showPlanMealDialog = false },
            onPlanMeal = { title, dateMillis, mealType, missingIngredients ->
                mealPlanViewModel.addMealPlan(
                    recipeTitle = title,
                    date = dateMillis,
                    mealType = mealType,
                    missingIngredients = missingIngredients,
                    onComplete = {
                        Toast.makeText(context, context.getString(R.string.fr_scheduled, title), Toast.LENGTH_SHORT).show()
                    }
                )
                showPlanMealDialog = false
            }
        )
    }
}

@Composable
fun TodayPlanTab(
    viewModel: FridgeViewModel,
    mealPlanViewModel: MealPlanViewModel? = null,
    plans: List<MealPlan>,
    topExpiring: List<FridgeItem>,
    onCooked: (MealPlan) -> Unit,
    onAddMissing: (String) -> Unit,
    onOpenPlanDialog: () -> Unit = {},
    onTriggerRoulette: () -> Unit
) {
    val context = LocalContext.current
    val todayPlans = remember(plans) {
        val calToday = Calendar.getInstance()
        val todayYear = calToday.get(Calendar.YEAR)
        val todayDay = calToday.get(Calendar.DAY_OF_YEAR)
        plans.filter { plan ->
            val calPlan = Calendar.getInstance().apply { timeInMillis = plan.date }
            calPlan.get(Calendar.YEAR) == todayYear && calPlan.get(Calendar.DAY_OF_YEAR) == todayDay
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 168.dp)
    ) {
        // 3-Tage-MHD-Rettungsplan Card
        item {
            val rescueDays by viewModel.rescuePlanDays.collectAsState()
            var rescueExpanded by remember { mutableStateOf(false) }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { rescueExpanded = !rescueExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Outlined.Eco,
                                contentDescription = stringResource(R.string.rescue_plan_desc),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.rescue_plan_title),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.rescue_plan_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { rescueExpanded = !rescueExpanded }) {
                            Icon(
                                imageVector = if (rescueExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = stringResource(R.string.rescue_plan_desc)
                            )
                        }
                    }

                    if (rescueExpanded) {
                        Spacer(Modifier.height(12.dp))
                        if (rescueDays.isEmpty()) {
                            Text(
                                text = stringResource(R.string.rescue_plan_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            rescueDays.forEach { day ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFE53935))
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.rescue_plan_day, day.dayNumber, day.title),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    ChefkochHelper.openChefkoch(context, day.items.map { it.name })
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Outlined.Search, null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.rescue_plan_search_recipe), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Button(
                                                onClick = {
                                                    viewModel.addMissingIngredientsForRescue(day, context)
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Outlined.AddShoppingCart, null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.rescue_plan_add_missing), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // MHD Retter Menü Prominente Karte
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = if (topExpiring.isNotEmpty()) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            null,
                            tint = if (topExpiring.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.plan_mhd_saver_menu),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (topExpiring.isNotEmpty()) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    if (topExpiring.isNotEmpty()) {
                        Text(
                            stringResource(R.string.plan_mhd_saver_desc, topExpiring.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )

                        Spacer(Modifier.height(8.dp))

                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            topExpiring.forEach { item ->
                                val color = getItemUrgencyColor(item.expiryDate)
                                val displayName = if (item.name.isNotBlank()) item.name else stringResource(R.string.fr_unknown)
                                FilterChip(
                                    selected = true,
                                    onClick = {},
                                    label = { Text(displayName, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = color.copy(alpha = 0.2f),
                                        selectedLabelColor = Color.Black
                                    )
                                )
                            }
                        }
                    } else {
                        Text(
                            stringResource(R.string.fr_fresh),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = {
                            if (mealPlanViewModel != null) {
                                mealPlanViewModel.openMhdRetter(context, topExpiring)
                            } else {
                                ChefkochHelper.openChefkoch(context, topExpiring.map { it.name })
                            }
                        },
                        enabled = topExpiring.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            disabledContainerColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Restaurant, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.plan_show_chefkoch_recipes))
                    }
                }
            }
        }

        // Action Row: Roulette Button & Manual Add
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onTriggerRoulette,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Casino, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.plan_what_to_cook),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onOpenPlanDialog,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.plan_meal_dialog_title),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item {
            Text(
                stringResource(R.string.plan_todays_meals),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (todayPlans.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.plan_no_meals_today), color = Color.Gray)
                    }
                }
            }
        } else {
            items(todayPlans, key = { it.id }) { plan ->
                MealPlanCard(
                    plan = plan,
                    viewModel = viewModel,
                    onCooked = { onCooked(plan) },
                    onAddMissing = { onAddMissing(plan.recipeTitle) }
                )
            }
        }
    }
}

@Composable
fun WeeklyPlanTab(
    viewModel: FridgeViewModel,
    plans: List<MealPlan>,
    onCooked: (MealPlan) -> Unit,
    onAddMissing: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.fr_week), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }

        if (plans.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.fr_none), color = Color.Gray)
                }
            }
        } else {
            items(plans.sortedBy { it.date }, key = { it.id }) { plan ->
                MealPlanCard(
                    plan = plan,
                    viewModel = viewModel,
                    onCooked = { onCooked(plan) },
                    onAddMissing = { onAddMissing(plan.recipeTitle) }
                )
            }
        }
    }
}

@Composable
fun ChefkochLeftoversTab(
    viewModel: FridgeViewModel,
    inventory: List<FridgeItem>,
    onTriggerRoulette: () -> Unit
) {
    val context = LocalContext.current
    var selectedIngredients by remember { mutableStateOf(setOf<String>()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Restaurant, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.fr_leftovers), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.fr_choose), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                ChefkochHelper.openChefkoch(context, selectedIngredients.toList())
                            },
                            enabled = selectedIngredients.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Search, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Chefkoch (${selectedIngredients.size})",
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onTriggerRoulette,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Casino, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.fr_roulette),
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item {
            val seasonal = SeasonHelper.getCurrentSeasonalProduce()
            if (seasonal.isNotEmpty()) {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Eco, contentDescription = stringResource(R.string.fr_season), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.fr_local), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(seasonal.joinToString(" • "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }

        item {
            Text(stringResource(R.string.fr_select), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }

        items(inventory, key = { it.id }) { item ->
            val isSelected = selectedIngredients.contains(item.name)
            val urgencyColor = getItemUrgencyColor(item.expiryDate)

            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        selectedIngredients = if (isSelected) selectedIngredients - item.name else selectedIngredients + item.name
                    },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                )
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = {
                            selectedIngredients = if (it) selectedIngredients + item.name else selectedIngredients - item.name
                        }
                    )
                    Spacer(Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(urgencyColor)
                    )

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.Bold)
                        Text("${item.quantity} ${getLocalizedUnit(item.unit)} • ${item.category}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
fun MealPlanCard(
    plan: MealPlan,
    viewModel: FridgeViewModel,
    onCooked: () -> Unit,
    onAddMissing: () -> Unit
) {
    val context = LocalContext.current
    val dateStr = remember(plan.date, Locale.getDefault()) { SimpleDateFormat("EEEE, dd.MM.yyyy", Locale.getDefault()).format(Date(plan.date)) }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(dateStr, fontWeight = FontWeight.Bold, color = viewModel.themeColor.value, style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = { viewModel.deleteMealPlan(plan.id) }) {
                    Icon(Icons.Default.Delete, stringResource(R.string.loeschen), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                }
            }

            Text(plan.recipeTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onCooked,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Check, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.plan_gekocht),
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { 
                        if (plan.recipeTitle == "Neues Gericht") {
                            ChefkochHelper.openChefkoch(context, emptyList())
                        } else {
                            ChefkochHelper.openChefkochUrl(context, plan.recipeTitle)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.MenuBook, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.plan_rezept),
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onAddMissing,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.Outlined.AddShoppingCart, stringResource(R.string.shortcut_shopping_short), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun CookedDeductDialog(
    plan: MealPlan,
    inventory: List<FridgeItem>,
    onDismiss: () -> Unit,
    onConfirmDeduct: (List<FridgeItem>) -> Unit
) {
    // FIX: Artikel im Rezepttitel vorauswählen oder standardmäßig alle Vorräte für den Abbau aktivieren
    var selectedItemIds by remember(plan, inventory) {
        // FIX: Locale.ROOT für interne Vergleiche beim Rezept-Zutaten-Abgleich
        val words = plan.recipeTitle.lowercase(Locale.ROOT).split(Regex("""[\s,.-]+""")).filter { it.length >= 3 }
        val matches = inventory.filter { item ->
            val itemNameLower = item.name.lowercase(Locale.ROOT)
            words.any { word -> itemNameLower.contains(word) } || plan.recipeTitle.contains(item.name, ignoreCase = true)
        }.map { it.id }.toSet()
        mutableStateOf(if (matches.isNotEmpty()) matches else inventory.map { it.id }.toSet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.plan_meal_cooked), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(stringResource(R.string.fr_used, plan.recipeTitle), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                    items(inventory, key = { it.id }) { item ->
                        val isChecked = selectedItemIds.contains(item.id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedItemIds = if (isChecked) selectedItemIds - item.id else selectedItemIds + item.id
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(checked = isChecked, onCheckedChange = {
                                selectedItemIds = if (it) selectedItemIds + item.id else selectedItemIds - item.id
                            })
                            Spacer(Modifier.width(8.dp))
                            Text("${item.name} (${item.quantity} ${item.unit})")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                shape = RoundedCornerShape(12.dp),
                onClick = {
                    val selected = inventory.filter { selectedItemIds.contains(it.id) }
                    onConfirmDeduct(selected)
                }
            ) {
                Text(stringResource(R.string.fr_deduct))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.abbrechen)) }
        }
    )
}

@Composable
fun AddMissingIngredientsDialog(
    recipeTitle: String,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit
) {
    var ingredientName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fr_missing)) },
        text = {
            Column {
                Text(stringResource(R.string.fr_add_missing, recipeTitle))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ingredientName,
                    onValueChange = { ingredientName = it },
                    label = { Text(stringResource(R.string.fr_ingredient)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (ingredientName.isNotBlank()) {
                    onAdd(ingredientName.trim())
                    ingredientName = ""
                }
            }) { Text(stringResource(R.string.fr_shopping)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.email_guide_close)) }
        }
    )
}

fun getItemUrgencyColor(expiryDate: Long?): Color {
    if (expiryDate == null) return Color.Gray
    // FIX: MHD-Dringlichkeit auf lokale Kalendertage vereinheitlicht (MHD == heute nicht als überfällig markieren)
    val daysLeft = com.example.myapplication.data.ExpiryCalendar.daysRemaining(expiryDate)
    return when {
        daysLeft < 0 -> Color(0xFFD32F2F) // Overdue RED
        daysLeft <= 3 -> Color(0xFFFF9800) // Expiring soon ORANGE
        else -> Color(0xFF388E3C) // OK GREEN
    }
}

@Composable
fun PlanMealDialog(
    onDismiss: () -> Unit,
    onPlanMeal: (title: String, dateMillis: Long, mealType: String, missingIngredients: String) -> Unit
) {
    var mealTitle by remember { mutableStateOf("") }
    var missingIngredients by remember { mutableStateOf("") }
    val dinner = stringResource(R.string.meal_dinner)
    var selectedMealType by remember(dinner) { mutableStateOf(dinner) }

    val labelHeute = stringResource(R.string.plan_heute)
    val labelMorgen = stringResource(R.string.plan_morgen)
    val days = remember(labelHeute, labelMorgen) {
        val list = mutableListOf<Pair<String, Long>>()
        val sdf = SimpleDateFormat("EEE, dd.MM.", Locale.getDefault())
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        for (i in 0..6) {
            val label = when (i) {
                0 -> labelHeute
                1 -> labelMorgen
                else -> sdf.format(cal.time)
            }
            list.add(Pair(label, cal.timeInMillis))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        list
    }
    var selectedDayIndex by remember { mutableStateOf(0) }
    val mealTypes = listOf(
        stringResource(R.string.meal_breakfast),
        stringResource(R.string.meal_lunch),
        stringResource(R.string.meal_dinner),
        stringResource(R.string.meal_snack)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.RestaurantMenu, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.plan_meal_dialog_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = mealTitle,
                    onValueChange = { mealTitle = it },
                    label = { Text(stringResource(R.string.fr_dish)) },
                    placeholder = { Text(stringResource(R.string.fr_example)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(stringResource(R.string.fr_day), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    days.forEachIndexed { index, pair ->
                        FilterChip(
                            selected = selectedDayIndex == index,
                            onClick = { selectedDayIndex = index },
                            label = { Text(pair.first, fontSize = 12.sp) }
                        )
                    }
                }

                Text(stringResource(R.string.fr_type), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    mealTypes.forEach { type ->
                        FilterChip(
                            selected = selectedMealType == type,
                            onClick = { selectedMealType = type },
                            label = { Text(type, fontSize = 12.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = missingIngredients,
                    onValueChange = { missingIngredients = it },
                    label = { Text(stringResource(R.string.fr_optional)) },
                    placeholder = { Text(stringResource(R.string.fr_examples)) },
                    supportingText = { Text(stringResource(R.string.plan_auto_shopping_note)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (mealTitle.isNotBlank()) {
                        val selectedDateMillis = days[selectedDayIndex].second
                        onPlanMeal(mealTitle.trim(), selectedDateMillis, selectedMealType, missingIngredients.trim())
                    }
                },
                enabled = mealTitle.isNotBlank()
            ) {
                Text(stringResource(R.string.plan_btn_plan))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.abbrechen))
            }
        }
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun PlanScreenPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val context = LocalContext.current
            val db = remember {
                com.example.myapplication.data.AppDatabase.getDatabase(context)
            }
            val viewModel = remember {
                FridgeViewModel(db.fridgeItemDao(), context)
            }
            val samplePlans = listOf(
                MealPlan(id = "1", date = System.currentTimeMillis(), recipeTitle = "Spaghetti Bolognese", mealType = "Abendessen"),
                MealPlan(id = "2", date = System.currentTimeMillis() + 86400000L, recipeTitle = "Gemüse-Curry mit Reis", mealType = "Mittagessen")
            )
            val sampleInventory = listOf(
                FridgeItem(id = "1", name = "Bio-Vollmilch", quantity = 1.0, unit = "Flasche", category = "Milchprodukte", expiryDate = System.currentTimeMillis() + 86400000L),
                FridgeItem(id = "2", name = "Hähnchenschnitzel", quantity = 2.0, unit = "Stk.", category = "Fleisch", expiryDate = System.currentTimeMillis() - 86400000L)
            )
            PlanScreen(
                viewModel = viewModel,
                plans = samplePlans,
                inventory = sampleInventory
            )
        }
    }
}

