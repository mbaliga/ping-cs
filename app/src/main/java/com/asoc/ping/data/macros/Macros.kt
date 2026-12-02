package com.asoc.ping.data.macros

import com.asoc.ping.domain.model.Signal
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A named reply with variables: `{name}` `{app}` `{version}` `{changelog}`. */
@Serializable
data class Macro(val name: String, val body: String)

/** A release of one app, typed by the user (C4). Drives "close with release" and `{version}`/`{changelog}`. */
@Serializable
data class Release(val version: String, val notes: String, val at: Long)

data class Resolved(val text: String, val unresolved: List<String>)

object Macros {
    val VARIABLES = listOf("{name}", "{app}", "{version}", "{changelog}")
    private val placeholder = Regex("""\{[a-z]+\}""")

    /**
     * Fills the variables. A variable with no value is left in place and reported, so the human sees
     * it in the composer before anything is sent; nothing is ever guessed.
     */
    fun resolve(body: String, vars: Map<String, String?>): Resolved {
        val unresolved = mutableListOf<String>()
        val text = placeholder.replace(body) { m ->
            val v = vars[m.value]?.takeIf { it.isNotBlank() }
            if (v == null) { if (m.value !in unresolved) unresolved += m.value; m.value } else v
        }
        return Resolved(text, unresolved)
    }

    /** The variables for one signal: the author's first name, the app, the newest release (if any). */
    fun varsFor(signal: Signal, appName: String?, release: Release?): Map<String, String?> {
        val first = signal.authorName?.trim()?.substringBefore('<')?.trim()?.split(' ')?.firstOrNull()?.takeIf { it.isNotBlank() && !it.contains('@') }
        val reportedVersion = runCatching {
            Json.parseToJsonElement(signal.metadataJson ?: "{}").jsonObject["appVersionName"]?.jsonPrimitive?.content
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return mapOf(
            "{name}" to first,
            "{app}" to appName,
            "{version}" to (release?.version ?: reportedVersion),
            "{changelog}" to release?.notes?.trim(),
        )
    }

    private val json = Json { ignoreUnknownKeys = true }
    fun encodeMacros(list: List<Macro>) = json.encodeToString(ListSerializer(Macro.serializer()), list)
    fun decodeMacros(text: String?): List<Macro> = text?.let { runCatching { json.decodeFromString(ListSerializer(Macro.serializer()), it) }.getOrNull() } ?: emptyList()
    fun encodeReleases(map: Map<String, List<Release>>) = json.encodeToString(MapSerializer(String.serializer(), ListSerializer(Release.serializer())), map)
    fun decodeReleases(text: String?): Map<String, List<Release>> =
        text?.let { runCatching { json.decodeFromString(MapSerializer(String.serializer(), ListSerializer(Release.serializer())), it) }.getOrNull() } ?: emptyMap()
    fun encodeSnoozes(map: Map<String, Long>) = json.encodeToString(MapSerializer(String.serializer(), Long.serializer()), map)
    fun decodeSnoozes(text: String?): Map<String, Long> =
        text?.let { runCatching { json.decodeFromString(MapSerializer(String.serializer(), Long.serializer()), it) }.getOrNull() } ?: emptyMap()

    /** Starter macros so the feature is not empty on day one; the user edits or deletes them. */
    val STARTERS = listOf(
        Macro("Thanks", "Thanks {name} for writing in about {app}. We read every message."),
        Macro("Fixed in release", "Hi {name}, this is fixed in {app} {version}: {changelog}. Please update and tell us if it still happens."),
        Macro("Looking into it", "Thanks {name}. We can reproduce this and are working on a fix for {app}."),
    )
}
