package com.storybox.launcher

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Typeface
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
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.databinding.ActivityMainBinding
import com.storybox.launcher.databinding.ItemAlbumCardBinding
import com.storybox.launcher.databinding.ItemTrackRowBinding
import com.storybox.launcher.model.StoryAlbum
import com.storybox.launcher.model.StoryTrack
import com.storybox.launcher.service.StoryPlaybackService
import com.storybox.launcher.ui.ClothBookBinder
import com.storybox.launcher.ui.MotionKit
import com.storybox.launcher.ui.UiHelpers
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.formatDurationMs
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge
import kotlinx.coroutines.launch
import java.util.Calendar

class MainActivity : AppCompatActivity(), StoryPlaybackService.Listener {

    companion object {
        private const val TAB_SHELF = 0
        private const val TAB_FAVORITES = 1
        private const val STATE_SELECTED_TAB = "state_selected_tab"
    }

    private lateinit var binding: ActivityMainBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private var albums: List<StoryAlbum> = emptyList()
    private var favoriteTracks: List<StoryTrack> = emptyList()
    private var selectedTab: Int = TAB_SHELF
    private lateinit var albumAdapter: AlbumAdapter
    private lateinit var favoritesAdapter: FavoritesAdapter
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

        selectedTab = savedInstanceState?.getInt(STATE_SELECTED_TAB, TAB_SHELF) ?: TAB_SHELF

