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
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.databinding.ActivityPlayerBinding
import com.storybox.launcher.model.SleepTimerMode
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.model.StoryTrack
import com.storybox.launcher.service.StoryPlaybackService
import com.storybox.launcher.ui.ClothBookStyle
import com.storybox.launcher.ui.MotionKit
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.formatDurationMs
import com.storybox.launcher.ui.UiHelpers.isReduceMotionEnabled
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge

class PlayerActivity : AppCompatActivity(), StoryPlaybackService.Listener {

    private lateinit var binding: ActivityPlayerBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private var playbackService: StoryPlaybackService? = null
    private var bound = false
    private var userDragging = false
    private var hasRenderedOnce = false
    private var lastRenderedTrackPath: String? = null
    private var pendingSwapDirection = 0

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as StoryPlaybackService.LocalBinder
            playbackService = binder.getService().also { it.addListener(this@PlayerActivity) }
            bound = true
            render()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            playbackService = null
            bound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(binding.playerRoot)

        binding.btnPlayerBack.applyTactilePress()
        binding.btnPlayerBack.setOnClickListener { finish() }
        binding.btnPlayPause.applyTactilePress(pressedScale = 0.94f)
        binding.btnPlayPause.setOnClickListener { playbackService?.togglePlayPause() }
        binding.btnPrev.applyTactilePress(pressedScale = 0.94f)
        binding.btnPrev.setOnClickListener {
            pendingSwapDirection = -1
            playbackService?.playPrevious()
        }
        binding.btnNext.applyTactilePress(pressedScale = 0.94f)
        binding.btnNext.setOnClickListener {
            pendingSwapDirection = 1
            playbackService?.playNext()
        }
        binding.btnRewind15.applyTactilePress(pressedScale = 0.94f)
        binding.btnRewind15.setOnClickListener { playbackService?.seekBy(-15_000L) }
        binding.btnForward15.applyTactilePress(pressedScale = 0.94f)
        binding.btnForward15.setOnClickListener { playbackService?.seekBy(15_000L) }

        binding.btnTimerPill.applyTactilePress()
        binding.btnTimerPill.setOnClickListener { showSleepTimerDialog() }
        binding.btnFavorite.applyTactilePress(pressedScale = 0.93f, haptic = false)
        binding.btnFavorite.setOnClickListener { toggleCurrentFavorite() }
        binding.btnLoopMode.applyTactilePress()
        binding.btnLoopMode.setOnClickListener { playbackService?.toggleRepeatOne() }
        binding.btnSpeed.applyTactilePress()
        binding.btnSpeed.setOnClickListener { cycleSpeed() }
        binding.btnPlaylistDrawer.applyTactilePress()
        binding.btnPlaylistDrawer.setOnClickListener { showPlaylistBottomSheet() }

