package com.example.mylauncher

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifService : NotificationListenerService() {
    companion object {
        var counts: Map<String, Int> = emptyMap()
        var onChange: (() -> Unit)? = null
    }

    private fun refresh() {
        val m = HashMap<String, Int>()
        try {
            val list: Array<StatusBarNotification> = activeNotifications ?: emptyArray()
            for (n in list) {
                m[n.packageName] = (m[n.packageName] ?: 0) + 1
            }
        } catch (e: Exception) {
        }
        counts = m
        onChange?.invoke()
    }

    override fun onListenerConnected() = refresh()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()
}
