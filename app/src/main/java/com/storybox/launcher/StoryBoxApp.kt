package com.storybox.launcher

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.storybox.launcher.cloud.CloudStore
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

    @OptIn(UnstableApi::class)
    val audioCache: SimpleCache by lazy {
        val cacheDir = File(cacheDir, "story_audio_cache")
        val evictor = LeastRecentlyUsedCacheEvictor(512L * 1024L * 1024L) // 512MB 边播边缓存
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

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = StoryPrefs(this)
        cloudStore = CloudStore(this)
        listeningStats = ListeningStatsStore(this)
    }

    companion object {
        lateinit var instance: StoryBoxApp
            private set
    }
}
