package com.example.arcanaprice

import org.brotli.dec.BrotliInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

internal object Net {
    private val ALLOWED_HOSTS = setOf(
        "steamcommunity.com",
        "community.steamstatic.com",
        "api.skinport.com",
        "lis-skins.com",
        "market.dota2.net",
        "www.cbr-xml-daily.ru",
        "open.er-api.com",
    )

    fun bytes(
        url: String,
        maxBytes: Long = 2L * 1024 * 1024,
        timeoutMs: Int = 12_000,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        transfer(url, out, false, maxBytes, timeoutMs)
        return out.toByteArray()
    }

    fun text(
        url: String,
        br: Boolean = false,
        maxBytes: Long = 2L * 1024 * 1024,
        timeoutMs: Int = 12_000,
    ): String = transfer(url, ByteArrayOutputStream(), br, maxBytes, timeoutMs)
        .toString(Charsets.UTF_8.name())

    private fun transfer(
        url: String,
        out: ByteArrayOutputStream,
        br: Boolean,
        maxBytes: Long,
        timeoutMs: Int,
    ): ByteArrayOutputStream {
        var next = URL(url)
        repeat(4) { hop ->
            require(next.protocol == "https" && next.host in ALLOWED_HOSTS) {
                "Refused host: ${next.host}"
            }
            require(next.port == -1 || next.port == 443) { "Refused port" }
            require(next.userInfo == null) { "Refused credentials" }
            val connection = next.openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = timeoutMs
                connection.readTimeout = timeoutMs
                connection.setRequestProperty("User-Agent", "ArcanaPrice/1.0 (Android)")
                connection.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.8")
                if (br) connection.setRequestProperty("Accept-Encoding", "br")
                val status = connection.responseCode
                if (status in setOf(301, 302, 303, 307, 308)) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Redirect without Location")
                    next = URL(next, location)
                    if (hop == 3) throw IOException("Too many redirects")
                    return@repeat
                }
                if (status !in 200..299) {
                    val challenge = connection.getHeaderField("cf-mitigated")
                    if (challenge == "challenge") throw IOException("защита Cloudflare (попробуйте позже)")
                    if (status == 429) throw IOException("Steam ограничил запросы (429), подождём")
                    throw IOException("HTTP $status от ${next.host}")
                }
                val encoding = connection.contentEncoding.orEmpty().lowercase()
                connection.inputStream.use { raw ->
                    val decoded: InputStream = when {
                        encoding.contains("br") -> BrotliInputStream(raw)
                        encoding.contains("gzip") -> GZIPInputStream(raw)
                        else -> raw
                    }
                    decoded.use { copyLimited(it, out, maxBytes) }
                }
                return out
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    private fun copyLimited(input: InputStream, out: ByteArrayOutputStream, limit: Long) {
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > limit) throw IOException("Payload too large")
            out.write(buffer, 0, count)
        }
    }
}
