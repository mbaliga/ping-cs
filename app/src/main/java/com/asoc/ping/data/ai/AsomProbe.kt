package com.asoc.ping.data.ai

import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface AsomStatus {
    data class Ready(val models: List<String>) : AsomStatus
    /** Reachable, but serving no model yet. */
    data object NoModels : AsomStatus
    data class Unreachable(val message: String) : AsomStatus
}

/**
 * Asks ASOM (the on-device model server, `127.0.0.1:11435`, OpenAI-compatible) which models it
 * serves. Loopback only; called only when the user taps Check, never in the background.
 */
class AsomProbe(private val http: OkHttpClient, private val baseUrl: String = "http://127.0.0.1:11435/v1", private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(): AsomStatus = withContext(io) {
        try {
            http.newCall(Request.Builder().url("$baseUrl/models").get().build()).execute().use { r ->
                if (!r.isSuccessful) return@withContext AsomStatus.Unreachable("ASOM answered with an error (HTTP ${r.code}).")
                val ids = runCatching {
                    json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject["data"]?.jsonArray?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.content }
                }.getOrNull().orEmpty()
                if (ids.isEmpty()) AsomStatus.NoModels else AsomStatus.Ready(ids.sorted())
            }
        } catch (e: IOException) {
            AsomStatus.Unreachable("ASOM is not running on this phone. Open ASOM, start its server, then check again.")
        }
    }
}
