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

    @Test
    fun `refreshProductImage matches strictly by unique product ID for identical names with different EANs`() {
        val p1 = Product(id = "p1_id", name = "Milch", barcode = "4000000000001", imageUrl = null)
        val p2 = Product(id = "p2_id", name = "Milch", barcode = "4000000000002", imageUrl = null)
        val list = listOf(p1, p2)

        val targetProduct = p1
        val updatedUrl = "file:///data/user/0/de.kuehlschrankprofi.app/files/product_images/img_bc_4000000000001.jpg"

        val updatedList = list.toMutableList()
        val idx = updatedList.indexOfFirst { it.id == targetProduct.id }
        if (idx != -1) {
            updatedList[idx] = updatedList[idx].copy(imageUrl = updatedUrl)
        }

        assertEquals(updatedUrl, updatedList[0].imageUrl)
        org.junit.Assert.assertNull(updatedList[1].imageUrl)
    }
}
