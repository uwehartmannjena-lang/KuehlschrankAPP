package com.example.myapplication

import com.example.myapplication.data.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

        val stitchResult = KassenzettelParser.stitchOcrPagesDetailed(listOf(page1, page2, page3))
        val stitched = stitchResult.lines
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
        val deduped = KassenzettelParser.deduplicateCrossPageProducts(crossPage, stitchResult.overlaps)
        assertEquals(2, deduped.size)
    }

    // FIX: Unit-Test für Bon-Summen-Ausschluss bei K-Card XTRA Rabatt (-7,00) und Fantasiepreis-Schutz (> 100 €).
    @Test
    fun `test extractBonTotal ignores K-Card XTRA discount and rejects fantasy single item prices`() {
        val text = """
            KAUFLAND
            Apfelrotkohl 1,49 B
            Fantasieartikel 189,99 A
            Frischmilch 1,09 B
            Zwischensumme 68,19
            K-Card XTRA Rabatt -7,00
            SUMME 61,19
            Kartenzahlung 61,19
        """.trimIndent()

        val result = KassenzettelParser.parseReceiptDetailed(text)
        assertEquals(61.19, result.totalAmount, 0.001)
        assertFalse(result.products.any { it.price > 100.0 })
        assertEquals(2, result.products.size)
    }

    // FIX: Unit-Tests für strikte 1-Zeilen-Y-Paarung (kein Preisversatz bei fehlender 1. Zeile), 2-Seiten-Deduplizierung und Zwischensummen-/Ausreißer-Schutz.
    @Test
    fun `test strict Y-line pairing prevents 1-line price shift when first article name is missing`() {
        val completeLines = listOf(
            KassenzettelParser.PositionedOcrLine("KAUFLAND", left = 40, top = 10, right = 300, bottom = 34),
            KassenzettelParser.PositionedOcrLine("Dinkel Krüstchen", left = 40, top = 88, right = 420, bottom = 112),
            KassenzettelParser.PositionedOcrLine("1,99 B", left = 720, top = 90, right = 880, bottom = 114),
            KassenzettelParser.PositionedOcrLine("Schweizer Weckli", left = 40, top = 128, right = 420, bottom = 152),
            KassenzettelParser.PositionedOcrLine("1,67 B", left = 720, top = 130, right = 880, bottom = 154),
            KassenzettelParser.PositionedOcrLine("Backcamembert", left = 40, top = 168, right = 420, bottom = 192),
            KassenzettelParser.PositionedOcrLine("1,50 B", left = 720, top = 170, right = 880, bottom = 194),
            KassenzettelParser.PositionedOcrLine("SUMME", left = 40, top = 220, right = 200, bottom = 244),
            KassenzettelParser.PositionedOcrLine("5,16", left = 720, top = 220, right = 880, bottom = 244)
        )
        val completeResult = KassenzettelParser.parsePositionedOcrLines(completeLines)
        assertEquals(3, completeResult.products.size)
        assertEquals(1.99, completeResult.products[0].price, 0.001)
        assertEquals(1.67, completeResult.products[1].price, 0.001)
        assertEquals(1.50, completeResult.products[2].price, 0.001)

        // Erste Artikelzeile ("Dinkel Krüstchen") fehlt -> Preis 1,99 darf NICHT auf "Schweizer Weckli" rutschen!
        val missingFirstNameLines = completeLines.filterNot { it.text == "Dinkel Krüstchen" }
        val shiftedGuardResult = KassenzettelParser.parsePositionedOcrLines(missingFirstNameLines)
        val weckli = shiftedGuardResult.products.firstOrNull { it.name.contains("Weckli", ignoreCase = true) }
        val camembert = shiftedGuardResult.products.firstOrNull { it.name.contains("Backcamembert", ignoreCase = true) }
        assertTrue(weckli != null)
        assertTrue(camembert != null)
        assertEquals(1.67, weckli!!.price, 0.001)
        assertEquals(1.50, camembert!!.price, 0.001)
    }

    @Test
    fun `test two-page deduplication and Zwischensumme 79_18 never leaks into item or lastPrice`() {
        val page1 = listOf(
            "KAUFLAND",
            "Suppengemuese St 2,49 B",
            "Eisbergsalat St 0,99 B",
            "Frischmilch 1,09 B"
        )
        val page2 = listOf(
            "Eisbergsalat St 0,99 B",
            "Frischmilch 1,09 B",
            "Apfelrotkohl 1,49 B",
            "Suppengemuese St",
            "Zwischensumme 79,18",
            "SUMME 72,18"
        )

        val stitchResult = KassenzettelParser.stitchOcrPagesDetailed(listOf(page1, page2))
        val stitched = stitchResult.lines
        assertEquals(1, stitched.count { it.contains("Eisbergsalat", ignoreCase = true) })
        assertEquals(1, stitched.count { it.contains("Frischmilch", ignoreCase = true) })

        val parsed = KassenzettelParser.parseReceiptDetailed(stitched.joinToString("\n"))
        assertFalse(parsed.products.any { it.price >= 70.0 })
        assertFalse(KassenzettelParser.isPlausibleComparisonPrice(2.49, 79.18))
        assertTrue(KassenzettelParser.isPlausibleComparisonPrice(2.49, 2.29))

        val crossPage = listOf(
            Product(name = "Eisbergsalat St", price = 0.99, quantity = 1, pageIndex = 0),
            Product(name = "Eisbergsa Lat St", price = 0.99, quantity = 1, pageIndex = 1),
            Product(name = "Apfelrotkohl", price = 1.49, quantity = 1, pageIndex = 1)
        )
        val deduped = KassenzettelParser.deduplicateCrossPageProducts(crossPage, stitchResult.overlaps)
        assertEquals(2, deduped.size)
    }

    // FIX: Unit-Tests für Kaufland-Kopfzeile (99425 We Imar + Preis EUR), Verbot verklebter Zeilen, Rabatt-Trennung, Seite-3-Datum und Gewichts-OCR (0 420 K9 -> 0,42 kg).
    @Test
    fun `test kaufland header cutoff ignores 99425 Weimar and starts strictly after Preis EUR`() {
        val text = """
            Kaufland Weimar
            99425 We Imar
            Tel. 03643/123456
            USt-Id DE145803832
            Preis EUR
            Dinkel Krüstchen 1,99 B
            Schweizer Weckli 1,67 B
            KLC.Backcamembert 1,50 B
            SUMME 5,16
        """.trimIndent()

        val result = KassenzettelParser.parseReceiptDetailed(text)
        assertEquals(3, result.products.size)
        assertFalse(result.products[0].name.contains("99425"))
        assertFalse(result.products[0].name.contains("Weimar", ignoreCase = true))
        assertTrue(result.products[0].name.contains("Dinkel", ignoreCase = true))
        assertEquals(1.99, result.products[0].price, 0.001)
        assertEquals(1.67, result.products[1].price, 0.001)
        assertEquals(1.50, result.products[2].price, 0.001)
    }

    @Test
    fun `test product lines never glue together and K Card XTRA Rabatt is never treated as item price`() {
        val text = """
            KAUFLAND
            Preis EUR
            K-classic Backcamembert
            Vesperbauchsch 2,49 B
            Sandwichgurken
            One Bifens Is 3,99 A
            Bresso F Kräuter 1,59 B
            K Card XTRA Rabatt
            -0,30
            Ivla 0,99 A
            SUMME 7,77
        """.trimIndent()

        val result = KassenzettelParser.parseReceiptDetailed(text)
        assertFalse(result.products.any { it.name.contains("Backcamembert", ignoreCase = true) && it.name.contains("Vesperbauch", ignoreCase = true) })
        assertFalse(result.products.any { it.name.contains("Sandwichgurken", ignoreCase = true) && it.name.contains("Bifens", ignoreCase = true) })
        val bresso = result.products.firstOrNull { it.name.contains("Bresso", ignoreCase = true) }
        assertTrue(bresso != null)
        assertEquals(1.29, bresso!!.price, 0.001)
        assertFalse(result.products.any { kotlin.math.abs(it.price - 0.30) < 0.01 })
        assertFalse(result.products.any { it.name.equals("Ivla", ignoreCase = true) })
    }

    @Test
    fun `test multi-page date detection on page 3 and fuzzy duplicate Felix Knattbermi vs Felix Knaliber Mi`() {
        val page1 = listOf("KAUFLAND", "Preis EUR", "Apfelrotkohl 1,49 B")
        val page2 = listOf("Felix Knattbermi 1,29 A", "Frischmilch 1,09 B")
        val page3 = listOf("SUMME 3,87", "Kartenzahlung 3,87", "23.12.26 10:19 Uhr")

        val (dateMillis, detected) = KassenzettelParser.extractDateAcrossPages(listOf(page1, page2, page3))
        assertTrue(detected)
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)
        assertEquals("23.12.2026", sdf.format(Date(dateMillis)))

        val samePageTypos = listOf(
            Product(name = "Felix Knattbermi", price = 1.29, quantity = 1, pageIndex = 0),
            Product(name = "Felix Knaliber Mi", price = 1.29, quantity = 1, pageIndex = 0),
            Product(name = "Apfelrotkohl", price = 1.49, quantity = 1, pageIndex = 0),
            Product(name = "Apfelrotkohl", price = 1.49, quantity = 1, pageIndex = 0)
        )
        val deduped = KassenzettelParser.deduplicateCrossPageProducts(samePageTypos)
        assertEquals(1, deduped.count { it.name.contains("Felix", ignoreCase = true) })
        assertEquals(2, deduped.count { it.name == "Apfelrotkohl" })
    }

    @Test
    fun `test weight OCR 0 420 K9 is recognized as 0_42 kg instead of 2 kg`() {
        assertEquals("0,420 kg", KassenzettelParser.normalizeWeightOcr("0 420 K9"))
        assertEquals(0.42, KassenzettelParser.parseWeightKg("0 420 K9") ?: 0.0, 0.001)
        assertEquals(0.42, KassenzettelParser.parseWeightKg("0,420 kg") ?: 0.0, 0.001)
        val multData = KassenzettelParser.extrahiereMengenangaben("0 420 K9")
        assertTrue(multData != null)
        assertEquals(0.42, multData!!.quantity, 0.001)
        assertEquals("kg", multData.unit)
    }

    // FIX: Unit-Test für lokale Offline-Neuauswertung ohne API-Key inkl. Abkürzungs-/Lexikon-Auflösung, Fuzzy-Dedup und Seite-3-Datum.
    @Test
    fun `test local offline reanalysis without API key resolves abbreviations and preserves date across pages`() {
        val page1 = listOf(
            "Kaufland Weimar",
            "99425 We Imar",
            "Preis EUR",
            "MUE AYRAN 0,88 B",
            "Bautz.Senf ms 1,99 B"
        )
        val page2 = listOf(
            "Bautz.Senf ms 1,99 B",
            "Bresso F Kräuter 1,59 B",
            "K Card XTRA Rabatt",
            "-0,30",
            "SUMME 4,16",
            "23.12.26 10:19 Uhr"
        )
        val rawBefore = listOf(
            Product(name = "MUE AYRAN", price = 0.88),
            Product(name = "Bautz.Senf ms", price = 1.99)
        )
        val abbreviations = mapOf("ms" to "mittelscharf", "fr" to "frisch")
        val lexicon = mapOf("mue ayran" to "Müller Ayran")
        val marketMap = mapOf("bautz.senf ms" to "Bautzner Senf mittelscharf")

        val result = ReceiptScanViewModel.runLocalOfflineReanalysis(
            rawText = (page1 + page2).joinToString("\n"),
            existingProducts = rawBefore,
            pageLines = listOf(page1, page2),
            abbreviations = abbreviations,
            productLexicon = lexicon,
            marketMappings = marketMap
        )

        assertTrue(result.products.isNotEmpty())
        assertTrue(result.improvedCount >= 1)
        assertTrue(result.dateDetected)
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)
        assertEquals("23.12.2026", sdf.format(Date(result.purchaseDate)))
        assertTrue(result.products.any { it.name.contains("Müller Ayran", ignoreCase = true) })
        assertTrue(result.products.any { it.name.contains("Bautzner Senf mittelscharf", ignoreCase = true) })
        assertEquals(1, result.products.count { it.name.contains("Senf", ignoreCase = true) })
    }

    // FIX: Unit-Tests für (a) 1-Seiten-Scan ohne Überlappung, (b) Uhrzeit 10:15 != Bon-Summe & SUMME 61,19 > Zwischensumme 79,18, (c) Erhalt der Bon-Summe & Rabatte bei lokaler Neuauswertung, (d) Tilt-stabile Y-Paarung.
    @Test
    fun `test single page scan has zero overlap removal and extractReceiptTotal ignores times and Zwischensumme`() {
        val singlePage = listOf("KAUFLAND", "Preis EUR", "Dinkel Krüstchen 1,99 B", "SUMME 1,99")
        val stitchedSingle = KassenzettelParser.stitchOcrPages(listOf(singlePage))
        assertEquals(singlePage.size, stitchedSingle.size)
        assertEquals(0, singlePage.size - stitchedSingle.size)

        val receiptLines = listOf(
            "KAUFLAND",
            "Zwischensumme 79,18",
            "K Card XTRA Rabatt -17,99",
            "SUMME 61,19",
            "Kartenbetrag 79,18",
            "Uhrzeit 10:15",
            "Datum 23.12.26 10:15 Uhr"
        )
        assertEquals(61.19, KassenzettelParser.extractReceiptTotal(receiptLines), 0.001)

        val timeOnlyLines = listOf("Uhrzeit 10:15", "10:15 Uhr", "Datum 23.12.26 10.15 Uhr")
        assertEquals(0.0, KassenzettelParser.extractReceiptTotal(timeOnlyLines), 0.001)
    }

    @Test
    fun `test local offline reanalysis never overwrites existing Bon-Summe with article sum and preserves discounts`() {
        val existingProducts = listOf(
            Product(name = "Dinkel Krüstchen", price = 1.99),
            Product(name = "Schweizer Weckli", price = 1.67),
            Product(name = "Großer Einkauf", price = 66.22)
        )
        val reconstructedTextWithoutSumLine = existingProducts.joinToString("\n") { "${it.name} ${String.format(Locale.GERMANY, "%.2f", it.price)}" }

        val reanalyzed = ReceiptScanViewModel.runLocalOfflineReanalysis(
            rawText = reconstructedTextWithoutSumLine,
            existingProducts = existingProducts,
            existingReceiptTotal = 61.19,
            existingDiscountSum = 5.67
        )

        assertEquals(61.19, reanalyzed.detectedTotal, 0.001)
        assertEquals(5.67, reanalyzed.discountSum, 0.001)
    }

    @Test
    fun `test tilted receipt preserves Dinkel Kruestchen 1_99 and Schweizer Weckli 1_67 without shift`() {
        // Simulierte 2-Seiten-Neigung: rechte Preisspalte liegt konstant +18px tiefer als linke Namensspalte
        val tiltedLines = listOf(
            KassenzettelParser.PositionedOcrLine("KAUFLAND", left = 40, top = 10, right = 300, bottom = 34),
            KassenzettelParser.PositionedOcrLine("Dinkel Krüstchen", left = 40, top = 88, right = 420, bottom = 112),
            KassenzettelParser.PositionedOcrLine("1,99 B", left = 720, top = 106, right = 880, bottom = 130),
            KassenzettelParser.PositionedOcrLine("Schweizer Weckli", left = 40, top = 128, right = 420, bottom = 152),
            KassenzettelParser.PositionedOcrLine("1,67 B", left = 720, top = 146, right = 880, bottom = 170),
            KassenzettelParser.PositionedOcrLine("KLC.Backcamembert", left = 40, top = 168, right = 420, bottom = 192),
            KassenzettelParser.PositionedOcrLine("1,50 B", left = 720, top = 186, right = 880, bottom = 210),
            KassenzettelParser.PositionedOcrLine("SUMME", left = 40, top = 220, right = 200, bottom = 244),
            KassenzettelParser.PositionedOcrLine("5,16", left = 720, top = 238, right = 880, bottom = 262)
        )
        val result = KassenzettelParser.parsePositionedOcrLines(tiltedLines)
        assertEquals(3, result.products.size)
        assertEquals(1.99, result.products[0].price, 0.001)
        assertEquals(1.67, result.products[1].price, 0.001)
        assertEquals(1.50, result.products[2].price, 0.001)
    }

    // FIX: Unit-Tests für 2-stellige Datum-Erkennung (Datum 23.12.26 / Komma / Leerzeichen), 0-Änderungen bei wiederholter lokaler Neuauswertung,
    // Summen-basierte Duplikat-Bereinigung (61,19 €) und strengen Backwaren-Bildabgleich.
    @Test
    fun `test extractDateWithFlag handles 2-digit year and OCR separator errors`() {
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)
        val cases = listOf(
            "Datum 23.12.26\nKartenbeleg",
            "23.12.26 10:15\nVielen Dank",
            "Datum 23,12,26",
            "Beleg 23 . 12 . 26 10:15 Uhr",
            "Kaufdatum: 23.12.2026"
        )
        for (sample in cases) {
            val (millis, detected) = KassenzettelParser.extractDateWithFlag(sample)
            assertTrue("Date not detected for: $sample", detected)
            assertEquals("Wrong date for: $sample", "23.12.2026", sdf.format(Date(millis)))
        }

        val (multiMillis, multiDetected) = KassenzettelParser.extractDateAcrossPages(
            listOf(
                listOf("KAUFLAND", "Preis EUR", "Dinkel Krüstchen 1,99 B"),
                listOf("SUMME 1,99", "Datum 23.12.26 10:15")
            )
        )
        assertTrue(multiDetected)
        assertEquals("23.12.2026", sdf.format(Date(multiMillis)))
    }

    @Test
    fun `test repeated local offline reanalysis reports 0 changes when nothing improved`() {
        val items = listOf(
            Product(name = "Dinkel Krüstchen", price = 1.99, quantity = 1),
            Product(name = "Schweizer Weckli", price = 1.67, quantity = 1)
        )
        assertEquals(0, ReceiptScanViewModel.countProductImprovements(items, items))

        val text = "KAUFLAND\nPreis EUR\nDinkel Krüstchen 1,99 B\nSchweizer Weckli 1,67 B\nSUMME 3,66"
        val firstRun = ReceiptScanViewModel.runLocalOfflineReanalysis(
            rawText = text,
            existingProducts = items,
            existingReceiptTotal = 3.66
        )
        val secondRun = ReceiptScanViewModel.runLocalOfflineReanalysis(
            rawText = text,
            existingProducts = firstRun.products,
            existingReceiptTotal = 3.66
        )
        assertEquals(0, secondRun.improvedCount)
    }

    @Test
    fun `test reconcileDuplicatesAgainstTotal removes exact duplicates when sum exceeds Bon-Summe`() {
        val products = listOf(
            Product(name = "Dinkel Krüstchen", price = 1.99, quantity = 1, pageIndex = 0),
            Product(name = "Schweizer Weckli", price = 1.67, quantity = 1, pageIndex = 0),
            Product(name = "Suppengemüse", price = 2.49, quantity = 1, pageIndex = 0),
            Product(name = "Suppengemüse", price = 2.49, quantity = 1, pageIndex = 1),
            Product(name = "Grosser Einkauf", price = 55.04, quantity = 1, pageIndex = 1)
        )
        val reconciled = KassenzettelParser.reconcileDuplicatesAgainstTotal(
            products = products,
            extractedReceiptTotal = 61.19,
            confirmedOverlaps = listOf(KassenzettelParser.PageOverlap(0, 1, 1, setOf("suppengemüse")))
        )
        assertEquals(4, reconciled.size)
        assertEquals(61.19, reconciled.sumOf { it.price }, 0.01)
    }

    @Test
    fun `test reconcileDuplicatesAgainstTotal preserves legitimate repeat purchases on OCR excess`() {
        val products = listOf(
            Product(name = "Bio Milch", price = 1.09, quantity = 1, pageIndex = 0),
            Product(name = "Bio Milch", price = 1.09, quantity = 1, pageIndex = 1),
            Product(name = "Brot", price = 2.49, quantity = 1, pageIndex = 0)
        )
        val reconciled = KassenzettelParser.reconcileDuplicatesAgainstTotal(
            products = products,
            extractedReceiptTotal = 3.50
        )
        assertEquals(3, reconciled.size)
    }

    @Test
    fun `test reconcileDuplicatesAgainstTotal removes confirmed cross page overlap duplicate`() {
        val products = listOf(
            Product(name = "Bio Butter", price = 2.29, quantity = 1, pageIndex = 0),
            Product(name = "Bio Butter", price = 2.29, quantity = 1, pageIndex = 1),
            Product(name = "Käse", price = 3.49, quantity = 1, pageIndex = 1)
        )
        val overlaps = listOf(
            KassenzettelParser.PageOverlap(
                fromPageIndex = 0,
                toPageIndex = 1,
                matchedAnchors = 2,
                overlapLineNorms = setOf("bio butter")
            )
        )
        val reconciled = KassenzettelParser.reconcileDuplicatesAgainstTotal(
            products = products,
            extractedReceiptTotal = 5.78,
            confirmedOverlaps = overlaps
        )
        assertEquals(2, reconciled.size)
        assertEquals(5.78, reconciled.sumOf { it.price }, 0.01)
    }

    @Test
    fun `test strict bakery image matching rejects unrelated OFF product for Dinkel Kruestchen`() {
        assertFalse(ProductImageResolver.isStrictOffImageMatch("Dinkel Krüstchen", "Pinke Waffel Krüstchen", "Snacks"))
        assertFalse(ProductImageResolver.isStrictOffImageMatch("Dinkel Krüstchen", "Erdbeer Krüstchen Kekse", "Süßwaren"))
        assertTrue(ProductImageResolver.isStrictOffImageMatch("Dinkel Krüstchen", "Dinkel Krüstchen", "Backwaren"))
    }

    // FIX: Unit-Tests für KLC-Markenpräfix (kein Abschneiden auf "K-Classic"), OCR l/1-Duplikat ("Nikolaustopf Bepfl" vs. "Bepf1") und 2-Seiten-Datum von Seite 2.
    @Test
    fun `test KLC brand expansion preserves full product name and rejects bare K-Classic`() {
        val text = """
            KAUFLAND
            Preis EUR
            KLC.Backcamembert 1,50 B
            KLC Matjes nord Art 1,99 B
            KLC grüne Linsen 1,29 B
            K-Classic 0,99 A
            SUMME 4,78
        """.trimIndent()

        // Auch wenn ein altes Lexikon {"K-CLASSIC" -> "K-Classic"} enthält, darf der Produktname nicht verloren gehen!
        val result = KassenzettelParser.parseReceiptDetailed(
            text = text,
            corrections = mapOf("K-CLASSIC" to "K-Classic", "CLC" to "K-Classic")
        )

        assertTrue(result.products.any { it.name.contains("Backcamembert", ignoreCase = true) })
        assertTrue(result.products.any { it.name.contains("Matjes", ignoreCase = true) })
        assertTrue(result.products.any { it.name.contains("Linsen", ignoreCase = true) })
        assertFalse(result.products.any { KassenzettelParser.isBareBrandOnly(it.name) })
        assertEquals(3, result.products.size)
    }

    @Test
    fun `test OCR l vs 1 duplicate detection matches Nikolaustopf Bepfl and Bepf1`() {
        val items = listOf(
            Product(name = "Nikolaustopf Bepfl", price = 2.99, quantity = 1, pageIndex = 0),
            Product(name = "Nikolaustopf Bepf1", price = 2.99, quantity = 1, pageIndex = 1),
            Product(name = "Apfelrotkohl", price = 1.49, quantity = 1, pageIndex = 0)
        )
        val confirmedOverlap = listOf(
            KassenzettelParser.PageOverlap(fromPageIndex = 0, toPageIndex = 1, matchedAnchors = 2)
        )
        val dedupedCrossPage = KassenzettelParser.deduplicateCrossPageProducts(items, confirmedOverlap)
        assertEquals(2, dedupedCrossPage.size)

        // Ohne bestätigte Seitenüberlappung bleiben alle Positionen erhalten:
        val keptWithoutOverlap = KassenzettelParser.deduplicateCrossPageProducts(items)
        assertEquals(3, keptWithoutOverlap.size)

        val samePageOcr = listOf(
            Product(name = "Nikolaustopf Bepfl", price = 2.99, quantity = 1, pageIndex = 0),
            Product(name = "Nikolaustopf Bepf1", price = 2.99, quantity = 1, pageIndex = 0)
        )
        val dedupedSamePage = KassenzettelParser.deduplicateCrossPageProducts(samePageOcr)
        assertEquals(1, dedupedSamePage.size)
    }

    @Test
    fun `test two page scan reads Datum 23_12_26 from page 2`() {
        val page1 = listOf("KAUFLAND", "Preis EUR", "KLC.Backcamembert 1,50 B")
        val page2 = listOf("Schweizer Weckli 1,67 B", "SUMME 3,17", "Datum 23.12.26")
        val (millis, detected) = KassenzettelParser.extractDateAcrossPages(listOf(page1, page2))
        assertTrue(detected)
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)
        assertEquals("23.12.2026", sdf.format(Date(millis)))
    }

    // FIX: Marktübergreifende Unit-Tests für Kaufland, Lidl, Rewe, Edeka/Aldi sowie OCR-Wortzusammenführung ("Clement Inen", "Vesperbauchsche ib").
    @Test
    fun `test generic supermarket formats Kaufland Lidl Rewe Edeka Aldi`() {
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)

        // a) Kaufland
        val kaufland = KassenzettelParser.parseReceiptDetailed(
            """
                Kaufland
                Preis EUR
                KLC.Backcamembert 1,50 B
                Große Bestellung 70,68 B
                Zwischensumme 72,18
                K Card XTRA Rabatt -10,99
                SUMME 61,19
                Datum 23.12.26
            """.trimIndent()
        )
        assertEquals("Kaufland", kaufland.supermarket)
        assertEquals(61.19, kaufland.extractedReceiptTotal, 0.001)
        assertEquals("23.12.2026", sdf.format(Date(kaufland.purchaseDate)))
        assertTrue(kaufland.products.any { it.name.contains("Backcamembert", ignoreCase = true) })
        assertFalse(kaufland.products.any { it.name.contains("XTRA", ignoreCase = true) })

        // b) Lidl
        val lidl = KassenzettelParser.parseReceiptDetailed(
            """
                LIDL
                Artikel Preis EUR
                Vollmilch 1,09 B
                Lidl Plus Rabatt -0,50
                ZU ZAHLEN 0,59
            """.trimIndent()
        )
        assertEquals("Lidl", lidl.supermarket)
        assertEquals(0.59, lidl.extractedReceiptTotal, 0.001)
        assertEquals(1, lidl.products.size)
        assertEquals(0.59, lidl.products.single().price, 0.001)

        // c) Rewe
        val rewe = KassenzettelParser.parseReceiptDetailed(
            """
                REWE Markt GmbH
                JA! MILCH 1,5% 0,99 A
                PAYBACK Punkte 5
                GESAMT 0,99
            """.trimIndent()
        )
        assertEquals("Rewe", rewe.supermarket)
        assertEquals(0.99, rewe.extractedReceiptTotal, 0.001)
        assertEquals(1, rewe.products.size)
        assertEquals("Ja Milch", rewe.products.single().name)

        // d) Edeka / Aldi
        val edeka = KassenzettelParser.parseReceiptDetailed(
            """
                EDEKA
                Menge Artikel Preis EUR
                G&G APFELSAFT 1,49 A
                Preisvorteil -0,20
                Pfand 0,25 A
                EC-CASH 1,54
            """.trimIndent()
        )
        assertEquals("Edeka", edeka.supermarket)
        assertEquals(1.54, edeka.extractedReceiptTotal, 0.001)
        assertEquals(1, edeka.products.size)
        assertEquals("Gut & Günstig Apfelsaft", edeka.products.single().name)
        assertEquals(1.29, edeka.products.single().price, 0.001)
        assertEquals(0.25, edeka.sumDeposit, 0.001)
    }

    @Test
    fun `test broken OCR words rejoin cleanly and Klc prefix preserves product name`() {
        assertEquals("Clementinen", KassenzettelParser.rejoinBrokenOcrWords("Clement Inen"))
        assertEquals("Vesperbauchscheib", KassenzettelParser.rejoinBrokenOcrWords("Vesperbauchsche ib"))
        assertEquals("K-Classic Backcamembert", MarketDictionaryHelper.normalizeProductNameForMarket("Klc Backcamembert"))

        val parsed = KassenzettelParser.parseReceiptDetailed(
            """
                KAUFLAND
                Preis EUR
                Clement Inen 2,29 B
                Klc Backcamembert 1,50 B
                SUMME 3,79
            """.trimIndent()
        )
        assertEquals(2, parsed.products.size)
        assertEquals("Clementinen", parsed.products[0].name)
        assertEquals("K-Classic Backcamembert", parsed.products[1].name)
    }

    @Test
    fun `test kaufland pfand rabatt testbeleg parses correctly with total sum 92,52`() {
        val text = javaClass.getResource("/receipts/kaufland-pfand-rabatt.txt")!!.readText()
        val parsed = KassenzettelParser.parseReceiptDetailed(text, filename = "20261206_182232.pdf")
        assertEquals(92.52, parsed.totalAmount, 0.001)
        assertEquals(92.52, parsed.calculatedTotal, 0.001)
        assertTrue(parsed.sumDeposit < 0)
        assertTrue(parsed.sumDiscounts > 0)
        assertTrue(parsed.products.isNotEmpty())
    }

    @Test
    fun `test sample receipts series from resources parse correctly`() {
        val samples = listOf(
            "/receipts/lidl_sample.txt" to 5.36,
            "/receipts/aldi_sample.txt" to 6.77,
            "/receipts/rewe_sample.txt" to 2.98
        )
        for ((resourcePath, expectedTotal) in samples) {
            val stream = javaClass.getResourceAsStream(resourcePath)
            assertNotNull("Test-Beleg $resourcePath muss vorhanden sein", stream)
            val text = stream!!.bufferedReader().readText()
            val parsed = KassenzettelParser.parseReceiptDetailed(text)
            assertTrue("Bon $resourcePath muss mindestens 1 Artikel enthalten", parsed.products.isNotEmpty())
            assertEquals("Bon $resourcePath Gesamtsumme weicht ab", expectedTotal, parsed.calculatedTotal, 0.01)
            assertTrue("Bon $resourcePath muss gültiges Kaufdatum haben", parsed.purchaseDate > 0L)
            assertTrue("Bon $resourcePath muss als plausibel eingestuft werden", parsed.isPlausible)
        }
    }

    @Test
    fun `test deduplicateCrossPageProducts keeps items with identical name and price but different barcodes`() {
        val page1Item = Product(
            id = "p1",
            name = "Bio Milch 1L",
            rawText = "BIO MILCH 1L",
            barcode = "4001111111111",
            price = 1.49,
            quantity = 1,
            pageIndex = 0
        )
        val page2Item = Product(
            id = "p2",
            name = "Bio Milch 1L",
            rawText = "BIO MILCH 1L",
            barcode = "4002222222222",
            price = 1.49,
            quantity = 1,
            pageIndex = 1
        )
        val overlap = KassenzettelParser.PageOverlap(
            fromPageIndex = 0,
            toPageIndex = 1,
            matchedAnchors = 1,
            overlapLineNorms = setOf("bio milch 1l")
        )

        val result = KassenzettelParser.deduplicateCrossPageProducts(
            products = listOf(page1Item, page2Item),
            confirmedOverlaps = listOf(overlap)
        )

        assertEquals(2, result.size)
        assertEquals(listOf("4001111111111", "4002222222222"), result.map { it.barcode })
    }

    @Test
    fun `test reconcileDuplicatesAgainstTotal keeps items with identical name and price but different barcodes`() {
        val first = Product(
            id = "r1",
            name = "Bio Milch 1L",
            rawText = "BIO MILCH 1L",
            barcode = "4001111111111",
            price = 1.49,
            quantity = 1,
            pageIndex = 0
        )
        val second = Product(
            id = "r2",
            name = "Bio Milch 1L",
            rawText = "BIO MILCH 1L",
            barcode = "4002222222222",
            price = 1.49,
            quantity = 1,
            pageIndex = 1
        )
        val overlap = KassenzettelParser.PageOverlap(
            fromPageIndex = 0,
            toPageIndex = 1,
            matchedAnchors = 1,
            overlapLineNorms = setOf("bio milch 1l")
        )

        val result = KassenzettelParser.reconcileDuplicatesAgainstTotal(
            products = listOf(first, second),
            extractedReceiptTotal = 1.49,
            confirmedOverlaps = listOf(overlap)
        )

        assertEquals(2, result.size)
        assertEquals(listOf("4001111111111", "4002222222222"), result.map { it.barcode })
    }
}
