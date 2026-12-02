package com.storybox.launcher.ui

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.R
import com.storybox.launcher.ui.UiHelpers.dp

/**
 * 全站统一绘本风悬浮提示条（替代系统默认黑灰矩形 Snackbar）：
 * 暮夜靛蓝圆角悬浮胶囊 + 暖月金/柔玫红心指示标 + 暖金操作钮。
 */
object StoryNotice {

    enum class Tone {
        INFO,
        FAVORITE,
        ERROR
    }

    fun show(
        anchorContainer: View,
        @StringRes messageRes: Int,
        duration: Int = Snackbar.LENGTH_SHORT,
        tone: Tone = Tone.INFO,
        anchorView: View? = null,
        @StringRes actionRes: Int? = null,
        onAction: (() -> Unit)? = null
    ) {
        val ctx = anchorContainer.context
        show(
            anchorContainer = anchorContainer,
            message = ctx.getString(messageRes),
            duration = duration,
            tone = tone,
            anchorView = anchorView,
            actionLabel = actionRes?.let { ctx.getString(it) },
            onAction = onAction
        )
    }

    fun show(
        anchorContainer: View,
        message: CharSequence,
        duration: Int = Snackbar.LENGTH_SHORT,
        tone: Tone = Tone.INFO,
        anchorView: View? = null,
        actionLabel: CharSequence? = null,
        @StringRes actionRes: Int? = null,
        onAction: (() -> Unit)? = null
    ) {
        val ctx = anchorContainer.context
        val resolvedActionLabel = actionLabel ?: actionRes?.let { ctx.getString(it) }
        val snackbar = Snackbar.make(anchorContainer, "", duration)
        if (anchorView != null) {
            snackbar.anchorView = anchorView
        }

        val snackLayout = snackbar.view as ViewGroup
        snackLayout.setBackgroundColor(Color.TRANSPARENT)
        snackLayout.elevation = 0f
        snackLayout.setPadding(ctx.dp(16), 0, ctx.dp(16), ctx.dp(12))

        // 隐藏 Material 默认内置内容行，替换为全定制暮夜靛蓝悬浮胶囊
        for (i in 0 until snackLayout.childCount) {
            snackLayout.getChildAt(i).visibility = View.GONE
        }

        val pill = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_story_toast)
            elevation = ctx.dp(8).toFloat()
            setPadding(ctx.dp(16), ctx.dp(12), ctx.dp(14), ctx.dp(12))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        when (tone) {
            Tone.FAVORITE -> {
                val heart = ImageView(ctx).apply {
                    setImageResource(R.drawable.ic_heart_filled)
                    setColorFilter(ContextCompat.getColor(ctx, R.color.accent_danger))
                    layoutParams = LinearLayout.LayoutParams(ctx.dp(16), ctx.dp(16)).apply {
                        marginEnd = ctx.dp(10)
                    }
                }
                pill.addView(heart)
            }
            Tone.ERROR -> {
                val dot = View(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(ContextCompat.getColor(ctx, R.color.accent_danger))
                    }
                    layoutParams = LinearLayout.LayoutParams(ctx.dp(8), ctx.dp(8)).apply {
                        marginEnd = ctx.dp(10)
                    }
                }
                pill.addView(dot)
            }
            Tone.INFO -> {
                val dot = View(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(ContextCompat.getColor(ctx, R.color.accent_amber))
                    }
                    layoutParams = LinearLayout.LayoutParams(ctx.dp(7), ctx.dp(7)).apply {
                        marginEnd = ctx.dp(10)
                    }
                }
                pill.addView(dot)
            }
        }

        val tvMsg = TextView(ctx).apply {
            text = message
            setTextColor(ContextCompat.getColor(ctx, R.color.ink_on_primary))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            maxLines = 2
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        pill.addView(tvMsg)

        if (!resolvedActionLabel.isNullOrEmpty() && onAction != null) {
            val tvAction = TextView(ctx).apply {
                text = resolvedActionLabel
                setTextColor(ContextCompat.getColor(ctx, R.color.rest_gold))
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setPadding(ctx.dp(12), ctx.dp(6), ctx.dp(8), ctx.dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = ctx.dp(6)
                }
                setOnClickListener {
                    snackbar.dismiss()
                    onAction()
                }
            }
            pill.addView(tvAction)
        }

        snackLayout.addView(pill)
        snackbar.show()
    }
}
