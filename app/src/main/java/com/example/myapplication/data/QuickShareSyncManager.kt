// FIX: Sicherer Koppel-Ablauf für den vertrauenswürdigen Quick-Share-Sync integriert
package com.example.myapplication.data

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Serializable
private data class QuickShareHandshake(
    val type: String = HANDSHAKE_TYPE,
    val phase: String,
    val senderId: String,
    val recipientId: String,
    val nonce: String,
    val peerNonce: String? = null,
    val proof: String
)

private data class OutgoingHandshake(
    val peerId: String,
    val secret: ByteArray,
    val nonce: String
)

private data class IncomingHandshake(
    val peerId: String,
    val secret: ByteArray,
    val nonce: String,
    val peerNonce: String
)

/**
 * Offline-P2P-Synchronisations-Manager auf Basis der Nearby Connections API.
 * Kühlschrankdaten werden erst nach einem HMAC-gesicherten Koppel-Handshake
 * an ein lokal gespeichertes, vertrauenswürdiges Gerät übertragen.
 */
class QuickShareSyncManager(
    private val context: Context,
    private val productRepository: ProductRepository = ProductRepository(
        dao = AppDatabase.getDatabase(context).fridgeItemDao(),
        productDao = MarketProductDatabase.getInstance(context).productDao()
    ),
    private val onSyncJsonReceived: ((String) -> Unit)? = null
) {
    companion object {
        private const val TAG = "QuickShareSyncManager"
        private const val SERVICE_ID = "com.example.myapplication.QUICK_SHARE_SYNC"
        private val STRATEGY = Strategy.P2P_POINT_TO_POINT
    }

    private val connectionsClient: ConnectionsClient by lazy {
        Nearby.getConnectionsClient(context.applicationContext)
    }
    private val trustStore = TrustedQuickShareStore(context)
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectedEndpoints = CopyOnWriteArraySet<String>()
    private val authenticatedEndpoints = CopyOnWriteArraySet<String>()
    private val outgoingHandshakes = ConcurrentHashMap<String, OutgoingHandshake>()
    private val incomingHandshakes = ConcurrentHashMap<String, IncomingHandshake>()

    private val _isAdvertising = MutableStateFlow(false)
    val isAdvertising: StateFlow<Boolean> = _isAdvertising.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val _connectedEndpointCount = MutableStateFlow(0)
    val connectedEndpointCount: StateFlow<Int> = _connectedEndpointCount.asStateFlow()

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return

            val bytes = payload.asBytes() ?: return
            val jsonString = String(bytes, StandardCharsets.UTF_8)
            val payloadType = runCatching {
                Json.parseToJsonElement(jsonString)
                    .jsonObject["type"]
                    ?.jsonPrimitive
                    ?.content
            }.getOrNull()

            if (payloadType == HANDSHAKE_TYPE) {
                handleHandshake(endpointId, jsonString)
                return
            }

            if (!authenticatedEndpoints.contains(endpointId)) {
                Log.w(TAG, "Sync-Payload von nicht vertrauenswürdigem Endpoint verworfen.")
                return
            }

            if (payloadType == "fridge_ack") {
                val id = runCatching {
                    Json.parseToJsonElement(jsonString).jsonObject["id"]?.jsonPrimitive?.content?.toLongOrNull()
                }.getOrNull() ?: return
                quickShareDelivery.acknowledge(endpointId, id)
                return
            }

            syncScope.launch {
                try {
                    productRepository.applyReceivedSync(jsonString)
                    // Empfang und Transaktionsabschluss bestätigen, auch bei idempotenter Wiederholung.
                    if (payloadType == "fridge_items" && endpointId in authenticatedEndpoints) {
                        sendPayload(listOf(endpointId), """{"type":"fridge_ack","id":"${payload.id}"}""")
                    }
                    onSyncJsonReceived?.invoke(jsonString)
                } catch (error: Exception) {
                    Log.e(TAG, "Fehler beim Import des vertrauenswürdigen Sync-Payloads", error)
                }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            when (update.status) {
                PayloadTransferUpdate.Status.SUCCESS ->
                    Log.d(TAG, "Payload-Transfer erfolgreich abgeschlossen mit " + endpointId)
                PayloadTransferUpdate.Status.FAILURE ->
                    Log.w(TAG, "Payload-Transfer fehlgeschlagen mit " + endpointId)
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, connectionInfo: ConnectionInfo) {
            Log.d(TAG, "Verbindung initiiert mit " + connectionInfo.endpointName)
            connectionsClient.acceptConnection(endpointId, payloadCallback)
                .addOnFailureListener { error ->
                    Log.e(TAG, "Verbindung konnte nicht akzeptiert werden.", error)
                }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    connectedEndpoints.add(endpointId)
                    _connectedEndpointCount.value = connectedEndpoints.size
                    startTrustedHandshake(endpointId)
                }
                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED ->
                    Log.w(TAG, "P2P-Verbindung abgelehnt: " + endpointId)
                ConnectionsStatusCodes.STATUS_ERROR ->
                    Log.e(TAG, "Verbindungsfehler mit " + endpointId + ": " + result.status.statusMessage)
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedEndpoints.remove(endpointId)
            authenticatedEndpoints.remove(endpointId)
            outgoingHandshakes.keys
                .filter { it.startsWith(endpointId + "|") }
                .forEach(outgoingHandshakes::remove)
            incomingHandshakes.remove(endpointId)
            _connectedEndpointCount.value = connectedEndpoints.size
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val endpointName = info.endpointName
            val localEndpointName = Build.MANUFACTURER + " " + Build.MODEL
            connectionsClient.requestConnection(
                localEndpointName,
                endpointId,
                connectionLifecycleCallback
            ).addOnFailureListener { error ->
                Log.e(TAG, "Verbindung zu " + endpointName + " konnte nicht angefordert werden.", error)
            }
        }

        override fun onEndpointLost(endpointId: String) {
            Log.d(TAG, "Quick-Share-Peer verloren: " + endpointId)
        }
    }

    fun startAdvertising(endpointName: String = Build.MANUFACTURER + " " + Build.MODEL) {
        val options = AdvertisingOptions.Builder().setStrategy(STRATEGY).build()

        connectionsClient.startAdvertising(
            endpointName,
            SERVICE_ID,
            connectionLifecycleCallback,
            options
        ).addOnSuccessListener {
            _isAdvertising.value = true
        }.addOnFailureListener { error ->
            _isAdvertising.value = false
            Log.e(TAG, "Advertising konnte nicht gestartet werden.", error)
        }
    }

    fun startDiscovery() {
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()

        connectionsClient.startDiscovery(
            SERVICE_ID,
            endpointDiscoveryCallback,
            options
        ).addOnSuccessListener {
            _isDiscovering.value = true
        }.addOnFailureListener { error ->
            _isDiscovering.value = false
            Log.e(TAG, "Discovery konnte nicht gestartet werden.", error)
        }
    }

    fun sendDatabaseSync(jsonString: String) {
        if (jsonString.isBlank()) return

        val targets = authenticatedEndpoints.toList()
        if (targets.isEmpty()) {
            Log.w(TAG, "Kein vertrauenswürdiger Nearby-Peer für den Sync verbunden.")
            return
        }

        try {
            val packets = splitQuickSharePayload(jsonString, minOf(32 * 1024, ConnectionsClient.MAX_BYTES_DATA_SIZE))
            val outgoing = packets.map { Payload.fromBytes(it.toByteArray(StandardCharsets.UTF_8)) }
            val batch = quickShareDelivery.begin(targets, outgoing.map { it.id })
            syncScope.launch {
                kotlinx.coroutines.delay(60_000)
                quickShareDelivery.expire(batch)
            }
            for (packet in outgoing) {
                // Vor jedem Paket die weiterhin authentifizierten Geräte prüfen.
                val stillTrusted = targets.filter { authenticatedEndpoints.contains(it) }
                if (stillTrusted.isNotEmpty()) {
                    connectionsClient.sendPayload(stillTrusted, packet).addOnFailureListener {
                        Log.w(TAG, "Quick Share konnte ein Paket nicht senden.")
                    }
                }
            }
        } catch (error: Exception) {
            Log.e(TAG, "Quick-Share-Daten konnten nicht vollständig zum Senden vorbereitet werden.", error)
        }
    }

    private fun startTrustedHandshake(endpointId: String) {
        trustStore.trustedPeers().forEach { (peerId, secret) ->
            val nonce = randomNonce()
            outgoingHandshakes[handshakeKey(endpointId, peerId)] = OutgoingHandshake(peerId, secret, nonce)
            sendHandshake(
                endpointId,
                QuickShareHandshake(
                    phase = PHASE_HELLO,
                    senderId = trustStore.deviceId,
                    recipientId = peerId,
                    nonce = nonce,
                    proof = createProof(secret, listOf(PHASE_HELLO, trustStore.deviceId, peerId, nonce))
                )
            )
        }
    }

    private fun handleHandshake(endpointId: String, jsonString: String) {
        val handshake = runCatching {
            Json.decodeFromString<QuickShareHandshake>(jsonString)
        }.getOrElse { error ->
            Log.w(TAG, "Ungültiger Koppel-Handshake verworfen.", error)
            return
        }

        if (handshake.recipientId != trustStore.deviceId) return

        when (handshake.phase) {
            PHASE_HELLO -> handleHello(endpointId, handshake)
            PHASE_ACKNOWLEDGEMENT -> handleAcknowledgement(endpointId, handshake)
            PHASE_CONFIRM -> handleConfirmation(endpointId, handshake)
        }
    }

    private fun handleHello(endpointId: String, handshake: QuickShareHandshake) {
        val knownSecret = trustStore.trustedSecretFor(handshake.senderId)
        val secret = knownSecret ?: trustStore.pendingSecret() ?: return
        val expectedProof = createProof(
            secret,
            listOf(PHASE_HELLO, handshake.senderId, handshake.recipientId, handshake.nonce)
        )
        if (!MessageDigest.isEqual(expectedProof.toByteArray(), handshake.proof.toByteArray())) return

        if (knownSecret == null && !trustStore.acceptPendingPeer(handshake.senderId, secret)) return

        val ownNonce = randomNonce()
        incomingHandshakes[endpointId] = IncomingHandshake(
            peerId = handshake.senderId,
            secret = secret,
            nonce = handshake.nonce,
            peerNonce = ownNonce
        )
        sendHandshake(
            endpointId,
            QuickShareHandshake(
                phase = PHASE_ACKNOWLEDGEMENT,
                senderId = trustStore.deviceId,
                recipientId = handshake.senderId,
                nonce = handshake.nonce,
                peerNonce = ownNonce,
                proof = createProof(
                    secret,
                    listOf(
                        PHASE_ACKNOWLEDGEMENT,
                        trustStore.deviceId,
                        handshake.senderId,
                        handshake.nonce,
                        ownNonce
                    )
                )
            )
        )
    }

    private fun handleAcknowledgement(endpointId: String, handshake: QuickShareHandshake) {
        val pending = outgoingHandshakes[handshakeKey(endpointId, handshake.senderId)] ?: return
        if (pending.nonce != handshake.nonce) return

        val peerNonce = handshake.peerNonce ?: return
        val expectedProof = createProof(
            pending.secret,
            listOf(
                PHASE_ACKNOWLEDGEMENT,
                handshake.senderId,
                handshake.recipientId,
                handshake.nonce,
                peerNonce
            )
        )
        if (!MessageDigest.isEqual(expectedProof.toByteArray(), handshake.proof.toByteArray())) return

        outgoingHandshakes.remove(handshakeKey(endpointId, handshake.senderId))
        authenticatedEndpoints.add(endpointId)
        sendHandshake(
            endpointId,
            QuickShareHandshake(
                phase = PHASE_CONFIRM,
                senderId = trustStore.deviceId,
                recipientId = handshake.senderId,
                nonce = handshake.nonce,
                peerNonce = peerNonce,
                proof = createProof(
                    pending.secret,
                    listOf(
                        PHASE_CONFIRM,
                        trustStore.deviceId,
                        handshake.senderId,
                        handshake.nonce,
                        peerNonce
                    )
                )
            )
        )
        sendCurrentDatabaseSync()
    }

    private fun handleConfirmation(endpointId: String, handshake: QuickShareHandshake) {
        val pending = incomingHandshakes[endpointId] ?: return
        if (
            pending.peerId != handshake.senderId ||
            pending.nonce != handshake.nonce ||
            pending.peerNonce != handshake.peerNonce
        ) return

        val expectedProof = createProof(
            pending.secret,
            listOf(
                PHASE_CONFIRM,
                handshake.senderId,
                handshake.recipientId,
                handshake.nonce,
                pending.peerNonce
            )
        )
        if (!MessageDigest.isEqual(expectedProof.toByteArray(), handshake.proof.toByteArray())) return

        incomingHandshakes.remove(endpointId)
        authenticatedEndpoints.add(endpointId)
        sendCurrentDatabaseSync()
    }

    private fun sendCurrentDatabaseSync() {
        syncScope.launch {
            try {
                sendDatabaseSync(productRepository.exportDataForSync())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Quick-Share-Bestand konnte nicht vorbereitet werden.", error)
            }
        }
    }

    private fun sendHandshake(endpointId: String, handshake: QuickShareHandshake) {
        sendPayload(listOf(endpointId), Json.encodeToString(handshake))
    }

    private fun sendPayload(targets: List<String>, jsonString: String) {
        if (targets.isEmpty()) return

        connectionsClient.sendPayload(
            targets,
            Payload.fromBytes(jsonString.toByteArray(StandardCharsets.UTF_8))
        ).addOnFailureListener { error ->
            Log.e(TAG, "Nearby-Payload konnte nicht gesendet werden.", error)
        }
    }

    private fun handshakeKey(endpointId: String, peerId: String): String =
        endpointId + "|" + peerId

    private fun createProof(secret: ByteArray, values: List<String>): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret, "HmacSHA256"))
        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(mac.doFinal(values.joinToString("|").toByteArray(StandardCharsets.UTF_8)))
    }

    private fun randomNonce(): String {
        val nonce = ByteArray(NONCE_SIZE_BYTES)
        SecureRandom().nextBytes(nonce)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(nonce)
    }

    fun stopAll() {
        try {
            connectionsClient.stopAdvertising()
            connectionsClient.stopDiscovery()
            connectionsClient.stopAllEndpoints()
        } catch (error: Exception) {
            Log.e(TAG, "Fehler beim Stoppen von Nearby Connections", error)
        } finally {
            connectedEndpoints.clear()
            authenticatedEndpoints.clear()
            quickShareDelivery.begin(emptyList(), emptyList())
            outgoingHandshakes.clear()
            incomingHandshakes.clear()
            _isAdvertising.value = false
            _isDiscovering.value = false
            _connectedEndpointCount.value = 0
        }
    }
}

