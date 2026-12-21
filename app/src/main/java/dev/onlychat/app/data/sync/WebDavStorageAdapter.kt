package dev.onlychat.app.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Pure OkHttp WebDAV adapter (PROPFIND Depth: 1, MKCOL, HEAD, GET, PUT, DELETE).
 * Compatible with Nextcloud, Alist, Nutstore/坚果云, and Nginx WebDAV.
 */
class WebDavStorageAdapter(
    baseUrl: String,
    private val username: String = "",
    private val password: String = "",
    private val bearerToken: String = "",
    private val client: OkHttpClient = defaultClient()
) : RemoteStorageAdapter {

    private val rootUrl = baseUrl.trim().trimEnd('/') + "/"
    private val authHeader: String? = when {
        bearerToken.isNotBlank() -> "Bearer $bearerToken"
        username.isNotBlank() || password.isNotBlank() -> Credentials.basic(username, password, StandardCharsets.UTF_8)
        else -> null
    }

    private fun fullUrl(path: String): String {
        val clean = path.trim().trimStart('/')
        return if (clean.isEmpty()) rootUrl else rootUrl + clean
    }

    private fun Request.Builder.withAuth(): Request.Builder = apply {
        authHeader?.let { header("Authorization", it) }
    }

    private suspend fun <T> executeWithRetry(build: () -> Request, handle: (okhttp3.Response) -> T): T =
        withContext(Dispatchers.IO) {
            var attempt = 0
            var delayMs = 400L
            while (true) {
                attempt++
                val resp = client.newCall(build()).execute()
                if ((resp.code == 429 || resp.code == 503) && attempt < 4) {
                    val retryAfter = resp.header("Retry-After")?.toLongOrNull()?.times(1000L)
                    resp.close()
                    delay((retryAfter ?: delayMs).coerceAtMost(5_000L))
                    delayMs *= 2
                    continue
                }
                return@withContext resp.use { handle(it) }
            }
            @Suppress("UNREACHABLE_CODE")
            error("Unreachable retry state")
        }

    override suspend fun ensureRoot() {
        val subDirs = listOf(
            "",
            SyncVaultLayout.DIR_HEADS,
            SyncVaultLayout.DIR_META,
            SyncVaultLayout.DIR_CONVS,
            SyncVaultLayout.DIR_BLOBS
        )
        for (dir in subDirs) {
            val url = fullUrl(dir).let { if (it.endsWith("/")) it else "$it/" }
            executeWithRetry(
                build = { Request.Builder().url(url).method("MKCOL", null).withAuth().build() },
                handle = { resp ->
                    // 201 Created, 405 Method Not Allowed (already exists), 301/409 ok if root exists
                    if (!resp.isSuccessful && resp.code != 405 && resp.code != 301 && resp.code != 302 && resp.code != 200) {
                        if (dir.isEmpty() || resp.code != 409) {
                            throw IOException("WebDAV MKCOL 失败 ($dir): HTTP ${resp.code}")
                        }
                    }
                }
            )
        }
    }

    override suspend fun list(dir: String): List<RemoteObjectMeta> {
        val cleanDir = dir.trim().trim('/')
        val url = fullUrl(cleanDir).let { if (it.endsWith("/")) it else "$it/" }
        val propBody = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:getcontentlength/><d:getlastmodified/><d:resourcetype/></d:prop></d:propfind>"""
            .toRequestBody("application/xml; charset=utf-8".toMediaType())

        val xml = executeWithRetry(
            build = {
                Request.Builder()
                    .url(url)
                    .method("PROPFIND", propBody)
                    .header("Depth", "1")
                    .withAuth()
                    .build()
            },
            handle = { resp ->
                if (resp.code == 404) ""
                else {
                    if (!resp.isSuccessful && resp.code != 207) {
                        throw IOException("WebDAV PROPFIND 失败 ($cleanDir): HTTP ${resp.code}")
                    }
                    resp.body?.string().orEmpty()
                }
            }
        )
        if (xml.isBlank()) return emptyList()
        return parseMultiStatus(xml, cleanDir)
    }

    override suspend fun exists(path: String): Boolean = executeWithRetry(
        build = { Request.Builder().url(fullUrl(path)).head().withAuth().build() },
        handle = { resp -> resp.isSuccessful }
    )

    override suspend fun get(path: String): ByteArray = executeWithRetry(
        build = { Request.Builder().url(fullUrl(path)).get().withAuth().build() },
        handle = { resp ->
            if (!resp.isSuccessful) throw IOException("WebDAV GET 失败 ($path): HTTP ${resp.code}")
            resp.body?.bytes() ?: ByteArray(0)
        }
    )

    override suspend fun put(path: String, stream: InputStream, contentLength: Long) {
        val bytes = stream.readBytes()
        val body = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = bytes.size.toLong()
            override fun writeTo(sink: BufferedSink) {
                sink.write(bytes)
            }
        }
        executeWithRetry(
            build = { Request.Builder().url(fullUrl(path)).put(body).withAuth().build() },
            handle = { resp ->
                if (!resp.isSuccessful) throw IOException("WebDAV PUT 失败 ($path): HTTP ${resp.code}")
            }
        )
    }

    override suspend fun delete(path: String) {
        executeWithRetry(
            build = { Request.Builder().url(fullUrl(path)).delete().withAuth().build() },
            handle = { resp ->
                if (!resp.isSuccessful && resp.code != 404) {
                    throw IOException("WebDAV DELETE 失败 ($path): HTTP ${resp.code}")
                }
            }
        )
    }

    private fun parseMultiStatus(xml: String, dirPrefix: String): List<RemoteObjectMeta> {
        val responseRegex = Regex("""<(?:[a-zA-Z0-9_-]+:)?response\b[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?response>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val hrefRegex = Regex("""<(?:[a-zA-Z0-9_-]+:)?href[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?href>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val lenRegex = Regex("""<(?:[a-zA-Z0-9_-]+:)?getcontentlength[^>]*>(\d+)</(?:[a-zA-Z0-9_-]+:)?getcontentlength>""", RegexOption.IGNORE_CASE)
        val modRegex = Regex("""<(?:[a-zA-Z0-9_-]+:)?getlastmodified[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?getlastmodified>""", RegexOption.IGNORE_CASE)
        val colRegex = Regex("""<(?:[a-zA-Z0-9_-]+:)?collection\b""", RegexOption.IGNORE_CASE)

        val out = mutableListOf<RemoteObjectMeta>()
        for (match in responseRegex.findAll(xml)) {
            val block = match.groupValues[1]
            if (colRegex.containsMatchIn(block)) continue
            val rawHref = hrefRegex.find(block)?.groupValues?.get(1)?.trim() ?: continue
            val decoded = runCatching { URLDecoder.decode(rawHref, "UTF-8") }.getOrDefault(rawHref)
            val fileName = decoded.trimEnd('/').substringAfterLast('/')
            if (fileName.isBlank()) continue
            val relPath = if (dirPrefix.isBlank()) fileName else "$dirPrefix/$fileName"
            val size = lenRegex.find(block)?.groupValues?.get(1)?.toLongOrNull() ?: -1L
            val modMs = modRegex.find(block)?.groupValues?.get(1)?.trim()?.let(::parseHttpDate) ?: 0L
            out += RemoteObjectMeta(relPath, size, modMs)
        }
        return out
    }

    private fun parseHttpDate(raw: String): Long {
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
        )
        for (p in patterns) {
            val sdf = SimpleDateFormat(p, Locale.US).apply { timeZone = TimeZone.getTimeZone("GMT") }
            val parsed = runCatching { sdf.parse(raw)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
