package id.fandiplay.pgnotif

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object Sender {
    /** POST JSON to <server><path> signed with HMAC-SHA256. Blocking: call off the main thread. */
    fun post(ctx: Context, path: String, json: String): Pair<Boolean, String> {
        val base = Prefs.serverUrl(ctx)
        if (base.isEmpty()) return false to "URL server belum diisi"
        return try {
            val conn = URL(base + path).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            val secret = Prefs.secret(ctx)
            if (secret.isNotEmpty()) {
                conn.setRequestProperty("x-signature", hmacHex(secret, json))
            }
            conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText() ?: ""
            conn.disconnect()
            (code in 200..299) to "HTTP $code $body".take(200)
        } catch (e: Exception) {
            false to (e.message ?: e.javaClass.simpleName)
        }
    }

    private fun hmacHex(secret: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
