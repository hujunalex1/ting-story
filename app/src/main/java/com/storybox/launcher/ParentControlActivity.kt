package com.storybox.launcher

import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.cloud.CloudSourcesActivity
import com.storybox.launcher.data.DayBarSummary
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.data.TopAlbumSummary
import com.storybox.launcher.databinding.ActivityParentControlBinding
import com.storybox.launcher.ui.ClothBookBinder
import com.storybox.launcher.ui.MotionKit
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge

class ParentControlActivity : AppCompatActivity() {

    private lateinit var binding: ActivityParentControlBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private val cloudStore by lazy { StoryBoxApp.instance.cloudStore }
    private val listeningStats by lazy { StoryBoxApp.instance.listeningStats }
    private var suppressSwitchCallbacks = false
    private var hasRenderedOnce = false
    private var selectedReportDayIndex = 6
    private val segmentViews = mutableListOf<View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityParentControlBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(binding.parentRoot)
        initUsageSegments()

        binding.btnParentBack.applyTactilePress()
        binding.btnParentBack.setOnClickListener { finish() }
        binding.btnManageCloudSources.setOnClickListener {
            startActivity(Intent(this, CloudSourcesActivity::class.java))
            MotionKit.applyForwardTransition(this)
        }

        // 近 7 天收听小报交互：点击柱子切换单日详情 + 一键清空（支持撤销）
        binding.weeklyChart.onDaySelected = { idx, day ->
            selectedReportDayIndex = idx
            bindSelectedDayDetail(day)
        }
        binding.btnClearWeeklyStats.setOnClickListener {
            val backupJson = listeningStats.exportRawJson()
            listeningStats.clearAll()
            selectedReportDayIndex = 6
            refreshUi()
            com.storybox.launcher.ui.StoryNotice.show(
                anchorContainer = binding.parentRoot,
                message = "近 7 天收听记录已清空",
                duration = Snackbar.LENGTH_LONG,
                actionRes = R.string.action_undo
            ) {
                listeningStats.restoreRawJson(backupJson)
                refreshUi()
            }
        }

