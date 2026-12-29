package com.example.myapplication

import android.content.Context
import com.example.myapplication.data.Product
import io.mockk.confirmVerified
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReceiptPriceAndLookupTest {
    @Test fun wasserpreisErfindetKeineZweiteKiste() {
        val products = KassenzettelParser.parseReceiptText(
            "WALDQUELL WASSER 9,98 B\nSUMME 9,98"
        )
        assertEquals(1, products.size)
        assertEquals(1, products.single().quantity)
        assertEquals(9.98, products.single().price, 0.001)
    }

    @Test fun expliziteMengeAendertDenZeilenpreisNicht() {
        val products = KassenzettelParser.parseReceiptText("Lidl Plus Beleg\nWALDQUELL WASSER\n2 x 4,99\n9,98\nGESAMT 9,98")
        assertEquals(1, products.size)
        assertEquals(2, products.single().quantity)
        assertEquals(9.98, products.single().price, 0.001)
        val comparison = KassenzettelParser.compareItemsWithReceiptTotal(
            products.sumOf { it.price }, 9.98
        )
        assertFalse(comparison.hasSignificantMismatch)
    }

    @Test fun eindeutigeNamenWerdenOhneDatenbankAbgeglichen() = runBlocking {
        val context = mockk<Context>()
        val progress = mutableListOf<String>()
        val products = ReceiptImportSanitizer.prepareForImport(
            context,
            listOf(Product(name = "Milch", price = 1.09), Product(name = "Brot", price = 2.49)),
            onProgressUpdate = { progress.add(it) }
        )
        assertEquals(listOf("Milch", "Brot"), products.map { it.name })
        assertEquals(listOf(1.09, 2.49), products.map { it.price })
        assertEquals(2, progress.size)
        assertTrue(progress.last().contains("2 von 2"))
        confirmVerified(context)
    }
}
