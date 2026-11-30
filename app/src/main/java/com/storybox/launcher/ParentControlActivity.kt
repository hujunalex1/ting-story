package com.storybox.launcher

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.storybox.launcher.cloud.CloudSourcesActivity
import com.storybox.launcher.databinding.ActivityParentControlBinding

class ParentControlActivity : AppCompatActivity() {

    private lateinit var binding: ActivityParentControlBinding
    private val prefs by lazy { StoryBoxApp.instance.prefs }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityParentControlBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnParentBack.setOnClickListener { finish() }
        binding.btnManageCloudSources.setOnClickListener {
            startActivity(Intent(this, CloudSourcesActivity::class.java))
        }

        // 1. 每日时长控制
        binding.switchDailyLimit.setOnCheckedChangeListener { _, isChecked ->
            prefs.dailyLimitEnabled = isChecked
            refreshUi()
        }
        binding.btnLimit30.setOnClickListener { prefs.dailyLimitMinutes = 30; prefs.dailyLimitEnabled = true; refreshUi() }
        binding.btnLimit60.setOnClickListener { prefs.dailyLimitMinutes = 60; prefs.dailyLimitEnabled = true; refreshUi() }
        binding.btnLimit90.setOnClickListener { prefs.dailyLimitMinutes = 90; prefs.dailyLimitEnabled = true; refreshUi() }
        binding.btnLimit120.setOnClickListener { prefs.dailyLimitMinutes = 120; prefs.dailyLimitEnabled = true; refreshUi() }

        binding.btnBonus15.setOnClickListener {
            prefs.todayBonusMinutes += 15
            Toast.makeText(this, "已临时加时 15 分钟", Toast.LENGTH_SHORT).show()
            refreshUi()
        }
        binding.btnBonus30.setOnClickListener {
            prefs.todayBonusMinutes += 30
            Toast.makeText(this, "已临时加时 30 分钟", Toast.LENGTH_SHORT).show()
            refreshUi()
        }
        binding.btnResetToday.setOnClickListener {
            prefs.resetTodayUsage()
            Toast.makeText(this, "今日已听时长已清零", Toast.LENGTH_SHORT).show()
            refreshUi()
        }

        // 2. 夜间禁听时段
        binding.switchBedtime.setOnCheckedChangeListener { _, isChecked ->
            prefs.bedtimeEnabled = isChecked
            refreshUi()
        }
        binding.tvBedtimeRange.setOnClickListener {
            pickBedtimeRange()
        }

        // 3. 最大音量保护
        binding.switchMaxVolume.setOnCheckedChangeListener { _, isChecked ->
            prefs.maxVolumeEnabled = isChecked
            refreshUi()
        }
        binding.seekMaxVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val pct = 30 + progress
                prefs.maxVolumePercent = pct
                binding.tvMaxVolumeLabel.text = "最高音量限制：$pct%"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // 4. 修改 PIN 与退出桌面
        binding.btnChangePin.setOnClickListener { showChangePinDialog() }
        binding.btnOpenSystemSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
        binding.btnExitToHuaweiHome.setOnClickListener {
            // 优先打开华为原生桌面，若无则跳默认桌面设置
            val huaweiHome = packageManager.getLaunchIntentForPackage("com.huawei.android.launcher")
            try {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                Toast.makeText(this, "在这里可将默认桌面切回华为桌面", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                if (huaweiHome != null) startActivity(huaweiHome)
            }
        }

        refreshUi()
    }

    private fun refreshUi() {
        val usedMin = (prefs.todayUsedSeconds / 60).toInt()
        if (!prefs.dailyLimitEnabled) {
            binding.tvUsageSummary.text = "今日已听 $usedMin 分钟 · 当前不限时长"
        } else {
            val remMin = ((prefs.getRemainingSecondsToday() + 59) / 60).toInt()
            binding.tvUsageSummary.text =
                "今日已听 $usedMin 分钟 · 限额 ${prefs.dailyLimitMinutes + prefs.todayBonusMinutes} 分钟 · 剩余 $remMin 分钟"
        }
        binding.switchDailyLimit.isChecked = prefs.dailyLimitEnabled

        binding.switchBedtime.isChecked = prefs.bedtimeEnabled
        binding.tvBedtimeRange.text = String.format(
            "当前禁听时段：%02d:%02d - %02d:%02d（点击修改）",
            prefs.bedtimeStartHour, prefs.bedtimeStartMinute,
            prefs.bedtimeEndHour, prefs.bedtimeEndMinute
        )

        binding.switchMaxVolume.isChecked = prefs.maxVolumeEnabled
        binding.seekMaxVolume.progress = (prefs.maxVolumePercent - 30).coerceIn(0, 70)
        binding.tvMaxVolumeLabel.text = "最高音量限制：${prefs.maxVolumePercent}%"
    }

    private fun pickBedtimeRange() {
        TimePickerDialog(this, { _, sh, sm ->
            prefs.bedtimeStartHour = sh
            prefs.bedtimeStartMinute = sm
            TimePickerDialog(this, { _, eh, em ->
                prefs.bedtimeEndHour = eh
                prefs.bedtimeEndMinute = em
                refreshUi()
                Toast.makeText(this, "夜间禁听时段已更新", Toast.LENGTH_SHORT).show()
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
        val input = EditText(this).apply {
            hint = "请输入新 PIN（4-8位数字）"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setPadding(48, 32, 48, 32)
        }
        AlertDialog.Builder(this)
            .setTitle("修改家长 PIN 密码")
            .setView(input)
            .setPositiveButton("保存") { _, _ ->
                val newPin = input.text.toString().trim()
                if (newPin.length in 4..8) {
                    prefs.parentPin = newPin
                    Toast.makeText(this, "PIN 密码已更新", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "请输入 4-8 位数字", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
