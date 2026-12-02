package com.asoc.ping.data.ai

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class CatalogueModel(
    val id: String,
    val name: String,
    val params: String = "",
    val quant: String = "",
    val approxBytes: Long = 0,
    val licence: String = "",
    val permissive: Boolean = false,
    val gated: Boolean = false,
    val runtime: String = "",
    val minRamMb: Int = 0,
    val tshirt: String = "",
    val tasks: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val notes: String = "",
)

@Serializable
data class Catalogue(val schema: String = "", val defaults: Map<String, String> = emptyMap(), val models: List<CatalogueModel> = emptyList())

/** Whether a model fits this phone's memory. Glyph + word (rule 9). */
enum class FitMark(val glyph: String, val label: String) {
    FITS("✓", "Fits this phone"),
    TIGHT("◐", "Tight: close other apps"),
    TOO_BIG("✕", "Too big for this phone"),
}

/**
 * The model catalogue (docs/design/2026-11/models-catalogue.v1.json, shipped as an asset). Ping does
 * not download or run models (execution brief: point at ASOM rather than bundle a runtime); the
 * catalogue is a reference shelf and the install happens in ASOM.
 */
object ModelCatalogue {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): Catalogue = json.decodeFromString(Catalogue.serializer(), text)

    /** ✓ when the phone has ≥ 1.5× the model's floor, ◐ at the floor, ✕ below it. */
    fun fit(minRamMb: Int, deviceRamMb: Long): FitMark = when {
        deviceRamMb >= minRamMb * 3L / 2 -> FitMark.FITS
        deviceRamMb >= minRamMb -> FitMark.TIGHT
        else -> FitMark.TOO_BIG
    }

    /** The T-shirt default for this phone: the largest size whose default model fits comfortably. */
    fun defaultFor(catalogue: Catalogue, deviceRamMb: Long): CatalogueModel? {
        val byId = catalogue.models.associateBy { it.id }
        return listOf("XL", "L", "M", "S", "XS").firstNotNullOfOrNull { size ->
            catalogue.defaults[size]?.let(byId::get)?.takeIf { fit(it.minRamMb, deviceRamMb) == FitMark.FITS }
        }
    }

    fun size(bytes: Long): String = when {
        bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
        bytes > 0 -> "${bytes / 1_000_000} MB"
        else -> "size unknown"
    }
}
