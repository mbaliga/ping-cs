package com.asoc.ping.ui.firstrun

import com.asoc.ping.ui.nav.Destinations

/** Decides whether the app opens on the guided first run. Pure, so it is unit-tested. */
object FirstRunPolicy {
    /**
     * A fresh install has no project of its own (the built-in Inbox does not count), no mailbox and no
     * GitHub token. Anything configured, or an explicit skip/finish, means the normal Home.
     */
    fun needed(userProjectCount: Int, mailboxCount: Int, hasGithubToken: Boolean, dismissed: Boolean): Boolean =
        !dismissed && userProjectCount == 0 && mailboxCount == 0 && !hasGithubToken

    fun startDestination(needed: Boolean): String = if (needed) Destinations.FIRST_RUN else Destinations.HOME
}
