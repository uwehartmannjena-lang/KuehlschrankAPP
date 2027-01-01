package com.example.myapplication.data

import java.util.Locale

/**
 * FIX: Eine KI-Antwort darf vorhandene Bonpositionen nicht nach Preis,
 * Reihenfolge oder korrigiertem Namen erraten. Nur eindeutiger Quellbeleg
 * und die mitgegebene Positionsnummer erlauben das Übernehmen.
 */
internal object ReceiptReanalysisIdentity {
    data class Candidate(val sourceIndex: Int?, val sourceText: String?, val product: Product)

    fun sourceOf(product: Product): String =
        product.rawText?.takeIf { it.isNotBlank() } ?: product.name

    private fun normalize(text: String): String =
        text.trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ")

    fun reconcile(
        originals: List<Product>,
        candidates: List<Candidate>,
        receiptText: String
    ): List<Product> {
        if (originals.isEmpty()) return candidates.map { candidate ->
            candidate.product.copy(rawText = candidate.sourceText?.takeIf { it.isNotBlank() }
                ?: candidate.product.rawText)
        }
        val originalSources = originals.map { normalize(sourceOf(it)) }
        val originalSourceCounts = originalSources.groupingBy { it }.eachCount()
        val byPosition = candidates.filter { it.sourceIndex != null }.groupBy { it.sourceIndex }
        val result = originals.mapIndexed { index, original ->
            val candidate = byPosition[index + 1]?.singleOrNull()
            val source = candidate?.sourceText?.let(::normalize)
            val proposed = candidate?.product
            if (source.isNullOrBlank() ||
                source != originalSources[index] ||
                originalSourceCounts[source] != 1 ||
                proposed == null || proposed.name.isBlank() ||
                !proposed.price.isFinite() || proposed.price !in 0.05..100.0 ||
                proposed.quantity <= 0
            ) {
                // Keine sichere Zuordnung: Original mitsamt ID, EAN und Auswahl behalten.
                original
            } else {
                // Vorhandene Produktdaten bleiben erhalten. Nur Bon-Erkennung aktualisieren.
                original.copy(
                    name = proposed.name,
                    price = proposed.price,
                    quantity = proposed.quantity,
                    category = proposed.category.takeIf { it.isNotBlank() } ?: original.category,
                    supermarket = proposed.supermarket ?: original.supermarket,
                    purchaseDate = proposed.purchaseDate ?: original.purchaseDate,
                    rawText = sourceOf(original)
                )
            }
        }.toMutableList()

        // Neue Bonpositionen sind weiterhin möglich, aber nur mit einer eindeutigen,
        // tatsächlich im OCR-Text vorhandenen Zeile, die keiner Altposition ähnelt.
        val receiptLines = receiptText.lineSequence().map(::normalize)
            .filter { it.isNotBlank() }.groupingBy { it }.eachCount()
        val newCandidates = candidates.filter { it.sourceIndex == null }
        val newSources = newCandidates.mapNotNull { it.sourceText?.let(::normalize) }
            .groupingBy { it }.eachCount()
        for (candidate in newCandidates) {
            val source = candidate.sourceText?.let(::normalize) ?: continue
            val product = candidate.product
            if (source.isBlank() || receiptLines[source] != 1 || newSources[source] != 1 ||
                originalSources.any { it.isNotBlank() && (source.contains(it) || it.contains(source)) } ||
                product.name.isBlank() || !product.price.isFinite() ||
                product.price !in 0.05..100.0 || product.quantity <= 0
            ) continue
            result.add(product.copy(rawText = candidate.sourceText))
        }
        return result
    }
}
