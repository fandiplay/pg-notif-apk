package id.fandiplay.pgnotif

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject

/**
 * Forwards wallet notifications (only the configured packages, only when an
 * Rp amount is present) to pg-notif-web, which matches the exact total
 * against a pending order. This app never decides "paid" by itself.
 */
class NotifListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        Prefs.log(this, "Listener terhubung")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg !in Prefs.packages(this)) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val amount = parseAmount("$title $text")
        if (amount == null) {
            Prefs.log(this, "Notif $pkg tanpa nominal, diabaikan: ${text.take(80)}")
            return
        }

        Prefs.log(this, "Notif $pkg Rp$amount: ${title.take(60)} | ${text.take(120)}")
        val payload = JSONObject()
            .put("package", pkg)
            .put("title", title)
            .put("text", text)
            .put("amount", amount)
            .put("posted_at", sbn.postTime)
            .toString()

        Thread {
            // Retry anything that failed earlier first, then this one.
            for (queued in Prefs.drainQueue(this)) sendOrRequeue(queued)
            sendOrRequeue(payload)
        }.start()
    }

    private fun sendOrRequeue(payload: String) {
        val (ok, info) = Sender.post(this, "/api/webhook/notification", payload)
        if (ok) {
            Prefs.log(this, "Terkirim ke server: $info")
        } else {
            Prefs.enqueue(this, payload)
            Prefs.log(this, "Gagal kirim ($info), masuk antrean retry")
        }
    }

    companion object {
        private val AMOUNT = Regex("""Rp\.?\s*([\d.]+)""", RegexOption.IGNORE_CASE)

        /** "Kamu menerima Rp10.123 dari ..." -> 10123 */
        fun parseAmount(text: String): Long? {
            val match = AMOUNT.find(text) ?: return null
            return match.groupValues[1].replace(".", "").toLongOrNull()
                ?.takeIf { it > 0 }
        }
    }
}
