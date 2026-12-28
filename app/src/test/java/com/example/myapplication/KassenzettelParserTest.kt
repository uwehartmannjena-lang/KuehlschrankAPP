package com.example.myapplication

import com.example.myapplication.data.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class KassenzettelParserTest {

    @Test
    fun `test expansion of BRAND_DATABASE`() {
        val text = "G&G APFELSAFT 1,49 €"
        val products = KassenzettelParser.parseReceiptText(text)
        
        println("Result 1: ${products.getOrNull(0)?.name}")
        assertEquals(1, products.size)
        assertEquals("Gut & Günstig Apfelsaft", products[0].name)
        assertEquals(1.49, products[0].price, 0.001)
    }

    @Test
    fun `test expansion of private labels`() {
        val text = "JA! MILCH 1,5% 0,99 €"
        val products = KassenzettelParser.parseReceiptText(text)
        
        println("Result 2: ${products.getOrNull(0)?.name}")
        assertEquals(1, products.size)
        assertEquals("Ja Milch", products[0].name)
    }

    @Test
    fun `test OCR repair for Stk`() {
        val text = "2 5tk BANANEN 1,99 €"
        val products = KassenzettelParser.parseReceiptText(text)
        
        println("Result 3: ${products.getOrNull(0)?.name}")
        assertEquals(1, products.size)
        assertEquals("Bananen", products[0].name)
        assertEquals(2, products[0].quantity)
    }

    @Test
    fun `test learning mechanism`() {
        val text = "UNBEKANNTER ARTIKEL 2,99 €"
        val corrections = mapOf("UNBEKANNTER ARTIKEL" to "Lieblingsmüsli")
        
        val products = KassenzettelParser.parseReceiptText(text, corrections)
        
        assertEquals(1, products.size)
        assertEquals("Lieblingsmüsli", products[0].name)
    }

    @Test
    fun `test warehouse abbreviations`() {
        val text = "MOPRO JOGHURT 0,49 €"
        val products = KassenzettelParser.parseReceiptText(text)
        
        assertEquals(1, products.size)
        assertEquals("Molkerei Joghurt", products[0].name)
    }

    @Test
    fun `mehrzeilige Bonposition ignoriert Marktadresse und stoppt bei Summe`() {
        val text = """
            REWE Markt
            Musterstraße 12
            FRISCHMILCH
            1,09 A
            BANANEN
            2 x 0,79 A
            SUMME 2,67
            Kartenzahlung
        """.trimIndent()

        val products = KassenzettelParser.parseReceiptText(text)

        assertEquals(2, products.size)
        assertEquals("Frischmilch", products[0].name)
        assertEquals(1.09, products[0].price, 0.001)
        assertEquals("Bananen", products[1].name)
        assertEquals(2, products[1].quantity)
        assertEquals(0.79, products[1].price, 0.001)
    }

    @Test
    fun `rabatt wird dem vorherigen Artikel zugerechnet`() {
        val products = KassenzettelParser.parseReceiptText(
            """
                GOUDA 2,99 A
                RABATT -0,50
                ZU ZAHLEN 2,49
            """.trimIndent()
        )

        assertEquals(1, products.size)
        assertEquals("Gouda", products.single().name)
        assertEquals(2.49, products.single().price, 0.001)
    }

    @Test
    fun `test lild receipt style without tax letters`() {
        val text = """
            LIDL
            BIO BANANEN 1.99
            H-MILCH 1,5% 0.88
            SUMME 2.87
        """.trimIndent()
        
        val products = KassenzettelParser.parseReceiptText(text)
        
        assertEquals(2, products.size)
        assertEquals("Bio Bananen", products[0].name)
        assertEquals(1.99, products[0].price, 0.001)
        assertEquals("H-Milch", products[1].name) // 1,5% wird weggefiltert
    }

    @Test
    fun `test globus receipt style`() {
        val text = """
            GLOBUS Markthalle
            Bananen lose 0.99
            1.234 kg x 0,80
            H-Milch 1,5%
            * 0,88 A
            SUMME 1.87
        """.trimIndent()
        
        val products = KassenzettelParser.parseReceiptText(text)
        
        assertEquals(2, products.size)
        assertEquals("Bananen Lose", products[0].name)
        assertEquals(0.99, products[0].price, 0.001)
        assertEquals("H-Milch", products[1].name)
        assertEquals(0.88, products[1].price, 0.001)
    }

    @Test
    fun `test app export style with separate lines`() {
        val text = """
            Lidl Plus Beleg
            Bio Gurke
            1 x 0.99
            0.99
            Käseaufschnitt
            2 x 1.49
            2.98
            GESAMT 3.97
        """.trimIndent()
        
        val products = KassenzettelParser.parseReceiptText(text)
        
        assertEquals(2, products.size)
        assertEquals("Bio Gurke", products[0].name)
        assertEquals(0.99, products[0].price, 0.001)
        assertEquals(1, products[0].quantity)
        assertEquals("Käseaufschnitt", products[1].name)
        assertEquals(2.98, products[1].price, 0.001)
        assertEquals(2, products[1].quantity)
    }

    @Test
    fun `test filter market address with PLZ and legal forms and stop at cash payment`() {
        val text = """
            REWE Markt GmbH & Co. KG
            Musterstraße 12
            07743 Jena
            Tel. 03641/123456
            St.-Nr. 123/456/7890
            FRISCHMILCH
            1,09 A
            BANANEN
            2 x 0,79 A
            BAR 10,00
            RÜCKGELD 7,33
        """.trimIndent()

        val products = KassenzettelParser.parseReceiptText(text)

        assertEquals(2, products.size)
        assertEquals("Frischmilch", products[0].name)
        assertEquals(1.09, products[0].price, 0.001)
        assertEquals("Bananen", products[1].name)
        assertEquals(2, products[1].quantity)
        assertEquals(0.79, products[1].price, 0.001)
    }

    @Test
    fun `test corrupted or empty input does not crash`() {
        val emptyResult = KassenzettelParser.parseReceiptText("")
        assertTrue(emptyResult.isEmpty())

        val whitespaceResult = KassenzettelParser.parseReceiptText("   \n\n\t  ")
        assertTrue(whitespaceResult.isEmpty())

        val garbageResult = KassenzettelParser.parseReceiptText("!!! $$$ %%% @@@ +++ --- ***")
        assertTrue(garbageResult.isEmpty())

        val extremeLongResult = KassenzettelParser.parseReceiptText("A".repeat(10000))
        assertTrue(extremeLongResult.isEmpty())

        val overflowPriceResult = KassenzettelParser.parseReceiptText("RINDERFILET 9999999,99 €")
        assertTrue(overflowPriceResult.isEmpty())
    }

    @Test
    fun `test receipt parser chunks merge cleanly for long receipts`() {
        val chunk1 = """
            GLOBUS Markthalle
            01.03.2025
            Bananen lose 0.99
        """.trimIndent()
        val chunk2 = """
            H-Milch 1,5% 0,88
            SUMME 1.87
        """.trimIndent()

        val products = ReceiptParser.parseReceiptChunks(listOf(chunk1, chunk2))

        assertEquals(2, products.size)
        assertEquals("Bananen Lose", products[0].name)
        assertEquals("Globus", products[0].supermarket)
        assertTrue(products[0].purchaseDate != null)
        assertEquals("H-Milch", products[1].name)
        assertEquals("Globus", products[1].supermarket)
    }

    @Test
    fun `test import flow handles empty and invalid inputs gracefully`() {
        val prepared = ReceiptImportSanitizer.prepareForImport(emptyList())
        assertTrue(prepared.isEmpty())

        val cleanedEmpty = ReceiptImportSanitizer.cleanReceiptText("")
        assertEquals("", cleanedEmpty)
    }

    // FIX: Unit-Test für tr-TR Locale (I/ı-Verhalten) bei Markt-Erkennung und .pdf-Prüfung ergänzt.
    @Test
    fun `test turkish locale preserves supermarket detection and pdf extension check`() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))

            val lidlResult = KassenzettelParser.parseReceiptDetailed(
                text = "lidl sagt danke\nFRISCHMILCH 1,09 A\nSUMME 1,09",
                filename = "lidl_beleg.PDF"
            )
            assertEquals("Lidl", lidlResult.supermarket)
            assertEquals(1, lidlResult.products.size)
            assertEquals("Frischmilch", lidlResult.products[0].name)

            val aldiResult = KassenzettelParser.parseReceiptDetailed(
                text = "aldi süd\nBIO MILCH 1,19 A\nSUMME 1,19",
                filename = "aldi_beleg.PDF"
            )
            assertTrue(aldiResult.supermarket?.contains("Aldi", ignoreCase = true) == true)

            val pdfUri = "content://receipts/LIDL_KASSENBON.PDF"
            assertTrue(pdfUri.lowercase(Locale.ROOT).endsWith(".pdf"))
            assertEquals("content://receipts/lidl_kassenbon.pdf", pdfUri.lowercase(Locale.ROOT))
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    // FIX: Unit-Tests für Kaufdatum ("23.12." / "23. 12. 2026"), Multi-Page Überlappungs-Deduplizierung und Gewichts-/Tierfutter-Schutz ergänzt.
    @Test
    fun `test purchase date detection for spaced and short dates without year`() {
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)

        val spacedResult = KassenzettelParser.parseReceiptDetailed(
            text = "KAUFLAND\nMILCH 1,09 B\nSUMME 1,09\nBelegdatum: 23. 12. 2026"
        )
        assertTrue(spacedResult.dateDetected)
        assertEquals("23.12.2026", sdf.format(Date(spacedResult.purchaseDate)))

        val shortResult = KassenzettelParser.parseReceiptDetailed(
            text = "KAUFLAND\nMILCH 1,09 B\nSUMME 1,09\n23.12. 14:32"
        )
        assertTrue(shortResult.dateDetected)
        assertTrue(sdf.format(Date(shortResult.purchaseDate)).startsWith("23.12."))

        val noDateResult = KassenzettelParser.parseReceiptDetailed(
            text = "KAUFLAND\nMILCH 1,09 B\nSUMME 1,09"
        )
        assertFalse(noDateResult.dateDetected)
    }

    @Test
    fun `test deduplicateOverlappingPages removes boundary duplicates but keeps same-page duplicates`() {
        val page1 = listOf(
            Product(name = "Apfelrotkohl", price = 1.49),
            Product(name = "Apfelrotkohl", price = 1.49),
            Product(name = "Sandwichgurken", price = 1.79)
        )
        val page2 = listOf(
            Product(name = "Sandwichgurken", price = 1.79),
            Product(name = "Frischmilch", price = 1.09)
        )

        val merged = ReceiptScanViewModel.deduplicateOverlappingPages(listOf(page1, page2))
        assertEquals(4, merged.size)
        assertEquals(2, merged.count { it.name == "Apfelrotkohl" })
        assertEquals(1, merged.count { it.name == "Sandwichgurken" })
        assertEquals(1, merged.count { it.name == "Frischmilch" })
    }

    @Test
    fun `test pet food weight 750g is not parsed as quantity 750x and phantom lines do not shift prices`() {
        val text = """
            KAUFLAND
            Position
            One Bifensis 750g
            3,99 A
            Beutel 0,01 A
            Apfelrotkohl
            1,49 B
            K-Card XTRA
            16,33
            SUMME 5,48
        """.trimIndent()

        val result = KassenzettelParser.parseReceiptDetailed(text)
        val petFood = result.products.firstOrNull { it.rawText.orEmpty().contains("Bifensis", ignoreCase = true) || it.name.contains("Bifensis", ignoreCase = true) }
        assertTrue(petFood != null)
        assertEquals(1, petFood!!.quantity)
        assertEquals(3.99, petFood.price, 0.001)
        assertEquals("750g", petFood.unit)
        assertTrue(ReceiptImportSanitizer.isPetFood(petFood.rawText ?: petFood.name))

        val rotkohl = result.products.firstOrNull { it.name.contains("Apfelrotkohl", ignoreCase = true) }
        assertTrue(rotkohl != null)
        assertEquals(1.49, rotkohl!!.price, 0.001)
        assertFalse(result.products.any { it.name.equals("Position", ignoreCase = true) || it.name.equals("Beutel", ignoreCase = true) })
    }

    // FIX: Unit-Tests für stitchOcrPages (3 überlappende Kaufland-Seiten), seitenübergreifendes Datum auf Seite 3 und "Sie Sparen"-Filter ergänzt.
    @Test
    fun `test stitchOcrPages merges 3 overlapping Kaufland pages and applies page 3 date to all items`() {
        val page1 = listOf(
            "KAUFLAND",
            "PREIS EUR",
            "Apfelrotkohl 1,49 B",
            "Felix Knabber Mix 1,29 A",
            "Klossmasse Thü.Art 1,79 B",
            "Poly Palette 3,49 A"
        )
        val page2 = listOf(
            "Felix Knabber Mix 1,29 A",
            "Klossmasse Thü.Art 1,79 B",
            "Poly Palette 3,49 A",
            "Sandwichgurken 1,79 B",
            "Frischmilch 1,09 B"
        )
        val page3 = listOf(
            "Sandwichgurken 1,79 B",
            "Frischmilch 1,09 B",
            "Sie Sparen 30% Oder Eur 0,63",
            "SUMME 10,94",
            "Datum 23.12.26 10:19 Uhr"
        )

        val stitched = KassenzettelParser.stitchOcrPages(listOf(page1, page2, page3))
        assertEquals(1, stitched.count { it.contains("Felix Knabber Mix") })
        assertEquals(1, stitched.count { it.contains("Klossmasse Thü.Art") })
        assertEquals(1, stitched.count { it.contains("Poly Palette") })
        assertEquals(1, stitched.count { it.contains("Sandwichgurken") })

        val result = KassenzettelParser.parseReceiptDetailed(stitched.joinToString("\n"))
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)

        assertTrue(result.dateDetected)
        assertEquals("23.12.2026", sdf.format(Date(result.purchaseDate)))
        assertEquals(6, result.products.size)
        assertTrue(result.products.all { sdf.format(Date(it.purchaseDate ?: 0L)) == "23.12.2026" })
        assertFalse(result.products.any { it.name.contains("Sparen", ignoreCase = true) || it.name.contains("Oder Eur", ignoreCase = true) })
    }

    @Test
    fun `test promo savings line Sie Sparen 30 Prozent Oder Eur is rejected`() {
        val text = """
            KAUFLAND
            Frischmilch 1,09 B
            Sie Sparen 30% Oder Eur 0,63
            SUMME 1,09
        """.trimIndent()

        val result = KassenzettelParser.parseReceiptDetailed(text)
        assertEquals(1, result.products.size)
        assertEquals("Frischmilch", result.products.single().name)
        assertEquals(1.09, result.products.single().price, 0.001)
        assertFalse(ReceiptImportSanitizer.isFoodItem("Sie Sparen 30% Oder Eur"))
    }

    // FIX: Unit-Test für reale OCR-Dreher aus dem 3-Seiten-Kaufland-Video und Cross-Page-Duplikat-Sicherung ergänzt.
    @Test
    fun `test stitchOcrPages handles real OCR typos and gaps across 3 overlapping pages`() {
        val page1 = listOf(
            "KAUFLAND",
            "PREIS EUR",
            "One Bifensis 750g 3,99 A",
            "Activia Joghurt 1,99 B",
            "American Burger 2,49 B",
            "Apfelrotkohl 1,49 B"
        )
        val page2 = listOf(
            "One Bifens Is 7509 3,99 A",
            "Act Ivia Jnghur D 1,99 B",
            "OCR-Rauschen ###",
            "America Bc 2,49 B",
            "Apfelrotkoht 1,49 B",
            "Räucherlachs 3,29 B",
            "Niv Seife Soft 1,59 A",
            "Eisbergsalat St 0,99 B"
        )
        val page3 = listOf(
            "Xnl Raucher Lachs 3,29 B",
            "Niv Seife Soft R 1,59 A",
            "Eisbergsa Lat St 0,99 B",
            "Frischmilch 1,09 B",
            "SUMME 16,92",
            "Datum 23.12.26 10:19 Uhr"
        )

        val stitched = KassenzettelParser.stitchOcrPages(listOf(page1, page2, page3))
        assertEquals(1, stitched.count { it.contains("Bifens", ignoreCase = true) })
        assertEquals(1, stitched.count { it.contains("Act", ignoreCase = true) })
        assertEquals(1, stitched.count { it.contains("America", ignoreCase = true) })
        assertEquals(1, stitched.count { it.contains("Apfelrotkoh", ignoreCase = true) })
        assertEquals(1, stitched.count { it.contains("lachs", ignoreCase = true) })
        assertEquals(1, stitched.count { it.contains("Niv Seife", ignoreCase = true) })
        assertEquals(1, stitched.count { it.contains("Eisbergsa", ignoreCase = true) })
        assertEquals(1, stitched.count { it.contains("Frischmilch", ignoreCase = true) })

        val crossPage = listOf(
            Product(name = "Apfelrotkohl", price = 1.49, quantity = 1, pageIndex = 0),
            Product(name = "Apfelrotkohl", price = 1.49, quantity = 1, pageIndex = 0),
            Product(name = "Apfelrotkoht", price = 1.49, quantity = 1, pageIndex = 1)
        )
        val deduped = KassenzettelParser.deduplicateCrossPageProducts(crossPage)
        assertEquals(2, deduped.size)
    }
}
