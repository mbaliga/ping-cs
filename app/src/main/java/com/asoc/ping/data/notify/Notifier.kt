package com.asoc.ping.data.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.asoc.ping.R
import com.asoc.ping.ui.MainActivity

/** Posts the planned notifications. Only the user-scheduled SyncWorker calls this, and only when the user opted in. */
class Notifier(private val context: Context) {
    fun canPost(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ensureChannel() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL_NEW, "New signals", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "New reviews, issues and mail after a background sync. Off unless you turn it on in Settings."
        })
    }

    fun show(items: List<PlannedNotification>) {
        if (items.isEmpty() || !canPost()) return
        ensureChannel()
        val nm = NotificationManagerCompat.from(context)
        for (n in items) {
            val open = PendingIntent.getActivity(
                context, n.projectId.hashCode(),
                Intent(Intent.ACTION_VIEW, Uri.parse(n.link), context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val public = NotificationCompat.Builder(context, CHANNEL_NEW).setSmallIcon(R.drawable.ic_notification).setContentTitle("Ping").setContentText(n.publicText).build()
            val notification = NotificationCompat.Builder(context, CHANNEL_NEW)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(n.title)
                .setContentText(n.text)
                .setNumber(n.count)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(public)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            @Suppress("MissingPermission") // checked in canPost()
            nm.notify(TAG, n.projectId.hashCode(), notification)
        }
    }

    companion object {
        const val CHANNEL_NEW = "new_signals"
        private const val TAG = "ping-new"
    }
}
