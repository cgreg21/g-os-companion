package fr.gos.companion

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Shows the notifications of this device on the computer. Android starts it once the user has allowed it in its settings. */
class PhoneNotices : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private val rest = Runnable { Link.release(USER) }

    override fun onListenerConnected() {
        Link.onDismiss = { key -> runCatching { cancelNotification(key) } }
    }

    override fun onListenerDisconnected() {
        Link.onDismiss = {}
        main.removeCallbacks(rest)
        Link.release(USER)
    }

    override fun onNotificationPosted(notice: StatusBarNotification) {
        val (title, text) = notice.words() ?: return
        send(message("notif", "key" to notice.key, "app" to appName(notice.packageName), "title" to title, "text" to text))
    }

    override fun onNotificationRemoved(notice: StatusBarNotification) {
        if (notice.words() != null) send(message("notif-gone", "key" to notice.key))
    }

    /** The link opens for a notification, and stays a moment for the next ones. */
    private fun send(message: org.json.JSONObject) {
        if (Link.pc == null || !atHome()) return
        Link.hold(USER)
        Link.sendSoon(message)
        main.removeCallbacks(rest)
        main.postDelayed(rest, STAY)
    }

    /** On mobile data, the computer cannot be reached. */
    private fun atHome(): Boolean {
        val manager = getSystemService(ConnectivityManager::class.java)
        val network = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || network.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    /** The title and the text, or null for what is not worth showing: music, downloads, groups, notices kept on the device. */
    private fun StatusBarNotification.words(): Pair<String, String>? {
        val flags = notification.flags
        if (packageName == this@PhoneNotices.packageName || isOngoing || !isClearable) return null
        if (flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_LOCAL_ONLY) != 0) return null
        if (notification.category == Notification.CATEGORY_TRANSPORT) return null
        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        return if (title.isBlank() && text.isBlank()) null else title to text
    }

    private fun appName(name: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0)).toString()
    }.getOrDefault("")

    companion object {
        private const val USER = "notices"
        private const val STAY = 60_000L

        fun allowed(context: Context): Boolean =
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty().split(":")
                .any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }
    }
}
