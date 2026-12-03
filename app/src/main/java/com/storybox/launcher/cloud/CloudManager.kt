package com.storybox.launcher.cloud

import com.storybox.launcher.StoryBoxApp
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

object CloudManager {

    private val AUDIO_EXTS = setOf("mp3", "m4a", "wav", "ogg", "flac", "aac")

    fun isAudioFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext.isNotEmpty() && AUDIO_EXTS.contains(ext)
    }

    fun listFolder(config: CloudSourceConfig, folderId: String): List<CloudFileItem> {
        return when (config.type) {
            SourceType.QUARK -> QuarkClient.listFolder(config.cookie, folderId) { updatedCookie ->
                persistUpdatedCookie(config, updatedCookie)
            }
            SourceType.WEBDAV -> WebDavClient.listFolder(config, folderId)
            SourceType.BAIDU -> BaiduPanClient.listFolder(config, folderId)
            SourceType.ALIYUN -> throw Exception("阿里云盘需在开放平台申请 ClientID 后激活（也可先通过 WebDAV / OpenList 挂载）")
            SourceType.LOCAL -> emptyList()
        }
    }

    fun resolveStream(
        config: CloudSourceConfig,
        remoteFileId: String,
        forceRefreshAuth: Boolean = false
    ): PlayableStream {
        return when (config.type) {
            SourceType.QUARK -> QuarkClient.resolveDownloadUrl(
                cookie = config.cookie,
                fid = remoteFileId,
                forceRefreshCookie = forceRefreshAuth
            ) { updatedCookie ->
                persistUpdatedCookie(config, updatedCookie)
            }
            SourceType.WEBDAV -> WebDavClient.resolvePlayableStream(config, remoteFileId)
            SourceType.BAIDU -> BaiduPanClient.resolvePlayableStream(config, remoteFileId)
            SourceType.ALIYUN -> throw Exception("阿里云盘尚未配置开放平台授权")
            SourceType.LOCAL -> throw Exception("本地文件无需解析云端直链")
        }
    }

    private fun persistUpdatedCookie(config: CloudSourceConfig, updatedCookie: String) {
        if (updatedCookie.isBlank() || updatedCookie == config.cookie) return
        runCatching {
            val store = StoryBoxApp.instance.cloudStore
            val latest = store.getSourceById(config.id) ?: config
            if (latest.cookie != updatedCookie) {
                store.saveSource(latest.copy(cookie = updatedCookie))
            }
        }
    }

    fun extractAudioTracks(items: List<CloudFileItem>): List<CachedCloudTrack> {
        return items
            .filter { !it.isFolder && isAudioFile(it.name) }
            .sortedWith(NaturalNameComparator)
            .map { item ->
                val baseName = item.name.substringBeforeLast('.')
                CachedCloudTrack(
                    remoteFileId = item.id,
                    title = StoryRepository.cleanTrackTitle(baseName),
                    sizeBytes = item.sizeBytes
                )
            }
    }

    fun extractSubFolders(items: List<CloudFileItem>): List<CloudFileItem> {
        return items
            .filter { it.isFolder && !it.name.startsWith(".") }
            .sortedWith(NaturalNameComparator)
    }

    suspend fun scanCollectionBooks(
        config: CloudSourceConfig,
        folders: List<CloudFileItem>,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): List<CachedCloudBook> = coroutineScope {
        val sortedFolders = folders.sortedWith(NaturalNameComparator)
        val total = sortedFolders.size
        val completed = AtomicInteger(0)
        val gate = Semaphore(4)

        val results = sortedFolders.map { folder ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val book = try {
                        val children = listFolder(config, folder.id)
                        val tracks = extractAudioTracks(children)
                        if (tracks.isNotEmpty()) {
                            CachedCloudBook(
                                remoteFolderId = folder.id,
                                name = folder.name,
                                tracks = tracks
                            )
                        } else {
                            // 若子目录内还套了一层子目录，合并其下一层音频
                            val subDirs = extractSubFolders(children)
                            val nestedTracks = mutableListOf<CachedCloudTrack>()
                            for (sub in subDirs) {
                                val subChildren = listFolder(config, sub.id)
                                nestedTracks.addAll(extractAudioTracks(subChildren))
                            }
                            if (nestedTracks.isNotEmpty()) {
                                CachedCloudBook(
                                    remoteFolderId = folder.id,
                                    name = folder.name,
                                    tracks = nestedTracks
                                )
                            } else {
                                null
                            }
                        }
                    } catch (_: Exception) {
                        null
                    }
                    val doneCount = completed.incrementAndGet()
                    withContext(Dispatchers.Main) {
                        onProgress(doneCount, total)
                    }
                    book
                }
            }
        }.awaitAll()

        results.filterNotNull()
    }

    private object NaturalNameComparator : Comparator<CloudFileItem> {
        private val chunkRegex = Regex("(\\d+|\\D+)")
        override fun compare(a: CloudFileItem, b: CloudFileItem): Int {
            val c1 = chunkRegex.findAll(a.name).map { it.value }.toList()
            val c2 = chunkRegex.findAll(b.name).map { it.value }.toList()
            val len = minOf(c1.size, c2.size)
            for (i in 0 until len) {
                val s1 = c1[i]
                val s2 = c2[i]
                val n1 = s1.toLongOrNull()
                val n2 = s2.toLongOrNull()
                val cmp = if (n1 != null && n2 != null) n1.compareTo(n2) else s1.compareTo(s2)
                if (cmp != 0) return cmp
            }
            return c1.size.compareTo(c2.size)
        }
    }
}
