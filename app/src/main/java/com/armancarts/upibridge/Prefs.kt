package com.armancarts.upibridge

import android.content.Context

/**
 * Everything the bridge needs to know lives here: the server endpoint, the shared
 * secret, and which apps to read. Nothing is hard-coded, so the same APK works
 * against a preview or a live deployment.
 */
object Prefs {
    private const val FILE = "upibridge"
    private const val K_ENDPOINT = "endpoint"
    private const val K_SECRET = "secret"
    private const val K_PACKAGES = "packages"
    private const val K_QUEUE = "queue"
    private const val K_LAST = "last_status"

    // Left blank on purpose: the address is pasted from the admin panel, so this
    // public repository carries no pointer to anyone's deployment.
    const val DEFAULT_ENDPOINT = ""
    const val DEFAULT_PACKAGES = "com.phonepe.app.business\ncom.phonepe.app\ncom.paytm.business"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun endpoint(ctx: Context): String =
        sp(ctx).getString(K_ENDPOINT, DEFAULT_ENDPOINT) ?: DEFAULT_ENDPOINT

    fun secret(ctx: Context): String = sp(ctx).getString(K_SECRET, "") ?: ""

    fun packagesRaw(ctx: Context): String =
        sp(ctx).getString(K_PACKAGES, DEFAULT_PACKAGES) ?: DEFAULT_PACKAGES

    fun packages(ctx: Context): Set<String> =
        packagesRaw(ctx).split('\n', ',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun save(ctx: Context, endpoint: String, secret: String, packages: String) {
        sp(ctx).edit()
            .putString(K_ENDPOINT, endpoint.trim())
            .putString(K_SECRET, secret.trim())
            .putString(K_PACKAGES, packages.trim())
            .apply()
    }

    fun lastStatus(ctx: Context): String = sp(ctx).getString(K_LAST, "No activity yet.") ?: ""

    fun setLastStatus(ctx: Context, value: String) {
        sp(ctx).edit().putString(K_LAST, value).apply()
    }

    /** Notifications that could not be delivered yet, oldest first. */
    fun queue(ctx: Context): MutableList<String> {
        val raw = sp(ctx).getString(K_QUEUE, "[]") ?: "[]"
        val list = ArrayList<String>()
        runCatching {
            val arr = org.json.JSONArray(raw)
            for (i in 0 until arr.length()) list.add(arr.getString(i))
        }
        return list
    }

    fun saveQueue(ctx: Context, items: List<String>) {
        val arr = org.json.JSONArray()
        items.forEach { arr.put(it) }
        sp(ctx).edit().putString(K_QUEUE, arr.toString()).apply()
    }
}
