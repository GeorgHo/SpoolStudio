package com.spoolstudio.app.domain.models

/** Data of one physical Prusament spool as published on its prusament.com page. */
data class PrusamentSpool(
    val spoolId: String,
    val material: String,
    val variant: String,
    val colorName: String,
    val colorHex: String?,
    val filamentWeightGrams: Int?,
    val emptySpoolWeightGrams: Int?,
    val minNozzleTemp: Int?,
    val maxNozzleTemp: Int?,
    val minBedTemp: Int?,
    val maxBedTemp: Int?,
    /** ISO date, e.g. 2025-11-04. */
    val manufactureDate: String?
) {
    val pageUrl: String
        get() = "https://prusament.com/spool/?spoolId=$spoolId"
}

private val prusamentSpoolIdPattern = Regex("[0-9a-z]{1,64}")
private val prusamentUrlPattern = Regex(
    """^(?:https?://)?(?:www\.)?(prusament\.com|prusa\.io)(/[^?#]*)?(?:\?([^#]*))?(?:#.*)?$""",
    RegexOption.IGNORE_CASE
)

/**
 * Extracts the spool id from the content of a Prusament QR code, or returns null for other codes.
 *
 * Known forms are prusament.com/spool/<product>/<id>/, prusament.com/spool/?spoolId=<id> (both
 * optionally with a language prefix such as /cs/) and the short link prusa.io/s/<id>.
 */
fun parsePrusamentSpoolId(scannedText: String?): String? {
    val match = prusamentUrlPattern.matchEntire(scannedText?.trim().orEmpty()) ?: return null
    val host = match.groupValues[1].lowercase()
    val path = match.groupValues[2].split('/').filter { it.isNotBlank() }

    val rawId = if (host == "prusa.io") {
        path.takeIf { it.size == 2 && it[0].equals("s", ignoreCase = true) }?.get(1)
    } else {
        val spoolIndex = path.indexOfFirst { it.equals("spool", ignoreCase = true) }
        if (spoolIndex !in 0..1) return null
        match.groupValues[3]
            .split('&')
            .firstOrNull { it.substringBefore('=').equals("spoolId", ignoreCase = true) }
            ?.substringAfter('=', "")
            ?.takeIf { it.isNotBlank() }
            ?: path.drop(spoolIndex + 1).takeIf { it.size in 1..2 }?.last()
    }

    // prusament.com only finds lowercase ids.
    return rawId?.lowercase()?.takeIf(prusamentSpoolIdPattern::matches)
}

/** Splits a Prusament material such as "PC Blend Carbon Fiber" into "PC" and "Blend CF". */
fun splitPrusamentMaterial(rawMaterial: String): Pair<String, String> {
    val normalized = rawMaterial.trim()
        .replace(Regex("""carbon\s+fib(?:er|re)""", RegexOption.IGNORE_CASE), "CF")
        .replace(Regex("""glass\s+fib(?:er|re)""", RegexOption.IGNORE_CASE), "GF")
        .replace(Regex("""\s+"""), " ")
    return normalized.substringBefore(' ') to normalized.substringAfter(' ', "").ifBlank { "Basic" }
}

fun findSpoolForPrusament(spools: List<FilamentSpool>, spoolId: String): FilamentSpool? =
    spools.firstOrNull { spool ->
        spool.brand.trim().equals("Prusament", ignoreCase = true) &&
            spool.lotNr.orEmpty().trim().equals(spoolId, ignoreCase = true)
    }
