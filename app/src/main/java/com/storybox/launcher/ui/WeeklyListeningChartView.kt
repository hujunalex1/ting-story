package com.storybox.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.provider.Settings
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.storybox.launcher.R
import com.storybox.launcher.data.DayBarSummary
import kotlin.math.ceil
import kotlin.math.max

/**
 * 家长中心「近 7 天收听小报」原生轻量柱状图：
 * - 无第三方图表依赖，直接适配浅色暖纸 / 暗黑暮色两套配色；
 * - 往日暮色蓝，今日月光金，支持每日上限虚线参考线与点击任意柱查看单日详情。
 */
class WeeklyListeningChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onDaySelected: ((index: Int, day: DayBarSummary) -> Unit)? = null

    private var days: List<DayBarSummary> = emptyList()
    private var selectedIndex: Int = -1
    private var dailyLimitMinutes: Int = 0
    private var revealProgress: Float = 1f
    private var revealAnimator: ValueAnimator? = null
    private var hasAnimatedOnce = false

    private val density = resources.displayMetrics.density

    private fun dp(v: Float): Float = v * density
    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val barRect = RectF()
    private val haloRect = RectF()

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val baselinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val limitLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.1f)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val limitLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10f)
        textAlign = Paint.Align.RIGHT
        fontFeatureSettings = "tnum"
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        fontFeatureSettings = "tnum"
    }
    private val weekdayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(12f)
        textAlign = Paint.Align.CENTER
    }

    private val colorPastBar get() = ContextCompat.getColor(context, R.color.accent_cloud)
    private val colorPastBarSelected get() = ContextCompat.getColor(context, R.color.accent_slate)
    private val colorTodayBar get() = ContextCompat.getColor(context, R.color.accent_amber)
    private val colorEmptyBar get() = ContextCompat.getColor(context, R.color.outline_subtle)
    private val colorSelectedHalo get() = ContextCompat.getColor(context, R.color.surface_container_low)
    private val colorInkPrimary get() = ContextCompat.getColor(context, R.color.ink_primary)
    private val colorInkSecondary get() = ContextCompat.getColor(context, R.color.ink_secondary)
    private val colorAmberInk get() = ContextCompat.getColor(context, R.color.accent_amber_ink)
    private val colorOutline get() = ContextCompat.getColor(context, R.color.outline_subtle)

    fun setData(
        items: List<DayBarSummary>,
        limitMinutes: Int,
        initialSelectedIndex: Int = items.lastIndex,
        animate: Boolean = false
    ) {
        days = items
        dailyLimitMinutes = limitMinutes.coerceAtLeast(0)
        selectedIndex = if (items.isEmpty()) -1 else initialSelectedIndex.coerceIn(0, items.lastIndex)

        if (animate && !hasAnimatedOnce && isMotionAllowed()) {
            hasAnimatedOnce = true
            revealAnimator?.cancel()
            revealProgress = 0f
            revealAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 420L
                interpolator = DecelerateInterpolator(2f)
                addUpdateListener {
                    revealProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            hasAnimatedOnce = true
            revealProgress = 1f
            invalidate()
        }
    }

    fun getSelectedIndex(): Int = selectedIndex

    private fun isMotionAllowed(): Boolean {
        val scale = try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } catch (_: Exception) {
            1f
        }
        return scale > 0f
    }

    override fun onDetachedFromWindow() {
        revealAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (days.isEmpty()) return super.onTouchEvent(event)
        when (event.action) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val usableLeft = paddingLeft.toFloat()
                val usableWidth = (width - paddingLeft - paddingRight).toFloat()
                if (usableWidth <= 0f) return false
                val colWidth = usableWidth / days.size
                val idx = ((event.x - usableLeft) / colWidth).toInt().coerceIn(0, days.lastIndex)
                if (idx != selectedIndex) {
                    selectedIndex = idx
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    invalidate()
                }
                onDaySelected?.invoke(selectedIndex, days[selectedIndex])
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (days.isEmpty()) return

        val leftPad = paddingLeft.toFloat()
        val rightPad = paddingRight.toFloat()
        val usableWidth = width - leftPad - rightPad
        if (usableWidth <= 0f) return

        val topSpace = dp(24f)      // 选中柱顶部数值留白
        val bottomSpace = dp(26f)   // 星期标签留白
        val chartTop = paddingTop + topSpace
        val chartBottom = height - paddingBottom - bottomSpace
        val chartHeight = (chartBottom - chartTop).coerceAtLeast(dp(36f))

        val colWidth = usableWidth / days.size
        val barWidth = (colWidth * 0.44f).coerceIn(dp(14f), dp(24f))
        val barRadius = dp(7f)

        // 计算纵轴最大值（兼顾真实听歌时长与每日上限参考线）
        val maxDayMin = days.maxOf { secondsToDisplayMinutes(it.totalSeconds) }
        val rawCeil = max(maxDayMin, if (dailyLimitMinutes > 0) dailyLimitMinutes else 0)
        val yMaxMinutes = max(30, ceil(rawCeil / 10.0).toInt() * 10)

        // 1. 底部基准细线
        baselinePaint.color = colorOutline
        canvas.drawLine(leftPad + dp(4f), chartBottom, width - rightPad - dp(4f), chartBottom, baselinePaint)

        // 2. 若开启每日上限，绘制淡色虚线参考线 + 自动避让选中柱的极简标签
        if (dailyLimitMinutes > 0) {
            val ratio = (dailyLimitMinutes.toFloat() / yMaxMinutes.toFloat()).coerceIn(0.08f, 0.96f)
            val limitY = chartBottom - chartHeight * ratio
            limitLinePaint.color = withAlpha(colorTodayBar, 145)
            canvas.drawLine(leftPad + dp(4f), limitY, width - rightPad - dp(4f), limitY, limitLinePaint)

            limitLabelPaint.color = withAlpha(colorInkSecondary, 190)
            val drawOnLeft = selectedIndex >= days.size / 2
            limitLabelPaint.textAlign = if (drawOnLeft) Paint.Align.LEFT else Paint.Align.RIGHT
            val labelX = if (drawOnLeft) leftPad + dp(4f) else width - rightPad - dp(4f)
            canvas.drawText(
                "上限 ${dailyLimitMinutes}分",
                labelX,
                limitY - dp(4f),
                limitLabelPaint
            )
        }

        // 3. 逐列绘制选中底托、圆角柱子、上方分钟值与底部星期
        days.forEachIndexed { idx, day ->
            val cx = leftPad + colWidth * (idx + 0.5f)
            val isSelected = idx == selectedIndex

            if (isSelected) {
                val haloHalfW = (colWidth * 0.40f).coerceAtLeast(barWidth * 0.85f)
                haloRect.set(
                    cx - haloHalfW,
                    chartTop - dp(18f),
                    cx + haloHalfW,
                    chartBottom + dp(22f)
                )
                haloPaint.color = colorSelectedHalo
                canvas.drawRoundRect(haloRect, dp(12f), dp(12f), haloPaint)
            }

            val mins = secondsToDisplayMinutes(day.totalSeconds)
            val hasListening = day.totalSeconds > 0L

            val barTop = if (!hasListening) {
                chartBottom - dp(3.5f)
            } else {
                val frac = (day.totalSeconds.toFloat() / (yMaxMinutes * 60f)).coerceIn(0f, 1f)
                val targetHeight = max(dp(8f), chartHeight * frac) * revealProgress
                chartBottom - targetHeight
            }

            barRect.set(
                cx - barWidth / 2f,
                barTop,
                cx + barWidth / 2f,
                chartBottom
            )

            barPaint.color = when {
                !hasListening -> colorEmptyBar
                day.isToday -> colorTodayBar
                isSelected -> colorPastBarSelected
                else -> withAlpha(colorPastBar, 195)
            }
            canvas.drawRoundRect(barRect, barRadius, barRadius, barPaint)

            // 选中列上方显示精确分钟数（<1分钟显示 "<1分"，避免录了 20 秒却显示 0 分）
            if (isSelected) {
                val labelText = when {
                    day.totalSeconds == 0L -> "0分"
                    day.totalSeconds < 60L -> "<1分"
                    else -> "${mins}分"
                }
                valuePaint.color = if (day.isToday) colorAmberInk else colorInkPrimary
                val textY = (barTop - dp(6f)).coerceAtLeast(paddingTop + dp(13f))
                canvas.drawText(labelText, cx, textY, valuePaint)
            }

            // 底部星期标签
            weekdayPaint.typeface = if (isSelected || day.isToday) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            weekdayPaint.color = when {
                day.isToday -> colorAmberInk
                isSelected -> colorInkPrimary
                else -> colorInkSecondary
            }
            canvas.drawText(day.weekdayLabel, cx, chartBottom + dp(17f), weekdayPaint)
        }
    }

    private fun secondsToDisplayMinutes(seconds: Long): Int {
        if (seconds <= 0L) return 0
        if (seconds < 60L) return 1
        return (seconds / 60L).toInt()
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
    }
}
