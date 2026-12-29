package com.spoolstudio.app.data.remote.prusament

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.io.IOException

class PrusamentServiceTest {
    private lateinit var server: MockWebServer
    private lateinit var service: PrusamentService

    @Before fun setup() {
        server = MockWebServer().apply { start() }
        service = PrusamentService(server.url("/"))
    }

    @After fun cleanup() = server.shutdown()

    private fun page(data: String) = "<script>\n        var spoolData = '$data';\n var x = 'y';</script>"

    // Shortened from a real page.
    private val pcCarbonFiber = """{"ff_goods_id":17588,"country":"CZ","filament":{"color_name":"Black","color_rgb":"#262727","material":"PC Blend Carbon Fiber","name":"Prusament PC Blend Carbon Fiber Black 800g","photo_url":"https:\/\/prusa3d.factorify.cz\/a.jpg","grade":1,"he_min":275,"he_max":295,"hb_min":100,"hb_max":120},"length":286,"manufacture_date":"2026-04-16T13:07:00+02:00","ovality":2.3428571428571385,"weight":842,"spool_weight":278}"""

    @Test
    fun fetchesAndMapsSpool() = runBlocking {
        server.enqueue(MockResponse().setBody(page(pcCarbonFiber)))

        val spool = service.fetchSpool("da3ed46d9b")!!

        assertEquals("/spool/?spoolId=da3ed46d9b", server.takeRequest().path)
        assertEquals("da3ed46d9b", spool.spoolId)
        assertEquals("PC", spool.material)
        assertEquals("Blend CF", spool.variant)
        assertEquals("Black", spool.colorName)
        assertEquals("262727", spool.colorHex)
        assertEquals(842, spool.filamentWeightGrams)
        assertEquals(278, spool.emptySpoolWeightGrams)
        assertEquals(275, spool.minNozzleTemp)
        assertEquals(295, spool.maxNozzleTemp)
        assertEquals(100, spool.minBedTemp)
        assertEquals(120, spool.maxBedTemp)
        assertEquals("2026-04-16", spool.manufactureDate)
    }

    @Test
    fun unknownSpoolReturnsNull() = runBlocking {
        server.enqueue(MockResponse().setBody(page("false")))
        assertNull(service.fetchSpool("abc"))
    }

    @Test
    fun missingOptionalValuesStayNull() {
        val spool = parsePrusamentSpoolPage(page("""{"filament":{"material":"PLA","color_name":"Kid\'s Blue"}}"""), "a")!!
        assertEquals("Kid's Blue", spool.colorName)
        assertNull(spool.colorHex)
        assertNull(spool.filamentWeightGrams)
        assertNull(spool.manufactureDate)
    }

    @Test
    fun changedPageOrServerErrorIsReported() {
        assertThrows(IOException::class.java) { parsePrusamentSpoolPage("<html></html>", "a") }
        assertThrows(IOException::class.java) { parsePrusamentSpoolPage(page("{broken"), "a") }
        assertThrows(IOException::class.java) { parsePrusamentSpoolPage(page("{}"), "a") }
        server.enqueue(MockResponse().setResponseCode(503))
        assertThrows(IOException::class.java) { runBlocking { service.fetchSpool("a") } }
    }
}
