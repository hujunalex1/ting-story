package com.storybox.launcher

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.databinding.ActivityMainBinding
import com.storybox.launcher.databinding.ItemAlbumCardBinding
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.model.StoryAlbum
import com.storybox.launcher.service.StoryPlaybackService
import com.storybox.launcher.ui.ClothBookBinder
import com.storybox.launcher.ui.MotionKit
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.formatDurationMs
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge
import kotlinx.coroutines.launch
import java.util.Calendar

class MainActivity : AppCompatActivity(), StoryPlaybackService.Listener {

    private lateinit var binding: ActivityMainBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private var albums: List<StoryAlbum> = emptyList()
    private lateinit var albumAdapter: AlbumAdapter
    private var playbackService: StoryPlaybackService? = null
    private var bound = false
    private var hasPlayedEntrance = false
    private val hideTooltipRunnable = Runnable {
        MotionKit.hideTooltipFast(binding.tvParentLockTooltip)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as StoryPlaybackService.LocalBinder
            playbackService = binder.getService().also { it.addListener(this@MainActivity) }
            bound = true
            refreshUi()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            playbackService = null
            bound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(binding.homeRoot, binding.mainContent, binding.rvAlbums)
        val restInitTop = binding.restOverlay.paddingTop
        val restInitBottom = binding.restOverlay.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.restOverlay) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = restInitTop + bars.top, bottom = restInitBottom + bars.bottom)
            insets
        }

        // 儿童桌面首页通过 OnBackPressedDispatcher 拦截返回，兼容 Android 13+ 预测性返回
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // 保持留在儿童故事机首页
            }
        })

        // 根据屏幕宽度自适应列数（手机 2 列 / 平板 3~4 列）
        val screenWidthDp = resources.configuration.screenWidthDp
        val spanCount = when {
            screenWidthDp >= 840 -> 4
            screenWidthDp >= 600 -> 3
            else -> 2
        }
        binding.rvAlbums.layoutManager = GridLayoutManager(this, spanCount)
        albumAdapter = AlbumAdapter { album ->
            val targetCls = if (album.isCollection) CollectionActivity::class.java else AlbumActivity::class.java
            val intent = Intent(this, targetCls).apply {
                putExtra("album_path", album.dirPath)
                putExtra("album_name", album.name)
            }
            startActivity(intent)
            MotionKit.applyForwardTransition(this)
        }
        binding.rvAlbums.adapter = albumAdapter

        binding.btnParentLock.applyTactilePress()
        binding.btnParentLock.setOnClickListener {
            showParentLockTooltip()
        }
        binding.btnParentLock.setOnLongClickListener {
            hideParentLockTooltipImmediate()
            showParentPinDialog()
            true
        }
        binding.btnRestParentUnlock.applyTactilePress()
        binding.btnRestParentUnlock.setOnClickListener {
            Snackbar.make(binding.restOverlay, R.string.parent_lock_tip, Snackbar.LENGTH_SHORT).show()
        }
        binding.btnRestParentUnlock.setOnLongClickListener {
            showParentPinDialog()
            true
        }

        binding.continueCard.applyTactilePress()
        binding.continueCard.setOnClickListener { openOrResumeLastTrack() }
        binding.btnContinuePlay.applyTactilePress()
        binding.btnContinuePlay.setOnClickListener {
            val svc = playbackService
            if (svc != null && svc.currentTrack != null) {
                svc.togglePlayPause()
            } else {
                openOrResumeLastTrack()
            }
        }

        ensureRuntimePermissions()
        val intent = Intent(this, StoryPlaybackService::class.java)
        startService(intent)
        bindService(intent, connection, Context.BIND_AUTO_CREATE)
    }

    override fun onResume() {
        super.onResume()
        loadAlbumsAsync()
        refreshUi()
    }

    override fun onDestroy() {
        binding.tvParentLockTooltip.removeCallbacks(hideTooltipRunnable)
        if (bound) {
            playbackService?.removeListener(this)
            unbindService(connection)
            bound = false
        }
        super.onDestroy()
    }

    private fun showParentLockTooltip() {
        val tip = binding.tvParentLockTooltip
        tip.removeCallbacks(hideTooltipRunnable)
        tip.animate().cancel()

        // 精准定位在右上角锁图标正下方 8dp 处（自动适应不同状态栏/挖孔高度）
        val lockLoc = IntArray(2)
        val rootLoc = IntArray(2)
        binding.btnParentLock.getLocationInWindow(lockLoc)
        binding.homeRoot.getLocationInWindow(rootLoc)
        val topY = (lockLoc[1] - rootLoc[1]) + binding.btnParentLock.height + dp(8)
        MotionKit.showTooltipFromTopRight(tip, topY.toFloat())
        tip.postDelayed(hideTooltipRunnable, 2200L)
    }

    private fun hideParentLockTooltipImmediate() {
        val tip = binding.tvParentLockTooltip
        tip.removeCallbacks(hideTooltipRunnable)
        tip.animate().cancel()
        tip.visibility = View.GONE
    }

    private fun ensureRuntimePermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 100)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        loadAlbumsAsync()
        refreshUi()
    }

    private fun loadAlbumsAsync() {
        lifecycleScope.launch {
            val scanned = StoryRepository.scanAlbumsAsync(prefs, StoryBoxApp.instance.cloudStore)
            albums = scanned
            if (albums.isEmpty()) {
                binding.rvAlbums.visibility = View.GONE
                binding.shelfHeaderRow.visibility = View.GONE
                binding.emptyStateContainer.visibility = View.VISIBLE
            } else {
                binding.rvAlbums.visibility = View.VISIBLE
                binding.shelfHeaderRow.visibility = View.VISIBLE
                binding.tvShelfCount.text = "${albums.size} 个故事集"
                binding.emptyStateContainer.visibility = View.GONE
                albumAdapter.submitList(albums)
                if (!hasPlayedEntrance) {
                    hasPlayedEntrance = true
                    if (binding.continueCard.visibility == View.VISIBLE) {
                        MotionKit.enterHeroOnce(binding.continueCard, binding.rvAlbums)
                    } else {
                        MotionKit.enterHeroOnce(binding.rvAlbums)
                    }
                }
            }
        }
    }

    private fun refreshUi() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        binding.tvGreeting.text = when (hour) {
            in 5..11 -> getString(R.string.greet_morning)
            in 12..17 -> getString(R.string.greet_afternoon)
            else -> getString(R.string.greet_evening)
        }

        if (!prefs.dailyLimitEnabled || prefs.dailyLimitMinutes <= 0) {
            binding.tvRemainingBadge.text = getString(R.string.free_listen_mode)
        } else {
            val remSec = prefs.getRemainingSecondsToday()
            val remMin = ((remSec + 59) / 60).toInt()
            binding.tvRemainingBadge.text = "还剩 $remMin 分"
        }

        // 继续收听星夜蓝故事机卡片
        val svc = playbackService
        val activeTrack = svc?.currentTrack
        val lastPath = activeTrack?.filePath ?: prefs.lastPlayedTrackPath
        val lastTitle = activeTrack?.title ?: prefs.lastPlayedTrackTitle
        val lastAlbum = activeTrack?.albumName ?: prefs.lastPlayedAlbumName
        val lastAlbumPath = activeTrack?.albumPath ?: prefs.lastPlayedAlbumPath

        if (!lastPath.isNullOrEmpty() && !lastTitle.isNullOrEmpty()) {
            binding.continueCard.visibility = View.VISIBLE
            binding.tvContinueTitle.text = lastTitle
            val playing = svc?.isPlaying == true
            val posMs = if (activeTrack != null) svc.positionMs else prefs.getTrackPosition(lastPath)
            val durMs = if (activeTrack != null && svc.durationMs > 0) svc.durationMs else prefs.getTrackDuration(lastPath)
            val cleanAlbum = lastAlbum?.let { StoryRepository.cleanAlbumDisplayName(it) } ?: "故事集"
            val statePrefix = getString(
                if (playing) R.string.continue_playing_now else R.string.continue_last_listen
            )
            binding.tvContinueLabel.text = "$statePrefix · $cleanAlbum"
            binding.tvContinueAlbum.text = if (durMs > 0) formatDurationMs(posMs) else ""
            binding.progressContinue.progress = if (durMs > 0) ((posMs * 100) / durMs).toInt().coerceIn(0, 100) else 0
            val cachedContinueAlbum = StoryRepository.findCachedAlbum(lastAlbumPath)
            ClothBookBinder.bindMiniThumb(
                container = binding.continueThumbBox,
                imageView = binding.ivContinueEmblem,
                rawAlbumName = lastAlbum ?: cleanAlbum,
                coverFilePath = cachedContinueAlbum?.coverFilePath,
                isFavorites = lastAlbumPath == StoryRepository.FAVORITES_ALBUM_PATH
            )
            MotionKit.animatePlayPauseIconChange(
                binding.btnContinuePlay,
                if (playing) R.drawable.ic_pause else R.drawable.ic_play
            )
            binding.btnContinuePlay.contentDescription = getString(if (playing) R.string.cd_pause else R.string.cd_play)
        } else {
            binding.continueCard.visibility = View.GONE
        }
        albumAdapter.updatePlayingAlbumPath(activeTrack?.albumPath)

        // 休息/超时锁定
        val usedMin = (prefs.todayUsedSeconds / 60).toInt()
        if (prefs.isInBedtimeNow()) {
            binding.tvRestStatPill.text = String.format(
                "晚安时段 · %02d:%02d – %02d:%02d",
                prefs.bedtimeStartHour, prefs.bedtimeStartMinute,
                prefs.bedtimeEndHour, prefs.bedtimeEndMinute
            )
            showRestOverlay(getString(R.string.rest_title_default), getString(R.string.rest_desc_bedtime))
        } else if (prefs.isDailyLimitReached()) {
            binding.tvRestStatPill.text = "今日已收听 $usedMin 分钟"
            showRestOverlay(getString(R.string.rest_title_default), getString(R.string.rest_desc_limit))
        } else {
            binding.restOverlay.visibility = View.GONE
        }
    }

    private fun openOrResumeLastTrack() {
        val svc = playbackService
        if (svc != null && svc.currentTrack != null) {
            startActivity(Intent(this, PlayerActivity::class.java))
            MotionKit.applyPlayerOpenTransition(this)
            return
        }
        val lastAlbumPath = prefs.lastPlayedAlbumPath ?: return
        val lastTrackPath = prefs.lastPlayedTrackPath ?: return
        val album = StoryRepository.findCachedAlbum(lastAlbumPath) ?: return
        val idx = album.tracks.indexOfFirst { it.filePath == lastTrackPath }.coerceAtLeast(0)
        svc?.playPlaylist(album.tracks, idx, resumeSavedPos = true)
        startActivity(Intent(this, PlayerActivity::class.java))
        MotionKit.applyPlayerOpenTransition(this)
    }

    private fun showRestOverlay(title: String, desc: String) {
        binding.tvRestTitle.text = title
        binding.tvRestDesc.text = desc
        binding.restOverlay.visibility = View.VISIBLE
    }

    private fun showParentPinDialog() {
        val padH = dp(24)
        val padV = dp(16)
        val input = EditText(this).apply {
            hint = "请输入家长密码"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setPadding(padH, padV, padH, padV)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("家长验证")
            .setView(input)
            .setPositiveButton("进入") { _, _ ->
                if (input.text.toString() == prefs.parentPin) {
                    startActivity(Intent(this, ParentControlActivity::class.java))
                    MotionKit.applyForwardTransition(this)
                } else {
                    Snackbar.make(binding.homeRoot, "密码不正确", Snackbar.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    override fun onStateChanged() {
        runOnUiThread { refreshUi() }
    }

    override fun onRestRequired(reason: String) {
        runOnUiThread {
            showRestOverlay(getString(R.string.rest_title_default), reason)
        }
    }

    private class AlbumAdapter(
        private val onClick: (StoryAlbum) -> Unit
    ) : RecyclerView.Adapter<AlbumAdapter.VH>() {

        private var items: List<StoryAlbum> = emptyList()
        private var playingAlbumPath: String? = null

        fun submitList(newItems: List<StoryAlbum>) {
            items = newItems
            notifyDataSetChanged()
        }

        fun updatePlayingAlbumPath(activeAlbumPath: String?) {
            if (playingAlbumPath == activeAlbumPath) return
            playingAlbumPath = activeAlbumPath
            notifyDataSetChanged()
        }

        inner class VH(val b: ItemAlbumCardBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemAlbumCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val album = items[position]
            val isPlaying = playingAlbumPath != null && (
                album.dirPath == playingAlbumPath ||
                    album.subAlbums.any { it.dirPath == playingAlbumPath }
                )
            ClothBookBinder.bindCard(holder.b, album, isPlayingBook = isPlaying)
            holder.itemView.applyTactilePress()
            holder.itemView.setOnClickListener { onClick(album) }
        }
    }
}
