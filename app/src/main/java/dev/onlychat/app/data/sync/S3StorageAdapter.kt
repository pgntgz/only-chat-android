package dev.onlychat.app.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.TreeMap
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin AWS Signature Version 4 (SigV4) signer.
 * Compatible with AWS S3, Cloudflare R2 (`region = "auto"`), MinIO, and Backblaze B2.
 */
object AwsSigV4Signer {

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return toHex(digest)
    }

    fun hmacSha256(key: ByteArray, data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
    }

    fun rfc3986Encode(value: String, encodeSlash: Boolean = true): String {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        val out = StringBuilder(bytes.size)
        for (b in bytes) {
            val ch = b.toInt() and 0xFF
            val isUnreserved = (ch in 'A'.code..'Z'.code) ||
                (ch in 'a'.code..'z'.code) ||
                (ch in '0'.code..'9'.code) ||
                ch == '-'.code || ch == '_'.code || ch == '.'.code || ch == '~'.code
            when {
                isUnreserved -> out.append(ch.toChar())
                ch == '/'.code && !encodeSlash -> out.append('/')
                else -> out.append('%')
                    .append(HEX_UPPER[ch ushr 4])
                    .append(HEX_UPPER[ch and 0x0F])
            }
        }
        return out.toString()
    }

    data class SignedHeaders(
        val authorization: String,
        val amzDate: String,
        val payloadHash: String
    )

    fun sign(
        method: String,
        canonicalUri: String,
        queryParams: Map<String, String>,
        host: String,
        region: String,
        service: String = "s3",
        accessKeyId: String,
        secretAccessKey: String,
        payloadHash: String,
        amzDate: String
    ): SignedHeaders {
        val dateStamp = amzDate.substring(0, 8)
        val sortedQuery = TreeMap<String, String>()
        for ((k, v) in queryParams) {
            sortedQuery[rfc3986Encode(k, true)] = rfc3986Encode(v, true)
        }
        val canonicalQuery = sortedQuery.entries.joinToString("&") { "${it.key}=${it.value}" }

        val canonicalHeaders = buildString {
            append("host:").append(host.trim().lowercase(Locale.ROOT)).append('\n')
            append("x-amz-content-sha256:").append(payloadHash).append('\n')
            append("x-amz-date:").append(amzDate).append('\n')
        }
        val signedHeadersList = "host;x-amz-content-sha256;x-amz-date"

        val encodedUri = canonicalUri.split('/').joinToString("/") { seg -> rfc3986Encode(seg, true) }
            .ifEmpty { "/" }

        val canonicalRequest = listOf(
            method.uppercase(Locale.ROOT),
            encodedUri,
            canonicalQuery,
            canonicalHeaders,
            signedHeadersList,
            payloadHash
        ).joinToString("\n")

        val scope = "$dateStamp/$region/$service/aws4_request"
        val stringToSign = listOf(
            "AWS4-HMAC-SHA256",
            amzDate,
            scope,
            sha256Hex(canonicalRequest.toByteArray(StandardCharsets.UTF_8))
        ).joinToString("\n")

        val kDate = hmacSha256("AWS4$secretAccessKey".toByteArray(StandardCharsets.UTF_8), dateStamp)
        val kRegion = hmacSha256(kDate, region)
        val kService = hmacSha256(kRegion, service)
        val kSigning = hmacSha256(kService, "aws4_request")
        val signature = toHex(hmacSha256(kSigning, stringToSign))

        val auth = "AWS4-HMAC-SHA256 Credential=$accessKeyId/$scope, SignedHeaders=$signedHeadersList, Signature=$signature"
        return SignedHeaders(auth, amzDate, payloadHash)
    }

    fun formatAmzDate(date: Date = Date()): String {
        val sdf = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(date)
    }

    private val HEX_UPPER = "0123456789ABCDEF".toCharArray()
    private val HEX_LOWER = "0123456789abcdef".toCharArray()

    private fun toHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = HEX_LOWER[v ushr 4]
            out[i * 2 + 1] = HEX_LOWER[v and 0x0F]
        }
        return String(out)
    }
}

/**
 * Pure Kotlin FOSS S3 / Cloudflare R2 adapter over OkHttp + [AwsSigV4Signer].
 * Implements mandatory `ListObjectsV2` pagination loop on `IsTruncated` + `NextContinuationToken`.
 */
