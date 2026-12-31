package id.fandiplay.pgnotif

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * QNCheck home (listener status, today's caught total, payment history)
 * plus a settings page (connection inputs, system switches, heartbeat,
 * test send, log). Modern minimalist fintech style, framework views only.
 */
class MainActivity : Activity() {
    private lateinit var statusPill: TextView
    private lateinit var totalToday: TextView
    private lateinit var totalSub: TextView
    private lateinit var historyBox: LinearLayout
    private lateinit var homePage: LinearLayout
    private lateinit var settingsPage: LinearLayout
    private lateinit var navHome: TextView
    private lateinit var navSettings: TextView
    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var urlInput: EditText
    private lateinit var secretInput: EditText
    private lateinit var packagesInput: EditText
    private var lastLogText: String? = null

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 3000)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            if (strokeColor != null) setStroke(dp(1), strokeColor)
        }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun lp(
        width: Int = ViewGroup.LayoutParams.MATCH_PARENT,
        height: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
        top: Int = 0, bottom: Int = 0, left: Int = 0, right: Int = 0, weight: Float = 0f
    ): LinearLayout.LayoutParams = LinearLayout.LayoutParams(width, height, weight).apply {
        setMargins(dp(left), dp(top), dp(right), dp(bottom))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F2F4F7"))
        }

        homePage = buildHome()
        settingsPage = buildSettings()
        settingsPage.visibility = View.GONE

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            val stack = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            stack.addView(homePage)
            stack.addView(settingsPage)
            addView(stack)
        }
        root.addView(scroll)
        root.addView(buildBottomNav())
        setContentView(root)
    }

    private fun buildHome(): LinearLayout {
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(26), dp(22), dp(28))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#0E1626"),
                    Color.parseColor("#16203A"),
                    Color.parseColor("#5E1220")
                )
            ).apply {
                cornerRadii = floatArrayOf(
                    0f, 0f, 0f, 0f,
                    dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat()
                )
            }
        }
        statusPill = text("●  Listener aktif", 13f, Color.WHITE, bold = true).apply {
            background = rounded(Color.parseColor("#33FFFFFF"), 999)
            setPadding(dp(14), dp(7), dp(14), dp(7))
            layoutParams = lp(width = ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        header.addView(statusPill)
        header.addView(text("Tertangkap hari ini", 14f, Color.parseColor("#C7CEDD")).apply {
            layoutParams = lp(top = 22)
        })
        totalToday = text("Rp0", 40f, Color.WHITE, bold = true)
        header.addView(totalToday)
        totalSub = text("Belum ada pembayaran hari ini", 13f, Color.parseColor("#C7CEDD"))
        header.addView(totalSub)
        page.addView(header)

        page.addView(text("Riwayat", 17f, Color.parseColor("#141A26"), bold = true).apply {
            setPadding(dp(22), dp(20), dp(22), dp(4))
        })
        historyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(20))
        }
        page.addView(historyBox)
        return page
    }

    private fun historyCard(e: Prefs.HistoryEntry): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(Color.WHITE, 20)
            elevation = dp(2).toFloat()
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = lp(bottom = 12)
        }
        val icon = text(
            if (e.payment) "↙" else "🔔", 20f,
            if (e.payment) Color.parseColor("#1E7B34") else Color.parseColor("#667085"),
            bold = true
        ).apply {
            gravity = Gravity.CENTER
            background = rounded(
                Color.parseColor(if (e.payment) "#DDF3E2" else "#E8EBF0"), 14
            )
            layoutParams = lp(width = dp(48), height = dp(48), right = 12)
        }
        card.addView(icon)

        val middle = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = lp(width = 0, weight = 1f)
        }
        middle.addView(
            text(
                if (e.payment) formatRupiah(e.amount) else "Bukan pembayaran masuk",
                16f, Color.parseColor("#141A26"), bold = true
            )
        )
        val whenText = SimpleDateFormat("d MMM, HH.mm", Locale("id", "ID"))
            .format(Date(e.time))
        middle.addView(text(whenText, 12f, Color.parseColor("#667085")).apply {
            layoutParams = lp(top = 3)
        })
        val desc = listOf(e.title, e.text).filter { it.isNotBlank() }.joinToString("\n")
        if (desc.isNotBlank()) {
            middle.addView(text(desc, 12f, Color.parseColor("#667085")).apply {
                layoutParams = lp(top = 2)
                maxLines = 3
            })
        }
        card.addView(middle)

        val sent = e.status == "Terkirim"
        val badge = text(
            e.status, 11f,
            Color.parseColor(if (sent) "#1E7B34" else "#667085"), bold = true
        ).apply {
            background = rounded(
                Color.parseColor(if (sent) "#DDF3E2" else "#E8EBF0"), 999
            )
            setPadding(dp(10), dp(5), dp(10), dp(5))
            layoutParams = lp(width = ViewGroup.LayoutParams.WRAP_CONTENT, left = 8)
        }
        card.addView(badge)
        return card
    }

    private fun buildSettings(): LinearLayout {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        page.addView(text("Pengaturan", 24f, Color.parseColor("#141A26"), bold = true))
        status = text("", 14f, Color.parseColor("#344054"), bold = true).apply {
            layoutParams = lp(top = 8, bottom = 8)
        }
        page.addView(status)

        fun label(s: String) = text(s, 13f, Color.parseColor("#344054"), bold = true).apply {
            layoutParams = lp(top = 16, bottom = 6)
        }
        fun input(hint: String, value: String, password: Boolean = false) =
            EditText(this).apply {
                this.hint = hint
                setText(value)
                textSize = 15f
                if (password) inputType =
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                background = rounded(Color.WHITE, 14, Color.parseColor("#D0D5DD"))
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = lp()
            }
        fun button(s: String, primary: Boolean = false, action: () -> Unit) =
            Button(this).apply {
                text = s
                textSize = 15f
                isAllCaps = false
                setTextColor(if (primary) Color.WHITE else Color.parseColor("#141A26"))
                background = if (primary) rounded(Color.parseColor("#D92D20"), 14)
                else rounded(Color.WHITE, 14, Color.parseColor("#D0D5DD"))
                layoutParams = lp(top = 10)
                setOnClickListener { action() }
            }

        page.addView(label("URL server pg-notif-web"))
        urlInput = input("http://127.0.0.1:3300", Prefs.serverUrl(this))
        page.addView(urlInput)
        page.addView(text(
            "https://… atau http://127.0.0.1:3300 untuk Termux lokal",
            12f, Color.parseColor("#667085")
        ).apply { layoutParams = lp(top = 4) })

        page.addView(label("WEBHOOK_SECRET (sama persis dengan .env server)"))
        secretInput = input("secret", Prefs.secret(this), password = true)
        page.addView(secretInput)

        page.addView(label("Package yang dipantau (pisah koma)"))
        packagesInput = input("id.dana,com.shopee.id", Prefs.packages(this).joinToString(","))
        page.addView(packagesInput)

        page.addView(button("Simpan pengaturan", primary = true) {
            Prefs.save(
                this, urlInput.text.toString(),
                secretInput.text.toString(), packagesInput.text.toString()
            )
            Prefs.log(this, "Pengaturan disimpan")
            refresh()
        })
        page.addView(button("1. Izinkan akses notifikasi") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        page.addView(button("2. Whitelist battery saver") {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        })
        page.addView(button("Mulai heartbeat") {
            val intent = Intent(this, HeartbeatService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent)
            else startService(intent)
            refresh()
        })
        page.addView(button("Stop heartbeat") {
            stopService(Intent(this, HeartbeatService::class.java))
            refresh()
        })
        page.addView(button("Tes kirim ke server") {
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

        // --- Mode uji coba: kirim konfirmasi saldo manual ke server ---
        page.addView(label("Mode uji coba konfirmasi saldo"))
        page.addView(text(
            "Untuk pengujian tanpa transfer uang beneran. Masukkan nominal persis " +
                "total transaksi + kode unik (contoh: 1 + 22 = 23), server akan " +
                "mencocokkannya seperti notifikasi pembayaran asli.",
            12f, Color.parseColor("#667085")
        ).apply { layoutParams = lp(top = 4) })
        val testSwitch = Switch(this).apply {
            text = "Aktifkan mode uji coba"
            textSize = 15f
            isChecked = false
            layoutParams = lp(top = 10)
        }
        val testAmount = input("Nominal total + kode unik, contoh: 23", "").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            isEnabled = false
        }
        val testSend = button("Kirim konfirmasi uji coba", primary = true) {
            val amount = testAmount.text.toString().trim().toLongOrNull()
            if (amount == null || amount <= 0) {
                Prefs.log(this, "Uji coba batal: nominal tidak valid")
                refresh()
                return@button
            }
            AlertDialog.Builder(this)
                .setTitle("Kirim konfirmasi uji coba?")
                .setMessage(
                    "Server akan menerima konfirmasi saldo Rp$amount seolah-olah " +
                        "pembayaran asli masuk. Order pending dengan total persis " +
                        "Rp$amount akan ditandai LUNAS. Lanjutkan?"
                )
                .setNegativeButton("Batal", null)
                .setPositiveButton("Ya, kirim") { _, _ ->
                    Thread {
                        val pkg = Prefs.packages(this).firstOrNull() ?: "id.dana"
                        val payload = JSONObject()
                            .put("package", pkg)
                            .put("title", "UJI COBA QNCheck")
                            .put("text", "Konfirmasi uji coba Rp$amount")
                            .put("amount", amount)
                            .put("posted_at", System.currentTimeMillis())
                            .toString()
                        val (ok, info) = Sender.post(this, "/api/webhook/notification", payload)
                        Prefs.log(this, "Uji coba Rp$amount: $info")
                        Prefs.addHistory(
                            this,
                            Prefs.HistoryEntry(
                                amount, "UJI COBA QNCheck", "Konfirmasi uji coba Rp$amount",
                                System.currentTimeMillis(),
                                if (ok) "Terkirim" else "Tidak dikirim", true
                            )
                        )
                        runOnUiThread { refresh() }
                    }.start()
                }
                .show()
        }.apply { isEnabled = false; alpha = 0.5f }
        testSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                AlertDialog.Builder(this)
                    .setTitle("Aktifkan mode uji coba?")
                    .setMessage(
                        "Mode ini bisa menandai order sebagai LUNAS tanpa uang " +
                            "beneran masuk. Hanya untuk pengujian. Matikan lagi " +
                            "setelah selesai. Setuju?"
                    )
                    .setNegativeButton("Tidak") { _, _ -> testSwitch.isChecked = false }
                    .setOnCancelListener { testSwitch.isChecked = false }
                    .setPositiveButton("Setuju, aktifkan") { _, _ ->
                        testAmount.isEnabled = true
                        testSend.isEnabled = true
                        testSend.alpha = 1f
                        Prefs.log(this, "Mode uji coba DIAKTIFKAN")
                        refresh()
                    }
                    .show()
            } else {
                testAmount.isEnabled = false
                testSend.isEnabled = false
                testSend.alpha = 0.5f
                Prefs.log(this, "Mode uji coba dimatikan")
                refresh()
            }
        }
        page.addView(testSwitch)
        page.addView(testAmount)
        page.addView(testSend)

        page.addView(label("Log (ketuk untuk layar penuh)"))
        logScroll = ScrollView(this).apply {
            background = rounded(Color.WHITE, 14, Color.parseColor("#D0D5DD"))
            layoutParams = lp(height = dp(340))
            isVerticalScrollBarEnabled = true
            // Nested inside the page ScrollView: claim the touch so the log
            // itself scrolls instead of the whole settings page.
            setOnTouchListener { v, event ->
                v.parent.requestDisallowInterceptTouchEvent(true)
                false
            }
            logView = TextView(this@MainActivity).apply {
                textSize = 12f
                typeface = Typeface.MONOSPACE
                setTextColor(Color.parseColor("#344054"))
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setTextIsSelectable(true)
                setOnClickListener { showFullLog() }
            }
            addView(logView)
        }
        page.addView(logScroll)
        return page
    }

    private fun showFullLog() {
        val full = TextView(this).apply {
            text = Prefs.logText(this@MainActivity).ifEmpty { "(belum ada log)" }
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val scroll = ScrollView(this).apply { addView(full) }
        AlertDialog.Builder(this)
            .setTitle("Log lengkap")
            .setView(scroll)
            .setPositiveButton("Tutup", null)
            .setNeutralButton("Salin") { _, _ ->
                val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("QNCheck log", full.text))
            }
            .show()
        scroll.post { scroll.scrollTo(0, full.height) }
    }

    private fun buildBottomNav(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            elevation = dp(8).toFloat()
            setPadding(dp(16), dp(10), dp(16), dp(14))
        }
        fun navItem(label: String, onTap: () -> Unit): TextView =
            text(label, 15f, Color.parseColor("#667085"), bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(10), dp(8), dp(10))
                layoutParams = lp(width = 0, weight = 1f)
                setOnClickListener { onTap() }
            }
        navHome = navItem("Beranda") { showPage(home = true) }
        navSettings = navItem("Pengaturan") { showPage(home = false) }
        bar.addView(navHome)
        bar.addView(navSettings)
        showPage(home = true)
        return bar
    }

    private fun showPage(home: Boolean) {
        if (!::homePage.isInitialized) return
        homePage.visibility = if (home) View.VISIBLE else View.GONE
        settingsPage.visibility = if (home) View.GONE else View.VISIBLE
        if (::navHome.isInitialized) {
            navHome.setTextColor(Color.parseColor(if (home) "#D92D20" else "#667085"))
            navSettings.setTextColor(Color.parseColor(if (home) "#667085" else "#D92D20"))
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun formatRupiah(amount: Long): String {
        val digits = amount.toString()
        val sb = StringBuilder("Rp")
        for ((i, c) in digits.withIndex()) {
            if (i > 0 && (digits.length - i) % 3 == 0) sb.append('.')
            sb.append(c)
        }
        return sb.toString()
    }

    private fun refresh() {
        if (!::statusPill.isInitialized) return
        val enabled = Settings.Secure.getString(
            contentResolver, "enabled_notification_listeners"
        ) ?: ""
        val listenerOn = enabled.contains(packageName)
        statusPill.text = if (listenerOn) "●  Listener aktif" else "●  Listener belum diizinkan"
        status.text = if (listenerOn) "Status: listener AKTIF ✅"
        else "Status: listener BELUM diizinkan ❌"
        // Jangan fullScroll(FOCUS_DOWN): itu merebut fokus tiap refresh 3 detik
        // dan menyeret halaman Pengaturan ke kotak log. Gulir isi log saja,
        // hanya saat teksnya berubah, tanpa menyentuh fokus/scroll halaman.
        val logText = Prefs.logText(this).ifEmpty { "(belum ada log)" }
        if (logText != lastLogText) {
            lastLogText = logText
            logView.text = logText
            logScroll.post {
                val child = logScroll.getChildAt(0)
                if (child != null) logScroll.scrollTo(0, child.height)
            }
        }

        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val history = Prefs.history(this)
        val todaySent = history.filter {
            it.payment && it.status == "Terkirim" && it.time >= startOfDay
        }
        totalToday.text = formatRupiah(todaySent.sumOf { it.amount })
        totalSub.text = when {
            todaySent.isEmpty() -> "Belum ada pembayaran hari ini"
            else -> "${todaySent.size} pembayaran, semua sudah terkirim"
        }

        historyBox.removeAllViews()
        if (history.isEmpty()) {
            historyBox.addView(
                text(
                    "Belum ada notifikasi tertangkap.\nPembayaran masuk akan muncul di sini.",
                    14f, Color.parseColor("#667085")
                ).apply {
                    background = rounded(Color.WHITE, 20)
                    setPadding(dp(18), dp(18), dp(18), dp(18))
                }
            )
        } else {
            for (entry in history) historyBox.addView(historyCard(entry))
        }
    }
}
