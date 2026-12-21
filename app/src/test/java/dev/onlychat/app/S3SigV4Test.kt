package dev.onlychat.app

import dev.onlychat.app.data.sync.AwsSigV4Signer
import dev.onlychat.app.data.sync.S3StorageAdapter
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class S3SigV4Test {

    @Test
    fun awsSigV4MatchesOfficialVector() {
        val emptyPayloadHash = AwsSigV4Signer.sha256Hex(ByteArray(0))
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            emptyPayloadHash
        )
        val signed = AwsSigV4Signer.sign(
            method = "GET",
            canonicalUri = "/test.txt",
            queryParams = emptyMap(),
            host = "examplebucket.s3.amazonaws.com",
            region = "us-east-1",
            service = "s3",
            accessKeyId = "AKIAIOSFODNN7EXAMPLE",
            secretAccessKey = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
            payloadHash = emptyPayloadHash,
            amzDate = "20130524T000000Z"
        )
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request, SignedHeaders=host;x-amz-content-sha256;x-amz-date, Signature=df548e2ce037944d03f3e68682813b093763996d597cf890ca3d9037fd231eb4",
            signed.authorization
        )
    }

    @Test
    fun rfc3986EncodesSpecialCharactersCorrectly() {
        assertEquals("a%2Fb%2Bc%3Dd%20e~f-g_h.i", AwsSigV4Signer.rfc3986Encode("a/b+c=d e~f-g_h.i", encodeSlash = true))
        assertEquals("a/b%2Bc%3Dd", AwsSigV4Signer.rfc3986Encode("a/b+c=d", encodeSlash = false))
    }

    @Test
    fun listObjectsV2PaginatesAcrossMultiplePagesBeyond1000Objects() = runTest {
        var requestCount = 0
        val rawTokensSeen = mutableListOf<String>()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requestCount++
                val req = chain.request()
                val rawQuery = req.url.encodedQuery.orEmpty()
                val params = rawQuery.split('&')
                    .filter { it.contains('=') }
                    .associate {
                        val (k, v) = it.split('=', limit = 2)
                        k to URLDecoder.decode(v, "UTF-8")
                    }
                val rawToken = params["continuation-token"]
                if (rawToken != null) rawTokensSeen += rawQuery

                val (range, truncated, nextToken) = when (rawToken) {
                    null -> Triple(0 until 500, true, "tok/page+2=abc")
                    "tok/page+2=abc" -> Triple(500 until 1000, true, "tok/page+3=xyz")
                    "tok/page+3=xyz" -> Triple(1000 until 1250, false, null)
                    else -> error("Unexpected continuation-token: $rawToken")
                }

                val xml = buildString {
                    append("""<?xml version="1.0" encoding="UTF-8"?>""")
                    append("<ListBucketResult>")
                    append("<IsTruncated>").append(truncated).append("</IsTruncated>")
                    if (nextToken != null) {
                        append("<NextContinuationToken>").append(nextToken).append("</NextContinuationToken>")
                    }
                    for (i in range) {
                        append("<Contents>")
                        append("<Key>onlychat-sync/blobs/obj_").append(i.toString().padStart(4, '0')).append("</Key>")
                        append("<Size>").append(100 + i).append("</Size>")
                        append("<LastModified>2026-12-21T12:00:00.000Z</LastModified>")
                        append("</Contents>")
                    }
                    append("</ListBucketResult>")
                }

                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(xml.toResponseBody("application/xml".toMediaType()))
                    .build()
            }
            .build()

        val adapter = S3StorageAdapter(
            endpoint = "https://example.r2.cloudflarestorage.com",
            bucket = "test-bucket",
            region = "auto",
            prefix = "onlychat-sync",
            accessKeyId = "test-ak",
            secretAccessKey = "test-sk",
            usePathStyle = true,
            client = mockClient
        )
        val listed = adapter.list("blobs")
        assertEquals("Must fetch all 3 pages", 3, requestCount)
        assertEquals("Must not truncate at 1000", 1250, listed.size)
        assertTrue(listed.any { it.path == "blobs/obj_0000" })
        assertTrue(listed.any { it.path == "blobs/obj_1249" })
        assertTrue(
            "Continuation token must be RFC-3986 encoded in query string",
            rawTokensSeen.any { it.contains("continuation-token=tok%2Fpage%2B2%3Dabc") }
        )
    }
}