class S3StorageAdapter(
    endpoint: String,
    private val bucket: String,
    private val region: String = "auto",
    private val prefix: String = "onlychat-sync",
    private val accessKeyId: String,
    private val secretAccessKey: String,
    private val usePathStyle: Boolean = true,
    private val client: OkHttpClient = defaultClient()
) : RemoteStorageAdapter {

    private val cleanEndpoint = endpoint.trim().trimEnd('/')
    private val cleanPrefix = prefix.trim().trim('/')
    private val parsedUri = URI(cleanEndpoint)
    private val scheme = parsedUri.scheme ?: "https"
    private val hostPort = if (parsedUri.port > 0) "${parsedUri.host}:${parsedUri.port}" else parsedUri.host
    private val effectiveHost = if (usePathStyle) hostPort else "$bucket.$hostPort"

    private fun objectKey(relPath: String): String {
        val cleanRel = relPath.trim().trimStart('/')
        return when {
            cleanPrefix.isEmpty() -> cleanRel
            cleanRel.isEmpty() -> cleanPrefix
            else -> "$cleanPrefix/$cleanRel"
        }
    }

    private fun canonicalUriForKey(key: String): String {
        val cleanKey = key.trimStart('/')
        return if (usePathStyle) {
            if (cleanKey.isEmpty()) "/$bucket" else "/$bucket/$cleanKey"
        } else {
            if (cleanKey.isEmpty()) "/" else "/$cleanKey"
        }
    }

    private fun buildSignedRequest(
        method: String,
        canonicalUri: String,
        queryParams: Map<String, String> = emptyMap(),
        bodyBytes: ByteArray? = null
    ): Request {
        val payloadHash = AwsSigV4Signer.sha256Hex(bodyBytes ?: ByteArray(0))
        val amzDate = AwsSigV4Signer.formatAmzDate()
        val signed = AwsSigV4Signer.sign(
            method = method,
            canonicalUri = canonicalUri,
            queryParams = queryParams,
            host = effectiveHost,
            region = region.ifBlank { "auto" },
            accessKeyId = accessKeyId,
            secretAccessKey = secretAccessKey,
            payloadHash = payloadHash,
            amzDate = amzDate
        )
        val encodedPath = canonicalUri.split('/').joinToString("/") { AwsSigV4Signer.rfc3986Encode(it, true) }
            .ifEmpty { "/" }
        val sortedQuery = TreeMap<String, String>()
        for ((k, v) in queryParams) {
            sortedQuery[AwsSigV4Signer.rfc3986Encode(k, true)] = AwsSigV4Signer.rfc3986Encode(v, true)
        }
        val queryString = sortedQuery.entries.joinToString("&") { "${it.key}=${it.value}" }
        val fullUrl = buildString {
            append(scheme).append("://").append(effectiveHost).append(encodedPath)
            if (queryString.isNotEmpty()) append('?').append(queryString)
        }
        val reqBody = when {
            bodyBytes != null -> bodyBytes.toRequestBody("application/octet-stream".toMediaType())
            method == "PUT" || method == "POST" -> ByteArray(0).toRequestBody("application/octet-stream".toMediaType())
            else -> null
        }
        return Request.Builder()
            .url(fullUrl)
            .method(method, reqBody)
            .header("Host", effectiveHost)
            .header("x-amz-date", signed.amzDate)
            .header("x-amz-content-sha256", signed.payloadHash)
            .header("Authorization", signed.authorization)
            .build()
    }

    override suspend fun ensureRoot() {
        // Object stores have flat namespaces; probe list with max-keys=1 to verify credentials & bucket access
        withContext(Dispatchers.IO) {
            val bucketUri = if (usePathStyle) "/$bucket" else "/"
            val req = buildSignedRequest(
                method = "GET",
                canonicalUri = bucketUri,
                queryParams = mapOf(
                    "list-type" to "2",
                    "max-keys" to "1",
                    "prefix" to if (cleanPrefix.isEmpty()) "" else "$cleanPrefix/"
                )
            )
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("S3/R2 连接校验失败: HTTP ${resp.code} ${resp.body?.string().orEmpty().take(200)}")
                }
            }
        }
    }

    override suspend fun list(dir: String): List<RemoteObjectMeta> = withContext(Dispatchers.IO) {
        val dirKey = objectKey(dir).trimEnd('/')
        val fullPrefix = if (dirKey.isEmpty()) "" else "$dirKey/"
        val bucketUri = if (usePathStyle) "/$bucket" else "/"
        val results = mutableListOf<RemoteObjectMeta>()
        var continuationToken: String? = null

        do {
            val params = linkedMapOf(
                "list-type" to "2",
                "prefix" to fullPrefix
            )
            if (!continuationToken.isNullOrEmpty()) {
                params["continuation-token"] = continuationToken
            }
            val req = buildSignedRequest(
                method = "GET",
                canonicalUri = bucketUri,
                queryParams = params
            )
            val xml = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("S3 ListObjectsV2 失败 ($dir): HTTP ${resp.code}")
                }
                resp.body?.string().orEmpty()
            }
            val page = parseListObjectsV2Xml(xml)
            for (item in page.objects) {
                val rel = if (cleanPrefix.isEmpty()) item.path else item.path.removePrefix("$cleanPrefix/")
                results += item.copy(path = rel)
            }
            continuationToken = if (page.isTruncated) page.nextContinuationToken else null
        } while (!continuationToken.isNullOrEmpty())

        results
    }

    override suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        val req = buildSignedRequest("HEAD", canonicalUriForKey(objectKey(path)))
        client.newCall(req).execute().use { it.isSuccessful }
    }

    override suspend fun get(path: String): ByteArray = withContext(Dispatchers.IO) {
        val req = buildSignedRequest("GET", canonicalUriForKey(objectKey(path)))
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("S3 GET 失败 ($path): HTTP ${resp.code}")
            resp.body?.bytes() ?: ByteArray(0)
        }
    }

    override suspend fun put(path: String, stream: InputStream, contentLength: Long) {
        withContext(Dispatchers.IO) {
            val bytes = stream.readBytes()
            val req = buildSignedRequest("PUT", canonicalUriForKey(objectKey(path)), bodyBytes = bytes)
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("S3 PUT 失败 ($path): HTTP ${resp.code}")
            }
        }
    }

    override suspend fun delete(path: String) {
        withContext(Dispatchers.IO) {
            val req = buildSignedRequest("DELETE", canonicalUriForKey(objectKey(path)))
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 404 && resp.code != 204) {
                    throw IOException("S3 DELETE 失败 ($path): HTTP ${resp.code}")
                }
            }
        }
    }

    internal data class ListPage(
        val objects: List<RemoteObjectMeta>,
        val isTruncated: Boolean,
        val nextContinuationToken: String?
    )

    internal fun parseListObjectsV2Xml(xml: String): ListPage {
        val contentsRegex = Regex("""<Contents>(.*?)</Contents>""", setOf(RegexOption.DOT_MATCHES_ALL))
        val keyRegex = Regex("""<Key>(.*?)</Key>""", setOf(RegexOption.DOT_MATCHES_ALL))
        val sizeRegex = Regex("""<Size>(\d+)</Size>""")
        val modRegex = Regex("""<LastModified>(.*?)</LastModified>""")
        val truncRegex = Regex("""<IsTruncated>(true|false)</IsTruncated>""", RegexOption.IGNORE_CASE)
        val tokenRegex = Regex("""<NextContinuationToken>(.*?)</NextContinuationToken>""", setOf(RegexOption.DOT_MATCHES_ALL))

        val objs = contentsRegex.findAll(xml).mapNotNull { m ->
            val block = m.groupValues[1]
            val key = unescapeXml(keyRegex.find(block)?.groupValues?.get(1)?.trim() ?: return@mapNotNull null)
            val size = sizeRegex.find(block)?.groupValues?.get(1)?.toLongOrNull() ?: -1L
            val modMs = modRegex.find(block)?.groupValues?.get(1)?.trim()?.let(::parseIso8601) ?: 0L
            RemoteObjectMeta(key, size, modMs)
        }.toList()

        val truncated = truncRegex.find(xml)?.groupValues?.get(1).equals("true", ignoreCase = true)
        val nextToken = tokenRegex.find(xml)?.groupValues?.get(1)?.trim()?.let(::unescapeXml)?.takeIf { it.isNotEmpty() }
        return ListPage(objs, truncated, nextToken)
    }

    private fun unescapeXml(s: String): String = s
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")

    private fun parseIso8601(raw: String): Long {
        val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
        for (p in patterns) {
            val sdf = SimpleDateFormat(p, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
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
