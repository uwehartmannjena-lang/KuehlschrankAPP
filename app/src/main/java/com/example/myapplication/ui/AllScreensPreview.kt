// FIX: Fehlende Material3-Imports/Build-Fehler in MainActivity.kt und SettingsScreen.kt behoben sowie zentrale AllScreensPreview.kt angelegt.
package com.example.myapplication.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.UiAppearanceConfig
import com.example.myapplication.ui.components.FridgeItemCard
import com.example.myapplication.ui.screens.UiDesignStudioLivePreviewCard

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun AllScreensPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "FridgeSave 🍏 - UI Vorschau",
                    style = MaterialTheme.typography.titleLarge
                )

                // 1. Live Studio Vorschau Karte
                UiDesignStudioLivePreviewCard(config = UiAppearanceConfig())

                Spacer(Modifier.height(8.dp))

                // 2. Beispiel Vorrat-Kachel (Hähnchenschnitzel)
                FridgeItemCard(
                    item = FridgeItem(
                        name = "2 XXL Hähnchenschnitzel",
                        quantity = 1.0,
                        unit = "Stk.",
                        category = "Fleisch",
                        price = 3.99,
                        expiryDate = System.currentTimeMillis() + 86400000L,
                        storageLocation = "Kühlschrank"
                    ),
                    isSelected = false,
                    isCompact = false,
                    cornerRadius = 16,
                    onDelete = {},
                    onEdit = {},
                    onConsume = {},
                    onWaste = {},
                    onToggleFav = {},
                    onLongClick = {}
                )

                // 3. Beispiel Vorrat-Kachel (Milch)
                FridgeItemCard(
                    item = FridgeItem(
                        name = "Bio-Vollmilch 1,5%",
                        quantity = 2.0,
                        unit = "Flaschen",
                        category = "Milchprodukte",
                        price = 1.49,
                        expiryDate = System.currentTimeMillis() + 3 * 86400000L,
                        storageLocation = "Kühlschrank"
                    ),
                    isSelected = false,
                    isCompact = false,
                    cornerRadius = 16,
                    onDelete = {},
                    onEdit = {},
                    onConsume = {},
                    onWaste = {},
                    onToggleFav = {},
                    onLongClick = {}
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun FridgeItemCardSamplePreview() {
    MaterialTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            FridgeItemCard(
                item = FridgeItem(
                    name = "2 XXL Hähnchenschnitzel",
                    quantity = 1.0,
                    unit = "Stk.",
                    category = "Fleisch",
                    price = 3.99,
                    expiryDate = System.currentTimeMillis() + 86400000L,
                    storageLocation = "Kühlschrank"
                ),
                isSelected = false,
                isCompact = false,
                cornerRadius = 16,
                onDelete = {},
                onEdit = {},
                onConsume = {},
                onWaste = {},
                onToggleFav = {},
                onLongClick = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun StudioLivePreviewCardSamplePreview() {
    MaterialTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            UiDesignStudioLivePreviewCard(config = UiAppearanceConfig())
        }
    }
}
