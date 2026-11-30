package com.storybox.launcher.model

enum class SourceType(val displayName: String, val badge: String) {
    LOCAL("本地存储", "📱"),
    QUARK("夸克网盘", "☁️"),
    WEBDAV("WebDAV", "🌐"),
    BAIDU("百度网盘", "☁️"),
    ALIYUN("阿里云盘", "☁️")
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
)

data class StoryAlbum(
    val name: String,
    val dirPath: String,
    val tracks: List<StoryTrack>,
    val emoji: String,
    val cardColorStart: Int,
    val cardColorEnd: Int,
    val accentColor: Int,
    val completedCount: Int = 0,
    val sourceType: SourceType = SourceType.LOCAL,
    val sourceId: String = "",
    val remoteFolderId: String = ""
)

enum class SleepTimerMode(val label: String, val minutes: Int) {
    OFF("不定时", 0),
    END_OF_TRACK("播完本集", -1),
    MIN_15("15 分钟", 15),
    MIN_30("30 分钟", 30),
    MIN_45("45 分钟", 45),
    MIN_60("60 分钟", 60)
}
