package com.storybox.launcher.cloud

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.storybox.launcher.StoryBoxApp
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.model.StoryTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.TimeUnit

data class BatchCacheProgress(
    val albumPath: String,
    val albumName: String,
    val totalCount: Int,
    val completedCount: Int,
    val failedCount: Int,
    val currentTrackTitle: String,
    val currentTrackPercent: Int,
    val isRunning: Boolean
)

/**
 * 全局后台批量离线预缓存管理器（直接复用 Media3 2GB SimpleCache）：
 * - 独立于 Activity 生命周期，退出专辑页继续后台缓存；
 * - 单线程顺序拉取 + 250ms 温柔间隔，避免触发夸克等网盘并发限流；
 * - 遇到 401/403/412 自动刷新 Cookie 重试一次，支持随时取消。
 */
@OptIn(UnstableApi::class)
class OfflineCacheManager(@Suppress("UNUSED_PARAMETER") context: Context) {

    interface Listener {
        fun onBatchProgress(state: BatchCacheProgress?)
        fun onTrackCached(albumPath: String, trackFilePath: String)
        fun onBatchFinished(albumPath: String, albumName: String, succeeded: Int, failed: Int, cancelled: Boolean)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val listeners = CopyOnWriteArraySet<Listener>()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile
    var currentState: BatchCacheProgress? = null
        private set

    private var activeJob: Job? = null

    @Volatile
    private var activeWriter: CacheWriter? = null

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun isAlbumDownloading(albumPath: String): Boolean =
        currentState?.let { it.isRunning && it.albumPath == albumPath } == true

    /**
     * 启动一批云端剧集的顺序离线预缓存。
     * @return 实际待下载集数（0 表示所选剧集已全部离线）。
     */
    fun startBatch(albumPath: String, albumName: String, candidateTracks: List<StoryTrack>): Int {
        val app = StoryBoxApp.instance
        val pending = candidateTracks.filter {
            it.sourceType != SourceType.LOCAL && !app.isTrackFullyCached(it)
        }
        if (pending.isEmpty()) return 0

        cancelInternal(silent = true)

        val total = pending.size
        val initial = BatchCacheProgress(
            albumPath = albumPath,
            albumName = albumName,
            totalCount = total,
            completedCount = 0,
            failedCount = 0,
            currentTrackTitle = pending.first().title,
            currentTrackPercent = 0,
            isRunning = true
        )
        publishState(initial)

        activeJob = scope.launch {
            var completed = 0
            var failed = 0
            var wasCancelled = false

            try {
                for ((idx, track) in pending.withIndex()) {
                    if (!isActive) {
                        wasCancelled = true
                        break
                    }

                    publishState(
                        BatchCacheProgress(
                            albumPath = albumPath,
                            albumName = albumName,
                            totalCount = total,
                            completedCount = completed,
                            failedCount = failed,
                            currentTrackTitle = track.title,
                            currentTrackPercent = 0,
                            isRunning = true
                        )
                    )

                    val ok = cacheSingleTrack(track) { pct ->
                        publishState(
                            BatchCacheProgress(
                                albumPath = albumPath,
                                albumName = albumName,
                                totalCount = total,
                                completedCount = completed,
                                failedCount = failed,
                                currentTrackTitle = track.title,
                                currentTrackPercent = pct,
                                isRunning = true
                            )
                        )
                    }

                    if (!isActive) {
                        wasCancelled = true
                        break
                    }

                    if (ok) {
                        completed++
                        notifyTrackCached(albumPath, track.filePath)
                    } else {
                        failed++
                    }

                    // 温柔间隔，避免触发夸克等网盘高频请求风控
                    if (idx < pending.lastIndex) {
                        delay(250L)
                    }
                }
            } catch (_: CancellationException) {
                wasCancelled = true
            } finally {
                activeWriter = null
                publishState(null)
                notifyFinished(albumPath, albumName, completed, failed, wasCancelled)
            }
        }
        return total
    }

    fun cancel() {
        cancelInternal(silent = false)
    }

