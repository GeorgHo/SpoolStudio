package com.spoolstudio.app.ui.screens

import com.spoolstudio.app.domain.models.Material
import com.spoolstudio.app.domain.models.PrusamentSpool
import com.spoolstudio.app.ui.SpoolMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrusamentFormTest {
    private val spool = PrusamentSpool(
        spoolId = "c6974284da", material = "PETG", variant = "Basic", colorName = "Prusa Galaxy Black",
        colorHex = "3D3E3D", filamentWeightGrams = 1050, emptySpoolWeightGrams = 186,
        minNozzleTemp = 240, maxNozzleTemp = 260, minBedTemp = 70, maxBedTemp = 90,
        manufactureDate = "2025-01-05"
    )

    @Test
    fun scannedSpoolReplacesFormAndBuildsCreateRequest() {
        val form = SpoolFormState(Material("PLA", 190, 220, 40, 65)).apply {
            materialModifier = "Plus"
            location = "Shelf"
            pendingCardUid = "AABB"
            applyPrusamentSpool(spool)
            applyAutomaticFilamentName()
        }

        assertTrue(form.isValid())
        val request = form.buildSaveRequest(SpoolMode.CREATE, null)
        assertEquals("Prusament", request.brand)
        assertEquals("PETG", request.material)
        assertEquals("", request.materialModifier)
        assertEquals("Prusa Galaxy Black", request.colorName)
        assertEquals("3D3E3D", request.colorHex)
        assertEquals("1050", request.remainingWeight)
        assertEquals(1050f, request.initialWeight)
        assertEquals("186", request.emptySpoolWeight)
        assertEquals("240", request.minTemp)
        assertEquals("90", request.bedMaxTemp)
        assertEquals("c6974284da", request.lotNr)
        assertEquals("", request.location)
        assertNull(request.cardUid)
        assertEquals(
            "https://prusament.com/spool/?spoolId=c6974284da\nManufactured 2025-01-05",
            request.comment
        )

        form.resetForNewSpool()
        assertNull(form.initialWeight)
    }
}
