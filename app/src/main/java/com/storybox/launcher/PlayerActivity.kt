package com.storybox.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.widget.SeekBar
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.storybox.launcher.databinding.ActivityPlayerBinding
import com.storybox.launcher.model.SleepTimerMode
import com.storybox.launcher.service.StoryPlaybackService

class PlayerActivity : AppCompatActivity(), StoryPlaybackService.Listener {

    private lateinit var binding: ActivityPlayerBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private var playbackService: StoryPlaybackService? = null
    private var bound = false
    private var userDragging = false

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

        binding.btnPlayerBack.setOnClickListener { finish() }
        binding.btnPlayPause.setOnClickListener { playbackService?.togglePlayPause() }
        binding.btnPrev.setOnClickListener { playbackService?.playPrevious() }
        binding.btnNext.setOnClickListener { playbackService?.playNext() }
        binding.btnRewind15.setOnClickListener { playbackService?.seekBy(-15_000L) }
        binding.btnForward15.setOnClickListener { playbackService?.seekBy(15_000L) }

        binding.tvPlayerTimerPill.setOnClickListener { showSleepTimerDialog() }
        binding.btnSleepTimer.setOnClickListener { showSleepTimerDialog() }
        binding.btnLoopMode.setOnClickListener { playbackService?.toggleRepeatOne() }
        binding.btnSpeed.setOnClickListener { cycleSpeed() }

        binding.seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    binding.tvCurrentTime.text = formatTime(progress.toLong())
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

        binding.tvPlayerAlbum.text = track?.albumName ?: "小云朵故事机"
        binding.tvPlayerTitle.text = track?.title ?: "暂未选择故事"
        binding.tvPlayerIndex.text = when {
            svc.isBuffering -> "☁️ 正在加载云端故事..."
            svc.playlist.isNotEmpty() && svc.currentIndex >= 0 ->
                "第 ${svc.currentIndex + 1} 集 / 共 ${svc.playlist.size} 集"
            else -> ""
        }
        binding.tvCoverEmoji.text = pickEmoji(track?.albumName ?: "")
        binding.btnPlayPause.text = if (svc.isPlaying) "❚❚" else "▶"

        val dur = svc.durationMs.coerceAtLeast(0L)
        val pos = svc.positionMs.coerceIn(0L, dur.coerceAtLeast(1L))
        if (!userDragging) {
            binding.seekBar.max = dur.toInt().coerceAtLeast(1)
            binding.seekBar.progress = pos.toInt()
            binding.tvCurrentTime.text = formatTime(pos)
        }
        binding.tvTotalTime.text = formatTime(dur)

        // 睡眠定时状态
        val timerText = when (svc.sleepTimerMode) {
            SleepTimerMode.OFF -> "⏰ 定时"
            SleepTimerMode.END_OF_TRACK -> "⏰ 播完停"
            else -> "⏰ ${formatTime(svc.sleepTimerRemainingSec * 1000L)}"
        }
        binding.tvPlayerTimerPill.text = timerText
        binding.btnSleepTimer.text = if (svc.sleepTimerMode == SleepTimerMode.OFF) {
            "⏰ 定时关闭"
        } else {
            timerText
        }

        // 连播 / 单集循环
        binding.btnLoopMode.text = if (prefs.repeatOne) "🔂 单集循环" else "🔁 自动连播"

        // 倍速
        binding.btnSpeed.text = "⚡ ${prefs.playbackSpeed}x"
    }

    private fun showSleepTimerDialog() {
        val modes = SleepTimerMode.values()
        val labels = modes.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("⏰ 睡眠定时关闭")
            .setItems(labels) { _, which ->
                playbackService?.setSleepTimer(modes[which])
            }
            .show()
    }

    private fun cycleSpeed() {
        val speeds = listOf(0.8f, 1.0f, 1.2f, 1.5f)
        val curIdx = speeds.indexOfFirst { kotlin.math.abs(it - prefs.playbackSpeed) < 0.05f }
        val next = speeds[(curIdx + 1) % speeds.size]
        playbackService?.setSpeed(next)
    }

    private fun pickEmoji(name: String): String = when {
        name.contains("西游") -> "🐵"
        name.contains("睡前") || name.contains("晚安") -> "🌙"
        name.contains("童话") -> "🏰"
        name.contains("儿歌") -> "🎵"
        name.contains("成语") -> "📜"
        else -> "📖"
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format("%02d:%02d", min, sec)
    }

    override fun onStateChanged() {
        runOnUiThread { render() }
    }

    override fun onRestRequired(reason: String) {
        runOnUiThread { finish() }
    }
}