    private fun cancelInternal(silent: Boolean) {
        activeWriter?.cancel()
        activeWriter = null
        val prev = activeJob
        activeJob = null
        if (prev != null && prev.isActive) {
            prev.cancel()
        } else if (!silent && currentState != null) {
            publishState(null)
        }
    }

    private fun cacheSingleTrack(track: StoryTrack, onPercent: (Int) -> Unit): Boolean {
        val app = StoryBoxApp.instance
        if (app.isTrackFullyCached(track)) return true

        val firstAttempt = tryCacheOnce(track, forceRefreshAuth = false, onPercent = onPercent)
        if (firstAttempt == CacheResult.OK) return true
        if (firstAttempt == CacheResult.CANCELLED) return false

        // 鉴权/直链异常或瞬时抖动时自动刷新 Cookie 重试一次
        val retryAttempt = tryCacheOnce(track, forceRefreshAuth = true, onPercent = onPercent)
        return retryAttempt == CacheResult.OK
    }

    private enum class CacheResult { OK, RETRYABLE_ERROR, CANCELLED }

    private fun tryCacheOnce(
        track: StoryTrack,
        forceRefreshAuth: Boolean,
        onPercent: (Int) -> Unit
    ): CacheResult {
        return try {
            val app = StoryBoxApp.instance
            val source = app.cloudStore.getSourceById(track.sourceId) ?: return CacheResult.RETRYABLE_ERROR
            val stream = CloudManager.resolveStream(
                config = source,
                remoteFileId = track.remoteFileId,
                forceRefreshAuth = forceRefreshAuth
            )

            val userAgent = stream.headers.entries
                .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
                ?.value
            val extraHeaders = stream.headers
                .filterKeys { !it.equals("User-Agent", ignoreCase = true) }

            val httpFactory = OkHttpDataSource.Factory(okHttpClient)
                .apply {
                    if (!userAgent.isNullOrBlank()) setUserAgent(userAgent)
                }
                .setDefaultRequestProperties(extraHeaders)

            val cacheDs = CacheDataSource.Factory()
                .setCache(app.audioCache)
                .setUpstreamDataSourceFactory(httpFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .createDataSource()

            val dataSpec = DataSpec.Builder()
                .setUri(Uri.parse(stream.url))
                .setKey(stream.cacheKey)
                .setPosition(0L)
                .setLength(C.LENGTH_UNSET.toLong())
                .build()

            var lastReportedPct = -1
            val writer = CacheWriter(cacheDs, dataSpec, null) { reqLen, bytesCached, _ ->
                if (reqLen > 0L) {
                    val pct = ((bytesCached * 100L) / reqLen).toInt().coerceIn(0, 100)
                    if (pct >= lastReportedPct + 5 || pct == 100) {
                        lastReportedPct = pct
                        onPercent(pct)
                    }
                }
            }
            activeWriter = writer
            try {
                writer.cache()
            } finally {
                if (activeWriter === writer) {
                    activeWriter = null
                }
            }
            CacheResult.OK
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is java.io.InterruptedIOException) return CacheResult.CANCELLED
            val httpCode = findHttpCode(e)
            if (httpCode != null || e is java.io.IOException) {
                CacheResult.RETRYABLE_ERROR
            } else {
                CacheResult.RETRYABLE_ERROR
            }
        }
    }

    private fun findHttpCode(t: Throwable?): Int? {
        var cur = t
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is HttpDataSource.InvalidResponseCodeException) return cur.responseCode
            cur = cur.cause
            depth++
        }
        return null
    }

    private fun publishState(state: BatchCacheProgress?) {
        currentState = state
        mainHandler.post {
            listeners.forEach { it.onBatchProgress(state) }
        }
    }

    private fun notifyTrackCached(albumPath: String, trackFilePath: String) {
        mainHandler.post {
            listeners.forEach { it.onTrackCached(albumPath, trackFilePath) }
        }
    }

    private fun notifyFinished(
        albumPath: String,
        albumName: String,
        succeeded: Int,
        failed: Int,
        cancelled: Boolean
    ) {
        mainHandler.post {
            listeners.forEach { it.onBatchFinished(albumPath, albumName, succeeded, failed, cancelled) }
        }
    }
}
