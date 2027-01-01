package com.example.myapplication.data

import org.junit.Assert.*
import org.junit.Test

class ReceiptReanalysisIdentityTest {
    private val first = Product(id = "a", name = "Milch", rawText = "MILCH 1L", barcode = "111", price = 1.19)
    private val second = Product(id = "b", name = "Saft", rawText = "SAFT 1L", barcode = "222", price = 1.19)
    private fun candidate(index: Int?, raw: String?, name: String, price: Double = 1.19) =
        ReceiptReanalysisIdentity.Candidate(index, raw, Product(name = name, price = price))

    @Test fun renamedProductRetainsOriginalIdentityAndBarcode() {
        val result = ReceiptReanalysisIdentity.reconcile(listOf(first, second),
            listOf(candidate(2, "SAFT 1L", "Apfelsaft"), candidate(1, "MILCH 1L", "Vollmilch")), "")
        assertEquals(listOf("a", "b"), result.map { it.id })
        assertEquals(listOf("111", "222"), result.map { it.barcode })
        assertEquals(listOf("Vollmilch", "Apfelsaft"), result.map { it.name })
        assertEquals("MILCH 1L", result.first().rawText)
    }

    @Test fun samePriceDoesNotAuthorizeWrongSourceOrMissingIndex() {
        val result = ReceiptReanalysisIdentity.reconcile(listOf(first, second),
            listOf(candidate(1, "SAFT 1L", "Falscher Saft"), candidate(null, null, "Falscher Name")), "")
        assertEquals(listOf(first, second), result)
    }

    @Test fun ambiguousIdenticalLinesWithDifferentBarcodesAreNotSwapped() {
        val repeated = first.copy(id = "b", barcode = "222")
        val result = ReceiptReanalysisIdentity.reconcile(listOf(first, repeated),
            listOf(candidate(1, "MILCH 1L", "Andere Milch"), candidate(2, "MILCH 1L", "Andere Milch")), "")
        assertEquals(listOf(first, repeated), result)
    }

    @Test fun duplicateModelPositionDoesNotDuplicateOriginal() {
        val result = ReceiptReanalysisIdentity.reconcile(listOf(first, second),
            listOf(candidate(1, "MILCH 1L", "A"), candidate(1, "MILCH 1L", "B")), "")
        assertEquals(listOf(first, second), result)
    }

    @Test fun genuinelyNewUniqueOcrLineCanBeAddedButNotInventedOrRepeated() {
        val result = ReceiptReanalysisIdentity.reconcile(listOf(first),
            listOf(candidate(null, "BROT 1.19", "Brot"), candidate(null, "FALSCH", "Falsch"),
                candidate(null, "MILCH 1L 1.19", "Doppelt")),
            "MILCH 1L 1.19\nBROT 1.19")
        assertEquals(listOf("Milch", "Brot"), result.map { it.name })
        assertEquals("BROT 1.19", result.last().rawText)
    }

    @Test fun omittedOriginalIsPreserved() {
        val result = ReceiptReanalysisIdentity.reconcile(listOf(first, second),
            listOf(candidate(2, "SAFT 1L", "Apfelsaft")), "")
        assertEquals(first, result.first())
        assertEquals("b", result.last().id)
    }

    @Test fun offlineFallbackPreservesAmbiguousItemsWithDifferentBarcodes() {
        val origA = Product(
            id = "orig-1",
            name = "Bio Milch A",
            rawText = "BIO MILCH 1L",
            barcode = "4001111111111",
            price = 1.49,
            purchaseDate = 1000L
        )
        val origB = Product(
            id = "orig-2",
            name = "Bio Milch B",
            rawText = "BIO MILCH 1L",
            barcode = "4002222222222",
            price = 1.49,
            purchaseDate = 1000L
        )
        val rawText = "BIO MILCH 1L 1,49 A\nBIO MILCH 1L 1,49 A"

        val result = com.example.myapplication.ReceiptScanViewModel.runLocalOfflineReanalysis(
            rawText = rawText,
            existingProducts = listOf(origA, origB)
        )

        assertEquals(listOf("orig-1", "orig-2"), result.products.map { it.id })
        assertEquals(listOf("4001111111111", "4002222222222"), result.products.map { it.barcode })
        assertEquals(listOf("Bio Milch A", "Bio Milch B"), result.products.map { it.name })
    }
}
