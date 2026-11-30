package com.storybox.launcher

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.storybox.launcher.cloud.CloudStore
import com.storybox.launcher.data.StoryPrefs
import java.io.File

class StoryBoxApp : Application() {
    lateinit var prefs: StoryPrefs
        private set
    lateinit var cloudStore: CloudStore
        private set

    @OptIn(UnstableApi::class)
    val audioCache: SimpleCache by lazy {
        val cacheDir = File(cacheDir, "story_audio_cache")
        val evictor = LeastRecentlyUsedCacheEvictor(512L * 1024L * 1024L) // 512MB 边播边缓存
        SimpleCache(cacheDir, evictor, StandaloneDatabaseProvider(this))
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = StoryPrefs(this)
        cloudStore = CloudStore(this)
    }

    companion object {
        lateinit var instance: StoryBoxApp
            private set
    }
}
