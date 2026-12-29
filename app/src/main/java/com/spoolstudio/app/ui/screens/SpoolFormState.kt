package com.spoolstudio.app.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.spoolstudio.app.domain.models.FilamentSpool
import com.spoolstudio.app.domain.models.Material
import com.spoolstudio.app.domain.models.OpenSpoolData
import com.spoolstudio.app.domain.models.PrusamentSpool
import com.spoolstudio.app.domain.models.normalizeCardUid
import com.spoolstudio.app.ui.SpoolMode
import com.spoolstudio.app.ui.SpoolmanSaveRequest
import com.spoolstudio.app.utils.suggestColorName
import com.spoolstudio.app.utils.suggestHexFromName

class SpoolFormState(private val defaultMaterial: Material) {
    var colorHex by mutableStateOf<String?>(null)
    // Backward-compatible request property: this is Spoolman's filament.name, not a color label.
    var colorName by mutableStateOf("")
    var filamentType by mutableStateOf("PLA")
    var customMaterial by mutableStateOf("")
    var materialModifier by mutableStateOf("")
    var variant by mutableStateOf("Basic")
    var brand by mutableStateOf("Generic")
    var customBrand by mutableStateOf("")
    var location by mutableStateOf("")
    var customLocation by mutableStateOf("")
    var minTemp by mutableStateOf(defaultMaterial.defaultMinTemp.toString())
    var maxTemp by mutableStateOf(defaultMaterial.defaultMaxTemp.toString())
    var bedMinTemp by mutableStateOf(defaultMaterial.defaultBedMinTemp.toString())
    var bedMaxTemp by mutableStateOf(defaultMaterial.defaultBedMaxTemp.toString())
    var lotNr by mutableStateOf("")
    var comment by mutableStateOf("Created by Spool Studio")
    var remainingWeight by mutableStateOf("")
    var emptySpoolWeight by mutableStateOf("")
    var colorHexInput by mutableStateOf("")
    var colorNameWasManuallyEdited by mutableStateOf(false)
    var isHexManuallySet by mutableStateOf(false)
    var pendingCardUid by mutableStateOf<String?>(null)
    var initialWeight by mutableStateOf<Float?>(null)

    fun editFilamentName(name: String) {
        colorName = name
        colorNameWasManuallyEdited = true
    }

    fun editFilamentNameWithColorLookup(name: String, originalHex: String?, originalHexWasManual: Boolean) {
        editFilamentName(name)
        val matchedHex = suggestHexFromName(name, exactOnly = true)
        colorHex = matchedHex ?: originalHex
        colorHexInput = colorHex.orEmpty()
        isHexManuallySet = matchedHex == null && originalHexWasManual
    }

    fun applyAutomaticFilamentName() {
        if (!colorNameWasManuallyEdited) {
            colorName = suggestColorName(colorHex)
        }
    }

    fun clearLocation() {
        location = ""
        customLocation = ""
    }

    fun resetForNewSpool() {
        colorHex = null
        colorName = ""
        filamentType = "PLA"
        customMaterial = ""
        materialModifier = ""
        variant = "Basic"
        brand = "Generic"
        customBrand = ""
        clearLocation()
        minTemp = defaultMaterial.defaultMinTemp.toString()
        maxTemp = defaultMaterial.defaultMaxTemp.toString()
        bedMinTemp = defaultMaterial.defaultBedMinTemp.toString()
        bedMaxTemp = defaultMaterial.defaultBedMaxTemp.toString()
        lotNr = ""
        comment = "Created by Spool Studio"
        remainingWeight = ""
        emptySpoolWeight = ""
        colorHexInput = ""
        colorNameWasManuallyEdited = false
        isHexManuallySet = false
        pendingCardUid = null
        initialWeight = null
    }

    fun isRemainingWeightValid(): Boolean =
        isRemainingWeightValid(remainingWeight)

    fun isValid(): Boolean =
        isSpoolFormValid(variant, brand, customBrand, filamentType, customMaterial, remainingWeight, emptySpoolWeight)

