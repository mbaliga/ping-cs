package com.asoc.ping.ui.projects

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asoc.ping.di.AppContainer
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ProjectSource
import com.asoc.ping.domain.model.SourceKind
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProjectsViewModel(private val c: AppContainer) : ViewModel() {
    val projects: StateFlow<List<Project>> = c.projectRepository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** One row per project for the Projects room: sources with their connection mark, unanswered count. */
    val rows: StateFlow<List<com.asoc.ping.ui.rooms.ProjectRow>> = kotlinx.coroutines.flow.combine(
        c.projectRepository.observeProjects(),
        c.projectRepository.observeAllSources(),
        c.database.sourceHealthDao().observeAll(),
        c.signalRepository.observeAll(),
    ) { projects, sources, health, signals -> com.asoc.ping.ui.rooms.ProjectRows.build(projects, sources, health, signals) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun create(name: String, onCreated: (String) -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val p = c.projectRepository.create(name)
            c.selectProject(p.id)
            onCreated(p.id)
        }
    }
}

class ProjectDetailViewModel(private val projectId: String, private val c: AppContainer) : ViewModel(), ProjectDetailActions {
    override val project: StateFlow<Project?> = c.projectRepository.observeProjects().let { f ->
        kotlinx.coroutines.flow.flow { f.collect { l -> emit(l.firstOrNull { it.id == projectId }) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    override val sources: StateFlow<List<ProjectSource>> = c.projectRepository.observeSources(projectId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _status = MutableStateFlow<String?>(null)
    override val status: StateFlow<String?> = _status.asStateFlow()

    // ---- releases (C4): typed by the user; drive {version}/{changelog} and "close with release"
    override val releases: StateFlow<List<com.asoc.ping.data.macros.Release>> = c.macroStore.releases
        .let { f -> kotlinx.coroutines.flow.flow { f.collect { m -> emit(m[projectId].orEmpty()) } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Open incidents of this project, for "which incidents does this release close?". */
    override val openIncidents: StateFlow<List<com.asoc.ping.domain.model.Incident>> = c.incidentRepository.observeAll()
        .let { f -> kotlinx.coroutines.flow.flow { f.collect { l -> emit(l.filter { it.projectId == projectId && (it.status == com.asoc.ping.domain.model.IncidentStatus.OPEN || it.status == com.asoc.ping.domain.model.IncidentStatus.ACKNOWLEDGED) }) } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    override val macros = c.macroStore.macros

    override fun addRelease(version: String, notes: String) {
        if (version.isBlank()) return
        c.macroStore.addRelease(projectId, version, notes); _status.value = "Release ${version.trim()} added"
    }

    override fun deleteRelease(version: String) { c.macroStore.deleteRelease(projectId, version) }

    /** Preview of "close with release": incidents to resolve and the drafts it would write. Changes nothing. */
    override suspend fun previewClose(release: com.asoc.ping.data.macros.Release, incidentIds: Set<String>, template: String): com.asoc.ping.data.macros.ClosePlan {
        val chosen = openIncidents.value.filter { it.id in incidentIds }
        val signals = c.signalRepository.getByIncidentIds(chosen.map { it.id }).values.flatten()
        return com.asoc.ping.data.macros.ReleaseClose.plan(chosen, signals, release, template, project.value?.name)
    }

    /** Resolves the chosen incidents and writes the drafts. Local only: nothing is sent. */
    override fun closeWithRelease(release: com.asoc.ping.data.macros.Release, incidentIds: Set<String>, template: String) {
        viewModelScope.launch {
            val plan = previewClose(release, incidentIds, template)
            plan.resolve.forEach { c.incidentRepository.updateStatus(it.id, com.asoc.ping.domain.model.IncidentStatus.RESOLVED) }
            val ready = plan.drafts.filter { it.second.unresolved.isEmpty() }
            ready.forEach { (s, r) -> c.signalRepository.updateReplyDraft(s.sourceKey, r.text) }
            _status.value = "Resolved ${plan.resolve.size} incident(s) with ${release.version}; ${ready.size} reply draft(s) waiting in Replies → Drafts (not sent)."
        }
    }

    // ---- release plan (beta): Next / Later / not planned, ranked by demand; local only
    override val plan: StateFlow<com.asoc.ping.data.plan.ProjectPlan?> = kotlinx.coroutines.flow.combine(
        c.incidentRepository.observeAll(),
        c.signalRepository.observeAll(),
        c.planStore.state,
    ) { incidents, signals, st ->
        com.asoc.ping.data.plan.ReleasePlanner.plan(projectId, incidents, signals.filter { it.incidentId != null }.groupBy { it.incidentId!! }, st)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    override fun setNext(version: String, notes: String) { c.planStore.setNext(projectId, version, notes) }
    override fun setSlot(incidentId: String, slot: com.asoc.ping.data.plan.PlanSlot?) { c.planStore.setSlot(incidentId, slot) }

    override fun shipRelease(release: com.asoc.ping.data.macros.Release, incidentIds: Set<String>, template: String) {
        if (release.version.isBlank()) return
        c.macroStore.addRelease(projectId, release.version, release.notes)
        closeWithRelease(release, incidentIds, template)
        c.planStore.shipped(projectId, incidentIds)
    }

    // ---- Play quota (C4): read-only, per Play package source
    private val _quota = MutableStateFlow<Map<String, Pair<Int, Long?>>>(emptyMap())
    override val quota: StateFlow<Map<String, Pair<Int, Long?>>> = _quota.asStateFlow()

    override fun refreshQuota() {
        viewModelScope.launch {
            val pkgs = c.projectRepository.sources(projectId).filter { it.kind == SourceKind.PLAY_PACKAGE }.map { it.value }
            _quota.value = pkgs.associateWith { c.playReviewRepository.remainingReplies(it) }
        }
    }

    override fun addSource(kind: SourceKind, value: String) {
        val v = value.trim()
        if (v.isEmpty()) return
        if (kind == SourceKind.GITHUB_REPO && !Regex("^[\\w.-]+/[\\w.-]+$").matches(v)) { _status.value = "GitHub repo must look like owner/name"; return }
        viewModelScope.launch { c.projectRepository.addSource(projectId, kind, v); _status.value = null }
    }

    override fun toggle(s: ProjectSource) { viewModelScope.launch { c.projectRepository.setSourceEnabled(s, !s.enabled) } }
    override fun remove(s: ProjectSource) { viewModelScope.launch { c.projectRepository.removeSource(s) } }
    fun rename(name: String) = viewModelScope.launch { c.projectRepository.rename(projectId, name) }
    override fun archive(onDone: () -> Unit) { viewModelScope.launch { c.projectRepository.archive(projectId); onDone() } }

    override fun autoTriage(): Boolean = projectId in c.settingsStore.autoTriageProjects
    override fun setAutoTriage(on: Boolean) {
        c.settingsStore.autoTriageProjects = if (on) c.settingsStore.autoTriageProjects + projectId else c.settingsStore.autoTriageProjects - projectId
    }

    /** Backfill a Play Console monthly CSV picked via SAF into this project. */
    override fun backfill(context: Context, uri: Uri, month: String) {
        viewModelScope.launch {
            _status.value = "Importing…"
            _status.value = try {
                val n = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { c.playReviewRepository.backfillFromMonthlyReport(it, month, projectId) }
                }
                c.incidentRepository.runClustering()
                "Backfill imported"
            } catch (e: Exception) { "Backfill failed: ${e.message}" }
        }
    }

    private suspend fun render(): String? {
        val p = project.value ?: return null
        val incidents = c.incidentRepository.getForProject(projectId)
        val signals = c.signalRepository.getByIncidentIds(incidents.map { it.id })
        return c.issuesManifestExporter.render(incidents, signals, p.externalId, p.createdAt)
    }

    override fun exportTo(uri: Uri) {
        val p = project.value ?: return
        viewModelScope.launch {
            _status.value = try {
                val incidents = c.incidentRepository.getForProject(projectId)
                val signals = c.signalRepository.getByIncidentIds(incidents.map { it.id })
                c.issuesManifestExporter.export(uri, incidents, signals, p.externalId, p.createdAt)
                "Exported issues-manifest.v1.json"
            } catch (e: Exception) { "Export failed: ${e.message}" }
        }
    }

    /** Share-to-Fonebrew: writes the manifest to cache and hands it to the system share sheet. */
    override fun share(context: Context) {
        viewModelScope.launch {
            try {
                val text = render() ?: return@launch
                val file = withContext(Dispatchers.IO) {
                    File(context.cacheDir, "exports").apply { mkdirs() }.resolve("issues-manifest.v1.json").also { it.writeText(text) }
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, "Share to Fonebrew").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { _status.value = "Share failed: ${e.message}" }
        }
    }

    override fun syncNow() {
        viewModelScope.launch {
            _status.value = "Syncing…"
            _status.value = try { c.pollCoordinator.syncAll().summary() } catch (e: Exception) { "Sync failed: ${e.message}" }
        }
    }
}
