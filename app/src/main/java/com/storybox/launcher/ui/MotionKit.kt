package com.storybox.launcher.ui

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.storybox.launcher.R
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Oil Motion Effect 物理手感引擎（与 spring.mjs --tokens 精确对齐）
 *
 * 四档手感参数：
 * - snap:  dampingRatio = 0.88, stiffness = 503.6 (~229ms, 0% 过冲) — 按钮回弹、开关、分段切换
 * - glide: dampingRatio = 1.00, stiffness = 223.8 (~497ms, 0% 过冲) — 气泡、悬浮迷你条、书封托起
 * - flow:  dampingRatio = 1.00, stiffness = 157.9 (~592ms, 0% 过冲) — 首屏主角出场、切集过渡
 * - pop:   dampingRatio = 0.68, stiffness = 385.5 (~351ms, 5.4% 过冲) — 仅小物件（红心收藏）
 *
 * 守则：只动 transform / alpha / elevation；所有动画随时可打断并从当前态衔接；尊重系统减少动态效果。
 */
object MotionKit {

    const val DUR_PRESS = 90L
    const val DUR_SNAP = 230L
    const val DUR_GLIDE = 420L
    const val DUR_FLOW = 480L
    const val DUR_POP = 350L
    const val DUR_EXIT_FAST = 150L
    const val DUR_EXIT_PANEL = 220L

    val EASE_OUT: TimeInterpolator = PathInterpolator(0.23f, 1f, 0.32f, 1f)
    val EASE_EXIT: TimeInterpolator = PathInterpolator(0.55f, 0f, 1f, 0.45f)

    val SPRING_SNAP: TimeInterpolator = SpringInterpolator(0.88f, 503.6f, DUR_SNAP / 1000f)
    val SPRING_GLIDE: TimeInterpolator = SpringInterpolator(1.0f, 223.8f, DUR_GLIDE / 1000f)
    val SPRING_FLOW: TimeInterpolator = SpringInterpolator(1.0f, 157.9f, DUR_FLOW / 1000f)
    val SPRING_POP: TimeInterpolator = SpringInterpolator(0.68f, 385.5f, DUR_POP / 1000f)

    private val TAG_PLAYING_STATE = R.id.homeRoot // 复用合法资源 ID 仅作 View tag key 不冲突
    private val TAG_NUMBER_ANIM = R.id.tvGreeting

    /**
     * 精确阻尼谐振子插值器：直接用 spring.mjs 给出的 (dampingRatio, stiffness) 求解位移，
     * 避免手写假弹性或过度回弹。
     */
    private class SpringInterpolator(
        private val zeta: Float,
        stiffness: Float,
        private val durationSec: Float
    ) : TimeInterpolator {
        private val omega = sqrt(stiffness.toDouble())
        private val endValue: Double = rawEval(durationSec.toDouble())

        private fun rawEval(t: Double): Double {
            if (t <= 0.0) return 0.0
            return if (zeta < 1f) {
                val wd = omega * sqrt(1.0 - zeta * zeta)
                val env = exp(-zeta * omega * t)
                1.0 - env * (cos(wd * t) + (zeta * omega / wd) * sin(wd * t))
            } else {
                val env = exp(-omega * t)
                1.0 - env * (1.0 + omega * t)
            }
        }

        override fun getInterpolation(input: Float): Float {
            if (input <= 0f) return 0f
            if (input >= 1f) return 1f
            val v = rawEval(input * durationSec.toDouble())
            // 末段极小残差归一化，确保 t=1 精准落在 1.0 不跳变
            return if (endValue > 0.5) (v / endValue).toFloat() else v.toFloat()
        }
    }

