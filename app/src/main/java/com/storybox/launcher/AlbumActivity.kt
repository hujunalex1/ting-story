package com.storybox.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.IBinder
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.storybox.launcher.data.CustomCoverStore
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.databinding.ActivityAlbumBinding
import com.storybox.launcher.databinding.ItemTrackRowBinding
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

class AlbumActivity : AppCompatActivity(), StoryPlaybackService.Listener {

    private lateinit var binding: ActivityAlbumBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private var album: StoryAlbum? = null
    private lateinit var trackAdapter: TrackAdapter
    private var playbackService: StoryPlaybackService? = null
    private var bound = false
    private var hasPlayedEntrance = false
    private var pendingCoverAlbumPath: String? = null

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

        trackAdapter = TrackAdapter { idx ->
            album?.let { playIndex(it, idx, resume = true) }
        }
        binding.rvTracks.adapter = trackAdapter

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
        binding.tvAlbumSourcePill.text = if (isFavorites) "收藏夹" else "${a.sourceType.displayName} · 边播边缓存"
        val doneCount = a.tracks.count { prefs.isTrackCompleted(it.filePath) }
        binding.tvHeaderSub.text = getString(R.string.album_header_sub_fmt, a.tracks.size, doneCount)
        binding.tvEpisodeCountHeader.text = "共 ${a.tracks.size} 集"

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

        trackAdapter.setTracks(a.tracks, isFavorites)
        syncPlaybackUi()
        if (!hasPlayedEntrance) {
            hasPlayedEntrance = true
            MotionKit.enterHeroOnce(binding.heroBookRoot, binding.rvTracks)
        }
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
            val doneCount = updatedTracks.count { prefs.isTrackCompleted(it.filePath) }
            binding.tvHeaderSub.text = getString(R.string.album_header_sub_fmt, updatedTracks.size, doneCount)
            trackAdapter.setTracks(updatedTracks, isFavorites = true)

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
                val restoredDone = restored.count { prefs.isTrackCompleted(it.filePath) }
                binding.tvHeaderSub.text = getString(R.string.album_header_sub_fmt, restored.size, restoredDone)
                trackAdapter.setTracks(restored, isFavorites = true)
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

        private var items: List<StoryTrack> = emptyList()
        private var isFavoritesList: Boolean = false
        private var currentPath: String? = null
        private var isPlaying: Boolean = false
        private var activePosMs: Long = 0L
        private var activeDurMs: Long = 0L

        fun setTracks(tracks: List<StoryTrack>, isFavorites: Boolean = false) {
            items = tracks
            isFavoritesList = isFavorites
            notifyDataSetChanged()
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
                    val oldIdx = items.indexOfFirst { it.filePath == prevPath }
                    if (oldIdx >= 0) notifyItemChanged(oldIdx)
                }
                if (path != null) {
                    val newIdx = items.indexOfFirst { it.filePath == path }
                    if (newIdx >= 0) notifyItemChanged(newIdx)
                }
            } else if (path != null && (prevPlaying != playing || prevSec != posMs / 1000L)) {
                val curIdx = items.indexOfFirst { it.filePath == path }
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
            val track = items[position]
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
                holder.b.ivTrackLeadingIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.accent_primary))

                holder.b.tvTrackTitle.setTextColor(ContextCompat.getColor(ctx, R.color.accent_primary))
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
                holder.b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.accent_primary))
            } else {
                holder.b.trackRowRoot.background = null
                holder.b.ivTrackLeadingIcon.visibility = View.GONE
                holder.b.tvTrackNumber.visibility = View.VISIBLE
                holder.b.tvTrackNumber.text = String.format("%02d", position + 1)
                holder.b.vTrackPlayingDot.visibility = View.GONE

                if (isDone) {
                    holder.b.tvTrackNumber.setTextColor(ColorUtils.setAlphaComponent(ContextCompat.getColor(ctx, R.color.ink_secondary), 165))
                    holder.b.tvTrackTitle.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                    holder.b.tvTrackTitle.setTypeface(null, android.graphics.Typeface.NORMAL)

                    holder.b.trackStatusRow.visibility = View.VISIBLE
                    holder.b.tvTrackStatus.text = originBookPrefix + getString(R.string.track_done)
                    holder.b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                } else {
                    holder.b.tvTrackNumber.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                    holder.b.tvTrackTitle.setTextColor(ContextCompat.getColor(ctx, R.color.ink_primary))
                    holder.b.tvTrackTitle.setTypeface(null, android.graphics.Typeface.BOLD)

                    if (savedPos > 5000) {
                        holder.b.trackStatusRow.visibility = View.VISIBLE
                        holder.b.tvTrackStatus.text =
                            originBookPrefix + getString(R.string.track_last_pos_fmt, formatDurationMs(savedPos))
                        holder.b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                    } else if (isFavoritesList) {
                        holder.b.trackStatusRow.visibility = View.VISIBLE
                        holder.b.tvTrackStatus.text = StoryRepository.cleanAlbumDisplayName(track.albumName)
                        holder.b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                    } else {
                        holder.b.trackStatusRow.visibility = View.GONE
                    }
                }
            }

            holder.itemView.setOnClickListener { onClick(position) }
        }
    }
}
