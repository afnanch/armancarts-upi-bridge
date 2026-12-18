package com.armancarts.upibridge

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Reads credit notifications from the merchant apps on this phone and forwards
 * them. The service is declared with BIND_NOTIFICATION_LISTENER_SERVICE, so the
 * system binds it again after a reboot; the user can revoke it in
 * Settings > Notifications > Device & app notifications at any time.
 */
class NotifyListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val sbn = sbn ?: return
        val pkg = sbn.packageName ?: return
        if (!Prefs.packages(this).contains(pkg)) return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()
        ).filter { it.isNotBlank() }.distinct().joinToString(" \u00b7 ")

        if (title.isBlank() && text.isBlank()) return
        // Only credit-looking notifications with an amount are worth a request.
        if (!Uploader.looksLikeCredit(title, text)) return

        val event = Uploader.buildEvent(pkg, title, text, sbn.postTime)
        Uploader.enqueue(applicationContext, event)
    }

    override fun onListenerConnected() {
        Uploader.flush(applicationContext)
    }
}
