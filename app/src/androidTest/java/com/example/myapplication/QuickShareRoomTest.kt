package com.example.myapplication

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.FridgeItemDao
import com.example.myapplication.data.toQuickShareDeletionMarker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickShareRoomTest {
    @Test fun twoIsolatedInventories() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun device() = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val first = device()
        val second = device()
        try {
            val a = first.fridgeItemDao()
            val b = second.fridgeItemDao()
            suspend fun sync(from: FridgeItemDao, to: FridgeItemDao) =
                to.applyQuickShareItems(from.getFridgeItemsForQuickShare().map {
                    if (it.isDeleted) it.toQuickShareDeletionMarker() else it
                })
            // FIX: quantity als Double übergeben
            val item = FridgeItem(name = "Milch", importHash = "h", householdId = "A", quantity = 3.0)
            a.insertItem(item)
            assertEquals(1, sync(a,b))
            a.deleteItem(item)
            assertEquals(0, sync(b,a))
            assertEquals(1, sync(a,b))
            assertTrue(b.getAllFridgeItemsSync().isEmpty())
            assertEquals("Milch", b.getItemById(item.id)?.name)
            a.insertItem(item)
            assertEquals(1, sync(a,b))
            assertEquals(3.0, b.getAllFridgeItemsSync().single().quantity, 0.0001)
            val newer = b.getAllFridgeItemsSync().single().lastModified + 1
            val collision = item.copy(id = "another", lastModified = newer)
            assertEquals(0, b.applyQuickShareItems(listOf(collision)))
            assertEquals(item.id, b.getAllFridgeItemsSync().single().id)
            assertEquals(0, b.applyQuickShareItems(listOf(collision.copy(id = item.id, householdId = "B"))))
            a.updateItem(item.copy(quantity = 1.0))
            assertEquals(1, sync(a,b))
            a.insertItem(item)
            assertEquals(1, sync(a,b))
            assertEquals(3.0, b.getAllFridgeItemsSync().single().quantity, 0.0001)
            a.deleteAll()
            assertTrue(a.getFridgeItemsForQuickShare().isEmpty())
            assertEquals(1, a.restoreInventory(listOf(item)))
            assertEquals(0, a.restoreInventory(listOf(collision)))
        } finally {
            first.close()
            second.close()
        }
    }
}
