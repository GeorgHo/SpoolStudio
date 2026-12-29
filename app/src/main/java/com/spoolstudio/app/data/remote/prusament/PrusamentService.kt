package com.spoolstudio.app.data.remote.prusament

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.spoolstudio.app.domain.models.PrusamentSpool
import com.spoolstudio.app.domain.models.splitPrusamentMaterial
import com.spoolstudio.app.utils.normalizeHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class PrusamentService(
    private val baseUrl: HttpUrl = "https://prusament.com/".toHttpUrl(),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    /** Returns null if prusament.com does not know the spool. */
    suspend fun fetchSpool(spoolId: String): PrusamentSpool? = withContext(Dispatchers.IO) {
        val url = baseUrl.newBuilder()
            .addPathSegments("spool/")
            .addQueryParameter("spoolId", spoolId)
            .build()

        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("prusament.com returned HTTP ${response.code}")
            parsePrusamentSpoolPage(response.body?.string().orEmpty(), spoolId)
        }
    }
}

private data class SpoolDataDto(
    val filament: FilamentDto?,
    val weight: Double?,
    val spool_weight: Double?,
    val manufacture_date: String?
)

private data class FilamentDto(
    val color_name: String?,
    val color_rgb: String?,
    val material: String?,
    val he_min: Double?,
    val he_max: Double?,
    val hb_min: Double?,
    val hb_max: Double?
)

private val spoolDataStart = Regex("""var\s+spoolData\s*=\s*'""")
private val isoDate = Regex("""^\d{4}-\d{2}-\d{2}""")

/**
 * There is no public API. The page embeds the data as `var spoolData = '{...}';`, and as
 * `'false'` for an unknown spool, in which case this returns null.
 */
internal fun parsePrusamentSpoolPage(html: String, spoolId: String): PrusamentSpool? {
    val start = spoolDataStart.find(html)?.range?.last?.plus(1)
        ?: throw IOException("Unexpected prusament.com page format")
    val end = html.indexOf("';", start)
    if (end < 0) throw IOException("Unexpected prusament.com page format")

    val json = html.substring(start, end).replace("\\'", "'")
    if (json == "false" || json == "null" || json.isBlank()) return null

    val data = try {
        Gson().fromJson(json, SpoolDataDto::class.java)
    } catch (e: JsonParseException) {
        throw IOException("Unexpected prusament.com page format", e)
    }
    val filament = data?.filament
    val rawMaterial = filament?.material?.takeIf { it.isNotBlank() }
        ?: throw IOException("prusament.com returned no material for this spool")
    val (material, variant) = splitPrusamentMaterial(rawMaterial)

    return PrusamentSpool(
        spoolId = spoolId,
        material = material,
        variant = variant,
        colorName = filament.color_name?.trim().orEmpty(),
        colorHex = normalizeHexColor(filament.color_rgb),
        filamentWeightGrams = data.weight.positiveInt(),
        emptySpoolWeightGrams = data.spool_weight.positiveInt(),
        minNozzleTemp = filament.he_min.positiveInt(),
        maxNozzleTemp = filament.he_max.positiveInt(),
        minBedTemp = filament.hb_min.positiveInt(),
        maxBedTemp = filament.hb_max.positiveInt(),
        manufactureDate = data.manufacture_date?.let(isoDate::find)?.value
    )
}

private fun Double?.positiveInt(): Int? = this?.roundToInt()?.takeIf { it > 0 }
