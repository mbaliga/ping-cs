package com.asoc.ping.data.settings

import android.content.Context

/**
 * Non-secret app configuration (which repo/app to poll). Plain [android.content.SharedPreferences]
 * is fine here - unlike [com.asoc.ping.data.credentials.CredentialStore], nothing stored here
 * is sensitive.
 */
class AppSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var githubOwner: String?
        get() = prefs.getString(KEY_GITHUB_OWNER, null)
        set(value) = prefs.edit().putString(KEY_GITHUB_OWNER, value).apply()

    var githubRepo: String?
        get() = prefs.getString(KEY_GITHUB_REPO, null)
        set(value) = prefs.edit().putString(KEY_GITHUB_REPO, value).apply()

    var playPackageName: String?
        get() = prefs.getString(KEY_PLAY_PACKAGE, null)
        set(value) = prefs.edit().putString(KEY_PLAY_PACKAGE, value).apply()

    var pollIntervalMinutes: Int
        get() = prefs.getInt("poll_interval_min", 30)
        set(value) = prefs.edit().putInt("poll_interval_min", value).apply()

    var selectedProjectId: String?
        get() = prefs.getString("selected_project", null)
        set(value) = prefs.edit().putString("selected_project", value).apply()

    /** Projects where AI triage runs automatically after ingest (PENDING suggestions only). */
    var autoTriageProjects: Set<String>
        get() = prefs.getStringSet("auto_triage_projects", emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet("auto_triage_projects", value).apply()

    var aiPreset: String?
        get() = prefs.getString("ai_preset", null)
        set(value) = prefs.edit().putString("ai_preset", value).apply()

    var aiBaseUrl: String?
        get() = prefs.getString("ai_base_url", null)
        set(value) = prefs.edit().putString("ai_base_url", value).apply()

    var aiModel: String?
        get() = prefs.getString("ai_model", null)
        set(value) = prefs.edit().putString("ai_model", value).apply()

    /** Named replies (JSON list of Macro); null = never edited, so the starters apply. */
    var macrosJson: String?
        get() = prefs.getString("macros", null)
        set(value) = prefs.edit().putString("macros", value).apply()

    /** One line the AI must respect when drafting, e.g. "Warm, brief, no exclamation marks". */
    var toneLine: String
        get() = prefs.getString("tone_line", "").orEmpty()
        set(value) = prefs.edit().putString("tone_line", value).apply()

    /** Releases per project (JSON map projectId -> [Release]). */
    var releasesJson: String?
        get() = prefs.getString("releases", null)
        set(value) = prefs.edit().putString("releases", value).apply()

    /** Inbox snoozes (JSON map incidentId -> until millis). Local only. */
    var planJson: String?
        get() = prefs.getString("release_plan", null)
        set(value) = prefs.edit().putString("release_plan", value).apply()

    var snoozesJson: String?
        get() = prefs.getString("snoozes", null)
        set(value) = prefs.edit().putString("snoozes", value).apply()

    /** Spike alert thresholds (on the same opt-in as new-signal notifications). */
    var spikeThreshold: Int
        get() = prefs.getInt("spike_threshold", 5)
        set(value) = prefs.edit().putInt("spike_threshold", value).apply()
    var spikeWindowHours: Int
        get() = prefs.getInt("spike_window_hours", 24)
        set(value) = prefs.edit().putInt("spike_window_hours", value).apply()

    /** Touch feedback from Hyle cells (tap, hold-to-send confirm). On by default; off silences all of it. */
    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(value) = prefs.edit().putBoolean("haptics", value).apply()

    /** Guidance dial: GUIDE / WORK / EXPERT (see ui.guidance.Guidance). */
    var guidance: String?
        get() = prefs.getString("guidance", null)
        set(value) = prefs.edit().putString("guidance", value).apply()

    /** Opt-in: post a notification for new unanswered signals after a background sync. Off by default. */
    var notifyNewSignals: Boolean
        get() = prefs.getBoolean("notify_new_signals", false)
        set(value) = prefs.edit().putBoolean("notify_new_signals", value).apply()

    /** Newest ingestion already notified (so nothing is announced twice). */
    var notifiedUpTo: Long
        get() = prefs.getLong("notified_up_to", 0L)
        set(value) = prefs.edit().putLong("notified_up_to", value).apply()

    /** True once the first public send was confirmed; the "public and permanent" note then sits behind ⓘ. */
    var seenPublicNote: Boolean
        get() = prefs.getBoolean("seen_public_note", false)
        set(value) = prefs.edit().putBoolean("seen_public_note", value).apply()

    /** True once the user finished or skipped the guided first run. */
    var firstRunDismissed: Boolean
        get() = prefs.getBoolean("first_run_dismissed", false)
        set(value) = prefs.edit().putBoolean("first_run_dismissed", value).apply()

    /** In-flight Gmail OAuth: "<mailboxId>|<verifier>|<state>". */
    var pendingGmailAuth: String?
        get() = prefs.getString("pending_gmail_auth", null)
        set(value) = prefs.edit().putString("pending_gmail_auth", value).apply()

    private companion object {
        const val PREFS_NAME = "csapp_settings"
        const val KEY_GITHUB_OWNER = "github_owner"
        const val KEY_GITHUB_REPO = "github_repo"
        const val KEY_PLAY_PACKAGE = "play_package_name"
    }
}
