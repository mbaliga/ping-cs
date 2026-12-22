package com.asoc.ping.ui.rooms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asoc.ping.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Origin room. Pull (or the Sync action) is the only network call here, and only on the user's gesture. */
class InboxViewModel(private val c: AppContainer, private val now: () -> Long = { System.currentTimeMillis() }) : ViewModel() {
    val inbox: StateFlow<Inbox?> = combine(
        c.projectRepository.observeProjects(),
        c.incidentRepository.observeAll(),
        c.signalRepository.observeAll(),
        c.database.governanceDao().observePending(),
        combine(c.macroStore.snoozes, c.planStore.state) { snoozes, plan -> snoozes to plan },
    ) { projects, incidents, signals, pending, (snoozes, plan) ->
        val closed = plan.incidents.filterValues { it.issue?.state == "closed" }.keys
        InboxModel.build(projects, incidents, signals, pending, now(), snoozedUntil = snoozes, issueClosed = closed)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch { c.projectRepository.ensureDefaults(c.settingsStore) }
    }

    fun syncNow() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            _message.value = try { c.pollCoordinator.syncAll().summary() } catch (e: Exception) { "Sync failed: ${e.message}" }
            _syncing.value = false
        }
    }

    fun consumeMessage() { _message.value = null }

    /** Local only: hide an incident from the Inbox for a day. */
    fun snoozeDay(incidentId: String) {
        c.macroStore.snooze(incidentId, now() + 24L * 3600 * 1000)
        _message.value = "Snoozed for a day. It comes back by itself."
    }
}

class RepliesViewModel(c: AppContainer) : ViewModel() {
    val replies: StateFlow<Replies?> = combine(
        c.signalRepository.observeAll(),
        c.database.governanceDao().observeAllReplyLog(),
    ) { signals, log -> RepliesModel.build(signals, log) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

class PulseViewModel(c: AppContainer, now: () -> Long = { System.currentTimeMillis() }) : ViewModel() {
    val pulse: StateFlow<Pulse?> = combine(
        c.projectRepository.observeProjects(),
        c.incidentRepository.observeAll(),
        c.signalRepository.observeAll(),
    ) { projects, incidents, signals -> PulseModel.build(projects, incidents, signals, now()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}
