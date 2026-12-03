package com.storybox.launcher.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.storybox.launcher.PlayerActivity
import com.storybox.launcher.R
import com.storybox.launcher.StoryBoxApp
import com.storybox.launcher.cloud.CloudManager
import com.storybox.launcher.cloud.PlayableStream
import com.storybox.launcher.data.StoryPrefs
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.model.SleepTimerMode
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.model.StoryTrack
import com.storybox.launcher.ui.ClothBookStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
class StoryPlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "storybox_playback"
        const val NOTIFICATION_ID = 1001
        const val ACTION_PLAY_PAUSE = "com.storybox.launcher.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.storybox.launcher.ACTION_NEXT"
        const val ACTION_PREV = "com.storybox.launcher.ACTION_PREV"
        const val ACTION_STOP = "com.storybox.launcher.ACTION_STOP"

        @Volatile
        private var activeInstance: StoryPlaybackService? = null

        fun notifyCoverUpdated() {
            activeInstance?.let { svc ->
                svc.handler.post { svc.refreshMediaCover(forceReload = true) }
            }
        }
    }

    interface Listener {
        fun onStateChanged()
        fun onRestRequired(reason: String)
    }

    inner class LocalBinder : Binder() {
        fun getService(): StoryPlaybackService = this@StoryPlaybackService
    }

    private val binder = LocalBinder()
    private val listeners = mutableSetOf<Listener>()
    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var prefs: StoryPrefs
    private lateinit var audioManager: AudioManager
    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var exoPlayer: ExoPlayer

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    var playlist: List<StoryTrack> = emptyList()
        private set
    var currentIndex: Int = -1
        private set
    val currentTrack: StoryTrack?
        get() = playlist.getOrNull(currentIndex)

    var isPlaying: Boolean = false
        private set
    var isBuffering: Boolean = false
        private set
    var durationMs: Long = 0L
        private set
    var positionMs: Long = 0L
        private set

    var sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF
        private set
    var sleepTimerRemainingSec: Long = 0L
        private set

    private var tickCounter = 0
    private var pendingResumePosMs: Long = 0L
    private var resolveJob: Job? = null
    private var retriedAuthTrackId: String? = null
    private var preloadJob: Job? = null
    @Volatile
    private var activeCacheWriter: CacheWriter? = null
    private var preloadedTrackId: String? = null
    private val resolvedStreamCache = ConcurrentHashMap<String, Pair<Long, PlayableStream>>()

    private var coverLoadJob: Job? = null
    private var currentCoverKey: String? = null
    private var currentCoverBitmap: Bitmap? = null

    private val STREAM_CACHE_TTL_MS = 5 * 60 * 1000L
    private val PRELOAD_BYTES = 4L * 1024L * 1024L // 预缓存下一集前 4MB（多数儿童故事可直接整集秒开）

    private val tickRunnable = object : Runnable {
        override fun run() {
            enforceMaxVolume()

            if (isPlaying) {
                val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                positionMs = cur
                if (dur > 0L) durationMs = dur

                tickCounter++
                prefs.addUsedSeconds(1L)
                currentTrack?.let {
                    StoryBoxApp.instance.listeningStats.recordListeningTick(
                        albumPath = it.albumPath,
                        albumName = it.albumName,
                        seconds = 1L
                    )
                }

                if (tickCounter % 3 == 0) {
                    currentTrack?.let { prefs.saveTrackPosition(it.filePath, positionMs, durationMs) }
                }

                maybePreloadNextTrack()

                if (sleepTimerMode.minutes > 0 && sleepTimerRemainingSec > 0) {
                    sleepTimerRemainingSec--
                    if (sleepTimerRemainingSec <= 0L) {
                        sleepTimerMode = SleepTimerMode.OFF
                        pausePlayback()
                    }
                }

                if (prefs.isInBedtimeNow()) {
                    pausePlayback()
                    notifyRestRequired("现在是晚安休息时间啦 🌙")
                } else if (prefs.isDailyLimitReached()) {
                    pausePlayback()
                    notifyRestRequired("今天听故事的时间到啦，小耳朵休息一下吧 ☁️")
                }

                notifyListeners()
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        prefs = StoryBoxApp.instance.prefs
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        initMediaSession()
        initExoPlayer()
        handler.postDelayed(tickRunnable, 1000L)
    }

    private fun initExoPlayer() {
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

        exoPlayer = ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, true) // 自动管理音频焦点
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK) // 熄屏 + Wi-Fi 不断连
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    retriedAuthTrackId = null
                    val dur = exoPlayer.duration
                    if (dur > 0) durationMs = dur
                    if (pendingResumePosMs > 0 && pendingResumePosMs < dur - 3000) {
                        exoPlayer.seekTo(pendingResumePosMs)
                        positionMs = pendingResumePosMs
                        pendingResumePosMs = 0L
                    }
                    currentTrack?.let { prefs.saveTrackPosition(it.filePath, positionMs, durationMs) }
                    updateMediaSession()
                    updateNotification()
                } else if (playbackState == Player.STATE_ENDED) {
                    handleTrackCompleted()
                }
                notifyListeners()
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                this@StoryPlaybackService.isPlaying = playing
                updateMediaSession()
                if (playing) {
                    startForeground(NOTIFICATION_ID, buildNotification())
                } else {
                    updateNotification()
                }
                notifyListeners()
            }

            override fun onPlayerError(error: PlaybackException) {
                val track = currentTrack
                val httpCode = findHttpResponseCode(error)
                if (track != null &&
                    track.sourceType != SourceType.LOCAL &&
                    httpCode in setOf(401, 403, 412) &&
                    retriedAuthTrackId != track.id
                ) {
                    // 直链过期或夸克 __puus 轮换触发 412/403/401：静默刷新 Cookie 并重新解析直链自愈一次
                    retriedAuthTrackId = track.id
                    prefs.saveTrackPosition(track.filePath, positionMs, durationMs)
                    startTrack(track, resumeSavedPos = true, forceRefreshAuth = true)
                    return
                }

                this@StoryPlaybackService.isPlaying = false
                isBuffering = false
                val friendlyMsg = when (httpCode) {
                    401, 403, 412 -> "网盘登录状态已过期 ($httpCode)，请在家长中心 → 网盘管理中重新登录"
                    404 -> "云端音频文件不存在 (404)，请刷新网盘目录"
                    else -> "播放出错：${error.message ?: "请检查网络或网盘登录状态"}"
                }
                Toast.makeText(
                    applicationContext,
                    friendlyMsg,
                    Toast.LENGTH_LONG
                ).show()
                updateMediaSession()
                notifyListeners()
            }
        })
    }

    private fun handleTrackCompleted() {
        val track = currentTrack ?: return
        prefs.markTrackCompleted(track.filePath)
        StoryBoxApp.instance.listeningStats.recordTrackCompleted(track.albumPath, track.albumName)
        if (sleepTimerMode == SleepTimerMode.END_OF_TRACK) {
            sleepTimerMode = SleepTimerMode.OFF
            sleepTimerRemainingSec = 0L
            isPlaying = false
            positionMs = 0L
            updateMediaSession()
            updateNotification()
            notifyListeners()
        } else if (prefs.repeatOne) {
            startTrack(track, resumeSavedPos = false)
        } else if (currentIndex + 1 < playlist.size) {
            if (prefs.isInBedtimeNow() || prefs.isDailyLimitReached()) {
                isPlaying = false
                updateMediaSession()
                updateNotification()
                notifyRestRequired("休息时间到啦 🌙")
            } else {
                currentIndex++
                startTrack(playlist[currentIndex], resumeSavedPos = false)
            }
        } else {
            isPlaying = false
            positionMs = 0L
            updateMediaSession()
            updateNotification()
            notifyListeners()
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> togglePlayPause()
            ACTION_NEXT -> playNext()
            ACTION_PREV -> playPrevious()
            ACTION_STOP -> pausePlayback()
        }
        return START_STICKY
    }

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        listeners.forEach { it.onStateChanged() }
    }

    private fun notifyRestRequired(reason: String) {
        listeners.forEach { it.onRestRequired(reason) }
    }

    fun playPlaylist(tracks: List<StoryTrack>, startIndex: Int, resumeSavedPos: Boolean = true) {
        if (tracks.isEmpty() || startIndex !in tracks.indices) return
        if (prefs.isInBedtimeNow()) {
            notifyRestRequired("现在是晚安休息时间啦 🌙")
            return
        }
        if (prefs.isDailyLimitReached()) {
            notifyRestRequired("今天听故事的时间到啦，小耳朵休息一下吧 ☁️")
            return
        }

        currentTrack?.let { prefs.saveTrackPosition(it.filePath, positionMs, durationMs) }

        playlist = tracks
        currentIndex = startIndex
        startTrack(tracks[startIndex], resumeSavedPos)
    }

    private fun findHttpResponseCode(error: Throwable?): Int? {
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 8) {
            if (cur is HttpDataSource.InvalidResponseCodeException) {
                return cur.responseCode
            }
            cur = cur.cause
            depth++
        }
        return null
    }

    private fun startTrack(
        track: StoryTrack,
        resumeSavedPos: Boolean,
        forceRefreshAuth: Boolean = false
    ) {
        enforceMaxVolume()
        if (!forceRefreshAuth) {
            retriedAuthTrackId = null
        }
        val savedPos = if (resumeSavedPos) prefs.getTrackPosition(track.filePath) else 0L
        pendingResumePosMs = if (savedPos > 1000L) savedPos else 0L
        positionMs = pendingResumePosMs

        prefs.lastPlayedTrackPath = track.filePath
        prefs.lastPlayedAlbumPath = track.albumPath
        prefs.lastPlayedAlbumName = track.albumName
        prefs.lastPlayedTrackTitle = track.title
        prefs.saveAlbumLastTrack(track.albumPath, track.filePath)
        refreshMediaCover(forceReload = false)

        resolveJob?.cancel()
        cancelPreload()
        if (track.sourceType == SourceType.LOCAL) {
            val uri = Uri.fromFile(File(track.filePath))
            val mediaSource = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(this))
                .createMediaSource(MediaItem.fromUri(uri))
            prepareAndPlay(mediaSource)
        } else {
            // 若该集已完整离线写入 SimpleCache，直接走纯本地缓存零网络秒播（高铁/飞机飞行模式零等待）
            val fullCacheKey = track.cacheKey()
            if (!forceRefreshAuth && fullCacheKey != null && StoryBoxApp.instance.isTrackFullyCached(track)) {
                val cacheOnlyFactory = CacheDataSource.Factory()
                    .setCache(StoryBoxApp.instance.audioCache)
                    .setUpstreamDataSourceFactory(null)
                    .setCacheWriteDataSinkFactory(null)
                val mediaItem = MediaItem.Builder()
                    .setUri(Uri.parse("https://offline.cloudear.local/$fullCacheKey"))
                    .setCustomCacheKey(fullCacheKey)
                    .build()
                val mediaSource = ProgressiveMediaSource.Factory(cacheOnlyFactory)
                    .createMediaSource(mediaItem)
                prepareAndPlay(mediaSource)
                return
            }

            // 云端故事：优先复用刚预解析的 5 分钟内直链 + Media3 SimpleCache，实现连播秒开
            if (forceRefreshAuth) {
                resolvedStreamCache.remove(track.id)
            }
            isBuffering = true
            notifyListeners()
            val expectedTrackId = track.id
            resolveJob = serviceScope.launch {
                try {
                    val cachedEntry = if (!forceRefreshAuth) resolvedStreamCache[track.id] else null
                    val stream = if (cachedEntry != null &&
                        System.currentTimeMillis() - cachedEntry.first < STREAM_CACHE_TTL_MS
                    ) {
                        cachedEntry.second
                    } else {
                        withContext(Dispatchers.IO) {
                            val source = StoryBoxApp.instance.cloudStore.getSourceById(track.sourceId)
                                ?: throw Exception("未找到对应网盘配置")
                            CloudManager.resolveStream(
                                config = source,
                                remoteFileId = track.remoteFileId,
                                forceRefreshAuth = forceRefreshAuth
                            )
                        }.also { fresh ->
                            resolvedStreamCache[track.id] = System.currentTimeMillis() to fresh
                        }
                    }
                    if (currentTrack?.id != expectedTrackId) return@launch

                    val cacheFactory = buildCacheDataSourceFactory(stream)

                    val mediaItem = MediaItem.Builder()
                        .setUri(Uri.parse(stream.url))
                        .setCustomCacheKey(stream.cacheKey)
                        .build()

                    val mediaSource = ProgressiveMediaSource.Factory(cacheFactory)
                        .createMediaSource(mediaItem)

                    prepareAndPlay(mediaSource)
                } catch (e: Exception) {
                    if (currentTrack?.id != expectedTrackId) return@launch
                    val fallbackKey = track.cacheKey()
                    val hasLocalCache = fallbackKey != null && StoryBoxApp.instance.isTrackCached(track)
                    if (hasLocalCache && fallbackKey != null) {
                        val cacheOnlyFactory = CacheDataSource.Factory()
                            .setCache(StoryBoxApp.instance.audioCache)
                            .setUpstreamDataSourceFactory(null)
                            .setCacheWriteDataSinkFactory(null)
                        val mediaItem = MediaItem.Builder()
                            .setUri(Uri.parse("https://offline.cloudear.local/$fallbackKey"))
                            .setCustomCacheKey(fallbackKey)
                            .build()
                        val mediaSource = ProgressiveMediaSource.Factory(cacheOnlyFactory)
                            .createMediaSource(mediaItem)
                        prepareAndPlay(mediaSource)
                    } else {
                        isBuffering = false
                        isPlaying = false
                        Toast.makeText(
                            applicationContext,
                            e.message ?: "无法加载云端音频",
                            Toast.LENGTH_LONG
                        ).show()
                        notifyListeners()
                    }
                }
            }
        }
    }

    private fun buildCacheDataSourceFactory(stream: PlayableStream): CacheDataSource.Factory {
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

        return CacheDataSource.Factory()
            .setCache(StoryBoxApp.instance.audioCache)
            .setUpstreamDataSourceFactory(httpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private fun cancelPreload() {
        activeCacheWriter?.cancel()
        activeCacheWriter = null
        preloadJob?.cancel()
        preloadJob = null
        preloadedTrackId = null
    }

    /**
     * 当前集稳定播放 12 秒（或超过 35% 进度）后，在后台静默预解析并预缓存下一集前 4MB，实现连播零缓冲。
     */
    private fun maybePreloadNextTrack() {
        if (prefs.repeatOne || sleepTimerMode == SleepTimerMode.END_OF_TRACK) return
        val nextTrack = playlist.getOrNull(currentIndex + 1) ?: return
        if (nextTrack.sourceType == SourceType.LOCAL) return
        if (preloadedTrackId == nextTrack.id) return

        val reachedThreshold = positionMs >= 12_000L ||
            (durationMs > 0L && positionMs * 100L / durationMs >= 35L)
        if (!reachedThreshold) return

        preloadedTrackId = nextTrack.id
        preloadJob?.cancel()
        preloadJob = serviceScope.launch(Dispatchers.IO) {
            try {
                val source = StoryBoxApp.instance.cloudStore.getSourceById(nextTrack.sourceId) ?: return@launch
                val stream = CloudManager.resolveStream(source, nextTrack.remoteFileId)
                resolvedStreamCache[nextTrack.id] = System.currentTimeMillis() to stream

                if (StoryBoxApp.instance.isTrackCached(nextTrack)) return@launch

                val cacheDs = buildCacheDataSourceFactory(stream).createDataSource()
                val dataSpec = DataSpec.Builder()
                    .setUri(Uri.parse(stream.url))
                    .setKey(stream.cacheKey)
                    .setPosition(0L)
                    .setLength(PRELOAD_BYTES)
                    .build()
                val writer = CacheWriter(cacheDs, dataSpec, null, null)
                activeCacheWriter = writer
                try {
                    writer.cache()
                } finally {
                    if (activeCacheWriter === writer) {
                        activeCacheWriter = null
                    }
                }
            } catch (_: Exception) {
                // 后台静默预加载失败绝不干扰当前播放
            }
        }
    }

    private fun prepareAndPlay(mediaSource: ProgressiveMediaSource) {
        exoPlayer.stop()
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.playbackParameters = PlaybackParameters(prefs.playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        startForeground(NOTIFICATION_ID, buildNotification())
        updateMediaSession()
        notifyListeners()
    }

    fun togglePlayPause() {
        if (exoPlayer.playbackState == Player.STATE_IDLE) {
            currentTrack?.let { startTrack(it, resumeSavedPos = true) }
            return
        }
        if (isPlaying) {
            pausePlayback()
        } else {
            if (prefs.isInBedtimeNow()) {
                notifyRestRequired("现在是晚安休息时间啦 🌙")
                return
            }
            if (prefs.isDailyLimitReached()) {
                notifyRestRequired("今天听故事的时间到啦，小耳朵休息一下吧 ☁️")
                return
            }
            enforceMaxVolume()
            exoPlayer.playbackParameters = PlaybackParameters(prefs.playbackSpeed)
            exoPlayer.playWhenReady = true
            startForeground(NOTIFICATION_ID, buildNotification())
        }
    }

    fun pausePlayback() {
        positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        exoPlayer.playWhenReady = false
        isPlaying = false
        currentTrack?.let { prefs.saveTrackPosition(it.filePath, positionMs, durationMs) }
        StoryBoxApp.instance.listeningStats.flush()
        updateMediaSession()
        updateNotification()
        notifyListeners()
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))
        exoPlayer.seekTo(target)
        positionMs = target
        currentTrack?.let { prefs.saveTrackPosition(it.filePath, positionMs, durationMs) }
        updateMediaSession()
        notifyListeners()
    }

    fun seekBy(deltaMs: Long) {
        seekTo(positionMs + deltaMs)
    }

    fun playNext() {
        if (playlist.isEmpty()) return
        if (currentIndex + 1 < playlist.size) {
            currentTrack?.let { prefs.saveTrackPosition(it.filePath, positionMs, durationMs) }
            currentIndex++
            startTrack(playlist[currentIndex], resumeSavedPos = false)
        }
    }

    fun playPrevious() {
        if (playlist.isEmpty()) return
        if (currentIndex > 0) {
            currentTrack?.let { prefs.saveTrackPosition(it.filePath, positionMs, durationMs) }
            currentIndex--
            startTrack(playlist[currentIndex], resumeSavedPos = false)
        }
    }

    fun setSleepTimer(mode: SleepTimerMode) {
        sleepTimerMode = mode
        sleepTimerRemainingSec = if (mode.minutes > 0) mode.minutes * 60L else 0L
        notifyListeners()
    }

    fun setSpeed(speed: Float) {
        prefs.playbackSpeed = speed
        exoPlayer.playbackParameters = PlaybackParameters(speed)
        notifyListeners()
    }

    fun toggleRepeatOne() {
        prefs.repeatOne = !prefs.repeatOne
        notifyListeners()
    }

    private fun enforceMaxVolume() {
        if (!prefs.maxVolumeEnabled) return
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val allowedVol = ((maxVol * prefs.maxVolumePercent) / 100.0).toInt().coerceAtLeast(1)
        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (currentVol > allowedVol) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, allowedVol, 0)
        }
    }

    private fun initMediaSession() {
        mediaSession = MediaSessionCompat(this, "StoryBoxMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = togglePlayPause()
                override fun onPause() = pausePlayback()
                override fun onSkipToNext() = playNext()
                override fun onSkipToPrevious() = playPrevious()
                override fun onSeekTo(pos: Long) = seekTo(pos)
            })
            isActive = true
        }
    }

    fun refreshMediaCover(forceReload: Boolean = false) {
        val track = currentTrack ?: return
        val cachedAlbum = StoryRepository.findCachedAlbum(track.albumPath)
        val isFavorites = track.albumPath == StoryRepository.FAVORITES_ALBUM_PATH
        val effectiveFile = ClothBookStyle.resolveEffectiveCoverFile(track.albumPath, cachedAlbum?.coverFilePath)
        val presetIdx = ClothBookStyle.resolveCurrentPresetIndex(track.albumPath, cachedAlbum?.name ?: track.albumName)
        val coverKey = "${track.albumPath}|$effectiveFile|$presetIdx"

        if (!forceReload && coverKey == currentCoverKey && currentCoverBitmap?.isRecycled == false) {
            return
        }

        coverLoadJob?.cancel()
        val targetAlbumPath = track.albumPath
        val rawName = cachedAlbum?.name ?: track.albumName
        val localCoverPath = cachedAlbum?.coverFilePath
        val isCollection = cachedAlbum?.isCollection == true

        coverLoadJob = serviceScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ClothBookStyle.loadCoverBitmap(
                    context = applicationContext,
                    albumPath = targetAlbumPath,
                    rawAlbumName = rawName,
                    coverFilePath = localCoverPath,
                    isFavorites = isFavorites,
                    isCollection = isCollection,
                    maxDimPx = 512
                )
            }
            if (currentTrack?.albumPath != targetAlbumPath) return@launch
            currentCoverKey = coverKey
            currentCoverBitmap = bmp
            updateMediaSession()
            updateNotification()
        }
    }

    private fun updateMediaSession() {
        val state = when {
            isBuffering -> PlaybackStateCompat.STATE_BUFFERING
            isPlaying -> PlaybackStateCompat.STATE_PLAYING
            else -> PlaybackStateCompat.STATE_PAUSED
        }
        val pbState = PlaybackStateCompat.Builder()
            .setActions(
                PlaybackStateCompat.ACTION_PLAY or
                    PlaybackStateCompat.ACTION_PAUSE or
                    PlaybackStateCompat.ACTION_PLAY_PAUSE or
                    PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                    PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackStateCompat.ACTION_SEEK_TO
            )
            .setState(state, positionMs, if (isPlaying) prefs.playbackSpeed else 0f)
            .build()
        mediaSession.setPlaybackState(pbState)

        currentTrack?.let { t ->
            val cleanAlbum = StoryRepository.cleanAlbumDisplayName(t.albumName)
            val metaBuilder = MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, t.title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, cleanAlbum)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, cleanAlbum)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationMs)
            currentCoverBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bmp)
                metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, bmp)
            }
            mediaSession.setMetadata(metaBuilder.build())
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "听听故事播放",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "儿童离线与网盘故事后台播放通知"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, PlayerActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val prevIntent = PendingIntent.getService(
            this, 1,
            Intent(this, StoryPlaybackService::class.java).setAction(ACTION_PREV),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val playPauseIntent = PendingIntent.getService(
            this, 2,
            Intent(this, StoryPlaybackService::class.java).setAction(ACTION_PLAY_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val nextIntent = PendingIntent.getService(
            this, 3,
            Intent(this, StoryPlaybackService::class.java).setAction(ACTION_NEXT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val track = currentTrack
        val cleanAlbum = track?.albumName?.let { StoryRepository.cleanAlbumDisplayName(it) } ?: "准备播放"
        val playIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playLabel = if (isPlaying) "暂停" else "播放"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_story_notif)
            .setContentTitle(track?.title ?: "听听故事")
            .setContentText(cleanAlbum)
            .setContentIntent(openIntent)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "上一集", prevIntent)
            .addAction(playIcon, playLabel, playPauseIntent)
            .addAction(android.R.drawable.ic_media_next, "下一集", nextIntent)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        currentCoverBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
            builder.setLargeIcon(bmp)
        }
        return builder.build()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        handler.removeCallbacks(tickRunnable)
        coverLoadJob?.cancel()
        cancelPreload()
        serviceScope.cancel()
        currentTrack?.let { prefs.saveTrackPosition(it.filePath, positionMs, durationMs) }
        StoryBoxApp.instance.listeningStats.flush()
        exoPlayer.release()
        mediaSession.release()
        super.onDestroy()
    }
}
