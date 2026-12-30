package com.example.myapplication

import com.example.myapplication.data.FridgeItem
import org.junit.Assert.*
import org.junit.Test

class InventoryCleanupHelperTest {

    @Test
    fun testLearnedRenameVsTypoSelectionFlag() {
        // Echter Tippfehler: "Feinwaschmitel" -> "Feinwaschmittel" (hohe Ähnlichkeit) soll isExactOrKnownTypo = true sein (vorab angehakt)
        val typoNormalized = InventoryCleanupHelper.normalizeInventoryName("Feinwaschmitel")
        assertEquals("Feinwaschmittel", typoNormalized)

        // Gelernte Umbenennung (UserLearnedCorrection): "Lovelies" -> "Testmilch" (geringe Ähnlichkeit)
        val learnedMap = mapOf("lovelies" to "Testmilch")
        val learnedNormalized = InventoryCleanupHelper.normalizeInventoryName("Lovelies", learnedMap)
        assertEquals("Testmilch", learnedNormalized)

        // Wenn learnedHit vorliegt, prüfen wir, ob die Ähnlichkeit gering ist (Levenshtein / Similarity < 0.8)
        val original = "Lovelies"
        val corrected = "Testmilch"
        val maxLen = maxOf(original.length, corrected.length)
        val dist = InventoryCleanupHelper.levenshteinDistance(original.lowercase(), corrected.lowercase())
        val similarity = 1.0 - (dist.toDouble() / maxLen.toDouble())
        assertTrue("Geringe Ähnlichkeit bei gelernten Umbenennungen", similarity < 0.8)
    }

    @Test
    fun testDuplicateGroupsHouseholdAndBarcodeProtection() {
        val item1 = FridgeItem(
            id = "1",
            name = "Milch",
            unit = "l",
            storageLocation = "Kühlschrank",
            quantity = 1.0,
            householdId = "house_a",
            barcode = "123456"
        )
        val item2 = FridgeItem(
            id = "2",
            name = "Milch",
            unit = "l",
            storageLocation = "Kühlschrank",
            quantity = 1.0,
            householdId = "house_b", // Verschiedener Haushalt
            barcode = "123456"
        )
        val item3 = FridgeItem(
            id = "3",
            name = "Milch",
            unit = "l",
            storageLocation = "Kühlschrank",
            quantity = 1.0,
            householdId = "house_a",
            barcode = "789012" // Verschiedener Barcode
        )

        val effectiveNames = mapOf("1" to "Milch", "2" to "Milch", "3" to "Milch")
        val groups = InventoryCleanupHelper.buildDuplicateGroups(
            items = listOf(item1, item2, item3),
            effectiveNames = effectiveNames,
            sameLocationOnly = true,
            separateDifferentExpiry = true
        )

        // Da house_a/barcode123456, house_b/barcode123456 und house_a/barcode789012 alle unterschiedlich sind,
        // darf keine Gruppe gebildet werden, die diese vermischt.
        assertTrue("Unterschiedliche Haushalte oder Barcodes dürfen nicht in derselben Duplikatgruppe landen", groups.isEmpty())
    }
}
