package id.fandiplay.pgnotif

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import org.json.JSONObject

/**
 * Foreground service that pings pg-notif-web every 5 minutes so a dead
 * listener phone is visible on /healthz instead of failing silently.
 * Also keeps the process harder for aggressive battery savers to kill.
 */
class HeartbeatService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val beat = object : Runnable {
        override fun run() {
            Thread {
                val payload = JSONObject().put("ts", System.currentTimeMillis()).toString()
                val (ok, info) = Sender.post(this@HeartbeatService, "/api/heartbeat", payload)
                if (ok) Prefs.log(this@HeartbeatService, "Heartbeat OK")
                else Prefs.log(this@HeartbeatService, "Heartbeat gagal: $info")
            }.start()
            handler.postDelayed(this, 5 * 60_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            CHANNEL_ID, "PG Notif Listener", NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val notification: Notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("PG Notif Listener aktif")
            .setContentText("Memantau notifikasi pembayaran")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(1, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacks(beat)
        handler.post(beat)
        if (!running) {
            running = true
            Prefs.log(this, "Heartbeat dimulai")
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(beat)
        running = false
        Prefs.log(this, "Heartbeat berhenti")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "pgnotif"
        @Volatile private var running = false
    }
}
