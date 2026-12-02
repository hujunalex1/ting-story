package com.storybox.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Color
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
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.storybox.launcher.data.CustomCoverStore
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.databinding.ActivityCollectionBinding
import com.storybox.launcher.databinding.ItemAlbumCardBinding
import com.storybox.launcher.model.StoryAlbum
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

class CollectionActivity : AppCompatActivity(), StoryPlaybackService.Listener {

    private lateinit var binding: ActivityCollectionBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private var collection: StoryAlbum? = null
    private lateinit var bookAdapter: BookAdapter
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
                CustomCoverStore.saveFromGalleryUri(this@CollectionActivity, prefs, targetPath, uri)
            }
            val anchor = if (binding.miniPlayerBar.visibility == View.VISIBLE) binding.miniPlayerBar else null
            if (saved != null) {
                collection?.let { bindCollection(it) }
                syncPlaybackUi()
                StoryNotice.show(binding.collectionRoot, "已更新自定义封面", anchorView = anchor)
            } else {
                StoryNotice.show(binding.collectionRoot, "读取图片失败，请换一张试试", tone = StoryNotice.Tone.ERROR, anchorView = anchor)
            }
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as StoryPlaybackService.LocalBinder
            playbackService = binder.getService().also { it.addListener(this@CollectionActivity) }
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
        binding = ActivityCollectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(binding.collectionRoot, binding.collectionHeader, binding.rvBooks)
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

        val screenWidthDp = resources.configuration.screenWidthDp
        val spanCount = when {
            screenWidthDp >= 840 -> 4
            screenWidthDp >= 600 -> 3
            else -> 2
        }
        binding.rvBooks.layoutManager = GridLayoutManager(this, spanCount)
        bookAdapter = BookAdapter(
            onClick = { book ->
                val intent = Intent(this, AlbumActivity::class.java).apply {
                    putExtra("album_path", book.dirPath)
                    putExtra("album_name", book.name)
                }
                startActivity(intent)
                MotionKit.applyForwardTransition(this)
            },
            onLongClick = { book -> openCoverPicker(book) }
        )
        binding.rvBooks.adapter = bookAdapter

        binding.heroBookRoot.applyTactilePress(pressedScale = 0.96f)
        binding.heroBookRoot.setOnClickListener { collection?.let { openCoverPicker(it) } }
        binding.heroBookRoot.setOnLongClickListener {
            collection?.let { openCoverPicker(it) }
            true
        }

        binding.btnResumeLastBook.applyTactilePress()
        binding.btnFavoriteCollection.applyTactilePress(pressedScale = 0.92f)
        binding.btnFavoriteCollection.setOnClickListener {
            val col = collection ?: return@setOnClickListener
            val nowFav = prefs.toggleFavoriteAlbum(col.dirPath)
            StoryRepository.rebuildFavoritesFromCache(prefs)
            renderFavoriteCollectionButton(nowFav)
            MotionKit.animateHeartToggle(binding.btnFavoriteCollection, nowFav)
            val msg = if (nowFav) "已把这套合集收进「宝贝最爱」" else "已取消收藏这套合集"
            com.storybox.launcher.ui.StoryNotice.show(
                anchorContainer = binding.collectionRoot,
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

        loadCollection()
        bindService(
            Intent(this, StoryPlaybackService::class.java),
            connection,
            Context.BIND_AUTO_CREATE
        )
    }

    override fun onResume() {
        super.onResume()
        loadCollection()
        syncPlaybackUi()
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

    private fun loadCollection() {
        val path = intent.getStringExtra("album_path")
        val cached = StoryRepository.findCachedAlbum(path)
        if (cached != null) {
            bindCollection(cached)
        } else {
            lifecycleScope.launch {
                StoryRepository.scanAlbumsAsync(prefs, StoryBoxApp.instance.cloudStore)
                StoryRepository.findCachedAlbum(path)?.let { bindCollection(it) }
            }
        }
    }

    private fun bindCollection(col: StoryAlbum) {
        collection = col
        val cleanTitle = StoryRepository.cleanAlbumDisplayName(col.name)
        ClothBookBinder.bindHeroCover(
            container = binding.heroBookRoot,
            coverView = binding.ivHeaderArt,
            rawAlbumName = col.name,
            coverFilePath = col.coverFilePath,
            isCollection = true,
            cornerRadiusDp = 16f,
            maxDimPx = 420,
            albumPath = col.dirPath
        )

        binding.tvHeaderTitle.text = cleanTitle
        binding.tvCollectionBadge.text = "${col.sourceType.displayName} · ${col.subAlbums.size} 部合集"
        renderFavoriteCollectionButton(prefs.isFavoriteAlbum(col.dirPath))
        val listenedBooks = col.subAlbums.count { b ->
            b.completedCount > 0 || !prefs.getAlbumLastTrack(b.dirPath).isNullOrEmpty()
        }
        binding.tvHeaderSub.text = if (listenedBooks > 0) {
            "共 ${col.subAlbums.size} 部子专辑 · 已听 $listenedBooks 部"
        } else {
            "共 ${col.subAlbums.size} 部子专辑 · ${col.totalTrackCount} 集"
        }

        // 若该合集下有上次播放过的分册，提供一键续播按钮
        val lastBook = col.subAlbums.firstOrNull { book ->
            val lastTrack = prefs.getAlbumLastTrack(book.dirPath)
            !lastTrack.isNullOrEmpty() && book.tracks.any { it.filePath == lastTrack }
        }
        if (lastBook != null) {
            binding.btnResumeLastBook.visibility = View.VISIBLE
            binding.btnResumeLastBook.text = "继续 · ${StoryRepository.cleanAlbumDisplayName(lastBook.name)}"
            binding.btnResumeLastBook.setOnClickListener {
                val lastTrack = prefs.getAlbumLastTrack(lastBook.dirPath)
                val idx = lastBook.tracks.indexOfFirst { it.filePath == lastTrack }.coerceAtLeast(0)
                playbackService?.playPlaylist(lastBook.tracks, idx, resumeSavedPos = true)
                startActivity(Intent(this, PlayerActivity::class.java))
                MotionKit.applyPlayerOpenTransition(this)
            }
        } else {
            binding.btnResumeLastBook.visibility = View.GONE
        }

        bookAdapter.submitList(col.subAlbums, playbackService?.currentTrack?.albumPath)
        if (!hasPlayedEntrance) {
            hasPlayedEntrance = true
            MotionKit.enterHeroOnce(binding.heroBookRoot, binding.rvBooks)
        }
    }

    private fun renderFavoriteCollectionButton(favorited: Boolean) {
        binding.btnFavoriteCollection.setBackgroundResource(
            if (favorited) R.drawable.bg_circle_heart_soft else R.drawable.bg_circle_paper_deep
        )
        binding.btnFavoriteCollection.setImageResource(
            if (favorited) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
        )
        binding.btnFavoriteCollection.setColorFilter(
            ContextCompat.getColor(
                this,
                if (favorited) R.color.accent_danger else R.color.ink_secondary
            )
        )
    }

    private fun syncPlaybackUi() {
        val svc = playbackService
        val activeTrack = svc?.currentTrack
        val playing = svc?.isPlaying == true
        bookAdapter.updatePlayingAlbumPath(activeTrack?.albumPath)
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
            val posStr = if (svc.durationMs > 0) " · ${formatDurationMs(svc.positionMs)}" else ""
            binding.tvMiniAlbum.text = StoryRepository.cleanAlbumDisplayName(activeTrack.albumName) + posStr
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
                collection?.let { bindCollection(it) }
                syncPlaybackUi()
                StoryNotice.show(binding.collectionRoot, "已更换「$cleanTitle」封面", anchorView = anchor)
            },
            onPickFromGallery = {
                pendingCoverAlbumPath = target.dirPath
                pickCoverLauncher.launch("image/*")
            },
            onResetToAuto = {
                CustomCoverStore.resetToAuto(prefs, target.dirPath)
                collection?.let { bindCollection(it) }
                syncPlaybackUi()
                StoryNotice.show(binding.collectionRoot, "已恢复自动分配封面", anchorView = anchor)
            }
        )
    }

    private class BookAdapter(
        private val onClick: (StoryAlbum) -> Unit,
        private val onLongClick: ((StoryAlbum) -> Unit)? = null
    ) : RecyclerView.Adapter<BookAdapter.VH>() {

        private var items: List<StoryAlbum> = emptyList()
        private var playingAlbumPath: String? = null

        fun submitList(newItems: List<StoryAlbum>, activeAlbumPath: String? = null) {
            items = newItems
            playingAlbumPath = activeAlbumPath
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
            val book = items[position]
            ClothBookBinder.bindCard(
                b = holder.b,
                album = book,
                collectionOrderNumber = position + 1,
                isPlayingBook = book.dirPath == playingAlbumPath
            )
            holder.itemView.applyTactilePress()
            holder.itemView.setOnClickListener { onClick(book) }
            if (onLongClick != null) {
                holder.itemView.setOnLongClickListener {
                    onLongClick.invoke(book)
                    true
                }
            } else {
                holder.itemView.setOnLongClickListener(null)
            }
        }
    }
}
