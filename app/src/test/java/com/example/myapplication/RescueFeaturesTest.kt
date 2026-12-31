package com.example.myapplication

import android.util.Log
import com.example.myapplication.data.*
import com.example.myapplication.ui.rescueStock
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RescueFeaturesTest {
    @Test fun anonymizedOnly() {
        mockkStatic(Log::class)
        try {
            every { Log.d(any(), any()) } returns 0
            AppLogger.clear()
            AppLogger.log("Info")
            assertEquals("", AppLogger.exportAnonymizedErrorLogs())
            AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT,
                "Max Müller mail@test.de /home/max/BON-478.txt 192.168.1.2 imap.intern")
            AppLogger.log(AppLogger.Level.ERROR, AppLogger.Category.DB,
                "IOException\nKonto DE991234 5678, [fe80::1] Anna")
            assertEquals("1 × [WARN] [IMPORT] [maskiert]\n1 × [ERROR] [DB] IOException",
                AppLogger.exportAnonymizedErrorLogs())
        } finally {
            AppLogger.clear()
            unmockkStatic(Log::class)
        }
    }

    private val stock = ShoppingItem(name = "Bio Milch", unit = "L", category = "Kühlung", urgency = "STOCK", quantity = 2)

    @Test fun matchOnlyPendingStock() {
        assertTrue(sameStockLine(stock, stock.copy(name = " bio  MILCH ", unit = "l")))
        listOf(stock.copy(category = "Andere"), stock.copy(unit = "ml"), stock.copy(name = "Milch"),
            stock.copy(urgency = "NORMAL"), stock.copy(isChecked = true), stock.copy(store = "Markt"))
            .forEach { assertFalse(sameStockLine(stock, it)) }
    }

    @Test fun addQuantitiesAndPreserveExistingMetadata() = runBlocking {
        val dao = mockk<FridgeItemDao>()
        val saved = stock.copy(note = "Bio", isFavorite = true)
        coEvery { dao.pendingStock() } returns listOf(saved)
        coEvery { dao.updateShoppingItem(any()) } just Runs
        coEvery { dao.addStock(any()) } coAnswers { callOriginal() }
        dao.addStock(stock.copy(id = "other", quantity = 3))
        coVerify(exactly = 1) { dao.updateShoppingItem(saved.copy(quantity = 5)) }
        coVerify(exactly = 0) { dao.insertShoppingItem(any()) }
    }

    @Test fun sevenDayWindowAndEstimates() {
        val now = 900_000_000L
        val item = ConsumedItem(name = "Milch", unit = "ml", quantity = 500.0, category = "Milch", consumeDate = now)
        val balance = StatisticsHelper.weeklyBalance(listOf(item, item.copy(unit = "Stk.", quantity = 2.0,
            consumeDate = now - 604_799_999L), item.copy(consumeDate = now + 1),
            item.copy(consumeDate = now - 604_800_000L), item.copy(quantity = 0.0),
            item.copy(name = "Shampoo")), now)
        assertEquals(StatisticsHelper.WeekBalance(2, 4.0, 2.0), balance)
        assertEquals(StatisticsHelper.WeekBalance(0, 0.0, 0.0), StatisticsHelper.weeklyBalance(emptyList(), now))
    }

    @Test fun rescueInventory() {
        val a = FridgeItem(name = "Apfel", expiryDate = 2L)
        val b = FridgeItem(name = "Brot", expiryDate = 1L)
        assertEquals(listOf(b, a), rescueStock(listOf(a, a.copy(isDeleted = true), a.copy(quantity = 0.0),
            a.copy(name = "Katzenfutter"), b)))
    }

    @Test fun widgetRejectsStaleAndRepeatedTaps() = runBlocking {
        val dao = mockk<FridgeItemDao>()
        val row = FridgeItem(name = "Brot", expiryDate = 2L, quantity = 3.0, lastModified = 4L)
        coEvery { dao.consumeFromWidget(any(), any()) } coAnswers { callOriginal() }
        coEvery { dao.getItemById(row.id) } returns row
        coEvery { dao.insertConsumedItem(any()) } just Runs
        coEvery { dao.deleteItem(row) } answers { row.isDeleted = true }
        dao.consumeFromWidget(row.id, 1L)
        assertFalse(row.isDeleted)
        repeat(2) { dao.consumeFromWidget(row.id, 4L) }
        assertTrue(row.isDeleted)
        coVerify(exactly = 1) { dao.insertConsumedItem(match { it.quantity == 3.0 }) }
    }
}
