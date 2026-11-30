package com.storybox.launcher.cloud

import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object BaiduPanClient {

    private const val WEB_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    private const val PCS_UA = "netdisk;P2SP;3.0.0.8;netdisk;11.12.3;PC;PC-Windows"
    private const val OPEN_UA = "pan.baidu.com"

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun listFolder(config: CloudSourceConfig, dirPath: String = "/"): List<CloudFileItem> {
        val dir = if (dirPath.isBlank()) "/" else dirPath
        return if (config.accessToken.isNotBlank()) {
            listFolderOpenApi(config.accessToken, dir)
        } else {
            listFolderWeb(config.cookie, dir)
        }
    }

    fun resolvePlayableStream(config: CloudSourceConfig, remoteFileId: String): PlayableStream {
        // remoteFileId 格式为 "fsId|fullPath"
        val sep = remoteFileId.indexOf('|')
        val fsId = if (sep > 0) remoteFileId.substring(0, sep) else remoteFileId
        val fullPath = if (sep > 0) remoteFileId.substring(sep + 1) else ""

        return if (config.accessToken.isNotBlank()) {
            resolveOpenApiStream(config.accessToken, fsId)
        } else {
            resolveWebPcsStream(config.cookie, fsId, fullPath)
        }
    }

    // --- 模式一：内置登录 Cookie (BDUSS) 模式（免申请 AppKey，即装即用） ---
    private fun listFolderWeb(cookie: String, dir: String): List<CloudFileItem> {
        if (cookie.isBlank()) throw Exception("百度网盘未登录，请重新登录")
        val encodedDir = URLEncoder.encode(dir, "UTF-8")
        val url = "https://pan.baidu.com/api/list?dir=$encodedDir&order=name&desc=0&num=200&page=1&web=1&showempty=0"

        val req = Request.Builder()
            .url(url)
            .header("Cookie", cookie)
            .header("Referer", "https://pan.baidu.com/disk/main")
            .header("User-Agent", WEB_UA)
            .get()
            .build()

        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string() ?: throw Exception("百度网盘返回为空 (${resp.code})")
            if (!resp.isSuccessful) {
                throw Exception("百度网盘请求失败 (${resp.code})")
            }
            val root = JsonParser.parseString(body).asJsonObject
            val errno = root.get("errno")?.asInt ?: -1
            if (errno != 0) {
                throw Exception(
                    when (errno) {
                        -6 -> "百度网盘登录已过期（errno=-6），请重新登录"
                        -9 -> "目录不存在（errno=-9）"
                        else -> "百度网盘错误（errno=$errno）"
                    }
                )
            }
            val listArr = root.getAsJsonArray("list") ?: return emptyList()
            val results = mutableListOf<CloudFileItem>()
            for (el in listArr) {
                val obj = el.asJsonObject
                val fsId = obj.get("fs_id")?.asString ?: continue
                val path = obj.get("path")?.asString ?: continue
                val name = obj.get("server_filename")?.asString ?: path.substringAfterLast('/')
                val isDir = (obj.get("isdir")?.asInt ?: 0) == 1
                val size = obj.get("size")?.asLong ?: 0L
                val idValue = if (isDir) path else "$fsId|$path"
                results.add(CloudFileItem(id = idValue, name = name, isFolder = isDir, sizeBytes = size))
            }
            return results.sortedWith(compareBy<CloudFileItem> { !it.isFolder }.thenBy { it.name })
        }
    }

    private fun resolveWebPcsStream(cookie: String, fsId: String, fullPath: String): PlayableStream {
        if (fullPath.isNotBlank()) {
            val encodedPath = URLEncoder.encode(fullPath, "UTF-8")
            val pcsUrl = "https://d.pcs.baidu.com/rest/2.0/pcs/file?method=download&app_id=250528&path=$encodedPath"
            return PlayableStream(
                url = pcsUrl,
                headers = mapOf(
                    "Cookie" to cookie,
                    "User-Agent" to PCS_UA,
                    "Referer" to "https://pan.baidu.com/"
                ),
                cacheKey = "baidu_$fsId"
            )
        }
        throw Exception("缺少百度网盘文件路径")
    }

    // --- 模式二：百度网盘官方开放平台 OpenAPI (AccessToken) ---
    private fun listFolderOpenApi(accessToken: String, dir: String): List<CloudFileItem> {
        val encodedDir = URLEncoder.encode(dir, "UTF-8")
        val url = "https://pan.baidu.com/rest/2.0/xpan/file?method=list&dir=$encodedDir&order=name&limit=200&access_token=$accessToken"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", OPEN_UA)
            .get()
            .build()

        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string() ?: throw Exception("百度 OpenAPI 返回为空")
            val root = JsonParser.parseString(body).asJsonObject
            val errno = root.get("errno")?.asInt ?: -1
            if (errno != 0) throw Exception("百度 OpenAPI 错误 (errno=$errno)")
            val listArr = root.getAsJsonArray("list") ?: return emptyList()
            val results = mutableListOf<CloudFileItem>()
            for (el in listArr) {
                val obj = el.asJsonObject
                val fsId = obj.get("fs_id")?.asString ?: continue
                val path = obj.get("path")?.asString ?: continue
                val name = obj.get("server_filename")?.asString ?: path.substringAfterLast('/')
                val isDir = (obj.get("isdir")?.asInt ?: 0) == 1
                val size = obj.get("size")?.asLong ?: 0L
                val idValue = if (isDir) path else "$fsId|$path"
                results.add(CloudFileItem(id = idValue, name = name, isFolder = isDir, sizeBytes = size))
            }
            return results.sortedWith(compareBy<CloudFileItem> { !it.isFolder }.thenBy { it.name })
        }
    }

    private fun resolveOpenApiStream(accessToken: String, fsId: String): PlayableStream {
        val url = "https://pan.baidu.com/rest/2.0/xpan/multimedia?method=filemetas&fsids=[$fsId]&dlink=1&access_token=$accessToken"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", OPEN_UA)
            .get()
            .build()

        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string() ?: throw Exception("获取百度直链失败")
            val root = JsonParser.parseString(body).asJsonObject
            val listArr = root.getAsJsonArray("list")
            if (listArr == null || listArr.size() == 0) {
                throw Exception("百度 OpenAPI 未返回 dlink")
            }
            val dlink = listArr[0].asJsonObject.get("dlink")?.asString
                ?: throw Exception("百度 OpenAPI dlink 为空")
            return PlayableStream(
                url = "$dlink&access_token=$accessToken",
                headers = mapOf("User-Agent" to OPEN_UA),
                cacheKey = "baidu_$fsId"
            )
        }
    }
}
