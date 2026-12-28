package id.fandiplay.pgnotif

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Prefs {
    private const val NAME = "pgnotif"

    fun serverUrl(ctx: Context): String =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("server_url", "")!!.trim().trimEnd('/')

    fun secret(ctx: Context): String =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("secret", "")!!.trim()

    /** Packages whose notifications are forwarded, e.g. id.dana, com.shopee.id */
    fun packages(ctx: Context): Set<String> =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("packages", "id.dana,com.shopee.id")!!
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun save(ctx: Context, url: String, secret: String, packages: String) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("server_url", url.trim())
            .putString("secret", secret.trim())
            .putString("packages", packages.trim())
            .apply()
    }

    // ---- failed-send queue (retried on next notification / test button) ----
    fun enqueue(ctx: Context, json: String) {
        val prefs = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val queue = JSONArray(prefs.getString("queue", "[]"))
        queue.put(json)
        prefs.edit().putString("queue", queue.toString()).apply()
    }

    fun drainQueue(ctx: Context): List<String> {
        val prefs = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val queue = JSONArray(prefs.getString("queue", "[]"))
        val items = (0 until queue.length()).map { queue.getString(it) }
        prefs.edit().putString("queue", "[]").apply()
        return items
    }

    // ---- visible log, newest last, capped ----
    fun log(ctx: Context, message: String) {
        val prefs = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val lines = (prefs.getString("log", "")!! + "\n[$time] $message")
            .lines().filter { it.isNotBlank() }.takeLast(60)
        prefs.edit().putString("log", lines.joinToString("\n")).apply()
    }

    fun logText(ctx: Context): String =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString("log", "")!!

    // ---- payment history shown on the home screen, newest first, capped ----
    data class HistoryEntry(
        val amount: Long,
        val title: String,
        val text: String,
        val time: Long,
        val status: String,
        val payment: Boolean
    )

    fun addHistory(ctx: Context, entry: HistoryEntry) {
        val prefs = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("history", "[]"))
        val obj = JSONObject()
            .put("amount", entry.amount)
            .put("title", entry.title)
            .put("text", entry.text)
            .put("time", entry.time)
            .put("status", entry.status)
            .put("payment", entry.payment)
        val out = JSONArray()
        out.put(obj)
        for (i in 0 until minOf(arr.length(), 99)) out.put(arr.getJSONObject(i))
        prefs.edit().putString("history", out.toString()).apply()
    }

    fun history(ctx: Context): List<HistoryEntry> {
        val prefs = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("history", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            HistoryEntry(
                amount = o.optLong("amount"),
                title = o.optString("title"),
                text = o.optString("text"),
                time = o.optLong("time"),
                status = o.optString("status"),
                payment = o.optBoolean("payment", true)
            )
        }
    }
}
