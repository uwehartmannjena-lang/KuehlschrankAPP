package com.example.myapplication

import com.example.myapplication.data.ReceiptTextReanalysisPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptTextReanalysisPolicyTest {
    @Test
    fun noExplicitKeyKeepsTheRequestLocal() {
        assertNull(ReceiptTextReanalysisPolicy.explicitCloudKey(null))
        assertNull(ReceiptTextReanalysisPolicy.explicitCloudKey(" "))
        assertEquals("dummy-explicit-key", ReceiptTextReanalysisPolicy.explicitCloudKey("dummy-explicit-key"))
    }

    @Test
    fun successfulLocalModelDoesNotCallCloud() = runBlocking {
        var cloudCalls = 0
        val result = ReceiptTextReanalysisPolicy.chooseResponse(
            allowCloudFallback = false,
            local = { "local result" },
            cloud = { cloudCalls++; "cloud result" }
        )
        assertEquals("local result", result)
        assertEquals(0, cloudCalls)
    }

    @Test
    fun unavailableLocalModelDoesNotCallCloudEvenIfCloudClientCouldRespond() = runBlocking {
        var cloudCalls = 0
        val result = ReceiptTextReanalysisPolicy.chooseResponse(
            allowCloudFallback = false,
            local = { "" },
            cloud = { cloudCalls++; "cloud result" }
        )
        assertEquals("", result)
        assertEquals(0, cloudCalls)
    }

    @Test
    fun whitespaceResponseDoesNotCallCloudInLocalMode() = runBlocking {
        var cloudCalls = 0
        val result = ReceiptTextReanalysisPolicy.chooseResponse(
            allowCloudFallback = false,
            local = { "  \n " },
            cloud = { cloudCalls++; "cloud result" }
        )
        assertEquals("", result)
        assertEquals(0, cloudCalls)
    }

    @Test
    fun explicitCloudRequestStillPrefersLocalModel() = runBlocking {
        var cloudCalls = 0
        val result = ReceiptTextReanalysisPolicy.chooseResponse(
            allowCloudFallback = true,
            local = { "local result" },
            cloud = { cloudCalls++; "cloud result" }
        )
        assertEquals("local result", result)
        assertEquals(0, cloudCalls)
    }

    @Test
    fun explicitlyAllowedFallbackCallsCloudOnceWhenLocalModelUnavailable() = runBlocking {
        var cloudCalls = 0
        val result = ReceiptTextReanalysisPolicy.chooseResponse(
            allowCloudFallback = true,
            local = { "" },
            cloud = { cloudCalls++; "cloud result" }
        )
        assertEquals("cloud result", result)
        assertEquals(1, cloudCalls)
    }

    @Test
    fun emptyExplicitCloudResponseStillReturnsEmptyForOfflineParser() = runBlocking {
        var cloudCalls = 0
        val result = ReceiptTextReanalysisPolicy.chooseResponse(
            allowCloudFallback = true,
            local = { "" },
            cloud = { cloudCalls++; "" }
        )
        assertEquals("", result)
        assertEquals(1, cloudCalls)
    }
}
