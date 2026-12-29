package com.spoolstudio.app.ui

data class SpoolmanSaveRequest(
    val material: String,
    val variant: String,
    val materialModifier: String = "",
    val allowMaterialModifier: Boolean = true,
    val brand: String,
    val location: String,
    val colorHex: String?,
    val colorName: String,
    val minTemp: String,
    val maxTemp: String,
    val bedMinTemp: String,
    val bedMaxTemp: String,
    val lotNr: String,
    val comment: String,
    val remainingWeight: String,
    val emptySpoolWeight: String,
    val existingSpoolId: Int?,
    val cardUid: String? = null,
    /** Net filament weight of the full spool, if known. Only used when creating a spool. */
    val initialWeight: Float? = null
)