        // 顶部状态栏给 mainContent，底部系统导航栏安全区直接交给全宽 bottomNavBar
        setupEdgeToEdge(binding.homeRoot, binding.mainContent, binding.bottomNavBar)
        val restInitTop = binding.restOverlay.paddingTop
        val restInitBottom = binding.restOverlay.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.restOverlay) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = restInitTop + bars.top, bottom = restInitBottom + bars.bottom)
            insets
        }

        // 儿童桌面首页拦截返回：在「宝贝最爱」Tab 按返回先平滑切回故事架，在故事架保持留在桌面
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (selectedTab != TAB_SHELF) {
                    switchTab(TAB_SHELF, animate = true)
                }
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

        // 「宝贝最爱」单集收藏列表
        binding.rvFavorites.layoutManager = LinearLayoutManager(this)
        favoritesAdapter = FavoritesAdapter(
            onPlayClick = { idx -> playFavoritesAt(idx) },
            onUnfavoriteClick = { track, iconView -> handleRemoveFavorite(track, iconView) }
        )
        binding.rvFavorites.adapter = favoritesAdapter

        binding.btnFavPlayAll.applyTactilePress()
        binding.btnFavPlayAll.setOnClickListener {
            if (favoriteTracks.isEmpty()) return@setOnClickListener
            val lastPath = prefs.getAlbumLastTrack(StoryRepository.FAVORITES_ALBUM_PATH)
            val startIdx = favoriteTracks.indexOfFirst { it.filePath == lastPath }.coerceAtLeast(0)
            playFavoritesAt(startIdx)
        }

        binding.btnGoToShelf.applyTactilePress()
        binding.btnGoToShelf.setOnClickListener {
            switchTab(TAB_SHELF, animate = true)
        }

        // 底部全宽大按键导航栏
        binding.tabShelf.setOnClickListener {
            switchTab(TAB_SHELF, animate = true)
        }
        binding.tabFavorites.setOnClickListener {
            switchTab(TAB_FAVORITES, animate = true)
        }
        applyTabState(animate = false)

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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SELECTED_TAB, selectedTab)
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

    private fun switchTab(tab: Int, animate: Boolean) {
        if (selectedTab == tab) return
        selectedTab = tab
        applyTabState(animate)
    }

    private fun applyTabState(animate: Boolean) {
        val isShelf = selectedTab == TAB_SHELF
        val reduced = !animate || UiHelpers.isReduceMotionEnabled(this)

        val showView: View = if (isShelf) binding.shelfTabContainer else binding.favoritesTabContainer
        val hideView: View = if (isShelf) binding.favoritesTabContainer else binding.shelfTabContainer
        hideView.animate().cancel()
        hideView.visibility = View.GONE
        showView.animate().cancel()
        showView.visibility = View.VISIBLE
        if (reduced) {
            showView.alpha = 1f
        } else {
            showView.alpha = 0f
            showView.animate()
                .alpha(1f)
                .setDuration(180L)
                .setInterpolator(MotionKit.EASE_OUT)
                .start()
        }

        val shelfActiveColor = ContextCompat.getColor(this, R.color.cloth_indigo_ink)
        val favIconActiveColor = ContextCompat.getColor(this, R.color.accent_danger)
        val favLabelActiveColor = ContextCompat.getColor(this, R.color.cloth_rose_ink)
        val inactiveColor = ContextCompat.getColor(this, R.color.ink_secondary)

        if (isShelf) {
            binding.tabShelfPill.setBackgroundResource(R.drawable.bg_nav_pill_shelf)
            binding.ivTabShelf.setImageResource(R.drawable.ic_nav_shelf_filled)
            binding.ivTabShelf.setColorFilter(shelfActiveColor)
            binding.tvTabShelf.setTextColor(shelfActiveColor)
            binding.tvTabShelf.setTypeface(null, Typeface.BOLD)

            binding.tabFavoritesPill.background = null
            binding.ivTabFavorites.setImageResource(R.drawable.ic_heart_outline)
            binding.ivTabFavorites.setColorFilter(inactiveColor)
            binding.tvTabFavorites.setTextColor(inactiveColor)
            binding.tvTabFavorites.setTypeface(null, Typeface.NORMAL)

            if (!reduced) animateNavPillPop(binding.tabShelfPill)
        } else {
            binding.tabShelfPill.background = null
            binding.ivTabShelf.setImageResource(R.drawable.ic_nav_shelf_outline)
            binding.ivTabShelf.setColorFilter(inactiveColor)
            binding.tvTabShelf.setTextColor(inactiveColor)
            binding.tvTabShelf.setTypeface(null, Typeface.NORMAL)

            binding.tabFavoritesPill.setBackgroundResource(R.drawable.bg_nav_pill_fav)
            binding.ivTabFavorites.setImageResource(R.drawable.ic_heart_filled)
            binding.ivTabFavorites.setColorFilter(favIconActiveColor)
            binding.tvTabFavorites.setTextColor(favLabelActiveColor)
            binding.tvTabFavorites.setTypeface(null, Typeface.BOLD)

            if (!reduced) animateNavPillPop(binding.tabFavoritesPill)
        }
    }

    private fun animateNavPillPop(pill: View) {
        pill.animate().cancel()
        pill.scaleX = 0.84f
        pill.scaleY = 0.92f
        pill.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(MotionKit.DUR_SNAP)
            .setInterpolator(MotionKit.SPRING_SNAP)
            .start()
    }

    private fun showParentLockTooltip() {
        val tip = binding.tvParentLockTooltip
        tip.removeCallbacks(hideTooltipRunnable)
        tip.animate().cancel()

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
                if (!hasPlayedEntrance && selectedTab == TAB_SHELF) {
                    hasPlayedEntrance = true
                    if (binding.continueCard.visibility == View.VISIBLE) {
                        MotionKit.enterHeroOnce(binding.continueCard, binding.rvAlbums)
                    } else {
                        MotionKit.enterHeroOnce(binding.rvAlbums)
                    }
                }
            }
            renderFavoritesTab()
        }
    }

    private fun renderFavoritesTab() {
        val favAlbum = StoryRepository.getCachedFavoritesAlbum()
        favoriteTracks = favAlbum?.tracks ?: emptyList()
        if (favoriteTracks.isEmpty()) {
            binding.favoritesContentGroup.visibility = View.GONE
            binding.favoritesEmptyContainer.visibility = View.VISIBLE
        } else {
            binding.favoritesEmptyContainer.visibility = View.GONE
            binding.favoritesContentGroup.visibility = View.VISIBLE
            binding.tvFavSubtitle.text = "共 ${favoriteTracks.size} 个故事 · 自动连播"
            favoritesAdapter.submitList(favoriteTracks)
            val svc = playbackService
            favoritesAdapter.updatePlaybackState(
                svc?.currentTrack?.filePath,
                svc?.isPlaying == true
            )
        }
    }

    private fun playFavoritesAt(index: Int) {
        if (favoriteTracks.isEmpty()) return
        val safeIdx = index.coerceIn(0, favoriteTracks.lastIndex)
        playbackService?.playPlaylist(favoriteTracks, safeIdx, resumeSavedPos = true)
        startActivity(Intent(this, PlayerActivity::class.java))
        MotionKit.applyPlayerOpenTransition(this)
    }

    private fun handleRemoveFavorite(track: StoryTrack, iconView: View) {
        prefs.setFavoriteTrack(track.filePath, false)
        MotionKit.animateHeartToggle(iconView, favorited = false)
        StoryRepository.rebuildFavoritesFromCache(prefs)
        renderFavoritesTab()

        Snackbar.make(binding.homeRoot, "已从「宝贝最爱」移除", Snackbar.LENGTH_LONG)
            .setAnchorView(binding.bottomNavBar)
            .setAction(R.string.action_undo) {
                prefs.setFavoriteTrack(track.filePath, true)
                StoryRepository.rebuildFavoritesFromCache(prefs)
                renderFavoritesTab()
            }
            .show()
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
        favoritesAdapter.updatePlaybackState(activeTrack?.filePath, svc?.isPlaying == true)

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
                    Snackbar.make(binding.homeRoot, "密码不正确", Snackbar.LENGTH_SHORT)
                        .setAnchorView(binding.bottomNavBar)
                        .show()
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

    private inner class FavoritesAdapter(
        private val onPlayClick: (Int) -> Unit,
        private val onUnfavoriteClick: (StoryTrack, View) -> Unit
    ) : RecyclerView.Adapter<FavoritesAdapter.VH>() {

        private var items: List<StoryTrack> = emptyList()
        private var currentTrackPath: String? = null
        private var isPlaying: Boolean = false

        fun submitList(newItems: List<StoryTrack>) {
            items = newItems
            notifyDataSetChanged()
        }

        fun updatePlaybackState(path: String?, playing: Boolean) {
            if (currentTrackPath == path && isPlaying == playing) return
            currentTrackPath = path
            isPlaying = playing
            notifyDataSetChanged()
        }

        inner class VH(val b: ItemTrackRowBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemTrackRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val track = items[position]
            val b = holder.b
            val ctx = b.root.context
            val isCurrent = track.filePath == currentTrackPath
            val isCompleted = prefs.isTrackCompleted(track.filePath)
            val savedPos = prefs.getTrackPosition(track.filePath)
            val cleanAlbum = StoryRepository.cleanAlbumDisplayName(track.albumName)

            b.tvTrackTitle.text = track.title
            b.trackDivider.visibility = if (position == items.lastIndex || isCurrent) View.INVISIBLE else View.VISIBLE

            if (isCurrent) {
                b.trackRowRoot.setBackgroundResource(R.drawable.bg_playing_row)
                b.tvTrackNumber.visibility = View.GONE
                b.ivTrackLeadingIcon.visibility = View.VISIBLE
                b.ivTrackLeadingIcon.setImageResource(if (isPlaying) R.drawable.ic_waveform else R.drawable.ic_pause)
                b.ivTrackLeadingIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.cloth_indigo_ink))
                b.tvTrackTitle.setTextColor(ContextCompat.getColor(ctx, R.color.cloth_indigo_ink))
                b.trackStatusRow.visibility = View.VISIBLE
                b.vTrackPlayingDot.visibility = if (isPlaying) View.VISIBLE else View.GONE
                val stateText = ctx.getString(if (isPlaying) R.string.track_playing else R.string.track_paused)
                b.tvTrackStatus.text = if (cleanAlbum.isNotEmpty()) "$stateText · $cleanAlbum" else stateText
                b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
            } else {
                b.trackRowRoot.background = null
                b.tvTrackNumber.visibility = View.VISIBLE
                b.ivTrackLeadingIcon.visibility = View.GONE
                b.tvTrackNumber.text = String.format("%02d", position + 1)
                b.tvTrackTitle.setTextColor(ContextCompat.getColor(ctx, R.color.ink_primary))
                b.vTrackPlayingDot.visibility = View.GONE

                val statusSuffix = when {
                    isCompleted -> ctx.getString(R.string.track_done)
                    savedPos > 5000L -> ctx.getString(R.string.track_last_pos_fmt, formatDurationMs(savedPos))
                    else -> null
                }
                val subText = listOfNotNull(cleanAlbum.takeIf { it.isNotEmpty() }, statusSuffix).joinToString(" · ")
                if (subText.isNotEmpty()) {
                    b.trackStatusRow.visibility = View.VISIBLE
                    b.tvTrackStatus.text = subText
                    b.tvTrackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary))
                } else {
                    b.trackStatusRow.visibility = View.GONE
                }
            }

            b.btnTrackFavorite.setImageResource(R.drawable.ic_heart_filled)
            b.btnTrackFavorite.setColorFilter(ContextCompat.getColor(ctx, R.color.accent_danger))
            b.btnTrackFavorite.setOnClickListener {
                onUnfavoriteClick(track, b.btnTrackFavorite)
            }

            b.trackRowRoot.applyTactilePress(pressedScale = 0.985f)
            b.trackRowRoot.setOnClickListener {
                onPlayClick(position)
            }
        }
    }
}
