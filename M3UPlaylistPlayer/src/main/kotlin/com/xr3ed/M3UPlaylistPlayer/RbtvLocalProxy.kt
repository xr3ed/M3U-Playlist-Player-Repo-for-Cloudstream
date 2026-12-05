package com.xr3ed.M3UPlaylistPlayer

import android.util.Base64
import com.lagradost.cloudstream3.app
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Proxy HTTP lokal (127.0.0.1) untuk stream RBTV+ agar playlist HLS cukup di-resolve
 * sekali dari Cloudflare Worker per sesi tonton, lalu pembaruan segmen dan dekode
 * host CDN (_ctump / _s2) berjalan sepenuhnya di perangkat pengguna.
 */
object RbtvLocalProxy {

    data class Session(
        @Volatile var upstreamUrl: String,
        val workerResolveUrl: String,
        @Volatile var referer: String,
        @Volatile var origin: String,
        @Volatile var userAgent: String,
        @Volatile var lastHealMs: Long = 0L
    )

    data class ResolvedResult(
        val playbackUrl: String,
        val headers: Map<String, String>
    )

    private val proxyStarted = AtomicBoolean(false)
    @Volatile
    private var proxyPort: Int = -1
    private val idCounter = AtomicInteger(1)
    private val sessions = ConcurrentHashMap<String, Session>()
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r, "RbtvLocalProxy-Client").apply { isDaemon = true }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun isRbtvResolverUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("rbtv-resolver") && (lower.contains("/live/") || lower.contains("/rbtv/"))
    }

    suspend fun resolveToLocalUrl(
        workerUrl: String,
        existingHeaders: Map<String, String>
    ): ResolvedResult? {
        val cleanUrl = workerUrl.substringBefore("#")
        val resolveUrl = buildResolveUrl(cleanUrl)
        val session = fetchWorkerSession(resolveUrl, existingHeaders) ?: return null
        val port = ensureProxyStarted()
        if (port <= 0) return null

        pruneOldSessions()
        val sid = idCounter.getAndIncrement().toString()
        sessions[sid] = session

        val outHeaders = LinkedHashMap<String, String>(existingHeaders)
        if (session.userAgent.isNotEmpty()) outHeaders["User-Agent"] = session.userAgent
        if (session.referer.isNotEmpty()) outHeaders["Referer"] = session.referer
        if (session.origin.isNotEmpty()) outHeaders["Origin"] = session.origin

        return ResolvedResult(
            playbackUrl = "http://127.0.0.1:$port/rbtv/$sid.m3u8",
            headers = outHeaders
        )
    }

    private fun buildResolveUrl(cleanUrl: String): String {
        val sep = if (cleanUrl.contains("?")) "&" else "?"
        return "${cleanUrl}${sep}resolve=json"
    }

    private suspend fun fetchWorkerSession(
        resolveUrl: String,
        fallbackHeaders: Map<String, String>
    ): Session? {
        return try {
            val resp = app.get(resolveUrl, timeout = 10)
            if (resp.code != 200) return null
            parseSessionJson(resp.text, resolveUrl, fallbackHeaders)
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchWorkerSessionSync(
        resolveUrl: String,
        fallbackHeaders: Map<String, String>
    ): Session? {
        return try {
            val req = Request.Builder().url(resolveUrl).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body.string()
                parseSessionJson(body, resolveUrl, fallbackHeaders)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSessionJson(
        body: String,
        resolveUrl: String,
        fallbackHeaders: Map<String, String>
    ): Session? {
        val json = JSONObject(body)
        val upstreamUrl = json.optString("url", "").trim()
        if (upstreamUrl.isEmpty()) return null

        val referer = json.optString("referer", "").trim()
            .ifEmpty { fallbackHeaders["Referer"] ?: fallbackHeaders["referer"] ?: "" }
        val origin = json.optString("origin", "").trim().ifEmpty {
            if (referer.isNotEmpty()) {
                try {
                    val u = URI(referer)
                    "${u.scheme}://${u.authority}"
                } catch (_: Exception) {
                    ""
                }
            } else ""
        }
        val ua = json.optString("userAgent", "").trim()
            .ifEmpty { fallbackHeaders["User-Agent"] ?: fallbackHeaders["user-agent"] ?: "" }

        return Session(
            upstreamUrl = upstreamUrl,
            workerResolveUrl = resolveUrl,
            referer = referer,
            origin = origin,
            userAgent = ua
        )
    }

    private fun pruneOldSessions() {
        if (sessions.size <= 32) return
        val keys = sessions.keys.toList()
        for (k in keys.take(sessions.size - 16)) {
            sessions.remove(k)
        }
    }

    @Synchronized
    private fun ensureProxyStarted(): Int {
        if (proxyStarted.get() && proxyPort > 0) return proxyPort
        return try {
            val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
            proxyPort = server.localPort
            proxyStarted.set(true)
            Thread {
                while (proxyStarted.get()) {
                    try {
                        val socket = server.accept()
                        executor.execute { handleClient(socket) }
                    } catch (_: Exception) {
                        if (!proxyStarted.get()) break
                    }
                }
            }.apply {
                isDaemon = true
                name = "RbtvLocalProxy-Accept"
                start()
            }
            proxyPort
        } catch (_: Exception) {
            proxyStarted.set(false)
            -1
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 10000
            val reader = socket.getInputStream().bufferedReader()
            val reqLine = reader.readLine() ?: return
            val parts = reqLine.split(" ")
            if (parts.size < 2 || (parts[0] != "GET" && parts[0] != "HEAD")) {
                writeStatus(socket, 405, "Method Not Allowed")
                return
            }
            val isHead = parts[0] == "HEAD"
            val reqTarget = parts[1]

            while (true) {
                val line = reader.readLine()
                if (line.isNullOrEmpty()) break
            }

            val path = reqTarget.substringBefore("?")
            val queryStr = reqTarget.substringAfter("?", "")
            val params = parseQueryParams(queryStr)

            val sid: String
            var targetUrl: String? = null
            if (path.startsWith("/rbtv/")) {
                sid = path.removePrefix("/rbtv/").removeSuffix(".m3u8")
            } else if (path == "/sub") {
                sid = params["sid"] ?: ""
                targetUrl = params["u"]?.let { decodeBase64Url(it) }
            } else {
                writeStatus(socket, 404, "Not Found")
                return
            }

            val session = sessions[sid]
            if (session == null) {
                writeStatus(socket, 404, "Session Not Found")
                return
            }

            if (isHead) {
                writePlaylistResponse(socket, ByteArray(0), headOnly = true)
                return
            }

            val fetchUrl = targetUrl ?: session.upstreamUrl
            var result = fetchUpstreamPlaylist(fetchUrl, session)

            // Self-heal once per 15s cooldown if upstream token expired
            if (!result.ok && shouldReheal(result.code, session)) {
                session.lastHealMs = System.currentTimeMillis()
                val refreshed = fetchWorkerSessionSync(
                    session.workerResolveUrl,
                    buildMap {
                        if (session.userAgent.isNotEmpty()) put("User-Agent", session.userAgent)
                        if (session.referer.isNotEmpty()) put("Referer", session.referer)
                    }
                )
                if (refreshed != null) {
                    session.upstreamUrl = refreshed.upstreamUrl
                    session.referer = refreshed.referer
                    session.origin = refreshed.origin
                    session.userAgent = refreshed.userAgent
                    val retryUrl = targetUrl ?: session.upstreamUrl
                    result = fetchUpstreamPlaylist(retryUrl, session)
                }
            }

            if (!result.ok) {
                writeStatus(socket, if (result.code > 0) result.code else 502, "Upstream Error")
                return
            }

            val rewritten = rewritePlaylist(result.body, result.finalUrl, sid)
            writePlaylistResponse(socket, rewritten.toByteArray(Charsets.UTF_8), headOnly = false)
        } catch (_: Exception) {
            // client closed or network timeout
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private data class UpstreamResponse(val ok: Boolean, val code: Int, val body: String, val finalUrl: String)

    private fun fetchUpstreamPlaylist(url: String, session: Session): UpstreamResponse {
        return try {
            val builder = Request.Builder().url(url).header("Accept", "*/*")
            if (session.userAgent.isNotEmpty()) builder.header("User-Agent", session.userAgent)
            if (session.referer.isNotEmpty()) builder.header("Referer", session.referer)
            if (session.origin.isNotEmpty()) builder.header("Origin", session.origin)
            client.newCall(builder.build()).execute().use { resp ->
                val text = resp.body.string()
                UpstreamResponse(resp.isSuccessful, resp.code, text, resp.request.url.toString())
            }
        } catch (_: Exception) {
            UpstreamResponse(false, 502, "", url)
        }
    }

    private fun shouldReheal(code: Int, session: Session): Boolean {
        if (code != 403 && code != 404 && code != 410 && code != 471) return false
        return System.currentTimeMillis() - session.lastHealMs > 15_000L
    }

    internal fun rewritePlaylist(m3u8Text: String, upstreamUrl: String, sid: String): String {
        val upstreamUri = URI(upstreamUrl)
        val path = upstreamUri.path ?: "/"
        val basePath = path.substring(0, path.lastIndexOf("/") + 1)

        return m3u8Text.lines().joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                return@joinToString line
            }
            if (trimmed.contains(".m3u8")) {
                val absUrl = upstreamUri.resolve(trimmed).toString()
                val b64 = Base64.encodeToString(
                    absUrl.toByteArray(Charsets.UTF_8),
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                )
                return@joinToString "http://127.0.0.1:$proxyPort/sub?sid=$sid&u=$b64"
            }
            if (trimmed.contains("?") && (trimmed.contains("_ctump=") || trimmed.contains(".json") || trimmed.contains(".ts"))) {
                rewriteSegmentLine(trimmed, basePath)?.let { return@joinToString it }
            }
            try {
                upstreamUri.resolve(trimmed).toString()
            } catch (_: Exception) {
                trimmed
            }
        }
    }

    private fun rewriteSegmentLine(trimmed: String, basePath: String): String? {
        return try {
            val segPath = trimmed.substringBefore("?")
            val queryStr = trimmed.substringAfter("?")
            val queryMap = parseQueryParams(queryStr)
            val ver = queryMap["_ver"] ?: ""
            val ctumpRaw = queryMap["_ctump"] ?: ""
            val realHost = extractRealCdnHost(ctumpRaw) ?: return null

            val filename = segPath.substringAfterLast("/")
            val s2 = md5Hex("$filename,$ver,00")
            val newQuery = if (queryStr.contains("_s2=")) {
                queryStr.replace(Regex("""_s2=[^&]+"""), "_s2=$s2")
            } else {
                "$queryStr&_s2=$s2"
            }
            "https://$realHost$basePath$filename?$newQuery"
        } catch (_: Exception) {
            null
        }
    }

    private fun extractRealCdnHost(ctumpRaw: String): String? {
        if (ctumpRaw.isEmpty()) return null
        val decoded = decodeCtu(ctumpRaw)
        if (decoded.isEmpty()) return null
        val entries = decoded.split(",").mapNotNull { item ->
            val parts = item.split(":")
            val ccode = parts.getOrNull(0) ?: return@mapNotNull null
            val right = parts.getOrNull(1) ?: return@mapNotNull null
            val host = if (right.contains("@")) right.substringAfter("@") else right
            ccode to host
        }
        val best = entries.find { it.first.startsWith("AS-") || it.first == "WW" } ?: entries.firstOrNull()
        return best?.second?.takeIf { it.isNotEmpty() }
    }

    private fun decodeCtu(str: String): String {
        return try {
            val decoded = URLDecoder.decode(str, "UTF-8")
            if (decoded.length <= 8) return ""
            val r13 = rot13(decoded.substring(8))
            String(Base64.decode(r13, Base64.DEFAULT), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    private fun rot13(s: String): String {
        val out = StringBuilder(s.length)
        for (c in s) {
            out.append(
                when (c) {
                    in 'a'..'z' -> if (c <= 'm') c + 13 else c - 13
                    in 'A'..'Z' -> if (c <= 'M') c + 13 else c - 13
                    else -> c
                }
            )
        }
        return out.toString()
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return BigInteger(1, digest).toString(16).padStart(32, '0')
    }

    private fun decodeBase64Url(b64: String): String? {
        return try {
            String(Base64.decode(b64, Base64.URL_SAFE), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseQueryParams(queryStr: String): Map<String, String> {
        if (queryStr.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in queryStr.split("&")) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                map[pair.substring(0, eq)] = pair.substring(eq + 1)
            } else if (pair.isNotEmpty()) {
                map[pair] = ""
            }
        }
        return map
    }

    private fun writeStatus(socket: Socket, code: Int, reason: String) {
        val out = socket.getOutputStream()
        out.write("HTTP/1.1 $code $reason\r\nConnection: close\r\n\r\n".toByteArray())
        out.flush()
    }

    private fun writePlaylistResponse(socket: Socket, body: ByteArray, headOnly: Boolean) {
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/vnd.apple.mpegurl\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "Cache-Control: public, max-age=2\r\n" +
            "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(header.toByteArray(Charsets.UTF_8))
        if (!headOnly && body.isNotEmpty()) {
            out.write(body)
        }
        out.flush()
    }
}
