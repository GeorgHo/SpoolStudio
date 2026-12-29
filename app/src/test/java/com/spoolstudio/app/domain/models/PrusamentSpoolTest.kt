package com.spoolstudio.app.domain.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrusamentSpoolTest {
    @Test
    fun parsesKnownUrlForms() {
        mapOf(
            "https://prusament.com/spool/17705/5b1a183b26/" to "5b1a183b26",
            "https://prusament.com/spool/17705/5b1a183b26/?range=4" to "5b1a183b26",
            "https://prusament.com/cs/spool/19591/599d7dba02" to "599d7dba02",
            "https://prusament.com/spool/?spoolId=c6974284da" to "c6974284da",
            "http://www.prusament.com/spool?foo=1&spoolId=1557811#x" to "1557811",
            "HTTPS://PRUSAMENT.COM/SPOOL/19591/599D7DBA02" to "599d7dba02",
            "https://prusa.io/s/1557811" to "1557811",
            " prusa.io/s/1557811\n" to "1557811"
        ).forEach { (url, id) -> assertEquals(url, id, parsePrusamentSpoolId(url)) }
    }

    @Test
    fun rejectsOtherCodes() {
        listOf(
            null, "", "5b1a183b26", "https://prusament.com/", "https://prusament.com/spool/",
            "https://prusament.com/materials/pla/", "https://prusa.io/other",
            "https://evil.example/prusament.com/spool/1/abc/", "https://prusament.com.evil.example/spool/1/abc/",
            "https://prusament.com/spool/?spoolId=a%26b"
        ).forEach { assertNull(it, parsePrusamentSpoolId(it)) }
    }

    @Test
    fun splitsMaterialAndVariant() {
        assertEquals("PLA" to "Basic", splitPrusamentMaterial("PLA"))
        assertEquals("PLA" to "Blend", splitPrusamentMaterial("PLA Blend"))
        assertEquals("PC" to "Blend CF", splitPrusamentMaterial("PC Blend Carbon Fiber"))
        assertEquals("PP" to "GF", splitPrusamentMaterial("PP Glass Fiber"))
    }

    @Test
    fun findsExistingSpoolByLotNumberOnlyForPrusament() {
        fun spool(id: Int, brand: String) = FilamentSpool(
            id = id, material = "PLA", variant = "Basic", brand = brand, colorHex = "FFFFFF",
            minTemp = 190, maxTemp = 220, bedMinTemp = 40, bedMaxTemp = 65,
            spoolmanName = "Test", lotNr = "5B1A183B26"
        )
        val spools = listOf(spool(1, "Generic"), spool(2, "Prusament"))
        assertEquals(2, findSpoolForPrusament(spools, "5b1a183b26")?.id)
        assertNull(findSpoolForPrusament(spools, "other"))
    }
}
