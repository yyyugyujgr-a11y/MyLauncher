package com.example.mylauncher

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifService : NotificationListenerService() {
    class Item(
        val key: String,
        val pkg: String,
        val title: String,
        val text: String,
        val intent: PendingIntent?,
        val time: Long
    )

    companion object {
        var counts: Map<String, Int> = emptyMap()
        var items: List<Item> = emptyList()
        var onChange: (() -> Unit)? = null
        var instance: NotifService? = null
    }

    private fun refresh() {
        val m = HashMap<String, Int>()
        val list = ArrayList<Item>()
        try {
            val arr: Array<StatusBarNotification> = activeNotifications ?: emptyArray()
            for (n in arr) {
                m[n.packageName] = (m[n.packageName] ?: 0) + 1
                val nf = n.notification
                val isSummary = (nf.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                if (isSummary || n.isOngoing) continue
                val ex = nf.extras
                val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
                val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
                if (title.isEmpty() && text.isEmpty()) continue
                list.add(Item(n.key, n.packageName, title, text, nf.contentIntent, n.postTime))
            }
        } catch (e: Exception) {
        }
        counts = m
        items = list.sortedByDescending { it.time }
        onChange?.invoke()
    }

    override fun onListenerConnected() {
        instance = this
        refresh()
    }

    override fun onListenerDisconnected() {
        instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()
}
