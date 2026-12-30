package com.example.myapplication

import com.example.myapplication.data.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class FoodRadarSyncTest {
    private val original = FridgeItem(name = "Sahne", householdId = "A", barcode = "123",
        purchaseDate = 1L, lastModified = 2L, receiptId = "bon", notes = "privat")

    @Test fun isolatedDeletionMarker() {
        val marker = original.toQuickShareDeletionMarker()
        assertTrue(marker.isDeleted)
        assertEquals(original.id, marker.id)
        assertEquals(original.householdId, marker.householdId)
        assertEquals(original.lastModified, marker.lastModified)
        assertTrue(marker.notes.isEmpty())
        assertNull(marker.receiptId)
    }

    @Test fun utf8RoundTripAndOversizedRow() {
        val rows = (1..12).map { original.copy(id = it.toString(), notes = "🌿Ö漢".repeat(700)) }
        val input = Json.encodeToString(FridgeItemsSyncPayload("fridge_items", rows))
        val parts = splitQuickSharePayload(input, 32768)
        assertTrue(parts.size > 1)
        assertTrue(parts.all { it.toByteArray().size <= 32768 })
        assertEquals(rows, parts.flatMap { Json.decodeFromString<FridgeItemsSyncPayload>(it).items })
        assertTrue(runCatching { splitQuickSharePayload(input, 128) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun ackNeedsMatchingEndpointAndPacket() {
        val tracker = DeliveryTracker()
        val first = tracker.begin(listOf("A","B"), listOf(1L,2L))
        tracker.acknowledge("A", 1)
        tracker.acknowledge("A", 1)
        tracker.acknowledge("C", 1)
        tracker.acknowledge("B", 1)
        assertEquals(DeliveryProgress(2,4), tracker.progress.value)
        tracker.begin(listOf("B"), listOf(3L))
        tracker.expire(first)
        tracker.acknowledge("B", 2)
        assertEquals(DeliveryProgress(0,1), tracker.progress.value)
    }

    @Test fun cleanupProtectsSourceAndChecksPreview() {
        val other = original.copy(id = "other", quantity = 2.0)
        fun groups(second: FridgeItem) = InventoryCleanupHelper.buildDuplicateGroups(
            listOf(original, second), emptyMap()
        )
        assertTrue(groups(other.copy(householdId = "B")).isEmpty())
        assertTrue(groups(other.copy(barcode = "456")).isEmpty())
        assertTrue(groups(other.copy(receiptId = "different")).isEmpty())
        assertTrue(groups(other.copy(expiryDate = 20L)).isEmpty())
        val preview = groups(other)
        assertEquals(3.0, preview.single().mergedQuantity, 0.001)
        val current = listOf(original, other.copy(lastModified = 3L)).associateBy { it.id }
        assertTrue(runCatching {
            InventoryCleanupHelper.validatePreview(current, emptyList(), preview)
        }.exceptionOrNull() is CleanupConflictException)
    }

    @Test fun mailboxEpochAndUidSeparateReceipts() {
        fun id(account: String, epoch: Long, uid: Long) =
            EmailFetchWorker.mailKey("mail.example", account, epoch, uid)
        assertEquals(4, setOf(id("a",1,1), id("b",1,1), id("a",2,1), id("a",1,2)).size)
    }
}
