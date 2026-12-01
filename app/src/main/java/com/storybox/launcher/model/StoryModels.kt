package com.storybox.launcher.model

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes

enum class SourceType(val displayName: String, val shortLabel: String) {
    LOCAL("本地存储", "本地"),
    QUARK("夸克网盘", "夸克"),
    WEBDAV("WebDAV", "WebDAV"),
    BAIDU("百度网盘", "百度"),
    ALIYUN("阿里云盘", "阿里")
}

data class StoryTrack(
    val id: String,
    val title: String,
    val filePath: String, // 本地为绝对路径，云端为唯一标识 (e.g. cloud://sourceId/fileId)
    val albumName: String,
    val albumPath: String,
    val index: Int,
    val durationMs: Long = 0L,
    val sourceType: SourceType = SourceType.LOCAL,
    val sourceId: String = "",
    val remoteFileId: String = ""
) {
    fun cacheKey(): String? = when (sourceType) {
        SourceType.LOCAL -> null
        SourceType.QUARK -> "quark_$remoteFileId"
        SourceType.WEBDAV -> "webdav_${remoteFileId.hashCode()}"
        SourceType.BAIDU -> {
            val sep = remoteFileId.indexOf('|')
            val fsId = if (sep > 0) remoteFileId.substring(0, sep) else remoteFileId
            "baidu_$fsId"
        }
        SourceType.ALIYUN -> "aliyun_$remoteFileId"
    }
}

data class StoryAlbum(
    val name: String,
    val dirPath: String,
    val tracks: List<StoryTrack>,
    @DrawableRes val artResId: Int,
    @ColorRes val cardColorStartRes: Int,
    @ColorRes val cardColorEndRes: Int,
    @ColorRes val accentColorRes: Int,
    val completedCount: Int = 0,
    val sourceType: SourceType = SourceType.LOCAL,
    val sourceId: String = "",
    val remoteFolderId: String = "",
    val subAlbums: List<StoryAlbum> = emptyList(),
    val coverFilePath: String? = null
) {
    val isCollection: Boolean
        get() = subAlbums.isNotEmpty()

    val totalTrackCount: Int
        get() = if (isCollection) subAlbums.sumOf { it.totalTrackCount } else tracks.size

    val totalCompletedCount: Int
        get() = if (isCollection) subAlbums.sumOf { it.totalCompletedCount } else completedCount
}

enum class SleepTimerMode(val label: String, val minutes: Int) {
    OFF("不定时", 0),
    END_OF_TRACK("播完本集", -1),
    MIN_15("15 分钟", 15),
    MIN_30("30 分钟", 30),
    MIN_45("45 分钟", 45),
    MIN_60("60 分钟", 60)
}
