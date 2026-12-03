package com.storybox.launcher

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.storybox.launcher.cloud.CloudStore
import com.storybox.launcher.cloud.OfflineCacheManager
import com.storybox.launcher.data.ListeningStatsStore
import com.storybox.launcher.data.StoryPrefs
import com.storybox.launcher.model.StoryTrack
import java.io.File

class StoryBoxApp : Application() {
    lateinit var prefs: StoryPrefs
        private set
    lateinit var cloudStore: CloudStore
        private set
    lateinit var listeningStats: ListeningStatsStore
        private set
    lateinit var offlineCacheManager: OfflineCacheManager
        private set

    @OptIn(UnstableApi::class)
    val audioCache: SimpleCache by lazy {
        val cacheDir = File(cacheDir, "story_audio_cache")
        val evictor = LeastRecentlyUsedCacheEvictor(CACHE_MAX_BYTES)
        SimpleCache(cacheDir, evictor, StandaloneDatabaseProvider(this))
    }

    @OptIn(UnstableApi::class)
    fun getAudioCacheSizeMb(): Int {
        return try {
            (audioCache.cacheSpace / (1024L * 1024L)).toInt()
        } catch (_: Exception) {
            0
        }
    }

    @OptIn(UnstableApi::class)
    fun clearAudioCache(): Int {
        return try {
            val beforeMb = getAudioCacheSizeMb()
            audioCache.keys.toList().forEach { key ->
                runCatching { audioCache.removeResource(key) }
            }
            beforeMb
        } catch (_: Exception) {
            0
        }
    }

    @OptIn(UnstableApi::class)
    fun isTrackCached(track: StoryTrack): Boolean {
        val key = track.cacheKey() ?: return true
        return try {
            audioCache.getCachedSpans(key).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 判断云端剧集是否已完整离线写入 SimpleCache（区分“仅预加载了前几 MB”与“整集完整可离线”）。
     */
    @OptIn(UnstableApi::class)
    fun isTrackFullyCached(track: StoryTrack): Boolean {
        val key = track.cacheKey() ?: return true
        return try {
            val contentLen = ContentMetadata.getContentLength(audioCache.getContentMetadata(key))
            if (contentLen != C.LENGTH_UNSET.toLong() && contentLen > 0L) {
                audioCache.getCachedBytes(key, 0L, contentLen) >= contentLen
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    @OptIn(UnstableApi::class)
    fun countFullyCachedTracks(tracks: List<StoryTrack>): Int =
        tracks.count { it.cacheKey() != null && isTrackFullyCached(it) }

    @OptIn(UnstableApi::class)
    fun clearAlbumCache(tracks: List<StoryTrack>): Int {
        var cleared = 0
        tracks.forEach { t ->
            val key = t.cacheKey() ?: return@forEach
            val hadCache = runCatching { audioCache.getCachedSpans(key).isNotEmpty() }.getOrDefault(false)
            if (hadCache) {
                runCatching { audioCache.removeResource(key) }
                cleared++
            }
        }
        return cleared
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = StoryPrefs(this)
        cloudStore = CloudStore(this)
        listeningStats = ListeningStatsStore(this)
        offlineCacheManager = OfflineCacheManager(this)
    }

    companion object {
        const val CACHE_MAX_MB = 2048
        const val CACHE_MAX_BYTES = CACHE_MAX_MB * 1024L * 1024L // 2GB 边播边缓存 + 整本离线空间

        lateinit var instance: StoryBoxApp
            private set
    }
}
