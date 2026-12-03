package com.storybox.launcher.cloud

import com.google.gson.JsonParser
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

object QuarkClient {

    const val QUARK_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) quark-cloud-drive/2.5.20 Chrome/100.0.4896.160 Electron/18.3.5.4-b478491100 Safari/537.36 Channel/pckk_other_ch"
    const val QUARK_REFERER = "https://pan.quark.cn/"
    const val QUARK_ORIGIN = "https://pan.quark.cn"

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /**
     * 把 HTTP 响应头中的 Set-Cookie（尤其是夸克每 24h 轮换的 __puus）合并覆盖到现有 Cookie 字符串中。
     */
    fun mergeCookies(existingCookie: String, setCookieHeaders: List<String>): String {
        if (setCookieHeaders.isEmpty()) return existingCookie
        val map = linkedMapOf<String, String>()
        existingCookie.split(";").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val k = part.substring(0, idx).trim()
                val v = part.substring(idx + 1).trim()
                if (k.isNotEmpty()) map[k] = v
            }
        }
        var changed = false
        setCookieHeaders.forEach { rawHeader ->
            val firstPair = rawHeader.substringBefore(';').trim()
            val idx = firstPair.indexOf('=')
            if (idx > 0) {
                val k = firstPair.substring(0, idx).trim()
                val v = firstPair.substring(idx + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty() && !v.equals("deleted", ignoreCase = true)) {
                    if (map[k] != v) {
                        map[k] = v
                        changed = true
                    }
                }
            }
        }
        if (!changed) return existingCookie
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    /**
     * 主动请求夸克账号会话接口，触发服务端下发最新 Set-Cookie（刷新 __puus）。
     */
    fun refreshCookie(cookie: String): String {
        var current = cookie
        val endpoints = listOf(
            "https://pan.quark.cn/account/info?fr=pc&platform=pc",
            "https://drive-pc.quark.cn/1/clouddrive/member?pr=ucpro&fr=pc&fetch_subscribe=true&_ch=home"
        )
        for (url in endpoints) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Cookie", current)
                    .header("Referer", QUARK_REFERER)
                    .header("Origin", QUARK_ORIGIN)
                    .header("User-Agent", QUARK_UA)
                    .get()
                    .build()
                http.newCall(req).execute().use { resp ->
                    val merged = mergeCookies(current, resp.headers("Set-Cookie"))
                    if (merged != current) {
                        current = merged
                    }
                }
            } catch (_: Exception) {
                // 单次保活刷新失败不阻断后续直链解析
            }
        }
        return current
    }

    fun listFolder(
        cookie: String,
        pdirFid: String = "0",
        onCookieUpdated: ((String) -> Unit)? = null
    ): List<CloudFileItem> {
        val fid = if (pdirFid.isBlank()) "0" else pdirFid
        val all = mutableListOf<CloudFileItem>()
        var activeCookie = cookie
        var page = 1
        var hasMore = true
        while (page <= 20 && hasMore) {
            val url = "https://drive-pc.quark.cn/1/clouddrive/file/sort" +
                "?pr=ucpro&fr=pc&uc_param_str=&pdir_fid=$fid" +
                "&_page=$page&_size=100&_fetch_total=1&_fetch_sub_dirs=0" +
                "&_sort=file_type:asc,file_name:asc"

            val req = Request.Builder()
                .url(url)
                .header("Cookie", activeCookie)
                .header("Referer", QUARK_REFERER)
                .header("Origin", QUARK_ORIGIN)
                .header("User-Agent", QUARK_UA)
                .get()
                .build()

            http.newCall(req).execute().use { resp ->
                val merged = mergeCookies(activeCookie, resp.headers("Set-Cookie"))
                if (merged != activeCookie) {
                    activeCookie = merged
                    onCookieUpdated?.invoke(activeCookie)
                }
                val body = resp.body?.string() ?: throw Exception("夸克接口返回为空 (${resp.code})")
                if (!resp.isSuccessful) {
                    throw Exception("夸克请求失败 (${resp.code})，请重新登录夸克网盘")
                }
                val root = JsonParser.parseString(body).asJsonObject
                val status = root.get("status")?.asInt ?: -1
                if (status != 200) {
                    val msg = root.get("message")?.asString ?: "登录已失效"
                    throw Exception("夸克错误: $msg")
                }
                val listArr = root.getAsJsonObject("data")?.getAsJsonArray("list")
                if (listArr == null || listArr.size() == 0) {
                    hasMore = false
                } else {
                    for (el in listArr) {
                        val obj = el.asJsonObject
                        val itemFid = obj.get("fid")?.asString ?: continue
                        val fileName = obj.get("file_name")?.asString ?: continue
                        val isDir = obj.get("dir")?.asBoolean == true ||
                            (obj.get("file_type")?.asInt ?: 1) == 0
                        val size = obj.get("size")?.asLong ?: 0L
                        all.add(CloudFileItem(id = itemFid, name = fileName, isFolder = isDir, sizeBytes = size))
                    }
                    if (listArr.size() < 100) hasMore = false
                }
            }
            page++
        }
        return all
    }

    fun resolveDownloadUrl(
        cookie: String,
        fid: String,
        forceRefreshCookie: Boolean = false,
        onCookieUpdated: ((String) -> Unit)? = null
    ): PlayableStream {
        var activeCookie = cookie
        if (forceRefreshCookie) {
            val refreshed = refreshCookie(activeCookie)
            if (refreshed != activeCookie) {
                activeCookie = refreshed
                onCookieUpdated?.invoke(activeCookie)
            }
        }

        val url = "https://drive-pc.quark.cn/1/clouddrive/file/download?pr=ucpro&fr=pc"
        val jsonBody = """{"fids":["$fid"]}"""

        fun requestOnce(reqCookie: String): Pair<Int, Pair<String, String>> {
            val req = Request.Builder()
                .url(url)
                .header("Cookie", reqCookie)
                .header("Referer", QUARK_REFERER)
                .header("Origin", QUARK_ORIGIN)
                .header("User-Agent", QUARK_UA)
                .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            http.newCall(req).execute().use { resp ->
                val merged = mergeCookies(reqCookie, resp.headers("Set-Cookie"))
                val body = resp.body?.string().orEmpty()
                return resp.code to (merged to body)
            }
        }

        var (code, payload) = requestOnce(activeCookie)
        var (mergedCookie, body) = payload
        if (mergedCookie != activeCookie) {
            activeCookie = mergedCookie
            onCookieUpdated?.invoke(activeCookie)
        }

        // 若接口直接返回 401/412 且尚未强制刷新过 Cookie，自动刷新 __puus 重试一次
        if ((code == 412 || code == 401) && !forceRefreshCookie) {
            val refreshed = refreshCookie(activeCookie)
            if (refreshed != activeCookie) {
                activeCookie = refreshed
                onCookieUpdated?.invoke(activeCookie)
            }
            val retry = requestOnce(activeCookie)
            code = retry.first
            mergedCookie = retry.second.first
            body = retry.second.second
            if (mergedCookie != activeCookie) {
                activeCookie = mergedCookie
                onCookieUpdated?.invoke(activeCookie)
            }
        }

        if (body.isBlank()) throw Exception("夸克直链获取失败 ($code)")
        if (code !in 200..299) {
            throw Exception("获取播放地址失败 ($code)，请在家长中心重新登录夸克网盘")
        }

        val root = JsonParser.parseString(body).asJsonObject
        val arr = root.getAsJsonArray("data")
        if (arr == null || arr.size() == 0) {
            val msg = root.get("message")?.asString ?: "无下载权限或 Cookie 失效"
            throw Exception("夸克直链错误: $msg")
        }
        val dUrl = arr[0].asJsonObject.get("download_url")?.asString
            ?: throw Exception("夸克未返回播放地址")

        return PlayableStream(
            url = dUrl,
            headers = mapOf(
                "Cookie" to activeCookie,
                "Referer" to QUARK_REFERER,
                "Origin" to QUARK_ORIGIN,
                "User-Agent" to QUARK_UA
            ),
            cacheKey = "quark_$fid"
        )
    }
}
