package com.storybox.launcher.cloud

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.storybox.launcher.model.SourceType

class CloudStore(context: Context) {
    private val prefs = context.getSharedPreferences("storybox_cloud", Context.MODE_PRIVATE)
    private val gson = Gson()

    private data class RawSourceConfig(
        val id: String? = null,
        val type: SourceType? = null,
        val name: String? = null,
        val cookie: String? = null,
        val baseUrl: String? = null,
        val username: String? = null,
        val password: String? = null,
        val clientId: String? = null,
        val clientSecret: String? = null,
        val accessToken: String? = null,
        val refreshToken: String? = null
    )

    private data class RawCachedBook(
        val remoteFolderId: String? = null,
        val name: String? = null,
        val tracks: List<CachedCloudTrack>? = null
    )

    private data class RawMountedAlbum(
        val id: String? = null,
        val sourceId: String? = null,
        val sourceType: SourceType? = null,
        val name: String? = null,
        val remoteFolderId: String? = null,
        val tracks: List<CachedCloudTrack>? = null,
        val subAlbums: List<RawCachedBook>? = null
    )

    fun getSources(): List<CloudSourceConfig> {
        val json = prefs.getString("sources_json", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<RawSourceConfig>>() {}.type
            val raw: List<RawSourceConfig> = gson.fromJson(json, type) ?: return emptyList()
            raw.mapNotNull { s ->
                val id = s.id ?: return@mapNotNull null
                val srcType = s.type ?: return@mapNotNull null
                CloudSourceConfig(
                    id = id,
                    type = srcType,
                    name = s.name ?: srcType.displayName,
                    cookie = s.cookie.orEmpty(),
                    baseUrl = s.baseUrl.orEmpty(),
                    username = s.username.orEmpty(),
                    password = s.password.orEmpty(),
                    clientId = s.clientId.orEmpty(),
                    clientSecret = s.clientSecret.orEmpty(),
                    accessToken = s.accessToken.orEmpty(),
                    refreshToken = s.refreshToken.orEmpty()
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSource(config: CloudSourceConfig) {
        val list = getSources().toMutableList()
        val idx = list.indexOfFirst { it.id == config.id }
        if (idx >= 0) list[idx] = config else list.add(config)
        prefs.edit().putString("sources_json", gson.toJson(list)).apply()
    }

    fun deleteSource(sourceId: String) {
        val list = getSources().filterNot { it.id == sourceId }
        prefs.edit().putString("sources_json", gson.toJson(list)).apply()
        val albums = getMountedAlbums().filterNot { it.sourceId == sourceId }
        prefs.edit().putString("mounted_albums_json", gson.toJson(albums)).apply()
    }

    fun getSourceById(sourceId: String): CloudSourceConfig? =
        getSources().firstOrNull { it.id == sourceId }

    fun getMountedAlbums(): List<MountedCloudAlbum> {
        val json = prefs.getString("mounted_albums_json", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<RawMountedAlbum>>() {}.type
            val raw: List<RawMountedAlbum> = gson.fromJson(json, type) ?: return emptyList()
            raw.mapNotNull { a ->
                val id = a.id ?: return@mapNotNull null
                val sourceId = a.sourceId ?: return@mapNotNull null
                val srcType = a.sourceType ?: SourceType.QUARK
                val books = a.subAlbums.orEmpty().mapNotNull books@{ b ->
                    val folderId = b.remoteFolderId ?: return@books null
                    CachedCloudBook(
                        remoteFolderId = folderId,
                        name = b.name.orEmpty(),
                        tracks = b.tracks.orEmpty()
                    )
                }
                MountedCloudAlbum(
                    id = id,
                    sourceId = sourceId,
                    sourceType = srcType,
                    name = a.name.orEmpty(),
                    remoteFolderId = a.remoteFolderId.orEmpty(),
                    tracks = a.tracks.orEmpty(),
                    subAlbums = books
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveMountedAlbum(album: MountedCloudAlbum) {
        val list = getMountedAlbums().toMutableList()
        val idx = list.indexOfFirst {
            it.sourceId == album.sourceId && it.remoteFolderId == album.remoteFolderId
        }
        if (idx >= 0) list[idx] = album else list.add(album)
        prefs.edit().putString("mounted_albums_json", gson.toJson(list)).apply()
    }

    fun removeMountedAlbum(albumId: String) {
        val list = getMountedAlbums().filterNot { it.id == albumId }
        prefs.edit().putString("mounted_albums_json", gson.toJson(list)).apply()
    }
}