    fun validationMessage(): String? =
        spoolFormValidationMessage(variant, brand, customBrand, filamentType, customMaterial, remainingWeight, emptySpoolWeight)

    fun buildSaveRequest(spoolMode: SpoolMode, selectedSpool: FilamentSpool?): SpoolmanSaveRequest =
        buildSpoolmanSaveRequest(
            filamentType = filamentType,
            customMaterial = customMaterial,
            materialModifier = materialModifier,
            variant = variant,
            brand = brand,
            customBrand = customBrand,
            location = location,
            customLocation = customLocation,
            colorHex = colorHex,
            colorName = colorName,
            minTemp = minTemp,
            maxTemp = maxTemp,
            bedMinTemp = bedMinTemp,
            bedMaxTemp = bedMaxTemp,
            lotNr = lotNr,
            comment = comment,
            remainingWeight = remainingWeight,
            emptySpoolWeight = emptySpoolWeight,
            spoolMode = spoolMode,
            selectedSpool = selectedSpool,
            cardUid = pendingCardUid,
            initialWeight = initialWeight
        )

    fun buildOpenSpoolTagData(spoolMode: SpoolMode, selectedSpool: FilamentSpool?): OpenSpoolData? =
        buildOpenSpoolTagData(
            filamentType = filamentType,
            customMaterial = customMaterial,
            materialModifier = materialModifier,
            variant = variant,
            brand = brand,
            customBrand = customBrand,
            colorHex = colorHex,
            minTemp = minTemp,
            maxTemp = maxTemp,
            bedMinTemp = bedMinTemp,
            bedMaxTemp = bedMaxTemp,
            lotNr = lotNr,
            spoolMode = spoolMode,
            selectedSpool = selectedSpool
        )

    fun applyPrusamentSpool(spool: PrusamentSpool) {
        resetForNewSpool()
        brand = "Prusament"
        filamentType = spool.material
        variant = spool.variant
        colorHex = spool.colorHex
        colorHexInput = spool.colorHex.orEmpty()
        if (spool.colorName.isNotBlank()) {
            editFilamentName(spool.colorName)
        } else {
            applyAutomaticFilamentName()
        }

        spool.minNozzleTemp?.let { minTemp = it.toString() }
        spool.maxNozzleTemp?.let { maxTemp = it.toString() }
        spool.minBedTemp?.let { bedMinTemp = it.toString() }
        spool.maxBedTemp?.let { bedMaxTemp = it.toString() }

        initialWeight = spool.filamentWeightGrams?.toFloat()
        remainingWeight = spool.filamentWeightGrams?.toString().orEmpty()
        emptySpoolWeight = spool.emptySpoolWeightGrams?.toString().orEmpty()

        // The spool id identifies this physical spool, so a repeated scan can find it again.
        lotNr = spool.spoolId
        comment = listOfNotNull(
            spool.pageUrl,
            spool.manufactureDate?.let { "Manufactured $it" }
        ).joinToString("\n")
    }

    fun applyBambuRfidData(data: BambuRfidFormData, suggestedColorName: String) {
        data.material?.let {
            filamentType = it
            customMaterial = ""
            materialModifier = ""
        }

        variant = data.normalizedVariant

        data.colorHex?.let { hex ->
            colorHex = hex
            colorHexInput = hex
            isHexManuallySet = false
            if (!colorNameWasManuallyEdited) {
                colorName = if (suggestedColorName.isNotBlank()) suggestedColorName else "#$hex"
            }
        }

        brand = "Bambu Lab"
        customBrand = ""
        initialWeight = null
        data.spoolWeightGrams?.let { remainingWeight = it.toString() }

        data.minHotend?.let { minTemp = it.toString() }
        data.maxHotend?.let { maxTemp = it.toString() }

        data.bedTemp?.let { temp ->
            if (temp > 0) {
                bedMinTemp = (temp - 10).coerceAtLeast(0).toString()
                bedMaxTemp = (temp + 10).toString()
            }
        }

        pendingCardUid = normalizeCardUid(data.uid).takeIf { it.isNotBlank() }
    }
}
