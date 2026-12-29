package com.example.myapplication

import com.example.myapplication.data.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptPageStitchSafetyTest {
    @Test
    fun keepsTailWhenSimilarLinesOccurBeforeActualPageBoundary() {
        val first = listOf("KAUFLAND", "PREIS EUR", "Frischmilch 1,09 B", "Butter 2,29 B", "Brot 2,49 B")
        val second = listOf("Frischmilch 1,09 B", "Butter 2,29 B", "Apfelrotkohl 1,49 B", "SUMME 10,73")
        assertEquals(first + second, KassenzettelParser.stitchOcrPages(listOf(first, second)))
    }

    @Test
    fun doesNotMergeSameNamesWithDifferentPrices() {
        val first = listOf("KAUFLAND", "PREIS EUR", "Frischmilch 1,09 B", "Butter 2,29 B")
        val second = listOf("Frischmilch 1,49 B", "Butter 2,59 B", "SUMME 7,46")
        assertEquals(first + second, KassenzettelParser.stitchOcrPages(listOf(first, second)))
    }

    @Test
    fun keepsNewPricedLineInsideConfirmedOverlap() {
        val first = listOf("KAUFLAND", "PREIS EUR", "Frischmilch 1,09 B", "Butter 2,29 B", "Apfelrotkohl 1,49 B")
        val second = listOf("Frischmilch 1,09 B", "Brot 2,49 B", "Butter 2,29 B", "Apfelrotkohl 1,49 B", "SUMME 7,36")
        assertEquals(
            listOf("KAUFLAND", "PREIS EUR", "Frischmilch 1,09 B", "Brot 2,49 B",
                "Butter 2,29 B", "Apfelrotkohl 1,49 B", "SUMME 7,36"),
            KassenzettelParser.stitchOcrPages(listOf(first, second))
        )
    }

    @Test
    fun keepsPricedLineOnlyInEarlierPage() {
        val first = listOf("KAUFLAND", "Frischmilch 1,09 B", "Brot 2,49 B", "Butter 2,29 B", "Apfelrotkohl 1,49 B")
        val second = listOf("Frischmilch 1,09 B", "Butter 2,29 B", "Apfelrotkohl 1,49 B", "SUMME 7,36")
        assertEquals(first + "SUMME 7,36", KassenzettelParser.stitchOcrPages(listOf(first, second)))
    }

    @Test
    fun genuineTwoLineOverlapStillMerges() {
        val first = listOf("KAUFLAND", "PREIS EUR", "Apfelrotkohl 1,49 B", "Frischmilch 1,09 B", "Butter 2,29 B")
        val second = listOf("Frischmilch 1,09 B", "Butter 2,29 B", "Brot 2,49 B", "SUMME 7,36")
        assertEquals(first + second.drop(2), KassenzettelParser.stitchOcrPages(listOf(first, second)))
    }

    @Test
    fun samePricedSingleLineAtBoundaryMayBeTwoPurchases() {
        val first = listOf("KAUFLAND", "Sandwichgurken 1,79 B")
        val second = listOf("Sandwichgurken 1,79 B", "SUMME 3,58")
        assertEquals(first + second, KassenzettelParser.stitchOcrPages(listOf(first, second)))
    }

    @Test
    fun recoversMissingPriceFromSecondPhoto() {
        val first = listOf("KAUFLAND", "Frischmilch", "Butter 2,29 B")
        val second = listOf("Frischmilch 1,09 B", "Butter 2,29 B", "SUMME 3,38")
        assertEquals(
            listOf("KAUFLAND", "Frischmilch 1,09 B", "Butter 2,29 B", "SUMME 3,38"),
            KassenzettelParser.stitchOcrPages(listOf(first, second))
        )
    }

    @Test
    fun doesNotDiscardNewPagePrefixContainingAProduct() {
        val first = listOf("KAUFLAND", "Frischmilch 1,09 B", "Butter 2,29 B")
        val second = listOf("Brot 2,49 B", "Frischmilch 1,09 B", "Butter 2,29 B", "SUMME 9,25")
        assertEquals(first + second, KassenzettelParser.stitchOcrPages(listOf(first, second)))
    }

    @Test
    fun keepsDifferentRowsBetweenMatchedAnchors() {
        val first = listOf("KAUFLAND", "Frischmilch 1,09 B", "Butter 2,29 B", "Apfelrotkohl 1,49 B")
        val second = listOf("Frischmilch 1,09 B", "Brot 2,29 B", "Apfelrotkohl 1,49 B", "SUMME 7,16")
        val merged = KassenzettelParser.stitchOcrPages(listOf(first, second))
        assertTrue(merged.contains("Butter 2,29 B"))
        assertTrue(merged.contains("Brot 2,29 B"))
        assertEquals(1, merged.count { it == "Frischmilch 1,09 B" })
        assertEquals(1, merged.count { it == "Apfelrotkohl 1,49 B" })
    }

    @Test
    fun keepsSinglePageAndEmptyInput() {
        val first = listOf("KAUFLAND", "Frischmilch 1,09 B", "Frischmilch 1,09 B", "SUMME 2,18")
        assertEquals(first, KassenzettelParser.stitchOcrPages(listOf(first)))
        assertTrue(KassenzettelParser.stitchOcrPages(listOf(emptyList())).isEmpty())
    }

    @Test
    fun keepsDuplicateProductsOnDifferentPagesWithoutOverlap() {
        val prod1 = Product(name = "Milch", price = 1.09, quantity = 1, pageIndex = 0)
        val prod2 = Product(name = "Milch", price = 1.09, quantity = 1, pageIndex = 1)
        val deduped = KassenzettelParser.deduplicateCrossPageProducts(listOf(prod1, prod2), emptyList())
        assertEquals(2, deduped.size)
    }
}