        // 1. 每日时长控制
        binding.switchDailyLimit.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.dailyLimitEnabled = isChecked
            refreshUi()
        }
        binding.btnLimit30.applyTactilePress()
        binding.btnLimit60.applyTactilePress()
        binding.btnLimit90.applyTactilePress()
        binding.btnLimit120.applyTactilePress()
        binding.btnLimit30.setOnClickListener { setDailyLimit(30) }
        binding.btnLimit60.setOnClickListener { setDailyLimit(60) }
        binding.btnLimit90.setOnClickListener { setDailyLimit(90) }
        binding.btnLimit120.setOnClickListener { setDailyLimit(120) }

        binding.btnBonus15.applyTactilePress()
        binding.btnBonus15.setOnClickListener {
            prefs.todayBonusMinutes += 15
            com.storybox.launcher.ui.StoryNotice.show(binding.parentRoot, "已临时加时 15 分钟")
            refreshUi()
        }
        binding.btnBonus30.applyTactilePress()
        binding.btnBonus30.setOnClickListener {
            prefs.todayBonusMinutes += 30
            com.storybox.launcher.ui.StoryNotice.show(binding.parentRoot, "已临时加时 30 分钟")
            refreshUi()
        }
        binding.btnResetToday.applyTactilePress()
        binding.btnResetToday.setOnClickListener {
            val prevUsed = prefs.todayUsedSeconds
            val prevBonus = prefs.todayBonusMinutes
            prefs.resetTodayUsage()
            refreshUi()
            com.storybox.launcher.ui.StoryNotice.show(
                anchorContainer = binding.parentRoot,
                message = "今日已听时长已清零",
                duration = Snackbar.LENGTH_LONG,
                actionRes = R.string.action_undo
            ) {
                prefs.todayUsedSeconds = prevUsed
                prefs.todayBonusMinutes = prevBonus
                refreshUi()
            }
        }

        // 2. 夜间禁听时段
        binding.switchBedtime.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.bedtimeEnabled = isChecked
            refreshUi()
        }
        binding.rowBedtime.setOnClickListener { pickBedtimeRange() }

        // 3. 最大音量保护
        binding.switchMaxVolume.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.maxVolumeEnabled = isChecked
            refreshUi()
        }
        binding.seekMaxVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val pct = 30 + progress
                prefs.maxVolumePercent = pct
                binding.tvMaxVolumeLabel.text = "$pct%"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // 4. 修改家长密码与系统设置入口
        binding.btnChangePin.setOnClickListener { showChangePinDialog() }
        binding.btnOpenSystemSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
        binding.btnExitHome.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                com.storybox.launcher.ui.StoryNotice.show(
                    binding.parentRoot,
                    R.string.parent_exit_home_hint,
                    Snackbar.LENGTH_LONG
                )
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }

        refreshUi()
    }

    override fun finish() {
        super.finish()
        MotionKit.applyBackTransition(this)
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    private fun initUsageSegments() {
        binding.usageSegmentBar.removeAllViews()
        segmentViews.clear()
        val count = 12
        val gap = dp(4)
        for (i in 0 until count) {
            val seg = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (i < count - 1) marginEnd = gap
                }
            }
            binding.usageSegmentBar.addView(seg)
            segmentViews.add(seg)
        }
    }

    private fun updateUsageSegments(ratio: Float) {
        MotionKit.animateUsageSegments(segmentViews, ratio, animate = hasRenderedOnce)
    }

    private fun setDailyLimit(minutes: Int) {
        prefs.dailyLimitMinutes = minutes
        prefs.dailyLimitEnabled = true
        refreshUi()
    }

    private fun refreshUi() {
        suppressSwitchCallbacks = true

        val usedMin = (prefs.todayUsedSeconds / 60).toInt()
        val totalLimit = prefs.dailyLimitMinutes + prefs.todayBonusMinutes
        MotionKit.animateIntText(binding.tvUsageUsedMin, usedMin)

        if (!prefs.dailyLimitEnabled || prefs.dailyLimitMinutes <= 0) {
            binding.tvUsageSummary.text = "分钟 · 当前不限时长"
            binding.tvUsageRemain.text = "自由收听"
            binding.tvCurrentLimitHint.text = "已关闭"
            updateUsageSegments(0f)
        } else {
            val remMin = ((prefs.getRemainingSecondsToday() + 59) / 60).toInt()
            binding.tvUsageSummary.text = "/ $totalLimit 分钟"
            binding.tvUsageRemain.text = "还可听 $remMin 分钟"
            binding.tvCurrentLimitHint.text = "当前 ${prefs.dailyLimitMinutes} 分钟"
            val ratio = if (totalLimit > 0) usedMin.toFloat() / totalLimit.toFloat() else 0f
            updateUsageSegments(ratio)
        }
        binding.switchDailyLimit.isChecked = prefs.dailyLimitEnabled

        styleSegment(binding.btnLimit30, prefs.dailyLimitEnabled && prefs.dailyLimitMinutes == 30)
        styleSegment(binding.btnLimit60, prefs.dailyLimitEnabled && prefs.dailyLimitMinutes == 60)
        styleSegment(binding.btnLimit90, prefs.dailyLimitEnabled && prefs.dailyLimitMinutes == 90)
        styleSegment(binding.btnLimit120, prefs.dailyLimitEnabled && prefs.dailyLimitMinutes == 120)

        binding.switchBedtime.isChecked = prefs.bedtimeEnabled
        binding.tvBedtimeRange.text = String.format(
            "%02d:%02d – %02d:%02d 自动进入晚安页（点击修改）",
            prefs.bedtimeStartHour, prefs.bedtimeStartMinute,
            prefs.bedtimeEndHour, prefs.bedtimeEndMinute
        )

        binding.switchMaxVolume.isChecked = prefs.maxVolumeEnabled
        binding.seekMaxVolume.isEnabled = prefs.maxVolumeEnabled
        binding.seekMaxVolume.progress = (prefs.maxVolumePercent - 30).coerceIn(0, 70)
        binding.tvMaxVolumeLabel.text = "${prefs.maxVolumePercent}%"

        renderWeeklyReport()
        renderCloudPreview()

        suppressSwitchCallbacks = false
        hasRenderedOnce = true
    }

    private fun renderWeeklyReport() {
        val report = listeningStats.buildWeeklyReport(todayFallbackSeconds = prefs.todayUsedSeconds)

        binding.tvWeeklyTotal.text = formatReportDuration(report.totalSeconds)
        binding.tvWeeklyAvg.text = formatReportDuration(report.averageSecondsPerDay)
        binding.tvWeeklyTracks.text = "${report.completedTracks}集"

        val hasAnyStats = report.totalSeconds > 0L || report.completedTracks > 0 || report.topAlbums.isNotEmpty()
        binding.btnClearWeeklyStats.visibility = if (hasAnyStats) View.VISIBLE else View.GONE

        if (!report.peakPeriodLabel.isNullOrBlank()) {
            binding.tvPeakPeriodTag.visibility = View.VISIBLE
            binding.tvPeakPeriodTag.text = "常听 · ${report.peakPeriodLabel}"
        } else {
            binding.tvPeakPeriodTag.visibility = View.GONE
        }

        val limitMinutes = if (prefs.dailyLimitEnabled && prefs.dailyLimitMinutes > 0) {
            prefs.dailyLimitMinutes
        } else {
            0
        }
        val safeSelected = selectedReportDayIndex.coerceIn(0, (report.days.size - 1).coerceAtLeast(0))
        selectedReportDayIndex = safeSelected
        binding.weeklyChart.setData(
            items = report.days,
            limitMinutes = limitMinutes,
            initialSelectedIndex = safeSelected,
            animate = !hasRenderedOnce
        )
        report.days.getOrNull(safeSelected)?.let { bindSelectedDayDetail(it) }

        val topContainer = binding.containerTopAlbums
        topContainer.removeAllViews()
        if (report.topAlbums.isEmpty()) {
            binding.tvTopAlbumsHeader.visibility = View.GONE
            topContainer.visibility = View.GONE
            binding.tvWeeklyEmptyHint.visibility = View.VISIBLE
        } else {
            binding.tvTopAlbumsHeader.visibility = View.VISIBLE
            topContainer.visibility = View.VISIBLE
            binding.tvWeeklyEmptyHint.visibility = View.GONE

            val maxAlbumSec = report.topAlbums.maxOf { it.totalSeconds }.coerceAtLeast(1L)
            report.topAlbums.forEachIndexed { idx, item ->
                topContainer.addView(buildTopAlbumRow(idx + 1, item, maxAlbumSec))
            }
        }
    }

    private fun bindSelectedDayDetail(day: DayBarSummary) {
        binding.tvSelectedDayDetail.text = when {
            day.totalSeconds <= 0L && day.completedTracks <= 0 -> "${day.fullDayLabel} · 暂无收听记录"
            day.completedTracks > 0 -> "${day.fullDayLabel} · ${formatReportDuration(day.totalSeconds)} · 听完 ${day.completedTracks} 集"
            else -> "${day.fullDayLabel} · 收听 ${formatReportDuration(day.totalSeconds)}"
        }
    }

    private fun buildTopAlbumRow(rank: Int, item: TopAlbumSummary, maxSec: Long): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(50)
            setPadding(0, dp(6), 0, dp(6))
        }

        // 1. 排名数字（第 1 名用月光金呼应）
        val rankView = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(20), LinearLayout.LayoutParams.WRAP_CONTENT)
            text = "$rank"
            textSize = 13.5f
            fontFeatureSettings = "tnum"
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(
                ContextCompat.getColor(
                    context,
                    if (rank == 1) R.color.accent_amber_ink else R.color.ink_secondary
                )
            )
        }
        row.addView(rankView)

        // 2. 38dp 艾瑞·卡尔圆角缩略封面（优先与当前书架封面一致）
        val thumbSize = dp(38)
        val thumbContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(thumbSize, thumbSize).apply {
                marginEnd = dp(11)
            }
        }
        val thumbImage = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        thumbContainer.addView(thumbImage)

        val cachedAlbum = StoryRepository.findCachedAlbum(item.albumPath)
        val isFavorites = item.albumPath == StoryRepository.FAVORITES_ALBUM_PATH
        ClothBookBinder.bindMiniThumb(
            container = thumbContainer,
            imageView = thumbImage,
            rawAlbumName = cachedAlbum?.name ?: item.albumName,
            coverFilePath = cachedAlbum?.coverFilePath,
            isFavorites = isFavorites,
            isCollection = cachedAlbum?.isCollection == true,
            albumPath = item.albumPath
        )
        row.addView(thumbContainer)

        // 3. 专辑名 + 极简相对占比细条
        val middle = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        }
        val displayTitle = StoryRepository.cleanAlbumDisplayName(cachedAlbum?.name ?: item.albumName)
        middle.addView(TextView(this).apply {
            text = displayTitle
            textSize = 14f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.ink_primary))
        })

        val ratio = (item.totalSeconds.toFloat() / maxSec.toFloat()).coerceIn(0.12f, 1f)
        val barTrack = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)).apply {
                topMargin = dp(6)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(2).toFloat()
                setColor(ContextCompat.getColor(context, R.color.surface_container_low))
            }
        }
        val fillRow = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.HORIZONTAL
            weightSum = 1f
        }
        fillRow.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, ratio)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(2).toFloat()
                setColor(
                    ContextCompat.getColor(
                        context,
                        if (rank == 1) R.color.accent_amber else R.color.accent_cloud
                    )
                )
            }
        })
        if (ratio < 1f) {
            fillRow.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f - ratio)
            })
        }
        barTrack.addView(fillRow)
        middle.addView(barTrack)
        row.addView(middle)

        // 4. 右侧收听时长与完播集数
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        right.addView(TextView(this).apply {
            text = formatReportDuration(item.totalSeconds)
            textSize = 13f
            fontFeatureSettings = "tnum"
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.ink_primary))
        })
        if (item.completedTracks > 0) {
            right.addView(TextView(this).apply {
                text = "听完 ${item.completedTracks} 集"
                textSize = 11f
                fontFeatureSettings = "tnum"
                setTextColor(ContextCompat.getColor(context, R.color.ink_secondary))
            })
        }
        row.addView(right)

        return row
    }

    private fun formatReportDuration(seconds: Long): String {
        if (seconds <= 0L) return "0分钟"
        if (seconds < 60L) return "<1分钟"
        val totalMin = (seconds / 60L).toInt()
        val hours = totalMin / 60
        val mins = totalMin % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}小时${mins}分"
            hours > 0 -> "${hours}小时"
            else -> "${mins}分钟"
        }
    }

    private fun renderCloudPreview() {
        val container = binding.containerParentCloudPreview
        container.removeAllViews()
        val sources = cloudStore.getSources()
        val mounted = cloudStore.getMountedAlbums()

        if (sources.isEmpty()) {
            container.addView(
                makeCloudPreviewRow(
                    title = "暂未绑定网盘账号",
                    subtitle = "支持夸克、WebDAV、百度网盘，边播边缓存",
                    actionLabel = "去添加 ›",
                    showDot = false,
                    showTopDivider = false
                )
            )
            return
        }

        sources.forEachIndexed { idx, src ->
            val mountedCount = mounted.count { it.sourceId == src.id }
            val subText = if (mountedCount > 0) {
                "已挂载 $mountedCount 个故事架 · 缓存 ${StoryBoxApp.instance.getAudioCacheSizeMb()} MB"
            } else {
                "已绑定 · 点击浏览并挂载故事目录"
            }
            container.addView(
                makeCloudPreviewRow(
                    title = src.name,
                    subtitle = subText,
                    actionLabel = "管理 ›",
                    showDot = true,
                    showTopDivider = idx > 0
                )
            )
        }
    }

    private fun makeCloudPreviewRow(
        title: String,
        subtitle: String,
        actionLabel: String,
        showDot: Boolean,
        showTopDivider: Boolean
    ): View {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        if (showTopDivider) {
            wrapper.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                setBackgroundColor(ContextCompat.getColor(context, R.color.outline_subtle))
            })
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener {
                startActivity(Intent(this@ParentControlActivity, CloudSourcesActivity::class.java))
                MotionKit.applyForwardTransition(this@ParentControlActivity)
            }
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (showDot) {
            titleRow.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginEnd = dp(7) }
                setBackgroundResource(R.drawable.bg_dot_cloud)
            })
        }
        titleRow.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.ink_primary))
        })
        left.addView(titleRow)
        left.addView(TextView(this).apply {
            text = subtitle
            textSize = 12.5f
            setPadding(0, dp(2), 0, 0)
            setTextColor(ContextCompat.getColor(context, R.color.ink_secondary))
        })
        row.addView(left)
        row.addView(TextView(this).apply {
            text = actionLabel
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.ink_secondary))
        })
        wrapper.addView(row)
        return wrapper
    }

    private fun styleSegment(button: MaterialButton, selected: Boolean) {
        if (selected) {
            button.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.surface_container)
            )
            button.setTextColor(ContextCompat.getColor(this, R.color.accent_primary_ink))
            button.elevation = dp(2).toFloat()
        } else {
            button.backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            button.setTextColor(ContextCompat.getColor(this, R.color.ink_secondary))
            button.elevation = 0f
        }
    }

    private fun pickBedtimeRange() {
        TimePickerDialog(this, { _, sh, sm ->
            prefs.bedtimeStartHour = sh
            prefs.bedtimeStartMinute = sm
            TimePickerDialog(this, { _, eh, em ->
                prefs.bedtimeEndHour = eh
                prefs.bedtimeEndMinute = em
                prefs.bedtimeEnabled = true
                refreshUi()
                com.storybox.launcher.ui.StoryNotice.show(binding.parentRoot, "夜间禁听时段已更新")
            }, prefs.bedtimeEndHour, prefs.bedtimeEndMinute, true).apply {
                setTitle("选择结束时间")
                show()
            }
        }, prefs.bedtimeStartHour, prefs.bedtimeStartMinute, true).apply {
            setTitle("选择开始禁听时间")
            show()
        }
    }

    private fun showChangePinDialog() {
        com.storybox.launcher.ui.StoryDialogs.showChangePinSheet(this) { newPin ->
            prefs.parentPin = newPin
            com.storybox.launcher.ui.StoryNotice.show(binding.parentRoot, "家长密码已更新")
        }
    }
}
