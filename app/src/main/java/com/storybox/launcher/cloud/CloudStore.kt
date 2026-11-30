package com.storybox.launcher.cloud

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class CloudStore(context: Context) {
    private val prefs = context.getSharedPreferences("storybox_cloud", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun getSources(): List<CloudSourceConfig> {
        val json = prefs.getString("sources_json", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<CloudSourceConfig>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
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
        // 同时移除该源下已挂载的故事文件夹
        val albums = getMountedAlbums().filterNot { it.sourceId == sourceId }
        prefs.edit().putString("mounted_albums_json", gson.toJson(albums)).apply()
    }

    fun getSourceById(sourceId: String): CloudSourceConfig? =
        getSources().firstOrNull { it.id == sourceId }

    fun getMountedAlbums(): List<MountedCloudAlbum> {
        val json = prefs.getString("mounted_albums_json", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<MountedCloudAlbum>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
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
