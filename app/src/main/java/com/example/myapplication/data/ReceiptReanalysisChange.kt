package com.example.myapplication.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

// FIX: Lokales Vorher-/Nachher-Änderungsprotokoll für Bon-Neuauswertungen (ohne Cloud-Übertragung)
data class ReceiptReanalysisChange(
    val id: String,
    val oldName: String,
    val newName: String,
    val oldPrice: Double,
    val newPrice: Double,
    val oldQuantity: Double,
    val newQuantity: Double
) {
    val nameChanged: Boolean get() = oldName != newName
    val priceChanged: Boolean get() = (oldPrice * 100.0).roundToLong() != (newPrice * 100.0).roundToLong()
    val quantityChanged: Boolean get() = abs(oldQuantity - newQuantity) > 0.001
}

object ReceiptReanalysisDiffHelper {

    private fun normalize(text: String?): String =
        text.orEmpty().trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ")

    fun computeProductChanges(
        before: List<Product>,
        after: List<Product>
    ): List<ReceiptReanalysisChange> {
        if (before.isEmpty() || after.isEmpty()) return emptyList()
        val remaining = before.toMutableList()
        val changes = mutableListOf<ReceiptReanalysisChange>()

        for (updated in after) {
            // FIX: Mehrdeutige Rohzeilen nicht per firstOrNull an die falsche Originalposition binden
            val original = remaining.firstOrNull { it.id == updated.id }
                ?: updated.rawText?.takeIf { it.isNotBlank() }?.let { raw ->
                    val normRaw = normalize(raw)
                    remaining.filter { normalize(it.rawText ?: it.name) == normRaw }.singleOrNull()
                }
                ?: continue
            remaining.remove(original)

            val change = ReceiptReanalysisChange(
                id = updated.id,
                oldName = original.name,
                newName = updated.name,
                oldPrice = original.price,
                newPrice = updated.price,
                oldQuantity = original.quantity.toDouble(),
                newQuantity = updated.quantity.toDouble()
            )
            if (change.nameChanged || change.priceChanged || change.quantityChanged) {
                changes.add(change)
            }
        }
        return changes
    }

    fun computeFridgeItemChanges(
        before: List<FridgeItem>,
        after: List<FridgeItem>
    ): List<ReceiptReanalysisChange> {
        if (before.isEmpty() || after.isEmpty()) return emptyList()
        val byId = before.associateBy { it.id }
        val changes = mutableListOf<ReceiptReanalysisChange>()

        for (updated in after) {
            val original = byId[updated.id] ?: continue
            val change = ReceiptReanalysisChange(
                id = updated.id,
                oldName = original.name,
                newName = updated.name,
                oldPrice = original.price,
                newPrice = updated.price,
                oldQuantity = original.quantity,
                newQuantity = updated.quantity
            )
            if (change.nameChanged || change.priceChanged || change.quantityChanged) {
                changes.add(change)
            }
        }
        return changes
    }
}
