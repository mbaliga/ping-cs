package com.asoc.ping.ui.nav

object Destinations {
    const val HOME = "home"
    const val FIRST_RUN = "first-run"
    const val INCIDENT_DETAIL = "incident/{incidentId}"
    const val CREATE_ISSUE = "incident/{incidentId}/create-issue"
    const val REPLY_ALL = "incident/{incidentId}/reply-all"
    const val NEW_SIGNAL = "signal/new"
    const val REPLY = "reply/{sourceKey}"
    /** Z-out from the Inbox. Settings and Projects are rooms inside HOME, not routes. */
    const val PULSE = "pulse"
    const val MODELS = "models"
    const val PROJECT_DETAIL = "project/{projectId}"

    fun incidentDetail(id: String) = "incident/${android.net.Uri.encode(id)}"
    fun createIssueRoute(id: String) = "incident/${android.net.Uri.encode(id)}/create-issue"
    fun replyAll(id: String) = "incident/${android.net.Uri.encode(id)}/reply-all"
    fun reply(sourceKey: String) = "reply/${android.net.Uri.encode(sourceKey)}"
    fun project(id: String) = "project/${android.net.Uri.encode(id)}"
}
