package com.example.myapplication

import com.example.myapplication.data.Product
import org.junit.Assert.assertEquals
import org.junit.Test

class DuplicateReconciliationTest {

    @Test
    fun `two identical milk purchases are not removed by sum excess alone`() {
        val p1 = Product(name = "Milch", price = 2.0)
        val p2 = Product(name = "Milch", price = 2.0)
        val products = listOf(p1, p2)
        // Bon-Soll 8,00 EUR (durch OCR-Fehlpreis simuliert, excess = 4.00)
        val deduped = KassenzettelParser.reconcileDuplicatesAgainstTotal(
            products = products,
            extractedReceiptTotal = 8.00,
            depositSum = 0.0,
            discountSum = 0.0,
            confirmedOverlaps = emptyList()
        )
        // Beide Milch-Positionen müssen erhalten bleiben, da kein echter Überlappungs- oder Bounding-Box-Beweis vorliegt.
        assertEquals(2, deduped.size)
    }
}