        binding.seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    binding.tvCurrentTime.text = formatDurationMs(progress.toLong())
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                userDragging = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                userDragging = false
                seekBar?.let { playbackService?.seekTo(it.progress.toLong()) }
            }
        })

        bindService(
            Intent(this, StoryPlaybackService::class.java),
            connection,
            Context.BIND_AUTO_CREATE
        )
    }

    override fun finish() {
        super.finish()
        MotionKit.applyPlayerCloseTransition(this)
    }

    override fun onDestroy() {
        if (bound) {
            playbackService?.removeListener(this)
            unbindService(connection)
            bound = false
        }
        super.onDestroy()
    }

    private fun render() {
        val svc = playbackService ?: return
        val track = svc.currentTrack

        val albumName = track?.albumName ?: ""
        val cleanAlbumName = if (albumName.isNotEmpty()) {
            StoryRepository.cleanAlbumDisplayName(albumName)
        } else {
            getString(R.string.app_name)
        }
        val cachedAlbum = StoryRepository.findCachedAlbum(track?.albumPath)
        val isFavorites = track?.albumPath == StoryRepository.FAVORITES_ALBUM_PATH
        val palette = ClothBookStyle.forAlbumName(albumName.ifEmpty { cleanAlbumName }, isFavorites)
        val inkColor = ContextCompat.getColor(this, palette.inkColorRes)

        binding.tvPlayerAlbum.text = cleanAlbumName
        binding.tvPlayerTitle.text = track?.title ?: "暂未选择故事"
        binding.tvPlayerIndex.text = when {
            svc.playlist.isNotEmpty() && svc.currentIndex >= 0 ->
                "第 ${svc.currentIndex + 1} 集 · 共 ${svc.playlist.size} 集"
            else -> ""
        }

        // 精装典藏大书封（若本地目录含真实封面图则自动优先展示）
        binding.coverCardRoot.background = ClothBookStyle.buildBookDrawable(this, palette, 12f, 26f)
        binding.coverCardRoot.clipToOutline = true
        val realCover = ClothBookStyle.loadLocalCover(cachedAlbum?.coverFilePath, maxDimPx = 680)
        if (realCover != null) {
            binding.ivCoverArt.visibility = View.VISIBLE
            binding.ivCoverArt.setImageBitmap(realCover)
            binding.sleeveClothContent.visibility = View.GONE
            binding.vSleeveInset.visibility = View.GONE
        } else {
            binding.ivCoverArt.visibility = View.GONE
            binding.sleeveClothContent.visibility = View.VISIBLE
            binding.vSleeveInset.visibility = View.VISIBLE
            binding.vSleeveInset.background = ClothBookStyle.buildInsetBorderDrawable(this, palette, 6f, 16f)
            binding.sleeveEmblemBadge.background = ClothBookStyle.buildEmblemBadgeDrawable(this)
            binding.ivSleeveEmblem.setImageResource(palette.emblemRes)
            binding.ivSleeveEmblem.setColorFilter(ContextCompat.getColor(this, palette.emblemTintRes))
            binding.tvSleeveNo.text = if (svc.currentIndex >= 0) {
                String.format("NO. %03d", svc.currentIndex + 1)
            } else {
                ""
            }
            binding.tvSleeveNo.setTextColor(ColorUtils.setAlphaComponent(inkColor, 195))
            binding.tvSleeveTitle.text = cleanAlbumName
            binding.tvSleeveTitle.setTextColor(inkColor)
            binding.vSleeveRule.setBackgroundColor(ColorUtils.setAlphaComponent(inkColor, 78))
            binding.tvSleeveSub.setTextColor(ColorUtils.setAlphaComponent(inkColor, 195))
        }

        // 顶部柔和离线缓存/加载状态
        when {
            svc.isBuffering -> {
                binding.tvCacheStatus.text = getString(R.string.player_loading_cloud)
                binding.vCacheDot.setBackgroundResource(R.drawable.bg_dot_amber)
            }
            track == null || track.sourceType == SourceType.LOCAL -> {
                binding.tvCacheStatus.text = getString(R.string.player_local_audio)
                binding.vCacheDot.setBackgroundResource(R.drawable.bg_dot_cloud)
            }
            StoryBoxApp.instance.isTrackCached(track) -> {
                binding.tvCacheStatus.text = getString(R.string.player_cached_offline)
                binding.vCacheDot.setBackgroundResource(R.drawable.bg_dot_cloud)
            }
            else -> {
                binding.tvCacheStatus.text = getString(R.string.player_cloud_streaming)
                binding.vCacheDot.setBackgroundResource(R.drawable.bg_dot_cloud)
            }
        }

        // 切集方向微滑动效（只在真实切歌时触发，支持快速连点打断）
        val newTrackPath = track?.filePath
        if (hasRenderedOnce && newTrackPath != null && newTrackPath != lastRenderedTrackPath) {
            val dir = if (pendingSwapDirection != 0) pendingSwapDirection else 1
            MotionKit.animateTrackDirectionalSwap(binding.coverCardRoot, binding.tvPlayerTitle, dir)
            pendingSwapDirection = 0
        }
        lastRenderedTrackPath = newTrackPath

        // 精装书封巧思：播放中托起，暂停时温柔落回桌面
        MotionKit.updateBookPlayingDepth(binding.coverCardRoot, svc.isPlaying, animate = hasRenderedOnce)

        MotionKit.animatePlayPauseIconChange(
            binding.btnPlayPause,
            if (svc.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        )
        binding.btnPlayPause.contentDescription = getString(if (svc.isPlaying) R.string.cd_pause else R.string.cd_play)
        hasRenderedOnce = true

        val dur = svc.durationMs.coerceAtLeast(0L)
        val pos = svc.positionMs.coerceIn(0L, dur.coerceAtLeast(1L))
        if (!userDragging) {
            binding.seekBar.max = dur.toInt().coerceAtLeast(1)
            binding.seekBar.progress = pos.toInt()
            binding.tvCurrentTime.text = formatDurationMs(pos)
        }
        binding.tvTotalTime.text = formatDurationMs(dur)

        // 睡眠定时（激活态用月光金高亮）
        val timerActive = svc.sleepTimerMode != SleepTimerMode.OFF
        binding.tvPlayerTimerPill.text = when (svc.sleepTimerMode) {
            SleepTimerMode.OFF -> getString(R.string.player_timer_off)
            SleepTimerMode.END_OF_TRACK -> getString(R.string.player_timer_end_track)
            else -> formatDurationMs(svc.sleepTimerRemainingSec * 1000L)
        }
        binding.ivTimerIcon.setColorFilter(
            ContextCompat.getColor(this, if (timerActive) R.color.accent_amber else R.color.ink_secondary)
        )
        binding.tvPlayerTimerPill.setTextColor(
            ContextCompat.getColor(this, if (timerActive) R.color.accent_amber_ink else R.color.ink_secondary)
        )
        binding.tvPlayerTimerPill.setTypeface(
            null,
            if (timerActive) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL
        )

        // 标题行右侧红心收藏状态
        val isFav = track != null && prefs.isFavoriteTrack(track.filePath)
        binding.btnFavorite.setBackgroundResource(
            if (isFav) R.drawable.bg_circle_heart_soft else R.drawable.bg_circle_paper_deep
        )
        binding.ivFavoriteIcon.setImageResource(
            if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
        )
        binding.ivFavoriteIcon.setColorFilter(
            ContextCompat.getColor(this, if (isFav) R.color.accent_danger else R.color.ink_secondary)
        )

        // 连播 / 单集循环
        val loopActive = prefs.repeatOne
        val repeatColor = ContextCompat.getColor(
            this,
            if (loopActive) R.color.accent_primary else R.color.ink_secondary
        )
        binding.tvLoopMode.text = getString(
            if (loopActive) R.string.player_loop_one else R.string.player_loop_auto
        )
        binding.tvLoopMode.setTextColor(repeatColor)
        binding.tvLoopMode.setTypeface(
            null,
            if (loopActive) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL
        )
        binding.ivLoopIcon.setColorFilter(repeatColor)

        // 倍速
        binding.tvSpeed.text = getString(R.string.player_speed_fmt, prefs.playbackSpeed.toString())
    }

    private fun toggleCurrentFavorite() {
        val track = playbackService?.currentTrack ?: return
        val nowFav = prefs.toggleFavoriteTrack(track.filePath)
        MotionKit.animateHeartToggle(binding.ivFavoriteIcon, nowFav)
        render()
        com.google.android.material.snackbar.Snackbar.make(
            binding.playerRoot,
            if (nowFav) "已加入「宝贝最爱」" else "已从「宝贝最爱」移除",
            com.google.android.material.snackbar.Snackbar.LENGTH_SHORT
        ).show()
    }

    private fun showSleepTimerDialog() {
        val modes = SleepTimerMode.values()
        val labels = modes.map { it.label }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("睡眠定时关闭")
            .setItems(labels) { _, which ->
                playbackService?.setSleepTimer(modes[which])
            }
            .show()
    }

    private fun showPlaylistBottomSheet() {
        val svc = playbackService ?: return
        val tracks = svc.playlist
        if (tracks.isEmpty()) return

        val dialog = BottomSheetDialog(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(context, R.color.surface_container))
            setPadding(dp(20), dp(18), dp(20), dp(24))
        }
        val baseBottom = dp(24)
        ViewCompat.setOnApplyWindowInsetsListener(container) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.updatePadding(bottom = baseBottom + nav.bottom)
            insets
        }
        val header = TextView(this).apply {
            text = "${svc.currentTrack?.albumName ?: "剧集目录"} · 共 ${tracks.size} 集"
            setTextAppearance(R.style.TextAppearance_CloudEar_TitleMedium)
            setPadding(0, 0, 0, dp(12))
        }
        val rv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(context)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(360)
            )
            adapter = QueueAdapter(tracks, svc.currentIndex) { idx ->
                svc.playPlaylist(tracks, idx, resumeSavedPos = false)
                dialog.dismiss()
            }
            scrollToPosition(svc.currentIndex.coerceAtLeast(0))
        }
        container.addView(header)
        container.addView(rv)
        dialog.setContentView(container)
        dialog.show()
    }

    private fun cycleSpeed() {
        val speeds = listOf(0.8f, 1.0f, 1.2f, 1.5f)
        val curIdx = speeds.indexOfFirst { kotlin.math.abs(it - prefs.playbackSpeed) < 0.05f }
        val next = speeds[(curIdx + 1) % speeds.size]
        playbackService?.setSpeed(next)
    }

    override fun onStateChanged() {
        runOnUiThread { render() }
    }

    override fun onRestRequired(reason: String) {
        runOnUiThread { finish() }
    }

    private class QueueAdapter(
        private val items: List<StoryTrack>,
        private val activeIndex: Int,
        private val onPick: (Int) -> Unit
    ) : RecyclerView.Adapter<QueueAdapter.VH>() {

        inner class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val tv = TextView(ctx).apply {
                minHeight = ctx.dp(48)
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(10))
                setTextAppearance(R.style.TextAppearance_CloudEar_BodyLarge)
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
                )
            }
            return VH(tv)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val track = items[position]
            val ctx = holder.itemView.context
            val isActive = position == activeIndex
            holder.tv.text = "${position + 1}.  ${track.title}"
            if (isActive) {
                holder.tv.setBackgroundResource(R.drawable.bg_playing_row)
                holder.tv.setTextColor(ContextCompat.getColor(ctx, R.color.accent_primary))
                holder.tv.setTypeface(null, android.graphics.Typeface.BOLD)
            } else {
                holder.tv.background = null
                holder.tv.setTextColor(ContextCompat.getColor(ctx, R.color.ink_primary))
                holder.tv.setTypeface(null, android.graphics.Typeface.NORMAL)
            }
            holder.tv.setOnClickListener { onPick(position) }
        }
    }
}
