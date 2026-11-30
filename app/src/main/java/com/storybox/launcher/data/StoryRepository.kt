package com.storybox.launcher.data

import android.graphics.Color
import android.os.Environment
import com.storybox.launcher.cloud.CloudStore
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.model.StoryAlbum
import com.storybox.launcher.model.StoryTrack
import java.io.File
import java.util.Locale

object StoryRepository {

    val STORIES_ROOT: File
        get() = File(Environment.getExternalStorageDirectory(), "Music/Stories")

    private val AUDIO_EXTS = setOf("mp3", "m4a", "wav", "ogg", "flac", "aac")

    // 柔和护眼马卡龙绘本配色板 (startColor, endColor, accentColor)
    private val PALETTE = listOf(
        Triple(Color.parseColor("#FFE4C8"), Color.parseColor("#FFD0A8"), Color.parseColor("#E67E22")), // 暖杏橙
        Triple(Color.parseColor("#FFDCE5"), Color.parseColor("#FFC2D4"), Color.parseColor("#E85D75")), // 蜜桃粉
        Triple(Color.parseColor("#D8F3DC"), Color.parseColor("#B7E4C7"), Color.parseColor("#2D9A62")), // 薄荷绿
        Triple(Color.parseColor("#D6ECFF"), Color.parseColor("#B8DEFF"), Color.parseColor("#3B82F6")), // 天空蓝
        Triple(Color.parseColor("#EDE0FF"), Color.parseColor("#D8C2FF"), Color.parseColor("#7C5CFA")), // 香芋紫
        Triple(Color.parseColor("#FFF2B2"), Color.parseColor("#FFE580"), Color.parseColor("#D98A00"))  // 奶酪黄
    )

    fun scanAlbums(prefs: StoryPrefs, cloudStore: CloudStore? = null): List<StoryAlbum> {
        val albums = mutableListOf<StoryAlbum>()
        var colorIdx = 0

        // 1. 扫描本地存储 /sdcard/Music/Stories/
        val root = STORIES_ROOT
        if (root.exists() && root.isDirectory) {
            val dirs = root.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }
                ?.sortedWith(compareBy({ sortPriority(it.name) }, { it.name }))
                ?: emptyList()

            dirs.forEach { dir ->
                val files = dir.listFiles { f ->
                    f.isFile && !f.name.startsWith(".") &&
                        AUDIO_EXTS.contains(f.extension.lowercase(Locale.ROOT))
                }?.sortedWith(NaturalFileComparator) ?: emptyList()

                if (files.isNotEmpty()) {
                    val tracks = files.mapIndexed { tIdx, file ->
                        val cleanTitle = cleanTrackTitle(file.nameWithoutExtension)
                        StoryTrack(
                            id = file.absolutePath,
                            title = cleanTitle,
                            filePath = file.absolutePath,
                            albumName = dir.name,
                            albumPath = dir.absolutePath,
                            index = tIdx,
                            durationMs = prefs.getTrackDuration(file.absolutePath),
                            sourceType = SourceType.LOCAL
                        )
                    }
                    val doneCount = tracks.count { prefs.isTrackCompleted(it.filePath) }
                    val colors = PALETTE[colorIdx++ % PALETTE.size]
                    albums.add(
                        StoryAlbum(
                            name = dir.name,
                            dirPath = dir.absolutePath,
                            tracks = tracks,
                            emoji = pickEmoji(dir.name),
                            cardColorStart = colors.first,
                            cardColorEnd = colors.second,
                            accentColor = colors.third,
                            completedCount = doneCount,
                            sourceType = SourceType.LOCAL
                        )
                    )
                }
            }
        }

        // 2. 合并已挂载的网盘故事专辑（夸克 / WebDAV / 百度 / 阿里）
        cloudStore?.getMountedAlbums()?.forEach { mounted ->
            if (mounted.tracks.isNotEmpty()) {
                val albumKey = "cloud_album://${mounted.sourceId}/${mounted.remoteFolderId}"
                val tracks = mounted.tracks.mapIndexed { tIdx, ct ->
                    val trackKey = "cloud://${mounted.sourceId}/${ct.remoteFileId}"
                    StoryTrack(
                        id = trackKey,
                        title = ct.title,
                        filePath = trackKey,
                        albumName = mounted.name,
                        albumPath = albumKey,
                        index = tIdx,
                        durationMs = prefs.getTrackDuration(trackKey),
                        sourceType = mounted.sourceType,
                        sourceId = mounted.sourceId,
                        remoteFileId = ct.remoteFileId
                    )
                }
                val doneCount = tracks.count { prefs.isTrackCompleted(it.filePath) }
                val colors = PALETTE[colorIdx++ % PALETTE.size]
                albums.add(
                    StoryAlbum(
                        name = mounted.name,
                        dirPath = albumKey,
                        tracks = tracks,
                        emoji = pickEmoji(mounted.name),
                        cardColorStart = colors.first,
                        cardColorEnd = colors.second,
                        accentColor = colors.third,
                        completedCount = doneCount,
                        sourceType = mounted.sourceType,
                        sourceId = mounted.sourceId,
                        remoteFolderId = mounted.remoteFolderId
                    )
                )
            }
        }

        return albums
    }

    private fun sortPriority(name: String): Int = when {
        name.contains("西游") -> 0
        name.contains("睡前") -> 1
        name.contains("童话") -> 2
        name.contains("儿歌") -> 3
        name.contains("成语") -> 4
        else -> 10
    }

    private fun pickEmoji(name: String): String = when {
        name.contains("西游") -> "🐵"
        name.contains("睡前") || name.contains("晚安") -> "🌙"
        name.contains("童话") || name.contains("公主") -> "🏰"
        name.contains("儿歌") || name.contains("音乐") -> "🎵"
        name.contains("成语") || name.contains("古诗") || name.contains("国学") -> "📜"
        name.contains("恐龙") || name.contains("动物") -> "🦕"
        name.contains("科普") || name.contains("宇宙") -> "🚀"
        name.contains("英语") -> "🔤"
        else -> "📖"
    }

    fun cleanTrackTitle(raw: String): String {
        val trimmed = raw.trim()
        val dupPrefix = Regex("^(\\d+)\\s+\\1\\s*")
        return if (dupPrefix.containsMatchIn(trimmed)) {
            trimmed.replaceFirst(dupPrefix, "$1 ")
        } else {
            trimmed
        }
    }

    private object NaturalFileComparator : Comparator<File> {
        private val chunkRegex = Regex("(\\d+|\\D+)")
        override fun compare(a: File, b: File): Int {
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
