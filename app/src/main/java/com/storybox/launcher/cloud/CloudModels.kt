package com.storybox.launcher.cloud

import com.storybox.launcher.model.SourceType

data class CloudSourceConfig(
    val id: String,
    val type: SourceType,
    val name: String,
    // Quark: cookie
    val cookie: String = "",
    // WebDAV: baseUrl, username, password
    val baseUrl: String = "",
    val username: String = "",
    val password: String = "",
    // Baidu / Aliyun reserved OAuth fields
    val clientId: String = "",
    val clientSecret: String = "",
    val accessToken: String = "",
    val refreshToken: String = ""
)

data class CloudFileItem(
    val id: String,       // Quark: fid; WebDAV: full/relative URL path
    val name: String,
    val isFolder: Boolean,
    val sizeBytes: Long = 0L
)

data class CachedCloudTrack(
    val remoteFileId: String,
    val title: String,
    val sizeBytes: Long = 0L
)

data class CachedCloudBook(
    val remoteFolderId: String,
    val name: String,
    val tracks: List<CachedCloudTrack> = emptyList()
)

data class MountedCloudAlbum(
    val id: String,
    val sourceId: String,
    val sourceType: SourceType,
    val name: String,
    val remoteFolderId: String,
    val tracks: List<CachedCloudTrack> = emptyList(),
    val subAlbums: List<CachedCloudBook> = emptyList()
) {
    fun totalTrackCount(): Int =
        if (subAlbums.isNotEmpty()) subAlbums.sumOf { it.tracks.size } else tracks.size
}

data class PlayableStream(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val cacheKey: String
)
