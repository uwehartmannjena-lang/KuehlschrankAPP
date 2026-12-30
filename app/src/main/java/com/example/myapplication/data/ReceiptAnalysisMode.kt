package com.example.myapplication.data

/**
 * Status der Kassenbon-Auswertung / -Neuauswertung.
 */
enum class ReceiptAnalysisMode(val label: String) {
    LOCAL_NANO("Lokal · Gemini Nano"),
    LOCAL_PARSER("Lokal · Parser"),
    CLOUD_EXPLICIT("Cloud · ausdrücklich gewählt")
}

data class AiReanalysisSnapshot(
    val candidates: List<FridgeItem>,
    val selectedIds: Set<String>,
    val purchaseDate: Long,
    val dateDetected: Boolean,
    val receiptTotal: Double,
    val depositSum: Double,
    val discountSum: Double,
    val analysisMode: ReceiptAnalysisMode?
)