private const val HANDSHAKE_TYPE = "quick_share_handshake"
private const val PHASE_HELLO = "hello"
private const val PHASE_ACKNOWLEDGEMENT = "acknowledgement"
private const val PHASE_CONFIRM = "confirm"
private const val NONCE_SIZE_BYTES = 32

/**
 * Teilt ausschließlich FoodRadar-Vorratsdaten in vollständige, unabhängige JSON-
 * Nachrichten. Jedes Paket nutzt das bisherige Payload-Format, damit bestehende
 * Empfänger weiterhin einzelne Nachrichten verstehen. Keine UTF-8-Schnitte.
 * Wenn ein einzelner Datensatz zu groß ist, wird vor dem Senden abgebrochen.
 */
internal fun splitQuickSharePayload(jsonString: String, maxBytes: Int): List<String> {
    require(maxBytes > 0)
    if (jsonString.toByteArray(StandardCharsets.UTF_8).size <= maxBytes) {
        return listOf(jsonString)
    }

    val payload = Json.decodeFromString<FridgeItemsSyncPayload>(jsonString)
    require(payload.type == "fridge_items") { "Nicht unterstütztes großes Sync-Format." }

    val prefix = """{"type":"fridge_items","items":["""
    val suffix = "]}"
    val overhead = (prefix + suffix).toByteArray(StandardCharsets.UTF_8).size
    require(overhead <= maxBytes)
    val result = mutableListOf<String>()
    var packet = StringBuilder(prefix)
    var bytes = overhead
    var count = 0

    for (item in payload.items) {
        val encoded = Json.encodeToString(item)
        val itemBytes = encoded.toByteArray(StandardCharsets.UTF_8).size
        require(itemBytes <= maxBytes - overhead) {
            "Ein einzelner Quick-Share-Datensatz ist zu groß."
        }
        val commaBytes = if (count == 0) 0 else 1
        if (itemBytes > maxBytes - bytes - commaBytes) {
            result.add(packet.append(suffix).toString())
            packet = StringBuilder(prefix)
            bytes = overhead
            count = 0
        }
        if (count > 0) {
            packet.append(',')
            bytes++
        }
        packet.append(encoded)
        bytes += itemBytes
        count++
    }
    if (count > 0 || result.isEmpty()) result.add(packet.append(suffix).toString())
    return result
}
