package com.storybox.launcher

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * 独立的儿童桌面（HOME Launcher）入口：
 * 将 CATEGORY_HOME 与 MainActivity 解耦，确保平时从桌面图标打开听听故事时
 * 作为标准应用任务正常展示在多任务后台列表中；若家长在系统设置里将其设为默认桌面，
 * 按 Home 键仍可无缝进入故事书架。
 */
class HomeLauncherActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launchIntent = Intent(this, StoriesActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(launchIntent)
        finish()
    }
}
