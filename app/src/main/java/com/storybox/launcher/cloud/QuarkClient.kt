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

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun listFolder(cookie: String, pdirFid: String = "0"): List<CloudFileItem> {
        val fid = if (pdirFid.isBlank()) "0" else pdirFid
        val all = mutableListOf<CloudFileItem>()
        var page = 1
        var hasMore = true
        while (page <= 20 && hasMore) {
            val url = "https://drive-pc.quark.cn/1/clouddrive/file/sort" +
                "?pr=ucpro&fr=pc&uc_param_str=&pdir_fid=$fid" +
                "&_page=$page&_size=100&_fetch_total=1&_fetch_sub_dirs=0" +
                "&_sort=file_type:asc,file_name:asc"

            val req = Request.Builder()
                .url(url)
                .header("Cookie", cookie)
                .header("Referer", QUARK_REFERER)
                .header("User-Agent", QUARK_UA)
                .get()
                .build()

            http.newCall(req).execute().use { resp ->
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

    fun resolveDownloadUrl(cookie: String, fid: String): PlayableStream {
        val url = "https://drive-pc.quark.cn/1/clouddrive/file/download?pr=ucpro&fr=pc"
        val jsonBody = """{"fids":["$fid"]}"""
        val req = Request.Builder()
            .url(url)
            .header("Cookie", cookie)
            .header("Referer", QUARK_REFERER)
            .header("User-Agent", QUARK_UA)
            .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string() ?: throw Exception("夸克直链获取失败")
            if (!resp.isSuccessful) {
                throw Exception("获取播放地址失败 (${resp.code})")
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
                    "Cookie" to cookie,
                    "Referer" to QUARK_REFERER,
                    "User-Agent" to QUARK_UA
                ),
                cacheKey = "quark_$fid"
            )
        }
    }
}
