package com.asoc.ping.data.mail

import com.asoc.ping.data.credentials.CredentialStore
import com.asoc.ping.data.db.dao.ProjectDao
import com.asoc.ping.data.db.entities.MailboxEntity
import java.util.UUID

/** Creates a mailbox row and stores its secret in the Keystore. Shared by Settings and first-run. */
object MailboxSetup {
    /** Returns the new mailbox id, or null (with nothing saved) when a required field is blank. */
    suspend fun add(
        dao: ProjectDao,
        credentials: CredentialStore,
        label: String,
        kind: MailboxKind,
        host: String,
        port: Int,
        user: String,
        folder: String,
        secret: String,
    ): String? {
        if (label.isBlank() || host.isBlank() || user.isBlank()) return null
        val id = UUID.randomUUID().toString().take(8)
        dao.upsertMailbox(MailboxEntity(id, label.trim(), kind.name, host.trim(), port, user.trim(), folder.ifBlank { "INBOX" }.trim(), true))
        if (secret.isNotBlank()) credentials.putSecret(MailPollRepository.secretName(id), secret)
        return id
    }
}
