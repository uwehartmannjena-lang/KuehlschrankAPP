package com.example.myapplication

import android.util.Log
import com.example.myapplication.data.*
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class OpenFoodFactsRepositoryTest {

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun namelessHitDoesNotAbortAndQueriesNextSource() = runBlocking {
        val api = mockk<OpenFoodFactsApi>()
        val prod1 = ProductData(
            productName = null,
            productNameDe = null,
            imageFrontUrl = "http://img1",
            marke = "BrandA"
        )
        val resp1 = ProductResponse(status = 1, product = prod1)

        val prod2 = ProductData(
            productName = "Test Item",
            productNameDe = "Test Item",
            marke = "BrandA"
        )
        val resp2 = ProductResponse(status = 1, product = prod2)

        coEvery { api.getProduktResponseByUrl(any()) } answers {
            val url = arg<String>(0)
            if (url.contains("world.openfoodfacts.org")) {
                Response.success(resp1)
            } else if (url.contains("world.openproductsfacts.org")) {
                Response.success(resp2)
            } else {
                Response.success(ProductResponse(status = 0, product = null))
            }
        }

        val repo = OpenFoodFactsRepository(api = api, usdaFoodDataRepository = null)
        val result = repo.getProductByBarcode("1234567890123")

        assertTrue(result.isSuccess)
        val product = result.getOrNull()
        assertEquals("Test Item", product?.resolvedProductNameOnly())
        assertEquals("http://img1", product?.imageFrontUrl)
    }
}
