package com.namazim.app.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Plain GETs to the weather service. Nothing but the query itself is sent. */
object Http {
    private const val TIMEOUT_MS = 12_000

    fun get(base: String, params: List<Pair<String, String>>): String {
        val query = params.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val connection = URL("$base?$query").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "Namazim-Android")
            val code = connection.responseCode
            check(code == 200) { "HTTP $code" }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
