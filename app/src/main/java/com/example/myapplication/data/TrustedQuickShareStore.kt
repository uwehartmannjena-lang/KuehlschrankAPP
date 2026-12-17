// FIX: Sicherer Koppel-Ablauf für den vertrauenswürdigen Quick-Share-Sync integriert
package com.example.myapplication.data

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import java.util.UUID

class TrustedQuickShareStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    val deviceId: String
        get() = preferences.getString(KEY_DEVICE_ID, null)
            ?: UUID.randomUUID().toString().also {
                preferences.edit().putString(KEY_DEVICE_ID, it).apply()
            }

    fun createPairingCode(): String {
        val secret = ByteArray(32).also(SecureRandom()::nextBytes)
        preferences.edit()
            .putString(KEY_PENDING_SECRET, encode(secret))
            .putLong(KEY_PENDING_CREATED_AT, System.currentTimeMillis())
            .apply()
        return deviceId + ":" + encode(secret)
    }

    fun importPairingCode(pairingCode: String): Boolean {
        val parts = pairingCode.trim().split(":", limit = 2)
        if (parts.size != 2 || parts[0].isBlank() || parts[0] == deviceId) return false

        val secret = decode(parts[1]) ?: return false
        if (secret.size != SECRET_SIZE_BYTES) return false

        saveTrustedPeer(parts[0], secret)
        return true
    }

    fun trustedSecretFor(peerId: String): ByteArray? =
        preferences.getStringSet(KEY_TRUSTED_PEERS, emptySet())
            ?.firstOrNull { it.substringBefore(SEPARATOR) == peerId }
            ?.substringAfter(SEPARATOR, "")
            ?.let(::decode)

    fun pendingSecret(): ByteArray? {
        val createdAt = preferences.getLong(KEY_PENDING_CREATED_AT, 0L)
        if (createdAt == 0L || System.currentTimeMillis() - createdAt > PENDING_VALIDITY_MS) return null
        return preferences.getString(KEY_PENDING_SECRET, null)?.let(::decode)
    }

    fun trustedPeers(): Map<String, ByteArray> =
        preferences.getStringSet(KEY_TRUSTED_PEERS, emptySet())
            .orEmpty()
            .mapNotNull { entry ->
                val peerId = entry.substringBefore(SEPARATOR)
                val secret = decode(entry.substringAfter(SEPARATOR, ""))
                peerId.takeIf { it.isNotBlank() }?.let { id -> secret?.let { id to it } }
            }
            .toMap()

    fun acceptPendingPeer(peerId: String, secret: ByteArray): Boolean {
        if (peerId.isBlank() || !isPendingSecret(secret)) return false
        saveTrustedPeer(peerId, secret)
        preferences.edit()
            .remove(KEY_PENDING_SECRET)
            .remove(KEY_PENDING_CREATED_AT)
            .apply()
        return true
    }

    private fun isPendingSecret(secret: ByteArray): Boolean {
        val createdAt = preferences.getLong(KEY_PENDING_CREATED_AT, 0L)
        if (createdAt == 0L || System.currentTimeMillis() - createdAt > PENDING_VALIDITY_MS) return false
        val pendingSecret = preferences.getString(KEY_PENDING_SECRET, null)?.let(::decode) ?: return false
        return pendingSecret.contentEquals(secret)
    }

    private fun saveTrustedPeer(peerId: String, secret: ByteArray) {
        val updatedPeers = preferences.getStringSet(KEY_TRUSTED_PEERS, emptySet())
            .orEmpty()
            .filterNot { it.substringBefore(SEPARATOR) == peerId }
            .toMutableSet()
            .apply { add(peerId + SEPARATOR + encode(secret)) }

        preferences.edit().putStringSet(KEY_TRUSTED_PEERS, updatedPeers).apply()
    }

    private fun encode(value: ByteArray): String =
        Base64.encodeToString(value, Base64.NO_WRAP or Base64.URL_SAFE)

    private fun decode(value: String): ByteArray? =
        runCatching {
            Base64.decode(value, Base64.NO_WRAP or Base64.URL_SAFE)
        }.getOrNull()

    private companion object {
        private const val PREFERENCES_NAME = "quick_share_trust"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_PENDING_SECRET = "pending_secret"
        private const val KEY_PENDING_CREATED_AT = "pending_created_at"
        private const val KEY_TRUSTED_PEERS = "trusted_peers"
        private const val SEPARATOR = "|"
        private const val SECRET_SIZE_BYTES = 32
        private const val PENDING_VALIDITY_MS = 10 * 60 * 1000L
    }
}
