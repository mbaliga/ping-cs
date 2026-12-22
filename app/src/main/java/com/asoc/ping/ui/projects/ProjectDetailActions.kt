package com.asoc.ping.ui.projects

import android.content.Context
import android.net.Uri
import com.asoc.ping.data.macros.ClosePlan
import com.asoc.ping.data.macros.Macro
import com.asoc.ping.data.macros.Release
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ProjectSource
import com.asoc.ping.domain.model.SourceKind
import kotlinx.coroutines.flow.StateFlow

/** What Project detail reads and asks for. [ProjectDetailViewModel] implements it; screenshot tests pass a fake. */
interface ProjectDetailActions {
    val project: StateFlow<Project?>
    val sources: StateFlow<List<ProjectSource>>
    val status: StateFlow<String?>
    val releases: StateFlow<List<Release>>
    val openIncidents: StateFlow<List<Incident>>
    val macros: StateFlow<List<Macro>>
    val quota: StateFlow<Map<String, Pair<Int, Long?>>>
    fun addSource(kind: SourceKind, value: String)
    fun toggle(s: ProjectSource)
    fun remove(s: ProjectSource)
    fun archive(onDone: () -> Unit)
    fun autoTriage(): Boolean
    fun setAutoTriage(on: Boolean)
    fun addRelease(version: String, notes: String)
    fun deleteRelease(version: String)
    suspend fun previewClose(release: Release, incidentIds: Set<String>, template: String): ClosePlan
    fun closeWithRelease(release: Release, incidentIds: Set<String>, template: String)
    /** The release plan: Next, Later and not planned, each ranked by demand. Local only. */
    val plan: StateFlow<com.asoc.ping.data.plan.ProjectPlan?>
    fun setNext(version: String, notes: String)
    fun setSlot(incidentId: String, slot: com.asoc.ping.data.plan.PlanSlot?)
    /** Ships the next release: records it, resolves the chosen incidents, drafts replies (not sent), empties Next. */
    fun shipRelease(release: Release, incidentIds: Set<String>, template: String)
    fun refreshQuota()
    fun backfill(context: Context, uri: Uri, month: String)
    fun exportTo(uri: Uri)
    fun share(context: Context)
    fun syncNow()
}
