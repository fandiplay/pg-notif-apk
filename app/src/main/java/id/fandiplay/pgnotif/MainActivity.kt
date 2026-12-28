package id.fandiplay.pgnotif

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject

/**
 * Setup screen only: server URL + secret + watched packages, the two system
 * switches that actually matter (notification access, battery whitelist),
 * heartbeat start/stop, a test send, and a visible log.
 */
class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var urlInput: EditText
    private lateinit var secretInput: EditText
    private lateinit var packagesInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        fun label(text: String) = TextView(this).apply {
            this.text = text
            textSize = 13f
            setPadding(0, 32, 0, 8)
        }
        fun input(hint: String, value: String, password: Boolean = false) = EditText(this).apply {
            this.hint = hint
            setText(value)
            if (password) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        fun button(text: String, action: () -> Unit) = Button(this).apply {
            this.text = text
            setOnClickListener { action() }
        }

        root.addView(TextView(this).apply { text = "PG Notif Listener"; textSize = 22f })
        status = TextView(this).apply { textSize = 15f; setPadding(0, 16, 0, 0) }
        root.addView(status)

        root.addView(label("URL server pg-notif-web (https://… atau http://127.0.0.1:3300 untuk Termux lokal)"))
        urlInput = input("http://127.0.0.1:3300", Prefs.serverUrl(this))
        root.addView(urlInput)

        root.addView(label("WEBHOOK_SECRET (sama persis dengan .env server)"))
        secretInput = input("secret", Prefs.secret(this), password = true)
        root.addView(secretInput)

        root.addView(label("Package yang dipantau (pisah koma)"))
        packagesInput = input("id.dana,com.shopee.id", Prefs.packages(this).joinToString(","))
        root.addView(packagesInput)

        root.addView(button("Simpan pengaturan") {
            Prefs.save(this, urlInput.text.toString(), secretInput.text.toString(), packagesInput.text.toString())
            Prefs.log(this, "Pengaturan disimpan")
            refresh()
        })
        root.addView(button("1. Izinkan akses notifikasi") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        root.addView(button("2. Whitelist battery saver") {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        })
        root.addView(button("Mulai heartbeat") {
            val intent = Intent(this, HeartbeatService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            refresh()
        })
        root.addView(button("Stop heartbeat") {
            stopService(Intent(this, HeartbeatService::class.java))
            refresh()
        })
        root.addView(button("Tes kirim ke server") {
            Thread {
                for (queued in Prefs.drainQueue(this)) {
                    val (ok, info) = Sender.post(this, "/api/webhook/notification", queued)
                    if (!ok) Prefs.enqueue(this, queued)
                    Prefs.log(this, "Retry antrean: $info")
                }
                val payload = JSONObject().put("ts", System.currentTimeMillis()).toString()
                val (ok, info) = Sender.post(this, "/api/heartbeat", payload)
                Prefs.log(this, if (ok) "Tes OK: $info" else "Tes GAGAL: $info")
                runOnUiThread { refresh() }
            }.start()
        })

        root.addView(label("Log"))
        logView = TextView(this).apply { textSize = 12f; typeface = android.graphics.Typeface.MONOSPACE }
        root.addView(logView)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        val listenerOn = enabled.contains(packageName)
        status.text = if (listenerOn) "Status: listener AKTIF ✅" else "Status: listener BELUM diizinkan ❌"
        logView.text = Prefs.logText(this).ifEmpty { "(belum ada log)" }
    }
}
