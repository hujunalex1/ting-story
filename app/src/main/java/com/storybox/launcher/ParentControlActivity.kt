package com.storybox.launcher

import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.cloud.CloudSourcesActivity
import com.storybox.launcher.databinding.ActivityParentControlBinding
import com.storybox.launcher.ui.MotionKit
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge
import kotlin.math.roundToInt

class ParentControlActivity : AppCompatActivity() {

    private lateinit var binding: ActivityParentControlBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }
    private val cloudStore by lazy { StoryBoxApp.instance.cloudStore }
    private var suppressSwitchCallbacks = false
    private var hasRenderedOnce = false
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

        renderCloudPreview()

        suppressSwitchCallbacks = false
        hasRenderedOnce = true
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
            button.setTextColor(ContextCompat.getColor(this, R.color.accent_primary))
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
