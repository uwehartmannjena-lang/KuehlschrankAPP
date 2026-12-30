package com.example.myapplication.data

/**
 * Lokale Kassenbon-Neuauswertung: Der gespeicherte API-Key ist nicht
 * automatisch eine Freigabe für die Übertragung des vollständigen Bon-Textes.
 */
internal object ReceiptTextReanalysisPolicy {
    fun explicitCloudKey(requestedApiKey: String?): String? =
        requestedApiKey?.takeIf { it.isNotBlank() }

    suspend fun chooseResponse(
        allowCloudFallback: Boolean,
        local: suspend () -> String,
        cloud: suspend () -> String
    ): String {
        val localResponse = local()
        if (localResponse.isNotBlank()) return localResponse
        // Die Cloud-Lambda wird im lokalen Modus niemals ausgewertet.
        // Eine leere Antwort aktiviert weiterhin den bestehenden Offline-Parser.
        return if (allowCloudFallback) cloud() else ""
    }
}
