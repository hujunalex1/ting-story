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
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.databinding.ActivityAlbumBinding
import com.storybox.launcher.databinding.ItemTrackRowBinding
import com.storybox.launcher.model.StoryAlbum
import com.storybox.launcher.model.StoryTrack
import com.storybox.launcher.service.StoryPlaybackService

class AlbumActivity : AppCompatActivity(), StoryPlaybackService.Listener {

    private lateinit var binding: ActivityAlbumBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private var album: StoryAlbum? = null
    private var playbackService: StoryPlaybackService? = null
    private var bound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as StoryPlaybackService.LocalBinder
            playbackService = binder.getService().also { it.addListener(this@AlbumActivity) }
            bound = true
            refreshList()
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

        binding.btnBack.setOnClickListener { finish() }
        binding.rvTracks.layoutManager = LinearLayoutManager(this)

        val albumPath = intent.getStringExtra("album_path")
        album = StoryRepository.scanAlbums(prefs, StoryBoxApp.instance.cloudStore)
            .firstOrNull { it.dirPath == albumPath }

        album?.let { a ->
            binding.tvHeaderEmoji.text = a.emoji
            binding.tvHeaderTitle.text = a.name
            binding.tvHeaderSub.text = "共 ${a.tracks.size} 集 · 自动连播"
            val headerBg = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(a.cardColorStart, a.cardColorEnd)
            )
            binding.albumHeader.background = headerBg

            binding.btnPlayResumeAlbum.setOnClickListener {
                val lastPath = prefs.getAlbumLastTrack(a.dirPath)
                val idx = a.tracks.indexOfFirst { it.filePath == lastPath }.coerceAtLeast(0)
                playIndex(a, idx, resume = true)
            }
        }

        bindService(
            Intent(this, StoryPlaybackService::class.java),
            connection,
            Context.BIND_AUTO_CREATE
        )
        refreshList()
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    override fun onDestroy() {
        if (bound) {
            playbackService?.removeListener(this)
            unbindService(connection)
            bound = false
        }
        super.onDestroy()
    }

    private fun playIndex(a: StoryAlbum, index: Int, resume: Boolean) {
        playbackService?.playPlaylist(a.tracks, index, resumeSavedPos = resume)
        startActivity(Intent(this, PlayerActivity::class.java))
    }

    private fun refreshList() {
        val a = album ?: return
        val currentPath = playbackService?.currentTrack?.filePath
        val isPlaying = playbackService?.isPlaying == true
        binding.rvTracks.adapter = TrackAdapter(a.tracks, currentPath, isPlaying) { idx ->
            playIndex(a, idx, resume = true)
        }
    }

    override fun onStateChanged() {
        runOnUiThread { refreshList() }
    }

    override fun onRestRequired(reason: String) {
        runOnUiThread { finish() }
    }

    private inner class TrackAdapter(
        private val items: List<StoryTrack>,
        private val currentPath: String?,
        private val isPlaying: Boolean,
        private val onClick: (Int) -> Unit
    ) : RecyclerView.Adapter<TrackAdapter.VH>() {

        inner class VH(val b: ItemTrackRowBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemTrackRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val track = items[position]
            val isCurrent = track.filePath == currentPath
            val isDone = prefs.isTrackCompleted(track.filePath)
            val savedPos = prefs.getTrackPosition(track.filePath)

            holder.b.tvTrackTitle.text = track.title
            holder.b.tvTrackBadge.text = if (isDone && !isCurrent) "✓" else "${position + 1}"

            if (isCurrent) {
                holder.b.trackRowRoot.setBackgroundResource(R.drawable.bg_pill_warm)
                holder.b.tvTrackTitle.setTextColor(Color.parseColor("#E66B2B"))
                holder.b.tvTrackPlayIcon.text = if (isPlaying) "🔊" else "⏸"
                holder.b.tvTrackStatus.visibility = View.VISIBLE
                holder.b.tvTrackStatus.text = if (isPlaying) "正在播放" else "已暂停"
            } else {
                holder.b.trackRowRoot.setBackgroundResource(R.drawable.bg_card_white)
                holder.b.tvTrackTitle.setTextColor(Color.parseColor("#3D2C2E"))
                holder.b.tvTrackPlayIcon.text = "▶"
                if (isDone) {
                    holder.b.tvTrackStatus.visibility = View.VISIBLE
                    holder.b.tvTrackStatus.text = "已听完"
                } else if (savedPos > 5000) {
                    holder.b.tvTrackStatus.visibility = View.VISIBLE
                    holder.b.tvTrackStatus.text = "上次听到 ${formatTime(savedPos)}"
                } else {
                    holder.b.tvTrackStatus.visibility = View.GONE
                }
            }

            holder.itemView.setOnClickListener { onClick(position) }
        }
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format("%02d:%02d", min, sec)
    }
}
