package com.bbchin.launcher

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat

class HubItem(
    val key: String,
    val pkg: String,
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
    val content: PendingIntent?,
    val replyAction: Notification.Action?
)

object Hub {
    @Volatile var items: List<HubItem> = emptyList()
    @Volatile var service: NotificationHubService? = null
    private val listeners = mutableListOf<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())

    fun addListener(l: () -> Unit) { if (!listeners.contains(l)) listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    fun publish(list: List<HubItem>) {
        items = list
        handler.post { listeners.toList().forEach { it() } }
    }

    fun dismiss(item: HubItem) {
        try { service?.cancelNotification(item.key) } catch (_: Exception) {}
    }

    fun reply(ctx: Context, item: HubItem, text: String): Boolean {
        val action = item.replyAction ?: return false
        val inputs = action.remoteInputs ?: return false
        val intent = Intent()
        val bundle = Bundle()
        for (ri in inputs) bundle.putCharSequence(ri.resultKey, text)
        android.app.RemoteInput.addResultsToIntent(inputs, intent, bundle)
        return try {
            action.actionIntent.send(ctx, 0, intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun isEnabled(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
}

class NotificationHubService : NotificationListenerService() {

    override fun onListenerConnected() {
        Hub.service = this
        rebuild()
    }

    override fun onListenerDisconnected() {
        Hub.service = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = rebuild()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = rebuild()

    private fun rebuild() {
        val pm = packageManager
        val active: List<StatusBarNotification> = try {
            activeNotifications?.toList() ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        val list = active
            .filter {
                !it.isOngoing &&
                    it.packageName != packageName &&
                    (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
            }
            .mapNotNull { sbn ->
                val n = sbn.notification
                val extras = n.extras
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
                val text = (extras.getCharSequence(Notification.EXTRA_TEXT)
                    ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString() ?: ""
                if (title.isEmpty() && text.isEmpty()) return@mapNotNull null
                val appName = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
                } catch (e: Exception) {
                    sbn.packageName
                }
                val reply = n.actions?.firstOrNull { a -> a.remoteInputs?.isNotEmpty() == true }
                HubItem(sbn.key, sbn.packageName, appName, title, text, sbn.postTime, n.contentIntent, reply)
            }
            .sortedByDescending { it.time }
        Hub.publish(list)
    }
}
