package com.storybox.launcher.ui

import android.content.Context
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

object UiHelpers {

    fun ComponentActivity.setupEdgeToEdge(
        rootView: View,
        topTarget: View = rootView,
        bottomTarget: View = rootView
    ) {
        enableEdgeToEdge()
        val initTop = topTarget.paddingTop
        val initBottom = bottomTarget.paddingBottom
        val initLeft = rootView.paddingLeft
        val initRight = rootView.paddingRight

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { _, insets ->
            val sysBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(sysBars.bottom, ime.bottom)

            if (topTarget === bottomTarget && topTarget === rootView) {
                rootView.updatePadding(
                    left = initLeft + sysBars.left,
                    top = initTop + sysBars.top,
                    right = initRight + sysBars.right,
                    bottom = initBottom + bottomInset
                )
            } else {
                rootView.updatePadding(
                    left = initLeft + sysBars.left,
                    right = initRight + sysBars.right
                )
                topTarget.updatePadding(top = initTop + sysBars.top)
                bottomTarget.updatePadding(bottom = initBottom + bottomInset)
            }
            insets
        }
    }

    fun Context.dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    fun isReduceMotionEnabled(context: Context): Boolean {
        return try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    fun View.applyTactilePress(pressedScale: Float = 0.97f, haptic: Boolean = true) {
        MotionKit.applySpringPress(this, pressedScale, haptic)
    }

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format("%02d:%02d", min, sec)
    }
}
