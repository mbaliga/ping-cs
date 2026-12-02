package com.asoc.ping.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.asoc.ping.CsAppApplication
import kotlinx.coroutines.flow.first

/** One periodic pass over every project's sources, then clustering, then opt-in AI suggestions. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as CsAppApplication).container
        return try {
            c.projectRepository.ensureDefaults(c.settingsStore)
            val report = c.pollCoordinator.syncAll()
            // Opt-in per project; writes PENDING suggestions only, never applies anything.
            for (pid in c.settingsStore.autoTriageProjects) {
                runCatching { c.suggestionService.runAutomation(pid) }
            }
            // Opt-in notifications for new unanswered signals; counts only on the lock screen.
            if (c.settingsStore.notifyNewSignals) runCatching { notifyNew(c) }
            if (report.ok) Result.success() else Result.retry()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private suspend fun notifyNew(c: com.asoc.ping.di.AppContainer) {
        val since = c.settingsStore.notifiedUpTo
        val signals = c.signalRepository.observeAll().first()
        val projects = c.projectRepository.projects()
        val planned = com.asoc.ping.data.notify.NotificationPlanner.plan(projects, signals, since) +
            com.asoc.ping.data.notify.SpikeDetector.plan(projects, signals, System.currentTimeMillis(), since, c.settingsStore.spikeThreshold, c.settingsStore.spikeWindowHours)
        com.asoc.ping.data.notify.Notifier(applicationContext).show(planned)
        c.settingsStore.notifiedUpTo = com.asoc.ping.data.notify.NotificationPlanner.nextWatermark(signals, since)
    }

    companion object { const val WORK_NAME = "csapp_sync" }
}
