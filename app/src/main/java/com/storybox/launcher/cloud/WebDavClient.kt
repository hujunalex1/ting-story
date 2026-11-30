package com.storybox.launcher.cloud

import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

object WebDavClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val PROPFIND_BODY = """
        <?xml version="1.0" encoding="utf-8"?>
        <d:propfind xmlns:d="DAV:">
          <d:prop>
            <d:displayname/>
            <d:getcontentlength/>
            <d:resourcetype/>
          </d:prop>
        </d:propfind>
    """.trimIndent()

    fun listFolder(config: CloudSourceConfig, folderUrl: String): List<CloudFileItem> {
        val targetUrl = ensureTrailingSlash(folderUrl.ifBlank { config.baseUrl })
        val reqBuilder = Request.Builder()
            .url(targetUrl)
            .header("Depth", "1")
            .method("PROPFIND", PROPFIND_BODY.toRequestBody("application/xml; charset=utf-8".toMediaType()))

        authHeader(config)?.let { reqBuilder.header("Authorization", it) }

        http.newCall(reqBuilder.build()).execute().use { resp ->
            val body = resp.body?.string() ?: ""
            if (resp.code !in 200..299) {
                throw Exception("WebDAV 请求失败 (${resp.code})，请检查地址和账号密码")
            }
            return parsePropfindXml(targetUrl, body)
        }
    }

    fun resolvePlayableStream(config: CloudSourceConfig, fileUrl: String): PlayableStream {
        val headers = mutableMapOf<String, String>()
        authHeader(config)?.let { headers["Authorization"] = it }
        return PlayableStream(
            url = fileUrl,
            headers = headers,
            cacheKey = "webdav_${fileUrl.hashCode()}"
        )
    }

    private fun authHeader(config: CloudSourceConfig): String? {
        if (config.username.isBlank() && config.password.isBlank()) return null
        return Credentials.basic(config.username, config.password)
    }

    private fun ensureTrailingSlash(url: String): String =
        if (url.endsWith("/")) url else "$url/"

    private fun parsePropfindXml(requestUrl: String, xml: String): List<CloudFileItem> {
        val results = mutableListOf<CloudFileItem>()
        val baseUri = URI(requestUrl)
        val reqPathNorm = decodePath(baseUri.rawPath).trimEnd('/')

        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var inResponse = false
        var href = ""
        var displayName = ""
        var isCollection = false
        var contentLength = 0L
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase()
                    currentTag = name
                    if (name == "response") {
                        inResponse = true
                        href = ""
                        displayName = ""
                        isCollection = false
                        contentLength = 0L
                    } else if (inResponse && name == "collection") {
                        isCollection = true
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inResponse) {
                        val txt = parser.text?.trim() ?: ""
                        if (txt.isNotEmpty()) {
                            when (currentTag) {
                                "href" -> href += txt
                                "displayname" -> displayName += txt
                                "getcontentlength" -> contentLength = txt.toLongOrNull() ?: 0L
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase()
                    if (name == "response" && inResponse) {
                        inResponse = false
                        if (href.isNotBlank()) {
                            val resolved = try {
                                baseUri.resolve(href).toString()
                            } catch (_: Exception) {
                                href
                            }
                            val itemPath = try {
                                decodePath(URI(resolved).rawPath).trimEnd('/')
                            } catch (_: Exception) {
                                href.trimEnd('/')
                            }
                            // 跳过当前目录本身
                            if (itemPath != reqPathNorm) {
                                val finalName = displayName.ifBlank {
                                    itemPath.substringAfterLast('/')
                                }
                                if (finalName.isNotBlank()) {
                                    results.add(
                                        CloudFileItem(
                                            id = resolved,
                                            name = finalName,
                                            isFolder = isCollection || href.endsWith("/"),
                                            sizeBytes = contentLength
                                        )
                                    )
                                }
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }

        return results.sortedWith(compareBy<CloudFileItem> { !it.isFolder }.thenBy { it.name })
    }

    private fun decodePath(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        return try {
            URLDecoder.decode(raw, "UTF-8")
        } catch (_: Exception) {
            raw
        }
    }
}
