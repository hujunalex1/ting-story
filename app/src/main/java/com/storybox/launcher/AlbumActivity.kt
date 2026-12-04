package com.storybox.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.IBinder
import android.os.StatFs
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.cloud.BatchCacheProgress
import com.storybox.launcher.cloud.OfflineCacheManager
import com.storybox.launcher.data.CustomCoverStore
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.databinding.ActivityAlbumBinding
import com.storybox.launcher.databinding.ItemTrackRowBinding
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.model.StoryAlbum
import com.storybox.launcher.model.StoryTrack
import com.storybox.launcher.service.StoryPlaybackService
import com.storybox.launcher.ui.ClothBookBinder
import com.storybox.launcher.ui.ClothBookStyle
import com.storybox.launcher.ui.MotionKit
import com.storybox.launcher.ui.StoryDialogs
import com.storybox.launcher.ui.StoryNotice
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.formatDurationMs
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AlbumActivity : AppCompatActivity(), StoryPlaybackService.Listener, OfflineCacheManager.Listener {

    private lateinit var binding: ActivityAlbumBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private val offlineCacheManager by lazy { StoryBoxApp.instance.offlineCacheManager }
    private var album: StoryAlbum? = null
    private lateinit var trackAdapter: TrackAdapter
    private var playbackService: StoryPlaybackService? = null
    private var bound = false
    private var hasPlayedEntrance = false
    private var pendingCoverAlbumPath: String? = null
    private var isDescendingOrder = false
    private var isSearchExpanded = false
    private var searchQuery = ""
    private var allTracks: List<StoryTrack> = emptyList()
    private var isFavoritesAlbum = false

    private data class TrackRowItem(
        val track: StoryTrack,
        val originalIndex: Int
    )

    private val pickCoverLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val targetPath = pendingCoverAlbumPath
        pendingCoverAlbumPath = null
        if (uri == null || targetPath.isNullOrEmpty()) return@registerForActivityResult
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                CustomCoverStore.saveFromGalleryUri(this@AlbumActivity, prefs, targetPath, uri)
            }
            val anchor = if (binding.miniPlayerBar.visibility == View.VISIBLE) binding.miniPlayerBar else null
            if (saved != null) {
                album?.let { bindAlbum(it) }
                syncPlaybackUi()
                StoryNotice.show(binding.albumRoot, "已更新自定义封面", anchorView = anchor)
            } else {
                StoryNotice.show(binding.albumRoot, "读取图片失败，请换一张试试", tone = StoryNotice.Tone.ERROR, anchorView = anchor)
            }
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as StoryPlaybackService.LocalBinder
            playbackService = binder.getService().also { it.addListener(this@AlbumActivity) }
            bound = true
            syncPlaybackUi()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            playbackService = null
            bound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAlbumBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(binding.albumRoot, binding.albumHeader, binding.rvTracks)
        val miniMarginBottom = dp(12)
        ViewCompat.setOnApplyWindowInsetsListener(binding.miniPlayerBar) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = miniMarginBottom + nav.bottom
            }
            insets
        }

        binding.btnBack.applyTactilePress()
        binding.btnBack.setOnClickListener { finish() }
        binding.rvTracks.layoutManager = LinearLayoutManager(this)

        trackAdapter = TrackAdapter { originalIdx ->
            album?.let { playIndex(it, originalIdx, resume = true) }
        }
        binding.rvTracks.adapter = trackAdapter

        binding.btnLocateCurrent.applyTactilePress(pressedScale = 0.96f)
        binding.btnLocateCurrent.setOnClickListener { locateCurrentOrLastEpisode() }

        binding.btnToggleSort.applyTactilePress(pressedScale = 0.96f)
        binding.btnToggleSort.setOnClickListener {
            isDescendingOrder = !isDescendingOrder
            updateDirectoryControls()
            rebuildTrackList()
        }

        binding.btnToggleSearch.applyTactilePress(pressedScale = 0.96f)
        binding.btnToggleSearch.setOnClickListener { toggleSearchBar() }

        binding.btnClearSearch.setOnClickListener {
            binding.etTrackSearch.setText("")
        }
        binding.etTrackSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                binding.btnClearSearch.visibility = if (searchQuery.isNotEmpty()) View.VISIBLE else View.GONE
                rebuildTrackList()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnPlayResumeAlbum.applyTactilePress()
        binding.heroBookRoot.applyTactilePress(pressedScale = 0.96f)
        binding.heroBookRoot.setOnClickListener {
            album?.takeIf { it.dirPath != StoryRepository.FAVORITES_ALBUM_PATH }?.let { openCoverPicker(it) }
        }
        binding.heroBookRoot.setOnLongClickListener {
            album?.takeIf { it.dirPath != StoryRepository.FAVORITES_ALBUM_PATH }?.let { openCoverPicker(it) }
            true
        }
        binding.btnFavoriteAlbum.applyTactilePress(pressedScale = 0.92f)
        binding.btnFavoriteAlbum.setOnClickListener {
            val currentAlbum = album ?: return@setOnClickListener
            if (currentAlbum.dirPath == StoryRepository.FAVORITES_ALBUM_PATH) return@setOnClickListener
            val nowFav = prefs.toggleFavoriteAlbum(currentAlbum.dirPath)
            StoryRepository.rebuildFavoritesFromCache(prefs)
            renderFavoriteBookButton(nowFav)
            MotionKit.animateHeartToggle(binding.btnFavoriteAlbum, nowFav)
            val msg = if (nowFav) "已把整本故事书收进「宝贝最爱」" else "已取消收藏这本故事书"
            com.storybox.launcher.ui.StoryNotice.show(
                anchorContainer = binding.albumRoot,
                message = msg,
                tone = com.storybox.launcher.ui.StoryNotice.Tone.FAVORITE,
                anchorView = if (binding.miniPlayerBar.visibility == View.VISIBLE) binding.miniPlayerBar else null
            )
        }
        binding.btnOfflineCache.applyTactilePress(pressedScale = 0.92f)
        binding.btnOfflineCache.setOnClickListener {
            album?.let { openOfflineCacheSheet(it) }
        }
        binding.btnCancelOffline.setOnClickListener {
            offlineCacheManager.cancel()
        }
        offlineCacheManager.addListener(this)
        binding.miniPlayerBar.applyTactilePress()
        binding.miniPlayerBar.setOnClickListener {
            startActivity(Intent(this, PlayerActivity::class.java))
            MotionKit.applyPlayerOpenTransition(this)
        }
        binding.btnMiniPlayPause.applyTactilePress(pressedScale = 0.94f)
        binding.btnMiniPlayPause.setOnClickListener {
            playbackService?.togglePlayPause()
        }

        val albumPath = intent.getStringExtra("album_path")
        val cached = StoryRepository.findCachedAlbum(albumPath)
        if (cached != null) {
            bindAlbum(cached)
        } else {
            lifecycleScope.launch {
                StoryRepository.scanAlbumsAsync(prefs, StoryBoxApp.instance.cloudStore)
                StoryRepository.findCachedAlbum(albumPath)?.let { bindAlbum(it) }
            }
        }

        bindService(
            Intent(this, StoryPlaybackService::class.java),
            connection,
            Context.BIND_AUTO_CREATE
        )
    }

    override fun onResume() {
        super.onResume()
        if (album?.dirPath == StoryRepository.FAVORITES_ALBUM_PATH) {
            lifecycleScope.launch {
                StoryRepository.scanAlbumsAsync(prefs, StoryBoxApp.instance.cloudStore)
                val updated = StoryRepository.findCachedAlbum(StoryRepository.FAVORITES_ALBUM_PATH)
                if (updated != null) {
                    bindAlbum(updated)
                } else {
                    finish()
                }
            }
        } else {
            trackAdapter.notifyDataSetChanged()
            syncPlaybackUi()
        }
    }

    override fun finish() {
        super.finish()
        MotionKit.applyBackTransition(this)
    }

    override fun onDestroy() {
        offlineCacheManager.removeListener(this)
        if (bound) {
            playbackService?.removeListener(this)
            unbindService(connection)
            bound = false
        }
        super.onDestroy()
    }

    private fun openCoverPicker(target: StoryAlbum) {
        val cleanTitle = StoryRepository.cleanAlbumDisplayName(target.name)
        val anchor = if (binding.miniPlayerBar.visibility == View.VISIBLE) binding.miniPlayerBar else null
        StoryDialogs.showCoverPickerSheet(
            context = this,
            albumTitle = cleanTitle,
            selectedPresetIndex = ClothBookStyle.resolveCurrentPresetIndex(target.dirPath, target.name),
            hasCustomOverride = ClothBookStyle.hasCustomOverride(target.dirPath),
            onSelectPreset = { presetIdx ->
                CustomCoverStore.selectBuiltinPreset(prefs, target.dirPath, presetIdx)
                album?.let { bindAlbum(it) }
                syncPlaybackUi()
                StoryNotice.show(binding.albumRoot, "已更换「$cleanTitle」封面", anchorView = anchor)
            },
            onPickFromGallery = {
                pendingCoverAlbumPath = target.dirPath
                pickCoverLauncher.launch("image/*")
            },
            onResetToAuto = {
                CustomCoverStore.resetToAuto(prefs, target.dirPath)
                album?.let { bindAlbum(it) }
                syncPlaybackUi()
                StoryNotice.show(binding.albumRoot, "已恢复自动分配封面", anchorView = anchor)
            }
        )
    }

    private fun bindAlbum(a: StoryAlbum) {
        album = a
        val isFavorites = a.dirPath == StoryRepository.FAVORITES_ALBUM_PATH
        val cleanTitle = StoryRepository.cleanAlbumDisplayName(a.name)
        ClothBookBinder.bindHeroCover(
            container = binding.heroBookRoot,
            coverView = binding.ivHeaderArt,
            rawAlbumName = a.name,
            coverFilePath = a.coverFilePath,
            isFavorites = isFavorites,
            cornerRadiusDp = 16f,
            maxDimPx = 440,
            albumPath = a.dirPath
        )

        binding.tvHeaderTitle.text = cleanTitle
        binding.tvAlbumSourcePill.text = when {
            isFavorites -> "收藏夹"
            a.sourceType == SourceType.LOCAL -> "本地故事"
            else -> a.sourceType.displayName
        }
        val doneCount = a.tracks.count { prefs.isTrackCompleted(it.filePath) }
        binding.tvHeaderSub.text = getString(R.string.album_header_sub_fmt, a.tracks.size, doneCount)

        val lastPath = prefs.getAlbumLastTrack(a.dirPath)
        val resumeIdx = a.tracks.indexOfFirst { it.filePath == lastPath }.coerceAtLeast(0)
        binding.btnPlayResumeAlbum.text = getString(R.string.album_resume_episode_fmt, resumeIdx + 1)
        binding.btnPlayResumeAlbum.setOnClickListener {
            val currentAlbum = album ?: return@setOnClickListener
            if (currentAlbum.tracks.isEmpty()) return@setOnClickListener
            val latestPath = prefs.getAlbumLastTrack(currentAlbum.dirPath)
            val idx = currentAlbum.tracks.indexOfFirst { it.filePath == latestPath }.coerceAtLeast(0)
            playIndex(currentAlbum, idx, resume = true)
        }

        binding.btnFavoriteAlbum.visibility = if (isFavorites) View.GONE else View.VISIBLE
        if (!isFavorites) {
            renderFavoriteBookButton(prefs.isFavoriteAlbum(a.dirPath))
        }

        val showOffline = !isFavorites && a.sourceType != SourceType.LOCAL && a.tracks.isNotEmpty()
        binding.btnOfflineCache.visibility = if (showOffline) View.VISIBLE else View.GONE

        allTracks = a.tracks
        isFavoritesAlbum = isFavorites
        updateOfflineButtonAppearance()
        renderBatchProgress(offlineCacheManager.currentState)
        updateDirectoryControls()
        rebuildTrackList()
        syncPlaybackUi()
        if (!hasPlayedEntrance) {
            hasPlayedEntrance = true
            MotionKit.enterHeroOnce(binding.heroBookRoot, binding.rvTracks)
        }
    }

    private fun resolveTargetTrackPath(): String? {
        val currentAlbum = album ?: return null
        val playingPath = playbackService?.currentTrack?.filePath
        if (playingPath != null && currentAlbum.tracks.any { it.filePath == playingPath }) {
            return playingPath
        }
        val saved = prefs.getAlbumLastTrack(currentAlbum.dirPath)
        if (saved != null && currentAlbum.tracks.any { it.filePath == saved }) {
            return saved
        }
        return null
    }

    private fun updateDirectoryControls() {
        val total = allTracks.size
        val targetPath = resolveTargetTrackPath()
        val targetOriginalIdx = if (targetPath != null) {
            allTracks.indexOfFirst { it.filePath == targetPath }
        } else {
            -1
        }

        binding.btnLocateCurrent.visibility = if (total >= 6 && targetOriginalIdx >= 0) View.VISIBLE else View.GONE
        if (targetOriginalIdx >= 0) {
            binding.btnLocateCurrent.text = "定位第${targetOriginalIdx + 1}集"
        }

        binding.btnToggleSort.visibility = if (total >= 4) View.VISIBLE else View.GONE
        binding.btnToggleSort.text = if (isDescendingOrder) "倒序 ↑" else "正序 ↓"
        binding.btnToggleSort.setTextColor(
            ContextCompat.getColor(
                this,
                if (isDescendingOrder) R.color.accent_primary_ink else R.color.ink_secondary
            )
        )

        binding.btnToggleSearch.visibility = if (total >= 8) View.VISIBLE else View.GONE
        binding.btnToggleSearch.text = if (isSearchExpanded) "收起" else "搜集"
        binding.btnToggleSearch.setTextColor(
            ContextCompat.getColor(
                this,
                if (isSearchExpanded || searchQuery.isNotEmpty()) R.color.accent_primary_ink else R.color.ink_secondary
            )
        )
    }

    private fun toggleSearchBar() {
        isSearchExpanded = !isSearchExpanded
        if (isSearchExpanded) {
            binding.searchBarContainer.visibility = View.VISIBLE
            binding.etTrackSearch.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(binding.etTrackSearch, InputMethodManager.SHOW_IMPLICIT)
        } else {
            binding.etTrackSearch.setText("")
            binding.searchBarContainer.visibility = View.GONE
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(binding.etTrackSearch.windowToken, 0)
        }
        updateDirectoryControls()
    }

    private fun locateCurrentOrLastEpisode() {
        val targetPath = resolveTargetTrackPath() ?: return
        if (searchQuery.isNotEmpty()) {
            binding.etTrackSearch.setText("")
        }
        val pos = trackAdapter.findAdapterPositionByPath(targetPath)
        if (pos < 0) return
        val lm = binding.rvTracks.layoutManager as? LinearLayoutManager ?: return
        lm.scrollToPositionWithOffset(pos, dp(24))
        val anchor = if (binding.miniPlayerBar.visibility == View.VISIBLE) binding.miniPlayerBar else null
        val origIdx = allTracks.indexOfFirst { it.filePath == targetPath }
        if (origIdx >= 0) {
            StoryNotice.show(binding.albumRoot, "已定位到第 ${origIdx + 1} 集", anchorView = anchor)
        }
    }

    private fun rebuildTrackList() {
        val indexed = allTracks.mapIndexed { idx, t -> TrackRowItem(t, idx) }
        val ordered = if (isDescendingOrder) indexed.asReversed() else indexed
        val q = searchQuery.lowercase()
        val filtered = if (q.isEmpty()) {
            ordered
        } else {
            val numericQuery = q.toIntOrNull()
            ordered.filter { row ->
                val epNum = row.originalIndex + 1
                (numericQuery != null && epNum == numericQuery) ||
                    epNum.toString().contains(q) ||
                    row.track.title.lowercase().contains(q) ||
                    (isFavoritesAlbum && row.track.albumName.lowercase().contains(q))
            }
        }

        binding.tvEpisodeCountHeader.text = if (q.isEmpty()) {
            "剧集 · 共 ${allTracks.size} 集"
        } else {
            "找到 ${filtered.size} / ${allTracks.size} 集"
        }

        trackAdapter.setRows(filtered, totalCount = allTracks.size, isFavorites = isFavoritesAlbum)
        if (filtered.isEmpty() && q.isNotEmpty()) {
            binding.tvSearchEmpty.visibility = View.VISIBLE
            binding.tvSearchEmpty.text = "未找到包含「$searchQuery」的剧集"
        } else {
            binding.tvSearchEmpty.visibility = View.GONE
        }
    }

    private fun updateOfflineButtonAppearance() {
        val currentAlbum = album ?: return
        if (binding.btnOfflineCache.visibility != View.VISIBLE) return
        val total = currentAlbum.tracks.size
        val cachedCount = StoryBoxApp.instance.countFullyCachedTracks(currentAlbum.tracks)
        val allCached = cachedCount > 0 && cachedCount >= total
        val downloading = offlineCacheManager.isAlbumDownloading(currentAlbum.dirPath)

        binding.tvOfflineCacheLabel.text = when {
            downloading -> "离线中…"
            allCached -> "已全部离线"
            cachedCount > 0 -> "已离线 $cachedCount/$total"
            else -> "离线缓存"
        }
        val tintColor = ContextCompat.getColor(
            this,
            if (downloading || allCached) R.color.accent_cloud else R.color.accent_primary_ink
        )
        binding.ivOfflineCacheIcon.setColorFilter(tintColor)
        binding.tvOfflineCacheLabel.setTextColor(tintColor)
    }

    private fun openOfflineCacheSheet(target: StoryAlbum) {
        val anchor = if (binding.miniPlayerBar.visibility == View.VISIBLE) binding.miniPlayerBar else null
        if (offlineCacheManager.isAlbumDownloading(target.dirPath)) {
            StoryNotice.show(binding.albumRoot, "正在后台离线本专辑，可点上方「取消」停止", anchorView = anchor)
            return
        }

        val app = StoryBoxApp.instance
        val cleanTitle = StoryRepository.cleanAlbumDisplayName(target.name)
        val totalCount = target.tracks.size
        val cachedCount = app.countFullyCachedTracks(target.tracks)
        val remainingAll = target.tracks.filter { !app.isTrackFullyCached(it) }

        val targetPath = resolveTargetTrackPath()
        val startIdx = if (targetPath != null) {
            target.tracks.indexOfFirst { it.filePath == targetPath }.coerceAtLeast(0)
        } else {
            0
        }
        val forwardUncached = target.tracks.drop(startIdx).filter { !app.isTrackFullyCached(it) }
        val nextBatch = if (forwardUncached.isNotEmpty()) {
            forwardUncached.take(20)
        } else {
            remainingAll.take(20)
        }

        val freeGbText = try {
            val stat = StatFs(cacheDir.absolutePath)
            val freeGb = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            String.format("%.1f GB", freeGb)
        } catch (_: Exception) {
            "未知"
        }

        StoryDialogs.showOfflineCacheSheet(
            context = this,
            albumTitle = cleanTitle,
            totalCount = totalCount,
            cachedCount = cachedCount,
            nextBatchCount = nextBatch.size,
            remainingAllCount = remainingAll.size,
            cacheUsedMb = app.getAudioCacheSizeMb(),
            cacheMaxMb = StoryBoxApp.CACHE_MAX_MB,
            freeStorageGbText = freeGbText,
            onCacheNextBatch = {
                val queued = offlineCacheManager.startBatch(target.dirPath, cleanTitle, nextBatch)
                if (queued > 0) {
                    StoryNotice.show(binding.albumRoot, "开始后台离线接下来 $queued 集，退出本页也会继续", anchorView = anchor)
                }
            },
            onCacheAllRemaining = {
                val queued = offlineCacheManager.startBatch(target.dirPath, cleanTitle, remainingAll)
                if (queued > 0) {
                    StoryNotice.show(binding.albumRoot, "开始后台离线全部剩余 $queued 集，退出本页也会继续", anchorView = anchor)
                }
            },
            onClearAlbumCache = {
                lifecycleScope.launch {
                    val cleared = withContext(Dispatchers.IO) { app.clearAlbumCache(target.tracks) }
                    updateOfflineButtonAppearance()
                    trackAdapter.notifyDataSetChanged()
                    StoryNotice.show(binding.albumRoot, "已清理本专辑 $cleared 集离线缓存", anchorView = anchor)
                }
            }
        )
    }

    private fun renderBatchProgress(state: BatchCacheProgress?) {
        val currentPath = album?.dirPath
        if (state != null && state.isRunning && state.albumPath == currentPath) {
            binding.offlineProgressContainer.visibility = View.VISIBLE
            val doneSoFar = state.completedCount + state.failedCount
            val displayIdx = (doneSoFar + 1).coerceAtMost(state.totalCount)
            val overallPct = (((doneSoFar.toFloat() + state.currentTrackPercent / 100f) / state.totalCount.coerceAtLeast(1)) * 100f)
                .toInt()
                .coerceIn(0, 100)
            binding.tvOfflineProgress.text =
                "正在离线 $displayIdx/${state.totalCount} · ${state.currentTrackTitle} (${state.currentTrackPercent}%)"
            binding.progressOfflineBatch.progress = overallPct
        } else {
            binding.offlineProgressContainer.visibility = View.GONE
        }
        updateOfflineButtonAppearance()
    }

    override fun onBatchProgress(state: BatchCacheProgress?) {
        renderBatchProgress(state)
    }

    override fun onTrackCached(albumPath: String, trackFilePath: String) {
        if (albumPath == album?.dirPath) {
            trackAdapter.notifyTrackPathChanged(trackFilePath)
            updateOfflineButtonAppearance()
        }
    }

    override fun onBatchFinished(
        albumPath: String,
        albumName: String,
        succeeded: Int,
        failed: Int,
        cancelled: Boolean
    ) {
        renderBatchProgress(null)
        if (albumPath != album?.dirPath) return
        val anchor = if (binding.miniPlayerBar.visibility == View.VISIBLE) binding.miniPlayerBar else null
        val msg = when {
            cancelled && succeeded > 0 -> "已取消离线，本次已完成 $succeeded 集"
            cancelled -> "已取消离线下载"
            failed > 0 -> "离线完成：成功 $succeeded 集，$failed 集失败"
            succeeded > 0 -> "已离线缓存 $succeeded 集，断网也能畅听"
            else -> return
        }
        StoryNotice.show(
            anchorContainer = binding.albumRoot,
            message = msg,
            duration = Snackbar.LENGTH_LONG,
            anchorView = anchor
        )
    }

    private fun renderFavoriteBookButton(favorited: Boolean) {
        binding.btnFavoriteAlbum.setBackgroundResource(
            if (favorited) R.drawable.bg_circle_heart_soft else R.drawable.bg_circle_paper_deep
        )
        binding.btnFavoriteAlbum.setImageResource(
            if (favorited) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
        )
        binding.btnFavoriteAlbum.setColorFilter(
            ContextCompat.getColor(
                this,
                if (favorited) R.color.accent_danger else R.color.ink_secondary
            )
        )
    }

    private fun handleToggleFavorite(track: StoryTrack, position: Int, iconView: View) {
        val currentAlbum = album ?: return
        val isFavorites = currentAlbum.dirPath == StoryRepository.FAVORITES_ALBUM_PATH
        val nowFav = prefs.toggleFavoriteTrack(track.filePath)
        MotionKit.animateHeartToggle(iconView, nowFav)

        if (isFavorites && !nowFav) {
            val updatedTracks = currentAlbum.tracks.filterNot { it.filePath == track.filePath }
                .mapIndexed { idx, t -> t.copy(index = idx) }
            album = currentAlbum.copy(tracks = updatedTracks)
            allTracks = updatedTracks
            val doneCount = updatedTracks.count { prefs.isTrackCompleted(it.filePath) }
            binding.tvHeaderSub.text = getString(R.string.album_header_sub_fmt, updatedTracks.size, doneCount)
            updateDirectoryControls()
            rebuildTrackList()

            com.storybox.launcher.ui.StoryNotice.show(
                anchorContainer = binding.albumRoot,
                message = "已从「宝贝最爱」移除",
                duration = Snackbar.LENGTH_LONG,
                tone = com.storybox.launcher.ui.StoryNotice.Tone.FAVORITE,
                anchorView = if (binding.miniPlayerBar.visibility == View.VISIBLE) binding.miniPlayerBar else null,
                actionRes = R.string.action_undo
            ) {
                prefs.setFavoriteTrack(track.filePath, true)
                val restored = (listOf(track) + (album?.tracks ?: emptyList()))
                    .distinctBy { it.filePath }
                    .mapIndexed { idx, t -> t.copy(index = idx) }
                album = album?.copy(tracks = restored)
                allTracks = restored
                val restoredDone = restored.count { prefs.isTrackCompleted(it.filePath) }
                binding.tvHeaderSub.text = getString(R.string.album_header_sub_fmt, restored.size, restoredDone)
                updateDirectoryControls()
                rebuildTrackList()
            }
        } else {
            trackAdapter.notifyItemChanged(position)
            com.storybox.launcher.ui.StoryNotice.show(
                anchorContainer = binding.albumRoot,
                message = if (nowFav) "已加入「宝贝最爱」" else "已取消收藏",
                tone = com.storybox.launcher.ui.StoryNotice.Tone.FAVORITE,
                anchorView = if (binding.miniPlayerBar.visibility == View.VISIBLE) binding.miniPlayerBar else null
            )
        }
    }

    private fun playIndex(a: StoryAlbum, index: Int, resume: Boolean) {
        playbackService?.playPlaylist(a.tracks, index, resumeSavedPos = resume)
        startActivity(Intent(this, PlayerActivity::class.java))
        MotionKit.applyPlayerOpenTransition(this)
    }

    // P0 FIX: 局部更新播放高亮与迷你播放条，绝不重建 Adapter 导致列表跳回顶部
    private fun syncPlaybackUi() {
        val svc = playbackService
        val activeTrack = svc?.currentTrack
        val playing = svc?.isPlaying == true
        trackAdapter.updatePlaybackState(activeTrack?.filePath, playing, svc?.positionMs ?: 0L, svc?.durationMs ?: 0L)
        updateDirectoryControls()

        if (activeTrack != null) {
            MotionKit.setMiniBarVisible(binding.miniPlayerBar, binding.miniPlayerScrim, true)
            val cachedMiniAlbum = StoryRepository.findCachedAlbum(activeTrack.albumPath)
            ClothBookBinder.bindMiniThumb(
                container = binding.miniThumbBox,
                imageView = binding.ivMiniArt,
                rawAlbumName = activeTrack.albumName,
                coverFilePath = cachedMiniAlbum?.coverFilePath,
                isFavorites = activeTrack.albumPath == StoryRepository.FAVORITES_ALBUM_PATH,
                albumPath = activeTrack.albumPath
            )
            binding.tvMiniTitle.text = activeTrack.title
            val posText = if (svc.durationMs > 0) {
                " · ${formatDurationMs(svc.positionMs)} / ${formatDurationMs(svc.durationMs)}"
            } else {
                ""
            }
            binding.tvMiniAlbum.text = getString(if (playing) R.string.track_playing else R.string.track_paused) + posText
            MotionKit.animatePlayPauseIconChange(
                binding.btnMiniPlayPause,
                if (playing) R.drawable.ic_pause else R.drawable.ic_play
            )
            binding.btnMiniPlayPause.contentDescription = getString(if (playing) R.string.cd_pause else R.string.cd_play)
        } else {
            MotionKit.setMiniBarVisible(binding.miniPlayerBar, binding.miniPlayerScrim, false)
        }
    }

    override fun onStateChanged() {
        runOnUiThread { syncPlaybackUi() }
    }

    override fun onRestRequired(reason: String) {
        runOnUiThread { finish() }
    }

    private inner class TrackAdapter(
        private val onClick: (Int) -> Unit
    ) : RecyclerView.Adapter<TrackAdapter.VH>() {

        private var items: List<TrackRowItem> = emptyList()
        private var totalTrackCount: Int = 0
        private var isFavoritesList: Boolean = false
        private var currentPath: String? = null
        private var isPlaying: Boolean = false
        private var activePosMs: Long = 0L
        private var activeDurMs: Long = 0L

        fun setRows(rows: List<TrackRowItem>, totalCount: Int, isFavorites: Boolean = false) {
            items = rows
            totalTrackCount = totalCount
            isFavoritesList = isFavorites
            notifyDataSetChanged()
        }

        fun findAdapterPositionByPath(path: String): Int =
            items.indexOfFirst { it.track.filePath == path }

        fun notifyTrackPathChanged(path: String) {
            val idx = items.indexOfFirst { it.track.filePath == path }
            if (idx >= 0) notifyItemChanged(idx)
        }

        fun updatePlaybackState(path: String?, playing: Boolean, posMs: Long, durMs: Long) {
            val prevPath = currentPath
            val prevPlaying = isPlaying
            val prevSec = activePosMs / 1000L
            currentPath = path
            isPlaying = playing
            activePosMs = posMs
            activeDurMs = durMs

            if (prevPath != path) {
                if (prevPath != null) {
                    val oldIdx = items.indexOfFirst { it.track.filePath == prevPath }
                    if (oldIdx >= 0) notifyItemChanged(oldIdx)
                }
                if (path != null) {
                    val newIdx = items.indexOfFirst { it.track.filePath == path }
                    if (newIdx >= 0) notifyItemChanged(newIdx)
                }
            } else if (path != null && (prevPlaying != playing || prevSec != posMs / 1000L)) {
                val curIdx = items.indexOfFirst { it.track.filePath == path }
                if (curIdx >= 0) notifyItemChanged(curIdx)
            }
        }

        inner class VH(val b: ItemTrackRowBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemTrackRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val row = items[position]
            val track = row.track
            val episodeNumber = row.originalIndex + 1
            val ctx = holder.itemView.context
            val isCurrent = track.filePath == currentPath
            val isDone = prefs.isTrackCompleted(track.filePath)
            val savedPos = prefs.getTrackPosition(track.filePath)
            val isFav = prefs.isFavoriteTrack(track.filePath)
            val originBookPrefix = if (isFavoritesList) {
                "${StoryRepository.cleanAlbumDisplayName(track.albumName)} · "
            } else {
                ""
            }

            holder.b.tvTrackTitle.text = track.title
            holder.b.trackDivider.visibility = if (isCurrent || position == items.lastIndex) View.INVISIBLE else View.VISIBLE

            // 收藏心形按钮
            holder.b.btnTrackFavorite.setImageResource(
                if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            )
            holder.b.btnTrackFavorite.setColorFilter(
                ContextCompat.getColor(
                    ctx,
                    if (isFav) R.color.accent_danger else R.color.ink_secondary
                )
            )
            holder.b.btnTrackFavorite.setOnClickListener {
                handleToggleFavorite(
                    track,
                    holder.bindingAdapterPosition.takeIf { it >= 0 } ?: position,
                    holder.b.btnTrackFavorite
                )
            }

            if (isCurrent) {
                holder.b.trackRowRoot.setBackgroundResource(R.drawable.bg_playing_row)
                holder.b.tvTrackNumber.visibility = View.GONE
                holder.b.ivTrackLeadingIcon.visibility = View.VISIBLE
                holder.b.ivTrackLeadingIcon.setImageResource(R.drawable.ic_waveform)
                holder.b.ivTrackLeadingIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.accent_primary_ink))

                holder.b.tvTrackTitle.setTextColor(ContextCompat.getColor(ctx, R.color.accent_primary_ink))
                holder.b.tvTrackTitle.setTypeface(null, android.graphics.Typeface.BOLD)
                holder.b.trackStatusRow.visibility = View.VISIBLE
                holder.b.vTrackPlayingDot.visibility = View.VISIBLE
                val statusLabel = getString(if (isPlaying) R.string.track_playing else R.string.track_paused)
                val timePart = if (activeDurMs > 0) {
                    " · ${formatDurationMs(activePosMs)} / ${formatDurationMs(activeDurMs)}"
                } else {
                    ""
                }
                holder.b.tvTrackStatus.text = originBookPrefix + statusLabel + timePart
                holder.b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.accent_primary_ink))
            } else {
                holder.b.trackRowRoot.background = null
                holder.b.ivTrackLeadingIcon.visibility = View.GONE
                holder.b.tvTrackNumber.visibility = View.VISIBLE
                holder.b.tvTrackNumber.text = if (totalTrackCount >= 100) {
                    String.format("%03d", episodeNumber)
                } else {
                    String.format("%02d", episodeNumber)
                }
                holder.b.vTrackPlayingDot.visibility = View.GONE

                val isCloudOffline = track.sourceType != SourceType.LOCAL &&
                    StoryBoxApp.instance.isTrackFullyCached(track)
                val offlineSuffix = if (isCloudOffline) " · 已离线" else ""

                if (isDone) {
                    holder.b.tvTrackNumber.setTextColor(ColorUtils.setAlphaComponent(ContextCompat.getColor(ctx, R.color.ink_secondary), 165))
                    holder.b.tvTrackTitle.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                    holder.b.tvTrackTitle.setTypeface(null, android.graphics.Typeface.NORMAL)

                    holder.b.trackStatusRow.visibility = View.VISIBLE
                    holder.b.tvTrackStatus.text = originBookPrefix + getString(R.string.track_done) + offlineSuffix
                    holder.b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                } else {
                    holder.b.tvTrackNumber.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                    holder.b.tvTrackTitle.setTextColor(ContextCompat.getColor(ctx, R.color.ink_primary))
                    holder.b.tvTrackTitle.setTypeface(null, android.graphics.Typeface.BOLD)

                    if (savedPos > 5000) {
                        holder.b.trackStatusRow.visibility = View.VISIBLE
                        holder.b.tvTrackStatus.text =
                            originBookPrefix + getString(R.string.track_last_pos_fmt, formatDurationMs(savedPos)) + offlineSuffix
                        holder.b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                    } else if (isFavoritesList) {
                        holder.b.trackStatusRow.visibility = View.VISIBLE
                        holder.b.tvTrackStatus.text = StoryRepository.cleanAlbumDisplayName(track.albumName) + offlineSuffix
                        holder.b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                    } else if (isCloudOffline) {
                        holder.b.trackStatusRow.visibility = View.VISIBLE
                        holder.b.tvTrackStatus.text = "已离线"
                        holder.b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.accent_cloud))
                    } else {
                        holder.b.trackStatusRow.visibility = View.GONE
                    }
                }
            }

            holder.itemView.setOnClickListener { onClick(row.originalIndex) }
        }
    }
}
