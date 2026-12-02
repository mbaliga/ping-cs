package com.asoc.ping.data.macros

import com.asoc.ping.data.settings.AppSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Macros, the tone line, releases and Inbox snoozes: small, non-secret, local preferences, observable. */
class MacroStore(private val settings: AppSettingsStore, private val now: () -> Long = { System.currentTimeMillis() }) {
    private val _macros = MutableStateFlow(settings.macrosJson?.let(Macros::decodeMacros) ?: Macros.STARTERS)
    val macros: StateFlow<List<Macro>> = _macros.asStateFlow()

    private val _tone = MutableStateFlow(settings.toneLine)
    val tone: StateFlow<String> = _tone.asStateFlow()

    private val _releases = MutableStateFlow(Macros.decodeReleases(settings.releasesJson))
    val releases: StateFlow<Map<String, List<Release>>> = _releases.asStateFlow()

    private val _snoozes = MutableStateFlow(Macros.decodeSnoozes(settings.snoozesJson))
    val snoozes: StateFlow<Map<String, Long>> = _snoozes.asStateFlow()

    fun saveMacro(m: Macro) = setMacros(_macros.value.filterNot { it.name == m.name } + m)
    fun deleteMacro(name: String) = setMacros(_macros.value.filterNot { it.name == name })
    private fun setMacros(list: List<Macro>) { _macros.value = list.sortedBy { it.name.lowercase() }; settings.macrosJson = Macros.encodeMacros(_macros.value) }

    fun setTone(line: String) { _tone.value = line.trim(); settings.toneLine = line.trim() }

    fun addRelease(projectId: String, version: String, notes: String) {
        val list = (_releases.value[projectId].orEmpty().filterNot { it.version == version.trim() } + Release(version.trim(), notes.trim(), now()))
            .sortedByDescending { it.at }
        setReleases(_releases.value + (projectId to list))
    }

    fun deleteRelease(projectId: String, version: String) =
        setReleases(_releases.value + (projectId to _releases.value[projectId].orEmpty().filterNot { it.version == version }))

    fun latestRelease(projectId: String): Release? = _releases.value[projectId]?.maxByOrNull { it.at }

    private fun setReleases(map: Map<String, List<Release>>) { _releases.value = map; settings.releasesJson = Macros.encodeReleases(map) }

    /** Hide an incident from the Inbox until [until]; expired snoozes are dropped as they pass. */
    fun snooze(incidentId: String, until: Long) = setSnoozes(_snoozes.value.filterValues { it > now() } + (incidentId to until))
    fun unsnooze(incidentId: String) = setSnoozes(_snoozes.value - incidentId)
    private fun setSnoozes(map: Map<String, Long>) { _snoozes.value = map; settings.snoozesJson = Macros.encodeSnoozes(map) }
}
