package com.example.myapplication

import java.text.SimpleDateFormat
import org.junit.Assert.*
import org.junit.Test

class KauflandReceiptAccountingTest {
    private fun parse() = KassenzettelParser.parseReceiptDetailed(
        javaClass.getResource("/receipts/kaufland-pfand-rabatt.txt")!!.readText(),
        filename = "20261206_182232.pdf"
    )

    @Test fun originalbonStimmtMitZahlbetragUeberein() {
        val receipt = parse()
        assertEquals(92.52, receipt.totalAmount, 0.001)
        assertEquals(102.02, receipt.sumItems, 0.001)
        assertEquals(-4.50, receipt.sumDeposit, 0.001)
        assertEquals(5.00, receipt.sumDiscounts, 0.001)
        assertEquals(92.52, receipt.calculatedTotal, 0.001)
        assertTrue(receipt.isPlausible)
        assertEquals(37, receipt.products.size)
        val bananas = receipt.products.single { it.name.contains("Bananen", ignoreCase = true) }
        assertEquals(2.03, bananas.price, 0.001)
        assertEquals(1136, bananas.quantity)
        assertEquals("g", bananas.unit)
        val fish = receipt.products.single { it.rawText.orEmpty().contains("Heringsfilet", ignoreCase = true) }
        assertEquals(1.69, fish.price, 0.001)
    }

    @Test fun bonDatumHatVorrangVorDateiname() {
        assertEquals("28.11.2026", SimpleDateFormat("dd.MM.yyyy").format(java.util.Date(parse().purchaseDate)))
    }


    @Test fun leergutFolgezeileIstKeinWarenrabatt() {
        val r = KassenzettelParser.parseReceiptDetailed("KAUFLAND\nMILCH 1,09 B\nLeergut Getränke\n-0,50 A\nSUMME 0,59")
        assertEquals(1.09, r.products.single().price, 0.001)
        assertEquals(-0.50, r.sumDeposit, 0.001)
        assertEquals(0.59, r.calculatedTotal, 0.001)
    }

    @Test fun positiverLeergutbetragWirdAlsGutschriftErkannt() {
        val r = KassenzettelParser.parseReceiptDetailed("KAUFLAND\nMILCH 1,09 B\nLeergut Getränke 0,50 A\nSUMME 0,59")
        assertEquals(-0.50, r.sumDeposit, 0.001)
        assertEquals(0.59, r.calculatedTotal, 0.001)
    }

    @Test fun bonrabattNachZwischensummeBleibtSeparat() {
        val r = KassenzettelParser.parseReceiptDetailed("KAUFLAND\nMILCH 10,00 B\nZwischensumme 10,00\nK Card XTRA Rabatt\n-2,00\nSUMME 8,00")
        assertEquals(10.00, r.products.single().price, 0.001)
        assertEquals(2.00, r.sumDiscounts, 0.001)
        assertEquals(8.00, r.calculatedTotal, 0.001)
    }

    @Test fun gewichtMitDreiNachkommastellenIstKeinPreis() {
        val r = KassenzettelParser.parseReceiptDetailed("KAUFLAND\nBananen Bio 1,136 kg\n2,03 B\nSUMME 2,03")
        assertEquals(2.03, r.products.single().price, 0.001)
        assertEquals(1136, r.products.single().quantity)
    }

    @Test fun pfandMultiplikatorWirdEinmalGerechnet() {
        val r = KassenzettelParser.parseReceiptDetailed("KAUFLAND\nWASSER 3 * 4,99\n14,97 A\nPfandartikel 3 * 3,30\n9,90 A\nSUMME 24,87")
        assertEquals(1, r.products.size)
        assertEquals(14.97, r.sumItems, 0.001)
        assertEquals(9.90, r.sumDeposit, 0.001)
        assertEquals(24.87, r.calculatedTotal, 0.001)
    }
}
