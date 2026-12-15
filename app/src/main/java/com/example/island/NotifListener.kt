package com.example.island

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val isMedia = n.category == Notification.CATEGORY_TRANSPORT
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0 && !isMedia) return

        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val icon = try { packageManager.getApplicationIcon(sbn.packageName) } catch (e: Exception) { null }

        IslandService.instance?.show(
            if (isMedia) "♪ $title" else title,
            text,
            icon,
            if (isMedia) 3000L else 4500L
        )
    }
}
