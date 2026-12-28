package id.fandiplay.pgnotif

import android.content.Context
import org.json.JSONArray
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
}
