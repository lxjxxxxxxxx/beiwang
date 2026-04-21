package com.lxj.beiwang.webdav

import java.io.File
import java.net.URI
import java.net.URLDecoder
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class WebDavConfig(
    val baseUrl: String = "",
    val username: String = "",
    val password: String = "",
)

data class WebDavItem(
    val name: String,
    val href: String,
    val isDirectory: Boolean,
)

class WebDavClient {
    private val client = OkHttpClient()

    fun listDirectory(config: WebDavConfig, directoryUrl: String): List<WebDavItem> {
        val body = """
            <?xml version="1.0" encoding="utf-8" ?>
            <d:propfind xmlns:d="DAV:">
              <d:prop>
                <d:displayname />
                <d:resourcetype />
              </d:prop>
            </d:propfind>
        """.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(normalizeDirectoryUrl(directoryUrl))
            .header("Authorization", Credentials.basic(config.username, config.password))
            .header("Depth", "1")
            .method("PROPFIND", body)
            .build()

        client.newCall(request).execute().use { response ->
            check(response.isSuccessful || response.code == 207) {
                "WebDAV 目录读取失败：${response.code}"
            }
            val xml = response.body?.string().orEmpty()
            return parsePropfindResponse(xml, normalizeDirectoryUrl(directoryUrl))
        }
    }

    fun uploadFile(config: WebDavConfig, directoryUrl: String, file: File, remoteName: String) {
        val targetUrl = normalizeDirectoryUrl(directoryUrl) + remoteName
        val request = Request.Builder()
            .url(targetUrl)
            .header("Authorization", Credentials.basic(config.username, config.password))
            .put(file.asRequestBody("application/octet-stream".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "WebDAV 上传失败：${response.code}" }
        }
    }

    private fun parsePropfindResponse(xml: String, currentUrl: String): List<WebDavItem> {
        val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
            setInput(xml.reader())
        }
        val items = mutableListOf<WebDavItem>()
        var currentHref = ""
        var currentName = ""
        var isDirectory = false
        var insideResponse = false
        var insideResourceType = false

        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "response" -> {
                            insideResponse = true
                            currentHref = ""
                            currentName = ""
                            isDirectory = false
                        }

                        "href" -> if (insideResponse) currentHref = parser.nextText()
                        "displayname" -> if (insideResponse) currentName = parser.nextText()
                        "resourcetype" -> insideResourceType = true
                        "collection" -> if (insideResourceType) isDirectory = true
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "resourcetype" -> insideResourceType = false
                        "response" -> {
                            val normalizedHref = resolveHref(currentUrl, currentHref)
                            val normalizedCurrent = normalizeDirectoryUrl(currentUrl)
                            if (normalizedHref.isNotBlank() && normalizedHref != normalizedCurrent) {
                                items += WebDavItem(
                                    name = currentName.ifBlank {
                                        normalizedHref.trimEnd('/').substringAfterLast('/').ifBlank { "/" }
                                    },
                                    href = normalizedHref,
                                    isDirectory = isDirectory,
                                )
                            }
                            insideResponse = false
                        }
                    }
                }
            }
            parser.next()
        }

        return items.sortedWith(
            compareBy<WebDavItem> { !it.isDirectory }.thenBy { it.name.lowercase() }
        )
    }

    private fun normalizeDirectoryUrl(url: String): String {
        return normalizeHref(url).let { if (it.endsWith("/")) it else "$it/" }
    }

    private fun resolveHref(baseUrl: String, href: String): String {
        val trimmedHref = href.trim()
        if (trimmedHref.isBlank()) {
            return ""
        }
        val decoded = URLDecoder.decode(trimmedHref, "UTF-8")
        return if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
            normalizeDirectoryCandidate(decoded)
        } else {
            val resolved = URI(normalizeDirectoryUrl(baseUrl)).resolve(decoded).toString()
            normalizeDirectoryCandidate(resolved)
        }
    }

    private fun normalizeDirectoryCandidate(url: String): String {
        return if (url.endsWith("/")) url else url
    }

    private fun normalizeHref(href: String): String {
        return URLDecoder.decode(href.trim(), "UTF-8")
    }
}
