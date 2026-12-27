package com.example.myapplication

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.example.myapplication.data.MarketProductEntry
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.xml.parsers.DocumentBuilderFactory

class HardeningTest {
    private class Catalog : PagingSource<Int, MarketProductEntry>() {
        var read = 0
        var pages = 0
        override fun getRefreshKey(state: PagingState<Int, MarketProductEntry>) = null
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, MarketProductEntry> {
            val start = params.key ?: 0
            check(start == read && params.loadSize in 1..128)
            val end = minOf(20_513, start + params.loadSize)
            val rows = (start until end).map {
                val name = if (it == 20_512) "Apfel" else "Apfelmus"
                MarketProductEntry(id = it.toString(), receiptPattern = name, cleanName = name)
            }
            read = end
            pages++
            return LoadResult.Page(rows, null, end.takeIf { it < 20_513 })
        }
    }

    @Test fun lastPageCanWinAndTiesStayStable() = runBlocking {
        val catalog = Catalog()
        val top = catalog.bestMatches(100) {
            ReceiptImportSanitizer.calculateLevenshteinDistance("Apfel", it.cleanName)
        }
        assertEquals(20_513, catalog.read)
        assertTrue(catalog.pages > 160)
        assertEquals(listOf("20512") + (0..98).map(Int::toString), top.map { it.id })
        assertTrue(catalog.invalid)
    }

    @Test fun earlyStopDoesNotFetchNextPage() = runBlocking {
        val catalog = Catalog()
        catalog.visitDictionary { false }
        assertEquals(1, catalog.pages)
        assertTrue(catalog.invalid)
    }

    @Test fun tlsChecksHostAndRestrictsProtocols() {
        (SSLSocketFactory.getDefault().createSocket() as SSLSocket).use { socket ->
            configureImapTls(socket)
            assertEquals("HTTPS", socket.sslParameters.endpointIdentificationAlgorithm)
            assertEquals(socket.supportedProtocols.toSet().intersect(setOf("TLSv1.2", "TLSv1.3")),
                socket.enabledProtocols.toSet())
        }
    }

    @Test fun noFallbackToObsoleteProtocols() {
        val socket = mockk<SSLSocket>()
        every { socket.supportedProtocols } returns arrayOf("TLSv1", "TLSv1.1")
        assertThrows(SSLHandshakeException::class.java) { configureImapTls(socket) }
    }

    private fun xml(name: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(File("src/main/res/xml/$name.xml")).documentElement

    private fun verifyExclusions(root: Element) {
        val elements = root.getElementsByTagName("exclude")
        val actual = (0 until elements.length).map {
            val entry = elements.item(it) as Element
            entry.getAttribute("domain") + "/" + entry.getAttribute("path")
        }
        val required = setOf("sharedpref/email_fetch_prefs.xml", "sharedpref/settings.xml",
            "sharedpref/foodradar_billing_prefs.xml", "sharedpref/quick_share_trust.xml",
            "file/datastore/settings_datastore.preferences_pb")
        assertTrue(actual.containsAll(required))
        assertEquals(actual.size, actual.distinct().size)
    }

    @Test fun legacyBackup() = verifyExclusions(xml("backup_rules"))

    @Test fun cloudAndDeviceTransfer() {
        val root = xml("data_extraction_rules")
        for (tag in listOf("cloud-backup", "device-transfer")) {
            val sections = root.getElementsByTagName(tag)
            assertEquals(1, sections.length)
            verifyExclusions(sections.item(0) as Element)
        }
    }
}