    /**
     * 通用物理按压手感：按下 90ms ease-out 缩至 pressedScale（默认 0.97），
     * 松开立即用 snap 弹簧回弹；随时可打断，配轻触感反馈。
     */
    fun applySpringPress(view: View, pressedScale: Float = 0.97f, haptic: Boolean = true) {
        view.setOnTouchListener { v, event ->
            val reduced = UiHelpers.isReduceMotionEnabled(v.context)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (haptic) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    if (!reduced) {
                        v.animate().cancel()
                        v.animate()
                            .scaleX(pressedScale)
                            .scaleY(pressedScale)
                            .setDuration(DUR_PRESS)
                            .setInterpolator(EASE_OUT)
                            .start()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!reduced) {
                        v.animate().cancel()
                        v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(DUR_SNAP)
                            .setInterpolator(SPRING_SNAP)
                            .start()
                    }
                }
            }
            false
        }
    }

    /**
     * 首屏主角一次性轻落出场（仅首次进入触发，位移 10dp，总时长 ≤ 520ms）。
     */
    fun enterHeroOnce(hero: View, secondary: View? = null) {
        if (UiHelpers.isReduceMotionEnabled(hero.context)) return
        val dy = hero.context.resources.displayMetrics.density * 10f

        hero.animate().cancel()
        hero.alpha = 0f
        hero.translationY = dy
        hero.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(DUR_FLOW)
            .setInterpolator(SPRING_FLOW)
            .start()

        secondary?.let { sec ->
            sec.animate().cancel()
            sec.alpha = 0f
            sec.translationY = dy * 0.65f
            sec.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(55L)
                .setDuration(DUR_GLIDE)
                .setInterpolator(SPRING_GLIDE)
                .start()
        }
    }

    /**
     * 品牌巧思：精装故事书封的「托起 / 静置」呼吸态
     * 播放中缓缓托起（scale 1.0 + 柔和阴影抬升），暂停时温柔落回桌面（scale 0.96 + 轻贴阴影）。
     */
    fun updateBookPlayingDepth(bookView: View, isPlaying: Boolean, animate: Boolean = true) {
        val prev = bookView.getTag(TAG_PLAYING_STATE) as? Boolean
        if (prev == isPlaying) return
        bookView.setTag(TAG_PLAYING_STATE, isPlaying)

        val density = bookView.context.resources.displayMetrics.density
        val targetScale = if (isPlaying) 1.0f else 0.96f
        val targetElevation = (if (isPlaying) 11f else 4f) * density

        bookView.animate().cancel()
        if (!animate || UiHelpers.isReduceMotionEnabled(bookView.context)) {
            bookView.scaleX = targetScale
            bookView.scaleY = targetScale
            bookView.elevation = targetElevation
            return
        }
        bookView.animate()
            .scaleX(targetScale)
            .scaleY(targetScale)
            .translationZ(targetElevation - bookView.elevation)
            .setDuration(DUR_GLIDE)
            .setInterpolator(SPRING_GLIDE)
            .withEndAction {
                bookView.elevation = targetElevation
                bookView.translationZ = 0f
            }
            .start()
    }

    /**
     * 播放器切集方向呼应：direction = +1 表示下一集（从右侧轻入），-1 表示上一集（从左侧轻入）。
     */
    fun animateTrackDirectionalSwap(bookView: View, titleView: View, direction: Int) {
        if (direction == 0 || UiHelpers.isReduceMotionEnabled(bookView.context)) return
        val density = bookView.context.resources.displayMetrics.density
        val dx = direction * 18f * density

        bookView.animate().cancel()
        bookView.translationX = dx
        bookView.alpha = 0.72f
        bookView.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(DUR_GLIDE)
            .setInterpolator(SPRING_GLIDE)
            .start()

        titleView.animate().cancel()
        titleView.translationX = dx * 0.55f
        titleView.alpha = 0.65f
        titleView.animate()
            .translationX(0f)
            .alpha(1f)
            .setStartDelay(35L)
            .setDuration(DUR_SNAP + 60L)
            .setInterpolator(SPRING_GLIDE)
            .start()
    }

    /**
     * 播放/暂停图标微缩切换（snap 干脆反馈，快速连点随时打断不叠加）。
     */
    fun animatePlayPauseIconChange(button: ImageView, newResId: Int) {
        val currentRes = button.getTag(R.id.btnPlayPause) as? Int
        button.setTag(R.id.btnPlayPause, newResId)
        button.setImageResource(newResId)
        if (currentRes == null || currentRes == newResId) return
        if (UiHelpers.isReduceMotionEnabled(button.context)) return

        button.animate().cancel()
        button.scaleX = 0.90f
        button.scaleY = 0.90f
        button.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(DUR_SNAP)
            .setInterpolator(SPRING_SNAP)
            .start()
    }

    /**
     * 收藏红心高光时刻：收藏时用 pop（5.4% 柔和过冲 + 轻触感反馈），取消收藏用 snap 利落收回。
     */
    fun animateHeartToggle(iconView: View, favorited: Boolean) {
        val hapticCode = if (favorited && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        iconView.performHapticFeedback(hapticCode)
        if (UiHelpers.isReduceMotionEnabled(iconView.context)) return

        iconView.animate().cancel()
        if (favorited) {
            iconView.scaleX = 0.74f
            iconView.scaleY = 0.74f
            iconView.animate()
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(DUR_POP)
                .setInterpolator(SPRING_POP)
                .start()
        } else {
            iconView.scaleX = 1.08f
            iconView.scaleY = 1.08f
            iconView.animate()
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(DUR_SNAP)
                .setInterpolator(SPRING_SNAP)
                .start()
        }
    }

    /**
     * 气泡从触发源（右上角锁图标）展开/快速收起：
     * 进入从 scale 0.95 + -6dp 展开（glide），退出用 ease-exit 快速收回。
     */
    fun showTooltipFromTopRight(tip: View, targetTopY: Float) {
        tip.animate().cancel()
        val reduced = UiHelpers.isReduceMotionEnabled(tip.context)
        val density = tip.context.resources.displayMetrics.density

        tip.visibility = View.VISIBLE
        if (reduced) {
            tip.translationY = targetTopY
            tip.scaleX = 1f
            tip.scaleY = 1f
            tip.alpha = 1f
            return
        }

        tip.post {
            tip.pivotX = (tip.width - 20f * density).coerceAtLeast(0f)
            tip.pivotY = 0f
            tip.scaleX = 0.95f
            tip.scaleY = 0.95f
            tip.translationY = targetTopY - 6f * density
            tip.alpha = 0f
            tip.animate()
                .scaleX(1f)
                .scaleY(1f)
                .translationY(targetTopY)
                .alpha(1f)
                .setDuration(220L)
                .setInterpolator(SPRING_SNAP)
                .start()
        }
    }

    fun hideTooltipFast(tip: View) {
        tip.animate().cancel()
        if (tip.visibility != View.VISIBLE) return
        if (UiHelpers.isReduceMotionEnabled(tip.context)) {
            tip.visibility = View.GONE
            return
        }
        val density = tip.context.resources.displayMetrics.density
        tip.animate()
            .scaleX(0.96f)
            .scaleY(0.96f)
            .translationY(tip.translationY - 4f * density)
            .alpha(0f)
            .setDuration(DUR_EXIT_FAST)
            .setInterpolator(EASE_EXIT)
            .withEndAction {
                tip.visibility = View.GONE
                tip.scaleX = 1f
                tip.scaleY = 1f
            }
            .start()
    }

    /**
     * 底部悬浮迷你播控条顺滑滑入 / 加速收起（避免硬切闪现）。
     */
    fun setMiniBarVisible(bar: View, scrim: View?, visible: Boolean) {
        val density = bar.context.resources.displayMetrics.density
        val reduced = UiHelpers.isReduceMotionEnabled(bar.context)
        val slideOffset = 22f * density

        if (visible) {
            if (bar.visibility == View.VISIBLE && bar.alpha >= 0.98f) return
            bar.animate().cancel()
            scrim?.animate()?.cancel()
            bar.visibility = View.VISIBLE
            scrim?.visibility = View.VISIBLE
            if (reduced) {
                bar.alpha = 1f
                bar.translationY = 0f
                scrim?.alpha = 1f
                return
            }
            bar.alpha = 0f
            bar.translationY = slideOffset
            bar.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(300L)
                .setInterpolator(SPRING_GLIDE)
                .start()
            scrim?.let {
                it.alpha = 0f
                it.animate().alpha(1f).setDuration(240L).setInterpolator(EASE_OUT).start()
            }
        } else {
            if (bar.visibility != View.VISIBLE) return
            bar.animate().cancel()
            scrim?.animate()?.cancel()
            if (reduced) {
                bar.visibility = View.GONE
                scrim?.visibility = View.GONE
                return
            }
            bar.animate()
                .alpha(0f)
                .translationY(slideOffset * 0.7f)
                .setDuration(DUR_EXIT_PANEL)
                .setInterpolator(EASE_EXIT)
                .withEndAction {
                    bar.visibility = View.GONE
                    bar.translationY = 0f
                }
                .start()
            scrim?.let {
                it.animate()
                    .alpha(0f)
                    .setDuration(DUR_EXIT_PANEL)
                    .setInterpolator(EASE_EXIT)
                    .withEndAction { it.visibility = View.GONE }
                    .start()
            }
        }
    }

    /**
     * 家长页 12 段月光金进度条错峰轻弹更新，并与今日数字滚动呼应。
     */
    fun animateUsageSegments(segmentViews: List<View>, ratio: Float, animate: Boolean) {
        if (segmentViews.isEmpty()) return
        val ctx = segmentViews.first().context
        val litCount = (ratio.coerceIn(0f, 1f) * segmentViews.size).roundToInt()
        val radius = ctx.resources.displayMetrics.density * 4f
        val onColor = ContextCompat.getColor(ctx, R.color.accent_amber)
        val offColor = ContextCompat.getColor(ctx, R.color.storybox_track_bg)
        val reduced = !animate || UiHelpers.isReduceMotionEnabled(ctx)

        segmentViews.forEachIndexed { idx, v ->
            val shouldBeLit = idx < litCount
            val wasLit = v.tag as? Boolean
            v.tag = shouldBeLit
            v.background = GradientDrawable().apply {
                cornerRadius = radius
                setColor(if (shouldBeLit) onColor else offColor)
            }
            if (!reduced && wasLit != null && wasLit != shouldBeLit) {
                v.animate().cancel()
                v.scaleY = if (shouldBeLit) 0.55f else 1.2f
                v.animate()
                    .scaleY(1f)
                    .setStartDelay((idx * 18L).coerceAtMost(140L))
                    .setDuration(DUR_SNAP)
                    .setInterpolator(SPRING_SNAP)
                    .start()
            }
        }
    }

    fun animateIntText(textView: TextView, targetValue: Int) {
        val current = textView.text.toString().toIntOrNull()
        (textView.getTag(TAG_NUMBER_ANIM) as? ValueAnimator)?.cancel()
        if (current == null || current == targetValue || UiHelpers.isReduceMotionEnabled(textView.context)) {
            textView.text = targetValue.toString()
            return
        }
        val anim = ValueAnimator.ofInt(current, targetValue).apply {
            duration = 280L
            interpolator = EASE_OUT
            addUpdateListener { va ->
                textView.text = (va.animatedValue as Int).toString()
            }
        }
        textView.setTag(TAG_NUMBER_ANIM, anim)
        anim.start()
    }

    /**
     * 统一页面转场（横向推进：首页 → 合集/专辑/家长中心；纵向抽屉：进入全屏播放器）。
     * 尊重系统减少动态效果，自动兼容 Android 14+ 与旧版 API。
     */
    fun applyForwardTransition(activity: Activity) {
        if (UiHelpers.isReduceMotionEnabled(activity)) return
        applyTransitionCompat(activity, true, R.anim.page_enter_right, R.anim.page_exit_left)
    }

    fun applyBackTransition(activity: Activity) {
        if (UiHelpers.isReduceMotionEnabled(activity)) return
        applyTransitionCompat(activity, false, R.anim.page_pop_enter_left, R.anim.page_pop_exit_right)
    }

    fun applyPlayerOpenTransition(activity: Activity) {
        if (UiHelpers.isReduceMotionEnabled(activity)) return
        applyTransitionCompat(activity, true, R.anim.sheet_enter_bottom, R.anim.anim_none)
    }

    fun applyPlayerCloseTransition(activity: Activity) {
        if (UiHelpers.isReduceMotionEnabled(activity)) return
        applyTransitionCompat(activity, false, R.anim.anim_none, R.anim.sheet_exit_bottom)
    }

    @Suppress("DEPRECATION")
    private fun applyTransitionCompat(activity: Activity, isOpen: Boolean, enterAnim: Int, exitAnim: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(
                if (isOpen) Activity.OVERRIDE_TRANSITION_OPEN else Activity.OVERRIDE_TRANSITION_CLOSE,
                enterAnim,
                exitAnim
            )
        } else {
            activity.overridePendingTransition(enterAnim, exitAnim)
        }
    }
}
