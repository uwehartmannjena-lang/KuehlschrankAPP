package com.example.myapplication

import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket

// FIX: Pro Verbindung prüfen. Ohne modernes TLS darf kein LOGIN stattfinden.
internal fun configureImapTls(socket: SSLSocket) {
    val allowed = listOf("TLSv1.3", "TLSv1.2").filter { it in socket.supportedProtocols }
    if (allowed.isEmpty()) throw SSLHandshakeException("TLS 1.2 oder 1.3 erforderlich")
    socket.enabledProtocols = allowed.toTypedArray()
    socket.sslParameters = socket.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
    if (socket.sslParameters.endpointIdentificationAlgorithm != "HTTPS" ||
        socket.enabledProtocols.isEmpty() || socket.enabledProtocols.any { it !in allowed }
    ) throw SSLHandshakeException("IMAP-TLS-Konfiguration nicht übernommen")
}
