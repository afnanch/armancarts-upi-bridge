package com.armancarts.upibridge

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Posts one payment notification to the Armancarts server. Failures are queued in
 * SharedPreferences and retried on the next notification, ping or app open, so a
 * dropped connection never loses a payment.
 */
object Uploader {

    private const val AMOUNT_RE = "(?i)(\u20b9|rs\\.?|inr)\\s*([0-9][0-9,]*(\\.[0-9]{1,2})?)"

    fun parseAmountPaise(text: String): Long {
        val m = Regex(AMOUNT_RE).find(text) ?: return 0L
        val num = m.groupValues[2].replace(",", "").toDoubleOrNull() ?: return 0L
        return Math.round(num * 100)
    }

    fun extractUtr(text: String): String? {
        Regex("(?i)\\butr[:\\s#-]*([A-Za-z0-9]{8,30})").find(text)?.let { return it.groupValues[1] }
        Regex("(?i)\\b(?:ref(?:erence)?|txn|transaction)[^A-Za-z0-9]{0,3}(?:id|no|number)?[:\\s#-]*([A-Za-z0-9]{8,30})")
            .find(text)?.let { return it.groupValues[1] }
        Regex("\\b(\\d{12})\\b").find(text)?.let { return it.groupValues[1] }
        return null
    }

    fun buildEvent(pkg: String, title: String, text: String, postedAt: Long): JSONObject {
        val body = listOf(title, text).filter { it.isNotBlank() }.joinToString(" \u00b7 ")
        return JSONObject()
            .put("event_id", "$pkg:$postedAt:${body.hashCode()}")
            .put("app", appLabel(pkg))
            .put("pkg", pkg)
            .put("title", title.take(200))
            .put("text", body.take(900))
            .put("posted_at", postedAt)
            .put("amount_paise", parseAmountPaise(body))
            .put("utr", extractUtr(body) ?: JSONObject.NULL)
            .put("device_time", System.currentTimeMillis())
    }

    fun appLabel(pkg: String): String = when (pkg) {
        "com.phonepe.app.business" -> "phonepe-business"
        "com.phonepe.app" -> "phonepe"
        "com.paytm.business" -> "paytm-business"
        "net.one97.paytm" -> "paytm"
        else -> pkg
    }

    /** PhonePe and Paytm Business both announce credits with words like these. */
    private val CREDIT_WORDS = Regex(
        "(?i)\\b(received|received from|credited|credit|deposited|payment received|money received|you have received)\\b"
    )
    private val DEBIT_WORDS = Regex(
        "(?i)\\b(debited|debit|sent|paid to|withdrawn|withdrawal|failed|declined|reversed|refund)\\b"
    )
    /** Titles that mean money came in even when the body is only an amount. */
    private val CREDIT_TITLES = Regex(
        "(?i)\\b(payment received|received|credited|credit|money received|deposit)\\b"
    )

    /**
     * Worth sending when it carries an amount and reads like money coming in.
     * Outflows are dropped unless a credit word is present too.
     */
    fun looksLikeCredit(title: String, text: String): Boolean {
        val body = "$title $text"
        if (parseAmountPaise(body) <= 0L) return false
        val credit = CREDIT_WORDS.containsMatchIn(body) || CREDIT_TITLES.containsMatchIn(title)
        if (!credit) return false
        if (DEBIT_WORDS.containsMatchIn(body) && !CREDIT_WORDS.containsMatchIn(body)) return false
        return true
    }

    /** Queue first, then try to flush. Safe to call from the listener thread. */
    fun enqueue(ctx: Context, event: JSONObject) {
        val q = Prefs.queue(ctx)
        q.add(event.toString())
        Prefs.saveQueue(ctx, q.takeLast(50))
        flush(ctx)
    }

    fun flush(ctx: Context) {
        val pending = Prefs.queue(ctx)
        if (pending.isEmpty()) return
        val remaining = ArrayList<String>()
        var lastError = ""
        for (item in pending) {
            val res = post(ctx, item, Prefs.endpoint(ctx))
            if (!res.ok) {
                remaining.add(item)
                lastError = res.message
                break
            }
        }
        Prefs.saveQueue(ctx, remaining)
        val stamp = SimpleDateFormat("dd MMM HH:mm:ss", Locale.ENGLISH).format(Date())
        Prefs.setLastStatus(
            ctx,
            if (remaining.isEmpty()) "$stamp \u00b7 sent \u00b7 queue empty"
            else "$stamp \u00b7 pending ${remaining.size} \u00b7 $lastError"
        )
    }

    private data class Result(val ok: Boolean, val message: String, val body: String)

    private fun post(ctx: Context, body: String, endpoint: String): Result {
        if (Prefs.secret(ctx).isBlank()) return Result(false, "no shared secret saved", "")
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("x-phone-secret", Prefs.secret(ctx))
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            Result(code in 200..299, "HTTP $code", text)
        } catch (e: Exception) {
            Result(false, e.message ?: "network error", "")
        } finally {
            conn?.disconnect()
        }
    }

    fun ping(ctx: Context): String {
        val payload = JSONObject()
            .put("device", android.os.Build.MODEL)
            .put("app", "armancarts-upi-bridge")
            .put("version", "1.0")
            .put("packages", Prefs.packages(ctx).joinToString(","))
            .toString()
        val endpoint = Prefs.endpoint(ctx).replace("/notify", "/ping")
        val res = post(ctx, payload, endpoint)
        val stamp = SimpleDateFormat("dd MMM HH:mm:ss", Locale.ENGLISH).format(Date())
        return if (res.ok) "$stamp \u00b7 ping ok \u00b7 ${res.body.take(120)}"
        else "$stamp \u00b7 ping failed \u00b7 ${res.message}"
    }
}
